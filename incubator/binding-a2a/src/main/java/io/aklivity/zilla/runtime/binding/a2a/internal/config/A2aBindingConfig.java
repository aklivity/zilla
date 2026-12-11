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
package io.aklivity.zilla.runtime.binding.a2a.internal.config;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.aklivity.zilla.config.binding.a2a.A2aAuthorizationConfig;
import io.aklivity.zilla.config.binding.a2a.A2aOptionsConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.binding.a2a.internal.dialect.A2aDialects;
import io.aklivity.zilla.runtime.binding.a2a.internal.push.A2aPushPolicy;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBearerError;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.store.StoreHandler;

public final class A2aBindingConfig
{
    public static final String CREDENTIALS_PLACEHOLDER = "{credentials}";

    private static final String DEFAULT_CALLBACK = "auth/callback";
    private static final String HTTP_HEADER_AUTHORIZATION = "authorization";
    private static final String PATH_ROOT = "/";
    private static final String WELL_KNOWN = "/.well-known/";
    private static final String WELL_KNOWN_CARD = "/.well-known/agent-card.json";
    private static final String WELL_KNOWN_LEGACY_CARD = "/.well-known/agent.json";

    private static final Runnable NOOP = () ->
    {
    };

    public final long id;
    public final A2aOptionsConfig options;
    public final GuardHandler guard;
    public final A2aDialects dialects;
    public final A2aPushPolicy pushPolicy;
    public final StoreHandler pushStore;
    public final long pushExitId;
    public final StoreHandler authorizationStore;
    public final Duration authorizationTimeout;
    public final String authorizationCallback;

    private final List<A2aRouteConfig> routes;
    private final Pattern credentialsPattern;

    public A2aBindingConfig(
        BindingConfig binding,
        EngineContext context)
    {
        this.id = binding.id;
        this.options = (A2aOptionsConfig) binding.options;
        this.routes = binding.routes.stream()
            .map(A2aRouteConfig::new)
            .toList();

        this.guard = Optional.ofNullable(options)
            .map(o -> o.authorization)
            .map(a -> a.name)
            .map(binding.resolveId::applyAsLong)
            .map(context::supplyGuard)
            .orElse(null);

        this.credentialsPattern = Optional.ofNullable(options)
            .map(o -> o.authorization)
            .map(a -> a.credentials)
            .filter(c -> !c.isEmpty())
            .map(c -> Pattern.compile(c.replace(CREDENTIALS_PLACEHOLDER, "(?<credentials>[^\\s]+)")))
            .orElse(null);

        this.pushPolicy = options != null && options.push != null ? new A2aPushPolicy(options.push.allow) : null;
        this.pushStore = options != null && options.push != null
            ? context.supplyStore(binding.resolveId.applyAsLong(options.push.store))
            : null;
        this.pushExitId = options != null && options.push != null ? binding.resolveId.applyAsLong(options.push.exit) : 0L;
        this.dialects = new A2aDialects(options != null ? options.versions : null);

        final A2aAuthorizationConfig authorization = options != null ? options.authorization : null;
        final String callback = authorization != null && authorization.callback != null
            ? authorization.callback
            : DEFAULT_CALLBACK;
        this.authorizationStore = authorization != null && authorization.store != null
            ? context.supplyStore(binding.resolveId.applyAsLong(authorization.store))
            : null;
        this.authorizationTimeout = authorization != null ? authorization.timeout : null;
        this.authorizationCallback = callback;
    }

    public long pushRouteId()
    {
        final A2aRouteConfig route = resolve(0L);

        return route != null ? route.id : 0L;
    }

    public A2aRouteConfig resolve(
        long authorization)
    {
        return routes.stream()
            .filter(r -> r.authorized(authorization))
            .findFirst()
            .orElse(null);
    }

    public A2aAuthorizationResult authorize(
        long traceId,
        long routedId,
        long initialId,
        long authorization,
        HttpBeginExFW httpBeginEx)
    {
        A2aAuthorizationResult result = new A2aAuthorizationResult(authorization, null, false, NOOP);

        if (guard != null)
        {
            final String authorizationHeader = Optional.ofNullable(httpBeginEx.headers()
                    .matchFirst(h -> HTTP_HEADER_AUTHORIZATION.equals(h.name().asString())))
                .map(h -> h.value().asString())
                .orElse(null);

            if (authorizationHeader != null)
            {
                final Matcher credentialsMatcher = credentialsPattern.matcher(authorizationHeader);
                final String credentials = credentialsMatcher.matches()
                    ? credentialsMatcher.group("credentials")
                    : null;

                final long sessionAuth = credentials != null
                    ? guard.reauthorize(traceId, routedId, initialId, credentials)
                    : GuardHandler.NOT_AUTHORIZED;

                result = (sessionAuth & GuardHandler.MASK_AUTHORIZED) != 0L
                    ? new A2aAuthorizationResult(sessionAuth, null, false, () -> guard.deauthorize(sessionAuth))
                    : new A2aAuthorizationResult(authorization, credentials == null
                        ? A2aBearerError.INVALID_REQUEST
                        : A2aBearerError.INVALID_TOKEN, true, NOOP);
            }
            else if ((authorization & GuardHandler.MASK_AUTHORIZED) == 0L)
            {
                result = new A2aAuthorizationResult(authorization, null, true, NOOP);
            }
        }

        return result;
    }

    public String identity(
        long authorization)
    {
        return guard != null ? guard.identity(authorization) : null;
    }

    public boolean pushSupported()
    {
        return options != null && options.push != null;
    }

    public A2aTarget target(
        String path)
    {
        String agentPath = path != null ? path : "";

        final int query = agentPath.indexOf('?');
        if (query >= 0)
        {
            agentPath = agentPath.substring(0, query);
        }

        final int wellKnown = agentPath.lastIndexOf(WELL_KNOWN);
        if (wellKnown >= 0 && agentPath.indexOf(PATH_ROOT, wellKnown + WELL_KNOWN.length()) < 0)
        {
            agentPath = agentPath.substring(0, wellKnown);
        }

        agentPath = normalize(agentPath);

        final int separator = agentPath.lastIndexOf(PATH_ROOT);

        return separator >= 0
            ? new A2aTarget(agentPath.substring(0, separator), agentPath.substring(separator + 1))
            : new A2aTarget(agentPath, null);
    }

    public boolean consent()
    {
        return guard != null && authorizationStore != null;
    }

    public String callbackUrl(
        String scheme,
        String authority,
        A2aTarget target)
    {
        return scheme + "://" + authority + target.base() + PATH_ROOT + authorizationCallback;
    }

    public boolean isCallbackPath(
        String path)
    {
        return consent() && path != null && path.endsWith(PATH_ROOT + authorizationCallback);
    }

    public boolean secured()
    {
        return guard != null;
    }

    public static boolean isCardPath(
        String path)
    {
        return path != null && (path.endsWith(WELL_KNOWN_CARD) || path.endsWith(WELL_KNOWN_LEGACY_CARD));
    }

    public static boolean isLegacyCardPath(
        String path)
    {
        return path != null && path.endsWith(WELL_KNOWN_LEGACY_CARD);
    }

    private static String normalize(
        String path)
    {
        String normalized = path != null ? path : "";
        while (normalized.endsWith(PATH_ROOT))
        {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }
}
