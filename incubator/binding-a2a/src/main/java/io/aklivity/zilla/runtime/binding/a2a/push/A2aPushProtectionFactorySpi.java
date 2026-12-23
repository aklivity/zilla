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

import io.aklivity.zilla.config.engine.factory.FactorySpi;
import io.aklivity.zilla.runtime.binding.a2a.internal.A2aBinding;
import io.aklivity.zilla.runtime.engine.Configuration;

/**
 * Service provider interface for an installed module that protects the values the a2a binding persists in
 * its store: the push credentials a registration carries and the push events it retains.
 * <p>
 * Implementations must be registered in
 * {@code META-INF/services/io.aklivity.zilla.runtime.binding.a2a.push.A2aPushProtectionFactorySpi}. Any
 * number of implementations may be installed at once; the first that supplies a handler for the options of
 * a binding protects that binding's persisted values.
 * </p>
 *
 * @see A2aPushProtection
 */
public interface A2aPushProtectionFactorySpi extends FactorySpi
{
    @Override
    default String type()
    {
        return A2aBinding.TYPE;
    }

    /**
     * Creates a new {@link A2aPushProtection} instance for the given engine configuration.
     *
     * @param config  the engine configuration
     * @return a new {@link A2aPushProtection}
     */
    A2aPushProtection create(
        Configuration config);
}
