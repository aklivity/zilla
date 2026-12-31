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

import static io.aklivity.zilla.runtime.binding.kafka.internal.stream.KafkaChecksum.combineCRC32C;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaOffsetType.LIVE;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.ProxyAddressProtocol.STREAM;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.RequestHeaderFW.FIELD_OFFSET_API_KEY;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.message.RecordBatchFW.FIELD_OFFSET_LENGTH;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.message.RecordBatchFW.FIELD_OFFSET_RECORD_COUNT;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.INIT;
import static io.aklivity.zilla.runtime.engine.util.Flags.NONE;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasFin;
import static java.lang.System.currentTimeMillis;
import static java.lang.Thread.currentThread;
import static java.nio.ByteOrder.BIG_ENDIAN;
import static java.util.Objects.requireNonNull;

import java.nio.ByteBuffer;
import java.time.Clock;
import java.util.function.Consumer;
import java.util.function.LongFunction;
import java.util.zip.CRC32C;

import org.agrona.collections.LongArrayQueue;
import org.agrona.collections.LongLongConsumer;

import io.aklivity.zilla.config.binding.kafka.KafkaSaslConfig;
import io.aklivity.zilla.config.binding.kafka.KafkaServerConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaBinding;
import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration;
import io.aklivity.zilla.runtime.binding.kafka.internal.config.KafkaBindingConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.config.KafkaRouteConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.events.KafkaEventContext;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.Array32FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaAckMode;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaHeaderFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaKeyFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.VarStringFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.RequestHeaderFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.ResponseHeaderFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.message.RecordBatchFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.message.RecordHeaderFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.message.RecordTrailerFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.produce.ProducePartitionRequestFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.produce.ProducePartitionResponseFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.produce.ProducePartitionResponsePart2FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.produce.ProduceRecordErrorResponseFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.produce.ProduceRequestFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.produce.ProduceRequestTrailerFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.produce.ProduceResponseFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.produce.ProduceResponseTrailerFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.produce.ProduceTopicRequestFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.produce.ProduceTopicResponseFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.produce.ProduceTopicResponsePart2FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.ExtensionFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaBeginExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaDataExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaFlushExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaProduceBeginExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaProduceDataExFW;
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
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;

public final class KafkaClientProduceFactory extends KafkaClientSaslHandshaker implements BindingHandler
{
    private static final int PRODUCE_REQUEST_RECORDS_OFFSET_MAX = 512;
    private static final int PRODUCE_REQUEST_TRAILER_SIZE = 3; // partition, topic, request tagged fields
    private static final long NO_ACK = -1L;

    private static final long RECORD_BATCH_PRODUCER_ID_NONE = -1;
    private static final int RECORD_BATCH_BASE_SEQUENCE_NONE = -1;
    private static final byte RECORD_BATCH_MAGIC = 2;
    private static final byte RECORD_ATTRIBUTES_NONE = 0;
    private static final short RECORD_BATCH_ATTRIBUTES_NONE = 0;
    private static final short RECORD_BATCH_ATTRIBUTES_NO_TIMESTAMP = 0x08;

    private static final String TRANSACTION_ID_NONE = null;

    private static final int TIMESTAMP_NONE = 0;

    private static final int RECORD_LENGTH_MAX = 5; // varint32(max_value)
    private static final int RECORD_FRAMING_MAX =
        FIELD_OFFSET_RECORD_COUNT + Integer.BYTES + // record batch
        RECORD_LENGTH_MAX * 4 + Byte.BYTES;         // length, attributes, timestamp, offset, value length

    private static final int ERROR_NONE = 0;
    private static final int ERROR_NETWORK_EXCEPTION = 13;
    private static final int ERROR_KAFKA_STORAGE_ERROR = 56;

    private static final int SIGNAL_NEXT_REQUEST = 1;

    private static final DirectBufferEx EMPTY_BUFFER = new UnsafeBufferEx();
    private static final OctetsFW EMPTY_OCTETS = new OctetsFW().wrap(EMPTY_BUFFER, 0, 0);
    private static final Consumer<OctetsFW.Builder> EMPTY_EXTENSION = ex -> {};
    private static final Array32FW<KafkaHeaderFW> EMPTY_HEADERS =
        new Array32FW.Builder<>(new KafkaHeaderFW.Builder(), new KafkaHeaderFW())
        .wrap(new UnsafeBufferEx(new byte[64]), 0, 64).build();
    private static final ProduceRequestTrailerFW PRODUCE_REQUEST_TRAILER =
        new ProduceRequestTrailerFW.Builder()
        .wrap(new UnsafeBufferEx(new byte[PRODUCE_REQUEST_TRAILER_SIZE]), 0, PRODUCE_REQUEST_TRAILER_SIZE)
        .partitionTaggedFields(0)
        .topicTaggedFields(0)
        .requestTaggedFields(0)
        .build();

    private static final short PRODUCE_API_KEY = 0;
    private static final short PRODUCE_API_VERSION = 9;

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final ResetFW resetRO = new ResetFW();
    private final WindowFW windowRO = new WindowFW();
    private final SignalFW signalRO = new SignalFW();
    private final ExtensionFW extensionRO = new ExtensionFW();
    private final KafkaBeginExFW kafkaBeginExRO = new KafkaBeginExFW();
    private final KafkaDataExFW kafkaDataExRO = new KafkaDataExFW();

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final KafkaBeginExFW.Builder kafkaBeginExRW = new KafkaBeginExFW.Builder();
    private final KafkaFlushExFW.Builder kafkaFlushExRW = new KafkaFlushExFW.Builder();
    private final KafkaResetExFW.Builder kafkaResetExRW = new KafkaResetExFW.Builder();
    private final ProxyBeginExFW.Builder proxyBeginExRW = new ProxyBeginExFW.Builder();

    private final RequestHeaderFW.Builder requestHeaderRW = new RequestHeaderFW.Builder();
    private final ProduceRequestFW.Builder produceRequestRW = new ProduceRequestFW.Builder();
    private final ProduceTopicRequestFW.Builder topicRequestRW = new ProduceTopicRequestFW.Builder();
    private final ProducePartitionRequestFW.Builder partitionRequestRW = new ProducePartitionRequestFW.Builder();
    private final RecordBatchFW.Builder recordBatchRW = new RecordBatchFW.Builder();
    private final RecordHeaderFW.Builder recordHeaderRW = new RecordHeaderFW.Builder();
    private final RecordTrailerFW.Builder recordTrailerRW = new RecordTrailerFW.Builder();

    private final RecordBatchFW recordBatchRO = new RecordBatchFW();
    private final ResponseHeaderFW responseHeaderRO = new ResponseHeaderFW();
    private final ProduceResponseFW produceResponseRO = new ProduceResponseFW();
    private final ProduceTopicResponseFW produceTopicResponseRO = new ProduceTopicResponseFW();
    private final ProduceTopicResponsePart2FW produceTopicResponsePart2RO = new ProduceTopicResponsePart2FW();
    private final ProducePartitionResponseFW producePartitionResponseRO = new ProducePartitionResponseFW();
    private final ProduceRecordErrorResponseFW produceRecordErrorResponseRO = new ProduceRecordErrorResponseFW();
    private final ProducePartitionResponsePart2FW producePartitionResponsePart2RO = new ProducePartitionResponsePart2FW();
    private final ProduceResponseTrailerFW produceResponseTrailerRO = new ProduceResponseTrailerFW();

    private final KafkaProduceClientFlusher flushRecord = this::flushRecord;
    private final KafkaProduceClientFlusher flushRecordInit = this::flushRecordInit;
    private final KafkaProduceClientFlusher flushRecordContFin = this::flushRecordContFin;
    private final KafkaProduceClientFlusher flushRecordIgnoreAll = this::flushRecordIgnoreAll;

