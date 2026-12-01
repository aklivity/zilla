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

import static java.nio.file.StandardOpenOption.APPEND;
import static java.nio.file.StandardOpenOption.CREATE_NEW;
import static java.nio.file.StandardOpenOption.READ;
import static java.nio.file.StandardOpenOption.WRITE;
import static java.util.Objects.requireNonNull;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileChannel.MapMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.IntFunction;

import org.agrona.IoUtil;
import org.agrona.LangUtil;

import io.aklivity.zilla.runtime.binding.kafka.internal.types.Flyweight;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class KafkaCacheFile implements AutoCloseable
{
    private static final String EXT_LOG = ".log";
    private static final String EXT_DELTA = ".delta";
    private static final String EXT_INDEX = ".index";
    private static final String EXT_HSCAN = ".hscan";
    private static final String EXT_HSCAN_WORK = ".hscan.work";
    private static final String EXT_HINDEX = ".hindex";
    private static final String EXT_NSCAN = ".nscan";
    private static final String EXT_NSCAN_WORK = ".nscan.work";
    private static final String EXT_NINDEX = ".nindex";
    private static final String EXT_KSCAN = ".kscan";
    private static final String EXT_KSCAN_WORK = ".kscan.work";
    private static final String EXT_KINDEX = ".kindex";

    private static final String FORMAT_FILE = "%%019d%s";
    private static final String FORMAT_LOG_FILE = String.format(FORMAT_FILE, EXT_LOG);
    private static final String FORMAT_DELTA_FILE = String.format(FORMAT_FILE, EXT_DELTA);
    private static final String FORMAT_INDEX_FILE = String.format(FORMAT_FILE, EXT_INDEX);
    private static final String FORMAT_HSCAN_FILE = String.format(FORMAT_FILE, EXT_HSCAN);
    private static final String FORMAT_HINDEX_FILE = String.format(FORMAT_FILE, EXT_HINDEX);
    private static final String FORMAT_NSCAN_FILE = String.format(FORMAT_FILE, EXT_NSCAN);
    private static final String FORMAT_NINDEX_FILE = String.format(FORMAT_FILE, EXT_NINDEX);
    private static final String FORMAT_KSCAN_FILE = String.format(FORMAT_FILE, EXT_KSCAN);
    private static final String FORMAT_KINDEX_FILE = String.format(FORMAT_FILE, EXT_KINDEX);

    private final Path location;
    private final MappedByteBuffer mappedByteBuf;
    private final MutableDirectBufferEx mappedBuf;
    private final FileChannel appender;
    private final MutableDirectBufferEx appendBuf;
    private final ByteBuffer appendByteBuf;

    private volatile int maxCapacity;
    private volatile int capacity;   // only ever increases
    private int markValue;
    private int extent;
    private int appendCount;

    public KafkaCacheFile(
        Path location,
        int capacity,
        MutableDirectBufferEx appendBuf)
    {
        this.location = location;
        this.mappedByteBuf = mapCreateAppend(location, capacity);
        this.mappedBuf = new UnsafeBufferEx(mappedByteBuf);
        this.appender = openAppender(location, mappedByteBuf);
        this.appendBuf = requireNonNull(appendBuf);
        this.appendByteBuf = requireNonNull(appendBuf.byteBuffer());
        this.capacity = 0;
        this.maxCapacity = capacity;
    }

    KafkaCacheFile(
        Path location,
        int capacity,
        MutableDirectBufferEx appendBuf,
        FileChannel appender)
    {
        this.location = location;
        this.mappedByteBuf = mapCreateAppend(location, capacity);
        this.mappedBuf = new UnsafeBufferEx(mappedByteBuf);
        this.appender = appender;
        this.appendBuf = requireNonNull(appendBuf);
        this.appendByteBuf = requireNonNull(appendBuf.byteBuffer());
        this.capacity = 0;
        this.maxCapacity = capacity;
    }

    protected KafkaCacheFile()
    {
        this.location = null;
        this.mappedByteBuf = null;
        this.mappedBuf = new UnsafeBufferEx(new byte[0]);
        this.appender = null;
        this.appendBuf = null;
        this.appendByteBuf = null;
        this.capacity = 0;
        this.maxCapacity = 0;
    }

    public KafkaCacheFile(
        Path location)
    {
        this.location = location;
        this.mappedByteBuf = mapReadWrite(location);
        this.mappedBuf = new UnsafeBufferEx(mappedByteBuf);
        this.appender = null;
        this.appendBuf = null;
        this.appendByteBuf = null;
        this.capacity = mappedBuf.capacity();
        this.maxCapacity = mappedBuf.capacity();
    }

    public static KafkaCacheFile noFile()
    {
        return new KafkaCacheFile();
    }

    public DirectBufferEx buffer()
    {
        return mappedBuf;
    }

    public Path location()
    {
        return location;
    }

    public int capacity()
    {
        return capacity;
    }

    public int allocated()
    {
        return Math.max(extent, capacity);
    }

    public int available()
    {
        return maxCapacity - capacity;
    }

    public int appendCount()
    {
        return appendCount;
    }

    public void mark()
    {
        this.markValue = capacity;
    }

    public int markValue()
    {
        return markValue;
    }

    public <T> T readBytes(
        int position,
        Flyweight.Visitor<T> visitor)
    {
        return visitor.visit(mappedBuf, position, capacity);
    }

    public <T> T readBytes(
        int position,
        int maxLimit,
        Flyweight.Visitor<T> visitor)
    {
        return visitor.visit(mappedBuf, position, maxLimit);
    }

    public int readInt(
        int position)
    {
        return mappedBuf.getInt(position);
    }

    public long readLong(
        int position)
    {
        return mappedBuf.getLong(position);
    }

    public int writeBytes(
        int position,
        Flyweight flyweight)
    {
        final int length = flyweight.sizeof();
        writeBytes(position, flyweight.buffer(), flyweight.offset(), length);
        return length;
    }

    public void writeBytes(
        int position,
        DirectBufferEx srcBuffer,
        int srcIndex,
        int length)
    {
        mappedBuf.putBytes(position, srcBuffer, srcIndex, length);
    }

    public void writeLong(
        int position,
        long value)
    {
        mappedBuf.putLong(position, value);
    }

    public void writeInt(
        int position,
        int value)
    {
        mappedBuf.putInt(position, value);
    }

    public boolean reserve(
        int length)
    {
        return length <= available() && tryExtend(capacity + length);
    }

    public void advance(
        int position)
    {
        assert position >= capacity;
        assert position - capacity <= maxCapacity;

        if (position <= maxCapacity)
        {
            extend(position);
            capacity = position;
        }
    }

    public boolean appendBytes(
        Flyweight flyweight)
    {
        return appendBytes(flyweight.buffer(), flyweight.offset(), flyweight.sizeof());
    }

    public boolean appendBytes(
        DirectBufferEx srcBuffer)
    {
        return appendBytes(srcBuffer, 0, srcBuffer.capacity());
    }

    public boolean appendBytes(
        DirectBufferEx srcBuffer,
        int srcIndex,
        int length)
    {
        final boolean writable = available() >= length && tryExtend(capacity + length);

        if (writable)
        {
            mappedBuf.putBytes(capacity, srcBuffer, srcIndex, length);
            capacity += length;
        }

        return writable;
    }

    public boolean appendLong(
        long value)
    {
        final boolean writable = available() >= Long.BYTES && tryExtend(capacity + Long.BYTES);

        if (writable)
        {
            mappedBuf.putLong(capacity, value);
            capacity += Long.BYTES;
        }

        return writable;
    }

    public boolean appendInt(
        int value)
    {
        final boolean writable = available() >= Integer.BYTES && tryExtend(capacity + Integer.BYTES);

        if (writable)
        {
            mappedBuf.putInt(capacity, value);
            capacity += Integer.BYTES;
        }

        return writable;
    }

    public void freeze()
    {
        try
        {
            if (appender != null)
            {
                if (appender.isOpen() && extent > capacity)
                {
                    appender.truncate(capacity);
                    extent = capacity;
                }
                appender.close();
                maxCapacity = capacity;
            }
        }
        catch (IOException ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }
    }

    public void delete()
    {
        if (location != null)
        {
            try
            {
                Files.deleteIfExists(location);
            }
            catch (IOException ex)
            {
                LangUtil.rethrowUnchecked(ex);
            }
        }
    }

    public boolean fileless()
    {
        return location == null;
    }

    public boolean empty()
    {
        return capacity == 0;
    }

    @Override
    public String toString()
    {
        final Path name = location != null ? location.getFileName() : null;
        return String.format("[%s] %s (%d)", getClass().getSimpleName(), name, capacity);
    }

    @Override
    public void close()
    {
        if (mappedByteBuf != null)
        {
            IoUtil.unmap(mappedByteBuf);
        }
    }

    private void extend(
        int end)
    {
        try
        {
            extendZeroFill(end);
        }
        catch (IOException ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }
    }

    private boolean tryExtend(
        int end)
    {
        boolean extended = true;

        try
        {
            extendZeroFill(end);
        }
        catch (IOException ex)
        {
            extended = false;
        }

        return extended;
    }

    private void extendZeroFill(
        int end) throws IOException
    {
        if (end > extent)
        {
            final int step = appendBuf.capacity();
            final int target = Math.min((end + step - 1) / step * step, maxCapacity);

            appendBuf.setMemory(0, step, (byte) 0);

            while (extent < target)
            {
                final int length = Math.min(target - extent, step);
                appendByteBuf.clear();
                appendByteBuf.limit(length);

                int written = 0;
                while (written < length)
                {
                    written += appender.write(appendByteBuf);
                    appendCount++;
                }

                extent += length;
            }
        }
    }

    private static MappedByteBuffer mapCreateAppend(
        Path file,
        int capacity)
    {
        MappedByteBuffer mapped = null;

        IoUtil.delete(file.toFile(), true);

        try (FileChannel channel = FileChannel.open(file, CREATE_NEW, READ, WRITE))
        {
            mapped = channel.map(MapMode.READ_WRITE, 0, capacity);
            channel.truncate(0L);
        }
        catch (IOException ex)
        {
            IoUtil.delete(file.toFile(), true);
            throw new UncheckedIOException(ex);
        }

        assert mapped != null;
        return mapped;
    }

    private static MappedByteBuffer mapReadWrite(
        Path file)
    {
        MappedByteBuffer mapped = null;

        try (FileChannel channel = FileChannel.open(file, READ, WRITE))
        {
            mapped = channel.map(MapMode.READ_WRITE, 0, channel.size());
        }
        catch (IOException ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }

        assert mapped != null;
        return mapped;
    }

    private static FileChannel openAppender(
        Path file,
        MappedByteBuffer mapped)
    {
        FileChannel channel = null;

        try
        {
            channel = FileChannel.open(file, APPEND);
        }
        catch (IOException ex)
        {
            IoUtil.unmap(mapped);
            IoUtil.delete(file.toFile(), true);
            throw new UncheckedIOException(ex);
        }

        assert channel != null;
        return channel;
    }

    public static final class Log extends KafkaCacheFile
    {
        public Log(
            Path location,
            long baseOffset,
            int capacity,
            MutableDirectBufferEx appendBuf)
        {
            super(location.resolve(String.format(FORMAT_LOG_FILE, baseOffset)), capacity, appendBuf);
        }

        public Log(
            Path location,
            long baseOffset)
        {
            super(location.resolve(String.format(FORMAT_LOG_FILE, baseOffset)));
        }
    }

    public static final class Index extends KafkaCacheIndexFile.SortedByKey
    {
        public Index(
            Path location,
            long baseOffset,
            int capacity,
            MutableDirectBufferEx appendBuf)
        {
            super(location.resolve(String.format(FORMAT_INDEX_FILE, baseOffset)), capacity, appendBuf);
        }

        public Index(
            Path location,
            long baseOffset)
        {
            super(location.resolve(String.format(FORMAT_INDEX_FILE, baseOffset)));
        }
    }

    public static final class HashScan extends KafkaCacheIndexFile.SortedByValue
    {
        public HashScan(
            Path location,
            long baseOffset,
            int capacity,
            MutableDirectBufferEx appendBuf,
            IntFunction<long[]> sortSpaceRef)
        {
            super(location.resolve(String.format(FORMAT_HSCAN_FILE, baseOffset)), capacity, appendBuf, sortSpaceRef);
        }

        @Override
        public void freeze()
        {
            super.freeze();

            final Path hscan = location();
            final String filename = hscan.getFileName().toString();
            final Path hscanWork = hscan.resolveSibling(filename.replace(EXT_HSCAN, EXT_HSCAN_WORK));
            final Path hindex = hscan.resolveSibling(filename.replace(EXT_HSCAN, EXT_HINDEX));

            sortByKey(hscanWork, hindex);
        }
    }

    public static final class HashIndex extends KafkaCacheIndexFile.SortedByKey
    {
        public HashIndex(
            Path location,
            long baseOffset)
        {
            super(location.resolve(String.format(FORMAT_HINDEX_FILE, baseOffset)));
        }
    }

    public static final class KeysScan extends KafkaCacheIndexFile.SortedByValue
    {
        public KeysScan(
            Path location,
            long baseOffset,
            int capacity,
            MutableDirectBufferEx appendBuf,
            IntFunction<long[]> sortSpaceRef)
        {
            super(location.resolve(String.format(FORMAT_KSCAN_FILE, baseOffset)), capacity, appendBuf, sortSpaceRef);
        }

        @Override
        public void freeze()
        {
            super.freeze();

            final Path kscan = location();
            final String filename = kscan.getFileName().toString();
            final Path kscanWork = kscan.resolveSibling(filename.replace(EXT_KSCAN, EXT_KSCAN_WORK));
            final Path kindex = kscan.resolveSibling(filename.replace(EXT_KSCAN, EXT_KINDEX));

            sortByKeyUnique(kscanWork, kindex);
        }
    }

    public static final class KeysIndex extends KafkaCacheIndexFile.SortedByKey
    {
        public KeysIndex(
            Path location,
            long baseOffset)
        {
            super(location.resolve(String.format(FORMAT_KINDEX_FILE, baseOffset)));
        }
    }

    public static final class NullsScan extends KafkaCacheIndexFile.SortedByValue
    {
        public NullsScan(
            Path location,
            long baseOffset,
            int capacity,
            MutableDirectBufferEx appendBuf,
            IntFunction<long[]> sortSpaceRef)
        {
            super(location.resolve(String.format(FORMAT_NSCAN_FILE, baseOffset)), capacity, appendBuf, sortSpaceRef);
        }

        @Override
        public void freeze()
        {
            super.freeze();

            final Path nscan = location();
            final String filename = nscan.getFileName().toString();
            final Path nscanWork = nscan.resolveSibling(filename.replace(EXT_NSCAN, EXT_NSCAN_WORK));
            final Path nindex = nscan.resolveSibling(filename.replace(EXT_NSCAN, EXT_NINDEX));

            sortByKeyUnique(nscanWork, nindex);
        }
    }

    public static final class NullsIndex extends KafkaCacheIndexFile.SortedByKey
    {
        public NullsIndex(
            Path location,
            long baseOffset)
        {
            super(location.resolve(String.format(FORMAT_NINDEX_FILE, baseOffset)));
        }
    }

    public static final class Delta extends KafkaCacheFile
    {
        public Delta(
            Path location,
            long baseOffset,
            int capacity,
            MutableDirectBufferEx appendBuf)
        {
            super(location.resolve(String.format(FORMAT_DELTA_FILE, baseOffset)), capacity, appendBuf);
        }

        public Delta(
            Path location,
            long baseOffset)
        {
            super(location.resolve(String.format(FORMAT_DELTA_FILE, baseOffset)));
        }
    }
}
