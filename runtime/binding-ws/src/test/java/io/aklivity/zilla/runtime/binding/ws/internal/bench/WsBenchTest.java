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
package io.aklivity.zilla.runtime.binding.ws.internal.bench;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.aklivity.zilla.runtime.binding.ws.internal.bench.WsClientBM.Messaging;
import io.aklivity.zilla.runtime.binding.ws.internal.bench.WsServerBM.Pinging;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class WsBenchTest
{
    @Test
    public void shouldEchoTextMessagesThroughServer() throws Exception
    {
        final WsServerBM.Messaging fixture = new WsServerBM.Messaging();
        fixture.type = "text";
        fixture.payload = 1000;
        fixture.frames = 1;

        exchange(fixture);
    }

    @Test
    public void shouldEchoBinaryMessagesThroughServer() throws Exception
    {
        final WsServerBM.Messaging fixture = new WsServerBM.Messaging();
        fixture.type = "binary";
        fixture.payload = 125;
        fixture.frames = 1;

        exchange(fixture);
    }

    @Test
    public void shouldEchoFragmentedMessagesThroughServer() throws Exception
    {
        final WsServerBM.Messaging fixture = new WsServerBM.Messaging();
        fixture.type = "binary";
        fixture.payload = 10000;
        fixture.frames = 4;

        exchange(fixture);
    }

    @Test
    public void shouldPongPingsThroughServer() throws Exception
    {
        exchange(new Pinging());
    }

    @Test
    public void shouldEchoTextMessagesThroughClient() throws Exception
    {
        final Messaging fixture = new Messaging();
        fixture.type = "text";
        fixture.payload = 1000;
        fixture.frames = 1;

        exchange(fixture);
    }

    @Test
    public void shouldEchoBinaryMessagesThroughClient() throws Exception
    {
        final Messaging fixture = new Messaging();
        fixture.type = "binary";
        fixture.payload = 125;
        fixture.frames = 1;

        exchange(fixture);
    }

    @Test
    public void shouldEchoFragmentedMessagesThroughClient() throws Exception
    {
        final Messaging fixture = new Messaging();
        fixture.type = "binary";
        fixture.payload = 10000;
        fixture.frames = 4;

        exchange(fixture);
    }

    @Test
    public void shouldScanFramesAcrossBoundaries()
    {
        final byte[] frame = WsWire.frame(WsWire.FIN | WsWire.BINARY, WsWire.payload(WsWire.BINARY, 300), false);
        final byte[] empty = WsWire.frame(WsWire.FIN | WsWire.PONG, new byte[0], false);
        final WsScanner scanner = new WsScanner();

        for (byte[] bytes : new byte[][] {frame, empty})
        {
            final UnsafeBufferEx buffer = new UnsafeBufferEx(bytes);
            for (int index = 0; index < bytes.length; index++)
            {
                scanner.scan(buffer, index, index + 1);
            }
        }

        assertEquals(2, scanner.frames());
        assertEquals(1, scanner.controlFrames());
        assertEquals(300L, scanner.payloadBytes());
    }

    private static void exchange(
        WsServerBM.Fixture fixture) throws Exception
    {
        try
        {
            fixture.init();
            fixture.exchange();
            fixture.exchange();
        }
        catch (Exception | Error ex)
        {
            try
            {
                fixture.destroy();
            }
            catch (Exception suppressed)
            {
                ex.addSuppressed(suppressed);
            }

            throw ex;
        }

        fixture.destroy();
    }

    private static void exchange(
        Messaging fixture) throws Exception
    {
        try
        {
            fixture.init();
            fixture.exchange();
            fixture.exchange();
        }
        catch (Exception | Error ex)
        {
            try
            {
                fixture.destroy();
            }
            catch (Exception suppressed)
            {
                ex.addSuppressed(suppressed);
            }

            throw ex;
        }

        fixture.destroy();
    }
}
