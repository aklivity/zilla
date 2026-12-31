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
package io.aklivity.zilla.runtime.binding.http.internal.config;

import static io.aklivity.zilla.config.engine.WithConfig.NO_COMPOSITE_ID;
import static java.util.stream.Collectors.toList;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.UnaryOperator;

import io.aklivity.zilla.config.binding.http.HttpConditionConfig;
import io.aklivity.zilla.config.binding.http.HttpWithConfig;
import io.aklivity.zilla.config.engine.RouteConfig;
import io.aklivity.zilla.runtime.binding.http.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.http.internal.types.String8FW;
import io.aklivity.zilla.runtime.common.lang.util.function.LongObjectPredicate;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.limit.RouteAdmission;
import io.aklivity.zilla.runtime.engine.limit.RouteLimiter;

public final class HttpRouteConfig
{
    private static final long NO_AFFINITY = 0L;

    public final long id;

    private final EngineContext context;
    private final List<HttpConditionMatcher> when;
    private final HttpWithResolver with;
    private final LongObjectPredicate<UnaryOperator<String>> authorized;
    private final Map<String8FW, String16FW> overrides;
    private final RouteLimiter limiter;

    public HttpRouteConfig(
        EngineContext context,
        long bindingId,
        RouteConfig route,
        Map<String8FW, String16FW> overrides)
    {
        this.context = context;
        this.id = route.id;
        this.limiter = context.supplyLimiter(bindingId, route);
        this.with = Optional.ofNullable(route.with)
            .map(HttpWithConfig.class::cast)
            .map(HttpWithResolver::new)
            .orElse(null);
        this.when = route.when.stream()
            .map(HttpConditionConfig.class::cast)
            .map(HttpConditionMatcher::new)
            .peek(m -> Optional.ofNullable(with).ifPresent(w -> m.observe(w::onConditionMatched)))
            .collect(toList());
        this.authorized = (session, resolve) -> route.authorized.test(session, resolve);
        this.overrides = new LinkedHashMap<>();
        if (overrides != null)
        {
            this.overrides.putAll(overrides);
        }
    }

    public RouteLimiter limiter()
    {
        return limiter;
    }

    public boolean admit(
        long traceId,
        long authorization,
        RouteAdmission admission)
    {
        return limiter == null || admission.admit(limiter, traceId, authorization);
    }

    public long compositeId()
    {
        return with != null ? with.compositeId() : NO_COMPOSITE_ID;
    }

    public HttpRouteAffinity resolve()
    {
        return new HttpRouteAffinity(
            context.supplyInitialId(id),
            NO_AFFINITY);
    }

    public HttpRouteAffinity resolve(
        long affinity)
    {
        return new HttpRouteAffinity(
            context.supplyInitialId(id, affinity),
            affinity);
    }

    public Map<String8FW, String16FW> overrides()
    {
        if (with != null)
        {
            overrides.putAll(with.resolveOverrides());
        }
        return overrides;
    }

    boolean authorized(
        long authorization,
        Function<String, String> headerByName)
    {
        UnaryOperator<String> resolve = input ->
        {
            String format = input.replace("${method}", "%1$s").replace("${path}", "%2$s");
            return format != input
                ? format.formatted(headerByName.apply(":method"), headerByName.apply(":path"))
                : input;
        };

        return authorized.test(authorization, resolve);
    }

    boolean matches(
        Function<String, String> headerByName)
    {
        boolean matches = when.isEmpty();

        for (int index = 0; !matches && index < when.size(); index++)
        {
            matches = when.get(index).matches(headerByName);
        }

        return matches;
    }
}
