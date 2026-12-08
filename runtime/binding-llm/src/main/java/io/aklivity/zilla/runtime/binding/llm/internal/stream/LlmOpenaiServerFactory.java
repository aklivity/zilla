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
package io.aklivity.zilla.runtime.binding.llm.internal.stream;

import static io.aklivity.zilla.runtime.binding.llm.internal.stream.LlmOpenaiDialectFactorySpi.NAME;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static java.nio.charset.StandardCharsets.UTF_8;

import java.nio.ByteBuffer;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.LongUnaryOperator;
import java.util.function.Predicate;
import java.util.function.Supplier;

import jakarta.json.Json;
import jakarta.json.JsonException;
import jakarta.json.JsonObjectBuilder;

import org.agrona.collections.Long2ObjectHashMap;

import io.aklivity.zilla.runtime.binding.llm.config.LlmAuthorizationResult;
import io.aklivity.zilla.runtime.binding.llm.config.LlmBindingConfig;
import io.aklivity.zilla.runtime.binding.llm.config.LlmRouteConfig;
import io.aklivity.zilla.runtime.binding.llm.dialect.LlmDialectHandler;
import io.aklivity.zilla.runtime.binding.llm.internal.LlmBinding;
import io.aklivity.zilla.runtime.binding.llm.internal.types.Array32FW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.llm.internal.types.HttpHeaderFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.queue.LlmReplyFrameFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.Capability;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.ChallengeFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.HttpDataExFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.LlmAbortExFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.LlmBeginExFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.LlmChallengeExFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.LlmDataExFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.LlmEndExFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.LlmErrorFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.LlmFlushExFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.LlmResetExFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.LlmSectionDataExFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.LlmSectionType;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.LlmSectionTypeFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.LlmUsageFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.llm.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.common.json.JsonEnvelope;
import io.aklivity.zilla.runtime.common.json.JsonEvent;
import io.aklivity.zilla.runtime.common.json.JsonEx;
import io.aklivity.zilla.runtime.common.json.JsonGeneratorEx;
import io.aklivity.zilla.runtime.common.json.JsonGeneratorEx.Completion;
import io.aklivity.zilla.runtime.common.json.JsonParserEx;
import io.aklivity.zilla.runtime.common.json.JsonParserEx.StringEventPositions;
import io.aklivity.zilla.runtime.common.json.view.JsonStringBody;
import io.aklivity.zilla.runtime.common.json.view.JsonStringView;
import io.aklivity.zilla.runtime.common.lang.SegmentTransferTarget;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.budget.BudgetDebit;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.util.Flags;

public final class LlmOpenaiServerFactory implements LlmDialectHandler
{
    private static final String HTTP_TYPE_NAME = "http";
    private static final String HEADER_METHOD = ":method";
    private static final String HEADER_PATH = ":path";
    private static final String HEADER_STATUS = ":status";
    private static final int FRAMING_CAPABILITIES_MASK = 1 << Capability.FRAMING.ordinal();
    private static final String HEADER_CONTENT_TYPE = "content-type";
    private static final String HEADER_AUTHORIZATION = "authorization";
    private static final String METHOD_POST = "POST";
    private static final String PATH_CHAT_COMPLETIONS = "/v1/chat/completions";
    private static final String DIALECT_PREFIX = NAME + ":";
    private static final String STATUS_OK = "200";
    private static final String STATUS_UNAUTHORIZED = "401";
    private static final int NO_MAX_OUTPUT_TOKENS = -1;
    private static final int STATUS_BAD_REQUEST = 400;
    private static final int STATUS_NOT_FOUND = 404;
    private static final int STATUS_UNSUPPORTED_MEDIA_TYPE = 415;
    private static final int STATUS_INTERNAL_SERVER_ERROR = 500;
    private static final String CONTENT_TYPE_JSON = "application/json";
    private static final String CONTENT_TYPE_EVENT_STREAM = "text/event-stream";
    private static final DirectBufferEx HEADER_STATUS_BUFFER = constant(HEADER_STATUS);
    private static final DirectBufferEx HEADER_CONTENT_TYPE_BUFFER = constant(HEADER_CONTENT_TYPE);
    private static final DirectBufferEx STATUS_OK_BUFFER = constant(STATUS_OK);
    private static final DirectBufferEx CONTENT_TYPE_JSON_BUFFER = constant(CONTENT_TYPE_JSON);
    private static final DirectBufferEx CONTENT_TYPE_EVENT_STREAM_BUFFER =
        constant(CONTENT_TYPE_EVENT_STREAM);
    private static final DirectBufferEx DIALECT_BUFFER = constant(NAME);
    private static final String UNAUTHORIZED_BODY = "{\"error\":{\"message\":\"Incorrect API key provided.\"," +
        "\"type\":\"invalid_request_error\",\"param\":null,\"code\":\"invalid_api_key\"}}";

    private static final String MESSAGE_PARSE_ERROR = "We could not parse the JSON body of your request.";
    private static final String MESSAGE_MODEL_MISSING = "Missing required parameter: 'model'.";
    private static final String MESSAGE_MODEL_NOT_FOUND = "The model `%s` does not exist or you do not have access to it.";
    private static final String CODE_MODEL_NOT_FOUND = "model_not_found";
    private static final String MESSAGE_MODEL_ORDER =
        "The 'model' parameter must precede 'messages' and 'tools' in a request that does not fit the decode buffer.";
    private static final String MESSAGE_ROLE_MISSING = "Missing required parameter: 'role'.";
    private static final String MESSAGE_ROLE_ORDER = "The 'role' parameter must precede 'content' in each message.";
    private static final String MESSAGE_TOOL_CALL_ID_ORDER =
        "The 'tool_call_id' parameter must precede 'content' in a tool message.";
    private static final String MESSAGE_PART_TYPE_ORDER = "The 'type' parameter must be the first member of each content part.";
    private static final String MESSAGE_ATTRIBUTE_TOO_LARGE = "A content part attribute value is too large.";
    private static final Map<String, StringEventPositions> PARSER_CONFIG =
        Map.of(JsonParserEx.STRING_EVENT_POSITIONS, StringEventPositions.QUOTED);

    private static final int REPLY_PADDING_FRACTION = 8;
    private static final int RESPONSE_ESCAPE_EXPANSION = 6;
    private static final String DELIMITER_END = ">";
    private static final int ARGS_HEADROOM = 16;
    private static final Map<String, Object> ESCAPED_OPTIONS = Map.of(JsonGeneratorEx.GENERATE_ESCAPED, true);
    private static final int NO_TAKEN = -1;
    private static final int ARGS_IDLE = 0;
    private static final int ARGS_FULL = 1;
    private static final int ARGS_DONE = 2;
    private static final int ARGS_HELD = 3;
    private static final int ARGS_WAIT = 4;
    private static final int MIN_TEXT_INPUT = "\"content\":\"\"".length();
    private static final String MEMBER_TEXT = "text";
    private static final byte[] REASONING_PREFIX = "{\"text\":\"".getBytes(UTF_8);
    private static final byte[] REASONING_SUFFIX = "\"}".getBytes(UTF_8);
    private static final DirectBufferEx REASONING_PREFIX_BUFFER = new UnsafeBufferEx(REASONING_PREFIX);
    private static final DirectBufferEx REASONING_SUFFIX_BUFFER = new UnsafeBufferEx(REASONING_SUFFIX);

    private static final OctetsFW EMPTY_OCTETS = new OctetsFW().wrap(new UnsafeBufferEx(new byte[0]), 0, 0);
    private static final DirectBufferEx QUOTE = new UnsafeBufferEx("\"".getBytes(UTF_8));
    private static final DirectBufferEx DONE_BUFFER = new UnsafeBufferEx("[DONE]".getBytes(UTF_8));
    private static final DirectBufferEx EMPTY_BUFFER = new UnsafeBufferEx(new byte[0]);
    private static final DirectBufferEx STREAM_OPTIONS_SECTION =
        new UnsafeBufferEx("{\"stream_options\":{\"include_usage\":true}}".getBytes(UTF_8));
    private static final DirectBufferEx CONTROL_CLOSE = new UnsafeBufferEx("}".getBytes(UTF_8));
    private static final DirectBufferEx CONTROL_BEGIN = new UnsafeBufferEx("{".getBytes(UTF_8));
    private static final DirectBufferEx CONTROL_CONTINUE = new UnsafeBufferEx(",".getBytes(UTF_8));
    private static final String SHARED_PREFIX = "x:";

    private static final int MIN_WINDOW = 64;
    private static final int CONTROL_GROWTH = 3;


    private static final String MEMBER_STREAM = "stream";
    private static final String MEMBER_STREAM_OPTIONS = "stream_options";
    private static final String MEMBER_STOP = "stop";
    private static final String MEMBER_SERVICE_TIER = "service_tier";
    private static final String ROLE_TOOL = "tool";
    private static final String ROLE_USER = "user";
    private static final String ROLE_ASSISTANT = "assistant";
    private static final String ROLE_SYSTEM = "system";
    private static final String ROLE_DEVELOPER = "developer";
    private static final String TYPE_TEXT = "text";
    private static final String TYPE_REFUSAL = "refusal";


    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final ResetFW resetRO = new ResetFW();
    private final WindowFW windowRO = new WindowFW();
    private final ChallengeFW challengeRO = new ChallengeFW();
    private final HttpBeginExFW httpBeginExRO = new HttpBeginExFW();
    private final LlmRequestHeaders headersRO = new LlmRequestHeaders();

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final ChallengeFW.Builder challengeRW = new ChallengeFW.Builder();

    private final HttpBeginExFW.Builder httpBeginExRW = new HttpBeginExFW.Builder();
    private final HttpDataExFW.Builder httpDataExRW = new HttpDataExFW.Builder();
    private final LlmReplyFrameFW.Builder replyFrameRW = new LlmReplyFrameFW.Builder();
    private final LlmReplyFrameFW replyFrameRO = new LlmReplyFrameFW();
    private final Array32FW<HttpHeaderFW> eventHeadersRO = new Array32FW<>(new HttpHeaderFW());
    private final LlmBeginExFW llmBeginExRO = new LlmBeginExFW();
    private final LlmChallengeExFW llmChallengeExRO = new LlmChallengeExFW();
    private final LlmBeginExFW.Builder llmBeginExRW = new LlmBeginExFW.Builder();
    private final LlmDataExFW llmDataExRO = new LlmDataExFW();
    private final LlmSectionAttributes replyAttributes = new LlmSectionAttributes();
    private final LlmMemberKeys memberKeys = new LlmMemberKeys(NAME);
    private final LlmRecycler<JsonParserEx> requestParsers =
        new LlmRecycler<>(() -> JsonEx.createParser(PARSER_CONFIG), JsonParserEx::reset);
    private final LlmRecycler<JsonParserEx> replyParsers = new LlmRecycler<>(JsonEx::createParser, JsonParserEx::reset);
    private final LlmRecycler<JsonGeneratorEx> generators = new LlmRecycler<>(JsonEx::createGenerator, JsonGeneratorEx::reset);
    private final LlmRecycler<JsonGeneratorEx> escapedGenerators =
        new LlmRecycler<>(() -> JsonEx.createGenerator(ESCAPED_OPTIONS), JsonGeneratorEx::reset);
    private final LlmRecycler<LlmReasoningScanner> scanners =
        new LlmRecycler<>(() -> new LlmReasoningScanner(LlmReasoningTags.DEFAULTS), LlmReasoningScanner::begin);
    private final LlmRecycler<LlmOpenaiAttributeProbe> probes = new LlmRecycler<>(LlmOpenaiAttributeProbe::new, probe -> {});
    private final LlmRecycler<LlmSectionAttributes> sectionAttributes =
        new LlmRecycler<>(LlmSectionAttributes::new, LlmSectionAttributes::clear);
    private final LlmRecycler<LlmOpenaiBlockWriter> blockWriters =
        new LlmRecycler<>(() -> new LlmOpenaiBlockWriter(JsonEx.createGenerator()), LlmOpenaiBlockWriter::reset);
    private final LlmRecycler<LlmUtf8Text> texts = new LlmRecycler<>(LlmUtf8Text::new, text -> text.set(null));
    private final LlmRecycler<LlmControlHold> holds = new LlmRecycler<>(LlmControlHold::new, LlmControlHold::reset);
    private final StringBuilder controlKey = new StringBuilder();
    private final LlmDecimal decimal = new LlmDecimal();
    private LlmSectionType appDataType;
    private int appDataMessage;
    private LlmSectionAttributes appDataAttributes;
    private final Consumer<LlmSectionTypeFW.Builder> appDataTypeItem = type -> type.set(appDataType);
    private final Consumer<LlmSectionDataExFW.Builder> appDataSectionItem = this::writeAppDataSection;
    private String controlName;
    private String modelName;
    private DirectBufferEx modelBytes;
    private DirectBufferEx beginStatus;
    private DirectBufferEx beginContentType;
    private final Consumer<HttpHeaderFW.Builder> beginStatusItem =
        header -> header.name(HEADER_STATUS_BUFFER, 0, HEADER_STATUS_BUFFER.capacity())
            .value(beginStatus, 0, beginStatus.capacity());
    private final Consumer<HttpHeaderFW.Builder> beginContentTypeItem =
        header -> header.name(HEADER_CONTENT_TYPE_BUFFER, 0, HEADER_CONTENT_TYPE_BUFFER.capacity())
            .value(beginContentType, 0, beginContentType.capacity());
    private final byte[] obfuscationBytes = new byte[OBFUSCATION_MIN + OBFUSCATION_RANGE];
    private final UnsafeBufferEx obfuscationBuffer = new UnsafeBufferEx(obfuscationBytes);
    private static final int REPLY_TAIL_MAX = 64;
    private static final String ZERO = "0";
    private static final int OBFUSCATION_MIN = 4;
    private static final int OBFUSCATION_RANGE = 28;
    private static final String MEMBER_ARGUMENTS = "arguments";
    private final LlmDataExFW.Builder llmDataExRW = new LlmDataExFW.Builder();
    private final LlmFlushExFW.Builder llmFlushExRW = new LlmFlushExFW.Builder();
    private final LlmResetExFW llmResetExRO = new LlmResetExFW();
    private final LlmEndExFW llmEndExRO = new LlmEndExFW();
    private final LlmAbortExFW llmAbortExRO = new LlmAbortExFW();
    private final Flyweight.Visitor<HttpBeginExFW> httpBeginExReader = httpBeginExRO::tryWrap;
    private final Flyweight.Visitor<LlmResetExFW> llmResetExReader = llmResetExRO::tryWrap;
    private final Flyweight.Visitor<LlmBeginExFW> llmBeginExReader = llmBeginExRO::tryWrap;
    private final Flyweight.Visitor<LlmDataExFW> llmDataExReader = llmDataExRO::tryWrap;
    private final Flyweight.Visitor<LlmEndExFW> llmEndExReader = llmEndExRO::tryWrap;
    private final Flyweight.Visitor<LlmAbortExFW> llmAbortExReader = llmAbortExRO::tryWrap;
    private final Flyweight.Visitor<LlmChallengeExFW> llmChallengeExReader = llmChallengeExRO::tryWrap;

    private final EngineContext context;
    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx extBuffer;
    private static final MutableDirectBufferEx NO_BUFFER = new UnsafeBufferEx(new byte[0]);
    private static final int REPLY_FRAME_OVERHEAD = 64;
    private static final int ENTRY_HEADER = 21;
    private static final int ENTRY_FLAGS = 4;
    private static final int ENTRY_TRACE = 5;
    private static final int ENTRY_AUTHORIZATION = 13;
    private static final int REPLY_FLAG_END = 0x40;
    private static final int REPLY_FLAG_ERROR = 0x20;

    private final LongUnaryOperator supplyInitialId;
    private final LongUnaryOperator supplyReplyId;
    private final BindingHandler streamFactory;
    private final BufferPool decodePool;
    private final BufferPool replyEncodePool;
    private final BufferPool blockPool;
    private final BufferPool replyPool;
    private final Long2ObjectHashMap<LlmBindingConfig> bindings;
    private final int decodeMax;
    private final int replyPadding;
    private final int llmTypeId;
    private final int httpTypeId;

    private final LlmOpenaiServerDecoder decodeStart = this::decodeStart;
    private final LlmOpenaiServerDecoder decodeRootStart = this::decodeRootStart;
    private final LlmOpenaiServerDecoder decodeLookahead = this::decodeLookahead;
    private final LlmOpenaiServerDecoder decodeRoot = this::decodeRoot;
    private final LlmOpenaiServerDecoder decodeRootControl = this::decodeRootControl;
    private final LlmOpenaiServerDecoder decodeRootControlEnd = this::decodeRootControlEnd;
    private final LlmOpenaiServerDecoder decodeMessagesStart = this::decodeMessagesStart;
    private final LlmOpenaiServerDecoder decodeMessages = this::decodeMessages;
    private final LlmOpenaiServerDecoder decodeMessage = this::decodeMessage;
    private final LlmOpenaiServerDecoder decodeRole = this::decodeRole;
    private final LlmOpenaiServerDecoder decodeToolCallId = this::decodeToolCallId;
    private final LlmOpenaiServerDecoder decodeContent = this::decodeContent;
    private final LlmOpenaiServerDecoder decodeRefusal = this::decodeRefusal;
    private final LlmOpenaiServerDecoder decodeToolCallsStart = this::decodeToolCallsStart;
    private final LlmOpenaiServerDecoder decodeToolCalls = this::decodeToolCalls;
    private final LlmOpenaiServerDecoder decodeAnnotationsStart = this::decodeAnnotationsStart;
    private final LlmOpenaiServerDecoder decodeAnnotations = this::decodeAnnotations;
    private final LlmOpenaiServerDecoder decodeToolsStart = this::decodeToolsStart;
    private final LlmOpenaiServerDecoder decodeTools = this::decodeTools;
    private final LlmOpenaiServerDecoder decodeParts = this::decodeParts;
    private final LlmOpenaiServerDecoder decodePart = this::decodePart;
    private final LlmOpenaiServerDecoder decodeImageBlock = this::decodeImageBlock;
    private final LlmOpenaiServerDecoder decodeAudioBlock = this::decodeAudioBlock;
    private final LlmOpenaiServerDecoder decodeDocumentBlock = this::decodeDocumentBlock;
    private final LlmOpenaiServerDecoder decodeBlockKey = this::decodeBlockKey;
    private final LlmOpenaiServerDecoder decodeBlockFunction = this::decodeBlockFunction;
    private final LlmOpenaiServerDecoder decodeBlockFunctionKey = this::decodeBlockFunctionKey;
    private final LlmOpenaiServerDecoder decodeBlockDrop = this::decodeBlockDrop;
    private final LlmOpenaiServerDecoder decodeBlockCopy = this::decodeBlockCopy;
    private final LlmOpenaiServerDecoder decodeBlockUnescape = this::decodeBlockUnescape;
    private final LlmOpenaiServerDecoder decodeBlockUnescaped = this::decodeBlockUnescaped;
    private final LlmOpenaiServerDecoder decodeControlStream = this::decodeControlStream;
    private final LlmOpenaiServerDecoder decodeControlOptions = this::decodeControlOptions;
    private final LlmOpenaiServerDecoder decodeControlOptionsKey = this::decodeControlOptionsKey;
    private final LlmOpenaiServerDecoder decodeControlUsage = this::decodeControlUsage;
    private final LlmOpenaiServerDecoder decodeControlObfuscation = this::decodeControlObfuscation;
    private final LlmOpenaiServerDecoder decodeControlStop = this::decodeControlStop;
    private final LlmOpenaiServerDecoder decodeControlStopText = this::decodeControlStopText;
    private final LlmOpenaiServerDecoder decodeControlTier = this::decodeControlTier;
    private final LlmOpenaiServerDecoder decodeControlMember = this::decodeControlMember;
    private final LlmBlockHandler blockKey = this::onBlockKey;
    private final LlmBlockHandler blockFunction = this::onBlockFunction;
    private final LlmBlockHandler blockFunctionKey = this::onBlockFunctionKey;
    private final LlmBlockHandler blockDrop = this::onBlockDrop;
    private final LlmBlockHandler blockCopy = this::onBlockCopy;
    private final LlmBlockHandler blockUnescape = this::onBlockUnescape;
    private final LlmBlockHandler blockUnescaped = this::onBlockUnescaped;
    private final LlmBlockHandler controlStream = this::onControlStream;
    private final LlmBlockHandler controlOptions = this::onControlOptions;
    private final LlmBlockHandler controlOptionsKey = this::onControlOptionsKey;
    private final LlmBlockHandler controlUsage = this::onControlUsage;
    private final LlmBlockHandler controlObfuscation = this::onControlObfuscation;
    private final LlmBlockHandler controlStop = this::onControlStop;
    private final LlmBlockHandler controlStopText = this::onControlStopText;
    private final LlmBlockHandler controlTier = this::onControlTier;
    private final LlmBlockHandler controlValue = this::onControlValue;
    private final LlmBlockHandler rootControl = this::onRootControl;
    private final LlmOpenaiServerDecoder decodeTool = this::decodeTool;
    private final LlmOpenaiServerDecoder decodeBlockStart = this::decodeBlockStart;
    private final LlmOpenaiServerDecoder decodeBlockFlush = this::decodeBlockFlush;
    private final LlmOpenaiServerDecoder decodeText = this::decodeText;
    private final LlmOpenaiServerDecoder decodeTextContinue = this::decodeTextContinue;
    private final LlmOpenaiServerDecoder decodeTextHeld = this::decodeTextHeld;
    private final LlmOpenaiServerDecoder decodeTextTail = this::decodeTextTail;
    private final LlmOpenaiServerDecoder decodeRootEnd = this::decodeRootEnd;
    private final LlmOpenaiServerDecoder decodeSkip = this::decodeSkip;
    private final LlmOpenaiServerDecoder decodeControlValue = this::decodeControlValue;
    private final LlmOpenaiServerDecoder decodeControlSeparator = this::decodeControlSeparator;
    private final LlmOpenaiServerDecoder decodeMaxOutputTokensValue = this::decodeMaxOutputTokensValue;
    private final LlmOpenaiServerDecoder decodeEnd = this::decodeEnd;
    private final LlmOpenaiServerDecoder decodeIgnore = this::decodeIgnore;

    private final SegmentTransferTarget pieceTarget = new SegmentTransferTarget();
    private final MutableDirectBufferEx unitBuffer;
    private final JsonStringBody body = new JsonStringBody();

    public LlmOpenaiServerFactory(
        EngineContext context)
    {
        this.context = context;
        this.writeBuffer = context.writeBuffer();
        this.extBuffer = new UnsafeBufferEx(new byte[writeBuffer.capacity()]);
        this.unitBuffer = new UnsafeBufferEx(new byte[writeBuffer.capacity()]);
        this.decodePool = context.bufferPool();
        this.replyEncodePool = context.bufferPool().duplicate();
        this.blockPool = context.bufferPool().duplicate();
        this.replyPool = context.bufferPool().duplicate();
        this.decodeMax = decodePool.slotCapacity();
        this.replyPadding = replyPool.slotCapacity() / REPLY_PADDING_FRACTION;
        this.supplyInitialId = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.streamFactory = context.streamFactory();
        this.bindings = new Long2ObjectHashMap<>();
        this.llmTypeId = context.supplyTypeId(LlmBinding.NAME);
        this.httpTypeId = context.supplyTypeId(HTTP_TYPE_NAME);
    }

    public void attach(
        LlmBindingConfig binding)
    {
        bindings.put(binding.id, binding);
    }

    public void detach(
        long bindingId)
    {
        bindings.remove(bindingId);
    }

