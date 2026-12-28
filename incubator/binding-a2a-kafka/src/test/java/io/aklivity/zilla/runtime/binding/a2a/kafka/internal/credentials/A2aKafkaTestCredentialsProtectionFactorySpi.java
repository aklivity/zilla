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
package io.aklivity.zilla.runtime.binding.a2a.kafka.internal.credentials;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.util.Arrays;

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaOptionsConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.binding.a2a.kafka.credentials.A2aKafkaCredentialsProtection;
import io.aklivity.zilla.runtime.binding.a2a.kafka.credentials.A2aKafkaCredentialsProtectionFactorySpi;
import io.aklivity.zilla.runtime.engine.EngineContext;

public final class A2aKafkaTestCredentialsProtectionFactorySpi implements A2aKafkaCredentialsProtectionFactorySpi
{
    private static final byte SEPARATOR = ':';

    @Override
    public A2aKafkaCredentialsProtection create(
        EngineContext context,
        BindingConfig binding)
    {
        final A2aKafkaOptionsConfig options = (A2aKafkaOptionsConfig) binding.options;
        final A2aKafkaTestMaskConfig mask = options != null
            ? options.ext(A2aKafkaTestMaskConfig.NAME, A2aKafkaTestMaskConfig.class)
            : null;

        return mask != null
            ? new KeyedReversal(mask.key.getBytes(UTF_8), mask.refuse != null ? mask.refuse.getBytes(UTF_8) : null)
            : null;
    }

    private static final class KeyedReversal implements A2aKafkaCredentialsProtection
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
            byte[] protectedValue)
        {
            byte[] value = null;

            if (protectedValue.length > key.length &&
                protectedValue[key.length] == SEPARATOR &&
                Arrays.equals(protectedValue, 0, key.length, key, 0, key.length))
            {
                final int length = protectedValue.length - key.length - 1;

                value = new byte[length];

                for (int i = 0; i < length; i++)
                {
                    value[i] = protectedValue[protectedValue.length - 1 - i];
                }
            }

            return value;
        }
    }
}
