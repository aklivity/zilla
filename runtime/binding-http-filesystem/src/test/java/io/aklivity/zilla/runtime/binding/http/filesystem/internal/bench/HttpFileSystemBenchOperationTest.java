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
package io.aklivity.zilla.runtime.binding.http.filesystem.internal.bench;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.aklivity.zilla.runtime.binding.http.filesystem.internal.bench.HttpFileSystemProxyBM.Fixture;

public class HttpFileSystemBenchOperationTest
{
    @Test
    public void shouldGetFileThroughProxy() throws Exception
    {
        final Fixture fixture = new Fixture();
        fixture.size = 100_000;
        fixture.init();

        try
        {
            fixture.request();

            assertEquals("proxy reads the file once", 1, fixture.reads());
            assertEquals("proxy answers with response headers", 1, fixture.responses());
            assertEquals("response body carries the whole file across credit windows", 100_000L, fixture.contentBytes());
            assertEquals("request completes without rejection", 0, fixture.aborts());
        }
        finally
        {
            fixture.destroy();
        }
    }
}
