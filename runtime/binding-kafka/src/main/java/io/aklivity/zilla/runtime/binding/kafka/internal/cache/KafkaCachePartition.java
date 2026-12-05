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
import static io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheCursorRecord.RETRY_SEGMENT_VALUE;
import static io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheCursorRecord.cursorValue;
import static io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheIndexRecord.SIZEOF_INDEX_RECORD;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaDeltaType.JSON_PATCH;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCacheEntryFW.FIELD_OFFSET_ACKNOWLEDGE;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCacheEntryFW.FIELD_OFFSET_ACK_MODE;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCacheEntryFW.FIELD_OFFSET_ANCESTOR;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCacheEntryFW.FIELD_OFFSET_DELTA_POSITION;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCacheEntryFW.FIELD_OFFSET_DESCENDANT;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCacheEntryFW.FIELD_OFFSET_FLAGS;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCacheEntryFW.FIELD_OFFSET_OFFSET;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCacheEntryFW.FIELD_OFFSET_OWNER_ID;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCacheEntryFW.FIELD_OFFSET_PADDED_KEY;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCacheEntryFW.FIELD_OFFSET_PRODUCER_EPOCH;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCacheEntryFW.FIELD_OFFSET_PRODUCER_ID;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCacheEntryFW.FIELD_OFFSET_SEQUENCE;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCacheEntryFW.FIELD_OFFSET_TIMESTAMP;
import static io.aklivity.zilla.runtime.engine.util.Flags.COMPLETE;
import static java.nio.ByteBuffer.allocateDirect;
import static java.util.Objects.requireNonNull;
import static org.agrona.BitUtil.SIZE_OF_INT;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.regex.Pattern;
import java.util.zip.CRC32C;

import jakarta.json.JsonArray;
import jakarta.json.JsonPatch;
import jakarta.json.JsonReader;
import jakarta.json.JsonStructure;
import jakarta.json.JsonWriter;
import jakarta.json.spi.JsonProvider;

import org.agrona.IoUtil;
import org.agrona.LangUtil;
import org.agrona.collections.MutableInteger;
import org.agrona.io.DirectBufferInputStream;
import org.agrona.io.ExpandableDirectBufferOutputStream;

import io.aklivity.zilla.runtime.binding.kafka.internal.types.Array32FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.ArrayFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaAckMode;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaDeltaType;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaHeaderFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaKeyFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaOffsetType;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaTimestampType;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.Varint32FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCacheDeltaFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCacheEntryFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCacheEntryFlags;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.cache.KafkaCachePaddedKeyFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.ExpandableArrayBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.ExpandableDirectByteBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.model.ModelStatus;

public final class KafkaCachePartition
{
    public static final int CACHE_ENTRY_FLAGS_DIRTY = KafkaCacheEntryFlags.DIRTY.value();
    public static final int CACHE_ENTRY_FLAGS_COMPLETED = KafkaCacheEntryFlags.COMPLETED.value();
    public static final int CACHE_ENTRY_FLAGS_ABORTED = KafkaCacheEntryFlags.ABORTED.value();
    public static final int CACHE_ENTRY_FLAGS_CONTROL = KafkaCacheEntryFlags.CONTROL.value();
    public static final int CACHE_ENTRY_FLAGS_AUTHORITATIVE = KafkaCacheEntryFlags.AUTHORITATIVE.value();
    public static final int CACHE_ENTRY_FLAGS_ADVANCE = CACHE_ENTRY_FLAGS_COMPLETED | CACHE_ENTRY_FLAGS_ABORTED;

    private static final int STAGING_PARTITION_ID = -1;
    private static final long NO_DIRTY_SINCE = -1L;
    private static final long NO_ANCESTOR_OFFSET = -1L;
    private static final long NO_DESCENDANT_OFFSET = -1L;
    private static final int NO_SEQUENCE = -1;
    private static final int NO_ACKNOWLEDGE = 0;
    private static final int NO_DELTA_POSITION = -1;

    private static final String FORMAT_FETCH_PARTITION_DIRECTORY = "%s-%d";
    private static final String FORMAT_PRODUCE_PARTITION_DIRECTORY = "%s-%d-%d";
    private static final Pattern PATTERN_PRODUCE_PARTITION_DIRECTORY = Pattern.compile(".+-\\d+-\\d+");

    private static final long OFFSET_HISTORICAL = KafkaOffsetType.HISTORICAL.value();

    private static final Array32FW<KafkaHeaderFW> EMPTY_TRAILERS =
            new Array32FW.Builder<>(new KafkaHeaderFW.Builder(), new KafkaHeaderFW())
                .wrap(new UnsafeBufferEx(new byte[8]), 0, 8)
                .build();
    private static final int SIZEOF_EMPTY_TRAILERS = EMPTY_TRAILERS.sizeof();

    private static final int SIZEOF_PADDING_LENGTH = Integer.BYTES;
    private static final int SIZEOF_ENTRY_INFO = FIELD_OFFSET_PADDED_KEY;
    private static final int SIZEOF_VALUE_INFO = Integer.BYTES;

    private final KafkaCachePaddedKeyFW paddedKeyRO = new KafkaCachePaddedKeyFW();
    private final KafkaCacheEntryFW headEntryRO = new KafkaCacheEntryFW();
    private final Flyweight.Visitor<KafkaCacheEntryFW> headEntryWrapper = headEntryRO::wrap;
    private final KafkaCacheEntryFW logEntryRO = new KafkaCacheEntryFW();
    private final KafkaCacheDeltaFW deltaEntryRO = new KafkaCacheDeltaFW();

    private final MutableDirectBufferEx entryInfo = new UnsafeBufferEx(new byte[SIZEOF_ENTRY_INFO]);
    private final MutableDirectBufferEx valueInfo = new UnsafeBufferEx(new byte[SIZEOF_VALUE_INFO]);
    private final MutableInteger entryValueLimit = new MutableInteger(0);
    private final MutableInteger entryHeadersMark = new MutableInteger(0);

    private final Varint32FW varintRO = new Varint32FW();
    private final KafkaCachePaddedKeyFW.Builder paddedKeyRW = new KafkaCachePaddedKeyFW.Builder()
        .wrap(new UnsafeBufferEx(new byte[8192]), 0, 8192);
    private final Varint32FW.Builder varintRW = new Varint32FW.Builder().wrap(new UnsafeBufferEx(new byte[5]), 0, 5);
    private final Array32FW<KafkaHeaderFW> headersRO = new Array32FW<KafkaHeaderFW>(new KafkaHeaderFW());
    private final Array32FW.Builder<KafkaHeaderFW.Builder, KafkaHeaderFW> trailersRW =
        new Array32FW.Builder<>(new KafkaHeaderFW.Builder(), new KafkaHeaderFW())
            .wrap(new ExpandableDirectByteBufferEx(512), 0, 8192);

    private final DirectBufferInputStream ancestorIn = new DirectBufferInputStream();
    private final DirectBufferInputStream headIn = new DirectBufferInputStream();
    private final MutableDirectBufferEx diffBuffer = new ExpandableArrayBufferEx();
    private final ExpandableDirectBufferOutputStream diffOut = new ExpandableDirectBufferOutputStream();

    private final Clock clock;
    private final Path location;
    private final KafkaCacheTopicConfig config;
    private final String cache;
    private final String topic;
    private final int id;
    private final MutableDirectBufferEx appendBuf;
    private final IntFunction<long[]> sortSpaceRef;
    private final Node sentinel;
    private final CRC32C checksum;
    private final boolean produceStaging;

    private long progress;

    private KafkaCacheEntryFW ancestorEntry;
    private final KafkaCacheDoorbell replyDoorbell = new KafkaCacheDoorbell();
    private final KafkaCacheAckRecord ackRecord = new KafkaCacheAckRecord();
    private volatile long committedOffset = -1L;
    private volatile long consumedOffset = -1L;
    private final OctetsFW octetsRO = new OctetsFW();
    private final KafkaKeyFW keyRO = new KafkaKeyFW();
    private final Flyweight.Visitor<KafkaKeyFW> keyWrapper = keyRO::wrap;

