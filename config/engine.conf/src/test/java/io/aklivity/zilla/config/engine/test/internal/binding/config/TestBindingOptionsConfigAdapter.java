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
package io.aklivity.zilla.config.engine.test.internal.binding.config;

import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

import jakarta.json.Json;
import jakarta.json.JsonArray;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonNumber;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;

import io.aklivity.zilla.config.engine.CatalogedConfig;
import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.ModelConfig;
import io.aklivity.zilla.config.engine.ModelConfigAdapter;
import io.aklivity.zilla.config.engine.OptionsConfig;
import io.aklivity.zilla.config.engine.SchemaConfig;
import io.aklivity.zilla.config.engine.SchemaConfigAdapter;
import io.aklivity.zilla.config.engine.test.internal.binding.config.TestBindingOptionsConfig.VaultAssertion;
import io.aklivity.zilla.config.engine.test.internal.binding.config.TestSessionConfig.Challenge;
import io.aklivity.zilla.config.engine.test.internal.binding.config.TestSessionConfig.Reauthorization;

public final class TestBindingOptionsConfigAdapter extends ConfigAdapter<OptionsConfig, JsonObject>
{
    public static final String DEFAULT_ASSERTION_SCHEMA = new String();

    private static final String VALUE_NAME = "value";
    private static final String VALUES_MODELS_NAME = "values";
    private static final String MODE_NAME = "mode";
    private static final String CATALOG_NAME = "catalog";
    private static final String AUTHORIZATION_NAME = "authorization";
    private static final String CREDENTIALS_NAME = "credentials";
    private static final String CALLBACK_NAME = "callback";
    private static final String CALLBACK_PARAMS_NAME = "callbackParams";
    private static final String EXPECT_IDENTITY_NAME = "expectIdentity";
    private static final String EXPECT_CREDENTIALS_ENCRYPTED_NAME = "expectCredentialsEncrypted";
    private static final String SECRET_KEY_NAME = "secretKey";
    private static final String PLAINTEXT_NAME = "plaintext";
    private static final String EXPECT_CREDENTIALS_NAME = "expectCredentials";
    private static final String ATTRIBUTES_NAME = "attributes";
    private static final String RELEASE_ON_END_NAME = "releaseOnEnd";
    private static final String SESSION_NAME = "session";
    private static final String EVENTS_NAME = "events";
    private static final String TIMESTAMP_NAME = "timestamp";
    private static final String MESSAGE_NAME = "message";
    private static final String ASSERTIONS_NAME = "assertions";
    private static final String ID_NAME = "id";
    private static final String SCHEMA_NAME = "schema";
    private static final String DELAY_NAME = "delay";
    private static final String VAULT_NAME = "vault";
    private static final String VAULT_KEY_NAME = "key";
    private static final String VAULT_SIGNER_NAME = "signer";
    private static final String VAULT_TRUST_NAME = "trust";
    private static final String VAULT_TRUSTCACERTS_NAME = "trustcacerts";
    private static final String VAULT_SECRETKEY_NAME = "secretKey";
    private static final String VAULT_WRAP_NAME = "wrap";
    private static final String METRICS_NAME = "metrics";
    private static final String NAME_NAME = "name";
    private static final String KIND_NAME = "kind";
    private static final String VALUES_NAME = "values";
    private static final String STORE_NAME = "store";
    private static final String STORE_OP_NAME = "op";
    private static final String STORE_KEY_NAME = "key";
    private static final String STORE_KEYS_NAME = "keys";
    private static final String STORE_EXPECTED_NAME = "expected";
    private static final String STORE_DELTA_NAME = "delta";
    private static final String STORE_VALUE_NAME = "value";
    private static final String STORE_TTL_NAME = "ttl";
    private static final String STORE_EXPIRATION_NAME = "expiration";
    private static final String STORE_EXPECT_NAME = "expect";
    private static final String EMBEDDING_NAME = "embedding";
    private static final String CLASSIFIER_NAME = "classifier";
    private static final String ORIGIN_TYPE_NAME = "originType";
    private static final String ENVELOPE_NAME = "envelope";
    private static final String ENVELOPE_VALUE_NAME = "value";
    private static final String ENVELOPE_BYTES_NAME = "bytes";
    private static final String PIPELINE_NAME = "pipeline";
    private static final String PIPELINE_ENCODE_NAME = "encode";
    private static final String PIPELINE_DECODE_NAME = "decode";
    private static final String PIPELINE_IDENTITY_NAME = "identity";
    private static final String PIPELINE_DETERMINISTIC_NAME = "deterministic";

