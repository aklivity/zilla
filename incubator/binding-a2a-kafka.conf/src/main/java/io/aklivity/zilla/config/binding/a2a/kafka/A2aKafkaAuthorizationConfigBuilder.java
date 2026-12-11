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

import java.util.function.Function;

import io.aklivity.zilla.config.engine.ConfigBuilder;

public final class A2aKafkaAuthorizationConfigBuilder<T> extends ConfigBuilder<T, A2aKafkaAuthorizationConfigBuilder<T>>
{
    private final Function<A2aKafkaAuthorizationConfig, T> mapper;

    private String name;
    private String credentials;

    A2aKafkaAuthorizationConfigBuilder(
        Function<A2aKafkaAuthorizationConfig, T> mapper)
    {
        this.mapper = mapper;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected Class<A2aKafkaAuthorizationConfigBuilder<T>> thisType()
    {
        return (Class<A2aKafkaAuthorizationConfigBuilder<T>>) getClass();
    }

    public A2aKafkaAuthorizationConfigBuilder<T> name(
        String name)
    {
        this.name = name;
        return this;
    }

    public A2aKafkaAuthorizationConfigBuilder<T> credentials(
        String credentials)
    {
        this.credentials = credentials;
        return this;
    }

    @Override
    public T build()
    {
        return mapper.apply(new A2aKafkaAuthorizationConfig(name, credentials));
    }
}
