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
import io.aklivity.zilla.config.engine.OptionsConfig;

public final class KafkaA2aOptionsConfigBuilder<T> extends ConfigBuilder<T, KafkaA2aOptionsConfigBuilder<T>>
{
    private final Function<OptionsConfig, T> mapper;

    private String acks = KafkaA2aOptionsConfig.ACKS_DEFAULT;
    private KafkaA2aCorrelationConfig correlation = KafkaA2aOptionsConfig.DEFAULT.correlation;
    private KafkaA2aAuthorizationConfig authorization;
    private KafkaA2aFetchConfig fetch;

    KafkaA2aOptionsConfigBuilder(
        Function<OptionsConfig, T> mapper)
    {
        this.mapper = mapper;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected Class<KafkaA2aOptionsConfigBuilder<T>> thisType()
    {
        return (Class<KafkaA2aOptionsConfigBuilder<T>>) getClass();
    }

    public KafkaA2aOptionsConfigBuilder<T> acks(
        String acks)
    {
        this.acks = acks;
        return this;
    }

    public KafkaA2aOptionsConfigBuilder<T> correlation(
        KafkaA2aCorrelationConfig correlation)
    {
        this.correlation = correlation;
        return this;
    }

    public KafkaA2aCorrelationConfigBuilder<KafkaA2aOptionsConfigBuilder<T>> correlation()
    {
        return KafkaA2aCorrelationConfig.builder(this::correlation);
    }

    public KafkaA2aOptionsConfigBuilder<T> authorization(
        KafkaA2aAuthorizationConfig authorization)
    {
        this.authorization = authorization;
        return this;
    }

    public KafkaA2aAuthorizationConfigBuilder<KafkaA2aOptionsConfigBuilder<T>> authorization()
    {
        return KafkaA2aAuthorizationConfig.builder(this::authorization);
    }

    public KafkaA2aOptionsConfigBuilder<T> fetch(
        KafkaA2aFetchConfig fetch)
    {
        this.fetch = fetch;
        return this;
    }

    public KafkaA2aFetchConfigBuilder<KafkaA2aOptionsConfigBuilder<T>> fetch()
    {
        return KafkaA2aFetchConfig.builder(this::fetch);
    }

    @Override
    public T build()
    {
        return mapper.apply(new KafkaA2aOptionsConfig(acks, correlation, authorization, fetch));
    }
}