    public KafkaCachePartition(
        Clock clock,
        Path location,
        KafkaCacheTopicConfig config,
        String cache,
        String topic,
        int id,
        int appendCapacity,
        IntFunction<long[]> sortSpaceRef)
    {
        this.clock = clock;
        this.location = createDirectories(location.resolve(String.format(FORMAT_FETCH_PARTITION_DIRECTORY, topic, id)));
        this.config = config;
        this.cache = cache;
        this.topic = topic;
        this.id = id;
        this.appendBuf = new UnsafeBufferEx(allocateDirect(appendCapacity));
        this.sortSpaceRef = sortSpaceRef;
        this.sentinel = new Node();
        this.checksum = new CRC32C();
        this.produceStaging = false;
        this.progress = OFFSET_HISTORICAL;
    }

    public KafkaCachePartition(
        Clock clock,
        Path location,
        KafkaCacheTopicConfig config,
        String cache,
        String topic,
        String staging,
        int appendCapacity,
        IntFunction<long[]> sortSpaceRef)
    {
        final Path directory = location.resolve(staging);
        IoUtil.delete(directory.toFile(), true);

        this.clock = clock;
        this.location = createDirectories(directory);
        this.config = config;
        this.cache = cache;
        this.topic = topic;
        this.id = STAGING_PARTITION_ID;
        this.appendBuf = new UnsafeBufferEx(allocateDirect(appendCapacity));
        this.sortSpaceRef = sortSpaceRef;
        this.sentinel = new Node();
        this.checksum = new CRC32C();
        this.produceStaging = false;
        this.progress = OFFSET_HISTORICAL;
    }

    public KafkaCachePartition(
        Clock clock,
        Path location,
        KafkaCacheTopicConfig config,
        String cache,
        String topic,
        int id,
        int appendCapacity,
        IntFunction<long[]> sortSpaceRef,
        int index)
    {
        this.clock = clock;
        this.location = createDirectories(produceDirectory(location, topic, id, index));
        this.config = config;
        this.cache = cache;
        this.topic = topic;
        this.id = id;
        this.appendBuf = new UnsafeBufferEx(allocateDirect(appendCapacity));
        this.sortSpaceRef = sortSpaceRef;
        this.sentinel = new Node();
        this.checksum = new CRC32C();
        this.produceStaging = true;
        this.progress = OFFSET_HISTORICAL;
        link(KafkaCacheSegment.fileless(clock, location, topic, id, KafkaOffsetType.LIVE.value()), 0);
    }

    static boolean isProducePartitionDirectory(
        Path path)
    {
        return Files.isDirectory(path) && PATTERN_PRODUCE_PARTITION_DIRECTORY.matcher(path.getFileName().toString()).matches();
    }

    static Path produceDirectory(
        Path location,
        String topic,
        int id,
        int index)
    {
        return location.resolve(String.format(FORMAT_PRODUCE_PARTITION_DIRECTORY, topic, id, index));
    }

    public String cache()
    {
        return cache;
    }

    public String topic()
    {
        return topic;
    }

    public int id()
    {
        return id;
    }

    public Node sentinel()
    {
        return sentinel;
    }

    public Node head()
    {
        return sentinel.previous;
    }

    public int segmentBytes()
    {
        return config.effectiveSegmentBytes();
    }

    public int entryBytesMax()
    {
        return config.entryBytesMax();
    }

    public static int produceEntryOverhead(
        int trailersSizeMax)
    {
        return SIZEOF_ENTRY_INFO + SIZEOF_PADDING_LENGTH + SIZEOF_VALUE_INFO + SIZEOF_PADDING_LENGTH +
            produceTrailersClaimMax(trailersSizeMax);
    }

    private static int produceTrailersClaimMax(
        int trailersSizeMax)
    {
        // writeProduceEntryStart claims the trailers twice: the merged trailers and the envelope block
        return trailersSizeMax * 2 + SIZEOF_PADDING_LENGTH;
    }

    public long nextOffset(
        KafkaOffsetType defaultOffset)
    {
        final Node head = sentinel.previous;
        return head == sentinel ? defaultOffset.value() : head.segment().nextOffset();
    }

    public Node append(
        long offset)
    {
        assert offset >= progress;

        final KafkaCacheSegment segment = produceStaging
            ? KafkaCacheSegment.produce(clock, location, config, topic, id, offset, appendBuf)
            : new KafkaCacheSegment(clock, location, config, topic, id, offset, appendBuf, sortSpaceRef);

        return link(segment, segment.logFile().available());
    }

    private Node link(
        KafkaCacheSegment segment,
        int segmentBytes)
    {
        final Node head = sentinel.previous;

        Node node = new Node(segment, segmentBytes);
        node.previous = head;
        node.next = sentinel;
        node.previous.next = node;
        node.next.previous = node;

        if (!head.sentinel())
        {
            head.segment(head.segment.freeze());
        }

        return node;
    }

    public void consume(
        long offset)
    {
        if (offset > consumedOffset)
        {
            consumedOffset = offset;
        }
    }

    public long consumed()
    {
        return consumedOffset;
    }

    public boolean isIdleHead(
        long finalOffsetNext)
    {
        final Node head = sentinel.previous;
        boolean idle = false;

        if (head != sentinel && !head.segment.fileless())
        {
            final boolean empty = progress < head.segment.baseOffset();
            idle = empty || finalOffsetNext > progress && consumedOffset >= progress;
        }

        return idle;
    }

    public boolean releaseIdleHead(
        long finalOffsetNext,
        KafkaCacheProduceReclaim reclaim)
    {
        final Node head = sentinel.previous;
        final boolean idle = isIdleHead(finalOffsetNext);

        if (idle)
        {
            final KafkaCacheSegment released = head.segment;
            final int releasedBytes = head.allocatedBytes();
            final long baseOffset = progress < released.baseOffset() ? released.baseOffset() : progress + 1;

            released.delete();
            head.segment(KafkaCacheSegment.fileless(clock, location, topic, id, baseOffset));
            reclaim.reclaim(released, releasedBytes);
        }

        return idle;
    }

    public Node seekNotBefore(
        long offset)
    {
        Node node = sentinel.next;

        while (node != sentinel && node.segment.baseOffset() < offset)
        {
            node = node.next;
        }

        return node;
    }

    public long stagedBytes()
    {
        long stagedBytes = 0L;

        for (Node node = sentinel.next; node != sentinel; node = node.next)
        {
            stagedBytes += node.allocatedBytes();
        }

        return stagedBytes;
    }

    public void removeAcknowledgedSegments(
        long acknowledgedOffsetNext,
        KafkaCacheProduceReclaim reclaim)
    {
        Node node = sentinel.next;

        while (!node.next.sentinel() && node.next.segment.baseOffset() <= acknowledgedOffsetNext)
        {
            final Node removed = node;
            node = node.next;
            final int removedBytes = removed.allocatedBytes();
            removed.remove();
            reclaim.reclaim(removed.segment, removedBytes);
        }
    }

    public void markAbortedByOwner(
        KafkaCacheEntryFW entry,
        long fromOffset,
        long toOffset,
        long ownerId)
    {
        for (long offset = fromOffset; offset < toOffset; offset++)
        {
            final Node node = seekNotAfter(offset);
            final KafkaCacheEntryFW present = node.findEntry(entry, offset);

            if (present != null && present.ownerId() == ownerId)
            {
                node.markAbortedIfPresent(entry, offset);
            }
        }
    }

    public Node seekNotAfter(
        long offset)
    {
        Node node = sentinel.previous;

        while (node != sentinel && node.segment.baseOffset() > offset)
        {
            node = node.previous;
        }

        return node;
    }

    public void newHeadIfNecessary(
        long offset)
    {
        if (head().sentinel())
        {
            append(offset);
        }
    }

    public static int headersSizeMax(
        int headersItemsMax)
    {
        return SIZEOF_EMPTY_TRAILERS + headersItemsMax;
    }

    public Node newHeadIfNecessary(
        long offset,
        KafkaKeyFW key,
        int valueLength,
        int valuePaddingMax,
        int headersSizeMax)
    {
        return newHeadIfNecessary(offset, key, valueLength, valuePaddingMax, headersSizeMax, headersSizeMax);
    }

