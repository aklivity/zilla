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
package io.aklivity.zilla.config.binding.a2a;

import java.time.Duration;
import java.util.function.Function;

import io.aklivity.zilla.config.engine.ConfigBuilder;

public final class A2aAuthorizationConfigBuilder<T> extends ConfigBuilder<T, A2aAuthorizationConfigBuilder<T>>
{
    private final Function<A2aAuthorizationConfig, T> mapper;

    private String name;
    private String credentials;
    private String callback;
    private Duration timeout;
    private String store;

    A2aAuthorizationConfigBuilder(
        Function<A2aAuthorizationConfig, T> mapper)
    {
        this.mapper = mapper;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected Class<A2aAuthorizationConfigBuilder<T>> thisType()
    {
        return (Class<A2aAuthorizationConfigBuilder<T>>) getClass();
    }

    public A2aAuthorizationConfigBuilder<T> name(
        String name)
    {
        this.name = name;
        return this;
    }

    public A2aAuthorizationConfigBuilder<T> credentials(
        String credentials)
    {
        this.credentials = credentials;
        return this;
    }

    public A2aAuthorizationConfigBuilder<T> callback(
        String callback)
    {
        this.callback = callback;
        return this;
    }

    public A2aAuthorizationConfigBuilder<T> timeout(
        Duration timeout)
    {
        this.timeout = timeout;
        return this;
    }

    public A2aAuthorizationConfigBuilder<T> store(
        String store)
    {
        this.store = store;
        return this;
    }

    @Override
    public T build()
    {
        return mapper.apply(new A2aAuthorizationConfig(name, credentials, callback, timeout, store));
    }
}
