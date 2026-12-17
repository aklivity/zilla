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
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.OctetsFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * The segment flavor of octets only builds its value view when the value is asked for, so wrapping needs
 * nothing from the buffer beyond its segment.
 */
public class SegmentFlavorOctetsTest
{
    @Test
    public void shouldNotBuildValueViewWhenWrapping()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
        backing.putByte(5, (byte) 0x6b);
        final AtomicInteger viewCalls = new AtomicInteger();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.OctetsFW octets =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.OctetsFW()
                .wrap(counting(backing, viewCalls), 4, 12);

        assertEquals(8, octets.sizeof());
        assertEquals(0, viewCalls.get());

        final DirectBufferEx value = octets.value();

        assertEquals(8, value.capacity());
        assertEquals((byte) 0x6b, value.getByte(1));
    }

    @Test
    public void shouldBuildValueViewWhenWrappingWithBufferFlavor()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
        final AtomicInteger viewCalls = new AtomicInteger();

        new OctetsFW().wrap(counting(backing, viewCalls), 4, 12);

        assertEquals(true, viewCalls.get() > 0);
    }

    private static DirectBufferEx counting(
        DirectBufferEx delegate,
        AtomicInteger viewCalls)
    {
        return (DirectBufferEx) Proxy.newProxyInstance(
            SegmentFlavorOctetsTest.class.getClassLoader(),
            new Class<?>[] {DirectBufferEx.class},
            (proxy, method, args) ->
            {
                if (method.getName().equals("byteArray"))
                {
                    viewCalls.incrementAndGet();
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
