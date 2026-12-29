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

import static java.nio.charset.StandardCharsets.UTF_8;

import java.util.Arrays;

import io.aklivity.zilla.config.binding.a2a.A2aOptionsConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.binding.a2a.push.A2aPushProtection;
import io.aklivity.zilla.runtime.binding.a2a.push.A2aPushProtectionFactorySpi;
import io.aklivity.zilla.runtime.engine.EngineContext;

public final class A2aTestPushProtectionFactorySpi implements A2aPushProtectionFactorySpi
{
    private static final byte SEPARATOR = ':';

    @Override
    public A2aPushProtection create(
        EngineContext context,
        BindingConfig binding)
    {
        final A2aOptionsConfig options = (A2aOptionsConfig) binding.options;
        final A2aTestPushMaskConfig mask = options != null && options.push != null
            ? options.push.ext(A2aTestPushMaskConfig.NAME, A2aTestPushMaskConfig.class)
            : null;

        return mask != null
            ? new KeyedReversal(mask.key.getBytes(UTF_8), mask.refuse != null ? mask.refuse.getBytes(UTF_8) : null)
            : null;
    }

    private static final class KeyedReversal implements A2aPushProtection
    {
        private final byte[] key;
        private final byte[] refuse;

        private KeyedReversal(
            byte[] key,
            byte[] refuse)
        {
            this.key = key;
            this.refuse = refuse;
        }

        @Override
        public byte[] protect(
            byte[] value)
        {
            byte[] protectedValue = null;

            if (!Arrays.equals(value, refuse))
            {
                protectedValue = new byte[key.length + 1 + value.length];

                System.arraycopy(key, 0, protectedValue, 0, key.length);
                protectedValue[key.length] = SEPARATOR;

                for (int i = 0; i < value.length; i++)
                {
                    protectedValue[key.length + 1 + i] = value[value.length - 1 - i];
                }
            }

            return protectedValue;
        }

        @Override
        public byte[] unprotect(
            byte[] persisted)
        {
            byte[] value = null;

            if (persisted.length > key.length &&
                persisted[key.length] == SEPARATOR &&
                Arrays.equals(persisted, 0, key.length, key, 0, key.length))
            {
                final int length = persisted.length - key.length - 1;

                value = new byte[length];

                for (int i = 0; i < length; i++)
                {
                    value[i] = persisted[persisted.length - 1 - i];
                }
            }

            return value;
        }
    }
}
