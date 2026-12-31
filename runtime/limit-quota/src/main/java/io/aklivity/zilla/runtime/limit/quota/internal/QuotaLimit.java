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
package io.aklivity.zilla.runtime.limit.quota.internal;

import io.aklivity.zilla.config.engine.LimitConfig;
import io.aklivity.zilla.config.limit.quota.QuotaOptionsConfig;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.limit.Limit;
import io.aklivity.zilla.runtime.engine.limit.LimitContext;

public final class QuotaLimit implements Limit
{
    public static final String NAME = "quota";

    @Override
    public String name()
    {
        return NAME;
    }

    @Override
    public LimitContext supply(
        EngineContext context)
    {
        return new QuotaLimitContext(context);
    }

    @Override
    public boolean requiresGuard(
        LimitConfig config)
    {
        final QuotaOptionsConfig options = (QuotaOptionsConfig) config.options;

        return QuotaExpression.requiresGuard(options.counter) || QuotaExpression.requiresGuard(options.allowance) ||
            QuotaExpression.requiresGuard(options.tier) ||
            QuotaExpression.requiresGuard(options.anchor);
    }
}
