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

import java.util.List;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonValue;

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaAuthorizationConfig;
import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaCorrelationConfig;
import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaOptionsConfig;
import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaPushConfig;
import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.ConfigExtAdapter;
import io.aklivity.zilla.config.engine.OptionsConfig;

public final class A2aKafkaOptionsConfigAdapter extends ConfigAdapter.Extensible<OptionsConfig, JsonObject>
{
    private static final String TOPICS_NAME = "topics";
    private static final String AUTHORIZATION_NAME = "authorization";
    private static final String PUSH_NAME = "push";
    private static final String CORRELATION_NAME = "correlation";
    private static final String CORRELATION_HEADERS_NAME = "headers";
    private static final String CORRELATION_HEADERS_OPERATION_NAME = "operation";
    private static final String CORRELATION_HEADERS_AGENT_NAME = "agent";
    private static final String CORRELATION_HEADERS_CORRELATION_ID_NAME = "correlation-id";
    private static final String CORRELATION_HEADERS_REPLY_TO_NAME = "reply-to";
    private static final String CORRELATION_HEADERS_EXTENSIONS_NAME = "extensions";
    private static final String CORRELATION_HEADERS_CREDENTIALS_NAME = "credentials";
    private static final String CORRELATION_HEADERS_PUSH_ID_NAME = "push-id";

    private final A2aKafkaTopicsConfigAdapter topics = new A2aKafkaTopicsConfigAdapter();
    private final A2aKafkaAuthorizationConfigAdapter authorization = new A2aKafkaAuthorizationConfigAdapter();
    private final A2aKafkaPushConfigAdapter push = new A2aKafkaPushConfigAdapter();

    public A2aKafkaOptionsConfigAdapter(
        List<ConfigExtAdapter<OptionsConfig>> extensions)
    {
        super(extensions);
    }

    @Override
    public JsonObject adaptToJson(
        OptionsConfig options)
    {
        A2aKafkaOptionsConfig a2aKafkaOptions = (A2aKafkaOptionsConfig) options;

        JsonObjectBuilder object = Json.createObjectBuilder();

        if (a2aKafkaOptions.authorization != null)
        {
            object.add(AUTHORIZATION_NAME, authorization.adaptToJson(a2aKafkaOptions.authorization));
        }

        object.add(TOPICS_NAME, topics.adaptToJson(a2aKafkaOptions.topics));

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

        if (!A2aKafkaCorrelationConfig.PUSH_ID_DEFAULT.equals(correlation.pushId))
        {
            newHeaders.add(CORRELATION_HEADERS_PUSH_ID_NAME, correlation.pushId);
        }

        final JsonObject headersObject = newHeaders.build();
        if (!headersObject.isEmpty())
        {
            object.add(CORRELATION_NAME, Json.createObjectBuilder()
                .add(CORRELATION_HEADERS_NAME, headersObject));
        }

        if (a2aKafkaOptions.push != null)
        {
            object.add(PUSH_NAME, push.adaptToJson(a2aKafkaOptions.push));
        }

        injectExtensions(a2aKafkaOptions, object);

        return object.build();
    }

    @Override
    public OptionsConfig adaptFromJson(
        JsonObject object)
    {
        JsonObject correlation = object.containsKey(CORRELATION_NAME)
            ? object.getJsonObject(CORRELATION_NAME)
            : JsonValue.EMPTY_JSON_OBJECT;
        JsonObject headers = correlation.containsKey(CORRELATION_HEADERS_NAME)
            ? correlation.getJsonObject(CORRELATION_HEADERS_NAME)
            : JsonValue.EMPTY_JSON_OBJECT;

        A2aKafkaCorrelationConfig newCorrelation = A2aKafkaCorrelationConfig.builder()
            .operation(headers.getString(CORRELATION_HEADERS_OPERATION_NAME, A2aKafkaCorrelationConfig.OPERATION_DEFAULT))
            .agent(headers.getString(CORRELATION_HEADERS_AGENT_NAME, A2aKafkaCorrelationConfig.AGENT_DEFAULT))
            .correlationId(headers.getString(CORRELATION_HEADERS_CORRELATION_ID_NAME,
                A2aKafkaCorrelationConfig.CORRELATION_ID_DEFAULT))
            .replyTo(headers.getString(CORRELATION_HEADERS_REPLY_TO_NAME, A2aKafkaCorrelationConfig.REPLY_TO_DEFAULT))
            .extensions(headers.getString(CORRELATION_HEADERS_EXTENSIONS_NAME,
                A2aKafkaCorrelationConfig.EXTENSIONS_DEFAULT))
            .credentials(headers.getString(CORRELATION_HEADERS_CREDENTIALS_NAME,
                A2aKafkaCorrelationConfig.CREDENTIALS_DEFAULT))
            .pushId(headers.getString(CORRELATION_HEADERS_PUSH_ID_NAME, A2aKafkaCorrelationConfig.PUSH_ID_DEFAULT))
            .build();

        final A2aKafkaAuthorizationConfig newAuthorization = object.containsKey(AUTHORIZATION_NAME)
            ? authorization.adaptFromJson(object.getJsonObject(AUTHORIZATION_NAME))
            : null;

        final A2aKafkaPushConfig newPush = object.containsKey(PUSH_NAME)
            ? push.adaptFromJson(object.getJsonObject(PUSH_NAME))
            : null;

        return injectExtensions(object, A2aKafkaOptionsConfig.builder()
            .topics(topics.adaptFromJson(object.getJsonObject(TOPICS_NAME)))
            .correlation(newCorrelation)
            .authorization(newAuthorization)
            .push(newPush))
            .build();
    }
}
