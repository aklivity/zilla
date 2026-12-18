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
package io.aklivity.zilla.runtime.binding.a2a.kafka.internal.config;

import static java.util.function.UnaryOperator.identity;
import static java.util.stream.Collectors.toList;

import java.util.List;
import java.util.function.UnaryOperator;

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaConditionConfig;
import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaCorrelationConfig;
import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaWithConfig;
import io.aklivity.zilla.config.engine.RouteConfig;
import io.aklivity.zilla.runtime.common.lang.util.function.LongObjectPredicate;

public final class A2aKafkaRouteConfig
{
    public final long id;
    public final A2aKafkaWithConfig with;

    private final List<A2aKafkaConditionMatcher> when;
    private final LongObjectPredicate<UnaryOperator<String>> authorized;

    public A2aKafkaRouteConfig(
        RouteConfig route,
        A2aKafkaCorrelationConfig correlation)
    {
        this.id = route.id;
        this.with = resolve((A2aKafkaWithConfig) route.with, correlation);
        this.when = route.when.stream()
            .map(A2aKafkaConditionConfig.class::cast)
            .map(A2aKafkaConditionMatcher::new)
            .collect(toList());
        this.authorized = route.authorized;
    }

    public boolean authorized(
        long authorization)
    {
        return authorized == null || authorized.test(authorization, identity());
    }

    boolean matches(
        String agent,
        A2aKafkaOperation operation)
    {
        return when.isEmpty() || when.stream().anyMatch(m -> m.matches(agent, operation));
    }

    private static A2aKafkaWithConfig resolve(
        A2aKafkaWithConfig with,
        A2aKafkaCorrelationConfig correlation)
    {
        return A2aKafkaWithConfig.builder()
            .topic(with != null && with.topic != null ? with.topic : correlation.requestsTopic)
            .acks(with != null ? with.acks : A2aKafkaWithConfig.ACKS_DEFAULT)
            .replyTo(with != null && with.replyTo != null ? with.replyTo : correlation.repliesTopic)
            .build();
    }
}
