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
package io.aklivity.zilla.runtime.common.agrona.buffer;

import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.agrona.DirectBuffer;
import org.agrona.MutableDirectBuffer;
import org.junit.Test;

/**
 * Exercises {@link UnsafeBufferEx.Native}, the wrap-frozen specialization
 * returned from {@link UnsafeBufferEx#asNative()}. {@code Native} requires a
 * native (off-heap) {@link MemorySegment} and a direct {@link ByteBuffer};
 * every {@code wrap(...)} overload is intentionally unsupported so the JIT can
 * trust the final fields. These tests pin both the contract and the
 * round-trips against a peer {@link UnsafeBufferEx} on the same memory.
 */
public class UnsafeBufferExNativeTest
{
    private static final boolean GLOBAL_SEGMENT = Boolean.getBoolean("zilla.buffer.global");

    @Test
    public void shouldAddressSegmentThroughWrapAdjustmentEx()
    {
        final UnsafeBufferEx peer = new UnsafeBufferEx(ByteBuffer.allocateDirect(128), 16, 64);
        peer.putByte(3, (byte) 0x6b);

        final UnsafeBufferEx.Native buffer = peer.asNative();

        assertEquals((byte) 0x6b, buffer.getByte(3));
        assertEquals((byte) 0x6b, buffer.segment().get(JAVA_BYTE, buffer.wrapAdjustmentEx() + 3));
    }

    @Test
    public void shouldCheckBoundsOfBulkReadsAtBothEnds()
    {
        final UnsafeBufferEx.Native buffer = newBounded();
        final byte[] dstArray = new byte[16];
        final ByteBuffer dstDirect = ByteBuffer.allocateDirect(16);
        final ByteBuffer dstHeap = ByteBuffer.allocate(16);
        final UnsafeBufferEx dstBuffer = new UnsafeBufferEx(new byte[16]);
        final MemorySegment dstSegment = Arena.ofAuto().allocate(16);

        buffer.getBytes(0, dstArray, 0, 4);
        buffer.getBytes(60, dstArray, 0, 4);
        buffer.getBytes(60, dstBuffer, 0, 4);
        buffer.getBytes(60, dstDirect, 0, 4);
        buffer.getBytes(60, dstHeap, 0, 4);
        buffer.getBytes(60, dstSegment, 0, 4);
        assertEquals(4, buffer.getStringWithoutLengthUtf8(60, 4).length());
        assertEquals(4, buffer.getStringWithoutLengthAscii(60, 4).length());

        for (int index : new int[] {-1, 61})
        {
            assertThrows(IndexOutOfBoundsException.class, () -> buffer.getBytes(index, dstArray, 0, 4));
            assertThrows(IndexOutOfBoundsException.class, () -> buffer.getBytes(index, dstBuffer, 0, 4));
            assertThrows(IndexOutOfBoundsException.class, () -> buffer.getBytes(index, dstDirect, 0, 4));
            assertThrows(IndexOutOfBoundsException.class, () -> buffer.getBytes(index, dstHeap, 0, 4));
            assertThrows(IndexOutOfBoundsException.class, () -> buffer.getBytes(index, dstSegment, 0, 4));
            assertThrows(IndexOutOfBoundsException.class, () -> buffer.getStringWithoutLengthUtf8(index, 4));
            assertThrows(IndexOutOfBoundsException.class, () -> buffer.getStringWithoutLengthAscii(index, 4));
        }
    }

