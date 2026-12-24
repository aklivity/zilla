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
package io.aklivity.zilla.runtime.binding.kafka.a2a.internal.stream;

import static io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.KafkaCapabilities.FETCH_ONLY;
import static io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.KafkaCapabilities.PRODUCE_ONLY;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.concurrent.Signaler.NO_CANCEL_ID;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.INIT;
import static io.aklivity.zilla.runtime.engine.util.Flags.NONE;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasFin;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasInit;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.SECONDS;
import static java.util.stream.Collectors.toList;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;
import java.util.function.LongUnaryOperator;
import java.util.regex.Pattern;

import org.agrona.collections.Long2LongHashMap;
import org.agrona.collections.Long2ObjectHashMap;

import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aConditionConfig;
import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aCorrelationConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.KafkaA2aConfiguration;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.config.KafkaA2aBindingConfig;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.config.KafkaA2aRouteConfig;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.KafkaAckMode;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.A2aAbortExFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.A2aBeginExFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.A2aDataExFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.A2aErrorResetExFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.A2aPushOfferDataExFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.A2aResetExFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.ExtensionFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.KafkaBeginExFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.KafkaDataExFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.KafkaFlushExFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.KafkaMergedBeginExFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.RedirectFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.WindowFW;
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

public final class KafkaA2aRemoteServerFactory implements BindingHandler
{
    private static final byte[] NO_RESUME = new byte[0];
    private static final String A2A_TYPE_NAME = "a2a";
    private static final String KAFKA_TYPE_NAME = "kafka";
    private static final List<String> UNFILTERED = Collections.singletonList(null);
    private static final String OPERATION_SEND_MESSAGE = "SendMessage";
    private static final String OPERATION_SEND_STREAMING_MESSAGE = "SendStreamingMessage";
    private static final String OPERATION_SUBSCRIBE_TO_TASK = "SubscribeToTask";
    private static final String OPERATION_PUSH_NOTIFICATION = "PushNotification";
    private static final String RESUME_SEPARATOR = "|";
    private static final String HEADER_NAME_ZILLA_STATUS = "zilla:status";
    private static final String HEADER_NAME_ZILLA_PUSH_ID = "zilla:push-id";
    private static final String HEADER_NAME_ZILLA_MESSAGE = "zilla:message";
    private static final String STATUS_OK = "0";
    private static final String OPERATION_GET_TASK = "GetTask";
    private static final String OPERATION_CANCEL_TASK = "CancelTask";
    private static final String OPERATION_LIST_TASKS = "ListTasks";
    private static final String OPERATION_GET_TASK_PUSH_NOTIFICATION_CONFIG = "GetTaskPushNotificationConfig";

    private static final int SIGNAL_INITIATE_KAFKA_STREAM = 1;
    private static final int SIGNAL_RECONNECT_KAFKA_STREAM = 2;
    private static final int SIGNAL_RECONNECT_OFFER_FEED = 3;
    private static final int RECONNECT_BACKOFF_MILLIS = 50;
    private static final int RECONNECT_ATTEMPT_MAX = 16;

    private final OctetsFW emptyRO = new OctetsFW().wrap(new UnsafeBufferEx(0L, 0), 0, 0);

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final WindowFW windowRO = new WindowFW();
    private final RedirectFW redirectRO = new RedirectFW();
    private final ResetFW resetRO = new ResetFW();
    private final ExtensionFW extensionRO = new ExtensionFW();
    private final A2aAbortExFW a2aAbortExRO = new A2aAbortExFW();
    private final A2aBeginExFW a2aBeginExRO = new A2aBeginExFW();
    private final A2aDataExFW a2aDataExRO = new A2aDataExFW();
    private final A2aResetExFW a2aResetExRO = new A2aResetExFW();
    private final KafkaDataExFW kafkaDataExRO = new KafkaDataExFW();

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final A2aBeginExFW.Builder a2aBeginExRW = new A2aBeginExFW.Builder();
    private final KafkaBeginExFW.Builder kafkaBeginExRW = new KafkaBeginExFW.Builder();
    private final KafkaDataExFW.Builder kafkaDataExRW = new KafkaDataExFW.Builder();
    private final KafkaFlushExFW.Builder kafkaFlushExRW = new KafkaFlushExFW.Builder();

    private final KafkaRequestDecoder decodeRecord = this::decodeRecord;
    private final KafkaRequestDecoder decodeRequestBody = this::decodeRequestBody;
    private final KafkaRequestDecoder decodeInvalidRequest = this::decodeInvalidRequest;
    private final KafkaRequestDecoder decodeUnauthorizedRequest = this::decodeUnauthorizedRequest;
    private final KafkaRequestDecoder decodeIgnore = this::decodeIgnore;

    private final A2aReplyDecoder decodeReplyMessage = this::decodeReplyMessage;
    private final A2aReplyDecoder decodeReplyStream = this::decodeReplyStream;
    private final A2aReplyDecoder decodeReplyEvent = this::decodeReplyEvent;
    private final A2aReplyDecoder decodeReplyFragment = this::decodeReplyFragment;
    private final A2aReplyDecoder decodeReplyIgnore = this::decodeReplyIgnore;

    private final Long2ObjectHashMap<KafkaA2aBindingConfig> bindings;
    private final Long2LongHashMap reconnects;
    private final List<KafkaRemoteServer> servers;
    private final List<A2aOfferFeed> feeds;
    private final BufferPool decodePool;
    private final BufferPool encodePool;
    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx extBuffer;
    private final BindingHandler streamFactory;
    private final LongUnaryOperator supplyInitialId;
    private final LongUnaryOperator supplyReplyId;
    private final LongSupplier supplyTraceId;
    private final EngineContext context;
    private final Signaler signaler;
    private final Clock clock;
    private final String groupIdFormat;
    private final int reconnectDelay;
    private final int a2aTypeId;
    private final int kafkaTypeId;

    public KafkaA2aRemoteServerFactory(
        KafkaA2aConfiguration config,
        EngineContext context)
    {
        this.decodePool = context.bufferPool();
        this.encodePool = context.bufferPool().duplicate();
        this.writeBuffer = context.writeBuffer();
        this.extBuffer = context.writeBuffer("extension");
        this.streamFactory = context.streamFactory();
        this.supplyInitialId = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.supplyTraceId = context::supplyTraceId;
        this.signaler = context.signaler();
        this.clock = context.clock();
        this.context = context;
        this.bindings = new Long2ObjectHashMap<>();
        this.reconnects = new Long2LongHashMap(NO_CANCEL_ID);
        this.servers = new ArrayList<>();
        this.feeds = new ArrayList<>();
        this.a2aTypeId = context.supplyTypeId(A2A_TYPE_NAME);
        this.kafkaTypeId = context.supplyTypeId(KAFKA_TYPE_NAME);
        this.groupIdFormat = config.groupIdFormat();
        this.reconnectDelay = config.streamReconnectDelay();
    }

    public void attach(
        BindingConfig binding)
    {
        final KafkaA2aBindingConfig newBinding = new KafkaA2aBindingConfig(binding, context);
        bindings.put(binding.id, newBinding);

        final String groupId = String.format(groupIdFormat, context.supplyNamespace(binding.id), binding.name);

        newBinding.routes.forEach(r ->
        {
            final List<KafkaRemoteServer> routed = new ArrayList<>();
            r.when.forEach(c -> routed.add(new KafkaRemoteServer(newBinding, r, c, groupId)));
            servers.addAll(routed);
            if (!routed.isEmpty())
            {
                feeds.add(new A2aOfferFeed(routed));
            }
        });

        reconnects.put(binding.id, signaler.signalAt(
            clock.millis(),
            SIGNAL_INITIATE_KAFKA_STREAM,
            signalId -> onKafkaStreamInitializationSignal(binding.id, signalId)));
    }

