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

import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaAckMode.IN_SYNC_REPLICAS;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaAckMode.NONE;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.util.Flags.COMPLETE;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasFin;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasInit;

import java.nio.ByteOrder;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.function.LongUnaryOperator;

import org.agrona.BitUtil;
import org.agrona.collections.Int2IntHashMap;
import org.agrona.collections.Int2ObjectHashMap;
import org.agrona.collections.IntArrayList;
import org.agrona.collections.Long2LongHashMap;
import org.agrona.collections.Long2ObjectHashMap;
import org.agrona.collections.LongArrayList;

import io.aklivity.zilla.runtime.binding.mqtt.kafka.config.MqttKafkaRouteConfig;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfiguration;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.config.MqttKafkaBindingConfig;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.config.MqttKafkaHeaderHelper;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream.MqttKafkaPublishMetadata.KafkaOffsetMetadata;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream.MqttKafkaPublishMetadata.KafkaSessionOffsetsHelper;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream.MqttKafkaPublishMetadata.OffsetsListener;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.Array32FW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaAckMode;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaCapabilities;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaHeaderFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaKeyFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaOffsetFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttKafkaSessionOffsetsFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttPayloadFormat;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttPayloadFormatFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttPublishFlags;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttPublishOffsetMetadataFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttQoS;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttUserPropertyFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.ExtensionFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaFlushExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaMergedDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaMergedFlushExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaMergedProduceDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaMergedProduceFlushExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaResetExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttFlushExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttPublishBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttPublishDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttResetExFW;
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

public class MqttKafkaPublishFactory implements MqttKafkaStreamFactory
{
    private static final int QUEUED_FRAME_HEADER = 44;
    private static final int QUEUED_FRAME_LENGTH_OFFSET = 0;
    private static final int QUEUED_FRAME_FLAGS_OFFSET = 4;
    private static final int QUEUED_FRAME_RESERVED_OFFSET = 8;
    private static final int QUEUED_FRAME_TRACE_ID_OFFSET = 12;
    private static final int QUEUED_FRAME_AUTHORIZATION_OFFSET = 20;
    private static final int QUEUED_FRAME_BUDGET_ID_OFFSET = 28;
    private static final int QUEUED_FRAME_PAYLOAD_LENGTH_OFFSET = 36;
    private static final int QUEUED_FRAME_EXTENSION_LENGTH_OFFSET = 40;
    private static final OctetsFW EMPTY_OCTETS = new OctetsFW().wrap(new UnsafeBufferEx(new byte[0]), 0, 0);
    private static final String KAFKA_TYPE_NAME = "kafka";
    private static final String MQTT_TYPE_NAME = "mqtt";
    private static final byte SLASH_BYTE = (byte) '/';
    private static final int PUBLISH_FLAGS_RETAINED_MASK = 1 << MqttPublishFlags.RETAIN.value();
    private static final int MQTT_PACKET_TOO_LARGE = 0x95;
    private static final int MQTT_QUOTA_EXCEEDED = 0x97;
    private static final int MQTT_IMPLEMENTATION_SPECIFIC_ERROR = 0x83;
    private static final int KAFKA_ERROR_RECORD_LIST_TOO_LARGE = 18;
    private static final int KAFKA_ERROR_MESSAGE_TOO_LARGE = 10;
    private static final Int2IntHashMap MQTT_REASON_CODES;
    private static final Int2IntHashMap MQTT_ACKNOWLEDGEMENT_REASON_CODES;
    private static final int OFFSET_METADATA_VERSION = 1;
    private static final String OFFSETS_KEY_POSTFIX = "#offsets";
    private static final KafkaAckMode KAFKA_DEFAULT_ACK_MODE = KafkaAckMode.LEADER_ONLY;

    static
    {
        final Int2IntHashMap reasonCodes = new Int2IntHashMap(MQTT_IMPLEMENTATION_SPECIFIC_ERROR);

        reasonCodes.put(KAFKA_ERROR_RECORD_LIST_TOO_LARGE, MQTT_PACKET_TOO_LARGE);
        reasonCodes.put(KAFKA_ERROR_MESSAGE_TOO_LARGE, MQTT_PACKET_TOO_LARGE);

        MQTT_REASON_CODES = reasonCodes;

        final Int2IntHashMap acknowledgementReasonCodes = new Int2IntHashMap(MQTT_IMPLEMENTATION_SPECIFIC_ERROR);

        acknowledgementReasonCodes.put(KAFKA_ERROR_RECORD_LIST_TOO_LARGE, MQTT_QUOTA_EXCEEDED);
        acknowledgementReasonCodes.put(KAFKA_ERROR_MESSAGE_TOO_LARGE, MQTT_QUOTA_EXCEEDED);

        MQTT_ACKNOWLEDGEMENT_REASON_CODES = acknowledgementReasonCodes;
    }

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

    private final ExtensionFW extensionRO = new ExtensionFW();
    private final OctetsFW payloadRO = new OctetsFW();
    private final OctetsFW queuedPayloadRO = new OctetsFW();
    private final OctetsFW queuedExtensionRO = new OctetsFW();
    private final MqttBeginExFW mqttBeginExRO = new MqttBeginExFW();
    private final MqttDataExFW mqttDataExRO = new MqttDataExFW();
    private final KafkaResetExFW kafkaResetExRO = new KafkaResetExFW();
    private final KafkaFlushExFW kafkaFlushExRO = new KafkaFlushExFW();

    private final KafkaBeginExFW.Builder kafkaBeginExRW = new KafkaBeginExFW.Builder();
    private final KafkaFlushExFW.Builder kafkaFlushExRW = new KafkaFlushExFW.Builder();
    private final KafkaDataExFW.Builder kafkaDataExRW = new KafkaDataExFW.Builder();
    private final MqttResetExFW.Builder mqttResetExRW = new MqttResetExFW.Builder();
    private final MqttFlushExFW.Builder mqttFlushExRW = new MqttFlushExFW.Builder();
    private final MqttPublishOffsetMetadataFW.Builder mqttOffsetMetadataRW = new MqttPublishOffsetMetadataFW.Builder();
    private final MqttKafkaOffsetHex offsetHex = new MqttKafkaOffsetHex();
    private final Array32FW.Builder<KafkaHeaderFW.Builder, KafkaHeaderFW> kafkaHeadersRW =
        new Array32FW.Builder<>(new KafkaHeaderFW.Builder(), new KafkaHeaderFW());
    private final MutableDirectBufferEx expiryBuffer = new UnsafeBufferEx(new byte[Integer.BYTES]);
    private final OctetsFW expiryRO = new OctetsFW();
    private OctetsFW headerKey;
    private OctetsFW headerValue;
    private final Consumer<KafkaHeaderFW.Builder> headerWriter = h -> h
        .nameLen(headerKey.sizeof())
        .name(headerKey)
        .valueLen(headerValue.sizeof())
        .value(headerValue);

    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx extBuffer;
    private final BufferPool queuePool;
    private final MutableDirectBufferEx kafkaHeadersBuffer;
    private final MutableDirectBufferEx offsetBuffer;
    private final BindingHandler streamFactory;
    private final LongUnaryOperator supplyInitialId;
    private final LongUnaryOperator supplyReplyId;
    private final MqttKafkaHeaderHelper helper;
    private final int kafkaTypeId;
    private final int mqttTypeId;
    private final LongFunction<MqttKafkaBindingConfig> supplyBinding;
    private final String16FW binaryFormat;
    private final String16FW textFormat;
    private final String16FW retainHeaderValue;
    private final Int2ObjectHashMap<String16FW> qosLevels;
    private final LongFunction<MqttKafkaPublishMetadata> supplyClientMetadata;
    private final KafkaSessionOffsetsHelper sessionOffsetsHelper;

