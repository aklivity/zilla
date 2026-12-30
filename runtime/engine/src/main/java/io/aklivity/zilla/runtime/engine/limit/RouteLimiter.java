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

    /** the answer needs waiting, use the asynchronous {@code admit} */
    long NEEDS_ACQUIRE = LimitHandler.NEEDS_ACQUIRE;

    /**
     * Admits one operation without waiting.
     *
     * @param traceId        the trace identifier
     * @param authorization  the authorization of the caller
     * @return a permit identifier, {@link #REFUSED} or {@link #NEEDS_ACQUIRE}
     */
    long admit(
        long traceId,
        long authorization);

    /**
     * Admits one operation, completing later on the calling thread.
     *
     * @param traceId        the trace identifier
     * @param authorization  the authorization of the caller
     * @param completion     receives a permit identifier or {@link #REFUSED}, strictly after this call returns
     */
    void admit(
        long traceId,
        long authorization,
        LongConsumer completion);

    /**
     * Ends a permit for an operation that took place, having transferred no payload.
     *
     * @param permitId  the permit identifier
     */
    default void release(
        long permitId)
    {
        release(permitId, 0L);
    }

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
     * or zero if unknown. Read it in the same call or completion that reported the refusal.
     *
     * @return the retry time
     */
    long retryAt();

    /**
     * Returns the kind of the limit behind {@link #retryAt()}.
     *
     * @return the limit kind
     */
    LimitKind refusedBy();
}
