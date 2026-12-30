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
package io.aklivity.zilla.runtime.engine.internal.metrics;

import java.util.function.LongConsumer;

import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.metrics.Metric;
import io.aklivity.zilla.runtime.engine.metrics.MetricContext;

/**
 * A counter recorded as limits are applied, rather than by observing streams.
 */
public final class LimitMetric implements Metric
{
    public static final LimitMetric UNITS =
        new LimitMetric("limit.units", Unit.COUNT, "Units consumed against a limit");
    public static final LimitMetric OPERATIONS =
        new LimitMetric("limit.operations", Unit.COUNT, "Operations admitted by a limit");
    public static final LimitMetric BYTES =
        new LimitMetric("limit.bytes", Unit.BYTES, "Payload bytes of operations admitted by a limit");
    public static final LimitMetric REFUSED =
        new LimitMetric("limit.refused", Unit.COUNT, "Operations refused by a limit");

    private final String name;
    private final Unit unit;
    private final String description;

    private LimitMetric(
        String name,
        Unit unit,
        String description)
    {
        this.name = name;
        this.unit = unit;
        this.description = description;
    }

    @Override
    public String name()
    {
        return name;
    }

    @Override
    public Kind kind()
    {
        return Kind.COUNTER;
    }

    @Override
    public Unit unit()
    {
        return unit;
    }

    @Override
    public String description()
    {
        return description;
    }

    @Override
    public MetricContext supply(
        EngineContext context)
    {
        return new MetricContext()
        {
            @Override
            public String group()
            {
                return LimitMetricGroup.NAME;
            }

            @Override
            public Kind kind()
            {
                return Kind.COUNTER;
            }

            @Override
            public Direction direction()
            {
                return Direction.BOTH;
            }

            @Override
            public MessageConsumer supply(
                LongConsumer recorder)
            {
                return MessageConsumer.NOOP;
            }
        };
    }
}
