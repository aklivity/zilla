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

import static io.aklivity.zilla.runtime.engine.test.internal.guard.config.TestGuardOptionsConfigBuilder.DEFAULT_CHALLENGE_NEVER;
import static io.aklivity.zilla.runtime.engine.test.internal.guard.config.TestGuardOptionsConfigBuilder.DEFAULT_IDENTITY;
import static io.aklivity.zilla.runtime.engine.test.internal.guard.config.TestGuardOptionsConfigBuilder.DEFAULT_LIFETIME_FOREVER;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.agrona.collections.Long2LongHashMap;
import org.agrona.collections.Long2ObjectHashMap;
import org.agrona.collections.MutableLong;

import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.test.internal.guard.config.TestGuardOptionsConfig;
import io.aklivity.zilla.runtime.engine.test.internal.guard.config.TestGuardSubjectConfig;

public final class TestGuardHandler implements GuardHandler
{
    private final List<TestGuardSubjectConfig> subjects;
    private final Duration challenge;
    private final Duration lifetime;
    private final String preauthorize;

    private final Long2LongHashMap sessions;
    private final Long2ObjectHashMap<TestGuardSubjectConfig> sessionSubjects;
    private final MutableLong nextSessionId;

    public TestGuardHandler(
        TestGuardConfig config)
    {
        this.subjects = supplySubjects(config);
        this.lifetime = config.options != null ? config.options.lifetime : DEFAULT_LIFETIME_FOREVER;
        this.challenge = config.options != null ? config.options.challenge : DEFAULT_CHALLENGE_NEVER;
        this.preauthorize = config.options != null ? config.options.preauthorize : null;
        this.sessions = new Long2LongHashMap(-1L);
        this.sessionSubjects = new Long2ObjectHashMap<>();
        this.nextSessionId = new MutableLong(1L);
    }

    @Override
    public long reauthorize(
        long traceId,
        long bindingId,
        long contextId,
        String credentials)
    {
        long sessionId = NOT_AUTHORIZED;

        if (subject(credentials) != null)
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
    public String preauthorize(
        long traceId,
        long bindingId,
        long contextId,
        String callback)
    {
        return preauthorize;
    }

    private long createSession(
        TestGuardSubjectConfig subject)
    {
        long expiresAt = DEFAULT_LIFETIME_FOREVER.equals(lifetime)
                ? EXPIRES_NEVER
                : Instant.now().toEpochMilli() + lifetime.toMillis();

        long sessionId = nextSessionId.value++;
        sessions.put(sessionId, expiresAt);
        sessionSubjects.put(sessionId, subject);
        return sessionId;
    }

    @Override
    public void deauthorize(
        long sessionId)
    {
        sessions.remove(sessionId);
        sessionSubjects.remove(sessionId);
    }

    @Override
    public String identity(
        long sessionId)
    {
        return subject(sessionId).identity;
    }

    @Override
    public String attribute(
        long sessionId,
        String name)
    {
        final Map<String, String> attributes = subject(sessionId).attributes;
        return attributes != null ? attributes.get(name) : null;
    }

    @Override
    public String credentials(
        long sessionId)
    {
        return subject(sessionId).credentials;
    }

    @Override
    public long expiresAt(
        long sessionId)
    {
        return sessions.containsKey(sessionId) ? sessions.get(sessionId) : 0L;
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

    boolean verify(
        long sessionId,
        List<String> roles)
    {
        final TestGuardSubjectConfig subject = subject(sessionId);
        return (sessionId == 0L && subject.credentials == null || sessions.containsKey(sessionId)) &&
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
        return sessionSubjects.getOrDefault(sessionId, subjects.get(0));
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
