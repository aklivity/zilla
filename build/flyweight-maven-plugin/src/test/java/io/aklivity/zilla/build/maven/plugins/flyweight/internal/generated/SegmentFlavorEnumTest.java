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
import static org.junit.Assert.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Set;

import org.junit.Test;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * The segment flavor of enums reads the value of every integral enum through the segment, never through the buffer
 * accessors, and every constant reads back as the constant the buffer flavor wrote.
 */
public class SegmentFlavorEnumTest
{
    private static final String BUFFER_PACKAGE = "io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner";
    private static final String SEGMENT_PACKAGE =
        "io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner";

    private static final List<String> ENUMS = List.of(
        "EnumWithInt8",
        "EnumWithInt16",
        "EnumWithInt32",
        "EnumWithInt64",
        "EnumWithUint8",
        "EnumWithUint16",
        "EnumWithUint32",
        "EnumWithUint64");

    private static final Set<String> PRIMITIVE_GETTERS =
        Set.of("getByte", "getChar", "getShort", "getInt", "getLong", "getFloat", "getDouble");

    @Test
    public void shouldReadEveryEnumConstantThroughSegment() throws Exception
    {
        int compared = 0;

        for (String name : ENUMS)
        {
            final Class<?> bufferEnum = Class.forName(BUFFER_PACKAGE + "." + name);
            final Class<?> bufferFlyweight = Class.forName(BUFFER_PACKAGE + "." + name + "FW");
            final Class<?> bufferBuilder = Class.forName(BUFFER_PACKAGE + "." + name + "FW$Builder");
            final Class<?> segmentFlyweight = Class.forName(SEGMENT_PACKAGE + "." + name + "FW");

            for (Object constant : bufferEnum.getEnumConstants())
            {
                final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(64), 8, 32);
                final Object builder = bufferBuilder.getConstructor().newInstance();
                final Object written = bufferBuilder.getMethod("wrap", MutableDirectBufferEx.class, int.class, int.class)
                    .invoke(builder, backing, 4, 28);
                final Object built = bufferBuilder.getMethod("set", bufferEnum).invoke(written, constant);
                final Object flyweight = bufferBuilder.getMethod("build").invoke(built);
                final int limit = (int) bufferFlyweight.getMethod("limit").invoke(flyweight);

                final Object segment = segmentFlyweight.getConstructor().newInstance();
                segmentFlyweight.getMethod("wrap", DirectBufferEx.class, int.class, int.class)
                    .invoke(segment, withoutPrimitiveGetters(backing), 4, limit);
                final Object actual = invoke(segmentFlyweight.getMethod("get"), segment);

                assertEquals(name + " " + constant, constant.toString(), String.valueOf(actual));
                compared++;
            }
        }

        assertTrue("compared " + compared, compared > 0);
    }

    private static Object invoke(
        Method method,
        Object target) throws Exception
    {
        try
        {
            return method.invoke(target);
        }
        catch (InvocationTargetException ex)
        {
            if (ex.getCause() instanceof Error)
            {
                throw (Error) ex.getCause();
            }

            throw (Exception) ex.getCause();
        }
    }

    private static DirectBufferEx withoutPrimitiveGetters(
        DirectBufferEx delegate)
    {
        return (DirectBufferEx) Proxy.newProxyInstance(
            SegmentFlavorEnumTest.class.getClassLoader(),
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