    private final ModelConfigAdapter model = new ModelConfigAdapter();

    private final SchemaConfigAdapter schema = new SchemaConfigAdapter();

    @Override
    public JsonObject adaptToJson(
        OptionsConfig options)
    {
        TestBindingOptionsConfig testOptions = (TestBindingOptionsConfig) options;

        JsonObjectBuilder object = Json.createObjectBuilder();

        if (testOptions.value != null)
        {
            object.add(VALUE_NAME, model.adaptToJson(testOptions.value));
        }

        if (testOptions.values != null && !testOptions.values.isEmpty())
        {
            JsonArrayBuilder models = Json.createArrayBuilder();
            testOptions.values.forEach(v -> models.add(model.adaptToJson(v)));
            object.add(VALUES_MODELS_NAME, models);
        }

        if (testOptions.mode != null)
        {
            object.add(MODE_NAME, testOptions.mode);
        }

        if (testOptions.cataloged != null && !testOptions.cataloged.isEmpty())
        {
            JsonObjectBuilder catalogs = Json.createObjectBuilder();
            for (CatalogedConfig catalog : testOptions.cataloged)
            {
                JsonArrayBuilder array = Json.createArrayBuilder();
                for (SchemaConfig schemaItem: catalog.schemas)
                {
                    array.add(schema.adaptToJson(schemaItem));
                }
                catalogs.add(catalog.name, array);
            }
            object.add(CATALOG_NAME, catalogs);
        }

        if (testOptions.envelope != null && !testOptions.envelope.isEmpty())
        {
            object.add(ENVELOPE_NAME, writeEnvelope(testOptions.envelope));
        }

        if (testOptions.catalogAssertions != null ||
            testOptions.vaultAssertion != null ||
            testOptions.storeAssertions != null ||
            testOptions.envelopeAssertions != null ||
            testOptions.pipelineAssertion != null)
        {
            object.add(ASSERTIONS_NAME, writeAssertions(testOptions));
        }

        if (testOptions.authorization != null)
        {
            JsonObjectBuilder credentials = Json.createObjectBuilder();
            TestAuthorizationConfig authorization = testOptions.authorization;
            if (authorization.credentials != null)
            {
                credentials.add(CREDENTIALS_NAME, authorization.credentials);
            }
            if (authorization.releaseOnEnd)
            {
                credentials.add(RELEASE_ON_END_NAME, authorization.releaseOnEnd);
            }
            if (authorization.callback != null)
            {
                credentials.add(CALLBACK_NAME, authorization.callback);
            }
            if (authorization.callbackParams != null && !authorization.callbackParams.isEmpty())
            {
                JsonObjectBuilder paramsJson = Json.createObjectBuilder();
                authorization.callbackParams.forEach(paramsJson::add);
                credentials.add(CALLBACK_PARAMS_NAME, paramsJson);
            }
            if (authorization.expectIdentity != null)
            {
                credentials.add(EXPECT_IDENTITY_NAME, authorization.expectIdentity);
            }
            if (authorization.expectCredentials != null)
            {
                credentials.add(EXPECT_CREDENTIALS_NAME, authorization.expectCredentials);
            }
            if (authorization.expectCredentialsEncrypted != null)
            {
                credentials.add(EXPECT_CREDENTIALS_ENCRYPTED_NAME, Json.createObjectBuilder()
                    .add(SECRET_KEY_NAME, authorization.expectCredentialsEncrypted.secretKey)
                    .add(PLAINTEXT_NAME, authorization.expectCredentialsEncrypted.plaintext));
            }
            JsonObjectBuilder authorizationJson = Json.createObjectBuilder();
            authorizationJson.add(authorization.name, credentials);
            if (authorization.attributes != null &&
                !authorization.attributes.isEmpty())
            {
                JsonObjectBuilder entries = Json.createObjectBuilder();
                authorization.attributes.forEach((k, v) -> entries.add(k, v));
                authorizationJson.add(ATTRIBUTES_NAME, entries);
            }

            object.add(AUTHORIZATION_NAME, authorizationJson);
        }

        if (testOptions.events != null)
        {
            JsonArrayBuilder events = Json.createArrayBuilder();
            for (TestBindingOptionsConfig.Event e : testOptions.events)
            {
                JsonObjectBuilder event = Json.createObjectBuilder();
                event.add(TIMESTAMP_NAME, e.timestamp);
                event.add(MESSAGE_NAME, e.message);
                events.add(event);
            }
            object.add(EVENTS_NAME, events);
        }

        if (testOptions.store != null)
        {
            object.add(STORE_NAME, testOptions.store);
        }

        if (testOptions.embedding != null)
        {
            object.add(EMBEDDING_NAME, testOptions.embedding);
        }

        if (testOptions.classifier != null)
        {
            object.add(CLASSIFIER_NAME, testOptions.classifier);
        }

        if (testOptions.originType != null)
        {
            object.add(ORIGIN_TYPE_NAME, testOptions.originType);
        }

        return object.build();
    }

