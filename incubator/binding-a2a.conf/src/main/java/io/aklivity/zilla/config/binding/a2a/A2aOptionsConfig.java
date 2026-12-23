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

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import io.aklivity.zilla.config.engine.Config;
import io.aklivity.zilla.config.engine.OptionsConfig;

public final class A2aOptionsConfig extends OptionsConfig
{
    public final A2aAuthorizationConfig authorization;
    public final String server;
    public final A2aCacheConfig cache;
    public final A2aServerPushConfig push;
    public final A2aClientPushConfig clientPush;

    A2aOptionsConfig(
        A2aAuthorizationConfig authorization,
        String server,
        A2aCacheConfig cache,
        A2aServerPushConfig push,
        A2aClientPushConfig clientPush)
    {
        super(null, refsOf(cache, push, clientPush));
        this.authorization = authorization;
        this.server = server;
        this.cache = cache;
        this.push = push;
        this.clientPush = clientPush;
    }

    public <T extends Config> T pushExt(
        String name,
        Class<T> type)
    {
        return push != null ? push.ext(name, type) : clientPush != null ? clientPush.ext(name, type) : null;
    }

    public static A2aOptionsConfigBuilder<A2aOptionsConfig> builder()
    {
        return new A2aOptionsConfigBuilder<>(A2aOptionsConfig.class::cast);
    }

    public static <T> A2aOptionsConfigBuilder<T> builder(
        Function<OptionsConfig, T> mapper)
    {
        return new A2aOptionsConfigBuilder<>(mapper);
    }

    private static List<Config.Reference> refsOf(
        A2aCacheConfig cache,
        A2aServerPushConfig push,
        A2aClientPushConfig clientPush)
    {
        final List<Config.Reference> refs = new ArrayList<>();

        if (cache != null && cache.discovery != null)
        {
            refs.addAll(cache.discovery.refs());
        }

        if (push != null)
        {
            refs.addAll(push.refs());
        }

        if (clientPush != null)
        {
            refs.addAll(clientPush.refs());
        }

        return refs;
    }
}
