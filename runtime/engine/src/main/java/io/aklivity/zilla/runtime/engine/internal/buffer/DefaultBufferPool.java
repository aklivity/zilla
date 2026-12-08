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
package io.aklivity.zilla.runtime.engine.internal.buffer;

import static java.lang.Integer.numberOfTrailingZeros;
import static org.agrona.BitUtil.isPowerOfTwo;

import java.nio.ByteBuffer;
import java.util.BitSet;

import org.agrona.collections.Hashing;
import org.agrona.collections.MutableInteger;

import io.aklivity.zilla.runtime.common.agrona.buffer.AtomicBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;

/**
 * A chunk of shared memory for temporary storage of data. This is logically segmented into a set of
 * slots of equal size. Methods are provided for acquiring a contiguous run of one or more slots, getting
 * a poolBuffer that can be used to store data in it, growing the run, and releasing it once it is no longer needed.
 * <p>
 * The pool trailer records, for the first slot of each run, the owner stream identifier and the run length.
 * <b>Each instance of this class is assumed to be used by one and only one thread.</b>
 */
public class DefaultBufferPool implements BufferPool
{
    public static final int DEFAULT_MAX_RUN_CAPACITY = 1024 * 1024;

    public static final int TRAILER_ENTRY_LENGTH = Long.BYTES + Integer.BYTES;

    private final MutableDirectBufferEx slotBuffer = new UnsafeBufferEx(new byte[0]);

    private final int slotCapacity;
    private final int slotCount;
    private final int maxRunCapacity;
    private final AtomicBufferEx poolBuffer;
    private final ByteBuffer slotByteBuffer;
    private final BufferPoolExhaustedHandler exhausted;

    private final int bitsPerSlot;
    private final int hashMask;
    private final BitSet used;
    private final MutableInteger availableSlots;
    private final int usedIndex;
    private final int lengthIndex;

    public DefaultBufferPool(
        int poolCapacity,
        int slotCapacity)
    {
        this(poolCapacity, slotCapacity, DEFAULT_MAX_RUN_CAPACITY, BufferPoolExhaustedHandler.NONE);
    }

    public DefaultBufferPool(
        int poolCapacity,
        int slotCapacity,
        int maxRunCapacity,
        BufferPoolExhaustedHandler exhausted)
    {
        this(slotCapacity, slotCountOf(poolCapacity, slotCapacity), maxRunCapacity,
                ByteBuffer.allocateDirect(totalCapacity(slotCapacity, slotCountOf(poolCapacity, slotCapacity))), exhausted);
    }

    public DefaultBufferPool(
        int slotCapacity,
        int slotCount,
        ByteBuffer poolByteBuffer)
    {
        this(slotCapacity, slotCount, DEFAULT_MAX_RUN_CAPACITY, poolByteBuffer, BufferPoolExhaustedHandler.NONE);
    }

    public DefaultBufferPool(
        int slotCapacity,
        int slotCount,
        int maxRunCapacity,
        ByteBuffer poolByteBuffer,
        BufferPoolExhaustedHandler exhausted)
    {
        if (!isZeroOrPowerOfTwo(slotCapacity))
        {
            throw new IllegalArgumentException("slotCapacity is not a power of 2");
        }
        if (!isZeroOrPowerOfTwo(slotCount))
        {
            throw new IllegalArgumentException("slotCount is not a power of 2");
        }
        final int capacity = slotCapacity * slotCount;
        final int totalCapacity = totalCapacity(slotCapacity, slotCount);
        if (poolByteBuffer.capacity() != totalCapacity)
        {
            throw new IllegalArgumentException(String.format("poolBuffer capacity not equal to %x", totalCapacity));
        }
        this.slotCapacity = slotCapacity;
        this.slotCount = slotCount;
        this.maxRunCapacity = Math.max(slotCapacity, Math.min(maxRunCapacity, capacity));
        this.exhausted = exhausted;
        this.bitsPerSlot = numberOfTrailingZeros(slotCapacity);
        this.hashMask = slotCount - 1;
        this.poolBuffer = new UnsafeBufferEx(poolByteBuffer).asNative();
        this.slotByteBuffer = poolByteBuffer.duplicate();

        this.used = new BitSet(slotCount);
        this.availableSlots = new MutableInteger(slotCount);
        this.usedIndex = capacity;
        this.lengthIndex = capacity + Long.BYTES * slotCount;
    }

    public int acquiredSlots()
    {
        return used.cardinality();
    }

    public int slotCount()
    {
        return slotCount;
    }

    @Override
    public int slotCapacity()
    {
        return slotCapacity;
    }

    @Override
    public int acquire(
        long streamId)
    {
        return acquireRun(streamId, 1);
    }

    @Override
    public int acquire(
        long streamId,
        int minCapacity)
    {
        int slot = NO_SLOT;

        if (minCapacity <= maxRunCapacity)
        {
            slot = acquireRun(streamId, runLengthOf(minCapacity));
        }

        if (slot == NO_SLOT)
        {
            exhausted.onExhausted(streamId, minCapacity, slotCount - availableSlots.value, slotCount);
        }

        return slot;
    }

    @Override
    public int reacquire(
        int slot,
        int minCapacity)
    {
        assert used.get(slot);

        final int runLength = runLengthAt(slot);

        int reacquired = slot;

        if (minCapacity > runLength << bitsPerSlot)
        {
            reacquired = NO_SLOT;

            final long streamId = poolBuffer.getLong(usedIndex + (slot << 3));

            if (minCapacity <= maxRunCapacity)
            {
                final int newRunLength = runLengthOf(minCapacity);

                reacquired = extendRun(slot, runLength, newRunLength);

                if (reacquired == NO_SLOT)
                {
                    reacquired = relocateRun(slot, runLength, newRunLength, streamId);
                }
            }

            if (reacquired == NO_SLOT)
            {
                exhausted.onExhausted(streamId, minCapacity, slotCount - availableSlots.value, slotCount);
            }
        }

        return reacquired;
    }

