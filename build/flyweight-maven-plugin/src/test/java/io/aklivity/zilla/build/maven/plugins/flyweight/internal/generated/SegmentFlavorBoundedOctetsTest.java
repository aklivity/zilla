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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.ByteOrder;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.BoundedOctets16FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.BoundedOctets32FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.BoundedOctets8FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.VarStringFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * The segment flavor of bounded octets reads its length through the segment and, like varstring, only builds its
 * value view when the value is asked for, so wrapping needs nothing from the buffer beyond its segment.
 */
public class SegmentFlavorBoundedOctetsTest
{
    private static final Set<String> LENGTH_GETTERS = Set.of("getByte", "getShort", "getInt");

    private static final byte[] VALUE = {0x11, 0x22, 0x33, 0x44, 0x55};

    @Test
    public void shouldReadBoundedOctets8LengthThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
        final int limit = new BoundedOctets8FW.Builder().wrap(backing, 4, 24)
            .set(new UnsafeBufferEx(VALUE), 0, VALUE.length).build().limit();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.BoundedOctets8FW octets =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.BoundedOctets8FW()
                .wrap(withoutLengthGetters(backing), 4, 24);

        assertEquals(VALUE.length, octets.length());
        assertEquals(limit, octets.limit());
        assertNotNull(octets.tryWrap(withoutLengthGetters(backing), 4, 24));
        assertNull(octets.tryWrap(withoutLengthGetters(backing), 4, 6));
    }

    @Test
    public void shouldReadBoundedOctets16LengthThroughSegment()
    {
        for (ByteOrder order : new ByteOrder[] {ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN})
        {
            final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
            final int limit = new BoundedOctets16FW.Builder(order).wrap(backing, 4, 24)
                .set(new UnsafeBufferEx(VALUE), 0, VALUE.length).build().limit();

            final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.BoundedOctets16FW octets =
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.BoundedOctets16FW(order)
                    .wrap(withoutLengthGetters(backing), 4, 24);

            assertEquals(order.toString(), VALUE.length, octets.length());
            assertEquals(order.toString(), limit, octets.limit());
        }
    }

    @Test
    public void shouldReadBoundedOctets32LengthThroughSegment()
    {
        for (ByteOrder order : new ByteOrder[] {ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN})
        {
            final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
            final int limit = new BoundedOctets32FW.Builder(order).wrap(backing, 4, 24)
                .set(new UnsafeBufferEx(VALUE), 0, VALUE.length).build().limit();

            final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.BoundedOctets32FW octets =
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.BoundedOctets32FW(order)
                    .wrap(withoutLengthGetters(backing), 4, 24);

            assertEquals(order.toString(), VALUE.length, octets.length());
            assertEquals(order.toString(), limit, octets.limit());
        }
    }

    @Test
    public void shouldNotBuildBoundedOctetsValueViewWhenWrapping()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
        new BoundedOctets8FW.Builder().wrap(backing, 4, 24).set(new UnsafeBufferEx(VALUE), 0, VALUE.length).build();
        final AtomicInteger viewCalls = new AtomicInteger();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.BoundedOctets8FW octets =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.BoundedOctets8FW()
                .wrap(counting(backing, viewCalls), 4, 24);

        assertEquals(0, viewCalls.get());
        assertEquals(VALUE.length, octets.value().capacity());
        assertEquals((byte) 0x33, octets.value().getByte(2));
    }

    @Test
    public void shouldNotBuildVarStringValueViewWhenWrapping()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
        new VarStringFW.Builder().wrap(backing, 4, 24).set("hello", UTF_8).build();
        final AtomicInteger viewCalls = new AtomicInteger();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.VarStringFW string =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.VarStringFW()
                .wrap(counting(backing, viewCalls), 4, 24);

        assertEquals(0, viewCalls.get());
        assertEquals(5, string.length());
        assertEquals(5, string.value().capacity());
        assertEquals("hello", string.asString());
    }

    @Test
    public void shouldBuildValueViewWhenWrappingBoundedOctetsWithBufferFlavor()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
        new BoundedOctets8FW.Builder().wrap(backing, 4, 24).set(new UnsafeBufferEx(VALUE), 0, VALUE.length).build();
        final AtomicInteger viewCalls = new AtomicInteger();

        new BoundedOctets8FW().wrap(counting(backing, viewCalls), 4, 24);

        assertEquals(true, viewCalls.get() > 0);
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
            SegmentFlavorBoundedOctetsTest.class.getClassLoader(),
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
