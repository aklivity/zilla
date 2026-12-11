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
package io.aklivity.zilla.runtime.binding.mqtt.internal.config.composite;

import static io.aklivity.zilla.config.engine.KindConfig.CACHE;

import java.util.List;

import io.aklivity.zilla.config.binding.mqtt.MqttOptionsConfig;
import io.aklivity.zilla.config.binding.mqtt.MqttOptionsConfigBuilder;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.ConfigException;
import io.aklivity.zilla.config.engine.NamespaceConfig;
import io.aklivity.zilla.config.engine.NamespaceConfigBuilder;
import io.aklivity.zilla.config.engine.RouteConfig;
import io.aklivity.zilla.runtime.binding.mqtt.internal.MqttBinding;
import io.aklivity.zilla.runtime.binding.mqtt.internal.config.MqttCacheCompositeConfig;
import io.aklivity.zilla.runtime.engine.EngineContext;

public final class MqttCacheCompositeGenerator
{
    private static final String CACHE_NAME = "mqtt_cache0";

    public MqttCacheCompositeConfig generate(
        BindingConfig binding,
        EngineContext context)
    {
        MqttOptionsConfig options = (MqttOptionsConfig) binding.options;

        if (options.store == null)
        {
            throw new ConfigException("%s: options.cache requires options.store".formatted(binding.qname));
        }

        NamespaceConfig namespace = NamespaceConfig.builder()
            .name("%s%s".formatted(binding.qname, MqttBinding.CACHE_NAMESPACE_SUFFIX))
            .inject(n -> injectCache(n, binding, options))
            .build();

        long cacheId = namespace.bindings.stream()
            .filter(b -> CACHE_NAME.equals(b.name))
            .mapToLong(b -> context.supplyBindingId(namespace, b))
            .findFirst()
            .orElseThrow();

        return new MqttCacheCompositeConfig(List.of(namespace), cacheId);
    }

    private <C> NamespaceConfigBuilder<C> injectCache(
        NamespaceConfigBuilder<C> namespace,
        BindingConfig binding,
        MqttOptionsConfig options)
    {
        var cache = namespace
            .binding()
                .name(CACHE_NAME)
                .type(MqttBinding.NAME)
                .kind(CACHE)
                .options(MqttOptionsConfig::builder)
                    .inject(o -> injectOptions(o, binding, options))
                    .build();

        for (RouteConfig route : binding.routes)
        {
            var cacheRoute = cache.route().exit(route.qname);
            route.when.forEach(condition -> cacheRoute.when(condition));
            cacheRoute.with(route.with);
            cache = cacheRoute.build();
        }

        return cache.build();
    }

    private <C> MqttOptionsConfigBuilder<C> injectOptions(
        MqttOptionsConfigBuilder<C> builder,
        BindingConfig binding,
        MqttOptionsConfig options)
    {
        builder
            .store("%s:%s".formatted(binding.namespace, options.store))
            .cache(options.cache);

        return builder;
    }
}
