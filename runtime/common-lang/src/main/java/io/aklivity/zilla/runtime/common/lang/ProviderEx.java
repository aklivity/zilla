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
package io.aklivity.zilla.runtime.common.lang;

import java.security.Provider;
import java.util.function.Function;

/**
 * A {@link Provider} that is configured from named string properties, as {@link Provider#configure(String)}
 * is configured from a single argument.
 * <p>
 * The provider reads the properties it understands by name, so a property source need not be enumerable,
 * and a name that the source does not hold reads as {@code null}, leaving the provider to use its default.
 */
public abstract class ProviderEx extends Provider
{
    /**
     * Creates a provider.
     *
     * @param name       the provider name
     * @param version    the provider version
     * @param info       a description of the provider and its services
     */
    protected ProviderEx(
        String name,
        String version,
        String info)
    {
        super(name, version, info);
    }

    /**
     * Returns a provider configured from the named properties.
     * <p>
     * The returned provider may be this provider or a new one, and this provider is left unchanged when a new one
     * is returned. An implementation may fail here when it cannot be used with the properties, for example when a
     * native library they name is missing or conflicts with one already bound for the process, so that the failure
     * surfaces when the provider is configured and not when it is first used.
     *
     * @param properties  reads a property by name, returning {@code null} when the property is not set
     * @return the configured provider
     * @throws IllegalArgumentException  if a property is invalid
     */
    public abstract ProviderEx configure(
        Function<String, String> properties);
}