    public MqttKafkaPublishFactory(
        MqttKafkaConfiguration config,
        EngineContext context,
        LongFunction<MqttKafkaBindingConfig> supplyBinding,
        LongFunction<MqttKafkaPublishMetadata> supplyClientMetadata)
    {
        this.clock = context.clock();
        this.kafkaTypeId = context.supplyTypeId(KAFKA_TYPE_NAME);
        this.mqttTypeId = context.supplyTypeId(MQTT_TYPE_NAME);
        this.writeBuffer = context.writeBuffer("write");
        this.extBuffer = context.writeBuffer("extension");
        this.queuePool = context.bufferPool();
        this.kafkaHeadersBuffer = context.writeBuffer("kafkaHeaders");
        this.offsetBuffer = context.writeBuffer("offset");
        this.helper = new MqttKafkaHeaderHelper();
        this.streamFactory = context.streamFactory();
        this.supplyInitialId = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.supplyBinding = supplyBinding;
        this.binaryFormat = new String16FW(MqttPayloadFormat.BINARY.name());
        this.textFormat = new String16FW(MqttPayloadFormat.TEXT.name());
        this.retainHeaderValue = new String16FW("1");
        this.qosLevels = new Int2ObjectHashMap<>();
        this.qosLevels.put(0, new String16FW("0"));
        this.qosLevels.put(1, new String16FW("1"));
        this.qosLevels.put(2, new String16FW("2"));
        this.supplyClientMetadata = supplyClientMetadata;
        this.sessionOffsetsHelper =
            new KafkaSessionOffsetsHelper(context.writeBuffer("sessionOffsets"));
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
        final long affinity = begin.affinity();
        final OctetsFW extension = begin.extension();
        final MqttBeginExFW mqttBeginEx = extension.get(mqttBeginExRO::tryWrap);

        assert mqttBeginEx.kind() == MqttBeginExFW.KIND_PUBLISH;
        final MqttPublishBeginExFW mqttPublishBeginEx = mqttBeginEx.publish();

        final MqttKafkaBindingConfig binding = supplyBinding.apply(routedId);

        final MqttKafkaRouteConfig resolved = binding != null ?
            binding.resolve(authorization, mqttPublishBeginEx.topic().asString()) : null;
        MessageConsumer newStream = null;

        final int qos = mqttPublishBeginEx.qos();
        final int qosMax = binding.publishQosMax().value();

        if (mqttPublishBeginEx.qos() > qosMax)
        {
            return null;
        }
        else if (resolved != null)
        {
            final long resolvedId = resolved.id;
            final String16FW messagesTopic = resolved.with.resolveMessages();
            final MqttPublishProxy proxy = new MqttPublishProxy(mqtt, originId, routedId, initialId, resolvedId, affinity,
                binding, messagesTopic, binding.retainedTopic(), qos, binding.clients);
            newStream = proxy::onMqttMessage;
        }

        return newStream;
    }

    public final class MqttPublishProxy
    {
        private static final Consumer<KafkaOffsetFW.Builder> COMMIT_OFFSET_PARTITION =
            p -> p.partitionId(-1).partitionOffset(-1);

        private final MessageConsumer mqtt;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final LongArrayList unackedSeqs = new LongArrayList();
        private int queueSlot = NO_SLOT;
        private int queueSlotOffset;
        private int queueSlotProgress;
        private int queueSlotReserved;
        private final OffsetsListener offsetsListener = this::drainQueue;
        private final IntArrayList unackedPacketIds = new IntArrayList();
        private final LongArrayList inboundUnackedSeqs = new LongArrayList();
        private final IntArrayList inboundUnackedPacketIds = new IntArrayList();
        private final List<KafkaOffsetMetadata> inboundUnackedOffsets = new ArrayList<>();
        private final List<Function<String, String>> clients;

        private KafkaMessagesProxy messages;
        private KafkaRetainedProxy retained;
        private int rejectedReasonCode;
        private final Consumer<DataFW> publishMqttData = this::onMqttDataPublished;
        private final Consumer<DataFW> rejectMqttData = this::onMqttDataRejected;
        private Consumer<DataFW> mqttDataHandler = publishMqttData;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private long affinity;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private KafkaKeyFW key;
        private KafkaKeyFW hashKey;

        private Array32FW<String16FW> topicNameHeaders;
        private DirectBufferEx constantHeaderItems;
        private int constantHeaderCount;
        private int constantHeaderMaxLength;
        private OctetsFW clientIdOctets;
        private String16FW clientId;
        private String16FW clientIdOffsets;
        private String16FW sessionsTopic;
        private boolean retainAvailable;
        private int publishFlags;
        private int packetId;
        private int qos;
        private KafkaOffsetCommitStream offsetCommit;
        private MqttKafkaPublishMetadata clientMetadata;
        private Long2ObjectHashMap<KafkaOffsetMetadata> offsets;
        private List<KafkaOffsetMetadata> orderedOffsets;
        private MqttKafkaPacketPartitions partitions;
        private Long2LongHashMap leaderEpochs;

        private final Consumer<KafkaKeyFW.Builder> commitOffsetKey = b -> b
            .length(clientIdOffsets.length())
            .value(clientIdOffsets.value(), 0, clientIdOffsets.length());
        private final Consumer<KafkaKeyFW.Builder> commitOffsetHashKey = b -> b
            .length(clientId.length())
            .value(clientId.value(), 0, clientId.length());
        private final Consumer<KafkaMergedProduceDataExFW.Builder> commitOffsetProduce = mp -> mp
            .deferred(0)
            .timestamp(clock.millis())
            .partition(COMMIT_OFFSET_PARTITION)
            .key(commitOffsetKey)
            .hashKey(commitOffsetHashKey);
        private final Consumer<KafkaMergedDataExFW.Builder> commitOffsetMerged =
            m -> m.produce(commitOffsetProduce);

        private int produceDeferred;
        private long produceProducerId;
        private short produceProducerEpoch;
        private long producePartitionOffset;
        private final Consumer<String16FW> filterHeaderWriter = th -> addHeader(helper.kafkaFilterHeaderName, th);
        private final Consumer<MqttUserPropertyFW> propertyHeaderWriter = property ->
            addHeader(property.key(), property.value());
        private final Consumer<KafkaKeyFW.Builder> hashKeyWriter = this::setHashKey;
        private final Consumer<KafkaKeyFW.Builder> keyWriter = b -> b.set(key);
        private final Consumer<KafkaOffsetFW.Builder> producePartitionWriter = p -> p
            .partitionId(-1)
            .partitionOffset(producePartitionOffset);
        private final Consumer<KafkaMergedProduceDataExFW.Builder> produceWriter = mp -> mp
            .deferred(produceDeferred)
            .timestamp(clock.millis())
            .producerId(produceProducerId)
            .producerEpoch(produceProducerEpoch)
            .partition(producePartitionWriter)
            .key(keyWriter)
            .hashKey(hashKeyWriter)
            .headers(kafkaHeadersRW.build());
        private final Consumer<KafkaMergedDataExFW.Builder> produceMerged = m -> m.produce(produceWriter);

