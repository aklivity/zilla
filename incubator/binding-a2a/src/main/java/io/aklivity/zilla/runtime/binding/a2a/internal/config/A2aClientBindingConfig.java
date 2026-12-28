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

import static java.util.stream.Collectors.toList;

import java.net.URI;
import java.util.List;
import java.util.function.ToLongFunction;

import io.aklivity.zilla.config.binding.a2a.A2aAuthorizationConfig;
import io.aklivity.zilla.config.binding.a2a.A2aClientPushConfig;
import io.aklivity.zilla.config.binding.a2a.A2aOptionsConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.binding.a2a.internal.push.A2aPushRegistry;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;

public final class A2aClientBindingConfig
{
    public static final String CREDENTIALS_PLACEHOLDER = "{credentials}";

    public final long id;
    public final GuardHandler guard;
    public final String credentials;
    public final boolean needsCredentials;
    public final String serverScheme;
    public final String serverAuthority;
    public final String serverPath;
    public final String pushUrl;
    public final String pushScheme;
    public final String pushAuthority;
    public final String pushPath;
    public final A2aPushRegistry pushRegistry;
    public final GuardHandler pushGuard;
    public final String pushCredentials;
    public final boolean pushNeedsCredentials;
    public final ToLongFunction<String> resolveId;

    private final List<A2aClientRouteConfig> routes;

    public A2aClientBindingConfig(
        BindingConfig binding,
        EngineContext context)
    {
        this.id = binding.id;

        final A2aOptionsConfig options = (A2aOptionsConfig) binding.options;
        final A2aAuthorizationConfig authorization = options != null ? options.authorization : null;

        this.guard = authorization != null
            ? context.supplyGuard(binding.resolveId.applyAsLong(authorization.name))
            : null;
        this.credentials = authorization != null ? authorization.credentials : null;
        this.needsCredentials = this.credentials != null && this.credentials.contains(CREDENTIALS_PLACEHOLDER);

        final URI server = options != null && options.server != null ? URI.create(options.server) : null;
        this.serverScheme = server != null ? server.getScheme() : null;
        this.serverAuthority = server != null ? authorityOf(server) : null;
        this.serverPath = server != null ? pathOf(server) : null;

        final A2aClientPushConfig push = options != null ? options.clientPush : null;
        this.pushUrl = push != null ? trimTrailingSlash(push.url) : null;
        final URI pushUri = push != null ? URI.create(pushUrl) : null;
        this.pushScheme = pushUri != null ? pushUri.getScheme() : null;
        this.pushAuthority = pushUri != null ? normalizedAuthorityOf(pushScheme, pushUri.getRawAuthority()) : null;
        this.pushPath = pushUri != null ? pathOf(pushUri) : null;
        this.pushRegistry = push != null
            ? new A2aPushRegistry(context.supplyStore(binding.resolveId.applyAsLong(push.store)))
            : null;
        final A2aAuthorizationConfig pushAuthorization = push != null ? push.authorization : null;
        this.pushGuard = pushAuthorization != null
            ? context.supplyGuard(binding.resolveId.applyAsLong(pushAuthorization.name))
            : null;
        this.pushCredentials = pushAuthorization != null ? pushAuthorization.credentials : null;
        this.pushNeedsCredentials = pushCredentials != null && pushCredentials.contains(CREDENTIALS_PLACEHOLDER);
        this.resolveId = binding.resolveId;

        this.routes = binding.routes.stream()
            .map(A2aClientRouteConfig::new)
            .collect(toList());
    }

    public A2aClientRouteConfig resolve(
        long authorization)
    {
        A2aClientRouteConfig resolved = null;

        for (A2aClientRouteConfig route : routes)
        {
            if (route.skills.isEmpty() && route.authorized(authorization))
            {
                resolved = route;
                break;
            }
        }

        return resolved;
    }

    public List<String> rolesOf(
        String skill)
    {
        return routes.stream()
            .filter(r -> r.guardsSkill(skill))
            .flatMap(r -> r.requiredRoles().stream())
            .distinct()
            .collect(toList());
    }

    public List<String> deniedRoles(
        List<String> skills,
        long authorization)
    {
        List<String> denied = List.of();

        if (!skills.isEmpty())
        {
            boolean restricted = true;
            boolean permitted = false;
            for (String skill : skills)
            {
                final List<A2aClientRouteConfig> guarding = routes.stream()
                    .filter(r -> r.guardsSkill(skill) && !r.roles.isEmpty())
                    .collect(toList());
                restricted &= !guarding.isEmpty();
                permitted |= guarding.stream().anyMatch(r -> r.authorized(authorization));
            }

            if (restricted && !permitted)
            {
                denied = skills.stream()
                    .flatMap(s -> rolesOf(s).stream())
                    .distinct()
                    .collect(toList());
            }
        }

        return denied;
    }

    public String identityOf(
        long authorization)
    {
        return guard != null && (authorization & GuardHandler.MASK_AUTHORIZED) != 0L
            ? guard.identity(authorization)
            : null;
    }

    public String authorizationOf(
        String credentials)
    {
        String header = null;

        if (this.credentials != null)
        {
            header = this.credentials.contains(CREDENTIALS_PLACEHOLDER)
                ? credentials != null ? this.credentials.replace(CREDENTIALS_PLACEHOLDER, credentials) : null
                : this.credentials;
        }

        return header;
    }

    private static String authorityOf(
        URI uri)
    {
        final int port = uri.getPort() != -1
            ? uri.getPort()
            : "https".equals(uri.getScheme()) ? 443 : 80;
        return String.format("%s:%d", uri.getHost(), port);
    }

    private static String normalizedAuthorityOf(
        String scheme,
        String authority)
    {
        String normalized = null;

        if (authority != null)
        {
            try
            {
                final URI uri = URI.create(scheme + "://" + authority);
                final String host = uri.getHost();

                if (host != null)
                {
                    final int port = uri.getPort() != -1 ? uri.getPort() : "https".equalsIgnoreCase(scheme) ? 443 : 80;
                    normalized = String.format("%s:%d", host.toLowerCase(), port);
                }
            }
            catch (IllegalArgumentException ex)
            {
                normalized = null;
            }
        }

        return normalized;
    }

    private static String pathOf(
        URI uri)
    {
        final String path = uri.getRawPath();
        return path == null || "/".equals(path) ? "" : path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
    }

    public String pushIdOf(
        String scheme,
        String authority,
        String path)
    {
        String id = null;

        if (pushPath != null &&
            pushScheme.equalsIgnoreCase(scheme) &&
            pushAuthority.equals(normalizedAuthorityOf(pushScheme, authority)) &&
            path != null && path.startsWith(pushPath + "/"))
        {
            final int start = pushPath.length() + 1;
            id = path.indexOf('/', start) < 0 ? path.substring(start) : null;
        }

        return id;
    }

    private static String trimTrailingSlash(
        String value)
    {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
