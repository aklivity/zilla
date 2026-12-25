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
package io.aklivity.zilla.runtime.binding.mqtt.internal.config;

import java.util.List;

import io.aklivity.zilla.config.engine.NamespaceConfig;

public final class MqttCacheCompositeConfig
{
    public final List<NamespaceConfig> namespaces;
    public final long cacheId;

    public MqttCacheCompositeConfig(
        List<NamespaceConfig> namespaces,
        long cacheId)
    {
        this.namespaces = namespaces;
        this.cacheId = cacheId;
    }
}
