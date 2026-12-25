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

import static io.aklivity.zilla.runtime.engine.budget.BudgetDebitor.NO_DEBITOR_INDEX;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import io.aklivity.zilla.runtime.engine.internal.layouts.BudgetsLayout;

public class DefaultBudgetOrderedClaimTest
{
    private static final long BUDGET_ID = 1L;
    private static final long TRACE_ID = 3L;
    private static final int OWNER_INDEX = 0;

    private final List<Long> flushed = new ArrayList<>();
    private final List<Long> resumedWatchers = new ArrayList<>();

    private BudgetsLayout layout;
    private DefaultBudgetCreditor creditor;
    private long creditorIndex;

    @Before
    public void init()
    {
        layout = new BudgetsLayout.Builder()
            .owner(true)
            .path(Paths.get("target/zilla-itests/budgets-ordered"))
            .capacity(1024)
            .build();
        creditor = new DefaultBudgetCreditor(OWNER_INDEX, layout, (traceId, budgetId, watchers) -> {});
    }

    @After
    public void close() throws Exception
    {
        creditor.close();
    }

    @Test
    public void shouldClaimWhenNobodyIsParked()
    {
        acquireBudget(true, 256L);
        final DefaultBudgetDebitor debitor = newDebitor(1);
        final long debitorIndex = acquire(debitor, 2L);

        final int claimed = debitor.claim(TRACE_ID, debitorIndex, 2L, 128, 128, 0);

        assertEquals(128, claimed);
        assertEquals(128L, debitor.available(debitorIndex));
        assertEquals(0L, debitor.watchers(debitorIndex));
    }

    @Test
    public void shouldRefuseSmallerClaimBehindParkedLargerClaim()
    {
        acquireBudget(true, 256L);
        final DefaultBudgetDebitor debitor = newDebitor(1);
        final long debitorIndex = acquire(debitor, 2L);
        acquire(debitor, 3L);

        final int larger = debitor.claim(TRACE_ID, debitorIndex, 2L, 512, 1024, 0);
        final int smaller = debitor.claim(TRACE_ID, debitorIndex, 3L, 128, 128, 0);

        assertEquals(0, larger);
        assertEquals(0, smaller);
        assertEquals(256L, debitor.available(debitorIndex));
        assertEquals(1L << 1, debitor.watchers(debitorIndex));
    }

    @Test
    public void shouldFlushOnlyTheOldestParkedClaim()
    {
        acquireBudget(true, 256L);
        final DefaultBudgetDebitor debitor = newDebitor(1);
        final long debitorIndex = acquire(debitor, 7L);
        acquire(debitor, 5L);
        acquire(debitor, 9L);

        debitor.claim(TRACE_ID, debitorIndex, 7L, 512, 1024, 0);
        debitor.claim(TRACE_ID, debitorIndex, 5L, 512, 1024, 0);
        debitor.claim(TRACE_ID, debitorIndex, 9L, 512, 1024, 0);

        debitor.flush(TRACE_ID, BUDGET_ID);

        assertEquals(List.of(7L), flushed);
    }

    @Test
    public void shouldParkClaimOnceWhenRefusedRepeatedly()
    {
        acquireBudget(true, 256L);
        final DefaultBudgetDebitor debitor = newDebitor(1);
        final long debitorIndex = acquire(debitor, 2L);
        acquire(debitor, 3L);

        debitor.claim(TRACE_ID, debitorIndex, 2L, 512, 1024, 0);
        debitor.claim(TRACE_ID, debitorIndex, 3L, 128, 128, 0);
        debitor.claim(TRACE_ID, debitorIndex, 3L, 128, 128, 0);

        creditor.credit(TRACE_ID, creditorIndex, 1024L);
        debitor.flush(TRACE_ID, BUDGET_ID);
        final int first = debitor.claim(TRACE_ID, debitorIndex, 2L, 512, 1024, 0);
        debitor.flush(TRACE_ID, BUDGET_ID);
        final int second = debitor.claim(TRACE_ID, debitorIndex, 3L, 128, 128, 0);

        assertEquals(1024, first);
        assertEquals(128, second);
        assertEquals(List.of(2L, 3L), flushed);
    }

    @Test
    public void shouldResumeParkedClaimsOldestFirstWhateverTheirIds()
    {
        acquireBudget(true, 0L);
        final DefaultBudgetDebitor debitor = newDebitor(1);
        final long debitorIndex = acquire(debitor, 7L);
        acquire(debitor, 5L);
        acquire(debitor, 9L);

        debitor.claim(TRACE_ID, debitorIndex, 7L, 100, 100, 0);
        debitor.claim(TRACE_ID, debitorIndex, 5L, 100, 100, 0);
        debitor.claim(TRACE_ID, debitorIndex, 9L, 100, 100, 0);

        final List<Long> served = new ArrayList<>();
        creditor.credit(TRACE_ID, creditorIndex, 1000L);
        for (int round = 0; round < 3; round++)
        {
            flushed.clear();
            debitor.flush(TRACE_ID, BUDGET_ID);
            final long watcherId = flushed.get(0);
            assertEquals(100, debitor.claim(TRACE_ID, debitorIndex, watcherId, 100, 100, 0));
            served.add(watcherId);
        }

        assertEquals(List.of(7L, 5L, 9L), served);
        assertEquals(0L, debitor.watchers(debitorIndex));
    }

