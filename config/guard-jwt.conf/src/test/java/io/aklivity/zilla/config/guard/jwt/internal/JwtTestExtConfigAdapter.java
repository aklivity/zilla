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
package io.aklivity.zilla.config.guard.jwt.internal;

import jakarta.json.Json;
import jakarta.json.JsonObject;

import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.VaultedConfig;

final class JwtTestExtConfigAdapter extends ConfigAdapter<JwtTestExtConfig, JsonObject>
{
    private static final String VALUE_NAME = "value";
    private static final String VAULT_NAME = "vault";

    @Override
    public JsonObject adaptToJson(
        JwtTestExtConfig config)
    {
        return Json.createObjectBuilder()
            .add(VALUE_NAME, config.value)
            .add(VAULT_NAME, config.vault.name)
            .build();
    }

    @Override
    public JwtTestExtConfig adaptFromJson(
        JsonObject object)
    {
        return new JwtTestExtConfig(
            object.getString(VALUE_NAME),
            VaultedConfig.builder().name(object.getString(VAULT_NAME)).build());
    }
}
