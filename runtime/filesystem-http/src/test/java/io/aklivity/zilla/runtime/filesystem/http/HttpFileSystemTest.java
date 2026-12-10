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

import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.KEYSTORE_PASSWORD_PROPERTY_NAME;
import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.KEYSTORE_PROPERTY_NAME;
import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.KEYSTORE_TYPE_PROPERTY_NAME;
import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.POLL_INTERVAL_PROPERTY_NAME;
import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.TRUSTSTORE_PASSWORD_PROPERTY_NAME;
import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.TRUSTSTORE_PROPERTY_NAME;
import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.TRUSTSTORE_TYPE_PROPERTY_NAME;
import static java.nio.file.StandardWatchEventKinds.ENTRY_MODIFY;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.Assert.assertThrows;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.Map;

import org.junit.Test;

import com.sun.net.httpserver.HttpServer;

public class HttpFileSystemTest
{
    private static final String PASSWORD = "generated";
    private static final String CLIENT_TRUST = Path.of("src/test/democa/client/trust").toAbsolutePath().toString();
    private static final String CLIENT_KEYS = Path.of("src/test/democa/client/keys").toAbsolutePath().toString();
    private static final String CLIENT_TRUST_JKS = Path.of("src/test/democa/client/trust.jks").toAbsolutePath().toString();
    private static final String CLIENT_KEYS_JKS = Path.of("src/test/democa/client/keys.jks").toAbsolutePath().toString();
    private static final String MISSING_STORE = Path.of("src/test/democa/client/missing").toAbsolutePath().toString();

    @Test
    public void testHttpPath() throws Exception
    {
        // GIVEN
        String httpUrl = "http://localhost:4242/hello.txt";

        // WHEN
        Path path = Path.of(new URI(httpUrl));

        // THEN
        assertThat(path.getFileSystem().getClass().getSimpleName(), equalTo("HttpFileSystem"));
        assertThat(path.getFileSystem().provider().getClass().getSimpleName(), equalTo("HttpFileSystemProvider"));
        assertThat(path.getFileSystem().provider().getScheme(), equalTo("http"));
    }

    @Test
    public void testHttpsPath() throws Exception
    {
        // GIVEN
        String httpsUrl = "https://localhost:4242/hello.txt";

        // WHEN
        Path path = Path.of(new URI(httpsUrl));

        // THEN
        assertThat(path.getFileSystem().getClass().getSimpleName(), equalTo("HttpFileSystem"));
        assertThat(path.getFileSystem().provider().getClass().getSimpleName(), equalTo("HttpsFileSystemProvider"));
        assertThat(path.getFileSystem().provider().getScheme(), equalTo("https"));
    }

    @Test
    public void testHttpSiblingString() throws Exception
    {
        // GIVEN
        String httpUrl = "http://localhost:4242/greeting/hello.txt";
        Path path = Path.of(new URI(httpUrl));

        // WHEN
        Path sibling = path.resolveSibling("bye.txt");

        // THEN
        assertThat(sibling.getFileSystem().getClass().getSimpleName(), equalTo("HttpFileSystem"));
        assertThat(sibling.getFileSystem().provider().getClass().getSimpleName(), equalTo("HttpFileSystemProvider"));
        assertThat(sibling.toString(), equalTo("http://localhost:4242/greeting/bye.txt"));
    }


    @Test
    public void testHttpsSiblingString() throws Exception
    {
        // GIVEN
        String httpUrl = "https://localhost:4242/greeting/hello.txt";
        Path path = Path.of(new URI(httpUrl));

        // WHEN
        Path sibling = path.resolveSibling("bye.txt");

        // THEN
        assertThat(sibling.getFileSystem().getClass().getSimpleName(), equalTo("HttpFileSystem"));
        assertThat(sibling.getFileSystem().provider().getClass().getSimpleName(), equalTo("HttpsFileSystemProvider"));
        assertThat(sibling.toString(), equalTo("https://localhost:4242/greeting/bye.txt"));
    }

