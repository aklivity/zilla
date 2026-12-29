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

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.stream.Collectors.toList;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aEntryConfig;
import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aOptionsConfig;
import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aTopicConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.runtime.binding.kafka.a2a.credentials.KafkaA2aCredentialsProtection;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.credentials.KafkaA2aCredentialsProtectionFactory;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.KafkaAckMode;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler.LongCompletionCallback;
import io.aklivity.zilla.runtime.engine.model.ModelHandler;

public final class KafkaA2aBindingConfig
{
    public final long id;
    public final String name;
    public final String qname;
    public final KindConfig kind;
    public final long entryId;
    public final KafkaA2aOptionsConfig options;
    public final GuardHandler guard;
    public final GuardHandler notificationsGuard;
    public final GuardHandler entryGuard;
    public final KafkaAckMode entryAckMode;
    public final String notificationsTopic;
    public final ModelHandler requestsModel;
    public final ModelHandler repliesModel;
    public final ModelHandler notificationsModel;
    public final List<KafkaA2aRouteConfig> routes;
    public final KafkaA2aCredentialsProtection credentialsProtection;

    private final KafkaA2aCredentials credentialsFormat;
    private final KafkaA2aCredentials notificationsCredentialsFormat;
    private final String entryCredentials;

    public KafkaA2aBindingConfig(
        BindingConfig binding,
        EngineContext context,
        KafkaA2aCredentialsProtectionFactory protection)
    {
        this.id = binding.id;
        this.name = binding.name;
        this.kind = binding.kind;
        this.entryId = binding.entryId;
        this.options = (KafkaA2aOptionsConfig) binding.options;
        this.guard = Optional.ofNullable(options.authorization)
            .map(a -> a.name)
            .map(binding.resolveId::applyAsLong)
            .map(context::supplyGuard)
            .orElse(null);
        this.notificationsGuard = Optional.ofNullable(options.push)
            .map(p -> p.authorization)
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
        this.entryCredentials = Optional.ofNullable(options.entry)
            .map(e -> e.authorization)
            .map(a -> a.credentials)
            .orElse(null);
        this.qname = binding.qname;
        this.notificationsTopic = Optional.ofNullable(options.topics.notifications)
            .map(t -> t.name)
            .orElse(null);
        this.requestsModel = newModel(context, options.topics.requests);
        this.repliesModel = newModel(context, options.topics.replies);
        this.notificationsModel = newModel(context, options.topics.notifications);
        this.entryAckMode = Optional.ofNullable(options.entry)
            .map(e -> e.acks)
            .or(() -> Optional.of(KafkaA2aEntryConfig.ACKS_DEFAULT))
            .map(a -> KafkaAckMode.valueOf(a.toUpperCase(Locale.ROOT)))
            .get();
        this.credentialsFormat = Optional.ofNullable(options.authorization)
            .map(a -> a.credentials)
            .map(KafkaA2aCredentials::new)
            .orElse(null);
        this.notificationsCredentialsFormat = Optional.ofNullable(options.push)
            .map(p -> p.authorization)
            .map(a -> a.credentials)
            .map(KafkaA2aCredentials::new)
            .orElse(null);
        this.credentialsProtection = protection.create(context, binding);
        this.routes = binding.routes.stream()
            .map(r -> new KafkaA2aRouteConfig(r, options.topics))
            .collect(toList());
    }

    public boolean pushed()
    {
        return notificationsTopic != null;
    }

    public String token(
        byte[] credentials)
    {
        final byte[] unprotected = credentials != null && credentialsProtection != null
            ? credentialsProtection.unprotect(credentials)
            : credentials;

        return credentialsFormat != null && unprotected != null
            ? credentialsFormat.extract(new String(unprotected, UTF_8))
            : null;
    }

    public void authorize(
        long traceId,
        long contextId,
        String token,
        LongCompletionCallback completion)
    {
        guard.reauthorize(traceId, id, contextId, token, completion);
    }

    public byte[] notificationsCredentials(
        long sessionId)
    {
        final String token = notificationsGuard != null ? notificationsGuard.credentials(sessionId) : null;

        byte[] credentials = token != null ? notificationsCredentialsFormat.format(token).getBytes(UTF_8) : null;

        if (credentials != null && credentialsProtection != null)
        {
            credentials = credentialsProtection.protect(credentials);
        }

        return credentials;
    }

    public void authorizeEntry(
        long traceId,
        long contextId,
        LongCompletionCallback completion)
    {
        entryGuard.reauthorize(traceId, id, contextId, entryCredentials, completion);
    }

    public void deauthorizeEntry(
        long sessionId)
    {
        entryGuard.deauthorize(sessionId);
    }

    public void deauthorize(
        long sessionId)
    {
        guard.deauthorize(sessionId);
    }

    private static ModelHandler newModel(
        EngineContext context,
        KafkaA2aTopicConfig topic)
    {
        return topic != null && topic.value != null ? context.supplyModel(topic.value) : null;
    }
}