    public Node newHeadIfNecessary(
        long offset,
        KafkaKeyFW key,
        int valueLength,
        int valuePaddingMax,
        int headersSizeMax,
        int trailersSizeMax)
    {
        final int trailersTailMax = Math.max(trailersSizeMax, SIZEOF_EMPTY_TRAILERS) + SIZEOF_PADDING_LENGTH;
        return rollHeadIfNecessary(offset, key, valueLength, valuePaddingMax, headersSizeMax + trailersTailMax,
            headersSizeMax + trailersSizeMax);
    }

    public Node newProduceHeadIfNecessary(
        long offset,
        KafkaKeyFW key,
        int valueLength,
        int valuePaddingMax,
        int headersSizeMax,
        int trailersSizeMax)
    {
        final int trailersClaimMax = produceTrailersClaimMax(trailersSizeMax);
        final int logHeadersMax = headersSizeMax + trailersClaimMax;

        return fitsFreshProduceSegment(key, valueLength, valuePaddingMax, logHeadersMax)
            ? rollProduceHeadIfNecessary(offset, key, valueLength, valuePaddingMax, logHeadersMax)
            : null;
    }

    public boolean fitsProduceSegment(
        KafkaKeyFW key,
        int valueLength,
        int valuePaddingMax,
        int headersSizeMax,
        int trailersSizeMax)
    {
        final int logHeadersMax = headersSizeMax + produceTrailersClaimMax(trailersSizeMax);

        return fitsFreshProduceSegment(key, valueLength, valuePaddingMax, logHeadersMax);
    }

    private Node rollProduceHeadIfNecessary(
        long offset,
        KafkaKeyFW key,
        int valueLength,
        int valuePaddingMax,
        int logHeadersMax)
    {
        final int logRequired = logRequired(key, valueLength, valuePaddingMax, logHeadersMax);

        Node head = sentinel.previous;

        if (head == sentinel || !fitsProduceHead(head.segment, logRequired))
        {
            head = appendProduceHead(offset);
        }

        return head != null && reserveProduceHead(head.segment, logRequired) ? head : null;
    }

    private Node appendProduceHead(
        long offset)
    {
        Node head = null;

        try
        {
            head = append(offset);
        }
        catch (UncheckedIOException ex)
        {
            // the segment files cannot be created, so the entry is rejected by the caller
        }

        return head;
    }

    private static boolean fitsProduceHead(
        KafkaCacheSegment segment,
        int logRequired)
    {
        return segment.logFile().available() >= logRequired &&
            segment.indexFile().available() >= SIZEOF_INDEX_RECORD;
    }

    private static boolean reserveProduceHead(
        KafkaCacheSegment segment,
        int logRequired)
    {
        return segment.logFile().reserve(logRequired) &&
            segment.indexFile().reserve(SIZEOF_INDEX_RECORD);
    }

    private boolean fitsFreshProduceSegment(
        KafkaKeyFW key,
        int valueLength,
        int valuePaddingMax,
        int logHeadersMax)
    {
        return logRequired(key, valueLength, valuePaddingMax, logHeadersMax) <= config.effectiveSegmentBytes() &&
            SIZEOF_INDEX_RECORD <= config.segmentIndexBytes;
    }

    private static boolean fits(
        KafkaCacheSegment segment,
        int logRequired,
        int hashRequiredMax)
    {
        return segment.logFile().available() >= logRequired &&
            segment.indexFile().available() >= SIZEOF_INDEX_RECORD &&
            segment.hashFile().available() >= hashRequiredMax &&
            segment.nullsFile().available() >= SIZEOF_INDEX_RECORD;
    }

    private static boolean reserve(
        KafkaCacheSegment segment,
        int logRequired,
        int hashRequiredMax)
    {
        return segment.logFile().reserve(logRequired) &&
            segment.indexFile().reserve(SIZEOF_INDEX_RECORD) &&
            segment.hashFile().reserve(hashRequiredMax) &&
            segment.nullsFile().reserve(SIZEOF_INDEX_RECORD);
    }

    private boolean fitsFreshSegment(
        KafkaKeyFW key,
        int valueLength,
        int valuePaddingMax,
        int logHeadersMax,
        int hashHeadersMax)
    {
        final int indexBytes = config.segmentIndexBytes;
        return logRequired(key, valueLength, valuePaddingMax, logHeadersMax) <= config.effectiveSegmentBytes() &&
            hashRequiredMax(key, hashHeadersMax) <= indexBytes &&
            SIZEOF_INDEX_RECORD <= indexBytes;
    }

    private int logRequired(
        KafkaKeyFW key,
        int valueLength,
        int valuePaddingMax,
        int logHeadersMax)
    {
        return SIZEOF_ENTRY_INFO + key.sizeof() + SIZEOF_PADDING_LENGTH + SIZEOF_VALUE_INFO +
            Math.max(valueLength, 0) + SIZEOF_PADDING_LENGTH + valuePaddingMax + logHeadersMax;
    }

    private int hashRequiredMax(
        KafkaKeyFW key,
        int hashHeadersMax)
    {
        final int hashKeyRequired = key.length() != -1 ? 1 : 0;
        final int hashHeaderRequiredMax = hashHeadersMax >> 2;
        return (hashKeyRequired + hashHeaderRequiredMax) * SIZEOF_INDEX_RECORD;
    }

    private Node rollHeadIfNecessary(
        long offset,
        KafkaKeyFW key,
        int valueLength,
        int valuePaddingMax,
        int logHeadersMax,
        int hashHeadersMax)
    {
        Node head = sentinel.previous;

        if (head == sentinel)
        {
            head = append(offset);
        }
        else
        {
            final int logRequired = logRequired(key, valueLength, valuePaddingMax, logHeadersMax);
            final int hashRequiredMax = hashRequiredMax(key, hashHeadersMax);

            KafkaCacheSegment headSegment = head.segment;
            int logRemaining = headSegment.logFile().available();
            int indexRemaining = headSegment.indexFile().available();
            int hashRemaining = headSegment.hashFile().available();
            int nullsRemaining = headSegment.nullsFile().available();
            if (logRemaining < logRequired ||
                indexRemaining < SIZEOF_INDEX_RECORD ||
                hashRemaining < hashRequiredMax ||
                nullsRemaining < SIZEOF_INDEX_RECORD)
            {
                head = append(offset);
                headSegment = head.segment;
                logRemaining = headSegment.logFile().available();
                indexRemaining = headSegment.indexFile().available();
                hashRemaining = headSegment.hashFile().available();
                nullsRemaining = headSegment.nullsFile().available();
            }
            assert logRemaining >= logRequired;
            assert indexRemaining >= SIZEOF_INDEX_RECORD;
            assert hashRemaining >= hashRequiredMax;
            assert nullsRemaining >= SIZEOF_INDEX_RECORD;
        }

        return head;
    }

    public void writeEntry(
        EngineContext context,
        long traceId,
        long bindingId,
        long authorization,
        long offset,
        MutableInteger entryMark,
        MutableInteger valueMark,
        long timestamp,
        KafkaTimestampType timestampType,
        long producerId,
        KafkaKeyFW key,
        ArrayFW<KafkaHeaderFW> headers,
        OctetsFW value,
        int entryFlags,
        KafkaDeltaType deltaType,
        KafkaCacheModel transformKey,
        KafkaCacheModel transformValue,
        KafkaCacheKeyEnvelope keyEnvelope,
        KafkaCacheTrailerEnvelope valueEnvelope,
        int trailersSizeMax,
        boolean verbose)
    {
        final int valueLength = value != null ? value.sizeof() : -1;
        final int valuePaddingMax = valueLength != -1 && transformValue != KafkaCacheModel.NONE
            ? transformValue.padding(value.buffer(), value.offset(), valueLength)
            : 0;
        final int headersMax = headers.sizeof();
        entryValueLimit.value = 0;
        writeEntryStart(context, traceId, bindingId, authorization, offset, entryMark, valueMark, entryValueLimit,
            entryHeadersMark, timestamp, timestampType, producerId, key, valueLength, valuePaddingMax, headersMax,
            trailersSizeMax, null, entryFlags, deltaType, value, transformKey, transformValue, keyEnvelope, valueEnvelope,
            verbose);
        if (value != null)
        {
            writeEntryContinue(traceId, bindingId, authorization, COMPLETE, entryMark, valueMark, entryValueLimit,
                value, transformValue, valuePaddingMax);
        }
        writeEntryFinish(headers, deltaType, entryMark, valueMark, entryHeadersMark, headersMax, transformValue,
            valueEnvelope, trailersSizeMax);
    }

