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

import static io.aklivity.zilla.runtime.binding.mcp.internal.McpConfigurationTest.MCP_SERVER_NAME_NAME;
import static io.aklivity.zilla.runtime.binding.mcp.internal.McpConfigurationTest.MCP_SERVER_VERSION_NAME;
import static io.aklivity.zilla.runtime.binding.mcp.internal.McpConfigurationTest.MCP_SESSION_ID_NAME;
import static io.aklivity.zilla.runtime.engine.test.EngineBench.DEFAULT_WINDOW;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;

import org.junit.Test;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.engine.test.EngineBench;
import io.aklivity.zilla.runtime.engine.test.EngineBench.Client;

public class McpApplicationStubTest
{
    private static final String CONFIGURATION = "io/aklivity/zilla/specs/binding/mcp/config/server.yaml";

    @Test
    public void shouldReplyToToolsCall() throws Exception
    {
        shouldReplyToRequest(true, McpBenchMessages.SMALL_LENGTH);
    }

    @Test
    public void shouldReplyToToolsCallWithLargePayload() throws Exception
    {
        shouldReplyToRequest(true, McpBenchMessages.LARGE_LENGTH);
    }

    @Test
    public void shouldReplyToResourcesRead() throws Exception
    {
        shouldReplyToRequest(false, McpBenchMessages.SMALL_LENGTH);
    }

    @Test
    public void shouldReplyToResourcesReadWithLargePayload() throws Exception
    {
        shouldReplyToRequest(false, McpBenchMessages.LARGE_LENGTH);
    }

    private void shouldReplyToRequest(
        boolean tools,
        int length) throws Exception
    {
        final byte[] result = McpBenchMessages.resultBody(tools, length);
        final String expected = "{\"jsonrpc\":\"2.0\",\"id\":2,\"result\":" + new String(result, UTF_8) + "}";

        try (EngineBench bench = new EngineBench()
            .directory("target/zilla-bench-test")
            .external("app0")
            .configure(MCP_SESSION_ID_NAME, "%s::sessionId".formatted(McpServerBM.class.getName()))
            .configure(MCP_SERVER_NAME_NAME, "zilla")
            .configure(MCP_SERVER_VERSION_NAME, "1.0")
            .start(CONFIGURATION))
        {
            final McpApplicationStub application = new McpApplicationStub(
                McpBenchMessages.lifecycleBeginEx(bench.labelId("mcp")), result);
            bench.newServer("app0", application);

            final int httpTypeId = bench.labelId("http");
            final long netId = bench.bindingId("net0");

            exchange(bench, netId, McpBenchMessages.requestBeginEx(httpTypeId, null, -1),
                McpBenchMessages.INITIALIZE.getBytes(UTF_8));
            exchange(bench, netId, McpBenchMessages.requestBeginEx(httpTypeId, McpBenchMessages.NET_SESSION_ID, -1),
                McpBenchMessages.INITIALIZED.getBytes(UTF_8));

            final byte[] request = McpBenchMessages.requestBody(tools, length);
            final Reply reply = exchange(bench, netId,
                McpBenchMessages.requestBeginEx(httpTypeId, McpBenchMessages.NET_SESSION_ID, request.length), request);

            assertThat(reply.body(), equalTo(expected));

            exchange(bench, netId, McpBenchMessages.shutdownBeginEx(httpTypeId), new byte[0]);

            assertThat(bench.pollUntil(() -> application.counter().ends() == 2), equalTo(true));
            assertThat(application.counter().begins(), equalTo(2));
        }
    }

    private static Reply exchange(
        EngineBench bench,
        long netId,
        byte[] beginEx,
        byte[] payload)
    {
        final Reply reply = new Reply();
        final DirectBufferEx extension = new UnsafeBufferEx(beginEx);

        final Client client = bench.newClient(netId, reply);
        client.begin(extension, 0, extension.capacity());
        client.replyWindow(DEFAULT_WINDOW);
        client.send(new UnsafeBufferEx(payload), 0, payload.length);
        client.end();

        assertThat(bench.pollUntil(() -> reply.ended), equalTo(true));

        return reply;
    }

    private static final class Reply implements MessageConsumer
    {
        private final DataFW dataRO = new DataFW();
        private final MutableDirectBufferEx body = new UnsafeBufferEx(new byte[64 * 1024]);

        private int length;
        private boolean ended;

        @Override
        public void accept(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                if (data.length() > 0)
                {
                    body.putBytes(this.length, data.payload().buffer(), data.payload().offset(), data.length());
                    this.length += data.length();
                }
                break;
            case EndFW.TYPE_ID:
                ended = true;
                break;
            case BeginFW.TYPE_ID:
            default:
                break;
            }
        }

        private String body()
        {
            final byte[] bytes = new byte[length];
            body.getBytes(0, bytes);
            return new String(bytes, UTF_8);
        }
    }
}
