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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.function.LongConsumer;

import org.junit.Test;
import org.mockito.ArgumentCaptor;

import io.aklivity.zilla.runtime.engine.budget.BudgetDebitor;
import io.aklivity.zilla.runtime.engine.budget.BudgetFlusher;

public class FacadeBudgetDebitTest
{
    private static final long BUDGET_ID = 7L;
    private static final long WATCHER_ID = 11L;
    private static final long BUDGET_INDEX = 3L;
    private static final long TRACE_ID = 13L;

    @Test
    public void shouldAcquireDebitorSlotOnConstruction()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BUDGET_INDEX);

        new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);

        verify(debitor).acquire(eq(BUDGET_ID), eq(WATCHER_ID), any());
        verifyNoMoreInteractions(debitor);
    }

    @Test
    public void shouldAdaptFlusherToOnResume()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        final ArgumentCaptor<LongConsumer> flusher = ArgumentCaptor.forClass(LongConsumer.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), flusher.capture())).thenReturn(BUDGET_INDEX);

        new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);
        flusher.getValue().accept(TRACE_ID);

        verify(onResume).onResume(TRACE_ID);
        verifyNoMoreInteractions(onResume);
    }

    @Test
    public void shouldClaimWithPaddingFoldedPerFrame()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BUDGET_INDEX);
        when(debitor.claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 108, 1008, 0)).thenReturn(1008);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);
        debit.declare(TRACE_ID, 8, 64);
        final int granted = debit.claim(TRACE_ID, 100, 1000);

        assertEquals(1000, granted);
        verify(debitor).claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 108, 1008, 0);
    }

    @Test
    public void shouldComposeDeclaredMinimumWithClaimMinimum()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BUDGET_INDEX);
        when(debitor.claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 64, 1000, 0)).thenReturn(1000);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);
        debit.declare(TRACE_ID, 0, 64);
        final int granted = debit.claim(TRACE_ID, 16, 1000);

        assertEquals(1000, granted);
        verify(debitor).claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 64, 1000, 0);
    }

    @Test
    public void shouldChargeDeferredBytesWithFirstClaim()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BUDGET_INDEX);
        when(debitor.claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 4008, 4008, 3000)).thenReturn(4008);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);
        debit.declare(TRACE_ID, 8, 0);
        final int granted = debit.claim(TRACE_ID, 100, 1000, 3000);

        assertEquals(1000, granted);
        verify(debitor).claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 4008, 4008, 3000);
    }

    @Test
    public void shouldParkWhenOnlyMinimumPlusDeferredIsAvailable()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BUDGET_INDEX);
        when(debitor.claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 4008, 4008, 3000)).thenReturn(0);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);
        debit.declare(TRACE_ID, 8, 0);
        final int granted = debit.claim(TRACE_ID, 100, 1000, 3000);

        assertEquals(0, granted);
    }

    @Test
    public void shouldChargeEveryCopyOfTheMessageWithFirstClaim()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BUDGET_INDEX);
        when(debitor.claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 2016, 2016, 0)).thenReturn(2016);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);
        debit.declare(TRACE_ID, 8, 0);
        final int granted = debit.claim(TRACE_ID, 100, 1000, 0, 2);

        assertEquals(1000, granted);
    }

    @Test
    public void shouldParkWhenEveryCopyOfTheMessageIsNotAvailable()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BUDGET_INDEX);
        when(debitor.claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 2016, 2016, 0)).thenReturn(0);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);
        debit.declare(TRACE_ID, 8, 0);
        final int granted = debit.claim(TRACE_ID, 100, 1000, 0, 2);

        assertEquals(0, granted);
    }

    @Test
    public void shouldDrawContinuationsOfAMessageWithCopiesFromOneCopyOfDeferredBytes()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BUDGET_INDEX);
        when(debitor.claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 6016, 6016, 2000)).thenReturn(6016);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);
        debit.declare(TRACE_ID, 8, 0);
        final int first = debit.claim(TRACE_ID, 100, 1000, 2000, 2);
        final int second = debit.claim(TRACE_ID, 100, 1000, 1000, 2);
        final int third = debit.claim(TRACE_ID, 100, 1000, 0, 2);

        assertEquals(1000, first);
        assertEquals(1000, second);
        assertEquals(1000, third);
        verify(debitor, times(1)).claim(anyLong(), anyLong(), anyLong(), anyInt(), anyInt(), anyInt());
    }

    @Test
    public void shouldNotClaimContinuationsOfAnEntryAlreadyCharged()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BUDGET_INDEX);
        when(debitor.claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 3008, 3008, 2000)).thenReturn(3008);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);
        debit.declare(TRACE_ID, 8, 0);
        final int first = debit.claim(TRACE_ID, 100, 1000, 2000);
        final int second = debit.claim(TRACE_ID, 100, 1000, 1000);
        final int third = debit.claim(TRACE_ID, 100, 1000, 0);

        assertEquals(1000, first);
        assertEquals(1000, second);
        assertEquals(1000, third);
        verify(debitor, times(1)).claim(anyLong(), anyLong(), anyLong(), anyInt(), anyInt(), anyInt());
    }

    @Test
    public void shouldClaimTheNextEntryAfterTheDeferredBytesAreSent()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BUDGET_INDEX);
        when(debitor.claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 1108, 2008, 1000)).thenReturn(2008);
        when(debitor.claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 108, 508, 0)).thenReturn(508);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);
        debit.declare(TRACE_ID, 8, 0);
        debit.claim(TRACE_ID, 100, 1000, 1000);
        debit.claim(TRACE_ID, 100, 1000, 0);
        final int next = debit.claim(TRACE_ID, 100, 500, 0);

        assertEquals(500, next);
        verify(debitor).claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 108, 508, 0);
    }

    @Test
    public void shouldNotReserveDeferredBytesWhenTheFirstClaimParks()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BUDGET_INDEX);
        when(debitor.claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 4008, 4008, 3000)).thenReturn(0);
        when(debitor.claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 108, 1008, 0)).thenReturn(1008);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);
        debit.declare(TRACE_ID, 8, 0);
        final int parked = debit.claim(TRACE_ID, 100, 1000, 3000);
        final int other = debit.claim(TRACE_ID, 100, 1000, 0);

        assertEquals(0, parked);
        assertEquals(1000, other);
    }

    @Test
    public void shouldClaimFromDebitorWhenMinimumIsZeroAndNothingIsDeferred()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BUDGET_INDEX);
        when(debitor.claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 0, 512, 0)).thenReturn(512);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);
        final int granted = debit.claim(TRACE_ID, 0, 512);

        assertEquals(512, granted);
        verify(debitor).claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 0, 512, 0);
    }

    @Test
    public void shouldReturnZeroWhenClaimParks()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BUDGET_INDEX);
        when(debitor.claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 108, 1008, 0)).thenReturn(0);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);
        debit.declare(TRACE_ID, 8, 0);
        final int granted = debit.claim(TRACE_ID, 100, 1000);

        assertEquals(0, granted);
    }

    @Test
    public void shouldReleaseDebitorSlotOnClose()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BUDGET_INDEX);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);
        debit.close();

        verify(debitor).release(BUDGET_INDEX, WATCHER_ID);
    }

    @Test
    public void shouldReleaseDebitorSlotOnlyOnceWhenClosedRepeatedly()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BUDGET_INDEX);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);
        debit.close();
        debit.close();

        verify(debitor, times(1)).release(BUDGET_INDEX, WATCHER_ID);
    }

    @Test
    public void shouldGrantMaximumWhenBudgetNotYetAcquired()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BudgetDebitor.NO_DEBITOR_INDEX);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);
        final int granted = debit.claim(TRACE_ID, 100, 1000);

        assertEquals(1000, granted);
        verify(debitor, never()).claim(anyLong(), anyLong(), anyLong(), anyInt(), anyInt(), anyInt());
    }

    @Test
    public void shouldReacquireOnClaimWhenBudgetBecomesAvailable()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any()))
            .thenReturn(BudgetDebitor.NO_DEBITOR_INDEX)
            .thenReturn(BUDGET_INDEX);
        when(debitor.claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 100, 1000, 0)).thenReturn(1000);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);
        final int grantedBefore = debit.claim(TRACE_ID, 100, 1000);
        final int grantedAfter = debit.claim(TRACE_ID, 100, 1000);

        assertEquals(1000, grantedBefore);
        assertEquals(1000, grantedAfter);
        verify(debitor, times(2)).acquire(eq(BUDGET_ID), eq(WATCHER_ID), any());
        verify(debitor, times(2)).claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 100, 1000, 0);
    }

    @Test
    public void shouldPassDeferredThrough()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BUDGET_INDEX);
        when(debitor.claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 1064, 1064, 64)).thenReturn(1064);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);
        final int granted = debit.claim(TRACE_ID, 100, 1000, 64);

        assertEquals(1000, granted);
        verify(debitor).claim(TRACE_ID, BUDGET_INDEX, WATCHER_ID, 1064, 1064, 64);
    }

    @Test
    public void shouldNotReleaseWhenNeverAcquired()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BudgetDebitor.NO_DEBITOR_INDEX);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);
        debit.close();

        verify(debitor, never()).release(anyLong(), anyLong());
    }

    @Test
    public void shouldReportAvailableWhenAcquired()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BUDGET_INDEX);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);

        assertTrue(debit.available());
    }

    @Test
    public void shouldReportUnavailableWhenNotAcquired()
    {
        final BudgetDebitor debitor = mock(BudgetDebitor.class);
        final BudgetFlusher onResume = mock(BudgetFlusher.class);
        when(debitor.acquire(eq(BUDGET_ID), eq(WATCHER_ID), any())).thenReturn(BudgetDebitor.NO_DEBITOR_INDEX);

        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, BUDGET_ID, WATCHER_ID, onResume);

        assertFalse(debit.available());
    }
}
