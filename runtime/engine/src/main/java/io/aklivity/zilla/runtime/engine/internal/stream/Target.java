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
package io.aklivity.zilla.runtime.engine.internal.stream;

import static io.aklivity.zilla.runtime.engine.internal.stream.StreamId.abortedState;
import static io.aklivity.zilla.runtime.engine.internal.stream.StreamId.instanceId;
import static io.aklivity.zilla.runtime.engine.internal.stream.StreamId.isInitial;
import static io.aklivity.zilla.runtime.engine.internal.stream.StreamId.replyId;
import static io.aklivity.zilla.runtime.engine.internal.stream.StreamId.streamIndex;
import static io.aklivity.zilla.runtime.engine.internal.stream.StreamId.throttleId;
import static io.aklivity.zilla.runtime.engine.internal.stream.StreamId.throttleIndex;
import static io.aklivity.zilla.runtime.engine.internal.types.stream.FrameFW.FIELD_OFFSET_TIMESTAMP;

import java.util.function.IntFunction;

import org.agrona.collections.Int2ObjectHashMap;
import org.agrona.collections.Long2ObjectHashMap;
import org.agrona.collections.LongHashSet;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.engine.EngineConfiguration;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.binding.function.MessagePredicate;
import io.aklivity.zilla.runtime.engine.internal.budget.BudgetHandleRegistry;
import io.aklivity.zilla.runtime.engine.internal.layouts.StreamsLayout;
import io.aklivity.zilla.runtime.engine.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.ChallengeFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.FrameFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.RedirectFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.SignalFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.WindowFW;

public final class Target implements AutoCloseable
{
    private final FrameFW frameRO = new FrameFW();

    private final ResetFW.Builder resetRW = new ResetFW.Builder();

    private final int localIndex;
    private final String targetName;
    private final AutoCloseable streamsLayout;
    private final MutableDirectBufferEx writeBuffer;
    private final boolean timestamps;
    private final Long2ObjectHashMap<MessageConsumer> correlations;
    private final Int2ObjectHashMap<MessageConsumer>[] streams;
    private final Long2ObjectHashMap<LongHashSet> streamSets;
    private final Int2ObjectHashMap<MessageConsumer>[] throttles;
    private final BudgetHandleRegistry budgetHandles;
    private final MessageConsumer writeHandler;

    private MessagePredicate streamsBuffer;


    public Target(
        EngineConfiguration config,
        int index,
        MutableDirectBufferEx writeBuffer,
        Long2ObjectHashMap<MessageConsumer> correlations,
        Int2ObjectHashMap<MessageConsumer>[] streams,
        Long2ObjectHashMap<LongHashSet> streamSets,
        Int2ObjectHashMap<MessageConsumer>[] throttles,
        BudgetHandleRegistry budgetHandles,
        IntFunction<Runnable> supplyWaker)
    {
        this.timestamps = config.timestamps();
        this.localIndex = index;

        final String targetName = String.format("data%d", index);
        this.targetName = targetName;

        final StreamsLayout streamsLayout = new StreamsLayout.Builder()
                .path(config.directory().resolve(targetName))
                .streamsCapacity(config.streamsBufferCapacity())
                .readonly(true)
                .build();
        this.streamsLayout = streamsLayout;
        final MessagePredicate streamsWrite = streamsLayout.streamsBuffer()::write;
        final Runnable waker = supplyWaker != null ? supplyWaker.apply(index) : null;
        this.streamsBuffer = waker != null ? (t, b, i, l) -> streamsWrite.test(t, b, i, l) && wake(waker) : streamsWrite;

        this.writeBuffer = writeBuffer;
        this.correlations = correlations;
        this.streams = streams;
        this.streamSets = streamSets;
        this.throttles = throttles;
        this.budgetHandles = budgetHandles;

        this.writeHandler = this::handleWrite;
    }

    public void detach()
    {
        streamsBuffer = (t, b, i, l) -> true;
    }

    @Override
    public void close() throws Exception
    {
        for (int remoteIndex = 0; remoteIndex < throttles.length; remoteIndex++)
        {
            final int remoteIndex0 = remoteIndex;
            throttles[remoteIndex].forEach((id, handler) -> doSyntheticReset(throttleId(localIndex, remoteIndex0, id), handler));
        }

        streamsLayout.close();
    }

    @Override
    public String toString()
    {
        return String.format("%s (write)", targetName);
    }

    public MessageConsumer writeHandler()
    {
        return writeHandler;
    }

    private static boolean wake(
        Runnable waker)
    {
        waker.run();

        return true;
    }

