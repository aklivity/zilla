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
package io.aklivity.zilla.runtime.binding.http.internal.stream;

import static io.aklivity.zilla.config.binding.http.HttpVersion.HTTP_1_1;
import static io.aklivity.zilla.config.binding.http.HttpVersion.HTTP_2;
import static io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackContext.TE;
import static io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackContext.TRAILERS;
import static io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackHeaderFieldFW.HeaderFieldType.UNKNOWN;
import static io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackLiteralHeaderFieldFW.LiteralType.INCREMENTAL_INDEXING;
import static io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackLiteralHeaderFieldFW.LiteralType.WITHOUT_INDEXING;
import static io.aklivity.zilla.runtime.binding.http.internal.types.ProxyAddressProtocol.STREAM;
import static io.aklivity.zilla.runtime.binding.http.internal.types.ProxyInfoType.ALPN;
import static io.aklivity.zilla.runtime.binding.http.internal.util.BufferUtil.limitOfBytes;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.util.Flags.COMPLETE;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.INIT;
import static io.aklivity.zilla.runtime.engine.util.Flags.NONE;
import static io.aklivity.zilla.runtime.engine.util.Flags.fin;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasFin;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasInit;
import static io.aklivity.zilla.runtime.engine.util.Flags.init;
import static java.lang.Character.toLowerCase;
import static java.lang.Character.toUpperCase;
import static java.nio.charset.StandardCharsets.US_ASCII;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Collections.emptyMap;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedSet;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntPredicate;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;
import java.util.function.LongUnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.agrona.AsciiSequenceView;
import org.agrona.collections.Int2ObjectHashMap;
import org.agrona.collections.Long2ObjectHashMap;
import org.agrona.collections.LongHashSet;
import org.agrona.collections.LongLongConsumer;
import org.agrona.collections.MutableBoolean;
import org.agrona.collections.MutableInteger;

import io.aklivity.zilla.config.binding.http.HttpVersion;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.binding.http.internal.HttpBinding;
import io.aklivity.zilla.runtime.binding.http.internal.HttpConfiguration;
import io.aklivity.zilla.runtime.binding.http.internal.HttpEventContext;
import io.aklivity.zilla.runtime.binding.http.internal.codec.Http2ContinuationFW;
import io.aklivity.zilla.runtime.binding.http.internal.codec.Http2DataFW;
import io.aklivity.zilla.runtime.binding.http.internal.codec.Http2ErrorCode;
import io.aklivity.zilla.runtime.binding.http.internal.codec.Http2FrameInfoFW;
import io.aklivity.zilla.runtime.binding.http.internal.codec.Http2FrameType;
import io.aklivity.zilla.runtime.binding.http.internal.codec.Http2GoawayFW;
import io.aklivity.zilla.runtime.binding.http.internal.codec.Http2HeadersFW;
import io.aklivity.zilla.runtime.binding.http.internal.codec.Http2PingFW;
import io.aklivity.zilla.runtime.binding.http.internal.codec.Http2PrefaceFW;
import io.aklivity.zilla.runtime.binding.http.internal.codec.Http2PriorityFW;
import io.aklivity.zilla.runtime.binding.http.internal.codec.Http2PushPromiseFW;
import io.aklivity.zilla.runtime.binding.http.internal.codec.Http2RstStreamFW;
import io.aklivity.zilla.runtime.binding.http.internal.codec.Http2SettingsFW;
import io.aklivity.zilla.runtime.binding.http.internal.codec.Http2WindowUpdateFW;
import io.aklivity.zilla.runtime.binding.http.internal.config.HttpBindingConfig;
import io.aklivity.zilla.runtime.binding.http.internal.config.HttpModel;
import io.aklivity.zilla.runtime.binding.http.internal.config.HttpRequestType;
import io.aklivity.zilla.runtime.binding.http.internal.config.HttpRouteConfig;
import io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackContext;
import io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackHeaderBlockFW;
import io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackHeaderFieldFW;
import io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackHuffman;
import io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackLiteralHeaderFieldFW;
import io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackStringFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.Array32FW;
import io.aklivity.zilla.runtime.binding.http.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.http.internal.types.HttpHeaderFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.ProxyAddressFamily;
import io.aklivity.zilla.runtime.binding.http.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.http.internal.types.String8FW;
import io.aklivity.zilla.runtime.binding.http.internal.types.event.HttpCircuitCause;
import io.aklivity.zilla.runtime.binding.http.internal.types.queue.HttpQueueEntryFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.Capability;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.ExtensionFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.HttpDataExFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.HttpEndExFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.HttpFlushExFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.ProxyBeginExFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.binding.http.internal.util.HttpUtil;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.ExpandableArrayBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.common.lang.MemorySegments;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.budget.BudgetCredit;
import io.aklivity.zilla.runtime.engine.budget.BudgetDebit;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;

public final class HttpClientFactory implements HttpStreamFactory
{
    private static final Pattern RESPONSE_LINE_PATTERN =
            Pattern.compile("(?<version>HTTP/\\d\\.\\d)\\s+(?<status>\\d+)\\s+(?<reason>[^\\r\\n]*)\r\n");
    private static final Pattern VERSION_PATTERN = Pattern.compile("HTTP/1\\.\\d");
    private static final Pattern HEADER_LINE_PATTERN = Pattern.compile("(?<name>[^\\s:]+):\\s*(?<value>[^\r\n]*)\r\n");
    private static final Pattern CONNECTION_CLOSE_PATTERN = Pattern.compile("(^|\\s*,\\s*)close(\\s*,\\s*|$)");
    private static final Pattern AUTHORITY_PATTERN = Pattern.compile("(?<host>[^:]+):(?<port>\\d+)");
    private static final int HUFFMAN_DECODE_CAPACITY = 4096;
    private static final Map<String, String> EMPTY_HEADERS = Collections.emptyMap();

    private static final byte[] HOST_BYTES = "Host".getBytes(US_ASCII);
    private static final byte[] COLON_SPACE_BYTES = ": ".getBytes(US_ASCII);
    private static final byte[] CRLFCRLF_BYTES = "\r\n\r\n".getBytes(US_ASCII);
    private static final byte[] CRLF_BYTES = "\r\n".getBytes(US_ASCII);
    private static final byte[] SEMICOLON_BYTES = ";".getBytes(US_ASCII);

    private static final byte COLON_BYTE = ':';
    private static final byte HYPHEN_BYTE = '-';
    private static final byte SPACE_BYTE = ' ';
    private static final byte TAB_BYTE = '\t';
    private static final byte VERTICAL_TAB_BYTE = 0x0b;
    private static final byte FORM_FEED_BYTE = 0x0c;
    private static final byte DELETE_BYTE = 0x7f;
    private static final byte[] HTTP_1_PREFIX_BYTES = "HTTP/1.".getBytes(US_ASCII);
    private static final byte[] CONTENT_LENGTH_NAME_BYTES = "content-length".getBytes(US_ASCII);
    private static final byte[] TRANSFER_ENCODING_NAME_BYTES = "transfer-encoding".getBytes(US_ASCII);
    private static final byte[] UPGRADE_NAME_BYTES = "upgrade".getBytes(US_ASCII);
    private static final byte[] CHUNKED_BYTES = "chunked".getBytes(US_ASCII);
    private static final byte[] SWITCHING_PROTOCOLS_BYTES = "101".getBytes(US_ASCII);
    private static final int MAX_DECIMAL_DIGITS = 9;
    private static final byte ZERO_BYTE = '0';

    private static final int NO_CONTENT_LENGTH = -1;
    private static final int MAXIMUM_PORT = 0xFFFF;
    private static final int CLIENT_INITIATED = 1;
    private static final long MAX_REMOTE_BUDGET = Integer.MAX_VALUE;

    private static final byte[] HTTP_1_1_BYTES = "HTTP/1.1".getBytes(US_ASCII);

    private static final DirectBufferEx ZERO_CHUNK = new UnsafeBufferEx("0\r\n\r\n".getBytes(US_ASCII));

    private final ExtensionFW extensionRO = new ExtensionFW();
    private final ProxyBeginExFW beginProxyExRO = new ProxyBeginExFW();
    private final ProxyBeginExFW.Builder proxyBeginExRW = new ProxyBeginExFW.Builder();
    private static final Array32FW<HttpHeaderFW> HEADERS_431_REQUEST_TOO_LARGE =
            new Array32FW.Builder<>(new HttpHeaderFW.Builder(), new HttpHeaderFW())
                    .wrap(new UnsafeBufferEx(new byte[64]), 0, 64)
                    .item(h -> h.name(":status").value("431"))
                    .build();

    private static final Array32FW<HttpHeaderFW> HEADERS_503_RETRY_AFTER =
            new Array32FW.Builder<>(new HttpHeaderFW.Builder(), new HttpHeaderFW())
                    .wrap(new UnsafeBufferEx(new byte[64]), 0, 64)
                    .item(h -> h.name(":status").value("503"))
                    .item(h -> h.name("retry-after").value("0"))
                    .build();

    private static final Array32FW<HttpHeaderFW> HEADERS_502 =
            new Array32FW.Builder<>(new HttpHeaderFW.Builder(), new HttpHeaderFW())
                    .wrap(new UnsafeBufferEx(new byte[64]), 0, 64)
                    .item(h -> h.name(":status").value("502"))
                    .build();

    private static final String GET_METHOD = "GET";
    private static final String HEAD_METHOD = "HEAD";
    private static final String CONTENT_LENGTH = "content-length";
    private static final String METHOD = ":method";
    private static final String PATH = ":path";
    private static final String AUTHORITY = ":authority";
    private static final String SCHEME = ":scheme";
    private static final String SCHEME_HTTPS = "https";
    private static final String CACHE_CONTROL = "cache-control";
    private static final String8FW HEADER_AUTHORITY = new String8FW(":authority");
    private static final String8FW HEADER_SCHEME = new String8FW(":scheme");
    private static final String8FW HEADER_USER_AGENT = new String8FW("user-agent");
    private static final String8FW HEADER_CONNECTION = new String8FW("connection");
    private static final String8FW HEADER_CONTENT_TYPE = new String8FW("content-type");
    private static final String8FW HEADER_CONTENT_LENGTH = new String8FW("content-length");
    private static final String8FW HEADER_COOKIE = new String8FW("cookie");
    private static final String8FW HEADER_HTTP2_SETTINGS = new String8FW("HTTP2-Settings");
    private static final String8FW HEADER_METHOD = new String8FW(":method");
    private static final String8FW HEADER_PATH = new String8FW(":path");
    private static final String8FW HEADER_STATUS = new String8FW(":status");
    private static final String8FW HEADER_RETRY_AFTER = new String8FW("retry-after");
    private static final long MAXIMUM_RETRY_AFTER_SECONDS = Integer.MAX_VALUE;
    private static final String8FW HEADER_TRANSFER_ENCODING = new String8FW("transfer-encoding");
    private static final String8FW HEADER_UPGRADE = new String8FW("upgrade");
    private static final String8FW HEADER_EVENT_TYPE = new String8FW("type");
    private static final String8FW HEADER_EVENT_ID = new String8FW("id");
    private static final String8FW HEADER_EVENT_RETRY = new String8FW("retry");

    private static final String8FW PROXY_ALPN_H2 = new String8FW("h2");
    private static final String16FW METHOD_HEAD = new String16FW("HEAD");
    private static final String16FW METHOD_GET = new String16FW("GET");
    private static final String16FW METHOD_DELETE = new String16FW("DELETE");
    private static final String16FW PATH_SLASH = new String16FW("/");
    private static final String16FW STATUS_101 = new String16FW("101");
    private static final String16FW STATUS_200 = new String16FW("200");
    private static final String16FW UPGRADE_H2C = new String16FW("h2c");
    private static final String16FW CONNECTION_UPGRADE_HTTP2_SETTINGS = new String16FW("Upgrade, HTTP2-Settings");
    private static final String16FW TRANSFER_ENCODING_CHUNKED = new String16FW("chunked");

    private static final int CAPABILITY_FRAMING_MASK = 1 << Capability.FRAMING.ordinal();
    private static final int INITIAL_CONNECTION_WINDOW = 65_535;

    private static final byte[] CONTENT_TYPE_EVENT_STREAM = "text/event-stream".getBytes(UTF_8);
    private static final byte[] EVENT_STREAM_BOM = "\ufeff".getBytes(UTF_8);

    private static final int EVENT_LINE_CR = 0x0d;
    private static final int EVENT_LINE_LF = 0x0a;
    private static final int EVENT_LINE_COLON = 0x3a;
    private static final int EVENT_LINE_SPACE = 0x20;

    private static final DirectBufferEx EVENT_FIELD_NAME_TYPE = new UnsafeBufferEx("event".getBytes(UTF_8));
    private static final DirectBufferEx EVENT_FIELD_NAME_ID = new UnsafeBufferEx("id".getBytes(UTF_8));
    private static final DirectBufferEx EVENT_FIELD_NAME_DATA = new UnsafeBufferEx("data".getBytes(UTF_8));
    private static final DirectBufferEx EVENT_FIELD_NAME_RETRY = new UnsafeBufferEx("retry".getBytes(UTF_8));

    private static final IntPredicate EVENT_EOL_MATCHER = v -> v == EVENT_LINE_CR || v == EVENT_LINE_LF;
    private static final IntPredicate EVENT_COLON_MATCHER = v -> v == EVENT_LINE_COLON;
    private static final IntPredicate EVENT_EOF_MATCHER = EVENT_COLON_MATCHER.or(EVENT_EOL_MATCHER);

    private static final int EVENT_RETRY_DIGITS_MAX = 18;
    private static final String8FW EVENT_FIELD_VALUE_NULL = new String8FW(null);
    private static final String8FW EVENT_FIELD_VALUE_EMPTY = new String8FW("");

    private static final OctetsFW EMPTY_OCTETS = new OctetsFW().wrap(new UnsafeBufferEx(new byte[0]), 0, 0);
    private static final Array32FW<HttpHeaderFW> DEFAULT_HEADERS =
            new Array32FW.Builder<>(new HttpHeaderFW.Builder(), new HttpHeaderFW())
                    .wrap(new UnsafeBufferEx(new byte[64]), 0, 64)
                    .item(i -> i.name(HEADER_METHOD).value(METHOD_GET))
                    .item(i -> i.name(HEADER_PATH).value(PATH_SLASH))
                    .build();
    private static final Array32FW<HttpHeaderFW> DEFAULT_TRAILERS =
            new Array32FW.Builder<>(new HttpHeaderFW.Builder(), new HttpHeaderFW())
                         .wrap(new UnsafeBufferEx(new byte[8]), 0, 8)
                         .build();
    private static final Map<String8FW, String16FW> EMPTY_OVERRIDES = emptyMap();
    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final DirectBufferEx payloadRO = new UnsafeBufferEx(0, 0);
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final FlushFW flushRO = new FlushFW();

    private final HttpBeginExFW beginExRO = new HttpBeginExFW();
    private final HttpEndExFW endExRO = new HttpEndExFW();

    private final WindowFW windowRO = new WindowFW();
    private final ResetFW resetRO = new ResetFW();
    private final HttpQueueEntryFW queueEntryRO = new HttpQueueEntryFW();

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();

    private final HttpBeginExFW.Builder beginExRW = new HttpBeginExFW.Builder();
    private final HttpBeginExFW.Builder modelBeginExRW = new HttpBeginExFW.Builder();
    private final HttpFlushExFW.Builder flushExRW = new HttpFlushExFW.Builder();
    private final HttpDataExFW.Builder dataExRW = new HttpDataExFW.Builder();
    private final HttpEndExFW.Builder endExRW = new HttpEndExFW.Builder();

    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();

    private final HttpQueueEntryFW.Builder queueEntryRW = new HttpQueueEntryFW.Builder();

    private final AsciiSequenceView asciiRO = new AsciiSequenceView();

    private final DirectBufferEx eventNameRO = new UnsafeBufferEx(0L, 0);
    private final OctetsFW eventDataRO = new OctetsFW();
    private final OctetsFW eventLineDataRO = new OctetsFW();
    private final OctetsFW eventModelRO = new OctetsFW();
    private final OctetsFW eventFrameExtensionRO = new OctetsFW();
    private final String8FW.Builder eventIdRW = new String8FW.Builder().wrap(new UnsafeBufferEx(new byte[256]), 0, 256);
    private final String8FW.Builder eventTypeRW = new String8FW.Builder().wrap(new UnsafeBufferEx(new byte[256]), 0, 256);
    private final String8FW.Builder eventRetryRW = new String8FW.Builder().wrap(new UnsafeBufferEx(new byte[256]), 0, 256);

    private final Map<DirectBufferEx, HttpEventFieldName> eventFieldNames;
    {
        final Map<DirectBufferEx, HttpEventFieldName> fieldNames = new HashMap<>();
        fieldNames.put(EVENT_FIELD_NAME_DATA, HttpEventFieldName.DATA);
        fieldNames.put(EVENT_FIELD_NAME_ID, HttpEventFieldName.ID);
        fieldNames.put(EVENT_FIELD_NAME_TYPE, HttpEventFieldName.TYPE);
        fieldNames.put(EVENT_FIELD_NAME_RETRY, HttpEventFieldName.RETRY);
        eventFieldNames = Collections.unmodifiableMap(fieldNames);
    }

    private final HttpEventDecoder decodeEventBom = this::decodeEventBom;
    private final HttpEventDecoder decodeEventStart = this::decodeEventStart;
    private final HttpEventDecoder decodeEventLine = this::decodeEventLine;
    private final HttpEventDecoder decodeEventLineEnding = this::decodeEventLineEnding;
    private final HttpEventDecoder decodeEventLineEndingAfterCR = this::decodeEventLineEndingAfterCR;
    private final HttpEventDecoder decodeEventLineEnded = this::decodeEventLineEnded;
    private final HttpEventDecoder decodeEventIgnoreLine = this::decodeEventIgnoreLine;
    private final HttpEventDecoder decodeEventIgnore = this::decodeEventIgnore;
    private final HttpEventDecoder decodeEventReject = this::decodeEventReject;
    private final HttpEventDecoder decodeEventFieldName = this::decodeEventFieldName;
    private final HttpEventDecoder decodeEventFieldColon = this::decodeEventFieldColon;
    private final HttpEventDecoder decodeEventFieldSpace = this::decodeEventFieldSpace;
    private final HttpEventDecoder decodeEventFieldValue = this::decodeEventFieldValue;
    private final HttpEventDecoder decodeEventFieldDataValue = this::decodeEventFieldDataValue;
    private final HttpEventDecoder decodeEventEnding = this::decodeEventEnding;

    private final HttpClientDecoder decodeHttp11Headers = this::decodeHttp11Headers;
    private final HttpClientDecoder decodeHttp11HeadersOnly = this::decodeHttp11HeadersOnly;
    private final HttpClientDecoder decodeHttp11ChunkHeader = this::decodeHttp11ChunkHeader;
    private final HttpClientDecoder decodeHttp11ChunkBody = this::decodeHttp11ChunkBody;
    private final HttpClientDecoder decodeHttp11ChunkEnd = this::decodeHttp11ChunkEnd;
    private final HttpClientDecoder decodeHttp11Content = this::decodeHttp11Content;
    private final HttpClientDecoder decodeHttp11Trailers = this::decodeHttp11Trailers;
    private final HttpClientDecoder decodeHttp11EmptyLines = this::decodeHttp11EmptyLines;
    private final HttpClientDecoder decodeHttp11Upgraded = this::decodeHttp11Upgraded;
    private final HttpClientDecoder decodeHttp11Ignore = this::decodeHttp11Ignore;

    private final MutableInteger codecOffset = new MutableInteger();
    private final MutableInteger invalidHeaderCount = new MutableInteger();
    private final Http2FrameInfoFW http2FrameInfoRO = new Http2FrameInfoFW();
    private final Http2FrameInfoFW encodeFrameInfoRO = new Http2FrameInfoFW();
    private final Http2PrefaceFW encodePrefaceRO = new Http2PrefaceFW();
    private final Http2SettingsFW http2SettingsRO = new Http2SettingsFW();
    private final Http2GoawayFW http2GoawayRO = new Http2GoawayFW();
    private final Http2PingFW http2PingRO = new Http2PingFW();
    private final Http2DataFW http2DataRO = new Http2DataFW();
    private final Http2HeadersFW http2HeadersRO = new Http2HeadersFW();
    private final Http2ContinuationFW http2ContinuationRO = new Http2ContinuationFW();
    private final Http2WindowUpdateFW http2WindowUpdateRO = new Http2WindowUpdateFW();
    private final Http2RstStreamFW http2RstStreamRO = new Http2RstStreamFW();
    private final Http2PriorityFW http2PriorityRO = new Http2PriorityFW();
    private final Http2PushPromiseFW http2PushPromiseRO = new Http2PushPromiseFW();

    private final Http2PrefaceFW.Builder http2PrefaceRW = new Http2PrefaceFW.Builder();
    private final Http2SettingsFW.Builder http2SettingsRW = new Http2SettingsFW.Builder();
    private final Http2GoawayFW.Builder http2GoawayRW = new Http2GoawayFW.Builder();
    private final Http2PingFW.Builder http2PingRW = new Http2PingFW.Builder();
    private final Http2DataFW.Builder http2DataRW = new Http2DataFW.Builder();
    private final Http2HeadersFW.Builder http2HeadersRW = new Http2HeadersFW.Builder();
    private final Http2WindowUpdateFW.Builder http2WindowUpdateRW = new Http2WindowUpdateFW.Builder();
    private final Http2RstStreamFW.Builder http2RstStreamRW = new Http2RstStreamFW.Builder();

    private final HttpClientDecoder decodeHttp2Settings = this::decodeHttp2Settings;
    private final HttpClientDecoder decodeHttp2FrameType = this::decodeHttp2FrameType;
    private final HttpClientDecoder decodeHttp2Ping = this::decodeHttp2Ping;
    private final HttpClientDecoder decodeHttp2Goaway = this::decodeHttp2Goaway;
    private final HttpClientDecoder decodeHttp2WindowUpdate = this::decodeHttp2WindowUpdate;
    private final HttpClientDecoder decodeHttp2Headers = this::decodeHttp2Headers;
    private final HttpClientDecoder decodeHttp2Continuation = this::decodeHttp2Continuation;
    private final HttpClientDecoder decodeHttp2Data = this::decodeHttp2Data;
    private final HttpClientDecoder decodeHttp2DataPayload = this::decodeHttp2DataPayload;
    private final HttpClientDecoder decodeHttp2DataPadding = this::decodeHttp2DataPadding;
    private final HttpClientDecoder decodeHttp2PushPromise = this::decodeHttp2PusPromise;
    private final HttpClientDecoder decodeHttp2Priority = this::decodeHttp2Priority;
    private final HttpClientDecoder decodeHttp2RstStream = this::decodeHttp2RstStream;
    private final HttpClientDecoder decodeHttp2IgnoreOne = this::decodeHttp2IgnoreOne;
    private final HttpClientDecoder decodeHttp2IgnoreAll = this::decodeHttp2IgnoreAll;

    private final Http2HeadersEncoder headersEncoder = new Http2HeadersEncoder();
    private final Http2HeadersDecoder headersDecoder = new Http2HeadersDecoder();
    private final HpackHeaderBlockFW headerBlockRO = new HpackHeaderBlockFW();
    private final MutableInteger payloadRemaining = new MutableInteger(0);

    private final MutableDirectBufferEx modelBuffer;
    private final MutableDirectBufferEx modelBeginExBuffer;
    private final MutableBoolean modelValid = new MutableBoolean();

    private final EnumMap<Http2FrameType, HttpClientDecoder> decodersByFrameType;
    {
        final EnumMap<Http2FrameType, HttpClientDecoder> decodersByFrameType = new EnumMap<>(Http2FrameType.class);
        decodersByFrameType.put(Http2FrameType.SETTINGS, decodeHttp2Settings);
        decodersByFrameType.put(Http2FrameType.PING, decodeHttp2Ping);
        decodersByFrameType.put(Http2FrameType.GO_AWAY, decodeHttp2Goaway);
        decodersByFrameType.put(Http2FrameType.WINDOW_UPDATE, decodeHttp2WindowUpdate);
        decodersByFrameType.put(Http2FrameType.HEADERS, decodeHttp2Headers);
        decodersByFrameType.put(Http2FrameType.CONTINUATION, decodeHttp2Continuation);
        decodersByFrameType.put(Http2FrameType.DATA, decodeHttp2Data);
        decodersByFrameType.put(Http2FrameType.PUSH_PROMISE, decodeHttp2PushPromise);
        decodersByFrameType.put(Http2FrameType.PRIORITY, decodeHttp2Priority);
        decodersByFrameType.put(Http2FrameType.RST_STREAM, decodeHttp2RstStream);
        this.decodersByFrameType = decodersByFrameType;
    }

    private final Map<String8FW, String16FW> headersMap;
    private final HttpRequestHeaders requestHeaders = new HttpRequestHeaders();
    private final Function<String, String> requestHeaderLookup = requestHeaders::get;
    private final List<String8FW> pooledNames = new ArrayList<>();
    private final List<String16FW> pooledValues = new ArrayList<>();
    private int pooledNameCursor;
    private int pooledValueCursor;
    private final String16FW h2cSettingsPayload;
    private final HttpConfiguration config;
    private final int connectionWindow;
    private final int connectionWindowLowMark;
    private final EngineContext context;
    private final boolean verbose;
    private final Http2Settings initialSettings;
    private final MutableDirectBufferEx frameBuffer;
    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx codecBuffer;
    private final BufferPool bufferPool;
    private final BufferPool headersPool;
    private final BufferPool eventPool;
    private final MutableDirectBufferEx extBuffer;
    private final MutableDirectBufferEx eventLineBuffer;
    private final BindingHandler streamFactory;
    private final LongUnaryOperator supplyInitialId;
    private final LongUnaryOperator supplyReplyId;
    private final LongUnaryOperator supplyPromiseId;
    private final LongFunction<MessageConsumer> supplySender;
    private final LongSupplier supplyTraceId;
    private final Clock clock;
    private final HttpEventContext event;
    private final HttpCircuitTable circuits;
    private final LongSupplier supplyBudgetId;
    private final MessageConsumer droppedHandler;
    private final Long2ObjectHashMap<HttpClientPool> clientPools;
    private final Long2ObjectHashMap<HttpBindingConfig> bindings;
    private final Matcher responseLine;
    private final Matcher versionPart;
    private final Matcher headerLine;
    private final MutableDirectBufferEx decodedNameBuffer = new UnsafeBufferEx(new byte[256]);
    private DirectBufferEx decodedValueBuffer;
    private int decodedValueOffset;
    private int decodedValueLength;
    private int decodedNameLength;
    private final Consumer<HttpHeaderFW.Builder> decodedStatusItem =
        h -> h.name(HEADER_STATUS).value(decodedValueBuffer, decodedValueOffset, decodedValueLength);
    private final Consumer<HttpHeaderFW.Builder> decodedHeaderItem =
        h -> h.name(decodedNameBuffer, 0, decodedNameLength).value(decodedValueBuffer, decodedValueOffset, decodedValueLength);
    private final Matcher connectionClose;
    private final Matcher authorityPart;
    private final int httpTypeId;
    private final int proxyTypeId;
    private final int encodeMax;
    private final int decodeMax;
    private final int maximumRequestQueueSize;
    private final int maximumConnectionsPerOrigin;
    private final int maximumPushPromiseListSize;

