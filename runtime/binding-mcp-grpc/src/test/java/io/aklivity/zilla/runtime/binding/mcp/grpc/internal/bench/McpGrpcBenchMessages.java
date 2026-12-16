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
package io.aklivity.zilla.runtime.binding.mcp.grpc.internal.bench;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.nio.ByteBuffer;
import java.util.Arrays;

import io.aklivity.zilla.runtime.binding.grpc.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.binding.grpc.internal.types.stream.HttpEndExFW;
import io.aklivity.zilla.runtime.binding.mcp.grpc.internal.types.stream.McpBeginExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.test.Responder.Response;

final class McpGrpcBenchMessages
{
    static final String SESSION_ID_PREFIX = "5ca1ab1e-c0de-4a11-5e55-";
    static final String CONFIGURATION = "io/aklivity/zilla/specs/binding/mcp/grpc/config/client.yaml";

    private static final int LARGE_LENGTH = 10_000;
    private static final String TOOL_NAME = "example_sql_v1_sql_service_query";
    private static final String SMALL_STATEMENT = "select 1";
    private static final String SMALL_STATUS = "ok";

    private McpGrpcBenchMessages()
    {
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
            beginEx = builder.toolsCall(t -> t.sessionId(sessionId).name(TOOL_NAME).contentLength(contentLength)).build();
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
        return "toolsCall".equals(operation)
            ? ("{\"name\":\"" + TOOL_NAME + "\",\"arguments\":{\"statement\":\"" + statement(payload) + "\"}}")
                .getBytes(UTF_8)
            : null;
    }

    static Response peerResponse(
        String operation,
        String payload,
        int httpTypeId)
    {
        return "toolsCall".equals(operation)
            ? new Response(
                httpBeginEx(httpTypeId),
                new byte[][] { new byte[0] },
                new byte[][] { grpcMessage(status(payload)) },
                httpEndEx(httpTypeId),
                0)
            : Response.EMPTY;
    }

    static String expectedReply(
        String operation,
        String payload)
    {
        final String reply;

        switch (operation)
        {
        case "toolsList":
            reply = "{\"tools\":[" + tool("query") + "," + tool("execute") + "]}";
            break;
        case "toolsCall":
            reply = "{\"content\":[{\"type\":\"text\",\"text\":\"{\\\"status\\\":\\\"" + status(payload) +
                "\\\"}\"}],\"isError\":false}";
            break;
        default:
            reply = "";
            break;
        }

        return reply;
    }

    private static String tool(
        String method)
    {
        return "{\"name\":\"example_sql_v1_sql_service_" + method + "\"," +
            "\"description\":\"example.sql.v1.SQLService/" + Character.toUpperCase(method.charAt(0)) + method.substring(1) +
            "\",\"inputSchema\":{\"type\":\"object\",\"properties\":{\"statement\":{\"type\":\"string\"}}}," +
            "\"annotations\":{\"openWorldHint\":false}}";
    }

    private static String statement(
        String payload)
    {
        return "small".equals(payload) ? SMALL_STATEMENT : "x".repeat(LARGE_LENGTH);
    }

    private static String status(
        String payload)
    {
        return "small".equals(payload) ? SMALL_STATUS : "y".repeat(LARGE_LENGTH);
    }

    private static byte[] httpBeginEx(
        int httpTypeId)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[512]);
        final HttpBeginExFW beginEx = new HttpBeginExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(httpTypeId)
            .headersItem(h -> h.name(":status").value("200"))
            .headersItem(h -> h.name("content-type").value("application/grpc"))
            .headersItem(h -> h.name("grpc-encoding").value("identity"))
            .build();

        return Arrays.copyOf(buffer.byteArray(), beginEx.sizeof());
    }

    private static byte[] httpEndEx(
        int httpTypeId)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[256]);
        final HttpEndExFW endEx = new HttpEndExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(httpTypeId)
            .trailersItem(h -> h.name("grpc-status").value("0"))
            .build();

        return Arrays.copyOf(buffer.byteArray(), endEx.sizeof());
    }

    private static byte[] grpcMessage(
        String value)
    {
        final byte[] bytes = value.getBytes(UTF_8);
        final byte[] length = varint(bytes.length);
        final int messageLength = 1 + length.length + bytes.length;
        final ByteBuffer message = ByteBuffer.allocate(5 + messageLength);

        message.put((byte) 0).putInt(messageLength).put((byte) 0x0a).put(length).put(bytes);

        return message.array();
    }

    private static byte[] varint(
        int value)
    {
        final byte[] buffer = new byte[5];

        int length = 0;
        int remaining = value;
        while (remaining >= 0x80)
        {
            buffer[length++] = (byte) (remaining & 0x7f | 0x80);
            remaining >>>= 7;
        }
        buffer[length++] = (byte) remaining;

        return Arrays.copyOf(buffer, length);
    }
}