    private JsonArrayBuilder writeEnvelope(
        List<TestBindingOptionsConfig.EnvelopeValue> envelope)
    {
        JsonArrayBuilder array = Json.createArrayBuilder();
        for (TestBindingOptionsConfig.EnvelopeValue v : envelope)
        {
            JsonObjectBuilder value = Json.createObjectBuilder();
            value.add(NAME_NAME, v.name);
            if (v.value != null)
            {
                value.add(ENVELOPE_VALUE_NAME, v.value);
            }
            if (v.bytes != null)
            {
                value.add(ENVELOPE_BYTES_NAME, Base64.getEncoder().encodeToString(v.bytes));
            }
            array.add(value);
        }
        return array;
    }

    private JsonObjectBuilder writeAssertions(
        TestBindingOptionsConfig testOptions)
    {
        JsonObjectBuilder assertions = Json.createObjectBuilder();

        if (testOptions.catalogAssertions != null)
        {
            JsonObjectBuilder catalogAssertions = Json.createObjectBuilder();
            for (TestBindingOptionsConfig.CatalogAssertions c : testOptions.catalogAssertions)
            {
                JsonArrayBuilder array = Json.createArrayBuilder();
                for (TestBindingOptionsConfig.CatalogAssertion a: c.assertions)
                {
                    JsonObjectBuilder assertion = Json.createObjectBuilder();
                    assertion.add(ID_NAME, a.id);
                    assertion.add(SCHEMA_NAME, a.schema);
                    assertion.add(DELAY_NAME, a.delay);
                    array.add(assertion);
                }
                catalogAssertions.add(c.name, array);
            }
            assertions.add(CATALOG_NAME, catalogAssertions);
        }

        if (testOptions.vaultAssertion != null)
        {
            VaultAssertion v = testOptions.vaultAssertion;
            JsonObjectBuilder assertion = Json.createObjectBuilder()
                .add(VAULT_KEY_NAME, v.key)
                .add(VAULT_SIGNER_NAME, v.signer)
                .add(VAULT_TRUST_NAME, v.trust);

            if (v.trustcacerts ^ v.trust != null)
            {
                assertion.add(VAULT_TRUSTCACERTS_NAME, v.trustcacerts);
            }

            if (v.secretKey != null)
            {
                assertion.add(VAULT_SECRETKEY_NAME, v.secretKey);
            }

            if (v.wrap != null)
            {
                assertion.add(VAULT_WRAP_NAME, v.wrap);
            }

            assertions.add(VAULT_NAME, assertion);
        }

        if (testOptions.storeAssertions != null)
        {
            JsonObjectBuilder storeAssertions = Json.createObjectBuilder();
            for (TestBindingOptionsConfig.StoreAssertions s : testOptions.storeAssertions)
            {
                JsonArrayBuilder array = Json.createArrayBuilder();
                for (TestBindingOptionsConfig.StoreAssertion a : s.assertions)
                {
                    JsonObjectBuilder assertion = Json.createObjectBuilder();
                    assertion.add(STORE_OP_NAME, a.op);
                    if (a.key != null)
                    {
                        assertion.add(STORE_KEY_NAME, a.key);
                    }
                    if (a.keys != null)
                    {
                        JsonArrayBuilder keys = Json.createArrayBuilder();
                        a.keys.forEach(keys::add);
                        assertion.add(STORE_KEYS_NAME, keys);
                    }
                    if (a.value != null)
                    {
                        assertion.add(STORE_VALUE_NAME, a.value);
                    }
                    if (a.expected != null)
                    {
                        assertion.add(STORE_EXPECTED_NAME, a.expected);
                    }
                    if ("increment".equals(a.op))
                    {
                        assertion.add(STORE_DELTA_NAME, a.delta);
                    }
                    if (a.ttl != null)
                    {
                        assertion.add(STORE_TTL_NAME, a.ttl.toString());
                    }
                    if (a.expiration != null)
                    {
                        assertion.add(STORE_EXPIRATION_NAME, a.expiration);
                    }
                    if (a.hasExpect)
                    {
                        if (a.expectNumber != null)
                        {
                            assertion.add(STORE_EXPECT_NAME, a.expectNumber);
                        }
                        else if (a.expectBoolean != null)
                        {
                            assertion.add(STORE_EXPECT_NAME, a.expectBoolean);
                        }
                        else if (a.expectValues != null)
                        {
                            JsonArrayBuilder values = Json.createArrayBuilder();
                            a.expectValues.forEach(v -> addNullable(values, v));
                            assertion.add(STORE_EXPECT_NAME, values);
                        }
                        else if (a.expect == null)
                        {
                            assertion.addNull(STORE_EXPECT_NAME);
                        }
                        else
                        {
                            assertion.add(STORE_EXPECT_NAME, a.expect);
                        }
                    }
                    if (a.delay != 0L)
                    {
                        assertion.add(DELAY_NAME, a.delay);
                    }
                    array.add(assertion);
                }
                storeAssertions.add(s.name, array);
            }
            assertions.add(STORE_NAME, storeAssertions);
        }

        if (testOptions.envelopeAssertions != null)
        {
            JsonArrayBuilder envelopeAssertions = Json.createArrayBuilder();
            for (TestBindingOptionsConfig.EnvelopeAssertion a : testOptions.envelopeAssertions)
            {
                JsonObjectBuilder assertion = Json.createObjectBuilder();
                assertion.add(NAME_NAME, a.name);
                if (a.hasValue)
                {
                    assertion.add(ENVELOPE_VALUE_NAME, a.value);
                }
                envelopeAssertions.add(assertion);
            }
            assertions.add(ENVELOPE_NAME, envelopeAssertions);
        }

        if (testOptions.pipelineAssertion != null)
        {
            JsonObjectBuilder pipeline = Json.createObjectBuilder();
            if (testOptions.pipelineAssertion.encode != null)
            {
                pipeline.add(PIPELINE_ENCODE_NAME, writePipelineExpectation(testOptions.pipelineAssertion.encode));
            }
            if (testOptions.pipelineAssertion.decode != null)
            {
                pipeline.add(PIPELINE_DECODE_NAME, writePipelineExpectation(testOptions.pipelineAssertion.decode));
            }
            assertions.add(PIPELINE_NAME, pipeline);
        }

        return assertions;
    }

