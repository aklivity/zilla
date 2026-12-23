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

public final class A2aKafkaCorrelationConfigBuilder<T> extends ConfigBuilder<T, A2aKafkaCorrelationConfigBuilder<T>>
{
    private final Function<A2aKafkaCorrelationConfig, T> mapper;

    private String operation = A2aKafkaCorrelationConfig.OPERATION_DEFAULT;
    private String agent = A2aKafkaCorrelationConfig.AGENT_DEFAULT;
    private String correlationId = A2aKafkaCorrelationConfig.CORRELATION_ID_DEFAULT;
    private String configId = A2aKafkaCorrelationConfig.CONFIG_ID_DEFAULT;
    private String replyTo = A2aKafkaCorrelationConfig.REPLY_TO_DEFAULT;
    private String extensions = A2aKafkaCorrelationConfig.EXTENSIONS_DEFAULT;
    private String credentials = A2aKafkaCorrelationConfig.CREDENTIALS_DEFAULT;
    private String requestsTopic;
    private String repliesTopic;

    A2aKafkaCorrelationConfigBuilder(
        Function<A2aKafkaCorrelationConfig, T> mapper)
    {
        this.mapper = mapper;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected Class<A2aKafkaCorrelationConfigBuilder<T>> thisType()
    {
        return (Class<A2aKafkaCorrelationConfigBuilder<T>>) getClass();
    }

    public A2aKafkaCorrelationConfigBuilder<T> operation(
        String operation)
    {
        this.operation = operation;
        return this;
    }

    public A2aKafkaCorrelationConfigBuilder<T> agent(
        String agent)
    {
        this.agent = agent;
        return this;
    }

    public A2aKafkaCorrelationConfigBuilder<T> correlationId(
        String correlationId)
    {
        this.correlationId = correlationId;
        return this;
    }

    public A2aKafkaCorrelationConfigBuilder<T> configId(
        String configId)
    {
        this.configId = configId;
        return this;
    }

    public A2aKafkaCorrelationConfigBuilder<T> replyTo(
        String replyTo)
    {
        this.replyTo = replyTo;
        return this;
    }

    public A2aKafkaCorrelationConfigBuilder<T> extensions(
        String extensions)
    {
        this.extensions = extensions;
        return this;
    }

    public A2aKafkaCorrelationConfigBuilder<T> credentials(
        String credentials)
    {
        this.credentials = credentials;
        return this;
    }

    public A2aKafkaCorrelationConfigBuilder<T> requestsTopic(
        String requestsTopic)
    {
        this.requestsTopic = requestsTopic;
        return this;
    }

    public A2aKafkaCorrelationConfigBuilder<T> repliesTopic(
        String repliesTopic)
    {
        this.repliesTopic = repliesTopic;
        return this;
    }

    @Override
    public T build()
    {
        return mapper.apply(new A2aKafkaCorrelationConfig(
            operation, agent, correlationId, configId, replyTo, extensions, credentials,
            requestsTopic, repliesTopic));
    }
}
