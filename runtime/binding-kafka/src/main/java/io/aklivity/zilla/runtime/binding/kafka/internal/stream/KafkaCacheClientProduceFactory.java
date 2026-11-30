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
import static io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCachePartition.CACHE_ENTRY_FLAGS_ADVANCE;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaOffsetFW.Builder.DEFAULT_LATEST_OFFSET;
import static io.aklivity.zilla.runtime.engine.budget.BudgetCreditor.NO_CREDITOR_INDEX;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.concurrent.Signaler.NO_CANCEL_ID;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasFin;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasIncomplete;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasInit;
import static java.lang.System.currentTimeMillis;
import static java.lang.Thread.currentThread;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.nio.ByteBuffer;
import java.time.Clock;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;
import java.util.function.LongUnaryOperator;

import org.agrona.collections.Int2IntHashMap;
import org.agrona.collections.Long2ObjectHashMap;
import org.agrona.collections.LongArrayQueue;
import org.agrona.collections.MutableInteger;

import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaBinding;
import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration;
import io.aklivity.zilla.runtime.binding.kafka.internal.budget.KafkaCacheClientBudget;
import io.aklivity.zilla.runtime.binding.kafka.internal.budget.KafkaCacheClientProduceBudget;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCache;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheAckRecord;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheCursorFactory;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheCursorFactory.KafkaCacheCursor;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheDoorbell;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheModel;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCachePartition;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheProduceClaims;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheProduceIdleHead;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheProduceWaiter;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheSegment;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheTopic;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheTopicConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheTrailerEnvelope;
import io.aklivity.zilla.runtime.binding.kafka.internal.config.KafkaBindingConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.config.KafkaRouteConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.config.KafkaTopicType;
import io.aklivity.zilla.runtime.binding.kafka.internal.events.KafkaEventContext;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.Array32FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaAckMode;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaDeltaType;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaEvaluation;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaFilterFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaHeaderFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaKeyFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaOffsetFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaOffsetType;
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
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.budget.BudgetCreditor;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;
import io.aklivity.zilla.runtime.engine.model.ModelEnvelope;

public final class KafkaCacheClientProduceFactory implements BindingHandler
{
    private static final OctetsFW EMPTY_OCTETS = new OctetsFW().wrap(new UnsafeBufferEx(), 0, 0);
    private static final KafkaKeyFW EMPTY_KEY =
        new OctetsFW().wrap(new UnsafeBufferEx(ByteBuffer.wrap(new byte[] { 0x00 })), 0, 1)
            .get(new KafkaKeyFW()::wrap);
    private static final Consumer<OctetsFW.Builder> EMPTY_EXTENSION = ex -> {};
    private static final Array32FW<KafkaHeaderFW> EMPTY_TRAILERS =
            new Array32FW.Builder<>(new KafkaHeaderFW.Builder(), new KafkaHeaderFW())
                .wrap(new UnsafeBufferEx(new byte[8]), 0, 8)
                .build();
    private static final long PRODUCE_FLUSH_PRODUCER_ID = -1;
    private static final long NO_UNACKED_OFFSET = -1L;
    private static final short PRODUCE_FLUSH_PRODUCER_EPOCH = -1;
    private static final int PRODUCE_FLUSH_SEQUENCE = -1;

    private static final int PRODUCE_API_KEY = 0;
    private static final int PRODUCE_API_VERSION = 3;

    private static final int ERROR_RECORD_LIST_TOO_LARGE = 18;
    private static final int ERROR_KAFKA_STORAGE_ERROR = 56;
    private static final int NO_ERROR = -1;
    private static final int UNKNOWN_ERROR = -2;
    private static final int ERROR_INVALID_RECORD = 87;

    private static final Array32FW<KafkaFilterFW> EMPTY_FILTER =
        new Array32FW.Builder<>(new KafkaFilterFW.Builder(), new KafkaFilterFW())
            .wrap(new UnsafeBufferEx(new byte[64]), 0, 64).build();

    private static final int SIZE_OF_FLUSH_WITH_EXTENSION = 64;

    private static final String TRANSACTION_NONE = null;

    private static final int SIGNAL_GROUP_CLEANUP = 2;

    private static final int SIGNAL_RECONNECT = 3;
    private static final int SIGNAL_CLAIM_SERVE = 4;
    private static final int SIGNAL_CLAIM_GRANTED = 5;

    private static final int CLAIM_SLOT_FRAME_HEADER = 2 * Integer.BYTES;

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final FlushFW flushRO = new FlushFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final ResetFW resetRO = new ResetFW();
    private final WindowFW windowRO = new WindowFW();
    private final SignalFW signalRO = new SignalFW();
    private final ExtensionFW extensionRO = new ExtensionFW();
    private final KafkaBeginExFW kafkaBeginExRO = new KafkaBeginExFW();
    private final KafkaFlushExFW kafkaFlushExRO = new KafkaFlushExFW();

    private final KafkaResetExFW kafkaResetExRO = new KafkaResetExFW();

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();
    private final KafkaBeginExFW.Builder kafkaBeginExRW = new KafkaBeginExFW.Builder();
    private final KafkaDataExFW kafkaDataExRO = new KafkaDataExFW();
    private final KafkaResetExFW.Builder kafkaResetExRW = new KafkaResetExFW.Builder();
    private final KafkaFlushExFW.Builder kafkaFlushExRW = new KafkaFlushExFW.Builder();
    private final Array32FW.Builder<KafkaHeaderFW.Builder, KafkaHeaderFW> mergedTrailersRW =
        new Array32FW.Builder<>(new KafkaHeaderFW.Builder(), new KafkaHeaderFW());

    private final KafkaCacheEntryFW entryRO = new KafkaCacheEntryFW();

    private final int kafkaTypeId;
    private final KafkaEventContext event;
    private final long produceWorkerBudget;
    private final int produceSegmentBytes;
    private final Set<String> undersizedTopics = new HashSet<>();
    private final BufferPool bufferPool;
    private final MutableDirectBufferEx replayBuffer;
    private final BudgetCreditor creditor;
    private final Clock clock;
    private final Signaler signaler;
    private final BindingHandler streamFactory;
    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx extBuffer;
    private final MutableDirectBufferEx transformBuffer;
    private final MutableDirectBufferEx trailersMergeBuffer;
    private final LongUnaryOperator supplyReplyId;
    private final LongSupplier supplyTraceId;
    private final LongSupplier supplyBudgetId;
    private final LongFunction<String> supplyNamespace;
    private final LongFunction<String> supplyLocalName;
    private final LongFunction<KafkaBindingConfig> supplyBinding;
    private final Function<String, KafkaCache> supplyCache;
    private final LongFunction<KafkaCacheRoute> supplyCacheRoute;
    private final KafkaCacheCursorFactory cursorFactory;
    private final int initialBudgetMax;
    private final int localIndex;
    private final int cleanupDelay;
    private final int trailersSizeMax;
    private final int reconnectDelay;
    private final EngineContext context;
    private final KafkaCacheClientProduceBudget produceBudget;

