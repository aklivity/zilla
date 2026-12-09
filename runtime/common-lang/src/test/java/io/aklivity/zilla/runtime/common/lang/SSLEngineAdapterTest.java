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
package io.aklivity.zilla.runtime.common.lang;

import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiFunction;

import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLEngineResult;
import javax.net.ssl.SSLEngineResult.HandshakeStatus;
import javax.net.ssl.SSLEngineResult.Status;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLParameters;

import org.junit.jupiter.api.Test;

public class SSLEngineAdapterTest
{
    private static final TlsFixture FIXTURE = new TlsFixture();
    private static final int CAPACITY = 64 * 1024;

    @Test
    public void shouldAdaptPlainEngineOnce()
    {
        final SSLEngine engine = FIXTURE.server("TLSv1.3");

        final SSLEngineEx adapter = SSLEngineEx.of(engine);

        assertNotSame(engine, adapter);
        assertSame(adapter, SSLEngineEx.of(adapter));
    }

    @Test
    public void shouldExchangeDataTls13NativeSegments() throws Exception
    {
        shouldExchangeData("TLSv1.3", true);
    }

    @Test
    public void shouldExchangeDataTls13HeapSegments() throws Exception
    {
        shouldExchangeData("TLSv1.3", false);
    }

    @Test
    public void shouldExchangeDataTls12NativeSegments() throws Exception
    {
        shouldExchangeData("TLSv1.2", true);
    }

    @Test
    public void shouldExchangeDataTls12HeapSegments() throws Exception
    {
        shouldExchangeData("TLSv1.2", false);
    }

    @Test
    public void shouldReportBufferOverflowWhenWrapDestinationTooSmall() throws Exception
    {
        final Pipe pipe = new Pipe("TLSv1.3", true);
        pipe.handshake();
        pipe.plain.copyFrom(MemorySegment.ofArray(payload(64)));

        final SSLEngineResult result = pipe.client.wrap(pipe.plain, 0L, 64, pipe.toServer, 0L, 100);

        assertEquals(Status.BUFFER_OVERFLOW, result.getStatus());
        assertEquals(0, result.bytesConsumed());
        assertEquals(0, result.bytesProduced());
    }

    @Test
    public void shouldReportBufferOverflowWhenUnwrapDestinationTooSmall() throws Exception
    {
        final Pipe pipe = new Pipe("TLSv1.3", false);
        pipe.handshake();
        final int record = pipe.clientWrite(payload(64));

        final SSLEngineResult result = pipe.server.unwrap(pipe.toServer, 0L, record, pipe.app, 0L, 10);

        assertEquals(Status.BUFFER_OVERFLOW, result.getStatus());
        assertEquals(0, result.bytesConsumed());
        assertEquals(0, result.bytesProduced());
    }

    @Test
    public void shouldReportBufferUnderflowForPartialRecord() throws Exception
    {
        final Pipe pipe = new Pipe("TLSv1.3", true);
        pipe.handshake();
        final byte[] payload = payload(200);
        final int record = pipe.clientWrite(payload);

        final SSLEngineResult partial = pipe.server.unwrap(pipe.toServer, 0L, record - 1, pipe.app, 0L, CAPACITY);
        final SSLEngineResult whole = pipe.server.unwrap(pipe.toServer, 0L, record, pipe.app, 0L, CAPACITY);

        assertEquals(Status.BUFFER_UNDERFLOW, partial.getStatus());
        assertEquals(0, partial.bytesConsumed());
        assertEquals(Status.OK, whole.getStatus());
        assertEquals(record, whole.bytesConsumed());
        assertArrayEquals(payload, pipe.appBytes(whole.bytesProduced()));
    }

    @Test
    public void shouldUnwrapOneRecordPerCall() throws Exception
    {
        final Pipe pipe = new Pipe("TLSv1.3", true);
        pipe.handshake();
        final byte[] first = payload(100);
        final byte[] second = payload(300);
        final int firstRecord = pipe.clientWrite(first);
        final int secondRecord = pipe.clientWrite(second);

        final SSLEngineResult one = pipe.server.unwrap(pipe.toServer, 0L, pipe.toServerLength, pipe.app, 0L, CAPACITY);
        final byte[] oneBytes = pipe.appBytes(one.bytesProduced());
        final SSLEngineResult two = pipe.server.unwrap(pipe.toServer, firstRecord, secondRecord, pipe.app, 0L, CAPACITY);

        assertEquals(firstRecord, one.bytesConsumed());
        assertArrayEquals(first, oneBytes);
        assertEquals(secondRecord, two.bytesConsumed());
        assertArrayEquals(second, pipe.appBytes(two.bytesProduced()));
    }

