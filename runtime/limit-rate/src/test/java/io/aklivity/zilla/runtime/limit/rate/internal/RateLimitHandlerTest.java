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
package io.aklivity.zilla.runtime.limit.rate.internal;

import static io.aklivity.zilla.runtime.engine.limit.LimitHandler.REFUSED;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import jakarta.json.Json;

import org.junit.Before;
import org.junit.Test;

import io.aklivity.zilla.config.engine.GenericLimitConfig;
import io.aklivity.zilla.config.engine.LimitConfig;
import io.aklivity.zilla.config.limit.rate.RateOptionsConfig;
import io.aklivity.zilla.config.limit.rate.RatePeriod;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.store.StoreHandler;
import io.aklivity.zilla.runtime.engine.store.StoreHandler.Availability;

public class RateLimitHandlerTest
{
    private static final long GUARD = 1L;
    private static final long ALICE = 2L;
    private static final long BOB = 3L;

    private final Map<String, String> entries = new HashMap<>();
    private final Deque<Runnable> tasks = new ArrayDeque<>();
    private final StoreHandler store = mock(StoreHandler.class);
    private final GuardHandler guard = mock(GuardHandler.class);
    private Availability availability = Availability.AVAILABLE;
    private long now = 1_000_000L;
    private boolean deferred;

    @Before
    @SuppressWarnings("unchecked")
    public void init()
    {
        doAnswer(i ->
        {
            final String key = i.getArgument(0);
            final BiConsumer<String, String> completion = i.getArgument(1);
            tasks.add(() -> completion.accept(key, availability == Availability.AVAILABLE ? entries.get(key) : null));
            return null;
        }).when(store).get(anyString(), any(BiConsumer.class));
        doAnswer(i ->
        {
            i.<Consumer<String>>getArgument(4).accept(entries.putIfAbsent(i.getArgument(0), i.getArgument(1)));
            return null;
        }).when(store).putIfAbsent(anyString(), anyString(), any(), any(), any());
        doAnswer(i ->
        {
            i.<Consumer<Boolean>>getArgument(5)
                .accept(entries.replace(i.getArgument(0), i.getArgument(1), i.getArgument(2)));
            return null;
        }).when(store).replace(anyString(), anyString(), anyString(), any(), any(), any());

        when(store.availability()).thenAnswer(i -> availability);

        when(guard.identity(ALICE)).thenReturn("alice");
        when(guard.identity(BOB)).thenReturn("bob");
        when(guard.attribute(ALICE, "rate")).thenReturn(Json.createValue(1));
        when(guard.attribute(BOB, "rate")).thenReturn(Json.createValue("unlimited"));
    }

    @Test
    public void shouldAdmitUpToBurstThenRefill()
    {
        final RateLimitHandler handler = handler(null, "2", RatePeriod.SECOND, 3L);

        assertNotEquals(REFUSED, take(handler, ALICE, 1L));
        assertNotEquals(REFUSED, take(handler, ALICE, 1L));
        assertNotEquals(REFUSED, take(handler, ALICE, 1L));
        assertEquals(REFUSED, take(handler, ALICE, 1L));
        assertEquals(now + 500L, handler.retryAt(GUARD, ALICE));

        now += 499L;
        assertEquals(REFUSED, take(handler, ALICE, 1L));

        now += 1L;
        assertNotEquals(REFUSED, take(handler, ALICE, 1L));
        assertEquals(REFUSED, take(handler, ALICE, 1L));
    }

    @Test
    public void shouldOvershootOnceThenRepay()
    {
        final RateLimitHandler handler = handler(null, "10", RatePeriod.SECOND, 0L);

        assertNotEquals(REFUSED, take(handler, ALICE, 25L));
        assertEquals(REFUSED, take(handler, ALICE, 1L));
        assertEquals(now + 1_600L, handler.retryAt(GUARD, ALICE));
    }

