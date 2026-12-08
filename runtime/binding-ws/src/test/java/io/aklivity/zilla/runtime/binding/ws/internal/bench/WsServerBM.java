/*
 * Copyright 2021-2026 Aklivity Inc.
 *
 * Aklivity licenses this file to you under the Apache License,
 * version 2.0 (the "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at:
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations
 * under the License.
 */
package io.aklivity.zilla.runtime.binding.ws.internal.bench;

import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_STREAMS_BUFFER_CAPACITY;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.util.function.BooleanSupplier;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OperationsPerInvocation;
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

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.engine.test.EngineBench;
import io.aklivity.zilla.runtime.engine.test.EngineBench.Client;
import io.aklivity.zilla.runtime.engine.test.Responder;
import io.aklivity.zilla.runtime.engine.test.Responder.Response;
import io.aklivity.zilla.runtime.engine.test.Responder.Trigger;

/**
 * Drives a ws server, speaking RFC 6455 on its network side, through the real engine, in front of a mock
 * application that echoes every message back. Each operation is one masked websocket message, in
 * {@code fragments} frames, sent on a persistent connection and echoed back as unmasked frames; operations
 * are pipelined {@value #PIPELINE} at a time. {@code ping} sends a masked ping and reads the pong.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(3)
@Warmup(iterations = 5, time = 2, timeUnit = SECONDS)
@Measurement(iterations = 5, time = 2, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class WsServerBM
{
    private static final String CONFIGURATION = "io/aklivity/zilla/specs/binding/ws/config/server.yaml";
    private static final int STREAMS_BUFFER_CAPACITY = 16 * 1024 * 1024;
    private static final int PIPELINE = 16;
    private static final int PING_LENGTH = 125;
    private static final int PING_DATA_LENGTH = 125;
    private static final int WINDOW = 1024 * 1024;

    @Benchmark
    @OperationsPerInvocation(PIPELINE)
    public void echo(
        Messaging fixture)
    {
        fixture.exchange();
    }

    @Benchmark
    public void ping(
        Pinging fixture)
    {
        fixture.exchange();
    }

    @State(Scope.Benchmark)
    public abstract static class Fixture implements MessageConsumer
    {
        private final WsScanner scanner = new WsScanner();
        private final DataFW dataRO = new DataFW();
        private final BooleanSupplier replied = this::replied;

        private EngineBench bench;
        private Responder responder;
        private Client client;
        private UnsafeBufferEx request;
        private long messageBytes;
        private int messageFrames;
        private long expectedBytes;
        private int expectedFrames;
        private boolean opened;
        private boolean failed;

        abstract int opcode();

        abstract int payloadLength();

        abstract int fragments();

        abstract boolean control();

        abstract int pipeline();

        @Setup(Level.Trial)
        public void init() throws Exception
        {
            bench = new EngineBench()
                .directory("target/zilla-bench")
                .external("app0")
                .configure(ENGINE_STREAMS_BUFFER_CAPACITY, STREAMS_BUFFER_CAPACITY)
                .start(CONFIGURATION);

            try
            {
                final byte[] payload = WsWire.payload(opcode(), payloadLength());
                final byte[] message = WsWire.message(opcode(), payload, fragments(), true);

                if (control())
                {
                    final byte[] data = WsWire.payload(WsWire.BINARY, PING_DATA_LENGTH);
                    request = new UnsafeBufferEx(WsWire.concat(message, WsWire.message(WsWire.BINARY, data, 1, true)));
                    messageBytes = data.length;
                    messageFrames = 1;
                }
                else
                {
                    request = new UnsafeBufferEx(message);
                    messageBytes = payload.length;
                    messageFrames = 0;
                }

                final Response echo = new Response(new byte[0], new byte[0][], new byte[0][], null, 0, true);
                responder = new Responder(WINDOW, Trigger.BEGIN, echo);
                bench.newServer("app0", responder);

                client = bench.newClient(bench.bindingId("net0"), this);

                final UnsafeBufferEx handshake = WsWire.handshakeRequest(bench.labelId("http"));
                client.begin(handshake, 0, handshake.capacity());
                client.replyWindow(WINDOW);

                await(() -> opened);
            }
            catch (Exception | Error ex)
            {
                bench.close();
                throw ex;
            }
        }

        @TearDown(Level.Trial)
        public void destroy() throws Exception
        {
            final int datas = responder.counter().datas();
            final boolean aborted = failed;

            client.abort();
            bench.close();

            if (aborted || datas == 0)
            {
                throw new IllegalStateException("messages did not reach the application: datas=" + datas + " aborted=" + aborted);
            }
        }

        void exchange()
        {
            expectedBytes += messageBytes * pipeline();
            expectedFrames += messageFrames * pipeline();

            for (int message = 0; message < pipeline(); message++)
            {
                client.send(request, 0, request.capacity());
            }

            await(replied);
        }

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
                opened = true;
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                if (data.length() > 0)
                {
                    scanner.scan(data.payload().buffer(), data.payload().offset(), data.payload().limit());
                }
                break;
            case AbortFW.TYPE_ID:
            case ResetFW.TYPE_ID:
                failed = true;
                break;
            default:
                break;
            }
        }

        private boolean replied()
        {
            return scanner.payloadBytes() >= expectedBytes && scanner.controlFrames() >= expectedFrames;
        }

        private void await(
            BooleanSupplier condition)
        {
            if (!bench.pollUntil(condition) || failed)
            {
                throw new IllegalStateException("exchange did not complete");
            }
        }
    }

    @State(Scope.Benchmark)
    public static class Messaging extends Fixture
    {
        @Param({"text", "binary"})
        public String type;

        @Param({"125", "1000", "10000"})
        public int payload;

        @Param({"1", "4"})
        public int frames;

        @Override
        int opcode()
        {
            return "text".equals(type) ? WsWire.TEXT : WsWire.BINARY;
        }

        @Override
        int payloadLength()
        {
            return payload;
        }

        @Override
        int fragments()
        {
            return frames;
        }

        @Override
        boolean control()
        {
            return false;
        }

        @Override
        int pipeline()
        {
            return PIPELINE;
        }
    }

    @State(Scope.Benchmark)
    public static class Pinging extends Fixture
    {
        @Override
        int opcode()
        {
            return WsWire.PING;
        }

        @Override
        int payloadLength()
        {
            return PING_LENGTH;
        }

        @Override
        int fragments()
        {
            return 1;
        }

        @Override
        boolean control()
        {
            return true;
        }

        @Override
        int pipeline()
        {
            return 1;
        }
    }

    public static void main(
        String[] args) throws RunnerException
    {
        final Options opt = new OptionsBuilder()
            .include(WsServerBM.class.getSimpleName())
            .addProfiler("gc")
            .forks(1)
            .build();

        new Runner(opt).run();
    }
}
