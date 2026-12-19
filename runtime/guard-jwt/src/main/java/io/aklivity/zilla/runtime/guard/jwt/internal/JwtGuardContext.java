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
package io.aklivity.zilla.runtime.guard.jwt.internal;

import java.util.List;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;

import org.agrona.collections.Long2ObjectHashMap;

import io.aklivity.zilla.config.engine.GuardConfig;
import io.aklivity.zilla.config.guard.jwt.JwtOptionsConfig;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.guard.GuardContext;
import io.aklivity.zilla.runtime.guard.jwt.ext.JwtGuardExtContext;
import io.aklivity.zilla.runtime.guard.jwt.ext.JwtGuardExtHandler;

final class JwtGuardContext implements GuardContext
{
    private final Long2ObjectHashMap<JwtGuardHandler> handlersById;
    private final LongSupplier supplyAuthorizedId;
    private final EngineContext context;
    private final JwtGuard parent;
    private final List<JwtGuardExtContext> exts;

    JwtGuardContext(
        Configuration config,
        EngineContext context,
        JwtGuard parent,
        List<JwtGuardExtContext> exts)
    {
        this.exts = exts;
        this.handlersById = new Long2ObjectHashMap<>();
        this.context = context;
        this.supplyAuthorizedId = context::supplyAuthorizedId;
        this.parent = parent;
    }

    @Override
    public JwtGuardHandler attach(
        GuardConfig guard)
    {
        JwtOptionsConfig options = (JwtOptionsConfig) guard.options;
        long guardId = guard.id;
        LongFunction<String> credentialer = sessionId -> parent.credentials(context.indexOf(sessionId), guardId, sessionId);
        List<JwtGuardExtHandler> extHandlers = exts.stream().map(ext -> ext.supplyHandler(options)).toList();
        JwtGuardHandler handler = new JwtGuardHandler(options, context, supplyAuthorizedId, credentialer, extHandlers);
        handlersById.put(guard.id, handler);
        return handler;
    }

    @Override
    public void detach(
        GuardConfig guard)
    {
        JwtGuardHandler handler = handlersById.remove(guard.id);
        if (handler != null)
        {
            handler.detach();
        }
    }

    JwtGuardHandler handler(
        long guardId)
    {
        return handlersById.get(guardId);
    }
}
