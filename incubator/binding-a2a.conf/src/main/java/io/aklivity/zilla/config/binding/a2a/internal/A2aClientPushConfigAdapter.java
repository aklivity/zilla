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

import java.util.List;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;

import io.aklivity.zilla.config.binding.a2a.A2aClientPushConfig;
import io.aklivity.zilla.config.binding.a2a.A2aClientPushConfigBuilder;
import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.ConfigExtAdapter;
import io.aklivity.zilla.config.engine.OptionsConfig;

public final class A2aClientPushConfigAdapter extends ConfigAdapter<A2aClientPushConfig, JsonObject>
{
    private static final String URL_NAME = "url";
    private static final String PATH_NAME = "path";
    private static final String STORE_NAME = "store";

    private final List<ConfigExtAdapter<OptionsConfig>> extensions;

    public A2aClientPushConfigAdapter(
        List<ConfigExtAdapter<OptionsConfig>> extensions)
    {
        this.extensions = extensions;
    }

    @Override
    public JsonObject adaptToJson(
        A2aClientPushConfig push)
    {
        JsonObjectBuilder object = Json.createObjectBuilder();

        object.add(URL_NAME, push.url);
        object.add(PATH_NAME, push.path);
        object.add(STORE_NAME, push.store);

        extensions.forEach(extension -> extension.adaptToJson(push, object));

        return object.build();
    }

    @Override
    public A2aClientPushConfig adaptFromJson(
        JsonObject object)
    {
        A2aClientPushConfigBuilder<A2aClientPushConfig> builder = A2aClientPushConfig.builder()
            .url(object.getString(URL_NAME))
            .path(object.getString(PATH_NAME))
            .store(object.getString(STORE_NAME));

        for (ConfigExtAdapter<OptionsConfig> extension : extensions)
        {
            builder = extension.adaptFromJson(object, builder);
        }

        return builder.build();
    }
}