    public void detach(
        long bindingId)
    {
        bindings.remove(bindingId);

        final long reconnectAt = reconnects.remove(bindingId);
        if (reconnectAt != NO_CANCEL_ID)
        {
            signaler.cancel(reconnectAt);
        }

        final long traceId = supplyTraceId.getAsLong();
        servers.stream()
            .filter(s -> s.originId == bindingId)
            .forEach(s -> s.close(traceId));
        servers.removeIf(s -> s.originId == bindingId);

        feeds.stream()
            .filter(f -> f.originId == bindingId)
            .forEach(f -> f.close(traceId));
        feeds.removeIf(f -> f.originId == bindingId);
    }

    private static List<KafkaA2aRecord> filters(
        KafkaA2aCorrelationConfig correlation,
        KafkaA2aConditionConfig condition)
    {
        final List<String> agents = condition.agent != null ? condition.agent : UNFILTERED;
        final List<String> operations = condition.operation != null ? condition.operation : UNFILTERED;

        return agents.stream()
            .flatMap(agent -> operations.stream()
                .map(operation -> new KafkaA2aRecord(null)
                    .header(correlation.replyTo, condition.replyTo)
                    .header(correlation.agent, agent)
                    .header(correlation.operation, operation)))
            .filter(KafkaA2aRecord::hasHeaders)
            .collect(toList());
    }

    @Override
    public int originTypeId()
    {
        return kafkaTypeId;
    }

    @Override
    public int routedTypeId()
    {
        return a2aTypeId;
    }

    @Override
    public MessageConsumer newStream(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length,
        MessageConsumer sender)
    {
        return null;
    }

    @FunctionalInterface
    private interface KafkaRequestDecoder
    {
        int decode(
            KafkaRemoteServer server,
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit);
    }

    @FunctionalInterface
    private interface A2aReplyDecoder
    {
        void decode(
            A2aClient client,
            long traceId,
            long authorization,
            int flags,
            OctetsFW extension,
            OctetsFW payload);
    }

    private final class KafkaRemoteServer
    {
        private final Deque<A2aClient> requests;
        private final Map<String, A2aClient> streams;
        private final KafkaA2aCorrelationConfig correlation;
        private final KafkaA2aFetchHeaderHelper helper;
        private final List<KafkaA2aRecord> filters;
        private final KafkaAckMode acks;
        private final String topic;
        private final String groupId;
        private final KafkaA2aBindingConfig binding;
        private final KafkaA2aRouteConfig route;
        private final List<String> agents;
        private final List<String> operations;
        private final long originId;
        private final long routedId;
        private final long exitId;
        private long initialId;
        private long replyId;
        private long authorization;

        private MessageConsumer kafka;
        private KafkaRequestDecoder decoder;
        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private int decodeSlot = NO_SLOT;
        private int decodeSlotOffset;

        private long reconnectAt = NO_CANCEL_ID;
        private int reconnectAttempt;

        private KafkaRemoteServer(
            KafkaA2aBindingConfig binding,
            KafkaA2aRouteConfig route,
            KafkaA2aConditionConfig condition,
            String groupId)
        {
            this.binding = binding;
            this.route = route;
            this.originId = binding.id;
            this.routedId = binding.entryId;
            this.exitId = route.id;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.correlation = binding.options.correlation;
            this.acks = KafkaAckMode.valueOf(binding.entryAcks.toUpperCase(Locale.ROOT));
            this.helper = new KafkaA2aFetchHeaderHelper(correlation);
            this.filters = filters(correlation, condition);
            this.topic = condition.topic;
            this.agents = condition.agent;
            this.operations = condition.operation;
            this.groupId = groupId;
            this.requests = new ArrayDeque<>();
            this.streams = new HashMap<>();
            this.decoder = decodeRecord;
        }

        private void initiate(
            long traceId)
        {
            authorization = binding.authorizeEntry(traceId);
            doKafkaBegin(traceId, authorization, 0L);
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

                kafka = newStream(this::onKafkaMessage, originId, routedId, 0L, initialId, initialSeq, initialAck, state,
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

            filters.forEach(f -> merged.filtersItem(f::filterHeaders));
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
            final long newReplyAck = Math.max(replyAck, replySeq - decodeSlotOffset);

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
            cleanup(traceId, authorization);
        }

        private boolean pushable()
        {
            return operations != null && operations.contains(OPERATION_PUSH_NOTIFICATION);
        }

        private boolean offerable(
            String agent)
        {
            return agents == null || agent != null && agents.contains(agent);
        }

        private void onPushOffer(
            long traceId,
            String pushId,
            String agent,
            String taskId,
            String resume)
        {
            final String[] parts = resume.split(Pattern.quote(RESUME_SEPARATOR), 3);

            if (parts.length == 3)
            {
                attachPush(traceId, pushId, agent, taskId, parts[0], parts[1], parts[2]);
            }
        }

        private void attachPush(
            long traceId,
            String pushId,
            String agent,
            String taskId,
            String replyTo,
            String correlationId,
            String configId)
        {
            if (!streams.containsKey(correlationId))
            {
                final A2aClient client = new A2aClient(this, OPERATION_PUSH_NOTIFICATION, agent, null, taskId,
                    replyTo, correlationId, configId, null, -1, 0L, 0, pushId);

                streams.put(correlationId, client);
                client.doA2aBegin(traceId, 0L);
            }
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
            decoder = decodeRecord;
            initialId = supplyInitialId.applyAsLong(routedId);
            replyId = supplyReplyId.applyAsLong(initialId);

            initiate(supplyTraceId.getAsLong());
        }

        private void cleanup(
            long traceId,
            long authorization)
        {
            final List<A2aClient> failed = new ArrayList<>(requests);

            requests.clear();
            decoder = decodeIgnore;
            failed.forEach(r -> r.cleanup(traceId, authorization));
            doKafkaAbort(traceId, authorization);
            doKafkaReset(traceId, authorization);
            cleanupDecodeSlot();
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
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final int reserved = data.reserved();
            final int flags = data.flags();
            final OctetsFW payload = data.payload();
            final OctetsFW extension = data.extension();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;
            assert replySeq <= replyAck + replyMax;

            if (!StreamState.replyClosed(state))
            {
                final int size = payload != null ? payload.sizeof() : 0;
                boolean cancel = false;

                if (hasInit(flags))
                {
                    final ExtensionFW dataEx = extension.get(extensionRO::tryWrap);
                    final KafkaDataExFW kafkaDataEx = dataEx != null && dataEx.typeId() == kafkaTypeId
                        ? extension.get(kafkaDataExRO::tryWrap)
                        : null;

                    if (kafkaDataEx != null)
                    {
                        helper.visit(kafkaDataEx);

                        if (payload != null)
                        {
                            requests.addLast(newA2aClient(size));
                        }
                        else
                        {
                            cancel = true;
                        }
                    }
                    else
                    {
                        reconnect(traceId, authorization);
                    }
                }

                if (cancel)
                {
                    onCancel(traceId, authorization);
                }
                else if (requests.isEmpty())
                {
                    reconnect(traceId, authorization);
                }
                else if (decodeSlot != NO_SLOT)
                {
                    if (size > 0)
                    {
                        decodePool.buffer(decodeSlot).putBytes(decodeSlotOffset, payload.buffer(), payload.offset(), size);
                        decodeSlotOffset += size;
                    }

                    flushRequests(traceId, authorization);
                }
                else if (size > 0)
                {
                    decodeNetwork(traceId, authorization, payload.buffer(), payload.offset(), payload.limit());
                }
                else
                {
                    flushRequests(traceId, authorization);
                }
            }
        }

        private A2aClient newA2aClient(
            int size)
        {
            final A2aClient client = new A2aClient(this, helper.operation, helper.agent, helper.extensions, helper.key,
                helper.replyTo, helper.correlationId, helper.configId, helper.credentials, helper.partitionId,
                helper.partitionOffset, size + helper.deferred, null);

            if (client.streaming())
            {
                streams.put(helper.correlationId, client);
            }

            return client;
        }

        private void onCancel(
            long traceId,
            long authorization)
        {
            final A2aClient stream = streams.remove(helper.correlationId);

            if (stream != null && stream.pushing())
            {
                stream.onPushCancel(traceId, authorization, helper.credentials);
            }
            else if (stream != null)
            {
                stream.cleanup(traceId, authorization);
            }

            doKafkaCommitOffset(traceId, authorization, helper.partitionId, helper.partitionOffset);
        }

        private void flushRequests(
            long traceId,
            long authorization)
        {
            final DirectBufferEx buffer = decodeSlot != NO_SLOT ? decodePool.buffer(decodeSlot) : emptyRO.buffer();

            decodeNetwork(traceId, authorization, buffer, 0, decodeSlotOffset);
        }

        private void decodeNetwork(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            KafkaRequestDecoder previous = null;
            int progress = offset;
            while (progress <= limit && previous != decoder)
            {
                previous = decoder;
                progress = decoder.decode(this, traceId, authorization, buffer, progress, limit);
            }

            if (progress < limit)
            {
                if (decodeSlot == NO_SLOT)
                {
                    decodeSlot = decodePool.acquire(replyId);
                }

                if (decodeSlot == NO_SLOT)
                {
                    reconnect(traceId, authorization);
                }
                else
                {
                    final int remaining = limit - progress;

                    decodePool.buffer(decodeSlot).putBytes(0, buffer, progress, remaining);
                    decodeSlotOffset = remaining;
                }
            }
            else
            {
                cleanupDecodeSlot();
            }

            flushKafkaWindow(traceId, authorization);
        }

        private void completeRequest(
            long traceId,
            long authorization)
        {
            final A2aClient request = requests.removeFirst();

            decoder = decodeRecord;

            doKafkaCommitOffset(traceId, authorization, request.partitionId, request.partitionOffset);
        }

        private void onRequestFailed(
            A2aClient request,
            long traceId,
            long authorization)
        {
            if (requests.peekFirst() == request)
            {
                decoder = decodeIgnore;

                flushRequests(traceId, authorization);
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

            reconnect(traceId, authorization);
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

            reconnect(traceId, authorization);
        }

        private void onKafkaWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();

            assert acknowledge <= sequence;
            assert acknowledge >= initialAck;
            assert maximum >= initialMax;

            initialAck = acknowledge;
            initialMax = maximum;
            state = StreamState.openInitial(state);

            assert initialAck <= initialSeq;
        }

        private void onKafkaReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final long traceId = reset.traceId();
            final long authorization = reset.authorization();

            assert acknowledge <= sequence;
            assert acknowledge >= initialAck;

            initialAck = acknowledge;
            state = StreamState.closeInitial(state);

            assert initialAck <= initialSeq;

            reconnect(traceId, authorization);
        }
    }