    public KafkaCacheClientProduceFactory(
        KafkaConfiguration config,
        EngineContext context,
        LongFunction<KafkaBindingConfig> supplyBinding,
        Function<String, KafkaCache> supplyCache,
        LongFunction<KafkaCacheRoute> supplyCacheRoute)
    {
        this.context = context;
        this.kafkaTypeId = context.supplyTypeId(KafkaBinding.NAME);
        this.event = new KafkaEventContext(context);
        this.writeBuffer = context.writeBuffer("write");
        this.extBuffer = context.writeBuffer("extension");
        this.transformBuffer = context.writeBuffer("transform");
        this.trailersMergeBuffer = context.writeBuffer("trailersMerge");
        this.bufferPool = context.bufferPool();
        this.replayBuffer = new UnsafeBufferEx(new byte[bufferPool.slotCapacity()]);
        this.creditor = context.creditor();
        this.clock = context.clock();
        this.signaler = context.signaler();
        this.streamFactory = context.streamFactory();
        this.supplyReplyId = context::supplyReplyId;
        this.supplyTraceId = context::supplyTraceId;
        this.supplyBudgetId = context::supplyBudgetId;
        this.supplyNamespace = context::supplyNamespace;
        this.supplyLocalName = context::supplyLocalName;
        this.supplyBinding = supplyBinding;
        this.supplyCache = supplyCache;
        this.supplyCacheRoute = supplyCacheRoute;
        this.initialBudgetMax = bufferPool.slotCapacity();
        this.localIndex = context.index();
        this.cleanupDelay = config.cacheClientCleanupDelay();
        this.cursorFactory = new KafkaCacheCursorFactory(context.writeBuffer().capacity());
        this.trailersSizeMax = config.cacheClientTrailersSizeMax();
        this.reconnectDelay = config.cacheServerReconnect();
        this.produceWorkerBudget = KafkaCacheTopicConfig.produceWorkerBudget(config);
        this.produceSegmentBytes = config.cacheProduceSegmentBytes();
        this.produceBudget = new KafkaCacheClientProduceBudget(creditor, context::supplyDebitor, context.supplyBudgetId(),
            produceWorkerBudget);
    }

