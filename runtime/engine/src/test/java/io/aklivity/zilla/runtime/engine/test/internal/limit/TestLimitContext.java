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
package io.aklivity.zilla.runtime.engine.test.internal.limit;

import static java.util.Locale.ROOT;

import io.aklivity.zilla.config.engine.LimitConfig;
import io.aklivity.zilla.config.engine.test.internal.limit.config.TestLimitOptionsConfig;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.limit.LimitContext;
import io.aklivity.zilla.runtime.engine.limit.LimitHandler;
import io.aklivity.zilla.runtime.engine.limit.LimitKind;

public final class TestLimitContext implements LimitContext
{
    private final EngineContext context;

    TestLimitContext(
        EngineContext context)
    {
        this.context = context;
    }

    @Override
    public LimitHandler attach(
        LimitConfig config)
    {
        final TestLimitOptionsConfig options = (TestLimitOptionsConfig) config.options;
        final LimitKind kind = options.kind != null ? LimitKind.valueOf(options.kind.toUpperCase(ROOT)) : LimitKind.RATE;
        return new TestLimitHandler(() -> context.clock().millis(), options.permits, options.retry, kind);
    }

    @Override
    public void detach(
        LimitConfig config)
    {
    }

    @Override
    public void close()
    {
    }
}
