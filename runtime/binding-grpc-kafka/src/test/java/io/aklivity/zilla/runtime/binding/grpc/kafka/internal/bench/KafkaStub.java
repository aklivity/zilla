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
package io.aklivity.zilla.runtime.binding.grpc.kafka.internal.bench;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.MILLISECONDS;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.function.Consumer;

import org.agrona.collections.Long2ObjectHashMap;
import org.agrona.collections.LongArrayQueue;

import io.aklivity.zilla.runtime.binding.grpc.kafka.internal.types.KafkaCapabilities;
import io.aklivity.zilla.runtime.binding.grpc.kafka.internal.types.KafkaConditionFW;
import io.aklivity.zilla.runtime.binding.grpc.kafka.internal.types.KafkaFilterFW;
import io.aklivity.zilla.runtime.binding.grpc.kafka.internal.types.KafkaHeaderFW;
import io.aklivity.zilla.runtime.binding.grpc.kafka.internal.types.stream.KafkaBeginExFW;
import io.aklivity.zilla.runtime.binding.grpc.kafka.internal.types.stream.KafkaDataExFW;
import io.aklivity.zilla.runtime.binding.grpc.kafka.internal.types.stream.KafkaMergedDataExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.WindowFW;
import io.aklivity.zilla.specs.binding.kafka.internal.KafkaFunctions;

/**
 * Answers the Kafka streams that {@code grpc-kafka} opens, the way the produce and fetch scripts in
 * {@code binding-grpc-kafka.spec} specify.
 * <p>
 * A produce stream is acknowledged by growing its window to the received position, as Kafka does. When the
 * produce stream receives the tombstone that ends a request, the stub plays the part of the service that
 * consumes the request topic: it answers the correlate stream, the fetch stream filtered by the
 * {@code zilla:correlation-id} header of the request, with the reply message, the tombstone that ends the reply
 * and the progress flush. A fetch stream is answered with a begin that carries its partitions. In unary mode it
 * delivers one message and ends once its request has ended; in streaming mode it delivers one message for each
 * call to {@link #deliver()} and stays open.
 * <p>
 * Every answer is delayed by the configured latency; {@link #release()} delivers the delayed answers and must be
 * called from the thread that polls the engine. Stream state is pooled and frames are built into a reused buffer,
 * so the stub does not allocate in steady state.
 */
public final class KafkaStub implements BindingHandler
{
    private static final int FLAGS_COMPLETE = 0x03;
    private static final int WRITE_BUFFER_CAPACITY = 64 * 1024;
    private static final int STREAM_WINDOW = 64 * 1024;
    private static final long NO_CORRELATION = 0L;
    private static final long FNV_OFFSET = 0xcbf29ce484222325L;
    private static final long FNV_PRIME = 0x100000001b3L;
    private static final byte[] CORRELATION_ID_HEADER = "zilla:correlation-id".getBytes(UTF_8);

    private enum Kind
    {
        PRODUCE,
        CORRELATE,
        FETCH,
        UNEXPECTED
    }

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final WindowFW windowRO = new WindowFW();
    private final KafkaBeginExFW kafkaBeginExRO = new KafkaBeginExFW();
    private final KafkaDataExFW kafkaDataExRO = new KafkaDataExFW();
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
    private final Long2ObjectHashMap<StubStream> correlates = new Long2ObjectHashMap<>();
    private final List<StubStream> fetchStreams = new ArrayList<>();
    private final DirectBufferEx emptyEx = new UnsafeBufferEx(new byte[0]);
    private final DirectBufferEx fetchBeginEx;
    private final DirectBufferEx messageDataEx;
    private final DirectBufferEx tombstoneDataEx;
    private final DirectBufferEx progressFlushEx;
    private final DirectBufferEx message;
    private final long delayNanos;
    private final boolean streaming;

    private int unexpected;
    private int produced;
    private int nextFetch;

