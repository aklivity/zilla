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

public final class A2aKafkaCorrelationConfig extends Config
{
    public static final String OPERATION_DEFAULT = "zilla:operation";
    public static final String AGENT_DEFAULT = "zilla:agent";
    public static final String CORRELATION_ID_DEFAULT = "zilla:correlation-id";
    public static final String CONFIG_ID_DEFAULT = "zilla:config-id";
    public static final String REPLY_TO_DEFAULT = "zilla:reply-to";
    public static final String EXTENSIONS_DEFAULT = "zilla:extensions";
    public static final String CREDENTIALS_DEFAULT = "zilla:credentials";

    public final String operation;
    public final String agent;
    public final String correlationId;
    public final String configId;
    public final String replyTo;
    public final String extensions;
    public final String credentials;
    public final String requestsTopic;
    public final String repliesTopic;

    public static A2aKafkaCorrelationConfigBuilder<A2aKafkaCorrelationConfig> builder()
    {
        return new A2aKafkaCorrelationConfigBuilder<>(A2aKafkaCorrelationConfig.class::cast);
    }

    public static <T> A2aKafkaCorrelationConfigBuilder<T> builder(
        Function<A2aKafkaCorrelationConfig, T> mapper)
    {
        return new A2aKafkaCorrelationConfigBuilder<>(mapper);
    }

    A2aKafkaCorrelationConfig(
        String operation,
        String agent,
        String correlationId,
        String configId,
        String replyTo,
        String extensions,
        String credentials,
        String requestsTopic,
        String repliesTopic)
    {
        this.operation = operation;
        this.agent = agent;
        this.correlationId = correlationId;
        this.configId = configId;
        this.replyTo = replyTo;
        this.extensions = extensions;
        this.credentials = credentials;
        this.requestsTopic = requireNonNull(requestsTopic);
        this.repliesTopic = requireNonNull(repliesTopic);
    }
}
