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
package io.aklivity.zilla.runtime.guard.jwt.internal;

import static org.agrona.LangUtil.rethrowUnchecked;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonValue;

import org.agrona.collections.Long2ObjectHashMap;

import io.aklivity.zilla.config.guard.jwt.JwtKeyConfig;
import io.aklivity.zilla.config.guard.jwt.JwtKeySetConfig;
import io.aklivity.zilla.config.guard.jwt.JwtKeySetConfigReader;
import io.aklivity.zilla.config.guard.jwt.JwtOptionsConfig;
import io.aklivity.zilla.runtime.common.jwt.Jwk;
import io.aklivity.zilla.runtime.common.jwt.Jws;
import io.aklivity.zilla.runtime.common.jwt.JwtClaims;
import io.aklivity.zilla.runtime.common.jwt.JwtException;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.guard.jwt.ext.JwtGuardExtHandler;

public class JwtGuardHandler implements GuardHandler
{
    private static final Pattern SPLIT_VALUE_PATTERN = Pattern.compile("\\s+");
    private static final Pattern MAX_AGE_PATTERN = Pattern.compile("max-age\\s*=\\s*\"?(\\d+)");
    private static final Duration DEFAULT_KEYS_MAX_AGE = Duration.ofHours(24);
    private static final Duration MINIMUM_KEYS_REFETCH_INTERVAL = Duration.ofSeconds(30);
    private static final Duration KEYS_REQUEST_TIMEOUT = Duration.ofSeconds(10);

    private final String issuer;
    private final String audience;
    private final String roles;
    private final Duration challenge;
    private final String identity;
    private final URI keysUri;
    private final HttpClient keysClient;

    private Map<String, Jwk> keys;
    private Map<String, Jwk> previousKeys;
    private long keysStaleAt;
    private long keysRefetchableAt;
    private CompletableFuture<HttpResponse<String>> keysRefresh;
    private final List<Runnable> keysWaiters = new ArrayList<>();
    private final Long2ObjectHashMap<JwtSession> sessionsById;
    private final LongSupplier supplyAuthorizedId;
    private final Long2ObjectHashMap<JwtSessionStore> sessionStoresByContextId;
    private final JwtEventContext event;
    private final Map<String, String> attributes;
    private final Consumer<Runnable> dispatcher;
    private final LongFunction<String> credentialer;
    private final Clock clock;
    private final List<JwtGuardExtHandler> exts;

    public JwtGuardHandler(
        JwtOptionsConfig options,
        EngineContext context,
        LongSupplier supplyAuthorizedId,
        LongFunction<String> credentialer,
        List<JwtGuardExtHandler> exts)
    {
        this.exts = exts;
        this.issuer = options.issuer;
        this.audience = options.audience;
        this.roles = options.roles;
        this.challenge = options.challenge.orElse(null);
        this.identity = options.identity;

        List<JwtKeyConfig> keysConfig = options.keys;
        URI keysUri = null;
        if ((keysConfig == null || keysConfig.isEmpty()) && options.keysURL.isPresent())
        {
            JwtKeySetConfigReader reader = new JwtKeySetConfigReader();
            Path keysPath = context.resolvePath(options.keysURL.get());
            String keysText = readKeys(keysPath);
            JwtKeySetConfig jwks = reader.read(keysText);
            keysConfig = jwks.keys;

            URI location = URI.create(options.keysURL.get());
            keysUri = "http".equals(location.getScheme()) || "https".equals(location.getScheme()) ? location : null;
        }

        this.keysUri = keysUri;
        this.keysClient = keysUri != null ? HttpClient.newHttpClient() : null;
        this.keys = resolveKeys(keysConfig);
        this.previousKeys = Map.of();
        this.keysStaleAt = context.clock().millis() + DEFAULT_KEYS_MAX_AGE.toMillis();
        this.supplyAuthorizedId = supplyAuthorizedId;
        this.sessionsById = new Long2ObjectHashMap<>();
        this.sessionStoresByContextId = new Long2ObjectHashMap<>();
        this.event = new JwtEventContext(context);
        this.attributes = options.attributes;
        this.dispatcher = context::dispatch;
        this.clock = context.clock();
        this.credentialer = credentialer;
    }