    public void writeEntryStart(
        EngineContext context,
        long traceId,
        long bindingId,
        long authorization,
        long offset,
        MutableInteger entryMark,
        MutableInteger valueMark,
        MutableInteger valueLimit,
        MutableInteger headersMark,
        long timestamp,
        KafkaTimestampType timestampType,
        long producerId,
        KafkaKeyFW key,
        int valueLength,
        int valuePaddingMax,
        int headersMax,
        int trailersSizeMax,
        IntFunction<KafkaCacheEntryFW> findAncestor,
        int entryFlags,
        KafkaDeltaType deltaType,
        OctetsFW payload,
        KafkaCacheModel transformKey,
        KafkaCacheModel transformValue,
        KafkaCacheKeyEnvelope keyEnvelope,
        KafkaCacheTrailerEnvelope valueEnvelope,
        boolean verbose)
    {
        assert offset > this.progress : String.format("%d > %d", offset, this.progress);
        this.progress = offset;

        final Node head = sentinel.previous;
        assert head != sentinel;

        final KafkaCacheSegment segment = head.segment;
        assert segment != null;

        segment.modifiedAt(timestamp, timestampType);

        final KafkaCacheFile logFile = segment.logFile();
        final KafkaCacheFile deltaFile = segment.deltaFile();
        final KafkaCacheFile hashFile = segment.hashFile();
        final KafkaCacheFile keysFile = segment.keysFile();
        final KafkaCacheFile nullsFile = segment.nullsFile();

        final int valueMaxLength = valueLength == -1 ? 0 : valueLength;

        logFile.mark();

        entryMark.value = logFile.capacity();

        entryInfo.putLong(FIELD_OFFSET_OFFSET, progress);
        entryInfo.putLong(FIELD_OFFSET_TIMESTAMP, timestamp);
        entryInfo.putLong(FIELD_OFFSET_OWNER_ID, producerId);
        entryInfo.putLong(FIELD_OFFSET_ACKNOWLEDGE, NO_ACKNOWLEDGE);
        entryInfo.putInt(FIELD_OFFSET_SEQUENCE, NO_SEQUENCE);
        entryInfo.putLong(FIELD_OFFSET_ANCESTOR, NO_ANCESTOR_OFFSET);
        entryInfo.putLong(FIELD_OFFSET_DESCENDANT, NO_DESCENDANT_OFFSET);
        entryInfo.putInt(FIELD_OFFSET_FLAGS, entryFlags);
        entryInfo.putInt(FIELD_OFFSET_DELTA_POSITION, NO_DELTA_POSITION);
        entryInfo.putShort(FIELD_OFFSET_ACK_MODE, KafkaAckMode.NONE.value());

        logFile.appendBytes(entryInfo);
        final int keyAt = logFile.capacity();

        if (key.value() == null)
        {
            logFile.appendBytes(key);
            logFile.appendInt(0);
        }
        else
        {
            Varint32FW initLength = varintRW.set(0).build();
            logFile.appendBytes(initLength);

            final KafkaCacheModel.Output writeKey = (buffer, index, length) ->
            {
                Varint32FW progress = logFile.readBytes(keyAt, varintRO::wrap);
                Varint32FW newLength = varintRW.set(progress.value() + length).build();
                int keyShift = newLength.sizeof() - progress.sizeof();
                if (keyShift > 0)
                {
                    OctetsFW octets = logFile.readBytes(progress.limit(), progress.limit() + progress.value(),  octetsRO::wrap);
                    logFile.writeBytes(newLength.limit(), octets);

                    logFile.advance(keyAt + newLength.limit());
                }
                logFile.writeBytes(keyAt, newLength);
                logFile.appendBytes(buffer, index, length);
            };

            keyEnvelope.reset();

            OctetsFW value = key.value();
            int transformed = transformKey.transform(traceId, bindingId, authorization,
                    value.buffer(), value.offset(), value.limit(), writeKey);

            if (transformed == -1)
            {
                logFile.writeInt(entryMark.value + FIELD_OFFSET_FLAGS, CACHE_ENTRY_FLAGS_ABORTED);
                if (verbose)
                {
                    System.out.printf("%s:%s %s: Skipping invalid message on topic %s, partition %d, offset %d\n",
                        System.currentTimeMillis(), context.supplyNamespace(bindingId),
                        context.supplyLocalName(bindingId), topic, id, offset);
                }
            }
            logFile.appendInt(0);

            if (transformed != -1 && !keyEnvelope.isEmpty())
            {
                final boolean committed =
                    commitKeyOverride(logFile, entryMark.value, keyEnvelope.get(KafkaCacheKeyEnvelope.NAME, 0));
                if (!committed)
                {
                    logFile.writeInt(entryMark.value + FIELD_OFFSET_FLAGS, CACHE_ENTRY_FLAGS_ABORTED);
                }
            }
        }

        logFile.appendInt(valueLength);

        valueMark.value = logFile.capacity();
        valueLimit.value = valueMark.value;

        final int paddingLenAt = valueMark.value + valueMaxLength;
        logFile.advance(paddingLenAt + SIZEOF_PADDING_LENGTH + valuePaddingMax);
        logFile.writeInt(paddingLenAt, valuePaddingMax);

        headersMark.value = logFile.capacity();
        if (valueLength != -1 && transformValue != KafkaCacheModel.NONE)
        {
            // headers aren't known until writeEntryFinish, but a composed transform's envelope must
            // already be claimed before the first writeEntryContinue call -- so this reserves headersMax
            // (a worst-case bound) immediately followed by trailersSizeMax, and claims the trailersSizeMax
            // portion as scratch for envelope.set() calls during the value drive. writeEntryFinish later
            // writes the real (smaller) headers and trailers contiguously starting at headersMark, reusing
            // these same bytes once the scratch content has been drained, and folds whatever is left over
            // into the entry's own trailing paddingLen/padding fields
            final int reservedMax = headersMax + trailersSizeMax + SIZEOF_PADDING_LENGTH;
            logFile.advance(headersMark.value + reservedMax);

            valueEnvelope.reset();
            valueEnvelope.claim(logFile, headersMark.value + headersMax, trailersSizeMax);
        }

        final long keyHash = computeHash(logFile.readBytes(keyAt, keyWrapper));

        final KafkaCacheEntryFW ancestor = findAncestor != null ? findAncestor.apply((int) keyHash) : null;

        final long ancestorOffset = ancestor != null ? ancestor.offset$() : NO_ANCESTOR_OFFSET;
        final int deltaPosition = deltaType == JSON_PATCH &&
                                  ancestor != null && ancestor.paddedValue().length() != -1 &&
                                  valueLength != -1
                    ? deltaFile.capacity()
                    : NO_DELTA_POSITION;

        logFile.writeLong(entryMark.value + FIELD_OFFSET_ANCESTOR, ancestorOffset);
        logFile.writeInt(entryMark.value + FIELD_OFFSET_DELTA_POSITION, deltaPosition);

        assert deltaPosition == NO_DELTA_POSITION || ancestor != null;
        this.ancestorEntry = ancestor;

        final long hashEntry = keyHash << 32 | logFile.markValue();
        hashFile.appendLong(hashEntry);

        if (valueLength == -1)
        {
            final int timestampDelta = (int)((timestamp - segment.timestamp()) & 0xFFFF_FFFFL);
            final long nullsEntry = timestampDelta << 32 | logFile.markValue();
            nullsFile.appendLong(nullsEntry);
        }

        final int deltaBaseOffset = 0;
        final long keyEntry = keyHash << 32 | deltaBaseOffset;
        keysFile.appendLong(keyEntry);
    }

