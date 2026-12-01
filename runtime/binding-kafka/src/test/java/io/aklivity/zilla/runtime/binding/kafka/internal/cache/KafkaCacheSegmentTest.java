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
package io.aklivity.zilla.runtime.binding.kafka.internal.cache;

import static io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheCursorRecord.NEXT_SEGMENT_VALUE;
import static io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheCursorRecord.cursorValue;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.stream.Stream;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class KafkaCacheSegmentTest
{
    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void shouldFreeze() throws Exception
    {
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        Path location = tempFolder.getRoot().toPath();
        MutableDirectBufferEx appendBuf = new UnsafeBufferEx(ByteBuffer.allocate(0));

        try (KafkaCacheSegment head = new KafkaCacheSegment(Clock.systemUTC(), location, config, "test", 0, 1L, appendBuf,
            long[]::new);
                KafkaCacheSegment tail = head.freeze())
        {
            assertEquals(head.location(), tail.location());
            assertEquals(head.name(), tail.name());
            assertEquals(head.id(), tail.id());
            assertEquals(head.baseOffset(), tail.baseOffset());
            assertEquals(head.logFile().location(), tail.logFile().location());
            assertEquals(head.logFile().capacity(), tail.logFile().capacity());
            assertEquals(head.deltaFile().location(), tail.deltaFile().location());
            assertEquals(head.deltaFile().capacity(), tail.deltaFile().capacity());
            assertEquals(head.indexFile().location(), tail.indexFile().location());
            assertEquals(head.indexFile().capacity(), tail.indexFile().capacity());
            assertNotEquals(head.hashFile().location(), tail.hashFile().location());
            assertEquals(head.hashFile().capacity(), tail.hashFile().capacity());
            assertNotEquals(head.keysFile().location(), tail.keysFile().location());
            assertEquals(head.keysFile().capacity(), tail.keysFile().capacity());

            try (Stream<Path> files = Files.list(location))
            {
                assertFalse(files.anyMatch(p -> p.getFileName().toString().endsWith(".converted")));
            }
        }
    }

    @Test
    public void shouldCreateProduceSegmentWithLogAndIndexFilesOnly() throws Exception
    {
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        Path location = tempFolder.getRoot().toPath();
        MutableDirectBufferEx appendBuf = new UnsafeBufferEx(ByteBuffer.allocate(0));

        try (KafkaCacheSegment segment = KafkaCacheSegment.produce(Clock.systemUTC(), location, config, "test", 0, 1L, appendBuf))
        {
            assertFalse(segment.logFile().fileless());
            assertFalse(segment.indexFile().fileless());
            assertTrue(segment.deltaFile().fileless());
            assertTrue(segment.hashFile().fileless());
            assertTrue(segment.keysFile().fileless());
            assertTrue(segment.nullsFile().fileless());

            try (Stream<Path> files = Files.list(location))
            {
                assertEquals(2L, files.count());
            }
        }
    }

    @Test
    public void shouldFreezeProduceSegmentWithLogAndIndexFilesOnly() throws Exception
    {
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        Path location = tempFolder.getRoot().toPath();
        MutableDirectBufferEx appendBuf = new UnsafeBufferEx(ByteBuffer.allocate(0));

        try (KafkaCacheSegment head = KafkaCacheSegment.produce(Clock.systemUTC(), location, config, "test", 0, 1L, appendBuf);
                KafkaCacheSegment tail = head.freeze())
        {
            assertEquals(head.logFile().location(), tail.logFile().location());
            assertEquals(head.indexFile().location(), tail.indexFile().location());
            assertFalse(tail.fileless());
            assertTrue(tail.deltaFile().fileless());
            assertTrue(tail.hashFile().fileless());
            assertTrue(tail.keysFile().fileless());
            assertTrue(tail.nullsFile().fileless());

            try (Stream<Path> files = Files.list(location))
            {
                assertEquals(2L, files.count());
            }
        }
    }

    @Test
    public void shouldDescribeObject() throws Exception
    {
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        Path location = tempFolder.getRoot().toPath();
        MutableDirectBufferEx appendBuf = new UnsafeBufferEx(ByteBuffer.allocate(0));

        try (KafkaCacheSegment segment = new KafkaCacheSegment(Clock.systemUTC(), location, config, "test", 0, 1L, appendBuf,
            long[]::new))
        {
            assertEquals("test", segment.name());
            assertEquals(0, segment.id());
            assertEquals(1L, segment.baseOffset());
            assertEquals("[KafkaCacheSegment] test[0] @ 1 +1", segment.toString());
        }
    }

    @Test
    public void shouldCreateFilelessSegmentWithoutFiles() throws Exception
    {
        Path location = tempFolder.getRoot().toPath();

        KafkaCacheSegment segment = KafkaCacheSegment.fileless(Clock.systemUTC(), location, "test", 0, 5L);

        assertTrue(segment.fileless());
        assertEquals(5L, segment.baseOffset());
        assertEquals(5L, segment.nextOffset());
        assertEquals(0, segment.logFile().available());
        assertEquals(0, segment.deltaFile().available());
        assertEquals(0, segment.indexFile().available());
        assertEquals(0, segment.hashFile().available());
        assertEquals(0, segment.keysFile().available());
        assertEquals(0, segment.nullsFile().available());
        assertEquals(0, segment.logFile().capacity());
        try (Stream<Path> files = Files.list(location))
        {
            assertEquals(0L, files.count());
        }

        segment.delete();
        segment.close();

        assertTrue(segment.closed());
    }

    @Test
    public void shouldNotDeleteFilesOfSegmentWithSameBaseOffsetWhenFilelessSegmentIsDeleted() throws Exception
    {
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        Path location = tempFolder.getRoot().toPath();
        MutableDirectBufferEx appendBuf = new UnsafeBufferEx(ByteBuffer.allocate(0));

        try (KafkaCacheSegment live = new KafkaCacheSegment(Clock.systemUTC(), location, config, "test", 0, 5L, appendBuf,
            long[]::new))
        {
            KafkaCacheSegment fileless = KafkaCacheSegment.fileless(Clock.systemUTC(), location, "test", 0, 5L);

            fileless.delete();
            fileless.close();

            assertTrue(live.logFile().location().toFile().exists());
        }
    }

    @Test
    public void shouldAdvanceCursorPastFilelessSegment() throws Exception
    {
        KafkaCacheSegment segment = KafkaCacheSegment.fileless(Clock.systemUTC(), tempFolder.getRoot().toPath(), "test", 0, 5L);

        assertEquals(NEXT_SEGMENT_VALUE, cursorValue(segment.indexFile().floor(0)));
        assertEquals(NEXT_SEGMENT_VALUE, cursorValue(segment.indexFile().ceiling(0, 0L)));

        segment.close();
    }
}
