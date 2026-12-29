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
package io.aklivity.zilla.runtime.binding.a2a.kafka.internal.stream;

import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.KafkaCapabilities.FETCH_ONLY;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aDataExFW.KIND_ARTIFACT_UPDATE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aDataExFW.KIND_MESSAGE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aDataExFW.KIND_STATUS_UPDATE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aDataExFW.KIND_TASK;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.concurrent.Signaler.NO_CANCEL_ID;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.INIT;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasFin;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasInit;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.LongSupplier;
import java.util.function.LongUnaryOperator;

import org.agrona.collections.Int2ObjectHashMap;
import org.agrona.collections.Long2LongHashMap;

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaCorrelationConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.A2aKafkaConfiguration;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.config.A2aKafkaBindingConfig;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.config.A2aKafkaModel;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.credentials.A2aKafkaCredentialsProtectionFactory;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.event.A2aKafkaEventContext;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aDataExFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aResetExFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.ExtensionFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.KafkaBeginExFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.KafkaFlushExFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.KafkaMergedBeginExFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.WindowFW;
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
import io.aklivity.zilla.runtime.engine.guard.GuardHandler.LongCompletionCallback;
import io.aklivity.zilla.runtime.engine.model.ModelStatus;

public final class A2aKafkaNotificationsFactory
{
    private static final String A2A_TYPE_NAME = "a2a";
    private static final String KAFKA_TYPE_NAME = "kafka";

    private static final int SIGNAL_INITIATE_KAFKA_STREAM = 1;
    private static final int SIGNAL_RECONNECT_KAFKA_STREAM = 2;
    private static final int SIGNAL_RETRY_DELIVERY = 3;
    private static final int RECONNECT_BACKOFF_MILLIS = 50;
    private static final int RECONNECT_ATTEMPT_MAX = 16;
    private static final int ERROR_NOT_FOUND = -32001;

    private final OctetsFW emptyRO = new OctetsFW().wrap(new UnsafeBufferEx(0L, 0), 0, 0);

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final WindowFW windowRO = new WindowFW();
    private final ResetFW resetRO = new ResetFW();
    private final ExtensionFW extensionRO = new ExtensionFW();
    private final A2aResetExFW a2aResetExRO = new A2aResetExFW();

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final A2aBeginExFW.Builder a2aBeginExRW = new A2aBeginExFW.Builder();
    private final A2aDataExFW.Builder a2aDataExRW = new A2aDataExFW.Builder();
    private final KafkaBeginExFW.Builder kafkaBeginExRW = new KafkaBeginExFW.Builder();
    private final KafkaFlushExFW.Builder kafkaFlushExRW = new KafkaFlushExFW.Builder();

    private final Long2LongHashMap reconnects;
    private final List<NotificationsConsumer> consumers;
    private final BufferPool decodePool;
    private final BufferPool encodePool;
    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx extBuffer;
    private final MutableDirectBufferEx transformBuffer;
    private final BindingHandler streamFactory;
    private final LongUnaryOperator supplyInitialId;
    private final LongUnaryOperator supplyReplyId;
    private final LongSupplier supplyTraceId;
    private final EngineContext context;
    private final A2aKafkaCredentialsProtectionFactory protection;
    private final Signaler signaler;
    private final A2aKafkaEventContext eventContext;
    private final Clock clock;
    private final String groupIdFormat;
    private final int reconnectDelay;
    private final int deliveryRetries;
    private final Duration deliveryBackoff;
    private final int a2aTypeId;
    private final int kafkaTypeId;

    public A2aKafkaNotificationsFactory(
        A2aKafkaConfiguration config,
        EngineContext context)
    {
        this.decodePool = context.bufferPool();
        this.encodePool = context.bufferPool().duplicate();
        this.writeBuffer = context.writeBuffer();
        this.extBuffer = context.writeBuffer("extension");
        this.transformBuffer = context.writeBuffer("transform");
        this.streamFactory = context.streamFactory();
        this.supplyInitialId = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.supplyTraceId = context::supplyTraceId;
        this.signaler = context.signaler();
        this.eventContext = new A2aKafkaEventContext(context);
        this.clock = context.clock();
        this.context = context;
        this.protection = new A2aKafkaCredentialsProtectionFactory();
        this.reconnects = new Long2LongHashMap(NO_CANCEL_ID);
        this.consumers = new ArrayList<>();
        this.a2aTypeId = context.supplyTypeId(A2A_TYPE_NAME);
        this.kafkaTypeId = context.supplyTypeId(KAFKA_TYPE_NAME);
        this.groupIdFormat = config.groupIdFormat();
        this.reconnectDelay = config.streamReconnectDelay();
        this.deliveryRetries = config.pushDeliveryRetries();
        this.deliveryBackoff = config.pushDeliveryBackoff();
    }

