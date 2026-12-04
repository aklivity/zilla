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
import java.nio.ByteOrder;
import java.util.Set;
import java.util.function.ToIntFunction;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.Array16FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.Array32FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.Array8FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.List32FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.List8FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.Map16FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.Map32FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.Map8FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.String8FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.FlatParentFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.ListWithArrayOfStructFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.ListWithMissingFieldByteOfMixedFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.ListWithMissingFieldByteOfPrimitivesFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.ListWithMissingFieldByteOfStringsFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.inner.ListWithPhysicalAndLogicalLengthFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.listFixed.ListOfPrimitivesFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.listFixedNetwork.ListOfPrimitivesNetworkFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * The segment flavor writes the length and count prefixes, the appended items, entries and fields of arrays, maps
 * and lists through the segment, never through the buffer accessors, leaves the same bytes behind as the buffer
 * flavor, and refuses to write beyond the max limit because a segment has no bounds of its own.
 */
public class SegmentFlavorCollectionBuilderTest
{
    private static final Set<String> PUTTERS =
        Set.of("putByte", "putChar", "putShort", "putInt", "putLong", "putFloat", "putDouble", "putBytes");

    private static final ByteOrder[] BYTE_ORDERS = {ByteOrder.BIG_ENDIAN, ByteOrder.LITTLE_ENDIAN};

    private static final ByteOrder[] NATIVE_BYTE_ORDER = {ByteOrder.nativeOrder()};

    private static final int CAPACITY = 512;

    private static final int OFFSET = 4;

    @Test
    public void shouldWriteArray8ThroughSegment()
    {
        for (int count = 0; count < 6; count++)
        {
            final int items = count;
            assertSameBytes("array8 " + count,
                buffer -> array8(buffer, items),
                buffer -> segmentArray8(buffer, items));
        }
    }

    @Test
    public void shouldWriteArray8ItemsThroughSegment()
    {
        final UnsafeBufferEx source = new UnsafeBufferEx(new byte[CAPACITY]);
        final Array8FW<String8FW> array = array8Value(source, 4);
        final DirectBufferEx items = array.items();

        assertSameBytes("array8 items",
            buffer -> new Array8FW.Builder<>(new String8FW.Builder(), new String8FW())
                .wrap(buffer, OFFSET, CAPACITY)
                .items(items, 0, items.capacity(), array.fieldCount(), 8)
                .build()
                .limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array8FW.Builder<>(
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW())
                .wrap(buffer, OFFSET, CAPACITY)
                .items(items, 0, items.capacity(), array.fieldCount(), 8)
                .build()
                .limit());
    }

    @Test
    public void shouldWriteArray16ThroughSegment()
    {
        for (ByteOrder byteOrder : BYTE_ORDERS)
        {
            for (int count = 0; count < 6; count++)
            {
                final int items = count;
                assertSameBytes("array16 " + byteOrder + " " + count,
                    buffer -> array16(buffer, byteOrder, items),
                    buffer -> segmentArray16(buffer, byteOrder, items));
            }
        }
    }

    @Test
    public void shouldWriteArray16ItemsThroughSegment()
    {
        for (ByteOrder byteOrder : BYTE_ORDERS)
        {
            final UnsafeBufferEx source = new UnsafeBufferEx(new byte[CAPACITY]);
            final Array16FW<String8FW> array = new Array16FW.Builder<>(new String8FW.Builder(), new String8FW(), byteOrder)
                .wrap(source, 0, CAPACITY)
                .item(item -> item.set("one", UTF_8))
                .item(item -> item.set("two", UTF_8))
                .build();
            final DirectBufferEx items = array.items();

            assertSameBytes("array16 items " + byteOrder,
                buffer -> new Array16FW.Builder<>(new String8FW.Builder(), new String8FW(), byteOrder)
                    .wrap(buffer, OFFSET, CAPACITY)
                    .items(items, 0, items.capacity(), array.fieldCount(), 4)
                    .build()
                    .limit(),
                buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array16FW.Builder<>(
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder(),
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(), byteOrder)
                    .wrap(buffer, OFFSET, CAPACITY)
                    .items(items, 0, items.capacity(), array.fieldCount(), 4)
                    .build()
                    .limit());
        }
    }

