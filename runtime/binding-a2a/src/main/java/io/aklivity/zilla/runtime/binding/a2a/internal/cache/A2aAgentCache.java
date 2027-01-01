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
package io.aklivity.zilla.runtime.binding.a2a.internal.cache;

import static io.aklivity.zilla.runtime.engine.concurrent.Signaler.NO_CANCEL_ID;

import java.io.Closeable;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.LongConsumer;

import org.agrona.CloseHelper;

import io.aklivity.zilla.config.binding.a2a.A2aCacheConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.binding.a2a.internal.A2aConfiguration;
import io.aklivity.zilla.runtime.binding.a2a.internal.A2aOperation;
import io.aklivity.zilla.runtime.binding.a2a.internal.config.A2aProxyBindingConfig;
import io.aklivity.zilla.runtime.binding.a2a.internal.config.A2aProxyRouteConfig;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler.LongCompletionCallback;
import io.aklivity.zilla.runtime.engine.store.StoreHandler;

public final class A2aAgentCache implements A2aAgentCards
{
    private static final Duration STORE_TTL_FOREVER = null;
    private static final long NEVER = 0L;

    private final A2aProxyBindingConfig binding;
    private final A2aCardHydrater hydrater;
    private final StoreHandler store;
    private final Signaler signaler;
    private final Clock clock;
    private final EngineContext context;
    private final Duration ttl;
    private final Duration leaseTtl;
    private final Duration leaseRetry;
    private final GuardHandler guard;
    private final String credentials;
    private final Map<String, A2aAgentEntry> entries;
    private final List<Closeable> watches;

    private List<LongConsumer> authorizing;
    private long authorization;
    private long revision;

    public A2aAgentCache(
        BindingConfig config,
        A2aProxyBindingConfig binding,
        A2aConfiguration configuration,
        EngineContext context,
        A2aCardHydrater hydrater)
    {
        final A2aCacheConfig cache = binding.cache;

        this.binding = binding;
        this.hydrater = hydrater;
        this.context = context;
        this.store = context.supplyStore(config.resolveId.applyAsLong(cache.store));
        this.signaler = context.signaler();
        this.clock = context.clock();
        this.ttl = cache.ttl;
        this.leaseTtl = configuration.cacheLeaseTtl();
        this.leaseRetry = configuration.cacheLeaseRetry();
        this.guard = Optional.ofNullable(cache.authorization)
            .map(a -> a.name)
            .map(config.resolveId::applyAsLong)
            .map(context::supplyGuard)
            .orElse(null);
        this.credentials = Optional.ofNullable(cache.authorization)
            .map(a -> a.credentials)
            .orElse(null);
        this.entries = new LinkedHashMap<>();
        this.watches = new ArrayList<>();

        for (A2aProxyRouteConfig route : binding.routes)
        {
            for (String agent : route.agents)
            {
                final A2aProxyRouteConfig cardRoute = binding.routeOf(agent, A2aOperation.AGENT_CARD_METHOD);

                if (cardRoute != null)
                {
                    entries.putIfAbsent(agent, new A2aAgentEntry(binding.id, agent, cardRoute));
                }
            }
        }
    }

    public A2aAgentEntry entryOf(
        String agent)
    {
        return agent != null ? entries.get(agent) : null;
    }

    public void start()
    {
        for (A2aAgentEntry entry : entries.values())
        {
            watches.add(store.watch(entry.key, (k, v) -> onStoreChanged(entry, v)));
        }

        warm(entries.values().iterator());
    }

    public void stop()
    {
        watches.forEach(CloseHelper::quietClose);
        watches.clear();

        for (A2aAgentEntry entry : entries.values())
        {
            if (entry.hydration != null)
            {
                entry.hydration.cancel();
            }

            cancelRetry(entry);
        }

        if (guard != null)
        {
            deauthorize();
        }
    }

    public void request(
        A2aAgentEntry entry,
        Runnable ready)
    {
        entry.waiters.add(ready);

        if (entry.hydration == null)
        {
            if (entry.attemptedAt == NEVER || clock.millis() - entry.attemptedAt >= ttl.toMillis())
            {
                hydrate(entry);
            }
            else
            {
                settle(entry);
            }
        }
    }

    @Override
    public long revision()
    {
        return revision;
    }

    @Override
    public void ready(
        Runnable ready)
    {
        final int[] remaining = { entries.size() };

        if (remaining[0] == 0)
        {
            ready.run();
        }

        for (A2aAgentEntry entry : entries.values())
        {
            request(entry, () ->
            {
                if (--remaining[0] == 0)
                {
                    ready.run();
                }
            });
        }
    }

    @Override
    public List<A2aCachedAgent> list(
        long authorization)
    {
        final List<A2aCachedAgent> agents = new ArrayList<>();

        for (A2aAgentEntry entry : entries.values())
        {
            if (entry.card() != null && entry.route.authorized(authorization))
            {
                final var visible = entry.visibleCard(authorization, binding.guard);
                if (visible != null)
                {
                    agents.add(new A2aCachedAgent(entry.agent, visible));
                }
            }
        }

        return agents;
    }

    private void warm(
        Iterator<A2aAgentEntry> pending)
    {
        if (pending.hasNext())
        {
            request(pending.next(), () -> warm(pending));
        }
    }

    private void hydrate(
        A2aAgentEntry entry)
    {
        final Hydration hydration = new Hydration(entry);
        entry.hydration = hydration;
        store.lock(entry.lockKey, leaseTtl, (k, token) -> hydration.onLock(token));
    }

