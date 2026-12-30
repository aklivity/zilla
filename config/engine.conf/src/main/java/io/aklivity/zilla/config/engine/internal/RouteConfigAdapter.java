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

import static io.aklivity.zilla.config.engine.RouteConfigBuilder.GUARDED_DEFAULT;
import static io.aklivity.zilla.config.engine.RouteConfigBuilder.LIMITED_DEFAULT;
import static io.aklivity.zilla.config.engine.RouteConfigBuilder.WHEN_DEFAULT;

import java.util.List;
import java.util.Map;

import jakarta.json.Json;
import jakarta.json.JsonArray;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonNumber;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;

import io.aklivity.zilla.config.engine.BindingInfo;
import io.aklivity.zilla.config.engine.ConditionConfig;
import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.GenericRouteConfigBuilder;
import io.aklivity.zilla.config.engine.GuardedConfig;
import io.aklivity.zilla.config.engine.GuardedConfigBuilder;
import io.aklivity.zilla.config.engine.LimitCostConfig;
import io.aklivity.zilla.config.engine.LimitedConfig;
import io.aklivity.zilla.config.engine.LimitedConfigBuilder;
import io.aklivity.zilla.config.engine.RouteConfig;
import io.aklivity.zilla.config.engine.WithConfig;
import io.aklivity.zilla.runtime.common.lang.Quantity;

public class RouteConfigAdapter
{
    private static final String EXIT_NAME = "exit";
    private static final String WHEN_NAME = "when";
    private static final String WITH_NAME = "with";
    private static final String GUARDED_NAME = "guarded";
    private static final String LIMITED_NAME = "limited";
    private static final String COST_NAME = "cost";
    private static final String MEASURE_NAME = "measure";
    private static final String PER_NAME = "per";
    private static final String WEIGHT_NAME = "weight";

    private final ConfigAdapter<ConditionConfig, JsonObject> condition;
    private final ConfigAdapter<WithConfig, JsonObject> with;

    public RouteConfigAdapter(
        BindingInfo info)
    {
        this.condition = info.condition();
        this.with = info.with();
    }

    public JsonObject adaptToJson(
        RouteConfig route)
    {
        JsonObjectBuilder object = Json.createObjectBuilder();

        if (route.exit != null)
        {
            object.add(EXIT_NAME, route.exit);
        }

        if (!WHEN_DEFAULT.equals(route.when))
        {
            JsonArrayBuilder when = Json.createArrayBuilder();
            for (ConditionConfig config : route.when)
            {
                when.add(condition.adaptToJson(config));
            }
            object.add(WHEN_NAME, when);
        }

        if (route.with != null)
        {
            final JsonObject withObject = with.adaptToJson(route.with);
            if (withObject != null)
            {
                object.add(WITH_NAME, withObject);
            }
        }

        if (!GUARDED_DEFAULT.equals(route.guarded))
        {
            JsonObjectBuilder newGuarded = Json.createObjectBuilder();

            for (GuardedConfig guarded : route.guarded)
            {
                JsonArrayBuilder newRoles = Json.createArrayBuilder();
                guarded.roles.forEach(newRoles::add);
                newGuarded.add(guarded.name, newRoles);
            }

            object.add(GUARDED_NAME, newGuarded);
        }

        if (!LIMITED_DEFAULT.equals(route.limited))
        {
            JsonObjectBuilder newLimited = Json.createObjectBuilder();
            route.limited.forEach(l -> newLimited.add(l.name, adaptLimitedToJson(l)));
            object.add(LIMITED_NAME, newLimited);
        }

        return object.build();
    }

    public RouteConfig adaptFromJson(
        int index,
        JsonObject object)
    {
        GenericRouteConfigBuilder<RouteConfig> route = RouteConfig.builder()
            .order(index);

        if (object.containsKey(EXIT_NAME))
        {
            route.exit(object.getString(EXIT_NAME));
        }

        if (object.containsKey(WHEN_NAME))
        {
            for (JsonValue when : object.getJsonArray(WHEN_NAME))
            {
                route.when(condition.adaptFromJson(when.asJsonObject()));
            }
        }

        if (object.containsKey(WITH_NAME))
        {
            route.with(with.adaptFromJson(object.getJsonObject(WITH_NAME)));
        }

        if (object.containsKey(GUARDED_NAME))
        {
            JsonObject guarded = object.getJsonObject(GUARDED_NAME);
            for (String name : guarded.keySet())
            {
                GuardedConfigBuilder<?> guardedBy = route.guarded()
                    .name(name);

                guarded.getJsonArray(name)
                    .stream()
                    .map(JsonString.class::cast)
                    .map(JsonString::getString)
                    .forEach(guardedBy::role);

                guardedBy.build();
            }
        }

        if (object.containsKey(LIMITED_NAME))
        {
            for (Map.Entry<String, JsonValue> entry : object.getJsonObject(LIMITED_NAME).entrySet())
            {
                LimitedConfigBuilder<?> limitedBy = route.limited()
                    .name(entry.getKey());

                JsonValue cost = entry.getValue().asJsonObject().get(COST_NAME);
                if (cost != null)
                {
                    List<JsonValue> terms = cost instanceof JsonArray array ? array : List.of(cost);
                    terms.forEach(term -> adaptCostFromJson(limitedBy, term.asJsonObject()));
                }

                limitedBy.build();
            }
        }

        return route.build();
    }

    private static JsonObject adaptLimitedToJson(
        LimitedConfig limited)
    {
        JsonObjectBuilder object = Json.createObjectBuilder();

        if (limited.costs.size() == 1)
        {
            object.add(COST_NAME, adaptCostToJson(limited.costs.get(0)));
        }
        else if (!limited.costs.isEmpty())
        {
            JsonArrayBuilder costs = Json.createArrayBuilder();
            limited.costs.forEach(c -> costs.add(adaptCostToJson(c)));
            object.add(COST_NAME, costs);
        }

        return object.build();
    }

    private static JsonObject adaptCostToJson(
        LimitCostConfig cost)
    {
        JsonObjectBuilder object = Json.createObjectBuilder();

        if (!LimitCostConfig.MEASURE_COUNT.equals(cost.measure))
        {
            object.add(MEASURE_NAME, cost.measure);
        }

        if (cost.per != LimitCostConfig.PER_DEFAULT)
        {
            object.add(PER_NAME, cost.per);
        }

        if (cost.weight != LimitCostConfig.WEIGHT_DEFAULT)
        {
            object.add(WEIGHT_NAME, cost.weight);
        }

        return object.build();
    }

    private static void adaptCostFromJson(
        LimitedConfigBuilder<?> limited,
        JsonObject object)
    {
        String measure = object.getString(MEASURE_NAME, LimitCostConfig.MEASURE_COUNT);
        JsonValue per = object.get(PER_NAME);
        long weight = object.containsKey(WEIGHT_NAME)
            ? object.getJsonNumber(WEIGHT_NAME).longValueExact()
            : LimitCostConfig.WEIGHT_DEFAULT;

        limited.cost(measure, per != null ? adaptQuantity(per) : LimitCostConfig.PER_DEFAULT, weight);
    }

    private static long adaptQuantity(
        JsonValue value)
    {
        return value instanceof JsonNumber number
            ? number.longValueExact()
            : Quantity.parse(((JsonString) value).getString()).value();
    }
}
