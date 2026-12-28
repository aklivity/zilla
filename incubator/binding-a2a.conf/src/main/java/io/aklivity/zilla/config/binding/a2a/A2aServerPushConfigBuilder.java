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

import java.util.List;
import java.util.function.Function;

import io.aklivity.zilla.config.engine.ConfigBuilder;

public final class A2aServerPushConfigBuilder<T> extends ConfigBuilder.Extensible<T, A2aServerPushConfigBuilder<T>>
{
    private final Function<A2aServerPushConfig, T> mapper;

    private String exit;
    private List<String> allow;
    private String store;

    A2aServerPushConfigBuilder(
        Function<A2aServerPushConfig, T> mapper)
    {
        this.mapper = mapper;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected Class<A2aServerPushConfigBuilder<T>> thisType()
    {
        return (Class<A2aServerPushConfigBuilder<T>>) getClass();
    }

    public A2aServerPushConfigBuilder<T> exit(
        String exit)
    {
        this.exit = exit;
        return this;
    }

    public A2aServerPushConfigBuilder<T> allow(
        List<String> allow)
    {
        this.allow = allow;
        return this;
    }

    public A2aServerPushConfigBuilder<T> store(
        String store)
    {
        this.store = store;
        return this;
    }

    @Override
    public T build()
    {
        return mapper.apply(new A2aServerPushConfig(exit, allow, store, extensions(), refs()));
    }
}
