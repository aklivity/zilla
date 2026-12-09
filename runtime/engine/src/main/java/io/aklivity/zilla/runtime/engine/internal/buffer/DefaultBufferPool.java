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
import java.util.function.LongConsumer;

import org.agrona.BufferUtil;
import org.agrona.collections.Hashing;
import org.agrona.collections.Int2ObjectHashMap;
import org.agrona.collections.IntArrayList;
import org.agrona.collections.MutableInteger;

import io.aklivity.zilla.runtime.common.agrona.buffer.AtomicBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;

/**
 * A chunk of shared memory for temporary storage of data. This is logically segmented into a set of
 * slots of equal size. Methods are provided for acquiring a contiguous span of one or more slots, getting
 * a poolBuffer that can be used to store data in it, growing the span, and releasing it once it is no longer needed.
 * <p>
 * The pool trailer records, for the first slot of each span, the owner stream identifier and the span length.
 * <p>
 * When an overflow capacity is configured, a request above the maximum span capacity is served by a separate
 * direct buffer of whole slots instead of a span, within a total and a per-span limit. Its handle is an index
 * above the slots of the pool, and its size changes only when it is reacquired.
 * <b>Each instance of this class is assumed to be used by one and only one thread.</b>
 */
public class DefaultBufferPool implements BufferPool
{
    public static final int DEFAULT_MAX_SPAN_CAPACITY = 1024 * 1024;

    public static final int TRAILER_ENTRY_LENGTH = Long.BYTES + Integer.BYTES;

    private final MutableDirectBufferEx slotBuffer = new UnsafeBufferEx(new byte[0]);

