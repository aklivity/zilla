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

import static io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCachePartition.CACHE_ENTRY_FLAGS_ABORTED;
import static io.aklivity.zilla.runtime.binding.kafka.internal.stream.KafkaCacheRoute.LEADER_UNKNOWN;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaOffsetFW.Builder.DEFAULT_LATEST_OFFSET;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_WORKERS;
import static io.aklivity.zilla.runtime.engine.concurrent.Signaler.NO_CANCEL_ID;
import static io.aklivity.zilla.runtime.engine.util.Flags.COMPLETE;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.INIT;
import static io.aklivity.zilla.runtime.engine.util.Flags.NONE;
import static io.aklivity.zilla.runtime.engine.util.Flags.fin;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasFin;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasInit;
import static io.aklivity.zilla.runtime.engine.util.Flags.init;
import static java.lang.System.currentTimeMillis;
import static java.lang.Thread.currentThread;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;
import java.util.function.LongToIntFunction;
import java.util.function.LongUnaryOperator;
import java.util.zip.CRC32C;

import org.agrona.collections.Int2IntHashMap;

import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaBinding;
import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCache;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheChecksum;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheCursorFactory;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheCursorFactory.KafkaCacheCursor;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheDoorbell;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCachePartition;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheTopic;
import io.aklivity.zilla.runtime.binding.kafka.internal.config.KafkaBindingConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.config.KafkaRouteConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.Array32FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.ArrayFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaAckMode;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaAckModeFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaDeltaType;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaEvaluation;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaFilterFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaHeaderFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaKeyFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaOffsetFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCacheEntryFW;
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
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaProduceFlushExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaResetExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.SignalFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.AffinityScope;
import io.aklivity.zilla.runtime.engine.EngineConfiguration;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;

public final class KafkaCacheServerProduceFactory implements BindingHandler
{
    private static final int ERROR_NOT_LEADER_FOR_PARTITION = 6;
    private static final int ERROR_NETWORK_EXCEPTION = 13;
    private static final int NO_ERROR = -1;
    private static final int UNKNOWN_ERROR = -2;

    private static final String TRANSACTION_NONE = null;

    private static final int SIZE_OF_FLUSH_WITH_EXTENSION = 64;

    private static final DirectBufferEx EMPTY_BUFFER = new UnsafeBufferEx();
    private static final OctetsFW EMPTY_OCTETS = new OctetsFW().wrap(EMPTY_BUFFER, 0, 0);
    private static final Consumer<OctetsFW.Builder> EMPTY_EXTENSION = ex -> {};
    private static final Array32FW<KafkaFilterFW> EMPTY_FILTER =
        new Array32FW.Builder<>(new KafkaFilterFW.Builder(), new KafkaFilterFW())
            .wrap(new UnsafeBufferEx(new byte[64]), 0, 64).build();

    private final BeginFW beginRO = new BeginFW();
    private final FlushFW flushRO = new FlushFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final ResetFW resetRO = new ResetFW();
    private final SignalFW signalRO = new SignalFW();
    private final WindowFW windowRO = new WindowFW();
    private final ExtensionFW extensionRO = new ExtensionFW();
    private final KafkaBeginExFW kafkaBeginExRO = new KafkaBeginExFW();
    private final KafkaResetExFW kafkaResetExRO = new KafkaResetExFW();
    private final KafkaFlushExFW kafkaFlushExRO = new KafkaFlushExFW();

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final KafkaBeginExFW.Builder kafkaBeginExRW = new KafkaBeginExFW.Builder();
    private final KafkaDataExFW.Builder kafkaDataExRW = new KafkaDataExFW.Builder();
    private final KafkaFlushExFW.Builder kafkaFlushExRW = new KafkaFlushExFW.Builder();
    private final KafkaResetExFW.Builder kafkaResetExRW = new KafkaResetExFW.Builder();

    private final OctetsFW valueFragmentRO = new OctetsFW();
    private final KafkaCacheEntryFW entryRO = new KafkaCacheEntryFW();

    private final EngineContext context;
    private final int kafkaTypeId;
    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx extBuffer;
    private final Clock clock;
    private final Signaler signaler;
    private final BindingHandler streamFactory;
    private final LongUnaryOperator supplyInitialId;
    private final LongUnaryOperator supplyReplyId;
    private final LongSupplier supplyBudgetId;
    private final LongSupplier supplyTraceId;
    private final LongFunction<String> supplyNamespace;
    private final LongFunction<String> supplyLocalName;
    private final LongFunction<KafkaBindingConfig> supplyBinding;
    private final Function<String, KafkaCache> supplyCache;
    private final LongFunction<KafkaCacheRoute> supplyCacheRoute;
    private final LongToIntFunction supplyRemoteIndex;
    private final KafkaCacheCursorFactory cursorFactory;
    private final CRC32C crc32c;
    private final int reconnectDelay;
    private final int placementGroups;
    private final int workers;
    private static final int SIGNAL_RECONNECT = 1;
    private static final int SIGNAL_REPLY_FLUSH = 2;

    private int produceDeferred;
    private long produceTimestamp;
    private long produceProducerId;
    private short produceProducerEpoch;
    private int produceSequence;
    private long produceChecksum;
    private KafkaAckMode produceAckMode;
    private KafkaKeyFW produceKey;
    private ArrayFW<KafkaHeaderFW> produceHeaders;
    private ArrayFW<KafkaHeaderFW> produceTrailers;
    private KafkaHeaderFW produceHeader;
    private Array32FW.Builder<KafkaHeaderFW.Builder, KafkaHeaderFW> produceHeadersRW;

