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
package io.aklivity.zilla.runtime.binding.mcp.http.internal.bench;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.util.Arrays;

import io.aklivity.zilla.runtime.binding.mcp.http.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.binding.mcp.http.internal.types.stream.McpBeginExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.test.Responder.Response;

final class McpHttpBenchMessages
{
    static final String SESSION_ID_PREFIX = "5ca1ab1e-c0de-4a11-5e55-";
    static final String TOOLS_CONFIGURATION = "io/aklivity/zilla/specs/binding/mcp/http/config/client.yaml";
    static final String DISCOVERY_CONFIGURATION = "io/aklivity/zilla/specs/binding/mcp/http/config/client.discovery.yaml";

    private static final int SMALL_LENGTH = 64;
    private static final int LARGE_LENGTH = 10_000;
    private static final String ORDER_URI = "order://12345";

    private McpHttpBenchMessages()
    {
    }

    static String configuration(
        String operation)
    {
        return "toolsList".equals(operation) ? DISCOVERY_CONFIGURATION : TOOLS_CONFIGURATION;
    }

    static int length(
        String payload)
    {
        return "small".equals(payload) ? SMALL_LENGTH : LARGE_LENGTH;
    }

    static byte[] beginEx(
        String operation,
        int mcpTypeId,
        String sessionId,
        int contentLength)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[512]);
        final McpBeginExFW.Builder builder = new McpBeginExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(mcpTypeId);

        final McpBeginExFW beginEx;

        switch (operation)
        {
        case "toolsList":
            beginEx = builder.toolsList(t -> t.sessionId(sessionId)).build();
            break;
        case "toolsCall":
            beginEx = builder.toolsCall(t -> t.sessionId(sessionId).name("create_pr").contentLength(contentLength)).build();
            break;
        case "resourcesRead":
            beginEx = builder.resourcesRead(r -> r.sessionId(sessionId).uri(ORDER_URI).contentLength(contentLength)).build();
            break;
        default:
            beginEx = builder.lifecycle(l -> l.sessionId(sessionId)).build();
            break;
        }

        return Arrays.copyOf(buffer.byteArray(), beginEx.sizeof());
    }

    static byte[] requestBody(
        String operation,
        String payload)
    {
        final String body;

        switch (operation)
        {
        case "toolsCall":
            body = "{\"name\":\"create_pr\",\"arguments\":{\"owner\":\"acme\",\"repo\":\"widget\",\"title\":\"Add feature\"," +
                "\"head\":\"feature\",\"base\":\"main\"" +
                ("small".equals(payload) ? "" : ",\"body\":\"" + "x".repeat(LARGE_LENGTH) + "\"") + "}}";
            break;
        case "resourcesRead":
            body = "{\"uri\":\"" + ORDER_URI + "\"}";
            break;
        default:
            body = null;
            break;
        }

        return body != null ? body.getBytes(UTF_8) : null;
    }

    static Response peerResponse(
        String operation,
        String payload,
        int httpTypeId)
    {
        final Response response;

        switch (operation)
        {
        case "toolsCall":
            response = response(httpBeginEx(httpTypeId, "201"),
                "{\"number\":42,\"html_url\":\"https://github.com/acme/widget/pull/42\",\"state\":\"open\"," +
                "\"title\":\"Add feature\",\"body\":\"please review\",\"draft\":false,\"merged\":false," +
                "\"user\":{\"login\":\"acme-bot\"}}");
            break;
        case "resourcesRead":
            response = response(httpBeginEx(httpTypeId, "200"),
                "{\"id\":\"12345\",\"status\":\"" + status(payload) + "\",\"total\":42.5," +
                "\"customer\":\"acme\",\"createdAt\":\"2026-01-01\"}");
            break;
        default:
            response = Response.EMPTY;
            break;
        }

        return response;
    }

    private static Response response(
        byte[] beginEx,
        String body)
    {
        return new Response(beginEx, new byte[][] { new byte[0] }, new byte[][] { body.getBytes(UTF_8) }, new byte[0], 0);
    }

    static String expectedReply(
        String operation,
        String payload)
    {
        final String reply;

        switch (operation)
        {
        case "toolsList":
            reply = "{\"tools\":[{\"name\":\"get_item\",\"description\":\"Get an item\"," +
                "\"inputSchema\":{\"type\":\"object\",\"properties\":{\"id\":{\"type\":\"string\"}}}}]}";
            break;
        case "toolsCall":
            reply = "{\"structuredContent\":{\"number\":42,\"html_url\":\"https://github.com/acme/widget/pull/42\"," +
                "\"state\":\"open\",\"title\":\"Add feature\"}," +
                "\"content\":[{\"type\":\"text\",\"text\":\"Created pull request #42\"}],\"isError\":false}";
            break;
        case "resourcesRead":
            reply = "{\"contents\":[{\"uri\":\"" + ORDER_URI + "\",\"mimeType\":\"application/json\"," +
                "\"text\":\"{\\\"id\\\":\\\"12345\\\",\\\"status\\\":\\\"" + status(payload) +
                "\\\",\\\"total\\\":42.5}\"}]}";
            break;
        default:
            reply = "";
            break;
        }

        return reply;
    }

    private static String status(
        String payload)
    {
        return "small".equals(payload) ? "shipped" : "x".repeat(LARGE_LENGTH);
    }

    private static byte[] httpBeginEx(
        int httpTypeId,
        String status)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[512]);
        final HttpBeginExFW beginEx = new HttpBeginExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(httpTypeId)
            .headersItem(h -> h.name(":status").value(status))
            .headersItem(h -> h.name("content-type").value("application/json"))
            .build();

        return Arrays.copyOf(buffer.byteArray(), beginEx.sizeof());
    }
}