        private MqttPublishProxy(
            MessageConsumer mqtt,
            long originId,
            long routedId,
            long initialId,
            long resolvedId,
            long affinity,
            MqttKafkaBindingConfig binding,
            String16FW kafkaMessagesTopic,
            String16FW kafkaRetainedTopic,
            int qos,
            List<Function<String, String>> clients)
        {
            this.mqtt = mqtt;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.affinity = affinity;
            this.qos = qos;
            if (qos == MqttQoS.EXACTLY_ONCE.value())
            {
                this.offsetCommit = new KafkaOffsetCommitStream(routedId, resolvedId, this);
            }
            this.messages = new KafkaMessagesProxy(routedId, resolvedId, affinity, this, kafkaMessagesTopic);
            this.retained = new KafkaRetainedProxy(routedId, resolvedId, affinity, this, kafkaRetainedTopic);
            this.clients = clients;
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

            assert mqttBeginEx.kind() == MqttBeginExFW.KIND_PUBLISH;
            final MqttPublishBeginExFW mqttPublishBeginEx = mqttBeginEx.publish();
            String topicName = mqttPublishBeginEx.topic().asString();
            assert topicName != null;

            this.qos = mqttPublishBeginEx.qos();

            final String16FW clientId = mqttPublishBeginEx.clientId();
            final MutableDirectBufferEx clientIdBuffer = new UnsafeBufferEx(new byte[clientId.sizeof() + 2]);
            this.clientIdOctets = new OctetsFW.Builder().wrap(clientIdBuffer, 0, clientIdBuffer.capacity())
                .set(clientId.value(), 0, mqttPublishBeginEx.clientId().length()).build();

            String[] topicHeaders = topicName.split("/", -1);
            final OctetsFW[] topicNameHeaders = new OctetsFW[topicHeaders.length];

            final int topicNameHeadersBufferSize = topicName.length() - (topicNameHeaders.length - 1) +
                topicNameHeaders.length * 2 + BitUtil.SIZE_OF_INT + BitUtil.SIZE_OF_INT; //Array32FW count, length
            final MutableDirectBufferEx topicNameHeadersBuffer = new UnsafeBufferEx(new byte[topicNameHeadersBufferSize]);

            final Array32FW.Builder<String16FW.Builder, String16FW> topicNameHeadersRW =
                new Array32FW.Builder<>(new String16FW.Builder(), new String16FW());
            topicNameHeadersRW.wrap(topicNameHeadersBuffer, 0, topicNameHeadersBuffer.capacity());

            for (int i = 0; i < topicHeaders.length; i++)
            {
                String16FW topicHeader = new String16FW(topicHeaders[i]);
                topicNameHeadersRW.item(h -> h.set(topicHeader));
            }
            this.topicNameHeaders = topicNameHeadersRW.build();
            encodeConstantHeaders();

            final DirectBufferEx topicNameBuffer = mqttPublishBeginEx.topic().value();
            final MutableDirectBufferEx keyBuffer = new UnsafeBufferEx(new byte[topicNameBuffer.capacity() + 4]);
            key = new KafkaKeyFW.Builder()
                .wrap(keyBuffer, 0, keyBuffer.capacity())
                .length(topicNameBuffer.capacity())
                .value(topicNameBuffer, 0, topicNameBuffer.capacity())
                .build();

            final String clientHashKey = clientHashKey(topicName);
            if (clientHashKey != null)
            {
                final DirectBufferEx clientHashKeyBuffer = new String16FW(clientHashKey).value();
                final MutableDirectBufferEx hashKeyBuffer = new UnsafeBufferEx(new byte[clientHashKeyBuffer.capacity() + 4]);
                hashKey = new KafkaKeyFW.Builder()
                    .wrap(hashKeyBuffer, 0, hashKeyBuffer.capacity())
                    .length(clientHashKeyBuffer.capacity())
                    .value(clientHashKeyBuffer, 0, clientHashKeyBuffer.capacity())
                    .build();
            }
            this.retainAvailable = (mqttPublishBeginEx.flags() & 1 << MqttPublishFlags.RETAIN.value()) != 0;

            if (qos == MqttQoS.EXACTLY_ONCE.value())
            {
                this.clientMetadata = supplyClientMetadata.apply(affinity);
                this.offsets = clientMetadata.offsets;
                this.orderedOffsets = clientMetadata.orderedOffsets;
                this.partitions = clientMetadata.partitions;
                this.leaderEpochs = clientMetadata.leaderEpochs;
                this.clientId = clientMetadata.clientId;
                this.sessionsTopic = clientMetadata.sessionsTopic;
                this.clientIdOffsets = new String16FW(clientMetadata.clientId.asString() + OFFSETS_KEY_POSTFIX);

                if (sessionsTopic == null)
                {
                    this.offsetCommit = null;
                }
            }

            if (offsetCommit != null)
            {
                offsetCommit.doKafkaBegin(traceId, authorization, affinity, retainAvailable);
            }
            else
            {
                messages.doKafkaBegin(traceId, authorization, affinity, qos);
                if (retainAvailable)
                {
                    retained.doKafkaBegin(traceId, authorization, affinity, qos);
                }
            }
        }

        private void onMqttData(
            DataFW data)
        {
            if (hasInit(data.flags()))
            {
                mqttDataHandler = qos == MqttQoS.AT_LEAST_ONCE.value() && !kafkaOpened() ?
                    rejectMqttData : publishMqttData;
            }

            if (qos == MqttQoS.EXACTLY_ONCE.value() && (queueSlot != NO_SLOT || exchangeUnfinished() || !offsetsReady()))
            {
                onMqttDataQueued(data);
            }
            else
            {
                mqttDataHandler.accept(data);
            }
        }

        private void onMqttDataQueued(
            DataFW data)
        {
            final long traceId = data.traceId();
            final int reserved = data.reserved();
            final OctetsFW payload = data.payload();
            final OctetsFW extension = data.extension();
            final int payloadLength = payload != null ? payload.sizeof() : -1;
            final int extensionLength = extension.sizeof();
            final int length = QUEUED_FRAME_HEADER + Math.max(payloadLength, 0) + extensionLength;

            assert data.acknowledge() <= data.sequence();
            assert data.sequence() >= initialSeq;

            initialSeq = data.sequence() + reserved;

            assert initialAck <= initialSeq;

            if (queueSlot == NO_SLOT)
            {
                queueSlot = queuePool.acquire(initialId);

                if (queueSlot != NO_SLOT && !offsetsReady())
                {
                    clientMetadata.offsetsListeners.add(offsetsListener);
                }
            }

            if (queueSlot == NO_SLOT || queueSlotOffset + length > queuePool.slotCapacity())
            {
                onMqttDataQueueExhausted(traceId, data.authorization());
            }
            else
            {
                final MutableDirectBufferEx queue = queuePool.buffer(queueSlot);
                int offset = queueSlotOffset;
                queue.putInt(offset + QUEUED_FRAME_LENGTH_OFFSET, length);
                queue.putInt(offset + QUEUED_FRAME_FLAGS_OFFSET, data.flags());
                queue.putInt(offset + QUEUED_FRAME_RESERVED_OFFSET, reserved);
                queue.putLong(offset + QUEUED_FRAME_TRACE_ID_OFFSET, traceId);
                queue.putLong(offset + QUEUED_FRAME_AUTHORIZATION_OFFSET, data.authorization());
                queue.putLong(offset + QUEUED_FRAME_BUDGET_ID_OFFSET, data.budgetId());
                queue.putInt(offset + QUEUED_FRAME_PAYLOAD_LENGTH_OFFSET, payloadLength);
                queue.putInt(offset + QUEUED_FRAME_EXTENSION_LENGTH_OFFSET, extensionLength);
                offset += QUEUED_FRAME_HEADER;

                if (payloadLength > 0)
                {
                    queue.putBytes(offset, payload.buffer(), payload.offset(), payloadLength);
                    offset += payloadLength;
                }

                queue.putBytes(offset, extension.buffer(), extension.offset(), extensionLength);

                queueSlotOffset += length;
                queueSlotReserved += reserved;
            }
        }

        private void onMqttDataQueueExhausted(
            long traceId,
            long authorization)
        {
            cleanupQueue();
            doMqttReset(traceId, emptyRO);
            messages.doKafkaAbort(traceId, authorization);
            if (retainAvailable)
            {
                retained.doKafkaAbort(traceId, authorization);
            }
            if (offsetCommit != null)
            {
                offsetCommit.doKafkaAbort(traceId, authorization);
            }
        }

        private boolean exchangeUnfinished()
        {
            return offsetCommit != null && !offsetCommit.unfinishedKafkas.isEmpty();
        }

        private boolean offsetsReady()
        {
            return offsets.get(offsetKey(messages.topicString, messages.qos2PartitionId)) != null;
        }

        private void onKafkaFinished(
            long traceId,
            long authorization)
        {
            if (!exchangeUnfinished())
            {
                drainQueue(traceId, authorization);
            }
        }

