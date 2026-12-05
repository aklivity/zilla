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
package io.aklivity.zilla.runtime.binding.kafka.internal.bench;

import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_STREAMS_BUFFER_CAPACITY;
import static io.aklivity.zilla.runtime.engine.test.EngineBench.DEFAULT_WINDOW;
import static java.util.concurrent.TimeUnit.MICROSECONDS;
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
import org.openjdk.jmh.annotations.OperationsPerInvocation;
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
import io.aklivity.zilla.runtime.engine.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.engine.test.EngineBench;
import io.aklivity.zilla.runtime.engine.test.EngineBench.Client;
import io.aklivity.zilla.specs.binding.kafka.internal.KafkaFunctions;

/**
 * Drives the {@code kafka} client binding, and so its shared connection pool, through the real engine against
 * a broker stub that answers each request after a fixed delay. Every operation is one
 * {@code InitProducerId} request, opened as an application stream into the client binding and completed when the
 * reply begins. All requests share the one pooled connection to the broker, the way the session setup requests of
 * many MQTT clients do.
 * <p>
 * {@code outstanding} is the size of a sliding window: that many requests are kept open at once. With a stub
 * delay of {@code D} microseconds, a connection that carries one request at a time completes at most
 * {@code 1 / D} requests per second however large the window, and a connection that carries the whole window
 * completes about {@code outstanding / D}. {@code stubDelayMicros=0} answers on the next poll and shows the
 * cost of the pool and the client binding with no waiting.
 * <p>
 * {@code produce} and {@code fetch} drive the same client binding through a meta stream and a produce or fetch stream
 * on one partition, so the binding resolves the broker and encodes and decodes the Produce, Fetch and Metadata
 * requests and the record batches itself; see {@link Producing} and {@link Fetching} for what an operation is.
 * <p>
 * The broker stub stands in for the TCP connection: the client binding's network stream is served by the stub
 * on the benchmark thread, so the engine, pool and client factory are the real ones and the socket is not.
 * Read {@code gc.alloc.rate.norm} (B/op) from the {@code gc} profiler.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(1)
@Warmup(iterations = 3, time = 2, timeUnit = SECONDS)
@Measurement(iterations = 5, time = 2, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class KafkaClientPoolBM
{
    private static final String CONFIGURATION = "io/aklivity/zilla/specs/binding/kafka/config/client.yaml";
    private static final int STREAMS_BUFFER_CAPACITY = 16 * 1024 * 1024;
    private static final int REQUESTS = 256;
    private static final int RECORDS = 256;

    @Benchmark
    @OperationsPerInvocation(REQUESTS)
    public void initProducerId(
        Requesting fixture)
    {
        fixture.run(REQUESTS);
    }

    @Benchmark
    @OperationsPerInvocation(RECORDS)
    public void produce(
        Producing fixture)
    {
        fixture.run(RECORDS);
    }

    @Benchmark
    @OperationsPerInvocation(RECORDS)
    public void fetch(
        Fetching fixture)
    {
        fixture.run(RECORDS);
    }

    /**
     * An application stream pair into the client binding for one topic partition: a meta stream that learns the
     * partition leader, and a produce or fetch stream opened with the leader's affinity, so the client binding
     * resolves the broker, opens its network streams and encodes the Kafka requests itself.
     */
    public abstract static class Streaming
    {
        private static final long LEADER_AFFINITY = 0xb1L;
        private static final long TIMEOUT_NANOS = SECONDS.toNanos(30L);

        EngineBench bench;
        KafkaBrokerStub stub;
        int kafkaTypeId;

        private boolean leaderKnown;

        void start(
            KafkaBrokerStub stub) throws Exception
        {
            this.stub = stub;

            bench = new EngineBench()
                .directory("target/zilla-bench")
                .external("net0")
                .configure(ENGINE_STREAMS_BUFFER_CAPACITY, STREAMS_BUFFER_CAPACITY)
                .start(CONFIGURATION);

            bench.newServer("net0", stub);
            kafkaTypeId = bench.labelId("kafka");

            final UnsafeBufferEx metaEx = new UnsafeBufferEx(KafkaFunctions.beginEx()
                .typeId(kafkaTypeId)
                .meta()
                    .topic("test")
                    .build()
                .build());

            final Client meta = bench.newClient(bench.bindingId("app0"),
                (msgTypeId, buffer, index, length) -> leaderKnown |= msgTypeId == DataFW.TYPE_ID);
            meta.begin(metaEx, 0, metaEx.capacity());
            meta.replyWindow(DEFAULT_WINDOW);

            await(() -> leaderKnown);
        }

        Client open(
            MessageConsumer reply,
            UnsafeBufferEx beginEx)
        {
            final Client client = bench.newClient(bench.bindingId("app0"), reply);
            client.begin(LEADER_AFFINITY, beginEx, 0, beginEx.capacity());
            client.replyWindow(DEFAULT_WINDOW);

            return client;
        }

        int poll()
        {
            return bench.poll() + stub.drain();
        }

        void await(
            BooleanSupplier condition)
        {
            final long deadline = System.nanoTime() + TIMEOUT_NANOS;

            while (!condition.getAsBoolean())
            {
                if (poll() == 0)
                {
                    checkDeadline(deadline, "timed out awaiting the broker");
                    Thread.onSpinWait();
                }
            }
        }

        void checkDeadline(
            long deadline,
            String message)
        {
            if (System.nanoTime() > deadline)
            {
                throw new IllegalStateException(message);
            }
        }

        void close() throws Exception
        {
            bench.close();
        }
    }

    /**
     * Operation {@code produce}: one record, sent as one {@code Produce} request, through the client binding.
     * The record is a data frame on an application produce stream; the client binding batches it, encodes the
     * {@code Produce v3} request with its record batch and checksum, and the broker stub answers with the
     * {@code Produce} response. The operation completes when the binding acknowledges the record with the reply flush
     * of the produce stream, which it sends once per response.
     * <p>
     * {@code outstanding} is the number of records kept in flight: with {@code 1} every record is its own request,
     * with more the binding batches the records that arrive while a request is pending.
     */
    @State(Scope.Benchmark)
    public static class Producing extends Streaming
    {
        private static final int CREDIT_RESERVE = 256;

        @Param({"100", "1024"})
        public int payloadBytes;

        @Param({"1", "16"})
        public int outstanding;

        @Param({"0"})
        public long stubDelayMicros;

        private UnsafeBufferEx payload;
        private UnsafeBufferEx dataEx;
        private Client producer;
        private long issued;
        private long acknowledged;

        @Setup(Level.Trial)
        public void init() throws Exception
        {
            payload = new UnsafeBufferEx(new byte[payloadBytes]);

            start(new KafkaBrokerStub(MICROSECONDS.toNanos(stubDelayMicros)));

            dataEx = new UnsafeBufferEx(KafkaFunctions.dataEx()
                .typeId(kafkaTypeId)
                .produce()
                    .timestamp(1_700_000_000_000L)
                    .build()
                .build());

            producer = open(this::onReply, new UnsafeBufferEx(KafkaFunctions.beginEx()
                .typeId(kafkaTypeId)
                .produce()
                    .topic("test")
                    .partition(0)
                    .build()
                .build()));

            await(() -> producer.initialCredit() >= payloadBytes + CREDIT_RESERVE);
        }

        @TearDown(Level.Trial)
        public void destroy() throws Exception
        {
            System.out.printf("broker requests=%d records=%d%n", stub.requests(), stub.producedRecords());
            close();
        }

        KafkaBrokerStub stub()
        {
            return stub;
        }

        long acknowledged()
        {
            return acknowledged;
        }

        void run(
            int records)
        {
            final long deadline = System.nanoTime() + SECONDS.toNanos(30L);
            final long target = acknowledged + records;

            while (acknowledged < target)
            {
                while (issued < target &&
                       issued - acknowledged < outstanding &&
                       producer.initialCredit() >= payloadBytes + CREDIT_RESERVE)
                {
                    producer.data(payload, 0, payloadBytes, dataEx, 0, dataEx.capacity());
                    issued++;
                }

                if (poll() == 0)
                {
                    checkDeadline(deadline, String.format("timed out, issued %d acknowledged %d of %d",
                        issued, acknowledged, target));
                    Thread.onSpinWait();
                }
            }
        }

        private void onReply(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case FlushFW.TYPE_ID:
                acknowledged += stub.pollAcknowledgedRecords();
                break;
            case ResetFW.TYPE_ID:
            case AbortFW.TYPE_ID:
                throw new IllegalStateException("produce stream closed");
            default:
                break;
            }
        }
    }

    /**
     * Operation {@code fetch}: one record, delivered to the application, through the client binding. The application
     * opens a fetch stream; the client binding encodes the {@code Fetch v5} request and decodes the response, a record
     * batch of {@code recordsPerBatch} records that the broker stub answers at once for whatever offset the request
     * asks, then requests the next batch. The operation is counted per record, as each record's data frame reaches the
     * application stream, so a batch is {@code recordsPerBatch} operations.
     */
    @State(Scope.Benchmark)
    public static class Fetching extends Streaming
    {
        @Param({"100", "1024"})
        public int payloadBytes;

        @Param({"1", "16"})
        public int recordsPerBatch;

        @Param({"0"})
        public long stubDelayMicros;

        private final DataFW dataRO = new DataFW();

        private long delivered;
        private long deliveredBytes;

        @Setup(Level.Trial)
        public void init() throws Exception
        {
            start(new KafkaBrokerStub(MICROSECONDS.toNanos(stubDelayMicros), recordsPerBatch, payloadBytes));

            open(this::onReply, new UnsafeBufferEx(KafkaFunctions.beginEx()
                .typeId(kafkaTypeId)
                .fetch()
                    .topic("test")
                    .partition(0, 0L)
                    .build()
                .build()));
        }

        @TearDown(Level.Trial)
        public void destroy() throws Exception
        {
            System.out.printf("broker requests=%d records=%d%n", stub.requests(), stub.fetchedRecords());
            close();
        }

        KafkaBrokerStub stub()
        {
            return stub;
        }

        long delivered()
        {
            return delivered;
        }

        long deliveredBytes()
        {
            return deliveredBytes;
        }

        void run(
            int records)
        {
            final long deadline = System.nanoTime() + SECONDS.toNanos(30L);
            final long target = delivered + records;

            while (delivered < target)
            {
                if (poll() == 0)
                {
                    checkDeadline(deadline, String.format("timed out, delivered %d of %d", delivered, target));
                    Thread.onSpinWait();
                }
            }
        }

        private void onReply(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case DataFW.TYPE_ID:
                delivered++;
                deliveredBytes += dataRO.wrap(buffer, index, index + length).payload().sizeof();
                break;
            case ResetFW.TYPE_ID:
            case AbortFW.TYPE_ID:
                throw new IllegalStateException("fetch stream closed");
            default:
                break;
            }
        }
    }

    @State(Scope.Benchmark)
    public static class Requesting
    {
        @Param({"1", "16", "64"})
        public int outstanding;

        @Param({"0", "1000"})
        public long stubDelayMicros;

        private final Queue<Request> idle = new ArrayDeque<>();

        private EngineBench bench;
        private KafkaBrokerStub stub;
        private long appId;
        private UnsafeBufferEx beginEx;
        private int completed;

        @Setup(Level.Trial)
        public void init() throws Exception
        {
            stub = new KafkaBrokerStub(MICROSECONDS.toNanos(stubDelayMicros));

            bench = new EngineBench()
                .directory("target/zilla-bench")
                .external("net0")
                .configure(ENGINE_STREAMS_BUFFER_CAPACITY, STREAMS_BUFFER_CAPACITY)
                .start(CONFIGURATION);

            bench.newServer("net0", stub);
            appId = bench.bindingId("app0");

            beginEx = new UnsafeBufferEx(KafkaFunctions.beginEx()
                .typeId(bench.labelId("kafka"))
                .initProducerId()
                    .producerId(-1)
                    .producerEpoch((short) -1)
                    .build()
                .build());
        }

        @TearDown(Level.Trial)
        public void destroy() throws Exception
        {
            System.out.printf("broker requests=%d maxPipelined=%d%n", stub.requests(), stub.maxPipelined());
            bench.close();
        }

        void run(
            int requests)
        {
            final Queue<Request> open = new ArrayDeque<>();
            final long deadline = System.nanoTime() + SECONDS.toNanos(30L);

            int issued = 0;
            completed = 0;

            while (completed < requests)
            {
                while (issued < requests && issued - completed < outstanding)
                {
                    open.add(open());
                    issued++;
                }

                int work = bench.poll();
                work += stub.drain();

                while (!open.isEmpty() && open.peek().replied)
                {
                    final Request request = open.remove();
                    request.client.end();
                    idle.offer(request);
                    completed++;
                }

                if (work == 0)
                {
                    if (System.nanoTime() > deadline)
                    {
                        throw new IllegalStateException("timed out, completed " + completed + " of " + requests);
                    }

                    Thread.onSpinWait();
                }
            }
        }

        private Request open()
        {
            Request request = idle.poll();

            if (request == null)
            {
                request = new Request();
            }

            request.replied = false;
            request.client = bench.newClient(appId, request);
            request.client.begin(beginEx, 0, beginEx.capacity());
            request.client.replyWindow(DEFAULT_WINDOW);

            return request;
        }

        private static final class Request implements MessageConsumer
        {
            private Client client;
            private boolean replied;

            @Override
            public void accept(
                int msgTypeId,
                DirectBufferEx buffer,
                int index,
                int length)
            {
                replied |= msgTypeId == BeginFW.TYPE_ID;
            }
        }
    }
}