    @Override
    public int capacity(
        int slot)
    {
        assert used.get(slot);
        return runLengthAt(slot) << bitsPerSlot;
    }

    @Override
    public MutableDirectBufferEx buffer(
        int slot)
    {
        assert used.get(slot);
        slotBuffer.wrap(poolBuffer, slot << bitsPerSlot, runLengthAt(slot) << bitsPerSlot);
        return slotBuffer;
    }

    @Override
    public ByteBuffer byteBuffer(
        int slot)
    {
        assert used.get(slot);
        final int slotOffset = slot << bitsPerSlot;
        slotByteBuffer.clear();
        slotByteBuffer.position(slotOffset);
        slotByteBuffer.limit(slotOffset + (runLengthAt(slot) << bitsPerSlot));
        return slotByteBuffer;
    }

    @Override
    public MutableDirectBufferEx buffer(
        int slot,
        int offset)
    {
        assert used.get(slot);
        slotBuffer.wrap(poolBuffer, (slot << bitsPerSlot) + offset, (runLengthAt(slot) << bitsPerSlot) - offset);
        return slotBuffer;
    }

    /**
     * Releases a slot, and any run behind it, so it may be used by other streams
     * @param slot - Id of a previously acquired slot
     */
    @Override
    public void release(
        int slot)
    {
        assert used.get(slot);
        final int runLength = runLengthAt(slot);
        used.clear(slot, slot + runLength);
        availableSlots.value += runLength;
        poolBuffer.putLongOrdered(usedIndex + (slot << 3), 0L);
        poolBuffer.putIntOrdered(lengthIndex + (slot << 2), 0);
    }

    @Override
    public BufferPool duplicate()
    {
        return new DefaultBufferPool(this);
    }

    public DirectBufferEx poolBuffer()
    {
        return poolBuffer;
    }

    private DefaultBufferPool(
        DefaultBufferPool that)
    {
        this.availableSlots = that.availableSlots;
        this.bitsPerSlot = that.bitsPerSlot;
        this.exhausted = that.exhausted;
        this.hashMask = that.hashMask;
        this.lengthIndex = that.lengthIndex;
        this.maxRunCapacity = that.maxRunCapacity;
        this.poolBuffer = that.poolBuffer;
        this.slotCapacity = that.slotCapacity;
        this.slotCount = that.slotCount;
        this.used = that.used;
        this.usedIndex = that.usedIndex;
        this.slotByteBuffer = that.slotByteBuffer.duplicate();
    }

    private int runLengthOf(
        int capacity)
    {
        return Math.max(1, (int) (((long) capacity + slotCapacity - 1) >> bitsPerSlot));
    }

    private int runLengthAt(
        int slot)
    {
        return poolBuffer.getInt(lengthIndex + (slot << 2));
    }

    private int acquireRun(
        long streamId,
        int runLength)
    {
        int slot = NO_SLOT;

        if (availableSlots.value >= runLength)
        {
            final int start = Hashing.hash(streamId, hashMask);

            slot = findRun(start, slotCount, runLength);

            if (slot == NO_SLOT)
            {
                slot = findRun(0, start, runLength);
            }

            if (slot != NO_SLOT)
            {
                used.set(slot, slot + runLength);
                availableSlots.value -= runLength;
                poolBuffer.putIntOrdered(lengthIndex + (slot << 2), runLength);
                poolBuffer.putLongOrdered(usedIndex + (slot << 3), streamId);
            }
        }

        return slot;
    }

    private int findRun(
        int from,
        int to,
        int runLength)
    {
        int found = NO_SLOT;
        int candidate = used.nextClearBit(from);

        while (found == NO_SLOT && candidate < to && candidate + runLength <= slotCount)
        {
            final int blocker = used.nextSetBit(candidate + 1);

            if (blocker == -1 || blocker - candidate >= runLength)
            {
                found = candidate;
            }
            else
            {
                candidate = used.nextClearBit(blocker);
            }
        }

        return found;
    }

    private int extendRun(
        int slot,
        int runLength,
        int newRunLength)
    {
        int extended = NO_SLOT;

        final int end = slot + newRunLength;

        if (end <= slotCount)
        {
            final int blocker = used.nextSetBit(slot + runLength);

            if (blocker == -1 || blocker >= end)
            {
                used.set(slot + runLength, end);
                availableSlots.value -= newRunLength - runLength;
                poolBuffer.putIntOrdered(lengthIndex + (slot << 2), newRunLength);
                extended = slot;
            }
        }

        return extended;
    }

    private int relocateRun(
        int slot,
        int runLength,
        int newRunLength,
        long streamId)
    {
        final int relocated = acquireRun(streamId, newRunLength);

        if (relocated != NO_SLOT)
        {
            poolBuffer.putBytes(relocated << bitsPerSlot, poolBuffer, slot << bitsPerSlot, runLength << bitsPerSlot);
            release(slot);
        }

        return relocated;
    }

    private static int slotCountOf(
        int poolCapacity,
        int slotCapacity)
    {
        if (slotCapacity > poolCapacity)
        {
            throw new IllegalArgumentException("slotCapacity is greater than poolCapacity");
        }
        return poolCapacity / slotCapacity;
    }

    public static int totalCapacity(
        int slotCapacity,
        int slotCount)
    {
        return (slotCapacity + TRAILER_ENTRY_LENGTH) * slotCount + Integer.BYTES;
    }

    private static boolean isZeroOrPowerOfTwo(int value)
    {
        return value == 0 || isPowerOfTwo(value);
    }
}