    public KafkaStub(
        int kafkaTypeId,
        long delayMillis,
        DirectBufferEx message,
        boolean streaming)
    {
        this.delayNanos = MILLISECONDS.toNanos(delayMillis);
        this.message = message;
        this.streaming = streaming;

        this.fetchBeginEx = new UnsafeBufferEx(KafkaFunctions.beginEx()
            .typeId(kafkaTypeId)
            .merged()
                .capabilities("FETCH_ONLY")
                .topic("responses")
                .partition(0, 1)
                .partition(1, 1)
                .build()
            .build());
        this.messageDataEx = new UnsafeBufferEx(KafkaFunctions.dataEx()
            .typeId(kafkaTypeId)
            .merged()
                .fetch()
                    .timestamp(0L)
                    .partition(0, 1, 2)
                    .progress(0, 2)
                    .progress(1, 1)
                    .key("test")
                    .header("meta:custom", "value")
                    .header("meta:customProperty-bin", "dGVzdA==")
                    .build()
                .build());
        this.tombstoneDataEx = new UnsafeBufferEx(KafkaFunctions.dataEx()
            .typeId(kafkaTypeId)
            .merged()
                .fetch()
                    .timestamp(0L)
                    .partition(0, 2, 2)
                    .progress(0, 3)
                    .progress(1, 1)
                    .key("test")
                    .build()
                .build());
        this.progressFlushEx = new UnsafeBufferEx(KafkaFunctions.flushEx()
            .typeId(kafkaTypeId)
            .merged()
                .fetch()
                    .progress(0, 2, 2, 2)
                    .build()
                .build());
    }

    public int unexpected()
    {
        return unexpected;
    }

    public int produced()
    {
        return produced;
    }

    public int fetching()
    {
        return fetchStreams.size();
    }

