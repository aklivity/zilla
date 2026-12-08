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
package io.aklivity.zilla.runtime.engine.buffer;

import java.nio.ByteBuffer;

import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;

/**
 * A pool of fixed-size slots of shared memory for temporary storage of data.
 * <p>
 * A handle returned by {@code acquire} refers to a contiguous span of one or more slots, and {@code release}
 * returns the whole span. The pool is sized in slots, and every slot of every span counts against its capacity,
 * so a pool must cover one slot for each stream that holds one, plus the slots of the spans that are held
 * concurrently. Spans are limited by a maximum span capacity, which bounds the memory a single holder can pin.
 * <p>
 * Implementations are not required to be thread-safe.
 */
public interface BufferPool
{
    int NO_SLOT = -1;

    /**
     * Returns the capacity of each slot in the buffer pool
     *
     * @return the slot capacity
     */
    int slotCapacity();

    /**
     * Reserves a slot for use by the given stream
     *
     * @param streamId  the stream identifier
     *
     * @return  reference to the acquired slot, or {@code NO_SLOT} if all slots are in use
     */
    int acquire(long streamId);

    /**
     * Reserves a contiguous span of slots, large enough for the requested capacity, for use by the given stream
     *
     * @param streamId  the stream identifier
     * @param minCapacity  the minimum capacity, in bytes, of the contiguous region
     *
     * @return  reference to the acquired span, or {@code NO_SLOT} if the request exceeds the maximum
     *          span capacity or no contiguous span is available
     */
    int acquire(long streamId, int minCapacity);

    /**
     * Ensures the given slot has a span of at least the requested capacity, preserving its contents.
     * When no slot is held, reserves a new span as {@code acquire(streamId, minCapacity)} does.
     * The returned reference may differ from the given slot, in which case the given slot is released.
     * Callers must obtain the buffer again after a successful call.
     *
     * @param streamId  the stream identifier, used only when no slot is held
     * @param slot  reference to a previously acquired slot, or {@code NO_SLOT}
     * @param minCapacity  the minimum capacity, in bytes, of the contiguous region
     *
     * @return  reference to the acquired span, or {@code NO_SLOT} if the request cannot be satisfied,
     *          in which case the given slot, if any, remains acquired and unchanged
     */
    int reacquire(long streamId, int slot, int minCapacity);

    /**
     * Returns the capacity of the span behind the given slot
     *
     * @param slot  reference to a previously acquired slot
     *
     * @return  the capacity, in bytes
     */
    int capacity(int slot);

    /**
     * Returns a buffer which can be used to write data into the given slot, spanning the capacity of its span
     *
     * @param slot  reference to a previously acquired slot
     *
     * @return  a buffer suitable for <b>one-time use only</b>
     */
    MutableDirectBufferEx buffer(int slot);

    /**
     * Returns a {@code ByteBuffer} which can be used to write data into the given slot
     *
     * @param slot  reference to a previously acquired slot
     *
     * @return  a {@code ByteBuffer} suitable for <b>one-time use only</b>
     */
    ByteBuffer byteBuffer(int slot);

    /**
     * Gets a buffer which can be used to write data into the given slot, at a specific offset
     *
     * @param slot  reference to a previously acquired slot
     * @param offset  the buffer offset into the slot
     *
     * @return  a buffer suitable for <b>one-time use only</b>
     */
    MutableDirectBufferEx buffer(int slot, int offset);

    /**
     * Releases a slot, and any span behind it, so it may be used by other streams
     *
     * @param slot  reference to a previously acquired slot
     */
    void release(int slot);

    /**
     * Returns a {@code BufferPool} backed by the same storage but that can reference a different
     * slot in parallel with the original {@code BufferPool}.
     *
     * @return a duplicate {@code BufferPool}
     */
    BufferPool duplicate();

    /**
     * Returns the number of slots currently reserved, counting every slot of each span in this buffer pool.
     *
     * @return  the number of reserved slots
     */
    int acquiredSlots();
}
