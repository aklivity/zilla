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

import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.KEYSTORE_PASSWORD_PROPERTY_NAME;
import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.KEYSTORE_PROPERTY_NAME;
import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.KEYSTORE_TYPE_PROPERTY_NAME;
import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.TRUSTSTORE_PASSWORD_PROPERTY_NAME;
import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.TRUSTSTORE_PROPERTY_NAME;
import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.TRUSTSTORE_TYPE_PROPERTY_NAME;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.KeyStoreException;
import java.security.UnrecoverableKeyException;

import javax.net.ssl.KeyManager;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;

import io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment;

final class HttpFileSystemSslContext
{
    static SSLContext of(
        HttpFilesystemEnvironment env) throws IOException
    {
        SSLContext context = null;

        if (env.truststore() != null || env.keystore() != null)
        {
            TrustManager[] trustManagers = env.truststore() != null ? trustManagers(env) : null;
            KeyManager[] keyManagers = env.keystore() != null ? keyManagers(env) : null;

            try
            {
                context = SSLContext.getInstance("TLS");
                context.init(keyManagers, trustManagers, null);
            }
            catch (GeneralSecurityException ex)
            {
                throw new IOException("cannot create SSLContext from %s and %s".formatted(
                    TRUSTSTORE_PROPERTY_NAME, KEYSTORE_PROPERTY_NAME), ex);
            }
        }

        return context;
    }

    private static TrustManager[] trustManagers(
        HttpFilesystemEnvironment env) throws IOException
    {
        KeyStore store = load(
            TRUSTSTORE_PROPERTY_NAME,
            TRUSTSTORE_TYPE_PROPERTY_NAME,
            TRUSTSTORE_PASSWORD_PROPERTY_NAME,
            env.truststore(),
            env.truststoreType(),
            env.truststorePassword());

        try
        {
            TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            factory.init(store);
            return factory.getTrustManagers();
        }
        catch (GeneralSecurityException ex)
        {
            throw new IOException("%s: cannot create trust managers".formatted(TRUSTSTORE_PROPERTY_NAME), ex);
        }
    }

    private static KeyManager[] keyManagers(
        HttpFilesystemEnvironment env) throws IOException
    {
        KeyStore store = load(
            KEYSTORE_PROPERTY_NAME,
            KEYSTORE_TYPE_PROPERTY_NAME,
            KEYSTORE_PASSWORD_PROPERTY_NAME,
            env.keystore(),
            env.keystoreType(),
            env.keystorePassword());

        String password = env.keystorePassword();

        try
        {
            KeyManagerFactory factory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            factory.init(store, password != null ? password.toCharArray() : null);
            return factory.getKeyManagers();
        }
        catch (UnrecoverableKeyException ex)
        {
            throw new IOException("%s: key cannot be recovered from %s".formatted(
                KEYSTORE_PASSWORD_PROPERTY_NAME, KEYSTORE_PROPERTY_NAME), ex);
        }
        catch (GeneralSecurityException ex)
        {
            throw new IOException("%s: cannot create key managers".formatted(KEYSTORE_PROPERTY_NAME), ex);
        }
    }

    private static KeyStore load(
        String locationName,
        String typeName,
        String passwordName,
        String location,
        String type,
        String password) throws IOException
    {
        KeyStore store;

        try
        {
            store = KeyStore.getInstance(type);
        }
        catch (KeyStoreException ex)
        {
            throw new IOException("%s: unsupported store type %s".formatted(typeName, type), ex);
        }

        try (InputStream input = Files.newInputStream(Path.of(location)))
        {
            store.load(input, password != null ? password.toCharArray() : null);
        }
        catch (InvalidPathException | IOException | GeneralSecurityException ex)
        {
            throw new IOException("%s: cannot load %s as %s, check %s and %s".formatted(
                locationName, location, type, typeName, passwordName), ex);
        }

        return store;
    }

    private HttpFileSystemSslContext()
    {
    }
}
