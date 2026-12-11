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

import org.agrona.IoUtil;

import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public final class MqttCacheRing implements MqttCacheRegion, AutoCloseable
{
    private final File file;
    private final MappedByteBuffer mapped;
    private final UnsafeBufferEx buffer;
    private final int capacity;

    private long head;

    public MqttCacheRing(
        Path path,
        int capacity)
    {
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

    @Override
    public long tryReserve(
        int length)
    {
        return reserve(length);
    }

    @Override
    public void retain(
        long sequence)
    {
    }

    @Override
    public void release(
        long sequence)
    {
    }

    public long reserve(
        int length)
    {
        assert length <= capacity;

        final int offset = (int) (head % capacity);
        if (offset + length > capacity)
        {
            head += capacity - offset;
        }

        final long sequence = head;
        head += length;

        return sequence;
    }

    @Override
    public int offsetOf(
        long sequence)
    {
        return (int) (sequence % capacity);
    }

    @Override
    public boolean valid(
        long sequence)
    {
        return head <= sequence + capacity;
    }

    @Override
    public void close()
    {
        IoUtil.unmap(mapped);
        IoUtil.delete(file, true);
    }
}