    private void handleWrite(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length)
    {
        boolean handled = false;

        if (timestamps)
        {
            ((MutableDirectBufferEx) buffer).putLong(index + FIELD_OFFSET_TIMESTAMP, System.nanoTime());
        }

        final FrameFW frame = frameRO.wrap(buffer, index, index + length);
        final long originId = frame.originId();
        final long routedId = frame.routedId();
        final long streamId = frame.streamId();

        if (streamId == 0L)
        {
            handled = handleWriteSystem(originId, routedId, streamId, msgTypeId, buffer, index, length);
        }
        else if (isInitial(streamId))
        {
            handled = handleWriteInitial(originId, routedId, streamId, msgTypeId, buffer, index, length);
        }
        else
        {
            handled = handleWriteReply(originId, routedId, streamId, msgTypeId, buffer, index, length);
        }

        if (!handled)
        {
            throw new IllegalStateException("Unable to write to streams buffer");
        }
    }

    private boolean handleWriteSystem(
        long originId,
        long routedId,
        long streamId,
        int msgTypeId,
        DirectBufferEx buffer,
        int index, int length)
    {
        boolean handled = false;

        switch (msgTypeId)
        {
        case FlushFW.TYPE_ID:
            handled = streamsBuffer.test(msgTypeId, buffer, index, length);
            break;
        case WindowFW.TYPE_ID:
            handled = streamsBuffer.test(msgTypeId, buffer, index, length);
            break;
        }

        return handled;
    }

    private boolean handleWriteInitial(
        long originId,
        long routedId,
        long streamId,
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length)
    {
        boolean handled;

        if ((msgTypeId & 0x4000_0000) == 0)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                break;
            case DataFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                break;
            case EndFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                throttles[throttleIndex(streamId)].remove(instanceId(streamId));
                budgetHandles.release(streamId);
                break;
            case AbortFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                throttles[throttleIndex(streamId)].remove(instanceId(streamId));
                budgetHandles.release(streamId);
                break;
            case FlushFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                break;
            default:
                handled = true;
                break;
            }
        }
        else
        {
            switch (msgTypeId)
            {
            case WindowFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                break;
            case ResetFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                streams[streamIndex(streamId)].remove(instanceId(streamId));
                LongHashSet streamIdSet = streamSets.get(routedId);
                if (streamIdSet != null)
                {
                    streamIdSet.remove(streamId);
                }
                releaseUnopenedReply(streamId);
                break;
            case SignalFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                break;
            case ChallengeFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                break;
            case RedirectFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                streams[streamIndex(streamId)].remove(instanceId(streamId));
                LongHashSet redirectStreamIdSet = streamSets.get(routedId);
                if (redirectStreamIdSet != null)
                {
                    redirectStreamIdSet.remove(streamId);
                }
                releaseUnopenedReply(streamId);
                break;
            default:
                handled = true;
                break;
            }
        }

        return handled;
    }

    private void releaseUnopenedReply(
        long initialId)
    {
        if (!StreamState.replyOpening(frameRO.state()))
        {
            final long reply = replyId(initialId);
            throttles[throttleIndex(reply)].remove(instanceId(reply));
            budgetHandles.release(reply);
        }
    }

    private boolean handleWriteReply(
        long originId,
        long routedId,
        long streamId,
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length)
    {
        boolean handled;

        if ((msgTypeId & 0x4000_0000) == 0)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                break;
            case DataFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                break;
            case EndFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                throttles[throttleIndex(streamId)].remove(instanceId(streamId));
                budgetHandles.release(streamId);
                break;
            case AbortFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                throttles[throttleIndex(streamId)].remove(instanceId(streamId));
                budgetHandles.release(streamId);
                break;
            case FlushFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                break;
            default:
                handled = true;
                break;
            }
        }
        else
        {
            switch (msgTypeId)
            {
            case WindowFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                break;
            case ResetFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                streams[streamIndex(streamId)].remove(instanceId(streamId));
                correlations.remove(streamId);
                break;
            case SignalFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                break;
            case ChallengeFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                break;
            case RedirectFW.TYPE_ID:
                handled = streamsBuffer.test(msgTypeId, buffer, index, length);
                streams[streamIndex(streamId)].remove(instanceId(streamId));
                correlations.remove(streamId);
                break;
            default:
                handled = true;
                break;
            }
        }

        return handled;
    }

    private void doSyntheticReset(
        long streamId,
        MessageConsumer sender)
    {
        final long syntheticId = 0L;

        final ResetFW reset = resetRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(syntheticId)
                .routedId(syntheticId)
                .streamId(streamId)
                .sequence(Long.MAX_VALUE)
                .acknowledge(0L)
                .state(abortedState(streamId))
                .maximum(0)
                .build();

        sender.accept(reset.typeId(), reset.buffer(), reset.offset(), reset.sizeof());
    }
}
