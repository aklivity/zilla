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
import io.aklivity.zilla.config.engine.WithConfig;

public final class A2aKafkaWithConfigBuilder<T> extends ConfigBuilder<T, A2aKafkaWithConfigBuilder<T>>
{
    private final Function<WithConfig, T> mapper;

    private A2aKafkaCapability capability;
    private String topic;
    private String acks = A2aKafkaWithConfig.ACKS_DEFAULT;
    private String replyTo;

    A2aKafkaWithConfigBuilder(
        Function<WithConfig, T> mapper)
    {
        this.mapper = mapper;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected Class<A2aKafkaWithConfigBuilder<T>> thisType()
    {
        return (Class<A2aKafkaWithConfigBuilder<T>>) getClass();
    }

    public A2aKafkaWithConfigBuilder<T> capability(
        A2aKafkaCapability capability)
    {
        this.capability = capability;
        return this;
    }

    public A2aKafkaWithConfigBuilder<T> topic(
        String topic)
    {
        this.topic = topic;
        return this;
    }

    public A2aKafkaWithConfigBuilder<T> acks(
        String acks)
    {
        this.acks = acks;
        return this;
    }

    public A2aKafkaWithConfigBuilder<T> replyTo(
        String replyTo)
    {
        this.replyTo = replyTo;
        return this;
    }

    @Override
    public T build()
    {
        return mapper.apply(new A2aKafkaWithConfig(capability, topic, acks, replyTo));
    }
}
