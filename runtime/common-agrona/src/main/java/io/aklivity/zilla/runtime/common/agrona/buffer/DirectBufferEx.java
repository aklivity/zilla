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
package io.aklivity.zilla.runtime.common.agrona.buffer;

import java.lang.foreign.MemorySegment;

import org.agrona.DirectBuffer;

public interface DirectBufferEx extends DirectBuffer
{
    MemorySegment segment();

    /**
     * The coordinate of buffer index {@code 0} within {@link #segment()}, so the byte at buffer index {@code i}
     * is at {@code segment().get(JAVA_BYTE, wrapAdjustmentEx() + i)}. Callers that read memory through
     * {@link #segment()} should address it with this value.
     * <p>
     * This is distinct from {@link #wrapAdjustment()}, which keeps its meaning as an {@code int} offset into the
     * underlying array or {@link java.nio.ByteBuffer}; an implementation whose {@link #segment()} is not
     * relative to that memory, for example one that spans the whole address space, returns the {@code long}
     * coordinate of index {@code 0} here instead. By default it equals {@link #wrapAdjustment()}.
     */
    default long wrapAdjustmentEx()
    {
        return wrapAdjustment();
    }

    void wrap(
        DirectBufferEx buffer);

    void wrap(
        DirectBufferEx buffer,
        int offset,
        int length);

    void wrap(
        MemorySegment segment);

    void wrap(
        MemorySegment segment,
        int offset,
        int length);

    void getBytes(
        int index,
        MemorySegment dstSegment,
        int dstIndex,
        int length);
}
