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
package io.aklivity.zilla.runtime.binding.http.kafka.internal.bench;

import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_STREAMS_BUFFER_CAPACITY;
import static io.aklivity.zilla.runtime.engine.test.EngineBench.DEFAULT_WINDOW;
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

import io.aklivity.zilla.runtime.binding.http.kafka.internal.types.HttpHeaderFW;
import io.aklivity.zilla.runtime.binding.http.kafka.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.engine.test.EngineBench;
import io.aklivity.zilla.runtime.engine.test.EngineBench.Client;
import io.aklivity.zilla.specs.binding.http.internal.HttpFunctions;

/**
 * Drives the {@code http-kafka} proxy through the real engine between an {@code http} application peer and a stub
 * Kafka. The peer opens an {@code http} request stream the way the {@code http} binding does for each request, and
 * {@link KafkaStub} answers the Kafka merged stream that the proxy opens for it the way the scripts in
 * {@code binding-http-kafka.spec} specify. Each operation is one request that completes when the peer has received
 * the whole {@code http} response.
 * <p>
 * {@code produce} is a {@code PUT} with a body of {@code payload} bytes that the proxy produces to Kafka; the
 * response is the {@code 204} the proxy sends once Kafka has acknowledged the produce. {@code fetch} is a
 * {@code GET} that the proxy turns into a Kafka merged fetch with a key filter; {@link KafkaStub} delivers one
 * message of {@code payload} bytes and the response is the {@code 200} that carries it. {@code fetchFiltered} is a
 * {@code GET} on a route that adds a header filter to the key filter. {@code fetchIfNoneMatch} is a {@code GET}
 * with an {@code if-none-match} entity tag, which the proxy turns into the offsets to fetch from, and
 * {@code fetchPreferWait} is a {@code GET} with a {@code prefer: wait} preference.
 * <p>
 * {@code inflight} is the number of requests kept outstanding: each time one completes the next one begins, so the
 * proxy always has {@code inflight} requests in flight. An {@code inflight} of 1 measures the latency of one
 * request. {@code ackDelayMillis} delays every answer of the stub, which shows how Kafka latency changes the number
 * of requests pending at once.
 * <p>
 * Read {@code gc.alloc.rate.norm} (B/op) from the {@code gc} profiler for the allocation per request.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(3)
@Warmup(iterations = 5, time = 2, timeUnit = SECONDS)
@Measurement(iterations = 5, time = 2, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class HttpKafkaProxyBM
{
    private static final String CONFIGURATION = "io/aklivity/zilla/runtime/binding/http/kafka/internal/bench/proxy.yaml";
    private static final int STREAMS_BUFFER_CAPACITY = 16 * 1024 * 1024;
    private static final long TIMEOUT_NANOS = SECONDS.toNanos(10L);
    private static final String ITEM_ID = "92d0bf92-63e0-4cfc-ae73-71dee92d1544";
    private static final String ITEM_PATH = "/items/" + ITEM_ID;
    private static final String TENANT_ITEM_PATH = "/tenants/acme/items/" + ITEM_ID;
    private static final String CONTENT_TYPE = "application/json";
    private static final String ENTITY_TAG = "AQQABAIC/revision=42";
    private static final int WINDOW_BUFFER_CAPACITY = 256;
    private static final String PREFER_WAIT = "wait=86400";

    @Benchmark
    public void produce(
        ProduceFixture fixture)
    {
        fixture.complete();
    }

    @Benchmark
    public void fetch(
        FetchFixture fixture)
    {
        fixture.complete();
    }

    @Benchmark
    public void fetchFiltered(
        FetchFilteredFixture fixture)
    {
        fixture.complete();
    }

    @Benchmark
    public void fetchIfNoneMatch(
        FetchIfNoneMatchFixture fixture)
    {
        fixture.complete();
    }

    @Benchmark
    public void fetchPreferWait(
        FetchPreferWaitFixture fixture)
    {
        fixture.complete();
    }

    @State(Scope.Benchmark)
    public static class ProduceFixture extends Fixture
    {
        public ProduceFixture()
        {
            super("204", true);
        }

        @Override
        byte[] requestEx(
            int httpTypeId,
            int payload)
        {
            return HttpFunctions.beginEx()
                .typeId(httpTypeId)
                .header(":method", "PUT")
                .header(":scheme", "https")
                .header(":authority", "example.com:9090")
                .header(":path", ITEM_PATH)
                .header("content-type", CONTENT_TYPE)
                .header("content-length", Integer.toString(payload))
                .build();
        }
    }

    @State(Scope.Benchmark)
    public static class FetchFixture extends Fixture
    {
        public FetchFixture()
        {
            super("200", false);
        }

        @Override
        byte[] requestEx(
            int httpTypeId,
            int payload)
        {
            return get(httpTypeId, ITEM_PATH).build();
        }
    }

    @State(Scope.Benchmark)
    public static class FetchFilteredFixture extends Fixture
    {
        public FetchFilteredFixture()
        {
            super("200", false);
        }

        @Override
        byte[] requestEx(
            int httpTypeId,
            int payload)
        {
            return get(httpTypeId, TENANT_ITEM_PATH).build();
        }
    }

    @State(Scope.Benchmark)
    public static class FetchIfNoneMatchFixture extends Fixture
    {
        public FetchIfNoneMatchFixture()
        {
            super("200", false);
        }

        @Override
        byte[] requestEx(
            int httpTypeId,
            int payload)
        {
            return get(httpTypeId, ITEM_PATH).header("if-none-match", ENTITY_TAG).build();
        }
    }

    @State(Scope.Benchmark)
    public static class FetchPreferWaitFixture extends Fixture
    {
        public FetchPreferWaitFixture()
        {
            super("200", false);
        }

        @Override
        byte[] requestEx(
            int httpTypeId,
            int payload)
        {
            return get(httpTypeId, ITEM_PATH).header("prefer", PREFER_WAIT).build();
        }
    }

    private static HttpFunctions.HttpBeginExBuilder get(
        int httpTypeId,
        String path)
    {
        return HttpFunctions.beginEx()
            .typeId(httpTypeId)
            .header(":method", "GET")
            .header(":scheme", "https")
            .header(":authority", "example.com:9090")
            .header(":path", path);
    }

    public abstract static class Fixture
    {
        @Param({"16", "1024"})
        public int payload;

        @Param({"1", "64"})
        public int inflight;

        @Param({"0", "5"})
        public long ackDelayMillis;

        private final Queue<Exchange> completed = new ArrayDeque<>();
        private final BooleanSupplier completedAvailable = () -> !completed.isEmpty();
        private final HttpHeaderFW expectedStatus;
        private final boolean produces;

        private EngineBench bench;
        private KafkaStub kafka;
        private long httpId;
        private DirectBufferEx requestEx;
        private DirectBufferEx requestBody;
        private int responseBytes;

        Fixture(
            String status,
            boolean produces)
        {
            this.expectedStatus = new HttpHeaderFW.Builder()
                .wrap(new UnsafeBufferEx(new byte[64]), 0, 64)
                .name(":status").value(status)
                .build();
            this.produces = produces;
        }

        abstract byte[] requestEx(
            int httpTypeId,
            int payload);

        @Setup(Level.Trial)
        public void init() throws Exception
        {
            bench = new EngineBench()
                .directory("target/zilla-bench")
                .external("kafka0")
                .configure(ENGINE_STREAMS_BUFFER_CAPACITY, STREAMS_BUFFER_CAPACITY)
                .start(CONFIGURATION);

            kafka = new KafkaStub(bench.labelId("kafka"), ackDelayMillis, new UnsafeBufferEx(new byte[payload]));
            bench.newServer("kafka0", kafka);

            httpId = bench.bindingId("http0");
            requestEx = new UnsafeBufferEx(requestEx(bench.labelId("http"), payload));
            requestBody = produces ? new UnsafeBufferEx(new byte[payload]) : null;
            responseBytes = produces ? 0 : payload;

            for (int slot = 0; slot < inflight; slot++)
            {
                new Exchange().start();
            }
        }

        @TearDown(Level.Trial)
        public void destroy() throws Exception
        {
            bench.close();
        }

        public void complete()
        {
            final long deadline = System.nanoTime() + TIMEOUT_NANOS;

            while (completed.isEmpty())
            {
                if (bench.poll() + kafka.release() == 0)
                {
                    Thread.onSpinWait();
                }

                if (System.nanoTime() > deadline)
                {
                    throw new IllegalStateException(String.format(
                        "request timed out, unexpected kafka streams %d", kafka.unexpected()));
                }
            }

            completed.poll().start();
        }

        public long producedBytes()
        {
            return kafka.producedBytes();
        }

        public int unexpected()
        {
            return kafka.unexpected();
        }

        private final class Exchange implements MessageConsumer
        {
            private final BeginFW beginRO = new BeginFW();
            private final HttpBeginExFW httpBeginExRO = new HttpBeginExFW();
            private final WindowFW.Builder windowRW = new WindowFW.Builder();
            private final MutableDirectBufferEx windowBuffer = new UnsafeBufferEx(new byte[WINDOW_BUFFER_CAPACITY]);

            private Client client;
            private boolean statusMatched;
            private boolean requestSent;

            private void start()
            {
                client = bench.newClient(httpId, this);
                statusMatched = false;
                requestSent = false;

                client.begin(requestEx, 0, requestEx.capacity());
                doReplyWindow();

                if (!produces)
                {
                    client.end();
                }
            }

            private void doReplyWindow()
            {
                final WindowFW window = windowRW.wrap(windowBuffer, 0, windowBuffer.capacity())
                    .originId(client.originId())
                    .routedId(client.routedId())
                    .streamId(client.replyId())
                    .sequence(0L)
                    .acknowledge(0L)
                    .state(StreamState.openReply(StreamState.openInitial(0)))
                    .maximum(DEFAULT_WINDOW)
                    .budgetId(0L)
                    .padding(0)
                    .build();

                client.accept(window.typeId(), window.buffer(), window.offset(), window.sizeof());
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
                    final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                    final HttpBeginExFW httpBeginEx = begin.extension().get(httpBeginExRO::tryWrap);
                    statusMatched = httpBeginEx != null && httpBeginEx.headers().anyMatch(expectedStatus::equals);
                    break;
                case WindowFW.TYPE_ID:
                    if (!requestSent && produces && client.initialCredit() >= payload)
                    {
                        requestSent = true;
                        client.data(requestBody, 0, payload);
                        client.end();
                    }
                    break;
                case EndFW.TYPE_ID:
                    if (!statusMatched || client.replyBytes() != responseBytes)
                    {
                        throw new IllegalStateException(String.format(
                            "unexpected response, status matched %b, body %d bytes, unexpected kafka streams %d",
                            statusMatched, client.replyBytes(), kafka.unexpected()));
                    }
                    completed.add(this);
                    break;
                case AbortFW.TYPE_ID:
                case ResetFW.TYPE_ID:
                    throw new IllegalStateException(String.format(
                        "request rejected, unexpected kafka streams %d", kafka.unexpected()));
                default:
                    break;
                }
            }
        }
    }
}
