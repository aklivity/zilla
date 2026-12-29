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

public final class KafkaA2aTopicsConfig extends Config
{
    public final KafkaA2aTopicConfig requests;
    public final KafkaA2aTopicConfig replies;
    public final KafkaA2aTopicConfig notifications;

    public static KafkaA2aTopicsConfigBuilder<KafkaA2aTopicsConfig> builder()
    {
        return new KafkaA2aTopicsConfigBuilder<>(KafkaA2aTopicsConfig.class::cast);
    }

    public static <T> KafkaA2aTopicsConfigBuilder<T> builder(
        Function<KafkaA2aTopicsConfig, T> mapper)
    {
        return new KafkaA2aTopicsConfigBuilder<>(mapper);
    }

    KafkaA2aTopicsConfig(
        KafkaA2aTopicConfig requests,
        KafkaA2aTopicConfig replies,
        KafkaA2aTopicConfig notifications)
    {
        this.requests = requireNonNull(requests);
        this.replies = replies;
        this.notifications = notifications;
    }
}
