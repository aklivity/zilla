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
 * Applies one configured limit on a single I/O thread.
 * <p>
 * A permit records units taken by {@code acquire}. The caller ends it with exactly one of
 * {@link #release} or {@link #cancel}.
 * </p>
 */
public interface LimitHandler
{
    /** the limit refused */
    long REFUSED = 0L;

    /**
     * Takes units, deciding at once from what the handler holds locally. A handler that shares a counter
     * settles with its store afterwards, so it never makes the caller wait.
     *
     * @param traceId        the trace identifier
     * @param bindingId      the binding applying the limit
     * @param guardId        the guard of the applying route, or zero
     * @param authorization  the authorization of the caller
     * @param cost           the units to take
     * @return a permit identifier or {@link #REFUSED}
     */
    long acquire(
        long traceId,
        long bindingId,
        long guardId,
        long authorization,
        long cost);

    /**
     * Takes further units against a permit, for a cost known only once the operation has run.
     * Call before the permit is released. These units are taken even if none remain.
     *
     * @param permitId  the permit identifier
     * @param units     the units to take
     */
    void consume(
        long permitId,
        long units);

    /**
     * Ends a permit for an operation that took place.
     *
     * @param permitId  the permit identifier
     */
    void release(
        long permitId);

    /**
     * Ends a permit for an operation that did not take place, returning its units.
     *
     * @param permitId  the permit identifier
     */
    void cancel(
        long permitId);

    /**
     * Returns when a caller is next admitted, in milliseconds since the epoch, whether it was refused or
     * its admitted operations have spent more than the limit holds.
     *
     * @param guardId        the guard of the applying route, or zero
     * @param authorization  the authorization of the caller
     * @return the retry time, or zero if admitted now or unknown
     */
    long retryAt(
        long guardId,
        long authorization);

    /**
     * Returns the value naming the counter that a caller's operations are counted against,
     * for reporting.
     *
     * @param guardId        the guard of the route, or zero if none
     * @param authorization  the authorization of the caller
     * @return the counter value, or {@code null} if the limit keeps a single unnamed counter
     */
    String counter(
        long guardId,
        long authorization);

    /**
     * Returns the question this limit answers.
     *
     * @return the limit kind
     */
    LimitKind kind();
}
