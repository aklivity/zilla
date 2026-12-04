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
import static java.lang.foreign.ValueLayout.JAVA_INT;
import static java.lang.foreign.ValueLayout.JAVA_INT_UNALIGNED;
import static java.lang.foreign.ValueLayout.JAVA_LONG;
import static java.lang.foreign.ValueLayout.JAVA_LONG_UNALIGNED;
import static java.lang.foreign.ValueLayout.JAVA_SHORT_UNALIGNED;
import static java.nio.ByteOrder.BIG_ENDIAN;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.VarHandle;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Objects;

import org.agrona.BufferUtil;
import org.agrona.DirectBuffer;
import org.agrona.MutableDirectBuffer;

/**
 * An {@link AtomicBufferEx} implementation backed by Java's {@link MemorySegment}
 * (Foreign Function and Memory API) instead of {@code sun.misc.Unsafe}.
 * <p>
 * For off-heap (native) memory this buffer accesses bytes through a process-wide
 * {@code GLOBAL} segment that spans the entire address space, enabling unchecked
 * access whose bounds checks the JIT can elide — matching {@code sun.misc.Unsafe}
 * performance without depending on {@code jdk.unsupported}. For heap memory it
 * falls back to the bounded per-instance segment.
 * <p>
 * Native-path bounds checks default to enabled when this class is loaded from the
 * class path (unnamed module), as in unit and integration tests, and to disabled
 * when loaded as a named module, as in the packaged production runtime. The
 * default can be overridden with the {@code zilla.buffer.bounds.checks} system
 * property.
 * <p>
 * All atomic operations use {@link VarHandle} access modes on the selected
 * segment, providing the same memory ordering guarantees as an
 * {@code Unsafe}-backed buffer. Release/acquire-only accessors
 * ({@code putLongOrdered}, {@code putIntOrdered}, {@code put*Release},
 * {@code getLongVolatile}, {@code getIntVolatile}, {@code get*Acquire}) lower
 * by default to plain unaligned access plus a standalone
 * {@link VarHandle#releaseFence}/{@link VarHandle#acquireFence}, matching the
 * {@code sun.misc.Unsafe} contract (caller is responsible for alignment;
 * misaligned ordered access has no atomicity guarantee). Override with
 * {@code -Dzilla.buffer.aligned.atomics=true} to restore the aligned
 * {@code VarHandle} path's per-access alignment-check fast-fail.
 * Sequentially-consistent ({@code put*Volatile}), real atomic
 * ({@code compareAndSet}, {@code getAndAdd}, {@code getAndSet},
 * {@code compareAndExchange}), and opaque accessors always use the aligned
 * {@code VarHandle}.
 * <p>
 * Atomic operations are supported only on native-backed buffers (direct
 * {@code ByteBuffer}, mapped file, or native {@code MemorySegment}). Heap
 * {@code byte[]} backings throw {@link UnsupportedOperationException} for
 * atomics, because the JVM cannot guarantee {@code byte[]} alignment for
 * {@code VarHandle} atomic access.
 */
public final class UnsafeBufferEx implements AtomicBufferEx, DirectBufferViewEx
{
    private static final MemorySegment GLOBAL = MemorySegment.NULL.reinterpret(Long.MAX_VALUE);
    private static final byte[] EMPTY_BYTES = new byte[0];
    private static final MemorySegment EMPTY_SEGMENT = MemorySegment.ofArray(EMPTY_BYTES);

    // Native-path bounds checking. Defaults on for the class path (unnamed module — unit and integration
    // tests) and off for the packaged named-module runtime (production GLOBAL fast path); override the
    // default with -Dzilla.buffer.bounds.checks=true|false. Read once at class init so the JIT folds the
    // per-access branch.
    private static final boolean SHOULD_BOUNDS_CHECK =
        Boolean.parseBoolean(System.getProperty("zilla.buffer.bounds.checks",
            Boolean.toString(!UnsafeBufferEx.class.getModule().isNamed())));

    // Use aligned VarHandle for release/acquire-only accessors (putLongOrdered, putIntOrdered,
    // putLongRelease, putIntRelease, getLongVolatile, getIntVolatile, getLongAcquire, getIntAcquire).
    // The aligned path validates the address is naturally aligned on every access, providing a fast-fail
    // for misaligned ordered/volatile use (the JMM provides no atomicity guarantee for misaligned
    // long/double access). When false (default), those accessors lower to a standalone VarHandle
    // release/acquire fence plus an unaligned plain access, matching the sun.misc.Unsafe contract — on
    // x86 (TSO) the fences emit zero instructions, on aarch64 they emit dmb but Apple Silicon and
    // similar cores elide the barrier into the load-store buffer under contention. BufferBM confirms
    // false is a strict improvement on both x86 and aarch64 at all measured payload sizes. Override
    // with -Dzilla.buffer.aligned.atomics=true to restore the per-access alignment-check fast-fail.
    // Read once at class init so the JIT folds the per-access branch. Full setVolatile / getVolatile
    // (sequentially consistent), compareAndSet / getAndAdd / getAndSet / compareAndExchange (real
    // atomics), and opaque accessors always use the aligned VarHandle regardless of this setting —
    // they require alignment for correctness, not just diagnostics.
    private static final boolean USE_ALIGNED_ATOMICS =
        Boolean.parseBoolean(System.getProperty("zilla.buffer.aligned.atomics", "false"));

    // Test-only: when set to n > 0, native segments start n bytes before the memory they describe, so a
    // caller that reads segment() without wrapAdjustmentEx() sees shifted bytes. Read once at class init.
    private static final int SEGMENT_CANARY = Integer.getInteger("zilla.buffer.segment.canary", 0);

    // When true, UnsafeBufferEx.Native exposes the process-wide GLOBAL segment from segment() and its absolute
    // address from wrapAdjustmentEx(), the same segment its per-element accessors already use, instead of a
    // window-sized slice. Bulk operations check their bounds explicitly, so a buffer that shares the segment
    // stays bounded by its own capacity. Read once at class init; override with -Dzilla.buffer.global=true.
    private static final boolean GLOBAL_NATIVE_SEGMENT = Boolean.getBoolean("zilla.buffer.global");

    private static final ValueLayout.OfByte BYTE_LAYOUT = JAVA_BYTE;
    private static final ValueLayout.OfInt INT_LAYOUT = JAVA_INT_UNALIGNED;
    private static final ValueLayout.OfLong LONG_LAYOUT = JAVA_LONG_UNALIGNED;
    private static final ValueLayout.OfShort SHORT_LAYOUT = JAVA_SHORT_UNALIGNED;

    private static final ValueLayout.OfInt INT_BE =
        JAVA_INT_UNALIGNED.withOrder(BIG_ENDIAN);
    private static final ValueLayout.OfLong LONG_BE =
        JAVA_LONG_UNALIGNED.withOrder(BIG_ENDIAN);
    private static final ValueLayout.OfShort SHORT_BE =
        JAVA_SHORT_UNALIGNED.withOrder(BIG_ENDIAN);

    private static final ValueLayout.OfInt INT_LE =
        JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfLong LONG_LE =
        JAVA_LONG_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfShort SHORT_LE =
        JAVA_SHORT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    private static final ValueLayout.OfInt INT_ALIGNED = JAVA_INT;
    private static final ValueLayout.OfLong LONG_ALIGNED = JAVA_LONG;

    private static final VarHandle LONG_HANDLE = LONG_ALIGNED.varHandle();
    private static final VarHandle INT_HANDLE = INT_ALIGNED.varHandle();

    private static ValueLayout.OfLong longLayout(
        ByteOrder byteOrder)
    {
        return byteOrder == BIG_ENDIAN ? LONG_BE : LONG_LE;
    }

    private static ValueLayout.OfInt intLayout(
        ByteOrder byteOrder)
    {
        return byteOrder == BIG_ENDIAN ? INT_BE : INT_LE;
    }

    private static ValueLayout.OfShort shortLayout(
        ByteOrder byteOrder)
    {
        return byteOrder == BIG_ENDIAN ? SHORT_BE : SHORT_LE;
    }

    private MemorySegment segment;
    private byte[] byteArray;
    private ByteBuffer byteBuffer;
    private ByteBuffer byteBufferView;
    private long addressOffset;
    private int capacity;
    private int wrapAdjustment;
    private long wrapAdjustmentEx;
    private boolean isNative;

    public UnsafeBufferEx()
    {
        segment = EMPTY_SEGMENT;
        byteArray = EMPTY_BYTES;
        addressOffset = BufferUtil.ARRAY_BASE_OFFSET;
    }

    public UnsafeBufferEx(
        byte[] buffer)
    {
        wrap(buffer);
    }

    public UnsafeBufferEx(
        byte[] buffer,
        int offset,
        int length)
    {
        wrap(buffer, offset, length);
    }

    public UnsafeBufferEx(
        ByteBuffer buffer)
    {
        wrap(buffer);
    }

    public UnsafeBufferEx(
        ByteBuffer buffer,
        int offset,
        int length)
    {
        wrap(buffer, offset, length);
    }

    public UnsafeBufferEx(
        DirectBufferEx buffer)
    {
        wrap(buffer);
    }

    public UnsafeBufferEx(
        DirectBufferEx buffer,
        int offset,
        int length)
    {
        wrap(buffer, offset, length);
    }

    public UnsafeBufferEx(
        long address,
        int length)
    {
        wrap(address, length);
    }

    public UnsafeBufferEx(
        MemorySegment segment)
    {
        wrap(segment);
    }

    public UnsafeBufferEx(
        MemorySegment segment,
        int offset,
        int length)
    {
        wrap(segment, offset, length);
    }

    public UnsafeBufferEx(
        Arena arena,
        int capacity)
    {
        wrap(arena.allocate(capacity, Long.BYTES));
    }

    public ReadOnly asReadOnly()
    {
        return new ReadOnly(new UnsafeBufferEx(segment.asSlice(wrapAdjustmentEx, capacity).asReadOnly()));
    }

    @Override
    public MemorySegment segment()
    {
        return segment;
    }

    // -----------------------------------------------------------------------
    // wrap
    // -----------------------------------------------------------------------

    @Override
    public void wrap(
        byte[] buffer)
    {
        // byteArray still holds whatever array (if any) backed the previous wrap of any kind, so this
        // also catches — and correctly recomputes for — an intervening wrap of a different kind
        if (buffer != byteArray)
        {
            segment = MemorySegment.ofArray(buffer);
        }
        byteArray = buffer;
        byteBuffer = null;
        byteBufferView = null;
        addressOffset = BufferUtil.ARRAY_BASE_OFFSET;
        capacity = buffer.length;
        wrapAdjustment = 0;
        wrapAdjustmentEx = 0;
        isNative = false;
    }

    @Override
    public void wrap(
        byte[] buffer,
        int offset,
        int length)
    {
        if (buffer != byteArray)
        {
            segment = MemorySegment.ofArray(buffer);
        }
        byteArray = buffer;
        byteBuffer = null;
        byteBufferView = null;
        addressOffset = BufferUtil.ARRAY_BASE_OFFSET + offset;
        capacity = length;
        wrapAdjustment = offset;
        wrapAdjustmentEx = offset;
        isNative = false;
    }

    @Override
    public void wrap(
        ByteBuffer buffer)
    {
        // refresh the clean view only when the underlying buffer identity changes; held at
        // position 0, limit capacity so the ByteBuffer.put fast path ignores the wrapped buffer's
        // NIO limit (Agrona scratch state, e.g. dirtied by CRC32.update)
        if (byteBuffer != buffer)
        {
            byteBufferView = buffer.duplicate();
            byteBufferView.clear();
        }
        byteBuffer = buffer;
        if (buffer.isDirect())
        {
            byteArray = null;
            addressOffset = BufferUtil.address(buffer);
            segment = nativeSegment(addressOffset, buffer.capacity());
        }
        else
        {
            byteArray = BufferUtil.array(buffer);
            addressOffset = BufferUtil.ARRAY_BASE_OFFSET + buffer.arrayOffset();
            segment = ofHeapArray(buffer, byteArray);
        }
        capacity = buffer.capacity();
        wrapAdjustment = 0;
        wrapAdjustmentEx = buffer.isDirect() ? SEGMENT_CANARY : 0;
        isNative = buffer.isDirect();
    }

    @Override
    public void wrap(
        ByteBuffer buffer,
        int offset,
        int length)
    {
        // refresh the clean view only when the underlying buffer identity changes; the view is
        // offset-independent (absolute indexing via wrapAdjustmentEx + index)
        if (byteBuffer != buffer)
        {
            byteBufferView = buffer.duplicate();
            byteBufferView.clear();
        }
        byteBuffer = buffer;
        if (buffer.isDirect())
        {
            byteArray = null;
            addressOffset = BufferUtil.address(buffer) + offset;
            segment = nativeSegment(BufferUtil.address(buffer), buffer.capacity());
        }
        else
        {
            byteArray = BufferUtil.array(buffer);
            addressOffset = BufferUtil.ARRAY_BASE_OFFSET + buffer.arrayOffset() + offset;
            segment = ofHeapArray(buffer, byteArray);
        }
        capacity = length;
        wrapAdjustment = offset;
        wrapAdjustmentEx = buffer.isDirect() ? SEGMENT_CANARY + offset : offset;
        isNative = buffer.isDirect();
    }

