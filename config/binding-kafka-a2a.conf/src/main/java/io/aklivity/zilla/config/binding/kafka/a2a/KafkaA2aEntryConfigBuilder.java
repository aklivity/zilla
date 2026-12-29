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
package io.aklivity.zilla.config.binding.kafka.a2a;

import java.util.function.Function;

import io.aklivity.zilla.config.engine.ConfigBuilder;

public final class KafkaA2aEntryConfigBuilder<T> extends ConfigBuilder<T, KafkaA2aEntryConfigBuilder<T>>
{
    private final Function<KafkaA2aEntryConfig, T> mapper;

    private String acks = KafkaA2aEntryConfig.ACKS_DEFAULT;
    private KafkaA2aAuthorizationConfig authorization;

    KafkaA2aEntryConfigBuilder(
        Function<KafkaA2aEntryConfig, T> mapper)
    {
        this.mapper = mapper;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected Class<KafkaA2aEntryConfigBuilder<T>> thisType()
    {
        return (Class<KafkaA2aEntryConfigBuilder<T>>) getClass();
    }

    public KafkaA2aEntryConfigBuilder<T> acks(
        String acks)
    {
        this.acks = acks;
        return this;
    }

    public KafkaA2aEntryConfigBuilder<T> authorization(
        KafkaA2aAuthorizationConfig authorization)
    {
        this.authorization = authorization;
        return this;
    }

    public KafkaA2aAuthorizationConfigBuilder<KafkaA2aEntryConfigBuilder<T>> authorization()
    {
        return KafkaA2aAuthorizationConfig.builder(this::authorization);
    }

    @Override
    public T build()
    {
        return mapper.apply(new KafkaA2aEntryConfig(acks, authorization));
    }
}
