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

import io.aklivity.zilla.config.engine.OptionsConfig;

public final class KafkaA2aOptionsConfig extends OptionsConfig
{
    public static final String ACKS_DEFAULT = "in_sync_replicas";

    public static final KafkaA2aOptionsConfig DEFAULT =
        new KafkaA2aOptionsConfig(
            ACKS_DEFAULT,
            new KafkaA2aCorrelationConfig(
                KafkaA2aCorrelationConfig.OPERATION_DEFAULT,
                KafkaA2aCorrelationConfig.AGENT_DEFAULT,
                KafkaA2aCorrelationConfig.CORRELATION_ID_DEFAULT,
                KafkaA2aCorrelationConfig.REPLY_TO_DEFAULT,
                KafkaA2aCorrelationConfig.EXTENSIONS_DEFAULT,
                KafkaA2aCorrelationConfig.CREDENTIALS_DEFAULT),
            null,
            null);

    public final String acks;
    public final KafkaA2aCorrelationConfig correlation;
    public final KafkaA2aAuthorizationConfig authorization;
    public final KafkaA2aEntryConfig entry;

    public static KafkaA2aOptionsConfigBuilder<KafkaA2aOptionsConfig> builder()
    {
        return new KafkaA2aOptionsConfigBuilder<>(KafkaA2aOptionsConfig.class::cast);
    }

    public static <T> KafkaA2aOptionsConfigBuilder<T> builder(
        Function<OptionsConfig, T> mapper)
    {
        return new KafkaA2aOptionsConfigBuilder<>(mapper);
    }

    KafkaA2aOptionsConfig(
        String acks,
        KafkaA2aCorrelationConfig correlation,
        KafkaA2aAuthorizationConfig authorization,
        KafkaA2aEntryConfig entry)
    {
        super(null, null);
        this.acks = acks;
        this.correlation = correlation;
        this.authorization = authorization;
        this.entry = entry;
    }
}