    public HttpClientFactory(
        HttpConfiguration config,
        EngineContext context)
    {
        this.context = context;
        this.config = config;
        this.connectionWindow = config.connectionWindow();
        this.connectionWindowLowMark = connectionWindow >> 1;
        this.proxyTypeId = context.supplyTypeId("proxy");
        this.writeBuffer = context.writeBuffer();
        this.codecBuffer = context.writeBuffer("codec");
        this.frameBuffer = context.writeBuffer("frame");
        this.extBuffer = context.writeBuffer("extension");
        this.eventLineBuffer = context.writeBuffer("eventLine");
        this.modelBuffer = context.writeBuffer("model");
        this.modelBeginExBuffer = context.writeBuffer("modelBeginEx");
        this.bufferPool = context.bufferPool();
        this.headersPool = bufferPool.duplicate();
        this.eventPool = bufferPool.duplicate();
        this.initialSettings = new Http2Settings(config, headersPool);
        this.streamFactory = context.streamFactory();
        this.supplyInitialId = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.supplyPromiseId = context::supplyPromiseId;
        this.supplySender = context::supplySender;
        this.supplyTraceId = context::supplyTraceId;
        this.clock = context.clock();
        this.event = new HttpEventContext(context);
        this.circuits = new HttpCircuitTable(config.clientBreakerCircuitsMaximum(), config.clientBreakerFailureThreshold(),
            config.clientBreakerCooldown().toMillis(), config.clientBreakerRetryAfterMaximum().toMillis(),
            this::onCircuitTransition);
        this.supplyBudgetId = context::supplyBudgetId;
        this.droppedHandler = context.droppedFrameHandler();
        this.httpTypeId = context.supplyTypeId(HttpBinding.NAME);
        this.bindings = new Long2ObjectHashMap<>();
        this.headersMap = new LinkedHashMap<>();
        this.responseLine = RESPONSE_LINE_PATTERN.matcher("");
        this.headerLine = HEADER_LINE_PATTERN.matcher("");
        this.versionPart = VERSION_PATTERN.matcher("");
        this.connectionClose = CONNECTION_CLOSE_PATTERN.matcher("");
        this.authorityPart = AUTHORITY_PATTERN.matcher("");
        this.maximumRequestQueueSize = bufferPool.slotCapacity();

        this.clientPools = new Long2ObjectHashMap<>();
        this.maximumConnectionsPerOrigin = config.maximumConnectionsPerOrigin();
        this.maximumPushPromiseListSize = config.maxPushPromiseListSize();
        this.decodeMax = bufferPool.slotCapacity();
        this.encodeMax = bufferPool.slotCapacity();
        this.verbose = config.verbose();

        final byte[] settingsPayload = new byte[12];
        http2SettingsRW.wrap(frameBuffer, 0, frameBuffer.capacity())
                .maxConcurrentStreams(initialSettings.maxConcurrentStreams)
                .initialWindowSize(initialSettings.initialWindowSize);
        frameBuffer.getBytes(9, settingsPayload);

        this.h2cSettingsPayload = new String16FW(Base64.getUrlEncoder().encodeToString(settingsPayload));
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
        HttpBindingConfig httpBinding = new HttpBindingConfig(context, binding, modelBuffer);
        bindings.put(binding.id, httpBinding);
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
        MessageConsumer application)
    {
        final BeginFW begin = beginRO.wrap(buffer, index, index + length);
        final long bindingId = begin.routedId();
        final long authorization = begin.authorization();
        final HttpBeginExFW beginEx = begin.extension().get(beginExRO::tryWrap);

        final HttpBindingConfig binding = bindings.get(bindingId);

        HttpRouteConfig route = null;

        if (binding != null)
        {
            if (beginEx != null)
            {
                requestHeaders.reset(beginEx.headers());
            }

            route = binding.resolve(authorization, beginEx != null ? requestHeaderLookup : EMPTY_HEADERS::get);
        }

        MessageConsumer newStream = null;

        if (route != null)
        {
            final long circuitId = begin.circuitId();
            final long probe = circuitId != 0L
                ? circuits.admit(begin.traceId(), bindingId, begin.originId(), circuitId, clock.millis())
                : HttpCircuitTable.ADMIT;

            if (probe == HttpCircuitTable.REJECT)
            {
                newStream = rejectWithReset(application, begin);
            }
            else
            {
                final long resolvedId = route.id;
                final Map<String8FW, String16FW> overrides =
                    binding.overrides != null ? binding.overrides : EMPTY_OVERRIDES;

                // TODO: store client pools on HttpBindingConfig ?
                final HttpClientPool clientPool =
                        clientPools.computeIfAbsent(resolvedId, r -> new HttpClientPool(bindingId, r));
                newStream = clientPool.newStream(begin, application, overrides, binding.versions(), probe);
            }
        }

        return newStream;
    }

    private MessageConsumer rejectWithReset(
        MessageConsumer sender,
        BeginFW begin)
    {
        doReset(sender, begin.originId(), begin.routedId(), begin.streamId(), begin.sequence(), begin.acknowledge(),
            StreamState.closeInitial(0), begin.maximum(), begin.traceId(), begin.authorization());

        // ignore DATA, FLUSH, END, ABORT
        return (t, b, i, l) -> {};
    }

    private boolean isRequestValid(
        Map<String8FW, String16FW> headers)
    {
        invalidHeaderCount.value = 0;
        headers.forEach(this::validateHeader);
        return invalidHeaderCount.value == 0;
    }

