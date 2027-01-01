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

import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_CANCEL_TASK;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_GET_EXTENDED_AGENT_CARD;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_GET_TASK;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_GET_TASK_PUSH_NOTIFICATION_CONFIG;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_LIST_TASKS;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_LIST_TASK_PUSH_NOTIFICATION_CONFIGS;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_SEND_MESSAGE;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_SEND_STREAMING_MESSAGE;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_SUBSCRIBE_TO_TASK;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.concurrent.Signaler.NO_CANCEL_ID;
import static io.aklivity.zilla.runtime.engine.util.Flags.COMPLETE;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.INIT;
import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.StringReader;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.LongUnaryOperator;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;

import jakarta.json.Json;
import jakarta.json.JsonArray;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonException;
import jakarta.json.JsonNumber;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;
import jakarta.json.stream.JsonParser;

import org.agrona.collections.Long2ObjectHashMap;

import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.binding.a2a.internal.A2aConfiguration;
import io.aklivity.zilla.runtime.binding.a2a.internal.A2aError;
import io.aklivity.zilla.runtime.binding.a2a.internal.A2aOperation;
import io.aklivity.zilla.runtime.binding.a2a.internal.A2aRequestParams;
import io.aklivity.zilla.runtime.binding.a2a.internal.card.A2aCardCapabilities;
import io.aklivity.zilla.runtime.binding.a2a.internal.config.A2aAuthorizationResult;
import io.aklivity.zilla.runtime.binding.a2a.internal.config.A2aBindingConfig;
import io.aklivity.zilla.runtime.binding.a2a.internal.config.A2aRouteConfig;
import io.aklivity.zilla.runtime.binding.a2a.internal.config.A2aTarget;
import io.aklivity.zilla.runtime.binding.a2a.internal.push.A2aPushProtectionFactory;
import io.aklivity.zilla.runtime.binding.a2a.internal.push.A2aPushRegistration;
import io.aklivity.zilla.runtime.binding.a2a.internal.push.A2aPushScopedId;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBearerError;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBearerResetExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aChallengeExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aDataExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aErrorResetExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aFlushExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aResetExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.Capability;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.ChallengeFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.HttpResetExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.RedirectFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.common.agrona.io.DirectBufferInputStreamEx;
import io.aklivity.zilla.runtime.common.json.JsonEvent;
import io.aklivity.zilla.runtime.common.json.JsonEx;
import io.aklivity.zilla.runtime.common.json.JsonParserEx;
import io.aklivity.zilla.runtime.common.json.JsonParserEx.StringEventPositions;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler.LongCompletionCallback;

public final class A2aServerFactory implements A2aStreamFactory
{
    private static final Runnable NOOP = () ->
    {
    };

    private static final String HTTP_TYPE_NAME = "http";
    private static final String A2A_TYPE_NAME = "a2a";

    private static final int FRAMING_CAPABILITIES_MASK = 1 << Capability.FRAMING.ordinal();
    private static final int EVENT_RECORD_HEADER = 3 * Integer.BYTES;

    private static final String HTTP_METHOD_POST = "POST";
    private static final String HTTP_METHOD_GET = "GET";
    private static final String HTTP_HEADER_METHOD = ":method";
    private static final String HTTP_HEADER_PATH = ":path";
    private static final String HTTP_HEADER_SCHEME = ":scheme";
    private static final String HTTP_HEADER_AUTHORITY = ":authority";
    private static final String HTTP_HEADER_STATUS = ":status";
    private static final String HTTP_HEADER_CONTENT_TYPE = "content-type";
    private static final String HTTP_HEADER_AUTHORIZATION = "authorization";
    private static final String HTTP_HEADER_CONTENT_LENGTH = "content-length";
    private static final String HTTP_HEADER_WWW_AUTHENTICATE = "www-authenticate";
    private static final String HTTP_HEADER_A2A_VERSION = "a2a-version";
    private static final String HTTP_HEADER_A2A_EXTENSIONS = "a2a-extensions";
    private static final String A2A_VERSION = "1.0";
    private static final String BINDING_JSONRPC = "JSONRPC";
    private static final String SCHEME_BEARER = "bearer";
    private static final String CONTENT_TYPE_JSON = "application/json";
    private static final String CONTENT_TYPE_EVENT_STREAM = "text/event-stream";
    private static final String STATUS_200 = "200";
    private static final String STATUS_410 = "410";
    private static final String BEARER_REALM = "a2a";
    private static final String AUTHORIZATION_TASK_KEY_FORMAT = "a2a/authz/task/%s/%s";
    private static final String AUTHORIZATION_GONE_KEY_FORMAT = "a2a/authz/gone/%s/%s";
    private static final Duration AUTHORIZATION_GRACE = Duration.ofMinutes(1);
    private static final String STATUS_401 = "401";
    private static final String STATUS_403 = "403";
    private static final String STATUS_404 = "404";
    private static final String STATUS_405 = "405";
    private static final String STATUS_502 = "502";
    private static final String STATUS_413 = "413";

    private static final String JSON_RPC_VERSION = "2.0";
    private static final String JSON_RPC_RESULT_PREFIX = "{\"jsonrpc\":\"2.0\",\"id\":";
    private static final String JSON_RPC_RESULT_MIDDLE = ",\"result\":";
    private static final String JSON_NULL = "null";
    private static final String JSON_RPC_ID_NULL = "null";

    private static final int STATUS_RANGE_MIN = 400;
    private static final int STATUS_RANGE_MAX = 599;

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final FlushFW flushRO = new FlushFW();
    private final WindowFW windowRO = new WindowFW();
    private final ResetFW resetRO = new ResetFW();
    private final HttpBeginExFW httpBeginExRO = new HttpBeginExFW();
    private final A2aBeginExFW a2aBeginExRO = new A2aBeginExFW();
    private final A2aResetExFW a2aResetExRO = new A2aResetExFW();
    private final A2aDataExFW a2aDataExRO = new A2aDataExFW();
    private final OctetsFW emptyRO = new OctetsFW().wrap(new UnsafeBufferEx(), 0, 0);

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();
    private final RedirectFW.Builder redirectRW = new RedirectFW.Builder();
    private final ChallengeFW challengeRO = new ChallengeFW();
    private final A2aChallengeExFW a2aChallengeExRO = new A2aChallengeExFW();
    private final A2aFlushExFW.Builder a2aFlushExRW = new A2aFlushExFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final HttpBeginExFW.Builder httpBeginExRW = new HttpBeginExFW.Builder();
    private final HttpResetExFW.Builder httpResetExRW = new HttpResetExFW.Builder();
    private final A2aBeginExFW.Builder a2aBeginExRW = new A2aBeginExFW.Builder();

    private final EngineContext context;
    private final Signaler signaler;
    private final LongSupplier supplyTraceId;
    private final long affinity;
    private final Duration authorizationTimeout;
    private final ToLongFunction<String> authorizationRequestIdAffinity;
    private final Map<String, A2aStream> consents = new HashMap<>();
    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx codecBuffer;
    private final MutableDirectBufferEx eventBuffer;
    private final BindingHandler streamFactory;
    private final LongUnaryOperator supplyInitialId;
    private final LongUnaryOperator supplyReplyId;
    private final int httpTypeId;
    private final int a2aTypeId;
    private final BufferPool decodePool;
    private final Supplier<String> supplyPushId;
    private final BufferPool encodePool;
    private final int decodeMax;
    private final int encodeMax;

    private int eventReserved;

    private final A2aServerDecoder decodeJsonRpc = this::decodeJsonRpc;
    private final A2aServerDecoder decodeJsonRpcStart = this::decodeJsonRpcStart;
    private final A2aServerDecoder decodeJsonRpcNext = this::decodeJsonRpcNext;
    private final A2aServerDecoder decodeJsonRpcVersion = this::decodeJsonRpcVersion;
    private final A2aServerDecoder decodeJsonRpcId = this::decodeJsonRpcId;
    private final A2aServerDecoder decodeJsonRpcMethod = this::decodeJsonRpcMethod;
    private final A2aServerDecoder decodeJsonRpcParamsStart = this::decodeJsonRpcParamsStart;
    private final A2aServerDecoder decodeJsonRpcParamsStream = this::decodeJsonRpcParamsStream;
    private final A2aServerDecoder decodeJsonRpcParamsBuffer = this::decodeJsonRpcParamsBuffer;
    private final A2aServerDecoder decodeJsonRpcParamsEnd = this::decodeJsonRpcParamsEnd;
    private final A2aServerDecoder decodeJsonRpcEnd = this::decodeJsonRpcEnd;
    private final A2aServerDecoder decodeDone = this::decodeIgnore;
    private final A2aServerDecoder decodeIgnore = this::decodeIgnore;

    private final A2aReplyDecoder decodeReplyJson = this::decodeReplyJson;
    private final A2aReplyDecoder decodeReplyEventStart = this::decodeReplyEventStart;
    private final A2aReplyDecoder decodeReplyEventHead = this::decodeReplyEventHead;
    private final A2aReplyDecoder decodeReplyEvent = this::decodeReplyEvent;
    private final A2aReplyDecoder decodeReplyTranslated = this::decodeReplyTranslated;
    private final A2aReplyDecoder decodeReplyIgnore = this::decodeReplyIgnore;

    private final A2aReplyEnd endReplyJson = this::endReplyJson;
    private final A2aReplyEnd endReplyEvents = this::endReplyEvents;
    private final A2aReplyEnd endReplyTranslated = this::endReplyTranslated;
    private final A2aReplyEnd endReplyPushRegistered = this::endReplyPushRegistered;
    private final A2aReplyEnd endReplyPushDeleted = this::endReplyPushDeleted;

    private final A2aServerStart startRpc = this::startRpc;
    private final A2aServerStart startCard = this::startCard;

    private final A2aConfiguration config;
    private final Long2ObjectHashMap<A2aBindingConfig> bindings;
    private final A2aServerPushFactory push;
    private final A2aPushProtectionFactory protection;

    public A2aServerFactory(
        A2aConfiguration config,
        EngineContext context)
    {
        this.config = config;
        this.context = context;
        this.signaler = context.signaler();
        this.supplyTraceId = context::supplyTraceId;
        this.affinity = context.affinity();
        this.authorizationTimeout = config.authorizationTimeout();
        this.authorizationRequestIdAffinity = config.authorizationRequestIdAffinity();
        this.writeBuffer = context.writeBuffer();
        this.codecBuffer = new UnsafeBufferEx(new byte[context.writeBuffer().capacity()]);
        this.eventBuffer = new UnsafeBufferEx(new byte[context.writeBuffer().capacity() + EVENT_RECORD_HEADER + 1024]);
        this.streamFactory = context.streamFactory();
        this.supplyInitialId = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.httpTypeId = context.supplyTypeId(HTTP_TYPE_NAME);
        this.a2aTypeId = context.supplyTypeId(A2A_TYPE_NAME);
        this.decodePool = context.bufferPool();
        this.supplyPushId = config.pushIdSupplier();
        this.encodePool = context.bufferPool().duplicate();
        this.decodeMax = decodePool.slotCapacity();
        this.encodeMax = encodePool.slotCapacity();
        this.bindings = new Long2ObjectHashMap<>();
        this.protection = new A2aPushProtectionFactory();
        this.push = new A2aServerPushFactory(this, config, context);
    }

    @Override
    public void attach(
        BindingConfig binding)
    {
        final A2aBindingConfig attached = new A2aBindingConfig(binding, context, protection);

        bindings.put(binding.id, attached);
    }

    @Override
    public void detach(
        long bindingId)
    {
        bindings.remove(bindingId);
    }

    @Override
    public int originTypeId()
    {
        return httpTypeId;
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
        final long originId = begin.originId();
        final long routedId = begin.routedId();
        final long initialId = begin.streamId();
        final long authorization = begin.authorization();

        MessageConsumer newStream = null;

        final A2aBindingConfig binding = bindings.get(routedId);
        final A2aBeginExFW a2aBeginEx = pushNotificationOf(begin);

        if (binding != null && a2aBeginEx != null)
        {
            newStream = push.newStream(binding, sender, begin, a2aBeginEx);
        }
        else if (binding != null)
        {
            final long traceId = begin.traceId();
            final HttpBeginExFW httpBeginEx = begin.extension().get(httpBeginExRO::wrap);

            final String method = header(httpBeginEx, HTTP_HEADER_METHOD);
            final String path = pathOf(header(httpBeginEx, HTTP_HEADER_PATH));
            final String version = header(httpBeginEx, HTTP_HEADER_A2A_VERSION);
            final int contentLength = Optional.ofNullable(header(httpBeginEx, HTTP_HEADER_CONTENT_LENGTH))
                .map(Integer::parseInt)
                .orElse(-1);

            if (HTTP_METHOD_GET.equals(method) && binding.isCallbackPath(path))
            {
                newStream = new A2aCallbackHandler(sender, binding, header(httpBeginEx, HTTP_HEADER_PATH),
                    urlOf(httpBeginEx, path))::onNetBegin;
            }
            else if (HTTP_METHOD_POST.equals(method))
            {
                final A2aAuthorizationResult authResult =
                    binding.authorize(authorization, httpBeginEx);

                if (authResult.rejected())
                {
                    newStream = new A2aBearerRejectHandler(sender, authResult.error())::onNetMessage;
                }
                else
                {
                    final A2aTarget target = binding.target(path);

                    final A2aServerRequest request = new A2aServerRequest(
                        target.agent(),
                        header(httpBeginEx, HTTP_HEADER_A2A_EXTENSIONS),
                        version,
                        contentLength,
                        urlOf(httpBeginEx, target.path()),
                        callbackUrlOf(binding, httpBeginEx, target));

                    newStream = new A2aServer(sender, originId, routedId, initialId, authResult.authorization(),
                        authResult.credentials(), NOOP, binding, request, startRpc, decodeJsonRpc)::onNetMessage;
                }
            }
            else if (HTTP_METHOD_GET.equals(method) && A2aBindingConfig.isCardPath(path))
            {
                final A2aTarget target = binding.target(path);
                final A2aAuthorizationResult cardAuthResult = header(httpBeginEx, HTTP_HEADER_AUTHORIZATION) != null
                    ? binding.authorize(authorization, httpBeginEx)
                    : new A2aAuthorizationResult(authorization, null, null, false);

                if (cardAuthResult.rejected())
                {
                    newStream = new A2aBearerRejectHandler(sender, cardAuthResult.error())::onNetMessage;
                }
                else if (version != null && !version.isBlank() && !supportedVersion(version))
                {
                    newStream = new A2aRejectHandler(sender, STATUS_404)::onNetBegin;
                }
                else
                {
                    final A2aServerRequest request = new A2aServerRequest(
                        target.agent(), null, version, -1, urlOf(httpBeginEx, target.path()),
                        callbackUrlOf(binding, httpBeginEx, target));

                    newStream = new A2aServer(sender, originId, routedId, initialId, cardAuthResult.authorization(),
                        cardAuthResult.credentials(), NOOP, binding, request, startCard, decodeDone)::onNetMessage;
                }
            }
            else
            {
                newStream = new A2aRejectHandler(sender, method == null || HTTP_METHOD_GET.equals(method) ||
                    HTTP_METHOD_POST.equals(method) ? STATUS_404 : STATUS_405)::onNetBegin;
            }
        }

        return newStream;
    }