    public int writeEntryContinue(
        long traceId,
        long bindingId,
        long authorization,
        int flags,
        MutableInteger entryMark,
        MutableInteger valueMark,
        MutableInteger valueLimit,
        OctetsFW payload,
        KafkaCacheModel transformValue,
        int valuePaddingMax)
    {
        final Node head = sentinel.previous;
        assert head != sentinel;

        final KafkaCacheSegment headSegment = head.segment;
        assert headSegment != null;

        final KafkaCacheFile logFile = headSegment.logFile();

        int transformed = 0;
        if (payload != null)
        {
            if (transformValue == KafkaCacheModel.NONE)
            {
                valueLimit.value += logFile.writeBytes(valueLimit.value, payload);
            }
            else
            {
                // valueMaxLength re-derives the reservation's raw-value bound from the placeholder length
                // field writeEntryStart already wrote -- that field sits before the value region so it is
                // never touched by value writes until the COMPLETE branch below finalizes it, so this stays
                // stable across every fragment of the same value. valuePaddingMax, in contrast, must come in
                // as a parameter rather than being re-read from its on-disk marker: a growing transform's
                // output can legitimately write past valueMaxLength bytes into that marker's position, so a
                // later fragment in the same value would read back corrupted data
                final int valueMaxLength = Math.max(logFile.readInt(valueMark.value - SIZE_OF_INT), 0);
                final int reservedMax = valueMaxLength + valuePaddingMax;

                final KafkaCacheModel.Output consumeTransformed = (buffer, index, length) ->
                {
                    final int written = valueLimit.value - valueMark.value;
                    if (written + length > reservedMax)
                    {
                        logFile.writeInt(entryMark.value + FIELD_OFFSET_FLAGS, CACHE_ENTRY_FLAGS_ABORTED);
                    }
                    else
                    {
                        logFile.writeBytes(valueLimit.value, buffer, index, length);
                        valueLimit.value += length;
                    }
                };

                final KafkaCacheModel.Result result = transformValue.transform(traceId, bindingId, authorization, flags,
                    payload.buffer(), payload.offset(), payload.limit(), consumeTransformed);

                if (result.status() == ModelStatus.REJECTED)
                {
                    transformed = -1;
                    logFile.writeInt(entryMark.value + FIELD_OFFSET_FLAGS, CACHE_ENTRY_FLAGS_ABORTED);
                }
                else if (result.status() == ModelStatus.COMPLETE)
                {
                    // the transformed value's real length rarely matches the reservation sized from the
                    // raw value -- finalize length in place and relocate paddingLen to absorb whatever
                    // slack remains, exactly as commitKeyOverride does for a transformed key
                    final int actualLength = valueLimit.value - valueMark.value;
                    final int finalPaddingLen = reservedMax - actualLength;
                    logFile.writeInt(valueMark.value - SIZE_OF_INT, actualLength);
                    logFile.writeInt(valueLimit.value, finalPaddingLen);
                }
            }
        }

        return transformed;
    }

    public void writeEntryFinish(
        ArrayFW<KafkaHeaderFW> headers,
        KafkaDeltaType deltaType,
        MutableInteger entryMark,
        MutableInteger valueMark,
        MutableInteger headersMark,
        int headersMax,
        KafkaCacheModel transformValue,
        KafkaCacheTrailerEnvelope valueEnvelope,
        int trailersSizeMax)
    {
        final Node head = sentinel.previous;
        assert head != sentinel;

        final KafkaCacheSegment headSegment = head.segment;
        assert headSegment != null;

        final KafkaCacheFile logFile = headSegment.logFile();
        final KafkaCacheFile deltaFile = headSegment.deltaFile();
        final KafkaCacheFile hashFile = headSegment.hashFile();
        final KafkaCacheFile indexFile = headSegment.indexFile();

        final int valueLength = logFile.readInt(valueMark.value - SIZE_OF_INT);
        final int paddingLenAt = valueMark.value + Math.max(valueLength, 0);
        final int valuePaddingMax = logFile.readInt(paddingLenAt);
        final int valueEnd = paddingLenAt + SIZEOF_PADDING_LENGTH + valuePaddingMax;
        assert headersMark.value == valueEnd;

        Array32FW<KafkaHeaderFW> trailers = EMPTY_TRAILERS;

        if (valueLength != -1 && transformValue != KafkaCacheModel.NONE)
        {
            assert logFile.capacity() == headersMark.value + headersMax + trailersSizeMax + SIZEOF_PADDING_LENGTH;

            final boolean aborted =
                (logFile.readInt(entryMark.value + FIELD_OFFSET_FLAGS) & CACHE_ENTRY_FLAGS_ABORTED) != 0x00;

            if (!aborted)
            {
                if (!valueEnvelope.isEmpty())
                {
                    valueEnvelope.writeHeaders(trailersRW.wrap(trailersRW.buffer(), 0, trailersRW.maxLimit()));
                    trailers = trailersRW.build();
                }

                if (valueEnvelope.isOverflowed())
                {
                    logFile.writeInt(entryMark.value + FIELD_OFFSET_FLAGS, CACHE_ENTRY_FLAGS_ABORTED);
                }
            }

            // real headers and trailers are written contiguously starting at headersMark, reusing the
            // bytes writeEntryStart reserved (and the composed transform's envelope used as scratch during
            // the value drive) -- whatever is left over between their combined real size and the full
            // worst-case reservation is folded into the entry's own trailing paddingLen/padding fields
            logFile.writeBytes(headersMark.value, headers);
            final int trailersAt = headersMark.value + headers.sizeof();
            logFile.writeBytes(trailersAt, trailers);
            final int entryPaddingLenAt = trailersAt + trailers.sizeof();
            final int reservedEnd = headersMark.value + headersMax + trailersSizeMax + SIZEOF_PADDING_LENGTH;
            logFile.writeInt(entryPaddingLenAt, reservedEnd - entryPaddingLenAt - SIZEOF_PADDING_LENGTH);
        }
        else
        {
            final int logAvailable = logFile.available();
            final int logRequired = headers.sizeof();
            assert logAvailable >= logRequired : String.format("%s %d >= %d", headSegment, logAvailable, logRequired);

            logFile.appendBytes(headers);
            logFile.appendBytes(EMPTY_TRAILERS);
            logFile.appendInt(0);
        }

        final long offsetDelta = (int)(progress - headSegment.baseOffset());
        final long indexEntry = (offsetDelta << 32) | logFile.markValue();

        if (!headers.isEmpty())
        {
            headers.forEach(h ->
            {
                final long hash = computeHash(h);
                final long hashEntry = (hash << 32) | logFile.markValue();
                hashFile.appendLong(hashEntry);
            });
        }

        if (!trailers.isEmpty())
        {
            trailers.forEach(t ->
            {
                final long hash = computeHash(t);
                final long hashEntry = (hash << 32) | logFile.markValue();
                hashFile.appendLong(hashEntry);
            });
        }

        assert indexFile.available() >= Long.BYTES;
        indexFile.appendLong(indexEntry);

        final KafkaCacheEntryFW headEntry = logFile.readBytes(logFile.markValue(), headEntryWrapper);

        if (deltaType == JSON_PATCH &&
            ancestorEntry != null && ancestorEntry.paddedValue().length() != -1 &&
            headEntry.paddedValue().length() != -1)
        {
            final OctetsFW ancestorValue = ancestorEntry.paddedValue().value();
            final OctetsFW headValue = headEntry.paddedValue().value();
            assert headEntry.offset$() == progress;

            final JsonProvider json = JsonProvider.provider();
            ancestorIn.wrap(ancestorValue.buffer(), ancestorValue.offset(), ancestorValue.sizeof());
            final JsonReader ancestorReader = json.createReader(ancestorIn);
            final JsonStructure ancestorJson = ancestorReader.read();
            ancestorReader.close();

            headIn.wrap(headValue.buffer(), headValue.offset(), headValue.sizeof());
            final JsonReader headReader = json.createReader(headIn);
            final JsonStructure headJson = headReader.read();
            headReader.close();

            final JsonPatch diff = json.createDiff(ancestorJson, headJson);
            final JsonArray diffJson = diff.toJsonArray();
            diffOut.wrap(diffBuffer, Integer.BYTES);
            final JsonWriter writer = json.createWriter(diffOut);
            writer.write(diffJson);
            writer.close();

            // TODO: signal delta.sizeof > head.sizeof via null delta, otherwise delta file can exceed log file

            final int deltaLength = diffOut.position();
            diffBuffer.putInt(0, deltaLength);
            deltaFile.appendBytes(diffBuffer, 0, Integer.BYTES + deltaLength);
        }

        headSegment.lastOffset(progress);
    }