    @Test
    public void shouldWriteArray32ThroughSegment()
    {
        for (ByteOrder byteOrder : BYTE_ORDERS)
        {
            for (int count = 0; count < 6; count++)
            {
                final int items = count;
                assertSameBytes("array32 " + byteOrder + " " + count,
                    buffer -> array32(buffer, byteOrder, items),
                    buffer -> segmentArray32(buffer, byteOrder, items));
            }
        }
    }

    @Test
    public void shouldWriteArray32ItemsThroughSegment()
    {
        for (ByteOrder byteOrder : BYTE_ORDERS)
        {
            final UnsafeBufferEx source = new UnsafeBufferEx(new byte[CAPACITY]);
            final Array32FW<String8FW> array = new Array32FW.Builder<>(new String8FW.Builder(), new String8FW(), byteOrder)
                .wrap(source, 0, CAPACITY)
                .item(item -> item.set("one", UTF_8))
                .item(item -> item.set("two", UTF_8))
                .build();
            final DirectBufferEx items = array.items();

            assertSameBytes("array32 items " + byteOrder,
                buffer -> new Array32FW.Builder<>(new String8FW.Builder(), new String8FW(), byteOrder)
                    .wrap(buffer, OFFSET, CAPACITY)
                    .items(items, 0, items.capacity(), array.fieldCount(), 4)
                    .build()
                    .limit(),
                buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array32FW.Builder<>(
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder(),
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(), byteOrder)
                    .wrap(buffer, OFFSET, CAPACITY)
                    .items(items, 0, items.capacity(), array.fieldCount(), 4)
                    .build()
                    .limit());
        }
    }

    @Test
    public void shouldNotWriteArrayItemsBeyondMaxLimit()
    {
        final UnsafeBufferEx source = new UnsafeBufferEx(new byte[CAPACITY]);
        final Array8FW<String8FW> array = array8Value(source, 4);
        final DirectBufferEx items = array.items();
        final UnsafeBufferEx target = new UnsafeBufferEx(allocateDirect(CAPACITY + 32), 16, CAPACITY);

        assertThrows(IndexOutOfBoundsException.class, () ->
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array8FW.Builder<>(
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW())
                .wrap(withoutPutters(target), OFFSET, OFFSET + 2 + items.capacity() - 1)
                .items(items, 0, items.capacity(), array.fieldCount(), 8));

        assertUntouched(target, OFFSET + 2);
    }

    @Test
    public void shouldWriteMap8ThroughSegment()
    {
        for (int count = 0; count < 5; count++)
        {
            final int entries = count;
            assertSameBytes("map8 " + count,
                buffer -> map8(buffer, entries),
                buffer -> segmentMap8(buffer, entries));
        }
    }

    @Test
    public void shouldWriteMap8EntriesThroughSegment()
    {
        final UnsafeBufferEx source = new UnsafeBufferEx(new byte[CAPACITY]);
        final Map8FW<String8FW, String8FW> map = map8Value(source, 3);
        final DirectBufferEx entries = map.entries();

        assertSameBytes("map8 entries",
            buffer -> new Map8FW.Builder<>(new String8FW(), new String8FW(), new String8FW.Builder(), new String8FW.Builder())
                .wrap(buffer, OFFSET, CAPACITY)
                .entries(entries, 0, entries.capacity(), map.fieldCount())
                .build()
                .limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map8FW.Builder<>(
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder())
                .wrap(buffer, OFFSET, CAPACITY)
                .entries(entries, 0, entries.capacity(), map.fieldCount())
                .build()
                .limit());
    }

    @Test
    public void shouldWriteMap16ThroughSegment()
    {
        for (ByteOrder byteOrder : NATIVE_BYTE_ORDER)
        {
            for (int count = 0; count < 5; count++)
            {
                final int entries = count;
                assertSameBytes("map16 " + byteOrder + " " + count,
                    buffer -> map16(buffer, byteOrder, entries),
                    buffer -> segmentMap16(buffer, byteOrder, entries));
            }
        }
    }

