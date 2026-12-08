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
package io.aklivity.zilla.runtime.engine.internal.event;

import static org.junit.Assert.assertEquals;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import io.aklivity.zilla.runtime.engine.Configuration;

public class EngineEventContextTest
{
    private final List<String> formatted = new ArrayList<>();
    private final EngineEventFormatter formatter = new EngineEventFormatter(new Configuration());
    private final EngineEventContext events = new EngineEventContext(
        label -> label.length(),
        (typeId, buffer, index, length) -> formatted.add(formatter.format(buffer, index, length)),
        Clock.systemUTC());

    @Test
    public void shouldFormatBufferPoolExhausted()
    {
        events.bufferPoolExhausted(42L, 65536, 8, 16);

        assertEquals(List.of("Buffer pool exhausted for stream 42. Requested 65536 bytes with 8 of 16 slots acquired."),
            formatted);
    }
}
