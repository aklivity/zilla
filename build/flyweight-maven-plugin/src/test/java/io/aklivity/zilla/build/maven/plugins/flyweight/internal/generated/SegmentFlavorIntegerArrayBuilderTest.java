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
package io.aklivity.zilla.build.maven.plugins.flyweight.internal.generated;

import static java.nio.ByteBuffer.allocateDirect;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.Random;
import java.util.Set;

import org.junit.Test;

import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * The segment flavor appends 8, 16, 32 and 64-bit integer array items, fixed and variable length, native and
 * network order, through the segment, never through the buffer accessor, and writes the same bytes as the buffer flavor.
 */
public class SegmentFlavorIntegerArrayBuilderTest
{
    private static final Set<String> PUTTERS =
        Set.of("putByte", "putChar", "putShort", "putInt", "putLong", "putFloat", "putDouble", "putBytes");

    @Test
    public void shouldAppendFixedIntegerArrayItemsThroughSegment()
    {
        final Random random = new Random(71L);

        for (int round = 0; round < 100; round++)
        {
            final int unsigned8 = random.nextInt(256);
            final int[] unsigned16 = {random.nextInt(0x1_0000), random.nextInt(0x1_0000)};
            final long[] unsigned32 = {random.nextInt() & 0xffff_ffffL, random.nextInt() & 0xffff_ffffL,
                random.nextInt() & 0xffff_ffffL, random.nextInt() & 0xffff_ffffL};
            final byte signed8 = (byte) random.nextInt();
            final short[] signed16 = {(short) random.nextInt(), (short) random.nextInt()};
            final int[] signed32 = {random.nextInt(), random.nextInt(), random.nextInt(), random.nextInt()};
            final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[256]);
            final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(288), 16, 256);

            final int expectedLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types
                .inner.IntegerFixedArraysFW.Builder().wrap(expected, 0, expected.capacity())
                .appendUint8Array(unsigned8)
                .appendUint16Array(unsigned16[0]).appendUint16Array(unsigned16[1])
                .appendUint24Array(1).appendUint24Array(2).appendUint24Array(3)
                .appendUint32Array(unsigned32[0]).appendUint32Array(unsigned32[1])
                .appendUint32Array(unsigned32[2]).appendUint32Array(unsigned32[3])
                .appendUint64Array(1L).appendUint64Array(2L).appendUint64Array(3L).appendUint64Array(4L)
                .appendUint64Array(5L).appendUint64Array(6L).appendUint64Array(7L).appendUint64Array(8L)
                .anchor("anchor")
                .appendInt8Array(signed8)
                .appendInt16Array(signed16[0]).appendInt16Array(signed16[1])
                .appendInt24Array(-1).appendInt24Array(0).appendInt24Array(1)
                .appendInt32Array(signed32[0]).appendInt32Array(signed32[1])
                .appendInt32Array(signed32[2]).appendInt32Array(signed32[3])
                .appendInt64Array(-1L).appendInt64Array(-2L).appendInt64Array(-3L).appendInt64Array(-4L)
                .appendInt64Array(-5L).appendInt64Array(-6L).appendInt64Array(-7L).appendInt64Array(-8L)
                .build().limit();
            final int actualLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment
                .inner.IntegerFixedArraysFW.Builder().wrap(withoutPutters(actual), 0, actual.capacity())
                .appendUint8Array(unsigned8)
                .appendUint16Array(unsigned16[0]).appendUint16Array(unsigned16[1])
                .appendUint24Array(1).appendUint24Array(2).appendUint24Array(3)
                .appendUint32Array(unsigned32[0]).appendUint32Array(unsigned32[1])
                .appendUint32Array(unsigned32[2]).appendUint32Array(unsigned32[3])
                .appendUint64Array(1L).appendUint64Array(2L).appendUint64Array(3L).appendUint64Array(4L)
                .appendUint64Array(5L).appendUint64Array(6L).appendUint64Array(7L).appendUint64Array(8L)
                .anchor("anchor")
                .appendInt8Array(signed8)
                .appendInt16Array(signed16[0]).appendInt16Array(signed16[1])
                .appendInt24Array(-1).appendInt24Array(0).appendInt24Array(1)
                .appendInt32Array(signed32[0]).appendInt32Array(signed32[1])
                .appendInt32Array(signed32[2]).appendInt32Array(signed32[3])
                .appendInt64Array(-1L).appendInt64Array(-2L).appendInt64Array(-3L).appendInt64Array(-4L)
                .appendInt64Array(-5L).appendInt64Array(-6L).appendInt64Array(-7L).appendInt64Array(-8L)
                .build().limit();

