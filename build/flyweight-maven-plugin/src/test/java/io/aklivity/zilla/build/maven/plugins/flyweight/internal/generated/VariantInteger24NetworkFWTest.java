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

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder.VariantUint8KindOfUint64FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder.VariantUint8KindWithInt64TypeFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class VariantInteger24NetworkFWTest
{
    private static final ByteOrder FIELD_ORDER = ByteOrder.BIG_ENDIAN;
    private static final int[] UNSIGNED_VALUES = {0, 1, 0x123456, 0x7FFFFF, 0x800000, 0x800001, 0xFFFFFF};
    private static final int[] SIGNED_VALUES = {0, 1, 0x123456, 0x7FFFFF, -0x800000, -0x7FFFFF, -1, -0x123456};

    private final MutableDirectBufferEx buffer = new UnsafeBufferEx(allocateDirect(32));
    private final VariantUint8KindWithInt64TypeFW.Builder int24RW = new VariantUint8KindWithInt64TypeFW.Builder();
    private final VariantUint8KindWithInt64TypeFW int24RO = new VariantUint8KindWithInt64TypeFW();
    private final VariantUint8KindOfUint64FW.Builder uint24RW = new VariantUint8KindOfUint64FW.Builder();
    private final VariantUint8KindOfUint64FW uint24RO = new VariantUint8KindOfUint64FW();

    @Test
    public void shouldReadBackInt24AsWritten()
    {
        for (int value : SIGNED_VALUES)
        {
            int limit = int24RW.wrap(buffer, 4, 28).setAsInt24(value).build().limit();

            assertEquals(value, int24RO.wrap(buffer, 4, limit).getAsInt24());
            assertEquals(value, int24RO.get());
        }
    }

    @Test
    public void shouldReadBackUint24AsWritten()
    {
        for (int value : UNSIGNED_VALUES)
        {
            int limit = uint24RW.wrap(buffer, 4, 28).setAsUint24(value).build().limit();

            assertEquals(value, uint24RO.wrap(buffer, 4, limit).getAsUint24());
            assertEquals(value, uint24RO.get());
        }
    }

    @Test
    public void shouldWriteInt24InDeclaredByteOrder()
    {
        for (int value : SIGNED_VALUES)
        {
            int24RW.wrap(buffer, 4, 28).setAsInt24(value).build();

            assertEquals(value, readBytes(5, false));
        }
    }

    @Test
    public void shouldWriteUint24InDeclaredByteOrder()
    {
        for (int value : UNSIGNED_VALUES)
        {
            uint24RW.wrap(buffer, 4, 28).setAsUint24(value).build();

            assertEquals(value, readBytes(5, true));
        }
    }

    @Test
    public void shouldReadInt24WrittenAsBytes()
    {
        for (int value : SIGNED_VALUES)
        {
            buffer.putByte(4, (byte) 0x50);
            putBytes(5, value);
            int limit = int24RO.wrap(buffer, 4, 28).limit();

            assertEquals(value, int24RO.getAsInt24());
            assertEquals(4 + Byte.BYTES + Integer.BYTES, limit);
        }
    }

    @Test
    public void shouldReadUint24WrittenAsBytes()
    {
        for (int value : UNSIGNED_VALUES)
        {
            buffer.putByte(4, (byte) 0x50);
            putBytes(5, value);
            uint24RO.wrap(buffer, 4, 28);

            assertEquals(value, uint24RO.getAsUint24());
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
        return (unsigned ? high & 0xff : high) << 16 | middle << 8 | low & 0xff;
    }
}
