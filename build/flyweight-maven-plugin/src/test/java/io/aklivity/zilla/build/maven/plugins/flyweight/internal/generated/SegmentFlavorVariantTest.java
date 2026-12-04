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

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.VariantEnumKindOfUint32FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.VariantEnumKindWithInt32FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.VariantUint8KindWithInt64TypeFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * The segment flavor of variants reads the kind and the primitive members through the segment, never through the
 * buffer accessors, and every member reads as the buffer flavor reads it.
 */
public class SegmentFlavorVariantTest
{
    private static final Set<String> PRIMITIVE_GETTERS =
        Set.of("getByte", "getChar", "getShort", "getInt", "getLong", "getFloat", "getDouble");

    @Test
    public void shouldReadVariantWithPrimitiveKindThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
        final VariantUint8KindWithInt64TypeFW.Builder builder = new VariantUint8KindWithInt64TypeFW.Builder();
        final VariantUint8KindWithInt64TypeFW expected = new VariantUint8KindWithInt64TypeFW();
        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
            .VariantUint8KindWithInt64TypeFW actual =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantUint8KindWithInt64TypeFW();

        int limit = builder.wrap(backing, 4, 28).setAsInt8(-100).build().limit();
        expected.wrap(backing, 4, limit);
        actual.wrap(withoutPrimitiveGetters(backing), 4, limit);
        assertEquals(expected.kind(), actual.kind());
        assertEquals(expected.getAsInt8(), actual.getAsInt8());

        limit = builder.wrap(backing, 4, 28).setAsInt16(30000).build().limit();
        expected.wrap(backing, 4, limit);
        actual.wrap(withoutPrimitiveGetters(backing), 4, limit);
        assertEquals(expected.kind(), actual.kind());
        assertEquals(expected.getAsInt16(), actual.getAsInt16());

        limit = builder.wrap(backing, 4, 28).setAsInt24(0x123456).build().limit();
        expected.wrap(backing, 4, limit);
        actual.wrap(withoutPrimitiveGetters(backing), 4, limit);
        assertEquals(expected.kind(), actual.kind());
        assertEquals(expected.getAsInt24(), actual.getAsInt24());

        limit = builder.wrap(backing, 4, 28).setAsInt32(1_000_000_000).build().limit();
        expected.wrap(backing, 4, limit);
        actual.wrap(withoutPrimitiveGetters(backing), 4, limit);
        assertEquals(expected.kind(), actual.kind());
        assertEquals(expected.getAsInt32(), actual.getAsInt32());

        limit = builder.wrap(backing, 4, 28).setAsInt64(-5_000_000_000L).build().limit();
        expected.wrap(backing, 4, limit);
        actual.wrap(withoutPrimitiveGetters(backing), 4, limit);
        assertEquals(expected.kind(), actual.kind());
        assertEquals(expected.getAsInt64(), actual.getAsInt64());
        assertEquals(-5_000_000_000L, actual.getAsInt64());
    }

    @Test
    public void shouldReadVariantWithEnumKindThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
        final VariantEnumKindWithInt32FW.Builder builder = new VariantEnumKindWithInt32FW.Builder();
        final VariantEnumKindWithInt32FW expected = new VariantEnumKindWithInt32FW();
        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
            .VariantEnumKindWithInt32FW actual =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantEnumKindWithInt32FW();

        int limit = builder.wrap(backing, 4, 28).setAsInt8(-8).build().limit();
        expected.wrap(backing, 4, limit);
        actual.wrap(withoutPrimitiveGetters(backing), 4, limit);
        assertEquals(expected.kind().toString(), actual.kind().toString());
        assertEquals(-8, actual.getAsInt8());

        limit = builder.wrap(backing, 4, 28).setAsInt16((short) -16).build().limit();
        expected.wrap(backing, 4, limit);
        actual.wrap(withoutPrimitiveGetters(backing), 4, limit);
        assertEquals(expected.kind().toString(), actual.kind().toString());
        assertEquals(-16, actual.getAsInt16());

        limit = builder.wrap(backing, 4, 28).setAsInt32(-32).build().limit();
        expected.wrap(backing, 4, limit);
        actual.wrap(withoutPrimitiveGetters(backing), 4, limit);
        assertEquals(expected.kind().toString(), actual.kind().toString());
        assertEquals(-32, actual.getAsInt32());
    }

    @Test
    public void shouldReadUnsignedVariantWithEnumKindThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
        final int limit = new VariantEnumKindOfUint32FW.Builder().wrap(backing, 4, 28).setAsUint32(0xfedcba98L).build().limit();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
            .VariantEnumKindOfUint32FW actual =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantEnumKindOfUint32FW().wrap(withoutPrimitiveGetters(backing), 4, limit);

        assertEquals("NI", actual.kind().toString());
        assertEquals(0xfedcba98L, actual.getAsUint32());
    }

    private static DirectBufferEx withoutPrimitiveGetters(
        DirectBufferEx delegate)
    {
        return (DirectBufferEx) Proxy.newProxyInstance(
            SegmentFlavorVariantTest.class.getClassLoader(),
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
