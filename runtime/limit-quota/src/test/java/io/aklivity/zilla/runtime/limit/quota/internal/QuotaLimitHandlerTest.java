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

import static io.aklivity.zilla.runtime.engine.limit.LimitHandler.REFUSED;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.IntConsumer;

import jakarta.json.Json;

import org.junit.Before;
import org.junit.Test;

import io.aklivity.zilla.config.engine.GenericLimitConfig;
import io.aklivity.zilla.config.engine.LimitConfig;
import io.aklivity.zilla.config.limit.quota.QuotaOptionsConfig;
import io.aklivity.zilla.config.limit.quota.QuotaPeriod;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.store.StoreHandler;
import io.aklivity.zilla.runtime.engine.store.StoreHandler.Availability;

public class QuotaLimitHandlerTest
{
    private static final long GUARD = 1L;
    private static final long ALICE = 2L;
    private static final long BOB = 3L;

    private final Map<String, Long> entries = new HashMap<>();
    private final Deque<Runnable> tasks = new ArrayDeque<>();
    private final Deque<IntConsumer> timers = new ArrayDeque<>();
    private final StoreHandler store = mock(StoreHandler.class);
    private final GuardHandler guard = mock(GuardHandler.class);
    private final Signaler signaler = mock(Signaler.class);
    private Availability availability = Availability.AVAILABLE;
    private long now = Instant.parse("2026-03-18T10:30:00Z").toEpochMilli();

    @Before
    @SuppressWarnings("unchecked")
    public void init()
    {
        doAnswer(i ->
        {
            final String key = i.getArgument(0);
            final long delta = i.getArgument(1);
            final BiConsumer<String, Long> completion = i.getArgument(3);
            tasks.add(() -> completion.accept(key,
                availability == Availability.AVAILABLE ? entries.merge(key, delta, Long::sum) : null));
            return null;
        }).when(store).increment(anyString(), anyLong(), any(), any(BiConsumer.class));
        doAnswer(i ->
        {
            timers.add(i.getArgument(2));
            return 0L;
        }).when(signaler).signalAt(anyLong(), anyInt(), any(IntConsumer.class));

        when(store.availability()).thenAnswer(i -> availability);

        when(guard.identity(ALICE)).thenReturn("alice");
        when(guard.identity(BOB)).thenReturn("bob");
        when(guard.attribute(ALICE, "plan")).thenReturn(Json.createValue(1000));
        when(guard.attribute(BOB, "plan")).thenReturn(Json.createValue("unlimited"));
    }

    @Test
    public void shouldRefuseOnceAllowanceUsedUntilNextPeriod()
    {
        final QuotaLimitHandler handler = handler("3");

        for (int index = 0; index < 3; index++)
        {
            assertNotEquals(REFUSED, take(handler, ALICE, 1L));
            run();
        }

        assertEquals(REFUSED, take(handler, ALICE, 1L));
        assertEquals(Instant.parse("2026-04-01T00:00:00Z").toEpochMilli(), handler.retryAt(GUARD, ALICE));
        run();
        assertEquals(Long.valueOf(3L), used());

        now = Instant.parse("2026-04-01T00:00:00Z").toEpochMilli();
        assertNotEquals(REFUSED, take(handler, ALICE, 1L));
    }

    @Test
    public void shouldShareCountAcrossWorkers()
    {
        final QuotaLimitHandler first = handler("2");
        final QuotaLimitHandler second = handler("2");

        assertNotEquals(REFUSED, take(first, ALICE, 1L));
        run();
        assertNotEquals(REFUSED, take(second, ALICE, 1L));
        run();

        // each may still admit one lease on credit, until the store has answered
        take(first, ALICE, 1L);
        run();
        assertEquals(REFUSED, take(first, ALICE, 1L));
    }

    @Test
    public void shouldAdmitNoCreditOnceExhausted()
    {
        final QuotaLimitHandler handler = handler("1");

        assertNotEquals(REFUSED, take(handler, ALICE, 1L));
        run();
        assertEquals(REFUSED, take(handler, ALICE, 1L));

        now += QuotaLimitHandler.RECHECK_MILLIS;
        assertEquals(REFUSED, take(handler, ALICE, 1L));
        run();
        assertEquals(REFUSED, take(handler, ALICE, 1L));
    }

