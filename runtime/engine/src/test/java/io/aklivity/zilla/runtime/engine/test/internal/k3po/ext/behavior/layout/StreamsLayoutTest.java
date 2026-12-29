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
package io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.layout;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.agrona.IoUtil.mapExistingFile;
import static org.agrona.IoUtil.unmap;
import static org.agrona.concurrent.ringbuffer.RingBufferDescriptor.TAIL_POSITION_OFFSET;
import static org.agrona.concurrent.ringbuffer.RingBufferDescriptor.TRAILER_LENGTH;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.MappedByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.CompletableFuture;

import org.junit.Test;

public final class StreamsLayoutTest
{
    @Test
    public void shouldUnlockStreamsFile() throws Exception
    {
        String fileName = "target/zilla-itests/data127";
        Path streams = Paths.get(fileName);
        StreamsLayout streamsLayout = new StreamsLayout.Builder()
                .path(streams)
                .streamsCapacity(8192)
                .readonly(false)
                .build();
        streamsLayout.close();
        assertTrue(Files.exists(streams));
        Files.delete(streams);
    }

    @Test
    public void shouldPublishStreamsFileOnlyOnceInitialized() throws Exception
    {
        final long capacity = 1L << 26;
        final long length = capacity + TRAILER_LENGTH;
        final int tailIndex = (int) capacity + TAIL_POSITION_OFFSET;
        final Path streams = Paths.get("target/zilla-itests/data126");
        Files.createDirectories(streams.getParent());
        Files.deleteIfExists(streams);

        final CompletableFuture<StreamsLayout> owner = CompletableFuture.supplyAsync(() -> new StreamsLayout.Builder()
                .path(streams)
                .streamsCapacity(capacity)
                .readonly(false)
                .build());

        while (!Files.exists(streams) || Files.size(streams) != length)
        {
            Thread.onSpinWait();
        }

        final MappedByteBuffer peer = mapExistingFile(streams.toFile(), "streams");
        peer.putLong(tailIndex, 1L);

        final StreamsLayout streamsLayout = owner.get(30, SECONDS);

        assertEquals(1L, peer.getLong(tailIndex));

        unmap(peer);
        streamsLayout.close();
        Files.delete(streams);
    }
}
