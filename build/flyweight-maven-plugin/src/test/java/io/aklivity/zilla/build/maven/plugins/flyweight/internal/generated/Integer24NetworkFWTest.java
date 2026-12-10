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

import java.nio.ByteOrder;
import java.util.PrimitiveIterator;
import java.util.stream.IntStream;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder.Integer24FW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class Integer24NetworkFWTest
{
    private static final ByteOrder FIELD_ORDER = ByteOrder.BIG_ENDIAN;
    private static final int[] UNSIGNED_VALUES = {0, 1, 0x7FFFFF, 0x800000, 0x800001, 0xFFFFFF};
    private static final int[] SIGNED_VALUES = {0, 1, 0x7FFFFF, -0x800000, -0x7FFFFF, -1};

    private final MutableDirectBufferEx buffer = new UnsafeBufferEx(allocateDirect(32));
    private final Integer24FW.Builder flyweightRW = new Integer24FW.Builder();
    private final Integer24FW flyweightRO = new Integer24FW();

    @Test
    public void shouldReadHighBitValuesWrittenAsBytes()
    {
        for (int index = 0; index < UNSIGNED_VALUES.length; index++)
        {
            int unsigned = UNSIGNED_VALUES[index];
            int signed = SIGNED_VALUES[index];
            putBytes(0, unsigned);
            putBytes(3, signed);
            putBytes(6, unsigned);
            putBytes(9, UNSIGNED_VALUES[(index + 1) % UNSIGNED_VALUES.length]);
            putBytes(12, signed);
            putBytes(15, SIGNED_VALUES[(index + 1) % SIGNED_VALUES.length]);

            flyweightRO.wrap(buffer, 0, 18);

            assertEquals(unsigned, flyweightRO.unsigned24());
            assertEquals(signed, flyweightRO.signed24());
            PrimitiveIterator.OfInt unsignedArray = flyweightRO.unsigned24Array();
            assertEquals(unsigned, unsignedArray.nextInt());
            assertEquals(UNSIGNED_VALUES[(index + 1) % UNSIGNED_VALUES.length], unsignedArray.nextInt());
            PrimitiveIterator.OfInt signedArray = flyweightRO.signed24Array();
            assertEquals(signed, signedArray.nextInt());
            assertEquals(SIGNED_VALUES[(index + 1) % SIGNED_VALUES.length], signedArray.nextInt());
        }
    }

    @Test
    public void shouldRoundTripHighBitValues()
    {
        for (int index = 0; index < UNSIGNED_VALUES.length; index++)
        {
            int unsigned = UNSIGNED_VALUES[index];
            int signed = SIGNED_VALUES[index];
            int nextUnsigned = UNSIGNED_VALUES[(index + 1) % UNSIGNED_VALUES.length];
            int nextSigned = SIGNED_VALUES[(index + 1) % SIGNED_VALUES.length];

            Integer24FW built = flyweightRW.wrap(buffer, 0, buffer.capacity())
                .unsigned24(unsigned)
                .signed24(signed)
                .unsigned24Array(IntStream.of(unsigned, nextUnsigned).iterator())
                .signed24Array(IntStream.of(signed, nextSigned).iterator())
                .build();

            assertEquals(unsigned, built.unsigned24());
            assertEquals(signed, built.signed24());
            assertEquals(unsigned, readBytes(0, true));
            assertEquals(signed, readBytes(3, false));

            flyweightRO.wrap(buffer, 0, built.limit());
            assertEquals(unsigned, flyweightRO.unsigned24());
            assertEquals(signed, flyweightRO.signed24());
            PrimitiveIterator.OfInt unsignedArray = flyweightRO.unsigned24Array();
            assertEquals(unsigned, unsignedArray.nextInt());
            assertEquals(nextUnsigned, unsignedArray.nextInt());
            PrimitiveIterator.OfInt signedArray = flyweightRO.signed24Array();
            assertEquals(signed, signedArray.nextInt());
            assertEquals(nextSigned, signedArray.nextInt());
        }
    }

    private void putBytes(
        int offset,
        int value)
    {
        if (FIELD_ORDER == ByteOrder.BIG_ENDIAN)
        {
            buffer.putByte(offset, (byte) (value >> 16));
            buffer.putByte(offset + 1, (byte) (value >> 8));
            buffer.putByte(offset + 2, (byte) value);
        }
        else
        {
            buffer.putByte(offset, (byte) value);
            buffer.putByte(offset + 1, (byte) (value >> 8));
            buffer.putByte(offset + 2, (byte) (value >> 16));
        }
    }

    private int readBytes(
        int offset,
        boolean unsigned)
    {
        int high = FIELD_ORDER == ByteOrder.BIG_ENDIAN ? buffer.getByte(offset) : buffer.getByte(offset + 2);
        int middle = buffer.getByte(offset + 1) & 0xff;
        int low = FIELD_ORDER == ByteOrder.BIG_ENDIAN ? buffer.getByte(offset + 2) : buffer.getByte(offset);
        int value = (unsigned ? high & 0xff : high) << 16 | middle << 8 | low & 0xff;
        return value;
    }
}