    private final Consumer<KafkaHeaderFW.Builder> produceHeaderWriter = i -> i.set(produceHeader);
    private final Consumer<KafkaHeaderFW> produceHeaderCopier = this::copyProduceHeader;
    private final Consumer<Array32FW.Builder<KafkaHeaderFW.Builder, KafkaHeaderFW>> produceHeadersWriter =
        this::writeProduceHeaders;
    private final Consumer<KafkaAckModeFW.Builder> produceAckModeWriter = a -> a.set(produceAckMode);
    private final Consumer<KafkaKeyFW.Builder> produceKeyWriter = k -> k
        .length(produceKey.length())
        .value(produceKey.value());
    private final Consumer<KafkaProduceDataExFW.Builder> produceFullWriter = f -> f
        .timestamp(produceTimestamp)
        .producerId(produceProducerId)
        .producerEpoch(produceProducerEpoch)
        .sequence(produceSequence)
        .crc32c(produceChecksum)
        .ackMode(produceAckModeWriter)
        .key(produceKeyWriter)
        .headers(produceHeadersWriter);
    private final Consumer<KafkaProduceDataExFW.Builder> produceInitWriter = f -> f
        .deferred(produceDeferred)
        .timestamp(produceTimestamp)
        .producerId(produceProducerId)
        .producerEpoch(produceProducerEpoch)
        .sequence(produceSequence)
        .crc32c(produceChecksum)
        .ackMode(produceAckModeWriter)
        .key(produceKeyWriter)
        .headers(produceHeadersWriter);
    private final Consumer<KafkaProduceDataExFW.Builder> produceFinWriter = f -> f.headers(produceHeadersWriter);
    private final Flyweight.Builder.Visitor produceFullVisitor = this::writeProduceFullEx;
    private final Flyweight.Builder.Visitor produceInitVisitor = this::writeProduceInitEx;
    private final Flyweight.Builder.Visitor produceFinVisitor = this::writeProduceFinEx;
    private final Consumer<OctetsFW.Builder> produceFullExtension = ex -> ex.set(produceFullVisitor);
    private final Consumer<OctetsFW.Builder> produceInitExtension = ex -> ex.set(produceInitVisitor);
    private final Consumer<OctetsFW.Builder> produceFinExtension = ex -> ex.set(produceFinVisitor);

    public KafkaCacheServerProduceFactory(
        KafkaConfiguration config,
        EngineContext context,
        LongFunction<KafkaBindingConfig> supplyBinding,
        Function<String, KafkaCache> supplyCache,
        LongFunction<KafkaCacheRoute> supplyCacheRoute)
    {
        this.context = context;
        this.kafkaTypeId = context.supplyTypeId(KafkaBinding.NAME);
        this.writeBuffer = context.writeBuffer();
        this.extBuffer = context.writeBuffer("extension");
        this.clock = context.clock();
        this.signaler = context.signaler();
        this.streamFactory = context.streamFactory();
        this.supplyInitialId = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.supplyBudgetId = context::supplyBudgetId;
        this.supplyNamespace = context::supplyNamespace;
        this.supplyLocalName = context::supplyLocalName;
        this.supplyTraceId = context::supplyTraceId;
        this.supplyBinding = supplyBinding;
        this.supplyCache = supplyCache;
        this.supplyCacheRoute = supplyCacheRoute;
        this.cursorFactory = new KafkaCacheCursorFactory(writeBuffer.capacity());
        this.supplyRemoteIndex = context::supplyClientIndex;
        this.crc32c = new CRC32C();
        this.reconnectDelay = config.cacheServerReconnect();
        this.placementGroups = config.cacheProducePlacementGroups();
        this.workers = ENGINE_WORKERS.getAsInt(config);
    }

    private void copyProduceHeader(
        KafkaHeaderFW header)
    {
        produceHeader = header;
        produceHeadersRW.item(produceHeaderWriter);
    }

    private void writeProduceHeaders(
        Array32FW.Builder<KafkaHeaderFW.Builder, KafkaHeaderFW> headersRW)
    {
        produceHeadersRW = headersRW;
        produceHeaders.forEach(produceHeaderCopier);
        produceTrailers.forEach(produceHeaderCopier);
    }

    private int writeProduceFullEx(
        MutableDirectBufferEx buffer,
        int offset,
        int limit)
    {
        return kafkaDataExRW.wrap(buffer, offset, limit)
            .typeId(kafkaTypeId)
            .produce(produceFullWriter)
            .build()
            .sizeof();
    }

    private int writeProduceInitEx(
        MutableDirectBufferEx buffer,
        int offset,
        int limit)
    {
        return kafkaDataExRW.wrap(buffer, offset, limit)
            .typeId(kafkaTypeId)
            .produce(produceInitWriter)
            .build()
            .sizeof();
    }

    private int writeProduceFinEx(
        MutableDirectBufferEx buffer,
        int offset,
        int limit)
    {
        return kafkaDataExRW.wrap(buffer, offset, limit)
            .typeId(kafkaTypeId)
            .produce(produceFinWriter)
            .build()
            .sizeof();
    }

