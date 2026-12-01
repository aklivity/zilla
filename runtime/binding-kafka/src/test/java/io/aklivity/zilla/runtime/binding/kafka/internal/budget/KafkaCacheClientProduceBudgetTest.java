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
package io.aklivity.zilla.runtime.binding.kafka.internal.budget;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.Test;

import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheProduceLog;
import io.aklivity.zilla.runtime.engine.budget.BudgetCreditor;

public final class KafkaCacheClientProduceBudgetTest
{
    private static final long BUDGET_ID = 1L;
    private static final long CAPACITY = 1200L;

    private final BudgetCreditor creditor = mock(BudgetCreditor.class);

    @Test
    public void shouldShareCapacityOfOneLogWhenNoLogHoldsStagedBytes()
    {
        final KafkaCacheClientProduceBudget budget = newBudget();
        budget.register(log(0L));

        assertEquals(CAPACITY, budget.share());
    }

    @Test
    public void shouldDivideCapacityAmongLogsHoldingStagedBytes()
    {
        final KafkaCacheClientProduceBudget budget = newBudget();
        budget.register(log(100L));
        budget.register(log(300L));
        budget.register(log(0L));

        assertEquals(CAPACITY / 2, budget.share());
    }

    @Test
    public void shouldNotDivideCapacityAmongUnregisteredLogs()
    {
        final KafkaCacheClientProduceBudget budget = newBudget();
        final KafkaCacheProduceLog stalled = log(500L);
        budget.register(stalled);
        budget.register(log(100L));
        budget.unregister(stalled);

        assertEquals(CAPACITY, budget.share());
    }

    private KafkaCacheClientProduceBudget newBudget()
    {
        when(creditor.acquire(BUDGET_ID)).thenReturn(7L);
        when(creditor.credit(anyLong(), anyLong(), anyLong())).thenReturn(CAPACITY);
        return new KafkaCacheClientProduceBudget(creditor, BUDGET_ID, CAPACITY);
    }

    private static KafkaCacheProduceLog log(
        long stagedBytes)
    {
        return () -> stagedBytes;
    }
}
