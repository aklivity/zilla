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
package io.aklivity.zilla.runtime.binding.mcp.internal.bench;

import java.util.ArrayDeque;
import java.util.Queue;

import io.aklivity.zilla.runtime.binding.mcp.internal.types.stream.McpBeginExFW;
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
import io.aklivity.zilla.runtime.engine.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.engine.test.EngineBench;

/**
 * Plays the application side of an mcp server. The session lifecycle stream is accepted and answered with the
 * session id, and is left open until the session ends. Each request stream is accepted and, once its whole request
 * body has arrived, answered with the pre-built result, within the reply credit it is granted, and then ended.
 * An mcp server ends the request only after the reply has ended, so the reply cannot wait for the request end.
 */
final class McpApplicationStub implements BindingHandler
{
    private static final int FLAGS_INIT = 0x02;
    private static final int FLAGS_FIN = 0x01;
    private static final int WRITE_BUFFER_CAPACITY = 64 * 1024;
    private static final DirectBufferEx EMPTY_EXTENSION = new UnsafeBufferEx(new byte[0]);

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final WindowFW windowRO = new WindowFW();
    private final McpBeginExFW mcpBeginExRO = new McpBeginExFW();
    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[WRITE_BUFFER_CAPACITY]);
    private final Queue<RequestStream> idleStreams = new ArrayDeque<>();
    private final EngineBench.FrameCounter counter = new EngineBench.FrameCounter();
    private final DirectBufferEx lifecycleBeginEx;
    private final DirectBufferEx result;
    private final int window;

    McpApplicationStub(
        byte[] lifecycleBeginEx,
        byte[] result)
    {
        this(EngineBench.DEFAULT_WINDOW, lifecycleBeginEx, result);
    }

    McpApplicationStub(
        int window,
        byte[] lifecycleBeginEx,
        byte[] result)
    {
        this.window = window;
        this.lifecycleBeginEx = new UnsafeBufferEx(lifecycleBeginEx);
        this.result = new UnsafeBufferEx(result);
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
        final BeginFW begin = beginRO.wrap(buffer, index, index + length);
        final McpBeginExFW beginEx = mcpBeginExRO.tryWrap(begin.extension().buffer(),
            begin.extension().offset(), begin.extension().limit());

        final MessageConsumer stream;

        if (beginEx != null && beginEx.kind() == McpBeginExFW.KIND_LIFECYCLE)
        {
            stream = new LifecycleStream(sender)::onMessage;
        }
        else
        {
            RequestStream request = idleStreams.poll();

            if (request == null)
            {
                request = new RequestStream();
            }

            stream = request.reset(sender);
        }

        return stream;
    }

    private final class LifecycleStream
    {
        private final MessageConsumer sender;

        private int state;
        private long originId;
        private long routedId;
        private long initialId;
        private long replyId;
        private long initialSeq;

        private LifecycleStream(
            MessageConsumer sender)
        {
            this.sender = sender;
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
                doInitialWindow(sender, originId, routedId, initialId, initialSeq, state);
                doReplyBegin();
                break;
            case DataFW.TYPE_ID:
                initialSeq += dataRO.wrap(buffer, index, index + length).reserved();
                doInitialWindow(sender, originId, routedId, initialId, initialSeq, state);
                break;
            case EndFW.TYPE_ID:
                doReplyEnd();
                break;
            default:
                break;
            }
        }

        private void doReplyBegin()
        {
            state = StreamState.openingReply(state);
            doBegin(sender, routedId, originId, replyId, state, lifecycleBeginEx);
        }

        private void doReplyEnd()
        {
            state = StreamState.closeReply(state);
            doEnd(sender, routedId, originId, replyId, 0L, 0L, state);
        }
    }

    private final class RequestStream
    {
        private final MessageConsumer consumer = this::onMessage;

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
        private int contentLength;
        private int received;
        private int step;
        private int offset;

        private MessageConsumer reset(
            MessageConsumer sender)
        {
            this.sender = sender;
            this.state = 0;
            this.initialSeq = 0L;
            this.replySeq = 0L;
            this.replyAck = 0L;
            this.replyMax = 0;
            this.replyPad = 0;
            this.received = 0;
            this.step = 0;
            this.offset = 0;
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
                this.contentLength = contentLength(mcpBeginExRO.wrap(begin.extension().buffer(),
                    begin.extension().offset(), begin.extension().limit()));
                state = StreamState.openInitial(state);
                doInitialWindow(sender, originId, routedId, initialId, initialSeq, state);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                initialSeq += data.reserved();
                received += data.length();
                doInitialWindow(sender, originId, routedId, initialId, initialSeq, state);
                if (received >= contentLength)
                {
                    doReply();
                }
                break;
            case WindowFW.TYPE_ID:
                final WindowFW windowFW = windowRO.wrap(buffer, index, index + length);
                replyAck = windowFW.acknowledge();
                replyMax = windowFW.maximum();
                replyPad = windowFW.padding();
                state = StreamState.openReply(state);
                if (step != 0)
                {
                    doReply();
                }
                break;
            case EndFW.TYPE_ID:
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

        private int contentLength(
            McpBeginExFW beginEx)
        {
            final int contentLength;

            switch (beginEx.kind())
            {
            case McpBeginExFW.KIND_TOOLS_CALL:
                contentLength = beginEx.toolsCall().contentLength();
                break;
            case McpBeginExFW.KIND_PROMPTS_GET:
                contentLength = beginEx.promptsGet().contentLength();
                break;
            case McpBeginExFW.KIND_RESOURCES_READ:
                contentLength = beginEx.resourcesRead().contentLength();
                break;
            default:
                contentLength = 0;
                break;
            }

            return contentLength;
        }

        private void doReply()
        {
            if (step == 0)
            {
                state = StreamState.openingReply(state);
                doBegin(sender, routedId, originId, replyId, state, EMPTY_EXTENSION);
                step = 1;
            }

            while (step == 1 && offset < result.capacity() && replyCredit() > replyPad)
            {
                final int length = Math.min(result.capacity() - offset, replyCredit() - replyPad);
                doReplyData(length);
                offset += length;
            }

            if (step == 1 && offset == result.capacity())
            {
                final boolean closed = StreamState.closed(state);

                state = StreamState.closeReply(state);
                doEnd(sender, routedId, originId, replyId, replySeq, replyAck, state);
                step = 2;
                release(closed);
            }
        }

        private int replyCredit()
        {
            return (int) (replyAck + replyMax - replySeq);
        }

        private void doReplyData(
            int length)
        {
            final int first = offset == 0 ? FLAGS_INIT : 0;
            final int last = offset + length == result.capacity() ? FLAGS_FIN : 0;

            final DataFW data = dataRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(routedId)
                .routedId(originId)
                .streamId(replyId)
                .sequence(replySeq)
                .acknowledge(replyAck)
                .state(state)
                .maximum(0)
                .flags(first | last)
                .budgetId(0L)
                .reserved(length + replyPad)
                .payload(result, offset, length)
                .extension(EMPTY_EXTENSION, 0, 0)
                .build();

            replySeq += data.reserved();

            sender.accept(data.typeId(), data.buffer(), data.offset(), data.sizeof());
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

    private void doInitialWindow(
        MessageConsumer sender,
        long originId,
        long routedId,
        long initialId,
        long initialSeq,
        int state)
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

    private void doBegin(
        MessageConsumer sender,
        long originId,
        long routedId,
        long streamId,
        int state,
        DirectBufferEx extension)
    {
        final BeginFW begin = beginRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(originId)
            .routedId(routedId)
            .streamId(streamId)
            .sequence(0L)
            .acknowledge(0L)
            .state(state)
            .maximum(0)
            .affinity(0L)
            .extension(extension, 0, extension.capacity())
            .build();

        sender.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());
    }

    private void doEnd(
        MessageConsumer sender,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state)
    {
        final EndFW end = endRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(originId)
            .routedId(routedId)
            .streamId(streamId)
            .sequence(sequence)
            .acknowledge(acknowledge)
            .state(state)
            .maximum(0)
            .extension(EMPTY_EXTENSION, 0, 0)
            .build();

        sender.accept(end.typeId(), end.buffer(), end.offset(), end.sizeof());
    }
}
