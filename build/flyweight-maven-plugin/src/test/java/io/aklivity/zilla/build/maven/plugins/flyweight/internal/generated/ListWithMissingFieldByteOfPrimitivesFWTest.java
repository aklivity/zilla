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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.ListWithMissingFieldByteOfPrimitivesFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class ListWithMissingFieldByteOfPrimitivesFWTest
{
    private static final byte MISSING_FIELD_BYTE = 0x40;

    private final MutableDirectBufferEx buffer;
    {
        UnsafeBufferEx unsafe = new UnsafeBufferEx(allocateDirect(100));
        unsafe.setMemory(0, unsafe.capacity(), (byte) 0xab);
        buffer = unsafe;
    }
    private final ListWithMissingFieldByteOfPrimitivesFW.Builder listRW = new ListWithMissingFieldByteOfPrimitivesFW.Builder();
    private final ListWithMissingFieldByteOfPrimitivesFW listRO = new ListWithMissingFieldByteOfPrimitivesFW();

    @Test
    public void shouldBuildAndReadAllFields()
    {
        int limit = listRW.wrap(buffer, 10, buffer.capacity())
            .field0(0xFEDC)
            .field1(0xFEDCBA98L)
            .field2(0x1234)
            .build()
            .limit();

        assertEquals(10 + 2 * Integer.BYTES + Short.BYTES + Integer.BYTES + Short.BYTES, limit);
        assertEquals(0xFEDC, buffer.getShort(10 + 2 * Integer.BYTES) & 0xFFFF);

        assertSame(listRO, listRO.wrap(buffer, 10, limit));
        assertEquals(limit, listRO.limit());
        assertEquals(3, listRO.fieldCount());
        assertEquals(0xFEDC, listRO.field0());
        assertTrue(listRO.hasField1());
        assertEquals(0xFEDCBA98L, listRO.field1());
        assertTrue(listRO.hasField2());
        assertEquals(0x1234, listRO.field2());
    }

    @Test
    public void shouldBuildWithMissingFieldByteForSkippedOptionalField()
    {
        int limit = listRW.wrap(buffer, 10, buffer.capacity())
            .field0(0x1234)
            .field2(0xFEDC)
            .build()
            .limit();

        assertEquals(MISSING_FIELD_BYTE, buffer.getByte(10 + 2 * Integer.BYTES + Short.BYTES));
        assertEquals(10 + 2 * Integer.BYTES + Short.BYTES + Byte.BYTES + Short.BYTES, limit);

        assertSame(listRO, listRO.wrap(buffer, 10, limit));
        assertEquals(3, listRO.fieldCount());
        assertEquals(0x1234, listRO.field0());
        assertFalse(listRO.hasField1());
        assertTrue(listRO.hasField2());
        assertEquals(0xFEDC, listRO.field2());
    }

    @Test
    public void shouldBuildWithoutTrailingOptionalFields()
    {
        int limit = listRW.wrap(buffer, 10, buffer.capacity())
            .field0(0x1234)
            .build()
            .limit();

        assertSame(listRO, listRO.wrap(buffer, 10, limit));
        assertEquals(1, listRO.fieldCount());
        assertEquals(0x1234, listRO.field0());
        assertFalse(listRO.hasField1());
        assertFalse(listRO.hasField2());
    }

    @Test
    public void shouldTryWrap()
    {
        int limit = listRW.wrap(buffer, 10, buffer.capacity())
            .field0(0x1234)
            .field1(0xFEDCBA98L)
            .build()
            .limit();

        assertSame(listRO, listRO.tryWrap(buffer, 10, limit));
        assertEquals(0x1234, listRO.field0());
        assertEquals(0xFEDCBA98L, listRO.field1());
        assertFalse(listRO.hasField2());
    }

    @Test
    public void shouldNotTryWrapWhenLengthInsufficient()
    {
        int limit = listRW.wrap(buffer, 10, buffer.capacity())
            .field0(0x1234)
            .field1(0xFEDCBA98L)
            .field2(0xFEDC)
            .build()
            .limit();

        for (int maxLimit = 10; maxLimit < limit; maxLimit++)
        {
            assertNull(listRO.tryWrap(buffer, 10, maxLimit));
        }
    }

    @Test
    public void shouldNotWriteMissingFieldByteBeyondMaxLimit()
    {
        int maxLimit = 10 + 2 * Integer.BYTES + Short.BYTES;

        try
        {
            listRW.wrap(buffer, 10, maxLimit)
                .field0(0x1234)
                .field2(0x1234);
            fail("Exception not thrown");
        }
        catch (IndexOutOfBoundsException ex)
        {
            assertEquals((byte) 0xab, buffer.getByte(maxLimit));
        }
    }

    @Test(expected = AssertionError.class)
    public void shouldFailWhenFieldIsSetOutOfOrder()
    {
        listRW.wrap(buffer, 10, buffer.capacity())
            .field0(0x1234)
            .field2(0x1234)
            .field1(0x1234L);
    }

    @Test(expected = AssertionError.class)
    public void shouldFailWhenRequiredFieldIsNotSet()
    {
        listRW.wrap(buffer, 10, buffer.capacity())
            .field1(0x1234L);
    }

    @Test(expected = AssertionError.class)
    public void shouldFailWhenOptionalValueCannotBeToldFromMissingFieldByte()
    {
        listRW.wrap(buffer, 10, buffer.capacity())
            .field0(0x1234)
            .field1(MISSING_FIELD_BYTE);
    }

    @Test(expected = AssertionError.class)
    public void shouldFailToReadSkippedOptionalField()
    {
        int limit = listRW.wrap(buffer, 10, buffer.capacity())
            .field0(0x1234)
            .field2(0xFEDC)
            .build()
            .limit();

        listRO.wrap(buffer, 10, limit).field1();
    }
}
