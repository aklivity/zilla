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

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.Array8FW;
import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.String8FW;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * Wraps an array of string8 items and steps over its items, the way a handler walks a list of header values, with
 * the buffer flavor and the segment flavor of the same generated types. One group only wraps the array and reads
 * its length, count and limit, and the other also visits every item.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(3)
@Warmup(iterations = 5, time = 1, timeUnit = SECONDS)
@Measurement(iterations = 3, time = 3, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class ArrayItemsBM
{
    private static final int ARRAYS = 1024;
    private static final int ARRAY_SIZE = 128;
    private static final int ITEMS = 8;

    private UnsafeBufferEx buffer;
    private long visited;

    private final Array8FW<String8FW> arrayBuffer = new Array8FW<>(new String8FW());
    private final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array8FW<
        io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW> arraySegment =
        new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array8FW<>(
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW());

    @Setup
    public void init()
    {
        buffer = new UnsafeBufferEx(allocateDirect(ARRAYS * ARRAY_SIZE + 64), 16, ARRAYS * ARRAY_SIZE);

        for (int index = 0; index < ARRAYS; index++)
        {
            final int offset = index * ARRAY_SIZE;
            int position = offset + 2;

            for (int item = 0; item < ITEMS; item++)
            {
                final int length = 1 + (item + index) % 10;
                buffer.putByte(position, (byte) length);
                buffer.setMemory(position + 1, length, (byte) 'x');
                position += 1 + length;
            }

            buffer.putByte(offset, (byte) (position - offset - 1));
            buffer.putByte(offset + 1, (byte) ITEMS);
        }
    }

    @Benchmark
    @OperationsPerInvocation(ARRAYS)
    public void wrapWithBufferFlavor(
        Blackhole blackhole)
    {
        for (int index = 0; index < ARRAYS; index++)
        {
            blackhole.consume(wrap(arrayBuffer, index * ARRAY_SIZE));
        }
    }

    @Benchmark
    @OperationsPerInvocation(ARRAYS)
    public void wrapWithSegmentFlavor(
        Blackhole blackhole)
    {
        for (int index = 0; index < ARRAYS; index++)
        {
            blackhole.consume(wrap(arraySegment, index * ARRAY_SIZE));
        }
    }

    @Benchmark
    @OperationsPerInvocation(ARRAYS)
    public void visitItemsWithBufferFlavor(
        Blackhole blackhole)
    {
        for (int index = 0; index < ARRAYS; index++)
        {
            blackhole.consume(visit(arrayBuffer, index * ARRAY_SIZE));
        }

        blackhole.consume(visited);
    }

    @Benchmark
    @OperationsPerInvocation(ARRAYS)
    public void visitItemsWithSegmentFlavor(
        Blackhole blackhole)
    {
        for (int index = 0; index < ARRAYS; index++)
        {
            blackhole.consume(visit(arraySegment, index * ARRAY_SIZE));
        }

        blackhole.consume(visited);
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private int wrap(
        Array8FW<String8FW> array,
        int offset)
    {
        array.wrap(buffer, offset, offset + ARRAY_SIZE);

        return array.length() + array.fieldCount() + array.limit();
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private int wrap(
        io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array8FW<
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW> array,
        int offset)
    {
        array.wrap(buffer, offset, offset + ARRAY_SIZE);

        return array.length() + array.fieldCount() + array.limit();
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private int visit(
        Array8FW<String8FW> array,
        int offset)
    {
        array.wrap(buffer, offset, offset + ARRAY_SIZE);
        array.forEach(item -> visited += item.length());

        return array.limit();
    }

    @CompilerControl(CompilerControl.Mode.DONT_INLINE)
    private int visit(
        io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.Array8FW<
            io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW> array,
        int offset)
    {
        array.wrap(buffer, offset, offset + ARRAY_SIZE);
        array.forEach(item -> visited += item.length());

        return array.limit();
    }

    public static void main(
        String[] args) throws RunnerException
    {
        final Options opt = new OptionsBuilder()
                .include(ArrayItemsBM.class.getSimpleName())
                .build();

        new Runner(opt).run();
    }
}
