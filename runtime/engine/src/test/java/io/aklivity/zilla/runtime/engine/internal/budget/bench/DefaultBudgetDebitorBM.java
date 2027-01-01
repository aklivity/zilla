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
package io.aklivity.zilla.runtime.engine.internal.budget.bench;

import static java.util.concurrent.TimeUnit.MICROSECONDS;

import java.nio.file.Paths;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongConsumer;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.Threads;
import org.openjdk.jmh.annotations.Warmup;

import io.aklivity.zilla.runtime.engine.internal.budget.DefaultBudgetCreditor;
import io.aklivity.zilla.runtime.engine.internal.budget.DefaultBudgetDebitor;
import io.aklivity.zilla.runtime.engine.internal.layouts.BudgetsLayout;

@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(MICROSECONDS)
@Fork(value = 1, jvmArgsAppend = "--add-opens=java.base/jdk.internal.misc=ALL-UNNAMED")
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
public class DefaultBudgetDebitorBM
{
    private static final long BUDGET_ID = 1L;
    private static final int OWNER_INDEX = 0;
    private static final int PARKER_WATCHER_INDEX = 63;
    private static final long PARKER_WATCHER_ID = 0x7000L;
    private static final long CAPACITY = 1L << 30;
    private static final int CLAIM_MINIMUM = 1;
    private static final int CLAIM_MAXIMUM = 64;
    private static final LongConsumer NO_FLUSH = traceId -> {};

    @Param({"0", "1", "8"})
    public int parked;

    @Param({"false", "true"})
    public boolean ordered;

    private final AtomicInteger workers = new AtomicInteger();

    private BudgetsLayout layout;
    private DefaultBudgetCreditor creditor;
    private DefaultBudgetDebitor parker;
    private long creditorIndex;

    @Setup(Level.Trial)
    public void init()
    {
        layout = new BudgetsLayout.Builder()
            .owner(true)
            .path(Paths.get("target/zilla-benchmarks/budgets" + System.nanoTime()))
            .capacity(1024)
            .build();

        creditor = new DefaultBudgetCreditor(OWNER_INDEX, layout, (traceId, budgetId, watchers) -> {});
        creditorIndex = creditor.acquire(BUDGET_ID, ordered);
        creditor.credit(0L, creditorIndex, CAPACITY);

        parker = new DefaultBudgetDebitor(PARKER_WATCHER_INDEX, OWNER_INDEX, layout);
        final long parkerIndex = parker.acquire(BUDGET_ID, PARKER_WATCHER_ID, NO_FLUSH);
        for (int parkedAt = 0; parkedAt < parked; parkedAt++)
        {
            final long watcherId = PARKER_WATCHER_ID + parkedAt;
            if (parkedAt > 0)
            {
                parker.acquire(BUDGET_ID, watcherId, NO_FLUSH);
            }
            parker.claim(0L, parkerIndex, watcherId, Integer.MAX_VALUE, Integer.MAX_VALUE, 0);
        }
    }

    @TearDown(Level.Trial)
    public void destroy() throws Exception
    {
        parker.close();
        creditor.close();
    }

    @State(Scope.Thread)
    public static class Worker
    {
        private DefaultBudgetDebitor debitor;
        private long debitorIndex;
        private long watcherId;

        @Setup(Level.Trial)
        public void init(
            DefaultBudgetDebitorBM bench)
        {
            final int workerIndex = bench.workers.getAndIncrement();
            watcherId = 0x1000L + workerIndex;
            debitor = new DefaultBudgetDebitor(workerIndex, OWNER_INDEX, bench.layout);
            debitorIndex = debitor.acquire(BUDGET_ID, watcherId, NO_FLUSH);
        }
    }

    @Benchmark
    @Threads(1)
    public int claimThenCreditOneWorker(
        Worker worker)
    {
        return claimThenCredit(worker);
    }

    @Benchmark
    @Threads(4)
    public int claimThenCreditFourWorkers(
        Worker worker)
    {
        return claimThenCredit(worker);
    }

    @Benchmark
    @Threads(16)
    public int claimThenCreditSixteenWorkers(
        Worker worker)
    {
        return claimThenCredit(worker);
    }

    @Benchmark
    @Threads(1)
    public long credit()
    {
        return creditor.credit(0L, creditorIndex, 0L);
    }

    private int claimThenCredit(
        Worker worker)
    {
        final int claimed = worker.debitor.claim(0L, worker.debitorIndex, worker.watcherId,
            CLAIM_MINIMUM, CLAIM_MAXIMUM, 0);
        creditor.credit(0L, creditorIndex, claimed);
        return claimed;
    }
}
