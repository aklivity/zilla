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
package io.aklivity.zilla.runtime.binding.sse.internal.stream;

import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.util.Flags.COMPLETE;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.agrona.BitUtil.SIZE_OF_BYTE;
import static org.agrona.LangUtil.rethrowUnchecked;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.time.Clock;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.LongUnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.json.Json;
import jakarta.json.JsonObjectBuilder;

import org.agrona.collections.Long2ObjectHashMap;

import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.ModelConfig;
import io.aklivity.zilla.runtime.binding.sse.internal.SseBinding;
import io.aklivity.zilla.runtime.binding.sse.internal.SseConfiguration;
import io.aklivity.zilla.runtime.binding.sse.internal.config.SseBindingConfig;
import io.aklivity.zilla.runtime.binding.sse.internal.config.SseModel;
import io.aklivity.zilla.runtime.binding.sse.internal.config.SseRouteConfig;
import io.aklivity.zilla.runtime.binding.sse.internal.types.Array32FW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.sse.internal.types.HttpHeaderFW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.String8FW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.stream.Capability;
import io.aklivity.zilla.runtime.binding.sse.internal.types.stream.ChallengeFW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.stream.HttpChallengeExFW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.stream.HttpDataExFW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.stream.SseBeginExFW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.stream.SseDataExFW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.stream.SseEndExFW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.budget.BudgetDebit;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.limit.RouteAdmission;
import io.aklivity.zilla.runtime.engine.limit.RoutePermit;
import io.aklivity.zilla.runtime.engine.model.ModelHandler;

public final class SseServerFactory implements SseStreamFactory
{
    private static final String HTTP_TYPE_NAME = "http";

    private static final OctetsFW EMPTY_OCTETS = new OctetsFW().wrap(new UnsafeBufferEx(new byte[0]), 0, 0);

    private static final String8FW HEADER_NAME_METHOD = new String8FW(":method");
    private static final String8FW HEADER_NAME_SCHEME = new String8FW(":scheme");
    private static final String8FW HEADER_NAME_AUTHORITY = new String8FW(":authority");
    private static final String8FW HEADER_NAME_PATH = new String8FW(":path");
    private static final String8FW HEADER_NAME_STATUS = new String8FW(":status");
    private static final String8FW HEADER_NAME_RETRY_AFTER = new String8FW("retry-after");
    private static final String8FW HEADER_NAME_ACCEPT = new String8FW("accept");
    private static final String8FW HEADER_NAME_LAST_EVENT_ID = new String8FW("last-event-id");
    private static final String8FW HEADER_NAME_CONTENT_LENGTH = new String8FW("content-length");
    private static final String8FW HEADER_NAME_EVENT_ID = new String8FW("id");
    private static final String8FW HEADER_NAME_EVENT_TYPE = new String8FW("type");

    private static final String16FW HEADER_VALUE_STATUS_405 = new String16FW("405");
    private static final String16FW HEADER_VALUE_STATUS_429 = new String16FW("429");
    private static final String16FW HEADER_VALUE_STATUS_400 = new String16FW("400");
    private static final String16FW HEADER_VALUE_METHOD_GET = new String16FW("GET");
    private static final String16FW HEADER_VALUE_CONTENT_LENGTH_0 = new String16FW("0");

    private static final Pattern QUERY_PARAMS_PATTERN = Pattern.compile("(?<path>[^?]*)(?<query>[\\?].*)");
    private static final Pattern LAST_EVENT_ID_PATTERN = Pattern.compile("(\\?|&)lastEventId=(?<lastEventId>[^&]*)(&|$)");

    private static final String8FW LAST_EVENT_ID_NULL = new String8FW(null);

    private static final byte ASCII_COLON = 0x3a;
    private static final String METHOD_PROPERTY = "method";
    private static final String HEADERS_PROPERTY = "headers";

    private static final int MAXIMUM_LAST_EVENT_ID_SIZE = 254;

    private static final int CHALLENGE_CAPABILITIES_MASK = 1 << Capability.CHALLENGE.ordinal();
    private static final int FRAMING_CAPABILITIES_MASK = 1 << Capability.FRAMING.ordinal();

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final FlushFW flushRO = new FlushFW();

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();

    private final ChallengeFW challengeRO = new ChallengeFW();
    private final WindowFW windowRO = new WindowFW();
    private final ResetFW resetRO = new ResetFW();

    private final SseBeginExFW.Builder sseBeginExRW = new SseBeginExFW.Builder();
    private final HttpDataExFW.Builder httpDataExRW = new HttpDataExFW.Builder();

    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();

    private final HttpBeginExFW httpBeginExRO = new HttpBeginExFW();
    private final HttpBeginExFW.Builder httpBeginExRW = new HttpBeginExFW.Builder();

    private final HttpChallengeExFW httpChallengeExRO = new HttpChallengeExFW();

    private final SseDataExFW sseDataExRO = new SseDataExFW();
    private final SseEndExFW sseEndExRO = new SseEndExFW();

    private final HttpDecodeHelper httpHelper = new HttpDecodeHelper();

    private final String8FW challengeEventType;
    private final OctetsFW challengeEventRO = new OctetsFW();

    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx challengeBuffer;
    private final MutableDirectBufferEx extBuffer;
    private final BufferPool bufferPool;
    private final BindingHandler streamFactory;
    private final LongUnaryOperator supplyInitialId;
    private final LongUnaryOperator supplyReplyId;
    private final LongSupplier supplyTraceId;
    private final EngineContext context;
    private final int httpTypeId;
    private final int sseTypeId;

