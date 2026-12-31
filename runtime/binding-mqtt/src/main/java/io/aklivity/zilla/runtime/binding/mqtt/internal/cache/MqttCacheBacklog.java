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
package io.aklivity.zilla.runtime.binding.mqtt.internal.cache;

import java.io.File;
import java.nio.MappedByteBuffer;
import java.nio.file.Path;
import java.util.function.LongSupplier;

import org.agrona.IoUtil;
import org.agrona.collections.Long2LongHashMap;
import org.agrona.collections.LongArrayQueue;

import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public final class MqttCacheBacklog implements MqttCacheRegion, AutoCloseable
{
    private static final long NO_REFERENCES = 0L;

    private final File file;
    private final MappedByteBuffer mapped;
    private final UnsafeBufferEx buffer;
    private final int capacity;
    private final LongArrayQueue sequences = new LongArrayQueue();
    private final LongArrayQueue reservedAt = new LongArrayQueue();
    private final LongSupplier clock;
    private final Long2LongHashMap references = new Long2LongHashMap(NO_REFERENCES);

    private long head;
    private Runnable released = () ->
    {
    };

    public MqttCacheBacklog(
        Path path,
        int capacity)
    {
        this(path, capacity, System::nanoTime);
    }

    public MqttCacheBacklog(
        Path path,
        int capacity,
        LongSupplier clock)
    {
        this.clock = clock;
        this.file = path.toFile();
        this.capacity = capacity;
        IoUtil.delete(file, true);
        this.mapped = IoUtil.mapNewFile(file, capacity);
        this.buffer = new UnsafeBufferEx(mapped);
    }

    @Override
    public UnsafeBufferEx buffer()
    {
        return buffer;
    }

    @Override
    public int capacity()
    {
        return capacity;
    }

    public void onReleased(
        Runnable released)
    {
        this.released = released;
    }

    @Override
    public long tryReserve(
        int length)
    {
        assert length <= capacity;

        final int offset = (int) (head % capacity);
        final long start = offset + length > capacity ? head + capacity - offset : head;
        final long end = start + length;

        long sequence = -1L;
        if (end - oldest() <= capacity)
        {
            head = end;
            sequences.addLong(start);
            reservedAt.addLong(clock.getAsLong());
            references.put(start, 1L);
            sequence = start;
        }

        return sequence;
    }

    @Override
    public int offsetOf(
        long sequence)
    {
        return (int) (sequence % capacity);
    }

    @Override
    public void retain(
        long sequence)
    {
        references.put(sequence, references.get(sequence) + 1L);
    }

    @Override
    public void release(
        long sequence)
    {
        final long remaining = references.get(sequence) - 1L;

        if (remaining > NO_REFERENCES)
        {
            references.put(sequence, remaining);
        }
        else
        {
            references.remove(sequence);

            boolean advanced = false;
            while (!sequences.isEmpty() && !references.containsKey(sequences.peekLong()))
            {
                sequences.removeLong();
                reservedAt.removeLong();
                advanced = true;
            }

            if (advanced)
            {
                released.run();
            }
        }
    }

    @Override
    public boolean valid(
        long sequence)
    {
        return true;
    }

    public long usedBytes()
    {
        return head - oldest();
    }

    public long oldestAgeNanos()
    {
        return reservedAt.isEmpty() ? 0L : clock.getAsLong() - reservedAt.peekLong();
    }

    public int available()
    {
        return (int) (capacity - (head - oldest()));
    }

    @Override
    public void close()
    {
        IoUtil.unmap(mapped);
        IoUtil.delete(file, true);
    }

    private long oldest()
    {
        return sequences.isEmpty() ? head : sequences.peekLong();
    }
}