    @Test
    public void shouldReportRetryTimeOnceConsumedPastAllowance()
    {
        final RateLimitHandler handler = handler(null, "10", RatePeriod.SECOND, 0L);

        final long permitId = take(handler, ALICE, 0L);
        assertEquals(0L, handler.retryAt(GUARD, ALICE));

        handler.consume(permitId, 15L);
        handler.release(permitId);
        run();

        assertEquals(now + 600L, handler.retryAt(GUARD, ALICE));

        now += 600L;
        assertEquals(0L, handler.retryAt(GUARD, ALICE));
    }

    @Test
    public void shouldTakeUnitsConsumedAfterAdmission()
    {
        final RateLimitHandler handler = handler(null, "10", RatePeriod.SECOND, 0L);

        final long permitId = take(handler, ALICE, 0L);
        handler.consume(permitId, 15L);
        handler.release(permitId);
        handler.consume(permitId, 15L);
        run();

        assertEquals(REFUSED, take(handler, ALICE, 0L));
        assertEquals(now + 600L, handler.retryAt(GUARD, ALICE));
    }

    @Test
    public void shouldReturnTakenUnitsOnCancel()
    {
        final RateLimitHandler handler = handler(null, "1", RatePeriod.MINUTE, 0L);

        final long permitId = take(handler, ALICE, 1L);
        handler.cancel(permitId);
        handler.cancel(permitId);

        final long next = take(handler, ALICE, 1L);
        handler.release(next);
        handler.cancel(next);

        assertEquals(REFUSED, take(handler, ALICE, 1L));
    }

    @Test
    public void shouldCountEachCallerSeparately()
    {
        final RateLimitHandler handler = handler("user:${guarded.identity}", "1", RatePeriod.MINUTE, 0L);

        assertNotEquals(REFUSED, take(handler, ALICE, 1L));
        assertNotEquals(REFUSED, take(handler, BOB, 1L));
        assertEquals(REFUSED, take(handler, ALICE, 1L));
        assertEquals(now + 60_000L, handler.retryAt(GUARD, BOB));
    }

    @Test
    public void shouldResolveAllowanceFromGuard()
    {
        final RateLimitHandler handler = handler(null, "${guarded.attributes.rate}", RatePeriod.MINUTE, 0L);

        assertNotEquals(REFUSED, take(handler, ALICE, 1L));
        assertEquals(REFUSED, take(handler, ALICE, 1L));
        assertNotEquals(REFUSED, take(handler, BOB, 1L));
        assertNotEquals(REFUSED, take(handler, BOB, 1L));
    }

    @Test
    public void shouldRefuseWithoutAllowanceOrCounter()
    {
        final long unknown = 4L;

        assertEquals(REFUSED, take(handler(null, null, RatePeriod.SECOND, 0L), ALICE, 1L));
        assertEquals(REFUSED, take(handler(null, "0", RatePeriod.SECOND, 0L), ALICE, 1L));
        assertEquals(REFUSED, take(handler(null, "${guarded.attributes.other}", RatePeriod.SECOND, 0L), ALICE, 1L));
        assertEquals(REFUSED, take(handler("${guarded.identity}", "1", RatePeriod.SECOND, 0L), unknown, 1L));
    }

    @Test
    public void shouldAdmitOnCreditUntilStoreAnswers()
    {
        deferred = true;
        final RateLimitHandler handler = handler(null, "20", RatePeriod.MINUTE, 0L);

        assertNotEquals(REFUSED, handler.acquire(0L, 0L, GUARD, ALICE, 1L));
        assertNotEquals(REFUSED, handler.acquire(0L, 0L, GUARD, ALICE, 1L));
        assertEquals(REFUSED, handler.acquire(0L, 0L, GUARD, ALICE, 1L));
        assertEquals(now + 3_000L, handler.retryAt(GUARD, ALICE));

        run();

        assertNotEquals(REFUSED, take(handler, ALICE, 1L));
    }

