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
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.limit.LimitContext;
import io.aklivity.zilla.runtime.engine.limit.LimitHandler;

final class QuotaLimitContext implements LimitContext
{
    private final EngineContext context;

    QuotaLimitContext(
        EngineContext context)
    {
        this.context = context;
    }

    @Override
    public LimitHandler attach(
        LimitConfig config)
    {
        return new QuotaLimitHandler(config,
            () -> context.supplyStore(config.storeId),
            context::supplyGuard,
            context.signaler(),
            () -> context.clock().millis());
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
