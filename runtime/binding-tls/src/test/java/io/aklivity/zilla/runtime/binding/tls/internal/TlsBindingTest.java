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
package io.aklivity.zilla.runtime.binding.tls.internal;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.instanceOf;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.Assert.assertThrows;

import java.security.Provider;
import java.util.Properties;

import org.junit.Test;

import io.aklivity.zilla.runtime.binding.tls.internal.config.TestTlsProvider;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.binding.Binding;

public class TlsBindingTest
{
    private static final String PROVIDER = "zilla.binding.tls.provider";

    @Test
    public void shouldResolveNoProviderWhenNotConfigured()
    {
        final int before = TestTlsProvider.CONFIGURED.get();

        final TlsBinding binding = create(new Properties());

        assertThat(binding.provider(), nullValue());
        assertThat(TestTlsProvider.CONFIGURED.get(), equalTo(before));
    }

    @Test
    public void shouldResolveAndConfigureProviderOnce()
    {
        final Properties properties = new Properties();
        properties.setProperty(PROVIDER, TestTlsProvider.NAME);
        properties.setProperty(TestTlsProvider.SETTING, "configured");
        final int before = TestTlsProvider.CONFIGURED.get();

        final TlsBinding binding = create(properties);

        assertThat(binding.provider(), instanceOf(TestTlsProvider.class));
        assertThat(((TestTlsProvider) binding.provider()).setting(), equalTo("configured"));
        assertThat(binding.provider(), equalTo(binding.provider()));
        assertThat(TestTlsProvider.CONFIGURED.get(), equalTo(before + 1));
    }

    @Test
    public void shouldConfigureProviderWithUnsetPropertyAsNull()
    {
        final Properties properties = new Properties();
        properties.setProperty(PROVIDER, TestTlsProvider.NAME);

        final TlsBinding binding = create(properties);

        assertThat(((TestTlsProvider) binding.provider()).setting(), nullValue());
    }

    @Test
    public void shouldUseInstalledProviderThatIsNotConfigurable()
    {
        final Properties properties = new Properties();
        properties.setProperty(PROVIDER, "SunJSSE");

        final Provider provider = create(properties).provider();

        assertThat(provider.getName(), equalTo("SunJSSE"));
    }

    @Test
    public void shouldFailToCreateWhenProviderNotFound()
    {
        final Properties properties = new Properties();
        properties.setProperty(PROVIDER, "ZillaMissingTls");

        final IllegalArgumentException failure = assertThrows(IllegalArgumentException.class, () -> create(properties));

        assertThat(failure.getMessage(), equalTo("TLS provider not found: ZillaMissingTls"));
    }

    private static TlsBinding create(
        Properties properties)
    {
        final Binding binding = new TlsBindingFactorySpi().create(new Configuration(properties));

        return (TlsBinding) binding;
    }
}
