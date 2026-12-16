/*
 * Copyright 2021-2026 Aklivity Inc
 *
 * Licensed under the Aklivity Community License (the "License"); you may not use
 * this file except in compliance with the License.  You may obtain a copy of the
 * License at
 *
 *   https://www.aklivity.io/aklivity-community-license/
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OF ANY KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations under the License.
 */
package io.aklivity.zilla.runtime.binding.mcp.kafka.internal.bench;

import static io.aklivity.zilla.runtime.binding.mcp.kafka.internal.McpKafkaConfigurationTest.MCP_KAFKA_SESSION_ID_NAME;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_BUFFER_SLOT_CAPACITY;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_STREAMS_BUFFER_CAPACITY;
import static io.aklivity.zilla.runtime.engine.test.EngineBench.DEFAULT_WINDOW;
import static java.nio.charset.StandardCharsets.UTF_8;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.function.BooleanSupplier;

import io.aklivity.zilla.runtime.binding.mcp.kafka.internal.types.stream.McpBeginExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.engine.test.EngineBench;
import io.aklivity.zilla.runtime.engine.test.EngineBench.Client;
import io.aklivity.zilla.runtime.engine.test.EngineBench.FrameCounter;

/**
 * Drives an mcp-kafka proxy through the real engine as an mcp peer, in front of a kafka peer that answers each
 * request. A session is opened first for every operation but {@code initialize}, which opens the session itself.
 * Each {@link #request()} sends one request of the operation and {@link #awaitCapacity(int)} bounds how many are
 * outstanding.
 */
public final class McpKafkaBenchDriver implements AutoCloseable
{
    private static final int STREAMS_BUFFER_CAPACITY = 16 * 1024 * 1024;
    private static final int SLOT_CAPACITY = 65536;
    private static final int REPLY_CAPACITY = 64 * 1024;

    private static int sessionCount;

    private final String operation;
    private final String payload;
    private final boolean capture;
    private final Queue<Exchange> idleExchanges = new ArrayDeque<>();
    private final BooleanSupplier isIdle = this::isIdle;
    private final MutableDirectBufferEx replyBody = new UnsafeBufferEx(new byte[REPLY_CAPACITY]);

    private EngineBench bench;
    private McpKafkaBenchMessages.Peer peer;
    private long appId;
    private int mcpTypeId;
    private String sessionId;
    private Client session;
    private UnsafeBufferEx beginEx;
    private UnsafeBufferEx body;
    private int outstanding;
    private int replyLength;
    private String replySessionId;
    private boolean failed;
    private boolean halfDuplex;

    McpKafkaBenchDriver(
        String operation,
        String payload,
        boolean capture)
    {
        this.operation = operation;
        this.payload = payload;
        this.capture = capture;
    }

    void start() throws Exception
    {
        bench = new EngineBench()
            .directory("target/zilla-bench")
            .external("kafka0")
            .configure(ENGINE_STREAMS_BUFFER_CAPACITY, STREAMS_BUFFER_CAPACITY)
            .configure(ENGINE_BUFFER_SLOT_CAPACITY, SLOT_CAPACITY)
            .configure(MCP_KAFKA_SESSION_ID_NAME, "%s::sessionId".formatted(McpKafkaBenchDriver.class.getName()))
            .start(McpKafkaBenchMessages.configuration(operation));

        halfDuplex = "produce".equals(operation) || "consume".equals(operation);
        mcpTypeId = bench.labelId("mcp");
        appId = bench.bindingId("mcp0");

        peer = McpKafkaBenchMessages.peer(operation, payload, bench.labelId("kafka"));
        bench.newServer("kafka0", peer.handler());

        final byte[] request = McpKafkaBenchMessages.requestBody(operation, payload);

        if (!"initialize".equals(operation))
        {
            openSession();
        }

        beginEx = new UnsafeBufferEx(McpKafkaBenchMessages.beginEx(operation, mcpTypeId, sessionId,
            request != null ? request.length : -1));
        body = request != null ? new UnsafeBufferEx(request) : null;
    }

    void request()
    {
        outstanding++;
        replyLength = 0;

        Exchange exchange = idleExchanges.poll();

        if (exchange == null)
        {
            exchange = new Exchange();
        }

        final Client client = bench.newClient(appId, exchange);
        exchange.client = client;
        client.begin(beginEx, 0, beginEx.capacity());
        client.replyWindow(DEFAULT_WINDOW);

        if (body != null)
        {
            client.send(body, 0, body.capacity());
        }

        if (!halfDuplex)
        {
            client.end();
        }
    }

