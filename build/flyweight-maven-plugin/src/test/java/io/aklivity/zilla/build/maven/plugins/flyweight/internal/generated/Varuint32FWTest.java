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
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.Varuint32FW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;


public class Varuint32FWTest
{
    private final MutableDirectBufferEx buffer;
    {
        UnsafeBufferEx unsafe = new UnsafeBufferEx(allocateDirect(100));
        unsafe.setMemory(0, unsafe.capacity(), (byte) 0xab);
        buffer = unsafe;
    }
    private final MutableDirectBufferEx expected;
    {
        UnsafeBufferEx unsafe = new UnsafeBufferEx(allocateDirect(100));
        unsafe.setMemory(0, unsafe.capacity(), (byte) 0xab);
        expected = unsafe;
    }

    private final Varuint32FW.Builder varuint32RW = new Varuint32FW.Builder();
    private final Varuint32FW varuint32RO = new Varuint32FW();

    @Test
    public void shouldNotTryWrapZeroLengthBuffer() throws Exception
    {
        assertNull(varuint32RO.tryWrap(buffer,  10,  10));
    }

    @Test(expected = IndexOutOfBoundsException.class)
    public void shouldNotWrapZeroLengthBuffer() throws Exception
    {
        varuint32RO.wrap(buffer,  10,  10);
    }

