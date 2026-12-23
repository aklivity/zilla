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
import jakarta.json.JsonValue;

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaAuthorizationConfig;
import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaCorrelationConfig;
import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaOptionsConfig;
import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.OptionsConfig;

public final class A2aKafkaOptionsConfigAdapter extends ConfigAdapter<OptionsConfig, JsonObject>
{
    private static final String AUTHORIZATION_NAME = "authorization";
    private static final String AUTHORIZATION_CREDENTIALS_NAME = "credentials";
    private static final String CORRELATION_NAME = "correlation";
    private static final String CORRELATION_HEADERS_NAME = "headers";
    private static final String CORRELATION_HEADERS_OPERATION_NAME = "operation";
    private static final String CORRELATION_HEADERS_AGENT_NAME = "agent";
    private static final String CORRELATION_HEADERS_CORRELATION_ID_NAME = "correlation-id";
    private static final String CORRELATION_HEADERS_CONFIG_ID_NAME = "config-id";
    private static final String CORRELATION_HEADERS_REPLY_TO_NAME = "reply-to";
    private static final String CORRELATION_HEADERS_EXTENSIONS_NAME = "extensions";
    private static final String CORRELATION_HEADERS_CREDENTIALS_NAME = "credentials";
    private static final String CORRELATION_TOPICS_NAME = "topics";
    private static final String CORRELATION_TOPICS_REQUESTS_NAME = "requests";
    private static final String CORRELATION_TOPICS_REPLIES_NAME = "replies";

    @Override
    public JsonObject adaptToJson(
        OptionsConfig options)
    {
        A2aKafkaOptionsConfig a2aKafkaOptions = (A2aKafkaOptionsConfig) options;

        JsonObjectBuilder object = Json.createObjectBuilder();

        A2aKafkaCorrelationConfig correlation = a2aKafkaOptions.correlation;

        JsonObjectBuilder newHeaders = Json.createObjectBuilder();

        if (!A2aKafkaCorrelationConfig.OPERATION_DEFAULT.equals(correlation.operation))
        {
            newHeaders.add(CORRELATION_HEADERS_OPERATION_NAME, correlation.operation);
        }

        if (!A2aKafkaCorrelationConfig.AGENT_DEFAULT.equals(correlation.agent))
        {
            newHeaders.add(CORRELATION_HEADERS_AGENT_NAME, correlation.agent);
        }

        if (!A2aKafkaCorrelationConfig.CORRELATION_ID_DEFAULT.equals(correlation.correlationId))
        {
            newHeaders.add(CORRELATION_HEADERS_CORRELATION_ID_NAME, correlation.correlationId);
        }

        if (!A2aKafkaCorrelationConfig.CONFIG_ID_DEFAULT.equals(correlation.configId))
        {
            newHeaders.add(CORRELATION_HEADERS_CONFIG_ID_NAME, correlation.configId);
        }

        if (!A2aKafkaCorrelationConfig.REPLY_TO_DEFAULT.equals(correlation.replyTo))
        {
            newHeaders.add(CORRELATION_HEADERS_REPLY_TO_NAME, correlation.replyTo);
        }

        if (!A2aKafkaCorrelationConfig.EXTENSIONS_DEFAULT.equals(correlation.extensions))
        {
            newHeaders.add(CORRELATION_HEADERS_EXTENSIONS_NAME, correlation.extensions);
        }

        if (!A2aKafkaCorrelationConfig.CREDENTIALS_DEFAULT.equals(correlation.credentials))
        {
            newHeaders.add(CORRELATION_HEADERS_CREDENTIALS_NAME, correlation.credentials);
        }

        JsonObjectBuilder newCorrelation = Json.createObjectBuilder();

        final JsonObject headersObject = newHeaders.build();
        if (!headersObject.isEmpty())
        {
            newCorrelation.add(CORRELATION_HEADERS_NAME, headersObject);
        }

        newCorrelation.add(CORRELATION_TOPICS_NAME, Json.createObjectBuilder()
            .add(CORRELATION_TOPICS_REQUESTS_NAME, correlation.requestsTopic)
            .add(CORRELATION_TOPICS_REPLIES_NAME, correlation.repliesTopic));

        object.add(CORRELATION_NAME, newCorrelation);

        A2aKafkaAuthorizationConfig authorization = a2aKafkaOptions.authorization;
        if (authorization != null)
        {
            object.add(AUTHORIZATION_NAME, Json.createObjectBuilder()
                .add(authorization.name, Json.createObjectBuilder()
                    .add(AUTHORIZATION_CREDENTIALS_NAME, authorization.credentials)));
        }

        return object.build();
    }

    @Override
    public OptionsConfig adaptFromJson(
        JsonObject object)
    {
        JsonObject correlation = object.getJsonObject(CORRELATION_NAME);
        JsonObject headers = correlation.containsKey(CORRELATION_HEADERS_NAME)
            ? correlation.getJsonObject(CORRELATION_HEADERS_NAME)
            : JsonValue.EMPTY_JSON_OBJECT;
        JsonObject topics = correlation.getJsonObject(CORRELATION_TOPICS_NAME);

        A2aKafkaCorrelationConfig newCorrelation = A2aKafkaCorrelationConfig.builder()
            .operation(headers.getString(CORRELATION_HEADERS_OPERATION_NAME, A2aKafkaCorrelationConfig.OPERATION_DEFAULT))
            .agent(headers.getString(CORRELATION_HEADERS_AGENT_NAME, A2aKafkaCorrelationConfig.AGENT_DEFAULT))
            .correlationId(headers.getString(CORRELATION_HEADERS_CORRELATION_ID_NAME,
                A2aKafkaCorrelationConfig.CORRELATION_ID_DEFAULT))
            .configId(headers.getString(CORRELATION_HEADERS_CONFIG_ID_NAME,
                A2aKafkaCorrelationConfig.CONFIG_ID_DEFAULT))
            .replyTo(headers.getString(CORRELATION_HEADERS_REPLY_TO_NAME, A2aKafkaCorrelationConfig.REPLY_TO_DEFAULT))
            .extensions(headers.getString(CORRELATION_HEADERS_EXTENSIONS_NAME,
                A2aKafkaCorrelationConfig.EXTENSIONS_DEFAULT))
            .credentials(headers.getString(CORRELATION_HEADERS_CREDENTIALS_NAME,
                A2aKafkaCorrelationConfig.CREDENTIALS_DEFAULT))
            .requestsTopic(topics.getString(CORRELATION_TOPICS_REQUESTS_NAME))
            .repliesTopic(topics.getString(CORRELATION_TOPICS_REPLIES_NAME))
            .build();

        A2aKafkaAuthorizationConfig newAuthorization = null;

        if (object.containsKey(AUTHORIZATION_NAME))
        {
            final JsonObject guards = object.getJsonObject(AUTHORIZATION_NAME);
            final String guard = guards.keySet().iterator().next();

            newAuthorization = A2aKafkaAuthorizationConfig.builder()
                .name(guard)
                .credentials(guards.getJsonObject(guard).getString(AUTHORIZATION_CREDENTIALS_NAME))
                .build();
        }

        return A2aKafkaOptionsConfig.builder()
            .authorization(newAuthorization)
            .correlation(newCorrelation)
            .build();
    }
}
