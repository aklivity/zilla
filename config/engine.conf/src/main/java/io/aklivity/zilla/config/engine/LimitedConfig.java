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
package io.aklivity.zilla.config.engine;

import static java.util.function.Function.identity;

import java.util.List;
import java.util.function.Function;

public class LimitedConfig extends NamedConfig
{
    public static <T> LimitedConfigBuilder<T> builder(
        Function<LimitedConfig, T> mapper)
    {
        return new LimitedConfigBuilder<>(mapper);
    }

    public static LimitedConfigBuilder<LimitedConfig> builder()
    {
        return new LimitedConfigBuilder<>(identity());
    }

    /** the terms summed into the cost of one operation, empty for one unit */
    public final List<LimitCostConfig> costs;

    LimitedConfig(
        String name,
        List<LimitCostConfig> costs)
    {
        super(name);
        this.costs = costs;
    }
}
