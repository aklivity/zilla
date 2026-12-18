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
package io.aklivity.zilla.runtime.binding.kafka.internal.stream;

import static io.aklivity.zilla.runtime.binding.kafka.internal.types.ProxyAddressProtocol.STREAM;
import static io.aklivity.zilla.runtime.engine.budget.BudgetCreditor.NO_BUDGET_ID;
import static io.aklivity.zilla.runtime.engine.budget.BudgetDebitor.NO_DEBITOR_INDEX;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.concurrent.Signaler.NO_CANCEL_ID;
import static java.util.Objects.requireNonNull;

import java.io.Closeable;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;
import java.util.function.UnaryOperator;

import org.agrona.LangUtil;
import org.agrona.collections.Int2IntHashMap;
import org.agrona.collections.Long2ObjectHashMap;
import org.agrona.collections.LongLongConsumer;

import io.aklivity.zilla.config.binding.kafka.KafkaSaslConfig;
import io.aklivity.zilla.config.binding.kafka.KafkaServerConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaBinding;
import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration;
import io.aklivity.zilla.runtime.binding.kafka.internal.config.KafkaBindingConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.config.KafkaRouteConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.RequestHeaderFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.ResponseHeaderFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.topic_metadata.BrokerMetadataFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.topic_metadata.MetadataRequestFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.topic_metadata.MetadataRequestPart2FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.topic_metadata.MetadataResponseFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.topic_metadata.MetadataResponsePart2FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.topic_metadata.MetadataResponsePart3FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.topic_metadata.PartitionMetadataFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.topic_metadata.TopicMetadataFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.topic_metadata.TopicMetadataPart2FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.topic_metadata.TopicNameRequestFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.ExtensionFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaBeginExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaDataExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaResetExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.ProxyBeginExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.SignalFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.budget.BudgetDebitor;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.store.StoreHandler;

public final class KafkaClientMetaFactory extends KafkaClientSaslHandshaker implements BindingHandler
{
    private static final int ERROR_NONE = 0;
    private static final int ERROR_UNKNOWN_TOPIC = 3;

    private static final int SIGNAL_NEXT_REQUEST = 1;
    private static final int SIGNAL_REFRESH = 2;

    private static final DirectBufferEx EMPTY_BUFFER = new UnsafeBufferEx();
    private static final OctetsFW EMPTY_OCTETS = new OctetsFW().wrap(EMPTY_BUFFER, 0, 0);
    private static final Consumer<OctetsFW.Builder> EMPTY_EXTENSION = ex -> {};

    private static final short METADATA_API_KEY = 3;
    private static final short METADATA_API_VERSION = 9;

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final FlushFW flushRO = new FlushFW();
    private final ResetFW resetRO = new ResetFW();
    private final WindowFW windowRO = new WindowFW();
    private final SignalFW signalRO = new SignalFW();
    private final ExtensionFW extensionRO = new ExtensionFW();
    private final KafkaBeginExFW kafkaBeginExRO = new KafkaBeginExFW();

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final KafkaBeginExFW.Builder kafkaBeginExRW = new KafkaBeginExFW.Builder();
    private final KafkaDataExFW.Builder kafkaDataExRW = new KafkaDataExFW.Builder();
    private final KafkaResetExFW.Builder kafkaResetExRW = new KafkaResetExFW.Builder();
    private final ProxyBeginExFW.Builder proxyBeginExRW = new ProxyBeginExFW.Builder();

    private final RequestHeaderFW.Builder requestHeaderRW = new RequestHeaderFW.Builder();
    private final MetadataRequestFW.Builder metadataRequestRW = new MetadataRequestFW.Builder();
    private final TopicNameRequestFW.Builder topicNameRequestRW = new TopicNameRequestFW.Builder();
    private final MetadataRequestPart2FW.Builder metadataRequestPart2RW = new MetadataRequestPart2FW.Builder();

    private final ResponseHeaderFW responseHeaderRO = new ResponseHeaderFW();
    private final MetadataResponseFW metadataResponseRO = new MetadataResponseFW();
    private final BrokerMetadataFW brokerMetadataRO = new BrokerMetadataFW();
    private final MetadataResponsePart2FW metadataResponsePart2RO = new MetadataResponsePart2FW();
    private final TopicMetadataFW topicMetadataRO = new TopicMetadataFW();
    private final TopicMetadataPart2FW topicMetadataPart2RO = new TopicMetadataPart2FW();
    private final MetadataResponsePart3FW metadataResponsePart3RO = new MetadataResponsePart3FW();
    private final PartitionMetadataFW partitionMetadataRO = new PartitionMetadataFW();

    private final KafkaMetaClientDecoder decodeSaslHandshakeResponse = this::decodeSaslHandshakeResponse;
    private final KafkaMetaClientDecoder decodeSaslHandshake = this::decodeSaslHandshake;
    private final KafkaMetaClientDecoder decodeSaslHandshakeMechanisms = this::decodeSaslHandshakeMechanisms;
    private final KafkaMetaClientDecoder decodeSaslHandshakeMechanism = this::decodeSaslHandshakeMechanism;
    private final KafkaMetaClientDecoder decodeSaslAuthenticateResponse = this::decodeSaslAuthenticateResponse;
    private final KafkaMetaClientDecoder decodeSaslAuthenticate = this::decodeSaslAuthenticate;
    private final KafkaMetaClientDecoder decodeMetaResponse = this::decodeMetaResponse;
    private final KafkaMetaClientDecoder decodeMeta = this::decodeMeta;
    private final KafkaMetaClientDecoder decodeMetaBrokers = this::decodeMetaBrokers;
    private final KafkaMetaClientDecoder decodeMetaBroker = this::decodeMetaBroker;
    private final KafkaMetaClientDecoder decodeMetaCluster = this::decodeMetaCluster;
    private final KafkaMetaClientDecoder decodeMetaTopics = this::decodeMetaTopics;
    private final KafkaMetaClientDecoder decodeMetaTopic = this::decodeMetaTopic;
    private final KafkaMetaClientDecoder decodeMetaPartitions = this::decodeMetaPartitions;
    private final KafkaMetaClientDecoder decodeMetaPartition = this::decodeMetaPartition;
    private final KafkaMetaClientDecoder decodeMetaTopicTail = this::decodeMetaTopicTail;
    private final KafkaMetaClientDecoder decodeMetaTail = this::decodeMetaTail;
    private final KafkaMetaClientDecoder decodeIgnoreAll = this::decodeIgnoreAll;
    private final KafkaMetaClientDecoder decodeReject = this::decodeReject;

