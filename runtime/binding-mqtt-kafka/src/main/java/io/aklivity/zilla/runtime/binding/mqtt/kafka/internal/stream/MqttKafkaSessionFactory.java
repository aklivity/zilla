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

import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream.MqttKafkaPublishMetadata.offsetKey;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaAckMode.IN_SYNC_REPLICAS;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaAckMode.NONE;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.concurrent.Signaler.NO_CANCEL_ID;
import static io.aklivity.zilla.runtime.engine.util.Flags.COMPLETE;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.INIT;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasFin;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasInit;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.agrona.BitUtil.SIZE_OF_INT;
import static org.agrona.BitUtil.SIZE_OF_LONG;

import java.nio.ByteOrder;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.function.LongUnaryOperator;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.agrona.collections.Int2IntHashMap;
import org.agrona.collections.Int2ObjectHashMap;
import org.agrona.collections.IntArrayQueue;
import org.agrona.collections.IntHashSet;
import org.agrona.collections.Long2LongHashMap;
import org.agrona.collections.Long2ObjectHashMap;
import org.agrona.collections.LongArrayList;
import org.agrona.collections.Object2LongHashMap;
import org.agrona.collections.Object2ObjectHashMap;

import io.aklivity.zilla.runtime.binding.kafka.api.KafkaFindCoordinatorRequest;
import io.aklivity.zilla.runtime.binding.kafka.api.KafkaFindCoordinatorResponse;
import io.aklivity.zilla.runtime.binding.kafka.api.KafkaFindCoordinatorResponseV3FW;
import io.aklivity.zilla.runtime.binding.kafka.api.KafkaOffsetDeleteRequest;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.config.MqttKafkaRouteConfig;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.InstanceId;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfiguration;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaEventContext;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.config.MqttKafkaBindingConfig;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.config.MqttKafkaHeaderHelper;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream.MqttKafkaPublishMetadata.KafkaOffsetMetadata;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream.MqttKafkaPublishMetadata.KafkaOffsetMetadataHelper;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream.MqttKafkaPublishMetadata.KafkaSessionOffsetsHelper;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream.MqttKafkaPublishMetadata.KafkaTopicPartitions;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.Array32FW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaAckMode;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaCapabilities;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaConfigFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaEvaluation;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaHeaderFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaKeyFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaOffsetFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaOffsetType;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.KafkaPartitionFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttExpirySignalFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttExpirySignalLongFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttKafkaSessionOffsetsFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttPayloadFormat;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttPayloadFormatFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttPublishFlags;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttQoS;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttSessionFlags;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttSessionSignalFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttSessionStateFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttSessionStateV1FW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttSessionStateV2FW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttSessionStateV3FW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttTime;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttTopicFilterV1FW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttTopicFilterV2FW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttWillMessageFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttWillSignalFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttWillSignalLongFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.ChallengeFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.ExtensionFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaDescribeDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaFlushExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaInitProducerIdBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaMergedBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaMergedDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaMergedFlushExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaMergedProduceDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaMetaDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.KafkaResetExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttEndExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttFlushExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttResetExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttServerCapabilities;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttSessionBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttSessionDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttSessionDataKind;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.MqttSessionFlushExFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.SignalFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.common.lang.StringView;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;

public class MqttKafkaSessionFactory implements MqttKafkaStreamFactory
{
    private static final byte SLASH_BYTE = (byte) '/';
    private static final KafkaAckMode KAFKA_SESSION_STATE_ACK_MODE = IN_SYNC_REPLICAS;
    private static final KafkaAckMode KAFKA_SIGNAL_ACK_MODE = IN_SYNC_REPLICAS;
    private static final KafkaAckMode KAFKA_OFFSET_COMMIT_ACK_MODE = IN_SYNC_REPLICAS;
    private static final String KAFKA_TYPE_NAME = "kafka";
    private static final String MQTT_TYPE_NAME = "mqtt";
    private static final String OFFSETS_KEY_POSTFIX = "#offsets";
    private static final String KAFKA_API_CLIENT_ID = "zilla";
    private static final short KAFKA_API_ERROR_UNKNOWN = -1;
    private static final int KAFKA_BROKER_UNKNOWN = -1;
    private static final short FIND_COORDINATOR_API_KEY = 10;
    private static final short FIND_COORDINATOR_API_VERSION = 3;
    private static final short OFFSET_DELETE_API_KEY = 47;
    private static final short OFFSET_DELETE_API_VERSION = 0;
    private static final String WILL_SIGNAL_KEY_POSTFIX = "#will";
    private static final String EXPIRY_SIGNAL_KEY_POSTFIX = "#expiry";
    private static final String16FW EXPIRY_SIGNAL_KEY_POSTFIX_FW = new String16FW(EXPIRY_SIGNAL_KEY_POSTFIX);
    private static final String WILL_KEY_POSTFIX = "#will-";
    private static final String16FW SENDER_ID_NAME = new String16FW("sender-id");
    private static final String16FW TYPE_HEADER_NAME = new String16FW("type");
    private static final OctetsFW TYPE_HEADER_NAME_OCTETS =
        new OctetsFW().wrap(TYPE_HEADER_NAME.value(), 0, TYPE_HEADER_NAME.length());
    private static final String16FW WILL_SIGNAL_NAME = new String16FW("will-signal");
    private static final OctetsFW WILL_SIGNAL_NAME_OCTETS =
        new OctetsFW().wrap(WILL_SIGNAL_NAME.value(), 0, WILL_SIGNAL_NAME.length());
    private static final String16FW EXPIRY_SIGNAL_NAME = new String16FW("expiry-signal");
    private static final OctetsFW EXPIRY_SIGNAL_NAME_OCTETS =
        new OctetsFW().wrap(EXPIRY_SIGNAL_NAME.value(), 0, EXPIRY_SIGNAL_NAME.length());
    private static final OctetsFW EMPTY_OCTETS = new OctetsFW().wrap(new UnsafeBufferEx(new byte[0]), 0, 0);
    private static final String16FW DEFAULT_REASON = new String16FW(null, UTF_8);
    private static final int SIGNAL_DELIVER_WILL_MESSAGE = 1;
    private static final int SIGNAL_CONNECT_WILL_STREAM = 2;
    private static final int SIGNAL_EXPIRE_SESSION = 3;
    private static final int SIZE_OF_UUID = 36;
    private static final int SESSION_EXPIRY_NEVER = -1;
    private static final int SESSION_STATE_STORED_MASK = 1 << MqttServerCapabilities.SESSION_STATE_STORED.value();
    private static final int RETAIN_AVAILABLE_MASK = 1 << MqttServerCapabilities.RETAIN.value();
    private static final int WILDCARD_AVAILABLE_MASK = 1 << MqttServerCapabilities.WILDCARD.value();
    private static final int SUBSCRIPTION_IDS_AVAILABLE_MASK = 1 << MqttServerCapabilities.SUBSCRIPTION_IDS.value();
    private static final int SHARED_SUBSCRIPTIONS_AVAILABLE_MASK =
        1 << MqttServerCapabilities.SHARED_SUBSCRIPTIONS.value() | 1 << MqttServerCapabilities.SHARED_GENERATION.value();
    private static final byte MQTT_KAFKA_MAX_QOS = 2;
    private static final int SHARED_SUBSCRIBE_QOS_MAX = 2;
    private static final long NO_SEQUENCE = -1L;
    private static final int MQTT_KAFKA_CAPABILITIES = RETAIN_AVAILABLE_MASK | WILDCARD_AVAILABLE_MASK |
        SUBSCRIPTION_IDS_AVAILABLE_MASK;

    public static final String GROUPID_SESSION_SUFFIX = "session";
    public static final Int2IntHashMap MQTT_REASON_CODES;
    public static final Int2ObjectHashMap<String16FW> MQTT_REASONS;
    public static final int GROUP_AUTH_FAILED_ERROR_CODE = 30;
    public static final int INVALID_DESCRIBE_CONFIG_ERROR_CODE = 35;
    public static final int INVALID_SESSION_TIMEOUT_ERROR_CODE = 26;
    public static final int MQTT_NOT_AUTHORIZED = 0x87;
    public static final int MQTT_IMPLEMENTATION_SPECIFIC_ERROR = 0x83;
    public static final String MQTT_INVALID_SESSION_TIMEOUT_REASON = "Invalid session expiry interval";
    private static final String16FW CONFIG_NAME_CLEANUP_POLICY = new String16FW("cleanup.policy");
    private static final KafkaConfigFW CONFIG_COMPACT_CLEANUP_POLICY = new KafkaConfigFW.Builder()
        .wrap(new UnsafeBufferEx(new byte[25]), 0, 25)
        .name("cleanup.policy")
        .value("compact")
        .build();

    static
    {
        final Int2IntHashMap reasonCodes = new Int2IntHashMap(MQTT_IMPLEMENTATION_SPECIFIC_ERROR);

        reasonCodes.put(GROUP_AUTH_FAILED_ERROR_CODE, MQTT_NOT_AUTHORIZED);

        MQTT_REASON_CODES = reasonCodes;
    }

    static
    {
        final Int2ObjectHashMap<String16FW> reasons = new Int2ObjectHashMap<>();

        reasons.put(INVALID_SESSION_TIMEOUT_ERROR_CODE, new String16FW(MQTT_INVALID_SESSION_TIMEOUT_REASON));

        MQTT_REASONS = reasons;
    }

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
    private final MqttWillMessageFW.Builder mqttMessageRW = new MqttWillMessageFW.Builder();
    private final MqttSessionSignalFW.Builder mqttSessionSignalRW = new MqttSessionSignalFW.Builder();
    private final Array32FW.Builder<KafkaHeaderFW.Builder, KafkaHeaderFW> kafkaHeadersRW =
        new Array32FW.Builder<>(new KafkaHeaderFW.Builder(), new KafkaHeaderFW());

    private final WindowFW windowRO = new WindowFW();
    private final ResetFW resetRO = new ResetFW();
    private final SignalFW signalRO = new SignalFW();

    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();

    private final ExtensionFW extensionRO = new ExtensionFW();
    private final MqttBeginExFW mqttBeginExRO = new MqttBeginExFW();
    private final MqttFlushExFW mqttFlushExRO = new MqttFlushExFW();
    private final MqttSessionStateFW mqttSessionStateRO = new MqttSessionStateFW();
    private final MqttSessionStateFW.Builder mqttSessionStateRW = new MqttSessionStateFW.Builder();

    private MqttKafkaBindingConfig resolveBinding;
    private long resolveAuthorization;
    private MqttSessionStateV1FW.Builder resolveStateV1;
    private MqttSessionStateV2FW.Builder resolveStateV2;
    private MqttSessionStateV3FW.Builder resolveStateV3;
    private MqttTopicFilterV1FW resolveFilterV1;
    private MqttTopicFilterV2FW resolveFilterV3;
    private String resolveShareName;
    private final StringView patternView = StringView.of(UTF_8);
    private final Consumer<MqttTopicFilterV1FW.Builder> resolveSubscriptionV1Writer = f -> f
        .subscriptionId(resolveFilterV1.subscriptionId())
        .qos(resolveFilterV1.qos())
        .flags(resolveFilterV1.flags())
        .reasonCode(resolveSubscribeReasonCode(resolveBinding, resolveAuthorization, patternChars(resolveFilterV1.pattern())))
        .pattern(resolveFilterV1.pattern());
    private final Consumer<MqttTopicFilterV2FW.Builder> resolveSubscriptionV3Writer = f -> f
        .subscriptionId(resolveFilterV3.subscriptionId())
        .qos(grantedQos(resolveFilterV3, resolveShareName))
        .flags(resolveFilterV3.flags())
        .reasonCode(resolveSubscribeReasonCode(resolveBinding, resolveAuthorization,
            patternChars(resolveFilterV3.pattern()), resolveShareName))
        .pattern(resolveFilterV3.pattern())
        .shareName(resolveFilterV3.shareName());
    private final Consumer<MqttTopicFilterV1FW> resolveFilterV1Item = this::resolveSubscriptionV1;
    private final Consumer<MqttTopicFilterV1FW> resolveFilterV2Item = this::resolveSubscriptionV2;
    private final Consumer<MqttTopicFilterV2FW> resolveFilterV3Item = this::resolveSubscriptionV3;
    private final Consumer<MqttSessionStateV1FW.Builder> resolveSessionStateV1Writer = this::resolveSessionStateV1;
    private final Consumer<MqttSessionStateV2FW.Builder> resolveSessionStateV2Writer = this::resolveSessionStateV2;
    private final Consumer<MqttSessionStateV3FW.Builder> resolveSessionStateV3Writer = this::resolveSessionStateV3;
    private final MqttSessionSignalFW mqttSessionSignalRO = new MqttSessionSignalFW();
    private final MqttWillMessageFW mqttWillRO = new MqttWillMessageFW();
    private final OctetsFW payloadRO = new OctetsFW();
    private final MqttDataExFW mqttDataExRO = new MqttDataExFW();

    private final MqttResetExFW.Builder mqttResetExRW = new MqttResetExFW.Builder();
    private final MqttEndExFW mqttEndExRO = new MqttEndExFW();
    private final MqttFlushExFW.Builder mqttFlushExRW = new MqttFlushExFW.Builder();
    private final KafkaBeginExFW kafkaBeginExRO = new KafkaBeginExFW();
    private final KafkaDataExFW kafkaDataExRO = new KafkaDataExFW();
    private final KafkaResetExFW kafkaResetExRO = new KafkaResetExFW();
    private final KafkaFlushExFW kafkaFlushExRO = new KafkaFlushExFW();
    private final KafkaBeginExFW.Builder kafkaBeginExRW = new KafkaBeginExFW.Builder();
    private final KafkaDataExFW.Builder kafkaDataExRW = new KafkaDataExFW.Builder();
    private final KafkaFlushExFW.Builder kafkaFlushExRW = new KafkaFlushExFW.Builder();
    private final ChallengeFW challengeRO = new ChallengeFW();
    private final KafkaFindCoordinatorRequest.Generator findCoordinatorRequestGenerator =
        new KafkaFindCoordinatorRequest.Generator();
    private final KafkaFindCoordinatorResponseV3FW findCoordinatorResponseRO = new KafkaFindCoordinatorResponseV3FW();
    private final KafkaOffsetDeleteRequest.Generator offsetDeleteRequestGenerator = new KafkaOffsetDeleteRequest.Generator();
    private final MqttBeginExFW.Builder mqttSessionBeginExRW = new MqttBeginExFW.Builder();
    private final MqttResetExFW.Builder mqttSessionResetExRW = new MqttResetExFW.Builder();
    private final String16FW binaryFormat = new String16FW(MqttPayloadFormat.BINARY.name());
    private final String16FW textFormat = new String16FW(MqttPayloadFormat.TEXT.name());

    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx extBuffer;
    private final MutableDirectBufferEx sessionStateBuffer;
    private final MutableDirectBufferEx kafkaHeadersBuffer;
    private final MutableDirectBufferEx willMessageBuffer;
    private final MutableDirectBufferEx sessionSignalBuffer;
    private final MutableDirectBufferEx willKeyBuffer;
    private final MutableDirectBufferEx sessionSignalKeyBuffer;
    private final MutableDirectBufferEx signalKeyBuffer;
    private final String16FW.Builder signalKeyRW = new String16FW.Builder();
    private final MutableDirectBufferEx sessionExtBuffer;
    private final BufferPool bufferPool;
    private final BindingHandler streamFactory;
    private final Signaler signaler;
    private final LongUnaryOperator supplyInitialId;
    private final LongUnaryOperator supplyReplyId;
    private final int kafkaTypeId;
    private final int mqttTypeId;
    private final LongFunction<MqttKafkaBindingConfig> supplyBinding;
    private final Supplier<String> supplySessionId;
    private final Supplier<String> supplyWillId;
    private final Supplier<String> supplyLifetimeId;
    private final Clock clock;
    private final Long2ObjectHashMap<String> sessionIds;
    private final MqttKafkaHeaderHelper helper;
    private final int coreIndex;
    private final Supplier<Long> supplyTraceId;
    private final Object2ObjectHashMap<String16FW, LongArrayList> willDeliverIds;
    private final Object2LongHashMap<String16FW> sessionExpiryIds;
    private final Map<String16FW, KafkaGroupOffsetsReset> groupOffsetsResets;
    private final InstanceId instanceId;
    private final boolean willAvailable;
    private final boolean sharedSubscriptionAvailable;
    private final Set<String> storedSessions;
    private final boolean sessionStateStoreConfigured;
    private final int reconnectDelay;
    private final Int2ObjectHashMap<String16FW> qosLevels;
    private final Long2ObjectHashMap<MqttKafkaPublishMetadata> clientMetadata;
    private final KafkaOffsetMetadataHelper offsetMetadataHelper;
    private final KafkaSessionOffsetsHelper sessionOffsetsHelper;
    private final MqttKafkaSessionOffsetsFW sessionOffsetsRO = new MqttKafkaSessionOffsetsFW();
    private final MqttQoS publishQosMax;
    private final String groupIdPrefixFormat;
    private final Function<Long, String> supplyNamespace;
    private final Function<Long, String> supplyLocalName;
    private final MqttKafkaEventContext events;

    private final String replicaId;

    private int reconnectAttempt;
    private int nextContextId;
    private String groupIdPrefix;

    public MqttKafkaSessionFactory(
        MqttKafkaConfiguration config,
        EngineContext context,
        InstanceId instanceId,
        LongFunction<MqttKafkaBindingConfig> supplyBinding,
        Long2ObjectHashMap<MqttKafkaPublishMetadata> clientMetadata,
        Set<String> storedSessions)
    {
        this.storedSessions = storedSessions;
        this.sessionStateStoreConfigured = config.sessionStateStoreEnabled();
        this.kafkaTypeId = context.supplyTypeId(KAFKA_TYPE_NAME);
        this.mqttTypeId = context.supplyTypeId(MQTT_TYPE_NAME);
        this.writeBuffer = context.writeBuffer("write");
        this.extBuffer = context.writeBuffer("extension");
        this.sessionStateBuffer = context.writeBuffer("sessionState");
        this.kafkaHeadersBuffer = context.writeBuffer("kafkaHeaders");
        this.willMessageBuffer = context.writeBuffer("willMessage");
        this.sessionSignalBuffer = context.writeBuffer("sessionSignal");
        this.willKeyBuffer = context.writeBuffer("willKey");
        this.sessionSignalKeyBuffer = context.writeBuffer("sessionSignalKey");
        this.signalKeyBuffer = context.writeBuffer("signalKey");
        this.sessionExtBuffer = context.writeBuffer("sessionExtension");
        this.bufferPool = context.bufferPool();
        this.helper = new MqttKafkaHeaderHelper();
        this.streamFactory = context.streamFactory();
        this.signaler = context.signaler();
        this.supplyInitialId = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.supplyBinding = supplyBinding;
        this.supplySessionId = config.sessionId();
        this.supplyWillId = config.willId();
        this.supplyLifetimeId = config.lifetimeId();
        this.clock = context.clock();
        this.supplyTraceId = context::supplyTraceId;
        this.sessionIds = new Long2ObjectHashMap<>();
        this.coreIndex = context.index();
        this.willAvailable = config.willAvailable();
        this.sharedSubscriptionAvailable = config.sharedSubscriptionAvailable();
        this.willDeliverIds = new Object2ObjectHashMap<>();
        this.sessionExpiryIds = new Object2LongHashMap<>(-1);
        this.groupOffsetsResets = new Object2ObjectHashMap<>();
        this.instanceId = instanceId;
        this.replicaId = instanceId.instanceId().asString();
        this.reconnectDelay = config.willStreamReconnectDelay();
        this.publishQosMax = config.publishQosMax();
        this.qosLevels = new Int2ObjectHashMap<>();
        this.qosLevels.put(0, new String16FW("0"));
        this.qosLevels.put(1, new String16FW("1"));
        this.qosLevels.put(2, new String16FW("2"));
        this.clientMetadata = clientMetadata;
        this.offsetMetadataHelper = new KafkaOffsetMetadataHelper(context.writeBuffer("offset"));
        this.sessionOffsetsHelper = new KafkaSessionOffsetsHelper(context.writeBuffer("sessionOffsets"));
        this.groupIdPrefixFormat = config.groupIdPrefixFormat();
        this.supplyNamespace = context::supplyNamespace;
        this.supplyLocalName = context::supplyLocalName;
        this.events = new MqttKafkaEventContext(context);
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

        final MqttKafkaBindingConfig binding = supplyBinding.apply(routedId);

        final MqttKafkaRouteConfig resolved = binding != null ? binding.resolve(authorization) : null;

        MessageConsumer newStream = null;

        if (resolved != null)
        {
            final long resolvedId = resolved.id;
            final String16FW sessionTopic = binding.sessionsTopic();

            final MqttQoS publishQosMax = MqttQoS.valueOf(Math.min(binding.publishQosMax().value(), this.publishQosMax.value()));
            final MqttSessionProxy proxy = new MqttSessionProxy(mqtt, originId, routedId, initialId, resolvedId,
                binding.id, sessionTopic, publishQosMax);
            newStream = proxy::onMqttMessage;
        }

        return newStream;
    }

