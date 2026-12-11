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

import java.util.ArrayList;
import java.util.List;

import jakarta.json.Json;
import jakarta.json.JsonArray;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaConditionConfig;
import io.aklivity.zilla.config.engine.ConditionConfig;
import io.aklivity.zilla.config.engine.ConfigAdapter;

public final class A2aKafkaConditionConfigAdapter extends ConfigAdapter<ConditionConfig, JsonObject>
{
    private static final String AGENT_NAME = "agent";
    private static final String OPERATION_NAME = "operation";

    @Override
    public JsonObject adaptToJson(
        ConditionConfig condition)
    {
        A2aKafkaConditionConfig a2aKafkaCondition = (A2aKafkaConditionConfig) condition;

        JsonObjectBuilder object = Json.createObjectBuilder();

        if (a2aKafkaCondition.agent != null)
        {
            adaptToJson(object, AGENT_NAME, a2aKafkaCondition.agent);
        }

        if (a2aKafkaCondition.operation != null)
        {
            adaptToJson(object, OPERATION_NAME, a2aKafkaCondition.operation);
        }

        return object.build();
    }

    @Override
    public ConditionConfig adaptFromJson(
        JsonObject object)
    {
        return A2aKafkaConditionConfig.builder()
            .agents(adaptFromJson(object, AGENT_NAME))
            .operations(adaptFromJson(object, OPERATION_NAME))
            .build();
    }

    private static void adaptToJson(
        JsonObjectBuilder object,
        String name,
        List<String> values)
    {
        if (values.size() == 1)
        {
            object.add(name, values.get(0));
        }
        else
        {
            JsonArrayBuilder array = Json.createArrayBuilder();
            values.forEach(array::add);
            object.add(name, array);
        }
    }

    private static List<String> adaptFromJson(
        JsonObject object,
        String name)
    {
        List<String> values = null;

        if (object.containsKey(name))
        {
            JsonValue value = object.get(name);
            List<String> newValues = new ArrayList<>();

            if (value instanceof JsonArray)
            {
                ((JsonArray) value).forEach(item -> newValues.add(((JsonString) item).getString()));
            }
            else
            {
                newValues.add(((JsonString) value).getString());
            }

            values = newValues;
        }

        return values;
    }
}
