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
import java.util.ServiceLoader;

import io.aklivity.zilla.config.engine.factory.Factory;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.guard.GuardFactorySpi;
import io.aklivity.zilla.runtime.guard.jwt.ext.JwtGuardExt;
import io.aklivity.zilla.runtime.guard.jwt.ext.JwtGuardExtFactorySpi;

public final class JwtGuardFactorySpi implements GuardFactorySpi
{
    @Override
    public String type()
    {
        return JwtGuard.NAME;
    }

    @Override
    public JwtGuard create(
        Configuration config)
    {
        List<JwtGuardExt> exts = Factory.instantiate(ServiceLoader.load(JwtGuardExtFactorySpi.class))
            .stream()
            .map(spi -> spi.create(config))
            .toList();
        return new JwtGuard(config, exts);
    }
}