    private final long maxAgeMillis;
    private final int kafkaTypeId;
    private final int proxyTypeId;
    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx extBuffer;
    private final BufferPool decodePool;
    private final BufferPool encodePool;
    private final Clock clock;
    private final Signaler signaler;
    private final BindingHandler streamFactory;
    private final UnaryOperator<KafkaSaslConfig> resolveSasl;
    private final LongFunction<KafkaBindingConfig> supplyBinding;
    private final LongFunction<KafkaClientRoute> supplyClientRoute;
    private final LongFunction<String> supplyNamespace;
    private final LongSupplier supplyTraceId;
    private final Signaler engineSignaler;
    private final LongFunction<String> supplyLocalName;
    private final LongFunction<BudgetDebitor> supplyDebitor;

    public KafkaClientMetaFactory(
        KafkaConfiguration config,
        EngineContext context,
        LongFunction<KafkaBindingConfig> supplyBinding,
        LongFunction<BudgetDebitor> supplyDebitor,
        LongFunction<KafkaClientRoute> supplyClientRoute,
        Signaler signaler,
        BindingHandler streamFactory,
        UnaryOperator<KafkaSaslConfig> resolveSasl)
    {
        super(config, context);
        this.maxAgeMillis = Math.min(config.clientMetaMaxAgeMillis(), config.clientMaxIdleMillis() >> 1);
        this.kafkaTypeId = context.supplyTypeId(KafkaBinding.NAME);
        this.proxyTypeId = context.supplyTypeId("proxy");
        this.clock = context.clock();
        this.signaler = signaler;
        this.streamFactory = streamFactory;
        this.resolveSasl = resolveSasl;
        this.writeBuffer = context.writeBuffer("write");
        this.extBuffer = context.writeBuffer("extension");
        this.decodePool = context.bufferPool();
        this.encodePool = context.bufferPool();
        this.supplyBinding = supplyBinding;
        this.supplyClientRoute = supplyClientRoute;
        this.supplyDebitor = supplyDebitor;
        this.supplyNamespace = context::supplyNamespace;
        this.supplyTraceId = context::supplyTraceId;
        this.engineSignaler = context.signaler();
        this.supplyLocalName = context::supplyLocalName;
    }

    @Override
    public MessageConsumer newStream(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length,
        MessageConsumer application)
    {
        final BeginFW begin = beginRO.wrap(buffer, index, index + length);
        final long originId = begin.originId();
        final long routedId = begin.routedId();
        final long initialId = begin.streamId();
        final long affinity = begin.affinity();
        final long authorization = begin.authorization();
        final OctetsFW extension = begin.extension();
        final ExtensionFW beginEx = extensionRO.tryWrap(extension.buffer(), extension.offset(), extension.limit());
        final KafkaBeginExFW kafkaBeginEx = beginEx != null && beginEx.typeId() == kafkaTypeId ?
                kafkaBeginExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit()) : null;

        assert kafkaBeginEx.kind() == KafkaBeginExFW.KIND_META;
        final String16FW beginTopic = kafkaBeginEx.meta().topic();
        final String topicName = beginTopic.asString();

        MessageConsumer newStream = null;

        final KafkaBindingConfig binding = supplyBinding.apply(routedId);
        final KafkaRouteConfig resolved = binding != null ? binding.resolve(authorization, topicName) : null;

        if (resolved != null && kafkaBeginEx != null)
        {
            final long resolvedId = resolved.id;
            final KafkaSaslConfig sasl = resolveSasl.apply(binding.sasl());

            final String storeKey = KafkaClientBrokers.key(
                supplyNamespace.apply(routedId), binding.name, supplyLocalName.apply(resolvedId));

            newStream = new KafkaMetaStream(
                    application,
                    originId,
                    routedId,
                    initialId,
                    affinity,
                    resolvedId,
                    topicName,
                    binding.servers(),
                    sasl,
                    binding.guard,
                    binding.store,
                    storeKey,
                    KafkaClientBrokers.metaKey(supplyNamespace.apply(routedId), binding.name,
                        supplyLocalName.apply(resolvedId), topicName))::onApplication;
        }

