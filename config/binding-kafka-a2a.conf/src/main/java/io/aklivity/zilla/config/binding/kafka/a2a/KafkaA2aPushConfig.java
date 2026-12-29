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

import static java.util.Objects.requireNonNull;

import java.util.function.Function;

import io.aklivity.zilla.config.engine.Config;

public final class KafkaA2aPushConfig extends Config
{
    public final KafkaA2aAuthorizationConfig authorization;

    public static KafkaA2aPushConfigBuilder<KafkaA2aPushConfig> builder()
    {
        return new KafkaA2aPushConfigBuilder<>(KafkaA2aPushConfig.class::cast);
    }

    public static <T> KafkaA2aPushConfigBuilder<T> builder(
        Function<KafkaA2aPushConfig, T> mapper)
    {
        return new KafkaA2aPushConfigBuilder<>(mapper);
    }

    KafkaA2aPushConfig(
        KafkaA2aAuthorizationConfig authorization)
    {
        this.authorization = requireNonNull(authorization);
    }
}
