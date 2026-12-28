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

import java.util.List;
import java.util.function.Function;

import io.aklivity.zilla.config.engine.Config;
import io.aklivity.zilla.config.engine.ConfigBuilder;
import io.aklivity.zilla.config.engine.ModelConfig;

public final class A2aKafkaTopicConfigBuilder<T> extends ConfigBuilder<T, A2aKafkaTopicConfigBuilder<T>>
{
    private final Function<A2aKafkaTopicConfig, T> mapper;

    private String name;
    private ModelConfig value;

    A2aKafkaTopicConfigBuilder(
        Function<A2aKafkaTopicConfig, T> mapper)
    {
        this.mapper = mapper;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected Class<A2aKafkaTopicConfigBuilder<T>> thisType()
    {
        return (Class<A2aKafkaTopicConfigBuilder<T>>) getClass();
    }

    public A2aKafkaTopicConfigBuilder<T> name(
        String name)
    {
        this.name = name;
        return this;
    }

    public A2aKafkaTopicConfigBuilder<T> value(
        ModelConfig value)
    {
        this.value = value;
        return this;
    }

    @Override
    public T build()
    {
        final List<Config.Reference> refs = value != null ? value.refs() : List.of();

        return mapper.apply(new A2aKafkaTopicConfig(name, value, refs));
    }
}