    public void close()
    {
        produceBudget.close();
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
        final ExtensionFW beginEx = extension.get(extensionRO::tryWrap);
        assert beginEx != null && beginEx.typeId() == kafkaTypeId;
        final KafkaBeginExFW kafkaBeginEx = extension.get(kafkaBeginExRO::wrap);
        assert kafkaBeginEx.kind() == KafkaBeginExFW.KIND_PRODUCE;
        final KafkaProduceBeginExFW kafkaProduceBeginEx = kafkaBeginEx.produce();
        final String16FW beginTopic = kafkaProduceBeginEx.topic();
        final int partitionId = kafkaProduceBeginEx.partition().partitionId();
        final String topicName = beginTopic.asString();

        MessageConsumer newStream = null;

        final KafkaBindingConfig binding = supplyBinding.apply(routedId);
        final KafkaRouteConfig resolved = binding != null ? binding.resolve(authorization, topicName) : null;

        if (resolved != null)
        {
            final long resolvedId = resolved.id;
            final KafkaCacheRoute cacheRoute = supplyCacheRoute.apply(resolvedId);
            final long topicKey = cacheRoute.topicKey(topicName);
            final long partitionKey = cacheRoute.topicPartitionKey(topicName, partitionId);

            KafkaCacheClientProduceFan fan = cacheRoute.clientProduceFansByTopicPartition.get(partitionKey);
            if (fan == null)
            {
                KafkaCacheClientBudget budget = cacheRoute.clientBudgetsByTopic.get(topicKey);

                if (budget == null)
                {
                    budget = new KafkaCacheClientBudget(creditor, supplyBudgetId.getAsLong(), bufferPool.slotCapacity());
                    cacheRoute.clientBudgetsByTopic.put(topicKey, budget);
                }

                final String cacheName =
                        String.format("%s.%s", supplyNamespace.apply(resolvedId), supplyLocalName.apply(resolvedId));
                final KafkaCache cache = supplyCache.apply(cacheName);
                final KafkaCacheTopic topic = cache.supplyTopic(topicName);
                final KafkaCachePartition partition = topic.supplyProducePartition(clock, partitionId, localIndex);
                final KafkaCacheDoorbell initialDoorbell = topic.supplyProduceDoorbell(partitionId);
                final long derivedSegmentBytes = produceWorkerBudget / KafkaCacheTopicConfig.PRODUCE_SEGMENTS_PER_WORKER_BUDGET;
                final int segmentBytes = partition.segmentBytes();
                final boolean raised = derivedSegmentBytes < produceSegmentBytes && segmentBytes > derivedSegmentBytes;
                final boolean cannotHoldRollAndHead = produceWorkerBudget < 2L * segmentBytes;
                if ((raised || cannotHoldRollAndHead) && undersizedTopics.add(topicName))
                {
                    event.produceStagingUndersized(begin.traceId(), routedId, topicName, produceWorkerBudget, segmentBytes);
                }
                final KafkaCacheClientProduceFan newFan =
                        new KafkaCacheClientProduceFan(routedId, resolvedId, authorization, budget,
                            partition, initialDoorbell, cacheRoute, topicName);

                cacheRoute.clientProduceFansByTopicPartition.put(partitionKey, newFan);
                fan = newFan;
            }

            final KafkaTopicType topicType = binding.resolveTopicType(topicName);
            final Int2IntHashMap leadersByPartitionId = cacheRoute.supplyLeadersByPartitionId(topicName);
            final int leaderId = KafkaCacheRoute.resolveLeaderId(leadersByPartitionId.get(partitionId), affinity);
            newStream = new KafkaCacheClientProduceStream(
                    fan,
                    sender,
                    originId,
                    routedId,
                    initialId,
                    leaderId,
                    authorization,
                    topicType)::onClientMessage;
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

    final class KafkaCacheClientProduceFan implements KafkaCacheProduceIdleHead
    {
        private final KafkaCachePartition partition;
        private final KafkaCacheDoorbell initialDoorbell;
        private final KafkaCacheAckRecord.Snapshot ackSnapshot = new KafkaCacheAckRecord.Snapshot();
        private final KafkaCacheCursor cursor;
        private final KafkaOffsetType defaultOffset;
        private final Long2ObjectHashMap<KafkaCacheClientProduceStream> members;
        private final long originId;
        private final long routedId;
        private final long authorization;
        private final int partitionId;

        private long initialId;
        private long replyId;
        private MessageConsumer receiver;
        private KafkaCacheClientBudget budget;
        private KafkaCacheRoute cacheRoute;
        private String topicName;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private int initialPad;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private final Consumer<KafkaOffsetFW.Builder> flushPartitionWriter = this::writeFlushPartition;
        private final Consumer<KafkaProduceFlushExFW.Builder> flushProduceWriter = f -> f.partition(flushPartitionWriter);
        private final Flyweight.Builder.Visitor flushExtensionVisitor = this::writeFlushExtension;
        private final Consumer<OctetsFW.Builder> flushExtension = ex -> ex.set(flushExtensionVisitor);

        private final LongArrayQueue claimGranted = new LongArrayQueue(NO_UNACKED_OFFSET);
        private long lastAckOffsetHighWatermark;
        private long reclaimOffsetNext;
        private long offsetHighWatermark = DEFAULT_LATEST_OFFSET;
        private int partitionOffset;
        private long memberLeaderId = KafkaCacheRoute.LEADER_UNKNOWN;
        private long groupCleanupId = NO_CANCEL_ID;
        private long partitionIndex = NO_CREDITOR_INDEX;
        private long reconnectAt = NO_CANCEL_ID;
        private int reconnectAttempt;

        private KafkaCacheClientProduceFan(
            long originId,
            long routedId,
            long authorization,
            KafkaCacheClientBudget budget,
            KafkaCachePartition partition,
            KafkaCacheDoorbell initialDoorbell,
            KafkaCacheRoute cacheRoute,
            String topicName)
        {
            this.initialDoorbell = initialDoorbell;
            this.originId = originId;
            this.routedId = routedId;
            this.authorization = authorization;
            this.partition = partition;
            this.partitionId = partition.id();
            this.budget = budget;
            this.cacheRoute = cacheRoute;
            this.topicName = topicName;
            this.members = new Long2ObjectHashMap<>();
            this.defaultOffset = KafkaOffsetType.LIVE;
            this.cursor = cursorFactory.newCursor(
                    cursorFactory
                        .asCondition(EMPTY_FILTER, KafkaEvaluation.LAZY),
                        KafkaDeltaType.NONE);

            initClientFanCursor();
        }

        @Override
        public boolean release()
        {
            final boolean released = partition.releaseIdleHead(partitionOffset, reclaimOffsetNext, produceBudget);

            if (released)
            {
                final long traceId = supplyTraceId.getAsLong();
                flushClientFanInitialIfNecessary(traceId);
                doFlushClientInitialIfNecessary(traceId);
            }

            return released;
        }

        private void initClientFanCursor()
        {
            partition.newProduceHeadIfNecessary(0L, produceBudget);

            KafkaCachePartition.Node segmentNode = partition.seekNotBefore(0);

            if (segmentNode.sentinel())
            {
                segmentNode = segmentNode.next();
            }

            if (!segmentNode.sentinel())
            {
                cursor.init(segmentNode, 0, 0);
            }
        }

        private void onClientFanMemberOpening(
            long traceId,
            KafkaCacheClientProduceStream member)
        {
            if (groupCleanupId != NO_CANCEL_ID)
            {
                signaler.cancel(groupCleanupId);

                groupCleanupId = NO_CANCEL_ID;
            }

            if (produceBudget.capacity() >= partition.segmentBytes())
            {
                members.put(member.initialId, member);
                memberLeaderId = member.leaderId;

                assert !members.isEmpty();

                doClientFanInitialBeginIfNecessary(traceId);

                if (StreamState.initialOpened(state))
                {
                    member.doClientInitialWindow(traceId, 0, initialMax);
                }

                if (StreamState.replyOpened(state))
                {
                    member.doClientReplyBeginIfNecessary(traceId);
                }
            }
            else
            {
                member.cleanupClient(traceId, ERROR_KAFKA_STORAGE_ERROR);
                onClientFanMemberClosed(traceId, member);
            }
        }

        private void onClientFanMemberClosed(
            long traceId,
            KafkaCacheClientProduceStream member)
        {
            members.remove(member.initialId);

            member.cancelClaim();
            member.markEntriesAborted();

            if (members.isEmpty())
            {
                if (cleanupDelay == 0)
                {
                    doClientFanInitialAbortIfNecessary(traceId);
                    doClientFanReplyResetIfNecessary(traceId);
                }
                else
                {
                    this.groupCleanupId = doClientFanoutInitialSignalAt(clock.millis() + SECONDS.toMillis(cleanupDelay),
                            traceId, SIGNAL_GROUP_CLEANUP);
                }
            }
        }

        private void onClientFanClaimGranted(
            KafkaCacheClientProduceStream member)
        {
            claimGranted.addLong(member.initialId);

            signaler.signalNow(originId, routedId, initialId, supplyTraceId.getAsLong(), SIGNAL_CLAIM_GRANTED, 0);
        }

        private void onClientFanClaimServe()
        {
            signaler.signalNow(originId, routedId, initialId, supplyTraceId.getAsLong(), SIGNAL_CLAIM_SERVE, 0);
        }

        void onLeaderReady(
            long traceId)
        {
            if (reconnectAt != NO_CANCEL_ID)
            {
                signaler.cancel(reconnectAt);
                this.reconnectAt = NO_CANCEL_ID;
                doClientFanInitialBeginIfNecessary(traceId);
            }
        }

        private void doClientFanInitialBeginIfNecessary(
            long traceId)
        {
            if (StreamState.closed(state))
            {
                state = 0;
            }

            if (!StreamState.initialOpening(state) && reconnectAt == NO_CANCEL_ID)
            {
                doClientFanInitialBegin(traceId);
            }
        }

        private void doClientFanInitialBegin(
            long traceId)
        {
            assert state == 0;

            final Int2IntHashMap leadersByPartitionId = cacheRoute.supplyLeadersByPartitionId(topicName);
            final int leaderId = KafkaCacheRoute.resolveLeaderId(leadersByPartitionId.get(partitionId), memberLeaderId);
            if (partitionIndex == NO_CREDITOR_INDEX)
            {
                this.partitionIndex = budget.acquire(partitionId);
            }
            assert partitionIndex != NO_CREDITOR_INDEX;

            this.initialId = context.supplyInitialId(routedId,
                context.resolveAffinityId(KafkaCacheRoute.partitionPlacementKey(topicName, partitionId)));
            this.replyId = supplyReplyId.applyAsLong(initialId);
            state = StreamState.openingInitial(state);
            this.receiver = newStream(this::onClientFanMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                    initialMax,
                    traceId, authorization, leaderId,
                ex -> ex.set((b, o, l) -> kafkaBeginExRW.wrap(b, o, l)
                        .typeId(kafkaTypeId)
                        .produce(p -> p.transaction(TRANSACTION_NONE)
                                       .topic(partition.topic())
                                       .partition(par -> par
                                           .partitionId(partitionId)
                                           .partitionOffset(lastAckOffsetHighWatermark - 1)))
                        .build()
                        .sizeof()));
        }

        private void onClientInitialData(
            KafkaCacheClientProduceStream stream,
            DataFW data)
        {
            final long traceId = data.traceId();
            final int flags = data.flags();
            final int reserved = data.reserved();
            final OctetsFW valueFragment = data.payload();

            int error = NO_ERROR;

            init:
            if (hasInit(flags))
            {
                stream.transformValueEnvelope.reset();

                final OctetsFW extension = data.extension();
                final ExtensionFW dataEx = extension.get(extensionRO::tryWrap);
                assert dataEx != null && dataEx.typeId() == kafkaTypeId;
                final KafkaDataExFW kafkaDataEx = extension.get(kafkaDataExRO::wrap);
                assert kafkaDataEx.kind() == KafkaDataExFW.KIND_PRODUCE;
                KafkaProduceDataExFW kafkaProduceDataExFW = kafkaDataEx.produce();
                final int deferred = kafkaProduceDataExFW.deferred();
                final long producerId = kafkaProduceDataExFW.producerId();
                final short producerEpoch = kafkaProduceDataExFW.producerEpoch();
                final int sequence = kafkaProduceDataExFW.sequence();
                final Array32FW<KafkaHeaderFW> headers = kafkaProduceDataExFW.headers();
                // trailersSizeMax is claimed twice in the log file: once for the final merged trailers
                // (committed at FIN) and once for the envelope's own claimed block (written directly by
                // KafkaCacheTrailerEnvelope.set() during encode, in place of a heap-resident buffer)
                final int headersSizeMax = headers.sizeof() + trailersSizeMax * 2;
                final long timestamp = kafkaProduceDataExFW.timestamp();
                final KafkaAckMode ackMode = kafkaProduceDataExFW.ackMode().get();
                final KafkaKeyFW key = kafkaProduceDataExFW.key();
                final int valueLength = valueFragment != null ? valueFragment.sizeof() + deferred : -1;
                final int maxValueLength = valueLength + headersSizeMax;

                if (maxValueLength > partition.segmentBytes())
                {
                    error = ERROR_RECORD_LIST_TOO_LARGE;
                    break init;
                }

                stream.valuePaddingMax = valueLength != -1 && stream.transformValue != KafkaCacheModel.NONE
                    ? stream.transformValue.padding(valueFragment.buffer(), valueFragment.offset(), valueLength)
                    : 0;

                stream.segment = partition.newProduceHeadIfNecessary(partitionOffset, key, valueLength,
                    stream.valuePaddingMax, headers.sizeof(), trailersSizeMax, stream);

                if (stream.segment != null)
                {
                    produceBudget.busy(this);
                    final long nextOffset = partition.nextOffset(defaultOffset);
                    assert partitionOffset >= 0 && partitionOffset >= nextOffset
                        : String.format("%d >= 0 && %d >= %d", partitionOffset, partitionOffset, nextOffset);

                    if (partition.writeProduceEntryStart(traceId, routedId, stream.authorization, partitionOffset,
                        stream.segment, stream.entryMark, stream.valueMark, stream.valueLimit, stream.trailersClaimMark,
                        timestamp, stream.initialId,
                        producerId, producerEpoch, sequence, ackMode, key, valueLength, stream.valuePaddingMax,
                        headers, trailersSizeMax, valueFragment, stream.transformKey, stream.transformValue) == -1)
                    {
                        error = ERROR_INVALID_RECORD;
                        break init;
                    }
                    stream.transformValueEnvelope.claim(stream.segment.segment().logFile(),
                        stream.trailersClaimMark.value, trailersSizeMax);
                    stream.partitionOffset = partitionOffset;
                    stream.unackedOffsets.addLong(partitionOffset);
                    partitionOffset++;
                }
                else
                {
                    error = partition.fitsProduceSegment(key, valueLength, stream.valuePaddingMax, headers.sizeof(),
                        trailersSizeMax) ? ERROR_KAFKA_STORAGE_ERROR : ERROR_RECORD_LIST_TOO_LARGE;

                    if (error == ERROR_KAFKA_STORAGE_ERROR &&
                        produceBudget.capacity() >= partition.segmentBytes() &&
                        stream.awaitClaim(DataFW.TYPE_ID, data.buffer(), data.offset(), data.sizeof()))
                    {
                        return;
                    }
                }
            }

            if (valueFragment != null && error == NO_ERROR)
            {
                if (partition.writeProduceEntryContinue(traceId, routedId, stream.authorization, flags, stream.segment,
                        stream.entryMark, stream.valueMark, stream.valueLimit,
                        valueFragment, stream.transformValue, stream.valuePaddingMax) == -1)
                {
                    error = ERROR_INVALID_RECORD;
                }
            }

            if (hasFin(flags) && error == NO_ERROR)
            {
                Array32FW<KafkaHeaderFW> trailers = EMPTY_TRAILERS;

                if (!hasInit(flags))
                {
                    final OctetsFW extension = data.extension();
                    final ExtensionFW dataEx = extension.get(extensionRO::tryWrap);

                    if (dataEx != null && dataEx.typeId() == kafkaTypeId)
                    {
                        final KafkaDataExFW kafkaDataEx = extension.get(kafkaDataExRO::wrap);
                        assert kafkaDataEx.kind() == KafkaDataExFW.KIND_PRODUCE;
                        final KafkaProduceDataExFW kafkaProduceDataExFW = kafkaDataEx.produce();
                        trailers = kafkaProduceDataExFW.headers();
                    }
                }

                if (!stream.transformValueEnvelope.isEmpty())
                {
                    final Array32FW.Builder<KafkaHeaderFW.Builder, KafkaHeaderFW> mergedTrailers =
                        mergedTrailersRW.wrap(trailersMergeBuffer, 0, trailersMergeBuffer.capacity());
                    trailers.forEach(t -> mergedTrailers.item(h -> h.nameLen(t.name().sizeof())
                        .name(t.name().value(), 0, t.name().sizeof())
                        .valueLen(t.value().sizeof())
                        .value(t.value().value(), 0, t.value().sizeof())));
                    stream.transformValueEnvelope.writeHeaders(mergedTrailers);
                    trailers = mergedTrailers.build();
                }

                partition.writeProduceEntryFin(stream.segment, stream.entryMark, stream.valueLimit, stream.initialSeq,
                    trailers, stream.transformValueEnvelope.isOverflowed());
                flushClientFanInitialIfNecessary(traceId);
            }

            if (hasIncomplete(flags) || error == ERROR_INVALID_RECORD)
            {
                markEntryAborted(stream.partitionOffset);
            }

            creditor.credit(traceId, partitionIndex, reserved);

            if (error != NO_ERROR)
            {
                event.produceError(traceId, originId, PRODUCE_API_KEY, PRODUCE_API_VERSION, error, topicName);
                stream.cleanupClient(traceId, error);
                onClientFanMemberClosed(traceId, stream);
            }
        }

        private void onClientInitialFlush(
            KafkaCacheClientProduceStream stream,
            FlushFW flush)
        {
            final long traceId = flush.traceId();
            final int reserved = flush.reserved();

            final int valuePaddingMax = stream.transformValue != KafkaCacheModel.NONE
                ? stream.transformValue.padding(EMPTY_OCTETS.buffer(), EMPTY_OCTETS.offset(), 0)
                : 0;

            stream.segment = partition.newProduceHeadIfNecessary(partitionOffset, EMPTY_KEY, 0, valuePaddingMax,
                EMPTY_TRAILERS.sizeof(), trailersSizeMax, stream);

            int error = NO_ERROR;
            if (stream.segment != null)
            {
                produceBudget.busy(this);
                final long nextOffset = partition.nextOffset(defaultOffset);
                assert partitionOffset >= 0 && partitionOffset >= nextOffset
                    : String.format("%d >= 0 && %d >= %d", partitionOffset, partitionOffset, nextOffset);

                partition.writeProduceEntryStart(traceId, routedId, stream.authorization, partitionOffset, stream.segment,
                    stream.entryMark, stream.valueMark, stream.valueLimit, stream.trailersClaimMark, clock.millis(),
                    stream.initialId,
                    PRODUCE_FLUSH_PRODUCER_ID, PRODUCE_FLUSH_PRODUCER_EPOCH, PRODUCE_FLUSH_SEQUENCE, KafkaAckMode.LEADER_ONLY,
                    EMPTY_KEY, 0, valuePaddingMax, EMPTY_TRAILERS, trailersSizeMax, EMPTY_OCTETS, stream.transformKey,
                    stream.transformValue);
                stream.partitionOffset = partitionOffset;
                stream.unackedOffsets.addLong(partitionOffset);
                partitionOffset++;

                Array32FW<KafkaHeaderFW> trailers = EMPTY_TRAILERS;

                partition.writeProduceEntryFin(stream.segment, stream.entryMark, stream.valueLimit, stream.initialSeq,
                    trailers, false);
                markEntryAborted(stream.partitionOffset);
                reclaimSegments();
                flushClientFanInitialIfNecessary(traceId);
            }
            else
            {
                error = partition.fitsProduceSegment(EMPTY_KEY, 0, valuePaddingMax, EMPTY_TRAILERS.sizeof(), trailersSizeMax)
                    ? ERROR_KAFKA_STORAGE_ERROR : ERROR_RECORD_LIST_TOO_LARGE;

                if (error == ERROR_KAFKA_STORAGE_ERROR &&
                    produceBudget.capacity() >= partition.segmentBytes() &&
                    stream.awaitClaim(FlushFW.TYPE_ID, flush.buffer(), flush.offset(), flush.sizeof()))
                {
                    return;
                }

                markEntryAborted(stream.partitionOffset);
            }

            creditor.credit(traceId, partitionIndex, reserved);

            if (error != NO_ERROR)
            {
                event.produceError(traceId, originId, PRODUCE_API_KEY, PRODUCE_API_VERSION, error, topicName);
                stream.cleanupClient(traceId, error);
                onClientFanMemberClosed(traceId, stream);
            }
        }

        private void flushClientFanInitialIfNecessary(
            long traceId)
        {
            final long oldOffsetHighWaterMark = offsetHighWatermark;
            long newOffsetHighWatermark = cursor.offset;

            do
            {
                newOffsetHighWatermark++;

                final KafkaCacheEntryFW nextEntry = cursor.next(entryRO);

                if (nextEntry != null && (nextEntry.flags() & CACHE_ENTRY_FLAGS_ADVANCE) != 0)
                {
                    cursor.advance(newOffsetHighWatermark);
                }

            } while (newOffsetHighWatermark == cursor.offset);

            offsetHighWatermark = cursor.offset - 1;

            if (offsetHighWatermark > oldOffsetHighWaterMark)
            {
                partition.commit(offsetHighWatermark);
                doFlushClientInitialIfNecessary(traceId);
            }
        }

        private void doFlushClientInitialIfNecessary(
            long traceId)
        {
            if (initialMax - (initialSeq - initialAck) >= SIZE_OF_FLUSH_WITH_EXTENSION &&
                initialDoorbell.ring(initialId))
            {
                doFlush(receiver, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, 0L, SIZE_OF_FLUSH_WITH_EXTENSION, flushExtension);
            }
        }

        private int writeFlushExtension(
            MutableDirectBufferEx buffer,
            int offset,
            int limit)
        {
            return kafkaFlushExRW.wrap(buffer, offset, limit)
                .typeId(kafkaTypeId)
                .produce(flushProduceWriter)
                .build()
                .sizeof();
        }

        private void writeFlushPartition(
            KafkaOffsetFW.Builder partition)
        {
            partition.partitionId(partitionId).partitionOffset(offsetHighWatermark);
        }

        private void doClientFanInitialAbortIfNecessary(
            long traceId)
        {
            if (StreamState.initialOpening(state) && !StreamState.initialClosed(state))
            {
                doClientFanInitialAbort(traceId);
            }
        }

        private void doClientFanInitialAbort(
            long traceId)
        {
            state = StreamState.abortingInitial(state);
            doAbort(receiver, originId, routedId, initialId, initialSeq, initialAck, StreamState.closeInitial(state), initialMax,
                    traceId, authorization, EMPTY_EXTENSION);

            onClientFanInitialClosed();
        }

        private void onClientFanInitialReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final OctetsFW extension = reset.extension();

            state = StreamState.closeInitial(state);

            final KafkaResetExFW kafkaResetEx = extension.get(kafkaResetExRO::tryWrap);
            final int error = kafkaResetEx != null ? kafkaResetEx.error() : UNKNOWN_ERROR;
            doClientFanReplyResetIfNecessary(traceId);

            if (reconnectDelay != 0 && !members.isEmpty() && KafkaError.of(error).isRetriable())
            {
                if (reconnectAt != NO_CANCEL_ID)
                {
                    signaler.cancel(reconnectAt);
                }

                this.reconnectAt = signaler.signalAt(
                        clock.millis() + Math.min(50 << reconnectAttempt++, SECONDS.toMillis(reconnectDelay)),
                        SIGNAL_RECONNECT,
                        this::onClientFanInitialSignalReconnect);
            }
            else
            {
                members.forEach((s, m) -> m.doClientInitialResetIfNecessary(traceId, extension));

                onClientFanInitialClosed();

                ackOffsetHighWatermark(error, traceId, offsetHighWatermark, -1L, -1L);
            }
        }

        private void onClientFanInitialWindow(
            WindowFW window)
        {
            final long traceId = window.traceId();
            final int padding = window.padding();

            this.initialPad = padding;

            if (!StreamState.initialOpened(state))
            {
                onClientFanInitialOpened();

                this.initialMax = initialBudgetMax;
                budget.credit(traceId, partitionIndex, initialMax);

                members.forEach((s, m) -> m.doClientInitialWindow(traceId, 0, initialMax));
            }
            doFlushClientInitialIfNecessary(traceId);
        }

        private void onClientFanInitialSignal(
            SignalFW signal)
        {
            final int signalId = signal.signalId();

            switch (signalId)
            {
            case SIGNAL_GROUP_CLEANUP:
                onClientFanInitialSignalCleanup(signal);
                break;
            case SIGNAL_CLAIM_SERVE:
                produceBudget.serve();
                break;
            case SIGNAL_CLAIM_GRANTED:
                onClientFanInitialSignalClaimGranted(signal);
                break;
            }
        }

        private void onClientFanInitialSignalClaimGranted(
            SignalFW signal)
        {
            final long traceId = signal.traceId();

            while (!claimGranted.isEmpty())
            {
                final KafkaCacheClientProduceStream member = members.get(claimGranted.removeLong());

                if (member != null)
                {
                    member.replayClaimSlot(traceId);
                }
            }
        }

        private void onClientFanInitialSignalCleanup(
            SignalFW signal)
        {
            final long traceId = signal.traceId();
            if (members.isEmpty())
            {
                doClientFanInitialAbortIfNecessary(traceId);
                doClientFanReplyResetIfNecessary(traceId);
            }
        }

        private void onClientFanInitialSignalReconnect(
            long signalId)
        {
            assert signalId == SIGNAL_RECONNECT;

            this.reconnectAt = NO_CANCEL_ID;
            final long traceId = supplyTraceId.getAsLong();

            doClientFanInitialBeginIfNecessary(traceId);
        }

        private void onClientFanInitialOpened()
        {
            assert !StreamState.initialOpened(state);
            state = StreamState.openInitial(state);
            this.reconnectAttempt = 0;
        }

        private void onClientFanInitialClosed()
        {
            state = StreamState.closeInitial(state);
            initialDoorbell.release(initialId);
            partition.replyDoorbell().release(replyId);

            if (partitionIndex != NO_CREDITOR_INDEX)
            {
                budget.release(partitionIndex, initialMax - (int)(initialSeq - initialAck));
                partitionIndex = NO_CREDITOR_INDEX;
            }

            initialSeq = 0L;
            initialAck = 0L;
            initialMax = 0;
            initialPad = 0;
        }

        private void onClientFanMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onClientFanReplyBegin(begin);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onClientFanReplyFlush(flush);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onClientFanReplyEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onClientFanReplyAbort(abort);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onClientFanInitialReset(reset);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onClientFanInitialWindow(window);
                break;
            case SignalFW.TYPE_ID:
                final SignalFW signal = signalRO.wrap(buffer, index, index + length);
                onClientFanInitialSignal(signal);
                break;
            default:
                break;
            }
        }