    private final Long2ObjectHashMap<SseBindingConfig> bindings;
    private final Consumer<Array32FW.Builder<HttpHeaderFW.Builder, HttpHeaderFW>> setHttpResponseHeaders;
    private final Function<ModelConfig, ModelHandler> supplyModel;
    private final MutableDirectBufferEx modelBuffer;
    private final OctetsFW contentRO = new OctetsFW();

    private final Clock clock;

    public SseServerFactory(
        SseConfiguration config,
        EngineContext context)
    {
        this.writeBuffer = context.writeBuffer();
        this.clock = context.clock();
        this.challengeBuffer = context.writeBuffer("challenge");
        this.extBuffer = context.writeBuffer("extension");
        this.bufferPool = context.bufferPool();
        this.streamFactory = context.streamFactory();
        this.supplyInitialId = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.supplyTraceId = context::supplyTraceId;
        this.context = context;
        this.bindings = new Long2ObjectHashMap<>();
        this.httpTypeId = context.supplyTypeId(HTTP_TYPE_NAME);
        this.sseTypeId = context.supplyTypeId(SseBinding.NAME);
        this.setHttpResponseHeaders = this::setHttpResponseHeaders;
        this.challengeEventType = new String8FW(config.challengeEventType());
        this.supplyModel = context::supplyModel;
        this.modelBuffer = context.writeBuffer("model");
    }

    @Override
    public int originTypeId()
    {
        return httpTypeId;
    }

    @Override
    public void attach(
        BindingConfig binding)
    {
        SseBindingConfig sseBinding = new SseBindingConfig(binding, context);
        bindings.put(binding.id, sseBinding);
    }

    @Override
    public void detach(
        long bindingId)
    {
        bindings.remove(bindingId);
    }

    @Override
    public MessageConsumer newStream(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length,
        MessageConsumer network)
    {
        final BeginFW begin = beginRO.wrap(buffer, index, index + length);
        final OctetsFW extension = begin.extension();
        final HttpBeginExFW httpBeginEx = extension.get(httpBeginExRO::tryWrap);

        MessageConsumer newStream = null;

        if (!isSseRequestMethod(httpBeginEx))
        {
            doHttpResponse(begin, network, HEADER_VALUE_STATUS_405);
            newStream = (t, b, i, l) -> {};
        }
        else
        {
            newStream = newInitialSseStream(begin, network, httpBeginEx, null);
        }

        return newStream;
    }

    public MessageConsumer newInitialSseStream(
        final BeginFW begin,
        final MessageConsumer network,
        final HttpBeginExFW httpBeginEx,
        final RouteAdmission current)
    {
        final long originId = begin.originId();
        final long routedId = begin.routedId();
        final long initialId = begin.streamId();
        final long traceId = begin.traceId();
        final long authorization = begin.authorization();
        final long affinity = begin.affinity();

        Array32FW<HttpHeaderFW> headers = httpBeginEx.headers();
        httpHelper.reset();
        headers.forEach(httpHelper::onHttpHeader);

        String16FW scheme = httpHelper.scheme;
        String16FW authority = httpHelper.authority;
        String16FW path = httpHelper.path;
        String16FW lastId = httpHelper.lastId;

        // extract lastEventId query parameter from pathInfo
        // use query parameter value as default for missing Last-Event-ID header
        if (path != null)
        {
            Matcher matcher = QUERY_PARAMS_PATTERN.matcher(path.asString());
            if (matcher.matches())
            {
                String pathGroup = matcher.group("path");

                if (lastId == null)
                {
                    String queryGroup = matcher.group("query");

                    matcher = LAST_EVENT_ID_PATTERN.matcher(queryGroup);
                    if (matcher.find())
                    {
                        lastId = decodeLastEventId(matcher.group("lastEventId"));
                    }
                }

                path = new String16FW(pathGroup);
            }
        }

        MessageConsumer newStream = null;

        if (lastId == null || lastId.length() <= MAXIMUM_LAST_EVENT_ID_SIZE)
        {
            final SseBindingConfig binding = bindings.get(routedId);
            final RouteAdmission admission = current != null || binding == null || !binding.limited
                ? current
                : new RouteAdmission();
            final SseRouteConfig resolved = binding == null ? null : admission == null
                ? binding.resolve(authorization, path.asString())
                : binding.resolve(traceId, authorization, path.asString(), admission);

            if (admission != null && admission.pending())
            {
                newStream = newPendingSseStream(begin, network, admission);
            }
            else if (resolved != null)
            {
                final long compositeId = resolved.compositeId();
                final String8FW lastId8 = httpHelper.asLastId(lastId);

                final SseServer server = new SseServer(
                    network,
                    originId,
                    routedId,
                    initialId,
                    resolved.id,
                    binding.supplyModelConfig(path.asString()));

                server.permit = admission != null ? admission.permit() : null;
                server.onNetBegin(begin);
                server.stream.doAppBegin(traceId, authorization, affinity, compositeId, scheme, authority, path, lastId8);

                newStream = server::onNetMessage;
            }
            else if (admission != null && admission.refused())
            {
                doHttpLimited(begin, network, admission);

                newStream = (t, b, i, l) -> {};
            }
        }
        else
        {
            doHttpResponse(begin, network, HEADER_VALUE_STATUS_400);

            newStream = (t, b, i, l) -> {};
        }

        return newStream;
    }

