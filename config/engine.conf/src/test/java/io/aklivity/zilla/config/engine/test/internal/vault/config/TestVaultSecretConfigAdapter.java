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

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;

import io.aklivity.zilla.config.engine.ConfigAdapter;

public final class TestVaultSecretConfigAdapter extends ConfigAdapter<TestVaultSecretConfig, JsonObject>
{
    private static final String ALIAS_NAME = "alias";
    private static final String ENTRY_NAME = "entry";
    private static final String IV_NAME = "iv";

    @Override
    public JsonObject adaptToJson(
        TestVaultSecretConfig config)
    {
        JsonObjectBuilder object = Json.createObjectBuilder();
        object.add(ALIAS_NAME, config.alias);
        object.add(ENTRY_NAME, config.entry);
        object.add(IV_NAME, config.iv);
        return object.build();
    }

    @Override
    public TestVaultSecretConfig adaptFromJson(
        JsonObject object)
    {
        TestVaultSecretConfig config = null;

        if (object != null)
        {
            String alias = object.getString(ALIAS_NAME);
            String entry = object.getString(ENTRY_NAME);
            String iv = object.getString(IV_NAME);

            config = new TestVaultSecretConfig(alias, entry, iv);
        }

        return config;
    }
}
