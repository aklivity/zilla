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
package io.aklivity.zilla.runtime.guard.jwt.ext;

import io.aklivity.zilla.config.guard.jwt.JwtOptionsConfig;

/**
 * The per-worker context for one {@link JwtGuardExt}, closed over the
 * {@link io.aklivity.zilla.runtime.engine.EngineContext} it was supplied with.
 */
public interface JwtGuardExtContext
{
    /**
     * Supplies the handler for one guard, bound to the {@link JwtOptionsConfig} that guard is attached with.
     * Called once when the guard is attached, before any credentials are presented. Options contributed by
     * the extension are available from {@link JwtOptionsConfig#ext(String, Class)}, and any references
     * those options carry have already been resolved.
     *
     * @param options  the options of the guard being attached
     * @return the {@link JwtGuardExtHandler} for this guard
     */
    JwtGuardExtHandler supplyHandler(
        JwtOptionsConfig options);
}
