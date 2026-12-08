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
package io.aklivity.zilla.runtime.binding.filesystem.internal.bench;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.aklivity.zilla.runtime.binding.filesystem.internal.bench.FileSystemServerBM.Fixture;
import io.aklivity.zilla.runtime.binding.filesystem.internal.types.FileSystemCapabilities;

public class FileSystemBenchOperationTest
{
    @Test
    public void shouldReadFileThroughServer() throws Exception
    {
        final Fixture fixture = new Fixture();
        fixture.size = 100_000;
        fixture.init();

        try
        {
            fixture.request(FileSystemCapabilities.READ_FILE);

            assertEquals("server replies with the metadata", 1, fixture.begins());
            assertEquals("server replies with the whole file across credit windows", 100_000L, fixture.contentBytes());
            assertEquals("stream completes without rejection", 0, fixture.aborts());
        }
        finally
        {
            fixture.destroy();
        }
    }

    @Test
    public void shouldReadMetadataWithoutContent() throws Exception
    {
        final Fixture fixture = new Fixture();
        fixture.size = 1024;
        fixture.init();

        try
        {
            fixture.request(FileSystemCapabilities.READ_METADATA);

            assertEquals(1, fixture.begins());
            assertEquals(0L, fixture.contentBytes());
            assertEquals(0, fixture.aborts());
        }
        finally
        {
            fixture.destroy();
        }
    }
}
