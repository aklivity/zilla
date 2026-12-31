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
import static io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCachePartition.CACHE_ENTRY_FLAGS_AUTHORITATIVE;
import static io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCachePartition.CACHE_ENTRY_FLAGS_CONTROL;
import static io.aklivity.zilla.runtime.binding.kafka.internal.stream.KafkaCacheRoute.LEADER_UNKNOWN;
import static io.aklivity.zilla.runtime.binding.kafka.internal.stream.KafkaCacheServerFetchFactory.SIZE_OF_FLUSH_WITH_EXTENSION;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaIsolation.READ_COMMITTED;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaOffsetFW.Builder.DEFAULT_LATEST_OFFSET;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaOffsetFW.Builder.DEFAULT_STABLE_OFFSET;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaOffsetType.HISTORICAL;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaOffsetType.LIVE;
import static io.aklivity.zilla.runtime.engine.budget.BudgetCreditor.NO_BUDGET_ID;
import static io.aklivity.zilla.runtime.engine.budget.BudgetDebitor.NO_DEBITOR_INDEX;
import static io.aklivity.zilla.runtime.engine.concurrent.Signaler.NO_CANCEL_ID;
import static io.aklivity.zilla.runtime.engine.util.Flags.COMPLETE;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.INIT;
import static io.aklivity.zilla.runtime.engine.util.Flags.NONE;
import static io.aklivity.zilla.runtime.engine.util.Flags.SKIP;
import static io.aklivity.zilla.runtime.engine.util.Flags.fin;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasFin;
import static io.aklivity.zilla.runtime.engine.util.Flags.init;
import static io.aklivity.zilla.runtime.engine.util.Flags.skip;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;
import java.util.function.LongUnaryOperator;

import org.agrona.collections.Int2IntHashMap;
import org.agrona.collections.IntArrayList;

import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaBinding;
import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCache;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheCursorFactory;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheCursorFactory.KafkaCacheCursor;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheCursorFactory.KafkaFilterCondition;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheHeadersEnvelope;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheModel;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCachePartition;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCachePartition.Node;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheTopic;
import io.aklivity.zilla.runtime.binding.kafka.internal.config.KafkaBindingConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.config.KafkaRouteConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.config.KafkaTopicType;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.Array32FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.ArrayFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaDeltaFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaDeltaType;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaDeltaTypeFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaEvaluation;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaFilterFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaHeaderFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaIsolation;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaKeyFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaOffsetFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaOffsetType;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaTimestampType;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaTimestampTypeFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaTransactionResult;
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
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaFetchBeginExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaFetchDataExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaFetchFlushExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaFlushExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaResetExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.SignalFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.AffinityScope;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.budget.BudgetDebitor;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;
import io.aklivity.zilla.runtime.engine.model.ModelTransform;

public final class KafkaCacheClientFetchFactory implements BindingHandler
{
    private static final OctetsFW EMPTY_OCTETS = new OctetsFW().wrap(new UnsafeBufferEx(), 0, 0);
    private static final Consumer<OctetsFW.Builder> EMPTY_EXTENSION = ex -> {};
    private static final MessageConsumer NO_RECEIVER = (m, b, i, l) -> {};

    private static final int ERROR_NOT_LEADER_FOR_PARTITION = 6;

    private static final long OFFSET_LIVE = LIVE.value();
    private static final long OFFSET_HISTORICAL = HISTORICAL.value();

    private static final int SIGNAL_FANOUT_REPLY_WINDOW = 1;
    private static final int SIGNAL_RECONNECT = 2;

    private final BeginFW beginRO = new BeginFW();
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
    private static final ArrayFW<KafkaFilterFW> NO_FILTERS =
        new Array32FW.Builder<>(new KafkaFilterFW.Builder(), new KafkaFilterFW())
            .wrap(new UnsafeBufferEx(new byte[64]), 0, 64)
            .build();

    private final KafkaCacheEntryFW entryRO = new KafkaCacheEntryFW();
    private final KafkaCacheEntryFW dispatchEntryRO = new KafkaCacheEntryFW();
    private final KafkaFilterTerms filterTerms = new KafkaFilterTerms();

    private final int kafkaTypeId;
    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx extBuffer;
    private final BufferPool bufferPool;
    private final Clock clock;
    private final Signaler signaler;
    private final BindingHandler streamFactory;
    private final EngineContext context;
    private final LongUnaryOperator supplyReplyId;
    private final LongSupplier supplyTraceId;
    private final LongFunction<String> supplyNamespace;
    private final LongFunction<String> supplyLocalName;
    private final LongFunction<BudgetDebitor> supplyDebitor;
    private final LongFunction<KafkaBindingConfig> supplyBinding;
    private final Function<String, KafkaCache> supplyCache;
    private final LongFunction<KafkaCacheRoute> supplyCacheRoute;
    private final KafkaCacheCursorFactory cursorFactory;
    private final int reconnectDelay;