    @Test
    public void shouldCheckBoundsOfBulkWritesAtBothEnds()
    {
        final UnsafeBufferEx.Native buffer = newBounded();
        final byte[] srcArray = new byte[16];
        final ByteBuffer srcDirect = ByteBuffer.allocateDirect(16);
        final ByteBuffer srcHeap = ByteBuffer.allocate(16);
        final UnsafeBufferEx srcBuffer = new UnsafeBufferEx(new byte[16]);
        final DirectBuffer srcPlain = new org.agrona.concurrent.UnsafeBuffer(new byte[16]);
        final MemorySegment srcSegment = Arena.ofAuto().allocate(16);

        buffer.putBytes(0, srcArray, 0, 4);
        buffer.putBytes(60, srcArray, 0, 4);
        buffer.putBytes(60, srcBuffer, 0, 4);
        buffer.putBytes(60, srcPlain, 0, 4);
        buffer.putBytes(60, srcDirect, 0, 4);
        buffer.putBytes(60, srcHeap, 0, 4);
        buffer.putBytes(60, srcSegment, 0, 4);
        buffer.setMemory(60, 4, (byte) 1);
        buffer.putStringWithoutLengthUtf8(60, "abcd");

        for (int index : new int[] {-1, 61})
        {
            assertThrows(IndexOutOfBoundsException.class, () -> buffer.putBytes(index, srcArray, 0, 4));
            assertThrows(IndexOutOfBoundsException.class, () -> buffer.putBytes(index, srcBuffer, 0, 4));
            assertThrows(IndexOutOfBoundsException.class, () -> buffer.putBytes(index, srcPlain, 0, 4));
            assertThrows(IndexOutOfBoundsException.class, () -> buffer.putBytes(index, srcDirect, 0, 4));
            assertThrows(IndexOutOfBoundsException.class, () -> buffer.putBytes(index, srcHeap, 0, 4));
            assertThrows(IndexOutOfBoundsException.class, () -> buffer.putBytes(index, srcSegment, 0, 4));
            assertThrows(IndexOutOfBoundsException.class, () -> buffer.setMemory(index, 4, (byte) 1));
            assertThrows(IndexOutOfBoundsException.class, () -> buffer.putStringWithoutLengthUtf8(index, "abcd"));
        }
    }

    @Test
    public void shouldCheckBoundsOfBulkOperationsOnWrappedNativeBuffer()
    {
        final UnsafeBufferEx buffer = new UnsafeBufferEx(ByteBuffer.allocateDirect(128), 16, 64);
        final UnsafeBufferEx wrapped = new UnsafeBufferEx();
        wrapped.wrap(newBounded());
        final byte[] bytes = new byte[16];
        final ByteBuffer direct = ByteBuffer.allocateDirect(16);
        final UnsafeBufferEx peer = new UnsafeBufferEx(new byte[16]);
        final MemorySegment segment = Arena.ofAuto().allocate(16);

        for (UnsafeBufferEx target : new UnsafeBufferEx[] {buffer, wrapped})
        {
            target.getBytes(60, bytes, 0, 4);
            target.putBytes(60, bytes, 0, 4);
            target.setMemory(60, 4, (byte) 1);

            for (int index : new int[] {-1, 61})
            {
                assertThrows(IndexOutOfBoundsException.class, () -> target.getBytes(index, bytes, 0, 4));
                assertThrows(IndexOutOfBoundsException.class, () -> target.getBytes(index, peer, 0, 4));
                assertThrows(IndexOutOfBoundsException.class, () -> target.getBytes(index, direct, 0, 4));
                assertThrows(IndexOutOfBoundsException.class, () -> target.getBytes(index, segment, 0, 4));
                assertThrows(IndexOutOfBoundsException.class, () -> target.putBytes(index, bytes, 0, 4));
                assertThrows(IndexOutOfBoundsException.class, () -> target.putBytes(index, peer, 0, 4));
                assertThrows(IndexOutOfBoundsException.class, () -> target.putBytes(index, direct, 0, 4));
                assertThrows(IndexOutOfBoundsException.class, () -> target.putBytes(index, segment, 0, 4));
                assertThrows(IndexOutOfBoundsException.class, () -> target.setMemory(index, 4, (byte) 1));
                assertThrows(IndexOutOfBoundsException.class, () -> target.getStringWithoutLengthUtf8(index, 4));
                assertThrows(IndexOutOfBoundsException.class, () -> target.putStringWithoutLengthUtf8(index, "abcd"));
            }
        }
    }

    @Test
    public void shouldAddressNativeSegmentByAbsoluteAddressWhenGlobalSegmentEnabled()
    {
        final UnsafeBufferEx.Native buffer = newBounded();
        buffer.putByte(5, (byte) 0x4d);

        assertEquals((byte) 0x4d, buffer.segment().get(JAVA_BYTE, buffer.wrapAdjustmentEx() + 5));

        if (GLOBAL_SEGMENT)
        {
            assertEquals(buffer.addressOffset(), buffer.wrapAdjustmentEx());
            assertEquals(Long.MAX_VALUE, buffer.segment().byteSize());
        }
    }

