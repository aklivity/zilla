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

import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_WORKERS;

import java.lang.invoke.VarHandle;
import java.util.List;
import java.util.Objects;
import java.util.function.LongFunction;
import java.util.function.LongToIntFunction;
import java.util.function.UnaryOperator;

import jakarta.json.JsonValue;

import io.aklivity.zilla.config.engine.GuardedConfig;
import io.aklivity.zilla.runtime.common.lang.util.function.LongObjectBiFunction;
import io.aklivity.zilla.runtime.common.lang.util.function.LongObjectPredicate;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.guard.Guard;
import io.aklivity.zilla.runtime.guard.jwt.ext.JwtGuardExt;
import io.aklivity.zilla.runtime.guard.jwt.ext.JwtGuardExtContext;

public final class JwtGuard implements Guard
{
    public static final String NAME = "jwt";

    private final Configuration config;
    private final List<JwtGuardExt> exts;
    private final JwtGuardContext[] contexts;

    JwtGuard(
        Configuration config,
        List<JwtGuardExt> exts)
    {
        this.config = config;
        this.exts = exts;
        this.contexts = new JwtGuardContext[ENGINE_WORKERS.get(config)];
    }

    @Override
    public String name()
    {
        return JwtGuard.NAME;
    }

    @Override
    public JwtGuardContext supply(
        EngineContext context)
    {
        List<JwtGuardExtContext> extContexts = exts.stream().map(ext -> ext.supply(context)).toList();
        JwtGuardContext guard = new JwtGuardContext(config, context, this, extContexts);
        contexts[context.index()] = guard;
        return guard;
    }

    @Override
    public LongObjectPredicate<UnaryOperator<String>> verifier(
        LongToIntFunction indexOf,
        GuardedConfig config)
    {
        Objects.requireNonNull(indexOf);

        final long guardId = config.id;
        final List<String> roles = config.roles;

        final int guardIndex = indexOf.applyAsInt(guardId);

        return (session, resolve) -> verify(guardIndex, guardId, indexOf.applyAsInt(session), session, roles);
    }

    @Override
    public LongFunction<String> identifier(
        LongToIntFunction indexOf,
        GuardedConfig config)
    {
        Objects.requireNonNull(indexOf);

        final long guardId = config.id;

        final int guardIndex = indexOf.applyAsInt(guardId);

        return session -> identity(guardIndex, guardId, indexOf.applyAsInt(session), session);
    }

    @Override
    public LongObjectBiFunction<String, JsonValue> attributor(
        LongToIntFunction indexOf,
        GuardedConfig config)
    {
        Objects.requireNonNull(indexOf);

        final long guardId = config.id;

        final int guardIndex = indexOf.applyAsInt(guardId);

        return (session, name) -> attribute(guardIndex, guardId, indexOf.applyAsInt(session), session, name);
    }

    private boolean verify(
        int guardIndex,
        long guardId,
        int sessionIndex,
        long sessionId,
        List<String> roles)
    {
        if (sessionIndex != guardIndex)
        {
            VarHandle.fullFence();
        }
        final JwtGuardContext context = contexts[sessionIndex];
        final JwtGuardHandler handler = context != null ? context.handler(guardId) : null;
        return handler != null && handler.verify(sessionId, roles);
    }

    private String identity(
        int guardIndex,
        long guardId,
        int sessionIndex,
        long sessionId)
    {
        if (sessionIndex != guardIndex)
        {
            VarHandle.fullFence();
        }
        final JwtGuardContext context = contexts[sessionIndex];
        final JwtGuardHandler handler = context != null ? context.handler(guardId) : null;
        return handler != null ? handler.identity(sessionId) : null;
    }

    private JsonValue attribute(
        int guardIndex,
        long guardId,
        int sessionIndex,
        long sessionId,
        String name)
    {
        if (sessionIndex != guardIndex)
        {
            VarHandle.fullFence();
        }
        final JwtGuardContext context = contexts[sessionIndex];
        final JwtGuardHandler handler = context != null ? context.handler(guardId) : null;
        return handler != null ? handler.attribute(sessionId, name) : null;
    }

    // reached from JwtGuardHandler.credentials(...) on a local cache miss, via the credentialer
    // callback threaded through JwtGuardContext.attach(...) -- unlike verify/identity/attribute above,
    // sessionIndex here can legitimately fall outside this node's own workers (e.g. a session id
    // minted before a redirect this node was never part of), so it is bounds-checked rather than
    // trusted the way the guarded-route-evaluation callers above already are
    String credentials(
        int sessionIndex,
        long guardId,
        long sessionId)
    {
        if (sessionIndex < 0 || sessionIndex >= contexts.length)
        {
            return null;
        }
        final JwtGuardContext context = contexts[sessionIndex];
        final JwtGuardHandler handler = context != null ? context.handler(guardId) : null;
        return handler != null ? handler.credentialsLocal(sessionId) : null;
    }
}
