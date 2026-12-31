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
package io.aklivity.zilla.config.limit.quota.internal;

import static java.util.Locale.ROOT;

import jakarta.json.Json;
import jakarta.json.JsonNumber;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;

import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.OptionsConfig;
import io.aklivity.zilla.config.limit.quota.QuotaOptionsConfig;
import io.aklivity.zilla.config.limit.quota.QuotaPeriod;

public final class QuotaOptionsConfigAdapter extends ConfigAdapter<OptionsConfig, JsonObject>
{
    private static final String COUNTER_NAME = "counter";
    private static final String ALLOWANCE_NAME = "allowance";
    private static final String PERIOD_NAME = "period";
    private static final String UNIT_NAME = "unit";
    private static final String ANCHOR_NAME = "anchor";

    @Override
    public JsonObject adaptToJson(
        OptionsConfig options)
    {
        final QuotaOptionsConfig quota = (QuotaOptionsConfig) options;
        final JsonObjectBuilder object = Json.createObjectBuilder();

        if (quota.counter != null)
        {
            object.add(COUNTER_NAME, quota.counter);
        }

        if (quota.allowance != null)
        {
            object.add(ALLOWANCE_NAME, quota.allowance);
        }

        final String unit = quota.period.name().toLowerCase(ROOT);
        if (quota.anchor != null)
        {
            object.add(PERIOD_NAME, Json.createObjectBuilder()
                .add(UNIT_NAME, unit)
                .add(ANCHOR_NAME, quota.anchor));
        }
        else
        {
            object.add(PERIOD_NAME, unit);
        }

        return object.build();
    }

    @Override
    public OptionsConfig adaptFromJson(
        JsonObject object)
    {
        final String counter = object.getString(COUNTER_NAME, null);
        final String allowance = object.containsKey(ALLOWANCE_NAME) ? asText(object.get(ALLOWANCE_NAME)) : null;
        final JsonValue period = object.get(PERIOD_NAME);
        final boolean anchored = period instanceof JsonObject;
        final String unit = anchored ? ((JsonObject) period).getString(UNIT_NAME) : ((JsonString) period).getString();
        final String anchor = anchored ? ((JsonObject) period).getString(ANCHOR_NAME, null) : null;

        return new QuotaOptionsConfig(counter, allowance, QuotaPeriod.valueOf(unit.toUpperCase(ROOT)), anchor);
    }

    private static String asText(
        JsonValue value)
    {
        return value instanceof JsonNumber number
            ? Long.toString(number.longValueExact())
            : ((JsonString) value).getString();
    }
}
