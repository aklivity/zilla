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

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.fixed.FixedAfterVariableFW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.fixed.FixedNativeFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * Reads fixed-size struct fields with the buffer flavor and with the segment flavor of the same generated types,
 * over a ring of pre-written frames in one kind of buffer, so each benchmark sees a single, unpolluted buffer type
 * at the flyweight call sites. Each read is a call boundary the JIT cannot fold into the benchmark loop.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(3)
@Warmup(iterations = 5, time = 1, timeUnit = SECONDS)
@Measurement(iterations = 3, time = 3, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class FixedFieldsBM
{
    private static final int FRAMES = 1024;
    private static final int FRAME_SIZE = 64;

    private UnsafeBufferEx buffer;

    private final FixedNativeFW fixedBuffer = new FixedNativeFW();
    private final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedNativeFW fixedSegment =
        new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedNativeFW();

    private final FixedAfterVariableFW anchoredBuffer = new FixedAfterVariableFW();
    private final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedAfterVariableFW
        anchoredSegment =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedAfterVariableFW();

    @Setup
    public void init()
    {
        buffer = new UnsafeBufferEx(allocateDirect(FRAMES * FRAME_SIZE + 64), 16, FRAMES * FRAME_SIZE);

        final FixedNativeFW.Builder fixed = new FixedNativeFW.Builder();
        final FixedAfterVariableFW.Builder anchored = new FixedAfterVariableFW.Builder();

        for (int frame = 0; frame < FRAMES; frame++)
        {
            final int offset = frame * FRAME_SIZE;

            fixed.wrap(buffer, offset, offset + FRAME_SIZE)
                .signed8((byte) frame)
                .unsigned8(frame & 0xff)
                .signed16((short) (frame * 3))
                .unsigned16((frame * 7) & 0xffff)
                .signed24(-frame)
                .unsigned24(frame * 11)
                .signed32(frame * 13)
                .unsigned32(frame * 17L)
                .signed64(-frame * 19L)
                .unsigned64(frame * 23L)
                .build();
        }

        for (int frame = 0; frame < FRAMES; frame++)
        {
            final int offset = frame * FRAME_SIZE;

            anchored.wrap(buffer, offset, offset + FRAME_SIZE)
                .label("frame-" + frame)
                .signed16((short) (frame * 3))
                .unsigned24(frame * 11)
                .signed64(-frame * 19L)
                .build();
        }
    }

    @Benchmark
    @OperationsPerInvocation(FRAMES)
    public void readFixedWithBufferFlavor(
        Blackhole blackhole)
    {
        for (int frame = 0; frame < FRAMES; frame++)
        {
            blackhole.consume(sumFixed(fixedBuffer, frame * FRAME_SIZE));
        }
    }

    @Benchmark
    @OperationsPerInvocation(FRAMES)
    public void readFixedWithSegmentFlavor(
        Blackhole blackhole)
    {
        for (int frame = 0; frame < FRAMES; frame++)
        {
            blackhole.consume(sumFixed(fixedSegment, frame * FRAME_SIZE));
        }
    }

    @Benchmark
    @OperationsPerInvocation(FRAMES)
    public void readAfterVariableWithBufferFlavor(
        Blackhole blackhole)
    {
        for (int frame = 0; frame < FRAMES; frame++)
        {
            blackhole.consume(sumAnchored(anchoredBuffer, frame * FRAME_SIZE));
        }
    }

    @Benchmark
    @OperationsPerInvocation(FRAMES)
    public void readAfterVariableWithSegmentFlavor(
        Blackhole blackhole)
    {
        for (int frame = 0; frame < FRAMES; frame++)
        {
            blackhole.consume(sumAnchored(anchoredSegment, frame * FRAME_SIZE));
        }
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private long sumFixed(
        FixedNativeFW fixed,
        int offset)
    {
        fixed.wrap(buffer, offset, offset + FRAME_SIZE);

        return fixed.signed8() + fixed.unsigned8() + fixed.signed16() + fixed.unsigned16() + fixed.signed24() +
            fixed.unsigned24() + fixed.signed32() + fixed.unsigned32() + fixed.signed64() + fixed.unsigned64();
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private long sumFixed(
        io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedNativeFW fixed,
        int offset)
    {
        fixed.wrap(buffer, offset, offset + FRAME_SIZE);

        return fixed.signed8() + fixed.unsigned8() + fixed.signed16() + fixed.unsigned16() + fixed.signed24() +
            fixed.unsigned24() + fixed.signed32() + fixed.unsigned32() + fixed.signed64() + fixed.unsigned64();
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private long sumAnchored(
        FixedAfterVariableFW anchored,
        int offset)
    {
        anchored.wrap(buffer, offset, offset + FRAME_SIZE);

        return anchored.signed16() + anchored.unsigned24() + anchored.signed64();
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private long sumAnchored(
        io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedAfterVariableFW anchored,
        int offset)
    {
        anchored.wrap(buffer, offset, offset + FRAME_SIZE);

        return anchored.signed16() + anchored.unsigned24() + anchored.signed64();
    }

    public static void main(
        String[] args) throws RunnerException
    {
        final Options opt = new OptionsBuilder()
                .include(FixedFieldsBM.class.getSimpleName())
                .build();

        new Runner(opt).run();
    }
}
