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

import static io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaTimestampType.ADVISORY;
import static io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaTimestampType.AUTHORITATIVE;

import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntFunction;

import org.agrona.IoUtil;

import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaOffsetType;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.KafkaTimestampType;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;

public final class KafkaCacheSegment extends KafkaCacheObject<KafkaCacheSegment>
{
    private static final long OFFSET_LIVE = KafkaOffsetType.LIVE.value();

    private final Clock clock;
    private final Path location;
    private final String name;
    private final int id;
    private final long baseOffset;
    private final AtomicReference<Runnable> closedHook = new AtomicReference<>();
    private long timestamp;

    private final KafkaCacheFile logFile;
    private final KafkaCacheFile deltaFile;
    private final KafkaCacheIndexFile indexFile;
    private final KafkaCacheIndexFile hashFile;
    private final KafkaCacheIndexFile keysFile;
    private final KafkaCacheIndexFile nullsFile;

    private long lastOffset;

    private int dirtyBytes;
    private long dirtySince = -1L;
    private long cleanableAt = Long.MAX_VALUE;

    private long modifiedAt;
    private KafkaTimestampType modifiedType = ADVISORY;

    public KafkaCacheSegment(
        Clock clock,
        KafkaCacheSegment segment,
        KafkaCacheTopicConfig config,
        MutableDirectBufferEx appendBuf,
        IntFunction<long[]> sortSpaceRef)
    {
        this(clock,
                segment.location,
                config,
                segment.name,
                segment.id,
                segment.baseOffset,
                appendBuf,
                sortSpaceRef);
    }

    public KafkaCacheSegment(
        Clock clock,
        Path location,
        KafkaCacheTopicConfig config,
        String name,
        int id,
        long baseOffset,
        MutableDirectBufferEx appendBuf,
        IntFunction<long[]> sortSpaceRef)
    {
        this.clock = clock;
        this.location = location;
        this.name = name;
        this.id = id;
        this.baseOffset = baseOffset;
        this.lastOffset = OFFSET_LIVE;
        this.timestamp = clock.millis();

        final int segmentBytes = config.effectiveSegmentBytes();
        final int indexBytes = config.segmentIndexBytes;
        KafkaCacheFile log = null;
        KafkaCacheFile delta = null;
        KafkaCacheIndexFile index = null;
        KafkaCacheIndexFile hash = null;
        KafkaCacheIndexFile keys = null;
        KafkaCacheIndexFile nulls = null;

        try
        {
            log = new KafkaCacheFile.Log(location, baseOffset, segmentBytes, appendBuf);
            delta = new KafkaCacheFile.Delta(location, baseOffset, segmentBytes, appendBuf);
            index = new KafkaCacheFile.Index(location, baseOffset, indexBytes, appendBuf);
            hash = new KafkaCacheFile.HashScan(location, baseOffset, indexBytes, appendBuf, sortSpaceRef);
            keys = new KafkaCacheFile.KeysScan(location, baseOffset, indexBytes, appendBuf, sortSpaceRef);
            nulls = new KafkaCacheFile.NullsScan(location, baseOffset, indexBytes, appendBuf, sortSpaceRef);
        }
        catch (UncheckedIOException ex)
        {
            discard(log, delta, index, hash, keys, nulls);
            throw ex;
        }

        this.logFile = log;
        this.deltaFile = delta;
        this.indexFile = index;
        this.hashFile = hash;
        this.keysFile = keys;
        this.nullsFile = nulls;
    }

    public static KafkaCacheSegment produce(
        Clock clock,
        Path location,
        KafkaCacheTopicConfig config,
        String name,
        int id,
        long baseOffset,
        MutableDirectBufferEx appendBuf)
    {
        return new KafkaCacheSegment(clock, location, config, name, id, baseOffset, appendBuf);
    }

