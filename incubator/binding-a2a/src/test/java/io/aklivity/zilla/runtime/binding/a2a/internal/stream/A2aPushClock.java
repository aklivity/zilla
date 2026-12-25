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
package io.aklivity.zilla.runtime.binding.a2a.internal.stream;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicLong;

final class A2aPushClock extends Clock
{
    private static final long UNARMED = -1L;

    private final AtomicLong frozenMillis;

    A2aPushClock()
    {
        this.frozenMillis = new AtomicLong(UNARMED);
    }

    void freeze()
    {
        frozenMillis.set(System.currentTimeMillis());
    }

    void advanceBy(
        long deltaMillis)
    {
        frozenMillis.addAndGet(deltaMillis);
    }

    @Override
    public ZoneId getZone()
    {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(
        ZoneId zone)
    {
        return this;
    }

    @Override
    public long millis()
    {
        final long frozen = frozenMillis.get();

        return frozen != UNARMED ? frozen : System.currentTimeMillis();
    }

    @Override
    public Instant instant()
    {
        return Instant.ofEpochMilli(millis());
    }
}