        private void drainQueue(
            long traceId,
            long authorization)
        {
            if (queueSlot != NO_SLOT)
            {
                final MutableDirectBufferEx queue = queuePool.buffer(queueSlot);

                while (queueSlotProgress < queueSlotOffset && !exchangeUnfinished() && offsetsReady())
                {
                    final int offset = queueSlotProgress;
                    final int length = queue.getInt(offset + QUEUED_FRAME_LENGTH_OFFSET);
                    final int flags = queue.getInt(offset + QUEUED_FRAME_FLAGS_OFFSET);
                    final int reserved = queue.getInt(offset + QUEUED_FRAME_RESERVED_OFFSET);
                    final long frameTraceId = queue.getLong(offset + QUEUED_FRAME_TRACE_ID_OFFSET);
                    final long frameAuthorization = queue.getLong(offset + QUEUED_FRAME_AUTHORIZATION_OFFSET);
                    final long budgetId = queue.getLong(offset + QUEUED_FRAME_BUDGET_ID_OFFSET);
                    final int payloadLength = queue.getInt(offset + QUEUED_FRAME_PAYLOAD_LENGTH_OFFSET);
                    final int extensionLength = queue.getInt(offset + QUEUED_FRAME_EXTENSION_LENGTH_OFFSET);
                    final int payloadOffset = offset + QUEUED_FRAME_HEADER;
                    final int extensionOffset = payloadOffset + Math.max(payloadLength, 0);

                    final OctetsFW payload = payloadLength != -1 ?
                        queuedPayloadRO.wrap(queue, payloadOffset, payloadOffset + payloadLength) : null;
                    final OctetsFW extension = queuedExtensionRO.wrap(queue, extensionOffset, extensionOffset + extensionLength);

                    queueSlotProgress += length;
                    queueSlotReserved -= reserved;

                    publishData(frameTraceId, frameAuthorization, budgetId, reserved, flags, payload, extension);
                }

                if (queueSlotProgress == queueSlotOffset)
                {
                    cleanupQueue();
                }
                else if (queueSlotProgress != 0)
                {
                    queue.putBytes(0, queue, queueSlotProgress, queueSlotOffset - queueSlotProgress);
                    queueSlotOffset -= queueSlotProgress;
                    queueSlotProgress = 0;
                }
            }

            doMqttWindow(traceId, authorization, 0, 0, 0);
        }

        private void cleanupQueue()
        {
            if (queueSlot != NO_SLOT)
            {
                clientMetadata.offsetsListeners.remove(offsetsListener);
                queuePool.release(queueSlot);
                queueSlot = NO_SLOT;
                queueSlotOffset = 0;
                queueSlotProgress = 0;
                queueSlotReserved = 0;
            }
        }

        private void onMqttDataRejected(
            DataFW data)
        {
            final int flags = data.flags();
            final OctetsFW extension = data.extension();

            initialSeq = data.sequence() + data.reserved();

            if (hasInit(flags))
            {
                packetId = extension.get(mqttDataExRO::tryWrap).publish().packetId();
            }

            trackUnacked(flags);
        }

        private void onMqttDataPublished(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final long budgetId = data.budgetId();
            final int reserved = data.reserved();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence + reserved;

            assert initialAck <= initialSeq;

            publishData(traceId, authorization, budgetId, reserved, data.flags(), data.payload(), data.extension());
        }

        private void publishData(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int flags,
            OctetsFW payload,
            OctetsFW extension)
        {
            int kafkaFlags = flags;
            Flyweight kafkaDataEx = emptyRO;
            MqttDataExFW mqttDataEx = null;
            if (extension.sizeof() > 0)
            {
                mqttDataEx = mqttDataExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit());
            }

            int deferred;

            if (hasInit(flags))
            {
                assert mqttDataEx.kind() == MqttDataExFW.KIND_PUBLISH;
                final MqttPublishDataExFW mqttPublishDataEx = mqttDataEx.publish();
                kafkaHeadersRW.wrap(kafkaHeadersBuffer, 0, kafkaHeadersBuffer.capacity());
                kafkaHeadersRW.items(constantHeaderItems, 0, constantHeaderItems.capacity(),
                    constantHeaderCount, constantHeaderMaxLength);

                if (mqttPublishDataEx.expiryInterval() != -1)
                {
                    expiryBuffer.putInt(0, mqttPublishDataEx.expiryInterval(), ByteOrder.BIG_ENDIAN);
                    addHeader(helper.kafkaTimeoutHeaderName, expiryRO.wrap(expiryBuffer, 0, expiryBuffer.capacity()));
                }

                if (mqttPublishDataEx.contentType().length() != -1)
                {
                    addHeader(helper.kafkaContentTypeHeaderName, mqttPublishDataEx.contentType());
                }

                if (payload.sizeof() != 0 && mqttPublishDataEx.format() != null &&
                    !mqttPublishDataEx.format().get().equals(MqttPayloadFormat.NONE))
                {
                    addHeader(helper.kafkaFormatHeaderName, mqttPublishDataEx.format());
                }

                if (mqttPublishDataEx.responseTopic().length() != -1)
                {
                    final String16FW responseTopic = mqttPublishDataEx.responseTopic();
                    addHeader(helper.kafkaReplyToHeaderName, messages.topic);
                    addHeader(helper.kafkaReplyKeyHeaderName, responseTopic);

                    addFiltersHeader(responseTopic);
                }

                if (mqttPublishDataEx.correlation().bytes() != null)
                {
                    addHeader(helper.kafkaCorrelationHeaderName, mqttPublishDataEx.correlation().bytes());
                }

                mqttPublishDataEx.properties().forEach(propertyHeaderWriter);

                addHeader(helper.kafkaQosHeaderName, qosLevels.get(mqttPublishDataEx.qos()));
                addRetainHeader(mqttPublishDataEx.flags());

                deferred = mqttPublishDataEx.deferred();

                long producerId;
                short producerEpoch;
                long producerSequence;

                if (qos == MqttQoS.EXACTLY_ONCE.value())
                {
                    kafkaFlags = releasableFlags(flags);
                    final long offsetKey = offsetKey(messages.topicString, messages.qos2PartitionId);
                    final KafkaOffsetMetadata metadata = offsets.get(offsetKey);
                    producerId = metadata.producerId;
                    producerEpoch = metadata.producerEpoch;
                    producerSequence = metadata.nextSequence();
                }
                else
                {
                    producerId = -1;
                    producerEpoch = -1;
                    producerSequence = -1;
                }

                produceDeferred = deferred;
                produceProducerId = producerId;
                produceProducerEpoch = producerEpoch;
                producePartitionOffset = producerSequence;

                kafkaDataEx = kafkaDataExRW
                    .wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(kafkaTypeId)
                    .merged(produceMerged)
                    .build();

                publishFlags = mqttPublishDataEx.flags();
                packetId = mqttPublishDataEx.packetId();
            }
            else
            {
                deferred = 0;
                if (qos == MqttQoS.EXACTLY_ONCE.value())
                {
                    kafkaFlags = releasableFlags(flags);
                }
            }

            messages.doKafkaData(traceId, authorization, budgetId, reserved, kafkaFlags, payload, kafkaDataEx);

            trackUnacked(flags);

            if (hasFin(flags) && qos == MqttQoS.EXACTLY_ONCE.value())
            {
                doCommitOffsetIncomplete(traceId, authorization, messages.topicString,
                    messages.qos2PartitionId, packetId, messages);
            }

            if (retainAvailable)
            {
                if (hasPublishFlagRetained(publishFlags))
                {
                    long producerId;
                    short producerEpoch;
                    long producerSequence;

                    if (qos == MqttQoS.EXACTLY_ONCE.value())
                    {
                        kafkaFlags = releasableFlags(flags);
                        final long offsetKey = offsetKey(retained.topicString, retained.qos2PartitionId);
                        final KafkaOffsetMetadata metadata = offsets.get(offsetKey);
                        producerId = metadata.producerId;
                        producerEpoch = metadata.producerEpoch;
                        producerSequence = metadata.nextSequence();

                        produceDeferred = deferred;
                        produceProducerId = producerId;
                        produceProducerEpoch = producerEpoch;
                        producePartitionOffset = producerSequence;

                        kafkaDataEx = kafkaDataExRW
                            .wrap(extBuffer, 0, extBuffer.capacity())
                            .typeId(kafkaTypeId)
                            .merged(produceMerged)
                            .build();
                    }

                    final OctetsFW retainedValue = payload == null || payload.sizeof() == 0 ? null : payload;
                    retained.doKafkaData(traceId, authorization, budgetId, reserved, kafkaFlags, retainedValue, kafkaDataEx);

                    if (hasFin(flags) && qos == MqttQoS.EXACTLY_ONCE.value())
                    {
                        doCommitOffsetIncomplete(traceId, authorization, retained.topicString,
                            retained.qos2PartitionId, packetId, retained);
                    }
                }
                else
                {
                    final KafkaFlushExFW kafkaFlushEx =
                        kafkaFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                            .typeId(kafkaTypeId)
                            .merged(m -> m.fetch(f -> f
                                .partition(p -> p.partitionId(-1).partitionOffset(-1))
                                .capabilities(c -> c.set(KafkaCapabilities.PRODUCE_ONLY))
                                .key(key)))
                            .build();
                    retained.doKafkaFlush(traceId, authorization, budgetId, reserved, kafkaFlushEx);
                }
            }

