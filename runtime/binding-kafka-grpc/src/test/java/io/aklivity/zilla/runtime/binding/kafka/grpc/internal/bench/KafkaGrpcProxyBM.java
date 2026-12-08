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
package io.aklivity.zilla.runtime.binding.kafka.grpc.internal.bench;

import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_STREAMS_BUFFER_CAPACITY;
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

import io.aklivity.zilla.runtime.engine.test.EngineBench;
import io.aklivity.zilla.specs.binding.grpc.internal.GrpcFunctions;

/**
 * Drives the {@code kafka-grpc} {@code remote_server} through the real engine between a stub Kafka and a stub gRPC
 * application. {@link KafkaStub} answers the fetch stream the binding opens on the requests topic and delivers the
 * Kafka messages of each exchange as the {@code kafka} binding would, a message per request with the correlation
 * headers followed by the tombstone that ends the request stream; it also acknowledges the produce stream the binding
 * opens on the reply-to topic for each exchange. {@link GrpcStub} is the gRPC application and answers each stream the
 * way the scripts in {@code binding-kafka-grpc.spec} specify.
 * <p>
 * Each operation is one completed exchange: the Kafka messages of the request reach the application as a gRPC
 * request, and the operation completes when the gRPC response has been produced back to Kafka, ending with the
 * tombstone that carries the status. {@code unary} is one request and one response, {@code clientStream} three
 * requests and one response, {@code serverStream} one request and three responses and {@code bidiStream} three
 * requests, each answered by a response. {@code payload} is the size in bytes of the string in each message and
 * {@code inflight} the number of exchanges kept outstanding, so 1 measures the latency of one exchange.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(2)
@Warmup(iterations = 2, time = 2, timeUnit = SECONDS)
@Measurement(iterations = 3, time = 2, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class KafkaGrpcProxyBM
{
    private static final String CONFIGURATION = "io/aklivity/zilla/specs/binding/kafka/grpc/config/remote.server.rpc.yaml";
    private static final int STREAMS_BUFFER_CAPACITY = 16 * 1024 * 1024;
    private static final long TIMEOUT_NANOS = SECONDS.toNanos(10L);

    @Benchmark
    public void unary(
        UnaryFixture fixture)
    {
        fixture.complete();
    }

    @Benchmark
    public void clientStream(
        ClientStreamFixture fixture)
    {
        fixture.complete();
    }

    @Benchmark
    public void serverStream(
        ServerStreamFixture fixture)
    {
        fixture.complete();
    }

    @Benchmark
    public void bidiStream(
        BidiStreamFixture fixture)
    {
        fixture.complete();
    }

    @State(Scope.Benchmark)
    public static class UnaryFixture extends Fixture
    {
        public UnaryFixture()
        {
            super(Rpc.UNARY);
        }
    }

    @State(Scope.Benchmark)
    public static class ClientStreamFixture extends Fixture
    {
        public ClientStreamFixture()
        {
            super(Rpc.CLIENT_STREAM);
        }
    }

    @State(Scope.Benchmark)
    public static class ServerStreamFixture extends Fixture
    {
        public ServerStreamFixture()
        {
            super(Rpc.SERVER_STREAM);
        }
    }

    @State(Scope.Benchmark)
    public static class BidiStreamFixture extends Fixture
    {
        public BidiStreamFixture()
        {
            super(Rpc.BIDI_STREAM);
        }
    }

    public abstract static class Fixture
    {
        @Param({"128", "8192"})
        public int payload;

        @Param({"1", "32"})
        public int inflight;

        final Rpc rpc;

        EngineBench bench;
        byte[] message;
        KafkaStub kafka;
        GrpcStub grpc;

        Fixture(
            Rpc rpc)
        {
            this.rpc = rpc;
        }

        @Setup(Level.Trial)
        public void init() throws Exception
        {
            bench = new EngineBench()
                .directory("target/zilla-bench")
                .external("kafka0")
                .external("grpc0")
                .configure(ENGINE_STREAMS_BUFFER_CAPACITY, STREAMS_BUFFER_CAPACITY)
                .start(CONFIGURATION);

            message = GrpcFunctions.protobuf()
                .string(1, "x".repeat(payload))
                .build();

            kafka = new KafkaStub(bench.labelId("kafka"), rpc, message);
            grpc = new GrpcStub(bench.labelId("grpc"), rpc, message);
            bench.newServer("kafka0", kafka);
            bench.newServer("grpc0", grpc);

            await("fetch stream", kafka::fetching);

            for (int exchange = 0; exchange < inflight; exchange++)
            {
                kafka.request();
            }
        }

        @TearDown(Level.Trial)
        public void destroy() throws Exception
        {
            if (kafka != null && kafka.fetching())
            {
                await("outstanding exchanges", () -> kafka.completed() == inflight);
            }

            bench.close();
        }

        void complete()
        {
            await("exchange", () -> kafka.completed() != 0);

            kafka.take();
            kafka.request();
        }

        private void await(
            String what,
            BooleanSupplier condition)
        {
            final long deadline = System.nanoTime() + TIMEOUT_NANOS;

            while (!condition.getAsBoolean())
            {
                if (bench.poll() + kafka.pump() == 0)
                {
                    Thread.onSpinWait();
                }

                if (System.nanoTime() > deadline)
                {
                    throw new IllegalStateException(String.format(
                        "%s timed out, unexpected kafka %d grpc %d", what, kafka.unexpected(), grpc.unexpected()));
                }
            }
        }
    }

    public static void main(
        String[] args) throws RunnerException
    {
        final Options opt = new OptionsBuilder()
            .include(KafkaGrpcProxyBM.class.getSimpleName())
            .addProfiler("gc")
            .forks(1)
            .build();

        new Runner(opt).run();
    }
}
