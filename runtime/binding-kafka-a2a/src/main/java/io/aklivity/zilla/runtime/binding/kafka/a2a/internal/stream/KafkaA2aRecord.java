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

import static java.nio.charset.StandardCharsets.UTF_8;

import java.util.ArrayList;
import java.util.List;

import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.Array32FW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.KafkaFilterFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.KafkaHeaderFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.KafkaKeyFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

final class KafkaA2aRecord
{
    private final DirectBufferEx key;
    private final List<DirectBufferEx> names = new ArrayList<>();
    private final List<DirectBufferEx> values = new ArrayList<>();

    KafkaA2aRecord(
        String key)
    {
        this.key = key != null ? encode(key) : null;
    }

    KafkaA2aRecord header(
        String name,
        String value)
    {
        if (value != null)
        {
            names.add(encode(name));
            values.add(encode(value));
        }

        return this;
    }

    KafkaA2aRecord header(
        String name,
        byte[] value)
    {
        if (value != null)
        {
            names.add(encode(name));
            values.add(new UnsafeBufferEx(value));
        }

        return this;
    }

    void key(
        KafkaKeyFW.Builder builder)
    {
        builder
            .length(key.capacity())
            .value(key, 0, key.capacity());
    }

    void headers(
        Array32FW.Builder<KafkaHeaderFW.Builder, KafkaHeaderFW> builder)
    {
        for (int index = 0; index < names.size(); index++)
        {
            final int header = index;
            builder.item(h -> header(h, header));
        }
    }

    boolean hasHeaders()
    {
        return !names.isEmpty();
    }

    void filterHeaders(
        KafkaFilterFW.Builder builder)
    {
        for (int index = 0; index < names.size(); index++)
        {
            final int header = index;
            builder.conditionsItem(c -> c.header(h -> header(h, header)));
        }
    }

    private void header(
        KafkaHeaderFW.Builder builder,
        int index)
    {
        final DirectBufferEx name = names.get(index);
        final DirectBufferEx value = values.get(index);

        builder
            .nameLen(name.capacity())
            .name(name, 0, name.capacity())
            .valueLen(value.capacity())
            .value(value, 0, value.capacity());
    }

    private static DirectBufferEx encode(
        String value)
    {
        return new UnsafeBufferEx(value.getBytes(UTF_8));
    }
}
