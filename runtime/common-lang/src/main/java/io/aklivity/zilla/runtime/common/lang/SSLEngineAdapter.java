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

import java.lang.foreign.MemorySegment;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.function.BiFunction;

import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLEngineResult;
import javax.net.ssl.SSLEngineResult.HandshakeStatus;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;

final class SSLEngineAdapter extends SSLEngineEx
{
    private final SSLEngine delegate;

    private ByteBuffer inNet;
    private ByteBuffer outNet;
    private ByteBuffer inApp;
    private ByteBuffer outApp;
    private MemorySegment inNetSegment;
    private MemorySegment outNetSegment;
    private MemorySegment inAppSegment;
    private MemorySegment outAppSegment;

    SSLEngineAdapter(
        SSLEngine delegate)
    {
        this.delegate = delegate;
        resize();
    }

    @Override
    public SSLEngineResult wrap(
        MemorySegment src,
        long srcOffset,
        int srcLength,
        MemorySegment dst,
        long dstOffset,
        int dstLength) throws SSLException
    {
        final int consumable = Math.min(srcLength, inApp.capacity());
        MemorySegment.copy(src, JAVA_BYTE, srcOffset, inAppSegment, JAVA_BYTE, 0L, consumable);
        inApp.clear().limit(consumable);
        outNet.clear().limit(Math.min(dstLength, outNet.capacity()));

        final SSLEngineResult result = delegate.wrap(inApp, outNet);

        MemorySegment.copy(outNetSegment, JAVA_BYTE, 0L, dst, JAVA_BYTE, dstOffset, result.bytesProduced());
        resizeIfFinished(result);

        return result;
    }

    @Override
    public SSLEngineResult unwrap(
        MemorySegment src,
        long srcOffset,
        int srcLength,
        MemorySegment dst,
        long dstOffset,
        int dstLength) throws SSLException
    {
        final int consumable = Math.min(srcLength, inNet.capacity());
        MemorySegment.copy(src, JAVA_BYTE, srcOffset, inNetSegment, JAVA_BYTE, 0L, consumable);
        inNet.clear().limit(consumable);
        outApp.clear().limit(Math.min(dstLength, outApp.capacity()));

        final SSLEngineResult result = delegate.unwrap(inNet, outApp);

        MemorySegment.copy(outAppSegment, JAVA_BYTE, 0L, dst, JAVA_BYTE, dstOffset, result.bytesProduced());
        resizeIfFinished(result);

        return result;
    }

    @Override
    public SSLEngineResult wrap(
        ByteBuffer src,
        ByteBuffer dst) throws SSLException
    {
        return delegate.wrap(src, dst);
    }

    @Override
    public SSLEngineResult wrap(
        ByteBuffer[] srcs,
        ByteBuffer dst) throws SSLException
    {
        return delegate.wrap(srcs, dst);
    }

    @Override
    public SSLEngineResult wrap(
        ByteBuffer[] srcs,
        int offset,
        int length,
        ByteBuffer dst) throws SSLException
    {
        return delegate.wrap(srcs, offset, length, dst);
    }

    @Override
    public SSLEngineResult unwrap(
        ByteBuffer src,
        ByteBuffer dst) throws SSLException
    {
        return delegate.unwrap(src, dst);
    }

    @Override
    public SSLEngineResult unwrap(
        ByteBuffer src,
        ByteBuffer[] dsts) throws SSLException
    {
        return delegate.unwrap(src, dsts);
    }

    @Override
    public SSLEngineResult unwrap(
        ByteBuffer src,
        ByteBuffer[] dsts,
        int offset,
        int length) throws SSLException
    {
        return delegate.unwrap(src, dsts, offset, length);
    }

    @Override
    public Runnable getDelegatedTask()
    {
        return delegate.getDelegatedTask();
    }

    @Override
    public void closeInbound() throws SSLException
    {
        delegate.closeInbound();
    }

    @Override
    public boolean isInboundDone()
    {
        return delegate.isInboundDone();
    }

    @Override
    public void closeOutbound()
    {
        delegate.closeOutbound();
    }

    @Override
    public boolean isOutboundDone()
    {
        return delegate.isOutboundDone();
    }

