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
import static java.util.concurrent.TimeUnit.SECONDS;
import static java.util.stream.Collectors.toList;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;
import java.util.function.LongUnaryOperator;

import org.agrona.collections.Long2LongHashMap;
import org.agrona.collections.Long2ObjectHashMap;

import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aConditionConfig;
import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aCorrelationConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.KafkaA2aConfiguration;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.config.KafkaA2aBindingConfig;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.config.KafkaA2aModel;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.config.KafkaA2aRouteConfig;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.credentials.KafkaA2aCredentialsProtectionFactory;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.KafkaAckMode;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.A2aAbortExFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.A2aBeginExFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.A2aDataExFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.A2aErrorResetExFW;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.A2aPushNotificationBeginExFW;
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
import io.aklivity.zilla.runtime.engine.guard.GuardHandler.LongCompletionCallback;
import io.aklivity.zilla.runtime.engine.model.ModelStatus;

public final class KafkaA2aRemoteServerFactory implements BindingHandler
{
    private static final String A2A_TYPE_NAME = "a2a";
    private static final String KAFKA_TYPE_NAME = "kafka";
    private static final List<String> UNFILTERED = Collections.singletonList(null);
    private static final String OPERATION_SEND_MESSAGE = "SendMessage";
    private static final String OPERATION_SEND_STREAMING_MESSAGE = "SendStreamingMessage";
    private static final String OPERATION_SUBSCRIBE_TO_TASK = "SubscribeToTask";
    private static final String HEADER_NAME_ZILLA_STATUS = "zilla:status";
    private static final String HEADER_NAME_ZILLA_MESSAGE = "zilla:message";
    private static final String STATUS_OK = "0";
    private static final String OPERATION_GET_TASK = "GetTask";
    private static final String OPERATION_CANCEL_TASK = "CancelTask";
    private static final String OPERATION_LIST_TASKS = "ListTasks";
    private static final String OPERATION_CREATE_TASK_PUSH_NOTIFICATION_CONFIG = "CreateTaskPushNotificationConfig";
    private static final String OPERATION_DELETE_TASK_PUSH_NOTIFICATION_CONFIG = "DeleteTaskPushNotificationConfig";
    private static final String OPERATION_GET_AGENT_CARD = "GetAgentCard";
    private static final String OPERATION_GET_EXTENDED_AGENT_CARD = "GetExtendedAgentCard";

    private static final int PUSH_NOT_SUPPORTED_EX_CAPACITY = 128;

    private static final int SIGNAL_INITIATE_KAFKA_STREAM = 1;
    private static final int SIGNAL_RECONNECT_KAFKA_STREAM = 2;
    private static final int RECONNECT_BACKOFF_MILLIS = 50;
    private static final int RECONNECT_ATTEMPT_MAX = 16;

    private final OctetsFW emptyRO = new OctetsFW().wrap(new UnsafeBufferEx(0L, 0), 0, 0);

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final WindowFW windowRO = new WindowFW();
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
    private final KafkaRequestDecoder decodeRequestAuthorizing = this::decodeRequestAuthorizing;
    private final KafkaRequestDecoder decodeRequestAuthorized = this::decodeRequestAuthorized;
    private final KafkaRequestDecoder decodeInvalidRequest = this::decodeInvalidRequest;
    private final KafkaRequestDecoder decodeUnauthorizedRequest = this::decodeUnauthorizedRequest;
    private final KafkaRequestDecoder decodeUnsupportedRequest = this::decodeUnsupportedRequest;
    private final KafkaRequestDecoder decodeRequestModel = this::decodeRequestModel;
    private final KafkaRequestDecoder decodeRequestSuspended = this::decodeRequestSuspended;
    private final KafkaRequestDecoder decodeRequestStaged = this::decodeRequestStaged;
    private final KafkaRequestDecoder decodeIgnore = this::decodeIgnore;

    private final A2aReplyDecoder decodeReplyMessage = this::decodeReplyMessage;
    private final A2aReplyDecoder decodeReplyStream = this::decodeReplyStream;
    private final A2aReplyDecoder decodeReplyEvent = this::decodeReplyEvent;
    private final A2aReplyDecoder decodeReplyFragment = this::decodeReplyFragment;
    private final A2aReplyDecoder decodeReplyStaged = this::decodeReplyStaged;
    private final A2aReplyDecoder decodeReplyIgnore = this::decodeReplyIgnore;

