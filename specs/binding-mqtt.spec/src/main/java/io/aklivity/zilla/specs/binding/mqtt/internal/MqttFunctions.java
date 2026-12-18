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
package io.aklivity.zilla.specs.binding.mqtt.internal;

import static java.lang.System.currentTimeMillis;
import static java.nio.charset.StandardCharsets.UTF_8;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PrimitiveIterator;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.Predicate;

import io.aklivity.k3po.runtime.lang.el.BytesMatcher;
import io.aklivity.k3po.runtime.lang.el.Function;
import io.aklivity.k3po.runtime.lang.el.spi.FunctionMapperSpi;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.Array32FW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttBinaryFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttExpirySignalFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttExpirySignalLongFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttPacketFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttPacketState;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttPayloadFormat;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttPayloadFormatFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttPublishFlags;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttQoS;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttSessionFlags;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttSessionSignalFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttSessionSignalType;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttSessionStateFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttSubscribeFlags;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttTopicFilterFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttTopicFilterV1FW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttTopicFilterV2FW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttUserPropertyFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttWillMessageFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttWillSignalFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.MqttWillSignalLongFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.OctetsFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.String16FW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.Varint32FW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.stream.MqttBeginExFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.stream.MqttDataExFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.stream.MqttEndExFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.stream.MqttExtensionKind;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.stream.MqttFlushExFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.stream.MqttOffsetStateFlags;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.stream.MqttPublishBeginExFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.stream.MqttPublishDataExFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.stream.MqttPublishFlushExFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.stream.MqttResetExFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.stream.MqttServerCapabilities;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.stream.MqttSessionBeginExFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.stream.MqttSessionDataExFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.stream.MqttSessionDataKind;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.stream.MqttSessionFlushExFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.stream.MqttSubscribeBeginExFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.stream.MqttSubscribeDataExFW;
import io.aklivity.zilla.specs.binding.mqtt.internal.types.stream.MqttSubscribeFlushExFW;

public final class MqttFunctions
{
    @Function
    public static byte[] payloadFormat(String format)
    {
        final MqttPayloadFormat mqttPayloadFormat = MqttPayloadFormat.valueOf(format);
        final MqttPayloadFormatFW formatFW = new MqttPayloadFormatFW.Builder().wrap(new UnsafeBufferEx(new byte[1]), 0, 1)
            .set(mqttPayloadFormat)
            .build();
        final byte[] array = new byte[formatFW.sizeof()];
        formatFW.buffer().getBytes(formatFW.offset(), array);

        return array;
    }

    @Function
    public static MqttBeginExBuilder beginEx()
    {
        return new MqttBeginExBuilder();
    }

    @Function
    public static MqttBeginExMatcherBuilder matchBeginEx()
    {
        return new MqttBeginExMatcherBuilder();
    }

    @Function
    public static MqttDataExBuilder dataEx()
    {
        return new MqttDataExBuilder();
    }
    @Function
    public static MqttDataExMatcherBuilder matchDataEx()
    {
        return new MqttDataExMatcherBuilder();
    }

    @Function
    public static MqttFlushExBuilder flushEx()
    {
        return new MqttFlushExBuilder();
    }

    @Function
    public static MqttFlushExMatcherBuilder matchFlushEx()
    {
        return new MqttFlushExMatcherBuilder();
    }

    @Function
    public static MqttResetExBuilder resetEx()
    {
        return new MqttResetExBuilder();
    }

    @Function
    public static MqttEndExBuilder endEx()
    {
        return new MqttEndExBuilder();
    }

    @Function
    public static MqttEndExMatcherBuilder matchEndEx()
    {
        return new MqttEndExMatcherBuilder();
    }

    @Function
    public static MqttSessionStateBuilder session()
    {
        return new MqttSessionStateBuilder();
    }

    @Function
    public static MqttSessionStateV1Builder sessionV1()
    {
        return new MqttSessionStateV1Builder();
    }

    @Function
    public static MqttWillMessageBuilder will()
    {
        return new MqttWillMessageBuilder();
    }

    @Function
    public static MqttSessionSignalBuilder sessionSignal()
    {
        return new MqttSessionSignalBuilder();
    }

    @Function
    public static long timestamp()
    {
        return currentTimeMillis();
    }

    @Function
    public static byte[] randomBytes(
        int length)
    {
        byte[] bytes = new byte[length];
        for (int i = 0; i < length; i++)
        {
            bytes[i] = (byte) ThreadLocalRandom.current().nextInt(0x100);
        }
        return bytes;
    }

    @Function
    public static byte[] seededBytes(
        int length)
    {
        byte[] bytes = new byte[length];
        new Random(length).nextBytes(bytes);
        return bytes;
    }

    public static final class MqttBeginExBuilder
    {
        private final MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[1024 * 8]);

        private final MqttBeginExFW beginExRO = new MqttBeginExFW();

        private final MqttBeginExFW.Builder beginExRW = new MqttBeginExFW.Builder();

        private MqttBeginExBuilder()
        {
            beginExRW.wrap(writeBuffer, 0, writeBuffer.capacity());
        }

        public MqttBeginExBuilder compositeId(
            long compositeId)
        {
            beginExRW.compositeId(compositeId);
            return this;
        }

        public MqttBeginExBuilder typeId(
            int typeId)
        {
            beginExRW.typeId(typeId);
            return this;
        }

        public MqttSessionBeginExBuilder session()
        {
            beginExRW.kind(MqttExtensionKind.SESSION.value());

            return new MqttSessionBeginExBuilder();
        }

        public MqttSubscribeBeginExBuilder subscribe()
        {
            beginExRW.kind(MqttExtensionKind.SUBSCRIBE.value());

            return new MqttSubscribeBeginExBuilder();
        }

        public MqttPublishBeginExBuilder publish()
        {
            beginExRW.kind(MqttExtensionKind.PUBLISH.value());

            return new MqttPublishBeginExBuilder();
        }

        public byte[] build()
        {
            final MqttBeginExFW beginEx = beginExRO;
            final byte[] array = new byte[beginEx.sizeof()];
            beginEx.buffer().getBytes(beginEx.offset(), array);
            return array;
        }

        public final class MqttSessionBeginExBuilder
        {
            private final MqttSessionBeginExFW.Builder sessionBeginExRW = new MqttSessionBeginExFW.Builder();

            private MqttSessionBeginExBuilder()
            {
                sessionBeginExRW.wrap(writeBuffer, MqttBeginExFW.FIELD_OFFSET_SESSION, writeBuffer.capacity());
            }

            public MqttSessionBeginExBuilder clientId(
                String clientId)
            {
                sessionBeginExRW.clientId(clientId);
                return this;
            }

            public MqttSessionBeginExBuilder packetId(
                int packetId)
            {
                sessionBeginExRW.appendPacketIds((short) packetId);
                return this;
            }

            public MqttSessionBeginExBuilder expiry(
                int expiry)
            {
                sessionBeginExRW.expiry(expiry);
                return this;
            }

            public MqttSessionBeginExBuilder inbound(
                String inbound)
            {
                return inboundBytes(inbound.getBytes(UTF_8));
            }

            public MqttSessionBeginExBuilder inboundBytes(
                byte[] inbound)
            {
                sessionBeginExRW.inbound(b -> b.set(inbound));
                return this;
            }

            public MqttSessionBeginExBuilder subscribeQosMax(
                int subscribeQosMax)
            {
                sessionBeginExRW.subscribeQosMax(subscribeQosMax);
                return this;
            }

            public MqttSessionBeginExBuilder publishQosMax(
                int publishQosMax)
            {
                sessionBeginExRW.publishQosMax(publishQosMax);
                return this;
            }

            public MqttSessionBeginExBuilder packetSizeMax(
                int packetSizeMax)
            {
                sessionBeginExRW.packetSizeMax(packetSizeMax);
                return this;
            }

            public MqttSessionBeginExBuilder capabilities(
                String... capabilityNames)
            {
                int capabilities = Arrays.stream(capabilityNames)
                    .mapToInt(flag -> 1 << MqttServerCapabilities.valueOf(flag).value())
                    .reduce(0, (a, b) -> a | b);
                sessionBeginExRW.capabilities(capabilities);
                return this;
            }

            public MqttSessionBeginExBuilder flags(
                String... flagNames)
            {
                int flags = Arrays.stream(flagNames)
                    .mapToInt(flag -> 1 << MqttSessionFlags.valueOf(flag).value())
                    .reduce(0, (a, b) -> a | b);
                sessionBeginExRW.flags(flags);
                return this;
            }

            public MqttBeginExBuilder build()
            {
                final MqttSessionBeginExFW sessionBeginEx = sessionBeginExRW.build();
                beginExRO.wrap(writeBuffer, 0, sessionBeginEx.limit());
                return MqttBeginExBuilder.this;
            }
        }

        public final class MqttSubscribeBeginExBuilder
        {
            private final MqttSubscribeBeginExFW.Builder subscribeBeginExRW = new MqttSubscribeBeginExFW.Builder();

            private MqttSubscribeBeginExBuilder()
            {
                subscribeBeginExRW.wrap(writeBuffer, MqttBeginExFW.FIELD_OFFSET_SUBSCRIBE, writeBuffer.capacity());
            }

            public MqttSubscribeBeginExBuilder clientId(
                String clientId)
            {
                subscribeBeginExRW.clientId(clientId);
                return this;
            }

            public MqttSubscribeBeginExBuilder qos(
                String qosName)
            {
                subscribeBeginExRW.qos(MqttQoS.valueOf(qosName).ordinal());
                return this;
            }

            public MqttSubscribeBeginExBuilder filter(
                String pattern)
            {
                subscribeBeginExRW.filtersItem(f -> f.pattern(pattern));
                return this;
            }

            public MqttSubscribeBeginExBuilder filter(
                String pattern,
                int id)
            {
                subscribeBeginExRW.filtersItem(f -> f.subscriptionId(id).pattern(pattern));
                return this;
            }

            public MqttSubscribeBeginExBuilder filter(
                String pattern,
                int id,
                String qosName,
                String... flags)
            {
                int flagsBitset = Arrays.stream(flags)
                    .mapToInt(f -> 1 << MqttSubscribeFlags.valueOf(f).ordinal())
                    .reduce(0, (a, b) -> a | b);
                int qos = MqttQoS.valueOf(qosName).ordinal();
                subscribeBeginExRW.filtersItem(f -> f.subscriptionId(id).qos(qos).flags(flagsBitset).pattern(pattern));
                return this;
            }

            public MqttSubscribeBeginExBuilder sharedFilter(
                String shareName,
                String pattern,
                int id,
                String qosName,
                String... flags)
            {
                int flagsBitset = Arrays.stream(flags)
                    .mapToInt(f -> 1 << MqttSubscribeFlags.valueOf(f).ordinal())
                    .reduce(0, (a, b) -> a | b);
                int qos = MqttQoS.valueOf(qosName).ordinal();
                subscribeBeginExRW.filtersItem(f -> f
                    .subscriptionId(id)
                    .qos(qos)
                    .flags(flagsBitset)
                    .pattern(pattern)
                    .shareName(shareName));
                return this;
            }

            public MqttSubscribeBeginExBuilder generation(
                long generation)
            {
                subscribeBeginExRW.generation(generation);
                return this;
            }

            public MqttSubscribeBeginExBuilder capabilities(
                String... capabilityNames)
            {
                int capabilities = Arrays.stream(capabilityNames)
                    .mapToInt(flag -> 1 << MqttServerCapabilities.valueOf(flag).value())
                    .reduce(0, (a, b) -> a | b);
                subscribeBeginExRW.capabilities(capabilities);
                return this;
            }

