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
 * The units one request holds against the limits of its route.
 */
public final class RoutePermit
{
    private final RouteLimiter limiter;
    private final long authorization;

    private long permitId;
    private long bytes;
    private boolean started;
    private boolean ended;

    RoutePermit(
        RouteLimiter limiter,
        long permitId,
        long authorization)
    {
        this.limiter = limiter;
        this.permitId = permitId;
        this.authorization = authorization;
    }

    public void transferred(
        int length)
    {
        bytes += Math.max(length, 0);
    }

    /**
     * Starts the next event of an open stream. The first is covered by the admission, and each later one
     * is admitted against the quota limits of the route.
     *
     * @param traceId  the trace identifier
     * @return {@code true} if the event can be sent, or {@code false} if a quota is used up
     */
    public boolean event(
        long traceId)
    {
        boolean admitted = !started;
        started = true;

        if (!admitted && !ended)
        {
            final long next = limiter.next(permitId, traceId, authorization, bytes);
            admitted = next != RouteLimiter.REFUSED;
            if (admitted)
            {
                permitId = next;
            }
        }

        return admitted;
    }

    public void release()
    {
        if (!ended)
        {
            limiter.release(permitId, bytes);
            ended = true;
        }
    }

    public void cancel()
    {
        if (!ended)
        {
            limiter.cancel(permitId);
            ended = true;
        }
    }
}
