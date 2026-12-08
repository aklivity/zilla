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
package io.aklivity.zilla.config.guard.jwt.internal;

import static io.aklivity.zilla.config.guard.jwt.JwtOptionsConfigBuilder.ROLES_DEFAULT;
import static java.util.Collections.emptyList;

import java.time.Duration;
import java.util.List;

import jakarta.json.Json;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;

import io.aklivity.zilla.config.engine.ConfigAdapter;
import io.aklivity.zilla.config.engine.OptionsConfig;
import io.aklivity.zilla.config.guard.jwt.JwtDecryptionConfigBuilder;
import io.aklivity.zilla.config.guard.jwt.JwtKeyConfig;
import io.aklivity.zilla.config.guard.jwt.JwtOptionsConfig;
import io.aklivity.zilla.config.guard.jwt.JwtOptionsConfigBuilder;

public final class JwtOptionsConfigAdapter extends ConfigAdapter<OptionsConfig, JsonObject>
{
    private static final String ISSUER_NAME = "issuer";
    private static final String AUDIENCE_NAME = "audience";
    private static final String ROLES = "roles";
    private static final String KEYS_NAME = "keys";
    private static final String CHALLENGE_NAME = "challenge";
    private static final String IDENTITY_NAME = "identity";
    private static final String ATTRIBUTES_NAME = "attributes";
    private static final String DECRYPTION_NAME = "decryption";
    private static final String VAULT_NAME = "vault";
    private static final String SECRETS_NAME = "secrets";

    private static final List<JwtKeyConfig> KEYS_DEFAULT = emptyList();

    private final JwtKeyConfigAdapter key = new JwtKeyConfigAdapter();

    @Override
    public JsonObject adaptToJson(
        OptionsConfig options)
    {
        JwtOptionsConfig jwtOptions = (JwtOptionsConfig) options;

        JsonObjectBuilder object = Json.createObjectBuilder();

        if (jwtOptions.issuer != null)
        {
            object.add(ISSUER_NAME, jwtOptions.issuer);
        }

        if (jwtOptions.audience != null)
        {
            object.add(AUDIENCE_NAME, jwtOptions.audience);
        }

        if (jwtOptions.roles != null && !ROLES_DEFAULT.equals(jwtOptions.roles))
        {
            object.add(ROLES, jwtOptions.roles);
        }

        if (jwtOptions.keys != null)
        {
            JsonArrayBuilder newKeys = Json.createArrayBuilder();

            for (JwtKeyConfig newKey : jwtOptions.keys)
            {
                newKeys.add(key.adaptToJson(newKey));
            }

            object.add(KEYS_NAME, newKeys);
        }

        if (jwtOptions.challenge.isPresent())
        {
            object.add(CHALLENGE_NAME, jwtOptions.challenge.get().getSeconds());
        }

        if (jwtOptions.identity != null)
        {
            object.add(IDENTITY_NAME, jwtOptions.identity);
        }

        if (jwtOptions.attributes != null &&
            !jwtOptions.attributes.isEmpty())
        {
            JsonObjectBuilder entries = Json.createObjectBuilder();
            jwtOptions.attributes.forEach((k, v) -> entries.add(k, v));

            object.add(ATTRIBUTES_NAME, entries);
        }

        if (jwtOptions.decryption != null)
        {
            JsonObjectBuilder decryption = Json.createObjectBuilder();
            decryption.add(VAULT_NAME, jwtOptions.decryption.vault.name);

            JsonArrayBuilder secrets = Json.createArrayBuilder();
            jwtOptions.decryption.secrets.forEach(secrets::add);
            decryption.add(SECRETS_NAME, secrets);

            object.add(DECRYPTION_NAME, decryption);
        }

        return object.build();
    }

    @Override
    public OptionsConfig adaptFromJson(
        JsonObject object)
    {
        JwtOptionsConfigBuilder<JwtOptionsConfig> jwtOptions = JwtOptionsConfig.builder();

        String issuer = object.containsKey(ISSUER_NAME) ? object.getString(ISSUER_NAME) : null;
        if (issuer != null)
        {
            jwtOptions.issuer(issuer);
        }

        if (object.containsKey(AUDIENCE_NAME))
        {
            jwtOptions.audience(object.getString(AUDIENCE_NAME));
        }

        if (object.containsKey(ROLES))
        {
            jwtOptions.roles(object.getString(ROLES));
        }

        if (object.containsKey(KEYS_NAME))
        {
            JsonValue keysValue = object.getValue(String.format("/%s", KEYS_NAME));
            switch (keysValue.getValueType())
            {
            case ARRAY:
                keysValue.asJsonArray()
                    .stream()
                    .map(JsonValue::asJsonObject)
                    .map(key::adaptFromJson)
                    .forEach(jwtOptions::key);
                break;
            case STRING:
                jwtOptions.keys(KEYS_DEFAULT)
                          .keysURL(((JsonString) keysValue).getString());
                break;
            default:
                break;
            }
        }
        else
        {
            jwtOptions.keys(KEYS_DEFAULT);

            if (issuer != null)
            {
                jwtOptions.keysURL(issuer.endsWith("/")
                    ? String.format("%s.well-known/jwks.json", issuer)
                    : String.format("%s/.well-known/jwks.json", issuer));
            }
        }

        if (object.containsKey(CHALLENGE_NAME))
        {
            jwtOptions.challenge(Duration.ofSeconds(object.getInt(CHALLENGE_NAME)));
        }

        if (object.containsKey(IDENTITY_NAME))
        {
            jwtOptions.identity(object.getString(IDENTITY_NAME));
        }

        if (object.containsKey(ATTRIBUTES_NAME))
        {
            object.getJsonObject(ATTRIBUTES_NAME)
                .forEach((key, value) -> jwtOptions.attribute(key, ((JsonString) value).getString()));
        }

        if (object.containsKey(DECRYPTION_NAME))
        {
            JsonObject decryption = object.getJsonObject(DECRYPTION_NAME);

            JwtDecryptionConfigBuilder<JwtOptionsConfigBuilder<JwtOptionsConfig>> decrypting = jwtOptions.decryption()
                .vault(decryption.getString(VAULT_NAME));
            decryption.getJsonArray(SECRETS_NAME)
                .forEach(secret -> decrypting.secret(((JsonString) secret).getString()));
            decrypting.build();
        }

        return jwtOptions.build();
    }
}
