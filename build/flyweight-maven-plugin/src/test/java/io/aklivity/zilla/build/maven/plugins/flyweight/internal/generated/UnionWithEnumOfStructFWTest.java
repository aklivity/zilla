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

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.EnumWithInt8;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.IntegersFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.UnionWithEnumOfStructFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class UnionWithEnumOfStructFWTest
{
    private final MutableDirectBufferEx buffer;
    {
        UnsafeBufferEx unsafe = new UnsafeBufferEx(allocateDirect(200));
        unsafe.setMemory(0, unsafe.capacity(), (byte) 0xab);
        buffer = unsafe;
    }

    private final UnionWithEnumOfStructFW.Builder flyweightRW = new UnionWithEnumOfStructFW.Builder();
    private final UnionWithEnumOfStructFW flyweightRO = new UnionWithEnumOfStructFW();

    @Test
    public void shouldSetStructWithFlyweight()
    {
        IntegersFW integers = new IntegersFW.Builder()
            .wrap(buffer, 100, 160)
            .unsigned8(0x12)
            .unsigned16(0x1234)
            .build();

        int limit = flyweightRW.wrap(buffer, 10, 90)
            .integers(integers)
            .build()
            .limit();

        UnionWithEnumOfStructFW union = flyweightRO.wrap(buffer, 10, limit);
        assertEquals(EnumWithInt8.ONE, union.kind());
        assertEquals(0x12, union.integers().unsigned8());
        assertEquals(0x1234, union.integers().unsigned16());
        assertEquals(10 + Byte.BYTES + integers.sizeof(), limit);
    }

    @Test
    public void shouldSetStructWithMutator()
    {
        int limit = flyweightRW.wrap(buffer, 10, 90)
            .integers(i -> i.unsigned8(0x12).unsigned16(0x1234))
            .build()
            .limit();

        UnionWithEnumOfStructFW union = flyweightRO.wrap(buffer, 10, limit);
        assertEquals(EnumWithInt8.ONE, union.kind());
        assertEquals(0x12, union.integers().unsigned8());
        assertEquals(0x1234, union.integers().unsigned16());
    }
}