    void awaitCapacity(
        int inflight)
    {
        await(() -> outstanding < inflight);
    }

    void awaitIdle()
    {
        await(isIdle);
    }

    String replyBody()
    {
        final byte[] bytes = new byte[replyLength];
        replyBody.getBytes(0, bytes);
        return new String(bytes, UTF_8);
    }

    String replySessionId()
    {
        return replySessionId;
    }

    int peerBegins()
    {
        return peer.counter().begins();
    }

    @Override
    public void close() throws Exception
    {
        try
        {
            if (session != null)
            {
                session.end();
                await(() -> session == null);
            }
        }
        finally
        {
            if (bench != null)
            {
                bench.close();
            }
        }
    }

    public static String sessionId()
    {
        return "%s%04x00000000".formatted(McpKafkaBenchMessages.SESSION_ID_PREFIX, sessionCount++ & 0xffff);
    }

    private void openSession()
    {
        final byte[] lifecycleEx = McpKafkaBenchMessages.beginEx("initialize", mcpTypeId, null, -1);
        final DirectBufferEx extension = new UnsafeBufferEx(lifecycleEx);

        session = bench.newClient(appId, new Lifecycle());
        session.begin(extension, 0, extension.capacity());
        session.replyWindow(DEFAULT_WINDOW);

        await(() -> sessionId != null);
    }

    private boolean isIdle()
    {
        return outstanding == 0;
    }

    private void await(
        BooleanSupplier condition)
    {
        if (!bench.pollUntil(condition) || failed)
        {
            final FrameCounter frames = peer.counter();

            throw new IllegalStateException("%s %s: outstanding=%d, peer begins=%d, datas=%d, flushes=%d, ends=%d, aborts=%d"
                .formatted(operation, failed ? "failed" : "did not complete", outstanding, frames.begins(),
                    frames.datas(), frames.flushes(), frames.ends(), frames.aborts()));
        }
    }

    private final class Lifecycle implements MessageConsumer
    {
        private final McpBeginExFW mcpBeginExRO = new McpBeginExFW();
        private final BeginFW beginRO = new BeginFW();

        @Override
        public void accept(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                final McpBeginExFW ex = mcpBeginExRO.tryWrap(begin.extension().buffer(),
                    begin.extension().offset(), begin.extension().limit());
                sessionId = ex != null ? ex.lifecycle().sessionId().asString() : null;
                break;
            case EndFW.TYPE_ID:
                session = null;
                break;
            case AbortFW.TYPE_ID:
            case ResetFW.TYPE_ID:
                failed = true;
                session = null;
                break;
            default:
                break;
            }
        }
    }

    /**
     * A tool call ends its request only after its reply has ended, as an mcp client does over a half-duplex
     * transmission, so the request is ended here once the reply has.
     */
    private final class Exchange implements MessageConsumer
    {
        private Client client;
        private final McpBeginExFW mcpBeginExRO = new McpBeginExFW();
        private final BeginFW beginRO = new BeginFW();
        private final DataFW dataRO = new DataFW();

        @Override
        public void accept(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                final McpBeginExFW ex = mcpBeginExRO.tryWrap(begin.extension().buffer(),
                    begin.extension().offset(), begin.extension().limit());
                if (ex != null && ex.kind() == McpBeginExFW.KIND_LIFECYCLE)
                {
                    replySessionId = ex.lifecycle().sessionId().asString();
                }
                break;
            case DataFW.TYPE_ID:
                if (capture)
                {
                    final DataFW data = dataRO.wrap(buffer, index, index + length);
                    if (data.length() > 0)
                    {
                        replyBody.putBytes(replyLength, data.payload().buffer(), data.payload().offset(), data.length());
                        replyLength += data.length();
                    }
                }
                break;
            case EndFW.TYPE_ID:
                if (halfDuplex)
                {
                    client.end();
                }
                outstanding--;
                idleExchanges.offer(this);
                break;
            case AbortFW.TYPE_ID:
            case ResetFW.TYPE_ID:
                failed = true;
                outstanding--;
                idleExchanges.offer(this);
                break;
            default:
                break;
            }
        }
    }
}
