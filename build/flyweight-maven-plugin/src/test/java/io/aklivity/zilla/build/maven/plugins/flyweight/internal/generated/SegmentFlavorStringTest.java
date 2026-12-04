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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.ByteOrder;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.String8FW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * The segment flavor of string8 reads its length through the segment and only builds its value view when the
 * value is asked for, so wrapping needs nothing from the buffer beyond its segment.
 */
public class SegmentFlavorStringTest
{
    private static final Set<String> LENGTH_GETTERS = Set.of("getByte", "getShort", "getInt");

    @Test
    public void shouldReadString8LengthThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
        backing.putByte(4, (byte) 5);
        backing.putBytes(5, "hello".getBytes(UTF_8));

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW string =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW()
                .wrap(withoutByteAccessor(backing), 4, 20);

        assertEquals(5, string.length());
        assertEquals(10, string.limit());
        assertEquals("hello", string.asString());
    }

    @Test
    public void shouldReadNullString8ThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
        backing.putByte(4, (byte) -1);

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW string =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW()
                .wrap(withoutByteAccessor(backing), 4, 20);

        assertEquals(-1, string.length());
        assertEquals(5, string.limit());
        assertNull(string.asString());
        assertNull(string.value());
    }

    @Test
    public void shouldNotBuildValueViewWhenWrapping()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
        backing.putByte(4, (byte) 5);
        backing.putBytes(5, "hello".getBytes(UTF_8));
        final AtomicInteger viewCalls = new AtomicInteger();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW string =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW()
                .wrap(counting(backing, viewCalls), 4, 20);

        assertEquals(0, viewCalls.get());

        final DirectBufferEx value = string.value();

        assertEquals(5, value.capacity());
        assertEquals((byte) 'e', value.getByte(1));
        assertSame(value, string.value());
    }

    @Test
    public void shouldNotBuildValueViewWhenTryWrapping()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
        backing.putByte(4, (byte) 5);
        backing.putBytes(5, "hello".getBytes(UTF_8));
        final AtomicInteger viewCalls = new AtomicInteger();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW string =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW()
                .tryWrap(counting(backing, viewCalls), 4, 20);

        assertEquals(0, viewCalls.get());
        assertEquals(5, string.length());
        assertNull(new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW()
            .tryWrap(backing, 4, 8));
    }

    @Test
    public void shouldBuildValueViewWhenWrappingWithBufferFlavor()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
        backing.putByte(4, (byte) 5);
        backing.putBytes(5, "hello".getBytes(UTF_8));
        final AtomicInteger viewCalls = new AtomicInteger();

        new String8FW().wrap(counting(backing, viewCalls), 4, 20);

        assertTrue(viewCalls.get() > 0);
    }

    @Test
    public void shouldReadString16LengthThroughSegment()
    {
        for (ByteOrder order : new ByteOrder[] {ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN})
        {
            final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
            backing.putShort(4, (short) 5, order);
            backing.putBytes(6, "hello".getBytes(UTF_8));

            final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String16FW string =
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String16FW(order)
                    .wrap(withoutByteAccessor(backing), 4, 20);

            assertEquals(order.toString(), 5, string.length());
            assertEquals(order.toString(), 11, string.limit());
            assertEquals(order.toString(), "hello", string.asString());
        }
    }

    @Test
    public void shouldReadNullString16ThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
        backing.putShort(4, (short) -1, ByteOrder.BIG_ENDIAN);

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String16FW string =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String16FW(ByteOrder.BIG_ENDIAN)
                .wrap(withoutByteAccessor(backing), 4, 20);

        assertEquals(-1, string.length());
        assertNull(string.value());
    }

    @Test
    public void shouldNotBuildString16ValueViewWhenWrapping()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
        backing.putShort(4, (short) 5, ByteOrder.BIG_ENDIAN);
        backing.putBytes(6, "hello".getBytes(UTF_8));
        final AtomicInteger viewCalls = new AtomicInteger();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String16FW string =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String16FW(ByteOrder.BIG_ENDIAN)
                .wrap(counting(backing, viewCalls), 4, 20);

        assertEquals(0, viewCalls.get());
        assertEquals(5, string.value().capacity());
        assertEquals((byte) 'e', string.value().getByte(1));
    }

    @Test
    public void shouldReadString32LengthThroughSegment()
    {
        for (ByteOrder order : new ByteOrder[] {ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN})
        {
            final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
            backing.putInt(4, 5, order);
            backing.putBytes(8, "hello".getBytes(UTF_8));

            final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String32FW string =
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String32FW(order)
                    .wrap(withoutByteAccessor(backing), 4, 20);

            assertEquals(order.toString(), 5, string.length());
            assertEquals(order.toString(), 13, string.limit());
            assertEquals(order.toString(), "hello", string.asString());
        }
    }

    @Test
    public void shouldNotBuildString32ValueViewWhenWrapping()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
        backing.putInt(4, 5, ByteOrder.LITTLE_ENDIAN);
        backing.putBytes(8, "hello".getBytes(UTF_8));
        final AtomicInteger viewCalls = new AtomicInteger();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String32FW string =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String32FW(ByteOrder.LITTLE_ENDIAN)
                .wrap(counting(backing, viewCalls), 4, 20);

        assertEquals(0, viewCalls.get());
        assertEquals(5, string.value().capacity());
    }

    @Test
    public void shouldReadNullString32ThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
        backing.putInt(4, -1, ByteOrder.LITTLE_ENDIAN);

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String32FW string =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String32FW(ByteOrder.LITTLE_ENDIAN)
                .wrap(withoutByteAccessor(backing), 4, 20);

        assertEquals(-1, string.length());
        assertNull(string.value());
    }

    private static DirectBufferEx withoutByteAccessor(
        DirectBufferEx delegate)
    {
        return proxy(
            delegate,
            method ->
            {
                if (LENGTH_GETTERS.contains(method))
                {
                    throw new AssertionError("read through the buffer accessor " + method);
                }
            });
    }

    private static DirectBufferEx counting(
        DirectBufferEx delegate,
        AtomicInteger viewCalls)
    {
        return proxy(
            delegate,
            method ->
            {
                if (method.equals("byteArray"))
                {
                    viewCalls.incrementAndGet();
                }
            });
    }

    private static DirectBufferEx proxy(
        DirectBufferEx delegate,
        java.util.function.Consumer<String> observer)
    {
        return (DirectBufferEx) Proxy.newProxyInstance(
            SegmentFlavorStringTest.class.getClassLoader(),
            new Class<?>[] {DirectBufferEx.class},
            (proxy, method, args) ->
            {
                observer.accept(method.getName());

                try
                {
                    return method.invoke(delegate, args);
                }
                catch (InvocationTargetException ex)
                {
                    throw ex.getCause();
                }
            });
    }
}