    @Override
    public OptionsConfig adaptFromJson(
        JsonObject object)
    {
        TestBindingOptionsConfigBuilder<TestBindingOptionsConfig> testOptions = TestBindingOptionsConfig.builder();

        if (object != null)
        {
            if (object.containsKey(VALUE_NAME))
            {
                testOptions.value(model.adaptFromJson(object.get(VALUE_NAME)));
            }

            if (object.containsKey(VALUES_MODELS_NAME))
            {
                List<ModelConfig> models = new LinkedList<>();
                for (JsonValue item : object.getJsonArray(VALUES_MODELS_NAME))
                {
                    models.add(model.adaptFromJson(item));
                }
                testOptions.values(models);
            }

            if (object.containsKey(MODE_NAME))
            {
                testOptions.mode(object.getString(MODE_NAME));
            }

            if (object.containsKey(MODE_NAME))
            {
                testOptions.mode(object.getString(MODE_NAME));
            }

            if (object.containsKey(SCHEMA_NAME))
            {
                testOptions.schema(object.getString(SCHEMA_NAME));
            }

            if (object.containsKey(CATALOG_NAME))
            {
                JsonObject catalogsJson = object.getJsonObject(CATALOG_NAME);
                List<CatalogedConfig> catalogs = new LinkedList<>();
                for (String catalogName: catalogsJson.keySet())
                {
                    JsonArray schemasJson = catalogsJson.getJsonArray(catalogName);
                    List<SchemaConfig> schemas = new LinkedList<>();
                    for (JsonValue item : schemasJson)
                    {
                        JsonObject schemaJson = (JsonObject) item;
                        SchemaConfig schemaElement = schema.adaptFromJson(schemaJson);
                        schemas.add(schemaElement);
                    }
                    catalogs.add(CatalogedConfig.builder().name(catalogName).schemas(schemas).build());
                }
                testOptions.catalog(catalogs);
            }

            if (object.containsKey(ENVELOPE_NAME))
            {
                readEnvelope(testOptions, object.getJsonArray(ENVELOPE_NAME));
            }

            if (object.containsKey(ASSERTIONS_NAME))
            {
                readAssertions(testOptions, object.getJsonObject(ASSERTIONS_NAME));
            }

            if (object.containsKey(AUTHORIZATION_NAME))
            {
                JsonObject authorization = object.getJsonObject(AUTHORIZATION_NAME);
                String name = authorization.keySet().stream().findFirst().orElse(null);
                if (name != null)
                {
                    JsonObject guard = authorization.getJsonObject(name);
                    if (guard.containsKey(CREDENTIALS_NAME) ||
                        guard.containsKey(EXPECT_IDENTITY_NAME) ||
                        guard.containsKey(EXPECT_CREDENTIALS_NAME) ||
                        guard.containsKey(EXPECT_CREDENTIALS_ENCRYPTED_NAME))
                    {
                        String credentials = guard.containsKey(CREDENTIALS_NAME)
                            ? guard.getString(CREDENTIALS_NAME) : null;
                        boolean releaseOnEnd = guard.getBoolean(RELEASE_ON_END_NAME, false);
                        String callback = guard.containsKey(CALLBACK_NAME) ? guard.getString(CALLBACK_NAME) : null;
                        Map<String, String> callbackParams = null;
                        if (guard.containsKey(CALLBACK_PARAMS_NAME))
                        {
                            callbackParams = new HashMap<>();
                            Map<String, String> sink = callbackParams;
                            guard.getJsonObject(CALLBACK_PARAMS_NAME)
                                .forEach((key, value) -> sink.put(key, ((JsonString) value).getString()));
                        }
                        String expectIdentity = guard.containsKey(EXPECT_IDENTITY_NAME)
                            ? guard.getString(EXPECT_IDENTITY_NAME) : null;
                        String expectCredentials = guard.containsKey(EXPECT_CREDENTIALS_NAME)
                            ? guard.getString(EXPECT_CREDENTIALS_NAME) : null;
                        Map<String, String> attributes = new HashMap<>();
                        if (guard.containsKey(ATTRIBUTES_NAME))
                        {
                            guard.getJsonObject(ATTRIBUTES_NAME)
                                .forEach((key, value) -> attributes.put(key, ((JsonString) value).getString()));
                        }
                        TestSessionConfig session = guard.containsKey(SESSION_NAME)
                            ? readSession(guard.getJsonObject(SESSION_NAME)) : null;
                        TestEncryptedCredentialsConfig expectCredentialsEncrypted =
                            guard.containsKey(EXPECT_CREDENTIALS_ENCRYPTED_NAME)
                                ? readEncryptedCredentials(guard.getJsonObject(EXPECT_CREDENTIALS_ENCRYPTED_NAME))
                                : null;
                        testOptions.authorization(name, credentials, callback, callbackParams,
                            expectIdentity, expectCredentials, attributes, releaseOnEnd, session, expectCredentialsEncrypted);
                    }
                }
            }

            if (object.containsKey(EVENTS_NAME))
            {
                JsonArray events = object.getJsonArray(EVENTS_NAME);
                for (JsonValue e : events)
                {
                    JsonObject e0 = e.asJsonObject();
                    if (e0.containsKey(TIMESTAMP_NAME) && e0.containsKey(MESSAGE_NAME))
                    {
                        testOptions.event(e0.getInt(TIMESTAMP_NAME), e0.getString(MESSAGE_NAME));
                    }
                }
            }

            if (object.containsKey(METRICS_NAME))
            {
                JsonArray metrics = object.getJsonArray(METRICS_NAME);
                for (JsonValue m : metrics)
                {
                    JsonObject m0 = m.asJsonObject();

                    long[] values = m0.getJsonArray(VALUES_NAME).stream()
                        .mapToLong(v -> ((JsonNumber) v).longValue())
                        .toArray();

                    testOptions.metric(m0.getString(NAME_NAME), m0.getString(KIND_NAME), values);
                }
            }

            if (object.containsKey(STORE_NAME))
            {
                testOptions.store(object.getString(STORE_NAME));
            }

            if (object.containsKey(EMBEDDING_NAME))
            {
                testOptions.embedding(object.getString(EMBEDDING_NAME));
            }

            if (object.containsKey(CLASSIFIER_NAME))
            {
                testOptions.classifier(object.getString(CLASSIFIER_NAME));
            }

            if (object.containsKey(ORIGIN_TYPE_NAME))
            {
                testOptions.originType(object.getString(ORIGIN_TYPE_NAME));
            }
        }

        return testOptions.build();
    }

