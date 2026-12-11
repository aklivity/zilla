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

import java.util.function.LongConsumer;

import org.agrona.collections.Long2LongHashMap;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.metrics.Metric;
import io.aklivity.zilla.runtime.engine.metrics.MetricContext;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.FrameFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.ResetFW;

public final class A2aActiveRequestsMetricContext implements MetricContext
{
    private final String group;
    private final Metric.Kind kind;
    private final FrameFW frameRO = new FrameFW();

    public A2aActiveRequestsMetricContext(
        String group,
        Metric.Kind kind)
    {
        this.group = group;
        this.kind = kind;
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
        return new A2aActiveRequestsMetricHandler(recorder);
    }

    private final class A2aActiveRequestsMetricHandler implements MessageConsumer
    {
        private static final long NOT_TRACKED = -1L;
        private static final long REPLY_OPENED = 0b100L;
        private static final long EXCHANGE_CLOSED = 0b11L;

        private final LongConsumer recorder;
        private final Long2LongHashMap exchanges;

        private A2aActiveRequestsMetricHandler(
            LongConsumer recorder)
        {
            this.recorder = recorder;
            this.exchanges = new Long2LongHashMap(NOT_TRACKED);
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
            final long direction = A2aUtils.direction(streamId);
            final long current = exchanges.get(exchangeId);
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                if (direction == 1L) //received
                {
                    exchanges.put(exchangeId, 0L);
                    recorder.accept(1L);
                }
                else if (current != NOT_TRACKED)
                {
                    exchanges.put(exchangeId, current | REPLY_OPENED);
                }
                break;
            case ResetFW.TYPE_ID:
            case AbortFW.TYPE_ID:
            case EndFW.TYPE_ID:
                if (current != NOT_TRACKED)
                {
                    final boolean rejected = msgTypeId == ResetFW.TYPE_ID && direction == 1L && (current & REPLY_OPENED) == 0L;
                    final long mask = rejected ? EXCHANGE_CLOSED : 1L << direction;
                    final long status = current | mask; // mark current direction as closed
                    if ((status & EXCHANGE_CLOSED) == EXCHANGE_CLOSED) // both received and sent streams are closed
                    {
                        exchanges.remove(exchangeId);
                        recorder.accept(-1L);
                    }
                    else
                    {
                        exchanges.put(exchangeId, status);
                    }
                }
                break;
            }
        }
    }
}