        private void onClientFanReplyBegin(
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

            state = StreamState.openReply(state);

            assert partitionId == this.partition.id();

            members.forEach((s, m) -> m.doClientReplyBeginIfNecessary(traceId));

            doClientFanReplyWindow(traceId);
        }

        private void onClientFanReplyFlush(
            FlushFW flush)
        {
            final long traceId = flush.traceId();
            final OctetsFW extension = flush.extension();
            final KafkaFlushExFW kafkaFlushEx = extension.get(kafkaFlushExRO::wrap);
            final KafkaProduceFlushExFW kafkaProduceFlushEx = kafkaFlushEx.produce();
            final KafkaOffsetFW partition = kafkaProduceFlushEx.partition();
            final int error = kafkaProduceFlushEx.error();

            long partitionOffset = partition.partitionOffset();
            long timestamp = kafkaProduceFlushEx.timestamp();
            long ackOffset = kafkaProduceFlushEx.ackOffset();

            if (error == NO_ERROR)
            {
                this.partition.replyDoorbell().clear();

                if (this.partition.ackRecord().read(ackSnapshot) && ackSnapshot.flushOffset() >= partitionOffset)
                {
                    partitionOffset = ackSnapshot.flushOffset();
                    ackOffset = ackSnapshot.ackOffset();
                    timestamp = ackSnapshot.timestamp();
                }
            }

            final long currentLastAckOffsetHighWatermark = lastAckOffsetHighWatermark;
            ackOffsetHighWatermark(error, traceId, partitionOffset, ackOffset, timestamp);

            if (error == NO_ERROR)
            {
                ackEntriesWithoutAcknowledgement(traceId);
            }

            if (error != NO_ERROR && lastAckOffsetHighWatermark > currentLastAckOffsetHighWatermark)
            {
                doClientFanReplyWindow(traceId);
            }

            produceBudget.serve();
        }