    @Test
    public void shouldWriteMap16EntriesThroughSegment()
    {
        for (ByteOrder byteOrder : NATIVE_BYTE_ORDER)
        {
            final UnsafeBufferEx source = new UnsafeBufferEx(new byte[CAPACITY]);
            final Map16FW<String8FW, String8FW> map = map16Value(source, byteOrder, 3);
            final DirectBufferEx entries = map.entries();

            assertSameBytes("map16 entries " + byteOrder,
                buffer -> new Map16FW.Builder<>(new String8FW(), new String8FW(), new String8FW.Builder(),
                    new String8FW.Builder(), byteOrder)
                    .wrap(buffer, OFFSET, CAPACITY)
                    .entries(entries, 0, entries.capacity(), map.fieldCount())
                    .build()
                    .limit(),
                buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map16FW.Builder<>(
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(),
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(),
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder(),
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder(),
                    byteOrder)
                    .wrap(buffer, OFFSET, CAPACITY)
                    .entries(entries, 0, entries.capacity(), map.fieldCount())
                    .build()
                    .limit());
        }
    }

    @Test
    public void shouldWriteMap32ThroughSegment()
    {
        for (ByteOrder byteOrder : BYTE_ORDERS)
        {
            for (int count = 0; count < 5; count++)
            {
                final int entries = count;
                assertSameBytes("map32 " + byteOrder + " " + count,
                    buffer -> map32(buffer, byteOrder, entries),
                    buffer -> segmentMap32(buffer, byteOrder, entries));
            }
        }
    }

    @Test
    public void shouldWriteMap32EntriesThroughSegment()
    {
        for (ByteOrder byteOrder : BYTE_ORDERS)
        {
            final UnsafeBufferEx source = new UnsafeBufferEx(new byte[CAPACITY]);
            final Map32FW<String8FW, String8FW> map = new Map32FW.Builder<>(new String8FW(), new String8FW(),
                new String8FW.Builder(), new String8FW.Builder(), byteOrder)
                .wrap(source, 0, CAPACITY)
                .entry(key -> key.set("k1", UTF_8), value -> value.set("v1", UTF_8))
                .entry(key -> key.set("k2", UTF_8), value -> value.set("v2", UTF_8))
                .build();
            final DirectBufferEx entries = map.entries();

            assertSameBytes("map32 entries " + byteOrder,
                buffer -> new Map32FW.Builder<>(new String8FW(), new String8FW(), new String8FW.Builder(),
                    new String8FW.Builder(), byteOrder)
                    .wrap(buffer, OFFSET, CAPACITY)
                    .entries(entries, 0, entries.capacity(), map.fieldCount())
                    .build()
                    .limit(),
                buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map32FW.Builder<>(
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(),
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(),
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder(),
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder(),
                    byteOrder)
                    .wrap(buffer, OFFSET, CAPACITY)
                    .entries(entries, 0, entries.capacity(), map.fieldCount())
                    .build()
                    .limit());
        }
    }

    @Test
    public void shouldNotWriteMapEntriesBeyondMaxLimit()
    {
        final UnsafeBufferEx source = new UnsafeBufferEx(new byte[CAPACITY]);
        final Map8FW<String8FW, String8FW> map = map8Value(source, 3);
        final DirectBufferEx entries = map.entries();
        final UnsafeBufferEx target = new UnsafeBufferEx(allocateDirect(CAPACITY + 32), 16, CAPACITY);

        assertThrows(IndexOutOfBoundsException.class, () ->
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map8FW.Builder<>(
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder())
                .wrap(withoutPutters(target), OFFSET, OFFSET + 2 + entries.capacity() - 1)
                .entries(entries, 0, entries.capacity(), map.fieldCount()));

        assertUntouched(target, OFFSET + 2);
    }

    @Test
    public void shouldWriteList8ThroughSegment()
    {
        final UnsafeBufferEx source = new UnsafeBufferEx(new byte[CAPACITY]);
        final int sourceLimit = new String8FW.Builder().wrap(source, 0, CAPACITY).set("field", UTF_8).build().limit();

        assertSameBytes("list8",
            buffer -> new List8FW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .fields(1, source, 0, sourceLimit)
                .fields(1, source, 0, sourceLimit)
                .build()
                .limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.List8FW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .fields(1, source, 0, sourceLimit)
                .fields(1, source, 0, sourceLimit)
                .build()
                .limit());
    }

