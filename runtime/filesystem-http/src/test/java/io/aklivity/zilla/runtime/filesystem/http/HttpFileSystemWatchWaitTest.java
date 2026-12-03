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
package io.aklivity.zilla.runtime.filesystem.http;

import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.POLL_INTERVAL_PROPERTY_NAME;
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
import java.nio.file.WatchService;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.Test;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

public class HttpFileSystemWatchWaitTest
{
    private static final byte[] BODY = "Hello World!".getBytes(UTF_8);

    @Test
    public void shouldPreferDefaultWatchWait() throws Exception
    {
        assertThat(watchPrefer(Map.of(POLL_INTERVAL_PROPERTY_NAME, "PT0S")), equalTo("wait=86400"));
    }

    @Test
    public void shouldPreferConfiguredWatchWait() throws Exception
    {
        assertThat(watchPrefer(Map.of(
            POLL_INTERVAL_PROPERTY_NAME, "PT0S",
            WATCH_WAIT_PROPERTY_NAME, "PT2M")), equalTo("wait=120"));
    }

    private static String watchPrefer(
        Map<String, String> env) throws Exception
    {
        AtomicReference<String> prefer = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/hello.txt", exchange ->
        {
            String value = exchange.getRequestHeaders().getFirst("Prefer");
            if (value == null)
            {
                respond(exchange, "AAAAAAA");
            }
            else
            {
                prefer.set(value);
                respond(exchange, "BBBBBBB");
            }
        });
        server.start();

        URI uri = URI.create("http://localhost:" + server.getAddress().getPort() + "/hello.txt");
        try (FileSystem fs = FileSystems.newFileSystem(uri, env))
        {
            Path path = fs.getPath(uri.toString());
            assertThat(Files.readString(path), equalTo("Hello World!"));

            try (WatchService watcher = fs.newWatchService())
            {
                path.register(watcher);
                assertThat(watcher.poll(10, SECONDS), notNullValue());
            }
        }
        finally
        {
            server.stop(0);
        }

        return prefer.get();
    }

    private static void respond(
        HttpExchange exchange,
        String etag) throws IOException
    {
        exchange.getResponseHeaders().add("Etag", etag);
        exchange.sendResponseHeaders(200, BODY.length);
        try (OutputStream out = exchange.getResponseBody())
        {
            out.write(BODY);
        }
    }
}
