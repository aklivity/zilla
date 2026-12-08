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
package io.aklivity.zilla.runtime.binding.mcp.internal.bench;

import static io.aklivity.zilla.runtime.binding.mcp.internal.McpConfigurationTest.MCP_SERVER_NAME_NAME;
import static io.aklivity.zilla.runtime.binding.mcp.internal.McpConfigurationTest.MCP_SERVER_VERSION_NAME;
import static io.aklivity.zilla.runtime.binding.mcp.internal.McpConfigurationTest.MCP_SESSION_ID_NAME;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_STREAMS_BUFFER_CAPACITY;
import static io.aklivity.zilla.runtime.engine.test.EngineBench.DEFAULT_WINDOW;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.util.Arrays;
import java.util.function.BooleanSupplier;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.Warmup;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.RunnerException;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;

import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.McpBeginExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.engine.test.EngineBench;
import io.aklivity.zilla.runtime.engine.test.EngineBench.Client;
import io.aklivity.zilla.runtime.engine.test.Responder;
import io.aklivity.zilla.runtime.engine.test.Responder.Response;
import io.aklivity.zilla.runtime.engine.test.Responder.Trigger;

/**
 * Drives an mcp server, speaking MCP over HTTP on its network side, through the real engine, in front of a mock
 * application that accepts the session lifecycle and replays a pre-built result for each request. The session is
 * initialized before measurement starts. Each {@code request} operation sends one {@code tools/call} or
 * {@code resources/read} request, with arguments or a result of {@code payload} bytes, and completes once the
 * JSON-RPC response has arrived with status 200. The operation waits only until fewer than {@code inflight}
 * requests are outstanding, so {@code inflight} requests are in flight at steady state.
 * <p>
 * Read {@code gc.alloc.rate.norm} (B/op) from the {@code gc} profiler for the allocation per request.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(3)
@Warmup(iterations = 5, time = 2, timeUnit = SECONDS)
@Measurement(iterations = 5, time = 2, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class McpServerBM
{
    private static final String CONFIGURATION = "io/aklivity/zilla/specs/binding/mcp/config/server.yaml";
    private static final int STREAMS_BUFFER_CAPACITY = 16 * 1024 * 1024;
    private static final String NET_SESSION_ID = "5ca1ab1e-c0de-4a11-b0a7-000100000000";
    private static final String APP_SESSION_ID = "5ca1ab1e-c0de-4a11-5e55-000100000000";
    private static final int SMALL_LENGTH = 64;
    private static final int LARGE_LENGTH = 10_000;
    private static final String INITIALIZE =
        "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-11-25\"," +
        "\"capabilities\":{},\"clientInfo\":{\"name\":\"bench\",\"version\":\"1.0\"}}}";
    private static final String INITIALIZED = "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}";

    @Benchmark
    public void request(
        Exchanging fixture)
    {
        fixture.request();
    }

    @State(Scope.Benchmark)
    public static class Exchanging
    {
        @Param({"toolsCall", "resourcesRead"})
        public String operation;

        @Param({"small", "10k"})
        public String payload;

        @Param({"1", "16"})
        public int inflight;

        private final Reply reply = new Reply();

        private EngineBench bench;
        private Responder requests;
        private long netId;
        private UnsafeBufferEx beginEx;
        private UnsafeBufferEx body;
        private int outstanding;
        private boolean failed;
        private final BooleanSupplier hasCapacity = () -> outstanding < inflight;
        private final BooleanSupplier isIdle = () -> outstanding == 0;

        @Setup(Level.Trial)
        public void init() throws Exception
        {
            bench = new EngineBench()
                .directory("target/zilla-bench")
                .external("app0")
                .configure(ENGINE_STREAMS_BUFFER_CAPACITY, STREAMS_BUFFER_CAPACITY)
                .configure(MCP_SESSION_ID_NAME, "%s::sessionId".formatted(McpServerBM.class.getName()))
                .configure(MCP_SERVER_NAME_NAME, "zilla")
                .configure(MCP_SERVER_VERSION_NAME, "1.0")
                .start(CONFIGURATION);

            final int mcpTypeId = bench.labelId("mcp");
            final int httpTypeId = bench.labelId("http");
            final int length = "small".equals(payload) ? SMALL_LENGTH : LARGE_LENGTH;
            final boolean tools = "toolsCall".equals(operation);

            final Responder lifecycle = new Responder(Trigger.BEGIN, new Response(
                lifecycleBeginEx(mcpTypeId), new byte[0][], new byte[0][], null, 0));
            requests = new Responder(Trigger.END, new Response(
                new byte[0],
                new byte[][] { new byte[0] },
                new byte[][] { resultBody(tools, length) },
                new byte[0],
                0));
            bench.newServer("app0", dispatch(mcpTypeId, lifecycle, requests));

            netId = bench.bindingId("net0");

            final byte[] initialize = INITIALIZE.getBytes(UTF_8);
            send(requestBeginEx(httpTypeId, null, initialize.length, false), new UnsafeBufferEx(initialize));
            await(isIdle);

            final byte[] initialized = INITIALIZED.getBytes(UTF_8);
            send(requestBeginEx(httpTypeId, NET_SESSION_ID, initialized.length, false), new UnsafeBufferEx(initialized));
            await(isIdle);

            final byte[] request = requestBody(tools, length);
            beginEx = new UnsafeBufferEx(requestBeginEx(httpTypeId, NET_SESSION_ID, request.length, true));
            body = new UnsafeBufferEx(request);
        }

        @TearDown(Level.Trial)
        public void destroy() throws Exception
        {
            final int begins = requests.counter().begins();

            bench.close();

            if (begins == 0 || failed)
            {
                throw new IllegalStateException("requests did not reach the application: " + begins);
            }
        }

        void request()
        {
            await(hasCapacity);
            send(beginEx, body);
        }

        private void send(
            DirectBufferEx extension,
            DirectBufferEx payload)
        {
            outstanding++;

            final Client client = bench.newClient(netId, reply);
            client.begin(extension, 0, extension.capacity());
            client.replyWindow(DEFAULT_WINDOW);
            client.send(payload, 0, payload.capacity());
            client.end();
        }

        private void send(
            byte[] extension,
            DirectBufferEx payload)
        {
            send(new UnsafeBufferEx(extension), payload);
        }

        private void await(
            BooleanSupplier condition)
        {
            if (!bench.pollUntil(condition) || failed)
            {
                throw new IllegalStateException("request did not complete");
            }
        }

        private final class Reply implements MessageConsumer
        {
            private final HttpBeginExFW httpBeginExRO = new HttpBeginExFW();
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
                    final HttpBeginExFW ex = httpBeginExRO.tryWrap(begin.extension().buffer(),
                        begin.extension().offset(), begin.extension().limit());
                    failed |= ex == null || ex.headers().matchFirst(h -> ":status".equals(h.name().asString()) &&
                        h.value().asString().startsWith("20")) == null;
                    break;
                case EndFW.TYPE_ID:
                    outstanding--;
                    break;
                case AbortFW.TYPE_ID:
                case ResetFW.TYPE_ID:
                    failed = true;
                    outstanding--;
                    break;
                default:
                    break;
                }
            }
        }
    }

    public static String sessionId(
        long affinity)
    {
        return NET_SESSION_ID;
    }

    private static BindingHandler dispatch(
        int mcpTypeId,
        Responder lifecycle,
        Responder requests)
    {
        final McpBeginExFW mcpBeginExRO = new McpBeginExFW();
        final BeginFW beginRO = new BeginFW();

        return (msgTypeId, buffer, index, length, sender) ->
        {
            final BeginFW begin = beginRO.wrap(buffer, index, index + length);
            final McpBeginExFW ex = mcpBeginExRO.tryWrap(begin.extension().buffer(),
                begin.extension().offset(), begin.extension().limit());
            final Responder responder = ex != null && ex.kind() == McpBeginExFW.KIND_LIFECYCLE ? lifecycle : requests;

            return responder.newStream(msgTypeId, buffer, index, length, sender);
        };
    }

    private static byte[] lifecycleBeginEx(
        int mcpTypeId)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[256]);
        final McpBeginExFW beginEx = new McpBeginExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(mcpTypeId)
            .lifecycle(l -> l.sessionId(APP_SESSION_ID))
            .build();

        return Arrays.copyOf(buffer.byteArray(), beginEx.sizeof());
    }

    private static byte[] requestBeginEx(
        int httpTypeId,
        String sessionId,
        int contentLength,
        boolean sized)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);
        final HttpBeginExFW.Builder builder = new HttpBeginExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(httpTypeId)
            .headersItem(h -> h.name(":method").value("POST"))
            .headersItem(h -> h.name(":scheme").value("http"))
            .headersItem(h -> h.name(":authority").value("localhost:8080"))
            .headersItem(h -> h.name(":path").value("/mcp"))
            .headersItem(h -> h.name("content-type").value("application/json"))
            .headersItem(h -> h.name("accept").value("application/json, text/event-stream"))
            .headersItem(h -> h.name("mcp-protocol-version").value("2025-11-25"));

        if (sessionId != null)
        {
            builder.headersItem(h -> h.name("mcp-session-id").value(sessionId));
        }

        if (sized)
        {
            builder.headersItem(h -> h.name("content-length").value(Integer.toString(contentLength)));
        }

        final HttpBeginExFW beginEx = builder.build();

        return Arrays.copyOf(buffer.byteArray(), beginEx.sizeof());
    }

    private static byte[] requestBody(
        boolean tools,
        int length)
    {
        final String text = "x".repeat(length);

        return (tools
            ? "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{\"name\":\"get_weather\"," +
                "\"arguments\":{\"location\":\"%s\"}}}"
            : "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"resources/read\",\"params\":{\"uri\":\"file:///data/%s\"}}")
            .formatted(text).getBytes(UTF_8);
    }

    private static byte[] resultBody(
        boolean tools,
        int length)
    {
        final String text = "y".repeat(length);

        return (tools
            ? "{\"content\":[{\"type\":\"text\",\"text\":\"%s\"}],\"isError\":false}"
            : "{\"contents\":[{\"uri\":\"file:///data/readme.txt\",\"mimeType\":\"text/plain\",\"text\":\"%s\"}]}")
            .formatted(text).getBytes(UTF_8);
    }

    public static void main(
        String[] args) throws RunnerException
    {
        final Options opt = new OptionsBuilder()
            .include(McpServerBM.class.getSimpleName())
            .addProfiler("gc")
            .forks(1)
            .build();

        new Runner(opt).run();
    }
}
