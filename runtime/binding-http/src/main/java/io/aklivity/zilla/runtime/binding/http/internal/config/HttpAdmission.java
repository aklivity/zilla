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
package io.aklivity.zilla.runtime.binding.http.internal.config;

import java.util.function.LongConsumer;

import org.agrona.collections.Long2LongHashMap;

import io.aklivity.zilla.runtime.engine.limit.LimitKind;
import io.aklivity.zilla.runtime.engine.limit.RouteLimiter;

/**
 * The limit decisions of one request, kept while it waits for an answer.
 */
public final class HttpAdmission
{
    private static final long UNDECIDED = -1L;

    private final Long2LongHashMap permitsByRouteId = new Long2LongHashMap(UNDECIDED);

    private HttpRouteConfig pending;
    private HttpRouteConfig admitted;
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
        final HttpRouteConfig route = pending;
        final RouteLimiter limiter = route.limiter();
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
                decide(route, permit);
                resume.run();
            }
        };

        limiter.admit(traceId, authorization, completion);
    }

    public HttpPermit permit()
    {
        final HttpPermit permit = admitted != null ? new HttpPermit(admitted.limiter(), permitId) : null;
        admitted = null;
        return permit;
    }

    public void close()
    {
        closed = true;

        if (admitted != null)
        {
            admitted.limiter().cancel(permitId);
            admitted = null;
        }
    }

    boolean admit(
        HttpRouteConfig route,
        long traceId,
        long authorization)
    {
        long permit = permitsByRouteId.get(route.id);

        if (permit == UNDECIDED)
        {
            permit = route.limiter().admit(traceId, authorization);

            if (permit == RouteLimiter.NEEDS_ACQUIRE)
            {
                pending = route;
            }
            else
            {
                decide(route, permit);
            }
        }

        final boolean admittedNow = pending == null && permit != RouteLimiter.REFUSED;

        if (admittedNow)
        {
            admitted = route;
            permitId = permit;
        }

        return admittedNow;
    }

    private void decide(
        HttpRouteConfig route,
        long permit)
    {
        permitsByRouteId.put(route.id, permit);

        if (permit == RouteLimiter.REFUSED)
        {
            final long until = route.limiter().retryAt();

            // the earliest time at which any of the refusing routes admits again
            if (refusedBy == null || until < retryAt)
            {
                retryAt = until;
                refusedBy = route.limiter().refusedBy();
            }
        }
    }
}
