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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.SSLEngineResult;
import javax.net.ssl.SSLEngineResult.HandshakeStatus;
import javax.net.ssl.SSLEngineResult.Status;

import org.junit.jupiter.api.Test;

public class SSLEngineResultsTest
{
    @Test
    public void shouldReturnSameInstanceForSameValues()
    {
        final SSLEngineResult first = SSLEngineResults.of(Status.OK, HandshakeStatus.NOT_HANDSHAKING, 1024, 1046);
        final SSLEngineResult second = SSLEngineResults.of(Status.OK, HandshakeStatus.NOT_HANDSHAKING, 1024, 1046);

        assertSame(first, second);
    }

    @Test
    public void shouldReturnResultWithRequestedValues()
    {
        for (Status status : Status.values())
        {
            for (HandshakeStatus handshakeStatus : HandshakeStatus.values())
            {
                final SSLEngineResult result = SSLEngineResults.of(status, handshakeStatus, 7, 11);

                assertEquals(status, result.getStatus());
                assertEquals(handshakeStatus, result.getHandshakeStatus());
                assertEquals(7, result.bytesConsumed());
                assertEquals(11, result.bytesProduced());
            }
        }
    }

    @Test
    public void shouldReturnDistinctResultsForDistinctValues()
    {
        final SSLEngineResult consumed = SSLEngineResults.of(Status.OK, HandshakeStatus.NOT_HANDSHAKING, 10, 20);
        final SSLEngineResult produced = SSLEngineResults.of(Status.OK, HandshakeStatus.NOT_HANDSHAKING, 10, 21);
        final SSLEngineResult status = SSLEngineResults.of(Status.CLOSED, HandshakeStatus.NOT_HANDSHAKING, 10, 20);
        final SSLEngineResult handshake = SSLEngineResults.of(Status.OK, HandshakeStatus.NEED_WRAP, 10, 20);

        assertNotSame(consumed, produced);
        assertNotSame(consumed, status);
        assertNotSame(consumed, handshake);
        assertEquals(20, consumed.bytesProduced());
        assertEquals(21, produced.bytesProduced());
        assertEquals(Status.CLOSED, status.getStatus());
        assertEquals(HandshakeStatus.NEED_WRAP, handshake.getHandshakeStatus());
    }

    @Test
    public void shouldReturnCorrectResultsAfterSlotsAreReplaced()
    {
        final List<SSLEngineResult> results = new ArrayList<>();
        for (int consumed = 0; consumed < 600; consumed++)
        {
            for (int produced = 0; produced < 400; produced++)
            {
                results.add(SSLEngineResults.of(Status.OK, HandshakeStatus.NOT_HANDSHAKING, consumed, produced));
            }
        }

        int index = 0;
        for (int consumed = 0; consumed < 600; consumed++)
        {
            for (int produced = 0; produced < 400; produced++)
            {
                final SSLEngineResult result = results.get(index++);
                assertEquals(consumed, result.bytesConsumed());
                assertEquals(produced, result.bytesProduced());
            }
        }
    }

    @Test
    public void shouldNotShareResultsWhenCountsExceedLimit()
    {
        final int limit = 1 << 29;

        final SSLEngineResult first = SSLEngineResults.of(Status.OK, HandshakeStatus.NOT_HANDSHAKING, limit, 5);
        final SSLEngineResult second = SSLEngineResults.of(Status.OK, HandshakeStatus.NOT_HANDSHAKING, limit, 5);
        final SSLEngineResult produced = SSLEngineResults.of(Status.OK, HandshakeStatus.NOT_HANDSHAKING, 5, limit);

        assertNotSame(first, second);
        assertEquals(limit, first.bytesConsumed());
        assertEquals(5, first.bytesProduced());
        assertEquals(limit, produced.bytesProduced());
    }

    @Test
    public void shouldAcceptLargestCachedCounts()
    {
        final int largest = (1 << 29) - 1;

        final SSLEngineResult result = SSLEngineResults.of(Status.OK, HandshakeStatus.FINISHED, largest, largest);

        assertEquals(largest, result.bytesConsumed());
        assertEquals(largest, result.bytesProduced());
        assertEquals(HandshakeStatus.FINISHED, result.getHandshakeStatus());
    }

    @Test
    public void shouldRejectNegativeCounts()
    {
        assertThrows(IllegalArgumentException.class,
            () -> SSLEngineResults.of(Status.OK, HandshakeStatus.NOT_HANDSHAKING, -1, 0));
        assertThrows(IllegalArgumentException.class,
            () -> SSLEngineResults.of(Status.OK, HandshakeStatus.NOT_HANDSHAKING, 0, -1));
    }

    @Test
    public void shouldReturnCorrectResultsFromConcurrentThreads() throws Exception
    {
        final int threads = 4;
        final CountDownLatch start = new CountDownLatch(1);
        final CountDownLatch done = new CountDownLatch(threads);
        final AtomicReference<String> failure = new AtomicReference<>();

        for (int thread = 0; thread < threads; thread++)
        {
            final int seed = thread;
            new Thread(() ->
            {
                try
                {
                    start.await();
                    for (int i = 0; i < 200_000 && failure.get() == null; i++)
                    {
                        final int consumed = (i * 31 + seed) & 0x3fff;
                        final int produced = (i * 17 + seed * 7) & 0x3fff;
                        final SSLEngineResult result = SSLEngineResults.of(
                            Status.OK, HandshakeStatus.NOT_HANDSHAKING, consumed, produced);
                        if (result.bytesConsumed() != consumed || result.bytesProduced() != produced)
                        {
                            failure.compareAndSet(null, consumed + "/" + produced + " != " +
                                result.bytesConsumed() + "/" + result.bytesProduced());
                        }
                    }
                }
                catch (InterruptedException ex)
                {
                    failure.compareAndSet(null, "interrupted");
                }
                finally
                {
                    done.countDown();
                }
            }).start();
        }

        start.countDown();
        done.await();

        assertTrue(failure.get() == null, failure.get());
    }
}
