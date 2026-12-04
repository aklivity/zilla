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

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.Set;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.Varint32FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.Varint64FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.Varuint32FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.Varuint32nFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * The segment flavor of the variable-length integers reads every byte through the segment, so a buffer whose
 * primitive getters are unusable still serves them, and each value reads as the buffer flavor reads it.
 */
public class SegmentFlavorVarintTest
{
    private static final Set<String> PRIMITIVE_GETTERS = Set.of("getByte", "getInt", "getLong");

    private static final int[] INTS = {0, 1, -1, 63, -64, 64, 300, -300, 1 << 20, Integer.MAX_VALUE, Integer.MIN_VALUE};
    private static final long[] LONGS = {0L, 1L, -1L, 300L, -300L, 1L << 40, Long.MAX_VALUE, Long.MIN_VALUE};

    @Test
    public void shouldReadVarint32ThroughSegment()
    {
        for (int value : INTS)
        {
            final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
            final int limit = new Varint32FW.Builder().wrap(backing, 4, 24).set(value).build().limit();

            final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Varint32FW varint =
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Varint32FW()
                    .wrap(withoutPrimitiveGetters(backing), 4, 24);

            assertEquals("value " + value, value, varint.value());
            assertEquals("limit " + value, limit, varint.limit());
        }
    }

    @Test
    public void shouldTryWrapVarint32ThroughSegment()
    {
        for (int value : INTS)
        {
            final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
            new Varint32FW.Builder().wrap(backing, 4, 24).set(value).build();

            final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Varint32FW varint =
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Varint32FW()
                    .tryWrap(withoutPrimitiveGetters(backing), 4, 24);

            assertNotNull("tryWrap " + value, varint);
            assertEquals("value " + value, value, varint.value());
        }
    }

    @Test
    public void shouldReadVarint64ThroughSegment()
    {
        for (long value : LONGS)
        {
            final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
            final int limit = new Varint64FW.Builder().wrap(backing, 4, 24).set(value).build().limit();

            final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Varint64FW varint =
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Varint64FW()
                    .wrap(withoutPrimitiveGetters(backing), 4, 24);

            assertEquals("value " + value, value, varint.value());
            assertEquals("limit " + value, limit, varint.limit());

            assertNotNull("tryWrap " + value,
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Varint64FW()
                    .tryWrap(withoutPrimitiveGetters(backing), 4, 24));
        }
    }

    @Test
    public void shouldReadVaruint32ThroughSegment()
    {
        for (int value : new int[] {0, 1, 127, 128, 300, 1 << 20, Integer.MAX_VALUE})
        {
            final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
            final int limit = new Varuint32FW.Builder().wrap(backing, 4, 24).set(value).build().limit();

            final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Varuint32FW varint =
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Varuint32FW()
                    .wrap(withoutPrimitiveGetters(backing), 4, 24);

            assertEquals("value " + value, value, varint.value());
            assertEquals("limit " + value, limit, varint.limit());
        }
    }

    @Test
    public void shouldReadVaruint32nThroughSegment()
    {
        for (int value : new int[] {0, 1, 127, 128, 300, 1 << 20})
        {
            final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
            final int limit = new Varuint32nFW.Builder().wrap(backing, 4, 24).set(value).build().limit();
            final int expected = new Varuint32nFW().wrap(backing, 4, 24).value();

            final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Varuint32nFW varint =
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Varuint32nFW()
                    .wrap(withoutPrimitiveGetters(backing), 4, 24);

            assertEquals("value " + value, expected, varint.value());
            assertEquals("limit " + value, limit, varint.limit());
        }
    }

    private static DirectBufferEx withoutPrimitiveGetters(
        DirectBufferEx delegate)
    {
        return (DirectBufferEx) Proxy.newProxyInstance(
            SegmentFlavorVarintTest.class.getClassLoader(),
            new Class<?>[] {DirectBufferEx.class},
            (proxy, method, args) ->
            {
                if (PRIMITIVE_GETTERS.contains(method.getName()))
                {
                    throw new AssertionError("read through the buffer accessor " + method.getName());
                }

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
