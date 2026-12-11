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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.Array8FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.String8FW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * The segment flavor of arrays reads its length and item count through the segment, reads the count once for a
 * whole iteration and only builds its items view when the items are asked for, so wrapping and iterating need
 * nothing from the buffer beyond its segment.
 */
public class SegmentFlavorArrayTest
{
    private static final Set<String> LENGTH_GETTERS = Set.of("getByte", "getShort", "getInt");

    @Test
    public void shouldIterateArray8ThroughSegment()
    {
        final UnsafeBufferEx backing = array8(8, 4);

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array8FW<
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW> array =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array8FW<>(
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW())
                .wrap(withoutLengthGetters(backing), 4, 32);

        assertEquals(17, array.length());
        assertEquals(2, array.fieldCount());
        assertEquals(22, array.limit());

        final List<String> items = new ArrayList<>();
        array.forEach(item -> items.add(item.asString()));
        assertEquals(List.of("symbolA", "symbolB"), items);
        assertTrue(array.anyMatch(item -> "symbolB".equals(item.asString())));
        assertEquals("symbolB", array.matchFirst(item -> "symbolB".equals(item.asString())).asString());
        assertNull(array.matchFirst(item -> "other".equals(item.asString())));
    }

    @Test
    public void shouldTryWrapArray8ThroughSegment()
    {
        final UnsafeBufferEx backing = array8(8, 4);

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array8FW<
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW> array =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array8FW<>(
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW());

        assertNotNull(array.tryWrap(withoutLengthGetters(backing), 4, 32));
        assertNull(array.tryWrap(withoutLengthGetters(backing), 4, 10));
    }

    @Test
    public void shouldNotBuildArrayItemsViewWhenWrapping()
    {
        final UnsafeBufferEx backing = array8(8, 4);
        final AtomicInteger viewCalls = new AtomicInteger();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array8FW<
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW> array =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array8FW<>(
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW())
                .wrap(counting(backing, viewCalls), 4, 32);

        assertEquals(0, viewCalls.get());
        assertEquals(17 - 1, array.items().capacity());
    }

    @Test
    public void shouldBuildArrayItemsViewWhenWrappingWithBufferFlavor()
    {
        final UnsafeBufferEx backing = array8(8, 4);
        final AtomicInteger viewCalls = new AtomicInteger();

        new Array8FW<>(new String8FW()).wrap(counting(backing, viewCalls), 4, 32);

        assertTrue(viewCalls.get() > 0);
    }

    @Test
    public void shouldIterateArray16ThroughSegment()
    {
        for (ByteOrder order : new ByteOrder[] {ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN})
        {
            final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 48);
            backing.putShort(4, (short) 18, order);
            backing.putShort(6, (short) 2, order);
            putString8(backing, 8, "symbolA");
            putString8(backing, 16, "symbolB");

            final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array16FW<
                io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW> array =
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array16FW<>(
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(), order)
                    .wrap(withoutLengthGetters(backing), 4, 40);

            assertEquals(order.toString(), 18, array.length());
            assertEquals(order.toString(), 2, array.fieldCount());
            assertEquals(order.toString(), 24, array.limit());

            final List<String> items = new ArrayList<>();
            array.forEach(item -> items.add(item.asString()));
            assertEquals(order.toString(), List.of("symbolA", "symbolB"), items);
        }
    }

    @Test
    public void shouldIterateArray32ThroughSegment()
    {
        for (ByteOrder order : new ByteOrder[] {ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN})
        {
            final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 48);
            backing.putInt(4, 20, order);
            backing.putInt(8, 2, order);
            putString8(backing, 12, "symbolA");
            putString8(backing, 20, "symbolB");

            final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array32FW<
                io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW> array =
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array32FW<>(
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(), order)
                    .wrap(withoutLengthGetters(backing), 4, 40);

            assertEquals(order.toString(), 20, array.length());
            assertEquals(order.toString(), 2, array.fieldCount());
            assertEquals(order.toString(), 28, array.limit());

            final List<String> items = new ArrayList<>();
            array.forEach(item -> items.add(item.asString()));
            assertEquals(order.toString(), List.of("symbolA", "symbolB"), items);
        }
    }

    private static UnsafeBufferEx array8(
        int adjustment,
        int offset)
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), adjustment, 48);
        backing.putByte(offset, (byte) 17);
        backing.putByte(offset + 1, (byte) 2);
        putString8(backing, offset + 2, "symbolA");
        putString8(backing, offset + 10, "symbolB");
        return backing;
    }

    private static void putString8(
        UnsafeBufferEx buffer,
        int offset,
        String value)
    {
        buffer.putByte(offset, (byte) value.length());
        buffer.putBytes(offset + 1, value.getBytes());
    }

    private static DirectBufferEx withoutLengthGetters(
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
        Consumer<String> observer)
    {
        return (DirectBufferEx) Proxy.newProxyInstance(
            SegmentFlavorArrayTest.class.getClassLoader(),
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
