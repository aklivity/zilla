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
package io.aklivity.zilla.runtime.binding.sse.internal.bench;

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

/**
 * Drives an sse server, speaking an http event stream request on its network side, through the real engine,
 * in front of an {@link EventPeer} that plays the application and publishes events. A {@code deliver}
 * operation is one event, with the id and type given by {@code event} and a payload of {@code size} bytes,
 * published by the application and received on the network; operations are pipelined {@value #PIPELINE} at a
 * time. A {@code subscribe} operation is one whole request for an event stream, with {@code headers} extra
 * request headers and a last event id when {@code lastId} is set, up to the stream being opened.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(3)
@Warmup(iterations = 5, time = 2, timeUnit = SECONDS)
@Measurement(iterations = 5, time = 2, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class SseServerBM
{
    private static final String CONFIGURATION = "io/aklivity/zilla/specs/binding/sse/config/server.when.yaml";
    private static final int STREAMS_BUFFER_CAPACITY = 16 * 1024 * 1024;
    private static final int PIPELINE = 64;
    private static final int WINDOW = 1024 * 1024;

    @Benchmark
    @OperationsPerInvocation(PIPELINE)
    public void deliver(
        Delivering fixture)
    {
        fixture.deliver();
    }

    @Benchmark
    public void subscribe(
        Subscribing fixture)
    {
        fixture.subscribe();
    }

    @State(Scope.Benchmark)
    public abstract static class Fixture implements MessageConsumer
    {
        private final DataFW dataRO = new DataFW();
        final BooleanSupplier hasReplied = this::replied;
        final BooleanSupplier hasOpened = this::opened;


        EngineBench bench;
        EventPeer peer;
        long netId;
        UnsafeBufferEx request;
        int begun;
        int started;
        long received;
        long expected;
        boolean failed;

        abstract String event();

        abstract int size();

        abstract UnsafeBufferEx request(
            int httpTypeId);

        void connect()
        {
        }

        void release()
        {
        }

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
                netId = bench.bindingId("net0");
                request = request(bench.labelId("http"));

                peer = new EventPeer(
                    new UnsafeBufferEx(new byte[0]),
                    SseWire.payload(size()),
                    SseWire.sseEvent(bench.labelId("sse"), event()));
                bench.newServer("app0", peer);

                connect();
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
            final int streams = peer.opened();
            final boolean aborted = failed;

            release();
            bench.close();

            if (aborted || streams == 0)
            {
                throw new IllegalStateException("requests did not reach the application: " + streams);
            }
        }

        Client open()
        {
            final Client client = bench.newClient(netId, this);

            client.begin(request, 0, request.capacity());
            client.end();
            client.replyWindow(WINDOW);
            started++;

            return client;
        }

        void await(
            BooleanSupplier condition)
        {
            if (!bench.pollUntil(condition) || failed)
            {
                throw new IllegalStateException("operation did not complete");
            }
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
                begun++;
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

        private boolean replied()
        {
            return received >= expected;
        }

        private boolean opened()
        {
            return begun == started;
        }
    }

    @State(Scope.Benchmark)
    public static class Delivering extends Fixture
    {
        @Param({"none", "id", "id+type"})
        public String event;

        @Param({"100", "1000", "10000"})
        public int size;

        private Client client;

        @Override
        String event()
        {
            return event;
        }

        @Override
        int size()
        {
            return size;
        }

        @Override
        UnsafeBufferEx request(
            int httpTypeId)
        {
            return SseWire.httpRequest(httpTypeId, 0, false);
        }

        @Override
        void connect()
        {
            client = open();
            await(hasOpened);
        }

        void deliver()
        {
            expected += (long) size * PIPELINE;

            peer.publish(PIPELINE);

            await(hasReplied);
        }

        @Override
        void release()
        {
            client.abort();
        }
    }

    @State(Scope.Benchmark)
    public static class Subscribing extends Fixture
    {
        @Param({"0", "10"})
        public int headers;

        @Param({"false", "true"})
        public boolean lastId;

        @Override
        String event()
        {
            return "none";
        }

        @Override
        int size()
        {
            return 0;
        }

        @Override
        UnsafeBufferEx request(
            int httpTypeId)
        {
            return SseWire.httpRequest(httpTypeId, headers, lastId);
        }

        void subscribe()
        {
            final Client client = open();

            await(hasOpened);

            client.abort();
        }
    }

    public static void main(
        String[] args) throws RunnerException
    {
        final Options opt = new OptionsBuilder()
            .include(SseServerBM.class.getSimpleName())
            .addProfiler("gc")
            .forks(1)
            .build();

        new Runner(opt).run();
    }
}