    @Test
    public void shouldRoundTripThroughSlotBufferWrappingNative()
    {
        final UnsafeBufferEx.Native pool = newBounded();
        final UnsafeBufferEx slot = new UnsafeBufferEx();
        slot.wrap(pool, 8, 32);

        slot.putBytes(0, new byte[] {1, 2, 3, 4}, 0, 4);
        slot.setMemory(4, 4, (byte) 9);
        final byte[] copied = new byte[8];
        slot.getBytes(0, copied, 0, 8);

        assertArrayEquals(new byte[] {1, 2, 3, 4, 9, 9, 9, 9}, copied);
        assertEquals((byte) 3, pool.getByte(10));
        assertEquals((byte) 9, slot.segment().get(JAVA_BYTE, slot.wrapAdjustmentEx() + 7));
        assertThrows(IndexOutOfBoundsException.class, () -> slot.getBytes(30, copied, 0, 4));
        assertThrows(IndexOutOfBoundsException.class, () -> slot.putBytes(-1, copied, 0, 4));
    }

    @Test
    public void shouldVerifyAlignmentFromTheIndexZeroAddress()
    {
        final UnsafeBufferEx.Native aligned = new UnsafeBufferEx(ByteBuffer.allocateDirect(128), 16, 64).asNative();
        aligned.verifyAlignment();

        final UnsafeBufferEx slot = new UnsafeBufferEx();
        slot.wrap(aligned, 8, 32);
        slot.verifyAlignment();

        slot.wrap(aligned, 4, 32);
        assertThrows(IllegalStateException.class, slot::verifyAlignment);
    }

    @Test
    public void shouldReadThroughReadOnlyViewOfWrappedNativeWindow()
    {
        final UnsafeBufferEx.Native pool = newBounded();
        pool.putByte(12, (byte) 0x2f);
        final UnsafeBufferEx slot = new UnsafeBufferEx();
        slot.wrap(pool, 8, 32);

        final DirectBufferEx readOnly = slot.asReadOnly();

        assertEquals(32, readOnly.capacity());
        assertEquals((byte) 0x2f, readOnly.getByte(4));
    }

    private static UnsafeBufferEx.Native newBounded()
    {
        return new UnsafeBufferEx(ByteBuffer.allocateDirect(128), 16, 64).asNative();
    }

    @Test
    public void asNativeRejectsHeapByteArray()
    {
        UnsafeBufferEx buffer = new UnsafeBufferEx(new byte[64]);
        assertThrows(IllegalStateException.class, buffer::asNative);
    }

    @Test
    public void asNativeRejectsHeapByteBuffer()
    {
        UnsafeBufferEx buffer = new UnsafeBufferEx(ByteBuffer.allocate(64));
        assertThrows(IllegalStateException.class, buffer::asNative);
    }

    @Test
    public void asNativeRejectsHeapMemorySegment()
    {
        UnsafeBufferEx buffer = new UnsafeBufferEx(MemorySegment.ofArray(new byte[64]));
        assertThrows(IllegalStateException.class, buffer::asNative);
    }

    @Test
    public void asNativeAcceptsDirectByteBuffer()
    {
        UnsafeBufferEx buffer = new UnsafeBufferEx(ByteBuffer.allocateDirect(64));
        UnsafeBufferEx.Native native0 = buffer.asNative();
        assertEquals(64, native0.capacity());
    }

    @Test
    public void asNativeOnSubRangeWrapPreservesOffset()
    {
        ByteBuffer source = ByteBuffer.allocateDirect(64);
        UnsafeBufferEx whole = new UnsafeBufferEx(source);
        UnsafeBufferEx subRange = new UnsafeBufferEx(source, 16, 32);
        UnsafeBufferEx.Native native0 = subRange.asNative();

        assertEquals(32, native0.capacity());
        assertEquals(0, native0.wrapAdjustment());
        assertEquals(subRange.addressOffset(), native0.addressOffset());

        native0.putLong(0, 0x0123456789abcdefL);

        assertEquals(0x0123456789abcdefL, subRange.getLong(0));
        assertEquals(0x0123456789abcdefL, whole.getLong(16));
    }

