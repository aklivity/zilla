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

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonObjectBuilder;

public record A2aPushRecord(
    String agent,
    String taskId,
    String scopedConfigId,
    String correlationId,
    String replyTo,
    String tokenHash,
    String principal,
    A2aPushMode mode)
{
    private static final String AGENT = "agent";
    private static final String TASK_ID = "taskId";
    private static final String SCOPED_CONFIG_ID = "scopedConfigId";
    private static final String CORRELATION_ID = "correlationId";
    private static final String REPLY_TO = "replyTo";
    private static final String TOKEN_HASH = "tokenHash";
    private static final String PRINCIPAL = "principal";
    private static final String MODE = "mode";

    public static A2aPushRecord of(
        String json)
    {
        final JsonObject object = Json.createReader(new StringReader(json)).readObject();

        return new A2aPushRecord(
            stringOf(object, AGENT),
            stringOf(object, TASK_ID),
            stringOf(object, SCOPED_CONFIG_ID),
            stringOf(object, CORRELATION_ID),
            stringOf(object, REPLY_TO),
            stringOf(object, TOKEN_HASH),
            stringOf(object, PRINCIPAL),
            A2aPushMode.valueOf(object.getString(MODE)));
    }

    public static String hashOf(
        String token)
    {
        try
        {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        }
        catch (NoSuchAlgorithmException ex)
        {
            throw new IllegalStateException(ex);
        }
    }

    public boolean authenticates(
        String presented)
    {
        return presented != null &&
            MessageDigest.isEqual(tokenHash.getBytes(StandardCharsets.UTF_8),
                hashOf(presented).getBytes(StandardCharsets.UTF_8));
    }

    public String toJson()
    {
        final JsonObjectBuilder builder = Json.createObjectBuilder();

        put(builder, AGENT, agent);
        put(builder, TASK_ID, taskId);
        put(builder, SCOPED_CONFIG_ID, scopedConfigId);
        put(builder, CORRELATION_ID, correlationId);
        put(builder, REPLY_TO, replyTo);
        put(builder, TOKEN_HASH, tokenHash);
        put(builder, PRINCIPAL, principal);
        builder.add(MODE, mode.name());

        return builder.build().toString();
    }

    private static String stringOf(
        JsonObject object,
        String name)
    {
        return object.containsKey(name) && !object.isNull(name) ? object.getString(name) : null;
    }

    private static void put(
        JsonObjectBuilder builder,
        String name,
        String value)
    {
        if (value != null)
        {
            builder.add(name, value);
        }
    }
}
