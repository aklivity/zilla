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
package io.aklivity.zilla.runtime.common.agrona.concurrent.bench;

import static java.nio.ByteBuffer.allocateDirect;
import static java.nio.ByteOrder.nativeOrder;
import static java.util.concurrent.TimeUnit.NANOSECONDS;

import java.util.Random;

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
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.RunnerException;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;

import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.SafeBuffer;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * Measures writing a number into a buffer as ASCII digits, over values of every length from one digit to the
 * longest the type holds, so the cost is the cost of the conversion and not of one length. Under {@code -prof gc}
 * each reports the allocation made to write a number as {@code gc.alloc.rate.norm}, which is zero when the digits
 * are written straight into the buffer.
 */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@Fork(3)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 5, time = 1)
@OutputTimeUnit(NANOSECONDS)
public class AsciiNumberBM
{
    private static final int VALUES = 256;

    private final int[] ints = new int[VALUES];
    private final long[] longs = new long[VALUES];

    private MutableDirectBufferEx buffer;
    private int next;

    @Param({"unsafe", "safe", "native"})
    private String impl;

    @Setup
    public void init()
    {
        final Random random = new Random(7L);

        for (int i = 0; i < VALUES; i++)
        {
            ints[i] = random.nextInt() >> random.nextInt(32);
            longs[i] = random.nextLong() >> random.nextInt(64);
        }

        this.buffer = switch (impl)
        {
        case "safe" -> new SafeBuffer(allocateDirect(64).order(nativeOrder()));
        case "native" -> new UnsafeBufferEx(allocateDirect(64).order(nativeOrder())).asNative();
        default -> new UnsafeBufferEx(allocateDirect(64).order(nativeOrder()));
        };
    }

    @Benchmark
    public int putInt()
    {
        return buffer.putIntAscii(0, ints[next++ & VALUES - 1]);
    }

    @Benchmark
    public int putNaturalInt()
    {
        return buffer.putNaturalIntAscii(0, ints[next++ & VALUES - 1]);
    }

    @Benchmark
    public int putLong()
    {
        return buffer.putLongAscii(0, longs[next++ & VALUES - 1]);
    }

    @Benchmark
    public int putNaturalLong()
    {
        return buffer.putNaturalLongAscii(0, longs[next++ & VALUES - 1]);
    }

    public static void main(
        String[] args) throws RunnerException
    {
        Options opt = new OptionsBuilder()
            .include(AsciiNumberBM.class.getSimpleName())
            .addProfiler("gc")
            .forks(1)
            .build();

        new Runner(opt).run();
    }
}