        private void ackOffsetHighWatermark(
            int error,
            long traceId,
            long partitionOffset,
            long ackOffset,
            long timestamp)
        {
            while (lastAckOffsetHighWatermark <= partitionOffset)
            {
                final KafkaCacheEntryFW entry = findEntry(lastAckOffsetHighWatermark);
                if (entry == null)
                {
                    lastAckOffsetHighWatermark++;
                    continue;
                }
                final long entryAckOffset = lastAckOffsetHighWatermark == partitionOffset ? ackOffset : -1L;
                final long memberStreamId = entry.ownerId();
                final KafkaCacheClientProduceStream member = members.get(memberStreamId);
                if (member != null)
                {
                    if (error != NO_ERROR)
                    {
                        member.onMessageError(error, traceId, partitionOffset);
                    }
                    else
                    {
                        member.onMessageAck(traceId, entry.offset$(), entry.acknowledge(), entryAckOffset, timestamp);
                    }
                }
                lastAckOffsetHighWatermark++;
            }

            reclaimSegments();
        }

        private void ackEntriesWithoutAcknowledgement(
            long traceId)
        {
            final long consumedOffset = partition.consumed();

            long offset = lastAckOffsetHighWatermark;
            while (offset < partitionOffset && offset <= consumedOffset && isEntryWithoutAcknowledgement(offset))
            {
                offset++;
            }

            if (offset > lastAckOffsetHighWatermark)
            {
                ackOffsetHighWatermark(NO_ERROR, traceId, offset - 1, -1L, -1L);
            }
        }

