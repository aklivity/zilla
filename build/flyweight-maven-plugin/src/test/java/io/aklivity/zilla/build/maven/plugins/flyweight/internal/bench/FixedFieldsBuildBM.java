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

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.fixed.FixedNativeFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.fixed.FixedWithOctetsFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * Builds fixed-size struct fields with the buffer flavor and with the segment flavor of the same generated types, into
 * a ring of frames in one kind of buffer, so each benchmark sees a single, unpolluted buffer type at the builder call
 * sites. Each frame is built behind a call the JIT cannot fold into the benchmark loop.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(3)
@Warmup(iterations = 5, time = 1, timeUnit = SECONDS)
@Measurement(iterations = 3, time = 3, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class FixedFieldsBuildBM
{
    private static final int FRAMES = 1024;
    private static final int FRAME_SIZE = 128;

    private UnsafeBufferEx buffer;
    private UnsafeBufferEx values;

    private final FixedNativeFW.Builder fixedBuffer = new FixedNativeFW.Builder();
    private final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedNativeFW.Builder
        fixedSegment =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedNativeFW.Builder();

    private final FixedWithOctetsFW.Builder frameBuffer = new FixedWithOctetsFW.Builder();
    private final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedWithOctetsFW.Builder
        frameSegment =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedWithOctetsFW.Builder();

    @Setup
    public void init()
    {
        buffer = new UnsafeBufferEx(allocateDirect(FRAMES * FRAME_SIZE + 64), 16, FRAMES * FRAME_SIZE);
        values = new UnsafeBufferEx(new byte[128]);
    }

    @Benchmark
    @OperationsPerInvocation(FRAMES)
    public void buildFixedWithBufferFlavor(
        Blackhole blackhole)
    {
        for (int index = 0; index < FRAMES; index++)
        {
            blackhole.consume(buildFixed(fixedBuffer, index));
        }
    }

    @Benchmark
    @OperationsPerInvocation(FRAMES)
    public void buildFixedWithSegmentFlavor(
        Blackhole blackhole)
    {
        for (int index = 0; index < FRAMES; index++)
        {
            blackhole.consume(buildFixed(fixedSegment, index));
        }
    }

    @Benchmark
    @OperationsPerInvocation(FRAMES)
    public void buildFrameWithBufferFlavor(
        Blackhole blackhole)
    {
        for (int index = 0; index < FRAMES; index++)
        {
            blackhole.consume(buildFrame(frameBuffer, index));
        }
    }

    @Benchmark
    @OperationsPerInvocation(FRAMES)
    public void buildFrameWithSegmentFlavor(
        Blackhole blackhole)
    {
        for (int index = 0; index < FRAMES; index++)
        {
            blackhole.consume(buildFrame(frameSegment, index));
        }
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private int buildFixed(
        FixedNativeFW.Builder builder,
        int index)
    {
        final int offset = index * FRAME_SIZE;

        return builder.wrap(buffer, offset, offset + FRAME_SIZE)
            .signed8((byte) index)
            .unsigned8(index & 0xff)
            .signed16((short) (index * 3))
            .unsigned16((index * 7) & 0xffff)
            .signed24(-index)
            .unsigned24(index * 11)
            .signed32(index * 13)
            .unsigned32(index * 17L)
            .signed64(-index * 19L)
            .unsigned64(index * 23L)
            .build()
            .limit();
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private int buildFixed(
        io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedNativeFW.Builder builder,
        int index)
    {
        final int offset = index * FRAME_SIZE;

        return builder.wrap(buffer, offset, offset + FRAME_SIZE)
            .signed8((byte) index)
            .unsigned8(index & 0xff)
            .signed16((short) (index * 3))
            .unsigned16((index * 7) & 0xffff)
            .signed24(-index)
            .unsigned24(index * 11)
            .signed32(index * 13)
            .unsigned32(index * 17L)
            .signed64(-index * 19L)
            .unsigned64(index * 23L)
            .build()
            .limit();
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private int buildFrame(
        FixedWithOctetsFW.Builder builder,
        int index)
    {
        final int offset = index * FRAME_SIZE;

        return builder.wrap(buffer, offset, offset + FRAME_SIZE)
            .streamId(index)
            .kind((short) index)
            .payload(values, 0, 48)
            .extension(values, 48, 24)
            .build()
            .limit();
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private int buildFrame(
        io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedWithOctetsFW.Builder builder,
        int index)
    {
        final int offset = index * FRAME_SIZE;

        return builder.wrap(buffer, offset, offset + FRAME_SIZE)
            .streamId(index)
            .kind((short) index)
            .payload(values, 0, 48)
            .extension(values, 48, 24)
            .build()
            .limit();
    }

    public static void main(
        String[] args) throws RunnerException
    {
        final Options opt = new OptionsBuilder()
                .include(FixedFieldsBuildBM.class.getSimpleName())
                .build();

        new Runner(opt).run();
    }
}
