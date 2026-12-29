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

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;

import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aTopicsConfig;
import io.aklivity.zilla.config.engine.ConfigAdapter;

public final class KafkaA2aTopicsConfigAdapter extends ConfigAdapter<KafkaA2aTopicsConfig, JsonObject>
{
    private static final String REQUESTS_NAME = "requests";
    private static final String REPLIES_NAME = "replies";
    private static final String NOTIFICATIONS_NAME = "notifications";

    private final KafkaA2aTopicConfigAdapter topic = new KafkaA2aTopicConfigAdapter();

    @Override
    public JsonObject adaptToJson(
        KafkaA2aTopicsConfig topics)
    {
        JsonObjectBuilder object = Json.createObjectBuilder()
            .add(REQUESTS_NAME, topic.adaptToJson(topics.requests));

        if (topics.replies != null)
        {
            object.add(REPLIES_NAME, topic.adaptToJson(topics.replies));
        }

        if (topics.notifications != null)
        {
            object.add(NOTIFICATIONS_NAME, topic.adaptToJson(topics.notifications));
        }

        return object.build();
    }

    @Override
    public KafkaA2aTopicsConfig adaptFromJson(
        JsonObject object)
    {
        return KafkaA2aTopicsConfig.builder()
            .requests(topic.adaptFromJson(object.get(REQUESTS_NAME)))
            .replies(object.containsKey(REPLIES_NAME)
                ? topic.adaptFromJson(object.get(REPLIES_NAME))
                : null)
            .notifications(object.containsKey(NOTIFICATIONS_NAME)
                ? topic.adaptFromJson(object.get(NOTIFICATIONS_NAME))
                : null)
            .build();
    }
}
