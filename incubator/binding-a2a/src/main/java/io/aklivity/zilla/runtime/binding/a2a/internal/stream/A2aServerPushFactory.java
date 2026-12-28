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

import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.store.StoreHandler.NO_EXPIRY;
import static io.aklivity.zilla.runtime.engine.util.Flags.COMPLETE;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.StringReader;
import java.net.InetAddress;
import java.net.URI;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import jakarta.json.Json;
import jakarta.json.JsonArray;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonException;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;

import io.aklivity.zilla.runtime.binding.a2a.internal.A2aConfiguration;
import io.aklivity.zilla.runtime.binding.a2a.internal.A2aError;
import io.aklivity.zilla.runtime.binding.a2a.internal.config.A2aBindingConfig;
import io.aklivity.zilla.runtime.binding.a2a.internal.push.A2aPushProtectException;
import io.aklivity.zilla.runtime.binding.a2a.internal.push.A2aPushRegistration;
import io.aklivity.zilla.runtime.binding.a2a.internal.push.A2aPushTarget;
import io.aklivity.zilla.runtime.binding.a2a.internal.push.A2aPushUnprotectedException;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.A2aTaskState;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.HttpHeaderFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aDataExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aResetExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.binding.a2a.push.A2aPushProtection;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;
import io.aklivity.zilla.runtime.engine.store.StoreHandler;

final class A2aServerPushFactory
{
    private static final String A2A_TYPE_NAME = "a2a";
    private static final String HTTP_TYPE_NAME = "http";
    private static final String CFG_KEY_PREFIX = "a2a/push/cfg/";
    private static final String IDX_KEY_PREFIX = "a2a/push/idx/";
    private static final String KEY_SEPARATOR = "/";

    private static final String HTTP_HEADER_METHOD = ":method";
    private static final String HTTP_HEADER_SCHEME = ":scheme";
    private static final String HTTP_HEADER_AUTHORITY = ":authority";
    private static final String HTTP_HEADER_PATH = ":path";
    private static final String HTTP_HEADER_STATUS = ":status";
    private static final String HTTP_HEADER_CONTENT_TYPE = "content-type";
    private static final String HTTP_HEADER_A2A_VERSION = "a2a-version";
    private static final String HTTP_HEADER_NOTIFICATION_TOKEN = "x-a2a-notification-token";
    private static final String HTTP_HEADER_AUTHORIZATION = "authorization";
    private static final String HTTP_METHOD_POST = "POST";
    private static final String CONTENT_TYPE_A2A_JSON = "application/a2a+json";
    private static final String VERSION_CANONICAL = "1.0";
    private static final String PROTECT_FAILED = "push registration cannot be protected";
    private static final String SCHEME_DEFAULT = "Bearer";
    private static final Base64.Encoder PERSISTED_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder PERSISTED_DECODER = Base64.getUrlDecoder();
    private static final String STATUS_SUCCESSFUL_PREFIX = "2";

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final FlushFW flushRO = new FlushFW();
    private final WindowFW windowRO = new WindowFW();
    private final ResetFW resetRO = new ResetFW();
    private final HttpBeginExFW httpBeginExRO = new HttpBeginExFW();
    private final A2aDataExFW a2aDataExRO = new A2aDataExFW();
    private final OctetsFW emptyRO = new OctetsFW().wrap(new UnsafeBufferEx(), 0, 0);

    private final A2aResetExFW.Builder a2aResetExRW = new A2aResetExFW.Builder();
    private final HttpBeginExFW.Builder httpBeginExRW = new HttpBeginExFW.Builder();

    private final A2aServerFactory server;
    private final A2aConfiguration config;
    private final EngineContext context;
    private final MutableDirectBufferEx extBuffer;
    private final BufferPool decodePool;
    private final int a2aTypeId;
    private final int httpTypeId;
    private final int decodeMax;

    A2aServerPushFactory(
        A2aServerFactory server,
        A2aConfiguration config,
        EngineContext context)
    {
        this.server = server;
        this.config = config;
        this.context = context;
        this.extBuffer = new UnsafeBufferEx(new byte[context.writeBuffer().capacity()]);
        this.decodePool = context.bufferPool();
        this.a2aTypeId = context.supplyTypeId(A2A_TYPE_NAME);
        this.httpTypeId = context.supplyTypeId(HTTP_TYPE_NAME);
        this.decodeMax = decodePool.slotCapacity();
    }

