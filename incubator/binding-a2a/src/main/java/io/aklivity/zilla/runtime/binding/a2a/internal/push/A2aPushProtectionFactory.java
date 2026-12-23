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
package io.aklivity.zilla.runtime.binding.a2a.internal.push;

import java.util.List;
import java.util.ServiceLoader;
import java.util.function.Supplier;

import io.aklivity.zilla.config.binding.a2a.A2aOptionsConfig;
import io.aklivity.zilla.config.engine.Config;
import io.aklivity.zilla.config.engine.ConfigException;
import io.aklivity.zilla.runtime.binding.a2a.push.A2aPushProtectionContext;
import io.aklivity.zilla.runtime.binding.a2a.push.A2aPushProtectionFactorySpi;
import io.aklivity.zilla.runtime.binding.a2a.push.A2aPushProtectionHandler;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.EngineContext;

public final class A2aPushProtectionFactory
{
    private static final String ENCRYPTION_NAME = "encryption";

    private final List<A2aPushProtectionContext> contexts;

    public A2aPushProtectionFactory(
        Configuration config,
        EngineContext context)
    {
        this.contexts = ServiceLoader
            .load(A2aPushProtectionFactorySpi.class)
            .stream()
            .map(Supplier::get)
            .map(factory -> factory.create(config))
            .map(protection -> protection.supply(context))
            .toList();
    }

    public A2aPushProtectionHandler supplyHandler(
        A2aOptionsConfig options)
    {
        A2aPushProtectionHandler handler = null;

        if (options != null)
        {
            for (int i = 0; handler == null && i < contexts.size(); i++)
            {
                handler = contexts.get(i).supplyHandler(options);
            }

            if (handler == null && options.pushExt(ENCRYPTION_NAME, Config.class) != null)
            {
                throw new ConfigException("push encryption is configured but no installed protection handles it");
            }
        }

        return handler;
    }
}