    private final class A2aClient
    {
        private final KafkaRemoteServer server;
        private final String operation;
        private final String agent;
        private final String extensions;
        private final String taskId;
        private final String replyTo;
        private final String correlationId;
        private final String configId;
        private final String pushId;
        private final String credentials;
        private final int partitionId;
        private final long partitionOffset;
        private final int contentLength;
        private final long originId;

        private long routedId;
        private long redirectedId;
        private long a2aAffinity;
        private MessageConsumer a2a;
        private long sessionId = GuardHandler.NOT_AUTHORIZED;
        private KafkaProducer producer;
        private String registeredPushId;
        private long initialId;
        private long replyId;
        private int state;
        private int remaining;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private long initialBud;
        private int initialPad;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private final KafkaA2aEventHeaders replyEvent = new KafkaA2aEventHeaders();

        private A2aReplyDecoder replyDecoder;
        private int replyLength;

        private int encodeSlot = NO_SLOT;
        private int encodeSlotOffset;

        private A2aClient(
            KafkaRemoteServer server,
            String operation,
            String agent,
            String extensions,
            String taskId,
            String replyTo,
            String correlationId,
            String configId,
            String credentials,
            int partitionId,
            long partitionOffset,
            int contentLength,
            String pushId)
        {
            this.server = server;
            this.operation = operation;
            this.agent = agent;
            this.extensions = extensions;
            this.taskId = taskId;
            this.replyTo = replyTo;
            this.correlationId = correlationId;
            this.configId = configId;
            this.pushId = pushId;
            this.credentials = credentials;
            this.partitionId = partitionId;
            this.partitionOffset = partitionOffset;
            this.contentLength = contentLength;
            this.remaining = contentLength;
            this.replyDecoder = decodeReplyMessage;
            this.originId = server.originId;
            this.routedId = server.exitId;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
        }

        private boolean authorized(
            long traceId,
            long authorization)
        {
            final GuardHandler guard = server.binding.guard;

            if (guard != null)
            {
                sessionId = server.binding.authorize(traceId, initialId, credentials);
            }

            final boolean authorized = guard == null
                ? server.route.authorized(authorization)
                : (sessionId & GuardHandler.MASK_AUTHORIZED) != 0L && server.route.authorized(sessionId);

            if (!authorized)
            {
                deauthorizeSession();
            }

            return authorized;
        }

        private long a2aAuthorization(
            long authorization)
        {
            return (sessionId & GuardHandler.MASK_AUTHORIZED) != 0L ? sessionId : authorization;
        }

        private void deauthorizeSession()
        {
            if ((sessionId & GuardHandler.MASK_AUTHORIZED) != 0L)
            {
                server.binding.deauthorize(sessionId);
            }

            sessionId = GuardHandler.NOT_AUTHORIZED;
        }

        private boolean replyable()
        {
            return replyTo != null && correlationId != null;
        }

        private boolean streaming()
        {
            return OPERATION_SEND_STREAMING_MESSAGE.equals(operation) || OPERATION_SUBSCRIBE_TO_TASK.equals(operation) ||
                pushing();
        }

        private String resume()
        {
            return String.join(RESUME_SEPARATOR, replyTo, correlationId, configId);
        }

        private boolean sends()
        {
            return configId != null && !pushing();
        }

        private boolean pushing()
        {
            return OPERATION_PUSH_NOTIFICATION.equals(operation);
        }

        private boolean requiresTaskId()
        {
            return OPERATION_GET_TASK.equals(operation) || OPERATION_CANCEL_TASK.equals(operation) ||
                OPERATION_GET_TASK_PUSH_NOTIFICATION_CONFIG.equals(operation) || OPERATION_SUBSCRIBE_TO_TASK.equals(operation) ||
                pushing();
        }

        private boolean requestable()
        {
            return OPERATION_SEND_MESSAGE.equals(operation) || OPERATION_SEND_STREAMING_MESSAGE.equals(operation) ||
                OPERATION_LIST_TASKS.equals(operation) || requiresTaskId() && taskId != null && !missingConfigId();
        }

        private boolean missingConfigId()
        {
            return pushing() && (configId == null || configId.isEmpty());
        }

        private boolean invalid()
        {
            return operation == null || requiresTaskId() && taskId == null || missingConfigId();
        }

