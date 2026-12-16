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
package io.aklivity.zilla.runtime.binding.mcp.kafka.internal.bench;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.util.Arrays;

import io.aklivity.zilla.runtime.binding.mcp.kafka.internal.types.stream.KafkaDataExFW;
import io.aklivity.zilla.runtime.binding.mcp.kafka.internal.types.stream.KafkaFlushExFW;
import io.aklivity.zilla.runtime.binding.mcp.kafka.internal.types.stream.McpBeginExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.test.EngineBench.FrameCounter;
import io.aklivity.zilla.runtime.engine.test.Responder;
import io.aklivity.zilla.runtime.engine.test.Responder.Response;
import io.aklivity.zilla.runtime.engine.test.Responder.Trigger;

final class McpKafkaBenchMessages
{
    static final String SESSION_ID_PREFIX = "5ca1ab1e-c0de-4a11-5e55-";

    private static final String CONFIGURATION_PATH = "io/aklivity/zilla/specs/binding/mcp/kafka/config/";
    private static final int LARGE_LENGTH = 10_000;
    private static final String SMALL_VALUE = "hello";
    private static final String TOPIC = "orders";

    record Peer(
        BindingHandler handler,
        FrameCounter counter)
    {
    }

    private McpKafkaBenchMessages()
    {
    }

    static String configuration(
        String operation)
    {
        final String configuration = switch (operation)
        {
        case "consume" -> "proxy.consume.yaml";
        case "toolsList" -> "proxy.all.yaml";
        default -> "proxy.produce.yaml";
        };

        return CONFIGURATION_PATH + configuration;
    }