    @Test
    public void shouldLimitWrapToOneRecordOfApplicationData() throws Exception
    {
        final Pipe pipe = new Pipe("TLSv1.3", false);
        pipe.handshake();
        final byte[] payload = payload(40_000);
        pipe.plain.copyFrom(MemorySegment.ofArray(payload));

        final SSLEngineResult result = pipe.client.wrap(pipe.plain, 0L, payload.length, pipe.toServer, 0L, CAPACITY);

        assertEquals(Status.OK, result.getStatus());
        assertTrue(result.bytesConsumed() > 0);
        assertTrue(result.bytesConsumed() <= pipe.client.getSession().getApplicationBufferSize());
        assertTrue(result.bytesProduced() > result.bytesConsumed());
    }

    @Test
    public void shouldCloseOutboundAndInbound() throws Exception
    {
        final Pipe pipe = new Pipe("TLSv1.3", true);
        pipe.handshake();

        pipe.server.closeOutbound();
        assertEquals(HandshakeStatus.NEED_WRAP, pipe.server.getHandshakeStatus());
        final SSLEngineResult wrapped = pipe.server.wrap(pipe.plain, 0L, 0, pipe.toClient, 0L, CAPACITY);
        final SSLEngineResult unwrapped = pipe.client.unwrap(pipe.toClient, 0L, wrapped.bytesProduced(), pipe.app, 0L, CAPACITY);

        assertEquals(Status.CLOSED, wrapped.getStatus());
        assertTrue(wrapped.bytesProduced() > 0);
        assertTrue(pipe.server.isOutboundDone());
        assertEquals(Status.CLOSED, unwrapped.getStatus());
        assertTrue(pipe.client.isInboundDone());
        assertFalse(pipe.client.isOutboundDone());
        pipe.client.closeInbound();
    }

    @Test
    public void shouldDelegateEngineConfiguration() throws Exception
    {
        final SSLEngine engine = FIXTURE.server("TLSv1.3");
        final SSLEngineEx adapter = SSLEngineEx.of(engine);

        adapter.setEnabledProtocols(new String[] { "TLSv1.2" });
        adapter.setEnabledCipherSuites(Arrays.copyOf(adapter.getSupportedCipherSuites(), 2));
        adapter.setNeedClientAuth(true);
        adapter.setWantClientAuth(true);
        adapter.setEnableSessionCreation(false);
        adapter.setUseClientMode(false);
        final SSLParameters parameters = adapter.getSSLParameters();
        parameters.setProtocols(new String[] { "TLSv1.2", "TLSv1.3" });
        adapter.setSSLParameters(parameters);
        final BiFunction<SSLEngine, List<String>, String> selector = (e, protocols) -> "h2";
        adapter.setHandshakeApplicationProtocolSelector(selector);

        assertArrayEquals(engine.getEnabledProtocols(), adapter.getEnabledProtocols());
        assertArrayEquals(engine.getSupportedProtocols(), adapter.getSupportedProtocols());
        assertArrayEquals(engine.getEnabledCipherSuites(), adapter.getEnabledCipherSuites());
        assertEquals(2, adapter.getEnabledCipherSuites().length);
        assertEquals(engine.getNeedClientAuth(), adapter.getNeedClientAuth());
        assertEquals(engine.getWantClientAuth(), adapter.getWantClientAuth());
        assertFalse(adapter.getEnableSessionCreation());
        assertFalse(adapter.getUseClientMode());
        assertSame(selector, adapter.getHandshakeApplicationProtocolSelector());
        assertSame(engine.getSession(), adapter.getSession());
        assertNull(adapter.getHandshakeSession());
        assertNull(adapter.getApplicationProtocol());
        assertNull(adapter.getHandshakeApplicationProtocol());
        assertEquals(engine.getPeerHost(), adapter.getPeerHost());
        assertEquals(engine.getPeerPort(), adapter.getPeerPort());
        assertEquals(engine.getHandshakeStatus(), adapter.getHandshakeStatus());
        assertFalse(adapter.isInboundDone());
        assertFalse(adapter.isOutboundDone());
        assertNull(adapter.getDelegatedTask());
    }