        private int initialCredit()
        {
            return Math.max(initialMax - (int) (initialSeq - initialAck) - initialPad, 0);
        }

        private void doA2aBegin(
            long traceId,
            long authorization)
        {
            state = StreamState.openingInitial(state);

            final A2aBeginExFW.Builder beginExRW = a2aBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(a2aTypeId);

            if (OPERATION_GET_TASK.equals(operation))
            {
                beginExRW.getTask(t -> t
                    .agent(agent)
                    .extensions(extensions)
                    .taskId(taskId)
                    .contentLength(contentLength));
            }
            else if (OPERATION_CANCEL_TASK.equals(operation))
            {
                beginExRW.cancelTask(t -> t
                    .agent(agent)
                    .extensions(extensions)
                    .taskId(taskId)
                    .contentLength(contentLength));
            }
            else if (OPERATION_LIST_TASKS.equals(operation))
            {
                beginExRW.listTasks(t -> t
                    .agent(agent)
                    .extensions(extensions)
                    .contentLength(contentLength));
            }
            else if (OPERATION_GET_TASK_PUSH_NOTIFICATION_CONFIG.equals(operation))
            {
                beginExRW.getTaskPushNotificationConfig(t -> t
                    .agent(agent)
                    .extensions(extensions)
                    .taskId(taskId)
                    .contentLength(contentLength));
            }
            else if (OPERATION_SUBSCRIBE_TO_TASK.equals(operation))
            {
                beginExRW.subscribeToTask(t -> t
                    .agent(agent)
                    .extensions(extensions)
                    .taskId(taskId)
                    .contentLength(contentLength));
            }
            else if (pushing() && pushId != null)
            {
                beginExRW.pushNotification(t -> t
                    .agent(agent)
                    .extensions(extensions)
                    .taskId(taskId)
                    .pushId(pushId)
                    .resume(r -> r.set(resume().getBytes(UTF_8))));
            }
            else if (pushing())
            {
                beginExRW.pushNotification(t -> t
                    .agent(agent)
                    .extensions(extensions)
                    .taskId(taskId)
                    .configId(configId)
                    .resume(r -> r.set(resume().getBytes(UTF_8))));
            }
            else if (OPERATION_SEND_STREAMING_MESSAGE.equals(operation))
            {
                beginExRW.sendStreamingMessage(m -> m
                    .agent(agent)
                    .extensions(extensions)
                    .contentLength(contentLength)
                    .configId(configId)
                    .resume(r -> r.set(NO_RESUME)));
            }
            else
            {
                beginExRW.sendMessage(m -> m
                    .agent(agent)
                    .extensions(extensions)
                    .contentLength(contentLength)
                    .configId(configId)
                    .resume(r -> r.set(NO_RESUME)));
            }

            doA2aBegin(traceId, authorization, beginExRW.build());
        }

        private void doA2aBegin(
            long traceId,
            long authorization,
            Flyweight beginEx)
        {
            a2a = newStream(this::onA2aMessage, originId, routedId, redirectedId, initialId, initialSeq, initialAck, state,
                initialMax, traceId, a2aAuthorization(authorization), a2aAffinity, beginEx);
        }

        private Flyweight pushBeginEx()
        {
            return a2aBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(a2aTypeId)
                .pushNotification(p -> p
                    .agent(agent)
                    .extensions(extensions)
                    .taskId(taskId)
                    .configId(configId))
                .build();
        }

        private void onPushCancel(
            long traceId,
            long authorization,
            String cancelCredentials)
        {
            final GuardHandler guard = server.binding.guard;
            final long cancelSessionId = guard != null && cancelCredentials != null
                ? server.binding.authorize(traceId, initialId, cancelCredentials)
                : GuardHandler.NOT_AUTHORIZED;

            if ((cancelSessionId & GuardHandler.MASK_AUTHORIZED) != 0L && server.route.authorized(cancelSessionId))
            {
                new A2aDeleteClient(this, cancelSessionId).doBegin(traceId);
            }
            else
            {
                cleanup(traceId, authorization);
                server.streams.put(correlationId, this);
            }
        }

        private void onA2aRedirect(
            RedirectFW redirect)
        {
            final long traceId = redirect.traceId();
            final long authorization = redirect.authorization();

            doA2aReset(traceId, authorization, redirect.extension());

            if (redirectedId != 0L || StreamState.replyOpening(state))
            {
                cleanup(traceId, authorization);
            }
            else
            {
                state = 0;
                redirectedId = routedId;
                routedId = context.resolveRoutedId(redirectedId, redirect.affinity());
                a2aAffinity = redirect.affinity();
                initialId = context.supplyInitialId(routedId, a2aAffinity);
                replyId = supplyReplyId.applyAsLong(initialId);

                doA2aBegin(traceId, authorization, redirect.extension());
            }
        }

        private void doA2aData(
            long traceId,
            long authorization,
            int flags,
            DirectBufferEx buffer,
            int offset,
            int length)
        {
            final int reserved = length + initialPad;

            doData(a2a, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, a2aAuthorization(authorization), flags, initialBud, reserved, buffer, offset, length, emptyRO);

            initialSeq += reserved;

            assert initialSeq <= initialAck + initialMax;
        }

