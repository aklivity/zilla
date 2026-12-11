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

import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.nio.ByteBuffer.allocateDirect;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Flyweight;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class FlyweightSegmentTest
{
    private final class TestFlyweight extends Flyweight
    {
        @Override
        public int limit()
        {
            return maxLimit();
        }

        @Override
        public Flyweight wrap(
            DirectBufferEx buffer,
            int offset,
            int maxLimit)
        {
            return super.wrap(buffer, offset, maxLimit);
        }

        long baseOf()
        {
            return base();
        }
    }

    private final TestFlyweight flyweight = new TestFlyweight();

    @Test
    public void shouldResolveBaseFromBufferWrapAdjustmentEx()
    {
        final UnsafeBufferEx window = new UnsafeBufferEx(allocateDirect(128), 16, 64);
        window.putByte(4, (byte) 0x5a);

        flyweight.wrap(window, 4, 20);

        assertEquals(window.wrapAdjustmentEx(), flyweight.baseOf());
        assertSame(window.segment(), flyweight.segment());
        assertEquals((byte) 0x5a, flyweight.segment().get(JAVA_BYTE, flyweight.baseOf() + flyweight.offset()));
    }

    @Test
    public void shouldResolveBaseWhenTryWrapping()
    {
        final UnsafeBufferEx window = new UnsafeBufferEx(allocateDirect(128), 16, 64);

        assertSame(flyweight, flyweight.tryWrap(window, 4, 20));
        assertEquals(window.wrapAdjustmentEx(), flyweight.baseOf());
        assertNull(flyweight.tryWrap(window, 8, 4));
    }

    @Test
    public void shouldWrapSegment()
    {
        final MemorySegment segment = Arena.ofAuto().allocate(64);
        segment.set(JAVA_BYTE, 8, (byte) 0x4d);

        flyweight.wrapEx(segment, 4, 20);

        assertEquals(4, flyweight.offset());
        assertEquals(20, flyweight.limit());
        assertEquals(0L, flyweight.baseOf());
        assertNotNull(flyweight.buffer());
        assertEquals((byte) 0x4d, flyweight.buffer().getByte(8));
        assertEquals((byte) 0x4d, flyweight.segment().get(JAVA_BYTE, flyweight.baseOf() + 8));
    }

    @Test
    public void shouldTryWrapSegment()
    {
        final MemorySegment segment = Arena.ofAuto().allocate(64);

        assertSame(flyweight, flyweight.tryWrapEx(segment, 4, 20));
        assertNull(flyweight.tryWrapEx(segment, 8, 4));
    }

    @Test(expected = IndexOutOfBoundsException.class)
    public void shouldFailToWrapSegmentWhenOffsetExceedsMaxLimit()
    {
        flyweight.wrapEx(Arena.ofAuto().allocate(64), 8, 4);
    }

    @Test
    public void shouldVisitSegment()
    {
        final Flyweight.VisitorEx<Integer> visitor = (segment, offset, maxLimit) -> offset + maxLimit;

        assertEquals(24, (int) visitor.visit(Arena.ofAuto().allocate(8), 4, 20));
    }

    @Test
    public void shouldHashBytesThroughSegment()
    {
        final UnsafeBufferEx window = new UnsafeBufferEx(allocateDirect(128), 16, 64);
        int expected = 1;
        for (int index = 4; index < 20; index++)
        {
            window.putByte(index, (byte) (index * 7 - 100));
            expected = 31 * expected + window.getByte(index);
        }

        flyweight.wrap((DirectBufferEx) Proxy.newProxyInstance(
            FlyweightSegmentTest.class.getClassLoader(),
            new Class<?>[] {DirectBufferEx.class},
            (proxy, method, args) ->
            {
                if (method.getName().equals("getByte"))
                {
                    throw new AssertionError("read through the buffer accessor getByte");
                }

                try
                {
                    return method.invoke(window, args);
                }
                catch (InvocationTargetException ex)
                {
                    throw ex.getCause();
                }
            }), 4, 20);

        assertEquals(expected, flyweight.hashCode());
    }
}