    private MessageConsumer newPendingSseStream(
        BeginFW begin,
        MessageConsumer network,
        RouteAdmission admission)
    {
        MessageConsumer newStream = null;

        final int slot = bufferPool.acquire(begin.streamId());
        if (slot != NO_SLOT)
        {
            final SsePending pending = new SsePending(network, begin, slot, admission);
            admission.acquire(begin.traceId(), begin.authorization(), pending::onAdmission);
            newStream = pending::onNetMessage;
        }

        return newStream;
    }

    // holds a request while the limits of its route are asked, replaying what arrived meanwhile
    private final class SsePending
    {
        private final MessageConsumer network;
        private final RouteAdmission admission;
        private final int beginSize;

        private MessageConsumer delegate;
        private int slot;
        private int endSize;

        private SsePending(
            MessageConsumer network,
            BeginFW begin,
            int slot,
            RouteAdmission admission)
        {
            this.network = network;
            this.admission = admission;
            this.slot = slot;
            this.beginSize = begin.sizeof();
            bufferPool.buffer(slot).putBytes(0, begin.buffer(), begin.offset(), beginSize);
        }

        private void onNetMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            if (delegate != null)
            {
                delegate.accept(msgTypeId, buffer, index, length);
            }
            else if (slot != NO_SLOT)
            {
                switch (msgTypeId)
                {
                case EndFW.TYPE_ID:
                    bufferPool.buffer(slot).putBytes(beginSize, buffer, index, length);
                    endSize = length;
                    break;
                case AbortFW.TYPE_ID:
                    admission.close();
                    cleanup();
                    break;
                default:
                    break;
                }
            }
        }

        private void onAdmission()
        {
            if (slot != NO_SLOT)
            {
                final MutableDirectBufferEx buffer = bufferPool.buffer(slot);
                final BeginFW begin = beginRO.wrap(buffer, 0, beginSize);
                final HttpBeginExFW httpBeginEx = begin.extension().get(httpBeginExRO::tryWrap);
                final MessageConsumer newStream = newInitialSseStream(begin, network, httpBeginEx, admission);

                if (newStream == null)
                {
                    doReset(network, begin.originId(), begin.routedId(), begin.streamId(), begin.sequence(),
                        begin.acknowledge(), StreamState.closeInitial(0), 0, begin.traceId());
                }
                else if (endSize != 0)
                {
                    newStream.accept(EndFW.TYPE_ID, buffer, beginSize, endSize);
                }

                delegate = newStream;

                // a later route may also be limited, in which case the next decision has its own slot
                cleanup();
            }
        }

