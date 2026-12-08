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
package io.aklivity.zilla.runtime.binding.sse.kafka.internal.bench;

import static java.util.concurrent.TimeUnit.MILLISECONDS;

import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

import org.agrona.collections.LongArrayQueue;

import io.aklivity.zilla.runtime.binding.sse.kafka.internal.types.KafkaCapabilities;
import io.aklivity.zilla.runtime.binding.sse.kafka.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.sse.kafka.internal.types.stream.KafkaBeginExFW;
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
import io.aklivity.zilla.specs.binding.kafka.internal.KafkaFunctions;

/**
 * Answers the Kafka merged fetch streams that {@code sse-kafka} opens for event streams, the way the
 * {@code binding-sse-kafka.spec} scripts specify: it grants the initial window and replies with the begin, delivers
 * each requested message as a complete data frame carrying a merged fetch data extension with the partition, the
 * progress, the key and the headers, and ends the reply when the stream is ended.
 * <p>
 * Messages are delivered round robin over the open streams by {@link #deliver()}, each only as far as the reply
 * window the proxy grants allows. Every answer is delayed by the configured latency; {@link #release()} delivers the
 * delayed answers and must be called from the thread that polls the engine. Stream state is pooled and frames are
 * built into a reused buffer, so the stub does not allocate in steady state.
 */
public final class KafkaStub implements BindingHandler
{
    private static final int FLAGS_COMPLETE = 0x03;
    private static final int WRITE_BUFFER_CAPACITY = 64 * 1024;
    private static final int STREAM_WINDOW = 8192;
    private static final long OFFSET_MARKER = 0x0102030405060708L;
    private static final long FIRST_OFFSET = 2L;
    private static final String TOPIC = "test";