    public KafkaCacheClientFetchFactory(
        KafkaConfiguration config,
        EngineContext context,
        LongFunction<KafkaBindingConfig> supplyBinding,
        LongFunction<BudgetDebitor> supplyDebitor,
        Function<String, KafkaCache> supplyCache,
        LongFunction<KafkaCacheRoute> supplyCacheRoute)
    {
        this.kafkaTypeId = context.supplyTypeId(KafkaBinding.NAME);
        this.writeBuffer = context.writeBuffer("write");
        this.extBuffer = context.writeBuffer("extension");
        this.bufferPool = context.bufferPool();
        this.clock = context.clock();
        this.signaler = context.signaler();
        this.streamFactory = context.streamFactory();
        this.context = context;
        this.supplyReplyId = context::supplyReplyId;
        this.supplyTraceId = context::supplyTraceId;
        this.supplyNamespace = context::supplyNamespace;
        this.supplyLocalName = context::supplyLocalName;
        this.supplyBinding = supplyBinding;
        this.supplyDebitor = supplyDebitor;
        this.supplyCache = supplyCache;
        this.supplyCacheRoute = supplyCacheRoute;
        this.reconnectDelay = config.cacheServerReconnect();
        this.cursorFactory = new KafkaCacheCursorFactory(context.writeBuffer().capacity());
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
        assert kafkaBeginEx.kind() == KafkaBeginExFW.KIND_FETCH;
        final KafkaFetchBeginExFW kafkaFetchBeginEx = kafkaBeginEx.fetch();
        final String16FW beginTopic = kafkaFetchBeginEx.topic();
        final KafkaOffsetFW progress = kafkaFetchBeginEx.partition();
        final ArrayFW<KafkaFilterFW> filters = kafkaFetchBeginEx.filters();
        final KafkaEvaluation evaluation = kafkaFetchBeginEx.evaluation().get();
        final KafkaIsolation isolation = kafkaFetchBeginEx.isolation().get();
        final KafkaDeltaType deltaType = kafkaFetchBeginEx.deltaType().get();
        final String topicName = beginTopic.asString();

        MessageConsumer newStream = null;

        final KafkaBindingConfig binding = supplyBinding.apply(routedId);
        final KafkaRouteConfig resolved = binding != null ? binding.resolve(authorization, topicName) : null;

        if (resolved != null)
        {
            final long resolvedId = resolved.id;
            final int partitionId = progress.partitionId();
            final long partitionOffset = progress.partitionOffset();
            final KafkaCacheRoute cacheRoute = supplyCacheRoute.apply(resolvedId);
            final long partitionKey = cacheRoute.topicPartitionKey(topicName, partitionId);
            final Int2IntHashMap leadersByPartitionId = cacheRoute.supplyLeadersByPartitionId(topicName);

            KafkaCacheClientFetchFanout fanout = cacheRoute.clientFetchFanoutsByTopicPartition.get(partitionKey);
            if (fanout == null)
            {
                final String cacheName =
                        String.format("%s.%s", supplyNamespace.apply(resolvedId), supplyLocalName.apply(resolvedId));
                final KafkaCache cache = supplyCache.apply(cacheName);
                final KafkaCacheTopic topic = cache.supplyTopic(topicName);
                final KafkaCachePartition partition = topic.supplyFetchPartition(clock, partitionId);
                final long defaultOffset = resolved.with != null
                    ? KafkaOffsetType.valueOf(resolved.with.defaultOffset.toUpperCase()).value()
                    : KafkaOffsetType.HISTORICAL.value();
                final KafkaCacheClientFetchFanout newFanout =
                        new KafkaCacheClientFetchFanout(
                            routedId,
                            resolvedId,
                            authorization,
                            affinity,
                            leadersByPartitionId,
                            partition,
                            partitionKey,
                            defaultOffset);

                cacheRoute.clientFetchFanoutsByTopicPartition.put(partitionKey, newFanout);
                fanout = newFanout;
            }

            final KafkaTopicType topicType = binding.resolveTopicType(topicName);
            final KafkaFilterCondition condition = cursorFactory.asCondition(filters, evaluation);
            final long latestOffset = kafkaFetchBeginEx.partition().latestOffset();
            final KafkaOffsetType maximumOffset = KafkaOffsetType.valueOf((byte) latestOffset);
            final IntArrayList selectiveTerms = new IntArrayList();
            if (maximumOffset == HISTORICAL || !filterTerms.collect(filters, selectiveTerms))
            {
                selectiveTerms.clear();
            }
            final int leaderId = leadersByPartitionId.get(partitionId);

            newStream = new KafkaCacheClientFetchStream(
                    fanout,
                    sender,
                    originId,
                    routedId,
                    initialId,
                    leaderId,
                    authorization,
                    partitionOffset,
                    condition,
                    maximumOffset,
                    deltaType,
                    isolation,
                    topicType,
                    selectiveTerms)::onClientMessage;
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

    private static boolean closing(
        int state)
    {
        return StreamState.initialClosing(state) && StreamState.replyClosing(state);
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

    private final class KafkaCacheClientFetchDispatch
    {
        private final KafkaCacheFanoutIndex<KafkaCacheClientFetchStream> index = new KafkaCacheFanoutIndex<>();
        private final List<KafkaCacheClientFetchStream> unflushed = new ArrayList<>();
        private final Consumer<KafkaCacheClientFetchStream> waker = this::wake;
        private final Consumer<KafkaHeaderFW> headerWaker = this::wakeHeader;
        private final KafkaCacheClientFetchFanout group;
        private final LongSupplier isolatedOffset;

        private KafkaCacheCursor cursor;
        private long walkOffset;
        private long traceId;

        private KafkaCacheClientFetchDispatch(
            KafkaCacheClientFetchFanout group,
            LongSupplier isolatedOffset)
        {
            this.group = group;
            this.isolatedOffset = isolatedOffset;
        }

        private void register(
            KafkaCacheClientFetchStream member)
        {
            if (!member.terms.isEmpty() && !index.hasIndexed())
            {
                walkOffset = bound();
            }

            index.register(member, member.terms);

            if (!member.terms.isEmpty())
            {
                unflushed.add(member);
            }
        }

        private void unregister(
            KafkaCacheClientFetchStream member)
        {
            index.unregister(member);
            unflushed.remove(member);

            if (!index.hasIndexed())
            {
                closeCursor();
            }
        }

        private void clear()
        {
            index.clear();
            unflushed.clear();
            closeCursor();
        }

        private void dispatch(
            long traceId)
        {
            this.traceId = traceId;

            index.forEachWildcard(waker);
            wakeUnflushed();

            if (index.hasIndexed())
            {
                final long bound = bound();

                if (cursor == null && walkOffset < bound)
                {
                    Node segmentNode = group.partition.seekNotAfter(walkOffset + 1);
                    if (segmentNode.sentinel())
                    {
                        segmentNode = segmentNode.next();
                    }

                    final KafkaFilterCondition all = cursorFactory.asCondition(NO_FILTERS, KafkaEvaluation.EAGER);
                    cursor = cursorFactory.newCursor(all, KafkaDeltaType.NONE);
                    cursor.init(segmentNode, walkOffset + 1, group.latestOffset);
                }

                KafkaCacheEntryFW entry;
                while (cursor != null && (entry = cursor.next(dispatchEntryRO)) != null && entry.offset$() <= bound)
                {
                    walkOffset = entry.offset$();

                    index.beginEntry();
                    index.wake(KafkaFilterTerms.hashKey(entry.paddedKey().key().value()), waker);
                    entry.headers().forEach(headerWaker);

                    cursor.advance(entry.offset$() + 1);
                }
            }
        }

        private long bound()
        {
            return Math.min(group.partitionOffset, isolatedOffset.getAsLong());
        }

        private void wakeUnflushed()
        {
            for (int index = unflushed.size() - 1; index >= 0; index--)
            {
                if (index < unflushed.size())
                {
                    final KafkaCacheClientFetchStream member = unflushed.get(index);

                    if (member.flushFramesSent == 0)
                    {
                        wake(member);
                    }

                    if (member.flushFramesSent != 0)
                    {
                        unflushed.remove(member);
                    }
                }
            }
        }

        private void wake(
            KafkaCacheClientFetchStream member)
        {
            member.doClientReplyDataIfNecessary(traceId);
        }

        private void wakeHeader(
            KafkaHeaderFW header)
        {
            index.wake(KafkaFilterTerms.hashHeader(header.name(), header.value()), waker);
        }

        private void closeCursor()
        {
            if (cursor != null)
            {
                cursor.close();
                cursor = null;
            }
        }
    }

    final class KafkaCacheClientFetchFanout
    {
        private final long originId;
        private final long routedId;
        private final long authorization;
        private final Int2IntHashMap leadersByPartitionId;
        private final KafkaCachePartition partition;
        private final long partitionKey;
        private final List<KafkaCacheClientFetchStream> members;
        private final KafkaCacheClientFetchDispatch dispatchUncommitted;
        private final KafkaCacheClientFetchDispatch dispatchCommitted;

        private long leaderId;
        private long initialId;
        private long replyId;
        private MessageConsumer receiver;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private long partitionOffset;
        private long stableOffset;
        private long latestOffset;
        private long reconnectAt = NO_CANCEL_ID;
        private int reconnectAttempt;

        private KafkaCacheClientFetchFanout(
            long originId,
            long routedId,
            long authorization,
            long leaderId,
            Int2IntHashMap leadersByPartitionId,
            KafkaCachePartition partition,
            long partitionKey,
            long defaultOffset)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.authorization = authorization;
            this.leadersByPartitionId = leadersByPartitionId;
            this.partition = partition;
            this.partitionKey = partitionKey;
            this.partitionOffset = defaultOffset;
            this.stableOffset = DEFAULT_STABLE_OFFSET;
            this.latestOffset = DEFAULT_LATEST_OFFSET;
            this.members = new ArrayList<>();
            this.dispatchUncommitted = new KafkaCacheClientFetchDispatch(this, () -> this.latestOffset);
            this.dispatchCommitted = new KafkaCacheClientFetchDispatch(this, () -> this.stableOffset);
            this.leaderId = leaderId;
            this.receiver = NO_RECEIVER;
        }

        private void onClientFanoutMemberOpening(
            long traceId,
            KafkaCacheClientFetchStream member)
        {
            if (leaderId != LEADER_UNKNOWN && member.leaderId != leaderId && member.leaderId != LEADER_UNKNOWN)
            {
                doClientFanoutInitialAbortIfNecessary(traceId);
                doClientFanoutReplyResetIfNecessary(traceId);
                leaderId = member.leaderId;

                members.forEach(m -> m.cleanupClient(traceId, ERROR_NOT_LEADER_FOR_PARTITION));
                members.clear();
                clearDispatch();
            }

            members.add(member);
            dispatchOf(member).register(member);

            assert !members.isEmpty();

            doClientFanoutInitialBeginIfNecessary(traceId);

            if (StreamState.initialOpened(state))
            {
                member.doClientInitialWindow(traceId, 0L, 0, 0, 0);
            }

            if (isFanoutReplyOpened())
            {
                member.doClientReplyBeginIfNecessary(traceId);
            }
        }

        private KafkaCacheClientFetchDispatch dispatchOf(
            KafkaCacheClientFetchStream member)
        {
            return member.isolation == READ_COMMITTED ? dispatchCommitted : dispatchUncommitted;
        }

        private void dispatchMembers(
            long traceId)
        {
            dispatchUncommitted.dispatch(traceId);
            dispatchCommitted.dispatch(traceId);
        }

        private void clearDispatch()
        {
            dispatchUncommitted.clear();
            dispatchCommitted.clear();
        }

        private boolean isFanoutReplyOpened()
        {
            return StreamState.replyOpened(state);
        }

        private void onClientFanoutMemberClosed(
            long traceId,
            KafkaCacheClientFetchStream member)
        {
            members.remove(member);
            dispatchOf(member).unregister(member);

            if (members.isEmpty())
            {
                if (reconnectAt != NO_CANCEL_ID)
                {
                    signaler.cancel(reconnectAt);
                    this.reconnectAt = NO_CANCEL_ID;
                }

                doClientFanoutInitialAbortIfNecessary(traceId);
                doClientFanoutReplyResetIfNecessary(traceId);
            }
        }

        void onLeaderReady(
            long traceId)
        {
            if (leaderId == LEADER_UNKNOWN && reconnectAt != NO_CANCEL_ID)
            {
                signaler.cancel(reconnectAt);
                this.reconnectAt = NO_CANCEL_ID;
                doClientFanoutInitialBeginIfNecessary(traceId);
            }
        }

        private void doClientFanoutInitialBeginIfNecessary(
            long traceId)
        {
            if (StreamState.closed(state))
            {
                state = 0;
                initialSeq = 0;
                initialAck = 0;
                initialMax = 0;
                replySeq = 0;
                replyAck = 0;
                replyMax = 0;
            }

            if (!StreamState.initialOpening(state) && reconnectAt == NO_CANCEL_ID)
            {
                if (leaderId == LEADER_UNKNOWN)
                {
                    leaderId = leadersByPartitionId.get(partition.id());
                }

                if (leaderId != LEADER_UNKNOWN)
                {
                    doClientFanoutInitialBegin(traceId);
                }
                else
                {
                    doClientFanoutDiscoverLeaderIfNecessary(traceId);
                }
            }
        }

        private void doClientFanoutDiscoverLeaderIfNecessary(
            long traceId)
        {
            if (reconnectDelay != 0 && !members.isEmpty())
            {
                if (reconnectAt != NO_CANCEL_ID)
                {
                    signaler.cancel(reconnectAt);
                }

                this.reconnectAt = signaler.signalAt(
                    clock.millis() + Math.min(50 << reconnectAttempt++, SECONDS.toMillis(reconnectDelay)),
                    SIGNAL_RECONNECT,
                    this::onClientFanoutSignal);
            }
        }

        private void doClientFanoutInitialBegin(
            long traceId)
        {
            assert state == 0;

            this.initialId = context.supplyInitialId(routedId,
                context.resolveAffinityId(KafkaCacheRoute.partitionPlacementKey(partition.topic(), partition.id()),
                    AffinityScope.LOCAL));
            this.replyId = supplyReplyId.applyAsLong(initialId);
            state = StreamState.openingInitial(state);
            this.receiver = newStream(this::onClientFanoutMessage,
                originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, leaderId,
                ex -> ex.set((b, o, l) -> kafkaBeginExRW.wrap(b, o, l)
                        .typeId(kafkaTypeId)
                        .fetch(f -> f.topic(partition.topic())
                                     .partition(p -> p.partitionId(partition.id())
                                                      .partitionOffset(partitionOffset)
                                                      .stableOffset(stableOffset)
                                                      .latestOffset(latestOffset)))
                        .build()
                        .sizeof()));
        }

        private void doClientFanoutInitialAbortIfNecessary(
            long traceId)
        {
            if (StreamState.initialOpening(state) && !StreamState.initialClosed(state))
            {
                doClientFanoutInitialAbort(traceId);
            }
        }

        private void doClientFanoutInitialAbort(
            long traceId)
        {
            state = StreamState.closeInitial(StreamState.abortingInitial(state));
            doAbort(receiver, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, EMPTY_EXTENSION);

        }

        private void onClientFanoutMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onClientFanoutReplyBegin(begin);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onClientFanoutReplyFlush(flush);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onClientFanoutReplyEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onClientFanoutReplyAbort(abort);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onClientFanoutInitialReset(reset);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onClientFanoutInitialWindow(window);
                break;
            case SignalFW.TYPE_ID:
                final SignalFW signal = signalRO.wrap(buffer, index, index + length);
                onClientFanoutInitialSignal(signal);
                break;
            default:
                break;
            }
        }

        private void onClientFanoutInitialSignal(
            SignalFW signal)
        {
            final long traceId = signal.traceId();
            final int signalId = signal.signalId();

            assert signalId == SIGNAL_FANOUT_REPLY_WINDOW;

            doClientFanoutReplyWindow(traceId, 0, replyMax);
        }

        private void onClientFanoutReplyBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();
            final OctetsFW extension = begin.extension();
            final ExtensionFW beginEx = extension.get(extensionRO::tryWrap);
            assert beginEx != null && beginEx.typeId() == kafkaTypeId;
            final KafkaBeginExFW kafkaBeginEx = extension.get(kafkaBeginExRO::wrap);
            assert kafkaBeginEx.kind() == KafkaBeginExFW.KIND_FETCH;
            final KafkaFetchBeginExFW kafkaFetchBeginEx = kafkaBeginEx.fetch();
            final KafkaOffsetFW partition = kafkaFetchBeginEx.partition();
            final int partitionId = partition.partitionId();
            final long partitionOffset = partition.partitionOffset();
            final long stableOffset = partition.stableOffset();
            final long latestOffset = partition.latestOffset();

            state = StreamState.openingReply(state);

            assert partitionId == this.partition.id();
            assert partitionOffset >= 0 && partitionOffset >= this.partitionOffset;
            assert stableOffset <= latestOffset;

            this.partitionOffset = partitionOffset - 1L;
            this.stableOffset = stableOffset;
            this.latestOffset = latestOffset;

            members.forEach(s -> s.doClientReplyBeginIfNecessary(traceId));

            doClientFanoutReplyWindow(traceId, 0, bufferPool.slotCapacity());
        }