            assertSameBytes("fixed native round " + round, expected, expectedLimit, actual, actualLimit);
        }
    }

    @Test
    public void shouldAppendVariableIntegerArrayItemsThroughSegment()
    {
        final Random random = new Random(73L);

        for (int round = 0; round < 100; round++)
        {
            final long unsigned64 = random.nextLong() & Long.MAX_VALUE;
            final short signed16 = (short) random.nextInt();
            final int[] sized = {random.nextInt(), random.nextInt(), random.nextInt()};
            final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[256]);
            final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(288), 16, 256);

            final int expectedLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types
                .inner.IntegerVariableArraysFW.Builder().wrap(expected, 0, expected.capacity())
                .appendUnsigned64Array(unsigned64)
                .appendSigned16Array(signed16)
                .appendSigned24Array(-5)
                .appendArrayWithInt8Size(sized[0])
                .appendArrayWithInt16Size(sized[1])
                .appendArrayWithInt24Size(sized[2])
                .build().limit();
            final int actualLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment
                .inner.IntegerVariableArraysFW.Builder().wrap(withoutPutters(actual), 0, actual.capacity())
                .appendUnsigned64Array(unsigned64)
                .appendSigned16Array(signed16)
                .appendSigned24Array(-5)
                .appendArrayWithInt8Size(sized[0])
                .appendArrayWithInt16Size(sized[1])
                .appendArrayWithInt24Size(sized[2])
                .build().limit();

            assertSameBytes("variable native round " + round, expected, expectedLimit, actual, actualLimit);
        }
    }

    @Test
    public void shouldAppendNetworkOrderIntegerArrayItemsThroughSegment()
    {
        final Random random = new Random(79L);

        for (int round = 0; round < 100; round++)
        {
            final short[] signed16 = {(short) random.nextInt(), (short) random.nextInt()};
            final int[] unsigned16 = {random.nextInt(0x1_0000), random.nextInt(0x1_0000)};
            final int[] signed32 = {random.nextInt(), random.nextInt()};
            final long[] unsigned32 = {random.nextInt() & 0xffff_ffffL, random.nextInt() & 0xffff_ffffL};
            final long[] signed64 = {random.nextLong(), random.nextLong()};
            final long[] unsigned64 = {random.nextLong() & Long.MAX_VALUE, random.nextLong() & Long.MAX_VALUE};
            final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[128]);
            final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(160), 16, 128);

            final int expectedLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types
                .networkOrder.IntegerArraysFW.Builder().wrap(expected, 0, expected.capacity())
                .appendSigned16Array(signed16[0]).appendSigned16Array(signed16[1])
                .appendUnsigned16Array(unsigned16[0]).appendUnsigned16Array(unsigned16[1])
                .appendSigned32Array(signed32[0]).appendSigned32Array(signed32[1])
                .appendUnsigned32Array(unsigned32[0]).appendUnsigned32Array(unsigned32[1])
                .appendSigned64Array(signed64[0]).appendSigned64Array(signed64[1])
                .appendUnsigned64Array(unsigned64[0]).appendUnsigned64Array(unsigned64[1])
                .build().limit();
            final int actualLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment
                .networkOrder.IntegerArraysFW.Builder().wrap(withoutPutters(actual), 0, actual.capacity())
                .appendSigned16Array(signed16[0]).appendSigned16Array(signed16[1])
                .appendUnsigned16Array(unsigned16[0]).appendUnsigned16Array(unsigned16[1])
                .appendSigned32Array(signed32[0]).appendSigned32Array(signed32[1])
                .appendUnsigned32Array(unsigned32[0]).appendUnsigned32Array(unsigned32[1])
                .appendSigned64Array(signed64[0]).appendSigned64Array(signed64[1])
                .appendUnsigned64Array(unsigned64[0]).appendUnsigned64Array(unsigned64[1])
                .build().limit();

            assertSameBytes("fixed network round " + round, expected, expectedLimit, actual, actualLimit);
        }
    }

    @Test
    public void shouldAppendNetworkOrderVariableIntegerArrayItemsThroughSegment()
    {
        final Random random = new Random(83L);

        for (int round = 0; round < 100; round++)
        {
            final short signed16 = (short) random.nextInt();
            final long unsigned32 = random.nextInt() & 0xffff_ffffL;
            final long signed64 = random.nextLong();
            final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[128]);
            final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(160), 16, 128);

            final int expectedLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types
                .networkOrder.IntegerVariableArraysFW.Builder().wrap(expected, 0, expected.capacity())
                .appendSigned16Array(signed16)
                .appendUnsigned32Array(unsigned32)
                .appendSigned64Array(signed64)
                .build().limit();
            final int actualLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment
                .networkOrder.IntegerVariableArraysFW.Builder().wrap(withoutPutters(actual), 0, actual.capacity())
                .appendSigned16Array(signed16)
                .appendUnsigned32Array(unsigned32)
                .appendSigned64Array(signed64)
                .build().limit();

            assertSameBytes("variable network round " + round, expected, expectedLimit, actual, actualLimit);
        }
    }

    private static void assertSameBytes(
        String message,
        UnsafeBufferEx expected,
        int expectedLimit,
        UnsafeBufferEx actual,
        int actualLimit)
    {
        assertEquals(message + " limit", expectedLimit, actualLimit);

        final byte[] expectedBytes = new byte[expectedLimit];
        final byte[] actualBytes = new byte[actualLimit];
        expected.getBytes(0, expectedBytes);
        actual.getBytes(0, actualBytes);
        assertArrayEquals(message, expectedBytes, actualBytes);
    }

    private static MutableDirectBufferEx withoutPutters(
        MutableDirectBufferEx delegate)
    {
        return (MutableDirectBufferEx) Proxy.newProxyInstance(
            SegmentFlavorIntegerArrayBuilderTest.class.getClassLoader(),
            new Class<?>[] {MutableDirectBufferEx.class},
            (proxy, method, args) ->
            {
                if (PUTTERS.contains(method.getName()))
                {
                    throw new AssertionError("wrote through the buffer accessor " + method.getName());
                }

                try
                {
                    return method.invoke(delegate, args);
                }
                catch (InvocationTargetException ex)
                {
                    throw ex.getCause();
                }
            });
    }
}
