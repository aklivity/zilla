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
package io.aklivity.zilla.runtime.engine.internal.registry;

import java.util.function.LongConsumer;
import java.util.function.LongFunction;

import org.agrona.collections.Long2ObjectHashMap;

import io.aklivity.zilla.config.engine.LimitCostConfig;
import io.aklivity.zilla.config.engine.LimitedConfig;
import io.aklivity.zilla.config.engine.RouteConfig;
import io.aklivity.zilla.runtime.engine.limit.LimitHandler;
import io.aklivity.zilla.runtime.engine.limit.LimitKind;
import io.aklivity.zilla.runtime.engine.limit.RouteLimiter;

/**
 * Applies each limit of a route in turn, so that they all admit or none is consumed.
 */
final class EngineRouteLimiter implements RouteLimiter
{
    private final LongFunction<LimitHandler> supplyLimit;
    private final long bindingId;
    private final long guardId;
    private final long[] limitIds;
    private final long[] admitUnits;
    private final LimitCostConfig[][] byteCosts;
    private final Long2ObjectHashMap<long[]> permitsById;

    private long sequence;
    private long retryAt;
    private LimitKind refusedBy;

    EngineRouteLimiter(
        LongFunction<LimitHandler> supplyLimit,
        long bindingId,
        RouteConfig route)
    {
        this.supplyLimit = supplyLimit;
        this.bindingId = bindingId;
        this.guardId = route.guardId;
        this.limitIds = route.limited.stream().mapToLong(l -> l.id).toArray();
        this.admitUnits = route.limited.stream().mapToLong(EngineRouteLimiter::admitUnits).toArray();
        this.byteCosts = route.limited.stream()
            .map(l -> l.costs.stream()
                .filter(c -> LimitCostConfig.MEASURE_BYTES.equals(c.measure))
                .toArray(LimitCostConfig[]::new))
            .toArray(LimitCostConfig[][]::new);
        this.permitsById = limitIds.length > 1 ? new Long2ObjectHashMap<>() : null;
    }

    @Override
    public long admit(
        long traceId,
        long authorization)
    {
        final long[] permits = new long[limitIds.length];
        boolean refused = false;
        boolean waiting = false;

        for (int index = 0; !waiting && index < limitIds.length; index++)
        {
            final LimitHandler handler = supplyLimit.apply(limitIds[index]);
            final long permitId = handler != null
                ? handler.acquire(traceId, bindingId, guardId, authorization, admitUnits[index])
                : REFUSED;

            waiting = permitId == NEEDS_ACQUIRE;
            if (!waiting)
            {
                permits[index] = permitId;

                if (permitId == REFUSED)
                {
                    onRefused(handler, authorization, refused);
                    refused = true;
                }
            }
        }

        long result = NEEDS_ACQUIRE;
        if (waiting || refused)
        {
            // nothing is left taken, either way
            cancel(permits);
        }

        if (!waiting)
        {
            result = refused ? REFUSED : admitted(permits);
        }

        return result;
    }

    @Override
    public void admit(
        long traceId,
        long authorization,
        LongConsumer completion)
    {
        admit(traceId, authorization, new long[limitIds.length], 0, false, completion);
    }

    @Override
    public void release(
        long permitId,
        long bytes)
    {
        if (permitsById == null)
        {
            final LimitHandler handler = supplyLimit.apply(limitIds[0]);
            if (handler != null)
            {
                consume(handler, 0, permitId, bytes);
                handler.release(permitId);
            }
        }
        else
        {
            final long[] permits = permitsById.remove(permitId);
            for (int index = 0; permits != null && index < permits.length; index++)
            {
                final LimitHandler handler = supplyLimit.apply(limitIds[index]);
                if (handler != null)
                {
                    consume(handler, index, permits[index], bytes);
                    handler.release(permits[index]);
                }
            }
        }
    }

    @Override
    public void cancel(
        long permitId)
    {
        if (permitsById == null)
        {
            final LimitHandler handler = supplyLimit.apply(limitIds[0]);
            if (handler != null)
            {
                handler.cancel(permitId);
            }
        }
        else
        {
            cancel(permitsById.remove(permitId));
        }
    }

    @Override
    public long retryAt()
    {
        return retryAt;
    }

    @Override
    public LimitKind refusedBy()
    {
        return refusedBy;
    }

    private void admit(
        long traceId,
        long authorization,
        long[] permits,
        int index,
        boolean refused,
        LongConsumer completion)
    {
        final LimitHandler handler = supplyLimit.apply(limitIds[index]);

        // limits attach before the bindings that use them; the handler completes strictly later
        handler.acquire(traceId, bindingId, guardId, authorization, admitUnits[index], permitId ->
        {
            permits[index] = permitId;

            boolean refusedNow = refused;
            if (permitId == REFUSED)
            {
                onRefused(handler, authorization, refused);
                refusedNow = true;
            }

            if (index + 1 < limitIds.length)
            {
                admit(traceId, authorization, permits, index + 1, refusedNow, completion);
            }
            else if (refusedNow)
            {
                cancel(permits);
                completion.accept(REFUSED);
            }
            else
            {
                completion.accept(admitted(permits));
            }
        });
    }

    private long admitted(
        long[] permits)
    {
        long permitId = permits[0];

        if (permitsById != null)
        {
            permitId = ++sequence;
            permitsById.put(permitId, permits);
        }

        return permitId;
    }

    private void cancel(
        long[] permits)
    {
        for (int index = 0; permits != null && index < permits.length; index++)
        {
            final LimitHandler handler = supplyLimit.apply(limitIds[index]);
            if (handler != null && permits[index] != REFUSED)
            {
                handler.cancel(permits[index]);
            }
        }
    }

    private void consume(
        LimitHandler handler,
        int index,
        long permitId,
        long bytes)
    {
        long units = 0L;
        for (LimitCostConfig cost : byteCosts[index])
        {
            units += cost.units(bytes);
        }

        if (units != 0L)
        {
            handler.consume(permitId, units);
        }
    }

    // only counts are known when an operation is admitted
    private static long admitUnits(
        LimitedConfig limited)
    {
        return limited.costs.isEmpty()
            ? 1L
            : limited.costs.stream()
                .filter(c -> LimitCostConfig.MEASURE_COUNT.equals(c.measure))
                .mapToLong(c -> c.units(1L))
                .sum();
    }

    private void onRefused(
        LimitHandler handler,
        long authorization,
        boolean alreadyRefused)
    {
        if (!alreadyRefused)
        {
            retryAt = 0L;
            refusedBy = LimitKind.RATE;
        }

        if (handler != null)
        {
            final long refusedUntil = handler.retryAt(guardId, authorization);
            if (refusedUntil >= retryAt)
            {
                retryAt = refusedUntil;
                refusedBy = handler.kind();
            }
        }
    }
}
