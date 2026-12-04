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

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.Map8FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.String8FW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * The segment flavor of maps reads its length and field count through the segment and only builds its entries view
 * when the entries are asked for, so wrapping and iterating need nothing from the buffer beyond its segment.
 */
public class SegmentFlavorMapTest
{
    private static final Set<String> LENGTH_GETTERS = Set.of("getByte", "getShort", "getInt");

    @Test
    public void shouldIterateMap8ThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 48);
        backing.putByte(4, (byte) 17);
        backing.putByte(5, (byte) 4);
        putEntries(backing, 6);

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map8FW<
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW,
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW> map =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map8FW<>(
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW())
                .wrap(withoutLengthGetters(backing), 4, 40);

        assertEquals(17, map.length());
        assertEquals(4, map.fieldCount());
        assertEquals(22, map.limit());

        final List<String> entries = new ArrayList<>();
        map.forEach((key, value) -> entries.add(key.asString() + "=" + value.asString()));
        assertEquals(List.of("k1=v1v1", "k2=v2v2"), entries);
    }

    @Test
    public void shouldTryWrapMap8ThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 48);
        backing.putByte(4, (byte) 17);
        backing.putByte(5, (byte) 4);
        putEntries(backing, 6);

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map8FW<
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW,
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW> map =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map8FW<>(
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW());

        assertNotNull(map.tryWrap(withoutLengthGetters(backing), 4, 40));
        assertNull(map.tryWrap(withoutLengthGetters(backing), 4, 12));
    }

    @Test
    public void shouldNotBuildMapEntriesViewWhenWrapping()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 48);
        backing.putByte(4, (byte) 17);
        backing.putByte(5, (byte) 4);
        putEntries(backing, 6);
        final AtomicInteger viewCalls = new AtomicInteger();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map8FW<
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW,
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW> map =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map8FW<>(
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW())
                .wrap(counting(backing, viewCalls), 4, 40);

        assertEquals(0, viewCalls.get());
        assertEquals(16, map.entries().capacity());
    }

    @Test
    public void shouldBuildMapEntriesViewWhenWrappingWithBufferFlavor()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 48);
        backing.putByte(4, (byte) 17);
        backing.putByte(5, (byte) 4);
        putEntries(backing, 6);
        final AtomicInteger viewCalls = new AtomicInteger();

        new Map8FW<>(new String8FW(), new String8FW()).wrap(counting(backing, viewCalls), 4, 40);

        assertTrue(viewCalls.get() > 0);
    }

    @Test
    public void shouldIterateMap16ThroughSegment()
    {
        for (ByteOrder order : new ByteOrder[] {ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN})
        {
            final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 48);
            backing.putShort(4, (short) 18, order);
            backing.putShort(6, (short) 4, order);
            putEntries(backing, 8);

            final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map16FW<
                io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW,
                io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW> map =
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map16FW<>(
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(),
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(), order)
                    .wrap(withoutLengthGetters(backing), 4, 40);

            assertEquals(order.toString(), 18, map.length());
            assertEquals(order.toString(), 4, map.fieldCount());
            assertEquals(order.toString(), 24, map.limit());

            final List<String> entries = new ArrayList<>();
            map.forEach((key, value) -> entries.add(key.asString() + "=" + value.asString()));
            assertEquals(order.toString(), List.of("k1=v1v1", "k2=v2v2"), entries);
        }
    }

    @Test
    public void shouldIterateMap32ThroughSegment()
    {
        for (ByteOrder order : new ByteOrder[] {ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN})
        {
            final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 48);
            backing.putInt(4, 20, order);
            backing.putInt(8, 4, order);
            putEntries(backing, 12);

            final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map32FW<
                io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW,
                io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW> map =
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map32FW<>(
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(),
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(), order)
                    .wrap(withoutLengthGetters(backing), 4, 40);

            assertEquals(order.toString(), 20, map.length());
            assertEquals(order.toString(), 4, map.fieldCount());
            assertEquals(order.toString(), 28, map.limit());

            final List<String> entries = new ArrayList<>();
            map.forEach((key, value) -> entries.add(key.asString() + "=" + value.asString()));
            assertEquals(order.toString(), List.of("k1=v1v1", "k2=v2v2"), entries);
        }
    }

    private static void putEntries(
        UnsafeBufferEx buffer,
        int offset)
    {
        putString8(buffer, offset, "k1");
        putString8(buffer, offset + 3, "v1v1");
        putString8(buffer, offset + 8, "k2");
        putString8(buffer, offset + 11, "v2v2");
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
            SegmentFlavorMapTest.class.getClassLoader(),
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
