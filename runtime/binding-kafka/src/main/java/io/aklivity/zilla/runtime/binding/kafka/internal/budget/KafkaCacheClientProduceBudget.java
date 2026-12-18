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

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import org.agrona.collections.IntArrayList;

import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheProduceIdleHead;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheProduceLog;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheProduceReclaim;
import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheSegment;
import io.aklivity.zilla.runtime.engine.budget.BudgetCreditor;

public final class KafkaCacheClientProduceBudget implements KafkaCacheProduceReclaim
{
    private final BudgetCreditor creditor;
    private final long budgetId;
    private final long budgetIndex;
    private final List<KafkaCacheSegment> reclaimedSegments;
    private final IntArrayList reclaimedBytes;
    private final Set<KafkaCacheProduceIdleHead> idleHeads;
    private final Set<KafkaCacheProduceLog> holders;
    private final long capacity;
    private final Consumer<Runnable> dispatch;

    public KafkaCacheClientProduceBudget(
        BudgetCreditor creditor,
        long budgetId,
        long capacity,
        Consumer<Runnable> dispatch)
    {
        this.creditor = creditor;
        this.dispatch = dispatch;
        this.budgetId = budgetId;
        this.budgetIndex = creditor.acquire(budgetId);
        this.reclaimedSegments = new ArrayList<>();
        this.reclaimedBytes = new IntArrayList();
        this.idleHeads = new LinkedHashSet<>();
        this.holders = new LinkedHashSet<>();
        this.capacity = capacity;

        creditor.credit(0L, budgetIndex, capacity);
    }

    public long budgetId()
    {
        return budgetId;
    }

    public long capacity()
    {
        return capacity;
    }

    public void credit(
        long traceId,
        int bytes)
    {
        creditReclaimed(traceId);

        creditor.credit(traceId, budgetIndex, bytes);
    }

    public void releaseIdleHeads(
        long bytesMin)
    {
        creditReclaimed(0L);

        final Iterator<KafkaCacheProduceIdleHead> candidates = idleHeads.iterator();
        while (creditor.credit(0L, budgetIndex, 0L) < bytesMin && candidates.hasNext())
        {
            if (candidates.next().releaseIdleHead())
            {
                candidates.remove();
                creditReclaimed(0L);
            }
        }
    }

    public void register(
        KafkaCacheProduceLog log)
    {
        refresh(log);
    }

    public void unregister(
        KafkaCacheProduceLog log)
    {
        holders.remove(log);
    }

    public void refresh(
        KafkaCacheProduceLog log)
    {
        if (log.stagedBytes() > 0L)
        {
            holders.add(log);
        }
        else
        {
            holders.remove(log);
        }
    }

    public long share()
    {
        return capacity / Math.max(holders.size(), 1);
    }

    public void markIdle(
        KafkaCacheProduceIdleHead head)
    {
        idleHeads.add(head);
    }

    public void markBusy(
        KafkaCacheProduceIdleHead head)
    {
        idleHeads.remove(head);
    }

    @Override
    public void reclaim(
        KafkaCacheSegment segment,
        int bytes)
    {
        reclaimedSegments.add(segment);
        reclaimedBytes.addInt(bytes);

        segment.whenClosed(() -> dispatch.accept(() -> creditReclaimed(0L)));

        creditReclaimed(0L);
    }

    public void close()
    {
        idleHeads.clear();
        holders.clear();
        reclaimedSegments.clear();
        reclaimedBytes.clear();

        creditor.release(budgetIndex);
    }

    private void creditReclaimed(
        long traceId)
    {
        for (int index = reclaimedSegments.size() - 1; index >= 0; index--)
        {
            if (reclaimedSegments.get(index).closed())
            {
                creditor.credit(traceId, budgetIndex, reclaimedBytes.getInt(index));
                reclaimedSegments.remove(index);
                reclaimedBytes.removeAt(index);
            }
        }
    }
}
