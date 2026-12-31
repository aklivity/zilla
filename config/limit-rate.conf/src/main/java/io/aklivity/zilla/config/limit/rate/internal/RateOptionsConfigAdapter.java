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
package io.aklivity.zilla.config.limit.rate.internal;

import static java.util.Locale.ROOT;

import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.json.Json;
import jakarta.json.JsonNumber;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;

import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.OptionsConfig;
import io.aklivity.zilla.config.limit.rate.RateOptionsConfig;
import io.aklivity.zilla.config.limit.rate.RatePeriod;
import io.aklivity.zilla.runtime.common.lang.Quantity;

public final class RateOptionsConfigAdapter extends ConfigAdapter<OptionsConfig, JsonObject>
{
    private static final String COUNTER_NAME = "counter";
    private static final String ALLOWANCE_NAME = "allowance";
    private static final String TIER_NAME = "tier";
    private static final String TIERS_NAME = "tiers";
    private static final String PERIOD_NAME = "period";
    private static final String BURST_NAME = "burst";

    @Override
    public JsonObject adaptToJson(
        OptionsConfig options)
    {
        final RateOptionsConfig rate = (RateOptionsConfig) options;
        final JsonObjectBuilder object = Json.createObjectBuilder();

        if (rate.counter != null)
        {
            object.add(COUNTER_NAME, rate.counter);
        }

        if (rate.allowance != null)
        {
            object.add(ALLOWANCE_NAME, rate.allowance);
        }

        if (rate.tier != null)
        {
            object.add(TIER_NAME, rate.tier);
        }

        if (rate.tiers != null)
        {
            final JsonObjectBuilder tiers = Json.createObjectBuilder();
            rate.tiers.forEach(tiers::add);
            object.add(TIERS_NAME, tiers);
        }

        object.add(PERIOD_NAME, rate.period.name().toLowerCase(ROOT));

        if (rate.burst != 0L)
        {
            object.add(BURST_NAME, rate.burst);
        }

        return object.build();
    }

    @Override
    public OptionsConfig adaptFromJson(
        JsonObject object)
    {
        final String counter = object.getString(COUNTER_NAME, null);
        final String allowance = object.containsKey(ALLOWANCE_NAME) ? asText(object.get(ALLOWANCE_NAME)) : null;
        final String tier = object.getString(TIER_NAME, null);
        final Map<String, String> tiers = object.containsKey(TIERS_NAME) ? asTiers(object.getJsonObject(TIERS_NAME)) : null;
        final RatePeriod period = RatePeriod.valueOf(object.getString(PERIOD_NAME).toUpperCase(ROOT));
        final long burst = object.containsKey(BURST_NAME) ? Quantity.parse(asText(object.get(BURST_NAME))).value() : 0L;

        return new RateOptionsConfig(counter, allowance, tier, tiers, period, burst);
    }

    private static Map<String, String> asTiers(
        JsonObject object)
    {
        final Map<String, String> tiers = new LinkedHashMap<>();
        object.forEach((name, value) -> tiers.put(name, asText(value)));
        return tiers;
    }

    private static String asText(
        JsonValue value)
    {
        return value instanceof JsonNumber number
            ? Long.toString(number.longValueExact())
            : ((JsonString) value).getString();
    }
}