    @Override
    public long reauthorize(
        long traceId,
        long bindingId,
        long contextId,
        String credentials)
    {
        JwtSession session = null;
        String identity = null;
        String reason = "";
        Map<String, JsonValue> attributes = new HashMap<>();

        authorize:
        try
        {
            if (credentials == null)
            {
                reason = "Missing credentials.";
                break authorize;
            }

            String verifiable = transform(credentials);
            if (verifiable == null)
            {
                reason = "Invalid credentials.";
                break authorize;
            }

            Jws jws = Jws.parse(verifiable);

            String kid = jws.keyId();
            String alg = jws.algorithm();
            Jwk key = resolveKey(kid);

            if (alg == null || key == null)
            {
                reason = "Invalid alg or key.";
                break authorize;
            }

            String payload = jws.verifiedPayload(key);
            if (payload == null)
            {
                reason = "Unable to verify key signature.";
                break authorize;
            }

            JwtClaims claims = JwtClaims.parse(payload);
            identity = this.identity != null ? claims.getStringClaim(this.identity) : claims.getSubject();
            Instant notBefore = claims.getNotBefore();
            Instant notAfter = claims.getExpirationTime();
            String issuer = claims.getIssuer();
            List<String> audience = claims.getAudience();

            long now = clock.millis();
            if (notBefore != null && now < notBefore.toEpochMilli() ||
                notAfter != null && now > notAfter.toEpochMilli())
            {
                reason = "Token is expired.";
                break authorize;
            }
            if (issuer == null || !issuer.equals(this.issuer) ||
                this.audience != null && !audience.contains(this.audience))
            {
                reason = "Invalid issuer or audience.";
                break authorize;
            }

            Object rolesValue = claimValue(claims, this.roles);
            @SuppressWarnings("unchecked")
            List<String> roles = (rolesValue instanceof List)
                    ? (List<String>) rolesValue
                    : Optional.ofNullable(rolesValue)
                        .map(Object::toString)
                        .map(SPLIT_VALUE_PATTERN::split)
                        .map(Arrays::asList)
                        .orElse(null);

            if (this.attributes != null && !this.attributes.isEmpty())
            {
                this.attributes
                    .forEach((name, attribute) ->
                    {
                        attributes.put(name, claimJson(claims, attribute));
                    });
            }

            JwtSessionStore sessionStore = supplySessionStore(contextId);
            session = sessionStore.supplySession(identity, roles, attributes);

            session.credentials = verifiable;
            session.roles = roles;
            session.expiresAt = notAfter != null
                ? Math.max(session.expiresAt, notAfter.toEpochMilli())
                : EXPIRES_NEVER;
            session.challengeAt = challenge != null ? session.expiresAt - challenge.toMillis() : session.expiresAt;

            JwtSession previous = sessionsById.put(session.authorized, session);
            assert previous != session && session.refs == 0 || previous == session && session.refs > 0;
            session.refs++;
        }
        catch (JwtException ex)
        {
            reason = ex.getMessage();
        }
        if (session == null)
        {
            event.authorizationFailed(traceId, bindingId, identity, reason);
        }
        return session != null ? session.authorized : NOT_AUTHORIZED;
    }

    private Map<String, Jwk> resolveKeys(
        List<JwtKeyConfig> keysConfig)
    {
        Map<String, Jwk> resolvedKeys = new HashMap<>();
        if (keysConfig != null)
        {
            for (JwtKeyConfig key : keysConfig)
            {
                try
                {
                    resolvedKeys.put(key.kid, Jwk.parse(asJwk(key)));
                }
                catch (JwtException ex)
                {
                    rethrowUnchecked(ex);
                }
            }
        }
        return resolvedKeys;
    }

    private Jwk resolveKey(
        String kid)
    {
        Jwk key = keys.get(kid);
        if (key == null)
        {
            key = previousKeys.get(kid);
        }

        if (keysUri != null && keysRefresh == null)
        {
            final long now = clock.millis();
            if (now >= keysRefetchableAt && (key == null || now >= keysStaleAt))
            {
                refreshKeys(now);
            }
        }

        return key;
    }

