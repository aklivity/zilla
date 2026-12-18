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
package io.aklivity.zilla.runtime.binding.mqtt.internal.stream;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.LongConsumer;

import org.agrona.LangUtil;
import org.agrona.collections.Int2ObjectHashMap;
import org.agrona.collections.IntHashSet;
import org.agrona.collections.Long2ObjectHashMap;
import org.agrona.collections.Object2IntHashMap;

import io.aklivity.zilla.config.binding.mqtt.MqttCachePublish;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.binding.mqtt.internal.MqttBinding;
import io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration;
import io.aklivity.zilla.runtime.binding.mqtt.internal.MqttReasonCodes;
import io.aklivity.zilla.runtime.binding.mqtt.internal.cache.MqttCacheBacklog;
import io.aklivity.zilla.runtime.binding.mqtt.internal.cache.MqttCacheRegion;
import io.aklivity.zilla.runtime.binding.mqtt.internal.cache.MqttCacheRing;
import io.aklivity.zilla.runtime.binding.mqtt.internal.cache.MqttPeerReconciler;
import io.aklivity.zilla.runtime.binding.mqtt.internal.cache.MqttQosPartition;
import io.aklivity.zilla.runtime.binding.mqtt.internal.cache.MqttRetainedReplica;
import io.aklivity.zilla.runtime.binding.mqtt.internal.cache.MqttTopicFilterTrie;
import io.aklivity.zilla.runtime.binding.mqtt.internal.config.MqttBindingConfig;
import io.aklivity.zilla.runtime.binding.mqtt.internal.config.MqttRouteConfig;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttBinaryFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttQoS;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttWillMessageFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.Varint32FW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.ExtensionFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttFlushExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttOffsetStateFlags;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttPublishBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttPublishDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttPublishFlushExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttResetExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttSessionBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttSessionDataKind;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttSubscribeBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttSubscribeDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.AffinityScope;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;
import io.aklivity.zilla.runtime.engine.metrics.Metric;

public final class MqttCacheFactory implements MqttStreamFactory
{
    private static final int INITIAL_MAX = 65536;
    private static final int SUBSCRIBE_QOS_MAX = 2;
    private static final int PUBLISH_QOS_MAX = 2;
    private static final int PACKET_SIZE_MAX = 33792;
    private static final int CAPABILITIES = 0b1111;
    private static final String UNRELEASED_FORMAT = "1;";
    private static final int SEND_RETAINED_FLAG = 1;
    private static final int RETAIN_AS_PUBLISHED_FLAG = 1 << 1;
    private static final int RETAIN_FLAG = 1;
    private static final int FLAG_FIN = 0x01;
    private static final int FLAG_INIT = 0x02;
    private static final int WILL_FLAG = 0b0000_0100;
    private static final int NO_PACKET_ID = 0;
    private static final int HELD_FRAME_EXTENSION_ALLOWANCE = 256;
    private static final int WILL_SIGNAL_ID = 1;
    private static final String DROPPED_AT_MOST_ONCE_METRIC = "mqtt.cache.dropped.at.most.once";
    private static final String EXPIRED_AT_MOST_ONCE_METRIC = "mqtt.cache.expired.at.most.once";
    private static final String REJECTED_OVERSIZE_METRIC = "mqtt.cache.rejected.oversize";
    private static final String BLOCKED_PUBLISHES_METRIC = "mqtt.cache.blocked.publishes";
    private static final String UPSTREAM_FAILED_METRIC = "mqtt.cache.upstream.failed";
    private static final String PEER_PUBLISH_OPENED_METRIC = "mqtt.cache.peer.publish.opened";
    private static final String PEER_PUBLISH_LOST_METRIC = "mqtt.cache.peer.publish.lost";
    private static final String PUBLISH_FORWARDED_METRIC = "mqtt.cache.publish.forwarded";
    private static final String PUBLISH_LOCAL_METRIC = "mqtt.cache.publish.local";
    private static final String PUBLISH_REJECTED_METRIC = "mqtt.cache.publish.rejected";
    private static final String PEER_PUBLISH_STREAMS_METRIC = "mqtt.cache.peer.publish.streams";
    private static final String UPSTREAM_PUBLISH_STREAMS_METRIC = "mqtt.cache.upstream.publish.streams";
    private static final String UPSTREAM_IN_FLIGHT_METRIC = "mqtt.cache.upstream.in.flight";
    private static final String UPSTREAM_PUBLISH_ACK_LATENCY_METRIC = "mqtt.cache.upstream.publish.ack.latency";
    private static final String BACKLOG_USED_BYTES_METRIC = "mqtt.cache.backlog.used.bytes";
    private static final String BACKLOG_OLDEST_AGE_METRIC = "mqtt.cache.backlog.oldest.age";
    private static final String EDGE_USED_BYTES_METRIC = "mqtt.cache.edge.used.bytes";
    private static final String EDGE_OLDEST_AGE_METRIC = "mqtt.cache.edge.oldest.age";
    private static final String UPSTREAM_PENDING_METRIC = "mqtt.cache.upstream.pending";
    private static final int RESUME_SIGNAL_ID = 2;
    private static final int PUBLISH_IDLE_SIGNAL_ID = 3;
    private static final int BACKLOG_SAMPLE_SIGNAL_ID = 4;
    private static final long BACKLOG_SAMPLE_PERIOD_MILLIS = 1000L;
    private static final long NO_IDLE_DEADLINE = Long.MAX_VALUE;
    private static final int RETRY_SIGNAL_ID = 16;
    private static final Runnable NOOP = () ->
    {
    };
    private static final int REASON_SUCCESS = 0;
    private static final int REASON_UNSPECIFIED_ERROR = 0x80;
    private static final int UPSTREAM_PUBLISH_SLOTS = 6;
    private static final byte[] LIVE_RETAINED = {1};
    private static final String PEER_CLIENT_ID_PREFIX = "zilla:peer:";
    private static final int SESSION_STATE_STORED_MASK = 1 << 6;
    private static final int CLEAN_START_FLAG = 0b0000_0010;

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final FlushFW flushRO = new FlushFW();
    private final ResetFW resetRO = new ResetFW();
    private final WindowFW windowRO = new WindowFW();
    private final ExtensionFW extensionRO = new ExtensionFW();
    private final MqttBeginExFW mqttBeginExRO = new MqttBeginExFW();
    private final MqttDataExFW mqttDataExRO = new MqttDataExFW();
    private final MqttDataExFW messageExRO = new MqttDataExFW();
    private final MqttFlushExFW mqttFlushExRO = new MqttFlushExFW();
    private final OctetsFW emptyRO = new OctetsFW().wrap(new UnsafeBufferEx(new byte[0]), 0, 0);

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final MqttBeginExFW.Builder mqttBeginExRW = new MqttBeginExFW.Builder();
    private final MqttDataExFW.Builder mqttDataExRW = new MqttDataExFW.Builder();
    private final MqttFlushExFW.Builder mqttFlushExRW = new MqttFlushExFW.Builder();
    private final MqttResetExFW.Builder mqttResetExRW = new MqttResetExFW.Builder();
    private final MqttResetExFW mqttResetExRO = new MqttResetExFW();

    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx extBuffer;
    private final MutableDirectBufferEx dataExtBuffer;
    private final UnsafeBufferEx liveRetainedRO = new UnsafeBufferEx(LIVE_RETAINED);
    private final BindingHandler streamFactory;
    private final EngineContext context;
    private final int mqttTypeId;
    private final String cacheClientId;
    private final Path cacheDirectory;
    private final int cacheRingCapacity;
    private final int subscribeQueueCapacity;
    private final long upstreamRetryDelayMillis;
    private final long upstreamPublishIdleMillis;
    private final int upstreamRetryMaximum;
    private final int cacheBacklogCapacity;
    private final int cacheEdgeCapacity;
    private final Signaler signaler;
    private final BufferPool bufferPool;

    private final Long2ObjectHashMap<MqttBindingConfig> bindings = new Long2ObjectHashMap<>();
    private final Long2ObjectHashMap<CacheBinding> caches = new Long2ObjectHashMap<>();

    public MqttCacheFactory(
        MqttConfiguration config,
        EngineContext context)
    {
        this.writeBuffer = context.writeBuffer();
        this.extBuffer = context.writeBuffer("extension");
        this.dataExtBuffer = context.writeBuffer("dataExtension");
        this.streamFactory = context.streamFactory();
        this.context = context;
        this.mqttTypeId = context.supplyTypeId(MqttBinding.NAME);
        this.cacheClientId = config.cacheClientId();
        this.cacheDirectory = config.cacheDirectory();
        this.cacheRingCapacity = config.cacheRingAtMostOnceCapacity();
        this.subscribeQueueCapacity = config.cacheSubscribeQueueCapacity();
        this.upstreamRetryDelayMillis = config.cacheUpstreamRetryDelay().toMillis();
        this.upstreamPublishIdleMillis = config.cacheUpstreamPublishIdle().toMillis();
        this.upstreamRetryMaximum = config.cacheUpstreamRetryMaximum();
        this.cacheBacklogCapacity = config.cacheBacklogCapacity();
        this.cacheEdgeCapacity = config.cacheEdgeCapacity();
        this.signaler = context.signaler();
        this.bufferPool = context.bufferPool();
    }

    @Override
    public void attach(
        BindingConfig binding)
    {
        final MqttBindingConfig config = new MqttBindingConfig(binding, context);
        bindings.put(binding.id, config);
        caches.put(binding.id, new CacheBinding(config));
    }

    @Override
    public void detach(
        long bindingId)
    {
        bindings.remove(bindingId);

        final CacheBinding cache = caches.remove(bindingId);
        if (cache != null)
        {
            cache.close();
        }
    }

    private MqttCacheBacklog newBacklog(
        long bindingId)
    {
        return newBacklog(bindingId, "backlog", cacheBacklogCapacity);
    }

    private MqttCacheBacklog newEdge(
        long bindingId)
    {
        return newBacklog(bindingId, "edge", cacheEdgeCapacity);
    }

    private MqttCacheBacklog newBacklog(
        long bindingId,
        String kind,
        int capacity)
    {
        MqttCacheBacklog backlog = null;

        try
        {
            final Path directory = Files.createDirectories(cacheDirectory);
            backlog = new MqttCacheBacklog(directory.resolve(String.format("%016x-%d.%s", bindingId, context.index(), kind)),
                capacity);
        }
        catch (IOException ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }

        return backlog;
    }

    private int resetReasonCode(
        ResetFW reset)
    {
        final OctetsFW extension = reset.extension();
        final ExtensionFW resetEx = extension.get(extensionRO::tryWrap);
        final MqttResetExFW mqttResetEx = resetEx != null && resetEx.typeId() == mqttTypeId
            ? extension.get(mqttResetExRO::tryWrap)
            : null;

        return mqttResetEx != null
            ? mqttResetEx.reasonCode()
            : MqttReasonCodes.IMPLEMENTATION_SPECIFIC_ERROR & 0xff;
    }

    private int frameCapacity(
        Flyweight extension)
    {
        return writeBuffer.capacity() - DataFW.FIELD_OFFSET_PAYLOAD - extension.sizeof();
    }

    private LongConsumer metricWriter(
        Metric.Kind kind,
        String name,
        MqttBindingConfig binding)
    {
        return context.supplyMetricWriter(kind, binding.id, context.supplyTypeId(name), 0, binding.kind);
    }

    private MqttCacheRing newRing(
        long bindingId)
    {
        MqttCacheRing ring = null;

        try
        {
            final Path directory = Files.createDirectories(cacheDirectory);
            ring = new MqttCacheRing(directory.resolve(String.format("%016x-%d.ring", bindingId, context.index())),
                cacheRingCapacity);
        }
        catch (IOException ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }

        return ring;
    }

    @Override
    public MessageConsumer newStream(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length,
        MessageConsumer sender)
    {
        final BeginFW begin = beginRO.wrap(buffer, index, index + length);
        final long originId = begin.originId();
        final long routedId = begin.routedId();
        final long initialId = begin.streamId();
        final long affinity = begin.affinity();
        final long authorization = begin.authorization();

        final MqttBeginExFW beginEx = begin.extension().get(mqttBeginExRO::tryWrap);
        final CacheBinding cache = caches.get(routedId);

        CacheStream stream = null;

        if (beginEx != null && cache != null)
        {
            switch (beginEx.kind())
            {
            case MqttBeginExFW.KIND_SESSION:
                stream = new CacheSessionStream(cache, sender, originId, routedId, initialId, affinity, authorization,
                    beginEx.session());
                break;
            case MqttBeginExFW.KIND_PUBLISH:
                stream = new CachePublishStream(cache, sender, originId, routedId, initialId, affinity, authorization,
                    beginEx.publish(), isPeer(beginEx.publish().clientId()));
                break;
            case MqttBeginExFW.KIND_SUBSCRIBE:
                stream = new CacheSubscribeStream(cache, sender, originId, routedId, initialId, affinity, authorization,
                    beginEx.subscribe(), isPeer(beginEx.subscribe().clientId()));
                break;
            default:
                break;
            }
        }

        return stream != null ? stream::onMessage : null;
    }

    private static boolean isPeer(
        String16FW clientId)
    {
        return clientId.asString().startsWith(PEER_CLIENT_ID_PREFIX);
    }

