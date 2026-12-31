/*
 * Copyright 2021-2026 Aklivity Inc.
 *
 * Aklivity licenses this file to you under the Apache License,
 * version 2.0 (the "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at:
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations
 * under the License.
 */
package io.aklivity.zilla.runtime.binding.mqtt.internal.config;

import static io.aklivity.zilla.config.engine.WithConfig.NO_COMPOSITE_ID;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toMap;

import java.util.List;
import java.util.Map;
import java.util.function.LongFunction;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

import jakarta.json.JsonValue;

import io.aklivity.zilla.config.binding.mqtt.MqttConditionConfig;
import io.aklivity.zilla.config.binding.mqtt.MqttWithConfig;
import io.aklivity.zilla.config.engine.RouteConfig;
import io.aklivity.zilla.runtime.common.lang.util.function.LongObjectBiFunction;
import io.aklivity.zilla.runtime.common.lang.util.function.LongObjectPredicate;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.limit.RouteAdmission;
import io.aklivity.zilla.runtime.engine.limit.RouteLimiter;

public final class MqttRouteConfig
{
    public final long id;
    public final RouteLimiter limiter;

    private final List<MqttConditionMatcher> when;
    private final MqttWithConfig with;
    private final LongObjectPredicate<UnaryOperator<String>> authorized;
    private final Map<String, LongFunction<String>> identities;
    private final Map<String, LongObjectBiFunction<String, JsonValue>> attributors;

    public MqttRouteConfig(
        long bindingId,
        RouteConfig route,
        EngineContext context)
    {
        this.id = route.id;
        this.limiter = context.supplyLimiter(bindingId, route);
        this.identities = route.guarded.stream()
            .collect(toMap(g -> g.name, g -> g.identity));
        this.attributors = route.guarded.stream()
            .collect(Collectors.toMap(g -> g.name, g -> g.attributes));
        this.when = route.when.stream()
            .map(MqttConditionConfig.class::cast)
            .map(c -> new MqttConditionMatcher(this::identity, this::attributor, c))
            .collect(toList());
        this.with = (MqttWithConfig) route.with;
        this.authorized = route.authorized;
    }

    public long compositeId()
    {
        return with != null ? with.compositeId : NO_COMPOSITE_ID;
    }

    boolean authorized(
        long authorization)
    {
        return authorized.test(authorization, UnaryOperator.identity());
    }

    LongFunction<String> identity(
        String guard)
    {
        return identities.get(guard);
    }

    LongObjectBiFunction<String, JsonValue> attributor(
        String guard)
    {
        return attributors.get(guard);
    }

    boolean matchesSession(
        String clientId)
    {
        return when.isEmpty() || when.stream().anyMatch(m -> m.matchesSession(clientId));
    }

    boolean matchesSubscribe(
        long authorization,
        String shareName,
        String topic)
    {
        return when.isEmpty() || when.stream().anyMatch(m -> m.matchesSubscribe(authorization, shareName, topic));
    }

    boolean matchesPublish(
        long authorization,
        String topic)
    {
        return when.isEmpty() || when.stream().anyMatch(m -> m.matchesPublish(authorization, topic));
    }

    boolean admit(
        long traceId,
        long authorization,
        RouteAdmission admission)
    {
        return limiter == null || admission.admit(limiter, traceId, authorization);
    }
}
