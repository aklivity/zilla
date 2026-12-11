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

import static io.aklivity.zilla.runtime.engine.metrics.MetricContext.Direction.RECEIVED;

import java.util.function.LongConsumer;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.metrics.Metric;
import io.aklivity.zilla.runtime.engine.metrics.MetricContext;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aResetExFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.ResetFW;

public final class A2aResetMetricContext implements MetricContext
{
    private final String group;
    private final Metric.Kind kind;
    private final A2aReset reset;

    A2aResetMetricContext(
        String group,
        Metric.Kind kind,
        A2aReset reset)
    {
        this.group = group;
        this.kind = kind;
        this.reset = reset;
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
        return RECEIVED;
    }

    @Override
    public MessageConsumer supply(
        LongConsumer recorder)
    {
        return new A2aResetMetricHandler(recorder);
    }

    private final class A2aResetMetricHandler implements MessageConsumer
    {
        private final LongConsumer recorder;
        private final ResetFW resetRO = new ResetFW();
        private final A2aResetExFW a2aResetExRO = new A2aResetExFW();

        private A2aResetMetricHandler(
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
            if (msgTypeId == ResetFW.TYPE_ID)
            {
                final ResetFW resetFrame = resetRO.wrap(buffer, index, index + length);
                final A2aResetExFW a2aResetEx = resetFrame.extension().get(a2aResetExRO::tryWrap);
                if (a2aResetEx != null && a2aResetEx.kind() == reset.kind())
                {
                    recorder.accept(1L);
                }
            }
        }
    }
}
