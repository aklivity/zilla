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

import static io.aklivity.zilla.config.binding.http.HttpPolicyConfig.CROSS_ORIGIN;
import static io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackContext.CONNECTION;
import static io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackContext.KEEP_ALIVE;
import static io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackContext.PROXY_CONNECTION;
import static io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackContext.TE;
import static io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackContext.TRAILERS;
import static io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackContext.TRANSFER_ENCODING;
import static io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackContext.UPGRADE;
import static io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackHeaderFieldFW.HeaderFieldType.UNKNOWN;
import static io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackLiteralHeaderFieldFW.LiteralType.INCREMENTAL_INDEXING;
import static io.aklivity.zilla.runtime.binding.http.internal.hpack.HpackLiteralHeaderFieldFW.LiteralType.WITHOUT_INDEXING;
import static io.aklivity.zilla.runtime.binding.http.internal.types.ProxyInfoType.ALPN;
import static io.aklivity.zilla.runtime.binding.http.internal.types.ProxyInfoType.SECURE;
import static io.aklivity.zilla.runtime.binding.http.internal.types.ProxySecureInfoType.VERSION;
import static io.aklivity.zilla.runtime.binding.http.internal.util.BufferUtil.indexOfByte;
import static io.aklivity.zilla.runtime.binding.http.internal.util.BufferUtil.limitOfBytes;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.concurrent.Signaler.NO_CANCEL_ID;
import static io.aklivity.zilla.runtime.engine.guard.GuardHandler.EXPIRES_NEVER;
import static io.aklivity.zilla.runtime.engine.guard.GuardHandler.MASK_AUTHORIZED;
import static io.aklivity.zilla.runtime.engine.util.Flags.COMPLETE;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.INIT;
import static io.aklivity.zilla.runtime.engine.util.Flags.NONE;
import static io.aklivity.zilla.runtime.engine.util.Flags.fin;
import static java.lang.Character.toLowerCase;
import static java.lang.Character.toUpperCase;
import static java.nio.charset.StandardCharsets.US_ASCII;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Arrays.asList;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;
import java.util.function.LongUnaryOperator;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.agrona.AsciiSequenceView;
import org.agrona.collections.Int2ObjectHashMap;
import org.agrona.collections.Long2ObjectHashMap;
import org.agrona.collections.LongHashSet;
import org.agrona.collections.LongLongConsumer;
import org.agrona.collections.MutableBoolean;
import org.agrona.collections.MutableInteger;
import org.agrona.collections.MutableReference;

import io.aklivity.zilla.config.binding.http.HttpAccessControlConfig;
import io.aklivity.zilla.config.binding.http.HttpPolicyConfig;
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
import io.aklivity.zilla.runtime.binding.http.internal.codec.HttpSseEventFW;
import io.aklivity.zilla.runtime.binding.http.internal.config.HttpAccessControlResolver;
import io.aklivity.zilla.runtime.binding.http.internal.config.HttpAdmission;
import io.aklivity.zilla.runtime.binding.http.internal.config.HttpBindingConfig;
import io.aklivity.zilla.runtime.binding.http.internal.config.HttpModel;
import io.aklivity.zilla.runtime.binding.http.internal.config.HttpPermit;
import io.aklivity.zilla.runtime.binding.http.internal.config.HttpRequestType;
import io.aklivity.zilla.runtime.binding.http.internal.config.HttpRouteAffinity;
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
import io.aklivity.zilla.runtime.binding.http.internal.types.ProxyInfoFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.http.internal.types.String8FW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.Capability;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.ChallengeFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.HttpChallengeExFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.HttpDataExFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.HttpEndExFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.HttpFlushExFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.HttpResetExFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.ProxyBeginExFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.RedirectFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.SignalFW;
import io.aklivity.zilla.runtime.binding.http.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.binding.http.internal.util.HttpUtil;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.ExpandableArrayBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.budget.BudgetCredit;
import io.aklivity.zilla.runtime.engine.budget.BudgetDebit;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.limit.LimitKind;

public final class HttpServerFactory implements HttpStreamFactory
{
    private static final int CLIENT_INITIATED = 1;
    private static final int SERVER_INITIATED = 0;

    private static final int CLEANUP_SIGNAL = 0;
    private static final int DELEGATE_SIGNAL = 1;
    private static final int EXPIRING_SIGNAL = 2;
    private static final int EVENT_PADDING_MAX = 288;
    private static final int IDLE_SIGNAL = 3;
    private static final int UPGRADE_SIGNAL = 4;

    private static final int PADDING_CHUNKED = 10;
    private static final String UPGRADE_SETTINGS_DUPLICATE = "*";
    private static final int SETTING_BASE64_LENGTH = 8;
    private static final int UPGRADE_STREAM_ID = 1;
    private static final long MAX_REMOTE_BUDGET = Integer.MAX_VALUE;
    private static final long NO_REQUEST_ID = -1;

    private static final int CAPABILITY_CHALLENGE_MASK = 1 << Capability.CHALLENGE.ordinal();
    private static final int CAPABILITY_FRAMING_MASK = 1 << Capability.FRAMING.ordinal();
    private static final int EVENT_FIELD_VALUE_MAX = 255;
    private static final int INITIAL_CONNECTION_WINDOW = 65_535;
    private static final String8FW HEADER_CONTENT_TYPE = new String8FW("content-type");
    private static final byte[] CONTENT_TYPE_EVENT_STREAM = "text/event-stream".getBytes(UTF_8);
    private static final byte[] CONTENT_TYPE_PARAMETER_SPACE = "space=1".getBytes(UTF_8);
    private static final String8FW HEADER_NAME_EVENT_TYPE = new String8FW("type");
    private static final String8FW HEADER_NAME_EVENT_ID = new String8FW("id");
    private static final String8FW HEADER_NAME_EVENT_RETRY = new String8FW("retry");

    private static final DirectBufferEx EMPTY_BUFFER = new UnsafeBufferEx(new byte[0]);
    private static final OctetsFW EMPTY_OCTETS = new OctetsFW().wrap(EMPTY_BUFFER, 0, 0);

    private static final Array32FW<HttpHeaderFW> TRAILERS_EMPTY =
            new Array32FW.Builder<>(new HttpHeaderFW.Builder(), new HttpHeaderFW())
                .wrap(new UnsafeBufferEx(new byte[64]), 0, 64)
                .build();

    private static final Pattern REQUEST_LINE_PATTERN =
            Pattern.compile("(?<method>[A-Z]+)\\s+(?<target>[^\\s]+)\\s+(?<version>HTTP/\\d\\.\\d)\r\n");
    private static final Pattern VERSION_PATTERN = Pattern.compile("HTTP/1\\.\\d");
    private static final Pattern HEADER_LINE_PATTERN = Pattern.compile("(?<name>[^\\s:]+):\\s*(?<value>[^\r\n]*)\r\n");
    private static final Pattern CONNECTION_CLOSE_PATTERN = Pattern.compile("(^|\\s*,\\s*)close(\\s*,\\s*|$)");

    private static final byte[] COLON_SPACE_BYTES = ": ".getBytes(US_ASCII);
    private static final byte[] CRLFCRLF_BYTES = "\r\n\r\n".getBytes(US_ASCII);
    private static final byte[] CRLF_BYTES = "\r\n".getBytes(US_ASCII);
    private static final byte[] SEMICOLON_BYTES = ";".getBytes(US_ASCII);

    private static final byte COLON_BYTE = ':';
    private static final byte HYPHEN_BYTE = '-';
    private static final byte COMMA_BYTE = ',';
    private static final int HUFFMAN_DECODE_CAPACITY = 4096;
    private static final byte SPACE_BYTE = ' ';
    private static final byte TAB_BYTE = '\t';
    private static final byte VERTICAL_TAB_BYTE = 0x0b;
    private static final byte FORM_FEED_BYTE = 0x0c;
    private static final byte SLASH_BYTE = '/';
    private static final byte DELETE_BYTE = 0x7f;
    private static final byte[] HTTP_1_PREFIX_BYTES = "HTTP/1.".getBytes(US_ASCII);
    private static final byte[] HOST_NAME_BYTES = "host".getBytes(US_ASCII);
    private static final byte[][] LINE_DECODED_HEADER_NAMES =
    {
        "connection".getBytes(US_ASCII),
        "content-length".getBytes(US_ASCII),
        "http2-settings".getBytes(US_ASCII),
        "transfer-encoding".getBytes(US_ASCII),
        "upgrade".getBytes(US_ASCII)
    };
    private static final byte ZERO_BYTE = '0';

    private static final byte[] HTTP_1_1_BYTES = "HTTP/1.1".getBytes(US_ASCII);
    private static final byte[] REASON_UNRECOGNIZED_STATUS_BYTES = "Unrecognized Status".getBytes(US_ASCII);

    private static final DirectBufferEx ZERO_CHUNK = new UnsafeBufferEx("0\r\n\r\n".getBytes(US_ASCII));
    private static final DirectBufferEx RESPONSE_101_H2C = new UnsafeBufferEx(
        "HTTP/1.1 101 Switching Protocols\r\nConnection: Upgrade\r\nUpgrade: h2c\r\n\r\n".getBytes(US_ASCII));

    private static final DirectBufferEx ERROR_400_BAD_REQUEST =
            initResponse(400, "Bad Request");
    private static final DirectBufferEx ERROR_400_BAD_REQUEST_OBSOLETE_LINE_FOLDING =
            initResponse(400, "Bad Request - obsolete line folding not supported");
    private static final DirectBufferEx ERROR_414_REQUEST_URI_TOO_LONG =
            initResponse(414, "Request URI Too Long");
    private static final DirectBufferEx ERROR_431_HEADERS_TOO_LARGE =
            initResponse(431, "Request Header Fields Too Large");
    private static final DirectBufferEx ERROR_501_UNSUPPORTED_TRANSFER_ENCODING =
            initResponse(501, "Unsupported Transfer-Encoding");
    private static final DirectBufferEx ERROR_501_METHOD_NOT_IMPLEMENTED =
            initResponse(501, "Not Implemented");
    private static final DirectBufferEx ERROR_505_VERSION_NOT_SUPPORTED =
            initResponse(505, "HTTP Version Not Supported");
    private static final DirectBufferEx ERROR_502_BAD_GATEWAY =
            initResponse(502, "Bad Gateway");
    private static final DirectBufferEx ERROR_507_INSUFFICIENT_STORAGE =
            initResponse(507, "Insufficient Storage");

    private static final String HEADER_NAME_ACCESS_CONTROL_REQUEST_METHOD = "access-control-request-method";
    private static final String HEADER_NAME_ACCESS_CONTROL_REQUEST_HEADERS = "access-control-request-headers";
    private static final String HEADER_NAME_ACCESS_CONTROL_EXPOSE_HEADERS = "access-control-expose-headers";
    private static final String HEADER_NAME_METHOD = ":method";
    private static final String HEADER_NAME_ORIGIN = "origin";
    private static final String HEADER_NAME_SCHEME = ":scheme";
    private static final String HEADER_NAME_AUTHORITY = ":authority";
    private static final String HEADER_NAME_CONTENT_TYPE = "content-type";
    private static final String HEADER_NAME_CONTENT_LENGTH = "content-length";

    private static final String METHOD_NAME_OPTIONS = "OPTIONS";
    private static final String METHOD_NAME_POST = "POST";

    private static final String CHALLENGE_RESPONSE_METHOD = METHOD_NAME_POST;
    private static final String CHALLENGE_RESPONSE_CONTENT_TYPE = "application/x-challenge-response";
    private static final String CHALLENGE_RESPONSE_CONTENT_LENGTH = "0";

    private static final String8FW HEADER_ACCESS_CONTROL_ALLOW_ORIGIN = new String8FW("access-control-allow-origin");
    private static final String8FW HEADER_ACCESS_CONTROL_ALLOW_METHODS = new String8FW("access-control-allow-methods");
    private static final String8FW HEADER_ACCESS_CONTROL_ALLOW_HEADERS = new String8FW("access-control-allow-headers");
    private static final String8FW HEADER_ACCESS_CONTROL_EXPOSE_HEADERS = new String8FW("access-control-expose-headers");
    private static final String8FW HEADER_AUTHORITY = new String8FW(":authority");
    private static final String8FW HEADER_CONNECTION = new String8FW("connection");
    private static final String8FW HEADER_CONTENT_LENGTH = new String8FW("content-length");
    private static final String8FW HEADER_METHOD = new String8FW(":method");
    private static final String8FW HEADER_PATH = new String8FW(":path");
    private static final String8FW HEADER_SCHEME = new String8FW(":scheme");
    private static final String8FW HEADER_SERVER = new String8FW("server");
    private static final String8FW HEADER_STATUS = new String8FW(":status");
    private static final String8FW HEADER_TRANSFER_ENCODING = new String8FW("transfer-encoding");
    private static final String8FW HEADER_UPGRADE = new String8FW("upgrade");
    private static final String8FW HEADER_VARY = new String8FW("vary");
    private static final String8FW HEADER_ALT_SVC = new String8FW("alt-svc");

    private static final byte[] ALT_SVC_PLACEHOLDER_BYTES = "http=".getBytes(US_ASCII);
    private static final byte[] ALT_SVC_ALPN_HTTP_1_1_BYTES = "http%2F1.1".getBytes(US_ASCII);
    private static final byte[] ALT_SVC_ALPN_HTTP_2_BYTES = "h2".getBytes(US_ASCII);

    private static final String16FW ACCESS_CONTROL_WILDCARD = new String16FW("*");
    private static final String16FW CONNECTION_CLOSE = new String16FW("close");
    private static final String16FW SCHEME_HTTP = new String16FW("http");
    private static final String16FW SCHEME_HTTPS = new String16FW("https");
    private static final String16FW STATUS_200 = new String16FW("200");
    private static final String16FW STATUS_204 = new String16FW("204");
    private static final String16FW STATUS_304 = new String16FW("304");
    private static final String16FW STATUS_400 = new String16FW("400");
    private static final String16FW STATUS_401 = new String16FW("401");
    private static final String16FW STATUS_403 = new String16FW("403");
    private static final String16FW STATUS_429 = new String16FW("429");
    private static final String8FW HEADER_RETRY_AFTER = new String8FW("retry-after");
    private static final String16FW CONTENT_TYPE_JSON = new String16FW("application/json");
    private static final String16FW STATUS_404 = new String16FW("404");
    private static final String16FW STATUS_500 = new String16FW("500");
    private static final String16FW STATUS_502 = new String16FW("502");
    private static final String16FW TRANSFER_ENCODING_CHUNKED = new String16FW("chunked");

    private static final HttpHeaderFW HEADER_ACCESS_CONTROL_ALLOW_ORIGIN_WILDCARD =
            new HttpHeaderFW.Builder()
                .wrap(new UnsafeBufferEx(new byte[64]), 0, 64)
                .name(HEADER_ACCESS_CONTROL_ALLOW_ORIGIN)
                .value(ACCESS_CONTROL_WILDCARD)
                .build();

    private static final HttpHeaderFW HEADER_ACCESS_CONTROL_ALLOW_METHODS_WILDCARD =
            new HttpHeaderFW.Builder()
                .wrap(new UnsafeBufferEx(new byte[64]), 0, 64)
                .name(HEADER_ACCESS_CONTROL_ALLOW_METHODS)
                .value(ACCESS_CONTROL_WILDCARD)
                .build();

    private static final HttpHeaderFW HEADER_ACCESS_CONTROL_ALLOW_HEADERS_WILDCARD =
            new HttpHeaderFW.Builder()
                .wrap(new UnsafeBufferEx(new byte[64]), 0, 64)
                .name(HEADER_ACCESS_CONTROL_ALLOW_HEADERS)
                .value(ACCESS_CONTROL_WILDCARD)
                .build();

    private static final HttpHeaderFW HEADER_ACCESS_CONTROL_EXPOSE_HEADERS_WILDCARD =
            new HttpHeaderFW.Builder()
                .wrap(new UnsafeBufferEx(new byte[64]), 0, 64)
                .name(HEADER_ACCESS_CONTROL_EXPOSE_HEADERS)
                .value(ACCESS_CONTROL_WILDCARD)
                .build();

    private static final HttpHeaderFW HEADER_VARY_ORIGIN =
            new HttpHeaderFW.Builder()
                .wrap(new UnsafeBufferEx(new byte[64]), 0, 64)
                .name(HEADER_VARY)
                .value(HEADER_NAME_ORIGIN)
                .build();

    private static final Array32FW<HttpHeaderFW> DEFAULT_HEADERS =
            new Array32FW.Builder<>(new HttpHeaderFW.Builder(), new HttpHeaderFW())
                    .wrap(new UnsafeBufferEx(new byte[64]), 0, 64)
                    .item(i -> i.name(HEADER_STATUS).value(STATUS_200))
                    .item(i -> i.name(HEADER_CONNECTION).value(CONNECTION_CLOSE))
                    .build();
    private static final Array32FW<HttpHeaderFW> DEFAULT_TRAILERS =
            new Array32FW.Builder<>(new HttpHeaderFW.Builder(), new HttpHeaderFW())
                         .wrap(new UnsafeBufferEx(new byte[8]), 0, 8)
                         .build();

    private static final Map<String16FW, String> SCHEME_PORTS;

    private static final Int2ObjectHashMap<byte[]> STATUS_REASONS;

    private static final Set<String> SUPPORTED_METHODS =
            new HashSet<>(asList("GET",
                                 "HEAD",
                                 "POST",
                                 "PUT",
                                 "PATCH",
                                 "DELETE",
                                 "CONNECT",
                                 "OPTIONS",
                                 "TRACE"));

    private static final int MAXIMUM_METHOD_LENGTH = SUPPORTED_METHODS.stream().mapToInt(String::length).max().getAsInt();

    private static final byte[][] SUPPORTED_METHOD_BYTES =
        SUPPORTED_METHODS.stream().map(method -> method.getBytes(US_ASCII)).toArray(byte[][]::new);

    static
    {
        final Map<String16FW, String> schemePorts = new HashMap<>();
        schemePorts.put(SCHEME_HTTP, "80");
        schemePorts.put(SCHEME_HTTPS, "443");
        SCHEME_PORTS = schemePorts;
    }

    static
    {
        final Int2ObjectHashMap<byte[]> reasons = new Int2ObjectHashMap<>();

        reasons.put(100, "Continue".getBytes(US_ASCII));
        reasons.put(101, "Switching Protocols".getBytes(US_ASCII));
        reasons.put(102, "Processing".getBytes(US_ASCII));
        reasons.put(103, "Early Hints".getBytes(US_ASCII));

        reasons.put(200, "OK".getBytes(US_ASCII));
        reasons.put(201, "Created".getBytes(US_ASCII));
        reasons.put(202, "Accepted".getBytes(US_ASCII));
        reasons.put(203, "Not Authoritive Information".getBytes(US_ASCII));
        reasons.put(204, "No Content".getBytes(US_ASCII));
        reasons.put(205, "Reset Content".getBytes(US_ASCII));
        reasons.put(206, "Partial Content".getBytes(US_ASCII));
        reasons.put(207, "Multi-Status".getBytes(US_ASCII));
        reasons.put(208, "Already Supported".getBytes(US_ASCII));
        reasons.put(226, "IM Used".getBytes(US_ASCII));

        reasons.put(300, "Multiple Choices".getBytes(US_ASCII));
        reasons.put(301, "Moved Permanently".getBytes(US_ASCII));
        reasons.put(302, "Found".getBytes(US_ASCII));
        reasons.put(303, "See Other".getBytes(US_ASCII));
        reasons.put(304, "Not Modified".getBytes(US_ASCII));
        reasons.put(305, "Use Proxy".getBytes(US_ASCII));
        reasons.put(307, "Temporary Redirect".getBytes(US_ASCII));
        reasons.put(308, "Permanent Redirect".getBytes(US_ASCII));

        reasons.put(400, "Bad Request".getBytes(US_ASCII));
        reasons.put(401, "Unauthorized".getBytes(US_ASCII));
        reasons.put(402, "Payment required".getBytes(US_ASCII));
        reasons.put(403, "Forbidden".getBytes(US_ASCII));
        reasons.put(404, "Not Found".getBytes(US_ASCII));
        reasons.put(405, "Method Not Allowed".getBytes(US_ASCII));
        reasons.put(406, "Not Acceptable".getBytes(US_ASCII));
        reasons.put(407, "Proxy Authentication Required".getBytes(US_ASCII));
        reasons.put(408, "Request Timeout".getBytes(US_ASCII));
        reasons.put(409, "Conflict".getBytes(US_ASCII));
        reasons.put(410, "Gone".getBytes(US_ASCII));
        reasons.put(411, "Length Required".getBytes(US_ASCII));
        reasons.put(412, "Precondition Failed".getBytes(US_ASCII));
        reasons.put(413, "Content Too Large".getBytes(US_ASCII));
        reasons.put(414, "URI Too Long".getBytes(US_ASCII));
        reasons.put(415, "Unsupported Media Type".getBytes(US_ASCII));
        reasons.put(416, "Range Not Satisfiable".getBytes(US_ASCII));
        reasons.put(417, "Expectation Failed".getBytes(US_ASCII));
        reasons.put(421, "Misdirected Request".getBytes(US_ASCII));
        reasons.put(422, "Unprocessable Content".getBytes(US_ASCII));
        reasons.put(423, "Locked".getBytes(US_ASCII));
        reasons.put(424, "Failed Dependency".getBytes(US_ASCII));
        reasons.put(425, "Too Early".getBytes(US_ASCII));
        reasons.put(426, "Upgrade Required".getBytes(US_ASCII));
        reasons.put(428, "Precondition Required".getBytes(US_ASCII));
        reasons.put(429, "Too Many Requests".getBytes(US_ASCII));
        reasons.put(431, "Request Header Fields Too Large".getBytes(US_ASCII));
        reasons.put(451, "Unavailable For Legal Reasons".getBytes(US_ASCII));

        reasons.put(500, "Internal Server Error".getBytes(US_ASCII));
        reasons.put(501, "Not Implemented".getBytes(US_ASCII));
        reasons.put(502, "Bad Gateway".getBytes(US_ASCII));
        reasons.put(503, "Service Unavailable".getBytes(US_ASCII));
        reasons.put(504, "Gateway Timeout".getBytes(US_ASCII));
        reasons.put(505, "HTTP Version Not Supported".getBytes(US_ASCII));
        reasons.put(506, "Variant Also Negotiates".getBytes(US_ASCII));
        reasons.put(507, "Insufficient Storage".getBytes(US_ASCII));
        reasons.put(508, "Loop Detected".getBytes(US_ASCII));
        reasons.put(511, "Network Authentication Required".getBytes(US_ASCII));

        STATUS_REASONS = reasons;
    }

    private final Array32FW.Builder<HttpHeaderFW.Builder, HttpHeaderFW> headersRW =
            new Array32FW.Builder<>(new HttpHeaderFW.Builder(), new HttpHeaderFW());

    private final MutableDirectBufferEx altSvcHeadersBuffer = new UnsafeBufferEx(new byte[8192]);
    private final MutableDirectBufferEx altSvcValueBuffer = new UnsafeBufferEx(new byte[1024]);
    private final MutableDirectBufferEx altSvcRawBuffer = new UnsafeBufferEx(new byte[1024]);
    private final Array32FW.Builder<HttpHeaderFW.Builder, HttpHeaderFW> altSvcHeadersRW =
            new Array32FW.Builder<>(new HttpHeaderFW.Builder(), new HttpHeaderFW());
    private final String16FW.Builder altSvcValueRW = new String16FW.Builder();

    private final MutableDirectBufferEx eventStreamHeadersBuffer = new UnsafeBufferEx(new byte[16384]);
    private final MutableDirectBufferEx eventStreamRawBuffer = new UnsafeBufferEx(new byte[8192]);
    private final MutableDirectBufferEx eventStreamValueBuffer = new UnsafeBufferEx(new byte[8194]);
    private final Array32FW.Builder<HttpHeaderFW.Builder, HttpHeaderFW> eventStreamHeadersRW =
            new Array32FW.Builder<>(new HttpHeaderFW.Builder(), new HttpHeaderFW());
    private final String16FW.Builder eventStreamValueRW = new String16FW.Builder();

    private final String16FW.Builder httpStatusRW =
            new String16FW.Builder().wrap(new UnsafeBufferEx(new byte[16]), 0, 16);

    private final Array32FW<HttpHeaderFW> headers200;
    private final Array32FW<HttpHeaderFW> headers204;
    private final Array32FW<HttpHeaderFW> headers400;
    private final Array32FW<HttpHeaderFW> headers502;
    private final Predicate<HttpHeaderFW> invalidResponseField = this::isResponseFieldInvalid;
    private final Array32FW<HttpHeaderFW> headers401;
    private final Array32FW<HttpHeaderFW> headers403;
    private final Array32FW<HttpHeaderFW> headers404;
    private final Array32FW<HttpHeaderFW> headers500;
    private final DirectBufferEx response400;
    private final DirectBufferEx response401;
    private final DirectBufferEx response403;
    private final DirectBufferEx response404;

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final MutableDirectBufferEx payloadRO = new UnsafeBufferEx(0, 0);
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final FlushFW flushRO = new FlushFW();

    private final HttpBeginExFW beginExRO = new HttpBeginExFW();
    private final HttpFlushExFW flushExRO = new HttpFlushExFW();
    private final HttpEndExFW endExRO = new HttpEndExFW();
    private final HttpDataExFW dataExRO = new HttpDataExFW();
    private final HttpSseEventFW.Builder eventRW = new HttpSseEventFW.Builder();
    private final OctetsFW eventPayloadRO = new OctetsFW();
    private final OctetsFW eventModelRO = new OctetsFW();
    private final HttpResetExFW resetExRO = new HttpResetExFW();

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();

    private final ProxyBeginExFW proxyBeginExRO = new ProxyBeginExFW();

    private final HttpBeginExFW.Builder beginExRW = new HttpBeginExFW.Builder();
    private final HttpBeginExFW.Builder newBeginExRW = new HttpBeginExFW.Builder();
    private final HttpBeginExFW.Builder modelBeginExRW = new HttpBeginExFW.Builder();
    private final HttpEndExFW.Builder endExRW = new HttpEndExFW.Builder();

    private final WindowFW windowRO = new WindowFW();
    private final ResetFW resetRO = new ResetFW();
    private final RedirectFW redirectRO = new RedirectFW();
    private final SignalFW signalRO = new SignalFW();

    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final ChallengeFW.Builder challengeRW = new ChallengeFW.Builder();

    private final HttpChallengeExFW.Builder challengeExRW = new HttpChallengeExFW.Builder();

    private final HttpServerDecoder decodeHeaders = this::decodeHeaders;
    private final HttpServerDecoder decodeAwaitingAdmission = this::decodeAwaitingAdmission;
    private final HttpServerDecoder decodeHeadersOnly = this::decodeHeadersOnly;
    private final HttpServerDecoder decodeChunkHeader = this::decodeChunkHeader;
    private final HttpServerDecoder decodeChunkBody = this::decodeChunkBody;
    private final HttpServerDecoder decodeChunkEnd = this::decodeChunkEnd;
    private final HttpServerDecoder decodeContent = this::decodeContent;
    private final HttpServerDecoder decodeEmptyContent = this::decodeEmptyContent;
    private final HttpServerDecoder decodeTrailers = this::decodeTrailers;
    private final HttpServerDecoder decodeEmptyLines = this::decodeEmptyLines;
    private final HttpServerDecoder decodeUpgraded = this::decodeUpgraded;
    private final HttpServerDecoder decodeIgnore = this::decodeIgnore;
    private final HttpServerDecoder decodeDelegated = this::decodeDelegated;
    private final HttpServerDecoder decodeDelegating = this::decodeDelegating;

    private final MutableInteger codecOffset = new MutableInteger();
    private final MutableBoolean hasAuthority = new MutableBoolean();
    private final MutableReference<String> connectionRef = new MutableReference<>();

    private final Http2PrefaceFW http2PrefaceRO = new Http2PrefaceFW();
    private final Http2FrameInfoFW http2FrameInfoRO = new Http2FrameInfoFW();
    private final Http2FrameInfoFW encodeFrameInfoRO = new Http2FrameInfoFW();
    private final Http2SettingsFW http2SettingsRO = new Http2SettingsFW();
    private final Http2GoawayFW http2GoawayRO = new Http2GoawayFW();
    private final Http2PingFW http2PingRO = new Http2PingFW();
    private final Http2DataFW http2DataRO = new Http2DataFW();
    private final Http2HeadersFW http2HeadersRO = new Http2HeadersFW();
    private final Http2ContinuationFW http2ContinuationRO = new Http2ContinuationFW();
    private final Http2WindowUpdateFW http2WindowUpdateRO = new Http2WindowUpdateFW();
    private final Http2RstStreamFW http2RstStreamRO = new Http2RstStreamFW();
    private final Http2PriorityFW http2PriorityRO = new Http2PriorityFW();

    private final Http2SettingsFW.Builder http2SettingsRW = new Http2SettingsFW.Builder();
    private final Http2GoawayFW.Builder http2GoawayRW = new Http2GoawayFW.Builder();
    private final Http2PingFW.Builder http2PingRW = new Http2PingFW.Builder();
    private final Http2DataFW.Builder http2DataRW = new Http2DataFW.Builder();
    private final Http2HeadersFW.Builder http2HeadersRW = new Http2HeadersFW.Builder();
    private final Http2WindowUpdateFW.Builder http2WindowUpdateRW = new Http2WindowUpdateFW.Builder();
    private final Http2RstStreamFW.Builder http2RstStreamRW = new Http2RstStreamFW.Builder();
    private final Http2PushPromiseFW.Builder http2PushPromiseRW = new Http2PushPromiseFW.Builder();

    private final HpackHeaderBlockFW headerBlockRO = new HpackHeaderBlockFW();

    private final MutableInteger payloadRemaining = new MutableInteger(0);