    @Override
    public boolean detect(
        JsonEnvelope headers)
    {
        return LlmHeaderBytes.equalToIgnoreCase(headers.get(HEADER_METHOD, 0), METHOD_POST) &&
            LlmHeaderBytes.equalTo(headers.get(HEADER_PATH, 0), PATH_CHAT_COMPLETIONS) &&
            LlmHeaderBytes.isMediaType(headers.get(HEADER_CONTENT_TYPE, 0), CONTENT_TYPE_JSON);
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
        final long originId = begin.originId();
        final long routedId = begin.routedId();
        final long initialId = begin.streamId();
        final long authorization = begin.authorization();
        final HttpBeginExFW httpBeginEx = begin.extension().get(httpBeginExReader);

        final LlmBindingConfig binding = bindings.get(routedId);

        MessageConsumer newStream = null;

        if (binding != null && httpBeginEx != null)
        {
            final LlmRequestHeaders headers = headersRO.wrap(httpBeginEx);
            final DirectBufferEx contentTypeValue = headers.get(HEADER_CONTENT_TYPE, 0);
            final DirectBufferEx contentType = LlmHeaderBytes.equalTo(contentTypeValue, CONTENT_TYPE_JSON)
                ? CONTENT_TYPE_JSON_BUFFER
                : contentTypeValue != null ? asBuffer(header(headers, HEADER_CONTENT_TYPE)) : null;

            if (!LlmHeaderBytes.isMediaType(headers.get(HEADER_CONTENT_TYPE, 0), CONTENT_TYPE_JSON))
            {
                newStream = new LlmOpenaiRejectHandler(network, originId, routedId, initialId,
                    Integer.toString(STATUS_UNSUPPORTED_MEDIA_TYPE),
                    errorBody(STATUS_UNSUPPORTED_MEDIA_TYPE, null, null, null, null))::onNetMessage;
            }
            else
            {
                final LlmAuthorizationResult authResult = binding.authorize(
                    begin.traceId(), routedId, initialId, authorization, headers, HEADER_AUTHORIZATION);

                if (!authResult.authorized())
                {
                    newStream = new LlmOpenaiRejectHandler(network, originId, routedId, initialId,
                        STATUS_UNAUTHORIZED, UNAUTHORIZED_BODY)::onNetMessage;
                }
                else
                {
                    final LlmRouteConfig route = binding.resolve(authResult.authorization());

                    if (route != null)
                    {
                        newStream = new LlmOpenaiServer(
                                network,
                                originId,
                                routedId,
                                initialId,
                                binding,
                                authResult.authorization(),
                                contentType,
                                authResult.deauthorize())::onNetMessage;
                    }
                    else
                    {
                        authResult.deauthorize().run();
                    }
                }
            }
        }

        return newStream;
    }

    private static String reason(
        int status)
    {
        return switch (status)
        {
        case 400 -> "Bad Request";
        case 401 -> "Unauthorized";
        case 403 -> "Forbidden";
        case 404 -> "Not Found";
        case 408 -> "Request Timeout";
        case 413 -> "Payload Too Large";
        case 415 -> "Unsupported Media Type";
        case 422 -> "Unprocessable Entity";
        case 429 -> "Too Many Requests";
        case 500 -> "Internal Server Error";
        case 502 -> "Bad Gateway";
        case 503 -> "Service Unavailable";
        case 504 -> "Gateway Timeout";
        default -> "Error";
        };
    }

    private void writeAppDataSection(
        LlmSectionDataExFW.Builder section)
    {
        if (appDataType != null)
        {
            section.type(appDataTypeItem).message(appDataMessage);
        }

        if (appDataAttributes != null)
        {
            appDataAttributes.writeTo(section);
        }
    }

    private String memoizeControlName(
        CharSequence target)
    {
        if (controlName == null || !matches(target, controlName))
        {
            controlName = target.toString();
        }

        return controlName;
    }

    private void memoizeModel(
        JsonParserEx parser)
    {
        if (modelName == null || !matches(parser.getStringView(), modelName))
        {
            modelName = parser.getString();
            modelBytes = constant(modelName);
        }
    }

    private static DirectBufferEx constant(
        String value)
    {
        final byte[] bytes = value.getBytes(UTF_8);
        final ByteBuffer direct = ByteBuffer.allocateDirect(bytes.length);

        direct.put(bytes);

        return new UnsafeBufferEx(direct);
    }

    private static String header(
        JsonEnvelope headers,
        String name)
    {
        final DirectBufferEx value = headers.get(name, 0);
        return value != null ? value.getStringWithoutLengthUtf8(0, value.capacity()) : null;
    }

    private static DirectBufferEx asBuffer(
        String value)
    {
        return new UnsafeBufferEx(value.getBytes(UTF_8));
    }

    private static String errorBody(
        int status,
        String type,
        String param,
        String code,
        String message)
    {
        final JsonObjectBuilder error = Json.createObjectBuilder()
            .add("message", message != null ? message : reason(status))
            .add("type", type != null ? type : errorType(status));

        if (param != null)
        {
            error.add("param", param);
        }
        else
        {
            error.addNull("param");
        }

        if (code != null)
        {
            error.add("code", code);
        }
        else if (status == 429)
        {
            error.add("code", "rate_limit_exceeded");
        }
        else
        {
            error.addNull("code");
        }

        return Json.createObjectBuilder()
            .add("error", error)
            .build()
            .toString();
    }

    private static String errorType(
        int status)
    {
        return status == 429 ? "requests" : status >= 500 ? "server_error" : "invalid_request_error";
    }

    @FunctionalInterface
    private interface LlmOpenaiReplyDecoder
    {
        int decode(
            LlmOpenaiStream stream,
            DirectBufferEx buffer,
            int offset,
            int limit);
    }

    private final LlmOpenaiReplyDecoder decodeReplyNext = this::decodeReplyNext;
    private final LlmOpenaiReplyDecoder decodeReplyResume = this::decodeReplyResume;
    private final LlmOpenaiReplyDecoder decodeReplyFinishChunk = this::decodeReplyFinishChunk;
    private final LlmOpenaiReplyDecoder decodeReplyFinishUsage = this::decodeReplyFinishUsage;
    private final LlmOpenaiReplyDecoder decodeReplyFinishDone = this::decodeReplyFinishDone;
    private final LlmOpenaiReplyDecoder decodeReplyFinishBody = this::decodeReplyFinishBody;
    private final LlmOpenaiReplyDecoder decodeReplyFinishEnd = this::decodeReplyFinishEnd;
    private final LlmOpenaiReplyDecoder decodeReplyTextHeld = this::decodeReplyTextHeld;
    private final LlmOpenaiReplyDecoder decodeReplyTextRoot = this::decodeReplyTextRoot;
    private final LlmOpenaiReplyDecoder decodeReplyTextObject = this::decodeReplyTextObject;
    private final LlmOpenaiReplyDecoder decodeReplyTextKey = this::decodeReplyTextKey;
    private final LlmOpenaiReplyDecoder decodeReplyTextValue = this::decodeReplyTextValue;
    private final LlmOpenaiReplyDecoder decodeReplyTextContinue = this::decodeReplyTextContinue;
    private final LlmOpenaiReplyDecoder decodeReplyTextSkip = this::decodeReplyTextSkip;
    private final LlmOpenaiReplyDecoder decodeReplyArgs = this::decodeReplyArgs;
    private final LlmOpenaiReplyDecoder decodeReplyArgsHeld = this::decodeReplyArgsHeld;
    private final LlmOpenaiReplyDecoder decodeReplyControlHeld = this::decodeReplyControlHeld;
    private final LlmOpenaiReplyDecoder decodeReplyControlValue = this::decodeReplyControlValue;
    private final LlmOpenaiReplyDecoder decodeReplyControlJudge = this::decodeReplyControlJudge;
    private final LlmOpenaiReplyDecoder decodeReplyTextDone = this::decodeReplyTextDone;

    private int decodeReplyResume(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return offset;
    }

    private int decodeReplyFinishChunk(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        stream.finishChunk();

        return offset;
    }

    private int decodeReplyFinishUsage(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        stream.finishUsage();

        return offset;
    }

    private int decodeReplyFinishDone(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        stream.finishDone();

        return offset;
    }

    private int decodeReplyFinishBody(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        stream.finishBody();

        return offset;
    }

    private int decodeReplyFinishEnd(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return offset;
    }

    private int decodeReplyNext(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return offset;
    }

    private int decodeReplyTextRoot(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final JsonParserEx parser = stream.wrapReply(buffer, offset);

        try
        {
            while (stream.decoder == decodeReplyTextRoot && parser.hasNextEvent())
            {
                stream.decoder = parser.nextEvent() == JsonEvent.START_DOCUMENT ? decodeReplyTextObject : decodeReplyTextDone;
            }
        }
        catch (JsonException ex)
        {
            stream.rejectReply();
        }

        return stream.positionReply(buffer, offset, decodeReplyTextRoot);
    }

    private int decodeReplyTextObject(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final JsonParserEx parser = stream.wrapReply(buffer, offset);

        try
        {
            while (stream.decoder == decodeReplyTextObject && parser.hasNextEvent())
            {
                stream.decoder = parser.nextEvent() == JsonEvent.START_OBJECT ? decodeReplyTextKey : decodeReplyTextDone;
            }
        }
        catch (JsonException ex)
        {
            stream.rejectReply();
        }

        return stream.positionReply(buffer, offset, decodeReplyTextObject);
    }

    private int decodeReplyTextKey(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final JsonParserEx parser = stream.wrapReply(buffer, offset);

        try
        {
            while (stream.decoder == decodeReplyTextKey && parser.hasNextEvent())
            {
                final JsonEvent event = parser.nextEvent();

                if (event == JsonEvent.KEY_NAME)
                {
                    stream.replySkipDepth = 0;
                    stream.decoder = stream.replyMember == null
                        ? stream.controlMember(parser.getStringView())
                        : stream.replyMember.contentEquals(parser.getStringView())
                            ? stream.replyMemberState
                            : decodeReplyTextSkip;
                }
                else
                {
                    stream.decoder = decodeReplyTextDone;
                }
            }
        }
        catch (JsonException ex)
        {
            stream.rejectReply();
        }

        return stream.positionReply(buffer, offset, decodeReplyTextKey);
    }

    private int decodeReplyTextValue(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return decodeReplyTextPiece(stream, buffer, offset, decodeReplyTextValue, true, false);
    }

    private int decodeReplyTextHeld(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return decodeReplyTextPiece(stream, buffer, offset, decodeReplyTextHeld, false, true);
    }

    private int decodeReplyTextContinue(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return decodeReplyTextPiece(stream, buffer, offset, decodeReplyTextContinue, false, false);
    }

    private int decodeReplyTextPiece(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        LlmOpenaiReplyDecoder state,
        boolean first,
        boolean held)
    {
        final JsonParserEx parser = held ? stream.replyParser() : stream.wrapReply(buffer, offset);

        boolean pending = held;
        boolean paused = false;
        boolean more = true;

        try
        {
            while (more && !paused && stream.decoder == state)
            {
                if (first)
                {
                    parser.mark();
                }

                final JsonEvent event;

                if (pending)
                {
                    pending = false;
                    event = JsonEvent.VALUE_STRING;
                }
                else
                {
                    more = parser.hasNextEvent();
                    event = more ? parser.nextEvent() : null;
                }

                if (more)
                {
                    if (event == JsonEvent.VALUE_STRING)
                    {
                        final boolean deferred = parser.deferredBytes();
                        final JsonStringView chars = parser.getStringView();
                        final int length = chars.length();
                        final int taken = length > 0 ? stream.onEncodeText(chars, length) : 0;

                        if (taken < length)
                        {
                            if (taken > 0)
                            {
                                parser.consumed(taken);
                                stream.decoder = decodeReplyTextHeld;
                            }
                            else if (first)
                            {
                                parser.rewind();
                            }
                            else
                            {
                                stream.decoder = decodeReplyTextHeld;
                            }

                            paused = true;
                        }
                        else if (deferred)
                        {
                            parser.consumed(length);
                            stream.decoder = decodeReplyTextContinue;
                        }
                        else
                        {
                            stream.decoder = decodeReplyTextDone;
                        }
                    }
                    else if (event == JsonEvent.START_OBJECT || event == JsonEvent.START_ARRAY)
                    {
                        stream.replySkipDepth = 1;
                        stream.decoder = decodeReplyTextSkip;
                    }
                    else
                    {
                        stream.decoder = decodeReplyTextKey;
                    }
                }
            }
        }
        catch (JsonException ex)
        {
            stream.rejectReply();
        }

        return paused ? stream.pauseReply(buffer, offset) : stream.positionReply(buffer, offset, state);
    }

    private int decodeReplyArgs(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return decodeReplyArgsPass(stream, buffer, offset, decodeReplyArgs, false);
    }

    private int decodeReplyArgsHeld(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return decodeReplyArgsPass(stream, buffer, offset, decodeReplyArgsHeld, true);
    }

    private int decodeReplyArgsPass(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        LlmOpenaiReplyDecoder state,
        boolean held)
    {
        final JsonParserEx parser = held ? stream.replyParser() : stream.wrapReply(buffer, offset);

        boolean resumed = held;
        boolean paused = false;
        boolean idle = false;

        try
        {
            while (!paused && !idle && (stream.decoder == decodeReplyArgs || stream.decoder == decodeReplyArgsHeld))
            {
                final int outcome = stream.pullArgs(parser, resumed);

                resumed = false;

                switch (outcome)
                {
                case ARGS_IDLE:
                    idle = true;
                    break;
                case ARGS_WAIT:
                    paused = true;
                    break;
                case ARGS_DONE:
                    stream.decoder = decodeReplyTextKey;
                    break;
                case ARGS_HELD:
                    stream.decoder = decodeReplyArgsHeld;
                    resumed = true;
                    paused = !stream.writable();
                    break;
                default:
                    stream.decoder = decodeReplyArgs;
                    paused = !stream.writable();
                    break;
                }
            }
        }
        catch (JsonException ex)
        {
            stream.rejectReply();
        }

        return paused ? stream.pauseReply(buffer, offset) : stream.positionReply(buffer, offset, state);
    }

    private int decodeReplyControlValue(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return decodeReplyControlPass(stream, buffer, offset, decodeReplyControlValue, false);
    }

    private int decodeReplyControlHeld(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return decodeReplyControlPass(stream, buffer, offset, decodeReplyControlHeld, true);
    }

    private int decodeReplyControlPass(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        LlmOpenaiReplyDecoder state,
        boolean held)
    {
        final JsonParserEx parser = held ? stream.replyParser() : stream.wrapReply(buffer, offset);

        boolean resumed = held;
        boolean paused = false;
        boolean idle = false;

        try
        {
            while (!paused && !idle &&
                (stream.decoder == decodeReplyControlValue || stream.decoder == decodeReplyControlHeld))
            {
                final int outcome = stream.pullControl(parser, resumed);

                resumed = false;

                switch (outcome)
                {
                case ARGS_IDLE:
                    idle = true;
                    break;
                case ARGS_WAIT:
                    paused = stream.pausedControl() || stream.generatorTight();
                    break;
                case ARGS_DONE:
                    stream.onEncodeControlEnd();
                    stream.decoder = decodeReplyTextKey;
                    break;
                case ARGS_HELD:
                    stream.decoder = decodeReplyControlHeld;
                    resumed = true;
                    paused = stream.pausedControl();
                    break;
                default:
                    stream.decoder = decodeReplyControlValue;
                    paused = stream.pausedControl();
                    break;
                }
            }
        }
        catch (JsonException ex)
        {
            stream.rejectReply();
        }

        return paused ? stream.pauseReply(buffer, offset) : stream.positionReply(buffer, offset, state);
    }

    private int decodeReplyControlJudge(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final JsonParserEx parser = stream.wrapReply(buffer, offset);

        try
        {
            if (parser.hasNextEvent())
            {
                stream.judgeMember(parser);
            }
        }
        catch (JsonException ex)
        {
            stream.rejectReply();
        }

        return stream.positionReply(buffer, offset, decodeReplyControlJudge);
    }

    private int decodeReplyTextSkip(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final JsonParserEx parser = stream.wrapReply(buffer, offset);

        try
        {
            while (stream.decoder == decodeReplyTextSkip && parser.hasNextEvent())
            {
                final JsonEvent event = parser.nextEvent();

                if (event == JsonEvent.VALUE_STRING && parser.deferredBytes())
                {
                    parser.consumed(parser.getStringView().length());
                }
                else if (event == JsonEvent.START_OBJECT || event == JsonEvent.START_ARRAY)
                {
                    stream.replySkipDepth++;
                }
                else if (event == JsonEvent.END_OBJECT || event == JsonEvent.END_ARRAY)
                {
                    stream.replySkipDepth--;
                }

                if (stream.replySkipDepth == 0 && event != JsonEvent.KEY_NAME)
                {
                    stream.decoder = decodeReplyTextKey;
                }
            }
        }
        catch (JsonException ex)
        {
            stream.rejectReply();
        }

        return stream.positionReply(buffer, offset, decodeReplyTextSkip);
    }

    private int decodeReplyTextDone(
        LlmOpenaiStream stream,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        stream.decoder = decodeReplyNext;
        stream.replyTailLength = 0;
        stream.dataDecoder = decodeReplyTextDone;

        return offset;
    }

    @FunctionalInterface
    private interface LlmBlockHandler
    {
        int handle(
            LlmOpenaiServer server,
            JsonEvent event,
            JsonParserEx parser);
    }

    @FunctionalInterface
    private interface LlmOpenaiServerDecoder
    {
        int decode(
            LlmOpenaiServer server,
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            DirectBufferEx buffer,
            int offset,
            int progress,
            int limit);
    }

    private int decodeLookahead(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        parser.mark();

        int depth = 0;
        boolean modelValue = false;

        while (server.decoder == decodeLookahead && parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();

            if (depth == 0 && event != JsonEvent.START_DOCUMENT && event != JsonEvent.START_OBJECT ||
                modelValue && event != JsonEvent.VALUE_STRING)
            {
                server.onDecodeParseError(traceId);
            }
            else
            {
                switch (event)
                {
                case START_OBJECT:
                case START_ARRAY:
                    depth++;
                    break;
                case END_OBJECT:
                case END_ARRAY:
                    depth--;
                    if (depth == 0)
                    {
                        server.onDecodeInvalidRequest(traceId, MESSAGE_MODEL_MISSING);
                    }
                    break;
                case KEY_NAME:
                    modelValue = depth == 1 && matches(parser.getStringView(), "model");
                    break;
                case VALUE_STRING:
                    if (parser.deferredBytes())
                    {
                        parser.consumed(parser.getStringView().length());
                    }
                    else if (modelValue)
                    {
                        memoizeModel(parser);
                        server.onDecodeModel(traceId, authorization, modelName);
                    }
                    break;
                default:
                    break;
                }
            }
        }

        if (server.decoder != decodeIgnore)
        {
            parser.rewind();

            if (server.decoder == decodeLookahead && limit - offset >= decodeMax)
            {
                server.onDecodeInvalidRequest(traceId, MESSAGE_MODEL_ORDER);
            }
        }

        return progress;
    }

    private int decodeStart(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        decode:
        if (parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            if (event != JsonEvent.START_DOCUMENT)
            {
                server.onDecodeParseError(traceId);
                break decode;
            }

            server.decoder = decodeRootStart;
        }

        return server.position();
    }

    private int decodeRootStart(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        decode:
        if (parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            if (event != JsonEvent.START_OBJECT)
            {
                server.onDecodeParseError(traceId);
                break decode;
            }

            server.decoder = decodeRoot;
        }

        return server.position();
    }

    private int decodeRoot(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        parser.mark();

        decode:
        if (parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            switch (event)
            {
            case KEY_NAME:
                final JsonStringView rootKey = parser.getStringView();
                server.onDecodeRootKey(rootKey);
                break;
            case END_OBJECT:
                server.onDecodeRootEnd(traceId);
                break;
            default:
                server.onDecodeParseError(traceId);
                break decode;
            }

        }

        return server.position();
    }

    private int decodeRootControl(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeBlock(server, traceId, authorization, decodeRootControl, rootControl);
    }

    private int onRootControl(
        LlmOpenaiServer server,
        JsonEvent event,
        JsonParserEx parser)
    {
        int outcome = LlmOpenaiBlockWriter.MORE;

        if (event == JsonEvent.KEY_NAME && isRootControl(parser.getStringView()))
        {
            server.controlMore(parser.getStringView(), decodeRootControl);
        }
        else if (event == JsonEvent.KEY_NAME)
        {
            parser.rewind();
            server.closeControl(decodeRoot);
        }
        else if (event == JsonEvent.END_OBJECT)
        {
            server.closeControl(decodeRootControlEnd);
        }
        else
        {
            outcome = LlmOpenaiBlockWriter.REJECT;
        }

        return outcome;
    }

    private int decodeRootControlEnd(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        server.onDecodeRootEnd(traceId);

        return server.position();
    }

    private boolean isRootControl(
        JsonStringView key)
    {
        return !matches(key, "messages") &&
            !matches(key, "tools") &&
            !matches(key, "max_completion_tokens") &&
            !matches(key, "max_tokens") &&
            !matches(key, "model") &&
            !matches(key, MEMBER_STREAM) &&
            !matches(key, MEMBER_STREAM_OPTIONS);
    }

    private int decodeMessagesStart(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        decode:
        if (parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            if (event != JsonEvent.START_ARRAY)
            {
                server.onDecodeParseError(traceId);
                break decode;
            }

            server.message = -1;
            server.decoder = decodeMessages;
        }

        return server.position();
    }

    private int decodeMessages(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        decode:
        if (parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            switch (event)
            {
            case START_OBJECT:
                server.message++;
                server.role = null;
                server.toolCallId = null;
                server.decoder = decodeMessage;
                break;
            case END_ARRAY:
                server.decoder = decodeRoot;
                break;
            default:
                server.onDecodeParseError(traceId);
                break decode;
            }

        }

        return server.position();
    }

    private int decodeMessage(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        parser.mark();

        decode:
        if (parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            switch (event)
            {
            case KEY_NAME:
                final JsonStringView key = parser.getStringView();
                if (matches(key, "role"))
                {
                    server.decoder = decodeRole;
                }
                else if (matches(key, "tool_call_id"))
                {
                    server.decoder = decodeToolCallId;
                }
                else if (matches(key, "content"))
                {
                    if (!textTyped(server))
                    {
                        server.onDecodeInvalidRequest(traceId,
                            server.role == null ? MESSAGE_ROLE_ORDER : MESSAGE_TOOL_CALL_ID_ORDER);
                        break decode;
                    }
                    server.decoder = decodeContent;
                }
                else if (matches(key, "refusal"))
                {
                    server.decoder = decodeRefusal;
                }
                else if (matches(key, "tool_calls"))
                {
                    server.decoder = decodeToolCallsStart;
                }
                else if (matches(key, "annotations"))
                {
                    server.decoder = decodeAnnotationsStart;
                }
                else
                {
                    server.control(key, server.message, decodeMessage);
                }
                break;
            case END_OBJECT:
                if (server.role == null)
                {
                    server.onDecodeInvalidRequest(traceId, MESSAGE_ROLE_MISSING);
                    break decode;
                }
                server.decoder = decodeMessages;
                break;
            default:
                server.onDecodeParseError(traceId);
                break decode;
            }

        }

        return server.position();
    }

    private int decodeRole(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        decode:
        if (parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            if (event != JsonEvent.VALUE_STRING)
            {
                server.onDecodeParseError(traceId);
                break decode;
            }

            if (!parser.deferredBytes())
            {
                final String role = roleName(parser.getStringView());
                final LlmSectionType roleType = role != null ? roleSectionType(role) : null;

                if (roleType != null)
                {
                    server.role = role;
                    server.roleType = roleType;
                    server.decoder = decodeMessage;
                }
                else
                {
                    server.skipDepth = 1;
                    server.skipThen = decodeMessages;
                    server.decoder = decodeSkip;
                }
            }
        }

        return server.position();
    }

    private int decodeToolCallId(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        decode:
        if (parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            if (event != JsonEvent.VALUE_STRING)
            {
                server.onDecodeParseError(traceId);
                break decode;
            }

            if (!parser.deferredBytes())
            {
                server.toolCallId = parser.getString();
                server.decoder = decodeMessage;
            }
        }

        return server.position();
    }

    private int decodeContent(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        parser.mark();

        decode:
        if (parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            switch (event)
            {
            case VALUE_STRING:
                server.text(textBlockType(server), textToolCallId(server), decodeMessage);
                parser.rewind();
                server.decoder = decodeText;
                break decode;
            case START_ARRAY:
                server.decoder = decodeParts;
                break;
            case VALUE_NULL:
                server.decoder = decodeMessage;
                break;
            default:
                server.onDecodeParseError(traceId);
                break decode;
            }

        }

        return server.position();
    }

