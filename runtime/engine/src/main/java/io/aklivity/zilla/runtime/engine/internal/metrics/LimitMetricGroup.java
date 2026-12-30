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

import java.util.Collection;
import java.util.Map;

import io.aklivity.zilla.runtime.engine.metrics.Metric;
import io.aklivity.zilla.runtime.engine.metrics.MetricGroup;

/**
 * Metrics the engine records for limits.
 */
public final class LimitMetricGroup implements MetricGroup
{
    public static final String NAME = "limit";

    private final Map<String, Metric> metrics = Map.of(
        LimitMetric.UNITS.name(), LimitMetric.UNITS,
        LimitMetric.OPERATIONS.name(), LimitMetric.OPERATIONS,
        LimitMetric.BYTES.name(), LimitMetric.BYTES,
        LimitMetric.REFUSED.name(), LimitMetric.REFUSED);

    @Override
    public String name()
    {
        return NAME;
    }

    @Override
    public Metric supply(
        String name)
    {
        return metrics.get(name);
    }

    @Override
    public Collection<String> metricNames()
    {
        return metrics.keySet();
    }
}