    private void readEnvelope(
        TestBindingOptionsConfigBuilder<TestBindingOptionsConfig> testOptions,
        JsonArray envelopeJson)
    {
        for (JsonValue item : envelopeJson)
        {
            JsonObject v = item.asJsonObject();
            String name = v.getString(NAME_NAME);
            if (v.containsKey(ENVELOPE_BYTES_NAME))
            {
                testOptions.envelopeBytes(name, Base64.getDecoder().decode(v.getString(ENVELOPE_BYTES_NAME)));
            }
            else
            {
                testOptions.envelope(name, v.getString(ENVELOPE_VALUE_NAME, null));
            }
        }
    }

    private JsonObjectBuilder writePipelineExpectation(
        TestBindingOptionsConfig.PipelineExpectation expectation)
    {
        JsonObjectBuilder object = Json.createObjectBuilder();
        if (expectation.identity != null)
        {
            object.add(PIPELINE_IDENTITY_NAME, expectation.identity);
        }
        if (expectation.deterministic != null)
        {
            object.add(PIPELINE_DETERMINISTIC_NAME, expectation.deterministic);
        }
        return object;
    }

    private TestBindingOptionsConfig.PipelineExpectation readPipelineExpectation(
        JsonObject object)
    {
        return new TestBindingOptionsConfig.PipelineExpectation(
            object.containsKey(PIPELINE_IDENTITY_NAME) ? object.getBoolean(PIPELINE_IDENTITY_NAME) : null,
            object.containsKey(PIPELINE_DETERMINISTIC_NAME) ? object.getBoolean(PIPELINE_DETERMINISTIC_NAME) : null);
    }

