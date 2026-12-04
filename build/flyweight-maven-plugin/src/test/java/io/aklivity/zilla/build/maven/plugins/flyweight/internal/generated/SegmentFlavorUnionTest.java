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

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.Set;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.UnionChildFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder.UnionUnsignedFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * The segment flavor of unions reads the kind and the primitive members through the segment, never through the buffer
 * accessors, and every member reads back as the buffer flavor wrote it.
 */
public class SegmentFlavorUnionTest
{
    private static final Set<String> PRIMITIVE_GETTERS =
        Set.of("getByte", "getChar", "getShort", "getInt", "getLong", "getFloat", "getDouble");

    @Test
    public void shouldReadUnsignedNetworkMembersThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);

        int limit = new UnionUnsignedFW.Builder().wrap(backing, 4, 28).unsigned8((byte) 0xff).build().limit();
        io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder.UnionUnsignedFW union =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder.UnionUnsignedFW()
                .wrap(withoutPrimitiveGetters(backing), 4, limit);
        assertEquals(1, union.kind());
        assertEquals(0xff, union.unsigned8());

        limit = new UnionUnsignedFW.Builder().wrap(backing, 4, 28).unsigned16((short) 0xfedc).build().limit();
        union.wrap(withoutPrimitiveGetters(backing), 4, limit);
        assertEquals(2, union.kind());
        assertEquals(0xfedc, union.unsigned16());

        limit = new UnionUnsignedFW.Builder().wrap(backing, 4, 28).unsigned32(0xfedcba98).build().limit();
        union.wrap(withoutPrimitiveGetters(backing), 4, limit);
        assertEquals(3, union.kind());
        assertEquals(0xfedcba98L, union.unsigned32());
    }

    @Test
    public void shouldReadSignedNativeMembersThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(256), 8, 200);
        final UnionChildFW.Builder builder = new UnionChildFW.Builder();

        int limit = builder.wrap(backing, 4, 190).fixed1(10).width8((byte) -8).build().limit();
        io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner.UnionChildFW union =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner.UnionChildFW()
                .wrap(withoutPrimitiveGetters(backing), 4, limit);
        assertEquals(8, union.kind());
        assertEquals((byte) -8, union.width8());

        limit = builder.wrap(backing, 4, 190).fixed1(10).width16((short) -16).build().limit();
        union.wrap(withoutPrimitiveGetters(backing), 4, limit);
        assertEquals(16, union.kind());
        assertEquals((short) -16, union.width16());

        limit = builder.wrap(backing, 4, 190).fixed1(10).width32(-32).build().limit();
        union.wrap(withoutPrimitiveGetters(backing), 4, limit);
        assertEquals(32, union.kind());
        assertEquals(-32, union.width32());
    }

    private static DirectBufferEx withoutPrimitiveGetters(
        DirectBufferEx delegate)
    {
        return (DirectBufferEx) Proxy.newProxyInstance(
            SegmentFlavorUnionTest.class.getClassLoader(),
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
