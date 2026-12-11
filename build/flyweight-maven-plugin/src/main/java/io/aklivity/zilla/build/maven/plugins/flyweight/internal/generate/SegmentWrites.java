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
package io.aklivity.zilla.build.maven.plugins.flyweight.internal.generate;

import static io.aklivity.zilla.build.maven.plugins.flyweight.internal.generate.TypeNames.MEMORY_SEGMENT_TYPE;
import static io.aklivity.zilla.build.maven.plugins.flyweight.internal.generate.TypeNames.VALUE_LAYOUT_TYPE;

import java.nio.ByteOrder;

import com.squareup.javapoet.CodeBlock;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.Accessor;

final class SegmentWrites
{
    private SegmentWrites()
    {
    }

    static CodeBlock byteAt(
        Accessor accessor,
        String index,
        String value)
    {
        return accessor == Accessor.SEGMENT
            ? CodeBlock.of("segment().set($T.JAVA_BYTE, base() + $L, $L)", VALUE_LAYOUT_TYPE, index, value)
            : CodeBlock.of("buffer().putByte($L, $L)", index, value);
    }

    static CodeBlock lengthAt(
        Accessor accessor,
        String putter,
        String index,
        String value)
    {
        return accessor == Accessor.SEGMENT
            ? CodeBlock.of("segment().set(byteOrder == $T.BIG_ENDIAN ? LENGTH_BIG_ENDIAN : LENGTH_LITTLE_ENDIAN, " +
                "base() + $L, $L)", ByteOrder.class, index, value)
            : CodeBlock.of("buffer().$L($L, $L, byteOrder)", putter, index, value);
    }

    static CodeBlock copyFromBuffer(
        Accessor accessor,
        String index,
        String source,
        String sourceIndex,
        String length)
    {
        return accessor == Accessor.SEGMENT
            ? CodeBlock.of("$T.copy($L.segment(), $L.wrapAdjustmentEx() + $L, segment(), base() + $L, $L)",
                MEMORY_SEGMENT_TYPE, source, source, sourceIndex, index, length)
            : CodeBlock.of("buffer().putBytes($L, $L, $L, $L)", index, source, sourceIndex, length);
    }

    static CodeBlock copyFromFlyweight(
        Accessor accessor,
        String index,
        String flyweight)
    {
        return copyFromBuffer(accessor, index, flyweight + ".buffer()", flyweight + ".offset()", flyweight + ".sizeof()");
    }

    static CodeBlock copyFromArray(
        Accessor accessor,
        String index,
        String array,
        String arrayIndex,
        String length)
    {
        return accessor == Accessor.SEGMENT
            ? CodeBlock.of("$T.copy($L, $L, segment(), $T.JAVA_BYTE, base() + $L, $L)",
                MEMORY_SEGMENT_TYPE, array, arrayIndex, VALUE_LAYOUT_TYPE, index, length)
            : CodeBlock.of("buffer().putBytes($L, $L, $L, $L)", index, array, arrayIndex, length);
    }

    static CodeBlock copyWholeArray(
        Accessor accessor,
        String index,
        String array)
    {
        return accessor == Accessor.SEGMENT
            ? copyFromArray(accessor, index, array, "0", array + ".length")
            : CodeBlock.of("buffer().putBytes($L, $L)", index, array);
    }

    static CodeBlock valueAt(
        CodeBlock layout,
        String index,
        Object value)
    {
        return CodeBlock.of("segment().set($L, base() + $L, $L)", layout, index, value);
    }
}
