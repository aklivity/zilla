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
package io.aklivity.zilla.build.maven.plugins.flyweight.internal.bench;

import static java.nio.ByteBuffer.allocateDirect;
import static java.util.concurrent.TimeUnit.SECONDS;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.CompilerControl;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OperationsPerInvocation;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;
import org.openjdk.jmh.infra.Blackhole;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.RunnerException;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.Varint32FW;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * Walks a run of back-to-back varint32 values, the way a handler steps over encoded sizes and identifiers, with the
 * buffer flavor and the segment flavor of the same generated type. One group only steps over the values and the other
 * also decodes each one.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(3)
@Warmup(iterations = 5, time = 1, timeUnit = SECONDS)
@Measurement(iterations = 3, time = 3, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class VarintFieldsBM
{
    private static final int VALUES = 1024;

    private UnsafeBufferEx buffer;
    private int capacity;
    private long decoded;

    private final Varint32FW varintBuffer = new Varint32FW();
    private final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Varint32FW varintSegment =
        new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Varint32FW();

    @Setup
    public void init()
    {
        buffer = new UnsafeBufferEx(allocateDirect(VALUES * 5 + 64), 16, VALUES * 5);

        final Varint32FW.Builder builder = new Varint32FW.Builder();
        int offset = 0;

        for (int index = 0; index < VALUES; index++)
        {
            final int magnitude = index % 4 == 0 ? 1 << 20 : index % 4 == 1 ? 300 : 7;

            builder.wrap(buffer, offset, buffer.capacity()).set(index % 2 == 0 ? magnitude : -magnitude);
            offset = builder.build().limit();
        }

        capacity = offset;
    }

    @Benchmark
    @OperationsPerInvocation(VALUES)
    public void stepWithBufferFlavor(
        Blackhole blackhole)
    {
        int offset = 0;

        for (int index = 0; index < VALUES; index++)
        {
            offset = walk(varintBuffer, offset);
        }

        blackhole.consume(offset);
    }

    @Benchmark
    @OperationsPerInvocation(VALUES)
    public void stepWithSegmentFlavor(
        Blackhole blackhole)
    {
        int offset = 0;

        for (int index = 0; index < VALUES; index++)
        {
            offset = walk(varintSegment, offset);
        }

        blackhole.consume(offset);
    }

    @Benchmark
    @OperationsPerInvocation(VALUES)
    public void decodeWithBufferFlavor(
        Blackhole blackhole)
    {
        int offset = 0;

        for (int index = 0; index < VALUES; index++)
        {
            offset = inspect(varintBuffer, offset);
        }

        blackhole.consume(offset + decoded);
    }

    @Benchmark
    @OperationsPerInvocation(VALUES)
    public void decodeWithSegmentFlavor(
        Blackhole blackhole)
    {
        int offset = 0;

        for (int index = 0; index < VALUES; index++)
        {
            offset = inspect(varintSegment, offset);
        }

        blackhole.consume(offset + decoded);
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private int walk(
        Varint32FW varint,
        int offset)
    {
        return varint.wrap(buffer, offset, capacity).limit();
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private int walk(
        io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Varint32FW varint,
        int offset)
    {
        return varint.wrap(buffer, offset, capacity).limit();
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private int inspect(
        Varint32FW varint,
        int offset)
    {
        varint.wrap(buffer, offset, capacity);

        decoded += varint.value();

        return varint.limit();
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private int inspect(
        io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Varint32FW varint,
        int offset)
    {
        varint.wrap(buffer, offset, capacity);

        decoded += varint.value();

        return varint.limit();
    }

    public static void main(
        String[] args) throws RunnerException
    {
        final Options opt = new OptionsBuilder()
                .include(VarintFieldsBM.class.getSimpleName())
                .build();

        new Runner(opt).run();
    }
}