        private void cleanup()
        {
            bufferPool.release(slot);
            slot = NO_SLOT;
        }
    }

    private final class SseServer
    {
        private final MessageConsumer network;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final SseStream stream;
        private final SseModel contentType;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private int state;

        private long httpReplySeq;
        private long httpReplyAck;
        private int httpReplyMax;

        private int networkSlot = NO_SLOT;
        private int networkSlotOffset;

        private int deferredClaim;
        private boolean deferredEnd;
        private RoutePermit permit;

        private long httpReplyBud;
        private int httpReplyPad;
        private long httpReplyAuth;
        private BudgetDebit httpReplyDebit;
        private boolean windowed;

        private SseServer(
            MessageConsumer network,
            long originId,
            long routedId,
            long initialId,
            long resolvedId,
            ModelConfig config)
        {
            this.network = network;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.stream = new SseStream(routedId, resolvedId);
            this.contentType = SseModel.decoder(config != null ? supplyModel.apply(config) : null, modelBuffer);
        }

        private void onNetMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onNetData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onNetEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onNetAbort(abort);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onNetReset(reset);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onNetWindow(window);
                break;
            case ChallengeFW.TYPE_ID:
                final ChallengeFW challenge = challengeRO.wrap(buffer, index, index + length);
                onNetChallenge(challenge);
                break;
            }
        }

        private void onNetBegin(
            BeginFW begin)
        {
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge >= initialAck;

            initialSeq = sequence;
            initialAck = acknowledge;
            state = StreamState.openingInitial(state);

            assert initialAck <= initialSeq;
        }

        private void onNetData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final int maximum = data.maximum();

            doReset(network, originId, routedId, initialId, sequence, acknowledge,
                StreamState.closeInitial(StreamState.abortingInitial(state)), maximum);
        }

        private void onNetEnd(
            EndFW end)
        {
            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();
            final long traceId = end.traceId();
            final long authorization = end.authorization();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence;
            state = StreamState.closeInitial(state);

            assert initialAck <= initialSeq;

            stream.doAppEndDeferred(traceId, authorization);
        }

        private void onNetAbort(
            AbortFW abort)
        {
            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence;
            state = StreamState.closeInitial(state);

            assert initialAck <= initialSeq;

            if (permit != null)
            {
                permit.release();
            }

            stream.doAppAbort(traceId, authorization);
        }

        private void onNetReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final int maximum = reset.maximum();
            final long traceId = reset.traceId();
            final long authorization = reset.authorization();

            assert acknowledge <= sequence;
            assert acknowledge >= httpReplyAck;

            httpReplyAck = acknowledge;
            httpReplyMax = maximum;
            state = StreamState.closeReply(state);

            assert httpReplyAck <= httpReplySeq;

            stream.doAppEndDeferred(traceId, authorization);
            stream.doAppReset(traceId);
            cleanupNet();
        }

        private void onNetWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();
            final long authorization = window.authorization();
            final long budgetId = window.budgetId();
            final int padding = window.padding();

            assert acknowledge <= sequence;
            assert sequence <= httpReplySeq;
            assert acknowledge >= httpReplyAck;
            assert maximum >= httpReplyMax;

            httpReplyAck = acknowledge;
            httpReplyMax = maximum;
            httpReplyPad = padding;
            httpReplyBud = budgetId;
            httpReplyAuth = authorization;
            state = StreamState.openReply(state);

            assert httpReplyAck <= httpReplySeq;

            if (httpReplyBud != 0L && httpReplyDebit == null)
            {
                httpReplyDebit = context.supplyDebit(replyId, httpReplyBud, this::flushNetwork);
                httpReplyDebit.declare(traceId, 0, 0);
            }

            if (httpReplyBud != 0L && !httpReplyDebit.available())
            {
                doNetAbort(traceId, authorization);
                stream.doAppEndDeferred(traceId, authorization);
                stream.doAppReset(traceId);
            }
            else
            {
                flushNetwork(traceId);
            }
        }

        private void onNetChallenge(
            ChallengeFW challenge)
        {
            final long sequence = challenge.sequence();
            final long acknowledge = challenge.acknowledge();
            final int maximum = challenge.maximum();

            assert acknowledge <= sequence;
            assert sequence <= httpReplySeq;
            assert acknowledge >= httpReplyAck;
            assert maximum >= httpReplyMax;

            httpReplyAck = acknowledge;
            httpReplyMax = maximum;

            assert httpReplyAck <= httpReplySeq;

            final HttpChallengeExFW httpChallengeEx = challenge.extension().get(httpChallengeExRO::tryWrap);
            if (httpChallengeEx != null)
            {
                final JsonObjectBuilder challengeObject = Json.createObjectBuilder();
                final JsonObjectBuilder challengeHeaders = Json.createObjectBuilder();
                final Array32FW<HttpHeaderFW> httpHeaders = httpChallengeEx.headers();

                httpHeaders.forEach(header ->
                {
                    final String8FW name = header.name();
                    final String16FW value = header.value();
                    if (name != null)
                    {
                        if (name.sizeof() > SIZE_OF_BYTE &&
                            name.buffer().getByte(name.offset() + SIZE_OF_BYTE) != ASCII_COLON)
                        {
                            final String propertyName = name.asString();
                            final String propertyValue = value.asString();
                            challengeHeaders.add(propertyName, propertyValue);
                        }
                        else if (name.equals(HEADER_NAME_METHOD))
                        {
                            final String propertyValue = value.asString();
                            challengeObject.add(METHOD_PROPERTY, propertyValue);
                        }
                    }
                });
                challengeObject.add(HEADERS_PROPERTY, challengeHeaders);

                final String challengeJson = challengeObject.build().toString();
                final int challengeBytes = challengeBuffer.putStringWithoutLengthUtf8(0, challengeJson);
                final OctetsFW challengeEvent = challengeEventRO.wrap(challengeBuffer, 0, challengeBytes);

                final Flyweight challengeEx = eventEx(null, challengeEventType.value());

                final DataFW data = dataRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                        .originId(originId)
                        .routedId(routedId)
                        .streamId(replyId)
                        .sequence(httpReplySeq)
                        .acknowledge(httpReplyAck)
                        .state(state)
                        .maximum(httpReplyMax)
                        .traceId(challenge.traceId())
                        .authorization(0)
                        .flags(COMPLETE)
                        .budgetId(httpReplyBud)
                        .reserved(challengeEvent.sizeof() + httpReplyPad)
                        .payload(challengeEvent)
                        .extension(challengeEx.buffer(), challengeEx.offset(), challengeEx.sizeof())
                        .build();

                if (networkSlot == NO_SLOT)
                {
                    networkSlot = bufferPool.acquire(replyId);
                }

                if (networkSlot != NO_SLOT)
                {
                    MutableDirectBufferEx buffer = bufferPool.buffer(networkSlot);
                    buffer.putBytes(networkSlotOffset, data.buffer(), data.offset(), data.sizeof());
                    networkSlotOffset += data.sizeof();

                    if (httpReplyDebit != null)
                    {
                        deferredClaim += data.reserved();
                    }
                }

                flushNetwork(challenge.traceId());
            }
        }

        private void doNetBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            if (!windowed)
            {
                doNetWindow(authorization, traceId, 0L, 0, CHALLENGE_CAPABILITIES_MASK | FRAMING_CAPABILITIES_MASK);
            }

            state = StreamState.openingReply(state);

            doHttpBegin(network, originId, routedId, replyId,
                    httpReplySeq, httpReplyAck, state, httpReplyMax, traceId, authorization, affinity,
                    setHttpResponseHeaders);

            encodeNetwork(traceId);
        }

        private void doNetData(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int flags,
            OctetsFW payload,
            Flyweight extension)
        {
            doHttpData(network, originId, routedId, replyId, httpReplySeq, httpReplyAck, state, httpReplyMax,
                    traceId, authorization, budgetId, flags, reserved, payload, extension);

            httpReplySeq += reserved;

            assert httpReplySeq <= httpReplyAck + httpReplyMax;
        }

        private void doNetFlush(
            long traceId,
            long authorization,
            long budgetId,
            int reserved)
        {
            doHttpFlush(network, originId, routedId, replyId, httpReplySeq, httpReplyAck, state, httpReplyMax,
                    traceId, authorization, budgetId, reserved);
        }

        private void doNetAbort(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doHttpAbort(network, originId, routedId, replyId, httpReplySeq, httpReplyAck,
                    StreamState.closeReply(StreamState.abortingReply(state)), httpReplyMax,
                        traceId, authorization);

                cleanupNet();
            }
        }

        private void doNetEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doHttpEnd(network, originId, routedId, replyId, httpReplySeq, httpReplyAck, state, httpReplyMax,
                        traceId, authorization);

                cleanupNet();
            }
        }

        private void doNetWindow(
            long authorization,
            long traceId,
            long budgetId,
            int padding,
            int capabilities)
        {
            windowed = true;

            doWindow(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, budgetId, padding, capabilities);
        }

        private void doNetReset(
            long traceId)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doReset(network, originId, routedId, initialId, initialSeq, initialAck,
                    StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax, traceId);
            }
        }

        private void doEncodeEvent(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int flags,
            OctetsFW payload,
            DirectBufferEx id,
            DirectBufferEx type)
        {
            if (permit != null && payload != null)
            {
                permit.transferred(payload.sizeof());
            }

            doNetData(traceId, authorization, budgetId, reserved, flags, payload, eventEx(id, type));
        }

        private void flushNetwork(
            long traceId)
        {
            if (StreamState.replyOpening(state))
            {
                encodeNetwork(traceId);
            }

            stream.flushAppWindow(traceId);
        }

        private void encodeNetwork(
            long traceId)
        {
            if (deferredClaim > 0)
            {
                assert httpReplyDebit != null;

                int claimed = httpReplyDebit.claim(traceId, deferredClaim, deferredClaim);

                if (claimed == deferredClaim)
                {
                    deferredClaim = 0;
                }
            }

            if (deferredClaim == 0)
            {
                if (networkSlot != NO_SLOT)
                {
                    final MutableDirectBufferEx buffer = bufferPool.buffer(networkSlot);
                    final DataFW data = dataRO.wrap(buffer,  0,  networkSlotOffset);
                    final int reserved = data.reserved();

                    if (httpReplySeq + reserved <= httpReplyAck + httpReplyMax)
                    {
                        network.accept(data.typeId(), data.buffer(), data.offset(), data.sizeof());
                        httpReplySeq += reserved;
                        networkSlotOffset -= data.sizeof();
                        assert networkSlotOffset == 0;
                        bufferPool.release(networkSlot);
                        networkSlot = NO_SLOT;

                        if (deferredEnd)
                        {
                            final long authorization = data.authorization();

                            doHttpEnd(network, originId, routedId, replyId, httpReplySeq, httpReplyAck,
                                StreamState.closeReply(state), httpReplyMax,
                                    data.traceId(), authorization);
                            cleanupNet();
                            deferredEnd = false;

                            stream.doAppEndDeferred(data.traceId(), authorization);
                        }
                    }
                }
            }
        }

        private void cleanupNet()
        {
            httpReplyDebit = null;

            if (permit != null)
            {
                permit.release();
            }
        }

        final class SseStream
        {
            private MessageConsumer application;
            private final long originId;
            private final long routedId;
            private final long initialId;
            private final long replyId;

            private int state;

            private long sseReplySeq;
            private long sseReplyAck;
            private int sseReplyMax;

            private SseStream(
                long originId,
                long routedId)
            {
                this.originId = originId;
                this.routedId = routedId;
                this.initialId = supplyInitialId.applyAsLong(routedId);
                this.replyId = supplyReplyId.applyAsLong(initialId);
            }

            private void doAppBegin(
                long traceId,
                long authorization,
                long affinity,
                long compositeId,
                String16FW scheme,
                String16FW authority,
                String16FW path,
                String8FW lastId)
            {
                application = newSseStream(this::onAppMessage, originId, routedId, initialId, initialSeq, initialAck, state,
                        initialMax,
                        traceId, authorization, affinity, compositeId, scheme, authority, path, lastId);
            }

            private void doAppEndDeferred(
                long traceId,
                long authorization)
            {
                if (StreamState.initialClosing(state))
                {
                    doAppEnd(traceId, authorization);
                }

                state = StreamState.closingInitial(state);
            }

            private void doAppEnd(
                long traceId,
                long authorization)
            {
                if (!StreamState.initialClosed(state))
                {
                    state = StreamState.closeInitial(state);

                    doEnd(application, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                            traceId, authorization);
                }
            }

            private void doAppAbort(
                long traceId,
                long authorization)
            {
                if (!StreamState.initialClosed(state))
                {
                    state = StreamState.closeInitial(state);

                    doAbort(application, originId, routedId, initialId, initialSeq, initialAck,
                        StreamState.closeInitial(StreamState.abortingInitial(state)), initialMax,
                            traceId, authorization);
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
                }
            }

            private void onAppBegin(
                BeginFW begin)
            {
                final long sequence = begin.sequence();
                final long acknowledge = begin.acknowledge();
                final long traceId = begin.traceId();
                final long authorization = begin.authorization();
                final long affinity = begin.affinity();

                assert acknowledge <= sequence;
                assert sequence >= sseReplySeq;
                assert acknowledge <= sseReplyAck;

                sseReplySeq = sequence;
                state = StreamState.openingReply(state);

                assert sseReplyAck <= sseReplySeq;

                doNetBegin(traceId, authorization, affinity);
            }

            private void onAppData(
                DataFW data)
            {
                final long sequence = data.sequence();
                final long acknowledge = data.acknowledge();
                final long traceId = data.traceId();
                final long authorization = data.authorization();
                final long budgetId = data.budgetId();
                final int reserved = data.reserved();

                assert acknowledge <= sequence;
                assert sequence >= sseReplySeq;

                sseReplySeq = sequence + reserved;

                assert sseReplyAck <= sseReplySeq;

                if (sseReplySeq > sseReplyAck + sseReplyMax)
                {
                    doAppReset(traceId);
                    doAppEndDeferred(traceId, authorization);
                    doNetAbort(traceId, authorization);
                }
                else
                {
                    final int flags = data.flags();
                    final OctetsFW payload = data.payload();
                    final OctetsFW extension = data.extension();

                    DirectBufferEx id = null;
                    DirectBufferEx type = null;
                    if (extension.sizeof() > 0)
                    {
                        final SseDataExFW sseDataEx = extension.get(sseDataExRO::wrap);
                        id = sseDataEx.id().value();
                        type = sseDataEx.type().value();
                    }

                    OctetsFW content = payload;
                    boolean encode;
                    if (!contentType.active())
                    {
                        encode = true;
                    }
                    else if (payload != null)
                    {
                        final int produced = contentType.transform(traceId, routedId, authorization,
                            payload.buffer(), payload.offset(), payload.limit());
                        content = produced < 0 ? null : contentRO.wrap(contentType.buffer(), 0, produced);
                        encode = content != null;
                    }
                    else
                    {
                        encode = false;
                    }

                    if (encode)
                    {
                        doEncodeEvent(traceId, authorization, budgetId, reserved, flags, content, id, type);
                    }
                }
            }

            private void onAppEnd(
                EndFW end)
            {
                final long sequence = end.sequence();
                final long acknowledge = end.acknowledge();
                final long traceId = end.traceId();
                final long authorization = end.authorization();
                final OctetsFW extension = end.extension();

                assert acknowledge <= sequence;
                assert sequence >= sseReplySeq;

                sseReplySeq = sequence;
                state = StreamState.closeReply(state);

                assert sseReplyAck <= sseReplySeq;

                if (extension.sizeof() > 0)
                {
                    final SseEndExFW sseEndEx = extension.get(sseEndExRO::wrap);
                    final DirectBufferEx id = sseEndEx.id().value();

                    int flags = COMPLETE;

                    final Flyweight endEx = eventEx(id, null);

                    final DataFW data = dataRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                        .originId(SseServer.this.originId)
                        .routedId(SseServer.this.routedId)
                        .streamId(SseServer.this.replyId)
                        .sequence(httpReplySeq)
                        .acknowledge(httpReplyAck)
                        .state(SseServer.this.state)
                        .maximum(httpReplyMax)
                        .traceId(traceId)
                        .authorization(authorization)
                        .flags(flags)
                        .budgetId(httpReplyBud)
                        .reserved(httpReplyPad)
                        .payload(EMPTY_OCTETS)
                        .extension(endEx.buffer(), endEx.offset(), endEx.sizeof())
                        .build();

                    if (networkSlot == NO_SLOT)
                    {
                        networkSlot = bufferPool.acquire(SseServer.this.replyId);
                    }

                    if (networkSlot != NO_SLOT)
                    {
                        MutableDirectBufferEx buffer = bufferPool.buffer(networkSlot);
                        buffer.putBytes(networkSlotOffset, data.buffer(), data.offset(), data.sizeof());
                        networkSlotOffset += data.sizeof();

                        if (httpReplyDebit != null)
                        {
                            deferredClaim += data.reserved();
                        }

                        deferredEnd = true;
                        flushNetwork(traceId);
                    }
                    else
                    {
                        doNetAbort(traceId, authorization);
                    }
                }
                else
                {
                    doNetEnd(traceId, authorization);
                }

                doAppEndDeferred(traceId, authorization);
            }

            private void onAppFlush(
                FlushFW flush)
            {
                final long sequence = flush.sequence();
                final long acknowledge = flush.acknowledge();
                final long traceId = flush.traceId();
                final long authorization = flush.authorization();
                final long budgetId = flush.budgetId();
                final int reserved = flush.reserved();

                assert acknowledge <= sequence;
                assert sequence >= sseReplySeq;

                sseReplySeq = sequence;

                assert sseReplyAck <= sseReplySeq;

                flushNetwork(traceId);
                doNetFlush(traceId, authorization, budgetId, reserved);
            }

            private void onAppAbort(
                AbortFW abort)
            {
                final long sequence = abort.sequence();
                final long acknowledge = abort.acknowledge();
                final long traceId = abort.traceId();
                final long authorization = abort.authorization();

                assert acknowledge <= sequence;
                assert sequence >= sseReplySeq;

                sseReplySeq = sequence;
                state = StreamState.closeReply(state);

                assert sseReplyAck <= sseReplySeq;

                doNetAbort(traceId, authorization);
                doAppEndDeferred(traceId, authorization);
            }

            private void onAppWindow(
                WindowFW window)
            {
                final long sequence = window.sequence();
                final long acknowledge = window.acknowledge();
                final int maximum = window.maximum();
                final long authorization = window.authorization();
                final long traceId = window.traceId();
                final long budgetId = window.budgetId();
                final int padding = window.padding();
                final int capabilities = window.capabilities() | CHALLENGE_CAPABILITIES_MASK | FRAMING_CAPABILITIES_MASK;

                assert acknowledge <= sequence;
                assert acknowledge >= initialAck;
                assert maximum + acknowledge >= initialMax + initialAck;

                initialAck = acknowledge;
                initialMax = maximum;

                assert initialAck <= initialSeq;

                doNetWindow(authorization, traceId, budgetId, padding, capabilities);
            }

            private void onAppReset(
                ResetFW reset)
            {
                final long sequence = reset.sequence();
                final long acknowledge = reset.acknowledge();
                final long traceId = reset.traceId();

                assert acknowledge <= sequence;
                assert acknowledge >= initialAck;

                initialAck = acknowledge;

                assert initialAck <= initialSeq;

                doNetReset(traceId);
            }

            private void doAppReset(
                long traceId)
            {
                if (!StreamState.replyClosed(state))
                {
                    state = StreamState.closeReply(state);

                    doReset(application, originId, routedId, replyId, sseReplySeq, sseReplyAck,
                        StreamState.closeReply(StreamState.abortingReply(state)), sseReplyMax,
                            traceId);
                }
            }

            private void flushAppWindow(
                long traceId)
            {
                int httpReplyPendingAck = (int)(httpReplySeq - httpReplyAck) + networkSlotOffset;

                int sseReplyPad = httpReplyPad;
                int sseReplyAckMax = Math.max((int)(sseReplySeq - httpReplyPendingAck), 0);
                if (sseReplyAckMax > sseReplyAck || httpReplyMax > sseReplyMax)
                {
                    sseReplyAck = sseReplyAckMax;
                    assert sseReplyAck <= sseReplySeq;

                    sseReplyMax = httpReplyMax;

                    state = StreamState.openReply(state);

                    doWindow(application, originId, routedId, replyId, sseReplySeq, sseReplyAck, state, sseReplyMax,
                            traceId, httpReplyAuth, httpReplyBud, sseReplyPad, 0);
                }
            }
        }

    }

    private final class HttpDecodeHelper
    {
        private final String8FW.Builder lastIdRW = new String8FW.Builder().wrap(new UnsafeBufferEx(new byte[256]), 0, 256);

        private final String16FW schemeRO = new String16FW();
        private final String16FW authorityRO = new String16FW();
        private final String16FW pathRO = new String16FW();
        private final String16FW lastIdRO = new String16FW();

        private String16FW scheme;
        private String16FW authority;
        private String16FW path;
        private String16FW lastId;

        private void onHttpHeader(
            HttpHeaderFW header)
        {
            final String8FW name = header.name();
            final String16FW value = header.value();

            if (HEADER_NAME_SCHEME.equals(name))
            {
                scheme = schemeRO.wrap(value.buffer(), value.offset(), value.limit());
            }
            else if (HEADER_NAME_AUTHORITY.equals(name))
            {
                authority = authorityRO.wrap(value.buffer(), value.offset(), value.limit());
            }
            else if (HEADER_NAME_PATH.equals(name))
            {
                path = pathRO.wrap(value.buffer(), value.offset(), value.limit());
            }
            else if (HEADER_NAME_LAST_EVENT_ID.equals(name))
            {
                lastId = lastIdRO.wrap(value.buffer(), value.offset(), value.limit());
            }
        }

        private String8FW asLastId(
            String16FW lastId)
        {
            lastIdRW.rewrap();
            return lastId != null ? lastIdRW.set(lastId).build() : LAST_EVENT_ID_NULL;
        }

        private void reset()
        {
            scheme = null;
            authority = null;
            path = null;
            lastId = null;
        }
    }

    private void setHttpResponseHeaders(
        Array32FW.Builder<HttpHeaderFW.Builder, HttpHeaderFW> headers)
    {
        headers.item(h -> h.name(":status").value("200"));
        headers.item(h -> h.name("content-type").value("text/event-stream"));
    }

    private void doHttpBegin(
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
        Consumer<Array32FW.Builder<HttpHeaderFW.Builder, HttpHeaderFW>> mutator)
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
                .extension(e -> e.set(visitHttpBeginEx(mutator)))
                .build();

        receiver.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());
    }

    private Flyweight.Builder.Visitor visitHttpBeginEx(
        Consumer<Array32FW.Builder<HttpHeaderFW.Builder, HttpHeaderFW>> headers)
    {
        return (buffer, offset, limit) ->
            httpBeginExRW.wrap(buffer, offset, limit)
                         .typeId(httpTypeId)
                         .headers(headers)
                         .build()
                         .sizeof();
    }

    private Flyweight eventEx(
        DirectBufferEx id,
        DirectBufferEx type)
    {
        return id != null || type != null
            ? httpDataExRW.wrap(extBuffer, 0, extBuffer.capacity())
                          .typeId(httpTypeId)
                          .headers(hs -> setEventHeaders(hs, id, type))
                          .build()
            : EMPTY_OCTETS;
    }

    private void setEventHeaders(
        Array32FW.Builder<HttpHeaderFW.Builder, HttpHeaderFW> headers,
        DirectBufferEx id,
        DirectBufferEx type)
    {
        if (id != null)
        {
            headers.item(h -> h.name(HEADER_NAME_EVENT_ID).value(id, 0, id.capacity()));
        }

        if (type != null)
        {
            headers.item(h -> h.name(HEADER_NAME_EVENT_TYPE).value(type, 0, type.capacity()));
        }
    }

    private void doHttpData(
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
        int flags,
        int reserved,
        OctetsFW payload,
        Flyweight extension)
    {
        final DataFW frame = dataRW.wrap(writeBuffer, 0, writeBuffer.capacity())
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
                .extension(extension.buffer(), extension.offset(), extension.sizeof())
                .build();

        receiver.accept(frame.typeId(), frame.buffer(), frame.offset(), frame.sizeof());
    }

    private void doHttpEnd(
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

    private void doHttpAbort(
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

    private void doHttpFlush(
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
        int reserved)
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
                .build();

        receiver.accept(flush.typeId(), flush.buffer(), flush.offset(), flush.sizeof());
    }

    private void doHttpResponse(
        BeginFW begin,
        MessageConsumer acceptReply,
        String16FW status)
    {
        doHttpResponse(begin, acceptReply, status, null);
    }

    private void doHttpResponse(
        BeginFW begin,
        MessageConsumer acceptReply,
        String16FW status,
        String retryAfter)
    {
        final long sequence = begin.sequence();
        final long acknowledge = begin.acknowledge();
        final long originId = begin.originId();
        final long routedId = begin.routedId();
        final long initialId = begin.streamId();
        final long replyId = supplyReplyId.applyAsLong(initialId);
        final long affinity = begin.affinity();
        final long traceId = begin.traceId();

        final int initialState = StreamState.openInitial(0);
        final int replyOpeningState = StreamState.openingReply(initialState);
        final int replyClosedState = StreamState.closeReply(replyOpeningState);

        doWindow(acceptReply, originId, routedId, initialId, sequence, acknowledge, initialState, 0, traceId, 0L, 0, 0, 0);
        doHttpBegin(acceptReply, originId, routedId, replyId, 0L, 0L, replyOpeningState, 0, traceId, 0L, affinity, hs ->
        {
            hs.item(h -> h.name(HEADER_NAME_STATUS).value(status));
            if (retryAfter != null)
            {
                hs.item(h -> h.name(HEADER_NAME_RETRY_AFTER).value(retryAfter));
            }
            hs.item(h -> h.name(HEADER_NAME_CONTENT_LENGTH).value(HEADER_VALUE_CONTENT_LENGTH_0));
        });
        doHttpEnd(acceptReply, originId, routedId, replyId, 0L, 0L, replyClosedState, 0, traceId, 0L);
    }

    private void doHttpLimited(
        BeginFW begin,
        MessageConsumer acceptReply,
        RouteAdmission admission)
    {
        final long retryAt = admission.retryAt();
        final long retryAfter = retryAt > 0L ? Math.max(1L, Math.floorDiv(retryAt - clock.millis() + 999L, 1000L)) : 0L;

        doHttpResponse(begin, acceptReply, HEADER_VALUE_STATUS_429,
            retryAfter > 0L ? Long.toString(retryAfter) : null);
    }

    private MessageConsumer newSseStream(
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
        long compositeId,
        String16FW scheme,
        String16FW authority,
        String16FW path,
        String8FW lastId)
    {
        final SseBeginExFW sseBegin = sseBeginExRW.wrap(writeBuffer, BeginFW.FIELD_OFFSET_EXTENSION, writeBuffer.capacity())
                .compositeId(compositeId)
                .typeId(sseTypeId)
                .scheme(scheme)
                .authority(authority)
                .path(path)
                .lastId(lastId)
                .build();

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
                .extension(sseBegin.buffer(), sseBegin.offset(), sseBegin.sizeof())
                .build();

        MessageConsumer receiver =
                streamFactory.newStream(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof(), sender);

        receiver.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());

        return receiver;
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
        // TODO: SseAbortEx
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
        int padding,
        int capabilities)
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
                .capabilities(capabilities)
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
        long traceId)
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
                .build();

        sender.accept(reset.typeId(), reset.buffer(), reset.offset(), reset.sizeof());
    }

    private void doReset(
        MessageConsumer sender,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum)
    {
        doReset(sender, originId, routedId, streamId, sequence, acknowledge, state, maximum, supplyTraceId.getAsLong());
    }

    private static String16FW decodeLastEventId(
        String lastEventId)
    {
        if (lastEventId != null && lastEventId.indexOf('%') != -1)
        {
            try
            {
                lastEventId = URLDecoder.decode(lastEventId, UTF_8.toString());
            }
            catch (UnsupportedEncodingException ex)
            {
                // unexpected, UTF-8 is a supported character set
                rethrowUnchecked(ex);
            }
        }

        return lastEventId != null ? new String16FW(lastEventId) : null;
    }

    private static boolean isSseRequestMethod(
        HttpBeginExFW httpBeginEx)
    {
        return httpBeginEx != null &&
               httpBeginEx.headers().anyMatch(h -> HEADER_NAME_METHOD.equals(h.name()) &&
                                                   HEADER_VALUE_METHOD_GET.equals(h.value()));
    }
}
