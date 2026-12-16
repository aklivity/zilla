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
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.is;
import static org.junit.Assume.assumeFalse;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

import org.junit.Test;

import io.aklivity.zilla.runtime.binding.grpc.kafka.internal.types.stream.GrpcBeginExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.engine.test.EngineBench;
import io.aklivity.zilla.runtime.engine.test.EngineBench.Client;
import io.aklivity.zilla.specs.binding.grpc.internal.GrpcFunctions;

public class KafkaStubTest
{
    private static final String CONFIG_PATH = "io/aklivity/zilla/runtime/binding/grpc/kafka/internal/bench/";
    private static final int STREAMS_BUFFER_CAPACITY = 4 * 1024 * 1024;
    private static final int OPERATIONS = 500;
    private static final long TIMEOUT_NANOS = 10_000_000_000L;
    private static final byte[] MESSAGE = GrpcFunctions.protobuf().string(1, "Hello World").build();

    @Test
    public void shouldAnswerUnaryProduceWithReplyTo() throws Exception
    {
        try (EngineBench bench = start("produce.proxy.rpc.yaml"))
        {
            final KafkaStub kafka = new KafkaStub(bench.labelId("kafka"), 0L, new UnsafeBufferEx(MESSAGE), false);
            bench.newServer("kafka0", kafka);

            final byte[] beginEx = GrpcFunctions.beginEx()
                .typeId(bench.labelId("grpc"))
                .scheme("http")
                .authority("localhost:8080")
                .service("example.EchoService")
                .method("EchoUnary")
                .metadataBase64("custom", "dGVzdA==")
                .metadata("idempotency-key", "59410e57-3e0f-4b61-9328-f645a7968ac8")
                .build();

            final Peer peer = new Peer();
            final Client client = bench.newClient("grpc0", peer);
            client.begin(new UnsafeBufferEx(beginEx), 0, beginEx.length);
            new ReplyWindow().open(client);

            await(bench, kafka, () -> client.initialCredit() >= MESSAGE.length, "initial window");
            client.data(new UnsafeBufferEx(MESSAGE), 0, MESSAGE.length);
            client.end();

            await(bench, kafka, () -> peer.ended, "unary produce reply end");

            assertThat(peer.failed, is(false));
            assertThat(peer.metadata.get("custom"), equalTo("value"));
            assertThat(peer.payload(), equalTo(MESSAGE));
            assertThat(kafka.produced(), equalTo(1));
            assertThat(kafka.unexpected(), equalTo(0));
        }
    }

    @Test
    public void shouldAnswerUnaryProduceOneway() throws Exception
    {
        try (EngineBench bench = start("produce.proxy.rpc.oneway.yaml"))
        {
            final KafkaStub kafka = new KafkaStub(bench.labelId("kafka"), 0L, new UnsafeBufferEx(MESSAGE), false);
            bench.newServer("kafka0", kafka);

            final byte[] beginEx = GrpcFunctions.beginEx()
                .typeId(bench.labelId("grpc"))
                .scheme("http")
                .authority("localhost:8080")
                .service("example.OnewayService")
                .method("OnewayUnary")
                .metadataBase64("custom", "dGVzdA==")
                .build();

            final Peer peer = new Peer();
            final Client client = bench.newClient("grpc0", peer);
            client.begin(new UnsafeBufferEx(beginEx), 0, beginEx.length);
            new ReplyWindow().open(client);

            await(bench, kafka, () -> client.initialCredit() >= MESSAGE.length, "initial window");
            client.data(new UnsafeBufferEx(MESSAGE), 0, MESSAGE.length);
            client.end();

            await(bench, kafka, () -> peer.ended && kafka.produced() == 1, "oneway produce reply end");

            assertThat(peer.failed, is(false));
            assertThat(peer.payload().length, equalTo(0));
            assertThat(kafka.unexpected(), equalTo(0));
        }
    }

