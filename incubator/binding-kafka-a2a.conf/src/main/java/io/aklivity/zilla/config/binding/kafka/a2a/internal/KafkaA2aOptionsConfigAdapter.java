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

import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aAuthorizationConfig;
import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aCorrelationConfig;
import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aFetchConfig;
import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aOptionsConfig;
import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.OptionsConfig;

public final class KafkaA2aOptionsConfigAdapter extends ConfigAdapter<OptionsConfig, JsonObject>
{
    private static final String ACKS_NAME = "acks";
    private static final String AUTHORIZATION_NAME = "authorization";
    private static final String AUTHORIZATION_CREDENTIALS_NAME = "credentials";
    private static final String FETCH_NAME = "fetch";
    private static final String CORRELATION_NAME = "correlation";
    private static final String CORRELATION_HEADERS_NAME = "headers";
    private static final String CORRELATION_HEADERS_OPERATION_NAME = "operation";
    private static final String CORRELATION_HEADERS_AGENT_NAME = "agent";
    private static final String CORRELATION_HEADERS_CORRELATION_ID_NAME = "correlation-id";
    private static final String CORRELATION_HEADERS_REPLY_TO_NAME = "reply-to";
    private static final String CORRELATION_HEADERS_EXTENSIONS_NAME = "extensions";
    private static final String CORRELATION_HEADERS_CREDENTIALS_NAME = "credentials";

    private static final String ACKS_DEFAULT = KafkaA2aOptionsConfig.DEFAULT.acks;
    private static final KafkaA2aCorrelationConfig CORRELATION_DEFAULT = KafkaA2aOptionsConfig.DEFAULT.correlation;

    @Override
    public JsonObject adaptToJson(
        OptionsConfig options)
    {
        KafkaA2aOptionsConfig kafkaA2aOptions = (KafkaA2aOptionsConfig) options;

        JsonObjectBuilder object = Json.createObjectBuilder();

        if (!ACKS_DEFAULT.equals(kafkaA2aOptions.acks))
        {
            object.add(ACKS_NAME, kafkaA2aOptions.acks);
        }

        KafkaA2aCorrelationConfig correlation = kafkaA2aOptions.correlation;
        if (correlation != null &&
            !CORRELATION_DEFAULT.equals(correlation))
        {
            JsonObjectBuilder newHeaders = Json.createObjectBuilder();

            if (!CORRELATION_DEFAULT.operation.equals(correlation.operation))
            {
                newHeaders.add(CORRELATION_HEADERS_OPERATION_NAME, correlation.operation);
            }

            if (!CORRELATION_DEFAULT.agent.equals(correlation.agent))
            {
                newHeaders.add(CORRELATION_HEADERS_AGENT_NAME, correlation.agent);
            }

            if (!CORRELATION_DEFAULT.correlationId.equals(correlation.correlationId))
            {
                newHeaders.add(CORRELATION_HEADERS_CORRELATION_ID_NAME, correlation.correlationId);
            }

            if (!CORRELATION_DEFAULT.replyTo.equals(correlation.replyTo))
            {
                newHeaders.add(CORRELATION_HEADERS_REPLY_TO_NAME, correlation.replyTo);
            }

            if (!CORRELATION_DEFAULT.extensions.equals(correlation.extensions))
            {
                newHeaders.add(CORRELATION_HEADERS_EXTENSIONS_NAME, correlation.extensions);
            }

            if (!CORRELATION_DEFAULT.credentials.equals(correlation.credentials))
            {
                newHeaders.add(CORRELATION_HEADERS_CREDENTIALS_NAME, correlation.credentials);
            }

            JsonObjectBuilder newCorrelation = Json.createObjectBuilder();
            newCorrelation.add(CORRELATION_HEADERS_NAME, newHeaders);

            object.add(CORRELATION_NAME, newCorrelation);
        }

        KafkaA2aAuthorizationConfig authorization = kafkaA2aOptions.authorization;
        if (authorization != null)
        {
            object.add(AUTHORIZATION_NAME, Json.createObjectBuilder()
                .add(authorization.name, Json.createObjectBuilder()
                    .add(AUTHORIZATION_CREDENTIALS_NAME, authorization.credentials)));
        }

        KafkaA2aFetchConfig fetch = kafkaA2aOptions.fetch;
        if (fetch != null)
        {
            JsonObjectBuilder newFetch = Json.createObjectBuilder();

            if (fetch.authorization != null)
            {
                newFetch.add(AUTHORIZATION_NAME, Json.createObjectBuilder()
                    .add(fetch.authorization.name, Json.createObjectBuilder()
                        .add(AUTHORIZATION_CREDENTIALS_NAME, fetch.authorization.credentials)));
            }

            object.add(FETCH_NAME, newFetch);
        }

        return object.build();
    }

