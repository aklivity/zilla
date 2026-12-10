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

import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttReasonCodes.BAD_AUTHENTICATION_METHOD;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttReasonCodes.GRANTED_QOS_2;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttReasonCodes.MALFORMED_PACKET;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttReasonCodes.NORMAL_DISCONNECT;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttReasonCodes.PACKET_IDENTIFIER_NOT_FOUND;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttReasonCodes.PACKET_TOO_LARGE;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttReasonCodes.PAYLOAD_FORMAT_INVALID;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttReasonCodes.PROTOCOL_ERROR;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttReasonCodes.QOS_NOT_SUPPORTED;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttReasonCodes.RETAIN_NOT_SUPPORTED;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttReasonCodes.SUCCESS;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttReasonCodes.TOPIC_ALIAS_INVALID;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttReasonCodes.isError;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttPublishFlags.RETAIN;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttSubscribeFlags.NO_LOCAL;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttSubscribeFlags.RETAIN_AS_PUBLISHED;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttSubscribeFlags.SEND_RETAINED;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.ProxyAddressProtocol.STREAM;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_ASSIGNED_CLIENT_ID;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_AUTHENTICATION_DATA;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_AUTHENTICATION_METHOD;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_CONTENT_TYPE;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_CORRELATION_DATA;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_EXPIRY_INTERVAL;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_MAXIMUM_PACKET_SIZE;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_MAXIMUM_QO_S;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_PAYLOAD_FORMAT;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_REASON_STRING;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_RECEIVE_MAXIMUM;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_RESPONSE_TOPIC;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_RETAIN_AVAILABLE;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_SERVER_KEEP_ALIVE;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_SERVER_REFERENCE;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_SESSION_EXPIRY;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_SHARED_SUBSCRIPTION_AVAILABLE;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_SUBSCRIPTION_ID;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_SUBSCRIPTION_IDS_AVAILABLE;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_TOPIC_ALIAS;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_TOPIC_ALIAS_MAXIMUM;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_USER_PROPERTY;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW.KIND_WILDCARD_SUBSCRIPTION_AVAILABLE;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.DataFW.FIELD_OFFSET_PAYLOAD;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttPublishDataExFW.Builder.DEFAULT_EXPIRY_INTERVAL;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttPublishDataExFW.Builder.DEFAULT_FORMAT;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttServerCapabilities.SHARED_SUBSCRIPTIONS;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttServerCapabilities.SUBSCRIPTION_IDS;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttServerCapabilities.WILDCARD;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.concurrent.Signaler.NO_CANCEL_ID;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasInit;
import static java.nio.ByteOrder.BIG_ENDIAN;
import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.LongUnaryOperator;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.agrona.collections.Int2IntHashMap;
import org.agrona.collections.Int2ObjectHashMap;
import org.agrona.collections.Long2ObjectHashMap;
import org.agrona.collections.Object2ObjectHashMap;
import org.agrona.collections.ObjectHashSet;

import io.aklivity.zilla.config.binding.mqtt.MqttPatternConfig.MqttConnectProperty;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.binding.mqtt.internal.MqttBinding;
import io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration;
import io.aklivity.zilla.runtime.binding.mqtt.internal.MqttValidator;
import io.aklivity.zilla.runtime.binding.mqtt.internal.config.MqttBindingConfig;
import io.aklivity.zilla.runtime.binding.mqtt.internal.config.MqttRouteConfig;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.Array32FW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttBinaryFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttPayloadFormat;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttPayloadFormatFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttQoS;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttSessionFlags;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttSessionStateFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttTopicFilterFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttTopicFilterV1FW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttTopicFilterV2FW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttWillMessageFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.Varint32FW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.Varuint32FW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.BinaryFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttAckHeaderFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttAckV5FW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttConnackV5FW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttConnectFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttConnectV5FW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttDisconnectV5FW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPacketHeaderFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPacketType;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPingReqFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPingRespFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertiesFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPropertyFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPublishQosV5FW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttPublishV5FW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttSubackPayloadFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttSubackV5FW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttSubscribePayloadFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttSubscribeV5FW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttUnsubackPayloadFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttUnsubackV5FW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttUnsubscribePayloadFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttUnsubscribeV5FW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttUserPropertyFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.codec.MqttWillV5FW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.ExtensionFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttEndExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttFlushExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttOffsetStateFlags;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttPublishBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttPublishDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttResetExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttServerCapabilities;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttSessionBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttSessionDataExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttSubscribeBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.MqttSubscribeFlushExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.ProxyBeginExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.SignalFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.budget.BudgetCredit;
import io.aklivity.zilla.runtime.engine.budget.BudgetDebit;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;

public final class MqttClientFactory implements MqttStreamFactory
{
    private static final OctetsFW EMPTY_OCTETS = new OctetsFW().wrap(new UnsafeBufferEx(new byte[0]), 0, 0);

    private static final String16FW MQTT_PROTOCOL_NAME = new String16FW("MQTT", BIG_ENDIAN);
    private static final int MQTT_PROTOCOL_VERSION = 5;
    private static final long NO_DISCONNECT_SESSION_EXPIRY = -1L;
    private static final int SUBSCRIBE_QOS_MAX = 2;
    private static final int TYPE_OFFSET = 0;
    private static final int CONNACK_FIXED_HEADER = 0b0010_0000;
    private static final int SUBACK_FIXED_HEADER = 0b1001_0000;
    private static final int UNSUBACK_FIXED_HEADER = 0b1011_0000;
    private static final int DISCONNECT_FIXED_HEADER = 0b1110_0000;

    private static final int NO_FLAGS = 0b0000_0000;
    private static final int NO_REASON_CODE = -1;
    private static final int FAILURE_REASON_CODE_MIN = 0x80;
    private static final int RETAIN_MASK = 0b0000_0001;
    private static final int PUBLISH_QOS1_MASK = 0b0000_0010;
    private static final int PUBLISH_QOS2_MASK = 0b0000_0100;
    private static final int NO_LOCAL_FLAG_MASK = 0b0000_0100;
    private static final int RETAIN_AS_PUBLISHED_MASK = 0b0000_1000;
    private static final int RETAIN_HANDLING_MASK = 0b0011_0000;

    private static final int USERNAME_MASK = 0b1000_0000;
    private static final int PASSWORD_MASK = 0b0100_0000;

    private static final int WILL_FLAG_MASK = 0b0000_0100;
    private static final int WILL_QOS_MASK = 0b0001_1000;
    private static final int WILL_RETAIN_MASK = 0b0010_0000;

    private static final int CONNACK_SESSION_PRESENT_MASK = 0b0000_0001;
    private static final int CONNACK_RESERVED_FLAGS_MASK = 0b1111_1110;

    private static final int CONNACK_SESSION_EXPIRY_MASK = 0b0000_0000_0001;
    private static final int CONNACK_MAXIMUM_QOS_MASK = 0b0000_0000_0010;
    private static final int CONNACK_RETAIN_AVAILABLE_MASK = 0b0000_0000_0100;
    private static final int CONNACK_MAXIMUM_PACKET_SIZE_MASK = 0b0000_0000_1000;
    private static final int CONNACK_ASSIGNED_CLIENT_IDENTIFIER_MASK = 0b0000_0001_0000;
    private static final int CONNACK_WILDCARD_SUBSCRIPTION_AVAILABLE_MASK = 0b0000_0010_0000;
    private static final int CONNACK_SUBSCRIPTION_IDENTIFIERS_MASK = 0b0000_0100_0000;
    private static final int CONNACK_SHARED_SUBSCRIPTION_AVAILABLE_MASK = 0b0000_1000_0000;
    private static final int CONNACK_KEEP_ALIVE_MASK = 0b0001_0000_0000;
    private static final int CONNACK_TOPIC_ALIAS_MAXIMUM_MASK = 0b0010_0000_0000;
    private static final int CONNACK_RECEIVE_MAXIMUM_MASK = 0b0100_0000_0000;

    private static final int DISCONNECT_REASON_STRING_MASK = 0b0100_0000_0000;
    private static final int DISCONNECT_SERVER_REFERENCE_MASK = 0b1000_0000_0000;

    private static final int SHARED_SUBSCRIPTION_AVAILABLE_MASK = 1 << SHARED_SUBSCRIPTIONS.value();
    private static final int WILDCARD_AVAILABLE_MASK = 1 << WILDCARD.value();
    private static final int SUBSCRIPTION_IDS_AVAILABLE_MASK = 1 << SUBSCRIPTION_IDS.value();
    private static final int RETAIN_AVAILABLE_MASK = 1 << RETAIN.value();

    private static final int RETAIN_FLAG = 1 << RETAIN.ordinal();
    private static final int SEND_RETAINED_FLAG = 1 << SEND_RETAINED.ordinal();
    private static final int RETAIN_AS_PUBLISHED_FLAG = 1 << RETAIN_AS_PUBLISHED.ordinal();
    private static final int NO_LOCAL_FLAG = 1 << NO_LOCAL.ordinal();
    private static final int DO_NOT_SEND_RETAINED_MASK = 0b0010_0000;

    private static final int PUBLISH_TYPE = 0x03;
    private static final int PUBACK_FIXED_HEADER = 0b0100_0000;
    private static final int PUBREC_FIXED_HEADER = 0b0101_0000;
    private static final int PUBREL_FIXED_HEADER = 0b0110_0010;
    private static final int PUBCOMP_FIXED_HEADER = 0b0111_0000;
    private static final int SUBSCRIBE_QOS_MASK = 0b0000_0011;
    private static final int QOS2_INCOMPLETE_OFFSET_STATE = MqttOffsetStateFlags.INCOMPLETE.value();
    private static final int QOS2_COMPLETE_OFFSET_STATE = MqttOffsetStateFlags.COMPLETE.value();

    private static final int PUBLISH_EXPIRED_SIGNAL = 1;
    private static final int KEEP_ALIVE_TIMEOUT_SIGNAL = 2;
    private static final int CONNACK_TIMEOUT_SIGNAL = 3;
    private static final int PINGRESP_TIMEOUT_SIGNAL = 4;

    private static final int PUBLISH_FRAMING = 255;
    private static final int KEEP_ALIVE = 60000;

    private static final String16FW NULL_STRING = new String16FW((String) null);

    private final BeginFW beginRO = new BeginFW();
    private final FlushFW flushRO = new FlushFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final WindowFW windowRO = new WindowFW();
    private final ResetFW resetRO = new ResetFW();
    private final SignalFW signalRO = new SignalFW();

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();

    private final ExtensionFW extensionRO = new ExtensionFW();
    private final MqttDataExFW mqttPublishDataExRO = new MqttDataExFW();
    private final MqttBeginExFW mqttBeginExRO = new MqttBeginExFW();
    private final MqttEndExFW mqttEndExRO = new MqttEndExFW();
    private final MqttDataExFW mqttDataExRO = new MqttDataExFW();
    private final MqttFlushExFW mqttFlushExRO = new MqttFlushExFW();
    private final MqttFlushExFW.Builder mqttFlushExRW = new MqttFlushExFW.Builder();

    private final MqttBeginExFW.Builder mqttSessionBeginExRW = new MqttBeginExFW.Builder();
    private final MqttDataExFW.Builder mqttPublishDataExRW = new MqttDataExFW.Builder();
    private final MqttSessionStateFW mqttSessionStateRO = new MqttSessionStateFW();
    private final MqttSessionStateFW.Builder mqttSessionStateRW = new MqttSessionStateFW.Builder();
    private final MqttResetExFW.Builder mqttResetExRW = new MqttResetExFW.Builder();
    private final MqttWillV5FW.Builder willMessageRW = new MqttWillV5FW.Builder();
    private final MqttPacketHeaderFW mqttPacketHeaderRO = new MqttPacketHeaderFW();
    private final MqttConnackV5FW mqttConnackV5RO = new MqttConnackV5FW();
    private final MqttSubackV5FW mqttSubackV5RO = new MqttSubackV5FW();
    private final MqttUnsubackV5FW mqttUnsubackV5RO = new MqttUnsubackV5FW();
    private final MqttWillMessageFW mqttWillMessageRO = new MqttWillMessageFW();
    private final MqttPublishV5FW mqttPublishV5RO = new MqttPublishV5FW();
    private final MqttPublishQosV5FW mqttPublishQosV5RO = new MqttPublishQosV5FW();
    private final MqttAckHeaderFW mqttAckHeaderRO = new MqttAckHeaderFW();
    private final OctetsFW payloadRO = new OctetsFW();
    private final MqttSubackPayloadFW mqttSubackPayloadRO = new MqttSubackPayloadFW();
    private final MqttUnsubackPayloadFW mqttUnsubackPayloadRO = new MqttUnsubackPayloadFW();
    private final MqttSubscribePayloadFW.Builder mqttSubscribePayloadRW = new MqttSubscribePayloadFW.Builder();
    private final MqttUnsubscribePayloadFW.Builder mqttUnsubscribePayloadRW = new MqttUnsubscribePayloadFW.Builder();
    private final MqttPingRespFW mqttPingRespRO = new MqttPingRespFW();
    private final MqttDisconnectV5FW mqttDisconnectV5RO = new MqttDisconnectV5FW();

    private final OctetsFW octetsRO = new OctetsFW();
    private final OctetsFW.Builder octetsRW = new OctetsFW.Builder();

    private final MqttPropertyFW mqttPropertyRO = new MqttPropertyFW();
    private final MqttPropertyFW.Builder mqttPropertyRW = new MqttPropertyFW.Builder();
    private final MqttPropertyFW.Builder mqttWillPropertyRW = new MqttPropertyFW.Builder();

    private final String16FW contentTypeRO = new String16FW(BIG_ENDIAN);
    private final String16FW responseTopicRO = new String16FW(BIG_ENDIAN);

    private final MqttPublishHeader mqttPublishHeaderRO = new MqttPublishHeader();

    private final MqttConnectV5FW.Builder mqttConnectV5RW = new MqttConnectV5FW.Builder();
    private final MqttConnectFW.Builder mqttConnectRW = new MqttConnectFW.Builder();
    private final MqttSubscribeV5FW.Builder mqttSubscribeV5RW = new MqttSubscribeV5FW.Builder();
    private final MqttUnsubscribeV5FW.Builder mqttUnsubscribeV5RW = new MqttUnsubscribeV5FW.Builder();
    private final MqttPublishV5FW.Builder mqttPublishV5RW = new MqttPublishV5FW.Builder();
    private final MqttPublishQosV5FW.Builder mqttPublishQosV5RW = new MqttPublishQosV5FW.Builder();
    private final MqttAckV5FW.Builder mqttAckV5RW = new MqttAckV5FW.Builder();
    private final MqttPingReqFW.Builder mqttPingReqRW = new MqttPingReqFW.Builder();
    private final MqttDisconnectV5FW.Builder mqttDisconnectV5RW = new MqttDisconnectV5FW.Builder();
    private final Array32FW.Builder<MqttUserPropertyFW.Builder, MqttUserPropertyFW> userPropertiesRW =
        new Array32FW.Builder<>(new MqttUserPropertyFW.Builder(), new MqttUserPropertyFW());
    private final Array32FW.Builder<Varuint32FW.Builder, Varuint32FW> subscriptionIdsRW =
        new Array32FW.Builder<>(new Varuint32FW.Builder(), new Varuint32FW());
    private final Array32FW.Builder<Varint32FW.Builder, Varint32FW> filterIdsRW =
        new Array32FW.Builder<>(new Varint32FW.Builder(), new Varint32FW());
    private final BinaryFW.Builder passwordRW = new BinaryFW.Builder();

    private final MqttClientDecoder decodeInitialType = this::decodeInitialType;
    private final MqttClientDecoder decodePacketType = this::decodePacketType;
    private final MqttClientDecoder decodeConnack = this::decodeConnack;
    private final MqttClientDecoder decodeSuback = this::decodeSuback;
    private final MqttClientDecoder decodeUnsuback = this::decodeUnsuback;
    private final MqttClientDecoder decodePuback = (client, traceId, authorization, budgetId, buffer, offset, limit) ->
        decodeAck(client, traceId, authorization, buffer, offset, limit, PUBACK_FIXED_HEADER, MqttClient::onDecodePuback);
    private final MqttClientDecoder decodePubrec = (client, traceId, authorization, budgetId, buffer, offset, limit) ->
        decodeAck(client, traceId, authorization, buffer, offset, limit, PUBREC_FIXED_HEADER, MqttClient::onDecodePubrec);
    private final MqttClientDecoder decodePubcomp = (client, traceId, authorization, budgetId, buffer, offset, limit) ->
        decodeAck(client, traceId, authorization, buffer, offset, limit, PUBCOMP_FIXED_HEADER, MqttClient::onDecodePubcomp);
    private final MqttClientDecoder decodePublish = this::decodePublish;
    private final MqttClientDecoder decodePublishPayload = this::decodePublishPayload;
    private final MqttClientDecoder decodePubrel = this::decodePubrel;
    private final MqttClientDecoder decodePingresp = this::decodePingResp;
    private final MqttClientDecoder decodeDisconnect = this::decodeDisconnect;
    private final MqttClientDecoder decodeIgnoreAll = this::decodeIgnoreAll;
    private final MqttClientDecoder decodeUnknownType = this::decodeUnknownType;

    private final Map<MqttPacketType, MqttClientDecoder> decodersByPacketType;
    private final Long2ObjectHashMap<MqttClient> clients;

    private int maximumPacketSize;

