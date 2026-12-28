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
package io.aklivity.zilla.runtime.binding.kafka.a2a.internal.credentials;

import java.util.List;
import java.util.ServiceLoader;
import java.util.function.Supplier;

import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.binding.kafka.a2a.credentials.KafkaA2aCredentialsProtection;
import io.aklivity.zilla.runtime.binding.kafka.a2a.credentials.KafkaA2aCredentialsProtectionFactorySpi;
import io.aklivity.zilla.runtime.engine.EngineContext;

public final class KafkaA2aCredentialsProtectionFactory
{
    private final List<KafkaA2aCredentialsProtectionFactorySpi> factories;

    public KafkaA2aCredentialsProtectionFactory()
    {
        this.factories = ServiceLoader
            .load(KafkaA2aCredentialsProtectionFactorySpi.class)
            .stream()
            .map(Supplier::get)
            .toList();
    }

    public KafkaA2aCredentialsProtection create(
        EngineContext context,
        BindingConfig binding)
    {
        KafkaA2aCredentialsProtection protection = null;

        for (int i = 0; protection == null && i < factories.size(); i++)
        {
            protection = factories.get(i).create(context, binding);
        }

        return protection;
    }
}
