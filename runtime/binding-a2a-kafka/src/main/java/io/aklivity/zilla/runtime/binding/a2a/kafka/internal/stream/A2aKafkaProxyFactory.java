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

import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.stream.A2aKafkaFetchHeaderHelper.STATUS_OK;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.KafkaCapabilities.FETCH_ONLY;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.KafkaCapabilities.PRODUCE_ONLY;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_CANCEL_TASK;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_GET_AGENT_CARD;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_GET_EXTENDED_AGENT_CARD;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_GET_TASK;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_LIST_TASKS;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_SEND_MESSAGE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_SEND_STREAMING_MESSAGE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_SUBSCRIBE_TO_TASK;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aDataExFW.KIND_ARTIFACT_UPDATE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aDataExFW.KIND_MESSAGE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aDataExFW.KIND_STATUS_UPDATE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aDataExFW.KIND_TASK;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.INIT;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasFin;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasInit;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;
import java.util.function.LongUnaryOperator;
import java.util.function.Supplier;

import org.agrona.collections.Long2ObjectHashMap;

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaCorrelationConfig;
import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaWithConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.A2aKafkaConfiguration;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.config.A2aKafkaBindingConfig;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.config.A2aKafkaModel;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.config.A2aKafkaOperation;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.config.A2aKafkaRouteConfig;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.credentials.A2aKafkaCredentialsProtectionFactory;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.KafkaAckMode;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aDataExFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aResetExFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.KafkaBeginExFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.KafkaDataExFW;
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
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler.LongCompletionCallback;
import io.aklivity.zilla.runtime.engine.model.ModelStatus;

public final class A2aKafkaProxyFactory implements BindingHandler
{
    private static final String A2A_TYPE_NAME = "a2a";
    private static final String KAFKA_TYPE_NAME = "kafka";


    private static final int FLAGS_INIT_FIN = 0x03;
    private static final int JSON_RPC_INVALID_PARAMS = -32602;
    private static final int JSON_RPC_INTERNAL_ERROR = -32603;
    private static final int JSON_RPC_PUSH_NOT_SUPPORTED = -32003;
    private static final String PUSH_NOT_SUPPORTED_MESSAGE = "Push Notification is not supported";
    private static final int NOT_ENCODED = -1;


    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final WindowFW windowRO = new WindowFW();
    private final ResetFW resetRO = new ResetFW();
    private final A2aBeginExFW a2aBeginExRO = new A2aBeginExFW();
    private final OctetsFW emptyRO = new OctetsFW().wrap(new UnsafeBufferEx(0L, 0), 0, 0);

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final A2aDataExFW.Builder a2aDataExRW = new A2aDataExFW.Builder();
    private final A2aResetExFW.Builder a2aResetExRW = new A2aResetExFW.Builder();
    private final KafkaBeginExFW.Builder kafkaBeginExRW = new KafkaBeginExFW.Builder();
    private final KafkaDataExFW.Builder kafkaDataExRW = new KafkaDataExFW.Builder();

    private final A2aKafkaFetchHeaderHelper fetchHeaders = new A2aKafkaFetchHeaderHelper();

    private final KafkaReplyDecoder decodeEventStart = this::decodeEventStart;
    private final KafkaReplyDecoder decodeEventFragment = this::decodeEventFragment;
    private final KafkaReplyDecoder decodeEventIgnore = this::decodeEventIgnore;
    private final KafkaReplyDecoder decodeStagedStart = this::decodeStagedStart;
    private final KafkaReplyDecoder decodeStagedFragment = this::decodeStagedFragment;

    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx extBuffer;
    private final MutableDirectBufferEx modelBuffer;
    private final BufferPool decodePool;
    private final BufferPool encodePool;
    private final LongSupplier supplyTraceId;
    private final BindingHandler streamFactory;
    private final LongUnaryOperator supplyInitialId;
    private final LongUnaryOperator supplyReplyId;
    private final Supplier<String> supplyCorrelationId;
    private final Clock clock;
    private final int a2aTypeId;
    private final int kafkaTypeId;

    private final Long2ObjectHashMap<A2aKafkaBindingConfig> bindings;
    private final EngineContext context;
    private final A2aKafkaCredentialsProtectionFactory protection;

    public A2aKafkaProxyFactory(
        A2aKafkaConfiguration config,
        EngineContext context)
    {
        this.writeBuffer = context.writeBuffer();
        this.extBuffer = context.writeBuffer("extension");
        this.modelBuffer = context.writeBuffer("model");
        this.decodePool = context.bufferPool();
        this.encodePool = context.bufferPool().duplicate();
        this.supplyTraceId = context::supplyTraceId;
        this.streamFactory = context.streamFactory();
        this.supplyInitialId = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.supplyCorrelationId = config.correlationIdSupplier();
        this.clock = context.clock();
        this.a2aTypeId = context.supplyTypeId(A2A_TYPE_NAME);
        this.kafkaTypeId = context.supplyTypeId(KAFKA_TYPE_NAME);
        this.bindings = new Long2ObjectHashMap<>();
        this.context = context;
        this.protection = new A2aKafkaCredentialsProtectionFactory();
    }

    public void attach(
        BindingConfig binding)
    {
        bindings.put(binding.id, new A2aKafkaBindingConfig(binding, context, protection));
    }

    public void detach(
        long bindingId)
    {
        bindings.remove(bindingId);
    }

    @Override
    public int originTypeId()
    {
        return a2aTypeId;
    }

