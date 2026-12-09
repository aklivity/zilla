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
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.Random;
import java.util.Set;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.fixed.FixedAfterVariableFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.fixed.FixedNativeFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.fixed.FixedWithOctetsFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.fixedNetwork.FixedNetworkAfterVariableFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.fixedNetwork.FixedNetworkFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.ExpandableArrayBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.ExpandableDirectByteBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * The segment flavor writes fixed-size struct fields and copies octets through the segment, never through the buffer
 * accessors, and leaves the same bytes behind as the buffer flavor.
 */
public class SegmentFlavorBuilderTest
{
    private static final Set<String> PRIMITIVE_PUTTERS =
        Set.of("putByte", "putChar", "putShort", "putInt", "putLong", "putFloat", "putDouble");

    private static final Set<String> BULK_PUTTERS = Set.of("putBytes");

    private static final int ROUNDS = 200;

    @Test
    public void shouldNotWrapExpandableArrayBuffer()
    {
        final IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () ->
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedNativeFW.Builder()
                .wrap(new ExpandableArrayBufferEx(16), 0, 1024));

        assertTrue(exception.getMessage().contains(ExpandableArrayBufferEx.class.getName()));
    }

    @Test
    public void shouldNotWrapExpandableDirectByteBuffer()
    {
        final IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () ->
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder()
                .wrap(new ExpandableDirectByteBufferEx(16), 0, 1024));

        assertTrue(exception.getMessage().contains(ExpandableDirectByteBufferEx.class.getName()));
    }

    @Test
    public void shouldNotWrapExpandableBufferWithListBuilder()
    {
        assertThrows(IllegalArgumentException.class, () ->
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.List32FW.Builder()
                .wrap(new ExpandableArrayBufferEx(16), 0, 1024));
    }

    @Test
    public void shouldWrapExpandableBufferWithBufferFlavor()
    {
        final ExpandableArrayBufferEx expandable = new ExpandableArrayBufferEx(8);

        new FixedNativeFW.Builder()
            .wrap(expandable, 0, 1024)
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

        assertEquals(-64L, new FixedNativeFW().wrap(expandable, 0, expandable.capacity()).signed64());
    }

    @Test
    public void shouldWriteFixedNativeFieldsThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(128), 16, 64);

        new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedNativeFW.Builder()
            .wrap(withoutPrimitivePutters(backing), 0, backing.capacity())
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

        final FixedNativeFW fixed = new FixedNativeFW().wrap(backing, 0, backing.capacity());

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
    public void shouldWriteFixedNetworkFieldsThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(128), 16, 64);

        new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixedNetwork.FixedNetworkFW.Builder()
            .wrap(withoutPrimitivePutters(backing), 0, backing.capacity())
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

        final FixedNetworkFW fixed = new FixedNetworkFW().wrap(backing, 0, backing.capacity());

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

    @Test
    public void shouldWriteSameBytesWithBothFlavorsForFixedNative()
    {
        final Random random = new Random(7L);

        for (int round = 0; round < ROUNDS; round++)
        {
            final long seed = random.nextLong();
            final UnsafeBufferEx expected = new UnsafeBufferEx(allocateDirect(128), 16, 64);
            final UnsafeBufferEx actual = new UnsafeBufferEx(new byte[64]);

            final int expectedLimit = fixedNative(new Random(seed), new FixedNativeFW.Builder()
                .wrap(expected, 0, expected.capacity()));
            final int actualLimit = fixedNative(new Random(seed),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedNativeFW.Builder()
                    .wrap(actual, 0, actual.capacity()));

            assertSameBytes("native round " + round, expected, expectedLimit, actual, actualLimit);
        }
    }

    @Test
    public void shouldWriteSameBytesWithBothFlavorsForFixedNetwork()
    {
        final Random random = new Random(11L);

        for (int round = 0; round < ROUNDS; round++)
        {
            final long seed = random.nextLong();
            final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[64]);
            final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(128), 16, 64);

            final int expectedLimit = fixedNetwork(new Random(seed), new FixedNetworkFW.Builder()
                .wrap(expected, 0, expected.capacity()));
            final int actualLimit = fixedNetwork(new Random(seed),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixedNetwork
                    .FixedNetworkFW.Builder().wrap(actual, 0, actual.capacity()));

            assertSameBytes("network round " + round, expected, expectedLimit, actual, actualLimit);
        }
    }

    @Test
    public void shouldWriteSameBytesWithBothFlavorsAfterVariableLengthField()
    {
        final Random random = new Random(13L);

        for (int round = 0; round < ROUNDS; round++)
        {
            final String label = "label-" + random.nextInt(1000);
            final short signed16 = (short) random.nextInt();
            final int unsigned24 = random.nextInt(0x1000000);
            final long signed64 = random.nextLong();
            final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[64]);
            final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(128), 16, 64);

            final int expectedLimit = new FixedAfterVariableFW.Builder().wrap(expected, 0, expected.capacity())
                .label(label).signed16(signed16).unsigned24(unsigned24).signed64(signed64).build().limit();
            final int actualLimit =
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed
                    .FixedAfterVariableFW.Builder().wrap(actual, 0, actual.capacity())
                    .label(label).signed16(signed16).unsigned24(unsigned24).signed64(signed64).build().limit();

            assertSameBytes("after variable round " + round, expected, expectedLimit, actual, actualLimit);

            final UnsafeBufferEx expectedNetwork = new UnsafeBufferEx(allocateDirect(128), 16, 64);
            final UnsafeBufferEx actualNetwork = new UnsafeBufferEx(new byte[64]);

            final int expectedNetworkLimit = new FixedNetworkAfterVariableFW.Builder()
                .wrap(expectedNetwork, 0, expectedNetwork.capacity())
                .label(label).signed16(signed16).unsigned24(unsigned24).signed64(signed64).build().limit();
            final int actualNetworkLimit =
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixedNetwork
                    .FixedNetworkAfterVariableFW.Builder().wrap(actualNetwork, 0, actualNetwork.capacity())
                    .label(label).signed16(signed16).unsigned24(unsigned24).signed64(signed64).build().limit();

            assertSameBytes("after variable network round " + round,
                expectedNetwork, expectedNetworkLimit, actualNetwork, actualNetworkLimit);
        }
    }

    @Test
    public void shouldWriteSameBytesWithBothFlavorsForFrameShapedStruct()
    {
        final Random random = new Random(17L);
        final UnsafeBufferEx values = new UnsafeBufferEx(new byte[64]);

        for (int round = 0; round < ROUNDS; round++)
        {
            final byte[] bytes = new byte[64];
            random.nextBytes(bytes);
            values.putBytes(0, bytes);
            final long streamId = random.nextLong();
            final short kind = (short) random.nextInt();
            final int payload = random.nextInt(40);
            final int extension = random.nextInt(20);
            final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[128]);
            final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(192), 16, 128);

            final int expectedLimit = new FixedWithOctetsFW.Builder().wrap(expected, 0, expected.capacity())
                .streamId(streamId).kind(kind).payload(values, 0, payload).extension(values, 40, extension).build().limit();
            final int actualLimit =
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed
                    .FixedWithOctetsFW.Builder().wrap(actual, 0, actual.capacity())
                    .streamId(streamId).kind(kind).payload(values, 0, payload).extension(values, 40, extension)
                    .build().limit();

            assertSameBytes("frame round " + round, expected, expectedLimit, actual, actualLimit);
        }
    }

    @Test
    public void shouldCopyOctetsFromBufferThroughSegment()
    {
        final Random random = new Random(23L);
        final UnsafeBufferEx values = new UnsafeBufferEx(new byte[64]);

        for (int round = 0; round < ROUNDS; round++)
        {
            final byte[] bytes = new byte[64];
            random.nextBytes(bytes);
            values.putBytes(0, bytes);
            final long streamId = random.nextLong();
            final short kind = (short) random.nextInt();
            final int payload = random.nextInt(40);
            final int extension = random.nextInt(20);
            final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[128]);
            final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(192), 16, 128);

            final int expectedLimit = new FixedWithOctetsFW.Builder().wrap(expected, 0, expected.capacity())
                .streamId(streamId).kind(kind).payload(values, 0, payload).extension(values, 40, extension).build().limit();
            final int actualLimit =
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed
                    .FixedWithOctetsFW.Builder().wrap(withoutBulkPutters(actual), 0, actual.capacity())
                    .streamId(streamId).kind(kind).payload(values, 0, payload).extension(values, 40, extension)
                    .build().limit();

            assertSameBytes("octets round " + round, expected, expectedLimit, actual, actualLimit);
        }
    }

    @Test
    public void shouldCopyOctetsFromOctetsBuilderThroughSegment()
    {
        final Random random = new Random(29L);

        for (int round = 0; round < ROUNDS; round++)
        {
            final byte[] payload = new byte[random.nextInt(40)];
            final byte[] extension = new byte[random.nextInt(20)];
            random.nextBytes(payload);
            random.nextBytes(extension);
            final long streamId = random.nextLong();
            final short kind = (short) random.nextInt();
            final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[128]);
            final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(192), 16, 128);

            final int expectedLimit = new FixedWithOctetsFW.Builder().wrap(expected, 0, expected.capacity())
                .streamId(streamId).kind(kind).payload(b -> b.set(payload)).extension(b -> b.set(extension)).build().limit();
            final int actualLimit =
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed
                    .FixedWithOctetsFW.Builder().wrap(withoutBulkPutters(actual), 0, actual.capacity())
                    .streamId(streamId).kind(kind).payload(b -> b.set(payload)).extension(b -> b.set(extension))
                    .build().limit();

            assertSameBytes("octets builder round " + round, expected, expectedLimit, actual, actualLimit);
        }
    }

    private static int fixedNative(
        Random random,
        FixedNativeFW.Builder builder)
    {
        return builder
            .signed8((byte) random.nextInt())
            .unsigned8(random.nextInt(256))
            .signed16((short) random.nextInt())
            .unsigned16(random.nextInt(65536))
            .signed24(random.nextInt(0x1000000) - 0x800000)
            .unsigned24(random.nextInt(0x1000000))
            .signed32(random.nextInt())
            .unsigned32(random.nextInt() & 0xffff_ffffL)
            .signed64(random.nextLong())
            .unsigned64(random.nextLong() & Long.MAX_VALUE)
            .build()
            .limit();
    }

    private static int fixedNative(
        Random random,
        io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedNativeFW.Builder builder)
    {
        return builder
            .signed8((byte) random.nextInt())
            .unsigned8(random.nextInt(256))
            .signed16((short) random.nextInt())
            .unsigned16(random.nextInt(65536))
            .signed24(random.nextInt(0x1000000) - 0x800000)
            .unsigned24(random.nextInt(0x1000000))
            .signed32(random.nextInt())
            .unsigned32(random.nextInt() & 0xffff_ffffL)
            .signed64(random.nextLong())
            .unsigned64(random.nextLong() & Long.MAX_VALUE)
            .build()
            .limit();
    }

    private static int fixedNetwork(
        Random random,
        FixedNetworkFW.Builder builder)
    {
        return builder
            .signed8((byte) random.nextInt())
            .unsigned8(random.nextInt(256))
            .signed16((short) random.nextInt())
            .unsigned16(random.nextInt(65536))
            .signed24(random.nextInt(0x1000000) - 0x800000)
            .unsigned24(random.nextInt(0x1000000))
            .signed32(random.nextInt())
            .unsigned32(random.nextInt() & 0xffff_ffffL)
            .signed64(random.nextLong())
            .unsigned64(random.nextLong() & Long.MAX_VALUE)
            .build()
            .limit();
    }

    private static int fixedNetwork(
        Random random,
        io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixedNetwork.FixedNetworkFW.Builder builder)
    {
        return builder
            .signed8((byte) random.nextInt())
            .unsigned8(random.nextInt(256))
            .signed16((short) random.nextInt())
            .unsigned16(random.nextInt(65536))
            .signed24(random.nextInt(0x1000000) - 0x800000)
            .unsigned24(random.nextInt(0x1000000))
            .signed32(random.nextInt())
            .unsigned32(random.nextInt() & 0xffff_ffffL)
            .signed64(random.nextLong())
            .unsigned64(random.nextLong() & Long.MAX_VALUE)
            .build()
            .limit();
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

    private static MutableDirectBufferEx withoutBulkPutters(
        MutableDirectBufferEx delegate)
    {
        return (MutableDirectBufferEx) Proxy.newProxyInstance(
            SegmentFlavorBuilderTest.class.getClassLoader(),
            new Class<?>[] {MutableDirectBufferEx.class},
            (proxy, method, args) ->
            {
                if (PRIMITIVE_PUTTERS.contains(method.getName()) || BULK_PUTTERS.contains(method.getName()))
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

    private static MutableDirectBufferEx withoutPrimitivePutters(
        MutableDirectBufferEx delegate)
    {
        return (MutableDirectBufferEx) Proxy.newProxyInstance(
            SegmentFlavorBuilderTest.class.getClassLoader(),
            new Class<?>[] {MutableDirectBufferEx.class},
            (proxy, method, args) ->
            {
                if (PRIMITIVE_PUTTERS.contains(method.getName()))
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
