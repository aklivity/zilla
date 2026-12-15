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

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.List;

import jakarta.json.Json;
import jakarta.json.JsonArrayBuilder;
import jakarta.json.JsonObject;
import jakarta.json.JsonValue;

import org.junit.jupiter.api.Test;

class JwksTest
{
    private static final String SECRET_K = Base64Url.encode("0123456789abcdef0123456789abcdef".getBytes(UTF_8));

    @Test
    void shouldParseMixedSetInDocumentOrder() throws Exception
    {
        JsonObject document = set(
            JwtTestKeys.jwk(JwtTestKeys.RSA_2048.getPublic(), "rsa", "RS256"),
            oct("shared", "HS256"),
            JwtTestKeys.jwk(JwtTestKeys.EC_P256.getPublic(), "ec", "ES256"),
            JwtTestKeys.jwk(JwtTestKeys.ED25519.getPublic(), "okp", "EdDSA"));

        Jwks jwks = Jwks.parse(document);
        List<Jwk> keys = jwks.keys();

        assertEquals(4, keys.size());
        assertEquals(List.of("rsa", "shared", "ec", "okp"), keys.stream().map(Jwk::keyId).toList());
        assertEquals(List.of("RSA", "oct", "EC", "OKP"), keys.stream().map(Jwk::keyType).toList());
        assertSame(keys.get(1), jwks.key("shared"));
        assertEquals("EC", jwks.key("ec").keyType());
        assertNull(jwks.key("unknown"));
        assertNull(jwks.key(null));
    }

    @Test
    void shouldParseFromStringAndStream() throws Exception
    {
        String text = set(oct("shared", "HS256")).toString();

        assertEquals("shared", Jwks.parse(text).keys().get(0).keyId());
        assertEquals("shared", Jwks.parse(new ByteArrayInputStream(text.getBytes(UTF_8))).keys().get(0).keyId());
    }

    @Test
    void shouldParseEmptySet() throws Exception
    {
        assertTrue(Jwks.parse(Json.createObjectBuilder().add("keys", Json.createArrayBuilder()).build()).keys().isEmpty());
    }

    @Test
    void shouldAllowKeysWithoutKeyId() throws Exception
    {
        Jwks jwks = Jwks.parse(set(oct(null, "HS256"), oct(null, "HS256")));

        assertEquals(2, jwks.keys().size());
        assertNull(jwks.key(null));
    }

    @Test
    void shouldReturnUnmodifiableKeys() throws Exception
    {
        Jwks jwks = Jwks.parse(set(oct("shared", "HS256")));

        assertThrows(UnsupportedOperationException.class, () -> jwks.keys().clear());
    }

    @Test
    void shouldRejectMissingKeys()
    {
        assertThrows(JwtException.class, () -> Jwks.parse(Json.createObjectBuilder().build()));
        assertThrows(JwtException.class, () -> Jwks.parse(Json.createObjectBuilder().add("keys", JsonValue.NULL).build()));
    }

    @Test
    void shouldRejectKeysThatIsNotAnArray()
    {
        assertThrows(JwtException.class, () -> Jwks.parse(Json.createObjectBuilder().add("keys", "none").build()));
        assertThrows(JwtException.class, () -> Jwks.parse(Json.createObjectBuilder()
            .add("keys", Json.createObjectBuilder()).build()));
    }

    @Test
    void shouldRejectKeysThatAreNotObjects()
    {
        assertThrows(JwtException.class, () -> Jwks.parse(Json.createObjectBuilder()
            .add("keys", Json.createArrayBuilder().add("shared")).build()));
        assertThrows(JwtException.class, () -> Jwks.parse(Json.createObjectBuilder()
            .add("keys", Json.createArrayBuilder().add(JsonValue.NULL)).build()));
    }

    @Test
    void shouldRejectDocumentThatIsNotAnObject()
    {
        assertThrows(JwtException.class, () -> Jwks.parse("[]"));
        assertThrows(JwtException.class, () -> Jwks.parse("\"keys\""));
        assertThrows(JwtException.class, () -> Jwks.parse("{"));
        assertThrows(JwtException.class, () -> Jwks.parse(new ByteArrayInputStream("not json".getBytes(UTF_8))));
        assertThrows(JwtException.class, () -> Jwks.parse((String) null));
        assertThrows(JwtException.class, () -> Jwks.parse((InputStream) null));
    }

    @Test
    void shouldRejectSetWhenAnyKeyIsInvalid()
    {
        JsonObject invalid = Json.createObjectBuilder().add("kty", "oct").add("kid", "bad").build();

        assertThrows(JwtException.class, () -> Jwks.parse(set(
            JwtTestKeys.jwk(JwtTestKeys.RSA_2048.getPublic(), "rsa", "RS256"),
            invalid)));
    }

    @Test
    void shouldRejectSetWhenAnyKeyHasUnsupportedKeyType()
    {
        JsonObject unsupported = Json.createObjectBuilder().add("kty", "other").add("kid", "unknown").build();

        assertThrows(JwtException.class, () -> Jwks.parse(set(oct("shared", "HS256"), unsupported)));
    }

    @Test
    void shouldRejectDuplicateKeyId()
    {
        assertThrows(JwtException.class, () -> Jwks.parse(set(oct("shared", "HS256"), oct("shared", "HS256"))));
        assertThrows(JwtException.class, () -> Jwks.parse(set(
            oct("shared", "HS256"),
            JwtTestKeys.jwk(JwtTestKeys.RSA_2048.getPublic(), "shared", "RS256"))));
    }

    @Test
    void shouldNotPrintKeyValueWhenSetIsRejected()
    {
        JsonObject bad = Json.createObjectBuilder().add("kty", "oct").add("kid", "a").add("k", SECRET_K + "!").build();

        JwtException ex = assertThrows(JwtException.class, () -> Jwks.parse(set(bad)));

        for (Throwable t = ex; t != null; t = t.getCause())
        {
            assertFalse(String.valueOf(t.getMessage()).contains(SECRET_K), t.getMessage());
        }
    }

    private static JsonObject oct(
        String kid,
        String alg)
    {
        var builder = Json.createObjectBuilder().add("kty", "oct").add("alg", alg).add("k", SECRET_K);
        if (kid != null)
        {
            builder.add("kid", kid);
        }
        return builder.build();
    }

    private static JsonObject set(
        JsonObject... keys)
    {
        JsonArrayBuilder array = Json.createArrayBuilder();
        for (JsonObject key : keys)
        {
            array.add(key);
        }
        return Json.createObjectBuilder().add("keys", array).build();
    }
}
