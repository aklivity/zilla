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

import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.metrics.Metric;
import io.aklivity.zilla.runtime.engine.metrics.MetricContext;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.A2aTaskState;

public final class A2aTaskStateMetric implements Metric
{
    private static final String GROUP = A2aMetricGroup.NAME;

    private final A2aTaskState state;

    A2aTaskStateMetric(
        A2aTaskState state)
    {
        this.state = state;
    }

    static String name(
        A2aTaskState state)
    {
        return String.format("%s.tasks.state.%s", GROUP, state.name().toLowerCase());
    }

    @Override
    public String name()
    {
        return name(state);
    }

    @Override
    public Kind kind()
    {
        return Kind.COUNTER;
    }

    @Override
    public Unit unit()
    {
        return Unit.COUNT;
    }

    @Override
    public String description()
    {
        return String.format("A2A terminal task results delivered as %s", state.name());
    }

    @Override
    public MetricContext supply(
        EngineContext context)
    {
        return new A2aTaskStateMetricContext(GROUP, kind(), state);
    }
}