    public void attach(
        BindingConfig binding)
    {
        final A2aKafkaBindingConfig newBinding = new A2aKafkaBindingConfig(binding, context, protection);

        if (newBinding.pushed() && !newBinding.routes.isEmpty())
        {
            final String groupId = String.format(groupIdFormat, context.supplyNamespace(binding.id), binding.name);

            consumers.add(new NotificationsConsumer(newBinding, groupId));

            reconnects.put(binding.id, signaler.signalAt(
                clock.millis(),
                SIGNAL_INITIATE_KAFKA_STREAM,
                signalId -> onKafkaStreamInitializationSignal(binding.id, signalId)));
        }
    }

    public void detach(
        long bindingId)
    {
        final long reconnectAt = reconnects.remove(bindingId);
        if (reconnectAt != NO_CANCEL_ID)
        {
            signaler.cancel(reconnectAt);
        }

        final long traceId = supplyTraceId.getAsLong();
        consumers.stream()
            .filter(c -> c.originId == bindingId)
            .forEach(c -> c.close(traceId));
        consumers.removeIf(c -> c.originId == bindingId);
    }

    private void onKafkaStreamInitializationSignal(
        long bindingId,
        int signalId)
    {
        assert signalId == SIGNAL_INITIATE_KAFKA_STREAM;

        reconnects.remove(bindingId);

        final long traceId = supplyTraceId.getAsLong();

        consumers.stream()
            .filter(c -> c.originId == bindingId)
            .forEach(c -> c.initiate(traceId));
    }

    private enum Outcome
    {
        DELIVERED,
        NO_REGISTRATION,
        REPLY_TO_UNRESOLVED,
        SESSION_NOT_DERIVABLE,
        DELIVERY_FAILED
    }

    private final class PushNotification
    {
        private final A2aKafkaNotificationHeaders headers;

        private int length;
        private boolean complete;
        private boolean oversized;

        private PushNotification(
            A2aKafkaCorrelationConfig correlation)
        {
            this.headers = new A2aKafkaNotificationHeaders(correlation);
        }
    }

    private final class NotificationsConsumer
    {
        private final Int2ObjectHashMap<PartitionDelivery> partitions;
        private final Deque<PushNotification> free;
        private final A2aKafkaCorrelationConfig correlation;
        private final A2aKafkaBindingConfig binding;
        private final String topic;
        private final String groupId;
        private final long originId;
        private final long routedId;

        private long initialId;
        private long replyId;

        private MessageConsumer kafka;
        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private long reconnectAt = NO_CANCEL_ID;
        private int reconnectAttempt;

        private PartitionDelivery receivingPartition;
        private PushNotification receiving;
        private int stagedBytes;
        private long authorizeSeq;

        private NotificationsConsumer(
            A2aKafkaBindingConfig binding,
            String groupId)
        {
            this.binding = binding;
            this.correlation = binding.options.correlation;
            this.originId = binding.id;
            this.routedId = binding.routes.get(0).id;
            this.topic = binding.options.topics.notifications.name;
            this.groupId = groupId;
            this.partitions = new Int2ObjectHashMap<>();
            this.free = new ArrayDeque<>();
        }

        private void initiate(
            long traceId)
        {
            initialId = supplyInitialId.applyAsLong(routedId);
            replyId = supplyReplyId.applyAsLong(initialId);

            doKafkaBegin(traceId, 0L, 0L);
        }

        private void doKafkaBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            if (!StreamState.initialOpening(state))
            {
                state = StreamState.openingInitial(state);

                final KafkaBeginExFW beginEx = kafkaBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(kafkaTypeId)
                    .merged(this::mergedBegin)
                    .build();

                kafka = newStream(this::onKafkaMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                    initialMax, traceId, authorization, affinity, beginEx);
            }
        }

