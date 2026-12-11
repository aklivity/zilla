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

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.Test;

import io.aklivity.zilla.config.binding.mqtt.MqttCachePublish;
import io.aklivity.zilla.config.binding.mqtt.MqttOptionsConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.ConfigException;
import io.aklivity.zilla.config.engine.GenericBindingConfig;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.config.engine.NamespaceConfig;
import io.aklivity.zilla.runtime.binding.mqtt.internal.config.MqttCacheCompositeConfig;
import io.aklivity.zilla.runtime.engine.EngineContext;

public class MqttCacheCompositeGeneratorTest
{
    private static final long CACHE_BINDING_ID = 42L;

    private final EngineContext context = mock(EngineContext.class);
    private final MqttCacheCompositeGenerator generator = new MqttCacheCompositeGenerator();

    @Test
    public void shouldGenerateCacheBinding()
    {
        when(context.supplyBindingId(any(NamespaceConfig.class), any(BindingConfig.class))).thenReturn(CACHE_BINDING_ID);

        MqttOptionsConfig options = MqttOptionsConfig.builder()
            .store("store0")
            .cache()
                .publish(MqttCachePublish.ASYNC)
                .build()
            .build();

        BindingConfig binding = GenericBindingConfig.builder()
            .namespace("test")
            .name("net0")
            .type("mqtt")
            .kind(KindConfig.SERVER)
            .options(options)
            .route()
                .exit("app0")
                .build()
            .build();
        binding.qname = "test:net0";

        MqttCacheCompositeConfig composite = generator.generate(binding, context);

        assertThat(composite.cacheId, equalTo(CACHE_BINDING_ID));
        assertThat(composite.namespaces.size(), equalTo(1));

        NamespaceConfig namespace = composite.namespaces.get(0);
        assertThat(namespace.name, equalTo("test:net0/mqtt-cache"));
        assertThat(namespace.bindings.size(), equalTo(1));

        BindingConfig cache = namespace.bindings.get(0);
        assertThat(cache.name, equalTo("mqtt_cache0"));
        assertThat(cache.type, equalTo("mqtt"));
        assertThat(cache.kind, equalTo(KindConfig.CACHE));
        assertThat(cache.routes.size(), equalTo(1));

        MqttOptionsConfig cacheOptions = (MqttOptionsConfig) cache.options;
        assertThat(cacheOptions.store, equalTo("test:store0"));
        assertThat(cacheOptions.cache, not(nullValue()));
        assertThat(cacheOptions.cache.publish, equalTo(MqttCachePublish.ASYNC));
    }

    @Test(expected = ConfigException.class)
    public void shouldRejectCacheWithoutStore()
    {
        MqttOptionsConfig options = MqttOptionsConfig.builder()
            .cache()
                .publish(MqttCachePublish.ASYNC)
                .build()
            .build();

        BindingConfig binding = GenericBindingConfig.builder()
            .namespace("test")
            .name("net0")
            .type("mqtt")
            .kind(KindConfig.SERVER)
            .options(options)
            .route()
                .exit("app0")
                .build()
            .build();
        binding.qname = "test:net0";

        generator.generate(binding, context);
    }
}