            public MqttSubscribeBeginExBuilder outbound(
                byte[] outbound)
            {
                subscribeBeginExRW.outbound(o -> o.set(outbound));
                return this;
            }

            public MqttSubscribeBeginExBuilder outboundText(
                String outbound)
            {
                return outbound(outbound.getBytes(UTF_8));
            }

            public MqttSubscribeBeginExBuilder packet(
                int packetId,
                String state,
                String qosName,
                String filter,
                String metadata)
            {
                final int packetState = MqttPacketState.valueOf(state).value();
                final int qos = MqttQoS.valueOf(qosName).ordinal();
                subscribeBeginExRW.packetsItem(p -> p
                    .packetId(packetId)
                    .state(packetState)
                    .qos(qos)
                    .filter(filter)
                    .metadata(m -> m.bytes(b -> b.set(metadata.getBytes(UTF_8)))));
                return this;
            }

            public MqttSubscribeBeginExBuilder sharedPacket(
                int packetId,
                String state,
                String qosName,
                String shareName,
                String filter,
                String metadata)
            {
                final int packetState = MqttPacketState.valueOf(state).value();
                final int qos = MqttQoS.valueOf(qosName).ordinal();
                subscribeBeginExRW.packetsItem(p -> p
                    .packetId(packetId)
                    .state(packetState)
                    .qos(qos)
                    .shareName(shareName)
                    .filter(filter)
                    .metadata(m -> m.bytes(b -> b.set(metadata.getBytes(UTF_8)))));
                return this;
            }

            public MqttSubscribeBeginExBuilder sharedPacketBytes(
                int packetId,
                String state,
                String qosName,
                String shareName,
                String filter,
                byte[] metadata)
            {
                final int packetState = MqttPacketState.valueOf(state).value();
                final int qos = MqttQoS.valueOf(qosName).ordinal();
                subscribeBeginExRW.packetsItem(p -> p
                    .packetId(packetId)
                    .state(packetState)
                    .qos(qos)
                    .shareName(shareName)
                    .filter(filter)
                    .metadata(m -> m.bytes(b -> b.set(metadata))));
                return this;
            }

            public MqttBeginExBuilder build()
            {
                final MqttSubscribeBeginExFW subscribeBeginEx = subscribeBeginExRW.build();
                beginExRO.wrap(writeBuffer, 0, subscribeBeginEx.limit());
                return MqttBeginExBuilder.this;
            }
        }

        public final class MqttPublishBeginExBuilder
        {
            private final MqttPublishBeginExFW.Builder publishBeginExRW = new MqttPublishBeginExFW.Builder();

            private MqttPublishBeginExBuilder()
            {
                publishBeginExRW.wrap(writeBuffer, MqttBeginExFW.FIELD_OFFSET_PUBLISH, writeBuffer.capacity());
            }

            public MqttPublishBeginExBuilder clientId(
                String clientId)
            {
                publishBeginExRW.clientId(clientId);
                return this;
            }

            public MqttPublishBeginExBuilder topic(
                String topic)
            {
                publishBeginExRW.topic(topic);
                return this;
            }

            public MqttPublishBeginExBuilder flags(
                String... flagNames)
            {
                int flags = Arrays.stream(flagNames)
                    .mapToInt(flag -> 1 << MqttPublishFlags.valueOf(flag).ordinal())
                    .reduce(0, (a, b) -> a | b);
                publishBeginExRW.flags(flags);
                return this;
            }

            public MqttPublishBeginExBuilder qos(
                int qos)
            {
                publishBeginExRW.qos(qos);
                return this;
            }

