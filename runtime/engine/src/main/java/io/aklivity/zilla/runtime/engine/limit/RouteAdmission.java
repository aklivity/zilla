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

/**
 * The limit decisions of one request.
 * <p>
 * A binding offers each route that would otherwise match to {@link #admit}, last, taking the first that
 * admits. The admitted permit is then taken with {@link #permit}, or returned by {@link #close}.
 * </p>
 */
public final class RouteAdmission
{
    private RouteLimiter admitted;
    private long permitId = RouteLimiter.REFUSED;
    private long admittedAuthorization;
    private long retryAt;
    private LimitKind refusedBy;

    /**
     * Admits one operation through the limits of a route. Admitting takes units.
     *
     * @param limiter        the limiter of the route
     * @param traceId        the trace identifier
     * @param authorization  the authorization of the caller
     * @return {@code true} if the route can be followed
     */
    public boolean admit(
        RouteLimiter limiter,
        long traceId,
        long authorization)
    {
        final long permit = limiter.admit(traceId, authorization);
        final boolean admittedNow = permit != RouteLimiter.REFUSED;

        if (admittedNow)
        {
            admitted = limiter;
            permitId = permit;
            admittedAuthorization = authorization;
        }
        else
        {
            final long until = limiter.retryAt();

            // the earliest time at which any of the refusing routes admits again
            if (refusedBy == null || until < retryAt)
            {
                retryAt = until;
                refusedBy = limiter.refusedBy();
            }
        }

        return admittedNow;
    }

    /**
     * Returns whether limits refused, and no route admitted.
     *
     * @return {@code true} if refused
     */
    public boolean refused()
    {
        return refusedBy != null && admitted == null;
    }

    /**
     * Returns when a refused caller may try again, in milliseconds since the epoch, or zero if unknown.
     *
     * @return the retry time
     */
    public long retryAt()
    {
        return retryAt;
    }

    /**
     * Returns the kind of the limit behind {@link #retryAt()}.
     *
     * @return the limit kind
     */
    public LimitKind refusedBy()
    {
        return refusedBy;
    }

    /**
     * Takes over the admitted permit.
     *
     * @return the permit, or {@code null} if none was admitted
     */
    public RoutePermit permit()
    {
        final RoutePermit permit = admitted != null ? new RoutePermit(admitted, permitId, admittedAuthorization) : null;
        admitted = null;
        return permit;
    }

    /**
     * Returns the units of an admitted permit that was never taken over.
     */
    public void close()
    {
        if (admitted != null)
        {
            admitted.cancel(permitId);
            admitted = null;
        }
    }
}