    private static MemorySegment nativeSegment(
        long address,
        long length)
    {
        return MemorySegment.ofAddress(address - SEGMENT_CANARY).reinterpret(length + SEGMENT_CANARY);
    }

    private static MemorySegment ofHeapArray(
        ByteBuffer buffer,
        byte[] array)
    {
        final MemorySegment segment = MemorySegment.ofArray(array);
        final int arrayOffset = buffer.arrayOffset();
        return arrayOffset == 0 ? segment : segment.asSlice(arrayOffset);
    }

    @Override
    public void wrap(
        DirectBufferEx buffer)
    {
        segment = buffer.segment();
        byteArray = buffer.byteArray();
        byteBuffer = buffer.byteBuffer();
        byteBufferView = buffer instanceof DirectBufferViewEx view ? view.byteBufferView() : null;
        addressOffset = buffer.addressOffset();
        capacity = buffer.capacity();
        wrapAdjustment = buffer.wrapAdjustment();
        wrapAdjustmentEx = buffer.wrapAdjustmentEx();
        isNative = segment.isNative();
    }

    @Override
    public void wrap(
        DirectBufferEx buffer,
        int offset,
        int length)
    {
        segment = buffer.segment();
        byteArray = buffer.byteArray();
        byteBuffer = buffer.byteBuffer();
        byteBufferView = buffer instanceof DirectBufferViewEx view ? view.byteBufferView() : null;
        addressOffset = buffer.addressOffset() + offset;
        capacity = length;
        wrapAdjustment = buffer.wrapAdjustment() + offset;
        wrapAdjustmentEx = buffer.wrapAdjustmentEx() + offset;
        isNative = segment.isNative();
    }

    @Override
    public void wrap(
        DirectBuffer buffer)
    {
        if (buffer instanceof DirectBufferEx ex)
        {
            wrap(ex);
        }
        else
        {
            wrapFromUnsafe(buffer, 0, buffer.capacity());
        }
    }

    @Override
    public void wrap(
        DirectBuffer buffer,
        int offset,
        int length)
    {
        if (buffer instanceof DirectBufferEx ex)
        {
            wrap(ex, offset, length);
        }
        else
        {
            wrapFromUnsafe(buffer, offset, length);
        }
    }

    @Override
    public void wrap(
        long address,
        int length)
    {
        byteArray = null;
        byteBuffer = null;
        byteBufferView = null;
        segment = address == 0L && length == 0 ? MemorySegment.NULL : nativeSegment(address, length);
        addressOffset = address;
        capacity = length;
        wrapAdjustment = 0;
        wrapAdjustmentEx = address == 0L && length == 0 ? 0 : SEGMENT_CANARY;
        isNative = true;
    }

    @Override
    public void wrap(
        MemorySegment segment)
    {
        byteArray = null;
        byteBuffer = null;
        byteBufferView = null;
        this.segment = segment;
        addressOffset = segment.address();
        capacity = (int) segment.byteSize();
        wrapAdjustment = 0;
        wrapAdjustmentEx = 0;
        isNative = segment.isNative();
    }

    @Override
    public void wrap(
        MemorySegment segment,
        int offset,
        int length)
    {
        byteArray = null;
        byteBuffer = null;
        byteBufferView = null;
        this.segment = segment;
        addressOffset = segment.address() + offset;
        capacity = length;
        wrapAdjustment = offset;
        wrapAdjustmentEx = offset;
        isNative = segment.isNative();
    }

    private void wrapFromUnsafe(
        DirectBuffer buffer,
        int offset,
        int length)
    {
        final byte[] array = buffer.byteArray();
        if (array != null)
        {
            final int adjustment = buffer.wrapAdjustment();
            wrap(array, adjustment + offset, length);
        }
        else
        {
            final ByteBuffer bb = buffer.byteBuffer();
            if (bb != null)
            {
                wrap(bb, buffer.wrapAdjustment() + offset, length);
            }
            else
            {
                wrap(buffer.addressOffset() + offset, length);
            }
        }
    }

    // -----------------------------------------------------------------------
    // DirectBufferEx accessors
    // -----------------------------------------------------------------------

    @Override
    public long addressOffset()
    {
        return addressOffset;
    }

    @Override
    public byte[] byteArray()
    {
        return byteArray;
    }

    @Override
    public ByteBuffer byteBuffer()
    {
        return byteBuffer;
    }

    @Override
    public ByteBuffer byteBufferView()
    {
        return byteBufferView;
    }

    @Override
    public int capacity()
    {
        return capacity;
    }

    @Override
    public int wrapAdjustment()
    {
        return wrapAdjustment;
    }

    @Override
    public long wrapAdjustmentEx()
    {
        return wrapAdjustmentEx;
    }

    @Override
    public boolean isExpandable()
    {
        return false;
    }

    @Override
    public void checkLimit(
        int limit)
    {
        if (limit > capacity)
        {
            throw new IndexOutOfBoundsException(
                String.format("limit=%d is beyond capacity=%d", limit, capacity));
        }
    }

    @Override
    public void boundsCheck(
        int index,
        int length)
    {
        Objects.checkFromIndexSize(index, length, capacity);
    }

    @Override
    public void verifyAlignment()
    {
        final long address = isNative ? addressOffset : segment.address();
        if (0 != (address & 7))
        {
            throw new IllegalStateException(
                String.format("AtomicBuffer is not correctly aligned: address=%d", address));
        }
    }

    // -----------------------------------------------------------------------
    // get — primitives (native byte order)
    // -----------------------------------------------------------------------

