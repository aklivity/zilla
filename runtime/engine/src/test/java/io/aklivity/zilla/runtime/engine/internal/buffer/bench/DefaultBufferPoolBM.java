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
package io.aklivity.zilla.runtime.engine.internal.buffer.bench;

import static java.util.concurrent.TimeUnit.NANOSECONDS;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import io.aklivity.zilla.runtime.engine.internal.buffer.DefaultBufferPool;

@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(NANOSECONDS)
@Fork(value = 1, jvmArgsAppend = "--add-opens=java.base/jdk.internal.misc=ALL-UNNAMED")
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
public class DefaultBufferPoolBM
{
    private static final int SLOT_CAPACITY = 256;
    private static final int SLOT_COUNT = 4096;

    @Param({"0", "50", "90"})
    public int occupancyPercent;

    private DefaultBufferPool pool;
    private long streamId;

    @Setup
    public void init()
    {
        pool = new DefaultBufferPool(SLOT_CAPACITY * SLOT_COUNT, SLOT_CAPACITY);

        final int occupied = SLOT_COUNT * occupancyPercent / 100;
        for (int index = 0; index < occupied; index++)
        {
            pool.acquire(index * 7919L);
        }
    }

    @Benchmark
    public int acquireRelease()
    {
        final int slot = pool.acquire(streamId++);
        pool.release(slot);
        return slot;
    }
}
