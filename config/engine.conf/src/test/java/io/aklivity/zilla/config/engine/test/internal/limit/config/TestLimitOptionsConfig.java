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
package io.aklivity.zilla.config.engine.test.internal.limit.config;

import static java.util.Collections.emptyList;

import java.time.Duration;
import java.util.Map;

import io.aklivity.zilla.config.engine.OptionsConfig;

public final class TestLimitOptionsConfig extends OptionsConfig
{
    public final long permits;
    public final Duration retry;
    public final boolean guarded;
    public final String kind;

    public TestLimitOptionsConfig(
        long permits,
        Duration retry,
        boolean guarded,
        String kind)
    {
        super(Map.of(), emptyList());
        this.permits = permits;
        this.retry = retry;
        this.guarded = guarded;
        this.kind = kind;
    }
}
