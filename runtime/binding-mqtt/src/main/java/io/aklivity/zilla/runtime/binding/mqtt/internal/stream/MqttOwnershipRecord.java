/*
 * Copyright 2021-2026 Aklivity Inc.
 *
 * Aklivity licenses this file to you under the Apache License,
 * version 2.0 (the "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at:
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations
 * under the License.
 */
package io.aklivity.zilla.runtime.binding.mqtt.internal.stream;

final class MqttOwnershipRecord
{
    static final String WEAK_PREFIX = "W/";
    static final String FIELD_SEPARATOR = "\u001f";

    final boolean strong;
    final String identity;
    final String token;

    private MqttOwnershipRecord(
        boolean strong,
        String identity,
        String token)
    {
        this.strong = strong;
        this.identity = identity;
        this.token = token;
    }

    static boolean hasNonce(
        String value,
        String nonce)
    {
        final int bodyStart = value.startsWith(WEAK_PREFIX) ? WEAK_PREFIX.length() : 0;
        final int firstSeparator = value.indexOf(FIELD_SEPARATOR, bodyStart);

        boolean matches = false;
        if (firstSeparator >= 0)
        {
            final int nonceStart = firstSeparator + FIELD_SEPARATOR.length();
            final int secondSeparator = value.indexOf(FIELD_SEPARATOR, nonceStart);
            final int nonceEnd = secondSeparator >= 0 ? secondSeparator : value.length();

            matches = nonceEnd - nonceStart == nonce.length() && value.startsWith(nonce, nonceStart);
        }

        return matches;
    }

    static MqttOwnershipRecord decode(
        String value)
    {
        MqttOwnershipRecord record = null;

        if (value != null && !value.isEmpty())
        {
            final boolean strong = !value.startsWith(WEAK_PREFIX);
            final String body = strong ? value : value.substring(WEAK_PREFIX.length());
            final int firstSeparator = body.indexOf(FIELD_SEPARATOR);
            final String identity = firstSeparator >= 0 ? body.substring(0, firstSeparator) : body;

            String token = null;
            if (firstSeparator >= 0)
            {
                final int nonceStart = firstSeparator + FIELD_SEPARATOR.length();
                final int secondSeparator = body.indexOf(FIELD_SEPARATOR, nonceStart);
                if (secondSeparator >= 0)
                {
                    token = body.substring(secondSeparator + FIELD_SEPARATOR.length());
                }
            }

            record = new MqttOwnershipRecord(strong, identity, token);
        }

        return record;
    }
}