    void register(
        A2aBindingConfig binding,
        A2aPushRegistration registration,
        Runnable denied,
        Consumer<String> replaced,
        Consumer<String> completed)
    {
        binding.pushStore.get(cfgKey(registration.scopedConfigId()), (key, value) ->
        {
            final String existing = principalOf(value);

            if (existing != null && !Objects.equals(existing, registration.principal()))
            {
                denied.run();
            }
            else
            {
                replaced.accept(value);
                write(binding, registration, completed);
            }
        });
    }

    private void write(
        A2aBindingConfig binding,
        A2aPushRegistration registration,
        Consumer<String> completed)
    {
        String entry = null;

        try
        {
            entry = entryOf(binding.pushProtection, registration).toString();
        }
        catch (A2aPushProtectException ex)
        {
            entry = null;
        }

        if (entry != null)
        {
            binding.pushStore.put(cfgKey(registration.scopedConfigId()), entry, NO_EXPIRY, completed);
        }
        else
        {
            completed.accept(PROTECT_FAILED);
        }
    }

    void learn(
        A2aBindingConfig binding,
        A2aPushRegistration registration,
        Consumer<String> completed)
    {
        write(binding, registration, error ->
        {
            if (error != null)
            {
                completed.accept(error);
            }
            else
            {
                index(binding, registration, completed);
            }
        });
    }

    void index(
        A2aBindingConfig binding,
        A2aPushRegistration registration,
        Consumer<String> completed)
    {
        final StoreHandler store = binding.pushStore;
        final String idxKey = idxKey(registration.agent(), registration.taskId());

        store.get(idxKey, (key, value) ->
            store.put(idxKey, enrolled(value, registration.scopedConfigId()).toString(), NO_EXPIRY, completed));
    }

    void discard(
        A2aBindingConfig binding,
        A2aPushRegistration registration,
        String replaced,
        Consumer<String> completed)
    {
        if (replaced != null)
        {
            binding.pushStore.put(cfgKey(registration.scopedConfigId()), replaced, NO_EXPIRY, completed);
        }
        else
        {
            binding.pushStore.delete(cfgKey(registration.scopedConfigId()), completed);
        }
    }

    void unregister(
        A2aBindingConfig binding,
        A2aPushRegistration registration,
        Consumer<String> completed)
    {
        final StoreHandler store = binding.pushStore;
        final String idxKey = idxKey(registration.agent(), registration.taskId());

        store.delete(cfgKey(registration.scopedConfigId()), error ->
        {
            if (error != null)
            {
                completed.accept(error);
            }
            else
            {
                store.get(idxKey, (key, value) ->
                {
                    final JsonArray remaining = withdrawn(value, registration.scopedConfigId());

                    if (remaining.isEmpty())
                    {
                        store.delete(idxKey, completed);
                    }
                    else
                    {
                        store.put(idxKey, remaining.toString(), NO_EXPIRY, completed);
                    }
                });
            }
        });
    }

    void read(
        A2aBindingConfig binding,
        String agent,
        String taskId,
        String principal,
        Consumer<List<A2aPushRegistration>> completed)
    {
        binding.pushStore.get(idxKey(agent, taskId), (key, value) ->
            collect(binding, arrayOf(value), 0, principal, new ArrayList<>(), completed));
    }

    void find(
        A2aBindingConfig binding,
        String agent,
        String taskId,
        String configId,
        String principal,
        Consumer<A2aPushRegistration> completed)
    {
        read(binding, agent, taskId, principal, registrations ->
            completed.accept(registrations.stream()
                .filter(r -> configId.equals(r.configId()))
                .findFirst()
                .orElse(null)));
    }

