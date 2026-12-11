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

import static io.aklivity.zilla.runtime.engine.metrics.MetricContext.Direction.SENT;

import java.util.function.LongConsumer;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.metrics.Metric;
import io.aklivity.zilla.runtime.engine.metrics.MetricContext;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.A2aTaskState;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aDataExFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.DataFW;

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
        return SENT;
    }

    @Override
    public MessageConsumer supply(
        LongConsumer recorder)
    {
        return new A2aTaskStateMetricHandler(recorder);
    }

    private final class A2aTaskStateMetricHandler implements MessageConsumer
    {
        private final LongConsumer recorder;
        private final DataFW dataRO = new DataFW();
        private final A2aDataExFW a2aDataExRO = new A2aDataExFW();

        private A2aTaskStateMetricHandler(
            LongConsumer recorder)
        {
            this.recorder = recorder;
        }

        @Override
        public void accept(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            if (msgTypeId == DataFW.TYPE_ID)
            {
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                final A2aDataExFW a2aDataEx = data.extension().get(a2aDataExRO::tryWrap);
                if (a2aDataEx != null && state == stateOf(a2aDataEx))
                {
                    recorder.accept(1L);
                }
            }
        }

        private A2aTaskState stateOf(
            A2aDataExFW a2aDataEx)
        {
            A2aTaskState current;
            switch (a2aDataEx.kind())
            {
            case A2aDataExFW.KIND_TASK:
                current = a2aDataEx.task().state().get();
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
    }
}