            if (hasFin(flags) && qos != MqttQoS.EXACTLY_ONCE.value())
            {
                publishFlags = 0;
            }
        }

        private void trackUnacked(
            int flags)
        {
            if (hasFin(flags) && qos == MqttQoS.AT_LEAST_ONCE.value())
            {
                unackedSeqs.addLong(initialSeq);
                unackedPacketIds.addInt(packetId);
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
            cleanupQueue();

            assert initialAck <= initialSeq;

            messages.doKafkaEnd(traceId, initialSeq, authorization);
            if (retainAvailable)
            {
                retained.doKafkaEnd(traceId, initialSeq, authorization);
            }
            if (offsetCommit != null)
            {
                offsetCommit.doKafkaEnd(traceId, authorization);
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
            cleanupQueue();

            assert initialAck <= initialSeq;

            messages.doKafkaAbort(traceId, authorization);
            if (retainAvailable)
            {
                retained.doKafkaAbort(traceId, authorization);
            }
            if (offsetCommit != null)
            {
                offsetCommit.doKafkaAbort(traceId, authorization);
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

            messages.doKafkaReset(traceId);
            if (retainAvailable)
            {
                retained.doKafkaReset(traceId);
            }
            if (offsetCommit != null)
            {
                offsetCommit.doKafkaReset(traceId);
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

            assert replyAck <= replySeq;

            messages.doKafkaWindow(traceId, authorization, budgetId, padding, capabilities);
            if (retainAvailable)
            {
                retained.doKafkaWindow(traceId, authorization, budgetId, padding, capabilities);
            }
        }

        private void doMqttBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            if (!StreamState.replyOpening(state))
            {
                replySeq = messages.replySeq;
                replyAck = messages.replyAck;
                replyMax = messages.replyMax;
                state = StreamState.openingReply(state);

                doBegin(mqtt, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, affinity);
            }
        }

        private void doMqttFlush(
            long traceId,
            long authorization,
            int packetId,
            int reasonCode)
        {
            final MqttFlushExFW mqttFlushEx =
                mqttFlushExRW.wrap(extBuffer, FlushFW.FIELD_OFFSET_EXTENSION, extBuffer.capacity())
                    .typeId(mqttTypeId)
                    .publish(p -> p.packetId(packetId).reasonCode(reasonCode))
                    .build();

            doFlush(mqtt, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, 0L, 0, mqttFlushEx);
        }

        private boolean kafkaOpened()
        {
            return StreamState.initialOpened(messages.state) &&
                (!retainAvailable || StreamState.initialOpened(retained.state));
        }

        private void onKafkaMessagesFailed(
            long traceId,
            long authorization,
            int reasonCode)
        {
            rejectedReasonCode = reasonCode;

            messages = new KafkaMessagesProxy(messages.originId, messages.routedId, messages.mqttAffinity, this,
                messages.topic);
            messages.doKafkaBegin(traceId, authorization, affinity, qos);
        }

        private void onKafkaRetainedFailed(
            long traceId,
            long authorization,
            int reasonCode)
        {
            rejectedReasonCode = reasonCode;

            retained = new KafkaRetainedProxy(retained.originId, retained.routedId, retained.mqttAffinity, this,
                retained.topic);
            retained.doKafkaBegin(traceId, authorization, affinity, qos);
        }

        private void onKafkaOpened(
            long traceId,
            long authorization)
        {
            if (kafkaOpened())
            {
                while (!unackedSeqs.isEmpty())
                {
                    unackedSeqs.removeAt(0);
                    doMqttFlush(traceId, authorization, unackedPacketIds.removeAt(0), rejectedReasonCode);
                }
            }
        }

        private int rollbackUnacknowledged(
            long traceId,
            long authorization)
        {
            final KafkaOffsetMetadata messagesOffsets = offsets != null
                ? offsets.get(offsetKey(messages.topicString, messages.qos2PartitionId))
                : null;
            final KafkaOffsetMetadata retainedOffsets = messagesOffsets != null && retainAvailable
                ? offsets.get(offsetKey(retained.topicString, retained.qos2PartitionId))
                : null;

            final int rolledBack = messagesOffsets != null
                ? messagesOffsets.rollbackUnacknowledged(retainedOffsets,
                    packetId -> partitions.remove(packetId, messages.topicString, messages.qos2PartitionId),
                    packetId -> partitions.remove(packetId, retained.topicString, retained.qos2PartitionId))
                : 0;

            if (rolledBack > 0 && offsetCommit != null)
            {
                offsetCommit.unfinishedKafkas.clear();
                offsetCommit.unfinishedSeqs.clear();
                doCommitOffsets(traceId, authorization);
            }

            return rolledBack;
        }

        private void doMqttAbort(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                replySeq = messages.replySeq;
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
                replySeq = messages.replySeq;
                state = StreamState.closeReply(state);

                doEnd(mqtt, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization);
            }
        }

        private void doMqttReset(
            long traceId,
            Flyweight extension)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                cleanupQueue();

                doReset(mqtt, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax, traceId, extension);
            }
        }