    @Test
    public void putBytesOnSubRangeWrapUsesCorrectByteBufferOffset()
    {
        ByteBuffer source = ByteBuffer.allocateDirect(64);
        UnsafeBufferEx whole = new UnsafeBufferEx(source);
        UnsafeBufferEx subRange = new UnsafeBufferEx(source, 16, 32);
        UnsafeBufferEx.Native native0 = subRange.asNative();

        byte[] payload = "hello-sub-range-bytes".getBytes();
        native0.putBytes(0, payload);

        byte[] readback = new byte[payload.length];
        native0.getBytes(0, readback);
        assertArrayEquals(payload, readback);

        byte[] wholeReadback = new byte[payload.length];
        whole.getBytes(16, wholeReadback);
        assertArrayEquals(payload, wholeReadback);
    }

    @Test
    public void wrapByteArrayUnsupported()
    {
        UnsafeBufferEx.Native native0 = new UnsafeBufferEx(ByteBuffer.allocateDirect(64)).asNative();
        assertThrows(UnsupportedOperationException.class, () -> native0.wrap(new byte[64]));
    }

    @Test
    public void wrapByteArrayWithRangeUnsupported()
    {
        UnsafeBufferEx.Native native0 = new UnsafeBufferEx(ByteBuffer.allocateDirect(64)).asNative();
        assertThrows(UnsupportedOperationException.class, () -> native0.wrap(new byte[64], 0, 64));
    }

    @Test
    public void wrapByteBufferUnsupported()
    {
        UnsafeBufferEx.Native native0 = new UnsafeBufferEx(ByteBuffer.allocateDirect(64)).asNative();
        assertThrows(UnsupportedOperationException.class, () -> native0.wrap(ByteBuffer.allocateDirect(64)));
    }

    @Test
    public void wrapByteBufferWithRangeUnsupported()
    {
        UnsafeBufferEx.Native native0 = new UnsafeBufferEx(ByteBuffer.allocateDirect(64)).asNative();
        assertThrows(UnsupportedOperationException.class, () -> native0.wrap(ByteBuffer.allocateDirect(64), 0, 64));
    }

    @Test
    public void wrapDirectBufferUnsupported()
    {
        UnsafeBufferEx.Native native0 = new UnsafeBufferEx(ByteBuffer.allocateDirect(64)).asNative();
        DirectBuffer other = new UnsafeBufferEx(ByteBuffer.allocateDirect(64));
        assertThrows(UnsupportedOperationException.class, () -> native0.wrap(other));
    }

    @Test
    public void wrapDirectBufferWithRangeUnsupported()
    {
        UnsafeBufferEx.Native native0 = new UnsafeBufferEx(ByteBuffer.allocateDirect(64)).asNative();
        DirectBuffer other = new UnsafeBufferEx(ByteBuffer.allocateDirect(64));
        assertThrows(UnsupportedOperationException.class, () -> native0.wrap(other, 0, 64));
    }

    @Test
    public void wrapDirectBufferExUnsupported()
    {
        UnsafeBufferEx.Native native0 = new UnsafeBufferEx(ByteBuffer.allocateDirect(64)).asNative();
        DirectBufferEx other = new UnsafeBufferEx(ByteBuffer.allocateDirect(64));
        assertThrows(UnsupportedOperationException.class, () -> native0.wrap(other));
    }

    @Test
    public void wrapDirectBufferExWithRangeUnsupported()
    {
        UnsafeBufferEx.Native native0 = new UnsafeBufferEx(ByteBuffer.allocateDirect(64)).asNative();
        DirectBufferEx other = new UnsafeBufferEx(ByteBuffer.allocateDirect(64));
        assertThrows(UnsupportedOperationException.class, () -> native0.wrap(other, 0, 64));
    }

    @Test
    public void wrapAddressUnsupported()
    {
        UnsafeBufferEx.Native native0 = new UnsafeBufferEx(ByteBuffer.allocateDirect(64)).asNative();
        assertThrows(UnsupportedOperationException.class, () -> native0.wrap(0L, 64));
    }

    @Test
    public void wrapMemorySegmentUnsupported()
    {
        UnsafeBufferEx.Native native0 = new UnsafeBufferEx(ByteBuffer.allocateDirect(64)).asNative();
        try (Arena arena = Arena.ofConfined())
        {
            MemorySegment segment = arena.allocate(64);
            assertThrows(UnsupportedOperationException.class, () -> native0.wrap(segment));
        }
    }

