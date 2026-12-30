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
package io.aklivity.zilla.runtime.engine.limit;

import io.aklivity.zilla.config.engine.LimitConfig;
import io.aklivity.zilla.runtime.engine.EngineContext;

/**
 * Entry point for a limit plugin.
 * <p>
 * A {@code Limit} represents a named limit type that the engine discovers via the Java
 * {@link java.util.ServiceLoader} mechanism. Each limit is instantiated once per engine and
 * creates a {@link LimitContext} for each I/O thread.
 * </p>
 */
public interface Limit
{
    /**
     * Returns the unique name identifying this limit type, matching the {@code type} of a limit
     * in configuration.
     *
     * @return the limit type name
     */
    String name();

    /**
     * Creates a per-thread context for this limit type.
     *
     * @param context  the engine context of the calling I/O thread
     * @return a new {@link LimitContext}
     */
    LimitContext supply(
        EngineContext context);

    /**
     * Whether the given limit refers to the guard of the route that applies it, so that every such
     * route must be guarded by exactly one guard.
     *
     * @param config  the limit configuration
     * @return {@code true} if the route's guard is required
     */
    default boolean requiresGuard(
        LimitConfig config)
    {
        return false;
    }
}
