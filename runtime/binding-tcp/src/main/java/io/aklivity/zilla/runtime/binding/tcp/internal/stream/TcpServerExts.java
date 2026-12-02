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
package io.aklivity.zilla.runtime.binding.tcp.internal.stream;

import static java.util.stream.Collectors.toList;

import java.nio.channels.ServerSocketChannel;
import java.util.List;
import java.util.ServiceLoader;
import java.util.ServiceLoader.Provider;

import io.aklivity.zilla.runtime.binding.tcp.ext.TcpServerExtSpi;
import io.aklivity.zilla.runtime.engine.EngineContext;

public final class TcpServerExts
{
    private final List<TcpServerExtSpi> extensions;

    public static TcpServerExts load()
    {
        return new TcpServerExts(ServiceLoader.load(TcpServerExtSpi.class).stream()
                .map(Provider::get)
                .collect(toList()));
    }

    public TcpServerExts(
        List<TcpServerExtSpi> extensions)
    {
        this.extensions = extensions;
    }

    void onOpened(
        EngineContext context,
        ServerSocketChannel listener)
    {
        extensions.forEach(extension -> extension.onOpened(context, listener));
    }

    void onBound(
        EngineContext context,
        ServerSocketChannel listener)
    {
        extensions.forEach(extension -> extension.onBound(context, listener));
    }

    void onClosed(
        EngineContext context,
        ServerSocketChannel listener)
    {
        extensions.forEach(extension -> extension.onClosed(context, listener));
    }
}
