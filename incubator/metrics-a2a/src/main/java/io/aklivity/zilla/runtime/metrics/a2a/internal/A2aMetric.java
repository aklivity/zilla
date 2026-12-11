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

import static io.aklivity.zilla.runtime.metrics.a2a.internal.A2aMeasure.DURATION;

import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.metrics.Metric;
import io.aklivity.zilla.runtime.engine.metrics.MetricContext;

public final class A2aMetric implements Metric
{
    private static final String GROUP = A2aMetricGroup.NAME;

    private final A2aOperation operation;
    private final A2aMeasure measure;

    A2aMetric(
        A2aOperation operation,
        A2aMeasure measure)
    {
        this.operation = operation;
        this.measure = measure;
    }

    static String name(
        A2aOperation operation,
        A2aMeasure measure)
    {
        return measure == DURATION
            ? String.format("%s.%s.duration", GROUP, operation.segment())
            : String.format("%s.%s", GROUP, operation.segment());
    }

    @Override
    public String name()
    {
        return name(operation, measure);
    }

    @Override
    public Kind kind()
    {
        return measure == DURATION ? Kind.HISTOGRAM : Kind.COUNTER;
    }

    @Override
    public Unit unit()
    {
        return measure == DURATION ? Unit.NANOSECONDS : Unit.COUNT;
    }

    @Override
    public String description()
    {
        return measure == DURATION
            ? String.format("Duration of A2A %s", operation.summary())
            : String.format("A2A %s", operation.summary());
    }

    @Override
    public MetricContext supply(
        EngineContext context)
    {
        return new A2aMetricContext(GROUP, name(), kind(), operation, measure, context::supplyTypeId);
    }
}
