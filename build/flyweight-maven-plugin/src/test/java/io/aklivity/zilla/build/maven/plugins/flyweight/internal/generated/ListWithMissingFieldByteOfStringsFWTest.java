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

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.ListWithMissingFieldByteOfStringsFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class ListWithMissingFieldByteOfStringsFWTest
{
    private static final byte MISSING_FIELD_BYTE = 0x40;

    private final MutableDirectBufferEx buffer;
    {
        UnsafeBufferEx unsafe = new UnsafeBufferEx(allocateDirect(100));
        unsafe.setMemory(0, unsafe.capacity(), (byte) 0xab);
        buffer = unsafe;
    }
    private final ListWithMissingFieldByteOfStringsFW.Builder listRW = new ListWithMissingFieldByteOfStringsFW.Builder();
    private final ListWithMissingFieldByteOfStringsFW listRO = new ListWithMissingFieldByteOfStringsFW();

    @Test
    public void shouldBuildAndReadAllFields()
    {
        int limit = listRW.wrap(buffer, 10, buffer.capacity())
            .field0("string0")
            .field1("string1")
            .field2("string2")
            .build()
            .limit();

        assertSame(listRO, listRO.wrap(buffer, 10, limit));
        assertEquals(limit, listRO.limit());
        assertEquals(3, listRO.fieldCount());
        assertEquals("string0", listRO.field0().asString());
        assertTrue(listRO.hasField1());
        assertEquals("string1", listRO.field1().asString());
        assertTrue(listRO.hasField2());
        assertEquals("string2", listRO.field2().asString());
    }

    @Test
    public void shouldBuildWithMissingFieldByteForSkippedOptionalField()
    {
        int limit = listRW.wrap(buffer, 10, buffer.capacity())
            .field0("string0")
            .field2("string2")
            .build()
            .limit();

        int offsetField1 = 10 + 2 * Integer.BYTES + Byte.BYTES + "string0".length();
        assertEquals(MISSING_FIELD_BYTE, buffer.getByte(offsetField1));
        assertEquals(10 + 2 * Integer.BYTES + 2 * Byte.BYTES + "string0".length() + Byte.BYTES + "string2".length(), limit);

        assertSame(listRO, listRO.wrap(buffer, 10, limit));
        assertEquals(3, listRO.fieldCount());
        assertEquals("string0", listRO.field0().asString());
        assertFalse(listRO.hasField1());
        assertTrue(listRO.hasField2());
        assertEquals("string2", listRO.field2().asString());
    }

    @Test
    public void shouldBuildWithoutTrailingOptionalFields()
    {
        int limit = listRW.wrap(buffer, 10, buffer.capacity())
            .field0("string0")
            .build()
            .limit();

        assertSame(listRO, listRO.wrap(buffer, 10, limit));
        assertEquals(1, listRO.fieldCount());
        assertEquals("string0", listRO.field0().asString());
        assertFalse(listRO.hasField1());
        assertFalse(listRO.hasField2());
    }

    @Test
    public void shouldTryWrap()
    {
        int limit = listRW.wrap(buffer, 10, buffer.capacity())
            .field0("string0")
            .field1("string1")
            .build()
            .limit();

        assertSame(listRO, listRO.tryWrap(buffer, 10, limit));
        assertEquals("string0", listRO.field0().asString());
        assertEquals("string1", listRO.field1().asString());
        assertFalse(listRO.hasField2());
    }

    @Test
    public void shouldNotTryWrapWhenLengthInsufficient()
    {
        int limit = listRW.wrap(buffer, 10, buffer.capacity())
            .field0("string0")
            .field1("string1")
            .field2("string2")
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
        int maxLimit = 10 + 2 * Integer.BYTES + Byte.BYTES + "string0".length();

        try
        {
            listRW.wrap(buffer, 10, maxLimit)
                .field0("string0")
                .field2("string2");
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
            .field0("string0")
            .field2("string2")
            .field1("string1");
    }

    @Test(expected = AssertionError.class)
    public void shouldFailWhenSameFieldIsSetMoreThanOnce()
    {
        listRW.wrap(buffer, 10, buffer.capacity())
            .field0("string0")
            .field0("string1");
    }

    @Test(expected = AssertionError.class)
    public void shouldFailWhenRequiredFieldIsNotSet()
    {
        listRW.wrap(buffer, 10, buffer.capacity())
            .field1("string1");
    }

    @Test(expected = AssertionError.class)
    public void shouldFailToReadSkippedOptionalField()
    {
        int limit = listRW.wrap(buffer, 10, buffer.capacity())
            .field0("string0")
            .field2("string2")
            .build()
            .limit();

        listRO.wrap(buffer, 10, limit).field1();
    }
}