    private final Http2ServerDecoder decodeHttp2Preface = this::decodeHttp2Preface;
    private final Http2ServerDecoder decodeHttp2FrameType = this::decodeHttp2FrameType;
    private final Http2ServerDecoder decodeHttp2Settings = this::decodeHttp2Settings;
    private final Http2ServerDecoder decodeHttp2Ping = this::decodeHttp2Ping;
    private final Http2ServerDecoder decodeHttp2Goaway = this::decodeGoaway;
    private final Http2ServerDecoder decodeHttp2WindowUpdate = this::decodeHttp2WindowUpdate;
    private final Http2ServerDecoder decodeHttp2Headers = this::decodeHttp2Headers;
    private final Http2ServerDecoder decodeHttp2Continuation = this::decodeHttp2Continuation;
    private final Http2ServerDecoder decodeHttp2Data = this::decodeHttp2Data;
    private final Http2ServerDecoder decodeHttp2DataPayload = this::decodeHttp2DataPayload;
    private final Http2ServerDecoder decodeHttp2UpgradeContent = this::decodeHttp2UpgradeContent;
    private final Http2ServerDecoder decodeHttp2UpgradePreface = this::decodeHttp2UpgradePreface;
    private final Http2ServerDecoder decodeHttp2DataPadding = this::decodeHttp2DataPadding;
    private final Http2ServerDecoder decodeHttp2Priority = this::decodePriority;
    private final Http2ServerDecoder decodeHttp2RstStream = this::decodeHttp2RstStream;
    private final Http2ServerDecoder decodeHttp2IgnoreOne = this::decodeHttp2IgnoreOne;
    private final Http2ServerDecoder decodeHttp2IgnoreAll = this::decodeHttp2IgnoreAll;

    private final EnumMap<Http2FrameType, Http2ServerDecoder> decodersByFrameType;
    private final MutableDirectBufferEx modelBuffer;
    private final MutableDirectBufferEx modelValueBuffer;
    private final MutableDirectBufferEx modelBeginExBuffer;
    private final MutableBoolean modelValid = new MutableBoolean();

    {
        final EnumMap<Http2FrameType, Http2ServerDecoder> decodersByFrameType = new EnumMap<>(Http2FrameType.class);
        decodersByFrameType.put(Http2FrameType.SETTINGS, decodeHttp2Settings);
        decodersByFrameType.put(Http2FrameType.PING, decodeHttp2Ping);
        decodersByFrameType.put(Http2FrameType.GO_AWAY, decodeHttp2Goaway);
        decodersByFrameType.put(Http2FrameType.WINDOW_UPDATE, decodeHttp2WindowUpdate);
        decodersByFrameType.put(Http2FrameType.HEADERS, decodeHttp2Headers);
        decodersByFrameType.put(Http2FrameType.CONTINUATION, decodeHttp2Continuation);
        decodersByFrameType.put(Http2FrameType.DATA, decodeHttp2Data);
        decodersByFrameType.put(Http2FrameType.PRIORITY, decodeHttp2Priority);
        decodersByFrameType.put(Http2FrameType.RST_STREAM, decodeHttp2RstStream);
        this.decodersByFrameType = decodersByFrameType;
    }

    private final Http2HeadersDecoder headersDecoder = new Http2HeadersDecoder();
    private final Http2HeadersEncoder headersEncoder = new Http2HeadersEncoder();

    private final HttpConfiguration config;
    private final int connectionWindow;
    private final int connectionWindowLowMark;
    private final MutableDirectBufferEx codecBuffer;
    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx frameBuffer;
    private final BufferPool bufferPool;
    private final EngineContext context;
    private final Clock clock;
    private final BindingHandler streamFactory;
    private final LongUnaryOperator supplyInitialId;
    private final LongUnaryOperator supplyReplyId;
    private final LongSupplier supplyBudgetId;
    private final LongFunction<GuardHandler> supplyGuard;
    private final Signaler signaler;
    private final Http2Settings initialSettings;
    private final BufferPool headersPool;
    private final MutableDirectBufferEx extBuffer;
    private final MutableDirectBufferEx eventBuffer;
    private final MutableDirectBufferEx eventIdBuffer;
    private final MutableDirectBufferEx eventTypeBuffer;
    private final MutableDirectBufferEx eventRetryBuffer;
    private final UnsafeBufferEx eventIdView;
    private final UnsafeBufferEx eventTypeView;
    private final UnsafeBufferEx eventRetryView;
    private final int decodeMax;
    private final int encodeMax;
    private final int proxyTypeId;
    private final int httpTypeId;
    private final Matcher requestLine;
    private final Matcher versionPart;
    private final Matcher headerLine;
    private final HttpRequestHeaders requestHeaders = new HttpRequestHeaders();
    private final MutableDirectBufferEx decodedNameBuffer = new UnsafeBufferEx(new byte[256]);
    private String16FW decodedScheme;
    private DirectBufferEx decodedValueBuffer;
    private int decodedValueOffset;
    private int decodedValueLength;
    private int decodedNameLength;
    private final Consumer<HttpHeaderFW.Builder> decodedSchemeItem = h -> h.name(HEADER_SCHEME).value(decodedScheme);
    private final Consumer<HttpHeaderFW.Builder> decodedMethodItem =
        h -> h.name(HEADER_METHOD).value(decodedValueBuffer, decodedValueOffset, decodedValueLength);
    private final Consumer<HttpHeaderFW.Builder> decodedPathItem =
        h -> h.name(HEADER_PATH).value(decodedValueBuffer, decodedValueOffset, decodedValueLength);
    private final Consumer<HttpHeaderFW.Builder> decodedAuthorityItem =
        h -> h.name(HEADER_AUTHORITY).value(decodedValueBuffer, decodedValueOffset, decodedValueLength);
    private final Consumer<HttpHeaderFW.Builder> decodedHeaderItem =
        h -> h.name(decodedNameBuffer, 0, decodedNameLength).value(decodedValueBuffer, decodedValueOffset, decodedValueLength);

    private final Matcher connectionClose;
    private final int maximumHeadersSize;
    private final Long2ObjectHashMap<HttpBindingConfig> bindings;
    private final HttpEventContext event;

    public HttpServerFactory(
        HttpConfiguration config,
        EngineContext context)
    {
        this.config = config;
        this.connectionWindow = config.connectionWindow();
        this.connectionWindowLowMark = connectionWindow >> 1;
        this.context = context;
        this.clock = context.clock();
        this.writeBuffer = context.writeBuffer();
        this.bufferPool = context.bufferPool();
        this.streamFactory = context.streamFactory();
        this.supplyInitialId = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.supplyBudgetId = context::supplyBudgetId;
        this.supplyGuard = context::supplyGuard;
        this.signaler = context.signaler();
        this.headersPool = bufferPool.duplicate();
        this.initialSettings = new Http2Settings(config, headersPool);
        this.codecBuffer = context.writeBuffer("codec");
        this.frameBuffer = context.writeBuffer("frame");
        this.extBuffer = context.writeBuffer("extension");
        this.eventBuffer = context.writeBuffer("event");
        this.eventIdBuffer = new UnsafeBufferEx(new byte[EVENT_FIELD_VALUE_MAX]);
        this.eventTypeBuffer = new UnsafeBufferEx(new byte[EVENT_FIELD_VALUE_MAX]);
        this.eventRetryBuffer = new UnsafeBufferEx(new byte[EVENT_FIELD_VALUE_MAX]);
        this.eventIdView = new UnsafeBufferEx(new byte[0]);
        this.eventTypeView = new UnsafeBufferEx(new byte[0]);
        this.eventRetryView = new UnsafeBufferEx(new byte[0]);
        this.modelBuffer = context.writeBuffer("model");
        this.modelValueBuffer = context.writeBuffer("modelValue");
        this.modelBeginExBuffer = context.writeBuffer("modelBeginEx");
        this.httpTypeId = context.supplyTypeId(HttpBinding.NAME);
        this.proxyTypeId = context.supplyTypeId("proxy");
        this.requestLine = REQUEST_LINE_PATTERN.matcher("");
        this.headerLine = HEADER_LINE_PATTERN.matcher("");
        this.versionPart = VERSION_PATTERN.matcher("");
        this.connectionClose = CONNECTION_CLOSE_PATTERN.matcher("");
        this.maximumHeadersSize = bufferPool.slotCapacity();
        this.decodeMax = bufferPool.slotCapacity();
        this.encodeMax = bufferPool.slotCapacity();
        this.bindings = new Long2ObjectHashMap<>();
        this.event = new HttpEventContext(context);

        this.headers200 = initHeaders(config, STATUS_200);
        this.headers204 = initHeaders(config, STATUS_204);
        this.headers400 = initHeadersEmpty(config, STATUS_400);
        this.headers401 = initHeaders(config, STATUS_401);
        this.headers403 = initHeaders(config, STATUS_403);
        this.headers404 = initHeadersEmpty(config, STATUS_404);
        this.headers500 = initHeadersEmpty(config, STATUS_500);
        this.headers502 = initHeadersEmpty(config, STATUS_502);
        this.response400 = initResponse(config, 400, "Bad Request");
        this.response401 = initResponse(config, 401, "Unauthorized");
        this.response403 = initResponse(config, 403, "Forbidden");
        this.response404 = initResponse(config, 404, "Not Found");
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
        MessageConsumer network)
    {
        final BeginFW begin = beginRO.wrap(buffer, index, index + length);
        final long originId = begin.originId();
        final long routedId = begin.routedId();

        HttpBindingConfig binding = bindings.get(routedId);

        MessageConsumer newStream = null;

        if (binding != null)
        {
            final long initialId = begin.streamId();
            final long affinity = begin.affinity();

            HttpVersion version = null;
            boolean secure = false;

            ProxyBeginExFW beginEx = begin.extension().get(proxyBeginExRO::tryWrap);
            if (beginEx != null && beginEx.typeId() == proxyTypeId)
            {
                Array32FW<ProxyInfoFW> infos = beginEx.infos();
                ProxyInfoFW alpn = infos.matchFirst(i -> i.kind() == ALPN);

                secure = infos.matchFirst(i -> i.kind() == SECURE && i.secure().kind() == VERSION) != null;

                if (secure && alpn != null)
                {
                    version = HttpVersion.of(alpn.alpn().asString());
                }
            }

            SortedSet<HttpVersion> supportedVersions = binding.versions();

            if (version == null && !supportedVersions.isEmpty())
            {
                // defaults to HTTP/1.1 if supported
                version = supportedVersions.first();
            }

            if (supportedVersions.contains(version))
            {
                switch (version)
                {
                case HTTP_1_1:
                    final boolean upgrade = !secure && supportedVersions.contains(HttpVersion.HTTP_2);
                    final HttpServer http11 =
                            new HttpServer(binding, network, originId, routedId, initialId, affinity, secure, upgrade);
                    newStream = upgrade ? http11::onNetworkUpgradeable : http11::onNetwork;
                    break;
                case HTTP_2:
                    final Http2Server http2 =
                        new Http2Server(binding, network, originId, routedId, initialId, affinity);
                    newStream = http2::onNetwork;
                    break;
                }
            }
        }

        return newStream;
    }

    private MessageConsumer newStream(
        MessageConsumer sender,
        long originId,
        long routedId,
        long redirectedId,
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
                .redirectedId(redirectedId)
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
                .budgetId(budgetId)
                .reserved(reserved)
                .payload(buffer, index, length)
                .extension(extension.buffer(), extension.offset(), extension.sizeof())
                .build();

        receiver.accept(data.typeId(), data.buffer(), data.offset(), data.sizeof());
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
        int flags,
        DirectBufferEx buffer,
        int index,
        int length,
        Flyweight extension)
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
                .payload(buffer, index, length)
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

    private int decodeHeaders(
        HttpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final HttpBeginExFW.Builder httpBeginEx = beginExRW.wrap(codecBuffer, 0, codecBuffer.capacity())
                                                           .typeId(httpTypeId);

        server.upgradeProtocol = null;
        server.upgradeSettings = null;

        DirectBufferEx error = null;

        final int endOfStartAt = limitOfBytes(buffer, offset, limit, CRLF_BYTES);
        if (endOfStartAt != -1)
        {
            if (server.upgrade &&
                endOfStartAt >= offset + 16 &&
                CharSequence.compare("PRI * HTTP/2.0\r\n", new AsciiSequenceView(buffer, offset, 16)) == 0)
            {
                server.delegate = new Http2Server(server);
                server.decoder = decodeDelegating;
                signaler.signalNow(server.originId, server.routedId, server.replyId, traceId, DELEGATE_SIGNAL, 0);
                return offset;
            }

            hasAuthority.value = false;
            error = endOfStartAt - offset < maximumHeadersSize &&
                    decodeStartLineAscii(buffer, offset, endOfStartAt, httpBeginEx, server.decodeScheme)
                ? null
                : decodeStartLine(buffer, offset, endOfStartAt, httpBeginEx, hasAuthority, server.decodeScheme);
        }
        else if (limit - offset >= maximumHeadersSize)
        {
            error = ERROR_414_REQUEST_URI_TOO_LONG;
        }
        else
        {
            final int endOfMethodLimit = Math.min(limit, offset + MAXIMUM_METHOD_LENGTH);
            final int endOfMethodAt = indexOfByte(buffer, offset, endOfMethodLimit, SPACE_BYTE);
            if (endOfMethodAt != -1)
            {
                final CharSequence method = new AsciiSequenceView(buffer, offset, endOfMethodAt - offset);
                if (!SUPPORTED_METHODS.contains(method))
                {
                    error = ERROR_501_METHOD_NOT_IMPLEMENTED;
                }
            }
            else if (limit > endOfMethodLimit)
            {
                error = ERROR_400_BAD_REQUEST;
            }
        }

        final int endOfHeadersAt = limitOfBytes(buffer, offset, limit, CRLFCRLF_BYTES);
        if (error == null && endOfHeadersAt != -1)
        {
            server.decoder = decodeHeadersOnly;
            connectionRef.ref = null;

            final int endOfHeaderLinesAt = endOfHeadersAt - CRLF_BYTES.length;
            int startOfLineAt = endOfStartAt;
            for (int endOfLineAt = limitOfBytes(buffer, startOfLineAt, endOfHeaderLinesAt, CRLF_BYTES);
                    endOfLineAt != -1 && error == null;
                    startOfLineAt = endOfLineAt,
                    endOfLineAt = limitOfBytes(buffer, startOfLineAt, endOfHeaderLinesAt, CRLF_BYTES))
            {
                error = endOfLineAt - offset <= maximumHeadersSize &&
                        decodeHeaderLineAscii(buffer, startOfLineAt, endOfLineAt, httpBeginEx, hasAuthority)
                    ? null
                    : decodeHeaderLine(server, buffer, offset, startOfLineAt, endOfLineAt,
                                       httpBeginEx, hasAuthority, connectionRef);
            }

            if (error == null && !hasAuthority.value)
            {
                error = ERROR_400_BAD_REQUEST;
            }

            if (error == null)
            {
                HttpBeginExFW beginEx = httpBeginEx.build();

                final HttpRequestHeaders headers = requestHeaders;
                headers.reset(beginEx.headers());

                HttpBindingConfig binding = server.binding;
                GuardHandler guard = server.guard;
                if (server.admission == null)
                {
                    event.requestAccepted(traceId, server.routedId, guard, authorization, beginEx.headers());
                }

                if (isUpgradeH2c(server))
                {
                    server.onDecodeUpgrade(traceId, authorization, headers.materialize());
                }
                else if (isCorsPreflightRequest(headers))
                {
                    server.onDecodeCorsPreflight(traceId, authorization, headers.materialize());
                    server.decoder = decodeEmptyLines;
                }
                else if (!isCorsRequestAllowed(server.binding, headers))
                {
                    server.onDecodeHeadersError(traceId, authorization, response403);
                    server.decoder = decodeIgnore;
                }
                else
                {
                    if (CHALLENGE_RESPONSE_METHOD.equals(headers.get(HEADER_NAME_METHOD)) &&
                        CHALLENGE_RESPONSE_CONTENT_TYPE.equals(headers.get(HEADER_NAME_CONTENT_TYPE)) &&
                        CHALLENGE_RESPONSE_CONTENT_LENGTH.equals(headers.get(HEADER_NAME_CONTENT_LENGTH)))
                    {
                        final String credentialsMatch = server.credentials.apply(headers::get);
                        if (credentialsMatch != null)
                        {
                            guard.reauthorize(traceId, server.routedId, server.initialId, credentialsMatch);
                        }
                        server.doEncodeHeaders(traceId, authorization, budgetId, headers204);
                    }
                    else
                    {
                        long exchangeAuth = authorization;
                        String credentialsMatch = null;

                        if (guard != null)
                        {
                            credentialsMatch = server.credentials.apply(headers::get);
                            if (credentialsMatch != null)
                            {
                                exchangeAuth = guard.reauthorize(traceId, server.routedId, server.initialId, credentialsMatch);
                            }
                        }

                        final HttpAdmission admission = server.admission != null ? server.admission : binding.newAdmission();
                        final HttpRouteConfig route =
                            server.resolveRoute(traceId, authorization, budgetId, exchangeAuth, headers::get, admission);
                        if (server.admission != null)
                        {
                            return offset;
                        }

                        if (route != null)
                        {
                            Map<String8FW, String16FW> overrides = route.overrides();
                            Map<String, String> routeHeaders = headers;
                            if (overrides != null && (!overrides.isEmpty() || headers.duplicates()))
                            {
                                final Map<String, String> merged = headers.materialize();
                                overrides.forEach((k, v) -> merged.put(k.asString(), v.asString()));

                                final HttpBeginExFW.Builder newBeginEx = newBeginExRW
                                    .wrap(codecBuffer, 0, codecBuffer.capacity())
                                    .typeId(httpTypeId);
                                merged.forEach((k, v) -> newBeginEx.headersItem(i -> i.name(k).value(v)));
                                beginEx = newBeginEx.build();
                                routeHeaders = merged;
                            }

                            // route discovered after HttpBeginEx construction started
                            codecBuffer.putLong(beginEx.offset() + HttpBeginExFW.FIELD_OFFSET_COMPOSITE_ID, route.compositeId());

                            HttpPolicyConfig policy = binding.access().effectivePolicy(routeHeaders);
                            final String origin = policy == CROSS_ORIGIN ? routeHeaders.get(HEADER_NAME_ORIGIN) : null;

                            final HttpRouteAffinity resolved = route.resolve();

                            HttpRequestType requestType = binding.resolveRequestType(beginEx);
                            boolean headersValid = server.onDecodeHeaders(server.routedId, route.id, resolved.initialId(),
                                resolved.affinity(), traceId, exchangeAuth, policy, origin, beginEx, requestType);
                            if (!headersValid)
                            {
                                error = response400;
                            }

                            server.onAdmitted(admission, headersValid);
                        }
                        else if (admission != null && admission.refused())
                        {
                            error = responseLimited(admission);
                        }
                        else
                        {
                            error = guard != null && (exchangeAuth & MASK_AUTHORIZED) == 0
                                ? credentialsMatch != null ? response403 : response401
                                : response404;
                        }
                    }
                }
            }
        }
        else if (error == null && limit - offset >= maximumHeadersSize)
        {
            error = ERROR_431_HEADERS_TOO_LARGE;
        }

        if (error != null)
        {
            server.onDecodeHeadersError(traceId, authorization, error);
            server.decoder = decodeIgnore;
        }

        return error == null && endOfHeadersAt != -1 ? endOfHeadersAt : offset;
    }

    private int decodeAwaitingAdmission(
        HttpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return offset;
    }

    private DirectBufferEx responseLimited(
        HttpAdmission admission)
    {
        final byte[] body = limitedBody(admission);
        final StringBuilder response = new StringBuilder("HTTP/1.1 429 Too Many Requests\r\n");

        final String16FW serverHeader = config.serverHeader();
        if (serverHeader != null)
        {
            response.append("Server: ").append(serverHeader.asString()).append("\r\n");
        }

        final long retryAfter = retryAfterSeconds(admission);
        if (retryAfter > 0L)
        {
            response.append("Retry-After: ").append(retryAfter).append("\r\n");
        }

        response.append("Content-Type: application/json\r\n")
            .append("Content-Length: ").append(body.length).append("\r\n")
            .append("Connection: close\r\n\r\n")
            .append(new String(body, UTF_8));

        return new UnsafeBufferEx(response.toString().getBytes(UTF_8));
    }

    private long retryAfterSeconds(
        HttpAdmission admission)
    {
        final long retryAt = admission.retryAt();
        return retryAt > 0L ? Math.max(1L, Math.floorDiv(retryAt - clock.millis() + 999L, 1000L)) : 0L;
    }

    private static byte[] limitedBody(
        HttpAdmission admission)
    {
        final String error = admission.refusedBy() == LimitKind.QUOTA ? "quota_exceeded" : "rate_limited";
        final long retryAt = admission.retryAt();
        final String body = retryAt > 0L
            ? "{\"error\":\"%s\",\"resetAt\":\"%s\"}".formatted(error,
                Instant.ofEpochMilli(retryAt).truncatedTo(ChronoUnit.SECONDS))
            : "{\"error\":\"%s\"}".formatted(error);

        return body.getBytes(UTF_8);
    }

    private boolean isCorsRequestAllowed(
        HttpBindingConfig binding,
        Map<String, String> headers)
    {
        return !headers.containsKey(HEADER_NAME_ORIGIN) ||
               binding.access().allowRequest(headers);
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

    private boolean decodeStartLineAscii(
        DirectBufferEx buffer,
        int offset,
        int limit,
        HttpBeginExFW.Builder httpBeginEx,
        String16FW scheme)
    {
        int methodLimit = offset;
        while (methodLimit < limit && buffer.getByte(methodLimit) >= 'A' && buffer.getByte(methodLimit) <= 'Z')
        {
            methodLimit++;
        }

        final int targetAt = skipBlanks(buffer, methodLimit, limit);
        int targetLimit = targetAt;
        while (targetLimit < limit && isTargetByte(buffer.getByte(targetLimit)))
        {
            targetLimit++;
        }

        final int versionAt = skipBlanks(buffer, targetLimit, limit);

        final boolean decoded =
            methodLimit > offset &&
            targetAt > methodLimit &&
            supportedMethod(buffer, offset, methodLimit - offset) &&
            targetLimit > targetAt &&
            buffer.getByte(targetAt) == SLASH_BYTE &&
            (targetLimit - targetAt == 1 || buffer.getByte(targetAt + 1) != SLASH_BYTE) &&
            versionAt > targetLimit &&
            limit - versionAt == HTTP_1_PREFIX_BYTES.length + 1 + CRLF_BYTES.length &&
            equalsBytes(buffer, versionAt, HTTP_1_PREFIX_BYTES) &&
            buffer.getByte(versionAt + HTTP_1_PREFIX_BYTES.length) >= '0' &&
            buffer.getByte(versionAt + HTTP_1_PREFIX_BYTES.length) <= '9';

        if (decoded)
        {
            decodedScheme = scheme;
            httpBeginEx.headersItem(decodedSchemeItem);

            decodedValueBuffer = buffer;
            decodedValueOffset = offset;
            decodedValueLength = methodLimit - offset;
            httpBeginEx.headersItem(decodedMethodItem);

            decodedValueOffset = targetAt;
            decodedValueLength = targetLimit - targetAt;
            httpBeginEx.headersItem(decodedPathItem);
        }

        return decoded;
    }

    private boolean decodeHeaderLineAscii(
        DirectBufferEx buffer,
        int startOfLineAt,
        int endOfLineAt,
        HttpBeginExFW.Builder httpBeginEx,
        MutableBoolean hasAuthority)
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

            decoded = isHeaderValue(buffer, progress, endOfValueAt);
        }

        if (decoded)
        {
            if (nameEquals(HOST_NAME_BYTES))
            {
                final boolean explicitPort = indexOfByte(buffer, progress, endOfValueAt, COLON_BYTE) != -1;

                decoded = hasAuthority.value || explicitPort;

                if (decoded && !hasAuthority.value)
                {
                    httpBeginEx.headersItem(decodedAuthorityItem);
                    hasAuthority.value = true;
                }
            }
            else
            {
                decoded = !isDecodedByLine();

                if (decoded)
                {
                    httpBeginEx.headersItem(decodedHeaderItem);
                }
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

    private boolean isDecodedByLine()
    {
        boolean line = false;
        for (int index = 0; !line && index < LINE_DECODED_HEADER_NAMES.length; index++)
        {
            line = nameEquals(LINE_DECODED_HEADER_NAMES[index]);
        }
        return line;
    }

    private boolean nameEquals(
        byte[] expected)
    {
        return decodedNameLength == expected.length && equalsBytes(decodedNameBuffer, 0, expected);
    }

    private boolean supportedMethod(
        DirectBufferEx buffer,
        int offset,
        int length)
    {
        boolean supported = false;
        for (int index = 0; !supported && index < SUPPORTED_METHOD_BYTES.length; index++)
        {
            final byte[] method = SUPPORTED_METHOD_BYTES[index];
            supported = method.length == length && equalsBytes(buffer, offset, method);
        }
        return supported;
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

    private static boolean isBlank(
        byte octet)
    {
        return octet == SPACE_BYTE || octet == TAB_BYTE || octet == VERTICAL_TAB_BYTE || octet == FORM_FEED_BYTE;
    }

    private static boolean isTargetByte(
        byte octet)
    {
        return octet >= 'a' && octet <= 'z' ||
               octet >= 'A' && octet <= 'Z' ||
               octet >= '0' && octet <= '9' ||
               octet == '-' || octet == '.' || octet == '_' || octet == '~' ||
               octet == '/' || octet == '?' || octet == '=' || octet == '&' || octet == '+' || octet == ',' || octet == ';';
    }

    private static boolean isHeaderNameByte(
        byte octet)
    {
        return octet > SPACE_BYTE && octet < DELETE_BYTE && octet != COLON_BYTE;
    }

    private static boolean isHeaderValue(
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

    private DirectBufferEx decodeStartLine(
        DirectBufferEx buffer,
        int offset,
        int limit,
        HttpBeginExFW.Builder httpBeginEx,
        MutableBoolean hasAuthority,
        String16FW scheme)
    {
        DirectBufferEx error = null;
        final CharSequence startLine = new AsciiSequenceView(buffer, offset, limit - offset);
        if (startLine.length() >= maximumHeadersSize)
        {
            error = ERROR_414_REQUEST_URI_TOO_LONG;
        }
        else if (requestLine.reset(startLine).matches())
        {
            final String method = requestLine.group("method");
            final String target = requestLine.group("target");
            final String version = requestLine.group("version");

            final URI targetURI = createTargetURI(target);

            if (targetURI == null)
            {
                error = ERROR_400_BAD_REQUEST;
            }
            else if (!versionPart.reset(version).matches())
            {
                error = ERROR_505_VERSION_NOT_SUPPORTED;
            }
            else if (targetURI.getUserInfo() != null)
            {
                error = ERROR_400_BAD_REQUEST;
            }
            else if (!SUPPORTED_METHODS.contains(method))
            {
                error = ERROR_501_METHOD_NOT_IMPLEMENTED;
            }
            else
            {
                final String path = targetURI.getRawPath();
                final String query = targetURI.getRawQuery();
                final String rawAuthority = targetURI.getAuthority();
                final String authority = rawAuthority != null && rawAuthority.indexOf(':') == -1
                        ? String.format("%s:%s", rawAuthority, SCHEME_PORTS.get(scheme))
                        : rawAuthority;

                final String pathWithQuery = query != null ? String.format("%s?%s", path, query) : path;

                httpBeginEx.headersItem(h -> h.name(HEADER_SCHEME).value(scheme))
                           .headersItem(h -> h.name(HEADER_METHOD).value(method))
                           .headersItem(h -> h.name(HEADER_PATH).value(pathWithQuery));

                if (authority != null)
                {
                    httpBeginEx.headersItem(h -> h.name(HEADER_AUTHORITY).value(authority));
                    hasAuthority.value = true;
                }
            }
        }
        else
        {
            error = ERROR_400_BAD_REQUEST;
        }

        return error;
    }

    private DirectBufferEx decodeHeaderLine(
        HttpServer server,
        DirectBufferEx buffer,
        int startOfHeadersAt,
        int startOfLineAt,
        int endOfLineAt,
        HttpBeginExFW.Builder httpBeginEx,
        MutableBoolean hasAuthority,
        MutableReference<String> connection)
    {
        DirectBufferEx error = null;

        if (endOfLineAt - startOfHeadersAt > maximumHeadersSize)
        {
            error = ERROR_431_HEADERS_TOO_LARGE;
        }
        else if (headerLine.reset(new AsciiSequenceView(buffer, startOfLineAt, endOfLineAt - startOfLineAt)).matches())
        {
            final String name = headerLine.group("name").toLowerCase();
            final String value = headerLine.group("value");

            switch (name)
            {
            case "connection":
                connection.ref = value;

                if (server.decoder == decodeUpgraded)
                {
                    httpBeginEx.headersItem(h -> h.name(HEADER_CONNECTION).value(connection.ref));
                }
                break;

            case "content-length":
                if (server.decoder != decodeHeadersOnly)
                {
                    error = ERROR_400_BAD_REQUEST;
                }
                else
                {
                    final int contentLength = (int) HttpUtil.parseLength(value, Integer.MAX_VALUE);
                    if (contentLength > 0)
                    {
                        server.contentLength = contentLength;
                        server.decodableContentLength = contentLength;
                        server.decoder = decodeContent;
                    }
                    else if (contentLength == 0)
                    {
                        server.decoder = decodeEmptyContent;
                    }
                    else
                    {
                        error = ERROR_400_BAD_REQUEST;
                    }

                    if (error == null)
                    {
                        httpBeginEx.headersItem(h -> h.name(HEADER_CONTENT_LENGTH).value(value));
                    }
                }
                break;

            case "host":
                if (!hasAuthority.value)
                {
                    String authority = (value.indexOf(':') == -1)
                            ? String.format("%s:%s", value, SCHEME_PORTS.get(server.decodeScheme))
                            : value;
                    httpBeginEx.headersItem(h -> h.name(HEADER_AUTHORITY).value(authority));
                    hasAuthority.value = true;
                }
                break;

            case "http2-settings":
                server.upgradeSettings = server.upgradeSettings == null ? value : UPGRADE_SETTINGS_DUPLICATE;
                break;

            case "transfer-encoding":
                if (server.decoder != decodeHeadersOnly)
                {
                    error = ERROR_400_BAD_REQUEST;
                }
                else if (!"chunked".equals(value))
                {
                    error = ERROR_501_UNSUPPORTED_TRANSFER_ENCODING;
                }
                else
                {
                    server.decoder = decodeChunkHeader;
                    httpBeginEx.headersItem(h -> h.name(HEADER_TRANSFER_ENCODING).value(TRANSFER_ENCODING_CHUNKED));
                }
                break;

            case "upgrade":
                if ("h2c".equals(value))
                {
                    server.upgradeProtocol = value;
                }
                else if (server.decoder != decodeHeadersOnly && server.decoder != decodeEmptyContent)
                {
                    error = ERROR_400_BAD_REQUEST;
                }
                else
                {
                    // TODO: wait for 101 first
                    server.decoder = decodeUpgraded;
                    httpBeginEx.headersItem(h -> h.name(HEADER_UPGRADE).value(value));

                    if (connection.ref != null)
                    {
                        httpBeginEx.headersItem(h -> h.name(HEADER_CONNECTION).value(connection.ref));
                    }
                }
                break;

            default:
                httpBeginEx.headersItem(h -> h.name(name).value(value));
                break;
            }
        }
        else if (buffer.getByte(startOfLineAt) == SPACE_BYTE)
        {
            error = ERROR_400_BAD_REQUEST_OBSOLETE_LINE_FOLDING;
        }
        else
        {
            error = ERROR_400_BAD_REQUEST;
        }

        return error;
    }

    private int decodeHeadersOnly(
        HttpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        server.onDecodeHeadersOnly(traceId, authorization, EMPTY_OCTETS);
        server.decoder = decodeEmptyLines;
        return offset;
    }

    private int decodeEmptyContent(
        HttpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return decodeHeadersOnly(server, traceId, authorization, budgetId, reserved, buffer, offset, limit);
    }

    private int decodeChunkHeader(
        HttpServer server,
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
                server.decodableChunkSize = chunkSize != -1
                    ? chunkSize
                    : Integer.parseInt(new AsciiSequenceView(buffer, offset, chunkSizeLength), 0, chunkSizeLength, 16);
                server.decoder = server.decodableChunkSize != 0 ? decodeChunkBody : decodeTrailers;
                progress = chunkHeaderLimit;
            }
            catch (NumberFormatException ex)
            {
                server.onDecodeHeadersError(traceId, authorization, ERROR_400_BAD_REQUEST);
                server.decoder = decodeIgnore;
            }
        }

        return progress;
    }

    private int decodeChunkBody(
        HttpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final int decodableBytes = Math.min(limit - offset, server.decodableChunkSize);

        int progress = offset;
        if (decodableBytes > 0)
        {
            progress = server.onDecodeBody(traceId, authorization, budgetId, COMPLETE,
                                           buffer, offset, offset + decodableBytes, EMPTY_OCTETS);
            server.decodableChunkSize -= progress - offset;

            if (server.decodableChunkSize == 0)
            {
                server.decoder = decodeChunkEnd;
            }
        }

        return progress;
    }

    private int decodeChunkEnd(
        HttpServer server,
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
                server.onDecodeBodyError(traceId, authorization, ERROR_400_BAD_REQUEST);
                server.decoder = decodeIgnore;
            }
            else
            {
                server.decoder = decodeChunkHeader;
                progress += 2;
            }
        }
        return progress;
    }

