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
package io.aklivity.zilla.runtime.engine.limit;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.EndFW;

/**
 * Holds a stream while the limits of its route are asked, then creates it and replays what arrived meanwhile.
 * <p>
 * No window has been given while waiting, so only the end or abort of the stream can arrive.
 * </p>
 */
public final class PendingStream implements MessageConsumer
{
    private final BufferPool bufferPool;
    private final RouteAdmission admission;
    private final Factory factory;
    private final Runnable reject;
    private final int beginSize;

    private MessageConsumer delegate;
    private int slot;
    private int endSize;

    /**
     * Creates the stream once decided.
     */
    @FunctionalInterface
    public interface Factory
    {
        MessageConsumer newStream(
            DirectBufferEx begin,
            int index,
            int length);
    }

    /**
     * Holds a stream until the pending decision of the admission is answered.
     *
     * @param bufferPool     a pool for the exclusive use of held streams, such as a duplicate
     * @param streamId       the stream identifier
     * @param begin          the buffer holding the BEGIN frame
     * @param index          the offset of the BEGIN frame
     * @param length         the length of the BEGIN frame
     * @param traceId        the trace identifier
     * @param authorization  the authorization of the caller
     * @param admission      the admission with a pending decision
     * @param factory        creates the stream, returning {@code null} when no route admits it
     * @param reject         refuses the stream when the factory returns {@code null}
     * @return the consumer of the stream, or {@code null} if it cannot be held
     */
    public static MessageConsumer hold(
        BufferPool bufferPool,
        long streamId,
        DirectBufferEx begin,
        int index,
        int length,
        long traceId,
        long authorization,
        RouteAdmission admission,
        Factory factory,
        Runnable reject)
    {
        PendingStream pending = null;

        final int slot = bufferPool.acquire(streamId);
        if (slot != BufferPool.NO_SLOT)
        {
            bufferPool.buffer(slot).putBytes(0, begin, index, length);
            pending = new PendingStream(bufferPool, slot, length, admission, factory, reject);
            admission.acquire(traceId, authorization, pending::onAdmission);
        }

        return pending;
    }

    private PendingStream(
        BufferPool bufferPool,
        int slot,
        int beginSize,
        RouteAdmission admission,
        Factory factory,
        Runnable reject)
    {
        this.bufferPool = bufferPool;
        this.slot = slot;
        this.beginSize = beginSize;
        this.admission = admission;
        this.factory = factory;
        this.reject = reject;
    }

    @Override
    public void accept(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length)
    {
        if (delegate != null)
        {
            delegate.accept(msgTypeId, buffer, index, length);
        }
        else if (slot != BufferPool.NO_SLOT)
        {
            switch (msgTypeId)
            {
            case EndFW.TYPE_ID:
                bufferPool.buffer(slot).putBytes(beginSize, buffer, index, length);
                endSize = length;
                break;
            case AbortFW.TYPE_ID:
                admission.close();
                release();
                break;
            default:
                break;
            }
        }
    }

    private void onAdmission()
    {
        if (slot != BufferPool.NO_SLOT)
        {
            final MutableDirectBufferEx buffer = bufferPool.buffer(slot);
            final MessageConsumer newStream = factory.newStream(buffer, 0, beginSize);

            if (newStream == null)
            {
                reject.run();
            }
            else
            {
                // the decision may have led to another one, which holds its own copy of the begin
                if (endSize != 0)
                {
                    newStream.accept(EndFW.TYPE_ID, buffer, beginSize, endSize);
                }
                delegate = newStream;
            }

            release();
        }
    }

    private void release()
    {
        bufferPool.release(slot);
        slot = BufferPool.NO_SLOT;
    }
}
