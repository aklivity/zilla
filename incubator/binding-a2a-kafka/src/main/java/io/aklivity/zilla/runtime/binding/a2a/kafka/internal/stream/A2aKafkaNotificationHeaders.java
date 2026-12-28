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
package io.aklivity.zilla.runtime.binding.a2a.kafka.internal.stream;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaCorrelationConfig;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.KafkaHeaderFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.KafkaOffsetFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.KafkaDataExFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.KafkaMergedFetchDataExFW;

final class A2aKafkaNotificationHeaders
{
    static final String PUSH_ID_SEPARATOR = "/";

    private final KafkaDataExFW kafkaDataExRO = new KafkaDataExFW();
    private final Map<OctetsFW, Consumer<OctetsFW>> visitors;

    final A2aKafkaFetchHeaderHelper payload;

    String key;
    String agent;
    String pushReplyTo;
    String pushCorrelationId;
    byte[] credentials;
    int partitionId;
    long partitionOffset;

    A2aKafkaNotificationHeaders(
        A2aKafkaCorrelationConfig correlation)
    {
        final Map<OctetsFW, Consumer<OctetsFW>> visitors = new HashMap<>();
        visitors.put(name(correlation.agent), value -> agent = string(value));
        visitors.put(name(correlation.pushId), value -> pushId(string(value)));
        visitors.put(name(correlation.credentials), value -> credentials = bytes(value));
        this.visitors = visitors;
        this.payload = new A2aKafkaFetchHeaderHelper();
    }

    void visit(
        OctetsFW extension)
    {
        payload.visit(extension);

        key = null;
        agent = null;
        pushReplyTo = null;
        pushCorrelationId = null;
        credentials = null;
        partitionId = 0;
        partitionOffset = 0L;

        final KafkaDataExFW dataEx = extension.sizeof() > 0 ? extension.get(kafkaDataExRO::tryWrap) : null;

        if (dataEx != null)
        {
            final KafkaMergedFetchDataExFW fetch = dataEx.merged().fetch();
            final KafkaOffsetFW partition = fetch.partition();

            partitionId = partition.partitionId();
            partitionOffset = partition.partitionOffset();
            key = fetch.key().value() != null ? string(fetch.key().value()) : null;
            fetch.headers().forEach(this::dispatch);
        }
    }

    void pushId(
        String pushId)
    {
        final int separator = pushId.lastIndexOf(PUSH_ID_SEPARATOR);

        if (separator > 0 && separator < pushId.length() - 1)
        {
            pushReplyTo = pushId.substring(0, separator);
            pushCorrelationId = pushId.substring(separator + 1);
        }
        else
        {
            pushReplyTo = null;
            pushCorrelationId = null;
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