    private String16FW expirySignalKey(
        String16FW clientId)
    {
        final int clientIdLength = clientId.length();
        final int keyLength = clientIdLength + EXPIRY_SIGNAL_KEY_POSTFIX_FW.length();

        signalKeyBuffer.putBytes(0, clientId.value(), 0, clientIdLength);
        signalKeyBuffer.putBytes(clientIdLength, EXPIRY_SIGNAL_KEY_POSTFIX_FW.value(), 0, EXPIRY_SIGNAL_KEY_POSTFIX_FW.length());

        return signalKeyRW.wrap(sessionSignalKeyBuffer, 0, sessionSignalKeyBuffer.capacity())
            .set(signalKeyBuffer, 0, keyLength)
            .build();
    }

    @Override
    public void onAttached(
        long bindingId)
    {
        MqttKafkaBindingConfig binding = supplyBinding.apply(bindingId);
        this.groupIdPrefix =
            String.format(groupIdPrefixFormat, supplyNamespace.apply(bindingId), supplyLocalName.apply(bindingId));

        if (willAvailable && coreIndex == 0)
        {
            Optional<MqttKafkaRouteConfig> route = binding.routes.stream().findFirst();
            final long routeId = route.map(r -> r.id).orElse(0L);

            binding.willProxy = new KafkaSignalStream(binding.id, routeId,
                binding.sessionsTopic(), binding.messagesTopic(), binding.retainedTopic(), resolveMessagesTopics(binding));
            binding.willProxy.doKafkaBegin(clock.millis());
        }
        sessionIds.put(bindingId, supplySessionId.get());
    }

    @Override
    public void onDetached(
        long bindingId)
    {
        MqttKafkaBindingConfig binding = supplyBinding.apply(bindingId);
        sessionIds.remove(bindingId);

        if (binding.willProxy != null)
        {
            binding.willProxy.doKafkaEnd(supplyTraceId.get(), 0);
            binding.willProxy = null;
        }
    }

    private int capabilities(
        MqttKafkaBindingConfig binding)
    {
        return sharedSubscriptionAvailable
            ? binding.capabilities | SHARED_SUBSCRIPTIONS_AVAILABLE_MASK
            : binding.capabilities;
    }

    private int grantedQos(
        MqttTopicFilterV2FW filter,
        String shareName)
    {
        return shareName != null ? Math.min(filter.qos(), SHARED_SUBSCRIBE_QOS_MAX) : filter.qos();
    }

    private void resolveSessionStateV1(
        MqttSessionStateV1FW.Builder state)
    {
        resolveStateV1 = state;
        mqttSessionStateRO.sessionStateV1().subscriptions().forEach(resolveFilterV1Item);
    }

    private void resolveSessionStateV2(
        MqttSessionStateV2FW.Builder state)
    {
        resolveStateV2 = state;
        mqttSessionStateRO.sessionStateV2().subscriptions().forEach(resolveFilterV2Item);
    }

    private void resolveSessionStateV3(
        MqttSessionStateV3FW.Builder state)
    {
        resolveStateV3 = state;
        mqttSessionStateRO.sessionStateV3().subscriptions().forEach(resolveFilterV3Item);
    }

    private void resolveSubscriptionV1(
        MqttTopicFilterV1FW filter)
    {
        resolveFilterV1 = filter;
        resolveStateV1.subscriptionsItem(resolveSubscriptionV1Writer);
    }

    private void resolveSubscriptionV2(
        MqttTopicFilterV1FW filter)
    {
        resolveFilterV1 = filter;
        resolveStateV2.subscriptionsItem(resolveSubscriptionV1Writer);
    }

    private void resolveSubscriptionV3(
        MqttTopicFilterV2FW filter)
    {
        resolveFilterV3 = filter;
        resolveShareName = filter.shareName().asString();
        resolveStateV3.subscriptionsItem(resolveSubscriptionV3Writer);
    }

    private CharSequence patternChars(
        String16FW pattern)
    {
        final DirectBufferEx value = pattern.value();

        return patternView.wrap(value.segment(), value.wrapAdjustmentEx(), value.capacity());
    }

    private int resolveSubscribeReasonCode(
        MqttKafkaBindingConfig binding,
        long authorization,
        CharSequence topic)
    {
        return resolveSubscribeReasonCode(binding, authorization, topic, null);
    }

    private int resolveSubscribeReasonCode(
        MqttKafkaBindingConfig binding,
        long authorization,
        CharSequence topic,
        String share)
    {
        return binding != null
            ? binding.resolveSubscribeReasonCode(authorization, topic, share)
            : MqttKafkaBindingConfig.UNSPECIFIED_ERROR;
    }

    private final class MqttSessionProxy implements GroupOffsetsResetDelegate
    {
        private static final Consumer<KafkaOffsetFW.Builder> COMMIT_OFFSET_PARTITION =
            p -> p.partitionId(-1).partitionOffset(-1);

        private final MessageConsumer mqtt;
        private final long resolvedId;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final String16FW sessionId;
        private final String16FW sessionsTopic;
        private final List<KafkaMetaStream> metas;
        private final List<KafkaTopicPartitions> fetchedPartitions;
        private final Long2LongHashMap leaderEpochs;

        private IntArrayQueue unackedPacketIds;
        private LongArrayList unackedSeqs;
        private String lifetimeId;
        private KafkaSessionStream session;
        private KafkaInitProducerStream producerInit;
        private KafkaOffsetFetchStream offsetFetch;
        private KafkaFindCoordinatorStream findCoordinator;
        private KafkaOffsetDeleteStream offsetDelete;
        private KafkaRetainedDescribeStream retainedDescribe;
        private KafkaOffsetCommitStream offsetCommit;
        private KafkaGroupOffsetsReset awaitedReset;
        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private long affinity;

        private String16FW clientId;
        private String16FW clientIdOffsets;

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

        private int sessionExpiry;
        private int sessionFlags;
        private boolean sessionStateStoreEnabled;
        private int willPadding;
        private int sessionPadding;
        private long willSignalSeq = NO_SEQUENCE;
        private long readySeq = NO_SEQUENCE;
        private String willId;
        private long delay;
        private int publishQosMax = -1;
        private MqttKafkaPublishMetadata metadata;
        private final String16FW retainedTopic;
        private final MqttKafkaBindingConfig binding;

        private Set<String16FW> messagesTopics;
        private long producerId;
        private short producerEpoch;

        private MqttSessionProxy(
            MessageConsumer mqtt,
            long originId,
            long routedId,
            long initialId,
            long resolvedId,
            long bindingId,
            String16FW sessionsTopic,
            MqttQoS publishQosMax)
        {
            this.mqtt = mqtt;
            this.originId = originId;
            this.routedId = routedId;
            this.resolvedId = resolvedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.session = new KafkaFetchWillSignalStream(routedId, resolvedId, this);
            this.sessionsTopic = sessionsTopic;
            this.sessionId = new String16FW(sessionIds.get(bindingId));
            this.leaderEpochs = new Long2LongHashMap(-2);
            this.metas = new ArrayList<>();
            this.fetchedPartitions = new ArrayList<>();
            this.binding = supplyBinding.apply(bindingId);
            final String16FW messagesTopic = binding.messagesTopic();
            this.retainedTopic = binding.retainedTopic();
            this.publishQosMax = publishQosMax.value();
            if (publishQosMax == MqttQoS.EXACTLY_ONCE)
            {
                this.messagesTopics = resolveMessagesTopics(binding);
                this.unackedPacketIds = new IntArrayQueue();
                this.unackedSeqs = new LongArrayList();
            }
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
            case SignalFW.TYPE_ID:
                final SignalFW signal = signalRO.wrap(buffer, index, index + length);
                onMqttSignal(signal);
                break;
            }
        }

        private void releaseStoredSession()
        {
            if (sessionStateStoreEnabled && sessionExpiry == 0)
            {
                storedSessions.remove(clientId.asString());
            }
        }

        private boolean isSessionExpiring()
        {
            return sessionExpiry != SESSION_EXPIRY_NEVER;
        }

        private boolean isSubscriptionStateStored()
        {
            return sessionStateStoreEnabled;
        }

        private boolean isSessionStreamOmitted()
        {
            return isSubscriptionStateStored() && !isSetWillFlag(sessionFlags);
        }

        private boolean isSessionReady()
        {
            return readySeq != NO_SEQUENCE;
        }

        private boolean isInboundStored()
        {
            return sessionStateStoreEnabled && publishQosMax == 2;
        }

        private boolean isSessionStateStored()
        {
            return sessionStateStoreEnabled &&
                isSetCleanStart(sessionFlags) && !isSetWillFlag(sessionFlags) && sessionExpiry == 0;
        }

        private long sessionExpiryMillis()
        {
            return isSessionExpiring() ? SECONDS.toMillis(Integer.toUnsignedLong(sessionExpiry)) : Long.MAX_VALUE;
        }

        private long sessionExpiryDelay()
        {
            return sessionExpiryMillis();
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

            assert mqttBeginEx.kind() == MqttBeginExFW.KIND_SESSION;
            final MqttSessionBeginExFW mqttSessionBeginEx = mqttBeginEx.session();

            final String clientId0 = mqttSessionBeginEx.clientId().asString();
            this.clientId = new String16FW(clientId0);
            this.clientIdOffsets = new String16FW(clientId0 + OFFSETS_KEY_POSTFIX);

            sessionExpiry = mqttSessionBeginEx.expiry();
            sessionFlags = mqttSessionBeginEx.flags();
            sessionStateStoreEnabled = sessionStateStoreConfigured ||
                (mqttSessionBeginEx.capabilities() & SESSION_STATE_STORED_MASK) != 0;
            if (sessionStateStoreEnabled)
            {
                storedSessions.add(clientId0);
            }
            else
            {
                storedSessions.remove(clientId0);
            }
            publishQosMax = publishQosMax == -1 ? mqttSessionBeginEx.publishQosMax() : publishQosMax;

            if (isSetWillFlag(sessionFlags))
            {
                final int willSignalSize = 1 + clientId.sizeof() + SIZE_OF_INT + SIZE_OF_LONG + SIZE_OF_UUID + SIZE_OF_UUID +
                    instanceId.instanceId().sizeof();
                willPadding = willSignalSize + SIZE_OF_UUID + SIZE_OF_UUID;
            }
            final int expirySignalSize = 1 + clientId.sizeof() + SIZE_OF_INT + SIZE_OF_LONG + instanceId.instanceId().sizeof();
            willPadding += expirySignalSize;

            this.affinity = affinity;

            if (publishQosMax == 2)
            {
                doMqttWindow(authorization, traceId, 0, 0, 0);
                this.metadata = new MqttKafkaPublishMetadata(
                    new Long2ObjectHashMap<>(), new MqttKafkaPacketPartitions(), leaderEpochs);
                this.metadata.sessionsTopic = isInboundStored() ? null : sessionsTopic;
                this.metadata.clientId = clientId;
                clientMetadata.put(affinity, metadata);

                final OctetsFW inbound = mqttSessionBeginEx.inbound();
                if (isInboundStored() && inbound != null && inbound.sizeof() > 0)
                {
                    restoreInbound(inbound);
                }
            }

            if (isSessionStateStored())
            {
                doStartSession(traceId, authorization);
            }
            else
            {
                awaitedReset = groupOffsetsResets.get(clientId);

                if (awaitedReset == null && !sessionStateStoreEnabled && publishQosMax != 2 && isSetCleanStart(sessionFlags))
                {
                    awaitedReset = newGroupOffsetsReset(routedId, resolvedId, clientId,
                        resolveMessagesTopics(binding), retainedTopic);
                    awaitedReset.awaiting.add(this);
                    awaitedReset.doOpenMetas(traceId, authorization);
                }
                else if (awaitedReset != null)
                {
                    awaitedReset.awaiting.add(this);
                }
                else
                {
                    doStartSession(traceId, authorization);
                }
            }
        }

        private void onGroupOffsetsReset(
            long traceId,
            long authorization)
        {
            awaitedReset = null;
            doStartSession(traceId, authorization);
        }

        private void doStartSession(
            long traceId,
            long authorization)
        {
            if (binding.capabilities == 0)
            {
                retainedDescribe = new KafkaRetainedDescribeStream(routedId, resolvedId, this);
                retainedDescribe.doKafkaBegin(traceId, authorization, 0);
            }
            else
            {
                doOpenSession(traceId, authorization);
            }
        }

        private void cancelAwaitedReset()
        {
            if (awaitedReset != null)
            {
                awaitedReset.awaiting.remove(this);
                awaitedReset = null;
            }
        }

        private void onRetainedDescribed(
            long traceId,
            long authorization,
            boolean compacted)
        {
            retainedDescribe = null;

            if (binding.capabilities == 0)
            {
                binding.capabilities = compacted ? MQTT_KAFKA_CAPABILITIES : MQTT_KAFKA_CAPABILITIES & ~RETAIN_AVAILABLE_MASK;

                if (!compacted)
                {
                    events.onNonCompactRetainedTopic(traceId, resolvedId, retainedTopic);
                }
            }

            doOpenSession(traceId, authorization);
        }

        private void doOpenSession(
            long traceId,
            long authorization)
        {
            if (isSetWillFlag(sessionFlags) && !isSetCleanStart(sessionFlags))
            {
                session.doKafkaBeginIfNecessary(traceId, authorization, affinity);
            }
            else
            {
                doEstablishSession(traceId, authorization);
            }
        }

        private void onMqttData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final long budgetId = data.budgetId();
            final int flags = data.flags();
            final int reserved = data.reserved();
            final OctetsFW extension = data.extension();
            final OctetsFW payload = data.payload();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence + reserved;

            assert initialAck <= initialSeq;

            final DirectBufferEx buffer = payload.buffer();
            final int offset = payload.offset();
            final int limit = payload.limit();


            final ExtensionFW dataEx = extension.get(extensionRO::tryWrap);
            final MqttDataExFW mqttDataEx =
                dataEx != null && dataEx.typeId() == mqttTypeId ? extension.get(mqttDataExRO::tryWrap) : null;
            final MqttSessionDataExFW mqttSessionDataEx =
                mqttDataEx != null && mqttDataEx.kind() == MqttDataExFW.KIND_SESSION ? mqttDataEx.session() : null;
            MqttSessionDataKind kind = mqttSessionDataEx != null ? mqttSessionDataEx.kind().get() : null;
            if (isSubscriptionStateStored() && isSessionReady())
            {
                if (kind == MqttSessionDataKind.STATE && hasInit(flags) && hasFin(flags))
                {
                    doMqttSessionStateStored(traceId, authorization, payload);
                }
                doMqttWindowStored(traceId, authorization);
            }
            else if (mqttSessionDataEx != null && hasInit(flags))
            {
                switch (kind)
                {
                case WILL:
                    onMqttWillData(traceId, authorization, budgetId, flags, payload, buffer, offset, limit);
                    break;
                case STATE:
                    onMqttStateData(traceId, authorization, budgetId, flags, reserved, payload, buffer, offset, limit);
                    break;
                }
            }
            else
            {
                session.doKafkaData(traceId, authorization, budgetId, reserved, flags, payload, EMPTY_OCTETS);
            }

