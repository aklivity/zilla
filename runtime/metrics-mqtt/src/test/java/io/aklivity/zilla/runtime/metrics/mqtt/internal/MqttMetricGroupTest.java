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
package io.aklivity.zilla.runtime.metrics.mqtt.internal;

import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.CoreMatchers.instanceOf;
import static org.hamcrest.CoreMatchers.nullValue;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;

import java.util.Collection;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.Test;

import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.metrics.Metric;
import io.aklivity.zilla.runtime.engine.metrics.MetricContext;
import io.aklivity.zilla.runtime.engine.metrics.MetricGroup;

public class MqttMetricGroupTest
{
    @Test
    public void shouldReturnMetricNames()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Collection<String> metricNames = metricGroup.metricNames();

        assertThat(metricNames, containsInAnyOrder(
            "mqtt.cache.dropped.at.most.once",
            "mqtt.cache.blocked.publishes",
            "mqtt.cache.rejected.oversize",
            "mqtt.cache.upstream.failed"
        ));
    }

    @Test
    public void shouldNotResolveUnknownMetric()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        assertThat(metricGroup.supply("mqtt.unknown"), nullValue());
    }

    @Test
    public void shouldResolveMqttCacheDroppedAtMostOnce()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Metric metric = metricGroup.supply("mqtt.cache.dropped.at.most.once");

        assertThat(metric, instanceOf(MqttCacheDroppedAtMostOnceMetric.class));
        assertThat(metric.name(), equalTo("mqtt.cache.dropped.at.most.once"));
        assertThat(metric.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(metric.unit(), equalTo(Metric.Unit.COUNT));
        assertThat(metric.description(), equalTo("At-most-once messages dropped by the MQTT cache when a bounded queue is full"));
    }

    @Test
    public void shouldResolveMqttCacheDroppedAtMostOnceContext()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());
        Metric metric = metricGroup.supply("mqtt.cache.dropped.at.most.once");

        MetricContext context = metric.supply(null);

        assertThat(context, instanceOf(MqttCacheDroppedAtMostOnceMetricContext.class));
        assertThat(context.group(), equalTo("mqtt"));
        assertThat(context.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
        assertThat(context.supply(new AtomicLong()::addAndGet), equalTo(MessageConsumer.NOOP));
    }

    @Test
    public void shouldResolveMqttCacheBlockedPublishes()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Metric metric = metricGroup.supply("mqtt.cache.blocked.publishes");

        assertThat(metric, instanceOf(MqttCacheBlockedPublishesMetric.class));
        assertThat(metric.name(), equalTo("mqtt.cache.blocked.publishes"));
        assertThat(metric.kind(), equalTo(Metric.Kind.GAUGE));
        assertThat(metric.unit(), equalTo(Metric.Unit.COUNT));
        assertThat(metric.description(), equalTo("MQTT publish streams held by the cache awaiting backlog space"));
    }

    @Test
    public void shouldResolveMqttCacheBlockedPublishesContext()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());
        Metric metric = metricGroup.supply("mqtt.cache.blocked.publishes");

        MetricContext context = metric.supply(null);

        assertThat(context, instanceOf(MqttCacheBlockedPublishesMetricContext.class));
        assertThat(context.group(), equalTo("mqtt"));
        assertThat(context.kind(), equalTo(Metric.Kind.GAUGE));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
        assertThat(context.supply(new AtomicLong()::addAndGet), equalTo(MessageConsumer.NOOP));
    }

    @Test
    public void shouldResolveMqttCacheRejectedOversize()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Metric metric = metricGroup.supply("mqtt.cache.rejected.oversize");

        assertThat(metric, instanceOf(MqttCacheRejectedOversizeMetric.class));
        assertThat(metric.name(), equalTo("mqtt.cache.rejected.oversize"));
        assertThat(metric.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(metric.unit(), equalTo(Metric.Unit.COUNT));
        assertThat(metric.description(), equalTo("MQTT publishes rejected by the cache for exceeding half the region capacity"));
    }

    @Test
    public void shouldResolveMqttCacheRejectedOversizeContext()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());
        Metric metric = metricGroup.supply("mqtt.cache.rejected.oversize");

        MetricContext context = metric.supply(null);

        assertThat(context, instanceOf(MqttCacheRejectedOversizeMetricContext.class));
        assertThat(context.group(), equalTo("mqtt"));
        assertThat(context.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
        assertThat(context.supply(new AtomicLong()::addAndGet), equalTo(MessageConsumer.NOOP));
    }

    @Test
    public void shouldResolveMqttCacheUpstreamFailed()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Metric metric = metricGroup.supply("mqtt.cache.upstream.failed");

        assertThat(metric, instanceOf(MqttCacheUpstreamFailedMetric.class));
        assertThat(metric.name(), equalTo("mqtt.cache.upstream.failed"));
        assertThat(metric.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(metric.unit(), equalTo(Metric.Unit.COUNT));
        assertThat(metric.description(), equalTo("MQTT publishes the cache upstream failed after the cache accepted them"));
    }

    @Test
    public void shouldResolveMqttCacheUpstreamFailedContext()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());
        Metric metric = metricGroup.supply("mqtt.cache.upstream.failed");

        MetricContext context = metric.supply(null);

        assertThat(context, instanceOf(MqttCacheUpstreamFailedMetricContext.class));
        assertThat(context.group(), equalTo("mqtt"));
        assertThat(context.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
        assertThat(context.supply(new AtomicLong()::addAndGet), equalTo(MessageConsumer.NOOP));
    }
}