    @Test
    public void shouldDelegateByteBufferMethods() throws Exception
    {
        final SSLEngine client = FIXTURE.client("TLSv1.3");
        final SSLEngine server = FIXTURE.server("TLSv1.3");
        final SSLEngineEx adaptedClient = SSLEngineEx.of(client);
        final SSLEngineEx adaptedServer = SSLEngineEx.of(server);
        final ByteBuffer toServer = ByteBuffer.allocate(CAPACITY);
        final ByteBuffer toClient = ByteBuffer.allocate(CAPACITY);
        final ByteBuffer app = ByteBuffer.allocate(CAPACITY);
        final ByteBuffer empty = ByteBuffer.allocate(0);

        adaptedClient.beginHandshake();
        adaptedServer.beginHandshake();
        for (int i = 0; i < 100 && !(done(adaptedClient) && done(adaptedServer)); i++)
        {
            pump(adaptedClient, empty, toClient, toServer, app);
            pump(adaptedServer, empty, toServer, toClient, app);
        }

        toServer.clear();
        toClient.clear();
        app.clear();

        final ByteBuffer message = ByteBuffer.wrap(payload(50));
        final SSLEngineResult wrapped = adaptedClient.wrap(new ByteBuffer[] { message }, 0, 1, toServer);
        toServer.flip();
        final SSLEngineResult unwrapped = adaptedServer.unwrap(toServer, new ByteBuffer[] { app }, 0, 1);

        assertEquals(50, wrapped.bytesConsumed());
        assertEquals(50, unwrapped.bytesProduced());
        assertEquals(wrapped.bytesProduced(), unwrapped.bytesConsumed());
    }

    private static void pump(
        SSLEngine engine,
        ByteBuffer empty,
        ByteBuffer in,
        ByteBuffer out,
        ByteBuffer app) throws SSLException
    {
        HandshakeStatus status = engine.getHandshakeStatus();
        while (status == HandshakeStatus.NEED_TASK)
        {
            Runnable task;
            while ((task = engine.getDelegatedTask()) != null)
            {
                task.run();
            }
            status = engine.getHandshakeStatus();
        }

        if (status == HandshakeStatus.NEED_WRAP)
        {
            engine.wrap(empty, out);
        }
        else if (status == HandshakeStatus.NEED_UNWRAP && in.position() > 0)
        {
            in.flip();
            engine.unwrap(in, app);
            in.compact();
            app.clear();
        }
    }

    private static boolean done(
        SSLEngine engine)
    {
        return engine.getHandshakeStatus() == HandshakeStatus.NOT_HANDSHAKING;
    }

    private static void shouldExchangeData(
        String protocol,
        boolean nativeSegments) throws Exception
    {
        final Pipe pipe = new Pipe(protocol, nativeSegments);
        pipe.handshake();

        for (int size : new int[] { 1, 100, 1400, 16000 })
        {
            final byte[] request = payload(size);
            final int requestRecord = pipe.clientWrite(request);
            final SSLEngineResult unwrapped = pipe.server.unwrap(pipe.toServer, 0L, requestRecord, pipe.app, 0L, CAPACITY);
            assertEquals(Status.OK, unwrapped.getStatus());
            assertEquals(HandshakeStatus.NOT_HANDSHAKING, unwrapped.getHandshakeStatus());
            assertEquals(requestRecord, unwrapped.bytesConsumed());
            assertArrayEquals(request, pipe.appBytes(unwrapped.bytesProduced()));
            pipe.toServerLength = 0;

            final byte[] response = payload(size + 7);
            final int responseRecord = pipe.serverWrite(response);
            final SSLEngineResult read = pipe.client.unwrap(pipe.toClient, 0L, responseRecord, pipe.app, 0L, CAPACITY);
            assertEquals(Status.OK, read.getStatus());
            assertEquals(responseRecord, read.bytesConsumed());
            assertArrayEquals(response, pipe.appBytes(read.bytesProduced()));
            pipe.toClientLength = 0;
        }
    }

    private static byte[] payload(
        int size)
    {
        final byte[] bytes = new byte[size];
        for (int i = 0; i < size; i++)
        {
            bytes[i] = (byte) (i * 7 + 3);
        }
        return bytes;
    }