            if (!isSessionStateStored() &&
                (mqttSessionDataEx == null || kind == MqttSessionDataKind.WILL) &&
                hasFin(flags))
            {
                String16FW willSignalKey = new String16FW.Builder()
                    .wrap(sessionSignalKeyBuffer, 0, sessionSignalKeyBuffer.capacity())
                    .set(clientId.asString() + WILL_SIGNAL_KEY_POSTFIX, UTF_8).build();
                Flyweight willSignalKafkaDataEx = kafkaDataExRW
                    .wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(kafkaTypeId)
                    .merged(m -> m.produce(mp -> mp
                        .deferred(0)
                        .timestamp(clock.millis())
                        .partition(p -> p.partitionId(-1).partitionOffset(-1))
                        .key(b -> b.length(willSignalKey.length())
                            .value(willSignalKey.value(), 0, willSignalKey.length()))
                        .hashKey(b -> b.length(clientId.length())
                            .value(clientId.value(), 0, clientId.length()))
                        .headersItem(h ->
                            h.nameLen(TYPE_HEADER_NAME_OCTETS.sizeof())
                                .name(TYPE_HEADER_NAME_OCTETS)
                                .valueLen(WILL_SIGNAL_NAME_OCTETS.sizeof())
                                .value(WILL_SIGNAL_NAME_OCTETS))))
                    .build();

                final MqttSessionSignalFW willSignal = willSignal(clientId, delay, MqttTime.UNKNOWN.value(), lifetimeId, willId);

                sessionPadding += willSignal.sizeof();
                session.doKafkaData(traceId, authorization, budgetId, willSignal.sizeof(), sessionPadding, COMPLETE,
                    willSignal, willSignalKafkaDataEx);

                if (isSubscriptionStateStored())
                {
                    willSignalSeq = session.initialSeq;
                }
                else
                {
                    doFlushProduceAndFetchWithFilter(traceId, authorization, budgetId);
                }
            }
        }

        private void onMqttWillData(
            long traceId,
            long authorization,
            long budgetId,
            int flags,
            OctetsFW payload,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            if (lifetimeId == null)
            {
                lifetimeId = supplyLifetimeId.get();
            }
            this.willId = supplyWillId.get();

            MqttWillMessageFW will = mqttWillRO.tryWrap(buffer, offset, limit);
            this.delay = Math.min(SECONDS.toMillis(will.delay()), sessionExpiryMillis());
            final int expiryInterval = will.expiryInterval() == -1 ? -1 : will.expiryInterval();
            final MqttWillMessageFW.Builder willMessageBuilder =
                mqttMessageRW.wrap(willMessageBuffer, 0, willMessageBuffer.capacity())
                    .topic(will.topic())
                    .delay(MILLISECONDS.toSeconds(delay))
                    .qos(will.qos())
                    .flags(will.flags())
                    .expiryInterval(expiryInterval)
                    .contentType(will.contentType())
                    .format(will.format())
                    .responseTopic(will.responseTopic())
                    .lifetimeId(lifetimeId)
                    .willId(willId)
                    .correlation(will.correlation())
                    .properties(will.properties())
                    .payloadSize(will.payloadSize());

            Flyweight kafkaPayload = willMessageBuilder.build();
            int payloadSize = payload.sizeof() - will.sizeof();
            willMessageBuffer.putBytes(kafkaPayload.limit(), payload.buffer(), offset + will.sizeof(), payloadSize);

            int length = kafkaPayload.sizeof() + payloadSize;

            String16FW key = new String16FW.Builder().wrap(willKeyBuffer, 0, willKeyBuffer.capacity())
                .set(clientId.asString() + WILL_KEY_POSTFIX + lifetimeId, UTF_8).build();

            Flyweight kafkaDataEx = kafkaDataExRW
                .wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m -> m.produce(mp -> mp
                    .deferred(will.payloadSize() - payloadSize)
                    .timestamp(clock.millis())
                    .partition(p -> p.partitionId(-1).partitionOffset(-1))
                    .key(b -> b.length(key.length())
                        .value(key.value(), 0, key.length()))
                    .hashKey(b -> b.length(clientId.length())
                        .value(clientId.value(), 0, clientId.length()))))
                .build();

            session.doKafkaData(traceId, authorization, budgetId, length, sessionPadding, flags,
                willMessageBuffer, 0, length, kafkaDataEx);
            sessionPadding += kafkaPayload.sizeof() - will.sizeof();
        }

        private void onMqttStateData(
            long traceId,
            long authorization,
            long budgetId,
            int flags,
            int reserved,
            OctetsFW payload,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            Flyweight kafkaDataEx = kafkaDataExRW
                .wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m -> m.produce(mp -> mp
                    .deferred(0)
                    .timestamp(clock.millis())
                    .partition(p -> p.partitionId(-1).partitionOffset(-1))
                    .key(b -> b.length(clientId.length())
                        .value(clientId.value(), 0, clientId.length()))
                    .hashKey(b -> b.length(clientId.length())
                        .value(clientId.value(), 0, clientId.length()))))
                .build();

            Flyweight kafkaPayload = payload.sizeof() > 0
                ? payloadRO.wrap(buffer, offset, limit) : EMPTY_OCTETS;

            session.doKafkaData(traceId, authorization, budgetId, reserved,
                sessionPadding, flags, kafkaPayload, kafkaDataEx);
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

            assert mqttFlushEx.kind() == MqttFlushExFW.KIND_SESSION;
            final MqttSessionFlushExFW mqttPublishFlushEx = mqttFlushEx.session();

            final int packetId = mqttPublishFlushEx.packetId();

            int slot = metadata != null ? metadata.partitions.first(packetId) : MqttKafkaPacketPartitions.NO_SLOT;
            if (slot != MqttKafkaPacketPartitions.NO_SLOT)
            {
                while (slot != MqttKafkaPacketPartitions.NO_SLOT)
                {
                    final int next = metadata.partitions.next(slot);
                    doCommitOffsetComplete(traceId, authorization,
                        metadata.partitions.topic(slot), metadata.partitions.partitionId(slot), packetId);
                    slot = next;
                }
            }
            else
            {
                doMqttFlush(traceId, authorization, 0, 0, packetId);
            }
        }

        private void applyEndSessionExpiry(
            OctetsFW extension)
        {
            final MqttEndExFW mqttEndEx = extension.get(mqttEndExRO::tryWrap);
            if (mqttEndEx != null)
            {
                sessionExpiry = mqttEndEx.expiry();
            }
        }

        private void onMqttEnd(
            EndFW end)
        {
            releaseStoredSession();

            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();
            final long traceId = end.traceId();
            final long authorization = end.authorization();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence;
            state = StreamState.closeInitial(state);

            assert initialAck <= initialSeq;

            doMqttSessionInbound(traceId, authorization);
            applyEndSessionExpiry(end.extension());

            cancelAwaitedReset();
            if (isSetWillFlag(sessionFlags))
            {
                // Cleanup will message + will signal
                String16FW key = new String16FW.Builder().wrap(willKeyBuffer, 0, willKeyBuffer.capacity())
                    .set(clientId.asString() + WILL_KEY_POSTFIX + lifetimeId, UTF_8).build();
                Flyweight kafkaWillDataEx = kafkaDataExRW
                    .wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(kafkaTypeId)
                    .merged(m -> m.produce(mp -> mp
                        .deferred(0)
                        .timestamp(clock.millis())
                        .partition(p -> p.partitionId(-1).partitionOffset(-1))
                        .key(b -> b.length(key.length())
                            .value(key.value(), 0, key.length()))
                        .hashKey(b -> b.length(clientId.length())
                            .value(clientId.value(), 0, clientId.length()))))
                    .build();

                session.doKafkaData(traceId, authorization, 0, 0, COMPLETE,
                    null, kafkaWillDataEx);

                String16FW willSignalKey = new String16FW.Builder()
                    .wrap(sessionSignalKeyBuffer, 0, sessionSignalKeyBuffer.capacity())
                    .set(clientId.asString() + WILL_SIGNAL_KEY_POSTFIX, UTF_8).build();
                Flyweight willSignalKafkaDataEx = kafkaDataExRW
                    .wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(kafkaTypeId)
                    .merged(m -> m.produce(mp -> mp
                        .deferred(0)
                        .timestamp(clock.millis())
                        .partition(p -> p.partitionId(-1).partitionOffset(-1))
                        .key(b -> b.length(willSignalKey.length())
                            .value(willSignalKey.value(), 0, willSignalKey.length()))
                        .hashKey(b -> b.length(clientId.length())
                            .value(clientId.value(), 0, clientId.length()))
                        .headersItem(h ->
                            h.nameLen(TYPE_HEADER_NAME_OCTETS.sizeof())
                                .name(TYPE_HEADER_NAME_OCTETS)
                                .valueLen(WILL_SIGNAL_NAME_OCTETS.sizeof())
                                .value(WILL_SIGNAL_NAME_OCTETS))))
                    .build();

                session.doKafkaData(traceId, authorization, 0, 0, COMPLETE,
                    null, willSignalKafkaDataEx);
            }

            if (isSessionExpiring() && !isSubscriptionStateStored())
            {
                final MqttSessionSignalFW expirySignal =
                    expirySignal(clientId, sessionExpiryDelay(), clock.millis() + sessionExpiryMillis());
                sessionPadding += expirySignal.sizeof();
                session.sendExpirySignal(authorization, traceId, expirySignal); // expire at expireAt
            }

            session.doKafkaEnd(traceId, authorization);

            metas.forEach(m -> m.doKafkaEnd(traceId, authorization));
            if (retainedDescribe != null)
            {
                retainedDescribe.doKafkaEnd(traceId, authorization);
            }
            if (offsetFetch != null)
            {
                offsetFetch.doKafkaEnd(traceId, authorization);
            }
            if (findCoordinator != null)
            {
                findCoordinator.doKafkaEnd(traceId, authorization);
            }
            if (offsetDelete != null)
            {
                offsetDelete.doKafkaEnd(traceId, authorization);
            }

            if (producerInit != null)
            {
                producerInit.doKafkaEnd(traceId, authorization);
            }
            if (offsetCommit != null)
            {
                offsetCommit.doKafkaEnd(traceId, authorization);
            }

            if (isSubscriptionStateStored() && StreamState.replyOpening(state))
            {
                doMqttEnd(traceId, authorization);
            }
        }

        private void onMqttAbort(
            AbortFW abort)
        {
            releaseStoredSession();

            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence;
            state = StreamState.closeInitial(state);

            assert initialAck <= initialSeq;

            doMqttSessionInbound(traceId, authorization);
            applyEndSessionExpiry(abort.extension());

            cancelAwaitedReset();
            if (isSetWillFlag(sessionFlags))
            {
                session.sendWillSignal(traceId, authorization);
            }
            if (isSessionExpiring() && !isSubscriptionStateStored())
            {
                final MqttSessionSignalFW expirySignal =
                    expirySignal(clientId, sessionExpiryDelay(), clock.millis() + sessionExpiryMillis());
                sessionPadding += expirySignal.sizeof();
                session.sendExpirySignal(authorization, traceId, expirySignal); // expire at expireAt
            }

            if (isSetWillFlag(sessionFlags) || isSessionExpiring() && !isSubscriptionStateStored())
            {
                session.doKafkaEnd(traceId, authorization);
                doMqttAbort(traceId, authorization);
            }
            else
            {
                session.doKafkaAbort(traceId, authorization);
                doAbortSessionStreams(traceId, authorization);

                if (isSubscriptionStateStored() && StreamState.replyOpening(state))
                {
                    doMqttAbort(traceId, authorization);
                }
            }
        }

        private void doAbortSessionStreams(
            long traceId,
            long authorization)
        {
            metas.forEach(m -> m.doKafkaAbort(traceId, authorization));
            if (retainedDescribe != null)
            {
                retainedDescribe.doKafkaAbort(traceId, authorization);
            }
            if (offsetFetch != null)
            {
                offsetFetch.doKafkaAbort(traceId, authorization);
            }
            if (findCoordinator != null)
            {
                findCoordinator.doKafkaAbort(traceId, authorization);
            }
            if (offsetDelete != null)
            {
                offsetDelete.doKafkaAbort(traceId, authorization);
            }
            if (producerInit != null)
            {
                producerInit.doKafkaAbort(traceId, authorization);
            }
            if (offsetCommit != null)
            {
                offsetCommit.doKafkaAbort(traceId, authorization);
            }
        }

        private void onMqttReset(
            ResetFW reset)
        {
            releaseStoredSession();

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

            cancelAwaitedReset();

            session.doKafkaReset(traceId);

            metas.forEach(m -> m.doKafkaReset(traceId));
            if (retainedDescribe != null)
            {
                retainedDescribe.doKafkaReset(traceId);
            }
            if (offsetFetch != null)
            {
                offsetFetch.doKafkaReset(traceId);
            }
            if (findCoordinator != null)
            {
                findCoordinator.doKafkaReset(traceId);
            }
            if (offsetDelete != null)
            {
                offsetDelete.doKafkaReset(traceId);
            }
            if (producerInit != null)
            {
                producerInit.doKafkaReset(traceId);
            }
            if (offsetCommit != null)
            {
                offsetCommit.doKafkaReset(traceId);
            }
        }

        private void onMqttSignal(
            SignalFW signal)
        {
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
            final boolean wasOpen = StreamState.replyOpened(state);

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

            replyAck = acknowledge;
            replyMax = maximum;
            replyPad = padding;
            state = StreamState.openReply(state);

            assert replyAck <= replySeq;

            if (isSubscriptionStateStored() && isSessionReady())
            {
                doMqttWindowStored(traceId, authorization);
            }
            else
            {
                session.doKafkaWindow(traceId, authorization, budgetId, capabilities);
            }
        }

        private void doMqttBegin(
            long traceId,
            long authorization,
            long affinity,
            Flyweight extension)
        {
            if (!StreamState.replyOpening(state))
            {
                replySeq = session.replySeq;
                replyAck = session.replyAck;
                replyMax = session.replyMax;
                state = StreamState.openingReply(state);

                doBegin(mqtt, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, affinity, extension);
            }
        }

        private void doMqttSessionState(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int flags,
            OctetsFW payload)
        {
            final Flyweight sessionStateData = payload.sizeof() > 0 ? resolveSubscriptions(authorization, payload) : EMPTY_OCTETS;
            final DirectBufferEx buffer = sessionStateData.buffer();
            final int offset = sessionStateData.offset();
            final int limit = sessionStateData.limit();
            final int length = limit - offset;

            doData(mqtt, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, flags, reserved, buffer, offset, length, EMPTY_OCTETS);

            replySeq += reserved;

            assert replySeq <= replyAck + replyMax;
        }

        private Flyweight resolveSubscriptions(
            long authorization,
            OctetsFW payload)
        {
            final MqttSessionStateFW sessionState = mqttSessionStateRO.wrap(payload.buffer(), payload.offset(), payload.limit());
            final MqttSessionStateFW.Builder resolvedState =
                mqttSessionStateRW.wrap(sessionStateBuffer, 0, sessionStateBuffer.capacity());

            resolveBinding = supplyBinding.apply(routedId);
            resolveAuthorization = authorization;

            switch (sessionState.kind())
            {
            case V1:
                resolvedState.sessionStateV1(resolveSessionStateV1Writer);
                break;
            case V2:
                resolvedState.sessionStateV2(resolveSessionStateV2Writer);
                break;
            case V3:
                resolvedState.sessionStateV3(resolveSessionStateV3Writer);
                break;
            }

            return resolvedState.build();
        }

        private void doMqttData(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int flags,
            OctetsFW payload)
        {
            doData(mqtt, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, flags, reserved, payload, EMPTY_OCTETS);

            replySeq += reserved;

            assert replySeq <= replyAck + replyMax;
        }

        private void doMqttFlush(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int packetId)
        {
            if (metadata == null || !metadata.partitions.contains(packetId))
            {
                final MqttFlushExFW mqttFlushEx =
                    mqttFlushExRW.wrap(extBuffer, FlushFW.FIELD_OFFSET_EXTENSION, extBuffer.capacity())
                        .typeId(mqttTypeId)
                        .session(p -> p.packetId(packetId))
                        .build();

                doFlush(mqtt, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization,
                    budgetId, reserved, mqttFlushEx);
            }
        }

        private void doMqttSessionInbound(
            long traceId,
            long authorization)
        {
            if (isInboundStored() && sessionExpiry != 0 && StreamState.replyOpening(state) && !StreamState.replyClosed(state))
            {
                final MqttKafkaSessionOffsetsFW inbound = sessionOffsetsHelper.encodeAcknowledged(metadata);

                final MqttFlushExFW mqttFlushEx =
                    mqttFlushExRW.wrap(extBuffer, FlushFW.FIELD_OFFSET_EXTENSION, extBuffer.capacity())
                        .typeId(mqttTypeId)
                        .session(s -> s.inbound(i -> i.set(inbound.buffer(), inbound.offset(), inbound.sizeof())))
                        .build();

                doFlush(mqtt, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization,
                    0L, 0, mqttFlushEx);
            }
        }

        private void doMqttAbort(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                replySeq = session.replySeq;
                state = StreamState.closeReply(state);

                doAbort(mqtt, originId, routedId, replyId, replySeq, replyAck,
                    StreamState.closeReply(StreamState.abortingReply(state)), replyMax, traceId, authorization);
            }

            doAbortSessionStreams(traceId, authorization);
        }

        private void doMqttEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                replySeq = session.replySeq;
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

                doReset(mqtt, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax, traceId, extension);
            }
        }

        private void doMqttReset(
            long traceId)
        {
            final Flyweight mqttResetEx = mqttSessionResetExRW
                .wrap(sessionExtBuffer, 0, sessionExtBuffer.capacity())
                .typeId(mqttTypeId)
                .reasonCode(MQTT_IMPLEMENTATION_SPECIFIC_ERROR)
                .build();

            doMqttReset(traceId, mqttResetEx);

            doAbortSessionStreams(traceId, 0L);
        }

        private void doMqttWindow(
            long authorization,
            long traceId,
            long budgetId,
            long mqttAck,
            int capabilities)
        {
            initialAck = Math.min(mqttAck, initialSeq);
            initialMax = session.initialMax;

            doWindow(mqtt, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, budgetId, willPadding, 0, capabilities);
        }

        private void doMqttWindowStored(
            long traceId,
            long authorization)
        {
            initialAck = Math.max(initialAck, initialSeq - (replySeq - replyAck));
            initialMax = Math.min(sessionStateBuffer.capacity(), replyMax);

            doWindow(mqtt, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, 0L, replyPad, 0, 0);
        }

        private void doMqttSessionStateStored(
            long traceId,
            long authorization,
            OctetsFW payload)
        {
            final Flyweight resolvedState = payload.sizeof() > 0 ? resolveSubscriptions(authorization, payload) : EMPTY_OCTETS;
            final int length = resolvedState.limit() - resolvedState.offset();
            final int reserved = length + replyPad;

            assert reserved <= replyMax - (replySeq - replyAck);

            doData(mqtt, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, 0L, COMPLETE, reserved, resolvedState.buffer(), resolvedState.offset(), length,
                EMPTY_OCTETS);

            replySeq += reserved;
        }

        private void doEstablishSession(
            long traceId,
            long authorization)
        {
            if (publishQosMax != 2)
            {
                if (isSessionStreamOmitted())
                {
                    doCreateStoredSession(traceId, authorization);
                }
                else
                {
                    onSessionBegin(traceId, authorization, affinity);
                    session = new KafkaSessionStateProxy(routedId, resolvedId, this);
                    session.doKafkaBeginIfNecessary(traceId, authorization, affinity);
                }
            }
            else
            {
                if (isSetWillFlag(sessionFlags))
                {
                    session.doKafkaBeginIfNecessary(traceId, authorization, affinity);
                }
                doOpenSessionStreams(traceId, authorization);
            }
        }

        private void doOpenSessionStreams(
            long traceId,
            long authorization)
        {
            openMetaStreams(traceId, authorization);

            if (isSessionStateStored())
            {
                producerInit = new KafkaInitProducerStream(routedId, resolvedId, this);
                producerInit.doKafkaBegin(traceId, authorization, 0);
            }
            else
            {
                if (!sessionStateStoreEnabled)
                {
                    offsetCommit = new KafkaOffsetCommitStream(routedId, resolvedId, this);
                    offsetCommit.doKafkaBegin(traceId, authorization, 0);
                }

                if (isSetCleanStart(sessionFlags))
                {
                    if (!sessionStateStoreEnabled)
                    {
                        final String groupId = groupIdPrefix + "-" + clientId.asString();
                        findCoordinator = new KafkaFindCoordinatorStream(routedId, resolvedId, this, groupId);
                        findCoordinator.doKafkaBegin(traceId, authorization, 0);
                    }

                    producerInit = new KafkaInitProducerStream(routedId, resolvedId, this);
                    producerInit.doKafkaBegin(traceId, authorization, 0);
                }
                else if (!sessionStateStoreEnabled)
                {
                    offsetFetch = new KafkaOffsetFetchStream(routedId, resolvedId, this);
                    offsetFetch.doKafkaBegin(traceId, authorization, 0);
                }
                else if (producerId == 0L)
                {
                    producerInit = new KafkaInitProducerStream(routedId, resolvedId, this);
                    producerInit.doKafkaBegin(traceId, authorization, 0);
                }
            }
        }

        private void openMetaStreams(
            long traceId,
            long authorization)
        {
            messagesTopics.forEach(t ->
            {
                final KafkaMetaStream meta =
                    new KafkaMetaStream(routedId, resolvedId, this, t, false);
                metas.add(meta);
                meta.doKafkaBegin(traceId, authorization, 0);
            });

            final KafkaMetaStream retainedMeta =
                new KafkaMetaStream(routedId, resolvedId, this, retainedTopic, true);
            metas.add(retainedMeta);
            retainedMeta.doKafkaBegin(traceId, authorization, 0);
        }

        private void onSessionBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            if (publishQosMax != 2)
            {
                doMqttSessionBegin(traceId, authorization, affinity);
            }
        }

        private void doMqttSessionBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            Flyweight mqttBeginEx = mqttSessionBeginExRW
                .wrap(sessionExtBuffer, 0, sessionExtBuffer.capacity())
                .typeId(mqttTypeId)
                .session(sessionBuilder ->
                {
                    sessionBuilder
                        .flags(sessionFlags)
                        .expiry(sessionExpiry)
                        .subscribeQosMax(MQTT_KAFKA_MAX_QOS)
                        .publishQosMax(publishQosMax)
                        .capabilities(capabilities(binding))
                        .clientId(clientId);

                    if (metadata != null)
                    {
                        metadata.offsets.values().forEach(o ->
                            o.forEachPacketId(packetId -> sessionBuilder.appendPacketIds((short) packetId)));
                    }
                }).build();

            doMqttBegin(traceId, authorization, affinity, mqttBeginEx);
        }

        @Override
        public void onPartitionsFetched(
            long traceId,
            long authorization,
            String16FW topic,
            Array32FW<KafkaPartitionFW> partitions,
            KafkaMetaStream meta)
        {
            fetchedPartitions.add(topicPartitions(topic.asString(), partitions));

            doAdvanceSession(traceId, authorization);
        }

        private void onOffsetFetched(
            long traceId,
            long authorization,
            List<KafkaOffsetMetadata> entries,
            KafkaOffsetFetchStream kafkaOffsetFetchStream)
        {
            if (!StreamState.initialClosed(offsetFetch.state))
            {
                kafkaOffsetFetchStream.doKafkaEnd(traceId, authorization);

                if (entries.stream().noneMatch(e -> e.producerId != 0))
                {
                    producerInit = new KafkaInitProducerStream(routedId, resolvedId, this);
                    producerInit.doKafkaBegin(traceId, authorization, 0);
                }
                else
                {
                    entries.forEach(this::restoreOffsets);
                }

                doAdvanceSession(traceId, authorization);
                this.metadata.onOffsetsAvailable(traceId, authorization);
            }
        }

        private void restoreInbound(
            OctetsFW inbound)
        {
            final MqttKafkaSessionOffsetsFW sessionOffsets =
                sessionOffsetsRO.wrap(inbound.buffer(), inbound.offset(), inbound.limit());

            sessionOffsetsHelper.decode(sessionOffsets, this.metadata.inflight).forEach(entry ->
            {
                restoreOffsets(entry);
                this.producerId = entry.producerId;
                this.producerEpoch = entry.producerEpoch;
            });
        }

        private void restoreOffsets(
            KafkaOffsetMetadata entry)
        {
            this.metadata.restore(offsetKey(entry.topic, entry.partitionId), entry);
            entry.forEachPacketId(packetId -> this.metadata.partitions.add(packetId, entry.topic, entry.partitionId));
        }

        private void onProducerInit(
            long traceId,
            long authorization,
            long producerId,
            short producerEpoch)
        {
            this.producerId = producerId;
            this.producerEpoch = producerEpoch;

            doAdvanceSession(traceId, authorization);
        }

        private void onOffsetCommitOpened(
            long traceId,
            long authorization)
        {
            doAdvanceSession(traceId, authorization);
        }

        private void onOffsetCommitAck(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyOpening(state))
            {
                doAdvanceSession(traceId, authorization);
            }
            else
            {
                while (!unackedSeqs.isEmpty() && unackedSeqs.getLong(0) <= offsetCommit.initialAck)
                {
                    unackedSeqs.removeAt(0);
                    final int packetId = unackedPacketIds.remove();
                    metadata.partitions.removeFirst(packetId);

                    doMqttFlush(traceId, authorization, 0, 0, packetId);
                }

                doCommitSessionOffsets(traceId, authorization);
            }
        }

        @Override
        public void onGroupCoordinatorFound(
            KafkaFindCoordinatorStream kafkaFindCoordinatorStream,
            long traceId,
            long authorization,
            short error,
            int brokerId)
        {
            if (findCoordinator == kafkaFindCoordinatorStream)
            {
                kafkaFindCoordinatorStream.error = error;
                kafkaFindCoordinatorStream.brokerId = brokerId;
                kafkaFindCoordinatorStream.doKafkaEnd(traceId, authorization);

                doAdvanceSession(traceId, authorization);
            }
        }

        @Override
        public void onGroupOffsetsDeleted(
            KafkaOffsetDeleteStream kafkaOffsetDeleteStream,
            long traceId,
            long authorization)
        {
            if (offsetDelete == kafkaOffsetDeleteStream)
            {
                kafkaOffsetDeleteStream.doKafkaEnd(traceId, authorization);

                doAdvanceSession(traceId, authorization);
            }
        }

        @Override
        public void onPartitionsAborted(
            long traceId,
            long authorization)
        {
            doMqttAbort(traceId, authorization);
        }

        @Override
        public void onPartitionsReset(
            long traceId)
        {
            doMqttReset(traceId);
        }

        private void doAdvanceSession(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state) && !StreamState.replyClosed(state))
            {
                if (isSessionStateStored())
                {
                    if (isStoredSessionEstablishable())
                    {
                        doCreateStoredSession(traceId, authorization);
                    }
                }
                else
                {
                    if (isGroupOffsetsDeletable())
                    {
                        doDeleteGroupOffsets(traceId, authorization);
                    }

                    if (sessionStateStoreEnabled)
                    {
                        if (isInboundEstablishable())
                        {
                            seedProducerOffsets();
                            doCreateSessionStream(traceId, authorization);
                        }
                    }
                    else
                    {
                        if (isSessionOffsetsSeedable())
                        {
                            doSeedSessionOffsets(traceId, authorization);
                        }

                        if (isSessionEstablishable())
                        {
                            doCreateSessionStream(traceId, authorization);
                        }
                    }
                }
            }
        }

        private boolean isMetasDone()
        {
            boolean done = !metas.isEmpty();

            for (int index = 0; done && index < metas.size(); index++)
            {
                done = StreamState.initialClosed(metas.get(index).state);
            }

            return done;
        }

        private boolean isOffsetFetchDone()
        {
            return offsetFetch == null || StreamState.initialClosed(offsetFetch.state);
        }

        private boolean isProducerInitDone()
        {
            return producerInit == null || StreamState.initialClosed(producerInit.state);
        }

        private boolean isGroupOffsetsDeletable()
        {
            return findCoordinator != null && offsetDelete == null &&
                StreamState.initialClosed(findCoordinator.state) && findCoordinator.error == 0 && isMetasDone();
        }

        private boolean isGroupOffsetsSettled()
        {
            return findCoordinator == null ||
                StreamState.initialClosed(findCoordinator.state) &&
                    (findCoordinator.error != 0 || offsetDelete != null && StreamState.initialClosed(offsetDelete.state));
        }

        private boolean isSessionOffsetsSeedable()
        {
            return offsetCommit != null && StreamState.initialOpened(offsetCommit.state) && offsetCommit.seedLimit == 0L &&
                isMetasDone() && isOffsetFetchDone() && isProducerInitDone();
        }

        private boolean isStoredSessionEstablishable()
        {
            return !StreamState.replyOpening(state) && isMetasDone() && isProducerInitDone();
        }

        private boolean isInboundEstablishable()
        {
            return !isSessionEstablished() && isMetasDone() && isProducerInitDone() && isGroupOffsetsSettled();
        }

        private boolean isSessionEstablished()
        {
            return isSessionStreamOmitted() ? StreamState.replyOpening(state) : session instanceof KafkaSessionStateProxy;
        }

        private boolean isSessionEstablishable()
        {
            return !(session instanceof KafkaSessionStateProxy) && offsetCommit != null &&
                offsetCommit.seedLimit != 0L && offsetCommit.initialAck >= offsetCommit.seedLimit &&
                isGroupOffsetsSettled();
        }

        private void doDeleteGroupOffsets(
            long traceId,
            long authorization)
        {
            offsetDelete = new KafkaOffsetDeleteStream(routedId, resolvedId, this,
                new MqttKafkaOffsetDeleteSource(findCoordinator.groupId, fetchedPartitions));
            offsetDelete.doKafkaBegin(traceId, authorization, findCoordinator.brokerId);
        }

        private void doSeedSessionOffsets(
            long traceId,
            long authorization)
        {
            if (producerInit != null)
            {
                seedProducerOffsets();
            }

            doProduceSessionOffsets(traceId, authorization, offsetCommit.initialBud);

            offsetCommit.seedLimit = offsetCommit.initialSeq;

            this.metadata.onOffsetsAvailable(traceId, authorization);
        }

        private void seedProducerOffsets()
        {
            this.metadata.seed(fetchedPartitions, producerId, producerEpoch);
        }

        private void doProduceSessionOffsets(
            long traceId,
            long authorization,
            long budgetId)
        {
            final MqttKafkaSessionOffsetsFW sessionOffsets = encodeSessionOffsets();

            final Flyweight offsetsDataEx = kafkaDataExRW
                .wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(commitOffsetMerged)
                .build();

            offsetCommit.doKafkaData(traceId, authorization, budgetId, COMPLETE,
                sessionOffsets, offsetsDataEx);
        }

        private void doCommitOffsetComplete(
            long traceId,
            long authorization,
            String topic,
            int partitionId,
            int packetId)
        {
            final long partitionKey = offsetKey(topic, partitionId);
            final KafkaOffsetMetadata offsetMetadata = metadata.offsets.get(partitionKey);
            offsetMetadata.removePacketId(packetId);
            offsetMetadata.sequence++;

            if (isInboundStored())
            {
                metadata.partitions.removeFirst(packetId);
                doMqttFlush(traceId, authorization, 0, 0, packetId);
            }
            else
            {
                unackedPacketIds.add(packetId);
                doCommitSessionOffsets(traceId, authorization);
            }
        }

        private MqttKafkaSessionOffsetsFW encodeSessionOffsets()
        {
            return sessionOffsetsHelper.encodeAcknowledged(metadata);
        }

        private void doCommitSessionOffsets(
            long traceId,
            long authorization)
        {
            final int uncommitted = unackedPacketIds.size() - unackedSeqs.size();

            if (uncommitted > 0 && StreamState.initialOpened(offsetCommit.state))
            {
                final MqttKafkaSessionOffsetsFW sessionOffsets = encodeSessionOffsets();

                if (offsetCommit.hasBudget(sessionOffsets.sizeof()))
                {
                    final Flyweight offsetsDataEx = kafkaDataExRW
                        .wrap(extBuffer, 0, extBuffer.capacity())
                        .typeId(kafkaTypeId)
                        .merged(commitOffsetMerged)
                        .build();

                    offsetCommit.doKafkaData(traceId, authorization, 0, COMPLETE, sessionOffsets, offsetsDataEx);

                    for (int i = 0; i < uncommitted; i++)
                    {
                        unackedSeqs.addLong(offsetCommit.initialSeq);
                    }
                }
            }
        }

        private void doCreateStoredSession(
            long traceId,
            long authorization)
        {
            if (publishQosMax == 2)
            {
                seedProducerOffsets();
            }

            doCreateSessionStateStored(traceId, authorization, publishQosMax == 2 ? 0 : affinity);
        }

        private void doCreateSessionStateStored(
            long traceId,
            long authorization,
            long affinity)
        {
            doMqttSessionBegin(traceId, authorization, affinity);
            doMqttSessionReady(traceId, authorization);
        }

        private void doMqttSessionReady(
            long traceId,
            long authorization)
        {
            readySeq = initialSeq;
            doMqttWindowStored(traceId, authorization);
            doMqttData(traceId, authorization, 0, 0, COMPLETE, EMPTY_OCTETS);

            if (publishQosMax == 2)
            {
                this.metadata.onOffsetsAvailable(traceId, authorization);
            }
        }

        private void onWillSignalAcknowledged(
            long traceId,
            long authorization,
            long acknowledge)
        {
            if (willSignalSeq != NO_SEQUENCE && !isSessionReady() && acknowledge >= willSignalSeq)
            {
                doMqttSessionReady(traceId, authorization);
            }
        }

        private void doFlushProduceAndFetchWithFilter(
            long traceId,
            long authorization,
            long budgetId)
        {
            final KafkaFlushExFW kafkaFlushEx =
                kafkaFlushExRW.wrap(writeBuffer, FlushFW.FIELD_OFFSET_EXTENSION, writeBuffer.capacity())
                    .typeId(kafkaTypeId)
                    .merged(m -> m.fetch(f ->
                    {
                        f.capabilities(c -> c.set(KafkaCapabilities.PRODUCE_AND_FETCH));
                        f.filtersItem(fi -> fi.conditionsItem(ci ->
                            ci.key(kb -> kb.length(clientId.length())
                                .value(clientId.value(), 0, clientId.length()))));
                    }))
                    .build();

            session.doKafkaFlush(traceId, authorization, budgetId, 0, kafkaFlushEx);
        }

        private void doCreateSessionStream(
            long traceId,
            long authorization)
        {
            if (isSessionStreamOmitted())
            {
                doCreateSessionStateStored(traceId, authorization, 0);
            }
            else
            {
                doMqttSessionBegin(traceId, authorization, 0);
                session.doKafkaEnd(traceId, authorization);
                session = new KafkaSessionStateProxy(routedId, resolvedId, this);
                session.doKafkaBeginIfNecessary(traceId, authorization, 0);
            }
        }
    }

    public final class KafkaSignalStream
    {
        private MessageConsumer kafka;
        private final long originId;
        private final long routedId;
        private final String16FW sessionsTopic;
        private final String16FW messagesTopic;
        private final String16FW retainedTopic;
        private final Set<String16FW> messagesTopics;
        private final Object2ObjectHashMap<String16FW, KafkaFetchWillStream> willFetchers;
        private final Int2ObjectHashMap<String16FW> expiryClientIds;

        private IntHashSet partitions;
        private int state;

        private long initialId;
        private long replyId;
        private long replySeq;
        private long replyAck;
        private int replyMax;
        private long reconnectAt;
        private int decodeSlot = NO_SLOT;
        private int decodeSlotOffset;

        private KafkaSignalStream(
            long originId,
            long routedId,
            String16FW sessionsTopic,
            String16FW messagesTopic,
            String16FW retainedTopic,
            Set<String16FW> messagesTopics)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.sessionsTopic = sessionsTopic;
            this.messagesTopic = messagesTopic;
            this.retainedTopic = retainedTopic;
            this.messagesTopics = messagesTopics;
            this.willFetchers = new Object2ObjectHashMap<>();
            this.expiryClientIds = new Int2ObjectHashMap<>();
            this.partitions = new IntHashSet();

        }

        private void onSignalMessage(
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
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onKafkaFlush(flush);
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
            case SignalFW.TYPE_ID:
                final SignalFW signal = signalRO.wrap(buffer, index, index + length);
                onSignal(signal);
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
            }
            else
            {
                final OctetsFW extension = data.extension();
                final OctetsFW payload = data.payload();
                final int flags = data.flags();
                final ExtensionFW dataEx = extension.get(extensionRO::tryWrap);
                final KafkaDataExFW kafkaDataEx =
                    dataEx != null && dataEx.typeId() == kafkaTypeId ? extension.get(kafkaDataExRO::tryWrap) : null;
                final KafkaMergedDataExFW kafkaMergedDataEx =
                    kafkaDataEx != null && kafkaDataEx.kind() == KafkaDataExFW.KIND_MERGED ? kafkaDataEx.merged() : null;
                final KafkaKeyFW key = kafkaMergedDataEx != null ? kafkaMergedDataEx.fetch().key() : null;

                reactToSignal:
                {
                    if (key != null && payload == null && hasFin(flags))
                    {
                        final OctetsFW type = kafkaMergedDataEx.fetch().headers()
                            .matchFirst(h -> h.name().equals(TYPE_HEADER_NAME_OCTETS)).value();

                        final String keyPostfix = type.equals(WILL_SIGNAL_NAME_OCTETS) ?
                            WILL_SIGNAL_KEY_POSTFIX : EXPIRY_SIGNAL_KEY_POSTFIX;

                        final String clientId0 = key.value()
                            .get((b, o, m) -> b.getStringWithoutLengthUtf8(o, m - o - keyPostfix.length()));
                        final String16FW clientId = new String16FW(clientId0);

                        if (type.equals(WILL_SIGNAL_NAME_OCTETS) && willDeliverIds.containsKey(clientId))
                        {
                            willDeliverIds.get(clientId).forEach(signaler::cancel);
                            KafkaFetchWillStream willFetcher = willFetchers.get(clientId);
                            if (willFetcher != null)
                            {
                                willFetcher.cleanup(traceId, authorization);
                            }
                        }
                        else if (type.equals(EXPIRY_SIGNAL_NAME_OCTETS) && sessionExpiryIds.containsKey(clientId))
                        {
                            signaler.cancel(sessionExpiryIds.removeKey(clientId));
                        }

                        break reactToSignal;
                    }

                    DirectBufferEx buffer = payload.buffer();
                    int offset = payload.offset();
                    int limit = payload.limit();
                    int length = limit - offset;

                    if (!hasFin(flags))
                    {
                        if (decodeSlot == NO_SLOT)
                        {
                            decodeSlot = bufferPool.acquire(replyId);
                            assert decodeSlotOffset == 0;
                        }

                        final MutableDirectBufferEx slotBuffer = bufferPool.buffer(decodeSlot);
                        slotBuffer.putBytes(decodeSlotOffset, buffer, offset, length);
                        decodeSlotOffset += length;
                    }
                    else
                    {
                        if (decodeSlot != NO_SLOT)
                        {
                            final MutableDirectBufferEx slotBuffer = bufferPool.buffer(decodeSlot);
                            slotBuffer.putBytes(decodeSlotOffset, buffer, offset, length);
                            buffer = slotBuffer;
                            offset = 0;
                            limit = decodeSlotOffset + length;
                        }

                        final MqttSessionSignalFW sessionSignal =
                            mqttSessionSignalRO.tryWrap(buffer, offset, limit);

                        if (sessionSignal != null)
                        {
                            switch (sessionSignal.kind())
                            {
                            case MqttSessionSignalFW.KIND_WILL:
                                final MqttWillSignalFW willSignal = sessionSignal.will();
                                onWillSignal(traceId, authorization, willSignal.instanceId(), willSignal.clientId(),
                                    willSignal.delay(), willSignal.deliverAt(), willSignal.lifetimeId(), willSignal.willId());
                                break;
                            case MqttSessionSignalFW.KIND_WILL_LONG:
                                final MqttWillSignalLongFW willSignalLong = sessionSignal.willLong();
                                onWillSignal(traceId, authorization, willSignalLong.instanceId(),
                                    willSignalLong.clientId(), willSignalLong.delay(), willSignalLong.deliverAt(),
                                    willSignalLong.lifetimeId(), willSignalLong.willId());
                                break;
                            case MqttSessionSignalFW.KIND_EXPIRY:
                                final MqttExpirySignalFW expirySignal = sessionSignal.expiry();
                                onExpirySignal(traceId, expirySignal.instanceId(), expirySignal.clientId(),
                                    expirySignal.delay(), expirySignal.expireAt());
                                break;
                            case MqttSessionSignalFW.KIND_EXPIRY_LONG:
                                final MqttExpirySignalLongFW expirySignalLong = sessionSignal.expiryLong();
                                onExpirySignal(traceId, expirySignalLong.instanceId(), expirySignalLong.clientId(),
                                    expirySignalLong.delay(), expirySignalLong.expireAt());
                                break;
                            }
                        }

                        cleanupDecodeSlot();
                    }
                }

                replyAck = replySeq;
                doKafkaWindow(traceId, authorization, 0, 0, 0);
            }
        }

        private void onWillSignal(
            long traceId,
            long authorization,
            String16FW signalInstanceId,
            String16FW willClientId,
            long delay,
            long deliverAt,
            String16FW lifetimeId,
            String16FW willId)
        {
            final boolean local = deliverAt == MqttTime.UNKNOWN.value() && instanceId.instanceId().equals(signalInstanceId);

            if (!local)
            {
                final long deliverAtResolved =
                    deliverAt == MqttTime.UNKNOWN.value() ? clock.millis() + delay : deliverAt;

                final String16FW clientId = new String16FW(willClientId.asString());

                KafkaFetchWillStream willFetcher =
                    new KafkaFetchWillStream(originId, routedId, this, sessionsTopic, clientId,
                        willId.asString(), lifetimeId.asString(), deliverAtResolved);
                willFetcher.doKafkaBegin(traceId, authorization, 0, lifetimeId);
                willFetchers.put(clientId, willFetcher);
            }
        }

        private void onExpirySignal(
            long traceId,
            String16FW signalInstanceId,
            String16FW signalClientId,
            long delay,
            long expireAt)
        {
            final boolean local = expireAt == MqttTime.UNKNOWN.value() && instanceId.instanceId().equals(signalInstanceId);

            if (!local)
            {
                final long expireAtResolved = expireAt == MqttTime.UNKNOWN.value() ? clock.millis() + delay : expireAt;
                final String16FW expiryClientId = new String16FW(signalClientId.asString());

                final int contextId = nextContextId++;
                expiryClientIds.put(contextId, expiryClientId);

                final long signalId =
                    signaler.signalAt(expireAtResolved, originId, routedId, initialId, traceId,
                        SIGNAL_EXPIRE_SESSION, contextId);
                final long previousSignalId = sessionExpiryIds.put(expiryClientId, signalId);
                if (previousSignalId != sessionExpiryIds.missingValue())
                {
                    signaler.cancel(previousSignalId);
                }
            }
        }

        private void onKafkaFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final long reserved = flush.reserved();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            final OctetsFW extension = flush.extension();
            final ExtensionFW flushEx = extension.get(extensionRO::tryWrap);
            final KafkaFlushExFW kafkaFlushEx =
                flushEx != null && flushEx.typeId() == kafkaTypeId ? extension.get(kafkaFlushExRO::tryWrap) : null;
            final KafkaMergedFlushExFW kafkaMergedFlushEx =
                kafkaFlushEx != null && kafkaFlushEx.kind() == KafkaDataExFW.KIND_MERGED ? kafkaFlushEx.merged() : null;
            final Array32FW<KafkaOffsetFW> progress =
                kafkaMergedFlushEx != null && kafkaMergedFlushEx.kind() == KafkaMergedFlushExFW.KIND_FETCH ?
                    kafkaMergedFlushEx.fetch().progress() : null;

            if (progress != null)
            {
                final IntHashSet newPartitions = new IntHashSet();
                progress.forEach(p -> newPartitions.add(p.partitionId()));
                if (!newPartitions.equals(partitions))
                {
                    instanceId.regenerate();
                    partitions = newPartitions;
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

            cleanupDecodeSlot();
            doKafkaEnd(traceId, authorization);

            if (reconnectDelay != 0)
            {
                if (reconnectAt != NO_CANCEL_ID)
                {
                    signaler.cancel(reconnectAt);
                }

                reconnectAt = signaler.signalAt(
                    clock.millis() + SECONDS.toMillis(reconnectDelay),
                    SIGNAL_CONNECT_WILL_STREAM,
                    this::onSignalConnectWillStream);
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

            cleanupDecodeSlot();
            doKafkaAbort(traceId, authorization);

            if (reconnectDelay != 0)
            {
                if (reconnectAt != NO_CANCEL_ID)
                {
                    signaler.cancel(reconnectAt);
                }

                reconnectAt = signaler.signalAt(
                    clock.millis() + SECONDS.toMillis(reconnectDelay),
                    SIGNAL_CONNECT_WILL_STREAM,
                    this::onSignalConnectWillStream);
            }
        }

        private void onKafkaReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();

            assert acknowledge <= sequence;

            cleanupDecodeSlot();

            if (reconnectDelay != 0)
            {
                if (reconnectAt != NO_CANCEL_ID)
                {
                    signaler.cancel(reconnectAt);
                }

                reconnectAt = signaler.signalAt(
                    clock.millis() + Math.min(50 << reconnectAttempt++, SECONDS.toMillis(reconnectDelay)),
                    SIGNAL_CONNECT_WILL_STREAM,
                    this::onSignalConnectWillStream);
            }
        }

        private void onSignal(
            SignalFW signal)
        {
            final int signalId = signal.signalId();

            switch (signalId)
            {
            case SIGNAL_EXPIRE_SESSION:
                onKafkaSessionExpirySignal(signal);
                break;
            default:
                break;
            }
        }

        private void onKafkaSessionExpirySignal(
            SignalFW signal)
        {
            final String16FW clientId = expiryClientIds.remove(signal.contextId());
            sessionExpiryIds.removeKey(clientId);
            final String16FW clientIdOffsets = new String16FW(clientId.asString() + OFFSETS_KEY_POSTFIX);
            doKafkaTombstone(clientId, clientId);
            doKafkaTombstone(clientIdOffsets, clientId);
            doKafkaExpirySignalTombstone(clientId);

            if (!sessionStateStoreConfigured && !storedSessions.remove(clientId.asString()))
            {
                newGroupOffsetsReset(originId, routedId, clientId, messagesTopics, retainedTopic)
                    .doOpenMetas(supplyTraceId.get(), 0L);
            }
        }

        private void doKafkaTombstone(
            String16FW key,
            String16FW hashKey)
        {
            Flyweight tombstoneKafkaDataEx = kafkaDataExRW
                .wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m -> m.produce(mp -> mp
                    .deferred(0)
                    .timestamp(clock.millis())
                    .partition(p -> p.partitionId(-1).partitionOffset(-1))
                    .key(b -> b.length(key.length())
                        .value(key.value(), 0, key.length()))
                    .hashKey(b -> b.length(hashKey.length())
                        .value(hashKey.value(), 0, hashKey.length()))))
                .build();

            doKafkaData(supplyTraceId.get(), 0, tombstoneKafkaDataEx);
        }

        private void doKafkaExpirySignalTombstone(
            String16FW clientId)
        {
            String16FW expirySignalKey = new String16FW(clientId.asString() + EXPIRY_SIGNAL_KEY_POSTFIX);
            Flyweight tombstoneKafkaDataEx = kafkaDataExRW
                .wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m -> m.produce(mp -> mp
                    .deferred(0)
                    .timestamp(System.currentTimeMillis())
                    .partition(p -> p.partitionId(-1).partitionOffset(-1))
                    .key(b -> b.length(expirySignalKey.length())
                        .value(expirySignalKey.value(), 0, expirySignalKey.length()))
                    .hashKey(b -> b.length(clientId.length())
                        .value(clientId.value(), 0, clientId.length()))
                    .headersItem(h ->
                        h.nameLen(TYPE_HEADER_NAME_OCTETS.sizeof())
                            .name(TYPE_HEADER_NAME_OCTETS)
                            .valueLen(EXPIRY_SIGNAL_NAME_OCTETS.sizeof())
                            .value(EXPIRY_SIGNAL_NAME_OCTETS))))
                .build();

            doKafkaData(supplyTraceId.get(), 0, tombstoneKafkaDataEx);
        }

        private void cleanupDecodeSlot()
        {
            if (decodeSlot != NO_SLOT)
            {
                bufferPool.release(decodeSlot);
                decodeSlot = NO_SLOT;
                decodeSlotOffset = 0;
            }
        }

        private void onSignalConnectWillStream(
            int signalId)
        {
            assert signalId == SIGNAL_CONNECT_WILL_STREAM;

            this.reconnectAt = NO_CANCEL_ID;

            reconnectAttempt = 0;
            state = 0;
            replySeq = 0;
            replyAck = 0;

            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);

            cleanupDecodeSlot();
            final long traceId = supplyTraceId.get();

            willFetchers.values().forEach(f -> f.cleanup(traceId, 0L));
            willFetchers.clear();

            doKafkaBegin(traceId, 0, 0);
        }


        private void doKafkaBegin(
            long timeMillis)
        {
            this.reconnectAt = signaler.signalAt(
                timeMillis,
                SIGNAL_CONNECT_WILL_STREAM,
                this::onSignalConnectWillStream);
        }

        private void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            assert state == 0;

            state = StreamState.openingInitial(state);

            kafka = newSignalStream(this::onSignalMessage, originId, routedId, initialId, 0, 0, state, 0,
                traceId, authorization, affinity, sessionsTopic);
        }

        private void doKafkaEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                if (StreamState.initialOpening(state))
                {
                    state = StreamState.closeInitial(state);

                    doEnd(kafka, originId, routedId, initialId, 0, 0, state, 0, traceId, authorization);
                }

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
            replyMax = 8192;

            state = StreamState.openReply(state);

            doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, padding, 0, capabilities);
        }


        private void doKafkaData(
            long traceId,
            long authorization,
            Flyweight extension)
        {

            doData(kafka, originId, routedId, initialId, 0, 0, state, 0,
                traceId, authorization, 0, COMPLETE, 0, null, extension);
        }
    }

    private final class KafkaFetchWillStream
    {
        private final KafkaSignalStream delegate;
        private final String16FW topic;
        private final String16FW clientId;
        private final String lifetimeId;
        private final String willId;
        private final long deliverAt;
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

        private int dataSlot = NO_SLOT;
        private int messageSlotOffset;
        private int willPayloadSize;
        private KafkaProduceWillStream willProducer;
        private KafkaProduceWillStream willRetainProducer;
        private int willMessageAckCount;
        private boolean willRetain;

        private KafkaFetchWillStream(
            long originId,
            long routedId,
            KafkaSignalStream delegate,
            String16FW topic,
            String16FW clientId,
            String willId,
            String lifetimeId,
            long deliverAt)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.delegate = delegate;
            this.topic = topic;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.clientId = clientId;
            this.willId = willId;
            this.lifetimeId = lifetimeId;
            this.deliverAt = deliverAt;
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
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onKafkaFlush(flush);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onKafkaWindow(window);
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
            }
            else
            {
                final OctetsFW extension = data.extension();
                final OctetsFW payload = data.payload();
                final int flags = data.flags();
                final ExtensionFW dataEx = extension.get(extensionRO::tryWrap);
                final KafkaDataExFW kafkaDataEx =
                    dataEx != null && dataEx.typeId() == kafkaTypeId ? extension.get(kafkaDataExRO::tryWrap) : null;
                final KafkaMergedDataExFW kafkaMergedDataEx =
                    kafkaDataEx != null && kafkaDataEx.kind() == KafkaDataExFW.KIND_MERGED ? kafkaDataEx.merged() : null;
                final KafkaKeyFW key = kafkaMergedDataEx != null ? kafkaMergedDataEx.fetch().key() : null;

                if (key != null && payload != null && hasInit(flags))
                {
                    MqttWillMessageFW willMessage =
                        mqttWillRO.wrap(payload.buffer(), payload.offset(), payload.limit());

                    if (willId.equals(willMessage.willId().asString()))
                    {
                        if (dataSlot == NO_SLOT)
                        {
                            dataSlot = bufferPool.acquire(initialId);
                        }

                        if (dataSlot == NO_SLOT)
                        {
                            doKafkaAbort(traceId, authorization);
                        }

                        final MutableDirectBufferEx dataBuffer = bufferPool.buffer(dataSlot);
                        dataBuffer.putBytes(0, willMessage.buffer(), willMessage.offset(), willMessage.sizeof());
                        int payloadSize = payload.sizeof() - willMessage.sizeof();
                        dataBuffer.putBytes(willMessage.sizeof(), payload.buffer(), willMessage.limit(), payloadSize);

                        willPayloadSize = willMessage.payloadSize();

                        willProducer =
                            new KafkaProduceWillStream(originId, routedId, this, delegate.messagesTopic,
                                willMessage.qos(), deliverAt, flags);
                        willProducer.doKafkaBegin(traceId, authorization, 0);
                        willMessageAckCount++;
                        if ((willMessage.flags() & 1 << MqttPublishFlags.RETAIN.value()) != 0)
                        {
                            willRetain = true;
                            willRetainProducer =
                                new KafkaProduceWillStream(originId, routedId, this, delegate.retainedTopic,
                                    willMessage.qos(), deliverAt, flags);
                            willRetainProducer.doKafkaBegin(traceId, authorization, 0);
                            willMessageAckCount++;
                        }
                    }
                    else
                    {
                        doKafkaEnd(traceId, authorization);
                    }
                }
                else if (payload != null && hasFin(flags))
                {
                    willProducer.doKafkaData(traceId, authorization, budgetId, payload.sizeof(), flags, payload,
                        EMPTY_OCTETS);
                    if (willRetain)
                    {
                        willRetainProducer
                            .doKafkaData(traceId, authorization, budgetId, payload.sizeof(), flags, payload, EMPTY_OCTETS);
                    }
                    doKafkaWindow(traceId, authorization, 0, 0, 0);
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
            final long reserved = flush.reserved();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            doKafkaEnd(traceId, authorization);
        }

        private void onKafkaWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();

            assert acknowledge <= sequence;

            initialAck = acknowledge;
            initialMax = maximum;
            state = StreamState.openInitial(state);

            assert initialAck <= initialSeq;
        }

        private void onWillMessageAcked(
            long traceId,
            long authorization)
        {
            if (--willMessageAckCount == 0)
            {
                bufferPool.release(dataSlot);
                dataSlot = NO_SLOT;
                messageSlotOffset = 0;

                // Cleanup will message + will signal
                String16FW key = new String16FW.Builder().wrap(willKeyBuffer, 0, willKeyBuffer.capacity())
                    .set(clientId.asString() + WILL_KEY_POSTFIX + lifetimeId, UTF_8).build();
                Flyweight kafkaWillDataEx = kafkaDataExRW
                    .wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(kafkaTypeId)
                    .merged(m -> m.produce(mp -> mp
                        .deferred(0)
                        .timestamp(clock.millis())
                        .partition(p -> p.partitionId(-1).partitionOffset(-1))
                        .key(b -> b.length(key.length())
                            .value(key.value(), 0, key.length()))
                        .hashKey(b -> b.length(clientId.length())
                            .value(clientId.value(), 0, clientId.length()))))
                    .build();

                delegate.doKafkaData(traceId, authorization, kafkaWillDataEx);

                String16FW willSignalKey = new String16FW.Builder()
                    .wrap(sessionSignalKeyBuffer, 0, sessionSignalKeyBuffer.capacity())
                    .set(clientId.asString() + WILL_SIGNAL_KEY_POSTFIX, UTF_8).build();
                Flyweight willSignalKafkaDataEx = kafkaDataExRW
                    .wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(kafkaTypeId)
                    .merged(m -> m.produce(mp -> mp
                        .deferred(0)
                        .timestamp(clock.millis())
                        .partition(p -> p.partitionId(-1).partitionOffset(-1))
                        .key(b -> b.length(willSignalKey.length())
                            .value(willSignalKey.value(), 0, willSignalKey.length()))
                        .hashKey(b -> b.length(clientId.length())
                            .value(clientId.value(), 0, clientId.length()))
                        .headersItem(h ->
                            h.nameLen(TYPE_HEADER_NAME_OCTETS.sizeof())
                                .name(TYPE_HEADER_NAME_OCTETS)
                                .valueLen(WILL_SIGNAL_NAME_OCTETS.sizeof())
                                .value(WILL_SIGNAL_NAME_OCTETS))))
                    .build();

                delegate.doKafkaData(traceId, authorization, willSignalKafkaDataEx);

                doKafkaEnd(traceId, authorization);
            }
        }

        private void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity,
            String16FW lifetimeId)
        {
            if (!StreamState.initialOpening(state))
            {
                state = StreamState.openingInitial(state);

                kafka = newKafkaStream(this::onKafkaMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                        initialMax,
                    traceId, authorization, affinity, clientId, lifetimeId, topic);
            }
        }

        private void doKafkaEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doEnd(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, authorization);
                delegate.willFetchers.remove(clientId);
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
            replyAck = replySeq;
            replyMax = bufferPool.slotCapacity();

            state = StreamState.openReply(state);

            doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, padding, replyPad, capabilities);
        }

        private void cleanup(
            long traceId,
            long authorization)
        {
            doKafkaEnd(traceId, authorization);
            if (willProducer != null)
            {
                willProducer.doKafkaEnd(traceId, authorization);
            }
            if (willRetainProducer != null)
            {
                willRetainProducer.doKafkaEnd(traceId, authorization);
            }

            if (dataSlot != NO_SLOT)
            {
                bufferPool.release(dataSlot);
                dataSlot = NO_SLOT;
            }

            messageSlotOffset = 0;
        }
    }

    private final class KafkaProduceWillStream
    {
        private MessageConsumer kafka;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final String16FW kafkaTopic;
        private final long deliverAt;
        private final long replyId;
        private final KafkaFetchWillStream delegate;
        private final int flags;
        private final int qos;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private KafkaProduceWillStream(
            long originId,
            long routedId,
            KafkaFetchWillStream delegate,
            String16FW kafkaTopic,
            int qos,
            long deliverAt,
            int flags)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.delegate = delegate;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.kafkaTopic = kafkaTopic;
            this.qos = qos;
            this.deliverAt = deliverAt;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.flags = flags;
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
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onKafkaWindow(window);
                break;
            case SignalFW.TYPE_ID:
                final SignalFW signal = signalRO.wrap(buffer, index, index + length);
                onKafkaSignal(signal);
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
        }

        private void onKafkaSignal(
            SignalFW signal)
        {
            final int signalId = signal.signalId();

            switch (signalId)
            {
            case SIGNAL_DELIVER_WILL_MESSAGE:
                onWillDeliverSignal(signal);
                break;
            default:
                break;
            }
        }


        private void onWillDeliverSignal(
            SignalFW signal)
        {
            sendWill(signal.traceId(), signal.authorization(), 0);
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
            final boolean wasOpen = StreamState.initialOpened(state);

            assert acknowledge <= sequence;
            assert acknowledge >= delegate.initialAck;
            assert maximum >= delegate.initialMax;

            initialAck = acknowledge;
            initialMax = maximum;
            state = StreamState.openInitial(state);

            assert initialAck <= initialSeq;

            if (!wasOpen)
            {
                final int contextId = nextContextId++;
                final long signalId =
                    signaler.signalAt(deliverAt, originId, routedId, initialId, traceId,
                        SIGNAL_DELIVER_WILL_MESSAGE, contextId);
                willDeliverIds.computeIfAbsent(delegate.clientId, k -> new LongArrayList()).add(signalId);
            }
            if (initialAck == delegate.willPayloadSize)
            {
                doKafkaEnd(traceId, authorization);
                delegate.onWillMessageAcked(traceId, authorization);
            }
        }

        private void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            initialSeq = delegate.initialSeq;
            initialAck = delegate.initialAck;
            initialMax = delegate.initialMax;
            state = StreamState.openingInitial(state);

            kafka = newKafkaStream(this::onKafkaMessage, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, affinity, kafkaTopic, qos);
        }

        private void doKafkaData(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int flags,
            OctetsFW payload,
            Flyweight extension)
        {
            if (hasFin(flags))
            {
                willDeliverIds.remove(delegate.clientId);
            }

            doData(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, budgetId, flags, reserved, payload, extension);

            initialSeq += reserved;

            assert initialSeq <= initialAck + initialMax;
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

        private void doKafkaWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding,
            int capabilities)
        {
            state = StreamState.openReply(state);

            doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, padding, replyPad, capabilities);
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

        private void sendWill(
            long traceId,
            long authorization,
            long budgetId)
        {
            final MutableDirectBufferEx dataBuffer = bufferPool.buffer(delegate.dataSlot);
            final MqttWillMessageFW will =
                mqttWillRO.wrap(dataBuffer, delegate.messageSlotOffset, dataBuffer.capacity());

            int payloadLimit = Math.min(will.limit() + will.payloadSize(), dataBuffer.capacity());

            final OctetsFW payload = payloadRO.wrap(dataBuffer, will.limit(), payloadLimit);

            Flyweight kafkaDataEx;

            kafkaHeadersRW.wrap(kafkaHeadersBuffer, 0, kafkaHeadersBuffer.capacity());


            String topicName = will.topic().asString();
            assert topicName != null;

            final DirectBufferEx topicNameBuffer = will.topic().value();

            final MutableDirectBufferEx keyBuffer = new UnsafeBufferEx(new byte[topicNameBuffer.capacity() + 4]);
            final KafkaKeyFW key = new KafkaKeyFW.Builder()
                .wrap(keyBuffer, 0, keyBuffer.capacity())
                .length(topicNameBuffer.capacity())
                .value(topicNameBuffer, 0, topicNameBuffer.capacity())
                .build();

            String[] topicHeaders = topicName.split("/", -1);
            for (String header : topicHeaders)
            {
                String16FW topicHeader = new String16FW(header);
                addHeader(helper.kafkaFilterHeaderName, topicHeader);
            }

            if (will.expiryInterval() != -1)
            {
                final MutableDirectBufferEx expiryBuffer = new UnsafeBufferEx(new byte[4]);
                expiryBuffer.putInt(0, will.expiryInterval(), ByteOrder.BIG_ENDIAN);
                kafkaHeadersRW.item(h ->
                {
                    h.nameLen(helper.kafkaTimeoutHeaderName.sizeof());
                    h.name(helper.kafkaTimeoutHeaderName);
                    h.valueLen(4);
                    h.value(expiryBuffer, 0, expiryBuffer.capacity());
                });
            }

            if (will.contentType().length() != -1)
            {
                addHeader(helper.kafkaContentTypeHeaderName, will.contentType());
            }

            if (will.payloadSize() != 0 && will.format() != null)
            {
                addHeader(helper.kafkaFormatHeaderName, will.format());
            }

            if (will.responseTopic().length() != -1)
            {
                final String16FW responseTopic = will.responseTopic();
                addHeader(helper.kafkaReplyToHeaderName, kafkaTopic);
                addHeader(helper.kafkaReplyKeyHeaderName, responseTopic);

                addFiltersHeader(responseTopic);
            }

            if (will.correlation().bytes() != null)
            {
                addHeader(helper.kafkaCorrelationHeaderName, will.correlation().bytes());
            }

            will.properties().forEach(property ->
                addHeader(property.key(), property.value()));

            addHeader(helper.kafkaQosHeaderName, qosLevels.get(will.qos()));

            kafkaDataEx = kafkaDataExRW
                .wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m -> m.produce(mp -> mp
                    .deferred(will.payloadSize() - payload.sizeof())
                    .timestamp(clock.millis())
                    .partition(p -> p.partitionId(-1).partitionOffset(-1))
                    .key(b -> b.set(key))
                    .headers(kafkaHeadersRW.build())))
                .build();

            doKafkaData(traceId, authorization, budgetId, payload.sizeof(), flags, payload, kafkaDataEx);
            delegate.doKafkaWindow(traceId, authorization, 0, 0, 0);
        }

        private void addHeader(
            OctetsFW key,
            OctetsFW value)
        {
            kafkaHeadersRW.item(h ->
            {
                h.nameLen(key.sizeof());
                h.name(key);
                h.valueLen(value.sizeof());
                h.value(value);
            });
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

        private void addHeader(String16FW key, String16FW value)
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

    private static KafkaTopicPartitions topicPartitions(
        String topic,
        Array32FW<KafkaPartitionFW> partitions)
    {
        final int[] partitionCount = {0};
        partitions.forEach(partition -> partitionCount[0] = Math.max(partitionCount[0], partition.partitionId() + 1));

        final KafkaTopicPartitions topicPartitions = new KafkaTopicPartitions(topic, partitionCount[0]);
        partitions.forEach(partition -> topicPartitions.add(partition.partitionId()));
        return topicPartitions;
    }

    private static boolean isSetWillFlag(
        int flags)
    {
        return (flags & 1 << MqttSessionFlags.WILL.value()) != 0;
    }

    private static boolean isSetCleanStart(
        int flags)
    {
        return (flags & 1 << MqttSessionFlags.CLEAN_START.value()) != 0;
    }

    private abstract class KafkaSessionStream
    {
        protected MessageConsumer kafka;
        protected final long originId;
        protected final long routedId;
        protected long initialId;
        protected long replyId;
        protected final MqttSessionProxy delegate;

        protected int state;

        protected long initialSeq;
        protected long initialAck;
        protected int initialMax;

        protected long replySeq;
        protected long replyAck;
        protected int replyMax;
        protected int replyPad;

        private KafkaSessionStream(
            long originId,
            long routedId,
            MqttSessionProxy delegate)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.delegate = delegate;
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

        protected void onKafkaBegin(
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

            if (isSetWillFlag(delegate.sessionFlags))
            {
                Flyweight mqttBeginEx = mqttSessionBeginExRW
                    .wrap(sessionExtBuffer, 0, sessionExtBuffer.capacity())
                    .typeId(mqttTypeId)
                    .session(sessionBuilder -> sessionBuilder
                        .flags(delegate.sessionFlags)
                        .expiry(delegate.sessionExpiry)
                        .subscribeQosMax(MQTT_KAFKA_MAX_QOS)
                        .publishQosMax(delegate.publishQosMax)
                        .capabilities(capabilities(delegate.binding))
                        .clientId(delegate.clientId))
                    .build();

                delegate.doMqttBegin(traceId, authorization, affinity, mqttBeginEx);
            }
            doKafkaWindow(traceId, authorization, 0, 0);
        }

        private void onKafkaData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final int reserved = data.reserved();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            if (replySeq > replyAck + replyMax)
            {
                doKafkaReset(traceId);
                delegate.doMqttAbort(traceId, authorization);
            }
            else
            {
                onKafkaDataImpl(data);
            }
        }

        protected abstract void onKafkaDataImpl(
            DataFW data);

        protected void onKafkaFlush(
            FlushFW flush)
        {
        }

        protected void onKafkaEnd(
            EndFW end)
        {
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

        protected void onKafkaReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final long traceId = reset.traceId();

            assert acknowledge <= sequence;

            delegate.doMqttReset(traceId);
        }

        protected void onKafkaWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();

            assert acknowledge <= sequence;
            assert acknowledge >= delegate.initialAck;
            assert maximum >= delegate.initialMax;

            initialAck = acknowledge;
            initialMax = maximum;
            state = StreamState.openInitial(state);

            assert initialAck <= initialSeq;
        }

        private void doKafkaBeginIfNecessary(
            long traceId,
            long authorization,
            long affinity)
        {
            if (!StreamState.initialOpening(state))
            {
                doKafkaBegin(traceId, authorization, affinity);
            }
        }

        protected abstract void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity);

        private boolean isKafkaOpen()
        {
            return kafka != null && StreamState.initialOpening(state) && !StreamState.initialClosed(state);
        }

        protected final void doKafkaData(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int padding,
            int flags,
            DirectBufferEx buffer,
            int offset,
            int limit,
            Flyweight extension)
        {
            if (isKafkaOpen() &&
                initialSeq + reserved - padding <= initialAck + initialMax)
            {
                doData(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, budgetId, flags, reserved, buffer, offset, limit, extension);

                initialSeq += reserved;

                assert initialSeq - padding <= initialAck + initialMax;
            }
        }

        protected final void doKafkaData(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int flags,
            OctetsFW payload,
            Flyweight extension)
        {
            if (isKafkaOpen() &&
                initialSeq + reserved <= initialAck + initialMax)
            {
                doData(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, budgetId, flags, reserved, payload, extension);

                initialSeq += reserved;

                assert initialSeq <= initialAck + initialMax;
            }
        }

        protected void doKafkaData(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int padding,
            int flags,
            Flyweight payload,
            Flyweight extension)
        {
            if (isKafkaOpen() &&
                initialSeq + reserved - padding <= initialAck + initialMax)
            {
                final DirectBufferEx buffer = payload.buffer();
                final int offset = payload.offset();
                final int limit = payload.limit();
                final int length = limit - offset;

                doData(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, budgetId, flags, reserved, buffer, offset, length, extension);

                initialSeq += reserved;

                assert initialSeq - padding <= initialAck + initialMax;
            }
        }

        private void doKafkaFlush(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            Flyweight extension)
        {
            if (isKafkaOpen())
            {
                doFlush(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, budgetId, reserved, extension);
            }
        }

        private void doKafkaEnd(
            long traceId,
            long authorization)
        {
            if (kafka != null && !StreamState.initialClosed(state))
            {
                initialSeq = delegate.initialSeq;
                initialAck = delegate.initialAck;
                initialMax = delegate.initialMax;
                state = StreamState.closeInitial(state);

                doEnd(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, authorization);
            }
        }

        protected void doKafkaAbort(
            long traceId,
            long authorization)
        {
            if (kafka != null && !StreamState.initialClosed(state))
            {
                initialSeq = delegate.initialSeq;
                initialAck = delegate.initialAck;
                initialMax = delegate.initialMax;
                state = StreamState.closeInitial(state);

                doAbort(kafka, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax, traceId, authorization);
            }
        }

        private void doKafkaReset(
            long traceId)
        {
            if (kafka != null && !StreamState.replyClosed(state))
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
            int capabilities)
        {
            if (kafka != null)
            {
                replyAck = delegate.replyAck;
                replyMax = delegate.replyMax;
                replyPad = delegate.replyPad;

                state = StreamState.openReply(state);

                doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, budgetId, replyPad, 0, capabilities);
            }
        }

        protected final void cancelExpirySignal(
            long authorization,
            long traceId)
        {
            final String16FW expirySignalKey = expirySignalKey(delegate.clientId);
            Flyweight expirySignalKafkaDataEx = kafkaDataExRW
                .wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m -> m.produce(mp -> mp
                    .deferred(0)
                    .timestamp(clock.millis())
                    .partition(p -> p.partitionId(-1).partitionOffset(-1))
                    .key(b -> b.length(expirySignalKey.length())
                        .value(expirySignalKey.value(), 0, expirySignalKey.length()))
                    .hashKey(b -> b.length(delegate.clientId.length())
                        .value(delegate.clientId.value(), 0, delegate.clientId.length()))
                    .headersItem(h ->
                        h.nameLen(TYPE_HEADER_NAME_OCTETS.sizeof())
                            .name(TYPE_HEADER_NAME_OCTETS)
                            .valueLen(EXPIRY_SIGNAL_NAME_OCTETS.sizeof())
                            .value(EXPIRY_SIGNAL_NAME_OCTETS))))
                .build();

            doKafkaData(traceId, authorization, 0, 0, COMPLETE,
                null, expirySignalKafkaDataEx);
        }

        protected final void sendExpirySignal(
            long authorization,
            long traceId,
            Flyweight payload)
        {
            final String16FW expirySignalKey = expirySignalKey(delegate.clientId);
            Flyweight expirySignalKafkaDataEx = kafkaDataExRW
                .wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m -> m.produce(mp -> mp
                    .deferred(0)
                    .timestamp(clock.millis())
                    .partition(p -> p.partitionId(-1).partitionOffset(-1))
                    .key(b -> b.length(expirySignalKey.length())
                        .value(expirySignalKey.value(), 0, expirySignalKey.length()))
                    .hashKey(b -> b.length(delegate.clientId.length())
                        .value(delegate.clientId.value(), 0, delegate.clientId.length()))
                    .headersItem(h ->
                        h.nameLen(TYPE_HEADER_NAME_OCTETS.sizeof())
                            .name(TYPE_HEADER_NAME_OCTETS)
                            .valueLen(EXPIRY_SIGNAL_NAME_OCTETS.sizeof())
                            .value(EXPIRY_SIGNAL_NAME_OCTETS))))
                .build();

            doKafkaData(traceId, authorization, 0, payload.sizeof(), delegate.sessionPadding, COMPLETE,
                payload, expirySignalKafkaDataEx);
        }

        private void sendWillSignal(
            long traceId,
            long authorization)
        {
            String16FW willSignalKey = new String16FW.Builder()
                .wrap(sessionSignalKeyBuffer, 0, sessionSignalKeyBuffer.capacity())
                .set(delegate.clientId.asString() + WILL_SIGNAL_KEY_POSTFIX, UTF_8).build();
            Flyweight willSignalKafkaDataEx = kafkaDataExRW
                .wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m -> m.produce(mp -> mp
                    .deferred(0)
                    .timestamp(clock.millis())
                    .partition(p -> p.partitionId(-1).partitionOffset(-1))
                    .key(b -> b.length(willSignalKey.length())
                        .value(willSignalKey.value(), 0, willSignalKey.length()))
                    .hashKey(b -> b.length(delegate.clientId.length())
                        .value(delegate.clientId.value(), 0, delegate.clientId.length()))
                    .headersItem(h ->
                        h.nameLen(TYPE_HEADER_NAME_OCTETS.sizeof())
                            .name(TYPE_HEADER_NAME_OCTETS)
                            .valueLen(WILL_SIGNAL_NAME_OCTETS.sizeof())
                            .value(WILL_SIGNAL_NAME_OCTETS))))
                .build();

            final MqttSessionSignalFW willSignal = willSignal(delegate.clientId, delegate.delay,
                clock.millis() + delegate.delay, delegate.lifetimeId, delegate.willId);

            doKafkaData(traceId, authorization, 0, willSignal.sizeof(), delegate.sessionPadding, COMPLETE,
                willSignal, willSignalKafkaDataEx);
        }
    }

    private final class KafkaSessionStateProxy extends KafkaSessionStream
    {
        private KafkaSessionStateProxy(
            long originId,
            long routedId,
            MqttSessionProxy delegate)
        {
            super(originId, routedId, delegate);
        }

        @Override
        protected void onKafkaBegin(
            BeginFW begin)
        {
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();
            final int maximum = begin.maximum();
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();
            final long affinity = begin.affinity();
            final OctetsFW extension = begin.extension();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge >= replyAck;

            replySeq = sequence;
            replyAck = acknowledge;
            replyMax = maximum;
            state = StreamState.openingReply(state);

            assert replyAck <= replySeq;

            final KafkaBeginExFW kafkaBeginEx = extension.get(kafkaBeginExRO::tryWrap);

            onKafkaBegin:
            {
                if (kafkaBeginEx != null)
                {
                    assert kafkaBeginEx.kind() == KafkaBeginExFW.KIND_MERGED;
                    final KafkaMergedBeginExFW kafkaMergedBeginEx = kafkaBeginEx.merged();

                    final KafkaConfigFW cleanupPolicyConfig =
                        kafkaMergedBeginEx.configs().matchFirst(c -> c.equals(CONFIG_COMPACT_CLEANUP_POLICY));

                    if (cleanupPolicyConfig == null)
                    {
                        Flyweight mqttResetEx = mqttSessionResetExRW
                            .wrap(sessionExtBuffer, 0, sessionExtBuffer.capacity())
                            .typeId(mqttTypeId)
                            .reasonCode(MQTT_IMPLEMENTATION_SPECIFIC_ERROR)
                            .build();
                        delegate.doMqttWindow(authorization, traceId, 0, 0, 0);
                        delegate.doMqttReset(traceId, mqttResetEx);
                        events.onMqttConnectionReset(traceId, routedId, delegate.sessionsTopic);
                        doKafkaWindow(traceId, authorization, 0, 0, 0, 0, 0);
                        doKafkaAbort(traceId, authorization);
                        break onKafkaBegin;
                    }
                }

                super.onKafkaBegin(begin);
            }
        }

        @Override
        protected void onKafkaDataImpl(
            DataFW data)
        {
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final long budgetId = data.budgetId();
            final int reserved = data.reserved();

            final int flags = data.flags();
            final OctetsFW payload = data.payload();
            final OctetsFW extension = data.extension();
            final ExtensionFW dataEx = extension.get(extensionRO::tryWrap);
            final KafkaDataExFW kafkaDataEx =
                dataEx != null && dataEx.typeId() == kafkaTypeId ? extension.get(kafkaDataExRO::tryWrap) : null;
            final KafkaMergedDataExFW kafkaMergedDataEx =
                kafkaDataEx != null && kafkaDataEx.kind() == KafkaDataExFW.KIND_MERGED ? kafkaDataEx.merged() : null;
            final KafkaKeyFW key = kafkaMergedDataEx != null ? kafkaMergedDataEx.fetch().key() : null;

            if (key != null && payload != null)
            {
                int keyLen = key.length();
                if (keyLen == delegate.clientId.length())
                {
                    delegate.doMqttSessionState(traceId, authorization, budgetId, reserved, flags, payload);
                }
            }
        }

        @Override
        protected void onKafkaFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final long traceId = flush.traceId();
            final long authorization = flush.authorization();
            final long budgetId = flush.budgetId();
            final int reserved = flush.reserved();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            delegate.doMqttData(traceId, authorization, budgetId, 0, COMPLETE, EMPTY_OCTETS);
        }

        @Override
        protected void onKafkaEnd(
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

        @Override
        protected void onKafkaWindow(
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
            state = StreamState.openInitial(state);

            assert initialAck <= initialSeq;

            if (!wasOpen)
            {
                if (!isSetCleanStart(delegate.sessionFlags))
                {
                    cancelWillSignal(authorization, traceId);
                }

                if (!delegate.isSubscriptionStateStored())
                {
                    cancelExpirySignal(authorization, traceId); // expiry cancellation

                    if (delegate.isSessionExpiring())
                    {
                        final MqttSessionSignalFW expirySignal =
                            expirySignal(delegate.clientId, delegate.sessionExpiryDelay(), MqttTime.UNKNOWN.value());
                        delegate.sessionPadding += expirySignal.sizeof();
                        sendExpirySignal(authorization, traceId, expirySignal); // expire later
                    }
                }
            }

            if (!delegate.isSessionReady())
            {
                int budget = initialMax - (int)(initialSeq - initialAck);
                long tempSessionPadding = Math.min(budget, delegate.sessionPadding);
                delegate.sessionPadding -= tempSessionPadding;
                long mqttAck = budget - tempSessionPadding;
                delegate.doMqttWindow(authorization, traceId, budgetId, mqttAck, capabilities);
            }

            delegate.onWillSignalAcknowledged(traceId, authorization, initialAck);
        }

        @Override
        protected void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            assert state == 0;

            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);

            state = StreamState.openingInitial(state);

            KafkaCapabilities capabilities = isSetWillFlag(delegate.sessionFlags) ?
                KafkaCapabilities.PRODUCE_ONLY : KafkaCapabilities.PRODUCE_AND_FETCH;
            kafka = newKafkaStream(super::onKafkaMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                    initialMax,
                traceId, authorization, affinity, delegate.sessionsTopic, delegate.clientId, capabilities);
        }

        private void doKafkaWindow(
            long traceId,
            long authorization,
            long budgetId,
            int capabilities,
            long replySeq,
            long replyAck,
            int replyMax)
        {

            state = StreamState.openReply(state);

            doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, replyPad, 0, capabilities);
        }

        private void cancelWillSignal(
            long authorization,
            long traceId)
        {
            String16FW willSignalKey = new String16FW.Builder()
                .wrap(sessionSignalKeyBuffer, 0, sessionSignalKeyBuffer.capacity())
                .set(delegate.clientId.asString() + WILL_SIGNAL_KEY_POSTFIX, UTF_8).build();
            Flyweight willSignalKafkaDataEx = kafkaDataExRW
                .wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m -> m.produce(mp -> mp
                    .deferred(0)
                    .timestamp(clock.millis())
                    .partition(p -> p.partitionId(-1).partitionOffset(-1))
                    .key(b -> b.length(willSignalKey.length())
                        .value(willSignalKey.value(), 0, willSignalKey.length()))
                    .hashKey(b -> b.length(delegate.clientId.length())
                        .value(delegate.clientId.value(), 0, delegate.clientId.length()))
                    .headersItem(h ->
                        h.nameLen(TYPE_HEADER_NAME_OCTETS.sizeof())
                            .name(TYPE_HEADER_NAME_OCTETS)
                            .valueLen(WILL_SIGNAL_NAME_OCTETS.sizeof())
                            .value(WILL_SIGNAL_NAME_OCTETS))))
                .build();

            doKafkaData(traceId, authorization, 0, 0, COMPLETE,
                null, willSignalKafkaDataEx);
        }
    }

    private final class KafkaFetchWillSignalStream extends KafkaSessionStream
    {
        private KafkaFetchWillSignalStream(
            long originId,
            long routedId,
            MqttSessionProxy delegate)
        {
            super(originId, routedId, delegate);
        }

        @Override
        protected void onKafkaDataImpl(
            DataFW data)
        {
            final OctetsFW extension = data.extension();
            final OctetsFW payload = data.payload();
            final ExtensionFW dataEx = extension.get(extensionRO::tryWrap);
            final KafkaDataExFW kafkaDataEx =
                dataEx != null && dataEx.typeId() == kafkaTypeId ? extension.get(kafkaDataExRO::tryWrap) : null;
            final KafkaMergedDataExFW kafkaMergedDataEx =
                kafkaDataEx != null && kafkaDataEx.kind() == KafkaDataExFW.KIND_MERGED ? kafkaDataEx.merged() : null;
            final KafkaKeyFW key = kafkaMergedDataEx != null ? kafkaMergedDataEx.fetch().key() : null;

            if (key != null && payload != null)
            {
                MqttSessionSignalFW sessionSignal =
                    mqttSessionSignalRO.wrap(payload.buffer(), payload.offset(), payload.limit());
                if (sessionSignal != null)
                {
                    delegate.lifetimeId = sessionSignal.will().lifetimeId().asString();
                }
            }
        }

        @Override
        protected void onKafkaFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final long traceId = flush.traceId();
            final long authorization = flush.authorization();
            final long reserved = flush.reserved();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            delegate.session.doKafkaEnd(traceId, authorization);

            delegate.doEstablishSession(traceId, authorization);
        }

        @Override
        protected void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            if (!StreamState.initialOpening(state))
            {
                state = StreamState.openingInitial(state);

                kafka = newKafkaStream(super::onKafkaMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                        initialMax,
                    traceId, authorization, affinity, delegate.sessionsTopic, delegate.clientId);
            }
        }
    }

    private interface GroupOffsetsResetDelegate
    {
        void onPartitionsFetched(
            long traceId,
            long authorization,
            String16FW topic,
            Array32FW<KafkaPartitionFW> partitions,
            KafkaMetaStream meta);

        void onPartitionsAborted(
            long traceId,
            long authorization);

        void onPartitionsReset(
            long traceId);

        void onGroupCoordinatorFound(
            KafkaFindCoordinatorStream findCoordinator,
            long traceId,
            long authorization,
            short error,
            int brokerId);

        void onGroupOffsetsDeleted(
            KafkaOffsetDeleteStream offsetDelete,
            long traceId,
            long authorization);
    }

    private final class KafkaMetaStream
    {
        private MessageConsumer kafka;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final GroupOffsetsResetDelegate delegate;
        private final String16FW topic;
        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private KafkaMetaStream(
            long originId,
            long routedId,
            GroupOffsetsResetDelegate delegate,
            String16FW topic,
            boolean retained)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.delegate = delegate;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.topic = topic;
        }

        private void onMetaMessage(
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

        private void onKafkaData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final int reserved = data.reserved();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;
            if (replySeq > replyAck + replyMax)
            {
                doKafkaReset(traceId);
                delegate.onPartitionsAborted(traceId, authorization);
            }

            final OctetsFW extension = data.extension();
            final KafkaDataExFW kafkaDataEx = extension.get(kafkaDataExRO::tryWrap);
            final KafkaMetaDataExFW kafkaMetaDataEx = kafkaDataEx.meta();
            final Array32FW<KafkaPartitionFW> partitions = kafkaMetaDataEx.partitions();

            if (!StreamState.initialClosed(state))
            {
                doKafkaEnd(traceId, authorization);
                delegate.onPartitionsFetched(traceId, authorization, topic, partitions, this);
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

            if (!StreamState.initialClosed(state))
            {
                delegate.onPartitionsAborted(end.traceId(), end.authorization());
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

            delegate.onPartitionsAborted(traceId, authorization);
        }

        private void onKafkaReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final long traceId = reset.traceId();

            assert acknowledge <= sequence;

            delegate.onPartitionsReset(traceId);
        }

        private void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            state = StreamState.openingInitial(state);

            kafka = newMetaStream(this::onMetaMessage, originId, routedId, initialId, initialSeq, initialAck,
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
            replyMax = bufferPool.slotCapacity();

            state = StreamState.openReply(state);

            doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, padding, replyPad, capabilities);
        }
    }

    private final class KafkaRetainedDescribeStream
    {
        private MessageConsumer kafka;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final MqttSessionProxy delegate;
        private final String16FW topic;
        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private KafkaRetainedDescribeStream(
            long originId,
            long routedId,
            MqttSessionProxy delegate)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.delegate = delegate;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.topic = delegate.retainedTopic;
        }

        private void onDescribeMessage(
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

        private void onKafkaData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final int reserved = data.reserved();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;
            if (replySeq > replyAck + replyMax)
            {
                doKafkaReset(traceId);
                delegate.doMqttAbort(traceId, authorization);
            }

            final OctetsFW extension = data.extension();
            final KafkaDataExFW kafkaDataEx = extension.get(kafkaDataExRO::tryWrap);
            final KafkaDescribeDataExFW kafkaDescribeDataEx = kafkaDataEx.describe();
            final KafkaConfigFW cleanupPolicyConfig =
                kafkaDescribeDataEx.configs().matchFirst(c -> c.equals(CONFIG_COMPACT_CLEANUP_POLICY));

            if (!StreamState.initialClosed(state))
            {
                delegate.onRetainedDescribed(traceId, authorization, cleanupPolicyConfig != null);
                doKafkaEnd(traceId, authorization);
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

            delegate.doMqttReset(traceId);
        }

        private void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            initialSeq = delegate.initialSeq;
            initialAck = delegate.initialAck;
            initialMax = delegate.initialMax;
            state = StreamState.openingInitial(state);

            kafka = newDescribeStream(this::onDescribeMessage, originId, routedId, initialId, initialSeq, initialAck,
                state,
                initialMax, traceId, authorization, affinity, topic);
        }

        private void doKafkaEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                initialSeq = delegate.initialSeq;
                initialAck = delegate.initialAck;
                initialMax = delegate.initialMax;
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
                initialSeq = delegate.initialSeq;
                initialAck = delegate.initialAck;
                initialMax = delegate.initialMax;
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

    private final class KafkaOffsetFetchStream
    {
        private MessageConsumer kafka;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final MqttSessionProxy delegate;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private KafkaOffsetFetchStream(
            long originId,
            long routedId,
            MqttSessionProxy delegate)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.delegate = delegate;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
        }

        private void onOffsetFetchMessage(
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
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onKafkaFlush(flush);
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

        private void onKafkaData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final int reserved = data.reserved();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;
            if (replySeq > replyAck + replyMax)
            {
                doKafkaReset(traceId);
                delegate.doMqttAbort(traceId, authorization);
            }

            final OctetsFW payload = data.payload();

            List<KafkaOffsetMetadata> entries = List.of();
            if (payload != null && payload.sizeof() > 0)
            {
                final MqttKafkaSessionOffsetsFW sessionOffsets =
                    sessionOffsetsRO.wrap(payload.buffer(), payload.offset(), payload.limit());
                final MqttKafkaPublishMetadata sessionMetadata = delegate.metadata;
                entries = sessionOffsetsHelper.decode(sessionOffsets,
                    sessionMetadata != null ? sessionMetadata.inflight : new MqttKafkaInflightPackets());
            }

            delegate.onOffsetFetched(traceId, authorization, entries, this);
        }

        private void onKafkaFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final long traceId = flush.traceId();
            final long authorization = flush.authorization();
            final long reserved = flush.reserved();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            delegate.onOffsetFetched(traceId, authorization, List.of(), this);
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

            delegate.doMqttReset(traceId);
            delegate.doMqttAbort(traceId, authorization);
        }

        private void onKafkaReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final long traceId = reset.traceId();

            assert acknowledge <= sequence;

            delegate.doMqttReset(traceId);
        }

        private void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            initialSeq = delegate.initialSeq;
            initialAck = delegate.initialAck;
            initialMax = delegate.initialMax;
            state = StreamState.openingInitial(state);

            kafka = newOffsetFetchStream(this::onOffsetFetchMessage, originId, routedId, initialId, initialSeq, initialAck,
                state,
                initialMax, traceId, authorization, affinity, delegate.sessionsTopic, delegate.clientIdOffsets);
        }

        private void doKafkaEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                initialSeq = delegate.initialSeq;
                initialAck = delegate.initialAck;
                initialMax = delegate.initialMax;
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
                initialSeq = delegate.initialSeq;
                initialAck = delegate.initialAck;
                initialMax = delegate.initialMax;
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
            replyMax = bufferPool.slotCapacity();

            state = StreamState.openReply(state);

            doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, padding, replyPad, capabilities);
        }
    }

    private abstract class KafkaApiRequestStream
    {
        final GroupOffsetsResetDelegate delegate;

        private MessageConsumer kafka;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final short api;
        private final short version;
        private final int requestLength;

        int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private long initialBud;
        private int initialPad;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private int encodeSlot = NO_SLOT;
        private int encodeSlotOffset;
        private int encodeSlotLimit;

        private int decodeSlot = NO_SLOT;
        private int decodeSlotOffset;
        private int responseLength = -1;

        private KafkaApiRequestStream(
            long originId,
            long routedId,
            GroupOffsetsResetDelegate delegate,
            short api,
            short version,
            int requestLength)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.delegate = delegate;
            this.api = api;
            this.version = version;
            this.requestLength = requestLength;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
        }

        abstract boolean generateRequest(
            MutableDirectBufferEx buffer);

        abstract void onKafkaResponse(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int limit);

        abstract void onKafkaFailure(
            long traceId,
            long authorization);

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
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onKafkaReset(reset);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onKafkaWindow(window);
                break;
            case ChallengeFW.TYPE_ID:
                final ChallengeFW challenge = challengeRO.wrap(buffer, index, index + length);
                onKafkaChallenge(challenge);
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

            final OctetsFW extension = begin.extension();
            final KafkaBeginExFW kafkaBeginEx = extension.get(kafkaBeginExRO::tryWrap);
            if (kafkaBeginEx != null && kafkaBeginEx.kind() == KafkaBeginExFW.KIND_API_RESPONSE)
            {
                responseLength = kafkaBeginEx.apiResponse().length();
            }

            doKafkaWindow(traceId, authorization, 0, 0, 0);
        }

        private void onKafkaData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final int reserved = data.reserved();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            final OctetsFW payload = data.payload();

            if (payload != null)
            {
                if (decodeSlot == NO_SLOT)
                {
                    decodeSlot = bufferPool.acquire(replyId);
                }

                if (decodeSlot == NO_SLOT)
                {
                    onKafkaFailure(traceId, authorization);
                }
                else
                {
                    final MutableDirectBufferEx slot = bufferPool.buffer(decodeSlot);
                    final int length = payload.sizeof();

                    if (decodeSlotOffset + length > slot.capacity())
                    {
                        cleanupDecodeSlot();
                        onKafkaFailure(traceId, authorization);
                    }
                    else
                    {
                        slot.putBytes(decodeSlotOffset, payload.buffer(), payload.offset(), length);
                        decodeSlotOffset += length;

                        if (decodeSlotOffset >= responseLength)
                        {
                            final int limit = decodeSlotOffset;
                            onKafkaResponse(traceId, authorization, slot, limit);
                            cleanupDecodeSlot();
                        }
                        else
                        {
                            replyAck = replySeq;
                            doKafkaWindow(traceId, authorization, 0, 0, 0);
                        }
                    }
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

            final boolean responded = StreamState.initialClosed(state);

            replySeq = sequence;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            if (!responded)
            {
                onKafkaFailure(traceId, authorization);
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

            final boolean responded = StreamState.initialClosed(state);

            replySeq = sequence;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            if (!responded)
            {
                onKafkaFailure(traceId, authorization);
            }
        }

        private void onKafkaReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final long traceId = reset.traceId();
            final long authorization = reset.authorization();

            assert acknowledge <= sequence;

            final boolean responded = StreamState.initialClosed(state);

            state = StreamState.closeInitial(state);

            if (!responded)
            {
                onKafkaFailure(traceId, authorization);
            }
        }

        private void onKafkaWindow(
            WindowFW window)
        {
            final long traceId = window.traceId();
            final long authorization = window.authorization();
            final long budgetId = window.budgetId();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final int padding = window.padding();
            final boolean wasOpen = StreamState.initialOpened(state);

            assert acknowledge <= window.sequence();

            initialAck = acknowledge;
            initialMax = maximum;
            initialBud = budgetId;
            initialPad = padding;
            state = StreamState.openInitial(state);

            assert initialAck <= initialSeq;

            if (!wasOpen)
            {
                doEncodeRequest(traceId, authorization);
            }

            doKafkaRequest(traceId, authorization);
        }

        private void onKafkaChallenge(
            ChallengeFW challenge)
        {
            final long traceId = challenge.traceId();
            final long authorization = challenge.authorization();

            final KafkaFlushExFW kafkaFlushEx = kafkaFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .apiFlush(f -> f.version(version))
                .build();

            doFlush(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, 0L, 0, kafkaFlushEx);
        }

        void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            state = StreamState.openingInitial(state);

            kafka = newApiRequestStream(this::onKafkaMessage, originId, routedId, initialId, initialSeq, initialAck,
                state, initialMax, traceId, authorization, affinity, requestLength, api, version);
        }

        private void doEncodeRequest(
            long traceId,
            long authorization)
        {
            encodeSlot = bufferPool.acquire(initialId);

            if (encodeSlot == NO_SLOT)
            {
                onKafkaFailure(traceId, authorization);
            }
            else if (generateRequest(bufferPool.buffer(encodeSlot)))
            {
                encodeSlotOffset = 0;
                encodeSlotLimit = requestLength;
            }
            else
            {
                cleanupEncodeSlot();
                onKafkaFailure(traceId, authorization);
            }
        }

        private void doKafkaRequest(
            long traceId,
            long authorization)
        {
            if (encodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx encodeBuffer = bufferPool.buffer(encodeSlot);
                final int length = encodeSlotLimit - encodeSlotOffset;
                final int available = initialMax - (int) (initialSeq - initialAck);
                final int reserved = Math.max(Math.min(length + initialPad, available), 0);

                if (reserved > initialPad)
                {
                    final int flushed = reserved - initialPad;
                    final int flags = (encodeSlotOffset == 0 ? INIT : 0) | (flushed == length ? FIN : 0);

                    doData(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, initialBud, flags, reserved, encodeBuffer, encodeSlotOffset, flushed,
                        EMPTY_OCTETS);
                    initialSeq += reserved;
                    encodeSlotOffset += flushed;

                    assert initialSeq <= initialAck + initialMax;

                    if (encodeSlotOffset == encodeSlotLimit)
                    {
                        cleanupEncodeSlot();
                    }
                }
            }
        }

        void doKafkaEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doEnd(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, authorization);
            }

            cleanupEncodeSlot();
            cleanupDecodeSlot();
        }

        void doKafkaAbort(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doAbort(kafka, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax, traceId, authorization);
            }

            cleanupEncodeSlot();
            cleanupDecodeSlot();
        }

        void doKafkaReset(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doReset(kafka, originId, routedId, replyId, replySeq, replyAck,
                    StreamState.closeReply(StreamState.abortingReply(state)), replyMax, traceId, EMPTY_OCTETS);
            }

            cleanupEncodeSlot();
            cleanupDecodeSlot();
        }

        private void doKafkaWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding,
            int capabilities)
        {
            replyMax = bufferPool.slotCapacity();

            state = StreamState.openReply(state);

            doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, padding, replyPad, capabilities);
        }

        private void cleanupEncodeSlot()
        {
            if (encodeSlot != NO_SLOT)
            {
                bufferPool.release(encodeSlot);
                encodeSlot = NO_SLOT;
                encodeSlotOffset = 0;
                encodeSlotLimit = 0;
            }
        }

        private void cleanupDecodeSlot()
        {
            if (decodeSlot != NO_SLOT)
            {
                bufferPool.release(decodeSlot);
                decodeSlot = NO_SLOT;
                decodeSlotOffset = 0;
            }
        }
    }

    private final class KafkaFindCoordinatorStream extends KafkaApiRequestStream
    {
        private final String groupId;

        private short error;
        private int brokerId;

        private KafkaFindCoordinatorStream(
            long originId,
            long routedId,
            GroupOffsetsResetDelegate delegate,
            String groupId)
        {
            super(originId, routedId, delegate, FIND_COORDINATOR_API_KEY, FIND_COORDINATOR_API_VERSION,
                KafkaFindCoordinatorRequest.sizeof(groupId, FIND_COORDINATOR_API_VERSION));
            this.groupId = groupId;
        }

        @Override
        boolean generateRequest(
            MutableDirectBufferEx buffer)
        {
            return findCoordinatorRequestGenerator.wrap(buffer, 0, buffer.capacity()).generate(groupId);
        }

        @Override
        void onKafkaResponse(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int limit)
        {
            final KafkaFindCoordinatorResponse response = findCoordinatorResponseRO.wrap(buffer, 0, limit);

            delegate.onGroupCoordinatorFound(this, traceId, authorization, response.error(), response.nodeId());
        }

        @Override
        void onKafkaFailure(
            long traceId,
            long authorization)
        {
            delegate.onGroupCoordinatorFound(this, traceId, authorization, KAFKA_API_ERROR_UNKNOWN, KAFKA_BROKER_UNKNOWN);
        }
    }

    private final class KafkaOffsetDeleteStream extends KafkaApiRequestStream
    {
        private final KafkaOffsetDeleteRequest.Source source;

        private KafkaOffsetDeleteStream(
            long originId,
            long routedId,
            GroupOffsetsResetDelegate delegate,
            KafkaOffsetDeleteRequest.Source source)
        {
            super(originId, routedId, delegate, OFFSET_DELETE_API_KEY, OFFSET_DELETE_API_VERSION,
                KafkaOffsetDeleteRequest.sizeof(source, OFFSET_DELETE_API_VERSION));
            this.source = source;
        }

        @Override
        boolean generateRequest(
            MutableDirectBufferEx buffer)
        {
            return offsetDeleteRequestGenerator.wrap(buffer, 0, buffer.capacity()).generate(source);
        }

        @Override
        void onKafkaResponse(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int limit)
        {
            delegate.onGroupOffsetsDeleted(this, traceId, authorization);
        }

        @Override
        void onKafkaFailure(
            long traceId,
            long authorization)
        {
            delegate.onGroupOffsetsDeleted(this, traceId, authorization);
        }
    }

    private static Set<String16FW> resolveMessagesTopics(
        MqttKafkaBindingConfig binding)
    {
        final Set<String16FW> messagesTopics =
            binding.routes.stream()
                .filter(r -> !r.with.containsParams())
                .map(r -> r.with.resolveMessages())
                .collect(Collectors.toSet());
        messagesTopics.add(binding.messagesTopic());

        return messagesTopics;
    }

    private KafkaGroupOffsetsReset newGroupOffsetsReset(
        long originId,
        long routedId,
        String16FW clientId,
        Set<String16FW> messagesTopics,
        String16FW retainedTopic)
    {
        final String groupId = groupIdPrefix + "-" + clientId.asString();
        final KafkaGroupOffsetsReset reset =
            new KafkaGroupOffsetsReset(originId, routedId, clientId, groupId, messagesTopics, retainedTopic);

        groupOffsetsResets.put(clientId, reset);

        return reset;
    }

    private final class KafkaGroupOffsetsReset implements GroupOffsetsResetDelegate
    {
        private final long originId;
        private final long routedId;
        private final String16FW clientId;
        private final String groupId;
        private final Set<String16FW> messagesTopics;
        private final String16FW retainedTopic;
        private final List<KafkaMetaStream> metas;
        private final List<KafkaTopicPartitions> fetchedPartitions;
        private final List<MqttSessionProxy> awaiting;

        private KafkaFindCoordinatorStream findCoordinator;
        private KafkaOffsetDeleteStream offsetDelete;

        private KafkaGroupOffsetsReset(
            long originId,
            long routedId,
            String16FW clientId,
            String groupId,
            Set<String16FW> messagesTopics,
            String16FW retainedTopic)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.clientId = clientId;
            this.groupId = groupId;
            this.messagesTopics = messagesTopics;
            this.retainedTopic = retainedTopic;
            this.metas = new ArrayList<>();
            this.fetchedPartitions = new ArrayList<>();
            this.awaiting = new ArrayList<>();
        }

        private void doOpenMetas(
            long traceId,
            long authorization)
        {
            messagesTopics.forEach(t ->
            {
                final KafkaMetaStream meta = new KafkaMetaStream(originId, routedId, this, t, false);
                metas.add(meta);
                meta.doKafkaBegin(traceId, authorization, 0);
            });

            final KafkaMetaStream retainedMeta = new KafkaMetaStream(originId, routedId, this, retainedTopic, true);
            metas.add(retainedMeta);
            retainedMeta.doKafkaBegin(traceId, authorization, 0);

            findCoordinator = new KafkaFindCoordinatorStream(originId, routedId, this, groupId);
            findCoordinator.doKafkaBegin(traceId, authorization, 0);
        }

        @Override
        public void onPartitionsFetched(
            long traceId,
            long authorization,
            String16FW topic,
            Array32FW<KafkaPartitionFW> partitions,
            KafkaMetaStream meta)
        {
            fetchedPartitions.add(topicPartitions(topic.asString(), partitions));

            doAdvance(traceId, authorization);
        }

        @Override
        public void onPartitionsAborted(
            long traceId,
            long authorization)
        {
            cleanup(traceId, authorization);
        }

        @Override
        public void onPartitionsReset(
            long traceId)
        {
            cleanup(traceId, 0L);
        }

        @Override
        public void onGroupCoordinatorFound(
            KafkaFindCoordinatorStream kafkaFindCoordinatorStream,
            long traceId,
            long authorization,
            short error,
            int brokerId)
        {
            if (findCoordinator == kafkaFindCoordinatorStream)
            {
                kafkaFindCoordinatorStream.error = error;
                kafkaFindCoordinatorStream.brokerId = brokerId;
                kafkaFindCoordinatorStream.doKafkaEnd(traceId, authorization);

                doAdvance(traceId, authorization);
            }
        }

        @Override
        public void onGroupOffsetsDeleted(
            KafkaOffsetDeleteStream kafkaOffsetDeleteStream,
            long traceId,
            long authorization)
        {
            if (offsetDelete == kafkaOffsetDeleteStream)
            {
                kafkaOffsetDeleteStream.doKafkaEnd(traceId, authorization);

                complete(traceId, authorization);
            }
        }

        private void doAdvance(
            long traceId,
            long authorization)
        {
            if (findCoordinator != null && offsetDelete == null &&
                StreamState.initialClosed(findCoordinator.state) && isMetasDone())
            {
                if (findCoordinator.error == 0)
                {
                    offsetDelete = new KafkaOffsetDeleteStream(originId, routedId, this,
                        new MqttKafkaOffsetDeleteSource(groupId, fetchedPartitions));
                    offsetDelete.doKafkaBegin(traceId, authorization, findCoordinator.brokerId);
                }
                else
                {
                    complete(traceId, authorization);
                }
            }
        }

        private boolean isMetasDone()
        {
            boolean done = !metas.isEmpty();

            for (int index = 0; done && index < metas.size(); index++)
            {
                done = StreamState.initialClosed(metas.get(index).state);
            }

            return done;
        }

        private void cleanup(
            long traceId,
            long authorization)
        {
            metas.forEach(m -> m.doKafkaAbort(traceId, authorization));
            metas.clear();
            if (findCoordinator != null)
            {
                findCoordinator.doKafkaAbort(traceId, authorization);
                findCoordinator = null;
            }
            if (offsetDelete != null)
            {
                offsetDelete.doKafkaAbort(traceId, authorization);
                offsetDelete = null;
            }

            complete(traceId, authorization);
        }

        private void complete(
            long traceId,
            long authorization)
        {
            if (groupOffsetsResets.get(clientId) == this)
            {
                groupOffsetsResets.remove(clientId);
                awaiting.forEach(s -> s.onGroupOffsetsReset(traceId, authorization));
                awaiting.clear();
            }
        }
    }

    private final class KafkaInitProducerStream
    {
        private MessageConsumer kafka;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final MqttSessionProxy delegate;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private KafkaInitProducerStream(
            long originId,
            long routedId,
            MqttSessionProxy delegate)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.delegate = delegate;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
        }

        private void onInitProducerMessage(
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
            final long affinity = begin.affinity();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge >= replyAck;

            replySeq = sequence;
            replyAck = acknowledge;
            replyMax = maximum;
            state = StreamState.openingReply(state);

            assert replyAck <= replySeq;

            final OctetsFW extension = begin.extension();

            final KafkaBeginExFW kafkaBeginEx = extension.get(kafkaBeginExRO::tryWrap);

            assert kafkaBeginEx.kind() == KafkaBeginExFW.KIND_INIT_PRODUCER_ID;
            final KafkaInitProducerIdBeginExFW kafkaInitProducerIdBeginEx = kafkaBeginEx.initProducerId();

            long producerId = kafkaInitProducerIdBeginEx.producerId();
            short producerEpoch = kafkaInitProducerIdBeginEx.producerEpoch();

            doKafkaWindow(traceId, authorization, 0, 0, 0);
            doKafkaEnd(traceId, authorization);

            delegate.onProducerInit(traceId, authorization, producerId, producerEpoch);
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

            delegate.doMqttReset(traceId);
        }

        private void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            initialSeq = delegate.initialSeq;
            initialAck = delegate.initialAck;
            initialMax = delegate.initialMax;
            state = StreamState.openingInitial(state);

            kafka = newInitProducerStream(this::onInitProducerMessage, originId, routedId, initialId, initialSeq, initialAck,
                state,
                initialMax, traceId, authorization, affinity);
        }

        private void doKafkaEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                initialSeq = delegate.initialSeq;
                initialAck = delegate.initialAck;
                initialMax = delegate.initialMax;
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
                initialSeq = delegate.initialSeq;
                initialAck = delegate.initialAck;
                initialMax = delegate.initialMax;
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
        private final MqttSessionProxy delegate;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private long initialBud;
        private int initialPad;
        private long seedLimit;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private KafkaOffsetCommitStream(
            long originId,
            long routedId,
            MqttSessionProxy delegate)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.delegate = delegate;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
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
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onKafkaWindow(window);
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

            delegate.doMqttReset(traceId);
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
            assert acknowledge >= delegate.initialAck;
            assert maximum >= delegate.initialMax;

            initialAck = acknowledge;
            initialMax = maximum;
            initialPad = padding;
            state = StreamState.openInitial(state);

            assert initialAck <= initialSeq;

            initialBud = budgetId;

            if (!wasOpen)
            {
                delegate.onOffsetCommitOpened(traceId, authorization);
            }
            else
            {
                delegate.onOffsetCommitAck(traceId, authorization);
            }
        }

        private boolean hasBudget(
            int length)
        {
            return length + initialPad <= initialMax - (initialSeq - initialAck);
        }

        private void doKafkaData(
            long traceId,
            long authorization,
            long budgetId,
            int flags,
            Flyweight payload,
            Flyweight extension)
        {
            final DirectBufferEx buffer = payload.buffer();
            final int offset = payload.offset();
            final int limit = payload.limit();
            final int length = limit - offset;
            final int reserved = length + initialPad;

            doData(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, budgetId, flags, reserved, buffer, offset, length, extension);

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

        private void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            initialSeq = delegate.initialSeq;
            initialAck = delegate.initialAck;
            initialMax = delegate.initialMax;
            state = StreamState.openingInitial(state);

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
                initialSeq = delegate.initialSeq;
                initialAck = delegate.initialAck;
                initialMax = delegate.initialMax;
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
                initialSeq = delegate.initialSeq;
                initialAck = delegate.initialAck;
                initialMax = delegate.initialMax;
                state = StreamState.closeInitial(state);

                doAbort(kafka, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax, traceId, authorization);
            }
        }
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
        String16FW sessionsTopicName,
        String16FW clientId,
        KafkaCapabilities capabilities)
    {
        final KafkaBeginExFW kafkaBeginEx =
            kafkaBeginExRW.wrap(writeBuffer, BeginFW.FIELD_OFFSET_EXTENSION, writeBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m ->
                {
                    m.capabilities(c -> c.set(capabilities));
                    m.topic(sessionsTopicName);
                    if (clientId != null)
                    {
                        m.partitionsItem(p ->
                            p.partitionId(KafkaOffsetType.HISTORICAL.value())
                                .partitionOffset(KafkaOffsetType.HISTORICAL.value()));
                        m.filtersItem(f -> f.conditionsItem(ci ->
                            ci.key(kb -> kb.length(clientId.length())
                            .value(clientId.value(), 0, clientId.length()))));
                    }
                    m.ackMode(b -> b.set(KAFKA_SESSION_STATE_ACK_MODE));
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
        String16FW clientId)
    {
        String16FW key = new String16FW(clientId.asString() + WILL_SIGNAL_KEY_POSTFIX);
        final KafkaBeginExFW kafkaBeginEx =
            kafkaBeginExRW.wrap(writeBuffer, BeginFW.FIELD_OFFSET_EXTENSION, writeBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m ->
                    m.capabilities(c -> c.set(KafkaCapabilities.PRODUCE_AND_FETCH))
                        .topic(topic)
                        .partitionsItem(p ->
                            p.partitionId(KafkaOffsetType.HISTORICAL.value())
                                .partitionOffset(KafkaOffsetType.HISTORICAL.value()))
                        .filtersItem(f ->
                            f.conditionsItem(c ->
                                c.key(k -> k.length(key.length())
                                    .value(key.value(), 0, key.length()))))
                        .evaluation(b -> b.set(KafkaEvaluation.EAGER)))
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
        String16FW lifetimeId,
        String16FW topic)
    {
        String16FW key = new String16FW(clientId.asString() + WILL_KEY_POSTFIX + lifetimeId.asString());
        final KafkaBeginExFW kafkaBeginEx =
            kafkaBeginExRW.wrap(writeBuffer, BeginFW.FIELD_OFFSET_EXTENSION, writeBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m ->
                    m.capabilities(c -> c.set(KafkaCapabilities.FETCH_ONLY))
                        .topic(topic)
                        .partitionsItem(p ->
                            p.partitionId(KafkaOffsetType.HISTORICAL.value())
                                .partitionOffset(KafkaOffsetType.HISTORICAL.value()))
                        .filtersItem(f ->
                            f.conditionsItem(c ->
                                c.key(k -> k.length(key.length())
                                    .value(key.value(), 0, key.length()))))
                        .evaluation(b -> b.set(KafkaEvaluation.EAGER)))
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


    private MessageConsumer newSignalStream(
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
        String16FW sessionsTopicName)
    {
        final KafkaBeginExFW kafkaBeginEx =
            kafkaBeginExRW.wrap(writeBuffer, BeginFW.FIELD_OFFSET_EXTENSION, writeBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m ->
                    m.capabilities(c -> c.set(KafkaCapabilities.PRODUCE_AND_FETCH))
                        .topic(sessionsTopicName)
                        .filtersItem(f ->
                            f.conditionsItem(c -> c.header(h ->
                                h.nameLen(TYPE_HEADER_NAME_OCTETS.sizeof())
                                    .name(TYPE_HEADER_NAME_OCTETS)
                                    .valueLen(WILL_SIGNAL_NAME_OCTETS.sizeof())
                                    .value(WILL_SIGNAL_NAME_OCTETS))))
                        .filtersItem(f ->
                            f.conditionsItem(c -> c.header(h ->
                                h.nameLen(TYPE_HEADER_NAME_OCTETS.sizeof())
                                    .name(TYPE_HEADER_NAME_OCTETS)
                                    .valueLen(EXPIRY_SIGNAL_NAME_OCTETS.sizeof())
                                    .value(EXPIRY_SIGNAL_NAME_OCTETS))))
                        .ackMode(b -> b.set(KAFKA_SIGNAL_ACK_MODE)))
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

    private MessageConsumer newMetaStream(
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
                .meta(m -> m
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

    private MessageConsumer newDescribeStream(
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
                .describe(d -> d
                    .topic(topic)
                    .configsItem(c -> c.set(CONFIG_NAME_CLEANUP_POLICY)))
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

    private MessageConsumer newOffsetFetchStream(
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
        String16FW key)
    {
        final KafkaBeginExFW kafkaBeginEx =
            kafkaBeginExRW.wrap(writeBuffer, BeginFW.FIELD_OFFSET_EXTENSION, writeBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m ->
                    m.capabilities(c -> c.set(KafkaCapabilities.FETCH_ONLY))
                        .topic(topic)
                        .partitionsItem(p ->
                            p.partitionId(KafkaOffsetType.HISTORICAL.value())
                                .partitionOffset(KafkaOffsetType.HISTORICAL.value()))
                        .filtersItem(f ->
                            f.conditionsItem(c ->
                                c.key(k -> k.length(key.length())
                                    .value(key.value(), 0, key.length()))))
                        .evaluation(b -> b.set(KafkaEvaluation.EAGER)))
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

    private MessageConsumer newApiRequestStream(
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
        int length,
        short api,
        short version)
    {
        final KafkaBeginExFW kafkaBeginEx =
            kafkaBeginExRW.wrap(writeBuffer, BeginFW.FIELD_OFFSET_EXTENSION, writeBuffer.capacity())
                .typeId(kafkaTypeId)
                .apiRequest(a -> a
                    .length(length)
                    .api(api)
                    .version(version)
                    .clientId(KAFKA_API_CLIENT_ID))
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

    private MessageConsumer newInitProducerStream(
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
        long affinity)
    {
        final KafkaBeginExFW kafkaBeginEx =
            kafkaBeginExRW.wrap(writeBuffer, BeginFW.FIELD_OFFSET_EXTENSION, writeBuffer.capacity())
                .typeId(kafkaTypeId)
                .initProducerId(p -> p
                    .producerId(0)
                    .producerEpoch((short) 0))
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
                .merged(m ->
                    m.capabilities(c -> c.set(KafkaCapabilities.PRODUCE_ONLY))
                        .topic(topic)
                        .ackMode(b -> b.set(KAFKA_OFFSET_COMMIT_ACK_MODE)))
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

    private MqttSessionSignalFW willSignal(
        String16FW clientId,
        long delay,
        long deliverAt,
        String lifetimeId,
        String willId)
    {
        final MqttSessionSignalFW.Builder signalRW =
            mqttSessionSignalRW.wrap(sessionSignalBuffer, 0, sessionSignalBuffer.capacity());

        return (delay <= Integer.MAX_VALUE
            ? signalRW.will(w -> w
                .instanceId(instanceId.instanceId())
                .clientId(clientId)
                .delay((int) delay)
                .deliverAt(deliverAt)
                .lifetimeId(lifetimeId)
                .willId(willId))
            : signalRW.willLong(w -> w
                .instanceId(instanceId.instanceId())
                .clientId(clientId)
                .delay(delay)
                .deliverAt(deliverAt)
                .lifetimeId(lifetimeId)
                .willId(willId)))
            .build();
    }

    private MqttSessionSignalFW expirySignal(
        String16FW clientId,
        long delay,
        long expireAt)
    {
        final MqttSessionSignalFW.Builder signalRW =
            mqttSessionSignalRW.wrap(sessionSignalBuffer, 0, sessionSignalBuffer.capacity());

        return (delay <= Integer.MAX_VALUE
            ? signalRW.expiry(w -> w
                .instanceId(instanceId.instanceId())
                .clientId(clientId)
                .delay((int) delay)
                .expireAt(expireAt))
            : signalRW.expiryLong(w -> w
                .instanceId(instanceId.instanceId())
                .clientId(clientId)
                .delay(delay)
                .expireAt(expireAt)))
            .build();
    }
}
