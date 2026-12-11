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
package io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream;

import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream.MqttKafkaPacketIds.NO_PACKET_ID;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream.MqttKafkaPacketIds.PUBLISH_SENT;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream.MqttKafkaPacketIds.PUBREL_PENDING;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttPublishFlags.DUP;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttPublishFlags.RETAIN;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttSubscribeFlags.NO_LOCAL;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttSubscribeFlags.RETAIN_AS_PUBLISHED;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttSubscribeFlags.SEND_RETAINED;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.concurrent.Signaler.NO_CANCEL_ID;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasFin;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasInit;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.LongFunction;
import java.util.function.LongUnaryOperator;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.agrona.BitUtil;
import org.agrona.collections.Int2ObjectHashMap;
import org.agrona.collections.IntArrayList;
import org.agrona.collections.Long2LongHashMap;
import org.agrona.collections.Long2ObjectHashMap;

import io.aklivity.zilla.config.binding.mqtt.kafka.MqttKafkaConditionKind;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.config.MqttKafkaRouteConfig;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfiguration;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.config.MqttKafkaBindingConfig;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.config.MqttKafkaHeaderHelper;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.Array32FW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaCapabilities;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaConditionFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaEvaluation;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaFilterFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaHeaderFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaHeadersFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaOffsetFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaOffsetType;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaSkip;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaValueFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaValueMatchFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttBinaryFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttPacketFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttPacketState;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttPayloadFormatFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttQoS;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttSharedRecordFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttSharedRecordV1FW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttSharedRecordVersion;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttSubscribeOffsetMetadataFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttSubscribeOutboundFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttSubscribeOutboundPacketV1FW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttSubscribeOutboundVersion;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttTopicFilterFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttUserPropertyFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.Varint32FW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.codec.MqttSubscribeMessageFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.ExtensionFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaFlushExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaMergedBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaMergedConsumerFlushExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaMergedDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaMergedFetchDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaMergedFlushExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaResetExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaShareAckType;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaShareAckTypeFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaShareDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaShareFlushExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttFlushExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttOffsetStateFlags;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttResetExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttServerCapabilities;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttSubscribeBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttSubscribeDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttSubscribeFlushExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;

public class MqttKafkaSubscribeFactory implements MqttKafkaStreamFactory
{
    private static final String MQTT_TYPE_NAME = "mqtt";
    private static final String KAFKA_TYPE_NAME = "kafka";
    private static final String GROUP_ID_DELIMITER = ":";
    private static final String GROUP_ID_SEPARATOR = ".";
    private static final char MQTT_SINGLE_LEVEL_WILDCARD = '+';
    private static final char MQTT_MULTI_LEVEL_WILDCARD = '#';
    private static final int MQTT_UTF8_STRING_MAX_LENGTH = 65535;
    private static final String MQTT_PARENT_LEVEL_WILDCARD_SUFFIX = "/#";
    private static final int NO_LOCAL_FLAG = 1 << NO_LOCAL.ordinal();
    private static final int SEND_RETAIN_FLAG = 1 << SEND_RETAINED.ordinal();
    private static final int RETAIN_FLAG = 1 << RETAIN.ordinal();
    private static final int RETAIN_AS_PUBLISHED_FLAG = 1 << RETAIN_AS_PUBLISHED.ordinal();
    private static final int SIGNAL_CONNECT_BOOTSTRAP_STREAM = 1;
    private static final OctetsFW EMPTY_OCTETS = new OctetsFW().wrap(new UnsafeBufferEx(new byte[0]), 0, 0);
    private static final String16FW EMPTY_STRING = new String16FW("");
    private static final int OFFSET_METADATA_VERSION = 2;
    private static final int MQTT_REASON_CODE_ERROR = 0x80;
    private static final int DUP_FLAG = 1 << DUP.ordinal();

    private final Clock clock;
    private final OctetsFW emptyRO = new OctetsFW().wrap(new UnsafeBufferEx(0L, 0), 0, 0);
    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final FlushFW flushRO = new FlushFW();

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();

    private final WindowFW windowRO = new WindowFW();
    private final ResetFW resetRO = new ResetFW();

    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final MqttSubscribeMessageFW.Builder mqttSubscribeMessageRW = new MqttSubscribeMessageFW.Builder();
    private final MqttSharedRecordFW.Builder sharedRecordRW = new MqttSharedRecordFW.Builder();
    private final MqttSubscribeOffsetMetadataFW.Builder mqttOffsetMetadataRW = new MqttSubscribeOffsetMetadataFW.Builder();
    private final MqttKafkaOffsetHex offsetHex = new MqttKafkaOffsetHex();

    private final ExtensionFW extensionRO = new ExtensionFW();
    private final MqttBeginExFW mqttBeginExRO = new MqttBeginExFW();
    private final MqttFlushExFW mqttFlushExRO = new MqttFlushExFW();
    private final KafkaBeginExFW kafkaBeginExRO = new KafkaBeginExFW();
    private final KafkaDataExFW kafkaDataExRO = new KafkaDataExFW();
    private final KafkaFlushExFW kafkaFlushExRO = new KafkaFlushExFW();
    private final KafkaResetExFW kafkaResetExRO = new KafkaResetExFW();
    private final KafkaHeaderFW kafkaHeaderRO = new KafkaHeaderFW();
    private final MqttSubscribeMessageFW mqttSubscribeMessageRO = new MqttSubscribeMessageFW();
    private final MqttSharedRecordFW sharedRecordRO = new MqttSharedRecordFW();
    private final MqttSubscribeOffsetMetadataFW mqttOffsetMetadataRO = new MqttSubscribeOffsetMetadataFW();
    private final MqttSubscribeOutboundFW mqttSubscribeOutboundRO = new MqttSubscribeOutboundFW();
    private final MqttSubscribeOutboundFW.Builder mqttSubscribeOutboundRW = new MqttSubscribeOutboundFW.Builder();
    private final Array32FW<MqttTopicFilterFW> mqttFiltersRO = new Array32FW<>(new MqttTopicFilterFW());

    private final MqttDataExFW.Builder mqttDataExRW = new MqttDataExFW.Builder();
    private final MqttFlushExFW.Builder mqttFlushExRW = new MqttFlushExFW.Builder();
    private final MqttResetExFW.Builder mqttResetExRW = new MqttResetExFW.Builder();

    private final KafkaBeginExFW.Builder kafkaBeginExRW = new KafkaBeginExFW.Builder();
    private final KafkaFlushExFW.Builder kafkaFlushExRW = new KafkaFlushExFW.Builder();
    private int dataDeferred;
    private OctetsFW dataKey;
    private int dataPacketId;
    private int dataQos;
    private int dataReplayFlags;
    private long dataFilters;
    private long dataExpireInterval;
    private KafkaProxy dataProxy;
    private KafkaMergedDataExFW dataKafkaEx;
    private OctetsFW dataPropertyName;
    private OctetsFW dataPropertyValue;
    private final Consumer<MqttSubscribeDataExFW.Builder> subscribeDataWriter;
    private final Consumer<MqttPayloadFormatFW.Builder> payloadFormatWriter;
    private final Consumer<MqttBinaryFW.Builder> correlationWriter;
    private final Consumer<MqttUserPropertyFW.Builder> propertyWriter;
    private int consumerProgressPartitionId;
    private long consumerProgressPartitionOffset;
    private String16FW consumerProgressMetadata;
    private long consumerProgressCorrelationId;
    private final Consumer<KafkaOffsetFW.Builder> consumerProgressWriter = p -> p
        .partitionId(consumerProgressPartitionId)
        .partitionOffset(consumerProgressPartitionOffset)
        .metadata(consumerProgressMetadata);
    private final Consumer<KafkaMergedConsumerFlushExFW.Builder> consumerFlushWriter = f -> f
        .progress(consumerProgressWriter)
        .correlationId(consumerProgressCorrelationId);
    private final Consumer<KafkaMergedFlushExFW.Builder> mergedConsumerProgressWriter = m -> m.consumer(consumerFlushWriter);
    private int shareAckPartitionId;
    private long shareAckPartitionOffset;
    private KafkaShareAckType shareAckType;
    private final Consumer<KafkaOffsetFW.Builder> shareAckPartitionWriter = p -> p
        .partitionId(shareAckPartitionId)
        .partitionOffset(shareAckPartitionOffset);
    private final Consumer<KafkaShareAckTypeFW.Builder> shareAckTypeWriter = t -> t.set(shareAckType);
    private final Consumer<KafkaShareFlushExFW.Builder> shareAckWriter = s -> s
        .partition(shareAckPartitionWriter)
        .type(shareAckTypeWriter);
    private final Array32FW.Builder<MqttTopicFilterFW.Builder, MqttTopicFilterFW> filtersRW =
        new Array32FW.Builder<>(new MqttTopicFilterFW.Builder(), new MqttTopicFilterFW());

    private final Array32FW.Builder<Varint32FW.Builder, Varint32FW> subscriptionIdsRW =
        new Array32FW.Builder<>(new Varint32FW.Builder(), new Varint32FW());

    private final MutableDirectBufferEx topicLevelBuffer = new UnsafeBufferEx(new byte[MQTT_UTF8_STRING_MAX_LENGTH]);
    private String filterPattern;
    private int topicLevelLength;
    private final Consumer<KafkaHeadersFW.Builder> filterHeadersWriter = this::writeFilterHeaders;
    private final Consumer<KafkaValueMatchFW.Builder> singleLevelSkipWriter = vi -> vi
        .skip(sb -> sb.set(KafkaSkip.SKIP));
    private final Consumer<KafkaValueMatchFW.Builder> multiLevelSkipWriter = vi -> vi
        .skip(sb -> sb.set(KafkaSkip.SKIP_MANY));
    private final Consumer<KafkaValueFW.Builder> topicLevelWriter = vb -> vb
        .length(topicLevelLength)
        .value(topicLevelBuffer, 0, topicLevelLength);
    private final Consumer<KafkaValueMatchFW.Builder> topicLevelValueWriter = vi -> vi.value(topicLevelWriter);

    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx extBuffer;
    private final MutableDirectBufferEx outboundBuffer;
    private final MutableDirectBufferEx subscriptionIdsBuffer;
    private final MutableDirectBufferEx filterBuffer;
    private final MutableDirectBufferEx offsetBuffer;
    private final MutableDirectBufferEx metadataBuffer;
    private final BindingHandler streamFactory;
    private final Signaler signaler;
    private final BufferPool bufferPool;
    private final LongUnaryOperator supplyInitialId;
    private final LongUnaryOperator supplyReplyId;
    private final Supplier<Long> supplyTraceId;
    private final int mqttTypeId;
    private final int kafkaTypeId;
    private final LongFunction<MqttKafkaBindingConfig> supplyBinding;
    private final MqttKafkaHeaderHelper helper;
    private final int reconnectDelay;
    private static final long NO_RESUME_OFFSET = -3L;
    private static final int OUTBOUND_HEADROOM = 256;
    private static final int SESSION_STATE_STORED_MASK = 1 << MqttServerCapabilities.SESSION_STATE_STORED.value();

    private final boolean bootstrapAvailable;
    private final boolean sessionStateStoreConfigured;
    private final Predicate<String> sessionStateStoredClient;
    private final List<KafkaMessagesBootstrap> bootstrapStreams;
    private final Int2ObjectHashMap<String16FW> qosNames;
    //TODO: rename
    private final Map<String, ClientHighWaterMarks> highWaterMarksByClient;
    private final String groupIdPrefixFormat;
    private final Function<Long, String> supplyNamespace;
    private final Function<Long, String> supplyLocalName;
    private final KafkaSharedDecoder decodeRecordInit = this::decodeRecordInit;
    private final KafkaSharedDecoder decodeRecordDeliver = this::decodeRecordDeliver;
    private final KafkaSharedDecoder decodeRecordSkip = this::decodeRecordSkip;
    private final KafkaSharedDecoder decodeRecordIgnore = this::decodeRecordIgnore;
    private final KafkaSharedDecoder decodeRecordRelease = this::decodeRecordRelease;
    private final KafkaSharedDecoder decodeRecordReleasing = this::decodeRecordReleasing;
    private final KafkaRecoveryDecoder decodeRecoveryInit = this::decodeRecoveryInit;
    private final KafkaRecoveryDecoder decodeRecoveryDeliver = this::decodeRecoveryDeliver;
    private final KafkaRecoveryDecoder decodeRecoveryIgnore = this::decodeRecoveryIgnore;

    private int reconnectAttempt;
    private String groupIdPrefix;

    public MqttKafkaSubscribeFactory(
        MqttKafkaConfiguration config,
        EngineContext context,
        LongFunction<MqttKafkaBindingConfig> supplyBinding,
        Predicate<String> sessionStateStoredClient)
    {
        this.clock = context.clock();
        this.mqttTypeId = context.supplyTypeId(MQTT_TYPE_NAME);
        this.kafkaTypeId = context.supplyTypeId(KAFKA_TYPE_NAME);
        this.writeBuffer = context.writeBuffer("write");
        this.extBuffer = context.writeBuffer("extension");
        this.outboundBuffer = context.writeBuffer("outbound");
        this.subscriptionIdsBuffer = context.writeBuffer("subscriptionIds");
        this.filterBuffer = context.writeBuffer("filter");
        this.offsetBuffer = context.writeBuffer("offset");
        this.metadataBuffer = context.writeBuffer("metadata");
        this.streamFactory = context.streamFactory();
        this.signaler = context.signaler();
        this.bufferPool = context.bufferPool();
        this.supplyInitialId = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.supplyTraceId = context::supplyTraceId;
        this.supplyBinding = supplyBinding;
        this.helper = new MqttKafkaHeaderHelper();
        this.bootstrapAvailable = config.bootstrapAvailable();
        this.sessionStateStoreConfigured = config.sessionStateStoreEnabled();
        this.sessionStateStoredClient = sessionStateStoredClient;
        this.reconnectDelay = config.bootstrapStreamReconnectDelay();
        this.bootstrapStreams = new ArrayList<>();
        this.qosNames = new Int2ObjectHashMap<>();
        this.highWaterMarksByClient = new HashMap<>();
        this.groupIdPrefixFormat = config.groupIdPrefixFormat();
        this.supplyNamespace = context::supplyNamespace;
        this.supplyLocalName = context::supplyLocalName;
        this.payloadFormatWriter = f -> f.set(helper.format);
        this.correlationWriter = c -> c.bytes(helper.correlation);
        this.propertyWriter = pi -> pi
            .key(dataPropertyName.buffer(), dataPropertyName.offset(), dataPropertyName.sizeof())
            .value(dataPropertyValue.buffer(), dataPropertyValue.offset(), dataPropertyValue.sizeof());
        this.subscribeDataWriter = b ->
        {
            b.deferred(dataDeferred);
            b.topic(dataKey.buffer(), dataKey.offset(), dataKey.sizeof());
            if (dataPacketId != NO_PACKET_ID)
            {
                b.packetId(dataPacketId);
                b.qos(dataQos);
            }

            final int matchedFlags = dataProxy.buildSubscriptionIds(dataFilters);
            final boolean retainAsPublished = (matchedFlags & RETAIN_AS_PUBLISHED_FLAG) != 0;
            b.flags((helper.retained && retainAsPublished ? RETAIN_FLAG : 0) | dataReplayFlags);
            b.subscriptionIds(subscriptionIdsRW.build());

            if (dataExpireInterval != -1)
            {
                b.expiryInterval((int) dataExpireInterval);
            }
            if (helper.contentType != null)
            {
                b.contentType(helper.contentType.buffer(), helper.contentType.offset(), helper.contentType.sizeof());
            }
            if (helper.format != null)
            {
                b.format(payloadFormatWriter);
            }
            if (helper.replyKey != null)
            {
                b.responseTopic(helper.replyKey.buffer(), helper.replyKey.offset(), helper.replyKey.sizeof());
            }
            if (helper.correlation != null)
            {
                b.correlation(correlationWriter);
            }

            final DirectBufferEx buffer = dataKafkaEx.buffer();
            final int limit = dataKafkaEx.limit();
            for (int index = 0; index < helper.userPropertiesOffsets.size(); index++)
            {
                final int o = helper.userPropertiesOffsets.getInt(index);
                final KafkaHeaderFW header = kafkaHeaderRO.wrap(buffer, o, limit);
                final OctetsFW value = header.value();
                if (value != null)
                {
                    dataPropertyName = header.name();
                    dataPropertyValue = value;
                    b.propertiesItem(propertyWriter);
                }
            }
        };
    }

    @Override
    public void onAttached(
        long bindingId)
    {
        if (bootstrapAvailable)
        {
            MqttKafkaBindingConfig binding = supplyBinding.apply(bindingId);
            List<MqttKafkaRouteConfig> bootstrap = binding.bootstrapRoutes();
            bootstrap.forEach(r ->
            {
                final KafkaMessagesBootstrap stream = new KafkaMessagesBootstrap(binding.id, r);
                bootstrapStreams.add(stream);
                stream.doKafkaBeginAt(clock.millis());
            });
        }
        this.qosNames.put(0, new String16FW("0"));
        this.qosNames.put(1, new String16FW("1"));
        this.qosNames.put(2, new String16FW("2"));
        this.groupIdPrefix =
            String.format(groupIdPrefixFormat, supplyNamespace.apply(bindingId), supplyLocalName.apply(bindingId));
    }

    @Override
    public void onDetached(
        long bindingId)
    {
        for (KafkaMessagesBootstrap stream : bootstrapStreams)
        {
            stream.doKafkaEnd(supplyTraceId.get(), 0);
        }
        bootstrapStreams.clear();
    }