    private static final class Pipe
    {
        final SSLEngineEx client;
        final SSLEngineEx server;
        final MemorySegment toServer;
        final MemorySegment toClient;
        final MemorySegment plain;
        final MemorySegment app;

        int toServerLength;
        int toClientLength;

        Pipe(
            String protocol,
            boolean nativeSegments)
        {
            this.client = SSLEngineEx.of(FIXTURE.client(protocol));
            this.server = SSLEngineEx.of(FIXTURE.server(protocol));
            this.toServer = segment(nativeSegments);
            this.toClient = segment(nativeSegments);
            this.plain = segment(nativeSegments);
            this.app = segment(nativeSegments);
        }

        void handshake() throws SSLException
        {
            client.beginHandshake();
            server.beginHandshake();

            for (int i = 0; i < 100 && !(done(client) && done(server) && toServerLength == 0 && toClientLength == 0); i++)
            {
                stepClient();
                stepServer();
            }

            assertTrue(done(client) && done(server));
        }

        int clientWrite(
            byte[] payload) throws SSLException
        {
            plain.copyFrom(MemorySegment.ofArray(payload));
            final SSLEngineResult result =
                client.wrap(plain, 0L, payload.length, toServer, toServerLength, CAPACITY - toServerLength);
            assertEquals(Status.OK, result.getStatus());
            assertEquals(payload.length, result.bytesConsumed());
            toServerLength += result.bytesProduced();
            return result.bytesProduced();
        }

        int serverWrite(
            byte[] payload) throws SSLException
        {
            plain.copyFrom(MemorySegment.ofArray(payload));
            final SSLEngineResult result =
                server.wrap(plain, 0L, payload.length, toClient, toClientLength, CAPACITY - toClientLength);
            assertEquals(Status.OK, result.getStatus());
            assertEquals(payload.length, result.bytesConsumed());
            toClientLength += result.bytesProduced();
            return result.bytesProduced();
        }

        byte[] appBytes(
            int length)
        {
            final byte[] bytes = new byte[length];
            MemorySegment.copy(app, JAVA_BYTE, 0L, bytes, 0, length);
            return bytes;
        }

        private void stepClient() throws SSLException
        {
            runTasks(client);
            final HandshakeStatus status = client.getHandshakeStatus();

            if (status == HandshakeStatus.NEED_WRAP)
            {
                final SSLEngineResult result =
                    client.wrap(plain, 0L, 0, toServer, toServerLength, CAPACITY - toServerLength);
                toServerLength += result.bytesProduced();
            }
            else if (toClientLength > 0)
            {
                final SSLEngineResult result = client.unwrap(toClient, 0L, toClientLength, app, 0L, CAPACITY);
                toClientLength = shift(toClient, result.bytesConsumed(), toClientLength);
            }
        }

        private void stepServer() throws SSLException
        {
            runTasks(server);
            final HandshakeStatus status = server.getHandshakeStatus();

            if (status == HandshakeStatus.NEED_WRAP)
            {
                final SSLEngineResult result =
                    server.wrap(plain, 0L, 0, toClient, toClientLength, CAPACITY - toClientLength);
                toClientLength += result.bytesProduced();
            }
            else if (toServerLength > 0)
            {
                final SSLEngineResult result = server.unwrap(toServer, 0L, toServerLength, app, 0L, CAPACITY);
                toServerLength = shift(toServer, result.bytesConsumed(), toServerLength);
            }
        }

        private static int shift(
            MemorySegment buffer,
            int consumed,
            int length)
        {
            MemorySegment.copy(buffer, consumed, buffer, 0L, length - consumed);
            return length - consumed;
        }

        private static void runTasks(
            SSLEngine engine)
        {
            Runnable task;
            while ((task = engine.getDelegatedTask()) != null)
            {
                task.run();
            }
        }

        private static MemorySegment segment(
            boolean nativeSegment)
        {
            return nativeSegment ? Arena.ofAuto().allocate(CAPACITY) : MemorySegment.ofArray(new byte[CAPACITY]);
        }

        private static boolean done(
            SSLEngine engine)
        {
            return engine.getHandshakeStatus() == HandshakeStatus.NOT_HANDSHAKING;
        }
    }
}
