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
package io.aklivity.zilla.runtime.binding.tcp.internal;

import static org.junit.Assert.assertEquals;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.channels.ServerSocketChannel;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.rules.TestRule;
import org.junit.runners.model.Statement;

import io.aklivity.zilla.runtime.binding.tcp.ext.TcpServerExtSpi;
import io.aklivity.zilla.runtime.engine.EngineContext;

public final class RecordingTcpServerExt implements TcpServerExtSpi
{
    public static final TestRule RULE = (base, description) -> new Statement()
    {
        @Override
        public void evaluate() throws Throwable
        {
            arm();
            try
            {
                base.evaluate();
            }
            finally
            {
                disarm();
            }

            assertEquals("every opened listener is closed", count("opened"), count("closed"));
        }
    };

    private static final List<Call> CALLS = new CopyOnWriteArrayList<>();

    private static volatile boolean armed;

    public record Call(
        String event,
        int index,
        String thread,
        int port)
    {
    }

    public static void arm()
    {
        CALLS.clear();
        armed = true;
    }

    public static void disarm()
    {
        armed = false;
    }

    public static List<Call> calls(
        String event)
    {
        return CALLS.stream().filter(call -> call.event().equals(event)).toList();
    }

    private static int count(
        String event)
    {
        return calls(event).size();
    }

    @Override
    public void onOpened(
        EngineContext context,
        ServerSocketChannel listener)
    {
        record("opened", context, listener);
    }

    @Override
    public void onBound(
        EngineContext context,
        ServerSocketChannel listener)
    {
        record("bound", context, listener);
    }

    @Override
    public void onClosed(
        EngineContext context,
        ServerSocketChannel listener)
    {
        record("closed", context, listener);
    }

    private static void record(
        String event,
        EngineContext context,
        ServerSocketChannel listener)
    {
        if (armed)
        {
            CALLS.add(new Call(event, context.index(), Thread.currentThread().getName(), localPort(listener)));
        }
    }

    private static int localPort(
        ServerSocketChannel listener)
    {
        int port = -1;

        try
        {
            if (listener.isOpen() && listener.getLocalAddress() != null)
            {
                port = ((InetSocketAddress) listener.getLocalAddress()).getPort();
            }
        }
        catch (IOException ex)
        {
            throw new UncheckedIOException(ex);
        }

        return port;
    }
}