    static JsonObject configOf(
        A2aPushRegistration registration)
    {
        final JsonObjectBuilder config = Json.createObjectBuilder()
            .add("id", registration.configId())
            .add("taskId", registration.taskId())
            .add("url", registration.webhook());

        if (registration.token() != null)
        {
            config.add("token", registration.token());
        }

        if (registration.scheme() != null || registration.credentials() != null)
        {
            final JsonObjectBuilder authentication = Json.createObjectBuilder();

            if (registration.scheme() != null)
            {
                authentication.add("scheme", registration.scheme());
            }

            if (registration.credentials() != null)
            {
                authentication.add("credentials", registration.credentials());
            }

            config.add("authentication", authentication);
        }

        return config.build();
    }

    private void collect(
        A2aBindingConfig binding,
        JsonArray ids,
        int index,
        String principal,
        List<A2aPushRegistration> collected,
        Consumer<List<A2aPushRegistration>> completed)
    {
        if (index == ids.size())
        {
            completed.accept(collected);
        }
        else if (ids.get(index) instanceof JsonString id)
        {
            binding.pushStore.get(cfgKey(id.getString()), (key, value) ->
            {
                A2aPushRegistration registration = null;

                try
                {
                    registration = registrationOf(binding.pushProtection, id.getString(), value);
                }
                catch (A2aPushUnprotectedException ex)
                {
                    registration = null;
                }

                if (registration != null && Objects.equals(registration.principal(), principal))
                {
                    collected.add(registration);
                }

                collect(binding, ids, index + 1, principal, collected, completed);
            });
        }
        else
        {
            collect(binding, ids, index + 1, principal, collected, completed);
        }
    }

    MessageConsumer newStream(
        A2aBindingConfig binding,
        MessageConsumer sender,
        BeginFW begin,
        A2aBeginExFW beginEx)
    {
        return new A2aPushNotification(binding, sender, begin.originId(), begin.routedId(), begin.streamId(),
            begin.authorization(), beginEx.pushNotification().agent().asString(),
            beginEx.pushNotification().taskId().asString(),
            beginEx.pushNotification().correlationId().asString())::onNetMessage;
    }

    private static String cfgKey(
        String scopedConfigId)
    {
        return CFG_KEY_PREFIX + scopedConfigId;
    }

    private static String idxKey(
        String agent,
        String taskId)
    {
        return IDX_KEY_PREFIX + (agent != null ? agent : "") + KEY_SEPARATOR + taskId;
    }

    private static JsonObject entryOf(
        A2aPushProtection protection,
        A2aPushRegistration registration)
    {
        final JsonObjectBuilder entry = Json.createObjectBuilder()
            .add("agent", registration.agent() != null ? registration.agent() : "");

        if (registration.taskId() != null)
        {
            entry.add("taskId", registration.taskId());
        }

        entry.add("configId", registration.configId())
            .add("url", registration.webhook());

        if (registration.token() != null)
        {
            entry.add("token", protect(protection, registration.token()));
        }

        if (registration.scheme() != null)
        {
            entry.add("scheme", registration.scheme());
        }

        if (registration.credentials() != null)
        {
            entry.add("credentials", protect(protection, registration.credentials()));
        }

        if (registration.principal() != null)
        {
            entry.add("principal", registration.principal());
        }

        return entry.build();
    }

    private static String protect(
        A2aPushProtection protection,
        String value)
    {
        String persisted = value;

        if (protection != null)
        {
            final byte[] bytes = protection.protect(value.getBytes(UTF_8));

            if (bytes == null)
            {
                throw new A2aPushProtectException();
            }

            persisted = PERSISTED_ENCODER.encodeToString(bytes);
        }

        return persisted;
    }

    private static String unprotect(
        A2aPushProtection protection,
        String field,
        String value)
    {
        String unprotected = value;

        if (protection != null && value != null)
        {
            byte[] bytes = null;

            try
            {
                bytes = protection.unprotect(PERSISTED_DECODER.decode(value));
            }
            catch (IllegalArgumentException ex)
            {
                bytes = null;
            }

            if (bytes == null)
            {
                throw new A2aPushUnprotectedException(field);
            }

            unprotected = new String(bytes, UTF_8);
        }

        return unprotected;
    }

    private static String principalOf(
        String value)
    {
        String principal = null;

        if (value != null)
        {
            try
            {
                principal = Json.createReader(new StringReader(value)).readObject().getString("principal", null);
            }
            catch (JsonException | IllegalStateException | ClassCastException ex)
            {
                principal = null;
            }
        }

        return principal;
    }

