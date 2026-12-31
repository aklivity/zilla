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
package io.aklivity.zilla.config.engine.test.internal.limit.config;

import java.time.Duration;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;

import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.OptionsConfig;

public final class TestLimitOptionsConfigAdapter extends ConfigAdapter<OptionsConfig, JsonObject>
{
    private static final String PERMITS_NAME = "permits";
    private static final String RETRY_NAME = "retry";
    private static final String GUARDED_NAME = "guarded";
    private static final String KIND_NAME = "kind";

    @Override
    public JsonObject adaptToJson(
        OptionsConfig options)
    {
        final TestLimitOptionsConfig test = (TestLimitOptionsConfig) options;
        final JsonObjectBuilder object = Json.createObjectBuilder();

        object.add(PERMITS_NAME, test.permits);

        if (test.retry != null)
        {
            object.add(RETRY_NAME, test.retry.toString());
        }

        if (test.guarded)
        {
            object.add(GUARDED_NAME, true);
        }

        if (test.kind != null)
        {
            object.add(KIND_NAME, test.kind);
        }

        return object.build();
    }

    @Override
    public OptionsConfig adaptFromJson(
        JsonObject object)
    {
        final long permits = object.getJsonNumber(PERMITS_NAME).longValue();
        final Duration retry = object.containsKey(RETRY_NAME) ? Duration.parse(object.getString(RETRY_NAME)) : null;

        return new TestLimitOptionsConfig(permits, retry, object.getBoolean(GUARDED_NAME, false),
            object.getString(KIND_NAME, null));
    }
}