    @Override
    public MessageConsumer newStream(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length,
        MessageConsumer mqtt)
    {
        final BeginFW begin = beginRO.wrap(buffer, index, index + length);
        final long originId = begin.originId();
        final long routedId = begin.routedId();
        final long initialId = begin.streamId();
        final long authorization = begin.authorization();
        final OctetsFW extension = begin.extension();
        final MqttBeginExFW mqttBeginEx = extension.get(mqttBeginExRO::tryWrap);

        assert mqttBeginEx.kind() == MqttBeginExFW.KIND_SUBSCRIBE;
        final MqttSubscribeBeginExFW mqttSubscribeBeginEx = mqttBeginEx.subscribe();

        final MqttKafkaBindingConfig binding = supplyBinding.apply(routedId);

        final List<MqttKafkaRouteConfig> routes = binding != null ?
            binding.resolveAll(authorization, mqttSubscribeBeginEx.filters()) : null;
        MessageConsumer newStream = null;

        if (routes != null && !routes.isEmpty())
        {
            if (!isShared(mqttSubscribeBeginEx.filters()))
            {
                newStream = new MqttSubscribeProxy(mqtt, originId, routedId, initialId, routes)::onMqttMessage;
            }
            else
            {
                newStream = new MqttSharedProxy(mqtt, originId, routedId, initialId, routes.get(0))::onMqttMessage;
            }
        }

        return newStream;
    }

    private final class MqttSubscribeProxy
    {
        private final MessageConsumer mqtt;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final Long2ObjectHashMap<KafkaMessagesProxy> messages;
        private final Long2LongHashMap messagesPerTopicKey;
        private KafkaRetainedProxy retained;
        private boolean sessionStateStored;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;
        private long replyBud;
        private int mqttSharedBudget;

        private final List<Subscription> retainedSubscriptions;
        private String16FW clientId;
        private ClientHighWaterMarks clientHighWaterMarks;
        private int qos;
        private boolean retainAvailable;
        private final Long2ObjectHashMap<Long2LongHashMap> resumeOffsetsByTopicKey = new Long2ObjectHashMap<>();
        private final Long2ObjectHashMap<Long2LongHashMap> deliveredOffsetsByTopicKey = new Long2ObjectHashMap<>();
        private final IntArrayList pubrelResendPacketIds = new IntArrayList();
        private final Long2ObjectHashMap<Int2ObjectHashMap<Long2LongHashMap>> unackedPacketIdsByTopicKey =
            new Long2ObjectHashMap<>();

        private MqttSubscribeProxy(
            MessageConsumer mqtt,
            long originId,
            long routedId,
            long initialId,
            List<MqttKafkaRouteConfig> routes)
        {
            this.mqtt = mqtt;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.retainedSubscriptions = new ArrayList<>();
            this.messagesPerTopicKey = new Long2LongHashMap(-1);
            this.messages = new Long2ObjectHashMap<>();
            routes.forEach(r ->
            {
                KafkaMessagesProxy messagesProxy = new KafkaMessagesProxy(routedId, r, this);
                messages.put(r.order, messagesProxy);
                messagesPerTopicKey.put(messagesProxy.topicKey, r.order);
            });
            final MqttKafkaRouteConfig retainedRoute = routes.get(0);
            this.retained = new KafkaRetainedProxy(routedId, retainedRoute.id, retainedRoute.retained, this);
        }

