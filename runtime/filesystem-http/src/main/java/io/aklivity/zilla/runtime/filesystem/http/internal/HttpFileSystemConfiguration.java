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

import java.security.KeyStore;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;

import io.aklivity.zilla.runtime.filesystem.http.HttpFilesystemEnvironment;

public final class HttpFileSystemConfiguration implements HttpFilesystemEnvironment
{
    private static final Duration POLL_INTERVAL_PROPERTY_DEFAULT = Duration.parse("PT30S");
    private static final Duration WAIT_INTERVAL_PROPERTY_DEFAULT = Duration.parse("PT24H");

    private final Map<String, ?> env;

    public HttpFileSystemConfiguration(
        Map<String, ?> env)
    {
        this.env = Objects.requireNonNull(env);
    }

    public Duration pollInterval()
    {
        String value = (String) env.get(POLL_INTERVAL_PROPERTY_NAME);
        return value != null ? Duration.parse(value) : POLL_INTERVAL_PROPERTY_DEFAULT;
    }

    public Duration waitInterval()
    {
        String value = (String) env.get(WAIT_INTERVAL_PROPERTY_NAME);
        return value != null ? Duration.parse(value) : WAIT_INTERVAL_PROPERTY_DEFAULT;
    }

    public String authorization()
    {
        return (String) env.get(AUTHORIZATION_PROPERTY_NAME);
    }

    public String truststore()
    {
        return (String) env.get(TRUSTSTORE_PROPERTY_NAME);
    }

    public String truststoreType()
    {
        String value = (String) env.get(TRUSTSTORE_TYPE_PROPERTY_NAME);
        return value != null ? value : KeyStore.getDefaultType();
    }

    public String truststorePassword()
    {
        return (String) env.get(TRUSTSTORE_PASSWORD_PROPERTY_NAME);
    }

    public String keystore()
    {
        return (String) env.get(KEYSTORE_PROPERTY_NAME);
    }

    public String keystoreType()
    {
        String value = (String) env.get(KEYSTORE_TYPE_PROPERTY_NAME);
        return value != null ? value : KeyStore.getDefaultType();
    }

    public String keystorePassword()
    {
        return (String) env.get(KEYSTORE_PASSWORD_PROPERTY_NAME);
    }
}
