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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

import org.junit.Test;

import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.internal.layouts.metrics.GaugesLayout;

public class DefaultBufferPoolTest
{
    @Test(expected = IllegalArgumentException.class)
    public void shouldRejectSlotCapacityNotPowerOfTwo()
    {
        new DefaultBufferPool(1024, 100);
    }

    @Test(expected = IllegalArgumentException.class)
    public void shouldRejectTotalCapacityNotPowerOfTwo()
    {
        new DefaultBufferPool(10000, 1024);
    }

    @Test(expected = IllegalArgumentException.class)
    public void shouldRejectSlotCapacityGreaterThanTotalCapacity()
    {
        new DefaultBufferPool(256, 512);
    }

    @Test
    public void acquireShouldAllocateSlot() throws Exception
    {
        DefaultBufferPool slab = new DefaultBufferPool(16, 4);
        int slot = slab.acquire(123);
        assertTrue(slot >= 0 && slot < 4);
    }

    @Test
    public void acquireShouldAllocateDifferentSlotsForDifferentStreams() throws Exception
    {
        DefaultBufferPool slab = new DefaultBufferPool(512 * 1024, 1024);
        int slot1 = slab.acquire(111);
        assertTrue(slot1 >= 0);
        int slot2 = slab.acquire(112);
        assertTrue(slot2 >= 0);

        assertNotEquals(slot1, slot2);
    }

    @Test
    public void acquireShouldAllocateDifferentSlotsForDifferentStreamsWithSameHashcode() throws Exception
    {
        DefaultBufferPool slab = new DefaultBufferPool(512 * 1024, 1024);

        int slot1 = slab.acquire(1);
        assertTrue(slot1 >= 0);

        int slot2 = slab.acquire(16);
        assertTrue(slot2 >= 0);

        assertNotEquals(slot1, slot2);
    }

    @Test
    public void acquireShouldReportOutOfMemory() throws Exception
    {
        DefaultBufferPool slab = new DefaultBufferPool(256, 16);
        int slot = 0;
        int i;
        for (i = 0; i < 16; i++)
        {
            int streamId = 111 + i;
            slot = slab.acquire(streamId);
            assertTrue(slot >= 0);
        }
        slot = slab.acquire(111 + i);
        assertEquals(DefaultBufferPool.NO_SLOT, slot);
    }

    @Test
    public void bufferShouldReturnCorrectlySizedBuffer() throws Exception
    {
        DefaultBufferPool slab = new DefaultBufferPool(256, 16);
        int slot = slab.acquire(124123490L);
        MutableDirectBufferEx buffer = slab.buffer(slot);
        buffer.putInt(0, 123);
        assertEquals(123, buffer.getInt(0));
        assertEquals(16, buffer.capacity());
    }

    @Test
    public void freeShouldMakeSlotAvailableForReuse() throws Exception
    {
        DefaultBufferPool slab = new DefaultBufferPool(16 * 1024, 1024);
        int slot = 0;
        int i;
        for (i = 0; i < 16; i++)
        {
            int streamId = 111 + i;
            slot = slab.acquire(streamId);
            assertTrue(slot >= 0);
        }
        int slotBad = slab.acquire(111 + i);
        assertEquals(DefaultBufferPool.NO_SLOT, slotBad);
        slab.release(slot);
        slot = slab.acquire(111 + i);
        assertNotEquals(DefaultBufferPool.NO_SLOT, slot);
    }


    private static final int SLOT_CAPACITY = 16;
    private static final int SLOT_COUNT = 16;
    private static final int POOL_CAPACITY = SLOT_CAPACITY * SLOT_COUNT;

    private final List<Long> refusals = new ArrayList<>();
    private final List<Long> overflows = new ArrayList<>();
    private final List<Long> overflowUsage = new ArrayList<>();

    private DefaultBufferPool newPool(
        int maxSpanCapacity)
    {
        return new DefaultBufferPool(POOL_CAPACITY, SLOT_CAPACITY, maxSpanCapacity,
            refusals::add);
    }

    private DefaultBufferPool newOverflowPool(
        int maxSpanCapacity,
        int maxOverflowSpanCapacity,
        int overflowCapacity)
    {
        return new DefaultBufferPool(POOL_CAPACITY, SLOT_CAPACITY, maxSpanCapacity, maxOverflowSpanCapacity, overflowCapacity,
            refusals::add, overflows::add, overflowUsage::add);
    }

