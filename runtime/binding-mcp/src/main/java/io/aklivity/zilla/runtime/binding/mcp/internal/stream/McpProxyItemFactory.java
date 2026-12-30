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

import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.catalog.CatalogHandler.NO_SCHEMA_ID;
import static io.aklivity.zilla.runtime.engine.util.Flags.COMPLETE;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.INIT;
import static io.aklivity.zilla.runtime.engine.util.Flags.NONE;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasFin;
import static io.aklivity.zilla.runtime.engine.util.Flags.init;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.LongBinaryOperator;
import java.util.function.LongFunction;
import java.util.function.LongUnaryOperator;
import java.util.function.ToLongFunction;

import io.aklivity.zilla.config.binding.mcp.McpCacheToolsSearchConfig;
import io.aklivity.zilla.runtime.binding.mcp.internal.McpConfiguration;
import io.aklivity.zilla.runtime.binding.mcp.internal.config.McpBindingConfig;
import io.aklivity.zilla.runtime.binding.mcp.internal.config.McpRouteConfig;
import io.aklivity.zilla.runtime.binding.mcp.internal.search.McpDescribeToolCallScanner;
import io.aklivity.zilla.runtime.binding.mcp.internal.search.McpJsonStringEscaper;
import io.aklivity.zilla.runtime.binding.mcp.internal.search.McpSearchToolCallScanner;
import io.aklivity.zilla.runtime.binding.mcp.internal.search.McpToolByteRange;
import io.aklivity.zilla.runtime.binding.mcp.internal.search.McpToolNames;
import io.aklivity.zilla.runtime.binding.mcp.internal.stream.McpProxyLifecycleFactory.McpLifecycleClient;
import io.aklivity.zilla.runtime.binding.mcp.internal.stream.McpProxyLifecycleFactory.McpLifecycleServer;
import io.aklivity.zilla.runtime.binding.mcp.internal.stream.McpProxyLifecycleFactory.McpRouteRequest;
import io.aklivity.zilla.runtime.binding.mcp.internal.stream.cache.McpProxyCache;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.ChallengeFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.McpBeginExFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.McpResetExFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.binding.mcp.search.McpToolSearchIndex;
import io.aklivity.zilla.runtime.binding.mcp.search.McpToolSearchMatch;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.ExpandableDirectByteBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.common.json.JsonController;
import io.aklivity.zilla.runtime.common.json.JsonEvent;
import io.aklivity.zilla.runtime.common.json.JsonEx;
import io.aklivity.zilla.runtime.common.json.JsonGeneratorEx;
import io.aklivity.zilla.runtime.common.json.JsonPipeline;
import io.aklivity.zilla.runtime.common.json.JsonPipelineResult;
import io.aklivity.zilla.runtime.common.json.JsonSchema;
import io.aklivity.zilla.runtime.common.json.JsonSink;
import io.aklivity.zilla.runtime.common.json.JsonSource;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.limit.LimitKind;
import io.aklivity.zilla.runtime.engine.limit.PendingStream;
import io.aklivity.zilla.runtime.engine.limit.RouteAdmission;
import io.aklivity.zilla.runtime.engine.limit.RoutePermit;

abstract class McpProxyItemFactory implements BindingHandler
{
    private static final String MCP_TYPE_NAME = "mcp";

    private static final int ERROR_CODE_LIMITED = -32000;
    private static final String ERROR_MESSAGE_RATE_LIMITED = "Rate limited";
    private static final String ERROR_MESSAGE_QUOTA_EXCEEDED = "Quota exceeded";
    private static final int EXECUTE_HEADER_HEADROOM = 1024;
    private static final int ERROR_CODE_INVALID_PARAMS = -32602;
    private static final String ERROR_MESSAGE_INVALID_PARAMS = "Invalid params";

