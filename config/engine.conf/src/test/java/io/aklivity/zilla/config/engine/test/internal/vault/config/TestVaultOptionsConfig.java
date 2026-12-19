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
package io.aklivity.zilla.config.engine.test.internal.vault.config;

import java.util.List;
import java.util.function.Function;

import io.aklivity.zilla.config.engine.OptionsConfig;
import io.aklivity.zilla.config.engine.VaultedConfig;

public final class TestVaultOptionsConfig extends OptionsConfig
{
    public final List<TestVaultEntryConfig> keys;
    public final TestVaultEntryConfig signer;
    public final List<TestVaultEntryConfig> trust;
    public final List<TestVaultSecretConfig> secrets;
    public final VaultedConfig vault;

    public static TestVaultOptionsConfigBuilder<TestVaultOptionsConfig> builder()
    {
        return new TestVaultOptionsConfigBuilder<>(TestVaultOptionsConfig.class::cast);
    }

    public static <T> TestVaultOptionsConfigBuilder<T> builder(
        Function<OptionsConfig, T> mapper)
    {
        return new TestVaultOptionsConfigBuilder<>(mapper);
    }

    TestVaultOptionsConfig(
        List<TestVaultEntryConfig> keys,
        TestVaultEntryConfig signer,
        List<TestVaultEntryConfig> trust,
        List<TestVaultSecretConfig> secrets,
        VaultedConfig vault)
    {
        super(null, vault != null ? List.of(vault) : null);
        this.keys = keys;
        this.signer = signer;
        this.trust = trust;
        this.secrets = secrets;
        this.vault = vault;
    }
}
