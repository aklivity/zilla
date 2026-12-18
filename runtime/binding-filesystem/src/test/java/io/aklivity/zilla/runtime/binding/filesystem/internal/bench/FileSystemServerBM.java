/*
 * Copyright 2021-2026 Aklivity Inc
 *
 * Licensed under the Aklivity Community License (the "License"); you may not use
 * this file except in compliance with the License.  You may obtain a copy of the
 * License at
 *
 *   https://www.aklivity.io/aklivity-community-license/
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OF ANY KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations under the License.
 */
package io.aklivity.zilla.runtime.binding.filesystem.internal.bench;

import static io.aklivity.zilla.runtime.engine.test.EngineBench.DEFAULT_WINDOW;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;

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
import org.openjdk.jmh.annotations.Warmup;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.RunnerException;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;

import io.aklivity.zilla.runtime.binding.filesystem.internal.types.FileSystemCapabilities;
import io.aklivity.zilla.runtime.binding.filesystem.internal.types.stream.FileSystemBeginExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.test.EngineBench;
import io.aklivity.zilla.runtime.engine.test.EngineBench.Client;
import io.aklivity.zilla.runtime.engine.test.EngineBench.FrameCounter;

/**
 * Drives a filesystem server through the real engine, over a real file under {@code target/files}, so no stub is
 * needed. Each {@code read} operation opens a stream that asks for a file of {@code size} bytes with a read file
 * capability, completes once the server has replied with the file's metadata and content and ended the reply, and
 * is paced by the reply credit the client grants. Each {@code metadata} operation does the same for the metadata
 * alone, which the server replies to without reading the content.
 * <p>
 * Read {@code gc.alloc.rate.norm} (B/op) from the {@code gc} profiler.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(3)
@Warmup(iterations = 5, time = 2, timeUnit = SECONDS)
@Measurement(iterations = 5, time = 2, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class FileSystemServerBM
{
    private static final String CONFIGURATION = "io/aklivity/zilla/specs/binding/filesystem/config/server.yaml";
    private static final Path FILES = Paths.get("target/files");
    private static final String NAME = "bench.dat";

    @Benchmark
    public void read(
        Fixture fixture)
    {
        fixture.request(FileSystemCapabilities.READ_FILE);
    }

    @Benchmark
    public void metadata(
        Fixture fixture)
    {
        fixture.request(FileSystemCapabilities.READ_METADATA);
    }

    @State(Scope.Benchmark)
    public static class Fixture
    {
        @Param({"1024", "65536"})
        public int size;

        private final FrameCounter counter = new FrameCounter();
        private final FileSystemBeginExFW.Builder beginExRW = new FileSystemBeginExFW.Builder();
        private final UnsafeBufferEx extension = new UnsafeBufferEx(new byte[256]);

        private EngineBench bench;
        private int fileSystemTypeId;
        private long fileSystemId;

        @Setup(Level.Trial)
        public void init() throws Exception
        {
            final byte[] content = new byte[size];
            Arrays.fill(content, (byte) 'x');
            Files.createDirectories(FILES);
            Files.write(FILES.resolve(NAME), content);

            bench = new EngineBench()
                .directory("target/zilla-bench")
                .start(CONFIGURATION);

            fileSystemTypeId = bench.labelId("filesystem");
            fileSystemId = bench.bindingId("app0");
        }

        @TearDown(Level.Trial)
        public void destroy() throws Exception
        {
            bench.close();
            Files.deleteIfExists(FILES.resolve(NAME));
        }

        void request(
            FileSystemCapabilities capability)
        {
            final FileSystemBeginExFW beginEx = beginExRW
                .wrap(extension, 0, extension.capacity())
                .typeId(fileSystemTypeId)
                .capabilities(1 << capability.ordinal())
                .path(NAME)
                .build();

            counter.clear();

            final Client client = bench.newClient(fileSystemId, counter);
            client.begin(beginEx.buffer(), beginEx.offset(), beginEx.sizeof());
            client.replyWindow(DEFAULT_WINDOW);
            client.end();
            client.awaitReplyEnd();
        }

        long contentBytes()
        {
            return counter.dataBytes();
        }

        int begins()
        {
            return counter.begins();
        }

        int aborts()
        {
            return counter.aborts() + counter.resets();
        }
    }

    public static void main(
        String[] args) throws RunnerException, IOException
    {
        final Options opt = new OptionsBuilder()
            .include(FileSystemServerBM.class.getSimpleName())
            .addProfiler("gc")
            .forks(1)
            .build();

        new Runner(opt).run();
    }
}
