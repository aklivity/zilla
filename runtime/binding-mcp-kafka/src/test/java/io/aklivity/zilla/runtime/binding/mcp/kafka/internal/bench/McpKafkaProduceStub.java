/*
 * Copyright 2021-2026 Aklivity Inc
 *
 * Licensed under the Aklivity Community License (the "License"); you may not use
 * this file except in compliance with the License.  You may obtain a copy of the
 * License at
 *
 *   https://www.aklivity.io/aklivity-community-license/
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OF ANY KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations under the License.
 */
package io.aklivity.zilla.runtime.binding.mcp.kafka.internal.bench;

import java.util.ArrayDeque;
import java.util.Queue;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.engine.test.EngineBench;

/**
 * Plays the kafka side of a produce: each stream is accepted, and once the whole record has arrived it is
 * acknowledged with a flush that carries the partition, offset and timestamp it was written at. The stream is
 * ended when the request ends.
 */
final class McpKafkaProduceStub implements BindingHandler
{
    private static final int FLAGS_FIN = 0x01;
    private static final int WRITE_BUFFER_CAPACITY = 64 * 1024;
    private static final DirectBufferEx EMPTY_EXTENSION = new UnsafeBufferEx(new byte[0]);

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[WRITE_BUFFER_CAPACITY]);
    private final Queue<ProduceStream> idleStreams = new ArrayDeque<>();
    private final EngineBench.FrameCounter counter = new EngineBench.FrameCounter();
    private final DirectBufferEx acknowledgement;
    private final int window;

    McpKafkaProduceStub(
        byte[] acknowledgement)
    {
        this(EngineBench.DEFAULT_WINDOW, acknowledgement);
    }

    McpKafkaProduceStub(
        int window,
        byte[] acknowledgement)
    {
        this.window = window;
        this.acknowledgement = new UnsafeBufferEx(acknowledgement);
    }

    EngineBench.FrameCounter counter()
    {
        return counter;
    }

    @Override
    public MessageConsumer newStream(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length,
        MessageConsumer sender)
    {
        ProduceStream stream = idleStreams.poll();

        if (stream == null)
        {
            stream = new ProduceStream();
        }

        return stream.reset(sender);
    }

    private final class ProduceStream
    {
        private final MessageConsumer consumer = this::onMessage;

        private MessageConsumer sender;
        private int state;
        private long originId;
        private long routedId;
        private long initialId;
        private long replyId;
        private long initialSeq;

        private MessageConsumer reset(
            MessageConsumer sender)
        {
            this.sender = sender;
            this.state = 0;
            this.initialSeq = 0L;
            return consumer;
        }

        private void onMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            counter.accept(msgTypeId, buffer, index, length);

            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                this.originId = begin.originId();
                this.routedId = begin.routedId();
                this.initialId = begin.streamId();
                this.replyId = initialId & ~1L;
                state = StreamState.openInitial(state);
                doInitialWindow();
                doReplyBegin();
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                initialSeq += data.reserved();
                doInitialWindow();
                if ((data.flags() & FLAGS_FIN) != 0)
                {
                    doAcknowledge();
                }
                break;
            case EndFW.TYPE_ID:
                doReplyEnd();
                closeInitial();
                break;
            case AbortFW.TYPE_ID:
            case ResetFW.TYPE_ID:
                closeStream();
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
                .sequence(0L)
                .acknowledge(0L)
                .state(state)
                .maximum(0)
                .affinity(0L)
                .extension(EMPTY_EXTENSION, 0, 0)
                .build();

            sender.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());
        }

        private void doAcknowledge()
        {
            final FlushFW flush = flushRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(routedId)
                .routedId(originId)
                .streamId(replyId)
                .sequence(0L)
                .acknowledge(0L)
                .state(state)
                .maximum(0)
                .budgetId(0L)
                .reserved(0)
                .extension(acknowledgement, 0, acknowledgement.capacity())
                .build();

            sender.accept(flush.typeId(), flush.buffer(), flush.offset(), flush.sizeof());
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

        private void doReplyEnd()
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                final EndFW end = endRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                    .originId(routedId)
                    .routedId(originId)
                    .streamId(replyId)
                    .sequence(0L)
                    .acknowledge(0L)
                    .state(state)
                    .maximum(0)
                    .extension(EMPTY_EXTENSION, 0, 0)
                    .build();

                sender.accept(end.typeId(), end.buffer(), end.offset(), end.sizeof());
            }
        }

        private void closeInitial()
        {
            final boolean closed = StreamState.closed(state);

            state = StreamState.closeInitial(state);
            release(closed);
        }

        private void closeStream()
        {
            final boolean closed = StreamState.closed(state);

            state = StreamState.closeReply(StreamState.closeInitial(state));
            release(closed);
        }

        private void release(
            boolean closed)
        {
            if (!closed && StreamState.closed(state))
            {
                idleStreams.offer(this);
            }
        }
    }
}
