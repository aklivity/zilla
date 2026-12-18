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
package io.aklivity.zilla.runtime.metrics.a2a.internal;

import static io.aklivity.zilla.runtime.metrics.a2a.internal.A2aMeasure.COUNT;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.A2aMeasure.DURATION;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.A2aTaskState.CANCELED;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.A2aTaskState.COMPLETED;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.A2aTaskState.FAILED;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.A2aTaskState.REJECTED;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.metrics.Metric;
import io.aklivity.zilla.runtime.engine.metrics.MetricGroup;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.A2aTaskState;

public class A2aMetricGroup implements MetricGroup
{
    public static final String NAME = "a2a";

    private static final List<A2aTaskState> TERMINAL_STATES = List.of(COMPLETED, FAILED, CANCELED, REJECTED);

    private final Map<String, Supplier<Metric>> a2aMetrics;

    public A2aMetricGroup(
        Configuration config)
    {
        Map<String, Supplier<Metric>> metrics = new LinkedHashMap<>();
        for (A2aOperation operation : A2aOperation.values())
        {
            metrics.put(A2aMetric.name(operation, COUNT), () -> new A2aMetric(operation, COUNT));
            metrics.put(A2aMetric.name(operation, DURATION), () -> new A2aMetric(operation, DURATION));
        }
        for (A2aTaskState state : TERMINAL_STATES)
        {
            metrics.put(A2aTaskStateMetric.name(state), () -> new A2aTaskStateMetric(state));
        }
        for (A2aReset reset : A2aReset.values())
        {
            metrics.put(A2aResetMetric.name(reset), () -> new A2aResetMetric(reset));
        }
        metrics.put("a2a.active.requests", A2aActiveRequestsMetric::new);
        this.a2aMetrics = metrics;
    }

    @Override
    public String name()
    {
        return NAME;
    }

    @Override
    public Metric supply(
        String name)
    {
        return a2aMetrics.getOrDefault(name, () -> null).get();
    }

    @Override
    public Collection<String> metricNames()
    {
        return a2aMetrics.keySet();
    }
}
