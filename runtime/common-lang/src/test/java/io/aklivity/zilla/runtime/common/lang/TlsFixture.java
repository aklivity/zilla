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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLEngine;
import javax.net.ssl.TrustManagerFactory;

final class TlsFixture
{
    private static final Pattern BLOCK = Pattern.compile("-----BEGIN ([A-Z ]+)-----([^-]+)-----END \\1-----");
    private static final char[] PASSWORD = "changeit".toCharArray();

    private final SSLContext serverContext;
    private final SSLContext clientContext;

    TlsFixture()
    {
        try
        {
            final List<byte[]> keys = new ArrayList<>();
            final List<Certificate> certificates = new ArrayList<>();
            final CertificateFactory factory = CertificateFactory.getInstance("X.509");
            final Matcher matcher = BLOCK.matcher(pem());
            while (matcher.find())
            {
                final byte[] der = Base64.getMimeDecoder().decode(matcher.group(2));
                if ("PRIVATE KEY".equals(matcher.group(1)))
                {
                    keys.add(der);
                }
                else
                {
                    certificates.add(factory.generateCertificate(new ByteArrayInputStream(der)));
                }
            }

            final PrivateKey key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(keys.get(0)));

            final KeyStore identity = KeyStore.getInstance("PKCS12");
            identity.load(null, null);
            identity.setKeyEntry("server", key, PASSWORD, certificates.toArray(new Certificate[0]));

            final KeyStore signers = KeyStore.getInstance("PKCS12");
            signers.load(null, null);
            signers.setCertificateEntry("signer", certificates.get(certificates.size() - 1));

            final KeyManagerFactory keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            keyManagers.init(identity, PASSWORD);
            final TrustManagerFactory trustManagers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trustManagers.init(signers);

            serverContext = SSLContext.getInstance("TLS");
            serverContext.init(keyManagers.getKeyManagers(), null, null);
            clientContext = SSLContext.getInstance("TLS");
            clientContext.init(null, trustManagers.getTrustManagers(), null);
        }
        catch (Exception ex)
        {
            throw new IllegalStateException(ex);
        }
    }

    SSLEngine server(
        String protocol)
    {
        final SSLEngine engine = serverContext.createSSLEngine();
        engine.setUseClientMode(false);
        engine.setEnabledProtocols(new String[] { protocol });
        return engine;
    }

    SSLEngine client(
        String protocol)
    {
        final SSLEngine engine = clientContext.createSSLEngine("localhost", 443);
        engine.setUseClientMode(true);
        engine.setEnabledProtocols(new String[] { protocol });
        return engine;
    }

    private static String pem() throws IOException
    {
        try (InputStream input = TlsFixture.class.getResourceAsStream("localhost.pem"))
        {
            return new String(input.readAllBytes(), StandardCharsets.US_ASCII);
        }
    }
}
