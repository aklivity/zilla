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
    private final LimitTelemetry[] telemetry;
    private final Long2ObjectHashMap<Permit> permitsById;

    private long sequence;
    private long retryAt;
    private LimitKind refusedBy;

    EngineRouteLimiter(
        LongFunction<LimitHandler> supplyLimit,
        long bindingId,
        RouteConfig route,
        LimitTelemetry[] telemetry)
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
        this.telemetry = telemetry;
        this.permitsById = new Long2ObjectHashMap<>();
    }

    @Override
    public long admit(
        long traceId,
        long authorization)
    {
        final long[] permits = new long[limitIds.length];
        boolean refused = false;

        // every limit is asked, so that the retry time reported covers all that refuse
        for (int index = 0; index < limitIds.length; index++)
        {
            final LimitHandler handler = supplyLimit.apply(limitIds[index]);
            permits[index] = handler != null
                ? handler.acquire(traceId, bindingId, guardId, authorization, admitUnits[index])
                : REFUSED;

            if (permits[index] == REFUSED)
            {
                onRefused(index, handler, authorization, refused);
                refused = true;
            }
        }

        if (refused)
        {
            // nothing is left taken
            cancel(permits);
        }

        return refused ? REFUSED : admitted(permits, authorization);
    }

    @Override
    public void release(
        long permitId,
        long bytes)
    {
        final LimitHandler first = supplyLimit.apply(limitIds[0]);
        if (unrecorded(first))
        {
            if (first != null)
            {
                consume(first, 0, permitId, bytes);
                first.release(permitId);
            }
        }
        else
        {
            final Permit permit = permitsById.remove(permitId);
            for (int index = 0; permit != null && index < limitIds.length; index++)
            {
                final LimitHandler handler = supplyLimit.apply(limitIds[index]);
                if (handler != null)
                {
                    if (handler.kind() == LimitKind.QUOTA)
                    {
                        // the operations before this one have been charged and reported already
                        final long delta = bytes - permit.charged;
                        if (!permit.settled || delta > 0L)
                        {
                            permit.consumed[index] += consume(handler, index, permit.permits[index], delta);
                        }

                        finish(handler, index, permit, bytes - permit.reported);
                    }
                    else
                    {
                        permit.consumed[index] = consume(handler, index, permit.permits[index], bytes);
                        finish(handler, index, permit, bytes);
                    }
                }
            }
        }
    }

    @Override
    public long next(
        long permitId,
        long traceId,
        long authorization,
        long bytes)
    {
        final Permit permit = unrecorded(supplyLimit.apply(limitIds[0])) ? null : permitsById.get(permitId);
        final long[] permits = new long[limitIds.length];
        boolean refused = false;

        // the operation just ended is charged first, so that it counts against the next
        for (int index = 0; permit != null && index < limitIds.length; index++)
        {
            final LimitHandler handler = supplyLimit.apply(limitIds[index]);
            if (handler != null && handler.kind() == LimitKind.QUOTA)
            {
                permit.consumed[index] += consume(handler, index, permit.permits[index], bytes - permit.charged);
            }
        }

        if (permit != null)
        {
            permit.charged = bytes;
            permit.settled = true;
        }

        for (int index = 0; permit != null && index < limitIds.length; index++)
        {
            final LimitHandler handler = supplyLimit.apply(limitIds[index]);
            if (handler != null && handler.kind() == LimitKind.QUOTA)
            {
                permits[index] = handler.acquire(traceId, bindingId, guardId, authorization, admitUnits[index]);

                if (permits[index] == REFUSED)
                {
                    onRefused(index, handler, authorization, refused);
                    refused = true;
                }
            }
        }

        if (refused)
        {
            cancel(permits);
        }
        else if (permit != null)
        {
            for (int index = 0; index < limitIds.length; index++)
            {
                final LimitHandler handler = supplyLimit.apply(limitIds[index]);
                if (handler != null && permits[index] != REFUSED)
                {
                    finish(handler, index, permit, bytes - permit.reported);
                    permit.permits[index] = permits[index];
                    permit.consumed[index] = 0L;
                }
            }

            permit.reported = bytes;
            permit.settled = false;
        }

        return refused ? REFUSED : permitId;
    }

    @Override
    public void cancel(
        long permitId)
    {
        final LimitHandler first = supplyLimit.apply(limitIds[0]);
        if (unrecorded(first))
        {
            if (first != null)
            {
                first.cancel(permitId);
            }
        }
        else
        {
            final Permit permit = permitsById.remove(permitId);
            if (permit != null)
            {
                cancel(permit.permits);
            }
        }
    }

    @Override
    public long retryAt()
    {
        return retryAt;
    }

    @Override
    public long retryAt(
        long authorization)
    {
        long latest = 0L;

        for (long limitId : limitIds)
        {
            final LimitHandler handler = supplyLimit.apply(limitId);
            if (handler != null)
            {
                latest = Math.max(latest, handler.retryAt(guardId, authorization));
            }
        }

        return latest;
    }

    @Override
    public LimitKind refusedBy()
    {
        return refusedBy;
    }

    private long admitted(
        long[] permits,
        long authorization)
    {
        long permitId = permits[0];

        if (!unrecorded(supplyLimit.apply(limitIds[0])))
        {
            // named while the caller is known to be authorized
            final String[] dimensions = new String[limitIds.length];
            for (int index = 0; index < limitIds.length; index++)
            {
                dimensions[index] = dimensions(index, supplyLimit.apply(limitIds[index]), authorization);
            }

            permitId = ++sequence;
            permitsById.put(permitId, new Permit(permits, dimensions));
        }

        return permitId;
    }

    // a single limit with nothing to report, and nothing to charge as a stream goes on, needs no record
    private boolean unrecorded(
        LimitHandler handler)
    {
        return limitIds.length == 1 && telemetry[0] == null && (handler == null || handler.kind() != LimitKind.QUOTA);
    }

    private void finish(
        LimitHandler handler,
        int index,
        Permit permit,
        long bytes)
    {
        handler.release(permit.permits[index]);

        if (telemetry[index] != null)
        {
            telemetry[index].admitted(permit.dimensions[index], admitUnits[index] + permit.consumed[index], bytes);
        }
    }

    private String dimensions(
        int index,
        LimitHandler handler,
        long authorization)
    {
        return telemetry[index] != null && handler != null
            ? telemetry[index].dimensions(handler.counter(guardId, authorization), authorization)
            : null;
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

    private long consume(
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

        return units;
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
        int index,
        LimitHandler handler,
        long authorization,
        boolean alreadyRefused)
    {
        if (!alreadyRefused)
        {
            retryAt = 0L;
            refusedBy = LimitKind.RATE;
        }

        if (telemetry[index] != null && handler != null)
        {
            telemetry[index].refused(dimensions(index, handler, authorization));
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

    private static final class Permit
    {
        private final long[] permits;
        private final String[] dimensions;

        private final long[] consumed;

        // bytes charged to, and reported for, quota limits as the stream goes on
        private long charged;
        private long reported;
        // whether the current operation has had its bytes charged
        private boolean settled;

        private Permit(
            long[] permits,
            String[] dimensions)
        {
            this.permits = permits;
            this.dimensions = dimensions;
            this.consumed = new long[permits.length];
        }
    }
}
