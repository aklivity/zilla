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
import io.aklivity.zilla.runtime.engine.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.engine.test.EngineBench;
import io.aklivity.zilla.runtime.engine.test.EngineBench.Client;

/**
 * Drives a ws client, speaking application streams on its application side, through the real engine, in front
 * of a {@link WsNetPeer} that plays the websocket server on the network side and echoes every frame back
 * unmasked. Each operation is one message, in {@code frames} data frames, sent on a persistent connection and
 * received again once echoed; operations are pipelined {@value #PIPELINE} at a time.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(3)
@Warmup(iterations = 5, time = 2, timeUnit = SECONDS)
@Measurement(iterations = 5, time = 2, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class WsClientBM
{
    private static final String CONFIGURATION = "io/aklivity/zilla/specs/binding/ws/config/client.yaml";
    private static final int STREAMS_BUFFER_CAPACITY = 16 * 1024 * 1024;
    private static final int PIPELINE = 16;
    private static final int WINDOW = 1024 * 1024;

    @Benchmark
    @OperationsPerInvocation(PIPELINE)
    public void echo(
        Messaging fixture)
    {
        fixture.exchange();
    }

    @State(Scope.Benchmark)
    public static class Messaging implements MessageConsumer
    {
        @Param({"text", "binary"})
        public String type;

        @Param({"125", "1000", "10000"})
        public int payload;

        @Param({"1", "4"})
        public int frames;

        private final DataFW dataRO = new DataFW();
        private final WindowFW windowRO = new WindowFW();
        private final BooleanSupplier replied = this::replied;
        private final BooleanSupplier credited = this::credited;

        private EngineBench bench;
        private WsNetPeer peer;
        private Client client;
        private UnsafeBufferEx body;
        private UnsafeBufferEx[] dataEx;
        private int[] offsets;
        private int[] lengths;
        private int padding;
        private int required;
        private long received;
        private long expected;
        private boolean opened;
        private boolean failed;

        @Setup(Level.Trial)
        public void init() throws Exception
        {
            bench = new EngineBench()
                .directory("target/zilla-bench")
                .external("net0")
                .configure(ENGINE_STREAMS_BUFFER_CAPACITY, STREAMS_BUFFER_CAPACITY)
                .start(CONFIGURATION);

            try
            {
                final int wsTypeId = bench.labelId("ws");
                final int opcode = "text".equals(type) ? WsWire.TEXT : WsWire.BINARY;

                body = new UnsafeBufferEx(WsWire.payload(opcode, payload));
                offsets = new int[frames];
                lengths = new int[frames];
                dataEx = new UnsafeBufferEx[frames];
                final int fragmentLength = Math.max(1, payload / frames);
                for (int fragment = 0; fragment < frames; fragment++)
                {
                    offsets[fragment] = fragment * fragmentLength;
                    final int limit = fragment == frames - 1 ? payload : offsets[fragment] + fragmentLength;
                    lengths[fragment] = limit - offsets[fragment];
                    dataEx[fragment] = WsWire.dataEx(wsTypeId,
                        (fragment == frames - 1 ? WsWire.FIN : 0) | (fragment == 0 ? opcode : WsWire.CONTINUATION));
                }

                peer = new WsNetPeer(bench.labelId("http"));
                bench.newServer("net0", peer);

                client = bench.newClient(bench.bindingId("app0"), this);

                final UnsafeBufferEx beginEx = WsWire.beginEx(wsTypeId);
                client.begin(beginEx, 0, beginEx.capacity());
                client.replyWindow(WINDOW);

                await(() -> opened && client.initialCredit() > 0);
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
            final int frames = peer.received();
            final boolean aborted = failed;

            client.abort();
            bench.close();

            if (aborted || frames == 0)
            {
                throw new IllegalStateException("messages did not reach the network: " + frames);
            }
        }

        void exchange()
        {
            expected += (long) payload * PIPELINE;

            for (int message = 0; message < PIPELINE; message++)
            {
                for (int fragment = 0; fragment < frames; fragment++)
                {
                    required = lengths[fragment] + padding;
                    await(credited);

                    client.data(body, offsets[fragment], lengths[fragment], dataEx[fragment], 0, dataEx[fragment].capacity());
                }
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
            case WindowFW.TYPE_ID:
                padding = windowRO.wrap(buffer, index, index + length).padding();
                break;
            case DataFW.TYPE_ID:
                received += dataRO.wrap(buffer, index, index + length).length();
                break;
            case AbortFW.TYPE_ID:
            case ResetFW.TYPE_ID:
                failed = true;
                break;
            default:
                break;
            }
        }

        private boolean credited()
        {
            return client.initialCredit() >= required;
        }

        private boolean replied()
        {
            return received >= expected;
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

    public static void main(
        String[] args) throws RunnerException
    {
        final Options opt = new OptionsBuilder()
            .include(WsClientBM.class.getSimpleName())
            .addProfiler("gc")
            .forks(1)
            .build();

        new Runner(opt).run();
    }
}