    @Override
    public int routedTypeId()
    {
        return kafkaTypeId;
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
        final OctetsFW extension = begin.extension();

        final A2aKafkaBindingConfig binding = bindings.get(routedId);
        final A2aBeginExFW beginEx = extension.get(a2aBeginExRO::tryWrap);

        MessageConsumer newStream = null;

        if (binding != null && beginEx != null)
        {
            switch (beginEx.kind())
            {
            case KIND_SEND_MESSAGE:
                newStream = newBodyOperation(binding, A2aKafkaOperation.SEND_MESSAGE,
                    beginEx.sendMessage().agent().asString(),
                    beginEx.sendMessage().extensions().asString(),
                    null,
                    beginEx.sendMessage().contentLength(),
                    beginEx.sendMessage().replyTo().asString(),
                    beginEx.sendMessage().correlationId().asString(),
                    sender, originId, routedId, initialId, authorization, affinity);
                break;
            case KIND_GET_TASK:
                newStream = newBodyOperation(binding, A2aKafkaOperation.GET_TASK,
                    beginEx.getTask().agent().asString(),
                    beginEx.getTask().extensions().asString(),
                    beginEx.getTask().taskId().asString(),
                    beginEx.getTask().contentLength(),
                    null, null,
                    sender, originId, routedId, initialId, authorization, affinity);
                break;
            case KIND_CANCEL_TASK:
                newStream = newBodyOperation(binding, A2aKafkaOperation.CANCEL_TASK,
                    beginEx.cancelTask().agent().asString(),
                    beginEx.cancelTask().extensions().asString(),
                    beginEx.cancelTask().taskId().asString(),
                    beginEx.cancelTask().contentLength(),
                    null, null,
                    sender, originId, routedId, initialId, authorization, affinity);
                break;
            case KIND_LIST_TASKS:
                newStream = newBodyOperation(binding, A2aKafkaOperation.LIST_TASKS,
                    beginEx.listTasks().agent().asString(),
                    beginEx.listTasks().extensions().asString(),
                    null,
                    beginEx.listTasks().contentLength(),
                    null, null,
                    sender, originId, routedId, initialId, authorization, affinity);
                break;
            case KIND_SEND_STREAMING_MESSAGE:
                newStream = newBodyOperation(binding, A2aKafkaOperation.SEND_STREAMING_MESSAGE,
                    beginEx.sendStreamingMessage().agent().asString(),
                    beginEx.sendStreamingMessage().extensions().asString(),
                    null,
                    beginEx.sendStreamingMessage().contentLength(),
                    beginEx.sendStreamingMessage().replyTo().asString(),
                    beginEx.sendStreamingMessage().correlationId().asString(),
                    sender, originId, routedId, initialId, authorization, affinity);
                break;
            case KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG:
                newStream = newBodyOperation(binding, A2aKafkaOperation.CREATE_TASK_PUSH_NOTIFICATION_CONFIG,
                    beginEx.createTaskPushNotificationConfig().agent().asString(),
                    beginEx.createTaskPushNotificationConfig().extensions().asString(),
                    beginEx.createTaskPushNotificationConfig().taskId().asString(),
                    beginEx.createTaskPushNotificationConfig().contentLength(),
                    beginEx.createTaskPushNotificationConfig().replyTo().asString(),
                    beginEx.createTaskPushNotificationConfig().correlationId().asString(),
                    sender, originId, routedId, initialId, authorization, affinity);
                break;
            case KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG:
                newStream = newBodyOperation(binding, A2aKafkaOperation.DELETE_TASK_PUSH_NOTIFICATION_CONFIG,
                    beginEx.deleteTaskPushNotificationConfig().agent().asString(),
                    beginEx.deleteTaskPushNotificationConfig().extensions().asString(),
                    beginEx.deleteTaskPushNotificationConfig().taskId().asString(),
                    beginEx.deleteTaskPushNotificationConfig().contentLength(),
                    beginEx.deleteTaskPushNotificationConfig().replyTo().asString(),
                    beginEx.deleteTaskPushNotificationConfig().correlationId().asString(),
                    sender, originId, routedId, initialId, authorization, affinity);
                break;
            case KIND_SUBSCRIBE_TO_TASK:
                newStream = newBodyOperation(binding, A2aKafkaOperation.SUBSCRIBE_TO_TASK,
                    beginEx.subscribeToTask().agent().asString(),
                    beginEx.subscribeToTask().extensions().asString(),
                    beginEx.subscribeToTask().taskId().asString(),
                    beginEx.subscribeToTask().contentLength(),
                    null, null,
                    sender, originId, routedId, initialId, authorization, affinity);
                break;
            case KIND_GET_AGENT_CARD:
                newStream = newBodyOperation(binding, A2aKafkaOperation.GET_AGENT_CARD,
                    beginEx.getAgentCard().agent().asString(),
                    null,
                    null,
                    0,
                    null, null,
                    sender, originId, routedId, initialId, authorization, affinity);
                break;
            case KIND_GET_EXTENDED_AGENT_CARD:
                newStream = newBodyOperation(binding, A2aKafkaOperation.GET_EXTENDED_AGENT_CARD,
                    beginEx.getExtendedAgentCard().agent().asString(),
                    beginEx.getExtendedAgentCard().extensions().asString(),
                    null,
                    0,
                    null, null,
                    sender, originId, routedId, initialId, authorization, affinity);
                break;
            default:
                break;
            }
        }

        return newStream;
    }

    private MessageConsumer newBodyOperation(
        A2aKafkaBindingConfig binding,
        A2aKafkaOperation operation,
        String agent,
        String extensions,
        String taskId,
        int contentLength,
        String pushReplyTo,
        String pushCorrelationId,
        MessageConsumer sender,
        long originId,
        long routedId,
        long initialId,
        long authorization,
        long affinity)
    {
        final A2aKafkaRouteConfig route = binding.resolve(authorization, agent, operation);

        MessageConsumer newStream = null;

        if (route != null && !binding.pushed() &&
            (operation.pushRegistration || pushId(pushReplyTo, pushCorrelationId) != null))
        {
            newStream = new A2aRejectProxy(binding, JSON_RPC_PUSH_NOT_SUPPORTED, PUSH_NOT_SUPPORTED_MESSAGE,
                sender, originId, routedId, initialId, route.id, authorization, affinity)::onA2aMessage;
        }
        else if (route != null)
        {
            final A2aKafkaCorrelationConfig correlation = binding.options.correlation;
            final String correlationId = supplyCorrelationId.get();
            final String pushId = pushId(pushReplyTo, pushCorrelationId);

            final A2aKafkaRecord request = new A2aKafkaRecord(taskId != null ? taskId : correlationId)
                .header(correlation.operation, operation.named)
                .header(correlation.agent, agent)
                .header(correlation.extensions, extensions != null && !extensions.isEmpty() ? extensions : null)
                .header(correlation.replyTo, route.with.replyTo)
                .header(correlation.correlationId, correlationId)
                .header(correlation.pushId, pushId);
            final A2aKafkaRecord terminator = new A2aKafkaRecord(taskId != null ? taskId : correlationId)
                .header(correlation.operation, operation.named)
                .header(correlation.agent, agent)
                .header(correlation.extensions, extensions != null && !extensions.isEmpty() ? extensions : null)
                .header(correlation.replyTo, route.with.replyTo)
                .header(correlation.correlationId, correlationId);
            final A2aKafkaRecord reply = new A2aKafkaRecord(correlationId)
                .header(correlation.correlationId, correlationId);

            newStream = new A2aProduceReplyProxy(binding, sender, originId, routedId, initialId, route.id, authorization,
                affinity, taskId, operation, contentLength, route.with, request, terminator, reply)::onA2aMessage;
        }

        return newStream;
    }

    private static String pushId(
        String pushReplyTo,
        String pushCorrelationId)
    {
        return nonEmpty(pushReplyTo) != null && nonEmpty(pushCorrelationId) != null
            ? pushReplyTo + A2aKafkaNotificationHeaders.PUSH_ID_SEPARATOR + pushCorrelationId
            : null;
    }

    private static String nonEmpty(
        String value)
    {
        return value != null && !value.isEmpty() ? value : null;
    }

    private enum StagedPhase
    {
        RECEIVING,
        READY,
        SUSPENDED,
        EMITTING
    }