    @Test
    public void shouldAskToResumeNextParkedClaimWhenOldestIsServedAndCapacityRemains()
    {
        acquireBudget(true, 0L);
        final DefaultBudgetDebitor debitor = newDebitor(1);
        final long debitorIndex = acquire(debitor, 2L);
        acquire(debitor, 3L);

        debitor.claim(TRACE_ID, debitorIndex, 2L, 100, 100, 0);
        debitor.claim(TRACE_ID, debitorIndex, 3L, 100, 100, 0);
        creditor.credit(TRACE_ID, creditorIndex, 300L);
        resumedWatchers.clear();

        debitor.claim(TRACE_ID, debitorIndex, 2L, 100, 100, 0);

        assertEquals(List.of(1L << 1), resumedWatchers);
    }

    @Test
    public void shouldNotAskToResumeWhenNoCapacityRemains()
    {
        acquireBudget(true, 0L);
        final DefaultBudgetDebitor debitor = newDebitor(1);
        final long debitorIndex = acquire(debitor, 2L);
        acquire(debitor, 3L);

        debitor.claim(TRACE_ID, debitorIndex, 2L, 100, 100, 0);
        debitor.claim(TRACE_ID, debitorIndex, 3L, 100, 100, 0);
        creditor.credit(TRACE_ID, creditorIndex, 100L);
        resumedWatchers.clear();

        debitor.claim(TRACE_ID, debitorIndex, 2L, 100, 100, 0);

        assertTrue(resumedWatchers.isEmpty());
    }

    @Test
    public void shouldAdmitNextClaimWhenOldestParkedClaimIsReleased()
    {
        acquireBudget(true, 256L);
        final DefaultBudgetDebitor debitor = newDebitor(1);
        final long debitorIndex = acquire(debitor, 2L);
        acquire(debitor, 3L);

        debitor.claim(TRACE_ID, debitorIndex, 2L, 512, 1024, 0);
        final int refused = debitor.claim(TRACE_ID, debitorIndex, 3L, 128, 128, 0);

        debitor.release(debitorIndex, 2L);
        final int admitted = debitor.claim(TRACE_ID, debitorIndex, 3L, 128, 128, 0);

        assertEquals(0, refused);
        assertEquals(128, admitted);
        assertEquals(0L, debitor.watchers(debitorIndex));
    }

    @Test
    public void shouldKeepWorkersIndependent()
    {
        acquireBudget(true, 256L);
        final DefaultBudgetDebitor parkedWorker = newDebitor(1);
        final DefaultBudgetDebitor otherWorker = newDebitor(2);
        final long parkedIndex = acquire(parkedWorker, 2L);
        final long otherIndex = acquire(otherWorker, 3L);

        parkedWorker.claim(TRACE_ID, parkedIndex, 2L, 512, 1024, 0);
        final int claimed = otherWorker.claim(TRACE_ID, otherIndex, 3L, 128, 128, 0);

        assertEquals(128, claimed);
    }

    @Test
    public void shouldNotOrderClaimsOfBudgetAcquiredUnordered()
    {
        acquireBudget(false, 256L);
        final DefaultBudgetDebitor debitor = newDebitor(1);
        final long debitorIndex = acquire(debitor, 2L);
        acquire(debitor, 3L);

        final int larger = debitor.claim(TRACE_ID, debitorIndex, 2L, 512, 1024, 0);
        final int smaller = debitor.claim(TRACE_ID, debitorIndex, 3L, 128, 128, 0);

        assertEquals(0, larger);
        assertEquals(128, smaller);
    }

    @Test
    public void shouldAcquireOrderedBudgetThenReleaseAndReacquireUnordered()
    {
        acquireBudget(true, 256L);
        final DefaultBudgetDebitor debitor = newDebitor(1);
        final long orderedIndex = acquire(debitor, 2L);
        debitor.release(orderedIndex, 2L);
        creditor.release(creditorIndex);

        creditorIndex = creditor.acquire(BUDGET_ID);
        creditor.credit(TRACE_ID, creditorIndex, 256L);
        final long debitorIndex = acquire(debitor, 2L);
        acquire(debitor, 3L);
        debitor.claim(TRACE_ID, debitorIndex, 2L, 512, 1024, 0);
        final int smaller = debitor.claim(TRACE_ID, debitorIndex, 3L, 128, 128, 0);

        assertNotEquals(NO_DEBITOR_INDEX, debitorIndex);
        assertEquals(128, smaller);
    }

    private void acquireBudget(
        boolean ordered,
        long credit)
    {
        creditorIndex = creditor.acquire(BUDGET_ID, ordered);
        creditor.credit(TRACE_ID, creditorIndex, credit);
    }

    private DefaultBudgetDebitor newDebitor(
        int workerIndex)
    {
        return new DefaultBudgetDebitor(workerIndex, OWNER_INDEX, layout,
            (traceId, budgetId, watchers) -> resumedWatchers.add(watchers));
    }

    private long acquire(
        DefaultBudgetDebitor debitor,
        long watcherId)
    {
        return debitor.acquire(BUDGET_ID, watcherId, traceId -> flushed.add(watcherId));
    }
}
