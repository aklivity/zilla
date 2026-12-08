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
package io.aklivity.zilla.runtime.binding.grpc.internal.bench;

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
import io.aklivity.zilla.runtime.engine.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.engine.test.EngineBench;
import io.aklivity.zilla.runtime.engine.test.EngineBench.Client;
import io.aklivity.zilla.runtime.engine.test.Responder;
import io.aklivity.zilla.runtime.engine.test.Responder.Response;
import io.aklivity.zilla.runtime.engine.test.Responder.Trigger;

/**
 * Drives a grpc client, speaking grpc messages on application streams on its application side, through the
 * real engine, in front of a mock http server on its network side that replays a pre-built reply. Each {@code unary},
 * {@code serverStreaming} and {@code clientStreaming} operation is one whole rpc, sent and read to its end,
 * pipelined {@value #RPCS} at a time; a streaming rpc carries {@value #MESSAGES} messages in its streaming
 * direction. Each {@code bidirectional} operation is one message on a long-lived rpc that the server
 * echoes back, pipelined {@value #MESSAGES} at a time.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(3)
@Warmup(iterations = 5, time = 2, timeUnit = SECONDS)
@Measurement(iterations = 5, time = 2, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class GrpcClientBM
{
    private static final String CONFIGURATION = "io/aklivity/zilla/specs/binding/grpc/config/client.when.yaml";
    private static final int STREAMS_BUFFER_CAPACITY = 16 * 1024 * 1024;
    private static final int RPCS = 8;
    private static final int MESSAGES = 16;
    private static final int WINDOW = 1024 * 1024;

    @Benchmark
    @OperationsPerInvocation(RPCS)
    public void unary(
        Unary fixture)
    {
        fixture.exchange();
    }

    @Benchmark
    @OperationsPerInvocation(RPCS)
    public void serverStreaming(
        ServerStreaming fixture)
    {
        fixture.exchange();
    }

    @Benchmark
    @OperationsPerInvocation(RPCS)
    public void clientStreaming(
        ClientStreaming fixture)
    {
        fixture.exchange();
    }

    @Benchmark
    @OperationsPerInvocation(MESSAGES)
    public void bidirectional(
        Bidirectional fixture)
    {
        fixture.exchange();
    }

    @State(Scope.Benchmark)
    public abstract static class Fixture implements MessageConsumer
    {
        @Param({"100", "10000"})
        public int size;

        final BooleanSupplier replied = this::replied;

        EngineBench bench;
        Responder responder;
        UnsafeBufferEx request;
        UnsafeBufferEx message;
        long appId;
        int httpTypeId;
        int grpcTypeId;
        int ends;
        int started;
        long received;
        long expected;
        boolean failed;

        private final DataFW dataRO = new DataFW();

        abstract Responder responder();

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
                .external("net0")
                .configure(ENGINE_STREAMS_BUFFER_CAPACITY, STREAMS_BUFFER_CAPACITY)
                .start(CONFIGURATION);

            try
            {
                httpTypeId = bench.labelId("http");
                grpcTypeId = bench.labelId("grpc");
                appId = bench.bindingId("app0");
                request = GrpcWire.grpcRequest(grpcTypeId);
                message = new UnsafeBufferEx(GrpcWire.payload(size));

                responder = responder();
                bench.newServer("net0", responder);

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
            final int begins = responder.counter().begins();
            final boolean aborted = failed;

            release();
            bench.close();

            if (aborted || begins == 0)
            {
                throw new IllegalStateException("rpcs did not reach the network: " + begins);
            }
        }

        Client open()
        {
            final Client client = bench.newClient(appId, this);

            client.begin(request, 0, request.capacity());
            client.replyWindow(WINDOW);

            return client;
        }

        void send(
            Client client,
            int messages)
        {
            for (int index = 0; index < messages; index++)
            {
                client.send(message, 0, message.capacity());
            }
        }

        void await(
            BooleanSupplier condition)
        {
            if (!bench.pollUntil(condition) || failed)
            {
                throw new IllegalStateException("exchange did not complete");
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
            case DataFW.TYPE_ID:
                received += dataRO.wrap(buffer, index, index + length).length();
                break;
            case EndFW.TYPE_ID:
                ends++;
                break;
            case AbortFW.TYPE_ID:
            case ResetFW.TYPE_ID:
                failed = true;
                break;
            default:
                break;
            }
        }

        boolean replied()
        {
            return ends >= started && received >= expected;
        }
    }

    public abstract static class Rpc extends Fixture
    {
        abstract int requests();

        abstract int replies();

        void exchange()
        {
            for (int rpc = 0; rpc < RPCS; rpc++)
            {
                final Client client = open();

                send(client, requests());
                client.end();
                started++;
            }

            expected += (long) replies() * size * RPCS;

            await(replied);
        }

        Response reply(
            int messages)
        {
            final byte[][] sectionEx = new byte[messages][0];
            final byte[][] sectionPayload = new byte[messages][];
            for (int index = 0; index < messages; index++)
            {
                sectionPayload[index] = GrpcWire.framed(GrpcWire.payload(size));
            }

            return new Response(GrpcWire.httpResponse(httpTypeId), sectionEx, sectionPayload,
                GrpcWire.httpTrailers(httpTypeId), 0);
        }

        @Override
        Responder responder()
        {
            return new Responder(Trigger.END, reply(replies()));
        }
    }

    @State(Scope.Benchmark)
    public static class Unary extends Rpc
    {
        @Override
        int requests()
        {
            return 1;
        }

        @Override
        int replies()
        {
            return 1;
        }
    }

    @State(Scope.Benchmark)
    public static class ServerStreaming extends Rpc
    {
        @Override
        int requests()
        {
            return 1;
        }

        @Override
        int replies()
        {
            return MESSAGES;
        }
    }

    @State(Scope.Benchmark)
    public static class ClientStreaming extends Rpc
    {
        @Override
        int requests()
        {
            return MESSAGES;
        }

        @Override
        int replies()
        {
            return 1;
        }
    }

    @State(Scope.Benchmark)
    public static class Bidirectional extends Fixture
    {
        private Client client;

        @Override
        Responder responder()
        {
            final byte[] beginEx = GrpcWire.httpResponse(httpTypeId);
            final Response echo = new Response(beginEx, new byte[0][], new byte[0][], null, 0, true);

            return new Responder(WINDOW, Trigger.BEGIN, echo);
        }

        @Override
        void connect()
        {
            client = open();

            await(() -> responder.counter().windows() > 0);
        }

        @Override
        void release()
        {
            client.abort();
        }

        void exchange()
        {
            send(client, MESSAGES);

            expected += (long) MESSAGES * size;

            await(replied);
        }

        @Override
        boolean replied()
        {
            return received >= expected;
        }
    }

    public static void main(
        String[] args) throws RunnerException
    {
        final Options opt = new OptionsBuilder()
            .include(GrpcClientBM.class.getSimpleName())
            .addProfiler("gc")
            .forks(1)
            .build();

        new Runner(opt).run();
    }
}
