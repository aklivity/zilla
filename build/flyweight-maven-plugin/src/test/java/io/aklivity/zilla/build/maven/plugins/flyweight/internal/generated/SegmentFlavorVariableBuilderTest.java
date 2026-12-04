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
import static org.junit.Assert.assertThrows;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.Random;
import java.util.Set;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.VarStringFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.Varint32FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.Varint64FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.Varuint32FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.Varuint32nFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.fixed.FixedNativeFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.Integer24FW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * The segment flavor writes varints, variable length strings, 24-bit array items and copied flyweights through the
 * segment, never through the buffer accessors, leaves the same bytes behind as the buffer flavor, and never writes
 * past the maximum limit it was given.
 */
public class SegmentFlavorVariableBuilderTest
{
    private static final Set<String> PUTTERS =
        Set.of("putByte", "putChar", "putShort", "putInt", "putLong", "putFloat", "putDouble", "putBytes");

    @Test
    public void shouldWriteVarint32ThroughSegment()
    {
        for (int value : new int[] {0, 1, -1, 63, 64, -64, 300, -300, 1 << 20, Integer.MAX_VALUE, Integer.MIN_VALUE})
        {
            final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[64]);
            final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(64), 8, 32);

            final int expectedLimit = new Varint32FW.Builder().wrap(expected, 4, 24).set(value).build().limit();
            final int actualLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment
                .Varint32FW.Builder().wrap(withoutPutters(actual), 4, 24).set(value).build().limit();