    private void validateHeader(
        String8FW name,
        String16FW value)
    {
        final DirectBufferEx nameBuffer = name.value();
        final DirectBufferEx valueBuffer = value.value();

        final boolean valid;
        if (nameBuffer.capacity() > 0 && nameBuffer.getByte(0) == COLON_BYTE)
        {
            valid = HEADER_METHOD.equals(name) ? HttpUtil.isTokenValid(valueBuffer) :
                HEADER_PATH.equals(name) || HEADER_AUTHORITY.equals(name) ? HttpUtil.isTargetValid(valueBuffer) :
                true;
        }
        else
        {
            valid = HttpUtil.isTokenValid(nameBuffer) && HttpUtil.isLineSafe(valueBuffer) &&
                (!HEADER_CONTENT_LENGTH.equals(name) || HttpUtil.parseLength(valueBuffer, Integer.MAX_VALUE) != -1L);
        }

        if (!valid)
        {
            invalidHeaderCount.value++;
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

        MessageConsumer receiver =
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
        Consumer<OctetsFW.Builder> extension)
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
                .extension(extension)
                .build();

        receiver.accept(flush.typeId(), flush.buffer(), flush.offset(), flush.sizeof());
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
                .extension(extension)
                .build();

        receiver.accept(flush.typeId(), flush.buffer(), flush.offset(), flush.sizeof());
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
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int index,
        int length,
        Flyweight extension)
    {
        doData(receiver, originId, routedId, streamId, sequence, acknowledge, state, maximum,
            traceId, authorization, budgetId, COMPLETE, reserved, buffer, index, length, extension);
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
        long budgetId,
        int flags,
        int reserved,
        DirectBufferEx buffer,
        int index,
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

        final DataFW data = (buffer != null ? builder.payload(buffer, index, length) : builder.payload((OctetsFW) null))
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
        long authorization,
        Flyweight extension)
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
        long authorization,
        Flyweight extension)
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
                .extension(extension.buffer(), extension.offset(), extension.sizeof())
                .build();

        receiver.accept(abort.typeId(), abort.buffer(), abort.offset(), abort.sizeof());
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
        long authorization)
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

    private int decodeHttp11Headers(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;

        final int endOfHeadersAt = limitOfBytes(buffer, offset, limit, CRLFCRLF_BYTES);

        decode:
        if (endOfHeadersAt != -1)
        {
            final HttpBeginExFW.Builder httpBeginEx = beginExRW
                    .wrap(codecBuffer, 0, codecBuffer.capacity())
                    .typeId(httpTypeId);

            final int endOfStartAt = limitOfBytes(buffer, offset, limit, CRLF_BYTES);

            if (endOfStartAt != -1)
            {
                final boolean statusDecoded = decodeStartLineAscii(buffer, offset, endOfStartAt, httpBeginEx);
                final String status = statusDecoded ? null : decodeHttp1StartLine(buffer, offset, endOfStartAt);
                if (!statusDecoded && status == null)
                {
                    client.decoder = decodeHttp11Ignore;
                    break decode;
                }

                final boolean switching = statusDecoded
                    ? decodedValueLength == SWITCHING_PROTOCOLS_BYTES.length &&
                        equalsBytes(buffer, decodedValueOffset, SWITCHING_PROTOCOLS_BYTES)
                    : "101".equals(status);

                if (!statusDecoded)
                {
                    httpBeginEx.headersItem(h -> h.name(HEADER_STATUS).value(status));
                }

                client.decoder = decodeHttp11HeadersOnly;

                final int endOfHeaderLinesAt = endOfHeadersAt - CRLF_BYTES.length;
                int startOfLineAt = endOfStartAt;
                for (int endOfLineAt = limitOfBytes(buffer, startOfLineAt, endOfHeaderLinesAt, CRLF_BYTES);
                        endOfLineAt != -1;
                        startOfLineAt = endOfLineAt,
                        endOfLineAt = limitOfBytes(
                            buffer, startOfLineAt, endOfHeaderLinesAt, CRLF_BYTES))
                {
                    if (decodeHeaderLineAscii(client, buffer, startOfLineAt, endOfLineAt, httpBeginEx))
                    {
                        continue;
                    }

                    final AsciiSequenceView ascii = asciiRO
                        .wrap(buffer, startOfLineAt, endOfLineAt - startOfLineAt);
                    if (!headerLine.reset(ascii).matches())
                    {
                        client.decoder = decodeHttp11Ignore;
                        break decode;
                    }

                    final String name = headerLine.group("name").toLowerCase();
                    final String value = headerLine.group("value");

                    switch (name)
                    {
                    case "content-length":
                        assert client.decoder == decodeHttp11HeadersOnly;
                        final int contentLength = (int) HttpUtil.parseLength(value, Integer.MAX_VALUE);
                        if (contentLength < 0)
                        {
                            client.onDecodeHttp11HeadersInvalid(traceId, authorization);
                            break decode;
                        }

                        if (contentLength > 0)
                        {
                            client.decodableContentLength = contentLength;
                            client.contentLength = contentLength;
                            client.decoder = decodeHttp11Content;
                        }
                        break;

                    case "transfer-encoding":
                        assert client.decoder == decodeHttp11HeadersOnly;
                        if ("chunked".equals(value))
                        {
                            client.decoder = decodeHttp11ChunkHeader;
                        }
                        // skip header
                        continue;

                    case "upgrade":
                        assert client.decoder == decodeHttp11HeadersOnly;
                        if (switching)
                        {
                            if (!value.equals(client.protocolUpgrade))
                            {
                                client.decoder = decodeHttp11Ignore;
                                break decode;
                            }

                            if (client.encoder == HttpEncoder.H2C)
                            {
                                client.onUpgradedToHttp2(traceId, authorization);
                            }
                            else
                            {
                                client.decoder = decodeHttp11Upgraded;
                            }
                        }
                        break;
                    }

                    httpBeginEx.headersItem(h -> h.name(name).value(value));
                }

                if (client.encoder == HttpEncoder.H2C)
                {
                    client.encoder = HttpEncoder.HTTP_1_1;
                }

                if (client.encoder == HttpEncoder.HTTP_1_1)
                {
                    client.onDecodeHttp11Headers(traceId, authorization, httpBeginEx.build());
                }

                progress = endOfHeadersAt;
            }
        }
        else if (limit - offset >= decodeMax)
        {
            client.decoder = decodeHttp11Ignore;
        }

        return progress;
    }

    private boolean decodeStartLineAscii(
        DirectBufferEx buffer,
        int offset,
        int limit,
        HttpBeginExFW.Builder httpBeginEx)
    {
        final int endOfReasonAt = limit - CRLF_BYTES.length;
        final int versionLimit = offset + HTTP_1_PREFIX_BYTES.length + 1;

        boolean decoded = limit - offset < decodeMax &&
            versionLimit < endOfReasonAt &&
            equalsBytes(buffer, offset, HTTP_1_PREFIX_BYTES) &&
            isDigit(buffer.getByte(versionLimit - 1));

        if (decoded)
        {
            final int statusAt = skipBlanks(buffer, versionLimit, endOfReasonAt);
            int statusLimit = statusAt;
            while (statusLimit < endOfReasonAt && isDigit(buffer.getByte(statusLimit)))
            {
                statusLimit++;
            }

            final int reasonAt = skipBlanks(buffer, statusLimit, endOfReasonAt);

            decoded = statusAt > versionLimit &&
                statusLimit > statusAt &&
                reasonAt > statusLimit &&
                isLineText(buffer, reasonAt, endOfReasonAt);

            if (decoded)
            {
                decodedValueBuffer = buffer;
                decodedValueOffset = statusAt;
                decodedValueLength = statusLimit - statusAt;
                httpBeginEx.headersItem(decodedStatusItem);
            }
        }

        return decoded;
    }

    private boolean decodeHeaderLineAscii(
        HttpClient client,
        DirectBufferEx buffer,
        int startOfLineAt,
        int endOfLineAt,
        HttpBeginExFW.Builder httpBeginEx)
    {
        final int endOfValueAt = endOfLineAt - CRLF_BYTES.length;

        int nameLength = 0;
        int progress = startOfLineAt;
        while (progress < endOfValueAt &&
               nameLength < decodedNameBuffer.capacity() &&
               isHeaderNameByte(buffer.getByte(progress)))
        {
            final byte octet = buffer.getByte(progress++);
            decodedNameBuffer.putByte(nameLength++, octet >= 'A' && octet <= 'Z' ? (byte) (octet + 32) : octet);
        }

        boolean decoded = nameLength > 0 && progress < endOfValueAt && buffer.getByte(progress) == COLON_BYTE;

        if (decoded)
        {
            progress = skipBlanks(buffer, progress + 1, endOfValueAt);

            decodedValueBuffer = buffer;
            decodedValueOffset = progress;
            decodedValueLength = endOfValueAt - progress;
            decodedNameLength = nameLength;

            decoded = isLineText(buffer, progress, endOfValueAt) && !nameEquals(UPGRADE_NAME_BYTES);
        }

        if (decoded)
        {
            if (nameEquals(CONTENT_LENGTH_NAME_BYTES))
            {
                decoded = decodedValueLength > 0 && decodedValueLength <= MAX_DECIMAL_DIGITS &&
                    isDigits(buffer, progress, endOfValueAt);

                if (decoded)
                {
                    final int contentLength = parseDecimal(buffer, progress, endOfValueAt);
                    if (contentLength > 0)
                    {
                        client.decodableContentLength = contentLength;
                        client.contentLength = contentLength;
                        client.decoder = decodeHttp11Content;
                    }
                    httpBeginEx.headersItem(decodedHeaderItem);
                }
            }
            else if (nameEquals(TRANSFER_ENCODING_NAME_BYTES))
            {
                if (decodedValueLength == CHUNKED_BYTES.length && equalsBytes(buffer, progress, CHUNKED_BYTES))
                {
                    client.decoder = decodeHttp11ChunkHeader;
                }
            }
            else
            {
                httpBeginEx.headersItem(decodedHeaderItem);
            }
        }

        return decoded;
    }

    private int skipBlanks(
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;
        while (progress < limit && isBlank(buffer.getByte(progress)))
        {
            progress++;
        }
        return progress;
    }

    private boolean nameEquals(
        byte[] expected)
    {
        return decodedNameLength == expected.length && equalsBytes(decodedNameBuffer, 0, expected);
    }

    private static boolean equalsBytes(
        DirectBufferEx buffer,
        int offset,
        byte[] expected)
    {
        boolean equals = true;
        for (int index = 0; equals && index < expected.length; index++)
        {
            equals = buffer.getByte(offset + index) == expected[index];
        }
        return equals;
    }

    private static int parseDecimal(
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int value = 0;
        for (int index = offset; index < limit; index++)
        {
            value = value * 10 + buffer.getByte(index) - ZERO_BYTE;
        }
        return value;
    }

    private static boolean isDigits(
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        boolean digits = true;
        for (int index = offset; digits && index < limit; index++)
        {
            digits = isDigit(buffer.getByte(index));
        }
        return digits;
    }

    private static boolean isLineText(
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        boolean valid = true;
        for (int index = offset; valid && index < limit; index++)
        {
            final byte octet = buffer.getByte(index);
            valid = octet >= 0 && octet != '\r' && octet != '\n';
        }
        return valid;
    }

    private static boolean isDigit(
        byte octet)
    {
        return octet >= '0' && octet <= '9';
    }

    private static boolean isBlank(
        byte octet)
    {
        return octet == SPACE_BYTE || octet == TAB_BYTE || octet == VERTICAL_TAB_BYTE || octet == FORM_FEED_BYTE;
    }

    private static boolean isHeaderNameByte(
        byte octet)
    {
        return octet > SPACE_BYTE && octet < DELETE_BYTE && octet != COLON_BYTE;
    }

    private String decodeHttp1StartLine(
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final CharSequence startLine = new AsciiSequenceView(buffer, offset, limit - offset);

        return startLine.length() < decodeMax &&
                responseLine.reset(startLine).matches() &&
                versionPart.reset(responseLine.group("version")).matches() ? responseLine.group("status") : null;
    }

    private int decodeHttp11HeadersOnly(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        client.onDecodeHttp11HeadersOnly(traceId, authorization, EMPTY_OCTETS);
        client.decoder = decodeHttp11EmptyLines;
        return offset;
    }

    private int decodeHttp11ChunkHeader(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;

        final int chunkHeaderLimit = limitOfBytes(buffer, offset, limit, CRLF_BYTES);
        if (chunkHeaderLimit != -1)
        {
            final int semicolonAt = limitOfBytes(buffer, offset, chunkHeaderLimit, SEMICOLON_BYTES);
            final int chunkSizeLimit = semicolonAt == -1 ? chunkHeaderLimit - 2 : semicolonAt - 1;
            final int chunkSizeLength = chunkSizeLimit - offset;

            try
            {
                final int chunkSize = HttpUtil.parseHex(buffer, offset, chunkSizeLength);
                client.decodableChunkSize = chunkSize != -1
                    ? chunkSize
                    : Integer.parseInt(new AsciiSequenceView(buffer, offset, chunkSizeLength), 0, chunkSizeLength, 16);
                client.decoder = client.decodableChunkSize != 0 ? decodeHttp11ChunkBody : decodeHttp11Trailers;
                progress = chunkHeaderLimit;
            }
            catch (NumberFormatException ex)
            {
                client.decoder = decodeHttp11Ignore;
            }
        }

        return progress;
    }

    private int decodeHttp11ChunkBody(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final int decodableBytes = Math.min(limit - offset, client.decodableChunkSize);

        int progress = offset;
        if (decodableBytes > 0)
        {
            progress = client.onDecodeHttp11Body(traceId, authorization, budgetId, COMPLETE,
                                           buffer, offset, offset + decodableBytes, EMPTY_OCTETS);
            client.decodableChunkSize -= progress - offset;

            if (client.decodableChunkSize == 0)
            {
                client.decoder = decodeHttp11ChunkEnd;
            }
        }

        return progress;
    }

    private int decodeHttp11ChunkEnd(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;
        if (limit - progress >= 2)
        {
            if (buffer.getByte(offset) != '\r' ||
                buffer.getByte(offset + 1) != '\n')
            {
                client.decoder = decodeHttp11Ignore;
            }
            else
            {
                client.decoder = decodeHttp11ChunkHeader;
                progress += 2;
            }
        }
        return progress;
    }

    private int decodeHttp11Content(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final int length = Math.min(limit - offset, client.decodableContentLength);

        int progress = offset;
        if (length > 0)
        {
            int flags = 0;
            if (client.decodableContentLength == client.contentLength)
            {
                flags = INIT;
            }
            if (client.decodableContentLength == length)
            {
                flags = fin(flags);
            }

            progress = client.onDecodeHttp11Body(traceId, authorization, budgetId, flags,
                buffer, offset, offset + length, EMPTY_OCTETS);
            assert progress <= limit;
            client.decodableContentLength -= progress - offset;
        }

        assert client.decodableContentLength >= 0;

        if (client.decodableContentLength == 0)
        {
            client.onDecodeHttp2Trailers(traceId, authorization, EMPTY_OCTETS);
            client.decoder = decodeHttp11EmptyLines;
        }

        return progress;
    }

    private int decodeHttp11Trailers(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;

        final int endOfTrailersAt = limitOfBytes(buffer, offset, limit, CRLFCRLF_BYTES);
        if (endOfTrailersAt != -1)
        {
            // TODO
            final HttpEndExFW httpEndEx = endExRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                                                 .typeId(httpTypeId)
                                                 .build();

            client.onDecodeHttp2Trailers(traceId, authorization, httpEndEx);
            progress = endOfTrailersAt;
            client.decoder = decodeHttp11EmptyLines;
        }
        else if (buffer.getByte(offset) == '\r' &&
            buffer.getByte(offset + 1) == '\n')
        {
            client.onDecodeHttp2Trailers(traceId, authorization, EMPTY_OCTETS);
            progress += 2;
            client.decoder = decodeHttp11EmptyLines;
        }

        return progress;
    }

    private int decodeHttp11EmptyLines(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;
        if (limit - progress >= 2)
        {
            if (buffer.getByte(offset) == '\r' &&
                buffer.getByte(offset + 1) == '\n')
            {
                progress += 2;
            }
            else
            {
                client.decoder = decodeHttp11Headers;
            }
        }
        return progress;
    }

    private int decodeHttp11Ignore(
            HttpClient client,
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            DirectBufferEx buffer,
            int offset,
            int limit)
    {
        client.doNetworkWindow(traceId, budgetId, 0, 0);
        return limit;
    }

    private int decodeHttp11Upgraded(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return client.onDecodeHttp11Body(traceId, authorization, budgetId, COMPLETE, buffer, offset, limit, EMPTY_OCTETS);
    }

    private static int http2FramePadding(
        final int dataLength,
        final int maxFrameSize)
    {
        final int frameCount = dataLength / maxFrameSize + (dataLength % maxFrameSize != 0 ? 1 : 0);

        return frameCount * Http2FrameInfoFW.SIZE_OF_FRAME; // assumes H2 DATA not PADDED
    }

    @FunctionalInterface
    private interface HttpClientDecoder
    {
        int decode(
            HttpClient client,
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            DirectBufferEx buffer,
            int offset,
            int limit);
    }

    private enum HttpEncoder
    {
        HTTP_1_1
        {
            @Override
            public void doEncodeRequestHeaders(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization,
                long budgetId,
                Array32FW<HttpHeaderFW> headers,
                Map<String8FW, String16FW> overrides)
            {
                client.doEncodeHttp11Headers(traceId, authorization, budgetId, headers, overrides);
            }

            @Override
            public void doEncodeRequestData(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization,
                int flags,
                long budgetId,
                int reserved,
                int length,
                OctetsFW payload)
            {
                client.doEncodeHttp1Body(exchange, traceId, authorization, flags, budgetId, reserved, length, payload);
            }

            @Override
            public void doEncodeRequestEnd(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization,
                long budgetId, Array32FW<HttpHeaderFW> trailers)
            {
                client.doEncodeHttp1Trailers(exchange, traceId, authorization, 0L, trailers);
            }

            @Override
            public void doEncodeRequestAbort(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization)
            {
                client.doNetworkAbort(traceId, authorization);
                client.doNetworkReset(traceId, authorization);
                exchange.doResponseAbort(traceId, authorization, EMPTY_OCTETS);
            }

            @Override
            public void doEncodeResponseReset(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization)
            {
                client.cleanupNetwork(traceId, authorization);
            }

            @Override
            public void onNetworkWindow(
                HttpClient client,
                long traceId,
                long authorization,
                long budgetId,
                long acknowledge,
                int maximum,
                int padding)
            {
                client.onHttp11NetworkWindow(traceId, authorization, budgetId, acknowledge, maximum, padding);
            }

            @Override
            public void onApplicationBegin(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization)
            {
                exchange.doRequestWindow(traceId);
            }

            @Override
            public void onApplicationWindow(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization)
            {
                //NOOP
            }
        },
        HTTP_2
        {
            @Override
            public void doEncodeRequestHeaders(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization,
                long budgetId,
                Array32FW<HttpHeaderFW> headers,
                Map<String8FW, String16FW> overrides)
            {
                client.doEncodeHttp2Headers(exchange, traceId, authorization, headers, overrides);
            }

            @Override
            public void doEncodeRequestData(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization,
                int flags,
                long budgetId,
                int reserved,
                int length,
                OctetsFW payload)
            {
                client.doEncodeHttp2Payload(exchange, traceId, authorization, reserved, length, payload);
            }

            @Override
            public void doEncodeRequestEnd(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization,
                long budgetId,
                Array32FW<HttpHeaderFW> trailers)
            {
                if (exchange.requestContentLength != exchange.requestContentObserved &&
                    exchange.requestContentLength != NO_CONTENT_LENGTH)
                {
                    client.doEncodeHttp2RstStream(traceId, exchange.streamId, Http2ErrorCode.NO_ERROR);
                    exchange.cleanup(traceId, authorization);
                }
                else if (exchange.requestContentLength == NO_CONTENT_LENGTH)
                {
                    client.doEncodeHttp2Trailers(exchange, traceId, authorization, trailers);
                }
            }

            @Override
            public void doEncodeRequestAbort(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization)
            {
                client.doEncodeHttp2RstStream(traceId, exchange.streamId, Http2ErrorCode.NO_ERROR);
                exchange.cleanup(traceId, authorization);
            }

            @Override
            public void doEncodeResponseReset(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization)
            {
                client.doEncodeHttp2RstStream(traceId, exchange.streamId, Http2ErrorCode.NO_ERROR);
                exchange.cleanup(traceId, authorization);
            }

            @Override
            public void onNetworkWindow(
                HttpClient client,
                long traceId,
                long authorization,
                long budgetId,
                long acknowledge,
                int maximum,
                int padding)
            {
                client.onHttp2NetworkWindow(traceId, authorization, budgetId, acknowledge, maximum, padding);
            }

            @Override
            public void onApplicationBegin(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization)
            {
                exchange.flushRequestWindow(traceId, 0);
            }

            @Override
            public void onApplicationWindow(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization)
            {
                client.onHttp2ApplicationWindow(exchange, traceId, authorization);
            }
        },
        H2C
        {
            @Override
            public void doEncodeRequestHeaders(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization,
                long budgetId,
                Array32FW<HttpHeaderFW> headers,
                Map<String8FW, String16FW> overrides)
            {
                client.doEncodeH2cHeaders(traceId, authorization, budgetId, headers, overrides);
            }

            @Override
            public void doEncodeRequestData(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization,
                int flags,
                long budgetId,
                int reserved,
                int length,
                OctetsFW payload)
            {
                client.doEncodeHttp1Body(exchange, traceId, authorization, flags, budgetId, reserved, length, payload);
            }

            @Override
            public void doEncodeRequestEnd(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization,
                long budgetId, Array32FW<HttpHeaderFW> trailers)
            {
                client.doEncodeHttp1Trailers(exchange, traceId, authorization, 0L, trailers);
            }

            @Override
            public void doEncodeRequestAbort(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization)
            {
                client.doNetworkAbort(traceId, authorization);
                client.doNetworkReset(traceId, authorization);
                exchange.doResponseAbort(traceId, authorization, EMPTY_OCTETS);
            }

            @Override
            public void doEncodeResponseReset(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization)
            {
                client.cleanupNetwork(traceId, authorization);
            }

            @Override
            public void onNetworkWindow(
                HttpClient client,
                long traceId,
                long authorization,
                long budgetId,
                long acknowledge,
                int maximum,
                int padding)
            {
                client.onHttp11NetworkWindow(traceId, authorization, budgetId, acknowledge, maximum, padding);
            }

            @Override
            public void onApplicationBegin(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization)
            {
                exchange.flushRequestWindow(traceId, 0);
            }

            @Override
            public void onApplicationWindow(
                HttpClient client,
                HttpExchange exchange,
                long traceId,
                long authorization)
            {
                //NOOP
            }
        };

        public abstract void doEncodeRequestHeaders(
            HttpClient client,
            HttpExchange exchange,
            long traceId,
            long authorization,
            long budgetId,
            Array32FW<HttpHeaderFW> headers,
            Map<String8FW, String16FW> overrides);

        public abstract void doEncodeRequestData(
            HttpClient client,
            HttpExchange exchange,
            long traceId,
            long authorization,
            int flags,
            long budgetId,
            int reserved,
            int length,
            OctetsFW payload);

        public abstract void doEncodeRequestEnd(
            HttpClient client,
            HttpExchange exchange,
            long traceId,
            long authorization,
            long budgetId,
            Array32FW<HttpHeaderFW> trailers);

        public abstract void doEncodeRequestAbort(
            HttpClient client,
            HttpExchange exchange,
            long traceId,
            long authorization);

        public abstract void doEncodeResponseReset(
            HttpClient client,
            HttpExchange exchange,
            long traceId,
            long authorization);

        public abstract void onNetworkWindow(
            HttpClient client,
            long traceId,
            long authorization,
            long budgetId,
            long acknowledge,
            int maximum,
            int padding);

        public abstract void onApplicationBegin(
            HttpClient client,
            HttpExchange exchange,
            long traceId,
            long authorization
        );

        public abstract void onApplicationWindow(
            HttpClient client,
            HttpExchange exchange,
            long traceId,
            long authorization
        );
    }

    private int decodeHttp2Settings(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;

        if (limit > offset)
        {
            final Http2SettingsFW http2Settings = http2SettingsRO.wrap(buffer, offset, limit);
            final int streamId = http2Settings.streamId();
            final boolean ack = http2Settings.ack();
            final int length = http2Settings.length();

            Http2ErrorCode error = Http2ErrorCode.NO_ERROR;
            if (ack && length != 0)
            {
                error = Http2ErrorCode.FRAME_SIZE_ERROR;
            }
            else if (streamId != 0)
            {
                error = Http2ErrorCode.PROTOCOL_ERROR;
            }

            if (error != Http2ErrorCode.NO_ERROR)
            {
                client.onDecodeHttp2Error(traceId, authorization, error);
                client.decoder = decodeHttp2IgnoreAll;
            }
            else
            {
                client.onDecodeHttp2Settings(traceId, authorization, http2Settings);
                client.decoder = decodeHttp2FrameType;
                progress = http2Settings.limit();
            }
        }

        return progress;
    }

    private int decodeHttp2IgnoreAll(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return limit;
    }

    private int decodeHttp2FrameType(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final Http2FrameInfoFW http2FrameInfo = http2FrameInfoRO.tryWrap(buffer, offset, limit);

        if (http2FrameInfo != null)
        {
            final int length = http2FrameInfo.length();
            final Http2FrameType type = http2FrameInfo.type();
            final HttpClientDecoder decoder = decodersByFrameType.getOrDefault(type, decodeHttp2IgnoreOne);
            client.decodedStreamId = http2FrameInfo.streamId();
            client.decodedFlags = http2FrameInfo.flags();

            Http2ErrorCode error = Http2ErrorCode.NO_ERROR;

            if (length > client.localSettings.maxFrameSize)
            {
                error = Http2ErrorCode.FRAME_SIZE_ERROR;
            }
            else if (decoder == null || client.continuationStreamId != 0 && decoder != decodeHttp2Continuation)
            {
                error = Http2ErrorCode.PROTOCOL_ERROR;
            }

            if (error != Http2ErrorCode.NO_ERROR)
            {
                client.onDecodeHttp2Error(traceId, authorization, error);
                client.decoder = decodeHttp2IgnoreAll;
            }
            else if (limit - http2FrameInfo.limit() >= length)
            {
                client.decoder = decoder;
            }
        }

        return offset;
    }

    private int decodeHttp2Ping(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;

        final Http2FrameInfoFW http2FrameInfo = http2FrameInfoRO.wrap(buffer, offset, limit);
        final int streamId = http2FrameInfo.streamId();
        final int length = http2FrameInfo.length();

        Http2ErrorCode error = Http2ErrorCode.NO_ERROR;

        if (length != 8)
        {
            error = Http2ErrorCode.FRAME_SIZE_ERROR;
        }
        else if (streamId != 0)
        {
            error = Http2ErrorCode.PROTOCOL_ERROR;
        }

        if (error != Http2ErrorCode.NO_ERROR)
        {
            client.onDecodeHttp2Error(traceId, authorization, error);
            client.decoder = decodeHttp2IgnoreAll;
        }
        else
        {
            final Http2PingFW http2Ping = http2PingRO.wrap(buffer, offset, limit);
            client.onDecodePing(traceId, authorization, http2Ping);
            client.decoder = decodeHttp2FrameType;
            progress = http2Ping.limit();
        }

        return progress;
    }

    private int decodeHttp2Goaway(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;

        final Http2GoawayFW http2Goaway = http2GoawayRO.wrap(buffer, offset, limit);
        final int streamId = http2Goaway.streamId();

        Http2ErrorCode error = Http2ErrorCode.NO_ERROR;
        if (streamId != 0)
        {
            error = Http2ErrorCode.PROTOCOL_ERROR;
        }

        if (error != Http2ErrorCode.NO_ERROR)
        {
            client.onDecodeHttp2Error(traceId, authorization, error);
            client.decoder = decodeHttp2IgnoreAll;
        }
        else
        {
            client.onHttp2DecodeGoaway(traceId, authorization, http2Goaway);
            client.decoder = decodeHttp2IgnoreAll;
            progress = http2Goaway.limit();
        }

        return progress;
    }

    private int decodeHttp2WindowUpdate(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;

        final Http2FrameInfoFW http2FrameInfo = http2FrameInfoRO.wrap(buffer, offset, limit);
        final int length = http2FrameInfo.length();

        Http2ErrorCode error = Http2ErrorCode.NO_ERROR;

        if (length != 4)
        {
            error = Http2ErrorCode.FRAME_SIZE_ERROR;
        }

        if (error == Http2ErrorCode.NO_ERROR)
        {
            final Http2WindowUpdateFW http2WindowUpdate = http2WindowUpdateRO.wrap(buffer, offset, limit);
            final int streamId = http2WindowUpdate.streamId();
            final int size = http2WindowUpdate.size();

            if (streamId == 0)
            {
                if ((long) client.remoteSharedBudget + size > MAX_REMOTE_BUDGET)
                {
                    error = Http2ErrorCode.FLOW_CONTROL_ERROR;
                }
            }
            else
            {
                if (streamId > client.maxClientStreamId || size < 1)
                {
                    error = Http2ErrorCode.PROTOCOL_ERROR;
                }
            }

            if (error == Http2ErrorCode.NO_ERROR)
            {
                client.onDecodeHttp2WindowUpdate(traceId, authorization, http2WindowUpdate);
                client.decoder = decodeHttp2FrameType;
                progress = http2WindowUpdate.limit();
            }
        }

        if (error != Http2ErrorCode.NO_ERROR)
        {
            client.onDecodeHttp2Error(traceId, authorization, error);
            client.decoder = decodeHttp2IgnoreAll;
        }

        return progress;
    }

    private int decodeHttp2Headers(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;

        final Http2HeadersFW http2Headers = http2HeadersRO.wrap(buffer, offset, limit);
        final int streamId = http2Headers.streamId();

        Http2ErrorCode error = Http2ErrorCode.NO_ERROR;

        if (error != Http2ErrorCode.NO_ERROR)
        {
            client.onDecodeHttp2Error(traceId, authorization, error);
            client.decoder = decodeHttp2IgnoreAll;
        }
        else
        {
            if (client.applicationHeadersProcessed.size() < config.maxConcurrentApplicationHeaders())
            {
                final HttpExchange exchange = client.exchanges.get(streamId);
                if (exchange != null && StreamState.replyOpening(exchange.state))
                {
                    client.onDecodeHttp2Trailers(traceId, authorization, http2Headers);
                }
                else
                {
                    client.onDecodeHttp2Headers(traceId, authorization, http2Headers);
                }
                client.decoder = decodeHttp2FrameType;
                progress = http2Headers.limit();
            }
        }

        return progress;
    }

    private int decodeHttp2Continuation(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;

        final Http2ContinuationFW http2Continuation = http2ContinuationRO.wrap(buffer, offset, limit);
        final int streamId = http2Continuation.streamId();
        final int length = http2Continuation.length();

        Http2ErrorCode error = Http2ErrorCode.NO_ERROR;

        if ((streamId & 0x01) != 0x01 ||
                streamId != client.continuationStreamId)
        {
            error = Http2ErrorCode.PROTOCOL_ERROR;
        }

        if (client.headersSlotOffset + length > headersPool.slotCapacity())
        {
            // TODO: decoded header list size check, recoverable error instead
            error = Http2ErrorCode.PROTOCOL_ERROR;
        }

        if (error != Http2ErrorCode.NO_ERROR)
        {
            client.onDecodeHttp2Error(traceId, authorization, error);
            client.decoder = decodeHttp2IgnoreAll;
        }
        else
        {
            client.onDecodeHttp2Continuation(traceId, authorization, http2Continuation);
            client.decoder = decodeHttp2FrameType;
            progress = http2Continuation.limit();
        }

        return progress;
    }

    private int decodeHttp2Data(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;

        final int length = limit - progress;

        if (length != 0)
        {
            Http2ErrorCode error = Http2ErrorCode.NO_ERROR;
            Http2DataFW http2Data = http2DataRO.wrap(buffer, offset, limit);

            if (http2Data.dataLength() < 0)
            {
                error = Http2ErrorCode.PROTOCOL_ERROR;
            }

            if (error != Http2ErrorCode.NO_ERROR)
            {
                client.onDecodeHttp2Error(traceId, authorization, error);
                client.decoder = decodeHttp2IgnoreAll;
            }
            else
            {
                client.localSharedBudget -= http2Data.length();
                if (client.localSharedBudget < connectionWindowLowMark)
                {
                    client.doEncodeHttp2ConnectionWindow(traceId, authorization);
                }

                client.onDecodeHttp2DataPadding(traceId, authorization, http2Data);

                client.decodableDataBytes = http2Data.dataLength();
                client.decodablePaddingBytes = http2Data.paddingLength();
                progress = http2Data.dataOffset();

                client.decoder = decodeHttp2DataPayload;
            }
        }

        return progress;
    }

    private int decodeHttp2DataPayload(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;

        final int available = limit - progress;
        final int decodableMax = Math.min(client.decodableDataBytes, bufferPool.slotCapacity());
        final int length = Math.min(available, decodableMax);

        if (available >= decodableMax)
        {
            payloadRO.wrap(buffer, progress, length);
            final int deferred = client.decodableDataBytes - length;

            final int decodedPayload = client.onDecodeHttp2Data(
                    traceId,
                    authorization,
                    client.decodedStreamId,
                    client.decodedFlags,
                    deferred,
                    payloadRO);
            client.decodableDataBytes -= decodedPayload;
            progress += decodedPayload;
        }

        if (client.decodableDataBytes == 0)
        {
            client.decoder = client.decodablePaddingBytes > 0 ? decodeHttp2DataPadding : decodeHttp2FrameType;
        }

        return progress;
    }

    private int decodeHttp2DataPadding(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final int skipped = Math.min(limit - offset, client.decodablePaddingBytes);

        client.decodablePaddingBytes -= skipped;

        if (client.decodablePaddingBytes == 0)
        {
            client.decoder = decodeHttp2FrameType;
        }

        return offset + skipped;
    }

    private int decodeHttp2PusPromise(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;

        final Http2PushPromiseFW http2PushPromise = http2PushPromiseRO.wrap(buffer, offset, limit);
        final int streamId = http2PushPromise.streamId();

        Http2ErrorCode error = Http2ErrorCode.NO_ERROR;

        if ((streamId & 0x01) != 0x01)
        {
            error = Http2ErrorCode.PROTOCOL_ERROR;
        }

        if (error != Http2ErrorCode.NO_ERROR)
        {
            client.onDecodeHttp2Error(traceId, authorization, error);
            client.decoder = decodeHttp2IgnoreAll;
        }
        else
        {
            if (client.applicationHeadersProcessed.size() < config.maxConcurrentApplicationHeaders())
            {
                client.onDecodeHttp2PushPromise(traceId, authorization, http2PushPromise);
                client.decoder = decodeHttp2FrameType;
                progress = http2PushPromise.limit();
            }
        }

        return progress;
    }

    private int decodeHttp2Priority(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;

        final Http2FrameInfoFW http2FrameInfo = http2FrameInfoRO.wrap(buffer, offset, limit);
        final int streamId = http2FrameInfo.streamId();
        final int length = http2FrameInfo.length();

        Http2ErrorCode error = Http2ErrorCode.NO_ERROR;

        if (length != 5)
        {
            error = Http2ErrorCode.FRAME_SIZE_ERROR;
        }
        else if (streamId == 0)
        {
            error = Http2ErrorCode.PROTOCOL_ERROR;
        }

        if (error != Http2ErrorCode.NO_ERROR)
        {
            client.onDecodeHttp2Error(traceId, authorization, error);
            client.decoder = decodeHttp2IgnoreAll;
        }
        else
        {
            final Http2PriorityFW http2Priority = http2PriorityRO.wrap(buffer, offset, limit);
            client.onDecodeHttp2Priority(traceId, authorization, http2Priority);
            client.decoder = decodeHttp2FrameType;
            progress = http2Priority.limit();
        }

        return progress;
    }

    private int decodeHttp2RstStream(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;

        final Http2FrameInfoFW http2FrameInfo = http2FrameInfoRO.wrap(buffer, offset, limit);
        final int streamId = http2FrameInfo.streamId();
        final int length = http2FrameInfo.length();

        Http2ErrorCode error = Http2ErrorCode.NO_ERROR;

        if (streamId == 0)
        {
            error = Http2ErrorCode.PROTOCOL_ERROR;
        }

        if (length != 4)
        {
            error = Http2ErrorCode.FRAME_SIZE_ERROR;
        }

        if (error != Http2ErrorCode.NO_ERROR)
        {
            client.onDecodeHttp2Error(traceId, authorization, error);
            client.decoder = decodeHttp2IgnoreAll;
        }
        else
        {
            if (client.applicationHeadersProcessed.size() < config.maxConcurrentApplicationHeaders())
            {
                final Http2RstStreamFW http2RstStream = http2RstStreamRO.wrap(buffer, offset, limit);
                client.onDecodeHttp2RstStream(traceId, authorization, http2RstStream);
                client.decoder = decodeHttp2FrameType;
                progress = http2RstStream.limit();
            }
        }

        return progress;
    }

    private int decodeHttp2IgnoreOne(
        HttpClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final Http2FrameInfoFW http2FrameInfo = http2FrameInfoRO.wrap(buffer, offset, limit);
        final int progress = http2FrameInfo.limit() + http2FrameInfo.length();

        client.decoder = decodeHttp2FrameType;
        return progress;
    }

    private final class HttpClientPool
    {
        private final long bindingId;
        private final long resolvedId;
        private final List<HttpClient> clients;

        private SortedSet<HttpVersion> versions;

        private HttpClientPool(
            long bindingId,
            long resolvedId)
        {
            this.bindingId = bindingId;
            this.resolvedId = resolvedId;
            this.clients = new LinkedList<>();
        }

        public MessageConsumer newStream(
            BeginFW begin,
            MessageConsumer sender,
            Map<String8FW, String16FW> overrides,
            SortedSet<HttpVersion> versions,
            long probe)
        {
            this.versions = versions;

            MessageConsumer newStream;

            final HttpBeginExFW beginEx = begin.extension().get(beginExRO::tryWrap);
            final HttpHeaderFW authorityHeader = beginEx != null
                    ? beginEx.headers().matchFirst(h -> HEADER_AUTHORITY.equals(h.name()))
                    : null;
            final String authority = authorityHeader != null ? authorityHeader.value().asString() : null;
            final HttpHeaderFW schemeHeader = beginEx != null
                    ? beginEx.headers().matchFirst(h -> HEADER_SCHEME.equals(h.name()))
                    : null;
            final String scheme = schemeHeader != null ? schemeHeader.value().asString() : null;

            HttpClient client = supplyClient(scheme, authority);
            final int queuedRequestLength = HttpQueueEntryFW.FIELD_OFFSET_VALUE_LENGTH + begin.extension().sizeof();

            if (client == null)
            {
                newStream = rejectWithStatusCode(sender, begin, HEADERS_503_RETRY_AFTER);
            }
            else if (queuedRequestLength > maximumRequestQueueSize)
            {
                newStream = rejectWithStatusCode(sender, begin, HEADERS_431_REQUEST_TOO_LARGE);
            }
            else if (!StreamState.replyOpened(client.state) && !client.acquireQueueSlotIfNecessary())
            {
                newStream = rejectWithStatusCode(sender, begin, HEADERS_503_RETRY_AFTER);
            }
            else if (queuedRequestLength <= client.availableSlotSize())
            {
                HttpPromise promise = null;
                for (int index = 0; promise == null && index < client.promises.size(); index++)
                {
                    final HttpPromise candidate = client.promises.get(index);
                    if (candidate.matches(beginEx.headers()))
                    {
                        promise = candidate;
                    }
                }

                final long originId = begin.originId();
                final long routedId = begin.routedId();
                final long initialId = begin.streamId();
                final long authorization = begin.authorization();

                if (promise != null)
                {
                    final HttpExchange exchange = client.exchanges.get(promise.promiseId);
                    newStream = exchange::onApplication;
                    client.promises.remove(promise);
                }
                else
                {
                    final int nextStreamId = client.nextStreamId();
                    final HttpExchange exchange = client.newExchange(sender, originId, routedId, initialId, authorization,
                            overrides, nextStreamId, begin.circuitId(), probe);
                    client.exchanges.put(nextStreamId, exchange);
                    newStream = exchange::onApplication;
                }
            }
            else
            {
                newStream = rejectWithStatusCode(sender, begin, HEADERS_503_RETRY_AFTER);
            }

            return newStream;
        }

        private MessageConsumer rejectWithStatusCode(
            MessageConsumer sender,
            BeginFW begin,
            Array32FW<HttpHeaderFW> headers)
        {
            MessageConsumer newStream;
            final long originId = begin.originId();
            final long routedId = begin.routedId();
            final long initialId = begin.streamId();
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();
            final int maximum = begin.maximum();
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();
            final long replyId = supplyReplyId.applyAsLong(initialId);

            int state = StreamState.openingInitial(0);
            state = StreamState.openInitial(state);
            doWindow(sender, originId, routedId, initialId, 0, 0, state, 0, traceId, authorization, 0L, 0);

            HttpBeginExFW beginEx = beginExRW.wrap(codecBuffer, 0, codecBuffer.capacity())
                    .typeId(httpTypeId)
                    .headers(headers)
                    .build();

            state = StreamState.openingReply(state);
            doBegin(sender, originId, routedId, replyId, sequence, acknowledge, state, maximum,
                    supplyTraceId.getAsLong(), 0L, 0, beginEx);
            state = StreamState.closeReply(state);
            doEnd(sender, originId, routedId, replyId, sequence, acknowledge, state, maximum,
                    supplyTraceId.getAsLong(), 0, EMPTY_OCTETS);

            // ignore DATA, FLUSH, END, ABORT
            newStream = (t, b, i, l) -> {};
            return newStream;
        }

        private HttpClient supplyClient(
            String scheme,
            String authority)
        {
            HttpClient client = null;
            for (HttpClient candidate : clients)
            {
                if (client == null && candidate.canServe(scheme, authority) && candidate.available(versions))
                {
                    client = candidate;
                }
            }

            if (client == null && countConnections(scheme, authority) < maximumConnectionsPerOrigin)
            {
                client = new HttpClient(this);
                client.scheme = scheme;
                client.authority = authority;
                onCreated(client);
            }

            if (client == null)
            {
                for (HttpClient candidate : clients)
                {
                    if (client == null && candidate.canServe(scheme, authority) && candidate.reusable())
                    {
                        client = candidate;
                    }
                }
            }

            return client;
        }

        // a connection is pinned at creation to the origin it was created for, and canServe never
        // offers it to another, so bounding on the whole pool charged a request for connections
        // that could never carry it -- one busy origin refused every other origin reaching the
        // same exit. The bound is over the connections this origin can actually use; the total
        // across origins is already bounded by the engine, which caps combined inbound and
        // outbound connections.
        private long countConnections(
            String scheme,
            String authority)
        {
            long count = 0L;
            for (HttpClient candidate : clients)
            {
                if (candidate.canServe(scheme, authority))
                {
                    count++;
                }
            }
            return count;
        }

        private void onCreated(
            HttpClient client)
        {
            clients.add(client);
            assert countConnections(client.scheme, client.authority) <= maximumConnectionsPerOrigin;
        }

        private void onUpgradedOrClosed(
            HttpClient client)
        {
            clients.remove(client);
            assert countConnections(client.scheme, client.authority) <= maximumConnectionsPerOrigin;
        }
    }

    private final class HttpClient
    {
        private final HttpClientPool pool;
        private final long originId;
        private final long routedId;
        private final long replyId;
        private final long initialId;
        private long initialBudgetId;
        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private int initialPad;

        private long replySeq;
        private long replyAck;
        private long replyAuth;
        private int replyPad;

        private int decodedStreamId;
        private byte decodedFlags;
        private int continuationStreamId;
        private int remoteSharedBudget = INITIAL_CONNECTION_WINDOW;
        private int localSharedBudget = INITIAL_CONNECTION_WINDOW;
        private int maxClientStreamId = -1;
        private int decodableDataBytes;
        private int decodablePaddingBytes;
        private MessageConsumer network;
        private int decodeSlot;
        private int decodeSlotOffset;
        private int decodeSlotReserved;
        private long decodeSlotBudgetId;
        private HttpClientDecoder decoder;
        private Http2ErrorCode decodeError;
        private int decodableChunkSize;
        private int decodableContentLength;
        private int contentLength;

        private final MutableDirectBufferEx encodeHeadersBuffer;
        private final MutableDirectBufferEx encodeReservedBuffer;
        private int encodeSlot;
        private int encodeSlotOffset;
        private int encodeSlotMarkOffset;
        private int encodeHeadersSlotOffset;
        private long encodeHeadersSlotTraceId;
        private int headersSlot = NO_SLOT;
        private int headersSlotOffset;
        private int encodeHeadersSlotMarkOffset;
        private int encodeReservedSlotOffset;
        private long encodeReservedSlotTraceId;
        private int encodeReservedSlotMarkOffset;
        private HttpEncoder encoder = HttpEncoder.HTTP_1_1;
        private int initialBudgetReserved;

        private final long[] streamsActive = new long[2];
        private final MutableBoolean expectDynamicTableSizeUpdate = new MutableBoolean(true);
        private final Http2Settings localSettings;
        private final Http2Settings remoteSettings;
        private final HpackContext decodeContext;
        private final HpackContext encodeContext;
        private final LongHashSet applicationHeadersProcessed;

        private final List<HttpPromise> promises;
        private final Int2ObjectHashMap<HttpExchange> exchanges;
        private HttpExchange exchange;
        private LongLongConsumer cleanupHandler;
        private int requestSharedBudget;
        private int encodeSlotReserved;
        private int initialSharedBudget;
        private BudgetCredit requestCredit;
        private String protocolUpgrade = null;
        private String scheme;
        private String authority;
        private final Set<String> serviceableNames = new HashSet<>();

        private int httpQueueSlot = NO_SLOT;
        private int httpQueueSlotOffset;
        private int httpQueueSlotLimit;
        private boolean flushing;

        private HttpClient(
            HttpClientPool pool)
        {
            this.pool = pool;
            this.originId = pool.bindingId;
            this.routedId = pool.resolvedId;
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.initialBudgetId = 0;
            this.decoder = decodeHttp11EmptyLines;
            this.localSettings = new Http2Settings();
            this.remoteSettings = new Http2Settings();
            this.applicationHeadersProcessed = new LongHashSet();
            this.promises = new ArrayList<>(maximumPushPromiseListSize);
            this.exchanges = new Int2ObjectHashMap<>();
            this.decodeContext = new HpackContext(localSettings.headerTableSize, false);
            this.encodeContext = new HpackContext(remoteSettings.headerTableSize, true);
            this.encodeHeadersBuffer = new ExpandableArrayBufferEx();
            this.encodeReservedBuffer = new ExpandableArrayBufferEx();
            this.decodeSlot = NO_SLOT;
            this.encodeSlot = NO_SLOT;
        }

        public int initialPendingAck()
        {
            return (int)(initialSeq - initialAck);
        }

        private int initialWindow()
        {
            return initialMax - initialPendingAck();
        }

        private HttpExchange newExchange(
            MessageConsumer sender,
            long originId,
            long routedId,
            long initialId,
            long authorization,
            Map<String8FW, String16FW> overrides,
            int streamId,
            long circuitId,
            long probe)
        {
            return new HttpExchange(this, sender, originId, routedId, initialId, authorization, overrides, streamId,
                circuitId, probe);
        }

        private void addNewPromise(
            long traceId,
            int promisedStreamId,
            Map<String, String> headers)
        {
            final String method = headers.get(METHOD);
            final String path = headers.get(PATH);
            final String scheme = headers.get(SCHEME);
            final String authority = headers.get(AUTHORITY);
            final HttpPromise promise = new HttpPromise(promisedStreamId, method, path, scheme, authority);

            if (promises.size() == maximumPushPromiseListSize)
            {
                final HttpPromise oldPromise = promises.remove(0);
                final HttpExchange httpExchange = exchanges.remove(oldPromise.promiseId);
                doEncodeHttp2RstStream(traceId, httpExchange.streamId, Http2ErrorCode.CANCEL);

            }
            promises.add(promise);
        }

        private void onNetwork(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onNetworkBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onNetworkData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onNetworkEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onNetworkAbort(abort);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onNetworkReset(reset);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onNetworkWindow(window);
                break;
            }
        }

        private void onNetworkBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();
            replyAuth = authorization;

            final ExtensionFW extension = begin.extension().get(extensionRO::tryWrap);
            final ProxyBeginExFW beginEx = extension != null && extension.typeId() == proxyTypeId
                    ? begin.extension().get(beginProxyExRO::tryWrap)
                    : null;

            if (beginEx != null &&
                beginEx.infos().anyMatch(proxyInfo -> PROXY_ALPN_H2.equals(proxyInfo.alpn())) ||
                pool.versions.size() == 1 && pool.versions.contains(HTTP_2))
            {
                assert !StreamState.initialOpened(state);
                initialBudgetId = supplyBudgetId.getAsLong();
                assert requestCredit == null;
                requestCredit = context.supplyCredit(initialId, initialBudgetId);

                for (HttpExchange exchange: exchanges.values())
                {
                    exchange.remoteBudget += remoteSettings.initialWindowSize;
                    exchange.flushRequestWindow(traceId, 0);
                }

                doEncodeHttp2Preface(traceId, authorization);
                doEncodeHttp2Settings(traceId, authorization);
                doEncodeHttp2ConnectionWindow(traceId, authorization);

                this.decoder = decodeHttp2Settings;
                this.encoder = HttpEncoder.HTTP_2;
            }
            else if ((beginEx == null ||
                      !SCHEME_HTTPS.equals(scheme) &&
                      beginEx.address().kind() != ProxyAddressFamily.NONE &&
                      beginEx.infos().matchFirst(i -> i.kind() == ALPN) == null) &&
                     pool.versions.contains(HTTP_1_1) &&
                     pool.versions.contains(HTTP_2))
            {
                this.encoder = HttpEncoder.H2C;
            }

            doNetworkWindow(traceId, 0L, 0, 0);

            flushNext();
        }

        private void onNetworkData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final long budgetId = data.budgetId();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;
            assert acknowledge <= replyAck;

            replySeq = sequence + data.reserved();
            replyAuth = authorization;

            assert replyAck <= replySeq;

            if (replySeq > replyAck + decodeMax)
            {
                cleanupNetwork(traceId, authorization);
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
                    final MutableDirectBufferEx slotBuffer = bufferPool.buffer(decodeSlot);
                    slotBuffer.putBytes(decodeSlotOffset, buffer, offset, limit - offset);
                    decodeSlotOffset += limit - offset;
                    decodeSlotReserved += reserved;
                    decodeSlotBudgetId = budgetId;
                    buffer = slotBuffer;
                    offset = 0;
                    limit = decodeSlotOffset;
                    reserved = decodeSlotReserved;
                }

                decodeNetwork(traceId, authorization, budgetId, reserved, buffer, offset, limit);
            }
        }

        private void onNetworkEnd(
            EndFW end)
        {
            final long traceId = end.traceId();
            final long authorization = end.authorization();

            state = StreamState.closingReply(state);

            if (decoder == decodeHttp11Upgraded &&
                exchange != null)
            {
                exchange.doResponseEnd(traceId, authorization, EMPTY_OCTETS);
                cleanupDecodeSlotIfNecessary();
            }
            else
            {
                exchanges.forEach((id, exchange) ->
                {
                    if (!StreamState.replyOpening(exchange.state) || decodeSlot == NO_SLOT)
                    {
                        exchange.cleanup(traceId, authorization);
                        cleanupDecodeSlotIfNecessary();
                    }
                });
            }

            if (decodeSlot == NO_SLOT)
            {
                state = StreamState.closeReply(state);
                doNetworkEnd(traceId, authorization);
            }
        }

        private void onNetworkAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            state = StreamState.closeReply(state);

            cleanupDecodeSlotIfNecessary();

            exchanges.forEach((id, exchange) -> exchange.cleanup(traceId, authorization));

            if (!StreamState.initialClosing(state))
            {
                state = StreamState.closingInitial(state);
                cleanup(traceId, authorization, this::doNetworkAbort);
            }
        }

        private void onNetworkReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final long authorization = reset.authorization();

            state = StreamState.closeInitial(state);

            requestCredit = null;
            cleanupEncodeSlotIfNecessary();

            exchanges.forEach((id, exchange) -> exchange.cleanup(traceId, authorization));

            if (!StreamState.replyClosing(state))
            {
                state = StreamState.closingReply(state);
                cleanup(traceId, authorization, this::doNetworkReset);
            }
        }

        private void onNetworkWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final long traceId = window.traceId();
            final long authorization = window.authorization();
            final long budgetId = window.budgetId();
            final int maximum = window.maximum();
            final int padding = window.padding();

            assert acknowledge <= sequence;
            assert sequence <= initialSeq;
            assert acknowledge >= initialAck;
            assert maximum >= initialMax;

            encoder.onNetworkWindow(this, traceId, authorization, budgetId, acknowledge, maximum, padding);
        }

        private void flushNetworkIfBuffered(
            long traceId,
            long authorization,
            long budgetId)
        {
            if (encodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx buffer = bufferPool.buffer(encodeSlot);
                final int limit = encodeSlotOffset;
                final int reserved = limit + initialPad;
                doNetworkData(traceId, authorization, budgetId, reserved, buffer, 0, limit);
            }
        }

        private void doNetworkBegin(
            long traceId,
            long authorization,
            long affinity,
            String authority)
        {
            if (!StreamState.initialOpening(state))
            {
                state = StreamState.openingInitial(state);

                final Flyweight extension;

                final int port = authority != null && authorityPart.reset(authority).matches()
                    ? (int) HttpUtil.parseLength(authorityPart.group("port"), MAXIMUM_PORT)
                    : -1;

                if (port != -1)
                {
                    final String host = authorityPart.group("host");

                    extension = proxyBeginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                        .typeId(proxyTypeId)
                        .address(a -> a.inet(i -> i.protocol(p -> p.set(STREAM))
                                                   .source("0.0.0.0")
                                                   .destination(host)
                                                   .sourcePort(0)
                                                   .destinationPort(port)))
                        .infos(ii -> ii.item(i -> i.authority(host)))
                        .build();
                }
                else
                {
                    extension = EMPTY_OCTETS;
                }

                network = newStream(this::onNetwork, originId, routedId, initialId, initialSeq, initialAck,
                    state, initialMax, traceId, authorization, affinity, extension);
            }
        }

        private void doNetFlush(
            long traceId,
            long budgetId,
            int reserved,
            OctetsFW extension)
        {
            doFlush(network, originId, routedId, initialId, initialSeq, initialAck,
                state, initialMax, traceId, replyAuth, budgetId, reserved, extension);
        }

        private void doHttp2NetworkData(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            if (encodeSlot == NO_SLOT)
            {
                encodeSlot = bufferPool.acquire(replyId);
            }

            if (encodeSlot == NO_SLOT)
            {
                cleanupNetwork(traceId, authorization);
            }
            else
            {
                final MutableDirectBufferEx encodeBuffer = bufferPool.buffer(encodeSlot);
                encodeBuffer.putBytes(encodeSlotOffset, buffer, offset, limit - offset);
                encodeSlotOffset += limit - offset;
                encodeSlotReserved += reserved;

                if (HttpConfiguration.DEBUG_HTTP2_BUDGETS)
                {
                    System.out.format("[%d] [doNetworkData] [0x%016x] [0x%016x] encodeSlotOffset %d => %d " +
                                    "encodeSlotReserved=%d\n",
                            System.nanoTime(), traceId, budgetId, limit - offset, encodeSlotOffset, encodeSlotReserved);
                }

                encodeNetwork(traceId, authorization, budgetId);
            }

        }

        private void doNetworkData(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            final int maxLength = limit - offset;
            final int length = Math.max(Math.min(initialWindow() - initialPad, maxLength), 0);

            if (length > 0)
            {
                final int required = length + initialPad;

                assert reserved >= required;

                doData(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, budgetId, required, buffer, offset, length, EMPTY_OCTETS);

                initialSeq += required;

                assert initialSeq <= initialAck + initialMax :
                    String.format("%d <= %d + %d", initialSeq, initialAck, initialMax);
            }

            final int remaining = maxLength - length;
            if (remaining > 0)
            {
                if (encodeSlot == NO_SLOT)
                {
                    encodeSlot = bufferPool.acquire(replyId);
                }

                if (encodeSlot == NO_SLOT)
                {
                    cleanupNetwork(traceId, authorization);
                }
                else
                {
                    final MutableDirectBufferEx encodeBuffer = bufferPool.buffer(encodeSlot);
                    encodeBuffer.putBytes(0, buffer, offset + length, remaining);
                    encodeSlotOffset = remaining;
                }
            }
            else
            {
                cleanupEncodeSlotIfNecessary();
            }
        }

        private void doNetworkEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                requestCredit = null;
                cleanupEncodeSlotIfNecessary();

                doEnd(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, EMPTY_OCTETS);
            }

            if (StreamState.closed(state))
            {
                pool.onUpgradedOrClosed(this);
            }
        }

        private void doNetworkAbort(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.abortingInitial(state);
                state = StreamState.closeInitial(state);

                requestCredit = null;
                cleanupEncodeSlotIfNecessary();

                doAbort(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, EMPTY_OCTETS);

                if (StreamState.closed(state))
                {
                    pool.onUpgradedOrClosed(this);
                }
            }
        }

        private void doNetworkReset(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                cleanupDecodeSlotIfNecessary();
                bindings.remove(replyId);
                doReset(network, originId, routedId, replyId, replySeq, replyAck, state, initialMax,
                        traceId, authorization);

                if (StreamState.closed(state))
                {
                    pool.onUpgradedOrClosed(this);
                }
            }
        }

        private void doNetworkWindow(
            long traceId,
            long budgetId,
            int padding,
            int minReplyNoAck)
        {
            final long newReplyAck = Math.min(replySeq - minReplyNoAck, replySeq);

            if (newReplyAck > replyAck || !StreamState.replyOpened(state))
            {
                replyAck = newReplyAck;
                assert replyAck <= replySeq;

                state = StreamState.openReply(state);

                doWindow(network, originId, routedId, replyId,  replySeq, replyAck, state, decodeMax,
                        traceId, replyAuth, budgetId, padding);
            }
        }

        private void decodeNetworkIfBuffered(
            long traceId,
            long authorization)
        {
            if (decodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx decodeBuffer = bufferPool.buffer(decodeSlot);
                final int decodeLength = decodeSlotOffset;
                decodeNetwork(traceId, authorization, decodeSlotBudgetId, decodeSlotReserved, decodeBuffer, 0, decodeLength);
            }
        }

        private void decodeNetwork(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            HttpClientDecoder previous = null;
            int progress = offset;
            while (progress <= limit && previous != decoder)
            {
                previous = decoder;
                progress = decoder.decode(this, traceId, authorization, budgetId, reserved, buffer, progress, limit);
            }

            if (progress < limit)
            {
                if (decodeSlot == NO_SLOT)
                {
                    decodeSlot = bufferPool.acquire(initialId);
                }

                if (decodeSlot == NO_SLOT)
                {
                    cleanupNetwork(traceId, authorization);
                }
                else
                {
                    final MutableDirectBufferEx decodeBuffer = bufferPool.buffer(decodeSlot);
                    decodeBuffer.putBytes(0, buffer, progress, limit - progress);
                    decodeSlotOffset = limit - progress;
                    decodeSlotReserved = (int)((long) reserved * (limit - progress) / (limit - offset));
                }
            }
            else
            {
                cleanupDecodeSlotIfNecessary();

                if (decoder == decodeHttp11Ignore && cleanupHandler == null)
                {
                    cleanupNetwork(traceId, authorization);
                }
                else if (StreamState.replyClosing(state))
                {
                    state = StreamState.closeReply(state);

                    exchanges.forEach((id, exchange) -> exchange.cleanup(traceId, authorization));

                    doNetworkEnd(traceId, authorization);
                }
            }

            doNetworkWindow(traceId, budgetId, replyPad, decodeSlotReserved);

            if (encoder != HttpEncoder.HTTP_2 && exchange != null && StreamState.closed(exchange.state))
            {
                exchange.onExchangeClosed();
            }
        }

        private void onDecodeHttp11Headers(
            long traceId,
            long authorization,
            HttpBeginExFW beginEx)
        {
            if (exchange == null)
            {
                decoder = decodeHttp11Ignore;
            }
            else
            {
                exchange.resolveResponse(beginEx);
                final HttpBeginExFW transformedBeginEx = exchange.transformResponseBeginEx(beginEx);
                boolean valid = transformedBeginEx != null;
                if (valid)
                {
                    exchange.doResponseBegin(traceId, authorization, transformedBeginEx);

                    final HttpHeaderFW connection = beginEx.headers().matchFirst(h -> HEADER_CONNECTION.equals(h.name()));
                    if (connection != null && connectionClose.reset(connection.value().asString()).matches())
                    {
                        exchange.state = StreamState.closingReply(exchange.state);
                    }

                    final HttpHeaderFW status = beginEx.headers().matchFirst(h -> HEADER_STATUS.equals(h.name()));
                    if (status != null &&
                        encoder == HttpEncoder.HTTP_1_1 &&
                        STATUS_101.equals(status.value()))
                    {
                        pool.onUpgradedOrClosed(this);
                    }
                }
                else
                {
                    exchange.onResponseInvalid(traceId, authorization);
                    decoder = decodeHttp11Ignore;
                }
            }
        }

        private void onDecodeHttp11HeadersInvalid(
            long traceId,
            long authorization)
        {
            if (exchange != null)
            {
                exchange.onResponseInvalid(traceId, authorization);
            }
            decoder = decodeHttp11Ignore;
        }

        private void onDecodeHttp11HeadersOnly(
            long traceId,
            long authorization,
            Flyweight extension)
        {
            exchange.doResponseEnd(traceId, authorization, extension);
        }

        private int onDecodeHttp11Body(
            long traceId,
            long authorization,
            long budgetId,
            int flags,
            DirectBufferEx buffer,
            int offset,
            int limit,
            Flyweight extension)
        {
            int result = exchange.doResponseData(traceId, authorization, flags, buffer, offset, limit, extension);
            if (result < 0)
            {
                exchange.onResponseInvalid(traceId, authorization);
                result = limit;
            }
            return result;
        }

        private void onDecodeHttp2Trailers(
            long traceId,
            long authorization,
            Flyweight extension)
        {
            exchange.doResponseEnd(traceId, authorization, extension);
        }

        private void doEncodeH2cHeaders(
            long traceId,
            long authorization,
            long budgetId,
            Array32FW<HttpHeaderFW> headers,
            Map<String8FW, String16FW> overrides)
        {
            final Map<String8FW, String16FW> headersMap = new LinkedHashMap<>();
            putHeaders(headersMap, headers);
            mergeOverrides(headersMap, overrides);

            headersMap.put(HEADER_UPGRADE, UPGRADE_H2C);
            headersMap.put(HEADER_CONNECTION, CONNECTION_UPGRADE_HTTP2_SETTINGS);
            headersMap.put(HEADER_HTTP2_SETTINGS, h2cSettingsPayload);

            doEncodeHttp11Headers(traceId, authorization, budgetId, headersMap);
        }

        private void doEncodeHttp11Headers(
            long traceId,
            long authorization,
            long budgetId,
            Array32FW<HttpHeaderFW> headers,
            Map<String8FW, String16FW> overrides)
        {
            headersMap.clear();
            putHeaders(headersMap, headers);
            mergeOverrides(headersMap, overrides);
            doEncodeHttp11Headers(traceId, authorization, budgetId, headersMap);
        }

        private void doEncodeHttp11Headers(
            long traceId,
            long authorization,
            long budgetId,
            Map<String8FW, String16FW> headers)
        {
            if (!isRequestValid(headers))
            {
                exchange.doRequestReset(traceId, authorization);
                doNetworkAbort(traceId, authorization);
                return;
            }

            final String16FW contentLength = headers.get(HEADER_CONTENT_LENGTH);
            exchange.requestRemaining =
                contentLength != null ? (int) HttpUtil.parseLength(contentLength.value(), Integer.MAX_VALUE) : NO_CONTENT_LENGTH;

            String16FW transferEncoding = headers.get(HEADER_TRANSFER_ENCODING);
            if (transferEncoding == null && contentLength == null && !isBodilessMethod(headers))
            {
                // the application layer streams a body of unknown upfront length without declaring
                // either header; chunked transfer-encoding is how HTTP/1.1 alone expresses that, so
                // apply it here rather than requiring every caller to know this HTTP/1.1-only detail
                transferEncoding = TRANSFER_ENCODING_CHUNKED;
                headers.put(HEADER_TRANSFER_ENCODING, TRANSFER_ENCODING_CHUNKED);
            }
            exchange.requestChunked = TRANSFER_ENCODING_CHUNKED.equals(transferEncoding);

            final String16FW connection = headers.get(HEADER_CONNECTION);
            final String16FW upgrade = headers.get(HEADER_UPGRADE);

            this.protocolUpgrade = upgrade != null ? upgrade.asString() : null;

            if (connection != null && connectionClose.reset(connection.asString()).matches() || upgrade != null)
            {
                exchange.state = StreamState.closingReply(exchange.state);
            }

            codecOffset.value = doEncodeStart(codecBuffer, 0, headers);
            codecOffset.value = doEncodeHost(codecBuffer, codecOffset.value, headers);
            headers.forEach((n, v) -> codecOffset.value = doEncodeHeader(codecBuffer, codecOffset.value, n, v));
            codecBuffer.putBytes(codecOffset.value, CRLF_BYTES);
            codecOffset.value += CRLF_BYTES.length;

            final int length = codecOffset.value;

            final int reserved = length + initialPad;
            doNetworkData(traceId, authorization, budgetId, reserved, codecBuffer, 0, length);
        }

        private boolean isBodilessMethod(
            Map<String8FW, String16FW> headers)
        {
            final String16FW method = headers.get(HEADER_METHOD);
            return method == null ||
                METHOD_HEAD.equals(method) ||
                METHOD_GET.equals(method) ||
                METHOD_DELETE.equals(method);
        }

        private int doEncodeHost(
            MutableDirectBufferEx buffer,
            int offset,
            Map<String8FW, String16FW> headersMap)
        {
            int progress = offset;

            final String16FW authority = headersMap.get(HEADER_AUTHORITY);
            if (authority != null)
            {
                final DirectBufferEx authorityValue = authority.value();

                codecBuffer.putBytes(progress, HOST_BYTES);
                progress += HOST_BYTES.length;
                codecBuffer.putBytes(progress, COLON_SPACE_BYTES);
                progress += COLON_SPACE_BYTES.length;
                codecBuffer.putBytes(progress, authorityValue, 0, authorityValue.capacity());
                progress += authorityValue.capacity();
                codecBuffer.putBytes(progress, CRLF_BYTES);
                progress += CRLF_BYTES.length;
            }

            return progress;
        }

        private int doEncodeStart(
            MutableDirectBufferEx buffer,
            int offset,
            Map<String8FW, String16FW> headersMap)
        {
            int progress = offset;

            final DirectBufferEx method = headersMap.getOrDefault(HEADER_METHOD, METHOD_GET).value();
            codecBuffer.putBytes(progress, method, 0, method.capacity());
            progress += method.capacity();

            codecBuffer.putByte(progress, SPACE_BYTE);
            progress++;

            final DirectBufferEx path = headersMap.getOrDefault(HEADER_PATH, PATH_SLASH).value();
            codecBuffer.putBytes(progress, path, 0, path.capacity());
            progress += path.capacity();

            codecBuffer.putByte(progress, SPACE_BYTE);
            progress++;

            codecBuffer.putBytes(progress, HTTP_1_1_BYTES);
            progress += HTTP_1_1_BYTES.length;

            codecBuffer.putBytes(progress, CRLF_BYTES);
            progress += CRLF_BYTES.length;

            return progress;
        }

        private int doEncodeHeader(
            MutableDirectBufferEx buffer,
            int offset,
            String8FW headerName,
            String16FW headerValue)
        {
            int progress = offset;
            final DirectBufferEx name = headerName.value();
            if (name.getByte(0) != COLON_BYTE)
            {
                final DirectBufferEx value = headerValue.value();

                boolean uppercase = true;
                for (int pos = 0, len = name.capacity(); pos < len; pos++, progress++)
                {
                    byte ch = name.getByte(pos);
                    if (uppercase)
                    {
                        ch = (byte) toUpperCase(ch);
                    }
                    else
                    {
                        ch |= (byte) toLowerCase(ch);
                    }
                    buffer.putByte(progress, ch);
                    uppercase = ch == HYPHEN_BYTE;
                }

                buffer.putBytes(progress, COLON_SPACE_BYTES);
                progress += COLON_SPACE_BYTES.length;
                buffer.putBytes(progress, value, 0, value.capacity());
                progress += value.capacity();
                buffer.putBytes(progress, CRLF_BYTES);
                progress += CRLF_BYTES.length;
            }
            return progress;
        }

        private void doEncodeHttp1Body(
            HttpExchange exchange,
            long traceId,
            long authorization,
            int flags,
            long budgetId,
            int reserved,
            int length,
            OctetsFW payload)
        {
            final boolean promised = exchange.requestRemaining != NO_CONTENT_LENGTH;

            if (promised && length > exchange.requestRemaining)
            {
                exchange.doRequestReset(traceId, authorization);
                doNetworkAbort(traceId, authorization);
                return;
            }

            if (promised)
            {
                exchange.requestRemaining -= length;
            }

            DirectBufferEx buffer = payload.buffer();
            int offset = payload.offset();
            int limit = payload.limit();

            if (exchange.requestChunked && flags != NONE)
            {
                int chunkLimit = 0;

                if (hasFin(flags))
                {
                    chunkLimit += HttpUtil.putHex(codecBuffer, chunkLimit, payload.sizeof());
                    codecBuffer.putBytes(chunkLimit, CRLF_BYTES);
                    chunkLimit += 2;
                }

                codecBuffer.putBytes(chunkLimit, payload.buffer(), payload.offset(), payload.sizeof());
                chunkLimit += payload.sizeof();

                if (hasInit(flags))
                {
                    codecBuffer.putBytes(chunkLimit, CRLF_BYTES);
                    chunkLimit += 2;
                }

                buffer = codecBuffer;
                offset = 0;
                limit = chunkLimit;
                reserved += chunkLimit - payload.sizeof();
            }

            doNetworkData(traceId, authorization, budgetId, reserved, buffer, offset, limit);
        }

        private void doEncodeHttp1Trailers(
            HttpExchange exchange,
            long traceId,
            long authorization,
            long budgetId,
            Array32FW<HttpHeaderFW> trailers)
        {
            if (exchange.requestRemaining != NO_CONTENT_LENGTH && exchange.requestRemaining > 0)
            {
                encoder.doEncodeRequestAbort(this, exchange, traceId, authorization);
                return;
            }

            if (exchange.requestChunked)
            {
                DirectBufferEx buffer = ZERO_CHUNK;
                int offset = 0;
                int limit = ZERO_CHUNK.capacity();

                if (!trailers.isEmpty())
                {
                    codecOffset.value = 0;
                    codecBuffer.putByte(codecOffset.value, ZERO_BYTE);
                    codecOffset.value++;
                    codecBuffer.putBytes(codecOffset.value, CRLF_BYTES);
                    codecOffset.value += CRLF_BYTES.length;
                    trailers.forEach(
                            h -> codecOffset.value = doEncodeHeader(codecBuffer, codecOffset.value, h.name(), h.value()));
                    codecBuffer.putBytes(codecOffset.value, CRLF_BYTES);
                    codecOffset.value += CRLF_BYTES.length;

                    buffer = codecBuffer;
                    limit = codecOffset.value;
                }

                final int reserved = limit + initialPad;
                doNetworkData(traceId, authorization, budgetId, reserved, buffer, offset, limit);
            }

            if (StreamState.closed(exchange.state))
            {
                exchange.onExchangeClosed();
            }
        }

        private void onHttp11NetworkWindow(
            long traceId,
            long authorization,
            long budgetId,
            long acknowledge,
            int maximum,
            int padding)
        {
            initialAck = acknowledge;
            initialMax = maximum;
            initialPad = padding;

            flushNetworkIfBuffered(traceId, authorization, budgetId);

            if (exchange != null && !StreamState.initialClosed(exchange.state))
            {
                exchange.doRequestWindow(traceId);
            }
        }

        private void onUpgradedToHttp2(
            long traceId,
            long authorization)
        {
            encoder = HttpEncoder.HTTP_2;
            decoder = decodeHttp2Settings;

            initialBudgetId = supplyBudgetId.getAsLong();
            assert requestCredit == null;
            requestCredit = context.supplyCredit(initialId, initialBudgetId);
            initialSharedBudget = initialWindow();

            doHttp2SettingsAck(traceId, authorization);
            doEncodeHttp2Preface(traceId, authorization);
            doEncodeHttp2Settings(traceId, authorization);
            doEncodeHttp2ConnectionWindow(traceId, authorization);
            flushRequestSharedBudget(traceId);
        }

        private void doEncodeHttp2Preface(
            long traceId,
            long authorization)
        {
            final Http2PrefaceFW http2Preface = http2PrefaceRW
                    .wrap(frameBuffer, 0, frameBuffer.capacity())
                    .preface()
                    .build();

            doNetworkReservedData(traceId, authorization, 0L, http2Preface);
        }

        private void doEncodeHttp2PingAck(
            long traceId,
            long authorization,
            DirectBufferEx payload)
        {
            final Http2PingFW http2Ping = http2PingRW.wrap(frameBuffer, 0, frameBuffer.capacity())
                    .streamId(0)
                    .ack()
                    .payload(payload)
                    .build();

            doNetworkReservedData(traceId, authorization, 0L, http2Ping);
        }

        private void doEncodeHttp2Settings(
            long traceId,
            long authorization)
        {
            final Http2SettingsFW.Builder http2SettingsBuilder = http2SettingsRW
                    .wrap(frameBuffer, 0, frameBuffer.capacity())
                    .streamId(0)
                    .maxConcurrentStreams(initialSettings.maxConcurrentStreams)
                    .initialWindowSize(initialSettings.initialWindowSize);

            final Http2SettingsFW http2Settings = http2SettingsBuilder.build();

            doNetworkReservedData(traceId, authorization, 0L, http2Settings);
        }

        private void doEncodeHttp2SettingsAck(
            long traceId,
            long authorization)
        {
            final Http2SettingsFW http2Settings = http2SettingsRW
                    .wrap(frameBuffer, 0, frameBuffer.capacity())
                    .streamId(0)
                    .ack()
                    .build();

            doNetworkReservedData(traceId, authorization, 0L, http2Settings);
        }

        private void doEncodeHttp2WindowUpdates(
                long traceId,
                long authorization,
                int streamId,
                int size)
        {
            final int frameLimit = http2WindowUpdateRW.wrap(frameBuffer, 0, frameBuffer.capacity())
                    .streamId(streamId)
                    .size(size)
                    .build()
                    .limit();

            doNetworkReservedData(traceId, authorization, 0L, frameBuffer, 0, frameLimit);
        }

        private void doEncodeHttp2ConnectionWindow(
                long traceId,
                long authorization)
        {
            final int credit = connectionWindow - localSharedBudget;

            if (credit > 0)
            {
                final int frameLimit = http2WindowUpdateRW.wrap(frameBuffer, 0, frameBuffer.capacity())
                        .streamId(0)
                        .size(credit)
                        .build()
                        .limit();

                doNetworkReservedData(traceId, authorization, 0L, frameBuffer, 0, frameLimit);
                localSharedBudget = connectionWindow;
            }
        }

        private void onDecodeHttp2RstStream(
            long traceId,
            long authorization,
            Http2RstStreamFW http2RstStream)
        {
            final int streamId = http2RstStream.streamId();
            final HttpExchange exchange = exchanges.get(streamId);

            if (exchange != null)
            {
                exchange.cleanup(traceId, authorization);
            }
        }

        private void onDecodeHttp2Priority(
            long traceId,
            long authorization,
            Http2PriorityFW http2Priority)
        {
            final int streamId = http2Priority.streamId();
            final int parentStream = http2Priority.parentStream();

            final HttpExchange exchange = exchanges.get(streamId);
            if (exchange != null)
            {
                if (parentStream == streamId)
                {
                    doEncodeHttp2RstStream(traceId, streamId, Http2ErrorCode.PROTOCOL_ERROR);
                }
            }
        }

        private void onDecodeHttp2DataPadding(
            long traceId,
            long authorization,
            Http2DataFW http2Data)
        {
            final HttpExchange exchange = exchanges.get(http2Data.streamId());
            final int padding = http2Data.length() - http2Data.dataLength();

            if (exchange != null && padding > 0)
            {
                exchange.localBudget -= padding;

                if (http2Data.dataLength() == 0)
                {
                    exchange.flushResponseWindowUpdate(traceId, authorization);
                }
            }
        }

        private int onDecodeHttp2Data(
            long traceId,
            long authorization,
            int streamId,
            byte flags,
            int deferred,
            DirectBufferEx payload)
        {
            int progress = 0;

            final HttpExchange exchange = exchanges.get(streamId);

            if (exchange == null || StreamState.closed(exchange.state))
            {
                progress += payload.capacity();
            }
            else
            {
                Http2ErrorCode error = Http2ErrorCode.NO_ERROR;

                if (StreamState.replyClosed(exchange.state))
                {
                    error = Http2ErrorCode.STREAM_CLOSED;
                }

                if (error != Http2ErrorCode.NO_ERROR)
                {
                    exchange.cleanup(traceId, authorization);
                    doEncodeHttp2RstStream(traceId, streamId, error);
                    progress += payload.capacity();
                }
                else
                {
                    final int payloadLength = payload.capacity();

                    if (payloadLength > 0)
                    {
                        payloadRemaining.set(payloadLength);
                        if (exchange.localBudget < payloadRemaining.value)
                        {
                            doEncodeHttp2RstStream(traceId, streamId, Http2ErrorCode.FLOW_CONTROL_ERROR);
                            exchange.cleanup(traceId, authorization);
                        }
                        else
                        {
                            final int initFlag = exchange.responseContentInited ? NONE : INIT;
                            final int finFlag = Http2Flags.endStream(flags) && deferred == 0 ? FIN : NONE;
                            exchange.responseContentInited = true;

                            final int consumed = exchange.doResponseData(traceId, authorization, initFlag | finFlag,
                                payload, 0, payloadLength, EMPTY_OCTETS);
                            if (consumed < 0)
                            {
                                exchange.onResponseInvalid(traceId, authorization);
                                progress += payloadLength;
                            }
                            else
                            {
                                payloadRemaining.value -= consumed;
                                exchange.responseContentObserved += consumed;
                                progress += payloadLength - payloadRemaining.value;
                                deferred += payloadRemaining.value;
                            }
                        }
                    }

                    if (deferred == 0 && Http2Flags.endStream(flags))
                    {
                        if (exchange.responseContentLength != -1 &&
                                exchange.responseContentObserved != exchange.responseContentLength)
                        {
                            doEncodeHttp2RstStream(traceId, streamId, Http2ErrorCode.PROTOCOL_ERROR);
                            exchange.cleanup(traceId, authorization);
                        }
                        else
                        {
                            exchange.doResponseEnd(traceId, authorization, EMPTY_OCTETS);
                        }
                    }
                }
            }

            return progress;
        }

        private void onDecodeHttp2Continuation(
            long traceId,
            long authorization,
            Http2ContinuationFW http2Continuation)
        {
            assert headersSlot != NO_SLOT;
            assert headersSlotOffset != 0;

            final int streamId = http2Continuation.streamId();
            final DirectBufferEx payload = http2Continuation.payload();
            final boolean endHeaders = http2Continuation.endHeaders();
            final boolean endResponse = http2Continuation.endStream();

            final MutableDirectBufferEx headersBuffer = headersPool.buffer(headersSlot);
            headersBuffer.putBytes(headersSlotOffset, payload, 0, payload.capacity());
            headersSlotOffset += payload.capacity();

            if (endHeaders)
            {
                final HttpExchange exchange = exchanges.get(streamId);
                if (exchange != null && StreamState.replyOpening(exchange.state))
                {
                    onDecodeHttp2Trailers(traceId, authorization, streamId, headersBuffer, 0, headersSlotOffset);
                }
                else
                {
                    onDecodeHttp2Headers(traceId, authorization, streamId, headersBuffer, 0, headersSlotOffset, endResponse);
                }
                continuationStreamId = 0;

                cleanupHeadersSlotIfNecessary();
            }
        }

        private void onDecodeHttp2Headers(
            long traceId,
            long authorization,
            int streamId,
            DirectBufferEx buffer,
            int offset,
            int limit,
            boolean endResponse)
        {
            final HpackHeaderBlockFW headerBlock = headerBlockRO.wrap(buffer, offset, limit);
            headersDecoder.decodeHeaders(decodeContext, localSettings.headerTableSize, expectDynamicTableSizeUpdate, headerBlock);

            if (headersDecoder.error())
            {
                if (headersDecoder.connectionError != null)
                {
                    onDecodeHttp2Error(traceId, authorization, headersDecoder.connectionError);
                    decoder = decodeHttp2IgnoreAll;
                }
                else
                {
                    doEncodeHttp2RstStream(traceId, streamId, headersDecoder.streamError);

                    final HttpExchange exchange = exchanges.get(streamId);
                    if (exchange != null)
                    {
                        exchange.onResponseInvalid(traceId, authorization);
                    }
                }
            }
            else if (headersDecoder.httpError())
            {
                doEncodeHttp2Headers(traceId, authorization, streamId, headersDecoder.httpErrorHeader, EMPTY_OVERRIDES, true);
            }
            else if (exchanges.containsKey(streamId))
            {
                final Map<String, String> headers = headersDecoder.headers;
                final HttpExchange exchange = exchanges.get(streamId);
                exchange.responseContentLength = headersDecoder.contentLength;

                final HttpBeginExFW beginEx = beginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                        .typeId(httpTypeId)
                        .headers(hs -> writeHeaders(headers, hs))
                        .build();

                exchange.resolveResponse(beginEx);
                final HttpBeginExFW transformedBeginEx = exchange.transformResponseBeginEx(beginEx);
                boolean valid = transformedBeginEx != null;
                if (valid)
                {
                    exchange.doResponseBegin(traceId, authorization, transformedBeginEx);
                    if (endResponse)
                    {
                        exchange.doResponseEnd(traceId, authorization, EMPTY_OCTETS);
                    }
                }
                else
                {
                    exchange.onResponseInvalid(traceId, authorization);
                    doEncodeHttp2RstStream(traceId, streamId, Http2ErrorCode.CANCEL);
                    decoder = decodeHttp2IgnoreAll;
                }
            }
        }

        private void onDecodeHttp2Promise(
            long traceId,
            long authorization,
            int streamId,
            int promisedStreamId,
            DirectBufferEx buffer,
            int offset,
            int limit,
            boolean endPromise)
        {
            final HpackHeaderBlockFW headerBlock = headerBlockRO.wrap(buffer, offset, limit);
            headersDecoder.decodeHeaders(decodeContext, localSettings.headerTableSize, expectDynamicTableSizeUpdate, headerBlock);

            final Map<String, String> headers = headersDecoder.headers;

            if (headersDecoder.error())
            {
                if (headersDecoder.connectionError != null)
                {
                    onDecodeHttp2Error(traceId, authorization, headersDecoder.connectionError);
                    decoder = decodeHttp2IgnoreAll;
                }
                else
                {
                    doEncodeHttp2RstStream(traceId, streamId, headersDecoder.streamError);
                }
            }
            else if (headersDecoder.httpError())
            {
                doEncodeHttp2Headers(traceId, authorization, streamId, headersDecoder.httpErrorHeader, EMPTY_OVERRIDES, true);
            }
            else if (!requestCacheable(headers) || headers.get(AUTHORITY) == null)
            {
                doEncodeHttp2RstStream(traceId, promisedStreamId, Http2ErrorCode.PROTOCOL_ERROR);
            }
            else
            {
                final HttpExchange exchange = exchanges.get(streamId);

                final long promiseId = supplyPromiseId.applyAsLong(exchange.requestId);
                final MessageConsumer sender = supplySender.apply(promiseId);

                final HttpExchange promisedExchange =
                       new HttpExchange(this, sender, exchange.originId, exchange.routedId, promiseId, exchange.sessionId,
                               EMPTY_OVERRIDES, promisedStreamId, 0L, HttpCircuitTable.ADMIT);
                exchanges.put(promisedStreamId, promisedExchange);


                addNewPromise(traceId, promisedStreamId, headers);

                exchange.doResponseFlush(traceId, authorization,
                        ex -> ex.set((b, o, l) -> flushExRW.wrap(b, o, l)
                        .typeId(httpTypeId)
                        .promiseId(promiseId)
                        .promise(hs -> writeHeaders(headers, hs))
                        .build().sizeof()));

                if (endPromise)
                {
                    exchange.doResponseEnd(traceId, authorization, EMPTY_OCTETS);
                }
            }
        }

        private void onDecodeHttp2Trailers(
            long traceId,
            long authorization,
            int streamId,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            final HttpExchange exchange = exchanges.get(streamId);
            if (exchange != null)
            {
                final HpackHeaderBlockFW headerBlock = headerBlockRO.wrap(buffer, offset, limit);
                headersDecoder.decodeTrailers(decodeContext, localSettings.headerTableSize,
                        expectDynamicTableSizeUpdate, headerBlock);

                if (headersDecoder.error())
                {
                    if (headersDecoder.connectionError != null)
                    {
                        onDecodeHttp2Error(traceId, authorization, headersDecoder.connectionError);
                        decoder = decodeHttp2IgnoreAll;
                    }
                    else
                    {
                        doEncodeHttp2RstStream(traceId, streamId, headersDecoder.streamError);
                        exchange.cleanup(traceId, authorization);
                    }
                }
                else
                {
                    final Map<String, String> trailers = headersDecoder.headers;
                    final HttpEndExFW endEx = endExRW.wrap(extBuffer, 0, extBuffer.capacity())
                            .typeId(httpTypeId)
                            .trailers(ts -> trailers.forEach((n, v) -> ts.item(t -> t.name(n).value(v))))
                            .build();

                    exchange.doResponseEnd(traceId, authorization, endEx);
                }
            }
        }

        private void onDecodeHttp2Headers(
            long traceId,
            long authorization,
            Http2HeadersFW http2Headers)
        {
            final int streamId = http2Headers.streamId();
            final int parentStreamId = http2Headers.parentStream();
            final int dataLength = http2Headers.dataLength();

            Http2ErrorCode error = Http2ErrorCode.NO_ERROR;

            if (streamId > maxClientStreamId ||
                    parentStreamId == streamId ||
                    dataLength < 0)
            {
                error = Http2ErrorCode.PROTOCOL_ERROR;
            }

            if (streamsActive[CLIENT_INITIATED] >= localSettings.maxConcurrentStreams)
            {
                error = Http2ErrorCode.REFUSED_STREAM;
            }

            if (error != Http2ErrorCode.NO_ERROR)
            {
                doEncodeHttp2RstStream(traceId, streamId, error);
            }

            final DirectBufferEx dataBuffer = http2Headers.buffer();
            final int dataOffset = http2Headers.dataOffset();

            final boolean endHeaders = http2Headers.endHeaders();
            final boolean endRequest = http2Headers.endStream();

            if (endHeaders)
            {
                onDecodeHttp2Headers(traceId, authorization, streamId, dataBuffer, dataOffset,
                        dataOffset + dataLength, endRequest);
            }
            else
            {
                assert headersSlot == NO_SLOT;
                assert headersSlotOffset == 0;

                headersSlot = headersPool.acquire(initialId);
                if (headersSlot == NO_SLOT)
                {
                    cleanupNetwork(traceId, authorization);
                }
                else
                {
                    final MutableDirectBufferEx headersBuffer = headersPool.buffer(headersSlot);
                    headersBuffer.putBytes(headersSlotOffset, dataBuffer, dataOffset, dataLength);
                    headersSlotOffset = dataLength;

                    continuationStreamId = streamId;
                }
            }
        }

        private void onDecodeHttp2PushPromise(
            long traceId,
            long authorization,
            Http2PushPromiseFW http2PushPromise)
        {
            final int streamId = http2PushPromise.streamId();
            final int promisedStreamId = http2PushPromise.promisedStreamId();
            final int headerLength = http2PushPromise.headersLength();

            Http2ErrorCode error = Http2ErrorCode.NO_ERROR;

            if (streamId > maxClientStreamId ||
                    (promisedStreamId & 0x01) == 0x01 ||
                    headerLength < 0)
            {
                error = Http2ErrorCode.PROTOCOL_ERROR;
            }

            if (error != Http2ErrorCode.NO_ERROR)
            {
                doEncodeHttp2RstStream(traceId, streamId, error);
            }

            final DirectBufferEx dataBuffer = http2PushPromise.buffer();
            final int headerOffset = http2PushPromise.headersOffset();

            final boolean endHeaders = http2PushPromise.endHeaders();
            final boolean endRequest = http2PushPromise.endStream();

            if (endHeaders)
            {
                onDecodeHttp2Promise(traceId, authorization, streamId, promisedStreamId, dataBuffer, headerOffset,
                        headerOffset + headerLength, endRequest);
            }
            else
            {
                assert headersSlot == NO_SLOT;
                assert headersSlotOffset == 0;

                headersSlot = headersPool.acquire(initialId);
                if (headersSlot == NO_SLOT)
                {
                    cleanupNetwork(traceId, authorization);
                }
                else
                {
                    final MutableDirectBufferEx headersBuffer = headersPool.buffer(headersSlot);
                    headersBuffer.putBytes(headersSlotOffset, dataBuffer, headerOffset, headerLength);
                    headersSlotOffset = headerLength;

                    continuationStreamId = streamId;
                }
            }
        }

        private void onDecodeHttp2Trailers(
            long traceId,
            long authorization,
            Http2HeadersFW http2Trailers)
        {
            final int streamId = http2Trailers.streamId();
            final int dataLength = http2Trailers.dataLength();

            Http2ErrorCode error = Http2ErrorCode.NO_ERROR;

            if (dataLength < 0)
            {
                error = Http2ErrorCode.PROTOCOL_ERROR;
            }

            if (error != Http2ErrorCode.NO_ERROR)
            {
                doEncodeHttp2RstStream(traceId, streamId, error);
            }

            final DirectBufferEx dataBuffer = http2Trailers.buffer();
            final int dataOffset = http2Trailers.dataOffset();

            final boolean endHeaders = http2Trailers.endHeaders();

            if (endHeaders)
            {
                onDecodeHttp2Trailers(traceId, authorization, streamId, dataBuffer, dataOffset,
                        dataOffset + dataLength);
            }
            else
            {
                assert headersSlot == NO_SLOT;
                assert headersSlotOffset == 0;

                headersSlot = headersPool.acquire(initialId);
                if (headersSlot == NO_SLOT)
                {
                    cleanupNetwork(traceId, authorization);
                }
                else
                {
                    final MutableDirectBufferEx headersBuffer = headersPool.buffer(headersSlot);
                    headersBuffer.putBytes(headersSlotOffset, dataBuffer, dataOffset, dataLength);
                    headersSlotOffset = dataLength;

                    continuationStreamId = streamId;
                }
            }
        }

        private void onDecodeHttp2Settings(
            long traceId,
            long authorization,
            Http2SettingsFW http2Settings)
        {
            if (http2Settings.ack())
            {
                doHttp2SettingsAck(traceId, authorization);
            }
            else
            {
                final int remoteInitialBudget = remoteSettings.initialWindowSize;
                http2Settings.forEach(remoteSettings::apply);

                Http2ErrorCode decodeError = remoteSettings.error();

                if (decodeError == Http2ErrorCode.NO_ERROR)
                {
                    // initial budget can become negative
                    final long remoteInitialCredit = remoteSettings.initialWindowSize - remoteInitialBudget;
                    if (remoteInitialCredit != 0)
                    {
                        for (HttpExchange stream: exchanges.values())
                        {
                            final long newRemoteBudget = stream.remoteBudget + remoteInitialCredit;
                            if (newRemoteBudget > MAX_REMOTE_BUDGET)
                            {
                                decodeError = Http2ErrorCode.FLOW_CONTROL_ERROR;
                                break;
                            }
                            stream.remoteBudget = (int) newRemoteBudget;

                            stream.flushRequestWindow(traceId, 0);
                        }
                    }
                }

                if (decodeError == Http2ErrorCode.NO_ERROR)
                {
                    doEncodeHttp2SettingsAck(traceId, authorization);
                }
                else
                {
                    onDecodeHttp2Error(traceId, authorization, decodeError);
                    decoder = decodeHttp2IgnoreAll;
                }
            }
        }

        private void doHttp2SettingsAck(
            long traceId,
            long authorization)
        {
            final int localInitialCredit = initialSettings.initialWindowSize - localSettings.initialWindowSize;

            // initial budget can become negative
            if (localInitialCredit != 0)
            {
                for (HttpExchange stream: exchanges.values())
                {
                    stream.localBudget += localInitialCredit;
                    stream.flushResponseWindowUpdate(traceId, authorization);
                }
            }

            localSettings.apply(initialSettings);
        }

        private void onDecodeHttp2WindowUpdate(
            long traceId,
            long authorization,
            Http2WindowUpdateFW http2WindowUpdate)
        {
            final int streamId = http2WindowUpdate.streamId();
            final int credit = http2WindowUpdate.size();

            if (streamId == 0)
            {
                remoteSharedBudget += credit;

                // TODO: instead use StreamState.replyClosed(state)
                if (requestCredit != null)
                {
                    flushRequestSharedBudget(traceId);
                }
            }
            else
            {
                final HttpExchange exchange = exchanges.get(streamId);
                if (exchange != null)
                {
                    exchange.onRequestWindowUpdate(traceId, authorization, credit);
                }
            }
        }

        private void onDecodeHttp2Error(
            long traceId,
            long authorization,
            Http2ErrorCode error)
        {
            this.decodeError = error;
            cleanup(traceId, authorization, this::doEncodeHttp2Goaway);
        }

        private void onDecodePing(
            long traceId,
            long authorization,
            Http2PingFW http2Ping)
        {
            if (!http2Ping.ack())
            {
                doEncodeHttp2PingAck(traceId, authorization, http2Ping.payload());
            }
        }

        private void onHttp2DecodeGoaway(
            long traceId,
            long authorization,
            Http2GoawayFW http2Goaway)
        {
            final int lastStreamId = http2Goaway.lastStreamId();

            exchanges.entrySet()
                    .stream()
                    .filter(e -> e.getKey() > lastStreamId)
                    .map(Map.Entry::getValue)
                    .forEach(ex -> ex.cleanup(traceId, authorization));

            remoteSettings.enablePush = 0;
        }

        private void flushRequestSharedBudget(
            long traceId)
        {
            final int requestSharedPadding = http2FramePadding(remoteSharedBudget, remoteSettings.maxFrameSize);
            final long remoteSharedBudgetMax = (long) remoteSharedBudget + requestSharedPadding + initialPad;
            final int requestSharedCredit =
                    Math.min(encodeMax - encodeSlotReserved - requestSharedBudget, initialSharedBudget);
            final long requestSharedBudgetDelta = remoteSharedBudgetMax - (requestSharedBudget + encodeSlotReserved);
            final int initialSharedCredit = (int) Math.min(requestSharedCredit, requestSharedBudgetDelta);

            if (initialSharedCredit > 0 && requestCredit != null)
            {
                requestCredit.capacity(traceId, initialSharedCredit);

                requestSharedBudget += initialSharedCredit;

                assert requestSharedBudget <= encodeMax
                        : String.format("%d <= %d", requestSharedBudget, encodeMax);
            }
        }

        private void doEncodeHttp2Goaway(
                long traceId,
                long authorization)
        {
            final Http2GoawayFW http2Goaway = http2GoawayRW.wrap(frameBuffer, 0, frameBuffer.capacity())
                    .streamId(0)
                    .lastStreamId(0)
                    .errorCode(decodeError)
                    .build();

            doNetworkReservedData(traceId, authorization, 0L, http2Goaway);
            doNetworkEnd(traceId, authorization);
        }

        private void doEncodeHttp2RstStream(
            long traceId,
            int streamId,
            Http2ErrorCode error)
        {
            final Http2RstStreamFW http2RstStream = http2RstStreamRW
                    .wrap(frameBuffer, 0, frameBuffer.capacity())
                    .streamId(streamId)
                    .errorCode(error)
                    .build();

            doNetworkReservedData(traceId, 0L, 0L, http2RstStream);
        }

        private void doEncodeHttp2Headers(
            HttpExchange exchange,
            long traceId,
            long authorization,
            Array32FW<HttpHeaderFW> headers,
            Map<String8FW, String16FW> overrides)
        {
            final boolean endRequest = exchange.requestContentLength == exchange.requestContentObserved &&
                exchange.requestContentLength != NO_CONTENT_LENGTH;

            doEncodeHttp2Headers(traceId, authorization, exchange.streamId, headers, overrides, endRequest);
            exchange.flushResponseWindowUpdate(traceId, authorization);
        }

        private void doEncodeHttp2Headers(
            long traceId,
            long authorization,
            int streamId,
            Array32FW<HttpHeaderFW> headers,
            Map<String8FW, String16FW> overrides,
            boolean endRequest)
        {
            final Http2HeadersFW http2Headers = http2HeadersRW
                    .wrap(frameBuffer, 0, frameBuffer.capacity())
                    .streamId(streamId)
                    .headers(hb -> headersEncoder.encodeHeaders(encodeContext, headers, overrides, hb))
                    .endHeaders()
                    .endStream(endRequest)
                    .build();

            doNetworkHeadersData(traceId, authorization, 0L, http2Headers);
        }

        private void doEncodeHttp2Payload(
            HttpExchange exchange,
            long traceId,
            long authorization,
            int reserved,
            int length,
            OctetsFW payload)
        {
            exchange.requestContentObserved += length;
            exchange.remoteBudget -= length;
            remoteSharedBudget -= length;

            final boolean endRequest = exchange.requestContentLength == exchange.requestContentObserved &&
                exchange.requestContentLength != NO_CONTENT_LENGTH;
            doEncodeHttp2Data(traceId, authorization, reserved, exchange.streamId, payload, endRequest);

            final int remotePaddableMax = Math.min(exchange.remoteBudget, encodeMax);
            final int remotePadding = http2FramePadding(remotePaddableMax, remoteSettings.maxFrameSize);
            final int requestPadding = initialPad + remotePadding;

            final int requestWin = exchange.initialWindow();
            final int minimumClaim = 1024;
            final int requestCreditMin = (requestWin <= requestPadding + minimumClaim)
                    ? 0 : exchange.remoteBudget >> 1;

            exchange.flushRequestWindow(traceId, requestCreditMin);
        }

        private void doEncodeHttp2Data(
            long traceId,
            long authorization,
            int reserved,
            int streamId,
            OctetsFW payload,
            boolean endRequest)
        {
            final DirectBufferEx buffer = payload.buffer();
            final int offset = payload.offset();
            final int limit = payload.limit();

            int frameOffset = 0;
            int progress = offset;
            while (progress < limit)
            {
                final int length = Math.min(limit - progress, remoteSettings.maxFrameSize);
                final Http2DataFW http2Data = http2DataRW
                        .wrap(frameBuffer, frameOffset, frameBuffer.capacity())
                        .streamId(streamId)
                        .endStream(endRequest && progress + length >= limit)
                        .payload(buffer, progress, length)
                        .build();
                frameOffset = http2Data.limit();
                progress += length;
            }

            assert progress == limit;

            doHttp2NetworkData(traceId, authorization, 0L, reserved, frameBuffer, 0, frameOffset);
        }

        private void doEncodeHttp2Trailers(
            HttpExchange exchange,
            long traceId,
            long authorization,
            Array32FW<HttpHeaderFW> trailers)
        {
            if (trailers.isEmpty())
            {
                final Http2DataFW http2Data = http2DataRW.wrap(frameBuffer, 0, frameBuffer.capacity())
                    .streamId(exchange.streamId)
                    .endStream()
                    .build();

                doNetworkReservedData(traceId, authorization, 0L, http2Data);
            }
            else
            {
                final Http2HeadersFW http2Headers = http2HeadersRW
                    .wrap(frameBuffer, 0, frameBuffer.capacity())
                    .streamId(exchange.streamId)
                    .headers(hb -> headersEncoder.encodeTrailers(encodeContext, trailers, hb))
                    .endHeaders()
                    .endStream()
                    .build();

                doNetworkReservedData(traceId, authorization, 0L, http2Headers);
            }
        }

        public void onHttp2NetworkWindow(
            long traceId,
            long authorization,
            long budgetId,
            long acknowledge,
            int maximum,
            int padding)
        {
            int credit = (int) (acknowledge - initialAck) + (maximum - initialMax);
            assert credit >= 0;

            initialAck = acknowledge;
            initialMax = maximum;
            initialPad = padding;

            assert initialAck <= initialSeq;

            if (initialBudgetReserved > 0)
            {
                final int reservedCredit = Math.min(credit, initialBudgetReserved);
                initialBudgetReserved -= reservedCredit;
                credit -= reservedCredit;
            }

            if (credit > 0)
            {
                initialSharedBudget += credit;
                assert initialSharedBudget <= initialMax;
                credit -= credit;
            }

            assert credit == 0;

            encodeNetwork(traceId, authorization, budgetId);

            flushRequestSharedBudget(traceId);
        }

        private void onHttp2ApplicationWindow(
            HttpExchange exchange,
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(exchange.state))
            {
                exchange.flushResponseWindowUpdate(traceId, authorization);
            }
        }

        private void doNetworkHeadersData(
            long traceId,
            long authorization,
            long budgetId,
            Flyweight payload)
        {
            doNetworkHeadersData(traceId, authorization, budgetId, payload.buffer(),
                    payload.offset(), payload.limit());
        }

        private void doNetworkHeadersData(
            long traceId,
            long authorization,
            long budgetId,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            if (encodeHeadersSlotOffset == 0)
            {
                encodeSlotMarkOffset = encodeSlotOffset;
                assert encodeSlotMarkOffset >= 0;

                encodeReservedSlotMarkOffset = encodeReservedSlotOffset;
                assert encodeReservedSlotMarkOffset >= 0;
            }

            encodeHeadersBuffer.putBytes(encodeHeadersSlotOffset, buffer, offset, limit - offset);
            encodeHeadersSlotOffset += limit - offset;
            encodeHeadersSlotTraceId = traceId;

            encodeNetwork(traceId, authorization, budgetId);
        }

        private void encodeNetworkHeaders(
            long authorization,
            long budgetId)
        {
            if (encodeHeadersSlotOffset != 0 &&
                encodeSlotMarkOffset == 0 &&
                encodeReservedSlotMarkOffset == 0)
            {
                final int initialWin = initialMax - initialPendingAck();
                final int maxEncodeLength =
                        encodeHeadersSlotMarkOffset != 0 ? encodeHeadersSlotMarkOffset : encodeHeadersSlotOffset;
                final int encodeLength = Math.max(Math.min(initialWin - initialPad, maxEncodeLength), 0);

                if (encodeLength > 0)
                {
                    final int encodeReserved = encodeLength + initialPad;

                    doData(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                            encodeHeadersSlotTraceId,
                            authorization, budgetId, encodeReserved, encodeHeadersBuffer, 0, encodeLength, EMPTY_OCTETS);

                    initialSeq += encodeReserved;

                    assert initialSeq <= initialAck + initialMax :
                            String.format("%d <= %d + %d", initialSeq, initialAck, initialMax);

                    if (encodeHeadersSlotMarkOffset != 0)
                    {
                        encodeHeadersSlotMarkOffset -= encodeLength;
                        assert encodeHeadersSlotMarkOffset >= 0;
                    }

                    encodeHeadersSlotOffset -= encodeLength;
                    assert encodeHeadersSlotOffset >= 0;

                    if (encodeHeadersSlotOffset > 0)
                    {
                        encodeHeadersBuffer.putBytes(0, encodeHeadersBuffer, encodeLength, encodeHeadersSlotOffset);

                        if (encodeHeadersSlotMarkOffset == 0)
                        {
                            encodeHeadersSlotMarkOffset = encodeHeadersSlotOffset;
                        }
                    }

                    initialBudgetReserved += encodeReserved;
                }
            }
        }

        private void encodeNetworkData(
            long traceId,
            long authorization,
            long budgetId)
        {
            if (encodeSlotOffset != 0 &&
                (encodeSlotMarkOffset != 0 || encodeHeadersSlotOffset == 0 && encodeReservedSlotMarkOffset == 0))
            {
                final int initialWin = initialMax - initialPendingAck();
                final int encodeLengthMax = encodeSlotMarkOffset != 0 ? encodeSlotMarkOffset : encodeSlotOffset;
                final int encodeLength = Math.max(Math.min(initialWin - initialPad, encodeLengthMax), 0);

                if (encodeLength > 0)
                {
                    final int encodeReserved = encodeLength + initialPad;
                    final int encodeReservedMin = (int) (((long) encodeSlotReserved * encodeLength) / encodeSlotOffset);


                    initialSharedBudget -= encodeReserved;
                    encodeSlotReserved -= encodeReservedMin;

                    assert encodeSlot != NO_SLOT;
                    final MutableDirectBufferEx encodeBuffer = bufferPool.buffer(encodeSlot);

                    doData(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                            traceId, authorization, budgetId, encodeReserved, encodeBuffer, 0, encodeLength, EMPTY_OCTETS);

                    initialSeq += encodeReserved;

                    assert initialSeq <= initialAck + initialMax :
                            String.format("%d <= %d + %d", initialSeq, initialAck, initialMax);

                    if (encodeSlotMarkOffset != 0)
                    {
                        encodeSlotMarkOffset -= encodeLength;
                        assert encodeSlotMarkOffset >= 0;
                    }

                    encodeSlotOffset -= encodeLength;
                    assert encodeSlotOffset >= 0;

                    if (encodeSlotOffset > 0)
                    {
                        encodeBuffer.putBytes(0, encodeBuffer, encodeLength, encodeSlotOffset);

                        if (encodeSlotMarkOffset == 0 && encodeHeadersSlotOffset == 0)
                        {
                            encodeSlotMarkOffset += encodeSlotOffset;
                        }
                    }
                    else
                    {
                        cleanupEncodeSlotIfNecessary();

                        if (exchanges.isEmpty() && decoder == decodeHttp2IgnoreAll)
                        {
                            doNetworkEnd(traceId, authorization);
                        }
                    }
                }
            }
        }

        private void doNetworkReservedData(
            long traceId,
            long authorization,
            long budgetId,
            Flyweight payload)
        {
            doNetworkReservedData(traceId, authorization, budgetId, payload.buffer(),
                    payload.offset(), payload.limit());
        }

        private void doNetworkReservedData(
            long traceId,
            long authorization,
            long budgetId,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            encodeReservedBuffer.putBytes(encodeReservedSlotOffset, buffer, offset, limit - offset);
            encodeReservedSlotOffset += limit - offset;
            encodeReservedSlotTraceId = traceId;

            encodeNetwork(traceId, authorization, budgetId);
        }

        private void encodeNetworkReserved(
            long authorization,
            long budgetId)
        {
            if (encodeReservedSlotOffset != 0 &&
                (encodeReservedSlotMarkOffset != 0 || encodeHeadersSlotOffset == 0 && encodeSlotOffset == 0))
            {
                final int initialWin = initialMax - initialPendingAck();
                final int maxEncodeLength =
                        encodeReservedSlotMarkOffset != 0 ? encodeReservedSlotMarkOffset : encodeReservedSlotOffset;
                final int encodeLengthMax = Math.max(Math.min(initialWin - initialPad, maxEncodeLength), 0);
                final int encodeLength = encodeLengthMax < maxEncodeLength
                        ? encodeReservedFramesLimit(encodeLengthMax)
                        : encodeLengthMax;

                if (encodeLength > 0)
                {
                    final int encodeReserved = encodeLength + initialPad;

                    doData(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                            encodeReservedSlotTraceId,
                            authorization, budgetId, encodeReserved, encodeReservedBuffer, 0, encodeLength, EMPTY_OCTETS);

                    initialSeq += encodeReserved;

                    assert initialSeq <= initialAck + initialMax :
                            String.format("%d <= %d + %d", initialSeq, initialAck, initialSeq);

                    if (encodeReservedSlotMarkOffset != 0)
                    {
                        encodeReservedSlotMarkOffset -= encodeLength;
                        assert encodeReservedSlotMarkOffset >= 0;
                    }

                    encodeReservedSlotOffset -= encodeLength;
                    assert encodeReservedSlotOffset >= 0;

                    if (encodeReservedSlotOffset > 0)
                    {
                        encodeReservedBuffer.putBytes(0, encodeReservedBuffer, encodeLength, encodeReservedSlotOffset);

                        if (encodeReservedSlotMarkOffset == 0 &&
                                encodeHeadersSlotOffset == 0 &&
                                encodeSlotOffset == 0)
                        {
                            encodeReservedSlotMarkOffset = encodeReservedSlotOffset;
                        }
                    }

                    initialBudgetReserved += encodeReserved;
                }
            }
        }

        private int encodeReservedFramesLimit(
            int maxLimit)
        {
            int progress = 0;

            final Http2PrefaceFW preface = encodePrefaceRO.tryWrap(encodeReservedBuffer, 0, maxLimit);
            if (preface != null && !preface.error())
            {
                progress = preface.limit();
            }

            Http2FrameInfoFW frameInfo = encodeFrameInfoRO.tryWrap(encodeReservedBuffer, progress, maxLimit);
            while (frameInfo != null && frameInfo.limit() + frameInfo.length() <= maxLimit)
            {
                progress = frameInfo.limit() + frameInfo.length();
                frameInfo = encodeFrameInfoRO.tryWrap(encodeReservedBuffer, progress, maxLimit);
            }

            return progress;
        }

        private void encodeNetwork(
            long traceId,
            long authorization,
            long budgetId)
        {
            encodeNetworkHeaders(authorization, budgetId);
            encodeNetworkData(traceId, authorization, budgetId);
            encodeNetworkReserved(authorization, budgetId);
        }

        private int nextStreamId()
        {
            maxClientStreamId = maxClientStreamId + 2;
            return maxClientStreamId;
        }

        private boolean canServe(
            String scheme,
            String authority)
        {
            return Objects.equals(this.scheme, scheme) &&
                (Objects.equals(this.authority, authority) ||
                 encoder == HttpEncoder.HTTP_2 && serviceableNames.contains(authority));
        }

        private boolean available(
            SortedSet<HttpVersion> versions)
        {
            return encoder == HttpEncoder.HTTP_2 ||
                !StreamState.replyOpened(state) && versions.contains(HTTP_2) ||
                exchange == null && httpQueueSlotLimit == 0;
        }

        private boolean reusable()
        {
            return !StreamState.replyOpened(state) ||
                encoder == HttpEncoder.HTTP_2 ||
                exchange == null && (encoder == HttpEncoder.HTTP_1_1 || encoder == HttpEncoder.H2C);
        }

        // dequeuing calls out to the exchange, which can close and re-enter here. A nested
        // drain releases the queue slot and zeroes the offset that the outer frame is about
        // to advance, leaving that frame pointing past a slot that is no longer there, and
        // re-wraps the shared entry flyweight the outer frame still holds. One frame owns
        // the queue for the duration; whatever a nested call would have drained is still
        // reached by the loop below, which re-reads the offset on every pass.
        private void flushNext()
        {
            if (flushing)
            {
                return;
            }

            flushing = true;

            dequeue:
            while (httpQueueSlotOffset != httpQueueSlotLimit)
            {
                final MutableDirectBufferEx httpQueueBuffer = bufferPool.buffer(httpQueueSlot);
                final HttpQueueEntryFW queueEntry = queueEntryRO
                    .wrap(httpQueueBuffer, httpQueueSlotOffset, httpQueueSlotLimit);
                final int streamId = queueEntry.streamId();
                final long traceId = queueEntry.traceId();
                final long authorization = queueEntry.authorization();
                final HttpExchange httpExchange = exchanges.get(streamId);
                HttpClient client = null;

                if (httpExchange != null)
                {
                    final HttpEncoder encoder = httpExchange.client.encoder;
                    if (encoder == HttpEncoder.HTTP_1_1 && httpExchange.client.exchange != null)
                    {
                        break dequeue;
                    }

                    client = encoder == HttpEncoder.HTTP_2 ||
                            encoder == HttpEncoder.HTTP_1_1 && httpExchange.client.exchange == null ||
                            encoder == HttpEncoder.H2C ?
                            httpExchange.client : pool.supplyClient(httpExchange.client.scheme, httpExchange.client.authority);

                    if (client != null)
                    {
                        httpExchange.doRequestBegin(traceId, authorization, queueEntry.value());
                        httpExchange.remoteBudget = httpExchange.client.remoteSettings.initialWindowSize;
                        httpExchange.client.encoder.onApplicationBegin(httpExchange.client, httpExchange, traceId, authorization);
                    }
                    else
                    {
                        httpExchange.doResponseAbort(traceId, authorization, EMPTY_OCTETS);
                    }
                }
                httpQueueSlotOffset += queueEntry.sizeof();

                if (client != null && client.encoder == HttpEncoder.H2C)
                {
                    break dequeue;
                }
            }

            cleanupQueueSlotIfNecessary();

            flushing = false;
        }

        private void cleanupQueueSlotIfNecessary()
        {
            if (httpQueueSlot != NO_SLOT && httpQueueSlotOffset == httpQueueSlotLimit)
            {
                bufferPool.release(httpQueueSlot);
                httpQueueSlot = NO_SLOT;
                httpQueueSlotOffset = 0;
                httpQueueSlotLimit = 0;
            }
        }

        private boolean acquireQueueSlotIfNecessary()
        {
            if (httpQueueSlot == NO_SLOT)
            {
                httpQueueSlot = bufferPool.acquire(routedId);
            }

            return httpQueueSlot != NO_SLOT;
        }

        private int availableSlotSize()
        {
            return bufferPool.slotCapacity() - httpQueueSlotLimit;
        }

        private void cleanup(
            long traceId,
            long authorization,
            LongLongConsumer cleanupHandler)
        {
            assert this.cleanupHandler == null;
            this.cleanupHandler = cleanupHandler;
            cleanupStreams(traceId, authorization);
        }

        private void cleanupStreams(
            long traceId,
            long authorization)
        {
            int remaining = config.concurrentStreamsCleanup();
            for (Iterator<HttpExchange> iterator = exchanges.values().iterator();
                    iterator.hasNext() && remaining > 0; remaining--)
            {
                final HttpExchange stream = iterator.next();
                if (stream.client == this)
                {
                    stream.cleanup(traceId, authorization);
                }
            }

            cleanupQueueSlotIfNecessary();

            cleanupHandler.accept(traceId, authorization);
        }

        private void cleanupNetwork(
            long traceId,
            long authorization)
        {
            cleanup(traceId, authorization, this::doNetworkResetAndAbort);
        }

        private void doNetworkResetAndAbort(
            long traceId,
            long authorization)
        {
            doNetworkReset(traceId, authorization);
            doNetworkAbort(traceId, authorization);
        }

        private void cleanupDecodeSlotIfNecessary()
        {
            if (decodeSlot != NO_SLOT)
            {
                bufferPool.release(decodeSlot);
                decodeSlot = NO_SLOT;
                decodeSlotOffset = 0;
                decodeSlotReserved = 0;
            }
        }

        private void cleanupEncodeSlotIfNecessary()
        {
            if (encodeSlot != NO_SLOT)
            {
                bufferPool.release(encodeSlot);
                encodeSlot = NO_SLOT;
                encodeSlotOffset = 0;
            }
        }

        private void cleanupHeadersSlotIfNecessary()
        {
            if (headersSlot != NO_SLOT)
            {
                bufferPool.release(headersSlot);
                headersSlot = NO_SLOT;
                headersSlotOffset = 0;
            }
        }

    }


    private final class HttpExchange
    {
        private final HttpClient client;
        private final Map<String8FW, String16FW> overrides;
        private final int streamId;
        private final long originId;
        private final long routedId;
        private final long requestId;
        private final long responseId;
        private final long sessionId;
        private final long circuitId;
        private final long probe;
        private int requestContentLength;
        private int requestContentObserved;

        private long responseContentLength;
        private long responseContentObserved;
        private int localBudget;
        private int remoteBudget;

        private long requestSeq;
        private long requestAck;
        private int requestMax;
        private long requestAuth;

        private MessageConsumer application;
        private BudgetDebit responseDebit;
        private long responseSeq;
        private long responseAck;
        private int responseMax;
        private long responseAuth;
        private long responseBud;
        private int responsePad;

        private int state;

        private boolean requestChunked;
        private int requestRemaining;

        private final HttpBindingConfig binding;
        private HttpRequestType requestType;
        private HttpRequestType.Response response;
        private HttpModel content;
        private boolean responseContentInited;

        private boolean responseEventStream;
        private boolean responseWindowed;
        private boolean responseFramingDecided;
        private boolean responseFraming;
        private boolean responseEndPending;
        private boolean responseEventInvalid;
        private int responseCapabilities;

        private int eventSlot = NO_SLOT;
        private int eventSlotOffset;
        private int eventFrameSlot = NO_SLOT;
        private int eventFrameFlags;
        private int eventFramePayloadLength;
        private int eventFrameExtensionLength;
        private HttpEventDecoder eventDecoder;
        private boolean decodedLineEmpty;
        private HttpEventFieldName decodedFieldName;
        private int decodedDataLines;
        private int decodedDataFlags;
        private String8FW decodedId = EVENT_FIELD_VALUE_NULL;
        private String8FW decodedType = EVENT_FIELD_VALUE_NULL;
        private String8FW decodedRetry = EVENT_FIELD_VALUE_NULL;
        private OctetsFW decodedData;

        private HttpExchange(
            HttpClient client,
            MessageConsumer application,
            long originId,
            long routedId,
            long requestId,
            long authorization,
            Map<String8FW, String16FW> overrides,
            int streamId,
            long circuitId,
            long probe)
        {
            this.client = client;
            this.application = application;
            this.originId = originId;
            this.routedId = routedId;
            this.requestId = requestId;
            this.sessionId = authorization;
            this.circuitId = circuitId;
            this.probe = probe;
            this.responseId = supplyReplyId.applyAsLong(requestId);
            this.overrides = overrides;
            this.streamId = streamId;
            this.localBudget = client.localSettings.initialWindowSize;
            this.binding = bindings.get(client.pool.bindingId);
            this.eventDecoder = decodeEventBom;
        }

        private int initialWindow()
        {
            return requestMax - (int)(requestSeq - requestAck);
        }

        private int replyWindow()
        {
            return responseMax - (int)(responseSeq - responseAck);
        }

        private void onApplication(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onRequestBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onRequestData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onRequestEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onRequestAbort(abort);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onRequestFlush(flush);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onResponseReset(reset);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onResponseWindow(window);
                break;
            }
        }

        private void onRequestBegin(
            BeginFW begin)
        {
            final HttpBeginExFW beginEx = begin.extension().get(beginExRO::tryWrap);
            final Array32FW<HttpHeaderFW> headers = beginEx != null ? beginEx.headers() : DEFAULT_HEADERS;

            final long traceId = begin.traceId();
            final long authorization = begin.authorization();
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();

            assert acknowledge <= sequence;
            assert sequence >= requestSeq;
            assert acknowledge >= requestAck;

            requestSeq = sequence;
            requestAck = acknowledge;
            requestAuth = authorization;

            state = StreamState.openingInitial(state);

            if ((streamId & 0x01) == 0x01)
            {
                final HttpHeaderFW method = headers.matchFirst(header ->
                    HEADER_METHOD.equals(header.name()));

                boolean isBodilessMethod = method != null &&
                    (METHOD_HEAD.equals(method.value()) ||
                    METHOD_GET.equals(method.value()) ||
                    METHOD_DELETE.equals(method.value()));

                final HttpHeaderFW contentLengthHeader = headers.matchFirst(header ->
                        HEADER_CONTENT_LENGTH.equals(header.name()));

                requestContentLength = contentLengthHeader != null
                    ? (int) HttpUtil.parseLength(contentLengthHeader.value().value(), Integer.MAX_VALUE)
                    : isBodilessMethod ? 0 : NO_CONTENT_LENGTH;

                final HttpHeaderFW authorityHeader = headers.matchFirst(header ->
                    HEADER_AUTHORITY.equals(header.name()));
                final String authority = authorityHeader != null ? authorityHeader.value().asString() : null;

                client.doNetworkBegin(traceId, authorization, 0, authority);

                if (StreamState.replyOpened(client.state))
                {
                    doRequestBegin(traceId, authorization, begin.extension());
                }
                else
                {
                    client.acquireQueueSlotIfNecessary();
                    final MutableDirectBufferEx httpQueueBuffer = bufferPool.buffer(client.httpQueueSlot);
                    final int headerSlotLimit = client.httpQueueSlotLimit;
                    final HttpQueueEntryFW queueEntry = queueEntryRW
                            .wrap(httpQueueBuffer, headerSlotLimit, httpQueueBuffer.capacity())
                            .streamId(streamId)
                            .traceId(traceId)
                            .authorization(authorization)
                            .value(beginEx.buffer(), beginEx.offset(), beginEx.sizeof())
                            .build();

                    client.httpQueueSlotLimit += queueEntry.sizeof();
                }
            }

            if (StreamState.replyOpened(client.state))
            {
                remoteBudget = client.remoteSettings.initialWindowSize;
                client.encoder.onApplicationBegin(client, this, traceId, authorization);
            }
        }

        private void doRequestBegin(
            long traceId,
            long authorization,
            OctetsFW extension)
        {
            final HttpBeginExFW beginEx = extension.get(beginExRO::tryWrap);
            final Array32FW<HttpHeaderFW> headers = beginEx != null ? beginEx.headers() : DEFAULT_HEADERS;

            this.requestType = binding.resolveRequestType(beginEx);

            if (client.encoder != HttpEncoder.HTTP_2)
            {
                client.exchange = this;
            }

            final Map<String8FW, String16FW> requestOverrides = resolveOverrides(authorization, headers);
            client.encoder.doEncodeRequestHeaders(client, this, traceId, authorization, 0, headers, requestOverrides);
        }

        private Map<String8FW, String16FW> resolveOverrides(
            long authorization,
            Array32FW<HttpHeaderFW> headers)
        {
            Map<String8FW, String16FW> resolved = overrides;

            final GuardHandler guard = binding.guard;
            if (guard != null && (authorization & GuardHandler.MASK_AUTHORIZED) != 0L)
            {
                final String credential = guard.credentials(authorization);

                if (credential != null)
                {
                    Map<String8FW, String16FW> merged = null;

                    final String injectedHeader = binding.inject.apply(credential);
                    if (injectedHeader != null)
                    {
                        merged = new LinkedHashMap<>(overrides);
                        merged.put(binding.injectHeader, new String16FW(injectedHeader));
                    }

                    final String injectedCookie = binding.injectCookie.apply(credential);
                    if (injectedCookie != null)
                    {
                        final String existingCookie = resolveHeaderValue(overrides, headers, HEADER_COOKIE);
                        final String cookie = existingCookie != null
                            ? existingCookie + "; " + injectedCookie
                            : injectedCookie;
                        merged = merged != null ? merged : new LinkedHashMap<>(overrides);
                        merged.put(HEADER_COOKIE, new String16FW(cookie));
                    }

                    final String injectedQuery = binding.injectQuery.apply(credential);
                    if (injectedQuery != null)
                    {
                        final String existingPath = resolveHeaderValue(overrides, headers, HEADER_PATH);
                        if (existingPath != null)
                        {
                            final String path = existingPath +
                                (existingPath.indexOf('?') != -1 ? '&' : '?') + injectedQuery;
                            merged = merged != null ? merged : new LinkedHashMap<>(overrides);
                            merged.put(HEADER_PATH, new String16FW(path));
                        }
                    }

                    if (merged != null)
                    {
                        resolved = merged;
                    }
                }
            }

            return resolved;
        }

        private String resolveHeaderValue(
            Map<String8FW, String16FW> overrides,
            Array32FW<HttpHeaderFW> headers,
            String8FW name)
        {
            final String16FW override = overrides.get(name);
            String value = null;
            if (override != null)
            {
                value = override.asString();
            }
            else
            {
                final HttpHeaderFW header = headers.matchFirst(h -> name.equals(h.name()));
                if (header != null)
                {
                    value = header.value().asString();
                }
            }
            return value;
        }

        private void onRequestFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final long traceId = flush.traceId();
            final long authorization = flush.authorization();
            final long budgetId = flush.budgetId();
            final int reserved = flush.reserved();
            final OctetsFW extension = flush.extension();

            assert acknowledge <= sequence;
            assert sequence >= requestSeq;

            requestSeq = sequence;
            requestAuth = authorization;

            assert requestAck <= requestSeq;

            if (requestSeq > requestAck + client.initialMax)
            {
                doRequestReset(traceId, authorization);
                client.doNetworkAbort(traceId, authorization);
            }
            else
            {
                client.doNetFlush(traceId, budgetId, reserved, extension);
            }
        }

        private void onRequestData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long authorization = data.authorization();
            final int reserved = data.reserved();

            assert acknowledge <= sequence;
            assert sequence >= requestSeq;

            requestSeq = sequence + reserved;
            requestAuth = authorization;

            assert requestAck <= requestSeq;
            client.requestSharedBudget -= reserved;

            if (requestSeq > requestAck + requestMax)
            {
                doRequestReset(traceId, authorization);
                client.doNetworkAbort(traceId, authorization);
            }
            else
            {
                final int flags = data.flags();
                final long budgetId = data.budgetId();
                final int length = data.length();
                final OctetsFW payload = data.payload();

                client.encoder.doEncodeRequestData(client, this, traceId, authorization,
                        flags, budgetId, reserved, length, payload);
            }
        }

        private void onRequestEnd(
            EndFW end)
        {
            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();
            final long traceId = end.traceId();
            final long authorization = end.authorization();
            final long budgetId = end.budgetId();
            final int reserved = end.reserved();

            assert acknowledge <= sequence;
            assert sequence >= requestSeq;

            requestSeq = sequence + reserved;
            requestAuth = authorization;

            assert requestAck <= requestSeq;

            assert requestAck <= requestSeq;
            client.requestSharedBudget -= reserved;

            final boolean alreadyClosed = StreamState.initialClosed(state);
            state = StreamState.closeInitial(state);

            if (!alreadyClosed && (streamId & 0x01) == 0x01)
            {
                final HttpEndExFW endEx = end.extension().get(endExRO::tryWrap);
                final Array32FW<HttpHeaderFW> trailers = endEx != null ? endEx.trailers() : DEFAULT_TRAILERS;

                client.encoder.doEncodeRequestEnd(client, this, traceId, authorization, budgetId, trailers);
            }
        }

        private void onRequestAbort(
            AbortFW abort)
        {
            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            assert acknowledge <= sequence;
            assert sequence >= requestSeq;

            requestSeq = sequence;
            requestAuth = authorization;

            assert requestAck <= requestSeq;

            state = StreamState.closeInitial(state);
            client.encoder.doEncodeRequestAbort(client, this, traceId, authorization);
        }

        private void doRequestReset(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);
                doReset(application, originId, routedId, requestId, requestSeq, requestAck,
                        state, client.initialMax, traceId, authorization);

                if (StreamState.closed(state))
                {
                    onExchangeClosed();
                }
            }
        }

        private void doRequestWindow(
            long traceId)
        {
            if (StreamState.initialClosed(state))
            {
                return;
            }

            final long requestAckMax = Math.max(requestSeq - client.initialPendingAck() - client.encodeSlotOffset, requestAck);
            final int requestMaxMin = Math.max(client.initialMax, requestMax - (int) (requestAckMax - requestAck));

            if (requestAckMax > requestAck ||
                requestMaxMin > requestMax && client.encodeSlotOffset == 0)
            {
                requestAck = requestAckMax;
                assert requestAck <= requestSeq;

                requestMax = requestMaxMin;
                assert requestMax >= 0;

                state = StreamState.openInitial(state);

                doWindow(application, originId, routedId, requestId, requestSeq, requestAck, state, requestMax,
                    traceId, requestAuth, client.initialBudgetId, client.initialPad, CAPABILITY_FRAMING_MASK);
            }
        }

        private void doResponseBegin(
            long traceId,
            long authorization,
            HttpBeginExFW beginEx)
        {
            state = StreamState.openingReply(state);

            if (circuitId != 0L)
            {
                onCircuitOutcome(traceId, beginEx.headers());
            }

            responseEventStream = isEventStream(beginEx);

            doBegin(application, originId, routedId, responseId, responseSeq, responseAck, state, responseMax,
                    traceId, authorization, 0, beginEx);

            if (responseEventStream && responseWindowed)
            {
                decideResponseFraming();
            }
        }

        private void onCircuitOutcome(
            long traceId,
            Array32FW<HttpHeaderFW> headers)
        {
            final long now = clock.millis();
            final HttpHeaderFW status = headers.matchFirst(h -> HEADER_STATUS.equals(h.name()));
            final int statusCode = status != null ? parseStatusCode(status.value().value()) : 0;
            final long retryAfter = statusCode == 429 || statusCode == 503 ? parseRetryAfter(headers, now) : 0L;

            if (retryAfter > 0L)
            {
                circuits.retryAfter(traceId, routedId, originId, circuitId, probe, retryAfter, now);
            }
            else if (statusCode == 429 || statusCode >= 500)
            {
                circuits.fail(traceId, routedId, originId, circuitId, probe, now);
            }
            else
            {
                circuits.succeed(traceId, routedId, originId, circuitId, probe, now);
            }
        }

        private void decideResponseFraming()
        {
            responseFramingDecided = true;
            responseFraming = (responseCapabilities & CAPABILITY_FRAMING_MASK) != 0;
        }

        private int doResponseData(
            long traceId,
            long authorization,
            int flags,
            DirectBufferEx buffer,
            int offset,
            int limit,
            Flyweight extension)
        {
            int progress;

            if (responseEventStream && !responseFramingDecided)
            {
                progress = offset;
            }
            else if (responseFraming)
            {
                progress = doResponseEvents(traceId, authorization, buffer, offset, limit);
            }
            else if (content == HttpModel.NONE)
            {
                final int responseNoAck = (int)(responseSeq - responseAck);
                final int lengthMax = Math.max(responseMax - responseNoAck - responsePad, 0);
                int length = Math.min(lengthMax, limit - offset);
                int reserved = length + responsePad;

                if (responseDebit != null && length > 0)
                {
                    final int minimum = reserved; // TODO: fragmentation
                    reserved = responseDebit.claim(traceId, minimum, reserved);
                    length = Math.max(reserved - responsePad, 0);
                }

                if (length > 0)
                {
                    doData(application, originId, routedId, responseId, responseSeq, responseAck, state, requestMax,
                            traceId, authorization, responseBud,
                            reserved, buffer, offset, length, extension);

                    responseSeq += reserved;
                    localBudget -= length;

                    assert responseSeq <= responseAck + responseMax;
                }

                progress = offset + length;
            }
            else
            {
                final int responseNoAck = (int)(responseSeq - responseAck);
                final int lengthMax = Math.max(responseMax - responseNoAck - responsePad, 0);
                final int dstMax = Math.min(lengthMax, modelBuffer.capacity());
                final int consumed =
                    content.transform(traceId, routedId, authorization, flags, buffer, offset, limit, dstMax);

                if (consumed < 0)
                {
                    progress = -1;
                }
                else
                {
                    final int produced = content.produced();

                    if (produced > 0)
                    {
                        int reserved = produced + responsePad;

                        if (responseDebit != null)
                        {
                            final int minimum = reserved; // TODO: fragmentation
                            reserved = responseDebit.claim(traceId, minimum, reserved);
                        }

                        doData(application, originId, routedId, responseId, responseSeq, responseAck, state, requestMax,
                                traceId, authorization, responseBud,
                                reserved, content.buffer(), 0, produced, extension);

                        responseSeq += reserved;
                        localBudget -= produced;

                        assert responseSeq <= responseAck + responseMax;
                    }

                    progress = offset + consumed;
                }
            }

            return progress;
        }

        private void doResponseFlush(
            long traceId,
            long authorization,
            Consumer<OctetsFW.Builder> extension)
        {
            doFlush(application, originId, routedId, responseId, responseSeq, responseAck, state, requestMax,
                    traceId, authorization, responseBud, 0, extension);
        }

        private void doResponseEnd(
            long traceId,
            long authorization,
            Flyweight extension)
        {
            if (responseFraming && (eventSlot != NO_SLOT || eventFrameSlot != NO_SLOT))
            {
                responseEndPending = true;
                decodeEvents(traceId, authorization);
            }
            else
            {
                closeResponse(traceId, authorization, extension);
            }
        }

        private void closeResponse(
            long traceId,
            long authorization,
            Flyweight extension)
        {
            if (!StreamState.replyClosed(state))
            {
                cleanupEventSlot();

                if (StreamState.replyClosing(client.state))
                {
                    client.doNetworkEnd(traceId, authorization);
                }

                state = StreamState.closeReply(state);
                doEnd(application, originId, routedId, responseId, responseSeq, responseAck, state, requestMax,
                        traceId, authorization, extension);

                if (StreamState.closed(state))
                {
                    onExchangeClosed();
                }
            }
        }

        private void doResponseAbort(
            long traceId,
            long authorization,
            Flyweight extension)
        {
            doResponseAbort(traceId, authorization, extension, HEADERS_503_RETRY_AFTER);
        }

        private void doResponseAbort(
            long traceId,
            long authorization,
            Flyweight extension,
            Array32FW<HttpHeaderFW> unopenedHeaders)
        {
            if (!StreamState.replyClosed(state))
            {
                cleanupEventSlot();

                if (StreamState.replyOpening(state))
                {
                    state = StreamState.abortingReply(state);
                    state = StreamState.closeReply(state);
                    doAbort(application, originId, routedId, responseId, responseSeq, responseAck, state, requestMax,
                            traceId, authorization, extension);
                }
                else
                {
                    HttpBeginExFW beginEx = beginExRW.wrap(codecBuffer, 0, codecBuffer.capacity())
                            .typeId(httpTypeId)
                            .headers(unopenedHeaders)
                            .build();
                    doResponseBegin(traceId, authorization, beginEx);
                    doResponseEnd(traceId, authorization, EMPTY_OCTETS);
                }
            }
        }

        private void onResponseReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();
            final long authorization = reset.authorization();

            state = StreamState.closeReply(state);
            cleanupEventSlot();
            if (StreamState.closed(state))
            {
                onExchangeClosed();
            }
            client.encoder.doEncodeResponseReset(client, this, traceId, authorization);
        }

        private void onResponseWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final long traceId = window.traceId();
            final long authorization = window.authorization();
            final long budgetId = window.budgetId();
            final int maximum = window.maximum();
            final int padding = window.padding();

            assert acknowledge <= sequence;
            assert acknowledge >= responseAck;
            assert maximum >= responseMax;

            responseAck = acknowledge;
            responseMax = maximum;
            responseAuth = authorization;
            responseBud = budgetId;
            responsePad = padding;
            responseCapabilities = window.capabilities();
            responseWindowed = true;

            client.replyPad = Math.max(responsePad, client.replyPad);

            assert responseAck <= responseSeq;

            state = StreamState.openReply(state);

            if (responseBud != 0L && responseDebit == null)
            {
                responseDebit = context.supplyDebit(responseId, budgetId, this::onResponseFlush);
                responseDebit.declare(traceId, 0, 0);
            }

            if (responseEventStream && !responseFramingDecided)
            {
                decideResponseFraming();
            }

            decodeEvents(traceId, authorization);

            client.decodeNetworkIfBuffered(traceId, authorization);

            client.encoder.onApplicationWindow(client, this, traceId, authorization);
        }

        private void onResponseFlush(
            long traceId)
        {
            decodeEvents(traceId, responseAuth);

            client.decodeNetworkIfBuffered(traceId, responseAuth);
        }

        private void onExchangeClosed()
        {
            final HttpExchange exchange = this.client.exchanges.remove(streamId);
            if (exchange != null)
            {
                client.exchange = null;
                client.flushNext();
            }
        }

        private void onRequestWindowUpdate(
            long traceId,
            long authorization,
            int size)
        {
            final long newRemoteBudget = (long) remoteBudget + size;

            if (newRemoteBudget > MAX_REMOTE_BUDGET)
            {
                client.doEncodeHttp2RstStream(traceId, streamId, Http2ErrorCode.FLOW_CONTROL_ERROR);
                cleanup(traceId, authorization);
            }
            else
            {
                remoteBudget = (int) newRemoteBudget;
                flushRequestWindow(traceId, 0);
            }
        }

        private void flushRequestWindow(
            long traceId,
            int requestCreditMin)
        {
            if (!StreamState.initialClosed(state))
            {
                final int remotePaddableMax = Math.min(remoteBudget, encodeMax);
                final int remotePad = http2FramePadding(remotePaddableMax, client.remoteSettings.maxFrameSize);
                final int requestPad = client.initialPad + remotePad;
                final int newRequestWin = remotePaddableMax;
                final int requestWin = requestMax - (int)(requestSeq - requestAck);
                final int requestCredit = newRequestWin - requestWin;

                if (requestCredit >= 0 && requestCredit >= requestCreditMin &&
                    (newRequestWin > requestPad || !StreamState.initialOpened(state)))
                {
                    final int requestNoAck = (int)(requestSeq - requestAck);
                    final int requestAcked = Math.min(requestNoAck, requestCredit);

                    requestAck += requestAcked;
                    assert requestAck <= requestSeq;

                    requestMax = newRequestWin + (int)(requestSeq - requestAck);
                    assert requestMax >= 0;

                    state = StreamState.openInitial(state);

                    doWindow(application, originId, routedId, requestId, requestSeq, requestAck, state, requestMax,
                        traceId, sessionId, client.initialBudgetId, requestPad, CAPABILITY_FRAMING_MASK);
                }
            }
        }

        private void flushResponseWindowUpdate(
            long traceId,
            long authorization)
        {
            final int replyWindow = replyWindow();
            final int size = replyWindow - localBudget;
            if (size > 0)
            {
                localBudget = replyWindow;
                client.doEncodeHttp2WindowUpdates(traceId, authorization, streamId, size);
            }
        }

        private void cleanup(
            long traceId,
            long authorization)
        {
            doRequestReset(traceId, authorization);
            doResponseAbort(traceId, authorization, EMPTY_OCTETS);
        }

        private int doResponseEvents(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            int progress = -1;

            if (eventSlot == NO_SLOT)
            {
                final int decoded = decodeEventBytes(traceId, authorization, buffer, offset, limit);
                final int remaining = limit - decoded;

                progress = limit;

                if (remaining > 0)
                {
                    eventSlot = eventPool.acquire(responseId);

                    if (eventSlot != NO_SLOT)
                    {
                        final int length = Math.min(remaining, eventPool.slotCapacity());

                        eventPool.buffer(eventSlot).putBytes(0, buffer, decoded, length);
                        eventSlotOffset = length;

                        final boolean stalled = length == eventPool.slotCapacity() && decoded == offset && eventCredit() > 0;

                        progress = stalled ? -1 : decoded + length;
                    }
                    else
                    {
                        progress = -1;
                    }
                }

                if (progress >= 0)
                {
                    localBudget -= progress - offset;
                }
            }
            else
            {
                final MutableDirectBufferEx slotBuffer = eventPool.buffer(eventSlot);
                final int length = Math.min(limit - offset, eventPool.slotCapacity() - eventSlotOffset);
                final int slotOffsetBefore = eventSlotOffset;

                slotBuffer.putBytes(eventSlotOffset, buffer, offset, length);
                eventSlotOffset += length;
                localBudget -= length;

                decodeEvents(traceId, authorization);

                final boolean stalled = eventSlot != NO_SLOT &&
                    eventSlotOffset == eventPool.slotCapacity() &&
                    eventSlotOffset >= slotOffsetBefore + length &&
                    eventCredit() > 0;

                progress = stalled ? -1 : offset + length;
            }

            return responseEventInvalid ? -1 : progress;
        }

        private void decodeEvents(
            long traceId,
            long authorization)
        {
            flushEventFrame(traceId, authorization);

            if (responseFraming && eventSlot != NO_SLOT && eventFrameSlot == NO_SLOT)
            {
                final MutableDirectBufferEx slotBuffer = eventPool.buffer(eventSlot);
                final int limit = eventSlotOffset;
                final int progress = decodeEventBytes(traceId, authorization, slotBuffer, 0, limit);

                if (progress < limit)
                {
                    slotBuffer.putBytes(0, slotBuffer, progress, limit - progress);
                    eventSlotOffset = limit - progress;
                }
                else
                {
                    cleanupEventSlot();
                }
            }

            if (responseEndPending && eventFrameSlot == NO_SLOT && (eventSlot == NO_SLOT || eventCredit() > 0))
            {
                responseEndPending = false;
                closeResponse(traceId, authorization, EMPTY_OCTETS);
            }
        }

        private int decodeEventBytes(
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            HttpEventDecoder previous = null;
            int progress = offset;
            while (progress <= limit && previous != eventDecoder && eventFrameSlot == NO_SLOT)
            {
                previous = eventDecoder;
                progress = eventDecoder.decode(this, traceId, authorization, buffer, progress, limit);
            }

            if (eventFrameSlot == NO_SLOT)
            {
                doEncodeEventFragment(traceId, authorization);
            }

            return progress;
        }

        private int eventCredit()
        {
            return eventFrameSlot == NO_SLOT ? responseMax - (int)(responseSeq - responseAck) - responsePad : 0;
        }

        private void onDecodedEventFragment(
            long traceId,
            long authorization,
            int flags,
            String8FW id,
            String8FW type,
            String8FW retry,
            OctetsFW data)
        {
            final Flyweight dataEx =
                id != EVENT_FIELD_VALUE_NULL ||
                type != EVENT_FIELD_VALUE_NULL ||
                retry != EVENT_FIELD_VALUE_NULL
                    ? eventDataEx(id, type, retry)
                    : EMPTY_OCTETS;

            OctetsFW payload = data;

            if (decodedDataLines > 1 && decodedData != null)
            {
                eventLineBuffer.putByte(0, (byte) EVENT_LINE_LF);
                eventLineBuffer.putBytes(1, data.buffer(), data.offset(), data.sizeof());
                payload = eventLineDataRO.wrap(eventLineBuffer, 0, 1 + data.sizeof());
            }

            doResponseEventData(traceId, authorization, flags, payload, dataEx);
        }

        private Flyweight eventDataEx(
            String8FW id,
            String8FW type,
            String8FW retry)
        {
            dataExRW.wrap(extBuffer, 0, extBuffer.capacity()).typeId(httpTypeId);

            if (type != EVENT_FIELD_VALUE_NULL)
            {
                final DirectBufferEx value = type.value();

                dataExRW.headersItem(h -> h.name(HEADER_EVENT_TYPE).value(value, 0, value != null ? value.capacity() : 0));
            }

            if (id != EVENT_FIELD_VALUE_NULL)
            {
                final DirectBufferEx value = id.value();

                dataExRW.headersItem(h -> h.name(HEADER_EVENT_ID).value(value, 0, value != null ? value.capacity() : 0));
            }

            if (retry != EVENT_FIELD_VALUE_NULL)
            {
                final DirectBufferEx value = retry.value();

                dataExRW.headersItem(h -> h.name(HEADER_EVENT_RETRY).value(value, 0, value != null ? value.capacity() : 0));
            }

            return dataExRW.build();
        }

        private void doResponseEventData(
            long traceId,
            long authorization,
            int flags,
            OctetsFW payload,
            Flyweight extension)
        {
            OctetsFW validated = payload;

            if (content != HttpModel.NONE && payload != null)
            {
                final int consumed = content.transform(traceId, routedId, authorization, flags,
                    payload.buffer(), payload.offset(), payload.limit(), modelBuffer.capacity());

                validated = consumed >= 0 ? eventModelRO.wrap(content.buffer(), 0, content.produced()) : null;

                responseEventInvalid |= validated == null;
            }

            if (!responseEventInvalid && (validated != null || payload == null))
            {
                doResponseEventFrame(traceId, authorization, flags, validated, extension);
            }
        }

        private void doResponseEventFrame(
            long traceId,
            long authorization,
            int flags,
            OctetsFW payload,
            Flyweight extension)
        {
            final int length = payload != null ? payload.sizeof() : 0;
            final int reserved = length + responsePad;

            if (responseDebit == null || responseDebit.claim(traceId, reserved, reserved) == reserved)
            {
                doData(application, originId, routedId, responseId, responseSeq, responseAck, state, responseMax,
                    traceId, authorization, responseBud, flags, reserved,
                    payload != null ? payload.buffer() : null, payload != null ? payload.offset() : 0, length, extension);

                responseSeq += reserved;

                assert responseSeq <= responseAck + responseMax;
            }
            else
            {
                holdEventFrame(flags, payload, extension);
            }
        }

        private void holdEventFrame(
            int flags,
            OctetsFW payload,
            Flyweight extension)
        {
            final int payloadLength = payload != null ? payload.sizeof() : -1;
            final int extensionLength = extension.sizeof();

            eventFrameSlot = eventPool.acquire(responseId);

            if (eventFrameSlot != NO_SLOT && Math.max(payloadLength, 0) + extensionLength <= eventPool.slotCapacity())
            {
                final MutableDirectBufferEx frameBuffer = eventPool.buffer(eventFrameSlot);

                if (payloadLength > 0)
                {
                    frameBuffer.putBytes(0, payload.buffer(), payload.offset(), payloadLength);
                }

                frameBuffer.putBytes(Math.max(payloadLength, 0), extension.buffer(), extension.offset(), extensionLength);

                eventFrameFlags = flags;
                eventFramePayloadLength = payloadLength;
                eventFrameExtensionLength = extensionLength;
            }
            else
            {
                cleanupEventFrame();
                responseEventInvalid = true;
            }
        }

        private void flushEventFrame(
            long traceId,
            long authorization)
        {
            if (eventFrameSlot != NO_SLOT)
            {
                final int length = Math.max(eventFramePayloadLength, 0);
                final int reserved = length + responsePad;

                if (responseDebit == null || responseDebit.claim(traceId, reserved, reserved) == reserved)
                {
                    final MutableDirectBufferEx frameBuffer = eventPool.buffer(eventFrameSlot);
                    final int extensionLimit = length + eventFrameExtensionLength;
                    final OctetsFW extension = eventFrameExtensionRO.wrap(frameBuffer, length, extensionLimit);

                    doData(application, originId, routedId, responseId, responseSeq, responseAck, state, responseMax,
                        traceId, authorization, responseBud, eventFrameFlags, reserved,
                        eventFramePayloadLength >= 0 ? frameBuffer : null, 0, length, extension);

                    responseSeq += reserved;

                    assert responseSeq <= responseAck + responseMax;

                    cleanupEventFrame();
                }
            }
        }

        private void cleanupEventFrame()
        {
            if (eventFrameSlot != NO_SLOT)
            {
                eventPool.release(eventFrameSlot);
                eventFrameSlot = NO_SLOT;
            }
        }

        private void doEncodeEventFragment(
            long traceId,
            long authorization)
        {
            final String8FW id = decodedId;
            final String8FW type = decodedType;
            final String8FW retry = decodedRetry;
            final OctetsFW data = decodedData;

            if (id != EVENT_FIELD_VALUE_NULL ||
                type != EVENT_FIELD_VALUE_NULL ||
                retry != EVENT_FIELD_VALUE_NULL ||
                data != null)
            {
                if (data != null)
                {
                    final int flags = INIT & ~decodedDataFlags;

                    onDecodedEventFragment(traceId, authorization, flags, id, type, retry, data);

                    decodedType = EVENT_FIELD_VALUE_NULL;
                    decodedId = EVENT_FIELD_VALUE_NULL;
                    decodedRetry = EVENT_FIELD_VALUE_NULL;
                    decodedData = null;
                    decodedDataFlags = init(decodedDataFlags);
                }
                else
                {
                    if (decodedId == eventIdRW.flyweight())
                    {
                        decodedId = new String8FW(decodedId.asString());
                    }
                    if (decodedType == eventTypeRW.flyweight())
                    {
                        decodedType = new String8FW(decodedType.asString());
                    }
                    if (decodedRetry == eventRetryRW.flyweight())
                    {
                        decodedRetry = new String8FW(decodedRetry.asString());
                    }
                }
            }
        }

        private void cleanupEventSlot()
        {
            if (eventSlot != NO_SLOT)
            {
                eventPool.release(eventSlot);
                eventSlot = NO_SLOT;
                eventSlotOffset = 0;
            }

            cleanupEventFrame();
        }

        public void resolveResponse(
            HttpBeginExFW beginEx)
        {
            this.response = binding.resolveResponse(requestType, beginEx);
            this.content = response != null
                ? HttpModel.decoder(response.content, modelBuffer)
                : HttpModel.NONE;
        }

        public HttpBeginExFW transformResponseBeginEx(
            HttpBeginExFW beginEx)
        {
            HttpBeginExFW result = beginEx;
            if (response != null && response.headers != null && !response.headers.isEmpty())
            {
                final long traceId = supplyTraceId.getAsLong();
                final HttpBeginExFW.Builder builder =
                    modelBeginExRW.wrap(modelBeginExBuffer, 0, modelBeginExBuffer.capacity())
                        .compositeId(beginEx.compositeId())
                        .typeId(beginEx.typeId());

                modelValid.value = true;
                beginEx.headers().forEach(header ->
                {
                    if (modelValid.value)
                    {
                        final String8FW name = header.name();
                        final String16FW value = header.value();
                        final HttpModel model = response.headers.get(name);
                        if (model != null && model != HttpModel.NONE)
                        {
                            final int produced =
                                model.transform(traceId, routedId, requestAuth, value.value(), 0, value.length());
                            if (produced < 0)
                            {
                                modelValid.value = false;
                            }
                            else
                            {
                                builder.headersItem(item ->
                                    item.name(name).value(model.buffer(), 0, produced));
                            }
                        }
                        else
                        {
                            builder.headersItem(item -> item.name(name).value(value));
                        }
                    }
                });

                result = modelValid.value ? builder.build() : null;
            }
            return result;
        }

        private void onResponseInvalid(
            long traceId,
            long authorization)
        {
            if (verbose)
            {
                System.out.printf("%s:%s %s: Skipping invalid response on method %s, path %s\n",
                    System.currentTimeMillis(), context.supplyNamespace(routedId),
                    context.supplyLocalName(routedId),
                    requestType != null ? requestType.method : null,
                    requestType != null ? requestType.path : null);
            }
            doRequestReset(traceId, authorization);
            doResponseAbort(traceId, authorization, EMPTY_OCTETS, HEADERS_502);
        }
    }

    private final class HttpPromise
    {
        private final AtomicBoolean matches = new AtomicBoolean(false);

        private final int promiseId;
        private final String method;
        private final String scheme;
        private final String path;
        private final String authority;

        HttpPromise(
            int promiseId,
            String method,
            String scheme,
            String path,
            String authority)
        {
            this.promiseId = promiseId;

            this.method = method;
            this.scheme = scheme;
            this.path = path;
            this.authority = authority;
        }

        public boolean matches(
            Array32FW<HttpHeaderFW> headers)
        {
            headers.forEach(header ->
            {
                final String name = header.name().asString();
                final String value = header.value().asString();
                if (METHOD.equals(name))
                {
                    matches.set(method.equals(value));
                }
                else if (SCHEME.equals(name))
                {
                    matches.set(scheme.equals(value));
                }
                else if (PATH.equals(name))
                {
                    matches.set(path.equals(value));
                }
                else if (AUTHORITY.equals(name))
                {
                    matches.set(authority.equals(value));
                }
                else if (CACHE_CONTROL.equals(name))
                {
                    matches.set(value.contains("no-store"));
                }
            });

            return matches.get();
        }
    }

    private final class Http2HeadersEncoder
    {
        private final Map<String8FW, String16FW> encodeHeadersMap = new LinkedHashMap<>();
        private final BiConsumer<String8FW, String16FW> encodeEntry = this::encodeEntry;
        private final Consumer<HttpHeaderFW> encodeAll = this::encodeAll;
        private final Consumer<HpackHeaderFieldFW.Builder> encodeCurrent = this::encodeCurrent;
        private final Consumer<HpackLiteralHeaderFieldFW.Builder> encodeCurrentLiteral = this::encodeCurrentLiteral;

        private HpackContext context;
        private HpackHeaderBlockFW.Builder block;
        private String8FW encodingName;
        private String16FW encodingValue;

        void encodeHeaders(
            HpackContext encodeContext,
            Array32FW<HttpHeaderFW> headers,
            Map<String8FW, String16FW> overrides,
            HpackHeaderBlockFW.Builder headerBlock)
        {
            reset(encodeContext);

            final Map<String8FW, String16FW> headersMap = encodeHeadersMap;
            headersMap.clear();
            putHeaders(headersMap, headers);
            if (!overrides.isEmpty())
            {
                mergeOverrides(headersMap, overrides);
            }

            final String16FW authority = headersMap.get(HEADER_AUTHORITY);
            if (authority != null && mayHaveDefaultPort(authority.value()))
            {
                final String authorityValue = authority.asString();
                final int columnIndex = authorityValue.indexOf(':');
                if (columnIndex != -1 && isDefaultPort(authorityValue, columnIndex))
                {
                    headersMap.put(HEADER_AUTHORITY,  new String16FW(authorityValue.substring(0, columnIndex)));
                }
            }

            final String16FW userAgentHeader = config.userAgentHeader();
            if (userAgentHeader != null)
            {
                headersMap.put(HEADER_USER_AGENT, userAgentHeader);
            }

            block = headerBlock;
            headersMap.forEach(encodeEntry);
        }

        void encodeTrailers(
            HpackContext encodeContext,
            Array32FW<HttpHeaderFW> headers,
            HpackHeaderBlockFW.Builder headerBlock)
        {
            reset(encodeContext);
            block = headerBlock;
            headers.forEach(encodeAll);
        }

        private boolean isDefaultPort(
            String authorityValue,
            int columnIndex)
        {
            final String port = authorityValue.substring(columnIndex);
            return ":80".equals(port) || ":443".equals(port);
        }

        private void reset(
            HpackContext encodeContext)
        {
            context = encodeContext;
        }

        private boolean mayHaveDefaultPort(
            DirectBufferEx authority)
        {
            final int length = authority.capacity();

            int colonAt = 0;
            while (colonAt < length && authority.getByte(colonAt) != ':')
            {
                colonAt++;
            }

            final int portLength = length - colonAt;

            return portLength == 3 && authority.getByte(colonAt + 1) == '8' && authority.getByte(colonAt + 2) == '0' ||
                   portLength == 4 && authority.getByte(colonAt + 1) == '4' &&
                       authority.getByte(colonAt + 2) == '4' && authority.getByte(colonAt + 3) == '3';
        }

        private void encodeEntry(
            String8FW name,
            String16FW value)
        {
            encodingName = name;
            encodingValue = value;
            block.header(encodeCurrent);
        }

        private void encodeAll(
            HttpHeaderFW header)
        {
            encodingName = header.name();
            encodingValue = header.value();
            block.header(encodeCurrent);
        }

        private void encodeCurrent(
            HpackHeaderFieldFW.Builder builder)
        {
            final int index = context.index(encodingName.value(), encodingValue.value());
            if (index != -1)
            {
                builder.indexed(index);
            }
            else
            {
                builder.literal(encodeCurrentLiteral);
            }
        }

        private void encodeCurrentLiteral(
            HpackLiteralHeaderFieldFW.Builder builder)
        {
            encodeLiteral(builder, context, encodingName.value(), encodingValue.value());
        }

        // TODO dynamic table, Huffman, never indexed
        private void encodeLiteral(
            HpackLiteralHeaderFieldFW.Builder builder,
            HpackContext hpackContext,
            DirectBufferEx nameBuffer,
            DirectBufferEx valueBuffer)
        {
            builder.type(WITHOUT_INDEXING);
            final int nameIndex = hpackContext.index(nameBuffer);
            if (nameIndex != -1)
            {
                builder.name(nameIndex);
            }
            else
            {
                builder.name(nameBuffer, 0, nameBuffer.capacity());
            }
            builder.value(valueBuffer, 0, valueBuffer.capacity());
        }
    }

    private final class Http2HeadersDecoder
    {
        private HpackContext context;
        private int headerTableSize;
        private MutableBoolean expectDynamicTableSizeUpdate;

        private final Consumer<HpackHeaderFieldFW> decodeHeader;
        private final Consumer<HpackHeaderFieldFW> decodeTrailer;


        Http2ErrorCode connectionError;
        Http2ErrorCode streamError;
        Array32FW<HttpHeaderFW> httpErrorHeader;

        final HttpHeaderTable headers = new HttpHeaderTable();
        long contentLength = -1;

        private final MutableDirectBufferEx huffmanNameBuffer = new UnsafeBufferEx(new byte[HUFFMAN_DECODE_CAPACITY]);
        private final MutableDirectBufferEx huffmanValueBuffer = new UnsafeBufferEx(new byte[HUFFMAN_DECODE_CAPACITY]);
        private final UnsafeBufferEx huffmanNameView = new UnsafeBufferEx(new byte[0]);
        private final UnsafeBufferEx huffmanValueView = new UnsafeBufferEx(new byte[0]);

        private Http2HeadersDecoder()
        {
            BiConsumer<DirectBufferEx, DirectBufferEx> nameValue =
                    ((BiConsumer<DirectBufferEx, DirectBufferEx>) this::collectHeaders)
                            .andThen(this::validateFieldName)
                            .andThen(this::validateFieldValue)
                            .andThen(this::connectionHeaders)
                            .andThen(this::contentLengthHeader)
                            .andThen(this::teHeader);

            BiConsumer<DirectBufferEx, DirectBufferEx> trailerNameValue =
                    ((BiConsumer<DirectBufferEx, DirectBufferEx>) this::validateTrailerFieldName)
                            .andThen(this::validateFieldName)
                            .andThen(this::validateFieldValue)
                            .andThen(this::connectionHeaders);

            Consumer<HpackHeaderFieldFW> consumer = this::validateHeaderFieldType;
            consumer = consumer.andThen(this::dynamicTableSizeUpdate);
            this.decodeHeader = consumer.andThen(h -> decodeHeaderField(h, nameValue));
            this.decodeTrailer = h -> decodeHeaderField(h, trailerNameValue);
        }

        void decodeHeaders(
            HpackContext context,
            int headerTableSize,
            MutableBoolean expectDynamicTableSizeUpdate,
            HpackHeaderBlockFW headerBlock)
        {
            reset(context, headerTableSize, expectDynamicTableSizeUpdate);
            headerBlock.forEach(decodeHeader);
        }

        void decodeTrailers(
            HpackContext context,
            int headerTableSize,
            MutableBoolean expectDynamicTableSizeUpdate,
            HpackHeaderBlockFW headerBlock)
        {
            reset(context, headerTableSize, expectDynamicTableSizeUpdate);
            headerBlock.forEach(decodeTrailer);
        }

        boolean error()
        {
            return streamError != null || connectionError != null;
        }

        boolean httpError()
        {
            return httpErrorHeader != null;
        }

        private void reset(
                HpackContext context,
                int headerTableSize,
                MutableBoolean expectDynamicTableSizeUpdate)
        {
            this.context = context;
            this.headerTableSize = headerTableSize;
            this.expectDynamicTableSizeUpdate = expectDynamicTableSizeUpdate;
            this.headers.clear();
            this.connectionError = null;
            this.streamError = null;
            this.httpErrorHeader = null;
            this.contentLength = -1;
        }

        private void validateHeaderFieldType(
                HpackHeaderFieldFW hf)
        {
            if (connectionError == null && (hf.type() == UNKNOWN || hf.error()))
            {
                connectionError = Http2ErrorCode.COMPRESSION_ERROR;
            }
        }

        private void dynamicTableSizeUpdate(
                HpackHeaderFieldFW hf)
        {
            if (connectionError == null)
            {
                switch (hf.type())
                {
                case INDEXED:
                case LITERAL:
                    expectDynamicTableSizeUpdate.value = false;
                    break;
                case UPDATE:
                    if (!expectDynamicTableSizeUpdate.value)
                    {
                        // dynamic table size update MUST occur at the beginning of the first header block
                        connectionError = Http2ErrorCode.COMPRESSION_ERROR;
                        return;
                    }
                    int maxTableSize = hf.tableSize();
                    if (maxTableSize > headerTableSize)
                    {
                        connectionError = Http2ErrorCode.COMPRESSION_ERROR;
                        return;
                    }
                    context.updateSize(hf.tableSize());
                    break;
                default:
                    break;
                }
            }
        }

        private void validateTrailerFieldName(
                DirectBufferEx name,
                DirectBufferEx value)
        {
            if (!error())
            {
                if (name.capacity() > 0 && name.getByte(0) == ':')
                {
                    streamError = Http2ErrorCode.PROTOCOL_ERROR;
                    return;
                }
                headers.put(name.getStringWithoutLengthUtf8(0, name.capacity()),
                        value.getStringWithoutLengthUtf8(0, value.capacity()));
            }
        }

        private void connectionHeaders(
                DirectBufferEx name,
                DirectBufferEx value)
        {
            if (!error() &&
                (name.equals(HpackContext.CONNECTION) ||
                 name.equals(HpackContext.KEEP_ALIVE) ||
                 name.equals(HpackContext.PROXY_CONNECTION) ||
                 name.equals(HpackContext.TRANSFER_ENCODING) ||
                 name.equals(HpackContext.UPGRADE)))
            {
                streamError = Http2ErrorCode.PROTOCOL_ERROR;
            }
        }

        private void contentLengthHeader(
                DirectBufferEx name,
                DirectBufferEx value)
        {
            if (!error() && name.equals(context.nameBuffer(28)))
            {
                final long length = HttpUtil.parseLength(value, Integer.MAX_VALUE);
                if (length != -1L)
                {
                    this.contentLength = length;
                }
                else
                {
                    streamError = Http2ErrorCode.PROTOCOL_ERROR;
                }
            }
        }

        // 8.1.2.2 TE header MUST NOT contain any value other than "trailers".
        private void teHeader(
                DirectBufferEx name,
                DirectBufferEx value)
        {
            if (!error() && name.equals(TE) && !value.equals(TRAILERS))
            {
                streamError = Http2ErrorCode.PROTOCOL_ERROR;
            }
        }

        private void validateFieldName(
                DirectBufferEx name,
                DirectBufferEx value)
        {
            if (!error() && !HttpUtil.isFieldNameValid(name))
            {
                streamError = Http2ErrorCode.PROTOCOL_ERROR;
            }
        }

        private void validateFieldValue(
                DirectBufferEx name,
                DirectBufferEx value)
        {
            if (!error() && !HttpUtil.isFieldValueValid(value))
            {
                streamError = Http2ErrorCode.PROTOCOL_ERROR;
            }
        }

        // Collect headers into map to resolve target
        // TODO avoid this
        private void collectHeaders(
                DirectBufferEx name,
                DirectBufferEx value)
        {
            if (!error())
            {
                // TODO cookie needs to be appended with ';'
                headers.add(name, value);
            }
        }

        private void decodeHeaderField(
            HpackHeaderFieldFW hf,
            BiConsumer<DirectBufferEx, DirectBufferEx> nameValue)
        {
            if (connectionError == null)
            {
                decodeHF(hf, nameValue);
            }
        }

        private void decodeHF(
            HpackHeaderFieldFW hf,
            BiConsumer<DirectBufferEx, DirectBufferEx> nameValue)
        {
            int index;
            DirectBufferEx name = null;
            DirectBufferEx value = null;

            switch (hf.type())
            {
            case INDEXED :
                index = hf.index();
                if (!context.valid(index))
                {
                    connectionError = Http2ErrorCode.COMPRESSION_ERROR;
                    return;
                }
                name = context.nameBuffer(index);
                value = context.valueBuffer(index);
                nameValue.accept(name, value);
                break;

            case LITERAL :
                HpackLiteralHeaderFieldFW hpackLiteral = hf.literal();
                if (hpackLiteral.error())
                {
                    connectionError = Http2ErrorCode.COMPRESSION_ERROR;
                    return;
                }

                HpackStringFW hpackValue = hpackLiteral.valueLiteral();

                switch (hpackLiteral.nameType())
                {
                case INDEXED:
                    index = hpackLiteral.nameIndex();
                    if (!context.valid(index))
                    {
                        connectionError = Http2ErrorCode.COMPRESSION_ERROR;
                        return;
                    }
                    name = context.nameBuffer(index);

                    value = hpackValue.payload();
                    if (hpackValue.huffman())
                    {
                        int length = HpackHuffman.decode(
                            value, huffmanValueBuffer);
                        if (length == -1)
                        {
                            connectionError = Http2ErrorCode.COMPRESSION_ERROR;
                            return;
                        }
                        huffmanValueView.wrap(huffmanValueBuffer, 0, length);
                        value = huffmanValueView;
                    }
                    nameValue.accept(name, value);
                    break;
                case NEW:
                    HpackStringFW hpackName = hpackLiteral.nameLiteral();
                    name = hpackName.payload();
                    if (hpackName.huffman())
                    {
                        int length = HpackHuffman.decode(
                            name, huffmanNameBuffer);
                        if (length == -1)
                        {
                            connectionError = Http2ErrorCode.COMPRESSION_ERROR;
                            return;
                        }
                        huffmanNameView.wrap(huffmanNameBuffer, 0, length);
                        name = huffmanNameView;
                    }

                    value = hpackValue.payload();
                    if (hpackValue.huffman())
                    {
                        int length = HpackHuffman.decode(
                            value, huffmanValueBuffer);
                        if (length == -1)
                        {
                            connectionError = Http2ErrorCode.COMPRESSION_ERROR;
                            return;
                        }
                        huffmanValueView.wrap(huffmanValueBuffer, 0, length);
                        value = huffmanValueView;
                    }
                    nameValue.accept(name, value);
                    break;
                }
                if (hpackLiteral.literalType() == INCREMENTAL_INDEXING)
                {
                    // make a copy for name and value as they go into dynamic table (outlives current frame)
                    MutableDirectBufferEx nameCopy = new UnsafeBufferEx(new byte[name.capacity()]);
                    nameCopy.putBytes(0, name, 0, name.capacity());
                    MutableDirectBufferEx valueCopy = new UnsafeBufferEx(new byte[value.capacity()]);
                    valueCopy.putBytes(0, value, 0, value.capacity());
                    context.add(nameCopy, valueCopy);
                }
                break;
            default:
                break;
            }
        }
    }

    private boolean requestCacheable(
        Map<String, String> headers)
    {
        final String method = headers.get(METHOD);
        final String contentLength = headers.get(CONTENT_LENGTH);
        return GET_METHOD.equals(method) || method.equals(HEAD_METHOD) && contentLength == null;
    }

    private void writeHeaders(
        Map<String, String> headers,
        Array32FW.Builder<HttpHeaderFW.Builder, HttpHeaderFW> items)
    {
        if (headers instanceof HttpHeaderTable table)
        {
            table.writeTo(items);
        }
        else
        {
            headers.forEach((n, v) -> items.item(h -> h.name(n).value(v)));
        }
    }

    private void putHeaders(
        Map<String8FW, String16FW> headersMap,
        Array32FW<HttpHeaderFW> headers)
    {
        pooledNameCursor = 0;
        pooledValueCursor = 0;
        headers.forEach(h -> headersMap.put(newString8FW(h.name()), newString16FW(h.value())));
    }

    private String8FW newString8FW(
        String8FW value)
    {
        if (pooledNameCursor == pooledNames.size())
        {
            pooledNames.add(new String8FW());
        }

        return pooledNames.get(pooledNameCursor++).wrap(value.buffer(), value.offset(), value.limit());
    }

    private String16FW newString16FW(
        String16FW value)
    {
        if (pooledValueCursor == pooledValues.size())
        {
            pooledValues.add(new String16FW());
        }

        return pooledValues.get(pooledValueCursor++).wrap(value.buffer(), value.offset(), value.limit());
    }

    private static void mergeOverrides(
        Map<String8FW, String16FW> headersMap,
        Map<String8FW, String16FW> overrides)
    {
        overrides.forEach((name, value) ->
        {
            if (!headersMap.containsKey(name))
            {
                headersMap.keySet().removeIf(existing -> equalsIgnoreCase(existing, name));
            }
            headersMap.put(name, value);
        });
    }

    private static boolean equalsIgnoreCase(
        String8FW nameA,
        String8FW nameB)
    {
        return nameA.asString().equalsIgnoreCase(nameB.asString());
    }

    @FunctionalInterface
    private interface HttpEventDecoder
    {
        int decode(
            HttpExchange exchange,
            long traceId,
            long authorization,
            DirectBufferEx buffer,
            int progress,
            int limit);
    }

    private int decodeEventBom(
        HttpExchange exchange,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        if (length >= EVENT_STREAM_BOM.length)
        {
            if (matchEventBytes(buffer, progress, limit, EVENT_STREAM_BOM))
            {
                progress += EVENT_STREAM_BOM.length;
            }

            exchange.eventDecoder = decodeEventStart;
        }

        return progress;
    }

    private int decodeEventStart(
        HttpExchange exchange,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int progress,
        int limit)
    {
        exchange.decodedType = EVENT_FIELD_VALUE_NULL;
        exchange.decodedId = EVENT_FIELD_VALUE_NULL;
        exchange.decodedRetry = EVENT_FIELD_VALUE_NULL;
        exchange.decodedData = null;
        exchange.decodedDataLines = 0;
        exchange.decodedDataFlags = 0;

        exchange.eventDecoder = decodeEventLine;

        return progress;
    }

    private int decodeEventLine(
        HttpExchange exchange,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        if (length != 0)
        {
            final int lineStart = buffer.getByte(progress);

            exchange.decodedLineEmpty = lineStart == EVENT_LINE_CR || lineStart == EVENT_LINE_LF;

            switch (lineStart)
            {
            case EVENT_LINE_COLON:
                exchange.eventDecoder = decodeEventIgnoreLine;
                break;
            case EVENT_LINE_CR:
            case EVENT_LINE_LF:
                exchange.eventDecoder = decodeEventEnding;
                break;
            default:
                exchange.eventDecoder = decodeEventFieldName;
                break;
            }
        }

        return progress;
    }

    private int decodeEventEnding(
        HttpExchange exchange,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        if (length != 0)
        {
            final String8FW id = exchange.decodedId;
            final String8FW type = exchange.decodedType;
            final String8FW retry = exchange.decodedRetry;
            final OctetsFW data =
                exchange.decodedData == null &&
                exchange.decodedDataFlags != COMPLETE &&
                exchange.decodedDataFlags != NONE
                    ? EMPTY_OCTETS
                    : exchange.decodedData;

            if (id != EVENT_FIELD_VALUE_NULL ||
                type != EVENT_FIELD_VALUE_NULL ||
                retry != EVENT_FIELD_VALUE_NULL ||
                data != null)
            {
                final int flags = COMPLETE & ~exchange.decodedDataFlags;

                exchange.onDecodedEventFragment(traceId, authorization, flags, id, type, retry, data);

                exchange.decodedType = EVENT_FIELD_VALUE_NULL;
                exchange.decodedId = EVENT_FIELD_VALUE_NULL;
                exchange.decodedRetry = EVENT_FIELD_VALUE_NULL;
                exchange.decodedData = null;
                exchange.decodedDataLines = 0;
                exchange.decodedDataFlags = fin(exchange.decodedDataFlags);
            }

            exchange.eventDecoder = decodeEventLineEnding;
        }

        return progress;
    }

    private int decodeEventLineEnding(
        HttpExchange exchange,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        if (length != 0)
        {
            int endOfLineAt = indexOfEventEndOfLine(buffer, progress, progress + 1);

            if (endOfLineAt != -1)
            {
                final byte endOfLine = buffer.getByte(progress);

                progress++;

                exchange.eventDecoder = endOfLine == EVENT_LINE_CR ? decodeEventLineEndingAfterCR : decodeEventLineEnded;
            }
        }

        return progress;
    }

    private int decodeEventLineEndingAfterCR(
        HttpExchange exchange,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        if (length != 0)
        {
            if (buffer.getByte(progress) == EVENT_LINE_LF)
            {
                progress++;
            }

            exchange.eventDecoder = decodeEventLineEnded;
        }

        return progress;
    }

    private int decodeEventLineEnded(
        HttpExchange exchange,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int progress,
        int limit)
    {
        exchange.eventDecoder = exchange.decodedLineEmpty ? decodeEventStart : decodeEventLine;

        return progress;
    }

    private int decodeEventFieldName(
        HttpExchange exchange,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        if (length != 0)
        {
            int limitOfEventFieldName = limitOfEventFieldName(buffer, progress, limit);

            if (limitOfEventFieldName != -1)
            {
                DirectBufferEx name = eventNameRO;
                name.wrap(buffer, progress, limitOfEventFieldName - progress);

                final HttpEventFieldName fieldName = eventFieldNames.getOrDefault(name, HttpEventFieldName.IGNORE);

                progress = limitOfEventFieldName;

                switch (fieldName)
                {
                case ID:
                    exchange.decodedId = EVENT_FIELD_VALUE_EMPTY;
                    break;
                case TYPE:
                    exchange.decodedType = EVENT_FIELD_VALUE_EMPTY;
                    break;
                case DATA:
                    exchange.doEncodeEventFragment(traceId, authorization);
                    exchange.decodedData = EMPTY_OCTETS;
                    break;
                default:
                    break;
                }

                exchange.decodedFieldName = fieldName;
                exchange.eventDecoder = decodeEventFieldColon;
            }
        }

        return progress;
    }

    private int decodeEventFieldColon(
        HttpExchange exchange,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        if (length > 0)
        {
            if (buffer.getByte(progress) == EVENT_LINE_COLON)
            {
                progress++;

                exchange.eventDecoder = decodeEventFieldSpace;
            }
            else
            {
                exchange.eventDecoder = decodeEventLineEnding;
            }
        }

        return progress;
    }

    private int decodeEventFieldSpace(
        HttpExchange exchange,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        if (length > 0)
        {
            if (buffer.getByte(progress) == EVENT_LINE_SPACE)
            {
                progress++;
            }

            switch (exchange.decodedFieldName)
            {
            case DATA:
                exchange.eventDecoder = decodeEventFieldDataValue;
                break;
            case ID:
            case TYPE:
            case RETRY:
                exchange.eventDecoder = decodeEventFieldValue;
                break;
            case IGNORE:
                exchange.eventDecoder = decodeEventIgnoreLine;
                break;
            }
        }

        return progress;
    }

    private int decodeEventFieldValue(
        HttpExchange exchange,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        if (length != 0)
        {
            int limitOfField = indexOfEventEndOfLine(buffer, progress, limit);

            if (limitOfField != -1)
            {
                boolean valid = true;

                switch (exchange.decodedFieldName)
                {
                case ID:
                    valid = isEventUtf8(buffer, progress, limitOfField);
                    if (valid)
                    {
                        exchange.decodedId = eventIdRW
                            .set(buffer, progress, limitOfField - progress)
                            .build();
                    }
                    break;
                case TYPE:
                    valid = isEventUtf8(buffer, progress, limitOfField);
                    if (valid)
                    {
                        exchange.decodedType = eventTypeRW
                            .set(buffer, progress, limitOfField - progress)
                            .build();
                    }
                    break;
                case RETRY:
                    valid = isEventUtf8(buffer, progress, limitOfField);
                    if (valid && isEventRetry(buffer, progress, limitOfField))
                    {
                        exchange.decodedRetry = eventRetryRW
                            .set(buffer, progress, limitOfField - progress)
                            .build();
                    }
                    break;
                default:
                    break;
                }

                progress = limitOfField;

                exchange.eventDecoder = valid ? decodeEventLineEnding : decodeEventReject;
            }
        }

        return progress;
    }

    private int decodeEventReject(
        HttpExchange exchange,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int progress,
        int limit)
    {
        exchange.decodedId = EVENT_FIELD_VALUE_NULL;
        exchange.decodedType = EVENT_FIELD_VALUE_NULL;
        exchange.decodedRetry = EVENT_FIELD_VALUE_NULL;
        exchange.decodedData = null;
        exchange.decodedDataLines = 0;

        exchange.eventDecoder = decodeEventIgnore;
        exchange.onResponseInvalid(traceId, authorization);

        return progress;
    }

    private int decodeEventIgnore(
        HttpExchange exchange,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int progress,
        int limit)
    {
        return limit;
    }

    private int decodeEventFieldDataValue(
        HttpExchange exchange,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        if (length != 0)
        {
            final int lengthMax = exchange.eventCredit();

            if (lengthMax > 0)
            {
                int limitMax = Math.min(progress + lengthMax, limit);
                int endOfLineAt = indexOfEventEndOfLine(buffer, progress, limitMax);
                int limitOfData = endOfLineAt != -1 ? endOfLineAt : limitMax;

                final int dataBytes = MemorySegments.utf8Bytes(buffer.segment(),
                    buffer.wrapAdjustmentEx() + progress, limitOfData - progress);

                if (dataBytes < 0 || endOfLineAt != -1 && dataBytes != limitOfData - progress)
                {
                    exchange.eventDecoder = decodeEventReject;
                }
                else if (dataBytes > 0 || endOfLineAt != -1)
                {
                    limitOfData = progress + dataBytes;

                    exchange.decodedDataLines += Math.min(endOfLineAt, 0) + 1;
                    exchange.decodedData = eventDataRO.wrap(buffer, progress, limitOfData);

                    progress = limitOfData;

                    if (endOfLineAt == -1)
                    {
                        exchange.doEncodeEventFragment(traceId, authorization);
                    }
                    else
                    {
                        exchange.eventDecoder = decodeEventLineEnding;
                    }
                }
            }
        }

        return progress;
    }

    private int decodeEventIgnoreLine(
        HttpExchange exchange,
        long traceId,
        long authorization,
        DirectBufferEx buffer,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        if (length != 0)
        {
            final int endOfLineAt = indexOfEventEndOfLine(buffer, progress, limit);

            if (endOfLineAt != -1)
            {
                progress = endOfLineAt;
                exchange.eventDecoder = decodeEventLineEnding;
            }
            else
            {
                progress = limit;
            }
        }

        return progress;
    }

    private static int indexOfEventEndOfLine(
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return indexOfEventByte(buffer, offset, limit, EVENT_EOL_MATCHER);
    }

    private static int limitOfEventFieldName(
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return indexOfEventByte(buffer, offset, limit, EVENT_EOF_MATCHER);
    }

    private static int indexOfEventByte(
        DirectBufferEx buffer,
        int offset,
        int limit,
        IntPredicate matcher)
    {
        for (int cursor = offset; cursor < limit; cursor++)
        {
            final int ch = buffer.getByte(cursor);

            if (matcher.test(ch))
            {
                return cursor;
            }
        }

        return -1;
    }

    private static boolean matchEventBytes(
        DirectBufferEx buffer,
        int offset,
        int limit,
        byte[] bytes)
    {
        boolean matchAll = true;

        for (int cursor = offset; matchAll && cursor < limit; cursor++)
        {
            matchAll &= buffer.getByte(cursor) == bytes[cursor - offset];
        }

        return matchAll;
    }

    private static boolean isEventUtf8(
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final int length = limit - offset;

        return MemorySegments.utf8Bytes(buffer.segment(), buffer.wrapAdjustmentEx() + offset, length) == length;
    }

    private static boolean isEventRetry(
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        boolean digits = limit > offset && limit - offset <= EVENT_RETRY_DIGITS_MAX;

        for (int index = offset; digits && index < limit; index++)
        {
            final byte digit = buffer.getByte(index);
            digits = digit >= '0' && digit <= '9';
        }

        return digits;
    }

    private enum HttpEventFieldName
    {
        DATA,
        ID,
        TYPE,
        RETRY,
        IGNORE
    }

    private void onCircuitTransition(
        long traceId,
        long routedId,
        long originId,
        long circuitId,
        int transition,
        int cause,
        long remaining)
    {
        final HttpCircuitCause circuitCause = HttpCircuitCause.valueOf(cause);

        switch (transition)
        {
        case HttpCircuitTable.TRANSITION_OPENED:
            event.circuitOpened(traceId, routedId, circuitId, circuitCause, remaining);
            break;
        case HttpCircuitTable.TRANSITION_HALF_OPENED:
            event.circuitHalfOpened(traceId, routedId, circuitId, circuitCause, remaining);
            break;
        case HttpCircuitTable.TRANSITION_CLOSED:
            event.circuitClosed(traceId, routedId, circuitId, circuitCause, remaining);
            break;
        case HttpCircuitTable.TRANSITION_REJECTED:
            event.circuitRejected(traceId, routedId, circuitId, circuitCause, remaining);
            break;
        }
    }

    private static int parseStatusCode(
        DirectBufferEx value)
    {
        int statusCode = 0;

        for (int i = 0; value != null && statusCode >= 0 && i < value.capacity(); i++)
        {
            final int digit = value.getByte(i) - '0';
            statusCode = digit >= 0 && digit <= 9 ? statusCode * 10 + digit : -1;
        }

        return Math.max(statusCode, 0);
    }

    private static long parseRetryAfter(
        Array32FW<HttpHeaderFW> headers,
        long now)
    {
        final HttpHeaderFW header = headers.matchFirst(h -> HEADER_RETRY_AFTER.equals(h.name()));
        final DirectBufferEx value = header != null ? header.value().value() : null;

        long retryAfter = 0L;

        if (value != null && value.capacity() > 0)
        {
            long seconds = 0L;

            for (int i = 0; seconds >= 0L && i < value.capacity(); i++)
            {
                final int digit = value.getByte(i) - '0';
                seconds = digit >= 0 && digit <= 9 ? Math.min(seconds * 10L + digit, MAXIMUM_RETRY_AFTER_SECONDS) : -1L;
            }

            retryAfter = seconds >= 0L ? seconds * 1000L : parseRetryAfterDate(header.value().asString(), now);
        }

        return retryAfter;
    }

    private static long parseRetryAfterDate(
        String date,
        long now)
    {
        long retryAfter = 0L;

        try
        {
            final ZonedDateTime retryAt = DateTimeFormatter.RFC_1123_DATE_TIME.parse(date, ZonedDateTime::from);
            retryAfter = Math.max(retryAt.toInstant().toEpochMilli() - now, 0L);
        }
        catch (DateTimeException ex)
        {
            // not a valid Retry-After date, so ignored
        }

        return retryAfter;
    }

    private static boolean isEventStream(
        HttpBeginExFW beginEx)
    {
        final HttpHeaderFW status = beginEx.headers().matchFirst(h -> HEADER_STATUS.equals(h.name()));

        boolean eventStream = status != null && STATUS_200.equals(status.value());

        if (eventStream)
        {
            final HttpHeaderFW contentType = beginEx.headers().matchFirst(h -> HEADER_CONTENT_TYPE.equals(h.name()));
            final DirectBufferEx value = contentType != null ? contentType.value().value() : null;

            eventStream = value != null && value.capacity() >= CONTENT_TYPE_EVENT_STREAM.length;

            for (int i = 0; eventStream && i < CONTENT_TYPE_EVENT_STREAM.length; i++)
            {
                eventStream = value.getByte(i) == CONTENT_TYPE_EVENT_STREAM[i];
            }
        }

        return eventStream;
    }
}