    private static A2aPushRegistration registrationOf(
        A2aPushProtection protection,
        String scopedConfigId,
        String value)
    {
        A2aPushRegistration registration = null;

        if (value != null)
        {
            try
            {
                final JsonObject entry = Json.createReader(new StringReader(value)).readObject();

                registration = new A2aPushRegistration(
                    entry.getString("agent", ""),
                    entry.getString("taskId", null),
                    entry.getString("configId", null),
                    scopedConfigId,
                    entry.getString("url", null),
                    unprotect(protection, "token", entry.getString("token", null)),
                    entry.getString("scheme", null),
                    unprotect(protection, "credentials", entry.getString("credentials", null)),
                    entry.getString("principal", null));
            }
            catch (JsonException | IllegalStateException | ClassCastException ex)
            {
                registration = null;
            }
        }

        return registration;
    }

    private static JsonArray enrolled(
        String value,
        String scopedConfigId)
    {
        final JsonArrayBuilder ids = Json.createArrayBuilder();
        boolean present = false;

        for (JsonValue existing : arrayOf(value))
        {
            present |= existing instanceof JsonString id && scopedConfigId.equals(id.getString());
            ids.add(existing);
        }

        if (!present)
        {
            ids.add(scopedConfigId);
        }

        return ids.build();
    }

    private static JsonArray withdrawn(
        String value,
        String scopedConfigId)
    {
        final JsonArrayBuilder ids = Json.createArrayBuilder();

        for (JsonValue existing : arrayOf(value))
        {
            if (!(existing instanceof JsonString id) || !scopedConfigId.equals(id.getString()))
            {
                ids.add(existing);
            }
        }

        return ids.build();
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

    private static boolean terminal(
        A2aTaskState state)
    {
        return state == A2aTaskState.COMPLETED || state == A2aTaskState.FAILED ||
            state == A2aTaskState.CANCELED || state == A2aTaskState.REJECTED;
    }

    private static String hostOf(
        String url)
    {
        String host = null;

        try
        {
            host = URI.create(url).getHost();
        }
        catch (IllegalArgumentException ex)
        {
            host = null;
        }

        return host;
    }

    private final class A2aPushNotification
    {
        private final A2aBindingConfig binding;
        private final MessageConsumer sender;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final long authorization;
        private final String agent;
        private final String taskId;
        private final String correlationId;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private int eventSlot = NO_SLOT;
        private int eventLimit;
        private boolean decodedTerminal;
        private A2aPushDelivery delivery;

        private A2aPushNotification(
            A2aBindingConfig binding,
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long authorization,
            String agent,
            String taskId,
            String correlationId)
        {
            this.binding = binding;
            this.sender = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = context.supplyReplyId(initialId);
            this.authorization = authorization;
            this.agent = agent != null ? agent : "";
            this.taskId = taskId;
            this.correlationId = correlationId;
            this.initialMax = decodeMax;
        }

        private void onNetMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onNetBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onNetData(data);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onNetFlush(flush);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onNetEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onNetAbort(abort);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onNetWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onNetReset(reset);
                break;
            default:
                break;
            }
        }

        private void onNetBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();

            initialSeq = begin.sequence();
            initialAck = begin.acknowledge();
            state = StreamState.openingInitial(state);

            eventSlot = decodePool.acquire(initialId);