    @Test
    public void shouldOvershootByNoMoreThanOneLeasePerWorker()
    {
        final RateLimitHandler first = handler(null, "1", RatePeriod.MINUTE, 0L);
        final RateLimitHandler second = handler(null, "1", RatePeriod.MINUTE, 0L);

        assertNotEquals(REFUSED, take(first, ALICE, 1L));
        deferred = true;
        assertNotEquals(REFUSED, take(second, ALICE, 1L));
        assertEquals(REFUSED, take(second, ALICE, 1L));
    }

    private long take(
        RateLimitHandler handler,
        long authorization,
        long cost)
    {
        final long permitId = handler.acquire(0L, 0L, GUARD, authorization, cost);

        if (!deferred)
        {
            run();
        }

        return permitId;
    }

    private void run()
    {
        while (!tasks.isEmpty())
        {
            tasks.poll().run();
        }
    }

    @Test
    public void shouldRefuseWhileStoreUnreachableAndStrict()
    {
        final RateLimitHandler handler = handler(null, "10", RatePeriod.SECOND, 0L);
        availability = Availability.UNREACHABLE_STRICT;

        // one lease on credit, until the store has failed to answer
        assertNotEquals(REFUSED, take(handler, ALICE, 1L));
        run();
        assertEquals(REFUSED, take(handler, ALICE, 1L));
        assertEquals(now + RateLimitHandler.RECHECK_MILLIS, handler.retryAt(GUARD, ALICE));

        now += RateLimitHandler.RECHECK_MILLIS;
        assertEquals(REFUSED, take(handler, ALICE, 1L));
        run();

        availability = Availability.AVAILABLE;
        now += RateLimitHandler.RECHECK_MILLIS;
        take(handler, ALICE, 1L);
        run();
        assertNotEquals(REFUSED, take(handler, ALICE, 1L));
    }

    @Test
    public void shouldAdmitWhileStoreUnreachableAndLenient()
    {
        final RateLimitHandler handler = handler(null, "1", RatePeriod.MINUTE, 0L);
        availability = Availability.UNREACHABLE_LENIENT;

        for (int index = 0; index < 3; index++)
        {
            final long permitId = take(handler, ALICE, 1L);
            assertNotEquals(REFUSED, permitId);
            handler.consume(permitId, 5L);
            handler.release(permitId);
            run();
            now += RateLimitHandler.RECHECK_MILLIS;
        }

        availability = Availability.AVAILABLE;
        take(handler, ALICE, 1L);
        run();
        assertNotEquals(REFUSED, take(handler, ALICE, 1L));
        run();
        assertEquals(REFUSED, take(handler, ALICE, 1L));
    }

    @Test
    public void shouldResolveAllowanceByTier()
    {
        when(guard.attribute(ALICE, "plan")).thenReturn(Json.createValue("silver"));
        when(guard.attribute(BOB, "plan")).thenReturn(Json.createValue("gold"));
        final RateLimitHandler handler = tiered(Map.of("silver", "1"));

        assertNotEquals(REFUSED, take(handler, ALICE, 1L));
        assertEquals(REFUSED, take(handler, ALICE, 1L));
        assertEquals(REFUSED, take(handler, BOB, 1L));
    }

    private RateLimitHandler tiered(
        Map<String, String> tiers)
    {
        final LimitConfig config = GenericLimitConfig.builder()
            .namespace("test")
            .name("limit0")
            .type("rate")
            .store("memory0")
            .options(new RateOptionsConfig(null, null, "${guarded.attributes.plan}", tiers, RatePeriod.MINUTE, 0L))
            .build();
        config.resolveId = name -> GUARD;

        return new RateLimitHandler(config, () -> store, id -> guard, () -> now);
    }

    private RateLimitHandler handler(
        String counter,
        String allowance,
        RatePeriod period,
        long burst)
    {
        final LimitConfig config = GenericLimitConfig.builder()
            .namespace("test")
            .name("limit0")
            .type("rate")
            .store("store0")
            .options(new RateOptionsConfig(counter, allowance, null, null, period, burst))
            .build();
        config.resolveId = name -> GUARD;

        return new RateLimitHandler(config, () -> store, id -> guard, () -> now);
    }
}
