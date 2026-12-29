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

import java.util.List;
import java.util.function.Function;

import io.aklivity.zilla.config.engine.ConditionConfig;

public final class KafkaA2aConditionConfig extends ConditionConfig
{
    public final String topic;
    public final String replyTo;
    public final List<String> agent;
    public final List<String> operation;

    public static KafkaA2aConditionConfigBuilder<KafkaA2aConditionConfig> builder()
    {
        return new KafkaA2aConditionConfigBuilder<>(KafkaA2aConditionConfig.class::cast);
    }

    public static <T> KafkaA2aConditionConfigBuilder<T> builder(
        Function<ConditionConfig, T> mapper)
    {
        return new KafkaA2aConditionConfigBuilder<>(mapper);
    }

    KafkaA2aConditionConfig(
        String topic,
        String replyTo,
        List<String> agent,
        List<String> operation)
    {
        this.topic = topic;
        this.replyTo = replyTo;
        this.agent = agent;
        this.operation = operation;
    }
}