    private final class StagedReply
    {
        private final A2aKafkaFetchHeaderHelper headers = new A2aKafkaFetchHeaderHelper();

        private int length;
        private int sent;
        private int frames;
        private boolean terminator;
        private StagedPhase phase;
    }

    @FunctionalInterface
    private interface KafkaReplyDecoder
    {
        void decode(
            KafkaReplyProxy proxy,
            long traceId,
            int flags,
            OctetsFW payload,
            OctetsFW extension);
    }

    private abstract class A2aProxy
    {
        protected final A2aKafkaBindingConfig binding;
        protected final A2aKafkaRecord request;
        protected final MessageConsumer sender;
        protected final long originId;
        protected final long routedId;
        protected final long initialId;
        protected final long replyId;
        protected final long resolvedId;
        protected final long authorization;
        protected final long affinity;
        protected final String taskId;
        protected final A2aKafkaOperation operation;

        protected int state;

        protected long initialSeq;
        protected long initialAck;
        protected int initialMax;

        protected long replySeq;
        protected long replyAck;
        protected int replyMax;
        protected long replyBud;
        protected int replyPad;

        private long guardSessionId = GuardHandler.NOT_AUTHORIZED;
        private Runnable acquired;
        private LongConsumer decision;

        private final LongCompletionCallback decisionCompletion = new LongCompletionCallback()
        {
            @Override
            public void completed(
                long contextId,
                long sessionId)
            {
                onDecided(sessionId);
            }

            @Override
            public void failed(
                long contextId,
                Throwable ex)
            {
                onDecided(GuardHandler.NOT_AUTHORIZED);
            }
        };

        private A2aProxy(
            A2aKafkaBindingConfig binding,
            A2aKafkaRecord request,
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long resolvedId,
            long authorization,
            long affinity,
            String taskId,
            A2aKafkaOperation operation)
        {
            this.binding = binding;
            this.request = request;
            this.sender = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.resolvedId = resolvedId;
            this.authorization = authorization;
            this.affinity = affinity;
            this.taskId = taskId;
            this.operation = operation;
        }

        protected abstract void onA2aOpened(
            long traceId);

        protected abstract void onA2aReplyWindow(
            long traceId);

        protected abstract void abortKafka(
            long traceId);

        protected abstract void cleanupKafka(
            long traceId);

        protected void onA2aClosed(
            long traceId)
        {
        }

        protected final void acquire(
            long traceId,
            Runnable proceed)
        {
            if (binding.guard == null || binding.holdsCredentials(authorization))
            {
                request.header(binding.options.correlation.credentials, binding.credentials(authorization));
                proceed.run();
            }
            else
            {
                this.acquired = proceed;
                this.decision = sessionId -> onAcquired(traceId, sessionId);
                binding.guard.reauthorize(traceId, binding.id, authorization, null, decisionCompletion);
            }
        }

        private void onDecided(
            long sessionId)
        {
            final LongConsumer next = decision;
            decision = null;

            if (next != null)
            {
                next.accept(sessionId);
            }
            else if ((sessionId & GuardHandler.MASK_AUTHORIZED) != 0L)
            {
                binding.guard.deauthorize(sessionId);
            }
        }

        private void onAcquired(
            long traceId,
            long sessionId)
        {
            final Runnable proceed = acquired;
            acquired = null;

            if ((sessionId & GuardHandler.MASK_AUTHORIZED) != 0L)
            {
                guardSessionId = sessionId;
                request.header(binding.options.correlation.credentials, binding.credentials(sessionId));
                proceed.run();
            }
            else if (sessionId == GuardHandler.NOT_AUTHORIZED && (authorization & GuardHandler.MASK_AUTHORIZED) != 0L)
            {
                doA2aReject(traceId);
            }
            else
            {
                proceed.run();
            }
        }

        protected final void releaseGuardSession()
        {
            acquired = null;
            decision = null;

            if ((guardSessionId & GuardHandler.MASK_AUTHORIZED) != 0L)
            {
                final long sessionId = guardSessionId;
                guardSessionId = GuardHandler.NOT_AUTHORIZED;
                binding.guard.deauthorize(sessionId);
            }
        }

        protected void onA2aMessage(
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
            state = StreamState.openingInitial(state);

            assert initialAck <= initialSeq;

            onA2aOpened(traceId);
        }

        protected void onA2aData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final int reserved = data.reserved();
            final OctetsFW payload = data.payload();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence + reserved;

            assert initialAck <= initialSeq;

            if (payload != null && payload.sizeof() > 0)
            {
                cleanup(traceId, JSON_RPC_INVALID_PARAMS, "Invalid params");
            }
        }

        protected void onA2aEnd(
            EndFW end)
        {
            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence;
            state = StreamState.closeInitial(state);

            assert initialAck <= initialSeq;
        }

        private void onA2aAbort(
            AbortFW abort)
        {
            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();
            final long traceId = abort.traceId();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence;
            state = StreamState.closeInitial(state);

            assert initialAck <= initialSeq;

            abortKafka(traceId);
            releaseGuardSession();
        }

        private void onA2aReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final int maximum = reset.maximum();
            final long traceId = reset.traceId();

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

