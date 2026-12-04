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
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.ByteOrder;
import java.util.Random;
import java.util.Set;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.String16FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.String32FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.String8FW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * The segment flavor writes the length prefix and copies the characters of string8, string16 and string32 values
 * through the segment, never through the buffer accessors, and leaves the same bytes behind as the buffer flavor.
 */
public class SegmentFlavorStringBuilderTest
{
    private static final Set<String> PUTTERS =
        Set.of("putByte", "putChar", "putShort", "putInt", "putLong", "putFloat", "putDouble", "putBytes");

    private static final int ROUNDS = 100;

    @Test
    public void shouldWriteString8ThroughSegment()
    {
        final Random random = new Random(31L);

        for (int round = 0; round < ROUNDS; round++)
        {
            final String value = randomValue(random, round, 200);
            final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[256]);
            final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(288), 16, 256);

            final int expectedLimit = new String8FW.Builder().wrap(expected, 0, expected.capacity())
                .set(value, UTF_8).build().limit();
            final int actualLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment
                .String8FW.Builder().wrap(withoutPutters(actual), 0, actual.capacity()).set(value, UTF_8).build().limit();

            assertSameBytes("string8 round " + round, expected, expectedLimit, actual, actualLimit);
        }
    }

    @Test
    public void shouldWriteString8FromFlyweightAndBufferThroughSegment()
    {
        final Random random = new Random(37L);

        for (int round = 0; round < ROUNDS; round++)
        {
            final String value = randomValue(random, round, 200);
            final UnsafeBufferEx source = new UnsafeBufferEx(new byte[256]);
            new String8FW.Builder().wrap(source, 0, source.capacity()).set(value, UTF_8).build();
            final byte[] chars = value == null ? new byte[0] : value.getBytes(UTF_8);
            final UnsafeBufferEx chunk = new UnsafeBufferEx(chars);

            final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[256]);
            final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(288), 16, 256);
            final int expectedLimit = new String8FW.Builder().wrap(expected, 0, expected.capacity())
                .set(new String8FW().wrap(source, 0, source.capacity())).build().limit();
            final int actualLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment
                .String8FW.Builder().wrap(withoutPutters(actual), 0, actual.capacity())
                .set(new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW()
                    .wrap(source, 0, source.capacity())).build().limit();
            assertSameBytes("string8 flyweight round " + round, expected, expectedLimit, actual, actualLimit);

            final UnsafeBufferEx expectedFromBuffer = new UnsafeBufferEx(new byte[256]);
            final UnsafeBufferEx actualFromBuffer = new UnsafeBufferEx(allocateDirect(288), 16, 256);
            final int expectedBufferLimit = new String8FW.Builder().wrap(expectedFromBuffer, 0, 256)
                .set(chunk, 0, chars.length).build().limit();
            final int actualBufferLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment
                .String8FW.Builder().wrap(withoutPutters(actualFromBuffer), 0, 256).set(chunk, 0, chars.length)
                .build().limit();
            assertSameBytes("string8 buffer round " + round, expectedFromBuffer, expectedBufferLimit,
                actualFromBuffer, actualBufferLimit);
        }
    }

    @Test
    public void shouldWriteString16ThroughSegment()
    {
        final Random random = new Random(41L);

        for (final ByteOrder byteOrder : new ByteOrder[] {ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN})
        {
            for (int round = 0; round < ROUNDS; round++)
            {
                final String value = randomValue(random, round, 600);
                final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[1024]);
                final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(1056), 16, 1024);

                final int expectedLimit = new String16FW.Builder(byteOrder).wrap(expected, 0, expected.capacity())
                    .set(value, UTF_8).build().limit();
                final int actualLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment
                    .String16FW.Builder(byteOrder).wrap(withoutPutters(actual), 0, actual.capacity())
                    .set(value, UTF_8).build().limit();

                assertSameBytes("string16 " + byteOrder + " round " + round, expected, expectedLimit, actual, actualLimit);
            }
        }
    }

    @Test
    public void shouldWriteString32ThroughSegment()
    {
        final Random random = new Random(43L);

        for (final ByteOrder byteOrder : new ByteOrder[] {ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN})
        {
            for (int round = 0; round < ROUNDS; round++)
            {
                final String value = randomValue(random, round, 600);
                final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[1024]);
                final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(1056), 16, 1024);

                final int expectedLimit = new String32FW.Builder(byteOrder).wrap(expected, 0, expected.capacity())
                    .set(value, UTF_8).build().limit();
                final int actualLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment
                    .String32FW.Builder(byteOrder).wrap(withoutPutters(actual), 0, actual.capacity())
                    .set(value, UTF_8).build().limit();

                assertSameBytes("string32 " + byteOrder + " round " + round, expected, expectedLimit, actual, actualLimit);
            }
        }
    }

    private static String randomValue(
        Random random,
        int round,
        int maxLength)
    {
        final String value;

        if (round % 11 == 0)
        {
            value = null;
        }
        else
        {
            final StringBuilder builder = new StringBuilder();
            final int length = random.nextInt(maxLength / 2);
            for (int i = 0; i < length; i++)
            {
                builder.append((char) (i % 7 == 0 ? 0x00e9 + random.nextInt(8) : 'a' + random.nextInt(26)));
            }
            value = builder.toString();
        }

        return value;
    }

    private static void assertSameBytes(
        String message,
        UnsafeBufferEx expected,
        int expectedLimit,
        UnsafeBufferEx actual,
        int actualLimit)
    {
        assertEquals(message + " limit", expectedLimit, actualLimit);

        final byte[] expectedBytes = new byte[expectedLimit];
        final byte[] actualBytes = new byte[actualLimit];
        expected.getBytes(0, expectedBytes);
        actual.getBytes(0, actualBytes);
        assertArrayEquals(message, expectedBytes, actualBytes);
    }

    private static MutableDirectBufferEx withoutPutters(
        MutableDirectBufferEx delegate)
    {
        return (MutableDirectBufferEx) Proxy.newProxyInstance(
            SegmentFlavorStringBuilderTest.class.getClassLoader(),
            new Class<?>[] {MutableDirectBufferEx.class},
            (proxy, method, args) ->
            {
                if (PUTTERS.contains(method.getName()))
                {
                    throw new AssertionError("wrote through the buffer accessor " + method.getName());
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