    private void clearProduceRecord()
    {
        produceKey = null;
        produceHeaders = null;
        produceTrailers = null;
        produceHeader = null;
        produceHeadersRW = null;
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

        assert (initialId & 0x0000_0000_0000_0001L) != 0L;

        final OctetsFW extension = begin.extension();
        final ExtensionFW beginEx = extension.get(extensionRO::wrap);
        assert beginEx != null && beginEx.typeId() == kafkaTypeId;
        final KafkaBeginExFW kafkaBeginEx = extension.get(kafkaBeginExRO::wrap);
        final KafkaProduceBeginExFW kafkaProduceBeginEx = kafkaBeginEx.produce();

        final String16FW beginTopic = kafkaProduceBeginEx.topic();
        final int partitionId = kafkaProduceBeginEx.partition().partitionId();
        final int remoteIndex = supplyRemoteIndex.applyAsInt(initialId);
        final String topicName = beginTopic.asString();

        MessageConsumer newStream = null;

        final KafkaBindingConfig binding = supplyBinding.apply(routedId);
        final KafkaRouteConfig resolved = binding != null ? binding.resolve(authorization, topicName) : null;

        if (resolved != null)
        {
            final long resolvedId = resolved.id;
            final KafkaCacheRoute cacheRoute = supplyCacheRoute.apply(resolvedId);
            final long partitionKey = cacheRoute.topicPartitionKey(topicName, partitionId);
            final Int2IntHashMap leadersByPartitionId = cacheRoute.supplyLeadersByPartitionId(topicName);
            final int leaderId = KafkaCacheRoute.resolveLeaderId(leadersByPartitionId.get(partitionId), affinity);
            KafkaCacheServerProduceFan fan = cacheRoute.serverProduceFansByTopicPartition.get(partitionKey);
            if (fan == null)
            {
                final KafkaCacheServerProduceFan newFan =
                    new KafkaCacheServerProduceFan(routedId, resolvedId, authorization, affinity, partitionId, topicName,
                        leadersByPartitionId);

                cacheRoute.serverProduceFansByTopicPartition.put(partitionKey, newFan);
                fan = newFan;
            }

            final String cacheName = String.format("%s.%s", supplyNamespace.apply(routedId), supplyLocalName.apply(routedId));
            final KafkaCache cache = supplyCache.apply(cacheName);
            final KafkaCacheTopic topic = cache.supplyTopic(topicName);
            final KafkaCachePartition partition = topic.supplyProducePartition(clock, partitionId, remoteIndex);
            final int groups = topic.supplyProduceGroups(placementGroups, workers, leadersByPartitionId.size());

            newStream = new KafkaCacheServerProduceStream(
                    fan,
                    sender,
                    originId,
                    routedId,
                    initialId,
                    leaderId,
                    authorization,
                    partition,
                    topic.supplyProduceDoorbell(partitionId, remoteIndex % groups))::onServerMessage;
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
        int flags,
        long budgetId,
        int reserved,
        OctetsFW payload,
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
                .flags(flags)
                .budgetId(budgetId)
                .reserved(reserved)
                .payload(payload)
                .extension(extension)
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

    final class KafkaCacheServerProduceFan
    {
        private final long originId;
        private final long routedId;
        private final long authorization;
        private final long creditorId;
        private final int partitionId;
        private final String partionTopic;
        private final Int2IntHashMap leadersByPartitionId;
        private final List<KafkaCacheServerProduceStream> members;

        private long leaderId;
        private long initialId;
        private long replyId;
        private MessageConsumer receiver;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialPad;
        private int initialMax;
        private long initialBudgetId;
        private int initialFlags;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private long reconnectAt = NO_CANCEL_ID;
        private int reconnectAttempt;
        private int memberIndex;

        private long ackPartitionOffset = -1L;
        private long replyFlushArmed;
        private long replyFlushHandled;
        private long ackTimestamp = -1L;
        private long flushes;
        private long settledFlushes;
        private long deliveredEntries;
        private long acknowledgedEntries;

        private KafkaCacheServerProduceFan(
            long originId,
            long routedId,
            long authorization,
            long leaderId,
            int partitionId,
            String partionTopic,
            Int2IntHashMap leadersByPartitionId)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.authorization = authorization;
            this.partitionId = partitionId;
            this.partionTopic = partionTopic;
            this.leadersByPartitionId = leadersByPartitionId;
            this.members = new ArrayList<>();
            this.leaderId = leaderId;
            this.creditorId = supplyBudgetId.getAsLong();
        }

        private void onServerFanMemberOpening(
            long traceId,
            KafkaCacheServerProduceStream member)
        {
            if (member.leaderId != leaderId)
            {
                doServerFanInitialAbortIfNecessary(traceId);
                doServerFanReplyResetIfNecessary(traceId);
                leaderId = member.leaderId;

                members.forEach(KafkaCacheServerProduceStream::releaseDoorbells);
                members.forEach(m -> m.cleanupServer(traceId,  ERROR_NOT_LEADER_FOR_PARTITION));
                members.clear();
            }

            members.add(member);

            assert !members.isEmpty();

            doServerFanInitialBeginIfNecessary(traceId);

            if (StreamState.initialOpened(state))
            {
                member.doServerInitialWindow(traceId);
            }

            if (StreamState.replyOpened(state))
            {
                member.doServerReplyBeginIfNecessary(traceId);
            }
        }

        private void onServerFanMemberClosed(
            long traceId,
            KafkaCacheServerProduceStream member)
        {
            members.remove(member);
            member.releaseDoorbells();

            member.cursor.close();

            if (members.isEmpty())
            {
                if (reconnectAt != NO_CANCEL_ID)
                {
                    signaler.cancel(reconnectAt);
                    this.reconnectAt = NO_CANCEL_ID;
                }

                doServerFanInitialEndIfNecessary(traceId);

                state = StreamState.closeReply(state);
            }
        }

        private void doServerFanInitialBeginIfNecessary(
            long traceId)
        {
            if (StreamState.closed(state))
            {
                state = 0;
            }

            if (!StreamState.initialOpening(state))
            {
                if (leaderId == LEADER_UNKNOWN)
                {
                    leaderId = leadersByPartitionId.get(partitionId);
                }

                if (leaderId != LEADER_UNKNOWN)
                {
                    if (KafkaConfiguration.DEBUG)
                    {
                        System.out.format("%d %s PRODUCE connect, affinity %d\n", partitionId, partionTopic, leaderId);
                    }

                    doServerFanInitialBegin(traceId);
                }
                else
                {
                    doServerFanDiscoverLeaderIfNecessary(traceId);
                }
            }
        }

        private void doServerFanDiscoverLeaderIfNecessary(
            long traceId)
        {
            if (reconnectDelay != 0 && !members.isEmpty())
            {
                if (KafkaConfiguration.DEBUG)
                {
                    System.out.format("%d %s PRODUCE leader unknown, retry in %ds\n",
                        partitionId, partionTopic, reconnectDelay);
                }

                if (reconnectAt != NO_CANCEL_ID)
                {
                    signaler.cancel(reconnectAt);
                }

                this.reconnectAt = signaler.signalAt(
                        clock.millis() + Math.min(50 << reconnectAttempt++, SECONDS.toMillis(reconnectDelay)),
                        SIGNAL_RECONNECT,
                        this::onServerFanoutSignal);
            }
        }

        private void doServerFanInitialBegin(
            long traceId)
        {
            assert state == 0;

            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            state = StreamState.openingInitial(state);
            this.receiver = newStream(this::onServerFanMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                    initialMax,
                    traceId, authorization, leaderId,
                ex -> ex.set((b, o, l) -> kafkaBeginExRW.wrap(b, o, l)
                        .typeId(kafkaTypeId)
                        .produce(pr -> pr.transaction(TRANSACTION_NONE)
                                       .topic(partionTopic)
                                       .partition(part -> part.partitionId(partitionId).partitionOffset(DEFAULT_LATEST_OFFSET)))
                        .build()
                        .sizeof()));
        }

        private void doServerFanInitialEndIfNecessary(
            long traceId)
        {
            if (StreamState.initialOpening(state) && !StreamState.initialClosed(state))
            {
                doServerFanInitialEnd(traceId);
            }
        }

        private void doServerFanInitialDataIfNecessary(
            long traceId)
        {
            if (reconnectAt != NO_CANCEL_ID)
            {
                signaler.cancel(reconnectAt);
                onServerFanoutSignal(SIGNAL_RECONNECT);
            }

            memberIndex = KafkaProduceMemberRotation.drain(members, memberIndex, traceId);
        }

        private void doServerFanInitialData(
            long traceId,
            int flags,
            long budgetId,
            int reserved,
            OctetsFW payload,
            Consumer<OctetsFW.Builder> extension)
        {
            if (KafkaConfiguration.DEBUG_PRODUCE)
            {
                final long initialBudget = initialMax - (initialSeq - initialAck);
                System.out.format("[%d] [%d] [%d] kafka cache server fan [%d %s] %d - %d => %d\n",
                        currentTimeMillis(), currentThread().getId(),
                        initialId, partitionId, partionTopic, initialBudget, reserved, initialBudget - reserved);
            }

            assert hasInit(flags) != hasInit(initialFlags);

            initialFlags |= flags;

            if (hasFin(initialFlags))
            {
                initialFlags = NONE;
            }

            doData(receiver, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, flags, initialBudgetId, reserved, payload, extension);

            initialSeq += reserved;

            assert initialAck <= initialSeq;
        }

        private void doServerFanInitialEnd(
            long traceId)
        {
            doEnd(receiver, originId, routedId, initialId, initialSeq, initialAck, StreamState.closeInitial(state), initialMax,
                    traceId, authorization, EMPTY_EXTENSION);

            onServerFanInitialClosed();
        }

        private void doServerFanInitialAbortIfNecessary(
            long traceId)
        {
            if (StreamState.initialOpening(state) && !StreamState.initialClosed(state))
            {
                doServerFanInitialAbort(traceId);
            }
        }

        private void doServerFanInitialAbort(
            long traceId)
        {
            state = StreamState.abortingInitial(state);
            doAbort(receiver, originId, routedId, initialId, initialSeq, initialAck, StreamState.closeInitial(state), initialMax,
                    traceId, authorization, EMPTY_EXTENSION);

            onServerFanInitialClosed();
        }

        private void onServerFanInitialReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final OctetsFW extension = reset.extension();

            onServerFanInitialClosed();

            doServerFanReplyResetIfNecessary(traceId);

            final KafkaResetExFW kafkaResetEx = extension.get(kafkaResetExRO::tryWrap);
            final int error = kafkaResetEx != null ? kafkaResetEx.error() : UNKNOWN_ERROR;

            if (KafkaConfiguration.DEBUG)
            {
                System.out.format("%d %s PRODUCE disconnect, error %d\n", partitionId, partionTopic, error);
            }

            if (error == ERROR_NOT_LEADER_FOR_PARTITION ||
                error == ERROR_NETWORK_EXCEPTION ||
                error == UNKNOWN_ERROR)
            {
                if (error != UNKNOWN_ERROR)
                {
                    leaderId = LEADER_UNKNOWN;
                }

                members.forEach(s -> s.doServerInitialResetIfNecessary(traceId, extension));
            }
            else
            {
                members.forEach(s -> s.doFlushServerReplyIfNecessary(error, traceId));

                assert StreamState.closed(state);

                if (reconnectDelay != 0 && !members.isEmpty())
                {
                    if (reconnectAt != NO_CANCEL_ID)
                    {
                        signaler.cancel(reconnectAt);
                    }

                    this.reconnectAt = signaler.signalAt(
                            clock.millis() + Math.min(50 << reconnectAttempt++, SECONDS.toMillis(reconnectDelay)),
                            SIGNAL_RECONNECT,
                            this::onServerFanoutSignal);
                }
            }
        }

        private void onServerFanInitialWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();
            final long budgetId = window.budgetId();
            final int padding = window.padding();

            if (KafkaConfiguration.DEBUG_PRODUCE)
            {
                final long initialBudget = initialMax - (initialSeq - initialAck);
                final long newInitialBudget = maximum - (sequence - acknowledge);
                final long credit = newInitialBudget - initialBudget;
                System.out.format("[%d] [%d] [%d] kafka cache server fan [%d %s] %d + %d => %d\n",
                        currentTimeMillis(), currentThread().getId(),
                        initialId, partitionId, partionTopic, initialBudget, credit, initialBudget + credit);
            }

            if (EngineConfiguration.DEBUG_BUDGETS)
            {
                final long initialBudget = initialMax - (initialSeq - initialAck);
                final long newInitialBudget = maximum - (sequence - acknowledge);
                final long credit = newInitialBudget - initialBudget;
                System.out.format("[%d] [0x%016x] [0x%016x] cache server credit %d @ %d => %d\n",
                        System.nanoTime(), traceId, budgetId, credit, initialBudget, initialBudget + credit);
            }

            assert budgetId == 0L;

            assert acknowledge <= sequence;
            assert sequence <= initialSeq;
            assert acknowledge >= initialAck;
            assert maximum + acknowledge >= initialMax + initialAck;

            final boolean acknowledged = acknowledge > initialAck;

            this.initialAck = acknowledge;
            this.initialMax = maximum;
            this.initialPad = padding;
            this.initialBudgetId = budgetId;

            assert initialAck <= initialSeq;

            if (acknowledged)
            {
                onServerFanAcknowledged(acknowledge);
            }

            if (!StreamState.initialOpened(state))
            {
                onServerFanInitialOpened();
                this.reconnectAttempt = 0;

                members.forEach(s -> s.doServerInitialWindow(traceId));
            }

            if (acknowledged || initialAck == initialSeq)
            {
                doServerFanReplyFlushLater(traceId);
            }
            doServerFanInitialDataIfNecessary(traceId);
        }

