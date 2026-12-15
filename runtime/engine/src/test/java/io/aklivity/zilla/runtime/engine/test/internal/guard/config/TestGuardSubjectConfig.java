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
package io.aklivity.zilla.runtime.engine.test.internal.guard.config;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

public final class TestGuardSubjectConfig
{
    public final String identity;
    public final String credentials;
    public final List<String> roles;
    public final Map<String, String> attributes;

    public static <T> TestGuardSubjectConfigBuilder<T> builder(
        Function<TestGuardSubjectConfig, T> mapper)
    {
        return new TestGuardSubjectConfigBuilder<>(mapper);
    }

    TestGuardSubjectConfig(
        String identity,
        String credentials,
        List<String> roles,
        Map<String, String> attributes)
    {
        this.identity = identity;
        this.credentials = credentials;
        this.roles = roles;
        this.attributes = attributes;
    }
}
