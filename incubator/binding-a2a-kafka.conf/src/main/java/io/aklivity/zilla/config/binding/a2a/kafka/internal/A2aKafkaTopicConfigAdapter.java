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

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaTopicConfig;
import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaTopicConfigBuilder;
import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.ModelConfigAdapter;

public final class A2aKafkaTopicConfigAdapter extends ConfigAdapter<A2aKafkaTopicConfig, JsonValue>
{
    private static final String NAME_NAME = "name";
    private static final String VALUE_NAME = "value";

    private final ModelConfigAdapter model = new ModelConfigAdapter();

    @Override
    public JsonValue adaptToJson(
        A2aKafkaTopicConfig topic)
    {
        final JsonValue result;

        if (topic.value == null)
        {
            result = Json.createValue(topic.name);
        }
        else
        {
            model.adaptType(topic.value.model);

            result = Json.createObjectBuilder()
                .add(NAME_NAME, topic.name)
                .add(VALUE_NAME, model.adaptToJson(topic.value))
                .build();
        }

        return result;
    }

    @Override
    public A2aKafkaTopicConfig adaptFromJson(
        JsonValue value)
    {
        A2aKafkaTopicConfigBuilder<A2aKafkaTopicConfig> topic = A2aKafkaTopicConfig.builder();

        if (value instanceof JsonString string)
        {
            topic.name(string.getString());
        }
        else
        {
            JsonObject object = value.asJsonObject();

            topic.name(object.getString(NAME_NAME));

            if (object.containsKey(VALUE_NAME))
            {
                topic.value(model.adaptFromJson(object.get(VALUE_NAME)));
            }
        }

        return topic.build();
    }
}
