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

import static io.aklivity.zilla.runtime.common.jwt.JwtTestKeys.RFC7515_ES256_X;
import static io.aklivity.zilla.runtime.common.jwt.JwtTestKeys.RFC7515_ES256_Y;
import static io.aklivity.zilla.runtime.common.jwt.JwtTestKeys.RFC7515_RS256_E;
import static io.aklivity.zilla.runtime.common.jwt.JwtTestKeys.RFC7515_RS256_N;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.interfaces.ECPublicKey;
import java.security.interfaces.EdECPublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.EllipticCurve;
import java.util.Arrays;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonString;
import jakarta.json.JsonValue;

import org.junit.jupiter.api.Test;

class JwkTest
{
    @Test
    void shouldParseRsaKey() throws Exception
    {
        JsonObject json = Json.createObjectBuilder()
            .add("kty", "RSA")
            .add("kid", "test")
            .add("alg", "RS256")
            .add("use", "sig")
            .add("n", RFC7515_RS256_N)
            .add("e", RFC7515_RS256_E)
            .build();

        Jwk jwk = Jwk.parse(json);

        assertEquals("RSA", jwk.keyType());
        assertEquals("test", jwk.keyId());
        assertEquals("RS256", jwk.algorithm());
        assertEquals("sig", jwk.use());

        RSAPublicKey expected = (RSAPublicKey) JwtTestKeys.RFC7515_RS256.getPublic();
        RSAPublicKey actual = (RSAPublicKey) jwk.publicKey();
        assertEquals(expected.getModulus(), actual.getModulus());
        assertEquals(BigInteger.valueOf(65537L), actual.getPublicExponent());
    }

    @Test
    void shouldParseRsaKeyWithStandardPaddedBase64() throws Exception
    {
        JsonObject json = Json.createObjectBuilder()
            .add("kty", "RSA")
            .add("n", JwtTestKeys.standardBase64(RFC7515_RS256_N))
            .add("e", JwtTestKeys.standardBase64(RFC7515_RS256_E))
            .build();

        RSAPublicKey expected = (RSAPublicKey) JwtTestKeys.RFC7515_RS256.getPublic();

        assertEquals(expected.getModulus(), ((RSAPublicKey) Jwk.parse(json).publicKey()).getModulus());
    }

    @Test
    void shouldParseOptionalMembersAbsent() throws Exception
    {
        Jwk jwk = Jwk.parse(Json.createObjectBuilder()
            .add("kty", "RSA")
            .add("n", RFC7515_RS256_N)
            .add("e", RFC7515_RS256_E)
            .build());

        assertNull(jwk.keyId());
        assertNull(jwk.algorithm());
        assertNull(jwk.use());
    }

    @Test
    void shouldParseEcKeyFromRfc7515() throws Exception
    {
        JsonObject json = Json.createObjectBuilder()
            .add("kty", "EC")
            .add("crv", "P-256")
            .add("x", RFC7515_ES256_X)
            .add("y", RFC7515_ES256_Y)
            .build();

        ECPublicKey expected = (ECPublicKey) JwtTestKeys.RFC7515_ES256.getPublic();
        ECPublicKey actual = (ECPublicKey) Jwk.parse(json).publicKey();

        assertEquals("EC", Jwk.parse(json).keyType());
        assertEquals(expected.getW(), actual.getW());
    }

    @Test
    void shouldParseGeneratedEcKeys() throws Exception
    {
        for (var pair : new KeyPair[] {JwtTestKeys.EC_P256, JwtTestKeys.EC_P384, JwtTestKeys.EC_P521})
        {
            ECPublicKey expected = (ECPublicKey) pair.getPublic();
            ECPublicKey actual = (ECPublicKey) Jwk.parse(JwtTestKeys.jwk(expected, "ec", null)).publicKey();

            assertEquals(expected.getW(), actual.getW());
            assertEquals(expected.getParams().getCurve(), actual.getParams().getCurve());
        }
    }