        private void onServerFanAcknowledged(
            long acknowledge)
        {
            final boolean responded = flushes > settledFlushes;
            final long firstEntryIndex = acknowledgedEntries;

            for (KafkaCacheServerProduceStream member : members)
            {
                member.unacked.acknowledge(acknowledge);

                final long entryIndex = member.unacked.acknowledgedIndex();
                if (entryIndex != KafkaProduceUnacked.NO_INDEX)
                {
                    acknowledgedEntries = Math.max(acknowledgedEntries, entryIndex + 1);

                    if (responded)
                    {
                        member.ackPartitionOffset = ackPartitionOffset + (entryIndex - firstEntryIndex);
                        member.ackTimestamp = ackTimestamp;
                    }
                }
            }

            if (responded)
            {
                settledFlushes = flushes;
            }
        }

        private void onServerFanInitialOpened()
        {
            assert !StreamState.initialOpened(state);
            state = StreamState.openInitial(state);
        }

        private void onServerFanInitialClosed()
        {
            assert !StreamState.initialClosed(state);
            state = StreamState.closeInitial(state);
            replyFlushHandled = replyFlushArmed;

            members.forEach(m -> m.unacked.clear());
            acknowledgedEntries = deliveredEntries;
            settledFlushes = flushes;

            initialFlags = NONE;
            initialSeq = 0;
            initialAck = 0;
            initialMax = 0;
            initialPad = 0;
        }

