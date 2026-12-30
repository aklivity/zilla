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

import java.util.Objects;

/**
 * One term of the cost of an operation: {@code max(1, ceil(measure / per)) * weight} units.
 */
public final class LimitCostConfig
{
    public static final String MEASURE_COUNT = "count";
    public static final String MEASURE_BYTES = "bytes";
    public static final long PER_DEFAULT = 1L;
    public static final long WEIGHT_DEFAULT = 1L;

    public final String measure;
    public final long per;
    public final long weight;

    public LimitCostConfig(
        String measure,
        long per,
        long weight)
    {
        this.measure = measure;
        this.per = per;
        this.weight = weight;
    }

    public long units(
        long amount)
    {
        return Math.max(1L, amount / per + (amount % per != 0L ? 1L : 0L)) * weight;
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(measure, per, weight);
    }

    @Override
    public boolean equals(
        Object obj)
    {
        return obj == this || obj instanceof LimitCostConfig that &&
            Objects.equals(measure, that.measure) && per == that.per && weight == that.weight;
    }
}