    @Test
    public void shouldWriteList8FieldsFromVisitorThroughSegment()
    {
        assertSameBytes("list8 visitor",
            buffer -> new List8FW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .field((b, o, m) -> new String8FW.Builder().wrap(b, o, m).set("first", UTF_8).build().sizeof())
                .field((b, o, m) -> new String8FW.Builder().wrap(b, o, m).set("second", UTF_8).build().sizeof())
                .build()
                .limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.List8FW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .field((b, o, m) -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW
                    .Builder().wrap(b, o, m).set("first", UTF_8).build().sizeof())
                .field((b, o, m) -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW
                    .Builder().wrap(b, o, m).set("second", UTF_8).build().sizeof())
                .build()
                .limit());
    }

    @Test
    public void shouldWriteList32ThroughSegment()
    {
        final UnsafeBufferEx source = new UnsafeBufferEx(new byte[CAPACITY]);
        final int sourceLimit = new String8FW.Builder().wrap(source, 0, CAPACITY).set("field", UTF_8).build().limit();

        for (ByteOrder byteOrder : BYTE_ORDERS)
        {
            assertSameBytes("list32 " + byteOrder,
                buffer -> new List32FW.Builder(byteOrder)
                    .wrap(buffer, OFFSET, CAPACITY)
                    .fields(1, source, 0, sourceLimit)
                    .fields(1, source, 0, sourceLimit)
                    .build()
                    .limit(),
                buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.List32FW
                    .Builder(byteOrder)
                    .wrap(buffer, OFFSET, CAPACITY)
                    .fields(1, source, 0, sourceLimit)
                    .fields(1, source, 0, sourceLimit)
                    .build()
                    .limit());
        }
    }

    @Test
    public void shouldNotWriteListFieldsBeyondMaxLimit()
    {
        final UnsafeBufferEx source = new UnsafeBufferEx(new byte[CAPACITY]);
        final int sourceLimit = new String8FW.Builder().wrap(source, 0, CAPACITY).set("field", UTF_8).build().limit();
        final UnsafeBufferEx target = new UnsafeBufferEx(allocateDirect(CAPACITY + 32), 16, CAPACITY);

        assertThrows(IndexOutOfBoundsException.class, () ->
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.List8FW.Builder()
                .wrap(withoutPutters(target), OFFSET, OFFSET + 2 + sourceLimit - 1)
                .fields(1, source, 0, sourceLimit));

        assertUntouched(target, OFFSET + 2);
    }

    @Test
    public void shouldWriteListOfPrimitivesThroughSegment()
    {
        assertSameBytes("list of primitives",
            buffer -> new ListOfPrimitivesFW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .label("label")
                .small(200)
                .medium(60000)
                .count(0xfedcba98L)
                .total(-64L)
                .build()
                .limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.listFixed
                .ListOfPrimitivesFW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .label("label")
                .small(200)
                .medium(60000)
                .count(0xfedcba98L)
                .total(-64L)
                .build()
                .limit());
    }

    @Test
    public void shouldWriteNetworkListOfPrimitivesThroughSegment()
    {
        assertSameBytes("network list of primitives",
            buffer -> new ListOfPrimitivesNetworkFW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .label("label")
                .small(200)
                .medium(60000)
                .count(0xfedcba98L)
                .total(-64L)
                .build()
                .limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.listFixedNetwork
                .ListOfPrimitivesNetworkFW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .label("label")
                .small(200)
                .medium(60000)
                .count(0xfedcba98L)
                .total(-64L)
                .build()
                .limit());
    }

    @Test
    public void shouldWriteListWithStringFlyweightThroughSegment()
    {
        final UnsafeBufferEx source = new UnsafeBufferEx(new byte[CAPACITY]);
        final String8FW field0 = new String8FW.Builder().wrap(source, 0, CAPACITY).set("first", UTF_8).build();
        final String8FW field2 = new String8FW.Builder().wrap(source, 32, CAPACITY).set("third", UTF_8).build();

        assertSameBytes("list with string flyweight",
            buffer -> new ListWithPhysicalAndLogicalLengthFW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .field0(field0)
                .field1(4000000000L)
                .field2(field2)
                .build()
                .limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .ListWithPhysicalAndLogicalLengthFW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .field0(new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW()
                    .wrap(source, 0, CAPACITY))
                .field1(4000000000L)
                .field2(new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW()
                    .wrap(source, 32, CAPACITY))
                .build()
                .limit());
    }

