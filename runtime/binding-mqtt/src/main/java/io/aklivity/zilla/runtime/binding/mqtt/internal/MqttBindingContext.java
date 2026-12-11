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
package io.aklivity.zilla.runtime.binding.mqtt.internal;

import static io.aklivity.zilla.config.engine.KindConfig.CACHE;
import static io.aklivity.zilla.config.engine.KindConfig.CLIENT;
import static io.aklivity.zilla.config.engine.KindConfig.SERVER;

import java.util.EnumMap;
import java.util.Map;

import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.runtime.binding.mqtt.internal.stream.MqttCacheFactory;
import io.aklivity.zilla.runtime.binding.mqtt.internal.stream.MqttClientFactory;
import io.aklivity.zilla.runtime.binding.mqtt.internal.stream.MqttServerFactory;
import io.aklivity.zilla.runtime.binding.mqtt.internal.stream.MqttStreamFactory;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;

final class MqttBindingContext implements BindingContext
{
    private final Map<KindConfig, MqttStreamFactory> factories;


    MqttBindingContext(
        MqttConfiguration config,
        EngineContext context,
        InstanceId instanceId)
    {
        final EnumMap<KindConfig, MqttStreamFactory> factories = new EnumMap<>(KindConfig.class);
        factories.put(SERVER, new MqttServerFactory(config, context, instanceId));
        factories.put(CLIENT, new MqttClientFactory(config, context));
        factories.put(CACHE, new MqttCacheFactory(config, context));
        this.factories = factories;
    }

    @Override
    public BindingHandler attach(
        BindingConfig binding)
    {
        MqttStreamFactory factory = factories.get(binding.kind);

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
        MqttStreamFactory factory = factories.get(binding.kind);

        if (factory != null)
        {
            factory.detach(binding.id);
        }
    }

    @Override
    public String toString()
    {
        return String.format("%s %s", getClass().getSimpleName(), factories);
    }
}
