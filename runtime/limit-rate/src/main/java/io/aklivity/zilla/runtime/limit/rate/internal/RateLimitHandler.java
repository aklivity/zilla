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

import java.time.Duration;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import org.agrona.collections.Long2ObjectHashMap;

import io.aklivity.zilla.config.engine.LimitConfig;
import io.aklivity.zilla.config.limit.rate.RateOptionsConfig;
import io.aklivity.zilla.runtime.common.lang.Quantity;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.limit.LimitHandler;
import io.aklivity.zilla.runtime.engine.limit.LimitKind;
import io.aklivity.zilla.runtime.engine.store.StoreHandler;

/**
 * A token bucket held in a store. The stored level is scaled by the period in milliseconds, so that
 * refill is exact in whole numbers: each millisecond adds {@code allowance} to the scaled level.
 */
final class RateLimitHandler implements LimitHandler
{
    private static final String UNLIMITED = "unlimited";
    private static final long UNLIMITED_PERMIT = Long.MAX_VALUE;

    private final String prefix;
    private final long periodMillis;
    private final long burst;
    private final RateExpression counter;
    private final RateExpression allowance;
    private final Supplier<StoreHandler> supplyStore;
    private final LongFunction<GuardHandler> supplyGuard;
    private final Consumer<Runnable> dispatcher;
    private final LongSupplier clock;
    private final Long2ObjectHashMap<Bucket> permits;

    private long sequence;
    private long refusedAuthorization;
    private long refusedRetryAt;

    RateLimitHandler(
        LimitConfig config,
        Supplier<StoreHandler> supplyStore,
        LongFunction<GuardHandler> supplyGuard,
        Consumer<Runnable> dispatcher,
        LongSupplier clock)
    {
        final RateOptionsConfig options = (RateOptionsConfig) config.options;

        this.prefix = "limit:rate:" + config.qname + ":";
        this.periodMillis = options.period.millis();
        this.burst = options.burst;
        this.counter = options.counter != null ? new RateExpression(options.counter, config.resolveId) : null;
        this.allowance = options.allowance != null ? new RateExpression(options.allowance, config.resolveId) : null;
        this.supplyStore = supplyStore;
        this.supplyGuard = supplyGuard;
        this.dispatcher = dispatcher;
        this.clock = clock;
        this.permits = new Long2ObjectHashMap<>();
    }

    @Override
    public long acquire(
        long traceId,
        long bindingId,
        long guardId,
        long authorization,
        long cost)
    {
        final String value = resolveAllowance(guardId, authorization);
        final Bucket bucket = UNLIMITED.equals(value) ? null : resolveBucket(value, guardId, authorization);

        final long permitId;
        if (UNLIMITED.equals(value))
        {
            permitId = UNLIMITED_PERMIT;
        }
        else if (bucket == null)
        {
            refused(authorization, 0L);
            permitId = REFUSED;
        }
        else
        {
            permitId = NEEDS_ACQUIRE;
        }

        return permitId;
    }

    @Override
    public void acquire(
        long traceId,
        long bindingId,
        long guardId,
        long authorization,
        long cost,
        LongConsumer completion)
    {
        final long permitId = acquire(traceId, bindingId, guardId, authorization, cost);

        if (permitId == NEEDS_ACQUIRE)
        {
            final Bucket bucket = resolveBucket(resolveAllowance(guardId, authorization), guardId, authorization);
            // a store may answer at once, and the caller must not be completed before this returns
            take(bucket, authorization, cost, taken -> dispatcher.accept(() -> completion.accept(taken)));
        }
        else
        {
            dispatcher.accept(() -> completion.accept(permitId));
        }
    }

    @Override
    public void consume(
        long permitId,
        long units)
    {
        final Bucket bucket = permits.get(permitId);
        if (bucket != null)
        {
            charge(bucket, multiply(units, periodMillis));
        }
    }

    @Override
    public void release(
        long permitId)
    {
        permits.remove(permitId);
    }

    @Override
    public void cancel(
        long permitId)
    {
        final Bucket bucket = permits.remove(permitId);
        if (bucket != null)
        {
            restore(bucket);
        }
    }

    @Override
    public long retryAt(
        long guardId,
        long authorization)
    {
        return authorization == refusedAuthorization ? refusedRetryAt : 0L;
    }

    @Override
    public String counter(
        long guardId,
        long authorization)
    {
        return counter != null ? counter.resolve(supplyGuard, guardId, authorization) : null;
    }

    @Override
    public LimitKind kind()
    {
        return LimitKind.RATE;
    }

    // an absent allowance is zero, which refuses
    private String resolveAllowance(
        long guardId,
        long authorization)
    {
        return allowance != null ? allowance.resolve(supplyGuard, guardId, authorization) : null;
    }

