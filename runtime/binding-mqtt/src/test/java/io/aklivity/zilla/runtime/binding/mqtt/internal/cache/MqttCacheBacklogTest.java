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
package io.aklivity.zilla.runtime.binding.mqtt.internal.cache;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class MqttCacheBacklogTest
{
    private static final long REFUSED = -1L;

    private final AtomicLong clock = new AtomicLong();

    private Path directory;
    private MqttCacheBacklog backlog;

    @Before
    public void init() throws IOException
    {
        directory = Files.createTempDirectory("mqtt-cache-backlog");
        backlog = new MqttCacheBacklog(directory.resolve("test.backlog"), 64, clock::get);
    }

    @After
    public void close()
    {
        backlog.close();
        directory.toFile().delete();
    }

    @Test
    public void shouldReserveContiguousRegionsWhileSpaceRemains()
    {
        final long first = backlog.tryReserve(32);
        final long second = backlog.tryReserve(32);

        assertThat(first, equalTo(0L));
        assertThat(second, equalTo(32L));
        assertThat(backlog.offsetOf(second), equalTo(32));
        assertThat(backlog.available(), equalTo(0));
    }

    @Test
    public void shouldRefuseReservationWhileEveryRegionIsReferenced()
    {
        backlog.tryReserve(32);
        backlog.tryReserve(32);

        assertThat(backlog.tryReserve(1), equalTo(REFUSED));
    }

    @Test
    public void shouldReuseSpaceOnceOldestRegionIsReleased()
    {
        final long first = backlog.tryReserve(32);
        backlog.tryReserve(32);

        backlog.release(first);

        final long reused = backlog.tryReserve(32);
        assertThat(reused, equalTo(64L));
        assertThat(backlog.offsetOf(reused), equalTo(0));
    }

    @Test
    public void shouldNotReuseSpaceReleasedOutOfOrderUntilOlderRegionsAreReleased()
    {
        final long first = backlog.tryReserve(16);
        final long second = backlog.tryReserve(16);
        backlog.tryReserve(16);
        backlog.tryReserve(16);

        backlog.release(second);
        assertThat(backlog.tryReserve(16), equalTo(REFUSED));

        backlog.release(first);
        assertThat(backlog.tryReserve(16) >= 0L, equalTo(true));
    }

    @Test
    public void shouldSkipToStartWhenRegionDoesNotFitBeforeEnd()
    {
        final long first = backlog.tryReserve(48);
        assertThat(backlog.tryReserve(32), equalTo(REFUSED));

        backlog.release(first);

        final long wrapped = backlog.tryReserve(32);
        assertThat(wrapped, greaterThanOrEqualTo(64L));
        assertThat(backlog.offsetOf(wrapped), equalTo(0));
    }

    @Test
    public void shouldHoldRegionUntilEveryReferenceIsReleased()
    {
        final long only = backlog.tryReserve(64);
        backlog.retain(only);

        backlog.release(only);
        assertThat(backlog.tryReserve(1), equalTo(REFUSED));

        backlog.release(only);
        assertThat(backlog.tryReserve(1) >= 0L, equalTo(true));
    }

    @Test
    public void shouldNotifyOnlyWhenSpaceIsReclaimed()
    {
        final AtomicInteger notified = new AtomicInteger();
        backlog.onReleased(notified::incrementAndGet);

        final long first = backlog.tryReserve(16);
        final long second = backlog.tryReserve(16);

        backlog.release(second);
        assertThat(notified.get(), equalTo(0));

        backlog.release(first);
        assertThat(notified.get(), equalTo(1));
    }

    @Test
    public void shouldReportUsedBytesFromOldestUnreleasedEntry()
    {
        final long first = backlog.tryReserve(24);
        final long second = backlog.tryReserve(24);

        assertThat(backlog.usedBytes(), equalTo(48L));

        backlog.release(second);

        assertThat(backlog.usedBytes(), equalTo(48L));

        backlog.release(first);

        assertThat(backlog.usedBytes(), equalTo(0L));
    }

    @Test
    public void shouldCountSkippedBytesAtWrapAsUsed()
    {
        final long first = backlog.tryReserve(24);
        backlog.tryReserve(24);
        backlog.release(first);
        backlog.tryReserve(24);

        assertThat(backlog.usedBytes(), equalTo(64L));
    }

    @Test
    public void shouldReportAgeOfOldestUnreleasedEntry()
    {
        clock.set(1_000L);
        final long first = backlog.tryReserve(16);
        clock.set(3_000L);
        backlog.tryReserve(16);
        clock.set(7_000L);

        assertThat(backlog.oldestAgeNanos(), equalTo(6_000L));

        backlog.release(first);

        assertThat(backlog.oldestAgeNanos(), equalTo(4_000L));
    }

    @Test
    public void shouldReportNoAgeWhenEmpty()
    {
        clock.set(5_000L);

        assertThat(backlog.oldestAgeNanos(), equalTo(0L));
    }
}