    private int decodeRefusal(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        parser.mark();

        decode:
        if (parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            switch (event)
            {
            case VALUE_STRING:
                server.text(LlmSectionType.ASSISTANT_REFUSAL, null, decodeMessage);
                parser.rewind();
                server.decoder = decodeText;
                break decode;
            case VALUE_NULL:
                server.decoder = decodeMessage;
                break;
            default:
                server.onDecodeParseError(traceId);
                break decode;
            }

        }

        return server.position();
    }

    private int decodeAnnotationsStart(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        decode:
        if (parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            switch (event)
            {
            case START_ARRAY:
                server.capture(LlmSectionType.CITATIONS, server.message, decodeMessage);
                server.decoder = decodeAnnotations;
                break;
            case VALUE_NULL:
                server.decoder = decodeMessage;
                break;
            default:
                server.onDecodeParseError(traceId);
                break decode;
            }

        }

        return server.position();
    }

    private int decodeAnnotations(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        while (server.decoder == decodeAnnotations && parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            final boolean deferred = event == JsonEvent.VALUE_STRING && parser.deferredBytes();

            switch (event)
            {
            case START_OBJECT:
            case START_ARRAY:
                server.captureDepth++;
                break;
            case END_OBJECT:
            case END_ARRAY:
                server.captureDepth--;
                break;
            case VALUE_STRING:
                if (deferred)
                {
                    parser.consumed(parser.getStringView().length());
                }
                break;
            default:
                break;
            }

            if (server.captureDepth == 0 && !deferred)
            {
                server.endCapture(traceId, authorization);
            }
        }

        return server.position();
    }

    private int decodeToolCallsStart(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        decode:
        if (parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            switch (event)
            {
            case START_ARRAY:
                server.decoder = decodeToolCalls;
                break;
            case VALUE_NULL:
                server.decoder = decodeMessage;
                break;
            default:
                server.onDecodeParseError(traceId);
                break decode;
            }

        }

        return server.position();
    }

    private int decodeToolCalls(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        decode:
        if (parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            switch (event)
            {
            case START_OBJECT:
                server.beginToolCall();
                server.decoder = decodeBlockKey;
                break;
            case END_ARRAY:
                server.decoder = decodeMessage;
                break;
            default:
                server.onDecodeParseError(traceId);
                break decode;
            }

        }

        return server.position();
    }

    private int decodeBlock(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        LlmOpenaiServerDecoder state,
        LlmBlockHandler handler)
    {
        final JsonParserEx parser = server.parser;

        boolean stalled = !server.drainBlock();

        while (!stalled && server.decoder == state)
        {
            if (!server.stageBlock())
            {
                stalled = true;
            }
            else if (parser.hasNextEvent())
            {
                final int outcome = server.onBlockEvent(parser.nextEvent(), parser, handler);

                if (outcome == LlmOpenaiBlockWriter.REJECT)
                {
                    server.onDecodeParseError(traceId);
                }
                else if (outcome == LlmOpenaiBlockWriter.STALL)
                {
                    stalled = true;
                }
            }
            else
            {
                break;
            }
        }

        return server.position();
    }

    private int decodeBlockFlush(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        server.flushBlock();

        return progress;
    }

    private int decodeBlockKey(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeBlock(server, traceId, authorization, decodeBlockKey, blockKey);
    }

    private int decodeBlockFunction(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeBlock(server, traceId, authorization, decodeBlockFunction, blockFunction);
    }

    private int decodeBlockFunctionKey(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeBlock(server, traceId, authorization, decodeBlockFunctionKey, blockFunctionKey);
    }

    private int decodeBlockDrop(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeBlock(server, traceId, authorization, decodeBlockDrop, blockDrop);
    }

    private int decodeBlockCopy(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeBlock(server, traceId, authorization, decodeBlockCopy, blockCopy);
    }

    private int decodeBlockUnescape(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeBlock(server, traceId, authorization, decodeBlockUnescape, blockUnescape);
    }

    private int decodeBlockUnescaped(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeBlock(server, traceId, authorization, decodeBlockUnescaped, blockUnescaped);
    }

    private int onBlockKey(
        LlmOpenaiServer server,
        JsonEvent event,
        JsonParserEx parser)
    {
        int outcome = LlmOpenaiBlockWriter.MORE;

        if (event == JsonEvent.KEY_NAME)
        {
            switch (server.blockWriter.rootAction(parser.getStringView()))
            {
            case LlmOpenaiBlockWriter.ACTION_FUNCTION:
                server.decoder = decodeBlockFunction;
                break;
            case LlmOpenaiBlockWriter.ACTION_COPY:
                server.decodeBlockCopyNext = decodeBlockKey;
                server.decoder = decodeBlockCopy;
                break;
            default:
                server.decodeBlockDropNext = decodeBlockKey;
                server.decoder = decodeBlockDrop;
                break;
            }
        }
        else if (event == JsonEvent.END_OBJECT && server.blockWriter.functioned())
        {
            server.endToolCall();
        }
        else
        {
            outcome = LlmOpenaiBlockWriter.REJECT;
        }

        return outcome;
    }

    private int onBlockFunction(
        LlmOpenaiServer server,
        JsonEvent event,
        JsonParserEx parser)
    {
        int outcome = LlmOpenaiBlockWriter.MORE;

        if (event == JsonEvent.START_OBJECT)
        {
            server.decoder = decodeBlockFunctionKey;
        }
        else
        {
            outcome = LlmOpenaiBlockWriter.REJECT;
        }

        return outcome;
    }

    private int onBlockFunctionKey(
        LlmOpenaiServer server,
        JsonEvent event,
        JsonParserEx parser)
    {
        int outcome = LlmOpenaiBlockWriter.MORE;

        if (event == JsonEvent.KEY_NAME)
        {
            if (server.blockWriter.functionAction(parser.getStringView(), parser) == LlmOpenaiBlockWriter.ACTION_UNESCAPE)
            {
                server.decoder = decodeBlockUnescape;
            }
            else
            {
                server.decodeBlockDropNext = decodeBlockFunctionKey;
                server.decoder = decodeBlockDrop;
            }
        }
        else if (event == JsonEvent.END_OBJECT)
        {
            server.blockWriter.closeFunction();
            server.decoder = decodeBlockKey;
        }
        else
        {
            outcome = LlmOpenaiBlockWriter.REJECT;
        }

        return outcome;
    }

    private int onBlockDrop(
        LlmOpenaiServer server,
        JsonEvent event,
        JsonParserEx parser)
    {
        return onBlockValue(server, server.blockWriter.drop(event, parser), server.decodeBlockDropNext);
    }

    private int onBlockCopy(
        LlmOpenaiServer server,
        JsonEvent event,
        JsonParserEx parser)
    {
        return onBlockValue(server, server.blockWriter.copyValue(event, parser), server.decodeBlockCopyNext);
    }

    private int onBlockUnescape(
        LlmOpenaiServer server,
        JsonEvent event,
        JsonParserEx parser)
    {
        int outcome = server.blockWriter.unescape(event, parser);

        if (outcome == LlmOpenaiBlockWriter.VALUE)
        {
            server.decoder = decodeBlockUnescaped;
            outcome = LlmOpenaiBlockWriter.MORE;
        }

        return outcome;
    }

    private int onBlockUnescaped(
        LlmOpenaiServer server,
        JsonEvent event,
        JsonParserEx parser)
    {
        return onBlockValue(server, server.blockWriter.unescaped(event), decodeBlockFunctionKey);
    }

    private int decodeControlStream(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeBlock(server, traceId, authorization, decodeControlStream, controlStream);
    }

    private int decodeControlOptions(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeBlock(server, traceId, authorization, decodeControlOptions, controlOptions);
    }

    private int decodeControlOptionsKey(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeBlock(server, traceId, authorization, decodeControlOptionsKey, controlOptionsKey);
    }

    private int decodeControlUsage(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeBlock(server, traceId, authorization, decodeControlUsage, controlUsage);
    }

    private int decodeControlObfuscation(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeBlock(server, traceId, authorization, decodeControlObfuscation, controlObfuscation);
    }

    private int decodeControlStop(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeBlock(server, traceId, authorization, decodeControlStop, controlStop);
    }

    private int decodeControlStopText(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeBlock(server, traceId, authorization, decodeControlStopText, controlStopText);
    }

    private int decodeControlTier(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeBlock(server, traceId, authorization, decodeControlTier, controlTier);
    }

    private int decodeControlMember(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        server.endControlMember(traceId, authorization);

        return server.position();
    }

    private int onControlStream(
        LlmOpenaiServer server,
        JsonEvent event,
        JsonParserEx parser)
    {
        server.streaming = event == JsonEvent.VALUE_TRUE;

        return onBlockValue(server, server.blockWriter.streamValue(event), decodeControlMember);
    }

    private int onControlOptions(
        LlmOpenaiServer server,
        JsonEvent event,
        JsonParserEx parser)
    {
        server.streamOptions = true;
        server.usageRequested = false;
        server.obfuscation = true;

        final int outcome = server.blockWriter.optionsValue(event);

        if (outcome == LlmOpenaiBlockWriter.MORE)
        {
            server.decoder = decodeControlOptionsKey;
        }

        return onBlockValue(server, outcome, decodeControlMember);
    }

    private int onControlOptionsKey(
        LlmOpenaiServer server,
        JsonEvent event,
        JsonParserEx parser)
    {
        int outcome = LlmOpenaiBlockWriter.MORE;

        if (event == JsonEvent.KEY_NAME)
        {
            switch (server.blockWriter.optionsAction(parser.getStringView()))
            {
            case LlmOpenaiBlockWriter.ACTION_USAGE:
                server.decoder = decodeControlUsage;
                break;
            case LlmOpenaiBlockWriter.ACTION_OBFUSCATION:
                server.decoder = decodeControlObfuscation;
                break;
            default:
                server.decodeBlockCopyNext = decodeControlOptionsKey;
                server.decoder = decodeBlockCopy;
                break;
            }
        }
        else if (event == JsonEvent.END_OBJECT)
        {
            server.blockWriter.closeOptions();
            server.decoder = decodeControlMember;
        }
        else
        {
            outcome = LlmOpenaiBlockWriter.REJECT;
        }

        return outcome;
    }

    private int onControlUsage(
        LlmOpenaiServer server,
        JsonEvent event,
        JsonParserEx parser)
    {
        server.usageRequested = event == JsonEvent.VALUE_TRUE;

        return onBlockValue(server, server.blockWriter.usageValue(event), decodeControlOptionsKey);
    }

    private int onControlObfuscation(
        LlmOpenaiServer server,
        JsonEvent event,
        JsonParserEx parser)
    {
        server.obfuscation = event != JsonEvent.VALUE_FALSE;

        return onBlockValue(server, server.blockWriter.obfuscationValue(event), decodeControlOptionsKey);
    }

    private int onControlStop(
        LlmOpenaiServer server,
        JsonEvent event,
        JsonParserEx parser)
    {
        return onControlComposite(server, event, server.blockWriter.stopValue(event, parser),
            event == JsonEvent.VALUE_STRING ? decodeControlStopText : decodeBlockCopy);
    }

    private int onControlStopText(
        LlmOpenaiServer server,
        JsonEvent event,
        JsonParserEx parser)
    {
        return onBlockValue(server, server.blockWriter.stopText(event, parser), decodeControlMember);
    }

    private int onControlTier(
        LlmOpenaiServer server,
        JsonEvent event,
        JsonParserEx parser)
    {
        return onControlComposite(server, event, server.blockWriter.tierValue(event, parser), decodeBlockCopy);
    }

    private int onControlComposite(
        LlmOpenaiServer server,
        JsonEvent event,
        int outcome,
        LlmOpenaiServerDecoder continuation)
    {
        if (outcome == LlmOpenaiBlockWriter.MORE)
        {
            server.decodeBlockCopyNext = decodeControlMember;
            server.decoder = continuation;
        }

        return onBlockValue(server, outcome, decodeControlMember);
    }

    private int onBlockValue(
        LlmOpenaiServer server,
        int outcome,
        LlmOpenaiServerDecoder next)
    {
        if (outcome == LlmOpenaiBlockWriter.VALUE)
        {
            server.decoder = next;
            outcome = LlmOpenaiBlockWriter.MORE;
        }

        return outcome;
    }

    private int decodeToolsStart(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        decode:
        if (parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            switch (event)
            {
            case START_ARRAY:
                server.decoder = decodeTools;
                break;
            case VALUE_NULL:
                server.decoder = decodeRoot;
                break;
            default:
                server.onDecodeParseError(traceId);
                break decode;
            }

        }

        return server.position();
    }

    private int decodeTools(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        decode:
        if (parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            switch (event)
            {
            case START_OBJECT:
                server.probe.begin(LlmSectionType.TOOL_DEFINITION);
                server.capture(LlmSectionType.TOOL_DEFINITION, -1, decodeTools);
                server.probing = true;
                server.decoder = decodeTool;
                break;
            case END_ARRAY:
                server.decoder = decodeRoot;
                break;
            default:
                server.onDecodeParseError(traceId);
                break decode;
            }

        }

        return server.position();
    }

    private int decodeParts(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        parser.mark();

        decode:
        if (parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            switch (event)
            {
            case START_OBJECT:
                lookaheadBlock(server, traceId, offset, limit);
                break;
            case END_ARRAY:
                server.decoder = decodeMessage;
                break;
            default:
                server.onDecodeParseError(traceId);
                break decode;
            }

        }

        return server.position();
    }

    private void lookaheadBlock(
        LlmOpenaiServer server,
        long traceId,
        int offset,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        lookahead:
        {
            if (!parser.hasNextEvent())
            {
                break lookahead;
            }

            if (parser.nextEvent() != JsonEvent.KEY_NAME)
            {
                server.onDecodeInvalidRequest(traceId, MESSAGE_PART_TYPE_ORDER);
                break lookahead;
            }

            if (!matches(parser.getStringView(), "type"))
            {
                server.onDecodeInvalidRequest(traceId, MESSAGE_PART_TYPE_ORDER);
                break lookahead;
            }

            if (!parser.hasNextEvent())
            {
                break lookahead;
            }

            if (parser.nextEvent() != JsonEvent.VALUE_STRING)
            {
                server.onDecodeParseError(traceId);
                break lookahead;
            }

            if (parser.deferredBytes())
            {
                break lookahead;
            }

            final String type = parser.getString();

            if (TYPE_TEXT.equals(type) || TYPE_REFUSAL.equals(type))
            {
                server.decoder = decodePart;
            }
            else
            {
                final LlmSectionType blockType = partBlockType(type);

                if (blockType != null)
                {
                    boolean pending = true;

                    server.probe.begin(blockType);

                    while (pending && parser.hasNextEvent())
                    {
                        switch (server.probe.onEvent(parser.nextEvent(), parser))
                        {
                        case PENDING:
                            break;
                        case REJECTED:
                            server.onDecodeInvalidRequest(traceId, MESSAGE_ATTRIBUTE_TOO_LARGE);
                            break lookahead;
                        default:
                            pending = false;
                            break;
                        }
                    }

                    if (pending && server.decodedWindowLimit == limit)
                    {
                        pending = false;
                    }

                    if (!pending)
                    {
                        server.probe.restart();
                        server.decoder = decodeBlockStart;
                    }
                }
                else
                {
                    server.skipDepth = 1;
                    server.skipThen = decodeParts;
                    server.decoder = decodeSkip;
                }
            }
        }

        if (server.decoder == decodeParts || server.decoder == decodeBlockStart)
        {
            parser.rewind();

            if (server.decoder == decodeParts && limit - offset >= decodeMax)
            {
                server.onDecodeInvalidRequest(traceId, MESSAGE_PART_TYPE_ORDER);
            }
        }
    }

    private int decodeBlockStart(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        decode:
        if (parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            if (event != JsonEvent.START_OBJECT)
            {
                server.onDecodeParseError(traceId);
                break decode;
            }

            final LlmSectionType blockType = server.probe.type();

            server.capture(blockType, server.message, decodeParts);
            server.probing = true;
            server.decoder = switch (blockType)
            {
            case USER_IMAGE -> decodeImageBlock;
            case USER_AUDIO -> decodeAudioBlock;
            default -> decodeDocumentBlock;
            };
        }

        return server.position();
    }

    private int decodePart(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        decode:
        if (parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            switch (event)
            {
            case KEY_NAME:
                final JsonStringView key = parser.getStringView();
                if (matches(key, TYPE_TEXT))
                {
                    server.text(textBlockType(server), textToolCallId(server), decodePart);
                    server.decoder = decodeText;
                }
                else if (matches(key, TYPE_REFUSAL))
                {
                    server.text(LlmSectionType.ASSISTANT_REFUSAL, null, decodePart);
                    server.decoder = decodeText;
                }
                else
                {
                    server.control(key, server.message, decodePart);
                }
                break;
            case END_OBJECT:
                server.decoder = decodeParts;
                break;
            default:
                server.onDecodeParseError(traceId);
                break decode;
            }

        }

        return server.position();
    }

    private int decodeImageBlock(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        while (server.decoder == decodeImageBlock && parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            final boolean deferred = event == JsonEvent.VALUE_STRING && parser.deferredBytes();

            server.probe.onEvent(event, parser);
            server.captureDepth = server.probe.depth();

            if (server.captureDepth == 0 && !deferred)
            {
                server.endCapture(traceId, authorization);
            }
        }

        return server.position();
    }

    private int decodeAudioBlock(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        while (server.decoder == decodeAudioBlock && parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            final boolean deferred = event == JsonEvent.VALUE_STRING && parser.deferredBytes();

            server.probe.onEvent(event, parser);
            server.captureDepth = server.probe.depth();

            if (server.captureDepth == 0 && !deferred)
            {
                server.endCapture(traceId, authorization);
            }
        }

        return server.position();
    }

    private int decodeDocumentBlock(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        while (server.decoder == decodeDocumentBlock && parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            final boolean deferred = event == JsonEvent.VALUE_STRING && parser.deferredBytes();

            server.probe.onEvent(event, parser);
            server.captureDepth = server.probe.depth();

            if (server.captureDepth == 0 && !deferred)
            {
                server.endCapture(traceId, authorization);
            }
        }

        return server.position();
    }

    private int decodeTool(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        while (server.decoder == decodeTool && parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            final boolean deferred = event == JsonEvent.VALUE_STRING && parser.deferredBytes();

            if (server.probe.onEvent(event, parser) == LlmAttributeProbe.Status.REJECTED)
            {
                server.onDecodeInvalidRequest(traceId, MESSAGE_ATTRIBUTE_TOO_LARGE);
            }
            else
            {
                server.captureDepth = server.probe.depth();

                if (server.captureDepth == 0 && !deferred)
                {
                    server.endCapture(traceId, authorization);
                }
            }
        }

        return server.position();
    }

    private int decodeText(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return server.textType == LlmSectionType.ASSISTANT_TEXT
            ? decodeTextScanned(server, traceId, authorization, buffer, progress, limit)
            : decodeTextPiece(server, traceId, authorization, decodeText);
    }

    private int decodeTextContinue(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeTextPiece(server, traceId, authorization, decodeTextContinue);
    }

    private int decodeTextHeld(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;
        final JsonStringView chars = parser.getStringView();
        final int length = chars.length();

        server.onDecodeUserText(traceId, authorization, chars);

        final int taken = server.textValueTaken;

        server.textValueTaken = 0;

        int resume = progress;

        if (taken == length)
        {
            server.decoder = decodeTextTail;
            resume = server.position();
        }
        else
        {
            parser.consumed(taken);
        }

        return resume;
    }

    private int decodeTextPiece(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        LlmOpenaiServerDecoder state)
    {
        final JsonParserEx parser = server.parser;
        final boolean first = state == decodeText;

        int eventFrom = server.position();
        boolean paused = false;

        while (!paused && server.decoder == state)
        {
            if (first)
            {
                parser.mark();
            }

            if (parser.hasNextEvent())
            {
                final JsonEvent event = parser.nextEvent();

                if (event == JsonEvent.VALUE_STRING)
                {
                    final boolean deferred = parser.deferredBytes();
                    final JsonStringView chars = parser.getStringView();
                    final int length = chars.length();

                    server.onDecodeUserText(traceId, authorization, chars);

                    paused = server.textValueTaken < length;

                    if (!paused && deferred)
                    {
                        parser.consumed(length);
                        server.textValueTaken = 0;
                        server.decoder = decodeTextContinue;
                    }
                    else if (!paused)
                    {
                        server.textValueTaken = 0;
                        server.decoder = decodeTextTail;
                    }
                    else if (deferred)
                    {
                        parser.consumed(server.textValueTaken);
                        server.textValueTaken = 0;
                        server.decoder = decodeTextContinue;
                    }
                    else if (first && !server.pinned(eventFrom))
                    {
                        parser.rewind();
                    }
                    else
                    {
                        assert server.pinned(eventFrom);

                        parser.consumed(server.textValueTaken);
                        server.textValueTaken = 0;
                        server.decoder = decodeTextHeld;
                    }
                }
                else if (event == JsonEvent.VALUE_NULL && first && !server.textOpen)
                {
                    server.decoder = server.textThen;
                }
                else
                {
                    server.onDecodeParseError(traceId);
                }

                if (!paused)
                {
                    eventFrom = server.position();
                }
            }
            else
            {
                break;
            }
        }

        return paused && server.decoder == decodeTextHeld ? eventFrom : server.position();
    }

    private int decodeTextScanned(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        int eventFrom = server.position();

        while (server.decoder == decodeText && parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            progress = decodeTextValue(server, traceId, authorization, buffer, progress, limit, event, eventFrom);

            if (progress < 0)
            {
                break;
            }

            eventFrom = server.position();
        }

        return server.position();
    }

    private int decodeTextValue(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int progress,
        int limit,
        JsonEvent event,
        int eventFrom)
    {
        final JsonParserEx parser = server.parser;

        boolean stalled = false;

        server.decoder = decodeText;

        if (event == JsonEvent.VALUE_STRING)
        {
            final boolean deferred = parser.deferredBytes();
            final JsonStringView chars = parser.getStringView();
            final int length = chars.length();
            final int take = server.onDecodeText(traceId, authorization, chars, !deferred, eventFrom);

            if (!deferred && take == length)
            {
                server.textOpen = false;
                server.decoder = server.textThen;
            }
            else if (take == length)
            {
                parser.consumed(take);
            }
            else
            {
                server.onDecodeParseError(traceId);
            }

            stalled = take < length;
        }
        else if (event == JsonEvent.VALUE_NULL && !server.textOpen)
        {
            server.decoder = server.textThen;
        }
        else
        {
            server.onDecodeParseError(traceId);
        }

        return stalled ? -1 : server.decoder == decodeIgnore ? limit : server.position();
    }

    private int decodeTextTail(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        server.onDecodeTextTail();

        return server.position();
    }

    private int decodeRootEnd(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        server.onDecodeStreamOptions();

        return server.position();
    }

    private int decodeMaxOutputTokensValue(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        if (parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            switch (event)
            {
            case VALUE_NUMBER:
                server.maxOutputTokens = parser.getInt();
                server.decoder = decodeRoot;
                break;
            case START_OBJECT:
            case START_ARRAY:
                server.skipThen = decodeRoot;
                server.skipDepth = 1;
                server.decoder = decodeSkip;
                break;
            case VALUE_STRING:
                if (parser.deferredBytes())
                {
                    parser.consumed(parser.getStringView().length());
                }
                else
                {
                    server.decoder = decodeRoot;
                }
                break;
            default:
                server.decoder = decodeRoot;
                break;
            }
        }

        return server.position();
    }

    private int decodeControlSeparator(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        server.onDecodeControlSeparator();

        return server.position();
    }

    private int decodeControlValue(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return decodeBlock(server, traceId, authorization, decodeControlValue, controlValue);
    }

    private int onControlValue(
        LlmOpenaiServer server,
        JsonEvent event,
        JsonParserEx parser)
    {
        final boolean deferred = event == JsonEvent.VALUE_STRING && parser.deferredBytes();
        final int length = deferred ? parser.getStringView().length() : 0;

        server.stageCapture();

        if (deferred)
        {
            server.blockWriter.fragmentTaken(length);
        }

        switch (event)
        {
        case START_OBJECT, START_ARRAY:
            server.captureDepth++;
            break;
        case END_OBJECT, END_ARRAY:
            server.captureDepth--;
            break;
        default:
            break;
        }

        if (server.captureDepth == 0 && !deferred)
        {
            server.endControlCapture();
        }

        return LlmOpenaiBlockWriter.MORE;
    }

