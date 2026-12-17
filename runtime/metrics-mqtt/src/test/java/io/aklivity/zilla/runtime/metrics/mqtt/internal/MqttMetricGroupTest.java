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
            "mqtt.cache.expired.at.most.once",
            "mqtt.cache.blocked.publishes",
            "mqtt.cache.rejected.oversize",
            "mqtt.cache.upstream.failed",
            "mqtt.cache.peer.publish.opened",
            "mqtt.cache.peer.publish.lost",
            "mqtt.cache.publish.forwarded",
            "mqtt.cache.publish.local",
            "mqtt.cache.publish.rejected",
            "mqtt.cache.peer.publish.streams",
            "mqtt.cache.upstream.publish.streams",
            "mqtt.cache.upstream.in.flight",
            "mqtt.cache.upstream.publish.ack.latency",
            "mqtt.cache.backlog.used.bytes",
            "mqtt.cache.backlog.oldest.age",
            "mqtt.cache.edge.used.bytes",
            "mqtt.cache.edge.oldest.age",
            "mqtt.cache.upstream.pending"
        ));
    }

    @Test
    public void shouldResolveMqttCachePeerPublishOpened()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Metric metric = metricGroup.supply("mqtt.cache.peer.publish.opened");

        assertThat(metric, instanceOf(MqttCachePeerPublishOpenedMetric.class));
        assertThat(metric.name(), equalTo("mqtt.cache.peer.publish.opened"));
        assertThat(metric.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(metric.unit(), equalTo(Metric.Unit.COUNT));
        assertThat(metric.description(), equalTo("MQTT peer publish streams the cache opened to a topic owner"));
    }

    @Test
    public void shouldResolveMqttCachePeerPublishOpenedContext()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());
        Metric metric = metricGroup.supply("mqtt.cache.peer.publish.opened");

        MetricContext context = metric.supply(null);

        assertThat(context, instanceOf(MqttCachePeerPublishOpenedMetricContext.class));
        assertThat(context.group(), equalTo("mqtt"));
        assertThat(context.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
        assertThat(context.supply(new AtomicLong()::addAndGet), equalTo(MessageConsumer.NOOP));
    }

    @Test
    public void shouldResolveMqttCachePeerPublishLost()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Metric metric = metricGroup.supply("mqtt.cache.peer.publish.lost");

        assertThat(metric, instanceOf(MqttCachePeerPublishLostMetric.class));
        assertThat(metric.name(), equalTo("mqtt.cache.peer.publish.lost"));
        assertThat(metric.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(metric.unit(), equalTo(Metric.Unit.COUNT));
        assertThat(metric.description(), equalTo("MQTT peer publish streams the cache lost to a reset or abort"));
    }

    @Test
    public void shouldResolveMqttCachePeerPublishLostContext()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());
        Metric metric = metricGroup.supply("mqtt.cache.peer.publish.lost");

        MetricContext context = metric.supply(null);

        assertThat(context, instanceOf(MqttCachePeerPublishLostMetricContext.class));
        assertThat(context.group(), equalTo("mqtt"));
        assertThat(context.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
        assertThat(context.supply(new AtomicLong()::addAndGet), equalTo(MessageConsumer.NOOP));
    }

    @Test
    public void shouldResolveMqttCachePublishForwarded()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Metric metric = metricGroup.supply("mqtt.cache.publish.forwarded");

        assertThat(metric, instanceOf(MqttCachePublishForwardedMetric.class));
        assertThat(metric.name(), equalTo("mqtt.cache.publish.forwarded"));
        assertThat(metric.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(metric.unit(), equalTo(Metric.Unit.COUNT));
        assertThat(metric.description(), equalTo("MQTT publishes the cache forwarded to a topic owner on another worker"));
    }

    @Test
    public void shouldResolveMqttCachePublishForwardedContext()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());
        Metric metric = metricGroup.supply("mqtt.cache.publish.forwarded");

        MetricContext context = metric.supply(null);

        assertThat(context, instanceOf(MqttCachePublishForwardedMetricContext.class));
        assertThat(context.group(), equalTo("mqtt"));
        assertThat(context.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
        assertThat(context.supply(new AtomicLong()::addAndGet), equalTo(MessageConsumer.NOOP));
    }

    @Test
    public void shouldResolveMqttCachePublishLocal()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Metric metric = metricGroup.supply("mqtt.cache.publish.local");

        assertThat(metric, instanceOf(MqttCachePublishLocalMetric.class));
        assertThat(metric.name(), equalTo("mqtt.cache.publish.local"));
        assertThat(metric.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(metric.unit(), equalTo(Metric.Unit.COUNT));
        assertThat(metric.description(), equalTo("MQTT publishes the cache accepted for a topic it owns"));
    }

    @Test
    public void shouldResolveMqttCachePublishLocalContext()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());
        Metric metric = metricGroup.supply("mqtt.cache.publish.local");

        MetricContext context = metric.supply(null);

        assertThat(context, instanceOf(MqttCachePublishLocalMetricContext.class));
        assertThat(context.group(), equalTo("mqtt"));
        assertThat(context.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
        assertThat(context.supply(new AtomicLong()::addAndGet), equalTo(MessageConsumer.NOOP));
    }

    @Test
    public void shouldResolveMqttCacheExpiredAtMostOnce()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Metric metric = metricGroup.supply("mqtt.cache.expired.at.most.once");

        assertThat(metric, instanceOf(MqttCacheExpiredAtMostOnceMetric.class));
        assertThat(metric.name(), equalTo("mqtt.cache.expired.at.most.once"));
        assertThat(metric.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(metric.unit(), equalTo(Metric.Unit.COUNT));
        assertThat(metric.description(), equalTo(
            "At-most-once messages the MQTT cache discarded because the cache ring overwrote them before they were forwarded"));
    }

    @Test
    public void shouldResolveMqttCacheExpiredAtMostOnceContext()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());
        Metric metric = metricGroup.supply("mqtt.cache.expired.at.most.once");

        MetricContext context = metric.supply(null);

        assertThat(context, instanceOf(MqttCacheExpiredAtMostOnceMetricContext.class));
        assertThat(context.group(), equalTo("mqtt"));
        assertThat(context.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
        assertThat(context.supply(new AtomicLong()::addAndGet), equalTo(MessageConsumer.NOOP));
    }

    @Test
    public void shouldResolveMqttCachePublishRejected()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Metric metric = metricGroup.supply("mqtt.cache.publish.rejected");

        assertThat(metric, instanceOf(MqttCachePublishRejectedMetric.class));
        assertThat(metric.name(), equalTo("mqtt.cache.publish.rejected"));
        assertThat(metric.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(metric.unit(), equalTo(Metric.Unit.COUNT));
        assertThat(metric.description(), equalTo("MQTT publishes the cache rejected by resetting the publisher"));
    }

    @Test
    public void shouldResolveMqttCachePublishRejectedContext()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());
        Metric metric = metricGroup.supply("mqtt.cache.publish.rejected");

        MetricContext context = metric.supply(null);

        assertThat(context, instanceOf(MqttCachePublishRejectedMetricContext.class));
        assertThat(context.group(), equalTo("mqtt"));
        assertThat(context.kind(), equalTo(Metric.Kind.COUNTER));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
        assertThat(context.supply(new AtomicLong()::addAndGet), equalTo(MessageConsumer.NOOP));
    }

    @Test
    public void shouldResolveMqttCachePeerPublishStreams()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Metric metric = metricGroup.supply("mqtt.cache.peer.publish.streams");

        assertThat(metric, instanceOf(MqttCachePeerPublishStreamsMetric.class));
        assertThat(metric.name(), equalTo("mqtt.cache.peer.publish.streams"));
        assertThat(metric.kind(), equalTo(Metric.Kind.GAUGE));
        assertThat(metric.unit(), equalTo(Metric.Unit.COUNT));
        assertThat(metric.description(), equalTo("MQTT peer publish streams currently open from the cache to topic owners"));
    }

    @Test
    public void shouldResolveMqttCachePeerPublishStreamsContext()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());
        Metric metric = metricGroup.supply("mqtt.cache.peer.publish.streams");

        MetricContext context = metric.supply(null);

        assertThat(context, instanceOf(MqttCachePeerPublishStreamsMetricContext.class));
        assertThat(context.group(), equalTo("mqtt"));
        assertThat(context.kind(), equalTo(Metric.Kind.GAUGE));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
        assertThat(context.supply(new AtomicLong()::addAndGet), equalTo(MessageConsumer.NOOP));
    }

    @Test
    public void shouldResolveMqttCacheUpstreamPublishStreams()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Metric metric = metricGroup.supply("mqtt.cache.upstream.publish.streams");

        assertThat(metric, instanceOf(MqttCacheUpstreamPublishStreamsMetric.class));
        assertThat(metric.name(), equalTo("mqtt.cache.upstream.publish.streams"));
        assertThat(metric.kind(), equalTo(Metric.Kind.GAUGE));
        assertThat(metric.unit(), equalTo(Metric.Unit.COUNT));
        assertThat(metric.description(), equalTo("MQTT upstream publish streams currently open from the cache"));
    }

    @Test
    public void shouldResolveMqttCacheUpstreamPublishStreamsContext()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());
        Metric metric = metricGroup.supply("mqtt.cache.upstream.publish.streams");

        MetricContext context = metric.supply(null);

        assertThat(context, instanceOf(MqttCacheUpstreamPublishStreamsMetricContext.class));
        assertThat(context.group(), equalTo("mqtt"));
        assertThat(context.kind(), equalTo(Metric.Kind.GAUGE));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
        assertThat(context.supply(new AtomicLong()::addAndGet), equalTo(MessageConsumer.NOOP));
    }

    @Test
    public void shouldResolveMqttCacheUpstreamInFlight()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Metric metric = metricGroup.supply("mqtt.cache.upstream.in.flight");

        assertThat(metric, instanceOf(MqttCacheUpstreamInFlightMetric.class));
        assertThat(metric.name(), equalTo("mqtt.cache.upstream.in.flight"));
        assertThat(metric.kind(), equalTo(Metric.Kind.GAUGE));
        assertThat(metric.unit(), equalTo(Metric.Unit.COUNT));
        assertThat(metric.description(), equalTo("MQTT upstream publishes awaiting acknowledgement from the cache"));
    }

    @Test
    public void shouldResolveMqttCacheUpstreamInFlightContext()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());
        Metric metric = metricGroup.supply("mqtt.cache.upstream.in.flight");

        MetricContext context = metric.supply(null);

        assertThat(context, instanceOf(MqttCacheUpstreamInFlightMetricContext.class));
        assertThat(context.group(), equalTo("mqtt"));
        assertThat(context.kind(), equalTo(Metric.Kind.GAUGE));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
        assertThat(context.supply(new AtomicLong()::addAndGet), equalTo(MessageConsumer.NOOP));
    }

    @Test
    public void shouldResolveMqttCacheUpstreamPublishAckLatency()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Metric metric = metricGroup.supply("mqtt.cache.upstream.publish.ack.latency");

        assertThat(metric, instanceOf(MqttCacheUpstreamPublishAckLatencyMetric.class));
        assertThat(metric.name(), equalTo("mqtt.cache.upstream.publish.ack.latency"));
        assertThat(metric.kind(), equalTo(Metric.Kind.HISTOGRAM));
        assertThat(metric.unit(), equalTo(Metric.Unit.NANOSECONDS));
        assertThat(metric.description(), equalTo("MQTT upstream publish acknowledgement latency observed by the cache"));
    }

    @Test
    public void shouldResolveMqttCacheUpstreamPublishAckLatencyContext()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());
        Metric metric = metricGroup.supply("mqtt.cache.upstream.publish.ack.latency");

        MetricContext context = metric.supply(null);

        assertThat(context, instanceOf(MqttCacheUpstreamPublishAckLatencyMetricContext.class));
        assertThat(context.group(), equalTo("mqtt"));
        assertThat(context.kind(), equalTo(Metric.Kind.HISTOGRAM));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
        assertThat(context.supply(new AtomicLong()::addAndGet), equalTo(MessageConsumer.NOOP));
    }

    @Test
    public void shouldResolveMqttCacheBacklogUsedBytes()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Metric metric = metricGroup.supply("mqtt.cache.backlog.used.bytes");

        assertThat(metric, instanceOf(MqttCacheBacklogUsedBytesMetric.class));
        assertThat(metric.name(), equalTo("mqtt.cache.backlog.used.bytes"));
        assertThat(metric.kind(), equalTo(Metric.Kind.GAUGE));
        assertThat(metric.unit(), equalTo(Metric.Unit.BYTES));
        assertThat(metric.description(), equalTo("MQTT cache backlog bytes reserved from its oldest unreleased entry"));
    }

    @Test
    public void shouldResolveMqttCacheBacklogUsedBytesContext()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());
        Metric metric = metricGroup.supply("mqtt.cache.backlog.used.bytes");

        MetricContext context = metric.supply(null);

        assertThat(context, instanceOf(MqttCacheBacklogUsedBytesMetricContext.class));
        assertThat(context.group(), equalTo("mqtt"));
        assertThat(context.kind(), equalTo(Metric.Kind.GAUGE));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
        assertThat(context.supply(new AtomicLong()::addAndGet), equalTo(MessageConsumer.NOOP));
    }

    @Test
    public void shouldResolveMqttCacheBacklogOldestAge()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Metric metric = metricGroup.supply("mqtt.cache.backlog.oldest.age");

        assertThat(metric, instanceOf(MqttCacheBacklogOldestAgeMetric.class));
        assertThat(metric.name(), equalTo("mqtt.cache.backlog.oldest.age"));
        assertThat(metric.kind(), equalTo(Metric.Kind.GAUGE));
        assertThat(metric.unit(), equalTo(Metric.Unit.NANOSECONDS));
        assertThat(metric.description(), equalTo("MQTT cache backlog age of its oldest unreleased entry"));
    }

    @Test
    public void shouldResolveMqttCacheBacklogOldestAgeContext()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());
        Metric metric = metricGroup.supply("mqtt.cache.backlog.oldest.age");

        MetricContext context = metric.supply(null);

        assertThat(context, instanceOf(MqttCacheBacklogOldestAgeMetricContext.class));
        assertThat(context.group(), equalTo("mqtt"));
        assertThat(context.kind(), equalTo(Metric.Kind.GAUGE));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
        assertThat(context.supply(new AtomicLong()::addAndGet), equalTo(MessageConsumer.NOOP));
    }

    @Test
    public void shouldResolveMqttCacheEdgeUsedBytes()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Metric metric = metricGroup.supply("mqtt.cache.edge.used.bytes");

        assertThat(metric, instanceOf(MqttCacheEdgeUsedBytesMetric.class));
        assertThat(metric.name(), equalTo("mqtt.cache.edge.used.bytes"));
        assertThat(metric.kind(), equalTo(Metric.Kind.GAUGE));
        assertThat(metric.unit(), equalTo(Metric.Unit.BYTES));
        assertThat(metric.description(), equalTo("MQTT cache edge bytes reserved from its oldest unreleased entry"));
    }

    @Test
    public void shouldResolveMqttCacheEdgeUsedBytesContext()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());
        Metric metric = metricGroup.supply("mqtt.cache.edge.used.bytes");

        MetricContext context = metric.supply(null);

        assertThat(context, instanceOf(MqttCacheEdgeUsedBytesMetricContext.class));
        assertThat(context.group(), equalTo("mqtt"));
        assertThat(context.kind(), equalTo(Metric.Kind.GAUGE));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
        assertThat(context.supply(new AtomicLong()::addAndGet), equalTo(MessageConsumer.NOOP));
    }

    @Test
    public void shouldResolveMqttCacheEdgeOldestAge()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Metric metric = metricGroup.supply("mqtt.cache.edge.oldest.age");

        assertThat(metric, instanceOf(MqttCacheEdgeOldestAgeMetric.class));
        assertThat(metric.name(), equalTo("mqtt.cache.edge.oldest.age"));
        assertThat(metric.kind(), equalTo(Metric.Kind.GAUGE));
        assertThat(metric.unit(), equalTo(Metric.Unit.NANOSECONDS));
        assertThat(metric.description(), equalTo("MQTT cache edge age of its oldest unreleased entry"));
    }

    @Test
    public void shouldResolveMqttCacheEdgeOldestAgeContext()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());
        Metric metric = metricGroup.supply("mqtt.cache.edge.oldest.age");

        MetricContext context = metric.supply(null);

        assertThat(context, instanceOf(MqttCacheEdgeOldestAgeMetricContext.class));
        assertThat(context.group(), equalTo("mqtt"));
        assertThat(context.kind(), equalTo(Metric.Kind.GAUGE));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
        assertThat(context.supply(new AtomicLong()::addAndGet), equalTo(MessageConsumer.NOOP));
    }

    @Test
    public void shouldResolveMqttCacheUpstreamPending()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());

        Metric metric = metricGroup.supply("mqtt.cache.upstream.pending");

        assertThat(metric, instanceOf(MqttCacheUpstreamPendingMetric.class));
        assertThat(metric.name(), equalTo("mqtt.cache.upstream.pending"));
        assertThat(metric.kind(), equalTo(Metric.Kind.GAUGE));
        assertThat(metric.unit(), equalTo(Metric.Unit.COUNT));
        assertThat(metric.description(), equalTo("MQTT publishes the cache holds while its upstream session is not open"));
    }

    @Test
    public void shouldResolveMqttCacheUpstreamPendingContext()
    {
        MetricGroup metricGroup = new MqttMetricGroup(new Configuration());
        Metric metric = metricGroup.supply("mqtt.cache.upstream.pending");

        MetricContext context = metric.supply(null);

        assertThat(context, instanceOf(MqttCacheUpstreamPendingMetricContext.class));
        assertThat(context.group(), equalTo("mqtt"));
        assertThat(context.kind(), equalTo(Metric.Kind.GAUGE));
        assertThat(context.direction(), equalTo(MetricContext.Direction.BOTH));
        assertThat(context.supply(new AtomicLong()::addAndGet), equalTo(MessageConsumer.NOOP));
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
