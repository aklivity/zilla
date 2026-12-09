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
package io.aklivity.zilla.runtime.engine.test;

import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_BUFFER_SPAN_CAPACITY;
import static org.junit.Assert.assertEquals;

import org.junit.Rule;
import org.junit.Test;

public class EngineRuleTest
{
    @Rule
    public final EngineRule engine = new EngineRule()
        .directory("target/engine-itests")
        .clean();

    @Test
    public void shouldNotFailToCleanMissingDirectory() throws Exception
    {
    }

    @Test
    public void shouldDefaultBufferPropertyFromSystemProperty() throws Exception
    {
        System.setProperty("zilla.engine.buffer.pool.overflow.capacity", "1234567");
        try
        {
            final EngineRule rule = new EngineRule();

            assertEquals(1234567, rule.configuration().bufferPoolOverflowCapacity());
        }
        finally
        {
            System.clearProperty("zilla.engine.buffer.pool.overflow.capacity");
        }
    }

    @Test
    public void shouldPreferExplicitBufferPropertyOverSystemProperty() throws Exception
    {
        System.setProperty("zilla.engine.buffer.span.capacity", "2097152");
        try
        {
            final EngineRule rule = new EngineRule()
                .configure(ENGINE_BUFFER_SPAN_CAPACITY, 524288);

            assertEquals(524288, rule.configuration().bufferSpanCapacity());
        }
        finally
        {
            System.clearProperty("zilla.engine.buffer.span.capacity");
        }
    }

    @Test
    public void shouldIgnoreUnrelatedSystemProperty() throws Exception
    {
        System.setProperty("zilla.engine.events.buffer.capacity", "1048576");
        try
        {
            final EngineRule rule = new EngineRule();

            assertEquals(4 * 64 * 1024, rule.configuration().eventsBufferCapacity());
        }
        finally
        {
            System.clearProperty("zilla.engine.events.buffer.capacity");
        }
    }
}
