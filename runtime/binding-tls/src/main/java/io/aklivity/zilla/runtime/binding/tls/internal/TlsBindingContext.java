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

import static io.aklivity.zilla.config.engine.KindConfig.CLIENT;
import static io.aklivity.zilla.config.engine.KindConfig.PROXY;
import static io.aklivity.zilla.config.engine.KindConfig.SERVER;

import java.security.Provider;
import java.util.EnumMap;
import java.util.Map;

import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.runtime.binding.tls.internal.stream.TlsClientFactory;
import io.aklivity.zilla.runtime.binding.tls.internal.stream.TlsProxyFactory;
import io.aklivity.zilla.runtime.binding.tls.internal.stream.TlsServerFactory;
import io.aklivity.zilla.runtime.binding.tls.internal.stream.TlsStreamFactory;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;

final class TlsBindingContext implements BindingContext
{
    private final Map<KindConfig, TlsStreamFactory> factories;

    TlsBindingContext(
        TlsConfiguration config,
        Provider provider,
        EngineContext context)
    {
        Map<KindConfig, TlsStreamFactory> factories = new EnumMap<>(KindConfig.class);
        factories.put(SERVER, new TlsServerFactory(config, provider, context));
        factories.put(PROXY, new TlsProxyFactory(config, provider, context));
        factories.put(CLIENT, new TlsClientFactory(config, provider, context));
        this.factories = factories;
    }

    @Override
    public BindingHandler attach(
        BindingConfig binding)
    {
        TlsStreamFactory factory = factories.get(binding.kind);
        if (factory != null)
        {
            factory.attach(binding);
        }
        return factory;
    }

    @Override
    public void detach(
        BindingConfig binding)
    {
        TlsStreamFactory factory = factories.get(binding.kind);
        if (factory != null)
        {
            factory.detach(binding.id);
        }
    }
}
