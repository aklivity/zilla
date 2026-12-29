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

import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.engine.EngineContext;

/**
 * Service provider interface for a pluggable {@link A2aPushProtection} implementation.
 * <p>
 * Registered via {@link java.util.ServiceLoader} in
 * {@code META-INF/services/io.aklivity.zilla.runtime.binding.a2a.push.A2aPushProtectionFactorySpi}.
 * An implementation configures itself from the options it contributes to {@code options.push}
 * through the binding configuration extension mechanism. The binding asks each installed factory in
 * turn, and uses the first {@link A2aPushProtection} supplied for the binding being attached.
 * </p>
 */
public interface A2aPushProtectionFactorySpi
{
    /**
     * Creates the {@link A2aPushProtection} for a binding being attached to the current worker.
     *
     * @param context  the engine context of the current worker, e.g. for resolving other named
     *                 engine concepts the implementation depends on
     * @param binding  the binding being attached, including its id, qualified name and options
     * @return the protection for this binding, or {@code null} if the options of the binding do not
     *         configure this implementation
     */
    A2aPushProtection create(
        EngineContext context,
        BindingConfig binding);
}