    @Test
    public void shouldWriteListWithArrayFieldThroughSegment()
    {
        final UnsafeBufferEx source = new UnsafeBufferEx(new byte[CAPACITY]);
        new Array32FW.Builder<>(new FlatParentFW.Builder(), new FlatParentFW())
            .wrap(source, 0, CAPACITY)
            .item(item -> item.fixed1(7L))
            .item(item -> item.fixed1(9L))
            .build();

        assertSameBytes("list with array field",
            buffer -> new ListWithArrayOfStructFW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .requiredField("required")
                .arrayField(new Array32FW<>(new FlatParentFW()).wrap(source, 0, CAPACITY))
                .build()
                .limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .ListWithArrayOfStructFW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .requiredField("required")
                .arrayField(new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array32FW<>(
                    new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner.FlatParentFW())
                    .wrap(source, 0, CAPACITY))
                .build()
                .limit());
    }

    @Test
    public void shouldWriteListWithMissingFieldBytesOfPrimitivesThroughSegment()
    {
        assertSameBytes("missing field bytes of primitives, all set",
            buffer -> new ListWithMissingFieldByteOfPrimitivesFW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .field0(60000)
                .field1(4000000000L)
                .field2(40001)
                .build()
                .limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .ListWithMissingFieldByteOfPrimitivesFW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .field0(60000)
                .field1(4000000000L)
                .field2(40001)
                .build()
                .limit());

        assertSameBytes("missing field bytes of primitives, skipping a field",
            buffer -> new ListWithMissingFieldByteOfPrimitivesFW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .field0(60000)
                .field2(40001)
                .build()
                .limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .ListWithMissingFieldByteOfPrimitivesFW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .field0(60000)
                .field2(40001)
                .build()
                .limit());
    }

    @Test
    public void shouldWriteListWithMissingFieldBytesOfStringsThroughSegment()
    {
        assertSameBytes("missing field bytes of strings",
            buffer -> new ListWithMissingFieldByteOfStringsFW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .field0("first")
                .field2("third")
                .build()
                .limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .ListWithMissingFieldByteOfStringsFW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .field0("first")
                .field2("third")
                .build()
                .limit());
    }

    @Test
    public void shouldWriteListWithMissingFieldBytesOfMixedThroughSegment()
    {
        assertSameBytes("missing field bytes of mixed",
            buffer -> new ListWithMissingFieldByteOfMixedFW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .field0("first")
                .field3(4000000000L)
                .build()
                .limit(),
            buffer -> new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .ListWithMissingFieldByteOfMixedFW.Builder()
                .wrap(buffer, OFFSET, CAPACITY)
                .field0("first")
                .field3(4000000000L)
                .build()
                .limit());
    }

    @Test
    public void shouldNotWriteMissingFieldByteBeyondMaxLimit()
    {
        final UnsafeBufferEx target = new UnsafeBufferEx(allocateDirect(CAPACITY + 32), 16, CAPACITY);

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
            .ListWithMissingFieldByteOfPrimitivesFW.Builder builder =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.inner
                .ListWithMissingFieldByteOfPrimitivesFW.Builder()
                .wrap(withoutPutters(target), OFFSET, OFFSET + 8 + 2);

        builder.field0(60000);

        assertThrows(IndexOutOfBoundsException.class, () -> builder.field2(40001));
        assertUntouched(target, OFFSET + 8 + 2);
    }

    private static Array8FW<String8FW> array8Value(
        MutableDirectBufferEx buffer,
        int count)
    {
        final Array8FW.Builder<String8FW.Builder, String8FW> builder =
            new Array8FW.Builder<>(new String8FW.Builder(), new String8FW()).wrap(buffer, 0, CAPACITY);
        for (int i = 0; i < count; i++)
        {
            final String value = "item" + i;
            builder.item(item -> item.set(value, UTF_8));
        }
        return builder.build();
    }

    private static int array8(
        MutableDirectBufferEx buffer,
        int count)
    {
        final Array8FW.Builder<String8FW.Builder, String8FW> builder =
            new Array8FW.Builder<>(new String8FW.Builder(), new String8FW()).wrap(buffer, OFFSET, CAPACITY);
        for (int i = 0; i < count; i++)
        {
            final String value = "item" + i;
            builder.item(item -> item.set(value, UTF_8));
        }
        return builder.build().limit();
    }

    private static int segmentArray8(
        MutableDirectBufferEx buffer,
        int count)
    {
        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array8FW.Builder<
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder,
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW> builder =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array8FW.Builder<>(
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW())
                .wrap(buffer, OFFSET, CAPACITY);
        for (int i = 0; i < count; i++)
        {
            final String value = "item" + i;
            builder.item(item -> item.set(value, UTF_8));
        }
        return builder.build().limit();
    }