    @Override
    public OptionsConfig adaptFromJson(
        JsonObject object)
    {
        String newAcks = object.getString(ACKS_NAME, ACKS_DEFAULT);

        KafkaA2aCorrelationConfig newCorrelation = CORRELATION_DEFAULT;

        if (object.containsKey(CORRELATION_NAME))
        {
            JsonObject correlation = object.getJsonObject(CORRELATION_NAME);
            if (correlation.containsKey(CORRELATION_HEADERS_NAME))
            {
                JsonObject headers = correlation.getJsonObject(CORRELATION_HEADERS_NAME);

                newCorrelation = KafkaA2aCorrelationConfig.builder()
                    .operation(headers.getString(CORRELATION_HEADERS_OPERATION_NAME, CORRELATION_DEFAULT.operation))
                    .agent(headers.getString(CORRELATION_HEADERS_AGENT_NAME, CORRELATION_DEFAULT.agent))
                    .correlationId(headers.getString(CORRELATION_HEADERS_CORRELATION_ID_NAME,
                        CORRELATION_DEFAULT.correlationId))
                    .replyTo(headers.getString(CORRELATION_HEADERS_REPLY_TO_NAME, CORRELATION_DEFAULT.replyTo))
                    .extensions(headers.getString(CORRELATION_HEADERS_EXTENSIONS_NAME, CORRELATION_DEFAULT.extensions))
                    .credentials(headers.getString(CORRELATION_HEADERS_CREDENTIALS_NAME, CORRELATION_DEFAULT.credentials))
                    .build();
            }
        }

        KafkaA2aAuthorizationConfig newAuthorization = null;

        if (object.containsKey(AUTHORIZATION_NAME))
        {
            final JsonObject guards = object.getJsonObject(AUTHORIZATION_NAME);
            final String guard = guards.keySet().iterator().next();

            newAuthorization = KafkaA2aAuthorizationConfig.builder()
                .name(guard)
                .credentials(guards.getJsonObject(guard).getString(AUTHORIZATION_CREDENTIALS_NAME))
                .build();
        }

        KafkaA2aFetchConfig newFetch = null;

        if (object.containsKey(FETCH_NAME))
        {
            final JsonObject fetch = object.getJsonObject(FETCH_NAME);

            KafkaA2aAuthorizationConfig fetchAuthorization = null;

            if (fetch.containsKey(AUTHORIZATION_NAME))
            {
                final JsonObject fetchGuards = fetch.getJsonObject(AUTHORIZATION_NAME);
                final String fetchGuard = fetchGuards.keySet().iterator().next();

                fetchAuthorization = KafkaA2aAuthorizationConfig.builder()
                    .name(fetchGuard)
                    .credentials(fetchGuards.getJsonObject(fetchGuard).getString(AUTHORIZATION_CREDENTIALS_NAME))
                    .build();
            }

            newFetch = KafkaA2aFetchConfig.builder()
                .authorization(fetchAuthorization)
                .build();
        }

        return KafkaA2aOptionsConfig.builder()
            .authorization(newAuthorization)
            .fetch(newFetch)
            .acks(newAcks)
            .correlation(newCorrelation)
            .build();
    }
}
