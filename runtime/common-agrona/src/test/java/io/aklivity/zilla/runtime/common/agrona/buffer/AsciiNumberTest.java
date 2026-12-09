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

import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;

import org.junit.Test;

// Writing a number as ASCII digits produces exactly the characters the matching JDK conversion does, only the
// digit bytes change.
public class AsciiNumberTest
{
    private static final int INDEX = 3;
    private static final int CAPACITY = 64;
    private static final byte SENTINEL = 0x7f;

    private static final List<Supplier<MutableDirectBufferEx>> BUFFERS = List.of(
        () -> new SafeBuffer(new byte[CAPACITY]),
        () -> new UnsafeBufferEx(new byte[CAPACITY]),
        () -> new UnsafeBufferEx(ByteBuffer.allocateDirect(CAPACITY)),
        () -> new UnsafeBufferEx(ByteBuffer.allocateDirect(CAPACITY)).asNative());

    private static final int[] INTS =
    {
        0, 1, -1, 9, 10, -10, 99, 100, 999, 1000, -1000, 12345, -12345, 99999, 100000, 1_000_000_000, -1_000_000_000,
        Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE + 1
    };

    private static final long[] LONGS =
    {
        0L, 1L, -1L, 9L, 10L, -10L, 4294967295L, 4294967296L, -4294967296L, 999_999_999_999_999_999L,
        1_000_000_000_000_000_000L, -1_000_000_000_000_000_000L, Long.MAX_VALUE, Long.MAX_VALUE - 1, Long.MIN_VALUE,
        Long.MIN_VALUE + 1, Long.parseUnsignedLong("9999999999999999999"), Long.parseUnsignedLong("10000000000000000000"),
        Long.parseUnsignedLong("10000000000000000001"), Long.parseUnsignedLong("18446744073709551615")
    };

    @Test
    public void shouldPutIntAsciiAsIntegerToString()
    {
        for (Supplier<MutableDirectBufferEx> buffers : BUFFERS)
        {
            for (int value : INTS)
            {
                final MutableDirectBufferEx buffer = fresh(buffers);
                final String expected = Integer.toString(value);

                assertEquals(expected.length(), buffer.putIntAscii(INDEX, value));
                assertWritten(buffer, expected);
            }

            final Random random = new Random(7L);
            for (int i = 0; i < 2000; i++)
            {
                final int value = random.nextInt() >> random.nextInt(32);
                final MutableDirectBufferEx buffer = fresh(buffers);
                final String expected = Integer.toString(value);

                assertEquals(expected.length(), buffer.putIntAscii(INDEX, value));
                assertWritten(buffer, expected);
            }
        }
    }

    @Test
    public void shouldPutNaturalIntAsciiAsUnsignedString()
    {
        for (Supplier<MutableDirectBufferEx> buffers : BUFFERS)
        {
            for (int value : INTS)
            {
                final MutableDirectBufferEx buffer = fresh(buffers);
                final String expected = Integer.toUnsignedString(value);

                assertEquals(expected.length(), buffer.putNaturalIntAscii(INDEX, value));
                assertWritten(buffer, expected);
            }
        }
    }

    @Test
    public void shouldPutLongAsciiAsLongToString()
    {
        for (Supplier<MutableDirectBufferEx> buffers : BUFFERS)
        {
            for (long value : LONGS)
            {
                final MutableDirectBufferEx buffer = fresh(buffers);
                final String expected = Long.toString(value);

                assertEquals(expected.length(), buffer.putLongAscii(INDEX, value));
                assertWritten(buffer, expected);
            }

            final Random random = new Random(11L);
            for (int i = 0; i < 2000; i++)
            {
                final long value = random.nextLong() >> random.nextInt(64);
                final MutableDirectBufferEx buffer = fresh(buffers);
                final String expected = Long.toString(value);

                assertEquals(expected.length(), buffer.putLongAscii(INDEX, value));
                assertWritten(buffer, expected);
            }
        }
    }

    @Test
    public void shouldPutNaturalLongAsciiAsUnsignedString()
    {
        for (Supplier<MutableDirectBufferEx> buffers : BUFFERS)
        {
            for (long value : LONGS)
            {
                final MutableDirectBufferEx buffer = fresh(buffers);
                final String expected = Long.toUnsignedString(value);

                assertEquals(expected.length(), buffer.putNaturalLongAscii(INDEX, value));
                assertWritten(buffer, expected);
            }

            final Random random = new Random(13L);
            for (int i = 0; i < 2000; i++)
            {
                final long value = random.nextLong() >>> random.nextInt(64);
                final MutableDirectBufferEx buffer = fresh(buffers);
                final String expected = Long.toUnsignedString(value);

                assertEquals(expected.length(), buffer.putNaturalLongAscii(INDEX, value));
                assertWritten(buffer, expected);
            }
        }
    }

    @Test
    public void shouldPutNaturalPaddedIntAscii()
    {
        for (Supplier<MutableDirectBufferEx> buffers : BUFFERS)
        {
            for (int value : new int[] {0, 7, 42, 12345, Integer.MAX_VALUE, -1})
            {
                final String digits = Integer.toUnsignedString(value);

                for (int length = digits.length(); length <= digits.length() + 3; length++)
                {
                    final MutableDirectBufferEx buffer = fresh(buffers);
                    final String expected = "0".repeat(length - digits.length()) + digits;

                    buffer.putNaturalPaddedIntAscii(INDEX, length, value);
                    assertWritten(buffer, expected);
                }
            }
        }
    }

    @Test
    public void shouldRejectNaturalPaddedIntAsciiThatIsTooLarge()
    {
        for (Supplier<MutableDirectBufferEx> buffers : BUFFERS)
        {
            final MutableDirectBufferEx buffer = fresh(buffers);

            assertThrows(NumberFormatException.class, () -> buffer.putNaturalPaddedIntAscii(INDEX, 2, 100));
        }
    }

    @Test
    public void shouldRejectNumberThatDoesNotFit()
    {
        for (Supplier<MutableDirectBufferEx> buffers : BUFFERS)
        {
            final MutableDirectBufferEx buffer = fresh(buffers);

            assertThrows(IndexOutOfBoundsException.class, () -> buffer.putIntAscii(CAPACITY - 2, 12345));
            assertThrows(IndexOutOfBoundsException.class, () -> buffer.putLongAscii(CAPACITY - 2, 12345L));
        }
    }

    private static MutableDirectBufferEx fresh(
        Supplier<MutableDirectBufferEx> buffers)
    {
        final MutableDirectBufferEx buffer = buffers.get();

        for (int index = 0; index < CAPACITY; index++)
        {
            buffer.putByte(index, SENTINEL);
        }

        return buffer;
    }

    private static void assertWritten(
        MutableDirectBufferEx buffer,
        String expected)
    {
        final byte[] bytes = new byte[CAPACITY];
        buffer.getBytes(0, bytes);

        for (int index = 0; index < CAPACITY; index++)
        {
            final boolean written = index >= INDEX && index < INDEX + expected.length();

            assertEquals("byte " + index + " writing " + expected,
                written ? expected.charAt(index - INDEX) : SENTINEL, written ? (char) bytes[index] : bytes[index]);
        }

        assertEquals(expected, new String(bytes, INDEX, expected.length(), US_ASCII));
    }
}
