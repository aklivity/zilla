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

import io.aklivity.zilla.config.engine.Config;

public final class KafkaA2aFetchConfig extends Config
{
    public final KafkaA2aAuthorizationConfig authorization;

    public static KafkaA2aFetchConfigBuilder<KafkaA2aFetchConfig> builder()
    {
        return new KafkaA2aFetchConfigBuilder<>(KafkaA2aFetchConfig.class::cast);
    }

    public static <T> KafkaA2aFetchConfigBuilder<T> builder(
        Function<KafkaA2aFetchConfig, T> mapper)
    {
        return new KafkaA2aFetchConfigBuilder<>(mapper);
    }

    KafkaA2aFetchConfig(
        KafkaA2aAuthorizationConfig authorization)
    {
        this.authorization = authorization;
    }
}
