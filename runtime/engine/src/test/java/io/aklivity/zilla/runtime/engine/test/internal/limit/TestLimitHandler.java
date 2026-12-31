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
package io.aklivity.zilla.runtime.engine.test.internal.limit;

import java.time.Duration;
import java.util.function.LongSupplier;

import org.agrona.collections.Long2LongHashMap;

import io.aklivity.zilla.runtime.engine.limit.LimitHandler;
import io.aklivity.zilla.runtime.engine.limit.LimitKind;

/**
 * Admits while units remain of a fixed number.
 */
public final class TestLimitHandler implements LimitHandler
{
    private final LongSupplier clock;
    private final Duration retry;
    private final LimitKind kind;

    private final Long2LongHashMap costs = new Long2LongHashMap(-1L);

    private long remaining;
    private long sequence;

    TestLimitHandler(
        LongSupplier clock,
        long permits,
        Duration retry,
        LimitKind kind)
    {
        this.clock = clock;
        this.remaining = permits;
        this.retry = retry;
        this.kind = kind;
    }

    @Override
    public long acquire(
        long traceId,
        long bindingId,
        long guardId,
        long authorization,
        long cost)
    {
        final long permitId;
        if (remaining > 0L)
        {
            remaining -= cost;
            permitId = ++sequence;
            costs.put(permitId, cost);
        }
        else
        {
            permitId = REFUSED;
        }

        return permitId;
    }

    @Override
    public void consume(
        long permitId,
        long units)
    {
        remaining -= units;
    }

    @Override
    public void release(
        long permitId)
    {
        costs.remove(permitId);
    }

    @Override
    public void cancel(
        long permitId)
    {
        final long cost = costs.remove(permitId);
        remaining += Math.max(cost, 0L);
    }

    @Override
    public long retryAt(
        long guardId,
        long authorization)
    {
        return retry != null ? clock.getAsLong() + retry.toMillis() : 0L;
    }

    @Override
    public String counter(
        long guardId,
        long authorization)
    {
        return "test";
    }

    @Override
    public LimitKind kind()
    {
        return kind;
    }
}
