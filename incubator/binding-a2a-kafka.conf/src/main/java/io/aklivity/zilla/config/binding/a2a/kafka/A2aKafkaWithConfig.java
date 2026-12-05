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

import java.util.function.Function;

import io.aklivity.zilla.config.engine.WithConfig;

public final class A2aKafkaWithConfig extends WithConfig
{
    public static final String ACKS_DEFAULT = "in_sync_replicas";

    public final A2aKafkaCapability capability;
    public final String topic;
    public final String acks;
    public final String replyTo;

    public static A2aKafkaWithConfigBuilder<A2aKafkaWithConfig> builder()
    {
        return new A2aKafkaWithConfigBuilder<>(A2aKafkaWithConfig.class::cast);
    }

    public static <T> A2aKafkaWithConfigBuilder<T> builder(
        Function<WithConfig, T> mapper)
    {
        return new A2aKafkaWithConfigBuilder<>(mapper);
    }

    A2aKafkaWithConfig(
        A2aKafkaCapability capability,
        String topic,
        String acks,
        String replyTo)
    {
        this.capability = capability;
        this.topic = topic;
        this.acks = acks;
        this.replyTo = replyTo;
    }
}