    @Test
    public void shouldChargeConsumedUnitsAndReturnCancelledOnes()
    {
        final QuotaLimitHandler handler = handler("100");

        final long permitId = take(handler, ALICE, 0L);
        handler.consume(permitId, 40L);
        handler.release(permitId);
        run();

        final long cancelled = take(handler, ALICE, 1L);
        handler.cancel(cancelled);
        run();
        idle();

        assertEquals(Long.valueOf(40L), used());
    }

    @Test
    public void shouldReturnLeasedUnitsWhenIdle()
    {
        final QuotaLimitHandler handler = handler("${guarded.attributes.plan}");

        assertNotEquals(REFUSED, take(handler, ALICE, 1L));
        run();
        idle();

        assertEquals(Long.valueOf(1L), used());
    }

    @Test
    public void shouldCountNothingWhenUnlimited()
    {
        final QuotaLimitHandler handler = handler("${guarded.attributes.plan}");

        assertNotEquals(REFUSED, take(handler, BOB, 1L));

        assertEquals(0, tasks.size());
    }

    @Test
    public void shouldRefuseUnreadableAllowance()
    {
        assertEquals(REFUSED, take(handler(null), ALICE, 1L));
        assertEquals(REFUSED, take(handler("soon"), ALICE, 1L));
    }

    @Test
    public void shouldRefuseWhileStoreUnreachableAndStrict()
    {
        final QuotaLimitHandler handler = handler("100");
        availability = Availability.UNREACHABLE_STRICT;

        // one lease on credit, until the store has failed to answer
        assertNotEquals(REFUSED, take(handler, ALICE, 1L));
        run();
        assertEquals(REFUSED, take(handler, ALICE, 1L));
        assertEquals(now + QuotaLimitHandler.RECHECK_MILLIS, handler.retryAt(GUARD, ALICE));

        // what is owed is kept however long the outage lasts, then charged
        idle();
        availability = Availability.AVAILABLE;
        idle();
        // the unit leased alongside goes back once idle
        idle();
        assertEquals(Long.valueOf(1L), used());
    }

    @Test
    public void shouldAdmitWhileStoreUnreachableAndLenient()
    {
        final QuotaLimitHandler handler = handler("1");
        availability = Availability.UNREACHABLE_LENIENT;

        for (int index = 0; index < 3; index++)
        {
            final long permitId = take(handler, ALICE, 1L);
            assertNotEquals(REFUSED, permitId);
            handler.consume(permitId, 5L);
            handler.release(permitId);
            run();
            now += QuotaLimitHandler.RECHECK_MILLIS;
        }

        availability = Availability.AVAILABLE;
        take(handler, ALICE, 1L);
        run();
        assertNotEquals(REFUSED, take(handler, ALICE, 1L));
        run();
        assertEquals(REFUSED, take(handler, ALICE, 1L));
    }

    private QuotaLimitHandler handler(
        String allowance)
    {
        final LimitConfig config = GenericLimitConfig.builder()
            .namespace("test")
            .name("limit0")
            .type("quota")
            .store("store0")
            .options(new QuotaOptionsConfig("${guarded.identity}", allowance, null, null, QuotaPeriod.MONTH, null))
            .build();
        config.resolveId = name -> GUARD;

        return new QuotaLimitHandler(config, () -> store, id -> guard, signaler, () -> now);
    }

    private long take(
        QuotaLimitHandler handler,
        long authorization,
        long cost)
    {
        return handler.acquire(0L, 0L, GUARD, authorization, cost);
    }

    private Long used()
    {
        return entries.values().stream().findFirst().orElse(null);
    }

    private void idle()
    {
        now += QuotaLimitHandler.IDLE_MILLIS;
        for (int count = timers.size(); count > 0; count--)
        {
            timers.remove().accept(1);
        }
        run();
    }

    private void run()
    {
        while (!tasks.isEmpty())
        {
            tasks.remove().run();
        }
    }
}
