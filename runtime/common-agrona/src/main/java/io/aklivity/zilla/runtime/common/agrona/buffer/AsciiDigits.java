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

// Writes a number as ASCII digits straight into the buffer, the same characters the matching JDK conversion
// produces, so no String is built to write it.
final class AsciiDigits
{
    private static final long TEN_POW_19 = Long.parseUnsignedLong("10000000000000000000");
    private static final int MAX_SIGNED_DIGITS = 19;

    static int putSigned(
        MutableDirectBufferEx buffer,
        int index,
        long value)
    {
        final boolean negative = value < 0L;

        if (negative)
        {
            buffer.putByte(index, (byte) '-');
        }

        final int sign = negative ? 1 : 0;

        // the magnitude of Long.MIN_VALUE overflows to itself, which reads correctly as an unsigned value
        return sign + putUnsigned(buffer, index + sign, negative ? -value : value);
    }

    static int putUnsigned(
        MutableDirectBufferEx buffer,
        int index,
        long value)
    {
        final int digits = digitCount(value);

        long remaining = value;
        int position = index + digits;

        if (remaining < 0L)
        {
            final long quotient = (remaining >>> 1) / 5L;
            buffer.putByte(--position, (byte) ('0' + (remaining - quotient * 10L)));
            remaining = quotient;
        }

        while (position > index && remaining > Integer.MAX_VALUE)
        {
            final long quotient = remaining / 10L;
            buffer.putByte(--position, (byte) ('0' + (remaining - quotient * 10L)));
            remaining = quotient;
        }

        int small = (int) remaining;

        while (position > index)
        {
            final int quotient = small / 10;
            buffer.putByte(--position, (byte) ('0' + (small - quotient * 10)));
            small = quotient;
        }

        return digits;
    }

    static void putPaddedUnsignedInt(
        MutableDirectBufferEx buffer,
        int index,
        int length,
        int value)
    {
        final long unsigned = Integer.toUnsignedLong(value);
        final int padding = length - digitCount(unsigned);

        if (padding < 0)
        {
            throw new NumberFormatException(
                String.format("value=%d too large for length=%d", value, length));
        }

        for (int i = 0; i < padding; i++)
        {
            buffer.putByte(index + i, (byte) '0');
        }

        putUnsigned(buffer, index + padding, unsigned);
    }

    private static int digitCount(
        long unsigned)
    {
        int digits = 1;

        if (unsigned < 0L)
        {
            digits = Long.compareUnsigned(unsigned, TEN_POW_19) >= 0 ? MAX_SIGNED_DIGITS + 1 : MAX_SIGNED_DIGITS;
        }
        else
        {
            long threshold = 10L;

            while (digits < MAX_SIGNED_DIGITS && unsigned >= threshold)
            {
                digits++;
                threshold *= 10L;
            }
        }

        return digits;
    }

    private AsciiDigits()
    {
    }
}