        private boolean isEntryWithoutAcknowledgement(
            long offset)
        {
            final KafkaCacheEntryFW entry = findEntry(offset);
            return entry != null && entry.ackMode() == KafkaAckMode.NONE.value();
        }

        private void reclaimSegments()
        {
            reclaimOffsetNext = Math.max(reclaimOffsetNext, lastAckOffsetHighWatermark);

            while (reclaimOffsetNext < partitionOffset && isEntryFinal(reclaimOffsetNext))
            {
                reclaimOffsetNext++;
            }

            partition.removeAcknowledgedSegments(reclaimOffsetNext, produceBudget);

            idleIfReleasable();
        }

        private void idleIfReleasable()
        {
            if (partition.idleHead(reclaimOffsetNext))
            {
                produceBudget.idle(this);
            }
        }

        private boolean isEntryFinal(
            long offset)
        {
            final KafkaCacheEntryFW entry = findEntry(offset);
            return entry != null && (entry.flags() & CACHE_ENTRY_FLAGS_ABORTED) != 0;
        }

        private KafkaCacheEntryFW findEntry(
            long partitionOffset)
        {
            return this.partition.seekNotAfter(partitionOffset).findEntry(entryRO, partitionOffset);
        }

        private void markEntryAborted(
            long partitionOffset)
        {
            this.partition.seekNotAfter(partitionOffset).markAbortedIfPresent(entryRO, partitionOffset);
        }

        private void onClientFanReplyEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            doClientFanInitialAbortIfNecessary(traceId);

            members.forEach((s, m) -> m.cleanupClient(traceId, EMPTY_OCTETS));