        private void onServerFanMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                if (begin.streamId() == replyId)
                {
                    onServerFanReplyBegin(begin);
                }
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                if (end.streamId() == replyId)
                {
                    onServerFanReplyEnd(end);
                }
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                if (abort.streamId() == replyId)
                {
                    onServerFanReplyAbort(abort);
                }
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                if (flush.streamId() == replyId)
                {
                    onServerFanReplyFlush(flush);
                }
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                if (reset.streamId() == initialId)
                {
                    onServerFanInitialReset(reset);
                }
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                if (window.streamId() == initialId)
                {
                    onServerFanInitialWindow(window);
                }
                break;
            case SignalFW.TYPE_ID:
                final SignalFW signal = signalRO.wrap(buffer, index, index + length);
                onServerFanSignal(signal);
                break;
            default:
                break;
            }
        }

        private void doServerFanReplyFlushLater(
            long traceId)
        {
            if (replyFlushArmed == replyFlushHandled && !StreamState.initialClosed(state))
            {
                replyFlushArmed++;
                signaler.signalNow(originId, routedId, initialId, traceId, SIGNAL_REPLY_FLUSH, 0);
            }
        }

        private void onServerFanSignal(
            SignalFW signal)
        {
            final long traceId = signal.traceId();

            replyFlushHandled = replyFlushArmed;

            if (!StreamState.initialClosed(state))
            {
                members.forEach(s -> s.doFlushServerReplyIfNecessary(NO_ERROR, traceId));
            }
        }

        private void onServerFanReplyFlush(
            FlushFW flush)
        {
            final long traceId = flush.traceId();
            final OctetsFW extension = flush.extension();
            final KafkaFlushExFW kafkaFlushEx = extension.get(kafkaFlushExRO::wrap);
            final KafkaProduceFlushExFW kafkaProduceFlushEx = kafkaFlushEx.produce();

            this.ackPartitionOffset = kafkaProduceFlushEx.partition().partitionOffset();
            this.ackTimestamp = kafkaProduceFlushEx.timestamp();

            this.flushes++;

            if (initialAck == initialSeq)
            {
                members.forEach(m -> m.onAck(ackPartitionOffset, ackTimestamp));
                settledFlushes = flushes;
            }

            doServerFanReplyFlushLater(traceId);
        }

        private void onServerFanReplyBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();
            final OctetsFW extension = begin.extension();
            final ExtensionFW beginEx = extension.get(extensionRO::tryWrap);
            assert beginEx != null && beginEx.typeId() == kafkaTypeId;
            final KafkaBeginExFW kafkaBeginEx = extension.get(kafkaBeginExRO::wrap);
            assert kafkaBeginEx.kind() == KafkaBeginExFW.KIND_PRODUCE;
            final KafkaProduceBeginExFW kafkaProduceBeginEx = kafkaBeginEx.produce();
            final int partitionId = kafkaProduceBeginEx.partition().partitionId();

            state = StreamState.openingReply(state);

            assert partitionId == this.partitionId;

            members.forEach(s -> s.doServerReplyBeginIfNecessary(traceId));

            doServerFanReplyWindow(traceId, 0, 0, 0);
        }

        private void onServerFanReplyEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            state = StreamState.closeReply(state);

            doServerFanInitialEndIfNecessary(traceId);

            if (KafkaConfiguration.DEBUG)
            {
                System.out.format("%d %s PRODUCE disconnect\n", partitionId, partionTopic);
            }

            if (initialAck == initialSeq)
            {
                assert StreamState.closed(state);

                if (reconnectDelay != 0 && !members.isEmpty())
                {
                    if (reconnectAt != NO_CANCEL_ID)
                    {
                        signaler.cancel(reconnectAt);
                    }

                    this.reconnectAt = signaler.signalAt(
                            clock.millis() + Math.min(50 << reconnectAttempt++, SECONDS.toMillis(reconnectDelay)),
                            SIGNAL_RECONNECT,
                            this::onServerFanoutSignal);
                }
            }
            else
            {
                members.forEach(s -> s.doServerReplyEndIfNecessary(traceId));
            }
        }

        private void onServerFanReplyAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            state = StreamState.closeReply(state);

            doServerFanInitialAbortIfNecessary(traceId);

            if (KafkaConfiguration.DEBUG)
            {
                System.out.format("%d %s PRODUCE disconnect\n", partitionId, partionTopic);
            }

            members.forEach(s -> s.doServerReplyAbortIfNecessary(traceId));
        }

        private void onServerFanoutSignal(
            int signalId)
        {
            assert signalId == SIGNAL_RECONNECT;

            this.reconnectAt = NO_CANCEL_ID;

            final long traceId = supplyTraceId.getAsLong();
            doServerFanInitialBeginIfNecessary(traceId);
        }

        private void doServerFanReplyResetIfNecessary(
            long traceId)
        {
            if (StreamState.initialOpening(state) && !StreamState.replyClosed(state))
            {
                doServerFanReplyReset(traceId);
            }
        }

        private void doServerFanReplyReset(
            long traceId)
        {
            state = StreamState.closeReply(state);

            doReset(receiver, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, EMPTY_OCTETS);
        }

        private void doServerFanReplyWindow(
            long traceId,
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

                doWindow(receiver, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                        traceId, authorization, 0L, minReplyPad);
            }
        }
    }

    private final class KafkaCacheServerProduceStream implements KafkaProduceMemberRotation.Member
    {
        private final KafkaCachePartition partition;
        private final KafkaCacheDoorbell initialDoorbell;
        private final KafkaCacheCursor cursor;
        private final KafkaCacheServerProduceFan fan;
        private final MessageConsumer sender;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final long leaderId;
        private final long authorization;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private long partitionOffset = DEFAULT_LATEST_OFFSET;
        private int messageOffset;
        private final KafkaProduceUnacked unacked = new KafkaProduceUnacked();

        private long ackPartitionOffset = -1L;
        private long ackTimestamp = -1L;

        private long flushedAckPartitionOffset = -1L;
        private long flushedPartitionOffset = DEFAULT_LATEST_OFFSET;

        private boolean isProgressing = true;

        KafkaCacheServerProduceStream(
            KafkaCacheServerProduceFan fan,
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long leaderId,
            long authorization,
            KafkaCachePartition partition,
            KafkaCacheDoorbell initialDoorbell)
        {
            this.partition = partition;
            this.initialDoorbell = initialDoorbell;
            this.cursor = cursorFactory.newCursor(
                    cursorFactory
                        .asCondition(EMPTY_FILTER, KafkaEvaluation.LAZY),
                        KafkaDeltaType.NONE);
            this.fan = fan;
            this.sender = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.leaderId = leaderId;
            this.authorization = authorization;
        }

        private void onServerMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onServerInitialBegin(begin);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onServerInitialFlush(flush);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onServerInitialEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onServerInitialAbort(abort);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onServerReplyWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onServerReplyReset(reset);
                break;
            default:
                break;
            }
        }

        private void onServerInitialBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();
            final long affinity = begin.affinity();

            if (affinity != leaderId)
            {
                cleanupServer(traceId, ERROR_NOT_LEADER_FOR_PARTITION);
            }
            else
            {
                state = StreamState.openingInitial(state);

                KafkaCacheServerMetaWatch.open(context, supplyCacheRoute.apply(fan.routedId), fan.originId, fan.originId,
                    authorization, fan.partionTopic,
                    context.resolveAffinityId(KafkaCacheRoute.partitionPlacementKey(fan.partionTopic, fan.partitionId),
                        AffinityScope.LOCAL), traceId);

                fan.onServerFanMemberOpening(traceId, this);
            }

            final OctetsFW extension = begin.extension();
            final ExtensionFW beginEx = extension.get(extensionRO::tryWrap);
            assert beginEx != null && beginEx.typeId() == kafkaTypeId;
            final KafkaBeginExFW kafkaBeginEx = extension.get(kafkaBeginExRO::wrap);
            assert kafkaBeginEx.kind() == KafkaBeginExFW.KIND_PRODUCE;
            final KafkaProduceBeginExFW kafkaProduceBeginEx = kafkaBeginEx.produce();
            final long partitionOffset = kafkaProduceBeginEx.partition().partitionOffset() + 1;

            KafkaCachePartition.Node segmentNode = partition.seekNotBefore(partitionOffset);

            if (segmentNode.sentinel())
            {
                segmentNode = segmentNode.next();
            }
            cursor.init(segmentNode, partitionOffset, DEFAULT_LATEST_OFFSET);
        }

        private void onServerInitialFlush(
            FlushFW flush)
        {
            final long traceId = flush.traceId();
            final int reserved = flush.reserved();
            final OctetsFW extension = flush.extension();
            final KafkaFlushExFW kafkaFlushEx = extension.get(kafkaFlushExRO::wrap);
            final KafkaProduceFlushExFW kafkaProduceFlushEx = kafkaFlushEx.produce();
            final KafkaOffsetFW partition = kafkaProduceFlushEx.partition();
            final long partitionOffset = partition.partitionOffset();

            assert partitionOffset >= this.partitionOffset;
            this.partitionOffset = partitionOffset;

            initialDoorbell.clear();
            fan.members.forEach(m -> m.partitionOffset = Math.max(m.partitionOffset, m.partition.committed()));

            // defer reply window credit until next tick
            assert reserved == KafkaCacheServerFetchFactory.SIZE_OF_FLUSH_WITH_EXTENSION;

            fan.doServerFanInitialDataIfNecessary(traceId);
        }

        private void onServerInitialEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            state = StreamState.closeInitial(state);

            if (messageOffset == 0)
            {
                fan.onServerFanMemberClosed(traceId, this);

                doServerReplyEndIfNecessary(traceId);
            }
        }

        private void onServerInitialAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            state = StreamState.closeInitial(state);

            if (messageOffset == 0)
            {
                fan.onServerFanMemberClosed(traceId, this);

                doServerReplyAbortIfNecessary(traceId);
            }
        }

        @Override
        public long offset()
        {
            return cursor.offset;
        }

        @Override
        public void drain(
            long traceId)
        {
            if (cursor.offset <= partitionOffset && isProgressing)
            {
                doProduceInitialData(traceId);
            }
            else
            {
                cursor.next(entryRO);
            }

            partition.consume(cursor.offset - 1);
        }

        @Override
        public boolean draining()
        {
            return messageOffset != 0;
        }

        private void doProduceInitialData(
            long traceId)
        {
            if (cursor.offset <= partitionOffset)
            {
                final KafkaCacheEntryFW nextEntry = cursor.next(entryRO);

                if (nextEntry != null)
                {
                    final long partitionOffset = nextEntry.offset$();
                    final long timestamp = nextEntry.timestamp();
                    final long producerId = nextEntry.producerId();
                    final short producerEpoch = nextEntry.producerEpoch();
                    final int sequence = nextEntry.sequence();
                    final KafkaAckMode ackMode = KafkaAckMode.valueOf(nextEntry.ackMode());
                    final KafkaKeyFW key = nextEntry.paddedKey().key();
                    final ArrayFW<KafkaHeaderFW> headers = nextEntry.headers();
                    final ArrayFW<KafkaHeaderFW> trailers = nextEntry.trailers();
                    final OctetsFW value = nextEntry.paddedValue().value();
                    final int remaining = value != null ? value.sizeof() - messageOffset : 0;
                    assert remaining >= 0;
                    final int initialPad = fan.initialPad;
                    final int initialBudget = fan.initialMax - (int)(fan.initialSeq - fan.initialAck);
                    final int reserved = Math.min(remaining + initialPad, initialBudget);
                    final int entryFlags = nextEntry.flags();

                    assert partitionOffset >= cursor.offset : String.format("%d >= %d", partitionOffset, cursor.offset);

                    produce:
                    if (reserved >= initialPad)
                    {
                        if ((entryFlags & CACHE_ENTRY_FLAGS_ABORTED) != 0)
                        {
                            cursor.advance(partitionOffset + 1);
                            partition.consume(cursor.offset - 1);
                            doFlushServerReply(NO_ERROR, traceId);
                            doFlushServerReplyConsumed(traceId);
                            break produce;
                        }

                        final int length = Math.min(reserved - initialPad, remaining);
                        assert length >= 0 : String.format("%d >= 0", length);

                        final int deferred = remaining - length;
                        assert deferred >= 0 : String.format("%d >= 0", deferred);

                        if (messageOffset == 0 &&
                            length == 0 &&
                            deferred > 0)
                        {
                            break produce;
                        }

                        int flags = NONE;
                        if (messageOffset == 0)
                        {
                            flags = init(flags);
                        }
                        if (length == remaining)
                        {
                            flags = fin(flags);
                        }

                        OctetsFW fragment = value;
                        if (flags != COMPLETE)
                        {
                            final int fragmentOffset = value.offset() + messageOffset;
                            final int fragmentLimit = fragmentOffset + length;
                            fragment = valueFragmentRO.wrap(value.buffer(), fragmentOffset, fragmentLimit);
                        }

                        long checksum = 0;
                        if (hasInit(flags) && value != null)
                        {
                            checksum = KafkaCacheChecksum.compute(crc32c, value.buffer(), value.offset(), value.sizeof());
                        }

                        switch (flags)
                        {
                        case COMPLETE:
                            doServerInitialDataFull(traceId, timestamp, producerId, producerEpoch, sequence, checksum,
                                ackMode, key, headers, trailers, fragment, reserved, flags);
                            break;
                        case INIT:
                            doServerInitialDataInit(traceId, deferred, timestamp, producerId, producerEpoch, sequence,
                                checksum, ackMode, key, headers, trailers, fragment, reserved, flags);
                            break;
                        case NONE:
                            doServerInitialDataNone(traceId, fragment, reserved, length, flags);
                            break;
                        case FIN:
                            doServerInitialDataFin(traceId, headers, trailers, fragment, reserved, flags);
                            break;
                        }

                        if (!hasFin(flags))
                        {
                            this.messageOffset += length;
                        }
                        else
                        {
                            this.messageOffset = 0;
                            unacked.deliver(fan.initialSeq, partitionOffset, fan.deliveredEntries++);

                            if (StreamState.initialClosed(state))
                            {
                                fan.onServerFanMemberClosed(traceId, this);

                                doServerReplyEndIfNecessary(traceId);
                            }
                            else
                            {
                                cursor.advance(partitionOffset + 1);

                                if (ackMode == KafkaAckMode.NONE)
                                {
                                    partition.consume(cursor.offset - 1);
                                    doFlushServerReplyConsumed(traceId);
                                }
                            }
                        }
                    }
                }
            }

        }

        private void doServerInitialDataFull(
            long traceId,
            long timestamp,
            long producerId,
            short produceEpoch,
            int sequence,
            long checksum,
            KafkaAckMode ackMode,
            KafkaKeyFW key,
            ArrayFW<KafkaHeaderFW> headers,
            ArrayFW<KafkaHeaderFW> trailers,
            OctetsFW value,
            int reserved,
            int flags)
        {
            produceTimestamp = timestamp;
            produceProducerId = producerId;
            produceProducerEpoch = produceEpoch;
            produceSequence = sequence;
            produceChecksum = checksum;
            produceAckMode = ackMode;
            produceKey = key;
            produceHeaders = headers;
            produceTrailers = trailers;

            fan.doServerFanInitialData(traceId, flags, 0L, reserved, value, produceFullExtension);

            clearProduceRecord();
        }

        private void doServerInitialDataInit(
            long traceId,
            int deferred,
            long timestamp,
            long producerId,
            short produceEpoch,
            int sequence,
            long checksum,
            KafkaAckMode ackMode,
            KafkaKeyFW key,
            ArrayFW<KafkaHeaderFW> headers,
            ArrayFW<KafkaHeaderFW> trailers,
            OctetsFW value,
            int reserved,
            int flags)
        {
            produceDeferred = deferred;
            produceTimestamp = timestamp;
            produceProducerId = producerId;
            produceProducerEpoch = produceEpoch;
            produceSequence = sequence;
            produceChecksum = checksum;
            produceAckMode = ackMode;
            produceKey = key;
            produceHeaders = headers;
            produceTrailers = trailers;

            fan.doServerFanInitialData(traceId, flags, 0L, reserved, value, produceInitExtension);

            clearProduceRecord();
        }

        private void doServerInitialDataNone(
            long traceId,
            OctetsFW fragment,
            int reserved,
            int length,
            int flags)
        {
            fan.doServerFanInitialData(traceId, flags, 0L, reserved, fragment, EMPTY_EXTENSION);
        }

        private void doServerInitialDataFin(
            long traceId,
            ArrayFW<KafkaHeaderFW> headers,
            ArrayFW<KafkaHeaderFW> trailers,
            OctetsFW fragment,
            int reserved,
            int flags)
        {
            produceHeaders = headers;
            produceTrailers = trailers;

            fan.doServerFanInitialData(traceId, flags, 0L, reserved, fragment, produceFinExtension);

            clearProduceRecord();
        }

        private void doServerInitialResetIfNecessary(
            long traceId,
            Flyweight extension)
        {
            if (StreamState.initialOpening(state) && !StreamState.initialClosed(state))
            {
                doServerInitialReset(traceId, extension);
            }

            state = StreamState.closeInitial(state);
        }

        private void doServerInitialReset(
            long traceId,
            Flyweight extension)
        {
            state = StreamState.closeInitial(state);

            doReset(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, extension);
        }

        private void doServerInitialWindow(
            long traceId)
        {
            final int minInitialMax = fan.initialMax;
            final int minInitialNoAck = (int)(fan.initialSeq - fan.initialAck);
            final long newInitialAck = Math.max(initialSeq - minInitialNoAck, initialAck);

            if (newInitialAck > initialAck || minInitialMax > initialMax || !StreamState.initialOpened(state))
            {
                if (KafkaConfiguration.DEBUG_PRODUCE)
                {
                    final int initialBudget = initialMax - (int)(initialSeq - initialAck);
                    final int newInitialBudget = initialMax - (int)(initialSeq - initialAck);
                    final int credit = newInitialBudget - initialBudget;
                    System.out.format("[%d] [%d] [%d] kafka cache server [%s] %d + %d => %d\n",
                            currentTimeMillis(), currentThread().getId(),
                            initialId, partition, initialBudget, credit, initialBudget + credit);
                }

                initialAck = newInitialAck;
                assert initialAck <= initialSeq;

                initialMax = minInitialMax;

                state = StreamState.openInitial(state);

                doWindow(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, fan.creditorId, fan.initialPad);
            }
        }

        private void doFlushServerReplyIfNecessary(
                int error,
                long traceId)
        {
            if (StreamState.replyOpening(state) && !StreamState.replyClosed(state) && messageOffset == 0)
            {
                doFlushServerReply(error, traceId);
            }
        }

        private void doFlushServerReplyWithOffset(
            int error,
            long traceId,
            long flushOffset,
            long ackOffset,
            long ackTimestamp)
        {
            doFlush(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, 0L, SIZE_OF_FLUSH_WITH_EXTENSION,
                ex -> ex.set((b, o, l) -> kafkaFlushExRW.wrap(b, o, l)
                                                        .typeId(kafkaTypeId)
                                                        .produce(f -> f.partition(p -> p.partitionId(partition.id())
                                                                                        .partitionOffset(flushOffset))
                                                                       .error(error)
                                                                       .timestamp(ackTimestamp)
                                                                       .ackOffset(ackOffset))
                                                        .build()
                                                        .sizeof()));
        }

        private void doFlushServerReplyConsumed(
            long traceId)
        {
            if (StreamState.replyOpening(state) && !StreamState.replyClosed(state) && partition.replyDoorbell().ring(replyId))
            {
                doFlushServerReplyWithOffset(NO_ERROR, traceId, flushedPartitionOffset, ackPartitionOffset, ackTimestamp);
            }
        }

        private void doFlushServerReply(
            int error,
            long traceId)
        {
            final boolean unacknowledged = error == NO_ERROR && ackPartitionOffset < 0;
            final boolean alreadyFlushed = error == NO_ERROR &&
                ackPartitionOffset >= 0 &&
                ackPartitionOffset == flushedAckPartitionOffset;

            if (!unacknowledged && !alreadyFlushed)
            {
                isProgressing = error == NO_ERROR;
                final long flushOffset = error == NO_ERROR ? Math.min(partitionOffset, acknowledgedLimit()) : partitionOffset;

                if (KafkaProduceFlush.required(error != NO_ERROR, flushOffset, flushedPartitionOffset))
                {
                    if (error == NO_ERROR)
                    {
                        partition.ackRecord().publish(flushOffset, ackPartitionOffset, ackTimestamp);
                    }

                    if (error != NO_ERROR || partition.replyDoorbell().ring(replyId))
                    {
                        doFlushServerReplyWithOffset(error, traceId, flushOffset, ackPartitionOffset, ackTimestamp);
                    }
                    flushedPartitionOffset = flushOffset;
                }

                if (ackPartitionOffset >= 0)
                {
                    flushedAckPartitionOffset = ackPartitionOffset;
                }
            }
        }

        private void onAck(
            long ackOffset,
            long ackTimestamp)
        {
            this.ackPartitionOffset = ackOffset;
            this.ackTimestamp = ackTimestamp;
        }

        private long acknowledgedLimit()
        {
            final long oldestUnackedOffset = unacked.oldestOffset();

            return oldestUnackedOffset == KafkaProduceUnacked.NO_OFFSET
                ? cursor.offset - 1
                : oldestUnackedOffset - 1;
        }

        private void releaseDoorbells()
        {
            initialDoorbell.release(initialId);
            partition.replyDoorbell().release(replyId);
        }

        private void doServerReplyBeginIfNecessary(
            long traceId)
        {
            if (!StreamState.replyOpening(state))
            {
                doServerReplyBegin(traceId);
            }
        }

        private void doServerReplyBegin(
            long traceId)
        {
            state = StreamState.openingReply(state);

            doBegin(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, leaderId,
                ex -> ex.set((b, o, l) -> kafkaBeginExRW.wrap(b, o, l)
                        .typeId(kafkaTypeId)
                        .produce(p -> p.transaction(TRANSACTION_NONE)
                                       .topic(fan.partionTopic)
                                       .partition(par -> par.partitionId(fan.partitionId).partitionOffset(
                                           DEFAULT_LATEST_OFFSET)))
                        .build()
                        .sizeof()));
        }

        private void doServerReplyEndIfNecessary(
            long traceId)
        {
            if (StreamState.replyOpening(state) && !StreamState.replyClosed(state))
            {
                doServerReplyEnd(traceId);
            }

            state = StreamState.closeReply(state);
        }

        private void doServerReplyEnd(
                long traceId)
        {
            state = StreamState.closeReply(state);
            doEnd(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, EMPTY_EXTENSION);
        }

        private void doServerReplyAbortIfNecessary(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                doServerReplyAbort(traceId);
            }

            state = StreamState.closeReply(state);
        }

        private void doServerReplyAbort(
                long traceId)
        {
            state = StreamState.closeReply(StreamState.abortingReply(state));
            doAbort(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, EMPTY_EXTENSION);
        }

        private void onServerReplyWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final long budgetId = window.budgetId();
            final int padding = window.padding();
            final long traceId = window.traceId();

            assert sequence == acknowledge;
            assert budgetId == 0L;
            assert padding == 0;

            state = StreamState.openReply(state);
            isProgressing = true;
            fan.doServerFanInitialDataIfNecessary(traceId);
        }

        private void onServerReplyReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();

            state = StreamState.closeReply(state);

            if (messageOffset  == 0)
            {
                fan.onServerFanMemberClosed(traceId, this);
            }

            doServerInitialResetIfNecessary(traceId, EMPTY_OCTETS);
        }

        private void cleanupServer(
            long traceId,
            int error)
        {
            final KafkaResetExFW kafkaResetEx = kafkaResetExRW.wrap(extBuffer, 0, extBuffer.capacity())
                                                              .typeId(kafkaTypeId)
                                                              .error(error)
                                                              .build();

            cleanupServer(traceId, kafkaResetEx);
        }

        private void cleanupServer(
            long traceId,
            Flyweight extension)
        {
            doServerInitialReset(traceId, extension);
            doServerReplyAbortIfNecessary(traceId);
        }

    }
}
