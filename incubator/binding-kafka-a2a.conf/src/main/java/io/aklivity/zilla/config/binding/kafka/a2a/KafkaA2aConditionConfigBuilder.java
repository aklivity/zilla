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

import java.util.LinkedList;
import java.util.List;
import java.util.function.Function;

import io.aklivity.zilla.config.engine.ConditionConfig;
import io.aklivity.zilla.config.engine.ConfigBuilder;

public final class KafkaA2aConditionConfigBuilder<T> extends ConfigBuilder<T, KafkaA2aConditionConfigBuilder<T>>
{
    private final Function<ConditionConfig, T> mapper;

    private String topic;
    private String replyTo;
    private List<String> agent;
    private List<String> operation;

    KafkaA2aConditionConfigBuilder(
        Function<ConditionConfig, T> mapper)
    {
        this.mapper = mapper;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected Class<KafkaA2aConditionConfigBuilder<T>> thisType()
    {
        return (Class<KafkaA2aConditionConfigBuilder<T>>) getClass();
    }

    public KafkaA2aConditionConfigBuilder<T> topic(
        String topic)
    {
        this.topic = topic;
        return this;
    }

    public KafkaA2aConditionConfigBuilder<T> replyTo(
        String replyTo)
    {
        this.replyTo = replyTo;
        return this;
    }

    public KafkaA2aConditionConfigBuilder<T> agent(
        String agent)
    {
        if (this.agent == null)
        {
            this.agent = new LinkedList<>();
        }
        this.agent.add(agent);
        return this;
    }

    public KafkaA2aConditionConfigBuilder<T> agents(
        List<String> agent)
    {
        this.agent = agent;
        return this;
    }

    public KafkaA2aConditionConfigBuilder<T> operation(
        String operation)
    {
        if (this.operation == null)
        {
            this.operation = new LinkedList<>();
        }
        this.operation.add(operation);
        return this;
    }

    public KafkaA2aConditionConfigBuilder<T> operations(
        List<String> operation)
    {
        this.operation = operation;
        return this;
    }

    @Override
    public T build()
    {
        return mapper.apply(new KafkaA2aConditionConfig(topic, replyTo, agent, operation));
    }
}