    @Override
    public long getLong(
        int index)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            return GLOBAL.get(LONG_LAYOUT, addressOffset + index);
        }
        return segment.get(LONG_LAYOUT, wrapAdjustmentEx + index);
    }

    @Override
    public int getInt(
        int index)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            return GLOBAL.get(INT_LAYOUT, addressOffset + index);
        }
        return segment.get(INT_LAYOUT, wrapAdjustmentEx + index);
    }

    @Override
    public short getShort(
        int index)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            return GLOBAL.get(SHORT_LAYOUT, addressOffset + index);
        }
        return segment.get(SHORT_LAYOUT, wrapAdjustmentEx + index);
    }

    @Override
    public byte getByte(
        int index)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Byte.BYTES, capacity);
            }
            return GLOBAL.get(BYTE_LAYOUT, addressOffset + index);
        }
        return segment.get(BYTE_LAYOUT, wrapAdjustmentEx + index);
    }

    @Override
    public double getDouble(
        int index)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            return Double.longBitsToDouble(GLOBAL.get(LONG_LAYOUT, addressOffset + index));
        }
        return Double.longBitsToDouble(segment.get(LONG_LAYOUT, wrapAdjustmentEx + index));
    }

    @Override
    public float getFloat(
        int index)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            return Float.intBitsToFloat(GLOBAL.get(INT_LAYOUT, addressOffset + index));
        }
        return Float.intBitsToFloat(segment.get(INT_LAYOUT, wrapAdjustmentEx + index));
    }

    @Override
    public char getChar(
        int index)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            return (char) GLOBAL.get(SHORT_LAYOUT, addressOffset + index);
        }
        return (char) segment.get(SHORT_LAYOUT, wrapAdjustmentEx + index);
    }

    // -----------------------------------------------------------------------
    // get — primitives (explicit byte order)
    // -----------------------------------------------------------------------

    @Override
    public long getLong(
        int index,
        ByteOrder byteOrder)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            return GLOBAL.get(longLayout(byteOrder), addressOffset + index);
        }
        return segment.get(longLayout(byteOrder), wrapAdjustmentEx + index);
    }

    @Override
    public int getInt(
        int index,
        ByteOrder byteOrder)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            return GLOBAL.get(intLayout(byteOrder), addressOffset + index);
        }
        return segment.get(intLayout(byteOrder), wrapAdjustmentEx + index);
    }

    @Override
    public short getShort(
        int index,
        ByteOrder byteOrder)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            return GLOBAL.get(shortLayout(byteOrder), addressOffset + index);
        }
        return segment.get(shortLayout(byteOrder), wrapAdjustmentEx + index);
    }

    @Override
    public double getDouble(
        int index,
        ByteOrder byteOrder)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            return Double.longBitsToDouble(GLOBAL.get(longLayout(byteOrder), addressOffset + index));
        }
        return Double.longBitsToDouble(segment.get(longLayout(byteOrder), wrapAdjustmentEx + index));
    }

    @Override
    public float getFloat(
        int index,
        ByteOrder byteOrder)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            return Float.intBitsToFloat(GLOBAL.get(intLayout(byteOrder), addressOffset + index));
        }
        return Float.intBitsToFloat(segment.get(intLayout(byteOrder), wrapAdjustmentEx + index));
    }

    @Override
    public char getChar(
        int index,
        ByteOrder byteOrder)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            return (char) GLOBAL.get(shortLayout(byteOrder), addressOffset + index);
        }
        return (char) segment.get(shortLayout(byteOrder), wrapAdjustmentEx + index);
    }

    // -----------------------------------------------------------------------
    // put — primitives (native byte order)
    // -----------------------------------------------------------------------

    @Override
    public void putLong(
        int index,
        long value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            GLOBAL.set(LONG_LAYOUT, addressOffset + index, value);
        }
        else
        {
            segment.set(LONG_LAYOUT, wrapAdjustmentEx + index, value);
        }
    }

    @Override
    public void putInt(
        int index,
        int value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            GLOBAL.set(INT_LAYOUT, addressOffset + index, value);
        }
        else
        {
            segment.set(INT_LAYOUT, wrapAdjustmentEx + index, value);
        }
    }

    @Override
    public void putShort(
        int index,
        short value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            GLOBAL.set(SHORT_LAYOUT, addressOffset + index, value);
        }
        else
        {
            segment.set(SHORT_LAYOUT, wrapAdjustmentEx + index, value);
        }
    }

    @Override
    public void putByte(
        int index,
        byte value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Byte.BYTES, capacity);
            }
            GLOBAL.set(BYTE_LAYOUT, addressOffset + index, value);
        }
        else
        {
            segment.set(BYTE_LAYOUT, wrapAdjustmentEx + index, value);
        }
    }

    @Override
    public void putDouble(
        int index,
        double value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            GLOBAL.set(LONG_LAYOUT, addressOffset + index, Double.doubleToRawLongBits(value));
        }
        else
        {
            segment.set(LONG_LAYOUT, wrapAdjustmentEx + index, Double.doubleToRawLongBits(value));
        }
    }

    @Override
    public void putFloat(
        int index,
        float value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            GLOBAL.set(INT_LAYOUT, addressOffset + index, Float.floatToRawIntBits(value));
        }
        else
        {
            segment.set(INT_LAYOUT, wrapAdjustmentEx + index, Float.floatToRawIntBits(value));
        }
    }

    @Override
    public void putChar(
        int index,
        char value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            GLOBAL.set(SHORT_LAYOUT, addressOffset + index, (short) value);
        }
        else
        {
            segment.set(SHORT_LAYOUT, wrapAdjustmentEx + index, (short) value);
        }
    }

    // -----------------------------------------------------------------------
    // put — primitives (explicit byte order)
    // -----------------------------------------------------------------------

    @Override
    public void putLong(
        int index,
        long value,
        ByteOrder byteOrder)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            GLOBAL.set(longLayout(byteOrder), addressOffset + index, value);
        }
        else
        {
            segment.set(longLayout(byteOrder), wrapAdjustmentEx + index, value);
        }
    }

    @Override
    public void putInt(
        int index,
        int value,
        ByteOrder byteOrder)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            GLOBAL.set(intLayout(byteOrder), addressOffset + index, value);
        }
        else
        {
            segment.set(intLayout(byteOrder), wrapAdjustmentEx + index, value);
        }
    }

    @Override
    public void putShort(
        int index,
        short value,
        ByteOrder byteOrder)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            GLOBAL.set(shortLayout(byteOrder), addressOffset + index, value);
        }
        else
        {
            segment.set(shortLayout(byteOrder), wrapAdjustmentEx + index, value);
        }
    }

    @Override
    public void putDouble(
        int index,
        double value,
        ByteOrder byteOrder)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            GLOBAL.set(longLayout(byteOrder), addressOffset + index, Double.doubleToRawLongBits(value));
        }
        else
        {
            segment.set(longLayout(byteOrder), wrapAdjustmentEx + index, Double.doubleToRawLongBits(value));
        }
    }

    @Override
    public void putFloat(
        int index,
        float value,
        ByteOrder byteOrder)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            GLOBAL.set(intLayout(byteOrder), addressOffset + index, Float.floatToRawIntBits(value));
        }
        else
        {
            segment.set(intLayout(byteOrder), wrapAdjustmentEx + index, Float.floatToRawIntBits(value));
        }
    }

    @Override
    public void putChar(
        int index,
        char value,
        ByteOrder byteOrder)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            GLOBAL.set(shortLayout(byteOrder), addressOffset + index, (short) value);
        }
        else
        {
            segment.set(shortLayout(byteOrder), wrapAdjustmentEx + index, (short) value);
        }
    }

    // -----------------------------------------------------------------------
    // getBytes / putBytes
    // -----------------------------------------------------------------------

    @Override
    public void getBytes(
        int index,
        byte[] dst)
    {
        getBytes(index, dst, 0, dst.length);
    }

    @Override
    public void getBytes(
        int index,
        byte[] dst,
        int offset,
        int length)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            Objects.checkFromIndexSize(index, length, capacity);
        }

        MemorySegment.copy(segment, BYTE_LAYOUT, wrapAdjustmentEx + index, dst, offset, length);
    }

    @Override
    public void getBytes(
        int index,
        MutableDirectBuffer dstBuffer,
        int dstIndex,
        int length)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            Objects.checkFromIndexSize(index, length, capacity);
        }

        if (dstBuffer instanceof UnsafeBufferEx safe)
        {
            MemorySegment.copy(segment, wrapAdjustmentEx + index, safe.segment, safe.wrapAdjustmentEx + dstIndex, length);
        }
        else
        {
            final byte[] dstArray = dstBuffer.byteArray();
            if (dstArray != null)
            {
                final int adjustment = dstBuffer.wrapAdjustment();
                MemorySegment.copy(segment, BYTE_LAYOUT, wrapAdjustmentEx + index,
                    dstArray, adjustment + dstIndex, length);
            }
            else
            {
                final ByteBuffer dstBb = dstBuffer.byteBuffer();
                if (dstBb != null)
                {
                    final MemorySegment dst = dstBb.isDirect()
                        ? MemorySegment.ofAddress(BufferUtil.address(dstBb)).reinterpret(dstBb.capacity())
                        : MemorySegment.ofArray(BufferUtil.array(dstBb));
                    MemorySegment.copy(segment, wrapAdjustmentEx + index,
                        dst, dstBuffer.wrapAdjustment() + dstIndex, length);
                }
                else
                {
                    for (int i = 0; i < length; i++)
                    {
                        dstBuffer.putByte(dstIndex + i, getByte(index + i));
                    }
                }
            }
        }
    }

    @Override
    public void getBytes(
        int index,
        ByteBuffer dstBuffer,
        int length)
    {
        getBytes(index, dstBuffer, dstBuffer.position(), length);
        dstBuffer.position(dstBuffer.position() + length);
    }

    @Override
    public void getBytes(
        int index,
        ByteBuffer dstBuffer,
        int dstOffset,
        int length)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            Objects.checkFromIndexSize(index, length, capacity);
        }

        final MemorySegment dst = dstBuffer.isDirect()
            ? MemorySegment.ofAddress(BufferUtil.address(dstBuffer)).reinterpret(dstBuffer.capacity())
            : MemorySegment.ofArray(BufferUtil.array(dstBuffer));
        MemorySegment.copy(segment, wrapAdjustmentEx + index, dst, dstOffset, length);
    }

    @Override
    public void getBytes(
        int index,
        MemorySegment dstSegment,
        int dstIndex,
        int length)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            Objects.checkFromIndexSize(index, length, capacity);
        }

        MemorySegment.copy(segment, wrapAdjustmentEx + index, dstSegment, dstIndex, length);
    }

    @Override
    public void putBytes(
        int index,
        byte[] src)
    {
        putBytes(index, src, 0, src.length);
    }

    @Override
    public void putBytes(
        int index,
        byte[] src,
        int offset,
        int length)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            Objects.checkFromIndexSize(index, length, capacity);
        }

        // copy through the clean view so the intrinsified ByteBuffer.put fast path is taken without
        // consulting the wrapped buffer's NIO limit (Agrona scratch state, e.g. dirtied by CRC32)
        if (byteBufferView != null)
        {
            byteBufferView.put(wrapAdjustment + index, src, offset, length);
        }
        else
        {
            MemorySegment.copy(MemorySegment.ofArray(src), BYTE_LAYOUT, offset,
                segment, BYTE_LAYOUT, wrapAdjustmentEx + index, length);
        }
    }

    @Override
    public void putBytes(
        int index,
        ByteBuffer srcBuffer,
        int length)
    {
        putBytes(index, srcBuffer, srcBuffer.position(), length);
        srcBuffer.position(srcBuffer.position() + length);
    }

    @Override
    public void putBytes(
        int index,
        ByteBuffer srcBuffer,
        int srcOffset,
        int length)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            Objects.checkFromIndexSize(index, length, capacity);
        }

        // the destination copies through the clean view; the source is a caller-owned ByteBuffer
        // whose NIO limit must still cover the range for the intrinsified ByteBuffer.put fast path,
        // else copy by capacity so a stale source limit does not reject a valid copy
        if (byteBufferView != null && srcBuffer.limit() >= srcOffset + length)
        {
            byteBufferView.put(wrapAdjustment + index, srcBuffer, srcOffset, length);
        }
        else
        {
            final MemorySegment src = srcBuffer.isDirect()
                ? MemorySegment.ofAddress(BufferUtil.address(srcBuffer)).reinterpret(srcBuffer.capacity())
                : MemorySegment.ofArray(BufferUtil.array(srcBuffer));
            MemorySegment.copy(src, srcOffset, segment, wrapAdjustmentEx + index, length);
        }
    }

    @Override
    public void putBytes(
        int index,
        DirectBufferEx srcBuffer,
        int srcIndex,
        int length)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            Objects.checkFromIndexSize(index, length, capacity);
        }

        final int srcAdjusted = srcBuffer.wrapAdjustment() + srcIndex;
        // both ends copy through their clean views, so the intrinsified ByteBuffer.put fast path is
        // always taken for ByteBuffer-backed buffers without consulting either NIO limit (Agrona
        // scratch state, e.g. dirtied by CRC32.update); else copy by capacity
        final ByteBuffer srcView = srcBuffer instanceof DirectBufferViewEx view ? view.byteBufferView() : null;
        if (byteBufferView != null && srcView != null)
        {
            byteBufferView.put(wrapAdjustment + index, srcView, srcAdjusted, length);
        }
        else
        {
            MemorySegment.copy(srcBuffer.segment(), srcBuffer.wrapAdjustmentEx() + srcIndex,
                segment, wrapAdjustmentEx + index, length);
        }
    }

    @Override
    public void putBytes(
        int index,
        DirectBuffer srcBuffer,
        int srcIndex,
        int length)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            Objects.checkFromIndexSize(index, length, capacity);
        }

        final int srcAdjusted = srcBuffer.wrapAdjustment() + srcIndex;
        // copy through clean views (Agrona treats NIO limit as scratch state); a DirectBufferEx
        // source falls to its capacity-sized segment, an external DirectBuffer to a byte[] view or
        // a byte-wise copy
        final ByteBuffer srcView = srcBuffer instanceof DirectBufferViewEx view ? view.byteBufferView() : null;
        if (byteBufferView != null && srcView != null)
        {
            byteBufferView.put(wrapAdjustment + index, srcView, srcAdjusted, length);
        }
        else if (srcBuffer instanceof DirectBufferEx safe)
        {
            MemorySegment.copy(safe.segment(), safe.wrapAdjustmentEx() + srcIndex,
                segment, wrapAdjustmentEx + index, length);
        }
        else
        {
            final byte[] srcArray = srcBuffer.byteArray();
            if (byteBufferView != null && srcArray != null)
            {
                byteBufferView.put(wrapAdjustment + index, srcArray, srcAdjusted, length);
            }
            else if (srcArray != null)
            {
                MemorySegment.copy(
                    MemorySegment.ofArray(srcArray), BYTE_LAYOUT, srcAdjusted,
                    segment, BYTE_LAYOUT, wrapAdjustmentEx + index, length);
            }
            else
            {
                for (int i = 0; i < length; i++)
                {
                    segment.set(BYTE_LAYOUT, wrapAdjustmentEx + index + i, srcBuffer.getByte(srcIndex + i));
                }
            }
        }
    }

    @Override
    public void putBytes(
        int index,
        MemorySegment srcSegment,
        int srcIndex,
        int length)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            Objects.checkFromIndexSize(index, length, capacity);
        }

        MemorySegment.copy(srcSegment, srcIndex, segment, wrapAdjustmentEx + index, length);
    }

    @Override
    public void setMemory(
        int index,
        int length,
        byte value)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            Objects.checkFromIndexSize(index, length, capacity);
        }

        segment.asSlice(wrapAdjustmentEx + index, length).fill(value);
    }

    // -----------------------------------------------------------------------
    // Atomic — long volatile / ordered / opaque
    // -----------------------------------------------------------------------

    private static UnsupportedOperationException heapAtomicsUnsupported()
    {
        return new UnsupportedOperationException(
            "atomic access requires a native buffer (direct ByteBuffer, mapped file, or native MemorySegment)");
    }

    @Override
    public long getLongVolatile(
        int index)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            final long result;
            if (USE_ALIGNED_ATOMICS)
            {
                result = (long) LONG_HANDLE.getVolatile(GLOBAL, addressOffset + index);
            }
            else
            {
                assert ((addressOffset + index) & 0x7) == 0
                    : "getLongVolatile requires 8-byte aligned address";
                result = GLOBAL.get(LONG_LAYOUT, addressOffset + index);
                VarHandle.acquireFence();
            }
            return result;
        }
        throw heapAtomicsUnsupported();
    }

    @Override
    public void putLongVolatile(
        int index,
        long value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            LONG_HANDLE.setVolatile(GLOBAL, addressOffset + index, value);
        }
        else
        {
            throw heapAtomicsUnsupported();
        }
    }

    @Override
    public void putLongOrdered(
        int index,
        long value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            if (USE_ALIGNED_ATOMICS)
            {
                LONG_HANDLE.setRelease(GLOBAL, addressOffset + index, value);
            }
            else
            {
                assert ((addressOffset + index) & 0x7) == 0
                    : "putLongOrdered requires 8-byte aligned address";
                VarHandle.releaseFence();
                GLOBAL.set(LONG_LAYOUT, addressOffset + index, value);
            }
        }
        else
        {
            throw heapAtomicsUnsupported();
        }
    }

    @Override
    public long addLongOrdered(
        int index,
        long increment)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            final long currentValue = (long) LONG_HANDLE.getAcquire(GLOBAL, addressOffset + index);
            LONG_HANDLE.setRelease(GLOBAL, addressOffset + index, currentValue + increment);
            return currentValue;
        }
        throw heapAtomicsUnsupported();
    }

    @Override
    public boolean compareAndSetLong(
        int index,
        long expectedValue,
        long updateValue)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            return LONG_HANDLE.compareAndSet(GLOBAL, addressOffset + index, expectedValue, updateValue);
        }
        throw heapAtomicsUnsupported();
    }

    @Override
    public long getAndSetLong(
        int index,
        long value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            return (long) LONG_HANDLE.getAndSet(GLOBAL, addressOffset + index, value);
        }
        throw heapAtomicsUnsupported();
    }

    @Override
    public long getAndAddLong(
        int index,
        long delta)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            return (long) LONG_HANDLE.getAndAdd(GLOBAL, addressOffset + index, delta);
        }
        throw heapAtomicsUnsupported();
    }

    // -----------------------------------------------------------------------
    // Atomic — int volatile / ordered / opaque
    // -----------------------------------------------------------------------

    @Override
    public int getIntVolatile(
        int index)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            final int result;
            if (USE_ALIGNED_ATOMICS)
            {
                result = (int) INT_HANDLE.getVolatile(GLOBAL, addressOffset + index);
            }
            else
            {
                assert ((addressOffset + index) & 0x3) == 0
                    : "getIntVolatile requires 4-byte aligned address";
                result = GLOBAL.get(INT_LAYOUT, addressOffset + index);
                VarHandle.acquireFence();
            }
            return result;
        }
        throw heapAtomicsUnsupported();
    }

    @Override
    public void putIntVolatile(
        int index,
        int value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            INT_HANDLE.setVolatile(GLOBAL, addressOffset + index, value);
        }
        else
        {
            throw heapAtomicsUnsupported();
        }
    }

    @Override
    public void putIntOrdered(
        int index,
        int value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            if (USE_ALIGNED_ATOMICS)
            {
                INT_HANDLE.setRelease(GLOBAL, addressOffset + index, value);
            }
            else
            {
                assert ((addressOffset + index) & 0x3) == 0
                    : "putIntOrdered requires 4-byte aligned address";
                VarHandle.releaseFence();
                GLOBAL.set(INT_LAYOUT, addressOffset + index, value);
            }
        }
        else
        {
            throw heapAtomicsUnsupported();
        }
    }

    @Override
    public int addIntOrdered(
        int index,
        int increment)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            final int currentValue = (int) INT_HANDLE.getAcquire(GLOBAL, addressOffset + index);
            INT_HANDLE.setRelease(GLOBAL, addressOffset + index, currentValue + increment);
            return currentValue;
        }
        throw heapAtomicsUnsupported();
    }

    @Override
    public boolean compareAndSetInt(
        int index,
        int expectedValue,
        int updateValue)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            return INT_HANDLE.compareAndSet(GLOBAL, addressOffset + index, expectedValue, updateValue);
        }
        throw heapAtomicsUnsupported();
    }

    @Override
    public int getAndSetInt(
        int index,
        int value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            return (int) INT_HANDLE.getAndSet(GLOBAL, addressOffset + index, value);
        }
        throw heapAtomicsUnsupported();
    }

    @Override
    public int getAndAddInt(
        int index,
        int delta)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            return (int) INT_HANDLE.getAndAdd(GLOBAL, addressOffset + index, delta);
        }
        throw heapAtomicsUnsupported();
    }

    // -----------------------------------------------------------------------
    // Atomic — short / char / byte volatile
    // -----------------------------------------------------------------------

    @Override
    public short getShortVolatile(
        int index)
    {
        // No VarHandle for short on MemorySegment; use plain access
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            return GLOBAL.get(SHORT_LAYOUT, addressOffset + index);
        }
        return segment.get(SHORT_LAYOUT, wrapAdjustmentEx + index);
    }

    @Override
    public void putShortVolatile(
        int index,
        short value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            GLOBAL.set(SHORT_LAYOUT, addressOffset + index, value);
        }
        else
        {
            segment.set(SHORT_LAYOUT, wrapAdjustmentEx + index, value);
        }
    }

    @Override
    public char getCharVolatile(
        int index)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            return (char) GLOBAL.get(SHORT_LAYOUT, addressOffset + index);
        }
        return (char) segment.get(SHORT_LAYOUT, wrapAdjustmentEx + index);
    }

    @Override
    public void putCharVolatile(
        int index,
        char value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            GLOBAL.set(SHORT_LAYOUT, addressOffset + index, (short) value);
        }
        else
        {
            segment.set(SHORT_LAYOUT, wrapAdjustmentEx + index, (short) value);
        }
    }

    @Override
    public byte getByteVolatile(
        int index)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Byte.BYTES, capacity);
            }
            return GLOBAL.get(BYTE_LAYOUT, addressOffset + index);
        }
        return segment.get(BYTE_LAYOUT, wrapAdjustmentEx + index);
    }

    @Override
    public void putByteVolatile(
        int index,
        byte value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Byte.BYTES, capacity);
            }
            GLOBAL.set(BYTE_LAYOUT, addressOffset + index, value);
        }
        else
        {
            segment.set(BYTE_LAYOUT, wrapAdjustmentEx + index, value);
        }
    }

    // -----------------------------------------------------------------------
    // Atomic — acquire / release / opaque (Agrona 2.x additions)
    // -----------------------------------------------------------------------

    @Override
    public long getLongAcquire(
        int index)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            final long result;
            if (USE_ALIGNED_ATOMICS)
            {
                result = (long) LONG_HANDLE.getAcquire(GLOBAL, addressOffset + index);
            }
            else
            {
                assert ((addressOffset + index) & 0x7) == 0
                    : "getLongAcquire requires 8-byte aligned address";
                result = GLOBAL.get(LONG_LAYOUT, addressOffset + index);
                VarHandle.acquireFence();
            }
            return result;
        }
        throw heapAtomicsUnsupported();
    }

    @Override
    public void putLongRelease(
        int index,
        long value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            if (USE_ALIGNED_ATOMICS)
            {
                LONG_HANDLE.setRelease(GLOBAL, addressOffset + index, value);
            }
            else
            {
                assert ((addressOffset + index) & 0x7) == 0
                    : "putLongRelease requires 8-byte aligned address";
                VarHandle.releaseFence();
                GLOBAL.set(LONG_LAYOUT, addressOffset + index, value);
            }
        }
        else
        {
            throw heapAtomicsUnsupported();
        }
    }

    @Override
    public long getLongOpaque(
        int index)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            return (long) LONG_HANDLE.getOpaque(GLOBAL, addressOffset + index);
        }
        throw heapAtomicsUnsupported();
    }

    @Override
    public void putLongOpaque(
        int index,
        long value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            LONG_HANDLE.setOpaque(GLOBAL, addressOffset + index, value);
        }
        else
        {
            throw heapAtomicsUnsupported();
        }
    }

    @Override
    public long addLongRelease(
        int index,
        long increment)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            final long currentValue = (long) LONG_HANDLE.getAcquire(GLOBAL, addressOffset + index);
            LONG_HANDLE.setRelease(GLOBAL, addressOffset + index, currentValue + increment);
            return currentValue;
        }
        throw heapAtomicsUnsupported();
    }

    @Override
    public long addLongOpaque(
        int index,
        long increment)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            final long currentValue = (long) LONG_HANDLE.getOpaque(GLOBAL, addressOffset + index);
            LONG_HANDLE.setOpaque(GLOBAL, addressOffset + index, currentValue + increment);
            return currentValue;
        }
        throw heapAtomicsUnsupported();
    }

    @Override
    public long compareAndExchangeLong(
        int index,
        long expectedValue,
        long updateValue)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            return (long) LONG_HANDLE.compareAndExchange(GLOBAL, addressOffset + index, expectedValue, updateValue);
        }
        throw heapAtomicsUnsupported();
    }

    @Override
    public int getIntAcquire(
        int index)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            final int result;
            if (USE_ALIGNED_ATOMICS)
            {
                result = (int) INT_HANDLE.getAcquire(GLOBAL, addressOffset + index);
            }
            else
            {
                assert ((addressOffset + index) & 0x3) == 0
                    : "getIntAcquire requires 4-byte aligned address";
                result = GLOBAL.get(INT_LAYOUT, addressOffset + index);
                VarHandle.acquireFence();
            }
            return result;
        }
        throw heapAtomicsUnsupported();
    }

    @Override
    public void putIntRelease(
        int index,
        int value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            if (USE_ALIGNED_ATOMICS)
            {
                INT_HANDLE.setRelease(GLOBAL, addressOffset + index, value);
            }
            else
            {
                assert ((addressOffset + index) & 0x3) == 0
                    : "putIntRelease requires 4-byte aligned address";
                VarHandle.releaseFence();
                GLOBAL.set(INT_LAYOUT, addressOffset + index, value);
            }
        }
        else
        {
            throw heapAtomicsUnsupported();
        }
    }

    @Override
    public int getIntOpaque(
        int index)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            return (int) INT_HANDLE.getOpaque(GLOBAL, addressOffset + index);
        }
        throw heapAtomicsUnsupported();
    }

    @Override
    public void putIntOpaque(
        int index,
        int value)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            INT_HANDLE.setOpaque(GLOBAL, addressOffset + index, value);
        }
        else
        {
            throw heapAtomicsUnsupported();
        }
    }

    @Override
    public int addIntRelease(
        int index,
        int increment)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            final int currentValue = (int) INT_HANDLE.getAcquire(GLOBAL, addressOffset + index);
            INT_HANDLE.setRelease(GLOBAL, addressOffset + index, currentValue + increment);
            return currentValue;
        }
        throw heapAtomicsUnsupported();
    }

    @Override
    public int addIntOpaque(
        int index,
        int increment)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            final int currentValue = (int) INT_HANDLE.getOpaque(GLOBAL, addressOffset + index);
            INT_HANDLE.setOpaque(GLOBAL, addressOffset + index, currentValue + increment);
            return currentValue;
        }
        throw heapAtomicsUnsupported();
    }

    @Override
    public int compareAndExchangeInt(
        int index,
        int expectedValue,
        int updateValue)
    {
        if (isNative)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            return (int) INT_HANDLE.compareAndExchange(GLOBAL, addressOffset + index, expectedValue, updateValue);
        }
        throw heapAtomicsUnsupported();
    }

    // -----------------------------------------------------------------------
    // String — ASCII (length-prefixed)
    // -----------------------------------------------------------------------

    @Override
    public String getStringAscii(
        int index)
    {
        final int length = getInt(index);
        return getStringWithoutLengthAscii(index + Integer.BYTES, length);
    }

    @Override
    public String getStringAscii(
        int index,
        ByteOrder byteOrder)
    {
        final int length = getInt(index, byteOrder);
        return getStringWithoutLengthAscii(index + Integer.BYTES, length);
    }

    @Override
    public String getStringAscii(
        int index,
        int length)
    {
        return getStringWithoutLengthAscii(index + Integer.BYTES, length);
    }

    @Override
    public int getStringAscii(
        int index,
        Appendable appendable)
    {
        final int length = getInt(index);
        return getStringWithoutLengthAscii(index + Integer.BYTES, length, appendable);
    }

    @Override
    public int getStringAscii(
        int index,
        Appendable appendable,
        ByteOrder byteOrder)
    {
        final int length = getInt(index, byteOrder);
        return getStringWithoutLengthAscii(index + Integer.BYTES, length, appendable);
    }

    @Override
    public int getStringAscii(
        int index,
        int length,
        Appendable appendable)
    {
        return getStringWithoutLengthAscii(index + Integer.BYTES, length, appendable);
    }

    // -----------------------------------------------------------------------
    // String — ASCII (no length prefix)
    // -----------------------------------------------------------------------

    @Override
    public String getStringWithoutLengthAscii(
        int index,
        int length)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            Objects.checkFromIndexSize(index, length, capacity);
        }

        final byte[] bytes = new byte[length];
        MemorySegment.copy(segment, BYTE_LAYOUT, wrapAdjustmentEx + index,
            MemorySegment.ofArray(bytes), BYTE_LAYOUT, 0, length);
        return new String(bytes, java.nio.charset.StandardCharsets.US_ASCII);
    }

    @Override
    public int getStringWithoutLengthAscii(
        int index,
        int length,
        Appendable appendable)
    {
        try
        {
            for (int i = 0; i < length; i++)
            {
                appendable.append((char) getByte(index + i));
            }
        }
        catch (java.io.IOException ex)
        {
            throw new RuntimeException(ex);
        }
        return length;
    }

    // -----------------------------------------------------------------------
    // String — UTF-8
    // -----------------------------------------------------------------------

    @Override
    public String getStringUtf8(
        int index)
    {
        final int length = getInt(index);
        return getStringWithoutLengthUtf8(index + Integer.BYTES, length);
    }

    @Override
    public String getStringUtf8(
        int index,
        ByteOrder byteOrder)
    {
        final int length = getInt(index, byteOrder);
        return getStringWithoutLengthUtf8(index + Integer.BYTES, length);
    }

    @Override
    public String getStringUtf8(
        int index,
        int length)
    {
        return getStringWithoutLengthUtf8(index + Integer.BYTES, length);
    }

    @Override
    public String getStringWithoutLengthUtf8(
        int index,
        int length)
    {
        if (SHOULD_BOUNDS_CHECK)
        {
            Objects.checkFromIndexSize(index, length, capacity);
        }

        final byte[] bytes = new byte[length];
        MemorySegment.copy(segment, BYTE_LAYOUT, wrapAdjustmentEx + index,
            MemorySegment.ofArray(bytes), BYTE_LAYOUT, 0, length);
        return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
    }

    // -----------------------------------------------------------------------
    // putString — ASCII (length-prefixed)
    // -----------------------------------------------------------------------

    @Override
    public int putStringAscii(
        int index,
        String value)
    {
        final int length = value != null ? value.length() : 0;
        putInt(index, length);
        return Integer.BYTES + putStringWithoutLengthAscii(index + Integer.BYTES, value);
    }

    @Override
    public int putStringAscii(
        int index,
        CharSequence value)
    {
        final int length = value != null ? value.length() : 0;
        putInt(index, length);
        return Integer.BYTES + putStringWithoutLengthAscii(index + Integer.BYTES, value);
    }

    @Override
    public int putStringAscii(
        int index,
        String value,
        ByteOrder byteOrder)
    {
        final int length = value != null ? value.length() : 0;
        putInt(index, length, byteOrder);
        return Integer.BYTES + putStringWithoutLengthAscii(index + Integer.BYTES, value);
    }

    @Override
    public int putStringAscii(
        int index,
        CharSequence value,
        ByteOrder byteOrder)
    {
        final int length = value != null ? value.length() : 0;
        putInt(index, length, byteOrder);
        return Integer.BYTES + putStringWithoutLengthAscii(index + Integer.BYTES, value);
    }

    // -----------------------------------------------------------------------
    // putString — ASCII (no length prefix)
    // -----------------------------------------------------------------------

    @Override
    public int putStringWithoutLengthAscii(
        int index,
        String value)
    {
        if (value == null)
        {
            return 0;
        }
        final int length = value.length();
        for (int i = 0; i < length; i++)
        {
            putByte(index + i, (byte) value.charAt(i));
        }
        return length;
    }

    @Override
    public int putStringWithoutLengthAscii(
        int index,
        CharSequence value)
    {
        if (value == null)
        {
            return 0;
        }
        final int length = value.length();
        for (int i = 0; i < length; i++)
        {
            putByte(index + i, (byte) value.charAt(i));
        }
        return length;
    }

    @Override
    public int putStringWithoutLengthAscii(
        int index,
        String value,
        int valueOffset,
        int length)
    {
        if (value == null)
        {
            return 0;
        }
        for (int i = 0; i < length; i++)
        {
            putByte(index + i, (byte) value.charAt(valueOffset + i));
        }
        return length;
    }

    @Override
    public int putStringWithoutLengthAscii(
        int index,
        CharSequence value,
        int valueOffset,
        int length)
    {
        if (value == null)
        {
            return 0;
        }
        for (int i = 0; i < length; i++)
        {
            putByte(index + i, (byte) value.charAt(valueOffset + i));
        }
        return length;
    }

    // -----------------------------------------------------------------------
    // putString — UTF-8
    // -----------------------------------------------------------------------

    @Override
    public int putStringUtf8(
        int index,
        String value)
    {
        return putStringUtf8(index, value, ByteOrder.nativeOrder(), Integer.MAX_VALUE);
    }

    @Override
    public int putStringUtf8(
        int index,
        String value,
        ByteOrder byteOrder)
    {
        return putStringUtf8(index, value, byteOrder, Integer.MAX_VALUE);
    }

    @Override
    public int putStringUtf8(
        int index,
        String value,
        int maxEncodedLength)
    {
        return putStringUtf8(index, value, ByteOrder.nativeOrder(), maxEncodedLength);
    }

    @Override
    public int putStringUtf8(
        int index,
        String value,
        ByteOrder byteOrder,
        int maxEncodedLength)
    {
        final byte[] bytes = value != null
            ? value.getBytes(java.nio.charset.StandardCharsets.UTF_8)
            : new byte[0];
        final int length = Math.min(bytes.length, maxEncodedLength);

        if (SHOULD_BOUNDS_CHECK)
        {
            Objects.checkFromIndexSize(index, Integer.BYTES + length, capacity);
        }

        segment.set(intLayout(byteOrder), wrapAdjustmentEx + index, length);
        MemorySegment.copy(MemorySegment.ofArray(bytes), BYTE_LAYOUT, 0,
            segment, BYTE_LAYOUT, wrapAdjustmentEx + index + Integer.BYTES, length);
        return Integer.BYTES + length;
    }

    @Override
    public int putStringWithoutLengthUtf8(
        int index,
        CharSequence value,
        int from,
        int to)
    {
        return MutableDirectBufferEx.putUtf8(this, index, value, from, to);
    }

    @Override
    public int putStringWithoutLengthUtf8(
        int index,
        String value)
    {
        final byte[] bytes = value != null
            ? value.getBytes(java.nio.charset.StandardCharsets.UTF_8)
            : new byte[0];

        if (SHOULD_BOUNDS_CHECK)
        {
            Objects.checkFromIndexSize(index, bytes.length, capacity);
        }

        MemorySegment.copy(MemorySegment.ofArray(bytes), BYTE_LAYOUT, 0,
            segment, BYTE_LAYOUT, wrapAdjustmentEx + index, bytes.length);
        return bytes.length;
    }

    // -----------------------------------------------------------------------
    // ASCII int/long parsing and encoding
    // -----------------------------------------------------------------------

    @Override
    public int parseNaturalIntAscii(
        int index,
        int length)
    {
        int result = 0;
        for (int i = 0; i < length; i++)
        {
            final byte b = getByte(index + i);
            result = result * 10 + (b - '0');
        }
        return result;
    }

    @Override
    public long parseNaturalLongAscii(
        int index,
        int length)
    {
        long result = 0;
        for (int i = 0; i < length; i++)
        {
            final byte b = getByte(index + i);
            result = result * 10 + (b - '0');
        }
        return result;
    }

    @Override
    public int parseIntAscii(
        int index,
        int length)
    {
        if (length == 0)
        {
            return 0;
        }
        final boolean negative = getByte(index) == '-';
        final int start = negative ? index + 1 : index;
        final int digits = negative ? length - 1 : length;
        final int value = parseNaturalIntAscii(start, digits);
        return negative ? -value : value;
    }

    @Override
    public long parseLongAscii(
        int index,
        int length)
    {
        if (length == 0)
        {
            return 0;
        }
        final boolean negative = getByte(index) == '-';
        final int start = negative ? index + 1 : index;
        final int digits = negative ? length - 1 : length;
        final long value = parseNaturalLongAscii(start, digits);
        return negative ? -value : value;
    }

    @Override
    public int putIntAscii(
        int index,
        int value)
    {
        return putStringWithoutLengthAscii(index, Integer.toString(value));
    }

    @Override
    public int putNaturalIntAscii(
        int index,
        int value)
    {
        return putStringWithoutLengthAscii(index, Integer.toUnsignedString(value));
    }

    @Override
    public void putNaturalPaddedIntAscii(
        int index,
        int length,
        int value)
    {
        final String str = Integer.toUnsignedString(value);
        final int padding = length - str.length();
        if (padding < 0)
        {
            throw new NumberFormatException(
                String.format("value=%d too large for length=%d", value, length));
        }
        for (int i = 0; i < padding; i++)
        {
            putByte(index + i, (byte) '0');
        }
        putStringWithoutLengthAscii(index + padding, str);
    }

    @Override
    public int putNaturalIntAsciiFromEnd(
        int value,
        int endExclusive)
    {
        int index = endExclusive;
        int remaining = value;
        do
        {
            index--;
            final int digit = remaining % 10;
            remaining = remaining / 10;
            putByte(index, (byte) ('0' + digit));
        }
        while (remaining > 0);
        return index;
    }

    @Override
    public int putNaturalLongAscii(
        int index,
        long value)
    {
        return putStringWithoutLengthAscii(index, Long.toUnsignedString(value));
    }

    @Override
    public int putLongAscii(
        int index,
        long value)
    {
        return putStringWithoutLengthAscii(index, Long.toString(value));
    }

    // -----------------------------------------------------------------------
    // Comparable
    // -----------------------------------------------------------------------

    @Override
    public int compareTo(
        DirectBuffer that)
    {
        final int thisCapacity = this.capacity;
        final int thatCapacity = that.capacity();
        final int limit = Math.min(thisCapacity, thatCapacity);

        for (int i = 0; i < limit; i++)
        {
            final int cmp = Byte.compare(this.getByte(i), that.getByte(i));
            if (cmp != 0)
            {
                return cmp;
            }
        }

        return Integer.compare(thisCapacity, thatCapacity);
    }

    // -----------------------------------------------------------------------
    // Object overrides
    // -----------------------------------------------------------------------

    @Override
    public String toString()
    {
        return "UnsafeBufferEx{capacity=" + capacity + "}";
    }

    @Override
    public boolean equals(
        Object obj)
    {
        if (this == obj)
        {
            return true;
        }
        if (!(obj instanceof DirectBuffer that))
        {
            return false;
        }
        if (this.capacity != that.capacity())
        {
            return false;
        }
        for (int i = 0; i < capacity; i++)
        {
            if (this.getByte(i) != that.getByte(i))
            {
                return false;
            }
        }
        return true;
    }

    @Override
    public int hashCode()
    {
        int result = 1;
        for (int i = 0; i < capacity; i++)
        {
            result = 31 * result + getByte(i);
        }
        return result;
    }

    public Native asNative()
    {
        if (!isNative || byteBuffer == null)
        {
            throw new IllegalStateException(
                "UnsafeBufferEx.asNative requires a direct ByteBuffer-backed buffer");
        }
        return new Native(segment, wrapAdjustment, wrapAdjustmentEx, capacity, byteBuffer);
    }

    public static final class Native implements AtomicBufferEx, DirectBufferViewEx
    {
        private final MemorySegment segment;
        private final long wrapAdjustmentEx;
        private final long addressOffset;
        private final int capacity;
        private final ByteBuffer byteBuffer;
        private final ByteBuffer byteBufferView;

        private Native(
            MemorySegment segment,
            int wrapAdjustment,
            long wrapAdjustmentEx,
            int capacity,
            ByteBuffer byteBuffer)
        {
            assert segment.heapBase().isEmpty()
                : "UnsafeBufferEx.Native requires a native MemorySegment";
            assert byteBuffer != null && byteBuffer.isDirect()
                : "UnsafeBufferEx.Native requires a direct ByteBuffer";
            final MemorySegment window = segment.asSlice(wrapAdjustmentEx - SEGMENT_CANARY, capacity + SEGMENT_CANARY);
            this.addressOffset = window.address() + SEGMENT_CANARY;
            this.segment = GLOBAL_NATIVE_SEGMENT ? GLOBAL : window;
            this.wrapAdjustmentEx = GLOBAL_NATIVE_SEGMENT ? addressOffset : SEGMENT_CANARY;
            this.capacity = capacity;
            this.byteBuffer = wrapAdjustment == 0 ? byteBuffer : byteBuffer.slice(wrapAdjustment, capacity);
            // clean duplicate (position 0, limit capacity) so the ByteBuffer.put bulk-copy fast path
            // is always in bounds without consulting the wrapped buffer's NIO limit (Agrona scratch
            // state, e.g. dirtied by CRC32.update)
            this.byteBufferView = this.byteBuffer.duplicate();
            this.byteBufferView.clear();
        }

        private static UnsupportedOperationException cannotReWrap()
        {
            return new UnsupportedOperationException("UnsafeBufferEx.Native does not support re-wrap");
        }

        // -------------------------------------------------------------------
        // Hot path — final field accessors
        // -------------------------------------------------------------------

        @Override
        public int capacity()
        {
            return capacity;
        }

        @Override
        public long addressOffset()
        {
            return addressOffset;
        }

        @Override
        public ByteBuffer byteBuffer()
        {
            return byteBuffer;
        }

        @Override
        public ByteBuffer byteBufferView()
        {
            return byteBufferView;
        }

        @Override
        public byte[] byteArray()
        {
            return null;
        }

        @Override
        public int wrapAdjustment()
        {
            return 0;
        }

        @Override
        public long wrapAdjustmentEx()
        {
            return wrapAdjustmentEx;
        }

        @Override
        public MemorySegment segment()
        {
            return segment;
        }

        // -------------------------------------------------------------------
        // Hot path — primitive long/int put/get
        // -------------------------------------------------------------------

        @Override
        public void putLong(
            int index,
            long value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            GLOBAL.set(LONG_LAYOUT, addressOffset + index, value);
        }

        @Override
        public long getLong(
            int index)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            return GLOBAL.get(LONG_LAYOUT, addressOffset + index);
        }

        @Override
        public void putInt(
            int index,
            int value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            GLOBAL.set(INT_LAYOUT, addressOffset + index, value);
        }

        @Override
        public int getInt(
            int index)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            return GLOBAL.get(INT_LAYOUT, addressOffset + index);
        }

        // -------------------------------------------------------------------
        // Hot path — ordered / release / acquire / volatile (release-acquire form)
        // -------------------------------------------------------------------

        @Override
        public void putLongOrdered(
            int index,
            long value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            if (USE_ALIGNED_ATOMICS)
            {
                LONG_HANDLE.setRelease(GLOBAL, addressOffset + index, value);
            }
            else
            {
                assert ((addressOffset + index) & 0x7) == 0
                    : "putLongOrdered requires 8-byte aligned address";
                VarHandle.releaseFence();
                GLOBAL.set(LONG_LAYOUT, addressOffset + index, value);
            }
        }

        @Override
        public long getLongVolatile(
            int index)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            final long result;
            if (USE_ALIGNED_ATOMICS)
            {
                result = (long) LONG_HANDLE.getVolatile(GLOBAL, addressOffset + index);
            }
            else
            {
                assert ((addressOffset + index) & 0x7) == 0
                    : "getLongVolatile requires 8-byte aligned address";
                result = GLOBAL.get(LONG_LAYOUT, addressOffset + index);
                VarHandle.acquireFence();
            }
            return result;
        }

        @Override
        public void putIntOrdered(
            int index,
            int value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            if (USE_ALIGNED_ATOMICS)
            {
                INT_HANDLE.setRelease(GLOBAL, addressOffset + index, value);
            }
            else
            {
                assert ((addressOffset + index) & 0x3) == 0
                    : "putIntOrdered requires 4-byte aligned address";
                VarHandle.releaseFence();
                GLOBAL.set(INT_LAYOUT, addressOffset + index, value);
            }
        }

        @Override
        public int getIntVolatile(
            int index)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            final int result;
            if (USE_ALIGNED_ATOMICS)
            {
                result = (int) INT_HANDLE.getVolatile(GLOBAL, addressOffset + index);
            }
            else
            {
                assert ((addressOffset + index) & 0x3) == 0
                    : "getIntVolatile requires 4-byte aligned address";
                result = GLOBAL.get(INT_LAYOUT, addressOffset + index);
                VarHandle.acquireFence();
            }
            return result;
        }

        @Override
        public void putLongRelease(
            int index,
            long value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            if (USE_ALIGNED_ATOMICS)
            {
                LONG_HANDLE.setRelease(GLOBAL, addressOffset + index, value);
            }
            else
            {
                assert ((addressOffset + index) & 0x7) == 0
                    : "putLongRelease requires 8-byte aligned address";
                VarHandle.releaseFence();
                GLOBAL.set(LONG_LAYOUT, addressOffset + index, value);
            }
        }

        @Override
        public long getLongAcquire(
            int index)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            final long result;
            if (USE_ALIGNED_ATOMICS)
            {
                result = (long) LONG_HANDLE.getAcquire(GLOBAL, addressOffset + index);
            }
            else
            {
                assert ((addressOffset + index) & 0x7) == 0
                    : "getLongAcquire requires 8-byte aligned address";
                result = GLOBAL.get(LONG_LAYOUT, addressOffset + index);
                VarHandle.acquireFence();
            }
            return result;
        }

        @Override
        public void putIntRelease(
            int index,
            int value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            if (USE_ALIGNED_ATOMICS)
            {
                INT_HANDLE.setRelease(GLOBAL, addressOffset + index, value);
            }
            else
            {
                assert ((addressOffset + index) & 0x3) == 0
                    : "putIntRelease requires 4-byte aligned address";
                VarHandle.releaseFence();
                GLOBAL.set(INT_LAYOUT, addressOffset + index, value);
            }
        }

        @Override
        public int getIntAcquire(
            int index)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            final int result;
            if (USE_ALIGNED_ATOMICS)
            {
                result = (int) INT_HANDLE.getAcquire(GLOBAL, addressOffset + index);
            }
            else
            {
                assert ((addressOffset + index) & 0x3) == 0
                    : "getIntAcquire requires 4-byte aligned address";
                result = GLOBAL.get(INT_LAYOUT, addressOffset + index);
                VarHandle.acquireFence();
            }
            return result;
        }

        @Override
        public boolean compareAndSetInt(
            int index,
            int expectedValue,
            int updateValue)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            return INT_HANDLE.compareAndSet(GLOBAL, addressOffset + index, expectedValue, updateValue);
        }

        @Override
        public boolean compareAndSetLong(
            int index,
            long expectedValue,
            long updateValue)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            return LONG_HANDLE.compareAndSet(GLOBAL, addressOffset + index, expectedValue, updateValue);
        }

        // -------------------------------------------------------------------
        // Hot path — bulk copy / fill
        // -------------------------------------------------------------------

        @Override
        public void putBytes(
            int index,
            DirectBuffer srcBuffer,
            int srcIndex,
            int length)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, length, capacity);
            }

            final int srcAdjusted = srcBuffer.wrapAdjustment() + srcIndex;
            // copy through clean views (Agrona treats NIO limit as scratch state); a DirectBufferEx
            // source falls to its capacity-sized segment, an external DirectBuffer to a byte[] view
            // or a byte-wise copy
            final ByteBuffer srcView = srcBuffer instanceof DirectBufferViewEx view ? view.byteBufferView() : null;
            if (srcView != null)
            {
                byteBufferView.put(index, srcView, srcAdjusted, length);
            }
            else if (srcBuffer instanceof DirectBufferEx safe)
            {
                MemorySegment.copy(safe.segment(), safe.wrapAdjustmentEx() + srcIndex, segment, wrapAdjustmentEx + index, length);
            }
            else
            {
                final byte[] srcArray = srcBuffer.byteArray();
                if (srcArray != null)
                {
                    byteBufferView.put(index, srcArray, srcAdjusted, length);
                }
                else
                {
                    for (int i = 0; i < length; i++)
                    {
                        segment.set(BYTE_LAYOUT, wrapAdjustmentEx + index + i, srcBuffer.getByte(srcIndex + i));
                    }
                }
            }
        }

        @Override
        public void setMemory(
            int index,
            int length,
            byte value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, length, capacity);
            }

            segment.asSlice(wrapAdjustmentEx + index, length).fill(value);
        }

        // -------------------------------------------------------------------
        // wrap — all overloads unsupported
        // -------------------------------------------------------------------

        @Override
        public void wrap(
            byte[] buffer)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            byte[] buffer,
            int offset,
            int length)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            ByteBuffer buffer)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            ByteBuffer buffer,
            int offset,
            int length)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            DirectBuffer buffer)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            DirectBuffer buffer,
            int offset,
            int length)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            DirectBufferEx buffer)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            DirectBufferEx buffer,
            int offset,
            int length)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            long address,
            int length)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            MemorySegment segment)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            MemorySegment segment,
            int offset,
            int length)
        {
            throw cannotReWrap();
        }

        // -------------------------------------------------------------------
        // Cold path — direct implementations on final fields
        // -------------------------------------------------------------------

        @Override
        public boolean isExpandable()
        {
            return false;
        }

        @Override
        public void checkLimit(
            int limit)
        {
            if (limit > capacity)
            {
                throw new IndexOutOfBoundsException(
                    String.format("limit=%d is beyond capacity=%d", limit, capacity));
            }
        }

        @Override
        public void boundsCheck(
            int index,
            int length)
        {
            Objects.checkFromIndexSize(index, length, capacity);
        }

        @Override
        public void verifyAlignment()
        {
            final long address = addressOffset;
            if (0 != (address & 7))
            {
                throw new IllegalStateException(
                    String.format("AtomicBuffer is not correctly aligned: address=%d", address));
            }
        }

        // get — primitives (native byte order)

        @Override
        public short getShort(
            int index)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            return GLOBAL.get(SHORT_LAYOUT, addressOffset + index);
        }

        @Override
        public byte getByte(
            int index)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Byte.BYTES, capacity);
            }
            return GLOBAL.get(BYTE_LAYOUT, addressOffset + index);
        }

        @Override
        public double getDouble(
            int index)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            return Double.longBitsToDouble(GLOBAL.get(LONG_LAYOUT, addressOffset + index));
        }

        @Override
        public float getFloat(
            int index)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            return Float.intBitsToFloat(GLOBAL.get(INT_LAYOUT, addressOffset + index));
        }

        @Override
        public char getChar(
            int index)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            return (char) GLOBAL.get(SHORT_LAYOUT, addressOffset + index);
        }

        // get — primitives (explicit byte order)

        @Override
        public long getLong(
            int index,
            ByteOrder byteOrder)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            return GLOBAL.get(longLayout(byteOrder), addressOffset + index);
        }

        @Override
        public int getInt(
            int index,
            ByteOrder byteOrder)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            return GLOBAL.get(intLayout(byteOrder), addressOffset + index);
        }

        @Override
        public short getShort(
            int index,
            ByteOrder byteOrder)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            return GLOBAL.get(shortLayout(byteOrder), addressOffset + index);
        }

        @Override
        public double getDouble(
            int index,
            ByteOrder byteOrder)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            return Double.longBitsToDouble(GLOBAL.get(longLayout(byteOrder), addressOffset + index));
        }

        @Override
        public float getFloat(
            int index,
            ByteOrder byteOrder)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            return Float.intBitsToFloat(GLOBAL.get(intLayout(byteOrder), addressOffset + index));
        }

        @Override
        public char getChar(
            int index,
            ByteOrder byteOrder)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            return (char) GLOBAL.get(shortLayout(byteOrder), addressOffset + index);
        }

        // put — primitives (native byte order)

        @Override
        public void putShort(
            int index,
            short value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            GLOBAL.set(SHORT_LAYOUT, addressOffset + index, value);
        }

        @Override
        public void putByte(
            int index,
            byte value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Byte.BYTES, capacity);
            }
            GLOBAL.set(BYTE_LAYOUT, addressOffset + index, value);
        }

        @Override
        public void putDouble(
            int index,
            double value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            GLOBAL.set(LONG_LAYOUT, addressOffset + index, Double.doubleToRawLongBits(value));
        }

        @Override
        public void putFloat(
            int index,
            float value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            GLOBAL.set(INT_LAYOUT, addressOffset + index, Float.floatToRawIntBits(value));
        }

        @Override
        public void putChar(
            int index,
            char value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            GLOBAL.set(SHORT_LAYOUT, addressOffset + index, (short) value);
        }

        // put — primitives (explicit byte order)

        @Override
        public void putLong(
            int index,
            long value,
            ByteOrder byteOrder)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            GLOBAL.set(longLayout(byteOrder), addressOffset + index, value);
        }

        @Override
        public void putInt(
            int index,
            int value,
            ByteOrder byteOrder)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            GLOBAL.set(intLayout(byteOrder), addressOffset + index, value);
        }

        @Override
        public void putShort(
            int index,
            short value,
            ByteOrder byteOrder)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            GLOBAL.set(shortLayout(byteOrder), addressOffset + index, value);
        }

        @Override
        public void putDouble(
            int index,
            double value,
            ByteOrder byteOrder)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            GLOBAL.set(longLayout(byteOrder), addressOffset + index, Double.doubleToRawLongBits(value));
        }

        @Override
        public void putFloat(
            int index,
            float value,
            ByteOrder byteOrder)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            GLOBAL.set(intLayout(byteOrder), addressOffset + index, Float.floatToRawIntBits(value));
        }

        @Override
        public void putChar(
            int index,
            char value,
            ByteOrder byteOrder)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            GLOBAL.set(shortLayout(byteOrder), addressOffset + index, (short) value);
        }

        // getBytes / putBytes

        @Override
        public void getBytes(
            int index,
            byte[] dst)
        {
            getBytes(index, dst, 0, dst.length);
        }

        @Override
        public void getBytes(
            int index,
            byte[] dst,
            int offset,
            int length)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, length, capacity);
            }

            MemorySegment.copy(segment, BYTE_LAYOUT, wrapAdjustmentEx + index, dst, offset, length);
        }

        @Override
        public void getBytes(
            int index,
            MutableDirectBuffer dstBuffer,
            int dstIndex,
            int length)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, length, capacity);
            }

            if (dstBuffer instanceof UnsafeBufferEx safe)
            {
                MemorySegment.copy(segment, wrapAdjustmentEx + index, safe.segment, safe.wrapAdjustmentEx + dstIndex, length);
            }
            else
            {
                final byte[] dstArray = dstBuffer.byteArray();
                if (dstArray != null)
                {
                    final int adjustment = dstBuffer.wrapAdjustment();
                    MemorySegment.copy(segment, BYTE_LAYOUT, wrapAdjustmentEx + index,
                        dstArray, adjustment + dstIndex, length);
                }
                else
                {
                    final ByteBuffer dstBb = dstBuffer.byteBuffer();
                    if (dstBb != null)
                    {
                        final MemorySegment dst = dstBb.isDirect()
                            ? MemorySegment.ofAddress(BufferUtil.address(dstBb)).reinterpret(dstBb.capacity())
                            : MemorySegment.ofArray(BufferUtil.array(dstBb));
                        MemorySegment.copy(segment, wrapAdjustmentEx + index,
                            dst, dstBuffer.wrapAdjustment() + dstIndex, length);
                    }
                    else
                    {
                        for (int i = 0; i < length; i++)
                        {
                            dstBuffer.putByte(dstIndex + i, getByte(index + i));
                        }
                    }
                }
            }
        }

        @Override
        public void getBytes(
            int index,
            ByteBuffer dstBuffer,
            int length)
        {
            getBytes(index, dstBuffer, dstBuffer.position(), length);
            dstBuffer.position(dstBuffer.position() + length);
        }

        @Override
        public void getBytes(
            int index,
            ByteBuffer dstBuffer,
            int dstOffset,
            int length)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, length, capacity);
            }

            final MemorySegment dst = dstBuffer.isDirect()
                ? MemorySegment.ofAddress(BufferUtil.address(dstBuffer)).reinterpret(dstBuffer.capacity())
                : MemorySegment.ofArray(BufferUtil.array(dstBuffer));
            MemorySegment.copy(segment, wrapAdjustmentEx + index, dst, dstOffset, length);
        }

        @Override
        public void getBytes(
            int index,
            MemorySegment dstSegment,
            int dstIndex,
            int length)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, length, capacity);
            }

            MemorySegment.copy(segment, wrapAdjustmentEx + index, dstSegment, dstIndex, length);
        }

        @Override
        public void putBytes(
            int index,
            byte[] src)
        {
            putBytes(index, src, 0, src.length);
        }

        @Override
        public void putBytes(
            int index,
            byte[] src,
            int offset,
            int length)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, length, capacity);
            }

            // copy through the clean view so the intrinsified ByteBuffer.put fast path is taken
            // without consulting the wrapped buffer's NIO limit (Agrona scratch state)
            byteBufferView.put(index, src, offset, length);
        }

        @Override
        public void putBytes(
            int index,
            ByteBuffer srcBuffer,
            int length)
        {
            putBytes(index, srcBuffer, srcBuffer.position(), length);
            srcBuffer.position(srcBuffer.position() + length);
        }

        @Override
        public void putBytes(
            int index,
            ByteBuffer srcBuffer,
            int srcOffset,
            int length)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, length, capacity);
            }

            // the destination copies through the clean view; the source is a caller-owned ByteBuffer
            // whose NIO limit must still cover the range for the intrinsified ByteBuffer.put fast
            // path, else copy by capacity so a stale source limit does not reject a valid copy
            if (srcBuffer.limit() >= srcOffset + length)
            {
                byteBufferView.put(index, srcBuffer, srcOffset, length);
            }
            else
            {
                final MemorySegment src = srcBuffer.isDirect()
                    ? MemorySegment.ofAddress(BufferUtil.address(srcBuffer)).reinterpret(srcBuffer.capacity())
                    : MemorySegment.ofArray(BufferUtil.array(srcBuffer));
                MemorySegment.copy(src, srcOffset, segment, wrapAdjustmentEx + index, length);
            }
        }

        @Override
        public void putBytes(
            int index,
            DirectBufferEx srcBuffer,
            int srcIndex,
            int length)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, length, capacity);
            }

            final int srcAdjusted = srcBuffer.wrapAdjustment() + srcIndex;
            // both ends copy through their clean views, so the intrinsified ByteBuffer.put fast path
            // is always taken for ByteBuffer-backed buffers without consulting either NIO limit
            // (Agrona scratch state, e.g. dirtied by CRC32.update); else copy by capacity
            final ByteBuffer srcView = srcBuffer instanceof DirectBufferViewEx view ? view.byteBufferView() : null;
            if (srcView != null)
            {
                byteBufferView.put(index, srcView, srcAdjusted, length);
            }
            else
            {
                MemorySegment.copy(srcBuffer.segment(), srcBuffer.wrapAdjustmentEx() + srcIndex,
                    segment, wrapAdjustmentEx + index, length);
            }
        }

        @Override
        public void putBytes(
            int index,
            MemorySegment srcSegment,
            int srcIndex,
            int length)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, length, capacity);
            }

            MemorySegment.copy(srcSegment, srcIndex, segment, wrapAdjustmentEx + index, length);
        }

        // Atomic — long volatile / ordered / opaque (cold-path remainder)

        @Override
        public void putLongVolatile(
            int index,
            long value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            LONG_HANDLE.setVolatile(GLOBAL, addressOffset + index, value);
        }

        @Override
        public long addLongOrdered(
            int index,
            long increment)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            final long currentValue = (long) LONG_HANDLE.getAcquire(GLOBAL, addressOffset + index);
            LONG_HANDLE.setRelease(GLOBAL, addressOffset + index, currentValue + increment);
            return currentValue;
        }

        @Override
        public long getAndSetLong(
            int index,
            long value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            return (long) LONG_HANDLE.getAndSet(GLOBAL, addressOffset + index, value);
        }

        @Override
        public long getAndAddLong(
            int index,
            long delta)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            return (long) LONG_HANDLE.getAndAdd(GLOBAL, addressOffset + index, delta);
        }

        @Override
        public long getLongOpaque(
            int index)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            return (long) LONG_HANDLE.getOpaque(GLOBAL, addressOffset + index);
        }

        @Override
        public void putLongOpaque(
            int index,
            long value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            LONG_HANDLE.setOpaque(GLOBAL, addressOffset + index, value);
        }

        @Override
        public long addLongRelease(
            int index,
            long increment)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            final long currentValue = (long) LONG_HANDLE.getAcquire(GLOBAL, addressOffset + index);
            LONG_HANDLE.setRelease(GLOBAL, addressOffset + index, currentValue + increment);
            return currentValue;
        }

        @Override
        public long addLongOpaque(
            int index,
            long increment)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            final long currentValue = (long) LONG_HANDLE.getOpaque(GLOBAL, addressOffset + index);
            LONG_HANDLE.setOpaque(GLOBAL, addressOffset + index, currentValue + increment);
            return currentValue;
        }

        @Override
        public long compareAndExchangeLong(
            int index,
            long expectedValue,
            long updateValue)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Long.BYTES, capacity);
            }
            return (long) LONG_HANDLE.compareAndExchange(GLOBAL, addressOffset + index, expectedValue, updateValue);
        }

        // Atomic — int volatile / ordered / opaque (cold-path remainder)

        @Override
        public void putIntVolatile(
            int index,
            int value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            INT_HANDLE.setVolatile(GLOBAL, addressOffset + index, value);
        }

        @Override
        public int addIntOrdered(
            int index,
            int increment)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            final int currentValue = (int) INT_HANDLE.getAcquire(GLOBAL, addressOffset + index);
            INT_HANDLE.setRelease(GLOBAL, addressOffset + index, currentValue + increment);
            return currentValue;
        }

        @Override
        public int getAndSetInt(
            int index,
            int value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            return (int) INT_HANDLE.getAndSet(GLOBAL, addressOffset + index, value);
        }

        @Override
        public int getAndAddInt(
            int index,
            int delta)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            return (int) INT_HANDLE.getAndAdd(GLOBAL, addressOffset + index, delta);
        }

        @Override
        public int getIntOpaque(
            int index)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            return (int) INT_HANDLE.getOpaque(GLOBAL, addressOffset + index);
        }

        @Override
        public void putIntOpaque(
            int index,
            int value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            INT_HANDLE.setOpaque(GLOBAL, addressOffset + index, value);
        }

        @Override
        public int addIntRelease(
            int index,
            int increment)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            final int currentValue = (int) INT_HANDLE.getAcquire(GLOBAL, addressOffset + index);
            INT_HANDLE.setRelease(GLOBAL, addressOffset + index, currentValue + increment);
            return currentValue;
        }

        @Override
        public int addIntOpaque(
            int index,
            int increment)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            final int currentValue = (int) INT_HANDLE.getOpaque(GLOBAL, addressOffset + index);
            INT_HANDLE.setOpaque(GLOBAL, addressOffset + index, currentValue + increment);
            return currentValue;
        }

        @Override
        public int compareAndExchangeInt(
            int index,
            int expectedValue,
            int updateValue)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES, capacity);
            }
            return (int) INT_HANDLE.compareAndExchange(GLOBAL, addressOffset + index, expectedValue, updateValue);
        }

        // Atomic — short / char / byte volatile

        @Override
        public short getShortVolatile(
            int index)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            return GLOBAL.get(SHORT_LAYOUT, addressOffset + index);
        }

        @Override
        public void putShortVolatile(
            int index,
            short value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            GLOBAL.set(SHORT_LAYOUT, addressOffset + index, value);
        }

        @Override
        public char getCharVolatile(
            int index)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            return (char) GLOBAL.get(SHORT_LAYOUT, addressOffset + index);
        }

        @Override
        public void putCharVolatile(
            int index,
            char value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Short.BYTES, capacity);
            }
            GLOBAL.set(SHORT_LAYOUT, addressOffset + index, (short) value);
        }

        @Override
        public byte getByteVolatile(
            int index)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Byte.BYTES, capacity);
            }
            return GLOBAL.get(BYTE_LAYOUT, addressOffset + index);
        }

        @Override
        public void putByteVolatile(
            int index,
            byte value)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Byte.BYTES, capacity);
            }
            GLOBAL.set(BYTE_LAYOUT, addressOffset + index, value);
        }

        // String — ASCII (length-prefixed)

        @Override
        public String getStringAscii(
            int index)
        {
            final int length = getInt(index);
            return getStringWithoutLengthAscii(index + Integer.BYTES, length);
        }

        @Override
        public String getStringAscii(
            int index,
            ByteOrder byteOrder)
        {
            final int length = getInt(index, byteOrder);
            return getStringWithoutLengthAscii(index + Integer.BYTES, length);
        }

        @Override
        public String getStringAscii(
            int index,
            int length)
        {
            return getStringWithoutLengthAscii(index + Integer.BYTES, length);
        }

        @Override
        public int getStringAscii(
            int index,
            Appendable appendable)
        {
            final int length = getInt(index);
            return getStringWithoutLengthAscii(index + Integer.BYTES, length, appendable);
        }

        @Override
        public int getStringAscii(
            int index,
            Appendable appendable,
            ByteOrder byteOrder)
        {
            final int length = getInt(index, byteOrder);
            return getStringWithoutLengthAscii(index + Integer.BYTES, length, appendable);
        }

        @Override
        public int getStringAscii(
            int index,
            int length,
            Appendable appendable)
        {
            return getStringWithoutLengthAscii(index + Integer.BYTES, length, appendable);
        }

        // String — ASCII (no length prefix)

        @Override
        public String getStringWithoutLengthAscii(
            int index,
            int length)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, length, capacity);
            }

            final byte[] bytes = new byte[length];
            MemorySegment.copy(segment, BYTE_LAYOUT, wrapAdjustmentEx + index,
                MemorySegment.ofArray(bytes), BYTE_LAYOUT, 0, length);
            return new String(bytes, java.nio.charset.StandardCharsets.US_ASCII);
        }

        @Override
        public int getStringWithoutLengthAscii(
            int index,
            int length,
            Appendable appendable)
        {
            try
            {
                for (int i = 0; i < length; i++)
                {
                    appendable.append((char) getByte(index + i));
                }
            }
            catch (java.io.IOException ex)
            {
                throw new RuntimeException(ex);
            }
            return length;
        }

        // String — UTF-8

        @Override
        public String getStringUtf8(
            int index)
        {
            final int length = getInt(index);
            return getStringWithoutLengthUtf8(index + Integer.BYTES, length);
        }

        @Override
        public String getStringUtf8(
            int index,
            ByteOrder byteOrder)
        {
            final int length = getInt(index, byteOrder);
            return getStringWithoutLengthUtf8(index + Integer.BYTES, length);
        }

        @Override
        public String getStringUtf8(
            int index,
            int length)
        {
            return getStringWithoutLengthUtf8(index + Integer.BYTES, length);
        }

        @Override
        public String getStringWithoutLengthUtf8(
            int index,
            int length)
        {
            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, length, capacity);
            }

            final byte[] bytes = new byte[length];
            MemorySegment.copy(segment, BYTE_LAYOUT, wrapAdjustmentEx + index,
                MemorySegment.ofArray(bytes), BYTE_LAYOUT, 0, length);
            return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
        }

        // putString — ASCII (length-prefixed)

        @Override
        public int putStringAscii(
            int index,
            String value)
        {
            final int length = value != null ? value.length() : 0;
            putInt(index, length);
            return Integer.BYTES + putStringWithoutLengthAscii(index + Integer.BYTES, value);
        }

        @Override
        public int putStringAscii(
            int index,
            CharSequence value)
        {
            final int length = value != null ? value.length() : 0;
            putInt(index, length);
            return Integer.BYTES + putStringWithoutLengthAscii(index + Integer.BYTES, value);
        }

        @Override
        public int putStringAscii(
            int index,
            String value,
            ByteOrder byteOrder)
        {
            final int length = value != null ? value.length() : 0;
            putInt(index, length, byteOrder);
            return Integer.BYTES + putStringWithoutLengthAscii(index + Integer.BYTES, value);
        }

        @Override
        public int putStringAscii(
            int index,
            CharSequence value,
            ByteOrder byteOrder)
        {
            final int length = value != null ? value.length() : 0;
            putInt(index, length, byteOrder);
            return Integer.BYTES + putStringWithoutLengthAscii(index + Integer.BYTES, value);
        }

        // putString — ASCII (no length prefix)

        @Override
        public int putStringWithoutLengthAscii(
            int index,
            String value)
        {
            if (value == null)
            {
                return 0;
            }
            final int length = value.length();
            for (int i = 0; i < length; i++)
            {
                putByte(index + i, (byte) value.charAt(i));
            }
            return length;
        }

        @Override
        public int putStringWithoutLengthAscii(
            int index,
            CharSequence value)
        {
            if (value == null)
            {
                return 0;
            }
            final int length = value.length();
            for (int i = 0; i < length; i++)
            {
                putByte(index + i, (byte) value.charAt(i));
            }
            return length;
        }

        @Override
        public int putStringWithoutLengthAscii(
            int index,
            String value,
            int valueOffset,
            int length)
        {
            if (value == null)
            {
                return 0;
            }
            for (int i = 0; i < length; i++)
            {
                putByte(index + i, (byte) value.charAt(valueOffset + i));
            }
            return length;
        }

        @Override
        public int putStringWithoutLengthAscii(
            int index,
            CharSequence value,
            int valueOffset,
            int length)
        {
            if (value == null)
            {
                return 0;
            }
            for (int i = 0; i < length; i++)
            {
                putByte(index + i, (byte) value.charAt(valueOffset + i));
            }
            return length;
        }

        // putString — UTF-8

        @Override
        public int putStringUtf8(
            int index,
            String value)
        {
            return putStringUtf8(index, value, ByteOrder.nativeOrder(), Integer.MAX_VALUE);
        }

        @Override
        public int putStringUtf8(
            int index,
            String value,
            ByteOrder byteOrder)
        {
            return putStringUtf8(index, value, byteOrder, Integer.MAX_VALUE);
        }

        @Override
        public int putStringUtf8(
            int index,
            String value,
            int maxEncodedLength)
        {
            return putStringUtf8(index, value, ByteOrder.nativeOrder(), maxEncodedLength);
        }

        @Override
        public int putStringUtf8(
            int index,
            String value,
            ByteOrder byteOrder,
            int maxEncodedLength)
        {
            final byte[] bytes = value != null
                ? value.getBytes(java.nio.charset.StandardCharsets.UTF_8)
                : new byte[0];
            final int length = Math.min(bytes.length, maxEncodedLength);

            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, Integer.BYTES + length, capacity);
            }

            segment.set(intLayout(byteOrder), wrapAdjustmentEx + index, length);
            MemorySegment.copy(MemorySegment.ofArray(bytes), BYTE_LAYOUT, 0,
                segment, BYTE_LAYOUT, wrapAdjustmentEx + index + Integer.BYTES, length);
            return Integer.BYTES + length;
        }

        @Override
        public int putStringWithoutLengthUtf8(
            int index,
            CharSequence value,
            int from,
            int to)
        {
            return MutableDirectBufferEx.putUtf8(this, index, value, from, to);
        }

        @Override
        public int putStringWithoutLengthUtf8(
            int index,
            String value)
        {
            final byte[] bytes = value != null
                ? value.getBytes(java.nio.charset.StandardCharsets.UTF_8)
                : new byte[0];

            if (SHOULD_BOUNDS_CHECK)
            {
                Objects.checkFromIndexSize(index, bytes.length, capacity);
            }

            MemorySegment.copy(MemorySegment.ofArray(bytes), BYTE_LAYOUT, 0,
                segment, BYTE_LAYOUT, wrapAdjustmentEx + index, bytes.length);
            return bytes.length;
        }

        // ASCII int/long parsing and encoding

        @Override
        public int parseNaturalIntAscii(
            int index,
            int length)
        {
            int result = 0;
            for (int i = 0; i < length; i++)
            {
                final byte b = getByte(index + i);
                result = result * 10 + (b - '0');
            }
            return result;
        }

        @Override
        public long parseNaturalLongAscii(
            int index,
            int length)
        {
            long result = 0;
            for (int i = 0; i < length; i++)
            {
                final byte b = getByte(index + i);
                result = result * 10 + (b - '0');
            }
            return result;
        }

        @Override
        public int parseIntAscii(
            int index,
            int length)
        {
            if (length == 0)
            {
                return 0;
            }
            final boolean negative = getByte(index) == '-';
            final int start = negative ? index + 1 : index;
            final int digits = negative ? length - 1 : length;
            final int value = parseNaturalIntAscii(start, digits);
            return negative ? -value : value;
        }

        @Override
        public long parseLongAscii(
            int index,
            int length)
        {
            if (length == 0)
            {
                return 0;
            }
            final boolean negative = getByte(index) == '-';
            final int start = negative ? index + 1 : index;
            final int digits = negative ? length - 1 : length;
            final long value = parseNaturalLongAscii(start, digits);
            return negative ? -value : value;
        }

        @Override
        public int putIntAscii(
            int index,
            int value)
        {
            return putStringWithoutLengthAscii(index, Integer.toString(value));
        }

        @Override
        public int putNaturalIntAscii(
            int index,
            int value)
        {
            return putStringWithoutLengthAscii(index, Integer.toUnsignedString(value));
        }

        @Override
        public void putNaturalPaddedIntAscii(
            int index,
            int length,
            int value)
        {
            final String str = Integer.toUnsignedString(value);
            final int padding = length - str.length();
            if (padding < 0)
            {
                throw new NumberFormatException(
                    String.format("value=%d too large for length=%d", value, length));
            }
            for (int i = 0; i < padding; i++)
            {
                putByte(index + i, (byte) '0');
            }
            putStringWithoutLengthAscii(index + padding, str);
        }

        @Override
        public int putNaturalIntAsciiFromEnd(
            int value,
            int endExclusive)
        {
            int index = endExclusive;
            int remaining = value;
            do
            {
                index--;
                final int digit = remaining % 10;
                remaining = remaining / 10;
                putByte(index, (byte) ('0' + digit));
            }
            while (remaining > 0);
            return index;
        }

        @Override
        public int putNaturalLongAscii(
            int index,
            long value)
        {
            return putStringWithoutLengthAscii(index, Long.toUnsignedString(value));
        }

        @Override
        public int putLongAscii(
            int index,
            long value)
        {
            return putStringWithoutLengthAscii(index, Long.toString(value));
        }

        // Comparable

        @Override
        public int compareTo(
            DirectBuffer that)
        {
            final int thisCapacity = this.capacity;
            final int thatCapacity = that.capacity();
            final int limit = Math.min(thisCapacity, thatCapacity);

            for (int i = 0; i < limit; i++)
            {
                final int cmp = Byte.compare(this.getByte(i), that.getByte(i));
                if (cmp != 0)
                {
                    return cmp;
                }
            }

            return Integer.compare(thisCapacity, thatCapacity);
        }

        // Object overrides

        @Override
        public String toString()
        {
            return "UnsafeBufferEx.Native{capacity=" + capacity + "}";
        }

        @Override
        public boolean equals(
            Object obj)
        {
            if (this == obj)
            {
                return true;
            }
            if (!(obj instanceof DirectBuffer that))
            {
                return false;
            }
            if (this.capacity != that.capacity())
            {
                return false;
            }
            boolean equal = true;
            for (int i = 0; i < capacity; i++)
            {
                if (this.getByte(i) != that.getByte(i))
                {
                    equal = false;
                    break;
                }
            }
            return equal;
        }

        @Override
        public int hashCode()
        {
            int result = 1;
            for (int i = 0; i < capacity; i++)
            {
                result = 31 * result + getByte(i);
            }
            return result;
        }

        // -------------------------------------------------------------------
        // Self-check:
        //   @Override method count: 115
        //     - 6 hot-path final field accessors
        //     - 4 hot-path primitive long/int put/get
        //     - 10 hot-path ordered/release/acquire/volatile + CAS
        //     - 2 hot-path bulk copy/fill (putBytes(DirectBuffer,...), setMemory)
        //     - 11 wrap() overloads (all throw)
        //     - 4 cold-path housekeeping (isExpandable, checkLimit, boundsCheck, verifyAlignment)
        //     - 5 get-primitive native-order (short, byte, double, float, char)
        //     - 6 get-primitive byte-order (long, int, short, double, float, char)
        //     - 5 put-primitive native-order (short, byte, double, float, char)
        //     - 6 put-primitive byte-order (long, int, short, double, float, char)
        //     - 12 getBytes/putBytes overloads (excluding the hot-path putBytes already counted)
        //     - 9 long volatile/ordered/opaque/CAS remainder
        //     - 9 int volatile/ordered/opaque/CAS remainder
        //     - 6 short/char/byte volatile
        //     - 6 getStringAscii (length-prefixed)
        //     - 2 getStringWithoutLengthAscii
        //     - 4 getStringUtf8
        //     - 4 putStringAscii (length-prefixed)
        //     - 4 putStringWithoutLengthAscii
        //     - 5 putStringUtf8
        //     - 11 ASCII int/long parsing and encoding
        //     - 1 compareTo
        //     - 3 Object overrides (toString, equals, hashCode)
        // All cold-path methods are implemented directly against Native's
        // final fields (segment, addressOffset, capacity, byteBuffer) and
        // outer-class static finals/helpers (GLOBAL, LONG_LAYOUT, INT_LAYOUT,
        // SHORT_LAYOUT, BYTE_LAYOUT, LONG_HANDLE, INT_HANDLE,
        // SHOULD_BOUNDS_CHECK, USE_ALIGNED_ATOMICS, longLayout(),
        // intLayout(), shortLayout()).
        // No method falls back to a shared UnsafeBufferEx instance.
        // No method is left as UnsupportedOperationException beyond the
        // 11 wrap() overloads (re-wrap is intentionally disallowed).
        // -------------------------------------------------------------------
    }

    public static final class ReadOnly implements DirectBufferEx
    {
        private final UnsafeBufferEx delegate;

        private ReadOnly(
            UnsafeBufferEx delegate)
        {
            this.delegate = delegate;
        }

        private static UnsupportedOperationException cannotReWrap()
        {
            return new UnsupportedOperationException("UnsafeBufferEx.ReadOnly does not support re-wrap");
        }

        @Override
        public int capacity()
        {
            return delegate.capacity();
        }

        @Override
        public long addressOffset()
        {
            return delegate.addressOffset();
        }

        @Override
        public byte[] byteArray()
        {
            return delegate.byteArray();
        }

        @Override
        public ByteBuffer byteBuffer()
        {
            return delegate.byteBuffer();
        }

        @Override
        public int wrapAdjustment()
        {
            return delegate.wrapAdjustment();
        }

        @Override
        public long wrapAdjustmentEx()
        {
            return delegate.wrapAdjustmentEx();
        }

        @Override
        public MemorySegment segment()
        {
            return delegate.segment();
        }

        @Override
        public void checkLimit(
            int limit)
        {
            delegate.checkLimit(limit);
        }

        @Override
        public void boundsCheck(
            int index,
            int length)
        {
            delegate.boundsCheck(index, length);
        }

        @Override
        public long getLong(
            int index,
            ByteOrder byteOrder)
        {
            return delegate.getLong(index, byteOrder);
        }

        @Override
        public long getLong(
            int index)
        {
            return delegate.getLong(index);
        }

        @Override
        public int getInt(
            int index,
            ByteOrder byteOrder)
        {
            return delegate.getInt(index, byteOrder);
        }

        @Override
        public int getInt(
            int index)
        {
            return delegate.getInt(index);
        }

        @Override
        public double getDouble(
            int index,
            ByteOrder byteOrder)
        {
            return delegate.getDouble(index, byteOrder);
        }

        @Override
        public double getDouble(
            int index)
        {
            return delegate.getDouble(index);
        }

        @Override
        public float getFloat(
            int index,
            ByteOrder byteOrder)
        {
            return delegate.getFloat(index, byteOrder);
        }

        @Override
        public float getFloat(
            int index)
        {
            return delegate.getFloat(index);
        }

        @Override
        public short getShort(
            int index,
            ByteOrder byteOrder)
        {
            return delegate.getShort(index, byteOrder);
        }

        @Override
        public short getShort(
            int index)
        {
            return delegate.getShort(index);
        }

        @Override
        public char getChar(
            int index,
            ByteOrder byteOrder)
        {
            return delegate.getChar(index, byteOrder);
        }

        @Override
        public char getChar(
            int index)
        {
            return delegate.getChar(index);
        }

        @Override
        public byte getByte(
            int index)
        {
            return delegate.getByte(index);
        }

        @Override
        public int parseNaturalIntAscii(
            int index,
            int length)
        {
            return delegate.parseNaturalIntAscii(index, length);
        }

        @Override
        public long parseNaturalLongAscii(
            int index,
            int length)
        {
            return delegate.parseNaturalLongAscii(index, length);
        }

        @Override
        public int parseIntAscii(
            int index,
            int length)
        {
            return delegate.parseIntAscii(index, length);
        }

        @Override
        public long parseLongAscii(
            int index,
            int length)
        {
            return delegate.parseLongAscii(index, length);
        }

        @Override
        public void getBytes(
            int index,
            byte[] dst)
        {
            delegate.getBytes(index, dst);
        }

        @Override
        public void getBytes(
            int index,
            byte[] dst,
            int offset,
            int length)
        {
            delegate.getBytes(index, dst, offset, length);
        }

        @Override
        public void getBytes(
            int index,
            MutableDirectBuffer dstBuffer,
            int dstIndex,
            int length)
        {
            delegate.getBytes(index, dstBuffer, dstIndex, length);
        }

        @Override
        public void getBytes(
            int index,
            ByteBuffer dstBuffer,
            int length)
        {
            delegate.getBytes(index, dstBuffer, length);
        }

        @Override
        public void getBytes(
            int index,
            ByteBuffer dstBuffer,
            int dstOffset,
            int length)
        {
            delegate.getBytes(index, dstBuffer, dstOffset, length);
        }

        @Override
        public void getBytes(
            int index,
            MemorySegment dstSegment,
            int dstIndex,
            int length)
        {
            delegate.getBytes(index, dstSegment, dstIndex, length);
        }

        @Override
        public String getStringAscii(
            int index)
        {
            return delegate.getStringAscii(index);
        }

        @Override
        public int getStringAscii(
            int index,
            Appendable appendable)
        {
            return delegate.getStringAscii(index, appendable);
        }

        @Override
        public String getStringAscii(
            int index,
            ByteOrder byteOrder)
        {
            return delegate.getStringAscii(index, byteOrder);
        }

        @Override
        public int getStringAscii(
            int index,
            Appendable appendable,
            ByteOrder byteOrder)
        {
            return delegate.getStringAscii(index, appendable, byteOrder);
        }

        @Override
        public String getStringAscii(
            int index,
            int length)
        {
            return delegate.getStringAscii(index, length);
        }

        @Override
        public int getStringAscii(
            int index,
            int length,
            Appendable appendable)
        {
            return delegate.getStringAscii(index, length, appendable);
        }

        @Override
        public String getStringWithoutLengthAscii(
            int index,
            int length)
        {
            return delegate.getStringWithoutLengthAscii(index, length);
        }

        @Override
        public int getStringWithoutLengthAscii(
            int index,
            int length,
            Appendable appendable)
        {
            return delegate.getStringWithoutLengthAscii(index, length, appendable);
        }

        @Override
        public String getStringUtf8(
            int index)
        {
            return delegate.getStringUtf8(index);
        }

        @Override
        public String getStringUtf8(
            int index,
            ByteOrder byteOrder)
        {
            return delegate.getStringUtf8(index, byteOrder);
        }

        @Override
        public String getStringUtf8(
            int index,
            int length)
        {
            return delegate.getStringUtf8(index, length);
        }

        @Override
        public String getStringWithoutLengthUtf8(
            int index,
            int length)
        {
            return delegate.getStringWithoutLengthUtf8(index, length);
        }

        @Override
        public int compareTo(
            DirectBuffer that)
        {
            return delegate.compareTo(that);
        }

        @Override
        public void wrap(
            byte[] buffer)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            byte[] buffer,
            int offset,
            int length)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            ByteBuffer buffer)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            ByteBuffer buffer,
            int offset,
            int length)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            DirectBuffer buffer)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            DirectBuffer buffer,
            int offset,
            int length)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            long address,
            int length)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            DirectBufferEx buffer)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            DirectBufferEx buffer,
            int offset,
            int length)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            MemorySegment segment)
        {
            throw cannotReWrap();
        }

        @Override
        public void wrap(
            MemorySegment segment,
            int offset,
            int length)
        {
            throw cannotReWrap();
        }

        @Override
        public boolean equals(
            Object obj)
        {
            return obj instanceof ReadOnly that ? delegate.equals(that.delegate) : delegate.equals(obj);
        }

        @Override
        public int hashCode()
        {
            return delegate.hashCode();
        }

        @Override
        public String toString()
        {
            return delegate.toString();
        }
    }
}
