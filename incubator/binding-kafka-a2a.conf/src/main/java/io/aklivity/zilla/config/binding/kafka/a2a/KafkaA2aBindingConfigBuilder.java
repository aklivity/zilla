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
package io.aklivity.zilla.config.binding.kafka.a2a;

import java.util.List;
import java.util.function.Function;

import io.aklivity.zilla.config.binding.kafka.a2a.internal.KafkaA2aBindingInfo;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.BindingConfigBuilder;
import io.aklivity.zilla.config.engine.CatalogedConfig;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.config.engine.OptionsConfig;
import io.aklivity.zilla.config.engine.RouteConfig;
import io.aklivity.zilla.config.engine.TelemetryRefConfig;

public final class KafkaA2aBindingConfigBuilder<T>
    extends BindingConfigBuilder<T, KafkaA2aBindingConfigBuilder<T>, KafkaA2aRouteConfigBuilder<KafkaA2aBindingConfigBuilder<T>>>
{
    KafkaA2aBindingConfigBuilder(
        Function<BindingConfig, T> mapper)
    {
        super(mapper);
        type(KafkaA2aBindingInfo.TYPE);
    }

    @Override
    @SuppressWarnings("unchecked")
    protected Class<KafkaA2aBindingConfigBuilder<T>> thisType()
    {
        return (Class<KafkaA2aBindingConfigBuilder<T>>) getClass();
    }

    public KafkaA2aOptionsConfigBuilder<KafkaA2aBindingConfigBuilder<T>> options()
    {
        return new KafkaA2aOptionsConfigBuilder<>(this::options);
    }

    @Override
    protected KafkaA2aRouteConfigBuilder<KafkaA2aBindingConfigBuilder<T>> newRoute()
    {
        return new KafkaA2aRouteConfigBuilder<>(this::route);
    }

    @Override
    protected BindingConfig newBinding(
        String namespace,
        String name,
        String type,
        KindConfig kind,
        String entry,
        String vault,
        OptionsConfig options,
        List<CatalogedConfig> catalogs,
        List<RouteConfig> routes,
        TelemetryRefConfig telemetryRef)
    {
        return new KafkaA2aBindingConfig(
            namespace, name, type, kind, entry, vault, options, catalogs, routes, telemetryRef);
    }
}
