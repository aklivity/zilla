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
package io.aklivity.zilla.runtime.binding.mcp.internal.stream;

import static io.aklivity.zilla.runtime.binding.mcp.internal.McpConfiguration.NO_SESSION_ID_AFFINITY;
import static io.aklivity.zilla.runtime.binding.mcp.internal.types.McpCapabilities.CLIENT_ELICITATION;
import static io.aklivity.zilla.runtime.binding.mcp.internal.types.McpCapabilities.CLIENT_ELICITATION_FORM;
import static io.aklivity.zilla.runtime.binding.mcp.internal.types.McpCapabilities.CLIENT_ELICITATION_URL;
import static io.aklivity.zilla.runtime.binding.mcp.internal.types.McpCapabilities.SERVER_RESOURCES_SUBSCRIBE;
import static io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.McpBeginExFW.KIND_LIFECYCLE;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.util.Flags.COMPLETE;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.INIT;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.LongBinaryOperator;
import java.util.function.LongFunction;
import java.util.function.LongUnaryOperator;
import java.util.function.ToLongFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonValue;
import jakarta.json.stream.JsonParser;
import jakarta.json.stream.JsonParserFactory;

import org.agrona.collections.Long2ObjectHashMap;
import org.agrona.collections.Object2ObjectHashMap;

import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.binding.mcp.internal.McpConfiguration;
import io.aklivity.zilla.runtime.binding.mcp.internal.McpEventContext;
import io.aklivity.zilla.runtime.binding.mcp.internal.codec.McpInitializeParams;
import io.aklivity.zilla.runtime.binding.mcp.internal.codec.McpNotifyCanceledParams;
import io.aklivity.zilla.runtime.binding.mcp.internal.config.McpAuthorizationResult;
import io.aklivity.zilla.runtime.binding.mcp.internal.config.McpBindingConfig;
import io.aklivity.zilla.runtime.binding.mcp.internal.config.McpRouteConfig;
import io.aklivity.zilla.runtime.binding.mcp.internal.transform.McpSchemeExcluder;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.HttpHeaderFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.String8FW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.event.McpAuthorizationError;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.Capability;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.ChallengeFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.HttpDataExFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.HttpResetExFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.McpBearerError;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.McpBearerResetExFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.McpBeginExFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.McpChallengeExFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.McpElicitAction;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.McpElicitCompleteFlushExFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.McpElicitCreateChallengeExFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.McpErrorResetExFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.McpFlushExFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.McpProgressFlushExFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.McpResetExFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.McpResourcesUpdatedFlushExFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.RedirectFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.SignalFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.common.agrona.io.DirectBufferInputStreamEx;
import io.aklivity.zilla.runtime.common.json.JsonEx;
import io.aklivity.zilla.runtime.common.json.JsonParserEx;
import io.aklivity.zilla.runtime.common.json.JsonPipeline;
import io.aklivity.zilla.runtime.common.json.JsonPipelineResult;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;

public final class McpServerFactory implements McpStreamFactory
{
    private static final Runnable NOOP = () ->
    {
    };

    private static final String MCP_PROTOCOL_VERSION = "2025-11-25";
    private static final Set<String> SUPPORTED_PROTOCOL_VERSIONS = Set.of("2025-06-18", MCP_PROTOCOL_VERSION);

    private static final String HTTP_TYPE_NAME = "http";
    private static final String MCP_TYPE_NAME = "mcp";

    private static final int INACTIVE_SIGNAL_ID = 1;

    private static final int FRAMING_CAPABILITIES_MASK = 1 << Capability.FRAMING.ordinal();
    private static final int EVENT_RECORD_HEADER = 3 * Integer.BYTES;

    private static final String JSON_RPC_VERSION = "2.0";
    private static final String HTTP_HEADER_METHOD = ":method";
    private static final String HTTP_HEADER_PATH = ":path";
    private static final String HTTP_HEADER_SCHEME = ":scheme";
    private static final String HTTP_HEADER_AUTHORITY = ":authority";
    private static final String HTTP_HEADER_SESSION = "mcp-session-id";
    private static final String HTTP_HEADER_STATUS = ":status";
    private static final String HTTP_HEADER_WWW_AUTHENTICATE = "www-authenticate";
    private static final String HTTP_HEADER_CONTENT_TYPE = "content-type";
    private static final String HTTP_HEADER_CONTENT_LENGTH = "content-length";
    private static final String HTTP_HEADER_ALT_SVC = "alt-svc";
    private static final String HTTP_HEADER_ACCEPT = "accept";
    private static final String HTTP_HEADER_LAST_EVENT_ID = "last-event-id";
    private static final String CONTENT_TYPE_JSON = "application/json";
    private static final String CONTENT_TYPE_EVENT_STREAM = "text/event-stream";
    private static final String CONTENT_TYPE_TEXT_PLAIN = "text/plain";
    private static final String STATUS_200 = "200";
    private static final String STATUS_202 = "202";
    private static final String STATUS_400 = "400";
    private static final String STATUS_401 = "401";
    private static final String STATUS_403 = "403";
    private static final String STATUS_404 = "404";
    private static final String STATUS_405 = "405";
    private static final String STATUS_406 = "406";
    private static final String STATUS_410 = "410";
    private static final String AUTH_CALLBACK_OK_BODY = "Authorization complete, you may close this tab.";
    private static final String AUTH_CALLBACK_GONE_BODY = "Authorization session expired or unknown.";
    private static final long SUSPEND_RETRY_NEVER = -1L;

    private static final String LIFECYCLE_STREAM_ID_PREFIX = "";

    private static final Pattern STATE_PARAM_PATTERN = Pattern.compile("(?<=[?&])state=([^&]*)");
    private static final String JSON_RPC_RESULT_PREFIX = "{\"jsonrpc\":\"2.0\",\"id\":";
    private static final String JSON_RPC_RESULT_MIDDLE = ",\"result\":";
    private static final String JSON_RPC_ERROR_PREFIX = "{\"jsonrpc\":\"2.0\",\"id\":";
    private static final String JSON_RPC_ERROR_CODE = ",\"error\":{\"code\":";
    private static final String JSON_RPC_ERROR_MESSAGE = ",\"message\":\"";
    private static final String JSON_RPC_ERROR_SUFFIX = "\"}}";
    private static final String JSON_RPC_ERROR_CODE_URL_REQUIRED = "-32042";
    private static final String JSON_RPC_ERROR_MESSAGE_URL_REQUIRED = "URL elicitation required";
    private static final String JSON_RPC_ERROR_DATA_URL_PREFIX = "\",\"data\":[{\"mode\":\"url\",\"url\":\"";
    private static final String JSON_RPC_ERROR_DATA_URL_MIDDLE = "\",\"elicitationId\":\"";
    private static final String JSON_RPC_ERROR_DATA_URL_SUFFIX = "\"}]}}";
    private static final String INITIALIZE_RESPONSE_PROTOCOL_PREFIX = "{\"protocolVersion\":\"";
    private static final String INITIALIZE_RESPONSE_CAPABILITIES_PREFIX = "\",\"capabilities\":";
    private static final String INITIALIZE_RESPONSE_SERVER_INFO_PREFIX = ",\"serverInfo\":{\"name\":\"";
    private static final String INITIALIZE_RESPONSE_VERSION_PREFIX = "\",\"version\":\"";
    private static final String INITIALIZE_RESPONSE_SUFFIX = "\"}}";
    private static final String INITIALIZE_RESPONSE_CAPABILITIES_RESOURCES_PREFIX =
        "{\"prompts\":{\"listChanged\":true},\"resources\":{\"listChanged\":true";
    private static final String INITIALIZE_RESPONSE_CAPABILITIES_SUBSCRIBE = ",\"subscribe\":true";
    private static final String INITIALIZE_RESPONSE_CAPABILITIES_SUFFIX =
        "},\"tools\":{\"listChanged\":true}}";
    private static final String SSE_PROGRESS_BODY_PREFIX =
        "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/progress\",\"params\":{\"progressToken\":\"";
    private static final String SSE_PROGRESS_BODY_PROGRESS = "\",\"progress\":";
    private static final String SSE_PROGRESS_BODY_TOTAL = ",\"total\":";
    private static final String SSE_PROGRESS_BODY_MESSAGE_PREFIX = ",\"message\":\"";
    private static final String SSE_PROGRESS_BODY_MESSAGE_SUFFIX = "\"";
    private static final String SSE_PROGRESS_BODY_SUFFIX = "}}";
    private static final String SSE_RESOURCES_UPDATED_BODY_PREFIX =
        "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/resources/updated\",\"params\":{\"uri\":\"";
    private static final String SSE_RESOURCES_UPDATED_BODY_SUFFIX = "\"}}";

    private static final byte[] NOTIFICATIONS_TOOLS_LIST_CHANGED_BYTES =
        "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/tools/list_changed\"}".getBytes();
    private static final byte[] NOTIFICATIONS_PROMPTS_LIST_CHANGED_BYTES =
        "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/prompts/list_changed\"}".getBytes();
    private static final byte[] NOTIFICATIONS_RESOURCES_LIST_CHANGED_BYTES =
        "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/resources/list_changed\"}".getBytes();


    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final FlushFW flushRO = new FlushFW();
    private final WindowFW windowRO = new WindowFW();
    private final ResetFW resetRO = new ResetFW();
    private final SignalFW signalRO = new SignalFW();
    private final ChallengeFW challengeRO = new ChallengeFW();
    private final HttpBeginExFW httpBeginExRO = new HttpBeginExFW();
    private final McpChallengeExFW mcpChallengeExRO = new McpChallengeExFW();
    private final McpFlushExFW mcpFlushExRO = new McpFlushExFW();
    private final McpResetExFW mcpResetExRO = new McpResetExFW();
    private final OctetsFW emptyRO = new OctetsFW().wrap(new UnsafeBufferEx(), 0, 0);

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final RedirectFW.Builder redirectRW = new RedirectFW.Builder();
    private final ChallengeFW.Builder challengeRW = new ChallengeFW.Builder();
    private final HttpBeginExFW.Builder httpBeginExRW = new HttpBeginExFW.Builder();
    private final HttpDataExFW.Builder httpDataExRW = new HttpDataExFW.Builder();
    private final HttpResetExFW.Builder httpResetExRW = new HttpResetExFW.Builder();
    private final McpBeginExFW mcpBeginExRO = new McpBeginExFW();
    private final McpBeginExFW.Builder mcpBeginExRW = new McpBeginExFW.Builder();
    private final McpChallengeExFW.Builder mcpChallengeExRW = new McpChallengeExFW.Builder();
    private final McpFlushExFW.Builder mcpFlushExRW = new McpFlushExFW.Builder();

    private final LongFunction<String> supplySessionId;
    private final ToLongFunction<String> sessionIdAffinity;
    private final String serverName;
    private final String serverVersion;
    private final boolean altSvcEnabled;
    private final long altSvcMaxAgeSeconds;
    private final long inactivityTimeoutMillis;
    private final EngineContext context;
    private final Signaler signaler;
    private final Clock clock;
    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx codecBuffer;
    private final MutableDirectBufferEx eventBuffer;
    private final MutableDirectBufferEx eventExBuffer;
    private final MutableDirectBufferEx eventIdBuffer;
    private int eventReserved;
    private final MutableDirectBufferEx schemeStaging;
    private final MutableDirectBufferEx schemeStagingView = new UnsafeBufferEx();
    private final BindingHandler streamFactory;
    private final LongUnaryOperator supplyInitialId;
    private final LongBinaryOperator supplyInitialIdAffinity;
    private final LongUnaryOperator supplyReplyId;
    private final long affinity;
    private final int httpTypeId;
    private final int mcpTypeId;
    private final BufferPool decodePool;
    private final BufferPool encodePool;
    private final int decodeMax;
    private final int encodeMax;

    private final JsonParserFactory parserFactory;

    private final McpServerDecoder decodeJsonRpc = this::decodeJsonRpc;
    private final McpServerDecoder decodeJsonRpcStart = this::decodeJsonRpcStart;
    private final McpServerDecoder decodeJsonRpcNext = this::decodeJsonRpcNext;
    private final McpServerDecoder decodeJsonRpcEnd = this::decodeJsonRpcEnd;
    private final McpServerDecoder decodeJsonRpcVersion = this::decodeJsonRpcVersion;
    private final McpServerDecoder decodeJsonRpcId = this::decodeJsonRpcId;
    private final McpServerDecoder decodeJsonRpcMethod = this::decodeJsonRpcMethod;
    private final McpServerDecoder decodeJsonRpcParamsStart = this::decodeJsonRpcParamsStart;
    private final McpServerDecoder decodeJsonRpcResultStart = this::decodeJsonRpcResultStart;
    private final McpServerDecoder decodeJsonRpcResultNext = this::decodeJsonRpcResultNext;
    private final McpServerDecoder decodeJsonRpcResultActionValue = this::decodeJsonRpcResultActionValue;
    private final McpServerDecoder decodeJsonRpcParamsEnd = this::decodeJsonRpcParamsEnd;
    private final McpServerDecoder decodeJsonRpcMethodWithParam = this::decodeJsonRpcMethodWithParam;
    private final McpServerDecoder decodeJsonRpcMethodParamValue = this::decodeJsonRpcMethodParamValue;
    private final McpServerDecoder decodeJsonRpcParamsSkipValue = this::decodeJsonRpcParamsSkipValue;
    private final McpServerDecoder decodeJsonRpcSkipObject = this::decodeJsonRpcSkipObject;
    private final McpServerDecoder decodeJsonRpcMetaStart = this::decodeJsonRpcMetaStart;
    private final McpServerDecoder decodeJsonRpcMetaNext = this::decodeJsonRpcMetaNext;
    private final McpServerDecoder decodeJsonRpcProgressToken = this::decodeJsonRpcProgressToken;
    private final McpServerDecoder decodeIgnore = this::decodeIgnore;

    private final McpConfiguration config;
    private final Long2ObjectHashMap<McpBindingConfig> bindings;
    private final Map<String, McpServerFactory.McpLifecycleStream> sessions;
    private final McpEventContext events;

    public McpServerFactory(
        McpConfiguration config,
        EngineContext context)
    {
        this.config = config;
        this.supplySessionId = config.sessionIdSupplier();
        this.sessionIdAffinity = config.sessionIdAffinity();
        this.serverName = config.serverName();
        this.serverVersion = config.serverVersion();
        this.altSvcEnabled = config.altSvcEnabled();
        this.altSvcMaxAgeSeconds = config.altSvcMaxAge().toSeconds();
        this.inactivityTimeoutMillis = config.inactivityTimeout().toMillis();
        this.context = context;
        this.signaler = context.signaler();
        this.clock = context.clock();
        this.writeBuffer = context.writeBuffer();
        this.codecBuffer = context.writeBuffer("codec");
        this.eventBuffer = new UnsafeBufferEx(new byte[context.writeBuffer().capacity() + EVENT_RECORD_HEADER + 1024]);
        this.eventExBuffer = new UnsafeBufferEx(new byte[1024]);
        this.eventIdBuffer = new UnsafeBufferEx(new byte[512]);
        this.schemeStaging = context.writeBuffer("schemeStaging");
        this.streamFactory = context.streamFactory();
        this.supplyInitialId = context::supplyInitialId;
        this.supplyInitialIdAffinity = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.affinity = context.affinity();
        this.bindings = new Long2ObjectHashMap<>();
        this.httpTypeId = context.supplyTypeId(HTTP_TYPE_NAME);
        this.mcpTypeId = context.supplyTypeId(MCP_TYPE_NAME);
        this.decodePool = context.bufferPool();
        this.encodePool = context.bufferPool().duplicate();
        this.decodeMax = decodePool.slotCapacity();
        this.encodeMax = encodePool.slotCapacity();
        this.sessions = new Object2ObjectHashMap<>();
        this.parserFactory = JsonEx.createParserFactory(Map.of());
        this.events = new McpEventContext(context);
    }

    @Override
    public int originTypeId()
    {
        return httpTypeId;
    }

    @Override
    public int routedTypeId()
    {
        return mcpTypeId;
    }

