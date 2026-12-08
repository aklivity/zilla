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
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import org.junit.After;
import org.junit.Test;

import io.aklivity.zilla.runtime.binding.sse.kafka.internal.types.stream.SseDataExFW;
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

public class KafkaStubTest
{
    private static final String CONFIG_ROOT = "io/aklivity/zilla/specs/binding/sse/kafka/config/";

    private final List<String> ids = new ArrayList<>();
    private final List<String> payloads = new ArrayList<>();
    private final DataFW dataRO = new DataFW();
    private final SseDataExFW sseDataExRO = new SseDataExFW();

    private int begins;
    private int ends;
    private int failures;
    private EngineBench bench;
    private KafkaStub kafka;

    @After
    public void close() throws Exception
    {
        if (bench != null)
        {
            bench.close();
        }
    }

    @Test
    public void shouldEstablishStream() throws Exception
    {
        start("proxy.with.topic.yaml", 0L);

        open(null);

        assertEquals(1, begins);
        assertEquals(1, kafka.opened());
        assertEquals(0, kafka.filtered());
        assertEquals(0, kafka.resumed());
        assertEquals(0, kafka.unexpected());
    }

    @Test
    public void shouldDeliverEventsWithProgressId() throws Exception
    {
        start("proxy.with.topic.yaml", 0L);
        kafka.message(buffer("Hello, world"), false);
        open(null);

        kafka.deliver();
        kafka.deliver();
        await(() -> ids.size() == 2);

        assertEquals("AQQABAIC", ids.get(0));
        assertEquals("AQQABgIC", ids.get(1));
        assertEquals("Hello, world", payloads.get(0));
        assertEquals("Hello, world", payloads.get(1));
    }

    @Test
    public void shouldDeliverEventsWithEtag() throws Exception
    {
        start("proxy.with.topic.yaml", 0L);
        kafka.message(buffer("Hello, world"), true);
        open(null);

        kafka.deliver();
        await(() -> ids.size() == 1);

        assertEquals("AQQABAIC/revision=42", ids.get(0));
    }

    @Test
    public void shouldDeliverEventsWithKeyAndEtag() throws Exception
    {
        start("proxy.with.topic.and.event.id.yaml", 0L);
        kafka.message(buffer("Hello, world"), true);
        open(null);

        kafka.deliver();
        await(() -> ids.size() == 1);

        assertEquals("[\"a2V5\",\"AQQABAIC/revision=42\"]", ids.get(0));
    }

    @Test
    public void shouldOpenStreamWithFilters() throws Exception
    {
        start("proxy.with.topic.and.filters.yaml", 0L);

        open(null);

        assertEquals(1, kafka.opened());
        assertEquals(1, kafka.filtered());
        assertEquals(0, kafka.unexpected());
    }

    @Test
    public void shouldOpenStreamResumingFromLastEventId() throws Exception
    {
        start("proxy.with.topic.yaml", 0L);

        open("AQQABAIC/revision=42");

        assertEquals(1, kafka.opened());
        assertEquals(1, kafka.resumed());
        assertEquals(0, kafka.unexpected());
    }

    @Test
    public void shouldDeliverMoreEventsThanTheReplyWindow() throws Exception
    {
        start("proxy.with.topic.yaml", 0L);
        kafka.message(buffer("x".repeat(1024)), false);
        open(null, 2048);

        for (int event = 0; event < 8; event++)
        {
            kafka.deliver();
        }
        await(() -> ids.size() == 8);

        assertEquals(0, failures);
    }

    @Test
    public void shouldDeliverEventsAfterTheConfiguredDelay() throws Exception
    {
        start("proxy.with.topic.yaml", 200L);
        kafka.message(buffer("Hello, world"), false);
        open(null);

        kafka.deliver();
        bench.poll();

        assertEquals(0, ids.size());
        await(() -> ids.size() == 1);
    }

    @Test
    public void shouldEndStreamWhenClientEnds() throws Exception
    {
        start("proxy.with.topic.yaml", 0L);
        final Client client = open(null);

        client.end();
        await(() -> ends == 1);

        assertEquals(0, failures);
    }

    private void start(
        String configuration,
        long delayMillis) throws Exception
    {
        bench = new EngineBench()
            .directory("target/zilla-bench")
            .external("kafka0")
            .configure(ENGINE_STREAMS_BUFFER_CAPACITY, 1024 * 1024)
            .start(CONFIG_ROOT + configuration);

        kafka = new KafkaStub(bench.labelId("kafka"), delayMillis);
        bench.newServer("kafka0", kafka);
    }

    private Client open(
        String lastId) throws Exception
    {
        return open(lastId, EngineBench.DEFAULT_WINDOW);
    }

    private Client open(
        String lastId,
        int window) throws Exception
    {
        final byte[] beginEx = SseFunctions.beginEx()
            .typeId(bench.labelId("sse"))
            .scheme("http")
            .authority("localhost:8080")
            .path("/test")
            .lastId(lastId)
            .build();
        final DirectBufferEx extension = new UnsafeBufferEx(beginEx);

        final Client client = bench.newClient(bench.bindingId("sse0"), new Subscriber());
        client.begin(extension, 0, extension.capacity());
        client.replyWindow(window);

        await(() -> begins == 1);

        return client;
    }

    private void await(
        BooleanSupplier condition)
    {
        final long deadline = System.nanoTime() + 10_000_000_000L;

        while (!condition.getAsBoolean() && System.nanoTime() < deadline)
        {
            bench.poll();
            kafka.release();
        }

        assertTrue("condition not reached", condition.getAsBoolean());
    }

    private static DirectBufferEx buffer(
        String value)
    {
        return new UnsafeBufferEx(value.getBytes(UTF_8));
    }

    private final class Subscriber implements MessageConsumer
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
                begins++;
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                final SseDataExFW dataEx = data.extension().get(sseDataExRO::tryWrap);
                ids.add(dataEx.id().asString());
                payloads.add(data.payload().buffer().getStringWithoutLengthUtf8(data.payload().offset(),
                    data.payload().sizeof()));
                break;
            case EndFW.TYPE_ID:
                ends++;
                break;
            case AbortFW.TYPE_ID:
            case ResetFW.TYPE_ID:
                failures++;
                break;
            default:
                break;
            }
        }
    }
}