    private void refreshKeys(
        long now)
    {
        keysRefetchableAt = now + MINIMUM_KEYS_REFETCH_INTERVAL.toMillis();

        HttpRequest request = HttpRequest.newBuilder(keysUri)
            .timeout(KEYS_REQUEST_TIMEOUT)
            .GET()
            .build();

        final CompletableFuture<HttpResponse<String>> refresh = keysClient.sendAsync(request, BodyHandlers.ofString());
        keysRefresh = refresh;
        refresh.whenComplete((response, ex) -> dispatcher.accept(() -> onKeysRefreshed(response, ex)));
    }

    private void onKeysRefreshed(
        HttpResponse<String> response,
        Throwable failure)
    {
        keysRefresh = null;

        if (failure == null && response.statusCode() == 200)
        {
            try
            {
                Map<String, Jwk> refreshed = resolveKeys(new JwtKeySetConfigReader().read(response.body()).keys);
                previousKeys = keys;
                keys = refreshed;
                keysStaleAt = clock.millis() + keysMaxAge(response).toMillis();
            }
            catch (RuntimeException ex)
            {
                // keep the current keys, the next eligible request retries
            }
        }

        runKeysWaiters();
    }

    private void runKeysWaiters()
    {
        final List<Runnable> waiting = List.copyOf(keysWaiters);
        keysWaiters.clear();
        waiting.forEach(Runnable::run);
    }

    private boolean awaitsKeys(
        String credentials)
    {
        boolean awaits = false;

        if (keysUri != null)
        {
            final String kid = keyIdOf(credentials);

            if (kid != null && !keys.containsKey(kid) && !previousKeys.containsKey(kid))
            {
                final long now = clock.millis();
                if (keysRefresh == null && now >= keysRefetchableAt)
                {
                    refreshKeys(now);
                }
                awaits = keysRefresh != null;
            }
        }

        return awaits;
    }

    private String keyIdOf(
        String credentials)
    {
        String kid = null;

        try
        {
            final String verifiable = credentials != null ? transform(credentials) : null;
            kid = verifiable != null ? Jws.parse(verifiable).keyId() : null;
        }
        catch (JwtException ex)
        {
            // an unparseable token is decided by the authorization path
        }

        return kid;
    }

    private static Duration keysMaxAge(
        HttpResponse<String> response)
    {
        Duration maxAge = DEFAULT_KEYS_MAX_AGE;

        Matcher matcher = MAX_AGE_PATTERN.matcher(response.headers().firstValue("Cache-Control").orElse(""));
        if (matcher.find())
        {
            Duration advertised = Duration.ofSeconds(Long.parseLong(matcher.group(1)));
            maxAge = advertised.compareTo(MINIMUM_KEYS_REFETCH_INTERVAL) > 0 ? advertised : MINIMUM_KEYS_REFETCH_INTERVAL;
        }

        return maxAge;
    }

    void detach()
    {
        if (keysRefresh != null)
        {
            keysRefresh.cancel(true);
        }

        runKeysWaiters();
    }

    private String transform(
        String credentials)
    {
        String transformed = credentials;

        for (JwtGuardExtHandler ext : exts)
        {
            transformed = ext.transform(transformed);
            if (transformed == null)
            {
                break;
            }
        }

        return transformed;
    }

    // a JWT is self-contained, so the decision above is available locally unless its key id is unknown while
    // the keys are fetched from a URL; then completion waits for the in-flight refresh to land. Delivery is
    // always deferred because the async contract promises the caller a later callback
    @Override
    public void reauthorize(
        long traceId,
        long bindingId,
        long contextId,
        String credentials,
        LongCompletionCallback completion)
    {
        dispatcher.accept(() -> complete(traceId, bindingId, contextId, credentials, completion));
    }

    private void complete(
        long traceId,
        long bindingId,
        long contextId,
        String credentials,
        LongCompletionCallback completion)
    {
        if (awaitsKeys(credentials))
        {
            keysWaiters.add(() -> completeNow(traceId, bindingId, contextId, credentials, completion));
        }
        else
        {
            completeNow(traceId, bindingId, contextId, credentials, completion);
        }
    }

