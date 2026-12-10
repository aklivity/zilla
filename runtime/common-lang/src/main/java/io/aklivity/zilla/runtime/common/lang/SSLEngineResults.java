/*
 * Copyright 2021-2026 Aklivity Inc
 *
 * Licensed under the Aklivity Community License (the "License"); you may not use
 * this file except in compliance with the License.  You may obtain a copy of the
 * License at
 *
 *   https://www.aklivity.io/aklivity-community-license/
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OF ANY KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations under the License.
 */
package io.aklivity.zilla.runtime.common.lang;

import javax.net.ssl.SSLEngineResult;
import javax.net.ssl.SSLEngineResult.HandshakeStatus;
import javax.net.ssl.SSLEngineResult.Status;

/**
 * Supplies immutable {@link SSLEngineResult} instances from a shared cache, so repeated results with the same
 * status, handshake status and counts do not allocate.
 * <p>
 * The cache is direct mapped and lock free. Instances are immutable, so racing publication of a slot is safe:
 * a reader either sees an equal instance or replaces the slot.
 */
public final class SSLEngineResults
{
    private static final int SLOT_BITS = Integer.getInteger("zilla.common.lang.ssl.engine.results.bits", 16);
    private static final SSLEngineResult[] CACHE = new SSLEngineResult[1 << SLOT_BITS];
    private static final long COUNT_LIMIT = 1L << 29;

    /**
     * Returns an {@link SSLEngineResult} with the given values, reusing a cached instance where possible.
     *
     * @param status           the status
     * @param handshakeStatus  the handshake status
     * @param consumed         the number of bytes consumed
     * @param produced         the number of bytes produced
     * @return an equivalent result
     * @throws IllegalArgumentException  if a count is negative, as for {@link SSLEngineResult}
     */
    public static SSLEngineResult of(
        Status status,
        HandshakeStatus handshakeStatus,
        int consumed,
        int produced)
    {
        SSLEngineResult result;

        if (consumed >= 0 && produced >= 0 && consumed < COUNT_LIMIT && produced < COUNT_LIMIT)
        {
            final long key = key(status, handshakeStatus, consumed, produced);
            final int slot = (int) ((key * 0x9E3779B97F4A7C15L) >>> (64 - SLOT_BITS));

            result = CACHE[slot];
            if (result == null ||
                key(result.getStatus(), result.getHandshakeStatus(), result.bytesConsumed(), result.bytesProduced()) != key)
            {
                result = new SSLEngineResult(status, handshakeStatus, consumed, produced);
                CACHE[slot] = result;
            }
        }
        else
        {
            result = new SSLEngineResult(status, handshakeStatus, consumed, produced);
        }

        return result;
    }

    private static long key(
        Status status,
        HandshakeStatus handshakeStatus,
        int consumed,
        int produced)
    {
        return (long) status.ordinal() << 61 | (long) handshakeStatus.ordinal() << 58 | (long) consumed << 29 | produced;
    }

    private SSLEngineResults()
    {
    }
}
