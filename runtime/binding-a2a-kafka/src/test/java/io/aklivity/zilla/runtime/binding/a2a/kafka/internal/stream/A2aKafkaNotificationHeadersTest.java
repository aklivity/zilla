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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaCorrelationConfig;

public class A2aKafkaNotificationHeadersTest
{
    private final A2aKafkaNotificationHeaders headers =
        new A2aKafkaNotificationHeaders(A2aKafkaCorrelationConfig.builder().build());

    @Test
    public void shouldSplitPushIdAtSeparator()
    {
        headers.pushId("test:a2a0/scoped-1");

        assertEquals("test:a2a0", headers.pushReplyTo);
        assertEquals("scoped-1", headers.pushCorrelationId);
    }

    @Test
    public void shouldSplitPushIdAtLastSeparator()
    {
        headers.pushId("test:a2a/0/scoped-1");

        assertEquals("test:a2a/0", headers.pushReplyTo);
        assertEquals("scoped-1", headers.pushCorrelationId);
    }

    @Test
    public void shouldNotSplitPushIdWithoutSeparator()
    {
        headers.pushId("scoped-1");

        assertNull(headers.pushReplyTo);
        assertNull(headers.pushCorrelationId);
    }

    @Test
    public void shouldNotSplitPushIdWithEmptyParts()
    {
        headers.pushId("/scoped-1");

        assertNull(headers.pushReplyTo);
        assertNull(headers.pushCorrelationId);

        headers.pushId("test:a2a0/");

        assertNull(headers.pushReplyTo);
        assertNull(headers.pushCorrelationId);
    }
}
