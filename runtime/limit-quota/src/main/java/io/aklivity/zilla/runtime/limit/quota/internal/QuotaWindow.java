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

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;

import io.aklivity.zilla.config.limit.quota.QuotaPeriod;

// one period, from start inclusive to end exclusive, in milliseconds since the epoch
record QuotaWindow(
    long start,
    long end)
{
    boolean contains(
        long now)
    {
        return start <= now && now < end;
    }

    // the calendar period in UTC, or the period repeating from an anchor; null if the anchor cannot be read
    static QuotaWindow of(
        QuotaPeriod period,
        String anchor,
        long now)
    {
        final ZonedDateTime time = Instant.ofEpochMilli(now).atZone(ZoneOffset.UTC);
        final ChronoUnit unit = unit(period);
        final ZonedDateTime origin = anchor != null ? parse(anchor) : calendar(period, time);

        QuotaWindow window = null;
        if (origin != null)
        {
            // each period is counted from the origin, so a month end anchor does not drift
            long periods = unit.between(origin, time);
            while (origin.plus(periods, unit).isAfter(time))
            {
                periods--;
            }
            while (!origin.plus(periods + 1L, unit).isAfter(time))
            {
                periods++;
            }

            window = new QuotaWindow(
                origin.plus(periods, unit).toInstant().toEpochMilli(),
                origin.plus(periods + 1L, unit).toInstant().toEpochMilli());
        }

        return window;
    }

    private static ChronoUnit unit(
        QuotaPeriod period)
    {
        return switch (period)
        {
        case HOUR -> ChronoUnit.HOURS;
        case DAY -> ChronoUnit.DAYS;
        case WEEK -> ChronoUnit.WEEKS;
        case MONTH -> ChronoUnit.MONTHS;
        case YEAR -> ChronoUnit.YEARS;
        };
    }

    private static ZonedDateTime calendar(
        QuotaPeriod period,
        ZonedDateTime time)
    {
        final ZonedDateTime day = time.truncatedTo(ChronoUnit.DAYS);

        return switch (period)
        {
        case HOUR -> time.truncatedTo(ChronoUnit.HOURS);
        case DAY -> day;
        case WEEK -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        case MONTH -> day.withDayOfMonth(1);
        case YEAR -> day.withDayOfYear(1);
        };
    }

    // an ISO 8601 date or date-time, in UTC unless it carries an offset
    private static ZonedDateTime parse(
        String anchor)
    {
        ZonedDateTime time = null;

        try
        {
            if (anchor.indexOf('T') == -1)
            {
                time = LocalDate.parse(anchor).atStartOfDay(ZoneOffset.UTC);
            }
            else if (anchor.endsWith("Z") || anchor.indexOf('+') != -1 || anchor.lastIndexOf('-') > anchor.indexOf('T'))
            {
                time = OffsetDateTime.parse(anchor).atZoneSameInstant(ZoneOffset.UTC);
            }
            else
            {
                time = LocalDateTime.parse(anchor).atZone(ZoneOffset.UTC);
            }
        }
        catch (DateTimeParseException ex)
        {
            time = null;
        }

        return time;
    }
}
