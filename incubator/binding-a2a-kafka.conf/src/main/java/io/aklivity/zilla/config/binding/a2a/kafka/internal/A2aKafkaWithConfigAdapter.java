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

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaCapability;
import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaWithConfig;
import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.WithConfig;

public final class A2aKafkaWithConfigAdapter extends ConfigAdapter<WithConfig, JsonObject>
{
    private static final String CAPABILITY_NAME = "capability";
    private static final String TOPIC_NAME = "topic";
    private static final String ACKS_NAME = "acks";
    private static final String REPLY_TO_NAME = "reply-to";

    @Override
    public JsonObject adaptToJson(
        WithConfig with)
    {
        A2aKafkaWithConfig a2aKafkaWith = (A2aKafkaWithConfig) with;

        JsonObjectBuilder object = Json.createObjectBuilder();

        object.add(CAPABILITY_NAME, a2aKafkaWith.capability.asString());
        object.add(TOPIC_NAME, a2aKafkaWith.topic);

        if (a2aKafkaWith.capability == A2aKafkaCapability.PRODUCE)
        {
            if (!A2aKafkaWithConfig.ACKS_DEFAULT.equals(a2aKafkaWith.acks))
            {
                object.add(ACKS_NAME, a2aKafkaWith.acks);
            }

            if (a2aKafkaWith.replyTo != null)
            {
                object.add(REPLY_TO_NAME, a2aKafkaWith.replyTo);
            }
        }

        return object.build();
    }

    @Override
    public WithConfig adaptFromJson(
        JsonObject object)
    {
        A2aKafkaWithConfig with = A2aKafkaWithConfig.builder()
            .capability(A2aKafkaCapability.of(object.getString(CAPABILITY_NAME)))
            .topic(object.getString(TOPIC_NAME))
            .acks(object.getString(ACKS_NAME, A2aKafkaWithConfig.ACKS_DEFAULT))
            .replyTo(object.getString(REPLY_TO_NAME, null))
            .build();

        return with;
    }
}