    private long overflowUsageHeld()
    {
        return overflowUsage.stream().mapToLong(Long::longValue).sum();
    }

    private int[] acquireAllSingles(
        BufferPool pool)
    {
        final int[] slots = new int[SLOT_COUNT];
        for (int i = 0; i < SLOT_COUNT; i++)
        {
            final int slot = pool.acquire(1000 + i);
            assertTrue(slot >= 0);
            slots[slot] = slot;
            pool.buffer(slot).putInt(0, 0x1000 + slot);
        }
        return slots;
    }

    @Test
    public void acquireShouldCoverContiguousSpanOfSlots()
    {
        DefaultBufferPool pool = newPool(POOL_CAPACITY);

        int slot = pool.reacquire(123L, BufferPool.NO_SLOT, 40);

        assertTrue(slot >= 0);
        assertEquals(48, pool.capacity(slot));
        assertEquals(48, pool.buffer(slot).capacity());
        assertEquals(48, pool.byteBuffer(slot).remaining());
        assertEquals(3, pool.acquiredSlots());
    }

    @Test
    public void acquireWithinOneSlotShouldBehaveAsSingleSlot()
    {
        DefaultBufferPool pool = newPool(POOL_CAPACITY);

        int slot = pool.reacquire(123L, BufferPool.NO_SLOT, SLOT_CAPACITY);

        assertEquals(SLOT_CAPACITY, pool.capacity(slot));
        assertEquals(1, pool.acquiredSlots());
        assertEquals(SLOT_CAPACITY, pool.capacity(pool.acquire(124L)));
    }

    @Test
    public void acquireShouldNotOverlapRuns()
    {
        DefaultBufferPool pool = newPool(POOL_CAPACITY);

        int slot1 = pool.reacquire(1L, BufferPool.NO_SLOT, 40);
        int slot2 = pool.reacquire(1L, BufferPool.NO_SLOT, 40);
        assertTrue(slot1 >= 0 && slot2 >= 0);
        pool.buffer(slot1).setMemory(0, 48, (byte) 0x11);
        pool.buffer(slot2).setMemory(0, 48, (byte) 0x22);

        assertEquals(0x11, pool.buffer(slot1).getByte(47));
        assertEquals(0x22, pool.buffer(slot2).getByte(0));
        assertTrue(Math.abs(slot1 - slot2) >= 3);
    }

    @Test
    public void releaseShouldFreeWholeRun()
    {
        DefaultBufferPool pool = newPool(POOL_CAPACITY);
        int slot = pool.reacquire(1L, BufferPool.NO_SLOT, 48);

        pool.release(slot);

        assertEquals(0, pool.acquiredSlots());
        assertTrue(pool.reacquire(2L, BufferPool.NO_SLOT, POOL_CAPACITY) >= 0);
    }

    @Test
    public void acquireShouldRejectAboveMaximumSpanCapacity()
    {
        DefaultBufferPool pool = newPool(64);

        assertEquals(BufferPool.NO_SLOT, pool.reacquire(7L, BufferPool.NO_SLOT, 65));

        assertTrue(pool.reacquire(7L, BufferPool.NO_SLOT, 64) >= 0);
        assertEquals(1, refusals.size());
    }

    @Test
    public void acquireShouldClampMaximumSpanCapacityToSlotAndPoolCapacity()
    {
        assertTrue(newPool(1).reacquire(1L, BufferPool.NO_SLOT, SLOT_CAPACITY) >= 0);
        assertEquals(BufferPool.NO_SLOT, newPool(1).reacquire(1L, BufferPool.NO_SLOT, SLOT_CAPACITY + 1));
        assertEquals(0, newPool(Integer.MAX_VALUE).reacquire(1L, BufferPool.NO_SLOT, POOL_CAPACITY));
    }

    @Test
    public void acquireShouldReportExhaustion()
    {
        DefaultBufferPool pool = newPool(POOL_CAPACITY);
        acquireAllSingles(pool);

        assertEquals(BufferPool.NO_SLOT, pool.reacquire(99L, BufferPool.NO_SLOT, 32));

        assertEquals(1, refusals.size());
    }