    @Test
    void shouldIgnoreUnknownMembers() throws Exception
    {
        JsonObject json = Json.createObjectBuilder()
            .add("kty", "RSA")
            .add("n", RFC7515_RS256_N)
            .add("e", RFC7515_RS256_E)
            .add("x5t", "ignored")
            .build();

        assertEquals("RSA", Jwk.parse(json).keyType());
    }

    @Test
    void shouldRejectMissingOrUnsupportedKeyType()
    {
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder().build()));
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "other")
            .add("k", "AAAA")
            .build()));
    }

    @Test
    void shouldParseOkpKeyFromRfc8037() throws Exception
    {
        Jwk jwk = Jwk.parse(Json.createObjectBuilder()
            .add("kty", "OKP")
            .add("crv", "Ed25519")
            .add("x", JwtTestKeys.RFC8037_ED25519_X)
            .build());

        assertEquals("OKP", jwk.keyType());
        assertEquals("Ed25519", ((EdECPublicKey) jwk.publicKey()).getParams().getName());
    }

    @Test
    void shouldParseGeneratedOkpKeys() throws Exception
    {
        for (var pair : new KeyPair[] {JwtTestKeys.ED25519, JwtTestKeys.ED448})
        {
            EdECPublicKey expected = (EdECPublicKey) pair.getPublic();
            EdECPublicKey actual = (EdECPublicKey) Jwk.parse(JwtTestKeys.jwk(expected, "ed", null)).publicKey();

            assertEquals(expected.getPoint().getY(), actual.getPoint().getY());
            assertEquals(expected.getPoint().isXOdd(), actual.getPoint().isXOdd());
            assertEquals(expected.getParams().getName(), actual.getParams().getName());
        }
    }

    @Test
    void shouldRejectIncompleteOrUnsupportedOkpKey()
    {
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "OKP")
            .add("x", JwtTestKeys.RFC8037_ED25519_X)
            .build()));
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "OKP")
            .add("crv", "Ed25519")
            .build()));
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "OKP")
            .add("crv", "X25519")
            .add("x", JwtTestKeys.RFC8037_ED25519_X)
            .build()));
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "OKP")
            .add("crv", "Ed25519")
            .add("x", "AAAA")
            .build()));
    }

    @Test
    void shouldRejectIncompleteRsaKey()
    {
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "RSA")
            .add("e", RFC7515_RS256_E)
            .build()));
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "RSA")
            .add("n", RFC7515_RS256_N)
            .build()));
    }

    @Test
    void shouldRejectIncompleteEcKey()
    {
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "EC")
            .add("x", RFC7515_ES256_X)
            .add("y", RFC7515_ES256_Y)
            .build()));
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "EC")
            .add("crv", "P-256")
            .add("y", RFC7515_ES256_Y)
            .build()));
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "EC")
            .add("crv", "P-256")
            .add("x", RFC7515_ES256_X)
            .build()));
    }

    @Test
    void shouldRejectUnknownCurve()
    {
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "EC")
            .add("crv", "secp256k1")
            .add("x", RFC7515_ES256_X)
            .add("y", RFC7515_ES256_Y)
            .build()));
    }

    @Test
    void shouldRejectPointNotOnCurve()
    {
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "EC")
            .add("crv", "P-256")
            .add("x", RFC7515_ES256_X)
            .add("y", "y" + RFC7515_ES256_Y.substring(1))
            .build()));
    }

    @Test
    void shouldRejectNonStringMembers()
    {
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "RSA")
            .add("n", 1)
            .add("e", RFC7515_RS256_E)
            .build()));
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", 1)
            .build()));
    }

    @Test
    void shouldRejectInvalidBase64Members()
    {
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "RSA")
            .add("n", "!!!")
            .add("e", RFC7515_RS256_E)
            .build()));
    }

    @Test
    void shouldCreateFromRsaPublicKey() throws Exception
    {
        RSAPublicKey expected = (RSAPublicKey) JwtTestKeys.RSA_2048.getPublic();

        Jwk jwk = Jwk.of(expected);

        assertEquals("RSA", jwk.keyType());
        assertEquals(expected, jwk.publicKey());
        assertNull(jwk.keyId());
        assertNull(jwk.algorithm());
        assertNull(jwk.use());
    }

    @Test
    void shouldCreateFromGeneratedEcPublicKeys() throws Exception
    {
        for (var pair : new KeyPair[] {JwtTestKeys.EC_P256, JwtTestKeys.EC_P384, JwtTestKeys.EC_P521})
        {
            Jwk jwk = Jwk.of(pair.getPublic());

            assertEquals("EC", jwk.keyType());
            assertEquals(pair.getPublic(), jwk.publicKey());
            assertNull(jwk.keyId());
            assertNull(jwk.algorithm());
            assertNull(jwk.use());
        }
    }

    @Test
    void shouldCreateFromGeneratedOkpPublicKeys() throws Exception
    {
        for (var pair : new KeyPair[] {JwtTestKeys.ED25519, JwtTestKeys.ED448})
        {
            Jwk jwk = Jwk.of(pair.getPublic());

            assertEquals("OKP", jwk.keyType());
            assertEquals(pair.getPublic(), jwk.publicKey());
            assertNull(jwk.keyId());
            assertNull(jwk.algorithm());
            assertNull(jwk.use());
        }
    }

    @Test
    void shouldCreateEqualToParsedRfc7515RsaKey() throws Exception
    {
        Jwk parsed = Jwk.parse(Json.createObjectBuilder()
            .add("kty", "RSA")
            .add("n", RFC7515_RS256_N)
            .add("e", RFC7515_RS256_E)
            .build());

        Jwk created = Jwk.of(JwtTestKeys.RFC7515_RS256.getPublic());

        assertEquals(parsed.keyType(), created.keyType());
        assertEquals(parsed.publicKey(), created.publicKey());
    }

    @Test
    void shouldCreateEqualToParsedRfc7515EcKey() throws Exception
    {
        Jwk parsed = Jwk.parse(Json.createObjectBuilder()
            .add("kty", "EC")
            .add("crv", "P-256")
            .add("x", RFC7515_ES256_X)
            .add("y", RFC7515_ES256_Y)
            .build());

        Jwk created = Jwk.of(JwtTestKeys.RFC7515_ES256.getPublic());

        assertEquals(parsed.keyType(), created.keyType());
        assertEquals(parsed.publicKey(), created.publicKey());
    }

    @Test
    void shouldCreateEqualToParsedRfc8037OkpKey() throws Exception
    {
        Jwk parsed = Jwk.parse(Json.createObjectBuilder()
            .add("kty", "OKP")
            .add("crv", "Ed25519")
            .add("x", JwtTestKeys.RFC8037_ED25519_X)
            .build());

        Jwk created = Jwk.of(parsed.publicKey());

        assertEquals(parsed.keyType(), created.keyType());
        assertEquals(parsed.publicKey(), created.publicKey());
    }

    @Test
    void shouldVerifyUsingCreatedKey() throws Exception
    {
        String token = Jws.sign(JwsAlgorithm.RS256, JwtTestKeys.RSA_2048.getPrivate(), null, "{}");

        assertEquals("{}", Jws.parse(token).verifiedPayload(Jwk.of(JwtTestKeys.RSA_2048.getPublic())));
    }

    @Test
    void shouldRejectCreateFromWeakRsaPublicKey()
    {
        assertThrows(JwtException.class, () -> Jwk.of(JwtTestKeys.RSA_1024.getPublic()));
    }

    @Test
    void shouldRejectCreateFromUnsupportedEcCurve()
    {
        ECPublicKey p256 = (ECPublicKey) JwtTestKeys.EC_P256.getPublic();
        ECParameterSpec params = p256.getParams();
        EllipticCurve curve = params.getCurve();
        ECParameterSpec other = new ECParameterSpec(
            new EllipticCurve(curve.getField(), curve.getA(), curve.getB().add(BigInteger.ONE)),
            params.getGenerator(), params.getOrder(), params.getCofactor());

        ECPublicKey unsupported = new ECPublicKey()
        {
            private static final long serialVersionUID = 1L;

            @Override
            public ECPoint getW()
            {
                return p256.getW();
            }

            @Override
            public ECParameterSpec getParams()
            {
                return other;
            }

            @Override
            public String getAlgorithm()
            {
                return "EC";
            }

            @Override
            public String getFormat()
            {
                return p256.getFormat();
            }

            @Override
            public byte[] getEncoded()
            {
                return p256.getEncoded();
            }
        };

        assertThrows(JwtException.class, () -> Jwk.of(unsupported));
    }

    @Test
    void shouldRejectCreateFromUnsupportedOkpCurve() throws Exception
    {
        assertThrows(JwtException.class, () -> Jwk.of(KeyPairGenerator.getInstance("X25519").generateKeyPair().getPublic()));
    }

    @Test
    void shouldRejectCreateFromUnsupportedKeyType() throws Exception
    {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("DSA");
        generator.initialize(2048);

        assertThrows(JwtException.class, () -> Jwk.of(generator.generateKeyPair().getPublic()));
    }

    @Test
    void shouldRejectCreateFromNullKey()
    {
        assertThrows(JwtException.class, () -> Jwk.of((PublicKey) null));
    }

    private static final byte[] SECRET = "0123456789abcdef0123456789abcdef-sentinel".getBytes(UTF_8);
    private static final String SECRET_K = Base64Url.encode(SECRET);

    @Test
    void shouldParseOctKey() throws Exception
    {
        JsonObject json = Json.createObjectBuilder()
            .add("kty", "oct")
            .add("kid", "shared")
            .add("alg", "HS256")
            .add("use", "sig")
            .add("k", SECRET_K)
            .build();

        Jwk jwk = Jwk.parse(json);

        assertEquals("oct", jwk.keyType());
        assertEquals("shared", jwk.keyId());
        assertEquals("HS256", jwk.algorithm());
        assertEquals("sig", jwk.use());
        assertNull(jwk.publicKey());
        assertTrue(Arrays.equals(SECRET, jwk.secretKey().getEncoded()));
    }

    @Test
    void shouldExposeNoSecretKeyForAsymmetricKeys() throws Exception
    {
        assertNull(Jwk.parse(JwtTestKeys.jwk(JwtTestKeys.RSA_2048.getPublic(), null, null)).secretKey());
        assertNull(Jwk.parse(JwtTestKeys.jwk(JwtTestKeys.EC_P256.getPublic(), null, null)).secretKey());
        assertNull(Jwk.parse(JwtTestKeys.jwk(JwtTestKeys.ED25519.getPublic(), null, null)).secretKey());
    }

    @Test
    void shouldCreateFromSecretKey() throws Exception
    {
        SecretKey secret = new SecretKeySpec(SECRET, "HmacSHA256");

        Jwk jwk = Jwk.of(secret);

        assertEquals("oct", jwk.keyType());
        assertNull(jwk.keyId());
        assertNull(jwk.algorithm());
        assertNull(jwk.use());
        assertNull(jwk.publicKey());
        assertTrue(Arrays.equals(SECRET, jwk.secretKey().getEncoded()));
    }

    @Test
    void shouldRejectCreateFromNullOrEmptySecretKey()
    {
        assertThrows(JwtException.class, () -> Jwk.of((SecretKey) null));
        assertThrows(JwtException.class, () -> Jwk.of(new SecretKey()
        {
            private static final long serialVersionUID = 1L;

            @Override
            public String getAlgorithm()
            {
                return "HmacSHA256";
            }

            @Override
            public String getFormat()
            {
                return null;
            }

            @Override
            public byte[] getEncoded()
            {
                return null;
            }
        }));
    }

    @Test
    void shouldRejectOctKeyWithMissingKeyValue()
    {
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder().add("kty", "oct").build()));
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "oct").add("k", JsonValue.NULL).build()));
    }

    @Test
    void shouldRejectOctKeyWithEmptyKeyValue()
    {
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "oct").add("k", "").build()));
    }

    @Test
    void shouldRejectOctKeyWithInvalidKeyValue()
    {
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "oct").add("k", "!!not base64url!!").build()));
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "oct").add("k", "a").build()));
        assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "oct").add("k", 42).build()));
    }

    @Test
    void shouldRetainAdditionalMembers() throws Exception
    {
        JsonObject json = Json.createObjectBuilder()
            .add("kty", "oct")
            .add("k", SECRET_K)
            .add("x5t", "thumbprint")
            .add("ext", true)
            .add("custom", Json.createObjectBuilder().add("a", 1))
            .build();

        Jwk jwk = Jwk.parse(json);

        assertEquals("thumbprint", ((JsonString) jwk.additionalMember("x5t")).getString());
        assertEquals(JsonValue.TRUE, jwk.additionalMember("ext"));
        assertEquals(1, jwk.additionalMember("custom").asJsonObject().getInt("a"));
        assertNull(jwk.additionalMember("missing"));
    }

    @Test
    void shouldRetainAdditionalMembersOfAsymmetricKeys() throws Exception
    {
        JsonObject json = Json.createObjectBuilder()
            .add("kty", "RSA")
            .add("n", RFC7515_RS256_N)
            .add("e", RFC7515_RS256_E)
            .add("x5t", "thumbprint")
            .build();

        Jwk jwk = Jwk.parse(json);

        assertEquals("thumbprint", ((JsonString) jwk.additionalMember("x5t")).getString());
        assertNull(jwk.additionalMember("n"));
        assertNull(jwk.additionalMember("kty"));
    }

    @Test
    void shouldNotExposeKeyValueAsAdditionalMember() throws Exception
    {
        Jwk jwk = Jwk.parse(Json.createObjectBuilder().add("kty", "oct").add("k", SECRET_K).build());

        assertNull(jwk.additionalMember("k"));
    }

    @Test
    void shouldNotPrintKeyValue() throws Exception
    {
        Jwk jwk = Jwk.parse(Json.createObjectBuilder()
            .add("kty", "oct").add("kid", "shared").add("k", SECRET_K).add("custom", "value").build());
        String printed = jwk.toString();

        assertFalse(printed.contains(SECRET_K));
        assertFalse(printed.contains(new String(SECRET, UTF_8)));
        assertFalse(printed.contains(Arrays.toString(SECRET)));
        assertTrue(printed.contains("oct"));
        assertTrue(printed.contains("shared"));
        assertFalse(Jwk.of(new SecretKeySpec(SECRET, "HmacSHA256")).toString().contains(SECRET_K));
    }

    @Test
    void shouldNotIncludeKeyValueInExceptionMessages() throws Exception
    {
        String sentinel = SECRET_K + "!";
        JwtException invalid = assertThrows(JwtException.class, () -> Jwk.parse(Json.createObjectBuilder()
            .add("kty", "oct").add("k", sentinel).build()));
        JwtException shortKey = assertThrows(JwtException.class, () -> Jws.sign(
            JwsAlgorithm.HS256, new SecretKeySpec(SECRET, 0, 16, "HmacSHA256"), null, "{}"));

        for (Throwable thrown : new Throwable[] {invalid, shortKey})
        {
            for (Throwable t = thrown; t != null; t = t.getCause())
            {
                assertFalse(String.valueOf(t.getMessage()).contains(SECRET_K.substring(0, 8)), t.getMessage());
            }
        }
    }

    @Test
    void shouldRejectOctKeyShorterThanDeclaredHmacAlgorithm() throws Exception
    {
        String[] algorithms = {"HS256", "HS384", "HS512"};
        int[] sizes = {32, 48, 64};

        for (int i = 0; i < algorithms.length; i++)
        {
            String alg = algorithms[i];
            JsonObject full = Json.createObjectBuilder().add("kty", "oct").add("alg", alg)
                .add("k", Base64Url.encode(new byte[sizes[i]])).build();
            JsonObject shorter = Json.createObjectBuilder().add("kty", "oct").add("alg", alg)
                .add("k", Base64Url.encode(new byte[sizes[i] - 1])).build();

            assertEquals(alg, Jwk.parse(full).algorithm());
            assertThrows(JwtException.class, () -> Jwk.parse(shorter), alg);
        }
    }

    @Test
    void shouldDeferKeyLengthCheckWhenOctKeyDeclaresNoAlgorithm() throws Exception
    {
        assertEquals("oct", Jwk.parse(Json.createObjectBuilder().add("kty", "oct")
            .add("k", Base64Url.encode(new byte[16])).build()).keyType());
    }
}
