/*
 * Copyright 2021-2026 Aklivity Inc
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
package io.aklivity.zilla.runtime.filesystem.http;

import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.POLL_INTERVAL_PROPERTY_NAME;
import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.REQUEST_TIMEOUT_PROPERTY_NAME;
import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.WATCH_WAIT_PROPERTY_NAME;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Test;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

public class HttpFileSystemWatchTimeoutTest
{
    private static final byte[] BODY = "Hello World!".getBytes(UTF_8);
    private static final byte[] CHANGED = "Hello Again!".getBytes(UTF_8);

    @Test
    public void shouldRewatchWhenWatchRequestIsNeverAnswered() throws Exception
    {
        AtomicInteger watches = new AtomicInteger();
        CountDownLatch silent = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService executor = Executors.newCachedThreadPool();
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.setExecutor(executor);
        server.createContext("/hello.txt", exchange ->
        {
            if (exchange.getRequestHeaders().getFirst("Prefer") == null)
            {
                respond(exchange, "AAAAAAA", BODY);
            }
            else
            {
                assertThat(exchange.getRequestHeaders().getFirst("Prefer"), equalTo("wait=1"));

                if (watches.incrementAndGet() == 1)
                {
                    silent.countDown();
                    await(release);
                    exchange.close();
                }
                else
                {
                    respond(exchange, "BBBBBBB", CHANGED);
                }
            }
        });
        server.start();

        URI uri = URI.create("http://localhost:" + server.getAddress().getPort() + "/hello.txt");
        Map<String, String> env = Map.of(
            POLL_INTERVAL_PROPERTY_NAME, "PT0S",
            WATCH_WAIT_PROPERTY_NAME, "PT1S",
            REQUEST_TIMEOUT_PROPERTY_NAME, "PT1S");
        try (FileSystem fs = FileSystems.newFileSystem(uri, env))
        {
            Path path = fs.getPath(uri.toString());
            assertThat(Files.readString(path), equalTo("Hello World!"));

            try (WatchService watcher = fs.newWatchService())
            {
                path.register(watcher);

                assertThat(silent.await(5, SECONDS), equalTo(true));
                WatchKey key = watcher.poll(10, SECONDS);

                assertThat(key, notNullValue());
                assertThat(watches.get(), equalTo(2));
                assertThat(Files.readString(path), equalTo("Hello Again!"));
            }
        }
        finally
        {
            release.countDown();
            server.stop(0);
            executor.shutdownNow();
        }
    }

    private static void respond(
        HttpExchange exchange,
        String etag,
        byte[] body) throws IOException
    {
        exchange.getResponseHeaders().add("Etag", etag);
        exchange.sendResponseHeaders(200, body.length);
        try (OutputStream out = exchange.getResponseBody())
        {
            out.write(body);
        }
    }

    private static void await(
        CountDownLatch latch)
    {
        try
        {
            latch.await(20, SECONDS);
        }
        catch (InterruptedException ex)
        {
            Thread.currentThread().interrupt();
        }
    }
}