        private void onMqttMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onMqttBegin(begin);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onMqttFlush(flush);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onMqttData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onMqttEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onMqttAbort(abort);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onMqttReset(reset);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onMqttWindow(window);
                break;
            }
        }

        private void onMqttBegin(
            BeginFW begin)
        {
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();
            final long affinity = begin.affinity();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge >= initialAck;

            initialSeq = sequence;
            initialAck = acknowledge;
            state = StreamState.openingInitial(state);

            assert initialAck <= initialSeq;

            final OctetsFW extension = begin.extension();
            final MqttBeginExFW mqttBeginEx = extension.get(mqttBeginExRO::tryWrap);

            assert mqttBeginEx.kind() == MqttBeginExFW.KIND_SUBSCRIBE;
            final MqttSubscribeBeginExFW mqttSubscribeBeginEx = mqttBeginEx.subscribe();

            qos = mqttSubscribeBeginEx.qos();
            clientId = newString16FW(mqttSubscribeBeginEx.clientId());
            sessionStateStored = sessionStateStoreConfigured ||
                (mqttSubscribeBeginEx.capabilities() & SESSION_STATE_STORED_MASK) != 0;
            clientHighWaterMarks = highWaterMarksByClient.computeIfAbsent(clientId.asString(), ClientHighWaterMarks::new);
            clientHighWaterMarks.streams.add(this);

            final OctetsFW outbound = mqttSubscribeBeginEx.outbound();
            if (sessionStateStored && outbound != null)
            {
                onOutboundResumed(outbound);
            }

            Array32FW<MqttTopicFilterFW> filters = mqttSubscribeBeginEx.filters();
            filters.forEach(f -> retainAvailable |= (f.flags() & SEND_RETAIN_FLAG) != 0);

            final List<Subscription> retainedFilters = new ArrayList<>();
            if (retainAvailable)
            {
                filters.forEach(filter ->
                {
                    final boolean sendRetained = (filter.flags() & SEND_RETAIN_FLAG) != 0;
                    if (sendRetained)
                    {
                        retainedFilters.add(new Subscription(
                            (int) filter.subscriptionId(), newString16FW(filter.pattern()), filter.qos(), filter.flags()));
                    }
                });
            }
            if (retainAvailable && !retainedFilters.isEmpty())
            {
                retained.doKafkaBegin(traceId, authorization, affinity, retainedFilters);
            }
            messages.values().forEach(m -> m.doKafkaBegin(traceId, authorization, affinity, filters));
        }

        private void onOutboundResumed(
            OctetsFW outbound)
        {
            final MqttSubscribeOutboundFW resumed =
                mqttSubscribeOutboundRO.tryWrap(outbound.buffer(), outbound.offset(), outbound.limit());

            if (resumed != null)
            {
                resumed.outboundV1().partitions().forEach(p ->
                {
                    if (p.qos() == qos)
                    {
                        final long topicKey = topicKey(p.topic().asString());
                        resumeOffsetsByTopicKey
                            .computeIfAbsent(topicKey, t -> new Long2LongHashMap(NO_RESUME_OFFSET))
                            .put(p.partitionId(), p.nextOffset());
                        deliveredOffsetsByTopicKey
                            .computeIfAbsent(topicKey, t -> new Long2LongHashMap(NO_RESUME_OFFSET))
                            .put(p.partitionId(), p.nextOffset());
                    }
                });

                resumed.outboundV1().packets().forEach(p ->
                {
                    final String topicName = p.topic().asString();
                    final long topicKey = topicKey(topicName);
                    if (p.qos() == qos)
                    {
                        reservePacket(p, topicName);
                    }
                    final Long2LongHashMap resume = resumeOffsetsByTopicKey.get(topicKey);
                    if (p.qos() == qos && p.state() == PUBLISH_SENT && resume != null &&
                        !topicName.equals(retained.topic.asString()) &&
                        p.partitionOffset() < resume.get((long) p.partitionId()))
                    {
                        unackedPacketIdsByTopicKey
                            .computeIfAbsent(topicKey, t -> new Int2ObjectHashMap<>())
                            .computeIfAbsent(p.partitionId(), id -> new Long2LongHashMap(NO_PACKET_ID))
                            .put(p.partitionOffset(), p.packetId());
                    }
                });

                unackedPacketIdsByTopicKey.forEach((topicKey, byPartition) ->
                {
                    final Long2LongHashMap resume = resumeOffsetsByTopicKey.get(topicKey.longValue());
                    byPartition.forEach((partitionId, unacked) ->
                    {
                        final long partitionKey = partitionId.longValue();
                        unacked.keySet().forEach(offset ->
                            resume.put(partitionKey, Math.min(resume.get(partitionKey), offset)));
                    });
                });
            }
        }

        private void snapshotOutbound()
        {
            messages.values().forEach(m -> clientHighWaterMarks.topicNames.put(m.topicKey, m.topic.asString()));
            clientHighWaterMarks.topicNames.put(retained.topicKey, retained.topic.asString());

            if (qos > 0)
            {
                messages.values().forEach(m -> snapshotSentOffsets(m.topic, m.nextOffsets));
                snapshotSentOffsets(retained.topic, retained.nextOffsets);
            }
        }

        private void snapshotSentOffsets(
            String16FW topic,
            Long2LongHashMap nextOffsets)
        {
            final String topicName = topic.asString();
            nextOffsets.forEach((partitionId, nextOffset) ->
                clientHighWaterMarks.outbound.add(new OutboundPartition(qos, topicName, partitionId.intValue(), nextOffset)));
        }

        private void doMqttOutbound(
            long traceId,
            long authorization)
        {
            final MqttKafkaPacketIds inflight = clientHighWaterMarks.inflight;
            final int[] packetIds = inflight.packetIds();
            final List<OutboundPartition> partitions = clientHighWaterMarks.outbound;

            if (!partitions.isEmpty() || packetIds.length > 0)
            {
                final MqttSubscribeOutboundFW outbound = mqttSubscribeOutboundRW
                    .wrap(outboundBuffer, 0, outboundBuffer.capacity() - OUTBOUND_HEADROOM)
                    .kind(MqttSubscribeOutboundVersion.V1)
                    .outboundV1(v1 ->
                    {
                        partitions.forEach(p -> v1.partitionsItem(i -> i
                            .qos(p.qos)
                            .topic(p.topic)
                            .partitionId(p.partitionId)
                            .nextOffset(p.nextOffset)));
                        for (int packetId : packetIds)
                        {
                            v1.packetsItem(i -> i
                                .packetId(packetId)
                                .state(inflight.state(packetId))
                                .qos(inflight.qos(packetId))
                                .topic(clientHighWaterMarks.topicNames.get(inflight.topicKey(packetId)))
                                .partitionId(inflight.partitionId(packetId))
                                .partitionOffset(inflight.offset(packetId)));
                        }
                    })
                    .build();

                final Flyweight mqttSubscribeFlushEx = mqttFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(mqttTypeId)
                    .subscribe(b -> b.outbound(o -> o.set(outbound.buffer(), outbound.offset(), outbound.sizeof())))
                    .build();

                doMqttFlush(traceId, authorization, 0, 0, mqttSubscribeFlushEx);
                partitions.clear();
            }
        }

        private Long2LongHashMap resumeOffsets(
            long topicKey)
        {
            return resumeOffsetsByTopicKey.get(topicKey);
        }

        private long topicKey(
            String topicName)
        {
            return System.identityHashCode(topicName.intern());
        }

        private void reservePacket(
            MqttSubscribeOutboundPacketV1FW packet,
            String topicName)
        {
            final long topicKey = topicKey(topicName);
            final MqttKafkaPacketIds inflight = clientHighWaterMarks.inflight;

            clientHighWaterMarks.topicNames.put(topicKey, topicName);
            inflight.reserve(packet.packetId(), topicKey, packet.partitionId(), packet.partitionOffset(), qos);

            if (packet.state() == PUBREL_PENDING)
            {
                inflight.pubrelPending(packet.packetId());
                pubrelResendPacketIds.addInt(packet.packetId());
            }
        }

        private void doMqttPubrelResend(
            long traceId,
            long authorization)
        {
            for (int i = 0; i < pubrelResendPacketIds.size(); i++)
            {
                final int packetId = pubrelResendPacketIds.getInt(i);
                final Flyweight mqttSubscribeFlushEx = mqttFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(mqttTypeId)
                    .subscribe(b -> b.packetId(packetId)).build();
                doMqttFlush(traceId, authorization, 0, 0, mqttSubscribeFlushEx);
            }
            pubrelResendPacketIds.clear();
        }

        private int unackedPacketId(
            long topicKey,
            int partitionId,
            long offset)
        {
            final Int2ObjectHashMap<Long2LongHashMap> byPartition = unackedPacketIdsByTopicKey.get(topicKey);
            final Long2LongHashMap unacked = byPartition != null ? byPartition.get(partitionId) : null;

            return unacked != null ? (int) unacked.get(offset) : NO_PACKET_ID;
        }

        private boolean deliveredBeforeResume(
            long topicKey,
            int partitionId,
            long offset)
        {
            final Long2LongHashMap delivered = deliveredOffsetsByTopicKey.get(topicKey);

            return delivered != null && offset < delivered.get(partitionId);
        }

        private boolean resumeStale(
            long topicKey,
            KafkaMergedBeginExFW kafkaMergedBeginEx)
        {
            final Long2LongHashMap resume = resumeOffsets(topicKey);
            final boolean stale = resume != null &&
                kafkaMergedBeginEx.partitions().anyMatch(p -> staleResumeOffset(resume, p));

            if (stale)
            {
                deliveredOffsetsByTopicKey.remove(topicKey);
                unackedPacketIdsByTopicKey.remove(topicKey);
                kafkaMergedBeginEx.partitions().forEach(p ->
                {
                    if (staleResumeOffset(resume, p))
                    {
                        resume.put(p.partitionId(), KafkaOffsetType.HISTORICAL.value());
                    }
                });
            }

            return stale;
        }

        private boolean staleResumeOffset(
            Long2LongHashMap resume,
            KafkaOffsetFW partition)
        {
            return resume.get(partition.partitionId()) > partition.latestOffset() + 1;
        }

        private void reopenRetained(
            KafkaRetainedProxy stale,
            long traceId,
            long authorization,
            long affinity)
        {
            retainedSubscriptions.removeAll(stale.beginFilters);
            retained = new KafkaRetainedProxy(stale.originId, stale.routedId, stale.topic, this);
            retained.doKafkaBegin(traceId, authorization, affinity, stale.beginFilters);
        }

        private void reopenMessages(
            KafkaMessagesProxy stale,
            long traceId,
            long authorization,
            long affinity)
        {
            final KafkaMessagesProxy replacement = new KafkaMessagesProxy(stale.originId, stale.routeConfig, this);
            messages.put(stale.routeConfig.order, replacement);
            replacement.doKafkaBegin(traceId, authorization, affinity,
                mqttFiltersRO.wrap(new UnsafeBufferEx(stale.beginFilters), 0, stale.beginFilters.length));
        }

        private void onMqttFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final long traceId = flush.traceId();
            final long authorization = flush.authorization();
            final long budgetId = flush.budgetId();
            final int reserved = flush.reserved();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge >= initialAck;

            initialSeq = sequence;

            assert initialAck <= initialSeq;

            final MqttKafkaBindingConfig binding = supplyBinding.apply(routedId);

            final OctetsFW extension = flush.extension();
            final MqttFlushExFW mqttFlushEx = extension.get(mqttFlushExRO::tryWrap);

            assert mqttFlushEx.kind() == MqttFlushExFW.KIND_SUBSCRIBE;
            final MqttSubscribeFlushExFW mqttSubscribeFlushEx = mqttFlushEx.subscribe();

            final Array32FW<MqttTopicFilterFW> filters = mqttSubscribeFlushEx.filters();

            final int packetId = mqttSubscribeFlushEx.packetId();

            if (!StreamState.replyClosed(state))
            {
                if (!filters.isEmpty())
                {
                    final List<MqttKafkaRouteConfig> routes = binding != null ?
                        binding.resolveAll(authorization, filters) : null;
                    onFiltersChanged(traceId, authorization, budgetId, reserved, filters, routes);
                }
                else if (packetId > 0)
                {
                    onMessageAcked(traceId, authorization, budgetId, reserved, packetId, mqttSubscribeFlushEx);
                }
            }
        }

        private void onMessageAcked(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int packetId,
            MqttSubscribeFlushExFW mqttSubscribeFlushEx)
        {
            final int qos = mqttSubscribeFlushEx.qos();
            final MqttOffsetStateFlags state = MqttOffsetStateFlags.valueOf(mqttSubscribeFlushEx.state());

            if (sessionStateStored)
            {
                onMessageAckedStored(traceId, authorization, packetId, state);
            }
            else
            {
                onMessageAckedCommitted(traceId, authorization, budgetId, reserved, packetId, qos, state);
            }
        }

        private void onMessageAckedStored(
            long traceId,
            long authorization,
            int packetId,
            MqttOffsetStateFlags state)
        {
            if (state == MqttOffsetStateFlags.INCOMPLETE)
            {
                clientHighWaterMarks.inflight.pubrelPending(packetId);

                final Flyweight mqttSubscribeFlushEx = mqttFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(mqttTypeId)
                    .subscribe(b -> b.packetId(packetId)).build();
                doMqttFlush(traceId, authorization, 0, 0, mqttSubscribeFlushEx);
            }
            else
            {
                final long topicKey = clientHighWaterMarks.inflight.topicKey(packetId);
                clientHighWaterMarks.inflight.release(packetId);

                if (messagesPerTopicKey.get(topicKey) == -1L)
                {
                    retained.onMessageCompleted(traceId, authorization);
                }
            }
        }

        private void onMessageAckedCommitted(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int packetId,
            int qos,
            MqttOffsetStateFlags state)
        {
            final MqttKafkaPacketIds inflight = clientHighWaterMarks.inflight;
            final long topicKey = inflight.topicKey(packetId);
            final int partitionId = inflight.partitionId(packetId);
            final long partitionOffset = inflight.offset(packetId);

            if (state != MqttOffsetStateFlags.INCOMPLETE)
            {
                inflight.release(packetId);
            }

            final long topicPartitionKey = topicPartitionKey(topicKey, partitionId);
            final long messagesId = messagesPerTopicKey.get(topicKey);

            final OffsetHighWaterMark highWaterMark = clientHighWaterMarks.marks.get(topicPartitionKey);

            final KafkaProxy proxy = messagesId != -1 ? messages.get(messagesId) : retained;

            if (!highWaterMark.awaitingAcknowledge(partitionOffset))
            {
                proxy.doKafkaConsumerFlush(traceId, authorization, budgetId, reserved,
                    partitionId, partitionOffset, qos, state, packetId);
            }
            else if (highWaterMark.nextAcknowledge(partitionOffset))
            {
                highWaterMark.acknowledge(partitionOffset);
                proxy.doKafkaConsumerFlush(traceId, authorization, budgetId, reserved,
                    partitionId, partitionOffset, qos, state, packetId);
                commitDeferredOffsets(traceId, authorization, budgetId, reserved, highWaterMark);
            }
            else
            {
                highWaterMark.deferOffsetCommit(
                    new OffsetCommit(new PartitionOffset(topicKey, partitionId, partitionOffset), qos, state, packetId),
                    proxy);
            }
        }

        private void onFiltersChanged(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            Array32FW<MqttTopicFilterFW> filters,
            List<MqttKafkaRouteConfig> routes)
        {
            if (routes != null)
            {
                routes.forEach(r ->
                {
                    final long routeOrder = r.order;
                    if (!messages.containsKey(routeOrder))
                    {
                        KafkaMessagesProxy messagesProxy = new KafkaMessagesProxy(routedId, r, this);
                        messages.put(routeOrder, messagesProxy);
                        messagesPerTopicKey.put(messagesProxy.topicKey, r.order);
                        messagesProxy.doKafkaBegin(traceId, authorization, 0, filters);
                    }
                    else
                    {
                        messages.get(routeOrder).doKafkaFlush(traceId, authorization, budgetId, reserved, qos, filters);
                    }
                });
            }

            if (retainAvailable)
            {
                final List<Subscription> retainedFilters = new ArrayList<>();
                filters.forEach(filter ->
                {
                    final boolean sendRetained = (filter.flags() & SEND_RETAIN_FLAG) != 0;
                    if (sendRetained)
                    {
                        retainedFilters.add(new Subscription((int) filter.subscriptionId(),
                            newString16FW(filter.pattern()), filter.qos(), filter.flags()));
                    }
                });

                retainedSubscriptions.removeIf(rf -> !filters.anyMatch(f -> f.pattern().equals(rf.filter)));
                if (!retainedFilters.isEmpty())
                {
                    if (StreamState.initialOpened(retained.state) && !StreamState.initialClosed(retained.state))
                    {
                        retained.doKafkaFlush(traceId, authorization, budgetId, reserved, qos, retainedFilters);
                    }
                    else
                    {
                        final List<Subscription> newRetainedFilters = new ArrayList<>();
                        retainedFilters.forEach(subscription ->
                        {
                            if (!retainedSubscriptions.contains(subscription))
                            {
                                newRetainedFilters.add(subscription);
                            }
                        });
                        retained.doKafkaBegin(traceId, authorization, 0, newRetainedFilters);
                    }
                }
            }
        }

        private void onMqttData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence;

            assert initialAck <= initialSeq;

            doMqttReset(traceId);

            messages.values().forEach(m -> m.doKafkaAbort(traceId, authorization));
            messages.clear();
            if (retainAvailable)
            {
                retained.doKafkaAbort(traceId, authorization);
            }
        }

        private void onMqttEnd(
            EndFW end)
        {
            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();
            final long traceId = end.traceId();
            final long authorization = end.authorization();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence;
            state = StreamState.closeInitial(state);

            assert initialAck <= initialSeq;

            if (sessionStateStored)
            {
                snapshotOutbound();
            }

            if (releaseHighWaterMarks())
            {
                clientHighWaterMarks.outboundReply = this;
            }

            messages.values().forEach(m -> m.doKafkaEnd(traceId, authorization));
            messages.clear();
            if (retainAvailable)
            {
                retained.doKafkaEnd(traceId, authorization);
            }
        }

        private void onMqttAbort(
            AbortFW abort)
        {
            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence;
            state = StreamState.closeInitial(state);

            assert initialAck <= initialSeq;

            if (sessionStateStored)
            {
                snapshotOutbound();

                if (releaseHighWaterMarks())
                {
                    clientHighWaterMarks.outboundReply = this;
                }
            }
            else
            {
                releaseHighWaterMarks();
            }

            messages.values().forEach(m -> m.doKafkaAbort(traceId, authorization));
            messages.clear();
            if (retainAvailable)
            {
                retained.doKafkaAbort(traceId, authorization);
            }

            if (sessionStateStored)
            {
                doMqttEnd(traceId, authorization);
            }
        }

        private void onMqttReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final int maximum = reset.maximum();
            final long traceId = reset.traceId();

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

            replyAck = acknowledge;
            replyMax = maximum;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            releaseHighWaterMarks();
            messages.values().forEach(m -> m.doKafkaReset(traceId));
            messages.clear();
            if (retainAvailable)
            {
                retained.doKafkaReset(traceId);
            }
        }

        private void onMqttWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();
            final long authorization = window.authorization();
            final long budgetId = window.budgetId();
            final int padding = window.padding();
            final int capabilities = window.capabilities();

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

            replyAck = acknowledge;
            replyMax = maximum;
            replyPad = padding;
            state = StreamState.openReply(state);
            this.replyBud = window.budgetId();

            assert replyAck <= replySeq;

            mqttSharedBudget = replyMax - (int)(replySeq - replyAck);

            doMqttPubrelResend(traceId, authorization);

            if (retainAvailable)
            {
                retained.doKafkaWindow(traceId, authorization, budgetId, padding, capabilities);
            }

            for (KafkaMessagesProxy m : messages.values())
            {
                m.flushDataIfNecessary(traceId, authorization, budgetId);
            }

            for (KafkaMessagesProxy m : messages.values())
            {
                m.doKafkaWindow(traceId, authorization, budgetId, padding, capabilities);
            }
        }

        private void doMqttBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            if (!StreamState.replyOpening(state))
            {
                state = StreamState.openingReply(state);

                doBegin(mqtt, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, affinity);
            }
        }

        private void doMqttData(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int flags,
            OctetsFW payload,
            Flyweight extension)
        {
            doData(mqtt, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, flags, reserved, payload, extension);

            replySeq += reserved;

            assert replySeq <= replyAck + replyMax;
        }

        private void doMqttFlush(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            Flyweight extension)
        {
            doFlush(mqtt, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, reserved, extension);
        }

        private void doMqttFlush(
            long traceId,
            long authorization,
            long budgetId,
            int reserved)
        {
            doFlush(mqtt, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, reserved, emptyRO);
        }

        private void doMqttAbort(
            long traceId,
            long authorization)
        {
            releaseHighWaterMarks();

            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doAbort(mqtt, originId, routedId, replyId, replySeq, replyAck,
                    StreamState.closeReply(StreamState.abortingReply(state)), replyMax, traceId, authorization);
            }
        }

        private void doMqttEnd(
            long traceId,
            long authorization)
        {
            final boolean last = releaseHighWaterMarks();

            if (!StreamState.replyClosed(state))
            {
                if (sessionStateStored && (last || clientHighWaterMarks.outboundReply == this))
                {
                    clientHighWaterMarks.outboundReply = null;
                    doMqttOutbound(traceId, authorization);
                }

                state = StreamState.closeReply(state);

                doEnd(mqtt, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization);
            }
        }

        private void doMqttWindow(
            long authorization,
            long traceId,
            long budgetId,
            int padding,
            int capabilities)
        {
            doWindow(mqtt, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, budgetId, padding, 0, capabilities);
        }

        private void doMqttReset(
            long traceId)
        {
            releaseHighWaterMarks();

            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doReset(mqtt, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax, traceId);
            }
        }

        private boolean releaseHighWaterMarks()
        {
            boolean last = false;

            if (clientHighWaterMarks != null)
            {
                last = clientHighWaterMarks.streams.remove(this) && clientHighWaterMarks.streams.isEmpty();
                if (clientHighWaterMarks.unused() &&
                    highWaterMarksByClient.get(clientHighWaterMarks.clientId) == clientHighWaterMarks)
                {
                    highWaterMarksByClient.remove(clientHighWaterMarks.clientId);
                }
            }

            return last;
        }

        private void commitDeferredOffsets(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            OffsetHighWaterMark highWaterMark)
        {
            DeferredOffsetCommit deferredOffsetCommit = highWaterMark.nextDeferred();

            while (deferredOffsetCommit != null)
            {
                deferredOffsetCommit.commit(traceId, authorization, budgetId, reserved);
                highWaterMark.acknowledge(deferredOffsetCommit.partitionOffset.offset);
                deferredOffsetCommit = highWaterMark.nextDeferred();
            }
        }

        public int replyPendingAck()
        {
            return (int)(replySeq - replyAck);
        }

        private int replyWindow()
        {
            return replyMax - replyPendingAck();
        }
    }

    private final class KafkaMessagesBootstrap
    {
        private final String16FW topic;
        private MessageConsumer kafka;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;
        private long reconnectAt;

        private KafkaMessagesBootstrap(
            long originId,
            MqttKafkaRouteConfig route)
        {
            this.originId = originId;
            this.routedId = route.id;
            this.topic = route.with.resolveMessages();
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
        }

        private void onKafkaMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onKafkaBegin(begin);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onKafkaEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onKafkaAbort(abort);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onKafkaReset(reset);
                break;
            }
        }

        private void onKafkaBegin(
            BeginFW begin)
        {
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();
            final int maximum = begin.maximum();
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge >= replyAck;

            replySeq = sequence;
            replyAck = acknowledge;
            replyMax = maximum;
            state = StreamState.openingReply(state);

            assert replyAck <= replySeq;

            doKafkaWindow(traceId, authorization, 0, 0, 0);
        }

        private void onKafkaEnd(
            EndFW end)
        {
            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();
            final long traceId = end.traceId();
            final long authorization = end.authorization();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            doKafkaEnd(traceId, authorization);

            if (reconnectDelay != 0)
            {
                if (reconnectAt != NO_CANCEL_ID)
                {
                    signaler.cancel(reconnectAt);
                }

                reconnectAt = signaler.signalAt(
                    clock.millis() + SECONDS.toMillis(reconnectDelay),
                    SIGNAL_CONNECT_BOOTSTRAP_STREAM,
                    this::onSignalConnectBootstrapStream);
            }
        }

        private void onKafkaAbort(
            AbortFW abort)
        {
            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            doKafkaAbort(traceId, authorization);

            if (reconnectDelay != 0)
            {
                if (reconnectAt != NO_CANCEL_ID)
                {
                    signaler.cancel(reconnectAt);
                }

                reconnectAt = signaler.signalAt(
                    clock.millis() + SECONDS.toMillis(reconnectDelay),
                    SIGNAL_CONNECT_BOOTSTRAP_STREAM,
                    this::onSignalConnectBootstrapStream);
            }
        }

        private void onKafkaReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();

            assert acknowledge <= sequence;

            if (reconnectDelay != 0)
            {
                if (reconnectAt != NO_CANCEL_ID)
                {
                    signaler.cancel(reconnectAt);
                }

                reconnectAt = signaler.signalAt(
                    clock.millis() + Math.min(50 << reconnectAttempt++, SECONDS.toMillis(reconnectDelay)),
                    SIGNAL_CONNECT_BOOTSTRAP_STREAM,
                    this::onSignalConnectBootstrapStream);
            }
        }

        private void doKafkaBeginAt(
            long timeMillis)
        {
            this.reconnectAt = signaler.signalAt(
                timeMillis,
                SIGNAL_CONNECT_BOOTSTRAP_STREAM,
                this::onSignalConnectBootstrapStream);
        }

        private void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            reconnectAttempt = 0;
            state = StreamState.openingInitial(state);

            kafka = newKafkaBootstrapStream(this::onKafkaMessage, originId, routedId, initialId, initialSeq, initialAck,
                state,
                initialMax, traceId, authorization, affinity, topic);
        }

        private void doKafkaEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doEnd(kafka, originId, routedId, initialId, 0, 0, state, 0, traceId, authorization);

                signaler.cancel(reconnectAt);
                reconnectAt = NO_CANCEL_ID;
            }
        }

        private void doKafkaAbort(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doAbort(kafka, originId, routedId, initialId, 0, 0,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), 0, traceId, authorization);
            }
        }

        private void doKafkaWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding,
            int capabilities)
        {
            replyMax = 8192;

            state = StreamState.openReply(state);

            doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, padding, 0, capabilities);
        }

        private void onSignalConnectBootstrapStream(
            int signalId)
        {
            assert signalId == SIGNAL_CONNECT_BOOTSTRAP_STREAM;

            this.reconnectAt = NO_CANCEL_ID;
            doKafkaBegin(supplyTraceId.get(), 0, 0);
        }
    }

    abstract class KafkaProxy
    {
        protected final IntArrayList subscriptionIds = new IntArrayList();
        protected final IntArrayList subscriptionFlags = new IntArrayList();

        protected final void addSubscription(
            String pattern,
            int subscriptionId,
            int flags)
        {
            forEachAlternative(pattern, alternative ->
            {
                subscriptionIds.add(subscriptionId);
                subscriptionFlags.add(flags);
            });
        }

        protected final int buildSubscriptionIds(
            long filters)
        {
            int matchedFlags = 0;
            subscriptionIdsRW.wrap(subscriptionIdsBuffer, 0, subscriptionIdsBuffer.capacity());
            for (int i = 0; i < subscriptionIds.size(); i++)
            {
                if (((filters >> i) & 1) == 1)
                {
                    matchedFlags |= subscriptionFlags.getInt(i);
                    final int subscriptionId = subscriptionIds.getInt(i);
                    if (!matchedSubscriptionId(filters, i, subscriptionId))
                    {
                        subscriptionIdsRW.item(si -> si.set(subscriptionId));
                    }
                }
            }
            return matchedFlags;
        }

        private boolean matchedSubscriptionId(
            long filters,
            int index,
            int subscriptionId)
        {
            boolean matched = false;
            for (int i = 0; i < index && !matched; i++)
            {
                matched = ((filters >> i) & 1) == 1 && subscriptionIds.getInt(i) == subscriptionId;
            }
            return matched;
        }

        abstract void doKafkaConsumerFlush(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int partitionId,
            long partitionOffset,
            int qos,
            MqttOffsetStateFlags state,
            int packetId);
    }

    final class KafkaMessagesProxy extends  KafkaProxy
    {
        private final String16FW topic;
        private final long topicKey;
        private MessageConsumer kafka;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final Int2ObjectHashMap<IntArrayList> incompletePacketIds;
        private final MqttKafkaRouteConfig routeConfig;
        private final MqttSubscribeProxy mqtt;

        private int dataSlot = NO_SLOT;
        private int messageSlotLimit;
        private int messageSlotOffset;
        private int messageSlotReserved;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;
        private boolean expiredMessage;
        private byte[] beginFilters;
        private final Long2LongHashMap nextOffsets = new Long2LongHashMap(NO_RESUME_OFFSET);

        private long startOffset(
            Long2LongHashMap resume,
            KafkaOffsetFW partition)
        {
            final long stored = resume != null ? resume.get(partition.partitionId()) : NO_RESUME_OFFSET;

            return stored != NO_RESUME_OFFSET ? stored : partition.latestOffset() + 1;
        }

        private KafkaMessagesProxy(
            long originId,
            MqttKafkaRouteConfig route,
            MqttSubscribeProxy mqtt)
        {
            this.originId = originId;
            this.routedId = route.id;
            this.topic = route.with.resolveMessages();
            this.topicKey = System.identityHashCode(topic.asString().intern());
            this.routeConfig = route;
            this.mqtt = mqtt;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.incompletePacketIds = new Int2ObjectHashMap<>();
        }

        private void onKafkaMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onKafkaBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onKafkaData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onKafkaEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onKafkaAbort(abort);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onKafkaFlush(flush);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onKafkaWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onKafkaReset(reset);
                break;
            }
        }

        private void onKafkaBegin(
            BeginFW begin)
        {
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();
            final int maximum = begin.maximum();
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();
            final long affinity = begin.affinity();
            final OctetsFW extension = begin.extension();
            final ExtensionFW beginEx = extension.get(extensionRO::tryWrap);
            final KafkaBeginExFW kafkaBeginEx =
                beginEx != null && beginEx.typeId() == kafkaTypeId ? extension.get(kafkaBeginExRO::tryWrap) : null;
            final KafkaMergedBeginExFW kafkaMergedBeginEx =
                kafkaBeginEx != null && kafkaBeginEx.kind() == KafkaDataExFW.KIND_MERGED ? kafkaBeginEx.merged() : null;

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge >= replyAck;

            replySeq = sequence;
            replyAck = acknowledge;
            replyMax = maximum;
            state = StreamState.openingReply(state);

            assert replyAck <= replySeq;

            if (kafkaMergedBeginEx != null && mqtt.resumeStale(topicKey, kafkaMergedBeginEx))
            {
                doKafkaReplaced(traceId, authorization);
                mqtt.reopenMessages(this, traceId, authorization, affinity);
            }
            else
            {
                if (kafkaMergedBeginEx != null && mqtt.sessionStateStored && mqtt.qos > 0)
                {
                    final Long2LongHashMap resume = mqtt.resumeOffsets(topicKey);
                    kafkaMergedBeginEx.partitions().forEach(p ->
                        nextOffsets.put(p.partitionId(), startOffset(resume, p)));
                }

                if (kafkaMergedBeginEx != null && !mqtt.sessionStateStored)
                {
                    kafkaMergedBeginEx.partitions().forEach(p ->
                    {
                        final String16FW metadata = p.metadata();
                        if (mqtt.qos == MqttQoS.EXACTLY_ONCE.value() && metadata != null && metadata.length() > 0)
                        {
                            final IntArrayList packetIds = stringToOffsetMetadataList(metadata);
                            incompletePacketIds.put(p.partitionId(), packetIds);
                            packetIds.forEach(id -> mqtt.clientHighWaterMarks.inflight.reserve(id,
                                topicKey, p.partitionId(), p.partitionOffset()));
                        }
                        mqtt.clientHighWaterMarks.marks.put(topicPartitionKey(topicKey, p.partitionId()),
                            new OffsetHighWaterMark());
                    });
                }

                mqtt.doMqttBegin(traceId, authorization, affinity);
                doKafkaWindow(traceId, authorization, mqtt.replyBud, mqtt.replyPad, 0);
            }
        }

        private void onKafkaData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final long budgetId = data.budgetId();
            final int reserved = data.reserved();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            sendData:
            if (replySeq > replyAck + replyMax)
            {
                doKafkaReset(traceId);
                mqtt.doMqttAbort(traceId, authorization);
            }
            else
            {
                final int flags = data.flags();
                final int length = data.length();
                final OctetsFW payload = data.payload();
                final OctetsFW extension = data.extension();
                final ExtensionFW dataEx = extension.get(extensionRO::tryWrap);
                final KafkaDataExFW kafkaDataEx =
                    dataEx != null && dataEx.typeId() == kafkaTypeId ? extension.get(kafkaDataExRO::tryWrap) : null;
                final KafkaMergedDataExFW kafkaMergedDataEx =
                    kafkaDataEx != null && kafkaDataEx.kind() == KafkaDataExFW.KIND_MERGED ? kafkaDataEx.merged() : null;
                final OctetsFW key = kafkaMergedDataEx != null ? kafkaMergedDataEx.fetch().key().value() : null;
                final long filters = kafkaMergedDataEx != null ? kafkaMergedDataEx.fetch().filters() : 0;
                final KafkaOffsetFW partition = kafkaMergedDataEx != null ? kafkaMergedDataEx.fetch().partition() : null;
                final long timestamp = kafkaMergedDataEx != null ? kafkaMergedDataEx.fetch().timestamp() : 0;
                final int deferred = kafkaMergedDataEx != null ? kafkaMergedDataEx.fetch().deferred() : 0;

                Flyweight mqttSubscribeDataEx = EMPTY_OCTETS;
                if (hasInit(flags) && key != null)
                {
                    helper.visit(kafkaMergedDataEx);

                    long expireInterval;
                    if (helper.timeout != -1)
                    {
                        final long remainingMillis = timestamp + TimeUnit.SECONDS.toMillis(helper.timeout) - clock.millis();
                        if (remainingMillis < 0)
                        {
                            expiredMessage = !hasFin(flags);
                            break sendData;
                        }
                        expireInterval = TimeUnit.MILLISECONDS.toSeconds(remainingMillis);
                    }
                    else
                    {
                        expireInterval = helper.timeout;
                    }

                    final int messageQos = helper.qos != -1 ? helper.qos : MqttQoS.AT_MOST_ONCE.value();
                    final boolean acknowledged = messageQos >= MqttQoS.AT_LEAST_ONCE.value();
                    final boolean replayable = acknowledged && mqtt.sessionStateStored && mqtt.qos > 0;
                    final int unackedPacketId = replayable ?
                        mqtt.unackedPacketId(topicKey, partition.partitionId(), partition.partitionOffset()) : NO_PACKET_ID;

                    if (replayable && unackedPacketId == NO_PACKET_ID &&
                        mqtt.deliveredBeforeResume(topicKey, partition.partitionId(), partition.partitionOffset()))
                    {
                        nextOffsets.put(partition.partitionId(), partition.partitionOffset() + 1);
                        expiredMessage = !hasFin(flags);
                        break sendData;
                    }

                    final int packetId;
                    if (unackedPacketId != NO_PACKET_ID)
                    {
                        mqtt.clientHighWaterMarks.inflight.reserve(unackedPacketId,
                            topicKey, partition.partitionId(), partition.partitionOffset(), messageQos);
                        packetId = unackedPacketId;
                    }
                    else
                    {
                        packetId = acknowledged ?
                            mqtt.clientHighWaterMarks.inflight.allocate(
                                topicKey, partition.partitionId(), partition.partitionOffset(), messageQos) :
                            NO_PACKET_ID;
                    }

                    if (acknowledged && packetId == NO_PACKET_ID)
                    {
                        doKafkaReset(traceId);
                        mqtt.doMqttAbort(traceId, authorization);
                        break sendData;
                    }

                    if (acknowledged && !mqtt.sessionStateStored)
                    {
                        final OffsetHighWaterMark highWaterMark = mqtt.clientHighWaterMarks.marks.get(
                            topicPartitionKey(topicKey, partition.partitionId()));
                        highWaterMark.awaitAcknowledge(partition.partitionOffset());
                    }

                    if (mqtt.sessionStateStored && mqtt.qos > 0)
                    {
                        nextOffsets.put(partition.partitionId(), partition.partitionOffset() + 1);
                    }

                    dataDeferred = deferred;
                    dataKey = key;
                    dataPacketId = packetId;
                    dataQos = messageQos;
                    dataReplayFlags = unackedPacketId != NO_PACKET_ID ? DUP_FLAG : 0;
                    dataFilters = filters;
                    dataExpireInterval = expireInterval;
                    dataProxy = this;
                    dataKafkaEx = kafkaMergedDataEx;

                    mqttSubscribeDataEx = mqttDataExRW.wrap(extBuffer, 0, extBuffer.capacity())
                        .typeId(mqttTypeId)
                        .subscribe(subscribeDataWriter)
                        .build();
                }

                if (!expiredMessage)
                {
                    if (!StreamState.initialOpened(mqtt.retained.state) ||
                        StreamState.replyClosed(mqtt.retained.state))
                    {
                        mqtt.doMqttData(traceId, authorization, budgetId, reserved, flags, payload, mqttSubscribeDataEx);
                        mqtt.mqttSharedBudget -= length;
                    }
                    else
                    {
                        if (dataSlot == NO_SLOT)
                        {
                            dataSlot = bufferPool.acquire(initialId);
                        }

                        if (dataSlot == NO_SLOT)
                        {
                            cleanup(traceId, authorization);
                        }

                        final MutableDirectBufferEx dataBuffer = bufferPool.buffer(dataSlot);
                        Flyweight message = mqttSubscribeMessageRW.wrap(dataBuffer, messageSlotLimit, dataBuffer.capacity())
                            .flags(flags)
                            .extension(mqttSubscribeDataEx.buffer(), mqttSubscribeDataEx.offset(), mqttSubscribeDataEx.sizeof())
                            .payload(payload)
                            .build();

                        messageSlotLimit = message.limit();
                        messageSlotReserved += reserved;
                    }
                }

                if (hasFin(flags))
                {
                    expiredMessage = false;
                }
            }
        }

        private void onKafkaFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final long traceId = flush.traceId();
            final long authorization = flush.authorization();
            final long budgetId = flush.budgetId();
            final int reserved = flush.reserved();
            final OctetsFW extension = flush.extension();
            final ExtensionFW flushEx = extension.get(extensionRO::tryWrap);
            final KafkaFlushExFW kafkaFlushEx =
                flushEx != null && flushEx.typeId() == kafkaTypeId ? extension.get(kafkaFlushExRO::tryWrap) : null;

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;
            final KafkaMergedConsumerFlushExFW kafkaConsumerFlushEx = kafkaFlushEx != null &&
                kafkaFlushEx.kind() == KafkaFlushExFW.KIND_MERGED &&
                kafkaFlushEx.merged().kind() == KafkaMergedFlushExFW.KIND_CONSUMER ? kafkaFlushEx.merged().consumer() : null;
            if (kafkaConsumerFlushEx != null)
            {
                final long correlationId = kafkaConsumerFlushEx.correlationId();
                if (correlationId != -1)
                {
                    final Flyweight mqttSubscribeFlushEx = mqttFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                        .typeId(mqttTypeId)
                        .subscribe(b -> b.packetId((int) correlationId)).build();
                    mqtt.doMqttFlush(traceId, authorization, budgetId, reserved, mqttSubscribeFlushEx);
                }
            }
            else
            {
                if (incompletePacketIds.isEmpty())
                {
                    mqtt.doMqttFlush(traceId, authorization, budgetId, reserved);
                }
                else
                {
                    incompletePacketIds.forEach((partitionId, metadata) ->
                        metadata.forEach(packetId ->
                        {
                            final Flyweight mqttSubscribeFlushEx = mqttFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                                .typeId(mqttTypeId)
                                .subscribe(b -> b.packetId(packetId)).build();
                            mqtt.doMqttFlush(traceId, authorization, 0, 0, mqttSubscribeFlushEx);
                        }));
                }
            }
        }

        private void onKafkaEnd(
            EndFW end)
        {
            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();
            final long traceId = end.traceId();
            final long authorization = end.authorization();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            mqtt.doMqttEnd(traceId, authorization);
        }

        private void onKafkaAbort(
            AbortFW abort)
        {
            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            mqtt.doMqttAbort(traceId, authorization);
        }

        private void onKafkaReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final long traceId = reset.traceId();

            assert acknowledge <= sequence;
            assert acknowledge >= mqtt.initialAck;

            mqtt.initialAck = acknowledge;

            assert mqtt.initialAck <= mqtt.initialSeq;

            mqtt.doMqttReset(traceId);
        }

        private void onKafkaWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long authorization = window.authorization();
            final long traceId = window.traceId();
            final long budgetId = window.budgetId();
            final int padding = window.padding();
            final int capabilities = window.capabilities();

            assert acknowledge <= sequence;
            assert acknowledge >= mqtt.initialAck;
            assert maximum >= mqtt.initialMax;

            initialAck = acknowledge;
            initialMax = maximum;
            state = StreamState.openInitial(state);

            assert initialAck <= initialSeq;

            mqtt.doMqttWindow(authorization, traceId, budgetId, padding, capabilities);
        }

        private void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity,
            Array32FW<MqttTopicFilterFW> filters)
        {
            if (!StreamState.initialOpening(state))
            {
                if (mqtt.sessionStateStored)
                {
                    beginFilters = new byte[filters.sizeof()];
                    filters.buffer().getBytes(filters.offset(), beginFilters);
                }

                final Array32FW.Builder<MqttTopicFilterFW.Builder, MqttTopicFilterFW> filterBuilder =
                    filtersRW.wrap(filterBuffer, 0, filterBuffer.capacity());

                filters.forEach(f ->
                {
                    final String pattern = f.pattern().asString();
                    if (matchesTopicFilter(pattern))
                    {
                        int subscriptionId = (int) f.subscriptionId();
                        addSubscription(pattern, subscriptionId, f.flags());
                        filterBuilder.item(fb -> fb
                            .subscriptionId(subscriptionId).qos(f.qos()).flags(f.flags()).pattern(f.pattern()));
                    }
                });

                initialSeq = mqtt.initialSeq;
                initialAck = mqtt.initialAck;
                initialMax = mqtt.initialMax;
                state = StreamState.openingInitial(state);

                kafka = newKafkaStream(this::onKafkaMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                        initialMax,
                    traceId, authorization, affinity, mqtt.clientId, topic, filterBuilder.build(), mqtt.qos,
                    KafkaOffsetType.LIVE, mqtt.resumeOffsets(topicKey));
            }
        }

        @Override
        protected void doKafkaConsumerFlush(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int partitionId,
            long partitionOffset,
            int qos,
            MqttOffsetStateFlags state,
            int packetId)
        {
            if (qos == MqttQoS.EXACTLY_ONCE.value() && state == MqttOffsetStateFlags.COMPLETE)
            {
                incompletePacketIds.computeIfAbsent(partitionId, c -> new IntArrayList()).removeInt(packetId);
            }
            else if (state == MqttOffsetStateFlags.INCOMPLETE)
            {
                incompletePacketIds.computeIfAbsent(partitionId, c -> new IntArrayList()).add(packetId);
            }

            final int correlationId = state == MqttOffsetStateFlags.INCOMPLETE ? packetId : -1;

            final IntArrayList incomplete = incompletePacketIds.get(partitionId);

            consumerProgressPartitionId = partitionId;
            consumerProgressPartitionOffset = partitionOffset + 1;
            consumerProgressMetadata = incomplete == null || incomplete.isEmpty() ?
                EMPTY_STRING : offsetMetadataListToString(incomplete);
            consumerProgressCorrelationId = correlationId;

            final KafkaFlushExFW kafkaFlushEx =
                kafkaFlushExRW.wrap(writeBuffer, FlushFW.FIELD_OFFSET_EXTENSION, writeBuffer.capacity())
                    .typeId(kafkaTypeId)
                    .merged(mergedConsumerProgressWriter)
                    .build();

            doFlush(kafka, originId, routedId, initialId, initialSeq, initialAck, this.state, initialMax,
                traceId, authorization, budgetId, reserved, kafkaFlushEx);
        }

        private void doKafkaFlush(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int qos,
            Array32FW<MqttTopicFilterFW> filters)
        {
            initialSeq = mqtt.initialSeq;

            subscriptionIds.clear();
            subscriptionFlags.clear();

            final KafkaFlushExFW kafkaFlushEx =
                kafkaFlushExRW.wrap(writeBuffer, FlushFW.FIELD_OFFSET_EXTENSION, writeBuffer.capacity())
                    .typeId(kafkaTypeId)
                    .merged(m -> m.fetch(f ->
                    {
                        f.capabilities(c -> c.set(KafkaCapabilities.FETCH_ONLY));
                        filters.forEach(filter ->
                        {
                            final String pattern = filter.pattern().asString();
                            if (matchesTopicFilter(pattern))
                            {
                                addSubscription(pattern, (int) filter.subscriptionId(), filter.flags());
                                if ((filter.flags() & SEND_RETAIN_FLAG) != 0)
                                {
                                    mqtt.retainAvailable = true;
                                }
                                forEachAlternative(pattern, alternative ->
                                    f.filtersItem(fi -> buildFilterConditions(fi, alternative, filter, mqtt.clientId, qos)));
                            }
                        });
                    }))
                    .build();

            doFlush(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, budgetId, reserved, kafkaFlushEx);
        }

        private void doKafkaEnd(
            long traceId,
            long authorization)
        {
            if (StreamState.initialOpened(state) && !StreamState.initialClosed(state))
            {
                initialSeq = mqtt.initialSeq;
                initialAck = mqtt.initialAck;
                initialMax = mqtt.initialMax;
                state = StreamState.closeInitial(state);

                doEnd(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, authorization);
            }
        }

        private void doKafkaAbort(
            long traceId,
            long authorization)
        {
            if (StreamState.initialOpened(state) && !StreamState.initialClosed(state))
            {
                initialSeq = mqtt.initialSeq;
                initialAck = mqtt.initialAck;
                initialMax = mqtt.initialMax;
                state = StreamState.closeInitial(state);

                doAbort(kafka, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax, traceId, authorization);
            }
        }

        private void doKafkaReplaced(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doAbort(kafka, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax, traceId, authorization);
            }

            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doReset(kafka, originId, routedId, replyId, replySeq, replyAck,
                    StreamState.closeReply(StreamState.abortingReply(state)), replyMax, traceId);
            }
        }

        private void doKafkaReset(
            long traceId)
        {
            if (StreamState.initialOpened(state) && !StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doReset(kafka, originId, routedId, replyId, replySeq, replyAck,
                    StreamState.closeReply(StreamState.abortingReply(state)), replyMax, traceId);
            }
        }

        private void doKafkaWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding,
            int capabilities)
        {
            if (StreamState.replyOpening(state))
            {
                final int replyWin = replyMax - (int) (replySeq - replyAck);
                final int newReplyWin = mqtt.mqttSharedBudget;

                final int replyCredit = newReplyWin - replyWin;

                if (replyCredit > 0)
                {
                    final int replyNoAck = (int) (replySeq - replyAck - messageSlotReserved);
                    final int replyAcked = Math.min(replyNoAck, replyCredit);
                    replyAck += replyAcked;
                    assert replyAck <= replySeq;

                    replyMax = newReplyWin + (int) (replySeq - replyAck - messageSlotReserved);
                    assert replyMax >= 0;

                    if (messageSlotReserved > 0 && dataSlot == NO_SLOT)
                    {
                        replyAck += messageSlotReserved;
                        messageSlotReserved = 0;
                    }
                    state = StreamState.openReply(state);

                    doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                        traceId, authorization, budgetId, padding, replyPad, capabilities);
                }
            }
        }

        private void flushDataIfNecessary(
            long traceId,
            long authorization,
            long budgetId)
        {
            if (messageSlotOffset != messageSlotLimit)
            {
                flushData(traceId, authorization, budgetId);
            }
        }

        private void flushData(
            long traceId,
            long authorization,
            long budgetId)
        {
            int length = Math.max(Math.min(mqtt.replyWindow() - mqtt.replyPad, messageSlotLimit - messageSlotOffset), 0);
            int reserved = length + mqtt.replyPad;
            if (length > 0)
            {
                final MutableDirectBufferEx dataBuffer = bufferPool.buffer(dataSlot);
                final MqttSubscribeMessageFW message = mqttSubscribeMessageRO.wrap(dataBuffer, messageSlotOffset,
                    dataBuffer.capacity());
                mqtt.doMqttData(traceId, authorization, budgetId, reserved, message.flags(), message.payload(),
                    message.extension());

                messageSlotOffset += message.sizeof();
                if (messageSlotOffset == messageSlotLimit)
                {
                    bufferPool.release(dataSlot);
                    dataSlot = NO_SLOT;
                    messageSlotLimit = 0;
                    messageSlotOffset = 0;
                }
            }
        }

        private boolean matchesTopicFilter(
            String topicFilter)
        {
            return routeConfig.matches(topicFilter, MqttKafkaConditionKind.SUBSCRIBE);
        }

        private void cleanup(
            long traceId,
            long authorization)
        {
            mqtt.doMqttAbort(traceId, authorization);
            doKafkaAbort(traceId, authorization);
        }
    }

    private IntArrayList stringToOffsetMetadataList(
        String16FW metadata)
    {
        final IntArrayList metadataList = new IntArrayList();
        UnsafeBufferEx buffer = new UnsafeBufferEx(BitUtil.fromHex(metadata.asString()));
        final MqttSubscribeOffsetMetadataFW offsetMetadata = mqttOffsetMetadataRO.wrap(buffer, 0, buffer.capacity());
        switch (offsetMetadata.kind())
        {
        case V1:
            offsetMetadata.subscribeMetadataV1().packetIds().forEachRemaining((IntConsumer) metadataList::add);
            break;
        case V2:
            offsetMetadata.subscribeMetadataV2().packetIds().forEachRemaining((IntConsumer) metadataList::add);
            break;
        }

        return metadataList;
    }

    private String16FW offsetMetadataListToString(
        IntArrayList metadataList)
    {
        mqttOffsetMetadataRW.wrap(offsetBuffer, 0, offsetBuffer.capacity());
        mqttOffsetMetadataRW.subscribeMetadataV2(m -> metadataList.forEach(p -> m.appendPacketIds(p.shortValue())));
        final MqttSubscribeOffsetMetadataFW offsetMetadata = mqttOffsetMetadataRW.build();
        return offsetHex.toHex(offsetMetadata.buffer(), offsetMetadata.offset(), offsetMetadata.sizeof());
    }

    final class KafkaRetainedProxy extends KafkaProxy
    {
        private final String16FW topic;
        private final long topicKey;
        private MessageConsumer kafka;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final MqttSubscribeProxy mqtt;
        private final Int2ObjectHashMap<IntArrayList> incompletePacketIds;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private int unAckedPackets;
        private boolean expiredMessage;
        private List<Subscription> beginFilters;
        private final Long2LongHashMap nextOffsets = new Long2LongHashMap(NO_RESUME_OFFSET);

        private KafkaRetainedProxy(
            long originId,
            long routedId,
            String16FW topic,
            MqttSubscribeProxy mqtt)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.topic = topic;
            this.topicKey = System.identityHashCode(topic.asString().intern());
            this.mqtt = mqtt;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.incompletePacketIds = new Int2ObjectHashMap<>();
            this.unAckedPackets = 0;
        }

        private void onKafkaMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onKafkaBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onKafkaData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onKafkaEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onKafkaAbort(abort);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onKafkaFlush(flush);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onKafkaWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onKafkaReset(reset);
                break;
            }
        }

        private void onKafkaBegin(
            BeginFW begin)
        {
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();
            final int maximum = begin.maximum();
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();
            final long affinity = begin.affinity();
            final OctetsFW extension = begin.extension();
            final ExtensionFW beginEx = extension.get(extensionRO::tryWrap);
            final KafkaBeginExFW kafkaBeginEx =
                beginEx != null && beginEx.typeId() == kafkaTypeId ? extension.get(kafkaBeginExRO::tryWrap) : null;
            final KafkaMergedBeginExFW kafkaMergedBeginEx =
                kafkaBeginEx != null && kafkaBeginEx.kind() == KafkaDataExFW.KIND_MERGED ? kafkaBeginEx.merged() : null;

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge >= replyAck;

            replySeq = replySeq + sequence;
            replyAck = replySeq + acknowledge;
            replyMax = maximum;

            state = StreamState.openingReply(state);

            assert replyAck <= replySeq;

            if (kafkaMergedBeginEx != null && mqtt.resumeStale(topicKey, kafkaMergedBeginEx))
            {
                doKafkaReplaced(traceId, authorization);
                mqtt.reopenRetained(this, traceId, authorization, affinity);
            }
            else
            {
                if (kafkaMergedBeginEx != null && !mqtt.sessionStateStored)
                {
                    kafkaMergedBeginEx.partitions().forEach(p ->
                    {
                        final String16FW metadata = p.metadata();
                        if (mqtt.qos == MqttQoS.EXACTLY_ONCE.value() && metadata != null && metadata.length() > 0)
                        {
                            final IntArrayList packetIds = stringToOffsetMetadataList(metadata);
                            incompletePacketIds.put(p.partitionId(), packetIds);
                            packetIds.forEach(id -> mqtt.clientHighWaterMarks.inflight.reserve(id,
                                topicKey, p.partitionId(), p.partitionOffset()));
                        }
                        mqtt.clientHighWaterMarks.marks.put(topicPartitionKey(topicKey, p.partitionId()),
                            new OffsetHighWaterMark());
                    });
                }

                mqtt.doMqttBegin(traceId, authorization, affinity);
                doKafkaWindow(traceId, authorization, mqtt.replyBud, mqtt.replyPad, 0);
            }
        }

        private void onKafkaData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final long budgetId = data.budgetId();
            final int reserved = data.reserved();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            sendData:
            if (replySeq > replyAck + replyMax)
            {
                doKafkaReset(traceId);
                mqtt.doMqttAbort(traceId, authorization);
            }
            else
            {
                final int flags = data.flags();
                final int length = data.length();
                final OctetsFW payload = data.payload();
                final OctetsFW extension = data.extension();
                final ExtensionFW dataEx = extension.get(extensionRO::tryWrap);
                final KafkaDataExFW kafkaDataEx =
                    dataEx != null && dataEx.typeId() == kafkaTypeId ? extension.get(kafkaDataExRO::tryWrap) : null;
                final KafkaMergedDataExFW kafkaMergedDataEx =
                    kafkaDataEx != null && kafkaDataEx.kind() == KafkaDataExFW.KIND_MERGED ? kafkaDataEx.merged() : null;
                final OctetsFW key = kafkaMergedDataEx != null ? kafkaMergedDataEx.fetch().key().value() : null;
                final long filters = kafkaMergedDataEx != null ? kafkaMergedDataEx.fetch().filters() : 0;
                final KafkaOffsetFW partition = kafkaMergedDataEx != null ? kafkaMergedDataEx.fetch().partition() : null;
                final long timestamp = kafkaMergedDataEx != null ? kafkaMergedDataEx.fetch().timestamp() : 0;
                final int deferred = kafkaMergedDataEx != null ? kafkaMergedDataEx.fetch().deferred() : 0;

                if (hasInit(flags) && hasFin(flags) && (payload == null || payload.sizeof() == 0))
                {
                    break sendData;
                }

                Flyweight mqttSubscribeDataEx = EMPTY_OCTETS;
                if (hasInit(flags) && key != null)
                {
                    helper.visit(kafkaMergedDataEx);

                    long expireInterval;
                    if (helper.timeout != -1)
                    {
                        final long remainingMillis = timestamp + TimeUnit.SECONDS.toMillis(helper.timeout) - clock.millis();
                        if (remainingMillis < 0)
                        {
                            expiredMessage = !hasFin(flags);
                            break sendData;
                        }
                        expireInterval = TimeUnit.MILLISECONDS.toSeconds(remainingMillis);
                    }
                    else
                    {
                        expireInterval = helper.timeout;
                    }

                    final int messageQos = helper.qos != -1 ? helper.qos : MqttQoS.AT_MOST_ONCE.value();
                    final boolean acknowledged = messageQos >= MqttQoS.AT_LEAST_ONCE.value();
                    final int packetId = acknowledged ?
                        mqtt.clientHighWaterMarks.inflight.allocate(
                            topicKey, partition.partitionId(), partition.partitionOffset(), messageQos) :
                        NO_PACKET_ID;

                    if (acknowledged && packetId == NO_PACKET_ID)
                    {
                        doKafkaReset(traceId);
                        mqtt.doMqttAbort(traceId, authorization);
                        break sendData;
                    }

                    if (acknowledged && !mqtt.sessionStateStored)
                    {
                        final OffsetHighWaterMark highWaterMark = mqtt.clientHighWaterMarks.marks.get(
                            topicPartitionKey(topicKey, partition.partitionId()));
                        highWaterMark.awaitAcknowledge(partition.partitionOffset());
                    }

                    if (mqtt.sessionStateStored && mqtt.qos > 0)
                    {
                        nextOffsets.put(partition.partitionId(), partition.partitionOffset() + 1);
                    }

                    mqttSubscribeDataEx = mqttDataExRW.wrap(extBuffer, 0, extBuffer.capacity())
                        .typeId(mqttTypeId)
                        .subscribe(b ->
                        {
                            b.deferred(deferred);
                            b.topic(key.buffer(), key.offset(), key.sizeof());

                            if (acknowledged)
                            {
                                unAckedPackets++;
                                b.packetId(packetId);
                                b.qos(messageQos);
                            }

                            buildSubscriptionIds(filters);
                            b.flags(RETAIN_FLAG);
                            b.subscriptionIds(subscriptionIdsRW.build());
                            if (expireInterval != -1)
                            {
                                b.expiryInterval((int) expireInterval);
                            }
                            if (helper.contentType != null)
                            {
                                b.contentType(
                                    helper.contentType.buffer(), helper.contentType.offset(), helper.contentType.sizeof());
                            }
                            if (helper.format != null)
                            {
                                b.format(f -> f.set(helper.format));
                            }
                            if (helper.replyKey != null)
                            {
                                b.responseTopic(
                                    helper.replyKey.buffer(), helper.replyKey.offset(), helper.replyKey.sizeof());
                            }
                            if (helper.correlation != null)
                            {
                                b.correlation(c -> c.bytes(helper.correlation));
                            }

                            final DirectBufferEx buffer = kafkaMergedDataEx.buffer();
                            final int limit = kafkaMergedDataEx.limit();
                            for (int index = 0; index < helper.userPropertiesOffsets.size(); index++)
                            {
                                final int o = helper.userPropertiesOffsets.getInt(index);
                                final KafkaHeaderFW header = kafkaHeaderRO.wrap(buffer, o, limit);
                                final OctetsFW name = header.name();
                                final OctetsFW value = header.value();
                                if (value != null)
                                {
                                    b.propertiesItem(pi -> pi
                                        .key(name.buffer(), name.offset(), name.sizeof())
                                        .value(value.buffer(), value.offset(), value.sizeof()));
                                }
                            }
                        }).build();
                }

                if (!expiredMessage)
                {
                    mqtt.doMqttData(traceId, authorization, budgetId, reserved, flags, payload, mqttSubscribeDataEx);
                    mqtt.mqttSharedBudget -= length;
                }

                if (hasFin(flags))
                {
                    expiredMessage = false;
                }
            }
        }

        private void onKafkaFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final long traceId = flush.traceId();
            final long authorization = flush.authorization();
            final long budgetId = flush.budgetId();
            final int reserved = flush.reserved();
            final OctetsFW extension = flush.extension();
            final ExtensionFW flushEx = extension.get(extensionRO::tryWrap);
            final KafkaFlushExFW kafkaFlushEx =
                flushEx != null && flushEx.typeId() == kafkaTypeId ? extension.get(kafkaFlushExRO::tryWrap) : null;

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            final KafkaMergedConsumerFlushExFW kafkaConsumerFlushEx = kafkaFlushEx != null &&
                kafkaFlushEx.kind() == KafkaFlushExFW.KIND_MERGED &&
                kafkaFlushEx.merged().kind() == KafkaMergedFlushExFW.KIND_CONSUMER ? kafkaFlushEx.merged().consumer() : null;
            if (kafkaConsumerFlushEx != null)
            {
                final long correlationId = kafkaConsumerFlushEx.correlationId();
                if (correlationId != -1)
                {
                    final Flyweight mqttSubscribeFlushEx = mqttFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                        .typeId(mqttTypeId)
                        .subscribe(b -> b.packetId((int) correlationId)).build();
                    mqtt.doMqttFlush(traceId, authorization, budgetId, reserved, mqttSubscribeFlushEx);
                }
                else
                {
                    unAckedPackets--;
                }
            }
            else
            {
                state = StreamState.closingInitial(state);

                incompletePacketIds.forEach((partitionId, metadata) ->
                    metadata.forEach(packetId ->
                    {
                        final Flyweight mqttSubscribeFlushEx = mqttFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                            .typeId(mqttTypeId)
                            .subscribe(b -> b.packetId(packetId)).build();
                        mqtt.doMqttFlush(traceId, authorization, 0, 0, mqttSubscribeFlushEx);
                    }));
            }

            if (StreamState.initialClosing(state) && unAckedPackets == 0 && incompletePacketIds.isEmpty())
            {
                doKafkaEnd(traceId, authorization);
            }
        }

        private void onMessageCompleted(
            long traceId,
            long authorization)
        {
            unAckedPackets--;

            if (StreamState.initialClosing(state) && unAckedPackets == 0 && incompletePacketIds.isEmpty())
            {
                doKafkaEnd(traceId, authorization);
            }
        }

        private void onKafkaEnd(
            EndFW end)
        {
            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();
            final long traceId = end.traceId();
            final long authorization = end.authorization();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            mqtt.messages.values().forEach(m -> m.flushData(traceId, authorization, mqtt.replyBud));
        }

        private void onKafkaAbort(
            AbortFW abort)
        {
            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            mqtt.doMqttAbort(traceId, authorization);
        }

        private void onKafkaReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final long traceId = reset.traceId();

            assert acknowledge <= sequence;
            assert acknowledge >= mqtt.initialAck;

            mqtt.initialAck = acknowledge;

            assert mqtt.initialAck <= mqtt.initialSeq;

            mqtt.doMqttReset(traceId);
        }

        private void onKafkaWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long authorization = window.authorization();
            final long traceId = window.traceId();
            final long budgetId = window.budgetId();
            final int padding = window.padding();
            final int capabilities = window.capabilities();

            assert acknowledge <= sequence;
            assert acknowledge >= mqtt.initialAck;
            assert maximum >= mqtt.initialMax;

            initialAck = acknowledge;
            initialMax = maximum;
            state = StreamState.openInitial(state);

            assert initialAck <= initialSeq;

            mqtt.doMqttWindow(authorization, traceId, budgetId, padding, capabilities);
        }

        private void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity,
            List<Subscription> newRetainedFilters)
        {
            state = 0;
            replySeq = 0;
            replyAck = 0;
            replyMax = 0;
            beginFilters = newRetainedFilters;

            final Array32FW.Builder<MqttTopicFilterFW.Builder, MqttTopicFilterFW> filterBuilder =
                filtersRW.wrap(filterBuffer, 0, filterBuffer.capacity());

            subscriptionIds.clear();
            subscriptionFlags.clear();
            newRetainedFilters.forEach(f ->
            {
                addSubscription(f.filter.asString(), f.id, f.flags);
                filterBuilder.item(fb -> fb
                    .subscriptionId(f.id).qos(f.qos).flags(f.flags).pattern(f.filter));
            });
            mqtt.retainedSubscriptions.addAll(newRetainedFilters);

            Array32FW<MqttTopicFilterFW> retainedFilters = filterBuilder.build();

            initialSeq = mqtt.initialSeq;
            initialAck = mqtt.initialAck;
            initialMax = mqtt.initialMax;

            state = StreamState.openingInitial(state);

            kafka =
                newKafkaStream(this::onKafkaMessage, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, affinity, mqtt.clientId, topic, retainedFilters, mqtt.qos,
                    KafkaOffsetType.HISTORICAL, mqtt.resumeOffsets(topicKey));
        }

        @Override
        protected void doKafkaConsumerFlush(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int partitionId,
            long partitionOffset,
            int qos,
            MqttOffsetStateFlags state,
            int packetId)
        {
            if (qos == MqttQoS.EXACTLY_ONCE.value() && state == MqttOffsetStateFlags.COMPLETE)
            {
                final IntArrayList incompletes = incompletePacketIds.get(partitionId);
                incompletes.removeInt(packetId);
                if (incompletes.isEmpty())
                {
                    incompletePacketIds.remove(partitionId);
                }
            }

            if (state == MqttOffsetStateFlags.INCOMPLETE)
            {
                incompletePacketIds.computeIfAbsent(partitionId, c -> new IntArrayList()).add(packetId);
            }

            final int correlationId = state == MqttOffsetStateFlags.INCOMPLETE ? packetId : -1;

            final IntArrayList incomplete = incompletePacketIds.get(partitionId);

            consumerProgressPartitionId = partitionId;
            consumerProgressPartitionOffset = partitionOffset + 1;
            consumerProgressMetadata = incomplete == null || incomplete.isEmpty() ?
                EMPTY_STRING : offsetMetadataListToString(incomplete);
            consumerProgressCorrelationId = correlationId;

            final KafkaFlushExFW kafkaFlushEx =
                kafkaFlushExRW.wrap(writeBuffer, FlushFW.FIELD_OFFSET_EXTENSION, writeBuffer.capacity())
                    .typeId(kafkaTypeId)
                    .merged(mergedConsumerProgressWriter)
                    .build();

            doFlush(kafka, originId, routedId, initialId, initialSeq, initialAck, this.state, initialMax,
                traceId, authorization, budgetId, reserved, kafkaFlushEx);
        }

        private void doKafkaFlush(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int qos,
            List<Subscription> retainedFiltersList)
        {
            initialSeq = mqtt.initialSeq;

            final Array32FW.Builder<MqttTopicFilterFW.Builder, MqttTopicFilterFW> filterBuilder =
                filtersRW.wrap(filterBuffer, 0, filterBuffer.capacity());

            subscriptionIds.clear();
            subscriptionFlags.clear();
            retainedFiltersList.forEach(f ->
            {
                addSubscription(f.filter.asString(), f.id, f.flags);
                filterBuilder.item(fb -> fb
                    .subscriptionId(f.id).qos(f.qos).flags(f.flags).pattern(f.filter));
            });

            Array32FW<MqttTopicFilterFW> retainedFilters = filterBuilder.build();

            final KafkaFlushExFW retainedKafkaFlushEx =
                kafkaFlushExRW.wrap(writeBuffer, FlushFW.FIELD_OFFSET_EXTENSION, writeBuffer.capacity())
                    .typeId(kafkaTypeId)
                    .merged(m -> m.fetch(f ->
                    {
                        f.capabilities(c -> c.set(KafkaCapabilities.FETCH_ONLY));
                        retainedFilters.forEach(filter ->
                            forEachAlternative(filter.pattern().asString(), alternative ->
                                f.filtersItem(fi -> buildFilterConditions(fi, alternative, filter, mqtt.clientId, qos))));
                    }))
                    .build();

            doFlush(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, budgetId, reserved, retainedKafkaFlushEx);
        }

        private void doKafkaEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                initialSeq = mqtt.initialSeq;
                initialAck = mqtt.initialAck;
                initialMax = mqtt.initialMax;
                state = StreamState.closeInitial(state);

                doEnd(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, authorization);
            }
        }

        private void doKafkaAbort(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                initialSeq = mqtt.initialSeq;
                initialAck = mqtt.initialAck;
                initialMax = mqtt.initialMax;
                state = StreamState.closeInitial(state);

                doAbort(kafka, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax, traceId, authorization);
            }
        }

        private void doKafkaReplaced(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doAbort(kafka, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax, traceId, authorization);
            }

            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doReset(kafka, originId, routedId, replyId, replySeq, replyAck,
                    StreamState.closeReply(StreamState.abortingReply(state)), replyMax, traceId);
            }
        }

        private void doKafkaReset(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doReset(kafka, originId, routedId, replyId, replySeq, replyAck,
                    StreamState.closeReply(StreamState.abortingReply(state)), replyMax, traceId);
            }
        }

        private void doKafkaWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding,
            int capabilities)
        {
            if (StreamState.replyOpening(state) &&
                !StreamState.replyClosing(state))
            {
                final int replyWin = replyMax - (int) (replySeq - replyAck);
                final int newReplyWin = mqtt.mqttSharedBudget;

                final int replyCredit = newReplyWin - replyWin;

                if (replyCredit > 0)
                {
                    final int replyNoAck = (int) (replySeq - replyAck);
                    final int replyAcked = Math.min(replyNoAck, replyCredit);

                    replyAck += replyAcked;
                    assert replyAck <= replySeq;

                    replyMax = newReplyWin + (int) (replySeq - replyAck);
                    assert replyMax >= 0;

                    state = StreamState.openReply(state);

                    doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                        traceId, authorization, budgetId, padding, replyPad, capabilities);
                }
            }
        }
    }

    private final class MqttSharedProxy
    {
        private final MessageConsumer mqtt;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final KafkaSharedProxy shared;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;
        private long replyBud;

        private int qos;
        private ClientHighWaterMarks clientHighWaterMarks;

        private MqttSharedProxy(
            MessageConsumer mqtt,
            long originId,
            long routedId,
            long initialId,
            MqttKafkaRouteConfig route)
        {
            this.mqtt = mqtt;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.shared = new KafkaSharedProxy(routedId, route, this);
        }

        private void onMqttMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onMqttBegin(begin);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onMqttFlush(flush);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onMqttData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onMqttEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onMqttAbort(abort);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onMqttReset(reset);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onMqttWindow(window);
                break;
            }
        }

        private void onMqttBegin(
            BeginFW begin)
        {
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();
            final long affinity = begin.affinity();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge >= initialAck;

            initialSeq = sequence;
            initialAck = acknowledge;
            state = StreamState.openingInitial(state);

            assert initialAck <= initialSeq;

            final OctetsFW extension = begin.extension();
            final MqttBeginExFW mqttBeginEx = extension.get(mqttBeginExRO::tryWrap);

            assert mqttBeginEx.kind() == MqttBeginExFW.KIND_SUBSCRIBE;
            final MqttSubscribeBeginExFW mqttSubscribeBeginEx = mqttBeginEx.subscribe();

            final MqttTopicFilterFW filter = mqttSubscribeBeginEx.filters().matchFirst(f -> true);
            final String shareName = filter.shareName().asString();
            final String pattern = filter.pattern().asString();

            qos = mqttSubscribeBeginEx.qos();
            shared.shareName = shareName;
            shared.pattern = pattern;
            shared.subscriptionId = (int) filter.subscriptionId();
            clientHighWaterMarks = attachSharedStream(mqttSubscribeBeginEx.clientId());

            mqttSubscribeBeginEx.packets().forEach(p -> onSharedPacket(traceId, p));

            if (!StreamState.initialClosed(state))
            {
                shared.doKafkaBegin(traceId, authorization, affinity, shareName, pattern, mqttSubscribeBeginEx.generation());
            }
        }

        private void onSharedPacket(
            long traceId,
            MqttPacketFW packet)
        {
            final OctetsFW metadata = packet.metadata().bytes();
            final MqttSharedRecordVersion version = metadata != null && metadata.sizeof() > 0
                ? MqttSharedRecordVersion.valueOf(metadata.buffer().getByte(metadata.offset()) & 0xFF)
                : null;
            final MqttSharedRecordFW record = version == MqttSharedRecordVersion.V1
                ? sharedRecordRO.tryWrap(metadata.buffer(), metadata.offset(), metadata.limit())
                : null;
            final MqttSharedRecordV1FW recordV1 = record != null ? record.recordV1() : null;
            final int packetId = packet.packetId();
            final MqttPacketState packetState = MqttPacketState.valueOf(packet.state());
            final boolean recoverable = packetState != null &&
                shared.shareName.equals(packet.shareName().asString()) && shared.pattern.equals(packet.filter().asString());

            if (recordV1 != null)
            {
                clientHighWaterMarks.inflight.reserve(packetId, 0L, recordV1.partitionId(), recordV1.partitionOffset());

                if (recoverable)
                {
                    shared.recoverable.add(new MqttKafkaPacket(packetId, packetState, recordV1.topic().asString(),
                        recordV1.partitionId(), recordV1.partitionOffset()));
                }
            }
            else if (recoverable)
            {
                doMqttReset(traceId, EMPTY_OCTETS);
            }
            else
            {
                clientHighWaterMarks.inflight.reserve(packetId, 0L, 0, 0L);
            }
        }

        private void onMqttFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final long traceId = flush.traceId();
            final long authorization = flush.authorization();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge >= initialAck;

            initialSeq = sequence;

            assert initialAck <= initialSeq;

            final OctetsFW extension = flush.extension();
            final MqttFlushExFW mqttFlushEx = mqttFlushExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit());

            assert mqttFlushEx.kind() == MqttFlushExFW.KIND_SUBSCRIBE;
            final MqttSubscribeFlushExFW mqttSubscribeFlushEx = mqttFlushEx.subscribe();

            final MqttTopicFilterFW filter = mqttSubscribeFlushEx.filters().matchFirst(f -> true);
            final int packetId = mqttSubscribeFlushEx.packetId();

            if (filter != null)
            {
                qos = filter.qos();
                shared.subscriptionId = (int) filter.subscriptionId();
            }
            else if (packetId > 0)
            {
                onMessageAcked(traceId, authorization, mqttSubscribeFlushEx);
            }
            else
            {
                state = StreamState.closingInitial(state);
                shared.onMqttStop();
            }
        }

        private void onMessageAcked(
            long traceId,
            long authorization,
            MqttSubscribeFlushExFW mqttSubscribeFlushEx)
        {
            final int packetId = mqttSubscribeFlushEx.packetId();

            if (mqttSubscribeFlushEx.qos() == MqttQoS.EXACTLY_ONCE.value())
            {
                onExactlyOnceAcked(traceId, authorization, mqttSubscribeFlushEx);
            }
            else
            {
                final MqttKafkaPacketIds inflight = clientHighWaterMarks.inflight;
                final boolean inflightPacketId = inflight.contains(packetId);
                final int partitionId = inflightPacketId ? inflight.partitionId(packetId) : 0;
                final long partitionOffset = inflightPacketId ? inflight.offset(packetId) : 0L;

                shared.releasePacketId(packetId);

                if (inflightPacketId)
                {
                    final KafkaShareAckType type = mqttSubscribeFlushEx.reasonCode() >= MQTT_REASON_CODE_ERROR
                        ? KafkaShareAckType.REJECT
                        : KafkaShareAckType.ACCEPT;

                    shared.doKafkaAcknowledge(traceId, authorization, partitionId, partitionOffset, type);
                }
            }
        }

        private void onExactlyOnceAcked(
            long traceId,
            long authorization,
            MqttSubscribeFlushExFW mqttSubscribeFlushEx)
        {
            final int packetId = mqttSubscribeFlushEx.packetId();

            switch (MqttOffsetStateFlags.valueOf(mqttSubscribeFlushEx.state()))
            {
            case RECORDED:
                onPacketRecorded(traceId, authorization, packetId);
                break;
            case INCOMPLETE:
                if (mqttSubscribeFlushEx.reasonCode() < MQTT_REASON_CODE_ERROR)
                {
                    onPacketReceived(traceId, authorization, packetId);
                }
                else
                {
                    shared.releasePacketId(packetId);
                }
                break;
            default:
                shared.releasePacketId(packetId);
                break;
            }
        }

        private void onPacketRecorded(
            long traceId,
            long authorization,
            int packetId)
        {
            final MqttKafkaPacketIds inflight = clientHighWaterMarks.inflight;

            if (inflight.contains(packetId))
            {
                shared.retainPacketId(packetId);
                shared.doKafkaAcknowledge(traceId, authorization, inflight.partitionId(packetId), inflight.offset(packetId),
                    KafkaShareAckType.ACCEPT);
            }
        }

        private void onPacketReceived(
            long traceId,
            long authorization,
            int packetId)
        {
            if (!StreamState.replyClosed(state))
            {
                final Flyweight mqttSubscribeFlushEx = mqttFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(mqttTypeId)
                    .subscribe(b -> b.packetId(packetId))
                    .build();

                doMqttFlush(traceId, authorization, replyBud, 0, mqttSubscribeFlushEx);
            }
        }

        private void onPacketAbandoned(
            long traceId,
            long authorization,
            int packetId)
        {
            if (!StreamState.replyClosed(state))
            {
                final Flyweight mqttSubscribeFlushEx = mqttFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(mqttTypeId)
                    .subscribe(b -> b
                        .packetId(packetId)
                        .state(MqttOffsetStateFlags.ABANDONED.value()))
                    .build();

                doMqttFlush(traceId, authorization, replyBud, 0, mqttSubscribeFlushEx);
            }
        }

        private void onMqttData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence;

            assert initialAck <= initialSeq;

            doMqttReset(traceId, EMPTY_OCTETS);

            shared.doKafkaAbort(traceId, authorization);
        }

        private void onMqttEnd(
            EndFW end)
        {
            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();
            final long traceId = end.traceId();
            final long authorization = end.authorization();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence;
            closeInitial();

            assert initialAck <= initialSeq;

            shared.doKafkaEnd(traceId, authorization);
        }

        private void onMqttAbort(
            AbortFW abort)
        {
            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence;
            closeInitial();

            assert initialAck <= initialSeq;

            shared.doKafkaAbort(traceId, authorization);
        }

        private void onMqttReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final int maximum = reset.maximum();
            final long traceId = reset.traceId();

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

            replyAck = acknowledge;
            replyMax = maximum;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            shared.doKafkaReset(traceId);
        }

        private void onMqttWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();
            final long authorization = window.authorization();
            final long budgetId = window.budgetId();
            final int padding = window.padding();
            final int capabilities = window.capabilities();

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

            replyAck = acknowledge;
            replyMax = maximum;
            replyPad = padding;
            replyBud = budgetId;
            state = StreamState.openReply(state);

            assert replyAck <= replySeq;

            shared.doKafkaWindow(traceId, authorization, budgetId, padding, capabilities);
        }

        private void doMqttBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            if (!StreamState.replyOpening(state))
            {
                state = StreamState.openingReply(state);

                doBegin(mqtt, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, affinity);
            }
        }

        private void doMqttData(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int flags,
            OctetsFW payload,
            Flyweight extension)
        {
            doData(mqtt, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, flags, reserved, payload, extension);

            replySeq += reserved;

            assert replySeq <= replyAck + replyMax;
        }

        private void doMqttFlush(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            Flyweight extension)
        {
            doFlush(mqtt, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, reserved, extension);
        }

        private void doMqttAbort(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doAbort(mqtt, originId, routedId, replyId, replySeq, replyAck,
                    StreamState.closeReply(StreamState.abortingReply(state)), replyMax, traceId, authorization);
            }
        }

        private void doMqttEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doEnd(mqtt, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization);
            }
        }

        private void doMqttWindow(
            long authorization,
            long traceId,
            long budgetId,
            int padding,
            int capabilities)
        {
            doWindow(mqtt, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, budgetId, padding, 0, capabilities);
        }

        private void doMqttReset(
            long traceId,
            Flyweight extension)
        {
            if (!StreamState.initialClosed(state))
            {
                closeInitial();

                doReset(mqtt, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax, traceId, extension);
            }
        }

        private void closeInitial()
        {
            if (!StreamState.initialClosed(state))
            {
                detachSharedStream(clientHighWaterMarks);
            }

            state = StreamState.closeInitial(state);
        }

        private int replyWindow()
        {
            return replyMax - (int) (replySeq - replyAck);
        }
    }

    private final class KafkaSharedProxy
    {
        private final String16FW topic;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final MqttSharedProxy mqtt;
        private final IntArrayList packetIds;
        private final Deque<MqttKafkaPacket> recoverable;
        private final String topicName;

        private MessageConsumer kafka;
        private KafkaSharedDecoder decoder;
        private KafkaRecoveryProxy recovery;
        private String shareName;
        private String pattern;
        private int subscriptionId;
        private int recordPartitionId;
        private long recordPartitionOffset;
        private int recordPacketId;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private KafkaSharedProxy(
            long originId,
            MqttKafkaRouteConfig route,
            MqttSharedProxy mqtt)
        {
            this.originId = originId;
            this.routedId = route.id;
            this.topic = route.with.resolveMessages();
            this.mqtt = mqtt;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.packetIds = new IntArrayList();
            this.recoverable = new ArrayDeque<>();
            this.topicName = topic.asString();
            this.decoder = decodeRecordInit;
        }

        private void onKafkaMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onKafkaBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onKafkaData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onKafkaEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onKafkaAbort(abort);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onKafkaFlush(flush);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onKafkaWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onKafkaReset(reset);
                break;
            }
        }

        private void onKafkaBegin(
            BeginFW begin)
        {
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();
            final int maximum = begin.maximum();
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();
            final long affinity = begin.affinity();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge >= replyAck;

            replySeq = sequence;
            replyAck = acknowledge;
            replyMax = maximum;
            state = StreamState.openingReply(state);

            assert replyAck <= replySeq;

            mqtt.doMqttBegin(traceId, authorization, affinity);
            doRecover(traceId, authorization, affinity);
        }

        private void doRecover(
            long traceId,
            long authorization,
            long affinity)
        {
            while (recovery == null && !recoverable.isEmpty())
            {
                final MqttKafkaPacket packet = recoverable.poll();

                if (packet.state == MqttPacketState.PUBREL_PENDING)
                {
                    mqtt.onPacketReceived(traceId, authorization, packet.packetId);
                }
                else
                {
                    recovery = new KafkaRecoveryProxy(this, packet);
                    recovery.doKafkaBegin(traceId, authorization, affinity);
                }
            }

            if (recovery == null)
            {
                doKafkaWindow(traceId, authorization, mqtt.replyBud, mqtt.replyPad, 0);
            }
        }

        private void onRecovered(
            KafkaRecoveryProxy recovered,
            long traceId,
            long authorization,
            long affinity)
        {
            if (recovery == recovered)
            {
                recovery = null;
                doRecover(traceId, authorization, affinity);
            }
        }

        private void abandonPacket(
            KafkaRecoveryProxy abandoned,
            MqttKafkaPacket packet,
            long traceId,
            long authorization,
            long affinity)
        {
            mqtt.onPacketAbandoned(traceId, authorization, packet.packetId);
            mqtt.clientHighWaterMarks.inflight.release(packet.packetId);
            onRecovered(abandoned, traceId, authorization, affinity);
        }

        private void onKafkaData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final long budgetId = data.budgetId();
            final int reserved = data.reserved();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            if (replySeq > replyAck + replyMax)
            {
                doKafkaReset(traceId);
                mqtt.doMqttAbort(traceId, authorization);
            }
            else
            {
                final int flags = data.flags();
                final OctetsFW payload = data.payload();
                final OctetsFW extension = data.extension();
                final ExtensionFW dataEx = extensionRO.tryWrap(extension.buffer(), extension.offset(), extension.limit());
                final KafkaDataExFW kafkaDataEx = dataEx != null && dataEx.typeId() == kafkaTypeId
                    ? kafkaDataExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit())
                    : null;
                final KafkaShareDataExFW kafkaShareDataEx =
                    kafkaDataEx != null && kafkaDataEx.kind() == KafkaDataExFW.KIND_SHARE ? kafkaDataEx.share() : null;

                decoder.decode(this, traceId, authorization, budgetId, reserved, flags, payload, kafkaShareDataEx);

                doKafkaWindow(traceId, authorization, mqtt.replyBud, mqtt.replyPad, 0);
            }
        }

        private void doMqttRecordInit(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int flags,
            OctetsFW payload,
            KafkaShareDataExFW kafkaShareDataEx,
            long expireInterval)
        {
            final int messageQos = helper.qos != -1 ? helper.qos : MqttQoS.AT_MOST_ONCE.value();
            final int deliveredQos = Math.min(messageQos, mqtt.qos);
            final boolean acknowledged = deliveredQos >= MqttQoS.AT_LEAST_ONCE.value();

            recordPacketId = acknowledged ? newPacketId(recordPartitionId, recordPartitionOffset) : NO_PACKET_ID;

            if (acknowledged && recordPacketId == NO_PACKET_ID)
            {
                decoder = decodeRecordIgnore;
                doKafkaReset(traceId);
                mqtt.doMqttAbort(traceId, authorization);
            }
            else
            {
                decoder = decodeRecordDeliver;

                final Flyweight metadata = deliveredQos == MqttQoS.EXACTLY_ONCE.value()
                    ? newSharedRecord(topicName, recordPartitionId, recordPartitionOffset)
                    : EMPTY_OCTETS;

                doMqttRecordData(traceId, authorization, budgetId, reserved, flags, payload, kafkaShareDataEx,
                    expireInterval, messageQos, metadata);
            }
        }

        private void cleanup(
            long traceId,
            long authorization)
        {
            decoder = decodeRecordIgnore;
            mqtt.doMqttAbort(traceId, authorization);
            doKafkaAbort(traceId, authorization);
            doKafkaReset(traceId);
        }

        private void doMqttRecordData(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int flags,
            OctetsFW payload,
            KafkaShareDataExFW kafkaShareDataEx,
            long expireInterval,
            int messageQos,
            Flyweight metadata)
        {
            final OctetsFW topic = kafkaShareDataEx.key().value();

            final Flyweight mqttSubscribeDataEx = newSubscribeDataEx(topic, kafkaShareDataEx.deferred(),
                recordPacketId, messageQos, 0, subscriptionId, expireInterval, metadata,
                kafkaShareDataEx.buffer(), kafkaShareDataEx.limit());

            mqtt.doMqttData(traceId, authorization, budgetId, reserved, flags, payload, mqttSubscribeDataEx);
        }

        private void doKafkaRecordFin(
            long traceId,
            long authorization)
        {
            if (decoder != decodeRecordIgnore)
            {
                if (recordPacketId == NO_PACKET_ID)
                {
                    doKafkaAcknowledge(traceId, authorization, recordPartitionId, recordPartitionOffset,
                        KafkaShareAckType.ACCEPT);
                }

                recordPacketId = NO_PACKET_ID;
                decoder = StreamState.initialClosing(mqtt.state) ? decodeRecordRelease : decodeRecordInit;
            }
        }

        private void onMqttStop()
        {
            if (decoder == decodeRecordInit)
            {
                decoder = decodeRecordRelease;
            }
        }

        private void onKafkaFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final int reserved = flush.reserved();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;
        }

        private void onKafkaEnd(
            EndFW end)
        {
            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();
            final long traceId = end.traceId();
            final long authorization = end.authorization();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            releasePacketIds();
            mqtt.doMqttEnd(traceId, authorization);
        }

        private void onKafkaAbort(
            AbortFW abort)
        {
            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            releasePacketIds();
            mqtt.doMqttAbort(traceId, authorization);
        }

        private void onKafkaReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final long traceId = reset.traceId();

            assert acknowledge <= sequence;
            assert acknowledge >= mqtt.initialAck;

            mqtt.initialAck = acknowledge;

            assert mqtt.initialAck <= mqtt.initialSeq;

            final OctetsFW extension = reset.extension();
            final ExtensionFW resetEx = extension.get(extensionRO::tryWrap);
            final KafkaResetExFW kafkaResetEx =
                resetEx != null && resetEx.typeId() == kafkaTypeId ? extension.get(kafkaResetExRO::tryWrap) : null;

            Flyweight mqttResetEx = EMPTY_OCTETS;
            if (kafkaResetEx != null)
            {
                mqttResetEx = mqttResetExRW
                    .wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(mqttTypeId)
                    .reasonCode(MqttKafkaSessionFactory.MQTT_REASON_CODES.get(kafkaResetEx.error()))
                    .build();
            }

            releasePacketIds();
            mqtt.doMqttReset(traceId, mqttResetEx);
        }

        private void onKafkaWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long authorization = window.authorization();
            final long traceId = window.traceId();
            final long budgetId = window.budgetId();
            final int padding = window.padding();
            final int capabilities = window.capabilities();

            assert acknowledge <= sequence;
            assert acknowledge >= mqtt.initialAck;
            assert maximum >= mqtt.initialMax;

            initialAck = acknowledge;
            initialMax = maximum;
            state = StreamState.openInitial(state);

            assert initialAck <= initialSeq;

            mqtt.doMqttWindow(authorization, traceId, budgetId, padding, capabilities);
        }

        private void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity,
            String shareName,
            String pattern,
            long epoch)
        {
            if (!StreamState.initialOpening(state))
            {
                initialSeq = mqtt.initialSeq;
                initialAck = mqtt.initialAck;
                initialMax = mqtt.initialMax;
                state = StreamState.openingInitial(state);

                kafka = newKafkaShareStream(this::onKafkaMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                    initialMax, traceId, authorization, affinity, topic,
                    shareGroupId(shareName, pattern, epoch), pattern);
            }
        }

        private void doKafkaAcknowledge(
            long traceId,
            long authorization,
            int partitionId,
            long partitionOffset,
            KafkaShareAckType type)
        {
            initialSeq = mqtt.initialSeq;

            shareAckPartitionId = partitionId;
            shareAckPartitionOffset = partitionOffset;
            shareAckType = type;

            final KafkaFlushExFW kafkaFlushEx =
                kafkaFlushExRW.wrap(writeBuffer, FlushFW.FIELD_OFFSET_EXTENSION, writeBuffer.capacity())
                    .typeId(kafkaTypeId)
                    .share(shareAckWriter)
                    .build();

            doFlush(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, 0L, 0, kafkaFlushEx);
        }

        private void doKafkaEnd(
            long traceId,
            long authorization)
        {
            if (StreamState.initialOpened(state) && !StreamState.initialClosed(state))
            {
                initialSeq = mqtt.initialSeq;
                initialAck = mqtt.initialAck;
                initialMax = mqtt.initialMax;
                state = StreamState.closeInitial(state);

                doEnd(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, authorization);
            }

            releasePacketIds();
        }

        private void doKafkaAbort(
            long traceId,
            long authorization)
        {
            if (StreamState.initialOpened(state) && !StreamState.initialClosed(state))
            {
                initialSeq = mqtt.initialSeq;
                initialAck = mqtt.initialAck;
                initialMax = mqtt.initialMax;
                state = StreamState.closeInitial(state);

                doAbort(kafka, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax, traceId, authorization);
            }

            releasePacketIds();
        }

        private void doKafkaReset(
            long traceId)
        {
            if (StreamState.initialOpened(state) && !StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doReset(kafka, originId, routedId, replyId, replySeq, replyAck,
                    StreamState.closeReply(StreamState.abortingReply(state)), replyMax, traceId);
            }

            releasePacketIds();
        }

        private void doKafkaWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding,
            int capabilities)
        {
            if (recovery != null)
            {
                recovery.doKafkaWindow(traceId, authorization, budgetId, padding, capabilities);
            }
            else if (StreamState.replyOpening(state))
            {
                final int replyWin = replyMax - (int) (replySeq - replyAck);
                final int newReplyWin = mqtt.replyWindow();

                final int replyCredit = newReplyWin - replyWin;

                if (replyCredit > 0)
                {
                    final int replyNoAck = (int) (replySeq - replyAck);
                    replyAck += Math.min(replyNoAck, replyCredit);
                    assert replyAck <= replySeq;

                    replyMax = newReplyWin + (int) (replySeq - replyAck);
                    assert replyMax >= 0;

                    state = StreamState.openReply(state);

                    doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                        traceId, authorization, budgetId, padding, 0, capabilities);
                }
            }
        }

        private int newPacketId(
            int partitionId,
            long partitionOffset)
        {
            final int packetId =
                mqtt.clientHighWaterMarks.inflight.allocate(0L, partitionId, partitionOffset);
            if (packetId != NO_PACKET_ID)
            {
                packetIds.add(packetId);
            }
            return packetId;
        }

        private void retainPacketId(
            int packetId)
        {
            packetIds.removeInt(packetId);
        }

        private void releasePacketId(
            int packetId)
        {
            packetIds.removeInt(packetId);
            mqtt.clientHighWaterMarks.inflight.release(packetId);
        }

        private void releasePacketIds()
        {
            packetIds.forEachOrderedInt(mqtt.clientHighWaterMarks.inflight::release);
            packetIds.clear();
            abandonRecovery();
        }

        private void abandonRecovery()
        {
            final KafkaRecoveryProxy abandoned = recovery;

            recoverable.clear();
            recovery = null;

            if (abandoned != null)
            {
                abandoned.doKafkaAbort(supplyTraceId.get(), 0L);
                abandoned.doKafkaReset(supplyTraceId.get());
            }
        }
    }

    private final class KafkaRecoveryProxy
    {
        private final KafkaSharedProxy shared;
        private final MqttKafkaPacket packet;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;

        private MessageConsumer kafka;
        private KafkaRecoveryDecoder decoder;
        private long affinity;
        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private KafkaRecoveryProxy(
            KafkaSharedProxy shared,
            MqttKafkaPacket packet)
        {
            this.shared = shared;
            this.packet = packet;
            this.originId = shared.originId;
            this.routedId = shared.routedId;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.decoder = decodeRecoveryInit;
        }

        private void onKafkaMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onKafkaBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onKafkaData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onKafkaEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onKafkaAbort(abort);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onKafkaFlush(flush);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onKafkaWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onKafkaReset(reset);
                break;
            }
        }

        private void onKafkaBegin(
            BeginFW begin)
        {
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();
            final int maximum = begin.maximum();
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge >= replyAck;

            replySeq = sequence;
            replyAck = acknowledge;
            replyMax = maximum;
            state = StreamState.openingReply(state);

            assert replyAck <= replySeq;

            doKafkaWindow(traceId, authorization, shared.mqtt.replyBud, shared.mqtt.replyPad, 0);
        }

        private void onKafkaData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final long budgetId = data.budgetId();
            final int reserved = data.reserved();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            if (replySeq > replyAck + replyMax)
            {
                shared.cleanup(traceId, authorization);
            }
            else
            {
                final int flags = data.flags();
                final OctetsFW payload = data.payload();
                final OctetsFW extension = data.extension();
                final ExtensionFW dataEx = extension.get(extensionRO::tryWrap);
                final KafkaDataExFW kafkaDataEx =
                    dataEx != null && dataEx.typeId() == kafkaTypeId ? extension.get(kafkaDataExRO::tryWrap) : null;
                final KafkaMergedDataExFW kafkaMergedDataEx =
                    kafkaDataEx != null && kafkaDataEx.kind() == KafkaDataExFW.KIND_MERGED ? kafkaDataEx.merged() : null;
                final KafkaMergedFetchDataExFW kafkaFetchDataEx =
                    kafkaMergedDataEx != null ? kafkaMergedDataEx.fetch() : null;

                decoder.decode(this, traceId, authorization, budgetId, reserved, flags, payload, kafkaFetchDataEx);

                doKafkaWindow(traceId, authorization, shared.mqtt.replyBud, shared.mqtt.replyPad, 0);
            }
        }

        private void onKafkaFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final int reserved = flush.reserved();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;
        }

        private void onKafkaEnd(
            EndFW end)
        {
            final long sequence = end.sequence();
            final long traceId = end.traceId();
            final long authorization = end.authorization();

            replySeq = sequence;
            state = StreamState.closeReply(state);

            onKafkaClosed(traceId, authorization);
        }

        private void onKafkaAbort(
            AbortFW abort)
        {
            final long sequence = abort.sequence();
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            replySeq = sequence;
            state = StreamState.closeReply(state);

            onKafkaClosed(traceId, authorization);
        }

        private void onKafkaReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();

            state = StreamState.closeInitial(state);

            onKafkaClosed(traceId, 0L);
        }

        private void onKafkaClosed(
            long traceId,
            long authorization)
        {
            if (decoder == decodeRecoveryInit)
            {
                doDropped(traceId, authorization);
            }
            else if (decoder == decodeRecoveryDeliver)
            {
                shared.cleanup(traceId, authorization);
            }
        }

        private void onKafkaWindow(
            WindowFW window)
        {
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();

            initialAck = acknowledge;
            initialMax = maximum;
            state = StreamState.openInitial(state);

            assert initialAck <= initialSeq;
        }

        private void doMqttRecordData(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int flags,
            OctetsFW payload,
            KafkaMergedFetchDataExFW kafkaFetchDataEx,
            long expireInterval)
        {
            final OctetsFW topic = kafkaFetchDataEx.key().value();

            final Flyweight metadata = newSharedRecord(packet.topic, packet.partitionId, packet.partitionOffset);

            final Flyweight mqttSubscribeDataEx = newSubscribeDataEx(topic, kafkaFetchDataEx.deferred(),
                packet.packetId, MqttQoS.EXACTLY_ONCE.value(), DUP_FLAG, shared.subscriptionId, expireInterval, metadata,
                kafkaFetchDataEx.buffer(), kafkaFetchDataEx.limit());

            shared.mqtt.doMqttData(traceId, authorization, budgetId, reserved, flags, payload, mqttSubscribeDataEx);
        }

        private void doRecovered(
            long traceId,
            long authorization)
        {
            decoder = decodeRecoveryIgnore;
            doKafkaEnd(traceId, authorization);
            doKafkaReset(traceId);
            shared.onRecovered(this, traceId, authorization, affinity);
        }

        private void doDropped(
            long traceId,
            long authorization)
        {
            decoder = decodeRecoveryIgnore;
            doKafkaEnd(traceId, authorization);
            doKafkaReset(traceId);
            shared.abandonPacket(this, packet, traceId, authorization, affinity);
        }

        private void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            this.affinity = affinity;
            state = StreamState.openingInitial(state);

            kafka = newKafkaRecoveryStream(this::onKafkaMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                initialMax, traceId, authorization, affinity, packet);
        }

        private void doKafkaEnd(
            long traceId,
            long authorization)
        {
            if (StreamState.initialOpened(state) && !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doEnd(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, authorization);
            }
        }

        private void doKafkaAbort(
            long traceId,
            long authorization)
        {
            if (StreamState.initialOpened(state) && !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doAbort(kafka, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax, traceId, authorization);
            }
        }

        private void doKafkaReset(
            long traceId)
        {
            if (StreamState.initialOpened(state) && !StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doReset(kafka, originId, routedId, replyId, replySeq, replyAck,
                    StreamState.closeReply(StreamState.abortingReply(state)), replyMax, traceId);
            }
        }

        private void doKafkaWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding,
            int capabilities)
        {
            if (decoder != decodeRecoveryIgnore && StreamState.replyOpening(state) && !StreamState.replyClosed(state))
            {
                final int replyWin = replyMax - (int) (replySeq - replyAck);
                final int newReplyWin = shared.mqtt.replyWindow();

                final int replyCredit = newReplyWin - replyWin;

                if (replyCredit > 0)
                {
                    replyAck += Math.min(replySeq - replyAck, replyCredit);
                    assert replyAck <= replySeq;

                    replyMax = newReplyWin + (int) (replySeq - replyAck);
                    assert replyMax >= 0;

                    state = StreamState.openReply(state);

                    doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                        traceId, authorization, budgetId, padding, 0, capabilities);
                }
            }
        }
    }

    @FunctionalInterface
    private interface KafkaSharedDecoder
    {
        void decode(
            KafkaSharedProxy shared,
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int flags,
            OctetsFW payload,
            KafkaShareDataExFW kafkaShareDataEx);
    }

    @FunctionalInterface
    private interface KafkaRecoveryDecoder
    {
        void decode(
            KafkaRecoveryProxy recovery,
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int flags,
            OctetsFW payload,
            KafkaMergedFetchDataExFW kafkaFetchDataEx);
    }

    private void decodeRecordInit(
        KafkaSharedProxy shared,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        int flags,
        OctetsFW payload,
        KafkaShareDataExFW kafkaShareDataEx)
    {
        if (kafkaShareDataEx != null && hasInit(flags))
        {
            final KafkaOffsetFW partition = kafkaShareDataEx.partition();
            shared.recordPartitionId = partition.partitionId();
            shared.recordPartitionOffset = partition.partitionOffset();

            helper.visit(kafkaShareDataEx.headers());

            final boolean expiring = helper.timeout != -1;
            final long remainingMillis = expiring ?
                kafkaShareDataEx.timestamp() + TimeUnit.SECONDS.toMillis(helper.timeout) - clock.millis() : 0L;
            final long expireInterval = expiring ? TimeUnit.MILLISECONDS.toSeconds(remainingMillis) : helper.timeout;

            if (expiring && remainingMillis < 0)
            {
                shared.decoder = decodeRecordSkip;
            }
            else
            {
                shared.doMqttRecordInit(traceId, authorization, budgetId, reserved, flags, payload, kafkaShareDataEx,
                    expireInterval);
            }

            if (hasFin(flags))
            {
                shared.doKafkaRecordFin(traceId, authorization);
            }
        }
    }

    private void decodeRecordDeliver(
        KafkaSharedProxy shared,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        int flags,
        OctetsFW payload,
        KafkaShareDataExFW kafkaShareDataEx)
    {
        shared.mqtt.doMqttData(traceId, authorization, budgetId, reserved, flags, payload, EMPTY_OCTETS);

        if (hasFin(flags))
        {
            shared.doKafkaRecordFin(traceId, authorization);
        }
    }

    private void decodeRecordSkip(
        KafkaSharedProxy shared,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        int flags,
        OctetsFW payload,
        KafkaShareDataExFW kafkaShareDataEx)
    {
        if (hasFin(flags))
        {
            shared.doKafkaRecordFin(traceId, authorization);
        }
    }

    private void decodeRecordRelease(
        KafkaSharedProxy shared,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        int flags,
        OctetsFW payload,
        KafkaShareDataExFW kafkaShareDataEx)
    {
        if (kafkaShareDataEx != null && hasInit(flags))
        {
            final KafkaOffsetFW partition = kafkaShareDataEx.partition();

            shared.doKafkaAcknowledge(traceId, authorization, partition.partitionId(), partition.partitionOffset(),
                KafkaShareAckType.RELEASE);

            if (!hasFin(flags))
            {
                shared.decoder = decodeRecordReleasing;
            }
        }
    }

    private void decodeRecordReleasing(
        KafkaSharedProxy shared,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        int flags,
        OctetsFW payload,
        KafkaShareDataExFW kafkaShareDataEx)
    {
        if (hasFin(flags))
        {
            shared.decoder = decodeRecordRelease;
        }
    }

    private void decodeRecordIgnore(
        KafkaSharedProxy shared,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        int flags,
        OctetsFW payload,
        KafkaShareDataExFW kafkaShareDataEx)
    {
    }

    private void decodeRecoveryInit(
        KafkaRecoveryProxy recovery,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        int flags,
        OctetsFW payload,
        KafkaMergedFetchDataExFW kafkaFetchDataEx)
    {
        if (kafkaFetchDataEx != null && hasInit(flags))
        {
            final MqttKafkaPacket packet = recovery.packet;
            final KafkaOffsetFW partition = kafkaFetchDataEx.partition();
            final boolean fetched =
                partition.partitionId() == packet.partitionId && partition.partitionOffset() == packet.partitionOffset;

            helper.visit(kafkaFetchDataEx.headers());

            final boolean expiring = helper.timeout != -1;
            final long expireInterval =
                expiring ? kafkaFetchDataEx.timestamp() + helper.timeout - clock.millis() : helper.timeout;

            if (fetched && !(expiring && expireInterval < 0))
            {
                recovery.decoder = decodeRecoveryDeliver;
                recovery.doMqttRecordData(traceId, authorization, budgetId, reserved, flags, payload, kafkaFetchDataEx,
                    expireInterval);

                if (hasFin(flags))
                {
                    recovery.doRecovered(traceId, authorization);
                }
            }
            else
            {
                recovery.doDropped(traceId, authorization);
            }
        }
    }

    private void decodeRecoveryDeliver(
        KafkaRecoveryProxy recovery,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        int flags,
        OctetsFW payload,
        KafkaMergedFetchDataExFW kafkaFetchDataEx)
    {
        recovery.shared.mqtt.doMqttData(traceId, authorization, budgetId, reserved, flags, payload, EMPTY_OCTETS);

        if (hasFin(flags))
        {
            recovery.doRecovered(traceId, authorization);
        }
    }

    private void decodeRecoveryIgnore(
        KafkaRecoveryProxy recovery,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        int flags,
        OctetsFW payload,
        KafkaMergedFetchDataExFW kafkaFetchDataEx)
    {
    }

    private Flyweight newSubscribeDataEx(
        OctetsFW topic,
        int deferred,
        int packetId,
        int qos,
        int flags,
        int subscriptionId,
        long expireInterval,
        Flyweight metadata,
        DirectBufferEx headersBuffer,
        int headersLimit)
    {
        return mqttDataExRW.wrap(extBuffer, 0, extBuffer.capacity())
            .typeId(mqttTypeId)
            .subscribe(b ->
            {
                b.deferred(deferred);
                b.topic(topic.buffer(), topic.offset(), topic.sizeof());
                if (packetId != NO_PACKET_ID)
                {
                    b.packetId(packetId);
                    b.qos(qos);
                }
                b.flags(flags);

                subscriptionIdsRW.wrap(subscriptionIdsBuffer, 0, subscriptionIdsBuffer.capacity());
                subscriptionIdsRW.item(si -> si.set(subscriptionId));
                b.subscriptionIds(subscriptionIdsRW.build());

                if (expireInterval != -1)
                {
                    b.expiryInterval((int) expireInterval);
                }
                if (helper.contentType != null)
                {
                    b.contentType(helper.contentType.buffer(), helper.contentType.offset(), helper.contentType.sizeof());
                }
                if (helper.format != null)
                {
                    b.format(f -> f.set(helper.format));
                }
                if (metadata.sizeof() > 0)
                {
                    b.metadata(m -> m.bytes(metadata.buffer(), metadata.offset(), metadata.sizeof()));
                }
                if (helper.replyKey != null)
                {
                    b.responseTopic(helper.replyKey.buffer(), helper.replyKey.offset(), helper.replyKey.sizeof());
                }
                if (helper.correlation != null)
                {
                    b.correlation(c -> c.bytes(helper.correlation));
                }

                for (int index = 0; index < helper.userPropertiesOffsets.size(); index++)
                {
                    final int o = helper.userPropertiesOffsets.getInt(index);
                    final KafkaHeaderFW header = kafkaHeaderRO.wrap(headersBuffer, o, headersLimit);
                    final OctetsFW name = header.name();
                    final OctetsFW value = header.value();
                    if (value != null)
                    {
                        b.propertiesItem(pi -> pi
                            .key(name.buffer(), name.offset(), name.sizeof())
                            .value(value.buffer(), value.offset(), value.sizeof()));
                    }
                }
            }).build();
    }

    private String shareGroupId(
        String shareName,
        String pattern,
        long epoch)
    {
        final String encodedFilter = Base64.getUrlEncoder().withoutPadding().encodeToString(pattern.getBytes(UTF_8));
        return String.format("%s.share.%s.%s.%d",
            groupIdPrefix.replace(GROUP_ID_DELIMITER, GROUP_ID_SEPARATOR),
            shareName.replace("%", "%25").replace(GROUP_ID_DELIMITER, "%3A"),
            encodedFilter,
            epoch);
    }

    private Flyweight newSharedRecord(
        String topic,
        int partitionId,
        long partitionOffset)
    {
        return sharedRecordRW.wrap(metadataBuffer, 0, metadataBuffer.capacity())
            .kind(MqttSharedRecordVersion.V1)
            .recordV1(v1 -> v1
                .topic(topic)
                .partitionId(partitionId)
                .partitionOffset(partitionOffset))
            .build();
    }

    private static boolean isShared(
        Array32FW<MqttTopicFilterFW> filters)
    {
        return filters.anyMatch(f -> f.shareName().asString() != null);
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
        long affinity)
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
        OctetsFW payload,
        Flyweight extension)
    {
        final DataFW frame = dataRW.wrap(writeBuffer, 0, writeBuffer.capacity())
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
            .payload(payload)
            .extension(extension.buffer(), extension.offset(), extension.sizeof())
            .build();

        receiver.accept(frame.typeId(), frame.buffer(), frame.offset(), frame.sizeof());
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
        int reserved,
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
            .reserved(reserved)
            .extension(extension.buffer(), extension.offset(), extension.sizeof())
            .build();

        receiver.accept(flush.typeId(), flush.buffer(), flush.offset(), flush.sizeof());
    }

    private void buildFilterConditions(
        KafkaFilterFW.Builder f,
        String pattern,
        MqttTopicFilterFW filter,
        String16FW clientId,
        int qos)
    {
        f.conditionsItem(ci -> buildHeaders(ci, pattern));
        boolean noLocal = (filter.flags() & NO_LOCAL_FLAG) != 0;
        if (noLocal)
        {
            final DirectBufferEx valueBuffer = clientId.value();
            f.conditionsItem(i -> i.not(n -> n.condition(c -> c.header(h ->
                h.nameLen(helper.kafkaLocalHeaderName.sizeof())
                    .name(helper.kafkaLocalHeaderName)
                    .valueLen(valueBuffer.capacity())
                    .value(valueBuffer, 0, valueBuffer.capacity())))));
        }

        final int maxQos = filter.qos();
        if (maxQos != qos || maxQos == MqttQoS.EXACTLY_ONCE.value())
        {
            for (int level = 0; level <= MqttQoS.EXACTLY_ONCE.value(); level++)
            {
                if (level != qos)
                {
                    final DirectBufferEx valueBuffer = qosNames.get(level).value();
                    f.conditionsItem(i -> i.not(n -> n.condition(c -> c.header(h ->
                        h.nameLen(helper.kafkaQosHeaderName.sizeof())
                            .name(helper.kafkaQosHeaderName)
                            .valueLen(valueBuffer.capacity())
                            .value(valueBuffer, 0, valueBuffer.capacity())))));
                }
            }
        }
        else
        {
            for (int level = 0; level < maxQos; level++)
            {
                final DirectBufferEx valueBuffer = qosNames.get(level).value();
                f.conditionsItem(i -> i.not(n -> n.condition(c -> c.header(h ->
                    h.nameLen(helper.kafkaQosHeaderName.sizeof())
                        .name(helper.kafkaQosHeaderName)
                        .valueLen(valueBuffer.capacity())
                        .value(valueBuffer, 0, valueBuffer.capacity())))));
            }
        }
    }

    private MessageConsumer newKafkaStream(
        MessageConsumer sender,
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
        String16FW clientId,
        String16FW topic,
        Array32FW<MqttTopicFilterFW> filters,
        int qos,
        KafkaOffsetType offsetType,
        Long2LongHashMap resumeOffsets)
    {
        final KafkaBeginExFW kafkaBeginEx =
            kafkaBeginExRW.wrap(writeBuffer, BeginFW.FIELD_OFFSET_EXTENSION, writeBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m ->
                {
                    m.capabilities(c -> c.set(KafkaCapabilities.FETCH_ONLY));
                    m.topic(topic);
                    if (qos >= MqttQoS.AT_LEAST_ONCE.value() &&
                        !(sessionStateStoreConfigured || sessionStateStoredClient.test(clientId.asString())))
                    {
                        m.groupId(groupIdPrefix + "-" + clientId.asString());
                    }
                    if (resumeOffsets != null && !resumeOffsets.isEmpty())
                    {
                        resumeOffsets.forEach((partitionId, nextOffset) ->
                            m.partitionsItem(p -> p
                                .partitionId(partitionId.intValue())
                                .partitionOffset(nextOffset)));
                    }
                    else
                    {
                        m.partitionsItem(p ->
                            p.partitionId(offsetType.value())
                                .partitionOffset(offsetType.value()));
                    }
                    filters.forEach(filter ->
                        forEachAlternative(filter.pattern().asString(), alternative ->
                            m.filtersItem(f -> buildFilterConditions(f, alternative, filter, clientId, qos))));
                    m.evaluation(b -> b.set(KafkaEvaluation.EAGER));
                })
                .build();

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
            .extension(kafkaBeginEx.buffer(), kafkaBeginEx.offset(), kafkaBeginEx.sizeof())
            .build();

        MessageConsumer receiver =
            streamFactory.newStream(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof(), sender);

        receiver.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());

        return receiver;
    }

    private MessageConsumer newKafkaShareStream(
        MessageConsumer sender,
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
        String16FW topic,
        String groupId,
        String pattern)
    {
        final KafkaBeginExFW kafkaBeginEx =
            kafkaBeginExRW.wrap(writeBuffer, BeginFW.FIELD_OFFSET_EXTENSION, writeBuffer.capacity())
                .typeId(kafkaTypeId)
                .share(s -> s
                    .groupId(groupId)
                    .topic(topic)
                    .filtersItem(f -> f.conditionsItem(ci -> buildHeaders(ci, pattern))))
                .build();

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
            .extension(kafkaBeginEx.buffer(), kafkaBeginEx.offset(), kafkaBeginEx.sizeof())
            .build();

        MessageConsumer receiver =
            streamFactory.newStream(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof(), sender);

        receiver.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());

        return receiver;
    }

    private MessageConsumer newKafkaRecoveryStream(
        MessageConsumer sender,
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
        MqttKafkaPacket packet)
    {
        final KafkaBeginExFW kafkaBeginEx =
            kafkaBeginExRW.wrap(writeBuffer, BeginFW.FIELD_OFFSET_EXTENSION, writeBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m -> m
                    .capabilities(c -> c.set(KafkaCapabilities.FETCH_ONLY))
                    .topic(packet.topic)
                    .partitionsItem(p -> p
                        .partitionId(packet.partitionId)
                        .partitionOffset(packet.partitionOffset)
                        .stableOffset(KafkaOffsetType.HISTORICAL.value())
                        .latestOffset(KafkaOffsetType.HISTORICAL.value())))
                .build();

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
            .extension(kafkaBeginEx.buffer(), kafkaBeginEx.offset(), kafkaBeginEx.sizeof())
            .build();

        MessageConsumer receiver =
            streamFactory.newStream(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof(), sender);

        receiver.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());

        return receiver;
    }

    private MessageConsumer newKafkaBootstrapStream(
        MessageConsumer sender,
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
        String16FW topic)
    {
        final KafkaBeginExFW kafkaBeginEx =
            kafkaBeginExRW.wrap(writeBuffer, BeginFW.FIELD_OFFSET_EXTENSION, writeBuffer.capacity())
                .typeId(kafkaTypeId)
                .bootstrap(b -> b
                    .topic(topic))
                .build();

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
            .extension(kafkaBeginEx.buffer(), kafkaBeginEx.offset(), kafkaBeginEx.sizeof())
            .build();

        MessageConsumer receiver =
            streamFactory.newStream(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof(), sender);

        receiver.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());

        return receiver;
    }

    private static void forEachAlternative(
        String pattern,
        Consumer<String> alternative)
    {
        final String parentLevel = parentLevelPattern(pattern);
        if (parentLevel != null)
        {
            alternative.accept(parentLevel);
        }
        alternative.accept(pattern);
    }

    private static String parentLevelPattern(
        String pattern)
    {
        final int parentLength = pattern.length() - MQTT_PARENT_LEVEL_WILDCARD_SUFFIX.length();
        return parentLength > 0 && pattern.endsWith(MQTT_PARENT_LEVEL_WILDCARD_SUFFIX)
            ? pattern.substring(0, parentLength)
            : null;
    }

    private void buildHeaders(
        KafkaConditionFW.Builder conditionBuilder,
        String pattern)
    {
        filterPattern = pattern;
        conditionBuilder.headers(filterHeadersWriter);
    }

    private void writeFilterHeaders(
        KafkaHeadersFW.Builder headersBuilder)
    {
        headersBuilder.nameLen(helper.kafkaFilterHeaderName.sizeof());
        headersBuilder.name(helper.kafkaFilterHeaderName);

        final int patternLength = filterPattern.length();
        int levelStart = 0;
        int levelEnd;

        do
        {
            levelEnd = filterPattern.indexOf('/', levelStart);
            if (levelEnd == -1)
            {
                levelEnd = patternLength;
            }

            final int levelLength = levelEnd - levelStart;
            final char level = levelLength == 1 ? filterPattern.charAt(levelStart) : 0;

            if (level == MQTT_SINGLE_LEVEL_WILDCARD)
            {
                headersBuilder.valuesItem(singleLevelSkipWriter);
            }
            else if (level == MQTT_MULTI_LEVEL_WILDCARD)
            {
                headersBuilder.valuesItem(multiLevelSkipWriter);
            }
            else
            {
                topicLevelLength = topicLevelBuffer.putStringWithoutLengthUtf8(0, filterPattern, levelStart, levelEnd);
                headersBuilder.valuesItem(topicLevelValueWriter);
            }

            levelStart = levelEnd + 1;
        }
        while (levelStart <= patternLength);
    }

    private void doWindow(
        MessageConsumer sender,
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
        int padding,
        int minimum,
        int capabilities)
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
            .minimum(minimum)
            .capabilities(capabilities)
            .build();

        sender.accept(window.typeId(), window.buffer(), window.offset(), window.sizeof());
    }

    private void doReset(
        MessageConsumer sender,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId)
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
            .build();

        sender.accept(reset.typeId(), reset.buffer(), reset.offset(), reset.sizeof());
    }

    private void doReset(
        MessageConsumer sender,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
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
            .extension(extension.buffer(), extension.offset(), extension.sizeof())
            .build();

        sender.accept(reset.typeId(), reset.buffer(), reset.offset(), reset.sizeof());
    }

    private ClientHighWaterMarks attachSharedStream(
        String16FW clientId)
    {
        final ClientHighWaterMarks marks = supplyClientMarks(clientId.asString());
        marks.sharedStreams++;

        return marks;
    }

    private ClientHighWaterMarks supplyClientMarks(
        String clientId)
    {
        return highWaterMarksByClient.computeIfAbsent(clientId, ClientHighWaterMarks::new);
    }

    private void detachSharedStream(
        ClientHighWaterMarks marks)
    {
        marks.sharedStreams--;
        removeClient(marks);
    }

    private void removeClient(
        ClientHighWaterMarks marks)
    {
        if (marks.unused() && highWaterMarksByClient.get(marks.clientId) == marks)
        {
            highWaterMarksByClient.remove(marks.clientId);
        }
    }

    private String16FW newString16FW(
        String16FW value)
    {
        return new String16FW().wrap(value.buffer(), value.offset(), value.limit());
    }

    private static final class Subscription
    {
        private final int id;
        private final String16FW filter;
        private final int qos;
        private final int flags;

        Subscription(
            int id,
            String16FW filter,
            int qos,
            int flags)
        {
            this.id = id;
            this.filter = filter;
            this.qos = qos;
            this.flags = flags;
        }
    }

    private static final class PartitionOffset
    {
        public final long topicKey;
        public final int partitionId;
        public final long offset;

        PartitionOffset(
            long topicKey,
            int partitionId,
            long offset)
        {
            this.topicKey = topicKey;
            this.partitionId = partitionId;
            this.offset = offset;
        }
    }

    private static class OffsetCommit
    {
        final PartitionOffset partitionOffset;
        final int qos;
        final MqttOffsetStateFlags state;
        final int packetId;

        OffsetCommit(
            OffsetCommit offsetCommit)
        {
            this.partitionOffset = offsetCommit.partitionOffset;
            this.qos = offsetCommit.qos;
            this.state = offsetCommit.state;
            this.packetId = offsetCommit.packetId;
        }

        OffsetCommit(
            PartitionOffset partitionOffset,
            int qos,
            MqttOffsetStateFlags state,
            int packetId)
        {
            this.partitionOffset = partitionOffset;
            this.qos = qos;
            this.state = state;
            this.packetId = packetId;
        }
    }

    private static class DeferredOffsetCommit extends  OffsetCommit
    {
        final KafkaProxy proxy;

        DeferredOffsetCommit(
            OffsetCommit offsetCommit,
            KafkaProxy proxy)
        {
            super(offsetCommit);
            this.proxy = proxy;
        }

        public void commit(
            long traceId,
            long authorization,
            long budgetId,
            int reserved)
        {
            proxy.doKafkaConsumerFlush(traceId, authorization, budgetId, reserved,
                partitionOffset.partitionId, partitionOffset.offset, qos, state, packetId);
        }
    }

    private static final class OutboundPartition
    {
        final int qos;
        final String topic;
        final int partitionId;
        final long nextOffset;

        OutboundPartition(
            int qos,
            String topic,
            int partitionId,
            long nextOffset)
        {
            this.qos = qos;
            this.topic = topic;
            this.partitionId = partitionId;
            this.nextOffset = nextOffset;
        }
    }

    private static final class ClientHighWaterMarks
    {
        final String clientId;
        final Long2ObjectHashMap<OffsetHighWaterMark> marks;
        final List<MqttSubscribeProxy> streams;
        MqttSubscribeProxy outboundReply;
        final MqttKafkaPacketIds inflight;
        final List<OutboundPartition> outbound;
        final Long2ObjectHashMap<String> topicNames;

        private int sharedStreams;

        ClientHighWaterMarks(
            String clientId)
        {
            this.clientId = clientId;
            this.marks = new Long2ObjectHashMap<>();
            this.streams = new ArrayList<>();
            this.inflight = new MqttKafkaPacketIds();
            this.outbound = new ArrayList<>();
            this.topicNames = new Long2ObjectHashMap<>();
        }

        private boolean unused()
        {
            return streams.isEmpty() && sharedStreams == 0;
        }
    }

    private static final class OffsetHighWaterMark
    {
        private static final int INITIAL_CAPACITY = 16;

        private Long2ObjectHashMap<DeferredOffsetCommit> deferredOffsetCommits;
        private long[] unacknowledged;
        private int unacknowledgedCount;

        OffsetHighWaterMark()
        {
            this.unacknowledged = new long[INITIAL_CAPACITY];
        }

        public void awaitAcknowledge(
            long offset)
        {
            final int index = Arrays.binarySearch(unacknowledged, 0, unacknowledgedCount, offset);

            if (index < 0)
            {
                final int insertAt = -index - 1;

                if (unacknowledgedCount == unacknowledged.length)
                {
                    unacknowledged = Arrays.copyOf(unacknowledged, unacknowledgedCount << 1);
                }

                System.arraycopy(unacknowledged, insertAt, unacknowledged, insertAt + 1, unacknowledgedCount - insertAt);
                unacknowledged[insertAt] = offset;
                unacknowledgedCount++;
            }
        }

        public boolean awaitingAcknowledge(
            long offset)
        {
            return Arrays.binarySearch(unacknowledged, 0, unacknowledgedCount, offset) >= 0;
        }

        public boolean nextAcknowledge(
            long offset)
        {
            return unacknowledgedCount > 0 && unacknowledged[0] == offset;
        }

        public void acknowledge(
            long offset)
        {
            final int index = Arrays.binarySearch(unacknowledged, 0, unacknowledgedCount, offset);

            if (index >= 0)
            {
                System.arraycopy(unacknowledged, index + 1, unacknowledged, index, unacknowledgedCount - index - 1);
                unacknowledgedCount--;
            }

            if (deferredOffsetCommits != null)
            {
                deferredOffsetCommits.remove(offset);
            }
        }

        public DeferredOffsetCommit nextDeferred()
        {
            return unacknowledgedCount == 0 || deferredOffsetCommits == null
                ? null
                : deferredOffsetCommits.get(unacknowledged[0]);
        }

        public void deferOffsetCommit(
            OffsetCommit offsetCommit,
            KafkaProxy proxy)
        {
            if (deferredOffsetCommits == null)
            {
                deferredOffsetCommits = new Long2ObjectHashMap<>();
            }

            deferredOffsetCommits.put(offsetCommit.partitionOffset.offset, new DeferredOffsetCommit(offsetCommit, proxy));
        }
    }

    private long topicPartitionKey(
        long topicKey,
        int partitionId)
    {
        return 31 * (31 + Long.hashCode(topicKey)) + partitionId;
    }
}
