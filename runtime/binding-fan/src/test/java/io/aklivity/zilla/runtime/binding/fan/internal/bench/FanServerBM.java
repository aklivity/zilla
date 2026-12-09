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
package io.aklivity.zilla.runtime.binding.fan.internal.bench;

import static io.aklivity.zilla.runtime.engine.test.EngineBench.DEFAULT_WINDOW;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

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

import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.test.EngineBench;
import io.aklivity.zilla.runtime.engine.test.EngineBench.Client;
import io.aklivity.zilla.runtime.engine.test.EngineBench.FrameCounter;

/**
 * Drives a fan server through the real engine, with {@code members} streams joined to it, in front of a stub
 * target that accepts the one stream the server opens on behalf of all its members.
 * <ul>
 * <li>{@code fanout} has the target send one message of {@code payload} bytes, which the server relays to every
 * member, so each operation is one message in and {@code members} messages out. The target is paced only by the
 * reply credit the server grants, which follows the slowest member.</li>
 * <li>{@code publish} has one member send one message of {@code payload} bytes, in turn, which the server relays to
 * the target, so each operation is one message in and one message out.</li>
 * </ul>
 * Read {@code gc.alloc.rate.norm} (B/op) from the {@code gc} profiler.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(3)
@Warmup(iterations = 5, time = 2, timeUnit = SECONDS)
@Measurement(iterations = 5, time = 2, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class FanServerBM
{
    private static final String CONFIGURATION = "io/aklivity/zilla/specs/binding/fan/config/server.yaml";

    @Benchmark
    public void fanout(
        Fixture fixture)
    {
        fixture.fanout();
    }

    @Benchmark
    public void publish(
        Fixture fixture)
    {
        fixture.publish();
    }

    @State(Scope.Benchmark)
    public static class Fixture
    {
        @Param({"1", "16", "128"})
        public int members;

        @Param({"128", "1024"})
        public int payload;

        private final List<Client> clients = new ArrayList<>();
        private final List<FrameCounter> counters = new ArrayList<>();

        private EngineBench bench;
        private FanTarget target;
        private UnsafeBufferEx message;
        private int next;
        private long published;

        @Setup(Level.Trial)
        public void init() throws Exception
        {
            bench = new EngineBench()
                .directory("target/zilla-bench")
                .external("app0")
                .start(CONFIGURATION);

            final byte[] bytes = new byte[payload];
            Arrays.fill(bytes, (byte) 'x');
            message = new UnsafeBufferEx(bytes);

            target = new FanTarget(DEFAULT_WINDOW);
            bench.newServer("app0", target);

            final long fanId = bench.bindingId("net0");
            for (int member = 0; member < members; member++)
            {
                final FrameCounter counter = new FrameCounter();
                final Client client = bench.newClient(fanId, counter);

                client.begin();
                client.replyWindow(DEFAULT_WINDOW);

                counters.add(counter);
                clients.add(client);
            }

            bench.pollUntil(() -> target.ready() && target.credit() > 0 &&
                clients.stream().allMatch(client -> client.initialCredit() > 0));
        }

        @TearDown(Level.Trial)
        public void destroy() throws Exception
        {
            clients.forEach(Client::abort);
            bench.close();
        }

        @TearDown(Level.Iteration)
        public void drain()
        {
            final long expected = target.sentBytes();
            bench.pollUntil(() -> counters.stream().allMatch(counter -> counter.dataBytes() >= expected));
            bench.pollUntil(() -> target.receivedBytes() >= published);
        }

        void fanout()
        {
            while (target.credit() < payload)
            {
                bench.poll();
            }

            target.send(message);
        }

        void publish()
        {
            final Client client = clients.get(next++ % members);

            while (published - target.receivedBytes() + payload > DEFAULT_WINDOW)
            {
                bench.poll();
            }

            client.send(message, 0, payload);
            published += payload;
        }

        long delivered()
        {
            return counters.stream().mapToLong(FrameCounter::dataBytes).sum();
        }

        long received()
        {
            return target.receivedBytes();
        }

        int receivedMessages()
        {
            return target.receivedMessages();
        }

        long sent()
        {
            return target.sentBytes();
        }
    }

    public static void main(
        String[] args) throws RunnerException
    {
        final Options opt = new OptionsBuilder()
            .include(FanServerBM.class.getSimpleName())
            .addProfiler("gc")
            .forks(1)
            .build();

        new Runner(opt).run();
    }
}
