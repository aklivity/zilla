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
package io.aklivity.zilla.runtime.binding.asyncapi.internal.bench;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.aklivity.zilla.runtime.binding.asyncapi.internal.bench.AsyncapiServerBM.Fixture;

public class AsyncapiBenchOperationTest
{
    private static final int REQUESTS = 20;

    @Test
    public void shouldMapRequestsOntoOperation() throws Exception
    {
        final Fixture fixture = new Fixture();
        fixture.size = 1024;
        fixture.init();

        try
        {
            for (int request = 0; request < REQUESTS; request++)
            {
                fixture.request();
            }

            assertEquals("application accepts one stream per request", REQUESTS, fixture.accepted());
            assertEquals("request bodies reach the application intact", REQUESTS * (long) fixture.bodyLength(),
                fixture.acceptedBytes());
        }
        finally
        {
            fixture.destroy();
        }
    }
}
