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
package io.aklivity.zilla.runtime.engine.test.internal.guard;

import static io.aklivity.zilla.config.engine.test.internal.guard.config.TestGuardOptionsConfigBuilder.DEFAULT_CHALLENGE_NEVER;
import static io.aklivity.zilla.config.engine.test.internal.guard.config.TestGuardOptionsConfigBuilder.DEFAULT_IDENTITY;
import static io.aklivity.zilla.config.engine.test.internal.guard.config.TestGuardOptionsConfigBuilder.DEFAULT_LIFETIME_FOREVER;
import static io.aklivity.zilla.config.engine.test.internal.guard.config.TestGuardOptionsConfigBuilder.DEFAULT_MAX_SESSIONS_UNLIMITED;
import static io.aklivity.zilla.runtime.engine.internal.registry.GuardIndex.MASK_GUARD_NUMBER;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.json.Json;
import jakarta.json.JsonValue;

import org.agrona.collections.Long2LongHashMap;
import org.agrona.collections.Long2ObjectHashMap;
import org.agrona.collections.MutableLong;

import io.aklivity.zilla.config.engine.test.internal.guard.config.TestGuardOptionsConfig;
import io.aklivity.zilla.config.engine.test.internal.guard.config.TestGuardSubjectConfig;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.test.TestClock;

public final class TestGuardHandler implements GuardHandler
{
    private static final long NO_AUTHORIZATION = 0L;
    private static final String REDIRECT_URI_PLACEHOLDER = "replace.me";
    private static final Pattern REDIRECT_URI_PARAM_PATTERN = Pattern.compile("redirect_uri=[^&]*");

    // observability hook for tests that need to synchronize on an actual release,
    // e.g. before opening a second guarded connection constrained by max-sessions
    public static volatile Runnable onDeauthorized;

    private final List<TestGuardSubjectConfig> subjects;
    private final Duration challenge;
    private final Duration lifetime;
    private final List<Duration> lifetimes;
    private final String preauthorize;
    private final boolean deferAcquire;
    private final int maxSessions;
    private final String injectIdentity;
    private final String injectCredentials;
    private final Consumer<Runnable> dispatcher;
    private final LongSupplier supplyAuthorizedId;

    private final Long2LongHashMap sessions;
    private final Long2ObjectHashMap<TestGuardSubjectConfig> sessionSubjects;
    private final MutableLong nextSessionId;

    public TestGuardHandler(
        TestGuardConfig config,
        Consumer<Runnable> dispatcher)
    {
        this(config, dispatcher, sequential());
    }

    public TestGuardHandler(
        TestGuardConfig config,
        Consumer<Runnable> dispatcher,
        LongSupplier supplyAuthorizedId)
    {
        this.dispatcher = dispatcher;
        this.supplyAuthorizedId = supplyAuthorizedId;
        this.subjects = supplySubjects(config);
        this.lifetime = config.options != null ? config.options.lifetime : DEFAULT_LIFETIME_FOREVER;
        this.lifetimes = config.options != null ? config.options.lifetimes : null;
        this.challenge = config.options != null ? config.options.challenge : DEFAULT_CHALLENGE_NEVER;
        this.preauthorize = config.options != null ? config.options.preauthorize : null;
        this.deferAcquire = config.options != null && config.options.deferAcquire;
        this.maxSessions = config.options != null ? config.options.maxSessions : DEFAULT_MAX_SESSIONS_UNLIMITED;
        this.sessions = new Long2LongHashMap(-1L);
        this.sessionSubjects = new Long2ObjectHashMap<>();
        this.nextSessionId = new MutableLong(1L);
        this.injectIdentity = config.options != null && config.options.inject != null
            ? config.options.inject.identity
            : null;
        this.injectCredentials = config.options != null && config.options.inject != null
            ? config.options.inject.credentials
            : null;
    }

    private static long key(
        long sessionId)
    {
        return sessionId & ~MASK_GUARD_NUMBER;
    }

    private static LongSupplier sequential()
    {
        final MutableLong next = new MutableLong();
        return () -> ++next.value;
    }