    private final KafkaProduceClientDecoder decodeSaslHandshakeResponse = this::decodeSaslHandshakeResponse;
    private final KafkaProduceClientDecoder decodeSaslHandshake = this::decodeSaslHandshake;
    private final KafkaProduceClientDecoder decodeSaslHandshakeMechanisms = this::decodeSaslHandshakeMechanisms;
    private final KafkaProduceClientDecoder decodeSaslHandshakeMechanism = this::decodeSaslHandshakeMechanism;
    private final KafkaProduceClientDecoder decodeSaslAuthenticateResponse = this::decodeSaslAuthenticateResponse;
    private final KafkaProduceClientDecoder decodeSaslAuthenticate = this::decodeSaslAuthenticate;
    private final KafkaProduceClientDecoder decodeProduceResponse = this::decodeProduceResponse;
    private final KafkaProduceClientDecoder decodeProduce = this::decodeProduce;
    private final KafkaProduceClientDecoder decodeProduceTopics = this::decodeProduceTopics;
    private final KafkaProduceClientDecoder decodeProduceTopic = this::decodeProduceTopic;
    private final KafkaProduceClientDecoder decodeProducePartitions = this::decodeProducePartitions;
    private final KafkaProduceClientDecoder decodeProducePartition = this::decodeProducePartition;
    private final KafkaProduceClientDecoder decodeProduceRecordErrors = this::decodeProduceRecordErrors;
    private final KafkaProduceClientDecoder decodeProducePartitionTail = this::decodeProducePartitionTail;
    private final KafkaProduceClientDecoder decodeProduceTopicTail = this::decodeProduceTopicTail;
    private final KafkaProduceClientDecoder decodeProduceResponseTrailer = this::decodeProduceResponseTrailer;
    private final KafkaProduceClientDecoder decodeIgnoreAll = this::decodeIgnoreAll;
    private final KafkaProduceClientDecoder decodeReject = this::decodeReject;

    private final int produceMaxWaitMillis;
    private final int produceRecordFramingSize;
    private final long produceRequestMaxDelay;
    private final int produceMaxInFlight;
    private final int kafkaTypeId;
    private final int proxyTypeId;
    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx extBuffer;
    private final BufferPool decodePool;
    private final BufferPool encodePool;
    private final Clock clock;
    private final Signaler signaler;
    private final BindingHandler streamFactory;
    private final LongFunction<KafkaBindingConfig> supplyBinding;
    private final LongFunction<KafkaClientRoute> supplyClientRoute;
    private final int decodeMaxBytes;
    private final int encodeMaxBytes;
    private final CRC32C crc32c;
    private final KafkaEventContext event;

