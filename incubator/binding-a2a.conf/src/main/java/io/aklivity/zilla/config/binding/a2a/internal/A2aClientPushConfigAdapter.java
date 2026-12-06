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
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;

import io.aklivity.zilla.config.binding.a2a.A2aClientPushConfig;
import io.aklivity.zilla.config.engine.ConfigAdapter;

public final class A2aClientPushConfigAdapter extends ConfigAdapter<A2aClientPushConfig, JsonObject>
{
    private static final String URL_NAME = "url";
    private static final String PATH_NAME = "path";
    private static final String STORE_NAME = "store";

    @Override
    public JsonObject adaptToJson(
        A2aClientPushConfig push)
    {
        JsonObjectBuilder object = Json.createObjectBuilder();

        object.add(URL_NAME, push.url);
        object.add(PATH_NAME, push.path);
        object.add(STORE_NAME, push.store);

        return object.build();
    }

    @Override
    public A2aClientPushConfig adaptFromJson(
        JsonObject object)
    {
        return A2aClientPushConfig.builder()
            .url(object.getString(URL_NAME))
            .path(object.getString(PATH_NAME))
            .store(object.getString(STORE_NAME))
            .build();
    }
}