    {
        final Map<MqttPacketType, MqttClientDecoder> decodersByPacketType = new EnumMap<>(MqttPacketType.class);
        decodersByPacketType.put(MqttPacketType.CONNACK, decodeConnack);
        decodersByPacketType.put(MqttPacketType.SUBACK, decodeSuback);
        decodersByPacketType.put(MqttPacketType.UNSUBACK, decodeUnsuback);
        decodersByPacketType.put(MqttPacketType.PUBLISH, decodePublish);
        decodersByPacketType.put(MqttPacketType.PUBACK, decodePuback);
        decodersByPacketType.put(MqttPacketType.PUBREC, decodePubrec);
        decodersByPacketType.put(MqttPacketType.PUBREL, decodePubrel);
        decodersByPacketType.put(MqttPacketType.PUBCOMP, decodePubcomp);
        decodersByPacketType.put(MqttPacketType.PINGRESP, decodePingresp);
        decodersByPacketType.put(MqttPacketType.DISCONNECT, decodeDisconnect);
        // decodersByPacketType.put(MqttPacketType.AUTH, decodeAuth);
        this.decodersByPacketType = decodersByPacketType;
    }

    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx extBuffer;
    private final MutableDirectBufferEx dataExtBuffer;
    private final MutableDirectBufferEx sessionStateBuffer;
    private final MutableDirectBufferEx payloadBuffer;
    private final MutableDirectBufferEx propertyBuffer;
    private final MutableDirectBufferEx userPropertiesBuffer;
    private final MutableDirectBufferEx subscriptionIdsBuffer;
    private final MutableDirectBufferEx filterIdsBuffer;
    private final MutableDirectBufferEx connectPayloadBuffer;
    private final MutableDirectBufferEx passwordBuffer;
    private final MutableDirectBufferEx willPropertyBuffer;

    private final BufferPool bufferPool;
    private final Signaler signaler;
    private final MessageConsumer droppedHandler;
    private final BindingHandler streamFactory;
    private final LongUnaryOperator supplyInitialId;
    private final LongUnaryOperator supplyReplyId;
    private final LongSupplier supplyTraceId;
    private final LongSupplier supplyBudgetId;
    private final Long2ObjectHashMap<MqttBindingConfig> bindings;
    private final int mqttTypeId;
    private final int proxyTypeId;
    private final ProxyBeginExFW.Builder proxyBeginExRW = new ProxyBeginExFW.Builder();

    private final long publishTimeoutMillis;
    private final long connackTimeoutMillis;
    private final short topicAliasMaximumLimit;
    private final int encodeBudgetMax;
    private final MqttUtf8Validator utf8Validator;

    private final EngineContext context;
    private final Clock clock;

    public MqttClientFactory(
        MqttConfiguration config,
        EngineContext context)
    {
        this.writeBuffer = context.writeBuffer();
        this.extBuffer = context.writeBuffer("extension");
        this.dataExtBuffer = context.writeBuffer("dataExtension");
        this.sessionStateBuffer = context.writeBuffer("sessionState");
        this.propertyBuffer = context.writeBuffer("property");
        this.userPropertiesBuffer = context.writeBuffer("userProperties");
        this.subscriptionIdsBuffer = context.writeBuffer("subscriptionIds");
        this.filterIdsBuffer = context.writeBuffer("filterIds");
        this.payloadBuffer = context.writeBuffer("payload");
        this.connectPayloadBuffer = context.writeBuffer("connectPayload");
        this.passwordBuffer = context.writeBuffer("password");
        this.willPropertyBuffer = context.writeBuffer("willProperty");
        this.bufferPool = context.bufferPool();
        this.signaler = context.signaler();
        this.context = context;
        this.clock = context.clock();
        this.droppedHandler = context.droppedFrameHandler();
        this.streamFactory = context.streamFactory();
        this.supplyInitialId = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.supplyBudgetId = context::supplyBudgetId;
        this.supplyTraceId = context::supplyTraceId;
        this.bindings = new Long2ObjectHashMap<>();
        this.mqttTypeId = context.supplyTypeId(MqttBinding.NAME);
        this.proxyTypeId = context.supplyTypeId("proxy");
        this.publishTimeoutMillis = SECONDS.toMillis(config.publishTimeout());
        this.connackTimeoutMillis = SECONDS.toMillis(config.connackTimeout());
        this.topicAliasMaximumLimit = (short) Math.max(config.topicAliasMaximum(), 0);
        this.maximumPacketSize = writeBuffer.capacity();
        this.encodeBudgetMax = bufferPool.slotCapacity();
        this.utf8Validator = new MqttUtf8Validator();
        this.clients = new Long2ObjectHashMap<>();
    }

    @Override
    public void attach(
        BindingConfig binding)
    {
        MqttBindingConfig mqttBinding = new MqttBindingConfig(binding, context);
        bindings.put(binding.id, mqttBinding);
    }

    @Override
    public void detach(
        long bindingId)
    {
        bindings.remove(bindingId);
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
        final long authorization = begin.authorization();
        final long affinity = begin.affinity();

        MqttBindingConfig binding = bindings.get(routedId);

        final MqttRouteConfig resolved = binding != null ? binding.resolve(authorization) : null;

        MessageConsumer newStream = null;

        if (resolved != null)
        {
            final long resolvedId = resolved.id;

            final OctetsFW extension = begin.extension();
            final ExtensionFW beginEx = extension.get(extensionRO::tryWrap);
            assert beginEx != null;
            final int typeId = beginEx.typeId();
            assert typeId == mqttTypeId;

            final MqttBeginExFW mqttBeginEx = extension.get(mqttBeginExRO::tryWrap);
            final int kind = mqttBeginEx.kind();

            MqttClient client = resolveClient(routedId, resolvedId, supplyInitialId.applyAsLong(resolvedId), affinity, kind,
                binding.guard, binding.injectCredentials(), binding.authField(), binding.serverHost, binding.serverPort);
            switch (kind)
            {
            case MqttBeginExFW.KIND_SESSION:
                client.sessionStream = new MqttSessionStream(client, sender, originId, routedId, initialId);
                newStream = client.sessionStream::onSession;
                break;
            case MqttBeginExFW.KIND_PUBLISH:
                MqttPublishStream publishStream = new MqttPublishStream(client, sender, originId, routedId, initialId);
                newStream = publishStream::onPublish;
                break;
            case MqttBeginExFW.KIND_SUBSCRIBE:
                MqttSubscribeStream subscribeStream = new MqttSubscribeStream(client, sender, originId, routedId, initialId);
                newStream = subscribeStream::onSubscribe;
                break;
            }
        }

        return newStream;
    }

    private MqttClient resolveClient(
        long routedId,
        long resolvedId,
        long initialId,
        long affinity,
        int kind,
        GuardHandler guard,
        Function<String, String> credentials,
        MqttConnectProperty authField,
        String serverHost,
        int serverPort)
    {
        return kind == MqttBeginExFW.KIND_SESSION ? clients.computeIfAbsent(affinity,
            s -> new MqttClient(routedId, resolvedId, initialId, maximumPacketSize, guard, credentials, authField,
                serverHost, serverPort)) :
            clients.get(affinity);
    }

