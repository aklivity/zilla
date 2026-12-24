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
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_GET_AGENT_CARD;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_GET_EXTENDED_AGENT_CARD;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_GET_TASK;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_GET_TASK_PUSH_NOTIFICATION_CONFIG;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_LIST_PUSH_NOTIFICATIONS;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_LIST_TASKS;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_LIST_TASK_PUSH_NOTIFICATION_CONFIGS;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_PUSH_NOTIFICATION;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_SEND_MESSAGE;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_SEND_STREAMING_MESSAGE;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_SUBSCRIBE_TO_TASK;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.concurrent.Signaler.NO_CANCEL_ID;
import static io.aklivity.zilla.runtime.engine.util.Flags.COMPLETE;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.INIT;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasFin;

import java.io.ByteArrayInputStream;
import java.io.Closeable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.LongConsumer;
import java.util.function.LongFunction;
import java.util.function.LongUnaryOperator;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.json.Json;
import jakarta.json.JsonArray;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonException;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;
import jakarta.json.stream.JsonParser;

import org.agrona.LangUtil;
import org.agrona.collections.Long2ObjectHashMap;

import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.binding.a2a.internal.A2aConfiguration;
import io.aklivity.zilla.runtime.binding.a2a.internal.A2aOperation;
import io.aklivity.zilla.runtime.binding.a2a.internal.A2aRequestEncoder;
import io.aklivity.zilla.runtime.binding.a2a.internal.A2aRequestParams;
import io.aklivity.zilla.runtime.binding.a2a.internal.A2aResultInspector;
import io.aklivity.zilla.runtime.binding.a2a.internal.card.A2aAgentCard;
import io.aklivity.zilla.runtime.binding.a2a.internal.card.A2aAgentCardParser;
import io.aklivity.zilla.runtime.binding.a2a.internal.card.A2aAgentInterface;
import io.aklivity.zilla.runtime.binding.a2a.internal.card.A2aCardConsumer;
import io.aklivity.zilla.runtime.binding.a2a.internal.card.A2aCardRoles;
import io.aklivity.zilla.runtime.binding.a2a.internal.config.A2aClientBindingConfig;
import io.aklivity.zilla.runtime.binding.a2a.internal.config.A2aClientRouteConfig;
import io.aklivity.zilla.runtime.binding.a2a.internal.push.A2aPushProtectionFactory;
import io.aklivity.zilla.runtime.binding.a2a.internal.push.A2aPushScopedId;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.A2aTaskState;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.HttpHeaderFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBearerError;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aChallengeExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aDataExFW;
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
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.HttpDataExFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.RedirectFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.binding.a2a.push.A2aPushProtectionHandler;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.common.json.JsonEx;
import io.aklivity.zilla.runtime.common.json.JsonParserEx;
import io.aklivity.zilla.runtime.engine.EngineConfiguration;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler.LongCompletionCallback;
import io.aklivity.zilla.runtime.engine.store.StoreHandler;

public final class A2aClientFactory implements A2aStreamFactory
{
    private static final String HTTP_TYPE_NAME = "http";
    private static final String A2A_TYPE_NAME = "a2a";

    private static final String HTTP_HEADER_METHOD = ":method";
    private static final String HTTP_HEADER_SCHEME = ":scheme";
    private static final String HTTP_HEADER_AUTHORITY = ":authority";
    private static final String HTTP_HEADER_PATH = ":path";
    private static final String HTTP_HEADER_STATUS = ":status";
    private static final String HTTP_HEADER_CONTENT_TYPE = "content-type";
    private static final String HTTP_HEADER_CONTENT_LENGTH = "content-length";
    private static final String HTTP_HEADER_ACCEPT = "accept";
    private static final String HTTP_HEADER_AUTHORIZATION = "authorization";
    private static final String HTTP_HEADER_WWW_AUTHENTICATE = "www-authenticate";
    private static final String HTTP_HEADER_A2A_VERSION = "a2a-version";
    private static final String HTTP_HEADER_A2A_EXTENSIONS = "a2a-extensions";
    private static final String HTTP_HEADER_NOTIFICATION_TOKEN = "x-a2a-notification-token";
    private static final String HTTP_METHOD_GET = "GET";
    private static final String HTTP_METHOD_POST = "POST";
    private static final String CONTENT_TYPE_JSON = "application/json";
    private static final String CONTENT_TYPE_EVENT_STREAM = "text/event-stream";
    private static final byte[] NO_RESUME = new byte[0];
    private static final long PUSH_REATTACH_BACKOFF_MILLIS = 50L;
    private static final int PUSH_REATTACH_BACKOFF_SHIFT_MAX = 16;
    private static final String STATUS_OK = "200";
    private static final String STATUS_ACCEPTED = "202";
    private static final String STATUS_NOT_FOUND = "404";
    private static final String CLIENT_NODE_KEY_PREFIX = "a2a/push/cli/node/";
    private static final String CLIENT_MEMBERS_KEY_PREFIX = "a2a/push/cli/members/";
    private static final String KEY_SEPARATOR = "/";
    private static final String STATUS_GONE = "410";
    private static final String STATUS_PAYLOAD_TOO_LARGE = "413";
    private static final String STATUS_SERVICE_UNAVAILABLE = "503";
    private static final String STATUS_UNAUTHORIZED = "401";
    private static final String INLINE_PUSH_CONFIG_NAME = "taskPushNotificationConfig";
    private static final String PUSH_GONE_TERMINAL = "terminal";
    private static final String STATUS_FORBIDDEN = "403";
    private static final String STATUS_SUCCESSFUL_PREFIX = "2";
    private static final String CARD_PATH_WELL_KNOWN = "/.well-known/agent-card.json";
    private static final String BEARER_REALM = "a2a";
    private static final String JSON_RPC_VERSION = "2.0";
    private static final String JSON_RPC_END = "}";
    private static final String VERSION_CANONICAL = "1.0";
    private static final String JSON_NULL = "null";
    private static final String MEMBER_MESSAGE = "message";
    private static final String MEMBER_MESSAGE_ID = "messageId";
    private static final String MEMBER_TASK_ID = "taskId";
    private static final String MEMBER_CONTEXT_ID = "contextId";

    private static final int ERROR_CODE_NOT_FOUND = 404;
    private static final int ERROR_CODE_TASK_NOT_FOUND = -32001;
    private static final int ERROR_CODE_BAD_GATEWAY = 502;
    private static final int ERROR_CODE_PAYLOAD_TOO_LARGE = 413;
    private static final int ERROR_CODE_INVALID_PARAMS = -32602;
    private static final int ERROR_CODE_PUSH_NOT_SUPPORTED = -32003;
    private static final int ERROR_CODE_UNSUPPORTED_OPERATION = -32004;
    private static final int ERROR_CODE_VERSION_NOT_SUPPORTED = -32009;
    private static final String ERROR_MESSAGE_AGENT_NOT_FOUND = "Agent not found";
    private static final String ERROR_MESSAGE_TASK_NOT_FOUND = "Task not found";
    private static final String ERROR_MESSAGE_BAD_GATEWAY = "Bad Gateway";
    private static final String ERROR_MESSAGE_PAYLOAD_TOO_LARGE = "Payload Too Large";
    private static final String ERROR_MESSAGE_INVALID_PARAMS = "Invalid params";
    private static final String ERROR_MESSAGE_PUSH_NOT_SUPPORTED = "Push notification is not supported";
    private static final String ERROR_MESSAGE_UNSUPPORTED_OPERATION = "This operation is not supported";
    private static final String ERROR_MESSAGE_VERSION_NOT_SUPPORTED = "Version not supported";

    private static final Pattern BEARER_CHALLENGE_PATTERN = Pattern.compile(
        "^\\s*Bearer\\b" +
        "(?=.*?\\brealm\\s*=\\s*\"(?<realm>[^\"]*)\")?" +
        "(?=.*?\\bscope\\s*=\\s*\"(?<scope>[^\"]*)\")?" +
        "(?=.*?\\berror\\s*=\\s*\"(?<error>invalid_request|invalid_token|insufficient_scope)\")?" +
        ".*$",
        Pattern.CASE_INSENSITIVE);

    private static final OctetsFW EMPTY_OCTETS = new OctetsFW().wrap(new UnsafeBufferEx(new byte[0]), 0, 0);
    private static final int FRAMING_CAPABILITIES_MASK = 1 << Capability.FRAMING.ordinal();

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final FlushFW flushRO = new FlushFW();
    private final WindowFW windowRO = new WindowFW();
    private final ResetFW resetRO = new ResetFW();
    private final HttpBeginExFW httpBeginExRO = new HttpBeginExFW();
    private final HttpDataExFW httpDataExRO = new HttpDataExFW();
    private final A2aBeginExFW a2aBeginExRO = new A2aBeginExFW();
    private final A2aFlushExFW a2aFlushExRO = new A2aFlushExFW();

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final RedirectFW.Builder redirectRW = new RedirectFW.Builder();
    private final HttpBeginExFW.Builder httpBeginExRW = new HttpBeginExFW.Builder();
    private final A2aBeginExFW.Builder a2aBeginExRW = new A2aBeginExFW.Builder();
    private final A2aDataExFW.Builder a2aDataExRW = new A2aDataExFW.Builder();
    private final A2aResetExFW.Builder a2aResetExRW = new A2aResetExFW.Builder();
    private final A2aChallengeExFW.Builder a2aChallengeExRW = new A2aChallengeExFW.Builder();
    private final ChallengeFW.Builder challengeRW = new ChallengeFW.Builder();

    private final Matcher bearerChallengeMatcher = BEARER_CHALLENGE_PATTERN.matcher("");

    private final A2aConfiguration config;
    private final EngineContext context;
    private final A2aPushFeeds feeds;
    private final String instanceId;
    private final Duration rebalanceInterval;
    private final DirectBufferEx emptyBuffer = new UnsafeBufferEx(new byte[0]);
    private final A2aPushProtectionFactory protection;
    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx extBuffer;
    private final MutableDirectBufferEx codecBuffer;
    private final MutableDirectBufferEx translateBuffer;
    private final BufferPool decodePool;
    private final BufferPool encodePool;
    private final BindingHandler streamFactory;
    private final LongUnaryOperator supplyInitialId;
    private final LongUnaryOperator supplyReplyId;
    private final Signaler signaler;
    private final long affinity;
    private final Supplier<String> supplyPushId;
    private final LongFunction<String> supplyAuthorizationRequestId;
    private final Duration pushLeaseTtl;
    private final Duration pushGoneTtl;
    private final Duration pushReconnect;
    private final int httpTypeId;
    private final int a2aTypeId;
    private final int decodeMax;
    private final int encodeMax;

    private final Long2ObjectHashMap<A2aClientBindingConfig> bindings = new Long2ObjectHashMap<>();
    private final Map<String, A2aCarrier> carriers = new HashMap<>();
    private final Set<A2aCarrier> pendingOffers = new LinkedHashSet<>();
    private final List<A2aOfferFeed> offerFeeds = new ArrayList<>();
    private final Long2ObjectHashMap<Closeable> pushExpirers = new Long2ObjectHashMap<>();
    private final A2aRequestEncoder requestEncoder = new A2aRequestEncoder();
    private final A2aAgentCardParser cardParser = new A2aAgentCardParser();
    private final A2aResultInspector resultInspector = new A2aResultInspector();
    private final JsonParserEx errorParser = JsonEx.createParser(Map.of());

    public A2aClientFactory(
        A2aConfiguration config,
        EngineContext context,
        A2aPushFeeds feeds)
    {
        this.config = config;
        this.feeds = feeds;
        this.context = context;
        this.protection = new A2aPushProtectionFactory(config, context);
        this.writeBuffer = context.writeBuffer();
        this.extBuffer = new UnsafeBufferEx(new byte[context.writeBuffer().capacity()]);
        this.codecBuffer = new UnsafeBufferEx(new byte[context.writeBuffer().capacity()]);
        this.decodePool = context.bufferPool();
        this.encodePool = context.bufferPool().duplicate();
        this.translateBuffer = new UnsafeBufferEx(new byte[decodePool.slotCapacity()]);
        this.streamFactory = context.streamFactory();
        this.supplyInitialId = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.signaler = context.signaler();
        this.affinity = context.affinity();
        this.supplyPushId = config.pushIdSupplier();
        this.supplyAuthorizationRequestId = config.authorizationRequestIdSupplier();
        this.pushLeaseTtl = config.pushLeaseTtl();
        this.pushGoneTtl = config.pushGoneTtl();
        this.pushReconnect = config.pushReconnect();
        this.instanceId = new EngineConfiguration(config).nodeInstanceId();
        this.rebalanceInterval = config.pushRebalanceInterval();
        this.httpTypeId = context.supplyTypeId(HTTP_TYPE_NAME);
        this.a2aTypeId = context.supplyTypeId(A2A_TYPE_NAME);
        this.decodeMax = decodePool.slotCapacity();
        this.encodeMax = decodePool.slotCapacity();
    }

    @FunctionalInterface
    private interface HttpResponseDecoder
    {
        int decode(
            HttpStream http,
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
    private interface RequestSink
    {
        void accept(
            long traceId,
            long authorization);
    }

    @FunctionalInterface
    private interface PushRegistration
    {
        default void onResult(
            String result)
        {
        }

        void onSettled(
            long traceId,
            long authorization,
            ErrorDetail failure);
    }

    private record ErrorDetail(
        int code,
        String message,
        int status,
        String challenge)
    {
        ErrorDetail(
            int code,
            String message)
        {
            this(code, message, 0, null);
        }
    }

    private final HttpResponseDecoder decodeEvent = this::decodeEvent;
    private final HttpResponseDecoder decodeJsonRpc = this::decodeJsonRpc;
    private final HttpResponseDecoder decodeJsonRpcStart = this::decodeJsonRpcStart;
    private final HttpResponseDecoder decodeJsonRpcNext = this::decodeJsonRpcNext;
    private final HttpResponseDecoder decodeJsonRpcEnd = this::decodeJsonRpcEnd;
    private final HttpResponseDecoder decodeJsonRpcSkipValue = this::decodeJsonRpcSkipValue;
    private final HttpResponseDecoder decodeJsonRpcResultStart = this::decodeJsonRpcResultStart;
    private final HttpResponseDecoder decodeJsonRpcResultStream = this::decodeJsonRpcResultStream;
    private final HttpResponseDecoder decodeJsonRpcResultBuffer = this::decodeJsonRpcResultBuffer;
    private final HttpResponseDecoder decodeJsonRpcErrorStart = this::decodeJsonRpcErrorStart;
    private final HttpResponseDecoder decodeJsonRpcErrorEnd = this::decodeJsonRpcErrorEnd;
    private final HttpResponseDecoder decodeJsonRpcSkipObject = this::decodeJsonRpcSkipObject;
    private final HttpResponseDecoder decodeHold = this::decodeHold;
    private final HttpResponseDecoder decodeIgnore = this::decodeIgnore;

    private int decodeEvent(
        HttpStream http,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        if (progress < limit)
        {
            http.decoder = decodeJsonRpc;
        }

        return progress;
    }

    private int decodeJsonRpc(
        HttpStream http,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        http.decodableJson = JsonEx.createParser(Map.of());
        http.decodableJson.wrap(buffer, progress, limit);
        http.decoder = decodeJsonRpcStart;
        http.decodedParserProgress = offset - progress;

        return offset + (int) (http.decodableJson.getLocation().getStreamOffset() - http.decodedParserProgress);
    }

    private int decodeJsonRpcStart(
        HttpStream http,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = http.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            if (event != JsonParser.Event.START_OBJECT)
            {
                http.onDecodeParseError(traceId, authorization);
                http.decoder = decodeIgnore;
                break decode;
            }

            http.decoder = decodeJsonRpcNext;
            progress = offset + (int) (parser.getLocation().getStreamOffset() - http.decodedParserProgress);
        }

        return progress;
    }

    private int decodeJsonRpcNext(
        HttpStream http,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = http.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            switch (event)
            {
            case KEY_NAME:
                switch (parser.getString())
                {
                case "result":
                    http.decoder = decodeJsonRpcResultStart;
                    break;
                case "error":
                    http.decoder = decodeJsonRpcErrorStart;
                    break;
                default:
                    http.decoder = decodeJsonRpcSkipValue;
                    break;
                }
                break;
            case END_OBJECT:
                http.decoder = decodeJsonRpcEnd;
                break;
            default:
                http.onDecodeParseError(traceId, authorization);
                http.decoder = decodeIgnore;
                break decode;
            }

            progress = offset + (int) (parser.getLocation().getStreamOffset() - http.decodedParserProgress);
        }

        return progress;
    }

    private int decodeJsonRpcSkipValue(
        HttpStream http,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = http.decodableJson;

        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            if (event == JsonParser.Event.START_OBJECT || event == JsonParser.Event.START_ARRAY)
            {
                http.decodedSkipDepth = 1;
                http.decodedSkipThen = decodeJsonRpcNext;
                http.decoder = decodeJsonRpcSkipObject;
            }
            else if (!parser.deferredBytes())
            {
                http.decoder = decodeJsonRpcNext;
            }

            progress = offset + (int) (parser.getLocation().getStreamOffset() - http.decodedParserProgress);
        }

