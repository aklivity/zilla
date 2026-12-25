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

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class A2aPushScopedId
{
    private static final String PRINCIPAL_NONE = "-";

    public static String configId(
        String agent,
        String scope,
        String configId)
    {
        return digest(agent != null ? agent : "", scope, configId);
    }

    public static String pushId(
        String principal,
        String scopedConfigId)
    {
        return digest(principal != null ? principal : PRINCIPAL_NONE, scopedConfigId);
    }

    private static String digest(
        String... fields)
    {
        String hex = null;

        try
        {
            final MessageDigest sha256 = MessageDigest.getInstance("SHA-256");

            for (String field : fields)
            {
                final byte[] bytes = field.getBytes(UTF_8);

                sha256.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
                sha256.update(bytes);
            }

            hex = HexFormat.of().formatHex(sha256.digest());
        }
        catch (NoSuchAlgorithmException ex)
        {
            throw new IllegalStateException(ex);
        }

        return hex;
    }

    private A2aPushScopedId()
    {
    }
}