    private final class CacheBinding
    {
        private final long id;
        private final MqttTopicFilterTrie<Subscription> subscriptions = new MqttTopicFilterTrie<>();
        private final Map<String, Message> retained = new HashMap<>();
        private final Object2IntHashMap<String> sharedCounters = new Object2IntHashMap<>(0);
        private final List<Subscription> matches = new ArrayList<>();
        private final Consumer<Subscription> collectMatch = matches::add;
        private final List<Delivery> routed = new ArrayList<>();
        private final String upstreamClientId = cacheClientId != null ? cacheClientId : "zilla:" + UUID.randomUUID();
        private final MqttCacheRing ring;
        private final MqttCacheBacklog backlog;
        private final MqttCacheBacklog edge;
        private final MqttRetainedStore retainedStore;
        private final Map<String, Long> pendingWills = new HashMap<>();
        private final Map<String, Integer> sessionExpiries = new HashMap<>();
        private final Map<String, CacheSessionStream> sessions = new HashMap<>();
        private final Map<String, CacheSubscribeStream> detached = new HashMap<>();
        private final Map<String, List<Subscription>> groups = new HashMap<>();
        private final Map<String, List<PeerSubscribeStream>> groupFeeds = new HashMap<>();
        private final Map<Long, PeerPublishStream> peerPublishes = new HashMap<>();
        private final Map<String, PeerFilter> peerFilters = new HashMap<>();
        private final Runnable affinityListener = this::reconcileAllPeers;
        private final Set<CacheStream> blocked = new LinkedHashSet<>();
        private final Map<Integer, UpstreamRetry> upstreamRetries = new HashMap<>();
        private int nextRetrySignalId = RETRY_SIGNAL_ID;
        private UpstreamSessionStream upstream;
        private long resumeId = Signaler.NO_CANCEL_ID;
        private final LongConsumer droppedMetric;
        private final LongConsumer expiredMetric;
        private final LongConsumer rejectedMetric;
        private final LongConsumer blockedMetric;
        private final LongConsumer upstreamFailedMetric;
        private final LongConsumer peerPublishOpenedMetric;
        private final LongConsumer peerPublishLostMetric;
        private final LongConsumer publishForwardedMetric;
        private final LongConsumer publishLocalMetric;
        private final LongConsumer publishRejectedMetric;
        private final LongConsumer peerPublishStreamsMetric;
        private final LongConsumer upstreamPublishStreamsMetric;
        private final LongConsumer upstreamInFlightMetric;
        private final LongConsumer upstreamPublishAckLatencyMetric;
        private final LongConsumer backlogUsedBytesMetric;
        private final LongConsumer backlogOldestAgeMetric;
        private final LongConsumer edgeUsedBytesMetric;
        private final LongConsumer upstreamPendingMetric;
        private final LongConsumer edgeOldestAgeMetric;
        private long backlogUsedBytesSampled;
        private long edgeUsedBytesSampled;
        private long edgeOldestAgeSampled;
        private long backlogOldestAgeSampled;
        private long backlogSampleId = Signaler.NO_CANCEL_ID;

        private CacheBinding(
            MqttBindingConfig binding)
        {
            this.id = binding.id;
            this.retainedStore = binding.store != null ? new MqttRetainedStore(binding.store) : null;
            this.droppedMetric = metricWriter(Metric.Kind.COUNTER, DROPPED_AT_MOST_ONCE_METRIC, binding);
            this.expiredMetric = metricWriter(Metric.Kind.COUNTER, EXPIRED_AT_MOST_ONCE_METRIC, binding);
            this.rejectedMetric = metricWriter(Metric.Kind.COUNTER, REJECTED_OVERSIZE_METRIC, binding);
            this.blockedMetric = metricWriter(Metric.Kind.GAUGE, BLOCKED_PUBLISHES_METRIC, binding);
            this.upstreamFailedMetric = metricWriter(Metric.Kind.COUNTER, UPSTREAM_FAILED_METRIC, binding);
            this.peerPublishOpenedMetric = metricWriter(Metric.Kind.COUNTER, PEER_PUBLISH_OPENED_METRIC, binding);
            this.peerPublishLostMetric = metricWriter(Metric.Kind.COUNTER, PEER_PUBLISH_LOST_METRIC, binding);
            this.publishForwardedMetric = metricWriter(Metric.Kind.COUNTER, PUBLISH_FORWARDED_METRIC, binding);
            this.publishLocalMetric = metricWriter(Metric.Kind.COUNTER, PUBLISH_LOCAL_METRIC, binding);
            this.publishRejectedMetric = metricWriter(Metric.Kind.COUNTER, PUBLISH_REJECTED_METRIC, binding);
            this.peerPublishStreamsMetric = metricWriter(Metric.Kind.GAUGE, PEER_PUBLISH_STREAMS_METRIC, binding);
            this.upstreamPublishStreamsMetric = metricWriter(Metric.Kind.GAUGE, UPSTREAM_PUBLISH_STREAMS_METRIC, binding);
            this.upstreamInFlightMetric = metricWriter(Metric.Kind.GAUGE, UPSTREAM_IN_FLIGHT_METRIC, binding);
            this.upstreamPublishAckLatencyMetric = metricWriter(Metric.Kind.HISTOGRAM, UPSTREAM_PUBLISH_ACK_LATENCY_METRIC,
                binding);
            this.backlogUsedBytesMetric = metricWriter(Metric.Kind.GAUGE, BACKLOG_USED_BYTES_METRIC, binding);
            this.backlogOldestAgeMetric = metricWriter(Metric.Kind.GAUGE, BACKLOG_OLDEST_AGE_METRIC, binding);
            this.edgeUsedBytesMetric = metricWriter(Metric.Kind.GAUGE, EDGE_USED_BYTES_METRIC, binding);
            this.upstreamPendingMetric = metricWriter(Metric.Kind.GAUGE, UPSTREAM_PENDING_METRIC, binding);
            this.edgeOldestAgeMetric = metricWriter(Metric.Kind.GAUGE, EDGE_OLDEST_AGE_METRIC, binding);
            this.ring = newRing(id);
            this.backlog = newBacklog(id);
            this.backlog.onReleased(this::scheduleResume);
            this.edge = newEdge(id);
            this.edge.onReleased(this::scheduleResume);
            context.addAffinityListener(affinityListener);
            scheduleBacklogSample();
        }

        private MqttBindingConfig config()
        {
            return bindings.get(id);
        }

        private MqttCacheRegion region(
            int qos,
            boolean forwarded)
        {
            return forwarded ? edge : qos == MqttQoS.AT_MOST_ONCE.value() ? ring : backlog;
        }

        private boolean forwards(
            String topic)
        {
            return context.resolveAffinityId(topic.hashCode()) != context.affinity();
        }

        private void scheduleBacklogSample()
        {
            backlogSampleId = signaler.signalAt(System.currentTimeMillis() + BACKLOG_SAMPLE_PERIOD_MILLIS,
                BACKLOG_SAMPLE_SIGNAL_ID, id ->
                {
                    sampleBacklog();
                    scheduleBacklogSample();
                });
        }

        private void sampleBacklog()
        {
            final long usedBytes = backlog.usedBytes();
            final long oldestAge = backlog.oldestAgeNanos();

            backlogUsedBytesMetric.accept(usedBytes - backlogUsedBytesSampled);
            backlogOldestAgeMetric.accept(oldestAge - backlogOldestAgeSampled);
            backlogUsedBytesSampled = usedBytes;
            backlogOldestAgeSampled = oldestAge;

            final long edgeUsedBytes = edge.usedBytes();
            final long edgeOldestAge = edge.oldestAgeNanos();

            edgeUsedBytesMetric.accept(edgeUsedBytes - edgeUsedBytesSampled);
            edgeOldestAgeMetric.accept(edgeOldestAge - edgeOldestAgeSampled);
            edgeUsedBytesSampled = edgeUsedBytes;
            edgeOldestAgeSampled = edgeOldestAge;
        }

        private void block(
            CacheStream stream)
        {
            sampleBacklog();

            if (blocked.add(stream))
            {
                blockedMetric.accept(1L);
            }
        }

        private void unblock(
            CacheStream stream)
        {
            if (blocked.remove(stream))
            {
                blockedMetric.accept(-1L);
            }
        }

        private void scheduleResume()
        {
            if (!blocked.isEmpty() && resumeId == Signaler.NO_CANCEL_ID)
            {
                resumeId = signaler.signalAt(System.currentTimeMillis(), RESUME_SIGNAL_ID, id ->
                {
                    resumeId = Signaler.NO_CANCEL_ID;
                    new ArrayList<>(blocked).stream().filter(CacheStream::admitsFirst).forEach(CacheStream::onResume);
                    new ArrayList<>(blocked).stream().filter(stream -> !stream.admitsFirst()).forEach(CacheStream::onResume);
                });
            }
        }

        private boolean sync()
        {
            final MqttBindingConfig config = config();
            return config != null && config.cache != null && config.cache.publish == MqttCachePublish.SYNC;
        }

        private void route(
            Message message)
        {
            matches.clear();
            subscriptions.match(message.topic, collectMatch);

            final int publishQos = message.qos;
            final int count = matches.size();

            for (int index = 0; index < count; index++)
            {
                final Subscription subscription = matches.get(index);
                if (subscription.shareName == null && subscription.accepts(publishQos))
                {
                    routeTo(subscription, message);
                }
            }

            for (int index = 0; index < count; index++)
            {
                final Subscription subscription = matches.get(index);
                if (subscription.shareName != null && subscription.accepts(publishQos) &&
                    firstAcceptedInGroup(index, publishQos))
                {
                    routeTo(selectMember(index, publishQos), message);
                }
            }

            matches.clear();

            final int routedCount = routed.size();
            for (int index = 0; index < routedCount; index++)
            {
                routed.get(index).matched.get(0).stream.routing = null;
            }

            for (int index = 0; index < routedCount; index++)
            {
                final Delivery delivery = routed.get(index);
                delivery.matched.get(0).stream.enqueue(delivery);
            }

            routed.clear();
        }

        private void routeTo(
            Subscription subscription,
            Message message)
        {
            final CacheSubscribeStream stream = subscription.stream;
            Delivery delivery = stream.routing;
            if (delivery == null)
            {
                delivery = new Delivery(message);
                stream.routing = delivery;
                routed.add(delivery);
            }
            delivery.add(subscription, false);
        }

        private boolean firstAcceptedInGroup(
            int index,
            int publishQos)
        {
            final String groupKey = matches.get(index).groupKey;
            boolean first = true;
            for (int earlier = 0; first && earlier < index; earlier++)
            {
                final Subscription other = matches.get(earlier);
                first = !groupKey.equals(other.groupKey) || !other.accepts(publishQos);
            }
            return first;
        }

        private Subscription selectMember(
            int index,
            int publishQos)
        {
            final String groupKey = matches.get(index).groupKey;
            final int count = matches.size();

            int members = 0;
            for (int other = index; other < count; other++)
            {
                final Subscription candidate = matches.get(other);
                if (groupKey.equals(candidate.groupKey) && candidate.accepts(publishQos))
                {
                    members++;
                }
            }

            final int counter = sharedCounters.getValue(groupKey);
            sharedCounters.put(groupKey, counter + 1);

            int selected = counter % members;
            Subscription member = null;
            for (int other = index; member == null; other++)
            {
                final Subscription candidate = matches.get(other);
                if (groupKey.equals(candidate.groupKey) && candidate.accepts(publishQos) && selected-- == 0)
                {
                    member = candidate;
                }
            }
            return member;
        }

        private void scheduleWill(
            String clientId,
            Message message,
            long delaySeconds)
        {
            cancelWill(clientId);

            final long cancelId = signaler.signalAt(System.currentTimeMillis() + delaySeconds * 1000L, WILL_SIGNAL_ID, id ->
            {
                pendingWills.remove(clientId);
                publish(message, reasonCode ->
                {
                });
            });
            pendingWills.put(clientId, cancelId);
        }

        private void discardDetached(
            String clientId)
        {
            final CacheSubscribeStream previous = detached.remove(clientId);
            if (previous != null)
            {
                previous.unsubscribe();
            }
        }

        private void cancelWill(
            String clientId)
        {
            final Long cancelId = pendingWills.remove(clientId);
            if (cancelId != null)
            {
                signaler.cancel(cancelId);
            }
        }

        private void retain(
            Message message,
            boolean durable,
            Runnable delivered,
            Runnable failed)
        {
            if ((message.flags & RETAIN_FLAG) == 0)
            {
                routeAndDeliver(message, delivered);
            }
            else if (message.payloadLength == 0)
            {
                if (retainedStore != null && durable)
                {
                    retainedStore.clear(message.topic, () -> onRetainCleared(message, delivered));
                }
                else
                {
                    if (retainedStore != null)
                    {
                        retainedStore.clear(message.topic, NOOP);
                    }
                    onRetainCleared(message, delivered);
                }
            }
            else
            {
                final Message heap = message.heap();

                if (retainedStore != null)
                {
                    final int expiry = heap.publish().expiryInterval();
                    final byte[] body = new byte[heap.extensionLength + heap.payloadLength];
                    heap.buffer.getBytes(0, body, 0, body.length);
                    final Duration ttl = expiry > 0 ? Duration.ofSeconds(expiry) : null;

                    if (durable)
                    {
                        retainedStore.write(heap.topic, heap.flags, heap.extensionLength, body, ttl,
                            () -> onRetainWritten(heap, message, delivered), failed);
                    }
                    else
                    {
                        retainedStore.write(heap.topic, heap.flags, heap.extensionLength, body, ttl, NOOP, NOOP);
                        onRetainWritten(heap, message, delivered);
                    }
                }
                else
                {
                    onRetainWritten(heap, message, delivered);
                }
            }
        }

        private void onRetainCleared(
            Message message,
            Runnable delivered)
        {
            retained.remove(message.topic);
            routeAndDeliver(message, delivered);
        }

        private void onRetainWritten(
            Message heap,
            Message message,
            Runnable delivered)
        {
            retained.put(heap.topic, heap);
            routeAndDeliver(message, delivered);
        }

        private void routeAndDeliver(
            Message message,
            Runnable delivered)
        {
            route(message);
            delivered.run();
        }

        private void publish(
            Message message,
            IntConsumer acknowledged)
        {
            final long owner = context.resolveAffinityId(message.topic.hashCode());

            if (owner == context.affinity())
            {
                publishLocalMetric.accept(1L);
                publishAtOwner(message, acknowledged);
            }
            else
            {
                publishForwardedMetric.accept(1L);
                forward(owner, message, acknowledged);
            }
        }

        private void publishAtOwner(
            Message message,
            IntConsumer acknowledged)
        {
            if (sync())
            {
                publishUpstream(message, reasonCode ->
                {
                    if (reasonCode == REASON_SUCCESS)
                    {
                        deliver(message, true,
                            () -> acknowledged.accept(REASON_SUCCESS),
                            () -> acknowledged.accept(REASON_UNSPECIFIED_ERROR));
                    }
                    else
                    {
                        acknowledged.accept(reasonCode);
                    }
                });
            }
            else
            {
                deliver(message, false, NOOP, NOOP);
                publishUpstream(message, null);
                acknowledged.accept(REASON_SUCCESS);
            }
        }

        private void deliver(
            Message message,
            boolean durable,
            Runnable delivered,
            Runnable failed)
        {
            if (message.valid())
            {
                retain(message, durable, delivered, failed);
            }
            else
            {
                delivered.run();
            }
        }

