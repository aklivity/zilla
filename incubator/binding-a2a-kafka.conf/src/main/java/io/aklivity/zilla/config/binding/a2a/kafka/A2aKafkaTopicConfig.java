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

import io.aklivity.zilla.config.engine.Config;
import io.aklivity.zilla.config.engine.ModelConfig;

public final class A2aKafkaTopicConfig extends Config.Extensible
{
    public final String name;
    public final ModelConfig value;

    public static A2aKafkaTopicConfigBuilder<A2aKafkaTopicConfig> builder()
    {
        return new A2aKafkaTopicConfigBuilder<>(A2aKafkaTopicConfig.class::cast);
    }

    public static <T> A2aKafkaTopicConfigBuilder<T> builder(
        Function<A2aKafkaTopicConfig, T> mapper)
    {
        return new A2aKafkaTopicConfigBuilder<>(mapper);
    }

    A2aKafkaTopicConfig(
        String name,
        ModelConfig value,
        List<Config.Reference> refs)
    {
        super(null, refs);
        this.name = name;
        this.value = value;
    }
}