    private int decodeContent(
        HttpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final int length = Math.min(limit - offset, server.decodableContentLength);

        int progress = offset;
        if (length > 0)
        {
            int flags = 0;
            if (server.decodableContentLength == server.contentLength)
            {
                flags = INIT;
            }
            if (server.decodableContentLength == length)
            {
                flags = fin(flags);
            }

            progress = server.onDecodeBody(traceId, authorization, budgetId, flags,
                buffer, offset, offset + length, EMPTY_OCTETS);
            server.decodableContentLength -= progress - offset;
        }

        assert server.decodableContentLength >= 0;

        if (server.decodableContentLength == 0)
        {
            server.contentLength = 0;
            server.onDecodeTrailers(traceId, authorization, EMPTY_OCTETS);
            server.decoder = decodeEmptyLines;
        }

        return progress;
    }

    private int decodeTrailers(
        HttpServer server,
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
            final HttpEndExFW httpEndEx = endExRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                                                     .typeId(httpTypeId)
                                                     .build();

            server.onDecodeTrailers(traceId, authorization, httpEndEx);
            progress = endOfTrailersAt;
            server.decoder = decodeEmptyLines;
        }
        else if (buffer.getByte(offset) == '\r' &&
            buffer.getByte(offset + 1) == '\n')
        {
            server.onDecodeTrailers(traceId, authorization, EMPTY_OCTETS);
            progress += 2;
            server.decoder = decodeEmptyLines;
        }

