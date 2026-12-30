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

import static java.util.Objects.requireNonNull;
import static java.util.ServiceLoader.load;

import java.util.Map;

import io.aklivity.zilla.config.engine.factory.Factory;
import io.aklivity.zilla.runtime.engine.Configuration;

public final class LimitFactory extends Factory
{
    private final Map<String, LimitFactorySpi> factorySpis;

    public static LimitFactory instantiate()
    {
        return instantiate(load(LimitFactorySpi.class), LimitFactory::new);
    }

    public Iterable<String> names()
    {
        return factorySpis.keySet();
    }

    public Limit create(
        String name,
        Configuration config)
    {
        requireNonNull(name, "name");

        LimitFactorySpi factorySpi = requireNonNull(factorySpis.get(name), () -> "Unrecognized limit name: " + name);

        return factorySpi.create(config);
    }

    private LimitFactory(
        Map<String, LimitFactorySpi> factorySpis)
    {
        this.factorySpis = factorySpis;
    }
}