        private void mergedBegin(
            KafkaMergedBeginExFW.Builder merged)
        {
            merged
                .capabilities(c -> c.set(FETCH_ONLY))
                .topic(topic)
                .groupId(groupId)
                .partitionsItem(p -> p.partitionId(-1).partitionOffset(-2L));
        }

        private void doKafkaAbort(
            long traceId,
            long authorization)
        {
            if (kafka != null && !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(StreamState.abortingInitial(state));

                doAbort(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization);
            }
        }

        private void doKafkaReset(
            long traceId,
            long authorization)
        {
            if (kafka != null && !StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doReset(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, emptyRO);
            }
        }

        private void doKafkaWindow(
            long traceId,
            long authorization)
        {
            if (kafka != null && !StreamState.replyClosed(state))
            {
                state = StreamState.openReply(state);

                doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, 0L, 0);
            }
        }

        private void flushKafkaWindow(
            long traceId,
            long authorization)
        {
            final long newReplyAck = Math.max(replyAck, replySeq - stagedBytes);

            if (newReplyAck > replyAck)
            {
                replyAck = newReplyAck;
                doKafkaWindow(traceId, authorization);
            }
        }

        private void doKafkaCommitOffset(
            long traceId,
            long authorization,
            int partitionId,
            long partitionOffset)
        {
            final long nextPartitionOffset = partitionOffset + 1L;

            final KafkaFlushExFW commitEx = kafkaFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m -> m.consumer(c -> c
                    .progress(p -> p
                        .partitionId(partitionId)
                        .partitionOffset(nextPartitionOffset))))
                .build();

            doFlush(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, 0L, 0, commitEx);
        }

        private void close(
            long traceId)
        {
            cancelReconnect();
            cleanup(traceId, 0L);
        }

        private void reconnect(
            long traceId,
            long authorization)
        {
            cleanup(traceId, authorization);

            if (reconnectDelay != 0)
            {
                cancelReconnect();

                final long backoff = (long) RECONNECT_BACKOFF_MILLIS << Math.min(reconnectAttempt++, RECONNECT_ATTEMPT_MAX);

                reconnectAt = signaler.signalAt(
                    clock.millis() + Math.min(backoff, SECONDS.toMillis(reconnectDelay)),
                    SIGNAL_RECONNECT_KAFKA_STREAM,
                    this::onKafkaStreamReconnectSignal);
            }
        }

        private void cancelReconnect()
        {
            if (reconnectAt != NO_CANCEL_ID)
            {
                signaler.cancel(reconnectAt);
                reconnectAt = NO_CANCEL_ID;
            }
        }

        private void onKafkaStreamReconnectSignal(
            int signalId)
        {
            assert signalId == SIGNAL_RECONNECT_KAFKA_STREAM;

            reconnectAt = NO_CANCEL_ID;

            state = 0;
            initialSeq = 0;
            initialAck = 0;
            initialMax = 0;
            replySeq = 0;
            replyAck = 0;
            replyMax = 0;

            initiate(supplyTraceId.getAsLong());
        }

        private void cleanup(
            long traceId,
            long authorization)
        {
            for (PartitionDelivery partition : partitions.values())
            {
                free.addAll(partition.notifications);
                partition.release(traceId);
            }

            partitions.clear();
            receivingPartition = null;
            receiving = null;
            stagedBytes = 0;

            doKafkaAbort(traceId, authorization);
            doKafkaReset(traceId, authorization);
        }

        private PartitionDelivery partition(
            int partitionId)
        {
            PartitionDelivery partition = partitions.get(partitionId);

            if (partition == null)
            {
                partition = new PartitionDelivery(partitionId);
                partitions.put(partitionId, partition);
            }

            return partition;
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
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onKafkaWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onKafkaReset(reset);
                break;
            default:
                break;
            }
        }

        private void onKafkaBegin(
            BeginFW begin)
        {
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge >= replyAck;

            replySeq = sequence;
            replyAck = acknowledge;
            replyMax = decodePool.slotCapacity();
            state = StreamState.openingReply(state);

            assert replyAck <= replySeq;

            reconnectAttempt = 0;

            doKafkaWindow(traceId, authorization);
        }

        private void onKafkaData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final int reserved = data.reserved();
            final int flags = data.flags();
            final OctetsFW payload = data.payload();
            final OctetsFW extension = data.extension();

            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;
            assert replySeq <= replyAck + replyMax;

            if (!StreamState.replyClosed(state))
            {
                final int size = payload != null ? payload.sizeof() : 0;

                if (hasInit(flags))
                {
                    final PushNotification notification = free.isEmpty() ? new PushNotification(correlation) : free.removeFirst();
                    notification.length = 0;
                    notification.complete = false;
                    notification.oversized = false;
                    notification.headers.visit(extension);
                    receiving = notification;
                    receivingPartition = partition(notification.headers.partitionId);
                    receivingPartition.notifications.addLast(notification);
                }

                boolean staged = true;

                if (receiving != null)
                {
                    if (size > 0)
                    {
                        staged = receivingPartition.append(receiving, payload, size, hasFin(flags));
                    }

                    if (staged && hasFin(flags))
                    {
                        receiving.complete = true;
                    }
                }

                if (staged)
                {
                    final PartitionDelivery partition = receivingPartition;

                    if (hasFin(flags))
                    {
                        receiving = null;
                        receivingPartition = null;
                    }

                    flushKafkaWindow(traceId, authorization);

                    if (partition != null)
                    {
                        partition.startNext(traceId);
                    }
                }
                else
                {
                    reconnect(traceId, authorization);
                }
            }
        }

        private void onKafkaEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            state = StreamState.closeReply(state);

            reconnect(traceId, end.authorization());
        }

        private void onKafkaAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            state = StreamState.closeReply(state);

            reconnect(traceId, abort.authorization());
        }

        private void onKafkaWindow(
            WindowFW window)
        {
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();

            initialAck = acknowledge;
            initialMax = maximum;
            state = StreamState.openInitial(state);
        }

        private void onKafkaReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();

            state = StreamState.closeInitial(state);

            reconnect(traceId, reset.authorization());
        }

        private final class PartitionDelivery
        {
            private final int partitionId;
            private final Deque<PushNotification> notifications;
            private final A2aKafkaModel model;
            private final LongCompletionCallback authorized;
            private final IntConsumer retrySignal;

            private int decodeSlot = NO_SLOT;
            private int decodeSlotOffset;

            private PushNotification current;
            private long currentTarget;
            private long currentSession;
            private int currentAttempt;
            private long authorizeId;
            private int encodeSlot = NO_SLOT;
            private int encodeLength;

            private MessageConsumer push;
            private int pushState;
            private long pushInitialId;
            private long pushReplyId;
            private long pushInitialSeq;
            private long pushInitialAck;
            private int pushInitialMax;
            private int pushInitialPad;
            private int pushSent;
            private int pushFrames;
            private long retryAt = NO_CANCEL_ID;

            private PartitionDelivery(
                int partitionId)
            {
                this.partitionId = partitionId;
                this.notifications = new ArrayDeque<>();
                this.model = A2aKafkaModel.reader(binding.notificationsModel, transformBuffer, this::onModelResumed);
                this.retrySignal = this::onRetrySignal;
                this.authorized = new LongCompletionCallback()
                {
                    @Override
                    public void completed(
                        long contextId,
                        long sessionId)
                    {
                        onAuthorized(contextId, sessionId);
                    }

                    @Override
                    public void failed(
                        long contextId,
                        Throwable ex)
                    {
                        onAuthorized(contextId, GuardHandler.NOT_AUTHORIZED);
                    }
                };
            }

            private void discard(
                PushNotification notification)
            {
                decodeSlotOffset -= notification.length;
                stagedBytes -= notification.length;
                notification.length = 0;
                notification.oversized = true;
            }

            private boolean append(
                PushNotification notification,
                OctetsFW payload,
                int size,
                boolean last)
            {
                boolean appended = true;

                if (!notification.oversized)
                {
                    if (decodeSlot == NO_SLOT)
                    {
                        decodeSlot = decodePool.acquire(replyId);
                    }

                    if (decodeSlot == NO_SLOT)
                    {
                        appended = false;
                    }
                    else if (decodeSlotOffset + size <= decodePool.slotCapacity())
                    {
                        decodePool.buffer(decodeSlot).putBytes(decodeSlotOffset, payload.buffer(), payload.offset(), size);
                        decodeSlotOffset += size;
                        stagedBytes += size;
                        notification.length += size;

                        if (!last && decodeSlotOffset == decodePool.slotCapacity())
                        {
                            discard(notification);
                        }
                    }
                    else
                    {
                        discard(notification);
                    }
                }

                return appended;
            }

            private void startNext(
                long traceId)
            {
                final PushNotification head = notifications.peekFirst();

                if (current == null && head != null && head.complete)
                {
                    current = head;
                    currentAttempt = 0;
                    currentSession = GuardHandler.NOT_AUTHORIZED;
                    resolveCurrent(traceId);
                }
            }

            private void resolveCurrent(
                long traceId)
            {
                final A2aKafkaNotificationHeaders headers = current.headers;

                currentTarget = headers.pushReplyTo != null ? binding.resolveId.applyAsLong(headers.pushReplyTo) : 0L;

                if (current.oversized)
                {
                    completeCurrent(traceId, Outcome.DELIVERY_FAILED);
                }
                else if (currentTarget == 0L || headers.pushCorrelationId == null || headers.key == null)
                {
                    completeCurrent(traceId, Outcome.REPLY_TO_UNRESOLVED);
                }
                else if (binding.notificationsGuard == null)
                {
                    authorizeId = 0L;
                    transformCurrent(traceId);
                }
                else
                {
                    authorizeId = ++authorizeSeq;

                    if (!binding.authorize(traceId, authorizeId, headers.credentials, authorized))
                    {
                        authorizeId = 0L;
                        completeCurrent(traceId, Outcome.SESSION_NOT_DERIVABLE);
                    }
                }
            }

            private void onAuthorized(
                long contextId,
                long sessionId)
            {
                final long traceId = supplyTraceId.getAsLong();

                if (current == null || contextId != authorizeId)
                {
                    if ((sessionId & GuardHandler.MASK_AUTHORIZED) != 0L)
                    {
                        binding.notificationsGuard.deauthorize(sessionId);
                    }
                }
                else
                {
                    authorizeId = 0L;

                    if ((sessionId & GuardHandler.MASK_AUTHORIZED) == 0L)
                    {
                        completeCurrent(traceId, Outcome.SESSION_NOT_DERIVABLE);
                    }
                    else
                    {
                        currentSession = sessionId;
                        transformCurrent(traceId);
                    }
                }
            }

            private void transformCurrent(
                long traceId)
            {
                cleanupEncodeSlot();
                encodeSlot = encodePool.acquire(replyId);

                if (encodeSlot == NO_SLOT)
                {
                    completeCurrent(traceId, Outcome.DELIVERY_FAILED);
                }
                else if (model.identity())
                {
                    if (current.length > 0)
                    {
                        encodePool.buffer(encodeSlot).putBytes(0, decodePool.buffer(decodeSlot), 0, current.length);
                    }
                    encodeLength = current.length;
                    deliverCurrent(traceId);
                }
                else
                {
                    final A2aKafkaModel.Result result = model.transform(traceId, binding.id, currentSession, INIT | FIN,
                        current.length > 0 ? decodePool.buffer(decodeSlot) : emptyRO.buffer(), 0, current.length,
                        this::onModelOutput);

                    onModelResult(traceId, result.status());
                }
            }

            private void onModelOutput(
                DirectBufferEx buffer,
                int index,
                int length)
            {
                encodePool.buffer(encodeSlot).putBytes(encodeLength, buffer, index, length);
                encodeLength += length;
            }

            private void onModelResumed()
            {
                if (current != null && encodeSlot != NO_SLOT)
                {
                    final long traceId = supplyTraceId.getAsLong();
                    final A2aKafkaModel.Result result = model.resume(traceId, binding.id, currentSession, this::onModelOutput);

                    onModelResult(traceId, result.status());
                }
            }

            private void onModelResult(
                long traceId,
                ModelStatus status)
            {
                switch (status)
                {
                case COMPLETE:
                    deliverCurrent(traceId);
                    break;
                case SUSPENDED:
                    break;
                default:
                    completeCurrent(traceId, Outcome.DELIVERY_FAILED);
                    break;
                }
            }

            private void deliverCurrent(
                long traceId)
            {
                pushState = 0;
                pushInitialSeq = 0;
                pushInitialAck = 0;
                pushInitialMax = 0;
                pushInitialPad = 0;
                pushSent = 0;
                pushFrames = 0;
                pushInitialId = supplyInitialId.applyAsLong(currentTarget);
                pushReplyId = supplyReplyId.applyAsLong(pushInitialId);

                final A2aKafkaNotificationHeaders headers = current.headers;
                final A2aBeginExFW beginEx = a2aBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(a2aTypeId)
                    .pushNotification(p -> p
                        .agent(headers.agent)
                        .taskId(headers.key)
                        .correlationId(headers.pushCorrelationId))
                    .build();

                pushState = StreamState.openingInitial(pushState);

                push = newStream(this::onPushMessage, originId, currentTarget, pushInitialId, pushInitialSeq, pushInitialAck,
                    pushState, pushInitialMax, traceId, currentSession, 0L, beginEx);
            }

            private void flushPush(
                long traceId)
            {
                final int remaining = encodeLength - pushSent;
                final int credit = pushInitialMax - (int) (pushInitialSeq - pushInitialAck) - pushInitialPad;

                if (push != null && StreamState.initialOpened(pushState) && !StreamState.initialClosed(pushState) &&
                    (pushFrames == 0 || remaining > 0) && (remaining == 0 || credit > 0))
                {
                    final int length = Math.min(remaining, Math.max(credit, 0));
                    final int flags = (pushFrames == 0 ? INIT : 0) | (length == remaining ? FIN : 0);
                    final Flyweight dataEx = pushFrames == 0 ? a2aDataEx(current.headers.payload, remaining - length) : emptyRO;
                    final DirectBufferEx buffer = length > 0 ? encodePool.buffer(encodeSlot) : emptyRO.buffer();

                    doData(push, originId, currentTarget, pushInitialId, pushInitialSeq, pushInitialAck, pushState,
                        pushInitialMax, traceId, currentSession, flags, 0L, length + pushInitialPad, buffer, pushSent, length,
                        dataEx);

                    pushInitialSeq += length + pushInitialPad;
                    pushSent += length;
                    pushFrames++;
                }
            }

            private void onPushMessage(
                int msgTypeId,
                DirectBufferEx buffer,
                int index,
                int length)
            {
                switch (msgTypeId)
                {
                case BeginFW.TYPE_ID:
                    final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                    onPushBegin(begin);
                    break;
                case EndFW.TYPE_ID:
                    final EndFW end = endRO.wrap(buffer, index, index + length);
                    onPushEnd(end);
                    break;
                case AbortFW.TYPE_ID:
                    final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                    onPushAbort(abort);
                    break;
                case WindowFW.TYPE_ID:
                    final WindowFW window = windowRO.wrap(buffer, index, index + length);
                    onPushWindow(window);
                    break;
                case ResetFW.TYPE_ID:
                    final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                    onPushReset(reset);
                    break;
                default:
                    break;
                }
            }

            private void onPushBegin(
                BeginFW begin)
            {
                if (push != null && begin.streamId() == pushReplyId)
                {
                    pushState = StreamState.openingReply(pushState);

                    doPushWindow(begin.traceId(), begin.authorization());
                }
            }

            private void doPushWindow(
                long traceId,
                long authorization)
            {
                pushState = StreamState.openReply(pushState);

                doWindow(push, originId, currentTarget, pushReplyId, 0L, 0L, pushState, 0, traceId, authorization, 0L, 0);
            }

            private void onPushWindow(
                WindowFW window)
            {
                if (push != null && window.streamId() == pushInitialId)
                {
                    final long acknowledge = window.acknowledge();
                    final int maximum = window.maximum();
                    final int padding = window.padding();
                    final long traceId = window.traceId();

                    pushInitialAck = acknowledge;
                    pushInitialMax = maximum;
                    pushInitialPad = padding;
                    pushState = StreamState.openInitial(pushState);

                    flushPush(traceId);
                }
            }

            private void onPushEnd(
                EndFW end)
            {
                if (push != null && end.streamId() == pushReplyId)
                {
                    final long traceId = end.traceId();

                    pushState = StreamState.closeReply(pushState);

                    if (!StreamState.initialClosed(pushState))
                    {
                        pushState = StreamState.closeInitial(pushState);
                        doEnd(push, originId, currentTarget, pushInitialId, pushInitialSeq, pushInitialAck, pushState,
                            pushInitialMax, traceId, currentSession);
                    }

                    completeCurrent(traceId, Outcome.DELIVERED);
                }
            }

            private void onPushAbort(
                AbortFW abort)
            {
                if (push != null && abort.streamId() == pushReplyId)
                {
                    final long traceId = abort.traceId();

                    pushState = StreamState.closeReply(pushState);

                    retryCurrent(traceId);
                }
            }

            private void onPushReset(
                ResetFW reset)
            {
                if (push != null && reset.streamId() == pushInitialId)
                {
                    final long traceId = reset.traceId();
                    final OctetsFW extension = reset.extension();

                    final ExtensionFW resetEx = extension.sizeof() > 0 ? extension.get(extensionRO::tryWrap) : null;
                    final A2aResetExFW a2aResetEx = resetEx != null && resetEx.typeId() == a2aTypeId
                        ? extension.get(a2aResetExRO::tryWrap)
                        : null;

                    if (a2aResetEx == null)
                    {
                        completeCurrent(traceId, Outcome.REPLY_TO_UNRESOLVED);
                    }
                    else if (a2aResetEx.kind() == A2aResetExFW.KIND_ERROR && a2aResetEx.error().code() == ERROR_NOT_FOUND)
                    {
                        completeCurrent(traceId, Outcome.NO_REGISTRATION);
                    }
                    else
                    {
                        retryCurrent(traceId);
                    }
                }
            }

            private void retryCurrent(
                long traceId)
            {
                abandonPush(traceId);

                if (current != null)
                {
                    if (currentAttempt < deliveryRetries)
                    {
                        final long delay = deliveryBackoff.toMillis() << currentAttempt++;

                        retryAt = signaler.signalAt(clock.millis() + delay, SIGNAL_RETRY_DELIVERY, retrySignal);
                    }
                    else
                    {
                        completeCurrent(traceId, Outcome.DELIVERY_FAILED);
                    }
                }
            }

            private void onRetrySignal(
                int signalId)
            {
                assert signalId == SIGNAL_RETRY_DELIVERY;

                retryAt = NO_CANCEL_ID;

                if (current != null)
                {
                    deliverCurrent(supplyTraceId.getAsLong());
                }
            }

            private void abandonPush(
                long traceId)
            {
                if (push != null)
                {
                    if (!StreamState.initialClosed(pushState))
                    {
                        pushState = StreamState.closeInitial(StreamState.abortingInitial(pushState));
                        doAbort(push, originId, currentTarget, pushInitialId, pushInitialSeq, pushInitialAck, pushState,
                            pushInitialMax, traceId, currentSession);
                    }

                    if (!StreamState.replyClosed(pushState))
                    {
                        pushState = StreamState.closeReply(pushState);
                        doReset(push, originId, currentTarget, pushReplyId, 0L, 0L, pushState, 0, traceId, currentSession,
                            emptyRO);
                    }

                    push = null;
                }
            }

            private void release(
                long traceId)
            {
                abandonCurrent(traceId);
                cleanupDecodeSlot();
                notifications.clear();
            }

            private void abandonCurrent(
                long traceId)
            {
                if (retryAt != NO_CANCEL_ID)
                {
                    signaler.cancel(retryAt);
                    retryAt = NO_CANCEL_ID;
                }

                abandonPush(traceId);
                releaseCurrent();
            }

            private void releaseCurrent()
            {
                if (current != null)
                {
                    model.reset();

                    if ((currentSession & GuardHandler.MASK_AUTHORIZED) != 0L)
                    {
                        binding.notificationsGuard.deauthorize(currentSession);
                    }

                    authorizeId = 0L;
                    currentSession = GuardHandler.NOT_AUTHORIZED;
                    current = null;
                    cleanupEncodeSlot();
                }
            }

            private void cleanupDecodeSlot()
            {
                if (decodeSlot != NO_SLOT)
                {
                    decodePool.release(decodeSlot);
                    decodeSlot = NO_SLOT;
                    decodeSlotOffset = 0;
                }
            }

            private void cleanupEncodeSlot()
            {
                if (encodeSlot != NO_SLOT)
                {
                    encodePool.release(encodeSlot);
                    encodeSlot = NO_SLOT;
                    encodeLength = 0;
                }
            }

            private void completeCurrent(
                long traceId,
                Outcome outcome)
            {
                final PushNotification notification = current;
                final int attempts = currentAttempt + 1;

                abandonCurrent(traceId);
                reportOutcome(notification, outcome, attempts);

                notifications.removeFirst();
                free.addLast(notification);

                if (decodeSlot != NO_SLOT)
                {
                    final int remaining = decodeSlotOffset - notification.length;
                    final MutableDirectBufferEx buffer = decodePool.buffer(decodeSlot);
                    buffer.putBytes(0, buffer, notification.length, remaining);
                    decodeSlotOffset = remaining;
                    stagedBytes -= notification.length;

                    if (remaining == 0)
                    {
                        cleanupDecodeSlot();
                    }
                }

                doKafkaCommitOffset(traceId, 0L, notification.headers.partitionId, notification.headers.partitionOffset);

                flushKafkaWindow(traceId, 0L);
                startNext(traceId);
            }

            private void reportOutcome(
                PushNotification notification,
                Outcome outcome,
                int attempts)
            {
                switch (outcome)
                {
                case NO_REGISTRATION:
                    eventContext.pushRegistrationUnknown(binding.id, notification.headers.key);
                    break;
                case REPLY_TO_UNRESOLVED:
                    eventContext.pushReplyToUnresolved(binding.id, notification.headers.key, notification.headers.pushReplyTo);
                    break;
                case SESSION_NOT_DERIVABLE:
                    eventContext.pushSessionNotDerivable(binding.id, notification.headers.key);
                    break;
                case DELIVERY_FAILED:
                    eventContext.pushDeliveryFailed(binding.id, notification.headers.key, attempts);
                    break;
                default:
                    break;
                }
            }
        }
    }

    private Flyweight a2aDataEx(
        A2aKafkaFetchHeaderHelper headers,
        int deferred)
    {
        final A2aDataExFW.Builder builder = a2aDataExRW.wrap(extBuffer, 0, extBuffer.capacity())
            .typeId(a2aTypeId);

        Flyweight a2aEx = emptyRO;

        switch (headers.kind)
        {
        case KIND_TASK:
            a2aEx = builder.task(t -> t
                .taskId(headers.taskId)
                .contextId(headers.contextId)
                .state(s -> s.set(headers.taskState()))
                .messageId(headers.messageId)
                .deferred(deferred))
                .build();
            break;
        case KIND_MESSAGE:
            a2aEx = builder.message(m -> m
                .taskId(headers.taskId)
                .contextId(headers.contextId)
                .messageId(headers.messageId)
                .deferred(deferred))
                .build();
            break;
        case KIND_STATUS_UPDATE:
            a2aEx = builder.statusUpdate(u -> u
                .taskId(headers.taskId)
                .contextId(headers.contextId)
                .state(s -> s.set(headers.taskState()))
                .messageId(headers.messageId)
                .deferred(deferred))
                .build();
            break;
        case KIND_ARTIFACT_UPDATE:
            a2aEx = builder.artifactUpdate(u -> u
                .taskId(headers.taskId)
                .contextId(headers.contextId)
                .artifactId(headers.artifactId)
                .append(f -> f.set(headers.append))
                .lastChunk(f -> f.set(headers.lastChunk))
                .deferred(deferred))
                .build();
            break;
        default:
            break;
        }

        return a2aEx;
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

        final MessageConsumer receiver =
            streamFactory.newStream(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof(), sender);

        receiver.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());

        return receiver;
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
        DirectBufferEx buffer,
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
            .flags(flags)
            .budgetId(budgetId)
            .reserved(reserved)
            .payload(buffer, offset, length)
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
}