    private void completeNow(
        long traceId,
        long bindingId,
        long contextId,
        String credentials,
        LongCompletionCallback completion)
    {
        try
        {
            completion.completed(contextId, reauthorize(traceId, bindingId, contextId, credentials));
        }
        catch (Throwable ex)
        {
            completion.failed(contextId, ex);
        }
    }

    @Override
    public void preauthorize(
        long traceId,
        long bindingId,
        long contextId,
        long sessionId,
        String callback,
        CompletionCallback<String> completion)
    {
        dispatcher.accept(() -> completePreauthorize(traceId, bindingId, contextId, sessionId, callback, completion));
    }

    private void completePreauthorize(
        long traceId,
        long bindingId,
        long contextId,
        long sessionId,
        String callback,
        CompletionCallback<String> completion)
    {
        try
        {
            completion.completed(contextId, preauthorize(traceId, bindingId, contextId, sessionId, callback));
        }
        catch (Throwable ex)
        {
            completion.failed(contextId, ex);
        }
    }

    @Override
    public void deauthorize(
        long sessionId)
    {
        JwtSession session = sessionsById.get(sessionId);
        if (session != null)
        {
            session.refs--;

            if (session.refs == 0)
            {
                sessionsById.remove(session.authorized);
                session.unshareIfNecessary();
            }
        }
    }

    @Override
    public String identity(
        long sessionId)
    {
        JwtSession session = sessionsById.get(sessionId);
        return session != null ? session.identity : null;
    }

    @Override
    public JsonValue attribute(
        long sessionId,
        String name)
    {
        JwtSession session = sessionsById.get(sessionId);
        return session != null ? session.attributes.get(name) : null;
    }

    @Override
    public String credentials(
        long sessionId)
    {
        String local = credentialsLocal(sessionId);
        return local != null ? local : credentialer.apply(sessionId);
    }

    // local-only lookup, reused by credentials() above as its fast path and by JwtGuard's
    // cross-worker dispatch (reached via the credentialer callback) once it has already
    // routed to the specific worker that owns sessionId -- never itself falls back, so a
    // session that turns out not to be local anywhere simply resolves to null rather than
    // looping back through the callback that got us here
    String credentialsLocal(
        long sessionId)
    {
        JwtSession session = sessionsById.get(sessionId);
        return session != null ? session.credentials : null;
    }

    @Override
    public long expiresAt(
        long sessionId)
    {
        JwtSession session = sessionsById.get(sessionId);
        return session != null ? session.expiresAt : EXPIRES_NEVER;
    }

    @Override
    public long expiringAt(
        long sessionId)
    {
        JwtSession session = sessionsById.get(sessionId);
        return session != null ? session.challengeAt : EXPIRES_NEVER;
    }

    @Override
    public boolean challenge(
        long sessionId,
        long now)
    {
        JwtSession session = sessionsById.get(sessionId);
        return session != null && session.challenge(now);
    }

    @Override
    public boolean verify(
        long sessionId,
        List<String> roles)
    {
        JwtSession session = sessionsById.get(sessionId);
        return session != null && subsetOf(session, roles);
    }

    private boolean subsetOf(
        JwtSession session,
        List<String> roles)
    {
        return roles != null && session.roles != null && session.roles.containsAll(roles);
    }

    private boolean supersetOf(
        JwtSession session,
        List<String> roles)
    {
        return roles != null && session.roles == null || roles.containsAll(session.roles);
    }

    private JwtSessionStore supplySessionStore(
        long contextId)
    {
        return sessionStoresByContextId.computeIfAbsent(contextId, JwtSessionStore::new);
    }

    private final class JwtSessionStore
    {
        private final long contextId;
        private final Map<String, JwtSession> sessionsByIdentity;

        private JwtSessionStore(
            long contextId)
        {
            this.contextId = contextId;
            this.sessionsByIdentity = new IdentityHashMap<>();
        }

