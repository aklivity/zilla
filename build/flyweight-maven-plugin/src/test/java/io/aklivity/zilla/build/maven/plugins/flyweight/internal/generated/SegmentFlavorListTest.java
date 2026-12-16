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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.ByteOrder;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.List8FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.ListWithMissingFieldByteOfMixedFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.ListWithMissingFieldByteOfPrimitivesFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.ListWithMissingFieldByteOfStringsFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * The segment flavor of lists reads its length and field count through the segment and only builds its fields view
 * when the fields are asked for, so wrapping needs nothing from the buffer beyond its segment.
 */
public class SegmentFlavorListTest
{
    @Test
    public void shouldReadListWithMissingFieldByteOfStringsThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(256), 16, 128);
        final int limit = new ListWithMissingFieldByteOfStringsFW.Builder().wrap(backing, 4, 100)
            .field0("string0")
            .field2("string2")
            .build()
            .limit();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
            .ListWithMissingFieldByteOfStringsFW list =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .ListWithMissingFieldByteOfStringsFW().wrap(withoutLengthGetters(backing), 4, limit);

        assertEquals(limit, list.limit());
        assertEquals(3, list.fieldCount());
        assertEquals("string0", list.field0().asString());
        assertFalse(list.hasField1());
        assertEquals("string2", list.field2().asString());
        assertNotNull(list.tryWrap(withoutLengthGetters(backing), 4, limit));
        assertNull(list.tryWrap(withoutLengthGetters(backing), 4, limit - 1));
    }

    @Test
    public void shouldReadListWithMissingFieldByteOfPrimitivesThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(256), 16, 128);
        final int limit = new ListWithMissingFieldByteOfPrimitivesFW.Builder().wrap(backing, 4, 100)
            .field0(0xFEDC)
            .field2(0x1234)
            .build()
            .limit();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
            .ListWithMissingFieldByteOfPrimitivesFW list =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .ListWithMissingFieldByteOfPrimitivesFW().wrap(withoutLengthGetters(backing), 4, limit);

        assertEquals(limit, list.limit());
        assertEquals(3, list.fieldCount());
        assertEquals(0xFEDC, list.field0());
        assertFalse(list.hasField1());
        assertEquals(0x1234, list.field2());
        assertNotNull(list.tryWrap(withoutLengthGetters(backing), 4, limit));
        assertNull(list.tryWrap(withoutLengthGetters(backing), 4, limit - 1));
    }

    @Test
    public void shouldReadListWithMissingFieldByteOfMixedThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(256), 16, 128);
        final int limit = new ListWithMissingFieldByteOfMixedFW.Builder().wrap(backing, 4, 100)
            .field0("string0")
            .field2("string2")
            .field3(0xFEDCBA98L)
            .build()
            .limit();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
            .ListWithMissingFieldByteOfMixedFW list =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .ListWithMissingFieldByteOfMixedFW().wrap(withoutLengthGetters(backing), 4, limit);

        assertEquals(limit, list.limit());
        assertEquals(4, list.fieldCount());
        assertEquals("string0", list.field0().asString());
        assertFalse(list.hasField1());
        assertEquals("string2", list.field2().asString());
        assertEquals(0xFEDCBA98L, list.field3());
        assertFalse(list.hasField4());
        assertNotNull(list.tryWrap(withoutLengthGetters(backing), 4, limit));
        assertNull(list.tryWrap(withoutLengthGetters(backing), 4, limit - 1));
    }

    private static final Set<String> LENGTH_GETTERS = Set.of("getByte", "getShort", "getInt");

    @Test
    public void shouldReadList8ThroughSegment()
    {
        final UnsafeBufferEx backing = list8();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.List8FW list =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.List8FW()
                .wrap(withoutLengthGetters(backing), 4, 24);

        assertEquals(5, list.length());
        assertEquals(2, list.fieldCount());
        assertEquals(10, list.limit());
        assertNotNull(list.tryWrap(withoutLengthGetters(backing), 4, 24));
        assertNull(list.tryWrap(withoutLengthGetters(backing), 4, 8));
    }

    @Test
    public void shouldReadUnsignedList8LengthAndCountThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(512), 8, 400);
        backing.putByte(4, (byte) 200);
        backing.putByte(5, (byte) 150);

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.List8FW list =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.List8FW()
                .wrap(withoutLengthGetters(backing), 4, 300);

        assertEquals(200, list.length());
        assertEquals(150, list.fieldCount());
    }

    @Test
    public void shouldNotBuildListFieldsViewWhenWrapping()
    {
        final UnsafeBufferEx backing = list8();
        final AtomicInteger viewCalls = new AtomicInteger();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.List8FW list =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.List8FW()
                .wrap(counting(backing, viewCalls), 4, 24);

        assertEquals(0, viewCalls.get());
        assertEquals(4, list.fields().capacity());
        assertEquals((byte) 0x33, list.fields().getByte(2));
    }

    @Test
    public void shouldBuildListFieldsViewWhenWrappingWithBufferFlavor()
    {
        final UnsafeBufferEx backing = list8();
        final AtomicInteger viewCalls = new AtomicInteger();

        new List8FW().wrap(counting(backing, viewCalls), 4, 24);

        assertTrue(viewCalls.get() > 0);
    }

    @Test
    public void shouldReadList32ThroughSegment()
    {
        for (ByteOrder order : new ByteOrder[] {ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN})
        {
            final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 48);
            backing.putInt(4, 8, order);
            backing.putInt(8, 2, order);
            backing.putBytes(12, new byte[] {0x11, 0x22, 0x33, 0x44});

            final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.List32FW list =
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.List32FW(order)
                    .wrap(withoutLengthGetters(backing), 4, 32);

            assertEquals(order.toString(), 8, list.length());
            assertEquals(order.toString(), 2, list.fieldCount());
            assertEquals(order.toString(), 16, list.limit());
            assertEquals(order.toString(), 4, list.fields().capacity());
        }
    }

    private static UnsafeBufferEx list8()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 48);
        backing.putByte(4, (byte) 5);
        backing.putByte(5, (byte) 2);
        backing.putBytes(6, new byte[] {0x11, 0x22, 0x33, 0x44});
        return backing;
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
            SegmentFlavorListTest.class.getClassLoader(),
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