    private A2aBeginExFW pushNotificationOf(
        BeginFW begin)
    {
        final OctetsFW extension = begin.extension();
        final A2aBeginExFW beginEx = extension.sizeof() > 0
            ? a2aBeginExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit())
            : null;

        return beginEx != null && beginEx.typeId() == a2aTypeId && beginEx.kind() == A2aBeginExFW.KIND_PUSH_NOTIFICATION
            ? beginEx
            : null;
    }

    private static String header(
        HttpBeginExFW httpBeginEx,
        String name)
    {
        return Optional.ofNullable(httpBeginEx.headers().matchFirst(h -> name.equals(h.name().asString())))
            .map(h -> h.value().asString())
            .orElse(null);
    }

    private static String urlOf(
        HttpBeginExFW httpBeginEx,
        String path)
    {
        return header(httpBeginEx, HTTP_HEADER_SCHEME) + "://" + header(httpBeginEx, HTTP_HEADER_AUTHORITY) + path;
    }

    private static String callbackUrlOf(
        A2aBindingConfig binding,
        HttpBeginExFW httpBeginEx,
        A2aTarget target)
    {
        return binding.consent()
            ? binding.callbackUrl(header(httpBeginEx, HTTP_HEADER_SCHEME), header(httpBeginEx, HTTP_HEADER_AUTHORITY), target)
            : null;
    }

    private static String pathOf(
        String target)
    {
        final int query = target != null ? target.indexOf('?') : -1;
        return query >= 0 ? target.substring(0, query) : target;
    }

    private record A2aServerRequest(
        String agent,
        String extensions,
        String version,
        int contentLength,
        String url,
        String callbackUrl)
    {
    }

    @FunctionalInterface
    private interface A2aServerDecoder
    {
        int decode(
            A2aServer server,
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            DirectBufferEx buffer,
            int offset,
            int progress,
            int limit);
    }

    @FunctionalInterface
    private interface A2aServerStart
    {
        void start(
            A2aServer server,
            long traceId,
            long authorization);
    }

    @FunctionalInterface
    private interface A2aReplyDecoder
    {
        int decode(
            A2aStream stream,
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit);
    }

    @FunctionalInterface
    private interface A2aReplyEnd
    {
        void end(
            A2aStream stream,
            long traceId,
            long authorization);
    }

    private int decodeJsonRpc(
        A2aServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        server.decodedId = null;
        server.decodableJson = JsonEx.createParser(Map.of());
        server.decodableJson.wrap(buffer, progress, limit);
        server.decoder = decodeJsonRpcStart;
        server.decodedParserProgress = offset - progress;

        return offset + (int) (server.decodableJson.getLocation().getStreamOffset() - server.decodedParserProgress);
    }

    private int decodeJsonRpcStart(
        A2aServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            if (parser.next() != JsonParser.Event.START_OBJECT)
            {
                server.onDecodeParseError(traceId, authorization);
                break decode;
            }

            server.decoder = decodeJsonRpcNext;

            progress = offset + (int) (parser.getLocation().getStreamOffset() - server.decodedParserProgress);
        }

        return progress;
    }

    private int decodeJsonRpcNext(
        A2aServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            switch (event)
            {
            case KEY_NAME:
                switch (parser.getString())
                {
                case "jsonrpc":
                    server.decoder = decodeJsonRpcVersion;
                    break;
                case "id":
                    server.decoder = decodeJsonRpcId;
                    break;
                case "method":
                    server.decoder = decodeJsonRpcMethod;
                    break;
                case "params":
                    if (server.operation == null)
                    {
                        server.onDecodeInvalidRequest(traceId, authorization);
                        break decode;
                    }
                    server.decoder = decodeJsonRpcParamsStart;
                    break;
                default:
                    server.onDecodeInvalidRequest(traceId, authorization);
                    break decode;
                }
                break;
            case END_OBJECT:
                server.decoder = decodeJsonRpcEnd;
                break;
            default:
                server.onDecodeParseError(traceId, authorization);
                break decode;
            }

            progress = offset + (int) (parser.getLocation().getStreamOffset() - server.decodedParserProgress);
        }

        return progress;
    }

    private int decodeJsonRpcVersion(
        A2aServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            if (parser.next() != JsonParser.Event.VALUE_STRING || !JSON_RPC_VERSION.equals(parser.getString()))
            {
                server.onDecodeInvalidRequest(traceId, authorization);
                break decode;
            }

            server.decoder = decodeJsonRpcNext;

            progress = offset + (int) (parser.getLocation().getStreamOffset() - server.decodedParserProgress);
        }

        return progress;
    }

    private int decodeJsonRpcId(
        A2aServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            switch (event)
            {
            case VALUE_STRING:
                server.decodedId = quote(parser.getString());
                break;
            case VALUE_NUMBER:
                server.decodedId = parser.getString();
                break;
            case VALUE_NULL:
                server.decodedId = JSON_RPC_ID_NULL;
                break;
            default:
                server.onDecodeInvalidRequest(traceId, authorization);
                break decode;
            }

            server.decoder = decodeJsonRpcNext;

            progress = offset + (int) (parser.getLocation().getStreamOffset() - server.decodedParserProgress);
        }

        return progress;
    }

    private int decodeJsonRpcMethod(
        A2aServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            if (parser.next() != JsonParser.Event.VALUE_STRING)
            {
                server.onDecodeInvalidRequest(traceId, authorization);
                break decode;
            }

            final String method = parser.getString();
            final A2aOperation operation = operationOf(method);

            if (!supportedVersion(server.request.version()))
            {
                server.onDecodeVersionNotSupported(traceId, authorization);
                break decode;
            }
            else if (operation == null)
            {
                server.onDecodeMethodNotFound(traceId, authorization);
                break decode;
            }
            else if (operation.pushConfig() && !server.binding.pushSupported())
            {
                server.onDecodePushNotificationNotSupported(traceId, authorization);
                break decode;
            }
            else if (!server.onResolve(traceId, authorization, operation.method()))
            {
                break decode;
            }

            server.operation = operation;
            server.decoder = decodeJsonRpcNext;

            progress = offset + (int) (parser.getLocation().getStreamOffset() - server.decodedParserProgress);
        }

        return progress;
    }

    private int decodeJsonRpcParamsStart(
        A2aServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            if (parser.next() != JsonParser.Event.START_OBJECT)
            {
                server.onDecodeInvalidParams(traceId, authorization);
                break decode;
            }

            server.decodedParamsProgress = (int) parser.getLocation().getStreamOffset() - 1;
            server.decodedSkipObjectDepth = 1;

            if (server.operation.message() && !server.binding.consent() &&
                (server.request.contentLength() < 0 || server.request.contentLength() > decodeMax))
            {
                server.onDecodeMessageParams(traceId, authorization);
                server.decoder = decodeJsonRpcParamsStream;
            }
            else
            {
                server.decoder = decodeJsonRpcParamsBuffer;
            }

            progress = offset + server.decodedParamsProgress - server.decodedParserProgress;
        }

        return progress;
    }

    private int decodeJsonRpcParamsStream(
        A2aServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParser parser = server.decodableJson;
        final boolean inlinePush = server.binding.pushSupported();

        while (parser.hasNext() && server.decoder == decodeJsonRpcParamsStream)
        {
            final JsonParser.Event event = parser.next();
            if (event == JsonParser.Event.START_OBJECT)
            {
                server.decodedSkipObjectDepth++;

                if (inlinePush && server.decodedSkipObjectDepth == 2 && "configuration".equals(server.decodedKey))
                {
                    server.decodedConfigurationDepth = server.decodedSkipObjectDepth;
                }
                else if (inlinePush && server.decodedConfigurationDepth != 0 &&
                    server.decodedSkipObjectDepth == server.decodedConfigurationDepth + 1 &&
                    inlinePushKey(server.decodedKey))
                {
                    server.onDecodeInlinePushUnbuffered(traceId, authorization);
                }
            }
            else if (event == JsonParser.Event.END_OBJECT)
            {
                server.decodedSkipObjectDepth--;
                if (server.decodedSkipObjectDepth == 0)
                {
                    server.decoder = decodeJsonRpcParamsEnd;
                }
                else if (server.decodedSkipObjectDepth < server.decodedConfigurationDepth)
                {
                    server.decodedConfigurationDepth = 0;
                }
            }
            else if (event == JsonParser.Event.KEY_NAME)
            {
                server.decodedKey = parser.getString();
            }

            if (server.decoder == decodeJsonRpcParamsEnd)
            {
                break;
            }
        }

        if (server.decoder != decodeIgnore)
        {
            server.decodeParams(traceId, authorization, buffer, offset, (int) parser.getLocation().getStreamOffset());
        }

        return offset + server.decodedParamsProgress - server.decodedParserProgress;
    }

    private static String taskIdOf(
        A2aDataExFW dataEx)
    {
        return switch (dataEx.kind())
        {
        case A2aDataExFW.KIND_TASK -> dataEx.task().taskId().asString();
        case A2aDataExFW.KIND_STATUS_UPDATE -> dataEx.statusUpdate().taskId().asString();
        case A2aDataExFW.KIND_ARTIFACT_UPDATE -> dataEx.artifactUpdate().taskId().asString();
        case A2aDataExFW.KIND_MESSAGE -> dataEx.message().taskId().asString();
        default -> null;
        };
    }

    private static boolean inlinePushKey(
        String key)
    {
        return "taskPushNotificationConfig".equals(key);
    }

    private int decodeJsonRpcParamsEnd(
        A2aServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParser parser = server.decodableJson;
        final int decodedParamsLimit = (int) parser.getLocation().getStreamOffset();

        server.decodeParams(traceId, authorization, buffer, offset, decodedParamsLimit);

        if (server.decodedParamsProgress == decodedParamsLimit)
        {
            server.decoder = decodeJsonRpcNext;
        }

        return offset + server.decodedParamsProgress - server.decodedParserProgress;
    }

    private int decodeJsonRpcParamsBuffer(
        A2aServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParser parser = server.decodableJson;

        boolean complete = false;
        while (!complete && parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            if (event == JsonParser.Event.START_OBJECT)
            {
                server.decodedSkipObjectDepth++;
            }
            else if (event == JsonParser.Event.END_OBJECT)
            {
                server.decodedSkipObjectDepth--;
                complete = server.decodedSkipObjectDepth == 0;
            }
        }

        progress = offset + server.decodedParamsProgress - server.decodedParserProgress;

        if (complete)
        {
            final int paramsLimit = (int) parser.getLocation().getStreamOffset();
            final int paramsStart = progress;
            final int paramsEnd = offset + paramsLimit - server.decodedParserProgress;

            server.decodedParamsProgress = paramsLimit;
            server.decoder = decodeJsonRpcNext;
            server.onDecodeParams(traceId, authorization, buffer, paramsStart, paramsEnd);

            progress = paramsEnd;
        }
        else if (limit - progress >= decodeMax)
        {
            server.onDecodeInvalidRequest(traceId, authorization);
        }

        return progress;
    }

    private int decodeJsonRpcEnd(
        A2aServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParser parser = server.decodableJson;

        decode:
        {
            if (parser.hasNext())
            {
                server.onDecodeParseError(traceId, authorization);
                break decode;
            }

            parser.close();

            if (server.operation == null || server.decodedId == null)
            {
                server.onDecodeInvalidRequest(traceId, authorization);
                break decode;
            }

            server.decoder = decodeDone;

            if (server.stream == null)
            {
                server.onDecodeOperation(traceId, authorization, null, null, 0, 0);
            }

            progress = offset + (int) (parser.getLocation().getStreamOffset() - server.decodedParserProgress);
        }

        return progress;
    }

    private int decodeIgnore(
        A2aServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return limit;
    }

    private final class A2aServer
    {
        private final MessageConsumer net;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final String credentials;
        private final A2aBindingConfig binding;
        private final A2aServerRequest request;
        private final A2aServerStart start;
        private final LongCompletionCallback acquireCompletion;

        private long authorization;
        private long resolvedId;
        private Runnable deauthorize;

        private A2aOperation operation;
        private A2aPushRegistration pushRegistration;
        private A2aPushRegistration pushDeletion;
        private A2aPushRegistration pushIntent;
        private String pushReplaced;
        private String pushCorrelation;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private long replyBud;
        private int replyPad;

        private int state;

        private int decodeSlot = NO_SLOT;
        private int decodeSlotOffset;
        private int decodeSlotReserved;
        private int decodedParserProgress;

        private boolean sseUpgrade;
        private int encodeSlot = NO_SLOT;
        private int encodeSlotOffset;
        private long encodeSlotTraceId;

        private A2aServerDecoder decoder;

        private JsonParserEx decodableJson;
        private String decodedId;
        private String activatedExtensions;
        private int decodedParamsProgress;
        private int decodedSkipObjectDepth;
        private String decodedKey;
        private int decodedConfigurationDepth;
        private A2aPushRegistration inlinePush;

        private A2aStream stream;
        private Runnable forward;
        private String taskAlias;
        private String syntheticKey;
        private JsonObject syntheticRecord;
        private String realTaskId;

        private A2aServer(
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long authorization,
            String credentials,
            Runnable deauthorize,
            A2aBindingConfig binding,
            A2aServerRequest request,
            A2aServerStart start,
            A2aServerDecoder decoder)
        {
            this.net = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.authorization = authorization;
            this.credentials = credentials;
            this.deauthorize = deauthorize;
            this.binding = binding;
            this.request = request;
            this.start = start;
            this.decoder = decoder;
            this.initialMax = decodeMax;
            this.acquireCompletion = new LongCompletionCallback()
            {
                @Override
                public void completed(
                    long contextId,
                    long sessionId)
                {
                    onAcquired(sessionId);
                }

                @Override
                public void failed(
                    long contextId,
                    Throwable ex)
                {
                    onAcquired(GuardHandler.NOT_AUTHORIZED);
                }
            };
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
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onNetEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onNetAbort(abort);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onNetFlush(flush);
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
            final long authorization = begin.authorization();

            initialSeq = begin.sequence();
            initialAck = begin.acknowledge();

            state = StreamState.openInitial(state);

            if (credentials != null)
            {
                binding.guard.reauthorize(traceId, binding.id, initialId, credentials, acquireCompletion);
            }
            else
            {
                doNetWindow(traceId, authorization, 0, 0);

                start.start(this, traceId, authorization);
            }
        }

        private void onAcquired(
            long sessionId)
        {
            final long traceId = supplyTraceId.getAsLong();
            final boolean authorized = (sessionId & GuardHandler.MASK_AUTHORIZED) != 0L;

            if (authorized)
            {
                deauthorize = () -> binding.guard.deauthorize(sessionId);
            }

            if (StreamState.initialClosed(state))
            {
                onNetClosed();
            }
            else if (authorized)
            {
                authorization = sessionId;

                doNetWindow(traceId, authorization, 0, 0);

                start.start(this, traceId, authorization);
            }
            else
            {
                decoder = decodeIgnore;

                doNetWindow(traceId, authorization, 0, 0);
                doEncodeResponseBearerError(traceId, authorization, A2aBearerError.INVALID_TOKEN);
            }
        }

        private void onNetData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long budgetId = data.budgetId();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            initialSeq = sequence + data.reserved();

            assert initialAck <= initialSeq;

            if (initialSeq > initialAck + decodeMax)
            {
                cleanupNet(traceId, authorization);
            }
            else
            {
                final OctetsFW payload = data.payload();
                int reserved = data.reserved();
                DirectBufferEx buffer = payload.buffer();
                int offset = payload.offset();
                int limit = payload.limit();

                if (decodeSlot != NO_SLOT)
                {
                    final MutableDirectBufferEx slotBuffer = decodePool.buffer(decodeSlot);
                    slotBuffer.putBytes(decodeSlotOffset, buffer, offset, limit - offset);
                    decodeSlotOffset += limit - offset;
                    decodeSlotReserved += reserved;

                    buffer = slotBuffer;
                    offset = 0;
                    limit = decodeSlotOffset;
                    reserved = decodeSlotReserved;
                }

                if (decodableJson != null)
                {
                    final int delta = (int) (decodableJson.getLocation().getStreamOffset() - decodedParserProgress);
                    decodableJson.wrap(buffer, offset + delta, limit);
                }

                decodeNet(traceId, authorization, budgetId, reserved, buffer, offset, limit);
            }
        }

        private void onNetEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            state = StreamState.closingInitial(state);

            doDecodeEnd(traceId, authorization);
        }

        private void doDecodeEnd(
            long traceId,
            long authorization)
        {
            final boolean forwarding = decodeSlot != NO_SLOT &&
                decoder == decodeJsonRpcParamsEnd;

            if (StreamState.initialClosing(state) && !StreamState.initialClosed(state) && !forwarding)
            {
                if (decoder != decodeDone && decoder != decodeIgnore)
                {
                    onDecodeParseError(traceId, authorization);
                }

                cleanupDecodeSlot();
                state = StreamState.closeInitial(state);

                if (stream != null)
                {
                    stream.doAppEnd(traceId, authorization);
                }
            }
        }

        private void onNetAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            state = StreamState.closeInitial(state);

            if (stream != null)
            {
                stream.doAppAbort(traceId, authorization);
            }
        }

        private void onNetFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final long traceId = flush.traceId();
            final int reserved = flush.reserved();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            initialSeq = sequence + reserved;

            assert initialAck <= initialSeq;

            if (initialSeq > initialAck + decodeMax)
            {
                cleanupNet(traceId, authorization);
            }
        }

        private void onNetWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();
            final long budgetId = window.budgetId();
            final int padding = window.padding();

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

            state = StreamState.openReply(state);
            replyAck = acknowledge;
            replyMax = maximum;
            replyBud = budgetId;
            replyPad = padding;

            assert replyAck <= replySeq;

            if (encodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx buffer = encodePool.buffer(encodeSlot);
                final int limit = encodeSlotOffset;

                encodeNet(encodeSlotTraceId, budgetId, buffer, 0, limit);
            }

            if (stream != null)
            {
                stream.flushAppWindow(traceId, authorization, 0L, replyPadding(), encodeSlotOffset, encodeMax);
            }
        }

        private void onNetReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();

            if (stream != null)
            {
                stream.doAppReset(traceId, authorization);
                stream.doAppEnd(traceId, authorization);
            }

            cleanupNet(traceId, authorization);
        }

        private void onDecodeParseError(
            long traceId,
            long authorization)
        {
            doEncodeResponseError(traceId, authorization, A2aError.PARSE_ERROR.code(), null, JSON_RPC_ID_NULL);
        }

        private void onDecodeInvalidRequest(
            long traceId,
            long authorization)
        {
            doEncodeResponseError(traceId, authorization, A2aError.INVALID_REQUEST.code(), null, idOrNull());
        }

        private void onDecodeInvalidParams(
            long traceId,
            long authorization)
        {
            doEncodeResponseError(traceId, authorization, A2aError.INVALID_PARAMS.code(), null, idOrNull());
        }

        private boolean permits(
            String method)
        {
            return (!A2aOperation.CREATE_TASK_PUSH_NOTIFICATION_CONFIG.method().equals(method) || binding.pushSupported()) &&
                binding.permits(method, authorization);
        }

        private boolean onResolve(
            long traceId,
            long authorization,
            String method)
        {
            final A2aRouteConfig route = binding.resolve(method, authorization);

            if (route != null)
            {
                resolvedId = route.id;
            }
            else if (binding.routes(method))
            {
                doEncodeResponseForbidden(traceId, authorization, String.join(" ", binding.rolesOf(method)));
            }
            else if (A2aOperation.AGENT_CARD_METHOD.equals(method))
            {
                doEncodeResponseStatus(traceId, authorization, STATUS_404);
            }
            else
            {
                onDecodeMethodNotFound(traceId, authorization);
            }

            return route != null;
        }

        private void doEncodeResponseForbidden(
            long traceId,
            long authorization,
            String scopes)
        {
            decoder = decodeIgnore;

            final boolean authenticated = (authorization & GuardHandler.MASK_AUTHORIZED) != 0L;
            final String status = authenticated ? STATUS_403 : STATUS_401;
            final String wwwAuthenticate =
                bearerChallenge(BEARER_REALM, scopes, authenticated ? A2aBearerError.INSUFFICIENT_SCOPE : null);

            doNetBegin(traceId, authorization, httpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(status))
                .headersItem(h -> h.name(HTTP_HEADER_WWW_AUTHENTICATE).value(wwwAuthenticate))
                .build());
            doEncodeResponseEnd(traceId, authorization);
        }

        private void onDecodeMethodNotFound(
            long traceId,
            long authorization)
        {
            doEncodeResponseError(traceId, authorization, A2aError.METHOD_NOT_FOUND.code(), null, idOrNull());
        }

        private void onDecodePushNotificationNotSupported(
            long traceId,
            long authorization)
        {
            doEncodeResponseError(traceId, authorization, A2aError.PUSH_NOTIFICATION_NOT_SUPPORTED.code(), null, idOrNull());
        }

        private void onDecodeVersionNotSupported(
            long traceId,
            long authorization)
        {
            doEncodeResponseError(traceId, authorization, A2aError.VERSION_NOT_SUPPORTED.code(), null, idOrNull());
        }

        private void doEncodeReset(
            long traceId,
            long authorization,
            A2aResetExFW resetEx)
        {
            if (resetEx != null && resetEx.kind() == A2aResetExFW.KIND_BEARER)
            {
                doEncodeResponseBearer(traceId, authorization, resetEx.bearer());
            }
            else if (resetEx != null && resetEx.kind() == A2aResetExFW.KIND_ERROR)
            {
                final A2aErrorResetExFW error = resetEx.error();
                final int code = error.code();

                if (code >= STATUS_RANGE_MIN && code <= STATUS_RANGE_MAX)
                {
                    doEncodeResponseStatus(traceId, authorization, Integer.toString(code));
                }
                else if (operation != null)
                {
                    doEncodeResponseError(traceId, authorization, code, error.message().asString(), idOrNull());
                }
                else
                {
                    doEncodeResponseStatus(traceId, authorization, STATUS_502);
                }
            }
            else
            {
                doEncodeResponseStatus(traceId, authorization, STATUS_502);
            }
        }

        private String idOrNull()
        {
            return decodedId != null ? decodedId : JSON_RPC_ID_NULL;
        }

        private void onDecodeMessageParams(
            long traceId,
            long authorization)
        {
            final int contentLength = request.contentLength() >= 0
                ? request.contentLength() - decodedParamsProgress - 1
                : -1;

            stream = new A2aStream(this);
            stream.doAppBegin(traceId, authorization, beginEx(null, contentLength));
        }

        private void onDecodeInlinePushUnbuffered(
            long traceId,
            long authorization)
        {
            decoder = decodeIgnore;
            doEncodeResponseStatus(traceId, authorization, STATUS_413);
            stream.doAppReset(traceId, authorization);
            stream.doAppAbort(traceId, authorization);
        }

        private void decodeParams(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int parsed)
        {
            if (parsed > decodedParamsProgress)
            {
                final int decodedOffset = offset + decodedParamsProgress - decodedParserProgress;
                final int decodedLimit = offset + parsed - decodedParserProgress;
                final int decodedProgress = stream.doAppData(traceId, authorization, buffer, decodedOffset, decodedLimit);

                decodedParamsProgress = decodedProgress - offset + decodedParserProgress;
            }
        }

        private boolean pushRegisterable(
            String webhook,
            String configId)
        {
            return webhook != null && configId != null && binding.pushPolicy.permits(webhook);
        }

        private void onInlineReply(
            long traceId,
            OctetsFW extension)
        {
            final A2aDataExFW dataEx = extension.sizeof() > 0 ? extension.get(a2aDataExRO::tryWrap) : null;
            final String taskId = dataEx != null ? taskIdOf(dataEx) : null;

            if (taskId != null && !taskId.isEmpty())
            {
                final A2aPushRegistration inline = inlinePush;

                inlinePush = null;
                pushIntent = null;
                push.learn(binding, new A2aPushRegistration(inline.agent(), taskId, inline.configId(), inline.scopedConfigId(),
                    inline.webhook(), inline.token(), inline.scheme(), inline.credentials(), inline.principal()),
                    ignored -> {});
            }
        }

        private void discardPushIntent()
        {
            if (pushIntent != null)
            {
                final A2aPushRegistration intent = pushIntent;

                pushIntent = null;
                inlinePush = null;
                push.discard(binding, intent, pushReplaced, ignored -> {});
            }
        }

        private void onDecodeParams(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int start,
            int end)
        {
            JsonObject params = null;

            try
            {
                final DirectBufferInputStreamEx input = new DirectBufferInputStreamEx();
                input.wrap(buffer, start, end - start);
                params = Json.createReader(input).readObject();
            }
            catch (JsonException | IllegalStateException ex)
            {
                onDecodeInvalidParams(traceId, authorization);
            }

            if (params != null)
            {
                onDecodeOperation(traceId, authorization, params, buffer, start, end);
            }
        }

        private void onDecodeOperation(
            long traceId,
            long authorization,
            JsonObject params,
            DirectBufferEx buffer,
            int start,
            int end)
        {
            final A2aRequestParams routed = params != null || !operation.message()
                ? requestOf(operation, params)
                : null;

            final A2aPushRegistration registration =
                routed != null && operation == A2aOperation.CREATE_TASK_PUSH_NOTIFICATION_CONFIG
                ? pushRegistrationOf(routed, params)
                : null;

            final JsonObject inline = routed != null && operation.message() && binding.pushSupported()
                ? inlinePushConfigOf(params)
                : null;

            final boolean inlineInvalid = inline != null && (messageIdOf(params) == null ||
                !pushRegisterable(inline.getString("url", null), inline.getString("id", supplyPushId.get())));

            if (routed == null || operation == A2aOperation.CREATE_TASK_PUSH_NOTIFICATION_CONFIG &&
                !(registration != null && pushRegisterable(registration.webhook(), registration.configId())) || inlineInvalid)
            {
                onDecodeInvalidParams(traceId, authorization);
            }
            else if (operation.message() && !binding.pushSupported() && inlinePushOf(params))
            {
                onDecodePushNotificationNotSupported(traceId, authorization);
            }
            else if (operation.pushConfigRead() && binding.pushSupported())
            {
                onDecodePushRead(traceId, authorization, routed.taskId(), params);
            }
            else
            {
                byte[] body = null;
                final A2aPushRegistration inlineRegistration = inline != null ? inlinePushRegistrationOf(params, inline) : null;

                if (registration != null)
                {
                    body = Json.createObjectBuilder(params)
                        .add("configId", registration.scopedConfigId())
                        .add("config", JsonValue.EMPTY_JSON_OBJECT)
                        .build()
                        .toString()
                        .getBytes(UTF_8);
                }
                else if (inlineRegistration != null)
                {
                    body = withoutInlinePush(params, inlineRegistration.scopedConfigId()).toString().getBytes(UTF_8);
                }
                else if (operation.content() && params != null)
                {
                    body = new byte[end - start];
                    buffer.getBytes(start, body);
                }

                pushRegistration = registration;
                inlinePush = inlineRegistration;

                final byte[] content = body;
                final Runnable forward = () ->
                {
                    stream = new A2aStream(this);
                    stream.pending = content != null ? new UnsafeBufferEx(content) : null;
                    stream.doAppBegin(traceId, authorization, beginEx(routed, content != null ? content.length : -1));
                };
                this.forward = forward;

                final String taskId = binding.consent() && !operation.pushConfig()
                    ? syntheticCandidateOf(routed, params)
                    : null;

                if (registration != null || inlinePush != null)
                {
                    decoder = decodeIgnore;
                    pushIntent = registration != null ? registration : inlinePush;
                    pushCorrelation = pushIntent.scopedConfigId();
                    push.register(binding, pushIntent,
                        () ->
                        {
                            pushIntent = null;
                            inlinePush = null;
                            doEncodeResponseError(traceId, authorization, A2aError.TASK_NOT_FOUND.code(), null, idOrNull());
                        },
                        replaced -> pushReplaced = replaced,
                        error ->
                        {
                            if (error == null)
                            {
                                forward.run();
                            }
                            else
                            {
                                pushIntent = null;
                                inlinePush = null;
                                doEncodeResponseError(traceId, authorization, A2aError.INTERNAL_ERROR.code(), null, idOrNull());
                            }
                        });
                }
                else if (operation == A2aOperation.DELETE_TASK_PUSH_NOTIFICATION_CONFIG && binding.pushSupported())
                {
                    decoder = decodeIgnore;
                    push.find(binding, request.agent(), routed.taskId(), params.getString("id", null),
                        binding.identity(authorization), found ->
                        {
                            if (found != null)
                            {
                                pushDeletion = found;
                                pushCorrelation = found.scopedConfigId();

                                final byte[] deletion = Json.createObjectBuilder()
                                    .add("taskId", routed.taskId())
                                    .add("id", found.scopedConfigId())
                                    .build()
                                    .toString()
                                    .getBytes(UTF_8);

                                stream = new A2aStream(this);
                                stream.pending = new UnsafeBufferEx(deletion);
                                stream.doAppBegin(traceId, authorization, beginEx(routed, deletion.length));
                            }
                            else if (!StreamState.replyClosed(state))
                            {
                                doEncodeResponseError(traceId, authorization, A2aError.TASK_NOT_FOUND.code(), null,
                                    idOrNull());
                            }
                        });
                }
                else if (taskId != null)
                {
                    decoder = decodeIgnore;
                    binding.authorizationStore.get(authorizationTaskKey(taskId), (key, record) ->
                        onSyntheticTask(traceId, authorization, taskId, record, routed, params, forward));
                }
                else
                {
                    forward.run();
                }
            }
        }

        private JsonObject inlinePushConfigOf(
            JsonObject params)
        {
            final JsonObject configuration = params != null && params.get("configuration") instanceof JsonObject object
                ? object
                : null;

            return configuration != null && configuration.get("taskPushNotificationConfig") instanceof JsonObject config
                ? config
                : null;
        }

        private String messageIdOf(
            JsonObject params)
        {
            return params != null && params.get("message") instanceof JsonObject message
                ? message.getString("messageId", null)
                : null;
        }

        private JsonObject withoutInlinePush(
            JsonObject params,
            String scopedConfigId)
        {
            final JsonObjectBuilder configuration = Json.createObjectBuilder();
            final JsonObject blanked = Json.createObjectBuilder().add("id", scopedConfigId).build();

            params.getJsonObject("configuration").forEach((name, value) ->
            {
                configuration.add(name, inlinePushKey(name) ? blanked : value);
            });

            return Json.createObjectBuilder(params).add("configuration", configuration).build();
        }

        private A2aPushRegistration inlinePushRegistrationOf(
            JsonObject params,
            JsonObject config)
        {
            final JsonObject authentication = config.get("authentication") instanceof JsonObject object ? object : null;
            final String configId = config.getString("id", supplyPushId.get());

            return new A2aPushRegistration(
                request.agent(),
                null,
                configId,
                A2aPushScopedId.configId(request.agent(), messageIdOf(params), configId),
                config.getString("url", null),
                config.getString("token", null),
                authentication != null ? authentication.getString("scheme", null) : null,
                authentication != null ? authentication.getString("credentials", null) : null,
                binding.identity(authorization));
        }

        private String authorizationTaskKey(
            String taskId)
        {
            return String.format(AUTHORIZATION_TASK_KEY_FORMAT, request.agent() != null ? request.agent() : "", taskId);
        }

        private String authorizationGoneKey(
            String taskId)
        {
            return String.format(AUTHORIZATION_GONE_KEY_FORMAT, request.agent() != null ? request.agent() : "", taskId);
        }

        private String syntheticCandidateOf(
            A2aRequestParams routed,
            JsonObject params)
        {
            String taskId = routed.taskId();

            if (taskId == null && operation.message())
            {
                final JsonObject body = routed.body() instanceof JsonObject routedBody ? routedBody : params;
                taskId = body != null && body.get("message") instanceof JsonObject message
                    ? message.getString("taskId", null)
                    : null;
            }

            return taskId;
        }

        private void onSyntheticTask(
            long traceId,
            long authorization,
            String taskId,
            String recordValue,
            A2aRequestParams routed,
            JsonObject params,
            Runnable forward)
        {
            if (!StreamState.replyClosed(state))
            {
                if (recordValue == null)
                {
                    binding.authorizationStore.get(authorizationGoneKey(taskId), (key, gone) ->
                    {
                        if (StreamState.replyClosed(state))
                        {
                            return;
                        }

                        if (gone != null)
                        {
                            doEncodeResponseError(traceId, authorization, A2aError.TASK_NOT_FOUND.code(), null, idOrNull());
                        }
                        else
                        {
                            forward.run();
                        }
                    });
                }
                else
                {
                    final JsonObject record = Json.createReader(new StringReader(recordValue)).readObject();
                    final String real = record.getString("real", null);
                    final String url = record.getString("url");
                    final boolean authorized = "authorized".equals(record.getString("state", null));
                    final JsonObject base = routed.body() instanceof JsonObject routedBody ? routedBody : params;

                    if (real != null)
                    {
                        forwardSynthetic(traceId, authorization, taskId, record, real, routed,
                            withTaskId(base, taskId, real));
                    }
                    else if (operation == A2aOperation.CANCEL_TASK)
                    {
                        final A2aStream held = consents.get(taskId);
                        if (held != null)
                        {
                            held.cancelConsent(traceId, authorization);
                        }
                        else
                        {
                            dropAuthorizationRecord(taskId);
                        }

                        doEncodeResult(traceId, authorization, Json.createObjectBuilder()
                            .add("id", taskId)
                            .add("contextId", taskId)
                            .add("status", Json.createObjectBuilder().add("state", "TASK_STATE_CANCELED"))
                            .build());
                    }
                    else if (operation.message() && authorized)
                    {
                        forwardSynthetic(traceId, authorization, taskId, record, null, routed,
                            withoutTaskId(base));
                    }
                    else
                    {
                        doEncodeAuthorizationRequest(traceId, authorization, taskId, url);
                    }
                }
            }
        }

        private void forwardSynthetic(
            long traceId,
            long authorization,
            String taskId,
            JsonObject record,
            String real,
            A2aRequestParams routed,
            JsonObject rewritten)
        {
            final byte[] content = rewritten.toString().getBytes(UTF_8);
            final A2aRequestParams forwarded = new A2aRequestParams(
                real != null && routed.taskId() != null ? real : routed.taskId(), rewritten);

            this.taskAlias = taskId;
            this.syntheticKey = authorizationTaskKey(taskId);
            this.syntheticRecord = record;
            this.realTaskId = real;

            final Runnable forwardRewritten = () ->
            {
                stream = new A2aStream(this);
                stream.pending = new UnsafeBufferEx(content);
                stream.doAppBegin(traceId, authorization, beginEx(forwarded, content.length));
            };
            this.forward = forwardRewritten;
            forwardRewritten.run();
        }

        private void dropAuthorizationRecord(
            String taskId)
        {
            final Duration tombstone = binding.authorizationTimeout != null
                ? binding.authorizationTimeout
                : authorizationTimeout;

            binding.authorizationStore.delete(authorizationTaskKey(taskId), ignored -> {});
            binding.authorizationStore.put(authorizationGoneKey(taskId), taskId, tombstone, ignored -> {});
        }

        private void learnRealTaskId(
            JsonValue canonical)
        {
            if (realTaskId == null && syntheticKey != null && canonical instanceof JsonObject object)
            {
                final String learned = realTaskIdOf(object);

                if (learned != null)
                {
                    this.realTaskId = learned;
                    binding.authorizationStore.put(syntheticKey, Json.createObjectBuilder(syntheticRecord)
                        .add("real", learned)
                        .build()
                        .toString(), recordTtl(binding), ignored -> {});
                }
            }
        }

        private void onDecodePushRead(
            long traceId,
            long authorization,
            String taskId,
            JsonObject members)
        {
            final int pageSize = members.containsKey("pageSize") ? integerOf(members.get("pageSize")) : 0;
            final int pageOffset = members.containsKey("pageToken") ? integerOf(members.get("pageToken")) : 0;

            if (pageSize < 0 || pageOffset < 0)
            {
                onDecodeInvalidParams(traceId, authorization);
            }
            else
            {
                decoder = decodeIgnore;

                push.read(binding, request.agent(), taskId, binding.identity(authorization), registrations ->
                    onPushRead(traceId, authorization, registrations, members.getString("id", null), pageOffset, pageSize));
            }
        }

        private void onPushRead(
            long traceId,
            long authorization,
            List<A2aPushRegistration> registrations,
            String configId,
            int pageOffset,
            int pageSize)
        {
            if (!StreamState.replyClosed(state))
            {
                if (operation == A2aOperation.GET_TASK_PUSH_NOTIFICATION_CONFIG)
                {
                    final A2aPushRegistration found = registrations.stream()
                        .filter(r -> configId.equals(r.configId()))
                        .findFirst()
                        .orElse(null);

                    if (found != null)
                    {
                        doEncodeResult(traceId, authorization, A2aServerPushFactory.configOf(found));
                    }
                    else
                    {
                        doEncodeResponseError(traceId, authorization, A2aError.TASK_NOT_FOUND.code(), null, idOrNull());
                    }
                }
                else
                {
                    final int pageLimit = pageSize > 0
                        ? Math.min(pageOffset + pageSize, registrations.size())
                        : registrations.size();
                    final JsonArrayBuilder page = Json.createArrayBuilder();
                    for (int index = Math.min(pageOffset, registrations.size()); index < pageLimit; index++)
                    {
                        page.add(A2aServerPushFactory.configOf(registrations.get(index)));
                    }

                    final JsonObjectBuilder list = Json.createObjectBuilder().add("configs", page);
                    if (pageLimit < registrations.size())
                    {
                        list.add("nextPageToken", Integer.toString(pageLimit));
                    }

                    doEncodeResult(traceId, authorization, list.build());
                }
            }
        }

        private void doEncodeResult(
            long traceId,
            long authorization,
            JsonValue result)
        {
            doEncodeResponseBegin(traceId, authorization, CONTENT_TYPE_JSON);
            doNetBytes(traceId, authorization, resultPreamble());
            doNetBytes(traceId, authorization, result.toString().getBytes(UTF_8));
            doNetBytes(traceId, authorization, "}".getBytes(UTF_8));
            doEncodeResponseEnd(traceId, authorization);
        }

        private A2aPushRegistration pushRegistrationOf(
            A2aRequestParams routed,
            JsonObject params)
        {
            final JsonObject config = params != null && params.get("config") instanceof JsonObject object ? object : null;
            final JsonObject authentication = config != null && config.get("authentication") instanceof JsonObject object
                ? object
                : null;
            final String webhook = config != null ? config.getString("url", null) : null;
            final String configId = params != null ? params.getString("configId", null) : null;

            return webhook != null && configId != null
                ? new A2aPushRegistration(
                    request.agent(),
                    routed.taskId(),
                    configId,
                    A2aPushScopedId.configId(request.agent(), routed.taskId(), configId),
                    webhook,
                    config.getString("token", null),
                    authentication != null ? authentication.getString("scheme", null) : null,
                    authentication != null ? authentication.getString("credentials", null) : null,
                    binding.identity(authorization))
                : null;
        }

        private A2aBeginExFW beginEx(
            A2aRequestParams routed,
            int contentLength)
        {
            final String agent = request.agent();
            final String extensions = request.extensions();
            final String replyTo = pushCorrelation != null ? binding.qname : null;

            final A2aBeginExFW.Builder builder = a2aBeginExRW.wrap(codecBuffer, 0, codecBuffer.capacity()).typeId(a2aTypeId);

            switch (operation)
            {
            case SEND_MESSAGE:
                builder.sendMessage(b ->
                {
                    ifPresent(agent, b::agent);
                    ifPresent(extensions, b::extensions);
                    b.contentLength(contentLength);
                    ifPresent(request.callbackUrl(), b::authorizationCallback);
                    ifPresent(replyTo, b::replyTo);
                    ifPresent(pushCorrelation, b::correlationId);
                });
                break;
            case SEND_STREAMING_MESSAGE:
                builder.sendStreamingMessage(b ->
                {
                    ifPresent(agent, b::agent);
                    ifPresent(extensions, b::extensions);
                    b.contentLength(contentLength);
                    ifPresent(request.callbackUrl(), b::authorizationCallback);
                    ifPresent(replyTo, b::replyTo);
                    ifPresent(pushCorrelation, b::correlationId);
                });
                break;
            case GET_TASK:
                builder.getTask(b ->
                {
                    ifPresent(agent, b::agent);
                    ifPresent(extensions, b::extensions);
                    b.taskId(routed.taskId()).contentLength(contentLength);
                });
                break;
            case LIST_TASKS:
                builder.listTasks(b ->
                {
                    ifPresent(agent, b::agent);
                    ifPresent(extensions, b::extensions);
                    b.contentLength(contentLength);
                });
                break;
            case CANCEL_TASK:
                builder.cancelTask(b ->
                {
                    ifPresent(agent, b::agent);
                    ifPresent(extensions, b::extensions);
                    b.taskId(routed.taskId()).contentLength(contentLength);
                });
                break;
            case SUBSCRIBE_TO_TASK:
                builder.subscribeToTask(b ->
                {
                    ifPresent(agent, b::agent);
                    ifPresent(extensions, b::extensions);
                    b.taskId(routed.taskId()).contentLength(contentLength);
                });
                break;
            case CREATE_TASK_PUSH_NOTIFICATION_CONFIG:
                builder.createTaskPushNotificationConfig(b ->
                {
                    ifPresent(agent, b::agent);
                    ifPresent(extensions, b::extensions);
                    b.taskId(routed.taskId()).contentLength(contentLength);
                    ifPresent(replyTo, b::replyTo);
                    ifPresent(pushCorrelation, b::correlationId);
                });
                break;
            case GET_TASK_PUSH_NOTIFICATION_CONFIG:
                builder.getTaskPushNotificationConfig(b ->
                {
                    ifPresent(agent, b::agent);
                    ifPresent(extensions, b::extensions);
                    b.taskId(routed.taskId()).contentLength(contentLength);
                });
                break;
            case LIST_TASK_PUSH_NOTIFICATION_CONFIGS:
                builder.listTaskPushNotificationConfigs(b ->
                {
                    ifPresent(agent, b::agent);
                    ifPresent(extensions, b::extensions);
                    b.taskId(routed.taskId()).contentLength(contentLength);
                });
                break;
            case DELETE_TASK_PUSH_NOTIFICATION_CONFIG:
                builder.deleteTaskPushNotificationConfig(b ->
                {
                    ifPresent(agent, b::agent);
                    ifPresent(extensions, b::extensions);
                    b.taskId(routed.taskId()).contentLength(contentLength);
                    ifPresent(replyTo, b::replyTo);
                    ifPresent(pushCorrelation, b::correlationId);
                });
                break;
            default:
                builder.getExtendedAgentCard(b ->
                {
                    ifPresent(agent, b::agent);
                    ifPresent(extensions, b::extensions);
                });
                break;
            }

            return builder.build();
        }

        private void doEncodeResponseError(
            long traceId,
            long authorization,
            int code,
            String message,
            String id)
        {
            decoder = decodeIgnore;

            if (!StreamState.replyOpening(state))
            {
                doEncodeResponseBegin(traceId, authorization, CONTENT_TYPE_JSON);

                final String reason = A2aError.reason(code);
                final String data = reason != null
                    ? ",\"data\":[{\"@type\":\"type.googleapis.com/google.rpc.ErrorInfo\",\"reason\":\"%s\",\"domain\":\"%s\"}]"
                        .formatted(reason, A2aError.DOMAIN)
                    : "";
                final byte[] body = "{\"jsonrpc\":\"2.0\",\"id\":%s,\"error\":{\"code\":%d,\"message\":%s%s}}"
                    .formatted(id, code, quote(message != null ? message : A2aError.message(code)), data)
                    .getBytes(UTF_8);

                doNetData(traceId, authorization, new UnsafeBufferEx(body), 0, body.length);
                doEncodeResponseEnd(traceId, authorization);
            }
            else
            {
                doNetAbort(traceId, authorization);
            }

            if (stream != null)
            {
                stream.doAppAbort(traceId, authorization);
            }
        }

        private void doEncodeResponseStatus(
            long traceId,
            long authorization,
            String status)
        {
            decoder = decodeIgnore;

            if (!StreamState.replyOpening(state))
            {
                doNetBegin(traceId, authorization, httpBeginExRW
                    .wrap(codecBuffer, 0, codecBuffer.capacity())
                    .typeId(httpTypeId)
                    .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(status))
                    .build());
                doEncodeResponseEnd(traceId, authorization);
            }
            else
            {
                doNetAbort(traceId, authorization);
            }
        }

        private void doEncodeResponseBearerError(
            long traceId,
            long authorization,
            A2aBearerError error)
        {
            final String wwwAuthenticate = bearerChallenge(null, null, error);

            doNetBegin(traceId, authorization, httpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(STATUS_401))
                .headersItem(h -> h.name(HTTP_HEADER_WWW_AUTHENTICATE).value(wwwAuthenticate))
                .build());
            doEncodeResponseEnd(traceId, authorization);
        }

        private void doEncodeResponseBearer(
            long traceId,
            long authorization,
            A2aBearerResetExFW bearer)
        {
            decoder = decodeIgnore;

            final A2aBearerError error = bearer.error().get();
            final String status = error == A2aBearerError.INSUFFICIENT_SCOPE ? STATUS_403 : STATUS_401;
            final String wwwAuthenticate = bearerChallenge(bearer.realm().asString(), bearer.scopes().asString(), error);

            doNetBegin(traceId, authorization, httpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(status))
                .headersItem(h -> h.name(HTTP_HEADER_WWW_AUTHENTICATE).value(wwwAuthenticate))
                .build());
            doEncodeResponseEnd(traceId, authorization);
        }

        private void doEncodeResponseBegin(
            long traceId,
            long authorization,
            String contentType)
        {
            if (!StreamState.replyOpening(state))
            {
                if (CONTENT_TYPE_EVENT_STREAM.equals(contentType))
                {
                    sseUpgrade = true;
                }

                final HttpBeginExFW.Builder builder = httpBeginExRW
                    .wrap(codecBuffer, 0, codecBuffer.capacity())
                    .typeId(httpTypeId)
                    .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(STATUS_200))
                    .headersItem(h -> h.name(HTTP_HEADER_CONTENT_TYPE).value(contentType));

                if (activatedExtensions != null)
                {
                    builder.headersItem(h -> h.name(HTTP_HEADER_A2A_EXTENSIONS).value(activatedExtensions));
                }

                doNetBegin(traceId, authorization, builder.build());
            }
        }

        private void doEncodeResponseEnd(
            long traceId,
            long authorization)
        {
            state = StreamState.closingReply(state);

            if (encodeSlot == NO_SLOT)
            {
                doNetEnd(traceId, authorization);
            }
        }

        private void doEncodeAuthorizationRequest(
            long traceId,
            long authorization,
            String taskId,
            String url)
        {
            final JsonObject message = Json.createObjectBuilder()
                .add("messageId", taskId)
                .add("role", "ROLE_AGENT")
                .add("parts", Json.createArrayBuilder()
                    .add(Json.createObjectBuilder().add("text", "Authorization required: " + url)))
                .build();

            if (operation.streaming())
            {
                doEncodeResponseBegin(traceId, authorization, CONTENT_TYPE_EVENT_STREAM);
                doEncodeCanonicalEvent(traceId, authorization, Json.createObjectBuilder()
                    .add("task", Json.createObjectBuilder()
                        .add("id", taskId)
                        .add("contextId", taskId)
                        .add("status", Json.createObjectBuilder().add("state", "TASK_STATE_SUBMITTED")))
                    .build());
                doEncodeCanonicalEvent(traceId, authorization, Json.createObjectBuilder()
                    .add("statusUpdate", Json.createObjectBuilder()
                        .add("taskId", taskId)
                        .add("contextId", taskId)
                        .add("status", Json.createObjectBuilder()
                            .add("state", "TASK_STATE_AUTH_REQUIRED")
                            .add("message", message)))
                    .build());
            }
            else
            {
                final JsonObject task = Json.createObjectBuilder()
                    .add("id", taskId)
                    .add("contextId", taskId)
                    .add("status", Json.createObjectBuilder()
                        .add("state", "TASK_STATE_AUTH_REQUIRED")
                        .add("message", message))
                    .build();

                doEncodeResult(traceId, authorization, operation.message()
                    ? Json.createObjectBuilder().add("task", task).build()
                    : task);
            }
        }

        private void doEncodeCanonicalEvent(
            long traceId,
            long authorization,
            JsonObject event)
        {
            final byte[] bytes = event.toString().getBytes(UTF_8);

            doNetEvent(traceId, authorization, INIT | FIN, new UnsafeBufferEx(bytes), 0, bytes.length, true, true);
        }

        private int replyPadding()
        {
            final int recordHeader = operation != null && operation.streaming() ? EVENT_RECORD_HEADER : 0;

            return recordHeader + resultPreamble().length + 1;
        }

        private byte[] resultPreamble()
        {
            return (JSON_RPC_RESULT_PREFIX + idOrNull() + JSON_RPC_RESULT_MIDDLE).getBytes(UTF_8);
        }

        private void doNetBegin(
            long traceId,
            long authorization,
            Flyweight extension)
        {
            if (!StreamState.replyOpening(state))
            {
                state = StreamState.openingReply(state);

                doBegin(net, originId, routedId, replyId,
                    replySeq, replyAck, state, replyMax, traceId, authorization, 0,
                    extension);
            }
        }

        private void doNetData(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            if (encodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx encodeBuffer = encodePool.buffer(encodeSlot);
                encodeBuffer.putBytes(encodeSlotOffset, buffer, offset, limit - offset);
                encodeSlotOffset += limit - offset;
                encodeSlotTraceId = traceId;

                buffer = encodeBuffer;
                offset = 0;
                limit = encodeSlotOffset;
            }

            encodeNet(traceId, authorization, buffer, offset, limit);
        }

        private void doNetBytes(
            long traceId,
            long authorization,
            byte[] bytes)
        {
            doNetData(traceId, authorization, new UnsafeBufferEx(bytes), 0, bytes.length);
        }

        private void doNetEvent(
            long traceId,
            long authorization,
            int flags,
            DirectBufferEx payload,
            int payloadOffset,
            int payloadLength,
            boolean preamble,
            boolean postamble)
        {
            int progress = EVENT_RECORD_HEADER;

            if (preamble)
            {
                final byte[] prefix = resultPreamble();
                eventBuffer.putBytes(progress, prefix);
                progress += prefix.length;
            }

            if (payloadLength > 0)
            {
                eventBuffer.putBytes(progress, payload, payloadOffset, payloadLength);
                progress += payloadLength;
            }

            if (postamble)
            {
                eventBuffer.putByte(progress, (byte) '}');
                progress++;
            }

            eventBuffer.putInt(0, flags);
            eventBuffer.putInt(Integer.BYTES, 0);
            eventBuffer.putInt(2 * Integer.BYTES, progress - EVENT_RECORD_HEADER);

            doNetData(traceId, authorization, eventBuffer, 0, progress);
        }

        private void doEncodeResponseAbort(
            long traceId,
            long authorization)
        {
            doNetAbort(traceId, authorization);
        }

        private void doNetEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                doEnd(net, originId, routedId, replyId,
                    replySeq, replyAck, state, replyMax, traceId, authorization);
            }

            cleanupEncodeSlot();
            onNetClosed();
        }

        private void doNetAbort(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyOpening(state) && !StreamState.replyClosed(state))
            {
                doNetBegin(traceId, authorization, httpBeginExRW
                    .wrap(codecBuffer, 0, codecBuffer.capacity())
                    .typeId(httpTypeId)
                    .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(STATUS_502))
                    .build());
            }

            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                state = StreamState.abortingReply(state);
                doAbort(net, originId, routedId, replyId,
                    replySeq, replyAck, state, replyMax, traceId, authorization);
            }

            cleanupEncodeSlot();
            onNetClosed();
        }

        private void doNetWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding)
        {
            state = StreamState.openInitial(state);

            doWindow(net, originId, routedId, initialId,
                initialSeq, initialAck, state, decodeMax - decodeSlotReserved, traceId, authorization, budgetId, padding,
                FRAMING_CAPABILITIES_MASK);
        }

        private void doNetReset(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                doReset(net, originId, routedId, initialId,
                    initialSeq, initialAck, state, initialMax, traceId, authorization, emptyRO);
            }

            onNetClosed();
        }

        private void onNetClosed()
        {
            deauthorize.run();
            deauthorize = NOOP;
        }

        private void flushNetWindow(
            long traceId,
            long authorization,
            long budgetId)
        {
            final long initialAckMax = Math.max(initialSeq - decodeSlotReserved, initialAck);
            if (initialAckMax > initialAck || !StreamState.initialOpened(state))
            {
                initialAck = initialAckMax;
                assert initialAck <= initialSeq;

                doNetWindow(traceId, authorization, budgetId, 0);
            }
        }

        private void decodeNet(
            long traceId,
            long authorization,
            long budgetId)
        {
            if (decodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx buffer = decodePool.buffer(decodeSlot);
                final int reserved = decodeSlotReserved;
                final int offset = 0;
                final int limit = decodeSlotOffset;

                if (decodableJson != null)
                {
                    final int delta = (int) (decodableJson.getLocation().getStreamOffset() - decodedParserProgress);
                    decodableJson.wrap(buffer, offset + delta, limit);
                }

                decodeNet(traceId, authorization, budgetId, reserved, buffer, offset, limit);
            }

            flushNetWindow(traceId, authorization, budgetId);
        }

        private void decodeNet(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            A2aServerDecoder previous = null;
            int progress = offset;

            try
            {
                while (progress <= limit && previous != decoder)
                {
                    previous = decoder;
                    progress = decoder.decode(this, traceId, authorization, budgetId, reserved, buffer, offset, progress, limit);
                }
            }
            catch (JsonException | IllegalStateException ex)
            {
                onDecodeParseError(traceId, authorization);
                progress = limit;
            }

            decodedParserProgress += progress - offset;

            if (progress < limit)
            {
                if (decodeSlot == NO_SLOT)
                {
                    decodeSlot = decodePool.acquire(initialId);
                }

                if (decodeSlot == NO_SLOT)
                {
                    cleanupNet(traceId, authorization);
                }
                else
                {
                    final MutableDirectBufferEx slot = decodePool.buffer(decodeSlot);
                    slot.putBytes(0, buffer, progress, limit - progress);
                    decodeSlotOffset = limit - progress;
                    decodeSlotReserved = (int) ((long) reserved * (limit - progress) / (limit - offset));
                }
            }
            else
            {
                cleanupDecodeSlot();
            }

            doDecodeEnd(traceId, authorization);
        }

        private void encodeNet(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            final int maxLength = limit - offset;
            final int length;

            if (sseUpgrade)
            {
                length = doDataEvents(net, originId, routedId, replyId, replySeq, replyAck, state, replyMax, replyPad, replyBud,
                    traceId, authorization, (MutableDirectBufferEx) buffer, offset, limit);
                replySeq += eventReserved;
            }
            else
            {
                final int replyWin = replyMax - (int) (replySeq - replyAck);
                length = Math.max(Math.min(replyWin - replyPad, maxLength), 0);

                if (length > 0)
                {
                    final int reserved = length + replyPad;

                    doData(net, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization,
                        COMPLETE, replyBud, reserved, buffer, offset, length);

                    replySeq += reserved;
                }
            }

            assert replySeq <= replyAck + replyMax :
                String.format("%d <= %d + %d", replySeq, replyAck, replyMax);

            final int remaining = maxLength - length;
            if (remaining > 0)
            {
                if (encodeSlot == NO_SLOT)
                {
                    encodeSlot = encodePool.acquire(replyId);
                }

                if (encodeSlot == NO_SLOT)
                {
                    cleanupNet(traceId, authorization);
                }
                else
                {
                    final MutableDirectBufferEx encodeBuffer = encodePool.buffer(encodeSlot);
                    encodeBuffer.putBytes(0, buffer, offset + length, remaining);
                    encodeSlotOffset = remaining;
                }
            }
            else
            {
                cleanupEncodeSlot();

                if (StreamState.replyClosing(state))
                {
                    doNetEnd(traceId, authorization);
                }
            }

            if (stream != null)
            {
                stream.flushAppWindow(traceId, authorization, 0L, replyPadding(), encodeSlotOffset, encodeMax);
            }
        }

        private void cleanupDecodeSlot()
        {
            if (decodeSlot != NO_SLOT)
            {
                decodePool.release(decodeSlot);
                decodeSlot = NO_SLOT;
                decodeSlotOffset = 0;
                decodeSlotReserved = 0;
            }
        }

        private void cleanupEncodeSlot()
        {
            if (encodeSlot != NO_SLOT)
            {
                encodePool.release(encodeSlot);
                encodeSlot = NO_SLOT;
                encodeSlotOffset = 0;
                encodeSlotTraceId = 0;
            }
        }

        private void cleanupNet(
            long traceId,
            long authorization)
        {
            decoder = decodeIgnore;
            cleanupDecodeSlot();
            discardPushIntent();
            doNetReset(traceId, authorization);
            doNetAbort(traceId, authorization);

            if (stream != null)
            {
                stream.doAppAbort(traceId, authorization);
                stream.doAppReset(traceId, authorization);
            }
        }
    }

    private void startRpc(
        A2aServer server,
        long traceId,
        long authorization)
    {
    }

    private void startCard(
        A2aServer server,
        long traceId,
        long authorization)
    {
        final String agent = server.request.agent();

        if (server.onResolve(traceId, authorization, A2aOperation.AGENT_CARD_METHOD))
        {
            server.stream = new A2aStream(server);
            server.stream.doAppBegin(traceId, authorization, a2aBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(a2aTypeId)
                .getAgentCard(b -> ifPresent(agent, b::agent))
                .build());
        }
    }

    private static void ifPresent(
        String value,
        Consumer<String> setter)
    {
        if (value != null)
        {
            setter.accept(value);
        }
    }

    private final class A2aStream
    {
        private final A2aServer server;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final A2aReplyEnd replyEnd;
        private final JsonParserEx parser;

        private A2aReplyDecoder decoder;

        private MessageConsumer app;
        private DirectBufferEx pending;
        private int pendingOffset;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private int initialPad;
        private long initialBud;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private int decodeSlot = NO_SLOT;
        private int decodeSlotOffset;

        private int decodeLimit;
        private int decodedDepth;
        private int eventFrom;

        private String consentId;
        private long consentTimerId = NO_CANCEL_ID;
        private Runnable resume;

        private A2aStream(
            A2aServer server)
        {
            this.server = server;
            this.originId = server.routedId;
            this.routedId = server.resolvedId;
            this.initialId = supplyInitialId.applyAsLong(server.resolvedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);

            JsonParserEx parser = null;

            if (server.operation == null || server.operation == A2aOperation.GET_EXTENDED_AGENT_CARD ||
                server.taskAlias != null)
            {
                parser = createReplyParser();
                this.decoder = decodeReplyTranslated;
                this.replyEnd = endReplyTranslated;
            }
            else if (server.pushRegistration != null)
            {
                this.decoder = decodeReplyIgnore;
                this.replyEnd = endReplyPushRegistered;
            }
            else if (server.pushDeletion != null)
            {
                this.decoder = decodeReplyIgnore;
                this.replyEnd = endReplyPushDeleted;
            }
            else if (server.operation.streaming())
            {
                parser = createReplyParser();
                this.decoder = decodeReplyEventStart;
                this.replyEnd = endReplyEvents;
            }
            else
            {
                this.decoder = decodeReplyJson;
                this.replyEnd = endReplyJson;
            }

            this.parser = parser;
        }

        private JsonParserEx createReplyParser()
        {
            return JsonEx.createParser(Map.of(JsonParserEx.STRING_EVENT_POSITIONS, StringEventPositions.QUOTED));
        }

        private int position()
        {
            return decodeLimit - parser.remaining();
        }

        private void flushEvent(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int to,
            int flags)
        {
            server.doEncodeResponseBegin(traceId, authorization, CONTENT_TYPE_EVENT_STREAM);
            server.doNetEvent(traceId, authorization, flags, buffer, eventFrom, to - eventFrom,
                (flags & INIT) != 0, (flags & FIN) != 0);

            this.eventFrom = to;
        }

        private void decodeReply(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            final int length = limit - offset;
            final boolean carried = decodeSlot != NO_SLOT;

            if (carried && decodeSlotOffset + length > encodeMax)
            {
                cleanupApp(traceId, authorization);
            }
            else
            {
                if (carried)
                {
                    final MutableDirectBufferEx slot = encodePool.buffer(decodeSlot);
                    slot.putBytes(decodeSlotOffset, buffer, offset, length);
                    decodeSlotOffset += length;

                    buffer = slot;
                    offset = 0;
                    limit = decodeSlotOffset;
                }

                decodeLimit = limit;
                eventFrom = offset;

                if (parser != null)
                {
                    parser.wrap(buffer, offset, limit, false);
                }

                int progress = offset;
                int previous;
                A2aReplyDecoder previousDecoder;

                try
                {
                    do
                    {
                        previous = progress;
                        previousDecoder = decoder;
                        progress = decoder.decode(this, traceId, authorization, buffer, progress, limit);
                    }
                    while (progress != previous && progress < limit || decoder != previousDecoder);

                    if ((decoder == decodeReplyEventHead || decoder == decodeReplyEvent) && progress > eventFrom)
                    {
                        flushEvent(traceId, authorization, buffer, progress, decoder == decodeReplyEventHead ? INIT : 0);
                        decoder = decodeReplyEvent;
                    }
                }
                catch (JsonException | IllegalStateException ex)
                {
                    cleanupApp(traceId, authorization);
                }

                if (decoder != decodeReplyIgnore)
                {
                    carryDecode(traceId, authorization, buffer, progress, limit, carried);
                }
            }
        }

        private void carryDecode(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int progress,
            int limit,
            boolean carried)
        {
            final int remaining = limit - progress;

            if (remaining == 0)
            {
                cleanupDecodeSlot();
            }
            else if (decodeSlot == NO_SLOT && (decodeSlot = encodePool.acquire(replyId)) == NO_SLOT)
            {
                cleanupApp(traceId, authorization);
            }
            else
            {
                final MutableDirectBufferEx slot = encodePool.buffer(decodeSlot);

                if (carried)
                {
                    codecBuffer.putBytes(0, slot, progress, remaining);
                    slot.putBytes(0, codecBuffer, 0, remaining);
                }
                else
                {
                    slot.putBytes(0, buffer, progress, remaining);
                }

                decodeSlotOffset = remaining;
            }
        }

        private void doAppBegin(
            long traceId,
            long authorization,
            Flyweight extension)
        {
            state = StreamState.openingInitial(state);

            app = newStream(this::onAppMessage, originId, routedId, initialId,
                initialSeq, initialAck, state, initialMax, traceId, authorization, 0,
                extension);

            if (app == null)
            {
                server.doEncodeResponseStatus(traceId, authorization, STATUS_502);
            }
        }

        private int doAppData(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            final int initialNoAck = (int) (initialSeq - initialAck);
            final int length = Math.min(Math.max(initialMax - initialNoAck - initialPad, 0), limit - offset);

            if (length > 0)
            {
                final int reserved = length + initialPad;

                doData(app, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, COMPLETE, initialBud, reserved, buffer, offset, length);

                initialSeq += reserved;
                assert initialSeq <= initialAck + initialMax;
            }

            return offset + length;
        }

        private void flushPending(
            long traceId,
            long authorization)
        {
            if (pending != null && consentId == null)
            {
                pendingOffset = doAppData(traceId, authorization, pending, pendingOffset, pending.capacity());

                if (pendingOffset == pending.capacity())
                {
                    pending = null;
                    pendingOffset = 0;
                }
            }
        }

        private void doAppEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state) &&
                StreamState.replyClosed(state) &&
                StreamState.initialClosed(server.state) &&
                pending == null)
            {
                state = StreamState.closeInitial(state);
                doEnd(app, originId, routedId, initialId,
                    initialSeq, initialAck, state, initialMax,
                    traceId, authorization);

                cleanupDecodeSlot();
            }
        }

        private void doAppAbort(
            long traceId,
            long authorization)
        {
            releaseConsent();

            if (StreamState.initialOpening(state) &&
                !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                state = StreamState.abortingInitial(state);
                doAbort(app, originId, routedId, initialId,
                    initialSeq, initialAck, state, initialMax,
                    traceId, authorization);

                if (StreamState.replyClosed(state))
                {
                    cleanupDecodeSlot();
                }
            }
        }

        private void doAppWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding)
        {
            state = StreamState.openReply(state);
            doWindow(app, originId, routedId, replyId,
                replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, padding);
        }

        private void doAppReset(
            long traceId,
            long authorization)
        {
            releaseConsent();

            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                cleanupDecodeSlot();
                doReset(app, originId, routedId, replyId,
                    replySeq, replyAck, state, replyMax,
                    traceId, authorization, emptyRO);
            }
        }

        private void flushAppWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding,
            int minReplyNoAck,
            int minReplyMax)
        {
            if (app != null && !StreamState.replyClosed(state))
            {
                final long replyAckMax = Math.max(replySeq - minReplyNoAck - decodeSlotOffset, 0);
                if (replyAckMax > replyAck || minReplyMax > replyMax)
                {
                    replyAck = replyAckMax;
                    assert replyAck <= replySeq;

                    replyMax = Math.max(minReplyMax, replyMax);

                    doAppWindow(traceId, authorization, budgetId, padding);
                }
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
            case ChallengeFW.TYPE_ID:
                final ChallengeFW challenge = challengeRO.wrap(buffer, index, index + length);
                onAppChallenge(challenge);
                break;
            default:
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

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge <= replyAck;

            replySeq = sequence;
            replyAck = acknowledge;

            assert replyAck <= replySeq;

            state = StreamState.openingReply(state);

            final OctetsFW extension = begin.extension();
            final A2aBeginExFW beginEx = extension.sizeof() > 0
                ? a2aBeginExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit())
                : null;

            if (beginEx != null)
            {
                server.activatedExtensions = extensionsOf(beginEx);
            }

            flushAppWindow(traceId, authorization, 0L, server.replyPadding(), 0, encodeMax);
        }

        private void onAppData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final int reserved = data.reserved();
            final OctetsFW payload = data.payload();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge <= replyAck;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            if (replySeq > replyAck + encodeMax)
            {
                cleanupApp(traceId, authorization);
            }
            else if (payload != null && !StreamState.replyClosed(state))
            {
                if (server.inlinePush != null)
                {
                    server.onInlineReply(traceId, data.extension());
                }

                decodeReply(traceId, authorization, payload.buffer(), payload.offset(), payload.limit());

                if (server.taskAlias != null && decodeSlot != NO_SLOT && decodeSlotOffset + server.replyPadding() >= encodeMax)
                {
                    cleanupApp(traceId, authorization);
                }
                else
                {
                    flushAppWindow(traceId, authorization, 0L, server.replyPadding(), server.encodeSlotOffset, encodeMax);
                }
            }
        }

        private void onAppFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final int reserved = flush.reserved();

            replySeq = sequence + reserved;
        }

        private void onAppEnd(
            EndFW end)
        {
            final long traceId = end.traceId();
            final long authorization = end.authorization();

            if (consentId != null)
            {
                state = StreamState.closeReply(state);
                retireConsent();
                doAppAbort(traceId, authorization);

                if (resume != null)
                {
                    resume.run();
                }
            }
            else
            {
                final boolean replying = !StreamState.replyClosed(state);

                state = StreamState.closeReply(state);

                if (replying)
                {
                    replyEnd.end(this, traceId, authorization);
                }

                server.discardPushIntent();
                cleanupDecodeSlot();
                server.doDecodeEnd(traceId, authorization);
                doAppEnd(traceId, authorization);
            }
        }

        private void onAppAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            final boolean replying = !StreamState.replyClosed(state);

            state = StreamState.closeReply(state);

            releaseConsent();
            server.discardPushIntent();
            cleanupDecodeSlot();

            if (replying)
            {
                server.doEncodeResponseAbort(traceId, authorization);
            }
        }

        private void onAppWindow(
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
            assert sequence <= initialSeq;
            assert acknowledge >= initialAck;
            assert maximum + acknowledge >= initialMax + initialAck;

            initialAck = acknowledge;
            initialMax = maximum;
            initialBud = budgetId;
            initialPad = padding;

            state = StreamState.openInitial(state);

            flushPending(traceId, authorization);

            server.decodeNet(traceId, authorization, budgetId);
        }

        private void onAppReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final long authorization = reset.authorization();
            final OctetsFW extension = reset.extension();

            final A2aResetExFW resetEx = extension.sizeof() > 0 ? extension.get(a2aResetExRO::tryWrap) : null;

            final boolean consenting = consentId != null;
            releaseConsent();
            server.discardPushIntent();

            if (StreamState.replyOpening(server.state) && !consenting)
            {
                server.doNetAbort(traceId, authorization);
            }
            else
            {
                server.doEncodeReset(traceId, authorization, resetEx);
            }

            state = StreamState.closeInitial(state);

            if (!StreamState.replyOpening(state))
            {
                state = StreamState.closeReply(state);
                cleanupDecodeSlot();
            }
        }

        private void cleanupDecodeSlot()
        {
            if (decodeSlot != NO_SLOT)
            {
                encodePool.release(decodeSlot);
                decodeSlot = NO_SLOT;
                decodeSlotOffset = 0;
            }
        }

        private void onAppChallenge(
            ChallengeFW challenge)
        {
            final long traceId = challenge.traceId();
            final long authorization = challenge.authorization();
            final OctetsFW extension = challenge.extension();
            final A2aChallengeExFW challengeEx = a2aChallengeExRO.tryWrap(extension.buffer(), extension.offset(),
                extension.limit());

            if (challengeEx != null && challengeEx.kind() == A2aChallengeExFW.KIND_REQUEST &&
                consentId == null && server.binding.consent())
            {
                consentId = challengeEx.request().id().asString();
                consents.put(consentId, this);

                final Duration timeout = server.binding.authorizationTimeout != null
                    ? server.binding.authorizationTimeout
                    : authorizationTimeout;
                consentTimerId = signaler.signalAt(context.clock().millis() + timeout.toMillis(), 0,
                    id -> onConsentTimeout());
                resume = server.operation.streaming() ? server.forward : null;
                server.taskAlias = resume != null ? consentId : null;

                final String url = withAuthorizationRequestId(challengeEx.request().url().asString(), consentId);

                server.syntheticKey = server.authorizationTaskKey(consentId);
                server.syntheticRecord = Json.createObjectBuilder()
                    .add("url", url)
                    .add("state", "held")
                    .add("affinity", affinity)
                    .build();
                server.binding.authorizationStore.put(server.syntheticKey, server.syntheticRecord.toString(),
                    recordTtl(server.binding), ignored -> {});

                server.doEncodeAuthorizationRequest(traceId, authorization, consentId, url);
            }
            else
            {
                server.doEncodeResponseStatus(traceId, authorization, STATUS_401);
                doAppReset(traceId, authorization);
                doAppAbort(traceId, authorization);
            }
        }

        private boolean onConsentCallback(
            long traceId,
            long authorization,
            String callbackUrl)
        {
            final boolean pending = consentId != null && consentTimerId != NO_CANCEL_ID;

            if (pending)
            {
                signaler.cancel(consentTimerId);
                consentTimerId = NO_CANCEL_ID;

                server.syntheticRecord = Json.createObjectBuilder(server.syntheticRecord)
                    .add("state", "authorized")
                    .build();
                server.binding.authorizationStore.put(server.syntheticKey, server.syntheticRecord.toString(),
                    recordTtl(server.binding), ignored -> {});

                final A2aFlushExFW flushEx = a2aFlushExRW.wrap(codecBuffer, 0, codecBuffer.capacity())
                    .typeId(a2aTypeId)
                    .callback(c -> c.url(callbackUrl))
                    .build();

                doFlush(app, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, server.authorization, flushEx);
            }

            return pending;
        }

        private void onConsentTimeout()
        {
            consentTimerId = NO_CANCEL_ID;

            final long traceId = supplyTraceId.getAsLong();
            final long authorization = server.authorization;

            if (resume != null)
            {
                server.doEncodeResponseAbort(traceId, authorization);
            }

            doAppReset(traceId, authorization);
            doAppAbort(traceId, authorization);
        }

        private void releaseConsent()
        {
            if (consentId != null)
            {
                server.dropAuthorizationRecord(consentId);
                retireConsent();
            }
        }

        private void retireConsent()
        {
            consents.remove(consentId, this);

            if (consentTimerId != NO_CANCEL_ID)
            {
                signaler.cancel(consentTimerId);
                consentTimerId = NO_CANCEL_ID;
            }

            consentId = null;
        }

        private void cancelConsent(
            long traceId,
            long authorization)
        {
            if (resume != null)
            {
                server.doEncodeResponseAbort(traceId, server.authorization);
            }

            doAppReset(traceId, server.authorization);
            doAppAbort(traceId, server.authorization);
        }

        private void cleanupApp(
            long traceId,
            long authorization)
        {
            decoder = decodeReplyIgnore;
            cleanupDecodeSlot();
            doAppReset(traceId, authorization);
            doAppAbort(traceId, authorization);

            server.cleanupNet(traceId, authorization);
        }
    }

    private static String extensionsOf(
        A2aBeginExFW beginEx)
    {
        return switch (beginEx.kind())
        {
        case KIND_SEND_MESSAGE -> beginEx.sendMessage().extensions().asString();
        case KIND_SEND_STREAMING_MESSAGE -> beginEx.sendStreamingMessage().extensions().asString();
        case KIND_GET_TASK -> beginEx.getTask().extensions().asString();
        case KIND_LIST_TASKS -> beginEx.listTasks().extensions().asString();
        case KIND_CANCEL_TASK -> beginEx.cancelTask().extensions().asString();
        case KIND_SUBSCRIBE_TO_TASK -> beginEx.subscribeToTask().extensions().asString();
        case KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG -> beginEx.createTaskPushNotificationConfig().extensions().asString();
        case KIND_GET_TASK_PUSH_NOTIFICATION_CONFIG -> beginEx.getTaskPushNotificationConfig().extensions().asString();
        case KIND_LIST_TASK_PUSH_NOTIFICATION_CONFIGS -> beginEx.listTaskPushNotificationConfigs().extensions().asString();
        case KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG -> beginEx.deleteTaskPushNotificationConfig().extensions().asString();
        case KIND_GET_EXTENDED_AGENT_CARD -> beginEx.getExtendedAgentCard().extensions().asString();
        default -> null;
        };
    }

    private int decodeReplyJson(
        A2aStream stream,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final A2aServer server = stream.server;

        if (limit > offset)
        {
            if (!StreamState.replyOpening(server.state))
            {
                server.doEncodeResponseBegin(traceId, authorization, CONTENT_TYPE_JSON);
                server.doNetBytes(traceId, authorization, server.resultPreamble());
            }

            server.doNetData(traceId, authorization, buffer, offset, limit);
        }

        return limit;
    }

    private void endReplyJson(
        A2aStream stream,
        long traceId,
        long authorization)
    {
        final A2aServer server = stream.server;

        if (!StreamState.replyOpening(server.state))
        {
            server.doEncodeResponseBegin(traceId, authorization, CONTENT_TYPE_JSON);
            server.doNetBytes(traceId, authorization, server.resultPreamble());
            server.doNetBytes(traceId, authorization, JSON_NULL.getBytes(UTF_8));
        }

        server.doNetBytes(traceId, authorization, "}".getBytes(UTF_8));

        endReply(server, traceId, authorization);
    }

    private void endReply(
        A2aServer server,
        long traceId,
        long authorization)
    {
        server.doEncodeResponseEnd(traceId, authorization);
    }

    private void endReplyPushRegistered(
        A2aStream stream,
        long traceId,
        long authorization)
    {
        final A2aServer server = stream.server;
        final A2aPushRegistration registration = server.pushRegistration;

        server.pushIntent = null;
        push.index(server.binding, registration, error ->
        {
            if (error == null)
            {
                server.doEncodeResult(traceId, authorization, A2aServerPushFactory.configOf(registration));
            }
            else
            {
                push.discard(server.binding, registration, server.pushReplaced, ignored -> {});
                server.doEncodeResponseError(traceId, authorization, A2aError.INTERNAL_ERROR.code(), null, server.idOrNull());
            }
        });
    }

    private void endReplyPushDeleted(
        A2aStream stream,
        long traceId,
        long authorization)
    {
        final A2aServer server = stream.server;

        push.unregister(server.binding, server.pushDeletion, error ->
        {
            if (error == null)
            {
                server.doEncodeResult(traceId, authorization, JsonValue.NULL);
            }
            else
            {
                server.doEncodeResponseError(traceId, authorization, A2aError.INTERNAL_ERROR.code(), null, server.idOrNull());
            }
        });
    }

    private int decodeReplyEventStart(
        A2aStream stream,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final JsonParserEx parser = stream.parser;

        parser.reset();
        parser.wrap(buffer, offset, limit, false);

        if (parser.hasNextEvent() && parser.nextEvent() == JsonEvent.START_DOCUMENT && parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();

            if (event == JsonEvent.START_OBJECT || event == JsonEvent.START_ARRAY)
            {
                stream.decodedDepth = 1;
                stream.eventFrom = offset;
                stream.decoder = decodeReplyEventHead;
            }
            else
            {
                stream.cleanupApp(traceId, authorization);
            }
        }

        return stream.position();
    }

    private int decodeReplyEventHead(
        A2aStream stream,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return decodeReplyEventMessage(stream, traceId, authorization, buffer);
    }

    private int decodeReplyEvent(
        A2aStream stream,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return decodeReplyEventMessage(stream, traceId, authorization, buffer);
    }

    private int decodeReplyEventMessage(
        A2aStream stream,
        long traceId,
        long authorization,
        DirectBufferEx buffer)
    {
        final JsonParserEx parser = stream.parser;
        final A2aReplyDecoder current = stream.decoder;

        while (stream.decoder == current && parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();

            stream.decodedDepth += nesting(event);

            if (event == JsonEvent.KEY_NAME && parser.deferredBytes())
            {
                parser.consumed(0);
            }
            else if ((event == JsonEvent.VALUE_STRING || event == JsonEvent.VALUE_NUMBER) && parser.deferredBytes())
            {
                parser.consumed(parser.getStringView().length());
            }
            else if (event != JsonEvent.KEY_NAME && stream.decodedDepth == 0)
            {
                stream.flushEvent(traceId, authorization, buffer, stream.position(),
                    current == decodeReplyEventHead ? INIT | FIN : FIN);
                stream.decoder = decodeReplyEventStart;
            }
        }

        return stream.position();
    }

    private void endReplyEvents(
        A2aStream stream,
        long traceId,
        long authorization)
    {
        final A2aServer server = stream.server;

        server.doEncodeResponseBegin(traceId, authorization, CONTENT_TYPE_EVENT_STREAM);

        if (stream.decoder == decodeReplyEventHead || stream.decoder == decodeReplyEvent)
        {
            server.doNetAbort(traceId, authorization);
        }
        else
        {
            server.doEncodeResponseEnd(traceId, authorization);
        }
    }

    private int decodeReplyTranslated(
        A2aStream stream,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final JsonParserEx parser = stream.parser;

        parser.reset();
        parser.wrap(buffer, offset, limit, false);

        int progress = offset;
        int depth = 0;
        boolean started = false;

        while (stream.decoder == decodeReplyTranslated && parser.hasNextEvent() && (!started || depth > 0))
        {
            final JsonEvent event = parser.nextEvent();

            started |= event != JsonEvent.START_DOCUMENT;
            depth += nesting(event);

            if (deferred(parser, event))
            {
                parser.consumed(event == JsonEvent.KEY_NAME ? 0 : parser.getStringView().length());
            }
        }

        if (started && depth == 0 && stream.decoder == decodeReplyTranslated)
        {
            progress = stream.position();
            doEncodeTranslated(stream, traceId, authorization, buffer, offset, progress);
        }

        return progress;
    }

    private static boolean deferred(
        JsonParserEx parser,
        JsonEvent event)
    {
        return (event == JsonEvent.KEY_NAME || event == JsonEvent.VALUE_STRING || event == JsonEvent.VALUE_NUMBER) &&
            parser.deferredBytes();
    }

    private static int nesting(
        JsonEvent event)
    {
        return switch (event)
        {
        case START_OBJECT, START_ARRAY -> 1;
        case END_OBJECT, END_ARRAY -> -1;
        default -> 0;
        };
    }

    private void doEncodeTranslated(
        A2aStream stream,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final A2aServer server = stream.server;
        final A2aOperation operation = server.operation;

        JsonValue canonical = null;

        try
        {
            final DirectBufferInputStreamEx input = new DirectBufferInputStreamEx();
            input.wrap(buffer, offset, limit - offset);
            canonical = Json.createReader(input).readValue();
        }
        catch (JsonException | IllegalStateException ex)
        {
            stream.cleanupApp(traceId, authorization);
        }

        if (canonical != null && server.taskAlias != null && operation != null)
        {
            server.learnRealTaskId(canonical);
            canonical = aliased(canonical, server.taskAlias);
        }

        if (canonical != null)
        {
            final boolean secured = operation == null && server.binding.secured();
            final boolean card = operation == null || operation == A2aOperation.GET_EXTENDED_AGENT_CARD;
            final JsonValue rendered = card
                ? cardOf(canonical.asJsonObject(), server.request.url(), secured)
                : canonical;
            final JsonValue advertised = card
                ? A2aCardCapabilities.derive(rendered.asJsonObject(), server::permits)
                : rendered;
            final byte[] json = advertised.toString().getBytes(UTF_8);

            if (operation == null)
            {
                server.doEncodeResponseBegin(traceId, authorization, CONTENT_TYPE_JSON);
                server.doNetBytes(traceId, authorization, json);
            }
            else if (operation.streaming())
            {
                server.doEncodeResponseBegin(traceId, authorization, CONTENT_TYPE_EVENT_STREAM);
                server.doNetEvent(traceId, authorization, INIT | FIN, new UnsafeBufferEx(json), 0, json.length, true, true);
            }
            else
            {
                server.doEncodeResponseBegin(traceId, authorization, CONTENT_TYPE_JSON);
                server.doNetBytes(traceId, authorization, server.resultPreamble());
                server.doNetBytes(traceId, authorization, json);
                server.doNetBytes(traceId, authorization, "}".getBytes(UTF_8));
            }
        }
    }

    private Duration recordTtl(
        A2aBindingConfig binding)
    {
        return (binding.authorizationTimeout != null ? binding.authorizationTimeout : authorizationTimeout)
            .plus(AUTHORIZATION_GRACE);
    }

    private static String realTaskIdOf(
        JsonObject canonical)
    {
        String real = null;

        if (canonical.get("task") instanceof JsonObject task)
        {
            real = task.getString("id", null);
        }
        else if (canonical.get("statusUpdate") instanceof JsonObject update)
        {
            real = update.getString("taskId", null);
        }
        else if (canonical.get("artifactUpdate") instanceof JsonObject update)
        {
            real = update.getString("taskId", null);
        }
        else if (canonical.get("message") instanceof JsonObject message)
        {
            real = message.getString("taskId", null);
        }
        else if (canonical.containsKey("status"))
        {
            real = canonical.getString("id", null);
        }

        return real;
    }

    private static JsonObject withTaskId(
        JsonObject body,
        String from,
        String to)
    {
        final JsonObjectBuilder builder = Json.createObjectBuilder(body);

        for (String member : new String[] {"id", "taskId"})
        {
            if (from.equals(body.getString(member, null)))
            {
                builder.add(member, to);
            }
        }

        if (body.get("message") instanceof JsonObject message && from.equals(message.getString("taskId", null)))
        {
            builder.add("message", Json.createObjectBuilder(message).add("taskId", to));
        }

        return builder.build();
    }

    private static JsonObject withoutTaskId(
        JsonObject body)
    {
        JsonObject result = body;

        if (body.get("message") instanceof JsonObject message)
        {
            result = Json.createObjectBuilder(body)
                .add("message", Json.createObjectBuilder(message).remove("taskId"))
                .build();
        }

        return result;
    }

    private static boolean inlinePushOf(
        JsonObject params)
    {
        return params != null && params.get("configuration") instanceof JsonObject configuration &&
            configuration.containsKey("taskPushNotificationConfig");
    }

    private static JsonValue aliased(
        JsonValue canonical,
        String alias)
    {
        JsonValue result = canonical;

        if (canonical instanceof JsonObject unwrapped && unwrapped.containsKey("id") && unwrapped.containsKey("status"))
        {
            result = aliasedTask(canonical, alias);
        }
        else if (canonical instanceof JsonObject object)
        {
            final JsonObjectBuilder builder = Json.createObjectBuilder();

            object.forEach((member, value) -> builder.add(member, switch (member)
            {
            case "task" -> aliasedTask(value, alias);
            case "statusUpdate" -> aliasedStatusHolder(aliasedMembers(value, alias, "taskId", "contextId"), alias);
            case "artifactUpdate", "message" -> aliasedMembers(value, alias, "taskId", "contextId");
            default -> value;
            }));

            result = builder.build();
        }

        return result;
    }

    private static JsonValue aliasedTask(
        JsonValue value,
        String alias)
    {
        JsonValue result = aliasedStatusHolder(aliasedMembers(value, alias, "id", "contextId"), alias);

        if (result instanceof JsonObject task && task.get("history") instanceof JsonArray history)
        {
            final JsonArrayBuilder messages = Json.createArrayBuilder();
            history.forEach(message -> messages.add(aliasedMembers(message, alias, "taskId", "contextId")));
            result = Json.createObjectBuilder(task).add("history", messages).build();
        }

        return result;
    }

    private static JsonValue aliasedStatusHolder(
        JsonValue value,
        String alias)
    {
        JsonValue result = value;

        if (value instanceof JsonObject holder && holder.get("status") instanceof JsonObject status &&
            status.containsKey("message"))
        {
            result = Json.createObjectBuilder(holder)
                .add("status", Json.createObjectBuilder(status)
                    .add("message", aliasedMembers(status.get("message"), alias, "taskId", "contextId")))
                .build();
        }

        return result;
    }

    private static JsonValue aliasedMembers(
        JsonValue value,
        String alias,
        String... members)
    {
        JsonValue result = value;

        if (value instanceof JsonObject object)
        {
            final JsonObjectBuilder builder = Json.createObjectBuilder(object);

            for (String member : members)
            {
                if (object.containsKey(member))
                {
                    builder.add(member, alias);
                }
            }

            result = builder.build();
        }

        return result;
    }

    private static int integerOf(
        JsonValue value)
    {
        int integer = -1;

        try
        {
            if (value instanceof JsonNumber number)
            {
                integer = number.intValueExact();
            }
            else if (value instanceof JsonString string)
            {
                integer = Integer.parseInt(string.getString());
            }
        }
        catch (ArithmeticException | NumberFormatException ex)
        {
            integer = -1;
        }

        return integer;
    }

    private static boolean supportedVersion(
        String version)
    {
        final String requested = version != null ? version.trim() : "";

        return requested.equals(A2A_VERSION) || requested.startsWith(A2A_VERSION + ".");
    }

    private static A2aOperation operationOf(
        String method)
    {
        A2aOperation operation = null;

        for (A2aOperation candidate : A2aOperation.values())
        {
            if (candidate.method().equals(method))
            {
                operation = candidate;
                break;
            }
        }

        return operation;
    }

    private static A2aRequestParams requestOf(
        A2aOperation operation,
        JsonObject params)
    {
        final JsonObject members = params != null ? params : JsonValue.EMPTY_JSON_OBJECT;

        final String taskId = switch (operation)
        {
        case GET_TASK, CANCEL_TASK, SUBSCRIBE_TO_TASK -> members.getString("id", null);
        case CREATE_TASK_PUSH_NOTIFICATION_CONFIG,
             LIST_TASK_PUSH_NOTIFICATION_CONFIGS,
             GET_TASK_PUSH_NOTIFICATION_CONFIG,
             DELETE_TASK_PUSH_NOTIFICATION_CONFIG -> members.getString("taskId", null);
        default -> null;
        };

        final boolean valid = switch (operation)
        {
        case GET_TASK,
             CANCEL_TASK,
             SUBSCRIBE_TO_TASK,
             CREATE_TASK_PUSH_NOTIFICATION_CONFIG,
             LIST_TASK_PUSH_NOTIFICATION_CONFIGS -> taskId != null;
        case GET_TASK_PUSH_NOTIFICATION_CONFIG,
             DELETE_TASK_PUSH_NOTIFICATION_CONFIG -> taskId != null && members.getString("id", null) != null;
        default -> true;
        };

        return valid ? new A2aRequestParams(taskId, null) : null;
    }

    private static JsonObject cardOf(
        JsonObject canonical,
        String url,
        boolean secured)
    {
        final JsonObjectBuilder builder = Json.createObjectBuilder();
        canonical.forEach((name, value) ->
        {
            switch (name)
            {
            case "supportedInterfaces":
                builder.add(name, interfacesOf(value, url));
                break;
            case "signatures":
            case "securitySchemes":
            case "securityRequirements":
            case "security":
                break;
            default:
                builder.add(name, value);
                break;
            }
        });

        if (!canonical.containsKey("supportedInterfaces"))
        {
            builder.add("supportedInterfaces", interfacesOf(JsonValue.EMPTY_JSON_ARRAY, url));
        }

        if (secured)
        {
            builder.add("securitySchemes", Json.createObjectBuilder()
                .add(SCHEME_BEARER, Json.createObjectBuilder()
                    .add("httpAuthSecurityScheme", Json.createObjectBuilder()
                        .add("scheme", "Bearer"))));
            builder.add("securityRequirements", Json.createArrayBuilder()
                .add(Json.createObjectBuilder()
                    .add("schemes", Json.createObjectBuilder()
                        .add(SCHEME_BEARER, Json.createObjectBuilder()
                            .add("list", Json.createArrayBuilder())))));
        }

        return builder.build();
    }

    private static JsonArray interfacesOf(
        JsonValue declared,
        String url)
    {
        final JsonArray canonical = declared instanceof JsonArray array ? array : JsonValue.EMPTY_JSON_ARRAY;
        final JsonArrayBuilder builder = Json.createArrayBuilder();

        boolean served = false;
        for (JsonValue item : canonical)
        {
            if (item instanceof JsonObject candidate && BINDING_JSONRPC.equals(candidate.getString("protocolBinding", null)))
            {
                final JsonObjectBuilder rewritten = Json.createObjectBuilder();
                candidate.forEach((name, value) ->
                {
                    if ("url".equals(name))
                    {
                        rewritten.add(name, url);
                    }
                    else
                    {
                        rewritten.add(name, value);
                    }
                });
                builder.add(rewritten);
                served = true;
            }
        }

        if (!served)
        {
            builder.add(Json.createObjectBuilder()
                .add("url", url)
                .add("protocolBinding", BINDING_JSONRPC)
                .add("protocolVersion", A2A_VERSION));
        }

        return builder.build();
    }

    private void endReplyTranslated(
        A2aStream stream,
        long traceId,
        long authorization)
    {
        final A2aServer server = stream.server;
        final A2aOperation operation = server.operation;

        if (stream.decodeSlotOffset > 0)
        {
            server.doNetAbort(traceId, authorization);
        }
        else if (operation == null && !StreamState.replyOpening(server.state))
        {
            server.doEncodeResponseStatus(traceId, authorization, STATUS_502);
        }
        else
        {
            if (!StreamState.replyOpening(server.state))
            {
                if (operation.streaming())
                {
                    server.doEncodeResponseBegin(traceId, authorization, CONTENT_TYPE_EVENT_STREAM);
                }
                else
                {
                    server.doEncodeResponseBegin(traceId, authorization, CONTENT_TYPE_JSON);
                    server.doNetBytes(traceId, authorization, server.resultPreamble());
                    server.doNetBytes(traceId, authorization, JSON_NULL.getBytes(UTF_8));
                    server.doNetBytes(traceId, authorization, "}".getBytes(UTF_8));
                }
            }

            endReply(server, traceId, authorization);
        }
    }

    private int decodeReplyIgnore(
        A2aStream stream,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return limit;
    }

    private final class A2aCallbackHandler
    {
        private final MessageConsumer net;
        private final A2aBindingConfig binding;
        private final String target;
        private final String callbackUrl;

        private A2aCallbackHandler(
            MessageConsumer sender,
            A2aBindingConfig binding,
            String target,
            String callbackUrl)
        {
            this.net = sender;
            this.binding = binding;
            this.target = target;
            this.callbackUrl = callbackUrl;
        }

        private void onNetBegin(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            if (msgTypeId == BeginFW.TYPE_ID)
            {
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                final long traceId = begin.traceId();
                final long authorization = begin.authorization();
                final int state = StreamState.closeInitial(StreamState.openingInitial(0));

                final String query = target.indexOf('?') >= 0 ? target.substring(target.indexOf('?') + 1) : "";
                final String requestId = authorizationRequestIdOf(query);
                final long owner = requestId != null ? ownerOf(requestId) : affinity;
                final A2aStream consent = requestId != null ? consents.get(requestId) : null;

                if (requestId != null && owner != affinity && begin.redirectedId() == 0L)
                {
                    doRedirect(net, begin.originId(), begin.routedId(), begin.streamId(),
                        begin.sequence(), begin.acknowledge(), state, traceId, authorization, owner, begin.extension());
                }
                else
                {
                    final boolean delivered = consent != null &&
                        consent.onConsentCallback(traceId, authorization, callbackUrl +
                            "?" + stripAuthorizationRequestId(query, requestId));

                    final long originId = begin.originId();
                    final long routedId = begin.routedId();
                    final long initialId = begin.streamId();
                    final long replyId = supplyReplyId.applyAsLong(initialId);
                    final long sequence = begin.sequence();
                    final long acknowledge = begin.acknowledge();

                    doWindow(net, originId, routedId, initialId, sequence, acknowledge,
                        StreamState.openInitial(StreamState.openingInitial(0)), decodeMax, traceId, authorization, 0L, 0);
                    doBegin(net, originId, routedId, replyId, 0L, 0L, StreamState.openingReply(0), 0, traceId,
                        authorization, 0L, httpBeginExRW
                            .wrap(codecBuffer, 0, codecBuffer.capacity())
                            .typeId(httpTypeId)
                            .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(delivered ? STATUS_200 : STATUS_410))
                            .build());
                    doEnd(net, originId, routedId, replyId, 0L, 0L, StreamState.closeReply(StreamState.openingReply(0)), 0,
                        traceId, authorization);
                    doReset(net, originId, routedId, initialId, sequence, acknowledge, state, 0, traceId, authorization,
                        emptyRO);
                }
            }
        }

        private long ownerOf(
            String requestId)
        {
            long owner = affinity;

            try
            {
                owner = authorizationRequestIdAffinity.applyAsLong(requestId);
            }
            catch (RuntimeException ex)
            {
                owner = affinity;
            }

            return owner;
        }
    }

    private static String authorizationRequestIdOf(
        String query)
    {
        String requestId = null;

        for (String parameter : query.split("&"))
        {
            if (parameter.startsWith("state="))
            {
                final String state = URLDecoder.decode(parameter.substring("state=".length()), UTF_8);
                final int separator = state.indexOf('.');
                requestId = separator > 0 ? state.substring(0, separator) : null;
            }
        }

        return requestId;
    }

    private static String stripAuthorizationRequestId(
        String query,
        String requestId)
    {
        final StringBuilder stripped = new StringBuilder();

        for (String parameter : query.split("&"))
        {
            if (stripped.length() > 0)
            {
                stripped.append('&');
            }

            if (parameter.startsWith("state="))
            {
                final String state = URLDecoder.decode(parameter.substring("state=".length()), UTF_8);
                stripped.append("state=").append(URLEncoder.encode(state.substring(requestId.length() + 1), UTF_8));
            }
            else
            {
                stripped.append(parameter);
            }
        }

        return stripped.toString();
    }

    private static String withAuthorizationRequestId(
        String url,
        String requestId)
    {
        final int query = url.indexOf('?');
        final String path = query >= 0 ? url.substring(0, query) : url;
        final StringBuilder rewritten = new StringBuilder(path).append('?');
        boolean found = false;

        for (String parameter : (query >= 0 ? url.substring(query + 1) : "").split("&"))
        {
            if (!parameter.isEmpty())
            {
                if (parameter.startsWith("state="))
                {
                    rewritten.append("state=").append(requestId).append('.')
                        .append(parameter.substring("state=".length())).append('&');
                    found = true;
                }
                else
                {
                    rewritten.append(parameter).append('&');
                }
            }
        }

        if (!found)
        {
            rewritten.append("state=").append(requestId).append('.');
        }
        else
        {
            rewritten.setLength(rewritten.length() - 1);
        }

        return rewritten.toString();
    }

    private final class A2aRejectHandler
    {
        private final MessageConsumer net;
        private final String status;

        private A2aRejectHandler(
            MessageConsumer sender,
            String status)
        {
            this.net = sender;
            this.status = status;
        }

        private void onNetBegin(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            if (msgTypeId == BeginFW.TYPE_ID)
            {
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                final int state = StreamState.closeInitial(StreamState.openingInitial(0));
                doReset(net, begin.originId(), begin.routedId(), begin.streamId(),
                    begin.sequence(), begin.acknowledge(), state, 0,
                    begin.traceId(), begin.authorization(), httpResetExRW
                        .wrap(codecBuffer, 0, codecBuffer.capacity())
                        .typeId(httpTypeId)
                        .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(status))
                        .build());
            }
        }
    }

    private final class A2aBearerRejectHandler
    {
        private final MessageConsumer net;
        private final A2aBearerError error;

        private long originId;
        private long routedId;
        private long initialId;

        private int state;

        private long initialSeq;
        private long initialAck;

        private A2aBearerRejectHandler(
            MessageConsumer sender,
            A2aBearerError error)
        {
            this.net = sender;
            this.error = error;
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
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                state = StreamState.closeInitial(state);
                initialSeq = end.sequence();
                initialAck = initialSeq;
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                state = StreamState.closeInitial(state);
                initialSeq = abort.sequence();
                initialAck = initialSeq;
                break;
            default:
                break;
            }
        }

        private void onNetBegin(
            BeginFW begin)
        {
            final long replyId = supplyReplyId.applyAsLong(begin.streamId());
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();

            this.originId = begin.originId();
            this.routedId = begin.routedId();
            this.initialId = begin.streamId();
            this.initialSeq = begin.sequence();
            this.initialAck = begin.acknowledge();

            state = StreamState.openInitial(StreamState.openingInitial(state));
            doWindow(net, originId, routedId, initialId, initialSeq, initialAck, state, decodeMax,
                traceId, authorization, 0L, 0);

            final String status = error == A2aBearerError.INSUFFICIENT_SCOPE ? STATUS_403 : STATUS_401;
            final String wwwAuthenticate = bearerChallenge(error != null ? null : BEARER_REALM, null, error);

            state = StreamState.openingReply(state);
            doBegin(net, originId, routedId, replyId, 0L, 0L, state, 0, traceId, authorization, 0L, httpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(status))
                .headersItem(h -> h.name(HTTP_HEADER_WWW_AUTHENTICATE).value(wwwAuthenticate))
                .build());

            state = StreamState.closeReply(state);
            doEnd(net, originId, routedId, replyId, 0L, 0L, state, 0, traceId, authorization);
        }

        private void onNetData(
            DataFW data)
        {
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final long budgetId = data.budgetId();

            initialSeq = data.sequence() + data.reserved();

            if (initialSeq > initialAck + decodeMax)
            {
                state = StreamState.closeInitial(state);
                doReset(net, originId, routedId, initialId, initialSeq, initialAck, state, decodeMax,
                    traceId, authorization, emptyRO);
            }
            else
            {
                initialAck = initialSeq;
                doWindow(net, originId, routedId, initialId, initialSeq, initialAck, state, decodeMax,
                    traceId, authorization, budgetId, 0);
            }
        }
    }

    private static String bearerChallenge(
        String realm,
        String scopes,
        A2aBearerError error)
    {
        final StringBuilder challenge = new StringBuilder("Bearer");
        String separator = " ";
        if (realm != null)
        {
            challenge.append(separator).append("realm=\"").append(realm).append('"');
            separator = ", ";
        }
        if (scopes != null)
        {
            challenge.append(separator).append("scope=\"").append(scopes).append('"');
            separator = ", ";
        }
        if (error != null)
        {
            challenge.append(separator).append("error=\"").append(error.name().toLowerCase()).append('"');
        }
        return challenge.toString();
    }

    private static String quote(
        String value)
    {
        final StringBuilder quoted = new StringBuilder("\"");
        for (int index = 0; index < value.length(); index++)
        {
            final char ch = value.charAt(index);
            switch (ch)
            {
            case '"':
                quoted.append("\\\"");
                break;
            case '\\':
                quoted.append("\\\\");
                break;
            case '\n':
                quoted.append("\\n");
                break;
            case '\r':
                quoted.append("\\r");
                break;
            case '\t':
                quoted.append("\\t");
                break;
            default:
                if (ch < 0x20)
                {
                    quoted.append(String.format("\\u%04x", (int) ch));
                }
                else
                {
                    quoted.append(ch);
                }
                break;
            }
        }
        return quoted.append('"').toString();
    }

    private int doDataEvents(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        int padding,
        long budgetId,
        long traceId,
        long authorization,
        MutableDirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;
        long replySeq = sequence;
        boolean blocked = false;

        while (!blocked && progress < limit)
        {
            final int flags = buffer.getInt(progress);
            final int extensionLength = buffer.getInt(progress + Integer.BYTES);
            final int payloadLength = buffer.getInt(progress + 2 * Integer.BYTES);
            final int extensionAt = progress + EVENT_RECORD_HEADER;
            final int payloadAt = extensionAt + extensionLength;

            final int window = maximum - (int) (replySeq - acknowledge) - padding;
            final int length = Math.min(Math.max(window, 0), payloadLength);

            if (window >= 0 && (length > 0 || payloadLength == 0))
            {
                final boolean whole = length == payloadLength;
                final int reserved = length + padding;

                doData(receiver, originId, routedId, streamId, replySeq, acknowledge, state, maximum,
                    traceId, authorization, whole ? flags : flags & ~FIN, budgetId, reserved,
                    length > 0 ? buffer : null, payloadAt, length);
                replySeq += reserved;

                if (whole)
                {
                    progress = payloadAt + payloadLength;
                }
                else
                {
                    final int remainderAt = payloadAt + length - EVENT_RECORD_HEADER;
                    buffer.putInt(remainderAt, flags & ~INIT);
                    buffer.putInt(remainderAt + Integer.BYTES, 0);
                    buffer.putInt(remainderAt + 2 * Integer.BYTES, payloadLength - length);
                    progress = remainderAt;
                    blocked = true;
                }
            }
            else
            {
                blocked = true;
            }
        }

        eventReserved = (int) (replySeq - sequence);

        return progress - offset;
    }

    MessageConsumer newStream(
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

        if (receiver != null)
        {
            receiver.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());
        }

        return receiver;
    }

    void doBegin(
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

    void doData(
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
        DirectBufferEx payload,
        int offset,
        int length)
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

        if (payload != null)
        {
            builder.payload(payload, offset, length);
        }
        else
        {
            builder.payload((OctetsFW) null);
        }

        final DataFW data = builder.build();

        receiver.accept(data.typeId(), data.buffer(), data.offset(), data.sizeof());
    }

    void doEnd(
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

    void doAbort(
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

    void doReset(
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

    void doWindow(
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
        doWindow(receiver, originId, routedId, streamId, sequence, acknowledge, state, maximum,
            traceId, authorization, budgetId, padding, 0);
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

        receiver.accept(window.typeId(), window.buffer(), window.offset(), window.sizeof());
    }

    private void doRedirect(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        long traceId,
        long authorization,
        long affinity,
        Flyweight extension)
    {
        final RedirectFW redirect = redirectRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(originId)
            .routedId(routedId)
            .streamId(streamId)
            .sequence(sequence)
            .acknowledge(acknowledge)
            .state(state)
            .maximum(0)
            .traceId(traceId)
            .authorization(authorization)
            .affinity(affinity)
            .extension(extension.buffer(), extension.offset(), extension.sizeof())
            .build();

        receiver.accept(redirect.typeId(), redirect.buffer(), redirect.offset(), redirect.sizeof());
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
            .budgetId(0L)
            .reserved(0)
            .extension(extension.buffer(), extension.offset(), extension.sizeof())
            .build();

        receiver.accept(flush.typeId(), flush.buffer(), flush.offset(), flush.sizeof());
    }
}