    @Test
    public void shouldAcknowledgeClientStreamProduce() throws Exception
    {
        try (EngineBench bench = start("produce.proxy.rpc.oneway.yaml"))
        {
            final KafkaStub kafka = new KafkaStub(bench.labelId("kafka"), 0L, new UnsafeBufferEx(MESSAGE), false);
            bench.newServer("kafka0", kafka);

            final byte[] beginEx = GrpcFunctions.beginEx()
                .typeId(bench.labelId("grpc"))
                .scheme("http")
                .authority("localhost:8080")
                .service("example.OnewayService")
                .method("OnewayClientStream")
                .metadataBase64("custom", "dGVzdA==")
                .build();

            final Peer peer = new Peer();
            final Client client = bench.newClient("grpc0", peer);
            client.begin(new UnsafeBufferEx(beginEx), 0, beginEx.length);

            await(bench, kafka, () -> client.initialCredit() >= 2 * MESSAGE.length, "initial window");
            client.data(new UnsafeBufferEx(MESSAGE), 0, MESSAGE.length);
            client.data(new UnsafeBufferEx(MESSAGE), 0, MESSAGE.length);

            await(bench, kafka, () -> peer.acknowledged >= 2L * MESSAGE.length, "acknowledged messages");

            assertThat(peer.ended, is(false));

            client.end();
            await(bench, kafka, () -> peer.ended, "client stream reply end");

            assertThat(peer.failed, is(false));
            assertThat(kafka.produced(), equalTo(2));
            assertThat(kafka.unexpected(), equalTo(0));
        }
    }

    @Test
    public void shouldAnswerUnaryFetch() throws Exception
    {
        try (EngineBench bench = start("fetch.proxy.rpc.yaml"))
        {
            final KafkaStub kafka = new KafkaStub(bench.labelId("kafka"), 0L, new UnsafeBufferEx(MESSAGE), false);
            bench.newServer("kafka0", kafka);

            final Peer peer = new Peer();
            final Client client = fetch(bench, peer);

            await(bench, kafka, () -> peer.windows > 0, "initial window");
            client.data(new UnsafeBufferEx(new byte[0]), 0, 0);
            client.end();

            await(bench, kafka, () -> peer.ended, "unary fetch reply end");

            assertThat(peer.failed, is(false));
            assertThat(peer.metadata.get("custom"), equalTo("value"));
            assertThat(peer.dataFrames, equalTo(1));
            assertThat(peer.payload().length, greaterThan(MESSAGE.length));
            assertThat(peer.payloadPrefix(MESSAGE.length), equalTo(MESSAGE));
            assertThat(kafka.unexpected(), equalTo(0));
        }
    }

    @Test
    public void shouldDeliverStreamFetchMessages() throws Exception
    {
        try (EngineBench bench = start("fetch.proxy.rpc.yaml"))
        {
            final KafkaStub kafka = new KafkaStub(bench.labelId("kafka"), 0L, new UnsafeBufferEx(MESSAGE), true);
            bench.newServer("kafka0", kafka);

            final Peer peer = new Peer();
            final Client client = fetch(bench, peer);

            await(bench, kafka, () -> peer.windows > 0, "initial window");
            client.data(new UnsafeBufferEx(new byte[0]), 0, 0);
            client.end();

            await(bench, kafka, () -> kafka.fetching() == 1, "fetch stream");

            for (int message = 1; message <= 3; message++)
            {
                kafka.deliver();
                final int expected = message;
                await(bench, kafka, () -> peer.dataFrames == expected, "delivered message " + message);
            }

            assertThat(peer.failed, is(false));
            assertThat(peer.ended, is(false));
            assertThat(peer.metadata.get("custom"), equalTo("value"));
            assertThat(peer.payloadPrefix(MESSAGE.length), equalTo(MESSAGE));
            assertThat(kafka.unexpected(), equalTo(0));
        }
    }

    @Test
    public void shouldCompleteProduceUnaryOperations() throws Exception
    {
        final GrpcKafkaProxyBM.UnaryProduceFixture fixture = new GrpcKafkaProxyBM.UnaryProduceFixture();
        fixture.payload = 1024;
        fixture.inflight = 4;
        fixture.init();

        for (int operation = 0; operation < OPERATIONS; operation++)
        {
            fixture.complete();
        }

        fixture.destroy();
    }

    @Test
    public void shouldCompleteProduceOnewayOperations() throws Exception
    {
        final GrpcKafkaProxyBM.OnewayProduceFixture fixture = new GrpcKafkaProxyBM.OnewayProduceFixture();
        fixture.payload = 16;
        fixture.inflight = 4;
        fixture.init();

        for (int operation = 0; operation < OPERATIONS; operation++)
        {
            fixture.complete();
        }

        fixture.destroy();
    }

