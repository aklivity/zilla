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

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.mock;

import org.junit.Test;

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaCapability;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.runtime.engine.EngineContext;

public class A2aKafkaBindingConfigTest
{
    private static final long AUTHORIZED = 1L;
    private static final long UNAUTHORIZED = 2L;

    @Test
    public void shouldResolveRouteWhenAuthorized()
    {
        final A2aKafkaBindingConfig binding = guarded();

        final A2aKafkaRouteConfig route = binding.resolve(AUTHORIZED, "finance", A2aKafkaOperation.MESSAGE_SEND);

        assertThat(route.id, equalTo(12L));
    }

    @Test
    public void shouldNotResolveRouteWhenNotAuthorized()
    {
        final A2aKafkaBindingConfig binding = guarded();

        final A2aKafkaRouteConfig route = binding.resolve(UNAUTHORIZED, "finance", A2aKafkaOperation.MESSAGE_SEND);

        assertThat(route, nullValue());
    }

    @Test
    public void shouldResolveRouteWhenNoGuard()
    {
        final A2aKafkaBindingConfig binding = guarded();

        final A2aKafkaRouteConfig route = binding.resolve(UNAUTHORIZED, "weather", A2aKafkaOperation.MESSAGE_SEND);

        assertThat(route.id, equalTo(11L));
    }

    private static A2aKafkaBindingConfig guarded()
    {
        final BindingConfig config = io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.PROXY)
            .route()
                .exit("kafka0")
                .when()
                    .agent("weather")
                    .build()
                .with()
                    .capability(A2aKafkaCapability.PRODUCE)
                    .topic("a2a-requests")
                    .replyTo("a2a-replies")
                    .build()
                .build()
            .route()
                .exit("kafka0")
                .when()
                    .agent("finance")
                    .build()
                .with()
                    .capability(A2aKafkaCapability.PRODUCE)
                    .topic("a2a-requests")
                    .replyTo("a2a-replies")
                    .build()
                .build()
            .build();

        config.resolveId = name -> 0L;
        config.routes.get(0).id = 11L;
        config.routes.get(0).authorized = (authorization, identity) -> true;
        config.routes.get(1).id = 12L;
        config.routes.get(1).authorized = (authorization, identity) -> authorization == AUTHORIZED;

        return new A2aKafkaBindingConfig(config, mock(EngineContext.class));
    }
}
