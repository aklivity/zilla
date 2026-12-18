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

import static io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aOptionsConfig.DEFAULT;
import static java.util.stream.Collectors.toList;

import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aEntryConfig;
import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aOptionsConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;

public final class KafkaA2aBindingConfig
{
    private static final String CREDENTIALS_PLACEHOLDER = "{credentials}";

    public final long id;
    public final String name;
    public final KindConfig kind;
    public final long entryId;
    public final KafkaA2aOptionsConfig options;
    public final GuardHandler guard;
    public final GuardHandler entryGuard;
    public final String entryAcks;
    public final List<KafkaA2aRouteConfig> routes;

    private final Pattern credentialsPattern;
    private final String entryCredentials;

    public KafkaA2aBindingConfig(
        BindingConfig binding,
        EngineContext context)
    {
        this.id = binding.id;
        this.name = binding.name;
        this.kind = binding.kind;
        this.entryId = binding.entryId;
        this.options = Optional.ofNullable(binding.options)
            .map(KafkaA2aOptionsConfig.class::cast)
            .orElse(DEFAULT);
        this.guard = Optional.ofNullable(options.authorization)
            .map(a -> a.name)
            .map(binding.resolveId::applyAsLong)
            .map(context::supplyGuard)
            .orElse(null);
        this.entryGuard = Optional.ofNullable(options.entry)
            .map(e -> e.authorization)
            .map(a -> a.name)
            .map(binding.resolveId::applyAsLong)
            .map(context::supplyGuard)
            .orElse(null);
        this.entryAcks = Optional.ofNullable(options.entry)
            .map(e -> e.acks)
            .orElse(KafkaA2aEntryConfig.ACKS_DEFAULT);
        this.entryCredentials = Optional.ofNullable(options.entry)
            .map(e -> e.authorization)
            .map(a -> a.credentials)
            .orElse(null);
        this.credentialsPattern = Optional.ofNullable(options.authorization)
            .map(a -> a.credentials)
            .map(c -> Pattern.compile(c.replace(CREDENTIALS_PLACEHOLDER, "(?<credentials>[^\\s]+)")))
            .orElse(null);
        this.routes = binding.routes.stream()
            .map(r -> new KafkaA2aRouteConfig(r, options.correlation))
            .collect(toList());
    }

    public long authorize(
        long traceId,
        long contextId,
        String credentials)
    {
        final Matcher credentialsMatcher = credentials != null ? credentialsPattern.matcher(credentials) : null;
        final String token = credentialsMatcher != null && credentialsMatcher.matches()
            ? credentialsMatcher.group("credentials")
            : null;

        return token != null
            ? guard.reauthorize(traceId, id, contextId, token)
            : GuardHandler.NOT_AUTHORIZED;
    }

    public long authorizeEntry(
        long traceId)
    {
        return entryGuard != null
            ? entryGuard.reauthorize(traceId, id, 0L, entryCredentials)
            : GuardHandler.NOT_AUTHORIZED;
    }

    public void deauthorize(
        long sessionId)
    {
        guard.deauthorize(sessionId);
    }
}