        private void doA2aEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doEnd(a2a, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, a2aAuthorization(authorization));
            }
        }

        private void doA2aAbort(
            long traceId,
            long authorization)
        {
            if (a2a != null && !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(StreamState.abortingInitial(state));

                doAbort(a2a, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, a2aAuthorization(authorization));
            }
        }

        private void doA2aReset(
            long traceId,
            long authorization)
        {
            doA2aReset(traceId, authorization, emptyRO);
        }

        private void doA2aReset(
            long traceId,
            long authorization,
            Flyweight extension)
        {
            if (a2a != null && !StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doReset(a2a, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, a2aAuthorization(authorization), extension);
            }
        }

        private void doA2aWindow(
            long traceId,
            long authorization)
        {
            doA2aWindow(traceId, authorization, 0L, 0);
        }

        private void doA2aWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding)
        {
            state = StreamState.openReply(state);

            doWindow(a2a, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, a2aAuthorization(authorization), budgetId, padding);
        }

        private void cleanup(
            long traceId,
            long authorization)
        {
            server.streams.remove(correlationId, this);

            doA2aAbort(traceId, authorization);
            doA2aReset(traceId, authorization);

            if (producer != null)
            {
                producer.cleanup(traceId, authorization);
            }

            cleanupEncodeSlot();
            deauthorizeSession();
            server.onRequestFailed(this, traceId, authorization);
        }

        private void cleanupEncodeSlot()
        {
            if (encodeSlot != NO_SLOT)
            {
                encodePool.release(encodeSlot);
                encodeSlot = NO_SLOT;
                encodeSlotOffset = 0;
            }
        }

        private void onA2aMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onA2aBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onA2aData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onA2aEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onA2aAbort(abort);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onA2aWindow(window);
                break;
            case RedirectFW.TYPE_ID:
                final RedirectFW redirect = redirectRO.wrap(buffer, index, index + length);
                onA2aRedirect(redirect);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onA2aReset(reset);
                break;
            default:
                break;
            }
        }

        private void onA2aBegin(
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
            state = StreamState.openingReply(state);

            assert replyAck <= replySeq;

            registeredPushId = pushIdOf(begin.extension());

            if (streaming())
            {
                replyDecoder = decodeReplyEvent;
                producer = new KafkaProducer(this);
                producer.doKafkaBegin(traceId, authorization);

                if (!pushing())
                {
                    doA2aEnd(traceId, authorization);
                }
            }
            else
            {
                replyMax = encodePool.slotCapacity();
                doA2aEnd(traceId, authorization);
                doA2aWindow(traceId, authorization);
            }
        }

        private void onA2aData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final int flags = data.flags();
            final int reserved = data.reserved();
            final OctetsFW extension = data.extension();
            final OctetsFW payload = data.payload();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;
            assert replySeq <= replyAck + replyMax;

            replyDecoder.decode(this, traceId, authorization, flags, extension, payload);
        }

        private void doKafkaStatus(
            long traceId,
            long authorization,
            int code,
            String message)
        {
            doKafkaMarker(traceId, authorization, Integer.toString(code), message);
        }

        private void doKafkaMarker(
            long traceId,
            long authorization,
            String status,
            String message)
        {
            final boolean midRecord = replyDecoder == decodeReplyStream || replyDecoder == decodeReplyFragment;

            cleanupEncodeSlot();

            replyDecoder = decodeReplyIgnore;

            if (producer != null && midRecord)
            {
                producer.cleanup(traceId, authorization);
                producer = null;
            }

            if (producer == null)
            {
                producer = new KafkaProducer(this);
                producer.doKafkaBegin(traceId, authorization);
            }

            producer.doKafkaMarker(traceId, authorization, status, message);
        }

        private void onProduceWindow(
            long traceId,
            long authorization)
        {
            if ((replyDecoder == decodeReplyEvent || replyDecoder == decodeReplyFragment) && !StreamState.replyClosed(state))
            {
                replyAck = replySeq - (producer.initialSeq - producer.initialAck);
                replyMax = producer.initialMax;
                doA2aWindow(traceId, authorization, producer.initialBud, producer.initialPad);
            }
        }

        private void onReplyKnownLength(
            long traceId,
            long authorization,
            int length)
        {
            replyDecoder = decodeReplyStream;
            replyLength = length;

            producer = new KafkaProducer(this);
            producer.doKafkaBegin(traceId, authorization);
        }

        private boolean stageReply(
            long traceId,
            long authorization,
            OctetsFW payload)
        {
            final int size = payload.sizeof();

            if (encodeSlot == NO_SLOT)
            {
                encodeSlot = encodePool.acquire(replyId);
            }

            final boolean staged = encodeSlot != NO_SLOT;

            if (staged)
            {
                encodePool.buffer(encodeSlot).putBytes(encodeSlotOffset, payload.buffer(), payload.offset(), size);
                encodeSlotOffset += size;
            }
            else
            {
                cleanup(traceId, authorization);
            }

            return staged;
        }

        private void flushReply(
            long traceId,
            long authorization)
        {
            producer.flushKafkaData(traceId, authorization);
        }

        private int replyLength()
        {
            return replyDecoder == decodeReplyStream ? replyLength : producer.produced + encodeSlotOffset;
        }

        private void consumeEncodeSlot(
            int length)
        {
            final int remaining = encodeSlotOffset - length;

            if (remaining > 0)
            {
                final MutableDirectBufferEx buffer = encodePool.buffer(encodeSlot);
                buffer.putBytes(0, buffer, length, remaining);
            }

            encodeSlotOffset = remaining;
        }

        private void onReplyFlushed(
            long traceId,
            long authorization)
        {
            final long consumed = replySeq - encodeSlotOffset;

            if (replyDecoder == decodeReplyStream && !StreamState.replyClosed(state) && consumed > replyAck)
            {
                replyAck = consumed;
                doA2aWindow(traceId, authorization);
            }
        }

        private void onReplyTooLarge(
            long traceId,
            long authorization)
        {
            doKafkaStatus(traceId, authorization, KafkaA2aError.INTERNAL_ERROR_CODE, KafkaA2aError.REPLY_TOO_LARGE_MESSAGE);
            server.onRequestFailed(this, traceId, authorization);

            doA2aReset(traceId, authorization);
            doA2aAbort(traceId, authorization);
            deauthorizeSession();
        }

        private String pushIdOf(
            OctetsFW extension)
        {
            final A2aBeginExFW beginEx = configId != null && extension.sizeof() > 0
                ? a2aBeginExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit())
                : null;

            final String id = beginEx == null ? null : switch (beginEx.kind())
            {
            case A2aBeginExFW.KIND_SEND_MESSAGE -> beginEx.sendMessage().pushId().asString();
            case A2aBeginExFW.KIND_SEND_STREAMING_MESSAGE -> beginEx.sendStreamingMessage().pushId().asString();
            default -> null;
            };

            return id != null && !id.isEmpty() ? id : null;
        }

        private void onA2aEnd(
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

            server.streams.remove(correlationId, this);
            deauthorizeSession();

            if (pushing())
            {
                doA2aEnd(traceId, authorization);
            }

            if (streaming())
            {
                doKafkaMarker(traceId, authorization, STATUS_OK, null);
            }
            else if (producer == null)
            {
                producer = new KafkaProducer(this);
                producer.doKafkaBegin(traceId, authorization);
            }

            if (registeredPushId != null)
            {
                server.attachPush(traceId, registeredPushId, agent, replyEvent.taskId(), replyTo, correlationId, configId);
            }
        }

        private void onA2aAbort(
            AbortFW abort)
        {
            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();
            final OctetsFW extension = abort.extension();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            server.streams.remove(correlationId, this);

            final ExtensionFW abortEx = extension.get(extensionRO::tryWrap);
            final A2aAbortExFW a2aAbortEx = abortEx != null && abortEx.typeId() == a2aTypeId
                ? extension.get(a2aAbortExRO::tryWrap)
                : null;
            final String reason = a2aAbortEx != null ? a2aAbortEx.reason().asString() : null;

            doKafkaStatus(traceId, authorization, KafkaA2aError.INTERNAL_ERROR_CODE,
                reason != null ? reason : KafkaA2aError.INTERNAL_ERROR_MESSAGE);
            doA2aAbort(traceId, authorization);
            deauthorizeSession();
            server.onRequestFailed(this, traceId, authorization);
        }

        private void onA2aWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();
            final long authorization = window.authorization();

            assert acknowledge <= sequence;
            assert acknowledge >= initialAck;
            assert maximum >= initialMax;

            initialAck = acknowledge;
            initialMax = maximum;
            initialBud = window.budgetId();
            initialPad = window.padding();
            state = StreamState.openInitial(state);

            assert initialAck <= initialSeq;

            if (!StreamState.initialClosed(state))
            {
                server.flushRequests(traceId, authorization);
            }
        }

        private void onA2aReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final long traceId = reset.traceId();
            final long authorization = reset.authorization();
            final OctetsFW extension = reset.extension();

            assert acknowledge <= sequence;
            assert acknowledge >= initialAck;

            initialAck = acknowledge;
            state = StreamState.closeInitial(state);

            assert initialAck <= initialSeq;

            server.streams.remove(correlationId, this);

            final ExtensionFW resetEx = extension.get(extensionRO::tryWrap);
            final A2aResetExFW a2aResetEx = resetEx != null && resetEx.typeId() == a2aTypeId
                ? extension.get(a2aResetExRO::tryWrap)
                : null;

            if (a2aResetEx != null && a2aResetEx.kind() == A2aResetExFW.KIND_ERROR)
            {
                final A2aErrorResetExFW error = a2aResetEx.error();

                doKafkaStatus(traceId, authorization, error.code(), error.message().asString());
                deauthorizeSession();
                server.onRequestFailed(this, traceId, authorization);
            }
            else if (a2aResetEx != null && a2aResetEx.kind() == A2aResetExFW.KIND_BEARER)
            {
                doKafkaStatus(traceId, authorization, KafkaA2aError.UNAUTHORIZED_CODE, KafkaA2aError.UNAUTHORIZED_MESSAGE);
                deauthorizeSession();
                server.onRequestFailed(this, traceId, authorization);
            }
            else
            {
                cleanup(traceId, authorization);
            }
        }
    }

    private final class A2aOfferFeed
    {
        private final List<KafkaRemoteServer> candidates;
        private final long originId;
        private final long routedId;

        private long initialId;
        private long replyId;
        private MessageConsumer a2a;
        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private long reconnectAt = NO_CANCEL_ID;
        private int reconnectAttempt;

        private A2aOfferFeed(
            List<KafkaRemoteServer> candidates)
        {
            this.candidates = candidates;
            this.originId = candidates.get(0).originId;
            this.routedId = candidates.get(0).exitId;
        }

        private void initiate(
            long traceId)
        {
            if (candidates.stream().anyMatch(KafkaRemoteServer::pushable))
            {
                doBegin(traceId);
            }
        }

        private void doBegin(
            long traceId)
        {
            state = 0;
            initialSeq = 0;
            initialAck = 0;
            initialMax = 0;
            replySeq = 0;
            replyAck = 0;
            replyMax = 0;
            initialId = supplyInitialId.applyAsLong(routedId);
            replyId = supplyReplyId.applyAsLong(initialId);
            state = StreamState.openingInitial(state);

            final A2aBeginExFW beginEx = a2aBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(a2aTypeId)
                .listPushNotifications(l -> l.agent((String) null))
                .build();

            a2a = newStream(this::onA2aMessage, originId, routedId, 0L, initialId, initialSeq, initialAck, state,
                initialMax, traceId, 0L, 0L, beginEx);
        }

        private void close(
            long traceId)
        {
            cancelReconnect();
            cleanup(traceId);
        }

        private void cleanup(
            long traceId)
        {
            if (a2a != null && !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(StreamState.abortingInitial(state));

                doAbort(a2a, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, 0L);
            }

            if (a2a != null && !StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doReset(a2a, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, 0L, emptyRO);
            }
        }

        private void reconnect(
            long traceId)
        {
            cleanup(traceId);

            if (reconnectDelay != 0)
            {
                cancelReconnect();

                final long backoff = (long) RECONNECT_BACKOFF_MILLIS << Math.min(reconnectAttempt++, RECONNECT_ATTEMPT_MAX);

                reconnectAt = signaler.signalAt(
                    clock.millis() + Math.min(backoff, SECONDS.toMillis(reconnectDelay)),
                    SIGNAL_RECONNECT_OFFER_FEED,
                    this::onReconnectSignal);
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

        private void onReconnectSignal(
            int signalId)
        {
            assert signalId == SIGNAL_RECONNECT_OFFER_FEED;

            reconnectAt = NO_CANCEL_ID;

            doBegin(supplyTraceId.getAsLong());
        }

        private void onA2aMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onA2aBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onA2aData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                state = StreamState.closeReply(state);
                reconnect(end.traceId());
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                state = StreamState.closeReply(state);
                reconnect(abort.traceId());
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                initialAck = window.acknowledge();
                initialMax = window.maximum();
                state = StreamState.openInitial(state);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                state = StreamState.closeInitial(state);
                reconnect(reset.traceId());
                break;
            default:
                break;
            }
        }

        private void onA2aBegin(
            BeginFW begin)
        {
            replySeq = begin.sequence();
            replyAck = begin.acknowledge();
            replyMax = decodePool.slotCapacity();
            state = StreamState.openingReply(state);
            reconnectAttempt = 0;

            doWindow(begin.traceId());
        }

        private void onA2aData(
            DataFW data)
        {
            final long traceId = data.traceId();
            final ExtensionFW dataEx = data.extension().get(extensionRO::tryWrap);
            final A2aDataExFW a2aDataEx = dataEx != null && dataEx.typeId() == a2aTypeId
                ? data.extension().get(a2aDataExRO::tryWrap)
                : null;

            replySeq = data.sequence() + data.reserved();

            if (a2aDataEx != null && a2aDataEx.kind() == A2aDataExFW.KIND_PUSH_OFFER)
            {
                final A2aPushOfferDataExFW offer = a2aDataEx.pushOffer();
                final OctetsFW resume = offer.resume();

                final String agent = offer.agent().asString();

                candidates.stream()
                    .filter(s -> s.pushable() && s.offerable(agent))
                    .findFirst()
                    .ifPresent(s -> s.onPushOffer(traceId, offer.pushId().asString(), agent, offer.taskId().asString(),
                        resume != null ? resume.buffer().getStringWithoutLengthUtf8(resume.offset(), resume.sizeof()) : ""));
            }

            replyAck = replySeq;
            doWindow(traceId);
        }

        private void doWindow(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.openReply(state);

                KafkaA2aRemoteServerFactory.this.doWindow(a2a, originId, routedId, replyId, replySeq, replyAck, state,
                    replyMax, traceId, 0L, 0L, 0);
            }
        }
    }

    private final class A2aDeleteClient
    {
        private final A2aClient pushed;
        private final long originId;
        private final long sessionId;

        private long routedId;
        private long redirectedId;
        private long deleteAffinity;
        private long initialId;
        private long replyId;
        private MessageConsumer a2a;
        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private A2aDeleteClient(
            A2aClient pushed,
            long sessionId)
        {
            this.pushed = pushed;
            this.originId = pushed.originId;
            this.sessionId = sessionId;
            this.routedId = pushed.server.exitId;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
        }

        private void doBegin(
            long traceId)
        {
            doBegin(traceId, pushed.pushBeginEx());
        }

        private void doBegin(
            long traceId,
            Flyweight beginEx)
        {
            state = StreamState.openingInitial(state);

            a2a = newStream(this::onA2aMessage, originId, routedId, redirectedId, initialId, initialSeq, initialAck, state,
                initialMax, traceId, sessionId, deleteAffinity, beginEx);
        }

        private void doEnd(
            long traceId)
        {
            state = StreamState.closeInitial(state);

            KafkaA2aRemoteServerFactory.this.doEnd(a2a, originId, routedId, initialId, initialSeq, initialAck, state,
                initialMax, traceId, sessionId);
        }

        private void onA2aMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                state = StreamState.openingReply(state);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onA2aWindow(window);
                break;
            case EndFW.TYPE_ID:
            case AbortFW.TYPE_ID:
                state = StreamState.closeReply(state);
                pushed.server.binding.deauthorize(sessionId);
                break;
            case RedirectFW.TYPE_ID:
                final RedirectFW redirect = redirectRO.wrap(buffer, index, index + length);
                onA2aRedirect(redirect);
                break;
            case ResetFW.TYPE_ID:
                state = StreamState.closeInitial(state);
                pushed.server.binding.deauthorize(sessionId);
                break;
            default:
                break;
            }
        }

        private void onA2aWindow(
            WindowFW window)
        {
            if (!StreamState.initialClosed(state))
            {
                doEnd(window.traceId());
            }
        }

        private void onA2aRedirect(
            RedirectFW redirect)
        {
            final long traceId = redirect.traceId();

            doReset(a2a, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, sessionId, redirect.extension());

            if (redirectedId != 0L || StreamState.replyOpening(state))
            {
                pushed.server.binding.deauthorize(sessionId);
            }
            else
            {
                state = 0;
                redirectedId = routedId;
                routedId = context.resolveRoutedId(redirectedId, redirect.affinity());
                deleteAffinity = redirect.affinity();
                initialId = context.supplyInitialId(routedId, deleteAffinity);
                replyId = supplyReplyId.applyAsLong(initialId);

                doBegin(traceId, redirect.extension());
            }
        }
    }

    private final class KafkaProducer
    {
        private final A2aClient delegate;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;

        private MessageConsumer kafka;
        private int state;
        private int produced;
        private String markerStatus;
        private String markerMessage;
        private String leadingPushId;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private long initialBud;
        private int initialPad;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private KafkaProducer(
            A2aClient delegate)
        {
            this.delegate = delegate;
            this.leadingPushId = delegate.sends() ? Objects.toString(delegate.registeredPushId, "") : null;
            this.originId = delegate.server.originId;
            this.routedId = delegate.server.routedId;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
        }

        private void doKafkaBegin(
            long traceId,
            long authorization)
        {
            state = StreamState.openingInitial(state);

            final KafkaAckMode acks = delegate.server.acks;
            final KafkaBeginExFW beginEx = kafkaBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m -> m
                    .capabilities(c -> c.set(PRODUCE_ONLY))
                    .topic(delegate.replyTo)
                    .partitionsItem(p -> p.partitionId(-1).partitionOffset(-2L))
                    .ackMode(a -> a.set(acks)))
                .build();

            kafka = newStream(this::onKafkaMessage, originId, routedId, 0L, initialId, initialSeq, initialAck, state,
                initialMax, traceId, authorization, 0L, beginEx);
        }

        private Flyweight produceDataEx(
            int deferred)
        {
            final KafkaA2aRecord record = delegate.replyEvent.headers(new KafkaA2aRecord(delegate.correlationId)
                .header(delegate.server.correlation.correlationId, delegate.correlationId));

            return kafkaDataExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m -> m.produce(mp -> mp
                    .deferred(deferred)
                    .timestamp(clock.millis())
                    .partition(p -> p.partitionId(-1).partitionOffset(-1))
                    .key(record::key)
                    .headers(record::headers)))
                .build();
        }

        private void doKafkaData(
            long traceId,
            long authorization,
            int flags,
            int deferred,
            OctetsFW payload)
        {
            final int size = payload != null ? payload.sizeof() : 0;
            final int reserved = size + initialPad;
            final Flyweight extension = hasInit(flags) ? produceDataEx(deferred) : emptyRO;

            doData(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, flags, initialBud, reserved,
                payload != null ? payload.buffer() : null, payload != null ? payload.offset() : 0, size, extension);

            initialSeq += reserved;

            assert initialSeq <= initialAck + initialMax;
        }

        private void doKafkaMarker(
            long traceId,
            long authorization,
            String status,
            String message)
        {
            markerStatus = status;
            markerMessage = message;
            state = StreamState.closingInitial(state);

            flushKafkaMarker(traceId, authorization);
        }

        private void flushKafkaPushMarker(
            long traceId,
            long authorization)
        {
            if (initialMax - (int) (initialSeq - initialAck) >= initialPad)
            {
                final KafkaA2aRecord record = new KafkaA2aRecord(delegate.correlationId)
                    .header(delegate.server.correlation.correlationId, delegate.correlationId)
                    .header(HEADER_NAME_ZILLA_PUSH_ID, leadingPushId);

                final Flyweight extension = kafkaDataExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(kafkaTypeId)
                    .merged(m -> m.produce(mp -> mp
                        .deferred(0)
                        .timestamp(clock.millis())
                        .partition(p -> p.partitionId(-1).partitionOffset(-1))
                        .key(record::key)
                        .headers(record::headers)))
                    .build();

                leadingPushId = null;

                doData(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, INIT | FIN, initialBud, initialPad, emptyRO.buffer(), 0, 0, extension);

                initialSeq += initialPad;
            }
        }

        private void flushKafkaMarker(
            long traceId,
            long authorization)
        {
            final int available = initialMax - (int) (initialSeq - initialAck);

            if (StreamState.initialOpened(state) && StreamState.initialClosing(state) && available >= initialPad)
            {
                final KafkaA2aRecord record = new KafkaA2aRecord(delegate.correlationId)
                    .header(delegate.server.correlation.correlationId, delegate.correlationId)
                    .header(HEADER_NAME_ZILLA_STATUS, markerStatus)
                    .header(HEADER_NAME_ZILLA_MESSAGE, markerMessage);

                final Flyweight extension = kafkaDataExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(kafkaTypeId)
                    .merged(m -> m.produce(mp -> mp
                        .deferred(0)
                        .timestamp(clock.millis())
                        .partition(p -> p.partitionId(-1).partitionOffset(-1))
                        .key(record::key)
                        .headers(record::headers)))
                    .build();

                doData(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, INIT | FIN, initialBud, initialPad, null, 0, 0, extension);

                initialSeq += initialPad;

                assert initialSeq <= initialAck + initialMax;

                if (STATUS_OK.equals(markerStatus) || !delegate.streaming())
                {
                    doKafkaEnd(traceId, authorization);
                }
                else
                {
                    doKafkaAbort(traceId, authorization);
                }
            }
        }

        private void flushKafkaData(
            long traceId,
            long authorization)
        {
            int available = initialMax - (int) (initialSeq - initialAck);
            int chunk = Math.min(delegate.encodeSlotOffset, Math.max(available - initialPad, 0));

            while (StreamState.initialOpened(state) &&
                !StreamState.initialClosing(state) &&
                (chunk > 0 || produced + delegate.encodeSlotOffset == 0 && available >= initialPad))
            {
                final int length = delegate.replyLength();
                final boolean first = produced == 0;
                final boolean last = produced + chunk == length;
                final int flags = (first ? INIT : NONE) | (last ? FIN : NONE);
                final Flyweight extension = first ? produceDataEx(length - chunk) : emptyRO;
                final int reserved = chunk + initialPad;

                doData(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, flags, initialBud, reserved,
                    chunk > 0 ? encodePool.buffer(delegate.encodeSlot) : null, 0, chunk, extension);

                initialSeq += reserved;
                produced += chunk;

                assert initialSeq <= initialAck + initialMax;

                if (last)
                {
                    state = StreamState.closingInitial(state);
                    delegate.cleanupEncodeSlot();
                }
                else
                {
                    delegate.consumeEncodeSlot(chunk);
                }

                available = initialMax - (int) (initialSeq - initialAck);
                chunk = Math.min(delegate.encodeSlotOffset, Math.max(available - initialPad, 0));
            }

            delegate.onReplyFlushed(traceId, authorization);
            doKafkaEndAck(traceId, authorization);
        }

        private void doKafkaEndAck(
            long traceId,
            long authorization)
        {
            if (StreamState.initialClosing(state) && initialSeq == initialAck)
            {
                doKafkaEnd(traceId, authorization);
            }
        }

        private void doKafkaEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doEnd(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization);
            }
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
            state = StreamState.openReply(state);

            doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, 0L, 0);
        }

        private void cleanup(
            long traceId,
            long authorization)
        {
            doKafkaAbort(traceId, authorization);
            doKafkaReset(traceId, authorization);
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
            state = StreamState.openingReply(state);

            assert replyAck <= replySeq;

            doKafkaWindow(traceId, authorization);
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

            delegate.cleanup(traceId, authorization);
        }

        private void onKafkaWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();
            final long authorization = window.authorization();

            assert acknowledge <= sequence;
            assert acknowledge >= initialAck;
            assert maximum >= initialMax;

            initialAck = acknowledge;
            initialMax = maximum;
            initialBud = window.budgetId();
            initialPad = window.padding();
            state = StreamState.openInitial(state);

            assert initialAck <= initialSeq;

            if (leadingPushId != null)
            {
                flushKafkaPushMarker(traceId, authorization);
            }

            if (leadingPushId == null && markerStatus != null)
            {
                flushKafkaMarker(traceId, authorization);
            }
            else if (leadingPushId == null && delegate.streaming())
            {
                delegate.onProduceWindow(traceId, authorization);
            }
            else if (leadingPushId == null)
            {
                flushKafkaData(traceId, authorization);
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
            assert acknowledge >= initialAck;

            initialAck = acknowledge;
            state = StreamState.closeInitial(state);

            assert initialAck <= initialSeq;

            delegate.cleanup(traceId, authorization);
        }
    }

    private int decodeRecord(
        KafkaRemoteServer server,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final A2aClient request = server.requests.peekFirst();

        if (request != null)
        {
            if (request.replyable() && request.requestable() && request.authorized(traceId, authorization))
            {
                server.decoder = decodeRequestBody;
                request.doA2aBegin(traceId, authorization);
            }
            else if (request.replyable() && request.requestable())
            {
                server.decoder = decodeUnauthorizedRequest;
            }
            else if (request.replyable() && request.invalid())
            {
                server.decoder = decodeInvalidRequest;
            }
            else
            {
                server.decoder = decodeIgnore;
            }
        }

        return offset;
    }

    private int decodeRequestBody(
        KafkaRemoteServer server,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final A2aClient request = server.requests.peekFirst();
        final int chunk = Math.min(Math.min(limit - offset, request.remaining), request.initialCredit());

        if (chunk > 0)
        {
            final int flags = (request.remaining == request.contentLength ? INIT : NONE) |
                (chunk == request.remaining ? FIN : NONE);

            request.doA2aData(traceId, authorization, flags, buffer, offset, chunk);
            request.remaining -= chunk;
        }

        if (request.remaining == 0)
        {
            server.completeRequest(traceId, authorization);
        }

        return offset + chunk;
    }

    private int decodeInvalidRequest(
        KafkaRemoteServer server,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final A2aClient request = server.requests.peekFirst();
        final int progress = decodeIgnore(server, traceId, authorization, buffer, offset, limit);

        if (request.remaining == 0)
        {
            request.doKafkaStatus(traceId, authorization, KafkaA2aError.INVALID_REQUEST_CODE,
                KafkaA2aError.INVALID_REQUEST_MESSAGE);
        }

        return progress;
    }

    private int decodeUnauthorizedRequest(
        KafkaRemoteServer server,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final A2aClient request = server.requests.peekFirst();
        final int progress = decodeIgnore(server, traceId, authorization, buffer, offset, limit);

        if (request.remaining == 0)
        {
            request.doKafkaStatus(traceId, authorization, KafkaA2aError.UNAUTHORIZED_CODE,
                KafkaA2aError.UNAUTHORIZED_MESSAGE);
        }

        return progress;
    }

    private int decodeIgnore(
        KafkaRemoteServer server,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final A2aClient request = server.requests.peekFirst();
        final int chunk = request != null ? Math.min(limit - offset, request.remaining) : limit - offset;

        if (request != null)
        {
            request.remaining -= chunk;

            if (request.remaining == 0)
            {
                server.completeRequest(traceId, authorization);
            }
        }

        return offset + chunk;
    }

    private void decodeReplyMessage(
        A2aClient client,
        long traceId,
        long authorization,
        int flags,
        OctetsFW extension,
        OctetsFW payload)
    {
        final int size = payload != null ? payload.sizeof() : 0;
        final int deferred = hasInit(flags) ? eventOf(client.replyEvent, extension) : 0;

        if (deferred > 0)
        {
            client.onReplyKnownLength(traceId, authorization, size + deferred);
        }

        if (size > 0 && client.stageReply(traceId, authorization, payload))
        {
            if (client.replyDecoder == decodeReplyStream)
            {
                client.flushReply(traceId, authorization);
            }
            else if (!hasFin(flags) && client.encodeSlotOffset == encodePool.slotCapacity())
            {
                client.onReplyTooLarge(traceId, authorization);
            }
        }
    }

    private void decodeReplyStream(
        A2aClient client,
        long traceId,
        long authorization,
        int flags,
        OctetsFW extension,
        OctetsFW payload)
    {
        final int size = payload != null ? payload.sizeof() : 0;

        if (size > 0 && client.stageReply(traceId, authorization, payload))
        {
            client.flushReply(traceId, authorization);
        }
    }

    private void decodeReplyEvent(
        A2aClient client,
        long traceId,
        long authorization,
        int flags,
        OctetsFW extension,
        OctetsFW payload)
    {
        if (hasInit(flags))
        {
            client.producer.doKafkaData(traceId, authorization, flags, eventOf(client.replyEvent, extension), payload);
        }
        else
        {
            client.producer.doKafkaData(traceId, authorization, flags, 0, payload);
        }

        client.replyDecoder = hasFin(flags) ? decodeReplyEvent : decodeReplyFragment;
    }

    private void decodeReplyFragment(
        A2aClient client,
        long traceId,
        long authorization,
        int flags,
        OctetsFW extension,
        OctetsFW payload)
    {
        client.producer.doKafkaData(traceId, authorization, flags, 0, payload);

        client.replyDecoder = hasFin(flags) ? decodeReplyEvent : decodeReplyFragment;
    }

    private void decodeReplyIgnore(
        A2aClient client,
        long traceId,
        long authorization,
        int flags,
        OctetsFW extension,
        OctetsFW payload)
    {
        client.replyAck = client.replySeq;
    }

    private int eventOf(
        KafkaA2aEventHeaders event,
        OctetsFW extension)
    {
        final ExtensionFW dataEx = extension.get(extensionRO::tryWrap);
        final A2aDataExFW a2aDataEx = dataEx != null && dataEx.typeId() == a2aTypeId
            ? extension.get(a2aDataExRO::tryWrap)
            : null;

        event.wrap(a2aDataEx);

        int deferred = 0;

        if (a2aDataEx != null)
        {
            switch (a2aDataEx.kind())
            {
            case A2aDataExFW.KIND_TASK:
                deferred = a2aDataEx.task().deferred();
                break;
            case A2aDataExFW.KIND_MESSAGE:
                deferred = a2aDataEx.message().deferred();
                break;
            case A2aDataExFW.KIND_STATUS_UPDATE:
                deferred = a2aDataEx.statusUpdate().deferred();
                break;
            case A2aDataExFW.KIND_ARTIFACT_UPDATE:
                deferred = a2aDataEx.artifactUpdate().deferred();
                break;
            default:
                break;
            }
        }

        return deferred;
    }

    private void onKafkaStreamInitializationSignal(
        long bindingId,
        int signalId)
    {
        assert signalId == SIGNAL_INITIATE_KAFKA_STREAM;

        reconnects.remove(bindingId);

        final long traceId = supplyTraceId.getAsLong();

        servers.stream()
            .filter(s -> s.originId == bindingId)
            .forEach(s -> s.initiate(traceId));

        feeds.stream()
            .filter(f -> f.originId == bindingId)
            .forEach(s -> s.initiate(traceId));
    }

    private MessageConsumer newStream(
        MessageConsumer sender,
        long originId,
        long routedId,
        long redirectedId,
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
            .redirectedId(redirectedId)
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
        final DataFW.Builder builder = dataRW.wrap(writeBuffer, 0, writeBuffer.capacity())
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
            .reserved(reserved);

        if (buffer != null)
        {
            builder.payload(buffer, offset, length);
        }
        else
        {
            builder.payload((OctetsFW) null);
        }

        final DataFW data = builder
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
