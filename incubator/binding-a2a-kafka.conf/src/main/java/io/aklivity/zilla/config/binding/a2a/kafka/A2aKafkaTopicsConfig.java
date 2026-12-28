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

public final class A2aKafkaTopicsConfig extends Config
{
    public final A2aKafkaTopicConfig requests;
    public final A2aKafkaTopicConfig replies;
    public final A2aKafkaTopicConfig notifications;

    public static A2aKafkaTopicsConfigBuilder<A2aKafkaTopicsConfig> builder()
    {
        return new A2aKafkaTopicsConfigBuilder<>(A2aKafkaTopicsConfig.class::cast);
    }

    public static <T> A2aKafkaTopicsConfigBuilder<T> builder(
        Function<A2aKafkaTopicsConfig, T> mapper)
    {
        return new A2aKafkaTopicsConfigBuilder<>(mapper);
    }

    A2aKafkaTopicsConfig(
        A2aKafkaTopicConfig requests,
        A2aKafkaTopicConfig replies,
        A2aKafkaTopicConfig notifications)
    {
        this.requests = requireNonNull(requests);
        this.replies = requireNonNull(replies);
        this.notifications = notifications;
    }
}
