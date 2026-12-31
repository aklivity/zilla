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

import java.time.Duration;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

import org.agrona.collections.Long2ObjectHashMap;

import io.aklivity.zilla.config.engine.LimitConfig;
import io.aklivity.zilla.config.limit.quota.QuotaOptionsConfig;
import io.aklivity.zilla.config.limit.quota.QuotaPeriod;
import io.aklivity.zilla.runtime.common.lang.Quantity;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.limit.LimitHandler;
import io.aklivity.zilla.runtime.engine.limit.LimitKind;
import io.aklivity.zilla.runtime.engine.store.StoreHandler;
import io.aklivity.zilla.runtime.engine.store.StoreHandler.Availability;

/**
 * Units used in a period, counted in a store and leased to each worker so that admission never waits.
 * <p>
 * A worker spends units it has already counted in the store, and settles afterwards. While the store has not
 * answered it admits up to one lease on credit, then charges it, unless the allowance is known to be used up.
 * Units leased and not spent are returned once the counter goes idle. Each period has its own entry, so
 * nothing is ever reset.
 * </p>
 */
final class QuotaLimitHandler implements LimitHandler
{
    private static final String UNLIMITED = "unlimited";
    private static final long UNLIMITED_PERMIT = Long.MAX_VALUE;
    private static final int LEASES_PER_ALLOWANCE = 100;
    private static final int SWEEP_SIGNAL_ID = 1;
    static final long IDLE_MILLIS = 10_000L;
    static final long RECHECK_MILLIS = 1_000L;
    private static final long EXPIRY_GRACE_MILLIS = Duration.ofHours(1L).toMillis();

    private final String prefix;
    private final QuotaPeriod period;
    private final QuotaExpression counter;
    private final QuotaExpression allowance;
    private final QuotaExpression tier;
    private final Map<String, String> tiers;
    private final QuotaExpression anchor;
    private final Supplier<StoreHandler> supplyStore;
    private final LongFunction<GuardHandler> supplyGuard;
    private final Signaler signaler;
    private final LongSupplier clock;
    private final Long2ObjectHashMap<Permit> permits;
    private final Map<String, Bucket> buckets;
    private final Map<String, QuotaWindow> windows;

    private long sequence;
    private long refusedAuthorization;
    private long refusedRetryAt;
    private boolean sweeping;

    QuotaLimitHandler(
        LimitConfig config,
        Supplier<StoreHandler> supplyStore,
        LongFunction<GuardHandler> supplyGuard,
        Signaler signaler,
        LongSupplier clock)
    {
        final QuotaOptionsConfig options = (QuotaOptionsConfig) config.options;

        this.prefix = "limit:quota:" + config.qname + ":";
        this.period = options.period;
        this.counter = options.counter != null ? new QuotaExpression(options.counter, config.resolveId) : null;
        this.allowance = options.allowance != null ? new QuotaExpression(options.allowance, config.resolveId) : null;
        this.tier = options.tier != null ? new QuotaExpression(options.tier, config.resolveId) : null;
        this.tiers = options.tiers;
        this.anchor = options.anchor != null ? new QuotaExpression(options.anchor, config.resolveId) : null;
        this.supplyStore = supplyStore;
        this.supplyGuard = supplyGuard;
        this.signaler = signaler;
        this.clock = clock;
        this.permits = new Long2ObjectHashMap<>();
        this.buckets = new HashMap<>();
        this.windows = new HashMap<>();
    }

