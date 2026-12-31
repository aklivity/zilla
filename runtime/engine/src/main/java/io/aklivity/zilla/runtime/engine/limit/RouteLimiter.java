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
 * Applies all the limits of one route on a single I/O thread. Every limit must admit.
 * <p>
 * A permit is ended with exactly one of {@link #release} or {@link #cancel}.
 * </p>
 */
public interface RouteLimiter
{
    /** at least one limit refused */
    long REFUSED = LimitHandler.REFUSED;

    /**
     * Admits one operation, deciding at once.
     *
     * @param traceId        the trace identifier
     * @param authorization  the authorization of the caller
     * @return a permit identifier or {@link #REFUSED}
     */
    long admit(
        long traceId,
        long authorization);

    /**
     * Admits a further operation on a permit, such as the next event of an open stream, against quota limits.
     * Other limits are left as they are. The operation just ended is charged to the quota limits.
     *
     * @param permitId       the permit identifier
     * @param traceId        the trace identifier
     * @param authorization  the authorization of the caller
     * @param bytes          the payload bytes transferred on the permit so far
     * @return the permit identifier to use from now on, or {@link #REFUSED}, leaving the permit to be ended
     */
    long next(
        long permitId,
        long traceId,
        long authorization,
        long bytes);

    /**
     * Ends a permit for an operation that took place, taking the units that depend on its size.
     *
     * @param permitId  the permit identifier
     * @param bytes     the payload bytes the operation transferred
     */
    void release(
        long permitId,
        long bytes);

    /**
     * Ends a permit for an operation that did not take place.
     *
     * @param permitId  the permit identifier
     */
    void cancel(
        long permitId);

    /**
     * Returns when the most recently refused caller may try again, in milliseconds since the epoch,
     * or zero if unknown. Read it immediately after the refusal.
     *
     * @return the retry time
     */
    long retryAt();

    /**
     * Returns when the next operation of a caller is admitted, without taking units. A binding uses it to
     * pace a caller whose admitted operations spent more than the limits hold.
     *
     * @param authorization  the authorization of the caller
     * @return the time in milliseconds since the epoch, or zero if admitted now or unknown
     */
    long retryAt(
        long authorization);

    /**
     * Returns the kind of the limit behind {@link #retryAt()}.
     *
     * @return the limit kind
     */
    LimitKind refusedBy();
}
