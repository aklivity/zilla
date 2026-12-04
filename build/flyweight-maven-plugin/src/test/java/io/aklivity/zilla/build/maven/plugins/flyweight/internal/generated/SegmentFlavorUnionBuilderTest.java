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
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.OctetsFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.UnionChildFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.UnionInteger24FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.UnionOctetsFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.UnionUnsignedWidthsFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.VariantEnumKindOfInt16FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.VariantEnumKindOfUint16FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.VariantEnumKindOfUint32FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.VariantEnumKindOfUint8FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.VariantEnumKindWithInt32FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.VariantUint8KindOfUint64FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.VariantUint8KindWithInt64TypeFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder.UnionStringFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder.UnionUnsignedFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * The segment flavor writes the kind and the members of unions, the values of enums and the kind and the members of
 * variants through the segment, never through the buffer accessors, leaves the same bytes behind as the buffer flavor
 * in either byte order, and checks the limit before it writes anything.
 */
public class SegmentFlavorUnionBuilderTest
{
    private static final String BUFFER_PACKAGE = "io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner";
    private static final String SEGMENT_PACKAGE =
        "io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner";

    private static final Set<String> PUTTERS =
        Set.of("putByte", "putChar", "putShort", "putInt", "putLong", "putFloat", "putDouble", "putBytes",
            "putStringWithoutLengthUtf8");

    private static final List<String> ENUMS = List.of(
        "Roll",
        "EnumWithInt8",
        "EnumWithInt16",
        "EnumWithInt32",
        "EnumWithInt64",
        "EnumWithUint8",
        "EnumWithUint16",
        "EnumWithUint32",
        "EnumWithUint64");

    private static final int SIZE = 128;

    @Test
    public void shouldWriteUnsignedNetworkUnionThroughSegment()
    {
        assertSameBytes("unsigned8",
            buffer -> new UnionUnsignedFW.Builder().wrap(buffer, 4, SIZE).unsigned8((byte) 0xff).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .UnionUnsignedFW.Builder().wrap(buffer, 4, SIZE).unsigned8((byte) 0xff).build().limit());
        assertSameBytes("unsigned16",
            buffer -> new UnionUnsignedFW.Builder().wrap(buffer, 4, SIZE).unsigned16((short) 0xfedc).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .UnionUnsignedFW.Builder().wrap(buffer, 4, SIZE).unsigned16((short) 0xfedc).build().limit());
        assertSameBytes("unsigned32",
            buffer -> new UnionUnsignedFW.Builder().wrap(buffer, 4, SIZE).unsigned32(0xfedcba98).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .UnionUnsignedFW.Builder().wrap(buffer, 4, SIZE).unsigned32(0xfedcba98).build().limit());
    }

    @Test
    public void shouldWriteUnsignedWidthsNetworkUnionThroughSegment()
    {
        assertSameBytes("unsigned64",
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder
                .UnionUnsignedWidthsFW.Builder().wrap(buffer, 4, SIZE).unsigned64(0x0123456789abcdefL).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .UnionUnsignedWidthsFW.Builder().wrap(buffer, 4, SIZE).unsigned64(0x0123456789abcdefL).build().limit());
        assertSameBytes("unsigned32",
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder
                .UnionUnsignedWidthsFW.Builder().wrap(buffer, 4, SIZE).unsigned32(0xfedcba98).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .UnionUnsignedWidthsFW.Builder().wrap(buffer, 4, SIZE).unsigned32(0xfedcba98).build().limit());
    }

    @Test
    public void shouldWriteUnsignedWidthsNativeUnionThroughSegment()
    {
        assertSameBytes("unsigned8",
            buffer -> new UnionUnsignedWidthsFW.Builder().wrap(buffer, 4, SIZE).unsigned8((byte) 0xfe).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .UnionUnsignedWidthsFW.Builder().wrap(buffer, 4, SIZE).unsigned8((byte) 0xfe).build().limit());
        assertSameBytes("unsigned16",
            buffer -> new UnionUnsignedWidthsFW.Builder().wrap(buffer, 4, SIZE).unsigned16((short) 0xfedc).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .UnionUnsignedWidthsFW.Builder().wrap(buffer, 4, SIZE).unsigned16((short) 0xfedc).build().limit());
        assertSameBytes("unsigned32",
            buffer -> new UnionUnsignedWidthsFW.Builder().wrap(buffer, 4, SIZE).unsigned32(0xfedcba98).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .UnionUnsignedWidthsFW.Builder().wrap(buffer, 4, SIZE).unsigned32(0xfedcba98).build().limit());
        assertSameBytes("unsigned64",
            buffer -> new UnionUnsignedWidthsFW.Builder().wrap(buffer, 4, SIZE).unsigned64(0x0123456789abcdefL).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .UnionUnsignedWidthsFW.Builder().wrap(buffer, 4, SIZE).unsigned64(0x0123456789abcdefL).build().limit());
    }