    @Test
    public void shouldNotTryWrapIncompleteValue() throws Exception
    {
        // Set up buffer so it will give index out of bounds if the implementation attempts to compute
        // the varint value without respecting maxLimit
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[2]);
        buffer.putByte(0, (byte) 0x81);
        buffer.putByte(1, (byte) 0x81);
        assertNull(varuint32RO.tryWrap(buffer, 0, buffer.capacity()));
    }

    @Test(expected = IndexOutOfBoundsException.class)
    public void shouldNotWrapIncompleteValue() throws Exception
    {
        // Set up buffer so it will overflow if the implementation attempts to compute
        // the varint value without respecting maxLimit
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[2]);
        buffer.putByte(0, (byte) 0x81);
        buffer.putByte(1, (byte) 0x81);
        varuint32RO.wrap(buffer, 0, 1);
    }

    @Test(expected = IllegalArgumentException.class)
    public void shouldNotWrapValueWith33bits() throws Exception
    {
        buffer.putByte(50, (byte) 0xFF);
        buffer.putByte(51, (byte) 0xFF);
        buffer.putByte(52, (byte) 0xFF);
        buffer.putByte(53, (byte) 0xFF);
        buffer.putByte(54, (byte) 0x80);
        varuint32RO.wrap(buffer,  50,  buffer.capacity());
        assertEquals(Integer.MAX_VALUE, varuint32RO.value());
    }

    @Test
    public void shouldTryWrap() throws Exception
    {
        // Actual value is 128
        buffer.putByte(50, (byte) 0x80);
        buffer.putByte(51, (byte) 0x01);
        Varuint32FW result = varuint32RO.tryWrap(buffer, 50, 52);
        assertEquals(128, result.value());
    }

    @Test
    public void shouldWrap() throws Exception
    {
        // Actual value is 128
        buffer.putByte(50, (byte) 0x80);
        buffer.putByte(51, (byte) 0x01);
        Varuint32FW result = varuint32RO.wrap(buffer, 50, 52);
        assertEquals(128, result.value());
    }

    @Test
    public void shouldReadOneByteValue() throws Exception
    {
        // Actual value is 24 = 0x18
        // Encoded value is 24 = 0x18
        int offset = 13;
        buffer.putByte(offset,  (byte) 0x18);
        assertEquals(offset + 1, varuint32RO.wrap(buffer,  offset,  21).limit());
        assertEquals(24, varuint32RO.value());
    }

    @Test
    public void shouldReadTwoByteValue() throws Exception
    {
        // Actual value is 16383
        // Encoded value is 32767 = 0x7FFF
        buffer.putByte(50, (byte) 0xFF);
        buffer.putByte(51, (byte) 0x7F);
        assertEquals(52, varuint32RO.wrap(buffer,  50,  buffer.capacity()).limit());
        assertEquals(16383, varuint32RO.value());
    }

    @Test
    public void shouldReadMaximumValue() throws Exception
    {
        // Actual value is 268435455 = 0x0FFFFFFF (31 bits set)
        // Encoded value is 217483647 = 0x7FFFFFFF
        buffer.putByte(50, (byte) 0xFF);
        buffer.putByte(51, (byte) 0xFF);
        buffer.putByte(52, (byte) 0xFF);
        buffer.putByte(53, (byte) 0x7F);
        assertEquals(54, varuint32RO.wrap(buffer,  50,  buffer.capacity()).limit());
        assertEquals(268435455, varuint32RO.value());
    }

    @Test
    public void shouldReadMinimumValue() throws Exception
    {
        // Actual value is 0 = 0x00
        // Encoded value is 0x00
        buffer.putByte(50, (byte) 0x00);
        varuint32RO.wrap(buffer,  50,  buffer.capacity());
        assertEquals(0, varuint32RO.value());
    }

    @Test
    public void shouldSetMaximumValue() throws Exception
    {
        // Actual value is 268435455 = 0x0FFFFFFF (31 bits set)
        // Encoded value is 217483647 = 0x7FFFFFFF
        expected.putByte(50, (byte) 0xFF);
        expected.putByte(51, (byte) 0xFF);
        expected.putByte(52, (byte) 0xFF);
        expected.putByte(53, (byte) 0x7F);
        varuint32RW.wrap(buffer,  50,  buffer.capacity())
            .set(268435455)
            .build();
        assertEquals(expected.byteBuffer(), buffer.byteBuffer());
    }

    @Test
    public void shouldSetMinimumValue() throws Exception
    {
        // Actual value is 0 = 0x00
        // Encoded value is 0x00
        expected.putByte(50, (byte) 0x00);
        varuint32RW.wrap(buffer,  50,  buffer.capacity())
            .set(0)
            .build();
        assertEquals(expected.byteBuffer(), buffer.byteBuffer());
    }

    @Test
    public void shouldSetOneByteValue() throws Exception
    {
        expected.putByte(10, (byte) 0x01);
        varuint32RW.wrap(buffer, 10, 21)
            .set(1)
            .build();
        assertEquals(expected.byteBuffer(), buffer.byteBuffer());
    }

    @Test
    public void shouldSetTwoByteValue() throws Exception
    {
        // Actual value is 16383
        // Encoded value is 32767 = 0x7FFF
        expected.putByte(0, (byte) 0xFF);
        expected.putByte(1, (byte) 0x7F);
        varuint32RW.wrap(buffer, 0, buffer.capacity())
            .set(16383)
            .build();
        assertEquals(expected.byteBuffer(), buffer.byteBuffer());
    }

    @Test
    public void shouldReportAsString() throws Exception
    {
        // Actual value is 268435455 = 0x0FFFFFFF (31 bits set)
        // Encoded value is 217483647 = 0x7FFFFFFF
        buffer.putByte(50, (byte) 0xFF);
        buffer.putByte(51, (byte) 0xFF);
        buffer.putByte(52, (byte) 0xFF);
        buffer.putByte(53, (byte) 0x7F);
        varuint32RO.wrap(buffer,  50,  buffer.capacity());
        assertEquals(Integer.toString(268435455), varuint32RO.toString());
    }

    @Test(expected = IndexOutOfBoundsException.class)
    public void shouldNotBuildWithZeroLengthBuffer() throws Exception
    {
        expected.putByte(10, (byte) 0x18);
        varuint32RW.wrap(buffer, 10, 10);
    }

    @Test(expected = IndexOutOfBoundsException.class)
    public void shouldNotSetValueWithInsufficientSpace() throws Exception
    {
        expected.putByte(10, (byte) 0x18);
        varuint32RW.wrap(buffer, 10, 11)
            .set(268435455);
    }

    @Test
    public void shouldNotWriteBeyondMaxLimitWhenSetValueDoesNotFit() throws Exception
    {
        Varuint32FW.Builder builder = varuint32RW.wrap(buffer, 10, 12);

        try
        {
            builder.set(268435455);
            fail("Exception not thrown");
        }
        catch (IndexOutOfBoundsException ex)
        {
            assertUntouched(10, 13);
        }
    }

    @Test
    public void shouldNotWriteBeyondMaxLimitWhenSetPaddedValueDoesNotFit() throws Exception
    {
        Varuint32FW.Builder builder = varuint32RW.wrap(buffer, 10, 12);

        try
        {
            builder.set(1, 2);
            fail("Exception not thrown");
        }
        catch (IndexOutOfBoundsException ex)
        {
            assertUntouched(10, 13);
        }
    }

    @Test
    public void shouldSetValueThatFitsExactly() throws Exception
    {
        int limit = varuint32RW.wrap(buffer, 10, 12).set(128).build().limit();

        assertEquals(12, limit);
        assertEquals(128, varuint32RO.wrap(buffer, 10, limit).value());
        assertUntouched(12, 13);
    }

    @Test
    public void shouldSetPaddedValueThatFitsExactly() throws Exception
    {
        int limit = varuint32RW.wrap(buffer, 10, 13).set(1, 2).build().limit();

        assertEquals(13, limit);
        assertEquals(1, varuint32RO.wrap(buffer, 10, limit).value());
        assertUntouched(13, 14);
    }

    private void assertUntouched(
        int fromIndex,
        int toIndex)
    {
        for (int index = fromIndex; index < toIndex; index++)
        {
            assertEquals("index " + index, (byte) 0xab, buffer.getByte(index));
        }
    }

    @Test
    public void shouldSizeofEachEncodedWidth() throws Exception
    {
        assertEquals(1, Varuint32FW.sizeof(0));
        assertEquals(1, Varuint32FW.sizeof(0x7f));
        assertEquals(2, Varuint32FW.sizeof(0x80));
        assertEquals(2, Varuint32FW.sizeof(0x3fff));
        assertEquals(3, Varuint32FW.sizeof(0x4000));
        assertEquals(3, Varuint32FW.sizeof(0x1fffff));
        assertEquals(4, Varuint32FW.sizeof(0x200000));
        assertEquals(4, Varuint32FW.sizeof(0x0fffffff));
        assertEquals(5, Varuint32FW.sizeof(0x10000000));
        assertEquals(5, Varuint32FW.sizeof(Integer.MAX_VALUE));
    }

    @Test
    public void shouldSizeofMatchBuilderAtEveryBitBoundary() throws Exception
    {
        for (int shift = 0; shift < Integer.SIZE - 1; shift++)
        {
            for (int value : new int[] {(1 << shift) - 1, 1 << shift, (1 << shift) + 1})
            {
                final int written = varuint32RW.wrap(buffer, 0, buffer.capacity()).set(value).build().sizeof();
                assertEquals("value " + value, written, Varuint32FW.sizeof(value));
            }
        }
        final int written = varuint32RW.wrap(buffer, 0, buffer.capacity()).set(Integer.MAX_VALUE).build().sizeof();
        assertEquals(written, Varuint32FW.sizeof(Integer.MAX_VALUE));
    }

    @Test(expected = IllegalArgumentException.class)
    public void shouldNotSizeofNegativeValue() throws Exception
    {
        Varuint32FW.sizeof(-1);
    }
}
