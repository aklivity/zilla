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
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.engine.test.EngineBench;
import io.aklivity.zilla.runtime.engine.test.EngineBench.Client;

/**
 * Drives an mcp server, speaking MCP over HTTP on its network side, through the real engine, in front of a mock
 * application that accepts the session lifecycle and answers each request with a pre-built result. The session is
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
        private final BooleanSupplier hasCapacity = this::hasCapacity;
        private final BooleanSupplier isIdle = this::isIdle;

        private EngineBench bench;
        private McpApplicationStub application;
        private long netId;
        private int httpTypeId;
        private UnsafeBufferEx beginEx;
        private UnsafeBufferEx body;
        private int outstanding;
        private boolean failed;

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
            httpTypeId = bench.labelId("http");
            final int length = McpBenchMessages.length(payload);
            final boolean tools = "toolsCall".equals(operation);

            application = new McpApplicationStub(
                McpBenchMessages.lifecycleBeginEx(mcpTypeId),
                McpBenchMessages.resultBody(tools, length));
            bench.newServer("app0", application);

            netId = bench.bindingId("net0");

            final byte[] initialize = McpBenchMessages.INITIALIZE.getBytes(UTF_8);
            send(McpBenchMessages.requestBeginEx(httpTypeId, null, -1), initialize);
            await(isIdle);

            final byte[] initialized = McpBenchMessages.INITIALIZED.getBytes(UTF_8);
            send(McpBenchMessages.requestBeginEx(httpTypeId, McpBenchMessages.NET_SESSION_ID, -1), initialized);
            await(isIdle);

            final byte[] request = McpBenchMessages.requestBody(tools, length);
            beginEx = new UnsafeBufferEx(
                McpBenchMessages.requestBeginEx(httpTypeId, McpBenchMessages.NET_SESSION_ID, request.length));
            body = new UnsafeBufferEx(request);
        }

        @TearDown(Level.Trial)
        public void destroy() throws Exception
        {
            final int begins = application.counter().begins();

            shutdown();
            bench.close();

            if (begins < 2 || failed)
            {
                throw new IllegalStateException("requests did not reach the application: " + begins);
            }
        }

        private void shutdown()
        {
            final UnsafeBufferEx shutdownEx = new UnsafeBufferEx(McpBenchMessages.shutdownBeginEx(httpTypeId));

            await(isIdle);
            outstanding++;

            final Client client = bench.newClient(netId, reply);
            client.begin(shutdownEx, 0, shutdownEx.capacity());
            client.replyWindow(DEFAULT_WINDOW);
            client.end();

            await(isIdle);
        }

        void request()
        {
            await(hasCapacity);
            send(beginEx, body);
        }

        private void send(
            byte[] extension,
            byte[] payload)
        {
            send(new UnsafeBufferEx(extension), new UnsafeBufferEx(payload));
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

        private boolean hasCapacity()
        {
            return outstanding < inflight;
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
                throw new IllegalStateException("request %s: outstanding=%d, application begins=%d, ends=%d, aborts=%d"
                    .formatted(failed ? "failed" : "did not complete", outstanding, application.counter().begins(),
                        application.counter().ends(), application.counter().aborts()));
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
        return McpBenchMessages.NET_SESSION_ID;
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