    private KafkaCacheSegment(
        Clock clock,
        Path location,
        KafkaCacheTopicConfig config,
        String name,
        int id,
        long baseOffset,
        MutableDirectBufferEx appendBuf)
    {
        this.clock = clock;
        this.location = location;
        this.name = name;
        this.id = id;
        this.baseOffset = baseOffset;
        this.lastOffset = OFFSET_LIVE;
        this.timestamp = clock.millis();

        KafkaCacheFile log = null;
        KafkaCacheIndexFile index = null;

        try
        {
            log = new KafkaCacheFile.Log(location, baseOffset, config.effectiveSegmentBytes(), appendBuf);
            index = new KafkaCacheFile.Index(location, baseOffset, config.segmentIndexBytes, appendBuf);
        }
        catch (UncheckedIOException ex)
        {
            discard(log, index);
            throw ex;
        }

        this.logFile = log;
        this.deltaFile = KafkaCacheFile.noFile();
        this.indexFile = index;
        this.hashFile = KafkaCacheIndexFile.noIndexFile();
        this.keysFile = KafkaCacheIndexFile.noIndexFile();
        this.nullsFile = KafkaCacheIndexFile.noIndexFile();
    }

    private static KafkaCacheSegment frozenProduce(
        Clock clock,
        Path location,
        String name,
        int id,
        long baseOffset,
        long lastOffset,
        long timestamp)
    {
        return new KafkaCacheSegment(clock, location, name, id, baseOffset, lastOffset, timestamp,
            new KafkaCacheFile.Log(location, baseOffset), new KafkaCacheFile.Index(location, baseOffset));
    }

    private KafkaCacheSegment(
        Clock clock,
        Path location,
        String name,
        int id,
        long baseOffset,
        long lastOffset,
        long timestamp,
        KafkaCacheFile log,
        KafkaCacheIndexFile index)
    {
        this.clock = clock;
        this.location = location;
        this.name = name;
        this.id = id;
        this.baseOffset = baseOffset;
        this.lastOffset = lastOffset;
        this.timestamp = timestamp;
        this.logFile = log;
        this.deltaFile = KafkaCacheFile.noFile();
        this.indexFile = index;
        this.hashFile = KafkaCacheIndexFile.noIndexFile();
        this.keysFile = KafkaCacheIndexFile.noIndexFile();
        this.nullsFile = KafkaCacheIndexFile.noIndexFile();
    }

    private static void discard(
        KafkaCacheFile... files)
    {
        for (KafkaCacheFile file : files)
        {
            if (file != null)
            {
                file.close();
                IoUtil.delete(file.location().toFile(), true);
            }
        }
    }

    public KafkaCacheSegment(
        Clock clock,
        Path location,
        String name,
        int id,
        long baseOffset,
        long lastOffset,
        long timestamp)
    {
        this.clock = clock;
        this.location = location;
        this.name = name;
        this.id = id;
        this.baseOffset = baseOffset;
        this.lastOffset = lastOffset;
        this.timestamp = timestamp;
        this.logFile = new KafkaCacheFile.Log(location, baseOffset);
        this.deltaFile = new KafkaCacheFile.Delta(location, baseOffset);
        this.indexFile = new KafkaCacheFile.Index(location, baseOffset);
        this.hashFile = new KafkaCacheFile.HashIndex(location, baseOffset);
        this.keysFile = new KafkaCacheFile.KeysIndex(location, baseOffset);
        this.nullsFile = new KafkaCacheFile.NullsIndex(location, baseOffset);
    }

    private KafkaCacheSegment(
        Clock clock,
        Path location,
        String name,
        int id,
        long baseOffset)
    {
        this.clock = clock;
        this.location = location;
        this.name = name;
        this.id = id;
        this.baseOffset = baseOffset;
        this.lastOffset = OFFSET_LIVE;
        this.timestamp = clock.millis();
        this.logFile = KafkaCacheFile.noFile();
        this.deltaFile = KafkaCacheFile.noFile();
        this.indexFile = KafkaCacheIndexFile.noIndexFile();
        this.hashFile = KafkaCacheIndexFile.noIndexFile();
        this.keysFile = KafkaCacheIndexFile.noIndexFile();
        this.nullsFile = KafkaCacheIndexFile.noIndexFile();
    }

