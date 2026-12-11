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
import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class KafkaA2aErrorTest
{
    @Test
    public void shouldWriteErrorObject()
    {
        assertEquals("{\"code\":-32602,\"message\":\"Invalid params\"}",
            new String(KafkaA2aError.json(-32602, "Invalid params"), UTF_8));
    }

    @Test
    public void shouldWriteInvalidRequest()
    {
        assertEquals("{\"code\":-32600,\"message\":\"Invalid Request\"}",
            new String(KafkaA2aError.json(KafkaA2aError.INVALID_REQUEST_CODE, KafkaA2aError.INVALID_REQUEST_MESSAGE), UTF_8));
    }

    @Test
    public void shouldEscapeMessage()
    {
        assertEquals("{\"code\":1,\"message\":\"a\\\"b\\\\c\\nd\\re\\tf\\bg\\fh\\u0001i\"}",
            new String(KafkaA2aError.json(1, "a\"b\\c\nd\re\tf\bg\fh\u0001i"), UTF_8));
    }

    @Test
    public void shouldEncodeUtf8Message()
    {
        assertEquals("{\"code\":2,\"message\":\"café\"}",
            new String(KafkaA2aError.json(2, "café"), UTF_8));
    }

    @Test
    public void shouldWriteEmptyMessageWhenAbsent()
    {
        assertEquals("{\"code\":3,\"message\":\"\"}",
            new String(KafkaA2aError.json(3, null), UTF_8));
    }
}
