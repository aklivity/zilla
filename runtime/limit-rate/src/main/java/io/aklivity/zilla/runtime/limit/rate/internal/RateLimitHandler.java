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
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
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
import io.aklivity.zilla.runtime.engine.store.StoreHandler.Availability;

/**
 * A token bucket held in a store, leased to each worker so that admission never waits.
 * <p>
 * A worker spends units it has already taken from the store, and settles afterwards. Knowing nothing of a
 * bucket yet, or while the store has not answered, it admits up to one lease on credit, then charges it.
 * The stored level is scaled by the period in milliseconds, so that refill is exact in whole numbers:
 * each millisecond adds {@code allowance} to the scaled level.
 * </p>
 */
final class RateLimitHandler implements LimitHandler
{
    private static final String UNLIMITED = "unlimited";
    private static final long UNLIMITED_PERMIT = Long.MAX_VALUE;
    private static final int LEASES_PER_BUCKET = 10;
    private static final int SWEEP_THRESHOLD = 1024;
    static final long RECHECK_MILLIS = 1_000L;

    private final String prefix;
    private final long periodMillis;
    private final long burst;
    private final RateExpression counter;
    private final RateExpression allowance;
    private final RateExpression tier;
    private final Map<String, String> tiers;
    private final Supplier<StoreHandler> supplyStore;
    private final LongFunction<GuardHandler> supplyGuard;
    private final LongSupplier clock;
    private final Long2ObjectHashMap<Permit> permits;
    private final Map<String, Bucket> buckets;

    private long sequence;
    private long refusedAuthorization;
    private long refusedRetryAt;
    private int sweepAt = SWEEP_THRESHOLD;

    RateLimitHandler(
        LimitConfig config,
        Supplier<StoreHandler> supplyStore,
        LongFunction<GuardHandler> supplyGuard,
        LongSupplier clock)
    {
        final RateOptionsConfig options = (RateOptionsConfig) config.options;

        this.prefix = "limit:rate:" + config.qname + ":";
        this.periodMillis = options.period.millis();
        this.burst = options.burst;
        this.counter = options.counter != null ? new RateExpression(options.counter, config.resolveId) : null;
        this.allowance = options.allowance != null ? new RateExpression(options.allowance, config.resolveId) : null;
        this.tier = options.tier != null ? new RateExpression(options.tier, config.resolveId) : null;
        this.tiers = options.tiers;
        this.supplyStore = supplyStore;
        this.supplyGuard = supplyGuard;
        this.clock = clock;
        this.permits = new Long2ObjectHashMap<>();
        this.buckets = new HashMap<>();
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
        final boolean unlimited = UNLIMITED.equals(value);
        final Bucket bucket = unlimited ? null : supplyBucket(value, guardId, authorization);

        long permitId = REFUSED;
        if (unlimited)
        {
            permitId = UNLIMITED_PERMIT;
        }
        else if (bucket == null)
        {
            refused(authorization, 0L);
        }
        else
        {
            permitId = take(bucket, authorization, cost);
        }

        return permitId;
    }

    @Override
    public void consume(
        long permitId,
        long units)
    {
        final Permit permit = permits.get(permitId);
        // units spent while the store is unreachable and lenient are not charged
        if (permit != null && permit.bucket.availability != Availability.UNREACHABLE_LENIENT)
        {
            final Bucket bucket = permit.bucket;
            bucket.held -= units;
            settle(bucket);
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
        final Permit permit = permits.remove(permitId);
        if (permit != null)
        {
            permit.bucket.held += permit.cost;
        }
    }

    @Override
    public long retryAt(
        long guardId,
        long authorization)
    {
        final String value = resolveAllowance(guardId, authorization);
        final Bucket bucket = value == null || UNLIMITED.equals(value) ? null : supplyBucket(value, guardId, authorization);

        // a worker still holding units admits, whatever the store has left
        long retryAt = bucket != null && bucket.held <= 0L ? bucket.deniedUntil : 0L;
        if (authorization == refusedAuthorization)
        {
            retryAt = Math.max(retryAt, refusedRetryAt);
        }

        return retryAt > clock.getAsLong() ? retryAt : 0L;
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
        String value = null;
        if (tiers != null)
        {
            // a tier that doesn't resolve, or isn't listed, is refused
            final String name = tier.resolve(supplyGuard, guardId, authorization);
            value = name != null ? tiers.get(name) : null;
        }
        else if (allowance != null)
        {
            value = allowance.resolve(supplyGuard, guardId, authorization);
        }
        return value;
    }

    // null when this caller cannot be admitted at all
    private Bucket supplyBucket(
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
            final String bucketKey = prefix + units + ":" + capacity + ":" + key;

            bucket = buckets.get(bucketKey);
            if (bucket == null)
            {
                sweep();
                bucket = new Bucket(bucketKey, units, multiply(capacity, periodMillis),
                    Math.max(1L, capacity / LEASES_PER_BUCKET));
                buckets.put(bucketKey, bucket);
            }
        }

        return bucket;
    }

