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
package io.aklivity.zilla.runtime.binding.sse.kafka.internal.bench;

import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_STREAMS_BUFFER_CAPACITY;
import static io.aklivity.zilla.runtime.engine.test.EngineBench.DEFAULT_WINDOW;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.util.ArrayDeque;
import java.util.Arrays;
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

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.engine.test.EngineBench;
import io.aklivity.zilla.runtime.engine.test.EngineBench.Client;
import io.aklivity.zilla.specs.binding.sse.internal.SseFunctions;

/**
 * Drives the {@code sse-kafka} proxy through the real engine between an application peer and a stub Kafka. The
 * application peer opens {@code sse} event streams on the path {@code /test}, which the proxy routes to a Kafka merged
 * fetch stream on the topic {@code test}, and {@link KafkaStub} answers the Kafka streams the way the scripts in
 * {@code binding-sse-kafka.spec} specify.
 * <p>
 * Each {@code deliver} operation is one message delivered as one event: the stub sends the message on the fetch stream
 * of one of {@code subscribers} open event streams and the operation completes when the event reaches that stream. The
 * streams are opened before measurement starts, so the benchmark measures steady-state delivery and not the opening of
 * a stream. {@code inflight} is the number of messages kept outstanding, {@code payload} the message size in bytes and
 * {@code eventId} the event id the proxy encodes: {@code progress} for the fetch progress alone, {@code etag} for the
 * progress and the {@code etag} header of the message, and {@code key} for the {@code event.id} configuration that
 * encodes the key and the etag. {@code ackDelayMillis} delays every answer of the stub.
 * <p>
 * Each {@code handshake} operation is one event stream that is established, which is the reply begin reaching the
 * peer, and then ended so that its Kafka stream closes. {@code depth} is the number of handshakes kept outstanding.
 * {@code mode} selects the stream that is opened: {@code plain} with no filters, {@code filters} for the route that adds
 * a key and header filter to the Kafka stream, and {@code resume} for a stream that carries a last event id, which
 * the proxy turns into the partition offsets that the Kafka stream resumes from.
 * <p>
 * Read {@code gc.alloc.rate.norm} (B/op) from the {@code gc} profiler for the allocation per operation.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(3)
@Warmup(iterations = 5, time = 2, timeUnit = SECONDS)
@Measurement(iterations = 5, time = 2, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class SseKafkaProxyBM
{
    private static final String CONFIGURATION_ROOT = "io/aklivity/zilla/specs/binding/sse/kafka/config/";
    private static final String CONFIGURATION = "proxy.with.topic.yaml";
    private static final String KEY_CONFIGURATION = "proxy.with.topic.and.event.id.yaml";
    private static final String FILTERS_CONFIGURATION = "proxy.with.topic.and.filters.yaml";
    private static final int STREAMS_BUFFER_CAPACITY = 16 * 1024 * 1024;
    private static final long TIMEOUT_NANOS = SECONDS.toNanos(10L);
    private static final String LAST_EVENT_ID = "AQQABAIC/revision=42";

    @Benchmark
    public void deliver(
        DeliverFixture fixture)
    {
        fixture.complete();
    }

    @Benchmark
    public void handshake(
        HandshakeFixture fixture)
    {
        fixture.complete();
    }

    @State(Scope.Benchmark)
    public static class DeliverFixture
    {
        @Param({"1000"})
        public int subscribers;

        @Param({"1", "256"})
        public int inflight;

        @Param({"16", "1024"})
        public int payload;

        @Param({"progress", "etag", "key"})
        public String eventId;

        @Param({"0"})
        public long ackDelayMillis;

        private final Events events = new Events();

        private EngineBench bench;
        private KafkaStub kafka;
        private long delivered;
        private long begun;

        @Setup(Level.Trial)
        public void init() throws Exception
        {
            bench = new EngineBench()
                .directory("target/zilla-bench")
                .external("kafka0")
                .configure(ENGINE_STREAMS_BUFFER_CAPACITY, STREAMS_BUFFER_CAPACITY)
                .start(CONFIGURATION_ROOT + ("key".equals(eventId) ? KEY_CONFIGURATION : CONFIGURATION));

            kafka = new KafkaStub(bench.labelId("kafka"), ackDelayMillis);
            bench.newServer("kafka0", kafka);

            final byte[] message = new byte[payload];
            Arrays.fill(message, (byte) 'x');
            kafka.message(new UnsafeBufferEx(message), !"progress".equals(eventId));

            final DirectBufferEx beginEx = beginEx(bench, null);
            final long sseId = bench.bindingId("sse0");

            for (int subscriber = 0; subscriber < subscribers; subscriber++)
            {
                final Client client = bench.newClient(sseId, events);
                client.begin(beginEx, 0, beginEx.capacity());
                client.replyWindow(DEFAULT_WINDOW);
            }

            await(bench, kafka, () -> begun == subscribers, "event streams established");

            for (int slot = 0; slot < inflight; slot++)
            {
                kafka.deliver();
            }
        }

        @TearDown(Level.Trial)
        public void destroy() throws Exception
        {
            bench.close();
        }

        void complete()
        {
            await(bench, kafka, () -> delivered > 0L, "event delivered");

            delivered--;
            kafka.deliver();
        }

        void run(
            int operations)
        {
            for (int operation = 0; operation < operations; operation++)
            {
                complete();
            }
        }

        KafkaStub stub()
        {
            return kafka;
        }

        private final class Events implements MessageConsumer
        {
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
                    delivered++;
                    break;
                case AbortFW.TYPE_ID:
                case ResetFW.TYPE_ID:
                    throw new IllegalStateException(String.format(
                        "event stream rejected, unexpected kafka streams %d", kafka.unexpected()));
                default:
                    break;
                }
            }
        }
    }

    @State(Scope.Benchmark)
    public static class HandshakeFixture
    {
        @Param({"1", "64"})
        public int depth;

        @Param({"plain", "filters", "resume"})
        public String mode;

        @Param({"0"})
        public long ackDelayMillis;

        private final Queue<Handshake> established = new ArrayDeque<>();
        private final Queue<Handshake> idle = new ArrayDeque<>();

        private EngineBench bench;
        private KafkaStub kafka;
        private long sseId;
        private DirectBufferEx beginEx;

        @Setup(Level.Trial)
        public void init() throws Exception
        {
            bench = new EngineBench()
                .directory("target/zilla-bench")
                .external("kafka0")
                .configure(ENGINE_STREAMS_BUFFER_CAPACITY, STREAMS_BUFFER_CAPACITY)
                .start(CONFIGURATION_ROOT + ("filters".equals(mode) ? FILTERS_CONFIGURATION : CONFIGURATION));

            kafka = new KafkaStub(bench.labelId("kafka"), ackDelayMillis);
            bench.newServer("kafka0", kafka);

            sseId = bench.bindingId("sse0");
            beginEx = beginEx(bench, "resume".equals(mode) ? LAST_EVENT_ID : null);

            for (int handshake = 0; handshake < depth; handshake++)
            {
                begin();
            }
        }

        @TearDown(Level.Trial)
        public void destroy() throws Exception
        {
            bench.close();
        }

        void complete()
        {
            await(bench, kafka, () -> !established.isEmpty(), "event stream established");

            final Handshake handshake = established.poll();

            handshake.end();
            begin();
        }

        void run(
            int operations)
        {
            for (int operation = 0; operation < operations; operation++)
            {
                complete();
            }
        }

        KafkaStub stub()
        {
            return kafka;
        }

        private void begin()
        {
            Handshake handshake = idle.poll();

            if (handshake == null)
            {
                handshake = new Handshake();
            }

            handshake.begin(bench.newClient(sseId, handshake));
        }

        private final class Handshake implements MessageConsumer
        {
            private Client client;

            private void begin(
                Client client)
            {
                this.client = client;

                client.begin(beginEx, 0, beginEx.capacity());
                client.replyWindow(DEFAULT_WINDOW);
            }

            private void end()
            {
                client.end();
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
                    established.add(this);
                    break;
                case EndFW.TYPE_ID:
                    idle.add(this);
                    break;
                case AbortFW.TYPE_ID:
                case ResetFW.TYPE_ID:
                    throw new IllegalStateException(String.format(
                        "event stream rejected, unexpected kafka streams %d", kafka.unexpected()));
                default:
                    break;
                }
            }
        }
    }

    private static DirectBufferEx beginEx(
        EngineBench bench,
        String lastId)
    {
        return new UnsafeBufferEx(SseFunctions.beginEx()
            .typeId(bench.labelId("sse"))
            .scheme("http")
            .authority("localhost:8080")
            .path("/test")
            .lastId(lastId)
            .build());
    }

    private static void await(
        EngineBench bench,
        KafkaStub kafka,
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
                    "%s timed out, unexpected kafka streams %d", description, kafka.unexpected()));
            }
        }
    }
}