    public int writeProduceEntryStart(
        long traceId,
        long bindingId,
        long authorization,
        long offset,
        Node head,
        MutableInteger entryMark,
        MutableInteger valueMark,
        MutableInteger valueLimit,
        MutableInteger trailersClaimMark,
        long timestamp,
        long ownerId,
        long producerId,
        short producerEpoch,
        int sequence,
        KafkaAckMode ackMode,
        KafkaKeyFW key,
        int valueLength,
        int valuePaddingMax,
        ArrayFW<KafkaHeaderFW> headers,
        int trailersSizeMax,
        OctetsFW payload,
        KafkaCacheModel transformKey,
        KafkaCacheModel transformValue)
    {
        assert offset > this.progress : String.format("%d > %d", offset, this.progress);
        this.progress = offset;

        final KafkaCacheSegment segment = head.segment;
        assert segment != null;

        final KafkaCacheFile indexFile = segment.indexFile();
        final KafkaCacheFile logFile = segment.logFile();

        final int valueMaxLength = valueLength == -1 ? 0 : valueLength;

        entryMark.value = logFile.capacity();

        entryInfo.putLong(FIELD_OFFSET_OFFSET, progress);
        entryInfo.putLong(FIELD_OFFSET_TIMESTAMP, timestamp);
        entryInfo.putLong(FIELD_OFFSET_OWNER_ID, ownerId);
        entryInfo.putLong(FIELD_OFFSET_ACKNOWLEDGE, NO_ACKNOWLEDGE);
        entryInfo.putLong(FIELD_OFFSET_PRODUCER_ID, producerId);
        entryInfo.putShort(FIELD_OFFSET_PRODUCER_EPOCH, producerEpoch);
        entryInfo.putInt(FIELD_OFFSET_SEQUENCE, sequence);
        entryInfo.putLong(FIELD_OFFSET_ANCESTOR, NO_ANCESTOR_OFFSET);
        entryInfo.putLong(FIELD_OFFSET_DESCENDANT, NO_DESCENDANT_OFFSET);
        entryInfo.putInt(FIELD_OFFSET_FLAGS, 0x00);
        entryInfo.putInt(FIELD_OFFSET_DELTA_POSITION, NO_DELTA_POSITION);
        entryInfo.putShort(FIELD_OFFSET_ACK_MODE, ackMode.value());

        logFile.appendBytes(entryInfo);

        int transformed = 0;
        write:
        {
            OctetsFW value = key.value();
            if (value == null)
            {
                logFile.appendBytes(key);
                logFile.appendInt(0);
            }
            else
            {
                final int keyAt = logFile.capacity();
                Varint32FW initLength = varintRW.set(0).build();
                logFile.appendBytes(initLength);

                final KafkaCacheModel.Output writeKey = (buffer, index, length) ->
                {
                    Varint32FW progress = logFile.readBytes(keyAt, varintRO::wrap);
                    Varint32FW newLength = varintRW.set(progress.value() + length).build();
                    int keyShift = newLength.sizeof() - progress.sizeof();
                    if (keyShift > 0)
                    {
                        OctetsFW octets = logFile
                            .readBytes(progress.limit(), progress.limit() + progress.value(), octetsRO::wrap);
                        logFile.writeBytes(newLength.limit(), octets);

                        logFile.advance(keyAt + newLength.limit());
                    }
                    logFile.writeBytes(keyAt, newLength);
                    logFile.appendBytes(buffer, index, length);
                };

                transformed = transformKey.transform(traceId, bindingId, authorization,
                    value.buffer(), value.offset(), value.limit(), writeKey);

                if (transformed == -1)
                {
                    break write;
                }
                logFile.appendInt(0);
            }
            logFile.appendInt(valueLength);

            valueMark.value = logFile.capacity();
            valueLimit.value = valueMark.value;

            final int paddingLenAt = valueMark.value + valueMaxLength;
            final int logAvailable = logFile.available() - valueMaxLength - SIZEOF_PADDING_LENGTH - valuePaddingMax;
            final int logRequired = headers.sizeof();
            assert logAvailable >= logRequired : String.format("%s %d >= %d", segment, logAvailable, logRequired);
            logFile.advance(paddingLenAt + SIZEOF_PADDING_LENGTH + valuePaddingMax);
            logFile.writeInt(paddingLenAt, valuePaddingMax);
            logFile.appendBytes(headers);

            final int trailersAt = logFile.capacity();
            logFile.advance(logFile.capacity() + trailersSizeMax + SIZEOF_PADDING_LENGTH);
            logFile.writeBytes(trailersAt, EMPTY_TRAILERS); // needed for incomplete tryWrap
            logFile.writeInt(trailersAt + SIZEOF_EMPTY_TRAILERS, trailersSizeMax - SIZEOF_EMPTY_TRAILERS);

            // a second, separate claim: a block for a composed transform's envelope.set() calls during
            // encode, written directly rather than staged in a heap-resident arena; consumed via
            // KafkaCacheTrailerEnvelope.writeHeaders(...) before the claim above is overwritten with the
            // final merged trailers
            trailersClaimMark.value = logFile.capacity();
            logFile.advance(trailersClaimMark.value + trailersSizeMax);

            final long offsetDelta = (int)(progress - segment.baseOffset());
            final long indexEntry = (offsetDelta << 32) | entryMark.value;
            assert indexFile.available() >= Long.BYTES;
            indexFile.appendLong(indexEntry);
        }
        return transformed;
    }

    public int writeProduceEntryContinue(
        long traceId,
        long bindingId,
        long authorization,
        int flags,
        Node head,
        MutableInteger entryMark,
        MutableInteger valueMark,
        MutableInteger valueLimit,
        OctetsFW payload,
        KafkaCacheModel transformValue,
        int valuePaddingMax)
    {
        final KafkaCacheSegment segment = head.segment;
        assert segment != null;

        final KafkaCacheFile logFile = segment.logFile();

        int transformed = 0;
        if (payload != null)
        {
            if (transformValue == KafkaCacheModel.NONE)
            {
                valueLimit.value += logFile.writeBytes(valueLimit.value, payload);
            }
            else
            {
                // valueMaxLength re-derives the reservation's raw-value bound from the placeholder length
                // field writeProduceEntryStart already wrote -- that field sits before the value region so
                // it is never touched by value writes until the COMPLETE branch below finalizes it, so this
                // stays stable across every fragment of the same value. valuePaddingMax, in contrast, must
                // come in as a parameter rather than being re-read from its on-disk marker: a growing
                // transform's output can legitimately write past valueMaxLength bytes into that marker's
                // position, so a later fragment in the same value would read back corrupted data
                final int valueMaxLength = Math.max(logFile.readInt(valueMark.value - SIZE_OF_INT), 0);
                final int reservedMax = valueMaxLength + valuePaddingMax;

                final KafkaCacheModel.Output consumeTransformed = (buffer, index, length) ->
                {
                    final int written = valueLimit.value - valueMark.value;
                    if (written + length > reservedMax)
                    {
                        logFile.writeInt(entryMark.value + FIELD_OFFSET_FLAGS, CACHE_ENTRY_FLAGS_ABORTED);
                    }
                    else
                    {
                        logFile.writeBytes(valueLimit.value, buffer, index, length);
                        valueLimit.value += length;
                    }
                };

                final KafkaCacheModel.Result result = transformValue.transform(traceId, bindingId, authorization, flags,
                    payload.buffer(), payload.offset(), payload.limit(), consumeTransformed);

                if (result.status() == ModelStatus.REJECTED)
                {
                    transformed = -1;
                    logFile.writeInt(entryMark.value + FIELD_OFFSET_FLAGS, CACHE_ENTRY_FLAGS_ABORTED);
                }
                else if (result.status() == ModelStatus.COMPLETE)
                {
                    // the transformed value's real length rarely matches the reservation sized from the
                    // raw value -- finalize length in place and relocate paddingLen to absorb whatever
                    // slack remains, exactly as commitKeyOverride does for a transformed key
                    final int actualLength = valueLimit.value - valueMark.value;
                    final int finalPaddingLen = reservedMax - actualLength;
                    logFile.writeInt(valueMark.value - SIZE_OF_INT, actualLength);
                    logFile.writeInt(valueLimit.value, finalPaddingLen);
                }
            }
        }

        return transformed;
    }