    /**
     * Delivers one message on the next fetch stream in turn, after the configured latency.
     */
    public void deliver()
    {
        final StubStream stream = fetchStreams.get(nextFetch++ % fetchStreams.size());
        stream.requestDelivery();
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

    private static boolean isCorrelationId(
        io.aklivity.zilla.runtime.binding.grpc.kafka.internal.types.OctetsFW name)
    {
        boolean matches = name.sizeof() == CORRELATION_ID_HEADER.length;

        for (int i = 0; matches && i < CORRELATION_ID_HEADER.length; i++)
        {
            matches = name.buffer().getByte(name.offset() + i) == CORRELATION_ID_HEADER[i];
        }

        return matches;
    }

    private static long hashOf(
        io.aklivity.zilla.runtime.binding.grpc.kafka.internal.types.OctetsFW value)
    {
        long hash = FNV_OFFSET;

        for (int i = 0; i < value.sizeof(); i++)
        {
            hash = (hash ^ value.buffer().getByte(value.offset() + i)) * FNV_PRIME;
        }

        return hash == NO_CORRELATION ? FNV_OFFSET : hash;
    }

    private final class StubStream
    {
        private final MessageConsumer consumer = this::onMessage;
        private final Runnable openStep = this::doOpen;
        private final Runnable ackStep = this::doAck;
        private final Runnable replyStep = this::doReplyStep;
        private final Runnable deliverStep = this::doDeliverStep;
        private final Consumer<KafkaConditionFW> conditionCapture = this::captureCondition;
        private final Consumer<KafkaFilterFW> filterCapture = filter -> filter.conditions().forEach(conditionCapture);
        private final Consumer<KafkaHeaderFW> headerCapture = this::captureHeader;

        private MessageConsumer sender;
        private Kind kind;
        private int state;
        private int pending;
        private boolean replyDue;
        private int deliveries;
        private int delivered;
        private long correlation;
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
            this.replyDue = false;
            this.deliveries = 0;
            this.delivered = 0;
            this.correlation = NO_CORRELATION;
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
                doReply();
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
            this.kind = kindOf(beginEx);

            if (kind == Kind.UNEXPECTED)
            {
                unexpected++;
                doReset();
            }
            else
            {
                if (kind == Kind.CORRELATE)
                {
                    correlates.put(correlation, this);
                }
                else if (kind == Kind.FETCH)
                {
                    fetchStreams.add(this);
                }

                doInitialWindow();
                pending++;
                schedule(openStep);
            }
        }

        private Kind kindOf(
            KafkaBeginExFW beginEx)
        {
            Kind kind = Kind.UNEXPECTED;

            if (beginEx != null && beginEx.kind() == KafkaBeginExFW.KIND_MERGED)
            {
                final KafkaCapabilities capabilities = beginEx.merged().capabilities().get();

                if (capabilities == KafkaCapabilities.PRODUCE_ONLY)
                {
                    kind = Kind.PRODUCE;
                }
                else if (capabilities == KafkaCapabilities.FETCH_ONLY)
                {
                    correlation = NO_CORRELATION;
                    beginEx.merged().filters().forEach(filterCapture);
                    kind = correlation != NO_CORRELATION ? Kind.CORRELATE : Kind.FETCH;
                }
            }

            return kind;
        }

        private void captureCondition(
            KafkaConditionFW condition)
        {
            if (condition.kind() == KafkaConditionFW.KIND_HEADER && isCorrelationId(condition.header().name()))
            {
                correlation = hashOf(condition.header().value());
            }
        }

        private void captureHeader(
            KafkaHeaderFW header)
        {
            if (isCorrelationId(header.name()))
            {
                correlation = hashOf(header.value());
            }
        }

        private void onData(
            DataFW data)
        {
            initialSeq += data.reserved();

            if (kind == Kind.PRODUCE)
            {
                if (data.payload() != null)
                {
                    produced++;
                }
                else
                {
                    onTombstone(data);
                }

                pending++;
                schedule(ackStep);
            }
        }

        private void onTombstone(
            DataFW data)
        {
            final KafkaDataExFW dataEx = data.extension().get(kafkaDataExRO::tryWrap);

            if (dataEx != null && dataEx.kind() == KafkaDataExFW.KIND_MERGED &&
                dataEx.merged().kind() == KafkaMergedDataExFW.KIND_PRODUCE)
            {
                correlation = NO_CORRELATION;
                dataEx.merged().produce().headers().forEach(headerCapture);

                final StubStream correlate = correlation != NO_CORRELATION ? correlates.get(correlation) : null;

                if (correlate != null)
                {
                    correlate.pending++;
                    schedule(correlate.replyStep);
                }
            }
        }

        private void doOpen()
        {
            pending--;

            if (!StreamState.replyClosed(state))
            {
                doReplyBegin();

                if (kind == Kind.FETCH && !streaming)
                {
                    deliveries = 1;
                }

                doDeliver();
                doReply();
            }

            doEnd();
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

        private void doReplyStep()
        {
            pending--;
            replyDue = true;
            doReply();
        }

        private void doReply()
        {
            if (kind == Kind.CORRELATE && replyDue && StreamState.replyOpening(state) && !StreamState.replyClosed(state))
            {
                final int reserved = message.capacity() + replyPad;

                if (replyAck + replyMax - replySeq >= reserved + replyPad)
                {
                    replyDue = false;
                    doReplyData(message, messageDataEx, reserved);
                    doReplyData(null, tombstoneDataEx, replyPad);
                    doReplyFlush(progressFlushEx);
                    delivered++;
                }
            }

            doEnd();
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
            doEnd();
        }

        private void doDeliver()
        {
            if (kind == Kind.FETCH)
            {
                final int reserved = message.capacity() + replyPad;

                while (deliveries > 0 && StreamState.replyOpening(state) && !StreamState.replyClosed(state) &&
                    replyAck + replyMax - replySeq >= reserved)
                {
                    doReplyData(message, messageDataEx, reserved);
                    deliveries--;
                    delivered++;
                }
            }
        }

        private void doEnd()
        {
            if (readyToEnd())
            {
                doReplyEnd();
            }

            doRecycle();
        }

        private boolean readyToEnd()
        {
            boolean ready = pending == 0 && StreamState.initialClosed(state) && StreamState.replyOpening(state) &&
                !StreamState.replyClosed(state);

            if (ready)
            {
                ready = kind == Kind.PRODUCE ||
                    kind == Kind.CORRELATE && delivered > 0 ||
                    kind == Kind.FETCH && !streaming && deliveries == 0 && delivered > 0;
            }

            return ready;
        }

        private void doRecycle()
        {
            if (sender != null && pending == 0 && StreamState.closed(state))
            {
                if (kind == Kind.CORRELATE)
                {
                    correlates.remove(correlation);
                }
                else if (kind == Kind.FETCH)
                {
                    fetchStreams.remove(this);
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

            final DirectBufferEx extension = kind == Kind.FETCH ? fetchBeginEx : emptyEx;

            final BeginFW begin = beginRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(routedId)
                .routedId(originId)
                .streamId(replyId)
                .sequence(replySeq)
                .acknowledge(replyAck)
                .state(state)
                .maximum(0)
                .affinity(0L)
                .extension(extension, 0, extension.capacity())
                .build();

            sender.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());
        }

        private void doReplyData(
            DirectBufferEx payload,
            DirectBufferEx extension,
            int reserved)
        {
            final DataFW.Builder builder = dataRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(routedId)
                .routedId(originId)
                .streamId(replyId)
                .sequence(replySeq)
                .acknowledge(replyAck)
                .state(state)
                .maximum(0)
                .flags(FLAGS_COMPLETE)
                .budgetId(0L)
                .reserved(reserved);
            final DataFW.Builder withPayload = payload != null
                ? builder.payload(payload, 0, payload.capacity())
                : builder.payload((OctetsFW) null);
            final DataFW data = withPayload
                .extension(extension, 0, extension.capacity())
                .build();

            replySeq += data.reserved();

            sender.accept(data.typeId(), data.buffer(), data.offset(), data.sizeof());
        }

        private void doReplyFlush(
            DirectBufferEx extension)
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
                .extension(extension, 0, extension.capacity())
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
