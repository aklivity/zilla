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
package io.aklivity.zilla.runtime.binding.asyncapi.internal.bench;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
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

import io.aklivity.zilla.runtime.binding.asyncapi.internal.types.stream.AsyncapiBeginExFW;
import io.aklivity.zilla.runtime.binding.asyncapi.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.test.EngineBench;
import io.aklivity.zilla.runtime.engine.test.Responder;
import io.aklivity.zilla.runtime.engine.test.Responder.Response;
import io.aklivity.zilla.runtime.engine.test.Responder.Trigger;

/**
 * Drives an asyncapi server through the real engine and the composite it generates, over a real HTTP/1.1
 * connection to the server's listener, in front of a stub application that accepts every operation. Each
 * {@code request} operation sends a POST of a JSON body of about {@code size} bytes on one connection kept open,
 * which the generated tcp and http bindings turn into a stream the asyncapi server maps onto the {@code createPets}
 * operation of its specification, and completes once the 204 response the application replies with, translated back
 * by the asyncapi server, has arrived in whole.
 * <p>
 * Read {@code gc.alloc.rate.norm} (B/op) from the {@code gc} profiler.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@Fork(3)
@Warmup(iterations = 5, time = 2, timeUnit = SECONDS)
@Measurement(iterations = 5, time = 2, timeUnit = SECONDS)
@OutputTimeUnit(SECONDS)
public class AsyncapiServerBM
{
    private static final String CONFIGURATION = "io/aklivity/zilla/specs/binding/asyncapi/config/server.http.yaml";
    private static final byte[] RESPONSE_END = "\r\n\r\n".getBytes(US_ASCII);
    private static final int PORT = 8080;

    @Benchmark
    public void request(
        Fixture fixture) throws IOException
    {
        fixture.request();
    }

    @State(Scope.Benchmark)
    public static class Fixture
    {
        @Param({"64", "1024"})
        public int size;

        private final HttpBeginExFW.Builder httpBeginExRW = new HttpBeginExFW.Builder();
        private final AsyncapiBeginExFW.Builder beginExRW = new AsyncapiBeginExFW.Builder();
        private final byte[] response = new byte[256];

        private EngineBench bench;
        private Responder application;
        private Socket socket;
        private InputStream input;
        private OutputStream output;
        private byte[] request;
        private int bodyLength;

        @Setup(Level.Trial)
        public void init() throws Exception
        {
            bench = new EngineBench()
                .directory("target/zilla-bench")
                .external("asyncapi0")
                .start(CONFIGURATION);

            final UnsafeBufferEx httpEx = new UnsafeBufferEx(new byte[256]);
            final HttpBeginExFW httpBeginEx = httpBeginExRW
                .wrap(httpEx, 0, httpEx.capacity())
                .typeId(bench.labelId("http"))
                .headersItem(h -> h.name(":status").value("204"))
                .build();

            final UnsafeBufferEx asyncapiEx = new UnsafeBufferEx(new byte[512]);
            final AsyncapiBeginExFW beginEx = beginExRW
                .wrap(asyncapiEx, 0, asyncapiEx.capacity())
                .typeId(bench.labelId("asyncapi"))
                .operationId("createPets")
                .extension(httpBeginEx.buffer(), httpBeginEx.offset(), httpBeginEx.sizeof())
                .build();

            final byte[] replyEx = new byte[beginEx.sizeof()];
            beginEx.buffer().getBytes(beginEx.offset(), replyEx);

            application = new Responder(Trigger.END,
                new Response(replyEx, new byte[0][], new byte[0][], new byte[0], 0));
            bench.newServer("asyncapi0", application);

            final byte[] tag = new byte[Math.max(size - 40, 1)];
            Arrays.fill(tag, (byte) 'x');
            final String json = "{\"id\":1,\"name\":\"Snoopy\",\"tag\":\"" + new String(tag, US_ASCII) + "\"}";
            final byte[] body = json.getBytes(US_ASCII);
            bodyLength = body.length;

            final byte[] head = ("POST /pets HTTP/1.1\r\n" +
                "Host: localhost:8080\r\n" +
                "Content-Type: application/json\r\n" +
                "Content-Length: " + bodyLength + "\r\n\r\n").getBytes(US_ASCII);
            request = Arrays.copyOf(head, head.length + bodyLength);
            System.arraycopy(body, 0, request, head.length, bodyLength);

            socket = connect();
            socket.setTcpNoDelay(true);
            socket.setSoTimeout(10_000);
            input = socket.getInputStream();
            output = socket.getOutputStream();
        }

        @TearDown(Level.Trial)
        public void destroy() throws Exception
        {
            socket.close();
            bench.close();
        }

        void request() throws IOException
        {
            output.write(request);

            int length = 0;
            int matched = 0;
            while (matched < RESPONSE_END.length)
            {
                final int read = input.read(response, length, 1);
                if (read < 0)
                {
                    throw new IOException("connection closed before response completed");
                }
                matched = response[length] == RESPONSE_END[matched] ? matched + 1 : response[length] == RESPONSE_END[0] ? 1 : 0;
                length += read;
            }

            if (response[9] != '2' || response[10] != '0' || response[11] != '4')
            {
                throw new IOException("unexpected response: " + new String(response, 0, length, US_ASCII));
            }
        }

        int accepted()
        {
            return application.counter().begins();
        }

        long acceptedBytes()
        {
            return application.counter().dataBytes();
        }

        int bodyLength()
        {
            return bodyLength;
        }

        private static Socket connect() throws IOException, InterruptedException
        {
            final long deadline = System.nanoTime() + SECONDS.toNanos(10);

            Socket socket = null;
            while (socket == null)
            {
                try
                {
                    socket = new Socket(InetAddress.getLoopbackAddress(), PORT);
                }
                catch (IOException ex)
                {
                    if (System.nanoTime() > deadline)
                    {
                        throw ex;
                    }
                    Thread.sleep(50L);
                }
            }

            return socket;
        }
    }

    public static void main(
        String[] args) throws RunnerException
    {
        final Options opt = new OptionsBuilder()
            .include(AsyncapiServerBM.class.getSimpleName())
            .addProfiler("gc")
            .forks(1)
            .build();

        new Runner(opt).run();
    }
}