        private void forward(
            long owner,
            Message message,
            IntConsumer acknowledged)
        {
            peerPublishes.computeIfAbsent(owner, k ->
            {
                final PeerPublishStream stream = new PeerPublishStream(this, owner);
                stream.doInitialBegin();
                peerPublishOpenedMetric.accept(1L);
                peerPublishStreamsMetric.accept(1L);
                return stream;
            }).enqueue(message, acknowledged);
        }

        private int heldFramePadding()
        {
            return HeldFrames.HEADER_LENGTH + HELD_FRAME_EXTENSION_ALLOWANCE;
        }

        private int publishWindow()
        {
            return Math.max(2 * heldFramePadding(), bufferPool.slotCapacity());
        }

        private int peerWindow()
        {
            final int peers = Math.max(1, context.resolveAffinityIds(AffinityScope.DEFAULT).length - 1);

            return Math.max(2 * heldFramePadding(), Math.min(backlog.capacity() / peers, bufferPool.slotCapacity()));
        }

        private void register(
            Subscription subscription,
            boolean peer)
        {
            final boolean shared = subscription.shareName != null;
            final boolean wildcard = isWildcard(subscription.pattern);
            final long owner = context.resolveAffinityId(subscription.pattern.hashCode());
            final boolean local = peer || shared || wildcard || owner == context.affinity();

            if (local)
            {
                subscriptions.add(subscription.pattern, subscription);
            }

            if (shared)
            {
                final String key = subscription.groupKey;
                groups.computeIfAbsent(key, k -> new ArrayList<>()).add(subscription);
                groupFeeds.computeIfAbsent(key, k -> openPeers(subscription.pattern, subscription.flags, null, key));
            }
            else if (!peer && (wildcard || owner != context.affinity()))
            {
                final PeerFilter filter = peerFilters.computeIfAbsent(subscription.pattern,
                    pattern -> openPeerFilter(pattern, wildcard, owner));
                subscription.peerFilter = filter;
                filter.join(subscription);
            }
        }

        private PeerFilter openPeerFilter(
            String pattern,
            boolean wildcard,
            long owner)
        {
            final PeerFilter filter = new PeerFilter(pattern);

            if (wildcard)
            {
                filter.streams.addAll(openPeers(pattern, SEND_RETAINED_FLAG, filter, null));
            }
            else
            {
                final PeerSubscribeStream stream = new PeerSubscribeStream(this, owner, pattern, SEND_RETAINED_FLAG,
                    filter, null);
                stream.doInitialBegin();
                filter.streams.add(stream);
            }

            return filter;
        }

        private void unregister(
            Subscription subscription)
        {
            subscriptions.remove(subscription.pattern, subscription);

            final PeerFilter filter = subscription.peerFilter;
            if (filter != null)
            {
                subscription.peerFilter = null;

                if (filter.leave(subscription))
                {
                    peerFilters.remove(filter.pattern);
                    filter.streams.forEach(PeerSubscribeStream::doInitialEnd);
                }
            }

            if (subscription.shareName != null)
            {
                final String key = subscription.groupKey;
                final List<Subscription> members = groups.get(key);
                if (members != null)
                {
                    members.remove(subscription);
                    if (members.isEmpty())
                    {
                        groups.remove(key);
                        final List<PeerSubscribeStream> feeds = groupFeeds.remove(key);
                        if (feeds != null)
                        {
                            feeds.forEach(PeerSubscribeStream::doInitialEnd);
                        }
                    }
                }
            }
        }

        private List<PeerSubscribeStream> openPeers(
            String pattern,
            int flags,
            PeerFilter filter,
            String groupKey)
        {
            final List<PeerSubscribeStream> peers = new ArrayList<>();

            reconcilePeers(peers, pattern, flags, filter, groupKey);

            return peers;
        }

        private void reconcilePeers(
            List<PeerSubscribeStream> peers,
            String pattern,
            int flags,
            PeerFilter filter,
            String groupKey)
        {
            MqttPeerReconciler.reconcile(peers, peer -> peer.owner, peerOwners(),
                owner ->
                {
                    final PeerSubscribeStream stream = new PeerSubscribeStream(this, owner, pattern, flags, filter,
                        groupKey);
                    stream.doInitialBegin();
                    return stream;
                },
                PeerSubscribeStream::doInitialEnd);
        }

        private long[] peerOwners()
        {
            final long self = context.affinity();

            return Arrays.stream(context.resolveAffinityIds(AffinityScope.DEFAULT))
                .filter(owner -> owner != self)
                .toArray();
        }

        private void reconcileAllPeers()
        {
            peerFilters.values().stream()
                .filter(filter -> isWildcard(filter.pattern))
                .forEach(filter -> reconcilePeers(filter.streams, filter.pattern, SEND_RETAINED_FLAG, filter, null));

            groupFeeds.forEach((key, feeds) ->
            {
                final List<Subscription> members = groups.get(key);
                if (members != null && !members.isEmpty())
                {
                    final Subscription member = members.get(0);
                    reconcilePeers(feeds, member.pattern, member.flags, null, key);
                }
            });
        }

        private void retryUpstream(
            List<Outbound> outbounds)
        {
            retry(outbounds, outbound -> publishUpstream(outbound.message, outbound.acknowledged));
        }

        private void retry(
            List<Outbound> outbounds,
            Consumer<Outbound> resend)
        {
            int attempts = 0;
            for (Outbound outbound : outbounds)
            {
                attempts = Math.max(attempts, ++outbound.message.upstreamAttempts);
            }

            final int signalId = nextRetrySignalId++;
            final long delay = upstreamRetryDelayMillis << (attempts - 1);
            final long cancelId = signaler.signalAt(System.currentTimeMillis() + delay, signalId, id ->
            {
                final UpstreamRetry retry = upstreamRetries.remove(id);
                retry.outbounds.forEach(outbound ->
                {
                    resend.accept(outbound);
                    outbound.discard();
                });
            });
            upstreamRetries.put(signalId, new UpstreamRetry(cancelId, outbounds));
        }

        private void close()
        {
            context.removeAffinityListener(affinityListener);
            signaler.cancel(backlogSampleId);
            if (resumeId != Signaler.NO_CANCEL_ID)
            {
                signaler.cancel(resumeId);
            }
            upstreamRetries.values().forEach(retry ->
            {
                signaler.cancel(retry.cancelId);
                retry.outbounds.forEach(outbound -> outbound.reject(REASON_UNSPECIFIED_ERROR));
            });
            upstreamRetries.clear();
            ring.close();
            backlog.close();
            edge.close();
        }

        private void routeGroup(
            String groupKey,
            Message message)
        {
            final List<Subscription> members = groups.get(groupKey);
            if (members != null && !members.isEmpty())
            {
                final int counter = sharedCounters.getValue(groupKey);
                sharedCounters.put(groupKey, counter + 1);
                final Subscription member = members.get(counter % members.size());
                final Delivery delivery = new Delivery(message);
                delivery.add(member, false);
                member.stream.enqueue(delivery);
            }
        }

        private void publishUpstream(
            Message message,
            IntConsumer acknowledged)
        {
            if (upstream == null || upstream.closed())
            {
                upstream = new UpstreamSessionStream(this);
                upstream.doInitialBegin();
            }

            upstream.publish(message, acknowledged);
        }
    }

    private static int publishSlot(
        int qos,
        int retain)
    {
        return qos * 2 + (retain != 0 ? 1 : 0);
    }

    private static boolean isWildcard(
        String pattern)
    {
        return pattern.indexOf('+') >= 0 || pattern.indexOf('#') >= 0;
    }

    private final class Subscription
    {
        private final CacheSubscribeStream stream;
        private final String pattern;
        private final String shareName;
        private final int subscriptionId;
        private final int qos;
        private final int flags;
        private final String groupKey;
        private PeerFilter peerFilter;

        private Subscription(
            CacheSubscribeStream stream,
            String pattern,
            String shareName,
            int subscriptionId,
            int qos,
            int flags)
        {
            this.stream = stream;
            this.pattern = pattern;
            this.shareName = shareName;
            this.subscriptionId = subscriptionId;
            this.qos = qos;
            this.flags = flags;
            this.groupKey = shareName != null ? shareName + "/" + pattern : null;
        }

        private boolean accepts(
            int publishQos)
        {
            return stream.peer || MqttQosPartition.accepts(stream.qos, qos, publishQos);
        }
    }

    private final class PeerFilter
    {
        private final String pattern;
        private final List<PeerSubscribeStream> streams = new ArrayList<>();
        private final List<Subscription> targets = new ArrayList<>();
        private final MqttRetainedReplica<Message> retained = new MqttRetainedReplica<>();

        private PeerFilter(
            String pattern)
        {
            this.pattern = pattern;
        }

        private void join(
            Subscription target)
        {
            targets.add(target);

            if ((target.flags & SEND_RETAINED_FLAG) != 0)
            {
                retained.forEachMatching(pattern, message ->
                {
                    if (target.accepts(message.publish().qos()) && !message.expired())
                    {
                        final Delivery delivery = new Delivery(message);
                        delivery.add(target, true);
                        target.stream.enqueue(delivery);
                    }
                });
            }
        }

        private boolean leave(
            Subscription target)
        {
            targets.remove(target);

            return targets.isEmpty();
        }

        private void deliver(
            Message message,
            boolean replay)
        {
            if (replay || (message.flags & RETAIN_FLAG) != 0)
            {
                if (message.payloadLength == 0)
                {
                    retained.clear(message.topic);
                }
                else
                {
                    retained.retain(message.topic, message.heap());
                }
            }

            final int publishQos = message.publish().qos();

            if (targets.size() == 1)
            {
                final Subscription target = targets.get(0);

                if (target.accepts(publishQos) && (!replay || (target.flags & SEND_RETAINED_FLAG) != 0))
                {
                    final Delivery delivery = new Delivery(message);
                    delivery.add(target, replay);
                    target.stream.enqueue(delivery);
                }
            }
            else
            {
                final Map<CacheSubscribeStream, Delivery> deliveries = new IdentityHashMap<>();

                for (Subscription target : targets)
                {
                    if (target.accepts(publishQos) && (!replay || (target.flags & SEND_RETAINED_FLAG) != 0))
                    {
                        deliveries.computeIfAbsent(target.stream, stream -> new Delivery(message)).add(target, replay);
                    }
                }

                deliveries.forEach((stream, delivery) -> stream.enqueue(delivery));
            }
        }
    }

    @FunctionalInterface
    private interface Acknowledger
    {
        void acknowledge(
            Message message,
            int reasonCode);
    }

    private final class Message implements IntConsumer
    {
        private final String topic;
        private final String16FW topicFW;
        private final int flags;
        private final DirectBufferEx buffer;
        private final int offset;
        private final int extensionLength;
        private final int payloadLength;
        private final MqttCacheRegion region;
        private final long sequence;
        private final long retainedAt;
        private final int qos;
        private int upstreamAttempts;
        private Acknowledger acknowledger;
        private long acknowledgeTraceId;
        private int acknowledgePacketId;
        private long acknowledgeEndSeq;

        private Message(
            String topic,
            String16FW topicFW,
            int flags,
            DirectBufferEx buffer,
            int offset,
            int extensionLength,
            int payloadLength,
            MqttCacheRegion region,
            long sequence,
            long retainedAt)
        {
            this.topic = topic;
            this.topicFW = topicFW;
            this.flags = flags;
            this.buffer = buffer;
            this.offset = offset;
            this.extensionLength = extensionLength;
            this.payloadLength = payloadLength;
            this.region = region;
            this.sequence = sequence;
            this.retainedAt = retainedAt;
            this.qos = extensionLength > 0 ? publish().qos() : 0;
        }

        private int payloadOffset()
        {
            return offset + extensionLength;
        }

        private boolean valid()
        {
            return region == null || region.valid(sequence);
        }

        private void retain()
        {
            if (region != null)
            {
                region.retain(sequence);
            }
        }

        private void release()
        {
            if (region != null)
            {
                region.release(sequence);
            }
        }

        private void acknowledgeWith(
            Acknowledger acknowledger,
            long traceId,
            int packetId,
            long endSeq)
        {
            this.acknowledger = acknowledger;
            this.acknowledgeTraceId = traceId;
            this.acknowledgePacketId = packetId;
            this.acknowledgeEndSeq = endSeq;
        }

        @Override
        public void accept(
            int reasonCode)
        {
            acknowledger.acknowledge(this, reasonCode);
        }

        private MqttPublishDataExFW publish()
        {
            return messageExRO.wrap(buffer, offset, offset + extensionLength).publish();
        }

        private Message heap()
        {
            final byte[] bytes = new byte[extensionLength + payloadLength];
            buffer.getBytes(offset, bytes, 0, bytes.length);
            return new Message(topic, topicFW, flags, new UnsafeBufferEx(bytes), 0, extensionLength, payloadLength, null, 0L,
                System.currentTimeMillis());
        }

        private int remainingExpiry()
        {
            final int expiry = publish().expiryInterval();

            return expiry > 0 && retainedAt != 0L
                ? Math.max(0, expiry - (int) ((System.currentTimeMillis() - retainedAt) / 1000L))
                : expiry;
        }

        private boolean expired()
        {
            return publish().expiryInterval() > 0 && retainedAt != 0L && remainingExpiry() == 0;
        }
    }

