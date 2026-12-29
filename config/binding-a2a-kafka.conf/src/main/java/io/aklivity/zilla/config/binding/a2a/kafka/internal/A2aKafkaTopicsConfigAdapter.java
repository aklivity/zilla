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

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaTopicsConfig;
import io.aklivity.zilla.config.engine.ConfigAdapter;

public final class A2aKafkaTopicsConfigAdapter extends ConfigAdapter<A2aKafkaTopicsConfig, JsonObject>
{
    private static final String REQUESTS_NAME = "requests";
    private static final String REPLIES_NAME = "replies";
    private static final String NOTIFICATIONS_NAME = "notifications";

    private final A2aKafkaTopicConfigAdapter topic = new A2aKafkaTopicConfigAdapter();

    @Override
    public JsonObject adaptToJson(
        A2aKafkaTopicsConfig topics)
    {
        JsonObjectBuilder object = Json.createObjectBuilder()
            .add(REQUESTS_NAME, topic.adaptToJson(topics.requests))
            .add(REPLIES_NAME, topic.adaptToJson(topics.replies));

        if (topics.notifications != null)
        {
            object.add(NOTIFICATIONS_NAME, topic.adaptToJson(topics.notifications));
        }

        return object.build();
    }

    @Override
    public A2aKafkaTopicsConfig adaptFromJson(
        JsonObject object)
    {
        return A2aKafkaTopicsConfig.builder()
            .requests(topic.adaptFromJson(object.get(REQUESTS_NAME)))
            .replies(topic.adaptFromJson(object.get(REPLIES_NAME)))
            .notifications(object.containsKey(NOTIFICATIONS_NAME)
                ? topic.adaptFromJson(object.get(NOTIFICATIONS_NAME))
                : null)
            .build();
    }
}
