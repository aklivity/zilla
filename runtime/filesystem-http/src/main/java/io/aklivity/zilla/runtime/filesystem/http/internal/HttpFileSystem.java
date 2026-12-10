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
package io.aklivity.zilla.runtime.filesystem.http.internal;

import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.AUTHORIZATION_PROPERTY_NAME;
import static java.net.http.HttpClient.Redirect.NORMAL;
import static java.net.http.HttpClient.Version.HTTP_2;
import static java.util.Objects.requireNonNull;

import java.net.URI;
import java.net.http.HttpClient;
import java.nio.file.FileStore;
import java.nio.file.FileSystem;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.attribute.UserPrincipalLookupService;
import java.time.Duration;
import java.util.Map;
import java.util.Set;

import javax.net.ssl.SSLContext;

import io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment;

public final class HttpFileSystem extends FileSystem
{
    private static final String HTTP_PATH_SEPARATOR = "/";

    private final HttpFileSystemProvider provider;
    private final URI root;
    private final HttpFilesystemEnvironment env;
    private final HttpClient client;
    private final String authorization;
    private final Duration waitInterval;

    HttpFileSystem(
        HttpFileSystemProvider provider,
        URI root,
        Map<String, ?> env,
        SSLContext sslContext)
    {
        this.provider = provider;
        this.root = root;
        this.env =  HttpFilesystemEnvironment.of(env);

        HttpClient.Builder builder = HttpClient.newBuilder()
            .version(HTTP_2)
            .followRedirects(NORMAL);

        if (sslContext != null)
        {
            builder.sslContext(sslContext);
        }

        this.client = builder.build();
        this.authorization = (String) env.get(AUTHORIZATION_PROPERTY_NAME);
        this.waitInterval = this.env.waitInterval();
    }

    public String authorization()
    {
        return authorization;
    }

    @Override
    public HttpFileSystemProvider provider()
    {
        return provider;
    }

    @Override
    public void close()
    {
        provider.closeFileSystem(root);
    }

    @Override
    public boolean isOpen()
    {
        return true;
    }

    @Override
    public boolean isReadOnly()
    {
        return true;
    }

    @Override
    public String getSeparator()
    {
        return HTTP_PATH_SEPARATOR;
    }

    @Override
    public Iterable<Path> getRootDirectories()
    {
        throw new UnsupportedOperationException("not implemented");
    }

    @Override
    public Iterable<FileStore> getFileStores()
    {
        throw new UnsupportedOperationException("not implemented");
    }

    @Override
    public Set<String> supportedFileAttributeViews()
    {
        throw new UnsupportedOperationException("not implemented");
    }

    @Override
    public Path getPath(
        String first,
        String... more)
    {
        requireNonNull(first);
        requireNonNull(more);

        String path = more.length > 0
            ? first + HTTP_PATH_SEPARATOR + String.join(HTTP_PATH_SEPARATOR, more)
            : first;

        return getPath(URI.create(path));
    }

    public HttpPath getPath(
        URI uri)
    {
        return new HttpPath(this, uri);
    }

    @Override
    public PathMatcher getPathMatcher(
        String syntaxAndPattern)
    {
        throw new UnsupportedOperationException("not implemented");
    }

    @Override
    public UserPrincipalLookupService getUserPrincipalLookupService()
    {
        throw new UnsupportedOperationException("not implemented");
    }

    @Override
    public HttpWatchService newWatchService()
    {
        return new HttpWatchService(env);
    }

    HttpClient client()
    {
        return client;
    }

    Duration waitInterval()
    {
        return waitInterval;
    }
}
