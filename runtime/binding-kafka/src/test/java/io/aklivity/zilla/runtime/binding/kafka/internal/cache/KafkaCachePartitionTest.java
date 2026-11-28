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

import static io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCachePartition.CACHE_ENTRY_FLAGS_ABORTED;
import static io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCachePartition.CACHE_ENTRY_FLAGS_ADVANCE;
import static io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCachePartition.CACHE_ENTRY_FLAGS_COMPLETED;
import static io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCachePartition.CACHE_ENTRY_FLAGS_DIRTY;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_BUFFER_SLOT_CAPACITY;
import static io.aklivity.zilla.runtime.engine.util.Flags.COMPLETE;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.INIT;
import static io.aklivity.zilla.runtime.engine.util.Flags.NONE;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasFin;
import static java.lang.System.currentTimeMillis;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Collections.emptyList;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import java.util.zip.CRC32C;

import org.agrona.collections.MutableInteger;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import io.aklivity.zilla.config.engine.test.internal.model.config.TestModelConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCachePartition.Node;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.Array32FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaAckMode;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaDeltaType;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaHeaderFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaKeyFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaTimestampType;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCacheEntryFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCachePaddedKeyFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCachePaddedValueFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.model.ModelCache;
import io.aklivity.zilla.runtime.engine.model.ModelEnvelope;
import io.aklivity.zilla.runtime.engine.model.ModelFieldBridge;
import io.aklivity.zilla.runtime.engine.model.ModelHandler;
import io.aklivity.zilla.runtime.engine.model.ModelPipeline;
import io.aklivity.zilla.runtime.engine.model.ModelPipelineResult;
import io.aklivity.zilla.runtime.engine.model.ModelStatus;
import io.aklivity.zilla.runtime.engine.model.ModelTransform;
import io.aklivity.zilla.runtime.engine.test.internal.model.TestModelHandler;

public class KafkaCachePartitionTest
{
    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    private final RecordingProduceClaims claims = new RecordingProduceClaims();

    private final MutableDirectBufferEx transformBuffer = new UnsafeBufferEx(new byte[8192]);
    private final KafkaCacheEntryFW entryRO = new KafkaCacheEntryFW();
    private final KafkaCachePaddedValueFW paddedValueRO = new KafkaCachePaddedValueFW();

    @Test
    public void shouldSeekNotAfterNotFound() throws Exception
    {
        Path location = tempFolder.newFolder().toPath();
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        KafkaCachePartition partition = new KafkaCachePartition(Clock.systemUTC(), location, config, "cache", "test", 0, 65536,
            long[]::new);

        partition.append(10);
        partition.append(20);
        partition.append(30);

        assertEquals(partition.sentinel(), partition.seekNotAfter(5));
    }

    @Test
    public void shouldSeekNotAfterEquals() throws Exception
    {
        Path location = tempFolder.newFolder().toPath();
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        KafkaCachePartition partition = new KafkaCachePartition(Clock.systemUTC(), location, config, "cache", "test", 0, 65536,
            long[]::new);

        partition.append(10);
        partition.append(20);
        partition.append(30);

        assertEquals(10, partition.seekNotAfter(10).segment().baseOffset());
    }

    @Test
    public void shouldSeekNotAfterNotEquals() throws Exception
    {
        Path location = tempFolder.newFolder().toPath();
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        KafkaCachePartition partition = new KafkaCachePartition(Clock.systemUTC(), location, config, "cache", "test", 0, 65536,
            long[]::new);

        partition.append(10);
        partition.append(20);
        partition.append(30);

        assertEquals(10, partition.seekNotAfter(15).segment().baseOffset());
    }

    @Test
    public void shouldSeekNotBeforeNotFound() throws Exception
    {
        Path location = tempFolder.newFolder().toPath();
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        KafkaCachePartition partition = new KafkaCachePartition(Clock.systemUTC(), location, config, "cache", "test", 0, 65536,
            long[]::new);

        partition.append(10);
        partition.append(20);
        partition.append(30);

        assertEquals(partition.sentinel(), partition.seekNotBefore(35));
    }

    @Test
    public void shouldSeekNotBeforeEquals() throws Exception
    {
        Path location = tempFolder.newFolder().toPath();
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        KafkaCachePartition partition = new KafkaCachePartition(Clock.systemUTC(), location, config, "cache", "test", 0, 65536,
            long[]::new);

        partition.append(10);
        partition.append(20);
        partition.append(30);

        assertEquals(10, partition.seekNotBefore(10).segment().baseOffset());
    }

    @Test
    public void shouldSeekNotBeforeNotEquals() throws Exception
    {
        Path location = tempFolder.newFolder().toPath();
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        KafkaCachePartition partition = new KafkaCachePartition(Clock.systemUTC(), location, config, "cache", "test", 0, 65536,
            long[]::new);

        partition.append(10);
        partition.append(20);
        partition.append(30);

        assertEquals(20, partition.seekNotBefore(15).segment().baseOffset());
    }

    @Test
    public void shouldReplaceSegment() throws Exception
    {
        Path location = tempFolder.newFolder().toPath();
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        KafkaCachePartition partition = new KafkaCachePartition(Clock.systemUTC(), location, config, "cache", "test", 0, 65536,
            long[]::new);

        Node node10 = partition.append(10);
        KafkaCacheSegment node10s = node10.segment();

        Node node20 = partition.append(20);
        KafkaCacheSegment node20s = node20.segment();

        Node node30 = partition.append(30);
        KafkaCacheSegment node30s = node30.segment();

        assertNotSame(node10s, node10.segment());
        assertNotSame(node20s, node20.segment());
        assertSame(node30s, node30.segment());
    }

    @Test
    public void shouldRemoveSegment() throws Exception
    {
        Path location = tempFolder.newFolder().toPath();
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        KafkaCachePartition partition = new KafkaCachePartition(Clock.systemUTC(), location, config, "cache", "test", 0, 65536,
            long[]::new);

        partition.append(10);
        partition.append(20);
        partition.append(30);

        Node sentinel = partition.sentinel();
        Node node10 = sentinel.next();
        Node node20 = node10.next();
        Node node30 = node20.next();

        node20.remove();

        assertSame(node10, node30.previous());
        assertSame(node30, node10.next());
    }

    @Test
    public void shouldDescribeObject() throws Exception
    {
        Path location = tempFolder.newFolder().toPath();
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        KafkaCachePartition partition = new KafkaCachePartition(Clock.systemUTC(), location, config, "cache", "test", 0, 65536,
            long[]::new);

        assertEquals("cache", partition.cache());
        assertEquals("test", partition.topic());
        assertEquals(0, partition.id());
        assertEquals("[cache] test[0]", partition.toString());
    }

    @Test
    public void shouldRoundTripPaddedValueWithHeadersAndTrailersIntact() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        OctetsFW value = value(buffer, headers.limit(), "hello");

        partition.writeEntry(null, 1L, 1L, 0L, 11L, entryMark, valueMark, 0L, KafkaTimestampType.ADVISORY, -1L,
            key, headers, value, 0x00, KafkaDeltaType.NONE, KafkaCacheModel.NONE, KafkaCacheModel.NONE,
            new KafkaCacheKeyEnvelope(), new KafkaCacheTrailerEnvelope(), 256, false);

        KafkaCacheEntryFW entry = head.segment().logFile().readBytes(entryMark.value, entryRO::wrap);

