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
package io.aklivity.zilla.config.engine.test.internal.guard.config;

import static io.aklivity.zilla.config.engine.test.internal.guard.config.TestGuardOptionsConfigBuilder.DEFAULT_CHALLENGE_NEVER;
import static io.aklivity.zilla.config.engine.test.internal.guard.config.TestGuardOptionsConfigBuilder.DEFAULT_LIFETIME_FOREVER;
import static io.aklivity.zilla.config.engine.test.internal.guard.config.TestGuardOptionsConfigBuilder.DEFAULT_MAX_SESSIONS_UNLIMITED;

import java.time.Duration;
import java.util.List;

import jakarta.json.Json;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonString;

import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.OptionsConfig;

public final class TestGuardOptionsConfigAdapter extends ConfigAdapter<OptionsConfig, JsonObject>
{
    private static final String CREDENTIALS_NAME = "credentials";
    private static final String LIFETIME_NAME = "lifetime";
    private static final String LIFETIMES_NAME = "lifetimes";
    private static final String CHALLENGE_NAME = "challenge";
    private static final String ROLES_NAME = "roles";
    private static final String IDENTITY_NAME = "identity";
    private static final String ATTRIBUTES_NAME = "attributes";
    private static final String SUBJECTS_NAME = "subjects";
    private static final String PREAUTHORIZE_NAME = "preauthorize";
    private static final String ACQUIRE_NAME = "acquire";
    private static final String ACQUIRE_DEFERRED = "deferred";
    private static final String MAX_SESSIONS_NAME = "max-sessions";
    private static final String VAULT_NAME = "vault";
    private static final String INJECT_NAME = "inject";
    private static final String INJECT_IDENTITY_NAME = "identity";
    private static final String INJECT_CREDENTIALS_NAME = "credentials";

    @Override
    public JsonObject adaptToJson(
        OptionsConfig options)
    {
        TestGuardOptionsConfig testOptions = (TestGuardOptionsConfig) options;

        JsonObjectBuilder object = Json.createObjectBuilder();

        if (testOptions.credentials != null)
        {
            object.add(CREDENTIALS_NAME, testOptions.credentials);
        }

        if (testOptions.lifetime != DEFAULT_LIFETIME_FOREVER)
        {
            object.add(LIFETIME_NAME, testOptions.lifetime.toString());
        }

        if (testOptions.lifetimes != null)
        {
            JsonArrayBuilder entries = Json.createArrayBuilder();
            testOptions.lifetimes.forEach(l -> entries.add(l.toString()));

            object.add(LIFETIMES_NAME, entries);
        }

        if (testOptions.challenge != DEFAULT_CHALLENGE_NEVER)
        {
            object.add(CHALLENGE_NAME, testOptions.challenge.toString());
        }

        if (testOptions.identity != null &&
            testOptions.subjects == null)
        {
            object.add(IDENTITY_NAME, testOptions.identity);
        }

        if (testOptions.roles != null &&
            !testOptions.roles.isEmpty())
        {
            JsonArrayBuilder entries = Json.createArrayBuilder();
            testOptions.roles.forEach(entries::add);

            object.add(ROLES_NAME, entries);
        }

        if (testOptions.attributes != null &&
            !testOptions.attributes.isEmpty())
        {
            JsonObjectBuilder entries = Json.createObjectBuilder();
            testOptions.attributes.forEach((k, v) -> entries.add(k, v));

            object.add(ATTRIBUTES_NAME, entries);
        }

        if (testOptions.subjects != null)
        {
            JsonArrayBuilder entries = Json.createArrayBuilder();
            testOptions.subjects.forEach(subject -> entries.add(adaptSubjectToJson(subject)));

            object.add(SUBJECTS_NAME, entries);
        }

        if (testOptions.preauthorize != null)
        {
            object.add(PREAUTHORIZE_NAME, testOptions.preauthorize);
        }

        if (testOptions.deferAcquire)
        {
            object.add(ACQUIRE_NAME, ACQUIRE_DEFERRED);
        }

        if (testOptions.maxSessions != DEFAULT_MAX_SESSIONS_UNLIMITED)
        {
            object.add(MAX_SESSIONS_NAME, testOptions.maxSessions);
        }

        if (testOptions.vault != null)
        {
            object.add(VAULT_NAME, testOptions.vault.name);
        }

        if (testOptions.inject != null)
        {
            JsonObjectBuilder inject = Json.createObjectBuilder();

            if (testOptions.inject.identity != null)
            {
                inject.add(INJECT_IDENTITY_NAME, testOptions.inject.identity);
            }

            if (testOptions.inject.credentials != null)
            {
                inject.add(INJECT_CREDENTIALS_NAME, testOptions.inject.credentials);
            }

            object.add(INJECT_NAME, inject);
        }

        return object.build();
    }