    @Test
    public void acquireShouldFailWhenFragmentedThenSucceedWhenContiguous()
    {
        DefaultBufferPool pool = newPool(POOL_CAPACITY);
        int[] slots = acquireAllSingles(pool);
        for (int i = 0; i < SLOT_COUNT; i += 2)
        {
            pool.release(slots[i]);
        }

        assertEquals(BufferPool.NO_SLOT, pool.reacquire(5L, BufferPool.NO_SLOT, 32));
        assertEquals(1, refusals.size());

        pool.release(slots[1]);
        int slot = pool.reacquire(5L, BufferPool.NO_SLOT, 32);

        assertTrue(slot == 0 || slot == 1);
        assertEquals(32, pool.capacity(slot));
    }

    @Test
    public void reacquireShouldReturnSameHandleWithinCapacity()
    {
        DefaultBufferPool pool = newPool(POOL_CAPACITY);
        int slot = pool.reacquire(1L, BufferPool.NO_SLOT, 32);

        assertEquals(slot, pool.reacquire(1L, slot, 20));
        assertEquals(32, pool.capacity(slot));
        assertEquals(2, pool.acquiredSlots());
    }

    @Test
    public void reacquireShouldExtendInPlaceAndPreserveContents()
    {
        DefaultBufferPool pool = newPool(POOL_CAPACITY);
        int[] slots = acquireAllSingles(pool);
        pool.release(slots[5]);
        pool.release(slots[6]);

        int slot = pool.reacquire(1L, 4, 48);

        assertEquals(4, slot);
        assertEquals(48, pool.capacity(slot));
        assertEquals(48, pool.buffer(slot).capacity());
        assertEquals(0x1004, pool.buffer(slot).getInt(0));
        assertEquals(SLOT_COUNT, pool.acquiredSlots());
        assertTrue(refusals.isEmpty());
    }

    @Test
    public void reacquireShouldRelocateAndPreserveContents()
    {
        DefaultBufferPool pool = newPool(POOL_CAPACITY);
        int[] slots = acquireAllSingles(pool);
        for (int i = 8; i <= 11; i++)
        {
            pool.release(slots[i]);
        }

        int slot = pool.reacquire(1L, 4, 48);

        assertTrue(slot == 8 || slot == 9);
        assertEquals(48, pool.capacity(slot));
        assertEquals(0x1004, pool.buffer(slot).getInt(0));
        assertEquals(SLOT_COUNT - 4 + 3 - 1, pool.acquiredSlots());
    }

    @Test
    public void reacquireShouldFailAndLeaveOriginalSlotIntact()
    {
        DefaultBufferPool pool = newPool(POOL_CAPACITY);
        acquireAllSingles(pool);

        assertEquals(BufferPool.NO_SLOT, pool.reacquire(1L, 4, 48));

        assertEquals(SLOT_CAPACITY, pool.capacity(4));
        assertEquals(0x1004, pool.buffer(4).getInt(0));
        assertEquals(SLOT_COUNT, pool.acquiredSlots());
        assertEquals(1, refusals.size());
        pool.release(4);
        assertEquals(SLOT_COUNT - 1, pool.acquiredSlots());
    }

    @Test
    public void reacquireShouldRejectAboveMaximumSpanCapacity()
    {
        DefaultBufferPool pool = newPool(64);
        int slot = pool.reacquire(1L, BufferPool.NO_SLOT, 32);
        pool.buffer(slot).putInt(0, 0x2222);

        assertEquals(BufferPool.NO_SLOT, pool.reacquire(1L, slot, 65));

        assertEquals(32, pool.capacity(slot));
        assertEquals(0x2222, pool.buffer(slot).getInt(0));
        assertEquals(1, refusals.size());
    }

    @Test
    public void bufferWithOffsetShouldNotOverrunSlot()
    {
        DefaultBufferPool pool = newPool(POOL_CAPACITY);
        int single = pool.acquire(1L);
        int span = pool.reacquire(2L, BufferPool.NO_SLOT, 48);

        assertEquals(SLOT_CAPACITY - 4, pool.buffer(single, 4).capacity());
        assertEquals(48 - 16, pool.buffer(span, 16).capacity());
    }

    @Test
    public void bufferShouldBeBackedByPoolMemoryAtSlotOffset()
    {
        DefaultBufferPool pool = newPool(POOL_CAPACITY);
        int slot = pool.reacquire(1L, BufferPool.NO_SLOT, 40);

        pool.buffer(slot).putByte(47, (byte) 0x5a);
        ByteBuffer byteBuffer = pool.byteBuffer(slot);

        assertEquals(0x5a, pool.poolBuffer().getByte(slot * SLOT_CAPACITY + 47));
        assertEquals(slot * SLOT_CAPACITY, byteBuffer.position());
        assertEquals(slot * SLOT_CAPACITY + 48, byteBuffer.limit());
    }

