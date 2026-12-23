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
package io.aklivity.zilla.runtime.binding.a2a.internal.push;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import io.aklivity.zilla.config.binding.a2a.A2aOptionsConfig;
import io.aklivity.zilla.runtime.binding.a2a.push.A2aPushProtection;
import io.aklivity.zilla.runtime.binding.a2a.push.A2aPushProtectionContext;
import io.aklivity.zilla.runtime.binding.a2a.push.A2aPushProtectionFactorySpi;
import io.aklivity.zilla.runtime.binding.a2a.push.A2aPushProtectionHandler;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.EngineContext;

/**
 * A test-only protection registered solely under {@code src/test}. A value is protected under the first
 * configured key by naming that key and encoding the value, and revealed under whichever configured key it
 * names. A vault named {@code unprotected_vault} is not handled.
 */
public final class A2aTestPushProtectionFactorySpi implements A2aPushProtectionFactorySpi
{
    private static final String UNPROTECTED_VAULT = "unprotected_vault";
    private static final String KEY_SEPARATOR = ":";

    @Override
    public A2aPushProtection create(
        Configuration config)
    {
        return new A2aPushProtection()
        {
            @Override
            public A2aPushProtectionContext supply(
                EngineContext context)
            {
                return A2aTestPushProtectionFactorySpi::supplyHandler;
            }
        };
    }

    private static A2aPushProtectionHandler supplyHandler(
        A2aOptionsConfig options)
    {
        final A2aTestPushEncryptionConfig encryption = options.pushExt(
            A2aTestPushEncryptionConfig.NAME, A2aTestPushEncryptionConfig.class);

        return encryption != null && !UNPROTECTED_VAULT.equals(encryption.vault.name)
            ? new EncodingHandler(encryption.keys)
            : null;
    }

    private static final class EncodingHandler implements A2aPushProtectionHandler
    {
        private final List<String> keys;

        private EncodingHandler(
            List<String> keys)
        {
            this.keys = keys;
        }

        @Override
        public String protect(
            String value)
        {
            return keys.get(0) + KEY_SEPARATOR +
                Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
        }

        @Override
        public String reveal(
            String protectedValue)
        {
            final int separator = protectedValue.indexOf(KEY_SEPARATOR);
            final String key = separator != -1 ? protectedValue.substring(0, separator) : null;

            return key != null && keys.contains(key)
                ? new String(Base64.getUrlDecoder().decode(protectedValue.substring(separator + 1)), StandardCharsets.UTF_8)
                : null;
        }
    }
}