        return progress;
    }

    private int decodeEmptyLines(
        HttpServer server,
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
                server.decoder = decodeHeaders;
            }
        }
        return progress;
    }

    private int decodeUpgraded(
        HttpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return server.onDecodeBody(traceId, authorization, budgetId, COMPLETE, buffer, offset, limit, EMPTY_OCTETS);
    }

    private int decodeIgnore(
        HttpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        server.initialAck += reserved;
        server.doNetworkWindow(traceId, authorization, budgetId, 0, decodeMax);
        return limit;
    }

    private int decodeDelegated(
        HttpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return offset;
    }

    private int decodeDelegating(
        HttpServer server,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return offset;
    }

    private boolean isUpgradeH2c(
        HttpServer server)
    {
        return server.upgrade &&
            server.upgradeProtocol != null &&
            decodeUpgradeSettings(server.upgradeSettings) != null &&
            (server.decoder == decodeHeadersOnly || server.decoder == decodeEmptyContent || server.decoder == decodeContent);
    }

    private boolean isUpgradeSettingsValid(
        byte[] settings)
    {
        final Http2Settings probe = new Http2Settings();
        wrapUpgradeSettings(settings).forEach(probe::apply);

        return probe.error() == Http2ErrorCode.NO_ERROR;
    }

    private Http2SettingsFW wrapUpgradeSettings(
        byte[] settings)
    {
        final int length = settings.length;
        frameBuffer.putByte(0, (byte) (length >> 16));
        frameBuffer.putByte(1, (byte) (length >> 8));
        frameBuffer.putByte(2, (byte) length);
        frameBuffer.putByte(3, Http2FrameType.SETTINGS.type());
        frameBuffer.putByte(4, Http2Flags.NONE);
        frameBuffer.putInt(5, 0);
        frameBuffer.putBytes(9, settings);

        return http2SettingsRO.wrap(frameBuffer, 0, 9 + length);
    }

    private byte[] decodeUpgradeSettings(
        String value)
    {
        byte[] settings = null;

        if (value != null && value.length() % SETTING_BASE64_LENGTH == 0 && isBase64Url(value))
        {
            final byte[] decoded = Base64.getUrlDecoder().decode(value);
            settings = isUpgradeSettingsValid(decoded) ? decoded : null;
        }

        return settings;
    }

    private static boolean isBase64Url(
        String value)
    {
        boolean valid = true;

        for (int i = 0; valid && i < value.length(); i++)
        {
            final char ch = value.charAt(i);

            valid = '0' <= ch && ch <= '9' ||
                'A' <= ch && ch <= 'Z' ||
                'a' <= ch && ch <= 'z' ||
                ch == '-' ||
                ch == '_';
        }

        return valid;
    }

    @FunctionalInterface
    private interface HttpServerDecoder
    {
        int decode(
            HttpServer server,
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            DirectBufferEx buffer,
            int offset,
            int limit);
    }


    private enum HttpExchangeState
    {
        PENDING,
        OPEN,
        CLOSED,
    }

    private final class HttpServer
    {
        private final HttpBindingConfig binding;
        private final MessageConsumer network;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final long affinity;
        private final boolean upgrade;
        private final GuardHandler guard;
        private final Function<Function<String, String>, String> credentials;

        private int replyPad;
        private boolean replyCloseOnFlush;

        private int decodeSlot;
        private int decodeSlotOffset;
        private int decodeSlotReserved;

        private int encodeSlot;
        private int encodeSlotOffset;

        private MessageConsumer delegateNetwork;
        private Http2Server delegate;

        private HttpServerDecoder decoder;
        private String upgradeProtocol;
        private String upgradeSettings;
        private String16FW decodeScheme;
        private int decodableChunkSize;
        private int contentLength;
        private int decodableContentLength;

        private HttpExchange exchange;
        private HttpAdmission admission;
        private HttpPermit permit;
        private  int state;
        private long initialSeq;
        private long initialAck;
        private long replySeq;
        private long replyAck;
        private long replyBudgetId;
        private int replyMax;
        private BudgetDebit replyDebit;

        private HttpServer(
            HttpBindingConfig binding,
            MessageConsumer network,
            long originId,
            long routedId,
            long initialId,
            long affinity,
            boolean secure,
            boolean upgrade)
        {
            this.binding = binding;
            this.network = network;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.affinity = affinity;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.decoder = decodeEmptyLines;
            this.upgrade = upgrade;
            this.decodeScheme = secure ? SCHEME_HTTPS : SCHEME_HTTP;
            this.decodeSlot = NO_SLOT;
            this.encodeSlot = NO_SLOT;
            this.delegateNetwork = this::onNetwork;
            this.guard = resolveGuard(binding);
            this.credentials = binding.credentials();
        }

        private int replyPendingAck()
        {
            return (int)(replySeq - replyAck);
        }

        private int replyWindow()
        {
            return replyMax - replyPendingAck();
        }

        private void onNetworkUpgradeable(
                int msgTypeId,
                DirectBufferEx buffer,
                int index,
                int length)
        {
            delegateNetwork.accept(msgTypeId, buffer, index, length);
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
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onNetworkFlush(flush);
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
            case SignalFW.TYPE_ID:
                final SignalFW signal = signalRO.wrap(buffer, index, index + length);
                onNetworkSignal(signal);
                break;
            }
        }

        private void onNetworkBegin(
            BeginFW begin)
        {
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge >= initialAck;

            state = StreamState.openInitial(state);
            initialSeq = sequence;
            initialAck = acknowledge;

            assert initialAck <= initialSeq;

            doNetworkWindow(traceId, authorization, 0, 0, decodeMax);
            doNetworkBegin(traceId, authorization, affinity);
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
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            assert initialAck <= initialSeq;
            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            initialSeq = sequence + data.reserved();

            assert initialAck <= initialSeq;

            if (initialSeq > initialAck + decodeMax)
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

                    buffer = slotBuffer;
                    offset = 0;
                    limit = decodeSlotOffset;
                    reserved = decodeSlotReserved;
                }

                decodeNetwork(traceId, authorization, budgetId, reserved, buffer, offset, limit);
            }
        }

        private void onNetworkFlush(
            FlushFW flush)
        {
            final long sequence = flush.sequence();
            final long acknowledge = flush.acknowledge();
            final long traceId = flush.traceId();
            final long budgetId = flush.budgetId();
            final long authorization = flush.authorization();
            final int reserved = flush.reserved();
            final OctetsFW extension = flush.extension();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            initialSeq = sequence + flush.reserved();

            assert initialAck <= initialSeq;

            if (initialSeq > initialAck + decodeMax)
            {
                cleanupNetwork(traceId, authorization);
            }
            else if (exchange != null)
            {
                exchange.doRequestFlush(traceId, budgetId, reserved, extension);
            }
        }

        private void onNetworkEnd(
            EndFW end)
        {
            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            initialSeq = sequence;
            initialAck = acknowledge;

            assert initialAck <= initialSeq;

            if (decodeSlot == NO_SLOT)
            {
                final long traceId = end.traceId();
                final long authorization = end.authorization();
                state = StreamState.closeInitial(state);

                cleanupDecodeSlotIfNecessary();

                if (exchange != null)
                {
                    exchange.onNetworkEnd(traceId, authorization);
                }
                else
                {
                    doNetworkEnd(traceId, authorization);
                }
            }

            replyCloseOnFlush = true;
        }

        private void onNetworkAbort(
            AbortFW abort)
        {
            cleanupAdmission();

            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            state = StreamState.closeInitial(state);
            initialSeq = sequence;
            initialAck = acknowledge;

            assert initialAck <= initialSeq;

            cleanupDecodeSlotIfNecessary();

            if (exchange != null)
            {
                exchange.onNetworkAbort(traceId);
                exchange.onNetworkReset(traceId);
                doNetworkAbort(traceId, authorization);
            }
            else
            {
                doNetworkEnd(traceId, authorization);
            }
        }

        private void onNetworkReset(
            ResetFW reset)
        {
            cleanupAdmission();

            final long traceId = reset.traceId();
            final long authorization = reset.authorization();
            state = StreamState.closeReply(state);

            cleanupEncodeSlotIfNecessary();

            if (exchange != null)
            {
                exchange.onNetworkReset(traceId);
            }
            else
            {
                doNetworkReset(traceId, authorization);
            }
        }

        private void onNetworkWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final long traceId = window.traceId();
            final long budgetId = window.budgetId();
            final long authorization = window.authorization();
            final int maximum = window.maximum();
            final int padding = window.padding();

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

            replyAck = acknowledge;
            replyMax = maximum;
            replyBudgetId = budgetId;
            replyPad = padding;
            state = StreamState.openReply(state);

            assert replyAck <= replySeq;

            flushNetworkIfBuffered(traceId, authorization, budgetId);

            if (decoder == decodeDelegated)
            {
                signalUpgrade(traceId);
            }

            if (exchange != null)
            {
                exchange.doResponseWindow(traceId);
            }
        }

        private void onNetworkSignal(
            SignalFW signal)
        {
            long traceId = signal.traceId();
            int signalId = signal.signalId();

            switch (signalId)
            {
            case DELEGATE_SIGNAL:
                onDelegate();
                delegate.decodeNetworkIfNecessary(traceId);

                this.delegateNetwork = delegate::onNetwork;
                break;
            case UPGRADE_SIGNAL:
                if (delegate.responseCredit == null)
                {
                    onDelegate();
                    delegate.onUpgrade(traceId);
                    delegate.decodeNetworkIfNecessary(traceId);

                    this.delegateNetwork = delegate::onNetwork;
                }
                break;
            case EXPIRING_SIGNAL:
                HttpExchange exchange = this.exchange;
                if (exchange != null)
                {
                    exchange.onResponseExpiring(traceId);
                }
                break;
            case IDLE_SIGNAL:
                HttpExchange idleExchange = this.exchange;
                if (idleExchange != null)
                {
                    idleExchange.onResponseIdle(traceId);
                }
                break;
            }
        }

        private void onDelegate()
        {
            delegate.state = state;
            delegate.initialSeq = initialSeq;
            delegate.initialAck = initialAck;
            delegate.initialMax = decodeMax;
            delegate.replySeq = replySeq;
            delegate.replyAck = replyAck;
            delegate.replyMax = replyMax;
            delegate.replyPad = replyPad;

            assert delegate.responseCredit == null;
            delegate.responseCredit = context.supplyCredit(delegate.replyId, delegate.budgetId);
            delegate.replySharedBudget = replyMax - replyPendingAck();

            delegate.decodeSlot = decodeSlot;
            delegate.decodeSlotOffset = decodeSlotOffset;
            delegate.decodeSlotReserved = decodeSlotReserved;
        }

        private void onDecodeUpgrade(
            long traceId,
            long authorization,
            Map<String, String> headers)
        {
            final int contentLength = decoder == decodeContent ? this.contentLength : 0;

            delegate = new Http2Server(this);
            delegate.upgrade(decodeUpgradeSettings(upgradeSettings), headers, contentLength, authorization);

            final int length = RESPONSE_101_H2C.capacity();
            doNetworkData(traceId, authorization, replyBudgetId, length + replyPad, RESPONSE_101_H2C, 0, length);

            decoder = decodeDelegated;

            signalUpgrade(traceId);
        }

        private void signalUpgrade(
            long traceId)
        {
            if (encodeSlot == NO_SLOT)
            {
                signaler.signalNow(originId, routedId, replyId, traceId, UPGRADE_SIGNAL, 0);
            }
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
                final int reserved = limit + replyPad;
                doNetworkData(traceId, authorization, budgetId, reserved, buffer, 0, limit);
            }
        }

        private void doNetworkBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            state = StreamState.openingReply(state);
            doBegin(network, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, affinity, EMPTY_OCTETS);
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
            final int length = Math.min(Math.max(replyWindow() - replyPad, 0), maxLength);

            if (length > 0)
            {
                final int required = length + replyPad;

                assert reserved >= required;

                doData(network, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization,
                       budgetId, required, buffer, offset, length, EMPTY_OCTETS);

                replySeq += required;

                assert replySeq <= replyAck + replyMax :
                    String.format("%d <= %d + %d", replySeq, replyAck, replyMax);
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

                if (exchange == null && replyCloseOnFlush)
                {
                    doNetworkEnd(traceId, authorization);
                }
            }
        }

        private void doNetworkEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                cleanupEncodeSlotIfNecessary();
                state = StreamState.closeReply(state);
                doEnd(network, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization,
                      EMPTY_OCTETS);
            }
        }

        private void doNetworkAbort(
            long traceId,
            long authorization)
        {
            if (!StreamState.replyClosed(state))
            {
                cleanupEncodeSlotIfNecessary();
                cleanupDecodeSlotIfNecessary();
                state = StreamState.abortingReply(state);
                state = StreamState.closeReply(state);
                doAbort(network, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization,
                        EMPTY_OCTETS);
            }
        }

        private void doNetworkReset(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                cleanupDecodeSlotIfNecessary();
                final int initialMax = exchange != null ? decodeMax : 0;
                state = StreamState.closeInitial(state);
                doReset(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId,
                        authorization);
            }
        }

        private void doNetworkWindow(
            long traceId,
            long authorization,
            long budgetId,
            int padding,
            int maximum)
        {
            doWindow(network, originId, routedId, initialId, initialSeq, initialAck, state, maximum,
                    traceId, authorization, budgetId, padding);
        }

        private void flushNetWindow(
            long traceId,
            long budgetId,
            int initialPad,
            int minInitialWin)
        {
            final int initialMax = decodeMax;
            final int decodable = decodeMax - decodeSlotOffset;
            final int newInitialWin = Math.min(decodable, minInitialWin);

            final long initialAckMax = Math.min(initialAck + newInitialWin, initialSeq);
            if (initialAckMax > initialAck || !StreamState.initialOpened(state))
            {
                initialAck = initialAckMax;
                assert initialAck <= initialSeq;

                doNetworkWindow(traceId, budgetId, 0, initialPad, initialMax);
            }
        }

        private HttpRouteConfig resolveRoute(
            long traceId,
            long authorization,
            long budgetId,
            long exchangeAuth,
            Function<String, String> headerByName,
            HttpAdmission current)
        {
            final HttpRouteConfig route = current != null
                ? binding.resolve(traceId, exchangeAuth, headerByName, current)
                : binding.resolve(exchangeAuth, headerByName);
            admission = null;

            if (current != null && current.pending())
            {
                // leave the request undecoded until the limits answer
                admission = current;
                decoder = decodeAwaitingAdmission;
                current.acquire(traceId, exchangeAuth, () -> onAdmission(traceId, authorization, budgetId));
            }

            return route;
        }

        private void onAdmission(
            long traceId,
            long authorization,
            long budgetId)
        {
            decoder = decodeHeaders;
            decodeNetworkIfBuffered(traceId, authorization, budgetId);
        }

        private void onAdmitted(
            HttpAdmission current,
            boolean accepted)
        {
            final HttpPermit admitted = current != null ? current.permit() : null;
            if (admitted != null)
            {
                if (accepted)
                {
                    permit = admitted;
                }
                else
                {
                    admitted.cancel();
                }
            }
        }

        private void releasePermit()
        {
            if (permit != null)
            {
                permit.release();
                permit = null;
            }
        }

        private void cleanupAdmission()
        {
            if (admission != null)
            {
                admission.close();
                admission = null;
            }

            releasePermit();
        }

        private void decodeNetworkIfBuffered(
            long traceId,
            long authorization,
            long budgetId)
        {
            if (decodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx decodeBuffer = bufferPool.buffer(decodeSlot);
                final int decodeLength = decodeSlotOffset;
                decodeNetwork(traceId, authorization, budgetId, decodeSlotReserved, decodeBuffer, 0, decodeLength);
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
            HttpServerDecoder previous = null;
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
            }
        }

        private void onDecodeBodyInvalid(
            long traceId,
            long authorization,
            DirectBufferEx error)
        {
            HttpExchangeState responseState = exchange.responseState;
            exchange.doRequestAbort(traceId, EMPTY_OCTETS);
            exchange.doResponseReset(traceId);

            if (responseState != HttpExchangeState.OPEN)
            {
                replyCloseOnFlush = true;
                doNetworkData(traceId, authorization, 0L, error.capacity() + replyPad, error, 0, error.capacity());
                if (encodeSlot == NO_SLOT)
                {
                    doNetworkEnd(traceId, authorization);
                }
            }
            else
            {
                doNetworkAbort(traceId, authorization);
            }
        }

        private void onDecodeHeadersError(
            long traceId,
            long authorization,
            DirectBufferEx error)
        {
            replyCloseOnFlush = true;

            doNetworkData(traceId, authorization, 0L, error.capacity() + replyPad, error, 0, error.capacity());

            assert exchange == null;
        }

        private void onDecodeBodyError(
            long traceId,
            long authorization,
            DirectBufferEx error)
        {
            cleanupNetwork(traceId, authorization);
        }

        private void onDecodeCorsPreflight(
            long traceId,
            long authorization,
            Map<String, String> headers)
        {
            final HttpAccessControlConfig access = binding.access();
            final HttpAccessControlResolver accessResolver = binding.accessResolver();

            if (!access.allowPreflight(headers))
            {
                onDecodeHeadersError(traceId, authorization, response403);
            }
            else
            {
                final String origin = headers.get(HEADER_NAME_ORIGIN);
                final String requestMethod = headers.get(HEADER_NAME_ACCESS_CONTROL_REQUEST_METHOD);
                final String requestHeaders = headers.get(HEADER_NAME_ACCESS_CONTROL_REQUEST_HEADERS);

                Array32FW.Builder<HttpHeaderFW.Builder, HttpHeaderFW> responseHeaders = headersRW
                        .wrap(extBuffer, 0, extBuffer.capacity())
                        .item(i -> i.name(HEADER_STATUS).value(STATUS_204));

                final String16FW server = config.serverHeader();
                if (server != null)
                {
                    responseHeaders.item(h -> h.name(HEADER_SERVER).value(server));
                }

                final HttpHeaderFW allowOrigin = accessResolver.allowOriginHeader(CROSS_ORIGIN, origin);
                responseHeaders.item(h -> h.set(allowOrigin));

                if (requestMethod != null)
                {
                    if (access.allowMethodsExplicit())
                    {
                        responseHeaders.item(h -> h.name(HEADER_ACCESS_CONTROL_ALLOW_METHODS).value(requestMethod));
                    }
                    else
                    {
                        responseHeaders.item(h -> h.set(HEADER_ACCESS_CONTROL_ALLOW_METHODS_WILDCARD));
                    }
                }

                if (requestHeaders != null)
                {
                    if (access.allowHeadersExplicit())
                    {
                        responseHeaders.item(h -> h.name(HEADER_ACCESS_CONTROL_ALLOW_HEADERS).value(requestHeaders));
                    }
                    else
                    {
                        responseHeaders.item(h -> h.set(HEADER_ACCESS_CONTROL_ALLOW_HEADERS_WILDCARD));
                    }
                }

                if (requestMethod != null || requestHeaders != null)
                {
                    HttpHeaderFW maxAgeHeader = accessResolver.maxAgeHeader();
                    if (maxAgeHeader != null)
                    {
                        responseHeaders.item(h -> h.set(maxAgeHeader));
                    }
                }

                doEncodeHeaders(traceId, authorization, replyBudgetId, responseHeaders.build());
            }

            assert exchange == null;
        }

        private boolean onDecodeHeaders(
            long originId,
            long routedId,
            long requestId,
            long affinity,
            long traceId,
            long authorization,
            HttpPolicyConfig policy,
            String origin,
            HttpBeginExFW beginEx,
            HttpRequestType requestType)
        {
            final HttpExchange exchange = new HttpExchange(originId, routedId, requestId, affinity,
                authorization, traceId, policy, origin, requestType);
            final HttpBeginExFW transformedBeginEx =
                transformRequestBeginEx(traceId, routedId, authorization, beginEx, requestType);
            boolean headersValid = transformedBeginEx != null;
            if (headersValid)
            {
                exchange.doRequestBegin(traceId, transformedBeginEx);
                exchange.doResponseWindow(traceId);

                final HttpHeaderFW connection = beginEx.headers().matchFirst(h -> HEADER_CONNECTION.equals(h.name()));
                exchange.responseClosing = connection != null && connectionClose.reset(connection.value().asString()).matches();

                this.exchange = exchange;
            }
            return headersValid;
        }

        private void onDecodeHeadersOnly(
            long traceId,
            long authorization,
            Flyweight extension)
        {
            if (exchange != null)
            {
                exchange.doRequestEnd(traceId, extension);
            }
        }

        private int onDecodeBody(
            long traceId,
            long authorization,
            long budgetId,
            int flags,
            DirectBufferEx buffer,
            int offset,
            int limit,
            Flyweight extension)
        {
            int result;

            if (exchange == null)
            {
                result = limit;
            }
            else
            {
                result = exchange.doRequestData(traceId, budgetId, flags, buffer, offset, limit, extension);

                if (permit != null)
                {
                    permit.transferred(result - offset);
                }
                if (result < 0)
                {
                    onDecodeBodyInvalid(traceId, authorization, ERROR_400_BAD_REQUEST);
                    result = limit;
                }
            }

            return result;
        }

        private void onDecodeTrailers(
            long traceId,
            long authorization,
            Flyweight extension)
        {
            if (exchange != null)
            {
                exchange.doRequestEnd(traceId, extension);

                if (exchange.requestState == HttpExchangeState.CLOSED &&
                    exchange.responseState == HttpExchangeState.CLOSED)
                {
                    releasePermit();
                    exchange = null;
                }
            }
        }

        private void doEncodeHeaders(
            long traceId,
            long authorization,
            long budgetId,
            Array32FW<HttpHeaderFW> headers)
        {
            final HttpHeaderFW status = headers.matchFirst(h -> HEADER_STATUS.equals(h.name()));
            final String16FW statusValue = status != null ? status.value() : STATUS_200;

            codecOffset.value = doEncodeStatus(codecBuffer, 0, statusValue);
            headers.forEach(h -> codecOffset.value = doEncodeHeader(codecBuffer, codecOffset.value, h));
            codecBuffer.putBytes(codecOffset.value, CRLF_BYTES);
            codecOffset.value += CRLF_BYTES.length;

            final int length = codecOffset.value;
            assert length <= maximumHeadersSize;

            final int reserved = length + replyPad;
            doNetworkData(traceId, authorization, budgetId, reserved, codecBuffer, 0, length);
        }

        private void doEncodeHeaders(
            HttpExchange exchange,
            long traceId,
            long authorization,
            long budgetId,
            Array32FW<HttpHeaderFW> headers)
        {
            // TODO: queue if pipelined responses arrive out of order
            assert exchange == this.exchange;

            final HttpHeaderFW transferEncoding = headers.matchFirst(h -> HEADER_TRANSFER_ENCODING.equals(h.name()));
            exchange.responseChunked = transferEncoding != null && TRANSFER_ENCODING_CHUNKED.equals(transferEncoding.value());

            final HttpHeaderFW connection = headers.matchFirst(h -> HEADER_CONNECTION.equals(h.name()));
            exchange.responseClosing |= connection != null && connectionClose.reset(connection.value().asString()).matches();

            final HttpHeaderFW upgrade = headers.matchFirst(h -> HEADER_UPGRADE.equals(h.name()));
            exchange.responseClosing |= upgrade != null;

            final HttpHeaderFW contentLength = headers.matchFirst(h -> HEADER_CONTENT_LENGTH.equals(h.name()));
            exchange.responseRemaining = contentLength != null
                    ? (int) HttpUtil.parseLength(contentLength.value().value(), Integer.MAX_VALUE)
                    : Integer.MAX_VALUE - encodeMax; // avoids responseRemaining overflow

            final HttpHeaderFW server = headers.matchFirst(h -> HEADER_SERVER.equals(h.name()));
            final String16FW serverHeader = config.serverHeader();

            final HttpHeaderFW status = headers.matchFirst(h -> HEADER_STATUS.equals(h.name()));
            final String16FW statusValue = status != null ? status.value() : STATUS_200;

            final String16FW httpStatus = httpStatusRW.set(statusValue).build();

            codecOffset.value = doEncodeStatus(codecBuffer, 0, statusValue);
            if (server == null && serverHeader != null)
            {
                codecOffset.value = doEncodeHeader(codecBuffer, codecOffset.value,
                        HEADER_SERVER.value(), serverHeader.value(), false);
            }
            final Array32FW<HttpHeaderFW> outboundHeaders = translateAltSvc(headers, ALT_SVC_ALPN_HTTP_1_1_BYTES);
            outboundHeaders.forEach(h -> codecOffset.value = doEncodeHeader(codecBuffer, codecOffset.value, h));

            if (contentLength == null &&
                !exchange.responseChunked &&
                !exchange.responseClosing &&
                !STATUS_204.equals(httpStatus) &&
                !STATUS_304.equals(httpStatus) &&
                httpStatus.value().getByte(0) != 0x31)
            {
                codecOffset.value = doEncodeHeader(codecBuffer, codecOffset.value,
                        HEADER_TRANSFER_ENCODING.value(), TRANSFER_ENCODING_CHUNKED.value(), false);
                exchange.responseChunked = true;
            }

            final String origin = exchange.origin;
            final HttpPolicyConfig policy = exchange.policy;
            final HttpAccessControlConfig access = binding.access();
            final HttpAccessControlResolver accessResolver = binding.accessResolver();

            final HttpHeaderFW allowCrossOrigin = headers.matchFirst(h ->
                HEADER_ACCESS_CONTROL_ALLOW_ORIGIN.equals(h.name()));

            if (allowCrossOrigin == null)
            {
                HttpHeaderFW allowOrigin = accessResolver.allowOriginHeader(policy, origin);

                if (allowOrigin != null)
                {
                    codecOffset.value = doEncodeHeader(codecBuffer, codecOffset.value, allowOrigin);
                }

                HttpHeaderFW allowCredentials = accessResolver.allowCredentialsHeader();
                if (allowCredentials != null)
                {
                    codecOffset.value = doEncodeHeader(codecBuffer, codecOffset.value, allowCredentials);
                }

                if (access.exposeHeadersExplicit())
                {
                    headers.forEach(h ->
                    {
                        final String8FW name = h.name();
                        if (access.exposeHeader(name.asString()))
                        {
                            String8FW expose = HEADER_ACCESS_CONTROL_EXPOSE_HEADERS;
                            codecOffset.value = doEncodeHeader(codecBuffer, codecOffset.value,
                                expose.value(), name.value(), true);
                        }
                    });
                }
                else if (access.exposeHeaders())
                {
                    if (headers.anyMatch(h -> access.exposeHeader(h.name().asString())))
                    {
                        codecOffset.value = doEncodeHeader(codecBuffer, codecOffset.value,
                                HEADER_ACCESS_CONTROL_EXPOSE_HEADERS_WILDCARD);
                    }
                }

                if (allowOrigin != null &&
                    !allowOrigin.equals(HEADER_ACCESS_CONTROL_ALLOW_ORIGIN_WILDCARD))
                {
                    codecOffset.value = doEncodeHeader(codecBuffer, codecOffset.value,
                            HEADER_VARY_ORIGIN, true);
                }
            }

            codecBuffer.putBytes(codecOffset.value, CRLF_BYTES);
            codecOffset.value += CRLF_BYTES.length;

            final int length = codecOffset.value;

            if (length > maximumHeadersSize)
            {
                exchange.doResponseWindow(traceId);
                exchange.onNetworkReset(traceId);

                replyCloseOnFlush = true;

                DirectBufferEx error = ERROR_507_INSUFFICIENT_STORAGE;
                doNetworkData(traceId, authorization, 0L, error.capacity() + replyPad, error, 0, error.capacity());
            }
            else
            {
                if (exchange.requestState == HttpExchangeState.CLOSED &&
                    exchange.responseState == HttpExchangeState.CLOSED)
                {
                    releasePermit();
                    this.exchange = null;
                }

                final int reserved = length + replyPad;
                doNetworkData(traceId, authorization, budgetId, reserved, codecBuffer, 0, length);
            }
        }

        private int doEncodeStatus(
            MutableDirectBufferEx buffer,
            int offset,
            String16FW status)
        {
            int progress = offset;

            buffer.putBytes(progress, HTTP_1_1_BYTES);
            progress += HTTP_1_1_BYTES.length;

            buffer.putByte(progress, SPACE_BYTE);
            progress++;

            final DirectBufferEx value = status.value();
            buffer.putBytes(progress, value, 0, value.capacity());
            progress += value.capacity();

            buffer.putByte(progress, SPACE_BYTE);
            progress++;

            final int code = value.parseNaturalIntAscii(0, value.capacity());
            byte[] reason = STATUS_REASONS.get(code);
            if (reason == null)
            {
                reason = REASON_UNRECOGNIZED_STATUS_BYTES;
            }
            buffer.putBytes(progress, reason);
            progress += reason.length;

            buffer.putBytes(progress, CRLF_BYTES);
            progress += CRLF_BYTES.length;

            return progress;
        }

        private int doEncodeHeader(
            MutableDirectBufferEx buffer,
            int offset,
            HttpHeaderFW header)
        {
            return doEncodeHeader(buffer, offset, header, false);
        }

        private int doEncodeHeader(
            MutableDirectBufferEx buffer,
            int offset,
            HttpHeaderFW header,
            boolean valueInitCaps)
        {
            int progress = offset;
            final DirectBufferEx name = header.name().value();
            byte nameByte0 = name.getByte(0);
            if (nameByte0 != COLON_BYTE)
            {
                final DirectBufferEx value = header.value().value();
                progress = doEncodeHeader(buffer, progress, name, value, valueInitCaps);
            }
            return progress;
        }

        private int doEncodeHeader(
            MutableDirectBufferEx buffer,
            int offset,
            DirectBufferEx name,
            DirectBufferEx value,
            boolean valueInitCaps)
        {
            int progress = offset;
            progress = doEncodeInitialCaps(buffer, name, progress);

            buffer.putBytes(progress, COLON_SPACE_BYTES);
            progress += COLON_SPACE_BYTES.length;

            if (valueInitCaps)
            {
                progress = doEncodeInitialCaps(buffer, value, progress);
            }
            else
            {
                buffer.putBytes(progress, value, 0, value.capacity());
                progress += value.capacity();
            }

            buffer.putBytes(progress, CRLF_BYTES);
            progress += CRLF_BYTES.length;

            return progress;
        }

        private int doEncodeInitialCaps(
            MutableDirectBufferEx buffer,
            DirectBufferEx name,
            int offset)
        {
            int progress = offset;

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
                uppercase = ch == HYPHEN_BYTE || ch == COMMA_BYTE || ch == SPACE_BYTE;
            }

            return progress;
        }

        private void doEncodeBody(
            HttpExchange exchange,
            long traceId,
            long authorization,
            int flags,
            long budgetId,
            int reserved,
            OctetsFW data,
            OctetsFW extension)
        {
            assert exchange == this.exchange;

            final OctetsFW payload = exchange.eventFraming ? encodeEvent(flags, data, extension, exchange.eventSpace) : data;

            if (payload != null)
            {
                doEncodePayload(exchange, traceId, authorization, budgetId,
                    Math.max(reserved, payload.sizeof() + replyPad), payload);
            }
        }

        private void doEncodeEventComment(
            HttpExchange exchange,
            long traceId,
            long authorization)
        {
            exchange.commentPending = true;

            flushEventComment(exchange, traceId, authorization);
        }

        private void flushEventComment(
            HttpExchange exchange,
            long traceId,
            long authorization)
        {
            if (exchange.commentPending)
            {
                final OctetsFW payload = encodeEventComment();
                final int size = payload.sizeof();
                final int chunking = exchange.responseChunked ? HttpUtil.hexLength(size) + 4 : 0;

                if (claimReply(traceId, size + chunking + replyPad))
                {
                    exchange.commentPending = false;

                    doEncodePayload(exchange, traceId, authorization, replyBudgetId, size + replyPad, payload);

                    exchange.lastEventAt = clock.millis();
                }
            }
        }

        private boolean claimReply(
            long traceId,
            int reserved)
        {
            boolean claimed = true;

            if (replyBudgetId != 0L)
            {
                if (replyDebit == null)
                {
                    replyDebit = context.supplyDebit(replyId, replyBudgetId, this::onReplyDebitFlush);
                    replyDebit.declare(traceId, 0, 0);
                }

                claimed = replyDebit.claim(traceId, reserved, reserved) == reserved;
            }

            return claimed;
        }

        private void onReplyDebitFlush(
            long traceId)
        {
            final HttpExchange pending = exchange;

            if (pending != null)
            {
                flushEventComment(pending, traceId, pending.sessionId);
            }
        }

        private void doEncodePayload(
            HttpExchange exchange,
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            OctetsFW payload)
        {
            DirectBufferEx buffer = payload.buffer();
            int offset = payload.offset();
            int limit = payload.limit();

            if (exchange.responseChunked /* && flags != 0 */)
            {
                int chunkLimit = 0;

                //if ((flags & 0x01) != 0)
                {
                    chunkLimit += HttpUtil.putHex(codecBuffer, chunkLimit, payload.sizeof());
                    codecBuffer.putBytes(chunkLimit, CRLF_BYTES);
                    chunkLimit += 2;
                }

                codecBuffer.putBytes(chunkLimit, payload.buffer(), payload.offset(), payload.sizeof());
                chunkLimit += payload.sizeof();

                //if ((flags & 0x02) != 0)
                {
                    codecBuffer.putBytes(chunkLimit, CRLF_BYTES);
                    chunkLimit += 2;
                }

                buffer = codecBuffer;
                offset = 0;
                limit = chunkLimit;
                reserved = Math.max(reserved, limit - offset + replyPad);
            }

            exchange.lastEventAt = clock.millis();

            if (encodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx encodeBuffer = bufferPool.buffer(encodeSlot);
                final int encodeSlotIndex = encodeSlotOffset;
                encodeBuffer.putBytes(encodeSlotIndex, buffer, offset, limit - offset);
                encodeSlotOffset += limit - offset;

                buffer = encodeBuffer;
                offset = 0;
                limit = encodeSlotOffset;
                reserved += encodeSlotIndex;
            }

            doNetworkData(traceId, authorization, budgetId, reserved, buffer, offset, limit);
        }

        private void doEncodeTrailers(
            HttpExchange exchange,
            long traceId,
            long authorization,
            long budgetId,
            Array32FW<HttpHeaderFW> trailers)
        {
            assert exchange == this.exchange;

            if (exchange.responseChunked && trailers.matchFirst(invalidResponseField) != null)
            {
                doNetworkAbort(traceId, authorization);
            }
            else if (exchange.responseChunked)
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
                    trailers.forEach(h -> codecOffset.value = doEncodeHeader(codecBuffer, codecOffset.value, h));
                    codecBuffer.putBytes(codecOffset.value, CRLF_BYTES);
                    codecOffset.value += CRLF_BYTES.length;

                    buffer = codecBuffer;
                    offset = 0;
                    limit = codecOffset.value;
                }

                final int reserved = limit + replyPad;
                doNetworkData(traceId, authorization, budgetId, reserved, buffer, offset, limit);
            }

            if (replyCloseOnFlush || exchange.responseClosing)
            {
                doNetworkEnd(traceId, authorization);
            }

            if (exchange.requestState == HttpExchangeState.CLOSED &&
                exchange.responseState == HttpExchangeState.CLOSED)
            {
                releasePermit();
                this.exchange = null;
            }
        }

        private void cleanupNetwork(
            long traceId,
            long authorization)
        {
            cleanupAdmission();

            doNetworkReset(traceId, authorization);
            doNetworkAbort(traceId, authorization);

            if (exchange != null)
            {
                exchange.onNetworkAbort(traceId);
                exchange.onNetworkReset(traceId);
                releasePermit();
                exchange = null;
            }
        }

        private void cleanupDecodeSlotIfNecessary()
        {
            if (decodeSlot != NO_SLOT)
            {
                bufferPool.release(decodeSlot);
                decodeSlot = NO_SLOT;
                decodeSlotOffset = 0;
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

        private final class HttpExchange
        {
            private final long originId;
            private long routedId;
            private final long traceId;
            private final long sessionId;
            private final HttpPolicyConfig policy;
            private final String origin;
            private final HttpRequestType requestType;
            private final HttpModel content;

            private MessageConsumer application;
            private long requestId;
            private long responseId;
            private long affinity;
            private long expiringId;

            private long requestSeq;
            private long requestAck;
            private int requestMax;
            private int requestPad;
            private int requestCaps;

            private long responseSeq;
            private long responseAck;
            private int responseMax;
            private int responsePad;

            private int state;
            private HttpExchangeState requestState;
            private HttpExchangeState responseState;
            private boolean responseChunked;
            private boolean responseClosing;
            private boolean eventFraming;
            private boolean eventSpace;
            private HttpModel eventModel = HttpModel.NONE;
            private long lastEventAt;
            private int eventPadAdvertised;
            private boolean commentPending;
            private long idleId = NO_CANCEL_ID;
            private int responseRemaining;
            private boolean redirected;

            private HttpExchange(
                long originId,
                long routedId,
                long requestId,
                long affinity,
                long sessionId,
                long traceId,
                HttpPolicyConfig policy,
                String origin,
                HttpRequestType requestType)
            {
                this.originId = originId;
                this.routedId = routedId;
                this.traceId = traceId;
                this.sessionId = sessionId;
                this.policy = policy;
                this.origin = origin;
                this.requestType = requestType;
                this.content = requestType != null
                    ? HttpModel.decoder(requestType.content, modelBuffer)
                    : HttpModel.NONE;
                this.requestId = requestId;
                this.affinity = affinity;
                this.responseId = supplyReplyId.applyAsLong(requestId);
                this.requestState = HttpExchangeState.PENDING;
                this.responseState = HttpExchangeState.PENDING;
                this.responseChunked = true;
                this.responsePad = PADDING_CHUNKED;
                this.responseRemaining = Integer.MAX_VALUE - encodeMax;

                this.expiringId = expireIfNecessary(guard, sessionId, originId, routedId, replyId, traceId, 0);
            }

            private void doRequestBegin(
                long traceId,
                Flyweight extension)
            {
                requestSeq = 0;
                requestAck = requestSeq;

                state = StreamState.openingInitial(state);
                application = newStream(this::onExchange, originId, routedId, 0L, requestId, requestSeq, requestAck, state,
                    requestMax, traceId, sessionId, affinity, extension);
            }

            private int doRequestData(
                long traceId,
                long budgetId,
                int flags,
                DirectBufferEx buffer,
                int offset,
                int limit,
                Flyweight extension)
            {
                int progress;

                final int requestNoAck = (int)(requestSeq - requestAck);
                final int window = Math.max(requestMax - requestNoAck - requestPad, 0);

                if (content == HttpModel.NONE)
                {
                    final int length = Math.min(window, limit - offset);

                    if (length > 0)
                    {
                        final int reserved = length + requestPad;

                        doData(application, originId, routedId, requestId, requestSeq, requestAck, state, requestMax,
                            traceId, sessionId, budgetId, reserved, flags, buffer, offset, length, extension);

                        requestSeq += reserved;
                        assert requestSeq <= requestAck + requestMax;
                    }

                    progress = offset + length;
                }
                else
                {
                    final int dstMax = Math.min(window, modelBuffer.capacity());
                    final int consumed = content.transform(traceId, routedId, sessionId, flags & COMPLETE,
                        buffer, offset, limit, dstMax);

                    if (consumed < 0)
                    {
                        progress = -1;
                    }
                    else
                    {
                        final int produced = content.produced();

                        if (produced > 0)
                        {
                            final int reserved = produced + requestPad;

                            doData(application, originId, routedId, requestId, requestSeq, requestAck, state, requestMax,
                                traceId, sessionId, budgetId, reserved, flags, content.buffer(), 0, produced, extension);

                            requestSeq += reserved;
                            assert requestSeq <= requestAck + requestMax;
                        }

                        progress = offset + consumed;
                    }
                }

                return progress;
            }

            private void doRequestEnd(
                long traceId,
                Flyweight extension)
            {
                if (requestState == HttpExchangeState.OPEN)
                {
                    state = StreamState.closeInitial(state);
                    doEnd(application, originId, routedId, requestId, requestSeq, requestAck, state, requestMax,
                        traceId, sessionId, extension);
                }
                requestState = HttpExchangeState.CLOSED;
            }

            private void doRequestAbort(
                long traceId,
                Flyweight extension)
            {
                state = StreamState.abortingInitial(state);
                state = StreamState.closeInitial(state);
                doAbort(application, originId, routedId, requestId, requestSeq, requestAck, state, requestMax,
                    traceId, sessionId, extension);
                requestState = HttpExchangeState.CLOSED;
            }

            private void doRequestFlush(
                long traceId,
                long budgetId,
                int reserved,
                OctetsFW extension)
            {
                doFlush(application, originId, routedId, requestId, requestSeq, requestAck, state, requestMax,
                    traceId, sessionId, budgetId, reserved, extension);
            }

            private void onNetworkEnd(
                long traceId,
                long authorization)
            {
                if (requestState != HttpExchangeState.CLOSED)
                {
                    doRequestAbort(traceId, EMPTY_OCTETS);
                }

                if (responseState == HttpExchangeState.OPEN)
                {
                    doResponseReset(traceId);
                    doNetworkAbort(traceId, authorization);
                }
            }

            private void onNetworkAbort(
                long traceId)
            {
                if (requestState != HttpExchangeState.CLOSED)
                {
                    doRequestAbort(traceId, EMPTY_OCTETS);
                }
            }

            private void onNetworkReset(
                long traceId)
            {
                if (responseState == HttpExchangeState.OPEN)
                {
                    doResponseReset(traceId);
                }
            }

            private void onExchange(
                int msgTypeId,
                DirectBufferEx buffer,
                int index,
                int length)
            {
                switch (msgTypeId)
                {
                case ResetFW.TYPE_ID:
                    final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                    onRequestReset(reset);
                    break;
                case WindowFW.TYPE_ID:
                    final WindowFW window = windowRO.wrap(buffer, index, index + length);
                    onRequestWindow(window);
                    break;
                case RedirectFW.TYPE_ID:
                    final RedirectFW redirect = redirectRO.wrap(buffer, index, index + length);
                    onRequestRedirect(redirect);
                    break;
                case BeginFW.TYPE_ID:
                    final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                    onResponseBegin(begin);
                    break;
                case DataFW.TYPE_ID:
                    final DataFW data = dataRO.wrap(buffer, index, index + length);
                    onResponseData(data);
                    break;
                case EndFW.TYPE_ID:
                    final EndFW end = endRO.wrap(buffer, index, index + length);
                    onResponseEnd(end);
                    break;
                case AbortFW.TYPE_ID:
                    final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                    onResponseAbort(abort);
                    break;
                }
            }

            private void onRequestRedirect(
                RedirectFW redirect)
            {
                final long traceId = redirect.traceId();
                final long newAffinity = redirect.affinity();
                final OctetsFW extension = redirect.extension();

                if (redirected || responseState != HttpExchangeState.PENDING)
                {
                    doResponseReset(traceId);
                    doEncodeHeaders(this, traceId, sessionId, 0L, headers500);
                    requestState = HttpExchangeState.CLOSED;
                    HttpServer.this.releasePermit();
                    HttpServer.this.exchange = null;
                    return;
                }

                redirected = true;
                final boolean wasRequestClosed = requestState == HttpExchangeState.CLOSED;

                doResponseReset(traceId);
                requestState = HttpExchangeState.CLOSED;

                clear();

                final long redirectedId = routedId;
                routedId = context.resolveRoutedId(redirectedId, newAffinity);

                requestId = context.supplyInitialId(routedId, newAffinity);
                responseId = supplyReplyId.applyAsLong(requestId);
                affinity = newAffinity;

                state = StreamState.openingInitial(state);
                application = newStream(this::onExchange, originId, routedId, redirectedId, requestId, requestSeq,
                    requestAck, state, requestMax, traceId, sessionId, affinity, extension);

                if (wasRequestClosed)
                {
                    state = StreamState.closeInitial(state);
                    doEnd(application, originId, routedId, requestId, requestSeq, requestAck, state, requestMax,
                        traceId, sessionId, EMPTY_OCTETS);
                    requestState = HttpExchangeState.CLOSED;
                }

                doResponseWindow(traceId);
            }

            private void clear()
            {
                assert requestState == HttpExchangeState.CLOSED;
                assert responseState == HttpExchangeState.CLOSED;

                requestId = 0;
                responseId = 0;
                affinity = 0L;
                requestSeq = 0;
                requestAck = 0;
                requestMax = 0;
                requestPad = 0;
                requestCaps = 0;
                responseSeq = 0;
                responseAck = 0;
                responseMax = 0;
                state = 0;
                requestState = HttpExchangeState.PENDING;
                responseState = HttpExchangeState.PENDING;
            }

            private void onRequestReset(
                ResetFW reset)
            {
                final long traceId = reset.traceId();
                final long authorization = reset.authorization();

                final HttpExchangeState requestState = this.requestState;
                final HttpExchangeState responseState = this.responseState;

                this.requestState = HttpExchangeState.CLOSED;
                state = StreamState.closeInitial(state);

                if (requestState == HttpExchangeState.OPEN)
                {
                    doNetworkReset(traceId, authorization);
                }
                else if (responseState != HttpExchangeState.CLOSED)
                {
                    doResponseReset(traceId);

                    if (responseState == HttpExchangeState.PENDING)
                    {
                        OctetsFW extension = reset.extension();
                        HttpResetExFW httpResetEx = extension.get(resetExRO::tryWrap);
                        Array32FW<HttpHeaderFW> headers = httpResetEx != null && !httpResetEx.headers().isEmpty()
                            ? httpResetEx.headers()
                            : headers404;

                        doEncodeHeaders(this, traceId, authorization, 0L, headers);
                    }
                    else
                    {
                        doNetworkAbort(traceId, authorization);
                    }
                }

                if (this.requestState == HttpExchangeState.CLOSED &&
                    this.responseState == HttpExchangeState.CLOSED)
                {
                    releasePermit();
                    exchange = null;
                    decodeNetworkIfBuffered(traceId, authorization, 0L);
                }
            }

            private void onRequestWindow(
                WindowFW window)
            {
                final long sequence = window.sequence();
                final long acknowledge = window.acknowledge();
                final long traceId = window.traceId();
                final long authorization = window.authorization();
                final long budgetId = window.budgetId();
                final int maximum = window.maximum();
                final int padding = window.padding();
                final int capabilities = window.capabilities();

                if (requestState == HttpExchangeState.PENDING)
                {
                    requestState = HttpExchangeState.OPEN;
                    state = StreamState.openInitial(state);
                }

                assert acknowledge <= sequence;
                assert sequence <= requestSeq;
                assert acknowledge >= requestAck;
                assert maximum >= requestMax;

                requestAck = acknowledge;
                requestMax = maximum;
                requestPad = padding;
                requestCaps = capabilities;

                assert requestAck <= requestSeq;

                decodeNetworkIfBuffered(traceId, authorization, budgetId);

                if (decodeSlot == NO_SLOT && requestState == HttpExchangeState.CLOSED)
                {
                    // TODO: non-empty extension?
                    state = StreamState.closeInitial(state);
                    doEnd(application, originId, routedId, requestId, requestSeq, requestAck, state, requestMax,
                        traceId, authorization, EMPTY_OCTETS);
                }

                final int requestWin = requestMax - (int)(requestSeq - requestAck);
                flushNetWindow(traceId, budgetId, requestPad, requestWin);
            }

            private void onResponseBegin(
                BeginFW begin)
            {
                final long sequence = begin.sequence();
                final long acknowledge = begin.acknowledge();
                final long traceId = begin.traceId();

                assert acknowledge <= sequence;
                assert sequence >= responseSeq;
                assert acknowledge <= responseAck;

                responseSeq = sequence;
                responseAck = acknowledge;

                assert responseAck <= responseSeq;

                final HttpBeginExFW beginEx = begin.extension().get(beginExRO::tryWrap);
                final HttpRequestType.Response response = beginEx != null ? binding.resolveResponse(requestType, beginEx) : null;
                final HttpBeginExFW responseEx =
                    response != null ? transformResponseBeginEx(traceId, routedId, sessionId, response, beginEx) : beginEx;

                final Array32FW<HttpHeaderFW> responseHeaders = responseEx != null ? responseEx.headers() : DEFAULT_HEADERS;

                if (response != null && responseEx == null || !isResponseValid(responseHeaders))
                {
                    onDecodeBodyInvalid(traceId, sessionId, ERROR_502_BAD_GATEWAY);
                }
                else
                {
                    eventFraming = canFrame(requestCaps) && isEventStream(responseHeaders);
                    eventSpace = eventFraming && isEventStreamSpace(responseHeaders);

                    final Array32FW<HttpHeaderFW> headers =
                        eventSpace ? withoutEventStreamSpace(responseHeaders) : responseHeaders;

                    eventModel = response != null ? HttpModel.decoder(response.content, modelBuffer) : HttpModel.NONE;
                    responseState = HttpExchangeState.OPEN;
                    state = StreamState.openingReply(state);
                    doEncodeHeaders(this, traceId, sessionId, 0L, headers);

                    if (eventFraming)
                    {
                        lastEventAt = clock.millis();

                        if (config.sseInitialCommentEnabled())
                        {
                            doEncodeEventComment(this, traceId, sessionId);
                        }

                        scheduleIdle(traceId);
                        doResponseWindow(traceId);
                    }
                }
            }

            private void scheduleIdle(
                long traceId)
            {
                final int idleTime = config.sseMaximumIdleTime();

                if (idleTime > 0)
                {
                    idleId = signaler.signalAt(lastEventAt + SECONDS.toMillis(idleTime),
                        originId, routedId, replyId, traceId, IDLE_SIGNAL, 0);
                }
            }

            private void onResponseIdle(
                long traceId)
            {
                idleId = NO_CANCEL_ID;

                if (responseState == HttpExchangeState.OPEN)
                {
                    if (clock.millis() - lastEventAt >= SECONDS.toMillis(config.sseMaximumIdleTime()))
                    {
                        doEncodeEventComment(this, traceId, sessionId);
                    }

                    scheduleIdle(traceId);
                }
            }

            private void onResponseData(
                DataFW data)
            {
                final long sequence = data.sequence();
                final long acknowledge = data.acknowledge();
                final long traceId = data.traceId();
                final long authorization = data.authorization();

                assert acknowledge <= sequence;
                assert sequence >= responseSeq;
                assert acknowledge <= responseAck;

                responseSeq = sequence + data.reserved();

                assert responseAck <= responseSeq;

                if (responseSeq > responseAck + replyMax)
                {
                    doResponseReset(traceId);
                    doNetworkAbort(traceId, authorization);
                }
                else
                {
                    final int flags = data.flags();
                    final long budgetId = data.budgetId();
                    final int reserved = data.reserved();
                    final OctetsFW payload = data.payload();

                    if (HttpServer.this.permit != null)
                    {
                        HttpServer.this.permit.transferred(data.length());
                    }

                    responseRemaining -= Math.max(data.length(), 0);
                    assert responseRemaining >= 0;

                    final OctetsFW validated = validateEvent(eventModel, routedId, traceId, authorization, flags, payload);

                    if (validated != null || payload == null)
                    {
                        if (!isModelBuffered(payload, validated))
                        {
                            doEncodeBody(this, traceId, authorization, flags, budgetId, reserved, validated, data.extension());
                        }
                    }
                    else
                    {
                        onDecodeBodyInvalid(traceId, authorization, ERROR_502_BAD_GATEWAY);
                    }
                }
            }

            private void onResponseEnd(
                EndFW end)
            {
                final long sequence = end.sequence();
                final long acknowledge = end.acknowledge();
                final long traceId = end.traceId();
                final long authorization = end.authorization();
                final long budgetId = end.budgetId();
                final int reserved = end.reserved();

                assert acknowledge <= sequence;
                assert sequence >= responseSeq;
                assert acknowledge <= responseAck;

                responseSeq = sequence + reserved;

                final HttpEndExFW endEx = end.extension().get(endExRO::tryWrap);
                final Array32FW<HttpHeaderFW> trailers = endEx != null ? endEx.trailers() : DEFAULT_TRAILERS;

                responseState = HttpExchangeState.CLOSED;
                state = StreamState.closeReply(state);
                doEncodeTrailers(this, traceId, authorization, budgetId, trailers);

                cleanupExpiringIfNecessary();
            }

            private void onResponseAbort(
                AbortFW abort)
            {
                final long traceId = abort.traceId();
                final long authorization = abort.authorization();

                responseState = HttpExchangeState.CLOSED;
                state = StreamState.closeReply(state);
                doNetworkAbort(traceId, authorization);

                cleanupExpiringIfNecessary();
            }

            private void onResponseExpiring(
                long traceId)
            {
                final long now = clock.millis();
                final long expiresAt = guard.expiresAt(sessionId);
                if (now > expiresAt)
                {
                    doResponseReset(traceId);
                    doNetworkAbort(traceId, 0L);
                    expiringId = NO_CANCEL_ID;
                }
                else if (canChallenge(requestCaps) && guard.challenge(sessionId, now))
                {
                    doResponseChallenge(traceId);
                    expiringId = signaler.signalAt(expiresAt, originId, routedId, replyId, traceId, EXPIRING_SIGNAL, 0);
                }
                else
                {
                    final long expiringAt = guard.expiringAt(sessionId);
                    expiringId = signaler.signalAt(expiringAt, originId, routedId, replyId, traceId, EXPIRING_SIGNAL, 0);
                }
            }

            private void doResponseReset(
                long traceId)
            {
                responseState = HttpExchangeState.CLOSED;
                state = StreamState.closeReply(state);
                doReset(application, originId, routedId, responseId, responseSeq, responseAck, state, responseMax, traceId,
                    sessionId);

                cleanupExpiringIfNecessary();
            }

            private void doResponseWindow(
                long traceId)
            {
                long responseAckMax = Math.max(responseSeq - replyPendingAck() - encodeSlotOffset, responseAck);
                int responseNoAckMin = (int)(responseSeq - responseAckMax);
                int minResponseMax =
                        Math.max(Math.min(responseRemaining - responseNoAckMin + replyPad + responsePad, replyMax), 0);
                int responsePadMax = responseChunked ? responsePad : 0;
                final int eventPad = eventFraming ? EVENT_PADDING_MAX : 0;

                if (responseAckMax > responseAck ||
                    minResponseMax > responseMax && encodeSlotOffset == 0 ||
                    responsePadMax < responsePad ||
                    eventPad != eventPadAdvertised)
                {
                    eventPadAdvertised = eventPad;

                    responseAck = responseAckMax;
                    assert responseAck <= responseSeq;

                    responseMax = minResponseMax;
                    assert responseMax >= 0;

                    responsePad = responsePadMax;
                    assert responsePad >= 0;

                    doWindow(application, originId, routedId, responseId, responseSeq, responseAck, state, responseMax,
                            traceId, sessionId, replyBudgetId, replyPad + responsePad + eventPad, CAPABILITY_FRAMING_MASK);
                }
            }

            private void doResponseChallenge(
                long traceId)
            {
                final HttpChallengeExFW httpChallengeEx = challengeExRW
                        .wrap(extBuffer, 0, extBuffer.capacity())
                        .typeId(httpTypeId)
                        .headersItem(h -> h.name(HEADER_NAME_METHOD).value(CHALLENGE_RESPONSE_METHOD))
                        .headersItem(h -> h.name(HEADER_NAME_CONTENT_TYPE).value(CHALLENGE_RESPONSE_CONTENT_TYPE))
                        .build();

                doChallenge(application, originId, routedId, responseId, responseSeq, responseAck, state, responseMax,
                        traceId, sessionId, httpChallengeEx);
            }

            private void cleanupExpiringIfNecessary()
            {
                if (expiringId != NO_CANCEL_ID)
                {
                    signaler.cancel(expiringId);
                    expiringId = NO_CANCEL_ID;
                }

                if (idleId != NO_CANCEL_ID)
                {
                    signaler.cancel(idleId);
                    idleId = NO_CANCEL_ID;
                }
            }
        }
    }

    private HttpBeginExFW transformRequestBeginEx(
        long traceId,
        long routedId,
        long authorization,
        HttpBeginExFW beginEx,
        HttpRequestType requestType)
    {
        HttpBeginExFW result = beginEx;
        if (requestType != null &&
            (!requestType.headers.isEmpty() ||
             !requestType.pathParams.isEmpty() ||
             !requestType.queryParams.isEmpty()))
        {
            final HttpBeginExFW.Builder builder = modelBeginExRW
                .wrap(modelBeginExBuffer, 0, modelBeginExBuffer.capacity())
                .compositeId(beginEx.compositeId())
                .typeId(beginEx.typeId());

            modelValid.value = true;
            beginEx.headers().forEach(header ->
            {
                if (modelValid.value)
                {
                    final String8FW name = header.name();
                    final String16FW value = header.value();
                    if (HEADER_PATH.equals(name))
                    {
                        final String path =
                            transformPath(traceId, routedId, authorization, value.asString(), requestType);
                        if (path == null)
                        {
                            modelValid.value = false;
                        }
                        else
                        {
                            builder.headersItem(item -> item.name(name).value(path));
                        }
                    }
                    else
                    {
                        final HttpModel model = requestType.headers.get(name);
                        if (model != null && model != HttpModel.NONE)
                        {
                            final int produced =
                                model.transform(traceId, routedId, authorization, value.value(), 0, value.length());
                            if (produced < 0)
                            {
                                modelValid.value = false;
                            }
                            else
                            {
                                builder.headersItem(item -> item.name(name).value(model.buffer(), 0, produced));
                            }
                        }
                        else
                        {
                            builder.headersItem(item -> item.name(name).value(value));
                        }
                    }
                }
            });

            result = modelValid.value ? builder.build() : null;
        }
        return result;
    }

    private String transformPath(
        long traceId,
        long routedId,
        long authorization,
        String path,
        HttpRequestType requestType)
    {
        boolean valid = true;
        final SortedMap<Integer, String> replacements = new TreeMap<>();
        final Map<Integer, Integer> ends = new HashMap<>();

        final Matcher pathMatcher = requestType.pathMatcher.reset(path);
        if (pathMatcher.matches())
        {
            for (Map.Entry<String, HttpModel> entry : requestType.pathParams.entrySet())
            {
                final HttpModel model = entry.getValue();
                final int start = model != null && model != HttpModel.NONE ? pathMatcher.start(entry.getKey()) : -1;
                if (start >= 0)
                {
                    final int end = pathMatcher.end(entry.getKey());
                    final String produced = transformValue(traceId, routedId, authorization, model, path, start, end);
                    valid = produced != null;
                    if (!valid)
                    {
                        break;
                    }
                    replacements.put(start, produced);
                    ends.put(start, end);
                }
            }
        }

        if (valid)
        {
            final Matcher queryMatcher = requestType.queryMatcher.reset(path);
            while (valid && queryMatcher.find())
            {
                final HttpModel model = requestType.queryParams.get(queryMatcher.group(1));
                if (model != null && model != HttpModel.NONE)
                {
                    final int start = queryMatcher.start(2);
                    final int end = queryMatcher.end(2);
                    final String produced = transformValue(traceId, routedId, authorization, model, path, start, end);
                    valid = produced != null;
                    if (valid)
                    {
                        replacements.put(start, produced);
                        ends.put(start, end);
                    }
                }
            }
        }

        String result = null;
        if (valid)
        {
            final StringBuilder builder = new StringBuilder();
            int last = 0;
            for (Map.Entry<Integer, String> entry : replacements.entrySet())
            {
                final int start = entry.getKey();
                builder.append(path, last, start).append(entry.getValue());
                last = ends.get(start);
            }
            builder.append(path, last, path.length());
            result = builder.toString();
        }
        return result;
    }

    private String transformValue(
        long traceId,
        long routedId,
        long authorization,
        HttpModel model,
        String value,
        int start,
        int end)
    {
        final int length = modelValueBuffer.putStringWithoutLengthUtf8(0, value.substring(start, end));
        final int produced = model.transform(traceId, routedId, authorization, modelValueBuffer, 0, length);
        return produced < 0 ? null : model.buffer().getStringWithoutLengthUtf8(0, produced);
    }

    private int decodeHttp2Preface(
        Http2Server server,
        long traceId,
        long authorization,
        long budgetId,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final Http2PrefaceFW http2Preface = http2PrefaceRO.tryWrap(buffer, offset, limit);

        int progress = offset;
        if (http2Preface != null)
        {
            if (http2Preface.error())
            {
                server.onDecodeError(traceId, authorization, Http2ErrorCode.PROTOCOL_ERROR);
                server.decoder = decodeHttp2IgnoreAll;
            }
            else
            {
                server.onDecodePreface(traceId, authorization, http2Preface);
                progress = http2Preface.limit();
                server.decoder = decodeHttp2FrameType;
            }
        }

        return progress;
    }

    private int decodeHttp2UpgradePreface(
        Http2Server server,
        long traceId,
        long authorization,
        long budgetId,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final Http2PrefaceFW http2Preface = http2PrefaceRO.tryWrap(buffer, offset, limit);

        int progress = offset;
        if (http2Preface != null)
        {
            if (http2Preface.error())
            {
                server.onDecodeError(traceId, authorization, Http2ErrorCode.PROTOCOL_ERROR);
                server.decoder = decodeHttp2IgnoreAll;
            }
            else
            {
                progress = http2Preface.limit();
                server.decoder = decodeHttp2FrameType;
            }
        }

        return progress;
    }

    private int decodeHttp2UpgradeContent(
        Http2Server server,
        long traceId,
        long authorization,
        long budgetId,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final int progress = decodeHttp2DataPayload(server, traceId, authorization, budgetId, buffer, offset, limit);

        if (server.decodableDataBytes == 0)
        {
            server.decoder = decodeHttp2UpgradePreface;
        }

        return progress;
    }

    private int decodeHttp2FrameType(
        Http2Server server,
        long traceId,
        long authorization,
        long budgetId,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final Http2FrameInfoFW http2FrameInfo = http2FrameInfoRO.tryWrap(buffer, offset, limit);

        if (http2FrameInfo != null)
        {
            final int length = http2FrameInfo.length();
            final Http2FrameType type = http2FrameInfo.type();
            final Http2ServerDecoder decoder = decodersByFrameType.getOrDefault(type, decodeHttp2IgnoreOne);
            server.decodedStreamId = http2FrameInfo.streamId();
            server.decodedFlags = http2FrameInfo.flags();

            Http2ErrorCode error = Http2ErrorCode.NO_ERROR;

            if (length > server.localSettings.maxFrameSize)
            {
                error = Http2ErrorCode.FRAME_SIZE_ERROR;
            }
            else if (decoder == null || server.continuationStreamId != 0 && decoder != decodeHttp2Continuation)
            {
                error = Http2ErrorCode.PROTOCOL_ERROR;
            }

            if (error != Http2ErrorCode.NO_ERROR)
            {
                server.onDecodeError(traceId, authorization, error);
                server.decoder = decodeHttp2IgnoreAll;
            }
            else if (limit - http2FrameInfo.limit() >= length)
            {
                server.decoder = decoder;
            }
        }

        return offset;
    }

    private int decodeHttp2Settings(
        Http2Server server,
        long traceId,
        long authorization,
        long budgetId,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;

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
            server.onDecodeError(traceId, authorization, error);
            server.decoder = decodeHttp2IgnoreAll;
        }
        else
        {
            server.onDecodeSettings(traceId, authorization, http2Settings);
            server.decoder = decodeHttp2FrameType;
            progress = http2Settings.limit();
        }

        return progress;
    }

    private int decodeHttp2Ping(
        Http2Server server,
        long traceId,
        long authorization,
        long budgetId,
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
            server.onDecodeError(traceId, authorization, error);
            server.decoder = decodeHttp2IgnoreAll;
        }
        else
        {
            final Http2PingFW http2Ping = http2PingRO.wrap(buffer, offset, limit);
            server.onDecodePing(traceId, authorization, http2Ping);
            server.decoder = decodeHttp2FrameType;
            progress = http2Ping.limit();
        }

        return progress;
    }

    private int decodeGoaway(
        Http2Server server,
        long traceId,
        long authorization,
        long budgetId,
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
            server.onDecodeError(traceId, authorization, error);
            server.decoder = decodeHttp2IgnoreAll;
        }
        else
        {
            server.onDecodeGoaway(traceId, authorization, http2Goaway);
            server.decoder = decodeHttp2IgnoreAll;
            progress = http2Goaway.limit();
        }

        return progress;
    }

    private int decodeHttp2WindowUpdate(
        Http2Server server,
        long traceId,
        long authorization,
        long budgetId,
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
                if ((long) server.remoteSharedBudget + size > MAX_REMOTE_BUDGET)
                {
                    error = Http2ErrorCode.FLOW_CONTROL_ERROR;
                }
            }
            else
            {
                if (streamId > server.maxClientStreamId || size < 1)
                {
                    error = Http2ErrorCode.PROTOCOL_ERROR;
                }
            }

            if (error == Http2ErrorCode.NO_ERROR)
            {
                server.onDecodeWindowUpdate(traceId, authorization, http2WindowUpdate);
                server.decoder = decodeHttp2FrameType;
                progress = http2WindowUpdate.limit();
            }
        }

        if (error != Http2ErrorCode.NO_ERROR)
        {
            server.onDecodeError(traceId, authorization, error);
            server.decoder = decodeHttp2IgnoreAll;
        }

        return progress;
    }

    private int decodeHttp2Headers(
        Http2Server server,
        long traceId,
        long authorization,
        long budgetId,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;

        final Http2HeadersFW http2Headers = http2HeadersRO.wrap(buffer, offset, limit);
        final int streamId = http2Headers.streamId();

        Http2ErrorCode error = Http2ErrorCode.NO_ERROR;

        if ((streamId & 0x01) != 0x01)
        {
            error = Http2ErrorCode.PROTOCOL_ERROR;
        }

        if (error != Http2ErrorCode.NO_ERROR)
        {
            server.onDecodeError(traceId, authorization, error);
            server.decoder = decodeHttp2IgnoreAll;
        }
        else
        {
            if (server.applicationHeadersProcessed.size() < config.maxConcurrentApplicationHeaders())
            {
                if (server.streams.containsKey(streamId))
                {
                    server.onDecodeTrailers(traceId, authorization, http2Headers);
                }
                else
                {
                    server.onDecodeHeaders(traceId, authorization, http2Headers);
                }
                server.decoder = decodeHttp2FrameType;
                progress = http2Headers.limit();
            }
        }

        return progress;
    }

    private int decodeHttp2Continuation(
        Http2Server server,
        long traceId,
        long authorization,
        long budgetId,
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
            streamId != server.continuationStreamId)
        {
            error = Http2ErrorCode.PROTOCOL_ERROR;
        }

        if (server.headersSlotOffset + length > headersPool.slotCapacity())
        {
            // TODO: decoded header list size check, recoverable error instead
            error = Http2ErrorCode.PROTOCOL_ERROR;
        }

        if (error != Http2ErrorCode.NO_ERROR)
        {
            server.onDecodeError(traceId, authorization, error);
            server.decoder = decodeHttp2IgnoreAll;
        }
        else
        {
            server.onDecodeContinuation(traceId, authorization, http2Continuation);
            server.decoder = decodeHttp2FrameType;
            progress = http2Continuation.limit();
        }

        return progress;
    }

    private int decodeHttp2Data(
        Http2Server server,
        long traceId,
        long authorization,
        long budgetId,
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
            final int streamId = http2Data.streamId();

            if ((streamId & 0x01) != 0x01 || http2Data.dataLength() < 0)
            {
                error = Http2ErrorCode.PROTOCOL_ERROR;
            }

            if (error != Http2ErrorCode.NO_ERROR)
            {
                server.onDecodeError(traceId, authorization, error);
                server.decoder = decodeHttp2IgnoreAll;
            }
            else
            {
                server.localSharedBudget -= http2Data.length();
                if (server.localSharedBudget < connectionWindowLowMark)
                {
                    server.doEncodeConnectionWindow(traceId, authorization);
                }

                server.onDecodeDataPadding(traceId, authorization, http2Data);

                server.decodableDataBytes = http2Data.dataLength();
                server.decodablePaddingBytes = http2Data.paddingLength();
                progress = http2Data.dataOffset();

                server.decoder = decodeHttp2DataPayload;
            }
        }

        return progress;
    }

    private int decodeHttp2DataPayload(
        Http2Server server,
        long traceId,
        long authorization,
        long budgetId,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;

        final int available = limit - progress;
        final int decodableMax = Math.min(server.decodableDataBytes, bufferPool.slotCapacity());
        final int length = Math.min(available, decodableMax);

        if (available >= decodableMax)
        {
            payloadRO.wrap(buffer, progress, length);
            final int deferred = server.decodableDataBytes - length;

            final int decodedPayload = server.onDecodeData(
                traceId,
                authorization,
                server.decodedStreamId,
                server.decodedFlags,
                deferred,
                payloadRO);
            server.decodableDataBytes -= decodedPayload;
            progress += decodedPayload;
        }

        if (server.decodableDataBytes == 0)
        {
            server.decoder = server.decodablePaddingBytes > 0 ? decodeHttp2DataPadding : decodeHttp2FrameType;
        }

        return progress;
    }

    private int decodeHttp2DataPadding(
        Http2Server server,
        long traceId,
        long authorization,
        long budgetId,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final int skipped = Math.min(limit - offset, server.decodablePaddingBytes);

        server.decodablePaddingBytes -= skipped;

        if (server.decodablePaddingBytes == 0)
        {
            server.decoder = decodeHttp2FrameType;
        }

        return offset + skipped;
    }

    private int decodePriority(
        Http2Server server,
        long traceId,
        long authorization,
        long budgetId,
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
            server.onDecodeError(traceId, authorization, error);
            server.decoder = decodeHttp2IgnoreAll;
        }
        else
        {
            final Http2PriorityFW http2Priority = http2PriorityRO.wrap(buffer, offset, limit);
            server.onDecodePriority(traceId, authorization, http2Priority);
            server.decoder = decodeHttp2FrameType;
            progress = http2Priority.limit();
        }

        return progress;
    }

    private int decodeHttp2RstStream(
        Http2Server server,
        long traceId,
        long authorization,
        long budgetId,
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
            server.onDecodeError(traceId, authorization, error);
            server.decoder = decodeHttp2IgnoreAll;
        }
        else
        {
            if (server.applicationHeadersProcessed.size() < config.maxConcurrentApplicationHeaders())
            {
                final Http2RstStreamFW http2RstStream = http2RstStreamRO.wrap(buffer, offset, limit);
                server.onDecodeRstStream(traceId, authorization, http2RstStream);
                server.decoder = decodeHttp2FrameType;
                progress = http2RstStream.limit();
            }
        }

        return progress;
    }

    private int decodeHttp2IgnoreOne(
        Http2Server server,
        long traceId,
        long authorization,
        long budgetId,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final Http2FrameInfoFW http2FrameInfo = http2FrameInfoRO.wrap(buffer, offset, limit);
        final int progress = http2FrameInfo.limit() + http2FrameInfo.length();

        server.decoder = decodeHttp2FrameType;
        return progress;
    }

    private int decodeHttp2IgnoreAll(
        Http2Server server,
        long traceId,
        long authorization,
        long budgetId,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        return limit;
    }

    private static int http2FramePadding(
        final int dataLength,
        final int maxFrameSize)
    {
        final int frameCount = dataLength / maxFrameSize + (dataLength % maxFrameSize != 0 ? 1 : 0);

        return frameCount * Http2FrameInfoFW.SIZE_OF_FRAME; // assumes H2 DATA not PADDED
    }

    @FunctionalInterface
    private interface Http2ServerDecoder
    {
        int decode(
            Http2Server server,
            long traceId,
            long authorization,
            long budgetId,
            DirectBufferEx buffer,
            int offset,
            int limit);
    }

    private final class Http2Server
    {
        private HttpAdmission admission;
        private final Http2Settings localSettings;
        private final Http2Settings remoteSettings;
        private final HpackContext decodeContext;
        private final HpackContext encodeContext;

        private final Int2ObjectHashMap<Http2Exchange> streams;
        private final LongHashSet applicationHeadersProcessed;
        private final int[] streamsActive = new int[2];

        private final MutableBoolean expectDynamicTableSizeUpdate = new MutableBoolean(true);

        private final HttpBindingConfig binding;
        private final MessageConsumer network;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final long affinity;
        private final long budgetId;
        private final GuardHandler guard;
        private final Function<Function<String, String>, String> credentials;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private long authorization;

        private int replyBudgetReserved;
        private int replySharedBudget;

        private int remoteSharedBudget = INITIAL_CONNECTION_WINDOW;
        private int localSharedBudget = INITIAL_CONNECTION_WINDOW;
        private int responseSharedBudget;
        private BudgetCredit responseCredit;
        private BudgetDebit replyDebit;

        private int decodeSlot = NO_SLOT;
        private int decodeSlotOffset;
        private int decodeSlotReserved;

        private int encodeSlot = NO_SLOT;
        private int encodeSlotOffset;
        private int encodeSlotReserved;
        private int encodeSlotMarkOffset;
        private int encodeHeadersSlotMarkOffset;
        private int encodeReservedSlotMarkOffset;

        private MutableDirectBufferEx encodeHeadersBuffer;
        private int encodeHeadersSlotOffset;
        private long encodeHeadersSlotTraceId;

        private MutableDirectBufferEx encodeReservedBuffer;
        private int encodeReservedSlotOffset;
        private long encodeReservedSlotTraceId;

        private int headersSlot = NO_SLOT;
        private int headersSlotOffset;

        private Http2ServerDecoder decoder;

        private int state;
        private int maxClientStreamId;
        private int maxServerStreamId;
        private int continuationStreamId;
        private Http2ErrorCode decodeError;
        private LongLongConsumer cleanupHandler;

        private int decodedStreamId;
        private byte decodedFlags;
        private int decodableDataBytes;
        private int decodablePaddingBytes;

        private byte[] upgradeSettings;
        private Map<String, String> upgradeHeaders;
        private int upgradeContentLength;

        private Http2Server(
            HttpBindingConfig binding,
            MessageConsumer network,
            long originId,
            long routedId,
            long initialId,
            long affinity)
        {
            this.binding = binding;
            this.network = network;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.affinity = affinity;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.budgetId = supplyBudgetId.getAsLong();
            this.localSettings = new Http2Settings();
            this.remoteSettings = new Http2Settings();
            this.streams = new Int2ObjectHashMap<>();
            this.applicationHeadersProcessed = new LongHashSet();
            this.decoder = decodeHttp2Preface;
            this.decodeContext = new HpackContext(localSettings.headerTableSize, false);
            this.encodeContext = new HpackContext(remoteSettings.headerTableSize, true);
            this.encodeHeadersBuffer = new ExpandableArrayBufferEx();
            this.encodeReservedBuffer = new ExpandableArrayBufferEx();
            this.guard = resolveGuard(binding);
            this.credentials = binding.credentials();
        }

        private Http2Server(
            HttpServer server)
        {
            this(server.binding, server.network, server.originId, server.routedId, server.initialId, server.affinity);
        }

        private int replyPendingAck()
        {
            return (int)(replySeq - replyAck);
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
            case SignalFW.TYPE_ID:
                final SignalFW signal = signalRO.wrap(buffer, index, index + length);
                onNetworkSignal(signal);
                break;
            }
        }

        private void onNetworkBegin(
            BeginFW begin)
        {
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();
            final long traceId = begin.traceId();
            final long authorization = begin.authorization();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge >= initialAck;

            state = StreamState.openInitial(state);
            initialSeq = sequence;
            initialAck = acknowledge;

            assert initialAck <= initialSeq;

            doNetworkWindow(traceId, authorization, 0L, 0, decodeMax);
            doNetworkBegin(traceId, authorization);
        }

        private void onNetworkData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long budgetId = data.budgetId();
            authorization = data.authorization();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            initialSeq = sequence + data.reserved();

            assert initialAck <= initialSeq;

            if (initialSeq > initialAck + decodeMax)
            {
                cleanupNetwork(traceId, authorization);
            }
            else
            {
                final OctetsFW payload = data.payload();
                DirectBufferEx buffer = payload.buffer();
                int offset = payload.offset();
                int limit = payload.limit();
                int reserved = data.reserved();

                if (decodeSlot != NO_SLOT)
                {
                    final MutableDirectBufferEx slotBuffer = bufferPool.buffer(decodeSlot);
                    assert decodeSlotOffset + limit - offset <= decodeMax;
                    slotBuffer.putBytes(decodeSlotOffset, buffer, offset, limit - offset);
                    decodeSlotOffset += limit - offset;
                    decodeSlotReserved += reserved;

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
            if (admission != null)
            {
                admission.close();
                admission = null;
            }

            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            initialSeq = sequence;
            initialAck = acknowledge;

            assert initialAck <= initialSeq;

            if (decodeSlot == NO_SLOT)
            {
                final long traceId = end.traceId();
                final long authorization = end.authorization();
                state = StreamState.closeInitial(state);

                cleanupDecodeSlotIfNecessary();

                if (!StreamState.replyClosing(state))
                {
                    state = StreamState.closingReply(state);
                    cleanup(traceId, authorization, this::doNetworkEnd);
                }
            }

            decoder = decodeHttp2IgnoreAll;
        }

        private void onNetworkSignal(
            long traceId,
            long authorization,
            int signalId)
        {
            assert signalId == CLEANUP_SIGNAL;
            cleanupStreams(traceId, authorization);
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
            for (Iterator<Http2Exchange> iterator = streams.values().iterator();
                 iterator.hasNext() && remaining > 0; remaining--)
            {
                final Http2Exchange stream = iterator.next();
                stream.cleanup(traceId);
            }

            if (!streams.isEmpty())
            {
                final long timeMillis = clock.instant().plusMillis(config.streamsCleanupDelay()).toEpochMilli();
                signaler.signalAt(timeMillis, CLEANUP_SIGNAL, s -> onNetworkSignal(traceId, authorization, s));
            }
            else
            {
                cleanupHandler.accept(traceId, authorization);
            }
        }

        private void onNetworkAbort(
            AbortFW abort)
        {
            if (admission != null)
            {
                admission.close();
                admission = null;
            }

            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();
            final long traceId = abort.traceId();
            final long authorization = abort.authorization();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge <= initialAck;

            state = StreamState.closeInitial(state);
            initialSeq = sequence;
            initialAck = acknowledge;

            assert initialAck <= initialSeq;

            cleanupDecodeSlotIfNecessary();

            if (!StreamState.replyClosing(state))
            {
                state = StreamState.closingReply(state);
                cleanup(traceId, authorization, this::doNetworkAbort);
            }
        }

        private void onNetworkReset(
            ResetFW reset)
        {
            if (admission != null)
            {
                admission.close();
                admission = null;
            }

            final long traceId = reset.traceId();
            final long authorization = reset.authorization();
            state = StreamState.closeReply(state);

            responseCredit = null;
            replyDebit = null;
            cleanupEncodeSlotIfNecessary();

            if (!StreamState.initialClosing(state))
            {
                state = StreamState.closingInitial(state);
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
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

            if (HttpConfiguration.DEBUG_HTTP2_BUDGETS)
            {
                System.out.format("[%d] [onNetworkWindow] [0x%016x] [0x%016x] replyBudget %d + %d => %d\n",
                        System.nanoTime(), encodeReservedSlotTraceId, budgetId,
                    replyMax, maximum, replyMax + maximum);
            }

            int credit = (int) (acknowledge - replyAck) + (maximum - replyMax);
            assert credit >= 0;

            replyAck = acknowledge;
            state = StreamState.openReply(state);
            replyMax = maximum;
            replyPad = padding;

            assert replyAck <= replySeq;

            if (replyBudgetReserved > 0)
            {
                final int reservedCredit = Math.min(credit, replyBudgetReserved);
                replyBudgetReserved -= reservedCredit;
                credit -= reservedCredit;
            }

            if (credit > 0)
            {
                replySharedBudget += credit;
                assert replySharedBudget <= replyMax;
                credit -= credit;
            }

            assert credit == 0;

            encodeNetwork(traceId, authorization, budgetId);

            flushResponseSharedBudget(traceId);
        }

        private boolean claimReply(
            long traceId,
            int reserved)
        {
            boolean claimed = true;

            if (budgetId != 0L)
            {
                if (replyDebit == null)
                {
                    replyDebit = context.supplyDebit(replyId, budgetId, this::onReplyDebitFlush);
                    replyDebit.declare(traceId, 0, 0);
                }

                claimed = replyDebit.claim(traceId, reserved, reserved) == reserved;
            }

            return claimed;
        }

        private void onReplyDebitFlush(
            long traceId)
        {
            streams.values().forEach(exchange -> exchange.flushEventComment(traceId, authorization));
        }

        private void onNetworkSignal(
            SignalFW signal)
        {
            final long traceId = signal.traceId();
            final int signalId = signal.signalId();
            final int contextId = signal.contextId();

            switch (signalId)
            {
            case EXPIRING_SIGNAL:
                Http2Exchange exchange = streams.get(contextId);
                if (exchange != null)
                {
                    exchange.onResponseExpiring(traceId);
                }
                break;
            case IDLE_SIGNAL:
                Http2Exchange idleExchange = streams.get(contextId);
                if (idleExchange != null)
                {
                    idleExchange.onResponseIdle(traceId);
                }
                break;
            }
        }

        private void doNetworkBegin(
            long traceId,
            long authorization)
        {
            state = StreamState.openingReply(state);
            doBegin(network, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                traceId, authorization, affinity, EMPTY_OCTETS);

            assert responseCredit == null;
            responseCredit = context.supplyCredit(replyId, budgetId);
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

        private void doNetworkEnd(
            long traceId,
            long authorization)
        {
            responseCredit = null;
            replyDebit = null;
            cleanupEncodeSlotIfNecessary();
            state = StreamState.closeReply(state);
            doEnd(network, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization,
                EMPTY_OCTETS);
        }

        private void doNetworkAbort(
            long traceId,
            long authorization)
        {
            responseCredit = null;
            replyDebit = null;
            cleanupEncodeSlotIfNecessary();
            state = StreamState.abortingReply(state);
            state = StreamState.closeReply(state);
            doAbort(network, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization,
                EMPTY_OCTETS);
        }

        private void doNetworkReset(
            long traceId,
            long authorization)
        {
            cleanupDecodeSlotIfNecessary();
            cleanupHeadersSlotIfNecessary();
            state = StreamState.closeInitial(state);
            doReset(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, authorization);
        }

        private void doNetworkWindow(
            long traceId,
            long authorization,
            long budgetId,
            int minInitialNoAck,
            int minInitialMax)
        {
            final long newInitialAck = Math.max(initialSeq - minInitialNoAck, initialAck);

            if (newInitialAck > initialAck || minInitialMax > initialMax || !StreamState.initialOpened(state))
            {
                initialAck = newInitialAck;
                assert initialAck <= initialSeq;

                initialMax = minInitialMax;

                state = StreamState.openInitial(state);

                doWindow(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, budgetId, 0);
            }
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

        private void encodeNetworkData(
            long traceId,
            long authorization,
            long budgetId)
        {
            if (encodeSlotOffset != 0 &&
                (encodeSlotMarkOffset != 0 || encodeHeadersSlotOffset == 0 && encodeReservedSlotMarkOffset == 0))
            {
                final int replyWin = replyMax - replyPendingAck();
                final int encodeLengthMax = encodeSlotMarkOffset != 0 ? encodeSlotMarkOffset : encodeSlotOffset;
                final int encodeLength = Math.max(Math.min(replyWin - replyPad, encodeLengthMax), 0);

                if (encodeLength > 0)
                {
                    final int encodeReserved = encodeLength + replyPad;
                    final int encodeReservedMin = (int) (((long) encodeSlotReserved * encodeLength) / encodeSlotOffset);

                    if (HttpConfiguration.DEBUG_HTTP2_BUDGETS)
                    {
                        System.out.format("[%d] [encodeNetworkData] [0x%016x] [0x%016x] replyBudget %d - %d => %d\n",
                            System.nanoTime(), traceId, budgetId,
                            replyMax, encodeReserved, replyMax - encodeReserved);

                        System.out.format("[%d] [encodeNetworkData] [0x%016x]  [0x%016x] replySharedBudget %d - %d => %d\n",
                            System.nanoTime(), traceId, budgetId,
                            replySharedBudget, encodeReservedMin, replySharedBudget - encodeReservedMin);
                    }

                    replySharedBudget -= encodeReserved;
                    encodeSlotReserved -= encodeReservedMin;

                    assert encodeSlot != NO_SLOT;
                    final MutableDirectBufferEx encodeBuffer = bufferPool.buffer(encodeSlot);

                    doData(network, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization,
                        budgetId, encodeReserved, encodeBuffer, 0, encodeLength, EMPTY_OCTETS);

                    replySeq += encodeReserved;

                    assert replySeq <= replyAck + replyMax :
                        String.format("%d <= %d + %d", replySeq, replyAck, replyMax);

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

                        if (streams.isEmpty() && decoder == decodeHttp2IgnoreAll)
                        {
                            doNetworkEnd(traceId, authorization);
                        }
                    }
                }
            }
        }

        private void encodeNetworkHeaders(
            long authorization,
            long budgetId)
        {
            if (encodeHeadersSlotOffset != 0 &&
                encodeSlotMarkOffset == 0 &&
                encodeReservedSlotMarkOffset == 0)
            {
                final int replyWin = replyMax - replyPendingAck();
                final int maxEncodeLength =
                    encodeHeadersSlotMarkOffset != 0 ? encodeHeadersSlotMarkOffset : encodeHeadersSlotOffset;
                final int encodeLength = Math.max(Math.min(replyWin - replyPad, maxEncodeLength), 0);

                if (encodeLength > 0)
                {
                    final int encodeReserved = encodeLength + replyPad;

                    if (HttpConfiguration.DEBUG_HTTP2_BUDGETS)
                    {
                        System.out.format("[%d] [encodeNetworkHeaders] [0x%016x] [0x%016x] replyBudget %d - %d => %d\n",
                                System.nanoTime(), encodeHeadersSlotTraceId, budgetId,
                            replyMax, encodeReserved, replyMax - encodeReserved);
                    }

                    doData(network, originId, routedId, replyId, replySeq, replyAck, state, replyMax, encodeHeadersSlotTraceId,
                        authorization, budgetId, encodeReserved, encodeHeadersBuffer, 0, encodeLength, EMPTY_OCTETS);

                    replySeq += encodeReserved;

                    assert replySeq <= replyAck + replyMax :
                        String.format("%d <= %d + %d", replySeq, replyAck, replyMax);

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

                    replyBudgetReserved += encodeReserved;
                }
            }
        }

        private void encodeNetworkReserved(
            long authorization,
            long budgetId)
        {
            if (encodeReservedSlotOffset != 0 &&
                (encodeReservedSlotMarkOffset != 0 || encodeHeadersSlotOffset == 0 && encodeSlotOffset == 0))
            {
                final int replyWin = replyMax - replyPendingAck();
                final int maxEncodeLength =
                    encodeReservedSlotMarkOffset != 0 ? encodeReservedSlotMarkOffset : encodeReservedSlotOffset;
                final int encodeLengthMax = Math.max(Math.min(replyWin - replyPad, maxEncodeLength), 0);
                final int encodeLength = encodeLengthMax < maxEncodeLength
                    ? encodeReservedFramesLimit(encodeLengthMax)
                    : encodeLengthMax;

                if (encodeLength > 0)
                {
                    final int encodeReserved = encodeLength + replyPad;

                    if (HttpConfiguration.DEBUG_HTTP2_BUDGETS)
                    {
                        System.out.format("[%d] [encodeNetworkReserved] [0x%016x] [0x%016x] replyBudget %d - %d => %d\n",
                                System.nanoTime(), encodeReservedSlotTraceId, budgetId,
                            replyMax, encodeReserved, replyMax - encodeReserved);
                    }

                    doData(network, originId, routedId, replyId, replySeq, replyAck, state, replyMax, encodeReservedSlotTraceId,
                        authorization, budgetId, encodeReserved, encodeReservedBuffer, 0, encodeLength, EMPTY_OCTETS);

                    replySeq += encodeReserved;

                    assert replySeq <= replyAck + replyMax :
                        String.format("%d <= %d + %d", replySeq, replyAck, replyMax);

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

                    replyBudgetReserved += encodeReserved;
                }
            }
        }

        private int encodeReservedFramesLimit(
            int maxLimit)
        {
            int progress = 0;

            Http2FrameInfoFW frameInfo = encodeFrameInfoRO.tryWrap(encodeReservedBuffer, progress, maxLimit);
            while (frameInfo != null && frameInfo.limit() + frameInfo.length() <= maxLimit)
            {
                progress = frameInfo.limit() + frameInfo.length();
                frameInfo = encodeFrameInfoRO.tryWrap(encodeReservedBuffer, progress, maxLimit);
            }

            return progress;
        }

        private void decodeNetworkIfNecessary(
            long traceId)
        {
            if (decodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx decodeBuffer = bufferPool.buffer(decodeSlot);
                final int offset = 0;
                final int limit = decodeSlotOffset;
                final int reserved = decodeSlotReserved;

                decodeNetwork(traceId, authorization, 0L, reserved, decodeBuffer, offset, limit);
            }
        }

        private int decodeNetwork(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            Http2ServerDecoder previous = null;
            int progress = offset;
            while (progress <= limit && previous != decoder && admission == null)
            {
                previous = decoder;
                progress = decoder.decode(this, traceId, authorization, budgetId, buffer, progress, limit);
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
            }

            if (!StreamState.initialClosed(state))
            {
                doNetworkWindow(traceId, authorization, budgetId, decodeSlotReserved, initialMax);
            }

            return progress;
        }

        private void onDecodeError(
            long traceId,
            long authorization,
            Http2ErrorCode error)
        {
            this.decodeError = error;
            cleanup(traceId, authorization, this::doEncodeGoaway);
        }

        private void upgrade(
            byte[] settings,
            Map<String, String> headers,
            int contentLength,
            long authorization)
        {
            this.upgradeSettings = settings;
            this.upgradeHeaders = headers;
            this.upgradeContentLength = contentLength;
            this.authorization = authorization;
            this.decodedStreamId = UPGRADE_STREAM_ID;
            this.decodedFlags = Http2Flags.END_STREAM;
            this.decodableDataBytes = contentLength;
            this.decoder = contentLength > 0 ? decodeHttp2UpgradeContent : decodeHttp2UpgradePreface;
        }

        private void onUpgrade(
            long traceId)
        {
            final Http2ErrorCode error = onDecodeRemoteSettings(wrapUpgradeSettings(upgradeSettings));
            assert error == Http2ErrorCode.NO_ERROR;

            doEncodeSettings(traceId, authorization);
            doEncodeConnectionWindow(traceId, authorization);

            maxClientStreamId = UPGRADE_STREAM_ID;
            onDecodeRequest(traceId, authorization, UPGRADE_STREAM_ID, upgradeHeaders, upgradeContentLength, true,
                upgradeContentLength == 0);
        }

        private void onDecodePreface(
            long traceId,
            long authorization,
            Http2PrefaceFW http2Preface)
        {
            doEncodeSettings(traceId, authorization);
            doEncodeConnectionWindow(traceId, authorization);
        }

        private void onDecodeSettings(
            long traceId,
            long authorization,
            Http2SettingsFW http2Settings)
        {
            if (http2Settings.ack())
            {
                final int localInitialCredit = initialSettings.initialWindowSize - localSettings.initialWindowSize;

                // initial budget can become negative
                if (localInitialCredit != 0)
                {
                    for (Http2Exchange stream: streams.values())
                    {
                        stream.localBudget += localInitialCredit;
                        stream.flushRequestWindowUpdate(traceId, authorization);
                    }
                }

                localSettings.apply(initialSettings);
            }
            else
            {
                final Http2ErrorCode decodeError = onDecodeRemoteSettings(http2Settings);

                if (decodeError == Http2ErrorCode.NO_ERROR)
                {
                    doEncodeSettingsAck(traceId, authorization);
                }
                else
                {
                    onDecodeError(traceId, authorization, decodeError);
                    decoder = decodeHttp2IgnoreAll;
                }
            }
        }

        private Http2ErrorCode onDecodeRemoteSettings(
            Http2SettingsFW http2Settings)
        {
            final int remoteInitialBudget = remoteSettings.initialWindowSize;
            http2Settings.forEach(remoteSettings::apply);

            Http2ErrorCode decodeError = remoteSettings.error();

            if (decodeError == Http2ErrorCode.NO_ERROR)
            {
                // reply budget can become negative
                final long remoteInitialCredit = remoteSettings.initialWindowSize - remoteInitialBudget;
                if (remoteInitialCredit != 0)
                {
                    for (Http2Exchange stream: streams.values())
                    {
                        final long newRemoteBudget = stream.remoteBudget + remoteInitialCredit;
                        if (newRemoteBudget > MAX_REMOTE_BUDGET)
                        {
                            decodeError = Http2ErrorCode.FLOW_CONTROL_ERROR;
                            break;
                        }
                        stream.remoteBudget = (int) newRemoteBudget;
                    }
                }
            }

            return decodeError;
        }

        private void onDecodePing(
            long traceId,
            long authorization,
            Http2PingFW http2Ping)
        {
            if (!http2Ping.ack())
            {
                doEncodePingAck(traceId, authorization, http2Ping.payload());
            }
        }

        private void onDecodeGoaway(
            long traceId,
            long authorization,
            Http2GoawayFW http2Goaway)
        {
            final int lastStreamId = http2Goaway.lastStreamId();

            streams.entrySet()
                   .stream()
                   .filter(e -> e.getKey() > lastStreamId)
                   .map(Map.Entry::getValue)
                   .forEach(ex -> ex.cleanup(traceId));

            remoteSettings.enablePush = 0;
        }

        private void onDecodeWindowUpdate(
            long traceId,
            long authorization,
            Http2WindowUpdateFW http2WindowUpdate)
        {
            final int streamId = http2WindowUpdate.streamId();
            final int credit = http2WindowUpdate.size();

            if (streamId == 0)
            {
                if (HttpConfiguration.DEBUG_HTTP2_BUDGETS)
                {
                    System.out.format("[%d] [onDecodeWindowUpdate] [0x%016x] [0x%016x] %d + %d => %d \n",
                        System.nanoTime(), traceId, budgetId, remoteSharedBudget, credit, remoteSharedBudget + credit);
                }

                remoteSharedBudget += credit;

                // TODO: instead use StreamState.replyClosed(state)
                if (responseCredit != null)
                {
                    flushResponseSharedBudget(traceId);
                }
            }
            else
            {
                final Http2Exchange stream = streams.get(streamId);
                if (stream != null)
                {
                    stream.onResponseWindowUpdate(traceId, authorization, credit);
                }
            }
        }

        private void onDecodeHeaders(
            long traceId,
            long authorization,
            Http2HeadersFW http2Headers)
        {
            final int streamId = http2Headers.streamId();
            final int parentStreamId = http2Headers.parentStream();
            final int dataLength = http2Headers.dataLength();

            Http2ErrorCode error = Http2ErrorCode.NO_ERROR;

            if (streamId <= maxClientStreamId ||
                parentStreamId == streamId ||
                dataLength < 0)
            {
                error = Http2ErrorCode.PROTOCOL_ERROR;
            }

            maxClientStreamId = streamId;

            if (streamsActive[CLIENT_INITIATED] >= localSettings.maxConcurrentStreams)
            {
                error = Http2ErrorCode.REFUSED_STREAM;
            }

            if (error != Http2ErrorCode.NO_ERROR)
            {
                doEncodeRstStream(traceId, streamId, error);
            }

            final DirectBufferEx dataBuffer = http2Headers.buffer();
            final int dataOffset = http2Headers.dataOffset();

            final boolean endHeaders = http2Headers.endHeaders();
            final boolean endRequest = http2Headers.endStream();

            if (endHeaders)
            {
                onDecodeHeaders(traceId, authorization, streamId, dataBuffer, dataOffset, dataOffset + dataLength, endRequest);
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

        private void onDecodeContinuation(
            long traceId,
            long authorization,
            Http2ContinuationFW http2Continuation)
        {
            assert headersSlot != NO_SLOT;
            assert headersSlotOffset != 0;

            final int streamId = http2Continuation.streamId();
            final DirectBufferEx payload = http2Continuation.payload();
            final boolean endHeaders = http2Continuation.endHeaders();
            final boolean endRequest = http2Continuation.endStream();

            final MutableDirectBufferEx headersBuffer = headersPool.buffer(headersSlot);
            headersBuffer.putBytes(headersSlotOffset, payload, 0, payload.capacity());
            headersSlotOffset += payload.capacity();

            if (endHeaders)
            {
                if (streams.containsKey(streamId))
                {
                    onDecodeTrailers(traceId, authorization, streamId, headersBuffer, 0, headersSlotOffset, endRequest);
                }
                else
                {
                    onDecodeHeaders(traceId, authorization, streamId, headersBuffer, 0, headersSlotOffset, endRequest);
                }
                continuationStreamId = 0;

                cleanupHeadersSlotIfNecessary();
            }
        }

        private void onDecodeHeaders(
            long traceId,
            long authorization,
            int streamId,
            DirectBufferEx buffer,
            int offset,
            int limit,
            boolean endRequest)
        {
            final HpackHeaderBlockFW headerBlock = headerBlockRO.wrap(buffer, offset, limit);
            headersDecoder.decodeHeaders(decodeContext, localSettings.headerTableSize, expectDynamicTableSizeUpdate, headerBlock);

            if (headersDecoder.error())
            {
                if (headersDecoder.connectionError != null)
                {
                    onDecodeError(traceId, authorization, headersDecoder.connectionError);
                    decoder = decodeHttp2IgnoreAll;
                }
                else
                {
                    doEncodeRstStream(traceId, streamId, headersDecoder.streamError);
                }
            }
            else if (headersDecoder.httpError())
            {
                doEncodeHeaders(traceId, authorization, streamId, headersDecoder.httpErrorHeader, true);
            }
            else
            {
                final Map<String, String> headers = headersDecoder.headers;
                event.requestAccepted(traceId, routedId, guard, authorization, headers);
                onDecodeRequest(traceId, authorization, streamId, headers, headersDecoder.contentLength, false, endRequest);
            }
        }

        private void onDecodeRequest(
            long traceId,
            long authorization,
            int streamId,
            Map<String, String> headers,
            long contentLength,
            boolean upgraded,
            boolean endRequest)
        {
            if (isCorsPreflightRequest(headers))
            {
                if (!endRequest)
                {
                    doEncodeHeaders(traceId, authorization, streamId, headers400, true);
                }
                else
                {
                    onDecodeCorsPreflight(traceId, authorization, streamId, headers);
                }
            }
            else if (!isCorsRequestAllowed(binding, headers))
            {
                doEncodeHeaders(traceId, authorization, streamId, headers403, true);
            }
            else
            {
                final String authority = headers.get(HEADER_NAME_AUTHORITY);
                if (authority != null && authority.indexOf(':') == -1)
                {
                    String scheme = headers.get(HEADER_NAME_SCHEME);
                    String defaultPort = "https".equals(scheme) ? ":443" : ":80";
                    headers.put(HEADER_NAME_AUTHORITY, authority + defaultPort);
                }

                if (CHALLENGE_RESPONSE_METHOD.equals(headers.get(HEADER_NAME_METHOD)) &&
                    CHALLENGE_RESPONSE_CONTENT_TYPE.equals(headers.get(HEADER_NAME_CONTENT_TYPE)) &&
                    endRequest)
                {
                    final String credentialsMatch = credentials.apply(headers::get);
                    if (credentialsMatch != null)
                    {
                        guard.reauthorize(traceId, routedId, initialId, credentialsMatch);
                    }
                    doEncodeHeaders(traceId, authorization, streamId, headers204, true);
                }
                else
                {
                    long exchangeAuth = authorization;
                    String credentialsMatch = null;

                    if (guard != null)
                    {
                        credentialsMatch = credentials.apply(headers::get);
                        if (credentialsMatch != null)
                        {
                            exchangeAuth = guard.reauthorize(traceId, routedId, initialId, credentialsMatch);
                        }
                    }

                    final HttpAdmission admission = this.admission != null ? this.admission : binding.newAdmission();
                    final HttpRouteConfig route = admission != null
                        ? binding.resolve(traceId, exchangeAuth, headers::get, admission)
                        : binding.resolve(exchangeAuth, headers::get);
                    this.admission = null;

                    if (admission != null && admission.pending())
                    {
                        // hold back further frames until the limits answer
                        this.admission = admission;
                        final Map<String, String> retained = new LinkedHashMap<>(headers);
                        admission.acquire(traceId, exchangeAuth, () ->
                        {
                            onDecodeRequest(traceId, authorization, streamId, retained, contentLength, upgraded, endRequest);
                            decodeNetworkIfNecessary(traceId);
                        });
                    }
                    else if (route == null && admission != null && admission.refused())
                    {
                        doEncodeLimited(traceId, authorization, streamId, admission);
                    }
                    else if (route == null)
                    {
                        Array32FW<HttpHeaderFW> headers40x =
                            guard != null && (exchangeAuth & MASK_AUTHORIZED) == 0
                                ? credentialsMatch != null ? headers403 : headers401
                                : headers404;
                        doEncodeHeaders(traceId, authorization, streamId, headers40x, true);
                    }
                    else
                    {
                        final long originId = this.routedId;
                        final long routedId = route.id;

                        HttpPolicyConfig policy = binding.access().effectivePolicy(headers);
                        final String origin = policy == CROSS_ORIGIN ? headers.get(HEADER_NAME_ORIGIN) : null;

                        Map<String8FW, String16FW> overrides = route.overrides();
                        if (overrides != null)
                        {
                            overrides.forEach((k, v) -> headers.put(k.asString(), v.asString()));
                        }

                        final HttpBeginExFW beginEx = beginExRW
                                .wrap(extBuffer, 0, extBuffer.capacity())
                                .compositeId(route.compositeId())
                                .typeId(httpTypeId)
                                .headers(hs -> writeHeaders(headers, hs))
                                .build();

                        HttpRequestType requestType = binding.resolveRequestType(beginEx);

                        final HttpRouteAffinity resolved = route.resolve();

                        final Http2Exchange exchange = new Http2Exchange(originId, routedId,
                            resolved.initialId(), resolved.affinity(),
                            streamId, exchangeAuth, traceId, policy, origin, contentLength, upgraded, requestType);

                        final HttpBeginExFW transformedBeginEx =
                            transformRequestBeginEx(traceId, routedId, exchangeAuth, beginEx, requestType);
                        boolean headersValid = transformedBeginEx != null;
                        if (headersValid)
                        {
                            exchange.permit = admission != null ? admission.permit() : null;
                            exchange.doRequestBegin(traceId, transformedBeginEx);
                            if (endRequest)
                            {
                                exchange.doRequestEnd(traceId, EMPTY_OCTETS);
                            }
                        }
                        else
                        {
                            if (admission != null)
                            {
                                admission.close();
                            }
                            doEncodeHeaders(traceId, authorization, streamId, headers400, true);
                        }
                    }
                }
            }
        }

        private void onDecodeCorsPreflight(
            long traceId,
            long authorization,
            int streamId,
            Map<String, String> headers)
        {
            final HttpAccessControlConfig access = binding.access();
            final HttpAccessControlResolver accessResolver = binding.accessResolver();

            if (!access.allowPreflight(headers))
            {
                doEncodeHeaders(traceId, authorization, streamId, headers403, true);
            }
            else
            {
                final String origin = headers.get(HEADER_NAME_ORIGIN);
                final String requestMethod = headers.get(HEADER_NAME_ACCESS_CONTROL_REQUEST_METHOD);
                final String requestHeaders = headers.get(HEADER_NAME_ACCESS_CONTROL_REQUEST_HEADERS);

                Array32FW.Builder<HttpHeaderFW.Builder, HttpHeaderFW> responseHeaders = headersRW
                        .wrap(extBuffer, 0, extBuffer.capacity())
                        .item(i -> i.name(HEADER_STATUS).value(STATUS_204));

                final String16FW server = config.serverHeader();
                if (server != null)
                {
                    responseHeaders.item(h -> h.name(HEADER_SERVER).value(server));
                }

                final HttpHeaderFW allowOrigin = accessResolver.allowOriginHeader(CROSS_ORIGIN, origin);
                responseHeaders.item(h -> h.set(allowOrigin));

                if (requestMethod != null)
                {
                    if (access.allowMethodsExplicit())
                    {
                        responseHeaders.item(h -> h.name(HEADER_ACCESS_CONTROL_ALLOW_METHODS).value(requestMethod));
                    }
                    else
                    {
                        responseHeaders.item(h -> h.set(HEADER_ACCESS_CONTROL_ALLOW_METHODS_WILDCARD));
                    }
                }

                if (requestHeaders != null)
                {
                    if (access.allowHeadersExplicit())
                    {
                        responseHeaders.item(h -> h.name(HEADER_ACCESS_CONTROL_ALLOW_HEADERS).value(requestHeaders));
                    }
                    else
                    {
                        responseHeaders.item(h -> h.set(HEADER_ACCESS_CONTROL_ALLOW_HEADERS_WILDCARD));
                    }
                }

                if (requestMethod != null || requestHeaders != null)
                {
                    HttpHeaderFW maxAgeHeader = accessResolver.maxAgeHeader();
                    if (maxAgeHeader != null)
                    {
                        responseHeaders.item(h -> h.set(maxAgeHeader));
                    }
                }

                doEncodeHeaders(traceId, authorization, streamId, responseHeaders.build(), true);
            }
        }

        private void onDecodeTrailers(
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
                doEncodeRstStream(traceId, streamId, error);
            }

            final DirectBufferEx dataBuffer = http2Trailers.buffer();
            final int dataOffset = http2Trailers.dataOffset();

            final boolean endHeaders = http2Trailers.endHeaders();
            final boolean endRequest = http2Trailers.endStream();

            if (endHeaders)
            {
                onDecodeTrailers(traceId, authorization, streamId, dataBuffer, dataOffset, dataOffset + dataLength, endRequest);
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

        private void onDecodeTrailers(
            long traceId,
            long authorization,
            int streamId,
            DirectBufferEx buffer,
            int offset,
            int limit,
            boolean endRequest)
        {
            final Http2Exchange exchange = streams.get(streamId);
            if (exchange != null)
            {
                final HpackHeaderBlockFW headerBlock = headerBlockRO.wrap(buffer, offset, limit);
                headersDecoder.decodeTrailers(decodeContext, localSettings.headerTableSize,
                                              expectDynamicTableSizeUpdate, headerBlock);

                if (headersDecoder.error())
                {
                    if (headersDecoder.connectionError != null)
                    {
                        onDecodeError(traceId, authorization, headersDecoder.connectionError);
                        decoder = decodeHttp2IgnoreAll;
                    }
                    else
                    {
                        doEncodeRstStream(traceId, streamId, headersDecoder.streamError);
                        exchange.cleanup(traceId);
                    }
                }
                else
                {
                    final Map<String, String> trailers = headersDecoder.headers;
                    final HttpEndExFW endEx = endExRW.wrap(extBuffer, 0, extBuffer.capacity())
                            .typeId(httpTypeId)
                            .trailers(ts -> trailers.forEach((n, v) -> ts.item(t -> t.name(n).value(v))))
                            .build();

                    exchange.doRequestEnd(traceId, endEx);
                }
            }
        }

        private void onDecodeDataPadding(
            long traceId,
            long authorization,
            Http2DataFW http2Data)
        {
            final Http2Exchange exchange = streams.get(http2Data.streamId());
            final int padding = http2Data.length() - http2Data.dataLength();

            if (exchange != null && padding > 0)
            {
                exchange.localBudget -= padding;

                if (http2Data.dataLength() == 0)
                {
                    exchange.flushRequestWindowUpdate(traceId, authorization);
                }
            }
        }

        private int onDecodeData(
            long traceId,
            long authorization,
            int streamId,
            byte flags,
            int deferred,
            DirectBufferEx payload)
        {
            int progress = 0;

            final Http2Exchange exchange = streams.get(streamId);

            if (exchange == null)
            {
                progress += payload.capacity();
            }
            else
            {
                Http2ErrorCode error = Http2ErrorCode.NO_ERROR;

                if (StreamState.initialClosing(exchange.state))
                {
                    error = Http2ErrorCode.STREAM_CLOSED;
                }

                if (error != Http2ErrorCode.NO_ERROR)
                {
                    exchange.cleanup(traceId);
                    doEncodeRstStream(traceId, streamId, error);
                    progress += payload.capacity();
                }
                else
                {
                    final int payloadLength = payload.capacity();
                    boolean contentValid = true;
                    if (payloadLength > 0)
                    {
                        final int initFlag = exchange.requestContentInited ? NONE : INIT;
                        final int finFlag = Http2Flags.endStream(flags) && deferred == 0 ? FIN : NONE;
                        exchange.requestContentInited = true;

                        payloadRemaining.set(payloadLength);
                        contentValid = exchange.doRequestData(traceId, initFlag | finFlag, payload, payloadRemaining);
                        if (contentValid)
                        {
                            progress += payloadLength - payloadRemaining.value;
                            deferred += payloadRemaining.value;
                        }
                    }

                    if (contentValid)
                    {
                        if (deferred == 0 && Http2Flags.endStream(flags))
                        {
                            if (exchange.requestContentLength != -1 &&
                                exchange.contentObserved != exchange.requestContentLength)
                            {
                                doEncodeRstStream(traceId, streamId, Http2ErrorCode.PROTOCOL_ERROR);
                            }
                            else
                            {
                                exchange.doRequestEnd(traceId, EMPTY_OCTETS);
                            }
                        }
                    }
                    else
                    {
                        if (!StreamState.replyOpening(exchange.state))
                        {
                            doEncodeHeaders(traceId, authorization, streamId, headers400, true);
                        }
                        doEncodeRstStream(traceId, streamId, Http2ErrorCode.CANCEL);
                        exchange.doRequestAbort(traceId, EMPTY_OCTETS);
                        exchange.doResponseReset(traceId);
                        progress += payloadLength;
                    }
                }
            }

            return progress;
        }

        private void onDecodePriority(
            long traceId,
            long authorization,
            Http2PriorityFW http2Priority)
        {
            final int streamId = http2Priority.streamId();
            final int parentStream = http2Priority.parentStream();

            final Http2Exchange exchange = streams.get(streamId);
            if (exchange != null)
            {
                if (parentStream == streamId)
                {
                    doEncodeRstStream(traceId, streamId, Http2ErrorCode.PROTOCOL_ERROR);
                }
            }
        }

        private void onDecodeRstStream(
            long traceId,
            long authorization,
            Http2RstStreamFW http2RstStream)
        {
            final int streamId = http2RstStream.streamId();
            final Http2Exchange exchange = streams.get(streamId);

            if (exchange != null)
            {
                exchange.cleanup(traceId);
            }
        }

        private void flushResponseSharedBudget(
            long traceId)
        {
            final int responseSharedPadding = http2FramePadding(remoteSharedBudget, remoteSettings.maxFrameSize);
            final long remoteSharedBudgetMax = (long) remoteSharedBudget + responseSharedPadding + replyPad;
            final int responseSharedCredit =
                Math.min(encodeMax - responseSharedBudget - encodeSlotReserved, replySharedBudget);
            final long responseSharedBudgetDelta = remoteSharedBudgetMax - (responseSharedBudget + encodeSlotReserved);
            final int replySharedCredit = (int) Math.min(responseSharedCredit, responseSharedBudgetDelta);

            if (replySharedCredit > 0 && responseCredit != null)
            {
                responseCredit.capacity(traceId, replySharedCredit);

                if (HttpConfiguration.DEBUG_HTTP2_BUDGETS)
                {
                    System.out.format("[%d] [flushResponseSharedBudget] [0x%016x] [0x%016x] " +
                                      "responseSharedBudget %d + %d => %d\n",
                        System.nanoTime(), traceId, budgetId,
                        responseSharedBudget, replySharedCredit, responseSharedBudget + replySharedCredit);
                }

                responseSharedBudget += replySharedCredit;

                assert responseSharedBudget <= encodeMax
                    : String.format("%d <= %d", responseSharedBudget, encodeMax);
            }
        }

        private void doEncodePromise(
            long traceId,
            long requestId,
            int streamId,
            Array32FW<HttpHeaderFW> promise)
        {
            final Map<String, String> headers = headersDecoder.headers;
            headers.clear();
            promise.forEach(h -> headers.put(h.name().asString(), h.value().asString()));

            long exchangeAuth = authorization;
            if (guard != null)
            {
                final String credentialsMatch = credentials.apply(headers::get);
                if (credentialsMatch != null)
                {
                    exchangeAuth = guard.reauthorize(traceId, routedId, initialId, credentialsMatch);
                }
            }

            final HttpRouteConfig route = binding.resolve(exchangeAuth, headers::get);
            if (route != null)
            {
                final int pushId =
                    remoteSettings.enablePush == 1 &&
                    streamsActive[SERVER_INITIATED] < remoteSettings.maxConcurrentStreams
                        ? (streamId & 0x01) == CLIENT_INITIATED
                            ? streamId
                            : streams.entrySet()
                                     .stream()
                                     .map(Map.Entry::getValue)
                                     .filter(ex -> (ex.streamId & 0x01) == CLIENT_INITIATED)
                                     .filter(Http2Exchange::isResponseOpen)
                                     .mapToInt(ex -> ex.streamId)
                                     .findAny()
                                     .orElse(-1)
                        : -1;

                if (pushId != -1)
                {
                    Map<String8FW, String16FW> overrides = route.overrides();
                    if (overrides != null)
                    {
                        overrides.forEach((k, v) -> headers.put(k.asString(), v.asString()));
                    }

                    final long originId = this.routedId;
                    final long routedId = route.id;
                    final long contentLength = -1;
                    final int promiseId = ++maxServerStreamId << 1;

                    final HttpPolicyConfig policy = binding.access().effectivePolicy(headers);
                    final String origin = headers.get(HEADER_NAME_ORIGIN);

                    doEncodePushPromise(traceId, authorization, pushId, promiseId, promise);

                    final Http2Exchange exchange = new Http2Exchange(originId, routedId, requestId, Http2Server.this.affinity,
                                promiseId, exchangeAuth, traceId, policy, origin, contentLength, false, null);

                    final HttpBeginExFW beginEx = beginExRW.wrap(extBuffer, 0, extBuffer.capacity())
                            .compositeId(route.compositeId())
                            .typeId(httpTypeId)
                            .headers(hs -> writeHeaders(headers, hs))
                            .build();

                    exchange.doRequestBegin(traceId, beginEx);

                    exchange.doRequestEnd(traceId, EMPTY_OCTETS);
                }
            }
        }

        private void doEncodeSettings(
            long traceId,
            long authorization)
        {
            final Http2SettingsFW http2Settings = http2SettingsRW
                    .wrap(frameBuffer, 0, frameBuffer.capacity())
                    .streamId(0)
                    .maxConcurrentStreams(initialSettings.maxConcurrentStreams)
                    .initialWindowSize(initialSettings.initialWindowSize)
                    .maxHeaderListSize(initialSettings.maxHeaderListSize)
                    .build();

            doNetworkReservedData(traceId, authorization, 0L, http2Settings);
        }

        private void doEncodeSettingsAck(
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

        private void doEncodeGoaway(
            long traceId,
            long authorization)
        {
            final Http2GoawayFW http2Goaway = http2GoawayRW.wrap(frameBuffer, 0, frameBuffer.capacity())
                    .streamId(0)
                    .lastStreamId(0) // TODO: maxClientStreamId?
                    .errorCode(decodeError)
                    .build();

            doNetworkReservedData(traceId, authorization, 0L, http2Goaway);
            doNetworkEnd(traceId, authorization);
        }

        private void doEncodePingAck(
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

        private void doEncodeHeaders(
            long traceId,
            long authorization,
            int streamId,
            HttpPolicyConfig policy,
            String origin,
            Array32FW<HttpHeaderFW> headers,
            boolean endResponse)
        {
            final Array32FW<HttpHeaderFW> outboundHeaders = translateAltSvc(headers, ALT_SVC_ALPN_HTTP_2_BYTES);
            final Http2HeadersFW http2Headers = http2HeadersRW
                    .wrap(frameBuffer, 0, frameBuffer.capacity())
                    .streamId(streamId)
                    .headers(hb -> headersEncoder.encodeHeaders(encodeContext, binding.access(), binding.accessResolver(),
                            policy, origin, outboundHeaders, hb))
                    .endHeaders()
                    .endStream(endResponse)
                    .build();

            doNetworkHeadersData(traceId, authorization, 0L, http2Headers);
        }

        private void doEncodeHeaders(
            long traceId,
            long authorization,
            int streamId,
            Array32FW<HttpHeaderFW> headers,
            boolean endResponse)
        {
            final Http2HeadersFW http2Headers = http2HeadersRW
                    .wrap(frameBuffer, 0, frameBuffer.capacity())
                    .streamId(streamId)
                    .headers(hb -> headersEncoder.encodeHeaders(encodeContext, null, null, null, null, headers, hb))
                    .endHeaders()
                    .endStream(endResponse)
                    .build();

            doNetworkHeadersData(traceId, authorization, 0L, http2Headers);
        }

        private void doEncodeData(
            long traceId,
            long authorization,
            int flags,
            long budgetId,
            int reserved,
            int streamId,
            OctetsFW payload,
            boolean endResponse)
        {
            final DirectBufferEx buffer = payload.buffer();
            final int offset = payload.offset();
            final int limit = payload.limit();

            int frameOffset = 0;
            int progress = offset;
            while (progress < limit)
            {
                final int length = Math.min(limit - progress, remoteSettings.maxFrameSize);
                final boolean markEndResponse = endResponse && limit - progress < remoteSettings.maxFrameSize;
                final Http2DataFW http2Data = http2DataRW
                        .wrap(frameBuffer, frameOffset, frameBuffer.capacity())
                        .streamId(streamId)
                        .endStream(markEndResponse)
                        .payload(buffer, progress, length)
                        .build();
                frameOffset = http2Data.limit();
                progress += length;
            }

            assert progress == limit;

            doNetworkData(traceId, authorization, 0L, reserved, frameBuffer, 0, frameOffset);
        }

        private void doEncodeLimited(
            long traceId,
            long authorization,
            int streamId,
            HttpAdmission admission)
        {
            final byte[] body = limitedBody(admission);
            final long retryAfter = retryAfterSeconds(admission);

            final Array32FW.Builder<HttpHeaderFW.Builder, HttpHeaderFW> headers = headersRW
                .wrap(extBuffer, 0, extBuffer.capacity())
                .item(h -> h.name(HEADER_STATUS).value(STATUS_429));

            final String16FW serverHeader = config.serverHeader();
            if (serverHeader != null)
            {
                headers.item(h -> h.name(HEADER_SERVER).value(serverHeader));
            }

            if (retryAfter > 0L)
            {
                headers.item(h -> h.name(HEADER_RETRY_AFTER).value(Long.toString(retryAfter)));
            }

            headers.item(h -> h.name(HEADER_CONTENT_TYPE).value(CONTENT_TYPE_JSON));
            headers.item(h -> h.name(HEADER_CONTENT_LENGTH).value(Integer.toString(body.length)));

            doEncodeHeaders(traceId, authorization, streamId, headers.build(), false);

            // counted against the connection window, as the peer will credit it back
            remoteSharedBudget -= body.length;
            doEncodeData(traceId, authorization, COMPLETE, 0L, body.length + replyPad, streamId,
                new OctetsFW().wrap(new UnsafeBufferEx(body), 0, body.length), true);
        }

        private void doEncodeTrailers(
            long traceId,
            long authorization,
            int streamId,
            Array32FW<HttpHeaderFW> trailers)
        {
            if (trailers.isEmpty())
            {
                final Http2DataFW http2Data = http2DataRW.wrap(frameBuffer, 0, frameBuffer.capacity())
                        .streamId(streamId)
                        .endStream()
                        .build();

                doNetworkReservedData(traceId, authorization, 0L, http2Data);
            }
            else
            {
                final Http2HeadersFW http2Headers = http2HeadersRW
                        .wrap(frameBuffer, 0, frameBuffer.capacity())
                        .streamId(streamId)
                        .headers(hb -> headersEncoder.encodeTrailers(encodeContext, trailers, hb))
                        .endHeaders()
                        .endStream()
                        .build();

                doNetworkReservedData(traceId, authorization, 0L, http2Headers);
            }
        }

        private void doEncodePushPromise(
            long traceId,
            long authorization,
            int streamId,
            int promiseId,
            Array32FW<HttpHeaderFW> promise)
        {
            final Http2PushPromiseFW http2PushPromise = http2PushPromiseRW
                    .wrap(frameBuffer, 0, frameBuffer.capacity())
                    .streamId(streamId)
                    .promisedStreamId(promiseId)
                    .headers(hb -> headersEncoder.encodePromise(encodeContext, promise, hb))
                    .endHeaders()
                    .build();

            doNetworkHeadersData(traceId, authorization, 0L, http2PushPromise);
        }

        private void doEncodeRstStream(
            long traceId,
            int streamId,
            Http2ErrorCode error)
        {
            final Http2RstStreamFW http2RstStream = http2RstStreamRW
                    .wrap(frameBuffer, 0, frameBuffer.capacity())
                    .streamId(streamId)
                    .errorCode(error)
                    .build();

            doNetworkReservedData(traceId, authorization, 0L, http2RstStream);
        }

        private void doEncodeWindowUpdates(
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

        private void doEncodeConnectionWindow(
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

        private void cleanupNetwork(
            long traceId,
            long authorization)
        {
            if (admission != null)
            {
                admission.close();
                admission = null;
            }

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

        private void cleanupHeadersSlotIfNecessary()
        {
            if (headersSlot != NO_SLOT)
            {
                bufferPool.release(headersSlot);
                headersSlot = NO_SLOT;
                headersSlotOffset = 0;
            }
        }

        private void cleanupEncodeSlotIfNecessary()
        {
            if (encodeSlot != NO_SLOT)
            {
                bufferPool.release(encodeSlot);
                encodeSlot = NO_SLOT;
                encodeSlotOffset = 0;

                if (HttpConfiguration.DEBUG_HTTP2_BUDGETS)
                {
                    System.out.format("[%d] [cleanupEncodeSlotIfNecessary] [0x%016x] [0x%016x] encode encodeSlotOffset => %d\n",
                        System.nanoTime(), 0, budgetId, encodeSlotOffset);
                }
            }
        }

        private final class Http2Exchange
        {
            private HttpPermit permit;
            private final long originId;
            private long routedId;
            private final long traceId;
            private final int streamId;
            private final long sessionId;
            private final HttpPolicyConfig policy;
            private final String origin;
            private final long requestContentLength;
            private final boolean upgraded;
            private final HttpRequestType requestType;
            private final HttpModel content;

            private MessageConsumer application;
            private long requestId;
            private long responseId;
            private long affinity;
            private boolean redirected;
            private boolean requestContentInited;

            private long responseContentLength;
            private long responseContentObserved;

            private long expiringId;

            private int state;
            private long contentObserved;

            private long requestSeq;
            private long requestAck;
            private int requestMax;
            private int requestPad;
            private long requestBud;
            private int requestCaps;

            private BudgetDebit requestDebit;

            private int localBudget;
            private int remoteBudget;

            private long responseSeq;
            private long responseAck;
            private int responseMax;
            private boolean eventFraming;
            private boolean eventSpace;
            private HttpModel eventModel = HttpModel.NONE;
            private long lastEventAt;
            private int eventPadAdvertised;
            private boolean commentPending;
            private long idleId = NO_CANCEL_ID;

            private Http2Exchange(
                long originId,
                long routedId,
                long requestId,
                long affinity,
                int streamId,
                long authorization,
                long traceId,
                HttpPolicyConfig policy,
                String origin,
                long requestContentLength,
                boolean upgraded,
                HttpRequestType requestType)
            {
                this.originId = originId;
                this.routedId = routedId;
                this.traceId = traceId;
                this.streamId = streamId;
                this.sessionId = authorization;
                this.policy = policy;
                this.origin = origin;
                this.requestContentLength = requestContentLength;
                this.upgraded = upgraded;
                this.requestId = requestId == NO_REQUEST_ID ? supplyInitialId.applyAsLong(routedId) : requestId;
                this.affinity = affinity;
                this.responseId = supplyReplyId.applyAsLong(this.requestId);
                this.expiringId = expireIfNecessary(guard, sessionId, originId, routedId, replyId, traceId, streamId);
                this.requestType = requestType;
                this.content = requestType != null
                    ? HttpModel.decoder(requestType.content, modelBuffer)
                    : HttpModel.NONE;
            }

            private int initialWindow()
            {
                return requestMax - (int)(requestSeq - requestAck);
            }

            private void doRequestBegin(
                long traceId,
                Flyweight extension)
            {
                assert state == 0;
                state = StreamState.openingInitial(state);

                application = newStream(this::onExchange, originId, routedId, 0L, requestId, requestSeq, requestAck, state,
                    requestMax, traceId, sessionId, affinity, extension);
                streams.put(streamId, this);
                streamsActive[streamId & 0x01]++;
                applicationHeadersProcessed.add(streamId);
                localBudget = localSettings.initialWindowSize;

                onResponseWindowUpdate(traceId, authorization, remoteSettings.initialWindowSize);
            }

            private boolean doRequestData(
                long traceId,
                int flags,
                DirectBufferEx buffer,
                MutableInteger remaining)
            {
                assert StreamState.initialOpening(state);
                assert !StreamState.initialClosing(state);

                boolean valid = true;

                if (!upgraded && localBudget < remaining.value)
                {
                    doEncodeRstStream(traceId, streamId, Http2ErrorCode.FLOW_CONTROL_ERROR);
                    cleanup(traceId);
                }
                else if (content == HttpModel.NONE)
                {
                    int length = Math.max(Math.min(initialWindow() - requestPad, remaining.value), 0);
                    int reserved = length + requestPad;

                    if (requestDebit != null)
                    {
                        final int minimum = reserved; // TODO: fragmentation
                        reserved = requestDebit.claim(0L, minimum, reserved);
                        length = Math.max(reserved - requestPad, 0);
                    }

                    if (length > 0)
                    {
                        doData(application, originId, routedId, requestId, requestSeq, requestAck, state, requestMax,
                            traceId, sessionId, requestBud, reserved, buffer, 0, length, EMPTY_OCTETS);
                        contentObserved += length;

                        if (permit != null)
                        {
                            permit.transferred(length);
                        }

                        requestSeq += reserved;
                        assert requestSeq <= requestAck + requestMax;
                    }

                    localBudget -= length;
                    remaining.value -= length;
                    assert remaining.value >= 0;
                }
                else
                {
                    final int window = Math.max(Math.min(initialWindow() - requestPad, remaining.value), 0);
                    final int dstMax = Math.min(window, modelBuffer.capacity());
                    final int consumed =
                        content.transform(traceId, routedId, sessionId, flags, buffer, 0, remaining.value, dstMax);

                    if (consumed < 0)
                    {
                        valid = false;
                    }
                    else
                    {
                        final int produced = content.produced();

                        if (produced > 0)
                        {
                            int reserved = produced + requestPad;

                            if (requestDebit != null)
                            {
                                final int minimum = reserved; // TODO: fragmentation
                                reserved = requestDebit.claim(0L, minimum, reserved);
                            }

                            doData(application, originId, routedId, requestId, requestSeq, requestAck, state, requestMax,
                                traceId, sessionId, requestBud, reserved, content.buffer(), 0, produced, EMPTY_OCTETS);
                            contentObserved += produced;

                            requestSeq += reserved;
                            assert requestSeq <= requestAck + requestMax;

                            localBudget -= produced;
                        }

                        remaining.value -= consumed;
                        assert remaining.value >= 0;
                    }
                }

                return valid;
            }

            private void doRequestEnd(
                long traceId,
                Flyweight extension)
            {
                assert !StreamState.initialClosing(state);

                if (!StreamState.initialOpened(state))
                {
                    state = StreamState.closingInitial(state);
                }
                else
                {
                    flushRequestEnd(traceId, sessionId, extension);
                }
            }

            private void doRequestAbort(
                long traceId,
                Flyweight extension)
            {
                state = StreamState.abortingInitial(state);
                setRequestClosed();

                doAbort(application, originId, routedId, requestId, requestSeq, requestAck, state, requestMax,
                        traceId, sessionId, extension);
            }

            private void doRequestAbortIfNecessary(
                long traceId)
            {
                if (!StreamState.initialClosed(state))
                {
                    doRequestAbort(traceId, EMPTY_OCTETS);
                }
            }

            private void onExchange(
                int msgTypeId,
                DirectBufferEx buffer,
                int index,
                int length)
            {
                switch (msgTypeId)
                {
                case ResetFW.TYPE_ID:
                    final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                    onRequestReset(reset);
                    break;
                case WindowFW.TYPE_ID:
                    final WindowFW window = windowRO.wrap(buffer, index, index + length);
                    onRequestWindow(window);
                    break;
                case RedirectFW.TYPE_ID:
                    final RedirectFW redirect = redirectRO.wrap(buffer, index, index + length);
                    onRequestRedirect(redirect);
                    break;
                case BeginFW.TYPE_ID:
                    final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                    onResponseBegin(begin);
                    break;
                case DataFW.TYPE_ID:
                    final DataFW data = dataRO.wrap(buffer, index, index + length);
                    onResponseData(data);
                    break;
                case EndFW.TYPE_ID:
                    final EndFW end = endRO.wrap(buffer, index, index + length);
                    onResponseEnd(end);
                    break;
                case AbortFW.TYPE_ID:
                    final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                    onResponseAbort(abort);
                    break;
                case FlushFW.TYPE_ID:
                    final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                    onResponseFlush(flush);
                    break;
                }
            }

            private void onRequestRedirect(
                RedirectFW redirect)
            {
                final long traceId = redirect.traceId();
                final long newAffinity = redirect.affinity();
                final OctetsFW extension = redirect.extension();

                if (redirected || StreamState.replyOpening(state))
                {
                    doResponseResetIfNecessary(traceId);
                    doEncodeHeaders(traceId, sessionId, streamId, headers500, true);
                    decodeNetworkIfNecessary(traceId);
                    cleanup(traceId);
                    return;
                }

                redirected = true;

                doResponseReset(traceId);
                state = StreamState.closeInitial(state);
                requestDebit = null;
                streams.remove(streamId);

                clear();

                final long redirectedId = routedId;
                routedId = context.resolveRoutedId(redirectedId, newAffinity);

                requestId = context.supplyInitialId(routedId, newAffinity);
                responseId = supplyReplyId.applyAsLong(requestId);
                affinity = newAffinity;
                state = StreamState.openingInitial(state);
                localBudget = localSettings.initialWindowSize;

                application = newStream(this::onExchange, originId, routedId, redirectedId, requestId, requestSeq,
                    requestAck, state, requestMax, traceId, sessionId, affinity, extension);
                streams.put(streamId, this);

                onResponseWindowUpdate(traceId, sessionId, remoteSettings.initialWindowSize);
            }

            private void clear()
            {
                assert StreamState.closed(state);

                requestId = 0;
                responseId = 0;
                affinity = 0L;
                requestSeq = 0;
                requestAck = 0;
                requestMax = 0;
                requestPad = 0;
                requestBud = 0L;
                requestCaps = 0;
                responseSeq = 0;
                responseAck = 0;
                responseMax = 0;
                state = 0;
                localBudget = 0;
            }

            private void onRequestReset(
                ResetFW reset)
            {
                setRequestClosed();

                final long traceId = reset.traceId();

                if (StreamState.replyOpening(state))
                {
                    doEncodeRstStream(traceId, streamId, Http2ErrorCode.NO_ERROR);
                }
                else
                {
                    OctetsFW extension = reset.extension();
                    HttpResetExFW httpResetEx = extension.get(resetExRO::tryWrap);
                    Array32FW<HttpHeaderFW> headers = httpResetEx != null && !httpResetEx.headers().isEmpty() ?
                        httpResetEx.headers() : headers404;
                    doEncodeHeaders(traceId, sessionId, streamId, headers, true);
                }

                decodeNetworkIfNecessary(traceId);
                cleanup(traceId);
            }

            private void onRequestWindow(
                WindowFW window)
            {
                final long sequence = window.sequence();
                final long acknowledge = window.acknowledge();
                final long traceId = window.traceId();
                final long budgetId = window.budgetId();
                final int maximum = window.maximum();
                final int padding = window.padding();
                final int capabilities = window.capabilities();

                assert acknowledge <= sequence;
                assert sequence <= requestSeq;
                assert acknowledge >= requestAck;
                assert maximum >= requestMax;

                state = StreamState.openInitial(state);

                requestAck = acknowledge;
                requestMax = maximum;
                requestPad = padding;
                requestBud = budgetId;
                requestCaps = capabilities;

                if (requestBud != 0L && requestDebit == null)
                {
                    requestDebit = context.supplyDebit(requestId, budgetId, Http2Server.this::decodeNetworkIfNecessary);
                    requestDebit.declare(traceId, 0, 0);
                }

                decodeNetworkIfNecessary(traceId);

                if (!StreamState.initialClosed(state))
                {
                    if (StreamState.initialClosing(state))
                    {
                        // TODO: trailers extension?
                        flushRequestEnd(traceId, sessionId, EMPTY_OCTETS);
                    }
                    else
                    {
                        flushRequestWindowUpdate(traceId, sessionId);
                    }
                }
                applicationHeadersProcessed.remove(streamId);
            }

            private void flushRequestEnd(
                long traceId,
                long authorization,
                Flyweight extension)
            {
                setRequestClosed();
                doEnd(application, originId, routedId, requestId, requestSeq, requestAck, state, requestMax,
                        traceId, authorization, extension);
            }

            private void flushRequestWindowUpdate(
                long traceId,
                long authorization)
            {
                final int initialWindow = initialWindow();
                final int size = initialWindow - localBudget;
                if (!upgraded && size > 0)
                {
                    localBudget = initialWindow;
                    doEncodeWindowUpdates(traceId, authorization, streamId, size);
                }
            }

            private void setRequestClosed()
            {
                assert !StreamState.initialClosed(state);

                state = StreamState.closeInitial(state);
                requestDebit = null;
                deauthorizeIfNecessary();
                removeStreamIfNecessary();
            }

            private void deauthorizeIfNecessary()
            {
                if (StreamState.closed(state) && (sessionId & MASK_AUTHORIZED) != 0 && guard != null)
                {
                    guard.deauthorize(sessionId);
                }
            }

            private boolean isResponseOpen()
            {
                return StreamState.replyOpening(state);
            }

            private void onResponseBegin(
                BeginFW begin)
            {
                final long sequence = begin.sequence();
                final long acknowledge = begin.acknowledge();
                final long traceId = begin.traceId();
                final long authorization = begin.authorization();

                state = StreamState.openingReply(state);

                assert acknowledge <= sequence;
                assert sequence >= responseSeq;
                assert acknowledge >= responseAck;

                responseSeq = sequence;
                responseAck = acknowledge;

                if (responseMax == 0)
                {
                    doWindow(application, originId, routedId, responseId, responseSeq, responseAck, state, responseMax,
                        traceId, sessionId, budgetId, replyPad, CAPABILITY_FRAMING_MASK);
                }

                final HttpBeginExFW beginEx = begin.extension().get(beginExRO::tryWrap);
                final HttpRequestType.Response response = beginEx != null ? binding.resolveResponse(requestType, beginEx) : null;
                final HttpBeginExFW responseEx =
                    response != null ? transformResponseBeginEx(traceId, routedId, authorization, response, beginEx) : beginEx;
                final Array32FW<HttpHeaderFW> responseHeaders = responseEx != null ? responseEx.headers() : headers200;

                if (response != null && responseEx == null || !isResponseValid(responseHeaders))
                {
                    doRequestAbortIfNecessary(traceId);
                    doResponseReset(traceId);
                    doEncodeHeaders(traceId, authorization, streamId, headers502, true);
                }
                else
                {

                    eventFraming = canFrame(requestCaps) && isEventStream(responseHeaders);
                    eventSpace = eventFraming && isEventStreamSpace(responseHeaders);

                    final Array32FW<HttpHeaderFW> headers =
                        eventSpace ? withoutEventStreamSpace(responseHeaders) : responseHeaders;

                    final HttpHeaderFW contentLengthHeader = headers.matchFirst(header ->
                            header.name().equals(HEADER_CONTENT_LENGTH));
                    responseContentLength =
                        contentLengthHeader != null
                            ? (int) HttpUtil.parseLength(contentLengthHeader.value().value(), Integer.MAX_VALUE)
                            : -1;
                    eventModel = response != null ? HttpModel.decoder(response.content, modelBuffer) : HttpModel.NONE;

                    doEncodeHeaders(traceId, authorization, streamId, policy, origin, headers, responseContentLength == 0);

                    if (eventFraming)
                    {
                        lastEventAt = clock.millis();

                        if (config.sseInitialCommentEnabled())
                        {
                            doEncodeEventComment(traceId, authorization);
                        }

                        scheduleIdle(traceId);
                        flushResponseWindow(traceId, 0);
                    }
                }
            }

            private void doEncodeEventComment(
                long traceId,
                long authorization)
            {
                commentPending = true;

                flushEventComment(traceId, authorization);
            }

            private void flushEventComment(
                long traceId,
                long authorization)
            {
                final OctetsFW payload = commentPending ? encodeEventComment() : null;
                final int length = payload != null ? payload.sizeof() : 0;
                final int framing = http2FramePadding(length, remoteSettings.maxFrameSize);

                if (payload != null &&
                    remoteBudget >= length &&
                    remoteSharedBudget >= length &&
                    claimReply(traceId, length + framing + replyPad))
                {
                    commentPending = false;
                    remoteBudget -= length;
                    remoteSharedBudget -= length;
                    responseContentObserved += length;
                    responseSharedBudget -= length;

                    doEncodeData(traceId, authorization, COMPLETE, Http2Server.this.budgetId, length, streamId, payload, false);

                    lastEventAt = clock.millis();
                }
            }

            private void scheduleIdle(
                long traceId)
            {
                final int idleTime = config.sseMaximumIdleTime();

                if (idleTime > 0)
                {
                    idleId = signaler.signalAt(lastEventAt + SECONDS.toMillis(idleTime),
                        originId, routedId, replyId, traceId, IDLE_SIGNAL, streamId);
                }
            }

            private void onResponseIdle(
                long traceId)
            {
                idleId = NO_CANCEL_ID;

                if (!StreamState.replyClosed(state))
                {
                    if (clock.millis() - lastEventAt >= SECONDS.toMillis(config.sseMaximumIdleTime()))
                    {
                        doEncodeEventComment(traceId, authorization);
                    }

                    scheduleIdle(traceId);
                }
            }

            private void onResponseData(
                DataFW data)
            {
                final long sequence = data.sequence();
                final long acknowledge = data.acknowledge();
                final long traceId = data.traceId();
                final long authorization = data.authorization();
                final long budgetId = data.budgetId();
                final int reserved = data.reserved();

                assert acknowledge <= sequence;
                assert sequence >= responseSeq;
                assert acknowledge <= responseAck;
                assert budgetId == Http2Server.this.budgetId;

                if (HttpConfiguration.DEBUG_HTTP2_BUDGETS)
                {
                    System.out.format("[%d] [onResponseData] [0x%016x] [0x%016x] responseSharedBudget %d - %d => %d\n",
                            System.nanoTime(), traceId, budgetId,
                            responseSharedBudget, reserved, responseSharedBudget - reserved);
                }

                responseSeq = sequence + reserved;

                assert responseAck <= responseSeq;
                responseSharedBudget -= reserved;

                assert responseSharedBudget >= 0;

                if (responseSeq > responseAck + responseMax)
                {
                    doResponseReset(traceId);
                    doNetworkAbort(traceId, authorization);
                }
                else
                {
                    if (permit != null)
                    {
                        permit.transferred(data.length());
                    }

                    final int flags = data.flags();
                    final OctetsFW dataPayload =
                        validateEvent(eventModel, routedId, traceId, authorization, flags, data.payload());
                    final OctetsFW payload =
                        eventFraming ? encodeEvent(flags, dataPayload, data.extension(), eventSpace) : dataPayload;

                    if (dataPayload == null && data.payload() != null)
                    {
                        doRequestAbortIfNecessary(traceId);
                        doResponseReset(traceId);
                        doEncodeRstStream(traceId, streamId, Http2ErrorCode.INTERNAL_ERROR);
                    }
                    else if (payload != null)
                    {
                        final int length = payload.sizeof();

                        if (HttpConfiguration.DEBUG_HTTP2_BUDGETS)
                        {
                            System.out.format("[%d] [onResponseData] [0x%016x] [0x%016x] remoteBudget %d - %d => %d \n",
                                System.nanoTime(), traceId, budgetId, remoteBudget, length, remoteBudget - length);

                            System.out.format("[%d] [onResponseData] [0x%016x] [0x%016x] remoteSharedBudget %d - %d => %d \n",
                                System.nanoTime(), traceId, budgetId, remoteSharedBudget, length, remoteSharedBudget - length);
                        }

                        remoteBudget -= length;
                        remoteSharedBudget -= length;
                        responseContentObserved += length;

                        final boolean endResponse = responseContentLength == responseContentObserved;

                        doEncodeData(traceId, authorization, flags, budgetId, reserved, streamId, payload,
                            endResponse);

                        final int remotePaddableMax = Math.min(remoteBudget, bufferPool.slotCapacity());
                        final int remotePadding = http2FramePadding(remotePaddableMax, remoteSettings.maxFrameSize);
                        final int responsePadding = replyPad + remotePadding + (eventFraming ? EVENT_PADDING_MAX : 0);

                        final int responseWin = responseMax - (int)(responseSeq - responseAck);
                        final int minimumClaim = 1024;
                        final int responseCreditMin = (responseWin <= responsePadding + minimumClaim) ? 0 : remoteBudget >> 1;

                        flushResponseWindow(traceId, responseCreditMin);
                    }
                }
            }

            private void onResponseFlush(
                FlushFW flush)
            {
                final long sequence = flush.sequence();
                final long acknowledge = flush.acknowledge();
                final long traceId = flush.traceId();

                assert acknowledge <= sequence;
                assert sequence >= responseSeq;
                assert acknowledge <= responseAck;

                responseSeq = sequence;

                assert replyAck <= replySeq;

                if (responseSeq > responseAck + responseMax)
                {
                    doResponseReset(traceId);
                    doNetworkAbort(traceId, authorization);
                }

                final OctetsFW extension = flush.extension();
                final HttpFlushExFW flushEx = extension.get(flushExRO::tryWrap);

                if (flushEx != null)
                {
                    final Array32FW<HttpHeaderFW> promise = flushEx.promise();

                    doEncodePromise(traceId, flushEx.promiseId(), streamId, promise);
                }
            }

            private void onResponseEnd(
                EndFW end)
            {
                final long sequence = end.sequence();
                final int reserved = end.reserved();

                responseSeq = sequence + reserved;

                responseSharedBudget -= reserved;

                assert responseSharedBudget >= 0;

                setResponseClosed();

                if (responseContentLength != responseContentObserved)
                {
                    final HttpEndExFW endEx = end.extension().get(endExRO::tryWrap);
                    final Array32FW<HttpHeaderFW> trailers = endEx != null ? endEx.trailers() : TRAILERS_EMPTY;
                    final long traceId = end.traceId();

                    doEncodeTrailers(traceId, authorization, streamId, trailers);
                }
            }

            private void onResponseAbort(
                AbortFW abort)
            {
                setResponseClosed();

                final long traceId = abort.traceId();

                doEncodeRstStream(traceId, streamId, Http2ErrorCode.NO_ERROR);
                cleanup(traceId);
            }

            private void onResponseExpiring(
                long traceId)
            {
                final long now = clock.millis();
                final long expiresAt = guard.expiresAt(sessionId);
                if (now > expiresAt)
                {
                    doResponseReset(traceId);
                    doEncodeRstStream(traceId, streamId, Http2ErrorCode.NO_ERROR);
                    expiringId = NO_CANCEL_ID;
                }
                else if (canChallenge(requestCaps) && guard.challenge(sessionId, now))
                {
                    doResponseChallenge(traceId);
                    expiringId = signaler.signalAt(expiresAt, originId, routedId, replyId, traceId, EXPIRING_SIGNAL, streamId);
                }
                else
                {
                    final long expiringAt = guard.expiringAt(sessionId);
                    expiringId = signaler.signalAt(expiringAt, originId, routedId, replyId, traceId, EXPIRING_SIGNAL, streamId);
                }
            }

            private void doResponseReset(
                long traceId)
            {
                setResponseClosed();

                doReset(application, originId, routedId, responseId, responseSeq, responseAck, state, responseMax,
                        traceId, sessionId);
            }

            private void doResponseResetIfNecessary(
                long traceId)
            {
                if (!StreamState.replyClosed(state))
                {
                    doResponseReset(traceId);
                }
            }

            private void onResponseWindowUpdate(
                long traceId,
                long authorization,
                int size)
            {
                final long newRemoteBudget = (long) remoteBudget + size;

                if (newRemoteBudget > MAX_REMOTE_BUDGET)
                {
                    doEncodeRstStream(traceId, streamId, Http2ErrorCode.FLOW_CONTROL_ERROR);
                    cleanup(traceId);
                }
                else
                {
                    remoteBudget = (int) newRemoteBudget;

                    flushResponseWindow(traceId, 0);
                }
            }

            private void flushResponseWindow(
                long traceId,
                int responseCreditMin)
            {
                if (!StreamState.replyClosed(state))
                {
                    final int remotePaddableMax = Math.min(remoteBudget, bufferPool.slotCapacity());
                    final int remotePad = http2FramePadding(remotePaddableMax, remoteSettings.maxFrameSize);
                    final int eventPad = eventFraming ? EVENT_PADDING_MAX : 0;
                    final int responsePad = replyPad + remotePad + eventPad;
                    final int newResponseWin = remotePaddableMax;
                    final int responseWin = responseMax - (int)(responseSeq - responseAck);
                    final int responseCredit = newResponseWin - responseWin;

                    if ((responseCredit > 0 && responseCredit >= responseCreditMin || eventPad != eventPadAdvertised) &&
                        newResponseWin > responsePad)
                    {
                        eventPadAdvertised = eventPad;

                        final int responseNoAck = (int)(responseSeq - responseAck);
                        final int responseAcked = Math.max(Math.min(responseNoAck, responseCredit), 0);

                        responseAck += responseAcked;
                        assert responseAck <= responseSeq;

                        responseMax = newResponseWin + (int)(responseSeq - responseAck);
                        assert responseMax >= 0;

                        doWindow(application, originId, routedId, responseId, responseSeq, responseAck, state, responseMax,
                                traceId, sessionId, budgetId, responsePad, CAPABILITY_FRAMING_MASK);
                    }
                }
            }

            private void doResponseChallenge(
                long traceId)
            {
                final HttpChallengeExFW httpChallengeEx = challengeExRW
                        .wrap(extBuffer, 0, extBuffer.capacity())
                        .typeId(httpTypeId)
                        .headersItem(h -> h.name(HEADER_NAME_METHOD).value(CHALLENGE_RESPONSE_METHOD))
                        .headersItem(h -> h.name(HEADER_NAME_CONTENT_TYPE).value(CHALLENGE_RESPONSE_CONTENT_TYPE))
                        .build();

                doChallenge(application, originId, routedId, responseId, responseSeq, responseAck, state, responseMax,
                        traceId, sessionId, httpChallengeEx);
            }

            private void setResponseClosed()
            {
                assert !StreamState.replyClosed(state);

                state = StreamState.closeReply(state);
                removeStreamIfNecessary();
                deauthorizeIfNecessary();
                cleanupExpiringIfNecessary();
            }

            private void removeStreamIfNecessary()
            {
                if (StreamState.closed(state))
                {
                    if (permit != null)
                    {
                        permit.release();
                        permit = null;
                    }
                    streams.remove(streamId);
                    streamsActive[streamId & 0x01]--;
                }
            }

            private void cleanupExpiringIfNecessary()
            {
                if (expiringId != NO_CANCEL_ID)
                {
                    signaler.cancel(expiringId);
                    expiringId = NO_CANCEL_ID;
                }

                if (idleId != NO_CANCEL_ID)
                {
                    signaler.cancel(idleId);
                    idleId = NO_CANCEL_ID;
                }
            }

            private void cleanup(
                long traceId)
            {
                doRequestAbortIfNecessary(traceId);
                doResponseResetIfNecessary(traceId);
            }
        }
    }

    private final class Http2HeadersDecoder
    {
        private HpackContext context;
        private int headerTableSize;
        private boolean pseudoHeaders;
        private MutableBoolean expectDynamicTableSizeUpdate;

        private final Consumer<HpackHeaderFieldFW> decodeHeader;
        private final Consumer<HpackHeaderFieldFW> decodeTrailer;
        private int method;
        private int scheme;
        private int path;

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
                            .andThen(this::validatePseudoHeaders)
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

            // All HTTP/2 requests MUST include exactly one valid value for the
            // ":method", ":scheme", and ":path" pseudo-header fields, unless it is
            // a CONNECT request (Section 8.3).  An HTTP request that omits
            // mandatory pseudo-header fields is malformed
            if (!error() && (method != 1 || scheme != 1 || path != 1))
            {
                streamError = Http2ErrorCode.PROTOCOL_ERROR;
            }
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
            this.pseudoHeaders = true;
            this.method = 0;
            this.scheme = 0;
            this.path = 0;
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

        private void validatePseudoHeaders(
            DirectBufferEx name,
            DirectBufferEx value)
        {
            if (!error())
            {
                if (name.capacity() > 0 && name.getByte(0) == ':')
                {
                    // All pseudo-header fields MUST appear in the header block before regular header fields
                    if (!pseudoHeaders)
                    {
                        streamError = Http2ErrorCode.PROTOCOL_ERROR;
                        return;
                    }
                    // request pseudo-header fields MUST be one of :authority, :method, :path, :scheme,
                    int index = context.index(name);
                    switch (index)
                    {
                    case 1:             // :authority
                        if (!HttpUtil.isTargetValid(value))
                        {
                            streamError = Http2ErrorCode.PROTOCOL_ERROR;
                        }
                        break;
                    case 2:             // :method
                        method++;
                        if (!HttpUtil.isTokenValid(value))
                        {
                            streamError = Http2ErrorCode.PROTOCOL_ERROR;
                        }
                        break;
                    case 4:             // :path
                        if (value.capacity() > 0)       // :path MUST not be empty
                        {
                            path++;
                            if (!HttpUtil.isPathValid(value))
                            {
                                httpErrorHeader = headers400;
                            }
                        }
                        break;
                    case 6:             // :scheme
                        scheme++;
                        if (!HttpUtil.isSchemeValid(value))
                        {
                            streamError = Http2ErrorCode.PROTOCOL_ERROR;
                        }
                        break;
                    default:
                        streamError = Http2ErrorCode.PROTOCOL_ERROR;
                        return;
                    }
                }
                else
                {
                    pseudoHeaders = false;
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
                collectHeaders(name, value);
            }
        }

        private void connectionHeaders(
            DirectBufferEx name,
            DirectBufferEx value)
        {
            if (!error() &&
                (name.equals(CONNECTION) ||
                 name.equals(KEEP_ALIVE) ||
                 name.equals(PROXY_CONNECTION) ||
                 name.equals(TRANSFER_ENCODING) ||
                 name.equals(UPGRADE)))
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
                        int length = HpackHuffman.decode(value, huffmanValueBuffer);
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
                        int length = HpackHuffman.decode(name, huffmanNameBuffer);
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
                        int length = HpackHuffman.decode(value, huffmanValueBuffer);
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

    private final class Http2HeadersEncoder
    {
        private HpackContext context;

        private boolean status;
        private boolean serverHeader;
        private final List<String> connectionHeaders = new ArrayList<>();

        private final Consumer<HttpHeaderFW> search = ((Consumer<HttpHeaderFW>) this::status)
                .andThen(this::serverHeader)
                .andThen(this::connectionHeaders);

        private final Consumer<HttpHeaderFW> encodeAll = this::encodeAll;
        private final Consumer<HttpHeaderFW> encodeIncluded = this::encodeIncluded;
        private final Consumer<HpackHeaderFieldFW.Builder> encodeCurrent = this::encodeCurrent;
        private final Consumer<HpackLiteralHeaderFieldFW.Builder> encodeCurrentLiteral = this::encodeCurrentLiteral;

        private HpackHeaderBlockFW.Builder block;
        private HttpHeaderFW encoding;
        private DirectBufferEx literalName;
        private DirectBufferEx literalValue;

        void encodePromise(
            HpackContext encodeContext,
            Array32FW<HttpHeaderFW> headers,
            HpackHeaderBlockFW.Builder headerBlock)
        {
            reset(encodeContext);
            block = headerBlock;
            headers.forEach(encodeAll);
        }

        void encodeHeaders(
            HpackContext encodeContext,
            HttpAccessControlConfig access,
            HttpAccessControlResolver accessResolver,
            HttpPolicyConfig policy,
            String origin,
            Array32FW<HttpHeaderFW> headers,
            HpackHeaderBlockFW.Builder headerBlock)
        {
            reset(encodeContext);

            headers.forEach(search);

            if (!status)
            {
                headerBlock.header(b -> b.indexed(8));
            }

            block = headerBlock;
            headers.forEach(encodeIncluded);

            // add configured Server header if there is no Server header in response
            if (config.serverHeader() != null && !serverHeader)
            {
                String16FW server = config.serverHeader();
                headerBlock.header(b -> b.literal(l -> l.type(WITHOUT_INDEXING).name(54).value(server.value())));
            }

            final HttpHeaderFW allowCrossOrigin = headers.matchFirst(h ->
                HEADER_ACCESS_CONTROL_ALLOW_ORIGIN.equals(h.name()));

            if (allowCrossOrigin == null && access != null)
            {
                HttpHeaderFW allowOrigin = accessResolver.allowOriginHeader(policy, origin);

                if (allowOrigin != null)
                {
                    headerBlock.header(b -> encodeHeader(allowOrigin, b));
                }

                HttpHeaderFW allowCredentials = accessResolver.allowCredentialsHeader();
                if (allowCredentials != null)
                {
                    headerBlock.header(b -> encodeHeader(allowCredentials, b));
                }

                if (access.exposeHeadersExplicit())
                {
                    headers.forEach(h ->
                    {
                        final String name = h.name().asString();
                        if (includeHeader(h) && access.exposeHeader(name))
                        {
                            // TODO: combine header name list into single comma-separated value
                            headerBlock.header(b -> b.literal(HEADER_NAME_ACCESS_CONTROL_EXPOSE_HEADERS, name));
                        }
                    });
                }
                else if (access.exposeHeaders())
                {
                    if (headers.anyMatch(h -> access.exposeHeader(h.name().asString())))
                    {
                        headerBlock.header(b -> encodeHeader(HEADER_ACCESS_CONTROL_EXPOSE_HEADERS_WILDCARD, b));
                    }
                }

                if (allowOrigin != null &&
                    !allowOrigin.equals(HEADER_ACCESS_CONTROL_ALLOW_ORIGIN_WILDCARD))
                {
                    headerBlock.header(b -> encodeHeader(HEADER_VARY_ORIGIN, b));
                }
            }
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

        private void reset(HpackContext encodeContext)
        {
            context = encodeContext;
            status = false;
            serverHeader = false;
            connectionHeaders.clear();
        }

        private void status(
            HttpHeaderFW header)
        {
            status |= header.name().value().equals(context.nameBuffer(8));
        }

        // Checks if response has server header
        private void serverHeader(
            HttpHeaderFW header)
        {
            serverHeader |= header.name().value().equals(context.nameBuffer(54));
        }

        private void connectionHeaders(
            HttpHeaderFW header)
        {
            final String8FW name = header.name();

            if (name.value().equals(CONNECTION))
            {
                final String16FW value = header.value();
                final String[] headerValues = value.asString().split(",");
                for (String headerValue : headerValues)
                {
                    connectionHeaders.add(headerValue.trim());
                }
            }
        }

        private boolean includeHeader(
            HttpHeaderFW header)
        {
            final String8FW name = header.name();
            final DirectBufferEx nameBuffer = name.value();

            // Excluding 8.1.2.1 pseudo-header fields
            if (nameBuffer.equals(context.nameBuffer(1)) ||      // :authority
                nameBuffer.equals(context.nameBuffer(2)) ||      // :method
                nameBuffer.equals(context.nameBuffer(4)) ||      // :path
                nameBuffer.equals(context.nameBuffer(6)))        // :scheme
            {
                return false;
            }

            // Excluding 8.1.2.2 connection-specific header fields
            if (nameBuffer.equals(context.nameBuffer(57)) ||     // transfer-encoding
                nameBuffer.equals(CONNECTION) ||                 // connection
                nameBuffer.equals(KEEP_ALIVE) ||                 // keep-alive
                nameBuffer.equals(PROXY_CONNECTION) ||           // proxy-connection
                nameBuffer.equals(UPGRADE))                      // upgrade
            {
                return false;
            }

            // Excluding header if nominated by connection header field
            if (!connectionHeaders.isEmpty() && connectionHeaders.contains(name.asString()))
            {
                return false;
            }

            return true;
        }

        private void encodeAll(
            HttpHeaderFW header)
        {
            encoding = header;
            block.header(encodeCurrent);
        }

        private void encodeIncluded(
            HttpHeaderFW header)
        {
            if (includeHeader(header))
            {
                encoding = header;
                block.header(encodeCurrent);
            }
        }

        private void encodeCurrent(
            HpackHeaderFieldFW.Builder builder)
        {
            encodeHeader(encoding, builder);
        }

        private void encodeCurrentLiteral(
            HpackLiteralHeaderFieldFW.Builder builder)
        {
            encodeLiteral(builder, context, literalName, literalValue);
        }

        private void encodeHeader(
            HttpHeaderFW header,
            HpackHeaderFieldFW.Builder builder)
        {
            final String8FW name = header.name();
            final String16FW value = header.value();

            final int index = context.index(name.value(), value.value());
            if (index != -1)
            {
                builder.indexed(index);
            }
            else
            {
                literalName = name.value();
                literalValue = value.value();
                builder.literal(encodeCurrentLiteral);
            }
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

    private static Array32FW<HttpHeaderFW> initHeaders(
        HttpConfiguration config,
        String16FW status)
    {
        final Array32FW.Builder<HttpHeaderFW.Builder, HttpHeaderFW> builder =
            new Array32FW.Builder<>(new HttpHeaderFW.Builder(), new HttpHeaderFW())
                .wrap(new UnsafeBufferEx(new byte[64]), 0, 64)
                .item(h -> h.name(HEADER_STATUS).value(status));

        final String16FW server = config.serverHeader();
        if (server != null)
        {
            builder.item(h -> h.name(HEADER_SERVER).value(server));
        }

        return builder.build();
    }

    private boolean isResponseValid(
        Array32FW<HttpHeaderFW> headers)
    {
        final HttpHeaderFW status = headers.matchFirst(h -> HEADER_STATUS.equals(h.name()));
        return (status == null || HttpUtil.isStatusValid(status.value().value())) &&
            headers.matchFirst(invalidResponseField) == null;
    }

    private boolean isResponseFieldInvalid(
        HttpHeaderFW header)
    {
        final DirectBufferEx name = header.name().value();
        final boolean pseudo = name.capacity() > 0 && name.getByte(0) == COLON_BYTE;

        return !pseudo && !(HttpUtil.isTokenValid(name) && HttpUtil.isLineSafe(header.value().value())) ||
            HEADER_CONTENT_LENGTH.equals(header.name()) && HttpUtil.parseLength(header.value().value(), Integer.MAX_VALUE) == -1L;
    }

    private static Array32FW<HttpHeaderFW> initHeadersEmpty(
            HttpConfiguration config,
            String16FW status)
    {
        final Array32FW.Builder<HttpHeaderFW.Builder, HttpHeaderFW> builder =
                new Array32FW.Builder<>(new HttpHeaderFW.Builder(), new HttpHeaderFW())
                        .wrap(new UnsafeBufferEx(new byte[64]), 0, 64)
                        .item(h -> h.name(HEADER_STATUS).value(status));
        builder.item(h -> h.name(HEADER_CONTENT_LENGTH).value("0"));

        final String16FW server = config.serverHeader();
        if (server != null)
        {
            builder.item(h -> h.name(HEADER_SERVER).value(server));
        }

        return builder.build();
    }

    private static DirectBufferEx initResponse(
        HttpConfiguration config,
        int status,
        String reason)
    {
        final String16FW serverHeader = config.serverHeader();
        return serverHeader != null
            ? initResponse(status, reason, serverHeader.asString())
            : initResponse(status, reason);
    }

    private static DirectBufferEx initResponse(
        int status,
        String reason)
    {
        return new UnsafeBufferEx(String.format("HTTP/1.1 %d %s\r\n" +
                                              "Connection: close\r\n" +
                                              "\r\n",
                                              status, reason).getBytes(UTF_8));
    }

    private static DirectBufferEx initResponse(
        int status,
        String reason,
        String server)
    {
        return new UnsafeBufferEx(String.format("HTTP/1.1 %d %s\r\n" +
                                              "Server: %s\r\n" +
                                              "Connection: close\r\n" +
                                              "\r\n",
                                              status, reason, server).getBytes(UTF_8));
    }

    private boolean isCorsPreflightRequest(
        Map<String, String> headers)
    {
        return Objects.equals(headers.get(HEADER_NAME_METHOD), METHOD_NAME_OPTIONS) &&
               headers.containsKey(HEADER_NAME_ORIGIN) &&
               (headers.containsKey(HEADER_NAME_ACCESS_CONTROL_REQUEST_METHOD) ||
                headers.containsKey(HEADER_NAME_ACCESS_CONTROL_REQUEST_HEADERS));
    }

    private Array32FW<HttpHeaderFW> translateAltSvc(
        Array32FW<HttpHeaderFW> headers,
        byte[] alpnBytes)
    {
        if (!headers.anyMatch(HttpServerFactory::isAltSvcPlaceholder))
        {
            return headers;
        }

        final Array32FW.Builder<HttpHeaderFW.Builder, HttpHeaderFW> builder =
            altSvcHeadersRW.wrap(altSvcHeadersBuffer, 0, altSvcHeadersBuffer.capacity());

        headers.forEach(h ->
        {
            if (isAltSvcPlaceholder(h))
            {
                final DirectBufferEx original = h.value().value();
                final int suffixOffset = ALT_SVC_PLACEHOLDER_BYTES.length - 1;
                final int suffixLength = original.capacity() - suffixOffset;
                final int newLength = alpnBytes.length + suffixLength;
                altSvcRawBuffer.putBytes(0, alpnBytes);
                altSvcRawBuffer.putBytes(alpnBytes.length, original, suffixOffset, suffixLength);
                final String16FW translatedValue = altSvcValueRW
                    .wrap(altSvcValueBuffer, 0, altSvcValueBuffer.capacity())
                    .set(altSvcRawBuffer, 0, newLength)
                    .build();
                builder.item(item -> item.name(HEADER_ALT_SVC).value(translatedValue));
            }
            else
            {
                builder.item(item -> item.name(h.name()).value(h.value()));
            }
        });

        return builder.build();
    }

    private static boolean isAltSvcPlaceholder(
        HttpHeaderFW header)
    {
        if (!HEADER_ALT_SVC.equals(header.name()))
        {
            return false;
        }
        final DirectBufferEx value = header.value().value();
        if (value == null || value.capacity() < ALT_SVC_PLACEHOLDER_BYTES.length)
        {
            return false;
        }
        for (int i = 0; i < ALT_SVC_PLACEHOLDER_BYTES.length; i++)
        {
            if (value.getByte(i) != ALT_SVC_PLACEHOLDER_BYTES[i])
            {
                return false;
            }
        }
        return true;
    }

    private URI createTargetURI(
        String target)
    {
        URI targetURI = null;
        try
        {
            targetURI = URI.create(target);
        }
        catch (IllegalArgumentException e)
        {
            //Detect invalid chars
        }

        return targetURI;
    }

    private GuardHandler resolveGuard(
        HttpBindingConfig binding)
    {
        GuardHandler guard = null;

        if (binding.options != null &&
            binding.options.authorization != null)
        {
            long guardId = binding.resolveId.applyAsLong(binding.options.authorization.name);
            guard = supplyGuard.apply(guardId);
        }

        return guard;
    }

    private long expireIfNecessary(
        GuardHandler guard,
        long sessionId,
        long originId,
        long routedId,
        long streamId,
        long traceId,
        int contextId)
    {
        long expiringId = NO_CANCEL_ID;
        if ((sessionId & MASK_AUTHORIZED) != 0)
        {
            final long expiringAt = guard.expiringAt(sessionId);
            if (expiringAt != EXPIRES_NEVER)
            {
                expiringId = signaler.signalAt(expiringAt, originId, routedId, streamId, traceId,
                    EXPIRING_SIGNAL, contextId);
            }
        }

        return expiringId;
    }

    private static boolean canChallenge(
        int capabilities)
    {
        return (capabilities & CAPABILITY_CHALLENGE_MASK) != 0;
    }

    private static boolean isEventStream(
        Array32FW<HttpHeaderFW> headers)
    {
        final HttpHeaderFW contentType = headers.matchFirst(h -> HEADER_CONTENT_TYPE.equals(h.name()));
        final DirectBufferEx value = contentType != null ? contentType.value().value() : null;

        boolean eventStream = value != null && value.capacity() >= CONTENT_TYPE_EVENT_STREAM.length;

        for (int i = 0; eventStream && i < CONTENT_TYPE_EVENT_STREAM.length; i++)
        {
            eventStream = value.getByte(i) == CONTENT_TYPE_EVENT_STREAM[i];
        }

        return eventStream;
    }

    private static boolean isEventStreamSpace(
        Array32FW<HttpHeaderFW> headers)
    {
        final HttpHeaderFW contentType = headers.matchFirst(h -> HEADER_CONTENT_TYPE.equals(h.name()));

        return contentType != null && indexOfEventStreamSpace(contentType.value().value()) != -1;
    }

    private Array32FW<HttpHeaderFW> withoutEventStreamSpace(
        Array32FW<HttpHeaderFW> headers)
    {
        final Array32FW.Builder<HttpHeaderFW.Builder, HttpHeaderFW> builder =
            eventStreamHeadersRW.wrap(eventStreamHeadersBuffer, 0, eventStreamHeadersBuffer.capacity());

        headers.forEach(h ->
        {
            final DirectBufferEx value = h.value().value();
            final int spaceAt = HEADER_CONTENT_TYPE.equals(h.name()) ? indexOfEventStreamSpace(value) : -1;

            if (spaceAt != -1)
            {
                final int spaceEnd = indexOfContentTypeParameterEnd(value, spaceAt + 1);
                final int remaining = value.capacity() - spaceEnd;

                eventStreamRawBuffer.putBytes(0, value, 0, spaceAt);
                eventStreamRawBuffer.putBytes(spaceAt, value, spaceEnd, remaining);

                final String16FW stripped = eventStreamValueRW
                    .wrap(eventStreamValueBuffer, 0, eventStreamValueBuffer.capacity())
                    .set(eventStreamRawBuffer, 0, spaceAt + remaining)
                    .build();

                builder.item(item -> item.name(h.name()).value(stripped));
            }
            else
            {
                builder.item(item -> item.name(h.name()).value(h.value()));
            }
        });

        return builder.build();
    }

    private static int indexOfEventStreamSpace(
        DirectBufferEx contentType)
    {
        int spaceAt = -1;

        if (contentType != null)
        {
            int parameterAt = indexOfContentTypeParameter(contentType, CONTENT_TYPE_EVENT_STREAM.length);

            while (spaceAt == -1 && parameterAt != -1)
            {
                final int parameterEnd = indexOfContentTypeParameterEnd(contentType, parameterAt + 1);

                if (isContentTypeParameterSpace(contentType, parameterAt + 1, parameterEnd))
                {
                    spaceAt = parameterAt;
                }

                parameterAt = parameterEnd < contentType.capacity() ? parameterEnd : -1;
            }
        }

        return spaceAt;
    }

    private static int indexOfContentTypeParameter(
        DirectBufferEx contentType,
        int offset)
    {
        int parameterAt = offset;

        while (parameterAt < contentType.capacity() && contentType.getByte(parameterAt) != ';')
        {
            parameterAt++;
        }

        return parameterAt < contentType.capacity() ? parameterAt : -1;
    }

    private static int indexOfContentTypeParameterEnd(
        DirectBufferEx contentType,
        int offset)
    {
        final int parameterEnd = indexOfContentTypeParameter(contentType, offset);

        return parameterEnd != -1 ? parameterEnd : contentType.capacity();
    }

    private static boolean isContentTypeParameterSpace(
        DirectBufferEx contentType,
        int offset,
        int limit)
    {
        int start = offset;
        int end = limit;

        while (start < end && isContentTypeParameterPadding(contentType.getByte(start)))
        {
            start++;
        }

        while (end > start && isContentTypeParameterPadding(contentType.getByte(end - 1)))
        {
            end--;
        }

        boolean space = end - start == CONTENT_TYPE_PARAMETER_SPACE.length;

        for (int i = 0; space && i < CONTENT_TYPE_PARAMETER_SPACE.length; i++)
        {
            space = contentType.getByte(start + i) == CONTENT_TYPE_PARAMETER_SPACE[i];
        }

        return space;
    }

    private static boolean isContentTypeParameterPadding(
        byte ch)
    {
        return ch == ' ' || ch == '\t';
    }

    private static boolean canFrame(
        int capabilities)
    {
        return (capabilities & CAPABILITY_FRAMING_MASK) != 0;
    }

    private OctetsFW encodeEvent(
        int flags,
        OctetsFW payload,
        OctetsFW extension,
        boolean space)
    {
        DirectBufferEx id = null;
        DirectBufferEx type = null;
        DirectBufferEx retry = null;

        final HttpDataExFW dataEx = extension.sizeof() > 0 ? extension.get(dataExRO::tryWrap) : null;

        if (dataEx != null)
        {
            id = eventField(dataEx, HEADER_NAME_EVENT_ID, eventIdBuffer, eventIdView);
            type = eventField(dataEx, HEADER_NAME_EVENT_TYPE, eventTypeBuffer, eventTypeView);
            retry = eventField(dataEx, HEADER_NAME_EVENT_RETRY, eventRetryBuffer, eventRetryView);
        }

        OctetsFW encoded = null;

        if (payload != null || id != null || type != null || retry != null)
        {
            final HttpSseEventFW event = eventRW.wrap(eventBuffer, 0, eventBuffer.capacity())
                    .flags(flags)
                    .space(space)
                    .id(id)
                    .type(type)
                    .retry(retry)
                    .data(payload)
                    .build();

            encoded = eventPayloadRO.wrap(event.buffer(), event.offset(), event.limit());
        }

        return encoded;
    }

    private HttpBeginExFW transformResponseBeginEx(
        long traceId,
        long routedId,
        long authorization,
        HttpRequestType.Response response,
        HttpBeginExFW beginEx)
    {
        HttpBeginExFW result = beginEx;

        if (response.headers != null && !response.headers.isEmpty())
        {
            final HttpBeginExFW.Builder builder = modelBeginExRW
                .wrap(modelBeginExBuffer, 0, modelBeginExBuffer.capacity())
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
                        final int produced = model.transform(traceId, routedId, authorization, value.value(), 0, value.length());

                        if (produced < 0)
                        {
                            modelValid.value = false;
                        }
                        else
                        {
                            builder.headersItem(item -> item.name(name).value(model.buffer(), 0, produced));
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

    private OctetsFW validateEvent(
        HttpModel model,
        long routedId,
        long traceId,
        long authorization,
        int flags,
        OctetsFW payload)
    {
        OctetsFW validated = payload;

        if (model != HttpModel.NONE && payload != null)
        {
            final int consumed = model.transform(traceId, routedId, authorization, flags,
                payload.buffer(), payload.offset(), payload.limit(), modelBuffer.capacity());

            validated = consumed >= 0 ? eventModelRO.wrap(model.buffer(), 0, model.produced()) : null;
        }

        return validated;
    }

    private static boolean isModelBuffered(
        OctetsFW payload,
        OctetsFW validated)
    {
        return payload != null && payload.sizeof() > 0 && validated != null && validated.sizeof() == 0;
    }

    private OctetsFW encodeEventComment()
    {
        final HttpSseEventFW event = eventRW.wrap(eventBuffer, 0, eventBuffer.capacity())
                .flags(COMPLETE)
                .comment(EMPTY_BUFFER)
                .build();

        return eventPayloadRO.wrap(event.buffer(), event.offset(), event.limit());
    }

    private static DirectBufferEx eventField(
        HttpDataExFW dataEx,
        String8FW name,
        MutableDirectBufferEx scratch,
        UnsafeBufferEx view)
    {
        final HttpHeaderFW header = dataEx.headers().matchFirst(h -> name.equals(h.name()));

        DirectBufferEx field = null;

        if (header != null)
        {
            final DirectBufferEx value = header.value().value();
            final int length = value != null ? Math.min(value.capacity(), scratch.capacity()) : 0;

            if (length > 0)
            {
                value.getBytes(0, scratch, 0, length);
            }

            view.wrap(scratch, 0, length);
            field = view;
        }

        return field;
    }
}
