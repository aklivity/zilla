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

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import io.aklivity.zilla.config.engine.Config;

public final class A2aServerPushConfig extends Config.Extensible
{
    public final String exit;
    public final List<String> allow;
    public final String store;

    public static A2aServerPushConfigBuilder<A2aServerPushConfig> builder()
    {
        return new A2aServerPushConfigBuilder<>(identity());
    }

    public static <T> A2aServerPushConfigBuilder<T> builder(
        Function<A2aServerPushConfig, T> mapper)
    {
        return new A2aServerPushConfigBuilder<>(mapper);
    }

    A2aServerPushConfig(
        String exit,
        List<String> allow,
        String store,
        Map<String, Config> extensions,
        List<Config.Reference> refs)
    {
        super(extensions, refs);
        this.exit = exit;
        this.allow = allow;
        this.store = store;
    }
}