    private final BeginFW beginRO = new BeginFW();
    private final WindowFW windowRO = new WindowFW();
    private final KafkaBeginExFW kafkaBeginExRO = new KafkaBeginExFW();
    private final String16FW topicRO = new String16FW(TOPIC);
    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[WRITE_BUFFER_CAPACITY]);
    private final DirectBufferEx emptyEx = new UnsafeBufferEx(new byte[0]);
    private final Queue<StubStream> idleStreams = new ArrayDeque<>();
    private final Queue<Runnable> delayedSteps = new ArrayDeque<>();
    private final LongArrayQueue delayedDeadlines = new LongArrayQueue();
    private final List<StubStream> deliverables = new ArrayList<>();
    private final long delayNanos;
    private final int kafkaTypeId;

    private DirectBufferEx deliveryPayload;
    private MutableDirectBufferEx deliveryEx;
    private int[] offsetPositions;
    private int next;
    private int opened;
    private int filtered;
    private int resumed;
    private int unexpected;

    public KafkaStub(
        int kafkaTypeId,
        long delayMillis)
    {
        this.kafkaTypeId = kafkaTypeId;
        this.delayNanos = MILLISECONDS.toNanos(delayMillis);
    }

    /**
     * Sets the message that {@link #deliver()} sends: {@code payload} with a data extension that has the key
     * {@code key}, the header {@code header}, and when {@code etag} is set the header {@code etag}. Streams that
     * open after this call are eligible for delivery.
     */
    public void message(
        DirectBufferEx payload,
        boolean etag)
    {
        final var builder = KafkaFunctions.dataEx()
            .typeId(kafkaTypeId)
            .merged()
                .fetch()
                    .timestamp(1L)
                    .partition(0, OFFSET_MARKER, FIRST_OFFSET)
                    .progress(0, OFFSET_MARKER)
                    .progress(1, 1L)
                    .key("key")
                    .header("header", "value");

        final byte[] template = (etag ? builder.header("etag", "revision=42") : builder).build().build();

        final UnsafeBufferEx view = new UnsafeBufferEx(template);
        final List<Integer> positions = new ArrayList<>();
        for (int offset = 0; offset + Long.BYTES <= template.length; offset++)
        {
            if (view.getLong(offset, ByteOrder.LITTLE_ENDIAN) == OFFSET_MARKER)
            {
                positions.add(offset);
            }
        }

        if (positions.isEmpty())
        {
            throw new IllegalStateException("offset marker not found in delivery data extension");
        }

        this.deliveryPayload = payload;
        this.deliveryEx = new UnsafeBufferEx(template.clone());
        this.offsetPositions = positions.stream().mapToInt(Integer::intValue).toArray();
    }

    /**
     * Delivers one message on the next open stream, after the configured latency.
     */
    public void deliver()
    {
        if (deliverables.isEmpty())
        {
            throw new IllegalStateException("no open stream to deliver on");
        }

        next = next >= deliverables.size() ? 0 : next;
        deliverables.get(next++).requestDelivery();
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

    public int opened()
    {
        return opened;
    }

    public int filtered()
    {
        return filtered;
    }

    public int resumed()
    {
        return resumed;
    }

    public int unexpected()
    {
        return unexpected;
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

    private boolean isMessagesFetch(
        KafkaBeginExFW beginEx)
    {
        return beginEx != null &&
            beginEx.kind() == KafkaBeginExFW.KIND_MERGED &&
            beginEx.merged().capabilities().get() == KafkaCapabilities.FETCH_ONLY &&
            beginEx.merged().topic().equals(topicRO);
    }

    private final class StubStream
    {
        private final MessageConsumer consumer = this::onMessage;
        private final Runnable openStep = this::doOpen;
        private final Runnable deliverStep = this::doDeliverStep;
        private final Runnable endStep = this::doEndStep;

        private MessageConsumer sender;
        private int state;
        private int pending;
        private int deliverIndex;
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
        private long deliveryOffset;

        private MessageConsumer reset(
            MessageConsumer sender)
        {
            this.sender = sender;
            this.state = 0;
            this.pending = 0;
            this.deliverIndex = -1;
            this.deliveries = 0;
            this.initialSeq = 0L;
            this.replySeq = 0L;
            this.replyAck = 0L;
            this.replyMax = 0;
            this.replyPad = 0;
            this.deliveryOffset = FIRST_OFFSET;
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
            case EndFW.TYPE_ID:
                state = StreamState.closeInitial(state);
                pending++;
                schedule(endStep);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                replyAck = window.acknowledge();
                replyMax = window.maximum();
                replyPad = window.padding();
                state = StreamState.openReply(state);
                doDeliver();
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

            final KafkaBeginExFW beginEx = begin.extension().get(kafkaBeginExRO::tryWrap);

            if (isMessagesFetch(beginEx))
            {
                opened++;
                filtered += beginEx.merged().filters().isEmpty() ? 0 : 1;
                resumed += beginEx.merged().partitions().anyMatch(p -> p.partitionOffset() >= 0L) ? 1 : 0;

                if (deliveryEx != null)
                {
                    deliverIndex = deliverables.size();
                    deliverables.add(this);
                }

                doInitialWindow();
                pending++;
                schedule(openStep);
            }
            else
            {
                unexpected++;
                doReset();
            }
        }

        private void doOpen()
        {
            pending--;

            if (!StreamState.replyClosed(state))
            {
                doReplyBegin();
            }

            doRecycle();
        }

        private void requestDelivery()
        {
            pending++;
            schedule(deliverStep);
        }

        private void doDeliverStep()
        {
            pending--;
            deliveries++;
            doDeliver();
            doRecycle();
        }

        private void doDeliver()
        {
            final int reserved = deliveryPayload != null ? deliveryPayload.capacity() + replyPad : 0;

            while (deliveries > 0 && StreamState.replyOpened(state) && !StreamState.replyClosed(state) &&
                replyAck + replyMax - replySeq >= reserved)
            {
                for (int position : offsetPositions)
                {
                    deliveryEx.putLong(position, deliveryOffset, ByteOrder.LITTLE_ENDIAN);
                }

                doReplyData(reserved);
                deliveryOffset++;
                deliveries--;
            }
        }

        private void doEndStep()
        {
            pending--;

            if (!StreamState.replyClosed(state))
            {
                doReplyEnd();
            }

            doRecycle();
        }

        private void doRecycle()
        {
            if (sender != null && pending == 0 && StreamState.closed(state))
            {
                if (deliverIndex != -1)
                {
                    final StubStream last = deliverables.remove(deliverables.size() - 1);

                    if (last != this)
                    {
                        deliverables.set(deliverIndex, last);
                        last.deliverIndex = deliverIndex;
                    }

                    deliverIndex = -1;
                }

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
                .extension(emptyEx, 0, emptyEx.capacity())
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
                .payload(deliveryPayload, 0, deliveryPayload.capacity())
                .extension(deliveryEx, 0, deliveryEx.capacity())
                .build();

            replySeq += data.reserved();

            sender.accept(data.typeId(), data.buffer(), data.offset(), data.sizeof());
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