    @Test
    public void wrapMemorySegmentWithRangeUnsupported()
    {
        UnsafeBufferEx.Native native0 = new UnsafeBufferEx(ByteBuffer.allocateDirect(64)).asNative();
        try (Arena arena = Arena.ofConfined())
        {
            MemorySegment segment = arena.allocate(64);
            assertThrows(UnsupportedOperationException.class, () -> native0.wrap(segment, 0, 64));
        }
    }

    @Test
    public void byteBufferIsIdentitySame()
    {
        ByteBuffer source = ByteBuffer.allocateDirect(64);
        UnsafeBufferEx.Native native0 = new UnsafeBufferEx(source).asNative();
        assertSame(source, native0.byteBuffer());
    }

    @Test
    public void primitiveRoundTripsAgreeWithUnsafeBufferEx()
    {
        ByteBuffer source = ByteBuffer.allocateDirect(64);
        UnsafeBufferEx peer = new UnsafeBufferEx(source);
        UnsafeBufferEx.Native native0 = peer.asNative();

        native0.putLong(0, 0x0123456789abcdefL);
        native0.putInt(8, 0x0a0b0c0d);
        native0.putShort(12, (short) 0x1234);
        native0.putByte(14, (byte) 0x7f);
        native0.putChar(16, 'Z');
        native0.putFloat(20, 3.14f);
        native0.putDouble(24, 2.71828);

        assertEquals(0x0123456789abcdefL, peer.getLong(0));
        assertEquals(0x0a0b0c0d, peer.getInt(8));
        assertEquals((short) 0x1234, peer.getShort(12));
        assertEquals((byte) 0x7f, peer.getByte(14));
        assertEquals('Z', peer.getChar(16));
        assertEquals(3.14f, peer.getFloat(20), 0.0f);
        assertEquals(2.71828, peer.getDouble(24), 0.0);

        assertEquals(0x0123456789abcdefL, native0.getLong(0));
        assertEquals(0x0a0b0c0d, native0.getInt(8));
        assertEquals((short) 0x1234, native0.getShort(12));
        assertEquals((byte) 0x7f, native0.getByte(14));
        assertEquals('Z', native0.getChar(16));
        assertEquals(3.14f, native0.getFloat(20), 0.0f);
        assertEquals(2.71828, native0.getDouble(24), 0.0);
    }

    @Test
    public void orderedAndVolatileAccessRoundTrip()
    {
        UnsafeBufferEx.Native native0 = new UnsafeBufferEx(ByteBuffer.allocateDirect(64)).asNative();

        native0.putLongOrdered(0, 0x1122334455667788L);
        native0.putIntOrdered(8, 0x44332211);
        native0.putLongVolatile(16, 0xdeadbeefcafebabeL);
        native0.putIntVolatile(24, 0xfeedface);

        assertEquals(0x1122334455667788L, native0.getLongVolatile(0));
        assertEquals(0x44332211, native0.getIntVolatile(8));
        assertEquals(0x1122334455667788L, native0.getLong(0));
        assertEquals(0x44332211, native0.getInt(8));
        assertEquals(0xdeadbeefcafebabeL, native0.getLongVolatile(16));
        assertEquals(0xfeedface, native0.getIntVolatile(24));
    }

    @Test
    public void atomicCompareAndSetSucceedsAndFails()
    {
        UnsafeBufferEx.Native native0 = new UnsafeBufferEx(ByteBuffer.allocateDirect(64)).asNative();
        native0.putLong(0, 1L);

        assertEquals(true, native0.compareAndSetLong(0, 1L, 2L));
        assertEquals(2L, native0.getLong(0));
        assertEquals(false, native0.compareAndSetLong(0, 1L, 3L));
        assertEquals(2L, native0.getLong(0));
    }

    @Test
    public void putBytesFromHeapByteBufferRoundTrips()
    {
        UnsafeBufferEx.Native native0 = new UnsafeBufferEx(ByteBuffer.allocateDirect(64)).asNative();
        byte[] payload = "hello-zilla-native".getBytes();
        ByteBuffer source = ByteBuffer.allocate(64);
        source.put(payload);
        source.flip();

        native0.putBytes(0, source, payload.length);

        byte[] readback = new byte[payload.length];
        native0.getBytes(0, readback);
        assertArrayEquals(payload, readback);
    }

