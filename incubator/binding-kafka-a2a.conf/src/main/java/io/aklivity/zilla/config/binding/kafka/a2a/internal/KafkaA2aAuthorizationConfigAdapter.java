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
package io.aklivity.zilla.config.binding.kafka.a2a.internal;

import jakarta.json.Json;
import jakarta.json.JsonObject;

import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aAuthorizationConfig;
import io.aklivity.zilla.config.engine.ConfigAdapter;

public final class KafkaA2aAuthorizationConfigAdapter extends ConfigAdapter<KafkaA2aAuthorizationConfig, JsonObject>
{
    private static final String CREDENTIALS_NAME = "credentials";

    @Override
    public JsonObject adaptToJson(
        KafkaA2aAuthorizationConfig authorization)
    {
        return Json.createObjectBuilder()
            .add(authorization.name, Json.createObjectBuilder()
                .add(CREDENTIALS_NAME, authorization.credentials))
            .build();
    }

    @Override
    public KafkaA2aAuthorizationConfig adaptFromJson(
        JsonObject object)
    {
        final String guard = object.keySet().iterator().next();

        return KafkaA2aAuthorizationConfig.builder()
            .name(guard)
            .credentials(object.getJsonObject(guard).getString(CREDENTIALS_NAME))
            .build();
    }
}
