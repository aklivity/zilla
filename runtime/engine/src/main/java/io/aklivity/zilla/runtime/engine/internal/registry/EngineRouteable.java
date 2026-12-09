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
package io.aklivity.zilla.runtime.engine.internal.registry;

import java.util.function.Consumer;
import java.util.function.LongFunction;

import io.aklivity.zilla.config.engine.NamespaceConfig;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.router.RouteableContext;
import io.aklivity.zilla.runtime.engine.store.StoreHandler;

final class EngineRouteable implements RouteableContext
{
    private final Configuration config;
    private final BindingHandler streamFactory;
    private final Consumer<NamespaceConfig> attachComposite;
    private final Consumer<NamespaceConfig> detachComposite;
    private final LongFunction<StoreHandler> supplyStore;
    private final Runnable affinityChanged;

    EngineRouteable(
        Configuration config,
        BindingHandler streamFactory,
        Consumer<NamespaceConfig> attachComposite,
        Consumer<NamespaceConfig> detachComposite,
        LongFunction<StoreHandler> supplyStore,
        Runnable affinityChanged)
    {
        this.config = config;
        this.streamFactory = streamFactory;
        this.attachComposite = attachComposite;
        this.detachComposite = detachComposite;
        this.supplyStore = supplyStore;
        this.affinityChanged = affinityChanged;
    }

    @Override
    public Configuration config()
    {
        return config;
    }

    @Override
    public BindingHandler streamFactory()
    {
        return streamFactory;
    }

    @Override
    public void attachComposite(
        NamespaceConfig composite)
    {
        attachComposite.accept(composite);
    }

    @Override
    public void detachComposite(
        NamespaceConfig composite)
    {
        detachComposite.accept(composite);
    }

    @Override
    public StoreHandler supplyStore(
        long storeId)
    {
        return supplyStore.apply(storeId);
    }

    @Override
    public void affinityChanged()
    {
        affinityChanged.run();
    }
}
