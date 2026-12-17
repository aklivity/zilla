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

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.fixed.FixedNativeFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.fixedNetwork.FixedNetworkFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * The segment flavor reads fixed-size struct fields through the segment, never through the buffer accessors,
 * so a buffer whose primitive accessors are unusable still serves every field.
 */
public class SegmentFlavorStructTest
{
    private static final Set<String> PRIMITIVE_GETTERS =
        Set.of("getByte", "getChar", "getShort", "getInt", "getLong", "getFloat", "getDouble");

    @Test
    public void shouldReadFixedNativeFieldsThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(128), 16, 64);
        new FixedNativeFW.Builder()
            .wrap(backing, 0, backing.capacity())
            .signed8((byte) -8)
            .unsigned8(200)
            .signed16((short) -16)
            .unsigned16(60000)
            .signed24(-24)
            .unsigned24(0x123456)
            .signed32(-32)
            .unsigned32(0xfedcba98L)
            .signed64(-64L)
            .unsigned64(0x0102030405060708L)
            .build();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedNativeFW fixed =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedNativeFW()
                .wrap(withoutPrimitiveAccessors(backing), 0, backing.capacity());

        assertEquals(-8, fixed.signed8());
        assertEquals(200, fixed.unsigned8());
        assertEquals(-16, fixed.signed16());
        assertEquals(60000, fixed.unsigned16());
        assertEquals(-24, fixed.signed24());
        assertEquals(0x123456, fixed.unsigned24());
        assertEquals(-32, fixed.signed32());
        assertEquals(0xfedcba98L, fixed.unsigned32());
        assertEquals(-64L, fixed.signed64());
        assertEquals(0x0102030405060708L, fixed.unsigned64());
    }

    @Test
    public void shouldReadFixedNetworkFieldsThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(128), 16, 64);
        new FixedNetworkFW.Builder()
            .wrap(backing, 0, backing.capacity())
            .signed8((byte) -8)
            .unsigned8(200)
            .signed16((short) -16)
            .unsigned16(60000)
            .signed24(24)
            .unsigned24(0xabcdef)
            .signed32(-32)
            .unsigned32(0xfedcba98L)
            .signed64(-64L)
            .unsigned64(0x0102030405060708L)
            .build();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixedNetwork.FixedNetworkFW fixed =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixedNetwork.FixedNetworkFW()
                .wrap(withoutPrimitiveAccessors(backing), 0, backing.capacity());

        assertEquals(-8, fixed.signed8());
        assertEquals(200, fixed.unsigned8());
        assertEquals(-16, fixed.signed16());
        assertEquals(60000, fixed.unsigned16());
        assertEquals(24, fixed.signed24());
        assertEquals(0xabcdef, fixed.unsigned24());
        assertEquals(-32, fixed.signed32());
        assertEquals(0xfedcba98L, fixed.unsigned32());
        assertEquals(-64L, fixed.signed64());
        assertEquals(0x0102030405060708L, fixed.unsigned64());
    }

    private static DirectBufferEx withoutPrimitiveAccessors(
        DirectBufferEx delegate)
    {
        return (DirectBufferEx) Proxy.newProxyInstance(
            SegmentFlavorStructTest.class.getClassLoader(),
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
