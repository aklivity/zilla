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
package io.aklivity.zilla.config.binding.kafka.a2a.internal;

import java.util.ArrayList;
import java.util.List;

import jakarta.json.Json;
import jakarta.json.JsonArray;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;

import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aConditionConfig;
import io.aklivity.zilla.config.engine.ConditionConfig;
import io.aklivity.zilla.config.engine.ConfigAdapter;

public final class KafkaA2aConditionConfigAdapter extends ConfigAdapter<ConditionConfig, JsonObject>
{
    private static final String TOPIC_NAME = "topic";
    private static final String REPLY_TO_NAME = "reply-to";
    private static final String AGENT_NAME = "agent";
    private static final String OPERATION_NAME = "operation";

    @Override
    public JsonObject adaptToJson(
        ConditionConfig condition)
    {
        KafkaA2aConditionConfig kafkaA2aCondition = (KafkaA2aConditionConfig) condition;

        JsonObjectBuilder object = Json.createObjectBuilder();

        if (kafkaA2aCondition.topic != null)
        {
            object.add(TOPIC_NAME, kafkaA2aCondition.topic);
        }

        if (kafkaA2aCondition.replyTo != null)
        {
            object.add(REPLY_TO_NAME, kafkaA2aCondition.replyTo);
        }

        if (kafkaA2aCondition.agent != null)
        {
            adaptToJson(object, AGENT_NAME, kafkaA2aCondition.agent);
        }

        if (kafkaA2aCondition.operation != null)
        {
            adaptToJson(object, OPERATION_NAME, kafkaA2aCondition.operation);
        }

        return object.build();
    }

    @Override
    public ConditionConfig adaptFromJson(
        JsonObject object)
    {
        return KafkaA2aConditionConfig.builder()
            .topic(object.getString(TOPIC_NAME, null))
            .replyTo(object.getString(REPLY_TO_NAME, null))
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