    private void onStoreChanged(
        A2aAgentEntry entry,
        String card)
    {
        if (card != null && adopt(entry, card))
        {
            entry.attemptedAt = clock.millis();

            if (entry.hydration != null && entry.hydration.peer())
            {
                entry.hydration.finish();
            }
        }
    }

    private boolean adopt(
        A2aAgentEntry entry,
        String card)
    {
        final boolean adopted = entry.adopt(card);

        if (adopted)
        {
            entry.retryBackoff = 0L;
            cancelRetry(entry);
            revision++;
        }

        return adopted;
    }

    private long backoff(
        A2aAgentEntry entry)
    {
        entry.retryBackoff = entry.retryBackoff == 0L
            ? leaseRetry.toMillis()
            : Math.min(entry.retryBackoff * 2L, leaseTtl.toMillis());

        return entry.retryBackoff;
    }

    private void scheduleRetry(
        A2aAgentEntry entry)
    {
        cancelRetry(entry);
        entry.retryId = signaler.signalAt(clock.millis() + backoff(entry), 0, id -> onRetry(entry));
    }

    private void cancelRetry(
        A2aAgentEntry entry)
    {
        if (entry.retryId != NO_CANCEL_ID)
        {
            signaler.cancel(entry.retryId);
            entry.retryId = NO_CANCEL_ID;
        }
    }

    private void onRetry(
        A2aAgentEntry entry)
    {
        entry.retryId = NO_CANCEL_ID;

        if (entry.hydration == null && entry.card() == null)
        {
            hydrate(entry);
        }
    }

    private void settle(
        A2aAgentEntry entry)
    {
        final List<Runnable> ready = new ArrayList<>(entry.waiters);
        entry.waiters.clear();
        ready.forEach(Runnable::run);
    }

    private void authorize(
        LongConsumer authorized)
    {
        if (guard == null || authorization != GuardHandler.NOT_AUTHORIZED && guard.expiresAt(authorization) > clock.millis())
        {
            authorized.accept(authorization);
        }
        else if (authorizing != null)
        {
            authorizing.add(authorized);
        }
        else
        {
            deauthorize();

            authorizing = new ArrayList<>();
            authorizing.add(authorized);

            guard.reauthorize(context.supplyTraceId(), binding.id, 0L, credentials, new LongCompletionCallback()
            {
                @Override
                public void completed(
                    long contextId,
                    long result)
                {
                    onAuthorizing(result);
                }

                @Override
                public void failed(
                    long contextId,
                    Throwable error)
                {
                    onAuthorizing(GuardHandler.NOT_AUTHORIZED);
                }
            });
        }
    }

    private void onAuthorizing(
        long result)
    {
        final List<LongConsumer> waiters = authorizing;
        authorizing = null;
        authorization = result;
        waiters.forEach(waiter -> waiter.accept(result));
    }

    private void deauthorize()
    {
        if ((authorization & GuardHandler.MASK_AUTHORIZED) != 0L)
        {
            guard.deauthorize(authorization);
        }

        authorization = GuardHandler.NOT_AUTHORIZED;
    }

    final class Hydration implements A2aCardSink
    {
        private final A2aAgentEntry entry;

        private String token;
        private Runnable abort = () -> {};
        private long leaseId = NO_CANCEL_ID;

        Hydration(
            A2aAgentEntry entry)
        {
            this.entry = entry;
        }

        boolean peer()
        {
            return token == null;
        }

        void onLock(
            String token)
        {
            this.token = token;

            if (token != null)
            {
                leaseId = signaler.signalAt(clock.millis() + leaseTtl.toMillis(), 0, id -> abort.run());
                abort = this::finish;

                if (binding.guarded(entry.agent, A2aOperation.AGENT_CARD_METHOD))
                {
                    authorize(this::onAuthorized);
                }
                else
                {
                    onAuthorized(GuardHandler.NOT_AUTHORIZED);
                }
            }
            else
            {
                store.get(entry.key, this::onPeerValue);
            }
        }

        private void onAuthorized(
            long authorization)
        {
            if (entry.hydration == this)
            {
                abort = hydrater.hydrate(entry, authorization, this);
            }
        }

        private void onPeerRetry()
        {
            leaseId = NO_CANCEL_ID;
            store.lock(entry.lockKey, leaseTtl, (k, token) -> onPeerLock(token));
        }

        private void onPeerLock(
            String token)
        {
            if (entry.hydration == this)
            {
                onLock(token);
            }
            else if (token != null)
            {
                store.unlock(entry.lockKey, token, k -> {});
            }
        }

        @Override
        public void onCard(
            String card)
        {
            if (adopt(entry, card))
            {
                store.put(entry.key, card, STORE_TTL_FOREVER, k -> finish());
            }
            else
            {
                finish();
            }
        }

        @Override
        public void onFailure(
            byte[] resetEx)
        {
            entry.failure = resetEx;
            finish();
        }

        void cancel()
        {
            abort.run();
            signaler.cancel(leaseId);
            leaseId = NO_CANCEL_ID;
            entry.hydration = null;
        }

        void finish()
        {
            if (entry.hydration == this)
            {
                signaler.cancel(leaseId);
                leaseId = NO_CANCEL_ID;
                entry.attemptedAt = clock.millis();
                entry.hydration = null;

                if (token != null)
                {
                    store.unlock(entry.lockKey, token, k -> {});
                }

                if (entry.card() == null)
                {
                    scheduleRetry(entry);
                }

                settle(entry);
            }
        }

        private void onPeerValue(
            String key,
            String card)
        {
            if (card != null && adopt(entry, card))
            {
                finish();
            }
            else
            {
                leaseId = signaler.signalAt(clock.millis() + backoff(entry), 0, id -> onPeerRetry());
            }
        }
    }
}