            if (eventSlot == NO_SLOT)
            {
                doNetReset(traceId, A2aError.INTERNAL_ERROR.code(), A2aError.INTERNAL_ERROR.message());
            }
            else
            {
                state = StreamState.openInitial(state);
                doNetBegin(traceId);
                doNetWindow(traceId);
            }
        }

        private void onNetData(
            DataFW data)
        {
            final long traceId = data.traceId();
            final OctetsFW payload = data.payload();
            final int reserved = data.reserved();

            initialSeq = data.sequence() + reserved;

            if (initialSeq > initialAck + initialMax || payload == null || eventLimit + payload.sizeof() > decodeMax)
            {
                doNetReset(traceId, A2aError.INTERNAL_ERROR.code(), A2aError.INTERNAL_ERROR.message());
            }
            else
            {
                decodePool.buffer(eventSlot).putBytes(eventLimit, payload.buffer(), payload.offset(), payload.sizeof());
                eventLimit += payload.sizeof();

                final OctetsFW extension = data.extension();

                if (extension.sizeof() > 0)
                {
                    final A2aDataExFW dataEx = a2aDataExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit());

                    decodedTerminal = dataEx != null && terminalOf(dataEx);
                }

                if ((data.flags() & FIN) != 0)
                {
                    onEventReceived(traceId);
                }
                else if (initialSeq == initialAck + initialMax)
                {
                    doNetReset(traceId, A2aError.INTERNAL_ERROR.code(), A2aError.INTERNAL_ERROR.message());
                }
            }
        }

        private void onNetFlush(
            FlushFW flush)
        {
            initialSeq = flush.sequence() + flush.reserved();
        }

        private void onNetEnd(
            EndFW end)
        {
            state = StreamState.closeInitial(state);
        }

        private void onNetAbort(
            AbortFW abort)
        {
            state = StreamState.closeInitial(state);
            cleanup(abort.traceId());
        }

        private void onNetWindow(
            WindowFW window)
        {
            replyAck = window.acknowledge();
            replyMax = window.maximum();
            state = StreamState.openReply(state);
        }

        private void onNetReset(
            ResetFW reset)
        {
            state = StreamState.closeReply(state);
            cleanup(reset.traceId());
        }

        private void onEventReceived(
            long traceId)
        {
            binding.pushStore.get(cfgKey(correlationId), (key, value) ->
            {
                try
                {
                    final A2aPushRegistration registration = registrationOf(binding.pushProtection, correlationId, value);

                    if (registration != null && matches(registration))
                    {
                        delivery = new A2aPushDelivery(this, registration);
                        delivery.start(context.supplyTraceId());
                    }
                    else
                    {
                        doNetReset(traceId, A2aError.TASK_NOT_FOUND.code(), A2aError.TASK_NOT_FOUND.message());
                    }
                }
                catch (A2aPushUnprotectedException ex)
                {
                    doNetReset(traceId, A2aError.INTERNAL_ERROR.code(), A2aError.INTERNAL_ERROR.message());
                }
            });
        }

        private boolean matches(
            A2aPushRegistration registration)
        {
            return agent.equals(registration.agent()) &&
                (registration.taskId() == null || registration.taskId().equals(taskId));
        }

        private boolean terminalOf(
            A2aDataExFW dataEx)
        {
            return dataEx.kind() == A2aDataExFW.KIND_TASK
                ? terminal(dataEx.task().state().get())
                : dataEx.kind() == A2aDataExFW.KIND_STATUS_UPDATE && terminal(dataEx.statusUpdate().state().get());
        }

        private void onDeliveryCompleted(
            long traceId,
            A2aPushRegistration registration)
        {
            if (decodedTerminal)
            {
                unregister(binding, registration, ignored -> doNetEnd(traceId));
            }
            else
            {
                doNetEnd(traceId);
            }
        }

        private void doNetBegin(
            long traceId)
        {
            state = StreamState.openingReply(state);

            server.doBegin(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId,
                authorization, 0L, emptyRO);
        }

        private void doNetWindow(
            long traceId)
        {
            server.doWindow(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, 0L, 0);
        }

        private void doNetEnd(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                server.doEnd(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization);
            }

            cleanupSlot();
        }

        private void doNetReset(
            long traceId,
            int code,
            String message)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                final A2aResetExFW resetEx = a2aResetExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(a2aTypeId)
                    .error(e -> e.code(code).message(message))
                    .build();

                server.doReset(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, resetEx);
            }

            cleanup(traceId);
        }

        private void cleanup(
            long traceId)
        {
            if (delivery != null)
            {
                delivery.cancel(traceId);
                delivery = null;
            }

            cleanupSlot();
        }

        private void cleanupSlot()
        {
            if (eventSlot != NO_SLOT)
            {
                decodePool.release(eventSlot);
                eventSlot = NO_SLOT;
            }
        }
    }

    private final class A2aPushDelivery
    {
        private final A2aPushNotification event;
        private final A2aPushRegistration registration;
        private final A2aPushTarget target;

        private A2aPushAttempt attempt;
        private int attempts;
        private int sent;
        private long retryId = Signaler.NO_CANCEL_ID;

        private A2aPushDelivery(
            A2aPushNotification event,
            A2aPushRegistration registration)
        {
            this.event = event;
            this.registration = registration;
            this.target = new A2aPushTarget(registration.configId(), registration.webhook(), registration.token(),
                registration.scheme(), registration.credentials());
        }

        private void start(
            long traceId)
        {
            InetAddress[] addresses = null;

            try
            {
                addresses = context.resolveHost(hostOf(target.url()));
            }
            catch (Exception ex)
            {
                addresses = null;
            }

            if (addresses == null)
            {
                onFailed(traceId);
            }
            else if (!event.binding.pushPolicy.permits(target.url(), addresses))
            {
                finish(traceId);
            }
            else
            {
                sent = 0;
                attempt = new A2aPushAttempt(this);
                attempt.doBegin(traceId);
            }
        }

        private void pump(
            long traceId)
        {
            if (attempt != null)
            {
                final MutableDirectBufferEx buffer = decodePool.buffer(event.eventSlot);

                sent += attempt.doData(buffer, sent, event.eventLimit - sent);

                if (sent == event.eventLimit)
                {
                    attempt.doEnd(traceId);
                }
            }
        }

        private void onAccepted(
            long traceId)
        {
            finish(traceId);
        }

        private void onRejected(
            long traceId,
            int status)
        {
            if (status >= 500 || status == 0)
            {
                onFailed(traceId);
            }
            else
            {
                finish(traceId);
            }
        }

        private void onFailed(
            long traceId)
        {
            if (attempt != null)
            {
                attempt.cleanup(traceId);
                attempt = null;
            }

            if (attempts < config.pushDeliveryRetries())
            {
                final long delay = config.pushDeliveryBackoff().toMillis() << attempts;

                attempts++;
                retryId = context.signaler().signalAt(context.clock().millis() + delay, 0, id -> onRetry());
            }
            else
            {
                finish(traceId);
            }
        }

        private void onRetry()
        {
            retryId = Signaler.NO_CANCEL_ID;
            start(context.supplyTraceId());
        }

        private void onAttemptWindow(
            long traceId)
        {
            pump(traceId);
        }

        private void cancel(
            long traceId)
        {
            cancelRetry();

            if (attempt != null)
            {
                attempt.cleanup(traceId);
                attempt = null;
            }
        }

        private void finish(
            long traceId)
        {
            cancel(traceId);
            event.onDeliveryCompleted(traceId, registration);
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


    private final class A2aPushAttempt
    {
        private final A2aPushDelivery delivery;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;

        private MessageConsumer http;
        private int state;
        private int status;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private int initialPad;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private A2aPushAttempt(
            A2aPushDelivery delivery)
        {
            this.delivery = delivery;
            this.originId = delivery.event.binding.id;
            this.routedId = delivery.event.binding.pushExitId;
            this.initialId = context.supplyInitialId(routedId);
            this.replyId = context.supplyReplyId(initialId);
        }

        private void doBegin(
            long traceId)
        {
            final A2aPushTarget target = delivery.target;
            final URI uri = URI.create(target.url());
            final String authority = String.format("%s:%d", uri.getHost(),
                uri.getPort() != -1 ? uri.getPort() : "https".equals(uri.getScheme()) ? 443 : 80);
            final String path = uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath();

            final HttpBeginExFW.Builder builder = httpBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(HTTP_HEADER_METHOD).value(HTTP_METHOD_POST))
                .headersItem(h -> h.name(HTTP_HEADER_SCHEME).value(uri.getScheme()))
                .headersItem(h -> h.name(HTTP_HEADER_AUTHORITY).value(authority))
                .headersItem(h -> h.name(HTTP_HEADER_PATH).value(path))
                .headersItem(h -> h.name(HTTP_HEADER_CONTENT_TYPE).value(CONTENT_TYPE_A2A_JSON))
                .headersItem(h -> h.name(HTTP_HEADER_A2A_VERSION).value(VERSION_CANONICAL));

            if (target.token() != null)
            {
                builder.headersItem(h -> h.name(HTTP_HEADER_NOTIFICATION_TOKEN).value(target.token()));
            }

            if (target.credentials() != null)
            {
                final String scheme = target.scheme() != null ? target.scheme() : SCHEME_DEFAULT;

                builder.headersItem(h -> h.name(HTTP_HEADER_AUTHORIZATION).value(scheme + " " + target.credentials()));
            }

            state = StreamState.openingInitial(state);

            http = server.newStream(this::onHttpMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                initialMax, traceId, 0L, 0L, builder.build());

            if (http == null)
            {
                delivery.onFailed(traceId);
            }
        }

        private int doData(
            DirectBufferEx buffer,
            int offset,
            int length)
        {
            final int window = Math.max(initialMax - (int) (initialSeq - initialAck) - initialPad, 0);
            final int written = Math.min(window, length);

            if (written > 0)
            {
                final int reserved = written + initialPad;

                server.doData(http, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    0L, 0L, COMPLETE, 0L, reserved, buffer, offset, written);

                initialSeq += reserved;

                assert initialSeq <= initialAck + initialMax;
            }

            return written;
        }

        private void doEnd(
            long traceId)
        {
            if (http != null && !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                server.doEnd(http, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, 0L);
            }
        }

        private void cleanup(
            long traceId)
        {
            if (http != null && !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                state = StreamState.abortingInitial(state);
                server.doAbort(http, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, 0L);
            }

            if (http != null && !StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                server.doReset(http, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, 0L, emptyRO);
            }
        }

        private void onHttpMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onHttpBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onHttpData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onHttpEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onHttpAbort(abort);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onHttpWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onHttpReset(reset);
                break;
            default:
                break;
            }
        }

        private void onHttpBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();
            final OctetsFW extension = begin.extension();
            final HttpBeginExFW httpBeginEx = extension.sizeof() > 0
                ? httpBeginExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit())
                : null;
            final HttpHeaderFW statusHeader = httpBeginEx != null
                ? httpBeginEx.headers().matchFirst(h -> HTTP_HEADER_STATUS.equals(h.name().asString()))
                : null;
            final String value = statusHeader != null ? statusHeader.value().asString() : null;

            state = StreamState.openingReply(state);
            replySeq = begin.sequence();
            replyAck = begin.acknowledge();
            replyMax = decodeMax;
            status = value != null ? Integer.parseInt(value) : 0;

            state = StreamState.openReply(state);
            server.doWindow(http, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, 0L, 0L, 0);

            if (value != null && !value.startsWith(STATUS_SUCCESSFUL_PREFIX) && current())
            {
                delivery.onRejected(traceId, status);
            }
        }

        private void onHttpData(
            DataFW data)
        {
            replySeq = data.sequence() + data.reserved();
            replyAck = replySeq;

            server.doWindow(http, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                data.traceId(), 0L, 0L, 0);
        }

        private void onHttpEnd(
            EndFW end)
        {
            state = StreamState.closeReply(state);

            if (!current())
            {
                cleanup(end.traceId());
            }
            else if (status >= 200 && status < 300)
            {
                delivery.onAccepted(end.traceId());
            }
            else
            {
                delivery.onRejected(end.traceId(), status);
            }
        }

        private void onHttpAbort(
            AbortFW abort)
        {
            state = StreamState.closeReply(state);

            if (current())
            {
                delivery.onRejected(abort.traceId(), 0);
            }
        }

        private void onHttpWindow(
            WindowFW window)
        {
            state = StreamState.openInitial(state);
            initialAck = window.acknowledge();
            initialMax = window.maximum();
            initialPad = window.padding();

            if (current())
            {
                delivery.onAttemptWindow(window.traceId());
            }
        }

        private boolean current()
        {
            return delivery.attempt == this;
        }

        private void onHttpReset(
            ResetFW reset)
        {
            state = StreamState.closeInitial(state);

            if (current())
            {
                delivery.onRejected(reset.traceId(), 0);
            }
        }
    }
}
