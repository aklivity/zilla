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

import static java.util.Objects.requireNonNull;

import java.util.function.Function;

import io.aklivity.zilla.config.engine.Config;

public final class A2aKafkaPushConfig extends Config
{
    public final A2aKafkaAuthorizationConfig authorization;

    public static A2aKafkaPushConfigBuilder<A2aKafkaPushConfig> builder()
    {
        return new A2aKafkaPushConfigBuilder<>(A2aKafkaPushConfig.class::cast);
    }

    public static <T> A2aKafkaPushConfigBuilder<T> builder(
        Function<A2aKafkaPushConfig, T> mapper)
    {
        return new A2aKafkaPushConfigBuilder<>(mapper);
    }

    A2aKafkaPushConfig(
        A2aKafkaAuthorizationConfig authorization)
    {
        this.authorization = requireNonNull(authorization);
    }
}
