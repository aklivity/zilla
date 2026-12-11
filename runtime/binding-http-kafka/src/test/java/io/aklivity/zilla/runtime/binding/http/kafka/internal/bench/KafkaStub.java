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
package io.aklivity.zilla.runtime.binding.http.kafka.internal.bench;

import static java.util.concurrent.TimeUnit.MILLISECONDS;

import java.util.ArrayDeque;
import java.util.Queue;

import org.agrona.collections.LongArrayQueue;

import io.aklivity.zilla.runtime.binding.http.kafka.internal.types.KafkaCapabilities;
import io.aklivity.zilla.runtime.binding.http.kafka.internal.types.stream.KafkaBeginExFW;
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
import io.aklivity.zilla.specs.binding.kafka.internal.KafkaFunctions;

/**
 * Answers the Kafka merged streams that {@code http-kafka} opens, the way the scripts in
 * {@code binding-http-kafka.spec} specify. A produce stream is acknowledged by growing the stream window to the
 * received position, as Kafka does, and ended once the proxy has ended it and every data frame is acknowledged. A
 * fetch stream delivers one message, followed by a flush and the end of the stream, as the {@code get.item}
 * scripts specify, once the proxy has granted reply credit for it.
 * <p>
 * Every answer is delayed by the configured latency; {@link #release()} delivers the delayed answers and must be
 * called from the thread that polls the engine. Stream state is pooled and frames are built into a reused buffer,
 * so the stub does not allocate in steady state.
 */
public final class KafkaStub implements BindingHandler
{
    private static final int FLAGS_COMPLETE = 0x03;
    private static final int WRITE_BUFFER_CAPACITY = 64 * 1024;
    private static final int STREAM_WINDOW = 8192;
    private static final String ITEM_ID = "92d0bf92-63e0-4cfc-ae73-71dee92d1544";