    private void readAssertions(
        TestBindingOptionsConfigBuilder<TestBindingOptionsConfig> testOptions,
        JsonObject assertionsJson)
    {
        if (assertionsJson.containsKey(CATALOG_NAME))
        {
            JsonObject catalogsJson = assertionsJson.getJsonObject(CATALOG_NAME);
            for (String catalogName: catalogsJson.keySet())
            {
                JsonArray catalogAssertionsJson = catalogsJson.getJsonArray(catalogName);
                List<TestBindingOptionsConfig.CatalogAssertion> catalogAssertions = new LinkedList<>();
                for (JsonValue assertion : catalogAssertionsJson)
                {
                    JsonObject c = assertion.asJsonObject();
                    catalogAssertions.add(new TestBindingOptionsConfig.CatalogAssertion(
                        c.containsKey(ID_NAME) ? c.getInt(ID_NAME) : 0,
                        c.containsKey(SCHEMA_NAME) ? !c.isNull(SCHEMA_NAME) ? c.getString(SCHEMA_NAME)
                            : null : DEFAULT_ASSERTION_SCHEMA,
                        c.containsKey(DELAY_NAME) ? c.getJsonNumber(DELAY_NAME).longValue() : 0L));
                }
                testOptions.catalogAssertions(catalogName, catalogAssertions);
            }
        }

        if (assertionsJson.containsKey(VAULT_NAME))
        {
            JsonObject vaultJson = assertionsJson.getJsonObject(VAULT_NAME);

            testOptions.vaultAssertion(new TestBindingOptionsConfig.VaultAssertion(
                vaultJson.getString(VAULT_KEY_NAME, null),
                vaultJson.getString(VAULT_SIGNER_NAME, null),
                vaultJson.getString(VAULT_TRUST_NAME, null),
                vaultJson.getBoolean(VAULT_TRUSTCACERTS_NAME, false),
                vaultJson.getString(VAULT_SECRETKEY_NAME, null),
                vaultJson.getString(VAULT_WRAP_NAME, null)));
        }

        if (assertionsJson.containsKey(STORE_NAME))
        {
            JsonObject storesJson = assertionsJson.getJsonObject(STORE_NAME);
            for (String storeName : storesJson.keySet())
            {
                JsonArray storeAssertionsJson = storesJson.getJsonArray(storeName);
                List<TestBindingOptionsConfig.StoreAssertion> storeAssertions = new LinkedList<>();
                for (JsonValue assertion : storeAssertionsJson)
                {
                    JsonObject s = assertion.asJsonObject();
                    String expect = null;
                    Long expectNumber = null;
                    Boolean expectBoolean = null;
                    List<String> expectValues = null;
                    boolean hasExpect = s.containsKey(STORE_EXPECT_NAME);
                    if (hasExpect && !s.isNull(STORE_EXPECT_NAME))
                    {
                        final JsonValue expectJson = s.get(STORE_EXPECT_NAME);
                        switch (expectJson.getValueType())
                        {
                        case NUMBER:
                            expectNumber = ((JsonNumber) expectJson).longValue();
                            break;
                        case TRUE:
                        case FALSE:
                            expectBoolean = expectJson.getValueType() == JsonValue.ValueType.TRUE;
                            break;
                        case ARRAY:
                            expectValues = new LinkedList<>();
                            for (JsonValue element : expectJson.asJsonArray())
                            {
                                expectValues.add(element.getValueType() == JsonValue.ValueType.NULL ?
                                    null : ((JsonString) element).getString());
                            }
                            break;
                        default:
                            expect = s.getString(STORE_EXPECT_NAME);
                            break;
                        }
                    }
                    List<String> keys = null;
                    if (s.containsKey(STORE_KEYS_NAME))
                    {
                        keys = new LinkedList<>();
                        for (JsonString element : s.getJsonArray(STORE_KEYS_NAME).getValuesAs(JsonString.class))
                        {
                            keys.add(element.getString());
                        }
                    }
                    storeAssertions.add(new TestBindingOptionsConfig.StoreAssertion(
                        s.getString(STORE_OP_NAME),
                        s.getString(STORE_KEY_NAME, null),
                        keys,
                        s.getString(STORE_VALUE_NAME, null),
                        s.getString(STORE_EXPECTED_NAME, null),
                        s.containsKey(STORE_DELTA_NAME) ? s.getJsonNumber(STORE_DELTA_NAME).longValue() : 0L,
                        s.containsKey(STORE_TTL_NAME) ? Duration.parse(s.getString(STORE_TTL_NAME)) : null,
                        s.getString(STORE_EXPIRATION_NAME, null),
                        expect,
                        expectNumber,
                        expectBoolean,
                        expectValues,
                        hasExpect,
                        s.containsKey(DELAY_NAME) ? s.getJsonNumber(DELAY_NAME).longValue() : 0L));
                }
                testOptions.storeAssertions(storeName, storeAssertions);
            }
        }

        if (assertionsJson.containsKey(ENVELOPE_NAME))
        {
            JsonArray envelopeAssertionsJson = assertionsJson.getJsonArray(ENVELOPE_NAME);
            for (JsonValue assertion : envelopeAssertionsJson)
            {
                JsonObject a = assertion.asJsonObject();
                String name = a.getString(NAME_NAME);
                if (a.containsKey(ENVELOPE_VALUE_NAME))
                {
                    testOptions.envelopeAssertion(name, a.getString(ENVELOPE_VALUE_NAME));
                }
                else
                {
                    testOptions.envelopeAssertion(name);
                }
            }
        }

        if (assertionsJson.containsKey(PIPELINE_NAME))
        {
            JsonObject pipelineJson = assertionsJson.getJsonObject(PIPELINE_NAME);
            testOptions.pipelineAssertion(
                pipelineJson.containsKey(PIPELINE_ENCODE_NAME)
                    ? readPipelineExpectation(pipelineJson.getJsonObject(PIPELINE_ENCODE_NAME))
                    : null,
                pipelineJson.containsKey(PIPELINE_DECODE_NAME)
                    ? readPipelineExpectation(pipelineJson.getJsonObject(PIPELINE_DECODE_NAME))
                    : null);
        }
    }