    // literal byte constants the search response is assembled from -- each match's raw name/description
    // token bytes are copied verbatim out of the cache in between, never re-serialized or re-escaped
    private static final byte[] SEARCH_RESPONSE_PREFIX =
        "{\"content\":[{\"type\":\"text\",\"text\":\"".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] SEARCH_RESPONSE_MIDDLE =
        "\"}],\"structuredContent\":".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] SEARCH_RESPONSE_SUFFIX =
        ",\"isError\":false}".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] SEARCH_TOOLS_OPEN = "{\"tools\":[".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] SEARCH_TOOLS_CLOSE = "]}".getBytes(StandardCharsets.US_ASCII);
    private static final byte SEARCH_TOOLS_SEPARATOR = ',';
    private static final byte[] DIGEST_NAME_OPEN = "{\"name\":\"".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] DIGEST_DESCRIPTION_KEY = "\",\"description\":\"".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] DIGEST_CLOSE = "\"}".getBytes(StandardCharsets.US_ASCII);

    // describe_tool's not-found/unauthorized response is a fixed constant -- existence and
    // authorization failures are indistinguishable to the caller by design, so there is nothing
    // request-specific to assemble; the same immutable array is reused as the response body for
    // every denied lookup, with no per-request allocation or copy
    private static final byte[] DESCRIBE_NOT_FOUND_RESPONSE =
        "{\"content\":[{\"type\":\"text\",\"text\":\"Tool not found\"}],\"isError\":true}"
            .getBytes(StandardCharsets.US_ASCII);

    // execute_tool's own not-found/unauthorized response is the same fixed constant, for the same
    // reason describe_tool's is: the outer execute_tool call was validly authorized, but resolving
    // the inner target tool failed (unknown name or not authorized for this caller) -- surfaced as a
    // tool-result error rather than a stream RESET, since a RESET would incorrectly fail the
    // already-accepted execute_tool stream itself
    private static final byte[] EXECUTE_NOT_FOUND_RESPONSE =
        "{\"content\":[{\"type\":\"text\",\"text\":\"Tool not found\"}],\"isError\":true}"
            .getBytes(StandardCharsets.US_ASCII);

    // literal byte constants execute_tool uses to reconstruct the exact wire body a direct tools/call
    // for the resolved target would have carried -- {"name":"<target>","arguments":<raw span>} -- so
    // the delegate McpServer's downstream framing (contentLength, prefix stripping) behaves exactly as
    // it would for a real tools/call, with zero duplicated dispatch logic
    private static final byte[] EXECUTE_BODY_NAME_OPEN = "{\"name\":\"".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] EXECUTE_BODY_ARGUMENTS_KEY = "\",\"arguments\":".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] EXECUTE_BODY_CLOSE = "}".getBytes(StandardCharsets.US_ASCII);
    // the target tool's own arguments default to an empty object when the caller omits them, matching
    // the MCP convention that CallToolRequest.params.arguments is optional
    private static final byte[] EXECUTE_DEFAULT_ARGUMENTS = "{}".getBytes(StandardCharsets.US_ASCII);
    // the same default a real tools/call's own params.arguments falls back to when the caller omits the
    // member entirely -- fed to a one-shot fallback JsonPipeline when McpServer's own argsTransform never
    // saw an "arguments" key arrive at all
    private static final byte[] TOOLS_CALL_DEFAULT_ARGUMENTS = "{}".getBytes(StandardCharsets.US_ASCII);

    // terminal JsonSink for a schema-validation-only pipeline: the verdict is carried entirely by the
    // upstream JsonSchema validator's own Status (COMPLETED/REJECTED), so this sink only ever needs to
    // report ADVANCED and never materializes or inspects the events it receives
    private static final JsonSink DISCARD_SINK = new JsonSink()
    {
        @Override
        public JsonPipeline.Status transform(
            JsonController control,
            JsonSource source,
            JsonEvent event)
        {
            return JsonPipeline.Status.ADVANCED;
        }

        @Override
        public boolean identity()
        {
            return true;
        }

        @Override
        public boolean deterministic()
        {
            return true;
        }
    };

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final FlushFW flushRO = new FlushFW();
    private final WindowFW windowRO = new WindowFW();
    private final ResetFW resetRO = new ResetFW();
    private final ChallengeFW challengeRO = new ChallengeFW();
    private final McpBeginExFW mcpBeginExRO = new McpBeginExFW();
    private final OctetsFW emptyRO = new OctetsFW().wrap(new UnsafeBufferEx(), 0, 0);

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final ChallengeFW.Builder challengeRW = new ChallengeFW.Builder();
    private final McpBeginExFW.Builder mcpBeginExRW = new McpBeginExFW.Builder();
    private final McpResetExFW.Builder mcpResetExRW = new McpResetExFW.Builder();

    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx codecBuffer;
    private final MutableDirectBufferEx extBuffer;
    // separate BufferPool views over the same underlying storage -- BufferPool#buffer(slot) hands back a
    // single reused scratch flyweight repositioned to the requested slot, valid for one-time use only
    // (see BufferPool's own javadoc); holding a decode-slot buffer across a later encode-slot buffer()
    // call on the very same BufferPool instance silently repositions -- and so invalidates -- the
    // earlier reference. McpServerFactory/McpClientFactory duplicate() for exactly this reason wherever
    // a decode slot and an encode slot are read or written in the same stretch of code
    private final BufferPool decodePool;
    private final BufferPool encodePool;
    private final BufferPool pendingPool;
    private final BindingHandler streamFactory;
    private final LongBinaryOperator supplyInitialIdAffinity;
    private final LongUnaryOperator supplyReplyId;
    private final int mcpTypeId;
    private final LongFunction<McpBindingConfig> supplyBinding;
    private final ToLongFunction<String> sessionIdAffinity;
    private final int kind;

    // reusable, growable per-worker scratch arrays shared by both search-family tools' response
    // assembly (search_tools' digest and describe_tool's whole-object copy), reconfigured per
    // request and never reallocated; the final response returned to the caller is always a
    // dedicated trimmed copy, since it is cached and drained over multiple WINDOW credits per stream
    private byte[] searchStructuredArray = new byte[0];
    private byte[] searchResponseArray = new byte[0];
    // reusable, growable per-worker scratch array execute_tool assembles the fixed leading portion of
    // its reconstructed wire body into -- {"name":"<target>","arguments": -- reconfigured per request,
    // never reallocated; the target's own arguments value is streamed straight into the encode slot by
    // McpExecuteArgsTransform rather than assembled here
    private byte[] executeHeaderArray = new byte[0];

    McpProxyItemFactory(
        McpConfiguration config,
        EngineContext context,
        LongFunction<McpBindingConfig> supplyBinding,
        int kind)
    {
        this.writeBuffer = context.writeBuffer();
        this.codecBuffer = context.writeBuffer("codec");
        this.extBuffer = context.writeBuffer("extension");
        this.decodePool = context.bufferPool();
        this.encodePool = decodePool.duplicate();
        this.pendingPool = decodePool.duplicate();
        this.streamFactory = context.streamFactory();
        this.supplyInitialIdAffinity = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.mcpTypeId = context.supplyTypeId(MCP_TYPE_NAME);
        this.supplyBinding = supplyBinding;
        this.sessionIdAffinity = config.sessionIdAffinity();
        this.kind = kind;
    }

    @Override
    public final MessageConsumer newStream(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length,
        MessageConsumer sender)
    {
        return newStream(buffer, index, length, sender, null);
    }

    private MessageConsumer newStream(
        DirectBufferEx buffer,
        int index,
        int length,
        MessageConsumer sender,
        RouteAdmission current)
    {
        final BeginFW begin = beginRO.wrap(buffer, index, index + length);
        final long originId = begin.originId();
        final long routedId = begin.routedId();
        final long initialId = begin.streamId();
        final long affinity = begin.affinity();
        final long authorization = begin.authorization();
        final OctetsFW extension = begin.extension();

        MessageConsumer newStream = null;

        final McpBindingConfig binding = supplyBinding.apply(routedId);
        final McpBeginExFW beginEx = extension.get(mcpBeginExRO::tryWrap);

        if (binding != null && beginEx != null && beginEx.kind() == kind)
        {
            final String sessionId = sessionId(beginEx);
            if (binding.sessions.get(sessionId) instanceof McpLifecycleServer lifecycle)
            {
                final McpProxyCache.McpListCache searchCache = searchCacheFor(binding, beginEx);
                final McpProxyCache.McpListCache describeCache = searchCache == null
                    ? describeCacheFor(binding, beginEx)
                    : null;
                final McpProxyCache.McpListCache executeCache = searchCache == null && describeCache == null
                    ? executeCacheFor(binding, beginEx)
                    : null;
                if (searchCache != null)
                {
                    newStream = new McpToolSearchServer(
                        sender,
                        originId,
                        routedId,
                        initialId,
                        affinity,
                        authorization,
                        binding.filterGuard,
                        searchCache,
                        binding.options.cache.tools.search.limit)::onToolSearchMessage;
                }
                else if (describeCache != null)
                {
                    newStream = new McpDescribeToolServer(
                        sender,
                        originId,
                        routedId,
                        initialId,
                        affinity,
                        authorization,
                        binding.filterGuard,
                        describeCache)::onDescribeToolMessage;
                }
                else if (executeCache != null)
                {
                    final long timeout = timeout(beginEx);

                    newStream = new McpExecuteToolServer(
                        binding,
                        lifecycle,
                        sender,
                        originId,
                        routedId,
                        initialId,
                        affinity,
                        authorization,
                        timeout)::onExecuteToolMessage;
                }
                else
                {
                    final RouteAdmission admission = current != null || !binding.limited
                        ? current
                        : new RouteAdmission();
                    final McpRouteConfig route = admission == null
                        ? binding.resolve(beginEx, authorization)
                        : binding.resolve(begin.traceId(), beginEx, authorization, admission);

                    if (admission != null && admission.pending())
                    {
                        newStream = holdStream(begin, sender, admission);
                    }
                    else if (route != null)
                    {
                        final String identifier = route.strip(beginEx);
                        final int contentLength = contentLength(beginEx);
                        final long timeout = timeout(beginEx);
                        final String prefix = route.prefix(beginEx);

                        final McpServer server = new McpServer(
                            binding,
                            lifecycle,
                            sender,
                            originId,
                            routedId,
                            initialId,
                            route.id,
                            affinity,
                            authorization,
                            identifier,
                            contentLength,
                            timeout,
                            prefix);
                        server.permit = admission != null ? admission.permit() : null;
                        newStream = server::onServerMessage;
                    }
                    else if (admission != null && admission.refused())
                    {
                        // a window first, so that the caller is connected when told why
                        doWindow(sender, originId, routedId, initialId, begin.sequence(), begin.acknowledge(),
                            StreamState.openInitial(0), 0, begin.traceId(), authorization, 0L, 0);
                        doReset(sender, originId, routedId, initialId, begin.sequence(), begin.acknowledge(),
                            StreamState.closeInitial(0), 0, begin.traceId(), authorization, limitedResetEx(admission));
                        newStream = (t, o, i, l) -> {};
                    }
                }
            }
        }

        return newStream;
    }

    private MessageConsumer holdStream(
        BeginFW begin,
        MessageConsumer sender,
        RouteAdmission admission)
    {
        final long originId = begin.originId();
        final long routedId = begin.routedId();
        final long initialId = begin.streamId();
        final long sequence = begin.sequence();
        final long acknowledge = begin.acknowledge();
        final long traceId = begin.traceId();
        final long authorization = begin.authorization();

        return PendingStream.hold(pendingPool, initialId, begin.buffer(), begin.offset(), begin.sizeof(),
            traceId, authorization, admission,
            (buffer, index, length) -> newStream(buffer, index, length, sender, admission),
            () -> doReset(sender, originId, routedId, initialId, sequence, acknowledge,
                StreamState.closeInitial(0), 0, traceId, authorization, emptyRO));
    }

    private McpResetExFW limitedResetEx(
        RouteAdmission admission)
    {
        final String message = admission.refusedBy() == LimitKind.QUOTA
            ? ERROR_MESSAGE_QUOTA_EXCEEDED
            : ERROR_MESSAGE_RATE_LIMITED;

        return mcpResetExRW
            .wrap(extBuffer, 0, extBuffer.capacity())
            .typeId(mcpTypeId)
            .error(e -> e.code(ERROR_CODE_LIMITED).message(message))
            .build();
    }

    private McpProxyCache.McpListCache searchCacheFor(
        McpBindingConfig binding,
        McpBeginExFW beginEx)
    {
        McpProxyCache.McpListCache searchCache = null;

        final McpCacheToolsSearchConfig search = binding.cache != null && binding.options.cache.tools != null
            ? binding.options.cache.tools.search
            : null;

        if (kind == McpBeginExFW.KIND_TOOLS_CALL &&
            search != null &&
            McpToolNames.effectiveName(search.toolkit, McpToolNames.SEARCH_TOOLS).equals(beginEx.toolsCall().name().asString()))
        {
            final McpProxyCache.McpListCache listCache = binding.cache.cacheOf(McpBeginExFW.KIND_TOOLS_LIST);
            if (listCache != null && listCache.searchIndex() != null)
            {
                searchCache = listCache;
            }
        }

        return searchCache;
    }

    private McpProxyCache.McpListCache describeCacheFor(
        McpBindingConfig binding,
        McpBeginExFW beginEx)
    {
        McpProxyCache.McpListCache describeCache = null;

        final McpCacheToolsSearchConfig search = binding.cache != null && binding.options.cache.tools != null
            ? binding.options.cache.tools.search
            : null;

        if (kind == McpBeginExFW.KIND_TOOLS_CALL &&
            search != null &&
            McpToolNames.effectiveName(search.toolkit, McpToolNames.DESCRIBE_TOOL).equals(beginEx.toolsCall().name().asString()))
        {
            final McpProxyCache.McpListCache listCache = binding.cache.cacheOf(McpBeginExFW.KIND_TOOLS_LIST);
            if (listCache != null && listCache.searchIndex() != null)
            {
                describeCache = listCache;
            }
        }

        return describeCache;
    }

    // execute_tool doesn't serve a response from the cache -- it only needs the same "is the
    // search-family feature enabled and does this name match" signal search_tools/describe_tool use,
    // to decide whether to intercept this tools/call as the synthetic execute_tool dispatcher rather
    // than resolving a real route directly
    private McpProxyCache.McpListCache executeCacheFor(
        McpBindingConfig binding,
        McpBeginExFW beginEx)
    {
        McpProxyCache.McpListCache executeCache = null;

        final McpCacheToolsSearchConfig search = binding.cache != null && binding.options.cache.tools != null
            ? binding.options.cache.tools.search
            : null;

        if (kind == McpBeginExFW.KIND_TOOLS_CALL &&
            search != null &&
            McpToolNames.effectiveName(search.toolkit, McpToolNames.EXECUTE_TOOL).equals(beginEx.toolsCall().name().asString()))
        {
            final McpProxyCache.McpListCache listCache = binding.cache.cacheOf(McpBeginExFW.KIND_TOOLS_LIST);
            if (listCache != null && listCache.searchIndex() != null)
            {
                executeCache = listCache;
            }
        }

        return executeCache;
    }

    // assembles the full envelope into searchResponseArray: the literal prefix, an escaped copy of
    // the structuredContent bytes (searchStructuredArray[0, structuredLength)) for the "text" field,
    // the literal middle, the raw structuredContent bytes, then the literal suffix -- shared by both
    // search_tools' digest response and describe_tool's whole-object response, since both use the
    // identical {"content":[...],"structuredContent":<raw>,"isError":false} envelope shape
    private int writeSearchFamilyResponse(
        int structuredLength)
    {
        final int capacity = SEARCH_RESPONSE_PREFIX.length +
            McpJsonStringEscaper.maxEscapedLength(structuredLength) +
            SEARCH_RESPONSE_MIDDLE.length +
            structuredLength +
            SEARCH_RESPONSE_SUFFIX.length;
        if (searchResponseArray.length < capacity)
        {
            searchResponseArray = new byte[capacity];
        }

        int produced = 0;
        System.arraycopy(SEARCH_RESPONSE_PREFIX, 0, searchResponseArray, produced, SEARCH_RESPONSE_PREFIX.length);
        produced += SEARCH_RESPONSE_PREFIX.length;

        produced += McpJsonStringEscaper.escape(searchStructuredArray, 0, structuredLength, searchResponseArray, produced);

        System.arraycopy(SEARCH_RESPONSE_MIDDLE, 0, searchResponseArray, produced, SEARCH_RESPONSE_MIDDLE.length);
        produced += SEARCH_RESPONSE_MIDDLE.length;

        System.arraycopy(searchStructuredArray, 0, searchResponseArray, produced, structuredLength);
        produced += structuredLength;

        System.arraycopy(SEARCH_RESPONSE_SUFFIX, 0, searchResponseArray, produced, SEARCH_RESPONSE_SUFFIX.length);
        produced += SEARCH_RESPONSE_SUFFIX.length;

        return produced;
    }

    // assembles the fixed leading portion of the reconstructed wire body a direct tools/call for the
    // resolved target would have carried -- {"name":"<target>","arguments": -- into executeHeaderArray;
    // the target name is escaped (it is a Java String, not raw source bytes), but the target's own
    // arguments value itself is never assembled here -- it is streamed straight into the delegate's
    // encode slot by McpExecuteArgsTransform, splicing the caller's own bytes verbatim
    private int writeExecuteHeader(
        byte[] identifierBytes)
    {
        final int capacity = EXECUTE_BODY_NAME_OPEN.length +
            McpJsonStringEscaper.maxEscapedLength(identifierBytes.length) +
            EXECUTE_BODY_ARGUMENTS_KEY.length;
        if (executeHeaderArray.length < capacity)
        {
            executeHeaderArray = new byte[capacity];
        }

        int produced = 0;
        System.arraycopy(EXECUTE_BODY_NAME_OPEN, 0, executeHeaderArray, produced, EXECUTE_BODY_NAME_OPEN.length);
        produced += EXECUTE_BODY_NAME_OPEN.length;

        produced += McpJsonStringEscaper.escape(identifierBytes, 0, identifierBytes.length, executeHeaderArray, produced);

        System.arraycopy(EXECUTE_BODY_ARGUMENTS_KEY, 0, executeHeaderArray, produced, EXECUTE_BODY_ARGUMENTS_KEY.length);
        produced += EXECUTE_BODY_ARGUMENTS_KEY.length;

        return produced;
    }

    protected abstract void injectInitialBeginEx(
        McpBeginExFW.Builder builder,
        String sessionId,
        String identifier,
        int contentLength,
        long timeout);

    protected abstract void injectReplyBeginEx(
        McpBeginExFW.Builder builder,
        String sessionId,
        McpBeginExFW upstream);

    protected abstract String sessionId(
        McpBeginExFW beginEx);

    protected abstract int contentLength(
        McpBeginExFW beginEx);

    protected abstract long timeout(
        McpBeginExFW beginEx);

    private final class McpServer
    {
        private RoutePermit permit;

        private final McpBindingConfig binding;
        private final McpLifecycleServer lifecycle;
        private final MessageConsumer sender;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final long affinity;
        private final long authorization;
        private final String identifier;
        private final int contentLength;
        private final long timeout;
        private final String prefix;
        private boolean prefixStripped;
        private ExpandableDirectByteBufferEx prefixCarryBuffer;
        private int prefixCarryLength;
        private boolean forwardedAny;
        private final McpClient client;

        private final int toolSchemaId;
        // non-null only when toolSchemaId != NO_SCHEMA_ID -- driven alongside (never instead of) the
        // unconditional forward to the delegate in forwardServerData, purely for its Status verdict
        private final McpToolCallArgsTransform argsTransform;
        private final JsonPipeline validator;
        // one-shot, fed only when argsTransform.noArgumentsClosed fires (the caller omitted "arguments"
        // entirely) -- validates the same default "{}" a direct DOM-based scan would have fallen back to
        private final JsonPipeline fallbackValidator;
        private int decodeSlot = NO_SLOT;
        private int decodeSlotOffset;
        // set once the schema-validation pipeline reaches a terminal COMPLETED or REJECTED verdict --
        // guards onServerEnd's own safety-net feed against re-driving an already-settled validator
        private boolean validatorDone;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private int initialPad;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private McpServer(
            McpBindingConfig binding,
            McpLifecycleServer lifecycle,
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long resolvedId,
            long affinity,
            long authorization,
            String identifier,
            int contentLength,
            long timeout,
            String prefix)
        {
            this.binding = binding;
            this.lifecycle = lifecycle;
            this.sender = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.affinity = affinity;
            this.authorization = authorization;
            this.identifier = identifier;
            this.contentLength = contentLength;
            this.timeout = timeout;
            this.prefix = prefix;
            this.toolSchemaId = kind == McpBeginExFW.KIND_TOOLS_CALL && binding.validatesTools()
                ? binding.toolSchemaId(prefix + identifier)
                : NO_SCHEMA_ID;
            if (toolSchemaId != NO_SCHEMA_ID)
            {
                final JsonSchema schema = binding.toolSchema(toolSchemaId);
                this.argsTransform = new McpToolCallArgsTransform();
                this.validator = JsonEx.stream(JsonEx.createParser())
                    .transform(argsTransform)
                    .transform(schema.validator(false))
                    .lenient(false)
                    .into(DISCARD_SINK);
                this.fallbackValidator = JsonEx.stream(JsonEx.createParser())
                    .transform(schema.validator(false))
                    .lenient(false)
                    .into(DISCARD_SINK);
            }
            else
            {
                this.argsTransform = null;
                this.validator = null;
                this.fallbackValidator = null;
            }
            this.client = new McpClient(this, resolvedId);
        }

        private void onServerMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onServerBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onServerData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onServerEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onServerAbort(abort);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onServerFlush(flush);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onServerWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onServerReset(reset);
                break;
            case ChallengeFW.TYPE_ID:
                final ChallengeFW challenge = challengeRO.wrap(buffer, index, index + length);
                onServerChallenge(challenge);
                break;
            default:
                break;
            }
        }

        private void onServerChallenge(
            ChallengeFW challenge)
        {
            client.doClientChallenge(challenge.traceId(), challenge.authorization(), challenge.extension());
        }

        private void onServerBegin(
            BeginFW begin)
        {
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();
            final long traceId = begin.traceId();

            initialSeq = sequence;
            initialAck = acknowledge;

            state = StreamState.openingInitial(state);

            client.doClientBegin(traceId, authorization);

            // a schema-validated call still gets an immediate floor grant here, matching this binding's
            // pre-existing behavior -- confirmed empirically (see this file's own McpServer class notes)
            // that always starting at 0 and waiting solely on McpClient#onClientWindow's own cascade can
            // hang a caller forever: a delegate that rejects or ends the exchange before ever completing
            // a normal round trip (e.g. an upstream bearer challenge, or any other immediate abort) may
            // never grant a window back at all, so a caller gated on that alone could never even send the
            // request this binding needs to see in order to validate and reject it. The cascade itself is
            // untouched and still fires on every real WINDOW from the delegate (see onClientWindow), so a
            // validated body larger than this floor still grows its window reactively as forwarding
            // proceeds -- this floor only ever raises the initial minimum, it never replaces the cascade
            // the original one-shot-window defect lacked entirely.
            final int minInitialMax = toolSchemaId != NO_SCHEMA_ID ? decodeWindow() : 0;
            flushServerWindow(traceId, 0L, 0, 0L, minInitialMax);
        }

        // codecBuffer.capacity() is the whole writeBuffer slot, header included -- granting that much as a
        // DATA window's own maximum leaves no room for a frame's own header once a sender fills it, the
        // same FIELD_OFFSET_PAYLOAD trim TcpServerFactory/TcpClientFactory and McpExecuteToolServer's own
        // maxServerWindow() already use for their own read buffers
        private int maxServerWindow()
        {
            return codecBuffer.capacity() - DataFW.FIELD_OFFSET_PAYLOAD;
        }

        // the window ever advertised to the caller on a schema-validated stream must never promise more
        // than decodeSlot can physically hold at once -- maxServerWindow() alone is sized off the
        // (typically much larger) writeBuffer/codecBuffer, unrelated to decodePool's own slot capacity, so
        // a caller free to fill that whole window in one DATA frame (or several, arriving faster than this
        // stream's own decode slot drains) would overrun decodeSlot the instant the accumulated total
        // exceeds one slot -- confirmed empirically (an IndexOutOfBoundsException parsing past a slot's own
        // capacity) before this bound was added. Every window grant on a validated stream -- this initial
        // floor and every later cascade from McpClient#onClientWindow alike -- funnels through
        // flushServerWindow, so capping minInitialMax there (see below) covers both call sites from one
        // place.
        private int decodeWindow()
        {
            return Math.min(maxServerWindow(), decodePool.slotCapacity());
        }

        private void onServerData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long budgetId = data.budgetId();
            final int flags = data.flags();
            final int reserved = data.reserved();
            final OctetsFW payload = data.payload();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            initialSeq = sequence + reserved;

            assert initialAck <= initialSeq;

            transferred(payload.sizeof());

            final int prefixLen = prefix.length();
            if (prefixLen > 0 && !prefixStripped)
            {
                onServerDataWithPrefix(traceId, budgetId, flags, prefixLen, payload);
            }
            else
            {
                forwardServerData(traceId, budgetId, flags, reserved,
                    payload.buffer(), payload.offset(), payload.sizeof());
            }
        }

        private void onServerDataWithPrefix(
            long traceId,
            long budgetId,
            int flags,
            int prefixLen,
            OctetsFW payload)
        {
            final int strippedLength = resolvePrefixStrip(prefixLen, flags, payload);

            if (strippedLength > 0 || prefixStripped)
            {
                forwardServerData(traceId, budgetId, flags, strippedLength,
                    codecBuffer, 0, strippedLength);
            }
        }

        // Streams every frame through the schema validator (when configured) unbounded, one window at a
        // time -- never buffering a whole body -- but still withholds THIS frame's own bytes from the
        // delegate when driving the validator over it just settled the call as invalid, so a violation
        // confined to a single frame (the common case -- a bad type, a missing required property, the
        // caller omitting "arguments" against a schema that requires it) never reaches a real backend
        // tool, matching the guarantee the non-streaming implementation this replaces always provided.
        // A violation only detectable in a later frame of a genuinely large, split body still leaves
        // earlier (valid-so-far) frames already forwarded by the time it is found -- an unavoidable
        // consequence of validating a value too large to buffer whole, and the documented emit-then-abort
        // contract JsonSchema#validator() itself accepts at the single-event granularity.
        private void forwardServerData(
            long traceId,
            long budgetId,
            int flags,
            int reserved,
            DirectBufferEx buffer,
            int offset,
            int length)
        {
            // never derive "last" from this frame's own FIN flag -- a caller's body can arrive as several
            // DATA frames each independently carrying FIN on its own fragment (confirmed empirically: a
            // caller that writes a body in several successive frames with no intervening flush can mark
            // an early, non-final fragment's own frame with FIN), the same reason McpExecuteToolServer's
            // driveDecode never trusts it either. Only onServerEnd's own safety-net feed (fired once the
            // caller's stream has genuinely ended) ever drives this pipeline with last=true.
            final boolean forward = toolSchemaId == NO_SCHEMA_ID ||
                driveValidator(traceId, buffer, offset, length, false);

            if (forward)
            {
                final int forwardFlags = !forwardedAny && length > 0 ? init(flags) : flags;
                forwardedAny = forwardedAny || length > 0;
                client.doClientData(traceId, budgetId, forwardFlags, reserved, buffer, offset, length);
            }
        }

        private int resolvePrefixStrip(
            int prefixLen,
            int flags,
            OctetsFW payload)
        {
            final DirectBufferEx buf = payload.buffer();
            final int offset = payload.offset();
            final int length = payload.sizeof();

            final int carryLen = prefixCarryLength;
            final int combinedLen = carryLen + length;

            if (carryLen > 0)
            {
                extBuffer.putBytes(0, prefixCarryBuffer, 0, carryLen);
            }
            extBuffer.putBytes(carryLen, buf, offset, length);

            final int prefixAt = indexOfQuotedPrefix(extBuffer, 0, combinedLen);
            final boolean lastFrame = hasFin(flags);

            final int strippedLength;
            if (prefixAt >= 0)
            {
                final int tailFrom = prefixAt + prefixLen;
                final int tailLen = combinedLen - tailFrom;
                codecBuffer.putBytes(0, extBuffer, 0, prefixAt);
                codecBuffer.putBytes(prefixAt, extBuffer, tailFrom, tailLen);
                strippedLength = combinedLen - prefixLen;
                prefixStripped = true;
                prefixCarryLength = 0;
            }
            else if (lastFrame)
            {
                codecBuffer.putBytes(0, extBuffer, 0, combinedLen);
                strippedLength = combinedLen;
                prefixStripped = true;
                prefixCarryLength = 0;
            }
            else
            {
                final int retain = Math.min(combinedLen, prefixLen);
                strippedLength = combinedLen - retain;
                codecBuffer.putBytes(0, extBuffer, 0, strippedLength);
                if (prefixCarryBuffer == null)
                {
                    prefixCarryBuffer = new ExpandableDirectByteBufferEx();
                }
                prefixCarryBuffer.putBytes(0, extBuffer, strippedLength, retain);
                prefixCarryLength = retain;
            }

            return strippedLength;
        }

        // drives the schema-validation JsonPipeline over one input window, prepending any carried
        // decodeSlot bytes first. Returns whether this same frame's own bytes should still be forwarded
        // to the delegate: true unless driving the validator over it just settled the call as invalid
        // (REJECTED, or a synthetic COMPLETED -- see McpToolCallArgsTransform's own javadoc -- whose
        // separate default-"{}" fallback then fails), in which case this frame is withheld and the
        // caller reset + delegate aborted instead. STARVED (more input needed) and an ordinary ADVANCED
        // carry no verdict yet, so the frame is forwarded and streaming continues -- a violation only
        // detectable in a later frame of a genuinely large, split body still leaves earlier (valid-so-far)
        // frames already forwarded by the time it is found, an unavoidable consequence of validating a
        // value too large to buffer whole (see forwardServerData's own note)
        private boolean driveValidator(
            long traceId,
            DirectBufferEx buffer,
            int offset,
            int length,
            boolean last)
        {
            if (decodeSlot != NO_SLOT && decodeSlotOffset + length > decodePool.slotCapacity())
            {
                // the window cap in flushServerWindow keeps this from happening in the ordinary case --
                // fail loudly rather than overrun the slot if it is ever violated (e.g. a caller ignoring
                // its own granted window); release the slot first so a caller that can trigger this
                // repeatedly can never leak decodePool slots shared by every other stream on this worker
                cleanupDecodeSlot();
                respondInvalidParams(traceId);
                return false;
            }

            final DirectBufferEx srcBuf;
            final int srcOffset;
            final int srcLimit;

            if (decodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx decodeBuf = decodePool.buffer(decodeSlot);
                if (length > 0)
                {
                    decodeBuf.putBytes(decodeSlotOffset, buffer, offset, length);
                    decodeSlotOffset += length;
                }
                srcBuf = decodeBuf;
                srcOffset = 0;
                srcLimit = decodeSlotOffset;
            }
            else
            {
                srcBuf = buffer;
                srcOffset = offset;
                srcLimit = offset + length;
            }

            final JsonPipeline.Status status = validator.transform(srcBuf, srcOffset, srcLimit, last);

            boolean forward = true;
            switch (status)
            {
            case STARVED:
                forward = carryDecodeSlot(srcBuf, srcLimit - validator.remaining(), validator.remaining(), traceId);
                break;
            case COMPLETED:
                validatorDone = true;
                cleanupDecodeSlot();
                forward = onValidatorCompleted(traceId);
                break;
            case REJECTED:
                validatorDone = true;
                cleanupDecodeSlot();
                respondInvalidParams(traceId);
                forward = false;
                break;
            default:
                break;
            }
            return forward;
        }

        private boolean carryDecodeSlot(
            DirectBufferEx srcBuf,
            int from,
            int carryLength,
            long traceId)
        {
            boolean carried = true;
            if (carryLength > 0)
            {
                if (decodeSlot == NO_SLOT)
                {
                    decodeSlot = decodePool.acquire(initialId);
                }
                if (decodeSlot == NO_SLOT)
                {
                    respondInvalidParams(traceId);
                    carried = false;
                }
                else
                {
                    final MutableDirectBufferEx decodeBuf = decodePool.buffer(decodeSlot);
                    decodeBuf.putBytes(0, srcBuf, from, carryLength);
                    decodeSlotOffset = carryLength;
                }
            }
            else
            {
                cleanupDecodeSlot();
            }
            return carried;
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

        // the validator's own COMPLETED is only a real schema verdict when argsTransform actually saw and
        // forwarded an "arguments" value; argsTransform.noArgumentsClosed means the caller omitted the
        // member entirely (a synthetic COMPLETED the transform raises purely to unblock the pipeline
        // driver -- see McpToolCallArgsTransform's own javadoc), so the default "{}" a caller omitting
        // arguments is entitled to is validated here, separately, against the same compiled schema
        private boolean onValidatorCompleted(
            long traceId)
        {
            final boolean valid = argsTransform.argsSeen || validateDefaultArguments();
            if (!valid)
            {
                respondInvalidParams(traceId);
            }
            return valid;
        }

        private boolean validateDefaultArguments()
        {
            fallbackValidator.reset();
            final DirectBufferEx defaultArgs = new UnsafeBufferEx(TOOLS_CALL_DEFAULT_ARGUMENTS);
            final JsonPipeline.Status status =
                fallbackValidator.transform(defaultArgs, 0, TOOLS_CALL_DEFAULT_ARGUMENTS.length, true);
            return status == JsonPipeline.Status.COMPLETED;
        }

        private void respondInvalidParams(
            long traceId)
        {
            final McpResetExFW resetEx = mcpResetExRW
                .wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(mcpTypeId)
                .error(e -> e.code(ERROR_CODE_INVALID_PARAMS).message(ERROR_MESSAGE_INVALID_PARAMS))
                .build();
            doServerReset(traceId, resetEx);
            client.doClientAbort(traceId);
        }

        private int indexOfQuotedPrefix(
            DirectBufferEx buf,
            int offset,
            int limit)
        {
            final int prefixLen = prefix.length();
            int result = -1;

            for (int at = offset; result < 0 && at + prefixLen < limit; at++)
            {
                if (buf.getByte(at) == (byte) '"')
                {
                    boolean match = true;
                    for (int index = 0; match && index < prefixLen; index++)
                    {
                        match = buf.getByte(at + 1 + index) == (byte) prefix.charAt(index);
                    }
                    if (match)
                    {
                        result = at + 1;
                    }
                }
            }

            return result;
        }

        private void onServerEnd(
            EndFW end)
        {
            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();
            final long traceId = end.traceId();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            initialSeq = sequence;

            assert initialAck <= initialSeq;

            // a caller can end the stream without ever marking a DATA frame's own FIN -- this last,
            // empty, last-marked feed lets the validator decide a still-open value was genuinely cut
            // short (or, for the no-arguments-key case, that params truly has no more content coming)
            // rather than merely starved for more input
            if (toolSchemaId != NO_SCHEMA_ID && !validatorDone)
            {
                driveValidator(traceId, writeBuffer, 0, 0, true);
            }

            state = StreamState.closeInitial(state);

            client.doClientEnd(traceId);
        }

        private void onServerAbort(
            AbortFW abort)
        {
            releasePermit();

            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();
            final long traceId = abort.traceId();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            initialSeq = sequence;

            assert initialAck <= initialSeq;

            cleanupDecodeSlot();

            state = StreamState.closeInitial(state);

            client.doClientAbort(traceId);
        }

        private void onServerFlush(
            FlushFW flush)
        {
            client.doClientFlush(flush.traceId(), flush.authorization(),
                flush.budgetId(), flush.reserved(), flush.extension());
        }

        private void onServerWindow(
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
            assert maximum + acknowledge >= replyMax + replyAck;

            replyAck = acknowledge;
            replyMax = maximum;
            replyPad = padding;

            assert replyAck <= replySeq;

            client.flushClientWindow(traceId, budgetId, padding, replySeq - replyAck, replyMax);
        }

        private void onServerReset(
            ResetFW reset)
        {
            releasePermit();

            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final long traceId = reset.traceId();

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;

            replyAck = acknowledge;

            assert replyAck <= replySeq;

            state = StreamState.closeReply(state);

            client.doClientReset(traceId);
        }

        private void doServerBegin(
            long traceId,
            Flyweight extension)
        {
            state = StreamState.openingReply(state);
            doBegin(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization,
                affinity, extension);
        }

        private void doServerData(
            long traceId,
            long budgetId,
            int flags,
            int reserved,
            DirectBufferEx payload,
            int offset,
            int length)
        {
            transferred(length);
            doData(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization,
                flags, budgetId, reserved, payload, offset, length);
            replySeq += reserved;
        }

        private void doServerEnd(
            long traceId,
            OctetsFW extension)
        {
            releasePermit();

            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                doEnd(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, extension);
            }
        }

        private void doServerAbort(
            long traceId)
        {
            releasePermit();

            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                state = StreamState.abortingReply(state);
                doAbort(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization);
            }
        }

        private void doServerFlush(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            OctetsFW extension)
        {
            doFlush(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, budgetId, reserved, extension);
        }

        private void doServerChallenge(
            long traceId,
            long authorization,
            OctetsFW extension)
        {
            doChallenge(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, extension);
        }

        private void doServerWindow(
            long traceId,
            long budgetId,
            int padding)
        {
            state = StreamState.openInitial(state);
            doWindow(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, authorization,
                budgetId, padding);
        }

        // every grant on a validated stream -- this call's own minInitialMax and whatever a cascaded grant
        // from McpClient#onClientWindow already computed as the caller's own initialMax -- is capped to
        // decodeWindow() here, the one place both paths funnel through, so decodeSlot (sized to exactly
        // one decodePool slot) can never be asked to hold more than it physically can -- confirmed
        // empirically (an IndexOutOfBoundsException parsing past a slot's own capacity) before this cap
        // was added
        private void flushServerWindow(
            long traceId,
            long budgetId,
            int padding,
            long minInitialNoAck,
            int minInitialMax)
        {
            final long newInitialAck = Math.max(initialAck, initialSeq - minInitialNoAck);
            final int uncappedMax = Math.max(initialMax, minInitialMax);
            final int newInitialMax = toolSchemaId != NO_SCHEMA_ID
                ? Math.min(uncappedMax, decodeWindow())
                : uncappedMax;

            if (newInitialAck > initialAck || newInitialMax > initialMax || !StreamState.initialOpened(state))
            {
                initialAck = newInitialAck;
                initialMax = newInitialMax;
                doServerWindow(traceId, budgetId, padding);
            }
        }

        private void doServerReset(
            long traceId)
        {
            doServerReset(traceId, emptyRO);
        }

        private void doServerReset(
            long traceId,
            Flyweight extension)
        {
            releasePermit();

            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                doReset(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, authorization,
                    extension);
            }
        }

        private void transferred(
            int length)
        {
            if (permit != null)
            {
                permit.transferred(length);
            }
        }

        private void releasePermit()
        {
            if (permit != null)
            {
                permit.release();
            }
        }
    }

    private final class McpToolSearchServer
    {
        private final MessageConsumer sender;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final long affinity;
        private final long authorization;
        private final GuardHandler filterGuard;
        private final McpProxyCache.McpListCache cache;
        private final int limitDefault;
        private final McpSearchToolCallScanner scanner;

        private int state;
        private boolean ready;
        private DirectBufferEx cachedBuf;
        private int cachedLen;
        private int emitOffset;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private McpToolSearchServer(
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long affinity,
            long authorization,
            GuardHandler filterGuard,
            McpProxyCache.McpListCache cache,
            int limitDefault)
        {
            this.sender = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.affinity = affinity;
            this.authorization = authorization;
            this.filterGuard = filterGuard;
            this.cache = cache;
            this.limitDefault = limitDefault;
            this.scanner = new McpSearchToolCallScanner();
        }

        private void onToolSearchMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                onServerBegin(beginRO.wrap(buffer, index, index + length));
                break;
            case DataFW.TYPE_ID:
                onServerData(dataRO.wrap(buffer, index, index + length));
                break;
            case EndFW.TYPE_ID:
                onServerEnd(endRO.wrap(buffer, index, index + length));
                break;
            case AbortFW.TYPE_ID:
                onServerAbort(abortRO.wrap(buffer, index, index + length));
                break;
            case WindowFW.TYPE_ID:
                onServerWindow(windowRO.wrap(buffer, index, index + length));
                break;
            case ResetFW.TYPE_ID:
                onServerReset(resetRO.wrap(buffer, index, index + length));
                break;
            default:
                break;
            }
        }

        private void onServerBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();

            initialSeq = begin.sequence();
            initialAck = begin.acknowledge();
            state = StreamState.openingInitial(state);

            doServerBegin(traceId);
            flushServerWindow(traceId, 0L, 0, 0L, codecBuffer.capacity());
        }

        private void onServerData(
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
            assert acknowledge <= initialAck;

            initialSeq = sequence + reserved;

            assert initialAck <= initialSeq;

            final boolean last = hasFin(flags);
            scanner.feed(payload.buffer(), payload.offset(), payload.sizeof(), last);

            if (last)
            {
                onQueryReady(traceId);
            }
        }

        private void onQueryReady(
            long traceId)
        {
            final String query = scanner.query;
            if (scanner.malformed || query == null || query.isEmpty())
            {
                final McpResetExFW resetEx = mcpResetExRW
                    .wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(mcpTypeId)
                    .error(e -> e.code(ERROR_CODE_INVALID_PARAMS).message(ERROR_MESSAGE_INVALID_PARAMS))
                    .build();
                doServerReset(traceId, resetEx);
            }
            else
            {
                final int limit = scanner.maxResults > 0 ? Math.min(scanner.maxResults, limitDefault) : limitDefault;
                cache.searchIndex().query(query, new McpToolSearchIndex.CompletionCallback<>()
                {
                    @Override
                    public void completed(
                        List<McpToolSearchMatch> matches)
                    {
                        onQueryMatched(traceId, matches, limit);
                    }

                    @Override
                    public void failed(
                        Throwable ex)
                    {
                        onQueryMatched(traceId, List.of(), limit);
                    }
                });
            }
        }

        private void onQueryMatched(
            long traceId,
            List<McpToolSearchMatch> matches,
            int limit)
        {
            final byte[] bytes = buildResponse(matches, limit);
            cachedBuf = new UnsafeBufferEx(bytes);
            cachedLen = bytes.length;
            ready = true;
            emitIfReady(traceId);
        }

        // MCP's CallToolResult.content only accepts text/image/audio/resource_link/resource blocks --
        // there is no "tool reference" content type, so the matches are carried in structuredContent
        // instead, with a serialized-JSON text block alongside for clients that predate
        // structuredContent (the pattern the spec itself recommends). search_tools is a cheap,
        // schema-free digest by design -- only each matched tool's name and description are copied,
        // as raw verbatim bytes straight out of cache.toolsBytes(), never a DOM rebuild; the full
        // definition (schema included) is resolved separately via describe_tool.
        private byte[] buildResponse(
            List<McpToolSearchMatch> matches,
            int limit)
        {
            final Map<CharSequence, List<String>> scopesByName = cache.scopesByName();
            final Map<CharSequence, McpToolByteRange> rangesByName = cache.toolRangesByName();
            final byte[] toolsBytes = cache.toolsBytes();

            final int structuredLength = writeStructuredContent(matches, scopesByName, rangesByName, toolsBytes, limit);
            final int responseLength = writeSearchFamilyResponse(structuredLength);

            return Arrays.copyOf(searchResponseArray, responseLength);
        }

        // assembles {"tools":[<digest>,<digest>,...]} into searchStructuredArray, growing it to a safe
        // upper bound first -- each digest's copied name/description bytes are a subset of toolsBytes,
        // so toolsBytes.length plus the fixed per-match digest scaffolding is always enough, regardless
        // of which candidates are admitted
        private int writeStructuredContent(
            List<McpToolSearchMatch> matches,
            Map<CharSequence, List<String>> scopesByName,
            Map<CharSequence, McpToolByteRange> rangesByName,
            byte[] toolsBytes,
            int limit)
        {
            final int perMatchOverhead =
                DIGEST_NAME_OPEN.length + DIGEST_DESCRIPTION_KEY.length + DIGEST_CLOSE.length + 1;
            final int capacity = toolsBytes.length + SEARCH_TOOLS_OPEN.length + SEARCH_TOOLS_CLOSE.length +
                matches.size() * perMatchOverhead;
            if (searchStructuredArray.length < capacity)
            {
                searchStructuredArray = new byte[capacity];
            }

            int produced = 0;
            System.arraycopy(SEARCH_TOOLS_OPEN, 0, searchStructuredArray, produced, SEARCH_TOOLS_OPEN.length);
            produced += SEARCH_TOOLS_OPEN.length;

            int admitted = 0;
            for (int i = 0; i < matches.size() && admitted < limit; i++)
            {
                final McpToolSearchMatch match = matches.get(i);
                final List<String> roles = scopesByName.get(match.name);
                final McpToolByteRange range = rangesByName.get(match.name);
                // a null roles entry means no security scheme at all (or one that declares no
                // authorization), matching McpScopeFilter's own admit-without-checking convention
                // for the same scopesByName map -- only a non-null roles list is worth verifying
                if (range != null && (roles == null || filterGuard == null || filterGuard.verify(authorization, roles)))
                {
                    if (admitted > 0)
                    {
                        searchStructuredArray[produced++] = SEARCH_TOOLS_SEPARATOR;
                    }
                    produced += writeDigest(range, toolsBytes, produced);
                    admitted++;
                }
            }

            System.arraycopy(SEARCH_TOOLS_CLOSE, 0, searchStructuredArray, produced, SEARCH_TOOLS_CLOSE.length);
            produced += SEARCH_TOOLS_CLOSE.length;

            return produced;
        }

        // {"name":"<raw name bytes>"[,"description":"<raw description bytes>"]} -- literal byte
        // constants plus the two raw verbatim splices; no escaping needed since the source bytes are
        // already valid escaped JSON string content
        private int writeDigest(
            McpToolByteRange range,
            byte[] toolsBytes,
            int offset)
        {
            int produced = offset;

            System.arraycopy(DIGEST_NAME_OPEN, 0, searchStructuredArray, produced, DIGEST_NAME_OPEN.length);
            produced += DIGEST_NAME_OPEN.length;

            System.arraycopy(toolsBytes, range.nameOffset(), searchStructuredArray, produced, range.nameLength());
            produced += range.nameLength();

            if (range.hasDescription())
            {
                System.arraycopy(DIGEST_DESCRIPTION_KEY, 0, searchStructuredArray, produced, DIGEST_DESCRIPTION_KEY.length);
                produced += DIGEST_DESCRIPTION_KEY.length;

                System.arraycopy(toolsBytes, range.descriptionOffset(), searchStructuredArray, produced,
                    range.descriptionLength());
                produced += range.descriptionLength();
            }

            System.arraycopy(DIGEST_CLOSE, 0, searchStructuredArray, produced, DIGEST_CLOSE.length);
            produced += DIGEST_CLOSE.length;

            return produced - offset;
        }

        private void onServerEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            initialSeq = end.sequence();
            if (!ready)
            {
                onQueryReady(traceId);
            }
            state = StreamState.closeInitial(state);
        }

        private void onServerAbort(
            AbortFW abort)
        {
            initialSeq = abort.sequence();
            state = StreamState.closeInitial(state);
            doServerAbort(abort.traceId());
        }

        private void onServerWindow(
            WindowFW window)
        {
            replyAck = window.acknowledge();
            replyMax = window.maximum();
            replyPad = window.padding();
            state = StreamState.openReply(state);
            emitIfReady(window.traceId());
        }

        private void onServerReset(
            ResetFW reset)
        {
            replyAck = reset.acknowledge();
            state = StreamState.closeReply(state);
        }

        private void emitIfReady(
            long traceId)
        {
            if (!ready || StreamState.replyClosed(state))
            {
                return;
            }

            while (emitOffset < cachedLen)
            {
                final int replyWin = replyMax - (int) (replySeq - replyAck) - replyPad;
                if (replyWin <= 0)
                {
                    return;
                }
                final int chunkLen = Math.min(replyWin, cachedLen - emitOffset);
                doServerData(traceId, 0L, COMPLETE, chunkLen, cachedBuf, emitOffset, chunkLen);
                emitOffset += chunkLen;
            }

            doServerEnd(traceId);
        }

        private void doServerBegin(
            long traceId)
        {
            state = StreamState.openingReply(state);
            doBegin(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, affinity, emptyRO);
        }

        private void doServerData(
            long traceId,
            long budgetId,
            int flags,
            int reserved,
            DirectBufferEx payload,
            int offset,
            int length)
        {
            doData(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, flags, budgetId, reserved, payload, offset, length);
            replySeq += reserved;
        }

        private void doServerEnd(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                doEnd(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization);
            }
        }

        private void doServerAbort(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                state = StreamState.abortingReply(state);
                doAbort(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization);
            }
        }

        private void doServerWindow(
            long traceId,
            long budgetId,
            int padding)
        {
            state = StreamState.openInitial(state);
            doWindow(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, budgetId, padding);
        }

        private void flushServerWindow(
            long traceId,
            long budgetId,
            int padding,
            long minInitialNoAck,
            int minInitialMax)
        {
            final long newInitialAck = Math.max(initialAck, initialSeq - minInitialNoAck);
            final int newInitialMax = Math.max(initialMax, minInitialMax);

            if (newInitialAck > initialAck || newInitialMax > initialMax || !StreamState.initialOpened(state))
            {
                initialAck = newInitialAck;
                initialMax = newInitialMax;
                doServerWindow(traceId, budgetId, padding);
            }
        }

        private void doServerReset(
            long traceId,
            Flyweight extension)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                doReset(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, authorization,
                    extension);
            }
        }
    }

    private final class McpDescribeToolServer
    {
        private final MessageConsumer sender;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final long affinity;
        private final long authorization;
        private final GuardHandler filterGuard;
        private final McpProxyCache.McpListCache cache;
        private final McpDescribeToolCallScanner scanner;

        private int state;
        private boolean ready;
        private DirectBufferEx cachedBuf;
        private int cachedLen;
        private int emitOffset;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private McpDescribeToolServer(
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long affinity,
            long authorization,
            GuardHandler filterGuard,
            McpProxyCache.McpListCache cache)
        {
            this.sender = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.affinity = affinity;
            this.authorization = authorization;
            this.filterGuard = filterGuard;
            this.cache = cache;
            this.scanner = new McpDescribeToolCallScanner();
        }

        private void onDescribeToolMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                onServerBegin(beginRO.wrap(buffer, index, index + length));
                break;
            case DataFW.TYPE_ID:
                onServerData(dataRO.wrap(buffer, index, index + length));
                break;
            case EndFW.TYPE_ID:
                onServerEnd(endRO.wrap(buffer, index, index + length));
                break;
            case AbortFW.TYPE_ID:
                onServerAbort(abortRO.wrap(buffer, index, index + length));
                break;
            case WindowFW.TYPE_ID:
                onServerWindow(windowRO.wrap(buffer, index, index + length));
                break;
            case ResetFW.TYPE_ID:
                onServerReset(resetRO.wrap(buffer, index, index + length));
                break;
            default:
                break;
            }
        }

        private void onServerBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();

            initialSeq = begin.sequence();
            initialAck = begin.acknowledge();
            state = StreamState.openingInitial(state);

            doServerBegin(traceId);
            flushServerWindow(traceId, 0L, 0, 0L, codecBuffer.capacity());
        }

        private void onServerData(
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
            assert acknowledge <= initialAck;

            initialSeq = sequence + reserved;

            assert initialAck <= initialSeq;

            final boolean last = hasFin(flags);
            scanner.feed(payload.buffer(), payload.offset(), payload.sizeof(), last);

            if (last)
            {
                onNameReady(traceId);
            }
        }

        private void onNameReady(
            long traceId)
        {
            final String name = scanner.name;
            if (scanner.malformed || name == null || name.isEmpty())
            {
                final McpResetExFW resetEx = mcpResetExRW
                    .wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(mcpTypeId)
                    .error(e -> e.code(ERROR_CODE_INVALID_PARAMS).message(ERROR_MESSAGE_INVALID_PARAMS))
                    .build();
                doServerReset(traceId, resetEx);
            }
            else
            {
                final byte[] bytes = buildResponse(name);
                cachedBuf = new UnsafeBufferEx(bytes);
                cachedLen = bytes.length;
                ready = true;
                emitIfReady(traceId);
            }
        }

        // exact name lookup against the same byte-range index search_tools uses, enforcing the same
        // per-tool scope admission rule (a null roles entry means no security scheme at all, or one
        // that declares no authorization). Unlike search_tools, describe_tool returns the tool's
        // entire cached JSON object verbatim -- the caller is resolving the full schema here, not
        // browsing a digest -- wrapped in the same {"tools":[...]} envelope shape. Not found and
        // not admitted are indistinguishable to the caller by design, both answered with the same
        // fixed isError:true response, so existence of a scope-guarded tool is never leaked
        private byte[] buildResponse(
            String name)
        {
            final Map<CharSequence, List<String>> scopesByName = cache.scopesByName();
            final Map<CharSequence, McpToolByteRange> rangesByName = cache.toolRangesByName();
            final McpToolByteRange range = rangesByName.get(name);
            final List<String> roles = scopesByName.get(name);
            final boolean admitted =
                range != null && (roles == null || filterGuard == null || filterGuard.verify(authorization, roles));

            final byte[] response;
            if (admitted)
            {
                final byte[] toolsBytes = cache.toolsBytes();
                final int structuredLength = writeDescribeStructuredContent(range, toolsBytes);
                final int responseLength = writeSearchFamilyResponse(structuredLength);
                response = Arrays.copyOf(searchResponseArray, responseLength);
            }
            else
            {
                response = DESCRIBE_NOT_FOUND_RESPONSE;
            }

            return response;
        }

        // assembles {"tools":[<verbatim whole-object bytes>]} into searchStructuredArray -- unlike
        // search_tools' per-match digest, this copies the tool's entire cached JSON object verbatim,
        // never re-serialized or re-escaped
        private int writeDescribeStructuredContent(
            McpToolByteRange range,
            byte[] toolsBytes)
        {
            final int capacity = SEARCH_TOOLS_OPEN.length + range.length() + SEARCH_TOOLS_CLOSE.length;
            if (searchStructuredArray.length < capacity)
            {
                searchStructuredArray = new byte[capacity];
            }

            int produced = 0;
            System.arraycopy(SEARCH_TOOLS_OPEN, 0, searchStructuredArray, produced, SEARCH_TOOLS_OPEN.length);
            produced += SEARCH_TOOLS_OPEN.length;

            System.arraycopy(toolsBytes, range.offset(), searchStructuredArray, produced, range.length());
            produced += range.length();

            System.arraycopy(SEARCH_TOOLS_CLOSE, 0, searchStructuredArray, produced, SEARCH_TOOLS_CLOSE.length);
            produced += SEARCH_TOOLS_CLOSE.length;

            return produced;
        }

        private void onServerEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            initialSeq = end.sequence();
            if (!ready)
            {
                onNameReady(traceId);
            }
            state = StreamState.closeInitial(state);
        }

        private void onServerAbort(
            AbortFW abort)
        {
            initialSeq = abort.sequence();
            state = StreamState.closeInitial(state);
            doServerAbort(abort.traceId());
        }

        private void onServerWindow(
            WindowFW window)
        {
            replyAck = window.acknowledge();
            replyMax = window.maximum();
            replyPad = window.padding();
            state = StreamState.openReply(state);
            emitIfReady(window.traceId());
        }

        private void onServerReset(
            ResetFW reset)
        {
            replyAck = reset.acknowledge();
            state = StreamState.closeReply(state);
        }

        private void emitIfReady(
            long traceId)
        {
            if (!ready || StreamState.replyClosed(state))
            {
                return;
            }

            while (emitOffset < cachedLen)
            {
                final int replyWin = replyMax - (int) (replySeq - replyAck) - replyPad;
                if (replyWin <= 0)
                {
                    return;
                }
                final int chunkLen = Math.min(replyWin, cachedLen - emitOffset);
                doServerData(traceId, 0L, COMPLETE, chunkLen, cachedBuf, emitOffset, chunkLen);
                emitOffset += chunkLen;
            }

            doServerEnd(traceId);
        }

        private void doServerBegin(
            long traceId)
        {
            state = StreamState.openingReply(state);
            doBegin(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, affinity, emptyRO);
        }

        private void doServerData(
            long traceId,
            long budgetId,
            int flags,
            int reserved,
            DirectBufferEx payload,
            int offset,
            int length)
        {
            doData(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, flags, budgetId, reserved, payload, offset, length);
            replySeq += reserved;
        }

        private void doServerEnd(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                doEnd(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization);
            }
        }

        private void doServerAbort(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                state = StreamState.abortingReply(state);
                doAbort(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization);
            }
        }

        private void doServerWindow(
            long traceId,
            long budgetId,
            int padding)
        {
            state = StreamState.openInitial(state);
            doWindow(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, budgetId, padding);
        }

        private void flushServerWindow(
            long traceId,
            long budgetId,
            int padding,
            long minInitialNoAck,
            int minInitialMax)
        {
            final long newInitialAck = Math.max(initialAck, initialSeq - minInitialNoAck);
            final int newInitialMax = Math.max(initialMax, minInitialMax);

            if (newInitialAck > initialAck || newInitialMax > initialMax || !StreamState.initialOpened(state))
            {
                initialAck = newInitialAck;
                initialMax = newInitialMax;
                doServerWindow(traceId, budgetId, padding);
            }
        }

        private void doServerReset(
            long traceId,
            Flyweight extension)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                doReset(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, authorization,
                    extension);
            }
        }
    }

    // execute_tool dynamically invokes an arbitrary named tool through the identical route-resolution
    // and dispatch path a direct tools/call for that name would take. Unlike the pre-rewrite version,
    // it never buffers the whole incoming request: McpExecuteArgsTransform pumps the request through a
    // JsonPipeline one window at a time, capturing the target name and forwarding the target's own
    // "arguments" value verbatim straight into the encode slot, byte-for-byte, as soon as it is known.
    // Dispatch (route resolution + constructing the real McpServer delegate -- the SAME inner class a
    // genuine tools/call BEGIN would construct, passing this stream's own
    // sender/originId/routedId/initialId/affinity/authorization so the delegate's reply frames go
    // straight to the real caller with no relay/copy object in between) happens the instant the target
    // name and the shape of its own arguments are both known, which for the common (name-before-
    // arguments) field order is before a single byte of the target's own arguments value has been
    // forwarded. The delegate's declared contentLength is an upper bound computed from the caller's own
    // outer contentLength (a strict superset of the nested arguments span); once the value's real length
    // is known (its closing brace parsed), the gap is padded with trailing ASCII spaces -- valid per
    // JSON's own whitespace grammar -- so the delegate always receives exactly the byte count it was
    // promised. From that point this class is a thin pass-through, forwarding subsequent reply-direction
    // frames on this stream straight into the delegate's own onServerMessage.
    private final class McpExecuteToolServer implements McpRouteRequest
    {
        private final McpBindingConfig binding;
        private final McpLifecycleServer lifecycle;
        private final MessageConsumer sender;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final long affinity;
        private final long authorization;
        private final long timeout;

        private final McpExecuteArgsTransform transform;
        private final JsonGeneratorEx generator;
        private final JsonPipeline pipeline;

        private int decodeSlot = NO_SLOT;
        private int decodeSlotOffset;

        private int encodeSlot = NO_SLOT;
        // bytes currently resident in the encode slot, not yet handed to the delegate; kept in lock-step
        // with the generator's own wrap-base -- every direct (non-generator) write to the slot, and every
        // reposition of the generator, updates this and the generator's wrap-base together, so reading
        // this field plus generator.length() (folded in via syncEncodeSlotOffset before any direct write)
        // always yields the true total produced so far, whether called mid-transform or between calls
        private int encodeSlotOffset;
        // cumulative bytes ever handed to the delegate for this body, across every drain
        private int bodyBytesSent;
        // fixed once finalizeBody computes it (header + real/padded arguments span + closing brace);
        // -1 until then, since the exact total is not known until the target's own arguments value has
        // either fully closed or is proven never to arrive
        private int bodyLength = -1;
        private int headerLength;
        // outerContentLength - argsValueStreamOffset -- an upper bound on the target's own arguments
        // value, immediately computable once the outer request's own contentLength and the target's own
        // "arguments" key are both known, well before the value itself completes; -1 when the target
        // never declares an "arguments" key at all (EXECUTE_DEFAULT_ARGUMENTS is used instead)
        private long argsUpperBound = -1L;
        // the target name is resolved (a route found and a delegate dispatched, no route found, or the
        // request judged malformed) -- guards against re-entering dispatch once decided, and (mirroring
        // the pre-rewrite ready flag) gates emitIfReady's not-found response
        private boolean ready;
        // set once the target name has been judged unresolvable (no route) or the request malformed --
        // the response has already been produced, so any further incoming bytes are windowed and
        // discarded rather than parsed
        private boolean abandoned;
        private boolean bodyFinalized;
        private boolean settled;
        // the most recent traceId seen on this stream's initial side, read by McpExecuteArgsTransform's
        // progress callback -- which fires synchronously from inside a still-running JsonPipeline#transform
        // call and so cannot receive a traceId as a parameter of its own
        private long pendingTraceId;
        // the last-window flag most recently fed to the pipeline -- replayed by onDelegateProgress when
        // resuming decode from a purely-carried decodeSlot (no new bytes of its own to derive it from)
        private boolean inputLast;

        private McpServer delegate;
        private RouteAdmission admission;
        private int state;
        private DirectBufferEx cachedBuf;
        private int cachedLen;
        private int emitOffset;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private int outerContentLength = -1;

        private McpExecuteToolServer(
            McpBindingConfig binding,
            McpLifecycleServer lifecycle,
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long affinity,
            long authorization,
            long timeout)
        {
            this.binding = binding;
            this.lifecycle = lifecycle;
            this.sender = sender;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.affinity = affinity;
            this.authorization = authorization;
            this.timeout = timeout;
            this.transform = new McpExecuteArgsTransform(this::onArgsProgress);
            this.generator = JsonEx.createGenerator();
            this.pipeline = JsonEx.stream(JsonEx.createParser()).transform(transform).lenient(false).into(generator);
        }

        private void onExecuteToolMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                onServerBegin(beginRO.wrap(buffer, index, index + length));
                break;
            case DataFW.TYPE_ID:
                onServerData(dataRO.wrap(buffer, index, index + length));
                break;
            case EndFW.TYPE_ID:
                onServerEnd(endRO.wrap(buffer, index, index + length));
                break;
            case AbortFW.TYPE_ID:
                onServerAbort(abortRO.wrap(buffer, index, index + length), buffer, index, length);
                break;
            case WindowFW.TYPE_ID:
                onServerWindow(windowRO.wrap(buffer, index, index + length), buffer, index, length);
                break;
            case ResetFW.TYPE_ID:
                onServerReset(resetRO.wrap(buffer, index, index + length), buffer, index, length);
                break;
            case ChallengeFW.TYPE_ID:
                if (delegate != null)
                {
                    delegate.onServerMessage(msgTypeId, buffer, index, length);
                }
                break;
            default:
                break;
            }
        }

        // the delegate's own McpClient only acquires a sender once its upstream lifecycle round trip
        // actually completes -- a real network exchange that need not have finished by the time the
        // synthetic BEGIN returns. Rather than guess a delay, this registers itself as a second
        // McpRouteRequest on the exact same McpLifecycleClient the delegate's own McpClient already
        // registered against (reachable via sibling-inner-class private access, the same technique the
        // constructor already relies on) -- the identical "call me back once settled" mechanism the
        // delegate itself depends on, so both fire together once the real lifecycle response arrives,
        // with no separate timing mechanism of its own
        @Override
        public void onLifecycleSettled(
            long traceId)
        {
            onDelegateProgress(traceId);
        }

        // grants initial window only -- mirrors the real McpServer's own onServerBegin, which also
        // defers the reply-side BEGIN until its upstream connection actually responds, rather than
        // eagerly opening the reply (as McpDescribeToolServer/McpToolSearchServer do, since they never
        // need to decide between self-answering and delegating to a real upstream)
        private void onServerBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();
            final OctetsFW extension = begin.extension();

            initialSeq = begin.sequence();
            initialAck = begin.acknowledge();
            state = StreamState.openingInitial(state);

            final McpBeginExFW beginEx = extension.get(mcpBeginExRO::tryWrap);
            outerContentLength = beginEx != null ? contentLength(beginEx) : -1;

            flushServerWindow(traceId, 0L, 0, 0L, decodeWindow());
        }

        // codecBuffer.capacity() is the whole writeBuffer slot, header included -- granting that much
        // as a DATA window's own maximum leaves no room for a frame's own header once a sender fills
        // it, overflowing the slot when it tries to write a payload that large in one frame; the same
        // FIELD_OFFSET_PAYLOAD trim TcpServerFactory/TcpClientFactory use for their own read buffers
        private int maxServerWindow()
        {
            return codecBuffer.capacity() - DataFW.FIELD_OFFSET_PAYLOAD;
        }

        // the window advertised to the real caller must never promise more than the decode slot can
        // physically hold at once -- maxServerWindow() alone is sized off the (typically much larger)
        // writeBuffer/codecBuffer, unrelated to decodePool's own slot capacity, so a caller free to fill
        // that whole window in one DATA frame would overrun decodeSlot the instant one arrives larger
        // than a slot. The window only ever grows (flushServerWindow never lowers it), so this bound is
        // applied once, up front, rather than shrunk later to account for whatever small amount of a
        // fragmented token might already be carried
        private int decodeWindow()
        {
            return Math.min(maxServerWindow(), decodePool.slotCapacity());
        }

        // a caller's body can arrive as several DATA frames each carrying its own FIN (marking only
        // that frame's own fragment complete, not the whole request), so this never treats a frame's
        // own flags as "the request is done" -- it drives dispatch/completion off the transform's own
        // done flag instead, which only turns true once the top-level object has actually closed (or a
        // parse error was hit), whichever frame that happens to land on
        private void onServerData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final int reserved = data.reserved();
            final OctetsFW payload = data.payload();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            initialSeq = sequence + reserved;

            assert initialAck <= initialSeq;

            driveDecode(traceId, payload.buffer(), payload.offset(), payload.sizeof(), false);
        }

        private void onServerEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            initialSeq = end.sequence();
            if (!transform.done)
            {
                // the caller's stream ended without the pipeline ever completing on its own (a
                // truncated request, most commonly) -- this last, empty, last-marked feed is what lets
                // the parser decide a still-open value was genuinely cut short rather than merely
                // starved for more input
                driveDecode(traceId, writeBuffer, 0, 0, true);
            }
            state = StreamState.closeInitial(state);
            if (delegate != null && settled)
            {
                doDelegateEnd(traceId, state);
            }
        }

        private void onServerAbort(
            AbortFW abort,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            initialSeq = abort.sequence();
            state = StreamState.closeInitial(state);
            abandoned = true;
            closeAdmission();
            cleanupDecodeSlot();
            cleanupEncodeSlot();
            if (delegate != null)
            {
                delegate.onServerMessage(AbortFW.TYPE_ID, buffer, index, length);
            }
            else
            {
                doServerAbort(abort.traceId());
            }
        }

        private void onServerWindow(
            WindowFW window,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            if (delegate != null)
            {
                delegate.onServerMessage(WindowFW.TYPE_ID, buffer, index, length);
            }
            else
            {
                replyAck = window.acknowledge();
                replyMax = window.maximum();
                replyPad = window.padding();
                state = StreamState.openReply(state);
                emitIfReady(window.traceId());
            }
        }

        private void onServerReset(
            ResetFW reset,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            if (delegate != null)
            {
                delegate.onServerMessage(ResetFW.TYPE_ID, buffer, index, length);
            }
            else
            {
                replyAck = reset.acknowledge();
                state = StreamState.closeReply(state);
                abandoned = true;
                closeAdmission();
            }
        }

        // drives the JsonPipeline over one input window, prepending any carried decodeSlot bytes first.
        // SUSPENDED (the encode slot filled mid-forward) drains toward the delegate and retries the same
        // window against a freshly-drained destination region; the loop stops once that drain makes no
        // further room (delegate backpressure -- the whole window is carried to decodeSlot and the
        // caller's own window re-grant is withheld, so real pushback reaches the caller), or once the
        // pipeline reports STARVED (more input needed -- carry pipeline.remaining() and re-grant),
        // COMPLETED (the whole request parsed) or REJECTED (malformed target arguments or truncated
        // input)
        private void driveDecode(
            long traceId,
            DirectBufferEx buffer,
            int offset,
            int length,
            boolean last)
        {
            pendingTraceId = traceId;
            inputLast = last;

            if (abandoned || transform.done)
            {
                if (!abandoned)
                {
                    flushServerWindow(traceId, 0L, 0, 0L, decodeWindow());
                }
                return;
            }

            if (encodeSlot == NO_SLOT)
            {
                encodeSlot = encodePool.acquire(initialId);
            }
            if (encodeSlot == NO_SLOT)
            {
                cleanup(traceId);
                return;
            }

            final DirectBufferEx srcBuf;
            final int srcOffset;
            final int srcLimit;

            if (decodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx decodeBuf = decodePool.buffer(decodeSlot);
                if (length > 0)
                {
                    decodeBuf.putBytes(decodeSlotOffset, buffer, offset, length);
                    decodeSlotOffset += length;
                }
                srcBuf = decodeBuf;
                srcOffset = 0;
                srcLimit = decodeSlotOffset;
            }
            else
            {
                srcBuf = buffer;
                srcOffset = offset;
                srcLimit = offset + length;
            }

            JsonPipeline.Status status;
            boolean blocked = false;
            do
            {
                final MutableDirectBufferEx encodeBuf = encodePool.buffer(encodeSlot);
                final JsonPipelineResult result = pipeline.transform(srcBuf, srcOffset, srcLimit, last,
                    encodeBuf, encodeSlotOffset, encodeLimit());
                status = result.status();
                encodeSlotOffset += result.produced();

                if (status == JsonPipeline.Status.SUSPENDED)
                {
                    final int before = encodeSlotOffset;
                    driveDelegateData(traceId, state);
                    blocked = encodeSlotOffset == before;
                }
            }
            while (status == JsonPipeline.Status.SUSPENDED && !blocked);

            switch (status)
            {
            case STARVED:
                carryDecodeSlot(srcBuf, srcLimit - pipeline.remaining(), pipeline.remaining(), traceId);
                // give whatever just landed in encodeSlot a chance to drain before deciding whether the
                // caller's ceiling can safely widen -- a settled delegate with real window open drains
                // this immediately (a no-op otherwise: settled, no delegate yet, or still no window)
                driveDelegateData(traceId, state);
                // only ever widen the caller's ceiling once BOTH slots are fully drained -- decodeSlot
                // empty (bound via minInitialNoAck, mirroring HttpServerFactory#flushNetWindow's
                // decodable = decodeMax - decodeSlotOffset) is not enough on its own: bytes already
                // forwarded to encodeSlot but not yet delivered to a still-settling/backpressured
                // delegate are just as much outstanding backlog as anything still sitting in decodeSlot.
                // Granting a fresh window while encodeSlotOffset > 0 lets the caller's ceiling advance
                // by a full decodeWindow() on every STARVED beat even though there is no guarantee the
                // encode side will have drained by the time that much new input actually arrives -- a
                // monotonic-window regression waiting to happen the instant it doesn't. Withholding here
                // costs nothing: once the delegate drains and onDelegateProgress resumes decode from the
                // carried slot, any still-STARVED outcome re-enters this same case with encodeSlotOffset
                // back at 0 and grants the deferred credit then
                if (encodeSlotOffset == 0)
                {
                    flushServerWindow(traceId, 0L, 0, decodeSlotOffset, decodeWindow());
                }
                break;
            case COMPLETED:
                cleanupDecodeSlot();
                onDocumentComplete(traceId);
                break;
            case REJECTED:
                cleanupDecodeSlot();
                respondInvalidParams(traceId);
                break;
            default:
                // SUSPENDED but blocked on delegate backpressure: carry the whole (unconsumed) window
                // and withhold the window re-grant above, so the real caller is throttled by the
                // delegate's own window rather than a fixed one-shot cap
                carryDecodeSlot(srcBuf, srcOffset, srcLimit - srcOffset, traceId);
                break;
            }
        }

        private int encodeLimit()
        {
            return delegate == null && binding.limited
                ? encodePool.slotCapacity() - EXECUTE_HEADER_HEADROOM
                : encodePool.slotCapacity();
        }

        private void carryDecodeSlot(
            DirectBufferEx srcBuf,
            int from,
            int carryLength,
            long traceId)
        {
            if (carryLength > 0)
            {
                if (decodeSlot == NO_SLOT)
                {
                    decodeSlot = decodePool.acquire(initialId);
                }
                if (decodeSlot == NO_SLOT)
                {
                    cleanup(traceId);
                    return;
                }
                final MutableDirectBufferEx decodeBuf = decodePool.buffer(decodeSlot);
                decodeBuf.putBytes(0, srcBuf, from, carryLength);
                decodeSlotOffset = carryLength;
            }
            else
            {
                cleanupDecodeSlot();
            }
        }

        // fires once after every event the transform processes -- including from inside a still-running
        // JsonPipeline#transform call -- so dispatch happens the instant enough is known (the target name
        // plus either its own "arguments" key or proof none is coming), not only once the whole request
        // has finished parsing
        private void onArgsProgress()
        {
            if (!ready && !transform.malformed && transform.name != null &&
                (transform.argsSeen || transform.wrapperClosed))
            {
                ready = true;
                resolveAndDispatch(pendingTraceId, transform.name);
            }
            else if (ready && delegate != null && !bodyFinalized && transform.argsClosed)
            {
                finalizeBody(pendingTraceId);
            }
        }

        // the request finished parsing (COMPLETED) without dispatch ever having fired inline -- only
        // possible when the target's own "arguments" key never arrived at all (an empty-arguments
        // dispatch, handled inside dispatchToDelegate, always fires inline the instant that is known) or
        // when the target name itself is missing or the request malformed
        private void onDocumentComplete(
            long traceId)
        {
            if (!ready)
            {
                ready = true;
                final String targetName = transform.name;
                if (transform.malformed || targetName == null || targetName.isEmpty())
                {
                    respondInvalidParams(traceId);
                }
                else
                {
                    resolveAndDispatch(traceId, targetName);
                }
            }
        }

        // resolves the target tool's route through the exact same call a real tools/call BEGIN goes
        // through (McpBindingConfig.resolve(McpBeginExFW, long)), via a synthetic, reused-builder
        // McpBeginExFW carrying only the target name -- byte-for-byte the same enforcement, zero
        // duplicated logic. No route (unknown name or not authorized) answers isError:true; a resolved
        // route constructs and drives the real delegate.
        private void resolveAndDispatch(
            long traceId,
            String targetName)
        {
            final McpBeginExFW targetBeginEx = mcpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(mcpTypeId)
                .toolsCall(t -> t.sessionId("").name(targetName).contentLength(-1))
                .build();
            if (binding.limited && admission == null)
            {
                admission = new RouteAdmission();
            }
            final McpRouteConfig route = admission == null
                ? binding.resolve(targetBeginEx, authorization)
                : binding.resolve(traceId, targetBeginEx, authorization, admission);

            if (admission != null && admission.pending())
            {
                admission.acquire(traceId, authorization, () ->
                {
                    if (!abandoned)
                    {
                        resolveAndDispatch(traceId, targetName);
                    }
                });
            }
            else if (route != null)
            {
                recordToolCall(targetName);
                final String identifier = route.strip(targetBeginEx);
                final String prefix = route.prefix(targetBeginEx);
                dispatchToDelegate(traceId, route, identifier, prefix);
            }
            else if (admission != null && admission.refused())
            {
                respondLimited(traceId);
            }
            else
            {
                respondNotFound(traceId);
            }
        }

        // by-usage-style eager policies rank by recent call frequency; this is their only write
        // side, firing once per resolved tools/call dispatch, after authorization has already
        // admitted the call
        private void recordToolCall(
            String targetName)
        {
            final McpProxyCache.McpListCache listCache = binding.cache != null
                ? binding.cache.cacheOf(McpBeginExFW.KIND_TOOLS_LIST)
                : null;
            if (listCache != null && listCache.eagerConfigured())
            {
                listCache.mcpToolsEager().recorder().record(authorization, targetName);
            }
        }

        private void respondNotFound(
            long traceId)
        {
            abandoned = true;
            cleanupDecodeSlot();
            cleanupEncodeSlot();
            cachedBuf = new UnsafeBufferEx(EXECUTE_NOT_FOUND_RESPONSE);
            cachedLen = EXECUTE_NOT_FOUND_RESPONSE.length;
            doServerBegin(traceId);
            emitIfReady(traceId);
        }

        private void respondLimited(
            long traceId)
        {
            abandoned = true;
            doServerReset(traceId, limitedResetEx(admission));
            cleanupDecodeSlot();
            cleanupEncodeSlot();
        }

        private void respondInvalidParams(
            long traceId)
        {
            abandoned = true;
            closeAdmission();
            final McpResetExFW resetEx = mcpResetExRW
                .wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(mcpTypeId)
                .error(e -> e.code(ERROR_CODE_INVALID_PARAMS).message(ERROR_MESSAGE_INVALID_PARAMS))
                .build();
            doServerReset(traceId, resetEx);
            cleanupDecodeSlot();
            cleanupEncodeSlot();
            if (delegate != null)
            {
                delegate.releasePermit();
                delegate.client.doClientAbort(traceId);
            }
        }

        // folds any bytes the generator has written since its own last wrap into encodeSlotOffset and
        // repositions the generator at the new offset (length() back to zero), so a direct (non-generator)
        // write that follows -- the reconstructed header, later the padding and closing brace -- always
        // lands immediately after everything produced so far, whether this runs from inside a still-running
        // JsonPipeline#transform call or between calls
        private void syncEncodeSlotOffset(
            MutableDirectBufferEx encodeBuf)
        {
            final int pending = generator.length();
            if (pending != 0)
            {
                encodeSlotOffset += pending;
                generator.wrap(encodeBuf, encodeSlotOffset, encodePool.slotCapacity());
            }
        }

        // reconstructs the fixed leading portion of the wire body a direct tools/call for the resolved
        // target would have carried -- {"name":"<target>","arguments": -- ahead of whatever the target's
        // own arguments value has already produced (nothing, in the common name-before-arguments field
        // order; the value's own already-forwarded bytes, shifted forward to make room, in the reverse
        // order) -- then constructs and drives the real delegate with an upper-bound contentLength
        private void dispatchToDelegate(
            long traceId,
            McpRouteConfig route,
            String identifier,
            String prefix)
        {
            final MutableDirectBufferEx encodeBuf = encodePool.buffer(encodeSlot);
            syncEncodeSlotOffset(encodeBuf);

            final byte[] identifierBytes = identifier.getBytes(StandardCharsets.UTF_8);
            headerLength = writeExecuteHeader(identifierBytes);

            final int alreadyProduced = encodeSlotOffset;
            if (alreadyProduced > 0)
            {
                if (headerLength + alreadyProduced > encodePool.slotCapacity())
                {
                    // the reverse (arguments-before-name) field order defers the header until the whole
                    // value has already streamed past with no room reserved for it; making room now would
                    // overflow the slot -- a legitimate, bounded degradation for that field order, failed
                    // loudly rather than silently truncating the delegate's body
                    respondInvalidParams(traceId);
                    return;
                }
                encodeBuf.putBytes(headerLength, encodeBuf, 0, alreadyProduced);
            }
            encodeBuf.putBytes(0, new UnsafeBufferEx(executeHeaderArray), 0, headerLength);
            encodeSlotOffset = headerLength + alreadyProduced;

            if (!transform.argsClosed)
            {
                generator.wrap(encodeBuf, encodeSlotOffset, encodePool.slotCapacity());
            }

            if (transform.argsSeen)
            {
                argsUpperBound = transform.argsClosed
                    ? alreadyProduced
                    : outerContentLength - transform.argsValueStreamOffset;
            }
            else
            {
                argsUpperBound = -1L;
            }

            final int argsLength = argsUpperBound >= 0L ? (int) argsUpperBound : EXECUTE_DEFAULT_ARGUMENTS.length;
            final int declaredContentLength = headerLength + argsLength + EXECUTE_BODY_CLOSE.length;

            delegate = new McpServer(
                binding,
                lifecycle,
                sender,
                originId,
                routedId,
                initialId,
                route.id,
                affinity,
                authorization,
                identifier,
                prefix.length() + declaredContentLength,
                timeout,
                prefix);
            delegate.permit = admission != null ? admission.permit() : null;

            driveDelegateBegin(traceId, state);

            if (!transform.argsSeen)
            {
                encodeBuf.putBytes(encodeSlotOffset, new UnsafeBufferEx(EXECUTE_DEFAULT_ARGUMENTS), 0,
                    EXECUTE_DEFAULT_ARGUMENTS.length);
                encodeSlotOffset += EXECUTE_DEFAULT_ARGUMENTS.length;
                finalizeBody(traceId);
            }
            else if (transform.argsClosed)
            {
                finalizeBody(traceId);
            }
        }

        // originates the delegate's own initial-side lifecycle with a synthetic, reused-builder BEGIN
        // frame -- the same self-dispatch idiom the factory's own private newStream(...) helper uses to
        // originate frames -- which itself registers the delegate's McpClient against its upstream
        // McpLifecycleClient. This registers a second, independent request against that exact same
        // McpLifecycleClient (reachable via sibling-inner-class private access): register() fires
        // onLifecycleSettled immediately if the route's lifecycle already settled from an earlier
        // request (a warm route), or queues it to fire alongside the delegate's own callback once a
        // fresh lifecycle round trip completes -- either way, driveDelegateData never runs before the
        // delegate's McpClient actually has a sender to forward through
        private void driveDelegateBegin(
            long traceId,
            int state)
        {
            // the delegate's own initial-side maximum must never advertise less than this outer
            // execute_tool request already promised the real caller on their one shared reply channel --
            // restarting at zero let the delegate's own onServerBegin -> flushServerWindow send a second,
            // smaller WINDOW, regressing what the real caller already recorded and tripping its
            // monotonic-window assertion. sequence/acknowledge stay at zero (the delegate's own,
            // self-contained numbering) since this outer request's own first window already advertised
            // acknowledge=0 too -- there is no divergence to seed there, only maximum ever shrank
            delegate.initialMax = initialMax;

            final BeginFW syntheticBegin = beginRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(initialId)
                .sequence(0L)
                .acknowledge(0L)
                .state(state)
                .maximum(initialMax)
                .traceId(traceId)
                .authorization(authorization)
                .affinity(affinity)
                .extension(emptyRO.buffer(), emptyRO.offset(), emptyRO.sizeof())
                .build();
            delegate.onServerMessage(BeginFW.TYPE_ID, syntheticBegin.buffer(), syntheticBegin.offset(),
                syntheticBegin.sizeof());

            delegate.client.lifecycle.register(traceId, this);
        }

        // the target's own arguments value has either fully closed (its real length now known exactly)
        // or was never present at all (the default {} already written directly) -- computes the padding
        // needed to make the resident body match the upper-bound contentLength already promised to the
        // delegate, writes it plus the closing brace, fixes the body's total length, and starts draining
        private void finalizeBody(
            long traceId)
        {
            if (bodyFinalized)
            {
                return;
            }
            bodyFinalized = true;

            final MutableDirectBufferEx encodeBuf = encodePool.buffer(encodeSlot);
            syncEncodeSlotOffset(encodeBuf);

            if (transform.argsSeen)
            {
                // bodyBytesSent + encodeSlotOffset is the cumulative total produced so far (everything
                // already drained to the delegate, plus whatever is still resident); headerLength is
                // subtracted exactly once regardless of how many drains have happened in between, since
                // it was counted into bodyBytesSent (a drain) the first time this body's own header left
                // the slot -- encodeSlotOffset alone only reflects bytes since the *last* drain and so
                // undercounts (or goes negative) once the body has been drained more than once
                final int argsBytesSent = bodyBytesSent + encodeSlotOffset - headerLength;
                final int padding = (int) argsUpperBound - argsBytesSent;
                if (padding < 0)
                {
                    // the byte-preserving delivery produced more bytes than the computed upper bound
                    // allowed for -- the upper-bound invariant is violated; fail loudly rather than send
                    // a corrupt, truncated body to the delegate
                    respondInvalidParams(traceId);
                    return;
                }
                for (int i = 0; i < padding; i++)
                {
                    encodeBuf.putByte(encodeSlotOffset + i, (byte) ' ');
                }
                encodeSlotOffset += padding;
            }

            encodeBuf.putBytes(encodeSlotOffset, new UnsafeBufferEx(EXECUTE_BODY_CLOSE), 0, EXECUTE_BODY_CLOSE.length);
            encodeSlotOffset += EXECUTE_BODY_CLOSE.length;
            bodyLength = bodyBytesSent + encodeSlotOffset;

            driveDelegateData(traceId, state);
        }

        // drives the delegate's own initial-side DATA, chunked from whatever is currently resident in the
        // encode slot, resuming once the delegate's upstream lifecycle has settled and again each time the
        // delegate's own client reports more of its real downstream window open -- bodyBytesSent is what
        // makes this resumable across however many production/drain cycles a large arguments value takes:
        // a synthetic caller has no caller-side backpressure of its own to lean on (unlike a real one,
        // which McpServer's own onClientWindow-derived grant already keeps from ever overrunning this same
        // window), so this must track and respect that window itself
        private void driveDelegateData(
            long traceId,
            int state)
        {
            // the delegate's own McpClient only acquires a sender (and any real window) once its
            // upstream lifecycle round trip actually completes; driveDecode's own SUSPENDED handling
            // can reach here well before that -- a large arguments value can fill the encode slot long
            // before a real network round trip settles. This deliberately does not check
            // client.sender itself: before it is established, client.initialAck/initialMax are still
            // their zero defaults, so windowAvailable below is naturally 0 and the loop simply does not
            // run -- the same arithmetic a real (non-synthetic) caller's own driveDelegateData-equivalent
            // path (McpServer#onServerDataWithPrefix -> McpClient#doClientData) already relies on to
            // never call doData against a not-yet-connected sender
            if (settled || delegate == null || encodeSlotOffset == 0)
            {
                return;
            }

            final MutableDirectBufferEx encodeBuf = encodePool.buffer(encodeSlot);
            final McpClient client = delegate.client;
            final long clientLimit = client.initialAck + client.initialMax;
            final int windowAvailable = (int) Math.max(0L, clientLimit - bodyBytesSent);
            final int sendable = Math.min(encodeSlotOffset, windowAvailable);

            int sent = 0;
            while (sent < sendable)
            {
                final int chunk = Math.min(sendable - sent, maxServerWindow());
                final boolean first = bodyBytesSent == 0;
                final boolean last = bodyFinalized && bodyBytesSent + chunk >= bodyLength;
                final int flags = (first ? INIT : NONE) | (last ? FIN : NONE);

                // each chunk's own reserved must match its own byte count -- the delegate's client
                // advances its own sequence by reserved each time it forwards a chunk onward
                // (McpClient.doClientData), so a chunk reserved of 0 never advances that downstream
                // sequence past 0, and every following chunk is forwarded on a stale, repeated sequence
                // a real peer (or k3po) rejects as out of order. The last chunk still folds in whatever
                // this outer request's own inbound DATA aggregated beyond the reconstructed body's own
                // length (initialSeq - bodyLength, e.g. the caller's own wrapper text this reconstructed
                // body doesn't carry) so the delegate's own initialSeq still lands exactly on the outer's
                // already-final value once this completes, matching what the real caller's own frames
                // (a later timeout abort, in particular) will always show from here on
                final int chunkReserved = last ? (int) (chunk + initialSeq - bodyLength) : chunk;

                final DataFW syntheticData = dataRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                    .originId(originId)
                    .routedId(routedId)
                    .streamId(initialId)
                    .sequence((long) bodyBytesSent)
                    .acknowledge(0L)
                    .state(state)
                    .maximum(0)
                    .traceId(traceId)
                    .authorization(authorization)
                    .flags(flags)
                    .budgetId(0L)
                    .reserved(chunkReserved)
                    .payload(encodeBuf, sent, chunk)
                    .build();
                delegate.onServerMessage(DataFW.TYPE_ID, syntheticData.buffer(), syntheticData.offset(),
                    syntheticData.sizeof());

                sent += chunk;
                bodyBytesSent += chunk;
            }

            if (sent > 0)
            {
                final int remaining = encodeSlotOffset - sent;
                if (remaining > 0)
                {
                    encodeBuf.putBytes(0, encodeBuf, sent, remaining);
                }
                encodeSlotOffset = remaining;
            }

            if (bodyFinalized && bodyBytesSent >= bodyLength)
            {
                settled = true;
                cleanupEncodeSlot();

                if (StreamState.initialClosed(state))
                {
                    doDelegateEnd(traceId, state);
                }
            }
            else if (encodeSlotOffset > 0)
            {
                client.onWindowGrown = () -> onDelegateProgress(traceId);
            }
        }

        // drains whatever the delegate's window (or, before its lifecycle has settled, simply having a
        // sender at all) newly allows, then -- if that freed the encode slot and there is carried input
        // still waiting in decodeSlot -- resumes decoding it. Production paused for either reason (lifecycle
        // not yet settled, or the delegate's own window exhausted) resumes through this same path, since
        // both leave decodeSlot holding whatever driveDecode could not yet hand off to the pipeline
        private void onDelegateProgress(
            long traceId)
        {
            driveDelegateData(traceId, state);
            if (!settled && encodeSlotOffset == 0)
            {
                if (decodeSlot != NO_SLOT)
                {
                    driveDecode(traceId, writeBuffer, 0, 0, inputLast);
                }
                else if (!abandoned && !transform.done)
                {
                    // both slots are now drained with nothing carried to resume decoding -- driveDecode's
                    // own STARVED case withholds the caller's window regrant for exactly this reason
                    // (encodeSlotOffset was > 0 at the time), so nothing else will ever re-grant it once
                    // the delegate's drain that just freed it happens off of a real, independent async
                    // window from the delegate's own upstream, not from a new driveDecode call
                    flushServerWindow(traceId, 0L, 0, 0L, decodeWindow());
                }
            }
        }

        // the delegate's initial side ends when the real caller's does, never before: the caller
        // defers its own END until it has the response, which is what leaves the initial stream open
        // long enough for a CHALLENGE to come back and be answered, or for a guard on the route to
        // acquire a credential. Ending it as soon as the body was written made this re-dispatch the
        // one caller that does not do that, and any target needing either would be aborted mid-flight
        private void doDelegateEnd(
            long traceId,
            int state)
        {
            // driveDelegateData's own reserved accounting already brought the delegate's initialSeq up to
            // exactly this outer request's own final initialSeq, so this END's sequence just continues
            // that same value -- not initialSeq + bodyLength, which double-counts a value the DATA loop
            // already folded in. From here on the delegate's counter matches exactly what the real
            // caller's own frames (a later timeout abort, in particular) will show, permanently, since
            // neither side advances further after this point
            final EndFW syntheticEnd = endRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(initialId)
                .sequence(initialSeq)
                .acknowledge(0L)
                .state(state)
                .maximum(0)
                .traceId(traceId)
                .authorization(authorization)
                .build();
            delegate.onServerMessage(EndFW.TYPE_ID, syntheticEnd.buffer(), syntheticEnd.offset(),
                syntheticEnd.sizeof());
        }

        private void emitIfReady(
            long traceId)
        {
            if (!ready || StreamState.replyClosed(state))
            {
                return;
            }

            while (emitOffset < cachedLen)
            {
                final int replyWin = replyMax - (int) (replySeq - replyAck) - replyPad;
                if (replyWin <= 0)
                {
                    return;
                }
                final int chunkLen = Math.min(replyWin, cachedLen - emitOffset);
                doServerData(traceId, 0L, COMPLETE, chunkLen, cachedBuf, emitOffset, chunkLen);
                emitOffset += chunkLen;
            }

            doServerEnd(traceId);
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
                encodeSlotOffset = 0;
            }
        }

        private void closeAdmission()
        {
            if (admission != null)
            {
                admission.close();
            }
        }

        private void cleanup(
            long traceId)
        {
            abandoned = true;
            closeAdmission();
            cleanupDecodeSlot();
            cleanupEncodeSlot();
            doServerReset(traceId, emptyRO);
            if (delegate != null)
            {
                delegate.releasePermit();
                delegate.client.doClientAbort(traceId);
            }
        }

        private void doServerBegin(
            long traceId)
        {
            state = StreamState.openingReply(state);
            doBegin(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, affinity, emptyRO);
        }

        private void doServerData(
            long traceId,
            long budgetId,
            int flags,
            int reserved,
            DirectBufferEx payload,
            int offset,
            int length)
        {
            doData(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, flags, budgetId, reserved, payload, offset, length);
            replySeq += reserved;
        }

        private void doServerEnd(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                doEnd(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization);
            }
        }

        private void doServerAbort(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                state = StreamState.abortingReply(state);
                doAbort(sender, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization);
            }
        }

        private void doServerWindow(
            long traceId,
            long budgetId,
            int padding)
        {
            state = StreamState.openInitial(state);
            doWindow(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                traceId, authorization, budgetId, padding);
        }

        private void flushServerWindow(
            long traceId,
            long budgetId,
            int padding,
            long minInitialNoAck,
            int minInitialMax)
        {
            final long newInitialAck = Math.max(initialAck, initialSeq - minInitialNoAck);
            final int newInitialMax = Math.max(initialMax, minInitialMax);

            if (newInitialAck > initialAck || newInitialMax > initialMax || !StreamState.initialOpened(state))
            {
                initialAck = newInitialAck;
                initialMax = newInitialMax;
                doServerWindow(traceId, budgetId, padding);
            }
        }

        private void doServerReset(
            long traceId,
            Flyweight extension)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                doReset(sender, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, authorization,
                    extension);
            }
        }
    }

    private final class McpClient implements McpRouteRequest
    {
        private final McpServer server;
        private final long originId;
        private final long routedId;
        private final McpLifecycleClient lifecycle;

        private long initialId;
        private long replyId;

        private MessageConsumer sender;
        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private int initialPad;

        // set only by a synthetic caller (McpExecuteToolServer) that fed this client more initial-side
        // DATA than its window at the time could accept and is waiting for more of it to open up --
        // null for every real caller, which is already paced by its own server-side window grant
        // (itself derived from this same client's onClientWindow) and so never overruns it to begin with
        private Runnable onWindowGrown;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private McpClient(
            McpServer server,
            long routedId)
        {
            this.server = server;
            this.originId = server.lifecycle.originId;
            this.routedId = routedId;
            this.lifecycle = server.lifecycle.supplyClient(routedId);
        }

        private void doClientBegin(
            long traceId,
            long authorization)
        {
            lifecycle.doClientBegin(traceId, authorization);
            lifecycle.register(traceId, this);
        }

        @Override
        public void onLifecycleSettled(
            long traceId)
        {
            if (StreamState.initialClosed(state) || StreamState.replyClosed(state))
            {
                return;
            }

            final String sid = lifecycle.sessionId;
            if (sid != null)
            {
                initialId = supplyInitialIdAffinity.applyAsLong(routedId, sessionIdAffinity.applyAsLong(sid));
                replyId = supplyReplyId.applyAsLong(initialId);

                final McpBeginExFW beginEx = mcpBeginExRW
                    .wrap(codecBuffer, 0, codecBuffer.capacity())
                    .typeId(mcpTypeId)
                    .inject(b -> injectInitialBeginEx(b, sid, server.identifier,
                        server.contentLength - server.prefix.length(), server.timeout))
                    .build();

                sender = newStream(this::onClientMessage, originId, routedId, initialId,
                    initialSeq, initialAck, state, initialMax, traceId, server.authorization, server.affinity, beginEx);
                state = StreamState.openingInitial(state);
            }
            else if (lifecycle.resolved)
            {
                // resetting the initial side alone is a no-op once this request's own (small)
                // body already arrived and closed it -- which is the common case -- so the
                // caller would otherwise never learn this call failed; aborting the reply too
                // closes the stream regardless of which side is still open
                server.doServerReset(traceId);
                server.doServerAbort(traceId);
            }
            else
            {
                // this connect has only issued a preauthorize challenge so far, still awaiting
                // an interactive answer -- and the caller of this very request may be the one
                // about to provide it (the challenge is relayed to the same session), so wait
                // for the real outcome instead of failing now; added directly rather than via
                // register(), which would just re-fire onLifecycleSettled synchronously since
                // settled is already latched true
                lifecycle.awaitResolution(this);
            }
        }

        private void doClientData(
            long traceId,
            long budgetId,
            int flags,
            int reserved,
            DirectBufferEx payload,
            int offset,
            int length)
        {
            if (!StreamState.closed(state))
            {
                doData(sender, originId, routedId, initialId,
                    initialSeq, initialAck, state, initialMax, traceId, server.authorization,
                    flags, budgetId, reserved, payload, offset, length);
                initialSeq += reserved;
            }
        }

        private void doClientFlush(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            OctetsFW extension)
        {
            doFlush(sender, originId, routedId, initialId,
                initialSeq, initialAck, state, initialMax,
                traceId, authorization, budgetId, reserved, extension);
        }

        private void doClientEnd(
            long traceId)
        {
            if (!StreamState.initialClosed(state))
            {
                if (StreamState.initialOpening(state))
                {
                    state = StreamState.closeInitial(state);
                    doEnd(sender, originId, routedId, initialId,
                        initialSeq, initialAck, state, initialMax, traceId, server.authorization);
                }
                state = StreamState.closeInitial(state);
            }
        }

        private void doClientAbort(
            long traceId)
        {
            if (!StreamState.initialClosed(state))
            {
                if (StreamState.initialOpening(state))
                {
                    state = StreamState.abortingInitial(state);
                    state = StreamState.closeInitial(state);
                    doAbort(sender, originId, routedId, initialId,
                        initialSeq, initialAck, state, initialMax, traceId, server.authorization);
                }
                state = StreamState.closeInitial(state);
            }
        }

        private void doClientWindow(
            long traceId,
            long budgetId,
            int padding)
        {
            if (StreamState.initialOpening(state))
            {
                state = StreamState.openReply(state);
                doWindow(sender, originId, routedId, replyId,
                    replySeq, replyAck, state, replyMax, traceId, server.authorization, budgetId, padding);
            }
        }

        private void flushClientWindow(
            long traceId,
            long budgetId,
            int padding,
            long minReplyNoAck,
            int minReplyMax)
        {
            final long newReplyAck = Math.max(replyAck, replySeq - minReplyNoAck);
            final int newReplyMax = Math.max(replyMax, minReplyMax);

            if (newReplyAck > replyAck || newReplyMax > replyMax || !StreamState.replyOpened(state))
            {
                replyAck = newReplyAck;
                replyMax = newReplyMax;
                doClientWindow(traceId, budgetId, padding);
            }
        }

        private void doClientReset(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                if (StreamState.initialOpening(state))
                {
                    state = StreamState.closeReply(state);
                    doReset(sender, originId, routedId, replyId,
                        replySeq, replyAck, state, replyMax, traceId, server.authorization, emptyRO);
                }
                state = StreamState.closeReply(state);
            }
        }

        private void doClientChallenge(
            long traceId,
            long authorization,
            Flyweight extension)
        {
            doChallenge(sender, originId, routedId, replyId,
                replySeq, replyAck, state, replyMax, traceId, authorization, extension);
        }

        private void onClientMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onClientBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onClientData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onClientEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onClientAbort(abort);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onClientFlush(flush);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onClientWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onClientReset(reset);
                break;
            case ChallengeFW.TYPE_ID:
                final ChallengeFW challenge = challengeRO.wrap(buffer, index, index + length);
                onClientChallenge(challenge);
                break;
            default:
                break;
            }
        }

        private void onClientFlush(
            FlushFW flush)
        {
            server.doServerFlush(flush.traceId(), flush.authorization(),
                flush.budgetId(), flush.reserved(), flush.extension());
        }

        private void onClientChallenge(
            ChallengeFW challenge)
        {
            server.doServerChallenge(challenge.traceId(), challenge.authorization(), challenge.extension());
        }

        private void onClientBegin(
            BeginFW begin)
        {
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();
            final long traceId = begin.traceId();
            final OctetsFW extension = begin.extension();

            replySeq = sequence;
            replyAck = acknowledge;

            state = StreamState.openInitial(state);

            final McpBeginExFW beginEx = extension.get(mcpBeginExRO::tryWrap);
            final Flyweight replyExtension = beginEx != null
                ? rewriteReplyBeginEx(beginEx)
                : emptyRO;
            server.doServerBegin(traceId, replyExtension);

            flushClientWindow(traceId, 0L, 0, 0L, 0);
        }

        private Flyweight rewriteReplyBeginEx(
            McpBeginExFW beginEx)
        {
            final String sid = server.lifecycle.sessionId;
            return mcpBeginExRW
                .wrap(codecBuffer, 0, codecBuffer.capacity())
                .typeId(mcpTypeId)
                .inject(b -> injectReplyBeginEx(b, sid, beginEx))
                .build();
        }

        private void onClientData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long budgetId = data.budgetId();
            final int flags = data.flags();
            final int reserved = data.reserved();
            final OctetsFW payload = data.payload();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge <= replyAck;

            replySeq = sequence + reserved;

            assert replyAck <= replySeq;

            server.doServerData(traceId, budgetId, flags, reserved,
                payload.buffer(), payload.offset(), payload.sizeof());
        }

        private void onClientEnd(
            EndFW end)
        {
            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();
            final long traceId = end.traceId();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge <= replyAck;

            replySeq = sequence;

            assert replyAck <= replySeq;

            state = StreamState.closeReply(state);
            server.doServerEnd(traceId, end.extension());
        }

        private void onClientAbort(
            AbortFW abort)
        {
            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();
            final long traceId = abort.traceId();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge <= replyAck;

            replySeq = sequence;

            assert replyAck <= replySeq;

            state = StreamState.closeReply(state);
            server.doServerAbort(traceId);
        }

        private void onClientWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();
            final long budgetId = window.budgetId();
            final int padding = window.padding();

            assert acknowledge <= sequence;
            assert sequence <= initialSeq;
            assert acknowledge >= initialAck;
            assert maximum + acknowledge >= initialMax + initialAck;

            initialAck = acknowledge;
            initialMax = maximum;
            initialPad = padding;

            assert initialAck <= initialSeq;
            server.flushServerWindow(traceId, budgetId, padding, initialSeq - initialAck, initialMax);

            if (onWindowGrown != null)
            {
                final Runnable resume = onWindowGrown;
                onWindowGrown = null;
                resume.run();
            }
        }

        private void onClientReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final long traceId = reset.traceId();
            final OctetsFW extension = reset.extension();

            assert acknowledge <= sequence;
            assert sequence <= initialSeq;
            assert acknowledge >= initialAck;

            initialAck = acknowledge;

            assert initialAck <= initialSeq;

            state = StreamState.closeInitial(state);

            server.doServerReset(traceId, extension);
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
        assert receiver != null;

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
        DirectBufferEx payload,
        int offset,
        int length)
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
            .payload(payload, offset, length)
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
        long authorization,
        OctetsFW extension)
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
            .extension(extension.buffer(), extension.offset(), extension.sizeof())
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
        OctetsFW extension)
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
}
