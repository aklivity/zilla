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
package io.aklivity.zilla.runtime.engine.limit;

import java.util.function.LongConsumer;

import org.agrona.collections.Long2LongHashMap;

/**
 * The limit decisions of one request, kept while it waits for an answer.
 * <p>
 * A binding offers each route that would otherwise match to {@link #admit}, taking the first that
 * admits. While {@link #pending} it stops looking and calls {@link #acquire}, then matches again.
 * </p>
 */
public final class RouteAdmission
{
    private static final long UNDECIDED = -1L;

    private final Long2LongHashMap permitsByRouteId = new Long2LongHashMap(UNDECIDED);

    private RouteLimiter pending;
    private long pendingRouteId;
    private RouteLimiter admitted;
    private long permitId = RouteLimiter.REFUSED;
    private long retryAt;
    private LimitKind refusedBy;
    private boolean closed;

    public boolean pending()
    {
        return pending != null;
    }

    public boolean refused()
    {
        return refusedBy != null && admitted == null && pending == null;
    }

    public long retryAt()
    {
        return retryAt;
    }

    public LimitKind refusedBy()
    {
        return refusedBy;
    }

    public void acquire(
        long traceId,
        long authorization,
        Runnable resume)
    {
        final RouteLimiter limiter = pending;
        final long routeId = pendingRouteId;
        final LongConsumer completion = permit ->
        {
            if (closed)
            {
                if (permit != RouteLimiter.REFUSED)
                {
                    limiter.cancel(permit);
                }
            }
            else
            {
                pending = null;
                decide(routeId, limiter, permit);
                resume.run();
            }
        };

        limiter.admit(traceId, authorization, completion);
    }

    public RoutePermit permit()
    {
        final RoutePermit permit = admitted != null ? new RoutePermit(admitted, permitId) : null;
        admitted = null;
        return permit;
    }

    public void close()
    {
        closed = true;

        if (admitted != null)
        {
            admitted.cancel(permitId);
            admitted = null;
        }
    }

    public boolean admit(
        long routeId,
        RouteLimiter limiter,
        long traceId,
        long authorization)
    {
        long permit = permitsByRouteId.get(routeId);

        if (permit == UNDECIDED)
        {
            permit = limiter.admit(traceId, authorization);

            if (permit == RouteLimiter.NEEDS_ACQUIRE)
            {
                pending = limiter;
                pendingRouteId = routeId;
            }
            else
            {
                decide(routeId, limiter, permit);
            }
        }

        final boolean admittedNow = pending == null && permit != RouteLimiter.REFUSED;

        if (admittedNow)
        {
            admitted = limiter;
            permitId = permit;
        }

        return admittedNow;
    }

    private void decide(
        long routeId,
        RouteLimiter limiter,
        long permit)
    {
        permitsByRouteId.put(routeId, permit);

        if (permit == RouteLimiter.REFUSED)
        {
            final long until = limiter.retryAt();

            // the earliest time at which any of the refusing routes admits again
            if (refusedBy == null || until < retryAt)
            {
                retryAt = until;
                refusedBy = limiter.refusedBy();
            }
        }
    }
}
