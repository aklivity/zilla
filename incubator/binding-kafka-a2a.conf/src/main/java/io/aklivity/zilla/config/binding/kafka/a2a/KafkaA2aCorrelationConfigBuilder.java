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

public final class KafkaA2aCorrelationConfigBuilder<T> extends ConfigBuilder<T, KafkaA2aCorrelationConfigBuilder<T>>
{
    private final Function<KafkaA2aCorrelationConfig, T> mapper;

    private String operation = KafkaA2aCorrelationConfig.OPERATION_DEFAULT;
    private String agent = KafkaA2aCorrelationConfig.AGENT_DEFAULT;
    private String correlationId = KafkaA2aCorrelationConfig.CORRELATION_ID_DEFAULT;
    private String configId = KafkaA2aCorrelationConfig.CONFIG_ID_DEFAULT;
    private String replyTo = KafkaA2aCorrelationConfig.REPLY_TO_DEFAULT;
    private String extensions = KafkaA2aCorrelationConfig.EXTENSIONS_DEFAULT;
    private String credentials = KafkaA2aCorrelationConfig.CREDENTIALS_DEFAULT;
    private String requestsTopic;

    KafkaA2aCorrelationConfigBuilder(
        Function<KafkaA2aCorrelationConfig, T> mapper)
    {
        this.mapper = mapper;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected Class<KafkaA2aCorrelationConfigBuilder<T>> thisType()
    {
        return (Class<KafkaA2aCorrelationConfigBuilder<T>>) getClass();
    }

    public KafkaA2aCorrelationConfigBuilder<T> operation(
        String operation)
    {
        this.operation = operation;
        return this;
    }

    public KafkaA2aCorrelationConfigBuilder<T> agent(
        String agent)
    {
        this.agent = agent;
        return this;
    }

    public KafkaA2aCorrelationConfigBuilder<T> correlationId(
        String correlationId)
    {
        this.correlationId = correlationId;
        return this;
    }

    public KafkaA2aCorrelationConfigBuilder<T> configId(
        String configId)
    {
        this.configId = configId;
        return this;
    }

    public KafkaA2aCorrelationConfigBuilder<T> replyTo(
        String replyTo)
    {
        this.replyTo = replyTo;
        return this;
    }

    public KafkaA2aCorrelationConfigBuilder<T> extensions(
        String extensions)
    {
        this.extensions = extensions;
        return this;
    }

    public KafkaA2aCorrelationConfigBuilder<T> credentials(
        String credentials)
    {
        this.credentials = credentials;
        return this;
    }

    public KafkaA2aCorrelationConfigBuilder<T> requestsTopic(
        String requestsTopic)
    {
        this.requestsTopic = requestsTopic;
        return this;
    }

    @Override
    public T build()
    {
        return mapper.apply(new KafkaA2aCorrelationConfig(
            operation, agent, correlationId, configId, replyTo, extensions, credentials, requestsTopic));
    }
}
