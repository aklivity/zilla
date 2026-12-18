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

import io.aklivity.zilla.config.engine.OptionsConfig;

public final class A2aKafkaOptionsConfig extends OptionsConfig
{
    public static final A2aKafkaOptionsConfig DEFAULT =
        new A2aKafkaOptionsConfig(
            new A2aKafkaCorrelationConfig(
                A2aKafkaCorrelationConfig.OPERATION_DEFAULT,
                A2aKafkaCorrelationConfig.AGENT_DEFAULT,
                A2aKafkaCorrelationConfig.CORRELATION_ID_DEFAULT,
                A2aKafkaCorrelationConfig.REPLY_TO_DEFAULT,
                A2aKafkaCorrelationConfig.EXTENSIONS_DEFAULT,
                A2aKafkaCorrelationConfig.CREDENTIALS_DEFAULT,
                A2aKafkaCorrelationConfig.REQUESTS_TOPIC_DEFAULT,
                A2aKafkaCorrelationConfig.REPLIES_TOPIC_DEFAULT),
            null);

    public final A2aKafkaCorrelationConfig correlation;
    public final A2aKafkaAuthorizationConfig authorization;

    public static A2aKafkaOptionsConfigBuilder<A2aKafkaOptionsConfig> builder()
    {
        return new A2aKafkaOptionsConfigBuilder<>(A2aKafkaOptionsConfig.class::cast);
    }

    public static <T> A2aKafkaOptionsConfigBuilder<T> builder(
        Function<OptionsConfig, T> mapper)
    {
        return new A2aKafkaOptionsConfigBuilder<>(mapper);
    }

    A2aKafkaOptionsConfig(
        A2aKafkaCorrelationConfig correlation,
        A2aKafkaAuthorizationConfig authorization)
    {
        super(null, null);
        this.correlation = correlation;
        this.authorization = authorization;
    }
}
