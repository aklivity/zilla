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
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class A2aKafkaPushConfigTest
{
    private final A2aKafkaPushConfig pushConfig = new A2aKafkaPushConfig();

    @Test
    public void shouldInspectAndRespond()
    {
        assertTrue(inspect("{\"taskId\":\"id-1\",\"configId\":\"c-1\",\"config\":{\"url\":\"https://example.com/hook\"," +
            "\"token\":\"tok-1\",\"authentication\":{\"scheme\":\"Bearer\",\"credentials\":\"cred-1\"}}}"));

        assertEquals("id-1", pushConfig.taskId);
        assertEquals("c-1", pushConfig.configId);
        assertEquals("https://example.com/hook", pushConfig.url);
        assertEquals("tok-1", pushConfig.token);
        assertEquals("Bearer", pushConfig.scheme);
        assertEquals("cred-1", pushConfig.credentials);
        assertEquals("{\"id\":\"c-1\",\"taskId\":\"id-1\",\"url\":\"https://example.com/hook\",\"token\":\"tok-1\"," +
            "\"authentication\":{\"scheme\":\"Bearer\",\"credentials\":\"cred-1\"}}",
            new String(pushConfig.response("other"), UTF_8));
    }

    @Test
    public void shouldOmitAbsentMembers()
    {
        assertTrue(inspect("{\"config\":{\"url\":\"https://example.com/hook\"}}"));

        assertNull(pushConfig.configId);
        assertEquals("{\"taskId\":\"id-1\",\"url\":\"https://example.com/hook\"}",
            new String(pushConfig.response("id-1"), UTF_8));
    }

    @Test
    public void shouldEscapeMembers()
    {
        assertTrue(inspect("{\"configId\":\"a\\\"b\\\\c\\n\"}"));

        assertEquals("{\"id\":\"a\\\"b\\\\c\\u000a\"}", new String(pushConfig.response(null), UTF_8));
    }

    @Test
    public void shouldRejectMalformed()
    {
        assertFalse(inspect("{\"config\":"));
    }

    @Test
    public void shouldRejectNonObject()
    {
        assertFalse(inspect("\"text\""));
    }

    private boolean inspect(
        String json)
    {
        final byte[] bytes = json.getBytes(UTF_8);
        return pushConfig.inspect(new UnsafeBufferEx(bytes), 0, bytes.length);
    }
}