            replyAck = acknowledge;
            replyMax = maximum;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            cleanup(traceId);
        }

        private void onA2aWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

            replyAck = acknowledge;
            replyMax = maximum;
            replyBud = window.budgetId();
            replyPad = window.padding();
            state = StreamState.openReply(state);

            assert replyAck <= replySeq;

            onA2aReplyWindow(traceId);
        }

        protected void onKafkaReset(
            long traceId)
        {
            cleanup(traceId);
        }

        protected void onKafkaAbort(
            long traceId)
        {
            cleanup(traceId);
        }

        protected int replyCredit()
        {
            return Math.max(replyMax - (int) (replySeq - replyAck) - replyPad, 0);
        }

        protected void cleanup(
            long traceId)
        {
            cleanup(traceId, JSON_RPC_INTERNAL_ERROR, "Internal error");
        }

        protected void cleanup(
            long traceId,
            int code,
            String message)
        {
            doA2aReset(traceId, code, message);
            doA2aAbort(traceId);
            cleanupKafka(traceId);
            releaseGuardSession();
        }

        protected void doA2aBegin(
            long traceId)
        {
            if (!StreamState.replyOpening(state))
            {
                state = StreamState.openingReply(state);

                doBegin(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, affinity, emptyRO);
            }
        }

        protected void doA2aData(
            long traceId,
            int flags,
            int reserved,
            DirectBufferEx buffer,
            int offset,
            int length,
            Flyweight extension)
        {
            doData(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, flags, replyBud, reserved, buffer, offset, length, extension);

            replySeq += reserved;

            assert replySeq <= replyAck + replyMax;
        }

        protected void doA2aEnd(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doEnd(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization);

                onA2aClosed(traceId);
            }

            releaseGuardSession();
        }

        protected void doA2aAbort(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                doA2aBegin(traceId);

                state = StreamState.abortingReply(StreamState.closeReply(state));

                doAbort(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization);

                onA2aClosed(traceId);
            }
        }

        protected void doA2aWindow(
            long traceId,
            long budgetId,
            int padding)
        {
            state = StreamState.openInitial(state);

            doWindow(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, budgetId, padding);
        }

        protected void doA2aReset(
            long traceId,
            int code,
            String message)
        {
            if (!StreamState.initialClosed(state))
            {
                final A2aResetExFW resetEx = a2aResetExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(a2aTypeId)
                    .error(e -> e
                        .code(code)
                        .message(message))
                    .build();

                state = StreamState.closeInitial(state);

                doReset(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, resetEx);

                onA2aClosed(traceId);
            }
        }

        protected void doA2aReject(
            long traceId)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doReset(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, emptyRO);

                onA2aClosed(traceId);
            }
        }
    }

    private final class A2aRejectProxy extends A2aProxy
    {
        private final int code;
        private final String message;

        private A2aRejectProxy(
            A2aKafkaBindingConfig binding,
            int code,
            String message,
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long resolvedId,
            long authorization,
            long affinity)
        {
            super(binding, null, sender, originId, routedId, initialId, resolvedId, authorization, affinity, null, null);
            this.code = code;
            this.message = message;
        }

        @Override
        protected void onA2aOpened(
            long traceId)
        {
            doA2aWindow(traceId, 0L, 0);
            cleanup(traceId, code, message);
        }

        @Override
        protected void onA2aReplyWindow(
            long traceId)
        {
        }

        @Override
        protected void abortKafka(
            long traceId)
        {
        }

        @Override
        protected void cleanupKafka(
            long traceId)
        {
        }
    }

    private abstract class A2aProduceProxy extends A2aProxy
    {
        protected final KafkaProduceProxy producer;
        protected final int contentLength;

        protected int bodyOffset;

        private A2aProduceProxy(
            A2aKafkaBindingConfig binding,
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long resolvedId,
            long authorization,
            long affinity,
            String taskId,
            A2aKafkaOperation operation,
            int contentLength,
            A2aKafkaWithConfig with,
            A2aKafkaRecord request)
        {
            super(binding, request, sender, originId, routedId, initialId, resolvedId, authorization, affinity,
                taskId, operation);
            this.contentLength = contentLength;
            this.producer = new KafkaProduceProxy(routedId, resolvedId, this, with, request);
        }

        protected abstract int maxContentLength();

        protected boolean stagesRequest()
        {
            return false;
        }

        protected boolean requestProduced()
        {
            return requestComplete();
        }

        protected abstract void onProduceOpened(
            long traceId);

        protected abstract void onRequest(
            long traceId);

        protected abstract void onKafkaWindow(
            long traceId,
            long budgetId,
            int padding);

        protected void onKafkaProduced(
            long traceId)
        {
        }

        protected void onKafkaProduceEnd(
            long traceId)
        {
        }

        @Override
        protected void onA2aOpened(
            long traceId)
        {
            if (operation.content && contentLength == 0 ||
                contentLength > maxContentLength() ||
                contentLength < 0 && stagesRequest())
            {
                cleanup(traceId, JSON_RPC_INVALID_PARAMS, "Invalid params");
            }
            else
            {
                if (!operation.content)
                {
                    state = StreamState.closingInitial(state);
                }

                acquire(traceId, () ->
                {
                    producer.doKafkaBegin(traceId, affinity);
                    onProduceOpened(traceId);
                });
            }
        }

        @Override
        protected void onA2aEnd(
            EndFW end)
        {
            final long traceId = end.traceId();
            final boolean complete = StreamState.initialClosing(state);

            super.onA2aEnd(end);

            if (!complete)
            {
                if (contentLength < 0)
                {
                    onRequest(traceId);
                }
                else
                {
                    cleanup(traceId, JSON_RPC_INVALID_PARAMS, "Invalid params");
                }
            }
        }

        protected boolean requestComplete()
        {
            return contentLength >= 0 && bodyOffset >= contentLength;
        }

        protected int deferred(
            int size)
        {
            return contentLength >= 0 ? Math.max(contentLength - size, 0) : 0;
        }

        @Override
        protected void abortKafka(
            long traceId)
        {
            doKafkaFinish(traceId);
        }

        @Override
        protected void cleanupKafka(
            long traceId)
        {
            doKafkaFinish(traceId);
            producer.doKafkaReset(traceId);
        }

        private void doKafkaFinish(
            long traceId)
        {
            if (requestProduced())
            {
                producer.doKafkaEnd(traceId);
            }
            else
            {
                producer.doKafkaAbort(traceId);
            }
        }
    }

    private final class A2aProduceReplyProxy extends A2aProduceProxy
    {
        private final KafkaCorrelateProxy correlater;
        private final A2aKafkaRecord terminator;
        private final A2aKafkaModel requestModel;

        private int bodySlot = NO_SLOT;
        private int encodeSlot = NO_SLOT;
        private int encodeProduced;
        private int encodeLength = NOT_ENCODED;
        private int encodeSent;

        private A2aProduceReplyProxy(
            A2aKafkaBindingConfig binding,
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long resolvedId,
            long authorization,
            long affinity,
            String taskId,
            A2aKafkaOperation operation,
            int contentLength,
            A2aKafkaWithConfig with,
            A2aKafkaRecord request,
            A2aKafkaRecord terminator,
            A2aKafkaRecord reply)
        {
            super(binding, sender, originId, routedId, initialId, resolvedId, authorization, affinity,
                taskId, operation, contentLength, with, request);
            this.terminator = terminator;
            this.correlater = new KafkaCorrelateProxy(routedId, resolvedId, this, with.replyTo, reply);
            this.requestModel = A2aKafkaModel.encoder(binding.requestsModel, modelBuffer, this::onRequestResumed);
        }

        @Override
        protected int maxContentLength()
        {
            return stagesRequest() ? decodePool.slotCapacity() : Integer.MAX_VALUE;
        }

        @Override
        protected boolean stagesRequest()
        {
            return operation.content && !requestModel.identity();
        }

        @Override
        protected boolean requestProduced()
        {
            return stagesRequest() ? encodeLength != NOT_ENCODED && encodeSent == encodeLength : requestComplete();
        }

        @Override
        protected void onProduceOpened(
            long traceId)
        {
            correlater.doKafkaBegin(traceId, affinity);

            if (stagesRequest())
            {
                bodySlot = decodePool.acquire(initialId);

                if (bodySlot == NO_SLOT)
                {
                    cleanup(traceId);
                }
                else
                {
                    initialMax = contentLength;
                    doA2aWindow(traceId, 0L, 0);
                }
            }
        }

        @Override
        protected void onA2aData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long budgetId = data.budgetId();
            final int reserved = data.reserved();
            final int flags = data.flags();
            final OctetsFW payload = data.payload();
            final int size = payload != null ? payload.sizeof() : 0;

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence + reserved;

            assert initialAck <= initialSeq;

            if (!operation.content || contentLength >= 0 && bodyOffset + size > contentLength)
            {
                cleanup(traceId, JSON_RPC_INVALID_PARAMS, "Invalid params");
            }
            else if (stagesRequest())
            {
                if (size > 0)
                {
                    decodePool.buffer(bodySlot).putBytes(bodyOffset, payload.buffer(), payload.offset(), size);
                }

                bodyOffset += size;
                initialAck = initialSeq;

                if (requestComplete())
                {
                    state = StreamState.closingInitial(state);
                    onRequest(traceId);
                }
            }
            else
            {
                final Flyweight extension = hasInit(flags) ? producer.produceDataEx(deferred(size)) : emptyRO;

                producer.doKafkaData(traceId, budgetId, reserved, flags,
                    payload != null ? payload.buffer() : null, payload != null ? payload.offset() : 0, size, extension);

                bodyOffset += size;

                if (requestComplete())
                {
                    state = StreamState.closingInitial(state);
                    onRequest(traceId);
                }
            }
        }

        @Override
        protected void onRequest(
            long traceId)
        {
            if (stagesRequest())
            {
                encodeRequest(traceId);
            }
            else if (!operation.streaming)
            {
                producer.doKafkaEndDeferred(traceId);
            }
        }

        @Override
        protected void onKafkaWindow(
            long traceId,
            long budgetId,
            int padding)
        {
            if (stagesRequest())
            {
                flushRequest(traceId);
            }
            else
            {
                initialAck = producer.initialAck;
                initialMax = producer.initialMax;

                doA2aWindow(traceId, budgetId, padding);

                if (!operation.content)
                {
                    producer.doKafkaEmptyRequest(traceId);
                }
            }
        }

        private void encodeRequest(
            long traceId)
        {
            encodeSlot = encodePool.acquire(initialId);

            if (encodeSlot == NO_SLOT)
            {
                cleanup(traceId);
            }
            else
            {
                encodeProduced = 0;

                final A2aKafkaModel.Result result = requestModel.transform(traceId, binding.id, authorization, INIT | FIN,
                    decodePool.buffer(bodySlot), 0, bodyOffset, this::onRequestOutput);

                onRequestTransformed(traceId, result.status());
            }
        }

        private void onRequestOutput(
            DirectBufferEx buffer,
            int index,
            int length)
        {
            if (encodeProduced + length <= encodePool.slotCapacity())
            {
                encodePool.buffer(encodeSlot).putBytes(encodeProduced, buffer, index, length);
            }

            encodeProduced += length;
        }

        private void onRequestResumed()
        {
            if (encodeSlot != NO_SLOT && encodeLength == NOT_ENCODED)
            {
                final long traceId = supplyTraceId.getAsLong();
                final A2aKafkaModel.Result result = requestModel.resume(traceId, binding.id, authorization,
                    this::onRequestOutput);

                onRequestTransformed(traceId, result.status());
            }
        }

        private void onRequestTransformed(
            long traceId,
            ModelStatus status)
        {
            if (status == ModelStatus.COMPLETE && encodeProduced <= encodePool.slotCapacity())
            {
                encodeLength = encodeProduced;
                releaseBodySlot();
                flushRequest(traceId);
            }
            else if (status != ModelStatus.SUSPENDED)
            {
                cleanup(traceId, JSON_RPC_INVALID_PARAMS, "Invalid params");
            }
        }

        private void flushRequest(
            long traceId)
        {
            if (encodeLength != NOT_ENCODED && encodeSent < encodeLength)
            {
                final int chunk = Math.min(encodeLength - encodeSent, producer.initialCredit());

                if (chunk > 0)
                {
                    final int offset = encodeSent;
                    final int flags = (offset == 0 ? INIT : 0) | (offset + chunk == encodeLength ? FIN : 0);
                    final Flyweight extension = offset == 0 ? producer.produceDataEx(encodeLength - chunk) : emptyRO;

                    encodeSent += chunk;

                    producer.doKafkaData(traceId, producer.initialBud, chunk + producer.initialPad, flags,
                        encodePool.buffer(encodeSlot), offset, chunk, extension);

                    if (encodeSent == encodeLength)
                    {
                        releaseEncodeSlot();

                        if (!operation.streaming)
                        {
                            producer.doKafkaEndDeferred(traceId);
                        }
                    }
                }
            }
        }

        private void releaseBodySlot()
        {
            if (bodySlot != NO_SLOT)
            {
                decodePool.release(bodySlot);
                bodySlot = NO_SLOT;
            }
        }

        private void releaseEncodeSlot()
        {
            if (encodeSlot != NO_SLOT)
            {
                encodePool.release(encodeSlot);
                encodeSlot = NO_SLOT;
            }
        }

        @Override
        protected void onA2aClosed(
            long traceId)
        {
            if (operation.streaming && requestProduced())
            {
                producer.doKafkaTerminate(traceId, terminator);
            }
        }

        @Override
        protected void onA2aReplyWindow(
            long traceId)
        {
            correlater.flushKafkaWindow(traceId);
        }

        @Override
        protected void abortKafka(
            long traceId)
        {
            releaseBodySlot();
            releaseEncodeSlot();

            if (operation.streaming && requestProduced())
            {
                producer.doKafkaTerminate(traceId, terminator);
                doA2aAbort(traceId);
            }
            else
            {
                super.abortKafka(traceId);
            }

            correlater.doKafkaAbort(traceId);
        }

        @Override
        protected void cleanupKafka(
            long traceId)
        {
            releaseBodySlot();
            releaseEncodeSlot();

            if (operation.streaming && requestProduced())
            {
                producer.doKafkaTerminate(traceId, terminator);
                producer.doKafkaReset(traceId);
            }
            else
            {
                super.cleanupKafka(traceId);
            }

            correlater.cleanup(traceId);
        }
    }

    private final class KafkaProduceProxy
    {
        private final A2aProduceProxy delegate;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final String topic;
        private final KafkaAckMode acks;
        private final A2aKafkaRecord record;

        private MessageConsumer kafka;
        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private long initialBud;
        private int initialPad;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private KafkaProduceProxy(
            long originId,
            long routedId,
            A2aProduceProxy delegate,
            A2aKafkaWithConfig with,
            A2aKafkaRecord record)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.delegate = delegate;
            this.topic = with.topic;
            this.acks = KafkaAckMode.valueOf(
                (with.acks != null ? with.acks : A2aKafkaWithConfig.ACKS_DEFAULT).toUpperCase(Locale.ROOT));
            this.record = record;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
        }

        private int initialCredit()
        {
            return Math.max(initialMax - (int) (initialSeq - initialAck) - initialPad, 0);
        }

        private Flyweight produceDataEx(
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

        private void doKafkaBegin(
            long traceId,
            long affinity)
        {
            state = StreamState.openingInitial(state);

            final KafkaBeginExFW beginEx = kafkaBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m -> m
                    .capabilities(c -> c.set(PRODUCE_ONLY))
                    .topic(topic)
                    .partitionsItem(p -> p.partitionId(-1).partitionOffset(-2L))
                    .ackMode(a -> a.set(acks)))
                .build();

            kafka = newKafkaStream(this::onKafkaMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                initialMax, traceId, delegate.authorization, affinity, beginEx);
        }

        private void doKafkaData(
            long traceId,
            long budgetId,
            int reserved,
            int flags,
            DirectBufferEx buffer,
            int offset,
            int length,
            Flyweight extension)
        {
            doData(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, delegate.authorization, flags, budgetId, reserved, buffer, offset, length, extension);

            initialSeq += reserved;

            assert initialSeq <= initialAck + initialMax;
        }

        private void doKafkaEmptyRequest(
            long traceId)
        {
            if (StreamState.initialOpened(state) && !StreamState.initialClosing(state) &&
                initialMax - (int) (initialSeq - initialAck) >= initialPad)
            {
                doKafkaData(traceId, initialBud, initialPad, FLAGS_INIT_FIN, extBuffer, 0, 0, produceDataEx(0));
                doKafkaEndDeferred(traceId);
            }
        }

        private void doKafkaTerminate(
            long traceId,
            A2aKafkaRecord terminator)
        {
            if (StreamState.initialOpened(state) && !StreamState.initialClosed(state))
            {
                if (initialMax - (int) (initialSeq - initialAck) >= initialPad)
                {
                    final Flyweight extension = kafkaDataExRW.wrap(extBuffer, 0, extBuffer.capacity())
                        .typeId(kafkaTypeId)
                        .merged(m -> m.produce(mp -> mp
                            .deferred(0)
                            .timestamp(clock.millis())
                            .partition(p -> p.partitionId(-1).partitionOffset(-1))
                            .key(terminator::key)
                            .headers(terminator::headers)))
                        .build();

                    doKafkaData(traceId, initialBud, initialPad, FLAGS_INIT_FIN, null, 0, 0, extension);
                    doKafkaEnd(traceId);
                }
                else
                {
                    doKafkaAbort(traceId);
                }
            }
        }

        private void doKafkaEndDeferred(
            long traceId)
        {
            state = StreamState.closingInitial(state);
            doKafkaEndAck(traceId);
        }

        private void doKafkaEndAck(
            long traceId)
        {
            if (StreamState.initialClosing(state) && initialSeq == initialAck)
            {
                doKafkaEnd(traceId);
            }
        }

        private void doKafkaEnd(
            long traceId)
        {
            if (kafka != null && !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doEnd(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, delegate.authorization);

                delegate.onKafkaProduced(traceId);
            }
        }

        private void doKafkaAbort(
            long traceId)
        {
            if (kafka != null && !StreamState.initialClosed(state))
            {
                state = StreamState.abortingInitial(StreamState.closeInitial(state));

                doAbort(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, delegate.authorization);
            }
        }

        private void doKafkaReset(
            long traceId)
        {
            if (kafka != null && !StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doReset(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, delegate.authorization, emptyRO);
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

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge >= replyAck;

            replySeq = sequence;
            replyAck = acknowledge;
            state = StreamState.openingReply(state);

            assert replyAck <= replySeq;

            doKafkaWindow(begin.traceId());
        }

        private void doKafkaWindow(
            long traceId)
        {
            state = StreamState.openReply(state);

            doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, delegate.authorization, 0L, 0);
        }

        private void onKafkaEnd(
            EndFW end)
        {
            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();
            final long traceId = end.traceId();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            delegate.onKafkaProduceEnd(traceId);
        }

        private void onKafkaAbort(
            AbortFW abort)
        {
            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();
            final long traceId = abort.traceId();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            delegate.onKafkaAbort(traceId);
        }

        private void onKafkaWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();
            final long budgetId = window.budgetId();
            final int padding = window.padding();

            assert acknowledge <= sequence;
            assert acknowledge >= initialAck;
            assert maximum >= initialMax;

            initialAck = acknowledge;
            initialMax = maximum;
            initialBud = budgetId;
            initialPad = padding;
            state = StreamState.openInitial(state);

            assert initialAck <= initialSeq;

            delegate.onKafkaWindow(traceId, budgetId, padding);

            doKafkaEndAck(traceId);
        }

        private void onKafkaReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final long traceId = reset.traceId();

            assert acknowledge <= sequence;
            assert acknowledge >= initialAck;

            initialAck = acknowledge;
            state = StreamState.closeInitial(state);

            assert initialAck <= initialSeq;

            delegate.onKafkaReset(traceId);
        }
    }

    private abstract class KafkaReplyProxy
    {
        protected final A2aProxy delegate;
        protected final long originId;
        protected final long routedId;
        protected final long initialId;
        protected final long replyId;
        protected final String topic;
        protected final A2aKafkaRecord filter;
        protected final A2aKafkaModel replyModel;
        protected final Deque<StagedReply> staged;
        protected final Deque<StagedReply> freeStaged;

        protected MessageConsumer kafka;
        protected int state;
        protected KafkaReplyDecoder decoder;

        private int decodeSlot = NO_SLOT;
        private int decodeSlotOffset;
        private int encodeSlot = NO_SLOT;
        private int encodeProduced;

        protected long initialSeq;
        protected long initialAck;
        protected int initialMax;

        protected long replySeq;
        protected long replyAck;
        protected int replyMax;
        protected int replyPad;

        private KafkaReplyProxy(
            long originId,
            long routedId,
            A2aProxy delegate,
            String topic,
            A2aKafkaRecord filter)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.delegate = delegate;
            this.topic = topic;
            this.filter = filter;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.replyModel = A2aKafkaModel.reader(delegate.binding.repliesModel, modelBuffer, this::onReplyResumed);
            this.staged = new ArrayDeque<>();
            this.freeStaged = new ArrayDeque<>();
            this.decoder = replyModel.identity() ? decodeEventStart : decodeStagedStart;
        }

        protected abstract KafkaBeginExFW kafkaBeginEx();

        protected void doKafkaBegin(
            long traceId,
            long affinity)
        {
            state = StreamState.openingInitial(state);

            kafka = newKafkaStream(this::onKafkaMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                initialMax, traceId, delegate.authorization, affinity, kafkaBeginEx());
        }

        protected void doKafkaEnd(
            long traceId)
        {
            if (kafka != null && !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doEnd(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, delegate.authorization);
            }
        }

        protected void doKafkaAbort(
            long traceId)
        {
            if (kafka != null && !StreamState.initialClosed(state))
            {
                state = StreamState.abortingInitial(StreamState.closeInitial(state));

                doAbort(kafka, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, delegate.authorization);
            }
        }

        private void doKafkaReset(
            long traceId)
        {
            if (kafka != null && !StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doReset(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, delegate.authorization, emptyRO);
            }
        }

        private void doKafkaWindow(
            long traceId)
        {
            if (kafka != null && !StreamState.replyClosed(state))
            {
                state = StreamState.openReply(state);

                doWindow(kafka, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, delegate.authorization, 0L, replyPad);
            }
        }

        protected void flushKafkaWindow(
            long traceId)
        {
            if (!replyModel.identity())
            {
                processStaged(traceId);

                replyAck = replySeq - decodeSlotOffset;
                replyMax = decodePool.slotCapacity();
                replyPad = 0;
                doKafkaWindow(traceId);
            }
            else if (StreamState.replyOpened(delegate.state))
            {
                replyAck = replySeq - (delegate.replySeq - delegate.replyAck);
                replyMax = delegate.replyMax;
                replyPad = delegate.replyPad;
                doKafkaWindow(traceId);
            }
        }

        protected void cleanup(
            long traceId)
        {
            decoder = decodeEventIgnore;
            releaseStaged();
            doKafkaAbort(traceId);
            doKafkaReset(traceId);
        }

        private void finish(
            long traceId)
        {
            decoder = decodeEventIgnore;
            releaseStaged();
            delegate.doA2aEnd(traceId);
            doKafkaEnd(traceId);
        }

        private void reject(
            long traceId,
            int code,
            String message)
        {
            decoder = decodeEventIgnore;
            releaseStaged();
            delegate.doA2aReset(traceId, code, message);
            delegate.doA2aAbort(traceId);
            delegate.releaseGuardSession();
            doKafkaEnd(traceId);
        }

        private void releaseStaged()
        {
            if (decodeSlot != NO_SLOT)
            {
                decodePool.release(decodeSlot);
                decodeSlot = NO_SLOT;
            }

            if (encodeSlot != NO_SLOT)
            {
                encodePool.release(encodeSlot);
                encodeSlot = NO_SLOT;
            }

            decodeSlotOffset = 0;
            freeStaged.addAll(staged);
            staged.clear();
        }

        private void stageStart(
            long traceId,
            int flags,
            OctetsFW payload,
            OctetsFW extension)
        {
            final StagedReply reply = freeStaged.isEmpty() ? new StagedReply() : freeStaged.removeFirst();
            reply.headers.visit(extension);
            reply.length = 0;
            reply.sent = 0;
            reply.frames = 0;
            reply.terminator = payload == null;
            reply.phase = reply.terminator ? StagedPhase.READY : StagedPhase.RECEIVING;
            staged.addLast(reply);

            if (reply.terminator)
            {
                processStaged(traceId);
            }
            else
            {
                stagePayload(traceId, reply, flags, payload);
            }
        }

        private void stageFragment(
            long traceId,
            int flags,
            OctetsFW payload)
        {
            stagePayload(traceId, staged.peekLast(), flags, payload);
        }

        private void stagePayload(
            long traceId,
            StagedReply reply,
            int flags,
            OctetsFW payload)
        {
            final int size = payload.sizeof();

            if (decodeSlot == NO_SLOT)
            {
                decodeSlot = decodePool.acquire(replyId);
            }

            if (decodeSlot == NO_SLOT || decodeSlotOffset + size > decodePool.slotCapacity())
            {
                delegate.cleanup(traceId);
            }
            else
            {
                decodePool.buffer(decodeSlot).putBytes(decodeSlotOffset, payload.buffer(), payload.offset(), size);
                decodeSlotOffset += size;
                reply.length += size;

                if (hasFin(flags))
                {
                    reply.phase = StagedPhase.READY;
                    decoder = delegate.operation.streaming ? decodeStagedStart : decodeEventIgnore;
                    processStaged(traceId);
                }
                else
                {
                    decoder = decodeStagedFragment;
                }
            }
        }

        private void processStaged(
            long traceId)
        {
            while (stepStaged(traceId))
            {
            }
        }

        private boolean stepStaged(
            long traceId)
        {
            final StagedReply head = staged.peekFirst();
            boolean progress = false;

            if (head != null)
            {
                switch (head.phase)
                {
                case READY:
                    progress = head.terminator ? endStaged(traceId, head) : transformStaged(traceId, head);
                    break;
                case EMITTING:
                    progress = emitStaged(traceId, head);
                    break;
                default:
                    break;
                }
            }

            return progress;
        }

        private boolean endStaged(
            long traceId,
            StagedReply head)
        {
            staged.removeFirst();
            endEvents(traceId, head.headers);
            freeStaged.addLast(head);

            return false;
        }

        private boolean transformStaged(
            long traceId,
            StagedReply head)
        {
            if (encodeSlot == NO_SLOT)
            {
                encodeSlot = encodePool.acquire(replyId);
            }

            boolean progress = false;

            if (encodeSlot == NO_SLOT)
            {
                delegate.cleanup(traceId);
            }
            else
            {
                encodeProduced = 0;

                final A2aKafkaModel.Result result = replyModel.transform(traceId, delegate.binding.id, delegate.authorization,
                    INIT | FIN, decodePool.buffer(decodeSlot), 0, head.length, this::onReplyOutput);

                progress = onReplyTransformed(traceId, head, result.status());
            }

            return progress;
        }

        private void onReplyOutput(
            DirectBufferEx buffer,
            int index,
            int length)
        {
            if (encodeProduced + length <= encodePool.slotCapacity())
            {
                encodePool.buffer(encodeSlot).putBytes(encodeProduced, buffer, index, length);
            }

            encodeProduced += length;
        }

        private boolean onReplyTransformed(
            long traceId,
            StagedReply head,
            ModelStatus status)
        {
            boolean progress = false;

            if (status == ModelStatus.COMPLETE && encodeProduced <= encodePool.slotCapacity())
            {
                head.phase = StagedPhase.EMITTING;
                progress = true;
            }
            else if (status == ModelStatus.SUSPENDED)
            {
                head.phase = StagedPhase.SUSPENDED;
            }
            else
            {
                reject(traceId, JSON_RPC_INTERNAL_ERROR, "Internal error");
            }

            return progress;
        }

        private void onReplyResumed()
        {
            final StagedReply head = staged.peekFirst();

            if (head != null && head.phase == StagedPhase.SUSPENDED)
            {
                final long traceId = supplyTraceId.getAsLong();
                final A2aKafkaModel.Result result = replyModel.resume(traceId, delegate.binding.id, delegate.authorization,
                    this::onReplyOutput);

                onReplyTransformed(traceId, head, result.status());
                flushKafkaWindow(traceId);
            }
        }

        private boolean emitStaged(
            long traceId,
            StagedReply head)
        {
            boolean progress = false;

            if (head.frames > 0 && head.sent == encodeProduced)
            {
                completeStaged(traceId, head);
                progress = !StreamState.replyClosed(delegate.state);
            }
            else
            {
                final int remaining = encodeProduced - head.sent;
                final int chunk = Math.min(remaining, delegate.replyCredit());

                if (chunk > 0 || remaining == 0 && head.frames == 0)
                {
                    final int offset = head.sent;
                    final int flags = (head.frames == 0 ? INIT : 0) | (offset + chunk == encodeProduced ? FIN : 0);
                    Flyweight a2aEx = emptyRO;

                    if (head.frames == 0)
                    {
                        head.headers.deferred = encodeProduced - chunk;
                        a2aEx = a2aDataEx(head.headers);
                    }

                    head.sent += chunk;
                    head.frames++;

                    delegate.doA2aData(traceId, flags, chunk + delegate.replyPad, encodePool.buffer(encodeSlot), offset,
                        chunk, a2aEx);

                    progress = true;
                }
            }

            return progress;
        }

        private void completeStaged(
            long traceId,
            StagedReply head)
        {
            staged.removeFirst();
            freeStaged.addLast(head);

            final MutableDirectBufferEx buffer = decodePool.buffer(decodeSlot);
            buffer.putBytes(0, buffer, head.length, decodeSlotOffset - head.length);
            decodeSlotOffset -= head.length;

            encodePool.release(encodeSlot);
            encodeSlot = NO_SLOT;

            if (!delegate.operation.streaming)
            {
                finish(traceId);
            }
        }

        private void relayEvent(
            long traceId,
            int flags,
            OctetsFW payload,
            OctetsFW extension)
        {
            fetchHeaders.visit(extension);

            final boolean complete = hasFin(flags);
            final Flyweight a2aEx = a2aDataEx(fetchHeaders);

            delegate.doA2aData(traceId, flags, payload.sizeof() + delegate.replyPad, payload.buffer(), payload.offset(),
                payload.sizeof(), a2aEx);

            decoder = complete ? decodeEventStart : decodeEventFragment;

            if (complete && !delegate.operation.streaming)
            {
                finish(traceId);
            }
        }

        private void relayFragment(
            long traceId,
            int flags,
            OctetsFW payload)
        {
            delegate.doA2aData(traceId, flags, payload.sizeof() + delegate.replyPad, payload.buffer(), payload.offset(),
                payload.sizeof(), emptyRO);

            if (hasFin(flags))
            {
                decoder = decodeEventStart;

                if (!delegate.operation.streaming)
                {
                    finish(traceId);
                }
            }
        }

        private void endEvents(
            long traceId,
            OctetsFW extension)
        {
            fetchHeaders.visit(extension);
            endEvents(traceId, fetchHeaders);
        }

        private void endEvents(
            long traceId,
            A2aKafkaFetchHeaderHelper headers)
        {
            if (headers.status == STATUS_OK)
            {
                finish(traceId);
            }
            else if (delegate.replySeq == 0L)
            {
                reject(traceId, headers.status, headers.message);
            }
            else
            {
                decoder = decodeEventIgnore;
                delegate.doA2aAbort(traceId);
                doKafkaEnd(traceId);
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

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge >= replyAck;

            replySeq = sequence;
            replyAck = acknowledge;
            state = StreamState.openingReply(state);

            assert replyAck <= replySeq;

            flushKafkaWindow(traceId);
            delegate.doA2aBegin(traceId);
        }

        private void onKafkaData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final int reserved = data.reserved();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;
            assert replySeq <= replyAck + replyMax;

            decoder.decode(this, traceId, data.flags(), data.payload(), data.extension());

            flushKafkaWindow(traceId);
        }

        private void onKafkaEnd(
            EndFW end)
        {
            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();
            final long traceId = end.traceId();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            if (decoder == decodeEventStart || decoder == decodeEventFragment ||
                decoder == decodeStagedStart || decoder == decodeStagedFragment)
            {
                delegate.cleanup(traceId);
            }
            else if (staged.isEmpty())
            {
                finish(traceId);
            }
        }

        private void onKafkaAbort(
            AbortFW abort)
        {
            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();
            final long traceId = abort.traceId();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            delegate.onKafkaAbort(traceId);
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

            assert acknowledge <= sequence;
            assert acknowledge >= initialAck;

            initialAck = acknowledge;
            state = StreamState.closeInitial(state);

            assert initialAck <= initialSeq;

            delegate.onKafkaReset(traceId);
        }
    }

    private final class KafkaCorrelateProxy extends KafkaReplyProxy
    {
        private KafkaCorrelateProxy(
            long originId,
            long routedId,
            A2aProxy delegate,
            String topic,
            A2aKafkaRecord filter)
        {
            super(originId, routedId, delegate, topic, filter);
        }

        @Override
        protected KafkaBeginExFW kafkaBeginEx()
        {
            return kafkaBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .merged(m -> m
                    .capabilities(c -> c.set(FETCH_ONLY))
                    .topic(topic)
                    .partitionsItem(p -> p.partitionId(-1).partitionOffset(-2L))
                    .filtersItem(filter::filterHeaders))
                .build();
        }
    }

    private void decodeEventStart(
        KafkaReplyProxy proxy,
        long traceId,
        int flags,
        OctetsFW payload,
        OctetsFW extension)
    {
        if (!hasInit(flags))
        {
            proxy.delegate.cleanup(traceId);
        }
        else if (payload == null)
        {
            proxy.endEvents(traceId, extension);
        }
        else
        {
            proxy.relayEvent(traceId, flags, payload, extension);
        }
    }

    private void decodeEventFragment(
        KafkaReplyProxy proxy,
        long traceId,
        int flags,
        OctetsFW payload,
        OctetsFW extension)
    {
        if (hasInit(flags) || payload == null)
        {
            proxy.delegate.cleanup(traceId);
        }
        else
        {
            proxy.relayFragment(traceId, flags, payload);
        }
    }

    private void decodeStagedStart(
        KafkaReplyProxy proxy,
        long traceId,
        int flags,
        OctetsFW payload,
        OctetsFW extension)
    {
        if (!hasInit(flags))
        {
            proxy.delegate.cleanup(traceId);
        }
        else
        {
            proxy.stageStart(traceId, flags, payload, extension);
        }
    }

    private void decodeStagedFragment(
        KafkaReplyProxy proxy,
        long traceId,
        int flags,
        OctetsFW payload,
        OctetsFW extension)
    {
        if (hasInit(flags) || payload == null)
        {
            proxy.delegate.cleanup(traceId);
        }
        else
        {
            proxy.stageFragment(traceId, flags, payload);
        }
    }

    private void decodeEventIgnore(
        KafkaReplyProxy proxy,
        long traceId,
        int flags,
        OctetsFW payload,
        OctetsFW extension)
    {
    }

    private Flyweight a2aDataEx(
        A2aKafkaFetchHeaderHelper headers)
    {
        final A2aDataExFW.Builder builder = a2aDataExRW.wrap(extBuffer, 0, extBuffer.capacity())
            .typeId(a2aTypeId);
        final int deferred = headers.deferred;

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

    private MessageConsumer newKafkaStream(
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