        assertEquals(5, entry.paddedValue().length());
        assertArrayEquals("hello".getBytes(UTF_8), bytes(entry.paddedValue().value()));
        assertEquals(0, entry.headers().fieldCount());
        assertEquals(0, entry.trailers().fieldCount());
    }

    @Test
    public void shouldRoundTripNullPaddedValue() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());

        partition.writeEntry(null, 1L, 1L, 0L, 11L, entryMark, valueMark, 0L, KafkaTimestampType.ADVISORY, -1L,
            key, headers, null, 0x00, KafkaDeltaType.NONE, KafkaCacheModel.NONE, KafkaCacheModel.NONE,
            new KafkaCacheKeyEnvelope(), new KafkaCacheTrailerEnvelope(), 256, false);

        KafkaCacheEntryFW entry = head.segment().logFile().readBytes(entryMark.value, entryRO::wrap);

        assertEquals(-1, entry.paddedValue().length());
    }

    @Test
    public void shouldNotInflateHashReservationFromValuePaddingMax() throws Exception
    {
        Path location = tempFolder.newFolder().toPath();
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        config.segmentIndexBytes = 256;
        KafkaCachePartition partition = new KafkaCachePartition(Clock.systemUTC(), location, config, "cache", "test", 0, 65536,
            long[]::new);

        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[64]);
        KafkaKeyFW key = key(buffer, "k");

        Node first = partition.newHeadIfNecessary(10L, key, 10, 0, 0);
        Node second = partition.newHeadIfNecessary(11L, key, 10, 1_000_000, 0);

        assertSame(first, second);
    }

    @Test
    public void shouldRollHeadBeforeFlushMarkerOverflowsSegment() throws Exception
    {
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[64]);
        KafkaKeyFW emptyKey = new OctetsFW()
            .wrap(new UnsafeBufferEx(new byte[] { 0x00 }), 0, 1)
            .get(new KafkaKeyFW()::wrap);

        assertProduceEntriesReadableAcrossRolls(emptyKey, noHeaders(buffer, 0),
            new OctetsFW().wrap(new UnsafeBufferEx(), 0, 0), 0);
    }

    @Test
    public void shouldRollHeadBeforeProduceEntryOverflowsSegment() throws Exception
    {
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);
        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = headers(buffer, key.limit(), "h1", "v1", "h2", "v2");
        OctetsFW value = value(buffer, headers.limit(), "hello");

        assertProduceEntriesReadableAcrossRolls(key, headers, value, 5);
    }

    @Test
    public void shouldNeverPublishClosedSegmentAsNodeSegment() throws Exception
    {
        final int swaps = 300;
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        config.segmentBytes = 4096;
        config.segmentIndexBytes = 4096;
        Path location = tempFolder.newFolder().toPath();
        MutableDirectBufferEx appendBuf = new UnsafeBufferEx(ByteBuffer.allocateDirect(4096));
        KafkaCachePartition partition = newProducePartition(4096);
        Node node = partition.append(0L);
        List<KafkaCacheSegment> replacements = new ArrayList<>();
        for (int i = 0; i < swaps; i++)
        {
            replacements.add(new KafkaCacheSegment(Clock.systemUTC(), location, config, "test", 0, 1000L + i, appendBuf,
                long[]::new));
        }
        AtomicBoolean done = new AtomicBoolean();
        AtomicLong closedAndCurrent = new AtomicLong();
        Thread reader = new Thread(() ->
        {
            while (!done.get())
            {
                KafkaCacheSegment segment = node.segment();
                if (segment.closed() && node.segment() == segment)
                {
                    closedAndCurrent.incrementAndGet();
                }
            }
        });
        reader.start();

        for (KafkaCacheSegment replacement : replacements)
        {
            node.segment(replacement);
        }
        done.set(true);
        reader.join(10_000L);

        assertEquals(0L, closedAndCurrent.get());
        node.segment().close();
    }

    @Test
    public void shouldReleaseAcknowledgedProduceHeadByRollingToFilelessHead() throws Exception
    {
        KafkaCachePartition partition = newProducePartition(4096);
        Node head = appendClaimed(partition, 0L);
        writeProduceEntry(partition, head, 0L);
        KafkaCacheSegment released = head.segment();
        assertEquals(partition.segmentBytes(), claims.outstanding());

        partition.consume(0L);
        assertTrue(partition.releaseIdleHead(1L, 1L, claims));

        Node empty = partition.head();
        assertNotSame(head, empty);
        assertTrue(empty.segment().fileless());
        assertEquals(1L, empty.segment().baseOffset());
        assertEquals(1L, empty.segment().nextOffset());
        assertSame(empty, partition.seekNotBefore(0L));
        assertTrue(released.closed());
        assertEquals(0L, claims.outstanding());
        assertEquals(0L, countFiles(empty.segment().location()));
        assertFalse(partition.releaseIdleHead(1L, 1L, claims));
    }

    @Test
    public void shouldCreditReleasedProduceHeadOnlyWhenLastReaderReleasesIt() throws Exception
    {
        KafkaCachePartition partition = newProducePartition(4096);
        Node head = appendClaimed(partition, 0L);
        writeProduceEntry(partition, head, 0L);
        KafkaCacheSegment reader = head.segment().acquire();

        partition.consume(0L);
        assertTrue(partition.releaseIdleHead(1L, 1L, claims));

        assertTrue(partition.head().segment().fileless());
        assertFalse(reader.closed());
        assertEquals(partition.segmentBytes(), claims.outstanding());

        reader.release();

        assertTrue(reader.closed());
        assertEquals(0L, claims.outstanding());
    }

    @Test
    public void shouldReleaseEmptyProduceHead() throws Exception
    {
        KafkaCachePartition partition = newProducePartition(4096);
        Node head = appendClaimed(partition, 0L);
        KafkaCacheSegment released = head.segment();

        assertTrue(partition.releaseIdleHead(0L, 0L, claims));

        assertTrue(partition.head().segment().fileless());
        assertEquals(0L, partition.head().segment().baseOffset());
        assertTrue(released.closed());
        assertEquals(0L, claims.outstanding());
    }

    @Test
    public void shouldNotReleaseIdleHeadUntilOwnerHasConsumedItsEntries() throws Exception
    {
        KafkaCachePartition partition = newProducePartition(4096);
        Node head = appendClaimed(partition, 0L);
        writeProduceEntry(partition, head, 0L);

        assertFalse(partition.idleHead(1L));
        assertFalse(partition.releaseIdleHead(1L, 1L, claims));
        assertSame(head, partition.head());
        assertFalse(head.segment().closed());

        partition.consume(0L);

        assertTrue(partition.idleHead(1L));
        assertTrue(partition.releaseIdleHead(1L, 1L, claims));
        assertNotSame(head, partition.head());
    }

    @Test
    public void shouldNotReleaseConsumedHeadWhileItsEntryIsNotFinal() throws Exception
    {
        KafkaCachePartition partition = newProducePartition(4096);
        Node head = appendClaimed(partition, 0L);
        writeProduceEntry(partition, head, 0L);
        partition.consume(0L);

        assertFalse(partition.idleHead(0L));
        assertFalse(partition.releaseIdleHead(1L, 0L, claims));
        assertSame(head, partition.head());
    }

    @Test
    public void shouldTreatEmptyLiveHeadAsIdleWithoutConsumption() throws Exception
    {
        KafkaCachePartition partition = newProducePartition(4096);
        appendClaimed(partition, 0L);

        assertTrue(partition.idleHead(0L));
    }

    @Test
    public void shouldNotTreatFilelessHeadAsIdle() throws Exception
    {
        KafkaCachePartition partition = newProducePartition(4096);
        Node head = appendClaimed(partition, 0L);
        writeProduceEntry(partition, head, 0L);
        partition.consume(0L);
        assertTrue(partition.releaseIdleHead(1L, 1L, claims));

        assertFalse(partition.idleHead(1L));
        assertFalse(partition.releaseIdleHead(1L, 1L, claims));
    }

    @Test
    public void shouldAdvanceConsumedOnlyForward() throws Exception
    {
        KafkaCachePartition partition = newProducePartition(4096);

        assertEquals(-1L, partition.consumed());
        partition.consume(3L);
        partition.consume(1L);

        assertEquals(3L, partition.consumed());
    }

    @Test
    public void shouldCreateNextProduceHeadAfterFilelessHeadWithoutFreezingIt() throws Exception
    {
        KafkaCachePartition partition = newProducePartition(4096);
        Node head = appendClaimed(partition, 0L);
        writeProduceEntry(partition, head, 0L);
        partition.consume(0L);
        partition.releaseIdleHead(1L, 1L, claims);
        Node empty = partition.head();
        KafkaCacheSegment fileless = empty.segment();

        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);
        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = headers(buffer, key.limit(), "h1", "v1", "h2", "v2");
        Node next = partition.newProduceHeadIfNecessary(1L, key, 5, 0, headers.sizeof(), 32, claims);

        assertNotNull(next);
        assertEquals(1L, next.segment().baseOffset());
        assertSame(next, partition.head());
        assertSame(next, empty.next());
        assertSame(fileless, empty.segment());
        assertEquals(partition.segmentBytes(), claims.outstanding());
    }

    @Test
    public void shouldRemoveFilelessHeadOnceNextHeadIsAcknowledged() throws Exception
    {
        KafkaCachePartition partition = newProducePartition(4096);
        Node head = appendClaimed(partition, 0L);
        writeProduceEntry(partition, head, 0L);
        partition.consume(0L);
        partition.releaseIdleHead(1L, 1L, claims);
        Node first = partition.head();
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);
        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        Node next = partition.newProduceHeadIfNecessary(1L, key, 5, 0, headers.sizeof(), 32, claims);

        partition.removeAcknowledgedSegments(1L, claims);

        assertTrue(first.segment().closed());
        assertSame(next, partition.seekNotBefore(0L));
        assertSame(next, partition.head());
        assertEquals(partition.segmentBytes(), claims.outstanding());
    }

    @Test
    public void shouldSupplyFilelessProduceHeadWithoutClaimWhenPartitionHasNoHead() throws Exception
    {
        KafkaCachePartition partition = newProducePartition(1024);
        claims.limit(0L);

        partition.newProduceHeadIfNecessary(5L, claims);
        Node head = partition.head();
        partition.newProduceHeadIfNecessary(5L, claims);

        assertFalse(head.sentinel());
        assertSame(head, partition.head());
        assertTrue(head.segment().fileless());
        assertEquals(5L, head.segment().baseOffset());
        assertTrue(claims.requests().isEmpty());
        assertEquals(0L, countFiles(head.segment().location()));
    }

    @Test
    public void shouldClaimSegmentBytesWhenRollingFilelessProduceHead() throws Exception
    {
        KafkaCachePartition partition = newProducePartition(1024);
        partition.newProduceHeadIfNecessary(0L, claims);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);
        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());

        Node head = partition.newProduceHeadIfNecessary(0L, key, 5, 0, headers.sizeof(), 256, claims);

        assertNotNull(head);
        assertFalse(head.segment().fileless());
        assertEquals(List.of(partition.segmentBytes()), claims.requests());
    }

    private static long countFiles(
        Path location) throws Exception
    {
        try (Stream<Path> files = Files.list(location))
        {
            return files.count();
        }
    }

    private Node appendClaimed(
        KafkaCachePartition partition,
        long offset)
    {
        claims.claim(partition.segmentBytes());
        return partition.append(offset);
    }

    private KafkaCachePartition newProducePartition(
        int segmentBytes) throws Exception
    {
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        config.segmentBytes = segmentBytes;
        return new KafkaCachePartition(Clock.systemUTC(), tempFolder.newFolder().toPath(), config, "cache",
            "test", 0, 65536, long[]::new, 0);
    }

    private KafkaCachePartition newProducePartition(
        Path location,
        int segmentBytes) throws Exception
    {
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        config.segmentBytes = segmentBytes;
        return new KafkaCachePartition(Clock.systemUTC(), location, config, "cache",
            "test", 0, 65536, long[]::new, 0);
    }

    private void assertProduceEntriesReadableAcrossRolls(
        KafkaKeyFW key,
        Array32FW<KafkaHeaderFW> headers,
        OctetsFW value,
        int valueLength) throws Exception
    {
        Path location = tempFolder.newFolder().toPath();
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        config.segmentBytes = 16 * 1024;
        KafkaCachePartition partition = new KafkaCachePartition(Clock.systemUTC(), location, config, "cache",
            "test", 0, 65536, long[]::new, 0);
        MutableDirectBufferEx trailersBuffer = new UnsafeBufferEx(new byte[64]);
        Array32FW<KafkaHeaderFW> noTrailers = noHeaders(trailersBuffer, 0);
        int trailersSizeMax = 256;
        int rolls = 0;
        Node previous = null;

        for (long offset = 0L; offset < 200L; offset++)
        {
            Node head = partition.newProduceHeadIfNecessary(offset, key, valueLength, 0, headers.sizeof(), trailersSizeMax,
                claims);
            rolls += previous != null && head != previous ? 1 : 0;
            previous = head;

            MutableInteger entryMark = new MutableInteger(0);
            MutableInteger valueMark = new MutableInteger(0);
            MutableInteger valueLimit = new MutableInteger(0);
            MutableInteger trailersClaimMark = new MutableInteger(0);
            partition.writeProduceEntryStart(1L, 1L, 0L, offset, head, entryMark, valueMark, valueLimit, trailersClaimMark,
                1234L, 7L, -1L, (short) 0, 0, KafkaAckMode.LEADER_ONLY, key, valueLength, 0, headers, trailersSizeMax,
                value, KafkaCacheModel.NONE, KafkaCacheModel.NONE);
            partition.writeProduceEntryContinue(1L, 1L, 0L, COMPLETE, head, entryMark, valueMark, valueLimit, value,
                KafkaCacheModel.NONE, 0);
            partition.writeProduceEntryFin(head, entryMark, valueLimit, 0L, noTrailers, false);

            assertNotNull("entry " + offset + " must be readable after write",
                partition.seekNotAfter(offset).findEntry(entryRO, offset));
        }

        assertTrue("expected the head to roll at least once", rolls > 0);
    }

    @Test
    public void shouldRejectProduceEntryThatCannotFitFreshSegment() throws Exception
    {
        KafkaCachePartition partition = newProducePartition(1024);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);
        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());

        Node head = partition.newProduceHeadIfNecessary(0L, key, 2000, 0, headers.sizeof(), 256, claims);

        assertNull(head);
        assertTrue(partition.head().sentinel());
        assertEquals(0L, claims.outstanding());
    }

    @Test
    public void shouldNotCreateProduceHeadWhenProduceCapacityExhausted() throws Exception
    {
        claims.limit(1024L);
        claims.claim(1024);
        KafkaCachePartition partition = newProducePartition(tempFolder.newFolder().toPath(), 1024);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);
        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());

        Node head = partition.newProduceHeadIfNecessary(0L, key, 5, 0, headers.sizeof(), 256, claims);

        assertNull(head);
        assertTrue(partition.head().sentinel());
        assertEquals(1024L, claims.outstanding());
    }

    @Test
    public void shouldRollProduceHeadOnlyWhileProduceCapacityRemains() throws Exception
    {
        claims.limit(8192L);
        KafkaCachePartition partition = newProducePartition(tempFolder.newFolder().toPath(), 4096);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);
        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        Node first = partition.newProduceHeadIfNecessary(0L, key, 5, 0, headers.sizeof(), 256, claims);
        first.segment().logFile().appendBytes(new UnsafeBufferEx(new byte[3500]));

        Node second = partition.newProduceHeadIfNecessary(1L, key, 1000, 0, headers.sizeof(), 256, claims);
        second.segment().logFile().appendBytes(new UnsafeBufferEx(new byte[3500]));
        Node third = partition.newProduceHeadIfNecessary(2L, key, 1000, 0, headers.sizeof(), 256, claims);

        assertNotNull(first);
        assertNotNull(second);
        assertNotSame(first, second);
        assertNull(third);
        assertSame(second, partition.head());
        assertEquals(8192L, claims.outstanding());
    }

    @Test
    public void shouldRejectProduceHeadWhenSegmentCannotBeCreatedThenRecover() throws Exception
    {
        Path location = tempFolder.newFolder().toPath();
        KafkaCachePartition partition = newProducePartition(location, 4096);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);
        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        Path directory = KafkaCachePartition.produceDirectory(location, "test", 0, 0);
        Files.delete(directory);
        Files.createFile(directory);

        Node rejected = partition.newProduceHeadIfNecessary(0L, key, 5, 0, headers.sizeof(), 256, claims);

        assertNull(rejected);
        assertTrue(partition.head().sentinel());
        assertEquals(0L, claims.outstanding());

        Files.delete(directory);
        Files.createDirectory(directory);

        Node recovered = partition.newProduceHeadIfNecessary(0L, key, 5, 0, headers.sizeof(), 256, claims);

        assertNotNull(recovered);
        assertEquals(4096L, claims.outstanding());
    }

    @Test
    public void shouldKeepHeadWhenProduceEntryCannotFitFreshSegment() throws Exception
    {
        KafkaCachePartition partition = newProducePartition(1024);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);
        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        Node head = partition.newProduceHeadIfNecessary(0L, key, 5, 0, headers.sizeof(), 256, claims);

        Node oversized = partition.newProduceHeadIfNecessary(1L, key, 2000, 0, headers.sizeof(), 256, claims);

        assertNotNull(head);
        assertNull(oversized);
        assertSame(head, partition.head());
        assertEquals(1024L, claims.outstanding());
    }

    @Test
    public void shouldStageProduceEntryOfMaxMessageBytesWhenSegmentBytesIsSmaller() throws Exception
    {
        Properties properties = new Properties();
        properties.setProperty("zilla.binding.kafka.cache.produce.segment.bytes", "65536");
        KafkaConfiguration config = new KafkaConfiguration(new Configuration(properties));
        KafkaCacheTopic topic = new KafkaCacheTopic(tempFolder.newFolder().toPath(), tempFolder.newFolder().toPath(), config,
            "cache", "test", long[]::new);
        KafkaCachePartition partition = topic.supplyProducePartition(Clock.systemUTC(), 0, 0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);
        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());

        final int valueLength = config.cacheMaxMessageBytes() - key.sizeof() - headers.sizeof();

        Node head = partition.newProduceHeadIfNecessary(0L, key, valueLength, 0, headers.sizeof(), 256, claims);

        assertNotNull(head);
        assertTrue(partition.segmentBytes() > config.cacheMaxMessageBytes());
    }

    @Test
    public void shouldSizeProduceSegmentsFromWorkerBudget() throws Exception
    {
        Properties properties = new Properties();
        properties.setProperty("zilla.engine.workers", "2");
        properties.setProperty("zilla.binding.kafka.cache.produce.capacity", Integer.toString(16 * 1024 * 1024));
        KafkaConfiguration config = new KafkaConfiguration(new Configuration(properties));
        KafkaCacheTopic topic = new KafkaCacheTopic(tempFolder.newFolder().toPath(), tempFolder.newFolder().toPath(), config,
            "cache", "test", long[]::new);

        assertEquals(1024 * 1024, topic.supplyProducePartition(Clock.systemUTC(), 0, 0).segmentBytes());
    }

    @Test
    public void shouldRaiseProduceSegmentToMessageFloorWhenWorkerBudgetIsSmall() throws Exception
    {
        Properties properties = new Properties();
        properties.setProperty("zilla.engine.workers", "1");
        properties.setProperty("zilla.binding.kafka.cache.produce.capacity", "800000");
        KafkaConfiguration config = new KafkaConfiguration(new Configuration(properties));
        KafkaCacheTopic topic = new KafkaCacheTopic(tempFolder.newFolder().toPath(), tempFolder.newFolder().toPath(), config,
            "cache", "test", long[]::new);

        assertTrue(topic.supplyProducePartition(Clock.systemUTC(), 0, 0).segmentBytes() > config.cacheMaxMessageBytes());
    }

    @Test
    public void shouldNotExceedConfiguredProduceSegmentBytesWhenWorkerBudgetIsLarge() throws Exception
    {
        Properties properties = new Properties();
        properties.setProperty("zilla.engine.workers", "1");
        properties.setProperty("zilla.binding.kafka.cache.produce.capacity", Long.toString(1L << 40));
        properties.setProperty("zilla.binding.kafka.cache.produce.segment.bytes", Integer.toString(4 * 1024 * 1024));
        KafkaConfiguration config = new KafkaConfiguration(new Configuration(properties));
        KafkaCacheTopic topic = new KafkaCacheTopic(tempFolder.newFolder().toPath(), tempFolder.newFolder().toPath(), config,
            "cache", "test", long[]::new);

        assertEquals(4 * 1024 * 1024, topic.supplyProducePartition(Clock.systemUTC(), 0, 0).segmentBytes());
    }

    @Test
    public void shouldKeepConfiguredProduceSegmentBytesWhenLargerThanMaxMessageBytes() throws Exception
    {
        KafkaConfiguration config = new KafkaConfiguration();
        KafkaCacheTopic topic = new KafkaCacheTopic(tempFolder.newFolder().toPath(), tempFolder.newFolder().toPath(), config,
            "cache", "test", long[]::new);

        assertEquals(64 * 1024 * 1024, topic.supplyProducePartition(Clock.systemUTC(), 0, 0).segmentBytes());
    }

    @Test
    public void shouldSizeNewProduceSegmentsForChangedMaxMessageBytes() throws Exception
    {
        Properties properties = new Properties();
        properties.setProperty("zilla.binding.kafka.cache.produce.segment.bytes", "1048576");
        KafkaConfiguration config = new KafkaConfiguration(new Configuration(properties));
        KafkaCacheTopic topic = new KafkaCacheTopic(tempFolder.newFolder().toPath(), tempFolder.newFolder().toPath(), config,
            "cache", "test", long[]::new);
        KafkaCachePartition partition = topic.supplyProducePartition(Clock.systemUTC(), 0, 0);

        topic.onConfigChanged(new String16FW("max.message.bytes"), new String16FW("104857600"));

        assertTrue(partition.segmentBytes() > 104857600);
    }

    @Test
    public void shouldRejectProduceSegmentIndexBytesThatCannotHoldOneRecord() throws Exception
    {
        Properties properties = new Properties();
        properties.setProperty("zilla.binding.kafka.cache.produce.segment.index.bytes", "4");
        KafkaConfiguration config = new KafkaConfiguration(new Configuration(properties));

        assertThrows(IllegalArgumentException.class, () -> new KafkaCacheTopic(tempFolder.newFolder().toPath(),
            tempFolder.newFolder().toPath(), config, "cache", "test", long[]::new));
    }

    @Test
    public void shouldCountDirtyBytesOnceWhenEntryMarkedDirtyTwice() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        writeProduceEntry(partition, head, 11L);
        writeProduceEntry(partition, head, 12L);

        head.markDirty(head.findEntry(entryRO, 11L));
        final double dirtyRatio = head.segment().cleanableDirtyRatio();
        head.markDirty(head.findEntry(entryRO, 11L));

        assertTrue(dirtyRatio > 0.0);
        assertEquals(dirtyRatio, head.segment().cleanableDirtyRatio(), 0.0);
    }

    @Test
    public void shouldFindProduceEntryWithoutMarkingDirty() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        writeProduceEntry(partition, head, 11L);

        KafkaCacheEntryFW entry = head.findEntry(entryRO, 11L);

        assertNotNull(entry);
        assertEquals(11L, entry.offset$());
        assertEquals(0, entry.flags() & CACHE_ENTRY_FLAGS_DIRTY);
        assertEquals(0.0, head.segment().cleanableDirtyRatio(), 0.0);
    }

    @Test
    public void shouldAbortOnlyEntryPresentAtOffset() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        writeProduceEntry(partition, head, 11L);
        writeProduceEntry(partition, head, 12L);

        head.markAbortedIfPresent(entryRO, 99L);
        assertEquals(CACHE_ENTRY_FLAGS_COMPLETED, head.findEntry(entryRO, 11L).flags());
        assertEquals(CACHE_ENTRY_FLAGS_COMPLETED, head.findEntry(entryRO, 12L).flags());

        head.markAbortedIfPresent(entryRO, 11L);

        assertEquals(CACHE_ENTRY_FLAGS_ABORTED, head.findEntry(entryRO, 11L).flags());
        assertEquals(CACHE_ENTRY_FLAGS_COMPLETED, head.findEntry(entryRO, 12L).flags());
        assertEquals(0.0, head.segment().cleanableDirtyRatio(), 0.0);
    }

    @Test
    public void shouldAdvanceCursorPastCompletedAndAbortedEntriesOnly() throws Exception
    {
        assertTrue((CACHE_ENTRY_FLAGS_ADVANCE & CACHE_ENTRY_FLAGS_COMPLETED) != 0);
        assertTrue((CACHE_ENTRY_FLAGS_ADVANCE & CACHE_ENTRY_FLAGS_ABORTED) != 0);
        assertEquals(0, CACHE_ENTRY_FLAGS_ADVANCE & CACHE_ENTRY_FLAGS_DIRTY);
    }

    @Test
    public void shouldNotMutateSharedBufferStateWhenComputingKeyHash() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        ByteBuffer shared = ByteBuffer.allocateDirect(256);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(shared);
        KafkaKeyFW key = key(buffer, "k1");
        shared.limit(200);
        shared.position(7);

        long hash = partition.computeKeyHash(key);

        byte[] keyBytes = new byte[key.sizeof()];
        buffer.getBytes(key.offset(), keyBytes);
        CRC32C expected = new CRC32C();
        expected.update(keyBytes, 0, keyBytes.length);
        assertEquals(expected.getValue(), hash);
        assertEquals(7, shared.position());
        assertEquals(200, shared.limit());
    }

    @Test
    public void shouldNotMutateMappedLogBufferStateWhenCleaning() throws Exception
    {
        KafkaConfiguration config = new KafkaConfiguration();
        KafkaCacheTopicConfig topic = new KafkaCacheTopicConfig(config);
        Path location = tempFolder.newFolder().toPath();
        MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(ByteBuffer.allocate(1024));
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);

        KafkaKeyFW key = new KafkaKeyFW.Builder().wrap(writeBuffer, 0, writeBuffer.capacity())
            .length(4)
            .value(k -> k.set("test".getBytes(UTF_8)))
            .build();
        Array32FW<KafkaHeaderFW> headers = new Array32FW.Builder<>(new KafkaHeaderFW.Builder(), new KafkaHeaderFW())
            .wrap(writeBuffer, key.limit(), writeBuffer.capacity())
            .item(h -> h.nameLen(6).name(n -> n.set("header".getBytes(UTF_8)))
                        .valueLen(5).value(v -> v.set("value".getBytes(UTF_8))))
            .build();
        OctetsFW value = new OctetsFW.Builder()
            .wrap(writeBuffer, headers.limit(), writeBuffer.capacity())
            .set(new byte[16])
            .build();
        KafkaCacheEntryFW ancestorRO = new KafkaCacheEntryFW();

        KafkaCachePartition partition = new KafkaCachePartition(Clock.systemUTC(), location, topic, "cache", "test", 0,
            65536, long[]::new);
        Node head10 = partition.append(10L);
        partition.writeEntry(null, 1L, 1L, 0L, 11L, entryMark, valueMark, 0L, KafkaTimestampType.ADVISORY, -1L,
            key, headers, value, 0x00, KafkaDeltaType.NONE, KafkaCacheModel.NONE, KafkaCacheModel.NONE,
            new KafkaCacheKeyEnvelope(), new KafkaCacheTrailerEnvelope(), 0, false);
        head10.findAndMarkAncestor(key, partition.computeKeyHash(key), 11L, ancestorRO);
        partition.writeEntry(null, 1L, 1L, 0L, 12L, entryMark, valueMark, 0L, KafkaTimestampType.ADVISORY, -1L,
            key, headers, value, 0x00, KafkaDeltaType.NONE, KafkaCacheModel.NONE, KafkaCacheModel.NONE,
            new KafkaCacheKeyEnvelope(), new KafkaCacheTrailerEnvelope(), 0, false);
        Node head15 = partition.append(15L);
        Node tail10 = head15.previous();
        ByteBuffer mappedLog = tail10.segment().logFile().buffer().byteBuffer();
        mappedLog.limit(64);
        mappedLog.position(5);

        long now = currentTimeMillis();
        tail10.segment().cleanableAt(now);
        tail10.clean(now);

        assertEquals(5, mappedLog.position());
        assertEquals(64, mappedLog.limit());
    }

    @Test
    public void shouldRemoveAcknowledgedNonHeadSegmentsAndReleaseCapacity() throws Exception
    {
        KafkaCachePartition partition = newProducePartition();
        Node first = appendClaimed(partition, 10L);
        writeProduceEntry(partition, first, 11L);
        writeProduceEntry(partition, first, 12L);
        Node second = appendClaimed(partition, 20L);
        writeProduceEntry(partition, second, 21L);
        Node head = appendClaimed(partition, 30L);
        Path firstLog = first.segment().logFile().location();
        Path secondLog = second.segment().logFile().location();
        long segmentBytes = partition.segmentBytes();
        assertEquals(3 * segmentBytes, claims.outstanding());

        partition.removeAcknowledgedSegments(20L, claims);

        assertFalse(Files.exists(firstLog));
        assertTrue(Files.exists(secondLog));
        assertSame(second, partition.seekNotBefore(0L));
        assertEquals(2 * segmentBytes, claims.outstanding());

        partition.removeAcknowledgedSegments(30L, claims);

        assertFalse(Files.exists(secondLog));
        assertSame(head, partition.seekNotBefore(0L));
        assertEquals(segmentBytes, claims.outstanding());
    }

    @Test
    public void shouldReleaseCapacityOfSegmentSizeAtCreationWhenMaxMessageBytesChanged() throws Exception
    {
        KafkaCacheTopicConfig config = KafkaCacheTopicConfig.produce(new KafkaConfiguration());
        config.segmentBytes = 4096;
        config.maxMessageBytes = 100;
        config.segmentIndexBytes = 1 << 16;
        KafkaCachePartition partition = new KafkaCachePartition(Clock.systemUTC(), tempFolder.newFolder().toPath(), config,
            "cache", "test", 0, 65536, long[]::new, 0);
        Node first = appendClaimed(partition, 10L);
        writeProduceEntry(partition, first, 11L);
        config.maxMessageBytes = 100000;
        Node second = appendClaimed(partition, 20L);
        writeProduceEntry(partition, second, 21L);
        appendClaimed(partition, 30L);
        final long secondBytes = config.effectiveSegmentBytes();

        partition.removeAcknowledgedSegments(20L, claims);
        partition.removeAcknowledgedSegments(30L, claims);

        assertEquals(secondBytes, claims.outstanding());
    }

    @Test
    public void shouldClaimSegmentBytesBeforeCreatingProduceHead() throws Exception
    {
        KafkaCachePartition partition = newProducePartition(1024);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);
        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());

        Node head = partition.newProduceHeadIfNecessary(0L, key, 5, 0, headers.sizeof(), 256, claims);

        assertNotNull(head);
        assertEquals(List.of(partition.segmentBytes()), claims.requests());
    }

    @Test
    public void shouldNotCreateAnySegmentWhenClaimRefused() throws Exception
    {
        Path location = tempFolder.newFolder().toPath();
        KafkaCachePartition partition = newProducePartition(location, 1024);
        claims.limit(0L);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);
        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());

        Node head = partition.newProduceHeadIfNecessary(0L, key, 5, 0, headers.sizeof(), 256, claims);

        assertNull(head);
        assertTrue(partition.head().sentinel());
        try (Stream<Path> files = Files.list(KafkaCachePartition.produceDirectory(location, "test", 0, 0)))
        {
            assertEquals(0L, files.count());
        }
        assertEquals(0L, claims.outstanding());
    }

    @Test
    public void shouldHandRemovedSegmentToClaimsAndCreditItOnlyWhenLastReferenceDrops() throws Exception
    {
        KafkaCachePartition partition = newProducePartition();
        Node first = appendClaimed(partition, 10L);
        writeProduceEntry(partition, first, 11L);
        appendClaimed(partition, 20L);
        long segmentBytes = partition.segmentBytes();
        KafkaCacheSegment held = first.segment().acquire();

        partition.removeAcknowledgedSegments(20L, claims);

        assertEquals(2 * segmentBytes, claims.outstanding());

        held.release();

        assertEquals(segmentBytes, claims.outstanding());
    }

    @Test
    public void shouldNotRemoveHeadSegmentWhenAllAcknowledged() throws Exception
    {
        KafkaCachePartition partition = newProducePartition();
        Node first = appendClaimed(partition, 10L);
        writeProduceEntry(partition, first, 11L);
        Node head = appendClaimed(partition, 20L);
        writeProduceEntry(partition, head, 21L);
        Path headLog = head.segment().logFile().location();

        partition.removeAcknowledgedSegments(Long.MAX_VALUE, claims);

        assertTrue(Files.exists(headLog));
        assertSame(head, partition.head());
        assertEquals(partition.segmentBytes(), claims.outstanding());
    }

    @Test
    public void shouldKeepRemovedSegmentReadableWhileReaderHoldsIt() throws Exception
    {
        KafkaCachePartition partition = newProducePartition();
        Node first = partition.append(10L);
        writeProduceEntry(partition, first, 11L);
        partition.append(20L);
        KafkaCacheSegment held = first.segment().acquire();

        partition.removeAcknowledgedSegments(20L, claims);

        final KafkaCacheEntryFW entry = held.logFile().readBytes(0, new KafkaCacheEntryFW()::wrap);
        assertEquals(11L, entry.offset$());
        held.release();
    }

    @Test
    public void shouldIgnoreOffsetOlderThanOldestSegmentWhenAbortingIfPresent() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        writeProduceEntry(partition, head, 11L);

        partition.seekNotAfter(5L).markAbortedIfPresent(entryRO, 5L);

        assertEquals(CACHE_ENTRY_FLAGS_COMPLETED, head.findEntry(entryRO, 11L).flags());
    }

    @Test
    public void shouldIgnoreUnacknowledgedOffsetOfSegmentRemovedWhenAcknowledged() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node first = partition.append(10L);
        writeProduceEntry(partition, first, 11L);
        Node head = partition.append(20L);
        writeProduceEntry(partition, head, 21L);
        partition.removeAcknowledgedSegments(20L, claims);
        assertSame(head, partition.seekNotBefore(0L));

        partition.seekNotAfter(11L).markAbortedIfPresent(entryRO, 11L);

        assertEquals(CACHE_ENTRY_FLAGS_COMPLETED, head.findEntry(entryRO, 21L).flags());
    }

    @Test
    public void shouldWriteProduceEntryWithPinnedFileContents() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);

        writeProduceEntry(partition, head);

        assertEquals(
            "0b00000000000000d20400000000000007000000000000000000000000000000ffffffffffffffff000000000000ffff" +
            "ffffffffffffffffffffffffffff02000000ffffffff0000046b31000000000500000068656c6c6f0000000010000000" +
            "020000000468310476310468320476320400000000000000380000000000000000000000000000000000000000000000" +
            "000000000000000000000000000000000000000000000000000000000000000000000000",
            hex(head.segment().logFile()));
        assertEquals("0000000001000000", hex(head.segment().indexFile()));
    }

    @Test
    public void shouldWriteProduceEntryWithSingleChannelWritePerFile() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);

        writeProduceEntry(partition, head);

        assertEquals(1, head.segment().logFile().appendCount());
        assertEquals(1, head.segment().indexFile().appendCount());
    }

    @Test
    public void shouldDelimitProduceEntriesByLimit() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);

        writeProduceEntry(partition, head, 11L);
        writeProduceEntry(partition, head, 12L);

        final KafkaCacheFile logFile = head.segment().logFile();
        final KafkaCacheEntryFW first = logFile.readBytes(0, new KafkaCacheEntryFW()::wrap);
        assertEquals(logFile.capacity(), first.limit() * 2);
        final KafkaCacheEntryFW second = logFile.readBytes(first.limit(), new KafkaCacheEntryFW()::wrap);

        assertEquals(11L, first.offset$());
        assertEquals(12L, second.offset$());
        assertEquals(logFile.capacity(), second.limit());
    }

    @Test
    public void shouldAmortizeChannelWritesAcrossManyProduceEntries() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);

        for (int index = 0; index < 100; index++)
        {
            writeProduceEntry(partition, head, 11L + index);
        }

        assertEquals(1, head.segment().logFile().appendCount());
        assertEquals(1, head.segment().indexFile().appendCount());
    }

    @Test
    public void shouldAmortizeChannelWritesAcrossManyEntries() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);

        for (int index = 0; index < 100; index++)
        {
            writeEntry(partition, 11L + index);
        }

        assertEquals(1, head.segment().logFile().appendCount());
        assertEquals(1, head.segment().hashFile().appendCount());
        assertEquals(1, head.segment().keysFile().appendCount());
        assertEquals(1, head.segment().indexFile().appendCount());
    }

    @Test
    public void shouldWriteEntryWithPinnedFileContents() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);

        writeEntry(partition);

        assertEquals(
            "0b00000000000000d2040000000000000700000000000000000000000000000000000000000000000000ffffffffffff" +
            "ffffffffffffffffffffffffffff00000000ffffffff0000046b31000000000500000068656c6c6f0000000010000000" +
            "02000000046831047631046832047632040000000000000000000000",
            hex(head.segment().logFile()));
        assertEquals("00000000f5835d1500000000867b8565000000004b01f714", hex(head.segment().hashFile()));
        assertEquals("00000000f5835d15", hex(head.segment().keysFile()));
        assertEquals("0000000001000000", hex(head.segment().indexFile()));
    }

    @Test
    public void shouldWriteEntryWithSingleChannelWritePerFile() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);

        writeEntry(partition);

        assertEquals(1, head.segment().logFile().appendCount());
        assertEquals(1, head.segment().hashFile().appendCount());
        assertEquals(1, head.segment().keysFile().appendCount());
        assertEquals(1, head.segment().indexFile().appendCount());
    }

    @Test
    public void shouldStreamTransformedValueDirectlyIntoLogFileForProduce() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableInteger valueLimit = new MutableInteger(0);
        MutableInteger trailersClaimMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        OctetsFW value = value(buffer, headers.limit(), "hello");

        UppercasingPipeline pipeline = new UppercasingPipeline();
        KafkaCacheModel transformValue = new KafkaCacheModel(pipeline, transformBuffer);

        int transformed = partition.writeProduceEntryStart(1L, 1L, 0L, 11L, head, entryMark, valueMark, valueLimit,
            trailersClaimMark, 0L, 1L, -1L, (short) 0, 0, KafkaAckMode.NONE, key, 5, 4, headers, 256,
            value, KafkaCacheModel.NONE, transformValue);
        assertNotEquals(-1, transformed);

        int continued = partition.writeProduceEntryContinue(1L, 1L, 0L, COMPLETE, head, entryMark, valueMark, valueLimit,
            value, transformValue, 4);
        assertNotEquals(-1, continued);

        partition.writeProduceEntryFin(head, entryMark, valueLimit, 0L, noHeaders(buffer, 0), false);

        KafkaCacheEntryFW entry = head.segment().logFile().readBytes(entryMark.value, entryRO::wrap);
        assertEquals(7, entry.paddedValue().length());
        assertArrayEquals("HELLO!!".getBytes(UTF_8), bytes(entry.paddedValue().value()));
        assertEquals(1, pipeline.resetCount);

        assertFalse(containsBytes(head.segment().logFile().buffer(), entryMark.value, entry.limit() - entryMark.value,
            "hello".getBytes(UTF_8)));
    }

    @Test
    public void shouldStreamTransformedValueAcrossMultipleFragmentsForProduce() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableInteger valueLimit = new MutableInteger(0);
        MutableInteger trailersClaimMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        OctetsFW firstFragment = value(buffer, headers.limit(), "hel");
        OctetsFW secondFragment = value(buffer, headers.limit() + 3, "lo");

        UppercasingPipeline pipeline = new UppercasingPipeline();
        KafkaCacheModel transformValue = new KafkaCacheModel(pipeline, transformBuffer);

        int transformed = partition.writeProduceEntryStart(1L, 1L, 0L, 11L, head, entryMark, valueMark, valueLimit,
            trailersClaimMark, 0L, 1L, -1L, (short) 0, 0, KafkaAckMode.NONE, key, 5, 4, headers, 256,
            firstFragment, KafkaCacheModel.NONE, transformValue);
        assertNotEquals(-1, transformed);

        assertNotEquals(-1, partition.writeProduceEntryContinue(1L, 1L, 0L, INIT, head, entryMark, valueMark, valueLimit,
            firstFragment, transformValue, 4));
        assertNotEquals(-1, partition.writeProduceEntryContinue(1L, 1L, 0L, FIN, head, entryMark, valueMark, valueLimit,
            secondFragment, transformValue, 4));

        partition.writeProduceEntryFin(head, entryMark, valueLimit, 0L, noHeaders(buffer, 0), false);

        KafkaCacheEntryFW entry = head.segment().logFile().readBytes(entryMark.value, entryRO::wrap);
        assertEquals(7, entry.paddedValue().length());
        assertArrayEquals("HELLO!!".getBytes(UTF_8), bytes(entry.paddedValue().value()));
    }

    @Test
    public void shouldAbortProduceEntryWhenTransformedValueExceedsReservation() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableInteger valueLimit = new MutableInteger(0);
        MutableInteger trailersClaimMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        OctetsFW value = value(buffer, headers.limit(), "hello");

        UppercasingPipeline pipeline = new UppercasingPipeline();
        KafkaCacheModel transformValue = new KafkaCacheModel(pipeline, transformBuffer);

        partition.writeProduceEntryStart(1L, 1L, 0L, 11L, head, entryMark, valueMark, valueLimit,
            trailersClaimMark, 0L, 1L, -1L, (short) 0, 0, KafkaAckMode.NONE, key, 5, 0, headers, 256,
            value, KafkaCacheModel.NONE, transformValue);

        partition.writeProduceEntryContinue(1L, 1L, 0L, COMPLETE, head, entryMark, valueMark, valueLimit,
            value, transformValue, 0);

        int flags = head.segment().logFile().readInt(entryMark.value + KafkaCacheEntryFW.FIELD_OFFSET_FLAGS);
        assertEquals(KafkaCachePartition.CACHE_ENTRY_FLAGS_ABORTED,
            flags & KafkaCachePartition.CACHE_ENTRY_FLAGS_ABORTED);
    }

    @Test
    public void shouldPersistValuePaddingMaxAcrossInitEmptyAndFinEmptyFragmentsForProduce() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableInteger valueLimit = new MutableInteger(0);
        MutableInteger trailersClaimMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        OctetsFW emptyValue = value(buffer, headers.limit(), "");
        OctetsFW payload = value(buffer, headers.limit(), "hello");

        DoublingPipeline pipeline = new DoublingPipeline();
        KafkaCacheModel transformValue = new KafkaCacheModel(pipeline, transformBuffer);

        final int valuePaddingMax = 8;
        partition.writeProduceEntryStart(1L, 1L, 0L, 11L, head, entryMark, valueMark, valueLimit,
            trailersClaimMark, 0L, 1L, -1L, (short) 0, 0, KafkaAckMode.NONE, key, 5, valuePaddingMax, headers, 256,
            emptyValue, KafkaCacheModel.NONE, transformValue);

        // the real HTTP-to-Kafka produce path splits a value across an INIT-flagged fragment with an
        // empty payload, one or more fragments carrying the real bytes, and a FIN-flagged fragment with
        // an empty payload -- reproduce that split here
        assertNotEquals(-1, partition.writeProduceEntryContinue(1L, 1L, 0L, INIT, head, entryMark, valueMark, valueLimit,
            emptyValue, transformValue, valuePaddingMax));

        // this fragment's doubled output (10 bytes) writes past the 5-byte raw-value reservation, into
        // the on-disk valuePaddingMax marker's own position -- corrupting it if a later fragment
        // re-derived valuePaddingMax from disk instead of being handed it directly
        assertNotEquals(-1, partition.writeProduceEntryContinue(1L, 1L, 0L, NONE, head, entryMark, valueMark, valueLimit,
            payload, transformValue, valuePaddingMax));

        assertNotEquals(-1, partition.writeProduceEntryContinue(1L, 1L, 0L, FIN, head, entryMark, valueMark, valueLimit,
            emptyValue, transformValue, valuePaddingMax));

        partition.writeProduceEntryFin(head, entryMark, valueLimit, 0L, noHeaders(buffer, 0), false);

        final int actualLength = 10;
        final int finalPaddingLenAt = valueMark.value + actualLength;
        final int finalPaddingLen = head.segment().logFile().readInt(finalPaddingLenAt);
        assertEquals(5 + valuePaddingMax - actualLength, finalPaddingLen);

        KafkaCacheEntryFW entry = head.segment().logFile().readBytes(entryMark.value, entryRO::wrap);
        assertEquals(actualLength, entry.paddedValue().length());
        assertArrayEquals("hheelllloo".getBytes(UTF_8), bytes(entry.paddedValue().value()));
    }

    @Test
    public void shouldPersistValuePaddingMaxAcrossInitEmptyAndFinEmptyFragmentsForPopulate() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableInteger valueLimit = new MutableInteger(0);
        MutableInteger headersMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        OctetsFW emptyValue = value(buffer, headers.limit(), "");
        OctetsFW payload = value(buffer, headers.limit(), "hello");

        DoublingPipeline pipeline = new DoublingPipeline();
        KafkaCacheModel transformValue = new KafkaCacheModel(pipeline, transformBuffer);
        KafkaCacheTrailerEnvelope valueEnvelope = new KafkaCacheTrailerEnvelope();

        final int valuePaddingMax = 8;
        partition.writeEntryStart(null, 1L, 1L, 0L, 11L, entryMark, valueMark, valueLimit, headersMark, 0L,
            KafkaTimestampType.ADVISORY, -1L, key, 5, valuePaddingMax, headers.sizeof(), 256, null, 0x00,
            KafkaDeltaType.NONE, emptyValue, KafkaCacheModel.NONE, transformValue, new KafkaCacheKeyEnvelope(),
            valueEnvelope, false);

        assertNotEquals(-1, partition.writeEntryContinue(1L, 1L, 0L, INIT, entryMark, valueMark, valueLimit,
            emptyValue, transformValue, valuePaddingMax));
        assertNotEquals(-1, partition.writeEntryContinue(1L, 1L, 0L, NONE, entryMark, valueMark, valueLimit,
            payload, transformValue, valuePaddingMax));
        assertNotEquals(-1, partition.writeEntryContinue(1L, 1L, 0L, FIN, entryMark, valueMark, valueLimit,
            emptyValue, transformValue, valuePaddingMax));

        partition.writeEntryFinish(headers, KafkaDeltaType.NONE, entryMark, valueMark, headersMark, headers.sizeof(),
            transformValue, valueEnvelope, 256);

        KafkaCacheEntryFW entry = head.segment().logFile().readBytes(entryMark.value, entryRO::wrap);
        assertEquals(10, entry.paddedValue().length());
        assertArrayEquals("hheelllloo".getBytes(UTF_8), bytes(entry.paddedValue().value()));
        assertEquals(0, entry.headers().fieldCount());
        assertEquals(0, entry.trailers().fieldCount());
    }

    @Test
    public void shouldNotWriteEntryBeyondSegmentLimitForPopulate() throws Exception
    {
        Path location = tempFolder.newFolder().toPath();
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        config.segmentBytes = 1024;
        config.segmentIndexBytes = 4096;
        KafkaCachePartition partition = new KafkaCachePartition(Clock.systemUTC(), location, config, "cache", "test", 0, 65536,
            long[]::new);

        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableInteger valueLimit = new MutableInteger(0);
        MutableInteger headersMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(ByteBuffer.allocate(1024));

        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = headers(buffer, key.limit(), "h1", "v1", "h2", "v2");
        final int headersMax = KafkaCachePartition.headersSizeMax(headers.sizeof() - Integer.BYTES * 2 + 1 + 3);

        for (int length = 0; length < 200; length++)
        {
            final long offset = 11L + length;
            final OctetsFW value = value(buffer, headers.limit(), "x".repeat(length));

            final Node head = partition.newHeadIfNecessary(offset, key, length, 0, headersMax, 0);
            partition.writeEntryStart(null, 1L, 1L, 0L, offset, entryMark, valueMark, valueLimit, headersMark, 0L,
                KafkaTimestampType.ADVISORY, -1L, key, length, 0, headersMax, 256, null, 0x00,
                KafkaDeltaType.NONE, value, KafkaCacheModel.NONE, KafkaCacheModel.NONE, new KafkaCacheKeyEnvelope(),
                new KafkaCacheTrailerEnvelope(), false);
            partition.writeEntryContinue(1L, 1L, 0L, COMPLETE, entryMark, valueMark, valueLimit, value,
                KafkaCacheModel.NONE, 0);
            partition.writeEntryFinish(headers, KafkaDeltaType.NONE, entryMark, valueMark, headersMark, headersMax,
                KafkaCacheModel.NONE, new KafkaCacheTrailerEnvelope(), 256);

            final KafkaCacheFile logFile = head.segment().logFile();
            final KafkaCacheEntryFW entry = logFile.readBytes(entryMark.value, entryRO::wrap);
            assertEquals("entry " + offset + " ends at the log capacity", logFile.capacity(), entry.limit());
            assertTrue("log within segment bytes", logFile.capacity() <= config.segmentBytes);
        }
    }

    private static boolean containsBytes(
        DirectBufferEx haystack,
        int offset,
        int length,
        byte[] needle)
    {
        outer:
        for (int i = 0; i <= length - needle.length; i++)
        {
            for (int j = 0; j < needle.length; j++)
            {
                if (haystack.getByte(offset + i + j) != needle[j])
                {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    // uppercases ASCII input and appends "!!" once complete, so a test can distinguish transformed
    // (longer, uppercase) output from the raw bytes it must never leave behind in logFile
    private static final class UppercasingPipeline implements ModelPipeline
    {
        private final ModelPipelineResult result = new ModelPipelineResult();
        private int resetCount;

        @Override
        public ModelPipelineResult transform(
            long traceId,
            long bindingId,
            long authorization,
            int flags,
            DirectBufferEx src,
            int srcIndex,
            int srcLimit,
            MutableDirectBufferEx dst,
            int dstIndex,
            int dstLimit)
        {
            final int length = srcLimit - srcIndex;
            for (int i = 0; i < length; i++)
            {
                byte value = src.getByte(srcIndex + i);
                if (value >= 'a' && value <= 'z')
                {
                    value -= 32;
                }
                dst.putByte(dstIndex + i, value);
            }

            int produced = length;
            final boolean fin = hasFin(flags);
            if (fin)
            {
                dst.putByte(dstIndex + length, (byte) '!');
                dst.putByte(dstIndex + length + 1, (byte) '!');
                produced += 2;
            }

            final ModelStatus status = fin ? ModelStatus.COMPLETE : ModelStatus.UNDERFLOW;
            return result.set(status, length, produced);
        }

        @Override
        public boolean identity()
        {
            return false;
        }

        @Override
        public boolean deterministic()
        {
            return true;
        }

        @Override
        public void reset()
        {
            resetCount++;
        }
    }

    // doubles every input byte, so a fragment's output can exceed the raw-value reservation entirely
    // within that one fragment -- a test can then split an empty INIT fragment, this fragment, and an
    // empty FIN fragment across three separate calls to prove valuePaddingMax survives the split
    private static final class DoublingPipeline implements ModelPipeline
    {
        private final ModelPipelineResult result = new ModelPipelineResult();

        @Override
        public ModelPipelineResult transform(
            long traceId,
            long bindingId,
            long authorization,
            int flags,
            DirectBufferEx src,
            int srcIndex,
            int srcLimit,
            MutableDirectBufferEx dst,
            int dstIndex,
            int dstLimit)
        {
            final int length = srcLimit - srcIndex;
            for (int i = 0; i < length; i++)
            {
                byte value = src.getByte(srcIndex + i);
                dst.putByte(dstIndex + i * 2, value);
                dst.putByte(dstIndex + i * 2 + 1, value);
            }

            final int produced = length * 2;
            final boolean fin = hasFin(flags);
            final ModelStatus status = fin ? ModelStatus.COMPLETE : ModelStatus.UNDERFLOW;
            return result.set(status, length, produced);
        }

        @Override
        public boolean identity()
        {
            return false;
        }

        @Override
        public boolean deterministic()
        {
            return true;
        }

        @Override
        public void reset()
        {
        }
    }

    @Test
    public void shouldTransformValueWithDecodeModel() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaKeyFW key = key(buffer, "abc");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        OctetsFW value = value(buffer, headers.limit(), "hello");

        KafkaCacheTrailerEnvelope valueEnvelope = new KafkaCacheTrailerEnvelope();
        KafkaCacheModel transformValue = KafkaCacheModel.writer(handler(5), ModelTransform.NONE, valueEnvelope, transformBuffer);

        partition.writeEntry(null, 1L, 1L, 0L, 11L, entryMark, valueMark, 0L, KafkaTimestampType.ADVISORY, -1L,
            key, headers, value, 0x00, KafkaDeltaType.NONE, KafkaCacheModel.NONE, transformValue,
            new KafkaCacheKeyEnvelope(), valueEnvelope, 256, false);

        KafkaCacheEntryFW entry = head.segment().logFile().readBytes(entryMark.value, entryRO::wrap);
        assertEquals(5, entry.paddedValue().length());
        assertArrayEquals("hello".getBytes(UTF_8), bytes(entry.paddedValue().value()));
    }

    @Test
    public void shouldStreamTransformedValueDirectlyIntoLogFileForPopulate() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableInteger valueLimit = new MutableInteger(0);
        MutableInteger headersMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        OctetsFW value = value(buffer, headers.limit(), "hello");

        UppercasingPipeline pipeline = new UppercasingPipeline();
        KafkaCacheModel transformValue = new KafkaCacheModel(pipeline, transformBuffer);
        KafkaCacheTrailerEnvelope valueEnvelope = new KafkaCacheTrailerEnvelope();

        partition.writeEntryStart(null, 1L, 1L, 0L, 11L, entryMark, valueMark, valueLimit, headersMark, 0L,
            KafkaTimestampType.ADVISORY, -1L, key, 5, 4, headers.sizeof(), 256, null, 0x00, KafkaDeltaType.NONE,
            value, KafkaCacheModel.NONE, transformValue, new KafkaCacheKeyEnvelope(), valueEnvelope, false);

        assertNotEquals(-1, partition.writeEntryContinue(1L, 1L, 0L, COMPLETE, entryMark, valueMark, valueLimit,
            value, transformValue, 4));

        partition.writeEntryFinish(headers, KafkaDeltaType.NONE, entryMark, valueMark, headersMark, headers.sizeof(),
            transformValue, valueEnvelope, 256);

        KafkaCacheEntryFW entry = head.segment().logFile().readBytes(entryMark.value, entryRO::wrap);
        assertEquals(7, entry.paddedValue().length());
        assertArrayEquals("HELLO!!".getBytes(UTF_8), bytes(entry.paddedValue().value()));
        assertEquals(1, pipeline.resetCount);

        assertFalse(containsBytes(head.segment().logFile().buffer(), entryMark.value, entry.limit() - entryMark.value,
            "hello".getBytes(UTF_8)));
    }

    @Test
    public void shouldStreamTransformedValueAcrossMultipleFragmentsForPopulate() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableInteger valueLimit = new MutableInteger(0);
        MutableInteger headersMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        OctetsFW firstFragment = value(buffer, headers.limit(), "hel");
        OctetsFW secondFragment = value(buffer, headers.limit() + 3, "lo");

        UppercasingPipeline pipeline = new UppercasingPipeline();
        KafkaCacheModel transformValue = new KafkaCacheModel(pipeline, transformBuffer);
        KafkaCacheTrailerEnvelope valueEnvelope = new KafkaCacheTrailerEnvelope();

        partition.writeEntryStart(null, 1L, 1L, 0L, 11L, entryMark, valueMark, valueLimit, headersMark, 0L,
            KafkaTimestampType.ADVISORY, -1L, key, 5, 4, headers.sizeof(), 256, null, 0x00, KafkaDeltaType.NONE,
            firstFragment, KafkaCacheModel.NONE, transformValue, new KafkaCacheKeyEnvelope(), valueEnvelope, false);

        assertNotEquals(-1, partition.writeEntryContinue(1L, 1L, 0L, INIT, entryMark, valueMark, valueLimit,
            firstFragment, transformValue, 4));
        assertNotEquals(-1, partition.writeEntryContinue(1L, 1L, 0L, FIN, entryMark, valueMark, valueLimit,
            secondFragment, transformValue, 4));

        partition.writeEntryFinish(headers, KafkaDeltaType.NONE, entryMark, valueMark, headersMark, headers.sizeof(),
            transformValue, valueEnvelope, 256);

        KafkaCacheEntryFW entry = head.segment().logFile().readBytes(entryMark.value, entryRO::wrap);
        assertEquals(7, entry.paddedValue().length());
        assertArrayEquals("HELLO!!".getBytes(UTF_8), bytes(entry.paddedValue().value()));
    }

    @Test
    public void shouldAbortEntryWhenTransformedValueExceedsReservation() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableInteger valueLimit = new MutableInteger(0);
        MutableInteger headersMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        OctetsFW value = value(buffer, headers.limit(), "hello");

        UppercasingPipeline pipeline = new UppercasingPipeline();
        KafkaCacheModel transformValue = new KafkaCacheModel(pipeline, transformBuffer);
        KafkaCacheTrailerEnvelope valueEnvelope = new KafkaCacheTrailerEnvelope();

        partition.writeEntryStart(null, 1L, 1L, 0L, 11L, entryMark, valueMark, valueLimit, headersMark, 0L,
            KafkaTimestampType.ADVISORY, -1L, key, 5, 0, headers.sizeof(), 256, null, 0x00, KafkaDeltaType.NONE,
            value, KafkaCacheModel.NONE, transformValue, new KafkaCacheKeyEnvelope(), valueEnvelope, false);

        partition.writeEntryContinue(1L, 1L, 0L, COMPLETE, entryMark, valueMark, valueLimit, value, transformValue, 0);

        partition.writeEntryFinish(headers, KafkaDeltaType.NONE, entryMark, valueMark, headersMark, headers.sizeof(),
            transformValue, valueEnvelope, 256);

        int flags = head.segment().logFile().readInt(entryMark.value + KafkaCacheEntryFW.FIELD_OFFSET_FLAGS);
        assertEquals(KafkaCachePartition.CACHE_ENTRY_FLAGS_ABORTED,
            flags & KafkaCachePartition.CACHE_ENTRY_FLAGS_ABORTED);

        KafkaCacheEntryFW entry = head.segment().logFile().readBytes(entryMark.value, entryRO::wrap);
        assertEquals(0, entry.headers().sizeof() - headers.sizeof());
        assertTrue(entry.trailers().isEmpty());
    }

    @Test
    public void shouldSizeValueReservationFromFullValueLengthNotFirstFragment() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableInteger valueLimit = new MutableInteger(0);
        MutableInteger trailersClaimMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        OctetsFW firstFragment = value(buffer, headers.limit(), "he");
        int valueLength = 5;

        KafkaCacheTrailerEnvelope valueEnvelope = new KafkaCacheTrailerEnvelope();
        KafkaCacheModel transformValue =
            KafkaCacheModel.writer(paddingHandler(), ModelTransform.NONE, valueEnvelope, transformBuffer);

        int valuePaddingMax = transformValue.padding(firstFragment.buffer(), firstFragment.offset(), valueLength);

        partition.writeProduceEntryStart(1L, 1L, 0L, 11L, head, entryMark, valueMark, valueLimit,
            trailersClaimMark, 0L, 1L, -1L, (short) 0, 0, KafkaAckMode.NONE, key, valueLength, valuePaddingMax, headers, 256,
            firstFragment, KafkaCacheModel.NONE, transformValue);

        final int paddingLenAt = valueMark.value + valueLength;
        final int reservedPadding = head.segment().logFile().readInt(paddingLenAt);
        assertEquals(valueLength * 2, reservedPadding);
    }

    @Test
    public void shouldAbortEntryWhenValueRejected() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaKeyFW key = key(buffer, "abc");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        OctetsFW value = value(buffer, headers.limit(), "hello");

        KafkaCacheTrailerEnvelope valueEnvelope = new KafkaCacheTrailerEnvelope();
        KafkaCacheModel transformValue = KafkaCacheModel.writer(handler(99), ModelTransform.NONE, valueEnvelope, transformBuffer);

        partition.writeEntry(null, 1L, 1L, 0L, 11L, entryMark, valueMark, 0L, KafkaTimestampType.ADVISORY, -1L,
            key, headers, value, 0x00, KafkaDeltaType.NONE, KafkaCacheModel.NONE, transformValue,
            new KafkaCacheKeyEnvelope(), valueEnvelope, 256, false);

        int flags = head.segment().logFile().readInt(entryMark.value + KafkaCacheEntryFW.FIELD_OFFSET_FLAGS);
        assertEquals(KafkaCachePartition.CACHE_ENTRY_FLAGS_ABORTED,
            flags & KafkaCachePartition.CACHE_ENTRY_FLAGS_ABORTED);
    }

    @Test
    public void shouldExtractKeyAndHeader() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaKeyFW key = key(buffer, "key1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        OctetsFW value = value(buffer, headers.limit(), "regionEast");

        KafkaCacheKeyEnvelope keyEnvelope = new KafkaCacheKeyEnvelope();
        KafkaCacheTrailerEnvelope valueEnvelope = new KafkaCacheTrailerEnvelope();
        ModelTransform keyTransform = new KafkaExtractTransform("$.key", KafkaCacheKeyEnvelope.NAME, keyEnvelope);
        ModelTransform valueTransform = new KafkaExtractTransform("$.region", "region", valueEnvelope);
        KafkaCacheModel transformKey =
            KafkaCacheModel.writer(extractingHandler("$.key"), keyTransform, keyEnvelope, transformBuffer);
        KafkaCacheModel transformValue =
            KafkaCacheModel.writer(extractingHandler("$.region"), valueTransform, valueEnvelope, transformBuffer);

        partition.writeEntry(null, 1L, 1L, 0L, 11L, entryMark, valueMark, 0L, KafkaTimestampType.ADVISORY, -1L,
            key, headers, value, 0x00, KafkaDeltaType.NONE, transformKey, transformValue, keyEnvelope, valueEnvelope,
            256, false);

        KafkaCacheEntryFW entry = head.segment().logFile().readBytes(entryMark.value, entryRO::wrap);

        KafkaCachePaddedKeyFW paddedKey = entry.paddedKey();
        assertArrayEquals("key1".getBytes(UTF_8), bytes(paddedKey.key().value()));

        MutableInteger trailerCount = new MutableInteger(0);
        entry.trailers().forEach(trailer ->
        {
            trailerCount.value++;
            assertArrayEquals("region".getBytes(UTF_8), bytes(trailer.name()));
            assertArrayEquals("regionEast".getBytes(UTF_8), bytes(trailer.value()));
        });
        assertEquals(1, trailerCount.value);
    }

    @Test
    public void shouldExtractHeaderAcrossSequentialEntriesReusingSameEnvelope() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaCacheTrailerEnvelope valueEnvelope = new KafkaCacheTrailerEnvelope();
        ModelTransform valueTransform = new KafkaExtractTransform("$.region", "region", valueEnvelope);
        KafkaCacheModel transformValue =
            KafkaCacheModel.writer(extractingHandler("$.region"), valueTransform, valueEnvelope, transformBuffer);

        KafkaKeyFW key1 = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers1 = noHeaders(buffer, key1.limit());
        OctetsFW value1 = value(buffer, headers1.limit(), "east");

        partition.writeEntry(null, 1L, 1L, 0L, 11L, entryMark, valueMark, 0L, KafkaTimestampType.ADVISORY, -1L,
            key1, headers1, value1, 0x00, KafkaDeltaType.NONE, KafkaCacheModel.NONE, transformValue,
            new KafkaCacheKeyEnvelope(), valueEnvelope, 256, false);

        assertEquals("east", trailerValue(head, entryMark));

        KafkaKeyFW key2 = key(buffer, "k2");
        Array32FW<KafkaHeaderFW> headers2 = noHeaders(buffer, key2.limit());
        OctetsFW value2 = value(buffer, headers2.limit(), "west");

        partition.writeEntry(null, 1L, 1L, 0L, 12L, entryMark, valueMark, 0L, KafkaTimestampType.ADVISORY, -1L,
            key2, headers2, value2, 0x00, KafkaDeltaType.NONE, KafkaCacheModel.NONE, transformValue,
            new KafkaCacheKeyEnvelope(), valueEnvelope, 256, false);

        assertEquals("west", trailerValue(head, entryMark));
    }

    @Test
    public void shouldAbortEntryWhenKeyOverrideExceedsReservedPadding() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        OctetsFW value = value(buffer, headers.limit(), "hello");

        KafkaCacheKeyEnvelope keyEnvelope = new KafkaCacheKeyEnvelope();
        ModelTransform keyTransform = new KafkaExtractTransform("$.id", KafkaCacheKeyEnvelope.NAME, keyEnvelope);
        KafkaCacheModel transformKey = KafkaCacheModel.writer(
            fieldsHandler("$.id", "this-override-is-much-longer-than-the-original-key"), keyTransform, keyEnvelope,
            transformBuffer);

        partition.writeEntry(null, 1L, 1L, 0L, 11L, entryMark, valueMark, 0L, KafkaTimestampType.ADVISORY, -1L,
            key, headers, value, 0x00, KafkaDeltaType.NONE, transformKey, KafkaCacheModel.NONE, keyEnvelope,
            new KafkaCacheTrailerEnvelope(), 256, false);

        int flags = head.segment().logFile().readInt(entryMark.value + KafkaCacheEntryFW.FIELD_OFFSET_FLAGS);
        assertEquals(KafkaCachePartition.CACHE_ENTRY_FLAGS_ABORTED,
            flags & KafkaCachePartition.CACHE_ENTRY_FLAGS_ABORTED);
    }

    @Test
    public void shouldAbortEntryWhenExtractedHeadersOverflowClaimedBlock() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        OctetsFW value = value(buffer, headers.limit(), "regionEast");

        KafkaCacheTrailerEnvelope valueEnvelope = new KafkaCacheTrailerEnvelope();
        ModelTransform valueTransform = new KafkaExtractTransform("$.region", "region", valueEnvelope);
        KafkaCacheModel transformValue =
            KafkaCacheModel.writer(extractingHandler("$.region"), valueTransform, valueEnvelope, transformBuffer);

        partition.writeEntry(null, 1L, 1L, 0L, 11L, entryMark, valueMark, 0L, KafkaTimestampType.ADVISORY, -1L,
            key, headers, value, 0x00, KafkaDeltaType.NONE, KafkaCacheModel.NONE, transformValue,
            new KafkaCacheKeyEnvelope(), valueEnvelope, 16, false);

        int flags = head.segment().logFile().readInt(entryMark.value + KafkaCacheEntryFW.FIELD_OFFSET_FLAGS);
        assertEquals(KafkaCachePartition.CACHE_ENTRY_FLAGS_ABORTED,
            flags & KafkaCachePartition.CACHE_ENTRY_FLAGS_ABORTED);
    }

    private String trailerValue(
        Node head,
        MutableInteger entryMark)
    {
        KafkaCacheEntryFW entry = head.segment().logFile().readBytes(entryMark.value, entryRO::wrap);
        StringBuilder trailer = new StringBuilder();
        entry.trailers().forEach(t -> trailer.append(t.value().buffer().getStringWithoutLengthUtf8(t.value().offset(),
            t.value().sizeof())));
        return trailer.toString();
    }

    @Test
    public void shouldExtractHeaderAfterNullKeyEntry() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaCacheTrailerEnvelope valueEnvelope = new KafkaCacheTrailerEnvelope();
        ModelTransform valueTransform = new KafkaExtractTransform("$.region", "region", valueEnvelope);
        KafkaCacheModel transformValue =
            KafkaCacheModel.writer(extractingHandler("$.region"), valueTransform, valueEnvelope, transformBuffer);

        KafkaKeyFW nullKey = new OctetsFW().wrap(new UnsafeBufferEx(new byte[] { 0x00 }), 0, 1)
            .get(new KafkaKeyFW()::wrap);
        Array32FW<KafkaHeaderFW> headers1 = noHeaders(buffer, 0);
        OctetsFW value1 = value(buffer, headers1.limit(), "east");

        partition.writeEntry(null, 1L, 1L, 0L, 11L, entryMark, valueMark, 0L, KafkaTimestampType.ADVISORY, -1L,
            nullKey, headers1, value1, 0x00, KafkaDeltaType.NONE, KafkaCacheModel.NONE, transformValue,
            new KafkaCacheKeyEnvelope(), valueEnvelope, 256, false);

        assertEquals("east", trailerValue(head, entryMark));

        KafkaKeyFW realKey = key(buffer, "key1");
        Array32FW<KafkaHeaderFW> headers2 = noHeaders(buffer, realKey.limit());
        OctetsFW value2 = value(buffer, headers2.limit(), "west");

        partition.writeEntry(null, 1L, 1L, 0L, 12L, entryMark, valueMark, 0L, KafkaTimestampType.ADVISORY, -1L,
            realKey, headers2, value2, 0x00, KafkaDeltaType.NONE, KafkaCacheModel.NONE, transformValue,
            new KafkaCacheKeyEnvelope(), valueEnvelope, 256, false);

        int flags = head.segment().logFile().readInt(entryMark.value + KafkaCacheEntryFW.FIELD_OFFSET_FLAGS);
        assertEquals(0, flags & KafkaCachePartition.CACHE_ENTRY_FLAGS_ABORTED);
        assertEquals("west", trailerValue(head, entryMark));
    }

    @Test
    public void shouldExtractKeyFromOneFieldOfAStructuredKey() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaKeyFW key = key(buffer, "tenantA/id42/euw1");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        OctetsFW value = value(buffer, headers.limit(), "payload");

        KafkaCacheKeyEnvelope keyEnvelope = new KafkaCacheKeyEnvelope();
        ModelTransform keyTransform = new KafkaExtractTransform("$.id", KafkaCacheKeyEnvelope.NAME, keyEnvelope);

        // the key's model surfaces the extracted field between two others, so the entry key is only right
        // if the fields the traversal merely surfaces stay out of the key lane
        KafkaCacheModel transformKey = KafkaCacheModel.writer(
            fieldsHandler("$.tenant", "tenantA", "$.id", "id42", "$.zone", "euw1"), keyTransform, keyEnvelope, transformBuffer);

        partition.writeEntry(null, 1L, 1L, 0L, 11L, entryMark, valueMark, 0L, KafkaTimestampType.ADVISORY, -1L,
            key, headers, value, 0x00, KafkaDeltaType.NONE, transformKey, KafkaCacheModel.NONE, keyEnvelope,
            new KafkaCacheTrailerEnvelope(), 256, false);

        KafkaCacheEntryFW entry = head.segment().logFile().readBytes(entryMark.value, entryRO::wrap);

        assertArrayEquals("id42".getBytes(UTF_8), bytes(entry.paddedKey().key().value()));
    }

    @Test
    public void shouldIsolateInterleavedStreams() throws Exception
    {
        KafkaCachePartition partition = newPartition();
        Node head = partition.append(10L);
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaCacheTrailerEnvelope envelopeA = new KafkaCacheTrailerEnvelope();
        KafkaCacheTrailerEnvelope envelopeB = new KafkaCacheTrailerEnvelope();
        KafkaCacheModel transformValueA = KafkaCacheModel.writer(extractingHandler("$.region"),
            new KafkaExtractTransform("$.region", "region", envelopeA), envelopeA, transformBuffer);
        KafkaCacheModel transformValueB = KafkaCacheModel.writer(extractingHandler("$.region"),
            new KafkaExtractTransform("$.region", "region", envelopeB), envelopeB, transformBuffer);

        assertEquals("AAA", writeAndReadTrailer(partition, head, entryMark, valueMark, buffer, 11L, "AAA",
            transformValueA, envelopeA));
        assertEquals("BBBB", writeAndReadTrailer(partition, head, entryMark, valueMark, buffer, 12L, "BBBB",
            transformValueB, envelopeB));
        assertEquals("CC", writeAndReadTrailer(partition, head, entryMark, valueMark, buffer, 13L, "CC",
            transformValueA, envelopeA));
    }

    private String writeAndReadTrailer(
        KafkaCachePartition partition,
        Node head,
        MutableInteger entryMark,
        MutableInteger valueMark,
        MutableDirectBufferEx buffer,
        long offset,
        String valueText,
        KafkaCacheModel transformValue,
        KafkaCacheTrailerEnvelope valueEnvelope)
    {
        KafkaKeyFW key = key(buffer, "k");
        Array32FW<KafkaHeaderFW> headers = noHeaders(buffer, key.limit());
        OctetsFW value = value(buffer, headers.limit(), valueText);

        partition.writeEntry(null, 1L, 1L, 0L, offset, entryMark, valueMark, 0L, KafkaTimestampType.ADVISORY, -1L,
            key, headers, value, 0x00, KafkaDeltaType.NONE, KafkaCacheModel.NONE, transformValue,
            new KafkaCacheKeyEnvelope(), valueEnvelope, 256, false);

        KafkaCacheEntryFW entry = head.segment().logFile().readBytes(entryMark.value, entryRO::wrap);
        StringBuilder trailer = new StringBuilder();
        entry.trailers().forEach(t -> trailer.append(t.value().buffer().getStringWithoutLengthUtf8(t.value().offset(),
            t.value().sizeof())));
        return trailer.toString();
    }

    private KafkaCachePartition newProducePartition() throws Exception
    {
        Path location = tempFolder.newFolder().toPath();
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        config.segmentBytes = 1 << 20;
        config.segmentIndexBytes = 1 << 16;
        return new KafkaCachePartition(Clock.systemUTC(), location, config, "cache",
            "test", 0, 65536, long[]::new, 0);
    }

    private KafkaCachePartition newPartition() throws Exception
    {
        Path location = tempFolder.newFolder().toPath();
        KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());
        return new KafkaCachePartition(Clock.systemUTC(), location, config, "cache", "test", 0, 65536, long[]::new);
    }

    private static TestModelHandler handler(
        int length)
    {
        return new TestModelHandler(new TestModelConfig(length, emptyList(), true));
    }

    // a model that copies the value through and surfaces it whole under one path, standing in for a real
    // model that surfaces the field an extract transform is configured to watch
    private static ModelHandler extractingHandler(
        String path)
    {
        return handler(new String[] { path, null });
    }

    // a model that copies the value through and surfaces the given path/value pairs as its fields, so a
    // test can place the extracted field among others the traversal also surfaces
    private static ModelHandler fieldsHandler(
        String... pathsAndValues)
    {
        return handler(pathsAndValues);
    }

    // a model whose declared framing padding scales with the length it is given, so a test can prove a
    // reservation is sized from the full declared value length, not just the first DATA fragment
    private static ModelHandler paddingHandler()
    {
        return new ModelHandler()
        {
            @Override
            public ModelPipeline supplyDecoder(
                ModelEnvelope envelope,
                ModelTransform transform,
                ModelCache cache)
            {
                return new PaddingPipeline();
            }

            @Override
            public ModelPipeline supplyEncoder(
                ModelEnvelope envelope,
                ModelTransform transform)
            {
                return supplyDecoder(envelope, transform, ModelCache.NONE);
            }
        };
    }

    private static ModelHandler handler(
        String[] pathsAndValues)
    {
        return new ModelHandler()
        {
            @Override
            public ModelPipeline supplyDecoder(
                ModelEnvelope envelope,
                ModelTransform transform,
                ModelCache cache)
            {
                return new ExtractingPipeline(transform, pathsAndValues);
            }

            @Override
            public ModelPipeline supplyEncoder(
                ModelEnvelope envelope,
                ModelTransform transform)
            {
                return supplyDecoder(envelope, transform, ModelCache.NONE);
            }
        };
    }

    private static KafkaKeyFW key(
        MutableDirectBufferEx buffer,
        String text)
    {
        byte[] bytes = text.getBytes(UTF_8);
        return new KafkaKeyFW.Builder().wrap(buffer, 0, buffer.capacity())
            .length(bytes.length)
            .value(k -> k.set(bytes))
            .build();
    }

    private void writeProduceEntry(
        KafkaCachePartition partition,
        Node head)
    {
        writeProduceEntry(partition, head, 11L);
    }

    private void writeProduceEntry(
        KafkaCachePartition partition,
        Node head,
        long offset)
    {
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableInteger valueLimit = new MutableInteger(0);
        MutableInteger trailersClaimMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[1024]);

        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = headers(buffer, key.limit(), "h1", "v1", "h2", "v2");
        OctetsFW value = value(buffer, headers.limit(), "hello");

        partition.writeProduceEntryStart(1L, 1L, 0L, offset, head, entryMark, valueMark, valueLimit, trailersClaimMark,
            1234L, 7L, -1L, (short) 0, 0, KafkaAckMode.NONE, key, 5, 0, headers, 32, value,
            KafkaCacheModel.NONE, KafkaCacheModel.NONE);
        partition.writeProduceEntryContinue(1L, 1L, 0L, COMPLETE, head, entryMark, valueMark, valueLimit, value,
            KafkaCacheModel.NONE, 0);
        partition.writeProduceEntryFin(head, entryMark, valueLimit, 0L, noHeaders(buffer, 0), false);
    }

    private void writeEntry(
        KafkaCachePartition partition)
    {
        writeEntry(partition, 11L);
    }

    private void writeEntry(
        KafkaCachePartition partition,
        long offset)
    {
        MutableInteger entryMark = new MutableInteger(0);
        MutableInteger valueMark = new MutableInteger(0);
        MutableDirectBufferEx buffer = new UnsafeBufferEx(ByteBuffer.allocate(1024));

        KafkaKeyFW key = key(buffer, "k1");
        Array32FW<KafkaHeaderFW> headers = headers(buffer, key.limit(), "h1", "v1", "h2", "v2");
        OctetsFW value = value(buffer, headers.limit(), "hello");

        partition.writeEntry(null, 1L, 1L, 0L, offset, entryMark, valueMark, 1234L, KafkaTimestampType.ADVISORY, 7L,
            key, headers, value, 0x00, KafkaDeltaType.NONE, KafkaCacheModel.NONE, KafkaCacheModel.NONE,
            new KafkaCacheKeyEnvelope(), new KafkaCacheTrailerEnvelope(), 32, false);
    }

    private static String hex(
        KafkaCacheFile file)
    {
        final StringBuilder hex = new StringBuilder();
        for (int index = 0; index < file.capacity(); index++)
        {
            hex.append(String.format("%02x", file.buffer().getByte(index)));
        }
        return hex.toString();
    }

    private static Array32FW<KafkaHeaderFW> headers(
        MutableDirectBufferEx buffer,
        int offset,
        String... namesAndValues)
    {
        final Array32FW.Builder<KafkaHeaderFW.Builder, KafkaHeaderFW> builder =
            new Array32FW.Builder<>(new KafkaHeaderFW.Builder(), new KafkaHeaderFW())
                .wrap(buffer, offset, buffer.capacity());
        for (int index = 0; index < namesAndValues.length; index += 2)
        {
            final byte[] name = namesAndValues[index].getBytes(UTF_8);
            final byte[] value = namesAndValues[index + 1].getBytes(UTF_8);
            builder.item(h -> h.nameLen(name.length).name(n -> n.set(name)).valueLen(value.length).value(v -> v.set(value)));
        }
        return builder.build();
    }

    private static Array32FW<KafkaHeaderFW> noHeaders(
        MutableDirectBufferEx buffer,
        int offset)
    {
        return new Array32FW.Builder<>(new KafkaHeaderFW.Builder(), new KafkaHeaderFW())
            .wrap(buffer, offset, buffer.capacity())
            .build();
    }

    private static OctetsFW value(
        MutableDirectBufferEx buffer,
        int offset,
        String text)
    {
        return new OctetsFW.Builder()
            .wrap(buffer, offset, buffer.capacity())
            .set(text.getBytes(UTF_8))
            .build();
    }

    private static byte[] bytes(
        OctetsFW octets)
    {
        byte[] result = new byte[octets.sizeof()];
        octets.buffer().getBytes(octets.offset(), result);
        return result;
    }

    private static final class ExtractingPipeline implements ModelPipeline
    {
        private final ModelFieldBridge bridge;
        private final String[] pathsAndValues;
        private final MutableDirectBufferEx field = new UnsafeBufferEx(new byte[64]);
        private final ModelPipelineResult result = new ModelPipelineResult();

        // each pair is a path and the value to surface it with, a null value meaning the whole source
        private ExtractingPipeline(
            ModelTransform transform,
            String[] pathsAndValues)
        {
            this.bridge = new ModelFieldBridge(transform);
            this.pathsAndValues = pathsAndValues;
        }

        @Override
        public ModelPipelineResult transform(
            long traceId,
            long bindingId,
            long authorization,
            int flags,
            DirectBufferEx src,
            int srcIndex,
            int srcLimit,
            MutableDirectBufferEx dst,
            int dstIndex,
            int dstLimit)
        {
            final int srcLength = srcLimit - srcIndex;
            dst.putBytes(dstIndex, src, srcIndex, srcLength);

            bridge.start(authorization);
            for (int index = 0; index < pathsAndValues.length; index += 2)
            {
                final String text = pathsAndValues[index + 1];
                if (text == null)
                {
                    bridge.field(pathsAndValues[index], src, srcIndex, srcLength);
                }
                else
                {
                    final byte[] value = text.getBytes(UTF_8);
                    field.putBytes(0, value);
                    bridge.field(pathsAndValues[index], field, 0, value.length);
                }
            }
            bridge.end();

            return result.set(ModelStatus.COMPLETE, srcLength, srcLength);
        }

        @Override
        public boolean identity()
        {
            return false;
        }

        @Override
        public boolean deterministic()
        {
            return true;
        }

        @Override
        public void reset()
        {
        }
    }

    // a pipeline whose declared padding scales with the length it is given, so a test can distinguish a
    // reservation sized from the first DATA fragment's length from one sized from the full declared value
    private static final class PaddingPipeline implements ModelPipeline
    {
        @Override
        public ModelPipelineResult transform(
            long traceId,
            long bindingId,
            long authorization,
            int flags,
            DirectBufferEx src,
            int srcIndex,
            int srcLimit,
            MutableDirectBufferEx dst,
            int dstIndex,
            int dstLimit)
        {
            throw new UnsupportedOperationException();
        }

        @Override
        public int padding(
            DirectBufferEx data,
            int index,
            int length)
        {
            return length * 2;
        }

        @Override
        public boolean identity()
        {
            return false;
        }

        @Override
        public boolean deterministic()
        {
            return true;
        }

        @Override
        public void reset()
        {
        }
    }

    public static class NodeTest
    {
        @Rule
        public TemporaryFolder tempFolder = new TemporaryFolder();

        @Test
        public void shouldCleanSegment() throws Exception
        {
            Path location = tempFolder.newFolder().toPath();
            KafkaConfiguration config = new KafkaConfiguration();
            KafkaCacheTopicConfig topic = new KafkaCacheTopicConfig(config);

            int slotCapacity = ENGINE_BUFFER_SLOT_CAPACITY.get(config);
            MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(ByteBuffer.allocate(slotCapacity * 2));
            MutableInteger entryMark = new MutableInteger(0);
            MutableInteger valueMark = new MutableInteger(0);
            MutableInteger valueLimit = new MutableInteger(0);

            KafkaKeyFW key = new KafkaKeyFW.Builder().wrap(writeBuffer, 0, writeBuffer.capacity())
                .length(4)
                .value(k -> k.set("test".getBytes(UTF_8)))
                .build();

            Array32FW<KafkaHeaderFW> headers = new Array32FW.Builder<>(new KafkaHeaderFW.Builder(), new KafkaHeaderFW())
                    .wrap(writeBuffer, key.limit(), writeBuffer.capacity())
                    .item(h -> h.nameLen(6).name(n -> n.set("header".getBytes(UTF_8)))
                                .valueLen(5).value(v -> v.set("value".getBytes(UTF_8))))
                    .build();

            OctetsFW value = new OctetsFW.Builder()
                    .wrap(writeBuffer, headers.limit(), writeBuffer.capacity())
                    .set(new byte[slotCapacity + 1])
                    .build();

            KafkaCacheEntryFW ancestorRO = new KafkaCacheEntryFW();

            KafkaCachePartition partition = new KafkaCachePartition(Clock.systemUTC(), location, topic, "cache", "test", 0,
                65536, long[]::new);
            Node head10 = partition.append(10L);
            KafkaCacheSegment head10s = head10.segment();

            partition.writeEntry(null, 1L, 1L, 0L, 11L, entryMark, valueMark, 0L, KafkaTimestampType.ADVISORY, -1L,
                key, headers, value, 0x00, KafkaDeltaType.NONE, KafkaCacheModel.NONE, KafkaCacheModel.NONE,
                new KafkaCacheKeyEnvelope(), new KafkaCacheTrailerEnvelope(), 0, false);

            long keyHash = partition.computeKeyHash(key);
            KafkaCacheEntryFW ancestor = head10.findAndMarkAncestor(key, keyHash, 11L, ancestorRO);

            partition.writeEntry(null, 1L, 1L, 0L, 12L, entryMark, valueMark, 0L, KafkaTimestampType.ADVISORY, -1L,
                key, headers, value, 0x00, KafkaDeltaType.NONE, KafkaCacheModel.NONE, KafkaCacheModel.NONE,
                new KafkaCacheKeyEnvelope(), new KafkaCacheTrailerEnvelope(), 0, false);

            Node head15 = partition.append(15L);
            KafkaCacheSegment head15s = head15.segment();
            Node tail10 = head15.previous();
            KafkaCacheSegment tail10s = tail10.segment();

            long now = currentTimeMillis();
            tail10s.cleanableAt(now);
            tail10.clean(now);

            KafkaCacheSegment clean10s = tail10.segment();

            assertNotNull(clean10s);
            assertEquals("[KafkaCacheSegment] test[0] @ 10 +0", head10s.toString());
            assertEquals("[KafkaCacheSegment] test[0] @ 10 +0", tail10s.toString());
            assertEquals("[KafkaCacheSegment] test[0] @ 10 +1", clean10s.toString());
            assertEquals("[KafkaCacheSegment] test[0] @ 15 +1", head15s.toString());
        }

        @Test
        public void shouldSeekAncestor() throws Exception
        {
            Path location = tempFolder.newFolder().toPath();
            KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());

            MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(ByteBuffer.allocate(1024));
            MutableInteger entryMark = new MutableInteger(0);
            MutableInteger valueMark = new MutableInteger(0);
            MutableInteger valueLimit = new MutableInteger(0);

            KafkaKeyFW key = new KafkaKeyFW.Builder().wrap(writeBuffer, 0, writeBuffer.capacity())
                .length(4)
                .value(k -> k.set("test".getBytes(UTF_8)))
                .build();

            Array32FW<KafkaHeaderFW> headers = new Array32FW.Builder<>(new KafkaHeaderFW.Builder(), new KafkaHeaderFW())
                    .wrap(writeBuffer, key.limit(), writeBuffer.capacity())
                    .build();

            OctetsFW value = new OctetsFW.Builder()
                    .wrap(writeBuffer, headers.limit(), 0)
                    .build();

            KafkaCacheEntryFW ancestorRO = new KafkaCacheEntryFW();

            KafkaCachePartition partition = new KafkaCachePartition(Clock.systemUTC(), location, config, "cache", "test", 0,
                65536, long[]::new);
            Node head10 = partition.append(10L);

            partition.writeEntry(null, 1L, 1L, 0L, 11L, entryMark, valueMark, 0L, KafkaTimestampType.ADVISORY, -1L,
                key, headers, value, 0x00, KafkaDeltaType.NONE, KafkaCacheModel.NONE, KafkaCacheModel.NONE,
                new KafkaCacheKeyEnvelope(), new KafkaCacheTrailerEnvelope(), 0, false);

            long keyHash = partition.computeKeyHash(key);
            KafkaCacheEntryFW ancestor = head10.findAndMarkAncestor(key, keyHash, 11L, ancestorRO);

            partition.writeEntry(null, 1L, 1L, 0L, 12L, entryMark, valueMark, 0L, KafkaTimestampType.ADVISORY, -1L,
                key, headers, value, 0x00, KafkaDeltaType.NONE, KafkaCacheModel.NONE, KafkaCacheModel.NONE,
                new KafkaCacheKeyEnvelope(), new KafkaCacheTrailerEnvelope(), 0, false);

            Node head15 = partition.append(15L);
            Node tail10 = head15.previous();

            Node seek10 = head15.seekAncestor(10L);

            assertEquals(seek10, tail10);
        }

        @Test
        public void shouldDescribeObject() throws Exception
        {
            Path location = tempFolder.newFolder().toPath();
            KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());

            KafkaCachePartition partition = new KafkaCachePartition(Clock.systemUTC(), location, config, "cache", "test", 0,
                65536, long[]::new);
            Node node10 = partition.append(10L);

            assertEquals("[Node] 10", node10.toString());
        }

        @Test
        public void shouldDescribeSentinel() throws Exception
        {
            Path location = tempFolder.newFolder().toPath();
            KafkaCacheTopicConfig config = new KafkaCacheTopicConfig(new KafkaConfiguration());

            KafkaCachePartition partition = new KafkaCachePartition(Clock.systemUTC(), location, config, "cache", "test", 0,
                65536, long[]::new);
            Node sentinel = partition.sentinel();

            assertEquals("[Node] sentinel", sentinel.toString());
        }
    }
}