        return newStream;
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
        Consumer<OctetsFW.Builder> extension)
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
                .extension(extension)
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
        Consumer<OctetsFW.Builder> extension)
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
                .extension(extension)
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
        DirectBufferEx payload,
        int offset,
        int length,
        Consumer<OctetsFW.Builder> extension)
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
                .payload(payload, offset, length)
                .extension(extension)
                .build();

        receiver.accept(data.typeId(), data.buffer(), data.offset(), data.sizeof());
    }

    private void doDataNull(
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
        Consumer<OctetsFW.Builder> extension)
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
                .extension(extension)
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
        Consumer<OctetsFW.Builder> extension)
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
                .extension(extension)
                .build();

        receiver.accept(abort.typeId(), abort.buffer(), abort.offset(), abort.sizeof());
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

        sender.accept(reset.typeId(), reset.buffer(), reset.offset(), reset.sizeof());
    }

    @FunctionalInterface
    private interface KafkaMetaClientDecoder
    {
        int decode(
            KafkaMetaStream.KafkaMetaClient client,
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            MutableDirectBufferEx buffer,
            int offset,
            int progress,
            int limit);
    }

    private int decodeMetaResponse(
        KafkaMetaStream.KafkaMetaClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        decode:
        if (length != 0)
        {
            final ResponseHeaderFW responseHeader = responseHeaderRO.tryWrap(buffer, progress, limit);
            if (responseHeader == null)
            {
                break decode;
            }

            progress = responseHeader.limit();

            client.decodeableResponseBytes = responseHeader.length();
            client.decoder = decodeMeta;
        }

        return progress;
    }

    private int decodeMeta(
        KafkaMetaStream.KafkaMetaClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        decode:
        if (length != 0)
        {
            final MetadataResponseFW metadataResponse = metadataResponseRO.tryWrap(buffer, progress, limit);
            if (metadataResponse == null)
            {
                break decode;
            }

            progress = metadataResponse.limit();

            client.onDecodeMetadata();

            client.decodeableResponseBytes -= metadataResponse.sizeof();
            assert client.decodeableResponseBytes >= 0;

            client.decodeableBrokers = metadataResponse.brokerCount();
            client.decoder = decodeMetaBrokers;
        }

        return progress;
    }

    private int decodeMetaBrokers(
        KafkaMetaStream.KafkaMetaClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        if (client.decodeableBrokers == 0)
        {
            client.onDecodeBrokers();
            client.decoder = decodeMetaCluster;
        }
        else
        {
            client.decoder = decodeMetaBroker;
        }

        return progress;
    }

    private int decodeMetaBroker(
        KafkaMetaStream.KafkaMetaClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        decode:
        if (length != 0)
        {
            final BrokerMetadataFW broker = brokerMetadataRO.tryWrap(buffer, progress, limit);
            if (broker == null)
            {
                break decode;
            }

            final int brokerId = broker.nodeId();
            final String host = broker.host().asString();
            final int port = broker.port();

            client.onDecodeBroker(brokerId, host, port);

            progress = broker.limit();

            client.decodeableResponseBytes -= broker.sizeof();
            assert client.decodeableResponseBytes >= 0;

            client.decodeableBrokers--;
            assert client.decodeableBrokers >= 0;

            client.decoder = decodeMetaBrokers;
        }

        return progress;
    }

    private int decodeMetaCluster(
        KafkaMetaStream.KafkaMetaClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        decode:
        if (length != 0)
        {
            final MetadataResponsePart2FW cluster = metadataResponsePart2RO.tryWrap(buffer, progress, limit);
            if (cluster == null)
            {
                break decode;
            }

            progress = cluster.limit();

            client.decodeableResponseBytes -= cluster.sizeof();
            assert client.decodeableResponseBytes >= 0;

            client.decodeableTopics = cluster.topicCount();
            client.decoder = decodeMetaTopics;

            assert client.decodeableTopics == 1;
        }

        return progress;
    }

    private int decodeMetaTopics(
        KafkaMetaStream.KafkaMetaClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        if (client.decodeableTopics == 0)
        {
            client.decoder = decodeMetaTail;
        }
        else
        {
            client.decoder = decodeMetaTopic;
        }

        return progress;
    }

    private int decodeMetaTopic(
        KafkaMetaStream.KafkaMetaClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        decode:
        if (length != 0)
        {
            final TopicMetadataFW topicMetadata = topicMetadataRO.tryWrap(buffer, progress, limit);
            if (topicMetadata == null)
            {
                break decode;
            }

            final String topic = topicMetadata.topic().asString();
            final int topicError = topicMetadata.errorCode();

            client.onDecodeTopic(traceId, authorization, topicError, topic);

            progress = topicMetadata.limit();

            client.decodeableResponseBytes -= topicMetadata.sizeof();
            assert client.decodeableResponseBytes >= 0;

            client.decodeablePartitions = topicMetadata.partitionCount();
            client.decoder = decodeMetaPartitions;
        }

        return progress;
    }

    private int decodeMetaPartitions(
        KafkaMetaStream.KafkaMetaClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        if (client.decodeablePartitions == 0)
        {
            client.decoder = decodeMetaTopicTail;
        }
        else
        {
            client.decoder = decodeMetaPartition;
        }

        return progress;
    }

    private int decodeMetaPartition(
        KafkaMetaStream.KafkaMetaClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        decode:
        if (length != 0)
        {
            final PartitionMetadataFW partition = partitionMetadataRO.tryWrap(buffer, progress, limit);
            if (partition == null)
            {
                break decode;
            }

            final int partitionError = partition.errorCode();
            final int partitionId = partition.partitionId();
            final int leaderId = partition.leader();

            client.onDecodePartition(traceId, partitionId, leaderId, partitionError);

            progress = partition.limit();

            client.decodeableResponseBytes -= partition.sizeof();
            assert client.decodeableResponseBytes >= 0;

            client.decodeablePartitions--;
            assert client.decodeablePartitions >= 0;

            client.decoder = decodeMetaPartitions;
        }

        return progress;
    }

    private int decodeMetaTopicTail(
        KafkaMetaStream.KafkaMetaClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        decode:
        if (length != 0)
        {
            final TopicMetadataPart2FW topicTail = topicMetadataPart2RO.tryWrap(buffer, progress, limit);
            if (topicTail == null)
            {
                break decode;
            }

            progress = topicTail.limit();

            client.decodeableResponseBytes -= topicTail.sizeof();
            assert client.decodeableResponseBytes >= 0;

            client.decodeableTopics--;
            assert client.decodeableTopics >= 0;

            client.decoder = decodeMetaTopics;
        }

        return progress;
    }

    private int decodeMetaTail(
        KafkaMetaStream.KafkaMetaClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        decode:
        if (length != 0)
        {
            final MetadataResponsePart3FW tail = metadataResponsePart3RO.tryWrap(buffer, progress, limit);
            if (tail == null)
            {
                break decode;
            }

            progress = tail.limit();

            client.decodeableResponseBytes -= tail.sizeof();
            assert client.decodeableResponseBytes == 0;

            client.onDecodeMetaResponse(traceId);

            client.decoder = decodeMetaResponse;
        }

        return progress;
    }

    private int decodeIgnoreAll(
        KafkaMetaStream.KafkaMetaClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return limit;
    }

    private int decodeReject(
        KafkaMetaStream.KafkaMetaClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        client.doNetworkResetIfNecessary(traceId);
        client.decoder = decodeIgnoreAll;
        return limit;
    }

    private final class KafkaMetaStream
    {
        private final MessageConsumer application;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final long affinity;
        private final KafkaMetaClient client;
        private final KafkaClientRoute clientRoute;
        private final LongConsumer metaFlush;
        private final StoreHandler store;
        private final String storeKey;
        private final String metaKey;
        private final String lockKey;

        private Closeable metaWatch;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;
        private long replyBudgetId;

        KafkaMetaStream(
            MessageConsumer application,
            long originId,
            long routedId,
            long initialId,
            long affinity,
            long resolvedId,
            String topic,
            List<KafkaServerConfig> servers,
            KafkaSaslConfig sasl,
            GuardHandler guard,
            StoreHandler store,
            String storeKey,
            String metaKey)
        {
            this.application = application;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.affinity = affinity;
            this.store = store;
            this.storeKey = storeKey;
            this.metaKey = metaKey;
            this.lockKey = metaKey + ":lock";
            this.clientRoute = supplyClientRoute.apply(resolvedId);
            this.client = new KafkaMetaClient(routedId, resolvedId, topic, servers, sasl, guard);
            this.metaFlush = store != null ? client::doRefreshMeta : client::doEncodeRequestIfNecessary;
        }

        private void onApplication(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onApplicationBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onApplicationData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onApplicationEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onApplicationAbort(abort);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onApplicationFlush(flush);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onApplicationWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onApplicationReset(reset);
                break;
            case SignalFW.TYPE_ID:
                final SignalFW signal = signalRO.wrap(buffer, index, index + length);
                onApplicationSignal(signal);
                break;
            default:
                break;
            }
        }

        private void onApplicationSignal(
            SignalFW signal)
        {
            if (signal.signalId() == SIGNAL_REFRESH)
            {
                client.nextRequestAt = NO_CANCEL_ID;
                client.doLoadMeta(signal.traceId());
            }
        }

        private void onApplicationBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();

            state = StreamState.openingInitial(state);
            clientRoute.registerMetaFlush(metaFlush);

            if (store != null)
            {
                client.authorization = authorization;
                metaWatch = store.watch(metaKey, (k, value) -> client.onWatchMeta(value));
                client.doLoadMeta(traceId);
            }
            else
            {
                client.doNetworkBegin(traceId, authorization, affinity);
            }
        }

        private void cleanupMetaWatch()
        {
            if (metaWatch != null)
            {
                try
                {
                    metaWatch.close();
                }
                catch (IOException ex)
                {
                    LangUtil.rethrowUnchecked(ex);
                }

                metaWatch = null;
            }
        }

        private void onApplicationData(
            DataFW data)
        {
            final long traceId = data.traceId();

            client.cleanupNetwork(traceId);
        }

        private void onApplicationEnd(
            EndFW end)
        {
            final long traceId = end.traceId();
            final long authorization = end.authorization();

            state = StreamState.closeInitial(state);
            clientRoute.unregisterMetaFlush(metaFlush, traceId);
            cleanupMetaWatch();

            client.doNetworkEnd(traceId, authorization);
        }

        private void onApplicationAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            state = StreamState.closeInitial(state);
            clientRoute.unregisterMetaFlush(metaFlush, traceId);
            cleanupMetaWatch();

            client.doNetworkAbortIfNecessary(traceId);
        }

        private void onApplicationFlush(
            FlushFW flush)
        {
            final long traceId = flush.traceId();

            metaFlush.accept(traceId);
        }

        private void onApplicationWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long budgetId = window.budgetId();
            final int padding = window.padding();

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

            this.replyAck = acknowledge;
            this.replyMax = maximum;
            this.replyPad = padding;
            this.replyBudgetId = budgetId;

            assert replyAck <= replySeq;
        }

        private void onApplicationReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();

            state = StreamState.closeReply(state);

            client.doNetworkResetIfNecessary(traceId);
        }

        private boolean isApplicationReplyOpen()
        {
            return StreamState.replyOpening(state);
        }

        private void doApplicationBeginIfNecessary(
            long traceId,
            long authorization,
            String topic)
        {
            if (!StreamState.replyOpening(state))
            {
                doApplicationBegin(traceId, authorization, topic);
            }
        }

        private void doApplicationBegin(
            long traceId,
            long authorization,
            String topic)
        {
            state = StreamState.openingReply(state);

            doBegin(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, affinity,
                ex -> ex.set((b, o, l) -> kafkaBeginExRW.wrap(b, o, l)
                                                        .typeId(kafkaTypeId)
                                                        .meta(m -> m.topic(topic))
                                                        .build()
                                                        .sizeof()));
        }

        private void doApplicationData(
            long traceId,
            long authorization,
            KafkaDataExFW extension)
        {
            final int reserved = replyPad;

            doDataNull(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, replyBudgetId, reserved, extension);

            replySeq += reserved;

            assert replyAck <= replySeq;
        }

        private void doApplicationEnd(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                //client.stream = nullIfClosed(state, client.stream);
                doEnd(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                        traceId, client.authorization, EMPTY_EXTENSION);
            }
        }

        private void doApplicationAbort(
            long traceId)
        {
            state = StreamState.closeReply(StreamState.abortingReply(state));
            //client.stream = nullIfClosed(state, client.stream);
            doAbort(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, client.authorization, EMPTY_EXTENSION);
        }

        private void doApplicationWindow(
            long traceId,
            long budgetId,
            int minInitialNoAck,
            int minInitialPad,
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
                        traceId, client.authorization, budgetId, minInitialPad);
            }
        }

        private void doApplicationReset(
            long traceId,
            Flyweight extension)
        {
            state = StreamState.closeInitial(state);
            clientRoute.unregisterMetaFlush(metaFlush, traceId);
            cleanupMetaWatch();
            //client.stream = nullIfClosed(state, client.stream);

            doReset(application, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, client.authorization, extension);
        }

        private void doApplicationAbortIfNecessary(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                doApplicationAbort(traceId);
            }
        }

        private void doApplicationResetIfNecessary(
            long traceId,
            Flyweight extension)
        {
            if (StreamState.initialOpening(state) && !StreamState.initialClosed(state))
            {
                doApplicationReset(traceId, extension);
            }
        }

        private void cleanupApplication(
            long traceId,
            int error)
        {
            final KafkaResetExFW kafkaResetEx = kafkaResetExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(kafkaTypeId)
                    .error(error)
                    .build();

            cleanupApplication(traceId, kafkaResetEx);
        }

        private void cleanupApplication(
            long traceId,
            Flyweight extension)
        {
            doApplicationResetIfNecessary(traceId, extension);
            doApplicationAbortIfNecessary(traceId);
        }

        private final class KafkaMetaClient extends KafkaSaslClient
        {
            private final LongLongConsumer encodeSaslHandshakeRequest = this::doEncodeSaslHandshakeRequest;
            private final LongLongConsumer encodeSaslAuthenticateRequest = this::doEncodeSaslAuthenticateRequest;
            private final LongLongConsumer encodeMetaRequest = this::doEncodeMetaRequest;

            private MessageConsumer network = MessageConsumer.NOOP;
            private final String topic;
            private final Int2IntHashMap topicPartitions;

            private final Long2ObjectHashMap<KafkaServerConfig> newServers;
            private final Int2IntHashMap newPartitions;

            private int state;
            private long authorization;

            private long initialSeq;
            private long initialAck;
            private int initialMax;
            private int initialMin;
            private int initialPad;
            private long initialBudgetId = NO_BUDGET_ID;
            private long initialDebIndex = NO_DEBITOR_INDEX;

            private long replySeq;
            private long replyAck;
            private int replyMax;

            private int encodeSlot = NO_SLOT;
            private int encodeSlotOffset;
            private long encodeSlotTraceId;

            private int decodeSlot = NO_SLOT;
            private int decodeSlotOffset;
            private int decodeSlotReserved;

            private int nextResponseId;
            private long nextRequestAt = NO_CANCEL_ID;
            private String lockToken;

            private KafkaMetaClientDecoder decoder;
            private LongLongConsumer encoder;
            private BudgetDebitor initialDeb;

            private int decodeableResponseBytes;
            private int decodeableBrokers;
            private int decodeableTopics;
            private int decodeablePartitions;
            private Int2IntHashMap partitions;

            KafkaMetaClient(
                long originId,
                long routedId,
                String topic,
                List<KafkaServerConfig> servers,
                KafkaSaslConfig sasl,
                GuardHandler guard)
            {
                super(servers, sasl, guard, originId, routedId);
                this.topic = requireNonNull(topic);
                this.topicPartitions = clientRoute.supplyPartitions(topic);
                this.newServers = new Long2ObjectHashMap<>();
                this.newPartitions = new Int2IntHashMap(-1);

                this.encoder = sasl != null ? encodeSaslHandshakeRequest : encodeMetaRequest;
                this.decoder = decodeReject;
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
                case ResetFW.TYPE_ID:
                    final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                    onNetworkReset(reset);
                    break;
                case WindowFW.TYPE_ID:
                    final WindowFW window = windowRO.wrap(buffer, index, index + length);
                    onNetworkWindow(window);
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

                authorization = begin.authorization();
                state = StreamState.openingReply(state);

                doNetworkWindow(traceId, 0L, 0, 0, decodePool.slotCapacity());
            }

            private void onNetworkData(
                DataFW data)
            {
                final long sequence = data.sequence();
                final long acknowledge = data.acknowledge();
                final long traceId = data.traceId();
                final long budgetId = data.budgetId();

                assert acknowledge <= sequence;
                assert sequence >= replySeq;

                authorization = data.authorization();
                replySeq = sequence + data.reserved();

                assert replyAck <= replySeq;

                if (replySeq > replyAck + replyMax)
                {
                    cleanupNetwork(traceId);
                }
                else
                {
                    if (decodeSlot == NO_SLOT)
                    {
                        decodeSlot = decodePool.acquire(initialId);
                    }

                    if (decodeSlot == NO_SLOT)
                    {
                        cleanupNetwork(traceId);
                    }
                    else
                    {
                        final OctetsFW payload = data.payload();
                        int reserved = data.reserved();
                        int offset = payload.offset();
                        int limit = payload.limit();

                        final MutableDirectBufferEx buffer = decodePool.buffer(decodeSlot);
                        buffer.putBytes(decodeSlotOffset, payload.buffer(), offset, limit - offset);
                        decodeSlotOffset += limit - offset;
                        decodeSlotReserved += reserved;

                        offset = 0;
                        limit = decodeSlotOffset;
                        reserved = decodeSlotReserved;

                        decodeNetwork(traceId, authorization, budgetId, reserved, buffer, offset, limit);
                    }
                }
            }

            private void onNetworkEnd(
                EndFW end)
            {
                final long traceId = end.traceId();

                state = StreamState.closeReply(state);

                cancelNextRequestSignal();

                if (!isApplicationReplyOpen())
                {
                    cleanupNetwork(traceId);
                }
                else if (decodeSlot == NO_SLOT)
                {
                    doApplicationEnd(traceId);
                }
            }

            private void onNetworkAbort(
                AbortFW abort)
            {
                final long traceId = abort.traceId();

                state = StreamState.closeReply(state);

                cleanupNetwork(traceId);
            }

            private void onNetworkReset(
                ResetFW reset)
            {
                final long traceId = reset.traceId();

                state = StreamState.closeInitial(state);

                cleanupNetwork(traceId);
            }

            private void onNetworkWindow(
                WindowFW window)
            {
                final long sequence = window.sequence();
                final long acknowledge = window.acknowledge();
                final int minimum = window.minimum();
                final int maximum = window.maximum();
                final long traceId = window.traceId();
                final long budgetId = window.budgetId();
                final int padding = window.padding();

                assert acknowledge <= sequence;
                assert sequence <= initialSeq;
                assert acknowledge >= initialAck;
                assert maximum + acknowledge >= initialMax + initialAck;

                this.initialAck = acknowledge;
                this.initialMax = maximum;
                this.initialPad = padding;
                this.initialMin = minimum;
                this.initialBudgetId = budgetId;

                assert initialAck <= initialSeq;

                this.authorization = window.authorization();

                state = StreamState.openInitial(state);

                if (initialBudgetId != NO_BUDGET_ID && initialDebIndex == NO_DEBITOR_INDEX)
                {
                    initialDeb = supplyDebitor.apply(initialBudgetId);
                    initialDebIndex = initialDeb.acquire(initialBudgetId, initialId, this::doNetworkDataIfNecessary);
                    assert initialDebIndex != NO_DEBITOR_INDEX;
                }

                doNetworkDataIfNecessary(budgetId);

                doEncodeRequestIfNecessary(traceId);
            }

            private void doNetworkDataIfNecessary(
                long traceId)
            {
                if (encodeSlot != NO_SLOT)
                {
                    final MutableDirectBufferEx buffer = encodePool.buffer(encodeSlot);
                    final int limit = encodeSlotOffset;

                    encodeNetwork(traceId, authorization, initialBudgetId, buffer, 0, limit);
                }
            }

            private void onNetworkSignal(
                SignalFW signal)
            {
                final long traceId = signal.traceId();
                final int signalId = signal.signalId();

                if (signalId == SIGNAL_NEXT_REQUEST)
                {
                    nextRequestAt = NO_CANCEL_ID;

                    doEncodeRequestIfNecessary(traceId);
                }
            }

            private void doNetworkBegin(
                long traceId,
                long authorization,
                long affinity)
            {
                saslAuthorization = authorization;
                state = StreamState.openingInitial(state);

                Consumer<OctetsFW.Builder> extension = EMPTY_EXTENSION;

                if (server != null)
                {
                    extension =  e -> e.set((b, o, l) -> proxyBeginExRW.wrap(b, o, l)
                        .typeId(proxyTypeId)
                        .address(a -> a.inet(i -> i.protocol(p -> p.set(STREAM))
                            .source("0.0.0.0")
                            .destination(server.host)
                            .sourcePort(0)
                            .destinationPort(server.port)))
                        .infos(i -> i.item(ii -> ii.authority(server.host)))
                        .build()
                        .sizeof());
                }

                network = newStream(this::onNetwork, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, affinity, extension);
            }

            @Override
            protected void doNetworkData(
                long traceId,
                long budgetId,
                DirectBufferEx buffer,
                int offset,
                int limit)
            {
                if (encodeSlot != NO_SLOT)
                {
                    final MutableDirectBufferEx encodeBuffer = encodePool.buffer(encodeSlot);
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
                cancelNextRequestSignal();
                state = StreamState.closeInitial(state);

                doEnd(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, EMPTY_EXTENSION);

                cleanupEncodeSlotIfNecessary();
                cleanupBudgetIfNecessary();

                deauthorizeGuardSession();
            }

            private void doNetworkAbortIfNecessary(
                long traceId)
            {
                cancelNextRequestSignal();
                if (!StreamState.initialClosed(state))
                {
                    state = StreamState.closeInitial(StreamState.abortingInitial(state));
                    doAbort(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                            traceId, authorization, EMPTY_EXTENSION);
                }

                cleanupEncodeSlotIfNecessary();
                cleanupBudgetIfNecessary();

                deauthorizeGuardSession();
            }

            private void doNetworkResetIfNecessary(
                long traceId)
            {
                if (!StreamState.replyClosed(state))
                {
                    state = StreamState.closeReply(state);
                    doReset(network, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                            traceId, authorization, EMPTY_OCTETS);
                }

                cleanupDecodeSlotIfNecessary();

                deauthorizeGuardSession();
            }

            private void doNetworkWindow(
                long traceId,
                long budgetId,
                int minReplyNoAck,
                int minReplyPad,
                int minReplyMax)
            {
                final long newReplyAck = Math.max(replySeq - minReplyNoAck, replyAck);

                if (newReplyAck > replyAck || minReplyMax > replyMax || !StreamState.replyOpened(state))
                {
                    replyAck = newReplyAck;
                    assert replyAck <= replySeq;

                    replyMax = minReplyMax;

                    state = StreamState.openReply(state);

                    doWindow(network, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                            traceId, authorization, budgetId, minReplyPad);
                }
            }

            private void doEncodeRequestIfNecessary(
                long traceId)
            {
                if (nextRequestId == nextResponseId)
                {
                    cancelNextRequestSignal();
                    encoder.accept(traceId, initialBudgetId);
                }
            }

            private void doEncodeMetaRequest(
                long traceId,
                long budgetId)
            {
                if (KafkaConfiguration.DEBUG)
                {
                    System.out.format("[client] %s META\n", topic);
                }

                cancelNextRequestSignal();

                final MutableDirectBufferEx encodeBuffer = writeBuffer;
                final int encodeOffset = DataFW.FIELD_OFFSET_PAYLOAD;
                final int encodeLimit = encodeBuffer.capacity();

                int encodeProgress = encodeOffset;

                final RequestHeaderFW requestHeader = requestHeaderRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                        .length(0)
                        .apiKey(METADATA_API_KEY)
                        .apiVersion(METADATA_API_VERSION)
                        .correlationId(0)
                        .clientId(clientId)
                        .build();

                encodeProgress = requestHeader.limit();

                final MetadataRequestFW metadataRequest = metadataRequestRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                        .taggedFields(0)
                        .topicCount(1)
                        .build();

                encodeProgress = metadataRequest.limit();

                final TopicNameRequestFW topicNameRequest = topicNameRequestRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                        .name(topic)
                        .taggedFields(0)
                        .build();

                encodeProgress = topicNameRequest.limit();

                final MetadataRequestPart2FW metadataRequestPart2 =
                    metadataRequestPart2RW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                        .allowAutoTopicCreation(0)
                        .includeClusterAuthorizedOperations(0)
                        .includeTopicAuthorizedOperations(0)
                        .taggedFields(0)
                        .build();

                encodeProgress = metadataRequestPart2.limit();

                final int requestId = nextRequestId++;
                final int requestSize = encodeProgress - encodeOffset - RequestHeaderFW.FIELD_OFFSET_API_KEY;

                requestHeaderRW.wrap(encodeBuffer, requestHeader.offset(), requestHeader.limit())
                        .length(requestSize)
                        .apiKey(requestHeader.apiKey())
                        .apiVersion(requestHeader.apiVersion())
                        .correlationId(requestId)
                        .clientId(requestHeader.clientId())
                        .build();

                doNetworkData(traceId, budgetId, encodeBuffer, encodeOffset, encodeProgress);

                decoder = decodeMetaResponse;
            }

            private void cancelNextRequestSignal()
            {
                if (nextRequestAt != NO_CANCEL_ID)
                {
                    (store != null ? engineSignaler : signaler).cancel(nextRequestAt);
                    nextRequestAt = NO_CANCEL_ID;
                }
            }

            private void encodeNetwork(
                long traceId,
                long authorization,
                long budgetId,
                DirectBufferEx buffer,
                int offset,
                int limit)
            {
                final int length = limit - offset;
                final int initialBudget = Math.max(initialMax - (int)(initialSeq - initialAck), 0);
                final int reservedMax = Math.max(Math.min(length + initialPad, initialBudget), initialMin);

                int reserved = reservedMax;

                flush:
                if (reserved > 0)
                {

                    boolean claimed = false;

                    if (initialDebIndex != NO_DEBITOR_INDEX)
                    {
                        reserved = initialDeb.claim(traceId, initialDebIndex, initialId, reserved, reserved, 0);
                        claimed = reserved > 0;
                    }

                    if (reserved < initialPad || reserved == initialPad && length > 0)
                    {
                        break flush;
                    }

                    doData(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, budgetId, reserved, buffer, offset, length, EMPTY_EXTENSION);

                    initialSeq += reserved;

                    assert initialAck <= initialSeq;
                }

                final int flushed = Math.max(reserved - initialPad, 0);
                final int remaining = length - flushed;
                if (remaining > 0)
                {
                    if (encodeSlot == NO_SLOT)
                    {
                        encodeSlot = encodePool.acquire(initialId);
                    }

                    if (encodeSlot == NO_SLOT)
                    {
                        cleanupNetwork(traceId);
                    }
                    else
                    {
                        final MutableDirectBufferEx encodeBuffer = encodePool.buffer(encodeSlot);
                        encodeBuffer.putBytes(0, buffer, offset + flushed, remaining);
                        encodeSlotOffset = remaining;
                    }
                }
                else
                {
                    cleanupEncodeSlotIfNecessary();
                }
            }

            private void decodeNetwork(
                long traceId,
                long authorization,
                long budgetId,
                int reserved,
                MutableDirectBufferEx buffer,
                int offset,
                int limit)
            {
                KafkaMetaClientDecoder previous = null;
                int progress = offset;
                while (progress <= limit && previous != decoder)
                {
                    previous = decoder;
                    progress = decoder.decode(this, traceId, authorization, budgetId, reserved, buffer, offset, progress, limit);
                }

                if (progress < limit)
                {
                    if (decodeSlot == NO_SLOT)
                    {
                        decodeSlot = decodePool.acquire(initialId);
                    }

                    if (decodeSlot == NO_SLOT)
                    {
                        cleanupNetwork(traceId);
                    }
                    else
                    {
                        final MutableDirectBufferEx decodeBuffer = decodePool.buffer(decodeSlot);
                        decodeBuffer.putBytes(0, buffer, progress, limit - progress);
                        decodeSlotOffset = limit - progress;
                        decodeSlotReserved = (limit - progress) * reserved / (limit - offset);
                    }

                    final int replyWin = replyMax - decodeSlotReserved;
                    doNetworkWindow(traceId, budgetId, replyWin, 0, replyMax);
                }
                else
                {
                    cleanupDecodeSlotIfNecessary();

                    if (StreamState.replyClosing(state))
                    {
                        doApplicationEnd(traceId);
                    }
                    else if (reserved > 0)
                    {
                        doNetworkWindow(traceId, budgetId, 0, 0, replyMax);
                    }
                }
            }

            @Override
            protected void doDecodeSaslHandshakeResponse(
                long traceId)
            {
                decoder = decodeSaslHandshakeResponse;
            }

            @Override
            protected void doDecodeSaslHandshake(
                long traceId)
            {
                decoder = decodeSaslHandshake;
            }

            @Override
            protected void doDecodeSaslHandshakeMechanisms(
                long traceId)
            {
                decoder = decodeSaslHandshakeMechanisms;
            }

            @Override
            protected void doDecodeSaslHandshakeMechansim(
                long traceId)
            {
                decoder = decodeSaslHandshakeMechanism;
            }

            @Override
            protected void doDecodeSaslAuthenticateResponse(
                long traceId)
            {
                decoder = decodeSaslAuthenticateResponse;
            }

            @Override
            protected void doDecodeSaslAuthenticate(
                long traceId)
            {
                decoder = decodeSaslAuthenticate;
            }

            @Override
            protected void onDecodeSaslHandshakeResponse(
                long traceId,
                long authorization,
                int errorCode)
            {
                switch (errorCode)
                {
                case ERROR_NONE:
                    client.encoder = client.encodeSaslAuthenticateRequest;
                    client.decoder = decodeSaslAuthenticateResponse;
                    break;
                default:
                    cleanupApplication(traceId, errorCode);
                    doNetworkEnd(traceId, authorization);
                    break;
                }
            }

            @Override
            protected void onDecodeSaslAuthenticateResponse(
                long traceId,
                long authorization,
                int errorCode)
            {
                switch (errorCode)
                {
                case ERROR_NONE:
                    client.encoder = client.encodeMetaRequest;
                    client.decoder = decodeMetaResponse;
                    break;
                default:
                    cleanupApplication(traceId, errorCode);
                    doNetworkEnd(traceId, authorization);
                    break;
                }
            }

            private void onDecodeMetadata()
            {
                newServers.clear();
            }

            private void onDecodeBroker(
                int brokerId,
                String host,
                int port)
            {
                newServers.put(brokerId, KafkaServerConfig.builder().host(host).port(port).build());
            }

            private void onDecodeBrokers()
            {
                final String brokers = KafkaClientBrokers.encode(newServers);
                final boolean changed = !brokers.equals(KafkaClientBrokers.encode(clientRoute.servers));

                clientRoute.servers.clear();
                clientRoute.servers.putAll(newServers);

                if (store != null && changed)
                {
                    store.put(storeKey, brokers, null, v -> {});
                }
            }

            private void onDecodeTopic(
                long traceId,
                long authorization,
                int errorCode,
                String topic)
            {
                switch (errorCode)
                {
                case ERROR_NONE:
                case ERROR_UNKNOWN_TOPIC:
                    assert topic.equals(this.topic);
                    newPartitions.clear();
                    break;
                default:
                    onDecodeResponseErrorCode(traceId, originId, errorCode, topic);
                    final KafkaResetExFW resetEx = kafkaResetExRW.wrap(extBuffer, 0, extBuffer.capacity())
                                                                 .typeId(kafkaTypeId)
                                                                 .error(errorCode)
                                                                 .build();
                    cleanupApplication(traceId, resetEx);
                    doNetworkEnd(traceId, authorization);
                    break;
                }
            }

            private void onDecodePartition(
                long traceId,
                int partitionId,
                int leaderId,
                int partitionError)
            {
                if (partitionError == ERROR_NONE)
                {
                    newPartitions.put(partitionId, leaderId);
                }
                else
                {
                    onDecodeResponseErrorCode(traceId, originId, partitionError);
                }
            }

            private void onDecodeResponseErrorCode(
                long traceId,
                long originId,
                int errorCode)
            {
                onDecodeResponseErrorCode(traceId, originId, errorCode, null);
            }

            private void onDecodeResponseErrorCode(
                long traceId,
                long originId,
                int errorCode,
                String topic)
            {
                super.onDecodeResponseErrorCode(traceId, originId, METADATA_API_KEY, METADATA_API_VERSION, errorCode, topic);
            }

            @Override
            protected void onDecodeSaslResponse(
                long traceId)
            {
                nextResponseId++;
                signaler.signalNow(originId, routedId, initialId, traceId, SIGNAL_NEXT_REQUEST, 0);
            }

            private void doLoadMeta(
                long traceId)
            {
                store.get(metaKey, (k, value) -> onMetaLoaded(traceId, value));
            }

            private void onMetaLoaded(
                long traceId,
                String value)
            {
                if (!StreamState.initialClosed(KafkaMetaStream.this.state))
                {
                    if (value != null && onStoreMeta(value))
                    {
                        clientRoute.metaRefreshed.accept(traceId);
                    }
                    else
                    {
                        doRefreshMeta(traceId);
                    }
                }
            }

            private void doRefreshMeta(
                long traceId)
            {
                if (lockToken == null && nextRequestId == nextResponseId)
                {
                    store.lock(lockKey, Duration.ofMillis(maxAgeMillis), (k, token) -> onMetaLocked(traceId, token));
                }
            }

            private void onMetaLocked(
                long traceId,
                String token)
            {
                if (token != null && !StreamState.initialClosed(KafkaMetaStream.this.state))
                {
                    lockToken = token;

                    if (StreamState.initialOpening(state))
                    {
                        doEncodeRequestIfNecessary(traceId);
                    }
                    else
                    {
                        doNetworkBegin(traceId, authorization, affinity);
                    }
                }
                else if (token == null)
                {
                    armNextRequest(traceId);
                }
            }

            private void onWatchMeta(
                String value)
            {
                if (value != null && onStoreMeta(value))
                {
                    clientRoute.metaRefreshed.accept(supplyTraceId.getAsLong());
                }
            }

            private boolean onStoreMeta(
                String value)
            {
                final long traceId = supplyTraceId.getAsLong();
                final long expiresAt = KafkaClientBrokers.decodePartitions(value, newPartitions);
                final boolean fresh = expiresAt > clock.millis();

                if (fresh)
                {
                    deliverMeta(traceId);
                    armNextRequestAt(traceId, expiresAt);
                }

                return fresh;
            }

            private void armNextRequest(
                long traceId)
            {
                armNextRequestAt(traceId, clock.millis() + maxAgeMillis);
            }

            private void armNextRequestAt(
                long traceId,
                long at)
            {
                cancelNextRequestSignal();

                if (store != null)
                {
                    nextRequestAt = engineSignaler.signalAt(at,
                            KafkaMetaStream.this.originId, KafkaMetaStream.this.routedId, KafkaMetaStream.this.initialId,
                            traceId, SIGNAL_REFRESH, 0);
                }
                else
                {
                    nextRequestAt = signaler.signalAt(at, originId, routedId, initialId, traceId, SIGNAL_NEXT_REQUEST, 0);
                }
            }

            private void onDecodeMetaResponse(
                long traceId)
            {
                deliverMeta(traceId);

                nextResponseId++;

                final long expiresAt = clock.millis() + maxAgeMillis;
                armNextRequestAt(traceId, expiresAt);

                if (store != null && !StreamState.initialClosed(KafkaMetaStream.this.state))
                {
                    store.put(metaKey, KafkaClientBrokers.encodePartitions(expiresAt, newPartitions),
                        Duration.ofMillis(maxAgeMillis), v -> {});
                    unlockMeta();
                }

                clientRoute.metaRefreshed.accept(traceId);
            }

            private void unlockMeta()
            {
                if (lockToken != null)
                {
                    store.unlock(lockKey, lockToken, v -> {});
                    lockToken = null;
                }
            }

            private void deliverMeta(
                long traceId)
            {
                doApplicationWindow(traceId, 0L, 0, 0, 0);
                doApplicationBeginIfNecessary(traceId, authorization, topic);

                // TODO: share partitions across cores
                final Int2IntHashMap sharedPartitions = topicPartitions;
                if (!sharedPartitions.equals(newPartitions))
                {
                    sharedPartitions.clear();
                    newPartitions.forEach(sharedPartitions::put);
                }

                if (!Objects.equals(partitions, newPartitions))
                {
                    if (partitions == null)
                    {
                        partitions = new Int2IntHashMap(-1);
                    }

                    partitions.clear();
                    newPartitions.forEach(partitions::put);

                    final KafkaDataExFW kafkaDataEx = kafkaDataExRW.wrap(extBuffer, 0, extBuffer.capacity())
                        .typeId(kafkaTypeId)
                        .meta(m -> partitions.forEach((k, v) -> m.partitionsItem(pi -> pi.partitionId(k).leaderId(v))))
                        .build();

                    doApplicationData(traceId, authorization, kafkaDataEx);
                }
            }

            private void cleanupNetwork(
                long traceId)
            {
                cancelNextRequestSignal();

                if (store != null)
                {
                    unlockMeta();
                }

                doNetworkResetIfNecessary(traceId);
                doNetworkAbortIfNecessary(traceId);

                cleanupApplication(traceId, EMPTY_OCTETS);
            }

            private void cleanupDecodeSlotIfNecessary()
            {
                if (decodeSlot != NO_SLOT)
                {
                    decodePool.release(decodeSlot);
                    decodeSlot = NO_SLOT;
                    decodeSlotOffset = 0;
                    decodeSlotReserved = 0;
                }
            }

            private void cleanupEncodeSlotIfNecessary()
            {
                if (encodeSlot != NO_SLOT)
                {
                    encodePool.release(encodeSlot);
                    encodeSlot = NO_SLOT;
                    encodeSlotOffset = 0;
                    encodeSlotTraceId = 0;
                }
            }

            private void cleanupBudgetIfNecessary()
            {
                if (initialDebIndex != NO_DEBITOR_INDEX)
                {
                    initialDeb.release(initialDebIndex, initialId);
                    initialDebIndex = NO_DEBITOR_INDEX;
                }
            }
        }
    }
}
