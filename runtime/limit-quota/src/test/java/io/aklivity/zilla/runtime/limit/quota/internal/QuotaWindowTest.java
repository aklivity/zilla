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
package io.aklivity.zilla.runtime.limit.quota.internal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.time.Instant;

import org.junit.Test;

import io.aklivity.zilla.config.limit.quota.QuotaPeriod;

public class QuotaWindowTest
{
    @Test
    public void shouldFollowCalendar()
    {
        assertWindow(QuotaPeriod.HOUR, null, "2026-03-18T10:30:00Z", "2026-03-18T10:00:00Z", "2026-03-18T11:00:00Z");
        assertWindow(QuotaPeriod.DAY, null, "2026-03-18T10:30:00Z", "2026-03-18T00:00:00Z", "2026-03-19T00:00:00Z");
        assertWindow(QuotaPeriod.WEEK, null, "2026-03-18T10:30:00Z", "2026-03-16T00:00:00Z", "2026-03-23T00:00:00Z");
        assertWindow(QuotaPeriod.MONTH, null, "2026-03-18T10:30:00Z", "2026-03-01T00:00:00Z", "2026-04-01T00:00:00Z");
        assertWindow(QuotaPeriod.YEAR, null, "2026-03-18T10:30:00Z", "2026-01-01T00:00:00Z", "2027-01-01T00:00:00Z");
    }

    @Test
    public void shouldRepeatFromAnchorWithoutDrifting()
    {
        assertWindow(QuotaPeriod.MONTH, "2026-01-31", "2026-03-01T00:00:00Z",
            "2026-02-28T00:00:00Z", "2026-03-31T00:00:00Z");
        assertWindow(QuotaPeriod.MONTH, "2026-01-31", "2026-03-31T00:00:00Z",
            "2026-03-31T00:00:00Z", "2026-04-30T00:00:00Z");
        assertWindow(QuotaPeriod.DAY, "2026-05-01T06:00:00", "2026-04-01T00:00:00Z",
            "2026-03-31T06:00:00Z", "2026-04-01T06:00:00Z");
        assertWindow(QuotaPeriod.DAY, "2026-01-01T06:00:00+02:00", "2026-04-01T00:00:00Z",
            "2026-03-31T04:00:00Z", "2026-04-01T04:00:00Z");
    }

    @Test
    public void shouldRejectUnreadableAnchor()
    {
        assertNull(QuotaWindow.of(QuotaPeriod.MONTH, "soon", 0L));
    }

    private static void assertWindow(
        QuotaPeriod period,
        String anchor,
        String now,
        String start,
        String end)
    {
        final QuotaWindow window = QuotaWindow.of(period, anchor, Instant.parse(now).toEpochMilli());

        assertEquals(start, Instant.ofEpochMilli(window.start()).toString());
        assertEquals(end, Instant.ofEpochMilli(window.end()).toString());
    }
}
