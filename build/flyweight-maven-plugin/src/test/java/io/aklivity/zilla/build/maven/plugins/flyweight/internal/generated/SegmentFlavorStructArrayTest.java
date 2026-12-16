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

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.PrimitiveIterator;
import java.util.Set;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.IntegerFixedArraysFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * The segment flavor of structs reads the elements of their fixed-size integer arrays through the segment, never
 * through the buffer accessors, and every element reads as the buffer flavor reads it.
 */
public class SegmentFlavorStructArrayTest
{
    private static final Set<String> PRIMITIVE_GETTERS =
        Set.of("getByte", "getChar", "getShort", "getInt", "getLong", "getFloat", "getDouble");

    @Test
    public void shouldReadFixedIntegerArraysThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(256), 16, 199);
        final int size = IntegerFixedArraysFWTest.setAllTestValues(backing, 4);

        final IntegerFixedArraysFW expected = new IntegerFixedArraysFW().wrap(backing, 4, 4 + size);
        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner.IntegerFixedArraysFW actual =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner.IntegerFixedArraysFW()
                .wrap(withoutPrimitiveGetters(backing), 4, 4 + size);

        assertEquals(drain(expected.uint8Array()), drain(actual.uint8Array()));
        assertEquals(drain(expected.uint16Array()), drain(actual.uint16Array()));
        assertEquals(drain(expected.uint24Array()), drain(actual.uint24Array()));
        assertEquals(drain(expected.uint32Array()), drain(actual.uint32Array()));
        assertEquals(drain(expected.uint64Array()), drain(actual.uint64Array()));
        assertEquals(drain(expected.int8Array()), drain(actual.int8Array()));
        assertEquals(drain(expected.int16Array()), drain(actual.int16Array()));
        assertEquals(drain(expected.int24Array()), drain(actual.int24Array()));
        assertEquals(drain(expected.int32Array()), drain(actual.int32Array()));
        assertEquals(drain(expected.int64Array()), drain(actual.int64Array()));
        assertFalse(drain(actual.int64Array()).isEmpty());
    }

    private static List<Long> drain(
        PrimitiveIterator<? extends Number, ?> iterator)
    {
        final List<Long> values = new ArrayList<>();
        while (iterator.hasNext())
        {
            values.add(iterator.next().longValue());
        }
        return values;
    }

    private static DirectBufferEx withoutPrimitiveGetters(
        DirectBufferEx delegate)
    {
        return (DirectBufferEx) Proxy.newProxyInstance(
            SegmentFlavorStructArrayTest.class.getClassLoader(),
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