    // null when this caller cannot be admitted at all
    private Bucket resolveBucket(
        String value,
        long guardId,
        long authorization)
    {
        final long units = parse(value);
        final String key = counter != null ? counter.resolve(supplyGuard, guardId, authorization) : "";

        Bucket bucket = null;
        if (units > 0L && key != null)
        {
            final long capacity = burst != 0L ? burst : units;
            // each distinct allowance has its own bucket, as one bucket cannot refill at two speeds
            bucket = new Bucket(prefix + units + ":" + capacity + ":" + key, units, multiply(capacity, periodMillis), 0L);
        }

        return bucket;
    }

    private void take(
        Bucket bucket,
        long authorization,
        long cost,
        LongConsumer completion)
    {
        final StoreHandler store = supplyStore.get();

        store.get(bucket.key, (k, stored) ->
        {
            final long now = clock.getAsLong();
            final long level = refill(bucket, stored, now);

            if (level < periodMillis)
            {
                refused(authorization, now + divideUp(periodMillis - level, bucket.units));
                completion.accept(REFUSED);
            }
            else
            {
                final long scaledCost = multiply(cost, periodMillis);
                write(store, bucket, stored, level - scaledCost, now, written ->
                {
                    if (written)
                    {
                        final long permitId = ++sequence;
                        permits.put(permitId, new Bucket(bucket.key, bucket.units, bucket.capacity, scaledCost));
                        completion.accept(permitId);
                    }
                    else
                    {
                        take(bucket, authorization, cost, completion);
                    }
                });
            }
        });
    }

    private void charge(
        Bucket bucket,
        long scaledUnits)
    {
        final StoreHandler store = supplyStore.get();

        store.get(bucket.key, (k, stored) ->
        {
            final long now = clock.getAsLong();
            write(store, bucket, stored, refill(bucket, stored, now) - scaledUnits, now, written ->
            {
                if (!written)
                {
                    charge(bucket, scaledUnits);
                }
            });
        });
    }

    private void restore(
        Bucket bucket)
    {
        final StoreHandler store = supplyStore.get();

        store.get(bucket.key, (k, stored) ->
        {
            // an absent bucket is already full
            if (stored != null)
            {
                final long now = clock.getAsLong();
                final long level = Math.min(bucket.capacity, add(refill(bucket, stored, now), bucket.cost));
                write(store, bucket, stored, level, now, written ->
                {
                    if (!written)
                    {
                        restore(bucket);
                    }
                });
            }
        });
    }

    private long refill(
        Bucket bucket,
        String stored,
        long now)
    {
        long level = bucket.capacity;

        if (stored != null)
        {
            final int separator = stored.indexOf(':');
            final long previous = Long.parseLong(stored, 0, separator, 10);
            final long elapsed = Math.max(0L, now - Long.parseLong(stored, separator + 1, stored.length(), 10));
            level = Math.min(bucket.capacity, add(previous, multiply(elapsed, bucket.units)));
        }

        return level;
    }

    private void write(
        StoreHandler store,
        Bucket bucket,
        String expected,
        long level,
        long now,
        Consumer<Boolean> completion)
    {
        final String value = level + ":" + now;
        // once full again the entry says nothing, so it can expire
        final Duration ttl = Duration.ofMillis(Math.max(1L, divideUp(bucket.capacity - level, bucket.units)));

        if (expected == null)
        {
            store.putIfAbsent(bucket.key, value, ttl, StoreHandler.Expiration.UNTRACKED,
                existing -> completion.accept(existing == null));
        }
        else
        {
            store.replace(bucket.key, expected, value, ttl, StoreHandler.Expiration.UNTRACKED, completion);
        }
    }

    private void refused(
        long authorization,
        long retryAt)
    {
        refusedAuthorization = authorization;
        refusedRetryAt = retryAt;
    }

    private static long parse(
        String value)
    {
        long units = 0L;

        if (value != null)
        {
            try
            {
                units = Quantity.parse(value).value();
            }
            catch (IllegalArgumentException ex)
            {
                // a caller whose allowance cannot be read is refused
                units = 0L;
            }
        }

        return units;
    }

    private static long multiply(
        long left,
        long right)
    {
        final long high = Math.multiplyHigh(left, right);
        final long low = left * right;

        return high == 0L && low >= 0L ? low : Long.MAX_VALUE;
    }

    private static long add(
        long left,
        long right)
    {
        final long sum = left + right;

        return right > 0L && sum < left ? Long.MAX_VALUE : sum;
    }

    private static long divideUp(
        long dividend,
        long divisor)
    {
        return dividend / divisor + (dividend % divisor != 0L ? 1L : 0L);
    }

    private record Bucket(
        String key,
        long units,
        long capacity,
        long cost)
    {
    }
}
