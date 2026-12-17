/*
 * Copyright 2021-2026 Aklivity Inc
 *
 * Licensed under the Aklivity Community License (the "License"); you may not use
 * this file except in compliance with the License.  You may obtain a copy of the
 * License at
 *
 *   https://www.aklivity.io/aklivity-community-license/
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OF ANY KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations under the License.
 */
package io.aklivity.zilla.runtime.common.lang;

import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteOrder;

/**
 * Allocation-free inspection of {@link MemorySegment} contents, for callers that need to examine
 * encoded text in place rather than copying it out to a {@code String} or byte array, and typed reads
 * of unsigned and variable-length values that the segment accessors do not provide directly.
 */
public final class MemorySegments
{
    private static final ValueLayout.OfShort SHORT_BIG_ENDIAN =
        ValueLayout.JAVA_SHORT_UNALIGNED.withOrder(ByteOrder.BIG_ENDIAN);
    private static final ValueLayout.OfShort SHORT_LITTLE_ENDIAN =
        ValueLayout.JAVA_SHORT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);
    private static final ValueLayout.OfInt INT_BIG_ENDIAN =
        ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.BIG_ENDIAN);
    private static final ValueLayout.OfInt INT_LITTLE_ENDIAN =
        ValueLayout.JAVA_INT_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    private MemorySegments()
    {
    }

    /**
     * The unsigned value of the byte at {@code offset}.
     */
    public static int getUnsignedByte(
        MemorySegment segment,
        long offset)
    {
        return segment.get(ValueLayout.JAVA_BYTE, offset) & 0xff;
    }

    /**
     * The unsigned value of the 16-bit integer at {@code offset} in native byte order, without
     * requiring alignment.
     */
    public static int getUnsignedShort(
        MemorySegment segment,
        long offset)
    {
        return segment.get(ValueLayout.JAVA_SHORT_UNALIGNED, offset) & 0xffff;
    }

    /**
     * The unsigned value of the 16-bit integer at {@code offset} in the given byte order, without
     * requiring alignment.
     */
    public static int getUnsignedShort(
        MemorySegment segment,
        long offset,
        ByteOrder byteOrder)
    {
        return segment.get(byteOrder == ByteOrder.BIG_ENDIAN ? SHORT_BIG_ENDIAN : SHORT_LITTLE_ENDIAN, offset) & 0xffff;
    }

    /**
     * The unsigned value of the 32-bit integer at {@code offset} in native byte order, without
     * requiring alignment.
     */
    public static long getUnsignedInt(
        MemorySegment segment,
        long offset)
    {
        return segment.get(ValueLayout.JAVA_INT_UNALIGNED, offset) & 0xffffffffL;
    }

    /**
     * The unsigned value of the 32-bit integer at {@code offset} in the given byte order, without
     * requiring alignment.
     */
    public static long getUnsignedInt(
        MemorySegment segment,
        long offset,
        ByteOrder byteOrder)
    {
        return segment.get(byteOrder == ByteOrder.BIG_ENDIAN ? INT_BIG_ENDIAN : INT_LITTLE_ENDIAN, offset) & 0xffffffffL;
    }

    /**
     * The zigzag-encoded variable-length 32-bit integer starting at {@code offset}, decoded the same way as the
     * {@code varint32} type of the generated flyweights.
     *
     * @throws IllegalArgumentException if more than five bytes carry a continuation bit
     */
    public static int getVarint32(
        MemorySegment segment,
        long offset)
    {
        int value = 0;
        int shift = 0;
        long position = offset;
        int last = segment.get(ValueLayout.JAVA_BYTE, position++);

        while ((last & 0x80) != 0)
        {
            value |= (last & 0x7f) << shift;
            shift += 7;

            if (shift > 35)
            {
                throw new IllegalArgumentException("varint32 value too long");
            }

            last = segment.get(ValueLayout.JAVA_BYTE, position++);
        }

        final int unsigned = value | (last << shift);
        final int zigzagged = (((unsigned << 31) >> 31) ^ unsigned) >> 1;

        return zigzagged ^ (unsigned & (1 << 31));
    }

    /**
     * The number of bytes of the variable-length 32-bit integer starting at {@code offset}, looking at no more
     * than five bytes and none at or beyond {@code limit}. A result that runs to {@code limit} without a
     * terminating byte is the length of the bytes seen, so a caller must still check it against its own limit.
     *
     * @throws IllegalArgumentException if the value does not fit in 32 bits
     */
    public static int sizeofVarint32(
        MemorySegment segment,
        long offset,
        long limit)
    {
        final long maxPosition = Math.min(offset + 5, limit);
        long position = offset;
        byte last = 0;
        boolean continued = true;

        while (continued && position < maxPosition)
        {
            last = segment.get(ValueLayout.JAVA_BYTE, position);
            continued = (last & 0x80) != 0;
            position += continued ? 1 : 0;
        }

        final int size = (int) (1 + position - offset);

        if (size >= 5 && (last & 0xf0) != 0)
        {
            throw new IllegalArgumentException(String.format("varint32 value at offset %d exceeds 32 bits", offset));
        }

        return size;
    }

    /**
     * The number of bytes from {@code offset} that form complete, well-formed UTF-8 characters, found
     * without allocating or copying, so text that arrives in fragments can be validated as it goes.
     * Characters must use the shortest encoding, may not be surrogates and may not exceed U+10FFFF.
     * When the count is less than {@code length}, the remaining bytes, at most three, are the start of
     * a character that the end of the range cuts short and are valid so far; a caller that holds them
     * back can check them again together with the next fragment. A count equal to {@code length}
     * means the whole range is well-formed.
     *
     * @return the length of the complete characters, or {@code -1} if the bytes are malformed
     */
    public static int utf8Bytes(
        MemorySegment segment,
        long offset,
        long length)
    {
        final long limit = offset + length;
        long index = offset;
        boolean malformed = false;
        boolean truncated = false;

        while (!malformed && !truncated && index < limit)
        {
            final int lead = segment.get(ValueLayout.JAVA_BYTE, index) & 0xff;
            final int trailing = utf8TrailingLength(lead);
            final long end = index + trailing;

            malformed = trailing < 0;

            for (long next = index + 1; !malformed && next <= end && next < limit; next++)
            {
                final int trail = segment.get(ValueLayout.JAVA_BYTE, next) & 0xff;

                malformed = trail < (next == index + 1 ? utf8SecondByteMin(lead) : 0x80) ||
                    trail > (next == index + 1 ? utf8SecondByteMax(lead) : 0xbf);
            }

            truncated = !malformed && end >= limit;
            index = truncated ? index : end + 1;
        }

        return malformed ? -1 : (int) (index - offset);
    }

    private static int utf8TrailingLength(
        int lead)
    {
        final int length;

        if (lead < 0x80)
        {
            length = 0;
        }
        else if (lead >= 0xc2 && lead <= 0xdf)
        {
            length = 1;
        }
        else if (lead >= 0xe0 && lead <= 0xef)
        {
            length = 2;
        }
        else if (lead >= 0xf0 && lead <= 0xf4)
        {
            length = 3;
        }
        else
        {
            length = -1;
        }

        return length;
    }

    private static int utf8SecondByteMin(
        int lead)
    {
        return lead == 0xe0 ? 0xa0 : lead == 0xf0 ? 0x90 : 0x80;
    }

    private static int utf8SecondByteMax(
        int lead)
    {
        return lead == 0xed ? 0x9f : lead == 0xf4 ? 0x8f : 0xbf;
    }
}