    public KafkaClientProduceFactory(
        KafkaConfiguration config,
        EngineContext context,
        LongFunction<KafkaBindingConfig> supplyBinding,
        LongFunction<KafkaClientRoute> supplyClientRoute)
    {
        super(config, context);
        this.produceMaxWaitMillis = config.clientProduceMaxResponseMillis();
        this.produceRecordFramingSize = config.clientProduceRecordFramingSize();
        this.produceRequestMaxDelay = config.clientProduceMaxRequestMillis();
        this.produceMaxInFlight = Math.max(1, config.clientProduceMaxInFlight());
        this.kafkaTypeId = context.supplyTypeId(KafkaBinding.NAME);
        this.proxyTypeId = context.supplyTypeId("proxy");
        this.clock = context.clock();
        this.signaler = context.signaler();
        this.streamFactory = context.streamFactory();
        this.writeBuffer = context.writeBuffer("write");
        this.extBuffer = context.writeBuffer("extension");
        this.decodePool = context.bufferPool();
        this.encodePool = context.bufferPool();
        this.supplyBinding = supplyBinding;
        this.supplyClientRoute = supplyClientRoute;
        this.decodeMaxBytes = decodePool.slotCapacity();
        this.encodeMaxBytes = Math.min(config.clientProduceMaxBytes(),
                encodePool.slotCapacity() - PRODUCE_REQUEST_RECORDS_OFFSET_MAX);
        this.crc32c = new CRC32C();
        this.event = new KafkaEventContext(context);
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
        final KafkaBeginExFW kafkaBeginEx = beginEx.typeId() == kafkaTypeId ? extension.get(kafkaBeginExRO::wrap) : null;
        assert kafkaBeginEx == null || kafkaBeginEx.kind() == KafkaBeginExFW.KIND_PRODUCE;
        final KafkaProduceBeginExFW kafkaProduceBeginEx = kafkaBeginEx != null ? kafkaBeginEx.produce() : null;

        MessageConsumer newStream = null;

        if (kafkaProduceBeginEx != null)
        {
            final String16FW beginTopic = kafkaProduceBeginEx.topic();
            final String topicName = beginTopic.asString();

            final KafkaBindingConfig binding = supplyBinding.apply(routedId);
            final KafkaRouteConfig resolved = binding != null ? binding.resolve(authorization, topicName) : null;

            if (resolved != null)
            {
                final long resolvedId = resolved.id;
                final int partitionId = kafkaProduceBeginEx.partition().partitionId();
                final KafkaSaslConfig sasl = binding.sasl();

                final KafkaClientRoute clientRoute = supplyClientRoute.apply(resolvedId);
                final KafkaServerConfig server = clientRoute.servers.get(affinity);

                newStream = new KafkaProduceStream(
                        application,
                        originId,
                        routedId,
                        initialId,
                        affinity,
                        resolvedId,
                        topicName,
                        partitionId,
                        server,
                        sasl,
                        binding.guard)::onApplication;
            }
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
                .payload(payload, offset, length)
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
                .budgetId(0L)
                .reserved(reserved)
                .extension(extension)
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
    private interface KafkaProduceClientFlusher
    {
        int flush(
            KafkaProduceStream.KafkaProduceClient client,
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int flags,
            OctetsFW payload,
            OctetsFW extension,
            int progress,
            int limit);
    }

    private int flushRecord(
        KafkaProduceStream.KafkaProduceClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        int flags,
        OctetsFW payload,
        OctetsFW extension,
        int progress,
        int limit)
    {
        if (client.flushFlags == INIT)
        {
            client.flusher = flushRecordInit;
        }

        return progress;
    }

    private int flushRecordInit(
        KafkaProduceStream.KafkaProduceClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        int flags,
        OctetsFW payload,
        OctetsFW extension,
        int progress,
        int limit)
    {
        final KafkaDataExFW kafkaDataEx = extension.get(kafkaDataExRO::tryWrap);
        assert kafkaDataEx != null;
        assert kafkaDataEx.kind() == KafkaDataExFW.KIND_PRODUCE;
        final KafkaProduceDataExFW kafkaProduceDataEx = kafkaDataEx.produce();
        final long timestamp = kafkaProduceDataEx.timestamp();
        final long producerId = kafkaProduceDataEx.producerId();
        final short producerEpoch = kafkaProduceDataEx.producerEpoch();
        final int producerSeq = kafkaProduceDataEx.sequence();
        final KafkaAckMode ackMode = kafkaProduceDataEx.ackMode().get();
        final KafkaKeyFW key = kafkaProduceDataEx.key();
        final Array32FW<KafkaHeaderFW> headers = kafkaProduceDataEx.headers();
        final int deferred = kafkaProduceDataEx.deferred();
        final int valueSize = payload != null ? payload.sizeof() : 0;
        final int valueCompleteSize = valueSize + deferred;
        final int recordFramingSize = RECORD_FRAMING_MAX + key.sizeof() + headers.sizeof();

        client.stream.initialPadMin = Math.max(client.stream.initialPadMin, recordFramingSize);

        final int maxEncodeableBytes = client.encodeSlotLimit + valueSize +
            Math.max(recordFramingSize, produceRecordFramingSize);

        if (client.encodeSlot != NO_SLOT &&
            maxEncodeableBytes > encodePool.slotCapacity())
        {
            client.doEncodeRequestIfNecessary(traceId, budgetId);
        }

        final int encodeSlotLimit = client.encodeSlot != NO_SLOT ? client.encodeSlotLimit : PRODUCE_REQUEST_RECORDS_OFFSET_MAX;

        if (encodeSlotLimit + recordFramingSize + valueSize > encodePool.slotCapacity())
        {
            client.cleanupNetwork(traceId);
            client.flusher = flushRecordIgnoreAll;
        }
        else
        {
            client.valueChecksum = kafkaProduceDataEx.crc32c();
            client.encodeableRecordBytesDeferred = deferred;
            client.valueCompleteSize = valueCompleteSize;

            client.acquireRecordEncodeSlot();

            if (client.encodeSlot != NO_SLOT)
            {
                final long sequence = client.stream.initialSeq - reserved;
                client.doEncodeRecordInit(traceId, sequence, timestamp, producerId, producerEpoch, producerSeq, ackMode, key,
                    payload, headers);
                client.flusher = flushRecordContFin;
            }
            else
            {
                client.cleanupNetwork(traceId, ERROR_KAFKA_STORAGE_ERROR);
                client.flusher = flushRecordIgnoreAll;
            }
        }

        return progress;
    }

    private int flushRecordContFin(
        KafkaProduceStream.KafkaProduceClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        int flags,
        OctetsFW payload,
        OctetsFW extension,
        int progress,
        int limit)
    {
        final int length = payload != null ? payload.sizeof() : 0;

        Array32FW<KafkaHeaderFW> headers = EMPTY_HEADERS;
        int trailerSize = 0;

        if (hasFin(flags))
        {
            final KafkaDataExFW kafkaDataEx = extension.get(kafkaDataExRO::tryWrap);
            if (kafkaDataEx != null)
            {
                assert kafkaDataEx.kind() == KafkaDataExFW.KIND_PRODUCE;
                final KafkaProduceDataExFW kafkaProduceDataEx = kafkaDataEx.produce();
                headers = kafkaProduceDataEx.headers();
            }

            trailerSize = RECORD_LENGTH_MAX + headers.sizeof();
        }

        final KafkaProduceStream stream = client.stream;
        final int initialBudget = stream.initialMax - (int) (stream.initialSeq - stream.initialAck);

        if (payload != null &&
            (produceRecordFramingSize + client.encodeSlotLimit + length >= encodePool.slotCapacity() ||
             client.encodeableRecordBytesDeferred > 0 && initialBudget <= stream.initialPad))
        {
            client.doEncodeRequestIfNecessary(traceId, budgetId);
        }

        if (client.encodeSlotLimit + length + trailerSize > encodePool.slotCapacity())
        {
            client.cleanupNetwork(traceId);
            client.flusher = flushRecordIgnoreAll;
        }
        else
        {
            client.doEncodeRecordCont(traceId, budgetId, payload, flags);
            client.flushFlags = NONE;

            progress += length;

            if (hasFin(flags))
            {
                client.doEncodeRecordFin(traceId, budgetId, headers);
                assert progress == limit;
                client.flusher = flushRecord;
                client.flushFlags = FIN;
                client.encodeableRecordBytesDeferred = 0;
            }
        }

        return progress;
    }

    private int flushRecordIgnoreAll(
        KafkaProduceStream.KafkaProduceClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        int flags,
        OctetsFW payload,
        OctetsFW extension,
        int progress,
        int limit)
    {
        return limit;
    }

    @FunctionalInterface
    private interface KafkaProduceClientDecoder
    {
        int decode(
            KafkaProduceStream.KafkaProduceClient client,
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            MutableDirectBufferEx buffer,
            int offset,
            int progress,
            int limit);
    }

    private int decodeProduceResponse(
        KafkaProduceStream.KafkaProduceClient client,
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

        if (length != 0)
        {
            final ResponseHeaderFW responseHeader = responseHeaderRO.tryWrap(buffer, progress, limit);
            if (responseHeader != null)
            {
                progress = responseHeader.limit();
                client.decodableResponseBytes = responseHeader.length();
                client.decoder = decodeProduce;
            }
        }

        return progress;
    }

    private int decodeProduce(
        KafkaProduceStream.KafkaProduceClient client,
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

        if (length != 0)
        {
            final ProduceResponseFW response = produceResponseRO.tryWrap(buffer, progress, limit);

            if (response != null)
            {
                progress = response.limit();

                client.decodableResponseBytes -= response.sizeof();
                assert client.decodableResponseBytes >= 0;

                if (produceMaxInFlight > 1 && response.correlationId() != client.nextResponseId)
                {
                    client.cleanupNetwork(traceId);
                    client.decoder = decodeReject;
                }
                else
                {
                    client.decodableTopics = response.topicCount();
                    client.decoder = decodeProduceTopics;
                }
            }
        }

        return progress;
    }

    private int decodeProduceTopics(
        KafkaProduceStream.KafkaProduceClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        if (client.decodableTopics == 0)
        {
            client.decoder = decodeProduceResponseTrailer;
        }
        else
        {
            client.decoder = decodeProduceTopic;
        }

        return progress;
    }

    private int decodeProduceTopic(
        KafkaProduceStream.KafkaProduceClient client,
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
            final ProduceTopicResponseFW topicResponse = produceTopicResponseRO.tryWrap(buffer, progress, limit);
            if (topicResponse == null)
            {
                break decode;
            }

            final VarStringFW topic = topicResponse.topic();
            final String topicName = topic.asString();
            assert client.topic.equals(topicName);

            progress = topicResponse.limit();

            client.decodableResponseBytes -= topicResponse.sizeof();
            assert client.decodableResponseBytes >= 0;

            client.decodablePartitions = topicResponse.partitionCount();
            client.decoder = decodeProducePartitions;
        }

        return progress;
    }

    private int decodeProducePartitions(
        KafkaProduceStream.KafkaProduceClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        if (client.decodablePartitions == 0)
        {
            client.decoder = decodeProduceTopicTail;
        }
        else
        {
            client.decoder = decodeProducePartition;
        }

        return progress;
    }

    private int decodeProducePartition(
        KafkaProduceStream.KafkaProduceClient client,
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
            final ProducePartitionResponseFW partition = producePartitionResponseRO.tryWrap(buffer, progress, limit);
            if (partition == null)
            {
                break decode;
            }

            final int partitionId = partition.partitionId();
            final int errorCode = partition.errorCode();
            final long baseOffset = partition.baseOffset();
            final long logAppendTime = partition.logAppendTime();

            progress = partition.limit();

            client.decodableResponseBytes -= partition.sizeof();
            assert client.decodableResponseBytes >= 0;

            client.decodablePartitions--;
            assert client.decodablePartitions >= 0;

            client.decodableRecordErrors = partition.recordErrorCount();

            client.onDecodeProducePartition(traceId, authorization, errorCode, partitionId, baseOffset, logAppendTime);

            client.decoder = decodeProduceRecordErrors;
        }

        return progress;
    }

    private int decodeProduceRecordErrors(
        KafkaProduceStream.KafkaProduceClient client,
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
        if (client.decodableRecordErrors == 0)
        {
            client.decoder = decodeProducePartitionTail;
        }
        else if (length != 0)
        {
            final ProduceRecordErrorResponseFW recordError = produceRecordErrorResponseRO.tryWrap(buffer, progress, limit);
            if (recordError == null)
            {
                break decode;
            }

            progress = recordError.limit();

            client.decodableResponseBytes -= recordError.sizeof();
            assert client.decodableResponseBytes >= 0;

            client.decodableRecordErrors--;
            assert client.decodableRecordErrors >= 0;
        }

        return progress;
    }

    private int decodeProducePartitionTail(
        KafkaProduceStream.KafkaProduceClient client,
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

        if (length != 0)
        {
            final ProducePartitionResponsePart2FW partitionTail =
                producePartitionResponsePart2RO.tryWrap(buffer, progress, limit);
            if (partitionTail != null)
            {
                progress = partitionTail.limit();

                client.decodableResponseBytes -= partitionTail.sizeof();
                assert client.decodableResponseBytes >= 0;

                client.decoder = decodeProducePartitions;
            }
        }

        return progress;
    }

    private int decodeProduceTopicTail(
        KafkaProduceStream.KafkaProduceClient client,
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

        if (length != 0)
        {
            final ProduceTopicResponsePart2FW topicTail = produceTopicResponsePart2RO.tryWrap(buffer, progress, limit);
            if (topicTail != null)
            {
                progress = topicTail.limit();

                client.decodableResponseBytes -= topicTail.sizeof();
                assert client.decodableResponseBytes >= 0;

                client.decodableTopics--;
                assert client.decodableTopics >= 0;

                client.decoder = decodeProduceTopics;
            }
        }

        return progress;
    }

