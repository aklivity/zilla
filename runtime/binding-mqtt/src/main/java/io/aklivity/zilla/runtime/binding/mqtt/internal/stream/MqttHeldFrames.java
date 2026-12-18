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
package io.aklivity.zilla.runtime.binding.mqtt.internal.stream;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;

final class MqttHeldFrames
{
    static final int HEADER_LENGTH = 28;

    private final BufferPool bufferPool;

    private int slot = BufferPool.NO_SLOT;
    private int limit;
    private int position;

    MqttHeldFrames(
        BufferPool bufferPool)
    {
        this.bufferPool = bufferPool;
    }

    boolean isEmpty()
    {
        return slot == BufferPool.NO_SLOT;
    }

    boolean add(
        long streamId,
        long traceId,
        int flags,
        long endSeq,
        DirectBufferEx extensionBuffer,
        int extensionOffset,
        int extensionLength,
        DirectBufferEx payloadBuffer,
        int payloadOffset,
        int payloadLength)
    {
        final int next = bufferPool.reacquire(streamId, slot, limit + HEADER_LENGTH + extensionLength + payloadLength);
        final boolean added = next != BufferPool.NO_SLOT;

        if (added)
        {
            slot = next;

            final MutableDirectBufferEx buffer = bufferPool.buffer(slot);
            buffer.putInt(limit, flags);
            buffer.putLong(limit + 4, traceId);
            buffer.putLong(limit + 12, endSeq);
            buffer.putInt(limit + 20, extensionLength);
            buffer.putInt(limit + 24, payloadLength);
            buffer.putBytes(limit + HEADER_LENGTH, extensionBuffer, extensionOffset, extensionLength);
            buffer.putBytes(limit + HEADER_LENGTH + extensionLength, payloadBuffer, payloadOffset, payloadLength);
            limit += HEADER_LENGTH + extensionLength + payloadLength;
        }

        return added;
    }

    void drain(
        FrameProcessor processor)
    {
        boolean progress = true;

        while (progress && !isEmpty() && position < limit)
        {
            final MutableDirectBufferEx buffer = bufferPool.buffer(slot);
            final int flags = buffer.getInt(position);
            final long traceId = buffer.getLong(position + 4);
            final long endSeq = buffer.getLong(position + 12);
            final int extensionLength = buffer.getInt(position + 20);
            final int payloadLength = buffer.getInt(position + 24);
            final int extensionOffset = position + HEADER_LENGTH;
            final int payloadOffset = extensionOffset + extensionLength;

            progress = processor.process(traceId, flags, endSeq, buffer, extensionOffset, extensionLength,
                buffer, payloadOffset, payloadLength);

            if (progress)
            {
                position = payloadOffset + payloadLength;
            }
        }

        if (position >= limit)
        {
            release();
        }
        else if (position > 0)
        {
            final MutableDirectBufferEx buffer = bufferPool.buffer(slot);
            buffer.putBytes(0, buffer, position, limit - position);
            limit -= position;
            position = 0;
        }
    }

    void release()
    {
        if (!isEmpty())
        {
            bufferPool.release(slot);
            slot = BufferPool.NO_SLOT;
            limit = 0;
            position = 0;
        }
    }

    @FunctionalInterface
    interface FrameProcessor
    {
        boolean process(
            long traceId,
            int flags,
            long endSeq,
            DirectBufferEx extensionBuffer,
            int extensionOffset,
            int extensionLength,
            DirectBufferEx payloadBuffer,
            int payloadOffset,
            int payloadLength);
    }
}
