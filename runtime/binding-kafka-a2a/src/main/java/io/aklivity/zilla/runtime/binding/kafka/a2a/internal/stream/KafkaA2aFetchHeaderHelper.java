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
package io.aklivity.zilla.runtime.binding.kafka.a2a.internal.stream;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aCorrelationConfig;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.Array32FW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.KafkaHeaderFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.KafkaOffsetFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.KafkaDataExFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.KafkaMergedFetchDataExFW;

final class KafkaA2aFetchHeaderHelper
{
    private final Map<OctetsFW, Consumer<OctetsFW>> visitors;

    int partitionId;
    long partitionOffset;
    int deferred;

    String key;
    String operation;
    String agent;
    String extensions;
    String replyTo;
    String correlationId;
    byte[] credentials;
    String pushId;

    KafkaA2aFetchHeaderHelper(
        KafkaA2aCorrelationConfig correlation)
    {
        final Map<OctetsFW, Consumer<OctetsFW>> visitors = new HashMap<>();
        visitors.put(name(correlation.operation), value -> operation = string(value));
        visitors.put(name(correlation.agent), value -> agent = string(value));
        visitors.put(name(correlation.extensions), value -> extensions = string(value));
        visitors.put(name(correlation.replyTo), value -> replyTo = string(value));
        visitors.put(name(correlation.correlationId), value -> correlationId = string(value));
        visitors.put(name(correlation.credentials), value -> credentials = bytes(value));
        visitors.put(name(correlation.pushId), value -> pushId = string(value));
        this.visitors = visitors;
    }

    void visit(
        KafkaDataExFW dataEx)
    {
        key = null;
        operation = null;
        agent = null;
        extensions = null;
        replyTo = null;
        correlationId = null;
        credentials = null;
        pushId = null;

        if (dataEx != null)
        {
            final KafkaMergedFetchDataExFW fetch = dataEx.merged().fetch();
            final Array32FW<KafkaHeaderFW> headers = fetch.headers();
            final KafkaOffsetFW partition = fetch.partition();

            partitionId = partition.partitionId();
            partitionOffset = partition.partitionOffset();
            deferred = fetch.deferred();
            key = fetch.key().value() != null ? string(fetch.key().value()) : null;

            headers.forEach(this::dispatch);
        }
    }

    private void dispatch(
        KafkaHeaderFW header)
    {
        final Consumer<OctetsFW> visitor = visitors.get(header.name());

        if (visitor != null)
        {
            visitor.accept(header.value());
        }
    }

    private static OctetsFW name(
        String name)
    {
        final String16FW header = new String16FW(name);

        return new OctetsFW().wrap(header.value(), 0, header.length());
    }

    private static byte[] bytes(
        OctetsFW value)
    {
        final byte[] bytes = new byte[value.sizeof()];

        value.buffer().getBytes(value.offset(), bytes);

        return bytes;
    }

    private static String string(
        OctetsFW value)
    {
        return value.buffer().getStringWithoutLengthUtf8(value.offset(), value.sizeof());
    }
}