    public void writeProduceEntryFin(
        Node head,
        MutableInteger entryMark,
        MutableInteger valueLimit,
        long acknowledge,
        Array32FW<KafkaHeaderFW> trailers,
        boolean trailersOverflowed)
    {
        final KafkaCacheSegment segment = head.segment;
        assert segment != null;

        final KafkaCacheFile logFile = segment.logFile();

        final int valuePaddingMax = logFile.readInt(valueLimit.value);
        valueLimit.value += SIZEOF_PADDING_LENGTH + valuePaddingMax;

        final  Array32FW<KafkaHeaderFW> headers = logFile.readBytes(valueLimit.value, headersRO::wrap);
        valueLimit.value += headers.sizeof();

        final int trailersAt = valueLimit.value;
        final int trailersSizeMax = SIZEOF_EMPTY_TRAILERS + logFile.readInt(trailersAt + SIZEOF_EMPTY_TRAILERS);

        if (!trailers.isEmpty())
        {
            logFile.writeBytes(trailersAt, trailers);
        }

        // the envelope claim reserved after the trailers belongs to the entry, so it is folded into the entry's
        // own trailing paddingLen/padding, exactly as writeEntryFinish does, keeping the entry contiguous with the next
        final int entryPaddingLenAt = trailersAt + (trailers.isEmpty() ? SIZEOF_EMPTY_TRAILERS : trailers.sizeof());
        final int reservedEnd = trailersAt + trailersSizeMax + SIZEOF_PADDING_LENGTH + trailersSizeMax;
        logFile.writeInt(entryPaddingLenAt, reservedEnd - entryPaddingLenAt - SIZEOF_PADDING_LENGTH);

        valueLimit.value = reservedEnd;

        logFile.writeLong(entryMark.value + FIELD_OFFSET_ACKNOWLEDGE, acknowledge);
        logFile.writeInt(entryMark.value + FIELD_OFFSET_FLAGS,
            trailersOverflowed ? CACHE_ENTRY_FLAGS_ABORTED : CACHE_ENTRY_FLAGS_COMPLETED);
    }

    public void commit(
        long offset)
    {
        if (offset > committedOffset)
        {
            committedOffset = offset;
        }
    }

    public long committed()
    {
        return committedOffset;
    }

    public KafkaCacheDoorbell replyDoorbell()
    {
        return replyDoorbell;
    }

    public KafkaCacheAckRecord ackRecord()
    {
        return ackRecord;
    }

    public void deleteAll()
    {
        Node node = sentinel.next;

        while (node != sentinel)
        {
            final Node next = node.next;

            if (next == sentinel)
            {
                node.segment(node.segment.freeze());
            }

            node.remove();
            node = next;
        }
    }

    public long retainAt(
        KafkaCacheSegment segment)
    {
        return segment.timestamp() + config.segmentMillis;
    }

    public long deleteAt(
        KafkaCacheSegment segment,
        long retentionMillisMax)
    {
        return segment.timestamp() + Math.min(config.retentionMillis, retentionMillisMax);
    }

    public long compactAt(
        KafkaCacheSegment segment)
    {
        final long dirtySince = segment.dirtySince();

        long cleanableAt = segment.cleanableAt();
        if (cleanableAt == Long.MAX_VALUE && dirtySince != NO_DIRTY_SINCE)
        {
            final double cleanableDirtyRatio = segment.cleanableDirtyRatio();
            if (cleanableDirtyRatio >= config.minCleanableDirtyRatio)
            {
                final long now = clock.millis();

                cleanableAt = Math.min(dirtySince + config.minCompactionLagMillis, now);
            }
            else if (cleanableDirtyRatio != 0.0 && config.maxCompactionLagMillis != Long.MAX_VALUE)
            {
                final long now = clock.millis();

                cleanableAt = Math.min(dirtySince + config.maxCompactionLagMillis, now);
            }

            if (cleanableAt != Long.MAX_VALUE)
            {
                segment.cleanableAt(cleanableAt);
            }
        }

        return cleanableAt;
    }

    public KafkaCacheCleanupPolicy cleanupPolicy()
    {
        return config.cleanupPolicy;
    }

    public long computeKeyHash(
        KafkaKeyFW key)
    {
        return computeHash(key);
    }

    @Override
    public String toString()
    {
        return String.format("[%s] %s[%d]", cache, topic, id);
    }

    private long computeHash(
        Flyweight keyOrHeader)
    {
        // TODO: compute null key hash in advance
        return KafkaCacheChecksum.compute(checksum, keyOrHeader.buffer(), keyOrHeader.offset(), keyOrHeader.sizeof());
    }

    // Overrides the already-reserved padded-key region in place with envelope's extracted key, in place of
    // KafkaPipeline's old SWITCH_KEY lane and KafkaEntrySink's single-slot buffering. The override must fit
    // within the padding the key's own model already reserved -- the log file only grows forward, so there
    // is nowhere else for a larger key to go. Returns false when it doesn't fit, so the caller aborts the
    // entry rather than writing a corrupt padded key, mirroring how a transformed value exceeding its own
    // reservation is handled elsewhere in this file.
    private boolean commitKeyOverride(
        KafkaCacheFile logFile,
        int entryAt,
        DirectBufferEx override)
    {
        final int position = entryAt + FIELD_OFFSET_PADDED_KEY;
        final KafkaCachePaddedKeyFW paddedKey = logFile.readBytes(position, paddedKeyRO::wrap);
        final int paddedKeySize = paddedKey.sizeof();
        final int overrideLength = override.capacity();
        final KafkaCachePaddedKeyFW.Builder paddedKeyBuilder = paddedKeyRW;
        final int keySize = paddedKeyBuilder
            .key(k -> k.length(overrideLength).value(override, 0, overrideLength)).sizeof();
        final int padding = paddedKeySize - keySize - SIZE_OF_INT;

        final boolean fits = padding >= 0;
        if (fits)
        {
            paddedKeyBuilder.padding(logFile.buffer(), 0, padding);
            final KafkaCachePaddedKeyFW newPaddedKey = paddedKeyBuilder.build();
            logFile.writeBytes(position, newPaddedKey.buffer(), newPaddedKey.offset(), newPaddedKey.sizeof());
        }
        return fits;
    }

    public final class Node
    {
        private volatile int segmentBytes;
        private volatile KafkaCacheSegment segment;
        private volatile KafkaCachePartition.Node previous;
        private volatile KafkaCachePartition.Node next;

        Node()
        {
            this.segmentBytes = 0;
            this.segment = null;
            this.previous = this;
            this.next = this;
        }

        Node(
            KafkaCacheSegment segment,
            int segmentBytes)
        {
            this.segmentBytes = segmentBytes;
            this.segment = requireNonNull(segment);
            this.previous = sentinel;
            this.next = sentinel;
        }

        public boolean sentinel()
        {
            return this == sentinel;
        }

        public int allocatedBytes()
        {
            return segment.logFile().allocated() + segment.indexFile().allocated();
        }

        public Node previous()
        {
            return previous;
        }

        public Node next()
        {
            return next;
        }

        public KafkaCacheSegment segment()
        {
            return segment;
        }

        public Node seekAncestor(
            long baseOffset)
        {
            Node ancestorNode = this;

            while (!ancestorNode.sentinel() && ancestorNode.segment.baseOffset() > baseOffset)
            {
                ancestorNode = ancestorNode.previous;
            }

            return ancestorNode;
        }

