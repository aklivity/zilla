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

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder.UnionUnsignedWidthsFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class UnionUnsignedWidthsNetworkFWTest
{
    private static final ByteOrder FIELD_ORDER = ByteOrder.BIG_ENDIAN;

    private final MutableDirectBufferEx buffer = new UnsafeBufferEx(allocateDirect(32));
    private final UnionUnsignedWidthsFW.Builder flyweightRW = new UnionUnsignedWidthsFW.Builder();
    private final UnionUnsignedWidthsFW flyweightRO = new UnionUnsignedWidthsFW();

    @Test
    public void shouldReadBackUnsigned8AsWritten()
    {
        for (int value : new int[] {0, 1, 0x7F, 0x80, 0xFF})
        {
            int limit = flyweightRW.wrap(buffer, 4, 28).unsigned8((byte) value).build().limit();

            assertEquals(value, flyweightRO.wrap(buffer, 4, limit).unsigned8());
            assertEquals(value, buffer.getByte(5) & 0xFF);
        }
    }

    @Test
    public void shouldReadBackUnsigned16AsWritten()
    {
        for (int value : new int[] {0, 1, 0x1234, 0x7FFF, 0x8000, 0xFEDC, 0xFFFF})
        {
            int limit = flyweightRW.wrap(buffer, 4, 28).unsigned16((short) value).build().limit();

            assertEquals(value, flyweightRO.wrap(buffer, 4, limit).unsigned16());
            assertEquals(value, buffer.getShort(5, FIELD_ORDER) & 0xFFFF);
        }
    }

    @Test
    public void shouldReadBackUnsigned32AsWritten()
    {
        for (long value : new long[] {0L, 1L, 0x12345678L, 0x7FFFFFFFL, 0x80000000L, 0xFEDCBA98L, 0xFFFFFFFFL})
        {
            int limit = flyweightRW.wrap(buffer, 4, 28).unsigned32((int) value).build().limit();

            assertEquals(value, flyweightRO.wrap(buffer, 4, limit).unsigned32());
            assertEquals(value, buffer.getInt(5, FIELD_ORDER) & 0xFFFF_FFFFL);
        }
    }

    @Test
    public void shouldReadBackUnsigned64AsWritten()
    {
        for (long value : new long[]
            {0L, 1L, 0x123456789ABCDEFL, 0x7FFFFFFFFFFFFFFFL, 0x8000000000000000L, 0xFEDCBA9876543210L, -1L})
        {
            int limit = flyweightRW.wrap(buffer, 4, 28).unsigned64(value).build().limit();

            assertEquals(value, flyweightRO.wrap(buffer, 4, limit).unsigned64());
        }
    }

    @Test
    public void shouldReadUnsigned16WrittenAsBytes()
    {
        buffer.putByte(4, (byte) 2);
        buffer.putShort(5, (short) 0xFEDC, FIELD_ORDER);

        assertEquals(0xFEDC, flyweightRO.wrap(buffer, 4, 28).unsigned16());
    }

    @Test
    public void shouldReadUnsigned32WrittenAsBytes()
    {
        buffer.putByte(4, (byte) 3);
        buffer.putInt(5, 0xFEDCBA98, FIELD_ORDER);

        assertEquals(0xFEDCBA98L, flyweightRO.wrap(buffer, 4, 28).unsigned32());
    }
}
