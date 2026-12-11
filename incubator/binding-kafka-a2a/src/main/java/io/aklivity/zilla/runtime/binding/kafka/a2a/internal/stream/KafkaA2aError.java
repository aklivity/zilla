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
package io.aklivity.zilla.runtime.binding.kafka.a2a.internal.stream;

import static java.nio.charset.StandardCharsets.UTF_8;

final class KafkaA2aError
{
    static final int INVALID_REQUEST_CODE = -32600;
    static final String INVALID_REQUEST_MESSAGE = "Invalid Request";
    static final int UNAUTHORIZED_CODE = -32000;
    static final String UNAUTHORIZED_MESSAGE = "Unauthorized";
    static final int INTERNAL_ERROR_CODE = -32603;
    static final String INTERNAL_ERROR_MESSAGE = "Internal error";
    static final String REPLY_TOO_LARGE_MESSAGE = "Reply too large";

    private static final int FIRST_PRINTABLE = 0x20;

    static byte[] json(
        int code,
        String message)
    {
        final StringBuilder json = new StringBuilder()
            .append("{\"code\":")
            .append(code)
            .append(",\"message\":\"");

        if (message != null)
        {
            message.chars().forEach(c -> escape(json, (char) c));
        }

        return json.append("\"}").toString().getBytes(UTF_8);
    }

    static byte[] unauthorized()
    {
        return json(UNAUTHORIZED_CODE, UNAUTHORIZED_MESSAGE);
    }

    private static void escape(
        StringBuilder json,
        char ch)
    {
        switch (ch)
        {
        case '"':
            json.append("\\\"");
            break;
        case '\\':
            json.append("\\\\");
            break;
        case '\n':
            json.append("\\n");
            break;
        case '\r':
            json.append("\\r");
            break;
        case '\t':
            json.append("\\t");
            break;
        case '\b':
            json.append("\\b");
            break;
        case '\f':
            json.append("\\f");
            break;
        default:
            if (ch < FIRST_PRINTABLE)
            {
                json.append(String.format("\\u%04x", (int) ch));
            }
            else
            {
                json.append(ch);
            }
            break;
        }
    }

    private KafkaA2aError()
    {
    }
}
