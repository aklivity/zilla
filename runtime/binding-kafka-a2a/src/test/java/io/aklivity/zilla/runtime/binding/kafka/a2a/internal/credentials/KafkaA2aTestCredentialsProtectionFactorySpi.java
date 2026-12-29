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
package io.aklivity.zilla.runtime.binding.kafka.a2a.internal.credentials;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.util.Arrays;

import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aOptionsConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.binding.kafka.a2a.credentials.KafkaA2aCredentialsProtection;
import io.aklivity.zilla.runtime.binding.kafka.a2a.credentials.KafkaA2aCredentialsProtectionFactorySpi;
import io.aklivity.zilla.runtime.engine.EngineContext;

public final class KafkaA2aTestCredentialsProtectionFactorySpi implements KafkaA2aCredentialsProtectionFactorySpi
{
    private static final byte SEPARATOR = ':';

    @Override
    public KafkaA2aCredentialsProtection create(
        EngineContext context,
        BindingConfig binding)
    {
        final KafkaA2aOptionsConfig options = (KafkaA2aOptionsConfig) binding.options;
        final KafkaA2aTestMaskConfig mask = options != null
            ? options.ext(KafkaA2aTestMaskConfig.NAME, KafkaA2aTestMaskConfig.class)
            : null;

        return mask != null
            ? new KeyedReversal(mask.key.getBytes(UTF_8), mask.refuse)
            : null;
    }

    private static final class KeyedReversal implements KafkaA2aCredentialsProtection
    {
        private final byte[] key;
        private int refusals;

        private KeyedReversal(
            byte[] key,
            int refusals)
        {
            this.key = key;
            this.refusals = refusals;
        }

        @Override
        public byte[] protect(
            byte[] value)
        {
            byte[] protectedValue = null;

            if (refusals > 0)
            {
                refusals--;
            }
            else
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