    @Override
    public void attach(
        BindingConfig binding)
    {
        McpBindingConfig newBinding = new McpBindingConfig(binding, config, context);
        bindings.put(binding.id, newBinding);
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
        MessageConsumer sender)
    {
        final BeginFW begin = beginRO.wrap(buffer, index, index + length);
        final long originId = begin.originId();
        final long routedId = begin.routedId();
        final long initialId = begin.streamId();
        final long authorization = begin.authorization();

        MessageConsumer newStream = null;

        final McpBindingConfig binding = bindings.get(routedId);
        final McpRouteConfig route = binding != null ? binding.resolve(authorization) : null;

        if (route != null)
        {
            final long resolvedId = route.id;

            final long initialSeq = begin.sequence();
            final long initialAck = begin.acknowledge();
            final long traceId = begin.traceId();
            final OctetsFW extension = begin.extension();
            final HttpBeginExFW httpBeginEx = extension.get(httpBeginExRO::wrap);

            final McpLifecycleStream session = Optional.ofNullable(httpBeginEx.headers()
                    .matchFirst(h -> HTTP_HEADER_SESSION.equals(h.name().asString())))
                .map(h -> h.value().asString())
                .map(sessions::get)
                .orElse(null);

            final String method = Optional.ofNullable(httpBeginEx.headers()
                    .matchFirst(h -> HTTP_HEADER_METHOD.equals(h.name().asString())))
                .map(h -> h.value().asString())
                .orElse(null);

            final String accept = Optional.ofNullable(httpBeginEx.headers()
                    .matchFirst(h -> HTTP_HEADER_ACCEPT.equals(h.name().asString())))
                .map(h -> h.value().asString())
                .orElse(null);

            final String path = Optional.ofNullable(httpBeginEx.headers()
                    .matchFirst(h -> HTTP_HEADER_PATH.equals(h.name().asString())))
                .map(h -> h.value().asString())
                .orElse(null);

            final String sessionId = Optional.ofNullable(httpBeginEx.headers()
                    .matchFirst(h -> HTTP_HEADER_SESSION.equals(h.name().asString())))
                .map(h -> h.value().asString())
                .orElseGet(() -> extractSessionIdFromState(path));

            final String authority = Optional.ofNullable(httpBeginEx.headers()
                    .matchFirst(h -> HTTP_HEADER_AUTHORITY.equals(h.name().asString())))
                .map(h -> h.value().asString())
                .orElse(null);
            final String altSvc = buildAltSvc(authority);

            if (sessionId != null && sessionIdAffinity.applyAsLong(sessionId) == NO_SESSION_ID_AFFINITY)
            {
                newStream = new McpRejectHandler(sender, STATUS_404)::onNetBegin;
                return newStream;
            }

            if (sessionId != null && !isSessionIdAligned(sessionId))
            {
                newStream = new McpRedirectHandler(
                    sender,
                    originId,
                    routedId,
                    initialId,
                    initialSeq,
                    initialAck,
                    traceId,
                    extension,
                    sessionId)::onNetMessage;
                return newStream;
            }

            final McpAuthorizationResult authResult =
                binding.authorize(traceId, routedId, initialId, authorization, httpBeginEx, path);

            if (authResult.error() != null)
            {
                newStream = new McpBearerRejectHandler(sender, authResult.error())::onNetMessage;
                return newStream;
            }

            final long resolvedAuthorization = authResult.authorization();

            if (session != null && session.identity != null &&
                !session.identity.equals(binding.guard.identity(resolvedAuthorization)))
            {
                authResult.deauthorize().run();
                newStream = new McpRejectHandler(sender, STATUS_404)::onNetBegin;
                return newStream;
            }

            switch (method)
            {
            case "POST":
                if (!acceptRequiresJsonAndEventStream(accept))
                {
                    newStream = new McpRejectHandler(sender, STATUS_406)::onNetBegin;
                }
                else
                {
                    final String redirectURI = binding.resolveRedirectURI(httpBeginEx);
                    final int contentLength = Optional.ofNullable(httpBeginEx.headers()
                            .matchFirst(h -> HTTP_HEADER_CONTENT_LENGTH.equals(h.name().asString())))
                        .map(h -> h.value().asString())
                        .map(Integer::parseInt)
                        .orElse(-1);
                    final long configuredTimeout = binding.options != null &&
                            binding.options.elicitation != null &&
                            binding.options.elicitation.timeout != null
                        ? binding.options.elicitation.timeout.toMillis()
                        : 0L;
                    newStream = new McpServer(
                        sender,
                        originId,
                        routedId,
                        initialId,
                        resolvedAuthorization,
                        authResult.deauthorize(),
                        resolvedId,
                        binding,
                        session,
                        redirectURI,
                        altSvc,
                        contentLength,
                        configuredTimeout)::onNetMessage;
                }
                break;
            case "GET":
                newStream = newGetStream(
                    sender,
                    originId,
                    routedId,
                    initialId,
                    resolvedAuthorization,
                    authResult.deauthorize(),
                    binding,
                    session,
                    httpBeginEx,
                    path,
                    accept,
                    authority,
                    altSvc);
                break;
            case "DELETE":
                if (session == null)
                {
                    newStream = new McpRejectHandler(sender, STATUS_404)::onNetBegin;
                }
                else
                {
                    newStream = new McpShutdownHandler(
                        sender,
                        originId,
                        routedId,
                        initialId,
                        resolvedId,
                        session,
                        altSvc)::onNetMessage;
                }
                break;
            default:
                newStream = new McpRejectHandler(sender, STATUS_405)::onNetBegin;
                break;
            }
        }

        return newStream;
    }

    private MessageConsumer newGetStream(
        MessageConsumer sender,
        long originId,
        long routedId,
        long initialId,
        long authorization,
        Runnable deauthorize,
        McpBindingConfig binding,
        McpLifecycleStream session,
        HttpBeginExFW httpBeginEx,
        String path,
        String accept,
        String authority,
        String altSvc)
    {
        MessageConsumer newStream;
        if (binding.isAuthCallbackPath(path))
        {
            final String scheme = Optional.ofNullable(httpBeginEx.headers()
                    .matchFirst(h -> HTTP_HEADER_SCHEME.equals(h.name().asString())))
                .map(h -> h.value().asString())
                .orElse("https");
            final String callbackURL = scheme + "://" + (authority != null ? authority : "") + path;
            newStream = new McpAuthCallbackHandler(
                sender,
                originId,
                routedId,
                initialId,
                path,
                callbackURL,
                altSvc)::onNetMessage;
        }
        else if (!acceptIncludesEventStream(accept))
        {
            deauthorize.run();
            newStream = new McpRejectHandler(sender, STATUS_406)::onNetBegin;
        }
        else if (session == null)
        {
            deauthorize.run();
            newStream = new McpRejectHandler(sender, STATUS_404)::onNetBegin;
        }
        else if (session.eventsUnsupported)
        {
            deauthorize.run();
            newStream = new McpRejectHandler(sender, STATUS_405)::onNetBegin;
        }
        else
        {
            final HttpHeaderFW lastEventIdHeader = httpBeginEx.headers()
                .matchFirst(h -> HTTP_HEADER_LAST_EVENT_ID.equals(h.name().asString()));
            String lastEventIdPrefix = null;
            String resumeEventId = null;
            McpRequestStream resolvedRequest = null;
            if (lastEventIdHeader != null)
            {
                final String lastEventId = lastEventIdHeader.value().asString();
                resumeEventId = lastEventId;
                final int colon = lastEventId != null ? lastEventId.indexOf(':') : -1;
                if (colon >= 0)
                {
                    lastEventIdPrefix = lastEventId.substring(0, colon);
                    if (!lastEventIdPrefix.isEmpty())
                    {
                        resolvedRequest = session.requests.get(lastEventIdPrefix);
                        resumeEventId = lastEventId.substring(colon + 1);
                    }
                }
            }

            if (lastEventIdPrefix != null && !lastEventIdPrefix.isEmpty() && resolvedRequest == null)
            {
                deauthorize.run();
                newStream = new McpRejectHandler(sender, STATUS_400)::onNetBegin;
            }
            else
            {
                newStream = new McpEventStream(
                    sender,
                    originId,
                    routedId,
                    initialId,
                    authorization,
                    deauthorize,
                    session,
                    resolvedRequest,
                    resumeEventId,
                    altSvc)::onNetMessage;
            }
        }
        return newStream;
    }

    @FunctionalInterface
    private interface McpServerDecoder
    {
        int decode(
            McpServer server,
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
    private interface McpServerRequestParamsConsumer
    {
        int accept(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit);
    }

    private int decodeJsonRpc(
        McpServer server,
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
        server.decodedMethod = null;
        server.decodedMethodParam = null;
        server.decodedProgressToken = null;
        server.decodedAction = null;
        server.decodableJson = JsonEx.createParser(Map.of());
        server.decodableJson.wrap(buffer, progress, limit);
        server.decoder = decodeJsonRpcStart;
        // Map parser stream-offset 0 to buffer position `progress`.
        // The decodeJsonRpc* methods use offset + decodedX - decodedParserProgress as buffer position,
        // so set decodedParserProgress = offset - progress to align.
        server.decodedParserProgress = offset - progress;

        progress = offset + (int) (server.decodableJson.getLocation().getStreamOffset() - server.decodedParserProgress);

        return progress;
    }

    private int decodeJsonRpcStart(
        McpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            if (event != JsonParser.Event.START_OBJECT)
            {
                server.onDecodeParseError(traceId, authorization);
                server.decoder = decodeIgnore;
                break decode;
            }

            server.decoder = decodeJsonRpcNext;

            progress = offset + (int) (parser.getLocation().getStreamOffset() - server.decodedParserProgress);
        }

        return progress;
    }

    private int decodeJsonRpcNext(
        McpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            switch (event)
            {
            case JsonParser.Event.KEY_NAME:
                final String key = parser.getString();
                switch (key)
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
                    if (server.decodedMethod == null)
                    {
                        server.onDecodeParseError(traceId, authorization);
                        server.decoder = decodeIgnore;
                        break decode;
                    }
                    server.decoder = decodeJsonRpcParamsStart;
                    break;
                case "result":
                    server.decoder = decodeJsonRpcResultStart;
                    break;
                default:
                    server.onDecodeInvalidRequest(traceId, authorization);
                    server.decoder = decodeIgnore;
                    break decode;
                }
                break;
            case JsonParser.Event.END_OBJECT:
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

    private int decodeJsonRpcEnd(
        McpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        JsonParser parser = server.decodableJson;

        decode:
        {
            if (parser.hasNext())
            {
                server.onDecodeParseError(traceId, authorization);
                server.decoder = decodeIgnore;
                break decode;
            }

            parser.close();
            server.decoder = decodeIgnore;

            final String method = server.decodedMethod;
            if (method == null && server.decodedAction != null && server.decodedId != null)
            {
                server.onDecodeElicitResponse(traceId, authorization, server.decodedId, server.decodedAction);
            }
            else if (method != null && !method.startsWith("notifications/") && server.decodedId == null)
            {
                server.onDecodeInvalidRequest(traceId, authorization);
            }
            else if ("ping".equals(method))
            {
                server.onDecodePing(traceId, authorization);
            }
            else
            {
                server.onDecodeRequestId(server.decodedId);
            }

            progress = offset + (int) (parser.getLocation().getStreamOffset() - server.decodedParserProgress);
        }

        return progress;
    }

    private int decodeJsonRpcResultStart(
        McpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            if (event != JsonParser.Event.START_OBJECT)
            {
                server.onDecodeParseError(traceId, authorization);
                server.decoder = decodeIgnore;
                break decode;
            }

            server.decoder = decodeJsonRpcResultNext;

            progress = offset + (int) (parser.getLocation().getStreamOffset() - server.decodedParserProgress);
        }

        return progress;
    }

    private int decodeJsonRpcResultNext(
        McpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            switch (event)
            {
            case JsonParser.Event.KEY_NAME:
                final String key = parser.getString();
                if ("action".equals(key))
                {
                    server.decoder = decodeJsonRpcResultActionValue;
                }
                else
                {
                    server.onDecodeParseError(traceId, authorization);
                    server.decoder = decodeIgnore;
                    break decode;
                }
                break;
            case JsonParser.Event.END_OBJECT:
                server.decoder = decodeJsonRpcNext;
                break;
            default:
                server.onDecodeParseError(traceId, authorization);
                server.decoder = decodeIgnore;
                break decode;
            }

            progress = offset + (int) (parser.getLocation().getStreamOffset() - server.decodedParserProgress);
        }

        return progress;
    }

    private int decodeJsonRpcResultActionValue(
        McpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            if (event != JsonParser.Event.VALUE_STRING)
            {
                server.onDecodeParseError(traceId, authorization);
                server.decoder = decodeIgnore;
                break decode;
            }

            server.decodedAction = parser.getString();
            server.decoder = decodeJsonRpcResultNext;

            progress = offset + (int) (parser.getLocation().getStreamOffset() - server.decodedParserProgress);
        }

