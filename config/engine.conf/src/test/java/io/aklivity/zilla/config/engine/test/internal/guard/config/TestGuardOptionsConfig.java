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
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

import io.aklivity.zilla.config.engine.OptionsConfig;
import io.aklivity.zilla.config.engine.VaultedConfig;

public final class TestGuardOptionsConfig extends OptionsConfig
{
    public final String credentials;
    public final Duration lifetime;
    public final List<Duration> lifetimes;
    public final Duration challenge;
    public final String identity;
    public final List<String> roles;
    public final Map<String, String> attributes;
    public final List<TestGuardSubjectConfig> subjects;
    public final String preauthorize;
    public final boolean deferAcquire;
    public final int maxSessions;
    public final TestGuardInjectConfig inject;
    public final VaultedConfig vault;

    public static TestGuardOptionsConfigBuilder<TestGuardOptionsConfig> builder()
    {
        return new TestGuardOptionsConfigBuilder<>(TestGuardOptionsConfig.class::cast);
    }

    public static <T> TestGuardOptionsConfigBuilder<T> builder(
        Function<OptionsConfig, T> mapper)
    {
        return new TestGuardOptionsConfigBuilder<>(mapper);
    }

    TestGuardOptionsConfig(
        String credentials,
        Duration lifetime,
        List<Duration> lifetimes,
        Duration challenge,
        String identity,
        List<String> roles,
        Map<String, String> attributes,
        List<TestGuardSubjectConfig> subjects,
        String preauthorize,
        boolean deferAcquire,
        int maxSessions,
        TestGuardInjectConfig inject,
        VaultedConfig vault)
    {
        super(null, vault != null ? List.of(vault) : null);
        this.credentials = credentials;
        this.lifetime = Objects.requireNonNull(lifetime);
        this.lifetimes = lifetimes;
        this.challenge = Objects.requireNonNull(challenge);
        this.identity = identity;
        this.roles = roles;
        this.attributes = attributes;
        this.subjects = subjects;
        this.preauthorize = preauthorize;
        this.deferAcquire = deferAcquire;
        this.maxSessions = maxSessions;
        this.inject = inject;
        this.vault = vault;
    }
}
