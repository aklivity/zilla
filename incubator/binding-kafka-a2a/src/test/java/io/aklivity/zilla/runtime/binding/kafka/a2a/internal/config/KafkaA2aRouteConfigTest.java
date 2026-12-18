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

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;

import java.util.function.UnaryOperator;

import org.junit.Test;

import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aConditionConfig;
import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aCorrelationConfig;
import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aOptionsConfig;
import io.aklivity.zilla.config.engine.RouteConfig;
import io.aklivity.zilla.runtime.common.lang.util.function.LongObjectPredicate;

public class KafkaA2aRouteConfigTest
{
    private static final long AUTHORIZED = 1L;
    private static final long UNAUTHORIZED = 2L;

    @Test
    public void shouldAuthorizeWhenNoGuard()
    {
        final KafkaA2aRouteConfig route = route(null);

        assertThat(route.authorized(UNAUTHORIZED), equalTo(true));
    }

    @Test
    public void shouldAuthorizeWhenGuardGrants()
    {
        final KafkaA2aRouteConfig route = route((authorization, identity) -> authorization == AUTHORIZED);

        assertThat(route.authorized(AUTHORIZED), equalTo(true));
    }

    @Test
    public void shouldNotAuthorizeWhenGuardDenies()
    {
        final KafkaA2aRouteConfig route = route((authorization, identity) -> authorization == AUTHORIZED);

        assertThat(route.authorized(UNAUTHORIZED), equalTo(false));
    }

    @Test
    public void shouldConsumeDefaultRequestsTopicWhenWhenOmitted()
    {
        final RouteConfig config = RouteConfig.builder()
            .exit("a2a0")
            .build();

        final KafkaA2aRouteConfig route = new KafkaA2aRouteConfig(config, KafkaA2aOptionsConfig.DEFAULT.correlation);

        assertThat(route.when, hasSize(1));
        assertThat(route.when.get(0).topic, equalTo("a2a-requests"));
        assertThat(route.when.get(0).replyTo, nullValue());
        assertThat(route.when.get(0).agent, nullValue());
        assertThat(route.when.get(0).operation, nullValue());
    }

    @Test
    public void shouldConsumeDefaultRequestsTopicWhenTopicOmitted()
    {
        final KafkaA2aRouteConfig route = route(KafkaA2aConditionConfig.builder()
            .replyTo("a2a-replies")
            .agent("weather")
            .operation("SendMessage")
            .build(), KafkaA2aOptionsConfig.DEFAULT.correlation);

        assertThat(route.when, hasSize(1));
        assertThat(route.when.get(0).topic, equalTo("a2a-requests"));
        assertThat(route.when.get(0).replyTo, equalTo("a2a-replies"));
        assertThat(route.when.get(0).agent, contains("weather"));
        assertThat(route.when.get(0).operation, contains("SendMessage"));
    }

    @Test
    public void shouldConsumeAgentsAndOperationsFromLists()
    {
        final KafkaA2aRouteConfig route = route(KafkaA2aConditionConfig.builder()
            .replyTo("a2a-replies")
            .agent("weather")
            .agent("finance")
            .operation("SendMessage")
            .operation("GetTask")
            .build(), KafkaA2aOptionsConfig.DEFAULT.correlation);

        assertThat(route.when, hasSize(1));
        assertThat(route.when.get(0).agent, contains("weather", "finance"));
        assertThat(route.when.get(0).operation, contains("SendMessage", "GetTask"));
    }

    @Test
    public void shouldConsumeCorrelationRequestsTopicWhenTopicOmitted()
    {
        final KafkaA2aCorrelationConfig correlation = KafkaA2aCorrelationConfig.builder()
            .requestsTopic("x-requests")
            .build();

        final KafkaA2aRouteConfig route = route(KafkaA2aConditionConfig.builder()
            .replyTo("a2a-replies")
            .build(), correlation);

        assertThat(route.when.get(0).topic, equalTo("x-requests"));
    }

    @Test
    public void shouldConsumeConditionTopicOverridingCorrelationRequestsTopic()
    {
        final KafkaA2aCorrelationConfig correlation = KafkaA2aCorrelationConfig.builder()
            .requestsTopic("x-requests")
            .build();

        final KafkaA2aRouteConfig route = route(KafkaA2aConditionConfig.builder()
            .topic("weather-requests")
            .replyTo("a2a-replies")
            .build(), correlation);

        assertThat(route.when.get(0).topic, equalTo("weather-requests"));
    }

    private static KafkaA2aRouteConfig route(
        LongObjectPredicate<UnaryOperator<String>> authorized)
    {
        final RouteConfig config = RouteConfig.builder()
            .exit("a2a0")
            .build();
        config.authorized = authorized;

        return new KafkaA2aRouteConfig(config, KafkaA2aOptionsConfig.DEFAULT.correlation);
    }

    private static KafkaA2aRouteConfig route(
        KafkaA2aConditionConfig condition,
        KafkaA2aCorrelationConfig correlation)
    {
        final RouteConfig config = RouteConfig.builder()
            .exit("a2a0")
            .when(condition)
            .build();

        return new KafkaA2aRouteConfig(config, correlation);
    }
}