    private final int slotCapacity;
    private final int slotCount;
    private final int maxSpanCapacity;
    private final AtomicBufferEx poolBuffer;
    private final ByteBuffer slotByteBuffer;
    private final LongConsumer refusals;
    private final LongConsumer overflows;
    private final LongConsumer overflowUsage;
    private final int maxOverflowSpanCapacity;
    private final int overflowCapacity;
    private final OverflowSpans overflowSpans;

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
        this(poolCapacity, slotCapacity, DEFAULT_MAX_SPAN_CAPACITY, value -> {});
    }

    public DefaultBufferPool(
        int poolCapacity,
        int slotCapacity,
        int maxSpanCapacity,
        LongConsumer refusals)
    {
        this(poolCapacity, slotCapacity, maxSpanCapacity, 0, 0, refusals, value -> {}, value -> {});
    }

    public DefaultBufferPool(
        int poolCapacity,
        int slotCapacity,
        int maxSpanCapacity,
        int maxOverflowSpanCapacity,
        int overflowCapacity,
        LongConsumer refusals,
        LongConsumer overflows,
        LongConsumer overflowUsage)
    {
        this(slotCapacity, slotCountOf(poolCapacity, slotCapacity), maxSpanCapacity, maxOverflowSpanCapacity, overflowCapacity,
                ByteBuffer.allocateDirect(totalCapacity(slotCapacity, slotCountOf(poolCapacity, slotCapacity))),
                refusals, overflows, overflowUsage);
    }

    public DefaultBufferPool(
        int slotCapacity,
        int slotCount,
        ByteBuffer poolByteBuffer)
    {
        this(slotCapacity, slotCount, DEFAULT_MAX_SPAN_CAPACITY, 0, 0, poolByteBuffer, value -> {}, value -> {}, value -> {});
    }

    public DefaultBufferPool(
        int slotCapacity,
        int slotCount,
        int maxSpanCapacity,
        int maxOverflowSpanCapacity,
        int overflowCapacity,
        ByteBuffer poolByteBuffer,
        LongConsumer refusals,
        LongConsumer overflows,
        LongConsumer overflowUsage)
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
        this.maxSpanCapacity = Math.max(slotCapacity, Math.min(maxSpanCapacity, capacity));
        this.refusals = refusals;
        this.overflows = overflows;
        this.overflowUsage = overflowUsage;
        this.overflowCapacity = Math.max(0, overflowCapacity);
        this.maxOverflowSpanCapacity = Math.max(0, Math.min(maxOverflowSpanCapacity, this.overflowCapacity));
        this.overflowSpans = new OverflowSpans();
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
        return used.cardinality() + overflowSpans.slots;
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
        return acquireSpan(streamId, 1);
    }

    @Override
    public int reacquire(
        long streamId,
        int slot,
        int minCapacity)
    {
        return slot == NO_SLOT
            ? acquireSpanOf(streamId, minCapacity)
            : growSpan(slot, minCapacity);
    }

    @Override
    public int capacity(
        int slot)
    {
        return overflowed(slot)
            ? overflowSpans.spans.get(slot - slotCount).byteBuffer().capacity()
            : poolSpanCapacity(slot);
    }

    @Override
    public MutableDirectBufferEx buffer(
        int slot)
    {
        if (overflowed(slot))
        {
            final OverflowSpan span = overflowSpans.spans.get(slot - slotCount);
            slotBuffer.wrap(span.buffer(), 0, span.byteBuffer().capacity());
        }
        else
        {
            slotBuffer.wrap(poolBuffer, slot << bitsPerSlot, poolSpanCapacity(slot));
        }
        return slotBuffer;
    }

    @Override
    public ByteBuffer byteBuffer(
        int slot)
    {
        ByteBuffer byteBuffer;

        if (overflowed(slot))
        {
            byteBuffer = overflowSpans.spans.get(slot - slotCount).byteBuffer();
            byteBuffer.clear();
        }
        else
        {
            final int slotOffset = slot << bitsPerSlot;
            slotByteBuffer.clear();
            slotByteBuffer.position(slotOffset);
            slotByteBuffer.limit(slotOffset + poolSpanCapacity(slot));
            byteBuffer = slotByteBuffer;
        }

        return byteBuffer;
    }

    @Override
    public MutableDirectBufferEx buffer(
        int slot,
        int offset)
    {
        if (overflowed(slot))
        {
            final OverflowSpan span = overflowSpans.spans.get(slot - slotCount);
            slotBuffer.wrap(span.buffer(), offset, span.byteBuffer().capacity() - offset);
        }
        else
        {
            slotBuffer.wrap(poolBuffer, (slot << bitsPerSlot) + offset, poolSpanCapacity(slot) - offset);
        }
        return slotBuffer;
    }

    /**
     * Releases a slot, and any span behind it, so it may be used by other streams
     * @param slot - Id of a previously acquired slot
     */
    @Override
    public void release(
        int slot)
    {
        if (overflowed(slot))
        {
            releaseOverflow(slot);
        }
        else
        {
            assert used.get(slot);
            final int spanLength = spanLengthAt(slot);
            used.clear(slot, slot + spanLength);
            availableSlots.value += spanLength;
            poolBuffer.putLongOrdered(usedIndex + (slot << 3), 0L);
            poolBuffer.putIntOrdered(lengthIndex + (slot << 2), 0);
        }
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
        this.refusals = that.refusals;
        this.overflows = that.overflows;
        this.overflowUsage = that.overflowUsage;
        this.overflowCapacity = that.overflowCapacity;
        this.maxOverflowSpanCapacity = that.maxOverflowSpanCapacity;
        this.overflowSpans = that.overflowSpans;
        this.hashMask = that.hashMask;
        this.lengthIndex = that.lengthIndex;
        this.maxSpanCapacity = that.maxSpanCapacity;
        this.poolBuffer = that.poolBuffer;
        this.slotCapacity = that.slotCapacity;
        this.slotCount = that.slotCount;
        this.used = that.used;
        this.usedIndex = that.usedIndex;
        this.slotByteBuffer = that.slotByteBuffer.duplicate();
    }

    private int acquireSpanOf(
        long streamId,
        int minCapacity)
    {
        final int slot = minCapacity <= maxSpanCapacity
            ? acquireSpan(streamId, spanLengthOf(minCapacity))
            : acquireOverflow(minCapacity);

        if (slot == NO_SLOT)
        {
            refusals.accept(1L);
        }

        return slot;
    }

    private int growSpan(
        int slot,
        int minCapacity)
    {
        int reacquired = slot;

        if (minCapacity > capacity(slot))
        {
            if (overflowed(slot))
            {
                reacquired = growOverflow(slot, minCapacity);
            }
            else if (minCapacity <= maxSpanCapacity)
            {
                reacquired = growPoolSpan(slot, minCapacity);
            }
            else
            {
                reacquired = relocateToOverflow(slot, minCapacity);
            }

            if (reacquired == NO_SLOT)
            {
                refusals.accept(1L);
            }
        }

        return reacquired;
    }

    private int growPoolSpan(
        int slot,
        int minCapacity)
    {
        assert used.get(slot);

        final int spanLength = spanLengthAt(slot);
        final long streamId = poolBuffer.getLong(usedIndex + (slot << 3));
        final int newSpanLength = spanLengthOf(minCapacity);

        int reacquired = extendSpan(slot, spanLength, newSpanLength);

        if (reacquired == NO_SLOT)
        {
            reacquired = relocateSpan(slot, spanLength, newSpanLength, streamId);
        }

        return reacquired;
    }

    private int relocateToOverflow(
        int slot,
        int minCapacity)
    {
        final int relocated = acquireOverflow(minCapacity);

        if (relocated != NO_SLOT)
        {
            final OverflowSpan span = overflowSpans.spans.get(relocated - slotCount);
            span.buffer().putBytes(0, poolBuffer, slot << bitsPerSlot, poolSpanCapacity(slot));
            release(slot);
        }

        return relocated;
    }

    private int growOverflow(
        int slot,
        int minCapacity)
    {
        final int grown = acquireOverflow(minCapacity);

        if (grown != NO_SLOT)
        {
            final OverflowSpan span = overflowSpans.spans.get(slot - slotCount);
            overflowSpans.spans.get(grown - slotCount).buffer().putBytes(0, span.buffer(), 0, span.byteBuffer().capacity());
            releaseOverflow(slot);
        }

        return grown;
    }

    private int acquireOverflow(
        int minCapacity)
    {
        final long capacity = (long) spanLengthOf(minCapacity) << bitsPerSlot;

        int slot = NO_SLOT;

        if (capacity <= maxOverflowSpanCapacity && overflowSpans.usage + capacity <= overflowCapacity)
        {
            final ByteBuffer byteBuffer = allocateDirect((int) capacity);

            if (byteBuffer != null)
            {
                final int index = overflowSpans.free.isEmpty() ? overflowSpans.next++ : overflowSpans.free.popInt();
                overflowSpans.spans.put(index, new OverflowSpan(byteBuffer, new UnsafeBufferEx(byteBuffer).asNative()));
                overflowSpans.usage += capacity;
                overflowSpans.slots += (int) (capacity >> bitsPerSlot);
                slot = slotCount + index;
                overflows.accept(1L);
                overflowUsage.accept(overflowSpans.usage);
            }
        }

        return slot;
    }

    private void releaseOverflow(
        int slot)
    {
        final int index = slot - slotCount;
        final OverflowSpan span = overflowSpans.spans.remove(index);
        final int capacity = span.byteBuffer().capacity();

        overflowSpans.free.addInt(index);
        overflowSpans.usage -= capacity;
        overflowSpans.slots -= capacity >> bitsPerSlot;
        BufferUtil.free(span.byteBuffer());
        overflowUsage.accept(overflowSpans.usage);
    }

    private boolean overflowed(
        int slot)
    {
        return slot >= slotCount;
    }

    private int poolSpanCapacity(
        int slot)
    {
        assert used.get(slot);
        return spanLengthAt(slot) << bitsPerSlot;
    }

    private int spanLengthOf(
        int capacity)
    {
        return Math.max(1, (int) (((long) capacity + slotCapacity - 1) >> bitsPerSlot));
    }

    private int spanLengthAt(
        int slot)
    {
        return poolBuffer.getInt(lengthIndex + (slot << 2));
    }

    private int acquireSpan(
        long streamId,
        int spanLength)
    {
        int slot = NO_SLOT;

        if (availableSlots.value >= spanLength)
        {
            final int start = Hashing.hash(streamId, hashMask);

            slot = findSpan(start, slotCount, spanLength);

            if (slot == NO_SLOT)
            {
                slot = findSpan(0, start, spanLength);
            }

            if (slot != NO_SLOT)
            {
                used.set(slot, slot + spanLength);
                availableSlots.value -= spanLength;
                poolBuffer.putIntOrdered(lengthIndex + (slot << 2), spanLength);
                poolBuffer.putLongOrdered(usedIndex + (slot << 3), streamId);
            }
        }

        return slot;
    }

    private int findSpan(
        int from,
        int to,
        int spanLength)
    {
        int found = NO_SLOT;
        int candidate = used.nextClearBit(from);

        while (found == NO_SLOT && candidate < to && candidate + spanLength <= slotCount)
        {
            final int blocker = used.nextSetBit(candidate + 1);

            if (blocker == -1 || blocker - candidate >= spanLength)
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

    private int extendSpan(
        int slot,
        int spanLength,
        int newSpanLength)
    {
        int extended = NO_SLOT;

        final int end = slot + newSpanLength;

        if (end <= slotCount)
        {
            final int blocker = used.nextSetBit(slot + spanLength);

            if (blocker == -1 || blocker >= end)
            {
                used.set(slot + spanLength, end);
                availableSlots.value -= newSpanLength - spanLength;
                poolBuffer.putIntOrdered(lengthIndex + (slot << 2), newSpanLength);
                extended = slot;
            }
        }

        return extended;
    }

    private int relocateSpan(
        int slot,
        int spanLength,
        int newSpanLength,
        long streamId)
    {
        final int relocated = acquireSpan(streamId, newSpanLength);

        if (relocated != NO_SLOT)
        {
            poolBuffer.putBytes(relocated << bitsPerSlot, poolBuffer, slot << bitsPerSlot, spanLength << bitsPerSlot);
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

    private static ByteBuffer allocateDirect(
        int capacity)
    {
        ByteBuffer byteBuffer;

        try
        {
            byteBuffer = ByteBuffer.allocateDirect(capacity);
        }
        catch (OutOfMemoryError ex)
        {
            // direct memory is limited by the JVM, so exhausting it refuses the request instead of failing the worker
            byteBuffer = null;
        }

        return byteBuffer;
    }

    private static boolean isZeroOrPowerOfTwo(int value)
    {
        return value == 0 || isPowerOfTwo(value);
    }

    private record OverflowSpan(
        ByteBuffer byteBuffer,
        AtomicBufferEx buffer)
    {
    }

    private static final class OverflowSpans
    {
        private final Int2ObjectHashMap<OverflowSpan> spans = new Int2ObjectHashMap<>();
        private final IntArrayList free = new IntArrayList();

        private int next;
        private long usage;
        private int slots;
    }
}
