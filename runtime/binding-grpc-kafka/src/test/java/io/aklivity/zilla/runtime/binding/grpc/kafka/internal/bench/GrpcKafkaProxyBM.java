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
package io.aklivity.zilla.runtime.binding.grpc.kafka.internal.bench;

import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_STREAMS_BUFFER_CAPACITY;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.util.ArrayDeque;
import java.util.Queue;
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

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.engine.test.EngineBench;
import io.aklivity.zilla.runtime.engine.test.EngineBench.Client;
import io.aklivity.zilla.specs.binding.grpc.internal.GrpcFunctions;

/**
 * Drives the {@code grpc-kafka} proxy through the real engine between an application peer, which plays the part of
 * the {@code grpc} binding by opening a {@code grpc} stream with a begin extension and sending each request message
 * as a data frame, and a stub Kafka, {@link KafkaStub}, which answers the Kafka streams the way the produce and fetch
 * scripts in {@code binding-grpc-kafka.spec} specify. The routes are those of the spec configurations without the
 * guard, which a peer that does not authorize cannot satisfy.
 * <p>
 * {@code payload} is the size in bytes of the protobuf message, and {@code ackDelayMillis} the delay of every stub
 * answer. {@code inflight} is the number of operations kept outstanding, each time one completes the next begins.
 * <p>
 * Each {@code produceUnary} operation is one unary rpc routed with a {@code reply-to} topic: the request message is
 * produced with the correlation header, the stub acknowledges it and then answers the correlate stream, which the
 * proxy opens on the reply topic filtered by the correlation id, with the reply message. The operation completes when
 * the reply ends the rpc. Each {@code produceOneway} operation is one unary rpc routed without a {@code reply-to}
 * topic, which the proxy completes with an empty reply as soon as the request ends.
 * <p>
 * Each {@code fetchUnary} operation is one unary rpc routed to a fetch: the request has an empty message, the stub
 * delivers one message on the fetch stream, which the proxy appends the progress field to, and ends the stream once
 * the request has ended. Each {@code fetchStream} operation is one message delivered by the stub on one of
 * {@link #STREAMS} open server-streaming rpcs, taken in turn, and completes when the message arrives at the peer.
 * {@code filtered} selects the route with the key and header filters over the route without any filter.
 * <p>
 * Read {@code gc.alloc.rate.norm} (B/op) from the {@code gc} profiler for the allocation per operation.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(2)
@Warmup(iterations = 2, time = 2, timeUnit = SECONDS)
@Measurement(iterations = 3, time = 2, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class GrpcKafkaProxyBM
{
    static final int STREAMS = 16;

    private static final String CONFIG_PATH = "io/aklivity/zilla/runtime/binding/grpc/kafka/internal/bench/";
    private static final String PRODUCE_CONFIG = CONFIG_PATH + "produce.proxy.rpc.yaml";
    private static final String ONEWAY_CONFIG = CONFIG_PATH + "produce.proxy.rpc.oneway.yaml";
    private static final String FETCH_CONFIG = CONFIG_PATH + "fetch.proxy.rpc.yaml";
    private static final String FETCH_UNFILTERED_CONFIG = CONFIG_PATH + "fetch.proxy.rpc.unfiltered.yaml";
    private static final int STREAMS_BUFFER_CAPACITY = 16 * 1024 * 1024;
    private static final long TIMEOUT_NANOS = SECONDS.toNanos(10L);
    private static final String IDEMPOTENCY_PREFIX = "00000000-0000-0000-0000-";
    private static final int IDEMPOTENCY_DIGITS = 12;
    private static final int VARINT_ONE_BYTE_LIMIT = 128;
    private static final byte PROTOBUF_STRING_FIELD_ONE = 0x0a;

    @Benchmark
    public void produceUnary(
        UnaryProduceFixture fixture)
    {
        fixture.complete();
    }

    @Benchmark
    public void produceOneway(
        OnewayProduceFixture fixture)
    {
        fixture.complete();
    }

    @Benchmark
    public void fetchUnary(
        UnaryFetchFixture fixture)
    {
        fixture.complete();
    }

    @Benchmark
    public void fetchStream(
        StreamFetchFixture fixture)
    {
        fixture.complete();
    }

    public static void main(
        String[] args) throws RunnerException
    {
        final Options opt = new OptionsBuilder()
            .include(GrpcKafkaProxyBM.class.getSimpleName())
            .forks(0)
            .build();

        new Runner(opt).run();
    }

    static byte[] message(
        int size)
    {
        final int varintLength = size - 2 < VARINT_ONE_BYTE_LIMIT ? 1 : 2;
        final int length = size - 1 - varintLength;

        final byte[] message = new byte[size];
        message[0] = PROTOBUF_STRING_FIELD_ONE;
        if (varintLength == 1)
        {
            message[1] = (byte) length;
        }
        else
        {
            message[1] = (byte) (length | VARINT_ONE_BYTE_LIMIT);
            message[2] = (byte) (length >>> 7);
        }

        for (int i = 1 + varintLength; i < size; i++)
        {
            message[i] = 'x';
        }

        return message;
    }

    static int indexOf(
        byte[] array,
        byte[] pattern)
    {
        int index = -1;

        for (int offset = 0; index == -1 && offset + pattern.length <= array.length; offset++)
        {
            int length = 0;
            while (length < pattern.length && array[offset + length] == pattern[length])
            {
                length++;
            }

            if (length == pattern.length)
            {
                index = offset;
            }
        }

        return index;
    }

    public abstract static class Fixture
    {
        @Param({"16", "1024"})
        public int payload;

        @Param({"1", "64"})
        public int inflight;

        @Param({"0"})
        public long ackDelayMillis;

        final ReplyWindow replyWindow = new ReplyWindow();

        EngineBench bench;
        KafkaStub kafka;
        DirectBufferEx message;
        long grpcId;
        int grpcTypeId;

        void start(
            String configuration,
            boolean streaming) throws Exception
        {
            bench = new EngineBench()
                .directory("target/zilla-bench")
                .external("kafka0")
                .configure(ENGINE_STREAMS_BUFFER_CAPACITY, STREAMS_BUFFER_CAPACITY)
                .start(configuration);

            message = new UnsafeBufferEx(message(payload));
            kafka = new KafkaStub(bench.labelId("kafka"), ackDelayMillis, message, streaming);
            bench.newServer("kafka0", kafka);

            grpcId = bench.bindingId("grpc0");
            grpcTypeId = bench.labelId("grpc");
        }

        void stop() throws Exception
        {
            bench.close();
        }

        void await(
            BooleanSupplier condition,
            String description)
        {
            final long deadline = System.nanoTime() + TIMEOUT_NANOS;

            while (!condition.getAsBoolean())
            {
                if (bench.poll() + kafka.release() == 0)
                {
                    Thread.onSpinWait();
                }

                if (System.nanoTime() > deadline)
                {
                    throw new IllegalStateException(String.format(
                        "%s timed out, produced %d, fetching %d, unexpected kafka streams %d",
                        description, kafka.produced(), kafka.fetching(), kafka.unexpected()));
                }
            }
        }
    }

    public abstract static class UnaryFixture extends Fixture
    {
        private final Queue<Rpc> idle = new ArrayDeque<>();
        private final Queue<Rpc> completed = new ArrayDeque<>();
        private final BooleanSupplier completedAvailable = () -> !completed.isEmpty();

        private byte[] beginExTemplate;
        private DirectBufferEx request;
        private int idempotencyOffset;
        private long rpcCount;
        private int active;

        void open(
            byte[] beginEx,
            DirectBufferEx request)
        {
            this.beginExTemplate = beginEx;
            this.request = request;
            this.idempotencyOffset = indexOf(beginEx, IDEMPOTENCY_PREFIX.getBytes(UTF_8));

            if (idempotencyOffset != -1)
            {
                idempotencyOffset += IDEMPOTENCY_PREFIX.length();
            }

            for (int slot = 0; slot < inflight; slot++)
            {
                begin();
            }
        }

        void drain()
        {
            await(() -> completed.size() == active, "unary rpcs completed");
        }

        void complete()
        {
            await(completedAvailable, "rpc completed");

            idle.add(completed.poll());
            active--;
            begin();
        }

        private void begin()
        {
            Rpc rpc = idle.poll();

            if (rpc == null)
            {
                rpc = new Rpc(beginExTemplate);
            }

            active++;
            rpc.begin(bench.newClient(grpcId, rpc), ++rpcCount);
        }

        private final class Rpc implements MessageConsumer
        {
            private final byte[] beginExBytes;
            private final DirectBufferEx beginEx;

            private Client client;
            private boolean sent;

            private Rpc(
                byte[] template)
            {
                this.beginExBytes = template.clone();
                this.beginEx = new UnsafeBufferEx(beginExBytes);
            }

            private void begin(
                Client client,
                long number)
            {
                this.client = client;
                this.sent = false;

                if (idempotencyOffset != -1)
                {
                    long remaining = number;
                    for (int digit = IDEMPOTENCY_DIGITS - 1; digit >= 0; digit--)
                    {
                        beginExBytes[idempotencyOffset + digit] = (byte) ('0' + remaining % 10L);
                        remaining /= 10L;
                    }
                }

                client.begin(beginEx, 0, beginEx.capacity());
                replyWindow.open(client);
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
                case WindowFW.TYPE_ID:
                    if (!sent && client.initialCredit() >= request.capacity())
                    {
                        sent = true;
                        client.data(request, 0, request.capacity());
                        client.end();
                    }
                    break;
                case EndFW.TYPE_ID:
                    completed.add(this);
                    break;
                case AbortFW.TYPE_ID:
                case ResetFW.TYPE_ID:
                    throw new IllegalStateException(String.format(
                        "rpc rejected, unexpected kafka streams %d", kafka.unexpected()));
                default:
                    break;
                }
            }
        }
    }

    @State(Scope.Benchmark)
    public static class UnaryProduceFixture extends UnaryFixture
    {
        @Setup(Level.Trial)
        public void init() throws Exception
        {
            start(PRODUCE_CONFIG, false);

            open(GrpcFunctions.beginEx()
                .typeId(grpcTypeId)
                .scheme("http")
                .authority("localhost:8080")
                .service("example.EchoService")
                .method("EchoUnary")
                .metadataBase64("custom", "dGVzdA==")
                .metadata("idempotency-key", IDEMPOTENCY_PREFIX + "0".repeat(IDEMPOTENCY_DIGITS))
                .build(), message);
        }

        @TearDown(Level.Trial)
        public void destroy() throws Exception
        {
            drain();
            stop();
        }
    }

    @State(Scope.Benchmark)
    public static class OnewayProduceFixture extends UnaryFixture
    {
        @Setup(Level.Trial)
        public void init() throws Exception
        {
            start(ONEWAY_CONFIG, false);

            open(GrpcFunctions.beginEx()
                .typeId(grpcTypeId)
                .scheme("http")
                .authority("localhost:8080")
                .service("example.OnewayService")
                .method("OnewayUnary")
                .metadataBase64("custom", "dGVzdA==")
                .build(), message);
        }

        @TearDown(Level.Trial)
        public void destroy() throws Exception
        {
            drain();
            stop();
        }
    }

    @State(Scope.Benchmark)
    public static class UnaryFetchFixture extends UnaryFixture
    {
        @Param({"true"})
        public boolean filtered;

        @Setup(Level.Trial)
        public void init() throws Exception
        {
            start(filtered ? FETCH_CONFIG : FETCH_UNFILTERED_CONFIG, false);

            open(GrpcFunctions.beginEx()
                .typeId(grpcTypeId)
                .scheme("http")
                .authority("localhost:8080")
                .service("example.EchoService")
                .method("EchoUnary")
                .metadataBase64("custom", "dGVzdA==")
                .build(), new UnsafeBufferEx(new byte[0]));
        }

        @TearDown(Level.Trial)
        public void destroy() throws Exception
        {
            drain();
            stop();
        }
    }

    @State(Scope.Benchmark)
    public static class StreamFetchFixture extends Fixture
    {
        @Param({"true"})
        public boolean filtered;

        private final Fetcher[] fetchers = new Fetcher[STREAMS];

        private int requested;
        private int delivered;

        @Setup(Level.Trial)
        public void init() throws Exception
        {
            start(filtered ? FETCH_CONFIG : FETCH_UNFILTERED_CONFIG, true);

            final byte[] beginEx = GrpcFunctions.beginEx()
                .typeId(grpcTypeId)
                .scheme("http")
                .authority("localhost:8080")
                .service("example.EchoService")
                .method("EchoUnary")
                .metadataBase64("custom", "dGVzdA==")
                .build();
            final DirectBufferEx beginExView = new UnsafeBufferEx(beginEx);

            for (int stream = 0; stream < STREAMS; stream++)
            {
                fetchers[stream] = new Fetcher();
                fetchers[stream].begin(bench.newClient(grpcId, fetchers[stream]), beginExView);
            }

            await(() -> requested == STREAMS && kafka.fetching() == STREAMS, "fetch streams opened");

            for (int slot = 0; slot < inflight; slot++)
            {
                kafka.deliver();
            }
        }

        @TearDown(Level.Trial)
        public void destroy() throws Exception
        {
            stop();
        }

        void complete()
        {
            await(() -> delivered > 0, "message delivered");

            delivered--;
            kafka.deliver();
        }

        private final class Fetcher implements MessageConsumer
        {
            private Client client;
            private boolean sent;

            private void begin(
                Client client,
                DirectBufferEx beginEx)
            {
                this.client = client;

                client.begin(beginEx, 0, beginEx.capacity());
                replyWindow.open(client);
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
                case WindowFW.TYPE_ID:
                    if (!sent)
                    {
                        sent = true;
                        client.data(message, 0, 0);
                        client.end();
                        requested++;
                    }
                    break;
                case DataFW.TYPE_ID:
                    delivered++;
                    break;
                case BeginFW.TYPE_ID:
                    break;
                case AbortFW.TYPE_ID:
                case ResetFW.TYPE_ID:
                    throw new IllegalStateException(String.format(
                        "fetch stream rejected, unexpected kafka streams %d", kafka.unexpected()));
                default:
                    break;
                }
            }
        }
    }
}