            assertSameBytes("varint32 " + value, expected, expectedLimit, actual, actualLimit);
        }
    }

    @Test
    public void shouldWriteVarint64ThroughSegment()
    {
        for (long value : new long[] {0L, 1L, -1L, 63L, -64L, 300L, 1L << 40, Long.MAX_VALUE, Long.MIN_VALUE})
        {
            final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[64]);
            final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(64), 8, 32);

            final int expectedLimit = new Varint64FW.Builder().wrap(expected, 4, 24).set(value).build().limit();
            final int actualLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment
                .Varint64FW.Builder().wrap(withoutPutters(actual), 4, 24).set(value).build().limit();

            assertSameBytes("varint64 " + value, expected, expectedLimit, actual, actualLimit);
        }
    }

    @Test
    public void shouldWriteVaruint32ThroughSegment()
    {
        for (int value : new int[] {0, 1, 127, 128, 300, 1 << 20, Integer.MAX_VALUE})
        {
            final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[64]);
            final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(64), 8, 32);

            final int expectedLimit = new Varuint32FW.Builder().wrap(expected, 4, 24).set(value).build().limit();
            final int actualLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment
                .Varuint32FW.Builder().wrap(withoutPutters(actual), 4, 24).set(value).build().limit();

            assertSameBytes("varuint32 " + value, expected, expectedLimit, actual, actualLimit);
        }
    }

    @Test
    public void shouldWriteVaruint32nThroughSegment()
    {
        for (int value : new int[] {0, 1, 127, 128, 300, 1 << 20})
        {
            final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[64]);
            final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(64), 8, 32);

            final int expectedLimit = new Varuint32nFW.Builder().wrap(expected, 4, 24).set(value).build().limit();
            final int actualLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment
                .Varuint32nFW.Builder().wrap(withoutPutters(actual), 4, 24).set(value).build().limit();

            assertSameBytes("varuint32n " + value, expected, expectedLimit, actual, actualLimit);
        }
    }

    @Test
    public void shouldNotWriteVaruint32PastMaximumLimit()
    {
        final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(64), 8, 32);
        for (int i = 0; i < actual.capacity(); i++)
        {
            actual.putByte(i, (byte) 0x55);
        }

        assertThrows(IndexOutOfBoundsException.class, () ->
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment
                .Varuint32FW.Builder().wrap(actual, 4, 5).set(300));

        assertEquals("byte past the maximum limit", (byte) 0x55, actual.getByte(5));
    }

    @Test
    public void shouldWriteVarStringThroughSegment()
    {
        final Random random = new Random(53L);

        for (int round = 0; round < 100; round++)
        {
            final String value = round % 9 == 0 ? null : randomString(random, random.nextInt(60));
            final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[256]);
            final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(288), 16, 256);

            final int expectedLimit = new VarStringFW.Builder().wrap(expected, 0, expected.capacity())
                .set(value, UTF_8).build().limit();
            final int actualLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment
                .VarStringFW.Builder().wrap(withoutPutters(actual), 0, actual.capacity()).set(value, UTF_8).build().limit();

            assertSameBytes("varstring round " + round, expected, expectedLimit, actual, actualLimit);
        }
    }

    @Test
    public void shouldWriteInteger24ArrayItemsThroughSegment()
    {
        final Random random = new Random(59L);

        for (int round = 0; round < 100; round++)
        {
            final int unsigned = random.nextInt(0x1000000);
            final int signed = random.nextInt(0x1000000) - 0x800000;
            final int[] unsignedItems = {random.nextInt(0x1000000), random.nextInt(0x1000000)};
            final int[] signedItems = {random.nextInt(0x1000000) - 0x800000, random.nextInt(0x1000000) - 0x800000};
            final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[64]);
            final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(96), 16, 64);

            final int expectedLimit = new Integer24FW.Builder().wrap(expected, 0, expected.capacity())
                .unsigned24(unsigned).signed24(signed)
                .appendUnsigned24Array(unsignedItems[0]).appendUnsigned24Array(unsignedItems[1])
                .appendSigned24Array(signedItems[0]).appendSigned24Array(signedItems[1])
                .build().limit();
            final int actualLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment
                .inner.Integer24FW.Builder().wrap(withoutPutters(actual), 0, actual.capacity())
                .unsigned24(unsigned).signed24(signed)
                .appendUnsigned24Array(unsignedItems[0]).appendUnsigned24Array(unsignedItems[1])
                .appendSigned24Array(signedItems[0]).appendSigned24Array(signedItems[1])
                .build().limit();

            assertSameBytes("integer24 round " + round, expected, expectedLimit, actual, actualLimit);
        }
    }

    @Test
    public void shouldCopyFlyweightThroughSegment()
    {
        final Random random = new Random(61L);

        for (int round = 0; round < 100; round++)
        {
            final UnsafeBufferEx source = new UnsafeBufferEx(new byte[64]);
            final int sourceLimit = new FixedNativeFW.Builder().wrap(source, 0, source.capacity())
                .signed8((byte) random.nextInt()).unsigned8(random.nextInt(256))
                .signed16((short) random.nextInt()).unsigned16(random.nextInt(65536))
                .signed24(random.nextInt(0x1000000) - 0x800000).unsigned24(random.nextInt(0x1000000))
                .signed32(random.nextInt()).unsigned32(random.nextInt() & 0xffff_ffffL)
                .signed64(random.nextLong()).unsigned64(random.nextLong() & Long.MAX_VALUE)
                .build().limit();
            final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[64]);
            final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(96), 16, 64);

            final int expectedLimit = new FixedNativeFW.Builder().wrap(expected, 0, expected.capacity())
                .set(new FixedNativeFW().wrap(source, 0, sourceLimit)).limit();
            final int actualLimit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment
                .fixed.FixedNativeFW.Builder().wrap(withoutPutters(actual), 0, actual.capacity())
                .set(new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment
                    .fixed.FixedNativeFW().wrap(source, 0, sourceLimit)).limit();

            assertSameBytes("flyweight copy round " + round, expected, expectedLimit, actual, actualLimit);
        }
    }

    private static String randomString(
        Random random,
        int length)
    {
        final StringBuilder builder = new StringBuilder();
        for (int i = 0; i < length; i++)
        {
            builder.append((char) (i % 7 == 0 ? 0x00e9 + random.nextInt(8) : 'a' + random.nextInt(26)));
        }
        return builder.toString();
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
            SegmentFlavorVariableBuilderTest.class.getClassLoader(),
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
