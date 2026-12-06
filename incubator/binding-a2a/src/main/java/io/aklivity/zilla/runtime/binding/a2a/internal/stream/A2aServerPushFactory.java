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
package io.aklivity.zilla.runtime.binding.a2a.internal.stream;

import static io.aklivity.zilla.runtime.engine.util.Flags.COMPLETE;
import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.StringReader;
import java.util.HashMap;
import java.util.Map;

import jakarta.json.Json;
import jakarta.json.JsonArray;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonException;
import jakarta.json.JsonObject;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;

import io.aklivity.zilla.runtime.binding.a2a.internal.A2aConfiguration;
import io.aklivity.zilla.runtime.binding.a2a.internal.config.A2aBindingConfig;
import io.aklivity.zilla.runtime.binding.a2a.internal.push.A2aPushRegistration;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.EngineConfiguration;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;
import io.aklivity.zilla.runtime.engine.store.StoreHandler;

final class A2aServerPushFactory
{
    private static final String A2A_TYPE_NAME = "a2a";
    private static final String CFG_KEY_PREFIX = "a2a/push/cfg/";
    private static final String NODE_KEY_PREFIX = "a2a/push/node/";
    private static final String KEY_SEPARATOR = "/";

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final FlushFW flushRO = new FlushFW();
    private final WindowFW windowRO = new WindowFW();
    private final ResetFW resetRO = new ResetFW();

    private final OctetsFW emptyRO = new OctetsFW().wrap(new UnsafeBufferEx(), 0, 0);

    private final A2aBeginExFW.Builder a2aBeginExRW = new A2aBeginExFW.Builder();

    private final A2aServerFactory server;
    private final A2aConfiguration config;
    private final EngineContext context;
    private final MutableDirectBufferEx extBuffer;
    private final long affinity;
    private final int a2aTypeId;
    private final int decodeMax;
    private final String rosterKey;
    private final Map<String, A2aPushTask> tasks = new HashMap<>();

    A2aServerPushFactory(
        A2aServerFactory server,
        A2aConfiguration config,
        EngineContext context)
    {
        this.server = server;
        this.config = config;
        this.context = context;
        this.extBuffer = new UnsafeBufferEx(new byte[context.writeBuffer().capacity()]);
        this.affinity = context.affinity();
        this.a2aTypeId = context.supplyTypeId(A2A_TYPE_NAME);
        this.decodeMax = context.bufferPool().slotCapacity();
        this.rosterKey = NODE_KEY_PREFIX + new EngineConfiguration(config).nodeInstanceId() + KEY_SEPARATOR + context.index();
    }

    void register(
        A2aBindingConfig binding,
        A2aPushRegistration registration)
    {
        final StoreHandler store = binding.pushStore;
        final String cfgKey = cfgKey(registration.agent(), registration.taskId());

        store.get(cfgKey, (key, value) ->
        {
            final JsonArray configs = merge(value, registration);

            store.put(cfgKey, configs.toString(), null, k -> enroll(binding, registration, cfgKey));
        });
    }

    void detach(
        long bindingId)
    {
        tasks.values().removeIf(task -> task.close(bindingId));
    }

    private void enroll(
        A2aBindingConfig binding,
        A2aPushRegistration registration,
        String cfgKey)
    {
        final StoreHandler store = binding.pushStore;

        store.get(rosterKey, (key, value) ->
        {
            final JsonArray roster = enrolled(value, cfgKey);

            store.put(rosterKey, roster.toString(), null, k -> open(binding, registration.agent(), registration.taskId()));
        });
    }

    private void open(
        A2aBindingConfig binding,
        String agent,
        String taskId)
    {
        final String taskKey = binding.id + KEY_SEPARATOR + cfgKey(agent, taskId);

        tasks.computeIfAbsent(taskKey, k -> new A2aPushTask(binding, agent, taskId)).open();
    }

    private static String cfgKey(
        String agent,
        String taskId)
    {
        return CFG_KEY_PREFIX + (agent != null ? agent : "") + KEY_SEPARATOR + taskId;
    }

    private static JsonArray merge(
        String value,
        A2aPushRegistration registration)
    {
        final JsonArrayBuilder configs = Json.createArrayBuilder();

        for (JsonValue existing : arrayOf(value))
        {
            if (!(existing instanceof JsonObject config) || !registration.configId().equals(config.getString("id", null)))
            {
                configs.add(existing);
            }
        }

        final var entry = Json.createObjectBuilder()
            .add("id", registration.configId())
            .add("url", registration.webhook());

        if (registration.token() != null)
        {
            entry.add("token", registration.token());
        }

        if (registration.scheme() != null)
        {
            entry.add("scheme", registration.scheme());
        }

        if (registration.credentials() != null)
        {
            entry.add("credentials", registration.credentials());
        }

        return configs.add(entry).build();
    }

    private static JsonArray enrolled(
        String value,
        String cfgKey)
    {
        final JsonArrayBuilder roster = Json.createArrayBuilder();
        boolean present = false;

        for (JsonValue existing : arrayOf(value))
        {
            present |= existing instanceof JsonString key && cfgKey.equals(key.getString());
            roster.add(existing);
        }

        if (!present)
        {
            roster.add(cfgKey);
        }

        return roster.build();
    }

    private static JsonArray arrayOf(
        String value)
    {
        JsonArray array = JsonValue.EMPTY_JSON_ARRAY;

        if (value != null)
        {
            try
            {
                array = Json.createReader(new StringReader(value)).readArray();
            }
            catch (JsonException | IllegalStateException ex)
            {
                array = JsonValue.EMPTY_JSON_ARRAY;
            }
        }

        return array;
    }

