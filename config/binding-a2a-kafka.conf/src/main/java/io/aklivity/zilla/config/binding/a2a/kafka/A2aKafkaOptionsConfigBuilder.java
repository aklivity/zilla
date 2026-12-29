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
package io.aklivity.zilla.config.binding.a2a.kafka;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;

import io.aklivity.zilla.config.engine.Config;
import io.aklivity.zilla.config.engine.ConfigBuilder;
import io.aklivity.zilla.config.engine.OptionsConfig;

public final class A2aKafkaOptionsConfigBuilder<T> extends ConfigBuilder.Extensible<T, A2aKafkaOptionsConfigBuilder<T>>
{
    private final Function<OptionsConfig, T> mapper;

    private A2aKafkaTopicsConfig topics;
    private A2aKafkaCorrelationConfig correlation;
    private A2aKafkaAuthorizationConfig authorization;
    private A2aKafkaPushConfig push;

    A2aKafkaOptionsConfigBuilder(
        Function<OptionsConfig, T> mapper)
    {
        this.mapper = mapper;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected Class<A2aKafkaOptionsConfigBuilder<T>> thisType()
    {
        return (Class<A2aKafkaOptionsConfigBuilder<T>>) getClass();
    }

    public A2aKafkaOptionsConfigBuilder<T> topics(
        A2aKafkaTopicsConfig topics)
    {
        this.topics = topics;
        return this;
    }

    public A2aKafkaTopicsConfigBuilder<A2aKafkaOptionsConfigBuilder<T>> topics()
    {
        return A2aKafkaTopicsConfig.builder(this::topics);
    }

    public A2aKafkaOptionsConfigBuilder<T> correlation(
        A2aKafkaCorrelationConfig correlation)
    {
        this.correlation = correlation;
        return this;
    }

    public A2aKafkaCorrelationConfigBuilder<A2aKafkaOptionsConfigBuilder<T>> correlation()
    {
        return A2aKafkaCorrelationConfig.builder(this::correlation);
    }

    public A2aKafkaOptionsConfigBuilder<T> authorization(
        A2aKafkaAuthorizationConfig authorization)
    {
        this.authorization = authorization;
        return this;
    }

    public A2aKafkaAuthorizationConfigBuilder<A2aKafkaOptionsConfigBuilder<T>> authorization()
    {
        return A2aKafkaAuthorizationConfig.builder(this::authorization);
    }

    public A2aKafkaOptionsConfigBuilder<T> push(
        A2aKafkaPushConfig push)
    {
        this.push = push;
        return this;
    }

    public A2aKafkaPushConfigBuilder<A2aKafkaOptionsConfigBuilder<T>> push()
    {
        return A2aKafkaPushConfig.builder(this::push);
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

        final A2aKafkaCorrelationConfig newCorrelation = correlation != null
            ? correlation
            : A2aKafkaCorrelationConfig.builder().build();

        return mapper.apply(new A2aKafkaOptionsConfig(topics, newCorrelation, authorization, push, extensions(), refs));
    }
}
