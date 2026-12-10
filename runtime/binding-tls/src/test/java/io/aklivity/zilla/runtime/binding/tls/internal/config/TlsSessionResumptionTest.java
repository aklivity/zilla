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
package io.aklivity.zilla.runtime.binding.tls.internal.config;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.lessThan;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.SSLEngineResult;
import javax.net.ssl.SSLException;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedTrustManager;

import org.junit.Test;

import io.aklivity.zilla.config.binding.tls.TlsOptionsConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.GenericBindingConfig;
import io.aklivity.zilla.config.engine.GenericVaultConfig;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.config.engine.test.internal.vault.config.TestVaultOptionsConfig;
import io.aklivity.zilla.runtime.binding.tls.internal.TlsConfiguration;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.test.internal.vault.TestVaultHandler;
import io.aklivity.zilla.runtime.engine.vault.VaultHandler;

public class TlsSessionResumptionTest
{
    private static final String TLS_1_3 = "TLSv1.3";
    private static final String TLS_1_2 = "TLSv1.2";
    private static final String KEYS = "io/aklivity/zilla/specs/binding/tls/config/stores/server/keys.localhost.pem";
    private static final String CLIENT_TRUST = "io/aklivity/zilla/specs/binding/tls/config/stores/client/trust.serverca.pem";
    private static final int BUFFER_CAPACITY = 64 * 1024;

    private final TlsConfiguration config = new TlsConfiguration(new Configuration());
    private final SecureRandom random = new SecureRandom();
    private final CountingTrust trust = new CountingTrust();

    @Test
    public void shouldResumeSessionOnSameBinding() throws Exception
    {
        TlsBindingConfig binding = newServerBinding(1L);
        SSLContext client = newClientContext();

        handshake(client, TLS_1_3, binding);
        handshake(client, TLS_1_3, binding);

        assertThat(trust.checks.get(), equalTo(1));
    }

    @Test
    public void shouldNotResumeSessionAcrossBindings() throws Exception
    {
        TlsBindingConfig first = newServerBinding(1L);
        TlsBindingConfig second = newServerBinding(2L);
        SSLContext client = newClientContext();

        handshake(client, TLS_1_3, first);
        handshake(client, TLS_1_3, second);

        assertThat(trust.checks.get(), equalTo(2));
    }

    @Test
    public void shouldResumeClientBindingSessionTls13() throws Exception
    {
        shouldResumeClientBindingSession(TLS_1_3);
    }

    @Test
    public void shouldResumeClientBindingSessionTls12() throws Exception
    {
        shouldResumeClientBindingSession(TLS_1_2);
    }

    @Test
    public void shouldShrinkServerFlightWhenPeerHostKnown() throws Exception
    {
        TlsBindingConfig server = newServerBinding(1L);
        SSLContext context = newClientContext();

        int full = handshake(newPeerClientEngine(context, TLS_1_3), TLS_1_3, server);
        int resumed = handshake(newPeerClientEngine(context, TLS_1_3), TLS_1_3, server);

        assertThat(resumed, lessThan(full / 2));
    }

    private static SSLEngine newPeerClientEngine(
        SSLContext context,
        String version)
    {
        SSLEngine engine = context.createSSLEngine("localhost", 443);
        engine.setUseClientMode(true);
        engine.setEnabledProtocols(new String[] { version });
        return engine;
    }

    private void shouldResumeClientBindingSession(
        String version) throws Exception
    {
        TlsBindingConfig server = newServerBinding(1L);
        TlsBindingConfig client = newClientBinding(2L);

        int full = handshake(newClientEngine(client, version), version, server);
        int resumed = handshake(newClientEngine(client, version), version, server);

        assertThat(resumed, lessThan(full / 2));
    }

    private static SSLEngine newClientEngine(
        TlsBindingConfig client,
        String version)
    {
        SSLEngine engine = client.newClientEngine(0L, 0L, null, null);
        engine.setEnabledProtocols(new String[] { version });
        return engine;
    }

    private TlsBindingConfig newClientBinding(
        long bindingId) throws IOException
    {
        BindingConfig binding = GenericBindingConfig.builder()
            .namespace("test")
            .name("tls" + bindingId)
            .type("tls")
            .kind(KindConfig.CLIENT)
            .options(TlsOptionsConfig.builder()
                .trust(List.of("serverca"))
                .sni(List.of("localhost"))
                .build())
            .build();
        binding.id = bindingId;

        VaultHandler vault = new TestVaultHandler(GenericVaultConfig.builder()
            .namespace("test")
            .name("client")
            .type("test")
            .options(TestVaultOptionsConfig.builder()
                .trust("serverca", read(CLIENT_TRUST))
                .build())
            .build());

        TlsBindingConfig tlsBinding = new TlsBindingConfig(mock(EngineContext.class), binding, null);
        tlsBinding.init(config, null, vault, random);

        return tlsBinding;
    }

