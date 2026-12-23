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
package io.aklivity.zilla.runtime.binding.a2a.push;

import io.aklivity.zilla.config.binding.a2a.A2aOptionsConfig;

/**
 * The per-worker context for one {@link A2aPushProtection}, closed over the
 * {@link io.aklivity.zilla.runtime.engine.EngineContext} it was supplied with.
 */
public interface A2aPushProtectionContext
{
    /**
     * Supplies the handler for one binding, bound to the {@link A2aOptionsConfig} that binding is attached
     * with. Called once when the binding is attached, before any value is persisted. Options contributed by
     * an installed module are available from {@link A2aOptionsConfig#pushExt(String, Class)}, and any
     * references those options carry have already been resolved.
     * <p>
     * Returns {@code null} when the options carry nothing this protection handles.
     * </p>
     *
     * @param options  the options of the binding being attached
     * @return the {@link A2aPushProtectionHandler} for this binding, or {@code null} if this protection
     *         does not handle the options
     */
    A2aPushProtectionHandler supplyHandler(
        A2aOptionsConfig options);
}