    static byte[] beginEx(
        String operation,
        int mcpTypeId,
        String sessionId,
        int contentLength)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[512]);
        final McpBeginExFW.Builder builder = new McpBeginExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(mcpTypeId);

        final McpBeginExFW beginEx;

        switch (operation)
        {
        case "toolsList":
            beginEx = builder.toolsList(t -> t.sessionId(sessionId)).build();
            break;
        case "produce":
            beginEx = builder.toolsCall(t -> t.sessionId(sessionId).name("produce_message").contentLength(contentLength))
                .build();
            break;
        case "consume":
            beginEx = builder.toolsCall(t -> t.sessionId(sessionId).name("consume_messages").contentLength(contentLength))
                .build();
            break;
        default:
            beginEx = builder.lifecycle(l -> l.sessionId(sessionId)).build();
            break;
        }

        return Arrays.copyOf(buffer.byteArray(), beginEx.sizeof());
    }

    static byte[] requestBody(
        String operation,
        String payload)
    {
        final String body;

        switch (operation)
        {
        case "produce":
            body = "{\"name\":\"produce_message\",\"arguments\":{\"topic\":\"" + TOPIC + "\",\"value\":\"" +
                value(payload) + "\"}}";
            break;
        case "consume":
            body = "{\"name\":\"consume_messages\",\"arguments\":{\"topic\":\"" + TOPIC + "\",\"limit\":2}}";
            break;
        default:
            body = null;
            break;
        }

        return body != null ? body.getBytes(UTF_8) : null;
    }

    static Peer peer(
        String operation,
        String payload,
        int kafkaTypeId)
    {
        final Peer peer;

        switch (operation)
        {
        case "produce":
            final McpKafkaProduceStub stub = new McpKafkaProduceStub(produceFlushEx(kafkaTypeId));
            peer = new Peer(stub, stub.counter());
            break;
        case "consume":
            final Responder responder = new Responder(Trigger.BEGIN, consumeResponse(payload, kafkaTypeId));
            peer = new Peer(responder, responder.counter());
            break;
        default:
            final Responder idle = new Responder(Trigger.END, Response.EMPTY);
            peer = new Peer(idle, idle.counter());
            break;
        }

        return peer;
    }

    static String expectedReply(
        String operation,
        String payload)
    {
        final String reply;

        switch (operation)
        {
        case "produce":
            reply = "{\"structuredContent\":{\"topic\":\"" + TOPIC + "\",\"partition\":0,\"offset\":0," +
                "\"timestamp\":1700000000000},\"content\":[{\"type\":\"text\",\"text\":\"Produced record to " + TOPIC +
                " topic\"}],\"isError\":false}";
            break;
        case "consume":
            reply = "{\"structuredContent\":{\"topic\":\"" + TOPIC + "\",\"messages\":[" +
                "{\"key\":\"key-1\",\"value\":\"" + first(payload) + "\",\"partition\":0,\"offset\":0," +
                "\"timestamp\":1000,\"headers\":[{\"h1\":\"hv1\",\"h2\":\"hv2\"},{\"h1\":\"hv1b\"}]}," +
                "{\"key\":null,\"value\":\"" + second(payload) + "\",\"partition\":0,\"offset\":1," +
                "\"timestamp\":2000,\"headers\":[]}],\"count\":2}," +
                "\"content\":[{\"type\":\"text\",\"text\":\"Consumed 2 messages from topic " + TOPIC + "\"}]," +
                "\"isError\":false}";
            break;
        default:
            reply = "";
            break;
        }

        return reply;
    }

    private static byte[] produceFlushEx(
        int kafkaTypeId)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[256]);
        final KafkaFlushExFW flushEx = new KafkaFlushExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(kafkaTypeId)
            .merged(m -> m.produce(p -> p.partitionId(0).partitionOffset(0L).timestamp(1700000000000L)))
            .build();

        return Arrays.copyOf(buffer.byteArray(), flushEx.sizeof());
    }

    private static Response consumeResponse(
        String payload,
        int kafkaTypeId)
    {
        return new Response(
            new byte[0],
            new byte[][] { fetchDataEx(kafkaTypeId, 1000L, 0L, true), fetchDataEx(kafkaTypeId, 2000L, 1L, false) },
            new byte[][] { first(payload).getBytes(UTF_8), second(payload).getBytes(UTF_8) },
            null,
            0);
    }

    private static byte[] fetchDataEx(
        int kafkaTypeId,
        long timestamp,
        long offset,
        boolean keyed)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[512]);
        final KafkaDataExFW.Builder builder = new KafkaDataExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(kafkaTypeId);

        final KafkaDataExFW dataEx = builder
            .merged(m -> m.fetch(f ->
            {
                f.timestamp(timestamp)
                    .partition(p -> p.partitionId(0).partitionOffset(offset).stableOffset(offset + 1L)
                        .latestOffset(offset + 1L))
                    .progressItem(p -> p.partitionId(0).partitionOffset(offset + 1L).stableOffset(offset + 1L)
                        .latestOffset(offset + 1L));

                if (keyed)
                {
                    f.key(k -> k.length(5).value(v -> v.set("key-1".getBytes(UTF_8))))
                        .headersItem(h -> h.nameLen(2).name(n -> n.set("h1".getBytes(UTF_8)))
                            .valueLen(3).value(v -> v.set("hv1".getBytes(UTF_8))))
                        .headersItem(h -> h.nameLen(2).name(n -> n.set("h2".getBytes(UTF_8)))
                            .valueLen(3).value(v -> v.set("hv2".getBytes(UTF_8))))
                        .headersItem(h -> h.nameLen(2).name(n -> n.set("h1".getBytes(UTF_8)))
                            .valueLen(4).value(v -> v.set("hv1b".getBytes(UTF_8))));
                }
            }))
            .build();

        return Arrays.copyOf(buffer.byteArray(), dataEx.sizeof());
    }

    private static String value(
        String payload)
    {
        return "small".equals(payload) ? SMALL_VALUE : "x".repeat(LARGE_LENGTH);
    }

    private static String first(
        String payload)
    {
        return "small".equals(payload) ? "value-1" : "x".repeat(LARGE_LENGTH);
    }

    private static String second(
        String payload)
    {
        return "small".equals(payload) ? "value-2" : "y".repeat(LARGE_LENGTH);
    }
}