    @Test
    public void duplicateShouldShareAllocatorState()
    {
        DefaultBufferPool pool = newPool(POOL_CAPACITY);
        BufferPool duplicate = pool.duplicate();

        int slot = pool.reacquire(1L, BufferPool.NO_SLOT, 32);

        assertEquals(2, duplicate.acquiredSlots());
        assertEquals(32, duplicate.capacity(slot));
        duplicate.release(slot);
        assertEquals(0, pool.acquiredSlots());
    }

    @Test
    public void acquiredSlotsShouldCountEverySlotOfEachRun()
    {
        DefaultBufferPool pool = newPool(POOL_CAPACITY);

        int run2 = pool.reacquire(1L, BufferPool.NO_SLOT, 32);
        int run3 = pool.reacquire(2L, BufferPool.NO_SLOT, 48);
        assertEquals(5, pool.acquiredSlots());

        pool.release(run2);
        assertEquals(3, pool.acquiredSlots());
        pool.release(run3);
        assertEquals(0, pool.acquiredSlots());
    }

    @Test
    public void reacquireShouldOverflowAboveMaximumSpanCapacity()
    {
        DefaultBufferPool pool = newOverflowPool(64, 512, 1024);

        int slot = pool.reacquire(1L, BufferPool.NO_SLOT, 100);
        pool.buffer(slot).putByte(111, (byte) 0x5a);

        assertTrue(slot >= 0);
        assertEquals(112, pool.capacity(slot));
        assertEquals(112, pool.buffer(slot).capacity());
        assertEquals(112, pool.byteBuffer(slot).remaining());
        assertEquals(0x5a, pool.byteBuffer(slot).get(111));
        assertEquals(7, pool.acquiredSlots());
        assertEquals(List.of(1L), overflows);
        assertEquals(112L, overflowUsageHeld());
        assertTrue(refusals.isEmpty());
    }

    @Test
    public void overflowUsageShouldReadBytesHeldThroughGaugeWriter() throws Exception
    {
        final Path path = Paths.get("target/zilla-itests/gauges-overflow-usage");
        final GaugesLayout layout = new GaugesLayout.Builder()
                .path(path)
                .capacity(8192)
                .readonly(false)
                .label("gauges")
                .build();

        try
        {
            final LongConsumer writer = layout.supplyWriter(0L, 1, 0);
            final LongSupplier reader = layout.supplyReader(0L, 1, 0);
            final DefaultBufferPool pool = new DefaultBufferPool(POOL_CAPACITY, SLOT_CAPACITY, 64, 512, 1024,
                refusals::add, overflows::add, writer);

            int slot = pool.reacquire(1L, BufferPool.NO_SLOT, 100);
            assertEquals(112L, reader.getAsLong());

            slot = pool.reacquire(1L, slot, 200);
            assertEquals(208L, reader.getAsLong());

            int other = pool.reacquire(2L, BufferPool.NO_SLOT, 100);
            assertEquals(320L, reader.getAsLong());

            pool.release(slot);
            assertEquals(112L, reader.getAsLong());

            pool.release(other);
            assertEquals(0L, reader.getAsLong());
        }
        finally
        {
            layout.close();
            Files.deleteIfExists(path);
        }
    }

    @Test
    public void releaseShouldFreeOverflow()
    {
        DefaultBufferPool pool = newOverflowPool(64, 512, 1024);
        int slot = pool.reacquire(1L, BufferPool.NO_SLOT, 100);

        pool.release(slot);

        assertEquals(0, pool.acquiredSlots());
        assertEquals(0L, overflowUsageHeld());
    }

    @Test
    public void reacquireShouldMovePoolSpanToOverflowPreservingContents()
    {
        DefaultBufferPool pool = newOverflowPool(64, 512, 1024);
        int slot = pool.reacquire(1L, BufferPool.NO_SLOT, 32);
        pool.buffer(slot).putInt(0, 0x1111);
        pool.buffer(slot).putInt(28, 0x2222);

        int moved = pool.reacquire(1L, slot, 100);

        assertEquals(112, pool.capacity(moved));
        assertEquals(0x1111, pool.buffer(moved).getInt(0));
        assertEquals(0x2222, pool.buffer(moved).getInt(28));
        assertEquals(7, pool.acquiredSlots());
        assertEquals(List.of(1L), overflows);
    }