    private long take(
        Bucket bucket,
        long authorization,
        long cost)
    {
        final long now = clock.getAsLong();

        // units held this long have refilled in the store, so are no longer this worker's to spend
        if (bucket.idle(now))
        {
            bucket.held = Math.min(bucket.held, 0L);
        }
        bucket.usedAt = now;

        long permitId = REFUSED;
        if (bucket.availability == Availability.UNREACHABLE_LENIENT)
        {
            settle(bucket);
            permitId = ++sequence;
            permits.put(permitId, new Permit(bucket, 0L));
        }
        else
        {
            if (bucket.held <= 0L && now >= bucket.deniedUntil)
            {
                settle(bucket);
            }

            // no credit is given while the store is unreachable
            if (bucket.held > 0L || bucket.availability == Availability.AVAILABLE &&
                now >= bucket.deniedUntil && -bucket.held < bucket.lease)
            {
                bucket.held -= cost;
                permitId = ++sequence;
                permits.put(permitId, new Permit(bucket, cost));

                if (bucket.held <= bucket.lease / 2L && now >= bucket.deniedUntil)
                {
                    settle(bucket);
                }
            }
            else
            {
                refused(authorization, bucket.deniedUntil > now
                    ? bucket.deniedUntil
                    : now + divideUp(periodMillis, bucket.units));
            }
        }

        return permitId;
    }

    // charges what was spent beyond the units held, and takes a further lease
    private void settle(
        Bucket bucket)
    {
        // an unreachable store is only asked again now and then
        if (!bucket.settling &&
            (bucket.availability == Availability.AVAILABLE || clock.getAsLong() >= bucket.recheckAt))
        {
            bucket.settling = true;
            exchange(bucket);
        }
    }

    private void exchange(
        Bucket bucket)
    {
        final StoreHandler store = supplyStore.get();

        store.get(bucket.key, (k, stored) ->
        {
            final Availability availability = store.availability();
            if (availability != Availability.AVAILABLE)
            {
                unreachable(bucket, availability);
            }
            else
            {
                grant(store, bucket, stored);
            }
        });
    }

    private void grant(
        StoreHandler store,
        Bucket bucket,
        String stored)
    {
        final long now = clock.getAsLong();
        final long owed = Math.max(0L, -bucket.held);
        final long level = refill(bucket, stored, now) - multiply(owed, periodMillis);
        final long wanted = bucket.lease - Math.max(0L, bucket.held);
        final long granted = Math.max(0L, Math.min(wanted, Math.floorDiv(level, periodMillis)));
        final long remaining = level - multiply(granted, periodMillis);

        write(store, bucket, stored, remaining, now, written ->
        {
            final Availability availability = store.availability();
            if (availability != Availability.AVAILABLE)
            {
                unreachable(bucket, availability);
            }
            else if (written)
            {
                bucket.availability = availability;
                bucket.held += owed + granted;
                bucket.deniedUntil = remaining < periodMillis
                    ? now + divideUp(periodMillis - remaining, bucket.units)
                    : 0L;
                bucket.settling = false;

                // more was spent while the store was answering
                if (bucket.held < 0L)
                {
                    settle(bucket);
                }
            }
            else
            {
                exchange(bucket);
            }
        });
    }

    // strict keeps what is owed to charge later and refuses, while lenient forgives it and admits
    private void unreachable(
        Bucket bucket,
        Availability availability)
    {
        bucket.availability = availability;
        bucket.recheckAt = clock.getAsLong() + RECHECK_MILLIS;
        bucket.settling = false;

        if (availability == Availability.UNREACHABLE_LENIENT)
        {
            bucket.held = Math.max(bucket.held, 0L);
            bucket.deniedUntil = 0L;
        }
        else
        {
            bucket.deniedUntil = bucket.recheckAt;
        }
    }

    // forgets buckets that hold nothing the store does not already say
    private void sweep()
    {
        if (buckets.size() >= sweepAt)
        {
            final long now = clock.getAsLong();
            buckets.values().removeIf(b -> !b.settling && b.held >= 0L && b.idle(now));
            sweepAt = Math.max(SWEEP_THRESHOLD, buckets.size() * 2);
        }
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

    private final class Bucket
    {
        private final String key;
        private final long units;
        private final long capacity;
        private final long lease;

        // units this worker may spend, negative for units spent and not yet charged to the store
        private long held;
        private long deniedUntil;
        private long usedAt;
        private boolean settling;
        private Availability availability = Availability.AVAILABLE;
        private long recheckAt;

        private Bucket(
            String key,
            long units,
            long capacity,
            long lease)
        {
            this.key = key;
            this.units = units;
            this.capacity = capacity;
            this.lease = lease;
        }

        // long enough since last used that the store has refilled completely
        private boolean idle(
            long now)
        {
            return now - usedAt >= divideUp(capacity, units);
        }
    }

    private record Permit(
        Bucket bucket,
        long cost)
    {
    }
}
