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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.fail;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.OctetsFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.String8FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.UnionOctetsFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;


public class UnionOctetsFWTest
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
    private final UnionOctetsFW.Builder flyweightRW = new UnionOctetsFW.Builder();
    private final UnionOctetsFW flyweightRO = new UnionOctetsFW();

    static int setAllTestValuesCase1(MutableDirectBufferEx buffer, final int offset)
    {
        int pos = offset;
        buffer.putByte(pos, (byte) 1);
        buffer.putStringWithoutLengthUtf8(pos += 1, "1234");
        return pos - offset + "1234".length();
    }

    static int setAllTestValuesCase2(MutableDirectBufferEx buffer, final int offset)
    {
        int pos = offset;
        buffer.putByte(pos, (byte) 2);
        buffer.putStringWithoutLengthUtf8(pos += 1, "1234567890123456");
        return pos - offset + "1234567890123456".length();
    }

    static int setAllTestValuesCase3(MutableDirectBufferEx buffer, final int offset)
    {
        int pos = offset;
        buffer.putByte(pos, (byte) 3);
        buffer.putByte(pos += 1, (byte) "valueOfString1".length());
        buffer.putStringWithoutLengthUtf8(pos += 1, "valueOfString1");
        return pos - offset + "valueOfString1".length();
    }

    static void assertAllTestValuesReadCase1(UnionOctetsFW flyweight)
    {
        assertEquals("1234", flyweight.octets4().get((b, o, m) -> b.getStringWithoutLengthUtf8(o, m - o)));
        assertEquals(0, flyweight.octets16().sizeof());
        assertEquals(null, flyweight.string1().asString());
    }

    static void assertAllTestValuesReadCase2(UnionOctetsFW flyweight)
    {
        assertEquals("1234567890123456", flyweight.octets16().get((b, o, m) -> b.getStringWithoutLengthUtf8(o, m - o)));
        assertEquals(0, flyweight.octets4().sizeof());
        assertEquals(null, flyweight.string1().asString());
    }

    static void assertAllTestValuesReadCase3(UnionOctetsFW flyweight)
    {
        assertEquals("valueOfString1", flyweight.string1().asString());
        assertEquals(0, flyweight.octets4().sizeof());
        assertEquals(0, flyweight.octets16().sizeof());
    }

    @Test
    public void shouldNotTryWrapWhenIncompleteCase1()
    {
        int size = setAllTestValuesCase1(buffer, 10);
        for (int maxLimit = 10; maxLimit < 10 + size; maxLimit++)
        {
            assertNull(flyweightRO.tryWrap(buffer,  10, maxLimit));
        }
    }

    @Test
    public void shouldNotWrapWhenIncompleteCase1()
    {
        int size = setAllTestValuesCase1(buffer, 10);
        for (int maxLimit = 10; maxLimit < 10 + size; maxLimit++)
        {
            try
            {
                flyweightRO.wrap(buffer,  10, maxLimit);
                fail("Exception not thrown");
            }
            catch (Exception e)
            {
                if (!(e instanceof IndexOutOfBoundsException))
                {
                    fail("Unexpected exception " + e);
                }
            }
        }
    }

    @Test
    public void shouldTryWrapWhenLengthSufficientCase1()
    {
        int size = setAllTestValuesCase1(buffer, 10);
        assertSame(flyweightRO, flyweightRO.tryWrap(buffer, 10, 10 + size));
    }

    @Test
    public void shouldWrapWhenLengthSufficientCase1()
    {
        int size = setAllTestValuesCase1(buffer, 10);
        assertSame(flyweightRO, flyweightRO.wrap(buffer, 10, 10 + size));
    }

    @Test
    public void shouldTryWrapAndReadAllValuesCase1() throws Exception
    {
        final int offset = 1;
        setAllTestValuesCase1(buffer, offset);
        assertNotNull(flyweightRO.tryWrap(buffer, offset, buffer.capacity()));
        assertAllTestValuesReadCase1(flyweightRO);
    }

    @Test
    public void shouldWrapAndReadAllValuesCase1() throws Exception
    {
        final int offset = 1;
        setAllTestValuesCase1(buffer, offset);
        flyweightRO.wrap(buffer, offset, buffer.capacity());
        assertAllTestValuesReadCase1(flyweightRO);
    }

    @Test
    public void shouldSetOctets4()
    {
        int limit = flyweightRW.wrap(buffer, 10, buffer.capacity())
               .octets4(b -> b.put("1234".getBytes(UTF_8)))
               .build()
               .limit();
        int size = setAllTestValuesCase1(expected, 10);
        assertEquals(10 + size, limit);
        assertEquals(expected.byteBuffer(), buffer.byteBuffer());
    }

    @Test
    public void shouldSetOctets16()
    {
        int limit = flyweightRW.wrap(buffer, 0, buffer.capacity())
               .octets16(b -> b.put("1234567890123456".getBytes(UTF_8)))
               .build()
               .limit();
        flyweightRO.wrap(buffer,  0,  limit);
        assertAllTestValuesReadCase2(flyweightRO);
    }

    @Test
    public void shouldSetOctets4WithOctetsFW()
    {
        buffer.putStringWithoutLengthUtf8(60, "1234");
        OctetsFW octets = new OctetsFW().wrap(buffer, 60, 64);

        int limit = flyweightRW.wrap(buffer, 10, 50)
            .octets4(octets)
            .build()
            .limit();
        flyweightRO.wrap(buffer, 10, limit);

        int size = setAllTestValuesCase1(expected, 10);
        assertEquals(10 + size, limit);
        assertEquals(1, flyweightRO.kind());
        assertAllTestValuesReadCase1(flyweightRO);
    }

    @Test
    public void shouldSetOctets16WithOctetsFW()
    {
        buffer.putStringWithoutLengthUtf8(60, "1234567890123456");
        OctetsFW octets = new OctetsFW().wrap(buffer, 60, 76);

        int limit = flyweightRW.wrap(buffer, 10, 50)
            .octets16(octets)
            .build()
            .limit();
        flyweightRO.wrap(buffer, 10, limit);

        int size = setAllTestValuesCase2(expected, 10);
        assertEquals(10 + size, limit);
        assertEquals(2, flyweightRO.kind());
        assertAllTestValuesReadCase2(flyweightRO);
    }

    @Test
    public void shouldSetString1()
    {
        int limit = flyweightRW.wrap(buffer, 0, buffer.capacity())
            .string1("valueOfString1")
            .build()
            .limit();
        flyweightRO.wrap(buffer,  0,  limit);
        assertAllTestValuesReadCase3(flyweightRO);
    }

    @Test
    public void shouldSetString1WithStringFW()
    {
        int limit = flyweightRW.wrap(buffer, 0, buffer.capacity())
            .string1(new String8FW("valueOfString1"))
            .build()
            .limit();
        flyweightRO.wrap(buffer,  0,  limit);
        assertAllTestValuesReadCase3(flyweightRO);
    }

    @Test
    public void shouldSetStringWithValueNull()
    {
        String string1 = null;
        int limit = flyweightRW.wrap(buffer, 10, buffer.capacity())
            .string1(string1).build().limit();
        flyweightRO.wrap(buffer,  10,  limit);
        assertEquals(null, flyweightRO.string1().asString());
    }

    @Test(expected = IndexOutOfBoundsException.class)
    public void shouldFailToSetOctets4WithInsufficientSpace()
    {
        flyweightRW.wrap(buffer, 10, 14)
               .octets4(b -> b.put("1234".getBytes(UTF_8)));
    }

    @Test(expected = IndexOutOfBoundsException.class)
    public void shouldFailToSetOctets4WithValueTooLong()
    {
        flyweightRW.wrap(buffer, 10, buffer.capacity())
               .octets4(b -> b.put("12345".getBytes(UTF_8)));
    }

    @Test(expected = IndexOutOfBoundsException.class)
    public void shouldFailToSetOctets16WithInsufficientSpace()
    {
        flyweightRW.wrap(buffer, 10, 26)
               .octets16(b -> b.put("1234567890123456".getBytes(UTF_8)));
    }

    @Test(expected = IndexOutOfBoundsException.class)
    public void shouldFailToSetOctets16WithValueToLong()
    {
        flyweightRW.wrap(buffer, 10, buffer.capacity())
               .octets16(b -> b.put("12345678901234567".getBytes(UTF_8)));
    }

    @Test
    public void shouldNotBuildWithNothingSet()
    {
        try
        {
            flyweightRW.wrap(buffer, 10, buffer.capacity())
                .build();
            fail("Exception not thrown");
        }
        catch (IllegalStateException e)
        {
            assertEquals("Unrecognized kind: 171", e.getMessage());
        }
    }

    @Test
    public void shouldNotTryWrapWhenKindNotMember()
    {
        buffer.putByte(10, (byte) 4);
        assertNull(flyweightRO.tryWrap(buffer, 10, buffer.capacity()));
    }

    @Test
    public void shouldNotWrapWhenKindNotMember()
    {
        buffer.putByte(10, (byte) 4);
        try
        {
            flyweightRO.wrap(buffer, 10, buffer.capacity());
            fail("Exception not thrown");
        }
        catch (IllegalStateException e)
        {
            assertEquals("Unrecognized kind: 4", e.getMessage());
        }
    }

    @Test
    public void shouldTryWrapAndWrapWhenKindIsMember()
    {
        int size = setAllTestValuesCase1(buffer, 10);
        assertSame(flyweightRO, flyweightRO.tryWrap(buffer, 10, buffer.capacity()));
        assertEquals(10 + size, flyweightRO.limit());
        assertSame(flyweightRO, flyweightRO.wrap(buffer, 10, buffer.capacity()));
        assertEquals(10 + size, flyweightRO.limit());
    }
}
