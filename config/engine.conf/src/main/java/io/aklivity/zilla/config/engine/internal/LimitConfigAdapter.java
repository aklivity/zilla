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
package io.aklivity.zilla.config.engine.internal;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;

import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.GenericLimitConfig;
import io.aklivity.zilla.config.engine.GenericLimitConfigBuilder;
import io.aklivity.zilla.config.engine.LimitConfig;
import io.aklivity.zilla.config.engine.LimitInfo;
import io.aklivity.zilla.config.engine.OptionsConfig;

public class LimitConfigAdapter
{
    private static final String TYPE_NAME = "type";
    private static final String STORE_NAME = "store";
    private static final String OPTIONS_NAME = "options";
    private static final String TELEMETRY_NAME = "telemetry";

    private final TelemetryRefConfigAdapter telemetryRef = new TelemetryRefConfigAdapter();

    private final String type;
    private final ConfigAdapter<OptionsConfig, JsonObject> options;

    public LimitConfigAdapter(
        LimitInfo info)
    {
        this.type = info.type();
        this.options = info.options();
    }

    public JsonObject adaptToJson(
        LimitConfig limit)
    {
        JsonObjectBuilder object = Json.createObjectBuilder();

        object.add(TYPE_NAME, limit.type);

        if (limit.store != null)
        {
            object.add(STORE_NAME, limit.store);
        }

        if (limit.options != null)
        {
            object.add(OPTIONS_NAME, options.adaptToJson(limit.options));
        }

        if (limit.telemetryRef != null)
        {
            object.add(TELEMETRY_NAME, telemetryRef.adaptToJson(limit.telemetryRef));
        }

        return object.build();
    }

    public LimitConfig adaptFromJson(
        String namespace,
        String name,
        JsonObject object)
    {
        GenericLimitConfigBuilder<GenericLimitConfig> limit = GenericLimitConfig.builder()
            .namespace(namespace)
            .name(name)
            .type(type);

        if (object.containsKey(STORE_NAME))
        {
            limit.store(object.getString(STORE_NAME));
        }

        if (object.containsKey(OPTIONS_NAME))
        {
            limit.options(options.adaptFromJson(object.getJsonObject(OPTIONS_NAME)));
        }

        if (object.containsKey(TELEMETRY_NAME))
        {
            limit.telemetry(telemetryRef.adaptFromJson(object.getJsonObject(TELEMETRY_NAME)));
        }

        return limit.build();
    }
}