        return progress;
    }

    private int decodeJsonRpcVersion(
        McpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            if (event != JsonParser.Event.VALUE_STRING ||
                !JSON_RPC_VERSION.equals(parser.getString()))
            {
                server.onDecodeParseError(traceId, authorization);
                server.decoder = decodeIgnore;
                break decode;
            }

            server.decoder = decodeJsonRpcNext;

            progress = offset + (int) (parser.getLocation().getStreamOffset() - server.decodedParserProgress);
        }

        return progress;
    }

    private int decodeJsonRpcId(
        McpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            if (event != JsonParser.Event.VALUE_STRING &&
                event != JsonParser.Event.VALUE_NUMBER)
            {
                server.onDecodeParseError(traceId, authorization);
                server.decoder = decodeIgnore;
                break decode;
            }

            final String id = parser.getString();
            server.decodedId = id;
            server.decoder = decodeJsonRpcNext;

            progress = offset + (int) (parser.getLocation().getStreamOffset() - server.decodedParserProgress);
        }

        return progress;
    }

    private int decodeJsonRpcMethod(
        McpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            if (event != JsonParser.Event.VALUE_STRING)
            {
                server.onDecodeParseError(traceId, authorization);
                server.decoder = decodeIgnore;
                break decode;
            }

            final String method = parser.getString();

            if ("initialize".equals(method))
            {
                server.decodedRequest = server::onDecodeInitialize;
            }
            else
            {
                if (server.session == null)
                {
                    server.onDecodeSessionNotFound(traceId, authorization);
                    server.decoder = decodeIgnore;
                    break decode;
                }

                switch (method)
                {
                case "notifications/initialized":
                    server.onDecodeNotifyInitialized(traceId, authorization);
                    break;
                case "ping":
                    break;
                case "tools/list":
                    server.onDecodeToolsList(traceId, authorization);
                    server.decodedRequest = server::onDecodeRequestParams;
                    break;
                case "tools/call":
                    server.decodedMethodParam = "name";
                    server.decodedRequest = server::onDecodeRequestParams;
                    break;
                case "prompts/list":
                    server.onDecodePromptsList(traceId, authorization);
                    server.decodedRequest = server::onDecodeRequestParams;
                    break;
                case "prompts/get":
                    server.decodedMethodParam = "name";
                    server.decodedRequest = server::onDecodeRequestParams;
                    break;
                case "resources/list":
                    server.onDecodeResourcesList(traceId, authorization);
                    server.decodedRequest = server::onDecodeRequestParams;
                    break;
                case "resources/templates/list":
                    server.onDecodeResourcesTemplatesList(traceId, authorization);
                    server.decodedRequest = server::onDecodeRequestParams;
                    break;
                case "resources/read":
                    server.decodedMethodParam = "uri";
                    server.decodedRequest = server::onDecodeRequestParams;
                    break;
                case "resources/subscribe":
                    server.decodedMethodParam = "uri";
                    server.decodedRequest = server::onDecodeRequestParams;
                    break;
                case "resources/unsubscribe":
                    server.decodedMethodParam = "uri";
                    server.decodedRequest = server::onDecodeRequestParams;
                    break;
                case "notifications/cancelled":
                    server.decodedRequest = server::onDecodeNotifyCancelled;
                    break;
                default:
                    server.onDecodeMethodNotFound(traceId, authorization);
                    server.decoder = decodeIgnore;
                    break decode;
                }
            }

            server.decodedMethod = method;
            server.decoder = decodeJsonRpcNext;

            progress = offset + (int) (parser.getLocation().getStreamOffset() - server.decodedParserProgress);
        }

        return progress;
    }

    private int decodeJsonRpcParamsStart(
        McpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            if (event != JsonParser.Event.START_OBJECT)
            {
                server.onDecodeParseError(traceId, authorization);
                server.decoder = decodeIgnore;
                break decode;
            }

            server.decodedParamsProgress = (int) parser.getLocation().getStreamOffset() - 1;

            if (server.decodedMethodParam != null)
            {
                server.decoder = decodeJsonRpcMethodWithParam;
            }
            else
            {
                server.decodedSkipObjectDepth = 1;
                server.decodedSkipObjectThen = decodeJsonRpcParamsEnd;
                server.decoder = decodeJsonRpcSkipObject;
            }

            progress = offset + server.decodedParamsProgress - server.decodedParserProgress;
        }

        return progress;
    }

    private int decodeJsonRpcMethodWithParam(
        McpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            switch (event)
            {
            case JsonParser.Event.KEY_NAME:
                final String key = parser.getString();
                if (server.decodedMethodParam != null && server.decodedMethodParam.equals(key))
                {
                    server.decoder = decodeJsonRpcMethodParamValue;
                }
                else if ("_meta".equals(key))
                {
                    server.decoder = decodeJsonRpcMetaStart;
                }
                else
                {
                    server.decodedSkipObjectThen = decodeJsonRpcMethodWithParam;
                    server.decoder = decodeJsonRpcParamsSkipValue;
                }
                break;
            case JsonParser.Event.END_OBJECT:
                server.decoder = decodeJsonRpcParamsEnd;
                break;
            default:
                server.onDecodeParseError(traceId, authorization);
                server.decoder = decodeIgnore;
                break decode;
            }
        }

        progress = offset + server.decodedParamsProgress - server.decodedParserProgress;

        return progress;
    }

    private int decodeJsonRpcParamsSkipValue(
        McpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            switch (event)
            {
            case JsonParser.Event.START_OBJECT:
                server.decodedSkipObjectDepth = 1;
                server.decoder = decodeJsonRpcSkipObject;
                break decode;
            case JsonParser.Event.VALUE_STRING:
            case JsonParser.Event.VALUE_NUMBER:
            case JsonParser.Event.VALUE_TRUE:
            case JsonParser.Event.VALUE_FALSE:
            case JsonParser.Event.VALUE_NULL:
                server.decoder = server.decodedSkipObjectThen;
                break;
            default:
                server.onDecodeParseError(traceId, authorization);
                server.decoder = decodeIgnore;
                break decode;
            }
        }

        progress = offset + server.decodedParamsProgress - server.decodedParserProgress;

        return progress;
    }

    private int decodeJsonRpcMethodParamValue(
        McpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            if (event != JsonParser.Event.VALUE_STRING)
            {
                server.onDecodeParseError(traceId, authorization);
                server.decoder = decodeIgnore;
                break decode;
            }

            final String value = parser.getString();
            if (server.contentLength < 0)
            {
                server.onDecodeInvalidRequest(traceId, authorization);
                server.decoder = decodeIgnore;
                break decode;
            }

            switch (server.decodedMethod)
            {
            case "tools/call":
                server.onDecodeToolsCall(value, traceId, authorization);
                break;
            case "prompts/get":
                server.onDecodePromptsGet(value, traceId, authorization);
                break;
            case "resources/read":
                server.onDecodeResourcesRead(value, traceId, authorization);
                break;
            case "resources/subscribe":
                server.onDecodeResourcesSubscribe(value, traceId, authorization);
                break;
            case "resources/unsubscribe":
                server.onDecodeResourcesUnsubscribe(value, traceId, authorization);
                break;
            }

            server.decoder = decodeJsonRpcMethodWithParam;

            progress = offset + server.decodedParamsProgress - server.decodedParserProgress;
        }

        return progress;
    }

    private int decodeJsonRpcMetaStart(
        McpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            if (event != JsonParser.Event.START_OBJECT)
            {
                server.onDecodeParseError(traceId, authorization);
                server.decoder = decodeIgnore;
                break decode;
            }

            server.decoder = decodeJsonRpcMetaNext;

            progress = offset + server.decodedParamsProgress - server.decodedParserProgress;
        }

        return progress;
    }

    private int decodeJsonRpcMetaNext(
        McpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            switch (event)
            {
            case JsonParser.Event.KEY_NAME:
                final String key = parser.getString();
                if ("progressToken".equals(key))
                {
                    server.decoder = decodeJsonRpcProgressToken;
                }
                else
                {
                    server.decoder = decodeJsonRpcParamsSkipValue;
                    server.decodedSkipObjectThen = decodeJsonRpcMetaNext;
                }
                break;
            case JsonParser.Event.END_OBJECT:
                server.decoder = decodeJsonRpcMethodWithParam;
                break;
            default:
                server.onDecodeParseError(traceId, authorization);
                server.decoder = decodeIgnore;
                break decode;
            }

            progress = offset + server.decodedParamsProgress - server.decodedParserProgress;
        }

        return progress;
    }

    private int decodeJsonRpcProgressToken(
        McpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        JsonParser parser = server.decodableJson;

        decode:
        if (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            if (event != JsonParser.Event.VALUE_STRING &&
                event != JsonParser.Event.VALUE_NUMBER)
            {
                server.onDecodeParseError(traceId, authorization);
                server.decoder = decodeIgnore;
                break decode;
            }

            server.decodedProgressToken = parser.getString();
            server.decoder = decodeJsonRpcMetaNext;

            progress = offset + server.decodedParamsProgress - server.decodedParserProgress;
        }

        return progress;
    }

    private int decodeJsonRpcParamsEnd(
        McpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        JsonParser parser = server.decodableJson;

        final int decodedParamsProgress = (int) parser.getLocation().getStreamOffset();
        if (decodedParamsProgress > server.decodedParamsProgress)
        {
            final int decodedOffset = offset + server.decodedParamsProgress - server.decodedParserProgress;
            final int decodedLimit = offset + decodedParamsProgress - server.decodedParserProgress;
            final int decodedProgress =
                server.decodedRequest.accept(traceId, authorization, buffer, decodedOffset, decodedLimit);

            server.decodedParamsProgress = decodedProgress - offset + server.decodedParserProgress;
        }

        progress = offset + server.decodedParamsProgress - server.decodedParserProgress;

        if (server.decodedParamsProgress == decodedParamsProgress)
        {
            server.decoder = decodeJsonRpcNext;
        }

        return progress;
    }

    private int decodeJsonRpcSkipObject(
        McpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        JsonParser parser = server.decodableJson;

        while (parser.hasNext())
        {
            final JsonParser.Event event = parser.next();
            if (event == JsonParser.Event.START_OBJECT)
            {
                server.decodedSkipObjectDepth++;
            }
            else if (event == JsonParser.Event.END_OBJECT)
            {
                server.decodedSkipObjectDepth--;
                if (server.decodedSkipObjectDepth == 0)
                {
                    server.decoder = server.decodedSkipObjectThen;
                    break;
                }
            }
        }

        final int decodedParamsProgress = (int) parser.getLocation().getStreamOffset();
        if (decodedParamsProgress > server.decodedParamsProgress)
        {
            final int decodedOffset = offset + server.decodedParamsProgress - server.decodedParserProgress;
            final int decodedLimit = offset + decodedParamsProgress - server.decodedParserProgress;
            final int decodedProgress =
                server.decodedRequest.accept(traceId, authorization, buffer, decodedOffset, decodedLimit);

            server.decodedParamsProgress = decodedProgress - offset + server.decodedParserProgress;
        }

        progress = offset + server.decodedParamsProgress - server.decodedParserProgress;

        return progress;
    }

    private int decodeIgnore(
        McpServer server,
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

    private final class McpServer
    {
        private final MessageConsumer net;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final long authorization;
        private Runnable deauthorize;
        private final long resolvedId;

        private McpLifecycleStream session;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private long replyBud;
        private int replyPad;

        private int state;

        private int decodeSlot = BufferPool.NO_SLOT;
        private int decodeSlotOffset;
        private int decodeSlotReserved;
        private int decodedParserProgress;

        private int encodeSlot = BufferPool.NO_SLOT;
        private int encodeSlotOffset;
        private long encodeSlotTraceId;

        private McpServerDecoder decoder;
        private boolean sseUpgrade;
        private boolean responseStarted;

        private JsonParserEx decodableJson;
        private String decodedMethod;
        private String decodedMethodParam;
        private String decodedId;
        private String decodedProgressToken;
        private String decodedAction;
        private int decodedParamsProgress;
        private McpServerRequestParamsConsumer decodedRequest;
        private McpServerDecoder decodedSkipObjectThen;
        private int decodedSkipObjectDepth;
        private int decodedClientCapabilities;
        private String decodedProtocolVersion;

        private McpRequestStream stream;

        private final McpBindingConfig binding;
        private final String redirectURI;
        private final String altSvc;
        private final int contentLength;
        private final long configuredTimeout;

        private McpServer(
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long authorization,
            Runnable deauthorize,
            long resolvedId,
            McpBindingConfig binding,
            McpLifecycleStream session,
            String redirectURI,
            String altSvc,
            int contentLength,
            long configuredTimeout)
        {
            this.net = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.authorization = authorization;
            this.deauthorize = deauthorize;
            this.resolvedId = resolvedId;
            this.binding = binding;
            this.session = session;
            this.decoder = decodeJsonRpc;
            this.initialMax = decodeMax;
            this.redirectURI = redirectURI;
            this.altSvc = altSvc;
            this.contentLength = contentLength;
            this.configuredTimeout = configuredTimeout;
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
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();

            initialSeq = sequence;
            initialAck = acknowledge;

            state = StreamState.openInitial(state);

            doNetWindow(traceId, authorization, 0, 0);
        }

        private void onNetData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = this.authorization;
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
            final long authorization = this.authorization;

            state = StreamState.closingInitial(state);

            if (StreamState.initialClosing(state) &&
                decodeSlot == BufferPool.NO_SLOT &&
                stream != null &&
                stream.elicitationId == null)
            {
                state = StreamState.closeInitial(state);
                stream.doAppEnd(traceId, authorization);
            }
        }

        private void doDeferredCloseInitial()
        {
            if (StreamState.initialClosing(state) &&
                !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
            }
        }

        private void onNetAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();
            final long authorization = this.authorization;

            cleanupDecodeSlot();

            if (stream != null)
            {
                if (sseUpgrade)
                {
                    stream.doAppChallenge(traceId, authorization, suspendedChallengeEx());
                }
                else
                {
                    stream.doAppAbort(traceId, authorization);
                }
            }
        }

        private void onNetFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final long traceId = flush.traceId();
            final long authorization = this.authorization;
            final long budgetId = flush.budgetId();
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
            else if (stream != null)
            {
                stream.doAppFlush(traceId, authorization, budgetId, reserved);
            }
        }

        private void onNetWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();
            final long authorization = this.authorization;
            final long budgetId = window.budgetId();
            final int padding = window.padding();

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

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
                stream.flushAppWindow(traceId, authorization, 0L, 0, encodeSlotOffset, encodeMax);
            }
        }

        private void onNetReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final long authorization = this.authorization;

            if (stream != null)
            {
                if (sseUpgrade)
                {
                    stream.doAppChallenge(traceId, authorization, suspendedChallengeEx());
                }
                else
                {
                    stream.doAppAbort(traceId, authorization);
                }
            }

            cleanupEncodeSlot();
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

                state = StreamState.openingReply(state);
            }
        }

        private void doNetBeginRejectedBearer(
            long traceId,
            long authorization,
            String status,
            String wwwAuthenticate)
        {
            doNetBegin(traceId, authorization, httpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(status))
                .headersItem(h -> h.name(HTTP_HEADER_WWW_AUTHENTICATE).value(wwwAuthenticate))
                .build());

            doNetEnd(traceId, authorization);
        }

        private boolean doNetRejectBearer(
            long traceId,
            long authorization,
            OctetsFW extension)
        {
            boolean rejected = false;
            final McpResetExFW resetEx = extension == null
                ? null
                : extension.get(mcpResetExRO::tryWrap);
            if (resetEx != null && resetEx.kind() == McpResetExFW.KIND_BEARER)
            {
                final McpBearerResetExFW bearer = resetEx.bearer();
                final String realm = bearer.realm().asString();
                final String scopes = bearer.scopes().asString();
                final String resourceMetadata = bearer.resourceMetadata().asString();
                final McpBearerError error = bearer.error().get();
                final String status = bearerChallengeStatus(error);
                final String wwwAuthenticate = bearerChallengeHeader(realm, scopes, resourceMetadata, error);
                doNetBeginRejectedBearer(traceId, authorization, status, wwwAuthenticate);
                events.authorizationFailed(traceId, routedId, realm, scopes, resourceMetadata,
                    McpAuthorizationError.valueOf(error.name()));
                rejected = true;
            }
            return rejected;
        }

        private boolean doNetRejectError(
            long traceId,
            long authorization,
            OctetsFW extension,
            String id)
        {
            boolean rejected = false;
            final McpResetExFW resetEx = extension == null
                ? null
                : extension.get(mcpResetExRO::tryWrap);
            if (resetEx != null && resetEx.kind() == McpResetExFW.KIND_ERROR && !StreamState.replyOpening(state))
            {
                final McpErrorResetExFW error = resetEx.error();
                doEncodeResponseErrorDeferred(traceId, authorization, httpBeginExRW
                    .wrap(codecBuffer, 0, codecBuffer.capacity())
                    .typeId(httpTypeId)
                    .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(STATUS_200))
                    .headersItem(h -> h.name(HTTP_HEADER_CONTENT_TYPE).value(CONTENT_TYPE_JSON))
                    .inject(this::injectAltSvc)
                    .build(),
                    id, error.code(), error.message().asString());
                rejected = true;
            }
            return rejected;
        }

        private boolean doNetRejectUnrouted(
            long traceId,
            long authorization)
        {
            final boolean rejected = decodedMethodParam != null && !StreamState.replyOpening(state);
            if (rejected)
            {
                decoder = decodeIgnore;
                cleanupDecodeSlot();
                onDecodeInvalidParams(traceId, authorization);
                doNetReset(traceId, authorization);
            }
            return rejected;
        }

        private void doNetData(
            long traceId,
            long authorization,
            DirectBufferEx payload)
        {
            doNetData(traceId, authorization, payload, 0, payload.capacity());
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

        private void doNetFlush(
            long traceId,
            long authorization,
            long budgetId,
            int reserved)
        {
            if (StreamState.initialOpened(state))
            {
                doFlush(net, originId, routedId, replyId,
                    replySeq, replyAck, state, replyMax, traceId, authorization,
                    budgetId, reserved);

                replySeq += reserved;
            }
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
            doNetReset(traceId, authorization, emptyRO);
        }

        private void doNetReset(
            long traceId,
            long authorization,
            Flyweight extension)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                doReset(net, originId, routedId, initialId,
                    initialSeq, initialAck, state, initialMax, traceId, authorization, extension);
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
            McpServerDecoder previous = null;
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

            if (StreamState.initialClosing(state) &&
                decodeSlot == BufferPool.NO_SLOT &&
                stream != null &&
                stream.elicitationId == null)
            {
                state = StreamState.closeInitial(state);
                stream.doAppEnd(traceId, authorization);
            }
        }

        private void onLifecycleInitialize(
            long traceId,
            long authorization)
        {
            final String sessionId = newSessionId();
            McpLifecycleStream session = new McpLifecycleStream(this, sessionId);
            sessions.put(session.sessionId, session);

            assert this.session == null;
            this.session = session;

            session.requestTimeout = (decodedClientCapabilities & CLIENT_ELICITATION_URL.value()) != 0
                ? configuredTimeout
                : 0L;

            final int clientCapabilities = decodedClientCapabilities;
            McpBeginExFW beginEx = mcpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(mcpTypeId)
                .lifecycle(i ->
                {
                    i.capabilities(clientCapabilities);
                    if (redirectURI != null)
                    {
                        i.authCallback(redirectURI);
                    }
                })
                .build();
            session.doAppBegin(traceId, authorization, beginEx);
        }

        private void onLifecycleInitialized(
            long traceId,
            long authorization)
        {
            assert session != null;
            events.sessionEstablished(traceId, routedId, session.sessionId);
        }

        private int onDecodeInitialize(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            final DirectBufferInputStreamEx input = new DirectBufferInputStreamEx();
            input.wrap(buffer, offset, limit - offset);
            final JsonObject paramsObject = Json.createReader(input).readObject();
            final McpInitializeParams params = McpInitializeParams.parse(paramsObject);

            if (params != null)
            {
                decodedProtocolVersion = params.protocolVersion();

                int capabilities = 0;
                final JsonValue elicitation = params.capabilities() != null
                    ? params.capabilities().get("elicitation")
                    : null;
                if (elicitation != null)
                {
                    capabilities |= CLIENT_ELICITATION.value() | CLIENT_ELICITATION_FORM.value();
                    if (elicitation.getValueType() == JsonValue.ValueType.OBJECT &&
                        elicitation.asJsonObject().containsKey("url"))
                    {
                        capabilities |= CLIENT_ELICITATION_URL.value();
                    }
                }
                decodedClientCapabilities = capabilities;

                onLifecycleInitialize(traceId, authorization);
            }
            else
            {
                onDecodeInvalidParams(traceId, authorization);
            }

            return limit;
        }

        private void doEncodeInitialize(
            long traceId,
            long authorization)
        {
            doEncodeResponseBegin(traceId, authorization, httpBeginExRW.wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(STATUS_200))
                .headersItem(h -> h.name(HTTP_HEADER_CONTENT_TYPE).value(CONTENT_TYPE_JSON))
                .headersItem(h -> h.name(HTTP_HEADER_SESSION).value(session.sessionId))
                .inject(this::injectAltSvc)
                .build());
            final String negotiatedVersion = decodedProtocolVersion != null &&
                SUPPORTED_PROTOCOL_VERSIONS.contains(decodedProtocolVersion)
                    ? decodedProtocolVersion
                    : MCP_PROTOCOL_VERSION;
            final String capabilitiesSubscribe = (session.serverCapabilities & SERVER_RESOURCES_SUBSCRIBE.value()) != 0
                ? INITIALIZE_RESPONSE_CAPABILITIES_SUBSCRIBE
                : "";
            String8FW payload = new String8FW(INITIALIZE_RESPONSE_PROTOCOL_PREFIX + negotiatedVersion +
                INITIALIZE_RESPONSE_CAPABILITIES_PREFIX +
                INITIALIZE_RESPONSE_CAPABILITIES_RESOURCES_PREFIX +
                capabilitiesSubscribe +
                INITIALIZE_RESPONSE_CAPABILITIES_SUFFIX +
                INITIALIZE_RESPONSE_SERVER_INFO_PREFIX + serverName +
                INITIALIZE_RESPONSE_VERSION_PREFIX + serverVersion + INITIALIZE_RESPONSE_SUFFIX);
            doEncodeResponseData(traceId, authorization, payload.value());
            doEncodeResponseEnd(traceId, authorization);
        }

        private void onDecodeNotifyInitialized(
            long traceId,
            long authorization)
        {
            doEncodeNotifyInitialized(traceId, authorization);
            onLifecycleInitialized(traceId, authorization);
        }

        private void doEncodeNotifyInitialized(
            long traceId,
            long authorization)
        {
            doNetBegin(traceId, authorization,
                httpBeginExRW.wrap(codecBuffer, 0, codecBuffer.capacity())
                    .typeId(httpTypeId)
                    .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(STATUS_202))
                    .inject(this::injectAltSvc)
                    .build());
            doNetEnd(traceId, authorization);
        }

        private void onDecodePing(
            long traceId,
            long authorization)
        {
            session.touch();

            doEncodeResponseBegin(traceId, authorization,
                httpBeginExRW.wrap(codecBuffer, 0, codecBuffer.capacity())
                    .typeId(httpTypeId)
                    .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(STATUS_200))
                    .headersItem(h -> h.name(HTTP_HEADER_CONTENT_TYPE).value(CONTENT_TYPE_JSON))
                    .headersItem(h -> h.name(HTTP_HEADER_SESSION).value(session.sessionId))
                    .inject(this::injectAltSvc)
                    .build());
            String8FW payload = new String8FW("{}");
            doEncodeResponseData(traceId, authorization, payload.value());
            doEncodeResponseEnd(traceId, authorization);
        }

        private void onDecodeToolsList(
            long traceId,
            long authorization)
        {
            McpBeginExFW beginEx = mcpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(mcpTypeId)
                .toolsList(t -> t
                    .sessionId(session.unifiedId)
                    .timeout(session.requestTimeout))
                .build();

            assert stream == null;
            stream = new McpRequestStream(session, this);
            stream.schemePipeline = JsonEx.stream(JsonEx.createParser())
                .transform(new McpSchemeExcluder("tools"))
                .into(JsonEx.createGenerator());
            stream.doAppBegin(traceId, authorization, beginEx);
        }

        private void onDecodeToolsCall(
            String name,
            long traceId,
            long authorization)
        {
            final int paramsLength = contentLength - decodedParamsProgress - 1;

            assert stream == null;
            stream = new McpRequestStream(session, this);
            stream.doAppBegin(traceId, authorization, toolsCallBeginEx(name, paramsLength));
        }

        private McpBeginExFW toolsCallBeginEx(
            String name,
            int paramsLength)
        {
            return mcpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(mcpTypeId)
                .toolsCall(t -> t
                    .sessionId(session.unifiedId)
                    .name(name)
                    .contentLength(paramsLength)
                    .timeout(session.requestTimeout))
                .build();
        }

        private void onDecodePromptsList(
            long traceId,
            long authorization)
        {
            McpBeginExFW beginEx = mcpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(mcpTypeId)
                .promptsList(p -> p
                    .sessionId(session.unifiedId)
                    .timeout(session.requestTimeout))
                .build();

            assert stream == null;
            stream = new McpRequestStream(session, this);
            stream.schemePipeline = JsonEx.stream(JsonEx.createParser())
                .transform(new McpSchemeExcluder("prompts"))
                .into(JsonEx.createGenerator());
            stream.doAppBegin(traceId, authorization, beginEx);
        }

        private void onDecodePromptsGet(
            String name,
            long traceId,
            long authorization)
        {
            final int paramsLength = contentLength - decodedParamsProgress - 1;
            McpBeginExFW beginEx = mcpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(mcpTypeId)
                .promptsGet(p -> p
                    .sessionId(session.unifiedId)
                    .name(name)
                    .contentLength(paramsLength)
                    .timeout(session.requestTimeout))
                .build();

            assert stream == null;
            stream = new McpRequestStream(session, this);
            stream.doAppBegin(traceId, authorization, beginEx);
        }

        private void onDecodeResourcesList(
            long traceId,
            long authorization)
        {
            McpBeginExFW beginEx = mcpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(mcpTypeId)
                .resourcesList(r -> r
                    .sessionId(session.unifiedId)
                    .timeout(session.requestTimeout))
                .build();

            assert stream == null;
            stream = new McpRequestStream(session, this);
            stream.schemePipeline = JsonEx.stream(JsonEx.createParser())
                .transform(new McpSchemeExcluder("resources"))
                .into(JsonEx.createGenerator());
            stream.doAppBegin(traceId, authorization, beginEx);
        }

        private void onDecodeResourcesTemplatesList(
            long traceId,
            long authorization)
        {
            McpBeginExFW beginEx = mcpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(mcpTypeId)
                .resourcesTemplatesList(r -> r
                    .sessionId(session.unifiedId)
                    .timeout(session.requestTimeout))
                .build();

            assert stream == null;
            stream = new McpRequestStream(session, this);
            stream.schemePipeline = JsonEx.stream(JsonEx.createParser())
                .transform(new McpSchemeExcluder("resourceTemplates"))
                .into(JsonEx.createGenerator());
            stream.doAppBegin(traceId, authorization, beginEx);
        }

        private void onDecodeResourcesRead(
            String uri,
            long traceId,
            long authorization)
        {
            final int paramsLength = contentLength - decodedParamsProgress - 1;
            McpBeginExFW beginEx = mcpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(mcpTypeId)
                .resourcesRead(r -> r
                    .sessionId(session.unifiedId)
                    .uri(uri)
                    .contentLength(paramsLength)
                    .timeout(session.requestTimeout))
                .build();

            assert stream == null;
            stream = new McpRequestStream(session, this);
            stream.doAppBegin(traceId, authorization, beginEx);
        }

        private void onDecodeResourcesSubscribe(
            String uri,
            long traceId,
            long authorization)
        {
            final int paramsLength = contentLength - decodedParamsProgress - 1;
            McpBeginExFW beginEx = mcpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(mcpTypeId)
                .resourcesSubscribe(r -> r
                    .sessionId(session.unifiedId)
                    .uri(uri)
                    .contentLength(paramsLength)
                    .timeout(session.requestTimeout))
                .build();

            assert stream == null;
            stream = new McpRequestStream(session, this);
            stream.doAppBegin(traceId, authorization, beginEx);
        }

        private void onDecodeResourcesUnsubscribe(
            String uri,
            long traceId,
            long authorization)
        {
            final int paramsLength = contentLength - decodedParamsProgress - 1;
            McpBeginExFW beginEx = mcpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(mcpTypeId)
                .resourcesUnsubscribe(r -> r
                    .sessionId(session.unifiedId)
                    .uri(uri)
                    .contentLength(paramsLength)
                    .timeout(session.requestTimeout))
                .build();

            assert stream == null;
            stream = new McpRequestStream(session, this);
            stream.doAppBegin(traceId, authorization, beginEx);
        }

        private void onDecodeRequestId(
            String requestId)
        {
            if (stream != null)
            {
                stream.requestId = requestId;
                session.requests.put(requestId, stream);
            }
        }

        private int onDecodeRequestParams(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            int progress = offset;
            if (stream != null)
            {
                progress = stream.doAppData(traceId, authorization, buffer, offset, limit);
            }
            return progress;
        }

        private int onDecodeNotifyCancelled(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            DirectBufferInputStreamEx input = new DirectBufferInputStreamEx();
            input.wrap(buffer, offset, limit - offset);
            JsonObject paramsObject = Json.createReader(input).readObject();
            McpNotifyCanceledParams params = McpNotifyCanceledParams.parse(paramsObject);

            assert session != null;

            McpRequestStream request = params.requestId() != null
                ? session.requests.get(params.requestId().toString())
                : null;
            if (request != null)
            {
                request.doAppCancel(traceId, authorization);
            }

            doEncodeNotifyCanceled(traceId, authorization);

            return limit;
        }

        private void onDecodeElicitResponse(
            long traceId,
            long authorization,
            String correlationId,
            String action)
        {
            assert session != null;

            McpRequestStream request = session.elicitRequests.remove(correlationId);
            if (request != null)
            {
                request.doAppFlushElicitResponse(traceId, authorization, correlationId, action);
            }
            else
            {
                session.doAppFlushElicitResponse(traceId, authorization, correlationId, action);
            }

            doEncodeNotifyCanceled(traceId, authorization);
        }

        private void doEncodeNotifyCanceled(
            long traceId,
            long authorization)
        {
            doNetBegin(traceId, authorization,
                httpBeginExRW.wrap(codecBuffer, 0, codecBuffer.capacity())
                    .typeId(httpTypeId)
                    .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(STATUS_202))
                    .headersItem(h -> h.name(HTTP_HEADER_CONTENT_TYPE).value(CONTENT_TYPE_JSON))
                    .headersItem(h -> h.name(HTTP_HEADER_SESSION).value(session.sessionId))
                    .inject(this::injectAltSvc)
                    .build());
            doNetEnd(traceId, authorization);
        }

        private void onDecodeParseError(
            long traceId,
            long authorization)
        {
            doEncodeResponseError(traceId, authorization,
                httpBeginExRW.wrap(codecBuffer, 0, codecBuffer.capacity())
                    .typeId(httpTypeId)
                    .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(STATUS_200))
                    .headersItem(h -> h.name(HTTP_HEADER_CONTENT_TYPE).value(CONTENT_TYPE_JSON))
                    .inject(this::injectAltSvc)
                    .build(),
                -32700,
                "Parse error");
        }

        private void onDecodeInvalidRequest(
            long traceId,
            long authorization)
        {
            doEncodeResponseError(traceId, authorization,
                httpBeginExRW.wrap(codecBuffer, 0, codecBuffer.capacity())
                    .typeId(httpTypeId)
                    .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(STATUS_200))
                    .headersItem(h -> h.name(HTTP_HEADER_CONTENT_TYPE).value(CONTENT_TYPE_JSON))
                    .inject(this::injectAltSvc)
                    .build(),
                -32600,
                "Invalid request");
        }

        private void onDecodeSessionNotFound(
            long traceId,
            long authorization)
        {
            doNetBegin(traceId, authorization,
                httpBeginExRW.wrap(codecBuffer, 0, codecBuffer.capacity())
                    .typeId(httpTypeId)
                    .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(STATUS_404))
                    .inject(this::injectAltSvc)
                    .build());
            doNetEnd(traceId, authorization);
        }

        private void onDecodeMethodNotFound(
            long traceId,
            long authorization)
        {
            doEncodeResponseError(traceId, authorization,
                httpBeginExRW.wrap(codecBuffer, 0, codecBuffer.capacity())
                    .typeId(httpTypeId)
                    .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(STATUS_200))
                    .headersItem(h -> h.name(HTTP_HEADER_CONTENT_TYPE).value(CONTENT_TYPE_JSON))
                    .inject(this::injectAltSvc)
                    .build(),
                -32601,
                "Method not found");
        }

        private void onDecodeInvalidParams(
            long traceId,
            long authorization)
        {
            doEncodeResponseError(traceId, authorization,
                httpBeginExRW.wrap(codecBuffer, 0, codecBuffer.capacity())
                    .typeId(httpTypeId)
                    .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(STATUS_200))
                    .headersItem(h -> h.name(HTTP_HEADER_CONTENT_TYPE).value(CONTENT_TYPE_JSON))
                    .inject(this::injectAltSvc)
                    .build(),
                -32602,
                "Invalid params");
        }

        private void onAppChallenge(
            long traceId,
            long authorization)
        {
            sseUpgrade = true;
            doNetBegin(traceId, authorization, httpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(STATUS_200))
                .headersItem(h -> h.name(HTTP_HEADER_CONTENT_TYPE).value(CONTENT_TYPE_EVENT_STREAM))
                .headersItem(h -> h.name(HTTP_HEADER_SESSION).value(session.sessionId))
                .inject(this::injectAltSvc)
                .build());
        }

        private void doEncodeResponseBegin(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyOpening(state))
            {
                final String contentType = sseUpgrade ? CONTENT_TYPE_EVENT_STREAM : CONTENT_TYPE_JSON;
                doEncodeResponseBegin(traceId, authorization, httpBeginExRW.wrap(codecBuffer, 0, codecBuffer.capacity())
                    .typeId(httpTypeId)
                    .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(STATUS_200))
                    .headersItem(h -> h.name(HTTP_HEADER_CONTENT_TYPE).value(contentType))
                    .inject(this::injectAltSvc)
                    .build());
            }
        }

        private void doEncodeResponseBegin(
            long traceId,
            long authorization,
            Flyweight extension)
        {
            doNetBegin(traceId, authorization, extension);
        }

        private void doEncodeRequestEvent(
            long traceId,
            long authorization,
            String streamIdPrefix,
            McpFlushExFW flushEx)
        {
            switch (flushEx.kind())
            {
            case McpFlushExFW.KIND_RESUMABLE:
                final String16FW resumableId = flushEx.resumable().id();
                doNetEvent(traceId, authorization, COMPLETE,
                    eventExId(streamIdPrefix, resumableId.value(), Math.max(resumableId.length(), 0)),
                    codecBuffer, 0, 0);
                break;
            case McpFlushExFW.KIND_PROGRESS:
                final McpProgressFlushExFW progress = flushEx.progress();
                final String16FW progressId = progress.id();
                final HttpDataExFW progressEx = eventExId(streamIdPrefix, progressId.value(), Math.max(progressId.length(), 0));
                doNetEvent(traceId, authorization, COMPLETE, progressEx,
                    codecBuffer, 0, encodeProgressBody(codecBuffer, 0, progress));
                break;
            case McpFlushExFW.KIND_SUSPEND:
                final long requestRetry = flushEx.suspend().retry();
                if (requestRetry > 0)
                {
                    doNetEvent(traceId, authorization, COMPLETE, eventExRetry(requestRetry), codecBuffer, 0, 0);
                }
                break;
            default:
                break;
            }
        }

        private void doEncodeResponsePreamble(
            long traceId,
            long authorization)
        {
            if (!responseStarted)
            {
                responseStarted = true;
                int codecLimit = codecBuffer.putStringWithoutLengthAscii(0, JSON_RPC_RESULT_PREFIX);
                codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, decodedId);
                codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, JSON_RPC_RESULT_MIDDLE);
                if (sseUpgrade)
                {
                    doNetEvent(traceId, authorization, INIT, null, codecBuffer, 0, codecLimit);
                }
                else
                {
                    doNetData(traceId, authorization, codecBuffer, 0, codecLimit);
                }
            }
        }

        private void doEncodeElicitCreateDataEvent(
            long traceId,
            long authorization,
            String elicitSeq,
            String correlationId,
            String elicitationId,
            String url,
            String message)
        {
            final HttpDataExFW extension = eventExId(decodedId, elicitSeq);
            int codecLimit = 0;
            if (correlationId != null)
            {
                codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, "{\"jsonrpc\":\"2.0\",\"id\":");
                codecLimit += encodeJsonRpcId(codecBuffer, codecLimit, correlationId);
                codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit,
                    ",\"method\":\"elicitation/create\",\"params\":{\"mode\":\"url\",\"elicitationId\":\"");
            }
            else
            {
                codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit,
                    "{\"jsonrpc\":\"2.0\",\"method\":\"elicitation/create\",\"params\":{\"mode\":\"url\",\"elicitationId\":\"");
            }
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, elicitationId);
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, "\",\"url\":\"");
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, url);
            if (message != null)
            {
                codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, "\",\"message\":\"");
                codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, message);
            }
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, "\"}}");
            doNetEvent(traceId, authorization, COMPLETE, extension, codecBuffer, 0, codecLimit);
        }

        private void doEncodeElicitCompleteNotification(
            long traceId,
            long authorization,
            String elicitationId)
        {
            int codecLimit = codecBuffer.putStringWithoutLengthAscii(0,
                "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/elicitation/complete\",\"params\":{\"elicitationId\":\"");
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, elicitationId);
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, "\"}}");
            doNetEvent(traceId, authorization, COMPLETE, null, codecBuffer, 0, codecLimit);
        }

        private void doEncodeResponseUrlRequired(
            long traceId,
            long authorization,
            String url,
            String elicitationId)
        {
            doNetBegin(traceId, authorization, httpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(STATUS_200))
                .headersItem(h -> h.name(HTTP_HEADER_CONTENT_TYPE).value(CONTENT_TYPE_JSON))
                .headersItem(h -> h.name(HTTP_HEADER_SESSION).value(session.sessionId))
                .inject(this::injectAltSvc)
                .build());
            final int codecLimit = encodeUrlRequiredError(0, url, elicitationId);
            doNetData(traceId, authorization, codecBuffer, 0, codecLimit);
            doEncodeResponseEnd(traceId, authorization);
        }

        private int encodeUrlRequiredError(
            int offset,
            String url,
            String elicitationId)
        {
            int codecLimit = offset;
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, JSON_RPC_ERROR_PREFIX);
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, decodedId);
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, JSON_RPC_ERROR_CODE);
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, JSON_RPC_ERROR_CODE_URL_REQUIRED);
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, JSON_RPC_ERROR_MESSAGE);
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, JSON_RPC_ERROR_MESSAGE_URL_REQUIRED);
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, JSON_RPC_ERROR_DATA_URL_PREFIX);
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, url);
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, JSON_RPC_ERROR_DATA_URL_MIDDLE);
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, elicitationId);
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, JSON_RPC_ERROR_DATA_URL_SUFFIX);
            return codecLimit - offset;
        }

        private void doEncodeResponseData(
            long traceId,
            long authorization,
            DirectBufferEx payload)
        {
            doEncodeResponsePreamble(traceId, authorization);
            if (sseUpgrade)
            {
                doNetEvent(traceId, authorization, 0, null, payload, 0, payload.capacity());
            }
            else
            {
                doNetData(traceId, authorization, payload);
            }
        }

        private void doEncodeResponsePostamble(
            long traceId,
            long authorization)
        {
            final int codecLimit = codecBuffer.putStringWithoutLengthAscii(0, "}");
            if (sseUpgrade)
            {
                doNetEvent(traceId, authorization, FIN, null, codecBuffer, 0, codecLimit);
            }
            else
            {
                doNetData(traceId, authorization, codecBuffer, 0, codecLimit);
            }
        }

        private void doEncodeResponseEnd(
            long traceId,
            long authorization)
        {
            if (responseStarted)
            {
                doEncodeResponsePostamble(traceId, authorization);
            }

            state = StreamState.closingReply(state);

            if (encodeSlot == BufferPool.NO_SLOT)
            {
                doNetEnd(traceId, authorization);
            }
        }

        private void doEncodeResponseError(
            long traceId,
            long authorization,
            Flyweight extension,
            int code,
            String message)
        {
            doNetBegin(traceId, authorization, extension);

            final int codecLimit = codecBuffer.putStringWithoutLengthAscii(0,
                "{\"jsonrpc\":\"2.0\",\"id\":%s,\"error\":{\"code\":%d,\"message\":\"%s\"}}"
                    .formatted(decodedId, code, message));
            doNetPayload(traceId, authorization, codecBuffer, 0, codecLimit);

            state = StreamState.closingReply(state);
            if (encodeSlot == BufferPool.NO_SLOT)
            {
                doNetEnd(traceId, authorization);
            }
        }

        private void doEncodeResponseErrorDeferred(
            long traceId,
            long authorization,
            Flyweight extension,
            String id,
            int code,
            String message)
        {
            doNetBegin(traceId, authorization, extension);

            final int codecLimit = codecBuffer.putStringWithoutLengthAscii(0,
                "{\"jsonrpc\":\"2.0\",\"id\":%s,\"error\":{\"code\":%d,\"message\":\"%s\"}}"
                    .formatted(id, code, message));
            doNetPayload(traceId, authorization, codecBuffer, 0, codecLimit);

            state = StreamState.closingReply(state);
            if (encodeSlot == NO_SLOT)
            {
                doNetEnd(traceId, authorization);
            }
        }

        private void doNetEvent(
            long traceId,
            long authorization,
            int flags,
            HttpDataExFW extension,
            DirectBufferEx payload,
            int payloadOffset,
            int payloadLength)
        {
            final int length = putEventRecord(eventBuffer, 0, flags, extension, payload, payloadOffset, payloadLength);
            doNetData(traceId, authorization, eventBuffer, 0, length);
        }

        private void doNetPayload(
            long traceId,
            long authorization,
            DirectBufferEx payload,
            int payloadOffset,
            int payloadLength)
        {
            if (sseUpgrade)
            {
                doNetEvent(traceId, authorization, COMPLETE, null, payload, payloadOffset, payloadLength);
            }
            else
            {
                doNetData(traceId, authorization, payload, payloadOffset, payloadLength);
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
            final int length;

            if (sseUpgrade)
            {
                length = doDataEvents(net, originId, routedId, replyId, replySeq, replyAck, state, replyMax, replyPad, replyBud,
                    traceId, authorization, (MutableDirectBufferEx) buffer, offset, limit);
                replySeq += eventReserved;
            }
            else
            {
                final int replyWin = replyMax - (int)(replySeq - replyAck);
                length = Math.max(Math.min(replyWin - replyPad, maxLength), 0);

                if (length > 0)
                {
                    final int reserved = length + replyPad;

                    assert replyBud == 0L;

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
                stream.flushAppWindow(traceId, authorization, 0L, 0, encodeSlotOffset, encodeMax);
            }
        }

        private void cleanupDecodeSlot()
        {
            if (decodeSlot != BufferPool.NO_SLOT)
            {
                decodePool.release(decodeSlot);
                decodeSlot = BufferPool.NO_SLOT;
                decodeSlotOffset = 0;
                decodeSlotReserved = 0;
            }
        }

        private void cleanupEncodeSlot()
        {
            if (encodeSlot != BufferPool.NO_SLOT)
            {
                encodePool.release(encodeSlot);
                encodeSlot = BufferPool.NO_SLOT;
                encodeSlotOffset = 0;
                encodeSlotTraceId = 0;
            }
        }

        private void cleanupNet(
            long traceId,
            long authorization)
        {
            doNetReset(traceId, authorization);
            doNetAbort(traceId, authorization);
        }

        private void injectAltSvc(
            HttpBeginExFW.Builder builder)
        {
            if (altSvc != null)
            {
                builder.headersItem(h -> h.name(HTTP_HEADER_ALT_SVC).value(altSvc));
            }
        }
    }

    private final class McpShutdownHandler
    {
        private final MessageConsumer net;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final String altSvc;

        private McpLifecycleStream session;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private int state;

        private McpShutdownHandler(
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long resolvedId,
            McpLifecycleStream session,
            String altSvc)
        {
            this.net = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.session = session;
            this.altSvc = altSvc;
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
            final int maximum = begin.maximum();

            initialSeq = sequence;
            initialAck = acknowledge;
            initialMax = maximum;

            state = StreamState.openInitial(state);
            doNetWindow(traceId, authorization, 0, 0);

            session.doAppEnd(traceId, authorization);

            doNetBegin(traceId, authorization, httpBeginExRW.wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(STATUS_200))
                .inject(this::injectAltSvc)
                .build());
        }

        private void onNetData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();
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
                initialAck = initialSeq;
                doNetWindow(traceId, authorization, budgetId, 0);
            }
        }

        private void onNetEnd(
            EndFW end)
        {
            final long traceId = end.traceId();
            final long authorization = end.authorization();

            state = StreamState.closingInitial(state);

            doNetEnd(traceId, authorization);
        }

        private void onNetAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            doNetAbort(traceId, authorization);
        }

        private void onNetReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final long authorization = reset.authorization();

            doNetReset(traceId, authorization);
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

                state = StreamState.openingReply(state);
            }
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
        }

        private void doNetAbort(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                state = StreamState.abortingReply(state);
                doAbort(net, originId, routedId, replyId,
                    replySeq, replyAck, state, replyMax, traceId, authorization);
            }
        }

        private void doNetWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding)
        {
            state = StreamState.openInitial(state);

            doWindow(net, originId, routedId, initialId,
                initialSeq, initialAck, state, decodeMax, traceId, authorization, budgetId, padding);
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
        }

        private void cleanupNet(
            long traceId,
            long authorization)
        {
            doNetReset(traceId, authorization);
            doNetAbort(traceId, authorization);
        }

        private void injectAltSvc(
            HttpBeginExFW.Builder builder)
        {
            if (altSvc != null)
            {
                builder.headersItem(h -> h.name(HTTP_HEADER_ALT_SVC).value(altSvc));
            }
        }
    }

    private final class McpRejectHandler
    {
        private final MessageConsumer net;
        private final String status;

        private McpRejectHandler(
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
                doReset(net, begin.originId(), begin.routedId(), begin.streamId(),
                    begin.sequence(), begin.acknowledge(), StreamState.closeInitial(StreamState.openingInitial(0)), 0,
                    begin.traceId(), begin.authorization(), httpResetExRW
                        .wrap(codecBuffer, 0, codecBuffer.capacity())
                        .typeId(httpTypeId)
                        .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(status))
                        .build());
            }
        }
    }

    private final class McpBearerRejectHandler
    {
        private final MessageConsumer net;
        private final McpBearerError error;

        private long originId;
        private long routedId;
        private long initialId;

        private long initialSeq;
        private long initialAck;
        private int state;

        private McpBearerRejectHandler(
            MessageConsumer sender,
            McpBearerError error)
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
                onNetEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onNetAbort(abort);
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

            state = StreamState.openingInitial(state);
            state = StreamState.openInitial(state);
            doWindow(net, originId, routedId, initialId, initialSeq, initialAck, state, decodeMax,
                traceId, authorization, 0L, 0);

            final String status = bearerChallengeStatus(error);
            final String wwwAuthenticate = bearerChallengeHeader(null, null, null, error);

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
                state = StreamState.openInitial(state);
                doWindow(net, originId, routedId, initialId, initialSeq, initialAck, state, decodeMax,
                    traceId, authorization, budgetId, 0);
            }
        }

        private void onNetEnd(
            EndFW end)
        {
            initialSeq = end.sequence();
            initialAck = initialSeq;
        }

        private void onNetAbort(
            AbortFW abort)
        {
            initialSeq = abort.sequence();
            initialAck = initialSeq;
        }
    }

    private final class McpAuthCallbackHandler
    {
        private final MessageConsumer net;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final String path;
        private final String callbackURL;
        private final String altSvc;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private int state;

        private McpAuthCallbackHandler(
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            String path,
            String callbackURL,
            String altSvc)
        {
            this.net = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.path = path;
            this.callbackURL = callbackURL;
            this.altSvc = altSvc;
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
            initialMax = begin.maximum();

            state = StreamState.openInitial(state);
            doNetWindow(traceId, authorization, 0, 0);
        }

        private void onNetData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final long budgetId = data.budgetId();

            initialSeq = sequence + data.reserved();

            if (initialSeq > initialAck + decodeMax)
            {
                cleanupNet(traceId, authorization);
            }
            else
            {
                initialAck = initialSeq;
                doNetWindow(traceId, authorization, budgetId, 0);
            }
        }

        private void onNetEnd(
            EndFW end)
        {
            final long traceId = end.traceId();
            final long authorization = end.authorization();

            state = StreamState.closingInitial(state);

            final McpElicitation resolved = resolveElicitation(path);

            if (resolved != null && resolved.held != null)
            {
                final McpRequestStream held = resolved.held;
                held.doAppFlushElicitCallback(traceId, authorization, stripElicitState(callbackURL), resolved.correlationId);
                held.doAppEnd(traceId, authorization);
                held.server.doDeferredCloseInitial();
                doNetReply200(traceId, authorization, AUTH_CALLBACK_OK_BODY);
            }
            else if (resolved != null)
            {
                resolved.session.doAppFlushElicitCallback(traceId, authorization, stripElicitState(callbackURL),
                    resolved.correlationId);
                doNetReply200(traceId, authorization, AUTH_CALLBACK_OK_BODY);
            }
            else
            {
                doNetReply(traceId, authorization, STATUS_410, AUTH_CALLBACK_GONE_BODY);
            }
        }

        private void doNetReply200(
            long traceId,
            long authorization,
            String bodyText)
        {
            doNetReply(traceId, authorization, STATUS_200, bodyText);
        }

        private void doNetReply(
            long traceId,
            long authorization,
            String status,
            String bodyText)
        {
            doNetBegin(traceId, authorization, httpBeginExRW.wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(status))
                .headersItem(h -> h.name(HTTP_HEADER_CONTENT_TYPE).value(CONTENT_TYPE_TEXT_PLAIN))
                .inject(this::injectAltSvc)
                .build());

            final byte[] body = bodyText.getBytes(StandardCharsets.UTF_8);
            codecBuffer.putBytes(0, body);
            doNetData(traceId, authorization, 0L, body.length, codecBuffer, 0, body.length);

            doNetEnd(traceId, authorization);
        }

        private McpElicitation resolveElicitation(
            String requestPath)
        {
            McpElicitation resolved = null;
            if (requestPath != null)
            {
                final int queryAt = requestPath.indexOf('?');
                if (queryAt >= 0)
                {
                    final String stateValue = extractQueryParam(requestPath, queryAt + 1, "state");
                    if (stateValue != null)
                    {
                        final int firstDotAt = stateValue.indexOf('.');
                        final int secondDotAt = firstDotAt > 0 ? stateValue.indexOf('.', firstDotAt + 1) : -1;
                        if (secondDotAt > firstDotAt)
                        {
                            final String resolvedSessionId = stateValue.substring(0, firstDotAt);
                            final String resolvedElicitationId = stateValue.substring(firstDotAt + 1, secondDotAt);
                            final McpLifecycleStream session = sessions.get(resolvedSessionId);
                            if (session != null)
                            {
                                resolved = session.elicitations.remove(resolvedElicitationId);
                            }
                        }
                    }
                }
            }
            return resolved;
        }

        private void onNetAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            doNetAbort(traceId, authorization);
        }

        private void onNetReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final long authorization = reset.authorization();

            doNetReset(traceId, authorization);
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

                state = StreamState.openingReply(state);
            }
        }

        private void doNetData(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            DirectBufferEx buffer,
            int offset,
            int length)
        {
            doData(net, originId, routedId, replyId,
                replySeq, replyAck, state, replyMax, traceId, authorization,
                COMPLETE, budgetId, reserved, buffer, offset, length);
            replySeq += reserved;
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
        }

        private void doNetAbort(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                state = StreamState.abortingReply(state);
                doAbort(net, originId, routedId, replyId,
                    replySeq, replyAck, state, replyMax, traceId, authorization);
            }
        }

        private void doNetWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding)
        {
            state = StreamState.openInitial(state);

            doWindow(net, originId, routedId, initialId,
                initialSeq, initialAck, state, decodeMax, traceId, authorization, budgetId, padding);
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
        }

        private void cleanupNet(
            long traceId,
            long authorization)
        {
            doNetReset(traceId, authorization);
            doNetAbort(traceId, authorization);
        }

        private void injectAltSvc(
            HttpBeginExFW.Builder builder)
        {
            if (altSvc != null)
            {
                builder.headersItem(h -> h.name(HTTP_HEADER_ALT_SVC).value(altSvc));
            }
        }
    }

    private final class McpElicitation
    {
        private final McpLifecycleStream session;
        private final McpRequestStream held;
        private final String correlationId;

        private McpElicitation(
            McpLifecycleStream session,
            McpRequestStream held,
            String correlationId)
        {
            this.session = session;
            this.held = held;
            this.correlationId = correlationId;
        }
    }

    private final class McpLifecycleStream
    {
        private final String sessionId;
        private final String identity;
        private String unifiedId;
        private final Object2ObjectHashMap<String, McpRequestStream> requests;
        private final Object2ObjectHashMap<String, McpRequestStream> elicitRequests;
        private final Object2ObjectHashMap<String, McpElicitation> elicitations;

        private final McpServer server;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private MessageConsumer app;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private long replySeq;
        private long replyAck;
        private int replyMax;

        private long lastActiveAt;
        private long inactiveId = Signaler.NO_CANCEL_ID;
        private McpEventStream sse;
        private boolean eventsUnsupported;
        private int serverCapabilities;
        private long requestTimeout;

        private McpLifecycleStream(
            McpServer server,
            String sessionId)
        {
            this.server = server;
            this.sessionId = sessionId;
            this.identity = server.binding.guard != null ? server.binding.guard.identity(server.authorization) : null;
            this.requests = new Object2ObjectHashMap<>();
            this.elicitRequests = new Object2ObjectHashMap<>();
            this.elicitations = new Object2ObjectHashMap<>();
            this.originId = server.routedId;
            this.routedId = server.resolvedId;
            this.initialId = supplyInitialId.applyAsLong(server.resolvedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
        }

        private void doAppBegin(
            long traceId,
            long authorization,
            Flyweight extension)
        {
            touch();

            app = newStream(this::onAppMessage, originId, routedId, initialId,
                initialSeq, initialAck, state, initialMax, traceId, authorization, 0,
                extension);

            state = StreamState.openingInitial(state);

            scheduleInactivity(traceId);
        }

        private void touch()
        {
            lastActiveAt = clock.millis();
        }

        private void scheduleInactivity(
            long traceId)
        {
            final long at = lastActiveAt + inactivityTimeoutMillis;
            inactiveId = signaler.signalAt(at, originId, routedId, initialId,
                traceId, INACTIVE_SIGNAL_ID, 0);
        }

        private void cancelInactivity()
        {
            if (inactiveId != Signaler.NO_CANCEL_ID)
            {
                signaler.cancel(inactiveId);
                inactiveId = Signaler.NO_CANCEL_ID;
            }
        }

        private void doAppEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                doEnd(app, originId, routedId, initialId,
                    initialSeq, initialAck, state, initialMax,
                    traceId, authorization);
            }
        }

        private void doAppResume(
            long traceId,
            long authorization,
            String lastEventId)
        {
            final McpChallengeExFW resumeEx = mcpChallengeExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(mcpTypeId)
                .resume(b ->
                {
                    if (lastEventId != null)
                    {
                        b.id(lastEventId);
                    }
                })
                .build();
            doAppChallenge(traceId, authorization, resumeEx);
        }

        private void doAppAbort(
            long traceId,
            long authorization)
        {
            if (StreamState.initialOpened(state) &&
                !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                state = StreamState.abortingInitial(state);
                doAbort(app, originId, routedId, initialId,
                    initialSeq, initialAck, state, initialMax,
                    traceId, authorization);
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
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                doReset(app, originId, routedId, replyId,
                    replySeq, replyAck, state, replyMax,
                    traceId, authorization, emptyRO);
            }
        }

        private void doAppChallenge(
            long traceId,
            long authorization,
            Flyweight extension)
        {
            doChallenge(app, originId, routedId, replyId,
                replySeq, replyAck, state, replyMax,
                traceId, authorization, extension);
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
            case SignalFW.TYPE_ID:
                final SignalFW signal = signalRO.wrap(buffer, index, index + length);
                onAppSignal(signal);
                break;
            case ChallengeFW.TYPE_ID:
                final ChallengeFW challenge = challengeRO.wrap(buffer, index, index + length);
                onAppChallenge(challenge);
                break;
            default:
                break;
            }
        }

        private void onAppChallenge(
            ChallengeFW challenge)
        {
            final long traceId = challenge.traceId();
            final long authorization = challenge.authorization();
            final OctetsFW extension = challenge.extension();

            McpChallengeExFW challengeEx = null;
            if (extension.sizeof() > 0)
            {
                challengeEx = mcpChallengeExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit());
            }

            if (challengeEx != null && challengeEx.kind() == McpChallengeExFW.KIND_ELICIT_CREATE)
            {
                onAppChallengeElicitCreate(traceId, authorization, challengeEx.elicitCreate());
            }
        }

        private void onAppChallengeElicitCreate(
            long traceId,
            long authorization,
            McpElicitCreateChallengeExFW elicitCreate)
        {
            final String elicitationId = elicitCreate.id().asString();
            final String url = elicitCreate.url().asString();
            final String message = elicitCreate.message().asString();
            final String correlationId = elicitCreate.correlationId().asString();

            final boolean broker = isBrokerElicit(url, server.redirectURI);
            final String emitUrl = broker
                ? manipulateElicitUrl(url, sessionId, elicitationId)
                : url;

            if (broker)
            {
                elicitations.put(elicitationId, new McpElicitation(this, null, correlationId));
            }

            if (sse != null)
            {
                sse.doEncodeElicitCreateNotifyEvent(traceId, authorization,
                    correlationId, elicitationId, emitUrl, message);
            }
        }

        private void doAppFlushElicitResponse(
            long traceId,
            long authorization,
            String correlationId,
            String action)
        {
            final McpElicitAction elicitAction = McpElicitAction.valueOf(action.toUpperCase());
            final McpFlushExFW flushEx = mcpFlushExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(mcpTypeId)
                .elicitResponse(b -> b.correlationId(correlationId).action(a -> a.set(elicitAction)))
                .build();

            doFlush(app, originId, routedId, initialId,
                initialSeq, initialAck, state, initialMax, traceId, authorization,
                0L, 0, flushEx);
        }

        private void doAppFlushElicitCallback(
            long traceId,
            long authorization,
            String callbackURL,
            String correlationId)
        {
            final McpFlushExFW flushEx = mcpFlushExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(mcpTypeId)
                .elicitCallback(b ->
                {
                    b.url(callbackURL);
                    if (correlationId != null)
                    {
                        b.correlationId(correlationId);
                    }
                })
                .build();

            doFlush(app, originId, routedId, initialId,
                initialSeq, initialAck, state, initialMax, traceId, authorization,
                0L, 0, flushEx);
        }

        private void onAppBegin(
            BeginFW begin)
        {
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();
            final OctetsFW extension = begin.extension();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge <= replyAck;

            replySeq = sequence;
            replyAck = acknowledge;

            assert replyAck <= replySeq;

            touch();

            final McpBeginExFW beginEx = extension.get(mcpBeginExRO::tryWrap);
            if (beginEx != null && beginEx.kind() == KIND_LIFECYCLE)
            {
                serverCapabilities = beginEx.lifecycle().capabilities();
                unifiedId = beginEx.lifecycle().sessionId().asString();
            }
            assert unifiedId != null;

            server.doEncodeInitialize(traceId, authorization);

            doAppWindow(traceId, authorization, 0L, 0);
        }

        private void onAppSignal(
            SignalFW signal)
        {
            if (signal.signalId() != INACTIVE_SIGNAL_ID)
            {
                return;
            }

            final long traceId = signal.traceId();
            final long authorization = signal.authorization();
            final long now = clock.millis();
            final long shutdownAt = lastActiveAt + inactivityTimeoutMillis;

            if (shutdownAt <= now)
            {
                inactiveId = Signaler.NO_CANCEL_ID;
                requests.values().stream()
                    .forEach(r -> r.doAppCancel(traceId, authorization));
                requests.clear();
                if (sse != null)
                {
                    sse.doNetEnd(traceId, authorization);
                    sse = null;
                }
                doAppEnd(traceId, authorization);
                sessions.remove(sessionId);
                events.sessionClosed(traceId, routedId, sessionId, "inactivity timeout");
            }
            else
            {
                inactiveId = signaler.signalAt(shutdownAt, originId, routedId, initialId,
                    traceId, INACTIVE_SIGNAL_ID, 0);
            }
        }

        private void onAppFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final long traceId = flush.traceId();
            final long authorization = flush.authorization();
            final int reserved = flush.reserved();
            final OctetsFW extension = flush.extension();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge <= replyAck;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            touch();

            if (replySeq > replyAck + decodeMax)
            {
                cleanupApp(traceId, authorization);
            }
            else if (sse != null && extension.sizeof() > 0)
            {
                final McpFlushExFW flushEx =
                    mcpFlushExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit());
                if (flushEx != null)
                {
                    onAppFlushEx(flushEx, traceId, authorization);
                }
            }
        }

        private void onAppFlushEx(
            McpFlushExFW flushEx,
            long traceId,
            long authorization)
        {
            switch (flushEx.kind())
            {
            case McpFlushExFW.KIND_RESUMABLE:
                if (sse != null)
                {
                    if (!StreamState.replyOpening(sse.state))
                    {
                        sse.doNetBeginAccepted(traceId, authorization);
                    }
                    final String16FW resumableId = flushEx.resumable().id();
                    if (resumableId != null && resumableId.length() != -1)
                    {
                        sse.doEncodeNotifyEvent(traceId, authorization, LIFECYCLE_STREAM_ID_PREFIX,
                            resumableId, null);
                    }
                }
                break;
            case McpFlushExFW.KIND_TOOLS_LIST_CHANGED:
                sse.doEncodeNotifyEvent(traceId, authorization, LIFECYCLE_STREAM_ID_PREFIX,
                    flushEx.toolsListChanged().id(), NOTIFICATIONS_TOOLS_LIST_CHANGED_BYTES);
                break;
            case McpFlushExFW.KIND_PROMPTS_LIST_CHANGED:
                sse.doEncodeNotifyEvent(traceId, authorization, LIFECYCLE_STREAM_ID_PREFIX,
                    flushEx.promptsListChanged().id(), NOTIFICATIONS_PROMPTS_LIST_CHANGED_BYTES);
                break;
            case McpFlushExFW.KIND_RESOURCES_LIST_CHANGED:
                sse.doEncodeNotifyEvent(traceId, authorization, LIFECYCLE_STREAM_ID_PREFIX,
                    flushEx.resourcesListChanged().id(), NOTIFICATIONS_RESOURCES_LIST_CHANGED_BYTES);
                break;
            case McpFlushExFW.KIND_RESOURCES_UPDATED:
                sse.doEncodeNotifyResourcesUpdated(traceId, authorization, LIFECYCLE_STREAM_ID_PREFIX,
                    flushEx.resourcesUpdated());
                break;
            case McpFlushExFW.KIND_ELICIT_COMPLETE:
                if (sse != null)
                {
                    sse.doEncodeElicitCompleteNotification(traceId, authorization,
                        flushEx.elicitComplete().id().asString());
                }
                break;
            case McpFlushExFW.KIND_SUSPEND:
                final long suspendRetry = flushEx.suspend().retry();
                if (suspendRetry == SUSPEND_RETRY_NEVER)
                {
                    eventsUnsupported = true;
                }
                if (sse != null)
                {
                    if (!StreamState.replyOpening(sse.state))
                    {
                        if (suspendRetry == SUSPEND_RETRY_NEVER)
                        {
                            sse.doNetBeginRejected(traceId, authorization, STATUS_405);
                        }
                        else
                        {
                            sse.doNetBeginAccepted(traceId, authorization);
                            if (suspendRetry > 0)
                            {
                                sse.doEncodeRetryEvent(traceId, authorization, suspendRetry);
                            }
                            sse.doNetEnd(traceId, authorization);
                        }
                    }
                    else
                    {
                        if (suspendRetry > 0)
                        {
                            sse.doEncodeRetryEvent(traceId, authorization, suspendRetry);
                        }
                        sse.doNetEnd(traceId, authorization);
                    }
                }
                break;
            default:
                break;
            }
        }

        private void onAppEnd(
            EndFW end)
        {
            final long traceId = end.traceId();
            final long authorization = end.authorization();

            state = StreamState.closeReply(state);

            doAppEnd(traceId, authorization);

            onAppClosed(traceId, authorization);
        }

        private void onAppAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            state = StreamState.closeReply(state);

            doAppAbort(traceId, authorization);

            onAppClosed(traceId, authorization);
        }

        private void onAppWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();

            initialSeq = sequence;
            initialAck = acknowledge;
            initialMax = maximum;

            state = StreamState.openInitial(state);
        }

        private void onAppReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final long authorization = reset.authorization();
            final OctetsFW extension = reset.extension();

            state = StreamState.closeInitial(state);

            if (!StreamState.replyOpening(server.state))
            {
                if (!server.doNetRejectBearer(traceId, authorization, extension))
                {
                    server.doNetReset(traceId, authorization);
                }
            }
            else if (sse != null && !StreamState.replyOpening(sse.state))
            {
                sse.doNetRejectBearer(traceId, authorization, extension);
            }

            doAppReset(traceId, authorization);

            onAppClosed(traceId, authorization);
        }

        private void cleanupApp(
            long traceId,
            long authorization)
        {
            doAppReset(traceId, authorization);
            doAppAbort(traceId, authorization);
        }

        private void onAppClosed(
            long traceId,
            long authorization)
        {
            if (StreamState.closed(state))
            {
                requests.values().stream()
                    .forEach(r -> r.doAppCancel(traceId, authorization));
                requests.clear();
                if (sse != null)
                {
                    sse.doNetEnd(traceId, authorization);
                    sse = null;
                }
                cancelInactivity();
                sessions.remove(sessionId);
            }
        }
    }

    private final class McpEventStream
    {
        private final MessageConsumer net;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final long authorization;
        private Runnable deauthorize;
        private final McpLifecycleStream session;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private long replyBud;
        private int replyPad;

        private int state;

        private int encodeSlot = BufferPool.NO_SLOT;
        private int encodeSlotOffset;
        private long encodeSlotTraceId;

        private boolean endPending;
        private boolean responseStarted;

        private final McpRequestStream request;
        private final String lastEventId;
        private final String altSvc;

        private McpEventStream(
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long authorization,
            Runnable deauthorize,
            McpLifecycleStream session,
            McpRequestStream request,
            String lastEventId,
            String altSvc)
        {
            this.net = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.authorization = authorization;
            this.deauthorize = deauthorize;
            this.session = session;
            this.request = request;
            this.lastEventId = lastEventId;
            this.initialMax = decodeMax;
            this.altSvc = altSvc;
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
                onNetClientEnd(end);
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
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();
            final long traceId = begin.traceId();

            initialSeq = sequence;
            initialAck = acknowledge;

            state = StreamState.openInitial(state);

            if (request != null)
            {
                if (request.sse != null)
                {
                    request.sse.doNetEnd(traceId, authorization);
                }
                request.sse = this;
                request.doAppResume(traceId, authorization, lastEventId);
            }
            else
            {
                if (session.sse != null)
                {
                    session.sse.doNetEnd(traceId, authorization);
                }
                session.sse = this;
                session.doAppResume(traceId, authorization, lastEventId);
            }
        }

        private void doNetBeginAccepted(
            long traceId,
            long authorization)
        {
            doNetWindow(traceId, authorization, 0, 0);

            doNetBegin(traceId, authorization, httpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(STATUS_200))
                .headersItem(h -> h.name(HTTP_HEADER_CONTENT_TYPE).value(CONTENT_TYPE_EVENT_STREAM))
                .headersItem(h -> h.name(HTTP_HEADER_SESSION).value(session.sessionId))
                .inject(this::injectAltSvc)
                .build());
        }

        private void doNetBeginRejected(
            long traceId,
            long authorization,
            String status)
        {
            doNetBegin(traceId, authorization, httpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(status))
                .inject(this::injectAltSvc)
                .build());

            doNetEnd(traceId, authorization);
        }

        private boolean doNetRejectBearer(
            long traceId,
            long authorization,
            OctetsFW extension)
        {
            boolean rejected = false;
            final McpResetExFW resetEx = extension == null
                ? null
                : extension.get(mcpResetExRO::tryWrap);
            if (resetEx != null && resetEx.kind() == McpResetExFW.KIND_BEARER)
            {
                final McpBearerResetExFW bearer = resetEx.bearer();
                final String realm = bearer.realm().asString();
                final String scopes = bearer.scopes().asString();
                final String resourceMetadata = bearer.resourceMetadata().asString();
                final McpBearerError error = bearer.error().get();
                final String status = bearerChallengeStatus(error);
                final String wwwAuthenticate = bearerChallengeHeader(realm, scopes, resourceMetadata, error);
                doNetWindow(traceId, authorization, 0, 0);
                doNetBegin(traceId, authorization, httpBeginExRW
                    .wrap(codecBuffer, 0, codecBuffer.capacity())
                    .typeId(httpTypeId)
                    .headersItem(h -> h.name(HTTP_HEADER_STATUS).value(status))
                    .headersItem(h -> h.name(HTTP_HEADER_WWW_AUTHENTICATE).value(wwwAuthenticate))
                    .inject(this::injectAltSvc)
                    .build());
                doNetEnd(traceId, authorization);
                events.authorizationFailed(traceId, routedId, realm, scopes, resourceMetadata,
                    McpAuthorizationError.valueOf(error.name()));
                rejected = true;
            }
            return rejected;
        }

        private void onNetData(
            DataFW data)
        {
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            cleanupNet(traceId, authorization);
        }

        private void onNetClientEnd(
            EndFW end)
        {
            state = StreamState.closeInitial(state);
        }

        private void onNetAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            state = StreamState.closeInitial(state);

            notifySuspendedToSession(traceId);

            doNetAbort(traceId, authorization);
        }

        private void onNetWindow(
            WindowFW window)
        {
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();
            final long authorization = window.authorization();
            final long budgetId = window.budgetId();
            final int padding = window.padding();

            replyAck = acknowledge;
            replyMax = maximum;
            replyBud = budgetId;
            replyPad = padding;

            if (encodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx buffer = encodePool.buffer(encodeSlot);
                final int limit = encodeSlotOffset;
                encodeNet(encodeSlotTraceId, authorization, buffer, 0, limit);
            }

            if (endPending && encodeSlot == NO_SLOT)
            {
                endPending = false;
                doNetEnd(traceId, authorization);
            }
        }

        private void onNetReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final long authorization = reset.authorization();

            notifySuspendedToSession(traceId);

            cleanupNet(traceId, authorization);
        }

        private void notifySuspendedToSession(
            long traceId)
        {
            if (request != null)
            {
                if (request.sse == this)
                {
                    request.sse = null;
                    request.doAppChallenge(traceId, authorization, suspendedChallengeEx());
                }
            }
            else if (session.sse == this)
            {
                session.sse = null;
                session.doAppChallenge(traceId, authorization, suspendedChallengeEx());
            }
        }

        private void doEncodeEventData(
            long traceId,
            long authorization,
            DirectBufferEx payload,
            int payloadOffset,
            int payloadLength,
            int flags)
        {
            if (StreamState.replyClosed(state))
            {
                return;
            }

            doNetEvent(traceId, authorization, flags, null, payload, payloadOffset, payloadLength);
        }

        private void doEncodeNotifyEvent(
            long traceId,
            long authorization,
            String streamIdPrefix,
            String16FW id,
            byte[] body)
        {
            if (StreamState.replyClosed(state))
            {
                return;
            }

            final HttpDataExFW extension = id != null && id.length() >= 0
                ? eventExId(streamIdPrefix, id.value(), id.length())
                : null;

            final int length = body != null ? body.length : 0;
            if (length > 0)
            {
                codecBuffer.putBytes(0, body);
            }

            doNetEvent(traceId, authorization, COMPLETE, extension, codecBuffer, 0, length);
        }

        private void doEncodeNotifyResourcesUpdated(
            long traceId,
            long authorization,
            String streamIdPrefix,
            McpResourcesUpdatedFlushExFW resourcesUpdated)
        {
            if (StreamState.replyClosed(state))
            {
                return;
            }

            final String16FW id = resourcesUpdated.id();
            final HttpDataExFW extension = eventExId(streamIdPrefix, id.value(), Math.max(id.length(), 0));
            final int length = encodeResourcesUpdatedBody(codecBuffer, 0, resourcesUpdated);

            doNetEvent(traceId, authorization, COMPLETE, extension, codecBuffer, 0, length);
        }

        private void doEncodeElicitCreateNotifyEvent(
            long traceId,
            long authorization,
            String correlationId,
            String elicitationId,
            String url,
            String message)
        {
            if (StreamState.replyClosed(state))
            {
                return;
            }

            if (!StreamState.replyOpening(state))
            {
                doNetBeginAccepted(traceId, authorization);
            }

            int codecLimit = 0;
            if (correlationId != null)
            {
                codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, "{\"jsonrpc\":\"2.0\",\"id\":");
                codecLimit += encodeJsonRpcId(codecBuffer, codecLimit, correlationId);
                codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit,
                    ",\"method\":\"elicitation/create\",\"params\":{\"mode\":\"url\",\"elicitationId\":\"");
            }
            else
            {
                codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit,
                    "{\"jsonrpc\":\"2.0\",\"method\":\"elicitation/create\",\"params\":{\"mode\":\"url\",\"elicitationId\":\"");
            }
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, elicitationId);
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, "\",\"url\":\"");
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, url);
            if (message != null)
            {
                codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, "\",\"message\":\"");
                codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, message);
            }
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, "\"}}");

            doNetEvent(traceId, authorization, COMPLETE, null, codecBuffer, 0, codecLimit);
        }

        private void doEncodeElicitCompleteNotification(
            long traceId,
            long authorization,
            String elicitationId)
        {
            if (StreamState.replyClosed(state))
            {
                return;
            }

            if (!StreamState.replyOpening(state))
            {
                doNetBeginAccepted(traceId, authorization);
            }

            int codecLimit = codecBuffer.putStringWithoutLengthAscii(0,
                "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/elicitation/complete\",\"params\":{\"elicitationId\":\"");
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, elicitationId);
            codecLimit += codecBuffer.putStringWithoutLengthAscii(codecLimit, "\"}}");

            doNetEvent(traceId, authorization, COMPLETE, null, codecBuffer, 0, codecLimit);
        }

        private void doEncodeProgressEvent(
            long traceId,
            long authorization,
            String streamIdPrefix,
            McpProgressFlushExFW progress)
        {
            if (StreamState.replyClosed(state))
            {
                return;
            }

            final String16FW id = progress.id();
            final HttpDataExFW extension = eventExId(streamIdPrefix, id.value(), Math.max(id.length(), 0));
            final int length = encodeProgressBody(codecBuffer, 0, progress);

            doNetEvent(traceId, authorization, COMPLETE, extension, codecBuffer, 0, length);
        }

        private void doEncodeResponseSseData(
            long traceId,
            long authorization,
            String requestId,
            DirectBufferEx payload)
        {
            if (StreamState.replyClosed(state))
            {
                return;
            }

            if (responseStarted)
            {
                doNetEvent(traceId, authorization, 0, null, payload, 0, payload.capacity());
            }
            else
            {
                responseStarted = true;

                int progress0 = 0;
                progress0 += codecBuffer.putStringWithoutLengthAscii(progress0, JSON_RPC_RESULT_PREFIX);
                progress0 += codecBuffer.putStringWithoutLengthAscii(progress0, requestId);
                progress0 += codecBuffer.putStringWithoutLengthAscii(progress0, JSON_RPC_RESULT_MIDDLE);
                codecBuffer.putBytes(progress0, payload, 0, payload.capacity());
                progress0 += payload.capacity();

                doNetEvent(traceId, authorization, INIT, null, codecBuffer, 0, progress0);
            }
        }

        private void doEncodeResponseSsePostamble(
            long traceId,
            long authorization)
        {
            if (StreamState.replyClosed(state) || !responseStarted)
            {
                return;
            }

            final int length = codecBuffer.putStringWithoutLengthAscii(0, "}");

            doNetEvent(traceId, authorization, FIN, null, codecBuffer, 0, length);
        }

        private void doEncodeRetryEvent(
            long traceId,
            long authorization,
            long retry)
        {
            if (StreamState.replyClosed(state))
            {
                return;
            }

            doNetEvent(traceId, authorization, COMPLETE, eventExRetry(retry), codecBuffer, 0, 0);
        }

        private void doNetEvent(
            long traceId,
            long authorization,
            int flags,
            HttpDataExFW extension,
            DirectBufferEx payload,
            int payloadOffset,
            int payloadLength)
        {
            final int length = putEventRecord(eventBuffer, 0, flags, extension, payload, payloadOffset, payloadLength);
            doNetData(traceId, authorization, eventBuffer, 0, length);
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

        private void doNetEnd(
            long traceId,
            long authorization)
        {
            if (encodeSlot != NO_SLOT)
            {
                endPending = true;
                return;
            }

            if (session.sse == this)
            {
                session.sse = null;
            }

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
            if (session.sse == this)
            {
                session.sse = null;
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

        private void doNetWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding)
        {
            state = StreamState.openInitial(state);
            doWindow(net, originId, routedId, initialId,
                initialSeq, initialAck, state, initialMax, traceId, authorization, budgetId, padding, FRAMING_CAPABILITIES_MASK);
        }

        private void encodeNet(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            final int maxLength = limit - offset;
            final int length = doDataEvents(net, originId, routedId, replyId, replySeq, replyAck, state, replyMax, replyPad,
                replyBud,
                traceId, authorization, (MutableDirectBufferEx) buffer, offset, limit);

            replySeq += eventReserved;
            assert replySeq <= replyAck + replyMax;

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
                    encodeSlotTraceId = traceId;
                }
            }
            else
            {
                cleanupEncodeSlot();
            }
        }

        private void cleanupEncodeSlot()
        {
            if (encodeSlot != BufferPool.NO_SLOT)
            {
                encodePool.release(encodeSlot);
                encodeSlot = BufferPool.NO_SLOT;
                encodeSlotOffset = 0;
                encodeSlotTraceId = 0;
            }
        }

        private void cleanupNet(
            long traceId,
            long authorization)
        {
            doNetReset(traceId, authorization);
            doNetAbort(traceId, authorization);
        }

        private void onNetClosed()
        {
            deauthorize.run();
            deauthorize = NOOP;
        }

        private void injectAltSvc(
            HttpBeginExFW.Builder builder)
        {
            if (altSvc != null)
            {
                builder.headersItem(h -> h.name(HTTP_HEADER_ALT_SVC).value(altSvc));
            }
        }
    }

    private final class McpRequestStream
    {
        private final McpLifecycleStream session;
        private String requestId;
        private final McpServer server;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private MessageConsumer app;

        McpEventStream sse;

        private String elicitationId;
        private String elicitUrl;
        private String elicitCorrelationId;
        private int elicitSeq;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private int initialPad;
        private long initialBud;
        private long replySeq;
        private long replyAck;
        private int replyMax;

        // non-null only for tools/list, where it strips securitySchemes from the reply (SEP-1488 pending)
        private JsonPipeline schemePipeline;
        private boolean schemePipelineReset;
        private int decodeSlot = NO_SLOT;
        private int decodeSlotOffset;

        private McpRequestStream(
            McpLifecycleStream session,
            McpServer server)
        {
            this.session = session;
            this.server = server;
            this.originId = server.routedId;
            this.routedId = server.resolvedId;
            assert session.unifiedId != null;
            this.initialId = supplyInitialIdAffinity.applyAsLong(
                server.resolvedId, sessionIdAffinity.applyAsLong(session.unifiedId));
            this.replyId = supplyReplyId.applyAsLong(initialId);
        }

        private void doAppBegin(
            long traceId,
            long authorization,
            Flyweight extension)
        {
            session.touch();

            app = newStream(this::onAppMessage, originId, routedId, initialId,
                initialSeq, initialAck, state, initialMax, traceId, authorization, 0,
                extension);

            state = StreamState.openingInitial(state);
        }

        private int doAppData(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            int initialNoAck = (int)(initialSeq - initialAck);
            int length = Math.min(Math.max(initialMax - initialNoAck - initialPad, 0), limit - offset);

            if (length > 0)
            {
                final int reserved = length + initialPad;

                session.touch();

                doData(app, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, COMPLETE, initialBud, reserved, buffer, offset, length);

                initialSeq += reserved;
                assert initialSeq <= initialAck + initialMax;
            }

            return offset + length;
        }

        private void doAppFlush(
            long traceId,
            long authorization,
            long budgetId,
            int reserved)
        {
            if (StreamState.initialOpened(state))
            {
                doFlush(app, originId, routedId, initialId,
                    initialSeq, initialAck, state, initialMax, traceId, authorization,
                    budgetId, reserved);
            }
        }

        private void doAppFlushElicitCallback(
            long traceId,
            long authorization,
            String callbackURL,
            String correlationId)
        {
            final McpFlushExFW flushEx = mcpFlushExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(mcpTypeId)
                .elicitCallback(b ->
                {
                    b.url(callbackURL);
                    if (correlationId != null)
                    {
                        b.correlationId(correlationId);
                    }
                })
                .build();

            doFlush(app, originId, routedId, initialId,
                initialSeq, initialAck, state, initialMax, traceId, authorization,
                0L, 0, flushEx);
        }

        private void doAppFlushElicitResponse(
            long traceId,
            long authorization,
            String correlationId,
            String action)
        {
            final McpElicitAction elicitAction = McpElicitAction.valueOf(action.toUpperCase());
            final McpFlushExFW flushEx = mcpFlushExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(mcpTypeId)
                .elicitResponse(b -> b.correlationId(correlationId).action(a -> a.set(elicitAction)))
                .build();

            doFlush(app, originId, routedId, initialId,
                initialSeq, initialAck, state, initialMax, traceId, authorization,
                0L, 0, flushEx);
        }

        private void doAppEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state) &&
                StreamState.replyClosed(state))
            {
                state = StreamState.closeInitial(state);
                doEnd(app, originId, routedId, initialId,
                    initialSeq, initialAck, state, initialMax,
                    traceId, authorization);

                cleanupRequest();
            }
        }

        private void doAppAbort(
            long traceId,
            long authorization)
        {
            if (StreamState.initialOpened(state) &&
                !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                state = StreamState.abortingInitial(state);
                doAbort(app, originId, routedId, initialId,
                    initialSeq, initialAck, state, initialMax,
                    traceId, authorization);

                if (StreamState.replyClosed(state))
                {
                    cleanupRequest();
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
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                cleanupDecodeSlot();
                doReset(app, originId, routedId, replyId,
                    replySeq, replyAck, state, replyMax,
                    traceId, authorization, emptyRO);

                if (StreamState.initialClosed(state))
                {
                    cleanupRequest();
                }
            }
        }

        private void cleanupRequest()
        {
            cleanupDecodeSlot();

            if (requestId != null)
            {
                session.requests.remove(requestId);
            }

            if (elicitCorrelationId != null)
            {
                session.elicitRequests.remove(elicitCorrelationId);
                elicitCorrelationId = null;
            }
        }

        private void doAppCancel(
            long traceId,
            long authorization)
        {
            server.doEncodeResponseBegin(traceId, authorization);
            server.doNetAbort(traceId, authorization);
            doAppReset(traceId, authorization);
            doAppAbort(traceId, authorization);
        }

        void doAppChallenge(
            long traceId,
            long authorization,
            Flyweight extension)
        {
            doChallenge(app, originId, routedId, replyId,
                replySeq, replyAck, state, replyMax,
                traceId, authorization, extension);
        }

        void doAppResume(
            long traceId,
            long authorization,
            String lastEventId)
        {
            final McpChallengeExFW resumeEx = mcpChallengeExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(mcpTypeId)
                .resume(b ->
                {
                    if (lastEventId != null)
                    {
                        b.id(lastEventId);
                    }
                })
                .build();
            doAppChallenge(traceId, authorization, resumeEx);
        }

        private void flushAppWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding,
            int minReplyNoAck,
            int minReplyMax)
        {
            if (app != null)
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

        private void onAppChallenge(
            ChallengeFW challenge)
        {
            final long traceId = challenge.traceId();
            final long authorization = challenge.authorization();
            final OctetsFW extension = challenge.extension();

            McpChallengeExFW challengeEx = null;
            if (extension.sizeof() > 0)
            {
                challengeEx = mcpChallengeExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit());
            }

            if (sse == null && StreamState.replyOpening(server.state) && !server.sseUpgrade)
            {
                cleanupApp(traceId, authorization);
            }
            else if (challengeEx != null && challengeEx.kind() == McpChallengeExFW.KIND_ELICIT_CREATE)
            {
                onAppChallengeElicitCreate(traceId, authorization, challengeEx.elicitCreate());
            }
            else
            {
                server.onAppChallenge(traceId, authorization);
            }
        }

        private void onAppChallengeElicitCreate(
            long traceId,
            long authorization,
            McpElicitCreateChallengeExFW elicitCreate)
        {
            final String resolvedElicitationId = elicitCreate.id().asString();
            final String url = elicitCreate.url().asString();
            final String message = elicitCreate.message().asString();
            final String correlationId = elicitCreate.correlationId().asString();

            final boolean broker = isBrokerElicit(url, server.redirectURI);
            final String emitUrl = broker
                ? manipulateElicitUrl(url, session.sessionId, resolvedElicitationId)
                : url;

            elicitationId = resolvedElicitationId;
            elicitUrl = emitUrl;
            elicitCorrelationId = correlationId;

            if (broker && session.requestTimeout <= 0L)
            {
                server.doEncodeResponseUrlRequired(traceId, authorization, emitUrl, resolvedElicitationId);
                doAppReset(traceId, authorization);
                doAppAbort(traceId, authorization);
            }
            else
            {
                if (correlationId != null)
                {
                    session.elicitRequests.put(correlationId, this);
                }
                if (broker)
                {
                    session.elicitations.put(resolvedElicitationId, new McpElicitation(session, this, correlationId));
                }

                server.onAppChallenge(traceId, authorization);
                server.doEncodeElicitCreateDataEvent(traceId, authorization, Integer.toString(++elicitSeq),
                    correlationId, resolvedElicitationId, emitUrl, message);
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

            session.touch();

            if (!server.sseUpgrade && server.decodedProgressToken != null)
            {
                server.sseUpgrade = true;
            }

            if (server.sseUpgrade || session.requestTimeout == 0L)
            {
                server.doEncodeResponseBegin(traceId, authorization);
            }

            flushAppWindow(traceId, authorization, 0L, 0, 0, encodeMax);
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

            session.touch();

            if (replySeq > replyAck + encodeMax)
            {
                cleanupApp(traceId, authorization);
            }
            else if (payload != null)
            {
                final DirectBufferEx body = excludeSchemes(traceId, authorization, payload);
                if (body.capacity() > 0)
                {
                    if (sse != null)
                    {
                        sse.doEncodeResponseSseData(traceId, authorization, requestId, body);
                    }
                    else
                    {
                        server.doEncodeResponseBegin(traceId, authorization);
                        server.doEncodeResponseData(traceId, authorization, body);
                    }
                }
            }
        }

        // strips securitySchemes from a tools/list reply (schemePipeline set), else forwards the payload as-is;
        // bytes the pipeline leaves unconsumed stay in the decode slot ahead of the next payload
        private DirectBufferEx excludeSchemes(
            long traceId,
            long authorization,
            OctetsFW payload)
        {
            DirectBufferEx body = payload.value();
            if (schemePipeline != null)
            {
                if (!schemePipelineReset)
                {
                    schemePipeline.reset();
                    schemePipelineReset = true;
                }

                DirectBufferEx source = body;
                int sourceLimit = body.capacity();
                if (decodeSlot != NO_SLOT)
                {
                    final MutableDirectBufferEx slot = decodePool.buffer(decodeSlot);
                    slot.putBytes(decodeSlotOffset, body, 0, body.capacity());
                    sourceLimit += decodeSlotOffset;
                    source = slot;
                }

                final JsonPipelineResult result = schemePipeline.transform(
                    source, 0, sourceLimit, false, schemeStaging, 0, schemeStaging.capacity());
                schemeStagingView.wrap(schemeStaging, 0, result.produced());

                switch (result.status())
                {
                case STARVED:
                    final int unconsumed = sourceLimit - result.consumed();
                    if (unconsumed == 0)
                    {
                        cleanupDecodeSlot();
                    }
                    else
                    {
                        if (decodeSlot == NO_SLOT)
                        {
                            decodeSlot = decodePool.acquire(initialId);
                        }

                        if (decodeSlot == NO_SLOT)
                        {
                            cleanupApp(traceId, authorization);
                            schemeStagingView.wrap(schemeStaging, 0, 0);
                        }
                        else
                        {
                            final MutableDirectBufferEx slot = decodePool.buffer(decodeSlot);
                            slot.putBytes(0, source, result.consumed(), unconsumed);
                            decodeSlotOffset = unconsumed;
                        }
                    }
                    break;
                case REJECTED:
                case SUSPENDED:
                    cleanupApp(traceId, authorization);
                    schemeStagingView.wrap(schemeStaging, 0, 0);
                    break;
                default:
                    cleanupDecodeSlot();
                    break;
                }

                body = schemeStagingView;
            }
            return body;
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

        private void onAppFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final long traceId = flush.traceId();
            final long authorization = flush.authorization();
            final int reserved = flush.reserved();
            final OctetsFW extension = flush.extension();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge <= replyAck;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            final McpFlushExFW flushEx = extension.get(mcpFlushExRO::tryWrap);

            if (replySeq > replyAck + decodeMax)
            {
                cleanupApp(traceId, authorization);
            }
            else if (!server.sseUpgrade)
            {
                if (flushEx == null || flushEx.kind() != McpFlushExFW.KIND_RESUMABLE)
                {
                    cleanupApp(traceId, authorization);
                }
            }
            else if (flushEx != null)
            {
                if (flushEx.kind() == McpFlushExFW.KIND_ELICIT_COMPLETE)
                {
                    onAppFlushElicitComplete(traceId, authorization, flushEx.elicitComplete());
                }
                else if (sse != null)
                {
                    encodeRequestEventViaEventStream(traceId, authorization, flushEx);
                }
                else
                {
                    server.doEncodeRequestEvent(traceId, authorization, requestId, flushEx);
                }
            }
        }

        private void onAppFlushElicitComplete(
            long traceId,
            long authorization,
            McpElicitCompleteFlushExFW elicitComplete)
        {
            final String resolvedElicitationId = elicitComplete.id().asString();

            if (elicitationId != null)
            {
                session.elicitations.remove(elicitationId);
                elicitationId = null;
            }

            if (elicitCorrelationId != null)
            {
                session.elicitRequests.remove(elicitCorrelationId);
                elicitCorrelationId = null;
            }

            server.doEncodeElicitCompleteNotification(traceId, authorization, resolvedElicitationId);
        }

        private void encodeRequestEventViaEventStream(
            long traceId,
            long authorization,
            McpFlushExFW flushEx)
        {
            switch (flushEx.kind())
            {
            case McpFlushExFW.KIND_RESUMABLE:
                if (!StreamState.replyOpening(sse.state))
                {
                    sse.doNetBeginAccepted(traceId, authorization);
                }
                final String16FW resumableId = flushEx.resumable().id();
                if (resumableId != null && resumableId.length() != -1)
                {
                    sse.doEncodeNotifyEvent(traceId, authorization, requestId,
                        resumableId, null);
                }
                break;
            case McpFlushExFW.KIND_PROGRESS:
                sse.doEncodeProgressEvent(traceId, authorization, requestId, flushEx.progress());
                break;
            case McpFlushExFW.KIND_SUSPEND:
                final long requestRetry = flushEx.suspend().retry();
                if (!StreamState.replyOpening(sse.state))
                {
                    sse.doNetBeginAccepted(traceId, authorization);
                }
                if (requestRetry > 0)
                {
                    sse.doEncodeRetryEvent(traceId, authorization, requestRetry);
                }
                sse.doNetEnd(traceId, authorization);
                break;
            default:
                break;
            }
        }

        private void onAppEnd(
            EndFW end)
        {
            final long traceId = end.traceId();
            final long authorization = end.authorization();

            state = StreamState.closeReply(state);
            cleanupDecodeSlot();

            if (sse != null)
            {
                sse.doEncodeResponseSsePostamble(traceId, authorization);
                sse.doNetEnd(traceId, authorization);
            }
            else
            {
                server.doEncodeResponseBegin(traceId, authorization);
                server.doEncodeResponseEnd(traceId, authorization);
            }

            doAppEnd(traceId, authorization);
        }

        private void onAppAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            cleanupDecodeSlot();
            server.doEncodeResponseBegin(traceId, authorization);
            server.doNetAbort(traceId, authorization);

            doAppAbort(traceId, authorization);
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
            assert budgetId == 0L;

            initialAck = acknowledge;
            initialMax = maximum;
            initialBud = budgetId;
            initialPad = padding;

            state = StreamState.openInitial(state);

            server.decodeNet(traceId, authorization, budgetId);
        }

        private void onAppReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final long authorization = reset.authorization();
            final OctetsFW extension = reset.extension();

            if (!server.doNetRejectError(traceId, authorization, extension, requestId) &&
                !server.doNetRejectBearer(traceId, authorization, extension) &&
                !server.doNetRejectUnrouted(traceId, authorization))
            {
                server.doNetReset(traceId, authorization);
            }
        }

        private void cleanupApp(
            long traceId,
            long authorization)
        {
            cleanupDecodeSlot();
            doAppReset(traceId, authorization);
            doAppAbort(traceId, authorization);

            server.cleanupNet(traceId, authorization);
        }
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

        if (receiver != null)
        {
            receiver.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());
        }

        return receiver;
    }

    private String buildAltSvc(
        String authority)
    {
        String result = null;
        if (altSvcEnabled)
        {
            final int colon = authority != null ? authority.lastIndexOf(':') : -1;
            final String portSuffix = colon >= 0 ? authority.substring(colon) : "";
            result = String.format("http=\"%s\"; ma=%d", portSuffix, altSvcMaxAgeSeconds);
        }
        return result;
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
        DirectBufferEx payload,
        int offset,
        int length)
    {
        doData(receiver, originId, routedId, streamId, sequence, acknowledge, state, maximum,
            traceId, authorization, flags, budgetId, reserved, payload, offset, length, null, 0, 0);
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
        DirectBufferEx extension,
        int extensionOffset,
        int extensionLength)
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

        if (extensionLength > 0)
        {
            builder.extension(extension, extensionOffset, extensionLength);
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
        int reserved)
    {
        doFlush(receiver, originId, routedId, streamId, sequence, acknowledge, state, maximum,
            traceId, authorization, budgetId, reserved, emptyRO);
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

    private static int indexOfByte(
        DirectBufferEx buffer,
        int offset,
        int limit,
        byte value)
    {
        for (int cursor = offset; cursor < limit; cursor++)
        {
            if (buffer.getByte(cursor) == value)
            {
                return cursor;
            }
        }

        return -1;
    }

    private static boolean acceptRequiresJsonAndEventStream(
        String accept)
    {
        if (accept == null)
        {
            return false;
        }

        final boolean jsonOk = accept.contains(CONTENT_TYPE_JSON) ||
            accept.contains("application/*") ||
            accept.contains("*/*");
        final boolean sseOk = accept.contains(CONTENT_TYPE_EVENT_STREAM) ||
            accept.contains("text/*") ||
            accept.contains("*/*");
        return jsonOk && sseOk;
    }

    private static String bearerChallengeStatus(
        McpBearerError error)
    {
        return error == McpBearerError.INSUFFICIENT_SCOPE ? STATUS_403 : STATUS_401;
    }

    private static String bearerChallengeHeader(
        String realm,
        String scopes,
        String resourceMetadata,
        McpBearerError error)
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
        if (resourceMetadata != null)
        {
            challenge.append(separator).append("resource_metadata=\"").append(resourceMetadata).append('"');
            separator = ", ";
        }
        challenge.append(separator).append("error=\"").append(error.name().toLowerCase()).append('"');
        return challenge.toString();
    }

    private static boolean acceptIncludesEventStream(
        String accept)
    {
        return accept != null &&
            (accept.contains(CONTENT_TYPE_EVENT_STREAM) ||
             accept.contains("*/*") ||
             accept.contains("text/*"));
    }

    private static boolean isBrokerElicit(
        String url,
        String redirectURI)
    {
        boolean broker = false;
        if (url != null && redirectURI != null)
        {
            final int query = url.indexOf('?');
            final String redirect = query < 0 ? null : extractQueryParam(url, query + 1, "redirect_uri");
            if (redirect != null)
            {
                final String decoded = URLDecoder.decode(redirect, StandardCharsets.UTF_8);
                broker = decoded.equals(redirectURI);
            }
        }
        return broker;
    }

    private static String manipulateElicitUrl(
        String originalUrl,
        String sessionId,
        String elicitationId)
    {
        return STATE_PARAM_PATTERN.matcher(originalUrl)
            .replaceFirst(Matcher.quoteReplacement("state=" + sessionId + "." + elicitationId + ".") + "$1");
    }

    private int encodeJsonRpcId(
        MutableDirectBufferEx buffer,
        int offset,
        String id)
    {
        int progress = offset;
        final boolean numeric = isNumericId(id);
        if (!numeric)
        {
            progress += buffer.putStringWithoutLengthAscii(progress, "\"");
        }
        progress += buffer.putStringWithoutLengthAscii(progress, id);
        if (!numeric)
        {
            progress += buffer.putStringWithoutLengthAscii(progress, "\"");
        }
        return progress - offset;
    }

    private static boolean isNumericId(
        String id)
    {
        boolean numeric = id != null && !id.isEmpty();
        for (int i = 0; numeric && i < id.length(); i++)
        {
            numeric = Character.isDigit(id.charAt(i));
        }
        return numeric;
    }

    private static String stripElicitState(
        String url)
    {
        String result = url;

        final Matcher matcher = STATE_PARAM_PATTERN.matcher(url);
        if (matcher.find())
        {
            final String value = matcher.group(1);
            final int firstDot = value.indexOf('.');
            final int secondDot = firstDot > 0 ? value.indexOf('.', firstDot + 1) : -1;
            if (secondDot > firstDot)
            {
                final String residual = value.substring(secondDot + 1);
                result = STATE_PARAM_PATTERN.matcher(url)
                    .replaceFirst(Matcher.quoteReplacement("state=" + residual));
            }
        }

        return result;
    }

    private static String extractQueryParam(
        String text,
        int from,
        String name)
    {
        String value = null;
        int cursor = from;
        final int length = text.length();
        while (cursor < length)
        {
            final int eq = text.indexOf('=', cursor);
            if (eq < 0)
            {
                break;
            }
            final int amp = text.indexOf('&', eq + 1);
            final int valueEnd = amp < 0 ? length : amp;
            if (eq - cursor == name.length() && text.regionMatches(cursor, name, 0, name.length()))
            {
                value = text.substring(eq + 1, valueEnd);
                break;
            }
            if (amp < 0)
            {
                break;
            }
            cursor = amp + 1;
        }
        return value;
    }

    private McpChallengeExFW suspendedChallengeEx()
    {
        return mcpChallengeExRW.wrap(codecBuffer, 0, codecBuffer.capacity())
            .typeId(mcpTypeId)
            .suspended(b ->
            {
            })
            .build();
    }

    private int encodeProgressBody(
        MutableDirectBufferEx out,
        int offset,
        McpProgressFlushExFW progress)
    {
        int progress0 = offset;

        progress0 += out.putStringWithoutLengthAscii(progress0, SSE_PROGRESS_BODY_PREFIX);
        progress0 += out.putStringWithoutLengthAscii(progress0, progress.token().asString());
        progress0 += out.putStringWithoutLengthAscii(progress0, SSE_PROGRESS_BODY_PROGRESS);
        progress0 += out.putLongAscii(progress0, progress.progress());
        if (progress.total() != -1L)
        {
            progress0 += out.putStringWithoutLengthAscii(progress0, SSE_PROGRESS_BODY_TOTAL);
            progress0 += out.putLongAscii(progress0, progress.total());
        }
        final String16FW message = progress.message();
        if (message.length() != -1)
        {
            progress0 += out.putStringWithoutLengthAscii(progress0, SSE_PROGRESS_BODY_MESSAGE_PREFIX);
            progress0 += out.putStringWithoutLengthAscii(progress0, message.asString());
            progress0 += out.putStringWithoutLengthAscii(progress0, SSE_PROGRESS_BODY_MESSAGE_SUFFIX);
        }
        progress0 += out.putStringWithoutLengthAscii(progress0, SSE_PROGRESS_BODY_SUFFIX);

        return progress0 - offset;
    }

    private int encodeResourcesUpdatedBody(
        MutableDirectBufferEx out,
        int offset,
        McpResourcesUpdatedFlushExFW resourcesUpdated)
    {
        int progress0 = offset;

        progress0 += out.putStringWithoutLengthAscii(progress0, SSE_RESOURCES_UPDATED_BODY_PREFIX);
        progress0 += out.putStringWithoutLengthAscii(progress0, resourcesUpdated.uri().asString());
        progress0 += out.putStringWithoutLengthAscii(progress0, SSE_RESOURCES_UPDATED_BODY_SUFFIX);

        return progress0 - offset;
    }

    private int putEventRecord(
        MutableDirectBufferEx out,
        int offset,
        int flags,
        HttpDataExFW extension,
        DirectBufferEx payload,
        int payloadOffset,
        int payloadLength)
    {
        final int extensionLength = extension != null ? extension.sizeof() : 0;

        int progress = offset;
        out.putInt(progress, flags);
        progress += Integer.BYTES;
        out.putInt(progress, extensionLength);
        progress += Integer.BYTES;
        out.putInt(progress, payloadLength);
        progress += Integer.BYTES;

        if (extensionLength > 0)
        {
            out.putBytes(progress, extension.buffer(), extension.offset(), extensionLength);
            progress += extensionLength;
        }

        if (payloadLength > 0)
        {
            out.putBytes(progress, payload, payloadOffset, payloadLength);
            progress += payloadLength;
        }

        return progress - offset;
    }

    private HttpDataExFW eventExId(
        String prefix,
        DirectBufferEx id,
        int idLength)
    {
        int progress = prefix != null ? eventIdBuffer.putStringWithoutLengthAscii(0, prefix) : 0;
        eventIdBuffer.putByte(progress, (byte) ':');
        progress++;
        if (idLength > 0)
        {
            eventIdBuffer.putBytes(progress, id, 0, idLength);
            progress += idLength;
        }

        final int idLimit = progress;

        return httpDataExRW.wrap(eventExBuffer, 0, eventExBuffer.capacity())
            .typeId(httpTypeId)
            .headersItem(h -> h.name("id").value(eventIdBuffer, 0, idLimit))
            .build();
    }

    private HttpDataExFW eventExId(
        String prefix,
        String id)
    {
        int progress = prefix != null ? eventIdBuffer.putStringWithoutLengthAscii(0, prefix) : 0;
        eventIdBuffer.putByte(progress, (byte) ':');
        progress++;
        progress += eventIdBuffer.putStringWithoutLengthAscii(progress, id);

        final int idLimit = progress;

        return httpDataExRW.wrap(eventExBuffer, 0, eventExBuffer.capacity())
            .typeId(httpTypeId)
            .headersItem(h -> h.name("id").value(eventIdBuffer, 0, idLimit))
            .build();
    }

    private HttpDataExFW eventExRetry(
        long retry)
    {
        final int retryLimit = eventIdBuffer.putLongAscii(0, retry);

        return httpDataExRW.wrap(eventExBuffer, 0, eventExBuffer.capacity())
            .typeId(httpTypeId)
            .headersItem(h -> h.name("retry").value(eventIdBuffer, 0, retryLimit))
            .build();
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
                    length > 0 ? buffer : null, payloadAt, length, buffer, extensionAt, extensionLength);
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

    private void doRedirect(
        MessageConsumer sender,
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

        sender.accept(redirect.typeId(), redirect.buffer(), redirect.offset(), redirect.sizeof());
    }

    private String newSessionId()
    {
        return supplySessionId.apply(affinity);
    }

    private boolean isSessionIdAligned(
        String sessionId)
    {
        return sessionIdAffinity.applyAsLong(sessionId) == affinity;
    }

    private String extractSessionIdFromState(
        String path)
    {
        String sessionId = null;

        if (path != null)
        {
            final Matcher matcher = STATE_PARAM_PATTERN.matcher(path);
            if (matcher.find())
            {
                final String state = URLDecoder.decode(matcher.group(1), StandardCharsets.UTF_8);
                final int dotAt = state.indexOf('.');
                if (dotAt > 0)
                {
                    sessionId = state.substring(0, dotAt);
                }
            }
        }

        return sessionId;
    }

    private final class McpRedirectHandler
    {
        private final MessageConsumer sender;
        private final long originId;
        private final long routedId;
        private final long streamId;
        private final long sequence;
        private final long acknowledge;
        private final long traceId;
        private final OctetsFW extension;
        private final String sessionId;

        private McpRedirectHandler(
            MessageConsumer sender,
            long originId,
            long routedId,
            long streamId,
            long sequence,
            long acknowledge,
            long traceId,
            OctetsFW extension,
            String sessionId)
        {
            this.sender = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.streamId = streamId;
            this.sequence = sequence;
            this.acknowledge = acknowledge;
            this.traceId = traceId;
            this.extension = extension;
            this.sessionId = sessionId;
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
            case AbortFW.TYPE_ID:
            case DataFW.TYPE_ID:
            case FlushFW.TYPE_ID:
            case EndFW.TYPE_ID:
            case ResetFW.TYPE_ID:
            case WindowFW.TYPE_ID:
            case ChallengeFW.TYPE_ID:
                break;
            default:
                break;
            }
        }

        private void onNetBegin(
            BeginFW begin)
        {
            final long authorization = begin.authorization();
            doRedirect(sender, originId, routedId, streamId, sequence, acknowledge,
                StreamState.closeInitial(StreamState.openingInitial(0)), traceId, authorization,
                sessionIdAffinity.applyAsLong(sessionId), extension);
        }
    }
}
