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

import static java.util.function.Function.identity;

import java.time.Duration;
import java.util.function.Function;

import io.aklivity.zilla.config.engine.Config;

public final class A2aCacheConfig extends Config
{
    public final String store;
    public final Duration ttl;
    public final A2aAuthorizationConfig authorization;
    public final A2aDiscoveryConfig discovery;

    public static A2aCacheConfigBuilder<A2aCacheConfig> builder()
    {
        return new A2aCacheConfigBuilder<>(identity());
    }

    public static <T> A2aCacheConfigBuilder<T> builder(
        Function<A2aCacheConfig, T> mapper)
    {
        return new A2aCacheConfigBuilder<>(mapper);
    }

    A2aCacheConfig(
        String store,
        Duration ttl,
        A2aAuthorizationConfig authorization,
        A2aDiscoveryConfig discovery)
    {
        this.store = store;
        this.ttl = ttl;
        this.authorization = authorization;
        this.discovery = discovery;
    }
}
