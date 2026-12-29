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

package io.aklivity.zilla.config.binding.a2a.kafka.internal;

import jakarta.json.Json;
import jakarta.json.JsonObject;

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaPushConfig;
import io.aklivity.zilla.config.engine.ConfigAdapter;

public final class A2aKafkaPushConfigAdapter extends ConfigAdapter<A2aKafkaPushConfig, JsonObject>
{
    private static final String AUTHORIZATION_NAME = "authorization";

    private final A2aKafkaAuthorizationConfigAdapter authorization = new A2aKafkaAuthorizationConfigAdapter();

    @Override
    public JsonObject adaptToJson(
        A2aKafkaPushConfig push)
    {
        return Json.createObjectBuilder()
            .add(AUTHORIZATION_NAME, authorization.adaptToJson(push.authorization))
            .build();
    }

    @Override
    public A2aKafkaPushConfig adaptFromJson(
        JsonObject object)
    {
        return A2aKafkaPushConfig.builder()
            .authorization(authorization.adaptFromJson(object.getJsonObject(AUTHORIZATION_NAME)))
            .build();
    }
}