    @Override
    public OptionsConfig adaptFromJson(
        JsonObject object)
    {
        TestGuardOptionsConfigBuilder<TestGuardOptionsConfig> testOptions = TestGuardOptionsConfig.builder();

        if (object != null)
        {
            if (object.containsKey(CREDENTIALS_NAME))
            {
                testOptions.credentials(object.getString(CREDENTIALS_NAME));
            }

            if (object.containsKey(LIFETIME_NAME))
            {
                testOptions.lifetime(Duration.parse(object.getString(LIFETIME_NAME)));
            }

            if (object.containsKey(LIFETIMES_NAME))
            {
                testOptions.lifetimes(object.getJsonArray(LIFETIMES_NAME).stream()
                    .map(JsonString.class::cast)
                    .map(JsonString::getString)
                    .map(Duration::parse)
                    .toList());
            }

            if (object.containsKey(CHALLENGE_NAME))
            {
                testOptions.challenge(Duration.parse(object.getString(CHALLENGE_NAME)));
            }

            if (object.containsKey(IDENTITY_NAME))
            {
                testOptions.identity(object.getString(IDENTITY_NAME));
            }

            if (object.containsKey(ROLES_NAME))
            {
                object.getJsonArray(ROLES_NAME).stream()
                    .map(JsonString.class::cast)
                    .map(JsonString::getString)
                    .forEach(testOptions::role);
            }

            if (object.containsKey(ATTRIBUTES_NAME))
            {
                object.getJsonObject(ATTRIBUTES_NAME)
                    .forEach((key, value) -> testOptions.attribute(key, ((JsonString) value).getString()));
            }

            if (object.containsKey(SUBJECTS_NAME))
            {
                object.getJsonArray(SUBJECTS_NAME).stream()
                    .map(JsonObject.class::cast)
                    .forEach(subject -> adaptSubjectFromJson(testOptions, subject));
            }

            if (object.containsKey(PREAUTHORIZE_NAME))
            {
                testOptions.preauthorize(object.getString(PREAUTHORIZE_NAME));
            }

            if (object.containsKey(ACQUIRE_NAME))
            {
                testOptions.deferAcquire(ACQUIRE_DEFERRED.equals(object.getString(ACQUIRE_NAME)));
            }

            if (object.containsKey(MAX_SESSIONS_NAME))
            {
                testOptions.maxSessions(object.getInt(MAX_SESSIONS_NAME));
            }

            if (object.containsKey(VAULT_NAME))
            {
                testOptions.vault(object.getString(VAULT_NAME));
            }

            if (object.containsKey(INJECT_NAME))
            {
                JsonObject inject = object.getJsonObject(INJECT_NAME);
                testOptions.inject()
                    .identity(inject.getString(INJECT_IDENTITY_NAME, null))
                    .credentials(inject.getString(INJECT_CREDENTIALS_NAME, null))
                    .build();
            }
        }

        return testOptions.build();
    }

    private static JsonObjectBuilder adaptSubjectToJson(
        TestGuardSubjectConfig subject)
    {
        JsonObjectBuilder object = Json.createObjectBuilder();

        object.add(IDENTITY_NAME, subject.identity);
        object.add(CREDENTIALS_NAME, subject.credentials);

        if (subject.roles != null)
        {
            JsonArrayBuilder entries = Json.createArrayBuilder();
            subject.roles.forEach(entries::add);

            object.add(ROLES_NAME, entries);
        }

        if (subject.attributes != null)
        {
            JsonObjectBuilder entries = Json.createObjectBuilder();
            subject.attributes.forEach(entries::add);

            object.add(ATTRIBUTES_NAME, entries);
        }

        return object;
    }

    private static void adaptSubjectFromJson(
        TestGuardOptionsConfigBuilder<TestGuardOptionsConfig> testOptions,
        JsonObject object)
    {
        TestGuardSubjectConfigBuilder<TestGuardOptionsConfigBuilder<TestGuardOptionsConfig>> subject = testOptions.subject()
            .identity(object.getString(IDENTITY_NAME))
            .credentials(object.getString(CREDENTIALS_NAME));

        if (object.containsKey(ROLES_NAME))
        {
            object.getJsonArray(ROLES_NAME).stream()
                .map(JsonString.class::cast)
                .map(JsonString::getString)
                .forEach(subject::role);

            if (object.getJsonArray(ROLES_NAME).isEmpty())
            {
                subject.roles(List.of());
            }
        }

        if (object.containsKey(ATTRIBUTES_NAME))
        {
            object.getJsonObject(ATTRIBUTES_NAME)
                .forEach((key, value) -> subject.attribute(key, ((JsonString) value).getString()));
        }

        subject.build();
    }
}
