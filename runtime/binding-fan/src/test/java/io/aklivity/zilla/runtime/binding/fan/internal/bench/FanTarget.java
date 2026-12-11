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
package io.aklivity.zilla.runtime.binding.fan.internal.bench;

import io.aklivity.zilla.runtime.binding.fan.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.fan.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.fan.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.fan.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.fan.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.fan.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;

/**
 * Accepts the single stream a fan server opens to its exit on behalf of all its members, replies to it and keeps it
 * open, acknowledges every message the members send up it, and sends one message at a time down it, within the
 * reply credit the fan server has granted.
 */
final class FanTarget implements BindingHandler
{
    private static final int WRITE_BUFFER_CAPACITY = 64 * 1024;
    private static final int FLAGS_COMPLETE = 0x03;

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final WindowFW windowRO = new WindowFW();
    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[WRITE_BUFFER_CAPACITY]);
    private final int window;

    private MessageConsumer sender;
    private int state;
    private long originId;
    private long routedId;
    private long initialId;
    private long replyId;
    private long initialSeq;
    private long replySeq;
    private long replyAck;
    private int replyMax;
    private int replyPad;
    private long receivedBytes;
    private long sentBytes;
    private int receivedMessages;

    FanTarget(
        int window)
    {
        this.window = window;
    }

    boolean ready()
    {
        return StreamState.replyOpened(state);
    }

    int credit()
    {
        return (int) (replyAck + replyMax - replySeq) - replyPad;
    }

    long receivedBytes()
    {
        return receivedBytes;
    }

    int receivedMessages()
    {
        return receivedMessages;
    }

    long sentBytes()
    {
        return sentBytes;
    }

    @Override
    public MessageConsumer newStream(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length,
        MessageConsumer sender)
    {
        this.sender = sender;
        return this::onMessage;
    }

    void send(
        DirectBufferEx payload)
    {
        final int length = payload.capacity();

        final DataFW data = dataRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(routedId)
            .routedId(originId)
            .streamId(replyId)
            .sequence(replySeq)
            .acknowledge(replyAck)
            .state(state)
            .maximum(0)
            .flags(FLAGS_COMPLETE)
            .budgetId(0L)
            .reserved(length + replyPad)
            .payload(payload, 0, length)
            .build();

        replySeq += data.reserved();
        sentBytes += length;

        sender.accept(data.typeId(), data.buffer(), data.offset(), data.sizeof());
    }

    private void onMessage(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length)
    {
        switch (msgTypeId)
        {
        case BeginFW.TYPE_ID:
            final BeginFW begin = beginRO.wrap(buffer, index, index + length);
            originId = begin.originId();
            routedId = begin.routedId();
            initialId = begin.streamId();
            replyId = initialId & ~1L;
            state = StreamState.openInitial(state);
            doReplyBegin();
            doInitialWindow();
            break;
        case DataFW.TYPE_ID:
            final DataFW data = dataRO.wrap(buffer, index, index + length);
            initialSeq += data.reserved();
            receivedBytes += data.payload().sizeof();
            receivedMessages++;
            doInitialWindow();
            break;
        case WindowFW.TYPE_ID:
            final WindowFW windowFW = windowRO.wrap(buffer, index, index + length);
            replyAck = windowFW.acknowledge();
            replyMax = windowFW.maximum();
            replyPad = windowFW.padding();
            state = StreamState.openReply(state);
            break;
        case EndFW.TYPE_ID:
        case AbortFW.TYPE_ID:
        case ResetFW.TYPE_ID:
            state = StreamState.closeReply(StreamState.closeInitial(state));
            break;
        default:
            break;
        }
    }

    private void doReplyBegin()
    {
        state = StreamState.openingReply(state);

        final BeginFW begin = beginRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(routedId)
            .routedId(originId)
            .streamId(replyId)
            .sequence(replySeq)
            .acknowledge(replyAck)
            .state(state)
            .maximum(0)
            .affinity(0L)
            .build();

        sender.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());
    }

    private void doInitialWindow()
    {
        final WindowFW windowFW = windowRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(routedId)
            .routedId(originId)
            .streamId(initialId)
            .sequence(initialSeq)
            .acknowledge(initialSeq)
            .state(state)
            .maximum(window)
            .budgetId(0L)
            .padding(0)
            .build();

        sender.accept(windowFW.typeId(), windowFW.buffer(), windowFW.offset(), windowFW.sizeof());
    }
}
