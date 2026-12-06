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
package io.aklivity.zilla.config.engine.test.internal.store.config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import io.aklivity.zilla.config.engine.ConfigBuilder;
import io.aklivity.zilla.config.engine.OptionsConfig;
import io.aklivity.zilla.config.engine.test.internal.store.config.TestStoreOptionsConfig.Assertion;

public final class TestStoreOptionsConfigBuilder<T> extends ConfigBuilder<T, TestStoreOptionsConfigBuilder<T>>
{
    private final Function<OptionsConfig, T> mapper;

    private Map<String, String> entries;
    private Map<String, Duration> ttls;
    private Map<String, Duration> locks;
    private List<Assertion> assertions;

    TestStoreOptionsConfigBuilder(
        Function<OptionsConfig, T> mapper)
    {
        this.mapper = mapper;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected Class<TestStoreOptionsConfigBuilder<T>> thisType()
    {
        return (Class<TestStoreOptionsConfigBuilder<T>>) getClass();
    }

    public TestStoreOptionsConfigBuilder<T> entry(
        String key,
        String value)
    {
        if (entries == null)
        {
            entries = new LinkedHashMap<>();
        }
        entries.put(key, value);
        return this;
    }

    public TestStoreOptionsConfigBuilder<T> ttl(
        String key,
        Duration ttl)
    {
        if (ttls == null)
        {
            ttls = new LinkedHashMap<>();
        }
        ttls.put(key, ttl);
        return this;
    }

    public TestStoreOptionsConfigBuilder<T> lock(
        String key,
        Duration lease)
    {
        if (locks == null)
        {
            locks = new LinkedHashMap<>();
        }
        locks.put(key, lease);
        return this;
    }

    public TestStoreOptionsConfigBuilder<T> assertion(
        String op,
        String key,
        String value,
        Duration ttl)
    {
        if (assertions == null)
        {
            assertions = new ArrayList<>();
        }
        assertions.add(new Assertion(op, key, value, ttl));
        return this;
    }

    public TestStoreOptionsConfigBuilder<T> assertion(
        String op,
        String key,
        List<String> keys,
        String value,
        String expected,
        long delta,
        Duration ttl)
    {
        if (assertions == null)
        {
            assertions = new ArrayList<>();
        }
        assertions.add(new Assertion(op, key, keys, value, expected, delta, ttl));
        return this;
    }

    public TestStoreOptionsConfigBuilder<T> assertion(
        String op,
        String key,
        List<String> keys,
        String value,
        String expected,
        long delta,
        Duration ttl,
        String expiration)
    {
        if (assertions == null)
        {
            assertions = new ArrayList<>();
        }
        assertions.add(new Assertion(op, key, keys, value, expected, delta, ttl, expiration));
        return this;
    }

    public TestStoreOptionsConfigBuilder<T> assertions(
        List<Assertion> assertions)
    {
        this.assertions = assertions;
        return this;
    }

    @Override
    public T build()
    {
        return mapper.apply(new TestStoreOptionsConfig(entries, ttls, locks, assertions));
    }
}
