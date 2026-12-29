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
import jakarta.json.JsonObjectBuilder;
import jakarta.json.bind.adapter.JsonbAdapter;

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaTestMaskConfig;

public final class A2aKafkaTestMaskConfigAdapter implements JsonbAdapter<A2aKafkaTestMaskConfig, JsonObject>
{
    private static final String KEY_NAME = "key";
    private static final String REFUSE_NAME = "refuse";

    @Override
    public JsonObject adaptToJson(
        A2aKafkaTestMaskConfig mask)
    {
        final JsonObjectBuilder object = Json.createObjectBuilder()
            .add(KEY_NAME, mask.key);

        if (mask.refuse != null)
        {
            object.add(REFUSE_NAME, mask.refuse);
        }

        return object.build();
    }

    @Override
    public A2aKafkaTestMaskConfig adaptFromJson(
        JsonObject object)
    {
        return new A2aKafkaTestMaskConfig(object.getString(KEY_NAME), object.getString(REFUSE_NAME, null));
    }
}