        private JwtSession supplySession(
            String identity,
            List<String> roles,
            Map<String, JsonValue> attributes)
        {
            String identityKey = identity != null ? identity.intern() : null;
            JwtSession session = sessionsByIdentity.get(identityKey);

            if (identityKey == null || session != null && roles != null && !supersetOf(session, roles))
            {
                session = newSession(identityKey, attributes);
            }
            else
            {
                session = sessionsByIdentity.computeIfAbsent(identityKey, key -> newSharedSession(key, attributes));
            }

            return session;
        }

        private JwtSession newSharedSession(
            String identity,
            Map<String, JsonValue> attributes)
        {
            return new JwtSession(supplyAuthorizedId.getAsLong(), identity, attributes, this::onUnshared);
        }

        private JwtSession newSession(
            String identity,
            Map<String, JsonValue> attributes)
        {
            return new JwtSession(supplyAuthorizedId.getAsLong(), identity, attributes);
        }

        private void onUnshared(
            JwtSession session)
        {
            sessionsByIdentity.remove(session.identity);
            if (sessionsByIdentity.isEmpty())
            {
                sessionStoresByContextId.remove(contextId);
            }
        }
    }

    private final class JwtSession
    {
        private final long authorized;
        private final String identity;
        private final Consumer<JwtSession> unshare;
        private final Map<String, JsonValue> attributes;

        private String credentials;
        private long expiresAt;
        private long challengeAt;
        private long challengedAt;

        private volatile List<String> roles;

        private int refs;

        private JwtSession(
            long authorized,
            String identity,
            Map<String, JsonValue> attributes)
        {
            this(authorized, identity, attributes, null);
        }

        private JwtSession(
            long authorized,
            String identity,
            Map<String, JsonValue> attributes,
            Consumer<JwtSession> unshare)
        {
            this.authorized = authorized;
            this.identity = identity;
            this.attributes = attributes;
            this.unshare = unshare;
        }

        boolean challenge(
            long now)
        {
            final boolean challenge =
                identity != null &&
                challengeAt <= now && now < expiresAt &&
                challengedAt < challengeAt;

            if (challenge)
            {
                challengedAt = challengeAt;
            }

            return challenge;
        }

        private void unshareIfNecessary()
        {
            if (unshare != null)
            {
                unshare.accept(this);
            }
        }
    }

    private static JsonObject asJwk(
        JwtKeyConfig key)
    {
        JsonObjectBuilder jwk = Json.createObjectBuilder();
        addMember(jwk, "kty", key.kty);
        addMember(jwk, "kid", key.kid);
        addMember(jwk, "e", key.e);
        addMember(jwk, "n", key.n);
        addMember(jwk, "alg", key.alg);
        addMember(jwk, "crv", key.crv);
        addMember(jwk, "x", key.x);
        addMember(jwk, "y", key.y);
        addMember(jwk, "use", key.use);
        return jwk.build();
    }

    private static void addMember(
        JsonObjectBuilder jwk,
        String name,
        String value)
    {
        if (value != null)
        {
            jwk.add(name, value);
        }
    }

    private static Object claimValue(
        JwtClaims claims,
        String path)
    {
        int end = path.indexOf('.');

        Object current = claims.getClaimValue(end == -1 ? path : path.substring(0, end));
        while (end != -1 && current != null)
        {
            int start = end + 1;
            end = path.indexOf('.', start);

            String name = end == -1 ? path.substring(start) : path.substring(start, end);
            current = current instanceof Map<?, ?> map ? map.get(name) : null;
        }

        return current;
    }

    private static JsonValue claimJson(
        JwtClaims claims,
        String path)
    {
        int end = path.indexOf('.');

        JsonValue current = claims.getJsonClaim(end == -1 ? path : path.substring(0, end));
        while (end != -1 && current != null)
        {
            int start = end + 1;
            end = path.indexOf('.', start);

            String name = end == -1 ? path.substring(start) : path.substring(start, end);
            current = current instanceof JsonObject object ? object.get(name) : null;
        }

        return current;
    }

    private static String readKeys(
        Path keysPath)
    {
        String content = null;

        try
        {
            content = Files.readString(keysPath);
        }
        catch (IOException ex)
        {
            rethrowUnchecked(ex);
        }

        return content;
    }
}
