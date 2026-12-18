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
package io.aklivity.zilla.runtime.metrics.a2a.internal;

import static io.aklivity.zilla.runtime.engine.metrics.MetricContext.Direction.BOTH;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.A2aUtils.initialId;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_CANCEL_TASK;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_SEND_MESSAGE;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_SEND_STREAMING_MESSAGE;

import java.util.function.LongConsumer;

import org.agrona.collections.Long2LongHashMap;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.metrics.Metric;
import io.aklivity.zilla.runtime.engine.metrics.MetricContext;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.A2aTaskState;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aDataExFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.FrameFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.ResetFW;

public final class A2aTaskStateMetricContext implements MetricContext
{
    private final String group;
    private final Metric.Kind kind;
    private final A2aTaskState state;

    A2aTaskStateMetricContext(
        String group,
        Metric.Kind kind,
        A2aTaskState state)
    {
        this.group = group;
        this.kind = kind;
        this.state = state;
    }

    @Override
    public String group()
    {
        return group;
    }

    @Override
    public Metric.Kind kind()
    {
        return kind;
    }

    @Override
    public Direction direction()
    {
        return BOTH;
    }

    @Override
    public MessageConsumer supply(
        LongConsumer recorder)
    {
        return new A2aTaskStateMetricHandler(recorder);
    }

    private final class A2aTaskStateMetricHandler implements MessageConsumer
    {
        private static final long NOT_TRACKED = -1L;

        private final LongConsumer recorder;
        private final Long2LongHashMap operations;
        private final FrameFW frameRO = new FrameFW();
        private final BeginFW beginRO = new BeginFW();
        private final DataFW dataRO = new DataFW();
        private final A2aBeginExFW a2aBeginExRO = new A2aBeginExFW();
        private final A2aDataExFW a2aDataExRO = new A2aDataExFW();

        private A2aTaskStateMetricHandler(
            LongConsumer recorder)
        {
            this.recorder = recorder;
            this.operations = new Long2LongHashMap(NOT_TRACKED);
        }

        @Override
        public void accept(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            final FrameFW frame = frameRO.wrap(buffer, index, index + length);
            final long streamId = frame.streamId();
            final long exchangeId = initialId(streamId);
            final long streamDirection = A2aUtils.direction(streamId);

            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                if (streamDirection == 1L)
                {
                    onRequestBegin(exchangeId, buffer, index, length);
                }
                break;
            case DataFW.TYPE_ID:
                if (streamDirection == 0L)
                {
                    onReplyData(exchangeId, buffer, index, length);
                }
                break;
            case EndFW.TYPE_ID:
                if (streamDirection == 0L)
                {
                    operations.remove(exchangeId);
                }
                break;
            case AbortFW.TYPE_ID:
            case ResetFW.TYPE_ID:
                operations.remove(exchangeId);
                break;
            }
        }

        private void onRequestBegin(
            long exchangeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            final BeginFW begin = beginRO.wrap(buffer, index, index + length);
            final A2aBeginExFW a2aBeginEx = begin.extension().get(a2aBeginExRO::tryWrap);
            if (a2aBeginEx != null)
            {
                operations.put(exchangeId, a2aBeginEx.kind());
            }
        }

        private void onReplyData(
            long exchangeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            final DataFW data = dataRO.wrap(buffer, index, index + length);
            final A2aDataExFW a2aDataEx = data.extension().get(a2aDataExRO::tryWrap);
            if (a2aDataEx != null && state == firstHandState(exchangeId, a2aDataEx))
            {
                recorder.accept(1L);
            }
        }

        private A2aTaskState firstHandState(
            long exchangeId,
            A2aDataExFW a2aDataEx)
        {
            A2aTaskState current;
            switch (a2aDataEx.kind())
            {
            case A2aDataExFW.KIND_TASK:
                current = returnsTask(exchangeId) ? a2aDataEx.task().state().get() : null;
                break;
            case A2aDataExFW.KIND_STATUS_UPDATE:
                current = a2aDataEx.statusUpdate().state().get();
                break;
            default:
                current = null;
                break;
            }
            return current;
        }

        private boolean returnsTask(
            long exchangeId)
        {
            final long operation = operations.get(exchangeId);
            return operation == KIND_SEND_MESSAGE ||
                operation == KIND_SEND_STREAMING_MESSAGE ||
                operation == KIND_CANCEL_TASK;
        }
    }
}
