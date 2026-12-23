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
package io.aklivity.zilla.runtime.binding.a2a.internal.push;

import java.util.List;

import io.aklivity.zilla.config.engine.Config;
import io.aklivity.zilla.config.engine.VaultedConfig;

final class A2aTestPushEncryptionConfig extends Config.Extensible
{
    static final String NAME = "encryption";

    final VaultedConfig vault;
    final List<String> keys;

    A2aTestPushEncryptionConfig(
        VaultedConfig vault,
        List<String> keys)
    {
        super(null, List.of(vault));
        this.vault = vault;
        this.keys = keys;
    }
}