        private void doMqttWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding,
            int capabilities)
        {
            final int messagesNoAck = (int)(messages.initialSeq - messages.initialAck);
            final int retainedNoAck = (int)(retained.initialSeq - retained.initialAck);
            final int newInitialNoAck = (retainAvailable ? Math.max(messagesNoAck, retainedNoAck) : messagesNoAck) +
                queueSlotReserved;
            final int messagesBudget = messages.initialMax - messagesNoAck - queueSlotReserved;
            final int retainedBudget = retained.initialMax - retainedNoAck - queueSlotReserved;
            final int kafkaBudget = retainAvailable ? Math.min(messagesBudget, retainedBudget) : messagesBudget;
            final int newInitialBudget = qos == MqttQoS.EXACTLY_ONCE.value() ?
                Math.max(Math.min(kafkaBudget, queuePool.slotCapacity() - queueSlotOffset), 0) : kafkaBudget;
            final int newInitialMax = newInitialBudget + newInitialNoAck;
            final long newInitialAck = Math.max(initialAck, initialSeq - newInitialNoAck);

            if (StreamState.initialOpened(messages.state) &&
                (!retainAvailable || StreamState.initialOpened(retained.state)) &&
                (initialAck != newInitialAck || initialMax != newInitialMax))
            {
                initialAck = newInitialAck;
                initialMax = newInitialMax;

                while (!unackedSeqs.isEmpty() && unackedSeqs.getLong(0) <= initialAck)
                {
                    unackedSeqs.removeAt(0);
                    unackedPacketIds.removeAt(0);
                }

                while (!inboundUnackedSeqs.isEmpty() && inboundUnackedSeqs.getLong(0) <= initialAck)
                {
                    inboundUnackedSeqs.removeAt(0);
                    inboundUnackedOffsets.remove(0).unackedPacketIds.removeInt(inboundUnackedPacketIds.removeAt(0));
                }

                int minimum = 0;
                if (qos == MqttQoS.EXACTLY_ONCE.value())
                {
                    minimum = initialMax;
                }

                assert initialAck <= initialSeq;
                doWindow(mqtt, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, budgetId,
                    qos == MqttQoS.EXACTLY_ONCE.value() ? padding + QUEUED_FRAME_HEADER : padding,
                    minimum, capabilities);
            }
        }

        private String clientHashKey(
            String topicName)
        {
            String clientHashKey = null;
            if (clients != null)
            {
                for (Function<String, String> client : clients)
                {
                    clientHashKey = client.apply(topicName);
                    break;
                }
            }
            return clientHashKey;
        }

        private void encodeConstantHeaders()
        {
            kafkaHeadersRW.wrap(kafkaHeadersBuffer, 0, kafkaHeadersBuffer.capacity());
            topicNameHeaders.forEach(filterHeaderWriter);
            addHeader(helper.kafkaLocalHeaderName, clientIdOctets);

            final Array32FW<KafkaHeaderFW> headers = kafkaHeadersRW.build();
            final DirectBufferEx items = headers.items();
            final MutableDirectBufferEx encoded = new UnsafeBufferEx(new byte[items.capacity()]);
            encoded.putBytes(0, items, 0, items.capacity());

            constantHeaderItems = encoded;
            constantHeaderCount = headers.fieldCount();
            headers.forEach(header -> constantHeaderMaxLength = Math.max(constantHeaderMaxLength, header.sizeof()));
        }

        private void doCommitOffsetIncomplete(
            long traceId,
            long authorization,
            String topic,
            int partitionId,
            int packetId,
            KafkaProxy kafka)
        {
            final long offsetKey = offsetKey(topic, partitionId);
            final KafkaOffsetMetadata metadata = offsets.get(offsetKey);
            metadata.packetIds.add(packetId);
            partitions.add(packetId, topic, partitionId);

            metadata.unackedPacketIds.addInt(packetId);
            inboundUnackedSeqs.addLong(initialSeq);
            inboundUnackedPacketIds.addInt(packetId);
            inboundUnackedOffsets.add(metadata);

            if (offsetCommit != null)
            {
                doCommitOffsets(traceId, authorization);
                offsetCommit.unfinishedKafkas.add(kafka);
                offsetCommit.unfinishedSeqs.addLong(offsetCommit.initialSeq);
            }
        }

        private void doCommitOffsets(
            long traceId,
            long authorization)
        {
            final MqttKafkaSessionOffsetsFW sessionOffsets = sessionOffsetsHelper.encode(orderedOffsets);

            final Flyweight offsetsDataEx = kafkaDataExRW
                .wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(commitOffsetMerged)
                .build();

            offsetCommit.doKafkaData(traceId, authorization, 0, COMPLETE, sessionOffsets, offsetsDataEx);
        }

        private int releasableFlags(
            int flags)
        {
            return offsetCommit != null ? flags & ~FIN : flags;
        }

        private void setHashKey(
            KafkaKeyFW.Builder builder)
        {
            if (hashKey != null)
            {
                builder.set(hashKey);
            }
        }

        private void addFiltersHeader(
            String16FW responseTopic)
        {
            final DirectBufferEx responseBuffer = responseTopic.value();
            final int capacity = responseBuffer.capacity();

            int offset = 0;
            int matchAt = 0;
            while (offset >= 0 && offset < capacity && matchAt != -1)
            {
                matchAt = indexOfByte(responseBuffer, offset, capacity, SLASH_BYTE);
                if (matchAt != -1)
                {
                    addHeader(helper.kafkaReplyFilterHeaderName, responseBuffer, offset, matchAt - offset);
                    offset = matchAt + 1;
                }
            }
            addHeader(helper.kafkaReplyFilterHeaderName, responseBuffer, offset, capacity - offset);
        }
    }

    private void addRetainHeader(
        int publishFlags)
    {
        if (hasPublishFlagRetained(publishFlags))
        {
            addHeader(helper.kafkaRetainHeaderName, retainHeaderValue);
        }
    }

    private void addHeader(
        OctetsFW key,
        OctetsFW value)
    {
        headerKey = key;
        headerValue = value;
        kafkaHeadersRW.item(headerWriter);
    }

    private void addHeader(
        OctetsFW key,
        MqttPayloadFormatFW format)
    {
        String16FW value = format.get() == MqttPayloadFormat.BINARY ? binaryFormat : textFormat;
        addHeader(key, value);
    }

    private void addHeader(
        OctetsFW key,
        String16FW value)
    {
        DirectBufferEx buffer = value.value();
        kafkaHeadersRW.item(h ->
        {
            h.nameLen(key.sizeof());
            h.name(key);
            h.valueLen(value.length());
            h.value(buffer, 0, buffer.capacity());
        });
    }

    private void addHeader(
        OctetsFW key,
        DirectBufferEx buffer,
        int offset,
        int length)
    {
        kafkaHeadersRW.item(h ->
        {
            h.nameLen(key.sizeof());
            h.name(key);
            h.valueLen(length);
            h.value(buffer, offset, length);
        });
    }

    private void addHeader(
        String16FW key,
        String16FW value)
    {
        DirectBufferEx keyBuffer = key.value();
        DirectBufferEx valueBuffer = value.value();
        kafkaHeadersRW.item(h ->
        {
            h.nameLen(key.length());
            h.name(keyBuffer, 0, keyBuffer.capacity());
            h.valueLen(value.length());
            h.value(valueBuffer, 0, valueBuffer.capacity());
        });
    }

    private static int indexOfByte(
        DirectBufferEx buffer,
        int offset,
        int limit,
        byte value)
    {
        int byteAt = -1;
        for (int index = offset; index < limit; index++)
        {
            if (buffer.getByte(index) == value)
            {
                byteAt = index;
                break;
            }
        }
        return byteAt;
    }

    private static boolean hasPublishFlagRetained(
        int publishFlags)
    {
        return (publishFlags & PUBLISH_FLAGS_RETAINED_MASK) != 0;
    }

    public abstract class KafkaProxy
    {
        protected MessageConsumer kafka;
        protected long mqttAffinity;
        protected final long originId;
        protected final long routedId;
        protected final long initialId;
        protected final long replyId;
        protected final String16FW topic;
        protected final String topicString;

        protected MqttPublishProxy delegate;
        protected int state;

        protected long initialSeq;
        protected long initialAck;
        protected int initialMax;
        protected int initialPad;

        protected long replySeq;
        protected long replyAck;
        protected int replyMax;
        protected int replyPad;
        protected int qos2PartitionId = -1;

        public KafkaProxy(
            long originId,
            long routedId,
            long mqttAffinity,
            MqttPublishProxy delegate,
            String16FW topic)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.mqttAffinity = mqttAffinity;
            this.delegate = delegate;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.topic = topic;
            this.topicString = topic.asString().intern();
        }

        abstract void doKafkaData(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int flags,
            OctetsFW payload,
            Flyweight extension);

        public void sendKafkaFinData(
            long traceId,
            long authorization)
        {
            doKafkaData(traceId, authorization, 0, 0, FIN, EMPTY_OCTETS, EMPTY_OCTETS);
            delegate.onKafkaFinished(traceId, authorization);
        }
    }

    public final class KafkaMessagesProxy extends KafkaProxy
    {
        public KafkaMessagesProxy(
            long originId,
            long routedId,
            long mqttAffinity,
            MqttPublishProxy delegate,
            String16FW topic)
        {
            super(originId, routedId, mqttAffinity, delegate, topic);
        }

        public void onKafkaMessage(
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

            delegate.doMqttBegin(traceId, authorization, affinity);
            doKafkaWindow(traceId, authorization, 0, 0, 0);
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
            doKafkaReset(traceId);
            delegate.doMqttAbort(traceId, authorization);
        }

        private void onKafkaFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final long traceId = flush.traceId();
            final long authorization = flush.authorization();
            final long reserved = flush.reserved();
            final OctetsFW extension = flush.extension();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            final ExtensionFW flushEx = extension.get(extensionRO::tryWrap);
            final KafkaFlushExFW kafkaFlushEx =
                flushEx != null && flushEx.typeId() == kafkaTypeId ? extension.get(kafkaFlushExRO::tryWrap) : null;
            final KafkaMergedFlushExFW kafkaMergedFlushEx =
                kafkaFlushEx != null && kafkaFlushEx.kind() == KafkaFlushExFW.KIND_MERGED ? kafkaFlushEx.merged() : null;
            final KafkaMergedProduceFlushExFW kafkaMergedProduceFlushEx = kafkaMergedFlushEx != null &&
                kafkaMergedFlushEx.kind() == KafkaMergedFlushExFW.KIND_PRODUCE ? kafkaMergedFlushEx.produce() : null;

            if (kafkaMergedProduceFlushEx != null)
            {
                this.qos2PartitionId = kafkaMergedProduceFlushEx.partitionId();

                if (!delegate.retainAvailable || delegate.retained.qos2PartitionId != -1)
                {
                    delegate.doMqttWindow(traceId, authorization, 0, 0, 0);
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

            delegate.doMqttEnd(traceId, authorization);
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

            delegate.rollbackUnacknowledged(traceId, authorization);
            delegate.doMqttAbort(traceId, authorization);
        }

        private void onKafkaReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final long traceId = reset.traceId();

            assert acknowledge <= sequence;
            assert acknowledge >= initialAck;

            initialAck = acknowledge;

            assert initialAck <= initialSeq;

            final OctetsFW extension = reset.extension();
            final ExtensionFW resetEx = extension.get(extensionRO::tryWrap);
            final KafkaResetExFW kafkaResetEx =
                resetEx != null && resetEx.typeId() == kafkaTypeId ? extension.get(kafkaResetExRO::tryWrap) : null;

            if (delegate.qos == MqttQoS.AT_LEAST_ONCE.value() && StreamState.initialOpened(state))
            {
                final int reasonCode = kafkaResetEx != null ?
                    MQTT_ACKNOWLEDGEMENT_REASON_CODES.get(kafkaResetEx.error()) : MQTT_IMPLEMENTATION_SPECIFIC_ERROR;

                state = StreamState.closeInitial(state);
                doKafkaReset(traceId);
                delegate.onKafkaMessagesFailed(traceId, reset.authorization(), reasonCode);
            }
            else
            {
                Flyweight mqttResetEx = EMPTY_OCTETS;
                if (kafkaResetEx != null)
                {
                    mqttResetEx = mqttResetExRW
                        .wrap(extBuffer, 0, extBuffer.capacity())
                        .typeId(mqttTypeId)
                        .reasonCode(MQTT_REASON_CODES.get(kafkaResetEx.error()))
                        .build();
                }

                if (delegate.rollbackUnacknowledged(traceId, reset.authorization()) > 0)
                {
                    delegate.doMqttAbort(traceId, reset.authorization());
                }
                else
                {
                    delegate.doMqttReset(traceId, mqttResetEx);
                }
            }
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
            final boolean wasOpen = StreamState.initialOpened(state);

            assert acknowledge <= sequence;
            assert acknowledge >= initialAck;
            assert maximum >= initialMax;

            initialAck = acknowledge;
            initialMax = maximum;
            initialPad = padding;
            state = StreamState.openInitial(state);

            assert initialAck <= initialSeq;

            if (!wasOpen)
            {
                delegate.onKafkaOpened(traceId, authorization);
            }

            if (wasOpen || delegate.qos < MqttQoS.EXACTLY_ONCE.value())
            {
                delegate.doMqttWindow(traceId, authorization, budgetId, padding, capabilities);
            }
            else
            {
                final KafkaKeyFW hashKey = delegate.hashKey != null ? delegate.hashKey : delegate.key;
                final KafkaFlushExFW kafkaFlushEx =
                    kafkaFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                        .typeId(kafkaTypeId)
                        .merged(m -> m.produce(p -> p.hashKey(hashKey)))
                        .build();
                doKafkaFlush(traceId, authorization, 0, kafkaFlushEx);
            }
        }

        private void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity,
            int qos)
        {
            initialSeq = delegate.initialSeq;
            initialAck = delegate.initialSeq;
            initialMax = delegate.initialMax - (int)(delegate.initialSeq - delegate.initialAck);

            if (!StreamState.initialOpening(state))
            {
                state = StreamState.openingInitial(state);

                kafka = newKafkaStream(this::onKafkaMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                        initialMax,
                    traceId, authorization, affinity, topic, qos);
            }
        }

        void doKafkaData(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int flags,
            OctetsFW payload,
            Flyweight extension)
        {
            doData(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, budgetId, flags, reserved, payload, extension);

            initialSeq += reserved;

            assert initialSeq <= initialAck + initialMax;
        }

        private void doKafkaFlush(
            long traceId,
            long authorization,
            long budgetId,
            KafkaFlushExFW extension)
        {
            doFlush(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, budgetId, initialPad, extension);
        }

        private void doKafkaEnd(
            long traceId,
            long sequence,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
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
                state = StreamState.closeInitial(state);

                doAbort(kafka, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax, traceId, authorization);
            }
        }

        private void doKafkaReset(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doReset(kafka, originId, routedId, replyId, replySeq, replyAck,
                    StreamState.closeReply(StreamState.abortingReply(state)), replyMax, traceId, EMPTY_OCTETS);
            }
        }

        private void doKafkaWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding,
            int capabilities)
        {
            replyAck = delegate.replyAck;
            replyMax = delegate.replyMax;
            replyPad = delegate.replyPad;

            state = StreamState.openReply(state);

            doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, padding, replyPad, capabilities);
        }
    }

    final class KafkaRetainedProxy extends KafkaProxy
    {
        KafkaRetainedProxy(
            long originId,
            long routedId,
            long mqttAffinity,
            MqttPublishProxy delegate,
            String16FW topic)
        {
            super(originId, routedId, mqttAffinity, delegate, topic);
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

            delegate.doMqttBegin(traceId, authorization, affinity);
            doKafkaWindow(traceId, authorization, 0, 0, 0);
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
            doKafkaReset(traceId);

            delegate.doMqttAbort(traceId, authorization);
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

            delegate.doMqttEnd(traceId, authorization);
        }

        private void onKafkaFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final long traceId = flush.traceId();
            final long authorization = flush.authorization();
            final long reserved = flush.reserved();
            final OctetsFW extension = flush.extension();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            final ExtensionFW flushEx = extension.get(extensionRO::tryWrap);
            final KafkaFlushExFW kafkaFlushEx =
                flushEx != null && flushEx.typeId() == kafkaTypeId ? extension.get(kafkaFlushExRO::tryWrap) : null;
            final KafkaMergedFlushExFW kafkaMergedFlushEx =
                kafkaFlushEx != null && kafkaFlushEx.kind() == KafkaFlushExFW.KIND_MERGED ? kafkaFlushEx.merged() : null;
            final KafkaMergedProduceFlushExFW kafkaMergedProduceFlushEx = kafkaMergedFlushEx != null &&
                kafkaMergedFlushEx.kind() == KafkaMergedFlushExFW.KIND_PRODUCE ? kafkaMergedFlushEx.produce() : null;

            if (kafkaMergedProduceFlushEx != null)
            {
                this.qos2PartitionId = kafkaMergedProduceFlushEx.partitionId();

                if (delegate.messages.qos2PartitionId != -1)
                {
                    delegate.doMqttWindow(traceId, authorization, 0, 0, 0);
                }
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

            delegate.rollbackUnacknowledged(traceId, authorization);
            delegate.doMqttAbort(traceId, authorization);
        }

        private void onKafkaReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final long traceId = reset.traceId();

            assert acknowledge <= sequence;
            assert acknowledge >= initialAck;

            initialAck = acknowledge;

            assert initialAck <= initialSeq;

            final OctetsFW extension = reset.extension();
            final ExtensionFW resetEx = extension.get(extensionRO::tryWrap);
            final KafkaResetExFW kafkaResetEx =
                resetEx != null && resetEx.typeId() == kafkaTypeId ? extension.get(kafkaResetExRO::tryWrap) : null;

            if (delegate.qos == MqttQoS.AT_LEAST_ONCE.value() && StreamState.initialOpened(state))
            {
                final int reasonCode = kafkaResetEx != null ?
                    MQTT_ACKNOWLEDGEMENT_REASON_CODES.get(kafkaResetEx.error()) : MQTT_IMPLEMENTATION_SPECIFIC_ERROR;

                state = StreamState.closeInitial(state);
                doKafkaReset(traceId);
                delegate.onKafkaRetainedFailed(traceId, reset.authorization(), reasonCode);
            }
            else
            {
                Flyweight mqttResetEx = EMPTY_OCTETS;
                if (kafkaResetEx != null)
                {
                    mqttResetEx = mqttResetExRW
                        .wrap(extBuffer, 0, extBuffer.capacity())
                        .typeId(mqttTypeId)
                        .reasonCode(MQTT_REASON_CODES.get(kafkaResetEx.error()))
                        .build();
                }

                if (delegate.rollbackUnacknowledged(traceId, reset.authorization()) > 0)
                {
                    delegate.doMqttAbort(traceId, reset.authorization());
                }
                else
                {
                    delegate.doMqttReset(traceId, mqttResetEx);
                }
            }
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
            final boolean wasOpen = StreamState.initialOpened(state);

            assert acknowledge <= sequence;
            assert acknowledge >= initialAck;
            assert maximum >= initialMax;

            initialAck = acknowledge;
            initialPad = padding;
            initialMax = maximum;
            state = StreamState.openInitial(state);

            assert initialAck <= initialSeq;

            if (!wasOpen)
            {
                delegate.onKafkaOpened(traceId, authorization);
            }

            if (wasOpen)
            {
                delegate.doMqttWindow(traceId, authorization, budgetId, padding, capabilities);
            }
            else if (delegate.qos < MqttQoS.EXACTLY_ONCE.value())
            {
                delegate.doMqttWindow(traceId, authorization, budgetId, padding, capabilities);
            }
            else
            {
                final KafkaKeyFW hashKey = delegate.hashKey != null ? delegate.hashKey : delegate.key;
                final KafkaFlushExFW kafkaFlushEx =
                    kafkaFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                        .typeId(kafkaTypeId)
                        .merged(m -> m.produce(p -> p.hashKey(hashKey)))
                        .build();
                doKafkaFlush(traceId, authorization, 0, 0, kafkaFlushEx);
            }
        }

        private void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity,
            int qos)
        {
            initialSeq = 0;
            initialAck = 0;
            initialMax = delegate.initialMax - (int)(delegate.initialSeq - delegate.initialAck);

            if (!StreamState.initialOpening(state))
            {

                state = StreamState.openingInitial(state);

                kafka = newKafkaStream(this::onKafkaMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                        initialMax,
                    traceId, authorization, affinity, topic, qos);
            }
        }

        void doKafkaData(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int flags,
            OctetsFW payload,
            Flyweight extension)
        {
            doData(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, budgetId, flags, reserved, payload, extension);

            initialSeq += reserved;

            assert initialSeq <= initialAck + initialMax;
        }

        private void doKafkaFlush(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            KafkaFlushExFW extension)
        {
            doFlush(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, budgetId, reserved, extension);

            initialSeq += reserved;

            assert initialSeq <= initialAck + initialMax;
        }

        private void doKafkaEnd(
            long traceId,
            long sequence,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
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
                state = StreamState.closeInitial(state);

                doAbort(kafka, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax, traceId, authorization);
            }
        }

        private void doKafkaReset(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doReset(kafka, originId, routedId, replyId, replySeq, replyAck,
                    StreamState.closeReply(StreamState.abortingReply(state)), replyMax, traceId, EMPTY_OCTETS);
            }
        }

        private void doKafkaWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding,
            int capabilities)
        {
            replyAck = delegate.replyAck;
            replyMax = delegate.replyMax;
            replyPad = delegate.replyPad;

            state = StreamState.openReply(state);

            doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, padding, replyPad, capabilities);
        }
    }

    private final class KafkaOffsetCommitStream
    {
        private MessageConsumer kafka;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final MqttPublishProxy delegate;
        private final List<KafkaProxy> unfinishedKafkas;
        private final LongArrayList unfinishedSeqs;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private int initialPad;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;
        private boolean retainAvailable;

        private KafkaOffsetCommitStream(
            long originId,
            long routedId,
            MqttPublishProxy delegate)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.delegate = delegate;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.unfinishedKafkas = new ArrayList<>();
            this.unfinishedSeqs = new LongArrayList();
        }

        private void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity,
            boolean retainAvailable)
        {
            initialSeq = delegate.initialSeq;
            initialAck = delegate.initialAck;
            initialMax = delegate.initialMax;
            state = StreamState.openingInitial(state);
            this.retainAvailable = retainAvailable;

            kafka = newOffsetCommitStream(this::onOffsetCommitMessage, originId, routedId, initialId, initialSeq, initialAck,
                state,
                initialMax, traceId, authorization, affinity, delegate.sessionsTopic);
        }

        private void doKafkaEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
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
                state = StreamState.closeInitial(state);

                doAbort(kafka, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax, traceId, authorization);
            }
        }

        private void onOffsetCommitMessage(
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
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onKafkaWindow(window);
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
            final long affinity = begin.affinity();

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

        private void onKafkaWindow(
            WindowFW window)
        {
            final long traceId = window.traceId();
            final long authorization = window.authorization();
            final long budgetId = window.budgetId();
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final int padding = window.padding();
            final boolean wasOpen = StreamState.initialOpened(state);

            assert acknowledge <= sequence;
            assert acknowledge >= initialAck;
            assert maximum >= initialMax;

            initialAck = acknowledge;
            initialMax = maximum;
            initialPad = padding;
            state = StreamState.openInitial(state);

            assert initialAck <= initialSeq;

            if (!wasOpen)
            {
                delegate.messages.doKafkaBegin(traceId, authorization, 0, MqttQoS.EXACTLY_ONCE.value());
                if (retainAvailable)
                {
                    delegate.retained.doKafkaBegin(traceId, authorization, 0, MqttQoS.EXACTLY_ONCE.value());
                }
            }

            while (!unfinishedSeqs.isEmpty() && unfinishedSeqs.getLong(0) <= initialAck)
            {
                unfinishedSeqs.removeAt(0);
                unfinishedKafkas.remove(0).sendKafkaFinData(traceId, authorization);
            }
        }

        private void onKafkaEnd(
            EndFW end)
        {
            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;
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

            delegate.doMqttAbort(traceId, authorization);
        }

        private void onKafkaReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final long traceId = reset.traceId();

            assert acknowledge <= sequence;

            delegate.doMqttReset(traceId, EMPTY_OCTETS);
        }

        private void doKafkaData(
            long traceId,
            long authorization,
            long budgetId,
            int flags,
            Flyweight payload,
            Flyweight extension)
        {
            final int length = payload.limit() - payload.offset();
            final int reserved = length + initialPad;
            final OctetsFW payloadOctets = payloadRO.wrap(payload.buffer(), payload.offset(), payload.limit());

            doData(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, budgetId, flags, reserved, payloadOctets, extension);

            initialSeq += reserved;

            assert initialSeq <= initialAck + initialMax;
        }

        private void doKafkaReset(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doReset(kafka, originId, routedId, replyId, replySeq, replyAck,
                    StreamState.closeReply(StreamState.abortingReply(state)), replyMax, traceId, EMPTY_OCTETS);
            }
        }

        private void doKafkaWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding,
            int capabilities)
        {
            replyAck = delegate.replyAck;
            replyMax = delegate.replyMax;
            replyPad = delegate.replyPad;

            state = StreamState.openReply(state);

            doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, padding, replyPad, capabilities);
        }
    }

    private String16FW offsetMetadataToString(
        KafkaOffsetMetadata metadata)
    {
        mqttOffsetMetadataRW.wrap(offsetBuffer, 0, offsetBuffer.capacity());
        mqttOffsetMetadataRW.version(OFFSET_METADATA_VERSION);
        mqttOffsetMetadataRW.producerId(metadata.producerId);
        mqttOffsetMetadataRW.producerEpoch(metadata.producerEpoch);

        if (metadata.packetIds != null)
        {
            metadata.packetIds.forEach(p -> mqttOffsetMetadataRW.appendPacketIds(p.shortValue()));
        }
        final MqttPublishOffsetMetadataFW offsetMetadata = mqttOffsetMetadataRW.build();
        return offsetHex.toHex(offsetMetadata.buffer(), offsetMetadata.offset(), offsetMetadata.sizeof());
    }

    private static long offsetKey(
        String topic,
        int partitionId)
    {
        final int topicHashCode = System.identityHashCode(topic.intern());
        return ((long) topicHashCode << 32) | (partitionId & 0xFFFFFFFFL);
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
        String16FW topic,
        int qos)
    {
        final KafkaAckMode ackMode = qos > 0 ? IN_SYNC_REPLICAS : NONE;
        final KafkaBeginExFW kafkaBeginEx =
            kafkaBeginExRW.wrap(writeBuffer, BeginFW.FIELD_OFFSET_EXTENSION, writeBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m -> m.capabilities(c -> c.set(KafkaCapabilities.PRODUCE_ONLY))
                    .topic(topic)
                    .partitionsItem(p -> p.partitionId(-1).partitionOffset(-2L))
                    .ackMode(b -> b.set(ackMode)))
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

    private MessageConsumer newOffsetCommitStream(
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
                .merged(m -> m.capabilities(c -> c.set(KafkaCapabilities.PRODUCE_ONLY))
                    .topic(topic)
                    .ackMode(b -> b.set(KAFKA_DEFAULT_ACK_MODE)))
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
}
