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

import java.util.Collection;
import java.util.Map;
import java.util.function.Supplier;

import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.metrics.Metric;
import io.aklivity.zilla.runtime.engine.metrics.MetricGroup;

public class MqttMetricGroup implements MetricGroup
{
    public static final String NAME = "mqtt";

    private final Map<String, Supplier<Metric>> mqttMetrics = Map.ofEntries(
        Map.entry(MqttCacheDroppedAtMostOnceMetric.NAME, (Supplier<Metric>) MqttCacheDroppedAtMostOnceMetric::new),
        Map.entry(MqttCacheExpiredAtMostOnceMetric.NAME, (Supplier<Metric>) MqttCacheExpiredAtMostOnceMetric::new),
        Map.entry(MqttCacheBlockedPublishesMetric.NAME, (Supplier<Metric>) MqttCacheBlockedPublishesMetric::new),
        Map.entry(MqttCacheRejectedOversizeMetric.NAME, (Supplier<Metric>) MqttCacheRejectedOversizeMetric::new),
        Map.entry(MqttCacheUpstreamFailedMetric.NAME, (Supplier<Metric>) MqttCacheUpstreamFailedMetric::new),
        Map.entry(MqttCachePeerPublishOpenedMetric.NAME, (Supplier<Metric>) MqttCachePeerPublishOpenedMetric::new),
        Map.entry(MqttCachePeerPublishLostMetric.NAME, (Supplier<Metric>) MqttCachePeerPublishLostMetric::new),
        Map.entry(MqttCachePublishForwardedMetric.NAME, (Supplier<Metric>) MqttCachePublishForwardedMetric::new),
        Map.entry(MqttCachePublishLocalMetric.NAME, (Supplier<Metric>) MqttCachePublishLocalMetric::new),
        Map.entry(MqttCachePublishRejectedMetric.NAME, (Supplier<Metric>) MqttCachePublishRejectedMetric::new),
        Map.entry(MqttCachePeerPublishStreamsMetric.NAME, (Supplier<Metric>) MqttCachePeerPublishStreamsMetric::new),
        Map.entry(MqttCacheUpstreamPublishStreamsMetric.NAME, (Supplier<Metric>) MqttCacheUpstreamPublishStreamsMetric::new),
        Map.entry(MqttCacheUpstreamInFlightMetric.NAME, (Supplier<Metric>) MqttCacheUpstreamInFlightMetric::new),
        Map.entry(MqttCacheUpstreamPublishAckLatencyMetric.NAME,
            (Supplier<Metric>) MqttCacheUpstreamPublishAckLatencyMetric::new),
        Map.entry(MqttCacheBacklogUsedBytesMetric.NAME, (Supplier<Metric>) MqttCacheBacklogUsedBytesMetric::new),
        Map.entry(MqttCacheBacklogOldestAgeMetric.NAME, (Supplier<Metric>) MqttCacheBacklogOldestAgeMetric::new),
        Map.entry(MqttCacheEdgeUsedBytesMetric.NAME, (Supplier<Metric>) MqttCacheEdgeUsedBytesMetric::new),
        Map.entry(MqttCacheEdgeOldestAgeMetric.NAME, (Supplier<Metric>) MqttCacheEdgeOldestAgeMetric::new),
        Map.entry(MqttCacheUpstreamPendingMetric.NAME, (Supplier<Metric>) MqttCacheUpstreamPendingMetric::new)
    );

    public MqttMetricGroup(
        Configuration config)
    {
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
        return mqttMetrics.getOrDefault(name, () -> null).get();
    }

    @Override
    public Collection<String> metricNames()
    {
        return mqttMetrics.keySet();
    }
}