    private static int array16(
        MutableDirectBufferEx buffer,
        ByteOrder byteOrder,
        int count)
    {
        final Array16FW.Builder<String8FW.Builder, String8FW> builder =
            new Array16FW.Builder<>(new String8FW.Builder(), new String8FW(), byteOrder).wrap(buffer, OFFSET, CAPACITY);
        for (int i = 0; i < count; i++)
        {
            final String value = "item" + i;
            builder.item(item -> item.set(value, UTF_8));
        }
        return builder.build().limit();
    }

    private static int segmentArray16(
        MutableDirectBufferEx buffer,
        ByteOrder byteOrder,
        int count)
    {
        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array16FW.Builder<
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder,
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW> builder =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array16FW.Builder<>(
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(), byteOrder)
                .wrap(buffer, OFFSET, CAPACITY);
        for (int i = 0; i < count; i++)
        {
            final String value = "item" + i;
            builder.item(item -> item.set(value, UTF_8));
        }
        return builder.build().limit();
    }

    private static int array32(
        MutableDirectBufferEx buffer,
        ByteOrder byteOrder,
        int count)
    {
        final Array32FW.Builder<String8FW.Builder, String8FW> builder =
            new Array32FW.Builder<>(new String8FW.Builder(), new String8FW(), byteOrder).wrap(buffer, OFFSET, CAPACITY);
        for (int i = 0; i < count; i++)
        {
            final String value = "item" + i;
            builder.item(item -> item.set(value, UTF_8));
        }
        return builder.build().limit();
    }

    private static int segmentArray32(
        MutableDirectBufferEx buffer,
        ByteOrder byteOrder,
        int count)
    {
        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array32FW.Builder<
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder,
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW> builder =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array32FW.Builder<>(
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(), byteOrder)
                .wrap(buffer, OFFSET, CAPACITY);
        for (int i = 0; i < count; i++)
        {
            final String value = "item" + i;
            builder.item(item -> item.set(value, UTF_8));
        }
        return builder.build().limit();
    }

    private static Map8FW<String8FW, String8FW> map8Value(
        MutableDirectBufferEx buffer,
        int count)
    {
        final Map8FW.Builder<String8FW, String8FW, String8FW.Builder, String8FW.Builder> builder =
            new Map8FW.Builder<>(new String8FW(), new String8FW(), new String8FW.Builder(), new String8FW.Builder())
                .wrap(buffer, 0, CAPACITY);
        for (int i = 0; i < count; i++)
        {
            final String key = "key" + i;
            final String value = "value" + i;
            builder.entry(k -> k.set(key, UTF_8), v -> v.set(value, UTF_8));
        }
        return builder.build();
    }

    private static Map16FW<String8FW, String8FW> map16Value(
        MutableDirectBufferEx buffer,
        ByteOrder byteOrder,
        int count)
    {
        final Map16FW.Builder<String8FW, String8FW, String8FW.Builder, String8FW.Builder> builder =
            new Map16FW.Builder<>(new String8FW(), new String8FW(), new String8FW.Builder(), new String8FW.Builder(),
                byteOrder).wrap(buffer, 0, CAPACITY);
        for (int i = 0; i < count; i++)
        {
            final String key = "key" + i;
            final String value = "value" + i;
            builder.entry(k -> k.set(key, UTF_8), v -> v.set(value, UTF_8));
        }
        return builder.build();
    }

    private static int map8(
        MutableDirectBufferEx buffer,
        int count)
    {
        final Map8FW.Builder<String8FW, String8FW, String8FW.Builder, String8FW.Builder> builder =
            new Map8FW.Builder<>(new String8FW(), new String8FW(), new String8FW.Builder(), new String8FW.Builder())
                .wrap(buffer, OFFSET, CAPACITY);
        for (int i = 0; i < count; i++)
        {
            final String key = "key" + i;
            final String value = "value" + i;
            builder.entry(k -> k.set(key, UTF_8), v -> v.set(value, UTF_8));
        }
        return builder.build().limit();
    }

