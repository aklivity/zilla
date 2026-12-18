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
package io.aklivity.zilla.runtime.binding.kafka.a2a.internal.config;

import static java.util.function.UnaryOperator.identity;
import static java.util.stream.Collectors.toList;

import java.util.List;
import java.util.function.UnaryOperator;

import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aConditionConfig;
import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aCorrelationConfig;
import io.aklivity.zilla.config.engine.RouteConfig;
import io.aklivity.zilla.runtime.common.lang.util.function.LongObjectPredicate;

public final class KafkaA2aRouteConfig
{
    public final long id;
    public final List<KafkaA2aConditionConfig> when;

    private final LongObjectPredicate<UnaryOperator<String>> authorized;

    public KafkaA2aRouteConfig(
        RouteConfig route,
        KafkaA2aCorrelationConfig correlation)
    {
        this.id = route.id;
        this.when = route.when.isEmpty()
            ? List.of(resolve(KafkaA2aConditionConfig.builder().build(), correlation))
            : route.when.stream()
                .map(KafkaA2aConditionConfig.class::cast)
                .map(c -> resolve(c, correlation))
                .collect(toList());
        this.authorized = route.authorized;
    }

    public boolean authorized(
        long authorization)
    {
        return authorized == null || authorized.test(authorization, identity());
    }

    private static KafkaA2aConditionConfig resolve(
        KafkaA2aConditionConfig condition,
        KafkaA2aCorrelationConfig correlation)
    {
        return KafkaA2aConditionConfig.builder()
            .topic(condition.topic != null ? condition.topic : correlation.requestsTopic)
            .replyTo(condition.replyTo)
            .agents(condition.agent)
            .operations(condition.operation)
            .build();
    }
}
