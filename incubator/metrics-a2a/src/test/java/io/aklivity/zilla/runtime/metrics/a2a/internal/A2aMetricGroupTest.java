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

import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.CoreMatchers.nullValue;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.mockito.Mockito.mock;

import java.util.Collection;

import org.junit.Test;

import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.metrics.Metric;
import io.aklivity.zilla.runtime.engine.metrics.MetricContext;
import io.aklivity.zilla.runtime.engine.metrics.MetricGroup;

public class A2aMetricGroupTest
{
    private final Configuration config = new Configuration();

    @Test
    public void shouldReturnMetricNames()
    {
        MetricGroup metricGroup = new A2aMetricGroup(config);

        Collection<String> metricNames = metricGroup.metricNames();

        assertThat(metricNames, containsInAnyOrder(
            "a2a.agent.card", "a2a.agent.card.duration",
            "a2a.message.send", "a2a.message.send.duration",
            "a2a.message.stream", "a2a.message.stream.duration",
            "a2a.tasks.get", "a2a.tasks.get.duration",
            "a2a.tasks.list", "a2a.tasks.list.duration",
            "a2a.tasks.cancel", "a2a.tasks.cancel.duration",
            "a2a.tasks.subscribe", "a2a.tasks.subscribe.duration",
            "a2a.push.config.create", "a2a.push.config.create.duration",
            "a2a.push.config.get", "a2a.push.config.get.duration",
            "a2a.push.config.list", "a2a.push.config.list.duration",
            "a2a.push.config.delete", "a2a.push.config.delete.duration",
            "a2a.extended.agent.card", "a2a.extended.agent.card.duration",
            "a2a.task.submitted", "a2a.task.working", "a2a.task.completed", "a2a.task.failed",
            "a2a.task.canceled", "a2a.task.input.required", "a2a.task.rejected", "a2a.task.auth.required",
            "a2a.reset.bearer", "a2a.reset.error",
            "a2a.active.requests"));
    }

    @Test
    public void shouldResolveUnknownMetricAsNull()
    {
        MetricGroup metricGroup = new A2aMetricGroup(config);

        assertThat(metricGroup.supply("a2a.unknown"), nullValue());
        assertThat(metricGroup.name(), equalTo("a2a"));
    }

    @Test
    public void shouldResolveOperationCounter()
    {
        MetricGroup metricGroup = new A2aMetricGroup(config);

        Metric metric = metricGroup.supply("a2a.message.send");

        assertThat(metric.name(), equalTo("a2a.message.send"));
        assertThat(metric.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(metric.unit(), equalTo(Metric.Unit.COUNT));
        assertThat(metric.description(), equalTo("A2A message sends"));
    }

    @Test
    public void shouldResolveOperationDuration()
    {
        MetricGroup metricGroup = new A2aMetricGroup(config);

        Metric metric = metricGroup.supply("a2a.message.send.duration");

        assertThat(metric.name(), equalTo("a2a.message.send.duration"));
        assertThat(metric.kind(), equalTo(Metric.Kind.HISTOGRAM));
        assertThat(metric.unit(), equalTo(Metric.Unit.NANOSECONDS));
        assertThat(metric.description(), equalTo("Duration of A2A message sends"));
    }

    @Test
    public void shouldResolveTaskStateCounter()
    {
        MetricGroup metricGroup = new A2aMetricGroup(config);

        Metric metric = metricGroup.supply("a2a.task.input.required");

        assertThat(metric.name(), equalTo("a2a.task.input.required"));
        assertThat(metric.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(metric.unit(), equalTo(Metric.Unit.COUNT));
        assertThat(metric.description(), equalTo("A2A task transitions to INPUT_REQUIRED"));
    }

    @Test
    public void shouldResolveResetCounter()
    {
        MetricGroup metricGroup = new A2aMetricGroup(config);

        Metric metric = metricGroup.supply("a2a.reset.bearer");

        assertThat(metric.name(), equalTo("a2a.reset.bearer"));
        assertThat(metric.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(metric.unit(), equalTo(Metric.Unit.COUNT));
        assertThat(metric.description(), equalTo("A2A streams reset with bearer challenge"));
    }

    @Test
    public void shouldResolveActiveRequestsGauge()
    {
        MetricGroup metricGroup = new A2aMetricGroup(config);

        Metric metric = metricGroup.supply("a2a.active.requests");

        assertThat(metric.name(), equalTo("a2a.active.requests"));
        assertThat(metric.kind(), equalTo(Metric.Kind.GAUGE));
        assertThat(metric.unit(), equalTo(Metric.Unit.COUNT));
        assertThat(metric.description(), equalTo("Number of active A2A requests"));
    }

    @Test
    public void shouldResolveContext()
    {
        MetricGroup metricGroup = new A2aMetricGroup(config);
        Metric metric = metricGroup.supply("a2a.message.send");

        MetricContext context = metric.supply(mock(EngineContext.class));

        assertThat(context.group(), equalTo("a2a"));
        assertThat(context.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
    }

    @Test
    public void shouldResolveDirections()
    {
        MetricGroup metricGroup = new A2aMetricGroup(config);
        EngineContext engine = mock(EngineContext.class);

        assertThat(metricGroup.supply("a2a.task.working").supply(engine).direction(),
            equalTo(MetricContext.Direction.SENT));
        assertThat(metricGroup.supply("a2a.reset.error").supply(engine).direction(),
            equalTo(MetricContext.Direction.RECEIVED));
        assertThat(metricGroup.supply("a2a.active.requests").supply(engine).direction(),
            equalTo(MetricContext.Direction.BOTH));
    }
}