    private static int segmentMap8(
        MutableDirectBufferEx buffer,
        int count)
    {
        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map8FW.Builder<
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW,
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW,
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder,
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder> builder =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map8FW.Builder<>(
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder())
                .wrap(buffer, OFFSET, CAPACITY);
        for (int i = 0; i < count; i++)
        {
            final String key = "key" + i;
            final String value = "value" + i;
            builder.entry(k -> k.set(key, UTF_8), v -> v.set(value, UTF_8));
        }
        return builder.build().limit();
    }

    private static int map16(
        MutableDirectBufferEx buffer,
        ByteOrder byteOrder,
        int count)
    {
        final Map16FW.Builder<String8FW, String8FW, String8FW.Builder, String8FW.Builder> builder =
            new Map16FW.Builder<>(new String8FW(), new String8FW(), new String8FW.Builder(), new String8FW.Builder(),
                byteOrder).wrap(buffer, OFFSET, CAPACITY);
        for (int i = 0; i < count; i++)
        {
            final String key = "key" + i;
            final String value = "value" + i;
            builder.entry(k -> k.set(key, UTF_8), v -> v.set(value, UTF_8));
        }
        return builder.build().limit();
    }

    private static int segmentMap16(
        MutableDirectBufferEx buffer,
        ByteOrder byteOrder,
        int count)
    {
        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map16FW.Builder<
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW,
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW,
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder,
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder> builder =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map16FW.Builder<>(
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder(),
                byteOrder)
                .wrap(buffer, OFFSET, CAPACITY);
        for (int i = 0; i < count; i++)
        {
            final String key = "key" + i;
            final String value = "value" + i;
            builder.entry(k -> k.set(key, UTF_8), v -> v.set(value, UTF_8));
        }
        return builder.build().limit();
    }

    private static int map32(
        MutableDirectBufferEx buffer,
        ByteOrder byteOrder,
        int count)
    {
        final Map32FW.Builder<String8FW, String8FW, String8FW.Builder, String8FW.Builder> builder =
            new Map32FW.Builder<>(new String8FW(), new String8FW(), new String8FW.Builder(), new String8FW.Builder(),
                byteOrder).wrap(buffer, OFFSET, CAPACITY);
        for (int i = 0; i < count; i++)
        {
            final String key = "key" + i;
            final String value = "value" + i;
            builder.entry(k -> k.set(key, UTF_8), v -> v.set(value, UTF_8));
        }
        return builder.build().limit();
    }

    private static int segmentMap32(
        MutableDirectBufferEx buffer,
        ByteOrder byteOrder,
        int count)
    {
        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map32FW.Builder<
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW,
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW,
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder,
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder> builder =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Map32FW.Builder<>(
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder(),
                new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder(),
                byteOrder)
                .wrap(buffer, OFFSET, CAPACITY);
        for (int i = 0; i < count; i++)
        {
            final String key = "key" + i;
            final String value = "value" + i;
            builder.entry(k -> k.set(key, UTF_8), v -> v.set(value, UTF_8));
        }
        return builder.build().limit();
    }

    private static void assertSameBytes(
        String message,
        ToIntFunction<MutableDirectBufferEx> bufferFlavor,
        ToIntFunction<MutableDirectBufferEx> segmentFlavor)
    {
        final UnsafeBufferEx expected = new UnsafeBufferEx(new byte[CAPACITY]);
        final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(CAPACITY + 32), 16, CAPACITY);

        final int expectedLimit = bufferFlavor.applyAsInt(expected);
        final int actualLimit = segmentFlavor.applyAsInt(withoutPutters(actual));

        assertEquals(message + " limit", expectedLimit, actualLimit);

        final byte[] expectedBytes = new byte[expectedLimit];
        final byte[] actualBytes = new byte[actualLimit];
        expected.getBytes(0, expectedBytes);
        actual.getBytes(0, actualBytes);
        assertArrayEquals(message, expectedBytes, actualBytes);
    }

    private static void assertUntouched(
        UnsafeBufferEx buffer,
        int fromIndex)
    {
        for (int index = fromIndex; index < buffer.capacity(); index++)
        {
            assertEquals("untouched byte at " + index, 0, buffer.getByte(index));
        }
    }

    private static MutableDirectBufferEx withoutPutters(
        MutableDirectBufferEx delegate)
    {
        return (MutableDirectBufferEx) Proxy.newProxyInstance(
            SegmentFlavorCollectionBuilderTest.class.getClassLoader(),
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
