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

import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aPushConfig;
import io.aklivity.zilla.config.engine.ConfigAdapter;

public final class KafkaA2aPushConfigAdapter extends ConfigAdapter<KafkaA2aPushConfig, JsonObject>
{
    private static final String AUTHORIZATION_NAME = "authorization";

    private final KafkaA2aAuthorizationConfigAdapter authorization = new KafkaA2aAuthorizationConfigAdapter();

    @Override
    public JsonObject adaptToJson(
        KafkaA2aPushConfig push)
    {
        return Json.createObjectBuilder()
            .add(AUTHORIZATION_NAME, authorization.adaptToJson(push.authorization))
            .build();
    }

    @Override
    public KafkaA2aPushConfig adaptFromJson(
        JsonObject object)
    {
        return KafkaA2aPushConfig.builder()
            .authorization(authorization.adaptFromJson(object.getJsonObject(AUTHORIZATION_NAME)))
            .build();
    }
}