    private int decodeSkip(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final JsonParserEx parser = server.parser;

        while (server.decoder == decodeSkip && parser.hasNextEvent())
        {
            final JsonEvent event = parser.nextEvent();
            switch (event)
            {
            case START_OBJECT:
            case START_ARRAY:
                server.skipDepth++;
                break;
            case END_OBJECT:
            case END_ARRAY:
                server.skipDepth--;
                break;
            default:
                break;
            }

            final boolean fragment = event == JsonEvent.VALUE_STRING && parser.deferredBytes();

            if (fragment)
            {
                parser.consumed(parser.getStringView().length());
            }
            else if (event != JsonEvent.KEY_NAME && server.skipDepth == 0)
            {
                server.decoder = server.skipThen;
            }

        }

        return server.position();
    }

    private static boolean textTyped(
        LlmOpenaiServer server)
    {
        return server.role != null && (!ROLE_TOOL.equals(server.role) || server.toolCallId != null);
    }

    private static String roleName(
        JsonStringView chars)
    {
        return matches(chars, ROLE_USER) ? ROLE_USER
            : matches(chars, ROLE_ASSISTANT) ? ROLE_ASSISTANT
            : matches(chars, ROLE_SYSTEM) ? ROLE_SYSTEM
            : matches(chars, ROLE_DEVELOPER) ? ROLE_DEVELOPER
            : matches(chars, ROLE_TOOL) ? ROLE_TOOL
            : null;
    }

    private static LlmSectionType roleSectionType(
        String role)
    {
        return switch (role)
        {
        case ROLE_SYSTEM, ROLE_DEVELOPER -> LlmSectionType.SYSTEM_INSTRUCTION;
        case ROLE_USER -> LlmSectionType.USER_TEXT;
        case ROLE_ASSISTANT -> LlmSectionType.ASSISTANT_TEXT;
        case ROLE_TOOL -> LlmSectionType.TOOL_RESULT;
        default -> null;
        };
    }

    private LlmSectionType textBlockType(
        LlmOpenaiServer server)
    {
        return server.roleType;
    }

    private String textToolCallId(
        LlmOpenaiServer server)
    {
        return ROLE_TOOL.equals(server.role) ? server.toolCallId : null;
    }

    private static LlmSectionType partBlockType(
        String type)
    {
        return switch (type)
        {
        case "image_url" -> LlmSectionType.USER_IMAGE;
        case "input_audio" -> LlmSectionType.USER_AUDIO;
        case "file" -> LlmSectionType.USER_DOCUMENT;
        default -> null;
        };
    }

    private static boolean isWhitespace(
        byte value)
    {
        return value == ' ' || value == '\t' || value == '\r' || value == '\n';
    }

    private static boolean matches(
        CharSequence chars,
        String value)
    {
        boolean matches = chars.length() == value.length();

        for (int i = 0; matches && i < value.length(); i++)
        {
            matches = chars.charAt(i) == value.charAt(i);
        }

        return matches;
    }

    private int decodeEnd(
        LlmOpenaiServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        int index = progress;

        while (index < limit && isWhitespace(buffer.getByte(index)))
        {
            index++;
        }

        if (index < limit)
        {
            server.onDecodeParseError(traceId);
        }

        return limit;
    }

    private int decodeIgnore(
        LlmOpenaiServer server,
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

    private final class LlmOpenaiServer implements LlmReasoningScanner.Visitor, LlmOutputSink
    {
        private final MessageConsumer network;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final LlmBindingConfig binding;
        private long exitId;
        private final long initialAuthorization;
        private final DirectBufferEx contentType;
        private final Runnable deauthorize;
        private JsonParserEx parser;

        private LlmOpenaiStream stream;
        private LlmOpenaiServerDecoder decoder;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;
        private long replyBudgetId;
        private BudgetDebit replyDebit;

        private int state;
        private boolean deauthorized;

        private int decodeSlot = NO_SLOT;
        private int decodeSlotOffset;

        private DirectBufferEx decodedInput;
        private int decodedWindowLimit;
        private boolean decodedLast;
        private boolean decodedWindowLast;

        private DirectBufferEx replyBody;
        private int replyBodySent;

        private long pendingReplyEndTraceId;
        private long pendingReplyEndAuthorization;

        private int message;
        private String role;
        private String toolCallId;

        private LlmOpenaiServerDecoder skipThen;
        private int skipDepth;

        private boolean streaming;
        private boolean streamOptions;
        private boolean usageRequested;
        private boolean obfuscation = true;
        private int maxOutputTokens = NO_MAX_OUTPUT_TOKENS;

        private LlmOpenaiServerDecoder textThen;
        private LlmSectionType textType;
        private String textToolCallId;
        private boolean textOpen;
        private int textPrefixTaken;
        private int textValueTaken;
        private int textUnitTaken;
        private int textTailTaken;
        private int optionsTaken;

        private LlmOpenaiServerDecoder captureThen;
        private boolean captureOpen;
        private int captureDepth;
        private int captureFrom;

        private LlmOpenaiAttributeProbe probe;
        private LlmSectionAttributes blockAttributes;
        private LlmSectionAttributes sentAttributes;
        private LlmSectionAttributes finAttributes;
        private boolean probing;

        private long decodeTraceId;
        private long decodeAuthorization;

        private LlmSectionType blockSection;
        private int blockMessage;
        private int blockFlags;
        private LlmOpenaiBlockWriter blockWriter;
        private LlmOpenaiBlockWriter writing;
        private LlmOpenaiServerDecoder blockThen;
        private LlmOpenaiServerDecoder decodeBlockDropNext;
        private LlmOpenaiServerDecoder decodeBlockCopyNext;
        private int blockSlot = NO_SLOT;
        private LlmSectionType roleType;
        private LlmReasoningScanner scanner;
        private LlmSectionType scanType;
        private int scanSections;
        private long scanTraceId;
        private long scanAuthorization;

        private LlmOpenaiServer(
            MessageConsumer network,
            long originId,
            long routedId,
            long initialId,
            LlmBindingConfig binding,
            long authorization,
            DirectBufferEx contentType,
            Runnable deauthorize)
        {
            this.network = network;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.binding = binding;
            this.initialAuthorization = authorization;
            this.contentType = contentType;
            this.deauthorize = deauthorize;
            this.parser = requestParsers.acquire();
            this.scanner = scanners.acquire();
            this.probe = probes.acquire();
            this.blockAttributes = sectionAttributes.acquire();
            this.sentAttributes = sectionAttributes.acquire();
            this.finAttributes = sectionAttributes.acquire();
            this.decoder = decodeLookahead;
        }

        private void onNetBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();

            initialSeq = begin.sequence();
            initialAck = begin.acknowledge();
            initialMax = decodeMax;
            state = StreamState.openingInitial(state);

            doNetWindow(traceId);
        }

        private void onNetData(
            DataFW data)
        {
            final long traceId = data.traceId();
            final long budgetId = data.budgetId();
            final int reserved = data.reserved();
            final OctetsFW payload = data.payload();

            initialSeq = data.sequence() + reserved;

            if (decodeSlot == NO_SLOT && decoder != decodeTextContinue)
            {
                decodeNet(traceId, initialAuthorization, budgetId, reserved, payload.buffer(), payload.offset(), payload.limit());
            }
            else
            {
                if (decodeSlot == NO_SLOT)
                {
                    decodeSlot = decodePool.acquire(initialId);
                }

                if (decodeSlot == NO_SLOT)
                {
                    cleanup(traceId);
                }
                else
                {
                    final MutableDirectBufferEx slot = decodePool.buffer(decodeSlot);
                    slot.putBytes(decodeSlotOffset, payload.buffer(), payload.offset(), payload.sizeof());
                    decodeSlotOffset += payload.sizeof();

                    decodeNet(traceId, initialAuthorization, budgetId);
                }
            }
        }

        private void onNetEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            initialSeq = end.sequence();
            state = StreamState.closingInitial(state);

            if (decodeSlot != NO_SLOT)
            {
                decodeNet(traceId, initialAuthorization, 0L);
            }
            else
            {
                flushNetEnd(traceId);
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
                final int limit = decodeSlotOffset;

                decodeNet(traceId, authorization, budgetId, limit, buffer, 0, limit);
            }
            else if (decoder == decodeBlockFlush)
            {
                decodeNet(traceId, authorization, budgetId, 0, EMPTY_BUFFER, 0, 0);
            }
            else if (writing != null && writing.pending() > 0)
            {
                resumeWriter();
                drainBlock();
                suspendWriter();
            }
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
            final boolean fromSlot = decodeSlot != NO_SLOT;

            int progress = offset;

            if (offset < limit || decoder == decodeBlockFlush)
            {
                captureFrom = offset;

                resumeWriter();

                int previous;
                LlmOpenaiServerDecoder previousDecoder;
                do
                {
                    previous = progress;
                    previousDecoder = decoder;
                    progress = decodeInput(traceId, authorization, budgetId, reserved, buffer, progress, limit);
                }
                while (progress != previous && progress < limit || decoder != previousDecoder);

                suspendWriter();
            }

            if (progress < limit)
            {
                final int length = limit - progress;

                if (decodeSlot == NO_SLOT)
                {
                    decodeSlot = decodePool.acquire(initialId);
                }

                if (decodeSlot == NO_SLOT)
                {
                    cleanup(traceId);
                }
                else
                {
                    final MutableDirectBufferEx slot = decodePool.buffer(decodeSlot);

                    if (!fromSlot || progress > 0)
                    {
                        slot.putBytes(0, buffer, progress, length);
                    }

                    decodeSlotOffset = length;
                }
            }
            else
            {
                cleanupDecodeSlot();
            }

            flushNetWindow(traceId);
            flushNetEnd(traceId);
        }

        private int decodeInput(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            int progress = offset;

            decodedInput = buffer;
            decodedLast = StreamState.initialClosing(state);

            if (decoder == decodeEnd || decoder == decodeIgnore || decoder == decodeBlockFlush)
            {
                decodedWindowLimit = limit;
                progress = decoder.decode(this, traceId, authorization, budgetId, reserved, buffer, offset, progress, limit);
            }
            else
            {
                final int window = stream == null ? limit - offset
                    : exact() ? limit - offset
                    : (int) Math.min(limit - offset, decodeRoom());

                if (window >= Math.min(MIN_WINDOW, limit - offset) || exact())
                {
                    final boolean held = decoder == decodeTextHeld;
                    final int windowLimit = held ? decodedWindowLimit : offset + window;
                    final boolean windowLast = decodedLast && windowLimit == limit;

                    decodedWindowLast = windowLast;
                    final LlmOpenaiServerDecoder previous = decoder;

                    decodedWindowLimit = windowLimit;
                    decodeTraceId = traceId;
                    decodeAuthorization = authorization;

                    if (!held)
                    {
                        parser.wrap(buffer, offset, windowLimit, windowLast);
                    }

                    try
                    {
                        progress = decoder.decode(this, traceId, authorization, budgetId, reserved,
                            buffer, offset, progress, limit);
                    }
                    catch (JsonException ex)
                    {
                        onDecodeParseError(traceId);
                    }

                    final boolean stalled = decoder == previous;

                    if (captureOpen)
                    {
                        if (stalled)
                        {
                            flushCapture(traceId, authorization, false);
                            progress = position();
                        }
                    }

                    if (stalled && windowLast && decoder != decodeEnd && decoder != decodeIgnore &&
                        !(exact() && available() == 0))
                    {
                        onDecodeParseError(traceId);
                    }
                }
            }

            return progress;
        }

        private void flushNetWindow(
            long traceId)
        {
            final long initialAckMax = initialSeq - decodeSlotOffset;

            if (initialAckMax > initialAck)
            {
                initialAck = initialAckMax;
                doNetWindow(traceId);
            }
        }

        private void flushNetEnd(
            long traceId)
        {
            if (StreamState.initialClosing(state) && !StreamState.initialClosed(state) &&
                decodeSlot == NO_SLOT && decoder != decodeIgnore && decoder != decodeBlockFlush)
            {
                state = StreamState.closeInitial(state);
                onDecodeEnd(traceId);
            }
        }

        private boolean pinned(
            int from)
        {
            return from == 0 && decodeSlot != NO_SLOT;
        }

        private boolean exact()
        {
            final boolean text = decoder == decodeText || decoder == decodeTextContinue || decoder == decodeTextHeld ||
                decoder == decodeTextTail;

            return text
                ? textType != LlmSectionType.ASSISTANT_TEXT
                : block() || structure() || decoder == decodeRootEnd;
        }

        private boolean block()
        {
            return decoder == decodeRootControl || decoder == decodeControlSeparator || decoder == decodeControlValue ||
                decoder == decodeControlStream || decoder == decodeControlOptions || decoder == decodeControlOptionsKey ||
                decoder == decodeControlUsage || decoder == decodeControlObfuscation || decoder == decodeControlStop ||
                decoder == decodeControlStopText || decoder == decodeControlTier || decoder == decodeControlMember ||
                decoder == decodeToolCallsStart || decoder == decodeToolCalls ||
                decoder == decodeBlockKey || decoder == decodeBlockFunction || decoder == decodeBlockFunctionKey ||
                decoder == decodeBlockDrop || decoder == decodeBlockCopy || decoder == decodeBlockUnescape ||
                decoder == decodeBlockUnescaped || decoder == decodeBlockFlush;
        }

        private boolean structure()
        {
            return decoder == decodeLookahead || decoder == decodeStart || decoder == decodeRootStart ||
                decoder == decodeRootControlEnd ||
                decoder == decodeRoot || decoder == decodeMessagesStart || decoder == decodeMessages ||
                decoder == decodeMessage || decoder == decodeRole || decoder == decodeToolCallId ||
                decoder == decodeContent || decoder == decodeSkip || decoder == decodeMaxOutputTokensValue ||
                decoder == decodeEnd || decoder == decodeIgnore;
        }

        private int decodeRoom()
        {
            return decoder == decodeTools || decoder == decodeTool ? available() : decodeTransformRoom();
        }

        private int decodeTransformRoom()
        {
            final int framing = REASONING_PREFIX.length + REASONING_SUFFIX.length;
            final boolean inside = decoder == decodeText && scanType != null;
            final boolean assistant = decoder == decodeText
                ? textType == LlmSectionType.ASSISTANT_TEXT
                : ROLE_ASSISTANT.equals(role);
            final int minBlock = scanner.minBlock();
            final int reserve = inside ? REASONING_SUFFIX.length : framing;
            final int sections = 1 + (framing + MIN_TEXT_INPUT - 1) / MIN_TEXT_INPUT;
            final int blocks = 1 + (2 * framing + minBlock - 1) / minBlock;
            final int textGrowth = assistant ? Math.max(sections, blocks) : sections;
            final int growth = decoder == decodeText ? textGrowth : Math.max(textGrowth, CONTROL_GROWTH);

            return Math.max(available() - reserve, 0) / growth;
        }

        private int credit()
        {
            final long credit = stream != null ? stream.initialAvailable() - stream.initialPad : 0L;

            return (int) Math.min(Math.max(credit, 0L), Integer.MAX_VALUE);
        }

        private int available()
        {
            final long credit = stream != null ? stream.initialAvailable() - stream.initialPad : 0L;

            return (int) Math.min(Math.max(credit - (writing != null ? writing.pending() : 0), 0L), extBuffer.capacity());
        }

        private int position()
        {
            return decodedWindowLimit - parser.remaining();
        }

        private void skip(
            LlmOpenaiServerDecoder then)
        {
            skipThen = then;
            skipDepth = 0;
        }

        private void text(
            LlmSectionType type,
            String toolCallId,
            LlmOpenaiServerDecoder then)
        {
            textType = type;
            textToolCallId = toolCallId;
            textThen = then;
            textOpen = false;
            textPrefixTaken = 0;
            textValueTaken = 0;
            textUnitTaken = 0;
            textTailTaken = 0;

            if (type != LlmSectionType.ASSISTANT_TEXT)
            {
                onDecodeBlock(type, message, toolCallId);
            }
        }

        private void capture(
            LlmSectionType type,
            int blockMessage,
            LlmOpenaiServerDecoder then)
        {
            final int from = position() - 1;

            onDecodeBlock(type, blockMessage, null);

            captureThen = then;
            captureOpen = true;
            captureDepth = 1;
            captureFrom = from;
        }

        private void onDecodeRootKey(
            JsonStringView key)
        {
            if (matches(key, "messages"))
            {
                decoder = decodeMessagesStart;
            }
            else if (matches(key, "tools"))
            {
                decoder = decodeToolsStart;
            }
            else if (matches(key, "max_completion_tokens") || matches(key, "max_tokens"))
            {
                decoder = decodeMaxOutputTokensValue;
            }
            else if (matches(key, "model"))
            {
                skip(decodeRoot);
                decoder = decodeSkip;
            }
            else
            {
                control(key, -1, isRootControl(key) ? decodeRootControl : decodeRoot);
            }
        }

        private void onDecodeControlSeparator()
        {
            final int start = LlmValueStart.of(decodedInput, captureFrom, decodedWindowLimit);

            if (start < decodedWindowLimit)
            {
                captureFrom = start;
                decoder = decodeControlValue;
            }
        }

        private void controlMore(
            JsonStringView key,
            LlmOpenaiServerDecoder then)
        {
            captureThen = then;

            if (convertedControl(key))
            {
                beginControlMember(key, ',');
            }
            else
            {
                onDecodeControlKey(key, true, ',');
                captureDepth = 0;
                captureFrom = position();
                decoder = decodeControlSeparator;
            }
        }

        private void closeControl(
            LlmOpenaiServerDecoder then)
        {
            writing.close(CONTROL_CLOSE);
            blockThen = then;
            decoder = decoder == decodeIgnore ? decoder : decodeBlockFlush;
        }

        private void control(
            JsonStringView key,
            int message,
            LlmOpenaiServerDecoder then)
        {
            onDecodeBlock(LlmSectionType.CONTROL, message, null);

            captureThen = then;

            if (convertedControl(key))
            {
                beginControlMember(key, '{');
            }
            else
            {
                onDecodeControlKey(key, true, '{');
                captureDepth = 0;
                captureFrom = position();
                decoder = decodeControlSeparator;
            }
        }

        private boolean convertedControl(
            JsonStringView key)
        {
            return matches(key, MEMBER_STREAM) || matches(key, MEMBER_STREAM_OPTIONS) ||
                matches(key, MEMBER_STOP) || matches(key, MEMBER_SERVICE_TIER);
        }

        private LlmOpenaiBlockWriter writer()
        {
            if (blockWriter == null)
            {
                blockWriter = blockWriters.acquire();
                blockWriter.bind(this);
            }

            return blockWriter;
        }

        private void beginControlMember(
            JsonStringView key,
            char separator)
        {
            writing = writer();
            writing.beginMember(blockBuffer(), 0, separator);

            if (matches(key, MEMBER_STREAM))
            {
                decoder = decodeControlStream;
            }
            else if (matches(key, MEMBER_STREAM_OPTIONS))
            {
                decoder = decodeControlOptions;
            }
            else if (matches(key, MEMBER_STOP))
            {
                decoder = decodeControlStop;
            }
            else
            {
                decoder = decodeControlTier;
            }
        }

        private void endControlMember(
            long traceId,
            long authorization)
        {
            if (captureThen != decodeRootControl)
            {
                closeControl(captureThen);
            }
            else if (decoder != decodeIgnore)
            {
                decoder = captureThen;
            }
        }

        private void stageCapture()
        {
            final int end = position();

            blockWriter.stageRaw(decodedInput, captureFrom, end - captureFrom);
            captureFrom = end;
        }

        private void endControlCapture()
        {
            if (captureThen != decodeRootControl)
            {
                closeControl(captureThen);
            }
            else if (decoder != decodeIgnore)
            {
                decoder = captureThen;
            }
        }

        private void endCapture(
            long traceId,
            long authorization)
        {
            flushCapture(traceId, authorization, captureThen != decodeRootControl);

            captureOpen = false;
            probing = false;
            decoder = decoder == decodeIgnore ? decoder : captureThen;
        }

        private void flushCapture(
            long traceId,
            long authorization,
            boolean fin)
        {
            final int end = position();

            if (end > captureFrom || fin)
            {
                onDecodeData(traceId, authorization, decodedInput, captureFrom, end - captureFrom, fin);
            }

            captureFrom = end;
        }

        private void onDecodeModel(
            long traceId,
            long authorization,
            String model)
        {
            final LlmRouteConfig route = binding.resolve(initialAuthorization, NAME, model);

            if (route != null)
            {
                exitId = route.id;
                decoder = decodeRoot;
                stream = new LlmOpenaiStream(this);
                stream.doAppBegin(traceId, authorization, modelBytes);

                decoder = decodeStart;
            }
            else
            {
                onDecodeModelNotFound(traceId, model);
            }
        }

        private int onDecodeText(
            long traceId,
            long authorization,
            JsonStringView chars,
            boolean fin,
            int eventFrom)
        {
            final boolean scanning = textType == LlmSectionType.ASSISTANT_TEXT;

            if (!textOpen)
            {
                scanner.begin();
                scanSections = 0;
                textOpen = true;
            }

            scanTraceId = traceId;
            scanAuthorization = authorization;

            final int length = chars.length();
            final int take = textAllowance(chars, fin);
            final boolean finished = scanning && fin && take == length;

            if (scanning && take > 0)
            {
                scan(chars, 0, take);
            }

            if (finished)
            {
                scanner.end(this);
                closeScan();

                if (scanSections == 0)
                {
                    openScan(textType);
                    closeScan();
                }
            }

            return take;
        }

        private void scan(
            JsonStringView chars,
            int from,
            int to)
        {
            if (textType == LlmSectionType.ASSISTANT_TEXT)
            {
                scanner.accept(chars, from, to, this);
            }
            else if (to > from)
            {
                text(chars, from, to);
            }
        }

        private void onDecodeUserText(
            long traceId,
            long authorization,
            JsonStringView chars)
        {
            textOpen = true;
            scanTraceId = traceId;
            scanAuthorization = authorization;

            final int length = chars.length();

            while (textValueTaken < length && available() > 0)
            {
                writeText(chars);
            }
        }

        private void writeText(
            JsonStringView chars)
        {
            final int length = chars.length();
            final int prefix = REASONING_PREFIX.length - textPrefixTaken;
            final int framing = Math.min(prefix, available());

            int room = available() - framing;
            int written = framing;

            extBuffer.putBytes(0, REASONING_PREFIX_BUFFER, textPrefixTaken, framing);
            textPrefixTaken += framing;

            if (framing == prefix)
            {
                while (textValueTaken < length && room > 0)
                {
                    if (textUnitTaken == 0 && plain(chars))
                    {
                        final int run = Math.min(room, length - textValueTaken);

                        body.transfer(chars, textValueTaken, textValueTaken + run,
                            pieceTarget.wrap(extBuffer.segment(), extBuffer.wrapAdjustment() + written));
                        textValueTaken += run;
                        written += run;
                        room -= run;
                        continue;
                    }

                    final int width = unitWidth(chars, textValueTaken);
                    final int encoded = body.length(chars, textValueTaken, textValueTaken + width);

                    if (textUnitTaken == 0 && encoded <= room)
                    {
                        body.transfer(chars, textValueTaken, textValueTaken + width,
                            pieceTarget.wrap(extBuffer.segment(), extBuffer.wrapAdjustment() + written));
                        textValueTaken += width;
                        written += encoded;
                        room -= encoded;
                    }
                    else
                    {
                        body.transfer(chars, textValueTaken, textValueTaken + width,
                            pieceTarget.wrap(unitBuffer.segment(), unitBuffer.wrapAdjustment()));

                        final int part = Math.min(encoded - textUnitTaken, room);

                        extBuffer.putBytes(written, unitBuffer, textUnitTaken, part);
                        textUnitTaken += part;
                        written += part;
                        room -= part;

                        if (textUnitTaken == encoded)
                        {
                            textValueTaken += width;
                            textUnitTaken = 0;
                        }
                    }
                }
            }

            if (written > 0)
            {
                onDecodeData(scanTraceId, scanAuthorization, extBuffer, 0, written, false);
            }
        }