            state = StreamState.closeReply(state);
        }

        private void onClientFanReplyAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            doClientFanInitialAbortIfNecessary(traceId);

            members.forEach((s, m) -> m.cleanupClient(traceId, EMPTY_OCTETS));

            state = StreamState.closeReply(state);
        }

        private void doClientFanReplyResetIfNecessary(
            long traceId)
        {
            if (StreamState.initialOpening(state) && !StreamState.replyClosed(state))
            {
                doClientFanReplyReset(traceId);
            }
        }

        private void doClientFanReplyReset(
            long traceId)
        {
            state = StreamState.closeReply(state);

            doReset(receiver, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, EMPTY_OCTETS);
        }

        private void doClientFanReplyWindow(
            long traceId)
        {
            state = StreamState.openReply(state);

            doWindow(receiver, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, 0L, 0);
        }

        private long doClientFanoutInitialSignalAt(
            long timeMillis,
            long traceId,
            int signalId)
        {
            return signaler.signalAt(timeMillis, originId, routedId, initialId, traceId, signalId, 0);
        }
    }

    private final class KafkaCacheClientProduceStream implements KafkaCacheProduceClaims, KafkaCacheProduceWaiter
    {
        private long ackPartitionOffset;
        private long ackTimestamp;

        private final Consumer<KafkaOffsetFW.Builder> ackPartitionWriter = this::writeAckPartition;
        private final Consumer<KafkaProduceFlushExFW.Builder> ackProduceWriter = p -> p
            .partition(ackPartitionWriter)
            .timestamp(ackTimestamp);
        private final Flyweight.Builder.Visitor ackExtensionVisitor = this::writeAckExtension;
        private final Consumer<OctetsFW.Builder> ackExtension = ex -> ex.set(ackExtensionVisitor);

        private final LongArrayQueue unackedOffsets;
        private final MutableInteger entryMark;
        private final MutableInteger valueLimit;
        private final MutableInteger valueMark;
        private final MutableInteger trailersClaimMark;
        private final KafkaCacheClientProduceFan fan;
        private final MessageConsumer sender;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final long leaderId;
        private final long authorization;
        private final KafkaCacheModel transformKey;
        private final KafkaCacheModel transformValue;
        private final KafkaCacheTrailerEnvelope transformValueEnvelope;

        private long partitionOffset = DEFAULT_LATEST_OFFSET;
        private long acknowledgedOffset;

        private KafkaCachePartition.Node segment;

        private int claimSlot = NO_SLOT;
        private int claimSlotOffset;
        private int claimSlotLimit;
        private int claimHanded;
        private int claimFlushReserved;

        private int dataFlags = FIN;
        private int valuePaddingMax;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        KafkaCacheClientProduceStream(
            KafkaCacheClientProduceFan fan,
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long leaderId,
            long authorization,
            KafkaTopicType topicType)
        {
            this.unackedOffsets = new LongArrayQueue(NO_UNACKED_OFFSET);
            this.entryMark = new MutableInteger(0);
            this.valueMark = new MutableInteger(0);
            this.valueLimit = new MutableInteger(0);
            this.trailersClaimMark = new MutableInteger(0);
            this.fan = fan;
            this.sender = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.leaderId = leaderId;
            this.authorization = authorization;
            this.transformValueEnvelope = new KafkaCacheTrailerEnvelope();
            this.transformKey = KafkaCacheModel.encoder(topicType.keyModel, ModelEnvelope.NONE, transformBuffer);
            this.transformValue =
                KafkaCacheModel.encoder(topicType.valueModel, transformValueEnvelope, transformBuffer);
        }

        private void onClientMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onClientInitialBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onClientInitialData(data);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onClientInitialFlush(flush);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onClientInitialEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onClientInitialAbort(abort);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onClientReplyWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onClientReplyReset(reset);
                break;
            default:
                break;
            }
        }

        private void onClientInitialBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();

            state = StreamState.openingInitial(state);

            acknowledgedOffset = fan.partitionOffset - 1;

            fan.onClientFanMemberOpening(traceId, this);
        }

        private void onClientInitialData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final int reserved = data.reserved();

            dataFlags = data.flags();

            if (KafkaConfiguration.DEBUG_PRODUCE)
            {
                final int initialBudget = initialMax - (int)(initialSeq - initialAck);
                System.out.format("[%d] [%d] [%d] kafka cache client [%s] %d - %d => %d\n",
                        currentTimeMillis(), currentThread().getId(),
                        initialId, fan.partition, initialBudget, reserved, initialBudget - reserved);
            }

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence + reserved;

            assert initialAck <= initialSeq;

            if (initialSeq > initialAck + initialMax)
            {
                doClientInitialResetIfNecessary(traceId, EMPTY_OCTETS);
                doClientReplyAbortIfNecessary(traceId);
                fan.onClientFanMemberClosed(traceId, this);
            }
            else if (claimSlot != NO_SLOT)
            {
                appendClaimSlot(DataFW.TYPE_ID, data.buffer(), data.offset(), data.sizeof());
            }
            else if (!StreamState.initialClosed(state))
            {
                fan.onClientInitialData(this, data);
            }

            if (claimSlot == NO_SLOT)
            {
                // TODO: defer initialAck until previous DATA frames acked
                final boolean incomplete = hasIncomplete(dataFlags);
                final int noAck = incomplete ? 0 : (int) (initialSeq - initialAck);
                final int initialMax = incomplete ? initialBudgetMax : noAck + initialBudgetMax;
                doClientInitialWindow(traceId, noAck, initialMax);
            }
        }

        private void onClientInitialFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final long traceId = flush.traceId();
            final int reserved = flush.reserved();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence + reserved;

            assert initialAck <= initialSeq;

            if (reserved > 0)
            {
                if (initialSeq > initialAck + initialMax)
                {
                    doClientInitialResetIfNecessary(traceId, EMPTY_OCTETS);
                    doClientReplyAbortIfNecessary(traceId);
                    fan.onClientFanMemberClosed(traceId, this);
                }
                else if (claimSlot != NO_SLOT)
                {
                    appendClaimSlot(FlushFW.TYPE_ID, flush.buffer(), flush.offset(), flush.sizeof());
                }
                else
                {
                    fan.onClientInitialFlush(this, flush);
                }
            }

            if (claimSlot == NO_SLOT)
            {
                final int noAck = (int) (initialSeq - initialAck - reserved);
                doClientInitialWindow(traceId, noAck, Math.max(initialMax, initialBudgetMax));
            }
        }

        private void onClientInitialEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            state = StreamState.closeInitial(state);

            if (acknowledgedOffset == partitionOffset && claimSlot == NO_SLOT)
            {
                fan.onClientFanMemberClosed(traceId, this);

                doClientReplyEndIfNecessary(traceId);
            }
        }

        @Override
        public boolean claim(
            int bytes)
        {
            final boolean handed = claimHanded >= bytes;

            claimHanded -= handed ? bytes : 0;

            return handed || produceBudget.claim(bytes);
        }

        @Override
        public void unclaim(
            int bytes)
        {
            produceBudget.unclaim(bytes);
        }

        @Override
        public void remove(
            KafkaCacheSegment segment,
            int bytes)
        {
            produceBudget.remove(segment, bytes);
        }

        @Override
        public int bytes()
        {
            return fan.partition.segmentBytes();
        }

        @Override
        public void grant()
        {
            claimHanded = bytes();

            fan.onClientFanClaimGranted(this);
        }

        @Override
        public void poke()
        {
            fan.onClientFanClaimServe();
        }

        private boolean awaitClaim(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            final boolean replaying = buffer == replayBuffer;

            final boolean held = replaying || appendClaimSlot(msgTypeId, buffer, index, length);

            if (held)
            {
                doClientReplyBeginIfNecessary(supplyTraceId.getAsLong());
                produceBudget.await(this);
            }

            return held;
        }

        private boolean appendClaimSlot(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            if (claimSlot == NO_SLOT)
            {
                claimSlot = bufferPool.acquire(initialId);
                claimSlotOffset = 0;
                claimSlotLimit = 0;
            }

            final boolean held = claimSlot != NO_SLOT &&
                claimSlotLimit + CLAIM_SLOT_FRAME_HEADER + length <= bufferPool.slotCapacity();

            if (held)
            {
                final MutableDirectBufferEx slotBuffer = bufferPool.buffer(claimSlot);
                slotBuffer.putInt(claimSlotLimit, msgTypeId);
                slotBuffer.putInt(claimSlotLimit + Integer.BYTES, length);
                slotBuffer.putBytes(claimSlotLimit + CLAIM_SLOT_FRAME_HEADER, buffer, index, length);
                claimSlotLimit += CLAIM_SLOT_FRAME_HEADER + length;
            }

            return held;
        }

        private void replayClaimSlot(
            long traceId)
        {
            while (claimSlot != NO_SLOT && claimSlotOffset < claimSlotLimit && !produceBudget.waiting(this))
            {
                final MutableDirectBufferEx slotBuffer = bufferPool.buffer(claimSlot);
                final int frameOffset = claimSlotOffset;
                final int msgTypeId = slotBuffer.getInt(frameOffset);
                final int length = slotBuffer.getInt(frameOffset + Integer.BYTES);

                replayBuffer.putBytes(0, slotBuffer, frameOffset + CLAIM_SLOT_FRAME_HEADER, length);
                claimSlotOffset = frameOffset + CLAIM_SLOT_FRAME_HEADER + length;

                int flushReserved = 0;
                if (msgTypeId == DataFW.TYPE_ID)
                {
                    fan.onClientInitialData(this, dataRO.wrap(replayBuffer, 0, length));
                }
                else
                {
                    final FlushFW flush = flushRO.wrap(replayBuffer, 0, length);
                    flushReserved = flush.reserved();
                    fan.onClientInitialFlush(this, flush);
                }

                if (claimSlot != NO_SLOT && produceBudget.waiting(this))
                {
                    claimSlotOffset = frameOffset;
                }
                else
                {
                    claimFlushReserved += flushReserved;
                }
            }

            if (claimSlot != NO_SLOT && claimSlotOffset == claimSlotLimit)
            {
                final int flushReserved = claimFlushReserved;
                cancelClaim();

                final boolean incomplete = hasIncomplete(dataFlags);
                final int noAck = incomplete ? 0 : (int) (initialSeq - initialAck - flushReserved);
                doClientInitialWindow(traceId, noAck, incomplete ? initialBudgetMax : noAck + initialBudgetMax);
            }
        }

        private void cancelClaim()
        {
            produceBudget.cancel(this);

            if (claimHanded > 0)
            {
                produceBudget.unclaim(claimHanded);
                claimHanded = 0;
            }

            claimFlushReserved = 0;

            if (claimSlot != NO_SLOT)
            {
                bufferPool.release(claimSlot);
                claimSlot = NO_SLOT;
                claimSlotOffset = 0;
                claimSlotLimit = 0;
            }
        }

        private void onClientInitialAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            state = StreamState.closeInitial(state);

            if (partitionOffset != DEFAULT_LATEST_OFFSET && dataFlags != FIN)
            {
                fan.markEntryAborted(partitionOffset);
            }

            fan.onClientFanMemberClosed(traceId, this);

            doClientReplyAbortIfNecessary(traceId);
        }

        private void doClientInitialWindow(
            long traceId,
            long minInitialNoAck,
            int minInitialMax)
        {
            final long newInitialAck = Math.max(initialSeq - minInitialNoAck, initialAck);

            if (newInitialAck > initialAck || minInitialMax > initialMax || !StreamState.initialOpened(state))
            {
                if (KafkaConfiguration.DEBUG_PRODUCE)
                {
                    final int initialBudget = initialMax - (int)(initialSeq - initialAck);
                    final int newInitialBudget = minInitialMax - (int)(initialSeq - newInitialAck);
                    final int credit = newInitialBudget - initialBudget;
                    System.out.format("[%d] [%d] [%d] kafka cache client [%s] %d + %d => %d\n",
                            currentTimeMillis(), currentThread().getId(),
                            initialId, fan.partition, initialBudget, credit, initialBudget + credit);
                }

                initialAck = newInitialAck;
                assert initialAck <= initialSeq;

                initialMax = minInitialMax;

                state = StreamState.openInitial(state);

                doWindow(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, 0L, fan.initialPad);
            }
        }

        private void doClientInitialResetIfNecessary(
            long traceId,
            Flyweight extension)
        {
            if (StreamState.initialOpening(state) && !StreamState.initialClosed(state))
            {
                doClientInitialReset(traceId, extension);
            }

            state = StreamState.closeInitial(state);
        }

        private void doClientInitialReset(
            long traceId,
            Flyweight extension)
        {
            state = StreamState.closeInitial(state);

            doReset(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, extension);
        }

        private void doClientReplyBeginIfNecessary(
            long traceId)
        {
            if (!StreamState.replyOpening(state))
            {
                doClientReplyBegin(traceId);
            }
        }

        private void doClientReplyBegin(
            long traceId)
        {
            state = StreamState.openingReply(state);

            doBegin(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, leaderId,
                ex -> ex.set((b, o, l) -> kafkaBeginExRW.wrap(b, o, l)
                        .typeId(kafkaTypeId)
                        .produce(p -> p.transaction(TRANSACTION_NONE)
                                       .topic(fan.partition.topic())
                                       .partition(par -> par
                                           .partitionId(fan.partition.id())
                                           .partitionOffset(fan.offsetHighWatermark)))
                        .build()
                        .sizeof()));
        }

        private void doClientReplyFlush(
            long traceId,
            long partitionOffset,
            long timestamp)
        {
            this.ackPartitionOffset = partitionOffset;
            this.ackTimestamp = timestamp;

            doFlush(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, 0L, SIZE_OF_FLUSH_WITH_EXTENSION, ackExtension);
        }

        private int writeAckExtension(
            MutableDirectBufferEx buffer,
            int offset,
            int limit)
        {
            return kafkaFlushExRW.wrap(buffer, offset, limit)
                .typeId(kafkaTypeId)
                .produce(ackProduceWriter)
                .build()
                .sizeof();
        }

        private void writeAckPartition(
            KafkaOffsetFW.Builder partition)
        {
            partition.partitionId(fan.partition.id()).partitionOffset(ackPartitionOffset);
        }

        private void doClientReplyEnd(
            long traceId)
        {
            state = StreamState.closeReply(state);
            doEnd(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, EMPTY_EXTENSION);
        }

        private void doClientReplyAbort(
            long traceId)
        {
            state = StreamState.closeReply(StreamState.abortingReply(state));
            doAbort(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, EMPTY_EXTENSION);
        }

        private void doClientReplyEndIfNecessary(
            long traceId)
        {
            if (StreamState.replyOpening(state) && !StreamState.replyClosed(state))
            {
                doClientReplyEnd(traceId);
            }

            state = StreamState.closeReply(state);
        }

        private void doClientReplyAbortIfNecessary(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                doClientReplyAbort(traceId);
            }

            state = StreamState.closeReply(state);
        }

        private void onClientReplyWindow(
            WindowFW window)
        {
            state = StreamState.openReply(state);
        }

        private void onClientReplyReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();

            state = StreamState.closeReply(state);

            if (acknowledgedOffset == partitionOffset)
            {
                fan.onClientFanMemberClosed(traceId, this);

                doClientInitialResetIfNecessary(traceId, EMPTY_OCTETS);
            }
        }

        private void cleanupClient(
            long traceId,
            int error)
        {
            final KafkaResetExFW kafkaResetEx = kafkaResetExRW.wrap(extBuffer, 0, extBuffer.capacity())
                                                              .typeId(kafkaTypeId)
                                                              .error(error)
                                                              .build();

            cleanupClient(traceId, kafkaResetEx);
        }

        private void cleanupClient(
            long traceId,
            Flyweight extension)
        {
            // a value already mid-transform (INIT seen, no FIN yet) is abandoned here -- reset so this
            // stream's model instances never retain state from a torn-down value
            transformKey.reset();
            transformValue.reset();

            doClientInitialResetIfNecessary(traceId, extension);
            doClientReplyAbortIfNecessary(traceId);
        }

        private void onMessageAck(
            long traceId,
            long partitionOffset,
            long acknowledge,
            long ackOffset,
            long timestamp)
        {
            advanceAcknowledged(partitionOffset);
            doClientInitialWindow(traceId, initialSeq - acknowledge,
                Math.max(initialMax - (int) (acknowledge - initialAck), initialBudgetMax));
            if (ackOffset >= 0)
            {
                doClientReplyFlush(traceId, ackOffset, timestamp);
            }

            if (StreamState.initialClosed(state) && partitionOffset == this.partitionOffset)
            {
                doClientReplyEndIfNecessary(traceId);
                fan.onClientFanMemberClosed(traceId, this);
            }
        }

        private void onMessageError(
                int error,
                long traceId,
                long partitionOffset)
        {
            advanceAcknowledged(partitionOffset);

            final KafkaResetExFW kafkaResetEx = kafkaResetExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(kafkaTypeId)
                    .error(error)
                    .build();

            doClientInitialReset(traceId, kafkaResetEx);
            fan.onClientFanMemberClosed(traceId, this);
        }

        private void advanceAcknowledged(
            long partitionOffset)
        {
            acknowledgedOffset = partitionOffset;

            while (!unackedOffsets.isEmpty() && unackedOffsets.peekLong() <= partitionOffset)
            {
                unackedOffsets.removeLong();
            }
        }

        private void markEntriesAborted()
        {
            while (!unackedOffsets.isEmpty())
            {
                fan.markEntryAborted(unackedOffsets.removeLong());
            }
        }
    }
}
