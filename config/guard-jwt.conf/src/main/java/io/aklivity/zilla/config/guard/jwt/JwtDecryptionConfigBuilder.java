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
package io.aklivity.zilla.config.guard.jwt;

import java.util.LinkedList;
import java.util.List;
import java.util.function.Function;

import io.aklivity.zilla.config.engine.ConfigBuilder;
import io.aklivity.zilla.config.engine.VaultedConfig;

public class JwtDecryptionConfigBuilder<T> extends ConfigBuilder<T, JwtDecryptionConfigBuilder<T>>
{
    private final Function<JwtDecryptionConfig, T> mapper;

    private VaultedConfig vault;
    private List<String> secrets;

    JwtDecryptionConfigBuilder(
        Function<JwtDecryptionConfig, T> mapper)
    {
        this.mapper = mapper;
    }

    @Override
    @SuppressWarnings("unchecked")
    protected Class<JwtDecryptionConfigBuilder<T>> thisType()
    {
        return (Class<JwtDecryptionConfigBuilder<T>>) getClass();
    }

    public JwtDecryptionConfigBuilder<T> vault(
        String name)
    {
        this.vault = VaultedConfig.builder().name(name).build();
        return this;
    }

    public JwtDecryptionConfigBuilder<T> secret(
        String alias)
    {
        if (secrets == null)
        {
            secrets = new LinkedList<>();
        }
        secrets.add(alias);
        return this;
    }

    @Override
    public T build()
    {
        return mapper.apply(new JwtDecryptionConfig(vault, secrets));
    }
}