    private MessageConsumer newStream(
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

        MessageConsumer receiver =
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
        long authorization,
        Flyweight extension)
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
            .extension(extension.buffer(), extension.offset(), extension.sizeof())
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
        long authorization,
        Flyweight extension)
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
            .extension(extension.buffer(), extension.offset(), extension.sizeof())
            .build();

        receiver.accept(abort.typeId(), abort.buffer(), abort.offset(), abort.sizeof());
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
        Consumer<OctetsFW.Builder> extension)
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
            .extension(extension)
            .build();

        receiver.accept(flush.typeId(), flush.buffer(), flush.offset(), flush.sizeof());
    }

    private int decodeInitialType(
        MqttClient client,
        final long traceId,
        final long authorization,
        final long budgetId,
        final DirectBufferEx buffer,
        final int offset,
        final int limit)
    {
        final MqttPacketHeaderFW packet = mqttPacketHeaderRO.tryWrap(buffer, offset, limit);

        decode:
        if (packet != null)
        {
            final int length = packet.remainingLength();
            final MqttPacketType packetType = MqttPacketType.valueOf(packet.typeAndFlags() >> 4);

            if (packetType != MqttPacketType.CONNACK)
            {
                client.doNetworkEnd(traceId, authorization);
                client.decoder = decodeIgnoreAll;
                break decode;
            }

            client.decodeablePacketBytes = packet.sizeof() + length;
            client.decoder = decodePacketType;
        }

        return offset;
    }

    private int decodePacketType(
        MqttClient server,
        final long traceId,
        final long authorization,
        final long budgetId,
        final DirectBufferEx buffer,
        final int offset,
        final int limit)
    {
        final MqttPacketHeaderFW packet = mqttPacketHeaderRO.tryWrap(buffer, offset, limit);

        if (packet != null)
        {
            final int length = packet.remainingLength();
            final MqttPacketType packetType = MqttPacketType.valueOf(packet.typeAndFlags() >> 4);
            final MqttClientDecoder decoder = decodersByPacketType.getOrDefault(packetType, decodeUnknownType);

            if (packet.sizeof() + length > maximumPacketSize)
            {
                server.onDecodeError(traceId, authorization, PACKET_TOO_LARGE);
                server.decoder = decodeIgnoreAll;
            }
            else if (limit - packet.limit() >= length)
            {
                server.decodeablePacketBytes = packet.sizeof() + length;
                server.decoder = decoder;
            }
        }

        return offset;
    }

    private int decodeConnack(
        MqttClient client,
        final long traceId,
        final long authorization,
        final long budgetId,
        final DirectBufferEx buffer,
        final int offset,
        final int limit)
    {
        final int length = limit - offset;

        int progress = offset;

        if (length > 0)
        {
            int reasonCode = SUCCESS;

            final MqttConnackV5FW connack = mqttConnackV5RO.tryWrap(buffer, offset, limit);
            int flags = 0;
            decode:
            {
                if (connack == null)
                {
                    reasonCode = PROTOCOL_ERROR;
                    break decode;
                }

                else if ((connack.typeAndFlags() & 0b1111_1111) != CONNACK_FIXED_HEADER)
                {
                    reasonCode = MALFORMED_PACKET;
                    break decode;
                }

                flags = connack.flags();

                reasonCode = decodeConnackFlags(flags);
                if (reasonCode != SUCCESS)
                {
                    break decode;
                }

                progress = client.onDecodeConnack(traceId, authorization, buffer, progress, limit, connack);
                client.decoder = decodePacketType;
            }

            if (reasonCode != SUCCESS)
            {
                client.onDecodeError(traceId, authorization, reasonCode);
                client.decoder = decodeIgnoreAll;
            }
        }

        return progress;
    }

    private int decodeSuback(
        MqttClient client,
        final long traceId,
        final long authorization,
        final long budgetId,
        final DirectBufferEx buffer,
        final int offset,
        final int limit)
    {
        final int length = limit - offset;

        int progress = offset;

        if (length > 0)
        {
            int reasonCode = SUCCESS;

            final MqttSubackV5FW suback = mqttSubackV5RO.tryWrap(buffer, offset, limit);
            decode:
            {
                if (suback == null)
                {
                    reasonCode = MALFORMED_PACKET;
                    break decode;
                }
                else if ((suback.typeAndFlags() & 0b1111_1111) != SUBACK_FIXED_HEADER)
                {
                    reasonCode = MALFORMED_PACKET;
                    break decode;
                }

                progress = client.onDecodeSuback(traceId, authorization, buffer, progress, limit, suback);
                client.decoder = decodePacketType;
            }

            if (reasonCode != SUCCESS)
            {
                client.onDecodeError(traceId, authorization, reasonCode);
                client.decoder = decodeIgnoreAll;
            }
        }

        return progress;
    }

    private int decodeUnsuback(
        MqttClient client,
        final long traceId,
        final long authorization,
        final long budgetId,
        final DirectBufferEx buffer,
        final int offset,
        final int limit)
    {
        final int length = limit - offset;

        int progress = offset;

        if (length > 0)
        {
            int reasonCode = SUCCESS;

            final MqttUnsubackV5FW unsuback = mqttUnsubackV5RO.tryWrap(buffer, offset, limit);
            decode:
            {
                if (unsuback == null)
                {
                    reasonCode = MALFORMED_PACKET;
                    break decode;
                }
                else if ((unsuback.typeAndFlags() & 0b1111_1111) != UNSUBACK_FIXED_HEADER)
                {
                    reasonCode = MALFORMED_PACKET;
                    break decode;
                }

                progress = client.onDecodeUnsuback(traceId, authorization, buffer, progress, limit, unsuback);
                client.decoder = decodePacketType;
            }

            if (reasonCode != SUCCESS)
            {
                client.onDecodeError(traceId, authorization, reasonCode);
                client.decoder = decodeIgnoreAll;
            }
        }

        return progress;
    }

    private int decodePublish(
        MqttClient client,
        final long traceId,
        final long authorization,
        final long budgetId,
        final DirectBufferEx buffer,
        final int offset,
        final int limit)
    {
        final int length = limit - offset;

        int progress = offset;

        if (length >= client.decodeablePacketBytes)
        {
            int reasonCode = SUCCESS;

            final int packetLimit = offset + client.decodeablePacketBytes;
            final int typeAndFlags = buffer.getByte(offset) & 0xff;
            final boolean acknowledged = (typeAndFlags & (PUBLISH_QOS1_MASK | PUBLISH_QOS2_MASK)) != 0;

            final MqttPublishV5FW publish = acknowledged ? null : mqttPublishV5RO.tryWrap(buffer, offset, packetLimit);
            final MqttPublishQosV5FW publishQos = acknowledged ? mqttPublishQosV5RO.tryWrap(buffer, offset, packetLimit) : null;

            final MqttPublishHeader mqttPublishHeader = mqttPublishHeaderRO.reset();

            int publishLimit = offset;
            if (publish != null)
            {
                reasonCode = mqttPublishHeader.decode(client, publish.topicName(), publish.properties(), typeAndFlags);
                publishLimit = publish.limit();
            }
            else if (publishQos != null)
            {
                reasonCode = mqttPublishHeader.decode(client, publishQos.topicName(), publishQos.properties(), typeAndFlags);
                mqttPublishHeader.packetId = publishQos.packetId();
                publishLimit = publishQos.limit();
            }
            else
            {
                reasonCode = MALFORMED_PACKET;
            }

            if (reasonCode == SUCCESS &&
                mqttPublishHeader.qos == MqttQoS.EXACTLY_ONCE.value() &&
                client.qos2Subscribes.containsKey(mqttPublishHeader.packetId))
            {
                client.onDecodePublishRetransmit(traceId, authorization, mqttPublishHeader.packetId);
                client.decodeablePacketBytes = 0;
                client.decoder = decodePacketType;
                progress = packetLimit;
            }
            else if (reasonCode == SUCCESS)
            {
                final Varuint32FW firstSubscriptionId = subscriptionIdsRW.build().matchFirst(s -> true);
                final int subscriptionId = firstSubscriptionId != null ? firstSubscriptionId.value() : 0;

                boolean existSubscribeStream = subscriptionId != 0 ? client.existStreamForId(subscriptionId)
                    : client.existStreamForTopic(mqttPublishHeader.topic);

                if (!existSubscribeStream)
                {
                    final Subscription adminSubscription = new Subscription().withTopicFilter(null, mqttPublishHeader.topic);
                    adminSubscription.id = subscriptionId;
                    adminSubscription.qos = mqttPublishHeader.qos;
                    client.sessionStream.subscriptions.add(adminSubscription);

                    final MqttSessionStateFW sessionState = sessionState(client.sessionStream.subscriptions);
                    client.sessionStream.doSessionData(traceId, authorization, sessionState.sizeof(), EMPTY_OCTETS, sessionState);
                }

                client.decodeablePacketBytes -= publishLimit - offset;
                client.decoder = decodePublishPayload;
                progress = publishLimit;
            }
            else
            {
                client.onDecodeError(traceId, authorization, reasonCode);
                client.decoder = decodeIgnoreAll;
            }
        }

        return progress;
    }

    private int decodeAck(
        MqttClient client,
        final long traceId,
        final long authorization,
        final DirectBufferEx buffer,
        final int offset,
        final int limit,
        final int fixedHeader,
        final MqttAckHandler handler)
    {
        final int length = limit - offset;

        int progress = offset;

        if (length >= client.decodeablePacketBytes)
        {
            int reasonCode = SUCCESS;

            final int packetLimit = offset + client.decodeablePacketBytes;
            final MqttAckHeaderFW ack = mqttAckHeaderRO.tryWrap(buffer, offset, packetLimit);
            decode:
            {
                if (ack == null)
                {
                    reasonCode = PROTOCOL_ERROR;
                    break decode;
                }
                else if ((ack.typeAndFlags() & 0b1111_1111) != fixedHeader)
                {
                    reasonCode = MALFORMED_PACKET;
                    break decode;
                }

                final int ackReasonCode = ack.remainingLength() > 2
                    ? buffer.getByte(ack.limit()) & 0xff
                    : SUCCESS;

                reasonCode = handler.onDecode(client, traceId, authorization, ack.packetId(), ackReasonCode);
                client.decodeablePacketBytes = 0;
                client.decoder = decodePacketType;
                progress = packetLimit;
            }

            if (reasonCode != SUCCESS)
            {
                client.onDecodeError(traceId, authorization, reasonCode);
                client.decoder = decodeIgnoreAll;
            }
        }

        return progress;
    }

    private int decodePubrel(
        MqttClient client,
        final long traceId,
        final long authorization,
        final long budgetId,
        final DirectBufferEx buffer,
        final int offset,
        final int limit)
    {
        final int length = limit - offset;

        int progress = offset;

        if (length >= client.decodeablePacketBytes)
        {
            int reasonCode = SUCCESS;

            final int packetLimit = offset + client.decodeablePacketBytes;
            final MqttAckHeaderFW pubrel = mqttAckHeaderRO.tryWrap(buffer, offset, packetLimit);
            decode:
            {
                if (pubrel == null)
                {
                    reasonCode = PROTOCOL_ERROR;
                    break decode;
                }
                else if ((pubrel.typeAndFlags() & 0b1111_1111) != PUBREL_FIXED_HEADER)
                {
                    reasonCode = MALFORMED_PACKET;
                    break decode;
                }

                client.onDecodePubrel(traceId, authorization, pubrel.packetId());
                client.decodeablePacketBytes = 0;
                client.decoder = decodePacketType;
                progress = packetLimit;
            }

            if (reasonCode != SUCCESS)
            {
                client.onDecodeError(traceId, authorization, reasonCode);
                client.decoder = decodeIgnoreAll;
            }
        }

        return progress;
    }

    private int decodePublishPayload(
        MqttClient client,
        final long traceId,
        final long authorization,
        final long budgetId,
        final DirectBufferEx buffer,
        final int offset,
        final int limit)
    {
        final int length = limit - offset;

        int progress = offset;
        int reasonCode = SUCCESS;

        decode:
        if (length >= client.decodeablePacketBytes)
        {
            final OctetsFW payload = payloadRO.tryWrap(buffer, offset, offset + client.decodeablePacketBytes);
            final int qos = mqttPublishHeaderRO.qos;
            final Varuint32FW firstSubscriptionId = subscriptionIdsRW.build().matchFirst(s -> true);
            final int subscriptionId = firstSubscriptionId != null ? firstSubscriptionId.value() : 0;
            MqttSubscribeStream subscriber = client.resolveSubscriber(mqttPublishHeaderRO.topic, subscriptionId, qos);

            if (subscriber == null)
            {
                break decode;
            }

            final int payloadSize = payload.sizeof();

            if (mqttPublishHeaderRO.payloadFormat.equals(MqttPayloadFormat.TEXT) && invalidUtf8(payload))
            {
                reasonCode = PAYLOAD_FORMAT_INVALID;
                break decode;
            }

            boolean canPublish = StreamState.replyOpening(subscriber.state) && StreamState.replyOpened(subscriber.state);

            int reserved = payloadSize + subscriber.replyPad;
            canPublish &= subscriber.replySeq + reserved <= subscriber.replyAck + subscriber.replyMax;

            if (canPublish && subscriber.debit != null && reserved != 0)
            {
                final int minimum = reserved; // TODO: fragmentation
                reserved = subscriber.debit.claim(traceId, minimum, reserved);
            }

            if (canPublish && (reserved != 0 || payloadSize == 0))
            {
                if (qos == MqttQoS.EXACTLY_ONCE.value())
                {
                    client.qos2Subscribes.put(mqttPublishHeaderRO.packetId, subscriber);
                }

                client.onDecodePublish(traceId, authorization, reserved, payload, subscriber);
                client.decodeablePacketBytes = 0;
                client.decoder = decodePacketType;
                progress = payload.limit();
            }
        }

        if (reasonCode != SUCCESS)
        {
            client.onDecodeError(traceId, authorization, reasonCode);
            client.decoder = decodeIgnoreAll;
        }

        return progress;
    }

    private MqttSessionStateFW sessionState(
        List<Subscription> subscriptions)
    {
        mqttSessionStateRW.wrap(sessionStateBuffer, 0, sessionStateBuffer.capacity());

        if (subscriptions.stream().anyMatch(Subscription::shared))
        {
            mqttSessionStateRW.sessionStateV3(s -> subscriptions.forEach(sub -> s.subscriptionsItem(sub::asTopicFilterV2)));
        }
        else
        {
            mqttSessionStateRW.sessionStateV2(s -> subscriptions.forEach(sub -> s.subscriptionsItem(sub::asTopicFilterV1)));
        }

        return mqttSessionStateRW.build();
    }

    private boolean invalidUtf8(
        OctetsFW payload)
    {
        return !utf8Validator.isWellFormed(payload.buffer(), payload.offset(), payload.sizeof());
    }

    private int decodePingResp(
        MqttClient client,
        final long traceId,
        final long authorization,
        final long budgetId,
        final DirectBufferEx buffer,
        final int offset,
        final int limit)
    {
        final int length = limit - offset;

        int progress = offset;

        if (length > 0)
        {
            final MqttPingRespFW ping = mqttPingRespRO.tryWrap(buffer, offset, limit);
            if (ping == null)
            {
                client.onDecodeError(traceId, authorization, MALFORMED_PACKET);
                client.decoder = decodeIgnoreAll;
            }
            else
            {
                client.onDecodePingResp(traceId, authorization, ping);
                client.decoder = decodePacketType;
                progress = ping.limit();
            }
        }

        return progress;
    }

    private int decodeDisconnect(
        MqttClient server,
        final long traceId,
        final long authorization,
        final long budgetId,
        final DirectBufferEx buffer,
        final int offset,
        final int limit)
    {
        final int length = limit - offset;

        int progress = offset;

        if (length > 0)
        {
            int reasonCode = NORMAL_DISCONNECT;

            final MqttDisconnectV5FW disconnect = mqttDisconnectV5RO.tryWrap(buffer, offset, limit);
            if (disconnect == null)
            {
                reasonCode = PROTOCOL_ERROR;
            }
            else if ((disconnect.typeAndFlags() & 0b1111_1111) != DISCONNECT_FIXED_HEADER)
            {
                reasonCode = MALFORMED_PACKET;
            }

            if (reasonCode == 0)
            {
                server.onDecodeDisconnect(traceId, authorization, disconnect);
                server.decoder = decodePacketType;
                progress = disconnect.limit();
            }
            else
            {
                server.onDecodeError(traceId, authorization, reasonCode);
                server.decoder = decodeIgnoreAll;
            }
        }

        return progress;
    }

    private int decodeIgnoreAll(
        MqttClient server,
        long traceId,
        long authorization,
        long budgetId,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return limit;
    }

    private int decodeUnknownType(
        MqttClient server,
        long traceId,
        long authorization,
        long budgetId,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        server.onDecodeError(traceId, authorization, PROTOCOL_ERROR);
        server.decoder = decodeIgnoreAll;
        return limit;
    }

    @FunctionalInterface
    private interface MqttAckHandler
    {
        int onDecode(
            MqttClient client,
            long traceId,
            long authorization,
            int packetId,
            int reasonCode);
    }

    private interface MqttClientDecoder
    {
        int decode(
            MqttClient client,
            long traceId,
            long authorization,
            long budgetId,
            DirectBufferEx buffer,
            int offset,
            int limit);
    }

    private final class MqttClient
    {
        private final MqttPacketIds<Object> packetIds;
        private final Int2ObjectHashMap<PendingPublish> pendingPubcomps;
        private final long originId;
        private final long routedId;
        private final long replyId;
        private final long initialId;
        private final ObjectHashSet<MqttPublishStream> publishStreams;
        private final Int2ObjectHashMap<MqttSubscribeStream> subscribeStreams;
        private final Map<String, MqttSubscribeStream> sharedSubscribeStreams;
        private final Int2ObjectHashMap<MqttSubscribeStream> qos2Subscribes;
        private final Int2IntHashMap qos2PubrecReasonCodes;
        private final Int2ObjectHashMap<String> topicAliases;
        private final long encodeBudgetId;
        private final GuardHandler guard;
        private final Function<String, String> credentials;
        private final MqttConnectProperty authField;
        private final String serverHost;
        private final int serverPort;

        private long budgetId;
        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private int initialPad;

        private MessageConsumer network;
        private MqttSessionStream sessionStream;

        private long decodeSeq;
        private long decodeAck;
        private int decodeMax;

        private long encodeSeq;
        private long encodeAck;
        private int encodeMax;
        private int encodePad;

        private BudgetCredit encodeCredit;
        private int encodeSharedBudget;

        private int decodeSlot = NO_SLOT;
        private int decodeSlotOffset;
        private int decodeSlotReserved;

        private int encodeSlot = NO_SLOT;
        private int encodeSlotOffset;
        private long encodeSlotTraceId;

        private MqttClientDecoder decoder;
        private int decodeablePacketBytes;

        private long connackTimeoutId = NO_CANCEL_ID;
        private long pingRespTimeoutId = NO_CANCEL_ID;
        private long connackTimeoutAt;
        private long pingRespTimeoutAt;

        private long keepAliveTimeoutId = NO_CANCEL_ID;
        private long keepAliveTimeoutAt;

        private long keepAliveMillis = KEEP_ALIVE;
        private long pingRespTimeoutMillis = (long) (KEEP_ALIVE * 0.5);

        private boolean connectAcked;
        private short topicAliasMaximum;
        private int flags = 0;

        private int capabilities = SHARED_SUBSCRIPTION_AVAILABLE_MASK | WILDCARD_AVAILABLE_MASK |
            SUBSCRIPTION_IDS_AVAILABLE_MASK | RETAIN_AVAILABLE_MASK;
        private int sessionExpiry = 0;
        private String clientId;
        private byte maximumQos = 2;
        private int maximumPacketSize;

        private int decodablePropertyMask = 0;

        private MqttClient(
            long originId,
            long routedId,
            long initialId,
            int maximumPacketSize,
            GuardHandler guard,
            Function<String, String> credentials,
            MqttConnectProperty authField,
            String serverHost,
            int serverPort)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.encodeBudgetId = supplyBudgetId.getAsLong();
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.decoder = decodeInitialType;
            this.publishStreams = new ObjectHashSet<>();
            this.subscribeStreams = new Int2ObjectHashMap<>();
            this.sharedSubscribeStreams = new Object2ObjectHashMap<>();
            this.qos2Subscribes = new Int2ObjectHashMap<>();
            this.qos2PubrecReasonCodes = new Int2IntHashMap(NO_REASON_CODE);
            this.topicAliases = new Int2ObjectHashMap<>();
            this.maximumPacketSize = maximumPacketSize;
            this.packetIds = new MqttPacketIds<>();
            this.pendingPubcomps = new Int2ObjectHashMap<>();
            this.guard = guard;
            this.credentials = credentials;
            this.authField = authField;
            this.serverHost = serverHost;
            this.serverPort = serverPort;
        }

        private void onNetwork(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onNetworkBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onNetworkData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onNetworkEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onNetworkAbort(abort);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onNetworkWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onNetworkReset(reset);
                break;
            case SignalFW.TYPE_ID:
                final SignalFW signal = signalRO.wrap(buffer, index, index + length);
                onNetworkSignal(signal);
                break;
            default:
                break;
            }
        }

        private void onNetworkBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();

            state = StreamState.openingReply(state);

            doNetworkWindow(traceId, authorization, 0, 0L, 0, bufferPool.slotCapacity());
        }

        private void onNetworkData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();

            assert acknowledge <= sequence;
            assert sequence >= decodeSeq;
            assert acknowledge <= decodeAck;

            decodeSeq = sequence + data.reserved();

            assert decodeAck <= decodeSeq;

            if (decodeSeq > decodeAck + decodeMax)
            {
                doNetworkReset(supplyTraceId.getAsLong(), authorization);
            }
            else
            {
                final long budgetId = data.budgetId();
                final OctetsFW payload = data.payload();

                DirectBufferEx buffer = payload.buffer();
                int offset = payload.offset();
                int limit = payload.limit();
                int reserved = data.reserved();

                if (decodeSlot != NO_SLOT)
                {
                    final MutableDirectBufferEx slotBuffer = bufferPool.buffer(decodeSlot);
                    slotBuffer.putBytes(decodeSlotOffset, buffer, offset, limit - offset);
                    decodeSlotOffset += limit - offset;
                    decodeSlotReserved += reserved;

                    buffer = slotBuffer;
                    offset = 0;
                    limit = decodeSlotOffset;
                    reserved = decodeSlotReserved;
                }

                decodeNetwork(traceId, authorization, budgetId, reserved, buffer, offset, limit);
            }
        }

        private void onNetworkEnd(
            EndFW end)
        {
            final long authorization = end.authorization();
            final long traceId = end.traceId();

            if (decodeSlot == NO_SLOT)
            {
                state = StreamState.closeReply(state);

                cleanupStreamsUsingAbort(traceId, authorization);

                doNetworkEnd(traceId, authorization);

                decoder = decodeIgnoreAll;
            }
        }

        private void onNetworkAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            state = StreamState.closeInitial(state);

            cleanupDecodeSlot();

            cleanupNetwork(traceId, authorization);
        }

        private void onNetworkWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();
            final long authorization = window.authorization();
            final long budgetId = window.budgetId();
            final int padding = window.padding();

            state = StreamState.openReply(state);

            assert acknowledge <= sequence;
            assert sequence <= encodeSeq;
            assert acknowledge >= encodeAck;
            assert maximum >= encodeMax;

            encodeAck = acknowledge;
            encodeMax = maximum;
            encodePad = padding;

            assert encodeAck <= encodeSeq;

            if (encodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx buffer = bufferPool.buffer(encodeSlot);
                final int offset = 0;
                final int limit = encodeSlotOffset;

                encodeNetwork(encodeSlotTraceId, authorization, budgetId, buffer, offset, limit);
            }

            final int encodeWin = encodeMax - (int) (encodeSeq - encodeAck);
            final int encodeSharedCredit = Math.min(encodeBudgetMax, encodeWin - encodeSlotOffset - encodeSharedBudget);

            if (encodeSharedCredit > 0)
            {
                encodeCredit.capacity(traceId, encodeSharedCredit);
                encodeSharedBudget += encodeSharedCredit;

                assert encodeSharedCredit <= encodeBudgetMax
                    : String.format("%d <= %d", encodeSharedCredit, encodeBudgetMax);
            }
            sessionStream.doSessionWindow(traceId, authorization, encodeSlotOffset, encodeBudgetMax);
        }

        private void onNetworkReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final long authorization = reset.authorization();

            cleanupNetwork(traceId, authorization);
        }

        private void onNetworkSignal(
            SignalFW signal)
        {
            final int signalId = signal.signalId();

            switch (signalId)
            {
            case KEEP_ALIVE_TIMEOUT_SIGNAL:
                onKeepAliveTimeoutSignal(signal);
                break;
            case PINGRESP_TIMEOUT_SIGNAL:
                onPingRespTimeoutSignal(signal);
                break;
            case CONNACK_TIMEOUT_SIGNAL:
                onConnectTimeoutSignal(signal);
                break;
            default:
                break;
            }
        }

        private void onKeepAliveTimeoutSignal(
            SignalFW signal)
        {
            final long traceId = signal.traceId();
            final long authorization = signal.authorization();

            doEncodePingReq(traceId, authorization);
            keepAliveTimeoutId = NO_CANCEL_ID;
            doSignalKeepAliveTimeout(traceId);
        }

        private void onPingRespTimeoutSignal(
            SignalFW signal)
        {
            final long traceId = signal.traceId();
            final long authorization = signal.authorization();

            cleanupNetwork(traceId, authorization);
        }

        private void onConnectTimeoutSignal(
            SignalFW signal)
        {
            final long traceId = signal.traceId();
            final long authorization = signal.authorization();

            final long now = clock.millis();
            if (now >= connackTimeoutAt)
            {
                cleanupStreamsUsingAbort(traceId, authorization);
                doNetworkEnd(traceId, authorization);
                decoder = decodeIgnoreAll;
            }
        }

        private void doCancelConnackTimeout()
        {
            if (connackTimeoutId != NO_CANCEL_ID)
            {
                signaler.cancel(connackTimeoutId);
                connackTimeoutId = NO_CANCEL_ID;
            }
        }

        private int onDecodeConnack(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int progress,
            int limit,
            MqttConnackV5FW connack)
        {
            byte reasonCode;
            decode:
            {
                if (connectAcked)
                {
                    reasonCode = PROTOCOL_ERROR;
                    break decode;
                }

                final MqttPropertiesFW properties = connack.properties();

                reasonCode = decodeConnackProperties(properties);

                if (reasonCode != SUCCESS || connack.reasonCode() != SUCCESS)
                {
                    break decode;
                }

                Flyweight mqttBeginEx = mqttSessionBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(mqttTypeId)
                    .session(sessionBuilder -> sessionBuilder
                        .flags(flags)
                        .expiry(sessionExpiry)
                        .subscribeQosMax(SUBSCRIBE_QOS_MAX)
                        .publishQosMax(maximumQos)
                        .packetSizeMax(maximumPacketSize)
                        .capabilities(capabilities)
                        .clientId(clientId))
                    .build();

                sessionStream.doSessionBegin(traceId, authorization, 0, mqttBeginEx);
                connectAcked = true;

                doCancelConnackTimeout();
                doSignalKeepAliveTimeout(traceId);
            }

            progress = connack.limit();
            if (reasonCode != SUCCESS)
            {
                doCancelConnackTimeout();
                if (connectAcked)
                {
                    onDecodeError(traceId, authorization, reasonCode);
                }
                else
                {
                    cleanupNetwork(traceId, authorization);
                }
                decoder = decodeIgnoreAll;
            }

            final Flyweight mqttBeginEx = mqttSessionBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(mqttTypeId)
                .session(sessionBuilder -> sessionBuilder
                    .flags(flags)
                    .expiry(sessionExpiry)
                    .subscribeQosMax(SUBSCRIBE_QOS_MAX)
                    .publishQosMax(maximumQos)
                    .packetSizeMax(maximumPacketSize)
                    .capabilities(capabilities)
                    .clientId(clientId))
                .build();

            sessionStream.doSessionBegin(traceId, authorization, 0, mqttBeginEx);

            if (connack.reasonCode() != SUCCESS)
            {
                sessionStream.doSessionReset(traceId, authorization, connack.reasonCode());
                cleanupNetwork(traceId, authorization);
                decoder = decodeIgnoreAll;
            }

            return progress;
        }

        private byte decodeConnackProperties(
            MqttPropertiesFW properties)
        {
            byte reasonCode = SUCCESS;

            final OctetsFW propertiesValue = properties.value();
            final DirectBufferEx decodeBuffer = propertiesValue.buffer();
            final int decodeOffset = propertiesValue.offset();
            final int decodeLimit = propertiesValue.limit();

            decode:
            for (int decodeProgress = decodeOffset; decodeProgress < decodeLimit; )
            {
                final MqttPropertyFW mqttProperty = mqttPropertyRO.tryWrap(decodeBuffer, decodeProgress, decodeLimit);
                if (mqttProperty == null)
                {
                    reasonCode = MALFORMED_PACKET;
                    break decode;
                }

                switch (mqttProperty.kind())
                {
                case KIND_SESSION_EXPIRY:
                    if (isSetSessionExpiryInterval(decodablePropertyMask))
                    {
                        sessionExpiry = 0;
                        reasonCode = PROTOCOL_ERROR;
                        break decode;
                    }
                    this.decodablePropertyMask |= CONNACK_SESSION_EXPIRY_MASK;
                    this.sessionExpiry = (int) mqttProperty.sessionExpiry();
                    break;
                case KIND_TOPIC_ALIAS_MAXIMUM:
                    if (isSetTopicAliasMaximum(decodablePropertyMask))
                    {
                        topicAliasMaximum = 0;
                        reasonCode = PROTOCOL_ERROR;
                        break decode;
                    }
                    this.decodablePropertyMask |= CONNACK_TOPIC_ALIAS_MAXIMUM_MASK;
                    this.topicAliasMaximum = (short) (mqttProperty.topicAliasMaximum() & 0xFFFF);
                    break;
                case KIND_MAXIMUM_QO_S:
                    if (isSetMaximumQos(decodablePropertyMask))
                    {
                        maximumQos = 0;
                        reasonCode = PROTOCOL_ERROR;
                        break decode;
                    }
                    this.decodablePropertyMask |= CONNACK_MAXIMUM_QOS_MASK;
                    this.maximumQos = (byte) mqttProperty.maximumQoS();
                    break;
                case KIND_RECEIVE_MAXIMUM:
                    if (mqttProperty.receiveMaximum() == 0 || isSetReceiveMaximum(decodablePropertyMask))
                    {
                        reasonCode = PROTOCOL_ERROR;
                        break decode;
                    }
                    this.decodablePropertyMask |= CONNACK_RECEIVE_MAXIMUM_MASK;
                    break;
                case KIND_MAXIMUM_PACKET_SIZE:
                    final int maxConnackPacketSize = (int) mqttProperty.maximumPacketSize();
                    if (maxConnackPacketSize == 0 || isSetMaximumPacketSize(decodablePropertyMask))
                    {
                        reasonCode = PROTOCOL_ERROR;
                        break decode;
                    }
                    this.decodablePropertyMask |= CONNACK_MAXIMUM_PACKET_SIZE_MASK;
                    if (maxConnackPacketSize < maximumPacketSize)
                    {
                        this.maximumPacketSize = maxConnackPacketSize;
                    }
                    break;
                case KIND_RETAIN_AVAILABLE:
                    if (isSetRetainAvailable(decodablePropertyMask))
                    {
                        reasonCode = PROTOCOL_ERROR;
                        break decode;
                    }
                    this.decodablePropertyMask |= CONNACK_RETAIN_AVAILABLE_MASK;
                    if (mqttProperty.retainAvailable() == 0)
                    {
                        this.capabilities &= ~(1 << MqttServerCapabilities.RETAIN.value());
                    }
                    break;
                case KIND_ASSIGNED_CLIENT_ID:
                    if (isSetAssignedClientId(decodablePropertyMask))
                    {
                        reasonCode = PROTOCOL_ERROR;
                        break decode;
                    }
                    this.decodablePropertyMask |= CONNACK_ASSIGNED_CLIENT_IDENTIFIER_MASK;
                    if (!utf8Validator.isValidString(mqttProperty.assignedClientId()))
                    {
                        reasonCode = MALFORMED_PACKET;
                        break decode;
                    }
                    clientId = mqttProperty.assignedClientId().asString();
                    break;
                case KIND_WILDCARD_SUBSCRIPTION_AVAILABLE:
                    if (isSetWildcardSubscriptions(decodablePropertyMask))
                    {
                        reasonCode = PROTOCOL_ERROR;
                        break decode;
                    }
                    this.decodablePropertyMask |= CONNACK_WILDCARD_SUBSCRIPTION_AVAILABLE_MASK;
                    if (mqttProperty.wildcardSubscriptionAvailable() == 0)
                    {
                        this.capabilities &= ~(1 << MqttServerCapabilities.WILDCARD.value());
                    }
                    break;
                case KIND_SUBSCRIPTION_IDS_AVAILABLE:
                    if (isSetSubscriptionIdentifiers(decodablePropertyMask))
                    {
                        reasonCode = PROTOCOL_ERROR;
                        break decode;
                    }
                    this.decodablePropertyMask |= CONNACK_SUBSCRIPTION_IDENTIFIERS_MASK;
                    if (mqttProperty.subscriptionIdsAvailable() == 0)
                    {
                        this.capabilities &= ~(1 << MqttServerCapabilities.SUBSCRIPTION_IDS.value());
                    }
                    break;
                case KIND_SHARED_SUBSCRIPTION_AVAILABLE:
                    if (isSetSharedSubscriptions(decodablePropertyMask))
                    {
                        reasonCode = PROTOCOL_ERROR;
                        break decode;
                    }
                    this.decodablePropertyMask |= CONNACK_SHARED_SUBSCRIPTION_AVAILABLE_MASK;
                    if (mqttProperty.sharedSubscriptionAvailable() == 0)
                    {
                        this.capabilities &= ~(1 << MqttServerCapabilities.SHARED_SUBSCRIPTIONS.value());
                    }
                    break;
                case KIND_SERVER_KEEP_ALIVE:
                    if (isSetServerKeepAlive(decodablePropertyMask))
                    {
                        reasonCode = PROTOCOL_ERROR;
                        break decode;
                    }
                    this.decodablePropertyMask |= CONNACK_KEEP_ALIVE_MASK;
                    keepAliveMillis = SECONDS.toMillis(mqttProperty.serverKeepAlive());
                    pingRespTimeoutMillis = (long) (keepAliveMillis * 0.5);
                    break;
                case KIND_USER_PROPERTY:
                    // TODO
                    break;
                case KIND_AUTHENTICATION_METHOD:
                    reasonCode = BAD_AUTHENTICATION_METHOD;
                    break decode;
                case KIND_AUTHENTICATION_DATA:
                    // TODO
                    break;
                default:
                    reasonCode = MALFORMED_PACKET;
                    break decode;
                }

                decodeProgress = mqttProperty.limit();
            }

            return reasonCode;
        }

        private void onDecodePingResp(
            long traceId,
            long authorization,
            MqttPingRespFW ping)
        {
            doCancelPingRespTimeout();
        }

        private int onDecodeSuback(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int progress,
            int limit,
            MqttSubackV5FW suback)
        {
            final int packetId = suback.packetId();
            packetIds.release(packetId);
            final OctetsFW decodePayload = suback.payload();

            final DirectBufferEx decodeBuffer = decodePayload.buffer();
            final int decodeOffset = decodePayload.offset();
            final int decodeLimit = decodePayload.limit();

            final List<Subscription> unackedSubscriptions = sessionStream.unAckedSubscriptionsByPacketId.remove(packetId);
            final List<Subscription> state = sessionStream.subscriptions.stream()
                .filter(s -> !unackedSubscriptions.contains(s))
                .collect(Collectors.toList());

            int i = 0;
            for (int decodeProgress = decodeOffset; decodeProgress < decodeLimit; )
            {
                final MqttSubackPayloadFW subackPayload =
                    mqttSubackPayloadRO.tryWrap(decodeBuffer, decodeProgress, decodeLimit);
                if (subackPayload == null)
                {
                    break;
                }
                decodeProgress = subackPayload.limit();

                final int subackReasonCode = subackPayload.reasonCode();
                state.add(unackedSubscriptions.get(i++)
                    .withReasonCode(subackReasonCode <= GRANTED_QOS_2 ? SUCCESS : subackReasonCode));
            }
            final MqttSessionStateFW sessionState = sessionState(state);
            sessionStream.doSessionData(traceId, authorization, sessionState.sizeof(), EMPTY_OCTETS, sessionState);

            progress = suback.limit();
            return progress;
        }

        private int onDecodeUnsuback(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int progress,
            int limit,
            MqttUnsubackV5FW unsuback)
        {
            final int packetId = unsuback.packetId();
            packetIds.release(packetId);
            final OctetsFW decodePayload = unsuback.payload();

            final DirectBufferEx decodeBuffer = decodePayload.buffer();
            final int decodeOffset = decodePayload.offset();
            final int decodeLimit = decodePayload.limit();

            final List<Subscription> unackedSubscriptions = sessionStream.unAckedSubscriptionsByPacketId.remove(packetId);
            sessionStream.subscriptions.removeAll(unackedSubscriptions);

            final List<Subscription> state = new ArrayList<>(sessionStream.subscriptions);

            int i = 0;
            for (int decodeProgress = decodeOffset; decodeProgress < decodeLimit; )
            {
                final MqttUnsubackPayloadFW unsubackPayload =
                    mqttUnsubackPayloadRO.tryWrap(decodeBuffer, decodeProgress, decodeLimit);
                if (unsubackPayload == null)
                {
                    break;
                }
                decodeProgress = unsubackPayload.limit();

                final int reasonCode = unsubackPayload.reasonCode();
                if (reasonCode != SUCCESS)
                {
                    state.add(unackedSubscriptions.get(i).withReasonCode(reasonCode));
                }
                i++;
            }
            final MqttSessionStateFW sessionState = sessionState(state);
            sessionStream.doSessionData(traceId, authorization, sessionState.sizeof(), EMPTY_OCTETS, sessionState);

            progress = unsuback.limit();

            return progress;
        }

        private void onDecodePublish(
            long traceId,
            long authorization,
            int reserved,
            OctetsFW payload,
            MqttSubscribeStream stream)
        {
            filterIdsRW.wrap(filterIdsBuffer, 0, filterIdsBuffer.capacity());
            final Array32FW<Varuint32FW> subscriptionIds = subscriptionIdsRW.build();
            stream.subscriptions.stream()
                .filter(sub -> topicMatches(sub.pattern(), mqttPublishHeaderRO.topic) &&
                    (subscriptionIds.isEmpty() || subscriptionIds.matchFirst(i -> i.value() == sub.id) != null))
                .forEach(sub -> filterIdsRW.item(i -> i.set(sub.filterId)));

            final MqttDataExFW.Builder builder = mqttPublishDataExRW.wrap(dataExtBuffer, 0, dataExtBuffer.capacity())
                .typeId(mqttTypeId)
                .subscribe(s ->
                {
                    s.topic(mqttPublishHeaderRO.topic);
                    s.packetId(mqttPublishHeaderRO.packetId);
                    s.qos(mqttPublishHeaderRO.qos);
                    s.flags(mqttPublishHeaderRO.flags);
                    s.subscriptionIds(filterIdsRW.build());
                    s.expiryInterval(mqttPublishHeaderRO.expiryInterval);
                    s.contentType(mqttPublishHeaderRO.contentType);
                    s.format(f -> f.set(mqttPublishHeaderRO.payloadFormat));
                    s.responseTopic(mqttPublishHeaderRO.responseTopic);
                    s.correlation(c -> c.bytes(mqttPublishHeaderRO.correlationData));
                    final Array32FW<MqttUserPropertyFW> userProperties = userPropertiesRW.build();
                    userProperties.forEach(c -> s.propertiesItem(p -> p.key(c.key()).value(c.value())));
                });

            final MqttDataExFW dataEx = builder.build();
            if (stream != null)
            {
                stream.doSubscribeData(traceId, authorization, reserved, payload, dataEx);
            }
        }

        private int onDecodePuback(
            long traceId,
            long authorization,
            int packetId,
            int reasonCode)
        {
            int error = SUCCESS;

            if (packetIds.get(packetId) instanceof PendingPublish pending &&
                pending.qos == MqttQoS.AT_LEAST_ONCE.value())
            {
                packetIds.release(packetId);
                pending.stream.onPublishAcknowledged(traceId, authorization, pending, reasonCode);
            }
            else
            {
                error = PROTOCOL_ERROR;
            }

            return error;
        }

        private int onDecodePubrec(
            long traceId,
            long authorization,
            int packetId,
            int reasonCode)
        {
            int error = SUCCESS;

            if (packetIds.get(packetId) instanceof PendingPublish pending &&
                pending.qos == MqttQoS.EXACTLY_ONCE.value() &&
                !pendingPubcomps.containsKey(packetId))
            {
                if (reasonCode < FAILURE_REASON_CODE_MIN)
                {
                    pendingPubcomps.put(packetId, pending);
                    doEncodeAck(traceId, authorization, PUBREL_FIXED_HEADER, packetId, SUCCESS);
                }
                else
                {
                    packetIds.release(packetId);
                }

                pending.stream.onPublishAcknowledged(traceId, authorization, pending, reasonCode);
            }
            else
            {
                error = PROTOCOL_ERROR;
            }

            return error;
        }

        private int onDecodePubcomp(
            long traceId,
            long authorization,
            int packetId,
            int reasonCode)
        {
            final PendingPublish pending = pendingPubcomps.remove(packetId);

            if (pending != null)
            {
                packetIds.release(packetId);
            }

            return pending != null ? SUCCESS : PROTOCOL_ERROR;
        }

        private void onDecodePublishRetransmit(
            long traceId,
            long authorization,
            int packetId)
        {
            if (qos2PubrecReasonCodes.containsKey(packetId))
            {
                doEncodeAck(traceId, authorization, PUBREC_FIXED_HEADER, packetId, qos2PubrecReasonCodes.get(packetId));
            }
        }

        private void releaseQos2(
            int packetId)
        {
            qos2Subscribes.remove(packetId);
            qos2PubrecReasonCodes.remove(packetId);
        }

        private void onDecodePubrel(
            long traceId,
            long authorization,
            int packetId)
        {
            final MqttSubscribeStream subscriber = qos2Subscribes.get(packetId);

            if (subscriber != null)
            {
                subscriber.doSubscribeFlush(traceId, authorization, MqttQoS.EXACTLY_ONCE.ordinal(), packetId,
                    QOS2_INCOMPLETE_OFFSET_STATE, SUCCESS);
            }
            else
            {
                doEncodeAck(traceId, authorization, PUBCOMP_FIXED_HEADER, packetId, PACKET_IDENTIFIER_NOT_FOUND);
            }
        }

        private MqttSubscribeStream resolveSubscriber(
            String topic,
            int subscriptionId,
            int qos)
        {
            MqttSubscribeStream subscriber = null;

            for (MqttSubscribeStream shared : sharedSubscribeStreams.values())
            {
                if (subscriber == null && shared.subscribes(topic, subscriptionId))
                {
                    subscriber = shared;
                }
            }

            if (subscriber == null && !subscribesShared(topic, subscriptionId))
            {
                subscriber = subscribeStreams.get(qos);

                if (subscriber != null &&
                    !subscriber.subscribes(topic, subscriptionId) &&
                    subscribesPending(topic, subscriptionId))
                {
                    subscriber = null;
                }
            }

            return subscriber;
        }

        private boolean subscribesPending(
            String topic,
            int subscriptionId)
        {
            boolean subscribes = false;

            for (Subscription subscription : sessionStream.subscriptions)
            {
                subscribes |= !subscription.shared() &&
                    topicMatches(subscription.pattern(), topic) &&
                    (subscriptionId == 0 || subscription.id == subscriptionId);
            }

            return subscribes;
        }

        private boolean subscribesShared(
            String topic,
            int subscriptionId)
        {
            boolean subscribes = false;

            for (Subscription subscription : sessionStream.subscriptions)
            {
                subscribes |= subscription.shared() &&
                    topicMatches(subscription.pattern(), topic) &&
                    (subscriptionId == 0 || subscription.id == subscriptionId);
            }

            return subscribes;
        }

        private void onDecodeDisconnect(
            long traceId,
            long authorization,
            MqttDisconnectV5FW disconnect)
        {
            byte reasonCode = decodeDisconnectProperties(disconnect.properties());

            if (reasonCode != SUCCESS)
            {
                cleanupStreamsUsingAbort(traceId, authorization);
                decoder = decodeIgnoreAll;
            }
            else
            {
                if (disconnect.reasonCode() != SUCCESS)
                {
                    sessionStream.doSessionReset(traceId, authorization, disconnect.reasonCode());
                }
            }

            state = StreamState.closingInitial(state);
            closeStreams(traceId, authorization);
            doNetworkEnd(traceId, authorization);
        }

        private byte decodeDisconnectProperties(
            MqttPropertiesFW properties)
        {
            byte reasonCode = SUCCESS;

            final OctetsFW propertiesValue = properties.value();
            final DirectBufferEx decodeBuffer = propertiesValue.buffer();
            final int decodeOffset = propertiesValue.offset();
            final int decodeLimit = propertiesValue.limit();

            decode:
            for (int decodeProgress = decodeOffset; decodeProgress < decodeLimit; )
            {
                final MqttPropertyFW mqttProperty = mqttPropertyRO.tryWrap(decodeBuffer, decodeProgress, decodeLimit);
                if (mqttProperty == null)
                {
                    reasonCode = MALFORMED_PACKET;
                    break decode;
                }

                switch (mqttProperty.kind())
                {
                case KIND_SESSION_EXPIRY:
                    reasonCode = PROTOCOL_ERROR;
                    break decode;
                case KIND_REASON_STRING:
                    if (isSetDisconnectReasonString(decodablePropertyMask))
                    {
                        reasonCode = PROTOCOL_ERROR;
                        break decode;
                    }
                    this.decodablePropertyMask |= DISCONNECT_REASON_STRING_MASK;
                    break;
                case KIND_SERVER_REFERENCE:
                    if (isSetDisconnectServerReference(decodablePropertyMask))
                    {
                        reasonCode = PROTOCOL_ERROR;
                        break decode;
                    }
                    this.decodablePropertyMask |= DISCONNECT_SERVER_REFERENCE_MASK;
                    break;
                case KIND_USER_PROPERTY:
                    break;
                default:
                    reasonCode = MALFORMED_PACKET;
                    break decode;
                }

                decodeProgress = mqttProperty.limit();
            }

            return reasonCode;
        }

        private void onDecodeError(
            long traceId,
            long authorization,
            int reasonCode)
        {
            cleanupStreamsUsingAbort(traceId, authorization);

            if (connectAcked && reasonCode != RETAIN_NOT_SUPPORTED)
            {
                doEncodeDisconnect(traceId, authorization, reasonCode);
            }

            doNetworkEnd(traceId, authorization);
        }

        private void doNetworkBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            if (!StreamState.initialOpening(state))
            {
                state = StreamState.openingInitial(state);

                assert encodeCredit == null;
                this.encodeCredit = context.supplyCredit(replyId, encodeBudgetId);

                Flyweight extension = EMPTY_OCTETS;

                if (serverHost != null)
                {
                    extension = proxyBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                        .typeId(proxyTypeId)
                        .address(a -> a.inet(i -> i.protocol(p -> p.set(STREAM))
                                                   .source("0.0.0.0")
                                                   .destination(serverHost)
                                                   .sourcePort(0)
                                                   .destinationPort(serverPort)))
                        .infos(ii -> ii.item(i -> i.authority(serverHost)))
                        .build();
                }

                network = newStream(this::onNetwork, originId, routedId, initialId, initialSeq, initialAck,
                    state,
                    initialMax, traceId, authorization, affinity, extension);
            }
        }

        private void doNetworkData(
            long traceId,
            long authorization,
            long budgetId,
            Flyweight flyweight)
        {
            doNetworkData(traceId, authorization, budgetId, flyweight.buffer(), flyweight.offset(), flyweight.limit());
        }

        private void doNetworkData(
            long traceId,
            long authorization,
            long budgetId,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            if (encodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx encodeBuffer = bufferPool.buffer(encodeSlot);
                encodeBuffer.putBytes(encodeSlotOffset, buffer, offset, limit - offset);
                encodeSlotOffset += limit - offset;
                encodeSlotTraceId = traceId;

                buffer = encodeBuffer;
                offset = 0;
                limit = encodeSlotOffset;
            }

            encodeNetwork(traceId, authorization, budgetId, buffer, offset, limit);
        }

        private void doNetworkEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                cleanupEncodeSlot();

                doEnd(network, originId, routedId, initialId, encodeSeq, encodeAck, state, encodeMax,
                    traceId, authorization, EMPTY_OCTETS);
            }
        }

        private void doNetworkAbort(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                cleanupEncodeSlot();

                doAbort(network, originId, routedId, initialId, encodeSeq, encodeAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), encodeMax,
                    traceId, authorization, EMPTY_OCTETS);
            }
        }

        private void doNetworkReset(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                cleanupDecodeSlot();

                doReset(network, originId, routedId, initialId, decodeSeq, decodeAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), decodeMax,
                    traceId, authorization, EMPTY_OCTETS);
            }
        }

        private void doNetworkWindow(
            long traceId,
            long authorization,
            int padding,
            long budgetId)
        {
            doNetworkWindow(traceId, authorization, padding, budgetId, decodeSlotReserved, decodeMax);
        }

        private void doNetworkWindow(
            long traceId,
            long authorization,
            int padding,
            long budgetId,
            int minReplyNoAck,
            int minReplyMax)
        {
            final long newReplyAck = Math.max(decodeSeq - minReplyNoAck, decodeAck);

            if (newReplyAck > decodeAck || minReplyMax > decodeMax || !StreamState.replyOpened(state))
            {
                decodeAck = newReplyAck;
                assert decodeAck <= decodeSeq;

                decodeMax = minReplyMax;

                state = StreamState.openReply(state);

                doWindow(network, originId, routedId, replyId, decodeSeq, decodeAck, state, decodeMax,
                    traceId, authorization, budgetId, padding);
            }
        }

        private void doEncodePublish(
            long traceId,
            long authorization,
            int flags,
            OctetsFW payload,
            OctetsFW extension,
            String topic,
            int topicLength,
            MqttPublishStream stream,
            long sequence)
        {
            if (hasInit(flags))
            {
                final MqttDataExFW mqttDataEx = extension.get(mqttPublishDataExRO::tryWrap);
                final int payloadSize = payload.sizeof();

                assert mqttDataEx.kind() == MqttBeginExFW.KIND_PUBLISH;
                final MqttPublishDataExFW mqttPublishDataEx = mqttDataEx.publish();

                final int deferred = mqttPublishDataEx.deferred();
                final int expiryInterval = mqttPublishDataEx.expiryInterval();
                final String16FW contentType = mqttPublishDataEx.contentType();
                final String16FW responseTopic = mqttPublishDataEx.responseTopic();
                final MqttBinaryFW correlation = mqttPublishDataEx.correlation();
                final MqttPayloadFormatFW format = mqttPublishDataEx.format();
                final Array32FW<io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttUserPropertyFW> properties =
                    mqttPublishDataEx.properties();

                AtomicInteger propertiesSize = new AtomicInteger();

                final int publishFlags = mqttPublishDataEx.flags();
                final int qos = mqttPublishDataEx.qos();

                final int publishNetworkTypeAndFlags = PUBLISH_TYPE << 4 |
                    calculatePublishNetworkFlags(PUBLISH_TYPE << 4 | publishFlags, qos);

                if (expiryInterval != -1)
                {
                    mqttPropertyRW.wrap(propertyBuffer, propertiesSize.get(), propertyBuffer.capacity())
                        .expiryInterval(expiryInterval)
                        .build();
                    propertiesSize.set(mqttPropertyRW.limit());
                }

                if (contentType.value() != null)
                {
                    mqttPropertyRW.wrap(propertyBuffer, propertiesSize.get(), propertyBuffer.capacity())
                        .contentType(contentType.asString())
                        .build();
                    propertiesSize.set(mqttPropertyRW.limit());
                }

                if (!format.get().equals(MqttPayloadFormat.NONE))
                {
                    mqttPropertyRW.wrap(propertyBuffer, propertiesSize.get(), propertyBuffer.capacity())
                        .payloadFormat((byte) mqttPublishDataEx.format().get().ordinal())
                        .build();
                    propertiesSize.set(mqttPropertyRW.limit());
                }

                if (responseTopic.value() != null)
                {
                    mqttPropertyRW.wrap(propertyBuffer, propertiesSize.get(), propertyBuffer.capacity())
                        .responseTopic(responseTopic.asString())
                        .build();
                    propertiesSize.set(mqttPropertyRW.limit());
                }

                if (correlation.length() != -1)
                {
                    mqttPropertyRW.wrap(propertyBuffer, propertiesSize.get(), propertyBuffer.capacity())
                        .correlationData(a -> a.bytes(correlation.bytes()))
                        .build();
                    propertiesSize.set(mqttPropertyRW.limit());
                }

                properties.forEach(p ->
                {
                    mqttPropertyRW.wrap(propertyBuffer, propertiesSize.get(), propertyBuffer.capacity())
                        .userProperty(c -> c.key(p.key()).value(p.value()))
                        .build();
                    propertiesSize.set(mqttPropertyRW.limit());
                });

                final int propertiesSize0 = propertiesSize.get();
                final PendingPublish pending = qos == MqttQoS.AT_MOST_ONCE.value()
                    ? null
                    : new PendingPublish(stream, mqttPublishDataEx.packetId(), sequence, qos);
                final int packetId = pending == null ? MqttPacketIds.NO_PACKET_ID : packetIds.allocate(pending);

                if (pending != null && packetId == MqttPacketIds.NO_PACKET_ID)
                {
                    stream.cleanupAbort(traceId, authorization);
                }
                else
                {
                    final Flyweight publish = pending == null
                        ? mqttPublishV5RW.wrap(writeBuffer, DataFW.FIELD_OFFSET_PAYLOAD, writeBuffer.capacity())
                            .typeAndFlags(publishNetworkTypeAndFlags)
                            .remainingLength(2 + topicLength + Varuint32FW.sizeof(propertiesSize0) + propertiesSize0 +
                                payloadSize + deferred)
                            .topicName(topic)
                            .properties(p -> p.length(propertiesSize0)
                                .value(propertyBuffer, 0, propertiesSize0))
                            .build()
                        : mqttPublishQosV5RW.wrap(writeBuffer, DataFW.FIELD_OFFSET_PAYLOAD, writeBuffer.capacity())
                            .typeAndFlags(publishNetworkTypeAndFlags)
                            .remainingLength(4 + topicLength + Varuint32FW.sizeof(propertiesSize0) + propertiesSize0 +
                                payloadSize + deferred)
                            .topicName(topic)
                            .packetId(packetId)
                            .properties(p -> p.length(propertiesSize0)
                                .value(propertyBuffer, 0, propertiesSize0))
                            .build();

                    if (pending != null)
                    {
                        stream.pendingPublishes.add(pending);
                    }

                    int limit = DataFW.FIELD_OFFSET_PAYLOAD + publish.sizeof();
                    writeBuffer.putBytes(limit, payload.buffer(), payload.offset(), payload.sizeof());
                    limit += payload.sizeof();
                    doNetworkData(traceId, authorization, 0L, writeBuffer, DataFW.FIELD_OFFSET_PAYLOAD, limit);
                }
            }
            else
            {
                doNetworkData(traceId, authorization, 0L, payload);
            }
        }

        private int calculatePublishNetworkFlags(int applicationTypeAndFlags, int qos)
        {
            int flags = 0;

            if ((applicationTypeAndFlags & RETAIN_FLAG) != 0)
            {
                flags |= RETAIN_MASK;
            }

            if (qos == MqttQoS.AT_LEAST_ONCE.value())
            {
                flags |= PUBLISH_QOS1_MASK;
            }
            else if (qos == MqttQoS.EXACTLY_ONCE.value())
            {
                flags |= PUBLISH_QOS2_MASK;
            }
            return flags;
        }

        private void doEncodeConnect(
            long traceId,
            long authorization,
            String clientId,
            int flags,
            int sessionExpiry,
            MqttWillMessageFW willMessage,
            OctetsFW willPayload)
        {
            int propertiesSize = 0;

            MqttPropertyFW mqttProperty;

            //TODO: remove this once we support large messages
            mqttProperty = mqttPropertyRW.wrap(propertyBuffer, propertiesSize, propertyBuffer.capacity())
                .maximumPacketSize(maximumPacketSize)
                .build();
            propertiesSize = mqttProperty.limit();

            if (sessionExpiry != 0)
            {
                mqttProperty = mqttPropertyRW.wrap(propertyBuffer, propertiesSize, propertyBuffer.capacity())
                    .sessionExpiry(sessionExpiry)
                    .build();
                propertiesSize = mqttProperty.limit();
            }

            if (topicAliasMaximumLimit > 0)
            {
                mqttProperty = mqttPropertyRW.wrap(propertyBuffer, propertiesSize, propertyBuffer.capacity())
                    .topicAliasMaximum(topicAliasMaximumLimit)
                    .build();
                propertiesSize = mqttProperty.limit();
            }
            MqttWillV5FW will = null;
            int connectPayloadProgress = 0;
            if (willMessage != null)
            {
                final int expiryInterval = willMessage.expiryInterval();
                final String16FW contentType = willMessage.contentType();
                final String16FW responseTopic = willMessage.responseTopic();
                final MqttBinaryFW correlation = willMessage.correlation();
                final MqttPayloadFormatFW format = willMessage.format();
                final Array32FW<io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttUserPropertyFW> properties =
                    willMessage.properties();

                AtomicInteger willPropertiesSize = new AtomicInteger();
                if (expiryInterval != -1)
                {
                    mqttWillPropertyRW.wrap(willPropertyBuffer, willPropertiesSize.get(), willPropertyBuffer.capacity())
                        .expiryInterval(expiryInterval)
                        .build();
                    willPropertiesSize.set(mqttWillPropertyRW.limit());
                }

                if (contentType.value() != null)
                {
                    mqttWillPropertyRW.wrap(willPropertyBuffer, willPropertiesSize.get(), willPropertyBuffer.capacity())
                        .contentType(contentType.asString())
                        .build();
                    willPropertiesSize.set(mqttWillPropertyRW.limit());
                }

                if (!format.get().equals(MqttPayloadFormat.NONE))
                {
                    mqttWillPropertyRW.wrap(willPropertyBuffer, willPropertiesSize.get(), willPropertyBuffer.capacity())
                        .payloadFormat((byte) format.get().ordinal())
                        .build();
                    willPropertiesSize.set(mqttWillPropertyRW.limit());
                }

                if (responseTopic.value() != null)
                {
                    mqttWillPropertyRW.wrap(willPropertyBuffer, willPropertiesSize.get(), willPropertyBuffer.capacity())
                        .responseTopic(responseTopic.asString())
                        .build();
                    willPropertiesSize.set(mqttWillPropertyRW.limit());
                }

                if (correlation.length() != -1)
                {
                    mqttWillPropertyRW.wrap(willPropertyBuffer, willPropertiesSize.get(), willPropertyBuffer.capacity())
                        .correlationData(a -> a.bytes(correlation.bytes()))
                        .build();
                    willPropertiesSize.set(mqttWillPropertyRW.limit());
                }

                properties.forEach(p ->
                {
                    mqttWillPropertyRW.wrap(willPropertyBuffer, willPropertiesSize.get(), willPropertyBuffer.capacity())
                        .userProperty(c -> c.key(p.key()).value(p.value()))
                        .build();
                    willPropertiesSize.set(mqttWillPropertyRW.limit());
                });

                will = willMessageRW.wrap(connectPayloadBuffer, 0, connectPayloadBuffer.capacity())
                    .properties(p -> p.length(willPropertiesSize.get())
                        .value(willPropertyBuffer, 0, willPropertiesSize.get()))
                    .topic(willMessage.topic())
                    .payloadSize(willMessage.payloadSize())
                    .build();

                connectPayloadBuffer.putBytes(will.limit(), willPayload.buffer(), willPayload.offset(), willPayload.limit());
                connectPayloadProgress = willPayload.limit();
            }

            int credentialsSize = 0;
            if (guard != null)
            {
                Flyweight credentials = EMPTY_OCTETS;
                String credentials0 = this.credentials.apply(guard.credentials(authorization));
                if (this.authField.equals(MqttConnectProperty.USERNAME))
                {
                    flags |= USERNAME_MASK;
                    credentials = new String16FW(credentials0, BIG_ENDIAN);
                    credentialsSize = credentials.sizeof();
                }
                else if (this.authField.equals(MqttConnectProperty.PASSWORD))
                {
                    flags |= PASSWORD_MASK;
                    credentials = passwordRW.wrap(passwordBuffer, 0, passwordBuffer.capacity())
                        .bytes(b -> b.set(credentials0.getBytes(StandardCharsets.UTF_8))).build();
                    credentialsSize = credentials.sizeof();
                }

                connectPayloadBuffer
                    .putBytes(connectPayloadProgress, credentials.buffer(), credentials.offset(), credentials.limit());
            }

            final int propertiesSize0 = propertiesSize;
            final int willSize = will != null ? will.sizeof() + willPayload.sizeof() : 0;
            flags |= will != null ? (WILL_FLAG_MASK | ((willMessage.flags() & RETAIN_MASK) != 0 ? WILL_RETAIN_MASK : 0)) : 0;

            final MqttConnectV5FW connect =
                mqttConnectV5RW.wrap(writeBuffer, FIELD_OFFSET_PAYLOAD, writeBuffer.capacity())
                    .typeAndFlags(0x10)
                    .remainingLength(10 + Varuint32FW.sizeof(propertiesSize0) + propertiesSize0 + clientId.length() + 2 +
                        willSize + credentialsSize)
                    .protocolName(MQTT_PROTOCOL_NAME)
                    .protocolVersion(MQTT_PROTOCOL_VERSION)
                    .flags(flags)
                    .keepAlive((int) MILLISECONDS.toSeconds(keepAliveMillis))
                    .properties(p -> p.length(propertiesSize0)
                        .value(propertyBuffer, 0, propertiesSize0))
                    .clientId(clientId)
                    .build();

            doNetworkData(traceId, authorization, 0L, connect);
            if (will != null || guard != null)
            {
                doNetworkData(traceId, authorization, 0L, connectPayloadBuffer, 0, willSize + credentialsSize);
            }
        }

        private void doEncodeSubscribe(
            long traceId,
            long authorization,
            List<Subscription> subscriptions,
            int packetId)
        {
            int propertiesSize = 0;

            MqttPropertyFW mqttProperty;

            final int subscriptionId = subscriptions.get(0).id;
            if (subscriptionId != 0)
            {
                mqttProperty = mqttPropertyRW.wrap(propertyBuffer, propertiesSize, propertyBuffer.capacity())
                    .subscriptionId(i -> i.set(subscriptionId))
                    .build();
                propertiesSize = mqttProperty.limit();
            }

            final int propertiesSize0 = propertiesSize;

            final MutableDirectBufferEx encodeBuffer = payloadBuffer;
            final int encodeOffset = 0;
            final int encodeLimit = payloadBuffer.capacity();

            int encodeProgress = encodeOffset;

            for (Subscription s : subscriptions)
            {
                final int flags = calculateSubscribeFlags(s.flags) | (s.qos & SUBSCRIBE_QOS_MASK);
                final MqttSubscribePayloadFW subscribePayload =
                    mqttSubscribePayloadRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                        .filter(s.filter)
                        .options(flags)
                        .build();
                encodeProgress = subscribePayload.limit();
            }

            final OctetsFW encodePayload = octetsRO.wrap(encodeBuffer, encodeOffset, encodeProgress);
            final MqttSubscribeV5FW subscribe =
                mqttSubscribeV5RW.wrap(writeBuffer, FIELD_OFFSET_PAYLOAD, writeBuffer.capacity())
                    .typeAndFlags(0x82)
                    .remainingLength(2 + Varuint32FW.sizeof(propertiesSize0) + propertiesSize0 + encodePayload.sizeof())
                    .packetId(packetId)
                    .properties(p -> p.length(propertiesSize0)
                        .value(propertyBuffer, 0, propertiesSize0))
                    .payload(encodePayload)
                    .build();

            sessionStream.unAckedSubscriptionsByPacketId.put(packetId, subscriptions);
            doNetworkData(traceId, authorization, 0L, subscribe);
        }

        private void doEncodeUnsubscribe(
            long traceId,
            long authorization,
            List<Subscription> subscriptions,
            int packetId)
        {
            final MutableDirectBufferEx encodeBuffer = payloadBuffer;
            final int encodeOffset = 0;
            final int encodeLimit = payloadBuffer.capacity();

            int encodeProgress = encodeOffset;

            for (Subscription s : subscriptions)
            {
                final MqttUnsubscribePayloadFW unsubscribePayload =
                    mqttUnsubscribePayloadRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                        .filter(s.filter)
                        .build();
                encodeProgress = unsubscribePayload.limit();
            }

            final OctetsFW encodePayload = octetsRO.wrap(encodeBuffer, encodeOffset, encodeProgress);
            final MqttUnsubscribeV5FW unsubscribe =
                mqttUnsubscribeV5RW.wrap(writeBuffer, FIELD_OFFSET_PAYLOAD, writeBuffer.capacity())
                    .typeAndFlags(0xa2)
                    .remainingLength(3 + encodePayload.sizeof())
                    .packetId(packetId)
                    .properties(p -> p.length(0)
                        .value(propertyBuffer, 0, 0))
                    .payload(encodePayload)
                    .build();

            sessionStream.unAckedSubscriptionsByPacketId.put(packetId, subscriptions);
            doNetworkData(traceId, authorization, 0L, unsubscribe);
        }

        private void doEncodeAck(
            long traceId,
            long authorization,
            int typeAndFlags,
            int packetId,
            int reasonCode)
        {
            final MqttAckV5FW ack =
                mqttAckV5RW.wrap(writeBuffer, FIELD_OFFSET_PAYLOAD, writeBuffer.capacity())
                    .typeAndFlags(typeAndFlags)
                    .remainingLength(4)
                    .packetId(packetId)
                    .reasonCode(reasonCode)
                    .properties(p -> p.length(0)
                        .value(propertyBuffer, 0, 0))
                    .build();

            doNetworkData(traceId, authorization, 0L, ack);
        }

        private void doEncodePingReq(
            long traceId,
            long authorization)
        {
            final MqttPingReqFW pingReq =
                mqttPingReqRW.wrap(writeBuffer, FIELD_OFFSET_PAYLOAD, writeBuffer.capacity())
                    .typeAndFlags(0xc0)
                    .remainingLength(0x00)
                    .build();

            doNetworkData(traceId, authorization, 0L, pingReq);
            doSignalPingRespTimeout(traceId);
        }

        private void doEncodeDisconnect(
            long traceId,
            long authorization,
            int reasonCode)
        {
            doEncodeDisconnect(traceId, authorization, reasonCode, NO_DISCONNECT_SESSION_EXPIRY);
        }

        private void doEncodeDisconnect(
            long traceId,
            long authorization,
            int reasonCode,
            long sessionExpiry)
        {
            int propertiesSize = 0;

            if (sessionExpiry != NO_DISCONNECT_SESSION_EXPIRY)
            {
                final MqttPropertyFW mqttProperty = mqttPropertyRW.wrap(propertyBuffer, propertiesSize, propertyBuffer.capacity())
                    .sessionExpiry((int) sessionExpiry)
                    .build();
                propertiesSize = mqttProperty.limit();
            }

            final int propertySize0 = propertiesSize;
            final MqttDisconnectV5FW disconnect =
                mqttDisconnectV5RW.wrap(writeBuffer, FIELD_OFFSET_PAYLOAD, writeBuffer.capacity())
                    .typeAndFlags(0xe0)
                    .remainingLength(1 + Varuint32FW.sizeof(propertySize0) + propertySize0)
                    .reasonCode(reasonCode & 0xff)
                    .properties(p -> p.length(propertySize0)
                        .value(propertyBuffer, 0, propertySize0))
                    .build();

            doNetworkData(traceId, authorization, 0L, disconnect);
        }

        private void encodeNetwork(
            long traceId,
            long authorization,
            long budgetId,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            final int maxLength = limit - offset;
            final int encodeWin = encodeMax - (int) (encodeSeq - encodeAck + encodeSlotOffset);
            final int length = Math.min(maxLength, Math.max(encodeWin - encodePad, 0));

            if (length > 0)
            {
                final int reserved = length + encodePad;

                doData(network, originId, routedId, initialId, encodeSeq, encodeAck, state, encodeMax,
                    traceId, authorization, budgetId, reserved, buffer, offset, length, EMPTY_OCTETS);

                encodeSeq += reserved;

                assert encodeSeq <= encodeAck + encodeMax :
                    String.format("%d <= %d + %d", encodeSeq, encodeAck, encodeMax);
            }

            final int remaining = maxLength - length;
            if (remaining > 0)
            {
                if (encodeSlot == NO_SLOT)
                {
                    encodeSlot = bufferPool.acquire(replyId);
                    assert encodeSlotOffset == 0;
                }

                if (encodeSlot == NO_SLOT)
                {
                    cleanupNetwork(traceId, authorization);
                }
                else
                {
                    final MutableDirectBufferEx encodeBuffer = bufferPool.buffer(encodeSlot);
                    encodeBuffer.putBytes(0, buffer, offset + length, remaining);
                    encodeSlotOffset = remaining;
                }
            }
            else
            {
                cleanupEncodeSlot();

                if (publishStreams.isEmpty() && subscribeStreams.isEmpty() && sharedSubscribeStreams.isEmpty() &&
                    decoder == decodeIgnoreAll)
                {
                    doNetworkEnd(traceId, authorization);
                }
            }
        }

        private void decodeNetwork(
            long traceId)
        {
            if (decodeSlot != NO_SLOT)
            {
                final long authorization = 0L; // TODO;
                final long budgetId = 0L; // TODO

                final DirectBufferEx buffer = bufferPool.buffer(decodeSlot);
                final int offset = 0;
                final int limit = decodeSlotOffset;
                final int reserved = decodeSlotReserved;

                decodeNetwork(traceId, authorization, budgetId, reserved, buffer, offset, limit);
            }
        }

        private void decodeNetwork(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            MqttClientDecoder previous = null;
            int progress = offset;
            while (progress <= limit && previous != decoder)
            {
                previous = decoder;
                progress = decoder.decode(this, traceId, authorization, budgetId, buffer, progress, limit);
            }

            if (progress < limit)
            {
                if (decodeSlot == NO_SLOT)
                {
                    decodeSlot = bufferPool.acquire(initialId);
                }

                if (decodeSlot == NO_SLOT)
                {
                    cleanupNetwork(traceId, authorization);
                }
                else
                {
                    final MutableDirectBufferEx slotBuffer = bufferPool.buffer(decodeSlot);
                    slotBuffer.putBytes(0, buffer, progress, limit - progress);
                    decodeSlotOffset = limit - progress;
                    decodeSlotReserved = (int) ((long) reserved * (limit - progress) / (limit - offset));
                }
            }
            else
            {
                cleanupDecodeSlot();

                if (StreamState.initialClosing(state))
                {
                    state = StreamState.closeInitial(state);
                    cleanupStreamsUsingAbort(traceId, authorization);
                    doNetworkEnd(traceId, authorization);
                }
            }

            if (!StreamState.initialClosed(state))
            {
                doNetworkWindow(traceId, authorization, 0, budgetId, decodeSlotReserved, decodeMax);
            }
        }

        private void cleanupNetwork(
            long traceId,
            long authorization)
        {
            cleanupStreamsUsingAbort(traceId, authorization);

            doNetworkReset(traceId, authorization);
            doNetworkAbort(traceId, authorization);
        }

        private void  cleanupStreamsUsingAbort(
            long traceId,
            long authorization)
        {
            publishStreams.forEach(s -> s.cleanupAbort(traceId, authorization));
            subscribeStreams.values().forEach(s -> s.cleanupAbort(traceId, authorization));
            sharedSubscribeStreams.values().forEach(s -> s.cleanupAbort(traceId, authorization));
            if (sessionStream != null)
            {
                sessionStream.cleanupAbort(traceId, authorization);
            }
        }

        private void closeStreams(
            long traceId,
            long authorization)
        {
            publishStreams.forEach(s -> s.doPublishEnd(traceId, authorization));
            subscribeStreams.values().forEach(s -> s.doSubscribeEnd(traceId, authorization));
            sharedSubscribeStreams.values().forEach(s -> s.doSubscribeEnd(traceId, authorization));
            if (sessionStream != null)
            {
                sessionStream.cleanupEnd(traceId, authorization);
            }
        }

        private void cleanupDecodeSlot()
        {
            if (decodeSlot != NO_SLOT)
            {
                bufferPool.release(decodeSlot);
                decodeSlot = NO_SLOT;
                decodeSlotOffset = 0;
                decodeSlotReserved = 0;
            }
        }

        private void cleanupEncodeSlot()
        {
            if (encodeSlot != NO_SLOT)
            {
                bufferPool.release(encodeSlot);
                encodeSlot = NO_SLOT;
                encodeSlotOffset = 0;
                encodeSlotTraceId = 0;
            }
        }

        private void doSignalKeepAliveTimeout(
            long traceId)
        {
            if (keepAliveMillis > 0)
            {
                keepAliveTimeoutAt = clock.millis() + keepAliveMillis;

                if (keepAliveTimeoutId == NO_CANCEL_ID)
                {
                    keepAliveTimeoutId =
                        signaler.signalAt(keepAliveTimeoutAt, originId, routedId, initialId, traceId,
                            KEEP_ALIVE_TIMEOUT_SIGNAL, 0);
                }
            }
        }

        private void doSignalConnackTimeout(
            long traceId)
        {
            connackTimeoutAt = clock.millis() + connackTimeoutMillis;

            if (connackTimeoutId == NO_CANCEL_ID)
            {
                connackTimeoutId = signaler.signalAt(connackTimeoutAt, originId, routedId, initialId, traceId,
                    CONNACK_TIMEOUT_SIGNAL, 0);
            }
        }

        private void doSignalPingRespTimeout(
            long traceId)
        {
            pingRespTimeoutAt = clock.millis() + pingRespTimeoutMillis;

            if (pingRespTimeoutId == NO_CANCEL_ID)
            {
                pingRespTimeoutId =
                    signaler.signalAt(pingRespTimeoutAt, originId, routedId, initialId, traceId,
                        PINGRESP_TIMEOUT_SIGNAL, 0);
            }
        }

        private void doCancelPingRespTimeout()
        {
            if (pingRespTimeoutId != NO_CANCEL_ID)
            {
                signaler.cancel(pingRespTimeoutId);
                pingRespTimeoutId = NO_CANCEL_ID;
            }
        }

        private int calculateSubscribeFlags(
            int options)
        {
            int flags = 0;
            if ((options & SEND_RETAINED_FLAG) == 0)
            {
                flags |= DO_NOT_SEND_RETAINED_MASK;
            }

            if ((options & RETAIN_AS_PUBLISHED_FLAG) != 0)
            {
                flags |= RETAIN_AS_PUBLISHED_MASK;
            }

            if ((options & NO_LOCAL_FLAG) != 0)
            {
                flags |= NO_LOCAL_FLAG_MASK;
            }

            return flags;
        }

        private int resolveSubscriptionId(
            String filter)
        {
            return sessionStream.subscriptions.stream()
                .filter(s -> s.filter.equals(filter))
                .mapToInt(s -> s.id)
                .findFirst()
                .orElse(0);
        }

        private boolean existStreamForId(
            int subscriptionId)
        {
            return sessionStream.subscriptions.stream().anyMatch(s -> s.id == subscriptionId);
        }

        private boolean existStreamForTopic(
            String topic)
        {
            boolean match = sessionStream.subscriptions.stream().anyMatch(s -> topicMatches(s.pattern(), topic));

            if (!match)
            {
                match = sessionStream.unAckedSubscriptionsByPacketId.values().stream().anyMatch(ss ->
                    ss.stream().anyMatch(s -> topicMatches(s.pattern(), topic)));
            }

            return match;
        }

        private int nextPacketId()
        {
            return packetIds.allocate(sessionStream);
        }
    }

    private final class MqttSessionStream
    {
        private final MqttClient client;
        private final List<Subscription> subscriptions;
        private final Int2ObjectHashMap<List<Subscription>> unAckedSubscriptionsByPacketId;
        private MessageConsumer application;

        private long originId;
        private long routedId;
        private long initialId;
        private long replyId;
        private long budgetId;

        private BudgetDebit debit;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private int initialPad;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private long replyBud;
        private int replyPad;
        private int state;

        MqttSessionStream(
            MqttClient client,
            MessageConsumer application,
            long originId,
            long routedId,
            long initialId)
        {
            this.client = client;
            this.application = application;
            this.subscriptions = new ArrayList<>();
            this.unAckedSubscriptionsByPacketId = new Int2ObjectHashMap<>();
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
        }

        private void onSession(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onSessionBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onSessionData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onSessionEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onSessionAbort(abort);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onSessionWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onSessionReset(reset);
                break;
            }
        }

        private void onSessionWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();
            final long authorization = window.authorization();
            final long budgetId = window.budgetId();
            final int padding = window.padding();
            final boolean wasOpen = StreamState.replyOpened(state);

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

            replyAck = acknowledge;
            replyMax = maximum;
            replyBud = budgetId;
            replyPad = padding;
            state = StreamState.openReply(state);

            assert initialAck <= initialSeq;

            if (budgetId != 0L && debit == null)
            {
                debit = context.supplyDebit(initialId, budgetId, client::decodeNetwork);
            }

            if (StreamState.initialClosing(state) && !StreamState.initialClosed(state))
            {
                doSessionEnd(traceId, authorization);
            }

            if (!wasOpen)
            {
                doSessionData(traceId, authorization, 0, EMPTY_OCTETS, EMPTY_OCTETS);
            }
        }

        private void onSessionReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final long authorization = reset.authorization();

            state = StreamState.closeReply(state);

            client.doNetworkReset(traceId, authorization);
        }

        private void onSessionBegin(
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
            assert sequence >= initialSeq;
            assert acknowledge >= initialAck;

            initialSeq = sequence;
            initialAck = acknowledge;
            initialMax = maximum;
            state = StreamState.openingInitial(state);

            client.doNetworkBegin(traceId, authorization, affinity);

            final MqttBeginExFW mqttBeginEx = extension.get(mqttBeginExRO::tryWrap);

            assert mqttBeginEx.kind() == MqttBeginExFW.KIND_SESSION;
            final MqttSessionBeginExFW mqttSessionBeginEx = mqttBeginEx.session();

            client.clientId = mqttSessionBeginEx.clientId().asString();
            client.flags = mqttSessionBeginEx.flags();
            client.sessionExpiry = mqttSessionBeginEx.expiry();

            if (!isSetWillFlag(mqttSessionBeginEx.flags()))
            {
                client.doEncodeConnect(traceId, authorization, client.clientId, client.flags, client.sessionExpiry, null, null);
                client.doSignalConnackTimeout(traceId);
            }
            doSessionWindow(traceId, authorization, client.encodeSlotOffset, encodeBudgetMax);
        }

        private void onSessionData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final int reserved = data.reserved();
            final long authorization = data.authorization();
            final OctetsFW payload = data.payload();
            final OctetsFW extension = data.extension();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            initialSeq = sequence + reserved;
            client.encodeSharedBudget -= reserved;

            assert initialAck <= initialSeq;

            if (initialSeq > initialAck + initialMax)
            {
                doSessionReset(traceId, authorization);
                client.doNetworkAbort(traceId, authorization);
            }
            else
            {
                final ExtensionFW dataEx = extension.get(extensionRO::tryWrap);
                final MqttDataExFW mqttDataEx =
                    dataEx != null && dataEx.typeId() == mqttTypeId ? extension.get(mqttDataExRO::tryWrap) : null;
                final MqttSessionDataExFW mqttSessionDataEx =
                    mqttDataEx != null && mqttDataEx.kind() == MqttDataExFW.KIND_SESSION ? mqttDataEx.session() : null;

                final DirectBufferEx buffer = payload.buffer();
                final int offset = payload.offset();
                final int limit = payload.limit();

                if (mqttSessionDataEx != null)
                {
                    switch (mqttSessionDataEx.kind().get())
                    {
                    case WILL:
                        onSessionWillData(traceId, authorization, buffer, offset, limit);
                        break;
                    case STATE:
                        onSessionStateData(traceId, authorization, buffer, offset, limit);
                        break;
                    }
                }
            }
        }

        private void onSessionWillData(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            MqttWillMessageFW willMessage = mqttWillMessageRO.tryWrap(buffer, offset, limit);
            final OctetsFW willPayload = payloadRO.wrap(buffer, willMessage.limit(), limit);
            client.doEncodeConnect(traceId, authorization, client.clientId, client.flags,
                client.sessionExpiry, willMessage, willPayload);
            client.doSignalConnackTimeout(traceId);
        }

        private void onSessionStateData(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            final List<Subscription> newSubscribeState = new ArrayList<>();
            final MqttSessionStateFW sessionState = mqttSessionStateRO.tryWrap(buffer, offset, limit);

            if (sessionState != null)
            {
                switch (sessionState.kind())
                {
                case V1:
                    sessionState.sessionStateV1().subscriptions().forEach(filter ->
                        newSubscribeState.add(new Subscription().withFilter(null, filter.pattern().asString(),
                            (int) filter.subscriptionId(), filter.qos(), filter.flags())));
                    break;
                case V2:
                    sessionState.sessionStateV2().subscriptions().forEach(filter ->
                        newSubscribeState.add(new Subscription().withFilter(null, filter.pattern().asString(),
                            (int) filter.subscriptionId(), filter.qos(), filter.flags())));
                    break;
                case V3:
                    sessionState.sessionStateV3().subscriptions().forEach(filter ->
                        newSubscribeState.add(new Subscription().withFilter(filter.shareName().asString(),
                            filter.pattern().asString(), (int) filter.subscriptionId(), filter.qos(), filter.flags())));
                    break;
                }

                final List<Subscription> newSubscriptions = newSubscribeState.stream()
                    .filter(s -> !subscriptions.contains(s))
                    .collect(Collectors.toList());

                final List<Subscription> oldSubscriptions = subscriptions.stream()
                    .filter(s -> newSubscribeState.stream().noneMatch(n -> n.filter.equals(s.filter)))
                    .collect(Collectors.toList());
                final int packetId = client.nextPacketId();

                if (newSubscriptions.size() > 0)
                {
                    client.doEncodeSubscribe(traceId, authorization, newSubscriptions, packetId);
                }
                if (oldSubscriptions.size() > 0)
                {
                    client.doEncodeUnsubscribe(traceId, authorization, oldSubscriptions, packetId);
                }
                subscriptions.removeIf(s -> newSubscriptions.stream().anyMatch(n -> n.filter.equals(s.filter)));
                subscriptions.removeAll(oldSubscriptions);
                subscriptions.addAll(newSubscriptions);
            }
        }

        private void onSessionEnd(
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

            final MqttEndExFW mqttEndEx = end.extension().get(mqttEndExRO::tryWrap);
            final long disconnectSessionExpiry = mqttEndEx != null && client.sessionExpiry != 0
                ? Integer.toUnsignedLong(mqttEndEx.expiry())
                : NO_DISCONNECT_SESSION_EXPIRY;

            client.doEncodeDisconnect(traceId, authorization, SUCCESS, disconnectSessionExpiry);
            client.doNetworkEnd(traceId, authorization);

            doSessionEnd(traceId, authorization);
        }

        private void onSessionAbort(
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

            client.doNetworkAbort(traceId, authorization);
        }

        private void doSessionData(
            long traceId,
            long authorization,
            int reserved,
            Flyweight dataEx,
            Flyweight payload)
        {
            final DirectBufferEx buffer = payload.buffer();
            final int offset = payload.offset();
            final int limit = payload.limit();
            final int length = limit - offset;

            if (!StreamState.closed(state))
            {
                doData(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, budgetId, reserved, buffer, offset, length, dataEx);

                replySeq += reserved;
                assert replySeq <= replyAck + replyMax;
            }
        }

        private void cleanupAbort(
            long traceId,
            long authorization)
        {
            doSessionAbort(traceId, authorization);
            doSessionReset(traceId, authorization);
        }

        private void cleanupEnd(
            long traceId,
            long authorization)
        {
            doSessionEnd(traceId, authorization);
        }

        private void doSessionAbort(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doAbort(application, originId, routedId, replyId, replySeq, replyAck,
                    StreamState.closeReply(StreamState.abortingReply(state)), replyMax,
                    traceId, authorization, EMPTY_OCTETS);
            }
        }

        private void doSessionWindow(
            long traceId,
            long authorization,
            int minInitialNoAck,
            int minInitialMax)
        {
            if (StreamState.replyOpened(client.state))
            {
                final long newInitialAck = Math.max(initialSeq - minInitialNoAck, initialAck);

                if (newInitialAck > initialAck || minInitialMax > initialMax || !StreamState.initialOpened(state))
                {
                    initialAck = newInitialAck;
                    assert initialAck <= initialSeq;

                    initialMax = minInitialMax;

                    doWindow(application, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, client.encodeBudgetId, PUBLISH_FRAMING);
                }
            }
        }

        private void doSessionReset(
            long traceId,
            long authorization,
            int reasonCode)
        {
            if (!StreamState.initialClosed(state))
            {
                Flyweight resetEx = mqttResetExRW
                    .wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(mqttTypeId)
                    .reasonCode(reasonCode)
                    .build();

                state = StreamState.closeInitial(state);

                doReset(application, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax,
                    traceId, authorization, resetEx);
            }
        }

        private void doSessionReset(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doReset(application, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax,
                    traceId, authorization, EMPTY_OCTETS);
            }
        }

        public void doSessionBegin(
            long traceId,
            long authorization,
            long affinity,
            Flyweight extension)
        {
            state = StreamState.openingReply(state);

            doBegin(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, affinity, extension);
        }

        private void doSessionEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doEnd(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, EMPTY_OCTETS);
            }
        }
    }

    private class MqttSubscribeStream
    {
        private final MessageConsumer application;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private long budgetId;

        private MqttClient client;
        private BudgetDebit debit;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private int initialPad;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private int state;
        private List<Subscription> subscriptions;
        private String sharedFilter;

        MqttSubscribeStream(
            MqttClient client,
            MessageConsumer application,
            long originId,
            long routedId,
            long initialId)
        {
            this.client = client;
            this.application = application;
            this.subscriptions = new ArrayList<>();
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
        }

        private void onSubscribe(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onSubscribeBegin(begin);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onSubscribeFlush(flush);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onSubscribeEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onSubscribeAbort(abort);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onSubscribeWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onSubscribeReset(reset);
                break;
            }
        }

        private void onSubscribeBegin(
            BeginFW begin)
        {
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();
            final int maximum = begin.maximum();
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();
            final long affinity = begin.affinity();
            final OctetsFW extension = begin.extension();

            onSubscribeBegin:
            {
                if (client == null)
                {
                    doSubscribeReset(traceId, authorization);
                    break onSubscribeBegin;
                }

                assert acknowledge <= sequence;
                assert sequence >= initialSeq;
                assert acknowledge >= initialAck;

                initialSeq = sequence;
                initialAck = acknowledge;
                initialMax = maximum;
                state = StreamState.openingInitial(state);

                final MqttBeginExFW mqttBeginEx = extension.get(mqttBeginExRO::tryWrap);

                assert mqttBeginEx.kind() == MqttBeginExFW.KIND_SUBSCRIBE;
                final MqttSubscribeBeginExFW mqttSubscribeBeginEx = mqttBeginEx.subscribe();

                final Array32FW<MqttTopicFilterFW> filters = mqttSubscribeBeginEx.filters();

                filters.forEach(filter ->
                {
                    Subscription subscription =
                        new Subscription().withTopicFilter(filter.shareName().asString(), filter.pattern().asString());
                    subscription.filterId = filter.subscriptionId();
                    subscription.id = client.resolveSubscriptionId(subscription.filter);
                    subscription.flags = filter.flags();
                    subscription.qos = filter.qos();
                    subscriptions.add(subscription);
                });

                if (subscriptions.get(0).shared())
                {
                    sharedFilter = subscriptions.get(0).filter;
                    client.sharedSubscribeStreams.put(sharedFilter, this);
                }
                else
                {
                    client.subscribeStreams.put(mqttSubscribeBeginEx.qos(), this);
                }

                doSubscribeBegin(traceId, authorization, affinity);
                doSubscribeWindow(traceId, authorization, client.encodeSlotOffset, encodeBudgetMax);
            }
        }

        private void onSubscribeFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge >= initialAck;

            initialSeq = sequence;

            assert initialAck <= initialSeq;

            final OctetsFW extension = flush.extension();
            final MqttFlushExFW mqttFlushEx = extension.get(mqttFlushExRO::tryWrap);

            assert mqttFlushEx.kind() == MqttFlushExFW.KIND_SUBSCRIBE;
            final MqttSubscribeFlushExFW mqttSubscribeFlushEx = mqttFlushEx.subscribe();

            if (mqttSubscribeFlushEx.packetId() != 0)
            {
                onSubscribeAcknowledge(flush.traceId(), flush.authorization(), mqttSubscribeFlushEx);
            }
            else
            {
                final List<Subscription> newSubscribeState = new ArrayList<>();
                mqttSubscribeFlushEx.filters().forEach(f ->
                {
                    Subscription subscription =
                        new Subscription().withTopicFilter(f.shareName().asString(), f.pattern().asString());
                    subscription.filterId = f.subscriptionId();
                    subscription.id = client.resolveSubscriptionId(subscription.filter);
                    subscription.flags = f.flags();
                    subscription.qos = f.qos();
                    newSubscribeState.add(subscription);
                });

                this.subscriptions = newSubscribeState;

                client.decodeNetwork(flush.traceId());
            }
        }

        private void onSubscribeAcknowledge(
            long traceId,
            long authorization,
            MqttSubscribeFlushExFW mqttSubscribeFlushEx)
        {
            final int qos = mqttSubscribeFlushEx.qos();
            final int packetId = mqttSubscribeFlushEx.packetId();
            final int reasonCode = mqttSubscribeFlushEx.reasonCode();

            if (qos == MqttQoS.AT_LEAST_ONCE.value())
            {
                client.doEncodeAck(traceId, authorization, PUBACK_FIXED_HEADER, packetId, reasonCode);
            }
            else if (isError(reasonCode))
            {
                client.doEncodeAck(traceId, authorization, PUBREC_FIXED_HEADER, packetId, reasonCode);
                client.releaseQos2(packetId);
            }
            else if (mqttSubscribeFlushEx.state() == QOS2_INCOMPLETE_OFFSET_STATE)
            {
                client.doEncodeAck(traceId, authorization, PUBREC_FIXED_HEADER, packetId, reasonCode);
                client.qos2PubrecReasonCodes.put(packetId, reasonCode);
            }
            else
            {
                client.releaseQos2(packetId);
                client.doEncodeAck(traceId, authorization, PUBCOMP_FIXED_HEADER, packetId, reasonCode);
            }
        }

        private boolean subscribes(
            String topic,
            int subscriptionId)
        {
            boolean subscribes = false;

            for (Subscription subscription : subscriptions)
            {
                subscribes |= topicMatches(subscription.pattern(), topic) &&
                    (subscriptionId == 0 || subscription.id == subscriptionId);
            }

            return subscribes;
        }

        private void doSubscribeFlush(
            long traceId,
            long authorization,
            int qos,
            int packetId,
            int offsetState,
            int reasonCode)
        {
            doFlush(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, 0,
                ex -> ex.set((b, o, l) -> mqttFlushExRW.wrap(b, o, l)
                    .typeId(mqttTypeId)
                    .subscribe(subscribeBuilder -> subscribeBuilder
                        .qos(qos)
                        .packetId(packetId)
                        .state(offsetState)
                        .reasonCode(reasonCode))
                    .build()
                    .sizeof()));
        }

        private void doSubscribeBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            state = StreamState.openingReply(state);

            doBegin(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, affinity, EMPTY_OCTETS);
        }

        private void doSubscribeAbort(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doAbort(application, originId, routedId, replyId, replySeq, replyAck,
                    StreamState.closeReply(StreamState.abortingReply(state)), replyMax,
                    traceId, authorization, EMPTY_OCTETS);
            }
        }

        private void doSubscribeEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doEnd(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, EMPTY_OCTETS);
            }
        }

        private void onSubscribeReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final long authorization = reset.authorization();

            state = StreamState.closeReply(state);

            client.doNetworkReset(traceId, authorization);
        }

        private void onSubscribeWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();
            final long authorization = window.authorization();
            final long budgetId = window.budgetId();
            final int padding = window.padding();

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

            replyAck = acknowledge;
            replyMax = maximum;
            replyPad = padding;
            state = StreamState.openReply(state);

            client.doNetworkWindow(traceId, authorization, padding, budgetId);
            client.decodeNetwork(traceId);
        }

        private void onSubscribeEnd(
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

            final List<Subscription> subscribed = client.sessionStream.subscriptions.stream()
                .filter(s -> subscriptions.stream().anyMatch(n -> n.filter.equals(s.filter)))
                .collect(Collectors.toList());

            if (!subscribed.isEmpty())
            {
                client.sessionStream.subscriptions.removeAll(subscribed);

                final int packetId = client.nextPacketId();
                client.doEncodeUnsubscribe(traceId, authorization, subscribed, packetId);
            }

            doSubscribeEnd(traceId, authorization);

            if (sharedFilter != null)
            {
                client.sharedSubscribeStreams.remove(sharedFilter);
            }
        }

        private void onSubscribeAbort(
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

            client.doNetworkAbort(traceId, authorization);
        }

        private void cleanupAbort(
            long traceId,
            long authorization)
        {
            doSubscribeAbort(traceId, authorization);
            doSubscribeReset(traceId, authorization);
        }

        private void doSubscribeWindow(
            long traceId,
            long authorization,
            int minInitialNoAck,
            int minInitialMax)
        {
            final long newInitialAck = Math.max(initialSeq - minInitialNoAck, initialAck);

            if (newInitialAck > initialAck || minInitialMax > initialMax || !StreamState.initialOpened(state))
            {
                initialAck = newInitialAck;
                assert initialAck <= initialSeq;

                initialMax = minInitialMax;

                state = StreamState.openInitial(state);

                doWindow(application, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, client.encodeBudgetId, PUBLISH_FRAMING);
            }
        }

        private void doSubscribeReset(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doReset(application, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax,
                    traceId, authorization, EMPTY_OCTETS);
            }
        }

        private void doSubscribeData(
            long traceId,
            long authorization,
            int reserved,
            OctetsFW payload,
            Flyweight extension)
        {
            assert StreamState.replyOpening(state);

            final DirectBufferEx buffer = payload.buffer();
            final int offset = payload.offset();
            final int limit = payload.limit();
            final int length = limit - offset;
            assert reserved >= length + replyPad;

            doData(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, reserved, buffer, offset, length, extension);

            replySeq += reserved;

            assert replySeq <= replyAck + replyMax;
        }
    }

    private class MqttPublishStream
    {
        private final MessageConsumer application;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private long budgetId;

        private MqttClient client;
        private BudgetDebit debit;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private int initialPad;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private int state;

        private final List<PendingPublish> pendingPublishes = new ArrayList<>();

        private long publishExpiresId = NO_CANCEL_ID;
        private long publishExpiresAt;
        private String topic;
        private int topicLength;

        MqttPublishStream(
            MqttClient client,
            MessageConsumer application,
            long originId,
            long routedId,
            long initialId)
        {
            this.client = client;
            this.application = application;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
        }

        private void onPublish(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onPublishBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onPublishData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onPublishEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onPublishAbort(abort);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onPublishWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onPublishReset(reset);
                break;
            case SignalFW.TYPE_ID:
                final SignalFW signal = signalRO.wrap(buffer, index, index + length);
                onPublishSignal(signal);
                break;
            }
        }

        private void onPublishBegin(
            BeginFW begin)
        {

            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();
            final int maximum = begin.maximum();
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();
            final long affinity = begin.affinity();
            final OctetsFW extension = begin.extension();

            onPublishBegin:
            {
                if (client == null)
                {
                    doPublishReset(traceId, authorization);
                    break onPublishBegin;
                }

                assert acknowledge <= sequence;
                assert sequence >= initialSeq;
                assert acknowledge >= initialAck;

                initialSeq = sequence;
                initialAck = acknowledge;
                initialMax = maximum;
                state = StreamState.openingInitial(state);

                final MqttBeginExFW mqttBeginEx = extension.get(mqttBeginExRO::tryWrap);

                assert mqttBeginEx.kind() == MqttBeginExFW.KIND_PUBLISH;
                final MqttPublishBeginExFW mqttPublishBeginEx = mqttBeginEx.publish();

                this.topic = mqttPublishBeginEx.topic().asString();
                this.topicLength = Math.max(mqttPublishBeginEx.topic().length(), 0);
                client.publishStreams.add(this);

                doPublishBegin(traceId, authorization, affinity);
                doPublishWindow(traceId, authorization, client.encodeSlotOffset, encodeBudgetMax);
            }
        }

        private void onPublishData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final int reserved = data.reserved();
            final long authorization = data.authorization();
            final int flags = data.flags();
            final OctetsFW payload = data.payload();
            final OctetsFW extension = data.extension();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            initialSeq = sequence + reserved;
            client.encodeSharedBudget -= reserved;

            assert initialAck <= initialSeq;

            if (initialSeq > initialAck + initialMax)
            {
                doPublishAbort(traceId, authorization);
                client.doNetworkAbort(traceId, authorization);
            }
            else
            {
                if (payload != null && payload.sizeof() <= maximumPacketSize)
                {
                    client.doEncodePublish(traceId, authorization, flags, payload, extension, topic, topicLength, this, sequence);
                }
                else
                {
                    droppedHandler.accept(data.typeId(), data.buffer(), data.offset(), data.sizeof());
                }
                doPublishWindow(traceId, authorization, client.encodeSlotOffset, encodeBudgetMax);
            }
        }

        private void onPublishEnd(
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

            doPublishEnd(traceId, authorization);
        }

        private void onPublishAbort(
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

            client.doNetworkAbort(traceId, authorization);
        }

        private void onPublishWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();
            final long authorization = window.authorization();
            final long budgetId = window.budgetId();
            final int padding = window.padding();

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

            replyAck = acknowledge;
            replyMax = maximum;
            replyPad = padding;
            state = StreamState.openReply(state);

            client.doNetworkWindow(traceId, authorization, padding, budgetId);
        }

        private void onPublishReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final long authorization = reset.authorization();

            state = StreamState.closeReply(state);

            client.doNetworkReset(traceId, authorization);
        }

        private void onPublishSignal(
            SignalFW signal)
        {
            final int signalId = signal.signalId();

            switch (signalId)
            {
            case PUBLISH_EXPIRED_SIGNAL:
                onPublishExpiredSignal(signal);
                break;
            default:
                break;
            }
        }

        private void onPublishExpiredSignal(
            SignalFW signal)
        {
            final long traceId = signal.traceId();
            final long authorization = signal.authorization();

            final long now = clock.millis();
            if (now >= publishExpiresAt)
            {
                doPublishEnd(traceId, authorization);
            }
            else
            {
                publishExpiresId = NO_CANCEL_ID;
                doSignalPublishExpiration(traceId);
            }
        }

        private void doPublishBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            state = StreamState.openingReply(state);

            doBegin(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, affinity, EMPTY_OCTETS);
        }

        private void doPublishAbort(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doAbort(application, originId, routedId, replyId, replySeq, replyAck,
                    StreamState.closeReply(StreamState.abortingReply(state)), replyMax,
                    traceId, authorization, EMPTY_OCTETS);
            }
        }

        private void doSignalPublishExpiration(
            long traceId)
        {
            publishExpiresAt = clock.millis() + publishTimeoutMillis;

            if (publishExpiresId == NO_CANCEL_ID)
            {
                publishExpiresId =
                    signaler.signalAt(publishExpiresAt, originId, routedId, initialId, traceId, PUBLISH_EXPIRED_SIGNAL, 0);
            }
        }

        private void doCancelPublishExpiration()
        {
            if (publishExpiresId != NO_CANCEL_ID)
            {
                signaler.cancel(publishExpiresId);
                publishExpiresId = NO_CANCEL_ID;
            }
        }

        private void doPublishWindow(
            long traceId,
            long authorization,
            int minInitialNoAck,
            int minInitialMax)
        {
            final long pendingSequence = pendingPublishes.isEmpty() ? initialSeq : pendingPublishes.get(0).sequence;
            final long newInitialAck = Math.max(Math.min(initialSeq - minInitialNoAck, pendingSequence), initialAck);

            if (newInitialAck > initialAck || minInitialMax > initialMax || !StreamState.initialOpened(state))
            {
                initialAck = newInitialAck;
                assert initialAck <= initialSeq;

                initialMax = minInitialMax;

                state = StreamState.openInitial(state);

                doWindow(application, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, client.encodeBudgetId, PUBLISH_FRAMING);
            }
        }

        private void onPublishAcknowledged(
            long traceId,
            long authorization,
            PendingPublish pending,
            int reasonCode)
        {
            pendingPublishes.remove(pending);

            if (reasonCode >= FAILURE_REASON_CODE_MIN && !StreamState.replyClosed(state))
            {
                doPublishFlush(traceId, authorization, pending.applicationPacketId, reasonCode);
            }

            doPublishWindow(traceId, authorization, client.encodeSlotOffset, encodeBudgetMax);
        }

        private void doPublishFlush(
            long traceId,
            long authorization,
            int packetId,
            int reasonCode)
        {
            doFlush(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, 0,
                ex -> ex.set((b, o, l) -> mqttFlushExRW.wrap(b, o, l)
                    .typeId(mqttTypeId)
                    .publish(publishBuilder -> publishBuilder
                        .packetId(packetId)
                        .reasonCode(reasonCode))
                    .build()
                    .sizeof()));
        }

        private void doPublishReset(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doReset(application, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax,
                    traceId, authorization, EMPTY_OCTETS);
            }
        }

        private void doPublishEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doEnd(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, EMPTY_OCTETS);
            }
        }

        private void cleanupAbort(
            long traceId,
            long authorization)
        {
            doPublishAbort(traceId, authorization);
            doPublishReset(traceId, authorization);
            doCancelPublishExpiration();
        }
    }

    private static boolean isSetSessionExpiryInterval(
        int flags)
    {
        return (flags & CONNACK_SESSION_EXPIRY_MASK) != 0;
    }

    private static boolean isSetTopicAliasMaximum(
        int flags)
    {
        return (flags & CONNACK_TOPIC_ALIAS_MAXIMUM_MASK) != 0;
    }

    private static boolean isSetMaximumQos(
        int flags)
    {
        return (flags & CONNACK_MAXIMUM_QOS_MASK) != 0;
    }

    private static boolean isSetMaximumPacketSize(
        int flags)
    {
        return (flags & CONNACK_MAXIMUM_PACKET_SIZE_MASK) != 0;
    }

    private static boolean isSetReceiveMaximum(
        int flags)
    {
        return (flags & CONNACK_RECEIVE_MAXIMUM_MASK) != 0;
    }

    private static boolean isSetRetainAvailable(
        int flags)
    {
        return (flags & CONNACK_RETAIN_AVAILABLE_MASK) != 0;
    }

    private static boolean isSetAssignedClientId(
        int flags)
    {
        return (flags & CONNACK_ASSIGNED_CLIENT_IDENTIFIER_MASK) != 0;
    }

    private static boolean isSetWildcardSubscriptions(
        int flags)
    {
        return (flags & CONNACK_WILDCARD_SUBSCRIPTION_AVAILABLE_MASK) != 0;
    }

    private static boolean isSetSubscriptionIdentifiers(
        int flags)
    {
        return (flags & CONNACK_SUBSCRIPTION_IDENTIFIERS_MASK) != 0;
    }

    private static boolean isSetSharedSubscriptions(
        int flags)
    {
        return (flags & CONNACK_SHARED_SUBSCRIPTION_AVAILABLE_MASK) != 0;
    }

    private static boolean isSetDisconnectReasonString(
        int flags)
    {
        return (flags & DISCONNECT_REASON_STRING_MASK) != 0;
    }

    private static boolean isSetDisconnectServerReference(
        int flags)
    {
        return (flags & DISCONNECT_SERVER_REFERENCE_MASK) != 0;
    }

    private static boolean isSetServerKeepAlive(
        int flags)
    {
        return (flags & CONNACK_KEEP_ALIVE_MASK) != 0;
    }

    private static boolean isSetWillFlag(
        int flags)
    {
        return (flags & MqttSessionFlags.WILL.value() << 1) != 0;
    }

    private static int decodeConnackFlags(
        int flags)
    {
        int reasonCode = SUCCESS;

        if ((flags & CONNACK_RESERVED_FLAGS_MASK) != 0)
        {
            reasonCode = MALFORMED_PACKET;
        }

        return reasonCode;
    }

    private final class PendingPublish
    {
        private final MqttPublishStream stream;
        private final int applicationPacketId;
        private final long sequence;
        private final int qos;

        private PendingPublish(
            MqttPublishStream stream,
            int applicationPacketId,
            long sequence,
            int qos)
        {
            this.qos = qos;
            this.stream = stream;
            this.applicationPacketId = applicationPacketId;
            this.sequence = sequence;
        }
    }

    private final class MqttPublishHeader
    {
        private String topic;
        private int flags;
        private int expiryInterval = DEFAULT_EXPIRY_INTERVAL;
        private String16FW contentType = NULL_STRING;
        private MqttPayloadFormat payloadFormat = DEFAULT_FORMAT;
        private String16FW responseTopic = NULL_STRING;
        private OctetsFW correlationData = null;
        private int qos;
        private int packetId;
        private boolean retained = false;

        private MqttPublishHeader reset()
        {
            this.topic = null;
            this.flags = 0;
            this.expiryInterval = DEFAULT_EXPIRY_INTERVAL;
            this.contentType = NULL_STRING;
            this.payloadFormat = DEFAULT_FORMAT;
            this.responseTopic = NULL_STRING;
            this.correlationData = null;
            this.packetId = 0;

            return this;
        }

        private int decode(
            MqttClient client,
            String16FW topicName,
            MqttPropertiesFW properties,
            int typeAndFlags)
        {
            this.topic = topicName.asString();
            int reasonCode = SUCCESS;
            userPropertiesRW.wrap(userPropertiesBuffer, 0, userPropertiesBuffer.capacity());
            subscriptionIdsRW.wrap(subscriptionIdsBuffer, 0, subscriptionIdsBuffer.capacity());

            final OctetsFW propertiesValue = properties.value();
            final DirectBufferEx decodeBuffer = propertiesValue.buffer();
            final int decodeOffset = propertiesValue.offset();
            final int decodeLimit = propertiesValue.limit();

            if (topic == null)
            {
                reasonCode = PROTOCOL_ERROR;
            }
            else if (!utf8Validator.isValidString(topicName))
            {
                reasonCode = MALFORMED_PACKET;
            }
            else
            {
                flags = calculatePublishFlags(typeAndFlags);
                qos = calculatePublishQos(typeAndFlags);

                int alias = 0;
                if (qos > client.maximumQos)
                {
                    reasonCode = QOS_NOT_SUPPORTED;
                }
                else if (retained && !isRetainAvailable(client.capabilities))
                {
                    reasonCode = RETAIN_NOT_SUPPORTED;
                }
                else
                {
                    decode:
                    for (int decodeProgress = decodeOffset; decodeProgress < decodeLimit; )
                    {
                        final MqttPropertyFW mqttProperty = mqttPropertyRO.tryWrap(decodeBuffer, decodeProgress, decodeLimit);
                        if (mqttProperty == null)
                        {
                            reasonCode = MALFORMED_PACKET;
                            break decode;
                        }

                        switch (mqttProperty.kind())
                        {
                        case KIND_EXPIRY_INTERVAL:
                            expiryInterval = mqttProperty.expiryInterval();
                            break;
                        case KIND_CONTENT_TYPE:
                            final String16FW mContentType = mqttProperty.contentType();
                            if (!utf8Validator.isValidString(mContentType))
                            {
                                reasonCode = MALFORMED_PACKET;
                                break decode;
                            }
                            if (mContentType.value() != null)
                            {
                                final int offset = mContentType.offset();
                                final int limit = mContentType.limit();

                                contentType = contentTypeRO.wrap(mContentType.buffer(), offset, limit);
                            }
                            break;
                        case KIND_TOPIC_ALIAS:
                            if (alias != 0)
                            {
                                reasonCode = PROTOCOL_ERROR;
                                break decode;
                            }

                            alias = mqttProperty.topicAlias() & 0xFFFF;

                            if (alias <= 0 || alias > topicAliasMaximumLimit)
                            {
                                reasonCode = TOPIC_ALIAS_INVALID;
                                break decode;
                            }

                            if (topic.isEmpty())
                            {
                                if (!client.topicAliases.containsKey(alias))
                                {
                                    reasonCode = PROTOCOL_ERROR;
                                    break decode;
                                }
                                topic = client.topicAliases.get(alias);
                            }
                            else
                            {
                                client.topicAliases.put(alias, topic);
                            }
                            break;
                        case KIND_SUBSCRIPTION_ID:
                            subscriptionIdsRW.item(i -> i.set(mqttProperty.subscriptionId().value()));
                            break;
                        case KIND_PAYLOAD_FORMAT:
                            payloadFormat = MqttPayloadFormat.valueOf(mqttProperty.payloadFormat());
                            break;
                        case KIND_RESPONSE_TOPIC:
                            final String16FW mResponseTopic = mqttProperty.responseTopic();
                            if (!utf8Validator.isValidString(mResponseTopic))
                            {
                                reasonCode = MALFORMED_PACKET;
                                break decode;
                            }
                            if (mResponseTopic.value() != null)
                            {
                                final int offset = mResponseTopic.offset();
                                final int limit = mResponseTopic.limit();

                                responseTopic = responseTopicRO.wrap(mResponseTopic.buffer(), offset, limit);
                            }
                            break;
                        case KIND_CORRELATION_DATA:
                            correlationData = mqttProperty.correlationData().bytes();
                            break;
                        case KIND_USER_PROPERTY:
                            final MqttUserPropertyFW userProperty = mqttProperty.userProperty();
                            if (!utf8Validator.isValidString(userProperty.key()) ||
                                !utf8Validator.isValidString(userProperty.value()))
                            {
                                reasonCode = MALFORMED_PACKET;
                                break decode;
                            }
                            userPropertiesRW.item(c -> c.key(userProperty.key()).value(userProperty.value()));
                            break;
                        default:
                            reasonCode = MALFORMED_PACKET;
                            break decode;
                        }
                        decodeProgress = mqttProperty.limit();
                    }
                }
            }

            return reasonCode;
        }
        private int calculatePublishQos(
            int networkTypeAndFlags)
        {
            int qos = 0;
            if ((networkTypeAndFlags & PUBLISH_QOS1_MASK) != 0)
            {
                qos = 1;
            }
            else if ((networkTypeAndFlags & PUBLISH_QOS2_MASK) != 0)
            {
                qos = 2;
            }
            return qos;
        }

        private int calculatePublishFlags(
            int networkTypeAndFlags)
        {
            int flags = 0;

            if ((networkTypeAndFlags & RETAIN_MASK) != 0)
            {
                flags |= RETAIN_FLAG;
                retained = true;
            }
            return flags;
        }
    }

    private static boolean topicMatches(
        String filter,
        String topic)
    {
        final String regex = filter.replace("#", ".*").replace("+", "[^/]+");
        return Pattern.matches(regex, topic);
    }

    private boolean isRetainAvailable(
        int capabilities)
    {
        return (capabilities & 1 << MqttServerCapabilities.RETAIN.value()) != 0;
    }

    private final class Subscription
    {
        private int id = 0;
        private int filterId = 0;
        private String filter;
        private int qos;
        private int flags;
        private int reasonCode;

        private boolean shared()
        {
            return MqttValidator.isShared(filter);
        }

        private String shareName()
        {
            return MqttValidator.shareName(filter);
        }

        private String pattern()
        {
            return shared() ? MqttValidator.sharePattern(filter) : filter;
        }

        private Subscription withTopicFilter(
            String shareName,
            String pattern)
        {
            this.filter = MqttValidator.topicFilter(shareName, pattern);
            return this;
        }

        private Subscription withFilter(
            String shareName,
            String pattern,
            int id,
            int qos,
            int flags)
        {
            this.id = id;
            this.qos = qos;
            this.flags = flags;
            return withTopicFilter(shareName, pattern);
        }

        private Subscription withReasonCode(
            int reasonCode)
        {
            final Subscription subscription = new Subscription();
            subscription.id = id;
            subscription.filterId = filterId;
            subscription.filter = filter;
            subscription.qos = qos;
            subscription.flags = flags;
            subscription.reasonCode = reasonCode;
            return subscription;
        }

        private MqttTopicFilterV2FW.Builder asTopicFilterV2(
            MqttTopicFilterV2FW.Builder builder)
        {
            return builder
                .subscriptionId(id)
                .qos(qos)
                .flags(flags)
                .reasonCode(reasonCode)
                .pattern(pattern())
                .shareName(shareName());
        }

        private MqttTopicFilterV1FW.Builder asTopicFilterV1(
            MqttTopicFilterV1FW.Builder builder)
        {
            return builder
                .subscriptionId(id)
                .qos(qos)
                .flags(flags)
                .reasonCode(reasonCode)
                .pattern(pattern());
        }

        @Override
        public boolean equals(Object obj)
        {
            if (obj == this)
            {
                return true;
            }
            if (!(obj instanceof Subscription))
            {
                return false;
            }
            Subscription other = (Subscription) obj;
            return this.id == other.id && Objects.equals(this.filter, other.filter) &&
                this.qos == other.qos && this.flags == other.flags && this.reasonCode == other.reasonCode;
        }

        @Override
        public int hashCode()
        {
            return Objects.hash(this.id, this.filter, this.qos, this.flags, this.reasonCode);
        }
    }
}