    @Override
    public long acquire(
        long traceId,
        long bindingId,
        long guardId,
        long authorization,
        long cost)
    {
        // an absent allowance is zero, which refuses
        final String value = resolveAllowance(guardId, authorization);

        long permitId = REFUSED;
        if (UNLIMITED.equals(value))
        {
            permitId = UNLIMITED_PERMIT;
        }
        else
        {
            final long now = clock.getAsLong();
            final Bucket bucket = supplyBucket(value, guardId, authorization, now);

            if (bucket == null)
            {
                refused(authorization, 0L);
            }
            else
            {
                permitId = take(bucket, authorization, cost, now);
            }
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
            replenish(bucket, clock.getAsLong());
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
            scheduleSweep();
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

    @Override
    public LimitKind kind()
    {
        return LimitKind.QUOTA;
    }

    // null when this caller cannot be admitted at all
    private Bucket supplyBucket(
        String value,
        long guardId,
        long authorization,
        long now)
    {
        final long units = parse(value);
        final String key = counter != null ? counter.resolve(supplyGuard, guardId, authorization) : "";
        final QuotaWindow window = units > 0L && key != null ? supplyWindow(guardId, authorization, now) : null;

        Bucket bucket = null;
        if (window != null)
        {
            final String storeKey = prefix + window.start() + ":" + key;
            // the count is shared, while each allowance leases and refuses on its own
            final String bucketKey = units + ":" + storeKey;

            bucket = buckets.get(bucketKey);
            if (bucket == null)
            {
                bucket = new Bucket(storeKey, units, Math.max(1L, units / LEASES_PER_ALLOWANCE), window.end());
                buckets.put(bucketKey, bucket);
                scheduleSweep();
            }
        }

        return bucket;
    }

    private QuotaWindow supplyWindow(
        long guardId,
        long authorization,
        long now)
    {
        final String origin = anchor != null ? anchor.resolve(supplyGuard, guardId, authorization) : null;

        QuotaWindow window = null;
        if (anchor == null || origin != null)
        {
            window = windows.get(origin);
            if (window == null || !window.contains(now))
            {
                window = QuotaWindow.of(period, origin, now);
                if (window != null)
                {
                    windows.put(origin, window);
                }
            }
        }

        return window;
    }

    private long take(
        Bucket bucket,
        long authorization,
        long cost,
        long now)
    {
        bucket.usedAt = now;

        long permitId = REFUSED;
        if (bucket.availability == Availability.UNREACHABLE_LENIENT)
        {
            replenish(bucket, now);
            permitId = ++sequence;
            permits.put(permitId, new Permit(bucket, 0L));
        }
        else
        {
            if (bucket.held <= 0L)
            {
                replenish(bucket, now);
            }

            // no credit is given once used up, nor while the store is unreachable
            if (bucket.held > 0L || bucket.availability == Availability.AVAILABLE &&
                !bucket.exhausted && -bucket.held < bucket.lease)
            {
                bucket.held -= cost;
                permitId = ++sequence;
                permits.put(permitId, new Permit(bucket, cost));

                if (bucket.held <= bucket.lease / 2L)
                {
                    replenish(bucket, now);
                }
            }
            else
            {
                refused(authorization, bucket.exhausted || bucket.availability == Availability.AVAILABLE
                    ? bucket.periodEnd
                    : bucket.recheckAt);
            }
        }

        return permitId;
    }

    private void replenish(
        Bucket bucket,
        long now)
    {
        // what was spent is charged at once, while an exhausted counter is only asked for more now and then
        // an unreachable store is only asked again now and then
        final boolean due = bucket.availability == Availability.AVAILABLE
            ? bucket.held < 0L || bucket.held <= bucket.lease / 2L && now >= bucket.recheckAt
            : now >= bucket.recheckAt;

        if (!bucket.settling && due)
        {
            settle(bucket);
        }
    }

    // charges what was spent beyond the units held, and takes a further lease
    private void settle(
        Bucket bucket)
    {
        final long owed = Math.max(0L, -bucket.held);
        final long wanted = bucket.lease - Math.max(0L, bucket.held);
        final long delta = owed + wanted;

        bucket.settling = true;

        final StoreHandler store = supplyStore.get();
        final Duration ttl = ttl(bucket);

        store.increment(bucket.key, delta, ttl, (k, total) ->
        {
            final Availability availability = store.availability();
            if (availability != Availability.AVAILABLE)
            {
                unreachable(bucket, availability);
            }
            else
            {
                grant(store, bucket, total - delta, owed, wanted, ttl);
            }
        });
    }

    private void grant(
        StoreHandler store,
        Bucket bucket,
        long before,
        long owed,
        long wanted,
        Duration ttl)
    {
        final long granted = Math.max(0L, Math.min(wanted, bucket.allowance - before - owed));

        if (granted < wanted)
        {
            store.increment(bucket.key, granted - wanted, ttl, (k, v) ->
            {
            });
        }

        bucket.availability = Availability.AVAILABLE;
        bucket.held += owed + granted;
        bucket.exhausted = before + owed + granted >= bucket.allowance;
        bucket.recheckAt = bucket.exhausted ? clock.getAsLong() + RECHECK_MILLIS : 0L;
        bucket.settling = false;

        // more was spent while the store was answering
        if (bucket.held < 0L)
        {
            settle(bucket);
        }
        else if (bucket.held > 0L)
        {
            scheduleSweep();
        }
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
        }

        scheduleSweep();
    }

    private void scheduleSweep()
    {
        if (!sweeping)
        {
            sweeping = true;
            signaler.signalAt(clock.getAsLong() + IDLE_MILLIS, SWEEP_SIGNAL_ID, this::onSweep);
        }
    }

    // returns the units of idle buckets to the store, and forgets buckets with nothing more to say
    private void onSweep(
        int signalId)
    {
        final long now = clock.getAsLong();
        sweeping = false;

        for (Iterator<Bucket> iterator = buckets.values().iterator(); iterator.hasNext(); )
        {
            final Bucket bucket = iterator.next();
            final boolean ended = now >= bucket.periodEnd;

            if (!bucket.settling && !ended && bucket.held < 0L)
            {
                // units owed from an outage are kept until they can be charged
                replenish(bucket, now);
            }
            else if (!bucket.settling && (ended || now - bucket.usedAt >= IDLE_MILLIS))
            {
                if (bucket.held > 0L && !ended)
                {
                    supplyStore.get().increment(bucket.key, -bucket.held, ttl(bucket), (k, v) ->
                    {
                    });
                }

                bucket.held = 0L;
                iterator.remove();
            }
        }

        windows.values().removeIf(w -> !w.contains(now));

        if (!buckets.isEmpty())
        {
            scheduleSweep();
        }
    }

    private Duration ttl(
        Bucket bucket)
    {
        return Duration.ofMillis(Math.max(0L, bucket.periodEnd - clock.getAsLong()) + EXPIRY_GRACE_MILLIS);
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

    private static final class Bucket
    {
        private final String key;
        private final long allowance;
        private final long lease;
        private final long periodEnd;

        // units this worker may spend, negative for units spent and not yet charged to the store
        private long held;
        private long recheckAt;
        private long usedAt;
        private boolean exhausted;
        private boolean settling;
        private Availability availability = Availability.AVAILABLE;

        private Bucket(
            String key,
            long allowance,
            long lease,
            long periodEnd)
        {
            this.key = key;
            this.allowance = allowance;
            this.lease = lease;
            this.periodEnd = periodEnd;
        }
    }

    private record Permit(
        Bucket bucket,
        long cost)
    {
    }
}