    @Test
    public void shouldCreateFileSystemWithTruststoreAndKeystore() throws Exception
    {
        URI uri = URI.create("https://localhost:4244/hello.txt");
        Map<String, String> env = Map.of(
            TRUSTSTORE_PROPERTY_NAME, CLIENT_TRUST,
            TRUSTSTORE_PASSWORD_PROPERTY_NAME, PASSWORD,
            KEYSTORE_PROPERTY_NAME, CLIENT_KEYS,
            KEYSTORE_PASSWORD_PROPERTY_NAME, PASSWORD);

        try (FileSystem fs = FileSystems.newFileSystem(uri, env))
        {
            assertThat(fs.getPath(uri.toString()).toString(), equalTo("https://localhost:4244/hello.txt"));
        }
    }

    @Test
    public void shouldCreateFileSystemWithTruststoreAndKeystoreOfStoreType() throws Exception
    {
        URI uri = URI.create("https://localhost:4245/hello.txt");
        Map<String, String> env = Map.of(
            TRUSTSTORE_PROPERTY_NAME, CLIENT_TRUST_JKS,
            TRUSTSTORE_TYPE_PROPERTY_NAME, "JKS",
            TRUSTSTORE_PASSWORD_PROPERTY_NAME, PASSWORD,
            KEYSTORE_PROPERTY_NAME, CLIENT_KEYS_JKS,
            KEYSTORE_TYPE_PROPERTY_NAME, "JKS",
            KEYSTORE_PASSWORD_PROPERTY_NAME, PASSWORD);

        try (FileSystem fs = FileSystems.newFileSystem(uri, env))
        {
            assertThat(fs.getPath(uri.toString()).toString(), equalTo("https://localhost:4245/hello.txt"));
        }
    }

    @Test
    public void shouldFailNewFileSystemWhenTruststoreUnreadable() throws Exception
    {
        URI uri = URI.create("https://localhost:4246/hello.txt");
        Map<String, String> env = Map.of(
            TRUSTSTORE_PROPERTY_NAME, MISSING_STORE,
            TRUSTSTORE_PASSWORD_PROPERTY_NAME, PASSWORD);

        IOException failure = assertThrows(IOException.class, () -> FileSystems.newFileSystem(uri, env));

        assertThat(failure.getMessage(), containsString(TRUSTSTORE_PROPERTY_NAME));
    }

    @Test
    public void shouldFailNewFileSystemWhenKeystoreUnreadable() throws Exception
    {
        URI uri = URI.create("https://localhost:4247/hello.txt");
        Map<String, String> env = Map.of(
            KEYSTORE_PROPERTY_NAME, MISSING_STORE,
            KEYSTORE_PASSWORD_PROPERTY_NAME, PASSWORD);

        IOException failure = assertThrows(IOException.class, () -> FileSystems.newFileSystem(uri, env));

        assertThat(failure.getMessage(), containsString(KEYSTORE_PROPERTY_NAME));
    }

    @Test
    public void shouldFailNewFileSystemWhenTruststorePasswordWrong() throws Exception
    {
        URI uri = URI.create("https://localhost:4248/hello.txt");
        Map<String, String> env = Map.of(
            TRUSTSTORE_PROPERTY_NAME, CLIENT_TRUST,
            TRUSTSTORE_PASSWORD_PROPERTY_NAME, "wrong");

        IOException failure = assertThrows(IOException.class, () -> FileSystems.newFileSystem(uri, env));

        assertThat(failure.getMessage(), containsString(TRUSTSTORE_PASSWORD_PROPERTY_NAME));
    }

    @Test
    public void shouldFailNewFileSystemWhenKeystorePasswordWrong() throws Exception
    {
        URI uri = URI.create("https://localhost:4249/hello.txt");
        Map<String, String> env = Map.of(
            KEYSTORE_PROPERTY_NAME, CLIENT_KEYS,
            KEYSTORE_PASSWORD_PROPERTY_NAME, "wrong");

        IOException failure = assertThrows(IOException.class, () -> FileSystems.newFileSystem(uri, env));

        assertThat(failure.getMessage(), containsString(KEYSTORE_PASSWORD_PROPERTY_NAME));
    }

    @Test
    public void shouldFailNewFileSystemWhenTruststoreTypeUnknown() throws Exception
    {
        URI uri = URI.create("https://localhost:4250/hello.txt");
        Map<String, String> env = Map.of(
            TRUSTSTORE_PROPERTY_NAME, CLIENT_TRUST,
            TRUSTSTORE_TYPE_PROPERTY_NAME, "UNKNOWN",
            TRUSTSTORE_PASSWORD_PROPERTY_NAME, PASSWORD);

        IOException failure = assertThrows(IOException.class, () -> FileSystems.newFileSystem(uri, env));

        assertThat(failure.getMessage(), containsString(TRUSTSTORE_TYPE_PROPERTY_NAME));
    }

