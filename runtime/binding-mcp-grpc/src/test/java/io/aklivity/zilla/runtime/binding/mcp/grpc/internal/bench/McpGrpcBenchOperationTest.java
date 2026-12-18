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

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.startsWith;

import org.junit.Test;

public class McpGrpcBenchOperationTest
{
    @Test
    public void shouldInitialize() throws Exception
    {
        try (McpGrpcBenchDriver driver = new McpGrpcBenchDriver("initialize", "small", true))
        {
            driver.start();
            driver.request();
            driver.awaitIdle();

            assertThat(driver.replySessionId(), startsWith("5ca1ab1e-c0de-4a11-5e55-"));
            assertThat(driver.peerBegins(), equalTo(0));
        }
    }

    @Test
    public void shouldListTools() throws Exception
    {
        shouldExchange("toolsList", "small", 0);
    }

    @Test
    public void shouldCallTool() throws Exception
    {
        shouldExchange("toolsCall", "small", 1);
    }

    @Test
    public void shouldCallToolWithLargePayload() throws Exception
    {
        shouldExchange("toolsCall", "10k", 1);
    }

    private void shouldExchange(
        String operation,
        String payload,
        int peerBegins) throws Exception
    {
        try (McpGrpcBenchDriver driver = new McpGrpcBenchDriver(operation, payload, true))
        {
            driver.start();
            driver.request();
            driver.awaitIdle();

            assertThat(driver.replyBody(), equalTo(McpGrpcBenchMessages.expectedReply(operation, payload)));
            assertThat(driver.peerBegins(), equalTo(peerBegins));
        }
    }
}