        private void onClientFanoutReplyFlush(
            FlushFW flush)
        {
            final long traceId = flush.traceId();
            final int reserved = flush.reserved();
            final OctetsFW extension = flush.extension();
            final KafkaFlushExFW kafkaFlushEx = extension.get(kafkaFlushExRO::wrap);
            final KafkaFetchFlushExFW kafkaFetchFlushEx = kafkaFlushEx.fetch();
            final KafkaOffsetFW partition = kafkaFetchFlushEx.partition();
            final long partitionOffset = partition.partitionOffset();
            final long latestOffset = partition.latestOffset();
            final long stableOffset = partition.stableOffset();
            replySeq += reserved;

            assert replyAck <= replySeq;
            assert stableOffset <= latestOffset;

            assert partitionOffset >= this.partitionOffset;
            this.partitionOffset = partitionOffset;
            this.stableOffset = stableOffset;
            this.latestOffset = latestOffset;

            dispatchMembers(traceId);

            // defer reply window credit until next tick
            assert reserved == SIZE_OF_FLUSH_WITH_EXTENSION;
            signaler.signalNow(originId, routedId, initialId, traceId, SIGNAL_FANOUT_REPLY_WINDOW, 0);
        }

        private void onClientFanoutReplyEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            members.forEach(s -> s.doClientReplyEndIfNecessary(traceId));
            members.forEach(s -> s.doClientInitialResetIfNecessary(traceId, EMPTY_OCTETS));
            members.clear();
            clearDispatch();

