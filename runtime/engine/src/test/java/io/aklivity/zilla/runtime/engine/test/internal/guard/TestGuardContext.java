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

import java.util.function.Consumer;

import org.agrona.collections.Long2ObjectHashMap;

import io.aklivity.zilla.config.engine.GuardConfig;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.guard.GuardContext;
import io.aklivity.zilla.runtime.engine.test.internal.TestContextClosures;

public final class TestGuardContext implements GuardContext
{
    private final EngineContext context;
    private final Consumer<Runnable> dispatcher;

    private Long2ObjectHashMap<TestGuardHandler> handlersById;

    public TestGuardContext(
        EngineContext context)
    {
        this.context = context;
        this.dispatcher = context::dispatch;
        this.handlersById = new Long2ObjectHashMap<>();
    }

    @Override
    public TestGuardHandler attach(
        GuardConfig guard)
    {
        TestGuardConfig config = new TestGuardConfig(guard);
        if (config.options != null && config.options.vault != null && context.supplyVault(config.options.vault.id) == null)
        {
            throw new IllegalStateException("unresolved vault: " + config.options.vault.name);
        }
        TestGuardHandler handler = new TestGuardHandler(config, dispatcher, () -> context.supplyAuthorizedId(guard.id));
        handlersById.put(guard.id, handler);
        return handler;
    }

    @Override
    public void detach(
        GuardConfig guard)
    {
        handlersById.remove(guard.id);
    }

    TestGuardHandler handler(
        long guardId)
    {
        return handlersById.get(guardId);
    }

    @Override
    public void close()
    {
        TestContextClosures.record("guard");
    }
}
