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
import static java.nio.charset.StandardCharsets.UTF_8;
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

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.String8FW;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * Walks a run of back-to-back string8 values, the way a handler steps over header names and values, with the
 * buffer flavor and the segment flavor of the same generated type. One group only measures lengths and limits and
 * the other also asks each string for its value view.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(3)
@Warmup(iterations = 5, time = 1, timeUnit = SECONDS)
@Measurement(iterations = 3, time = 3, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class String8FieldsBM
{
    private static final int STRINGS = 1024;
    private static final int STRING_SIZE = 24;

    private UnsafeBufferEx buffer;
    private int capacity;
    private int valueSizes;

    private final String8FW stringBuffer = new String8FW();
    private final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW stringSegment =
        new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW();

    @Setup
    public void init()
    {
        buffer = new UnsafeBufferEx(allocateDirect(STRINGS * (STRING_SIZE + 1) + 64), 16, STRINGS * (STRING_SIZE + 1));

        final String8FW.Builder builder = new String8FW.Builder();
        final String text = "x".repeat(STRING_SIZE);
        int offset = 0;

        for (int index = 0; index < STRINGS; index++)
        {
            builder.wrap(buffer, offset, buffer.capacity()).set(text.substring(0, index % STRING_SIZE), UTF_8);
            offset = builder.build().limit();
        }

        capacity = offset;
    }

    @Benchmark
    @OperationsPerInvocation(STRINGS)
    public void walkWithBufferFlavor(
        Blackhole blackhole)
    {
        int offset = 0;

        for (int index = 0; index < STRINGS; index++)
        {
            offset = walk(stringBuffer, offset);
        }

        blackhole.consume(offset);
    }

    @Benchmark
    @OperationsPerInvocation(STRINGS)
    public void walkWithSegmentFlavor(
        Blackhole blackhole)
    {
        int offset = 0;

        for (int index = 0; index < STRINGS; index++)
        {
            offset = walk(stringSegment, offset);
        }

        blackhole.consume(offset);
    }

    @Benchmark
    @OperationsPerInvocation(STRINGS)
    public void inspectValuesWithBufferFlavor(
        Blackhole blackhole)
    {
        int offset = 0;

        for (int index = 0; index < STRINGS; index++)
        {
            offset = inspect(stringBuffer, offset);
        }

        blackhole.consume(offset + valueSizes);
    }

    @Benchmark
    @OperationsPerInvocation(STRINGS)
    public void inspectValuesWithSegmentFlavor(
        Blackhole blackhole)
    {
        int offset = 0;

        for (int index = 0; index < STRINGS; index++)
        {
            offset = inspect(stringSegment, offset);
        }

        blackhole.consume(offset + valueSizes);
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private int walk(
        String8FW string,
        int offset)
    {
        return string.wrap(buffer, offset, capacity).limit();
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private int walk(
        io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW string,
        int offset)
    {
        return string.wrap(buffer, offset, capacity).limit();
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private int inspect(
        String8FW string,
        int offset)
    {
        string.wrap(buffer, offset, capacity);

        valueSizes += string.length() > 0 ? string.value().capacity() : 0;

        return string.limit();
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private int inspect(
        io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW string,
        int offset)
    {
        string.wrap(buffer, offset, capacity);

        valueSizes += string.length() > 0 ? string.value().capacity() : 0;

        return string.limit();
    }

    public static void main(
        String[] args) throws RunnerException
    {
        final Options opt = new OptionsBuilder()
                .include(String8FieldsBM.class.getSimpleName())
                .build();

        new Runner(opt).run();
    }
}