            state = StreamState.closeReply(state);

            doClientFanoutInitialEndIfNecessary(traceId);
        }

        private void onClientFanoutReplyAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            members.forEach(s -> s.doClientReplyAbortIfNecessary(traceId));
            members.forEach(s -> s.doClientInitialResetIfNecessary(traceId, EMPTY_OCTETS));
            members.clear();
            clearDispatch();

            state = StreamState.closeReply(state);

            doClientFanoutInitialAbortIfNecessary(traceId);
        }

        private void onClientFanoutInitialReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final OctetsFW extension = reset.extension();

            state = StreamState.closeInitial(state);

            doClientFanoutReplyResetIfNecessary(traceId);

            final KafkaResetExFW kafkaResetEx = extension.get(kafkaResetExRO::tryWrap);
            final int error = kafkaResetEx != null ? kafkaResetEx.error() : -1;

            if (error == ERROR_NOT_LEADER_FOR_PARTITION)
            {
                leaderId = LEADER_UNKNOWN;
            }

            if (reconnectDelay != 0 && !members.isEmpty() && KafkaError.of(error).isRetriable())
            {
                if (reconnectAt != NO_CANCEL_ID)
                {
                    signaler.cancel(reconnectAt);
                }

                this.reconnectAt = signaler.signalAt(
                    clock.millis() + Math.min(50 << reconnectAttempt++, SECONDS.toMillis(reconnectDelay)),
                    SIGNAL_RECONNECT,
                    this::onClientFanoutSignal);
            }
            else
            {
                members.forEach(s -> s.doClientInitialResetIfNecessary(traceId, extension));
                members.forEach(s -> s.doClientReplyAbortIfNecessary(traceId));
                members.clear();
                clearDispatch();
            }
        }

        private void onClientFanoutSignal(
            int signalId)
        {
            assert signalId == SIGNAL_RECONNECT;

            this.reconnectAt = NO_CANCEL_ID;

            final long traceId = supplyTraceId.getAsLong();

            doClientFanoutInitialBeginIfNecessary(traceId);
        }

        private void doClientFanoutInitialEndIfNecessary(
            long traceId)
        {
            if (!StreamState.initialClosed(state))
            {
                doClientFanoutInitialEnd(traceId);
            }
        }

        private void doClientFanoutInitialEnd(
            long traceId)
        {
            state = StreamState.closeInitial(state);

            doEnd(receiver, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, EMPTY_EXTENSION);
        }

        private void onClientFanoutInitialWindow(
            WindowFW window)
        {
            if (!StreamState.initialOpened(state))
            {
                this.reconnectAttempt = 0;

                final long traceId = window.traceId();

                state = StreamState.openInitial(state);

                members.forEach(s -> s.doClientInitialWindow(traceId, 0L, 0, 0, 0));
            }
        }

        private void doClientFanoutReplyResetIfNecessary(
            long traceId)
        {
            if (StreamState.initialOpening(state) && !StreamState.replyClosed(state))
            {
                doClientFanoutReplyReset(traceId);
            }
        }

        private void doClientFanoutReplyReset(
            long traceId)
        {
            state = StreamState.closeReply(state);

            doReset(receiver, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, EMPTY_OCTETS);
        }

        private void doClientFanoutReplyWindow(
            long traceId,
            int minReplyNoAck,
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
                        traceId, authorization, 0L, 0);
            }
        }
    }

    private final class KafkaCacheClientFetchStream
    {
        private final IntArrayList terms;
        private final KafkaCacheClientFetchFanout group;
        private final MessageConsumer sender;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final long leaderId;
        private final long authorization;
        private final KafkaIsolation isolation;
        private final KafkaDeltaType deltaType;
        private final KafkaOffsetType maximumOffset;
        private final LongSupplier isolatedOffset;
        private final LongSupplier initialGroupIsolatedOffset;
        private final KafkaCacheModel valueDecoder;
        private final KafkaCacheHeadersEnvelope valueEnvelope;
        private final MutableDirectBufferEx transformBuffer;
        private final OctetsFW decodedValueRO = new OctetsFW();

        private long dataTimestamp;
        private KafkaTimestampType dataTimestampType;
        private long dataProducerId;
        private long dataFilters;
        private KafkaKeyFW dataKey;
        private ArrayFW<KafkaHeaderFW> dataHeaders;
        private ArrayFW<KafkaHeaderFW> dataTrailers;
        private long dataAncestorOffset;
        private int dataPartitionId;
        private long dataPartitionOffset;
        private long dataStableOffset;
        private long dataLatestOffset;
        private Array32FW.Builder<KafkaHeaderFW.Builder, KafkaHeaderFW> dataHeadersBuilder;
        private KafkaHeaderFW dataHeader;

        private final Consumer<KafkaTimestampTypeFW.Builder> dataTimestampTypeWriter = this::writeDataTimestampType;
        private final Consumer<KafkaOffsetFW.Builder> dataPartitionWriter = this::writeDataPartition;
        private final Consumer<KafkaDeltaTypeFW.Builder> dataDeltaTypeWriter = this::writeDataDeltaType;
        private final Consumer<KafkaDeltaFW.Builder> dataDeltaWriter = this::writeDataDelta;
        private final Consumer<KafkaHeaderFW> dataHeaderCopier = this::copyDataHeader;
        private final Consumer<KafkaHeaderFW.Builder> dataHeaderWriter = this::writeDataHeader;
        private final Consumer<Array32FW.Builder<KafkaHeaderFW.Builder, KafkaHeaderFW>> dataHeadersWriter =
            this::writeDataHeaders;
        private final Consumer<KafkaFetchDataExFW.Builder> dataFetchWriter = this::writeDataFetch;
        private final Flyweight.Builder.Visitor dataExtensionVisitor = this::writeDataExtension;
        private final Consumer<OctetsFW.Builder> dataExtension = ex -> ex.set(dataExtensionVisitor);

        private KafkaCacheCursor cursor;
        private KafkaCacheCursor nextCursor;
        private int state;
        private int flushFramesSent;
        private int decodedLength;

        private long replyDebIndex = NO_DEBITOR_INDEX;
        private BudgetDebitor replyDeb;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyPad;
        private int replyMax;
        private int replyMin;

        private long replyBud;

        private long initialOffset;
        private int messageOffset;
        private long initialGroupPartitionOffset;
        private long initialGroupLatestOffset;
        private long initialGroupStableOffset;

        KafkaCacheClientFetchStream(
            KafkaCacheClientFetchFanout group,
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long leaderId,
            long authorization,
            long initialOffset,
            KafkaFilterCondition condition,
            KafkaOffsetType maximumOffset,
            KafkaDeltaType deltaType,
            KafkaIsolation isolation,
            KafkaTopicType topicType,
            IntArrayList selectiveTerms)
        {
            this.terms = selectiveTerms;
            this.group = group;
            this.sender = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.leaderId = leaderId;
            this.authorization = authorization;
            this.initialOffset = initialOffset;
            this.cursor = cursorFactory.newCursor(condition, deltaType);
            this.maximumOffset = maximumOffset;
            this.deltaType = deltaType;
            this.isolation = isolation;
            this.isolatedOffset = isolation == READ_COMMITTED ? () -> group.stableOffset : () -> group.latestOffset;
            this.initialGroupIsolatedOffset = isolation ==
                    READ_COMMITTED ? () -> initialGroupStableOffset : () -> initialGroupLatestOffset;
            final boolean transformsValue = topicType.valueModel != null;
            this.transformBuffer = transformsValue ? new UnsafeBufferEx(new byte[writeBuffer.capacity()]) : null;
            this.valueEnvelope = transformsValue ? new KafkaCacheHeadersEnvelope() : null;
            this.valueDecoder =
                KafkaCacheModel.reader(topicType.valueModel, ModelTransform.NONE, valueEnvelope, transformBuffer);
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
            final long affinity = begin.affinity();

            state = StreamState.openingInitial(state);

            if (affinity != leaderId && leaderId != LEADER_UNKNOWN)
            {
                doClientInitialWindow(traceId, 0L, 0, 0, 0);
                cleanupClient(traceId, ERROR_NOT_LEADER_FOR_PARTITION);
            }
            else
            {
                group.onClientFanoutMemberOpening(traceId, this);
            }
        }

        private void onClientInitialFlush(
            FlushFW flush)
        {
            final OctetsFW extension = flush.extension();
            final ExtensionFW flushEx = extension.get(extensionRO::tryWrap);

            final KafkaFlushExFW kafkaFlushEx = flushEx != null && flushEx.typeId() == kafkaTypeId ?
                extension.get(kafkaFlushExRO::tryWrap) : null;

            assert kafkaFlushEx != null;
            assert kafkaFlushEx.kind() == KafkaFlushExFW.KIND_FETCH;
            final KafkaFetchFlushExFW kafkaFetchFlush = kafkaFlushEx.fetch();
            final Array32FW<KafkaFilterFW> filters = kafkaFetchFlush.filters();
            final KafkaEvaluation evaluation = kafkaFetchFlush.evaluation().get();
            final KafkaFilterCondition condition = cursorFactory.asCondition(filters, evaluation);

            nextCursor = cursorFactory.newCursor(condition, deltaType);
            if (!StreamState.replyOpening(state))
            {
                cursor = nextCursor;
                nextCursor = null;
            }
            else
            {
                nextCursor.init(cursor);
                if (messageOffset == 0)
                {
                    cursor = nextCursor;
                    nextCursor = null;
                }
            }
        }

        private void onClientInitialEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            state = StreamState.closeInitial(state);

            group.onClientFanoutMemberClosed(traceId, this);

            doClientReplyEndIfNecessary(traceId);
        }

        private void onClientInitialAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            state = StreamState.closeInitial(state);

            group.onClientFanoutMemberClosed(traceId, this);

            doClientReplyAbortIfNecessary(traceId);
        }

        private void doClientInitialWindow(
            long traceId,
            long budgetId,
            int minInitialWin,
            int minInitialPad,
            int minInitialMax)
        {
            final long newInitialAck = Math.max(initialSeq - minInitialWin, initialAck);

            if (newInitialAck > initialAck || minInitialMax > initialMax || !StreamState.initialOpened(state))
            {
                initialAck = newInitialAck;
                assert initialAck <= initialSeq;

                initialMax = minInitialMax;

                state = StreamState.openInitial(state);

                doWindow(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, budgetId, minInitialPad);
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

            this.initialGroupPartitionOffset = group.partitionOffset;
            this.initialGroupLatestOffset = group.latestOffset;
            this.initialGroupStableOffset = group.stableOffset;

            if (initialOffset == OFFSET_LIVE)
            {
                this.initialOffset = group.latestOffset + 1;
            }
            else if (initialOffset == OFFSET_HISTORICAL)
            {
                final Node segmentNode = group.partition.seekNotBefore(0L);
                assert !segmentNode.sentinel();
                this.initialOffset = segmentNode.segment().baseOffset();
            }
            assert initialOffset >= 0;

            Node segmentNode = group.partition.seekNotAfter(initialOffset);
            if (segmentNode.sentinel())
            {
                segmentNode = segmentNode.next();
            }
            cursor.init(segmentNode, initialOffset, initialGroupLatestOffset);

            doBegin(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, leaderId,
                ex -> ex.set((b, o, l) -> kafkaBeginExRW.wrap(b, o, l)
                        .typeId(kafkaTypeId)
                        .fetch(f -> f.topic(group.partition.topic())
                                     .partition(p -> p.partitionId(group.partition.id())
                                                      .partitionOffset(cursor.offset)
                                                      .stableOffset(group.stableOffset)
                                                      .latestOffset(initialGroupLatestOffset))
                                     .isolation(i -> i.set(isolation))
                                     .deltaType(t -> t.set(deltaType)))
                        .build()
                        .sizeof()));
        }

        private void doClientReplyDataIfNecessary(
            long traceId)
        {
            assert !closing(state) :
                String.format("!replyClosing(%08x) [%016x] [%016x] [%016x] %s",
                        state, replyBud, replyId, replyDebIndex, replyDeb);

            final long initialIsolatedOffset = initialGroupIsolatedOffset.getAsLong();

            while (StreamState.replyOpened(state) &&
                !StreamState.replyClosing(state) &&
                (replyMax - (int)(replySeq - replyAck)) >= replyPad &&
                cursor.offset <= group.partitionOffset &&
                cursor.offset <= isolatedOffset.getAsLong())
            {
                final KafkaCacheEntryFW nextEntry = cursor.next(entryRO);

                if (flushFramesSent == 0 &&
                    (nextEntry == null && group.partitionOffset >= initialIsolatedOffset ||
                    nextEntry != null && nextEntry.offset$() > initialIsolatedOffset))
                {
                    doClientReplyFlush(traceId, initialIsolatedOffset);
                }

                if (nextEntry == null || nextEntry.offset$() > group.latestOffset)
                {
                    if (maximumOffset == HISTORICAL)
                    {
                        cursor.advance(group.partitionOffset + 1);
                    }
                    break;
                }

                final long descendantOffset = nextEntry.descendant();
                if (descendantOffset != -1L && descendantOffset <= initialGroupPartitionOffset &&
                    group.partition.cleanupPolicy().compact())
                {
                    this.messageOffset = 0;

                    cursor.advance(nextEntry.offset$() + 1);
                    continue;
                }

                final int nextEntryFlags = nextEntry.flags();
                switch (isolation)
                {
                case READ_COMMITTED:
                    if ((nextEntryFlags & CACHE_ENTRY_FLAGS_ABORTED) != 0 ||
                        (nextEntryFlags & CACHE_ENTRY_FLAGS_CONTROL) != 0)
                    {
                        cursor.advance(nextEntry.offset$() + 1);
                        continue;
                    }
                    break;
                case READ_UNCOMMITTED:
                    if ((nextEntryFlags & CACHE_ENTRY_FLAGS_CONTROL) != 0)
                    {
                        doClientReplyFlush(traceId, nextEntry);
                        continue;
                    }
                    break;
                }

                final long replySeqSnapshot = replySeq;

                doClientReplyData(traceId, nextEntry);

                if (replySeq == replySeqSnapshot ||
                    maximumOffset == HISTORICAL && cursor.offset > initialGroupLatestOffset)
                {
                    break;
                }
            }

            if (flushFramesSent == 0 &&
                StreamState.replyOpened(state) &&
                !StreamState.replyClosing(state) &&
                group.partitionOffset >= initialIsolatedOffset &&
                cursor.offset > initialIsolatedOffset)
            {
                doClientReplyFlush(traceId, cursor.offset - 1);
            }

            if (maximumOffset == HISTORICAL && cursor.offset > initialGroupLatestOffset)
            {
                doClientReplyEndIfNecessary(traceId);
            }
        }

        private void doClientReplyData(
            long traceId,
            KafkaCacheEntryFW nextEntry)
        {
            assert nextEntry != null;

            final long partitionOffset = nextEntry.offset$();
            final long timestamp = nextEntry.timestamp();
            final long filters = cursor.filters;
            final long ownerId = nextEntry.ownerId();
            final int entryFlags = nextEntry.flags();
            final KafkaTimestampType timestampType = (entryFlags & CACHE_ENTRY_FLAGS_AUTHORITATIVE) != 0
                    ? KafkaTimestampType.AUTHORITATIVE
                    : KafkaTimestampType.ADVISORY;
            final KafkaKeyFW key = nextEntry.paddedKey().key();
            final ArrayFW<KafkaHeaderFW> headers = nextEntry.headers();
            final ArrayFW<KafkaHeaderFW> trailers = nextEntry.trailers();
            final long ancestor = nextEntry.ancestor();
            OctetsFW value = nextEntry.paddedValue().value();
            if (!valueDecoder.identity() && value != null)
            {
                if (messageOffset == 0)
                {
                    valueEnvelope.wrap(headers, trailers);
                    decodeValue(traceId, value);
                }
                value = decodedValueRO.wrap(transformBuffer, 0, decodedLength);
            }
            final int remaining = value != null ? value.sizeof() - messageOffset : 0;
            assert remaining >= 0;
            final int lengthMin = Math.min(remaining, 1024);
            final int replyBudget = Math.max(replyMax - (int)(replySeq - replyAck), 0);
            final int reservedMax = Math.max(Math.min(remaining + replyPad, replyBudget), replyMin);
            final int reservedMin = Math.max(Math.min(lengthMin + replyPad, reservedMax), replyMin);
            final long stableOffset = group.stableOffset;
            final long latestOffset = group.latestOffset;

            assert partitionOffset >= cursor.offset : String.format("%d >= %d", partitionOffset, cursor.offset);

            flush:
            if (replyBudget >= reservedMin &&
                (reservedMin > replyPad || reservedMin == replyPad && remaining == 0))
            {
                int reserved = reservedMax;
                boolean claimed = false;
                if (replyDebIndex != NO_DEBITOR_INDEX)
                {
                    final int lengthMax = Math.min(reservedMax - replyPad, remaining);
                    final int deferredMax = remaining - lengthMax;
                    reserved = replyDeb.claim(traceId, replyDebIndex, replyId, reservedMin, reservedMax, deferredMax);
                    claimed = reserved > 0;
                }

                if (reserved < replyPad || reserved == replyPad && value != null && remaining > 0)
                {
                    assert !claimed : String.format("reserved=%d replyBudget=%d replyPadg=%d messageOffset=%d " +
                                                    "reservedMin=%d reservedMax=%d %s",
                        reserved, replyBudget, replyPad, messageOffset, reservedMin, reservedMax, value);
                    break flush;
                }

                final int length = Math.min(reserved - replyPad, remaining);
                assert length >= 0 : String.format("%d >= 0", length);

                final int deferred = remaining - length;
                assert deferred >= 0 : String.format("%d >= 0", deferred);

                int flags = NONE;
                if (messageOffset == 0)
                {
                    flags = init(flags);
                }
                if (length == remaining)
                {
                    flags = fin(flags);
                }
                if ((entryFlags & CACHE_ENTRY_FLAGS_ABORTED) != 0)
                {
                    flags = skip(flags);
                }

                OctetsFW fragment = value;
                if ((flags & ~SKIP) != COMPLETE)
                {
                    final int fragmentOffset = value.offset() + messageOffset;
                    final int fragmentLimit = fragmentOffset + length;
                    fragment = valueFragmentRO.wrap(value.buffer(), fragmentOffset, fragmentLimit);
                }

                final int partitionId = group.partition.id();
                switch (flags & ~SKIP)
                {
                case COMPLETE:
                    doClientReplyDataFull(traceId, timestamp, timestampType, ownerId, filters, key, headers, trailers,
                        ancestor, fragment, reserved, flags, partitionId, partitionOffset, stableOffset, latestOffset);
                    break;
                case INIT:
                    doClientReplyDataInit(traceId, headers, trailers, deferred, timestamp, timestampType, ownerId, filters,
                        key, deltaType, ancestor, fragment, reserved, length, flags, partitionId, partitionOffset, stableOffset,
                        latestOffset);
                    break;
                case NONE:
                    doClientReplyDataNone(traceId, fragment, reserved, length, flags);
                    break;
                case FIN:
                    doClientReplyDataFin(traceId, headers, trailers, deltaType, ancestor, fragment,
                        reserved, length, flags, partitionId, partitionOffset, stableOffset, latestOffset);
                    break;
                }

                if (!hasFin(flags))
                {
                    this.messageOffset += length;
                }
                else
                {
                    this.messageOffset = 0;

                    if (nextCursor != null)
                    {
                        cursor = nextCursor;
                        nextCursor = null;
                    }
                    cursor.advance(partitionOffset + 1);
                }
            }
        }

        // resolves this consumer's own view of a cached value -- decrypted or redacted per this stream's
        // live authorization -- from the cache's protected representation, once per message rather than
        // once per fragment. A rejected value decodes to empty rather than falling back to the protected
        // bytes, so a decode failure never leaks the still-protected form to this consumer.
        private void decodeValue(
            long traceId,
            OctetsFW value)
        {
            decodedLength = 0;

            final int decoded = valueDecoder.transform(traceId, routedId, authorization,
                value.buffer(), value.offset(), value.limit(), this::onDecodedValueFragment);

            if (decoded < 0)
            {
                decodedLength = 0;
            }
        }

        private void onDecodedValueFragment(
            DirectBufferEx buffer,
            int index,
            int length)
        {
            transformBuffer.putBytes(decodedLength, buffer, index, length);
            decodedLength += length;
        }

        private void doClientReplyDataFull(
            long traceId,
            long timestamp,
            KafkaTimestampType timestampType,
            long producerId,
            long filters,
            KafkaKeyFW key,
            ArrayFW<KafkaHeaderFW> headers,
            ArrayFW<KafkaHeaderFW> trailers,
            long ancestorOffset,
            OctetsFW value,
            int reserved,
            int flags,
            int partitionId,
            long partitionOffset,
            long stableOffset,
            long latestOffset)
        {
            dataTimestamp = timestamp;
            dataTimestampType = timestampType;
            dataProducerId = producerId;
            dataFilters = filters;
            dataKey = key;
            dataHeaders = headers;
            dataTrailers = trailers;
            dataAncestorOffset = ancestorOffset;
            dataPartitionId = partitionId;
            dataPartitionOffset = partitionOffset;
            dataStableOffset = stableOffset;
            dataLatestOffset = latestOffset;

            doData(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, flags, replyBud, reserved, value, dataExtension);

            replySeq += reserved;

            assert replyAck <= replySeq;
        }

        private int writeDataExtension(
            MutableDirectBufferEx buffer,
            int offset,
            int limit)
        {
            return kafkaDataExRW.wrap(buffer, offset, limit)
                .typeId(kafkaTypeId)
                .fetch(dataFetchWriter)
                .build()
                .sizeof();
        }

        private void writeDataFetch(
            KafkaFetchDataExFW.Builder fetch)
        {
            fetch.timestamp(dataTimestamp)
                .producerId(dataProducerId)
                .filters(dataFilters)
                .timestampType(dataTimestampTypeWriter)
                .partition(dataPartitionWriter)
                .key(dataKey)
                .delta(dataDeltaWriter)
                .headers(dataHeadersWriter);
        }

        private void writeDataTimestampType(
            KafkaTimestampTypeFW.Builder timestampType)
        {
            timestampType.set(dataTimestampType);
        }

        private void writeDataPartition(
            KafkaOffsetFW.Builder partition)
        {
            partition.partitionId(dataPartitionId)
                .partitionOffset(dataPartitionOffset)
                .stableOffset(dataStableOffset)
                .latestOffset(dataLatestOffset);
        }

        private void writeDataDeltaType(
            KafkaDeltaTypeFW.Builder type)
        {
            type.set(deltaType);
        }

        private void writeDataDelta(
            KafkaDeltaFW.Builder delta)
        {
            delta.type(dataDeltaTypeWriter)
                .ancestorOffset(dataAncestorOffset);
        }

        private void writeDataHeaders(
            Array32FW.Builder<KafkaHeaderFW.Builder, KafkaHeaderFW> headers)
        {
            dataHeadersBuilder = headers;
            dataHeaders.forEach(dataHeaderCopier);
            dataTrailers.forEach(dataHeaderCopier);
        }

        private void copyDataHeader(
            KafkaHeaderFW header)
        {
            dataHeader = header;
            dataHeadersBuilder.item(dataHeaderWriter);
        }

        private void writeDataHeader(
            KafkaHeaderFW.Builder header)
        {
            header.set(dataHeader);
        }

        private void doClientReplyDataInit(
            long traceId,
            ArrayFW<KafkaHeaderFW> headers,
            ArrayFW<KafkaHeaderFW> trailers,
            int deferred,
            long timestamp,
            KafkaTimestampType timestampType,
            long producerId,
            long filters,
            KafkaKeyFW key,
            KafkaDeltaType deltaType,
            long ancestorOffset,
            OctetsFW fragment,
            int reserved,
            int length,
            int flags,
            int partitionId,
            long partitionOffset,
            long stableOffset,
            long latestOffset)
        {
            doData(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, flags, replyBud, reserved, fragment,
                ex -> ex.set((b, o, l) -> kafkaDataExRW.wrap(b, o, l)
                        .typeId(kafkaTypeId)
                        .fetch(f -> f.deferred(deferred)
                                     .timestamp(timestamp)
                                     .producerId(producerId)
                                     .filters(filters)
                                     .timestampType(t -> t.set(timestampType))
                                     .partition(p -> p.partitionId(partitionId)
                                                      .partitionOffset(partitionOffset)
                                                      .stableOffset(stableOffset)
                                                      .latestOffset(latestOffset))
                                     .key(k -> k.length(key.length())
                                                .value(key.value()))
                                     .delta(d -> d.type(t -> t.set(deltaType))
                                                  .ancestorOffset(ancestorOffset))
                                     .headers(hs ->
                                     {
                                         headers.forEach(h -> hs.item(i -> i.set(h)));
                                         trailers.forEach(t -> hs.item(i -> i.set(t)));
                                     }))
                        .build()
                        .sizeof()));

            replySeq += reserved;

            assert replyAck <= replySeq;
        }

        private void doClientReplyDataNone(
            long traceId,
            OctetsFW fragment,
            int reserved,
            int length,
            int flags)
        {
            doData(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, flags, replyBud, reserved, fragment, EMPTY_EXTENSION);

            replySeq += reserved;

            assert replyAck <= replySeq;
        }

        private void doClientReplyDataFin(
            long traceId,
            ArrayFW<KafkaHeaderFW> headers,
            ArrayFW<KafkaHeaderFW> trailers,
            KafkaDeltaType deltaType,
            long ancestorOffset,
            OctetsFW fragment,
            int reserved,
            int length,
            int flags,
            int partitionId,
            long partitionOffset,
            long stableOffset,
            long latestOffset)
        {
            doData(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, flags, replyBud, reserved, fragment,
                ex -> ex.set((b, o, l) -> kafkaDataExRW.wrap(b, o, l)
                        .typeId(kafkaTypeId)
                        .fetch(f -> f.partition(p -> p.partitionId(partitionId)
                                                      .partitionOffset(partitionOffset)
                                                      .stableOffset(stableOffset)
                                                      .latestOffset(latestOffset))
                                     .delta(d -> d.type(t -> t.set(deltaType))
                                                  .ancestorOffset(ancestorOffset))
                                     .headers(hs ->
                                     {
                                         headers.forEach(h -> hs.item(i -> i.set(h)));
                                         trailers.forEach(t -> hs.item(i -> i.set(t)));
                                     }))
                        .build()
                        .sizeof()));

            replySeq += reserved;

            assert replyAck <= replySeq;
        }

        private void doClientReplyFlush(
            long traceId,
            KafkaCacheEntryFW nextEntry)
        {
            assert (nextEntry.flags() & CACHE_ENTRY_FLAGS_CONTROL) != 0;
            final int reserved = 0;
            final int partitionId = group.partition.id();
            final long partitionOffset = nextEntry.offset$();
            final KafkaTransactionResult result = (nextEntry.flags() & CACHE_ENTRY_FLAGS_ABORTED) == 0
                    ? KafkaTransactionResult.COMMIT
                    : KafkaTransactionResult.ABORT;
            final long abortedId = nextEntry.ownerId();
            final long timestamp = nextEntry.timestamp();
            final long stableOffset = group.stableOffset;
            final long latestOffset = group.latestOffset;

            assert partitionOffset >= cursor.offset : String.format("%d >= %d", partitionOffset, cursor.offset);

            doFlush(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, replyBud, reserved, ex -> ex
                        .set((b, o, l) -> kafkaFlushExRW.wrap(b, o, l)
                        .typeId(kafkaTypeId)
                        .fetch(f -> f
                            .partition(p -> p
                                .partitionId(partitionId)
                                .partitionOffset(partitionOffset)
                                .stableOffset(stableOffset)
                                .latestOffset(latestOffset))
                            .transactionsItem(t -> t
                                .result(r -> r.set(result))
                                .producerId(abortedId)
                                .timestamp(timestamp)))
                        .build()
                        .sizeof()));

            replySeq += reserved;

            assert replyAck <= replySeq;

            cursor.advance(partitionOffset + 1);

            flushFramesSent++;
        }

        private void doClientReplyFlush(
            long traceId,
            long partitionOffset)
        {
            final int reserved = 0;
            final int partitionId = group.partition.id();

            //assert partitionOffset >= cursor.offset : String.format("%d >= %d", partitionOffset, cursor.offset);

            doFlush(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, replyBud, reserved, ex -> ex
                            .set((b, o, l) -> kafkaFlushExRW.wrap(b, o, l)
                                    .typeId(kafkaTypeId)
                                    .fetch(f -> f
                                            .partition(p -> p
                                                    .partitionId(partitionId)
                                                    .partitionOffset(partitionOffset)
                                                    .stableOffset(initialGroupStableOffset)
                                                    .latestOffset(initialGroupLatestOffset)))
                                    .build()
                                    .sizeof()));

            replySeq += reserved;

            assert replyAck <= replySeq;

            flushFramesSent++;
        }

        private void doClientReplyEnd(
            long traceId)
        {
            state = StreamState.closeReply(state);
            doEnd(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, EMPTY_EXTENSION);
            cleanupDebitorIfNecessary();
            cursor.close();
        }

        private void doClientReplyAbort(
            long traceId)
        {
            state = StreamState.closeReply(StreamState.abortingReply(state));
            doAbort(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, EMPTY_EXTENSION);
            cleanupDebitorIfNecessary();
            cursor.close();
        }

        private void doClientReplyEndIfNecessary(
            long traceId)
        {
            if (StreamState.replyOpening(state) && !StreamState.replyClosed(state))
            {
                doClientReplyEnd(traceId);
            }

            state = StreamState.closeReply(state);
            cleanupDebitorIfNecessary();
            cursor.close();
        }

        private void doClientReplyAbortIfNecessary(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                doClientReplyAbort(traceId);
            }

            state = StreamState.closeReply(state);
            cleanupDebitorIfNecessary();
            cursor.close();
        }

        private void onClientReplyWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();
            final long budgetId = window.budgetId();
            final int padding = window.padding();
            final int minimum = window.minimum();

            assert replyBud == 0L || replyBud == budgetId :
                String.format("%d == 0 || %d == %d)", replyBud, replyBud, budgetId);

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

            this.replyAck = acknowledge;
            this.replyMax = maximum;
            this.replyPad = padding;
            this.replyMin = minimum;
            this.replyBud = budgetId;

            if (!StreamState.replyOpened(state))
            {
                state = StreamState.openReply(state);

                if (replyBud != NO_BUDGET_ID && replyDebIndex == NO_DEBITOR_INDEX)
                {
                    replyDeb = supplyDebitor.apply(replyBud);
                    replyDebIndex = replyDeb.acquire(replyBud, replyId, this::doClientReplyDataIfNecessary);
                    assert replyDebIndex != NO_DEBITOR_INDEX;
                }
            }

            if (group.isFanoutReplyOpened())
            {
                doClientReplyDataIfNecessary(traceId);
            }
        }

        private void onClientReplyReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();

            state = StreamState.closeReply(state);
            cleanupDebitorIfNecessary();
            cursor.close();

            group.onClientFanoutMemberClosed(traceId, this);

            doClientInitialResetIfNecessary(traceId, EMPTY_OCTETS);
        }

        private void cleanupDebitorIfNecessary()
        {
            if (replyDeb != null && replyDebIndex != NO_DEBITOR_INDEX)
            {
                replyDeb.release(replyBud, replyId);
                replyDebIndex = NO_DEBITOR_INDEX;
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
            doClientInitialResetIfNecessary(traceId, extension);
            doClientReplyAbortIfNecessary(traceId);
        }
    }
}