    private static void addNullable(
        JsonArrayBuilder builder,
        String value)
    {
        if (value == null)
        {
            builder.addNull();
        }
        else
        {
            builder.add(value);
        }
    }

    private static TestEncryptedCredentialsConfig readEncryptedCredentials(
        JsonObject object)
    {
        return new TestEncryptedCredentialsConfig(object.getString(SECRET_KEY_NAME), object.getString(PLAINTEXT_NAME));
    }

    private static TestSessionConfig readSession(
        JsonObject session)
    {
        List<Challenge> challenges = null;
        if (session.containsKey("challenges"))
        {
            challenges = new LinkedList<>();
            for (JsonValue value : session.getJsonArray("challenges"))
            {
                JsonObject challenge = value.asJsonObject();
                challenges.add(new Challenge(challenge.getJsonNumber("at").longValue(), challenge.getBoolean("expect")));
            }
        }

        List<Reauthorization> reauthorizations = null;
        if (session.containsKey("reauthorize"))
        {
            reauthorizations = new LinkedList<>();
            for (JsonValue value : session.getJsonArray("reauthorize"))
            {
                JsonObject reauthorization = value.asJsonObject();
                reauthorizations.add(new Reauthorization(
                    reauthorization.containsKey("credentials") ? reauthorization.getString("credentials") : null,
                    reauthorization.containsKey("context") ? reauthorization.getJsonNumber("context").longValue() : 0L,
                    reauthorization.getString("expect"),
                    reauthorization.containsKey("expiresAt") ? reauthorization.getJsonNumber("expiresAt").longValue() : null));
            }
        }

        Map<String, String> routeAttributes = null;
        if (session.containsKey("routeAttributes"))
        {
            routeAttributes = new HashMap<>();
            Map<String, String> sink = routeAttributes;
            session.getJsonObject("routeAttributes").forEach((key, value) -> sink.put(key, ((JsonString) value).getString()));
        }

        return new TestSessionConfig(
            session.containsKey("expiresAt") ? session.getJsonNumber("expiresAt").longValue() : null,
            session.containsKey("expiringAt") ? session.getJsonNumber("expiringAt").longValue() : null,
            challenges,
            reauthorizations,
            session.containsKey("routeIdentity") ? session.getString("routeIdentity") : null,
            routeAttributes,
            session.getBoolean("unknown", false));
    }
}
