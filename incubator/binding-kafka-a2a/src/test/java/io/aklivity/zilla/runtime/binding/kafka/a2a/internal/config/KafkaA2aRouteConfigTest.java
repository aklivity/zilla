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
import static org.hamcrest.Matchers.equalTo;

import java.util.function.UnaryOperator;

import org.junit.Test;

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

    private static KafkaA2aRouteConfig route(
        LongObjectPredicate<UnaryOperator<String>> authorized)
    {
        final RouteConfig config = RouteConfig.builder()
            .exit("a2a0")
            .build();
        config.authorized = authorized;

        return new KafkaA2aRouteConfig(config);
    }
}
