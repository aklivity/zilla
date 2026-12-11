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

import java.util.List;
import java.util.function.Function;

import io.aklivity.zilla.config.engine.ConditionConfig;

public final class A2aKafkaConditionConfig extends ConditionConfig
{
    public final List<String> agent;
    public final List<String> operation;

    public static A2aKafkaConditionConfigBuilder<A2aKafkaConditionConfig> builder()
    {
        return new A2aKafkaConditionConfigBuilder<>(A2aKafkaConditionConfig.class::cast);
    }

    public static <T> A2aKafkaConditionConfigBuilder<T> builder(
        Function<ConditionConfig, T> mapper)
    {
        return new A2aKafkaConditionConfigBuilder<>(mapper);
    }

    A2aKafkaConditionConfig(
        List<String> agent,
        List<String> operation)
    {
        this.agent = agent;
        this.operation = operation;
    }
}
