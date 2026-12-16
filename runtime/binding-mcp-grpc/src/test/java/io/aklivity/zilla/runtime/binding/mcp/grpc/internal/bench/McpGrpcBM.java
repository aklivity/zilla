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
package io.aklivity.zilla.runtime.binding.mcp.grpc.internal.bench;

import static java.util.concurrent.TimeUnit.SECONDS;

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

/**
 * Drives an mcp-grpc client, speaking mcp on its application side, through the real engine, in front of a grpc
 * peer that answers each request with a pre-built response. Each {@code request} operation sends one request of the
 * {@code operation} and completes once the mcp reply has ended: {@code initialize} opens and closes a session,
 * {@code toolsList} lists the configured tools and {@code toolsCall} calls a tool whose grpc request and response
 * messages carry {@code payload} bytes. The operation waits only until fewer than {@code inflight} requests are
 * outstanding, so {@code inflight} requests are in flight at steady state. {@code initialize} and {@code toolsList}
 * do not depend on {@code payload}.
 * <p>
 * Read {@code gc.alloc.rate.norm} (B/op) from the {@code gc} profiler for the allocation per request.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(3)
@Warmup(iterations = 5, time = 2, timeUnit = SECONDS)
@Measurement(iterations = 5, time = 2, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class McpGrpcBM
{
    @Benchmark
    public void request(
        Exchanging fixture)
    {
        fixture.request();
    }

    @State(Scope.Benchmark)
    public static class Exchanging
    {
        @Param({"initialize", "toolsList", "toolsCall"})
        public String operation;

        @Param({"small", "10k"})
        public String payload;

        @Param({"1", "16"})
        public int inflight;

        private McpGrpcBenchDriver driver;

        @Setup(Level.Trial)
        public void init() throws Exception
        {
            driver = new McpGrpcBenchDriver(operation, payload, false);
            driver.start();
        }

        @TearDown(Level.Trial)
        public void destroy() throws Exception
        {
            driver.awaitIdle();

            final int peerBegins = driver.peerBegins();

            driver.close();

            if ("toolsCall".equals(operation) && peerBegins == 0)
            {
                throw new IllegalStateException("requests did not reach the grpc peer");
            }
        }

        void request()
        {
            driver.awaitCapacity(inflight);
            driver.request();
        }
    }

    public static void main(
        String[] args) throws RunnerException
    {
        final Options opt = new OptionsBuilder()
            .include(McpGrpcBM.class.getSimpleName())
            .addProfiler("gc")
            .forks(1)
            .build();

        new Runner(opt).run();
    }
}