    @Test
    public void putBytesFromDirectByteBufferRoundTrips()
    {
        UnsafeBufferEx.Native native0 = new UnsafeBufferEx(ByteBuffer.allocateDirect(64)).asNative();
        byte[] payload = "hello-direct-source".getBytes();
        ByteBuffer source = ByteBuffer.allocateDirect(64);
        source.put(payload);

        native0.putBytes(0, source, 0, payload.length);

        byte[] readback = new byte[payload.length];
        native0.getBytes(0, readback);
        assertArrayEquals(payload, readback);
    }

    @Test
    public void putBytesFromDirectBufferRoundTrips()
    {
        UnsafeBufferEx source = new UnsafeBufferEx(ByteBuffer.allocateDirect(64));
        byte[] payload = "hello-direct-buffer".getBytes();
        source.putBytes(0, payload);

        UnsafeBufferEx.Native target = new UnsafeBufferEx(ByteBuffer.allocateDirect(64)).asNative();
        target.putBytes(0, source, 0, payload.length);

        byte[] readback = new byte[payload.length];
        target.getBytes(0, readback);
        assertArrayEquals(payload, readback);
    }

    @Test
    public void putBytesFromDirectBufferExWithStaleSourceLimitRoundTrips()
    {
        // Agrona treats the source's NIO ByteBuffer limit as scratch state independent of
        // capacity (e.g. left dirty by CRC32.update); a putBytes spanning beyond the stale limit
        // but within capacity must still copy the full range — see KafkaCachePartition.computeHash
        ByteBuffer sourceBb = ByteBuffer.allocateDirect(64);
        UnsafeBufferEx source = new UnsafeBufferEx(sourceBb);
        byte[] payload = "trailer-spanning-stale-limit".getBytes();
        source.putBytes(0, payload);
        sourceBb.position(0);
        sourceBb.limit(4);

        UnsafeBufferEx.Native target = new UnsafeBufferEx(ByteBuffer.allocateDirect(64)).asNative();
        target.putBytes(0, source, 0, payload.length);

        byte[] readback = new byte[payload.length];
        target.getBytes(0, readback);
        assertArrayEquals(payload, readback);
    }

    @Test
    public void putBytesFromByteBufferWithStaleSourceLimitRoundTrips()
    {
        // the index-based putBytes(ByteBuffer) contract copies by capacity, not NIO limit; a stale
        // limit narrower than the requested range must not reject a valid copy
        ByteBuffer source = ByteBuffer.allocateDirect(64);
        byte[] payload = "bytebuffer-spanning-stale-limit".getBytes();
        source.put(payload);
        source.position(0);
        source.limit(4);

        UnsafeBufferEx.Native target = new UnsafeBufferEx(ByteBuffer.allocateDirect(64)).asNative();
        target.putBytes(0, source, 0, payload.length);

        byte[] readback = new byte[payload.length];
        target.getBytes(0, readback);
        assertArrayEquals(payload, readback);
    }

    @Test
    public void putBytesWithStaleDestinationLimitRoundTrips()
    {
        // ByteBuffer.put also bounds-checks the destination against its NIO limit; a write at an
        // index beyond a stale destination limit but within capacity must still succeed (e.g. a
        // mapped cache file whose limit was left dirty by CRC32.update)
        ByteBuffer destBb = ByteBuffer.allocateDirect(512);
        UnsafeBufferEx.Native target = new UnsafeBufferEx(destBb).asNative();
        destBb.position(0);
        destBb.limit(8);

        byte[] payload = "written-beyond-stale-dest-limit".getBytes();
        UnsafeBufferEx source = new UnsafeBufferEx(ByteBuffer.allocateDirect(64));
        source.putBytes(0, payload);

        target.putBytes(450, source, 0, payload.length);

        byte[] readback = new byte[payload.length];
        target.getBytes(450, readback);
        assertArrayEquals(payload, readback);
    }

    // -----------------------------------------------------------------------
    // asReadOnly across backing kinds
    // -----------------------------------------------------------------------

