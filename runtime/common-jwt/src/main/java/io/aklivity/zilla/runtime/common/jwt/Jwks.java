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
package io.aklivity.zilla.runtime.common.jwt;

import java.io.InputStream;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.json.Json;
import jakarta.json.JsonException;
import jakarta.json.JsonObject;
import jakarta.json.JsonReader;
import jakarta.json.JsonValue;

public final class Jwks
{
    private final List<Jwk> keys;
    private final Map<String, Jwk> keysById;

    public static Jwks parse(
        JsonObject json) throws JwtException
    {
        if (!(json.get("keys") instanceof JsonValue keys) || keys.getValueType() != JsonValue.ValueType.ARRAY)
        {
            throw new JwtException("Missing key set member: keys");
        }

        List<Jwk> parsed = new ArrayList<>();
        Map<String, Jwk> byId = new HashMap<>();
        for (JsonValue value : keys.asJsonArray())
        {
            if (value.getValueType() != JsonValue.ValueType.OBJECT)
            {
                throw new JwtException("Invalid key set member: keys");
            }

            Jwk key = Jwk.parse(value.asJsonObject());
            if (key.keyId() != null && byId.put(key.keyId(), key) != null)
            {
                throw new JwtException("Duplicate key id: " + key.keyId());
            }

            parsed.add(key);
        }

        return new Jwks(List.copyOf(parsed), Map.copyOf(byId));
    }

    public static Jwks parse(
        String json) throws JwtException
    {
        if (json == null)
        {
            throw new JwtException("Missing key set");
        }

        return parse(Json.createReader(new StringReader(json)));
    }

    public static Jwks parse(
        InputStream json) throws JwtException
    {
        if (json == null)
        {
            throw new JwtException("Missing key set");
        }

        return parse(Json.createReader(json));
    }

    public List<Jwk> keys()
    {
        return keys;
    }

    public Jwk key(
        String keyId)
    {
        return keyId != null ? keysById.get(keyId) : null;
    }

    private Jwks(
        List<Jwk> keys,
        Map<String, Jwk> keysById)
    {
        this.keys = keys;
        this.keysById = keysById;
    }

    private static Jwks parse(
        JsonReader reader) throws JwtException
    {
        JsonObject document;
        try (reader)
        {
            document = reader.readObject();
        }
        catch (JsonException | IllegalStateException ex)
        {
            throw new JwtException("Invalid JSON object", ex);
        }

        return parse(document);
    }
}