    public static KafkaCacheSegment fileless(
        Clock clock,
        Path location,
        String name,
        int id,
        long baseOffset)
    {
        return new KafkaCacheSegment(clock, location, name, id, baseOffset);
    }

    public boolean fileless()
    {
        return logFile.fileless();
    }

    public Path location()
    {
        return location;
    }

    public String name()
    {
        return name;
    }

    public int id()
    {
        return id;
    }

    public long baseOffset()
    {
        return baseOffset;
    }

    public void lastOffset(
        long lastOffset)
    {
        assert lastOffset > this.lastOffset;
        this.lastOffset = lastOffset;
    }

    public long lastOffset()
    {
        return lastOffset;
    }

    public long nextOffset()
    {
        return lastOffset == OFFSET_LIVE ? baseOffset : lastOffset + 1;
    }

    public long timestamp()
    {
        return timestamp;
    }

    public void modifiedAt(
        long timestamp,
        KafkaTimestampType timestampType)
    {
        modifiedType = timestampType;

        if (timestampType == AUTHORITATIVE)
        {
            modifiedAt = Math.max(modifiedAt, timestamp);
        }
    }

    public KafkaCacheFile logFile()
    {
        return logFile;
    }

    public KafkaCacheFile deltaFile()
    {
        return deltaFile;
    }

    public KafkaCacheIndexFile indexFile()
    {
        return indexFile;
    }

    public KafkaCacheIndexFile hashFile()
    {
        return hashFile;
    }

    public KafkaCacheIndexFile nullsFile()
    {
        return nullsFile;
    }

    public KafkaCacheIndexFile keysFile()
    {
        return keysFile;
    }

    public KafkaCacheSegment freeze()
    {
        return fileless() ? this : freezeFiles();
    }

    private KafkaCacheSegment freezeFiles()
    {
        final boolean produce = hashFile.fileless();

        logFile.freeze();
        deltaFile.freeze();
        indexFile.freeze();
        hashFile.freeze();
        nullsFile.freeze();
        keysFile.freeze();

        final long frozenAt = modifiedType == AUTHORITATIVE ? modifiedAt : clock.millis();
        final KafkaCacheSegment frozen = produce
            ? frozenProduce(clock, location, name, id, baseOffset, lastOffset, frozenAt)
            : new KafkaCacheSegment(clock, location, name, id, baseOffset, lastOffset, frozenAt);

        frozen.dirtySince = dirtySince;
        frozen.dirtyBytes = dirtyBytes;
        frozen.cleanableAt = cleanableAt;

        return frozen;
    }

    public void delete()
    {
        logFile.delete();
        indexFile.delete();
        hashFile.delete();
        nullsFile.delete();
        deltaFile.delete();
        keysFile.delete();
    }

    public long cleanableAt()
    {
        return cleanableAt;
    }

    public void cleanableAt(
        long cleanableAt)
    {
        this.cleanableAt = cleanableAt;
    }

    public long dirtySince()
    {
        return dirtySince;
    }

    public void markDirtyBytes(
        int dirtyBytes)
    {
        if (this.dirtyBytes == 0)
        {
            this.dirtySince = clock.millis();
        }

        this.dirtyBytes += dirtyBytes;
    }

    public double cleanableDirtyRatio()
    {
        final int capacity = logFile.capacity();
        return capacity == 0 ? 0.0 : (double) dirtyBytes / capacity;
    }

    @Override
    public String toString()
    {
        return String.format("[%s] %s[%d] @ %d +%d", getClass().getSimpleName(), name, id, baseOffset, references());
    }

    @Override
    protected KafkaCacheSegment self()
    {
        return this;
    }

    public void whenClosed(
        Runnable hook)
    {
        closedHook.set(hook);

        if (closed())
        {
            runClosedHook();
        }
    }

    @Override
    protected void onClosed()
    {
        logFile.close();
        indexFile.close();
        hashFile.close();
        nullsFile.close();
        deltaFile.close();
        keysFile.close();

        runClosedHook();
    }

    private void runClosedHook()
    {
        final Runnable hook = closedHook.getAndSet(null);

        if (hook != null)
        {
            hook.run();
        }
    }
}
