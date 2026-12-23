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
package io.aklivity.zilla.config.binding.a2a.internal;

import jakarta.json.Json;
import jakarta.json.JsonArray;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonObject;
import jakarta.json.JsonString;
import jakarta.json.bind.adapter.JsonbAdapter;

import io.aklivity.zilla.config.binding.a2a.A2aTestPushEncryptionConfig;
import io.aklivity.zilla.config.engine.VaultedConfig;

public final class A2aTestPushEncryptionConfigAdapter implements JsonbAdapter<A2aTestPushEncryptionConfig, JsonObject>
{
    private static final String VAULT_NAME = "vault";

    @Override
    public JsonObject adaptToJson(
        A2aTestPushEncryptionConfig config)
    {
        JsonArrayBuilder keys = Json.createArrayBuilder();
        config.keys.forEach(keys::add);

        return Json.createObjectBuilder()
            .add(VAULT_NAME, Json.createObjectBuilder().add(config.vault.name, keys))
            .build();
    }

    @Override
    public A2aTestPushEncryptionConfig adaptFromJson(
        JsonObject object)
    {
        final JsonObject vault = object.getJsonObject(VAULT_NAME);
        final String name = vault.keySet().iterator().next();
        final JsonArray keys = vault.getJsonArray(name);

        return new A2aTestPushEncryptionConfig(
            VaultedConfig.builder().name(name).build(),
            keys.getValuesAs(JsonString.class).stream().map(JsonString::getString).toList());
    }
}