    @Test
    public void reacquireShouldGrowOverflowPreservingContents()
    {
        DefaultBufferPool pool = newOverflowPool(64, 512, 1024);
        int slot = pool.reacquire(1L, BufferPool.NO_SLOT, 100);
        pool.buffer(slot).putInt(108, 0x3333);

        int grown = pool.reacquire(1L, slot, 200);

        assertEquals(208, pool.capacity(grown));
        assertEquals(0x3333, pool.buffer(grown).getInt(108));
        assertEquals(13, pool.acquiredSlots());
        assertEquals(208L, overflowUsageHeld());
        assertEquals(2, overflows.size());
    }

    @Test
    public void reacquireShouldKeepOverflowWithinCapacity()
    {
        DefaultBufferPool pool = newOverflowPool(64, 512, 1024);
        int slot = pool.reacquire(1L, BufferPool.NO_SLOT, 100);

        assertEquals(slot, pool.reacquire(1L, slot, 50));
        assertEquals(112, pool.capacity(slot));
        assertEquals(1, overflows.size());
    }

    @Test
    public void reacquireShouldRefuseAboveOverflowSpanCapacity()
    {
        DefaultBufferPool pool = newOverflowPool(64, 512, 1024);

        assertEquals(BufferPool.NO_SLOT, pool.reacquire(1L, BufferPool.NO_SLOT, 600));

        assertEquals(1, refusals.size());
        assertTrue(overflows.isEmpty());
    }

    @Test
    public void reacquireShouldRefuseBeyondOverflowCapacity()
    {
        DefaultBufferPool pool = newOverflowPool(64, 512, 200);
        assertTrue(pool.reacquire(1L, BufferPool.NO_SLOT, 100) >= 0);

        assertEquals(BufferPool.NO_SLOT, pool.reacquire(2L, BufferPool.NO_SLOT, 100));

        assertEquals(1, refusals.size());
        assertEquals(1, overflows.size());
    }

    @Test
    public void reacquireShouldLeaveOverflowIntactWhenGrowthIsRefused()
    {
        DefaultBufferPool pool = newOverflowPool(64, 512, 200);
        int slot = pool.reacquire(1L, BufferPool.NO_SLOT, 100);
        pool.buffer(slot).putInt(0, 0x4444);

        assertEquals(BufferPool.NO_SLOT, pool.reacquire(1L, slot, 150));

        assertEquals(112, pool.capacity(slot));
        assertEquals(0x4444, pool.buffer(slot).getInt(0));
        assertEquals(1, refusals.size());
        assertEquals(112L, overflowUsageHeld());
    }

    @Test
    public void reacquireShouldClampOverflowSpanCapacityToOverflowCapacity()
    {
        DefaultBufferPool pool = newOverflowPool(64, 4096, 200);

        assertEquals(BufferPool.NO_SLOT, pool.reacquire(1L, BufferPool.NO_SLOT, 208));
        assertTrue(pool.reacquire(1L, BufferPool.NO_SLOT, 192) >= 0);
    }

    @Test
    public void reacquireShouldNotOverflowWhenPoolIsExhausted()
    {
        DefaultBufferPool pool = newOverflowPool(64, 512, 1024);
        acquireAllSingles(pool);

        assertEquals(BufferPool.NO_SLOT, pool.reacquire(99L, BufferPool.NO_SLOT, 32));

        assertEquals(1, refusals.size());
        assertTrue(overflows.isEmpty());
    }

    @Test
    public void bufferWithOffsetShouldNotOverrunOverflow()
    {
        DefaultBufferPool pool = newOverflowPool(64, 512, 1024);
        int slot = pool.reacquire(1L, BufferPool.NO_SLOT, 100);

        assertEquals(112 - 16, pool.buffer(slot, 16).capacity());
    }

    @Test
    public void duplicateShouldShareOverflowState()
    {
        DefaultBufferPool pool = newOverflowPool(64, 512, 1024);
        BufferPool duplicate = pool.duplicate();

        int slot = pool.reacquire(1L, BufferPool.NO_SLOT, 100);

        assertEquals(112, duplicate.capacity(slot));
        assertEquals(7, duplicate.acquiredSlots());
        duplicate.release(slot);
        assertEquals(0, pool.acquiredSlots());
    }
}
