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
package io.aklivity.zilla.config.engine.test.internal.guard.config;

import java.time.Duration;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

import io.aklivity.zilla.config.engine.ConfigBuilder;
import io.aklivity.zilla.config.engine.OptionsConfig;
import io.aklivity.zilla.config.engine.VaultedConfig;

public final class TestGuardOptionsConfigBuilder<T> extends ConfigBuilder<T, TestGuardOptionsConfigBuilder<T>>
{
    public static final String DEFAULT_IDENTITY = "test";
    public static final Duration DEFAULT_CHALLENGE_NEVER = Duration.ofMillis(0L);
    public static final Duration DEFAULT_LIFETIME_FOREVER = Duration.ofMillis(Long.MAX_VALUE);
    public static final int DEFAULT_MAX_SESSIONS_UNLIMITED = Integer.MAX_VALUE;

    private final Function<OptionsConfig, T> mapper;

    private String credentials;
    private Duration lifetime;
    private List<Duration> lifetimes;
    private Duration challenge;
    private String identity;
    private List<String> roles;
    private Map<String, String> attributes;
    private List<TestGuardSubjectConfig> subjects;
    private String preauthorize;
    private boolean deferAcquire;
    private Integer maxSessions;
    private TestGuardInjectConfig inject;
    private VaultedConfig vault;

    TestGuardOptionsConfigBuilder(
        Function<OptionsConfig, T> mapper)
    {
        this.mapper = mapper;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected Class<TestGuardOptionsConfigBuilder<T>> thisType()
    {
        return (Class<TestGuardOptionsConfigBuilder<T>>) getClass();
    }

    public TestGuardOptionsConfigBuilder<T> credentials(
        String credentials)
    {
        this.credentials = credentials;
        return this;
    }

    public TestGuardOptionsConfigBuilder<T> lifetime(
        Duration lifetime)
    {
        this.lifetime = lifetime;
        return this;
    }

    public TestGuardOptionsConfigBuilder<T> lifetimes(
        List<Duration> lifetimes)
    {
        this.lifetimes = lifetimes;
        return this;
    }

    public TestGuardOptionsConfigBuilder<T> challenge(
        Duration challenge)
    {
        this.challenge = Objects.requireNonNull(challenge);
        return this;
    }

    public TestGuardOptionsConfigBuilder<T> identity(
        String identity)
    {
        this.identity = identity;
        return this;
    }

    public TestGuardOptionsConfigBuilder<T> role(
        String role)
    {
        if (roles == null)
        {
            roles = new LinkedList<>();
        }
        roles.add(role);
        return this;
    }

    public TestGuardOptionsConfigBuilder<T> attribute(
        String key,
        String value)
    {
        if (attributes == null)
        {
            attributes = new HashMap<>();
        }
        attributes.put(key, value);
        return this;
    }

    public TestGuardSubjectConfigBuilder<TestGuardOptionsConfigBuilder<T>> subject()
    {
        return TestGuardSubjectConfig.builder(this::subject);
    }

    public TestGuardOptionsConfigBuilder<T> subject(
        TestGuardSubjectConfig subject)
    {
        if (subjects == null)
        {
            subjects = new LinkedList<>();
        }
        subjects.add(subject);
        return this;
    }

    public TestGuardOptionsConfigBuilder<T> deferAcquire(
        boolean deferAcquire)
    {
        this.deferAcquire = deferAcquire;
        return this;
    }

    public TestGuardOptionsConfigBuilder<T> preauthorize(
        String preauthorize)
    {
        this.preauthorize = preauthorize;
        return this;
    }

    public TestGuardOptionsConfigBuilder<T> maxSessions(
        int maxSessions)
    {
        this.maxSessions = maxSessions;
        return this;
    }

    public TestGuardInjectConfigBuilder<TestGuardOptionsConfigBuilder<T>> inject()
    {
        return TestGuardInjectConfig.builder(this::inject);
    }

    public TestGuardOptionsConfigBuilder<T> inject(
        TestGuardInjectConfig inject)
    {
        this.inject = inject;
        return this;
    }

    public TestGuardOptionsConfigBuilder<T> vault(
        String name)
    {
        this.vault = VaultedConfig.builder().name(name).build();
        return this;
    }

    @Override
    public T build()
    {
        return mapper.apply(new TestGuardOptionsConfig(
            credentials,
            Optional.ofNullable(lifetime).orElse(DEFAULT_LIFETIME_FOREVER),
            lifetimes,
            Optional.ofNullable(challenge).orElse(DEFAULT_CHALLENGE_NEVER),
            this.identity != null ? this.identity : DEFAULT_IDENTITY,
            roles,
            attributes,
            subjects,
            preauthorize,
            deferAcquire,
            Optional.ofNullable(maxSessions).orElse(DEFAULT_MAX_SESSIONS_UNLIMITED),
            inject,
            vault));
    }
}
