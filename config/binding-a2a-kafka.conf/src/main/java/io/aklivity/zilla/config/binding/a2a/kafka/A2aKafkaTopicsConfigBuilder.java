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

import io.aklivity.zilla.config.engine.ConfigBuilder;

public final class A2aKafkaTopicsConfigBuilder<T> extends ConfigBuilder<T, A2aKafkaTopicsConfigBuilder<T>>
{
    private final Function<A2aKafkaTopicsConfig, T> mapper;

    private A2aKafkaTopicConfig requests;
    private A2aKafkaTopicConfig replies;
    private A2aKafkaTopicConfig notifications;

    A2aKafkaTopicsConfigBuilder(
        Function<A2aKafkaTopicsConfig, T> mapper)
    {
        this.mapper = mapper;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected Class<A2aKafkaTopicsConfigBuilder<T>> thisType()
    {
        return (Class<A2aKafkaTopicsConfigBuilder<T>>) getClass();
    }

    public A2aKafkaTopicsConfigBuilder<T> requests(
        A2aKafkaTopicConfig requests)
    {
        this.requests = requests;
        return this;
    }

    public A2aKafkaTopicConfigBuilder<A2aKafkaTopicsConfigBuilder<T>> requests()
    {
        return A2aKafkaTopicConfig.builder(this::requests);
    }

    public A2aKafkaTopicsConfigBuilder<T> replies(
        A2aKafkaTopicConfig replies)
    {
        this.replies = replies;
        return this;
    }

    public A2aKafkaTopicConfigBuilder<A2aKafkaTopicsConfigBuilder<T>> replies()
    {
        return A2aKafkaTopicConfig.builder(this::replies);
    }

    public A2aKafkaTopicsConfigBuilder<T> notifications(
        A2aKafkaTopicConfig notifications)
    {
        this.notifications = notifications;
        return this;
    }

    public A2aKafkaTopicConfigBuilder<A2aKafkaTopicsConfigBuilder<T>> notifications()
    {
        return A2aKafkaTopicConfig.builder(this::notifications);
    }

    @Override
    public T build()
    {
        return mapper.apply(new A2aKafkaTopicsConfig(requests, replies, notifications));
    }
}
