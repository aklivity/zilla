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

import java.util.List;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonValue;

import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aAuthorizationConfig;
import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aCorrelationConfig;
import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aEntryConfig;
import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aOptionsConfig;
import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aPushConfig;
import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.ConfigExtAdapter;
import io.aklivity.zilla.config.engine.OptionsConfig;

public final class KafkaA2aOptionsConfigAdapter extends ConfigAdapter.Extensible<OptionsConfig, JsonObject>
{
    private static final String ENTRY_NAME = "entry";
    private static final String ENTRY_ACKS_NAME = "acks";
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

    private static final String ACKS_DEFAULT = KafkaA2aEntryConfig.ACKS_DEFAULT;

    private final KafkaA2aTopicsConfigAdapter topics = new KafkaA2aTopicsConfigAdapter();
    private final KafkaA2aAuthorizationConfigAdapter authorization = new KafkaA2aAuthorizationConfigAdapter();
    private final KafkaA2aPushConfigAdapter push = new KafkaA2aPushConfigAdapter();

    public KafkaA2aOptionsConfigAdapter(
        List<ConfigExtAdapter<OptionsConfig>> extensions)
    {
        super(extensions);
    }

    @Override
    public JsonObject adaptToJson(
        OptionsConfig options)
    {
        KafkaA2aOptionsConfig kafkaA2aOptions = (KafkaA2aOptionsConfig) options;

        JsonObjectBuilder object = Json.createObjectBuilder();

        if (kafkaA2aOptions.authorization != null)
        {
            object.add(AUTHORIZATION_NAME, authorization.adaptToJson(kafkaA2aOptions.authorization));
        }

        KafkaA2aEntryConfig entry = kafkaA2aOptions.entry;
        if (entry != null)
        {
            JsonObjectBuilder newEntry = Json.createObjectBuilder();

            if (!ACKS_DEFAULT.equals(entry.acks))
            {
                newEntry.add(ENTRY_ACKS_NAME, entry.acks);
            }

            if (entry.authorization != null)
            {
                newEntry.add(AUTHORIZATION_NAME, authorization.adaptToJson(entry.authorization));
            }

            object.add(ENTRY_NAME, newEntry);
        }

        object.add(TOPICS_NAME, topics.adaptToJson(kafkaA2aOptions.topics));

        KafkaA2aCorrelationConfig correlation = kafkaA2aOptions.correlation;

        JsonObjectBuilder newHeaders = Json.createObjectBuilder();

        if (!KafkaA2aCorrelationConfig.OPERATION_DEFAULT.equals(correlation.operation))
        {
            newHeaders.add(CORRELATION_HEADERS_OPERATION_NAME, correlation.operation);
        }

        if (!KafkaA2aCorrelationConfig.AGENT_DEFAULT.equals(correlation.agent))
        {
            newHeaders.add(CORRELATION_HEADERS_AGENT_NAME, correlation.agent);
        }

        if (!KafkaA2aCorrelationConfig.CORRELATION_ID_DEFAULT.equals(correlation.correlationId))
        {
            newHeaders.add(CORRELATION_HEADERS_CORRELATION_ID_NAME, correlation.correlationId);
        }

        if (!KafkaA2aCorrelationConfig.REPLY_TO_DEFAULT.equals(correlation.replyTo))
        {
            newHeaders.add(CORRELATION_HEADERS_REPLY_TO_NAME, correlation.replyTo);
        }

        if (!KafkaA2aCorrelationConfig.EXTENSIONS_DEFAULT.equals(correlation.extensions))
        {
            newHeaders.add(CORRELATION_HEADERS_EXTENSIONS_NAME, correlation.extensions);
        }

        if (!KafkaA2aCorrelationConfig.CREDENTIALS_DEFAULT.equals(correlation.credentials))
        {
            newHeaders.add(CORRELATION_HEADERS_CREDENTIALS_NAME, correlation.credentials);
        }

        if (!KafkaA2aCorrelationConfig.PUSH_ID_DEFAULT.equals(correlation.pushId))
        {
            newHeaders.add(CORRELATION_HEADERS_PUSH_ID_NAME, correlation.pushId);
        }

        final JsonObject headersObject = newHeaders.build();
        if (!headersObject.isEmpty())
        {
            object.add(CORRELATION_NAME, Json.createObjectBuilder()
                .add(CORRELATION_HEADERS_NAME, headersObject));
        }

        if (kafkaA2aOptions.push != null)
        {
            object.add(PUSH_NAME, push.adaptToJson(kafkaA2aOptions.push));
        }

        injectExtensions(kafkaA2aOptions, object);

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

        KafkaA2aCorrelationConfig newCorrelation = KafkaA2aCorrelationConfig.builder()
            .operation(headers.getString(CORRELATION_HEADERS_OPERATION_NAME, KafkaA2aCorrelationConfig.OPERATION_DEFAULT))
            .agent(headers.getString(CORRELATION_HEADERS_AGENT_NAME, KafkaA2aCorrelationConfig.AGENT_DEFAULT))
            .correlationId(headers.getString(CORRELATION_HEADERS_CORRELATION_ID_NAME,
                KafkaA2aCorrelationConfig.CORRELATION_ID_DEFAULT))
            .replyTo(headers.getString(CORRELATION_HEADERS_REPLY_TO_NAME, KafkaA2aCorrelationConfig.REPLY_TO_DEFAULT))
            .extensions(headers.getString(CORRELATION_HEADERS_EXTENSIONS_NAME,
                KafkaA2aCorrelationConfig.EXTENSIONS_DEFAULT))
            .credentials(headers.getString(CORRELATION_HEADERS_CREDENTIALS_NAME,
                KafkaA2aCorrelationConfig.CREDENTIALS_DEFAULT))
            .pushId(headers.getString(CORRELATION_HEADERS_PUSH_ID_NAME, KafkaA2aCorrelationConfig.PUSH_ID_DEFAULT))
            .build();

        final KafkaA2aAuthorizationConfig newAuthorization = object.containsKey(AUTHORIZATION_NAME)
            ? authorization.adaptFromJson(object.getJsonObject(AUTHORIZATION_NAME))
            : null;

        KafkaA2aEntryConfig newEntry = null;

        if (object.containsKey(ENTRY_NAME))
        {
            final JsonObject entry = object.getJsonObject(ENTRY_NAME);

            newEntry = KafkaA2aEntryConfig.builder()
                .acks(entry.getString(ENTRY_ACKS_NAME, ACKS_DEFAULT))
                .authorization(entry.containsKey(AUTHORIZATION_NAME)
                    ? authorization.adaptFromJson(entry.getJsonObject(AUTHORIZATION_NAME))
                    : null)
                .build();
        }

        final KafkaA2aPushConfig newPush = object.containsKey(PUSH_NAME)
            ? push.adaptFromJson(object.getJsonObject(PUSH_NAME))
            : null;

        return injectExtensions(object, KafkaA2aOptionsConfig.builder()
            .topics(topics.adaptFromJson(object.getJsonObject(TOPICS_NAME)))
            .correlation(newCorrelation)
            .authorization(newAuthorization)
            .entry(newEntry)
            .push(newPush))
            .build();
    }
}