    private final A2aResetExFW pushNotSupportedEx;
    private final Long2ObjectHashMap<KafkaA2aBindingConfig> bindings;
    private final Long2LongHashMap reconnects;
    private final List<KafkaRemoteServer> servers;
    private final BufferPool decodePool;
    private final BufferPool encodePool;
    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx extBuffer;
    private final MutableDirectBufferEx modelBuffer;
    private final MutableDirectBufferEx relayBuffer;
    private final BindingHandler streamFactory;
    private final LongUnaryOperator supplyInitialId;
    private final LongUnaryOperator supplyReplyId;
    private final LongSupplier supplyTraceId;
    private final EngineContext context;
    private final KafkaA2aCredentialsProtectionFactory protection;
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
        this.modelBuffer = context.writeBuffer("model");
        this.relayBuffer = context.writeBuffer("relay");
        this.streamFactory = context.streamFactory();
        this.supplyInitialId = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.supplyTraceId = context::supplyTraceId;
        this.signaler = context.signaler();
        this.clock = context.clock();
        this.context = context;
        this.protection = new KafkaA2aCredentialsProtectionFactory();
        this.bindings = new Long2ObjectHashMap<>();
        this.reconnects = new Long2LongHashMap(NO_CANCEL_ID);
        this.servers = new ArrayList<>();
        this.a2aTypeId = context.supplyTypeId(A2A_TYPE_NAME);
        this.kafkaTypeId = context.supplyTypeId(KAFKA_TYPE_NAME);
        this.pushNotSupportedEx = new A2aResetExFW.Builder()
            .wrap(new UnsafeBufferEx(new byte[PUSH_NOT_SUPPORTED_EX_CAPACITY]), 0, PUSH_NOT_SUPPORTED_EX_CAPACITY)
            .typeId(a2aTypeId)
            .error(e -> e.code(KafkaA2aError.PUSH_NOT_SUPPORTED_CODE).message(KafkaA2aError.PUSH_NOT_SUPPORTED_MESSAGE))
            .build();
        this.groupIdFormat = config.groupIdFormat();
        this.reconnectDelay = config.streamReconnectDelay();
    }

    public void attach(
        BindingConfig binding)
    {
        final KafkaA2aBindingConfig newBinding = new KafkaA2aBindingConfig(binding, context, protection);
        bindings.put(binding.id, newBinding);

        final String groupId = String.format(groupIdFormat, context.supplyNamespace(binding.id), binding.name);

        newBinding.routes.forEach(r ->
            r.when.forEach(c ->
                servers.add(new KafkaRemoteServer(newBinding, r, c, groupId))));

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
        final BeginFW begin = beginRO.wrap(buffer, index, index + length);
        final KafkaA2aBindingConfig binding = bindings.get(begin.routedId());
        final OctetsFW extension = begin.extension();
        final ExtensionFW beginEx = extension.get(extensionRO::tryWrap);
        final A2aBeginExFW a2aBeginEx = beginEx != null && beginEx.typeId() == a2aTypeId
            ? extension.get(a2aBeginExRO::tryWrap)
            : null;

        MessageConsumer newStream = null;

        if (binding != null && a2aBeginEx != null && a2aBeginEx.kind() == A2aBeginExFW.KIND_PUSH_NOTIFICATION)
        {
            final A2aPushNotificationBeginExFW pushNotification = a2aBeginEx.pushNotification();

            newStream = new A2aPushServer(binding, sender, begin.originId(), begin.routedId(), begin.streamId(),
                begin.authorization(), pushNotification.agent().asString(), pushNotification.taskId().asString(),
                pushNotification.correlationId().asString())::onA2aMessage;
        }

        return newStream;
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
        private final LongCompletionCallback entryCompletion = new LongCompletionCallback()
        {
            @Override
            public void completed(
                long contextId,
                long session)
            {
                onEntryAuthorized(contextId, session);
            }

            @Override
            public void failed(
                long contextId,
                Throwable ex)
            {
                onEntryAuthorized(contextId, GuardHandler.NOT_AUTHORIZED);
            }
        };
        private final String topic;
        private final String groupId;
        private final KafkaA2aBindingConfig binding;
        private final KafkaA2aRouteConfig route;
        private final long originId;
        private final long routedId;
        private final long exitId;
        private long initialId;
        private long replyId;
        private long authorization;
        private long entrySessionId = GuardHandler.NOT_AUTHORIZED;
        private long entryContextId;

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
            this.acks = binding.entryAckMode;
            this.helper = new KafkaA2aFetchHeaderHelper(correlation);
            this.filters = filters(correlation, condition);
            this.topic = condition.topic;
            this.groupId = groupId;
            this.requests = new ArrayDeque<>();
            this.streams = new HashMap<>();
            this.decoder = decodeRecord;
        }

        private void initiate(
            long traceId)
        {
            if (binding.entryGuard == null)
            {
                authorization = 0L;
                doKafkaBegin(traceId, authorization, 0L);
            }
            else
            {
                entryContextId = initialId;
                binding.authorizeEntry(traceId, entryContextId, entryCompletion);
            }
        }

        private void onEntryAuthorized(
            long contextId,
            long session)
        {
            final long traceId = supplyTraceId.getAsLong();
            final boolean authorized = (session & GuardHandler.MASK_AUTHORIZED) != 0L;

            if (contextId == entryContextId && authorized)
            {
                entrySessionId = session;
                authorization = session;
                doKafkaBegin(traceId, authorization, 0L);
            }
            else
            {
                if (authorized)
                {
                    binding.deauthorizeEntry(session);
                }

                if (contextId == entryContextId)
                {
                    entryContextId = 0L;
                    scheduleReconnect();
                }
            }
        }

        private void cleanupEntrySession()
        {
            if ((entrySessionId & GuardHandler.MASK_AUTHORIZED) != 0L)
            {
                binding.deauthorizeEntry(entrySessionId);
            }

            entrySessionId = GuardHandler.NOT_AUTHORIZED;
            entryContextId = 0L;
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

        private void reconnect(
            long traceId,
            long authorization)
        {
            cleanup(traceId, authorization);
            scheduleReconnect();
        }

        private void scheduleReconnect()
        {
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
            cleanupEntrySession();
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
                helper.replyTo, helper.correlationId, helper.credentials, helper.pushId,
                helper.partitionId, helper.partitionOffset, size + helper.deferred);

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

            if (stream != null)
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
        private final byte[] credentials;
        private final String pushId;
        private final int partitionId;
        private final long partitionOffset;
        private final int contentLength;
        private final long originId;
        private final long routedId;

        private MessageConsumer a2a;
        private long sessionId = GuardHandler.NOT_AUTHORIZED;
        private KafkaProducer producer;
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

        private final KafkaA2aModel requestModel;
        private final KafkaA2aModel replyModel;
        private int bodySlot = NO_SLOT;
        private int bodyLength;
        private int bodySent;
        private final Deque<StagedEvent> stagedEvents;
        private final LongCompletionCallback authorizeCompletion = new LongCompletionCallback()
        {
            @Override
            public void completed(
                long contextId,
                long session)
            {
                onAuthorized(session);
            }

            @Override
            public void failed(
                long contextId,
                Throwable ex)
            {
                onAuthorized(GuardHandler.NOT_AUTHORIZED);
            }
        };
        private KafkaA2aRecord stagingRecord;
        private StagedEvent transforming;
        private StagedEvent producing;
        private int stagedLength;
        private int producingLength;
        private int producingProduced;

        private A2aClient(
            KafkaRemoteServer server,
            String operation,
            String agent,
            String extensions,
            String taskId,
            String replyTo,
            String correlationId,
            byte[] credentials,
            String pushId,
            int partitionId,
            long partitionOffset,
            int contentLength)
        {
            this.server = server;
            this.operation = operation;
            this.agent = agent;
            this.extensions = extensions;
            this.taskId = taskId;
            this.replyTo = replyTo;
            this.correlationId = correlationId;
            this.credentials = credentials;
            this.pushId = pushId;
            this.partitionId = partitionId;
            this.partitionOffset = partitionOffset;
            this.contentLength = contentLength;
            this.remaining = contentLength;
            this.replyDecoder = decodeReplyMessage;
            this.originId = server.originId;
            this.routedId = server.exitId;
            this.requestModel = KafkaA2aModel.decoder(server.binding.requestsModel, modelBuffer, this::onRequestResumed);
            this.replyModel = KafkaA2aModel.encoder(server.binding.repliesModel, modelBuffer, this::onReplyResumed);
            this.stagedEvents = new ArrayDeque<>();
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
        }

        private void authorize(
            long traceId,
            long authorization)
        {
            if (server.binding.guard == null)
            {
                server.decoder = server.route.authorized(authorization) ? decodeRequestAuthorized : decodeUnauthorizedRequest;
            }
            else
            {
                final String token = server.binding.token(credentials);

                if (token != null)
                {
                    server.decoder = decodeRequestAuthorizing;
                    server.binding.authorize(traceId, initialId, token, authorizeCompletion);
                }
                else
                {
                    server.decoder = decodeUnauthorizedRequest;
                }
            }
        }

        private void onAuthorized(
            long session)
        {
            final long traceId = supplyTraceId.getAsLong();

            if (server.requests.peekFirst() == this && server.decoder == decodeRequestAuthorizing)
            {
                sessionId = session;

                final boolean authorized = (session & GuardHandler.MASK_AUTHORIZED) != 0L && server.route.authorized(session);

                if (!authorized)
                {
                    deauthorizeSession();
                }

                server.decoder = authorized ? decodeRequestAuthorized : decodeUnauthorizedRequest;
                server.flushRequests(traceId, server.authorization);
            }
            else if ((session & GuardHandler.MASK_AUTHORIZED) != 0L)
            {
                server.binding.deauthorize(session);
            }
        }

        private int a2aContentLength()
        {
            return requestModel.active() ? bodyLength : contentLength;
        }

        private boolean transformsRequest()
        {
            return requestModel.active() && contentLength > 0;
        }

        private boolean stageRequest(
            DirectBufferEx buffer,
            int offset,
            int length)
        {
            if (bodySlot == NO_SLOT)
            {
                bodySlot = decodePool.acquire(initialId);
            }

            final boolean staged = bodySlot != NO_SLOT &&
                bodyLength + length <= decodePool.slotCapacity() &&
                length <= relayBuffer.capacity();

            if (staged)
            {
                relayBuffer.putBytes(0, buffer, offset, length);
                decodePool.buffer(bodySlot).putBytes(bodyLength, relayBuffer, 0, length);
                bodyLength += length;
            }

            return staged;
        }

        private void transformRequest(
            long traceId,
            long authorization)
        {
            final ModelStatus status = requestModel.transform(traceId, server.binding.id, a2aAuthorization(authorization),
                decodePool.buffer(bodySlot), 0, bodyLength);

            onRequestTransformed(traceId, authorization, status);
        }

        private void onRequestResumed()
        {
            final long traceId = supplyTraceId.getAsLong();

            onRequestTransformed(traceId, server.authorization,
                requestModel.resume(traceId, server.binding.id, a2aAuthorization(server.authorization)));
            server.flushRequests(traceId, server.authorization);
        }

        private void onRequestTransformed(
            long traceId,
            long authorization,
            ModelStatus status)
        {
            if (status == ModelStatus.SUSPENDED)
            {
                server.decoder = decodeRequestSuspended;
            }
            else if (status == ModelStatus.COMPLETE && requestModel.produced() <= decodePool.slotCapacity())
            {
                decodePool.buffer(bodySlot).putBytes(0, requestModel.buffer(), 0, requestModel.produced());
                bodyLength = requestModel.produced();
                server.decoder = decodeRequestStaged;
                doA2aBegin(traceId, authorization);
            }
            else
            {
                cleanupBodySlot();
                server.decoder = decodeInvalidRequest;
            }
        }

        private void flushRequestBody(
            long traceId,
            long authorization)
        {
            final int chunk = Math.min(bodyLength - bodySent, initialCredit());

            if (chunk > 0 || bodyLength == 0)
            {
                final int flags = (bodySent == 0 ? INIT : NONE) | (bodySent + chunk == bodyLength ? FIN : NONE);

                doA2aData(traceId, authorization, flags, decodePool.buffer(bodySlot), bodySent, chunk);
                bodySent += chunk;
            }
        }

        private void cleanupBodySlot()
        {
            if (bodySlot != NO_SLOT)
            {
                decodePool.release(bodySlot);
                bodySlot = NO_SLOT;
                bodyLength = 0;
                bodySent = 0;
            }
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
            return OPERATION_SEND_STREAMING_MESSAGE.equals(operation) || OPERATION_SUBSCRIBE_TO_TASK.equals(operation);
        }

        private boolean requiresTaskId()
        {
            return OPERATION_GET_TASK.equals(operation) || OPERATION_CANCEL_TASK.equals(operation) ||
                OPERATION_SUBSCRIBE_TO_TASK.equals(operation) || requiresPush();
        }

        private boolean requiresPush()
        {
            return OPERATION_CREATE_TASK_PUSH_NOTIFICATION_CONFIG.equals(operation) ||
                OPERATION_DELETE_TASK_PUSH_NOTIFICATION_CONFIG.equals(operation);
        }

        private boolean pushing()
        {
            return pushId != null;
        }

        private boolean pushUnsupported()
        {
            return pushing() && !server.binding.pushed();
        }

        private boolean requestable()
        {
            return OPERATION_SEND_MESSAGE.equals(operation) || OPERATION_SEND_STREAMING_MESSAGE.equals(operation) ||
                OPERATION_LIST_TASKS.equals(operation) || OPERATION_GET_AGENT_CARD.equals(operation) ||
                OPERATION_GET_EXTENDED_AGENT_CARD.equals(operation) ||
                requiresTaskId() && taskId != null && (!requiresPush() || pushing());
        }

        private boolean invalid()
        {
            return operation == null || requiresTaskId() && taskId == null || requiresPush() && !pushing();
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
                    .contentLength(a2aContentLength()));
            }
            else if (OPERATION_CANCEL_TASK.equals(operation))
            {
                beginExRW.cancelTask(t -> t
                    .agent(agent)
                    .extensions(extensions)
                    .taskId(taskId)
                    .contentLength(a2aContentLength()));
            }
            else if (OPERATION_LIST_TASKS.equals(operation))
            {
                beginExRW.listTasks(t -> t
                    .agent(agent)
                    .extensions(extensions)
                    .contentLength(a2aContentLength()));
            }
            else if (OPERATION_CREATE_TASK_PUSH_NOTIFICATION_CONFIG.equals(operation))
            {
                beginExRW.createTaskPushNotificationConfig(t -> t
                    .agent(agent)
                    .extensions(extensions)
                    .taskId(taskId)
                    .contentLength(a2aContentLength())
                    .replyTo(server.binding.qname)
                    .correlationId(pushId));
            }
            else if (OPERATION_DELETE_TASK_PUSH_NOTIFICATION_CONFIG.equals(operation))
            {
                beginExRW.deleteTaskPushNotificationConfig(t -> t
                    .agent(agent)
                    .extensions(extensions)
                    .taskId(taskId)
                    .contentLength(a2aContentLength())
                    .replyTo(server.binding.qname)
                    .correlationId(pushId));
            }
            else if (OPERATION_SUBSCRIBE_TO_TASK.equals(operation))
            {
                beginExRW.subscribeToTask(t -> t
                    .agent(agent)
                    .extensions(extensions)
                    .taskId(taskId)
                    .contentLength(a2aContentLength()));
            }
            else if (OPERATION_GET_AGENT_CARD.equals(operation))
            {
                beginExRW.getAgentCard(c -> c
                    .agent(agent));
            }
            else if (OPERATION_GET_EXTENDED_AGENT_CARD.equals(operation))
            {
                beginExRW.getExtendedAgentCard(c -> c
                    .agent(agent)
                    .extensions(extensions));
            }
            else if (OPERATION_SEND_STREAMING_MESSAGE.equals(operation))
            {
                beginExRW.sendStreamingMessage(m -> m
                    .agent(agent)
                    .extensions(extensions)
                    .contentLength(a2aContentLength())
                    .replyTo(pushId != null ? server.binding.qname : null)
                    .correlationId(pushId));
            }
            else
            {
                beginExRW.sendMessage(m -> m
                    .agent(agent)
                    .extensions(extensions)
                    .contentLength(a2aContentLength())
                    .replyTo(pushId != null ? server.binding.qname : null)
                    .correlationId(pushId));
            }

            final A2aBeginExFW beginEx = beginExRW.build();

            a2a = newStream(this::onA2aMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                initialMax, traceId, a2aAuthorization(authorization), 0L, beginEx);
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
            if (a2a != null && !StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doReset(a2a, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, a2aAuthorization(authorization), emptyRO);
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
            cleanupEvents();
            cleanupBodySlot();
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

            if (streaming())
            {
                replyDecoder = replyModel.active() ? decodeReplyStaged : decodeReplyEvent;
                producer = new KafkaProducer(this);
                producer.doKafkaBegin(traceId, authorization);
                doA2aEnd(traceId, authorization);

                if (replyModel.active())
                {
                    replyMax = encodePool.slotCapacity();
                    doA2aWindow(traceId, authorization);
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
            final boolean midRecord = replyDecoder == decodeReplyStream || replyDecoder == decodeReplyFragment ||
                producing != null;

            cleanupEncodeSlot();
            cleanupEvents();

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
            if (replyDecoder == decodeReplyStaged)
            {
                producer.flushKafkaNotification(traceId, authorization);
                pumpEvents(traceId, authorization);
            }
            else if ((replyDecoder == decodeReplyEvent || replyDecoder == decodeReplyFragment) &&
                !StreamState.replyClosed(state))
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

            if (streaming() && replyModel.active())
            {
                pumpEvents(traceId, authorization);
            }
            else if (streaming())
            {
                deauthorizeSession();
                doKafkaMarker(traceId, authorization, STATUS_OK, null);
            }
            else if (producer == null)
            {
                transformReply(traceId, authorization);
            }
            else
            {
                deauthorizeSession();
            }
        }

        private void transformReply(
            long traceId,
            long authorization)
        {
            final ModelStatus status = replyModel.active() && encodeSlotOffset > 0
                ? replyModel.transform(traceId, server.binding.id, a2aAuthorization(authorization),
                    encodePool.buffer(encodeSlot), 0, encodeSlotOffset)
                : ModelStatus.COMPLETE;

            onReplyTransformed(traceId, authorization, status);
        }

        private void onReplyResumed()
        {
            if (streaming())
            {
                onNotificationResumed();
            }
            else
            {
                onReplyResumedWhole();
            }
        }

        private void onReplyResumedWhole()
        {
            final long traceId = supplyTraceId.getAsLong();

            onReplyTransformed(traceId, server.authorization,
                replyModel.resume(traceId, server.binding.id, a2aAuthorization(server.authorization)));
        }

        private void onReplyTransformed(
            long traceId,
            long authorization,
            ModelStatus status)
        {
            if (status != ModelStatus.SUSPENDED)
            {
                deauthorizeSession();

                final boolean encoded = status == ModelStatus.COMPLETE && replaceEncodeSlot();

                if (encoded)
                {
                    producer = new KafkaProducer(this);
                    producer.doKafkaBegin(traceId, authorization);
                }
                else
                {
                    onReplyRejected(traceId, authorization);
                }
            }
        }

        private void beginStagedEvent(
            OctetsFW extension)
        {
            notificationOf(replyEvent, extension);

            stagingRecord = replyEvent.headers(new KafkaA2aRecord(correlationId)
                .header(server.correlation.correlationId, correlationId));
        }

        private void stageNotification(
            long traceId,
            long authorization,
            int flags,
            OctetsFW payload)
        {
            final int size = payload != null ? payload.sizeof() : 0;
            final boolean staged = size == 0 || stageReply(traceId, authorization, payload);

            if (staged && hasFin(flags))
            {
                final int length = encodeSlotOffset - stagedLength;

                stagedEvents.addLast(new StagedEvent(stagingRecord, length));
                stagedLength += length;
                stagingRecord = null;

                pumpEvents(traceId, authorization);
            }
            else if (staged && encodeSlotOffset == encodePool.slotCapacity() && stagedLength == 0)
            {
                onReplyTooLarge(traceId, authorization);
            }
        }

        private void pumpEvents(
            long traceId,
            long authorization)
        {
            while (replyDecoder == decodeReplyStaged && transforming == null && producing == null && !stagedEvents.isEmpty())
            {
                transforming = stagedEvents.removeFirst();

                final ModelStatus status = transforming.length > 0
                    ? replyModel.transform(traceId, server.binding.id, a2aAuthorization(authorization),
                        encodePool.buffer(encodeSlot), 0, transforming.length)
                    : ModelStatus.COMPLETE;

                onNotificationTransformed(traceId, authorization, status);
            }

            if (replyDecoder == decodeReplyStaged && transforming == null && producing == null && stagedEvents.isEmpty() &&
                StreamState.replyClosed(state))
            {
                deauthorizeSession();
                doKafkaMarker(traceId, authorization, STATUS_OK, null);
            }
        }

        private void onNotificationResumed()
        {
            if (transforming != null)
            {
                final long traceId = supplyTraceId.getAsLong();

                onNotificationTransformed(traceId, server.authorization,
                    replyModel.resume(traceId, server.binding.id, a2aAuthorization(server.authorization)));
                pumpEvents(traceId, server.authorization);
            }
        }

        private void onNotificationTransformed(
            long traceId,
            long authorization,
            ModelStatus status)
        {
            if (status == ModelStatus.COMPLETE)
            {
                producing = transforming;
                transforming = null;
                producingLength = producing.length > 0 ? replyModel.produced() : 0;
                producingProduced = 0;

                if (producing.length > 0)
                {
                    consumeEncodeSlot(producing.length);
                    stagedLength -= producing.length;
                }

                ackStagedEvents(traceId, authorization);
                producer.flushKafkaNotification(traceId, authorization);
            }
            else if (status == ModelStatus.REJECTED)
            {
                transforming = null;
                onReplyRejected(traceId, authorization);
                doA2aReset(traceId, authorization);
                doA2aAbort(traceId, authorization);
                deauthorizeSession();
            }
        }

        private void ackStagedEvents(
            long traceId,
            long authorization)
        {
            final long consumed = replySeq - encodeSlotOffset;

            if (!StreamState.replyClosed(state) && consumed > replyAck)
            {
                replyAck = consumed;
                doA2aWindow(traceId, authorization);
            }
        }

        private void cleanupEvents()
        {
            stagedEvents.clear();
            stagingRecord = null;
            transforming = null;
            producing = null;
            stagedLength = 0;
            producingLength = 0;
            producingProduced = 0;
        }

        private boolean replaceEncodeSlot()
        {
            final boolean replaced = !replyModel.active() || encodeSlotOffset == 0 ||
                replyModel.produced() <= encodePool.slotCapacity();

            if (replaced && replyModel.active() && encodeSlotOffset > 0)
            {
                encodePool.buffer(encodeSlot).putBytes(0, replyModel.buffer(), 0, replyModel.produced());
                encodeSlotOffset = replyModel.produced();
            }

            return replaced;
        }

        private void onReplyRejected(
            long traceId,
            long authorization)
        {
            doKafkaStatus(traceId, authorization, KafkaA2aError.INTERNAL_ERROR_CODE, KafkaA2aError.INTERNAL_ERROR_MESSAGE);
            server.onRequestFailed(this, traceId, authorization);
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

            kafka = newStream(this::onKafkaMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                initialMax, traceId, authorization, 0L, beginEx);
        }

        private Flyweight produceDataEx(
            int deferred)
        {
            return produceDataEx(delegate.replyEvent.headers(new KafkaA2aRecord(delegate.correlationId)
                .header(delegate.server.correlation.correlationId, delegate.correlationId)), deferred);
        }

        private Flyweight produceDataEx(
            KafkaA2aRecord record,
            int deferred)
        {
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

        private void flushKafkaNotification(
            long traceId,
            long authorization)
        {
            int available = initialMax - (int) (initialSeq - initialAck);
            int chunk = Math.min(delegate.producingLength - delegate.producingProduced, Math.max(available - initialPad, 0));

            while (delegate.producing != null &&
                StreamState.initialOpened(state) &&
                !StreamState.initialClosing(state) &&
                (chunk > 0 || delegate.producingLength == 0 && available >= initialPad))
            {
                final boolean first = delegate.producingProduced == 0;
                final boolean last = delegate.producingProduced + chunk == delegate.producingLength;
                final int flags = (first ? INIT : NONE) | (last ? FIN : NONE);
                final Flyweight extension = first
                    ? produceDataEx(delegate.producing.record, delegate.producingLength - chunk)
                    : emptyRO;
                final int reserved = chunk + initialPad;

                doData(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, flags, initialBud, reserved,
                    chunk > 0 ? delegate.replyModel.buffer() : null, delegate.producingProduced, chunk, extension);

                initialSeq += reserved;
                delegate.producingProduced += chunk;

                assert initialSeq <= initialAck + initialMax;

                if (last)
                {
                    delegate.producing = null;
                }

                available = initialMax - (int) (initialSeq - initialAck);
                chunk = Math.min(delegate.producingLength - delegate.producingProduced, Math.max(available - initialPad, 0));
            }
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

            if (markerStatus != null)
            {
                flushKafkaMarker(traceId, authorization);
            }
            else if (delegate.streaming())
            {
                delegate.onProduceWindow(traceId, authorization);
            }
            else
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

    private static final class StagedEvent
    {
        private final KafkaA2aRecord record;
        private final int length;

        private StagedEvent(
            KafkaA2aRecord record,
            int length)
        {
            this.record = record;
            this.length = length;
        }
    }

    private final class A2aPushServer
    {
        private final KafkaA2aBindingConfig binding;
        private final MessageConsumer sender;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final long authorization;
        private final String agent;
        private final String taskId;
        private final String pushId;
        private final KafkaA2aEventHeaders eventHeaders;
        private final KafkaA2aModel notificationModel;

        private KafkaNotificationProducer producer;
        private byte[] credentials;
        private Flyweight refusalEx;
        private int state;
        private int notificationSlot = NO_SLOT;
        private int notificationSlotOffset;
        private int notificationLength;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private A2aPushServer(
            KafkaA2aBindingConfig binding,
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long authorization,
            String agent,
            String taskId,
            String pushId)
        {
            this.binding = binding;
            this.sender = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.authorization = authorization;
            this.agent = agent;
            this.taskId = taskId;
            this.pushId = pushId;
            this.eventHeaders = new KafkaA2aEventHeaders();
            this.notificationModel = KafkaA2aModel.encoder(binding.notificationsModel, modelBuffer, this::onNotificationResumed);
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

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge >= initialAck;

            initialSeq = sequence;
            initialAck = acknowledge;
            initialMax = encodePool.slotCapacity();
            state = StreamState.openingInitial(state);

            if (!binding.pushed())
            {
                refusalEx = pushNotSupportedEx;
            }
            else
            {
                credentials = binding.notificationsCredentials(authorization);

                if (binding.notificationsGuard != null &&
                    ((authorization & GuardHandler.MASK_AUTHORIZED) == 0L || credentials == null))
                {
                    refusalEx = emptyRO;
                }
            }

            doA2aBegin(traceId);
            doA2aWindow(traceId);
        }

        private void onA2aData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final int flags = data.flags();
            final int reserved = data.reserved();
            final OctetsFW payload = data.payload();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence + reserved;

            assert initialAck <= initialSeq;

            if (refusalEx != null)
            {
                doA2aReset(traceId, refusalEx);
            }
            else if (initialSeq > initialAck + initialMax)
            {
                doA2aReset(traceId, emptyRO);
            }
            else
            {
                if (hasInit(flags))
                {
                    notificationOf(eventHeaders, data.extension());
                }

                if (payload == null || payload.sizeof() == 0 || stageNotification(payload))
                {
                    if (hasFin(flags))
                    {
                        transformNotification(traceId);
                    }
                    else if (notificationSlotOffset == encodePool.slotCapacity())
                    {
                        doA2aReset(traceId, emptyRO);
                    }
                }
                else
                {
                    doA2aReset(traceId, emptyRO);
                }
            }
        }

        private void transformNotification(
            long traceId)
        {
            final ModelStatus status = notificationModel.active() && notificationSlotOffset > 0
                ? notificationModel.transform(traceId, binding.id, authorization, encodePool.buffer(notificationSlot), 0,
                    notificationSlotOffset)
                : ModelStatus.COMPLETE;

            onNotificationTransformed(traceId, status);
        }

        private void onNotificationResumed()
        {
            final long traceId = supplyTraceId.getAsLong();

            onNotificationTransformed(traceId, notificationModel.resume(traceId, binding.id, authorization));
        }

        private void onNotificationTransformed(
            long traceId,
            ModelStatus status)
        {
            if (status != ModelStatus.SUSPENDED)
            {
                final boolean encoded = status == ModelStatus.COMPLETE && replaceNotificationSlot();

                if (encoded)
                {
                    notificationLength = notificationSlotOffset;
                    producer = new KafkaNotificationProducer(this);
                    producer.doKafkaBegin(traceId);
                }
                else
                {
                    cleanupNotificationSlot();
                    onNotificationFailed(traceId);
                }
            }
        }

        private boolean replaceNotificationSlot()
        {
            final boolean replaced = !notificationModel.active() || notificationSlotOffset == 0 ||
                notificationModel.produced() <= encodePool.slotCapacity();

            if (replaced && notificationModel.active() && notificationSlotOffset > 0)
            {
                encodePool.buffer(notificationSlot).putBytes(0, notificationModel.buffer(), 0, notificationModel.produced());
                notificationSlotOffset = notificationModel.produced();
            }

            return replaced;
        }

        private boolean stageNotification(
            OctetsFW payload)
        {
            final int size = payload.sizeof();

            if (notificationSlot == NO_SLOT)
            {
                notificationSlot = encodePool.acquire(initialId);
            }

            final boolean staged = notificationSlot != NO_SLOT && notificationSlotOffset + size <= encodePool.slotCapacity();

            if (staged)
            {
                encodePool.buffer(notificationSlot).putBytes(notificationSlotOffset, payload.buffer(), payload.offset(), size);
                notificationSlotOffset += size;
            }

            return staged;
        }

        private void consumeNotificationSlot(
            int length)
        {
            final int remaining = notificationSlotOffset - length;

            if (remaining > 0)
            {
                final MutableDirectBufferEx buffer = encodePool.buffer(notificationSlot);
                buffer.putBytes(0, buffer, length, remaining);
            }

            notificationSlotOffset = remaining;
        }

        private void cleanupNotificationSlot()
        {
            if (notificationSlot != NO_SLOT)
            {
                encodePool.release(notificationSlot);
                notificationSlot = NO_SLOT;
                notificationSlotOffset = 0;
            }
        }

        private void onNotificationProduced(
            long traceId)
        {
            cleanupNotificationSlot();

            initialAck = initialSeq;
            doA2aWindow(traceId);
            doA2aEnd(traceId);
        }

        private void onNotificationFailed(
            long traceId)
        {
            doA2aReset(traceId, emptyRO);
        }

        private void onA2aEnd(
            EndFW end)
        {
            final long sequence = end.sequence();

            assert sequence >= initialSeq;

            initialSeq = sequence;
            state = StreamState.closeInitial(state);

            assert initialAck <= initialSeq;
        }

        private void onA2aAbort(
            AbortFW abort)
        {
            final long sequence = abort.sequence();
            final long traceId = abort.traceId();

            assert sequence >= initialSeq;

            initialSeq = sequence;
            state = StreamState.closeInitial(state);

            assert initialAck <= initialSeq;

            doA2aAbort(traceId);
            cleanup(traceId);
        }

        private void onA2aWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();

            assert acknowledge <= sequence;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

            replyAck = acknowledge;
            replyMax = maximum;
            state = StreamState.openReply(state);

            assert replyAck <= replySeq;
        }

        private void onA2aReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final long traceId = reset.traceId();

            assert acknowledge <= sequence;
            assert acknowledge >= replyAck;

            replyAck = acknowledge;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            cleanup(traceId);
        }

        private void cleanup(
            long traceId)
        {
            cleanupNotificationSlot();

            if (producer != null)
            {
                producer.cleanup(traceId);
            }

            doA2aReset(traceId, emptyRO);
        }

        private void doA2aBegin(
            long traceId)
        {
            state = StreamState.openingReply(state);

            doBegin(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, 0L, emptyRO);
        }

        private void doA2aWindow(
            long traceId)
        {
            state = StreamState.openInitial(state);

            doWindow(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, 0L, 0);
        }

        private void doA2aEnd(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doEnd(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization);
            }
        }

        private void doA2aAbort(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doAbort(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization);
            }
        }

        private void doA2aReset(
            long traceId,
            Flyweight extension)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doReset(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, extension);
            }
        }
    }

    private final class KafkaNotificationProducer
    {
        private final A2aPushServer delegate;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;

        private MessageConsumer kafka;
        private int state;
        private int produced;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private long initialBud;
        private int initialPad;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private KafkaNotificationProducer(
            A2aPushServer delegate)
        {
            this.delegate = delegate;
            this.originId = delegate.binding.id;
            this.routedId = delegate.binding.entryId;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
        }

        private void doKafkaBegin(
            long traceId)
        {
            state = StreamState.openingInitial(state);

            final KafkaBeginExFW beginEx = kafkaBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m -> m
                    .capabilities(c -> c.set(PRODUCE_ONLY))
                    .topic(delegate.binding.notificationsTopic)
                    .partitionsItem(p -> p.partitionId(-1).partitionOffset(-2L))
                    .ackMode(a -> a.set(delegate.binding.entryAckMode)))
                .build();

            kafka = newStream(this::onKafkaMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                initialMax, traceId, 0L, 0L, beginEx);
        }

        private Flyweight produceDataEx(
            int deferred)
        {
            final KafkaA2aCorrelationConfig correlation = delegate.binding.options.correlation;
            final KafkaA2aRecord record = delegate.eventHeaders.headers(new KafkaA2aRecord(delegate.taskId)
                .header(correlation.agent, delegate.agent)
                .header(correlation.pushId, delegate.pushId)
                .header(correlation.credentials, delegate.credentials));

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

        private void flushKafkaData(
            long traceId)
        {
            int available = initialMax - (int) (initialSeq - initialAck);
            int chunk = Math.min(delegate.notificationSlotOffset, Math.max(available - initialPad, 0));

            while (StreamState.initialOpened(state) &&
                !StreamState.initialClosing(state) &&
                (chunk > 0 || produced + delegate.notificationSlotOffset == 0 && available >= initialPad))
            {
                final boolean first = produced == 0;
                final boolean last = produced + chunk == delegate.notificationLength;
                final int flags = (first ? INIT : NONE) | (last ? FIN : NONE);
                final Flyweight extension = first ? produceDataEx(delegate.notificationLength - chunk) : emptyRO;
                final int reserved = chunk + initialPad;

                doData(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, 0L, flags, initialBud, reserved,
                    chunk > 0 ? encodePool.buffer(delegate.notificationSlot) : null, 0, chunk, extension);

                initialSeq += reserved;
                produced += chunk;

                assert initialSeq <= initialAck + initialMax;

                if (last)
                {
                    state = StreamState.closingInitial(state);
                    delegate.cleanupNotificationSlot();
                }
                else
                {
                    delegate.consumeNotificationSlot(chunk);
                }

                available = initialMax - (int) (initialSeq - initialAck);
                chunk = Math.min(delegate.notificationSlotOffset, Math.max(available - initialPad, 0));
            }

            doKafkaEndAck(traceId);
        }

        private void doKafkaEndAck(
            long traceId)
        {
            if (StreamState.initialClosing(state) && !StreamState.initialClosed(state) && initialSeq == initialAck)
            {
                state = StreamState.closeInitial(state);

                doEnd(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, 0L);

                delegate.onNotificationProduced(traceId);
            }
        }

        private void doKafkaAbort(
            long traceId)
        {
            if (kafka != null && !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(StreamState.abortingInitial(state));

                doAbort(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, 0L);
            }
        }

        private void doKafkaReset(
            long traceId)
        {
            if (kafka != null && !StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doReset(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, 0L, emptyRO);
            }
        }

        private void doKafkaWindow(
            long traceId)
        {
            state = StreamState.openReply(state);

            doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, 0L, 0L, 0);
        }

        private void cleanup(
            long traceId)
        {
            doKafkaAbort(traceId);
            doKafkaReset(traceId);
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

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge >= replyAck;

            replySeq = sequence;
            replyAck = acknowledge;
            state = StreamState.openingReply(state);

            assert replyAck <= replySeq;

            doKafkaWindow(traceId);
        }

        private void onKafkaEnd(
            EndFW end)
        {
            final long sequence = end.sequence();

            assert sequence >= replySeq;

            replySeq = sequence;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;
        }

        private void onKafkaAbort(
            AbortFW abort)
        {
            final long sequence = abort.sequence();
            final long traceId = abort.traceId();

            assert sequence >= replySeq;

            replySeq = sequence;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            delegate.cleanupNotificationSlot();
            delegate.onNotificationFailed(traceId);
        }

        private void onKafkaWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();

            assert acknowledge <= sequence;
            assert acknowledge >= initialAck;
            assert maximum >= initialMax;

            initialAck = acknowledge;
            initialMax = maximum;
            initialBud = window.budgetId();
            initialPad = window.padding();
            state = StreamState.openInitial(state);

            assert initialAck <= initialSeq;

            flushKafkaData(traceId);
        }

        private void onKafkaReset(
            ResetFW reset)
        {
            final long acknowledge = reset.acknowledge();
            final long traceId = reset.traceId();

            assert acknowledge >= initialAck;

            initialAck = acknowledge;
            state = StreamState.closeInitial(state);

            assert initialAck <= initialSeq;

            delegate.cleanupNotificationSlot();
            delegate.onNotificationFailed(traceId);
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
            if (request.replyable() && request.requestable())
            {
                request.authorize(traceId, authorization);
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

    private int decodeRequestAuthorizing(
        KafkaRemoteServer server,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return offset;
    }

    private int decodeRequestAuthorized(
        KafkaRemoteServer server,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final A2aClient request = server.requests.peekFirst();

        if (request.pushUnsupported())
        {
            request.deauthorizeSession();
            server.decoder = decodeUnsupportedRequest;
        }
        else if (request.transformsRequest())
        {
            server.decoder = decodeRequestModel;
        }
        else
        {
            server.decoder = decodeRequestBody;
            request.doA2aBegin(traceId, authorization);
        }

        return offset;
    }

    private int decodeRequestModel(
        KafkaRemoteServer server,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final A2aClient request = server.requests.peekFirst();
        final int chunk = Math.min(limit - offset, request.remaining);

        if (chunk > 0 && !request.stageRequest(buffer, offset, chunk))
        {
            request.cleanupBodySlot();
            request.remaining -= chunk;
            server.decoder = decodeInvalidRequest;
        }
        else
        {
            request.remaining -= chunk;

            if (request.remaining == 0)
            {
                request.transformRequest(traceId, authorization);
            }
        }

        return offset + chunk;
    }

    private int decodeRequestSuspended(
        KafkaRemoteServer server,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return offset;
    }

    private int decodeRequestStaged(
        KafkaRemoteServer server,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final A2aClient request = server.requests.peekFirst();

        request.flushRequestBody(traceId, authorization);

        if (request.bodySent == request.bodyLength)
        {
            request.cleanupBodySlot();
            server.completeRequest(traceId, authorization);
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

    private int decodeUnsupportedRequest(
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
            request.doKafkaStatus(traceId, authorization, KafkaA2aError.PUSH_NOT_SUPPORTED_CODE,
                KafkaA2aError.PUSH_NOT_SUPPORTED_MESSAGE);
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
        final int deferred = hasInit(flags) ? notificationOf(client.replyEvent, extension) : 0;

        if (deferred > 0 && !client.replyModel.active())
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
            client.producer.doKafkaData(traceId, authorization, flags, notificationOf(client.replyEvent, extension), payload);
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

    private void decodeReplyStaged(
        A2aClient client,
        long traceId,
        long authorization,
        int flags,
        OctetsFW extension,
        OctetsFW payload)
    {
        if (hasInit(flags))
        {
            client.beginStagedEvent(extension);
        }

        client.stageNotification(traceId, authorization, flags, payload);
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

    private int notificationOf(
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