        public void remove()
        {
            assert segment != null;
            segment.delete();
            segment.close();

            next.previous = previous;
            previous.next = next;
        }

        public void segment(
            KafkaCacheSegment segment)
        {
            assert segment != null;
            final KafkaCacheSegment previous = this.segment;
            this.segment = segment;

            if (previous != segment)
            {
                previous.close();
            }
        }

        public void clean(
            long now)
        {
            assert next != sentinel; // not head segment

            if (segment.cleanableAt() <= now)
            {
                // TODO: use temporary files plus move to avoid corrupted log on restart
                segment.delete();

                final KafkaCacheSegment appender = new KafkaCacheSegment(clock, segment, config, appendBuf, sortSpaceRef);
                final KafkaCacheFile logFile = segment.logFile();
                final KafkaCacheFile deltaFile = segment.deltaFile();

                for (int logPosition = 0; logPosition < logFile.capacity(); )
                {
                    final KafkaCacheEntryFW logEntry = logFile.readBytes(logPosition, logEntryRO::wrap);
                    if ((logEntry.flags() & CACHE_ENTRY_FLAGS_DIRTY) == 0)
                    {
                        final long logOffset = logEntry.offset$();
                        final KafkaKeyFW key = logEntry.paddedKey().key();
                        final ArrayFW<KafkaHeaderFW> headers = logEntry.headers();
                        final int deltaPosition = logEntry.deltaPosition();
                        final long keyHash = computeHash(key);

                        final long offsetDelta = (int)(logOffset - segment.baseOffset());
                        final long indexEntry = (offsetDelta << 32) | appender.logFile().capacity();
                        appender.indexFile().appendLong(indexEntry);

                        final long keyHashEntry = keyHash << 32 | appender.logFile().capacity();
                        appender.hashFile().appendLong(keyHashEntry);

                        headers.forEach(header ->
                        {
                            final long headerHash = computeHash(header);
                            final long headerHashEntry = headerHash << 32 | appender.logFile().capacity();
                            appender.hashFile().appendLong(headerHashEntry);
                        });

                        appender.logFile().appendBytes(logEntry);
                        if (deltaPosition != -1)
                        {
                            final int newLogEntryAt = appender.logFile().capacity() - logEntry.sizeof();
                            appender.logFile().writeInt(newLogEntryAt + FIELD_OFFSET_DELTA_POSITION, deltaFile.capacity());

                            final KafkaCacheDeltaFW deltaEntry = deltaFile.readBytes(deltaPosition, deltaEntryRO::wrap);
                            appender.deltaFile().appendBytes(deltaEntry);
                        }

                        // note: keys cleanup must also retain non-zero base offsets when spanning multiple segments
                        final int deltaBaseOffset = 0;
                        final long keyEntry = keyHash << 32 | deltaBaseOffset;
                        appender.keysFile().appendLong(keyEntry);

                        appender.lastOffset(logOffset);
                    }

                    logPosition = logEntry.limit();
                }

                segment.close();

                final KafkaCacheSegment frozen = appender.freeze();
                appender.close();

                if (frozen.logFile().empty())
                {
                    frozen.delete();
                    remove();
                }
                else
                {
                    segment(frozen);
                }
            }
        }

        public void findAndAbortProducerId(
            long producerId,
            KafkaCacheEntryFW cacheEntry)
        {
            final KafkaCacheFile logFile = segment.logFile();

            for (int offsetBytes = 0; offsetBytes < logFile.capacity(); offsetBytes = cacheEntry.limit())
            {
                final KafkaCacheEntryFW entry = logFile.readBytes(offsetBytes, cacheEntry::wrap);
                if (entry.ownerId() == producerId && (entry.flags() & CACHE_ENTRY_FLAGS_CONTROL) == 0x00)
                {
                    logFile.writeInt(entry.offset() + FIELD_OFFSET_FLAGS, CACHE_ENTRY_FLAGS_ABORTED);
                }
            }
        }

        public KafkaCacheEntryFW findAndMarkAncestor(
            KafkaKeyFW key,
            long hash,
            long descendantOffset,
            KafkaCacheEntryFW ancestorEntry)
        {
            KafkaCacheEntryFW ancestor = null;

            ancestor:
            if (key.length() != -1)
            {
                final KafkaCacheIndexFile hashFile = segment.hashFile();
                final KafkaCacheFile logFile = segment.logFile();
                long hashCursor = hashFile.last((int) hash);
                int position = cursorValue(hashCursor);
                while (position != NEXT_SEGMENT_VALUE && position != RETRY_SEGMENT_VALUE)
                {
                    final KafkaCacheEntryFW cacheEntry = logFile.readBytes(position, ancestorEntry::wrap);
                    assert cacheEntry != null;
                    if (!isAbortedEntry(cacheEntry) &&
                        !isControlEntry(cacheEntry) &&
                        key.equals(cacheEntry.paddedKey().key()))
                    {
                        ancestor = cacheEntry;
                        markDescendantAndDirty(ancestor, descendantOffset);
                        break ancestor;
                    }
                    hashCursor = hashFile.lower((int) hash, hashCursor);
                    position = cursorValue(hashCursor);
                }
                assert position == NEXT_SEGMENT_VALUE || position == RETRY_SEGMENT_VALUE;
            }

            return ancestor;
        }

        public KafkaCacheEntryFW findEntry(
            KafkaCacheEntryFW entry,
            long partitionOffset)
        {
            KafkaCacheEntryFW found = null;

            if (!sentinel())
            {
                final int offsetDelta = (int)(partitionOffset - segment.baseOffset());
                final long cursor = segment.indexFile().first(offsetDelta);
                final int position = KafkaCacheCursorRecord.cursorValue(cursor);

                if (position != NEXT_SEGMENT_VALUE && position != RETRY_SEGMENT_VALUE)
                {
                    found = segment.logFile().readBytes(position, entry::tryWrap);
                }
            }

            return found;
        }

        public void markAbortedIfPresent(
            KafkaCacheEntryFW entry,
            long partitionOffset)
        {
            final KafkaCacheEntryFW present = findEntry(entry, partitionOffset);

            if (present != null && (present.flags() & CACHE_ENTRY_FLAGS_ABORTED) == 0)
            {
                segment.logFile().writeInt(present.offset() + FIELD_OFFSET_FLAGS, CACHE_ENTRY_FLAGS_ABORTED);
            }
        }

        private void markDescendantAndDirty(
            KafkaCacheEntryFW ancestor,
            long descendantOffset)
        {
            final KafkaCacheFile logFile = segment.logFile();
            logFile.writeLong(ancestor.offset() + FIELD_OFFSET_DESCENDANT, descendantOffset);
            logFile.writeInt(ancestor.offset() + FIELD_OFFSET_FLAGS, CACHE_ENTRY_FLAGS_DIRTY);
            segment.markDirtyBytes(ancestor.sizeof());
        }

        public void markDirty(
            KafkaCacheEntryFW entry)
        {
            if ((entry.flags() & CACHE_ENTRY_FLAGS_DIRTY) == 0)
            {
                final KafkaCacheFile logFile = segment.logFile();
                logFile.writeInt(entry.offset() + FIELD_OFFSET_FLAGS, CACHE_ENTRY_FLAGS_DIRTY);
                segment.markDirtyBytes(entry.sizeof());
            }
        }

        @Override
        public String toString()
        {
            Function<KafkaCacheSegment, String> baseOffset = s -> s != null ? Long.toString(s.baseOffset()) : "sentinel";
            return String.format("[%s] %s", getClass().getSimpleName(), baseOffset.apply(segment));
        }

        private boolean isControlEntry(
            KafkaCacheEntryFW cacheEntry)
        {
            return (cacheEntry.flags() & CACHE_ENTRY_FLAGS_CONTROL) != 0;
        }

        private boolean isAbortedEntry(
            KafkaCacheEntryFW cacheEntry)
        {
            return (cacheEntry.flags() & CACHE_ENTRY_FLAGS_ABORTED) != 0;
        }
    }

    private static Path createDirectories(
        Path directory)
    {
        try
        {
            Files.createDirectories(directory);
        }
        catch (IOException ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }

        return directory;
    }
}