        return progress;
    }

    private int decodeJsonRpcResultStart(
        HttpStream http,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = http.decodableJson;

        parser.mark();

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            switch (event)
            {
            case START_OBJECT:
            case START_ARRAY:
                HttpResponseDecoder then = decodeJsonRpcResultBuffer;
                boolean lookahead = false;

                if (event == JsonParser.Event.START_OBJECT && http.peeksMessage())
                {
                    lookahead = !parser.hasNext();
                    if (!lookahead && parser.next() == JsonParser.Event.KEY_NAME &&
                        MEMBER_MESSAGE.equals(parser.getString()))
                    {
                        then = decodeJsonRpcResultStream;
                        lookaheadMessage(http, parser);
                    }
                }

                parser.rewind();

                if (!lookahead)
                {
                    parser.next();
                    http.decodedResultProgress = (int) parser.getLocation().getStreamOffset() - 1;
                    http.decodedSkipDepth = 1;
                    http.decoder = then;
                    progress = offset + http.decodedResultProgress - http.decodedParserProgress;
                }
                break;
            case VALUE_NULL:
                http.decodedResultProgress = (int) parser.getLocation().getStreamOffset() - "null".length();
                http.decodedSkipDepth = 0;
                http.decoder = decodeJsonRpcResultBuffer;
                progress = offset + http.decodedResultProgress - http.decodedParserProgress;
                break;
            default:
                http.onDecodeParseError(traceId, authorization);
                http.decoder = decodeIgnore;
                break decode;
            }
        }

        return progress;
    }

    private void lookaheadMessage(
        HttpStream http,
        JsonParserEx parser)
    {
        http.decodedMessageId = null;
        http.decodedMessageTaskId = null;
        http.decodedMessageContextId = null;

        if (parser.hasNext() && parser.next() == JsonParser.Event.START_OBJECT)
        {
            int depth = 1;
            String member = null;

            while (depth > 0 && parser.hasNext())
            {
                final JsonParser.Event event = parser.next();

                switch (event)
                {
                case START_OBJECT:
                case START_ARRAY:
                    depth++;
                    break;
                case END_OBJECT:
                case END_ARRAY:
                    depth--;
                    break;
                case KEY_NAME:
                    member = depth == 1 ? parser.getString() : null;
                    break;
                case VALUE_STRING:
                    if (member != null && depth == 1 && !parser.deferredBytes())
                    {
                        lookaheadMember(http, member, parser.getString());
                    }
                    member = null;
                    break;
                default:
                    member = null;
                    break;
                }
            }
        }
    }

    private static void lookaheadMember(
        HttpStream http,
        String member,
        String value)
    {
        switch (member)
        {
        case MEMBER_MESSAGE_ID:
            http.decodedMessageId = value;
            break;
        case MEMBER_TASK_ID:
            http.decodedMessageTaskId = value;
            break;
        case MEMBER_CONTEXT_ID:
            http.decodedMessageContextId = value;
            break;
        default:
            break;
        }
    }

    private int decodeJsonRpcResultStream(
        HttpStream http,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeJsonRpcResult(http, traceId, authorization, buffer, offset);
    }

    private int decodeJsonRpcResultBuffer(
        HttpStream http,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeJsonRpcResult(http, traceId, authorization, buffer, offset);
    }

    private int decodeJsonRpcResult(
        HttpStream http,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset)
    {
        final JsonParserEx parser = http.decodableJson;

        while (http.decodedSkipDepth > 0 && parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            if (event == JsonParser.Event.START_OBJECT || event == JsonParser.Event.START_ARRAY)
            {
                http.decodedSkipDepth++;
            }
            else if (event == JsonParser.Event.END_OBJECT || event == JsonParser.Event.END_ARRAY)
            {
                http.decodedSkipDepth--;
            }
        }

        final int decodedResultLimit = (int) parser.getLocation().getStreamOffset();
        if (decodedResultLimit > http.decodedResultProgress)
        {
            final int decodedOffset = offset + http.decodedResultProgress - http.decodedParserProgress;
            final int decodedLimit = offset + decodedResultLimit - http.decodedParserProgress;
            final boolean endOfInput = http.decodedSkipDepth == 0;
            final int decodedProgress =
                http.onDecodeResponseResult(traceId, authorization, buffer, decodedOffset, decodedLimit, endOfInput);

            http.decodedResultProgress = decodedProgress - offset + http.decodedParserProgress;
        }

        if (http.decodedSkipDepth == 0 && http.decodedResultProgress == decodedResultLimit)
        {
            http.decoder = decodeJsonRpcNext;
        }

        return offset + http.decodedResultProgress - http.decodedParserProgress;
    }

    private int decodeJsonRpcErrorStart(
        HttpStream http,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = http.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            if (event != JsonParser.Event.START_OBJECT)
            {
                http.onDecodeParseError(traceId, authorization);
                http.decoder = decodeIgnore;
                break decode;
            }

            http.decodedResultProgress = (int) parser.getLocation().getStreamOffset() - 1;
            http.decodedSkipDepth = 1;
            http.decodedSkipThen = decodeJsonRpcErrorEnd;
            http.decoder = decodeJsonRpcSkipObject;

            progress = offset + http.decodedResultProgress - http.decodedParserProgress;
        }

        return progress;
    }

    private int decodeJsonRpcErrorEnd(
        HttpStream http,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = http.decodableJson;

        final int decodedErrorLimit = (int) parser.getLocation().getStreamOffset();
        final int decodedOffset = offset + http.decodedResultProgress - http.decodedParserProgress;
        final int decodedLimit = offset + decodedErrorLimit - http.decodedParserProgress;

        http.decoder = http.decodedMessageThen;
        http.onDecodeResponseError(traceId, authorization, buffer, decodedOffset, decodedLimit);

        return limit;
    }

    private int decodeJsonRpcSkipObject(
        HttpStream http,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = http.decodableJson;

        while (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            if (event == JsonParser.Event.START_OBJECT || event == JsonParser.Event.START_ARRAY)
            {
                http.decodedSkipDepth++;
            }
            else if (event == JsonParser.Event.END_OBJECT || event == JsonParser.Event.END_ARRAY)
            {
                http.decodedSkipDepth--;
                if (http.decodedSkipDepth == 0)
                {
                    http.decoder = http.decodedSkipThen;
                    break;
                }
            }
        }

        if (http.decodedSkipThen == decodeJsonRpcErrorEnd)
        {
            progress = offset + http.decodedResultProgress - http.decodedParserProgress;
        }
        else
        {
            progress = offset + (int) (parser.getLocation().getStreamOffset() - http.decodedParserProgress);
        }

        return progress;
    }

    private int decodeJsonRpcEnd(
        HttpStream http,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = http.decodableJson;

        decode:
        {
            if (parser.hasNext())
            {
                http.onDecodeParseError(traceId, authorization);
                http.decoder = decodeIgnore;
                break decode;
            }

            parser.close();
            http.decodableJson = null;
            http.decoder = http.decodedMessageThen;

            progress = offset + (int) (parser.getLocation().getStreamOffset() - http.decodedParserProgress);
        }

        return progress;
    }

    private int decodeHold(
        HttpStream http,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        if (limit - progress >= decodeMax)
        {
            http.onDecodeParseError(traceId, authorization);
            http.decoder = decodeIgnore;
        }

        return progress;
    }

    private int decodeIgnore(
        HttpStream http,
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

    @Override
    public int originTypeId()
    {
        return a2aTypeId;
    }

    @Override
    public int routedTypeId()
    {
        return httpTypeId;
    }

    @Override
    public void attach(
        BindingConfig binding)
    {
        final A2aClientBindingConfig attached = new A2aClientBindingConfig(binding, context, protection);
        bindings.put(binding.id, attached);

        if (attached.pushStore != null && context.index() == 0)
        {
            pushExpirers.put(binding.id, new A2aPushExpirer(attached.pushStore, attached.idPrefix(),
                attached.gonePrefix(), pushGoneTtl, () -> feeds.attached(attached.id)).attach());
        }
    }

    @Override
    public void detach(
        long bindingId)
    {
        bindings.remove(bindingId);

        final Closeable expirer = pushExpirers.remove(bindingId);
        if (expirer != null)
        {
            try
            {
                expirer.close();
            }
            catch (IOException ex)
            {
                LangUtil.rethrowUnchecked(ex);
            }
        }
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

        final A2aClientBindingConfig binding = bindings.get(routedId);
        final OctetsFW extension = begin.extension();

        MessageConsumer newStream = null;

        final HttpBeginExFW httpBeginEx = extension.sizeof() > 0
            ? httpBeginExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit())
            : null;

        if (binding != null && binding.pushStore != null && httpBeginEx != null && httpBeginEx.typeId() == httpTypeId)
        {
            newStream = new A2aCallbackStream(sender, originId, routedId, initialId, begin.redirectedId(), binding)::onMessage;
        }
        else if (binding != null && extension.sizeof() > 0)
        {
            final A2aBeginExFW beginEx = a2aBeginExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit());
            final A2aClientRouteConfig route = beginEx != null ? binding.resolve(authorization) : null;

            if (route != null && beginEx.kind() == KIND_LIST_PUSH_NOTIFICATIONS)
            {
                newStream = binding.pushStore != null
                    ? new A2aOfferFeed(sender, originId, routedId, initialId, binding)::onMessage
                    : null;
            }
            else if (route != null)
            {
                final int kind = beginEx.kind();
                final A2aStream stream = switch (kind)
                {
                case KIND_GET_AGENT_CARD -> new A2aCardStream(sender, originId, routedId, initialId, route.id, binding);
                default -> new A2aCallStream(sender, originId, routedId, initialId, route.id, binding, kind);
                };
                newStream = stream::onAppMessage;
            }
        }

        return newStream;
    }

    private abstract class A2aStream
    {
        protected final MessageConsumer sender;
        protected final long originId;
        protected final long routedId;
        protected final long initialId;
        protected final long replyId;
        protected final long resolvedId;
        protected final A2aClientBindingConfig binding;

        protected long authorization;
        protected String credentials;
        protected long guardSessionId = GuardHandler.NOT_AUTHORIZED;
        protected HttpStream http;
        protected int decodeSlot = NO_SLOT;
        protected int decodeSlotOffset;
        protected int state;

        protected long initialSeq;
        protected long initialAck;
        protected int initialMax;

        protected long replySeq;
        protected long replyAck;
        protected int replyMax;
        protected long replyBud;
        protected int replyPad;

        private long originAffinity;
        private long decisionTraceId;
        private String authorizationCallback;
        private Runnable acquired;
        private LongConsumer decision;
        private ConsentSink consent;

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

        A2aStream(
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long resolvedId,
            A2aClientBindingConfig binding)
        {
            this.sender = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.resolvedId = resolvedId;
            this.binding = binding;
        }

        void onAppMessage(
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
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();

            state = StreamState.openingInitial(state);

            initialSeq = begin.sequence();
            initialAck = begin.acknowledge();
            initialMax = encodeMax;

            this.authorization = authorization;
            this.originAffinity = begin.affinity() != 0L ? begin.affinity() : affinity;
            this.credentials = resolveCredentials(authorization);

            final OctetsFW extension = begin.extension();
            final A2aBeginExFW beginEx = a2aBeginExRO.wrap(extension.buffer(), extension.offset(), extension.limit());

            onAppBeginEx(traceId, authorization, beginEx);
        }

        abstract void onAppBeginEx(
            long traceId,
            long authorization,
            A2aBeginExFW beginEx);

        void onAppData(
            DataFW data)
        {
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            initialSeq = sequence + data.reserved();

            assert initialAck <= initialSeq;

            final OctetsFW payload = data.payload();
            if (payload != null && payload.sizeof() > 0)
            {
                onAppPayload(traceId, authorization, payload);
            }

            flushAppWindow(traceId, authorization);
        }

        void onAppPayload(
            long traceId,
            long authorization,
            OctetsFW payload)
        {
        }

        void onAppEnd(
            EndFW end)
        {
            final long traceId = end.traceId();
            final long authorization = end.authorization();
            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            initialSeq = sequence;
            state = StreamState.closeInitial(state);

            assert initialAck <= initialSeq;

            onAppEnded(traceId, authorization);
        }

        void onAppEnded(
            long traceId,
            long authorization)
        {
        }

        private void onAppAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();
            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            initialSeq = sequence;
            state = StreamState.closeInitial(state);

            assert initialAck <= initialSeq;

            if (http != null)
            {
                http.doNetAbort(traceId, authorization);
            }

            releaseGuardSession();
            cleanupDecodeSlot();
            onAppClosed(traceId, authorization);
        }

        void onAppClosed(
            long traceId,
            long authorization)
        {
        }

        private void onAppFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            initialSeq = sequence + flush.reserved();

            assert initialAck <= initialSeq;

            final OctetsFW extension = flush.extension();
            final A2aFlushExFW flushEx = a2aFlushExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit());

            if (flushEx != null && flushEx.kind() == A2aFlushExFW.KIND_CALLBACK && consent != null)
            {
                final ConsentSink sink = consent;
                consent = null;
                sink.accept(flush.traceId(), flush.authorization(), flushEx.callback().url().asString());
            }
        }

        private void onAppWindow(
            WindowFW window)
        {
            final long traceId = window.traceId();
            final long authorization = window.authorization();
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long budgetId = window.budgetId();
            final int padding = window.padding();

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;
            assert maximum + acknowledge >= replyMax + replyAck;

            state = StreamState.openReply(state);
            replyAck = acknowledge;
            replyMax = maximum;
            replyBud = budgetId;
            replyPad = padding;

            assert replyAck <= replySeq;

            onAppWindowed(traceId, authorization, budgetId);
        }

        void onAppWindowed(
            long traceId,
            long authorization,
            long budgetId)
        {
            if (http != null)
            {
                http.decodeNet(traceId, authorization, budgetId);
            }
        }

        private void onAppReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final long authorization = reset.authorization();
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;

            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            if (http != null)
            {
                http.doNetReset(traceId, authorization);
            }

            releaseGuardSession();
            cleanupDecodeSlot();
            onAppClosed(traceId, authorization);
        }

        private String resolveCredentials(
            long authorization)
        {
            final GuardHandler guard = binding.guard;

            return guard != null && (authorization & GuardHandler.MASK_AUTHORIZED) != 0L
                ? guard.credentials(authorization)
                : null;
        }

        final String authorizationHeader()
        {
            return binding.authorizationOf(credentials);
        }

        final void openApp(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialOpened(state))
            {
                doAppWindow(traceId, authorization);
            }
        }

        final void acquire(
            long traceId,
            long authorization,
            Runnable proceed)
        {
            final GuardHandler guard = binding.guard;

            if (guard == null || credentials != null)
            {
                proceed.run();
            }
            else
            {
                this.acquired = proceed;
                this.decisionTraceId = traceId;
                this.decision = this::onAcquired;
                guard.reauthorize(traceId, binding.id, authorization, null, decisionCompletion);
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
            long sessionId)
        {
            final Runnable proceed = acquired;
            acquired = null;

            if ((sessionId & GuardHandler.MASK_AUTHORIZED) != 0L)
            {
                guardSessionId = sessionId;
                credentials = binding.guard.credentials(sessionId);
                proceed.run();
            }
            else if (sessionId == GuardHandler.NEEDS_PREAUTHORIZE && binding.needsCredentials)
            {
                onAuthorizationRequired();
            }
            else
            {
                proceed.run();
            }
        }

        private void onAuthorizationRequired()
        {
            final long traceId = decisionTraceId;
            final String url = authorizationCallback != null
                ? binding.guard.preauthorize(traceId, binding.id, initialId, authorization, authorizationCallback)
                : null;

            if (url == null)
            {
                openApp(traceId, authorization);
                doAppResetBearer(traceId, authorization, BEARER_REALM, null, A2aBearerError.INVALID_TOKEN);
            }
            else
            {
                this.consent = this::onConsent;
                doAppChallengeRequest(traceId, authorization, supplyAuthorizationRequestId.apply(originAffinity), url);
            }
        }

        private void onConsent(
            long traceId,
            long authorization,
            String callbackUrl)
        {
            this.decisionTraceId = traceId;
            this.decision = this::onConsented;
            binding.guard.reauthorize(traceId, binding.id, initialId, callbackUrl, decisionCompletion);
        }

        private void onConsented(
            long sessionId)
        {
            final long traceId = decisionTraceId;

            if ((sessionId & GuardHandler.MASK_AUTHORIZED) != 0L)
            {
                guardSessionId = sessionId;
                openApp(traceId, authorization);
                doAppBegin(traceId, authorization);
                doAppEnd(traceId, authorization);
            }
            else
            {
                openApp(traceId, authorization);
                doAppResetBearer(traceId, authorization, BEARER_REALM, null, A2aBearerError.INVALID_TOKEN);
            }
        }

        final void releaseGuardSession()
        {
            acquired = null;
            decision = null;
            consent = null;

            if ((guardSessionId & GuardHandler.MASK_AUTHORIZED) != 0L)
            {
                final long sessionId = guardSessionId;
                guardSessionId = GuardHandler.NOT_AUTHORIZED;
                binding.guard.deauthorize(sessionId);
            }
        }

        final void authorizationCallback(
            String authorizationCallback)
        {
            this.authorizationCallback = authorizationCallback;
        }

        private void doAppChallengeRequest(
            long traceId,
            long authorization,
            String id,
            String url)
        {
            final A2aChallengeExFW challengeEx = a2aChallengeExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(a2aTypeId)
                .request(r -> r.id(id).url(url))
                .build();

            doChallenge(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, challengeEx);
        }

        void doAppBegin(
            long traceId,
            long authorization)
        {
            doAppBegin(traceId, authorization, null);
        }

        void doAppBegin(
            long traceId,
            long authorization,
            Flyweight extension)
        {
            state = StreamState.openingReply(state);

            doBegin(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, affinity, extension);
        }

        int replyWindow()
        {
            return Math.max(replyMax - (int) (replySeq - replyAck) - replyPad, 0);
        }

        int replySlice(
            int available)
        {
            return Math.min(replyWindow(), available);
        }

        int doAppData(
            long traceId,
            long authorization,
            int flags,
            Flyweight extension,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            final int length = replySlice(limit - offset);

            if (length > 0)
            {
                final int reserved = length + replyPad;

                doData(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, flags, replyBud, reserved, buffer, offset, length, extension);

                replySeq += reserved;

                assert replySeq <= replyAck + replyMax;
            }

            return offset + length;
        }

        void doAppEnd(
            long traceId,
            long authorization)
        {
            releaseGuardSession();

            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                doEnd(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization);
            }
        }

        void doAppAbort(
            long traceId,
            long authorization)
        {
            releaseGuardSession();

            if (StreamState.replyOpening(state) && !StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                state = StreamState.abortingReply(state);
                doAbort(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization);
            }
        }

        void doAppReset(
            long traceId,
            long authorization,
            Flyweight extension)
        {
            releaseGuardSession();

            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                cleanupDecodeSlot();
                doReset(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, extension);
            }
        }

        void doAppResetError(
            long traceId,
            long authorization,
            int code,
            String message)
        {
            final A2aResetExFW resetEx = a2aResetExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(a2aTypeId)
                .error(e -> e.code(code).message(message))
                .build();

            doAppReset(traceId, authorization, resetEx);
        }

        void doAppResetBearer(
            long traceId,
            long authorization,
            String realm,
            String scopes,
            A2aBearerError error)
        {
            final A2aResetExFW resetEx = a2aResetExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(a2aTypeId)
                .bearer(b -> b.realm(realm).scopes(scopes).error(e -> e.set(error)))
                .build();

            doAppReset(traceId, authorization, resetEx);
        }

        void doAppRejected(
            long traceId,
            long authorization,
            int status,
            String challenge,
            String notFound)
        {
            final String challenged = status == 401 || status == 403 ? challenge : null;
            if (challenged != null && bearerChallengeMatcher.reset(challenged).matches())
            {
                final String realm = bearerChallengeMatcher.group("realm");
                final String scopes = bearerChallengeMatcher.group("scope");
                final String errorParam = bearerChallengeMatcher.group("error");
                final A2aBearerError error = errorParam != null
                    ? A2aBearerError.valueOf(errorParam.toUpperCase())
                    : status == 403 ? A2aBearerError.INSUFFICIENT_SCOPE : A2aBearerError.INVALID_TOKEN;

                doAppResetBearer(traceId, authorization, realm, scopes, error);
            }
            else if (status == 404 && notFound != null)
            {
                doAppResetError(traceId, authorization, ERROR_CODE_NOT_FOUND, notFound);
            }
            else if (status > 0)
            {
                doAppResetError(traceId, authorization, status, reasonOf(status));
            }
            else
            {
                doAppResetError(traceId, authorization, ERROR_CODE_BAD_GATEWAY, ERROR_MESSAGE_BAD_GATEWAY);
            }
        }

        void doAppWindow(
            long traceId,
            long authorization)
        {
            state = StreamState.openInitial(state);
            doWindow(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, 0L, appPadding());
        }

        int appPadding()
        {
            return 0;
        }

        void flushAppWindow(
            long traceId,
            long authorization)
        {
            final long newAck = Math.max(initialSeq - pendingAppBytes(), initialAck);
            if (newAck > initialAck)
            {
                initialAck = newAck;

                assert initialAck <= initialSeq;

                doAppWindow(traceId, authorization);
            }
        }

        int pendingAppBytes()
        {
            return http != null ? http.encodeSlotOffset : 0;
        }

        void cleanupApp(
            long traceId,
            long authorization)
        {
            doAppReset(traceId, authorization, null);
            doAppAbort(traceId, authorization);
            cleanupDecodeSlot();
        }

        void cleanupDecodeSlot()
        {
            if (decodeSlot != NO_SLOT)
            {
                decodePool.release(decodeSlot);
                decodeSlot = NO_SLOT;
                decodeSlotOffset = 0;
            }
        }

        void onNetBegin(
            long traceId,
            long authorization,
            String extensions)
        {
        }

        void onNetEnd(
            long traceId,
            long authorization)
        {
            doAppEnd(traceId, authorization);
        }

        void onNetAbort(
            long traceId,
            long authorization)
        {
            doAppAbort(traceId, authorization);
        }

        void onNetReset(
            long traceId,
            long authorization)
        {
            doAppReset(traceId, authorization, null);
        }

        void onNetRejected(
            long traceId,
            long authorization,
            int status,
            String challenge)
        {
            doAppRejected(traceId, authorization, status, challenge, null);
        }
    }

    @FunctionalInterface
    private interface ConsentSink
    {
        void accept(
            long traceId,
            long authorization,
            String callbackUrl);
    }

    private final class A2aCallStream extends A2aStream implements A2aCardConsumer
    {
        private final int kind;
        private final A2aOperation operation;

        private String agent;
        private String extensions;
        private String configId;
        private String pushId;
        private int attempts;
        private long reattachId = NO_CANCEL_ID;
        private long decodedRetainedTimestamp;
        private int contentLength = -1;
        private UnsafeBufferEx beginExBuffer;
        private A2aAgentInterface selected;
        private int requestReceived;
        private int requestForwarded;
        private A2aCarrier carrier;
        private UnaryOperator<JsonObject> pushBody;
        private RequestSink requestSink;
        private int pushSlot = NO_SLOT;
        private int pushSlotLimit;
        private int pushDelivered;
        private A2aCallbackStream pushCallback;

        A2aCallStream(
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long resolvedId,
            A2aClientBindingConfig binding,
            int kind)
        {
            super(sender, originId, routedId, initialId, resolvedId, binding);
            this.kind = kind;
            this.operation = operationOf(kind);
        }

        @Override
        int appPadding()
        {
            return operation.content()
                ? A2aRequestEncoder.framingLength(operation.method())
                : 0;
        }

        @Override
        public String cardCredentials()
        {
            return credentials;
        }

        @Override
        void onAppBeginEx(
            long traceId,
            long authorization,
            A2aBeginExFW beginEx)
        {
            this.agent = agentOf(beginEx);
            this.extensions = extensionsOf(beginEx);
            this.configId = configIdOf(beginEx);
            this.pushId = pushIdOf(beginEx);
            this.contentLength = contentLengthOf(beginEx);

            final byte[] copy = new byte[beginEx.sizeof()];
            beginEx.buffer().getBytes(beginEx.offset(), copy);
            this.beginExBuffer = new UnsafeBufferEx(copy);

            if (binding.guard == null || credentials != null)
            {
                doAppWindow(traceId, authorization);
            }

            if (pushConfigOf(kind) || (pushOf(kind) || messageOf(kind) && configId != null) && binding.pushStore == null)
            {
                rejectApp(traceId, authorization, ERROR_CODE_PUSH_NOT_SUPPORTED, ERROR_MESSAGE_PUSH_NOT_SUPPORTED);
            }
            else if (pushOf(kind) && pushId != null)
            {
                openApp(traceId, authorization);
                attach(traceId, authorization);
            }
            else if (pushOf(kind) && configId == null)
            {
                rejectApp(traceId, authorization, ERROR_CODE_INVALID_PARAMS, ERROR_MESSAGE_INVALID_PARAMS);
            }
            else if (binding.pushStore != null && messageOf(kind) && configId != null && contentLength > decodeMax)
            {
                rejectApp(traceId, authorization, ERROR_CODE_PAYLOAD_TOO_LARGE, ERROR_MESSAGE_PAYLOAD_TOO_LARGE);
            }
            else if (binding.serverScheme == null)
            {
                rejectApp(traceId, authorization, ERROR_CODE_NOT_FOUND, ERROR_MESSAGE_AGENT_NOT_FOUND);
            }
            else
            {
                authorizationCallback(authorizationCallbackOf(beginEx));
                acquire(traceId, authorization, () ->
                {
                    openApp(traceId, authorization);
                    fetchCard(this, binding, agent, resolvedId, traceId, authorization);
                });
            }
        }

        private void rejectApp(
            long traceId,
            long authorization,
            int code,
            String message)
        {
            openApp(traceId, authorization);
            doAppResetError(traceId, authorization, code, message);
        }

        private void attach(
            long traceId,
            long authorization)
        {
            reattachId = NO_CANCEL_ID;
            binding.pushStore.get(binding.idPrefix() + pushId, (key, value) -> onAttachRecord(traceId, authorization, value));
        }

        private void onAttachRecord(
            long traceId,
            long authorization,
            String value)
        {
            if (!StreamState.replyClosed(state))
            {
                final byte[] bytes = value != null ? value.getBytes(StandardCharsets.UTF_8) : null;
                final JsonObject record = bytes != null
                    ? readValue(new UnsafeBufferEx(bytes), 0, bytes.length).asJsonObject()
                    : null;
                final long owner = record != null ? record.getJsonNumber("affinity").longValue() : affinity;
                final A2aCarrier attached = record != null && owner == affinity ? carriers.get(pushId) : null;

                if (owner != affinity)
                {
                    final A2aBeginExFW extension = a2aBeginExRO.wrap(beginExBuffer, 0, beginExBuffer.capacity());
                    doRedirect(sender, originId, routedId, initialId, initialSeq, initialAck,
                        StreamState.closeInitial(StreamState.openingInitial(0)), traceId, authorization, owner, extension);
                    state = StreamState.closeInitial(state);
                }
                else if (attached != null)
                {
                    this.carrier = attached;
                    attached.attach(this, traceId, authorization);
                    doAppBegin(traceId, authorization, replyBeginEx(null));
                    replay(traceId, authorization);
                }
                else
                {
                    binding.pushStore.get(binding.gonePrefix() + pushId,
                        (key, gone) -> onAttachGone(traceId, authorization, gone != null));
                }
            }
        }

        private void onAttachGone(
            long traceId,
            long authorization,
            boolean gone)
        {
            if (gone)
            {
                doAppResetError(traceId, authorization, ERROR_CODE_TASK_NOT_FOUND, ERROR_MESSAGE_TASK_NOT_FOUND);
            }
            else
            {
                reattachLater(traceId, authorization);
            }
        }

        private void reattachLater(
            long traceId,
            long authorization)
        {
            if (pushReconnect.isZero())
            {
                doAppResetError(traceId, authorization, ERROR_CODE_BAD_GATEWAY, ERROR_MESSAGE_BAD_GATEWAY);
            }
            else
            {
                final int shift = Math.min(attempts++, PUSH_REATTACH_BACKOFF_SHIFT_MAX);
                final long backoff = Math.min(PUSH_REATTACH_BACKOFF_MILLIS << shift, pushReconnect.toMillis());
                final long jittered = backoff / 2 + ThreadLocalRandom.current().nextLong(backoff / 2 + 1);

                reattachId = signaler.signalAt(context.clock().millis() + jittered, 0, id -> attach(traceId, authorization));
            }
        }

        private void replay(
            long traceId,
            long authorization)
        {
            binding.pushStore.get(binding.retPrefix() + pushId, (key, entry) -> onRetained(traceId, authorization, entry));
        }

        private void onRetained(
            long traceId,
            long authorization,
            String entry)
        {
            if (entry != null && !StreamState.replyClosed(state))
            {
                final byte[] bytes = entry.getBytes(StandardCharsets.UTF_8);
                final JsonObject retained = readValue(new UnsafeBufferEx(bytes), 0, bytes.length).asJsonObject();

                final String revealed = retained.containsKey("payload")
                    ? revealedOf(binding.pushProtection, retained.getString("payload"))
                    : null;

                if (revealed != null)
                {
                    final byte[] payload = revealed.getBytes(StandardCharsets.UTF_8);

                    decodedRetainedTimestamp = retained.getJsonNumber("ts").longValue();
                    onPush(traceId, authorization, new UnsafeBufferEx(payload), 0, payload.length, null);
                }
            }
        }

        @Override
        void onNetBegin(
            long traceId,
            long authorization,
            String extensions)
        {
            doAppBegin(traceId, authorization,
                extensions != null || messageOf(kind) && pushId != null ? replyBeginEx(extensions) : null);
        }

        private A2aBeginExFW replyBeginEx(
            String extensions)
        {
            final A2aRequestParams params = paramsOf(a2aBeginExRO.wrap(beginExBuffer, 0, beginExBuffer.capacity()));
            final A2aBeginExFW.Builder builder = a2aBeginExRW.wrap(extBuffer, 0, extBuffer.capacity()).typeId(a2aTypeId);

            switch (kind)
            {
            case KIND_SEND_MESSAGE:
                builder.sendMessage(b -> b.extensions(extensions).pushId(pushId).resume(r -> r.set(NO_RESUME)));
                break;
            case KIND_SEND_STREAMING_MESSAGE:
                builder.sendStreamingMessage(b -> b.extensions(extensions).pushId(pushId).resume(r -> r.set(NO_RESUME)));
                break;
            case KIND_GET_TASK:
                builder.getTask(b -> b.extensions(extensions).taskId(params.taskId()));
                break;
            case KIND_LIST_TASKS:
                builder.listTasks(b -> b.extensions(extensions));
                break;
            case KIND_CANCEL_TASK:
                builder.cancelTask(b -> b.extensions(extensions).taskId(params.taskId()));
                break;
            case KIND_SUBSCRIBE_TO_TASK:
                builder.subscribeToTask(b -> b.extensions(extensions).taskId(params.taskId()));
                break;
            case KIND_PUSH_NOTIFICATION:
                builder.pushNotification(b -> b.extensions(extensions).taskId(params.taskId()).pushId(pushId)
                    .resume(r -> r.set(carrier != null ? carrier.resume : NO_RESUME)));
                break;
            case KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG:
                builder.createTaskPushNotificationConfig(b -> b.extensions(extensions).taskId(params.taskId()));
                break;
            case KIND_GET_TASK_PUSH_NOTIFICATION_CONFIG:
                builder.getTaskPushNotificationConfig(b -> b.extensions(extensions).taskId(params.taskId()));
                break;
            case KIND_LIST_TASK_PUSH_NOTIFICATION_CONFIGS:
                builder.listTaskPushNotificationConfigs(b -> b.extensions(extensions).taskId(params.taskId()));
                break;
            case KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG:
                builder.deleteTaskPushNotificationConfig(b -> b.extensions(extensions).taskId(params.taskId()));
                break;
            default:
                builder.getExtendedAgentCard(b -> b.extensions(extensions));
                break;
            }

            return builder.build();
        }

        @Override
        public void onCard(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            if (!StreamState.replyClosed(state))
            {
                A2aAgentCard card = null;

                try
                {
                    card = cardParser.parse(buffer, offset, limit);
                }
                catch (RuntimeException ex)
                {
                    onCardRejected(traceId, authorization, 0, null);
                }

                if (card != null)
                {
                    onCardParsed(traceId, authorization, card);
                }
            }
        }

        private void onCardParsed(
            long traceId,
            long authorization,
            A2aAgentCard card)
        {
            this.selected = card.select();

            final List<String> denied = binding.deniedRoles(card.skills, authorization);

            if (!denied.isEmpty())
            {
                doAppResetBearer(traceId, authorization, BEARER_REALM, String.join(" ", denied),
                    A2aBearerError.INSUFFICIENT_SCOPE);
            }
            else if (selected == null)
            {
                if (card.offersJsonRpc())
                {
                    doAppResetError(traceId, authorization,
                        ERROR_CODE_VERSION_NOT_SUPPORTED, ERROR_MESSAGE_VERSION_NOT_SUPPORTED);
                }
                else
                {
                    doAppResetError(traceId, authorization, ERROR_CODE_UNSUPPORTED_OPERATION,
                        ERROR_MESSAGE_UNSUPPORTED_OPERATION);
                }
            }
            else if (!card.streaming && operation.streaming())
            {
                doAppResetError(traceId, authorization, ERROR_CODE_UNSUPPORTED_OPERATION,
                    ERROR_MESSAGE_UNSUPPORTED_OPERATION);
            }
            else if (!card.pushNotifications &&
                (pushOf(kind) && pushId == null && !StreamState.initialClosed(state) || messageOf(kind) && configId != null))
            {
                doAppResetError(traceId, authorization, ERROR_CODE_PUSH_NOT_SUPPORTED, ERROR_MESSAGE_PUSH_NOT_SUPPORTED);
            }
            else
            {
                onCardAccepted(traceId, authorization, card);
            }
        }

        private void onCardAccepted(
            long traceId,
            long authorization,
            A2aAgentCard card)
        {
            if (binding.pushStore != null && messageOf(kind) && configId != null)
            {
                requestSink = this::onPushMessage;
                onRequestBuffered(traceId, authorization);
            }
            else if (binding.pushStore != null && pushOf(kind))
            {
                onCarrierMinted(traceId, authorization);
            }
            else
            {
                onRequestAccepted(traceId, authorization);
            }
        }

        private void onRequestBuffered(
            long traceId,
            long authorization)
        {
            if (requestReceived == contentLength && requestSink != null)
            {
                requestSink.accept(traceId, authorization);
            }
        }

        private void onPushMessage(
            long traceId,
            long authorization)
        {
            try
            {
                final JsonObject body = readValue(decodePool.buffer(decodeSlot), 0, decodeSlotOffset).asJsonObject();

                this.carrier = new A2aCarrier(this, null, NO_RESUME);
                this.pushId = carrier.pushId;
                this.pushBody = message -> withInlinePush(message, carrier.callbackConfig());

                carrier.doIntent(traceId, authorization, () -> onRequestAccepted(traceId, authorization));
            }
            catch (RuntimeException ex)
            {
                doAppResetError(traceId, authorization, ERROR_CODE_INVALID_PARAMS, ERROR_MESSAGE_INVALID_PARAMS);
            }
        }

        private void onCarrierMinted(
            long traceId,
            long authorization)
        {
            final A2aBeginExFW beginEx = a2aBeginExRO.wrap(beginExBuffer, 0, beginExBuffer.capacity());
            final String taskId = paramsOf(beginEx).taskId();
            final OctetsFW resume = beginEx.pushNotification().resume();
            final byte[] resumeBytes = new byte[resume != null ? resume.sizeof() : 0];

            if (resumeBytes.length > 0)
            {
                resume.buffer().getBytes(resume.offset(), resumeBytes);
            }

            this.carrier = new A2aCarrier(this, taskId, resumeBytes);
            this.pushId = carrier.pushId;
            carrier.doRegister(traceId, authorization);
        }

        void onCarrierFailed(
            long traceId,
            long authorization,
            ErrorDetail failure)
        {
            if (!StreamState.replyClosed(state))
            {
                if (failure.status() > 0)
                {
                    doAppRejected(traceId, authorization, failure.status(), failure.challenge(), null);
                }
                else
                {
                    doAppResetError(traceId, authorization, failure.code(), failure.message());
                }
            }
        }

        void onCarrierRegistered(
            long traceId,
            long authorization)
        {
            doAppBegin(traceId, authorization, replyBeginEx(null));
        }

        void onCarrierDeleted(
            long traceId,
            long authorization)
        {
            doAppBegin(traceId, authorization, replyBeginEx(null));
            doAppEnd(traceId, authorization);
        }

        void onReplyTask(
            long traceId,
            long authorization,
            String taskId)
        {
            if (carrier != null && messageOf(kind))
            {
                carrier.bind(traceId, authorization, taskId);
            }
        }

        @Override
        void onNetEnd(
            long traceId,
            long authorization)
        {
            super.onNetEnd(traceId, authorization);

            if (carrier != null && messageOf(kind))
            {
                carrier.abandon();
            }
        }

        boolean busy()
        {
            return pushSlot != NO_SLOT;
        }

        void onPush(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit,
            A2aCallbackStream callback)
        {
            pushSlot = encodePool.acquire(initialId);

            if (pushSlot == NO_SLOT)
            {
                if (callback != null)
                {
                    callback.doReject(traceId, authorization, STATUS_SERVICE_UNAVAILABLE);
                }
            }
            else
            {
                encodePool.buffer(pushSlot).putBytes(0, buffer, offset, limit - offset);
                pushSlotLimit = limit - offset;
                pushDelivered = 0;
                pushCallback = callback;
                flushPush(traceId, authorization);
            }
        }

        private void flushPush(
            long traceId,
            long authorization)
        {
            final MutableDirectBufferEx slotBuffer = encodePool.buffer(pushSlot);
            final int available = pushSlotLimit - pushDelivered;
            final int slice = replySlice(available);
            final boolean init = pushDelivered == 0;
            final int flags = (init ? INIT : 0) | (slice == available ? FIN : 0);

            final A2aDataExFW dataEx = init && pushOf(kind) &&
                resultInspector.inspect(kind, slotBuffer, 0, pushSlotLimit)
                ? dataExOf(resultInspector, available - slice)
                : null;

            pushDelivered = doAppData(traceId, authorization, flags, dataEx, slotBuffer, pushDelivered, pushSlotLimit);

            if (pushDelivered == pushSlotLimit)
            {
                final boolean terminal = pushOf(kind) && terminalOf(resultInspector.state);

                encodePool.release(pushSlot);
                pushSlot = NO_SLOT;
                pushSlotLimit = 0;
                pushDelivered = 0;

                if (pushCallback != null)
                {
                    pushCallback.doAccepted(traceId, authorization);
                    pushCallback = null;
                }

                final long retainedTimestamp = decodedRetainedTimestamp;

                decodedRetainedTimestamp = 0L;

                if (terminal)
                {
                    carrier.close(traceId, authorization);
                    doAppEnd(traceId, authorization);
                }
                else
                {
                    markConsumed(binding, pushId, retainedTimestamp, () -> replay(traceId, authorization));
                }
            }
        }

        @Override
        void onAppWindowed(
            long traceId,
            long authorization,
            long budgetId)
        {
            if (pushSlot != NO_SLOT)
            {
                flushPush(traceId, authorization);
            }
            else
            {
                super.onAppWindowed(traceId, authorization, budgetId);
            }
        }

        @Override
        void onAppClosed(
            long traceId,
            long authorization)
        {
            detachCarrier();
        }

        private int encodeRequest(
            MutableDirectBufferEx output)
        {
            final A2aBeginExFW beginEx = a2aBeginExRO.wrap(beginExBuffer, 0, beginExBuffer.capacity());

            requestEncoder.wrap(output, 0).method(operation.method());

            if (operation.content())
            {
                requestEncoder.params();
            }
            else
            {
                final JsonObject params = requestParamsOf(operation, paramsOf(beginEx), selected.tenant);
                if (params != null)
                {
                    requestEncoder.params().raw(params.toString());
                }
                requestEncoder.end();
            }

            return requestEncoder.limit();
        }

        private boolean translatesRequest()
        {
            return selected.tenant != null || pushBody != null;
        }

        private void onRequestAccepted(
            long traceId,
            long authorization)
        {
            final boolean body = operation.content();

            if (body && contentLength < 0)
            {
                doAppResetError(traceId, authorization, ERROR_CODE_INVALID_PARAMS, ERROR_MESSAGE_INVALID_PARAMS);
            }
            else if (body && translatesRequest() && contentLength > decodeMax)
            {
                doAppResetError(traceId, authorization, ERROR_CODE_PAYLOAD_TOO_LARGE, ERROR_MESSAGE_PAYLOAD_TOO_LARGE);
            }
            else
            {
                onRequest(traceId, authorization);
            }
        }

        @Override
        public void onCardRejected(
            long traceId,
            long authorization,
            int status,
            String challenge)
        {
            if (!StreamState.replyClosed(state))
            {
                doAppRejected(traceId, authorization, status, challenge, ERROR_MESSAGE_AGENT_NOT_FOUND);
            }
        }

        private void onRequest(
            long traceId,
            long authorization)
        {
            final HttpCallStream call = new HttpCallStream(this, selected);
            this.http = call;

            if (!operation.content())
            {
                final int limit = encodeRequest(codecBuffer);

                call.doEncodeRequestBegin(traceId, authorization, limit);
                call.doEncodeRequestData(traceId, authorization, codecBuffer, 0, limit);
                call.doEncodeRequestEnd(traceId, authorization);
            }
            else if (!translatesRequest())
            {
                final int limit = encodeRequest(codecBuffer);

                call.doEncodeRequestBegin(traceId, authorization, limit + contentLength + JSON_RPC_END.length());
                call.doEncodeRequestData(traceId, authorization, codecBuffer, 0, limit);

                if (decodeSlotOffset > 0)
                {
                    final int length = decodeSlotOffset;
                    final MutableDirectBufferEx slotBuffer = decodePool.buffer(decodeSlot);
                    forwardRequest(traceId, authorization, slotBuffer, 0, length);
                    cleanupDecodeSlot();
                }
            }
            else if (requestReceived == contentLength)
            {
                translateRequest(traceId, authorization, decodePool.buffer(decodeSlot));
            }

            flushAppWindow(traceId, authorization);
        }

        @Override
        void onAppPayload(
            long traceId,
            long authorization,
            OctetsFW payload)
        {
            requestReceived += payload.sizeof();

            if (!operation.content() || requestReceived > contentLength)
            {
                cleanupApp(traceId, authorization);
            }
            else if (http == null || requestSink != null || translatesRequest())
            {
                bufferRequest(traceId, authorization, payload);
            }
            else
            {
                forwardRequest(traceId, authorization, payload.buffer(), payload.offset(), payload.limit());
            }
        }

        private void forwardRequest(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            requestForwarded += limit - offset;

            http.doEncodeRequestData(traceId, authorization, buffer, offset, limit);

            if (requestForwarded == contentLength)
            {
                final int length = codecBuffer.putStringWithoutLengthAscii(0, JSON_RPC_END);
                http.doEncodeRequestData(traceId, authorization, codecBuffer, 0, length);
                http.doEncodeRequestEnd(traceId, authorization);
            }
        }

        private void bufferRequest(
            long traceId,
            long authorization,
            OctetsFW payload)
        {
            if (decodeSlot == NO_SLOT)
            {
                decodeSlot = decodePool.acquire(initialId);
            }

            if (decodeSlot == NO_SLOT)
            {
                cleanupApp(traceId, authorization);
            }
            else
            {
                final MutableDirectBufferEx slotBuffer = decodePool.buffer(decodeSlot);
                slotBuffer.putBytes(decodeSlotOffset, payload.buffer(), payload.offset(), payload.sizeof());
                decodeSlotOffset += payload.sizeof();

                if (http != null && requestReceived == contentLength)
                {
                    translateRequest(traceId, authorization, slotBuffer);
                }
                else
                {
                    onRequestBuffered(traceId, authorization);
                }
            }
        }

        private void translateRequest(
            long traceId,
            long authorization,
            DirectBufferEx body)
        {
            try
            {
                final int prefix = encodeRequest(translateBuffer);
                final JsonValue canonical = readValue(body, 0, decodeSlotOffset);
                final JsonObject requested = requestParamsOf(operation,
                    new A2aRequestParams(null, pushBody != null && canonical instanceof JsonObject message
                        ? pushBody.apply(message)
                        : canonical), selected.tenant);
                final int translated = prefix + translateBuffer.putStringWithoutLengthUtf8(prefix, requested.toString());
                final int limit = translated + translateBuffer.putStringWithoutLengthAscii(translated, JSON_RPC_END);

                cleanupDecodeSlot();

                final HttpCallStream call = (HttpCallStream) http;
                call.doEncodeRequestBegin(traceId, authorization, limit);
                call.doEncodeRequestData(traceId, authorization, translateBuffer, 0, limit);
                call.doEncodeRequestEnd(traceId, authorization);
            }
            catch (RuntimeException ex)
            {
                cleanupApp(traceId, authorization);
            }
        }

        @Override
        void onAppEnded(
            long traceId,
            long authorization)
        {
            if (operation.content() && requestReceived != contentLength)
            {
                cleanupApp(traceId, authorization);
            }
            else if (carrier != null && pushOf(kind) && carrier.active())
            {
                carrier.close(traceId, authorization);
                doAppEnd(traceId, authorization);
            }
        }

        @Override
        int pendingAppBytes()
        {
            return decodeSlotOffset + (http != null ? http.encodeSlotOffset : 0) + (pushSlot != NO_SLOT ? pushSlotLimit : 0);
        }

        @Override
        void cleanupApp(
            long traceId,
            long authorization)
        {
            if (http != null)
            {
                http.doNetAbort(traceId, authorization);
                http.doNetReset(traceId, authorization);
            }

            if (reattachId != NO_CANCEL_ID)
            {
                signaler.cancel(reattachId);
                reattachId = NO_CANCEL_ID;
            }

            if (carrier != null && messageOf(kind))
            {
                carrier.abandon();
            }

            detachCarrier();
            cleanupPushSlot();
            super.cleanupApp(traceId, authorization);
        }

        private void detachCarrier()
        {
            if (carrier != null)
            {
                carrier.detach(this);
            }
        }

        private void cleanupPushSlot()
        {
            if (pushSlot != NO_SLOT)
            {
                encodePool.release(pushSlot);
                pushSlot = NO_SLOT;
                pushSlotLimit = 0;
                pushDelivered = 0;
            }
        }
    }

    private final class A2aOfferFeed
    {
        private final MessageConsumer sender;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final A2aClientBindingConfig binding;

        private int state;
        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private long replySeq;
        private long replyAck;
        private int replyMax;
        private final Set<A2aCarrier> offered = new LinkedHashSet<>();
        private Closeable expiry;
        private long rebalanceId = NO_CANCEL_ID;
        private Runnable onJoined;

        A2aOfferFeed(
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            A2aClientBindingConfig binding)
        {
            this.sender = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.binding = binding;
        }

        void onMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onBegin(begin);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onAbort(abort);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onReset(reset);
                break;
            default:
                break;
            }
        }

        private void onBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();

            initialSeq = begin.sequence();
            initialAck = begin.acknowledge();
            state = StreamState.openingInitial(state);

            feeds.attach(binding.id);
            expiry = binding.pushStore.expire(binding.idPrefix(), this::onIdExpired);
            offerFeeds.add(this);

            state = StreamState.openingReply(state);
            doBegin(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, begin.authorization(), affinity, null);
            doWindow(sender, originId, routedId, initialId, initialSeq, initialAck, state,
                initialMax = decodeMax, traceId, begin.authorization(), 0L, 0);
            join();
            offerPending();
        }

        private void join()
        {
            final String membersKey = CLIENT_MEMBERS_KEY_PREFIX + binding.qname;
            final List<String> held = carriers.values().stream()
                .filter(carrier -> carrier.binding == binding)
                .map(carrier -> carrier.pushId)
                .toList();

            onJoined = this::evaluate;

            updateRoster(binding.pushStore, membersKey, enrolling(List.of(rosterKeyOf(binding))), () ->
                updateRoster(binding.pushStore, rosterKeyOf(binding), enrolling(held), () ->
                {
                    final Runnable joined = onJoined;

                    onJoined = null;
                    joined.run();
                }));
        }

        private void leave()
        {
            if (offerFeeds.stream().noneMatch(feed -> feed.binding == binding))
            {
                updateRoster(binding.pushStore, CLIENT_MEMBERS_KEY_PREFIX + binding.qname,
                    withdrawing(rosterKeyOf(binding)), () -> binding.pushStore.delete(rosterKeyOf(binding), deleted -> {}));
            }
        }

        private void evaluate()
        {
            if (expiry != null && !rebalanceInterval.isZero())
            {
                binding.pushStore.get(CLIENT_MEMBERS_KEY_PREFIX + binding.qname, (key, value) ->
                {
                    final List<String> members = rosterOf(value).stream()
                        .map(member -> ((JsonString) member).getString())
                        .toList();

                    if (expiry == null || members.size() < 2)
                    {
                        rearm();
                    }
                    else
                    {
                        binding.pushStore.get(members, rosters -> balance(members, rosters));
                    }
                });
            }
        }

        private void balance(
            List<String> members,
            List<String> rosters)
        {
            final String mine = rosterKeyOf(binding);
            int total = 0;
            int held = 0;
            int donorHeld = 0;
            String donor = null;
            JsonArray donated = JsonValue.EMPTY_JSON_ARRAY;

            for (int i = 0; i < members.size(); i++)
            {
                final JsonArray roster = rosterOf(rosters.get(i));

                total += roster.size();

                if (mine.equals(members.get(i)))
                {
                    held = roster.size();
                }
                else if (roster.size() > donorHeld)
                {
                    donorHeld = roster.size();
                    donor = members.get(i);
                    donated = roster;
                }
            }

            final int floor = total / members.size();
            final int ceiling = (total + members.size() - 1) / members.size();

            if (donor != null && held < floor && donorHeld > ceiling)
            {
                steal(donor, ((JsonString) donated.get(0)).getString());
            }
            else
            {
                rearm();
            }
        }

        private void steal(
            String donorRosterKey,
            String pushId)
        {
            final String claimKey = binding.claimPrefix() + pushId;
            final String idKey = binding.idPrefix() + pushId;

            binding.pushStore.lock(claimKey, pushLeaseTtl, (lockKey, token) ->
            {
                if (token == null)
                {
                    rearm();
                }
                else
                {
                    binding.pushStore.get(idKey, (key, value) ->
                    {
                        final Runnable settled = () -> binding.pushStore.unlock(claimKey, token, unlocked -> rearm());
                        final Runnable forfeited = () -> updateRoster(binding.pushStore, donorRosterKey,
                            withdrawing(pushId), settled);
                        final byte[] bytes = value != null ? value.getBytes(StandardCharsets.UTF_8) : null;
                        final JsonObject record = bytes != null
                            ? readValue(new UnsafeBufferEx(bytes), 0, bytes.length).asJsonObject()
                            : null;

                        if (record == null || record.getJsonNumber("affinity").longValue() == affinity)
                        {
                            forfeited.run();
                        }
                        else
                        {
                            final String rewritten = Json.createObjectBuilder(record).add("affinity", affinity)
                                .build().toString();

                            binding.pushStore.replace(idKey, value, rewritten, pushLeaseTtl, replaced ->
                            {
                                if (replaced)
                                {
                                    adopt(pushId, record, rewritten);
                                    updateRoster(binding.pushStore, rosterKeyOf(binding), enrolling(List.of(pushId)),
                                        () -> updateRoster(binding.pushStore, donorRosterKey, withdrawing(pushId), settled));
                                }
                                else
                                {
                                    forfeited.run();
                                }
                            });
                        }
                    });
                }
            });
        }

        private A2aCarrier adopt(
            String pushId,
            JsonObject record,
            String rewritten)
        {
            final A2aCarrier carrier = new A2aCarrier(binding, pushId, record, rewritten);

            carriers.put(pushId, carrier);
            carrier.scheduleLeaseRefresh(context.supplyTraceId(), 0L);
            pendingOffers.add(carrier);
            offerPending();

            return carrier;
        }

        private void rearm()
        {
            if (expiry != null)
            {
                rebalanceId = signaler.signalAt(context.clock().millis() + rebalanceInterval.toMillis(), 0,
                    id -> evaluate());
            }
        }

        private void onIdExpired(
            String key,
            String value)
        {
            final String pushId = key.substring(binding.idPrefix().length());
            final String claimKey = binding.claimPrefix() + pushId;

            binding.pushStore.lock(claimKey, pushLeaseTtl, (lockKey, token) ->
            {
                if (token != null)
                {
                    claim(pushId, claimKey, token, value);
                }
            });
        }

        private void claim(
            String pushId,
            String claimKey,
            String token,
            String expired)
        {
            final byte[] bytes = expired.getBytes(StandardCharsets.UTF_8);
            final JsonObject record = readValue(new UnsafeBufferEx(bytes), 0, bytes.length).asJsonObject();
            final String rewritten = Json.createObjectBuilder(record).add("affinity", affinity).build().toString();

            binding.pushStore.get(binding.gonePrefix() + pushId, (goneKey, gone) ->
            {
                if (gone == null)
                {
                    binding.pushStore.putIfAbsent(binding.idPrefix() + pushId, rewritten, pushLeaseTtl, existing ->
                    {
                        if (existing == null)
                        {
                            adopt(pushId, record, rewritten).enrol();
                        }

                        binding.pushStore.unlock(claimKey, token, unlocked -> {});
                    });
                }
                else
                {
                    binding.pushStore.unlock(claimKey, token, unlocked -> {});
                }
            });
        }

        private void offerPending()
        {
            if (expiry != null)
            {
                for (A2aCarrier carrier : List.copyOf(pendingOffers))
                {
                    if (carrier.binding == binding)
                    {
                        offer(carrier);
                        offered.add(carrier);
                        pendingOffers.remove(carrier);
                    }
                }
            }
        }

        private void offer(
            A2aCarrier carrier)
        {
            final A2aDataExFW dataEx = a2aDataExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(a2aTypeId)
                .pushOffer(o -> o.pushId(carrier.pushId).agent(carrier.agent)
                    .taskId(carrier.taskId != null ? carrier.taskId : "").resume(r -> r.set(carrier.resume)))
                .build();

            doData(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                context.supplyTraceId(), 0L, COMPLETE, 0L, 0, emptyBuffer, 0, 0, dataEx);
        }

        private void onEnd(
            EndFW end)
        {
            state = StreamState.closeInitial(state);
            doEnd(sender, originId, routedId, replyId, replySeq, replyAck, StreamState.closeReply(state), replyMax,
                end.traceId(), end.authorization());
            state = StreamState.closeReply(state);
            cleanup();
        }

        private void onAbort(
            AbortFW abort)
        {
            state = StreamState.closeInitial(state);
            doAbort(sender, originId, routedId, replyId, replySeq, replyAck, StreamState.closeReply(state), replyMax,
                abort.traceId(), abort.authorization());
            state = StreamState.closeReply(state);
            cleanup();
        }

        private void onWindow(
            WindowFW window)
        {
            replyAck = window.acknowledge();
            replyMax = window.maximum();
            state = StreamState.openReply(state);
        }

        private void onReset(
            ResetFW reset)
        {
            state = StreamState.closeReply(state);
            cleanup();
        }

        private void cleanup()
        {
            if (expiry != null)
            {
                try
                {
                    expiry.close();
                }
                catch (IOException ex)
                {
                    LangUtil.rethrowUnchecked(ex);
                }

                expiry = null;

                if (rebalanceId != NO_CANCEL_ID)
                {
                    signaler.cancel(rebalanceId);
                    rebalanceId = NO_CANCEL_ID;
                }

                offerFeeds.remove(this);

                if (onJoined != null)
                {
                    onJoined = this::leave;
                }
                else
                {
                    leave();
                }
                offered.stream()
                    .filter(carrier -> carrier.sink == null && carriers.get(carrier.pushId) == carrier)
                    .forEach(pendingOffers::add);
                offered.clear();
                feeds.detach(binding.id);
            }
        }
    }

    private final class A2aCallbackStream
    {
        private final MessageConsumer sender;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final long redirectedId;
        private final A2aClientBindingConfig binding;

        private int state;
        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private long replySeq;
        private long replyAck;
        private int replyMax;

        private String id;
        private String notificationToken;
        private long decodedOwner;
        private long decodedTimestamp;
        private UnsafeBufferEx beginExBuffer;
        private int contentLength;
        private int requestReceived;
        private int decodeSlot = NO_SLOT;

        A2aCallbackStream(
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long redirectedId,
            A2aClientBindingConfig binding)
        {
            this.sender = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.redirectedId = redirectedId;
            this.binding = binding;
        }

        void onMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onAbort(abort);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onReset(reset);
                break;
            default:
                break;
            }
        }

        private void onBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();

            state = StreamState.openingInitial(state);
            initialSeq = begin.sequence();
            initialAck = begin.acknowledge();
            initialMax = decodeMax;

            final OctetsFW extension = begin.extension();
            final byte[] copy = new byte[extension.sizeof()];
            extension.buffer().getBytes(extension.offset(), copy);
            this.beginExBuffer = new UnsafeBufferEx(copy);

            final HttpBeginExFW beginEx = httpBeginExRO.wrap(beginExBuffer, 0, beginExBuffer.capacity());
            final String[] path = new String[1];
            final String[] length = new String[1];
            final String[] token = new String[1];
            beginEx.headers().forEach(h ->
            {
                if (HTTP_HEADER_PATH.equals(h.name().asString()))
                {
                    path[0] = h.value().asString();
                }
                else if (HTTP_HEADER_CONTENT_LENGTH.equals(h.name().asString()))
                {
                    length[0] = h.value().asString();
                }
                else if (HTTP_HEADER_NOTIFICATION_TOKEN.equals(h.name().asString()))
                {
                    token[0] = h.value().asString();
                }
            });

            this.id = binding.pushIdOf(path[0]);
            this.contentLength = length[0] != null ? Integer.parseInt(length[0]) : -1;
            this.notificationToken = token[0];

            if (id == null)
            {
                doReject(traceId, authorization, STATUS_NOT_FOUND);
            }
            else
            {
                binding.pushStore.get(binding.idPrefix() + id,
                    (key, value) -> onRecord(traceId, authorization, value));
            }
        }

        private void onRecord(
            long traceId,
            long authorization,
            String value)
        {
            if (!StreamState.initialClosed(state))
            {
                if (value == null)
                {
                    binding.pushStore.get(binding.gonePrefix() + id,
                        (key, gone) -> onGone(traceId, authorization, gone != null));
                }
                else
                {
                    final byte[] record = value.getBytes(StandardCharsets.UTF_8);
                    final JsonObject pushRecord = readValue(new UnsafeBufferEx(record), 0, record.length).asJsonObject();
                    decodedOwner = pushRecord.getJsonNumber("affinity").longValue();

                    if (!authenticates(pushRecord.getString("tokenHash")))
                    {
                        doReject(traceId, authorization, STATUS_UNAUTHORIZED);
                    }
                    else if (contentLength < 0 || contentLength > decodeMax)
                    {
                        doReject(traceId, authorization, STATUS_PAYLOAD_TOO_LARGE);
                    }
                    else
                    {
                        doWindow(sender, originId, routedId, initialId, initialSeq, initialAck, state,
                            initialMax = decodeMax, traceId, authorization, 0L, 0);
                    }
                }
            }
        }

        private boolean authenticates(
            String tokenHash)
        {
            return notificationToken != null &&
                MessageDigest.isEqual(tokenHash.getBytes(StandardCharsets.UTF_8),
                    A2aPushScopedId.tokenHash(notificationToken).getBytes(StandardCharsets.UTF_8));
        }

        private void onGone(
            long traceId,
            long authorization,
            boolean gone)
        {
            doReject(traceId, authorization, gone ? STATUS_GONE : STATUS_NOT_FOUND);
        }

        private void onData(
            DataFW data)
        {
            final long traceId = data.traceId();
            final long authorization = data.authorization();

            initialSeq = data.sequence() + data.reserved();

            final OctetsFW payload = data.payload();
            if (payload != null && payload.sizeof() > 0)
            {
                if (decodeSlot == NO_SLOT)
                {
                    decodeSlot = decodePool.acquire(initialId);
                }

                if (decodeSlot == NO_SLOT)
                {
                    doReject(traceId, authorization, STATUS_SERVICE_UNAVAILABLE);
                }
                else
                {
                    decodePool.buffer(decodeSlot).putBytes(requestReceived, payload.buffer(), payload.offset(), payload.sizeof());
                    requestReceived += payload.sizeof();
                }
            }
        }

        private void onEnd(
            EndFW end)
        {
            final long traceId = end.traceId();
            final long authorization = end.authorization();

            state = StreamState.closeInitial(state);
            initialSeq = end.sequence();

            if (decodeSlot != NO_SLOT && requestReceived == contentLength)
            {
                onCallback(traceId, authorization);
            }
            else
            {
                doReject(traceId, authorization, STATUS_NOT_FOUND);
            }
        }

        private void onCallback(
            long traceId,
            long authorization)
        {
            final byte[] bytes = new byte[requestReceived];
            decodePool.buffer(decodeSlot).getBytes(0, bytes);
            final String payload = new String(bytes, StandardCharsets.UTF_8);
            final JsonObject status = statusOf(payload);

            decodedTimestamp = timestampOf(status);
            final boolean terminal = terminalOf(stateOf(status));
            final A2aCarrier carrier = carriers.get(id);

            if (decodedOwner != affinity && redirectedId == 0L)
            {
                retain(traceId, authorization, payload, terminal, () -> onRetainedRedirect(traceId, authorization));
            }
            else if (carrier != null && carrier.available())
            {
                carrier.onPush(traceId, authorization, decodePool.buffer(decodeSlot), 0, requestReceived, this);
            }
            else
            {
                retain(traceId, authorization, payload, terminal, () -> doResponse(traceId, authorization, STATUS_OK));
            }

            cleanupDecodeSlot();
        }

        private void onRetainedRedirect(
            long traceId,
            long authorization)
        {
            final HttpBeginExFW extension = httpBeginExRO.wrap(beginExBuffer, 0, beginExBuffer.capacity());
            doRedirect(sender, originId, routedId, initialId, initialSeq, initialAck,
                StreamState.closeInitial(StreamState.openingInitial(0)), traceId, authorization, decodedOwner, extension);
            state = StreamState.closeInitial(state);
        }

        private void retain(
            long traceId,
            long authorization,
            String payload,
            boolean terminal,
            Runnable completion)
        {
            final Runnable retained = terminal
                ? () -> binding.pushStore.put(binding.gonePrefix() + id, PUSH_GONE_TERMINAL, pushGoneTtl,
                    ignored -> completion.run())
                : completion;

            writeRetained(payload, terminal ? pushGoneTtl : StoreHandler.NO_EXPIRY, retained);
        }

        private void writeRetained(
            String payload,
            Duration ttl,
            Runnable completion)
        {
            final String key = binding.retPrefix() + id;
            final long timestamp = decodedTimestamp;

            binding.pushStore.get(key, (k, existing) ->
            {
                final String entry = Json.createObjectBuilder()
                    .add("ts", timestamp)
                    .add("payload", protectedOf(binding.pushProtection, payload))
                    .build()
                    .toString();

                if (existing == null)
                {
                    binding.pushStore.putIfAbsent(key, entry, ttl, raced ->
                    {
                        if (raced == null)
                        {
                            completion.run();
                        }
                        else
                        {
                            writeRetained(payload, ttl, completion);
                        }
                    });
                }
                else if (retainedTimestampOf(existing) <= timestamp)
                {
                    binding.pushStore.replace(key, existing, entry, ttl, replaced ->
                    {
                        if (replaced)
                        {
                            completion.run();
                        }
                        else
                        {
                            writeRetained(payload, ttl, completion);
                        }
                    });
                }
                else
                {
                    completion.run();
                }
            });
        }

        private void onAbort(
            AbortFW abort)
        {
            state = StreamState.closeInitial(state);
            cleanupDecodeSlot();
        }

        private void onWindow(
            WindowFW window)
        {
            replyAck = window.acknowledge();
            replyMax = window.maximum();
            state = StreamState.openReply(state);
        }

        private void onReset(
            ResetFW reset)
        {
            state = StreamState.closeReply(state);
            cleanupDecodeSlot();
        }

        void doAccepted(
            long traceId,
            long authorization)
        {
            doResponse(traceId, authorization, STATUS_ACCEPTED);

            if (redirectedId != 0L)
            {
                markConsumed(binding, id, decodedTimestamp, () -> {});
            }
        }

        private void doResponse(
            long traceId,
            long authorization,
            String status)
        {
            final HttpBeginExFW httpBeginEx = httpBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(status))
                .build();

            state = StreamState.openingReply(state);
            doBegin(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, affinity, httpBeginEx);

            state = StreamState.closeReply(state);
            doEnd(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization);
        }

        void doReject(
            long traceId,
            long authorization,
            String status)
        {
            if (!StreamState.replyClosed(state))
            {
                doWindow(sender, originId, routedId, initialId, initialSeq, initialAck, state,
                    initialMax, traceId, authorization, 0L, 0);
                doResponse(traceId, authorization, status);
            }

            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                doReset(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, null);
            }

            cleanupDecodeSlot();
        }

        private void cleanupDecodeSlot()
        {
            if (decodeSlot != NO_SLOT)
            {
                decodePool.release(decodeSlot);
                decodeSlot = NO_SLOT;
            }
        }
    }

    private final class A2aCardStream extends A2aStream implements A2aCardConsumer
    {
        private int cardSlot = NO_SLOT;
        private int cardSlotLimit;
        private int cardDelivered;

        A2aCardStream(
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long resolvedId,
            A2aClientBindingConfig binding)
        {
            super(sender, originId, routedId, initialId, resolvedId, binding);
        }

        @Override
        public String cardCredentials()
        {
            return credentials;
        }

        @Override
        void onAppBeginEx(
            long traceId,
            long authorization,
            A2aBeginExFW beginEx)
        {
            final String agent = beginEx.getAgentCard().agent().asString();

            if (binding.serverScheme == null)
            {
                doAppResetError(traceId, authorization, ERROR_CODE_NOT_FOUND, ERROR_MESSAGE_AGENT_NOT_FOUND);
            }
            else
            {
                doAppBegin(traceId, authorization);
                doAppWindow(traceId, authorization);

                fetchCard(this, binding, agent, resolvedId, traceId, authorization);
            }
        }

        @Override
        public void onCard(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            if (!StreamState.replyClosed(state))
            {
                cardSlot = encodePool.acquire(initialId);

                if (cardSlot == NO_SLOT)
                {
                    cleanupApp(traceId, authorization);
                }
                else
                {
                    encodePool.buffer(cardSlot).putBytes(0, buffer, offset, limit - offset);
                    cardSlotLimit = limit - offset;

                    flushCard(traceId, authorization);
                }
            }
        }

        @Override
        public void onCardRejected(
            long traceId,
            long authorization,
            int status,
            String challenge)
        {
            doAppRejected(traceId, authorization, status, challenge, ERROR_MESSAGE_AGENT_NOT_FOUND);
            doAppAbort(traceId, authorization);
        }

        @Override
        void onAppWindowed(
            long traceId,
            long authorization,
            long budgetId)
        {
            if (cardSlot != NO_SLOT)
            {
                flushCard(traceId, authorization);
            }
        }

        private void flushCard(
            long traceId,
            long authorization)
        {
            try
            {
                final MutableDirectBufferEx slotBuffer = encodePool.buffer(cardSlot);
                final A2aAgentCard card = cardParser.parse(slotBuffer, 0, cardSlotLimit);
                final JsonObject canonical = readValue(slotBuffer, 0, cardSlotLimit).asJsonObject();
                final byte[] unified = A2aCardRoles.inject(canonical, binding::rolesOf).toString()
                    .getBytes(StandardCharsets.UTF_8);
                translateBuffer.putBytes(0, unified);
                final int limit = unified.length;

                final int available = limit - cardDelivered;
                final int flags = (cardDelivered == 0 ? INIT : 0) | (replySlice(available) == available ? FIN : 0);

                cardDelivered = doAppData(traceId, authorization, flags, null, translateBuffer, cardDelivered, limit);

                if (cardDelivered == limit)
                {
                    cleanupCardSlot();
                    doAppEnd(traceId, authorization);
                }
            }
            catch (RuntimeException ex)
            {
                cleanupApp(traceId, authorization);
            }
        }

        @Override
        void cleanupApp(
            long traceId,
            long authorization)
        {
            cleanupCardSlot();
            super.cleanupApp(traceId, authorization);
        }

        private void cleanupCardSlot()
        {
            if (cardSlot != NO_SLOT)
            {
                encodePool.release(cardSlot);
                cardSlot = NO_SLOT;
                cardSlotLimit = 0;
            }
        }
    }

    private void fetchCard(
        A2aCardConsumer consumer,
        A2aClientBindingConfig binding,
        String agent,
        long routedId,
        long traceId,
        long authorization)
    {
        final String base = agent != null ? binding.serverPath + "/" + agent : "";
        final HttpCardStream card = new HttpCardStream(consumer, binding, binding.id, routedId,
            base + CARD_PATH_WELL_KNOWN);

        card.doEncodeRequestBegin(traceId, authorization, 0);
    }

    private String authorizationCallbackOf(
        A2aBeginExFW beginEx)
    {
        return switch (beginEx.kind())
        {
        case KIND_SEND_MESSAGE -> beginEx.sendMessage().authorizationCallback().asString();
        case KIND_SEND_STREAMING_MESSAGE -> beginEx.sendStreamingMessage().authorizationCallback().asString();
        default -> null;
        };
    }

    private String agentOf(
        A2aBeginExFW beginEx)
    {
        return switch (beginEx.kind())
        {
        case KIND_SEND_MESSAGE -> beginEx.sendMessage().agent().asString();
        case KIND_SEND_STREAMING_MESSAGE -> beginEx.sendStreamingMessage().agent().asString();
        case KIND_GET_TASK -> beginEx.getTask().agent().asString();
        case KIND_LIST_TASKS -> beginEx.listTasks().agent().asString();
        case KIND_CANCEL_TASK -> beginEx.cancelTask().agent().asString();
        case KIND_SUBSCRIBE_TO_TASK -> beginEx.subscribeToTask().agent().asString();
        case KIND_PUSH_NOTIFICATION -> beginEx.pushNotification().agent().asString();
        case KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG -> beginEx.createTaskPushNotificationConfig().agent().asString();
        case KIND_GET_TASK_PUSH_NOTIFICATION_CONFIG -> beginEx.getTaskPushNotificationConfig().agent().asString();
        case KIND_LIST_TASK_PUSH_NOTIFICATION_CONFIGS -> beginEx.listTaskPushNotificationConfigs().agent().asString();
        case KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG -> beginEx.deleteTaskPushNotificationConfig().agent().asString();
        case KIND_GET_EXTENDED_AGENT_CARD -> beginEx.getExtendedAgentCard().agent().asString();
        default -> null;
        };
    }

    private String configIdOf(
        A2aBeginExFW beginEx)
    {
        return switch (beginEx.kind())
        {
        case KIND_PUSH_NOTIFICATION -> beginEx.pushNotification().configId().asString();
        case KIND_SEND_MESSAGE -> beginEx.sendMessage().configId().asString();
        case KIND_SEND_STREAMING_MESSAGE -> beginEx.sendStreamingMessage().configId().asString();
        default -> null;
        };
    }

    private static String pushIdOf(
        A2aBeginExFW beginEx)
    {
        return beginEx.kind() == KIND_PUSH_NOTIFICATION ? beginEx.pushNotification().pushId().asString() : null;
    }

    private String extensionsOf(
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
        case KIND_PUSH_NOTIFICATION -> beginEx.pushNotification().extensions().asString();
        case KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG -> beginEx.createTaskPushNotificationConfig().extensions().asString();
        case KIND_GET_TASK_PUSH_NOTIFICATION_CONFIG -> beginEx.getTaskPushNotificationConfig().extensions().asString();
        case KIND_LIST_TASK_PUSH_NOTIFICATION_CONFIGS -> beginEx.listTaskPushNotificationConfigs().extensions().asString();
        case KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG -> beginEx.deleteTaskPushNotificationConfig().extensions().asString();
        case KIND_GET_EXTENDED_AGENT_CARD -> beginEx.getExtendedAgentCard().extensions().asString();
        default -> null;
        };
    }

    private int contentLengthOf(
        A2aBeginExFW beginEx)
    {
        return switch (beginEx.kind())
        {
        case KIND_SEND_MESSAGE -> beginEx.sendMessage().contentLength();
        case KIND_SEND_STREAMING_MESSAGE -> beginEx.sendStreamingMessage().contentLength();
        case KIND_GET_TASK -> beginEx.getTask().contentLength();
        case KIND_LIST_TASKS -> beginEx.listTasks().contentLength();
        case KIND_CANCEL_TASK -> beginEx.cancelTask().contentLength();
        case KIND_SUBSCRIBE_TO_TASK -> beginEx.subscribeToTask().contentLength();
        case KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG -> beginEx.createTaskPushNotificationConfig().contentLength();
        case KIND_GET_TASK_PUSH_NOTIFICATION_CONFIG -> beginEx.getTaskPushNotificationConfig().contentLength();
        case KIND_LIST_TASK_PUSH_NOTIFICATION_CONFIGS -> beginEx.listTaskPushNotificationConfigs().contentLength();
        case KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG -> beginEx.deleteTaskPushNotificationConfig().contentLength();
        default -> -1;
        };
    }

    private static A2aOperation operationOf(
        int kind)
    {
        return switch (kind)
        {
        case KIND_SEND_MESSAGE -> A2aOperation.SEND_MESSAGE;
        case KIND_SEND_STREAMING_MESSAGE -> A2aOperation.SEND_STREAMING_MESSAGE;
        case KIND_GET_TASK -> A2aOperation.GET_TASK;
        case KIND_LIST_TASKS -> A2aOperation.LIST_TASKS;
        case KIND_CANCEL_TASK -> A2aOperation.CANCEL_TASK;
        case KIND_SUBSCRIBE_TO_TASK -> A2aOperation.SUBSCRIBE_TO_TASK;
        case KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG -> A2aOperation.CREATE_TASK_PUSH_NOTIFICATION_CONFIG;
        case KIND_GET_TASK_PUSH_NOTIFICATION_CONFIG -> A2aOperation.GET_TASK_PUSH_NOTIFICATION_CONFIG;
        case KIND_LIST_TASK_PUSH_NOTIFICATION_CONFIGS -> A2aOperation.LIST_TASK_PUSH_NOTIFICATION_CONFIGS;
        case KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG -> A2aOperation.DELETE_TASK_PUSH_NOTIFICATION_CONFIG;
        default -> A2aOperation.GET_EXTENDED_AGENT_CARD;
        };
    }

    private static A2aRequestParams paramsOf(
        A2aBeginExFW beginEx)
    {
        return switch (beginEx.kind())
        {
        case KIND_GET_TASK -> new A2aRequestParams(beginEx.getTask().taskId().asString(), null);
        case KIND_CANCEL_TASK -> new A2aRequestParams(beginEx.cancelTask().taskId().asString(), null);
        case KIND_SUBSCRIBE_TO_TASK -> new A2aRequestParams(beginEx.subscribeToTask().taskId().asString(), null);
        case KIND_PUSH_NOTIFICATION -> new A2aRequestParams(beginEx.pushNotification().taskId().asString(), null);
        case KIND_GET_TASK_PUSH_NOTIFICATION_CONFIG ->
            new A2aRequestParams(beginEx.getTaskPushNotificationConfig().taskId().asString(), null);
        case KIND_LIST_TASK_PUSH_NOTIFICATION_CONFIGS ->
            new A2aRequestParams(beginEx.listTaskPushNotificationConfigs().taskId().asString(), null);
        case KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG ->
            new A2aRequestParams(beginEx.deleteTaskPushNotificationConfig().taskId().asString(), null);
        default -> new A2aRequestParams(null, null);
        };
    }

    private static boolean messageOf(
        int kind)
    {
        return kind == KIND_SEND_MESSAGE || kind == KIND_SEND_STREAMING_MESSAGE;
    }

    private static JsonObject withInlinePush(
        JsonObject body,
        JsonObject callbackConfig)
    {
        final JsonObjectBuilder configuration = body.get("configuration") instanceof JsonObject existing
            ? Json.createObjectBuilder(existing)
            : Json.createObjectBuilder();

        configuration.add(INLINE_PUSH_CONFIG_NAME, callbackConfig);

        return Json.createObjectBuilder(body).add("configuration", configuration).build();
    }

    private static JsonObject requestParamsOf(
        A2aOperation operation,
        A2aRequestParams request,
        String tenant)
    {
        final JsonObjectBuilder builder = Json.createObjectBuilder();

        if (tenant != null && !(request.body() instanceof JsonObject body && body.containsKey("tenant")))
        {
            builder.add("tenant", tenant);
        }

        if (operation != A2aOperation.GET_EXTENDED_AGENT_CARD && request.body() instanceof JsonObject body)
        {
            body.forEach(builder::add);
        }

        return operation == A2aOperation.GET_EXTENDED_AGENT_CARD && tenant == null ? null : builder.build();
    }

    private static boolean pushOf(
        int kind)
    {
        return kind == KIND_PUSH_NOTIFICATION;
    }

    private static boolean pushConfigOf(
        int kind)
    {
        return kind == KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG || kind == KIND_GET_TASK_PUSH_NOTIFICATION_CONFIG ||
            kind == KIND_LIST_TASK_PUSH_NOTIFICATION_CONFIGS || kind == KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG;
    }

    private static void markConsumed(
        A2aClientBindingConfig binding,
        String id,
        long timestamp,
        Runnable completion)
    {
        final String key = binding.retPrefix() + id;

        binding.pushStore.get(key, (k, existing) ->
        {
            if (existing != null && timestamp != 0L && retainedTimestampOf(existing) <= timestamp)
            {
                binding.pushStore.replace(key, existing, Json.createObjectBuilder().add("ts", timestamp).build().toString(),
                    StoreHandler.NO_EXPIRY, ignored -> completion.run());
            }
            else
            {
                completion.run();
            }
        });
    }

    private static JsonObject statusOf(
        String payload)
    {
        JsonObject status = null;

        try
        {
            final byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
            final JsonObject event = readValue(new UnsafeBufferEx(bytes), 0, bytes.length).asJsonObject();
            final JsonValue update = event.values().stream().findFirst().orElse(null);
            status = update != null && update.getValueType() == JsonValue.ValueType.OBJECT
                ? update.asJsonObject().getJsonObject("status")
                : null;
        }
        catch (JsonException ex)
        {
            status = null;
        }

        return status;
    }

    private long timestampOf(
        JsonObject status)
    {
        long timestamp = context.clock().millis();

        if (status != null && status.containsKey("timestamp"))
        {
            timestamp = Instant.parse(status.getString("timestamp")).toEpochMilli();
        }

        return timestamp;
    }

    private static String stateOf(
        JsonObject status)
    {
        final String state = status != null ? status.getString("state", null) : null;

        return state != null && state.startsWith("TASK_STATE_") ? state.substring("TASK_STATE_".length()) : state;
    }

    private static String protectedOf(
        A2aPushProtectionHandler protection,
        String payload)
    {
        return protection != null ? protection.protect(payload) : payload;
    }

    private static String revealedOf(
        A2aPushProtectionHandler protection,
        String payload)
    {
        return protection != null ? protection.reveal(payload) : payload;
    }

    private static long retainedTimestampOf(
        String entry)
    {
        final byte[] bytes = entry.getBytes(StandardCharsets.UTF_8);

        return readValue(new UnsafeBufferEx(bytes), 0, bytes.length).asJsonObject().getJsonNumber("ts").longValue();
    }

    private static boolean terminalOf(
        String state)
    {
        return "COMPLETED".equals(state) || "FAILED".equals(state) || "CANCELED".equals(state) || "REJECTED".equals(state);
    }

    private static JsonValue readValue(
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final byte[] json = new byte[limit - offset];
        buffer.getBytes(offset, json);
        return Json.createReader(new ByteArrayInputStream(json)).readValue();
    }

    private static String reasonOf(
        int status)
    {
        return switch (status)
        {
        case 400 -> "Bad Request";
        case 401 -> "Unauthorized";
        case 403 -> "Forbidden";
        case 404 -> "Not Found";
        case 405 -> "Method Not Allowed";
        case 408 -> "Request Timeout";
        case 409 -> "Conflict";
        case 413 -> "Payload Too Large";
        case 429 -> "Too Many Requests";
        case 500 -> "Internal Server Error";
        case 502 -> ERROR_MESSAGE_BAD_GATEWAY;
        case 503 -> "Service Unavailable";
        case 504 -> "Gateway Timeout";
        default -> "Error";
        };
    }

    private abstract class HttpStream
    {
        protected final long originId;
        protected final long routedId;
        protected final long initialId;
        protected final long replyId;

        protected MessageConsumer net;
        protected int state;

        protected long initialSeq;
        protected long initialAck;
        protected int initialMax;

        protected long replySeq;
        protected long replyAck;
        protected int replyMax;

        protected int encodeSlot = NO_SLOT;
        protected int encodeSlotOffset;
        protected long encodeSlotTraceId;
        protected long encodeSlotAuthorization;

        protected int decodeSlot = NO_SLOT;
        protected int decodeSlotOffset;
        protected int decodeSlotReserved;

        protected HttpResponseDecoder decoder = decodeIgnore;
        protected JsonParserEx decodableJson;
        protected int decodedParserProgress;
        protected int decodedResultProgress;
        protected int decodedSkipDepth;
        protected HttpResponseDecoder decodedSkipThen;
        protected HttpResponseDecoder decodedMessageThen = decodeIgnore;
        protected String decodedMessageId;
        protected String decodedMessageTaskId;
        protected String decodedMessageContextId;

        HttpStream(
            long originId,
            long routedId)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.replyMax = decodeMax;
        }

        abstract void doEncodeRequestBegin(
            long traceId,
            long authorization,
            int contentLength);

        abstract void onNetAccepted(
            long traceId,
            long authorization,
            String extensions);

        abstract void onNetRejected(
            long traceId,
            long authorization,
            int status,
            String challenge);

        abstract void onNetCompleted(
            long traceId,
            long authorization);

        abstract void onNetAborted(
            long traceId,
            long authorization);

        abstract void onNetResetted(
            long traceId,
            long authorization);

        abstract void onDecodeParseError(
            long traceId,
            long authorization);

        void onNetEnded(
            long traceId,
            long authorization)
        {
        }

        int onDecodeResponseResult(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit,
            boolean endOfInput)
        {
            return limit;
        }

        boolean peeksMessage()
        {
            return false;
        }

        void onDecodeResponseError(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            onDecodeParseError(traceId, authorization);
        }

        final void onNetMessage(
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
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();

            assert acknowledge <= sequence;

            state = StreamState.openingReply(state);
            replySeq = sequence;
            replyAck = acknowledge;
            replyMax = decodeMax;

            assert replyAck <= replySeq;

            final OctetsFW ext = begin.extension();
            final HttpBeginExFW httpBeginEx = httpBeginExRO.tryWrap(ext.buffer(), ext.offset(), ext.limit());
            String status = null;
            String challenge = null;
            String extensions = null;
            if (httpBeginEx != null)
            {
                status = headerOf(httpBeginEx, HTTP_HEADER_STATUS);
                extensions = headerOf(httpBeginEx, HTTP_HEADER_A2A_EXTENSIONS);
                challenge = headerOf(httpBeginEx, HTTP_HEADER_WWW_AUTHENTICATE);

                if (CONTENT_TYPE_EVENT_STREAM.equals(headerOf(httpBeginEx, HTTP_HEADER_CONTENT_TYPE)))
                {
                    decoder = decodeEvent;
                    decodedMessageThen = decodeEvent;
                }
            }

            if (status != null && status.startsWith(STATUS_SUCCESSFUL_PREFIX))
            {
                onNetAccepted(traceId, authorization, extensions);
                flushNetWindow(traceId, authorization, 0L);
            }
            else
            {
                onNetRejected(traceId, authorization, status != null ? Integer.parseInt(status) : 0, challenge);
            }
        }

        private void onNetData(
            DataFW data)
        {
            final long traceId = data.traceId();
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long authorization = data.authorization();
            final long budgetId = data.budgetId();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge <= replyAck;

            replySeq = sequence + data.reserved();

            assert replyAck <= replySeq;

            if (replySeq > replyAck + decodeMax)
            {
                cleanupNet(traceId, authorization);
            }
            else
            {
                final OctetsFW payload = data.payload() != null ? data.payload() : EMPTY_OCTETS;
                int reserved = data.reserved();
                DirectBufferEx buffer = payload.buffer();
                int offset = payload.offset();
                int limit = payload.limit();

                if (decodeSlot != NO_SLOT)
                {
                    final MutableDirectBufferEx slotBuffer = decodePool.buffer(decodeSlot);
                    slotBuffer.putBytes(decodeSlotOffset, payload.buffer(), payload.offset(), payload.sizeof());
                    decodeSlotOffset += payload.sizeof();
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

                if (decodedMessageThen == decodeEvent && hasFin(data.flags()))
                {
                    onEventEnd(traceId, authorization);
                }
            }
        }

        private void onEventEnd(
            long traceId,
            long authorization)
        {
            if (decoder != decodeEvent && decoder != decodeIgnore && decodeSlot == NO_SLOT)
            {
                onDecodeParseError(traceId, authorization);
            }
        }

        final void decodeNet(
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
            HttpResponseDecoder previous = null;
            int progress = offset;
            while (progress <= limit && previous != decoder)
            {
                previous = decoder;
                progress = decoder.decode(this, traceId, authorization, budgetId, reserved, buffer, offset, progress, limit);
            }

            decodedParserProgress += progress - offset;

            if (progress < limit)
            {
                if (decodeSlot == NO_SLOT)
                {
                    decodeSlot = decodePool.acquire(replyId);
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

            if (StreamState.replyClosing(state) &&
                decodeSlot == NO_SLOT &&
                !StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                onNetCompleted(traceId, authorization);
            }
        }

        private void onNetEnd(
            EndFW end)
        {
            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();
            final long traceId = end.traceId();
            final long authorization = end.authorization();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge <= replyAck;

            replySeq = sequence;
            state = StreamState.closingReply(state);

            assert replyAck <= replySeq;

            onNetEnded(traceId, authorization);

            if (decodeSlot == NO_SLOT && !StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                onNetCompleted(traceId, authorization);
            }
        }

        private void onNetFlush(
            FlushFW flush)
        {
            final long traceId = flush.traceId();
            final long authorization = flush.authorization();
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge <= replyAck;

            replySeq = sequence + flush.reserved();
            replyAck = replySeq;

            assert replyAck <= replySeq;
            doNetWindow(traceId, authorization, 0L, 0);
        }

        private void onNetAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();
            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence;
            state = StreamState.closeReply(state);

            assert replyAck <= replySeq;

            cleanupDecodeSlot();
            onNetAborted(traceId, authorization);
        }

        private void onNetWindow(
            WindowFW window)
        {
            final long traceId = window.traceId();
            final long authorization = window.authorization();
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();

            assert acknowledge <= sequence;
            assert sequence <= initialSeq;
            assert acknowledge >= initialAck;
            assert maximum + acknowledge >= initialMax + initialAck;

            state = StreamState.openInitial(state);
            initialAck = acknowledge;
            initialMax = maximum;

            assert initialAck <= initialSeq;

            if (encodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx encodeBuffer = encodePool.buffer(encodeSlot);
                final int limit = encodeSlotOffset;
                final long slotTraceId = encodeSlotTraceId;
                final long slotAuthorization = encodeSlotAuthorization;

                encodeSlotOffset = 0;
                encodeNet(slotTraceId, slotAuthorization, encodeBuffer, 0, limit);
            }

            onNetWindowed(traceId, authorization);
        }

        void onNetWindowed(
            long traceId,
            long authorization)
        {
        }

        private void onNetReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final long authorization = reset.authorization();
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();

            assert acknowledge <= sequence;
            assert acknowledge <= initialAck;

            initialAck = acknowledge;
            state = StreamState.closeInitial(state);

            assert initialAck <= initialSeq;

            cleanupEncodeSlot();
            onNetResetted(traceId, authorization);
        }

        private void flushNetWindow(
            long traceId,
            long authorization,
            long budgetId)
        {
            if (net != null)
            {
                final long replyAckMax = Math.max(replySeq - decodeSlotReserved, replyAck);
                if (replyAckMax > replyAck || !StreamState.replyOpened(state))
                {
                    replyAck = replyAckMax;

                    assert replyAck <= replySeq;

                    doNetWindow(traceId, authorization, budgetId, 0);
                }
            }
        }

        private void doNetWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding)
        {
            state = StreamState.openReply(state);

            doWindow(net, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, padding, FRAMING_CAPABILITIES_MASK);
        }

        protected final void doNetBegin(
            long traceId,
            long authorization,
            HttpBeginExFW httpBeginEx)
        {
            state = StreamState.openingInitial(state);

            net = newStream(this::onNetMessage,
                originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, 0L, affinity, httpBeginEx);

            assert net != null;
        }

        final void doEncodeRequestData(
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
                encodeSlotAuthorization = authorization;

                buffer = encodeBuffer;
                offset = 0;
                limit = encodeSlotOffset;
            }

            encodeNet(traceId, authorization, buffer, offset, limit);
        }

        final void doEncodeRequestEnd(
            long traceId,
            long authorization)
        {
            if (net != null)
            {
                state = StreamState.closingInitial(state);

                if (!StreamState.initialClosed(state) &&
                    encodeSlot == NO_SLOT)
                {
                    state = StreamState.closeInitial(state);
                    doEnd(net, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, authorization);

                    cleanupEncodeSlot();
                }
            }
        }

        final void doNetAbort(
            long traceId,
            long authorization)
        {
            if (net != null && !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                state = StreamState.abortingInitial(state);
                doAbort(net, originId, routedId, initialId, 0L, 0L, state, 0, traceId, authorization);

                cleanupEncodeSlot();
            }
        }

        final void doNetReset(
            long traceId,
            long authorization)
        {
            if (net != null && !StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                doReset(net, originId, routedId, replyId, 0L, 0L, state, 0, traceId, authorization, null);

                cleanupDecodeSlot();
            }
        }

        private void encodeNet(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            final int maxLength = limit - offset;
            final int initialWin = initialMax - (int) (initialSeq - initialAck);
            final int length = Math.max(Math.min(initialWin, maxLength), 0);

            if (length > 0)
            {
                doData(net, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, COMPLETE, 0L, length, buffer, offset, length, null);

                initialSeq += length;
            }

            final int remaining = maxLength - length;
            if (remaining > 0)
            {
                if (encodeSlot == NO_SLOT)
                {
                    encodeSlot = encodePool.acquire(initialId);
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
                    encodeSlotTraceId = traceId;
                    encodeSlotAuthorization = authorization;
                }
            }
            else
            {
                cleanupEncodeSlot();

                if (StreamState.initialClosing(state))
                {
                    doEncodeRequestEnd(traceId, authorization);
                }
            }
        }

        final void cleanupEncodeSlot()
        {
            if (encodeSlot != NO_SLOT)
            {
                encodePool.release(encodeSlot);
                encodeSlot = NO_SLOT;
                encodeSlotOffset = 0;
                encodeSlotTraceId = 0;
                encodeSlotAuthorization = 0;
            }
        }

        final void cleanupDecodeSlot()
        {
            if (decodeSlot != NO_SLOT)
            {
                decodePool.release(decodeSlot);
                decodeSlot = NO_SLOT;
                decodeSlotOffset = 0;
                decodeSlotReserved = 0;
            }
        }

        final void cleanupNet(
            long traceId,
            long authorization)
        {
            doNetAbort(traceId, authorization);
            doNetReset(traceId, authorization);
            onNetAborted(traceId, authorization);
        }
    }

    private final class HttpCallStream extends HttpStream
    {
        private final A2aCallStream call;
        private final A2aAgentInterface selected;

        private int resultDelivered;

        HttpCallStream(
            A2aCallStream call,
            A2aAgentInterface selected)
        {
            super(call.binding.id, call.resolvedId);
            this.call = call;
            this.selected = selected;
            this.decoder = decodeJsonRpc;
        }

        @Override
        void doEncodeRequestBegin(
            long traceId,
            long authorization,
            int contentLength)
        {
            final String accept = call.operation.streaming() ? CONTENT_TYPE_EVENT_STREAM : CONTENT_TYPE_JSON;
            final String extensions = call.extensions;
            final String authorizationHeader = call.authorizationHeader();
            final String length = Integer.toString(contentLength);

            final HttpBeginExFW.Builder builder = httpBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(HTTP_HEADER_METHOD).value(HTTP_METHOD_POST))
                .headersItem(h -> h.name(HTTP_HEADER_SCHEME).value(selected.scheme()))
                .headersItem(h -> h.name(HTTP_HEADER_AUTHORITY).value(selected.authority()))
                .headersItem(h -> h.name(HTTP_HEADER_PATH).value(selected.path()))
                .headersItem(h -> h.name(HTTP_HEADER_CONTENT_TYPE).value(CONTENT_TYPE_JSON))
                .headersItem(h -> h.name(HTTP_HEADER_ACCEPT).value(accept))
                .headersItem(h -> h.name(HTTP_HEADER_A2A_VERSION).value(VERSION_CANONICAL));

            if (extensions != null)
            {
                builder.headersItem(h -> h.name(HTTP_HEADER_A2A_EXTENSIONS).value(extensions));
            }

            if (authorizationHeader != null)
            {
                builder.headersItem(h -> h.name(HTTP_HEADER_AUTHORIZATION).value(authorizationHeader));
            }

            doNetBegin(traceId, authorization,
                builder.headersItem(h -> h.name(HTTP_HEADER_CONTENT_LENGTH).value(length)).build());
        }

        @Override
        void onNetAccepted(
            long traceId,
            long authorization,
            String extensions)
        {
            call.onNetBegin(traceId, authorization, extensions);
        }

        @Override
        void onNetRejected(
            long traceId,
            long authorization,
            int status,
            String challenge)
        {
            call.onNetRejected(traceId, authorization, status, challenge);
            doNetReset(traceId, authorization);
        }

        @Override
        void onNetCompleted(
            long traceId,
            long authorization)
        {
            call.onNetEnd(traceId, authorization);
        }

        @Override
        void onNetAborted(
            long traceId,
            long authorization)
        {
            call.onNetAbort(traceId, authorization);
        }

        @Override
        void onNetResetted(
            long traceId,
            long authorization)
        {
            call.onNetReset(traceId, authorization);
        }

        @Override
        void onNetWindowed(
            long traceId,
            long authorization)
        {
            call.flushAppWindow(traceId, authorization);
        }

        @Override
        void onDecodeParseError(
            long traceId,
            long authorization)
        {
            decoder = decodeIgnore;
            call.cleanupApp(traceId, authorization);
        }

        @Override
        int onDecodeResponseResult(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit,
            boolean endOfInput)
        {
            return decoder == decodeJsonRpcResultStream
                ? decodeResultStream(this, traceId, authorization, buffer, offset, limit, endOfInput)
                : decodeResultBuffer(this, traceId, authorization, buffer, offset, limit, endOfInput);
        }

        @Override
        boolean peeksMessage()
        {
            final int kind = call.kind;

            return kind == KIND_SEND_MESSAGE || kind == KIND_SEND_STREAMING_MESSAGE || kind == KIND_SUBSCRIBE_TO_TASK;
        }

        @Override
        void onDecodeResponseError(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            final ErrorDetail error = errorOf(buffer, offset, limit);

            call.doAppResetError(traceId, authorization, error.code(), error.message());
            doNetReset(traceId, authorization);
        }
    }

    private String rosterKeyOf(
        A2aClientBindingConfig binding)
    {
        return CLIENT_NODE_KEY_PREFIX + binding.qname + KEY_SEPARATOR + instanceId + KEY_SEPARATOR + context.index();
    }

    private boolean rosterMaintained(
        A2aClientBindingConfig binding)
    {
        return offerFeeds.stream().anyMatch(feed -> feed.binding == binding);
    }

    private void updateRoster(
        StoreHandler store,
        String key,
        UnaryOperator<JsonArray> change,
        Runnable completed)
    {
        store.get(key, (k, value) ->
        {
            final JsonArray current = rosterOf(value);
            final JsonArray next = change.apply(current);

            if (next.equals(current))
            {
                completed.run();
            }
            else if (value == null)
            {
                store.putIfAbsent(key, next.toString(), StoreHandler.NO_EXPIRY, existing ->
                {
                    if (existing == null)
                    {
                        completed.run();
                    }
                    else
                    {
                        updateRoster(store, key, change, completed);
                    }
                });
            }
            else
            {
                store.replace(key, value, next.toString(), StoreHandler.NO_EXPIRY, replaced ->
                {
                    if (replaced)
                    {
                        completed.run();
                    }
                    else
                    {
                        updateRoster(store, key, change, completed);
                    }
                });
            }
        });
    }

    private static JsonArray rosterOf(
        String value)
    {
        JsonArray array = JsonValue.EMPTY_JSON_ARRAY;

        if (value != null)
        {
            final byte[] bytes = value.getBytes(StandardCharsets.UTF_8);

            array = readValue(new UnsafeBufferEx(bytes), 0, bytes.length).asJsonArray();
        }

        return array;
    }

    private static UnaryOperator<JsonArray> enrolling(
        List<String> ids)
    {
        return roster ->
        {
            final JsonArrayBuilder next = Json.createArrayBuilder(roster);

            ids.stream().filter(id -> !roster.contains(Json.createValue(id))).forEach(next::add);

            return next.build();
        };
    }

    private static UnaryOperator<JsonArray> withdrawing(
        String id)
    {
        return roster ->
        {
            final JsonArrayBuilder next = Json.createArrayBuilder();

            roster.stream().filter(item -> !Json.createValue(id).equals(item)).forEach(next::add);

            return next.build();
        };
    }

    private record A2aAgentRequest(
        long resolvedId,
        A2aAgentInterface selected,
        String extensions,
        String authorization)
    {
    }

    private final class A2aCarrier
    {
        private final A2aClientBindingConfig binding;
        private final A2aAgentRequest request;
        private final String agent;
        private final String pushId;
        private final String pushToken;
        private final String tokenHash;
        private final byte[] resume;

        private String taskId;
        private String intentRecord;
        private String registeredRecord;
        private A2aCallStream sink;
        private long leaseId = NO_CANCEL_ID;
        private long intentId = NO_CANCEL_ID;

        A2aCarrier(
            A2aCallStream sink,
            String taskId,
            byte[] resume)
        {
            this.sink = sink;
            this.resume = resume;
            this.binding = sink.binding;
            this.request = new A2aAgentRequest(sink.resolvedId, sink.selected, sink.extensions, sink.authorizationHeader());
            this.agent = sink.agent;
            this.taskId = taskId;
            this.pushId = A2aPushScopedId.pushId(binding.identity(sink.authorization), sink.configId);
            this.pushToken = supplyPushId.get();
            this.tokenHash = A2aPushScopedId.tokenHash(pushToken);
        }

        A2aCarrier(
            A2aClientBindingConfig binding,
            String pushId,
            JsonObject record,
            String registeredRecord)
        {
            this.binding = binding;
            this.request = null;
            this.pushId = pushId;
            this.pushToken = null;
            this.agent = record.getString("agent", "");
            this.taskId = record.getString("taskId", null);
            this.tokenHash = record.getString("tokenHash");
            this.resume = record.containsKey("resume")
                ? Base64.getDecoder().decode(record.getString("resume"))
                : NO_RESUME;
            this.registeredRecord = registeredRecord;
        }

        void doIntent(
            long traceId,
            long authorization,
            Runnable written)
        {
            intentRecord = pushRecord();
            binding.pushStore.put(binding.idPrefix() + pushId, intentRecord, pushLeaseTtl, StoreHandler.Expiration.UNTRACKED,
                ignored ->
                {
                    scheduleIntentKeepAlive();
                    written.run();
                });
        }

        JsonObject callbackConfig()
        {
            return Json.createObjectBuilder()
                .add("id", pushId)
                .add("url", binding.pushUrl + "/" + pushId)
                .add("token", pushToken)
                .build();
        }

        void bind(
            long traceId,
            long authorization,
            String boundTaskId)
        {
            if (taskId == null && boundTaskId != null && !boundTaskId.isEmpty())
            {
                taskId = boundTaskId;
                cancelIntentKeepAlive();
                doRequest(traceId, authorization, A2aOperation.LIST_TASK_PUSH_NOTIFICATION_CONFIGS,
                    Json.createObjectBuilder().add("taskId", taskId).build(), new PushRegistration()
                    {
                        private String listed;

                        @Override
                        public void onResult(
                            String result)
                        {
                            listed = result;
                        }

                        @Override
                        public void onSettled(
                            long traceId,
                            long authorization,
                            ErrorDetail failure)
                        {
                            if (failure == null && listedWith(listed))
                            {
                                onRegistration(traceId, authorization, null);
                            }
                            else
                            {
                                doCreate(traceId, authorization);
                            }
                        }
                    });
            }
        }

        void abandon()
        {
            if (taskId == null)
            {
                cancelIntentKeepAlive();
                binding.pushStore.delete(binding.idPrefix() + pushId, ignored -> {});
            }
        }

        private boolean listedWith(
            String result)
        {
            boolean found = false;

            if (result != null)
            {
                final byte[] bytes = result.getBytes(StandardCharsets.UTF_8);
                final JsonValue configs = readValue(new UnsafeBufferEx(bytes), 0, bytes.length).asJsonObject().get("configs");

                if (configs instanceof JsonArray array)
                {
                    for (JsonValue config : array)
                    {
                        found |= config instanceof JsonObject entry && pushId.equals(entry.getString("id", null));
                    }
                }
            }

            return found;
        }

        void doRegister(
            long traceId,
            long authorization)
        {
            intentRecord = pushRecord();
            binding.pushStore.put(binding.idPrefix() + pushId, intentRecord, pushLeaseTtl, StoreHandler.Expiration.UNTRACKED,
                ignored ->
                {
                    if (sink != null && StreamState.initialClosed(sink.state))
                    {
                        delete(traceId, authorization);
                    }
                    else
                    {
                        scheduleIntentKeepAlive();
                        doCreate(traceId, authorization);
                    }
                });
        }

        private void delete(
            long traceId,
            long authorization)
        {
            final A2aCarrier recovered = carriers.remove(pushId);

            if (recovered != null)
            {
                recovered.release(traceId, authorization);
            }

            releaseRecords();
            doRequest(traceId, authorization, A2aOperation.DELETE_TASK_PUSH_NOTIFICATION_CONFIG,
                Json.createObjectBuilder().add("taskId", taskId).add("id", pushId).build(), null);

            if (sink != null && pushOf(sink.kind))
            {
                sink.onCarrierDeleted(traceId, authorization);
            }
        }

        private void release(
            long traceId,
            long authorization)
        {
            retractOffer();
            unenrol();

            if (leaseId != NO_CANCEL_ID)
            {
                signaler.cancel(leaseId);
                leaseId = NO_CANCEL_ID;
            }

            if (sink != null)
            {
                sink.doAppEnd(traceId, authorization);
            }
        }

        private void releaseRecords()
        {
            binding.pushStore.delete(binding.idPrefix() + pushId, ignored -> {});
            binding.pushStore.delete(binding.retPrefix() + pushId, ignored -> {});
            binding.pushStore.put(binding.gonePrefix() + pushId, PUSH_GONE_TERMINAL, pushGoneTtl, ignored -> {});
        }

        private void doCreate(
            long traceId,
            long authorization)
        {
            final JsonObject config = Json.createObjectBuilder()
                .add("url", binding.pushUrl + "/" + pushId)
                .add("token", pushToken)
                .build();
            final JsonObject registration = Json.createObjectBuilder()
                .add("taskId", taskId)
                .add("configId", pushId)
                .add("config", config)
                .build();

            doRequest(traceId, authorization, A2aOperation.CREATE_TASK_PUSH_NOTIFICATION_CONFIG, registration,
                this::onRegistration);
        }

        boolean available()
        {
            return sink != null && !sink.busy();
        }

        void attach(
            A2aCallStream attached,
            long traceId,
            long authorization)
        {
            final A2aCallStream previous = sink;

            sink = attached;
            retractOffer();

            if (previous != null && previous != attached && !messageOf(previous.kind))
            {
                previous.cleanupApp(traceId, authorization);
            }
        }

        boolean active()
        {
            return carriers.get(pushId) == this;
        }

        void detach(
            A2aCallStream detached)
        {
            if (sink == detached)
            {
                sink = null;

                if (pushOf(detached.kind) && active())
                {
                    pendingOffers.add(this);
                    offerFeeds.forEach(feed -> feed.offerPending());
                }
            }
        }

        private void enrol()
        {
            if (rosterMaintained(binding))
            {
                updateRoster(binding.pushStore, rosterKeyOf(binding), enrolling(List.of(pushId)), () -> {});
            }
        }

        private void unenrol()
        {
            if (rosterMaintained(binding))
            {
                updateRoster(binding.pushStore, rosterKeyOf(binding), withdrawing(pushId), () -> {});
            }
        }

        private void retractOffer()
        {
            pendingOffers.remove(this);
            offerFeeds.forEach(feed -> feed.offered.remove(this));
        }

        void onPush(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit,
            A2aCallbackStream callback)
        {
            sink.onPush(traceId, authorization, buffer, offset, limit, callback);
        }

        void close(
            long traceId,
            long authorization)
        {
            if (carriers.remove(pushId, this))
            {
                retractOffer();
                unenrol();
                signaler.cancel(leaseId);
                leaseId = NO_CANCEL_ID;
                releaseRecords();
                doRequest(traceId, authorization, A2aOperation.DELETE_TASK_PUSH_NOTIFICATION_CONFIG,
                    Json.createObjectBuilder().add("taskId", taskId).add("id", pushId).build(), null);
            }
        }

        private void doRequest(
            long traceId,
            long authorization,
            A2aOperation operation,
            JsonObject params,
            PushRegistration registration)
        {
            if (request != null)
            {
                requestEncoder.wrap(codecBuffer, 0).method(operation.method());
                requestEncoder.params().raw(requestParamsOf(operation, new A2aRequestParams(null, params),
                    request.selected().tenant).toString());
                requestEncoder.end();

                new HttpPushStream(binding.id, request.resolvedId(), request.selected(), request.extensions(),
                    request.authorization(), registration)
                    .doEncodeRequest(traceId, authorization, codecBuffer, requestEncoder.limit());
            }
        }

        private void onRegistration(
            long traceId,
            long authorization,
            ErrorDetail failure)
        {
            if (failure != null)
            {
                cancelIntentKeepAlive();

                if (messageOf(sink.kind))
                {
                    delete(traceId, authorization);
                }
                else
                {
                    binding.pushStore.delete(binding.idPrefix() + pushId, ignored -> {});
                    sink.onCarrierFailed(traceId, authorization, failure);
                }
            }
            else
            {
                cancelIntentKeepAlive();
                registeredRecord = pushRecord();
                binding.pushStore.replace(binding.idPrefix() + pushId, intentRecord, registeredRecord, pushLeaseTtl, replaced ->
                {
                    if (replaced)
                    {
                        onRegistered(traceId, authorization);
                    }
                    else
                    {
                        onIntentLost(traceId, authorization);
                    }
                });
            }
        }

        private void onIntentLost(
            long traceId,
            long authorization)
        {
            if (sink != null)
            {
                sink.onCarrierFailed(traceId, authorization, new ErrorDetail(ERROR_CODE_BAD_GATEWAY, ERROR_MESSAGE_BAD_GATEWAY));
            }

            doRequest(traceId, authorization, A2aOperation.DELETE_TASK_PUSH_NOTIFICATION_CONFIG,
                Json.createObjectBuilder().add("taskId", taskId).add("id", pushId).build(), null);
        }

        private void scheduleIntentKeepAlive()
        {
            intentId = signaler.signalAt(context.clock().millis() + pushLeaseTtl.toMillis() / 2, 0,
                id -> onIntentKeepAlive());
        }

        private void onIntentKeepAlive()
        {
            binding.pushStore.put(binding.idPrefix() + pushId, pushRecord(), pushLeaseTtl, StoreHandler.Expiration.UNTRACKED,
                ignored -> {});
            scheduleIntentKeepAlive();
        }

        private void cancelIntentKeepAlive()
        {
            if (intentId != NO_CANCEL_ID)
            {
                signaler.cancel(intentId);
                intentId = NO_CANCEL_ID;
            }
        }

        private String pushRecord()
        {
            final JsonObjectBuilder record = Json.createObjectBuilder().add("agent", agent != null ? agent : "");

            if (taskId != null)
            {
                record.add("taskId", taskId);
            }

            record.add("tokenHash", tokenHash);

            if (resume.length > 0)
            {
                record.add("resume", Base64.getEncoder().encodeToString(resume));
            }

            return record
                .add("affinity", affinity)
                .build()
                .toString();
        }

        private void onRegistered(
            long traceId,
            long authorization)
        {
            carriers.put(pushId, this);
            enrol();
            scheduleLeaseRefresh(traceId, authorization);

            if (sink != null && pushOf(sink.kind))
            {
                sink.onCarrierRegistered(traceId, authorization);

                if (StreamState.initialClosed(sink.state))
                {
                    close(traceId, authorization);
                    sink.doAppEnd(traceId, authorization);
                }
            }
        }

        private void onLeaseRefresh(
            long traceId,
            long authorization)
        {
            binding.pushStore.replace(binding.idPrefix() + pushId, registeredRecord, registeredRecord, pushLeaseTtl,
                refreshed -> onLeaseRefreshed(traceId, authorization, refreshed));
        }

        private void onLeaseRefreshed(
            long traceId,
            long authorization,
            boolean refreshed)
        {
            if (refreshed)
            {
                scheduleLeaseRefresh(traceId, authorization);
            }
            else
            {
                carriers.remove(pushId, this);
                release(traceId, authorization);
            }
        }

        private void scheduleLeaseRefresh(
            long traceId,
            long authorization)
        {
            leaseId = signaler.signalAt(context.clock().millis() + pushLeaseTtl.toMillis() / 2, 0,
                id -> onLeaseRefresh(traceId, authorization));
        }
    }

    private final class HttpPushStream extends HttpStream
    {
        private final A2aAgentInterface selected;
        private final String extensions;
        private final String authorizationHeader;

        private PushRegistration registration;
        private byte[] decodedResult = new byte[0];

        HttpPushStream(
            long bindingId,
            long resolvedId,
            A2aAgentInterface selected,
            String extensions,
            String authorizationHeader,
            PushRegistration registration)
        {
            super(bindingId, resolvedId);
            this.selected = selected;
            this.extensions = extensions;
            this.authorizationHeader = authorizationHeader;
            this.registration = registration;
            this.decoder = decodeJsonRpc;
        }

        void doEncodeRequest(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int limit)
        {
            doEncodeRequestBegin(traceId, authorization, limit);
            doEncodeRequestData(traceId, authorization, buffer, 0, limit);
            doEncodeRequestEnd(traceId, authorization);
        }

        @Override
        void doEncodeRequestBegin(
            long traceId,
            long authorization,
            int contentLength)
        {
            final String length = Integer.toString(contentLength);

            final HttpBeginExFW.Builder builder = httpBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(HTTP_HEADER_METHOD).value(HTTP_METHOD_POST))
                .headersItem(h -> h.name(HTTP_HEADER_SCHEME).value(selected.scheme()))
                .headersItem(h -> h.name(HTTP_HEADER_AUTHORITY).value(selected.authority()))
                .headersItem(h -> h.name(HTTP_HEADER_PATH).value(selected.path()))
                .headersItem(h -> h.name(HTTP_HEADER_CONTENT_TYPE).value(CONTENT_TYPE_JSON))
                .headersItem(h -> h.name(HTTP_HEADER_ACCEPT).value(CONTENT_TYPE_JSON))
                .headersItem(h -> h.name(HTTP_HEADER_A2A_VERSION).value(VERSION_CANONICAL));

            if (extensions != null)
            {
                builder.headersItem(h -> h.name(HTTP_HEADER_A2A_EXTENSIONS).value(extensions));
            }

            if (authorizationHeader != null)
            {
                builder.headersItem(h -> h.name(HTTP_HEADER_AUTHORIZATION).value(authorizationHeader));
            }

            doNetBegin(traceId, authorization,
                builder.headersItem(h -> h.name(HTTP_HEADER_CONTENT_LENGTH).value(length)).build());
        }

        @Override
        void onNetAccepted(
            long traceId,
            long authorization,
            String extensions)
        {
        }

        @Override
        void onNetRejected(
            long traceId,
            long authorization,
            int status,
            String challenge)
        {
            doNetReset(traceId, authorization);
            settle(traceId, authorization, new ErrorDetail(status, reasonOf(status), status, challenge));
        }

        @Override
        void onNetCompleted(
            long traceId,
            long authorization)
        {
            if (registration != null && decodedResult.length > 0)
            {
                registration.onResult(new String(decodedResult, StandardCharsets.UTF_8));
            }

            settle(traceId, authorization, null);
        }

        @Override
        int onDecodeResponseResult(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit,
            boolean endOfInput)
        {
            if (decodedResult.length + limit - offset <= decodeMax)
            {
                final int length = decodedResult.length;

                decodedResult = Arrays.copyOf(decodedResult, length + limit - offset);
                buffer.getBytes(offset, decodedResult, length, limit - offset);
            }

            return limit;
        }

        @Override
        void onNetAborted(
            long traceId,
            long authorization)
        {
            settle(traceId, authorization, new ErrorDetail(ERROR_CODE_BAD_GATEWAY, ERROR_MESSAGE_BAD_GATEWAY));
        }

        @Override
        void onNetResetted(
            long traceId,
            long authorization)
        {
            settle(traceId, authorization, new ErrorDetail(ERROR_CODE_BAD_GATEWAY, ERROR_MESSAGE_BAD_GATEWAY));
        }

        @Override
        void onDecodeParseError(
            long traceId,
            long authorization)
        {
            decoder = decodeIgnore;
            doNetAbort(traceId, authorization);
            doNetReset(traceId, authorization);
            settle(traceId, authorization, new ErrorDetail(ERROR_CODE_BAD_GATEWAY, ERROR_MESSAGE_BAD_GATEWAY));
        }

        @Override
        void onDecodeResponseError(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            doNetReset(traceId, authorization);
            settle(traceId, authorization, errorOf(buffer, offset, limit));
        }

        private void settle(
            long traceId,
            long authorization,
            ErrorDetail failure)
        {
            final PushRegistration settled = registration;

            registration = null;

            if (settled != null)
            {
                settled.onSettled(traceId, authorization, failure);
            }
        }
    }

    private final class HttpCardStream extends HttpStream
    {
        private final A2aCardConsumer consumer;
        private final A2aClientBindingConfig binding;
        private final String path;

        HttpCardStream(
            A2aCardConsumer consumer,
            A2aClientBindingConfig binding,
            long originId,
            long routedId,
            String path)
        {
            super(originId, routedId);
            this.consumer = consumer;
            this.binding = binding;
            this.path = path;
            this.decoder = decodeHold;
        }

        @Override
        void doEncodeRequestBegin(
            long traceId,
            long authorization,
            int contentLength)
        {
            final String authorizationHeader = binding.authorizationOf(consumer.cardCredentials());

            final HttpBeginExFW.Builder builder = httpBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(HTTP_HEADER_METHOD).value(HTTP_METHOD_GET))
                .headersItem(h -> h.name(HTTP_HEADER_SCHEME).value(binding.serverScheme))
                .headersItem(h -> h.name(HTTP_HEADER_AUTHORITY).value(binding.serverAuthority))
                .headersItem(h -> h.name(HTTP_HEADER_PATH).value(path))
                .headersItem(h -> h.name(HTTP_HEADER_ACCEPT).value(CONTENT_TYPE_JSON))
                .headersItem(h -> h.name(HTTP_HEADER_A2A_VERSION).value(VERSION_CANONICAL));

            if (authorizationHeader != null)
            {
                builder.headersItem(h -> h.name(HTTP_HEADER_AUTHORIZATION).value(authorizationHeader));
            }

            final HttpBeginExFW httpBeginEx = builder.build();

            doNetBegin(traceId, authorization, httpBeginEx);
            doEncodeRequestEnd(traceId, authorization);
        }

        @Override
        void onNetAccepted(
            long traceId,
            long authorization,
            String extensions)
        {
        }

        @Override
        void onNetRejected(
            long traceId,
            long authorization,
            int status,
            String challenge)
        {
            doNetReset(traceId, authorization);

            consumer.onCardRejected(traceId, authorization, status, challenge);
        }

        @Override
        void onNetEnded(
            long traceId,
            long authorization)
        {
            final MutableDirectBufferEx buffer = decodeSlot != NO_SLOT ? decodePool.buffer(decodeSlot) : codecBuffer;
            final int limit = decodeSlot != NO_SLOT ? decodeSlotOffset : 0;

            if (limit > 0)
            {
                consumer.onCard(traceId, authorization, buffer, 0, limit);
            }
            else
            {
                consumer.onCardRejected(traceId, authorization, 0, null);
            }

            cleanupDecodeSlot();
        }

        @Override
        void onNetCompleted(
            long traceId,
            long authorization)
        {
        }

        @Override
        void onNetAborted(
            long traceId,
            long authorization)
        {
            consumer.onCardRejected(traceId, authorization, 0, null);
        }

        @Override
        void onNetResetted(
            long traceId,
            long authorization)
        {
            consumer.onCardRejected(traceId, authorization, 0, null);
        }

        @Override
        void onDecodeParseError(
            long traceId,
            long authorization)
        {
            decoder = decodeIgnore;
            doNetAbort(traceId, authorization);
            doNetReset(traceId, authorization);
            consumer.onCardRejected(traceId, authorization, 0, null);
        }
    }

    private ErrorDetail errorOf(
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int code = ERROR_CODE_BAD_GATEWAY;
        String message = ERROR_MESSAGE_BAD_GATEWAY;

        errorParser.wrap(buffer, offset, limit);
        int depth = 0;
        String key = null;
        while (errorParser.hasNext())
        {
            final JsonParser.Event event = errorParser.next();
            switch (event)
            {
            case START_OBJECT:
            case START_ARRAY:
                depth++;
                break;
            case END_OBJECT:
            case END_ARRAY:
                depth--;
                break;
            case KEY_NAME:
                key = depth == 1 ? errorParser.getString() : null;
                break;
            case VALUE_NUMBER:
                if ("code".equals(key))
                {
                    code = errorParser.getInt();
                }
                break;
            case VALUE_STRING:
                if ("message".equals(key))
                {
                    message = errorParser.getString();
                }
                break;
            default:
                break;
            }
        }
        errorParser.reset();

        return new ErrorDetail(code, message);
    }

    private int decodeResultStream(
        HttpCallStream http,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset,
        int limit,
        boolean endOfInput)
    {
        final int available = limit - offset;
        final int slice = http.call.replySlice(available);
        final boolean init = http.resultDelivered == 0;
        final int deferred = init && endOfInput ? available - slice : 0;
        final int flags = (init ? INIT : 0) | (endOfInput && slice == available ? FIN : 0);

        final A2aDataExFW dataEx = init
            ? a2aDataExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(a2aTypeId)
                .message(m -> m.taskId(http.decodedMessageTaskId).contextId(http.decodedMessageContextId)
                    .messageId(http.decodedMessageId).deferred(deferred))
                .build()
            : null;

        final int progress = http.call.doAppData(traceId, authorization, flags, dataEx, buffer, offset, limit);

        if (init)
        {
            http.call.onReplyTask(traceId, authorization, http.decodedMessageTaskId);
        }

        http.resultDelivered += progress - offset;

        if (endOfInput && progress == limit)
        {
            http.resultDelivered = 0;
        }

        return progress;
    }

    private int decodeResultBuffer(
        HttpCallStream http,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int offset,
        int limit,
        boolean endOfInput)
    {
        int progress = offset;

        if (!endOfInput)
        {
            if (limit - offset >= decodeMax)
            {
                http.onDecodeParseError(traceId, authorization);
                progress = limit;
            }
        }
        else
        {
            try
            {
                final boolean empty = limit - offset == JSON_NULL.length() &&
                    JSON_NULL.equals(buffer.getStringWithoutLengthUtf8(offset, JSON_NULL.length()));

                final int available = limit - offset - http.resultDelivered;
                final int slice = http.call.replySlice(available);
                final boolean init = http.resultDelivered == 0;
                final int flags = (init ? INIT : 0) | (slice == available ? FIN : 0);

                final boolean inspected = !empty && init && resultInspector.inspect(http.call.kind, buffer, offset, limit);
                final A2aDataExFW dataEx = inspected ? dataExOf(resultInspector, available - slice) : null;

                final int delivered = empty
                    ? limit
                    : http.call.doAppData(traceId, authorization, flags, dataEx, buffer,
                        offset + http.resultDelivered, limit);

                http.resultDelivered = delivered - offset;

                if (inspected)
                {
                    http.call.onReplyTask(traceId, authorization, resultInspector.taskId);
                }

                if (delivered == limit)
                {
                    http.resultDelivered = 0;
                    progress = limit;
                }
            }
            catch (RuntimeException ex)
            {
                http.onDecodeParseError(traceId, authorization);
                progress = limit;
            }
        }

        return progress;
    }

    private A2aDataExFW dataExOf(
        A2aResultInspector inspector,
        int deferred)
    {
        final A2aDataExFW.Builder builder = a2aDataExRW.wrap(extBuffer, 0, extBuffer.capacity()).typeId(a2aTypeId);
        final String taskId = inspector.taskId;
        final String contextId = inspector.contextId;
        final String messageId = inspector.messageId;
        final A2aTaskState taskState = taskStateOf(inspector.state);

        A2aDataExFW dataEx = null;

        switch (inspector.kind)
        {
        case A2aDataExFW.KIND_MESSAGE:
            dataEx = builder.message(m -> m.taskId(taskId).contextId(contextId).messageId(messageId).deferred(deferred)).build();
            break;
        case A2aDataExFW.KIND_TASK:
            dataEx = taskId != null
                ? builder.task(t -> t.taskId(taskId).contextId(contextId).state(s -> s.set(taskState))
                    .messageId(messageId).deferred(deferred)).build()
                : null;
            break;
        case A2aDataExFW.KIND_STATUS_UPDATE:
            dataEx = taskId != null
                ? builder.statusUpdate(t -> t.taskId(taskId).contextId(contextId).state(s -> s.set(taskState))
                    .messageId(messageId).deferred(deferred)).build()
                : null;
            break;
        case A2aDataExFW.KIND_ARTIFACT_UPDATE:
            final String artifactId = inspector.artifactId;
            dataEx = taskId != null
                ? builder.artifactUpdate(t -> t.taskId(taskId).contextId(contextId).artifactId(artifactId)
                    .append(a -> a.set(inspector.append)).lastChunk(l -> l.set(inspector.lastChunk))
                    .deferred(deferred)).build()
                : null;
            break;
        default:
            break;
        }

        return dataEx;
    }

    private static A2aTaskState taskStateOf(
        String state)
    {
        A2aTaskState taskState = A2aTaskState.UNSPECIFIED;

        try
        {
            taskState = state != null ? A2aTaskState.valueOf(state) : A2aTaskState.UNSPECIFIED;
        }
        catch (IllegalArgumentException ex)
        {
            taskState = A2aTaskState.UNSPECIFIED;
        }

        return taskState;
    }

    private static String headerOf(
        HttpBeginExFW httpBeginEx,
        String name)
    {
        return Optional.ofNullable(httpBeginEx.headers().matchFirst(h -> name.equals(h.name().asString())))
            .map(HttpHeaderFW::value)
            .map(String16FW::asString)
            .orElse(null);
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
        HttpBeginExFW extension)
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
        final BeginFW.Builder builder = beginRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(originId)
            .routedId(routedId)
            .streamId(streamId)
            .sequence(sequence)
            .acknowledge(acknowledge)
            .state(state)
            .maximum(maximum)
            .traceId(traceId)
            .authorization(authorization)
            .affinity(affinity);

        if (extension != null)
        {
            builder.extension(extension.buffer(), extension.offset(), extension.sizeof());
        }

        final BeginFW begin = builder.build();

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
        DirectBufferEx payload,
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
            .reserved(reserved)
            .payload(payload, offset, length);

        if (extension != null)
        {
            builder.extension(extension.buffer(), extension.offset(), extension.sizeof());
        }

        final DataFW data = builder.build();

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

    private void doChallenge(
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
        final ChallengeFW challenge = challengeRW.wrap(writeBuffer, 0, writeBuffer.capacity())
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

        receiver.accept(challenge.typeId(), challenge.buffer(), challenge.offset(), challenge.sizeof());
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
        final ResetFW.Builder builder = resetRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(originId)
            .routedId(routedId)
            .streamId(streamId)
            .sequence(sequence)
            .acknowledge(acknowledge)
            .state(state)
            .maximum(maximum)
            .traceId(traceId)
            .authorization(authorization);

        if (extension != null)
        {
            builder.extension(extension.buffer(), extension.offset(), extension.sizeof());
        }

        final ResetFW reset = builder.build();

        receiver.accept(reset.typeId(), reset.buffer(), reset.offset(), reset.sizeof());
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
}