    private int decodeProduceResponseTrailer(
        KafkaProduceStream.KafkaProduceClient client,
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

        if (length != 0)
        {
            final ProduceResponseTrailerFW trailer = produceResponseTrailerRO.tryWrap(buffer, progress, limit);
            if (trailer != null)
            {
                progress = trailer.limit();

                client.decodableResponseBytes -= trailer.sizeof();
                assert client.decodableResponseBytes == 0;

                client.decoder = decodeProduceResponse;

                client.onDecodeProduceResponse(traceId);
            }
        }

        return progress;
    }

    private int decodeReject(
        KafkaProduceStream.KafkaProduceClient client,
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

    private int decodeIgnoreAll(
        KafkaProduceStream.KafkaProduceClient client,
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

    private final class KafkaProduceStream
    {
        private final MessageConsumer application;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final long affinity;
        private final KafkaProduceClient client;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private int initialPad;
        private int initialPadMin;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        KafkaProduceStream(
            MessageConsumer application,
            long originId,
            long routedId,
            long initialId,
            long affinity,
            long resolvedId,
            String topic,
            int partitionId,
            KafkaServerConfig server,
            KafkaSaslConfig sasl,
            GuardHandler guard)
        {
            this.application = application;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.affinity = affinity;
            this.initialPad = produceRecordFramingSize;
            this.initialPadMin = produceRecordFramingSize;
            this.client = new KafkaProduceClient(this, resolvedId, topic, partitionId, server, sasl, guard);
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
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onApplicationWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onApplicationReset(reset);
                break;
            default:
                break;
            }
        }

        private void onApplicationBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();

            state = StreamState.openingInitial(state);

            if (client.flushable)
            {
                doAppWindow(traceId, 0, encodeMaxBytes);
            }

            client.doNetworkBegin(traceId, authorization, affinity);
        }

        private void onApplicationData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long authorization = data.authorization();
            final long budgetId = data.budgetId();
            final long traceId = data.traceId();
            final int reserved = data.reserved();
            final int flags = data.flags();
            final OctetsFW payload = data.payload();
            final OctetsFW extension = data.extension();
            int progress = payload != null ? payload.offset() : -1;
            final int limit = payload != null ? payload.limit() : -1;

            if (KafkaConfiguration.DEBUG_PRODUCE)
            {
                final int initialBudget = initialMax - (int)(initialSeq - initialAck);
                System.out.format("[%d] [%d] [%d] kafka client [%s[%d] %d - %d => %d\n",
                        currentTimeMillis(), currentThread().getId(),
                        initialId, client.topic, client.partitionId, initialBudget, reserved, initialBudget - reserved);
            }

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence + reserved;

            assert initialAck <= initialSeq;

            if (initialSeq > initialAck + initialMax)
            {
                cleanupApplication(traceId, EMPTY_OCTETS);
                client.cleanupNetwork(traceId);
            }
            else
            {
                client.flush(traceId, authorization, budgetId, reserved, flags, payload, extension, progress, limit);

                if (initialPadMin > initialPad &&
                    !StreamState.initialClosed(state))
                {
                    doAppWindow(traceId, (int)(initialSeq - initialAck), initialMax);
                }
            }
        }

        private void onApplicationEnd(
            EndFW end)
        {
            final long traceId = end.traceId();
            final long authorization = end.authorization();

            state = StreamState.closeInitial(state);

            client.doNetworkEndAfterFlush(traceId, authorization);
        }

        private void onApplicationAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            state = StreamState.closeInitial(state);

