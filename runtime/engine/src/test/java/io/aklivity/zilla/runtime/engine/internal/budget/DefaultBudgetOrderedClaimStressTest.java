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
package io.aklivity.zilla.runtime.engine.internal.budget;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import io.aklivity.zilla.runtime.engine.internal.layouts.BudgetsLayout;

public class DefaultBudgetOrderedClaimStressTest
{
    private static final long BUDGET_ID = 1L;
    private static final int WORKERS = 4;
    private static final int CLAIMANTS_PER_WORKER = 8;
    private static final int CLAIMS_PER_CLAIMANT = 200;
    private static final int CLAIM_BYTES = 64;
    private static final long TOTAL_CREDIT = (long) WORKERS * CLAIMANTS_PER_WORKER * CLAIMS_PER_CLAIMANT * CLAIM_BYTES;

    private BudgetsLayout layout;
    private DefaultBudgetCreditor creditor;

    @Before
    public void init()
    {
        layout = new BudgetsLayout.Builder()
            .owner(true)
            .path(Paths.get("target/zilla-itests/budgets-ordered-stress"))
            .capacity(1024)
            .build();
    }

    @After
    public void close() throws Exception
    {
        creditor.close();
    }

    @Test
    public void shouldServeEveryParkedClaimOldestFirstUnderConcurrentCredit() throws Exception
    {
        final List<Worker> workers = new ArrayList<>();
        creditor = new DefaultBudgetCreditor(0, layout, (traceId, budgetId, watchers) ->
        {
            for (int index = 0; index < WORKERS; index++)
            {
                if ((watchers & (1L << index)) != 0L)
                {
                    workers.get(index).events.add(budgetId);
                }
            }
        });
        final long creditorIndex = creditor.acquire(BUDGET_ID, true);

        final CountDownLatch done = new CountDownLatch(WORKERS * CLAIMANTS_PER_WORKER);
        final AtomicReference<Throwable> failure = new AtomicReference<>();
        for (int index = 0; index < WORKERS; index++)
        {
            workers.add(new Worker(index, done, failure));
        }
        final List<Thread> threads = new ArrayList<>();
        for (Worker worker : workers)
        {
            final Thread thread = new Thread(worker, "worker-" + worker.index);
            threads.add(thread);
            thread.start();
        }

        long credited = 0L;
        while (credited < TOTAL_CREDIT && failure.get() == null)
        {
            final long credit = Math.min(TOTAL_CREDIT - credited,
                CLAIM_BYTES * ThreadLocalRandom.current().nextInt(1, 4));
            creditor.credit(0L, creditorIndex, credit);
            credited += credit;
            Thread.onSpinWait();
        }

        final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30L);
        while (done.getCount() > 0L && failure.get() == null && System.nanoTime() < deadline)
        {
            Thread.sleep(1L);
        }
        final boolean completed = done.getCount() == 0L;
        workers.forEach(w -> w.running = false);
        for (Thread thread : threads)
        {
            thread.join();
        }

        assertNull(failure.get());
        assertTrue("claims were not all served", completed);
        assertEquals(0L, creditorRemaining(creditorIndex));
    }

    private long creditorRemaining(
        long creditorIndex)
    {
        return creditor.credit(0L, creditorIndex, 0L);
    }

    private final class Worker implements Runnable
    {
        private final int index;
        private final CountDownLatch done;
        private final AtomicReference<Throwable> failure;
        private final Queue<Long> events = new ConcurrentLinkedQueue<>();
        private final List<Claimant> parked = new ArrayList<>();
        private final DefaultBudgetDebitor debitor;
        private final long debitorIndex;
        private final Claimant[] claimants = new Claimant[CLAIMANTS_PER_WORKER];

        private volatile boolean running = true;
        private int remainingClaimants = CLAIMANTS_PER_WORKER;

        private Worker(
            int index,
            CountDownLatch done,
            AtomicReference<Throwable> failure)
        {
            this.index = index;
            this.done = done;
            this.failure = failure;
            this.debitor = new DefaultBudgetDebitor(index, 0, layout,
                (traceId, budgetId, watchers) -> events.add(budgetId));

            long acquired = 0L;
            for (int at = 0; at < CLAIMANTS_PER_WORKER; at++)
            {
                final Claimant claimant = new Claimant(index * 100L + at + 1L);
                claimants[at] = claimant;
                acquired = debitor.acquire(BUDGET_ID, claimant.watcherId, traceId -> claim(claimant));
            }
            this.debitorIndex = acquired;
        }

        @Override
        public void run()
        {
            try
            {
                for (Claimant claimant : claimants)
                {
                    claim(claimant);
                }

                while (running && remainingClaimants > 0)
                {
                    final Long budgetId = events.poll();
                    if (budgetId != null)
                    {
                        debitor.flush(0L, budgetId);
                    }
                    else
                    {
                        Thread.onSpinWait();
                    }
                }
            }
            catch (Throwable ex)
            {
                failure.compareAndSet(null, ex);
                while (remainingClaimants-- > 0)
                {
                    done.countDown();
                }
            }
        }

        private void claim(
            Claimant claimant)
        {
            while (claimant.remaining > 0)
            {
                final int claimed = debitor.claim(0L, debitorIndex, claimant.watcherId, CLAIM_BYTES, CLAIM_BYTES, 0);

                if (claimed == 0)
                {
                    if (!parked.contains(claimant))
                    {
                        parked.add(claimant);
                    }
                    break;
                }

                assertEquals(CLAIM_BYTES, claimed);
                final int at = parked.indexOf(claimant);
                if (at != -1)
                {
                    assertEquals("claim served ahead of an older parked claim", 0, at);
                    parked.remove(0);
                }
                else
                {
                    assertTrue("claim served ahead of parked claims", parked.isEmpty());
                }

                claimant.remaining--;
                if (claimant.remaining == 0)
                {
                    remainingClaimants--;
                    done.countDown();
                }
            }
        }
    }

    private static final class Claimant
    {
        private final long watcherId;
        private int remaining = CLAIMS_PER_CLAIMANT;

        private Claimant(
            long watcherId)
        {
            this.watcherId = watcherId;
        }
    }
}