        private boolean plain(
            JsonStringView chars)
        {
            return chars instanceof JsonStringView.Encoded encoded && encoded.plain();
        }

        private int unitWidth(
            JsonStringView chars,
            int index)
        {
            final boolean pair = Character.isHighSurrogate(chars.charAt(index)) && index + 1 < chars.length() &&
                Character.isLowSurrogate(chars.charAt(index + 1));

            return pair ? 2 : 1;
        }

        private void onDecodeTextTail()
        {
            final int prefix = REASONING_PREFIX.length - textPrefixTaken;
            final int length = prefix + REASONING_SUFFIX.length;
            final int take = Math.min(available(), length - textTailTaken);

            if (take > 0)
            {
                for (int index = textTailTaken; index < textTailTaken + take; index++)
                {
                    extBuffer.putByte(index - textTailTaken, index < prefix
                        ? REASONING_PREFIX[textPrefixTaken + index]
                        : REASONING_SUFFIX[index - prefix]);
                }

                final boolean last = textTailTaken + take == length;

                textTailTaken += take;
                onDecodeData(scanTraceId, scanAuthorization, extBuffer, 0, take, last);

                if (last)
                {
                    textOpen = false;
                    decoder = textThen;
                }
            }
        }

        private int textAllowance(
            JsonStringView chars,
            boolean fin)
        {
            final int length = chars.length();
            final boolean scanning = textType == LlmSectionType.ASSISTANT_TEXT;
            final int boundary = scanning ? REASONING_PREFIX.length + REASONING_SUFFIX.length : 0;
            final int closing = scanning ? scanner.capacity() : 0;

            final int credit = available();

            int cost = scanner.pending() + (scanType == null ? REASONING_PREFIX.length : 0);
            int take = 0;
            int index = 0;
            boolean fits = true;

            if (scanning)
            {
                final int tail = fin ? REASONING_SUFFIX.length + closing : 0;
                final int total = cost + body.length(chars, 0, length) +
                    delimiterStarts(chars) * boundary + tail;

                if (total <= credit)
                {
                    take = length;
                    index = length;
                }
            }

            while (fits && index < length)
            {
                final char c = chars.charAt(index);
                final boolean pair = Character.isHighSurrogate(c) && index + 1 < length &&
                    Character.isLowSurrogate(chars.charAt(index + 1));
                final int width = pair ? 2 : 1;
                final int next = cost + outputWidth(chars, index, width) + (c == '<' ? boundary : 0);
                final boolean last = index + width == length;

                fits = next + (last && fin ? REASONING_SUFFIX.length + closing : 0) <= credit;

                if (fits)
                {
                    cost = next;
                    index += width;
                    take = index;
                }
            }

            if (length == 0 && fin && cost + REASONING_SUFFIX.length + closing > credit)
            {
                take = -1;
            }

            return take;
        }

        private int outputWidth(
            JsonStringView chars,
            int index,
            int width)
        {
            return body.length(chars, index, index + width);
        }

        private int delimiterStarts(
            JsonStringView chars)
        {
            int starts = 0;

            for (int index = 0, length = chars.length(); index < length; index++)
            {
                if (chars.charAt(index) == '<')
                {
                    starts++;
                }
            }

            return starts;
        }

        @Override
        public void text(
            JsonStringView chars,
            int from,
            int to)
        {
            if (scanType != null && scanType != textType)
            {
                closeScan();
            }

            if (scanType == null)
            {
                openScan(textType);
            }

            final int encoded = encodePiece(chars, from, to);

            onDecodeData(scanTraceId, scanAuthorization, extBuffer, 0, encoded, false);
        }

        @Override
        public void reasoningBegin(
            String tag)
        {
            closeScan();
        }

        @Override
        public void reasoning(
            JsonStringView chars,
            int from,
            int to)
        {
            if (scanType != null && scanType != LlmSectionType.ASSISTANT_REASONING)
            {
                closeScan();
            }

            if (scanType == null)
            {
                openScan(LlmSectionType.ASSISTANT_REASONING);
                blockAttributes.reasoningTag(scanner.tag());
            }

            final int encoded = encodePiece(chars, from, to);

            onDecodeData(scanTraceId, scanAuthorization, extBuffer, 0, encoded, false);
        }

        @Override
        public void reasoningEnd()
        {
            closeScan();
        }

        private void openScan(
            LlmSectionType type)
        {
            onDecodeBlock(type, message, textToolCallId);
            scanType = type;
            scanSections++;
        }

        private void closeScan()
        {
            if (scanType != null)
            {
                final int length = encodePieceEnd();

                onDecodeData(scanTraceId, scanAuthorization, extBuffer, 0, length, true);
                scanType = null;
            }
        }

        private int encodePiece(
            JsonStringView chars,
            int from,
            int to)
        {
            final int prefix = Flags.hasInit(blockFlags) ? REASONING_PREFIX.length : 0;
            final int length = prefix + body.transfer(chars, from, to,
                pieceTarget.wrap(extBuffer.segment(), extBuffer.wrapAdjustment() + prefix));

            extBuffer.putBytes(0, REASONING_PREFIX_BUFFER, 0, prefix);

            return length;
        }

        private int encodePieceEnd()
        {
            final int prefix = Flags.hasInit(blockFlags) ? REASONING_PREFIX.length : 0;

            extBuffer.putBytes(0, REASONING_PREFIX_BUFFER, 0, prefix);
            extBuffer.putBytes(prefix, REASONING_SUFFIX_BUFFER, 0, REASONING_SUFFIX.length);

            return prefix + REASONING_SUFFIX.length;
        }

        private void beginToolCall()
        {
            beginBlock(LlmSectionType.TOOL_CALL, message, null);

            writing = writer();
            probe.begin(LlmSectionType.TOOL_CALL);
            probe.consuming(false);
            probing = true;
            writing.begin(blockBuffer(), 0);
        }

        private void endToolCall()
        {
            writing.finish();
            blockThen = decodeToolCalls;
            decoder = decodeBlockFlush;
        }

        private void flushBlock()
        {
            final int room = credit();
            final boolean framed = writing.pending() > 0 ? room > 0 : stream.initialAvailable() >= stream.initialPad;

            if (framed)
            {
                writing.flush(room, true);
            }

            if (framed && writing.drained())
            {
                writing = null;
                probe.consuming(true);
                probing = false;
                decoder = blockThen;
            }
        }

        private boolean drainBlock()
        {
            if (writing != null && writing.leftover() > 0)
            {
                writing.flush(credit(), false);
            }

            return writing == null || writing.leftover() == 0;
        }

        private boolean stageBlock()
        {
            final boolean fragmenting = parser.deferredBytes();

            if (fragmenting)
            {
                writing.flush(credit(), false);
            }
            else
            {
                parser.mark();
                writing.mark();
            }

            return !fragmenting || writing.pending() == 0;
        }

        private void rewrapBlock()
        {
            parser.wrap(decodedInput, position(), decodedWindowLimit, decodedWindowLast);
        }

        private int onBlockEvent(
            JsonEvent event,
            JsonParserEx parser,
            LlmBlockHandler handler)
        {
            final boolean fragment = event == JsonEvent.VALUE_STRING && parser.deferredBytes();
            final int length = fragment ? parser.getStringView().length() : 0;
            final int stagedBefore = writing.staged();

            int outcome;

            try
            {
                outcome = handler.handle(this, event, parser);

                if (fragment && outcome != LlmOpenaiBlockWriter.REJECT)
                {
                    final int taken = writing.fragmentTaken();

                    parser.consumed(taken);

                    if (taken == 0 && writing.staged() == stagedBefore)
                    {
                        outcome = restageBlock(stagedBefore, true);
                    }
                    else if (probing)
                    {
                        probe.onEvent(event, parser);
                    }
                }
                else if (probing && outcome != LlmOpenaiBlockWriter.REJECT)
                {
                    probe.onEvent(event, parser);
                }
            }
            catch (JsonException ex)
            {
                if (stagedBefore > 0)
                {
                    writing.rewind();

                    if (fragment)
                    {
                        parser.consumed(0);
                    }
                    else
                    {
                        parser.rewind();
                    }
                }

                outcome = restageBlock(stagedBefore, fragment);
            }

            return outcome;
        }

        private int restageBlock(
            int stagedBefore,
            boolean fragment)
        {
            int outcome = LlmOpenaiBlockWriter.REJECT;

            if (stagedBefore > 0)
            {
                writing.flush(credit(), false);

                if (writing.pending() == 0)
                {
                    outcome = LlmOpenaiBlockWriter.RETRY;

                    if (fragment)
                    {
                        rewrapBlock();
                    }
                }
                else
                {
                    outcome = LlmOpenaiBlockWriter.STALL;
                }
            }

            return outcome;
        }

        private MutableDirectBufferEx blockBuffer()
        {
            if (blockSlot == NO_SLOT)
            {
                blockSlot = blockPool.acquire(initialId);

                if (blockSlot == NO_SLOT)
                {
                    cleanup(decodeTraceId);
                }
            }

            return blockSlot != NO_SLOT ? blockPool.buffer(blockSlot) : NO_BUFFER;
        }

        private void resumeWriter()
        {
            if (writing != null)
            {
                writing.resume(blockBuffer(), 0);
            }
        }

        private void suspendWriter()
        {
            if (writing != null)
            {
                if (decoder != decodeIgnore)
                {
                    writing.flush(credit(), false);
                    writing.suspend(NO_BUFFER);
                }
                else
                {
                    writing = null;
                }
            }

            if (writing == null || writing.pending() == 0)
            {
                cleanupBlockSlot();
            }
        }

        private void cleanupBlockSlot()
        {
            if (blockSlot != NO_SLOT)
            {
                blockPool.release(blockSlot);
                blockSlot = NO_SLOT;
            }
        }

        private void onDecodeBlock(
            LlmSectionType type,
            int message,
            String toolCallId)
        {
            beginBlock(type, message, toolCallId);
        }

        private void beginBlock(
            LlmSectionType type,
            int message,
            String toolCallId)
        {
            blockSection = type;
            blockMessage = message;
            blockFlags = Flags.INIT;

            blockAttributes.clear();
            blockAttributes.toolCallId(toolCallId);
        }

        private void onDecodeData(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int length,
            boolean last)
        {
            if (decoder != decodeIgnore)
            {
                final boolean closing = blockSection == LlmSectionType.CONTROL && last;

                onDecodeSectionData(traceId, authorization, buffer, offset, length, last && !closing);

                if (closing)
                {
                    onDecodeSectionData(traceId, authorization, CONTROL_CLOSE, 0, CONTROL_CLOSE.capacity(), true);
                }
            }
        }

        private void onDecodeControlKey(
            JsonStringView key,
            boolean prefixed,
            char open)
        {
            controlKey.setLength(0);

            final String shared = prefixed ? LlmSharedMembers.openai(key) : null;

            if (shared != null)
            {
                controlKey.append(SHARED_PREFIX).append(shared);
            }
            else
            {
                if (prefixed)
                {
                    controlKey.append(LlmOpenaiMembers.scope(NAME, key)).append(':');
                }

                controlKey.append(key);
            }

            writing = writer();
            writing.memberKey(blockBuffer(), 0, open, controlKey);
        }

        private void onDecodeSectionData(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int length,
            boolean last)
        {
            final int flags = last ? Flags.fin(blockFlags) : blockFlags;

            final boolean init = Flags.hasInit(flags);
            final LlmSectionAttributes attributes;

            if (init)
            {
                if (probing)
                {
                    blockAttributes.copyFrom(probe.attributes());
                    sentAttributes.copyFrom(probe.attributes());
                }

                attributes = blockAttributes;
            }
            else if (probing && last)
            {
                finAttributes.difference(probe.attributes(), sentAttributes);
                attributes = finAttributes;
            }
            else
            {
                attributes = null;
            }

            stream.doAppData(traceId, authorization, flags, init ? blockSection : null, blockMessage, attributes,
                buffer, offset, length);

            blockFlags = Flags.NONE;
        }

        private void onDecodeRootEnd(
            long traceId)
        {
            optionsTaken = 0;
            decoder = streaming && !streamOptions ? decodeRootEnd : decodeEnd;
        }

        private void onDecodeStreamOptions()
        {
            final int length = STREAM_OPTIONS_SECTION.capacity();

            if (optionsTaken == 0)
            {
                onDecodeBlock(LlmSectionType.CONTROL, -1, null);
            }

            final int take = Math.min(available(), length - optionsTaken);

            if (take > 0)
            {
                final boolean last = optionsTaken + take == length;

                onDecodeSectionData(decodeTraceId, decodeAuthorization, STREAM_OPTIONS_SECTION, optionsTaken, take, last);
                optionsTaken += take;

                if (last)
                {
                    streamOptions = true;
                    usageRequested = false;
                    decoder = decodeEnd;
                }
            }
        }

        private void onDecodeEnd(
            long traceId)
        {
            if (decoder != decodeEnd)
            {
                onDecodeParseError(traceId);
            }
            else if (stream == null)
            {
                cleanup(traceId);
            }
            else
            {
                stream.doAppFlush(traceId, initialAuthorization, maxOutputTokens);

                if (StreamState.replyClosed(stream.state))
                {
                    stream.doAppEnd(traceId);
                }
                else
                {
                    stream.state = StreamState.closingInitial(stream.state);
                }
            }
        }

        private void onDecodeParseError(
            long traceId)
        {
            onDecodeInvalidRequest(traceId, MESSAGE_PARSE_ERROR);
        }

        private void onDecodeInvalidRequest(
            long traceId,
            String message)
        {
            onDecodeRejected(traceId, STATUS_BAD_REQUEST, null, message);
        }

        private void onDecodeModelNotFound(
            long traceId,
            String model)
        {
            onDecodeRejected(traceId, STATUS_NOT_FOUND, CODE_MODEL_NOT_FOUND, MESSAGE_MODEL_NOT_FOUND.formatted(model));
        }

        private void onDecodeRejected(
            long traceId,
            int status,
            String code,
            String message)
        {
            decoder = decodeIgnore;

            initialAck = initialSeq;
            doNetWindow(traceId);
            doNetError(traceId, initialAuthorization, status, null, null, code, message);
            if (stream != null)
            {
                stream.doAppAbort(traceId);
                stream.doAppReset(traceId);
            }
        }

        private void doNetError(
            long traceId,
            long authorization,
            LlmErrorFW error)
        {
            final int status = error.status() != -1 ? error.status() : STATUS_INTERNAL_SERVER_ERROR;

            doNetError(traceId, authorization, status, error.type().asString(), error.param().asString(),
                error.code().asString(), error.message().asString());
        }

        private void doNetError(
            long traceId,
            long authorization,
            int status,
            String message)
        {
            doNetError(traceId, authorization, status, null, null, null, message);
        }

        private void doNetError(
            long traceId,
            long authorization,
            int status,
            String type,
            String param,
            String code,
            String message)
        {
            final DirectBufferEx body = asBuffer(errorBody(status, type, param, code, message));

            cleanupDecodeSlot();

            doNetBegin(traceId, authorization, 0L, asBuffer(Integer.toString(status)), CONTENT_TYPE_JSON_BUFFER);
            replyBody = body;
            replyBodySent = 0;

            flushReplyBody(traceId);

            if (replyBody != null)
            {
                state = StreamState.closingReply(state);
                pendingReplyEndTraceId = traceId;
                pendingReplyEndAuthorization = authorization;
            }
            else
            {
                doNetEnd(traceId, authorization, EMPTY_OCTETS);
            }

            doNetReset(traceId);
        }

        private void cleanup(
            long traceId)
        {
            decoder = decodeIgnore;
            doNetReset(traceId);
            doNetAbort(traceId, initialAuthorization, EMPTY_OCTETS);
            if (stream != null)
            {
                stream.cleanup(traceId);
            }
            cleanupDecodeSlot();
            cleanupReplyBody();
            cleanupBlockSlot();
            if (!deauthorized)
            {
                deauthorized = true;
                deauthorize.run();
            }
        }

        private void cleanupDecodeSlot()
        {
            if (decodeSlot != NO_SLOT)
            {
                decodePool.release(decodeSlot);
                decodeSlot = NO_SLOT;
            }
            decodeSlotOffset = 0;
        }

        private void cleanupReplyBody()
        {
            replyBody = null;
            replyBodySent = 0;
        }