    @Override
    public long reauthorize(
        long traceId,
        long bindingId,
        long contextId,
        String credentials)
    {
        long sessionId = NOT_AUTHORIZED;

        if (deferAcquire && credentials == null)
        {
            // no out-of-band credentials supplied and nothing to await turn-taking on
            // synchronously -- same shortcut the async completion path takes
            sessionId = createSession(subjects.get(0));
        }
        else if (deferAcquire)
        {
            sessionId = NOT_AUTHORIZED;
        }
        else if (subject(credentials) != null)
        {
            sessionId = createSession(subject(credentials));
        }
        else if (preauthorize != null)
        {
            if (credentials == null)
            {
                sessionId = NEEDS_PREAUTHORIZE;
            }
            else if (credentials.contains("code="))
            {
                sessionId = createSession(subjects.get(0));
            }
        }

        return sessionId;
    }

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
        try
        {
            // an acquiring guard holds nothing to decide with synchronously, but can obtain a
            // session once given a turn -- that sync/async asymmetry is what `acquire: deferred`
            // models. The deferral itself is not part of it: every guard defers now
            long sessionId = deferAcquire && (credentials == null || subject(credentials) != null)
                ? createSession(credentials == null ? subjects.get(0) : subject(credentials))
                : reauthorize(traceId, bindingId, contextId, credentials);
            completion.completed(contextId, sessionId);
        }
        catch (Throwable ex)
        {
            completion.failed(contextId, ex);
        }
    }

    @Override
    public String preauthorize(
        long traceId,
        long bindingId,
        long contextId,
        long sessionId,
        String callback)
    {
        String result = preauthorize;

        if (result != null && callback != null && result.contains(REDIRECT_URI_PLACEHOLDER))
        {
            final String encodedCallback = URLEncoder.encode(callback, StandardCharsets.UTF_8);
            result = REDIRECT_URI_PARAM_PATTERN.matcher(result)
                .replaceFirst(Matcher.quoteReplacement("redirect_uri=" + encodedCallback));
        }

        return result;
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

    private long createSession(
        TestGuardSubjectConfig subject)
    {
        long sessionId = NOT_AUTHORIZED;

        if (sessions.size() < maxSessions)
        {
            final Duration sessionLifetime = lifetimes != null
                ? lifetimes.get((int) Math.min(nextSessionId.value - 1L, lifetimes.size() - 1L))
                : lifetime;
            long expiresAt = DEFAULT_LIFETIME_FOREVER.equals(sessionLifetime)
                    ? EXPIRES_NEVER
                    : TestClock.supply().millis() + sessionLifetime.toMillis();

            nextSessionId.value++;
            sessionId = supplyAuthorizedId.getAsLong();
            sessions.put(key(sessionId), expiresAt);
            sessionSubjects.put(key(sessionId), subject);
        }

        return sessionId;
    }

    @Override
    public void deauthorize(
        long sessionId)
    {
        sessions.remove(key(sessionId));
        sessionSubjects.remove(key(sessionId));

        final Runnable notify = onDeauthorized;
        if (notify != null)
        {
            notify.run();
        }
    }

    @Override
    public String identity(
        long sessionId)
    {
        return sessionId == NO_AUTHORIZATION && injectIdentity != null
            ? injectIdentity
            : authorized(sessionId) ? subject(sessionId).identity : null;
    }

    @Override
    public JsonValue attribute(
        long sessionId,
        String name)
    {
        final Map<String, String> attributes = subject(sessionId).attributes;
        final String value = authorized(sessionId) && attributes != null ? attributes.get(name) : null;
        return value != null ? Json.createValue(value) : null;
    }

    @Override
    public String credentials(
        long sessionId)
    {
        // a deferring guard is cache-only until it has actually acquired, so an
        // unknown session yields nothing; the default behaviour is unchanged
        return sessionId == NO_AUTHORIZATION
            ? injectCredentials
            : !deferAcquire || sessions.containsKey(key(sessionId)) ? subject(sessionId).credentials : null;
    }

    @Override
    public long expiresAt(
        long sessionId)
    {
        return sessions.containsKey(key(sessionId)) ? sessions.get(key(sessionId)) : 0L;
    }

    @Override
    public long expiringAt(
        long sessionId)
    {
        final long expiresAt = expiresAt(sessionId);
        return expiresAt != 0L ? expiresAt - challenge.toMillis() : 0L;
    }

    @Override
    public boolean challenge(
        long sessionId,
        long now)
    {
        final long expiresAt = expiresAt(sessionId);
        final long challengeAt = expiresAt - challenge.toMillis();
        return expiresAt != 0L && challengeAt <= now && now < expiresAt;
    }

    private boolean authorized(
        long sessionId)
    {
        return sessionId != NO_AUTHORIZATION || subjects.get(0).credentials == null;
    }

    @Override
    public boolean verify(
        long sessionId,
        List<String> roles)
    {
        final TestGuardSubjectConfig subject = subject(sessionId);
        return (sessionId == 0L && subject.credentials == null || sessions.containsKey(key(sessionId))) &&
                (subject.roles == null || subject.roles.containsAll(roles));
    }

    private TestGuardSubjectConfig subject(
        String credentials)
    {
        return subjects.stream()
            .filter(s -> s.credentials != null && s.credentials.equals(credentials))
            .findFirst()
            .orElse(null);
    }

    private TestGuardSubjectConfig subject(
        long sessionId)
    {
        return sessionSubjects.getOrDefault(key(sessionId), subjects.get(0));
    }

    private static List<TestGuardSubjectConfig> supplySubjects(
        TestGuardConfig config)
    {
        final TestGuardOptionsConfig options = config.options;

        return options != null && options.subjects != null
            ? options.subjects
            : List.of(TestGuardSubjectConfig.builder(Function.<TestGuardSubjectConfig>identity())
                .identity(options != null ? options.identity : DEFAULT_IDENTITY)
                .credentials(options != null ? options.credentials : null)
                .roles(options != null ? options.roles : null)
                .attributes(options != null ? options.attributes : null)
                .build());
    }
}
