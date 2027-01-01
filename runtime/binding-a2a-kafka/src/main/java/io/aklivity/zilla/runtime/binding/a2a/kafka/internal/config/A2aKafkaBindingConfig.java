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

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.stream.Collectors.toList;

import java.util.List;
import java.util.Optional;
import java.util.function.ToLongFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaAuthorizationConfig;
import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaOptionsConfig;
import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaTopicConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.runtime.binding.a2a.kafka.credentials.A2aKafkaCredentialsProtection;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.credentials.A2aKafkaCredentialsProtectionFactory;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler.LongCompletionCallback;
import io.aklivity.zilla.runtime.engine.model.ModelHandler;

public final class A2aKafkaBindingConfig
{
    private static final String CREDENTIALS_PLACEHOLDER = "{credentials}";

    public final long id;
    public final String name;
    public final KindConfig kind;
    public final A2aKafkaOptionsConfig options;
    public final GuardHandler guard;
    public final GuardHandler notificationsGuard;
    public final List<A2aKafkaRouteConfig> routes;
    public final ModelHandler requestsModel;
    public final ModelHandler repliesModel;
    public final ModelHandler notificationsModel;
    public final ToLongFunction<String> resolveId;
    public final A2aKafkaCredentialsProtection credentialsProtection;

    private final String credentialsExpression;
    private final Pattern notificationsCredentialsPattern;

    public A2aKafkaBindingConfig(
        BindingConfig binding,
        EngineContext context,
        A2aKafkaCredentialsProtectionFactory protection)
    {
        this.id = binding.id;
        this.name = binding.name;
        this.kind = binding.kind;
        this.options = (A2aKafkaOptionsConfig) binding.options;
        this.guard = Optional.ofNullable(options.authorization)
            .map(a -> a.name)
            .map(binding.resolveId::applyAsLong)
            .map(context::supplyGuard)
            .orElse(null);
        this.credentialsExpression = Optional.ofNullable(options.authorization)
            .map(a -> a.credentials)
            .orElse(null);
        final A2aKafkaAuthorizationConfig notificationsAuthorization = Optional.ofNullable(options.push)
            .map(p -> p.authorization)
            .orElse(null);
        this.notificationsGuard = Optional.ofNullable(notificationsAuthorization)
            .map(a -> a.name)
            .map(binding.resolveId::applyAsLong)
            .map(context::supplyGuard)
            .orElse(null);
        this.notificationsCredentialsPattern = Optional.ofNullable(notificationsAuthorization)
            .map(a -> a.credentials)
            .map(c -> Pattern.compile(c.replace(CREDENTIALS_PLACEHOLDER, "(?<credentials>[^\\s]+)")))
            .orElse(null);
        this.resolveId = binding.resolveId;
        this.credentialsProtection = protection.create(context, binding);
        this.requestsModel = model(context, options.topics.requests);
        this.repliesModel = model(context, options.topics.replies);
        this.notificationsModel = model(context, options.topics.notifications);
        this.routes = binding.routes.stream()
            .map(r -> new A2aKafkaRouteConfig(r, options.topics))
            .collect(toList());
    }

    private static ModelHandler model(
        EngineContext context,
        A2aKafkaTopicConfig topic)
    {
        return topic != null && topic.value != null ? context.supplyModel(topic.value) : null;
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

    public boolean pushed()
    {
        return options.topics.notifications != null;
    }

    public boolean holdsCredentials(
        long authorization)
    {
        return guard != null && (authorization & GuardHandler.MASK_AUTHORIZED) != 0L && guard.credentials(authorization) != null;
    }

    public byte[] credentials(
        long authorization)
    {
        final String credentials = guard != null && (authorization & GuardHandler.MASK_AUTHORIZED) != 0L
            ? guard.credentials(authorization)
            : null;

        byte[] header = credentials != null
            ? credentialsExpression.replace(CREDENTIALS_PLACEHOLDER, credentials).getBytes(UTF_8)
            : null;

        if (header != null && credentialsProtection != null)
        {
            header = credentialsProtection.protect(header);
        }

        return header;
    }

    public boolean authorize(
        long traceId,
        long contextId,
        byte[] credentials,
        LongCompletionCallback completion)
    {
        final byte[] unprotected = credentials != null && credentialsProtection != null
            ? credentialsProtection.unprotect(credentials)
            : credentials;
        final Matcher matcher = unprotected != null && notificationsCredentialsPattern != null
            ? notificationsCredentialsPattern.matcher(new String(unprotected, UTF_8))
            : null;
        final String token = matcher != null && matcher.matches() ? matcher.group("credentials") : null;

        if (token != null)
        {
            notificationsGuard.reauthorize(traceId, id, contextId, token, completion);
        }

        return token != null;
    }
}
