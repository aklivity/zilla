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

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.fixed.FixedWithOctetsFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * Reads a frame-shaped struct, a fixed prefix followed by a length-sized payload and an open-ended extension, with
 * the buffer flavor and the segment flavor of the same generated type. One group only measures the struct and the
 * sizes of its octets, the way a handler forwards them, and the other also asks each octets for its value view.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(3)
@Warmup(iterations = 5, time = 1, timeUnit = SECONDS)
@Measurement(iterations = 3, time = 3, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class OctetsFieldsBM
{
    private static final int FRAMES = 1024;
    private static final int FRAME_SIZE = 128;
    private static final int PAYLOAD_SIZE = 48;
    private static final int EXTENSION_SIZE = 24;

    private UnsafeBufferEx buffer;

    private final FixedWithOctetsFW frameBuffer = new FixedWithOctetsFW();
    private final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedWithOctetsFW
        frameSegment =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedWithOctetsFW();

    @Setup
    public void init()
    {
        buffer = new UnsafeBufferEx(allocateDirect(FRAMES * FRAME_SIZE + 64), 16, FRAMES * FRAME_SIZE);

        final FixedWithOctetsFW.Builder frame = new FixedWithOctetsFW.Builder();
        final UnsafeBufferEx values = new UnsafeBufferEx(new byte[PAYLOAD_SIZE + EXTENSION_SIZE]);

        for (int index = 0; index < FRAMES; index++)
        {
            final int offset = index * FRAME_SIZE;

            frame.wrap(buffer, offset, offset + FRAME_SIZE)
                .streamId(index)
                .kind((short) index)
                .payload(values, 0, PAYLOAD_SIZE)
                .extension(values, PAYLOAD_SIZE, EXTENSION_SIZE)
                .build();
        }
    }

    @Benchmark
    @OperationsPerInvocation(FRAMES)
    public void forwardWithBufferFlavor(
        Blackhole blackhole)
    {
        for (int index = 0; index < FRAMES; index++)
        {
            blackhole.consume(forward(frameBuffer, index * FRAME_SIZE));
        }
    }

    @Benchmark
    @OperationsPerInvocation(FRAMES)
    public void forwardWithSegmentFlavor(
        Blackhole blackhole)
    {
        for (int index = 0; index < FRAMES; index++)
        {
            blackhole.consume(forward(frameSegment, index * FRAME_SIZE));
        }
    }

    @Benchmark
    @OperationsPerInvocation(FRAMES)
    public void inspectValuesWithBufferFlavor(
        Blackhole blackhole)
    {
        for (int index = 0; index < FRAMES; index++)
        {
            blackhole.consume(inspect(frameBuffer, index * FRAME_SIZE));
        }
    }

    @Benchmark
    @OperationsPerInvocation(FRAMES)
    public void inspectValuesWithSegmentFlavor(
        Blackhole blackhole)
    {
        for (int index = 0; index < FRAMES; index++)
        {
            blackhole.consume(inspect(frameSegment, index * FRAME_SIZE));
        }
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private long forward(
        FixedWithOctetsFW frame,
        int offset)
    {
        frame.wrap(buffer, offset, offset + FRAME_SIZE);

        return frame.streamId() + frame.kind() + frame.payload().sizeof() + frame.extension().sizeof() + frame.limit();
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private long forward(
        io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedWithOctetsFW frame,
        int offset)
    {
        frame.wrap(buffer, offset, offset + FRAME_SIZE);

        return frame.streamId() + frame.kind() + frame.payload().sizeof() + frame.extension().sizeof() + frame.limit();
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private long inspect(
        FixedWithOctetsFW frame,
        int offset)
    {
        frame.wrap(buffer, offset, offset + FRAME_SIZE);

        return frame.streamId() + frame.payload().value().capacity() + frame.extension().value().capacity();
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private long inspect(
        io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.fixed.FixedWithOctetsFW frame,
        int offset)
    {
        frame.wrap(buffer, offset, offset + FRAME_SIZE);

        return frame.streamId() + frame.payload().value().capacity() + frame.extension().value().capacity();
    }

    public static void main(
        String[] args) throws RunnerException
    {
        final Options opt = new OptionsBuilder()
                .include(OctetsFieldsBM.class.getSimpleName())
                .build();

        new Runner(opt).run();
    }
}
