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

import static java.util.function.Function.identity;

import java.util.List;

import io.aklivity.zilla.config.engine.Config;
import io.aklivity.zilla.config.engine.VaultedConfig;

public class JwtDecryptionConfig extends Config
{
    public final VaultedConfig vault;
    public final List<String> secrets;

    public static JwtDecryptionConfigBuilder<JwtDecryptionConfig> builder()
    {
        return new JwtDecryptionConfigBuilder<>(identity());
    }

    JwtDecryptionConfig(
        VaultedConfig vault,
        List<String> secrets)
    {
        this.vault = vault;
        this.secrets = secrets;
    }
}
