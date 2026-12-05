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
package io.aklivity.zilla.runtime.binding.a2a.kafka.internal.stream;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.util.Map;

import jakarta.json.JsonException;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.json.JsonEvent;
import io.aklivity.zilla.runtime.common.json.JsonEx;
import io.aklivity.zilla.runtime.common.json.JsonParserEx;
import io.aklivity.zilla.runtime.common.json.view.JsonStringView;

final class A2aKafkaPushConfig
{
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private static final int MEMBER_NONE = 0;
    private static final int MEMBER_TASK_ID = 1;
    private static final int MEMBER_CONFIG_ID = 2;
    private static final int MEMBER_CONFIG = 3;

    private static final int SUB_NONE = 0;
    private static final int SUB_URL = 1;
    private static final int SUB_TOKEN = 2;
    private static final int SUB_AUTHENTICATION = 3;

    private static final int LEAF_NONE = 0;
    private static final int LEAF_SCHEME = 1;
    private static final int LEAF_CREDENTIALS = 2;

    private final JsonParserEx parser = JsonEx.createParser(Map.of());

    String taskId;
    String configId;
    String url;
    String token;
    String scheme;
    String credentials;

    private int member;
    private int sub;
    private int leaf;

    boolean inspect(
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        taskId = null;
        configId = null;
        url = null;
        token = null;
        scheme = null;
        credentials = null;
        member = MEMBER_NONE;
        sub = SUB_NONE;
        leaf = LEAF_NONE;

        int depth = 0;
        int rooted = 0;
        boolean valid = true;

        try
        {
            parser.wrap(buffer, offset, limit);

            while (parser.hasNextEvent())
            {
                final JsonEvent event = parser.nextEvent();

                switch (event)
                {
                case START_OBJECT:
                    depth++;
                    rooted = Math.max(rooted, depth);
                    break;
                case END_OBJECT:
                    depth--;
                    break;
                case KEY_NAME:
                    onKey(depth);
                    break;
                case VALUE_STRING:
                    onString(depth);
                    break;
                default:
                    break;
                }
            }
        }
        catch (JsonException ex)
        {
            valid = false;
        }

        parser.reset();

        return valid && rooted > 0 && depth == 0;
    }

    byte[] response(
        String requestedTaskId)
    {
        final StringBuilder json = new StringBuilder("{");

        member(json, "id", configId);
        member(json, "taskId", taskId != null ? taskId : requestedTaskId);
        member(json, "url", url);
        member(json, "token", token);

        if (scheme != null || credentials != null)
        {
            separate(json);
            json.append("\"authentication\":{");
            member(json, "scheme", scheme);
            member(json, "credentials", credentials);
            json.append('}');
        }

        json.append('}');

        return json.toString().getBytes(UTF_8);
    }

    private void onKey(
        int depth)
    {
        final JsonStringView key = parser.getStringView();

        if (depth == 1)
        {
            member = matches(key, "taskId") ? MEMBER_TASK_ID :
                matches(key, "configId") ? MEMBER_CONFIG_ID :
                matches(key, "config") ? MEMBER_CONFIG : MEMBER_NONE;
            sub = SUB_NONE;
            leaf = LEAF_NONE;
        }
        else if (depth == 2)
        {
            sub = matches(key, "url") ? SUB_URL :
                matches(key, "token") ? SUB_TOKEN :
                matches(key, "authentication") ? SUB_AUTHENTICATION : SUB_NONE;
            leaf = LEAF_NONE;
        }
        else if (depth == 3)
        {
            leaf = matches(key, "scheme") ? LEAF_SCHEME :
                matches(key, "credentials") ? LEAF_CREDENTIALS : LEAF_NONE;
        }
    }

    private void onString(
        int depth)
    {
        if (depth == 1)
        {
            taskId = member == MEMBER_TASK_ID ? parser.getString() : taskId;
            configId = member == MEMBER_CONFIG_ID ? parser.getString() : configId;
        }
        else if (depth == 2 && member == MEMBER_CONFIG)
        {
            url = sub == SUB_URL ? parser.getString() : url;
            token = sub == SUB_TOKEN ? parser.getString() : token;
        }
        else if (depth == 3 && member == MEMBER_CONFIG && sub == SUB_AUTHENTICATION)
        {
            scheme = leaf == LEAF_SCHEME ? parser.getString() : scheme;
            credentials = leaf == LEAF_CREDENTIALS ? parser.getString() : credentials;
        }
    }

    private static void member(
        StringBuilder json,
        String name,
        String value)
    {
        if (value != null)
        {
            separate(json);
            json.append('"').append(name).append("\":");
            string(json, value);
        }
    }

    private static void separate(
        StringBuilder json)
    {
        if (json.charAt(json.length() - 1) != '{')
        {
            json.append(',');
        }
    }

    private static void string(
        StringBuilder json,
        String value)
    {
        json.append('"');

        for (int index = 0; index < value.length(); index++)
        {
            final char c = value.charAt(index);

            if (c == '"' || c == '\\')
            {
                json.append('\\').append(c);
            }
            else if (c < 0x20)
            {
                json.append("\\u00").append(HEX[c >> 4]).append(HEX[c & 0xf]);
            }
            else
            {
                json.append(c);
            }
        }

        json.append('"');
    }

    private static boolean matches(
        CharSequence value,
        String expected)
    {
        boolean equal = value.length() == expected.length();

        for (int index = 0; equal && index < expected.length(); index++)
        {
            equal = value.charAt(index) == expected.charAt(index);
        }

        return equal;
    }
}
