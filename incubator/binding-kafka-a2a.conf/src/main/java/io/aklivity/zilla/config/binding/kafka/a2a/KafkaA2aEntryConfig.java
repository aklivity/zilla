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

public final class KafkaA2aEntryConfig extends Config
{
    public static final String ACKS_DEFAULT = "in_sync_replicas";

    public final String acks;
    public final KafkaA2aAuthorizationConfig authorization;

    public static KafkaA2aEntryConfigBuilder<KafkaA2aEntryConfig> builder()
    {
        return new KafkaA2aEntryConfigBuilder<>(KafkaA2aEntryConfig.class::cast);
    }

    public static <T> KafkaA2aEntryConfigBuilder<T> builder(
        Function<KafkaA2aEntryConfig, T> mapper)
    {
        return new KafkaA2aEntryConfigBuilder<>(mapper);
    }

    KafkaA2aEntryConfig(
        String acks,
        KafkaA2aAuthorizationConfig authorization)
    {
        this.acks = acks;
        this.authorization = authorization;
    }
}
