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
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.String8FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.StringFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.ListWithMissingFieldByteOfMixedFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class ListWithMissingFieldByteOfMixedFWTest
{
    private final MutableDirectBufferEx buffer;
    {
        UnsafeBufferEx unsafe = new UnsafeBufferEx(allocateDirect(100));
        unsafe.setMemory(0, unsafe.capacity(), (byte) 0xab);
        buffer = unsafe;
    }
    private final ListWithMissingFieldByteOfMixedFW.Builder listRW = new ListWithMissingFieldByteOfMixedFW.Builder();
    private final ListWithMissingFieldByteOfMixedFW listRO = new ListWithMissingFieldByteOfMixedFW();

    @Test
    public void shouldBuildAndReadAllFields()
    {
        int limit = listRW.wrap(buffer, 10, buffer.capacity())
            .field0("string0")
            .field1(0x1234)
            .field2("string2")
            .field3(0xFEDCBA98L)
            .field4(asStringFW("string4"))
            .build()
            .limit();

        assertSame(listRO, listRO.wrap(buffer, 10, limit));
        assertEquals(limit, listRO.limit());
        assertEquals(5, listRO.fieldCount());
        assertEquals("string0", listRO.field0().asString());
        assertEquals(0x1234, listRO.field1());
        assertEquals("string2", listRO.field2().asString());
        assertEquals(0xFEDCBA98L, listRO.field3());
        assertEquals("string4", listRO.field4().asString());
    }

    @Test
    public void shouldBuildAndReadWithSkippedPrimitiveField()
    {
        int limit = listRW.wrap(buffer, 10, buffer.capacity())
            .field0("string0")
            .field2("string2")
            .field3(0xFEDCBA98L)
            .build()
            .limit();

        assertSame(listRO, listRO.wrap(buffer, 10, limit));
        assertEquals(4, listRO.fieldCount());
        assertEquals("string0", listRO.field0().asString());
        assertFalse(listRO.hasField1());
        assertEquals("string2", listRO.field2().asString());
        assertEquals(0xFEDCBA98L, listRO.field3());
        assertFalse(listRO.hasField4());
    }

    @Test
    public void shouldBuildAndReadWithSkippedStringAndPrimitiveFields()
    {
        int limit = listRW.wrap(buffer, 10, buffer.capacity())
            .field0("string0")
            .field1(0x1234)
            .field4(asStringFW("string4"))
            .build()
            .limit();

        assertSame(listRO, listRO.wrap(buffer, 10, limit));
        assertEquals(5, listRO.fieldCount());
        assertEquals("string0", listRO.field0().asString());
        assertEquals(0x1234, listRO.field1());
        assertFalse(listRO.hasField2());
        assertFalse(listRO.hasField3());
        assertTrue(listRO.hasField4());
        assertEquals("string4", listRO.field4().asString());
    }

    @Test
    public void shouldTryWrap()
    {
        int limit = listRW.wrap(buffer, 10, buffer.capacity())
            .field0("string0")
            .field2("string2")
            .field3(0xFEDCBA98L)
            .build()
            .limit();

        assertSame(listRO, listRO.tryWrap(buffer, 10, limit));
        assertEquals("string0", listRO.field0().asString());
        assertFalse(listRO.hasField1());
        assertEquals("string2", listRO.field2().asString());
        assertEquals(0xFEDCBA98L, listRO.field3());
    }

    @Test
    public void shouldNotTryWrapWhenLengthInsufficient()
    {
        int limit = listRW.wrap(buffer, 10, buffer.capacity())
            .field0("string0")
            .field1(0x1234)
            .field2("string2")
            .field3(0xFEDCBA98L)
            .field4(asStringFW("string4"))
            .build()
            .limit();

        for (int maxLimit = 10; maxLimit < limit; maxLimit++)
        {
            assertNull(listRO.tryWrap(buffer, 10, maxLimit));
        }
    }

    @Test(expected = AssertionError.class)
    public void shouldFailWhenFieldIsSetOutOfOrder()
    {
        listRW.wrap(buffer, 10, buffer.capacity())
            .field0("string0")
            .field3(0xFEDCBA98L)
            .field2("string2");
    }

    @Test(expected = AssertionError.class)
    public void shouldFailWhenRequiredFieldIsNotSet()
    {
        listRW.wrap(buffer, 10, buffer.capacity())
            .field1(0x1234);
    }

    @Test(expected = AssertionError.class)
    public void shouldFailToReadSkippedPrimitiveField()
    {
        int limit = listRW.wrap(buffer, 10, buffer.capacity())
            .field0("string0")
            .field2("string2")
            .build()
            .limit();

        listRO.wrap(buffer, 10, limit).field1();
    }

    private static StringFW asStringFW(
        String value)
    {
        MutableDirectBufferEx buffer = new UnsafeBufferEx(allocateDirect(Byte.SIZE + value.length()));
        return new String8FW.Builder().wrap(buffer, 0, buffer.capacity()).set(value, UTF_8).build();
    }
}