        private void onNetMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            if (parser != null)
            {
                onNetFrame(msgTypeId, buffer, index, length);
                releaseClosed();
            }
        }

        private void onNetFrame(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                onNetBegin(beginRO.wrap(buffer, index, index + length));
                break;
            case DataFW.TYPE_ID:
                onNetData(dataRO.wrap(buffer, index, index + length));
                break;
            case EndFW.TYPE_ID:
                onNetEnd(endRO.wrap(buffer, index, index + length));
                break;
            case AbortFW.TYPE_ID:
                onNetAbort(abortRO.wrap(buffer, index, index + length));
                break;
            case WindowFW.TYPE_ID:
                onNetWindow(windowRO.wrap(buffer, index, index + length));
                break;
            case ResetFW.TYPE_ID:
                onNetReset(resetRO.wrap(buffer, index, index + length));
                break;
            case ChallengeFW.TYPE_ID:
                onNetChallenge(challengeRO.wrap(buffer, index, index + length));
                break;
            default:
                break;
            }
        }

        @Override
        public void put(
            DirectBufferEx buffer,
            int offset,
            int length,
            boolean last)
        {
            onDecodeSectionData(decodeTraceId, decodeAuthorization, buffer, offset, length, last);
        }

        private void releaseClosed()
        {
            if (StreamState.initialClosed(state) && StreamState.replyClosed(state))
            {
                requestParsers.release(parser);
                scanners.release(scanner);
                probes.release(probe);
                sectionAttributes.release(blockAttributes);
                sectionAttributes.release(sentAttributes);
                sectionAttributes.release(finAttributes);

                if (blockWriter != null)
                {
                    blockWriters.release(blockWriter);
                }

                if (stream != null)
                {
                    stream.release();
                }

                parser = null;
                scanner = null;
                probe = null;
                blockAttributes = null;
                sentAttributes = null;
                finAttributes = null;
                blockWriter = null;
                writing = null;
                stream = null;
            }
        }

        private void onNetAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            initialSeq = abort.sequence();
            state = StreamState.closeInitial(state);

            cleanup(traceId);
        }

        private void onNetWindow(
            WindowFW window)
        {
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();

            replyAck = acknowledge;
            replyMax = maximum;
            replyPad = window.padding();
            replyBudgetId = window.budgetId();
            state = StreamState.openReply(state);

            if (replyBudgetId != 0L)
            {
                if (replyDebit == null)
                {
                    replyDebit = context.supplyDebit(replyId, replyBudgetId, this::onReplyCredit);
                }
                replyDebit.declare(traceId, replyPad, 0);
            }

            onReplyCredit(traceId);
        }

        private void onReplyCredit(
            long traceId)
        {
            flushReplyBody(traceId);

            if (stream != null)
            {
                stream.flushEncodeSlot(traceId);
                stream.decodeReply();
            }
        }

        private void onNetReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();

            state = StreamState.closeReply(state);

            cleanup(traceId);
        }

        private void onNetChallenge(
            ChallengeFW challenge)
        {
            final long traceId = challenge.traceId();
            final long authorization = challenge.authorization();
            final OctetsFW extension = challenge.extension();

            if (stream != null)
            {
                stream.doAppChallenge(traceId, authorization, extension);
            }
        }

        private void doNetData(
            long traceId,
            long authorization,
            int flags,
            long budgetId,
            int reserved,
            OctetsFW attributes,
            DirectBufferEx buffer,
            int offset,
            int length)
        {
            final DataFW.Builder dataBuilder = dataRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(replyId)
                .sequence(replySeq)
                .acknowledge(replyAck)
                .state(state)
                .maximum(replyMax)
                .traceId(traceId)
                .authorization(authorization)
                .flags(flags)
                .budgetId(replyBudgetId)
                .reserved(reserved)
                .payload(buffer, offset, length);

            if (attributes.sizeof() > 0)
            {
                final HttpDataExFW dataEx = httpDataExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(httpTypeId)
                    .headers(eventHeadersRO.wrap(attributes.buffer(), attributes.offset(), attributes.limit()))
                    .build();

                dataBuilder.extension(dataEx.buffer(), dataEx.offset(), dataEx.sizeof());
            }
            else
            {
                dataBuilder.extension(EMPTY_OCTETS);
            }

            final DataFW data = dataBuilder.build();

            network.accept(data.typeId(), data.buffer(), data.offset(), data.sizeof());
            replySeq += reserved;
        }

        private int claimReply(
            long traceId,
            int minimum,
            int maximum)
        {
            return replyDebit != null ? replyDebit.claim(traceId, minimum, maximum) : maximum;
        }

        private void flushReplyBody(
            long traceId)
        {
            if (replyBody != null)
            {
                boolean blocked = false;

                while (!blocked && replyBodySent < replyBody.capacity())
                {
                    final int remaining = replyBody.capacity() - replyBodySent;
                    final long available = replyMax - (replySeq - replyAck) - replyPad;
                    final int wanted = (int) Math.min(remaining, Math.max(available, 0L));
                    final int slice = wanted > 0 ? claimReply(traceId, 1, wanted) : 0;

                    blocked = slice <= 0;

                    if (!blocked)
                    {
                        final int flags = (replyBodySent == 0 ? Flags.INIT : Flags.NONE) |
                            (replyBodySent + slice == replyBody.capacity() ? Flags.FIN : Flags.NONE);

                        doNetData(traceId, initialAuthorization, flags, 0L, slice + replyPad, EMPTY_OCTETS, replyBody,
                            replyBodySent, slice);

                        replyBodySent += slice;
                    }
                }

                if (!blocked)
                {
                    cleanupReplyBody();
                }
            }

            completeReplyEnd();
        }

        private void completeReplyEnd()
        {
            if (StreamState.replyClosing(state) && !StreamState.replyClosed(state) && replyBody == null &&
                (stream == null || stream.writable()))
            {
                doNetEnd(pendingReplyEndTraceId, pendingReplyEndAuthorization, EMPTY_OCTETS);
            }
        }

        private void doNetBegin(
            long traceId,
            long authorization,
            long affinity,
            DirectBufferEx status,
            DirectBufferEx responseContentType)
        {
            beginStatus = status;
            beginContentType = responseContentType;

            final HttpBeginExFW.Builder httpBeginExBuilder = httpBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(beginStatusItem);

            if (responseContentType != null)
            {
                httpBeginExBuilder.headersItem(beginContentTypeItem);
            }

            final HttpBeginExFW httpBeginEx = httpBeginExBuilder.build();

            state = StreamState.openingReply(state);
            final BeginFW begin = beginRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(replyId)
                .sequence(replySeq)
                .acknowledge(replyAck)
                .state(state)
                .maximum(replyMax)
                .traceId(traceId)
                .authorization(authorization)
                .affinity(affinity)
                .extension(httpBeginEx.buffer(), httpBeginEx.offset(), httpBeginEx.sizeof())
                .build();

            network.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());
        }

        private void doNetEnd(
            long traceId,
            long authorization,
            OctetsFW extension)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                final EndFW end = endRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                    .originId(originId)
                    .routedId(routedId)
                    .streamId(replyId)
                    .sequence(replySeq)
                    .acknowledge(replyAck)
                    .state(state)
                    .maximum(replyMax)
                    .traceId(traceId)
                    .authorization(authorization)
                    .extension(extension)
                    .build();

                network.accept(end.typeId(), end.buffer(), end.offset(), end.sizeof());

                if (!deauthorized)
                {
                    deauthorized = true;
                    deauthorize.run();
                }
            }
        }

        private void doNetAbort(
            long traceId,
            long authorization,
            OctetsFW extension)
        {
            if (!StreamState.replyOpening(state) && !StreamState.replyClosed(state))
            {
                doNetBegin(traceId, authorization, 0L, asBuffer(Integer.toString(STATUS_INTERNAL_SERVER_ERROR)), null);
            }

            if (!StreamState.replyClosed(state))
            {
                state = StreamState.abortingReply(state);
                state = StreamState.closeReply(state);
                final AbortFW abort = abortRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                    .originId(originId)
                    .routedId(routedId)
                    .streamId(replyId)
                    .sequence(replySeq)
                    .acknowledge(replyAck)
                    .state(state)
                    .maximum(replyMax)
                    .traceId(traceId)
                    .authorization(authorization)
                    .extension(extension)
                    .build();

                network.accept(abort.typeId(), abort.buffer(), abort.offset(), abort.sizeof());

                if (!deauthorized)
                {
                    deauthorized = true;
                    deauthorize.run();
                }
            }
        }

        private void doNetWindow(
            long traceId)
        {
            final WindowFW window = windowRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(initialId)
                .sequence(initialSeq)
                .acknowledge(initialAck)
                .state(state)
                .maximum(initialMax)
                .traceId(traceId)
                .budgetId(0L)
                .padding(0)
                .capabilities(FRAMING_CAPABILITIES_MASK)
                .build();

            network.accept(window.typeId(), window.buffer(), window.offset(), window.sizeof());
        }

        private void doNetReset(
            long traceId)
        {
            if (!StreamState.initialClosing(state))
            {
                state = StreamState.closeInitial(state);
                final ResetFW reset = resetRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                    .originId(originId)
                    .routedId(routedId)
                    .streamId(initialId)
                    .sequence(initialSeq)
                    .acknowledge(initialAck)
                    .state(state)
                    .maximum(initialMax)
                    .traceId(traceId)
                    .build();

                network.accept(reset.typeId(), reset.buffer(), reset.offset(), reset.sizeof());
            }
        }

        private void doNetChallenge(
            long traceId,
            long authorization,
            OctetsFW extension)
        {
            final ChallengeFW challenge = challengeRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(initialId)
                .sequence(initialSeq)
                .acknowledge(initialAck)
                .state(state)
                .maximum(initialMax)
                .traceId(traceId)
                .authorization(authorization)
                .extension(extension)
                .build();

            network.accept(challenge.typeId(), challenge.buffer(), challenge.offset(), challenge.sizeof());
        }
    }

    private final class LlmOpenaiStream implements Supplier<MutableDirectBufferEx>
    {
        private final LlmOpenaiServer server;

        private MessageConsumer app;
        private long initialId;
        private long replyId;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private long initialBud;
        private int initialPad;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private int state;

        private LlmOpenaiReplyDecoder decoder;
        private LlmOpenaiReplyDecoder dataDecoder;
        private JsonParserEx replyParser;
        private byte[] replyTail;
        private int replyTailLength;
        private int replyFlags;
        private int replyReserved;
        private int replyFrameLength;
        private int replyPayloadFrom;
        private int replyWindowFrom;
        private int replySkipDepth;
        private int replyArgsDepth;
        private String judgedKey;
        private String replyMember;
        private LlmOpenaiReplyDecoder replyMemberState;
        private JsonGeneratorEx replyArgs;
        private JsonGeneratorEx argsGenerator;

        private int decodeSlot = NO_SLOT;
        private int decodeSlotOffset;
        private int decodeSlotFrom;
        private long stagedReserved;

        private boolean flushed;

        private LlmOpenaiStream(
            LlmOpenaiServer server)
        {
            this.server = server;
            this.generator = generators.acquire();
            this.hold = holds.acquire();
            this.hold.bind(this);
            this.responseId = texts.acquire();
            this.responseModel = texts.acquire();
            this.eventStart = NO_EVENT;
            this.eventPhase = EVENT_NONE;
            this.decoder = decodeReplyNext;
            this.dataDecoder = decodeReplyNext;
        }

        private long initialAvailable()
        {
            return initialMax - (initialSeq - initialAck);
        }

        private void onAppReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final long authorization = reset.authorization();
            final OctetsFW extension = reset.extension();
            final LlmResetExFW resetEx = extension.get(llmResetExReader);

            state = StreamState.closeInitial(state);

            if (resetEx != null && !StreamState.replyOpening(server.state))
            {
                server.doNetError(traceId, authorization, resetEx.error());
                doAppReset(traceId);
            }
            else
            {
                server.cleanup(traceId);
            }
        }

        private void onAppWindow(
            WindowFW window)
        {
            final long traceId = window.traceId();

            initialAck = window.acknowledge();
            initialMax = window.maximum();
            initialBud = window.budgetId();
            initialPad = window.padding();
            state = StreamState.openInitial(state);

            server.decodeNet(traceId, server.initialAuthorization, 0L);
        }

        private void doAppBegin(
            long traceId,
            long authorization,
            DirectBufferEx model)
        {
            this.initialId = supplyInitialId.applyAsLong(server.exitId);
            this.replyId = supplyReplyId.applyAsLong(initialId);

            final LlmBeginExFW.Builder builder = llmBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(llmTypeId)
                .dialect(DIALECT_BUFFER, 0, DIALECT_BUFFER.capacity());

            if (server.contentType != null)
            {
                builder.contentType(server.contentType, 0, server.contentType.capacity());
            }

            builder.model(model, 0, model.capacity());

            final LlmBeginExFW llmBeginEx = builder.build();

            state = StreamState.openingInitial(state);
            final BeginFW begin = beginRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(server.routedId)
                .routedId(server.exitId)
                .streamId(initialId)
                .sequence(initialSeq)
                .acknowledge(initialAck)
                .state(state)
                .maximum(initialMax)
                .traceId(traceId)
                .authorization(authorization)
                .affinity(0L)
                .extension(llmBeginEx.buffer(), llmBeginEx.offset(), llmBeginEx.sizeof())
                .build();

            app = streamFactory.newStream(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof(),
                this::onAppMessage);
            app.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());

        }

        private void onAppMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            if (generator != null)
            {
                onAppFrame(msgTypeId, buffer, index, length);
                server.releaseClosed();
            }
        }

        private void onAppFrame(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                onAppBegin(beginRO.wrap(buffer, index, index + length));
                break;
            case DataFW.TYPE_ID:
                onAppData(dataRO.wrap(buffer, index, index + length));
                break;
            case EndFW.TYPE_ID:
                onAppEnd(endRO.wrap(buffer, index, index + length));
                break;
            case AbortFW.TYPE_ID:
                onAppAbort(abortRO.wrap(buffer, index, index + length));
                break;
            case WindowFW.TYPE_ID:
                onAppWindow(windowRO.wrap(buffer, index, index + length));
                break;
            case ResetFW.TYPE_ID:
                onAppReset(resetRO.wrap(buffer, index, index + length));
                break;
            case ChallengeFW.TYPE_ID:
                onAppChallenge(challengeRO.wrap(buffer, index, index + length));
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
            final long affinity = begin.affinity();

            final OctetsFW extension = begin.extension();
            final LlmBeginExFW llmBeginEx = extension.get(llmBeginExReader);

            replySeq = sequence;
            replyAck = acknowledge;
            state = StreamState.openingReply(state);

            replyMax = replyPool.slotCapacity();

            responseId.set(llmBeginEx != null ? llmBeginEx.id().value() : null);
            responseModel.set(llmBeginEx != null ? llmBeginEx.model().value() : null);
            responseNative = llmBeginEx != null && LlmHeaderBytes.equalTo(llmBeginEx.dialect().value(), NAME);
            measureChunk();

            server.doNetBegin(traceId, authorization, affinity, STATUS_OK_BUFFER,
                server.streaming ? CONTENT_TYPE_EVENT_STREAM_BUFFER : CONTENT_TYPE_JSON_BUFFER);

            beginEncode(0L, traceId, authorization);
            doEncodeBegin();
            doEncodeFlush();

            doAppWindow(traceId);
        }

        private void onAppData(
            DataFW data)
        {
            replySeq = data.sequence() + data.reserved();
            stagedReserved += data.reserved();

            stageReply(data.traceId(), data.authorization(), data.budgetId(), data.reserved(), data.flags(),
                data.extension(), data.payload() != null ? data.payload() : EMPTY_OCTETS);
            decodeReply();
        }

        private void stageReply(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            int flags,
            OctetsFW extension,
            OctetsFW payload)
        {
            if (decodeSlot == NO_SLOT)
            {
                decodeSlot = replyPool.acquire(replyId);
            }

            final int required = REPLY_FRAME_OVERHEAD + extension.sizeof() + payload.sizeof();

            if (decodeSlot == NO_SLOT || decodeSlotOffset + required > replyPool.slotCapacity())
            {
                server.cleanup(traceId);
            }
            else
            {
                final MutableDirectBufferEx buffer = replyPool.buffer(decodeSlot);

                decodeSlotOffset = replyFrameRW.wrap(buffer, decodeSlotOffset, replyPool.slotCapacity())
                    .traceId(traceId)
                    .authorization(authorization)
                    .budgetId(budgetId)
                    .reserved(reserved)
                    .flags(flags)
                    .extension(extension.buffer(), extension.offset(), extension.sizeof())
                    .payload(payload.buffer(), payload.offset(), payload.sizeof())
                    .build()
                    .limit();
            }
        }

        private void decodeReply()
        {
            while ((decodeSlot != NO_SLOT && (decodeSlotFrom < decodeSlotOffset || decoder == decodeReplyResume) ||
                finishing()) && writable())
            {
                final MutableDirectBufferEx buffer = decodeSlot != NO_SLOT ? replyPool.buffer(decodeSlot) : null;
                final int from = decodeSlotFrom;
                final int heldBefore = hold.held();

                if (finishing())
                {
                    decodeFinish();
                }
                else if (decoder == decodeReplyResume)
                {
                    onAppResume(buffer);
                }
                else
                {
                    final LlmReplyFrameFW frame = replyFrameRO.wrap(buffer, decodeSlotFrom, decodeSlotOffset);

                    decodeSlotFrom = frame.limit();

                    if ((frame.flags() & REPLY_FLAG_END) != 0)
                    {
                        onReplyEnd(frame);
                    }
                    else if ((frame.flags() & REPLY_FLAG_ERROR) != 0)
                    {
                        onReplyError(frame);
                    }
                    else
                    {
                        onAppSection(buffer, frame);
                    }
                }

                if (decodeSlot != NO_SLOT)
                {
                    decodeSlotFrom = Math.min(Math.max(decodeSlotFrom, from + hold.held() - heldBefore), decodeSlotOffset);
                }

                if (decodeSlot != NO_SLOT && hold.held() > 0 && decoder != decodeReplyResume)
                {
                    final int base = hold.held();
                    final int unread = decodeSlotOffset - decodeSlotFrom;

                    buffer.putBytes(base, buffer, decodeSlotFrom, unread);
                    decodeSlotOffset = base + unread;
                    decodeSlotFrom = base;
                }
            }

            if (decodeSlot != NO_SLOT && decodeSlotFrom == decodeSlotOffset && hold.held() == 0 &&
                decoder != decodeReplyResume)
            {
                cleanupDecodeSlot();
            }
        }

        private void cleanupDecodeSlot()
        {
            if (decodeSlot != NO_SLOT)
            {
                replyPool.release(decodeSlot);
                decodeSlot = NO_SLOT;
            }

            decodeSlotOffset = 0;
            decodeSlotFrom = 0;
            stagedReserved = 0;
        }

        private void onAppSection(
            DirectBufferEx buffer,
            LlmReplyFrameFW frame)
        {
            final long traceId = frame.traceId();
            final long authorization = frame.authorization();
            final int flags = frame.flags();
            final long budgetId = frame.budgetId();
            final OctetsFW payload = frame.payload();

            replyFlags = flags;
            replyReserved = frame.reserved();
            replyFrameLength = frame.limit() - frame.offset();
            replyPayloadFrom = payload != null ? payload.offset() - frame.offset() : replyFrameLength;

            beginEncode(budgetId, traceId, authorization);

            if (Flags.hasInit(flags))
            {
                final LlmDataExFW llmDataEx = frame.extension().get(llmDataExReader);
                final LlmSectionDataExFW section = llmDataEx != null ? llmDataEx.section() : null;
                final LlmSectionType type = section != null ? section.type().get() : LlmSectionType.NONE;

                replyAttributes.readFrom(section);
                replyTailLength = 0;
                replyParser().reset();

                doEncodeSection(
                    type,
                    section != null ? section.message() : -1,
                    replyAttributes.toolCallId(),
                    replyAttributes.toolName(),
                    replyAttributes.reasoningTag());

                replyMember = MEMBER_TEXT;
                replyMemberState = decodeReplyTextValue;

                if (kind == KIND_CONTROL)
                {
                    replyMember = null;
                    replyArgs().reset();
                }

                if (kind == KIND_TOOL_CALL)
                {
                    replyMember = MEMBER_ARGUMENTS;
                    replyMemberState = decodeReplyArgs;
                    replyArgsDepth = 0;
                    argsGenerator().reset();
                }

                dataDecoder = switch (kind)
                {
                case KIND_TEXT, KIND_REFUSAL, KIND_REASONING, KIND_TOOL_CALL, KIND_CONTROL -> decodeReplyTextRoot;
                default -> decodeReplyTextDone;
                };
            }

            replyWindowFrom = replyPayloadFrom;

            if (replyTailLength > 0)
            {
                if (replyTailLength > replyPayloadFrom)
                {
                    rejectReply();
                }
                else
                {
                    final int gapFrom = frame.offset() + replyPayloadFrom - replyTailLength;

                    ((MutableDirectBufferEx) buffer).putBytes(gapFrom, replyTail, 0, replyTailLength);
                    replyWindowFrom -= replyTailLength;
                    replyTailLength = 0;
                }
            }

            decoder = dataDecoder;

            decodeFrame(buffer, frame.offset());
        }

        private void onAppResume(
            DirectBufferEx buffer)
        {
            beginEncode(encodeBudgetId, encodeTraceId, encodeAuthorization);

            decoder = dataDecoder;

            final int offset = decodeSlotFrom;

            decodeSlotFrom = offset + replyFrameLength;

            decodeFrame(buffer, offset);
        }

        private void decodeFrame(
            DirectBufferEx buffer,
            int offset)
        {
            LlmOpenaiReplyDecoder previous = null;

            while (previous != decoder && decoder != decodeReplyNext && decoder != decodeReplyResume)
            {
                previous = decoder;
                decoder.decode(this, buffer, offset, offset + replyFrameLength);
            }

            if (decoder == decodeReplyResume)
            {
                decodeSlotFrom = offset + replyWindowFrom;
                replyFrameLength -= replyWindowFrom;
                replyWindowFrom = 0;
                replyPayloadFrom = 0;

                doEncodeFlush();
            }
            else
            {
                decoder = decodeReplyNext;

                stagedReserved -= replyReserved;

                endReplyFrame();
            }
        }

        private void endReplyFrame()
        {
            if (Flags.hasFin(replyFlags))
            {
                doEncodeEnd();
            }

            doEncodeFlush();
        }

        private JsonParserEx replyParser()
        {
            if (replyParser == null)
            {
                replyParser = replyParsers.acquire();
            }

            return replyParser;
        }

        private JsonParserEx wrapReply(
            DirectBufferEx buffer,
            int offset)
        {
            replyParser().wrap(buffer, offset + replyWindowFrom, offset + replyFrameLength, Flags.hasFin(replyFlags));

            return replyParser;
        }

        private int positionReply(
            DirectBufferEx buffer,
            int offset,
            LlmOpenaiReplyDecoder state)
        {
            final int windowLimit = offset + replyFrameLength;

            if (decoder == state)
            {
                final int tailLength = Flags.hasFin(replyFlags) ? 0 : replyParser.remaining();

                if (tailLength > REPLY_TAIL_MAX || tailLength > replyPayloadFrom)
                {
                    rejectReply();
                }
                else
                {
                    if (tailLength > 0)
                    {
                        if (replyTail == null)
                        {
                            replyTail = new byte[REPLY_TAIL_MAX];
                        }

                        buffer.getBytes(windowLimit - tailLength, replyTail, 0, tailLength);
                    }

                    replyTailLength = tailLength;
                    dataDecoder = state;
                    decoder = decodeReplyNext;
                }
            }
            else if (decoder != decodeReplyNext && decoder != decodeReplyResume)
            {
                replyWindowFrom = windowLimit - replyParser.remaining() - offset;
            }

            return offset;
        }

        private int pauseReply(
            DirectBufferEx buffer,
            int offset)
        {
            replyWindowFrom = replyFrameLength - replyParser.remaining();
            dataDecoder = decoder;
            decoder = decodeReplyResume;

            return offset;
        }

        private JsonGeneratorEx replyArgs()
        {
            if (replyArgs == null)
            {
                replyArgs = generators.acquire();
            }

            return replyArgs;
        }

        private int pullArgs(
            JsonParserEx parser,
            boolean resumed)
        {
            int outcome = ARGS_IDLE;

            boolean more = true;
            boolean stop = false;
            boolean opened = false;
            boolean complete = false;
            boolean holding = false;
            boolean pending = resumed;
            int consumed = 0;
            int base = 0;
            MutableDirectBufferEx buffer = null;
            int limit = 0;

            while (more && !stop)
            {
                more = pending || parser.hasNextEvent();

                if (more && !opened && !roomArgs())
                {
                    outcome = ARGS_WAIT;
                    stop = true;
                }
                else if (more)
                {
                    final JsonEvent event = pending ? JsonEvent.VALUE_STRING : parser.nextEvent();

                    pending = false;

                    if (replyArgsDepth == 0 && event != JsonEvent.START_OBJECT)
                    {
                        replySkipDepth = event == JsonEvent.START_ARRAY ? 1 : 0;
                        decoder = event == JsonEvent.START_ARRAY ? decodeReplyTextSkip : decodeReplyTextKey;
                        outcome = ARGS_FULL;
                        stop = true;
                    }
                    else
                    {
                        if (!opened)
                        {
                            opened = true;
                            buffer = encodeBuffer();
                            limit = encodeLimit();

                            if (server.streaming)
                            {
                                chunkStart();
                                writeArgsOpen(generator, toolCalls - 1);
                            }

                            base = encodeLength();
                            argsGenerator().wrap(buffer, encodeBase + base, server.streaming ? limit - chunkTail : limit);
                        }

                        final JsonGeneratorEx args = argsGenerator();
                        final int taken = copyEvent(args, event, parser);

                        if (event == JsonEvent.END_OBJECT || event == JsonEvent.END_ARRAY)
                        {
                            complete = replyArgsDepth == 0;
                            stop = complete;
                        }

                        if (taken != NO_TAKEN)
                        {
                            consumed = taken;
                            holding = !parser.deferredBytes();
                            stop = true;
                        }

                        stop |= args.remaining() < ARGS_HEADROOM;
                    }
                }
            }

            if (opened)
            {
                if (consumed > 0)
                {
                    parser.consumed(consumed);
                }

                final boolean full = !complete && more;

                endArgs(base, buffer, limit);

                if (full && !server.streaming)
                {
                    doEncodeFlush();
                    beginEncode();
                }

                outcome = complete ? ARGS_DONE : holding ? ARGS_HELD : more ? ARGS_FULL : ARGS_IDLE;
            }

            return outcome;
        }

        private boolean roomArgs()
        {
            final int need = ARGS_HEADROOM + (server.streaming ? chunkHead + controlSize() + chunkTail : 0);

            if (generator.remaining() < need && encodeLength() > 0)
            {
                doEncodeFlush();
                beginEncode();
            }

            final boolean fits = writable() && generator.remaining() >= need;

            if (!fits && writable())
            {
                server.cleanup(encodeTraceId);
            }

            return fits;
        }

        private void endArgs(
            int base,
            MutableDirectBufferEx buffer,
            int limit)
        {
            encodeShift = base + argsGenerator().length();
            generator.wrap(buffer, encodeBase + encodeShift, limit);

            if (server.streaming)
            {
                writeArgsClose(generator);
                chunkEnd();
                flushEncodeSlot(encodeTraceId);
                beginEncode();
            }
        }

        private JsonGeneratorEx argsGenerator()
        {
            if (argsGenerator == null)
            {
                argsGenerator = escapedGenerators.acquire();
            }

            return argsGenerator;
        }

        private int copyEvent(
            JsonGeneratorEx target,
            JsonEvent event,
            JsonParserEx parser)
        {
            int taken = NO_TAKEN;

            switch (event)
            {
            case START_OBJECT:
                target.writeStartObject();
                replyArgsDepth++;
                break;
            case START_ARRAY:
                target.writeStartArray();
                replyArgsDepth++;
                break;
            case END_OBJECT, END_ARRAY:
                target.writeEnd();
                replyArgsDepth--;
                break;
            case VALUE_TRUE:
                target.write(true);
                break;
            case VALUE_FALSE:
                target.write(false);
                break;
            case VALUE_NULL:
                target.writeNull();
                break;
            default:
                final boolean deferred = parser.deferredBytes();
                final JsonStringView chars = parser.getStringView();
                final Completion completion = deferred ? Completion.INCOMPLETE : Completion.COMPLETE;
                final int before = target.consumed();

                if (event == JsonEvent.KEY_NAME)
                {
                    target.writeKey(chars, completion);
                }
                else if (event == JsonEvent.VALUE_NUMBER)
                {
                    target.writeNumber(chars, completion);
                }
                else
                {
                    target.write(chars, completion);
                }

                final int consumed = target.consumed() - before;

                if (consumed < chars.length() || deferred)
                {
                    taken = consumed;
                }
                break;
            }

            return taken;
        }

        private int pullControl(
            JsonParserEx parser,
            boolean resumed)
        {
            final JsonGeneratorEx value = replyArgs();
            final int room = controlMode == CONTROL_INLINE ? Math.min(extBuffer.capacity(), generator.remaining())
                : extBuffer.capacity();

            value.wrap(extBuffer, 0, room);

            int outcome = ARGS_IDLE;
            int consumed = 0;
            boolean more = true;
            boolean stop = false;
            boolean complete = false;
            boolean holding = false;
            boolean pending = resumed;
            boolean pulled = false;

            while (more && !stop && value.remaining() >= ARGS_HEADROOM)
            {
                more = pending || parser.hasNextEvent();

                if (more)
                {
                    final JsonEvent event = pending ? JsonEvent.VALUE_STRING : parser.nextEvent();

                    pending = false;
                    pulled = true;

                    final int taken = copyEvent(value, event, parser);
                    final boolean scalar = event != JsonEvent.START_OBJECT && event != JsonEvent.START_ARRAY &&
                        event != JsonEvent.KEY_NAME;

                    if (taken != NO_TAKEN)
                    {
                        consumed = taken;
                        holding = !parser.deferredBytes();
                        stop = true;
                    }
                    else if (replyArgsDepth == 0 && scalar)
                    {
                        complete = true;
                        stop = true;
                    }
                }
            }

            if (pulled)
            {
                if (consumed > 0)
                {
                    parser.consumed(consumed);
                }

                flushReplyControl(value);

                outcome = complete ? ARGS_DONE : holding ? ARGS_HELD : more ? ARGS_FULL : ARGS_IDLE;
            }
            else if (more && !stop)
            {
                outcome = ARGS_WAIT;
            }

            return outcome;
        }

        private LlmOpenaiReplyDecoder controlMember(
            CharSequence key)
        {
            LlmOpenaiReplyDecoder state = decodeReplyTextSkip;
            final int action = memberKeys.select(key);

            if (action == LlmMemberKeys.COPY)
            {
                onEncodeControlBegin(memoizeControlName(memberKeys.target()));
                replyArgs().reset();
                replyArgsDepth = 0;
                state = decodeReplyControlValue;
            }
            else if (action == LlmMemberKeys.JUDGE)
            {
                judgedKey = key.toString();
                state = decodeReplyControlJudge;
            }

            return state;
        }

        private void judgeMember(
            JsonParserEx parser)
        {
            final JsonEvent event = parser.nextEvent();
            final boolean scalar = event != JsonEvent.START_OBJECT && event != JsonEvent.START_ARRAY;
            final CharSequence text = event == JsonEvent.VALUE_NUMBER || event == JsonEvent.VALUE_STRING
                ? parser.getStringView()
                : "";
            final int verdict = LlmLegality.advance(judgedKey, LlmLegality.UNDECIDED, 0, event, text);

            if (LlmLegality.harmless(verdict))
            {
                replySkipDepth = scalar ? 0 : 1;
                decoder = scalar ? decodeReplyTextKey : decodeReplyTextSkip;
            }
            else
            {
                rejectReply();
            }
        }

        private boolean pausedControl()
        {
            boolean paused = false;

            if (controlMode == CONTROL_INLINE)
            {
                doEncodeFlush();
                beginEncode();

                paused = !writable();
            }

            return paused;
        }

        private boolean generatorTight()
        {
            return controlMode == CONTROL_INLINE && generator.remaining() < ARGS_HEADROOM;
        }

        private void flushReplyControl(
            JsonGeneratorEx value)
        {
            final int length = value.length();

            if (length > 0)
            {
                if (controlMode == CONTROL_HELD)
                {
                    onEncodeControlHeld(extBuffer, 0, length);
                }
                else if (controlMode == CONTROL_INLINE)
                {
                    generator.writeSegment(extBuffer, 0, length, Completion.INCOMPLETE);
                }
            }

            if (hold.failed() || !holdFits())
            {
                rejectReply();
            }
        }

        private void rejectReply()
        {
            replyTailLength = 0;
            decoder = decodeReplyNext;
            server.cleanup(encodeTraceId);
        }

        private void ackReply(
            long traceId)
        {
            final long replyAckMax = replySeq - hold.held() - stagedReserved;

            if (replyAckMax > replyAck)
            {
                replyAck = replyAckMax;
                doAppWindow(traceId);
            }
        }

        private void onAppEnd(
            EndFW end)
        {
            replySeq = end.sequence();
            state = StreamState.closeReply(state);

            stageReply(end.traceId(), end.authorization(), 0L, 0, REPLY_FLAG_END, end.extension(), EMPTY_OCTETS);

            if (StreamState.initialClosing(state) && !StreamState.initialClosed(state))
            {
                server.onDecodeEnd(end.traceId());
            }

            decodeReply();
        }

        private void onReplyEnd(
            LlmReplyFrameFW frame)
        {
            final long traceId = frame.traceId();
            final long authorization = frame.authorization();
            final OctetsFW extension = frame.extension();

            final LlmEndExFW llmEndEx = extension.get(llmEndExReader);
            final LlmUsageFW usage = llmEndEx != null ? llmEndEx.usage() : null;

            beginEncode(0L, traceId, authorization);

            closeEncodedReasoning();
            doEncodeEnd();

            finishReasonName = finishReason(llmEndEx != null ? llmEndEx.finishReason().value() : null);
            finishInputTokens = usage != null ? usage.inputTokens() : -1;
            finishCacheReadTokens = usage != null ? usage.cacheReadTokens() : -1;
            finishOutputTokens = usage != null ? usage.outputTokens() : -1;
            finishReasoningTokens = usage != null ? usage.reasoningTokens() : -1;
            finishTotalTokens = usage != null ? usage.totalTokens() : -1;

            decoder = server.streaming ? decodeReplyFinishChunk : decodeReplyFinishBody;

            decodeFinish();
        }

        private boolean finishing()
        {
            return decoder == decodeReplyFinishChunk || decoder == decodeReplyFinishUsage ||
                decoder == decodeReplyFinishDone || decoder == decodeReplyFinishBody ||
                decoder == decodeReplyFinishEnd;
        }

        private void decodeFinish()
        {
            LlmOpenaiReplyDecoder previous = null;

            while (previous != decoder && finishing())
            {
                previous = decoder;
                decoder.decode(this, EMPTY_BUFFER, 0, 0);
            }

            if (decoder == decodeReplyFinishEnd)
            {
                decoder = decodeReplyNext;

                cleanupHeld();

                doEncodeFlush();

                if (!writable())
                {
                    server.state = StreamState.closingReply(server.state);
                    server.pendingReplyEndTraceId = encodeTraceId;
                    server.pendingReplyEndAuthorization = encodeAuthorization;
                }
                else
                {
                    server.doNetEnd(encodeTraceId, encodeAuthorization, EMPTY_OCTETS);
                }
            }
        }

        private boolean roomFinish(
            int need)
        {
            if (encodeLength() > 0)
            {
                doEncodeFlush();
            }
            else
            {
                flushEncodeSlot(encodeTraceId);
            }

            final boolean empty = writable();

            if (empty)
            {
                beginEncode();
            }

            final boolean fits = empty && generator.remaining() >= need;

            if (empty && !fits)
            {
                server.cleanup(encodeTraceId);
            }

            return fits;
        }

        private int finishNeed()
        {
            return finishFraming + RESPONSE_ESCAPE_EXPANSION * finishReasonName.length() + controlSize() +
                hold.writeSize(KIND_MESSAGE, ALL_MEMBERS);
        }

        private boolean holdFits()
        {
            return finishFraming + controlSize() + hold.writeSize(KIND_MESSAGE, ALL_MEMBERS) + usageMax <=
                replyEncodePool.slotCapacity() - ENTRY_HEADER;
        }

        private void finishChunk()
        {
            if (roomFinish(finishNeed()))
            {
                chunkStart();
                generator.writeStartObject()
                    .writeKey("index").writeNumber(ZERO)
                    .writeStartObject("delta");
                hold.write(generator, KIND_MESSAGE, NOT_LOGPROBS);
                generator.writeEnd();
                hold.write(generator, KIND_MESSAGE, LOGPROBS);
                generator.write("finish_reason", finishReasonName)
                    .writeEnd();

                chunkEnd();

                decoder = decodeReplyFinishUsage;
            }
        }

        private void finishUsage()
        {
            final boolean computed = server.usageRequested && !usageVerbatim &&
                (finishInputTokens != NONE || finishOutputTokens != NONE || finishTotalTokens != NONE);

            if (usageHeld())
            {
                final int index = hold.indexOf(MEMBER_USAGE);

                if (roomFinish(finishFraming + controlSize() + hold.length(index) + MEMBER_USAGE.length() + usageMax))
                {
                    doEncodeUsageChunk();

                    decoder = decodeReplyFinishDone;
                }
            }
            else if (computed)
            {
                if (roomFinish(finishFraming + controlSize() + usageMax))
                {
                    chunkStart();
                    generator.writeEnd();
                    putUsage(generator, finishInputTokens, finishCacheReadTokens, finishOutputTokens, finishReasoningTokens,
                        finishTotalTokens);
                    generator.writeEnd();
                    eventEnd(encodeLength());

                    decoder = decodeReplyFinishDone;
                }
            }
            else
            {
                decoder = decodeReplyFinishDone;
            }
        }

        private void finishDone()
        {
            if (roomFinish(DONE_BUFFER.capacity() + RESPONSE_ESCAPE_EXPANSION))
            {
                eventBegin(encodeLength());
                generator.writeRaw(DONE_BUFFER, 0, DONE_BUFFER.capacity());
                eventEnd(encodeLength());

                decoder = decodeReplyFinishEnd;
            }
        }

        private void finishBody()
        {
            final int need = finishBodyFraming + RESPONSE_ESCAPE_EXPANSION * finishReasonName.length() + controlSize() +
                usageMax;

            if (roomFinish(need))
            {
                if (envelope == ENVELOPE_PRELUDE)
                {
                    openChoices();
                }

                if (envelope == ENVELOPE_CHOICE || envelope == ENVELOPE_CLOSED)
                {
                    closeChoice(finishReasonName);
                }

                writeControls();

                if (!usageVerbatim)
                {
                    putUsage(generator, finishInputTokens, finishCacheReadTokens, finishOutputTokens, finishReasoningTokens,
                        finishTotalTokens);
                }

                generator.writeEnd();

                decoder = decodeReplyFinishEnd;
            }
        }

        private void onAppAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();
            final OctetsFW extension = abort.extension();

            replySeq = abort.sequence();
            state = StreamState.closeReply(state);

            final LlmAbortExFW llmAbortEx = server.streaming ? extension.get(llmAbortExReader) : null;
            final LlmErrorFW error = llmAbortEx != null ? llmAbortEx.error() : null;

            if (error != null && (error.type().asString() != null || error.message().asString() != null))
            {
                stageReply(traceId, authorization, 0L, 0, REPLY_FLAG_ERROR, extension, EMPTY_OCTETS);

                if (StreamState.initialClosing(state) && !StreamState.initialClosed(state))
                {
                    server.onDecodeEnd(traceId);
                }

                decodeReply();
            }
            else
            {
                cleanupDecodeSlot();
                cleanupEncodeSlot();
                cleanupHeld();

                server.doNetAbort(traceId, authorization, extension);

                if (StreamState.initialClosing(state) && !StreamState.initialClosed(state))
                {
                    server.onDecodeEnd(traceId);
                }
            }
        }

        private void onReplyError(
            LlmReplyFrameFW frame)
        {
            final long traceId = frame.traceId();
            final long authorization = frame.authorization();
            final LlmAbortExFW llmAbortEx = frame.extension().get(llmAbortExReader);
            final LlmErrorFW error = llmAbortEx.error();

            cleanupHeld();

            beginEncode(0L, traceId, authorization);
            doEncodeError(error.type().asString(), error.param().asString(), error.code().asString(),
                error.message().asString());
            doEncodeFlush();

            if (!writable())
            {
                server.state = StreamState.closingReply(server.state);
                server.pendingReplyEndTraceId = traceId;
                server.pendingReplyEndAuthorization = authorization;
            }
            else
            {
                server.doNetEnd(traceId, authorization, EMPTY_OCTETS);
            }
        }

        private void onAppChallenge(
            ChallengeFW challenge)
        {
            final long traceId = challenge.traceId();
            final long authorization = challenge.authorization();
            final OctetsFW extension = challenge.extension();
            final LlmChallengeExFW llmChallengeEx = extension.get(llmChallengeExReader);

            if (llmChallengeEx == null || llmChallengeEx.typeId() != llmTypeId)
            {
                server.doNetChallenge(traceId, authorization, extension);
            }
        }

        private void doAppFlush(
            long traceId,
            long authorization,
            int maxOutputTokens)
        {
            if (!flushed && !StreamState.initialClosed(state))
            {
                flushed = true;

                final FlushFW.Builder builder = flushRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                    .originId(server.routedId)
                    .routedId(server.exitId)
                    .streamId(initialId)
                    .sequence(initialSeq)
                    .acknowledge(initialAck)
                    .state(state)
                    .maximum(initialMax)
                    .traceId(traceId)
                    .authorization(authorization)
                    .budgetId(0L)
                    .reserved(0);

                if (maxOutputTokens != NO_MAX_OUTPUT_TOKENS)
                {
                    final LlmFlushExFW llmFlushEx = llmFlushExRW.wrap(extBuffer, 0, extBuffer.capacity())
                        .typeId(llmTypeId)
                        .dialect(d -> d.maxOutputTokens(maxOutputTokens))
                        .build();

                    builder.extension(llmFlushEx.buffer(), llmFlushEx.offset(), llmFlushEx.sizeof());
                }

                final FlushFW flush = builder.build();

                app.accept(flush.typeId(), flush.buffer(), flush.offset(), flush.sizeof());
            }
        }

        private void doAppEnd(
            long traceId)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                final EndFW end = endRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                    .originId(server.routedId)
                    .routedId(server.exitId)
                    .streamId(initialId)
                    .sequence(initialSeq)
                    .acknowledge(initialAck)
                    .state(state)
                    .maximum(initialMax)
                    .traceId(traceId)
                    .build();

                app.accept(end.typeId(), end.buffer(), end.offset(), end.sizeof());
            }
        }

        private void doAppAbort(
            long traceId)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.abortingInitial(state);
                state = StreamState.closeInitial(state);
                final AbortFW abort = abortRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                    .originId(server.routedId)
                    .routedId(server.exitId)
                    .streamId(initialId)
                    .sequence(initialSeq)
                    .acknowledge(initialAck)
                    .state(state)
                    .maximum(initialMax)
                    .traceId(traceId)
                    .build();

                app.accept(abort.typeId(), abort.buffer(), abort.offset(), abort.sizeof());
            }
        }

        private void doAppReset(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                final ResetFW reset = resetRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                    .originId(server.routedId)
                    .routedId(server.exitId)
                    .streamId(replyId)
                    .sequence(replySeq)
                    .acknowledge(replyAck)
                    .state(state)
                    .maximum(replyMax)
                    .traceId(traceId)
                    .build();

                app.accept(reset.typeId(), reset.buffer(), reset.offset(), reset.sizeof());
            }
        }

        private void doAppWindow(
            long traceId)
        {
            state = StreamState.openReply(state);

            final WindowFW window = windowRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(server.routedId)
                .routedId(server.exitId)
                .streamId(replyId)
                .sequence(replySeq)
                .acknowledge(replyAck)
                .state(state)
                .maximum(replyMax)
                .traceId(traceId)
                .budgetId(0L)
                .padding(replyPadding)
                .build();

            app.accept(window.typeId(), window.buffer(), window.offset(), window.sizeof());
        }

        private void doAppChallenge(
            long traceId,
            long authorization,
            OctetsFW extension)
        {
            final ChallengeFW challenge = challengeRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(server.routedId)
                .routedId(server.exitId)
                .streamId(replyId)
                .sequence(replySeq)
                .acknowledge(replyAck)
                .state(state)
                .maximum(replyMax)
                .traceId(traceId)
                .authorization(authorization)
                .extension(extension)
                .build();

            app.accept(challenge.typeId(), challenge.buffer(), challenge.offset(), challenge.sizeof());
        }

        private void doAppData(
            long traceId,
            long authorization,
            int flags,
            LlmSectionType type,
            int message,
            LlmSectionAttributes attributes,
            DirectBufferEx buffer,
            int offset,
            int length)
        {
            final DataFW.Builder builder = dataRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(server.routedId)
                .routedId(server.exitId)
                .streamId(initialId)
                .sequence(initialSeq)
                .acknowledge(initialAck)
                .state(state)
                .maximum(initialMax)
                .traceId(traceId)
                .authorization(authorization)
                .flags(flags)
                .budgetId(initialBud)
                .reserved(length + initialPad)
                .payload(buffer, offset, length);

            if (type != null || attributes != null && attributes.present())
            {
                appDataType = type;
                appDataMessage = message;
                appDataAttributes = attributes;

                final LlmDataExFW dataEx = llmDataExRW.wrap(extBuffer, 0, extBuffer.capacity())
                    .typeId(llmTypeId)
                    .section(appDataSectionItem)
                    .build();

                builder.extension(dataEx.buffer(), dataEx.offset(), dataEx.sizeof());
            }

            final DataFW data = builder.build();

            app.accept(data.typeId(), data.buffer(), data.offset(), data.sizeof());

            initialSeq += length + initialPad;
        }

        private void beginEncode()
        {
            beginEncode(encodeBudgetId, encodeTraceId, encodeAuthorization);
        }

        private void beginEncode(
            long budgetId,
            long traceId,
            long authorization)
        {
            encodeBudgetId = budgetId;
            encodeTraceId = traceId;
            encodeAuthorization = authorization;
            encodeShift = 0;

            if (encodeSlot == NO_SLOT)
            {
                encodeSlot = replyEncodePool.acquire(replyId);
            }

            if (encodeSlot != NO_SLOT)
            {
                encodeBase = encodeSlotLimit + ENTRY_HEADER;
                generator.wrap(replyEncodePool.buffer(encodeSlot), encodeBase, replyEncodePool.slotCapacity());
            }
            else
            {
                server.cleanup(traceId);
                generator.wrap(extBuffer, 0, extBuffer.capacity());
            }

            if (eventPhase != EVENT_NONE)
            {
                eventStart = 0;
            }
        }

        private boolean writable()
        {
            return encodeSlotOffset == encodeSlotLimit;
        }

        private void doEncodeFlush()
        {
            if (encodeSlot != NO_SLOT)
            {
                if (server.streaming)
                {
                    if (eventStart != NO_EVENT)
                    {
                        emitEvent(encodeLength(), false);
                        eventStart = NO_EVENT;
                    }
                }
                else if (encodeLength() > 0)
                {
                    writeEntry(encodeBase, encodeLength(), Flags.COMPLETE);
                }
            }

            flushEncodeSlot(encodeTraceId);
        }

        private void writeEntry(
            int start,
            int length,
            int flags)
        {
            final MutableDirectBufferEx buffer = replyEncodePool.buffer(encodeSlot);
            final int at = start - ENTRY_HEADER;

            buffer.putInt(at, length);
            buffer.putByte(at + ENTRY_FLAGS, (byte) flags);
            buffer.putLong(at + ENTRY_TRACE, encodeTraceId);
            buffer.putLong(at + ENTRY_AUTHORIZATION, encodeAuthorization);

            encodeSlotLimit = start + length;
            encodeBase = encodeSlotLimit + ENTRY_HEADER;
            encodeShift = 0;
            generator.wrap(buffer, encodeBase, replyEncodePool.slotCapacity());
        }

        private void flushEncodeSlot(
            long traceId)
        {
            if (encodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx buffer = replyEncodePool.buffer(encodeSlot);

                boolean progress = true;

                while (progress && encodeSlotOffset < encodeSlotLimit)
                {
                    final int length = buffer.getInt(encodeSlotOffset);
                    final int flags = buffer.getByte(encodeSlotOffset + ENTRY_FLAGS) & 0xFF;
                    final long entryTraceId = buffer.getLong(encodeSlotOffset + ENTRY_TRACE);
                    final long entryAuthorization = buffer.getLong(encodeSlotOffset + ENTRY_AUTHORIZATION);
                    final int payload = encodeSlotOffset + ENTRY_HEADER;
                    final int remaining = length - encodeSent;
                    final long available = server.replyMax - (server.replySeq - server.replyAck) - server.replyPad;
                    final int sliceMax = (int) Math.min(remaining, Math.max(available, 0L));
                    final int slice = sliceMax > 0 ? server.claimReply(entryTraceId, 1, sliceMax) : sliceMax;

                    progress = slice > 0 || remaining == 0 && available > 0;

                    if (progress)
                    {
                        final boolean init = encodeSent == 0 && Flags.hasInit(flags);
                        final int initFlags = init ? Flags.INIT : Flags.NONE;

                        encodeSent += slice;

                        final boolean last = encodeSent == length && Flags.hasFin(flags);

                        server.doNetData(entryTraceId, entryAuthorization, last ? Flags.fin(initFlags) : initFlags, 0L,
                            slice + server.replyPad, EMPTY_OCTETS, buffer, payload + encodeSent - slice, slice);

                        if (encodeSent == length)
                        {
                            encodeSlotOffset = payload + length;
                            encodeSent = 0;
                        }
                    }
                }

                if (writable())
                {
                    cleanupEncodeSlot();
                }
            }

            ackReply(traceId);

            server.completeReplyEnd();
        }

        private void cleanupEncodeSlot()
        {
            if (encodeSlot != NO_SLOT)
            {
                replyEncodePool.release(encodeSlot);
                encodeSlot = NO_SLOT;
            }

            encodeSlotOffset = 0;
            encodeSlotLimit = 0;
            encodeSent = 0;
        }

        private static final int NO_EVENT = -1;
        private static final int EVENT_NONE = 0;
        private static final int EVENT_OPEN = 1;
        private static final int EVENT_STARTED = 2;

        private static final int KIND_NONE = 0;
        private static final int KIND_TEXT = 1;
        private static final int KIND_REFUSAL = 2;
        private static final int KIND_TOOL_CALL = 3;
        private static final int KIND_SKIPPED = 4;
        private static final int KIND_REASONING = 5;
        private static final int KIND_CONTROL = 6;

        private static final int CONTROL_DROP = 0;
        private static final int CONTROL_INLINE = 1;
        private static final int CONTROL_HELD = 2;
        private static final String MEMBER_USAGE = "usage";
        private static final Predicate<String> ALL_MEMBERS = name -> true;
        private static final Predicate<String> NOT_USAGE = name -> !MEMBER_USAGE.equals(name);
        private static final String MEMBER_LOGPROBS = "logprobs";
        private static final String MEMBER_OBFUSCATION = "obfuscation";
        private static final int KIND_ROOT = 0;
        private static final int KIND_MESSAGE = 1;
        private static final Predicate<String> LOGPROBS = MEMBER_LOGPROBS::equals;
        private static final Predicate<String> NOT_LOGPROBS = name -> !MEMBER_LOGPROBS.equals(name);
        private static final String OBFUSCATION_ALPHABET = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";

        private static final int MEMBER_NONE = 0;
        private static final int MEMBER_CONTENT = 1;
        private static final int MEMBER_REFUSAL = 2;
        private static final int MEMBER_TOOL_CALLS = 3;

        private static final int ENVELOPE_PRELUDE = 0;
        private static final int ENVELOPE_CHOICE = 1;
        private static final int ENVELOPE_TAIL = 2;
        private static final int ENVELOPE_CLOSED = 3;

        private static final int NONE = -1;
        private static final int MESSAGE_FIRST = 0;

        private static final String OBJECT_COMPLETION = "chat.completion";
        private static final String OBJECT_CHUNK = "chat.completion.chunk";

        private JsonGeneratorEx generator;

        private LlmUtf8Text responseId;
        private LlmUtf8Text responseModel;
        private boolean responseNative;

        private int encodeSlot = NO_SLOT;
        private int encodeSlotOffset;
        private int encodeSlotLimit;
        private int encodeBase;
        private int encodeShift;
        private int chunkHead;
        private int chunkTail;
        private int finishFraming;
        private int finishBodyFraming;
        private int usageMax;
        private String finishReasonName;
        private int finishInputTokens;
        private int finishCacheReadTokens;
        private int finishOutputTokens;
        private int finishReasoningTokens;
        private int finishTotalTokens;
        private int encodeSent;
        private long encodeTraceId;
        private long encodeAuthorization;
        private long encodeBudgetId;
        private int eventPhase;
        private int eventStart;

        private int controlMessage;
        private int controlMode;
        private LlmControlHold hold;
        private boolean usageVerbatim;

        private int kind;
        private int member;
        private boolean contentWritten;
        private boolean refusalWritten;
        private int toolCalls;
        private int envelope;

        private String reasoningTag;

        private void doEncodeBegin()
        {
            if (server.streaming)
            {
                chunkStart();
                generator.writeStartObject()
                    .writeKey("index").writeNumber(ZERO)
                    .writeStartObject("delta").write("role", "assistant").writeEnd()
                    .writeNull("finish_reason")
                    .writeEnd();
                chunkEnd();
            }
            else
            {
                generator.writeStartObject();

                if (responseId.present())
                {
                    generator.writeKey("id").write(responseId);
                }

                generator.write("object", OBJECT_COMPLETION);

                if (responseModel.present())
                {
                    generator.writeKey("model").write(responseModel);
                }
            }
        }

        private void doEncodeSection(
            LlmSectionType type,
            int message,
            String toolCallId,
            String toolName,
            String tag)
        {
            final int next = type == LlmSectionType.CONTROL
                ? KIND_CONTROL
                : message == MESSAGE_FIRST && (envelope == ENVELOPE_PRELUDE || envelope == ENVELOPE_CHOICE)
                    ? kindOf(type) : KIND_SKIPPED;

            if (next != KIND_REASONING)
            {
                closeEncodedReasoning();
            }

            kind = next;

            if (!server.streaming && kind != KIND_SKIPPED && kind != KIND_CONTROL && envelope == ENVELOPE_PRELUDE)
            {
                openChoices();
            }

            switch (kind)
            {
            case KIND_TEXT:
                sectionText();
                break;
            case KIND_REASONING:
                sectionReasoning(tag);
                break;
            case KIND_REFUSAL:
                sectionRefusal();
                break;
            case KIND_TOOL_CALL:
                sectionToolCall(toolCallId, toolName);
                break;
            case KIND_CONTROL:
                controlMessage = message;
                controlMode = CONTROL_DROP;
                break;
            default:
                break;
            }

        }

        private void onEncodeText(
            DirectBufferEx payload,
            int offset,
            int length)
        {
            if (server.streaming)
            {
                dataChunk(payload, offset, length);
            }
            else
            {
                generator.writeSegment(payload, offset, length);
            }
        }

        private int onEncodeText(
            JsonStringView chars,
            int length)
        {
            return server.streaming ? emitTextChunk(chars, length) : writeText(chars, length);
        }

        private int writeText(
            JsonStringView chars,
            int length)
        {
            int taken = 0;
            boolean progress = true;

            while (taken < length && progress && writable())
            {
                final int before = generator.consumed();

                generator.writeSegment(chars, taken, length);

                final int advanced = generator.consumed() - before;

                taken += advanced;

                if (taken < length)
                {
                    progress = advanced > 0 || encodeLength() > 0;
                    doEncodeFlush();
                    beginEncode();
                }
            }

            return taken;
        }

        private int emitTextChunk(
            JsonStringView chars,
            int length)
        {
            int taken = 0;
            boolean progress = true;

            while (taken < length && progress && writable())
            {
                final int need = chunkHead + controlSize() + chunkTail + RESPONSE_ESCAPE_EXPANSION;

                if (generator.remaining() >= need)
                {
                    final MutableDirectBufferEx buffer = encodeBuffer();
                    final int limit = encodeLimit();

                    dataChunkStart();

                    encodeShift = encodeLength();
                    generator.wrap(buffer, encodeBase + encodeShift, limit - chunkTail);

                    final int before = generator.consumed();

                    generator.writeSegment(chars, taken, length);

                    taken += generator.consumed() - before;
                    progress = generator.consumed() > before;

                    encodeShift += generator.length();
                    generator.wrap(buffer, encodeBase + encodeShift, limit);

                    dataChunkEnd();
                    flushEncodeSlot(encodeTraceId);
                    beginEncode();
                }
                else if (encodeLength() > 0)
                {
                    doEncodeFlush();
                    beginEncode();
                }
                else
                {
                    progress = false;
                    server.cleanup(encodeTraceId);
                }
            }

            return taken;
        }

        private MutableDirectBufferEx encodeBuffer()
        {
            return encodeSlot != NO_SLOT ? replyEncodePool.buffer(encodeSlot) : extBuffer;
        }

        private int encodeLimit()
        {
            return encodeSlot != NO_SLOT ? replyEncodePool.slotCapacity() : extBuffer.capacity();
        }

        private void measureChunk()
        {
            final JsonGeneratorEx probe = replyArgs();

            probe.wrap(extBuffer, 0, extBuffer.capacity());
            probe.reset();

            writeChunkOpen(probe);
            probe.writeStartArray("choices");
            writeDeltaOpen(probe, KIND_TOOL_CALL, Integer.MAX_VALUE);

            chunkHead = probe.length();

            writeDeltaClose(probe, KIND_TOOL_CALL);
            probe.writeEnd();
            writeObfuscation(probe, OBFUSCATION_MIN + OBFUSCATION_RANGE - 1);
            probe.writeEnd();

            chunkTail = probe.length() - chunkHead;

            probe.reset();

            writeChunkOpen(probe);
            probe.writeStartArray("choices");
            probe.writeStartObject().writeKey("index").writeNumber(ZERO).writeStartObject("delta").writeEnd();
            probe.write("finish_reason", "").writeEnd();
            probe.writeEnd();
            writeObfuscation(probe, OBFUSCATION_MIN + OBFUSCATION_RANGE - 1);
            probe.writeEnd();

            finishFraming = probe.length();

            probe.reset();

            probe.writeStartObject();
            probe.writeStartArray("choices").writeStartObject().writeKey("index").writeNumber(ZERO)
                .writeStartObject("message").write("role", "assistant").writeEnd()
                .write("finish_reason", "").writeEnd().writeEnd();
            probe.writeEnd();

            finishBodyFraming = probe.length();

            probe.reset();

            probe.writeStartObject();
            putUsage(probe, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);

            usageMax = probe.length();

            probe.reset();
        }

        private void sectionReasoning(
            String tag)
        {
            if (!server.streaming)
            {
                sectionText();
            }

            if (kind != KIND_SKIPPED)
            {
                kind = KIND_REASONING;

                if (reasoningTag == null)
                {
                    reasoningTag = tag != null ? tag : LlmReasoningTags.DEFAULT;
                    encodeDelimiter("<");
                }
            }
        }

        private void closeEncodedReasoning()
        {
            if (reasoningTag != null)
            {
                kind = KIND_REASONING;
                encodeDelimiter("</");
                reasoningTag = null;
            }
        }

        private void encodeDelimiter(
            String prefix)
        {
            if (server.streaming)
            {
                dataChunkStart();
            }

            generator.writeSegment(prefix, 0, prefix.length());
            generator.writeSegment(reasoningTag, 0, reasoningTag.length());
            generator.writeSegment(DELIMITER_END, 0, DELIMITER_END.length());

            if (server.streaming)
            {
                dataChunkEnd();
            }
        }

        private void doEncodeEnd()
        {
            if (!server.streaming && kind == KIND_TOOL_CALL)
            {
                generator.writeSegment(QUOTE, 0, 1, Completion.COMPLETE).writeEnd().writeEnd();
            }

            kind = KIND_NONE;
        }

        private void onEncodeControlBegin(
            String name)
        {
            final boolean root = controlMessage == NONE;

            if (server.streaming)
            {
                controlMode = CONTROL_HELD;
            }
            else if (root)
            {
                controlMode = envelope == ENVELOPE_PRELUDE ? CONTROL_INLINE : CONTROL_HELD;
            }
            else
            {
                controlMode = envelope == ENVELOPE_TAIL ? CONTROL_DROP : CONTROL_INLINE;
            }

            if (controlMode == CONTROL_HELD)
            {
                onEncodeControlHeldBegin(name);
            }
            else if (controlMode == CONTROL_INLINE)
            {
                onEncodeControlInlineBegin(name, root);
            }
        }

        private void onEncodeControlInlineBegin(
            String name,
            boolean root)
        {
            if (!root)
            {
                if (envelope == ENVELOPE_PRELUDE)
                {
                    openChoices();
                }

                closeMember();

                if (MEMBER_LOGPROBS.equals(name) && envelope == ENVELOPE_CHOICE)
                {
                    generator.writeEnd();
                    envelope = ENVELOPE_CLOSED;
                }
            }

            generator.writeKey(name);
        }

        private void onEncodeControlHeldBegin(
            String name)
        {
            if (!hold.begin(name, controlMessage == NONE ? KIND_ROOT : KIND_MESSAGE))
            {
                controlMode = CONTROL_DROP;
            }
        }

        private void onEncodeControlHeld(
            DirectBufferEx payload,
            int offset,
            int length)
        {
            if (!hold.put(payload, offset, length))
            {
                controlMode = CONTROL_DROP;
            }
        }


        private void onEncodeControlEnd()
        {
            if (controlMode == CONTROL_INLINE)
            {
                generator.writeSegment(EMPTY_BUFFER, 0, 0, Completion.COMPLETE);
            }
            else if (controlMode == CONTROL_HELD)
            {
                usageVerbatim |= MEMBER_USAGE.equals(hold.end());
            }

            controlMode = CONTROL_DROP;
        }


        private void doEncodeUsageChunk()
        {
            final int index = hold.indexOf(MEMBER_USAGE);

            chunkStart();
            generator.writeEnd();
            generator.writeKey(MEMBER_USAGE);
            generator.writeRaw(hold.buffer(), hold.offset(index), hold.length(index));
            generator.writeEnd();
            eventEnd(encodeLength());
        }

        private boolean usageHeld()
        {
            final int index = hold.indexOf(MEMBER_USAGE);

            return server.usageRequested && index != NONE && hold.length(index) > 0;
        }


        private int controlSize()
        {
            return hold.writeSize(KIND_ROOT, server.streaming ? NOT_USAGE : ALL_MEMBERS);
        }

        private void writeControls()
        {
            hold.write(generator, KIND_ROOT, server.streaming ? NOT_USAGE : ALL_MEMBERS);
        }

        @Override
        public MutableDirectBufferEx get()
        {
            return decodeSlot != NO_SLOT ? replyPool.buffer(decodeSlot) : null;
        }

        private void cleanup(
            long traceId)
        {
            doAppAbort(traceId);
            doAppReset(traceId);
            cleanupDecodeSlot();
            cleanupEncodeSlot();
            cleanupHeld();
        }

        private void cleanupHeld()
        {
            hold.reset();
        }

        private void release()
        {
            generators.release(generator);
            holds.release(hold);
            texts.release(responseId);
            texts.release(responseModel);

            if (replyParser != null)
            {
                replyParsers.release(replyParser);
            }

            if (replyArgs != null)
            {
                generators.release(replyArgs);
            }

            if (argsGenerator != null)
            {
                escapedGenerators.release(argsGenerator);
            }

            generator = null;
            hold = null;
            responseId = null;
            responseModel = null;
            replyParser = null;
            replyArgs = null;
            argsGenerator = null;
        }


        private void writeObfuscation(
            JsonGeneratorEx target,
            int length)
        {
            final ThreadLocalRandom random = ThreadLocalRandom.current();

            for (int index = 0; index < length; index++)
            {
                obfuscationBytes[index] = (byte) OBFUSCATION_ALPHABET.charAt(random.nextInt(OBFUSCATION_ALPHABET.length()));
            }

            target.writeKey(MEMBER_OBFUSCATION).writeStartEscaped();
            target.writeSegment(obfuscationBuffer, 0, length);
            target.writeEndEscaped();
        }

        private void doEncodeError(
            String type,
            String param,
            String code,
            String message)
        {
            if (eventPhase != EVENT_NONE)
            {
                eventEnd(encodeLength());
            }

            eventBegin(encodeLength());
            generator.writeStartObject()
                .writeStartObject("error")
                .write("message", message != null ? message : "")
                .write("type", type != null ? type : "server_error");

            if (param != null)
            {
                generator.write("param", param);
            }
            else
            {
                generator.writeNull("param");
            }

            if (code != null)
            {
                generator.write("code", code);
            }
            else
            {
                generator.writeNull("code");
            }

            generator.writeEnd().writeEnd();
            eventEnd(encodeLength());
        }

        private int encodeLength()
        {
            return encodeShift + generator.length();
        }

        private void eventBegin(
            int position)
        {
            this.eventPhase = EVENT_OPEN;
            this.eventStart = position;
        }

        private void eventEnd(
            int position)
        {
            if (eventPhase != EVENT_NONE)
            {
                emitEvent(position, true);
                eventPhase = EVENT_NONE;
                eventStart = NO_EVENT;
                generator.reset();
            }
        }

        private void emitEvent(
            int position,
            boolean fin)
        {
            final int length = position - eventStart;

            if (length > 0 || fin && eventPhase == EVENT_STARTED)
            {
                final int init = eventPhase == EVENT_STARTED ? Flags.NONE : Flags.INIT;

                writeEntry(encodeBase + eventStart, length, fin ? Flags.fin(init) : init);

                eventPhase = EVENT_STARTED;
            }
        }

        private static int kindOf(
            LlmSectionType type)
        {
            return switch (type)
            {
            case ASSISTANT_TEXT -> KIND_TEXT;
            case ASSISTANT_REASONING -> KIND_REASONING;
            case ASSISTANT_REFUSAL -> KIND_REFUSAL;
            case TOOL_CALL -> KIND_TOOL_CALL;
            default -> KIND_SKIPPED;
            };
        }

        private void sectionText()
        {
            if (!server.streaming)
            {
                if (member == MEMBER_CONTENT)
                {
                    kind = KIND_TEXT;
                }
                else if (member == MEMBER_NONE && !contentWritten)
                {
                    generator.writeKey("content");
                    generator.writeStartEscaped();
                    member = MEMBER_CONTENT;
                    contentWritten = true;
                }
                else
                {
                    kind = KIND_SKIPPED;
                }
            }
        }

        private void sectionRefusal()
        {
            if (!server.streaming && member != MEMBER_REFUSAL)
            {
                if (refusalWritten)
                {
                    kind = KIND_SKIPPED;
                }
                else
                {
                    closeMember();
                    generator.writeKey("refusal");
                    generator.writeStartEscaped();
                    member = MEMBER_REFUSAL;
                    refusalWritten = true;
                }
            }
        }

        private void sectionToolCall(
            String toolCallId,
            String toolName)
        {
            final int index = toolCalls++;
            final String id = toolCallId != null ? toolCallId : "";
            final String name = toolName != null ? toolName : "";

            if (server.streaming)
            {
                chunkStart();
                generator.writeStartObject()
                    .writeKey("index").writeNumber(ZERO)
                    .writeStartObject("delta")
                    .writeStartArray("tool_calls")
                    .writeStartObject()
                    .writeKey("index").writeNumber(decimal.of(index))
                    .write("id", id)
                    .write("type", "function")
                    .writeStartObject("function")
                    .write("name", name)
                    .write("arguments", "")
                    .writeEnd()
                    .writeEnd()
                    .writeEnd()
                    .writeEnd()
                    .writeNull("finish_reason")
                    .writeEnd();
                chunkEnd();
            }
            else
            {
                if (member != MEMBER_TOOL_CALLS)
                {
                    closeMember();
                    generator.writeStartArray("tool_calls");
                    member = MEMBER_TOOL_CALLS;
                }

                generator.writeStartObject()
                    .write("id", id)
                    .write("type", "function")
                    .writeStartObject("function")
                    .write("name", name)
                    .writeKey("arguments");
                generator.writeSegment(QUOTE, 0, 1, Completion.INCOMPLETE);
            }
        }

        private void openChoices()
        {
            generator.writeStartArray("choices")
                .writeStartObject()
                .writeKey("index").writeNumber(ZERO)
                .writeStartObject("message")
                .write("role", "assistant");
            envelope = ENVELOPE_CHOICE;
        }

        private void closeChoice(
            String reason)
        {
            closeMember();

            if (envelope == ENVELOPE_CHOICE)
            {
                generator.writeEnd();
            }

            if (reason != null)
            {
                generator.write("finish_reason", reason);
            }
            else
            {
                generator.writeNull("finish_reason");
            }

            generator.writeEnd().writeEnd();
            envelope = ENVELOPE_TAIL;
        }

        private void closeMember()
        {
            switch (member)
            {
            case MEMBER_CONTENT, MEMBER_REFUSAL:
                generator.writeEndEscaped();
                break;
            case MEMBER_TOOL_CALLS:
                generator.writeEnd();
                break;
            default:
                break;
            }

            member = MEMBER_NONE;
        }

        private void dataChunk(
            DirectBufferEx payload,
            int offset,
            int length)
        {
            dataChunkStart();

            generator.writeSegment(payload, offset, length);
            dataChunkEnd();
        }

        private void dataChunk(
            JsonStringView chars,
            int from,
            int to)
        {
            dataChunkStart();

            generator.writeSegment(chars, from, to);
            dataChunkEnd();
        }

        private void dataChunkStart()
        {
            chunkStart();
            writeDeltaOpen(generator, kind, toolCalls - 1);
        }

        private void writeDeltaOpen(
            JsonGeneratorEx target,
            int section,
            int index)
        {
            writeDeltaMember(target, section, index);
            target.writeStartEscaped();
        }

        private void writeArgsOpen(
            JsonGeneratorEx target,
            int index)
        {
            writeDeltaMember(target, KIND_TOOL_CALL, index);
            target.writeSegment(QUOTE, 0, 1, Completion.INCOMPLETE);
        }

        private void writeDeltaMember(
            JsonGeneratorEx target,
            int section,
            int index)
        {
            target.writeStartObject()
                .writeKey("index").writeNumber(ZERO)
                .writeStartObject("delta");

            switch (section)
            {
            case KIND_TEXT, KIND_REASONING:
                target.writeKey("content");
                break;
            case KIND_REFUSAL:
                target.writeKey("refusal");
                break;
            default:
                target.writeStartArray("tool_calls")
                    .writeStartObject()
                    .writeKey("index").writeNumber(decimal.of(index))
                    .writeStartObject("function")
                    .writeKey("arguments");
                break;
            }
        }

        private void dataChunkEnd()
        {
            writeDeltaClose(generator, kind);
            chunkEnd();
        }

        private void writeDeltaClose(
            JsonGeneratorEx target,
            int section)
        {
            target.writeEndEscaped();
            writeDeltaEnd(target, section);
        }

        private void writeArgsClose(
            JsonGeneratorEx target)
        {
            target.writeSegment(QUOTE, 0, 1, Completion.COMPLETE);
            writeDeltaEnd(target, KIND_TOOL_CALL);
        }

        private void writeDeltaEnd(
            JsonGeneratorEx target,
            int section)
        {
            if (section == KIND_TOOL_CALL)
            {
                target.writeEnd().writeEnd().writeEnd();
            }

            target.writeEnd()
                .writeNull("finish_reason")
                .writeEnd();
        }

        private void chunkStart()
        {
            eventBegin(encodeLength());
            writeChunkOpen(generator);
            writeControls();
            generator.writeStartArray("choices");
        }

        private void writeChunkOpen(
            JsonGeneratorEx target)
        {
            target.writeStartObject();

            if (responseId.present())
            {
                target.writeKey("id").write(responseId);
            }

            target.write("object", OBJECT_CHUNK);

            if (responseModel.present())
            {
                target.writeKey("model").write(responseModel);
            }
        }

        private void chunkEnd()
        {
            generator.writeEnd();

            if (server.obfuscation)
            {
                writeObfuscation(generator, OBFUSCATION_MIN + ThreadLocalRandom.current().nextInt(OBFUSCATION_RANGE));
            }

            generator.writeEnd();
            eventEnd(encodeLength());
        }

        private void putUsage(
            JsonGeneratorEx target,
            int inputTokens,
            int cacheReadTokens,
            int outputTokens,
            int reasoningTokens,
            int totalTokens)
        {
            final int total = totalTokens != NONE || inputTokens == NONE || outputTokens == NONE
                ? totalTokens
                : inputTokens + outputTokens;

            if (inputTokens != NONE || outputTokens != NONE || total != NONE)
            {
                target.writeStartObject("usage");

                if (inputTokens != NONE)
                {
                    target.writeKey("prompt_tokens").writeNumber(decimal.of(inputTokens));
                }

                if (outputTokens != NONE)
                {
                    target.writeKey("completion_tokens").writeNumber(decimal.of(outputTokens));
                }

                if (total != NONE)
                {
                    target.writeKey("total_tokens").writeNumber(decimal.of(total));
                }

                if (cacheReadTokens != NONE)
                {
                    target.writeStartObject("prompt_tokens_details")
                        .writeKey("cached_tokens").writeNumber(decimal.of(cacheReadTokens))
                        .writeEnd();
                }

                if (reasoningTokens != NONE)
                {
                    target.writeStartObject("completion_tokens_details")
                        .writeKey("reasoning_tokens").writeNumber(decimal.of(reasoningTokens))
                        .writeEnd();
                }

                target.writeEnd();
            }
        }

        private String finishReason(
            DirectBufferEx finishReason)
        {
            String reason = toolCalls > 0 ? "tool_calls" : "stop";

            if (finishReason != null)
            {
                if (LlmHeaderBytes.equalTo(finishReason, "stop"))
                {
                    reason = "stop";
                }
                else if (LlmHeaderBytes.equalTo(finishReason, "length"))
                {
                    reason = "length";
                }
                else if (LlmHeaderBytes.equalTo(finishReason, "tool-call"))
                {
                    reason = "tool_calls";
                }
                else if (LlmHeaderBytes.equalTo(finishReason, "content-filter"))
                {
                    reason = "content_filter";
                }
                else if (responseNative && LlmHeaderBytes.startsWith(finishReason, 0, finishReason.capacity(), DIALECT_PREFIX))
                {
                    reason = finishReason.getStringWithoutLengthUtf8(DIALECT_PREFIX.length(),
                        finishReason.capacity() - DIALECT_PREFIX.length());
                }
            }

            return reason;
        }
    }


    private final class LlmOpenaiRejectHandler
    {
        private final MessageConsumer network;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final String status;
        private final DirectBufferEx body;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private int state;
        private boolean began;
        private int bodySent;

        private LlmOpenaiRejectHandler(
            MessageConsumer network,
            long originId,
            long routedId,
            long initialId,
            String status,
            String body)
        {
            this.network = network;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.status = status;
            this.body = asBuffer(body);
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
                onNetBegin(beginRO.wrap(buffer, index, index + length));
                break;
            case DataFW.TYPE_ID:
                onNetData(dataRO.wrap(buffer, index, index + length));
                break;
            case EndFW.TYPE_ID:
                onNetEnd(endRO.wrap(buffer, index, index + length));
                break;
            case AbortFW.TYPE_ID:
                onNetAbort(abortRO.wrap(buffer, index, index + length));
                break;
            case WindowFW.TYPE_ID:
                onNetWindow(windowRO.wrap(buffer, index, index + length));
                break;
            default:
                break;
            }
        }

        private void onNetBegin(
            BeginFW begin)
        {
            state = StreamState.openInitial(state);
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();

            initialSeq = begin.sequence();
            initialAck = begin.acknowledge();
            initialMax = decodeMax;

            doNetWindow(traceId);
            doNetBegin(traceId, authorization);
        }

        private void onNetData(
            DataFW data)
        {
            final long traceId = data.traceId();

            initialSeq = data.sequence() + data.reserved();
            initialAck = initialSeq;

            doNetWindow(traceId);
        }

        private void onNetEnd(
            EndFW end)
        {
            state = StreamState.closeInitial(state);
            initialSeq = end.sequence();
            initialAck = initialSeq;
        }

        private void onNetAbort(
            AbortFW abort)
        {
            state = StreamState.closeInitial(state);
            initialSeq = abort.sequence();
            initialAck = initialSeq;
        }

        private void onNetWindow(
            WindowFW window)
        {
            state = StreamState.openReply(state);
            replyAck = window.acknowledge();
            replyMax = window.maximum();

            flushBody(window.traceId(), window.authorization());
        }

        private void doNetWindow(
            long traceId)
        {
            final WindowFW window = windowRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(initialId)
                .sequence(initialSeq)
                .acknowledge(initialAck)
                .state(state)
                .maximum(initialMax)
                .traceId(traceId)
                .budgetId(0L)
                .padding(0)
                .build();

            network.accept(window.typeId(), window.buffer(), window.offset(), window.sizeof());
        }

        private void doNetBegin(
            long traceId,
            long authorization)
        {
            state = StreamState.openingReply(state);

            final HttpBeginExFW httpBeginEx = httpBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(HEADER_STATUS).value(status))
                .headersItem(h -> h.name(HEADER_CONTENT_TYPE).value(CONTENT_TYPE_JSON))
                .build();

            final BeginFW begin = beginRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(replyId)
                .sequence(replySeq)
                .acknowledge(replyAck)
                .state(state)
                .maximum(replyMax)
                .traceId(traceId)
                .authorization(authorization)
                .affinity(0L)
                .extension(httpBeginEx.buffer(), httpBeginEx.offset(), httpBeginEx.sizeof())
                .build();

            network.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());
            began = true;
        }

        private void flushBody(
            long traceId,
            long authorization)
        {
            if (!began || bodySent >= body.capacity())
            {
                return;
            }

            while (bodySent < body.capacity())
            {
                final long available = replyMax - (replySeq - replyAck);
                if (available <= 0)
                {
                    break;
                }

                final int remaining = body.capacity() - bodySent;
                final int length = (int) Math.min(remaining, available);
                final int initFlags = bodySent == 0 ? Flags.INIT : Flags.NONE;
                final int flags = bodySent + length == body.capacity() ? Flags.fin(initFlags) : initFlags;

                final DataFW data = dataRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                    .originId(originId)
                    .routedId(routedId)
                    .streamId(replyId)
                    .sequence(replySeq)
                    .acknowledge(replyAck)
                    .state(state)
                    .maximum(replyMax)
                    .traceId(traceId)
                    .authorization(authorization)
                    .flags(flags)
                    .budgetId(0L)
                    .reserved(length)
                    .payload(body, bodySent, length)
                    .extension(EMPTY_OCTETS)
                    .build();

                network.accept(data.typeId(), data.buffer(), data.offset(), data.sizeof());
                replySeq += length;
                bodySent += length;
            }

            if (bodySent >= body.capacity())
            {
                doNetEnd(traceId, authorization);
            }
        }

        private void doNetEnd(
            long traceId,
            long authorization)
        {
            state = StreamState.closeReply(state);

            final EndFW end = endRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(replyId)
                .sequence(replySeq)
                .acknowledge(replyAck)
                .state(state)
                .maximum(replyMax)
                .traceId(traceId)
                .authorization(authorization)
                .extension(EMPTY_OCTETS)
                .build();

            network.accept(end.typeId(), end.buffer(), end.offset(), end.sizeof());
        }
    }
}
