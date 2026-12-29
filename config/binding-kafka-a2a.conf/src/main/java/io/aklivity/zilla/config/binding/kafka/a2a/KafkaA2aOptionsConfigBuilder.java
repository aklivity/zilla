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

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;

import io.aklivity.zilla.config.engine.Config;
import io.aklivity.zilla.config.engine.ConfigBuilder;
import io.aklivity.zilla.config.engine.OptionsConfig;

public final class KafkaA2aOptionsConfigBuilder<T> extends ConfigBuilder.Extensible<T, KafkaA2aOptionsConfigBuilder<T>>
{
    private final Function<OptionsConfig, T> mapper;

    private KafkaA2aTopicsConfig topics;
    private KafkaA2aCorrelationConfig correlation;
    private KafkaA2aAuthorizationConfig authorization;
    private KafkaA2aEntryConfig entry;
    private KafkaA2aPushConfig push;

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

    public KafkaA2aOptionsConfigBuilder<T> topics(
        KafkaA2aTopicsConfig topics)
    {
        this.topics = topics;
        return this;
    }

    public KafkaA2aTopicsConfigBuilder<KafkaA2aOptionsConfigBuilder<T>> topics()
    {
        return KafkaA2aTopicsConfig.builder(this::topics);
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

    public KafkaA2aOptionsConfigBuilder<T> entry(
        KafkaA2aEntryConfig entry)
    {
        this.entry = entry;
        return this;
    }

    public KafkaA2aEntryConfigBuilder<KafkaA2aOptionsConfigBuilder<T>> entry()
    {
        return KafkaA2aEntryConfig.builder(this::entry);
    }

    public KafkaA2aOptionsConfigBuilder<T> push(
        KafkaA2aPushConfig push)
    {
        this.push = push;
        return this;
    }

    public KafkaA2aPushConfigBuilder<KafkaA2aOptionsConfigBuilder<T>> push()
    {
        return KafkaA2aPushConfig.builder(this::push);
    }

    @Override
    public T build()
    {
        final List<Config.Reference> refs = new ArrayList<>(refs());
        if (topics != null)
        {
            Stream.of(topics.requests, topics.replies, topics.notifications)
                .filter(Objects::nonNull)
                .forEach(t -> refs.addAll(t.refs()));
        }

        final KafkaA2aCorrelationConfig newCorrelation = correlation != null
            ? correlation
            : KafkaA2aCorrelationConfig.builder().build();

        return mapper.apply(new KafkaA2aOptionsConfig(topics, newCorrelation, authorization, entry, push, extensions(), refs));
    }
}