    private final class A2aPushTask
    {
        private final A2aBindingConfig binding;
        private final String agent;
        private final String taskId;

        private A2aPushSubscribe subscribe;
        private int attempts;
        private long retryId = Signaler.NO_CANCEL_ID;

        private A2aPushTask(
            A2aBindingConfig binding,
            String agent,
            String taskId)
        {
            this.binding = binding;
            this.agent = agent;
            this.taskId = taskId;
        }

        private void open()
        {
            if (subscribe == null && retryId == Signaler.NO_CANCEL_ID)
            {
                subscribe = new A2aPushSubscribe(this);
                subscribe.doAppBegin(context.supplyTraceId());
            }
        }

        private boolean close(
            long bindingId)
        {
            final boolean closing = binding.id == bindingId;

            if (closing)
            {
                cancelRetry();

                if (subscribe != null)
                {
                    subscribe.cleanup(context.supplyTraceId());
                }
            }

            return closing;
        }

        private void onSubscribeClosed()
        {
            subscribe = null;

            final long delay = config.pushDeliveryBackoff().toMillis() << Math.min(attempts, config.pushDeliveryRetries());

            attempts++;
            retryId = context.signaler().signalAt(context.clock().millis() + delay, 0, id -> onRetry());
        }

        private void onRetry()
        {
            retryId = Signaler.NO_CANCEL_ID;
            open();
        }

        private void cancelRetry()
        {
            if (retryId != Signaler.NO_CANCEL_ID)
            {
                context.signaler().cancel(retryId);
                retryId = Signaler.NO_CANCEL_ID;
            }
        }
    }

    private final class A2aPushSubscribe
    {
        private final A2aPushTask task;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final byte[] body;

        private MessageConsumer app;
        private int state;
        private int bodyProgress;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private int initialPad;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private A2aPushSubscribe(
            A2aPushTask task)
        {
            this.task = task;
            this.originId = task.binding.id;
            this.routedId = task.binding.pushRouteId();
            this.initialId = context.supplyInitialId(routedId);
            this.replyId = context.supplyReplyId(initialId);
            this.body = Json.createObjectBuilder().add("id", task.taskId).build().toString().getBytes(UTF_8);
        }

        private void doAppBegin(
            long traceId)
        {
            state = StreamState.openingInitial(state);

            final A2aBeginExFW beginEx = a2aBeginExRW
                .wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(a2aTypeId)
                .tasksSubscribe(b ->
                {
                    if (task.agent != null)
                    {
                        b.agent(task.agent);
                    }
                    b.taskId(task.taskId).contentLength(body.length);
                })
                .build();

            app = server.newStream(this::onAppMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                initialMax, traceId, 0L, affinity, beginEx);

            if (app == null)
            {
                onClosed(traceId);
            }
        }

        private void doAppData(
            long traceId)
        {
            final int window = Math.max(initialMax - (int) (initialSeq - initialAck) - initialPad, 0);
            final int length = Math.min(window, body.length - bodyProgress);

            if (length > 0)
            {
                final int reserved = length + initialPad;

                server.doData(app, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, 0L, COMPLETE, 0L, reserved, new UnsafeBufferEx(body), bodyProgress, length);

                initialSeq += reserved;
                bodyProgress += length;

                assert initialSeq <= initialAck + initialMax;
            }

            if (bodyProgress == body.length && !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                server.doEnd(app, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, 0L);
            }
        }

        private void cleanup(
            long traceId)
        {
            if (app != null && !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                state = StreamState.abortingInitial(state);
                server.doAbort(app, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, 0L);
            }

            if (app != null && !StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                server.doReset(app, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, 0L, emptyRO);
            }
        }

        private void onAppMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onAppBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onAppData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onAppEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onAppAbort(abort);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onAppFlush(flush);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onAppWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onAppReset(reset);
                break;
            default:
                break;
            }
        }

        private void onAppBegin(
            BeginFW begin)
        {
            state = StreamState.openingReply(state);
            replySeq = begin.sequence();
            replyAck = begin.acknowledge();
            replyMax = decodeMax;

            state = StreamState.openReply(state);
            server.doWindow(app, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                begin.traceId(), 0L, 0L, 0);
        }

        private void onAppData(
            DataFW data)
        {
            replySeq = data.sequence() + data.reserved();
            replyAck = replySeq;

            server.doWindow(app, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                data.traceId(), 0L, 0L, 0);
        }

        private void onAppFlush(
            FlushFW flush)
        {
            replySeq = flush.sequence() + flush.reserved();
        }

        private void onAppEnd(
            EndFW end)
        {
            state = StreamState.closeReply(state);
            onClosed(end.traceId());
        }

        private void onAppAbort(
            AbortFW abort)
        {
            state = StreamState.closeReply(state);
            onClosed(abort.traceId());
        }

        private void onAppWindow(
            WindowFW window)
        {
            state = StreamState.openInitial(state);
            initialAck = window.acknowledge();
            initialMax = window.maximum();
            initialPad = window.padding();

            doAppData(window.traceId());
        }

        private void onAppReset(
            ResetFW reset)
        {
            state = StreamState.closeInitial(state);
            onClosed(reset.traceId());
        }

        private void onClosed(
            long traceId)
        {
            cleanup(traceId);

            if (task.subscribe == this)
            {
                task.onSubscribeClosed();
            }
        }
    }
}