    @Override
    public String[] getSupportedCipherSuites()
    {
        return delegate.getSupportedCipherSuites();
    }

    @Override
    public String[] getEnabledCipherSuites()
    {
        return delegate.getEnabledCipherSuites();
    }

    @Override
    public void setEnabledCipherSuites(
        String[] suites)
    {
        delegate.setEnabledCipherSuites(suites);
    }

    @Override
    public String[] getSupportedProtocols()
    {
        return delegate.getSupportedProtocols();
    }

    @Override
    public String[] getEnabledProtocols()
    {
        return delegate.getEnabledProtocols();
    }

    @Override
    public void setEnabledProtocols(
        String[] protocols)
    {
        delegate.setEnabledProtocols(protocols);
    }

    @Override
    public SSLSession getSession()
    {
        return delegate.getSession();
    }

    @Override
    public SSLSession getHandshakeSession()
    {
        return delegate.getHandshakeSession();
    }

    @Override
    public void beginHandshake() throws SSLException
    {
        delegate.beginHandshake();
    }

    @Override
    public HandshakeStatus getHandshakeStatus()
    {
        return delegate.getHandshakeStatus();
    }

    @Override
    public void setUseClientMode(
        boolean mode)
    {
        delegate.setUseClientMode(mode);
    }

    @Override
    public boolean getUseClientMode()
    {
        return delegate.getUseClientMode();
    }

    @Override
    public void setNeedClientAuth(
        boolean need)
    {
        delegate.setNeedClientAuth(need);
    }

    @Override
    public boolean getNeedClientAuth()
    {
        return delegate.getNeedClientAuth();
    }

    @Override
    public void setWantClientAuth(
        boolean want)
    {
        delegate.setWantClientAuth(want);
    }

    @Override
    public boolean getWantClientAuth()
    {
        return delegate.getWantClientAuth();
    }

    @Override
    public void setEnableSessionCreation(
        boolean flag)
    {
        delegate.setEnableSessionCreation(flag);
    }

    @Override
    public boolean getEnableSessionCreation()
    {
        return delegate.getEnableSessionCreation();
    }

    @Override
    public SSLParameters getSSLParameters()
    {
        return delegate.getSSLParameters();
    }

    @Override
    public void setSSLParameters(
        SSLParameters parameters)
    {
        delegate.setSSLParameters(parameters);
    }

    @Override
    public String getApplicationProtocol()
    {
        return delegate.getApplicationProtocol();
    }

    @Override
    public String getHandshakeApplicationProtocol()
    {
        return delegate.getHandshakeApplicationProtocol();
    }

    @Override
    public String getPeerHost()
    {
        return delegate.getPeerHost();
    }

    @Override
    public int getPeerPort()
    {
        return delegate.getPeerPort();
    }

    @Override
    public void setHandshakeApplicationProtocolSelector(
        BiFunction<SSLEngine, List<String>, String> selector)
    {
        delegate.setHandshakeApplicationProtocolSelector(selector);
    }

    @Override
    public BiFunction<SSLEngine, List<String>, String> getHandshakeApplicationProtocolSelector()
    {
        return delegate.getHandshakeApplicationProtocolSelector();
    }

    private void resizeIfFinished(
        SSLEngineResult result)
    {
        if (result.getHandshakeStatus() == HandshakeStatus.FINISHED)
        {
            resize();
        }
    }

    private void resize()
    {
        final SSLSession session = delegate.getSession();
        final int packetSize = session.getPacketBufferSize();
        final int applicationSize = session.getApplicationBufferSize();

        if (inNet == null || packetSize > inNet.capacity())
        {
            inNet = ByteBuffer.allocate(packetSize);
            outNet = ByteBuffer.allocate(packetSize);
            inNetSegment = MemorySegment.ofBuffer(inNet);
            outNetSegment = MemorySegment.ofBuffer(outNet);
        }

        if (inApp == null || applicationSize > inApp.capacity())
        {
            inApp = ByteBuffer.allocate(applicationSize);
            outApp = ByteBuffer.allocate(applicationSize);
            inAppSegment = MemorySegment.ofBuffer(inApp);
            outAppSegment = MemorySegment.ofBuffer(outApp);
        }
    }
}
