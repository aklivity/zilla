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

import static io.aklivity.zilla.build.maven.plugins.flyweight.internal.generate.TypeNames.VALUE_LAYOUT_TYPE;

import com.squareup.javapoet.CodeBlock;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.Accessor;

final class SegmentReads
{
    private SegmentReads()
    {
    }

    static CodeBlock byteAt(
        Accessor accessor,
        String buffer,
        String index)
    {
        return read(accessor, buffer, "getByte", "JAVA_BYTE", index);
    }

    static CodeBlock intAt(
        Accessor accessor,
        String buffer,
        String index)
    {
        return read(accessor, buffer, "getInt", "JAVA_INT_UNALIGNED", index);
    }

    static CodeBlock longAt(
        Accessor accessor,
        String buffer,
        String index)
    {
        return read(accessor, buffer, "getLong", "JAVA_LONG_UNALIGNED", index);
    }

    static CodeBlock bufferLocal(
        Accessor accessor)
    {
        return accessor == Accessor.SEGMENT
            ? CodeBlock.of("")
            : CodeBlock.builder().addStatement("final DirectBufferEx buffer = buffer()").build();
    }

    private static CodeBlock read(
        Accessor accessor,
        String buffer,
        String getter,
        String layout,
        String index)
    {
        return accessor == Accessor.SEGMENT
            ? CodeBlock.of("segment().get($T.$L, base() + $L)", VALUE_LAYOUT_TYPE, layout, index)
            : CodeBlock.of("$L.$L($L)", buffer, getter, index);
    }
}