    private static void assertReadOnlyView(
        UnsafeBufferEx writable)
    {
        for (int i = 0; i < 32; i++)
        {
            writable.putByte(i, (byte) (i + 1));
        }
        final DirectBufferEx readOnly = writable.asReadOnly();

        assertFalse(readOnly instanceof MutableDirectBuffer);
        assertEquals(writable.capacity(), readOnly.capacity());
        assertTrue(readOnly.segment().isReadOnly());
        assertNull(readOnly.byteArray());
        assertNull(readOnly.byteBuffer());

        for (int i = 0; i < 32; i++)
        {
            assertEquals((byte) (i + 1), readOnly.getByte(i));
        }
        assertEquals(writable.getInt(4), readOnly.getInt(4));
        assertEquals(writable.getLong(8), readOnly.getLong(8));
        assertEquals(writable.getInt(4, ByteOrder.BIG_ENDIAN), readOnly.getInt(4, ByteOrder.BIG_ENDIAN));
        final byte[] copy = new byte[8];
        readOnly.getBytes(0, copy);
        assertArrayEquals(new byte[] {1, 2, 3, 4, 5, 6, 7, 8}, copy);
        assertEquals(0, writable.compareTo(readOnly));

        final UnsafeBufferEx target = new UnsafeBufferEx(new byte[16]);
        target.putBytes(0, readOnly, 4, 8);
        assertEquals(5, target.getByte(0));
        assertEquals(12, target.getByte(7));

        assertThrows(UnsupportedOperationException.class, () -> readOnly.wrap(new byte[8]));
        assertThrows(UnsupportedOperationException.class, () -> readOnly.wrap(ByteBuffer.allocate(8)));
        assertThrows(UnsupportedOperationException.class, () -> readOnly.wrap(MemorySegment.ofArray(new byte[8])));

        writable.putByte(0, (byte) 0x55);
        assertEquals((byte) 0x55, readOnly.getByte(0));
    }

    @Test
    public void asReadOnlyOnHeapByteArray()
    {
        assertReadOnlyView(new UnsafeBufferEx(new byte[64]));
    }

    @Test
    public void asReadOnlyOnHeapByteBuffer()
    {
        assertReadOnlyView(new UnsafeBufferEx(ByteBuffer.allocate(64)));
    }

    @Test
    public void asReadOnlyOnDirectByteBuffer()
    {
        assertReadOnlyView(new UnsafeBufferEx(ByteBuffer.allocateDirect(64)));
    }

    @Test
    public void asReadOnlyOnNativeMemorySegment()
    {
        try (Arena arena = Arena.ofConfined())
        {
            assertReadOnlyView(new UnsafeBufferEx(arena.allocate(64, Long.BYTES)));
        }
    }

    @Test
    public void asReadOnlyOnRawAddress()
    {
        try (Arena arena = Arena.ofConfined())
        {
            assertReadOnlyView(new UnsafeBufferEx(arena.allocate(64, Long.BYTES).address(), 64));
        }
    }

    @Test
    public void asReadOnlyPreservesHeapWrapWindow()
    {
        final byte[] array = new byte[64];
        array[8] = 7;
        final DirectBufferEx readOnly = new UnsafeBufferEx(array, 8, 32).asReadOnly();

        assertEquals(32, readOnly.capacity());
        assertEquals(7, readOnly.getByte(0));
    }

    @Test
    public void asReadOnlyPreservesNativeWrapWindow()
    {
        final ByteBuffer direct = ByteBuffer.allocateDirect(64);
        direct.put(8, (byte) 7);
        final DirectBufferEx readOnly = new UnsafeBufferEx(direct, 8, 32).asReadOnly();

        assertEquals(32, readOnly.capacity());
        assertEquals(7, readOnly.getByte(0));
    }

    @Test
    public void asReadOnlyDoesNotMutateNativeMemory()
    {
        try (Arena arena = Arena.ofConfined())
        {
            final MemorySegment segment = arena.allocate(64, Long.BYTES);
            final UnsafeBufferEx writable = new UnsafeBufferEx(segment);
            writable.putInt(0, 0x01020304);

            final DirectBufferEx readOnly = writable.asReadOnly();

            assertEquals(0x01020304, readOnly.getInt(0));
            assertEquals(0x01020304, segment.get(ValueLayout.JAVA_INT_UNALIGNED, 0));
        }
    }
}
