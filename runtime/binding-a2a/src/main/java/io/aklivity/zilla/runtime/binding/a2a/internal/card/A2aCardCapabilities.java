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
package io.aklivity.zilla.runtime.binding.a2a.internal.card;

import java.util.function.Predicate;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonValue;

public final class A2aCardCapabilities
{
    private static final String CAPABILITIES = "capabilities";
    private static final String STREAMING = "streaming";
    private static final String PUSH_NOTIFICATIONS = "pushNotifications";
    private static final String EXTENDED_AGENT_CARD = "extendedAgentCard";

    public static JsonObject derive(
        JsonObject card,
        Predicate<String> permits)
    {
        JsonObject derived = card;

        if (card.get(CAPABILITIES) instanceof JsonObject capabilities)
        {
            final JsonObjectBuilder builder = Json.createObjectBuilder(capabilities);

            retract(capabilities, builder, STREAMING, permits.test("SendStreamingMessage") || permits.test("SubscribeToTask"));
            retract(capabilities, builder, PUSH_NOTIFICATIONS, permits.test("CreateTaskPushNotificationConfig"));
            retract(capabilities, builder, EXTENDED_AGENT_CARD, permits.test("GetExtendedAgentCard"));

            final JsonObject retracted = builder.build();

            if (!retracted.equals(capabilities))
            {
                derived = Json.createObjectBuilder(card).add(CAPABILITIES, retracted).build();
            }
        }

        return derived;
    }

    private static void retract(
        JsonObject capabilities,
        JsonObjectBuilder builder,
        String name,
        boolean permitted)
    {
        if (!permitted && capabilities.get(name) == JsonValue.TRUE)
        {
            builder.add(name, false);
        }
    }

    private A2aCardCapabilities()
    {
    }
}
