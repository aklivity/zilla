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
import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.TRUSTSTORE_PASSWORD_PROPERTY_NAME;
import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.TRUSTSTORE_PROPERTY_NAME;
import static io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment.TRUSTSTORE_TYPE_PROPERTY_NAME;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.nullValue;

import java.security.KeyStore;
import java.util.Map;

import org.junit.Test;

public class HttpFileSystemConfigurationTest
{
    @Test
    public void shouldDefaultStoreSettingsWhenUnset()
    {
        HttpFilesystemEnvironment env = HttpFilesystemEnvironment.of(Map.of());

        assertThat(env.truststore(), nullValue());
        assertThat(env.truststoreType(), equalTo(KeyStore.getDefaultType()));
        assertThat(env.truststorePassword(), nullValue());
        assertThat(env.keystore(), nullValue());
        assertThat(env.keystoreType(), equalTo(KeyStore.getDefaultType()));
        assertThat(env.keystorePassword(), nullValue());
    }

    @Test
    public void shouldReadStoreSettings()
    {
        HttpFilesystemEnvironment env = HttpFilesystemEnvironment.of(Map.of(
            TRUSTSTORE_PROPERTY_NAME, "/etc/zilla/trust",
            TRUSTSTORE_TYPE_PROPERTY_NAME, "JKS",
            TRUSTSTORE_PASSWORD_PROPERTY_NAME, "trust-secret",
            KEYSTORE_PROPERTY_NAME, "/etc/zilla/keys",
            KEYSTORE_TYPE_PROPERTY_NAME, "PKCS12",
            KEYSTORE_PASSWORD_PROPERTY_NAME, "keys-secret"));

        assertThat(env.truststore(), equalTo("/etc/zilla/trust"));
        assertThat(env.truststoreType(), equalTo("JKS"));
        assertThat(env.truststorePassword(), equalTo("trust-secret"));
        assertThat(env.keystore(), equalTo("/etc/zilla/keys"));
        assertThat(env.keystoreType(), equalTo("PKCS12"));
        assertThat(env.keystorePassword(), equalTo("keys-secret"));
    }
}