    @Test
    public void shouldWriteUnionWithParentMemberThroughSegment()
    {
        assertSameBytes("width8",
            buffer -> new UnionChildFW.Builder().wrap(buffer, 4, SIZE).fixed1(10).width8((byte) -8).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .UnionChildFW.Builder().wrap(buffer, 4, SIZE).fixed1(10).width8((byte) -8).build().limit());
        assertSameBytes("width16",
            buffer -> new UnionChildFW.Builder().wrap(buffer, 4, SIZE).fixed1(10).width16((short) -16).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .UnionChildFW.Builder().wrap(buffer, 4, SIZE).fixed1(10).width16((short) -16).build().limit());
        assertSameBytes("width32",
            buffer -> new UnionChildFW.Builder().wrap(buffer, 4, SIZE).fixed1(10).width32(-32).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .UnionChildFW.Builder().wrap(buffer, 4, SIZE).fixed1(10).width32(-32).build().limit());
    }

    @Test
    public void shouldWriteInteger24UnionThroughSegment()
    {
        assertSameBytes("native signed24",
            buffer -> new UnionInteger24FW.Builder().wrap(buffer, 4, SIZE).signed24(-0x123456).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .UnionInteger24FW.Builder().wrap(buffer, 4, SIZE).signed24(-0x123456).build().limit());
        assertSameBytes("native unsigned24",
            buffer -> new UnionInteger24FW.Builder().wrap(buffer, 4, SIZE).unsigned24(0xfedcba).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .UnionInteger24FW.Builder().wrap(buffer, 4, SIZE).unsigned24(0xfedcba).build().limit());
        assertSameBytes("network signed24",
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder
                .UnionInteger24FW.Builder().wrap(buffer, 4, SIZE).signed24(-0x123456).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .UnionInteger24FW.Builder().wrap(buffer, 4, SIZE).signed24(-0x123456).build().limit());
        assertSameBytes("network unsigned24",
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder
                .UnionInteger24FW.Builder().wrap(buffer, 4, SIZE).unsigned24(0xfedcba).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .UnionInteger24FW.Builder().wrap(buffer, 4, SIZE).unsigned24(0xfedcba).build().limit());
    }

    @Test
    public void shouldWriteUnionWithOctetsAndStringThroughSegment()
    {
        final UnsafeBufferEx source = new UnsafeBufferEx(new byte[] {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16});
        final OctetsFW octets4 = new OctetsFW().wrap(source, 0, 4);
        final OctetsFW octets16 = new OctetsFW().wrap(source, 0, 16);
        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.OctetsFW segmentOctets4 =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.OctetsFW().wrap(source, 0, 4);
        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.OctetsFW segmentOctets16 =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.OctetsFW().wrap(source, 0, 16);

        assertSameBytes("octets4",
            buffer -> new UnionOctetsFW.Builder().wrap(buffer, 4, SIZE).octets4(octets4).limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .UnionOctetsFW.Builder().wrap(buffer, 4, SIZE).octets4(segmentOctets4).limit());
        assertSameBytes("octets16",
            buffer -> new UnionOctetsFW.Builder().wrap(buffer, 4, SIZE).octets16(octets16).limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .UnionOctetsFW.Builder().wrap(buffer, 4, SIZE).octets16(segmentOctets16).limit());
        assertSameBytes("string1",
            buffer -> new UnionOctetsFW.Builder().wrap(buffer, 4, SIZE).string1("hello").build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .UnionOctetsFW.Builder().wrap(buffer, 4, SIZE).string1("hello").build().limit());
    }