    @Test
    public void shouldFailNewFileSystemWhenKeystoreTypeUnknown() throws Exception
    {
        URI uri = URI.create("https://localhost:4251/hello.txt");
        Map<String, String> env = Map.of(
            KEYSTORE_PROPERTY_NAME, CLIENT_KEYS,
            KEYSTORE_TYPE_PROPERTY_NAME, "UNKNOWN",
            KEYSTORE_PASSWORD_PROPERTY_NAME, PASSWORD);

        IOException failure = assertThrows(IOException.class, () -> FileSystems.newFileSystem(uri, env));

        assertThat(failure.getMessage(), containsString(KEYSTORE_TYPE_PROPERTY_NAME));
    }

    @Test
    public void shouldCreateFileSystemAfterFailedNewFileSystem() throws Exception
    {
        URI uri = URI.create("https://localhost:4252/hello.txt");

        assertThrows(IOException.class, () -> FileSystems.newFileSystem(uri, Map.of(TRUSTSTORE_PROPERTY_NAME, MISSING_STORE)));

        try (FileSystem fs = FileSystems.newFileSystem(uri, Map.of()))
        {
            assertThat(fs.getPath(uri.toString()).toString(), equalTo("https://localhost:4252/hello.txt"));
        }
    }

    @Test
    public void shouldFailReadWhenServerUnavailableOnFirstRead() throws Exception
    {
        int port;
        try (ServerSocket socket = new ServerSocket(0))
        {
            port = socket.getLocalPort();
        }
        URI uri = URI.create("http://localhost:%d/hello.txt".formatted(port));

        try (FileSystem fs = FileSystems.newFileSystem(uri, Map.of()))
        {
            Path path = fs.getPath(uri.toString());

            IOException failure = assertThrows(IOException.class, () -> Files.readString(path));
            assertThat(failure.getMessage(), containsString(uri.toString()));
            assertThrows(IOException.class, () -> Files.readAllBytes(path));
        }
    }

    @Test
    public void shouldFailReadWhenFirstResponseIsServerError() throws Exception
    {
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/hello.txt", exchange ->
        {
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
        });
        server.start();

        try
        {
            URI uri = URI.create("http://localhost:%d/hello.txt".formatted(server.getAddress().getPort()));
            try (FileSystem fs = FileSystems.newFileSystem(uri, Map.of()))
            {
                Path path = fs.getPath(uri.toString());

                IOException failure = assertThrows(IOException.class, () -> Files.readString(path));
                assertThat(failure.getMessage(), containsString(uri.toString()));
            }
        }
        finally
        {
            server.stop(0);
        }
    }

    @Test
    public void shouldKeepContentWhenLaterReadFails() throws Exception
    {
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/hello.txt", exchange ->
        {
            byte[] body = "Hello World!".getBytes();
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody())
            {
                out.write(body);
            }
        });
        server.start();
        URI uri = URI.create("http://localhost:%d/hello.txt".formatted(server.getAddress().getPort()));

        try (FileSystem fs = FileSystems.newFileSystem(uri, Map.of()))
        {
            Path path = fs.getPath(uri.toString());

            String first = Files.readString(path);
            server.stop(0);
            String second = Files.readString(path);

            assertThat(first, equalTo("Hello World!"));
            assertThat(second, equalTo("Hello World!"));
        }
    }

    @Test
    public void shouldCancelWatchKeyBeforeWatching() throws Exception
    {
        URI uri = URI.create("http://localhost:4243/hello.txt");
        try (FileSystem fs = FileSystems.newFileSystem(uri, Map.of(POLL_INTERVAL_PROPERTY_NAME, "PT1H")))
        {
            Path path = fs.getPath(uri.toString());

            for (int attempt = 0; attempt < 100; attempt++)
            {
                try (WatchService watcher = fs.newWatchService())
                {
                    WatchKey key = path.register(watcher, ENTRY_MODIFY);
                    key.cancel();

                    assertThat(key.isValid(), equalTo(false));
                    assertThat(key.reset(), equalTo(false));
                }
            }
        }
    }
}
