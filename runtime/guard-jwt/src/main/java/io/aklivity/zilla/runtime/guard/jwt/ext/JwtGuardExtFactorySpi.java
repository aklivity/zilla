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

import io.aklivity.zilla.config.engine.factory.FactorySpi;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.guard.jwt.internal.JwtGuard;

/**
 * Service provider interface for an installed module that contributes its own {@link JwtGuardExt} to the
 * jwt guard, participating in the handling of the credentials a client presents alongside the guard's own
 * verification.
 * <p>
 * Implementations must be registered in
 * {@code META-INF/services/io.aklivity.zilla.runtime.guard.jwt.ext.JwtGuardExtFactorySpi}. Any number of
 * implementations may be installed at once; every one discovered contributes independently.
 * </p>
 *
 * @see JwtGuardExt
 */
public interface JwtGuardExtFactorySpi extends FactorySpi
{
    @Override
    default String type()
    {
        return JwtGuard.NAME;
    }

    /**
     * Creates a new {@link JwtGuardExt} instance for the given engine configuration.
     *
     * @param config  the engine configuration
     * @return a new {@link JwtGuardExt}
     */
    JwtGuardExt create(
        Configuration config);
}