    private enum Kind
    {
        PRODUCE,
        FETCH,
        UNEXPECTED
    }

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final WindowFW windowRO = new WindowFW();
    private final KafkaBeginExFW kafkaBeginExRO = new KafkaBeginExFW();
    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[WRITE_BUFFER_CAPACITY]);
    private final Queue<StubStream> idleStreams = new ArrayDeque<>();
    private final Queue<Runnable> delayedSteps = new ArrayDeque<>();
    private final LongArrayQueue delayedDeadlines = new LongArrayQueue();
    private final DirectBufferEx emptyEx = new UnsafeBufferEx(new byte[0]);
    private final DirectBufferEx fetchDataEx;
    private final DirectBufferEx fetchPayload;
    private final long delayNanos;

    private int unexpected;
    private long producedBytes;

    public KafkaStub(
        int kafkaTypeId,
        long delayMillis,
        DirectBufferEx fetchPayload)
    {
        this.delayNanos = MILLISECONDS.toNanos(delayMillis);
        this.fetchPayload = fetchPayload;
        this.fetchDataEx = new UnsafeBufferEx(KafkaFunctions.dataEx()
            .typeId(kafkaTypeId)
            .merged()
                .fetch()
                    .timestamp(1L)
                    .partition(0, 1, 2)
                    .progress(0, 2)
                    .progress(1, 1)
                    .key(ITEM_ID)
                    .header("content-type", "application/json")
                    .header("etag", "revision=42")
                    .build()
                .build());
    }

    public int unexpected()
    {
        return unexpected;
    }

    public long producedBytes()
    {
        return producedBytes;
    }

    public int release()
    {
        int released = 0;

        if (!delayedSteps.isEmpty())
        {
            final long now = System.nanoTime();

            while (!delayedSteps.isEmpty() && delayedDeadlines.peekLong() - now <= 0L)
            {
                delayedDeadlines.pollLong();
                delayedSteps.poll().run();
                released++;
            }
        }

        return released;
    }

    @Override
    public MessageConsumer newStream(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length,
        MessageConsumer sender)
    {
        StubStream stream = idleStreams.poll();

        if (stream == null)
        {
            stream = new StubStream();
        }

        return stream.reset(sender);
    }

    private void schedule(
        Runnable step)
    {
        if (delayNanos == 0L)
        {
            step.run();
        }
        else
        {
            delayedSteps.add(step);
            delayedDeadlines.addLong(System.nanoTime() + delayNanos);
        }
    }

    private static Kind kindOf(
        KafkaBeginExFW beginEx)
    {
        Kind kind = Kind.UNEXPECTED;

        if (beginEx != null && beginEx.kind() == KafkaBeginExFW.KIND_MERGED)
        {
            final KafkaCapabilities capabilities = beginEx.merged().capabilities().get();

            kind = switch (capabilities)
            {
            case PRODUCE_ONLY -> Kind.PRODUCE;
            case FETCH_ONLY -> Kind.FETCH;
            default -> Kind.UNEXPECTED;
            };
        }

        return kind;
    }

    private final class StubStream
    {
        private final MessageConsumer consumer = this::onMessage;
        private final Runnable openStep = this::doOpen;
        private final Runnable ackStep = this::doAck;
        private final Runnable deliverStep = this::doDeliverStep;

        private MessageConsumer sender;
        private Kind kind;
        private int state;
        private int pending;
        private int deliveries;
        private long originId;
        private long routedId;
        private long initialId;
        private long replyId;
        private long initialSeq;
        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private MessageConsumer reset(
            MessageConsumer sender)
        {
            this.sender = sender;
            this.kind = null;
            this.state = 0;
            this.pending = 0;
            this.deliveries = 0;
            this.initialSeq = 0L;
            this.replySeq = 0L;
            this.replyAck = 0L;
            this.replyMax = 0;
            this.replyPad = 0;
            return consumer;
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
                onBegin(beginRO.wrap(buffer, index, index + length));
                break;
            case DataFW.TYPE_ID:
                onData(dataRO.wrap(buffer, index, index + length));
                break;
            case EndFW.TYPE_ID:
                state = StreamState.closeInitial(state);
                doEnd();
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                replyAck = window.acknowledge();
                replyMax = window.maximum();
                replyPad = window.padding();
                state = StreamState.openReply(state);
                doDeliver();
                doRecycle();
                break;
            case AbortFW.TYPE_ID:
            case ResetFW.TYPE_ID:
                state = StreamState.closeReply(StreamState.closeInitial(state));
                doRecycle();
                break;
            default:
                break;
            }
        }

        private void onBegin(
            BeginFW begin)
        {
            this.originId = begin.originId();
            this.routedId = begin.routedId();
            this.initialId = begin.streamId();
            this.replyId = initialId & ~1L;
            this.state = StreamState.openInitial(state);
            this.kind = kindOf(begin.extension().get(kafkaBeginExRO::tryWrap));

            if (kind == Kind.UNEXPECTED)
            {
                unexpected++;
                doReset();
            }
            else
            {
                doInitialWindow();
                pending++;
                schedule(openStep);
            }
        }

        private void onData(
            DataFW data)
        {
            initialSeq += data.reserved();

            if (kind == Kind.PRODUCE)
            {
                producedBytes += Math.max(data.length(), 0);
                pending++;
                schedule(ackStep);
            }
        }

        private void doOpen()
        {
            pending--;

            if (!StreamState.replyClosed(state))
            {
                doReplyBegin();

                if (kind == Kind.FETCH)
                {
                    pending++;
                    schedule(deliverStep);
                }
            }

            doEnd();
        }

        private void doDeliverStep()
        {
            pending--;
            deliveries = 1;
            doDeliver();
            doRecycle();
        }

        private void doDeliver()
        {
            final int reserved = fetchPayload.capacity() + replyPad;

            if (deliveries > 0 && StreamState.replyOpening(state) && !StreamState.replyClosed(state) &&
                replyAck + replyMax - replySeq >= reserved)
            {
                doReplyData(reserved);
                doReplyFlush();
                doReplyEnd();
                deliveries--;
            }
        }

        private void doAck()
        {
            pending--;

            if (!StreamState.initialClosed(state))
            {
                doInitialWindow();
            }

            doEnd();
        }

        private void doEnd()
        {
            if (kind == Kind.PRODUCE && pending == 0 && StreamState.initialClosed(state) && !StreamState.replyClosed(state))
            {
                doReplyEnd();
            }

            doRecycle();
        }

        private void doRecycle()
        {
            if (sender != null && pending == 0 && StreamState.closed(state))
            {
                sender = null;
                idleStreams.offer(this);
            }
        }

        private void doInitialWindow()
        {
            final WindowFW window = windowRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(routedId)
                .routedId(originId)
                .streamId(initialId)
                .sequence(initialSeq)
                .acknowledge(initialSeq)
                .state(state)
                .maximum(STREAM_WINDOW)
                .budgetId(0L)
                .padding(0)
                .build();

            sender.accept(window.typeId(), window.buffer(), window.offset(), window.sizeof());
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
                .extension(emptyEx, 0, 0)
                .build();

            sender.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());
        }

        private void doReplyData(
            int reserved)
        {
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
                .reserved(reserved)
                .payload(fetchPayload, 0, fetchPayload.capacity())
                .extension(fetchDataEx, 0, fetchDataEx.capacity())
                .build();

            replySeq += data.reserved();

            sender.accept(data.typeId(), data.buffer(), data.offset(), data.sizeof());
        }

        private void doReplyFlush()
        {
            final FlushFW flush = flushRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(routedId)
                .routedId(originId)
                .streamId(replyId)
                .sequence(replySeq)
                .acknowledge(replyAck)
                .state(state)
                .maximum(0)
                .budgetId(0L)
                .extension(emptyEx, 0, 0)
                .build();

            sender.accept(flush.typeId(), flush.buffer(), flush.offset(), flush.sizeof());
        }

        private void doReplyEnd()
        {
            state = StreamState.closeReply(state);

            final EndFW end = endRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(routedId)
                .routedId(originId)
                .streamId(replyId)
                .sequence(replySeq)
                .acknowledge(replyAck)
                .state(state)
                .maximum(0)
                .build();

            sender.accept(end.typeId(), end.buffer(), end.offset(), end.sizeof());
        }

        private void doReset()
        {
            state = StreamState.closeReply(StreamState.closeInitial(state));

            final ResetFW reset = resetRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(routedId)
                .routedId(originId)
                .streamId(initialId)
                .sequence(0L)
                .acknowledge(0L)
                .state(state)
                .maximum(0)
                .build();

            sender.accept(reset.typeId(), reset.buffer(), reset.offset(), reset.sizeof());
            doRecycle();
        }
    }
}