    private static String16FW encodeTopic(
        String topic)
    {
        final byte[] bytes = topic.getBytes(StandardCharsets.UTF_8);
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[Short.BYTES + bytes.length]);
        return new String16FW.Builder().wrap(buffer, 0, buffer.capacity()).set(topic, StandardCharsets.UTF_8).build();
    }

    private Message heapMessage(
        String topic,
        int flags,
        byte[] extension,
        byte[] payload)
    {
        final byte[] bytes = new byte[extension.length + payload.length];
        System.arraycopy(extension, 0, bytes, 0, extension.length);
        System.arraycopy(payload, 0, bytes, extension.length, payload.length);
        return new Message(topic, encodeTopic(topic), flags, new UnsafeBufferEx(bytes), 0,
            extension.length, payload.length, null, 0L, 0L);
    }

    private final class Delivery
    {
        private final Message message;
        private final List<Subscription> matched = new ArrayList<>();
        private boolean replay;
        private int offset;
        private int packetId = NO_PACKET_ID;

        private Delivery(
            Message message)
        {
            this.message = message;
        }

        private void add(
            Subscription subscription,
            boolean replay)
        {
            this.matched.add(subscription);
            this.replay |= replay;
        }
    }

    private abstract class CacheStream
    {
        protected MessageConsumer sender;
        protected long originId;
        protected long routedId;
        protected long initialId;
        protected long replyId;
        protected long affinity;
        protected final long authorization;

        protected int state;
        protected long initialSeq;
        protected long initialAck;
        protected int initialMax;
        protected long replySeq;
        protected long replyAck;
        protected int replyMax;
        protected int replyPad;
        protected long replyBud;
        protected int initialPadding;

        private CacheStream(
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long affinity,
            long authorization)
        {
            this.sender = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = initialId != 0L ? context.supplyReplyId(initialId) : 0L;
            this.affinity = affinity;
            this.authorization = authorization;
        }

        protected void onMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                onBegin(beginRO.wrap(buffer, index, index + length));
                break;
            case DataFW.TYPE_ID:
                onData(dataRO.wrap(buffer, index, index + length));
                break;
            case EndFW.TYPE_ID:
                onEnd(endRO.wrap(buffer, index, index + length));
                break;
            case AbortFW.TYPE_ID:
                onAbort(abortRO.wrap(buffer, index, index + length));
                break;
            case FlushFW.TYPE_ID:
                onFlush(flushRO.wrap(buffer, index, index + length));
                break;
            case ResetFW.TYPE_ID:
                onReset(resetRO.wrap(buffer, index, index + length));
                break;
            case WindowFW.TYPE_ID:
                onWindow(windowRO.wrap(buffer, index, index + length));
                break;
            default:
                break;
            }
        }

        protected void onBegin(
            BeginFW begin)
        {
        }

        protected void onData(
            DataFW data)
        {
        }

        protected void onEnd(
            EndFW end)
        {
        }

        protected void onAbort(
            AbortFW abort)
        {
        }

        protected void onFlush(
            FlushFW flush)
        {
        }

        protected void onReset(
            ResetFW reset)
        {
        }

        protected void onWindow(
            WindowFW window)
        {
        }

        protected void onResume()
        {
        }

        protected boolean admitsFirst()
        {
            return false;
        }

        protected final void doReplyBegin(
            long traceId,
            Flyweight extension)
        {
            state = StreamState.openingReply(state);
            doBegin(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization, affinity,
                extension);
        }

        protected final void doReplyData(
            long traceId,
            int flags,
            int reserved,
            DirectBufferEx buffer,
            int offset,
            int length,
            Flyweight extension)
        {
            doData(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization, replyBud,
                flags, reserved, buffer, offset, length, extension);
            replySeq += reserved;
        }

        protected final void doReplyFlush(
            long traceId,
            Flyweight extension)
        {
            doFlush(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization, replyBud,
                extension);
        }

        protected final void doReplyEnd(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                doEnd(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization);
            }
        }

        protected final void doReplyAbort(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                doAbort(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization);
            }
        }

        protected final void doInitialWindow(
            long traceId)
        {
            doWindow(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, 0L, initialPadding);
        }

        protected final void doInitialReset(
            long traceId)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                doReset(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, authorization);
            }
        }

        protected final void doInitialReset(
            long traceId,
            int reasonCode)
        {
            if (!StreamState.initialClosed(state))
            {
                final MqttResetExFW resetEx = mqttResetExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(mqttTypeId)
                    .reasonCode(reasonCode)
                    .build();

                state = StreamState.closeInitial(state);
                doReset(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId,
                    authorization, resetEx);
            }
        }

        protected final int replyAvailable()
        {
            return (int) (replyMax - (replySeq - replyAck));
        }

        protected final void acceptBegin(
            BeginFW begin,
            long traceId)
        {
            acceptBegin(begin, traceId, INITIAL_MAX);
        }

        protected final void acceptBegin(
            BeginFW begin,
            long traceId,
            int max)
        {
            state = StreamState.openingInitial(state);
            state = StreamState.openInitial(state);
            initialMax = max;
            doInitialWindow(traceId);
        }

        protected final void acceptWindow(
            WindowFW window)
        {
            replyAck = Math.max(replyAck, window.acknowledge());
            replyMax = window.maximum();
            replyPad = window.padding();
            replyBud = window.budgetId();
            state = StreamState.openReply(state);
        }
    }


    private final class CacheSessionStream extends CacheStream
    {
        private final CacheBinding cache;
        private final String clientId;
        private final int flags;
        private final int expiry;
        private final IntHashSet unreleased = new IntHashSet();

        private Message will;
        private long willDelay;
        private byte[] fragment;
        private int fragmentOffset;
        private boolean willKind;

        private CacheSessionStream(
            CacheBinding cache,
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long affinity,
            long authorization,
            MqttSessionBeginExFW session)
        {
            super(sender, originId, routedId, initialId, affinity, authorization);
            this.cache = cache;
            this.clientId = session.clientId().asString();
            this.flags = session.flags();
            this.expiry = session.expiry();

            final OctetsFW inbound = session.inbound();
            if (inbound != null && (flags & CLEAN_START_FLAG) == 0)
            {
                restoreUnreleased(inbound);
            }
        }

        @Override
        protected void onBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();

            acceptBegin(begin, traceId);
            cache.sessions.put(clientId, this);
            cache.cancelWill(clientId);

            if ((flags & CLEAN_START_FLAG) != 0)
            {
                cache.discardDetached(clientId);
            }

            if (expiry != 0)
            {
                cache.sessionExpiries.put(clientId, expiry);
            }
            else
            {
                cache.sessionExpiries.remove(clientId);
            }

            final MqttBeginExFW beginEx = mqttBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(mqttTypeId)
                .session(this::sessionBeginEx)
                .build();

            doReplyBegin(traceId, beginEx);
        }

        private void sessionBeginEx(
            MqttSessionBeginExFW.Builder session)
        {
            session
                .flags(flags)
                .expiry(expiry)
                .subscribeQosMax(SUBSCRIBE_QOS_MAX)
                .publishQosMax(PUBLISH_QOS_MAX)
                .packetSizeMax(PACKET_SIZE_MAX)
                .capabilities(CAPABILITIES)
                .clientId(clientId);

            unreleased.forEachInt(packetId -> session.appendPacketIds((short) packetId));
        }

        private void restoreUnreleased(
            OctetsFW inbound)
        {
            final byte[] bytes = new byte[inbound.sizeof()];
            inbound.buffer().getBytes(inbound.offset(), bytes);
            final String text = new String(bytes, StandardCharsets.US_ASCII);

            if (text.startsWith(UNRELEASED_FORMAT))
            {
                for (String id : text.substring(UNRELEASED_FORMAT.length()).split(","))
                {
                    if (!id.isEmpty())
                    {
                        unreleased.add(Integer.parseInt(id));
                    }
                }
            }
        }

        private void trackUnreleased(
            long traceId,
            int packetId)
        {
            if (unreleased.add(packetId))
            {
                doStoreUnreleased(traceId);
            }
        }

        private void releaseUnreleased(
            long traceId,
            int packetId)
        {
            if (unreleased.remove(packetId))
            {
                doStoreUnreleased(traceId);
            }
        }

        private void doStoreUnreleased(
            long traceId)
        {
            if (expiry != 0)
            {
                final StringBuilder text = new StringBuilder(UNRELEASED_FORMAT);
                unreleased.forEach(packetId -> text.append(text.length() > UNRELEASED_FORMAT.length() ? "," : "")
                    .append(packetId));
                final byte[] bytes = text.toString().getBytes(StandardCharsets.US_ASCII);

                final MqttFlushExFW ex = mqttFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(mqttTypeId)
                    .session(s -> s.inbound(i -> i.set(bytes)))
                    .build();
                doReplyFlush(traceId, ex);
            }
        }

        private void detach()
        {
            cache.sessions.remove(clientId, this);
        }

        @Override
        protected void onWindow(
            WindowFW window)
        {
            final boolean opening = !StreamState.replyOpened(state);

            acceptWindow(window);

            if (opening && (flags & WILL_FLAG) == 0)
            {
                doReplyData(window.traceId(), FLAG_INIT | FLAG_FIN, 0, emptyRO.buffer(), 0, 0, emptyRO);
            }
        }

        @Override
        protected void onData(
            DataFW data)
        {
            final long traceId = data.traceId();
            final int flags = data.flags();
            final OctetsFW payload = data.payload();

            initialSeq = data.sequence() + data.reserved();

            final MqttDataExFW dataEx = (flags & FLAG_INIT) != 0 ? data.extension().get(mqttDataExRO::tryWrap) : null;
            if (dataEx != null)
            {
                willKind = dataEx.session().kind().get() == MqttSessionDataKind.WILL;
                fragment = new byte[0];
                fragmentOffset = 0;
            }

            if (willKind)
            {
                appendWill(payload);

                final Message message = willMessage(fragment, fragmentOffset);
                if (message != null)
                {
                    this.will = message;
                    fragment = null;
                    doReplyData(traceId, FLAG_INIT | FLAG_FIN, 0, emptyRO.buffer(), 0, 0, emptyRO);
                }
            }
            else
            {
                doReplyData(traceId, flags, payload.sizeof() + replyPad, payload.buffer(), payload.offset(),
                    payload.sizeof(), emptyRO);
            }

            initialAck = initialSeq;
            doInitialWindow(traceId);
        }

        private void appendWill(
            OctetsFW payload)
        {
            if (fragment != null && payload.sizeof() > 0)
            {
                if (fragmentOffset + payload.sizeof() > fragment.length)
                {
                    fragment = Arrays.copyOf(fragment, Math.max(fragmentOffset + payload.sizeof(), fragment.length * 2));
                }
                payload.buffer().getBytes(payload.offset(), fragment, fragmentOffset, payload.sizeof());
                fragmentOffset += payload.sizeof();
            }
        }

        @Override
        protected void onFlush(
            FlushFW flush)
        {
            final MqttFlushExFW flushEx = flush.extension().get(mqttFlushExRO::tryWrap);
            if (flushEx != null && flushEx.kind() == MqttFlushExFW.KIND_SESSION)
            {
                final int packetId = flushEx.session().packetId();
                releaseUnreleased(flush.traceId(), packetId);
                final MqttFlushExFW ex = mqttFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(mqttTypeId)
                    .session(s -> s.packetId(packetId))
                    .build();
                doReplyFlush(flush.traceId(), ex);
            }
        }

        @Override
        protected void onEnd(
            EndFW end)
        {
            will = null;
            detach();
            doReplyEnd(end.traceId());
        }

        @Override
        protected void onAbort(
            AbortFW abort)
        {
            final Message message = will;
            will = null;
            detach();

            if (message != null && willDelay > 0)
            {
                cache.scheduleWill(clientId, message, willDelay);
            }
            else if (message != null)
            {
                cache.publish(message, reasonCode ->
                {
                });
            }

            doReplyAbort(abort.traceId());
        }

        @Override
        protected void onReset(
            ResetFW reset)
        {
            will = null;
            detach();
            doInitialReset(reset.traceId());
        }

        private Message willMessage(
            byte[] bytes,
            int length)
        {
            Message message = null;

            final UnsafeBufferEx buffer = new UnsafeBufferEx(bytes);
            final MqttWillMessageFW willRO = new MqttWillMessageFW().tryWrap(buffer, 0, length);

            if (willRO != null && length >= willRO.limit() + willRO.payloadSize())
            {
                message = willMessage(willRO, buffer);
            }

            return message;
        }

        private Message willMessage(
            MqttWillMessageFW willRO,
            UnsafeBufferEx buffer)
        {
            this.willDelay = willRO.delay();
            final int payloadSize = willRO.payloadSize();
            final byte[] payload = new byte[payloadSize];
            buffer.getBytes(willRO.limit(), payload, 0, payloadSize);

            final MqttDataExFW ex = mqttDataExRW.wrap(dataExtBuffer, 0, dataExtBuffer.capacity())
                .typeId(mqttTypeId)
                .publish(p -> p
                    .qos(willRO.qos())
                    .flags(willRO.flags())
                    .expiryInterval(willRO.expiryInterval())
                    .contentType(willRO.contentType())
                    .format(f -> f.set(willRO.format().get()))
                    .responseTopic(willRO.responseTopic())
                    .correlation(c -> c.bytes(willRO.correlation().bytes()))
                    .properties(ps -> willRO.properties().forEach(
                        w -> ps.item(i -> i.key(w.key()).value(w.value())))))
                .build();

            return heapMessage(willRO.topic().asString(), willRO.flags(), copy(ex), payload);
        }
    }

    private final class CachePublishStream extends CacheStream
    {
        private final CacheBinding cache;
        private final String clientId;
        private final String topic;
        private final String16FW topicFW;
        private final Acknowledger flushAcknowledger = this::acknowledgeByFlush;
        private final Acknowledger windowAcknowledger = this::acknowledgeByWindow;

        private final boolean peer;
        private int assemblyUnreleasedPacketId;
        private int assemblyPacketId;
        private String assemblyTopic;
        private String16FW assemblyTopicFW;
        private boolean assembling;
        private MqttCacheRegion assemblyRegion;
        private long assemblySequence;
        private int assemblyOffset;
        private int assemblyExtensionLength;
        private int assemblyPayloadLength;
        private int assemblyFlags;
        private final HeldFrames held = new HeldFrames();

        private CachePublishStream(
            CacheBinding cache,
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long affinity,
            long authorization,
            MqttPublishBeginExFW publish,
            boolean peer)
        {
            super(sender, originId, routedId, initialId, affinity, authorization);
            this.cache = cache;
            this.peer = peer;
            this.clientId = publish.clientId().asString();
            this.topic = publish.topic().asString();
            this.topicFW = encodeTopic(topic);
        }

        @Override
        protected void onBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();

            initialPadding = cache.heldFramePadding();

            acceptBegin(begin, traceId, peer ? cache.peerWindow() : cache.publishWindow());
            doReplyBegin(traceId, emptyRO);
        }

        @Override
        protected void onWindow(
            WindowFW window)
        {
            acceptWindow(window);
        }

        @Override
        protected void onData(
            DataFW data)
        {
            final OctetsFW extension = data.extension();
            final OctetsFW payload = data.payload();

            initialSeq = data.sequence() + data.reserved();

            if (!held.isEmpty() ||
                !process(data.traceId(), data.flags(), initialSeq, extension.buffer(), extension.offset(), extension.sizeof(),
                    payload.buffer(), payload.offset(), payload.sizeof()))
            {
                hold(data.traceId(), data.flags(), initialSeq, extension, payload);
            }
        }

        @Override
        protected boolean admitsFirst()
        {
            return peer;
        }

        @Override
        protected void onResume()
        {
            held.drain(this::process);

            if (held.isEmpty())
            {
                cache.unblock(this);

                if (StreamState.initialClosing(state))
                {
                    abandonAssembly();
                    doReplyEnd(context.supplyTraceId());
                }
            }
        }

        private void hold(
            long traceId,
            int flags,
            long endSeq,
            OctetsFW extension,
            OctetsFW payload)
        {
            if (held.add(initialId, traceId, flags, endSeq, extension.buffer(), extension.offset(), extension.sizeof(),
                payload.buffer(), payload.offset(), payload.sizeof()))
            {
                cache.block(this);
            }
            else
            {
                cleanup(traceId);
                doInitialReset(traceId);
            }
        }

        private boolean process(
            long traceId,
            int flags,
            long endSeq,
            DirectBufferEx extensionBuffer,
            int extensionOffset,
            int extensionLength,
            DirectBufferEx payloadBuffer,
            int payloadOffset,
            int payloadLength)
        {
            boolean consumed = true;

            if ((flags & FLAG_INIT) != 0)
            {
                final MqttDataExFW dataEx = mqttDataExRO.tryWrap(extensionBuffer, extensionOffset,
                    extensionOffset + extensionLength);
                final int deferred = dataEx != null ? dataEx.publish().deferred() : 0;
                final int total = dataEx != null ? dataEx.sizeof() + payloadLength + deferred : 0;
                final MqttCacheRegion region = dataEx != null
                    ? cache.region(dataEx.publish().qos(), !peer && cache.forwards(topic)) : null;
                final boolean fits = dataEx != null && total <= region.capacity() / 2;
                final long sequence = fits ? region.tryReserve(total) : -1L;

                consumed = !fits || sequence >= 0L;

                if (dataEx != null && !fits)
                {
                    cache.rejectedMetric.accept(1L);
                    doInitialReset(traceId, MqttReasonCodes.QUOTA_EXCEEDED & 0xff);
                    doReplyAbort(traceId);
                }

                if (consumed)
                {
                    assembling = fits;

                    if (assembling)
                    {
                        assemblyRegion = region;
                        assemblySequence = sequence;
                        assemblyOffset = region.offsetOf(sequence);
                        assemblyExtensionLength = dataEx.sizeof();
                        assemblyPayloadLength = payloadLength + deferred;
                        assemblyFlags = dataEx.publish().flags();
                        assemblyPacketId = dataEx.publish().packetId();
                        assemblyTopic = peer ? dataEx.publish().topic().asString() : topic;
                        assemblyTopicFW = peer ? encodeTopic(assemblyTopic) : topicFW;
                        assemblyUnreleasedPacketId = dataEx.publish().qos() == MqttQoS.EXACTLY_ONCE.value()
                            ? dataEx.publish().packetId() : 0;
                        region.buffer().putBytes(assemblyOffset, dataEx.buffer(), dataEx.offset(), dataEx.sizeof());
                        assemblyOffset += assemblyExtensionLength;
                    }
                }
            }

            if (consumed)
            {
                if (assembling && !assemblyRegion.valid(assemblySequence))
                {
                    abandonAssembly();
                    cache.expiredMetric.accept(1L);
                }

                if (assembling && payloadLength > 0)
                {
                    assemblyRegion.buffer().putBytes(assemblyOffset, payloadBuffer, payloadOffset, payloadLength);
                    assemblyOffset += payloadLength;
                }

                if ((flags & FLAG_FIN) != 0 && assembling && assemblyRegion.valid(assemblySequence))
                {
                    final Message message = new Message(assemblyTopic, assemblyTopicFW, assemblyFlags, assemblyRegion.buffer(),
                        assemblyRegion.offsetOf(assemblySequence), assemblyExtensionLength, assemblyPayloadLength,
                        assemblyRegion, assemblySequence, 0L);
                    assembling = false;

                    final boolean acknowledgeByFlush = peer && cache.sync();
                    message.acknowledgeWith(acknowledgeByFlush ? flushAcknowledger : windowAcknowledger,
                        traceId, assemblyPacketId, endSeq);

                    if (acknowledgeByFlush)
                    {
                        initialAck = Math.max(initialAck, endSeq);
                        doInitialWindow(traceId);
                    }

                    final CacheSessionStream session = assemblyUnreleasedPacketId != 0 && !peer
                        ? cache.sessions.get(clientId) : null;
                    if (session != null)
                    {
                        session.trackUnreleased(traceId, assemblyUnreleasedPacketId);
                    }

                    if (peer)
                    {
                        cache.publishAtOwner(message, message);
                    }
                    else
                    {
                        cache.publish(message, message);
                    }

                    message.release();
                }
                else
                {
                    if ((flags & FLAG_FIN) != 0)
                    {
                        abandonAssembly();
                    }

                    initialAck = endSeq;
                    doInitialWindow(traceId);
                }
            }

            return consumed;
        }

        private void acknowledgeByFlush(
            Message message,
            int reasonCode)
        {
            doReplyPublishFlush(message.acknowledgeTraceId, message.acknowledgePacketId, reasonCode);
        }

        private void acknowledgeByWindow(
            Message message,
            int reasonCode)
        {
            if (reasonCode == REASON_SUCCESS)
            {
                initialAck = Math.max(initialAck, message.acknowledgeEndSeq);
                doInitialWindow(message.acknowledgeTraceId);
            }
            else
            {
                cache.publishRejectedMetric.accept(1L);
                doInitialReset(message.acknowledgeTraceId, reasonCode);
            }
        }

        private void doReplyPublishFlush(
            long traceId,
            int packetId,
            int reasonCode)
        {
            if (!StreamState.replyClosed(state))
            {
                final MqttFlushExFW flushEx = mqttFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(mqttTypeId)
                    .publish(p -> p.packetId(packetId).reasonCode(reasonCode))
                    .build();

                doReplyFlush(traceId, flushEx);
            }
        }

        private void abandonAssembly()
        {
            if (assembling)
            {
                assembling = false;
                assemblyRegion.release(assemblySequence);
            }
        }

        private void cleanup(
            long traceId)
        {
            held.release();
            cache.unblock(this);
            abandonAssembly();
        }

        @Override
        protected void onEnd(
            EndFW end)
        {
            if (held.isEmpty())
            {
                abandonAssembly();
                doReplyEnd(end.traceId());
            }
            else
            {
                state = StreamState.closingInitial(state);
            }
        }

        @Override
        protected void onAbort(
            AbortFW abort)
        {
            cleanup(abort.traceId());
            doReplyAbort(abort.traceId());
        }

        @Override
        protected void onReset(
            ResetFW reset)
        {
            cleanup(reset.traceId());
            doInitialReset(reset.traceId());
        }
    }

    private final class CacheSubscribeStream extends CacheStream
    {
        private final CacheBinding cache;
        private final List<Subscription> filters = new ArrayList<>();
        private final Deque<Delivery> queue = new ArrayDeque<>();
        private final UnsafeBufferEx payloadBuffer = new UnsafeBufferEx(new byte[0]);

        private final String clientId;
        private final int qos;
        private final boolean peer;
        private Delivery routing;
        private Delivery extensionDelivery;
        private int extensionDeferred;
        private int extensionFlags;
        private int extensionQos;
        private int extensionPacketId;
        private int extensionSubscriptionId;
        private final Consumer<MqttSubscribeDataExFW.Builder> subscribeExtension = this::buildSubscribeExtension;
        private final Consumer<MqttBinaryFW.Builder> liveRetainedMetadata =
            metadata -> metadata.bytes(liveRetainedRO, 0, LIVE_RETAINED.length);
        private final Consumer<Varint32FW.Builder> subscriptionIdItem = item -> item.set(extensionSubscriptionId);
        private int queuedBytes;
        private int nextPacketId = 1;

        private CacheSubscribeStream(
            CacheBinding cache,
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long affinity,
            long authorization,
            MqttSubscribeBeginExFW subscribe,
            boolean peer)
        {
            super(sender, originId, routedId, initialId, affinity, authorization);
            this.cache = cache;
            this.peer = peer;
            this.qos = subscribe.qos();
            this.clientId = subscribe.clientId().asString();
            subscribe.filters().forEach(f -> filters.add(new Subscription(
                this,
                f.pattern().asString(),
                f.shareName().asString(),
                f.subscriptionId(),
                f.qos(),
                f.flags())));
        }

        @Override
        protected void onBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();

            acceptBegin(begin, traceId);
            doReplyBegin(traceId, emptyRO);

            final CacheSubscribeStream previous = cache.detached.remove(clientId);
            if (previous != null)
            {
                queue.addAll(previous.queue);
                queuedBytes += previous.queuedBytes;
                previous.queue.clear();
                previous.unsubscribe();
            }

            filters.forEach(f -> cache.register(f, peer));
            filters.forEach(this::replay);
        }

        @Override
        protected void onWindow(
            WindowFW window)
        {
            acceptWindow(window);
            drain(window.traceId());
        }

        @Override
        protected void onFlush(
            FlushFW flush)
        {
            final MqttFlushExFW flushEx = flush.extension().get(mqttFlushExRO::tryWrap);

            if (flushEx != null && flushEx.kind() == MqttFlushExFW.KIND_SUBSCRIBE &&
                flushEx.subscribe().qos() == MqttQoS.EXACTLY_ONCE.value() &&
                flushEx.subscribe().state() == MqttOffsetStateFlags.INCOMPLETE.value())
            {
                final int packetId = flushEx.subscribe().packetId();

                doReplyFlush(flush.traceId(), mqttFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(mqttTypeId)
                    .subscribe(b -> b.qos(MqttQoS.EXACTLY_ONCE.value()).packetId(packetId))
                    .build());
            }
        }

        @Override
        protected void onEnd(
            EndFW end)
        {
            detachOrUnsubscribe();
            doReplyEnd(end.traceId());
        }

        @Override
        protected void onAbort(
            AbortFW abort)
        {
            detachOrUnsubscribe();
            doReplyAbort(abort.traceId());
        }

        @Override
        protected void onReset(
            ResetFW reset)
        {
            detachOrUnsubscribe();
            doInitialReset(reset.traceId());
        }

        private void detachOrUnsubscribe()
        {
            final Integer expiry = cache.sessionExpiries.get(clientId);

            if (expiry != null)
            {
                queue.removeIf(d ->
                {
                    final boolean removed = !d.message.valid() || deliveryQos(d) == 0;
                    if (removed)
                    {
                        d.message.release();
                    }
                    return removed;
                });
                cache.discardDetached(clientId);
                cache.detached.put(clientId, this);
                if (expiry > 0)
                {
                    signaler.signalAt(System.currentTimeMillis() + expiry * 1000L, WILL_SIGNAL_ID, id ->
                    {
                        if (cache.detached.get(clientId) == this)
                        {
                            cache.discardDetached(clientId);
                        }
                    });
                }
            }
            else
            {
                unsubscribe();
            }
        }

        private int deliveryQos(
            Delivery delivery)
        {
            int subscribeQos = 0;
            for (Subscription subscription : delivery.matched)
            {
                subscribeQos = Math.max(subscribeQos, subscription.qos);
            }

            return Math.min(delivery.message.qos, subscribeQos);
        }

        private void unsubscribe()
        {
            filters.forEach(cache::unregister);
            queue.forEach(d -> d.message.release());
            queue.clear();
            queuedBytes = 0;
        }

        private void replay(
            Subscription subscription)
        {
            if ((subscription.flags & SEND_RETAINED_FLAG) != 0 && subscription.shareName == null)
            {
                cache.retained.values().stream()
                    .filter(m -> MqttTopicFilterTrie.matches(subscription.pattern, m.topic))
                    .filter(m -> subscription.accepts(m.publish().qos()))
                    .filter(m -> !m.expired())
                    .forEach(m ->
                    {
                        final Delivery delivery = new Delivery(m);
                        delivery.add(subscription, true);
                        enqueue(delivery);
                    });
            }
        }

        private void enqueue(
            Delivery delivery)
        {
            final boolean detached = StreamState.replyClosed(state);
            final boolean atMostOnce = deliveryQos(delivery) == 0;
            final int length = delivery.message.payloadLength;

            if (atMostOnce)
            {
                while (queuedBytes + length > subscribeQueueCapacity && dropOldestAtMostOnce())
                {
                    cache.droppedMetric.accept(1L);
                }
            }

            final boolean fits = !atMostOnce || queuedBytes + length <= subscribeQueueCapacity;

            if (fits && (!detached || !atMostOnce))
            {
                delivery.message.retain();
                queue.add(delivery);
                queuedBytes += length;
                drain(context.supplyTraceId());
            }
            else if (atMostOnce && !detached)
            {
                cache.droppedMetric.accept(1L);
            }
        }

        private boolean dropOldestAtMostOnce()
        {
            boolean dropped = false;

            for (Iterator<Delivery> iterator = queue.iterator(); iterator.hasNext() && !dropped; )
            {
                final Delivery delivery = iterator.next();

                if (delivery.offset == 0 && deliveryQos(delivery) == 0)
                {
                    iterator.remove();
                    queuedBytes -= delivery.message.payloadLength;
                    delivery.message.release();
                    dropped = true;
                }
            }

            return dropped;
        }

        private void drain(
            long traceId)
        {
            boolean progress = true;
            while (progress && !queue.isEmpty() && StreamState.replyOpened(state) && !StreamState.replyClosed(state))
            {
                final Delivery delivery = queue.peek();
                final Message message = delivery.message;
                final int remaining = message.payloadLength - delivery.offset;
                final boolean init = delivery.offset == 0;
                final boolean expired = init && !message.valid();

                if (expired)
                {
                    queue.poll();
                    queuedBytes -= message.payloadLength;
                    message.release();
                }
                else
                {
                    final int available = replyAvailable() - replyPad;
                    final int permitted = Math.min(remaining, available);
                    final Flyweight initialExtension = init ? subscribeDataEx(delivery, remaining - permitted) : emptyRO;
                    final int length = Math.min(permitted, frameCapacity(initialExtension));

                    progress = available >= 0 && (length > 0 || remaining == 0 && init);

                    if (progress)
                    {
                        final int flags = (init ? FLAG_INIT : 0) | (length == remaining ? FLAG_FIN : 0);
                        final Flyweight extension = init && length != permitted
                            ? subscribeDataEx(delivery, remaining - length) : initialExtension;

                        doReplyData(traceId, flags, length + replyPad, message.buffer,
                            message.payloadOffset() + delivery.offset, length, extension);

                        delivery.offset += length;
                        queuedBytes -= length;

                        if (length == remaining)
                        {
                            queue.poll();
                            message.release();
                        }
                    }
                }
            }
        }

        private int allocatePacketId()
        {
            final int packetId = nextPacketId;
            nextPacketId = nextPacketId == 0xffff ? 1 : nextPacketId + 1;
            return packetId;
        }

        private Flyweight subscribeDataEx(
            Delivery delivery,
            int deferred)
        {
            final Message message = delivery.message;
            final MqttPublishDataExFW publish = message.publish();

            int matchedFlags = 0;
            for (Subscription subscription : delivery.matched)
            {
                matchedFlags |= subscription.flags;
            }

            final boolean retainAsPublished = (matchedFlags & RETAIN_AS_PUBLISHED_FLAG) != 0;
            final int flags = delivery.replay ? RETAIN_FLAG : retainAsPublished ? message.flags & RETAIN_FLAG : 0;

            int subscribeQos = 0;
            for (Subscription subscription : delivery.matched)
            {
                subscribeQos = Math.max(subscribeQos, subscription.qos);
            }
            final int deliveryQos = Math.min(publish.qos(), subscribeQos);
            if (deliveryQos > 0 && delivery.packetId == NO_PACKET_ID)
            {
                delivery.packetId = allocatePacketId();
            }
            final int packetId = delivery.packetId;

            extensionDelivery = delivery;
            extensionDeferred = deferred;
            extensionFlags = flags;
            extensionQos = deliveryQos;
            extensionPacketId = packetId;

            return mqttDataExRW.wrap(dataExtBuffer, 0, dataExtBuffer.capacity())
                .typeId(mqttTypeId)
                .subscribe(subscribeExtension)
                .build();
        }

        private void buildSubscribeExtension(
            MqttSubscribeDataExFW.Builder builder)
        {
            final Delivery delivery = extensionDelivery;
            final Message message = delivery.message;
            final MqttPublishDataExFW publish = message.publish();

            builder.deferred(extensionDeferred).topic(message.topicFW);
            if (extensionPacketId != NO_PACKET_ID)
            {
                builder.packetId(extensionPacketId).qos(extensionQos);
            }
            builder.flags(extensionFlags);
            for (int index = 0; index < delivery.matched.size(); index++)
            {
                extensionSubscriptionId = delivery.matched.get(index).subscriptionId;
                builder.subscriptionIdsItem(subscriptionIdItem);
            }
            builder.expiryInterval(delivery.replay ? message.remainingExpiry() : publish.expiryInterval());
            builder.contentType(publish.contentType());
            builder.format(publish.format());
            builder.responseTopic(publish.responseTopic());
            builder.correlation(publish.correlation());
            builder.properties(publish.properties());
            if (peer && !delivery.replay && (message.flags & RETAIN_FLAG) != 0)
            {
                builder.metadata(liveRetainedMetadata);
            }
        }
    }

    private final class UpstreamSessionStream extends CacheStream
    {
        private final CacheBinding cache;
        private final Map<String, UpstreamPublishStream[]> publishes = new HashMap<>();
        private final List<Message> pending = new ArrayList<>();
        private final Map<Message, IntConsumer> pendingAcks = new IdentityHashMap<>();
        private final Int2ObjectHashMap<Runnable> inFlight = new Int2ObjectHashMap<>();

        private int nextPacketId = 1;

        private UpstreamSessionStream(
            CacheBinding cache)
        {
            super(null, cache.id, 0L, 0L, 0L, 0L);
            this.cache = cache;
        }

        private boolean closed()
        {
            return StreamState.initialClosed(state) || StreamState.replyClosed(state);
        }

        private void doInitialBegin()
        {
            final List<MqttRouteConfig> routes = cache.config().routes;
            if (routes.isEmpty())
            {
                state = StreamState.closeReply(StreamState.closeInitial(state));
            }
            else
            {
                this.routedId = routes.get(0).id;
                this.initialId = context.supplyInitialId(routedId);
                this.replyId = context.supplyReplyId(initialId);
                this.state = StreamState.openingInitial(state);

                final MqttBeginExFW beginEx = mqttBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(mqttTypeId)
                    .session(s -> s
                        .flags(CLEAN_START_FLAG)
                        .capabilities(SESSION_STATE_STORED_MASK)
                        .clientId(cache.upstreamClientId))
                    .build();

                this.sender = newStream(this::onMessage, originId, routedId, 0L, initialId, 0L, 0L, 0, INITIAL_MAX,
                    context.supplyTraceId(), 0L, 0L, beginEx);
            }
        }

        private void publish(
            Message message,
            IntConsumer acknowledged)
        {
            if (closed())
            {
                if (acknowledged != null)
                {
                    acknowledged.accept(REASON_SUCCESS);
                }
            }
            else if (StreamState.replyOpened(state))
            {
                dispatch(message, acknowledged);
            }
            else
            {
                if (acknowledged != null)
                {
                    pendingAcks.put(message, acknowledged);
                }
                message.retain();
                pending.add(message);
                cache.upstreamPendingMetric.accept(1L);
            }
        }

        private void dispatch(
            Message message,
            IntConsumer acknowledged)
        {
            if (message.valid())
            {
                final int qos = message.publish().qos();
                final int retain = message.flags & RETAIN_FLAG;

                UpstreamPublishStream[] streams = publishes.get(message.topic);
                if (streams == null)
                {
                    streams = new UpstreamPublishStream[UPSTREAM_PUBLISH_SLOTS];
                    publishes.put(message.topic, streams);
                }

                final int slot = publishSlot(qos, retain);
                UpstreamPublishStream stream = streams[slot];
                if (stream == null)
                {
                    stream = new UpstreamPublishStream(this, message.topic, qos, retain);
                    stream.doInitialBegin();
                    streams[slot] = stream;
                    cache.upstreamPublishStreamsMetric.accept(1L);
                }

                stream.enqueue(message, qos == 0 ? NO_PACKET_ID : allocatePacketId(), acknowledged);
            }
            else
            {
                cache.expiredMetric.accept(1L);

                if (acknowledged != null)
                {
                    acknowledged.accept(REASON_SUCCESS);
                }
            }
        }

        private void release(
            UpstreamPublishStream stream)
        {
            final UpstreamPublishStream[] streams = publishes.get(stream.topic);
            final int slot = publishSlot(stream.qos, stream.retain);

            if (streams != null && streams[slot] == stream)
            {
                streams[slot] = null;
                cache.upstreamPublishStreamsMetric.accept(-1L);
            }
        }

        private int allocatePacketId()
        {
            while (inFlight.containsKey(nextPacketId))
            {
                nextPacketId = nextPacketId == 0xffff ? 1 : nextPacketId + 1;
            }

            final int packetId = nextPacketId;
            nextPacketId = nextPacketId == 0xffff ? 1 : nextPacketId + 1;
            inFlight.put(packetId, () ->
            {
            });
            cache.upstreamInFlightMetric.accept(1L);
            return packetId;
        }

        private void failOrRetry(
            Outbound outbound,
            int reasonCode,
            List<Outbound> retrying)
        {
            if (outbound.message.qos > 0 &&
                !MqttReasonCodes.permanentPublishFailure(reasonCode) &&
                outbound.message.upstreamAttempts < upstreamRetryMaximum)
            {
                releasePacketId(outbound.packetId);
                retrying.add(outbound);
            }
            else
            {
                cache.upstreamFailedMetric.accept(1L);
                outbound.reject(reasonCode);
            }
        }

        private void releasePacketId(
            int packetId)
        {
            if (inFlight.remove(packetId) != null)
            {
                cache.upstreamInFlightMetric.accept(-1L);
            }
        }

        private void doPubrel(
            int packetId)
        {
            final MqttFlushExFW flushEx = mqttFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(mqttTypeId)
                .session(s -> s.packetId(packetId))
                .build();

            doFlush(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                context.supplyTraceId(), 0L, 0L,
                flushEx);
        }

        @Override
        protected void onBegin(
            BeginFW begin)
        {
            state = StreamState.openingReply(state);
            replyMax = INITIAL_MAX;
            doWindow(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, begin.traceId(), 0L, 0L, 0);
        }

        @Override
        protected void onData(
            DataFW data)
        {
            replySeq = data.sequence() + data.reserved();
            replyAck = replySeq;

            if (!StreamState.replyOpened(state))
            {
                state = StreamState.openReply(state);
                pending.forEach(message ->
                {
                    dispatch(message, pendingAcks.remove(message));
                    message.release();
                });
                cache.upstreamPendingMetric.accept(-pending.size());
                pending.clear();
            }

            doWindow(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, data.traceId(), 0L, 0L, 0);
        }

        @Override
        protected void onWindow(
            WindowFW window)
        {
            initialAck = Math.max(initialAck, window.acknowledge());
            initialMax = window.maximum();
            state = StreamState.openInitial(state);
        }

        @Override
        protected void onFlush(
            FlushFW flush)
        {
            final MqttFlushExFW flushEx = flush.extension().get(mqttFlushExRO::tryWrap);
            if (flushEx != null && flushEx.kind() == MqttFlushExFW.KIND_SESSION)
            {
                releasePacketId(flushEx.session().packetId());
            }
        }

        @Override
        protected void onEnd(
            EndFW end)
        {
            state = StreamState.closeReply(state);
            close(end.traceId());
        }

        @Override
        protected void onAbort(
            AbortFW abort)
        {
            state = StreamState.closeReply(state);
            close(abort.traceId());
        }

        @Override
        protected void onReset(
            ResetFW reset)
        {
            state = StreamState.closeInitial(state);
            close(reset.traceId());
        }

        private void close(
            long traceId)
        {
            publishes.values().forEach(streams ->
            {
                for (UpstreamPublishStream stream : streams)
                {
                    if (stream != null)
                    {
                        stream.doInitialAbort(traceId);
                        cache.upstreamPublishStreamsMetric.accept(-1L);
                    }
                }
            });
            publishes.clear();

            final List<Outbound> retrying = new ArrayList<>();
            pending.forEach(message ->
            {
                final Outbound outbound = new Outbound(message, NO_PACKET_ID, pendingAcks.remove(message));
                failOrRetry(outbound, MqttReasonCodes.IMPLEMENTATION_SPECIFIC_ERROR & 0xff, retrying);
                message.release();
            });
            cache.upstreamPendingMetric.accept(-pending.size());
            pending.clear();
            pendingAcks.clear();
            if (!retrying.isEmpty())
            {
                cache.retryUpstream(retrying);
            }
            cache.upstreamInFlightMetric.accept(-inFlight.size());
            inFlight.clear();

            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                doAbort(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, 0L);
            }

            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                doReset(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, 0L);
            }
        }
    }

    private final class UpstreamPublishStream extends CacheStream
    {
        private final UpstreamSessionStream session;
        private final String topic;
        private final int qos;
        private final int retain;
        private final UnsafeBufferEx payloadBuffer = new UnsafeBufferEx(new byte[0]);
        private final Deque<Outbound> queue = new ArrayDeque<>();
        private final Deque<Outbound> unacknowledged = new ArrayDeque<>();

        private int initialPad;
        private long idleId = Signaler.NO_CANCEL_ID;
        private long idleDeadline = NO_IDLE_DEADLINE;

        private UpstreamPublishStream(
            UpstreamSessionStream session,
            String topic,
            int qos,
            int retain)
        {
            super(null, session.originId, session.routedId, 0L, 0L, 0L);
            this.session = session;
            this.topic = topic;
            this.qos = qos;
            this.retain = retain;
        }

        private void doInitialBegin()
        {
            final long initialId = context.supplyInitialId(routedId);
            final long replyId = context.supplyReplyId(initialId);
            this.initialId = initialId;
            this.replyId = replyId;
            this.state = StreamState.openingInitial(state);

            final MqttBeginExFW beginEx = mqttBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(mqttTypeId)
                .publish(p -> p
                    .clientId(session.cache.upstreamClientId)
                    .topic(topic)
                    .flags(retain)
                    .qos(qos))
                .build();
            this.sender = newStream(this::onMessage, originId, routedId, 0L, initialId, 0L, 0L, 0, INITIAL_MAX,
                context.supplyTraceId(), 0L, 0L, beginEx);
        }

        private void enqueue(
            Message message,
            int packetId,
            IntConsumer acknowledged)
        {
            cancelIdle();
            queue.add(new Outbound(message, packetId, acknowledged));
            drain(context.supplyTraceId());
        }

        private void scheduleIdle()
        {
            if (queue.isEmpty() && unacknowledged.isEmpty() && !StreamState.initialClosed(state))
            {
                idleDeadline = System.currentTimeMillis() + upstreamPublishIdleMillis;

                if (idleId == Signaler.NO_CANCEL_ID)
                {
                    idleId = signaler.signalAt(idleDeadline, PUBLISH_IDLE_SIGNAL_ID, id -> onIdle());
                }
            }
        }

        private void cancelIdle()
        {
            idleDeadline = NO_IDLE_DEADLINE;
        }

        private void closeIdle()
        {
            cancelIdle();

            if (idleId != Signaler.NO_CANCEL_ID)
            {
                signaler.cancel(idleId);
                idleId = Signaler.NO_CANCEL_ID;
            }
        }

        private void onIdle()
        {
            idleId = Signaler.NO_CANCEL_ID;

            if (idleDeadline != NO_IDLE_DEADLINE && !StreamState.initialClosed(state))
            {
                if (System.currentTimeMillis() < idleDeadline)
                {
                    idleId = signaler.signalAt(idleDeadline, PUBLISH_IDLE_SIGNAL_ID, id -> onIdle());
                }
                else if (queue.isEmpty() && unacknowledged.isEmpty())
                {
                    state = StreamState.closeInitial(state);
                    doEnd(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        context.supplyTraceId(), 0L);
                    session.release(this);
                }
            }
        }

        private void drain(
            long traceId)
        {
            boolean progress = true;
            while (progress && !queue.isEmpty() && StreamState.initialOpened(state) && !StreamState.initialClosed(state))
            {
                final Outbound outbound = queue.peek();
                final Message message = outbound.message;
                final int remaining = message.payloadLength - outbound.offset;
                final boolean init = outbound.offset == 0;
                final boolean expired = init && !message.valid();

                if (expired)
                {
                    queue.poll();
                    session.cache.expiredMetric.accept(1L);
                    outbound.complete();
                }
                else
                {
                    final int available = (int) (initialMax - (initialSeq - initialAck)) - initialPad;
                    final int permitted = Math.min(remaining, available);
                    final Flyweight initialExtension = init ? publishDataEx(outbound, remaining - permitted) : emptyRO;
                    final int length = Math.min(permitted, frameCapacity(initialExtension));

                    progress = available >= 0 && (length > 0 || remaining == 0 && init);

                    if (progress)
                    {
                        final int flags = (init ? FLAG_INIT : 0) | (length == remaining ? FLAG_FIN : 0);
                        final Flyweight extension = init ? publishDataEx(outbound, remaining - length) : emptyRO;

                        doData(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, 0L,
                            0L, flags, length + initialPad, message.buffer, message.payloadOffset() + outbound.offset, length,
                            extension);
                        initialSeq += length + initialPad;
                        outbound.offset += length;

                        if (length == remaining)
                        {
                            queue.poll();
                            outbound.endSeq = initialSeq;
                            if (qos == 0)
                            {
                                outbound.complete();
                            }
                            else
                            {
                                unacknowledged.add(outbound);
                            }
                        }
                    }
                }
            }

            scheduleIdle();
        }

        private Flyweight publishDataEx(
            Outbound outbound,
            int deferred)
        {
            final MqttPublishDataExFW publish = outbound.message.publish();

            return mqttDataExRW.wrap(dataExtBuffer, 0, dataExtBuffer.capacity())
                .typeId(mqttTypeId)
                .publish(b ->
                {
                    b.deferred(deferred).qos(qos).flags(retain);
                    if (outbound.packetId != NO_PACKET_ID)
                    {
                        b.packetId(outbound.packetId);
                    }
                    b.expiryInterval(publish.expiryInterval());
                    b.contentType(publish.contentType());
                    b.format(f -> f.set(publish.format().get()));
                    b.responseTopic(publish.responseTopic());
                    b.correlation(c -> c.bytes(publish.correlation().bytes()));
                    b.properties(ps -> publish.properties().forEach(p -> ps.item(i -> i.key(p.key()).value(p.value()))));
                })
                .build();
        }

        private void doInitialAbort(
            long traceId)
        {
            closeIdle();
            if (!StreamState.initialClosed(state) && sender != null)
            {
                state = StreamState.closeInitial(state);
                doAbort(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, 0L);
            }

            rejectAll(MqttReasonCodes.IMPLEMENTATION_SPECIFIC_ERROR & 0xff);
        }

        @Override
        protected void onBegin(
            BeginFW begin)
        {
            state = StreamState.openingReply(state);
            replyMax = INITIAL_MAX;
            doWindow(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, begin.traceId(), 0L, 0L, 0);
        }

        @Override
        protected void onWindow(
            WindowFW window)
        {
            initialAck = Math.max(initialAck, window.acknowledge());
            initialMax = window.maximum();
            initialPad = window.padding();
            state = StreamState.openInitial(state);

            while (!unacknowledged.isEmpty() && unacknowledged.peek().endSeq <= initialAck)
            {
                final Outbound outbound = unacknowledged.poll();
                session.cache.upstreamPublishAckLatencyMetric.accept(System.nanoTime() - outbound.startNanos);
                if (qos == 1)
                {
                    session.releasePacketId(outbound.packetId);
                }
                else
                {
                    session.doPubrel(outbound.packetId);
                }
                outbound.complete();
            }

            drain(window.traceId());
        }

        @Override
        protected void onReset(
            ResetFW reset)
        {
            closeIdle();
            state = StreamState.closeInitial(state);
            session.release(this);
            rejectAll(resetReasonCode(reset));
        }

        @Override
        protected void onAbort(
            AbortFW abort)
        {
            closeIdle();
            state = StreamState.closeInitial(state);
            session.release(this);
            rejectAll(MqttReasonCodes.IMPLEMENTATION_SPECIFIC_ERROR & 0xff);
        }

        private void rejectAll(
            int reasonCode)
        {
            final List<Outbound> retrying = new ArrayList<>();

            unacknowledged.forEach(outbound -> session.failOrRetry(outbound, reasonCode, retrying));
            queue.forEach(outbound -> session.failOrRetry(outbound, reasonCode, retrying));
            queue.clear();
            unacknowledged.clear();

            if (!retrying.isEmpty())
            {
                session.cache.retryUpstream(retrying);
            }
        }

        @Override
        protected void onEnd(
            EndFW end)
        {
            state = StreamState.closeReply(state);
        }
    }

    private final class PeerPublishStream extends CacheStream
    {
        private final CacheBinding cache;
        private final long owner;
        private final Deque<Outbound> queue = new ArrayDeque<>();
        private final Deque<Outbound> unacknowledged = new ArrayDeque<>();
        private final Int2ObjectHashMap<Outbound> inFlight = new Int2ObjectHashMap<>();

        private int initialPad;
        private int nextPacketId = 1;

        private PeerPublishStream(
            CacheBinding cache,
            long owner)
        {
            super(null, cache.id, cache.id, 0L, 0L, 0L);
            this.cache = cache;
            this.owner = owner;
        }

        private void doInitialBegin()
        {
            this.routedId = context.resolveRoutedId(cache.id, owner);
            this.initialId = context.supplyInitialId(routedId, owner);
            this.replyId = context.supplyReplyId(initialId);
            this.state = StreamState.openingInitial(state);

            final MqttBeginExFW beginEx = mqttBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(mqttTypeId)
                .publish(p -> p
                    .clientId(PEER_CLIENT_ID_PREFIX + context.index())
                    .topic(""))
                .build();

            this.sender = newStream(this::onMessage, originId, routedId, redirectedId(cache.id, routedId), initialId,
                0L, 0L, 0, INITIAL_MAX, context.supplyTraceId(), 0L, owner, beginEx);
        }

        private void enqueue(
            Message message,
            IntConsumer acknowledged)
        {
            queue.add(new Outbound(message, NO_PACKET_ID, acknowledged));
            drain(context.supplyTraceId());
        }

        private void drain(
            long traceId)
        {
            final boolean sync = cache.sync();
            boolean progress = true;
            while (progress && !queue.isEmpty() && StreamState.initialOpened(state) && !StreamState.initialClosed(state))
            {
                final Outbound outbound = queue.peek();
                final Message message = outbound.message;
                final int remaining = message.payloadLength - outbound.offset;
                final boolean init = outbound.offset == 0;
                final boolean expired = init && !message.valid();

                if (expired)
                {
                    queue.poll();
                    cache.expiredMetric.accept(1L);
                    outbound.complete();
                }
                else
                {
                    final int available = (int) (initialMax - (initialSeq - initialAck)) - initialPad;
                    final int permitted = Math.min(remaining, available);
                    final Flyweight initialExtension = init ? peerDataEx(outbound, remaining - permitted) : emptyRO;
                    final int length = Math.min(permitted, frameCapacity(initialExtension));

                    progress = available >= 0 && (length > 0 || remaining == 0 && init);

                    if (progress)
                    {
                        if (init && sync)
                        {
                            outbound.packetId = allocatePacketId();
                            inFlight.put(outbound.packetId, outbound);
                        }

                        final int flags = (init ? FLAG_INIT : 0) | (length == remaining ? FLAG_FIN : 0);
                        final Flyweight extension = init ? peerDataEx(outbound, remaining - length) : emptyRO;

                        doData(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, 0L,
                            0L, flags, length + initialPad, message.buffer, message.payloadOffset() + outbound.offset, length,
                            extension);
                        initialSeq += length + initialPad;
                        outbound.offset += length;

                        if (length == remaining)
                        {
                            queue.poll();
                            outbound.endSeq = initialSeq;
                            unacknowledged.add(outbound);
                        }
                    }
                }
            }
        }

        private int allocatePacketId()
        {
            while (inFlight.containsKey(nextPacketId))
            {
                nextPacketId = nextPacketId == 0xffff ? 1 : nextPacketId + 1;
            }

            final int packetId = nextPacketId;
            nextPacketId = nextPacketId == 0xffff ? 1 : nextPacketId + 1;
            return packetId;
        }

        private Flyweight peerDataEx(
            Outbound outbound,
            int deferred)
        {
            final Message message = outbound.message;
            final MqttPublishDataExFW publish = message.publish();

            return mqttDataExRW.wrap(dataExtBuffer, 0, dataExtBuffer.capacity())
                .typeId(mqttTypeId)
                .publish(b ->
                {
                    b.deferred(deferred).topic(message.topicFW)
                        .qos(publish.qos()).flags(message.flags & RETAIN_FLAG);
                    if (outbound.packetId != NO_PACKET_ID)
                    {
                        b.packetId(outbound.packetId);
                    }
                    b.expiryInterval(publish.expiryInterval());
                    b.contentType(publish.contentType());
                    b.format(f -> f.set(publish.format().get()));
                    b.responseTopic(publish.responseTopic());
                    b.correlation(c -> c.bytes(publish.correlation().bytes()));
                    b.properties(ps -> publish.properties().forEach(p -> ps.item(i -> i.key(p.key()).value(p.value()))));
                })
                .build();
        }

        @Override
        protected void onBegin(
            BeginFW begin)
        {
            state = StreamState.openingReply(state);
            replyMax = INITIAL_MAX;
            doWindow(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, begin.traceId(), 0L, 0L, 0);
        }

        @Override
        protected void onWindow(
            WindowFW window)
        {
            initialAck = Math.max(initialAck, window.acknowledge());
            initialMax = window.maximum();
            initialPad = window.padding();
            state = StreamState.openInitial(state);

            if (!cache.sync())
            {
                while (!unacknowledged.isEmpty() && unacknowledged.peek().endSeq <= initialAck)
                {
                    unacknowledged.poll().complete();
                }
            }

            drain(window.traceId());
        }

        @Override
        protected void onFlush(
            FlushFW flush)
        {
            final MqttFlushExFW flushEx = flush.extension().get(mqttFlushExRO::tryWrap);
            if (flushEx != null && flushEx.kind() == MqttFlushExFW.KIND_PUBLISH)
            {
                final MqttPublishFlushExFW publishFlushEx = flushEx.publish();
                final Outbound outbound = inFlight.remove(publishFlushEx.packetId());

                if (outbound != null)
                {
                    unacknowledged.remove(outbound);
                    outbound.reject(publishFlushEx.reasonCode());
                }
            }
        }

        @Override
        protected void onReset(
            ResetFW reset)
        {
            state = StreamState.closeInitial(state);
            lost(resetReasonCode(reset));
        }

        @Override
        protected void onAbort(
            AbortFW abort)
        {
            state = StreamState.closeInitial(state);
            lost(MqttReasonCodes.IMPLEMENTATION_SPECIFIC_ERROR & 0xff);
        }

        private void lost(
            int reasonCode)
        {
            if (cache.peerPublishes.remove(owner, this))
            {
                cache.peerPublishStreamsMetric.accept(-1L);
                cache.peerPublishLostMetric.accept(1L);
            }

            final List<Outbound> retrying = new ArrayList<>();
            unacknowledged.forEach(outbound -> failOrRetry(outbound, reasonCode, retrying));
            queue.forEach(outbound -> failOrRetry(outbound, reasonCode, retrying));
            unacknowledged.clear();
            queue.clear();
            inFlight.clear();

            if (!retrying.isEmpty())
            {
                cache.retry(retrying, outbound -> cache.publish(outbound.message, outbound.acknowledged));
            }
        }

        private void failOrRetry(
            Outbound outbound,
            int reasonCode,
            List<Outbound> retrying)
        {
            outbound.packetId = NO_PACKET_ID;
            outbound.offset = 0;

            if (!MqttReasonCodes.permanentPublishFailure(reasonCode) &&
                outbound.message.upstreamAttempts < upstreamRetryMaximum)
            {
                retrying.add(outbound);
            }
            else
            {
                cache.publishRejectedMetric.accept(1L);
                outbound.reject(reasonCode);
            }
        }

        @Override
        protected void onEnd(
            EndFW end)
        {
            state = StreamState.closeReply(state);
        }
    }

    private final class PeerSubscribeStream extends CacheStream
    {
        private final CacheBinding cache;
        private final long owner;
        private final String pattern;
        private final int filterFlags;
        private final PeerFilter filter;
        private final String groupKey;

        private boolean assembling;
        private MqttCacheRegion assemblyRegion;
        private long assemblySequence;
        private int assemblyOffset;
        private int assemblyExtensionLength;
        private int assemblyPayloadLength;
        private String assemblyTopic;
        private String16FW assemblyTopicFW;
        private boolean assemblyReplay;
        private int assemblyFlags;
        private final HeldFrames held = new HeldFrames();

        private PeerSubscribeStream(
            CacheBinding cache,
            long owner,
            String pattern,
            int filterFlags,
            PeerFilter filter,
            String groupKey)
        {
            super(null, cache.id, cache.id, 0L, 0L, 0L);
            this.cache = cache;
            this.owner = owner;
            this.pattern = pattern;
            this.filterFlags = filterFlags;
            this.filter = filter;
            this.groupKey = groupKey;
        }

        private void doInitialBegin()
        {
            this.routedId = context.resolveRoutedId(cache.id, owner);
            this.initialId = context.supplyInitialId(routedId, owner);
            this.replyId = context.supplyReplyId(initialId);
            this.state = StreamState.openingInitial(state);

            final int flags = groupKey != null ? 0 : filterFlags & SEND_RETAINED_FLAG | RETAIN_AS_PUBLISHED_FLAG;
            final MqttBeginExFW beginEx = mqttBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(mqttTypeId)
                .subscribe(b -> b
                    .clientId(PEER_CLIENT_ID_PREFIX + context.index())
                    .qos(PUBLISH_QOS_MAX)
                    .filtersItem(f -> f.subscriptionId(0).qos(PUBLISH_QOS_MAX).flags(flags).pattern(pattern)))
                .build();

            this.sender = newStream(this::onMessage, originId, routedId, redirectedId(cache.id, routedId), initialId,
                0L, 0L, 0, 0, context.supplyTraceId(), 0L, owner, beginEx);
        }

        private void doInitialEnd()
        {
            if (!StreamState.initialClosed(state) && sender != null)
            {
                state = StreamState.closeInitial(state);
                doEnd(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    context.supplyTraceId(), 0L);
            }
        }

        @Override
        protected void onBegin(
            BeginFW begin)
        {
            state = StreamState.openingReply(state);
            replyMax = INITIAL_MAX;
            doWindow(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, begin.traceId(), 0L, 0L, 0);
        }

        @Override
        protected void onWindow(
            WindowFW window)
        {
            state = StreamState.openInitial(state);
        }

        @Override
        protected void onData(
            DataFW data)
        {
            final OctetsFW extension = data.extension();
            final OctetsFW payload = data.payload();

            replySeq = data.sequence() + data.reserved();

            if (!held.isEmpty() ||
                !process(data.traceId(), data.flags(), replySeq, extension.buffer(), extension.offset(), extension.sizeof(),
                    payload.buffer(), payload.offset(), payload.sizeof()))
            {
                hold(data.traceId(), data.flags(), replySeq, extension, payload);
            }
        }

        @Override
        protected void onResume()
        {
            held.drain(this::process);

            if (held.isEmpty())
            {
                cache.unblock(this);
            }
        }

        private void hold(
            long traceId,
            int flags,
            long endSeq,
            OctetsFW extension,
            OctetsFW payload)
        {
            if (held.add(replyId, traceId, flags, endSeq, extension.buffer(), extension.offset(), extension.sizeof(),
                payload.buffer(), payload.offset(), payload.sizeof()))
            {
                cache.block(this);
            }
            else
            {
                cleanup();
                doInitialEnd();
            }
        }

        private boolean process(
            long traceId,
            int flags,
            long endSeq,
            DirectBufferEx extensionBuffer,
            int extensionOffset,
            int extensionLength,
            DirectBufferEx payloadBuffer,
            int payloadOffset,
            int payloadLength)
        {
            boolean consumed = true;

            if ((flags & FLAG_INIT) != 0)
            {
                final MqttDataExFW dataEx = mqttDataExRO.tryWrap(extensionBuffer, extensionOffset,
                    extensionOffset + extensionLength);

                if (dataEx != null && dataEx.kind() == MqttDataExFW.KIND_SUBSCRIBE)
                {
                    final MqttSubscribeDataExFW subscribe = dataEx.subscribe();
                    final int deferred = subscribe.deferred();

                    final MqttDataExFW publishEx = mqttDataExRW.wrap(dataExtBuffer, 0, dataExtBuffer.capacity())
                        .typeId(mqttTypeId)
                        .publish(b ->
                        {
                            b.deferred(0).qos(subscribe.qos());
                            b.expiryInterval(subscribe.expiryInterval());
                            b.contentType(subscribe.contentType());
                            b.format(f -> f.set(subscribe.format().get()));
                            b.responseTopic(subscribe.responseTopic());
                            b.correlation(c -> c.bytes(subscribe.correlation().bytes()));
                            b.properties(ps -> subscribe.properties().forEach(
                                pr -> ps.item(i -> i.key(pr.key()).value(pr.value()))));
                        })
                        .build();

                    final int total = publishEx.sizeof() + payloadLength + deferred;
                    final MqttCacheRegion region = cache.region(subscribe.qos(), false);
                    final boolean fits = total <= region.capacity() / 2;
                    final long sequence = fits ? region.tryReserve(total) : -1L;

                    consumed = !fits || sequence >= 0L;

                    if (consumed)
                    {
                        assembling = fits;

                        if (assembling)
                        {
                            assemblyRegion = region;
                            assemblySequence = sequence;
                            assemblyOffset = region.offsetOf(sequence);
                            assemblyExtensionLength = publishEx.sizeof();
                            assemblyPayloadLength = payloadLength + deferred;
                            assemblyTopic = subscribe.topic().asString();
                            assemblyTopicFW = encodeTopic(assemblyTopic);
                            final boolean liveRetained = subscribe.metadata().length() > 0;
                            assemblyReplay = (subscribe.flags() & RETAIN_FLAG) != 0 && !liveRetained;
                            assemblyFlags = liveRetained ? RETAIN_FLAG : 0;
                            region.buffer().putBytes(assemblyOffset, publishEx.buffer(), publishEx.offset(),
                                publishEx.sizeof());
                            assemblyOffset += assemblyExtensionLength;
                        }
                    }
                }
                else
                {
                    assembling = false;
                }
            }

            if (consumed)
            {
                if (assembling && !assemblyRegion.valid(assemblySequence))
                {
                    abandonAssembly();
                    cache.expiredMetric.accept(1L);
                }

                if (assembling && payloadLength > 0)
                {
                    assemblyRegion.buffer().putBytes(assemblyOffset, payloadBuffer, payloadOffset, payloadLength);
                    assemblyOffset += payloadLength;
                }

                if ((flags & FLAG_FIN) != 0 && assembling && assemblyRegion.valid(assemblySequence))
                {
                    final Message message = new Message(assemblyTopic, assemblyTopicFW, assemblyFlags, assemblyRegion.buffer(),
                        assemblyRegion.offsetOf(assemblySequence), assemblyExtensionLength, assemblyPayloadLength,
                        assemblyRegion, assemblySequence, 0L);
                    assembling = false;

                    if (groupKey != null)
                    {
                        cache.routeGroup(groupKey, message);
                    }
                    else
                    {
                        filter.deliver(message, assemblyReplay);
                    }

                    message.release();
                }
                else if ((flags & FLAG_FIN) != 0)
                {
                    abandonAssembly();
                }

                replyAck = endSeq;
                doWindow(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, 0L, 0L, 0);
            }

            return consumed;
        }

        private void abandonAssembly()
        {
            if (assembling)
            {
                assembling = false;
                assemblyRegion.release(assemblySequence);
            }
        }

        private void cleanup()
        {
            held.release();
            cache.unblock(this);
            abandonAssembly();
        }

        @Override
        protected void onEnd(
            EndFW end)
        {
            cleanup();
            state = StreamState.closeReply(state);
        }

        @Override
        protected void onAbort(
            AbortFW abort)
        {
            cleanup();
            state = StreamState.closeReply(state);
        }

        @Override
        protected void onReset(
            ResetFW reset)
        {
            cleanup();
            state = StreamState.closeInitial(state);
        }
    }

    @FunctionalInterface
    private interface FrameProcessor
    {
        boolean process(
            long traceId,
            int flags,
            long endSeq,
            DirectBufferEx extensionBuffer,
            int extensionOffset,
            int extensionLength,
            DirectBufferEx payloadBuffer,
            int payloadOffset,
            int payloadLength);
    }

    private final class HeldFrames
    {
        private static final int HEADER_LENGTH = 28;

        private int slot = BufferPool.NO_SLOT;
        private int limit;
        private int position;

        private boolean isEmpty()
        {
            return slot == BufferPool.NO_SLOT;
        }

        private boolean add(
            long streamId,
            long traceId,
            int flags,
            long endSeq,
            DirectBufferEx extensionBuffer,
            int extensionOffset,
            int extensionLength,
            DirectBufferEx payloadBuffer,
            int payloadOffset,
            int payloadLength)
        {
            final int next = bufferPool.reacquire(streamId, slot, limit + HEADER_LENGTH + extensionLength + payloadLength);
            final boolean added = next != BufferPool.NO_SLOT;

            if (added)
            {
                slot = next;

                final MutableDirectBufferEx buffer = bufferPool.buffer(slot);
                buffer.putInt(limit, flags);
                buffer.putLong(limit + 4, traceId);
                buffer.putLong(limit + 12, endSeq);
                buffer.putInt(limit + 20, extensionLength);
                buffer.putInt(limit + 24, payloadLength);
                buffer.putBytes(limit + HEADER_LENGTH, extensionBuffer, extensionOffset, extensionLength);
                buffer.putBytes(limit + HEADER_LENGTH + extensionLength, payloadBuffer, payloadOffset, payloadLength);
                limit += HEADER_LENGTH + extensionLength + payloadLength;
            }

            return added;
        }

        private void drain(
            FrameProcessor processor)
        {
            boolean progress = true;

            while (progress && !isEmpty() && position < limit)
            {
                final MutableDirectBufferEx buffer = bufferPool.buffer(slot);
                final int flags = buffer.getInt(position);
                final long traceId = buffer.getLong(position + 4);
                final long endSeq = buffer.getLong(position + 12);
                final int extensionLength = buffer.getInt(position + 20);
                final int payloadLength = buffer.getInt(position + 24);
                final int extensionOffset = position + HEADER_LENGTH;
                final int payloadOffset = extensionOffset + extensionLength;

                progress = processor.process(traceId, flags, endSeq, buffer, extensionOffset, extensionLength,
                    buffer, payloadOffset, payloadLength);

                if (progress)
                {
                    position = payloadOffset + payloadLength;
                }
            }

            if (position >= limit)
            {
                release();
            }
        }

        private void release()
        {
            if (!isEmpty())
            {
                bufferPool.release(slot);
                slot = BufferPool.NO_SLOT;
                limit = 0;
                position = 0;
            }
        }
    }

    private static final class UpstreamRetry
    {
        private final long cancelId;
        private final List<Outbound> outbounds;

        private UpstreamRetry(
            long cancelId,
            List<Outbound> outbounds)
        {
            this.cancelId = cancelId;
            this.outbounds = outbounds;
        }
    }

    private final class Outbound
    {
        private final Message message;
        private int packetId;
        private final IntConsumer acknowledged;
        private final long startNanos = System.nanoTime();
        private int offset;
        private long endSeq;

        private Outbound(
            Message message,
            int packetId,
            IntConsumer acknowledged)
        {
            this.message = message;
            this.packetId = packetId;
            this.acknowledged = acknowledged;
            message.retain();
        }

        private void complete()
        {
            reject(REASON_SUCCESS);
        }

        private void discard()
        {
            message.release();
        }

        private void reject(
            int reasonCode)
        {
            if (acknowledged != null)
            {
                acknowledged.accept(reasonCode);
            }

            message.release();
        }
    }

    private byte[] copy(
        Flyweight flyweight)
    {
        final byte[] bytes = new byte[flyweight.sizeof()];
        flyweight.buffer().getBytes(flyweight.offset(), bytes, 0, bytes.length);
        return bytes;
    }

    private static long redirectedId(
        long bindingId,
        long routedId)
    {
        return routedId != bindingId ? bindingId : 0L;
    }

    private MessageConsumer newStream(
        MessageConsumer sender,
        long originId,
        long routedId,
        long redirectedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        long affinity,
        Flyweight extension)
    {
        final BeginFW begin = beginRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(originId)
            .routedId(routedId)
            .streamId(streamId)
            .sequence(sequence)
            .acknowledge(acknowledge)
            .state(state)
            .maximum(maximum)
            .traceId(traceId)
            .authorization(authorization)
            .affinity(affinity)
            .redirectedId(redirectedId)
            .extension(extension.buffer(), extension.offset(), extension.sizeof())
            .build();

        final MessageConsumer receiver =
            streamFactory.newStream(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof(), sender);

        receiver.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());

        return receiver;
    }

    private void doBegin(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        long affinity,
        Flyweight extension)
    {
        final BeginFW begin = beginRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(originId)
            .routedId(routedId)
            .streamId(streamId)
            .sequence(sequence)
            .acknowledge(acknowledge)
            .state(state)
            .maximum(maximum)
            .traceId(traceId)
            .authorization(authorization)
            .affinity(affinity)
            .extension(extension.buffer(), extension.offset(), extension.sizeof())
            .build();

        receiver.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());
    }

    private void doData(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        long budgetId,
        int flags,
        int reserved,
        DirectBufferEx buffer,
        int index,
        int length,
        Flyweight extension)
    {
        final DataFW data = dataRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(originId)
            .routedId(routedId)
            .streamId(streamId)
            .sequence(sequence)
            .acknowledge(acknowledge)
            .state(state)
            .maximum(maximum)
            .traceId(traceId)
            .authorization(authorization)
            .flags(flags)
            .budgetId(budgetId)
            .reserved(reserved)
            .payload(buffer, index, length)
            .extension(extension.buffer(), extension.offset(), extension.sizeof())
            .build();

        receiver.accept(data.typeId(), data.buffer(), data.offset(), data.sizeof());
    }

    private void doFlush(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        long budgetId,
        Flyweight extension)
    {
        final FlushFW flush = flushRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(originId)
            .routedId(routedId)
            .streamId(streamId)
            .sequence(sequence)
            .acknowledge(acknowledge)
            .state(state)
            .maximum(maximum)
            .traceId(traceId)
            .authorization(authorization)
            .budgetId(budgetId)
            .reserved(0)
            .extension(extension.buffer(), extension.offset(), extension.sizeof())
            .build();

        receiver.accept(flush.typeId(), flush.buffer(), flush.offset(), flush.sizeof());
    }

    private void doEnd(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization)
    {
        final EndFW end = endRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(originId)
            .routedId(routedId)
            .streamId(streamId)
            .sequence(sequence)
            .acknowledge(acknowledge)
            .state(state)
            .maximum(maximum)
            .traceId(traceId)
            .authorization(authorization)
            .build();

        receiver.accept(end.typeId(), end.buffer(), end.offset(), end.sizeof());
    }

    private void doAbort(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization)
    {
        final AbortFW abort = abortRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(originId)
            .routedId(routedId)
            .streamId(streamId)
            .sequence(sequence)
            .acknowledge(acknowledge)
            .state(state)
            .maximum(maximum)
            .traceId(traceId)
            .authorization(authorization)
            .build();

        receiver.accept(abort.typeId(), abort.buffer(), abort.offset(), abort.sizeof());
    }

    private void doReset(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization)
    {
        doReset(receiver, originId, routedId, streamId, sequence, acknowledge, state, maximum, traceId, authorization,
            emptyRO);
    }

    private void doReset(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        Flyweight extension)
    {
        final ResetFW reset = resetRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(originId)
            .routedId(routedId)
            .streamId(streamId)
            .sequence(sequence)
            .acknowledge(acknowledge)
            .state(state)
            .maximum(maximum)
            .traceId(traceId)
            .authorization(authorization)
            .extension(extension.buffer(), extension.offset(), extension.sizeof())
            .build();

        receiver.accept(reset.typeId(), reset.buffer(), reset.offset(), reset.sizeof());
    }

    private void doWindow(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        long budgetId,
        int padding)
    {
        final WindowFW window = windowRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(originId)
            .routedId(routedId)
            .streamId(streamId)
            .sequence(sequence)
            .acknowledge(acknowledge)
            .state(state)
            .maximum(maximum)
            .traceId(traceId)
            .authorization(authorization)
            .budgetId(budgetId)
            .padding(padding)
            .build();

        receiver.accept(window.typeId(), window.buffer(), window.offset(), window.sizeof());
    }
}
