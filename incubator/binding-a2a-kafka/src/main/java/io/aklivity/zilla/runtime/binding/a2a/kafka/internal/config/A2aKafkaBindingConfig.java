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

import static io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaOptionsConfig.DEFAULT;
import static java.util.stream.Collectors.toList;

import java.util.List;
import java.util.Optional;

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaOptionsConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;

public final class A2aKafkaBindingConfig
{
    private static final String CREDENTIALS_PLACEHOLDER = "{credentials}";

    public final long id;
    public final String name;
    public final KindConfig kind;
    public final A2aKafkaOptionsConfig options;
    public final GuardHandler guard;
    public final List<A2aKafkaRouteConfig> routes;

    private final String credentialsExpression;

    public A2aKafkaBindingConfig(
        BindingConfig binding,
        EngineContext context)
    {
        this.id = binding.id;
        this.name = binding.name;
        this.kind = binding.kind;
        this.options = Optional.ofNullable(binding.options)
            .map(A2aKafkaOptionsConfig.class::cast)
            .orElse(DEFAULT);
        this.guard = Optional.ofNullable(options.authorization)
            .map(a -> a.name)
            .map(binding.resolveId::applyAsLong)
            .map(context::supplyGuard)
            .orElse(null);
        this.credentialsExpression = Optional.ofNullable(options.authorization)
            .map(a -> a.credentials)
            .orElse(null);
        this.routes = binding.routes.stream()
            .map(r -> new A2aKafkaRouteConfig(r, options.correlation))
            .collect(toList());
    }

    public A2aKafkaRouteConfig resolve(
        long authorization,
        String agent,
        A2aKafkaOperation operation)
    {
        return routes.stream()
            .filter(r -> r.matches(agent, operation) && r.authorized(authorization))
            .findFirst()
            .orElse(null);
    }

    public String credentials(
        long authorization)
    {
        final String credentials = guard != null && (authorization & GuardHandler.MASK_AUTHORIZED) != 0L
            ? guard.credentials(authorization)
            : null;

        return credentials != null
            ? credentialsExpression.replace(CREDENTIALS_PLACEHOLDER, credentials)
            : null;
    }
}
