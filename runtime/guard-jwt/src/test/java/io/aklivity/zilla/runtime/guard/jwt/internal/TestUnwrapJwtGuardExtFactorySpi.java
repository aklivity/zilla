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
package io.aklivity.zilla.runtime.guard.jwt.internal;

import java.util.Base64;

import io.aklivity.zilla.config.guard.jwt.JwtOptionsConfig;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.guard.jwt.ext.JwtGuardExt;
import io.aklivity.zilla.runtime.guard.jwt.ext.JwtGuardExtContext;
import io.aklivity.zilla.runtime.guard.jwt.ext.JwtGuardExtFactorySpi;
import io.aklivity.zilla.runtime.guard.jwt.ext.JwtGuardExtHandler;

/**
 * A test-only extension registered solely under {@code src/test}, so it never ships in the production jar.
 * It acts only on a guard configured with the {@code unwrap} option: such a guard accepts credentials that
 * are base64url encoded, verifying the decoded credentials, and rejects any credentials that are not.
 * A guard without the option is unaffected.
 */
public final class TestUnwrapJwtGuardExtFactorySpi implements JwtGuardExtFactorySpi
{
    @Override
    public JwtGuardExt create(
        Configuration config)
    {
        return new JwtGuardExt()
        {
            @Override
            public JwtGuardExtContext supply(
                EngineContext context)
            {
                return TestUnwrapJwtGuardExtFactorySpi::supplyHandler;
            }
        };
    }

    private static JwtGuardExtHandler supplyHandler(
        JwtOptionsConfig options)
    {
        final TestUnwrapConfig unwrap = options.ext(TestUnwrapConfig.NAME, TestUnwrapConfig.class);

        return unwrap != null ? new UnwrapHandler() : new JwtGuardExtHandler()
        {
        };
    }

    private static final class UnwrapHandler implements JwtGuardExtHandler
    {
        @Override
        public String transform(
            String credentials)
        {
            return decode(credentials);
        }
    }

    private static String decode(
        String credentials)
    {
        String decoded = null;

        try
        {
            decoded = new String(Base64.getUrlDecoder().decode(credentials));
        }
        catch (IllegalArgumentException ex)
        {
            // not base64url encoded
        }

        return decoded;
    }
}
