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
package io.aklivity.zilla.runtime.binding.kafka.a2a.credentials;

import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.engine.EngineContext;

/**
 * Service provider interface for a pluggable {@link KafkaA2aCredentialsProtection} implementation.
 * <p>
 * Registered via {@link java.util.ServiceLoader} in
 * {@code META-INF/services/io.aklivity.zilla.runtime.binding.kafka.a2a.credentials.KafkaA2aCredentialsProtectionFactorySpi}.
 * An implementation configures itself from the options it contributes to the binding options
 * through the binding configuration extension mechanism. The binding asks each installed factory in
 * turn, and uses the first {@link KafkaA2aCredentialsProtection} supplied for the binding being attached.
 * </p>
 */
public interface KafkaA2aCredentialsProtectionFactorySpi
{
    /**
     * Creates the {@link KafkaA2aCredentialsProtection} for a binding being attached to the current worker.
     *
     * @param context  the engine context of the current worker, e.g. for resolving other named
     *                 engine concepts the implementation depends on
     * @param binding  the binding being attached, including its id, qualified name and options
     * @return the protection for this binding, or {@code null} if the options of the binding do not
     *         configure this implementation
     */
    KafkaA2aCredentialsProtection create(
        EngineContext context,
        BindingConfig binding);
}
