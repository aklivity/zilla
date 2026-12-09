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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.Set;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.String8FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.StringFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.ListFromVariantOfListFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.ListWithMissingFieldByteFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.listFixed.ListOfPrimitivesFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.listFixedNetwork.ListOfPrimitivesNetworkFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * The segment flavor of generated lists reads the physical length, the field count, the bitmask, the missing field
 * markers and the fixed-size fields through the segment, never through the buffer accessors, so a buffer whose
 * primitive getters are unusable still serves every field.
 */
public class SegmentFlavorGeneratedListTest
{
    private static final Set<String> PRIMITIVE_GETTERS =
        Set.of("getByte", "getChar", "getShort", "getInt", "getLong", "getFloat", "getDouble");

    @Test
    public void shouldReadListOfPrimitivesThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(256), 16, 128);
        final int limit = new ListOfPrimitivesFW.Builder().wrap(backing, 4, 100)
            .label("label")
            .small(200)
            .medium(60000)
            .count(0xfedcba98L)
            .total(-64L)
            .build()
            .limit();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.listFixed.ListOfPrimitivesFW list =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.listFixed.ListOfPrimitivesFW()
                .wrap(withoutPrimitiveGetters(backing), 4, limit);

        assertEquals(limit, list.limit());
        assertEquals(5, list.fieldCount());
        assertEquals("label", list.label().asString());
        assertEquals(200, list.small());
        assertEquals(60000, list.medium());
        assertEquals(0xfedcba98L, list.count());
        assertEquals(-64L, list.total());
    }

    @Test
    public void shouldReadNetworkListOfPrimitivesThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(256), 16, 128);
        final int limit = new ListOfPrimitivesNetworkFW.Builder().wrap(backing, 4, 100)
            .label("label")
            .small(200)
            .medium(60000)
            .count(0xfedcba98L)
            .total(-64L)
            .build()
            .limit();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.listFixedNetwork
            .ListOfPrimitivesNetworkFW list =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.listFixedNetwork
                .ListOfPrimitivesNetworkFW().wrap(withoutPrimitiveGetters(backing), 4, limit);

        assertEquals(limit, list.limit());
        assertEquals(5, list.fieldCount());
        assertEquals("label", list.label().asString());
        assertEquals(200, list.small());
        assertEquals(60000, list.medium());
        assertEquals(0xfedcba98L, list.count());
        assertEquals(-64L, list.total());
    }

    @Test
    public void shouldReadListWithMissingFieldByteThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(256), 16, 128);
        final int limit = new ListWithMissingFieldByteFW.Builder().wrap(backing, 4, 100)
            .variantOfString1(asStringFW("string1"))
            .variantOfUint(4000000000L)
            .build()
            .limit();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
            .ListWithMissingFieldByteFW list =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .ListWithMissingFieldByteFW().wrap(withoutPrimitiveGetters(backing), 4, limit);

        assertEquals(limit, list.limit());
        assertEquals("string1", list.variantOfString1().asString());
        assertFalse(list.hasVariantOfString2());
        assertEquals(4000000000L, list.variantOfUint());
        assertNotNull(list.tryWrap(withoutPrimitiveGetters(backing), 4, limit));
        assertNull(list.tryWrap(withoutPrimitiveGetters(backing), 4, limit - 1));
    }

    @Test
    public void shouldReadTemplateListWrittenWithBufferFlavorThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(256), 16, 128);
        final int limit = new ListFromVariantOfListFW.Builder().wrap(backing, 4, 100)
            .variantOfString1(asStringFW("string1"))
            .variantOfUint(4000000000L)
            .build()
            .limit();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
            .ListFromVariantOfListFW list =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .ListFromVariantOfListFW().wrap(backing, 4, limit);

        assertEquals(limit, list.limit());
        assertEquals("string1", list.variantOfString1().asString());
        assertFalse(list.hasVariantOfString2());
        assertEquals(4000000000L, list.variantOfUint());
        assertNotNull(list.tryWrap(backing, 4, limit));
        assertNull(list.tryWrap(backing, 4, limit - 1));
    }

    @Test
    public void shouldReadTemplateListWrittenWithSegmentFlavorThroughBuffer()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(256), 16, 128);
        final int limit =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .ListFromVariantOfListFW.Builder().wrap(backing, 4, 100)
            .variantOfString1(asSegmentStringFW("string1"))
            .variantOfUint(4000000000L)
            .build()
            .limit();

        final ListFromVariantOfListFW list = new ListFromVariantOfListFW().wrap(backing, 4, limit);

        assertEquals(limit, list.limit());
        assertEquals("string1", list.variantOfString1().asString());
        assertFalse(list.hasVariantOfString2());
        assertEquals(4000000000L, list.variantOfUint());
    }

    private static io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.StringFW asSegmentStringFW(
        String value)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(allocateDirect(Byte.SIZE + value.length()));
        return new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder()
            .wrap(buffer, 0, buffer.capacity()).set(value, UTF_8).build();
    }

    private static StringFW asStringFW(
        String value)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(allocateDirect(Byte.SIZE + value.length()));
        return new String8FW.Builder().wrap(buffer, 0, buffer.capacity()).set(value, UTF_8).build();
    }

    private static DirectBufferEx withoutPrimitiveGetters(
        DirectBufferEx delegate)
    {
        return (DirectBufferEx) Proxy.newProxyInstance(
            SegmentFlavorGeneratedListTest.class.getClassLoader(),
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
