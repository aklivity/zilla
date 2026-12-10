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

import java.net.URL;
import java.security.Provider;
import java.security.Security;
import java.util.ServiceLoader;

import io.aklivity.zilla.config.binding.tls.TlsBindingInfo;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.runtime.common.lang.ProviderEx;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.Binding;

public final class TlsBinding implements Binding
{
    public static final String NAME = TlsBindingInfo.TYPE;

    private final TlsConfiguration config;
    private final Provider provider;

    TlsBinding(
        TlsConfiguration config)
    {
        this.config = config;
        this.provider = resolveProvider(config);
    }

    Provider provider()
    {
        return provider;
    }

    @Override
    public String name()
    {
        return TlsBinding.NAME;
    }

    @Override
    public URL system()
    {
        return getClass().getResource("system/tls.system.patch.json");
    }

    @Override
    public String originType(
        KindConfig kind)
    {
        return kind == KindConfig.CLIENT ? NAME : null;
    }

    @Override
    public String routedType(
        KindConfig kind)
    {
        return kind == KindConfig.SERVER ? NAME : null;
    }

    @Override
    public TlsBindingContext supply(
        EngineContext context)
    {
        return new TlsBindingContext(config, provider, context);
    }

    private static Provider resolveProvider(
        TlsConfiguration config)
    {
        final String name = config.provider();

        Provider provider = null;
        if (name != null)
        {
            final Provider resolved = lookupProvider(name);

            provider = resolved instanceof ProviderEx
                ? ((ProviderEx) resolved).configure(config::getProperty)
                : resolved;
        }

        return provider;
    }

    private static Provider lookupProvider(
        String name)
    {
        final Provider installed = Security.getProvider(name);

        return installed != null
            ? installed
            : ServiceLoader.load(Provider.class).stream()
                .map(ServiceLoader.Provider::get)
                .filter(p -> name.equals(p.getName()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("TLS provider not found: " + name));
    }
}
