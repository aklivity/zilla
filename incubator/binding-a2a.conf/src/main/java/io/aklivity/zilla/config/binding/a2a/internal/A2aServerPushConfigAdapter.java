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
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonString;

import io.aklivity.zilla.config.binding.a2a.A2aServerPushConfig;
import io.aklivity.zilla.config.binding.a2a.A2aServerPushConfigBuilder;
import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.ConfigExtAdapter;
import io.aklivity.zilla.config.engine.OptionsConfig;

public final class A2aServerPushConfigAdapter extends ConfigAdapter<A2aServerPushConfig, JsonObject>
{
    private static final String EXIT_NAME = "exit";
    private static final String ALLOW_NAME = "allow";
    private static final String STORE_NAME = "store";

    private final List<ConfigExtAdapter<OptionsConfig>> extensions;

    public A2aServerPushConfigAdapter(
        List<ConfigExtAdapter<OptionsConfig>> extensions)
    {
        this.extensions = extensions;
    }

    @Override
    public JsonObject adaptToJson(
        A2aServerPushConfig push)
    {
        JsonObjectBuilder object = Json.createObjectBuilder();

        object.add(EXIT_NAME, push.exit);

        if (push.allow != null)
        {
            JsonArrayBuilder allow = Json.createArrayBuilder();
            push.allow.forEach(allow::add);
            object.add(ALLOW_NAME, allow);
        }

        object.add(STORE_NAME, push.store);

        extensions.forEach(extension -> extension.adaptToJson(push, object));

        return object.build();
    }

    @Override
    public A2aServerPushConfig adaptFromJson(
        JsonObject object)
    {
        A2aServerPushConfigBuilder<A2aServerPushConfig> builder = A2aServerPushConfig.builder()
            .exit(object.getString(EXIT_NAME))
            .store(object.getString(STORE_NAME));

        if (object.containsKey(ALLOW_NAME))
        {
            builder.allow(object.getJsonArray(ALLOW_NAME).getValuesAs(JsonString.class).stream()
                .map(JsonString::getString)
                .toList());
        }

        for (ConfigExtAdapter<OptionsConfig> extension : extensions)
        {
            builder = extension.adaptFromJson(object, builder);
        }

        return builder.build();
    }
}