            public MqttBeginExBuilder build()
            {
                final MqttPublishBeginExFW publishBeginEx = publishBeginExRW.build();
                beginExRO.wrap(writeBuffer, 0, publishBeginEx.limit());
                return MqttBeginExBuilder.this;
            }
        }
    }

    public static final class MqttDataExBuilder
    {
        private final MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[1024 * 8]);

        private final MqttDataExFW dataExRO = new MqttDataExFW();

        private final MqttDataExFW.Builder dataExRW = new MqttDataExFW.Builder();

        private MqttDataExBuilder()
        {
            dataExRW.wrap(writeBuffer, 0, writeBuffer.capacity());
        }

        public MqttDataExBuilder typeId(
            int typeId)
        {
            dataExRW.typeId(typeId);
            return this;
        }

        public MqttDataExBuilder.MqttSubscribeDataExBuilder subscribe()
        {
            dataExRW.kind(MqttExtensionKind.SUBSCRIBE.value());

            return new MqttDataExBuilder.MqttSubscribeDataExBuilder();
        }

        public MqttDataExBuilder.MqttPublishDataExBuilder publish()
        {
            dataExRW.kind(MqttExtensionKind.PUBLISH.value());

            return new MqttDataExBuilder.MqttPublishDataExBuilder();
        }

        public MqttDataExBuilder.MqttSessionDataExBuilder session()
        {
            dataExRW.kind(MqttExtensionKind.SESSION.value());

            return new MqttDataExBuilder.MqttSessionDataExBuilder();
        }

        public byte[] build()
        {
            final MqttDataExFW dataEx = dataExRO;
            final byte[] array = new byte[dataEx.sizeof()];
            dataEx.buffer().getBytes(dataEx.offset(), array);
            return array;
        }

        public final class MqttSubscribeDataExBuilder
        {
            private final MqttSubscribeDataExFW.Builder subscribeDataExRW = new MqttSubscribeDataExFW.Builder();

            private MqttSubscribeDataExBuilder()
            {
                subscribeDataExRW.wrap(writeBuffer, MqttBeginExFW.FIELD_OFFSET_PUBLISH, writeBuffer.capacity());
            }

            public MqttSubscribeDataExBuilder deferred(
                int deferred)
            {
                subscribeDataExRW.deferred(deferred);
                return this;
            }

            public MqttSubscribeDataExBuilder topic(
                String topic)
            {
                subscribeDataExRW.topic(topic);
                return this;
            }

            public MqttSubscribeDataExBuilder packetId(
                int packetId)
            {
                subscribeDataExRW.packetId(packetId);
                return this;
            }

            public MqttSubscribeDataExBuilder qos(
                String qos)
            {
                subscribeDataExRW.qos(MqttQoS.valueOf(qos).ordinal());
                return this;
            }

            public MqttSubscribeDataExBuilder flags(
                String... flags)
            {
                int subscribeFlags = Arrays.stream(flags)
                    .mapToInt(flag -> 1 << MqttPublishFlags.valueOf(flag).ordinal())
                    .reduce(0, (a, b) -> a | b);

                subscribeDataExRW.flags(subscribeFlags);
                return this;
            }

            public MqttSubscribeDataExBuilder subscriptionId(
                int subscriptionId)
            {
                subscribeDataExRW.subscriptionIdsItem(i -> i.set(subscriptionId));
                return this;
            }

            public MqttSubscribeDataExBuilder expiryInterval(
                int expiryInterval)
            {
                subscribeDataExRW.expiryInterval(expiryInterval);
                return this;
            }

            public MqttSubscribeDataExBuilder contentType(
                String contentType)
            {
                subscribeDataExRW.contentType(contentType);
                return this;
            }

            public MqttSubscribeDataExBuilder format(
                String format)
            {
                subscribeDataExRW.format(p -> p.set(MqttPayloadFormat.valueOf(format)));
                return this;
            }

            public MqttSubscribeDataExBuilder responseTopic(
                String topic)
            {
                subscribeDataExRW.responseTopic(topic);
                return this;
            }

            public MqttSubscribeDataExBuilder correlation(
                String correlation)
            {
                subscribeDataExRW.correlation(c -> c.bytes(b -> b.set(correlation.getBytes(UTF_8))));
                return this;
            }

            public MqttSubscribeDataExBuilder correlationBytes(
                byte[] correlation)
            {
                subscribeDataExRW.correlation(c -> c.bytes(b -> b.set(correlation)));
                return this;
            }

            public MqttSubscribeDataExBuilder userProperty(
                String name,
                String value)
            {
                subscribeDataExRW.propertiesItem(p -> p.key(name).value(value));
                return this;
            }

            public MqttSubscribeDataExBuilder metadata(
                String metadata)
            {
                subscribeDataExRW.metadata(m -> m.bytes(b -> b.set(metadata.getBytes(UTF_8))));
                return this;
            }

            public MqttSubscribeDataExBuilder metadataBytes(
                byte[] metadata)
            {
                subscribeDataExRW.metadata(m -> m.bytes(b -> b.set(metadata)));
                return this;
            }

            public MqttDataExBuilder build()
            {
                final MqttSubscribeDataExFW subscribeDataEx = subscribeDataExRW.build();
                dataExRO.wrap(writeBuffer, 0, subscribeDataEx.limit());
                return MqttDataExBuilder.this;
            }
        }

        public final class MqttPublishDataExBuilder
        {
            private final MqttPublishDataExFW.Builder publishDataExRW = new MqttPublishDataExFW.Builder();

            private MqttPublishDataExBuilder()
            {
                publishDataExRW.wrap(writeBuffer, MqttBeginExFW.FIELD_OFFSET_PUBLISH, writeBuffer.capacity());
            }

            public MqttPublishDataExBuilder deferred(
                int deferred)
            {
                publishDataExRW.deferred(deferred);
                return this;
            }

            public MqttPublishDataExBuilder topic(
                String topic)
            {
                publishDataExRW.topic(topic);
                return this;
            }

            public MqttPublishDataExBuilder qos(
                String qos)
            {
                publishDataExRW.qos(MqttQoS.valueOf(qos).ordinal());
                return this;
            }

            public MqttPublishDataExBuilder flags(
                String... flagNames)
            {
                int flags = Arrays.stream(flagNames)
                    .mapToInt(flag -> 1 << MqttPublishFlags.valueOf(flag).ordinal())
                    .reduce(0, (a, b) -> a | b);
                publishDataExRW.flags(flags);
                return this;
            }

            public MqttPublishDataExBuilder packetId(
                int packetId)
            {
                publishDataExRW.packetId(packetId);
                return this;
            }

            public MqttPublishDataExBuilder expiryInterval(
                int expiryInterval)
            {
                publishDataExRW.expiryInterval(expiryInterval);
                return this;
            }

            public MqttPublishDataExBuilder contentType(
                String contentType)
            {
                publishDataExRW.contentType(contentType);
                return this;
            }

            public MqttPublishDataExBuilder format(
                String format)
            {
                publishDataExRW.format(p -> p.set(MqttPayloadFormat.valueOf(format)));
                return this;
            }

            public MqttPublishDataExBuilder responseTopic(
                String topic)
            {
                publishDataExRW.responseTopic(topic);
                return this;
            }

            public MqttPublishDataExBuilder correlation(
                String correlation)
            {
                publishDataExRW.correlation(c -> c.bytes(b -> b.set(correlation.getBytes(UTF_8))));
                return this;
            }

            public MqttPublishDataExBuilder correlationBytes(
                byte[] correlation)
            {
                publishDataExRW.correlation(c -> c.bytes(b -> b.set(correlation)));
                return this;
            }

            public MqttPublishDataExBuilder userProperty(
                String name,
                String value)
            {
                publishDataExRW.propertiesItem(p -> p.key(name).value(value));
                return this;
            }

            public MqttDataExBuilder build()
            {
                final MqttPublishDataExFW publishDataEx = publishDataExRW.build();
                dataExRO.wrap(writeBuffer, 0, publishDataEx.limit());
                return MqttDataExBuilder.this;
            }
        }

        public final class MqttSessionDataExBuilder
        {
            private final MqttSessionDataExFW.Builder sessionDataExRW = new MqttSessionDataExFW.Builder();

            private MqttSessionDataExBuilder()
            {
                sessionDataExRW.wrap(writeBuffer, MqttBeginExFW.FIELD_OFFSET_SESSION, writeBuffer.capacity());
            }

            public MqttSessionDataExBuilder deferred(
                int deferred)
            {
                sessionDataExRW.deferred(deferred);
                return this;
            }

            public MqttSessionDataExBuilder kind(
                String kind)
            {
                sessionDataExRW.kind(k -> k.set(MqttSessionDataKind.valueOf(kind)));
                return this;
            }

            public MqttDataExBuilder build()
            {
                final MqttSessionDataExFW sessionDataEx = sessionDataExRW.build();
                dataExRO.wrap(writeBuffer, 0, sessionDataEx.limit());
                return MqttDataExBuilder.this;
            }
        }
    }

    public static final class MqttFlushExBuilder
    {
        private final MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[1024 * 8]);

        private final MqttFlushExFW flushExRO = new MqttFlushExFW();

        private final MqttFlushExFW.Builder flushExRW = new MqttFlushExFW.Builder();

        private MqttFlushExBuilder()
        {
            flushExRW.wrap(writeBuffer, 0, writeBuffer.capacity());
        }

        public MqttFlushExBuilder typeId(
            int typeId)
        {
            flushExRW.typeId(typeId);
            return this;
        }

        public MqttPublishFlushExBuilder publish()
        {
            flushExRW.kind(MqttExtensionKind.PUBLISH.value());

            return new MqttPublishFlushExBuilder();
        }

        public MqttSessionFlushExBuilder session()
        {
            flushExRW.kind(MqttExtensionKind.SESSION.value());

            return new MqttSessionFlushExBuilder();
        }

        public MqttSubscribeFlushExBuilder subscribe()
        {
            flushExRW.kind(MqttExtensionKind.SUBSCRIBE.value());

            return new MqttSubscribeFlushExBuilder();
        }

        public final class MqttPublishFlushExBuilder
        {
            private final MqttPublishFlushExFW.Builder publishFlushExRW = new MqttPublishFlushExFW.Builder();

            private MqttPublishFlushExBuilder()
            {
                publishFlushExRW.wrap(writeBuffer, MqttFlushExFW.FIELD_OFFSET_PUBLISH, writeBuffer.capacity());
            }

            public MqttPublishFlushExBuilder packetId(
                int packetId)
            {
                publishFlushExRW.packetId(packetId);
                return this;
            }

            public MqttPublishFlushExBuilder reasonCode(
                int reasonCode)
            {
                publishFlushExRW.reasonCode(reasonCode);
                return this;
            }

            public MqttFlushExBuilder build()
            {
                final MqttPublishFlushExFW publishFlushEx = publishFlushExRW.build();
                flushExRO.wrap(writeBuffer, 0, publishFlushEx.limit());
                return MqttFlushExBuilder.this;
            }
        }

        public final class MqttSessionFlushExBuilder
        {
            private final MqttSessionFlushExFW.Builder sessionFlushExRW = new MqttSessionFlushExFW.Builder();

            private MqttSessionFlushExBuilder()
            {
                sessionFlushExRW.wrap(writeBuffer, MqttFlushExFW.FIELD_OFFSET_SESSION, writeBuffer.capacity());
            }

            public MqttSessionFlushExBuilder packetId(
                int packetId)
            {
                sessionFlushExRW.packetId(packetId);
                return this;
            }

            public MqttSessionFlushExBuilder inbound(
                String inbound)
            {
                return inboundBytes(inbound.getBytes(UTF_8));
            }

            public MqttSessionFlushExBuilder inboundBytes(
                byte[] inbound)
            {
                sessionFlushExRW.inbound(b -> b.set(inbound));
                return this;
            }

            public MqttFlushExBuilder build()
            {
                final MqttSessionFlushExFW sessionFlushEx = sessionFlushExRW.build();
                flushExRO.wrap(writeBuffer, 0, sessionFlushEx.limit());
                return MqttFlushExBuilder.this;
            }
        }

        public final class MqttSubscribeFlushExBuilder
        {
            private final MqttSubscribeFlushExFW.Builder subscribeFlushExRW = new MqttSubscribeFlushExFW.Builder();

            private MqttSubscribeFlushExBuilder()
            {
                subscribeFlushExRW.wrap(writeBuffer, MqttFlushExFW.FIELD_OFFSET_SUBSCRIBE, writeBuffer.capacity());
            }

            public MqttSubscribeFlushExBuilder packetId(
                int packetId)
            {
                subscribeFlushExRW.packetId(packetId);
                return this;
            }

            public MqttSubscribeFlushExBuilder qos(
                String qos)
            {
                subscribeFlushExRW.qos(MqttQoS.valueOf(qos).ordinal());
                return this;
            }

            public MqttSubscribeFlushExBuilder state(
                String state)
            {
                subscribeFlushExRW.state(MqttOffsetStateFlags.valueOf(state).ordinal());
                return this;
            }

            public MqttSubscribeFlushExBuilder outbound(
                byte[] outbound)
            {
                subscribeFlushExRW.outbound(o -> o.set(outbound));
                return this;
            }

            public MqttSubscribeFlushExBuilder outboundText(
                String outbound)
            {
                return outbound(outbound.getBytes(UTF_8));
            }

            public MqttSubscribeFlushExBuilder reasonCode(
                int reasonCode)
            {
                subscribeFlushExRW.reasonCode(reasonCode);
                return this;
            }

            public MqttSubscribeFlushExBuilder filter(
                String topic,
                int id)
            {
                subscribeFlushExRW.filtersItem(f -> f.subscriptionId(id).pattern(topic));
                return this;
            }

            public MqttSubscribeFlushExBuilder filter(
                String topic,
                int id,
                String qosName,
                String... flagNames)
            {
                int flags = Arrays.stream(flagNames)
                    .mapToInt(f -> 1 << MqttSubscribeFlags.valueOf(f).ordinal())
                    .reduce(0, (a, b) -> a | b);
                int qos = MqttQoS.valueOf(qosName).ordinal();
                subscribeFlushExRW.filtersItem(f -> f.subscriptionId(id).qos(qos).flags(flags).pattern(topic));
                return this;
            }

            public MqttSubscribeFlushExBuilder sharedFilter(
                String shareName,
                String topic,
                int id,
                String qosName,
                String... flagNames)
            {
                int flags = Arrays.stream(flagNames)
                    .mapToInt(f -> 1 << MqttSubscribeFlags.valueOf(f).ordinal())
                    .reduce(0, (a, b) -> a | b);
                int qos = MqttQoS.valueOf(qosName).ordinal();
                subscribeFlushExRW.filtersItem(f -> f
                    .subscriptionId(id)
                    .qos(qos)
                    .flags(flags)
                    .pattern(topic)
                    .shareName(shareName));
                return this;
            }

            public MqttFlushExBuilder build()
            {
                final MqttSubscribeFlushExFW subscribeFlushEx = subscribeFlushExRW.build();
                flushExRO.wrap(writeBuffer, 0, subscribeFlushEx.limit());
                return MqttFlushExBuilder.this;
            }
        }

        public byte[] build()
        {
            final MqttFlushExFW flushEx = flushExRO;
            final byte[] array = new byte[flushEx.sizeof()];
            flushEx.buffer().getBytes(flushEx.offset(), array);
            return array;
        }
    }

    public static final class MqttResetExBuilder
    {
        private final MqttResetExFW.Builder resetExRW;

        private MqttResetExBuilder()
        {
            MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[1024 * 8]);
            this.resetExRW = new MqttResetExFW.Builder().wrap(writeBuffer, 0, writeBuffer.capacity());
        }

        public MqttResetExBuilder typeId(
            int typeId)
        {
            resetExRW.typeId(typeId);
            return this;
        }

        public MqttResetExBuilder serverRef(
            String serverRef)
        {
            resetExRW.serverRef(serverRef);
            return this;
        }

        public MqttResetExBuilder reasonCode(
            int reasonCode)
        {
            resetExRW.reasonCode(reasonCode);
            return this;
        }

        public MqttResetExBuilder reason(
            String reason)
        {
            resetExRW.reason(reason);
            return this;
        }

        public MqttResetExBuilder userProperty(
            String name,
            String value)
        {
            resetExRW.propertiesItem(p -> p.key(name).value(value));
            return this;
        }

        public byte[] build()
        {
            final MqttResetExFW resetEx = resetExRW.build();
            final byte[] array = new byte[resetEx.sizeof()];
            resetEx.buffer().getBytes(resetEx.offset(), array);
            return array;
        }
    }

    public static final class MqttEndExBuilder
    {
        private final MqttEndExFW.Builder endExRW;

        private MqttEndExBuilder()
        {
            MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[1024 * 8]);
            this.endExRW = new MqttEndExFW.Builder().wrap(writeBuffer, 0, writeBuffer.capacity());
        }

        public MqttEndExBuilder typeId(
            int typeId)
        {
            endExRW.typeId(typeId);
            return this;
        }

        public MqttEndExBuilder expiry(
            int expiry)
        {
            endExRW.expiry(expiry);
            return this;
        }

        public byte[] build()
        {
            final MqttEndExFW endEx = endExRW.build();
            final byte[] array = new byte[endEx.sizeof()];
            endEx.buffer().getBytes(endEx.offset(), array);
            return array;
        }
    }

    public static final class MqttEndExMatcherBuilder
    {
        private final DirectBufferEx bufferRO = new UnsafeBufferEx();

        private final MqttEndExFW endExRo = new MqttEndExFW();

        private Integer typeId;
        private Integer expiry;

        public MqttEndExMatcherBuilder typeId(
            int typeId)
        {
            this.typeId = typeId;
            return this;
        }

        public MqttEndExMatcherBuilder expiry(
            int expiry)
        {
            this.expiry = expiry;
            return this;
        }

        public BytesMatcher build()
        {
            return typeId != null || expiry != null ? this::match : buf -> null;
        }

        private MqttEndExFW match(
            ByteBuffer byteBuf) throws Exception
        {
            if (!byteBuf.hasRemaining())
            {
                return null;
            }

            bufferRO.wrap(byteBuf);
            final MqttEndExFW endEx = endExRo.tryWrap(bufferRO, byteBuf.position(), byteBuf.capacity());

            if (endEx != null &&
                matchTypeId(endEx) &&
                matchExpiry(endEx))
            {
                byteBuf.position(byteBuf.position() + endEx.sizeof());
                return endEx;
            }

            throw new Exception(endEx.toString());
        }

        private boolean matchTypeId(
            final MqttEndExFW endEx)
        {
            return typeId == null || typeId == endEx.typeId();
        }

        private boolean matchExpiry(
            final MqttEndExFW endEx)
        {
            return expiry == null || expiry == endEx.expiry();
        }
    }

    public static final class MqttSessionStateBuilder
    {
        private final MqttSessionStateFW.Builder sessionStateRW = new MqttSessionStateFW.Builder();
        private final List<Consumer<MqttTopicFilterV2FW.Builder>> filters;
        private final List<Consumer<MqttTopicFilterV1FW.Builder>> filtersV1;

        private boolean shared;
        private int version;

        private MqttSessionStateBuilder()
        {
            MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[1024 * 8]);
            sessionStateRW.wrap(writeBuffer, 0, writeBuffer.capacity());

            this.filters = new ArrayList<>();
            this.filtersV1 = new ArrayList<>();
        }

        public MqttSessionStateBuilder version(
            int version)
        {
            this.version = version;
            return this;
        }

        public MqttSessionStateBuilder subscription(
            String pattern)
        {
            filters.add(f -> f.pattern(pattern));
            filtersV1.add(f -> f.pattern(pattern));
            return this;
        }

        public MqttSessionStateBuilder subscription(
            String pattern,
            int id)
        {
            filters.add(f -> f.subscriptionId(id).pattern(pattern));
            filtersV1.add(f -> f.subscriptionId(id).pattern(pattern));
            return this;
        }

        public MqttSessionStateBuilder subscriptionWithReasonCode(
            String pattern,
            int id,
            int reasonCode)
        {
            filters.add(f -> f.subscriptionId(id).reasonCode(reasonCode).pattern(pattern));
            filtersV1.add(f -> f.subscriptionId(id).reasonCode(reasonCode).pattern(pattern));
            return this;
        }

        public MqttSessionStateBuilder subscriptionWithReasonCode(
            String pattern,
            int id,
            String qosName,
            int reasonCode,
            String... flagNames)
        {
            int flags = Arrays.stream(flagNames)
                .mapToInt(f -> 1 << MqttSubscribeFlags.valueOf(f).ordinal())
                .reduce(0, (a, b) -> a | b);
            int qos = MqttQoS.valueOf(qosName).ordinal();
            filters.add(f -> f.subscriptionId(id).qos(qos).flags(flags).reasonCode(reasonCode).pattern(pattern));
            filtersV1.add(f -> f.subscriptionId(id).qos(qos).flags(flags).reasonCode(reasonCode).pattern(pattern));
            return this;
        }

        public MqttSessionStateBuilder subscription(
            String pattern,
            int id,
            String qosName,
            String... flagNames)
        {
            int flags = Arrays.stream(flagNames)
                .mapToInt(f -> 1 << MqttSubscribeFlags.valueOf(f).ordinal())
                .reduce(0, (a, b) -> a | b);
            int qos = MqttQoS.valueOf(qosName).ordinal();
            filters.add(f -> f.subscriptionId(id).qos(qos).flags(flags).pattern(pattern));
            filtersV1.add(f -> f.subscriptionId(id).qos(qos).flags(flags).pattern(pattern));
            return this;
        }

        public MqttSessionStateBuilder sharedSubscription(
            String shareName,
            String pattern,
            int id,
            String qosName,
            String... flagNames)
        {
            int flags = Arrays.stream(flagNames)
                .mapToInt(f -> 1 << MqttSubscribeFlags.valueOf(f).ordinal())
                .reduce(0, (a, b) -> a | b);
            int qos = MqttQoS.valueOf(qosName).ordinal();
            filters.add(f -> f
                .subscriptionId(id)
                .qos(qos)
                .flags(flags)
                .pattern(pattern)
                .shareName(shareName));
            this.shared = true;
            return this;
        }

        public byte[] build()
        {
            final int resolved = version != 0 ? version : shared ? 3 : 2;
            switch (resolved)
            {
            case 1:
                sessionStateRW.sessionStateV1(s -> filtersV1.forEach(f -> s.subscriptionsItem(f)));
                break;
            case 2:
                sessionStateRW.sessionStateV2(s -> filtersV1.forEach(f -> s.subscriptionsItem(f)));
                break;
            default:
                sessionStateRW.sessionStateV3(s -> filters.forEach(f -> s.subscriptionsItem(f)));
                break;
            }

            final MqttSessionStateFW sessionState = sessionStateRW.build();
            final byte[] array = new byte[sessionState.sizeof()];
            sessionState.buffer().getBytes(sessionState.offset(), array);
            return array;
        }
    }

    public static final class MqttSessionStateV1Builder
    {
        private final MqttSessionStateFW.Builder sessionStateRW = new MqttSessionStateFW.Builder();
        private final List<Consumer<MqttTopicFilterV1FW.Builder>> filters;

        private MqttSessionStateV1Builder()
        {
            MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[1024 * 8]);
            sessionStateRW.wrap(writeBuffer, 0, writeBuffer.capacity());

            this.filters = new ArrayList<>();
        }

        public MqttSessionStateV1Builder subscription(
            String pattern,
            int id,
            String qosName,
            String... flagNames)
        {
            int flags = Arrays.stream(flagNames)
                .mapToInt(f -> 1 << MqttSubscribeFlags.valueOf(f).ordinal())
                .reduce(0, (a, b) -> a | b);
            int qos = MqttQoS.valueOf(qosName).ordinal();
            filters.add(f -> f.subscriptionId(id).qos(qos).flags(flags).pattern(pattern));
            return this;
        }

        public byte[] build()
        {
            sessionStateRW.sessionStateV1(s -> filters.forEach(f -> s.subscriptionsItem(f)));

            final MqttSessionStateFW sessionState = sessionStateRW.build();
            final byte[] array = new byte[sessionState.sizeof()];
            sessionState.buffer().getBytes(sessionState.offset(), array);
            return array;
        }
    }

    public static final class MqttWillMessageBuilder
    {
        private final MqttWillMessageFW.Builder willMessageRW = new MqttWillMessageFW.Builder();
        private final MqttWillMessageFW willMessageRO = new MqttWillMessageFW();

        private MqttWillMessageBuilder()
        {
            MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[1024 * 8]);
            willMessageRW.wrap(writeBuffer, 0, writeBuffer.capacity());
        }

        public MqttWillMessageBuilder topic(
            String topic)
        {
            willMessageRW.topic(topic);
            return this;
        }

        public MqttWillMessageBuilder delay(
            long delay)
        {
            willMessageRW.delay(delay);
            return this;
        }

        public MqttWillMessageBuilder qos(
            String qos)
        {
            willMessageRW.qos(MqttQoS.valueOf(qos).ordinal());
            return this;
        }

        public MqttWillMessageBuilder flags(
            String... flagNames)
        {
            int flags = Arrays.stream(flagNames)
                .mapToInt(flag -> 1 << MqttPublishFlags.valueOf(flag).ordinal())
                .reduce(0, (a, b) -> a | b);
            willMessageRW.flags(flags);
            return this;
        }

        public MqttWillMessageBuilder expiryInterval(
            int expiryInterval)
        {
            willMessageRW.expiryInterval(expiryInterval);
            return this;
        }

        public MqttWillMessageBuilder contentType(
            String contentType)
        {
            willMessageRW.contentType(contentType);
            return this;
        }

        public MqttWillMessageBuilder format(
            String format)
        {
            willMessageRW.format(p -> p.set(MqttPayloadFormat.valueOf(format)));
            return this;
        }

        public MqttWillMessageBuilder responseTopic(
            String topic)
        {
            willMessageRW.responseTopic(topic);
            return this;
        }

        public MqttWillMessageBuilder lifetimeId(
            String lifetimeId)
        {
            willMessageRW.lifetimeId(lifetimeId);
            return this;
        }

        public MqttWillMessageBuilder willId(
            String willId)
        {
            willMessageRW.willId(willId);
            return this;
        }

        public MqttWillMessageBuilder correlation(
            String correlation)
        {
            willMessageRW.correlation(c -> c.bytes(b -> b.set(correlation.getBytes(UTF_8))));
            return this;
        }

        public MqttWillMessageBuilder correlationBytes(
            byte[] correlation)
        {
            willMessageRW.correlation(c -> c.bytes(b -> b.set(correlation)));
            return this;
        }

        public MqttWillMessageBuilder userProperty(
            String name,
            String value)
        {
            willMessageRW.propertiesItem(p -> p.key(name).value(value));
            return this;
        }

        public MqttWillMessageBuilder payloadSize(
            int payloadSize)
        {
            willMessageRW.payloadSize(payloadSize);
            return this;
        }

        public byte[] build()
        {
            final MqttWillMessageFW willMessage = willMessageRW.build();
            final byte[] array = new byte[willMessage.sizeof()];
            willMessage.buffer().getBytes(willMessage.offset(), array);
            return array;
        }
    }

    public static final class MqttSessionSignalBuilder
    {
        private final MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[1024 * 8]);

        private final MqttSessionSignalFW signalRO = new MqttSessionSignalFW();

        private final MqttSessionSignalFW.Builder signalRW = new MqttSessionSignalFW.Builder();

        private MqttSessionSignalBuilder()
        {
            signalRW.wrap(writeBuffer, 0, writeBuffer.capacity());
        }

        public MqttSessionExpirySignalBuilder expiry()
        {
            signalRW.kind(MqttSessionSignalType.EXPIRY.value());

            return new MqttSessionExpirySignalBuilder();
        }

        public MqttSessionWillSignalBuilder will()
        {
            signalRW.kind(MqttSessionSignalType.WILL.value());

            return new MqttSessionWillSignalBuilder();
        }

        public MqttSessionExpirySignalLongBuilder expiryLong()
        {
            signalRW.kind(MqttSessionSignalType.EXPIRY_LONG.value());

            return new MqttSessionExpirySignalLongBuilder();
        }

        public MqttSessionWillSignalLongBuilder willLong()
        {
            signalRW.kind(MqttSessionSignalType.WILL_LONG.value());

            return new MqttSessionWillSignalLongBuilder();
        }

        public byte[] build()
        {
            final MqttSessionSignalFW signal = signalRO;
            final byte[] array = new byte[signal.sizeof()];
            signal.buffer().getBytes(signal.offset(), array);
            return array;
        }

        public final class MqttSessionWillSignalBuilder
        {
            private final MqttWillSignalFW.Builder willSignalRW = new MqttWillSignalFW.Builder();

            private MqttSessionWillSignalBuilder()
            {
                willSignalRW.wrap(writeBuffer, MqttSessionSignalFW.FIELD_OFFSET_WILL, writeBuffer.capacity());
            }

            public MqttSessionWillSignalBuilder clientId(
                String clientId)
            {
                willSignalRW.clientId(clientId);
                return this;
            }

            public MqttSessionWillSignalBuilder delay(
                int delay)
            {
                willSignalRW.delay(delay);
                return this;
            }

            public MqttSessionWillSignalBuilder deliverAt(
                long deliverAt)
            {
                willSignalRW.deliverAt(deliverAt);
                return this;
            }

            public MqttSessionWillSignalBuilder lifetimeId(
                String lifetimeId)
            {
                willSignalRW.lifetimeId(lifetimeId);
                return this;
            }

            public MqttSessionWillSignalBuilder willId(
                String willId)
            {
                willSignalRW.willId(willId);
                return this;
            }

            public MqttSessionWillSignalBuilder instanceId(
                String instanceId)
            {
                willSignalRW.instanceId(instanceId);
                return this;
            }

            public MqttSessionSignalBuilder build()
            {
                final MqttWillSignalFW willSignal = willSignalRW.build();
                signalRO.wrap(writeBuffer, 0, willSignal.limit());
                return MqttSessionSignalBuilder.this;
            }
        }

        public final class MqttSessionExpirySignalBuilder
        {
            private final MqttExpirySignalFW.Builder expirySignalRW = new MqttExpirySignalFW.Builder();

            private MqttSessionExpirySignalBuilder()
            {
                expirySignalRW.wrap(writeBuffer, MqttSessionSignalFW.FIELD_OFFSET_EXPIRY, writeBuffer.capacity());
            }

            public MqttSessionExpirySignalBuilder clientId(
                String clientId)
            {
                expirySignalRW.clientId(clientId);
                return this;
            }

            public MqttSessionExpirySignalBuilder delay(
                int delay)
            {
                expirySignalRW.delay(delay);
                return this;
            }

            public MqttSessionExpirySignalBuilder expireAt(
                long expireAt)
            {
                expirySignalRW.expireAt(expireAt);
                return this;
            }

            public MqttSessionExpirySignalBuilder instanceId(
                String instanceId)
            {
                expirySignalRW.instanceId(instanceId);
                return this;
            }

            public MqttSessionSignalBuilder build()
            {
                final MqttExpirySignalFW expirySignal = expirySignalRW.build();
                signalRO.wrap(writeBuffer, 0, expirySignal.limit());
                return MqttSessionSignalBuilder.this;
            }
        }

        public final class MqttSessionExpirySignalLongBuilder
        {
            private final MqttExpirySignalLongFW.Builder expirySignalRW = new MqttExpirySignalLongFW.Builder();

            private MqttSessionExpirySignalLongBuilder()
            {
                expirySignalRW.wrap(writeBuffer, MqttSessionSignalFW.FIELD_OFFSET_EXPIRY_LONG, writeBuffer.capacity());
            }

            public MqttSessionExpirySignalLongBuilder clientId(
                String clientId)
            {
                expirySignalRW.clientId(clientId);
                return this;
            }

            public MqttSessionExpirySignalLongBuilder delay(
                long delay)
            {
                expirySignalRW.delay(delay);
                return this;
            }

            public MqttSessionExpirySignalLongBuilder expireAt(
                long expireAt)
            {
                expirySignalRW.expireAt(expireAt);
                return this;
            }

            public MqttSessionExpirySignalLongBuilder instanceId(
                String instanceId)
            {
                expirySignalRW.instanceId(instanceId);
                return this;
            }

            public MqttSessionSignalBuilder build()
            {
                final MqttExpirySignalLongFW expirySignal = expirySignalRW.build();
                signalRO.wrap(writeBuffer, 0, expirySignal.limit());
                return MqttSessionSignalBuilder.this;
            }
        }

        public final class MqttSessionWillSignalLongBuilder
        {
            private final MqttWillSignalLongFW.Builder willSignalRW = new MqttWillSignalLongFW.Builder();

            private MqttSessionWillSignalLongBuilder()
            {
                willSignalRW.wrap(writeBuffer, MqttSessionSignalFW.FIELD_OFFSET_WILL_LONG, writeBuffer.capacity());
            }

            public MqttSessionWillSignalLongBuilder clientId(
                String clientId)
            {
                willSignalRW.clientId(clientId);
                return this;
            }

            public MqttSessionWillSignalLongBuilder delay(
                long delay)
            {
                willSignalRW.delay(delay);
                return this;
            }

            public MqttSessionWillSignalLongBuilder deliverAt(
                long deliverAt)
            {
                willSignalRW.deliverAt(deliverAt);
                return this;
            }

            public MqttSessionWillSignalLongBuilder lifetimeId(
                String lifetimeId)
            {
                willSignalRW.lifetimeId(lifetimeId);
                return this;
            }

            public MqttSessionWillSignalLongBuilder willId(
                String willId)
            {
                willSignalRW.willId(willId);
                return this;
            }

            public MqttSessionWillSignalLongBuilder instanceId(
                String instanceId)
            {
                willSignalRW.instanceId(instanceId);
                return this;
            }

            public MqttSessionSignalBuilder build()
            {
                final MqttWillSignalLongFW willSignal = willSignalRW.build();
                signalRO.wrap(writeBuffer, 0, willSignal.limit());
                return MqttSessionSignalBuilder.this;
            }
        }
    }

    public static final class MqttBeginExMatcherBuilder
    {
        private final DirectBufferEx bufferRO = new UnsafeBufferEx();

        private final MqttBeginExFW beginExRO = new MqttBeginExFW();

        private Long compositeId;
        private Integer typeId;
        private Integer kind;
        private Predicate<MqttBeginExFW> caseMatcher;

        public MqttPublishBeginExMatcherBuilder publish()
        {
            final MqttPublishBeginExMatcherBuilder matcherBuilder = new MqttPublishBeginExMatcherBuilder();

            this.kind = MqttExtensionKind.PUBLISH.value();
            this.caseMatcher = matcherBuilder::match;
            return matcherBuilder;
        }

        public MqttSubscribeBeginExMatcherBuilder subscribe()
        {
            final MqttSubscribeBeginExMatcherBuilder matcherBuilder = new MqttSubscribeBeginExMatcherBuilder();

            this.kind = MqttExtensionKind.SUBSCRIBE.value();
            this.caseMatcher = matcherBuilder::match;
            return matcherBuilder;
        }

        public MqttSessionBeginExMatcherBuilder session()
        {
            final MqttSessionBeginExMatcherBuilder matcherBuilder = new MqttSessionBeginExMatcherBuilder();

            this.kind = MqttExtensionKind.SESSION.value();
            this.caseMatcher = matcherBuilder::match;
            return matcherBuilder;
        }

        public MqttBeginExMatcherBuilder compositeId(
            long compositeId)
        {
            this.compositeId = compositeId;
            return this;
        }

        public MqttBeginExMatcherBuilder typeId(
            int typeId)
        {
            this.typeId = typeId;
            return this;
        }

        public BytesMatcher build()
        {
            return typeId != null || kind != null ? this::match : buf -> null;
        }

        private MqttBeginExFW match(
            ByteBuffer byteBuf) throws Exception
        {
            if (!byteBuf.hasRemaining())
            {
                return null;
            }

            bufferRO.wrap(byteBuf);
            final MqttBeginExFW beginEx = beginExRO.tryWrap(bufferRO, byteBuf.position(), byteBuf.capacity());

            if (beginEx != null &&
                matchCompositeId(beginEx) &&
                matchTypeId(beginEx) &&
                matchKind(beginEx) &&
                matchCase(beginEx))
            {
                byteBuf.position(byteBuf.position() + beginEx.sizeof());
                return beginEx;
            }

            throw new Exception(beginEx.toString());
        }

        private boolean matchCompositeId(
            final MqttBeginExFW beginEx)
        {
            return compositeId == null || compositeId == beginEx.compositeId();
        }

        private boolean matchTypeId(
            final MqttBeginExFW beginEx)
        {
            return typeId == null || typeId == beginEx.typeId();
        }

        private boolean matchKind(
            final MqttBeginExFW beginEx)
        {
            return kind == null || kind == beginEx.kind();
        }

        private boolean matchCase(
            final MqttBeginExFW beginEx) throws Exception
        {
            return caseMatcher == null || caseMatcher.test(beginEx);
        }

        public final class MqttPublishBeginExMatcherBuilder
        {
            private String16FW clientId;
            private String16FW topic;
            private Integer flags;
            private Integer qos;

            private MqttPublishBeginExMatcherBuilder()
            {
            }
            public MqttPublishBeginExMatcherBuilder clientId(
                String clientId)
            {
                this.clientId = new String16FW(clientId);
                return this;
            }

            public MqttPublishBeginExMatcherBuilder topic(
                String topic)
            {
                this.topic = new String16FW(topic);
                return this;
            }

            public MqttPublishBeginExMatcherBuilder flags(
                String... flags)
            {
                this.flags = Arrays.stream(flags)
                    .mapToInt(flag -> 1 << MqttPublishFlags.valueOf(flag).ordinal())
                    .reduce(0, (a, b) -> a | b);
                return this;
            }

            public MqttPublishBeginExMatcherBuilder qos(
                int qos)
            {
                this.qos = qos;
                return this;
            }

            public MqttBeginExMatcherBuilder build()
            {
                return MqttBeginExMatcherBuilder.this;
            }

            private boolean match(
                MqttBeginExFW beginEx)
            {
                final MqttPublishBeginExFW publishBeginEx = beginEx.publish();
                return matchClientId(publishBeginEx) &&
                    matchTopic(publishBeginEx) &&
                    matchFlags(publishBeginEx) &&
                    matchQos(publishBeginEx);
            }

            private boolean matchClientId(
                final MqttPublishBeginExFW publishBeginEx)
            {
                return clientId == null || clientId.equals(publishBeginEx.clientId());
            }

            private boolean matchTopic(
                final MqttPublishBeginExFW publishBeginEx)
            {
                return topic == null || topic.equals(publishBeginEx.topic());
            }

            private boolean matchFlags(
                final MqttPublishBeginExFW publishBeginEx)
            {
                return flags == null || flags == publishBeginEx.flags();
            }

            private boolean matchQos(
                final MqttPublishBeginExFW publishBeginEx)
            {
                return qos == null || qos == publishBeginEx.qos();
            }
        }

        public final class MqttSubscribeBeginExMatcherBuilder
        {
            private String16FW clientId;
            private Integer qos;
            private Array32FW.Builder<MqttTopicFilterFW.Builder, MqttTopicFilterFW> filters;
            private Long generation;
            private Array32FW.Builder<MqttPacketFW.Builder, MqttPacketFW> packets;
            private byte[] outbound;
            private boolean withoutOutbound;
            private Integer capabilities;

            private MqttSubscribeBeginExMatcherBuilder()
            {
            }
            public MqttSubscribeBeginExMatcherBuilder clientId(
                String clientId)
            {
                this.clientId = new String16FW(clientId);
                return this;
            }

            public MqttSubscribeBeginExMatcherBuilder capabilities(
                String... capabilityNames)
            {
                this.capabilities = Arrays.stream(capabilityNames)
                    .mapToInt(flag -> 1 << MqttServerCapabilities.valueOf(flag).value())
                    .reduce(0, (a, b) -> a | b);
                return this;
            }

            public MqttSubscribeBeginExMatcherBuilder qos(
                String qosName)
            {
                this.qos = MqttQoS.valueOf(qosName).ordinal();
                return this;
            }

            public MqttSubscribeBeginExMatcherBuilder filter(
                String pattern)
            {
                if (filters == null)
                {
                    this.filters = new Array32FW.Builder<>(new MqttTopicFilterFW.Builder(), new MqttTopicFilterFW())
                        .wrap(new UnsafeBufferEx(new byte[1024]), 0, 1024);
                }
                filters.item(i -> i
                    .pattern(pattern));
                return this;
            }

            public MqttSubscribeBeginExMatcherBuilder filter(
                String pattern,
                int id)
            {
                if (filters == null)
                {
                    this.filters = new Array32FW.Builder<>(new MqttTopicFilterFW.Builder(), new MqttTopicFilterFW())
                        .wrap(new UnsafeBufferEx(new byte[1024]), 0, 1024);
                }
                filters.item(i -> i
                    .subscriptionId(id)
                    .pattern(pattern));
                return this;
            }

            public MqttSubscribeBeginExMatcherBuilder filter(
                String pattern,
                int id,
                String qosName,
                String... flagNames)
            {
                if (filters == null)
                {
                    this.filters = new Array32FW.Builder<>(new MqttTopicFilterFW.Builder(), new MqttTopicFilterFW())
                        .wrap(new UnsafeBufferEx(new byte[1024]), 0, 1024);
                }

                int flags = Arrays.stream(flagNames)
                    .mapToInt(f -> 1 << MqttSubscribeFlags.valueOf(f).ordinal())
                    .reduce(0, (a, b) -> a | b);
                int qos = MqttQoS.valueOf(qosName).ordinal();
                filters.item(i -> i
                    .subscriptionId(id)
                    .qos(qos)
                    .flags(flags)
                    .pattern(pattern));
                return this;
            }

            public MqttSubscribeBeginExMatcherBuilder sharedFilter(
                String shareName,
                String pattern,
                int id,
                String qosName,
                String... flagNames)
            {
                if (filters == null)
                {
                    this.filters = new Array32FW.Builder<>(new MqttTopicFilterFW.Builder(), new MqttTopicFilterFW())
                        .wrap(new UnsafeBufferEx(new byte[1024]), 0, 1024);
                }

                int flags = Arrays.stream(flagNames)
                    .mapToInt(f -> 1 << MqttSubscribeFlags.valueOf(f).ordinal())
                    .reduce(0, (a, b) -> a | b);
                int qos = MqttQoS.valueOf(qosName).ordinal();
                filters.item(i -> i
                    .subscriptionId(id)
                    .qos(qos)
                    .flags(flags)
                    .pattern(pattern)
                    .shareName(shareName));
                return this;
            }

            public MqttSubscribeBeginExMatcherBuilder generation(
                long generation)
            {
                this.generation = generation;
                return this;
            }

            public MqttSubscribeBeginExMatcherBuilder outbound(
                byte[] outbound)
            {
                this.outbound = outbound;
                return this;
            }

            public MqttSubscribeBeginExMatcherBuilder outboundText(
                String outbound)
            {
                return outbound(outbound.getBytes(UTF_8));
            }

            public MqttSubscribeBeginExMatcherBuilder withoutOutbound()
            {
                this.withoutOutbound = true;
                return this;
            }

            public MqttSubscribeBeginExMatcherBuilder packet(
                int packetId,
                String state,
                String qosName,
                String filter,
                String metadata)
            {
                final int packetState = MqttPacketState.valueOf(state).value();
                final int qos = MqttQoS.valueOf(qosName).ordinal();
                supplyPackets().item(i -> i
                    .packetId(packetId)
                    .state(packetState)
                    .qos(qos)
                    .filter(filter)
                    .metadata(m -> m.bytes(b -> b.set(metadata.getBytes(UTF_8)))));
                return this;
            }

            public MqttSubscribeBeginExMatcherBuilder sharedPacket(
                int packetId,
                String state,
                String qosName,
                String shareName,
                String filter,
                String metadata)
            {
                final int packetState = MqttPacketState.valueOf(state).value();
                final int qos = MqttQoS.valueOf(qosName).ordinal();
                supplyPackets().item(i -> i
                    .packetId(packetId)
                    .state(packetState)
                    .qos(qos)
                    .shareName(shareName)
                    .filter(filter)
                    .metadata(m -> m.bytes(b -> b.set(metadata.getBytes(UTF_8)))));
                return this;
            }

            public MqttSubscribeBeginExMatcherBuilder noPackets()
            {
                supplyPackets();
                return this;
            }

            public MqttSubscribeBeginExMatcherBuilder sharedPacketBytes(
                int packetId,
                String state,
                String qosName,
                String shareName,
                String filter,
                byte[] metadata)
            {
                final int packetState = MqttPacketState.valueOf(state).value();
                final int qos = MqttQoS.valueOf(qosName).ordinal();
                supplyPackets().item(i -> i
                    .packetId(packetId)
                    .state(packetState)
                    .qos(qos)
                    .shareName(shareName)
                    .filter(filter)
                    .metadata(m -> m.bytes(b -> b.set(metadata))));
                return this;
            }

            public MqttBeginExMatcherBuilder build()
            {
                return MqttBeginExMatcherBuilder.this;
            }

            private Array32FW.Builder<MqttPacketFW.Builder, MqttPacketFW> supplyPackets()
            {
                if (packets == null)
                {
                    this.packets = new Array32FW.Builder<>(new MqttPacketFW.Builder(), new MqttPacketFW())
                        .wrap(new UnsafeBufferEx(new byte[1024]), 0, 1024);
                }
                return packets;
            }

            private boolean match(
                MqttBeginExFW beginEx)
            {
                final MqttSubscribeBeginExFW subscribeBeginEx = beginEx.subscribe();
                return matchClientId(subscribeBeginEx) &&
                    matchQos(subscribeBeginEx) &&
                    matchFilters(subscribeBeginEx) &&
                    matchGeneration(subscribeBeginEx) &&
                    matchPackets(subscribeBeginEx) &&
                    matchOutbound(subscribeBeginEx) &&
                    (capabilities == null || capabilities == subscribeBeginEx.capabilities());
            }

            private boolean matchOutbound(
                final MqttSubscribeBeginExFW subscribeBeginEx)
            {
                final OctetsFW actual = subscribeBeginEx.outbound();
                final boolean absent = actual == null || actual.sizeof() == 0;
                boolean match = withoutOutbound ? absent : outbound == null;

                if (!match && !withoutOutbound && !absent && actual.sizeof() == outbound.length)
                {
                    final byte[] actualBytes = new byte[actual.sizeof()];
                    actual.buffer().getBytes(actual.offset(), actualBytes);
                    match = Arrays.equals(outbound, actualBytes);
                }

                return match;
            }

            private boolean matchGeneration(
                final MqttSubscribeBeginExFW subscribeBeginEx)
            {
                return generation == null || generation == subscribeBeginEx.generation();
            }

            private boolean matchPackets(
                final MqttSubscribeBeginExFW subscribeBeginEx)
            {
                return packets == null || packets.build().equals(subscribeBeginEx.packets());
            }

            private boolean matchClientId(
                final MqttSubscribeBeginExFW subscribeBeginEx)
            {
                return clientId == null || clientId.equals(subscribeBeginEx.clientId());
            }

            private boolean matchQos(
                final MqttSubscribeBeginExFW subscribeBeginEx)
            {
                return qos == null || qos.equals(subscribeBeginEx.qos());
            }

            private boolean matchFilters(
                final MqttSubscribeBeginExFW subscribeBeginEx)
            {
                return filters == null || filters.build().equals(subscribeBeginEx.filters());
            }
        }

        public final class MqttSessionBeginExMatcherBuilder
        {
            private String16FW clientId;
            private List<Integer> packetIds;
            private Integer expiry;
            private Integer flags;
            private Integer capabilities;
            private Integer subscribeQosMax;
            private Integer publishQosMax;
            private Integer packetSizeMax;
            private byte[] inbound;

            private MqttSessionBeginExMatcherBuilder()
            {
                packetIds = new ArrayList<>();
            }

            public MqttSessionBeginExMatcherBuilder clientId(
                String clientId)
            {
                this.clientId = new String16FW(clientId);
                return this;
            }

            public MqttSessionBeginExMatcherBuilder expiry(
                int expiry)
            {
                this.expiry = expiry;
                return this;
            }

            public MqttSessionBeginExMatcherBuilder packetId(
                int packetId)
            {
                this.packetIds.add(packetId);
                return this;
            }

            public MqttSessionBeginExMatcherBuilder inbound(
                String inbound)
            {
                return inboundBytes(inbound.getBytes(UTF_8));
            }

            public MqttSessionBeginExMatcherBuilder inboundBytes(
                byte[] inbound)
            {
                this.inbound = inbound;
                return this;
            }

            public MqttSessionBeginExMatcherBuilder subscribeQosMax(
                int subscribeQosMax)
            {
                this.subscribeQosMax = subscribeQosMax;
                return this;
            }

            public MqttSessionBeginExMatcherBuilder publishQosMax(
                int publishQosMax)
            {
                this.publishQosMax = publishQosMax;
                return this;
            }

            public MqttSessionBeginExMatcherBuilder capabilities(
                String... capabilityNames)
            {
                this.capabilities = Arrays.stream(capabilityNames)
                    .mapToInt(flag -> 1 << MqttServerCapabilities.valueOf(flag).value())
                    .reduce(0, (a, b) -> a | b);
                return this;
            }

            public MqttSessionBeginExMatcherBuilder packetSizeMax(
                int packetSizeMax)
            {
                this.packetSizeMax = packetSizeMax;
                return this;
            }

            public MqttSessionBeginExMatcherBuilder flags(
                String... flagNames)
            {
                this.flags = Arrays.stream(flagNames)
                    .mapToInt(flag -> 1 << MqttSessionFlags.valueOf(flag).value())
                    .reduce(0, (a, b) -> a | b);
                return this;
            }

            public MqttBeginExMatcherBuilder build()
            {
                return MqttBeginExMatcherBuilder.this;
            }

            private boolean match(
                MqttBeginExFW beginEx)
            {
                final MqttSessionBeginExFW sessionBeginEx = beginEx.session();
                return matchFlags(sessionBeginEx) &&
                    matchClientId(sessionBeginEx) &&
                    matchPacketIds(sessionBeginEx) &&
                    matchInbound(sessionBeginEx) &&
                    matchExpiry(sessionBeginEx) &&
                    matchSubscribeQosMax(sessionBeginEx) &&
                    matchPublishQosMax(sessionBeginEx) &&
                    matchPacketSizeMax(sessionBeginEx) &&
                    matchCapabilities(sessionBeginEx);
            }

            private boolean matchClientId(
                final MqttSessionBeginExFW sessionBeginEx)
            {
                return clientId == null || clientId.equals(sessionBeginEx.clientId());
            }

            private boolean matchPacketIds(
                final MqttSessionBeginExFW sessionBeginEx)
            {
                final PrimitiveIterator.OfInt ids = sessionBeginEx.packetIds();

                boolean match = packetIds == null || packetIds.isEmpty();
                while (!match && ids.hasNext())
                {
                    match = packetIds.contains(ids.nextInt());
                }
                return match;
            }

            private boolean matchInbound(
                final MqttSessionBeginExFW sessionBeginEx)
            {
                boolean match = inbound == null;
                if (!match)
                {
                    final int length = sessionBeginEx.inbound() == null ? 0 : sessionBeginEx.inbound().sizeof();
                    final byte[] actual = new byte[length];
                    if (length > 0)
                    {
                        sessionBeginEx.inbound().buffer().getBytes(sessionBeginEx.inbound().offset(), actual);
                    }
                    match = Arrays.equals(inbound, actual);
                }
                return match;
            }

            private boolean matchSubscribeQosMax(
                final MqttSessionBeginExFW sessionBeginEx)
            {
                return subscribeQosMax == null || subscribeQosMax == sessionBeginEx.subscribeQosMax();
            }

            private boolean matchPublishQosMax(
                final MqttSessionBeginExFW sessionBeginEx)
            {
                return publishQosMax == null || publishQosMax == sessionBeginEx.publishQosMax();
            }

            private boolean matchPacketSizeMax(
                final MqttSessionBeginExFW sessionBeginEx)
            {
                return packetSizeMax == null || packetSizeMax == sessionBeginEx.packetSizeMax();
            }

            private boolean matchCapabilities(
                final MqttSessionBeginExFW sessionBeginEx)
            {
                return capabilities == null || capabilities == sessionBeginEx.capabilities();
            }

            private boolean matchExpiry(
                final MqttSessionBeginExFW sessionBeginEx)
            {
                return expiry == null || expiry == sessionBeginEx.expiry();
            }

            private boolean matchFlags(
                final MqttSessionBeginExFW sessionBeginEx)
            {
                return flags == null || flags == sessionBeginEx.flags();
            }
        }
    }

    public static final class MqttDataExMatcherBuilder
    {
        private final DirectBufferEx bufferRO = new UnsafeBufferEx();

        private final MqttDataExFW dataExRo = new MqttDataExFW();

        private Integer typeId;
        private Integer kind;
        private Predicate<MqttDataExFW> caseMatcher;

        public MqttSubscribeDataExMatcherBuilder subscribe()
        {
            final MqttSubscribeDataExMatcherBuilder matcherBuilder = new MqttSubscribeDataExMatcherBuilder();

            this.kind = MqttExtensionKind.SUBSCRIBE.value();
            this.caseMatcher = matcherBuilder::match;
            return matcherBuilder;
        }

        public MqttPublishDataExMatcherBuilder publish()
        {
            final MqttPublishDataExMatcherBuilder matcherBuilder = new MqttPublishDataExMatcherBuilder();

            this.kind = MqttExtensionKind.PUBLISH.value();
            this.caseMatcher = matcherBuilder::match;
            return matcherBuilder;
        }

        public MqttDataExMatcherBuilder typeId(
            int typeId)
        {
            this.typeId = typeId;
            return this;
        }

        public BytesMatcher build()
        {
            return typeId != null || kind != null ? this::match : buf -> null;
        }

        private MqttDataExFW match(
            ByteBuffer byteBuf) throws Exception
        {
            if (!byteBuf.hasRemaining())
            {
                return null;
            }

            bufferRO.wrap(byteBuf);
            final MqttDataExFW dataEx = dataExRo.tryWrap(bufferRO, byteBuf.position(), byteBuf.capacity());

            if (dataEx != null &&
                matchTypeId(dataEx) &&
                matchKind(dataEx) &&
                matchCase(dataEx))
            {
                byteBuf.position(byteBuf.position() + dataEx.sizeof());
                return dataEx;
            }

            throw new Exception(dataEx.toString());
        }

        private boolean matchTypeId(
            final MqttDataExFW dataEx)
        {
            return typeId == null || typeId == dataEx.typeId();
        }

        private boolean matchKind(
            final MqttDataExFW dataEx)
        {
            return kind == null || kind == dataEx.kind();
        }

        private boolean matchCase(
            final MqttDataExFW dataEx) throws Exception
        {
            return caseMatcher == null || caseMatcher.test(dataEx);
        }

        public final class MqttSubscribeDataExMatcherBuilder
        {
            private MqttBinaryFW.Builder correlationRW;
            private final DirectBufferEx correlationRO = new UnsafeBufferEx(0, 0);
            private MqttBinaryFW.Builder metadataRW;
            private final DirectBufferEx metadataRO = new UnsafeBufferEx(0, 0);
            private String16FW topic;
            private Integer packetId;
            private Integer qos;
            private Integer flags;
            private Integer expiryInterval = -1;
            private String16FW contentType;
            private MqttPayloadFormatFW format;
            private String16FW responseTopic;
            private Array32FW.Builder<MqttUserPropertyFW.Builder, MqttUserPropertyFW> userPropertiesRW;
            private Array32FW.Builder<Varint32FW.Builder, Varint32FW> subscriptionIdsRW;
            private Integer deferred;

            private MqttSubscribeDataExMatcherBuilder()
            {
            }

            public MqttSubscribeDataExMatcherBuilder deferred(
                int deferred)
            {
                this.deferred = deferred;
                return this;
            }

            public MqttSubscribeDataExMatcherBuilder topic(
                String topic)
            {
                this.topic = new String16FW(topic);
                return this;
            }

            public MqttSubscribeDataExMatcherBuilder packetId(
                int packetId)
            {
                this.packetId = packetId;
                return this;
            }

            public MqttSubscribeDataExMatcherBuilder qos(
                String qos)
            {
                this.qos = MqttQoS.valueOf(qos).ordinal();
                return this;
            }

            public MqttSubscribeDataExMatcherBuilder flags(
                String... flagNames)
            {
                int flags = Arrays.stream(flagNames)
                    .mapToInt(flag -> 1 << MqttPublishFlags.valueOf(flag).ordinal())
                    .reduce(0, (a, b) -> a | b);
                this.flags = flags;
                return this;
            }

            public MqttSubscribeDataExMatcherBuilder subscriptionId(
                int subscriptionId)
            {
                if (subscriptionIdsRW == null)
                {
                    this.subscriptionIdsRW =
                        new Array32FW.Builder<>(new Varint32FW.Builder(), new Varint32FW())
                            .wrap(new UnsafeBufferEx(new byte[1024]), 0, 1024);
                }
                subscriptionIdsRW.item(p -> p.set(subscriptionId));
                return this;
            }

            public MqttSubscribeDataExMatcherBuilder expiryInterval(
                int expiryInterval)
            {
                this.expiryInterval = expiryInterval;
                return this;
            }

            public MqttSubscribeDataExMatcherBuilder contentType(
                String contentType)
            {
                this.contentType = new String16FW(contentType);
                return this;
            }

            public MqttSubscribeDataExMatcherBuilder format(
                String format)
            {
                MqttPayloadFormatFW.Builder builder =
                    new MqttPayloadFormatFW.Builder().wrap(new UnsafeBufferEx(new byte[1024]), 0, 1024);
                this.format = builder.set(MqttPayloadFormat.valueOf(format)).build();
                return this;
            }

            public MqttSubscribeDataExMatcherBuilder responseTopic(
                String topic)
            {
                this.responseTopic = new String16FW(topic);
                return this;
            }

            public MqttSubscribeDataExMatcherBuilder correlation(
                String correlation)
            {
                assert correlationRW == null;
                correlationRW = new MqttBinaryFW.Builder().wrap(new UnsafeBufferEx(new byte[1024]), 0, 1024);

                correlationRO.wrap(correlation.getBytes(UTF_8));
                correlationRW.bytes(correlationRO, 0, correlationRO.capacity());

                return this;
            }

            public MqttSubscribeDataExMatcherBuilder correlationBytes(
                byte[] correlation)
            {
                assert correlationRW == null;
                correlationRW = new MqttBinaryFW.Builder().wrap(new UnsafeBufferEx(new byte[1024]), 0, 1024);

                correlationRO.wrap(correlation);
                correlationRW.bytes(correlationRO, 0, correlationRO.capacity());

                return this;
            }

            public MqttSubscribeDataExMatcherBuilder metadata(
                String metadata)
            {
                assert metadataRW == null;
                metadataRW = new MqttBinaryFW.Builder().wrap(new UnsafeBufferEx(new byte[1024]), 0, 1024);

                metadataRO.wrap(metadata.getBytes(UTF_8));
                metadataRW.bytes(metadataRO, 0, metadataRO.capacity());

                return this;
            }

            public MqttSubscribeDataExMatcherBuilder metadataBytes(
                byte[] metadata)
            {
                assert metadataRW == null;
                metadataRW = new MqttBinaryFW.Builder().wrap(new UnsafeBufferEx(new byte[1024]), 0, 1024);

                metadataRO.wrap(metadata);
                metadataRW.bytes(metadataRO, 0, metadataRO.capacity());

                return this;
            }

            public MqttSubscribeDataExMatcherBuilder userProperty(
                String name,
                String value)
            {
                if (userPropertiesRW == null)
                {
                    this.userPropertiesRW =
                        new Array32FW.Builder<>(new MqttUserPropertyFW.Builder(), new MqttUserPropertyFW())
                            .wrap(new UnsafeBufferEx(new byte[1024]), 0, 1024);
                }
                userPropertiesRW.item(p -> p.key(name).value(value));
                return this;
            }

            public MqttDataExMatcherBuilder build()
            {
                return MqttDataExMatcherBuilder.this;
            }

            private boolean match(
                MqttDataExFW dataEx)
            {
                final MqttSubscribeDataExFW subscribeDataEx = dataEx.subscribe();
                return matchDeferred(subscribeDataEx) &&
                    matchTopic(subscribeDataEx) &&
                    matchPacketId(subscribeDataEx) &&
                    matchQos(subscribeDataEx) &&
                    matchFlags(subscribeDataEx) &&
                    matchSubscriptionIds(subscribeDataEx) &&
                    matchExpiryInterval(subscribeDataEx) &&
                    matchContentType(subscribeDataEx) &&
                    matchFormat(subscribeDataEx) &&
                    matchResponseTopic(subscribeDataEx) &&
                    matchCorrelation(subscribeDataEx) &&
                    matchUserProperties(subscribeDataEx) &&
                    matchMetadata(subscribeDataEx);
            }

            private boolean matchDeferred(
                final MqttSubscribeDataExFW data)
            {
                return deferred == null || deferred == data.deferred();
            }

            private boolean matchTopic(
                final MqttSubscribeDataExFW data)
            {
                return topic == null || topic.equals(data.topic());
            }

            private boolean matchPacketId(
                final MqttSubscribeDataExFW data)
            {
                return packetId == null || packetId == data.packetId();
            }

            private boolean matchQos(
                final MqttSubscribeDataExFW data)
            {
                return qos == null || qos == data.qos();
            }

            private boolean matchFlags(
                final MqttSubscribeDataExFW data)
            {
                return flags == null || flags == data.flags();
            }

            private boolean matchSubscriptionIds(
                final MqttSubscribeDataExFW data)
            {
                return subscriptionIdsRW == null || subscriptionIdsRW.build().equals(data.subscriptionIds());
            }

            private boolean matchExpiryInterval(
                final MqttSubscribeDataExFW data)
            {
                return expiryInterval == null || expiryInterval == data.expiryInterval();
            }

            private boolean matchContentType(
                final MqttSubscribeDataExFW data)
            {
                return contentType == null || contentType.equals(data.contentType());
            }

            private boolean matchFormat(
                final MqttSubscribeDataExFW data)
            {
                return format == null || format.equals(data.format());
            }

            private boolean matchResponseTopic(
                final MqttSubscribeDataExFW data)
            {
                return responseTopic == null || responseTopic.equals(data.responseTopic());
            }

            private boolean matchCorrelation(
                final MqttSubscribeDataExFW data)
            {
                return correlationRW == null || correlationRW.build().equals(data.correlation());
            }

            private boolean matchMetadata(
                final MqttSubscribeDataExFW data)
            {
                return metadataRW == null || metadataRW.build().equals(data.metadata());
            }

            private boolean matchUserProperties(
                final MqttSubscribeDataExFW data)
            {
                return userPropertiesRW == null || userPropertiesRW.build().equals(data.properties());
            }
        }

        public final class MqttPublishDataExMatcherBuilder
        {
            private MqttBinaryFW.Builder correlationRW;
            private final DirectBufferEx correlationRO = new UnsafeBufferEx(0, 0);
            private String16FW topic;
            private Integer qos;
            private Integer flags;
            private Integer packetId;
            private Integer expiryInterval = -1;
            private String16FW contentType;
            private MqttPayloadFormatFW format;
            private String16FW responseTopic;
            private Array32FW.Builder<MqttUserPropertyFW.Builder, MqttUserPropertyFW> userPropertiesRW;
            private Integer deferred;

            private MqttPublishDataExMatcherBuilder()
            {
            }

            public MqttPublishDataExMatcherBuilder deferred(
                int deferred)
            {
                this.deferred = deferred;
                return this;
            }

            public MqttPublishDataExMatcherBuilder topic(
                String topic)
            {
                this.topic = new String16FW(topic);
                return this;
            }

            public MqttPublishDataExMatcherBuilder qos(
                String qos)
            {
                this.qos = MqttQoS.valueOf(qos).ordinal();
                return this;
            }

            public MqttPublishDataExMatcherBuilder flags(
                String... flags)
            {
                this.flags = Arrays.stream(flags)
                    .mapToInt(flag -> 1 << MqttPublishFlags.valueOf(flag).ordinal())
                    .reduce(0, (a, b) -> a | b);
                return this;
            }

            public MqttPublishDataExMatcherBuilder packetId(
                int packetId)
            {
                this.packetId = packetId;
                return this;
            }

            public MqttPublishDataExMatcherBuilder expiryInterval(
                int expiryInterval)
            {
                this.expiryInterval = expiryInterval;
                return this;
            }

            public MqttPublishDataExMatcherBuilder contentType(
                String contentType)
            {
                this.contentType = new String16FW(contentType);
                return this;
            }

            public MqttPublishDataExMatcherBuilder format(
                String format)
            {
                MqttPayloadFormatFW.Builder builder =
                    new MqttPayloadFormatFW.Builder().wrap(new UnsafeBufferEx(new byte[1024]), 0, 1024);
                this.format = builder.set(MqttPayloadFormat.valueOf(format)).build();
                return this;
            }

            public MqttPublishDataExMatcherBuilder responseTopic(
                String topic)
            {
                this.responseTopic = new String16FW(topic);
                return this;
            }

            public MqttPublishDataExMatcherBuilder correlation(
                String correlation)
            {
                assert correlationRW == null;
                correlationRW = new MqttBinaryFW.Builder().wrap(new UnsafeBufferEx(new byte[1024]), 0, 1024);

                correlationRO.wrap(correlation.getBytes(UTF_8));
                correlationRW.bytes(correlationRO, 0, correlationRO.capacity());

                return this;
            }

            public MqttPublishDataExMatcherBuilder correlationBytes(
                byte[] correlation)
            {
                assert correlationRW == null;
                correlationRW = new MqttBinaryFW.Builder().wrap(new UnsafeBufferEx(new byte[1024]), 0, 1024);

                correlationRO.wrap(correlation);
                correlationRW.bytes(correlationRO, 0, correlationRO.capacity());

                return this;
            }

            public MqttPublishDataExMatcherBuilder userProperty(
                String name,
                String value)
            {
                if (userPropertiesRW == null)
                {
                    this.userPropertiesRW =
                        new Array32FW.Builder<>(new MqttUserPropertyFW.Builder(), new MqttUserPropertyFW())
                            .wrap(new UnsafeBufferEx(new byte[1024]), 0, 1024);
                }
                userPropertiesRW.item(p -> p.key(name).value(value));
                return this;
            }

            public MqttDataExMatcherBuilder build()
            {
                return MqttDataExMatcherBuilder.this;
            }

            private boolean match(
                MqttDataExFW dataEx)
            {
                final MqttPublishDataExFW publishDataEx = dataEx.publish();
                return matchDeferred(publishDataEx) &&
                    matchTopic(publishDataEx) &&
                    matchQos(publishDataEx) &&
                    matchFlags(publishDataEx) &&
                    matchPacketId(publishDataEx) &&
                    matchExpiryInterval(publishDataEx) &&
                    matchContentType(publishDataEx) &&
                    matchFormat(publishDataEx) &&
                    matchResponseTopic(publishDataEx) &&
                    matchCorrelation(publishDataEx) &&
                    matchUserProperties(publishDataEx);
            }

            private boolean matchDeferred(
                final MqttPublishDataExFW data)
            {
                return deferred == null || deferred == data.deferred();
            }

            private boolean matchTopic(
                final MqttPublishDataExFW data)
            {
                return topic == null || topic.equals(data.topic());
            }

            private boolean matchQos(
                final MqttPublishDataExFW data)
            {
                return qos == null || qos == data.qos();
            }

            private boolean matchFlags(
                final MqttPublishDataExFW data)
            {
                return flags == null || flags == data.flags();
            }

            private boolean matchPacketId(
                final MqttPublishDataExFW data)
            {
                return packetId == null || packetId == data.packetId();
            }

            private boolean matchExpiryInterval(
                final MqttPublishDataExFW data)
            {
                return expiryInterval == null || expiryInterval == data.expiryInterval();
            }

            private boolean matchContentType(
                final MqttPublishDataExFW data)
            {
                return contentType == null || contentType.equals(data.contentType());
            }

            private boolean matchFormat(
                final MqttPublishDataExFW data)
            {
                return format == null || format.equals(data.format());
            }

            private boolean matchResponseTopic(
                final MqttPublishDataExFW data)
            {
                return responseTopic == null || responseTopic.equals(data.responseTopic());
            }

            private boolean matchCorrelation(
                final MqttPublishDataExFW data)
            {
                return correlationRW == null || correlationRW.build().equals(data.correlation());
            }

            private boolean matchUserProperties(
                final MqttPublishDataExFW data)
            {
                return userPropertiesRW == null || userPropertiesRW.build().equals(data.properties());
            }
        }
    }

    public static final class MqttFlushExMatcherBuilder
    {
        private final DirectBufferEx bufferRO = new UnsafeBufferEx();

        private final MqttFlushExFW flushExRo = new MqttFlushExFW();

        private Integer typeId;
        private Integer kind;
        private Predicate<MqttFlushExFW> caseMatcher;

        public MqttPublishFlushExMatcherBuilder publish()
        {
            final MqttPublishFlushExMatcherBuilder matcherBuilder = new MqttPublishFlushExMatcherBuilder();

            this.kind = MqttExtensionKind.PUBLISH.value();
            this.caseMatcher = matcherBuilder::match;
            return matcherBuilder;
        }

        public MqttSubscribeFlushExMatcherBuilder subscribe()
        {
            final MqttSubscribeFlushExMatcherBuilder matcherBuilder = new MqttSubscribeFlushExMatcherBuilder();

            this.kind = MqttExtensionKind.SUBSCRIBE.value();
            this.caseMatcher = matcherBuilder::match;
            return matcherBuilder;
        }

        public MqttSessionFlushExMatcherBuilder session()
        {
            final MqttSessionFlushExMatcherBuilder matcherBuilder = new MqttSessionFlushExMatcherBuilder();

            this.kind = MqttExtensionKind.SESSION.value();
            this.caseMatcher = matcherBuilder::match;
            return matcherBuilder;
        }

        public MqttFlushExMatcherBuilder typeId(
            int typeId)
        {
            this.typeId = typeId;
            return this;
        }

        public BytesMatcher build()
        {
            return typeId != null || kind != null ? this::match : buf -> null;
        }

        private MqttFlushExFW match(
            ByteBuffer byteBuf) throws Exception
        {
            if (!byteBuf.hasRemaining())
            {
                return null;
            }

            bufferRO.wrap(byteBuf);
            final MqttFlushExFW flushEx = flushExRo.tryWrap(bufferRO, byteBuf.position(), byteBuf.capacity());

            if (flushEx != null &&
                matchTypeId(flushEx) &&
                matchKind(flushEx) &&
                matchCase(flushEx))
            {
                byteBuf.position(byteBuf.position() + flushEx.sizeof());
                return flushEx;
            }

            throw new Exception(flushEx.toString());
        }

        private boolean matchTypeId(
            final MqttFlushExFW flushEx)
        {
            return typeId == null || typeId == flushEx.typeId();
        }

        private boolean matchKind(
            final MqttFlushExFW flushEx)
        {
            return kind == null || kind == flushEx.kind();
        }

        private boolean matchCase(
            final MqttFlushExFW flushEx) throws Exception
        {
            return caseMatcher == null || caseMatcher.test(flushEx);
        }

        public final class MqttPublishFlushExMatcherBuilder
        {
            private Integer packetId;
            private Integer reasonCode;

            private MqttPublishFlushExMatcherBuilder()
            {
            }

            public MqttPublishFlushExMatcherBuilder packetId(
                int packetId)
            {
                this.packetId = packetId;
                return this;
            }

            public MqttPublishFlushExMatcherBuilder reasonCode(
                int reasonCode)
            {
                this.reasonCode = reasonCode;
                return this;
            }

            public MqttFlushExMatcherBuilder build()
            {
                return MqttFlushExMatcherBuilder.this;
            }

            private boolean match(
                MqttFlushExFW flushEx)
            {
                final MqttPublishFlushExFW publishFlushEx = flushEx.publish();
                return matchPacketId(publishFlushEx) &&
                    matchReasonCode(publishFlushEx);
            }

            private boolean matchPacketId(
                final MqttPublishFlushExFW flush)
            {
                return packetId == null || packetId == flush.packetId();
            }

            private boolean matchReasonCode(
                final MqttPublishFlushExFW flush)
            {
                return reasonCode == null || reasonCode == flush.reasonCode();
            }
        }

        public final class MqttSubscribeFlushExMatcherBuilder
        {
            private byte[] outbound;

            private MqttSubscribeFlushExMatcherBuilder()
            {
            }

            public MqttSubscribeFlushExMatcherBuilder outbound(
                byte[] outbound)
            {
                this.outbound = outbound;
                return this;
            }

            public MqttSubscribeFlushExMatcherBuilder outboundText(
                String outbound)
            {
                return outbound(outbound.getBytes(UTF_8));
            }

            public MqttFlushExMatcherBuilder build()
            {
                return MqttFlushExMatcherBuilder.this;
            }

            private boolean match(
                MqttFlushExFW flushEx)
            {
                final OctetsFW actual = flushEx.subscribe().outbound();
                boolean match = outbound == null;

                if (!match && actual != null && actual.sizeof() == outbound.length)
                {
                    final byte[] actualBytes = new byte[actual.sizeof()];
                    actual.buffer().getBytes(actual.offset(), actualBytes);
                    match = Arrays.equals(outbound, actualBytes);
                }

                return match;
            }
        }

        public final class MqttSessionFlushExMatcherBuilder
        {
            private Integer packetId;
            private byte[] inbound;

            private MqttSessionFlushExMatcherBuilder()
            {
            }

            public MqttSessionFlushExMatcherBuilder packetId(
                int packetId)
            {
                this.packetId = packetId;
                return this;
            }

            public MqttSessionFlushExMatcherBuilder inbound(
                String inbound)
            {
                return inboundBytes(inbound.getBytes(UTF_8));
            }

            public MqttSessionFlushExMatcherBuilder inboundBytes(
                byte[] inbound)
            {
                this.inbound = inbound;
                return this;
            }

            public MqttFlushExMatcherBuilder build()
            {
                return MqttFlushExMatcherBuilder.this;
            }

            private boolean match(
                MqttFlushExFW flushEx)
            {
                final MqttSessionFlushExFW sessionFlushEx = flushEx.session();
                return matchPacketId(sessionFlushEx) &&
                    matchInbound(sessionFlushEx);
            }

            private boolean matchInbound(
                final MqttSessionFlushExFW flush)
            {
                boolean match = inbound == null;
                if (!match)
                {
                    final int length = flush.inbound() == null ? 0 : flush.inbound().sizeof();
                    final byte[] actual = new byte[length];
                    if (length > 0)
                    {
                        flush.inbound().buffer().getBytes(flush.inbound().offset(), actual);
                    }
                    match = Arrays.equals(inbound, actual);
                }
                return match;
            }

            private boolean matchPacketId(
                final MqttSessionFlushExFW flush)
            {
                return packetId == null || packetId == flush.packetId();
            }
        }
    }

    public static class Mapper extends FunctionMapperSpi.Reflective
    {
        public Mapper()
        {
            super(MqttFunctions.class);
        }

        @Override
        public String getPrefixName()
        {
            return "mqtt";
        }
    }

    private MqttFunctions()
    {
        /* utility */
    }
}
