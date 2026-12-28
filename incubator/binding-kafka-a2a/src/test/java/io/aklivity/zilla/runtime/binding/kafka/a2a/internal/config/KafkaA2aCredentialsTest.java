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
package io.aklivity.zilla.runtime.binding.kafka.a2a.internal.config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class KafkaA2aCredentialsTest
{
    private static final String COMPACT_JWE =
        "eyJhbGciOiJkaXIiLCJlbmMiOiJBMjU2R0NNIn0..AAECAwQFBgcICQoL.c2VjcmV0LWJvZHk_LQ.dGFnLXRhZy10YWctdGFn";

    @Test
    public void shouldFormatToken()
    {
        assertEquals("Bearer token-1", new KafkaA2aCredentials("Bearer {credentials}").format("token-1"));
    }

    @Test
    public void shouldExtractToken()
    {
        assertEquals("token-1", new KafkaA2aCredentials("Bearer {credentials}").extract("Bearer token-1"));
    }

    @Test
    public void shouldRoundTripCompactJwe()
    {
        final KafkaA2aCredentials credentials = new KafkaA2aCredentials("Bearer {credentials}");

        assertEquals(COMPACT_JWE, credentials.extract(credentials.format(COMPACT_JWE)));
    }

    @Test
    public void shouldRoundTripIdentityExpression()
    {
        final KafkaA2aCredentials credentials = new KafkaA2aCredentials("{credentials}");

        assertEquals(COMPACT_JWE, credentials.extract(credentials.format(COMPACT_JWE)));
    }

    @Test
    public void shouldRoundTripExpressionWithSuffix()
    {
        final KafkaA2aCredentials credentials = new KafkaA2aCredentials("Token {credentials};v1");

        assertEquals("token-1", credentials.extract(credentials.format("token-1")));
    }

    @Test
    public void shouldTreatExpressionAsLiteral()
    {
        final KafkaA2aCredentials credentials = new KafkaA2aCredentials("X.Auth(1) {credentials}");

        assertEquals("token-1", credentials.extract("X.Auth(1) token-1"));
        assertNull(credentials.extract("XxAuth(1) token-1"));
    }

    @Test
    public void shouldNotExtractMismatchedScheme()
    {
        assertNull(new KafkaA2aCredentials("Bearer {credentials}").extract("token-1"));
        assertNull(new KafkaA2aCredentials("Bearer {credentials}").extract("Basic token-1"));
    }

    @Test
    public void shouldNotExtractMissingCredentials()
    {
        assertNull(new KafkaA2aCredentials("Bearer {credentials}").extract(null));
        assertNull(new KafkaA2aCredentials("Bearer {credentials}").extract("Bearer "));
    }
}