    @Test
    public void shouldWriteNetworkUnionWithStringsThroughSegment()
    {
        assertSameBytes("string1",
            buffer -> new UnionStringFW.Builder().wrap(buffer, 4, SIZE).string1("one").build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .UnionStringFW.Builder().wrap(buffer, 4, SIZE).string1("one").build().limit());
        assertSameBytes("string2",
            buffer -> new UnionStringFW.Builder().wrap(buffer, 4, SIZE).string2("two").build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .UnionStringFW.Builder().wrap(buffer, 4, SIZE).string2("two").build().limit());
        assertSameBytes("string3",
            buffer -> new UnionStringFW.Builder().wrap(buffer, 4, SIZE).string3("three").build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .UnionStringFW.Builder().wrap(buffer, 4, SIZE).string3("three").build().limit());
    }

    @Test
    public void shouldCheckLimitBeforeWritingUnionThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(SIZE + 32), 16, SIZE);

        // the kind fits but the member does not
        assertThrows(IndexOutOfBoundsException.class, () ->
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .UnionUnsignedWidthsFW.Builder().wrap(withoutPutters(backing), 4, 5).unsigned32(0xfedcba98));
        assertUntouched(backing);

        // nothing fits
        assertThrows(IndexOutOfBoundsException.class, () ->
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .UnionUnsignedFW.Builder().wrap(withoutPutters(backing), 4, 4).unsigned8((byte) 1));
        assertUntouched(backing);

        // the 24 bit member does not fit
        assertThrows(IndexOutOfBoundsException.class, () ->
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .UnionInteger24FW.Builder().wrap(withoutPutters(backing), 4, 6).signed24(0x123456));
        assertUntouched(backing);

        // the parent member does not fit, then the kind does not fit
        assertThrows(IndexOutOfBoundsException.class, () ->
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .UnionChildFW.Builder().wrap(withoutPutters(backing), 4, 8).fixed1(10).width32(-32));
        assertUntouched(backing);

        // the octets do not fit
        final UnsafeBufferEx source = new UnsafeBufferEx(new byte[16]);
        assertThrows(IndexOutOfBoundsException.class, () ->
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .UnionOctetsFW.Builder().wrap(withoutPutters(backing), 4, 10).octets16(
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.OctetsFW()
                        .wrap(source, 0, 16)));
        assertUntouched(backing);
    }

    @Test
    public void shouldWriteEveryEnumConstantThroughSegment() throws Exception
    {
        int compared = 0;

        for (String name : ENUMS)
        {
            final Class<?> bufferEnum = Class.forName(BUFFER_PACKAGE + "." + name);
            final Class<?> bufferFlyweight = Class.forName(BUFFER_PACKAGE + "." + name + "FW");
            final Class<?> bufferBuilder = Class.forName(BUFFER_PACKAGE + "." + name + "FW$Builder");
            final Class<?> segmentEnum = Class.forName(SEGMENT_PACKAGE + "." + name);
            final Class<?> segmentFlyweight = Class.forName(SEGMENT_PACKAGE + "." + name + "FW");
            final Class<?> segmentBuilder = Class.forName(SEGMENT_PACKAGE + "." + name + "FW$Builder");

            for (Object constant : bufferEnum.getEnumConstants())
            {
                final String label = name + " " + constant;
                final Object segmentConstant = constantNamed(segmentEnum, constant.toString());

                assertSameBytes(label,
                    buffer -> limitOf(bufferFlyweight, build(bufferBuilder, bufferEnum, constant, buffer)),
                    buffer -> limitOf(segmentFlyweight, build(segmentBuilder, segmentEnum, segmentConstant, buffer)));

                final UnsafeBufferEx written = new UnsafeBufferEx(new byte[SIZE]);
                final int writtenLimit = limitOf(bufferFlyweight, build(bufferBuilder, bufferEnum, constant, written));

                assertSameBytes(label + " flyweight",
                    buffer -> limitOf(bufferFlyweight, copy(bufferBuilder, bufferFlyweight,
                        wrap(bufferFlyweight, written, writtenLimit), buffer)),
                    buffer -> limitOf(segmentFlyweight, copy(segmentBuilder, segmentFlyweight,
                        wrap(segmentFlyweight, written, writtenLimit), buffer)));
                compared++;
            }
        }

        assertTrue("compared " + compared, compared > 0);
    }

    @Test
    public void shouldCheckLimitBeforeWritingEnumThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(SIZE + 32), 16, SIZE);

        assertThrows(IndexOutOfBoundsException.class, () ->
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .EnumWithInt32FW.Builder().wrap(withoutPutters(backing), 4, 6)
                .set(io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                    .EnumWithInt32.values()[1]));
        assertUntouched(backing);
    }

    @Test
    public void shouldWriteNativeVariantThroughSegment()
    {
        assertSameBytes("int8",
            buffer -> new VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE).setAsInt8(-100).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE).setAsInt8(-100).build().limit());
        assertSameBytes("int16",
            buffer -> new VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE).setAsInt16(30000).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE).setAsInt16(30000).build().limit());
        assertSameBytes("int24",
            buffer -> new VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE).setAsInt24(0x123456).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE).setAsInt24(0x123456).build().limit());
        assertSameBytes("int32",
            buffer -> new VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE)
                .setAsInt32(1_000_000_000).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE).setAsInt32(1_000_000_000).build().limit());
        assertSameBytes("int64",
            buffer -> new VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE)
                .setAsInt64(-5_000_000_000L).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE).setAsInt64(-5_000_000_000L).build().limit());
    }

    @Test
    public void shouldWriteNetworkVariantThroughSegment()
    {
        assertSameBytes("int8",
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder
                .VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE).setAsInt8(-100).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE).setAsInt8(-100).build().limit());
        assertSameBytes("int16",
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder
                .VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE).setAsInt16(30000).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE).setAsInt16(30000).build().limit());
        assertSameBytes("int24",
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder
                .VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE).setAsInt24(0x123456).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE).setAsInt24(0x123456).build().limit());
        assertSameBytes("int32",
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder
                .VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE).setAsInt32(1_000_000_000).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE).setAsInt32(1_000_000_000).build().limit());
        assertSameBytes("int64",
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder
                .VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE).setAsInt64(-5_000_000_000L).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .VariantUint8KindWithInt64TypeFW.Builder().wrap(buffer, 4, SIZE).setAsInt64(-5_000_000_000L).build().limit());
    }

    @Test
    public void shouldWriteUnsignedVariantThroughSegment()
    {
        assertSameBytes("native uint8",
            buffer -> new VariantUint8KindOfUint64FW.Builder().wrap(buffer, 4, SIZE).setAsUint8(0xfe).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantUint8KindOfUint64FW.Builder().wrap(buffer, 4, SIZE).setAsUint8(0xfe).build().limit());
        assertSameBytes("native uint16",
            buffer -> new VariantUint8KindOfUint64FW.Builder().wrap(buffer, 4, SIZE).setAsUint16(0xfedc).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantUint8KindOfUint64FW.Builder().wrap(buffer, 4, SIZE).setAsUint16(0xfedc).build().limit());
        assertSameBytes("native uint24",
            buffer -> new VariantUint8KindOfUint64FW.Builder().wrap(buffer, 4, SIZE).setAsUint24(0xfedcba).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantUint8KindOfUint64FW.Builder().wrap(buffer, 4, SIZE).setAsUint24(0xfedcba).build().limit());
        assertSameBytes("native uint32",
            buffer -> new VariantUint8KindOfUint64FW.Builder().wrap(buffer, 4, SIZE).setAsUint32(0xfedcba98L).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantUint8KindOfUint64FW.Builder().wrap(buffer, 4, SIZE).setAsUint32(0xfedcba98L).build().limit());
        assertSameBytes("native uint64",
            buffer -> new VariantUint8KindOfUint64FW.Builder().wrap(buffer, 4, SIZE)
                .setAsUint64(0x0123456789abcdefL).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantUint8KindOfUint64FW.Builder().wrap(buffer, 4, SIZE).setAsUint64(0x0123456789abcdefL).build().limit());
        assertSameBytes("network uint16",
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder
                .VariantUint8KindOfUint64FW.Builder().wrap(buffer, 4, SIZE).setAsUint16(0xfedc).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .VariantUint8KindOfUint64FW.Builder().wrap(buffer, 4, SIZE).setAsUint16(0xfedc).build().limit());
        assertSameBytes("network uint24",
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder
                .VariantUint8KindOfUint64FW.Builder().wrap(buffer, 4, SIZE).setAsUint24(0xfedcba).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .VariantUint8KindOfUint64FW.Builder().wrap(buffer, 4, SIZE).setAsUint24(0xfedcba).build().limit());
        assertSameBytes("network uint32",
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder
                .VariantUint8KindOfUint64FW.Builder().wrap(buffer, 4, SIZE).setAsUint32(0xfedcba98L).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .VariantUint8KindOfUint64FW.Builder().wrap(buffer, 4, SIZE).setAsUint32(0xfedcba98L).build().limit());
        assertSameBytes("network uint64",
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder
                .VariantUint8KindOfUint64FW.Builder().wrap(buffer, 4, SIZE).setAsUint64(0x0123456789abcdefL).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .VariantUint8KindOfUint64FW.Builder().wrap(buffer, 4, SIZE).setAsUint64(0x0123456789abcdefL).build().limit());
    }

    @Test
    public void shouldWriteVariantWithEnumKindThroughSegment()
    {
        assertSameBytes("int8",
            buffer -> new VariantEnumKindWithInt32FW.Builder().wrap(buffer, 4, SIZE).setAsInt8(-8).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantEnumKindWithInt32FW.Builder().wrap(buffer, 4, SIZE).setAsInt8(-8).build().limit());
        assertSameBytes("int16",
            buffer -> new VariantEnumKindWithInt32FW.Builder().wrap(buffer, 4, SIZE).setAsInt16((short) -16).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantEnumKindWithInt32FW.Builder().wrap(buffer, 4, SIZE).setAsInt16((short) -16).build().limit());
        assertSameBytes("int32",
            buffer -> new VariantEnumKindWithInt32FW.Builder().wrap(buffer, 4, SIZE).setAsInt32(-32).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantEnumKindWithInt32FW.Builder().wrap(buffer, 4, SIZE).setAsInt32(-32).build().limit());
        assertSameBytes("of int16",
            buffer -> new VariantEnumKindOfInt16FW.Builder().wrap(buffer, 4, SIZE).setAsInt16(-1600).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantEnumKindOfInt16FW.Builder().wrap(buffer, 4, SIZE).setAsInt16(-1600).build().limit());
        assertSameBytes("of uint8",
            buffer -> new VariantEnumKindOfUint8FW.Builder().wrap(buffer, 4, SIZE).setAsUint8(0xfe).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantEnumKindOfUint8FW.Builder().wrap(buffer, 4, SIZE).setAsUint8(0xfe).build().limit());
        assertSameBytes("of uint16",
            buffer -> new VariantEnumKindOfUint16FW.Builder().wrap(buffer, 4, SIZE).setAsUint16(0xfedc).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantEnumKindOfUint16FW.Builder().wrap(buffer, 4, SIZE).setAsUint16(0xfedc).build().limit());
        assertSameBytes("of uint32",
            buffer -> new VariantEnumKindOfUint32FW.Builder().wrap(buffer, 4, SIZE).setAsUint32(0xfedcba98L).build().limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantEnumKindOfUint32FW.Builder().wrap(buffer, 4, SIZE).setAsUint32(0xfedcba98L).build().limit());
    }

    @Test
    public void shouldCheckLimitBeforeWritingVariantThroughSegment()
    {
        final UnsafeBufferEx backing = new UnsafeBufferEx(allocateDirect(SIZE + 32), 16, SIZE);

        // the kind fits but the member does not
        assertThrows(IndexOutOfBoundsException.class, () ->
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantUint8KindWithInt64TypeFW.Builder().wrap(withoutPutters(backing), 4, 5).setAsInt64(-1L));
        assertUntouched(backing);

        // the 24 bit member does not fit
        assertThrows(IndexOutOfBoundsException.class, () ->
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.networkOrder
                .VariantUint8KindWithInt64TypeFW.Builder().wrap(withoutPutters(backing), 4, 6).setAsInt24(0x123456));
        assertUntouched(backing);

        // the enum kind fits but the member does not
        assertThrows(IndexOutOfBoundsException.class, () ->
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .VariantEnumKindWithInt32FW.Builder().wrap(withoutPutters(backing), 4, 5).setAsInt32(-1));
    }

    private static Object constantNamed(
        Class<?> enumType,
        String name)
    {
        Object found = null;

        for (Object candidate : enumType.getEnumConstants())
        {
            if (candidate.toString().equals(name))
            {
                found = candidate;
            }
        }

        return found;
    }

    private static Object build(
        Class<?> builderType,
        Class<?> enumType,
        Object constant,
        MutableDirectBufferEx buffer)
    {
        try
        {
            final Object builder = builderType.getConstructor().newInstance();
            final Object wrapped = builderType.getMethod("wrap", MutableDirectBufferEx.class, int.class, int.class)
                .invoke(builder, buffer, 4, SIZE);
            final Object written = builderType.getMethod("set", enumType).invoke(wrapped, constant);
            return builderType.getMethod("build").invoke(written);
        }
        catch (InvocationTargetException ex)
        {
            throw rethrow(ex.getCause());
        }
        catch (ReflectiveOperationException ex)
        {
            throw new IllegalStateException(ex);
        }
    }

    private static Object wrap(
        Class<?> flyweightType,
        DirectBufferEx buffer,
        int limit)
    {
        try
        {
            final Object flyweight = flyweightType.getConstructor().newInstance();
            return flyweightType.getMethod("wrap", DirectBufferEx.class, int.class, int.class)
                .invoke(flyweight, buffer, 4, limit);
        }
        catch (InvocationTargetException ex)
        {
            throw rethrow(ex.getCause());
        }
        catch (ReflectiveOperationException ex)
        {
            throw new IllegalStateException(ex);
        }
    }

    private static Object copy(
        Class<?> builderType,
        Class<?> flyweightType,
        Object source,
        MutableDirectBufferEx buffer)
    {
        try
        {
            final Object builder = builderType.getConstructor().newInstance();
            final Object wrapped = builderType.getMethod("wrap", MutableDirectBufferEx.class, int.class, int.class)
                .invoke(builder, buffer, 4, SIZE);
            final Object written = builderType.getMethod("set", flyweightType).invoke(wrapped, source);
            return builderType.getMethod("build").invoke(written);
        }
        catch (InvocationTargetException ex)
        {
            throw rethrow(ex.getCause());
        }
        catch (ReflectiveOperationException ex)
        {
            throw new IllegalStateException(ex);
        }
    }

    private static int limitOf(
        Class<?> flyweightType,
        Object flyweight)
    {
        try
        {
            final Method limit = flyweightType.getMethod("limit");
            return (int) limit.invoke(flyweight);
        }
        catch (InvocationTargetException ex)
        {
            throw rethrow(ex.getCause());
        }
        catch (ReflectiveOperationException ex)
        {
            throw new IllegalStateException(ex);
        }
    }

    private static RuntimeException rethrow(
        Throwable cause)
    {
        if (cause instanceof Error)
        {
            throw (Error) cause;
        }

        return cause instanceof RuntimeException ? (RuntimeException) cause : new IllegalStateException(cause);
    }

    private static void assertSameBytes(
        String message,
        ToIntFunction<MutableDirectBufferEx> bufferWriter,
        ToIntFunction<MutableDirectBufferEx> segmentWriter)
    {
        final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[SIZE + 8]);
        final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(SIZE + 40), 16, SIZE + 8);

        final int expectedLimit = bufferWriter.applyAsInt(expected);
        final int actualLimit = segmentWriter.applyAsInt(withoutPutters(actual));

        assertEquals(message + " limit", expectedLimit, actualLimit);

        final byte[] expectedBytes = new byte[expectedLimit];
        final byte[] actualBytes = new byte[actualLimit];
        expected.getBytes(0, expectedBytes);
        actual.getBytes(0, actualBytes);
        assertArrayEquals(message, expectedBytes, actualBytes);
    }

    private static void assertUntouched(
        UnsafeBufferEx backing)
    {
        final byte[] bytes = new byte[backing.capacity()];
        backing.getBytes(0, bytes);
        assertArrayEquals("wrote before checking the limit", new byte[bytes.length], bytes);
    }

    private static MutableDirectBufferEx withoutPutters(
        MutableDirectBufferEx delegate)
    {
        return (MutableDirectBufferEx) Proxy.newProxyInstance(
            SegmentFlavorUnionBuilderTest.class.getClassLoader(),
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
