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
package io.aklivity.zilla.runtime.binding.mcp.internal.bench;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.util.Arrays;

import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.McpBeginExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

final class McpBenchMessages
{
    static final String NET_SESSION_ID = "5ca1ab1e-c0de-4a11-b0a7-000100000000";
    // the application session id embeds the affinity that pins request streams to a worker; an index beyond
    // the single engine worker routes them to the external application peer
    static final String APP_SESSION_ID = "5ca1ab1e-c0de-4a11-5e55-000100000001";
    static final int SMALL_LENGTH = 64;
    static final int LARGE_LENGTH = 10_000;
    static final String INITIALIZE =
        "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{\"protocolVersion\":\"2025-11-25\"," +
        "\"capabilities\":{},\"clientInfo\":{\"name\":\"bench\",\"version\":\"1.0\"}}}";
    static final String INITIALIZED = "{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}";

    private McpBenchMessages()
    {
    }

    static int length(
        String payload)
    {
        return "small".equals(payload) ? SMALL_LENGTH : LARGE_LENGTH;
    }

    static byte[] lifecycleBeginEx(
        int mcpTypeId)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[256]);
        final McpBeginExFW beginEx = new McpBeginExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(mcpTypeId)
            .lifecycle(l -> l.sessionId(APP_SESSION_ID))
            .build();

        return Arrays.copyOf(buffer.byteArray(), beginEx.sizeof());
    }

    static byte[] requestBeginEx(
        int httpTypeId,
        String sessionId,
        int contentLength)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);
        final HttpBeginExFW.Builder builder = new HttpBeginExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(httpTypeId)
            .headersItem(h -> h.name(":method").value("POST"))
            .headersItem(h -> h.name(":scheme").value("http"))
            .headersItem(h -> h.name(":authority").value("localhost:8080"))
            .headersItem(h -> h.name(":path").value("/mcp"))
            .headersItem(h -> h.name("content-type").value("application/json"))
            .headersItem(h -> h.name("accept").value("application/json, text/event-stream"))
            .headersItem(h -> h.name("mcp-protocol-version").value("2025-11-25"));

        if (sessionId != null)
        {
            builder.headersItem(h -> h.name("mcp-session-id").value(sessionId));
        }

        if (contentLength >= 0)
        {
            builder.headersItem(h -> h.name("content-length").value(Integer.toString(contentLength)));
        }

        final HttpBeginExFW beginEx = builder.build();

        return Arrays.copyOf(buffer.byteArray(), beginEx.sizeof());
    }

    static byte[] shutdownBeginEx(
        int httpTypeId)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);
        final HttpBeginExFW beginEx = new HttpBeginExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(httpTypeId)
            .headersItem(h -> h.name(":method").value("DELETE"))
            .headersItem(h -> h.name(":scheme").value("http"))
            .headersItem(h -> h.name(":authority").value("localhost:8080"))
            .headersItem(h -> h.name(":path").value("/mcp"))
            .headersItem(h -> h.name("mcp-protocol-version").value("2025-11-25"))
            .headersItem(h -> h.name("mcp-session-id").value(NET_SESSION_ID))
            .build();

        return Arrays.copyOf(buffer.byteArray(), beginEx.sizeof());
    }

    static byte[] requestBody(
        boolean tools,
        int length)
    {
        final String text = "x".repeat(length);

        return (tools
            ? "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{\"name\":\"get_weather\"," +
                "\"arguments\":{\"location\":\"%s\"}}}".formatted(text)
            : "{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"resources/read\"," +
                "\"params\":{\"uri\":\"file:///data/readme.txt\"}}")
            .getBytes(UTF_8);
    }

    static byte[] resultBody(
        boolean tools,
        int length)
    {
        final String text = "y".repeat(length);

        return (tools
            ? "{\"content\":[{\"type\":\"text\",\"text\":\"%s\"}],\"isError\":false}"
            : "{\"contents\":[{\"uri\":\"file:///data/readme.txt\",\"mimeType\":\"text/plain\",\"text\":\"%s\"}]}")
            .formatted(text).getBytes(UTF_8);
    }
}
