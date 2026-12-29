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

import io.aklivity.zilla.config.engine.ConfigBuilder;

public final class KafkaA2aTopicsConfigBuilder<T> extends ConfigBuilder<T, KafkaA2aTopicsConfigBuilder<T>>
{
    private final Function<KafkaA2aTopicsConfig, T> mapper;

    private KafkaA2aTopicConfig requests;
    private KafkaA2aTopicConfig replies;
    private KafkaA2aTopicConfig notifications;

    KafkaA2aTopicsConfigBuilder(
        Function<KafkaA2aTopicsConfig, T> mapper)
    {
        this.mapper = mapper;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected Class<KafkaA2aTopicsConfigBuilder<T>> thisType()
    {
        return (Class<KafkaA2aTopicsConfigBuilder<T>>) getClass();
    }

    public KafkaA2aTopicsConfigBuilder<T> requests(
        KafkaA2aTopicConfig requests)
    {
        this.requests = requests;
        return this;
    }

    public KafkaA2aTopicConfigBuilder<KafkaA2aTopicsConfigBuilder<T>> requests()
    {
        return KafkaA2aTopicConfig.builder(this::requests);
    }

    public KafkaA2aTopicsConfigBuilder<T> replies(
        KafkaA2aTopicConfig replies)
    {
        this.replies = replies;
        return this;
    }

    public KafkaA2aTopicConfigBuilder<KafkaA2aTopicsConfigBuilder<T>> replies()
    {
        return KafkaA2aTopicConfig.builder(this::replies);
    }

    public KafkaA2aTopicsConfigBuilder<T> notifications(
        KafkaA2aTopicConfig notifications)
    {
        this.notifications = notifications;
        return this;
    }

    public KafkaA2aTopicConfigBuilder<KafkaA2aTopicsConfigBuilder<T>> notifications()
    {
        return KafkaA2aTopicConfig.builder(this::notifications);
    }

    @Override
    public T build()
    {
        return mapper.apply(new KafkaA2aTopicsConfig(requests, replies, notifications));
    }
}