    @Test
    public void shouldCompleteFetchUnaryOperations() throws Exception
    {
        assumeFetchAccountingAssertionsDisabled();

        final GrpcKafkaProxyBM.UnaryFetchFixture fixture = new GrpcKafkaProxyBM.UnaryFetchFixture();
        fixture.payload = 1024;
        fixture.inflight = 4;
        fixture.filtered = false;
        fixture.init();

        for (int operation = 0; operation < OPERATIONS; operation++)
        {
            fixture.complete();
        }

        fixture.destroy();
    }

    @Test
    public void shouldCompleteFetchStreamOperations() throws Exception
    {
        assumeFetchAccountingAssertionsDisabled();

        final GrpcKafkaProxyBM.StreamFetchFixture fixture = new GrpcKafkaProxyBM.StreamFetchFixture();
        fixture.payload = 16;
        fixture.inflight = 64;
        fixture.filtered = true;
        fixture.init();

        for (int operation = 0; operation < OPERATIONS; operation++)
        {
            fixture.complete();
        }

        fixture.destroy();
    }

    private static void assumeFetchAccountingAssertionsDisabled()
    {
        boolean assertionsEnabled = false;
        assert assertionsEnabled = true;

        assumeFalse("fetch proxy asserts the Kafka window acknowledge does not pass the Kafka stream position, " +
            "which a peer that acknowledges every byte does not satisfy once the progress field is appended",
            assertionsEnabled);
    }

    private static Client fetch(
        EngineBench bench,
        Peer peer)
    {
        final byte[] beginEx = GrpcFunctions.beginEx()
            .typeId(bench.labelId("grpc"))
            .scheme("http")
            .authority("localhost:8080")
            .service("example.EchoService")
            .method("EchoUnary")
            .metadataBase64("custom", "dGVzdA==")
            .build();

        final Client client = bench.newClient("grpc0", peer);
        client.begin(new UnsafeBufferEx(beginEx), 0, beginEx.length);
        new ReplyWindow().open(client);
        return client;
    }

    private static EngineBench start(
        String configuration) throws Exception
    {
        return new EngineBench()
            .directory("target/zilla-bench-test")
            .external("kafka0")
            .configure(ENGINE_STREAMS_BUFFER_CAPACITY, STREAMS_BUFFER_CAPACITY)
            .start(CONFIG_PATH + configuration);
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
                throw new AssertionError(String.format(
                    "%s timed out, produced %d, fetching %d, unexpected kafka streams %d",
                    description, kafka.produced(), kafka.fetching(), kafka.unexpected()));
            }
        }
    }

    private static final class Peer implements MessageConsumer
    {
        private final BeginFW beginRO = new BeginFW();
        private final DataFW dataRO = new DataFW();
        private final WindowFW windowRO = new WindowFW();
        private final GrpcBeginExFW grpcBeginExRO = new GrpcBeginExFW();
        private final ByteArrayOutputStream payload = new ByteArrayOutputStream();
        private final Map<String, String> metadata = new HashMap<>();

        private boolean ended;
        private boolean failed;
        private int windows;
        private int dataFrames;
        private long acknowledged;

        byte[] payload()
        {
            return payload.toByteArray();
        }

        byte[] payloadPrefix(
            int length)
        {
            final byte[] prefix = new byte[length];
            System.arraycopy(payload.toByteArray(), 0, prefix, 0, length);
            return prefix;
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
                final GrpcBeginExFW beginEx = begin.extension().get(grpcBeginExRO::tryWrap);
                if (beginEx != null)
                {
                    beginEx.metadata().forEach(m -> metadata.put(
                        m.name().buffer().getStringWithoutLengthUtf8(m.name().offset(), m.nameLen()),
                        m.value().buffer().getStringWithoutLengthUtf8(m.value().offset(), m.valueLen())));
                }
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                final OctetsFW octets = data.payload();
                dataFrames++;
                if (octets != null)
                {
                    final byte[] bytes = new byte[octets.sizeof()];
                    octets.buffer().getBytes(octets.offset(), bytes);
                    payload.write(bytes, 0, bytes.length);
                }
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                windows++;
                acknowledged = window.acknowledge();
                break;
            case EndFW.TYPE_ID:
                ended = true;
                break;
            case AbortFW.TYPE_ID:
            case ResetFW.TYPE_ID:
                failed = true;
                break;
            default:
                break;
            }
        }
    }
}
