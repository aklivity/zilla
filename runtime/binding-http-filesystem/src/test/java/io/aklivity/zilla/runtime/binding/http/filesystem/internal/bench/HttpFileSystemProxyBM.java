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
package io.aklivity.zilla.runtime.binding.http.filesystem.internal.bench;

import static io.aklivity.zilla.runtime.engine.test.EngineBench.DEFAULT_WINDOW;
import static java.util.concurrent.TimeUnit.SECONDS;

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

import io.aklivity.zilla.runtime.binding.http.filesystem.internal.types.FileSystemCapabilities;
import io.aklivity.zilla.runtime.binding.http.filesystem.internal.types.stream.FileSystemBeginExFW;
import io.aklivity.zilla.runtime.binding.http.filesystem.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.test.EngineBench;
import io.aklivity.zilla.runtime.engine.test.EngineBench.Client;
import io.aklivity.zilla.runtime.engine.test.EngineBench.FrameCounter;
import io.aklivity.zilla.runtime.engine.test.Responder;
import io.aklivity.zilla.runtime.engine.test.Responder.Response;
import io.aklivity.zilla.runtime.engine.test.Responder.Trigger;

/**
 * Drives an http-filesystem proxy through the real engine, speaking HTTP application streams on its http side, in
 * front of a stub filesystem that replies to every read with the metadata and content of a file of {@code size}
 * bytes. Each {@code get} operation sends a GET request for the mapped path and completes once the response has
 * ended, so the proxy translates the request into a filesystem read and the metadata and content back into the
 * response headers and body.
 * <p>
 * Read {@code gc.alloc.rate.norm} (B/op) from the {@code gc} profiler.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(3)
@Warmup(iterations = 5, time = 2, timeUnit = SECONDS)
@Measurement(iterations = 5, time = 2, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class HttpFileSystemProxyBM
{
    private static final String CONFIGURATION =
        "io/aklivity/zilla/specs/binding/http/filesystem/config/proxy.with.path.yaml";
    private static final String TAG = "c7183509522eb56e5cf927a3b2e8c15a";

    @Benchmark
    public void get(
        Fixture fixture)
    {
        fixture.request();
    }

    @State(Scope.Benchmark)
    public static class Fixture
    {
        @Param({"1024", "65536"})
        public int size;

        private final FrameCounter counter = new FrameCounter();
        private final HttpBeginExFW.Builder httpBeginExRW = new HttpBeginExFW.Builder();
        private final UnsafeBufferEx request = new UnsafeBufferEx(new byte[512]);

        private EngineBench bench;
        private Responder filesystem;
        private long httpId;
        private int requestLength;

        @Setup(Level.Trial)
        public void init() throws Exception
        {
            bench = new EngineBench()
                .directory("target/zilla-bench")
                .external("filesystem0")
                .start(CONFIGURATION);

            final int fileSystemTypeId = bench.labelId("filesystem");
            final int httpTypeId = bench.labelId("http");

            final byte[] content = new byte[size];
            Arrays.fill(content, (byte) 'x');

            final UnsafeBufferEx fileEx = new UnsafeBufferEx(new byte[256]);
            final FileSystemBeginExFW fileBeginEx = new FileSystemBeginExFW.Builder()
                .wrap(fileEx, 0, fileEx.capacity())
                .typeId(fileSystemTypeId)
                .capabilities((1 << FileSystemCapabilities.READ_FILE.ordinal()) |
                    (1 << FileSystemCapabilities.READ_METADATA.ordinal()))
                .path("index.html")
                .type("text/html")
                .payloadSize(size)
                .tag(TAG)
                .build();

            final byte[] beginEx = new byte[fileBeginEx.sizeof()];
            fileBeginEx.buffer().getBytes(fileBeginEx.offset(), beginEx);

            filesystem = new Responder(Trigger.BEGIN,
                new Response(beginEx, new byte[][] {new byte[0]}, new byte[][] {content}, new byte[0], 0));
            bench.newServer("filesystem0", filesystem);

            httpId = bench.bindingId("http0");

            requestLength = httpBeginExRW
                .wrap(request, 0, request.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name(":method").value("GET"))
                .headersItem(h -> h.name(":scheme").value("https"))
                .headersItem(h -> h.name(":authority").value("example.com:9090"))
                .headersItem(h -> h.name(":path").value("/index.html"))
                .build()
                .sizeof();
        }

        @TearDown(Level.Trial)
        public void destroy() throws Exception
        {
            bench.close();
        }

        void request()
        {
            counter.clear();

            final Client client = bench.newClient(httpId, counter);
            client.begin(request, 0, requestLength);
            client.replyWindow(DEFAULT_WINDOW);
            client.end();
            client.awaitReplyEnd();
        }

        long contentBytes()
        {
            return counter.dataBytes();
        }

        int responses()
        {
            return counter.begins();
        }

        int reads()
        {
            return filesystem.counter().begins();
        }

        int aborts()
        {
            return counter.aborts() + counter.resets();
        }
    }

    public static void main(
        String[] args) throws RunnerException
    {
        final Options opt = new OptionsBuilder()
            .include(HttpFileSystemProxyBM.class.getSimpleName())
            .addProfiler("gc")
            .forks(1)
            .build();

        new Runner(opt).run();
    }
}