    private TlsBindingConfig newServerBinding(
        long bindingId) throws IOException
    {
        BindingConfig binding = GenericBindingConfig.builder()
            .namespace("test")
            .name("tls" + bindingId)
            .type("tls")
            .kind(KindConfig.SERVER)
            .options(TlsOptionsConfig.builder()
                .keys(List.of("localhost"))
                .build())
            .build();
        binding.id = bindingId;

        TlsBindingConfig tlsBinding = new TlsBindingConfig(mock(EngineContext.class), binding, null);
        tlsBinding.init(config, null, newWorkerVault(), random);

        return tlsBinding;
    }

    private static VaultHandler newWorkerVault() throws IOException
    {
        return new TestVaultHandler(GenericVaultConfig.builder()
            .namespace("test")
            .name("server")
            .type("test")
            .options(TestVaultOptionsConfig.builder()
                .key("localhost", read(KEYS))
                .build())
            .build());
    }

    private SSLContext newClientContext() throws Exception
    {
        SSLContext client = SSLContext.getInstance("TLS");
        client.init(null, new TrustManager[] { trust }, random);
        return client;
    }

    private static void handshake(
        SSLContext context,
        String version,
        TlsBindingConfig serverBinding) throws SSLException
    {
        SSLEngine client = context.createSSLEngine("localhost", 443);
        client.setUseClientMode(true);
        client.setEnabledProtocols(new String[] { version });

        handshake(client, version, serverBinding);
    }

    private static int handshake(
        SSLEngine client,
        String version,
        TlsBindingConfig serverBinding) throws SSLException
    {
        SSLEngine server = serverBinding.newServerEngine(443);
        server.setEnabledProtocols(new String[] { version });

        ByteBuffer clientToServer = ByteBuffer.allocate(BUFFER_CAPACITY);
        ByteBuffer serverToClient = ByteBuffer.allocate(BUFFER_CAPACITY);
        AtomicInteger clientWrapped = new AtomicInteger();
        AtomicInteger serverWrapped = new AtomicInteger();

        client.beginHandshake();
        server.beginHandshake();

        boolean progressed = true;
        while (progressed)
        {
            progressed = advance(client, clientToServer, serverToClient, clientWrapped);
            progressed |= advance(server, serverToClient, clientToServer, serverWrapped);
            progressed |= flush(server, serverToClient, serverWrapped);
        }

        return serverWrapped.get();
    }

    private static boolean advance(
        SSLEngine engine,
        ByteBuffer outbound,
        ByteBuffer inbound,
        AtomicInteger wrapped) throws SSLException
    {
        boolean progressed = false;
        boolean stalled = false;

        while (!stalled)
        {
            stalled = true;

            switch (engine.getHandshakeStatus())
            {
            case NEED_TASK:
                for (Runnable task = engine.getDelegatedTask(); task != null; task = engine.getDelegatedTask())
                {
                    task.run();
                }
                stalled = false;
                break;
            case NEED_WRAP:
                SSLEngineResult result = engine.wrap(ByteBuffer.allocate(0), outbound);
                wrapped.addAndGet(result.bytesProduced());
                stalled = result.getStatus() != SSLEngineResult.Status.OK;
                break;
            default:
                inbound.flip();
                if (inbound.hasRemaining())
                {
                    SSLEngineResult unwrapped = engine.unwrap(inbound, ByteBuffer.allocate(BUFFER_CAPACITY));
                    stalled = unwrapped.bytesConsumed() == 0;
                }
                inbound.compact();
                break;
            }

            progressed |= !stalled;
        }

        return progressed;
    }

    private static boolean flush(
        SSLEngine engine,
        ByteBuffer outbound,
        AtomicInteger wrapped) throws SSLException
    {
        final int produced = engine.wrap(ByteBuffer.allocate(0), outbound).bytesProduced();
        wrapped.addAndGet(produced);
        return produced > 0;
    }

    private static String read(
        String resource) throws IOException
    {
        try (InputStream input = TlsSessionResumptionTest.class.getClassLoader().getResourceAsStream(resource))
        {
            return new String(input.readAllBytes(), US_ASCII);
        }
    }

    private static final class CountingTrust extends X509ExtendedTrustManager
    {
        private final AtomicInteger checks = new AtomicInteger();

        @Override
        public void checkServerTrusted(
            X509Certificate[] chain,
            String authType,
            SSLEngine engine)
        {
            checks.incrementAndGet();
        }

        @Override
        public void checkServerTrusted(
            X509Certificate[] chain,
            String authType,
            Socket socket)
        {
            checks.incrementAndGet();
        }

        @Override
        public void checkServerTrusted(
            X509Certificate[] chain,
            String authType)
        {
            checks.incrementAndGet();
        }

        @Override
        public void checkClientTrusted(
            X509Certificate[] chain,
            String authType,
            SSLEngine engine)
        {
        }

        @Override
        public void checkClientTrusted(
            X509Certificate[] chain,
            String authType,
            Socket socket)
        {
        }

        @Override
        public void checkClientTrusted(
            X509Certificate[] chain,
            String authType)
        {
        }

        @Override
        public X509Certificate[] getAcceptedIssuers()
        {
            return new X509Certificate[0];
        }
    }
}
