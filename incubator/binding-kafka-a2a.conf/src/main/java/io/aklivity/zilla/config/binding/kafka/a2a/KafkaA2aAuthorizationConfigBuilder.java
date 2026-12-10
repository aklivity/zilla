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

public final class KafkaA2aAuthorizationConfigBuilder<T> extends ConfigBuilder<T, KafkaA2aAuthorizationConfigBuilder<T>>
{
    private final Function<KafkaA2aAuthorizationConfig, T> mapper;

    private String name;
    private String credentials;

    KafkaA2aAuthorizationConfigBuilder(
        Function<KafkaA2aAuthorizationConfig, T> mapper)
    {
        this.mapper = mapper;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected Class<KafkaA2aAuthorizationConfigBuilder<T>> thisType()
    {
        return (Class<KafkaA2aAuthorizationConfigBuilder<T>>) getClass();
    }

    public KafkaA2aAuthorizationConfigBuilder<T> name(
        String name)
    {
        this.name = name;
        return this;
    }

    public KafkaA2aAuthorizationConfigBuilder<T> credentials(
        String credentials)
    {
        this.credentials = credentials;
        return this;
    }

    @Override
    public T build()
    {
        return mapper.apply(new KafkaA2aAuthorizationConfig(name, credentials));
    }
}