            client.doNetworkAbortIfNecessary(traceId);
        }

        private void onApplicationWindow(
            WindowFW window)
        {
            state = StreamState.openReply(state);
        }

        private void onApplicationReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();

            state = StreamState.closeReply(state);

            client.doNetworkResetIfNecessary(traceId);
        }

        private void doApplicationBeginIfNecessary(
            long traceId,
            long authorization,
            String topic,
            int partitionId)
        {
            if (!StreamState.replyOpening(state))
            {
                doApplicationBegin(traceId, authorization, topic, partitionId);
            }
        }

        private void doApplicationBegin(
            long traceId,
            long authorization,
            String topic,
            int partitionId)
        {
            state = StreamState.openingReply(state);

            doBegin(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, affinity,
                ex -> ex.set((b, o, l) -> kafkaBeginExRW.wrap(b, o, l)
                                                        .typeId(kafkaTypeId)
                                                        .produce(p -> p.transaction(TRANSACTION_ID_NONE)
                                                                       .topic(topic)
                                                                       .partition(par -> par.partitionId(partitionId)
                                                                                    .partitionOffset(LIVE.value())))
                                                        .build()
                                                        .sizeof()));
        }

        private void doApplicationFlush(
            long traceId,
            long authorization,
            int partitionId,
            long partitionOffset,
            long timestamp)
        {
            doFlush(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, 0,
                ex -> ex.set((b, o, l) -> kafkaFlushExRW.wrap(b, o, l)
                                                        .typeId(kafkaTypeId)
                                                        .produce(p -> p
                                                            .partition(pt -> pt
                                                                .partitionId(partitionId)
                                                                .partitionOffset(partitionOffset))
                                                            .timestamp(timestamp))
                                                        .build()
                                                        .sizeof()));
        }

        private void doApplicationEnd(
            long traceId)
        {
            state = StreamState.closeReply(state);
            //client.stream = nullIfClosed(state, client.stream);
            doEnd(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, client.authorization, EMPTY_EXTENSION);
        }

        private void doApplicationAbort(
            long traceId)
        {
            state = StreamState.closeReply(StreamState.abortingReply(state));
            //client.stream = nullIfClosed(state, client.stream);
            doAbort(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, client.authorization, EMPTY_EXTENSION);
        }

        private void doAppWindow(
            long traceId,
            int minInitialNoAck,
            int minInitialMax)
        {
            final long newInitialAck = Math.max(initialSeq - minInitialNoAck, initialAck);
            final int newInitialMax = (int) Math.max(minInitialMax, initialAck + initialMax - newInitialAck);

            if (newInitialAck > initialAck || newInitialMax > initialMax || initialPadMin > initialPad ||
                !StreamState.initialOpened(state))
            {
                if (KafkaConfiguration.DEBUG_PRODUCE)
                {
                    final int initialBudget = initialMax - (int)(initialSeq - initialAck);
                    final int newInitialBudget = newInitialMax - (int)(initialSeq - newInitialAck);
                    final int credit = newInitialBudget - initialBudget;
                    System.out.format("[%d] [%d] [%d] kafka client [%s[%d] %d + %d => %d\n",
                            currentTimeMillis(), currentThread().getId(),
                            initialId, client.topic, client.partitionId, initialBudget, credit, initialBudget + credit);
                }

                initialAck = newInitialAck;
                assert initialAck <= initialSeq;

                initialMax = newInitialMax;
                initialPad = initialPadMin;

                state = StreamState.openInitial(state);

                doWindow(application, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, client.authorization, client.initialBud, initialPad);
            }
        }

        private void doApplicationReset(
            long traceId,
            Flyweight extension)
        {
            state = StreamState.closeInitial(state);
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

        private final class KafkaProduceClient extends KafkaSaslClient
        {
            private final LongLongConsumer encodeSaslHandshakeRequest = this::doEncodeSaslHandshakeRequest;
            private final LongLongConsumer encodeSaslAuthenticateRequest = this::doEncodeSaslAuthenticateRequest;
            private final LongLongConsumer encodeProduceRequest = this::doEncodeProduceRequestIfNecessary;

            private MessageConsumer network;
            private final KafkaProduceStream stream;
            private final KafkaClientRoute clientRoute;
            private final String topic;
            private final int partitionId;

            private KafkaAckMode encodeableAckMode;
            private KafkaAckMode encodedAckMode;

            private int state;
            private int flushFlags;
            private int valueCompleteSize;
            private long valueChecksum;

            private long authorization;
            private long initialBud;
            private long initialSeq;
            private long initialAck;
            private int initialMax;
            private int initialPad;

            private long replySeq;
            private long replyAck;
            private int replyMax;

            private int encodeSlot = NO_SLOT;
            private int encodeSlotOffset;
            private int encodeSlotLimit;
            private long encodeSlotTraceId;

            private int encodeableRecordBytesDeferred;
            private int encodeableRecordBatchSlotOffset;
            private int encodeableRecordValueSlotOffset;
            private int flushableRequestBytes;
            private long encodeAck = NO_ACK;
            private long encodeSeq;

            private int decodeSlot = NO_SLOT;
            private int decodeSlotOffset;
            private int decodeSlotReserved;

            private int decodableResponseBytes;
            private int decodableTopics;
            private int decodablePartitions;
            private int decodableRecordErrors;

            private int nextResponseId;
            private final LongArrayQueue unackedSeqs = new LongArrayQueue();
            private final LongArrayQueue unrequestedSeqs = new LongArrayQueue();

            private KafkaProduceClientDecoder decoder;
            private KafkaProduceClientFlusher flusher;
            private int signaledRequestId;

            private LongLongConsumer encoder;
            private boolean flushable;

            KafkaProduceClient(
                KafkaProduceStream stream,
                long resolvedId,
                String topic,
                int partitionId,
                KafkaServerConfig server,
                KafkaSaslConfig sasl,
                GuardHandler guard)
            {
                super(server, sasl, guard, stream.routedId, resolvedId);
                this.stream = stream;
                this.clientRoute = supplyClientRoute.apply(resolvedId);
                this.topic = requireNonNull(topic);
                this.partitionId = partitionId;
                this.flusher = flushRecord;
                this.encodeableAckMode = KafkaAckMode.NONE;

                this.flushable = sasl == null;
                this.encoder = sasl != null ? encodeSaslHandshakeRequest : encodeProduceRequest;
                this.decoder = sasl != null ? decodeReject : decodeProduceResponse;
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

                doNetworkWindow(traceId, 0L, 0, 0, decodeMaxBytes);

                stream.doApplicationBeginIfNecessary(traceId, authorization, topic, partitionId);
            }

            private long networkBytesReceived;
            private long headersChecksum;
            private int headersSize;

            private void onNetworkData(
                DataFW data)
            {
                final long sequence = data.sequence();
                final long acknowledge = data.acknowledge();
                final long traceId = data.traceId();
                final long budgetId = data.budgetId();

                assert acknowledge <= sequence;
                assert sequence >= replySeq;

                networkBytesReceived += Math.max(data.length(), 0);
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

                clientRoute.metaFlush.accept(traceId);

                if (decodeSlot == NO_SLOT)
                {
                    stream.doApplicationEnd(traceId);
                }
            }

            private void onNetworkAbort(
                AbortFW abort)
            {
                final long traceId = abort.traceId();

                if (KafkaConfiguration.DEBUG)
                {
                    System.out.format("[client] %s[%d] PRODUCE aborted (%d bytes)\n",
                        topic, partitionId, networkBytesReceived);
                }

                state = StreamState.closeReply(state);

                clientRoute.metaFlush.accept(traceId);

                cleanupNetwork(traceId, ERROR_NETWORK_EXCEPTION);
            }

            private void onNetworkReset(
                ResetFW reset)
            {
                final long traceId = reset.traceId();

                if (KafkaConfiguration.DEBUG)
                {
                    System.out.format("[client] %s[%d] PRODUCE reset (%d bytes)\n",
                        topic, partitionId, networkBytesReceived);
                }

                state = StreamState.closeInitial(state);

                clientRoute.metaFlush.accept(traceId);

                cleanupNetwork(traceId, ERROR_NETWORK_EXCEPTION);
            }

            private void onNetworkWindow(
                WindowFW window)
            {
                final long sequence = window.sequence();
                final long acknowledge = window.acknowledge();
                final int maximum = window.maximum();
                final long traceId = window.traceId();
                final long budgetId = window.budgetId();
                final int padding = window.padding();

                authorization = window.authorization();

                assert acknowledge <= sequence;
                assert sequence <= initialSeq;
                assert acknowledge >= initialAck;
                assert maximum + acknowledge >= initialMax + initialAck;

                this.initialAck = acknowledge;
                this.initialMax = maximum;
                this.initialPad = padding;
                this.initialBud = budgetId;

                assert initialAck <= initialSeq;

                state = StreamState.openInitial(state);

                if (encodeSlot != NO_SLOT)
                {
                    final MutableDirectBufferEx buffer = encodePool.buffer(encodeSlot);
                    final int offset = encodeSlotOffset;
                    final int limit = encodeSlotLimit;

                    encodeNetwork(encodeSlotTraceId, authorization, budgetId, buffer, offset, limit);
                }

                doEncodeRequestIfNecessary(traceId, budgetId);
            }

            private void onNetworkSignal(
                SignalFW signal)
            {
                final long traceId = signal.traceId();
                final int signalId = signal.signalId();

                if (signalId == SIGNAL_NEXT_REQUEST)
                {
                    signaledRequestId = nextRequestId;
                    doEncodeRequestIfNecessary(traceId, 0L);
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
                    extension = e -> e.set((b, o, l) -> proxyBeginExRW.wrap(b, o, l)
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
                    encodeBuffer.putBytes(encodeSlotLimit, buffer, offset, limit - offset);
                    encodeSlotLimit += limit - offset;
                    encodeSlotTraceId = traceId;

                    buffer = encodeBuffer;
                    offset = encodeSlotOffset;
                    limit = encodeSlotLimit;
                }

                encodeNetwork(traceId, authorization, budgetId, buffer, offset, limit);
            }

            private void doNetworkEndAfterFlush(
                long traceId,
                long authorization)
            {
                state = StreamState.closingInitial(state);

                if (encodeSlot == NO_SLOT)
                {
                    doNetworkEnd(traceId, authorization);
                }
            }

            private void doNetworkEnd(
                long traceId,
                long authorization)
            {
                state = StreamState.closeInitial(state);
                doEnd(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, EMPTY_EXTENSION);

                cleanupEncodeSlotIfNecessary();

                deauthorizeGuardSession();
            }

            private void doNetworkAbortIfNecessary(
                long traceId)
            {
                if (!StreamState.initialClosed(state))
                {
                    state = StreamState.closeInitial(StreamState.abortingInitial(state));
                    doAbort(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                            traceId, authorization, EMPTY_EXTENSION);
                }

                cleanupEncodeSlotIfNecessary();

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

            private void flush(
                long traceId,
                long authorization,
                long budgetId,
                int reserved,
                int flags,
                OctetsFW payload,
                OctetsFW extension,
                int progress,
                int limit)
            {
                final int length = limit - progress;
                if (encodeSlot != NO_SLOT &&
                    flushableRequestBytes > 0 &&
                    encodeSlotLimit + length + produceRecordFramingSize > encodePool.slotCapacity())
                {
                    doNetworkData(traceId, budgetId, EMPTY_BUFFER, 0, 0);
                }

                KafkaProduceClientFlusher previous = null;
                flushFlags = flags & INIT;

                while (progress <= limit && previous != flusher)
                {
                    previous = flusher;
                    progress = flusher.flush(this, traceId, authorization, budgetId, reserved, flags, payload, extension,
                        progress, limit);
                }

                encodeSeq = stream.initialSeq;
            }

            private void acquireRecordEncodeSlot()
            {
                if (encodeSlot == NO_SLOT)
                {
                    encodeSlot = encodePool.acquire(initialId);

                    if (encodeSlot != NO_SLOT)
                    {
                        encodeSlotOffset = PRODUCE_REQUEST_RECORDS_OFFSET_MAX;
                        encodeSlotLimit = encodeSlotOffset;
                        encodeableRecordBatchSlotOffset = encodeSlotLimit;
                    }
                }
            }

            private void doEncodeRecordInit(
                long traceId,
                long sequence,
                long timestamp,
                long producerId,
                short producerEpoch,
                int producerSeq,
                KafkaAckMode ackMode,
                KafkaKeyFW key,
                OctetsFW value,
                Array32FW<KafkaHeaderFW> headers)
            {
                encodeableAckMode = maxAckMode(encodeableAckMode, ackMode);

                assert encodeSlot != NO_SLOT;
                final int maxLimit = encodePool.slotCapacity();
                final MutableDirectBufferEx encodeSlotBuffer = encodePool.buffer(encodeSlot);

                final int encodedRequestLimit = encodeSlotOffset + flushableRequestBytes;
                RecordBatchFW encodeableRecordBatch = encodeableRecordBatchSlotOffset >= encodedRequestLimit
                    ? recordBatchRO.tryWrap(encodeSlotBuffer, encodeableRecordBatchSlotOffset, encodeSlotLimit)
                    : null;

                if (encodeableRecordBatch == null ||
                    encodeableRecordBatch.producerId() != producerId ||
                    encodeableRecordBatch.producerEpoch() != producerEpoch ||
                    producerId != RECORD_BATCH_PRODUCER_ID_NONE && encodeableRecordBatch.baseSequence() >= producerSeq)
                {
                    encodeableRecordBatch = recordBatchRW.wrap(encodeSlotBuffer, encodeSlotLimit, maxLimit)
                        .baseOffset(0)
                        .length(FIELD_OFFSET_RECORD_COUNT - FIELD_OFFSET_LENGTH)
                        .leaderEpoch(-1)
                        .magic(RECORD_BATCH_MAGIC)
                        .crc(0)
                        .attributes(RECORD_BATCH_ATTRIBUTES_NONE)
                        .lastOffsetDelta(0)
                        .firstTimestamp(timestamp)
                        .maxTimestamp(TIMESTAMP_NONE)
                        .producerId(producerId)
                        .producerEpoch(producerEpoch)
                        .baseSequence(producerId == RECORD_BATCH_PRODUCER_ID_NONE
                            ? RECORD_BATCH_BASE_SEQUENCE_NONE
                            : producerSeq)
                        .recordCount(0)
                        .build();

                    encodeableRecordBatchSlotOffset = encodeSlotLimit;
                    encodeSlotLimit = encodeableRecordBatch.limit();

                    unackedSeqs.offerLong(sequence);
                    unrequestedSeqs.offerLong(sequence);

                    if (flushableRequestBytes > 0 && encodeAck == NO_ACK)
                    {
                        encodeAck = sequence;
                    }
                }

                assert encodeableRecordBatch != null;

                final int offsetDelta = encodeableRecordBatch.recordCount();
                final int headersCount = headers.fieldCount();
                final RecordTrailerFW recordTrailer = recordTrailerRW.wrap(encodeSlotBuffer, encodeSlotLimit, maxLimit)
                                                                     .headerCount(headersCount)
                                                                     .build();
                final int recordTrailerSize = recordTrailer.sizeof();

                final int timestampDelta = (int) (timestamp - encodeableRecordBatch.firstTimestamp());
                RecordHeaderFW recordHeader = recordHeaderRW.wrap(encodeSlotBuffer, encodeSlotLimit, maxLimit)
                        .length(Integer.MAX_VALUE)
                        .attributes(RECORD_ATTRIBUTES_NONE)
                        .timestampDelta(timestampDelta)
                        .offsetDelta(offsetDelta)
                        .keyLength(key.length())
                        .key(key.value())
                        .valueLength(value != null ? value.sizeof() + encodeableRecordBytesDeferred : -1)
                        .build();

                final int valueSize = value != null ? value.sizeof() : 0;
                final int recordHeaderSize = recordHeader.sizeof();
                final int headerSize = headers.items().capacity();
                final int recordSize = recordHeaderSize + valueSize + encodeableRecordBytesDeferred + recordTrailerSize +
                            headerSize - RECORD_LENGTH_MAX;
                final int valueLength = value != null ? value.sizeof() + encodeableRecordBytesDeferred : -1;

                recordHeader = recordHeaderRW.wrap(encodeSlotBuffer, encodeSlotLimit, maxLimit)
                                             .length(recordSize)
                                             .attributes(RECORD_ATTRIBUTES_NONE)
                                             .timestampDelta(timestampDelta)
                                             .offsetDelta(offsetDelta)
                                             .keyLength(key.length())
                                             .key(key.value())
                                             .valueLength(valueLength)
                                             .build();

                final int newRecordHeaderSize = recordHeader.sizeof();
                encodeSlotLimit += newRecordHeaderSize;
                encodeableRecordValueSlotOffset = encodeSlotLimit;

                int newRecordSize = newRecordHeaderSize + valueSize + encodeableRecordBytesDeferred +
                    recordTrailerSize + headerSize;

                final int recordBatchLength = encodeableRecordBatch.length();
                final long maxTimestamp = Math.max(encodeableRecordBatch.maxTimestamp(), timestamp);
                final short attributes = maxTimestamp == 0L
                    ? RECORD_BATCH_ATTRIBUTES_NO_TIMESTAMP
                    : RECORD_BATCH_ATTRIBUTES_NONE;
                final int recordCount = encodeableRecordBatch.recordCount();

                encodeSlotBuffer.putInt(encodeableRecordBatchSlotOffset + RecordBatchFW.FIELD_OFFSET_LENGTH,
                      recordBatchLength + newRecordSize, BIG_ENDIAN);
                encodeSlotBuffer.putShort(encodeableRecordBatchSlotOffset + RecordBatchFW.FIELD_OFFSET_ATTRIBUTES,
                    attributes, BIG_ENDIAN);
                encodeSlotBuffer.putInt(encodeableRecordBatchSlotOffset + RecordBatchFW.FIELD_OFFSET_LAST_OFFSET_DELTA,
                    recordCount, BIG_ENDIAN);
                encodeSlotBuffer.putLong(encodeableRecordBatchSlotOffset + RecordBatchFW.FIELD_OFFSET_MAX_TIMESTAMP,
                     maxTimestamp, BIG_ENDIAN);
                encodeSlotBuffer.putInt(encodeableRecordBatchSlotOffset + RecordBatchFW.FIELD_OFFSET_RECORD_COUNT,
                    recordCount + 1, BIG_ENDIAN);

                doEncodeHeadersChecksum(headers);
            }

            private void doEncodeRecordCont(
                long traceId,
                long budgetId,
                OctetsFW value,
                int flags)
            {
                if (value != null)
                {
                    final int length = value.sizeof();

                    assert encodeSlot != NO_SLOT;
                    final MutableDirectBufferEx encodeSlotBuffer = encodePool.buffer(encodeSlot);

                    encodeSlotBuffer.putBytes(encodeSlotLimit,  value.buffer(), value.offset(), length);
                    encodeSlotLimit += length;
                    encodeSeq = stream.initialSeq;

                    if (!hasFin(flags))
                    {
                        doNetworkData(traceId, budgetId, EMPTY_BUFFER, 0, 0);
                    }
                }
            }

            private void doEncodeRecordFin(
                long traceId,
                long budgetId,
                Array32FW<KafkaHeaderFW> headers)
            {
                assert encodeSlot != NO_SLOT;
                final MutableDirectBufferEx encodeSlotBuffer = encodePool.buffer(encodeSlot);

                final MutableDirectBufferEx encodeBuffer = writeBuffer;
                final int encodeLimit = writeBuffer.capacity();
                int encodeProgress = 0;

                final int headersCount = headers.fieldCount();
                final RecordTrailerFW recordTrailer = recordTrailerRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                        .headerCount(headersCount)
                        .build();

                encodeProgress = recordTrailer.limit();

                if (headersCount > 0)
                {
                    final DirectBufferEx headerItems = headers.items();
                    final int headerItemsSize = headerItems.capacity();

                    encodeBuffer.putBytes(encodeProgress, headerItems, 0, headerItemsSize);
                    encodeProgress += headerItemsSize;
                }

                encodeSlotBuffer.putBytes(encodeSlotLimit, encodeBuffer, 0, encodeProgress);
                encodeSlotLimit += encodeProgress;
                encodeSeq = stream.initialSeq;

                if (encodeableRecordBytesDeferred > 0 && flushableRequestBytes > 0)
                {
                    doNetworkData(traceId, budgetId, EMPTY_BUFFER, 0, 0);
                }
                else
                {
                    doSignalNextRequestIfNecessary(traceId);
                }
            }

            private void doSignalNextRequestIfNecessary(
                long traceId)
            {
                if (signaledRequestId <= nextRequestId &&
                    requestable() &&
                    encodeSlot != NO_SLOT)
                {
                    if (produceRequestMaxDelay == 0)
                    {
                        signaler.signalNow(originId, routedId, initialId, traceId, SIGNAL_NEXT_REQUEST, 0);
                    }
                    else
                    {
                        signaler.signalAt(clock.millis() + produceRequestMaxDelay, originId, routedId,
                                initialId, traceId, SIGNAL_NEXT_REQUEST, 0);
                    }
                    signaledRequestId = nextRequestId + 1;
                }
            }

            private void doEncodeRequestIfNecessary(
                long traceId,
                long budget)
            {
                if (requestable())
                {
                    encoder.accept(traceId, budget);
                }
            }

            private boolean requestable()
            {
                final int inFlightRequests = nextRequestId - nextResponseId;

                return flushableRequestBytes == 0 &&
                    (inFlightRequests == 0 ||
                     inFlightRequests < produceMaxInFlight && encodeableAckMode != KafkaAckMode.NONE);
            }

            private void doEncodeProduceRequestIfNecessary(
                long traceId,
                long budgetId)
            {
                if (flushable && encodeSlot != NO_SLOT)
                {
                    doEncodeProduceRequest(traceId, budgetId);
                }
            }

            private void doEncodeProduceRequest(
                long traceId,
                long budgetId)
            {
                final MutableDirectBufferEx encodeBuffer = writeBuffer;
                final int encodeOffset = 0;
                final int encodeLimit = encodeBuffer.capacity();

                if (KafkaConfiguration.DEBUG)
                {
                    System.out.format("[client] %s[%d] PRODUCE\n", topic, partitionId);
                }

                int encodeProgress = encodeOffset;

                final RequestHeaderFW requestHeader = requestHeaderRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                        .length(0)
                        .apiKey(PRODUCE_API_KEY)
                        .apiVersion(PRODUCE_API_VERSION)
                        .correlationId(0)
                        .clientId(clientId)
                        .build();

                encodeProgress = requestHeader.limit();

                final ProduceRequestFW produceRequest = produceRequestRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                        .taggedFields(0)
                        .acks(encodeableAckMode.value())
                        .timeout(produceMaxWaitMillis)
                        .topicCount(1)
                        .build();

                encodeProgress = produceRequest.limit();

                final ProduceTopicRequestFW topicRequest = topicRequestRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                        .topic(topic)
                        .partitionCount(1)
                        .build();

                encodeProgress = topicRequest.limit();

                assert encodeSlot != NO_SLOT;
                final MutableDirectBufferEx encodeSlotBuffer = encodePool.buffer(encodeSlot);

                final RecordBatchFW recordBatch = recordBatchRO.wrap(encodeSlotBuffer, encodeSlotOffset, encodeSlotLimit);
                final int recordBatchLength = RecordBatchFW.FIELD_OFFSET_LEADER_EPOCH + recordBatch.length();

                final ProducePartitionRequestFW partitionRequest =
                        partitionRequestRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                        .partitionId(partitionId)
                        .recordSetLength(recordBatchLength)
                        .build();

                encodeProgress = partitionRequest.limit();

                assert encodeProgress <= PRODUCE_REQUEST_RECORDS_OFFSET_MAX;

                final int encodeSizeOf = encodeProgress - encodeOffset;
                final int requestId = nextRequestId++;

                final int requestSize = encodeSizeOf - FIELD_OFFSET_API_KEY + recordBatchLength + PRODUCE_REQUEST_TRAILER_SIZE;

                assert flushableRequestBytes == 0;
                flushableRequestBytes = requestSize + FIELD_OFFSET_API_KEY;
                encodedAckMode = encodeableAckMode;

                unrequestedSeqs.pollLong();
                encodeAck = unrequestedSeqs.isEmpty() ? NO_ACK : unrequestedSeqs.peekLong();

                requestHeaderRW.wrap(encodeBuffer, requestHeader.offset(), requestHeader.limit())
                        .length(requestSize)
                        .apiKey(requestHeader.apiKey())
                        .apiVersion(requestHeader.apiVersion())
                        .correlationId(requestId)
                        .clientId(requestHeader.clientId())
                        .build();

                encodeCrc();

                encodeSlotOffset -= encodeSizeOf;
                assert encodeSlotOffset >= 0;
                encodeSlotBuffer.putBytes(encodeSlotOffset, encodeBuffer, encodeOffset, encodeSizeOf);

                doNetworkData(traceId, budgetId, EMPTY_BUFFER, 0, 0);
            }

            private void doEncodeHeadersChecksum(
                Array32FW<KafkaHeaderFW> headers)
            {
                final MutableDirectBufferEx encodeBuffer = writeBuffer;
                final int encodeLimit = writeBuffer.capacity();

                int encodeProgress = 0;

                final int headersCount = headers.fieldCount();
                final RecordTrailerFW recordTrailer = recordTrailerRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                                                                     .headerCount(headersCount)
                                                                     .build();

                encodeProgress = recordTrailer.limit();

                if (headersCount > 0)
                {
                    final DirectBufferEx headerItems = headers.items();
                    final int headerItemsSize = headerItems.capacity();

                    encodeBuffer.putBytes(encodeProgress, headerItems, 0, headerItemsSize);
                    encodeProgress += headerItemsSize;
                }

                final ByteBuffer encodeByteBuf = encodeBuffer.byteBuffer();
                encodeByteBuf.clear();
                encodeByteBuf.limit(encodeProgress);
                crc32c.reset();
                crc32c.update(encodeByteBuf);

                headersChecksum = crc32c.getValue();
                headersSize = encodeProgress;
            }

            private void encodeCrc()
            {
                final MutableDirectBufferEx encodeSlotBuffer = encodePool.buffer(encodeSlot);

                final int encodeLimit = encodeSlotLimit;

                final RecordBatchFW recordBatch = recordBatchRO.wrap(encodeSlotBuffer, encodeSlotOffset, encodeLimit);

                final int recordBatchLength = RecordBatchFW.FIELD_OFFSET_LEADER_EPOCH + recordBatch.length();
                final int recordBatchLimit = recordBatch.offset() + recordBatchLength;

                final int crcOffset = recordBatch.offset() + RecordBatchFW.FIELD_OFFSET_CRC;
                final int crcDataOffset = recordBatch.offset() + RecordBatchFW.FIELD_OFFSET_ATTRIBUTES;
                final int recordHeaderLimit = encodeableRecordValueSlotOffset;
                final int crcDataLimit = recordBatchLimit <= encodeLimit ? recordBatchLimit : recordHeaderLimit;

                final ByteBuffer encodeSlotByteBuffer = encodePool.byteBuffer(encodeSlot);
                final int encodePosition = encodeSlotByteBuffer.position();
                encodeSlotByteBuffer.position(encodePosition + crcDataOffset);
                encodeSlotByteBuffer.limit(encodePosition + crcDataLimit);

                final CRC32C crc = crc32c;
                crc.reset();
                crc.update(encodeSlotByteBuffer);

                long checksum = crc.getValue();
                if (crcDataLimit == recordHeaderLimit && valueCompleteSize != 0)
                {
                    checksum = combineCRC32C(checksum, valueChecksum, valueCompleteSize);
                    checksum = combineCRC32C(checksum, headersChecksum, headersSize);
                }

                encodeSlotBuffer.putInt(crcOffset, (int) checksum, BIG_ENDIAN);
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
                final int flushableBatchBytes = Math.max(flushableRequestBytes - PRODUCE_REQUEST_TRAILER_SIZE, 0);
                final int maxRequestLength = flushable ? Math.min(maxLength, flushableBatchBytes) : maxLength;
                final int initialWin = initialMax - (int)(initialSeq - initialAck);
                final int length = Math.max(Math.min(initialWin - initialPad, maxRequestLength), 0);

                if (length > 0)
                {
                    final int reserved = length + initialPad;

                    doData(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                            traceId, authorization, budgetId, reserved, buffer, offset, length, EMPTY_OCTETS);

                    initialSeq += reserved;

                    assert initialAck <= initialSeq;

                    if (flushable)
                    {
                        flushableRequestBytes -= length;
                        assert flushableRequestBytes >= 0;

                        if (KafkaConfiguration.DEBUG_PRODUCE)
                        {
                            System.out.format("[%d] [%d] [%d] kafka client [%s[%d] flushableRequestBytes %d\n",
                                    currentTimeMillis(), currentThread().getId(),
                                    initialId, topic, partitionId, flushableRequestBytes);
                        }
                    }
                }

                final int trailerLength = flushable ? doEncodeProduceRequestTrailer(traceId, authorization, budgetId) : 0;
                final int sentLength = length + trailerLength;

                final int remaining = maxLength - length;
                if (remaining > 0)
                {
                    if (encodeSlot == NO_SLOT)
                    {
                        encodeSlot = encodePool.acquire(initialId);
                        encodeSlotOffset = 0;
                        encodeSlotLimit = encodeSlotOffset;
                    }

                    if (encodeSlot == NO_SLOT)
                    {
                        cleanupNetwork(traceId);
                    }
                    else
                    {
                        if (flushable && flushableRequestBytes == 0)
                        {
                            encodeSlotOffset = PRODUCE_REQUEST_RECORDS_OFFSET_MAX;
                        }
                        final MutableDirectBufferEx encodeBuffer = encodePool.buffer(encodeSlot);
                        encodeBuffer.putBytes(encodeSlotOffset, buffer, offset + length, remaining);
                        final int encodeSlotShift = offset + length - encodeSlotOffset;
                        encodeableRecordBatchSlotOffset -= encodeSlotShift;
                        encodeableRecordValueSlotOffset -= encodeSlotShift;
                        encodeSlotLimit = encodeSlotOffset + remaining;
                    }
                }
                else
                {
                    if (!flushable || flushableRequestBytes == 0)
                    {
                        cleanupEncodeSlotIfNecessary();
                    }

                    if (StreamState.initialClosing(state))
                    {
                        doNetworkEnd(traceId, authorization);
                    }

                    encodeSlotLimit = encodeSlotOffset;
                }

                if (flushable)
                {
                    if (sentLength > 0)
                    {
                        flushAppWindow(traceId);
                    }

                    if (encodedAckMode == KafkaAckMode.NONE && sentLength > 0 && flushableRequestBytes == 0)
                    {
                        onDecodeProduceResponse(traceId);
                    }

                    if (sentLength > 0 && flushableRequestBytes == 0 && encodeSlot != NO_SLOT)
                    {
                        doSignalNextRequestIfNecessary(traceId);
                    }
                }
            }

            private int doEncodeProduceRequestTrailer(
                long traceId,
                long authorization,
                long budgetId)
            {
                final int initialWin = initialMax - (int)(initialSeq - initialAck);
                final int trailerPending = Math.min(flushableRequestBytes, PRODUCE_REQUEST_TRAILER_SIZE);
                final int length = flushableRequestBytes == trailerPending
                    ? Math.max(Math.min(initialWin - initialPad, trailerPending), 0)
                    : 0;

                if (length > 0)
                {
                    final int reserved = length + initialPad;
                    final int offset = PRODUCE_REQUEST_TRAILER_SIZE - trailerPending;

                    doData(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                            traceId, authorization, budgetId, reserved, PRODUCE_REQUEST_TRAILER.buffer(),
                            PRODUCE_REQUEST_TRAILER.offset() + offset, length, EMPTY_OCTETS);

                    initialSeq += reserved;

                    assert initialAck <= initialSeq;

                    flushableRequestBytes -= length;
                    assert flushableRequestBytes >= 0;
                }

                return length;
            }

            private void flushAppWindow(
                long traceId)
            {
                final int encodeBytesBuffered = encodeSlot != NO_SLOT ? encodeSlotLimit - encodeSlotOffset : 0;

                if (encodeBytesBuffered == 0 || flushableRequestBytes == 0)
                {
                    final long requestEndSeq = encodeAck != NO_ACK ? encodeAck : encodeSeq;
                    final long creditLimit = stream.initialAck + stream.initialMax;

                    if (creditLimit - requestEndSeq <= stream.initialPadMin &&
                        !StreamState.initialClosing(stream.state) &&
                        !StreamState.initialClosed(stream.state))
                    {
                        stream.doAppWindow(traceId, (int) (stream.initialSeq - stream.initialAck),
                            stream.initialMax + (int) (encodeMaxBytes + requestEndSeq - creditLimit));
                    }

                    if (flushableRequestBytes == 0)
                    {
                        encodeAck = NO_ACK;
                    }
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
                KafkaProduceClientDecoder previous = null;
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

                    doNetworkWindow(traceId, budgetId, decodeSlotOffset, 0, decodeMaxBytes);
                }
                else
                {
                    cleanupDecodeSlotIfNecessary();

                    if (StreamState.replyClosing(state))
                    {
                        stream.doApplicationEnd(traceId);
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
                    client.encoder = client.encodeProduceRequest;
                    client.decoder = decodeProduceResponse;
                    client.flushable = true;
                    doAppWindow(traceId, 0, encodeMaxBytes);
                    break;
                default:
                    cleanupApplication(traceId, errorCode);
                    doNetworkEnd(traceId, authorization);
                    break;
                }
            }

            private void onDecodeProducePartition(
                long traceId,
                long authorization,
                int errorCode,
                int partitionId,
                long baseOffset,
                long logAppendTime)
            {
                switch (errorCode)
                {
                case ERROR_NONE:
                    assert partitionId == this.partitionId;
                    stream.doApplicationFlush(traceId, authorization, partitionId, baseOffset, logAppendTime);
                    break;
                default:
                    if (KafkaError.of(errorCode).isRetriable())
                    {
                        clientRoute.metaFlush.accept(traceId);
                    }
                    onDecodeResponseErrorCode(traceId, originId, errorCode, topic);
                    final KafkaResetExFW resetEx = kafkaResetExRW.wrap(extBuffer, 0, extBuffer.capacity())
                                                                 .typeId(kafkaTypeId)
                                                                 .error(errorCode)
                                                                 .build();
                    stream.doApplicationResetIfNecessary(traceId, resetEx);
                    doNetworkEnd(traceId, authorization);
                    break;
                }
            }

            private void onDecodeResponseErrorCode(
                long traceId,
                long originId,
                int errorCode,
                String topic)
            {
                super.onDecodeResponseErrorCode(traceId, originId, PRODUCE_API_KEY, PRODUCE_API_VERSION, errorCode, topic);
            }

            @Override
            protected void onDecodeSaslResponse(
                long traceId)
            {
                nextResponseId++;
                signaler.signalNow(originId, routedId, initialId, traceId, SIGNAL_NEXT_REQUEST, 0);
            }

            private void onDecodeProduceResponse(
                long traceId)
            {
                unackedSeqs.pollLong();
                final long acknowledgedSequence =
                    unackedSeqs.isEmpty() ? stream.initialSeq : unackedSeqs.peekLong();
                nextResponseId++;

                stream.doAppWindow(traceId, (int) (stream.initialSeq - acknowledgedSequence), 0);

                if (encodeSlot != NO_SLOT)
                {
                    signaler.signalNow(originId, routedId, initialId, traceId, SIGNAL_NEXT_REQUEST, 0);
                }
            }

            private void cleanupNetwork(
                long traceId)
            {
                doNetworkResetIfNecessary(traceId);
                doNetworkAbortIfNecessary(traceId);

                stream.cleanupApplication(traceId, EMPTY_OCTETS);
            }

            private void cleanupNetwork(
                long traceId,
                int error)
            {
                doNetworkResetIfNecessary(traceId);
                doNetworkAbortIfNecessary(traceId);

                stream.cleanupApplication(traceId, error);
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
                    encodeSlotLimit = 0;
                    encodeSlotTraceId = 0;
                    encodeableAckMode = KafkaAckMode.NONE;
                }
            }
        }

        private KafkaAckMode maxAckMode(
            KafkaAckMode encodeableAckMode,
            KafkaAckMode ackMode)
        {
            KafkaAckMode maxAckMode = encodeableAckMode;

            if (maxAckMode == KafkaAckMode.IN_SYNC_REPLICAS ||
                ackMode == KafkaAckMode.IN_SYNC_REPLICAS)
            {
                maxAckMode = KafkaAckMode.IN_SYNC_REPLICAS;
            }
            else
            {
                maxAckMode = KafkaAckMode.valueOf((short)Math.max(maxAckMode.value(), ackMode.value()));
            }

            return maxAckMode;
        }
    }
}
