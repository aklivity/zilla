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
package io.aklivity.zilla.runtime.binding.fan.internal.bench;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.aklivity.zilla.runtime.binding.fan.internal.bench.FanServerBM.Fixture;

public class FanBenchOperationTest
{
    private static final int OPERATIONS = 50;

    @Test
    public void shouldFanOutToEveryMember() throws Exception
    {
        final Fixture fixture = new Fixture();
        fixture.members = 4;
        fixture.payload = 128;
        fixture.init();

        try
        {
            for (int operation = 0; operation < OPERATIONS; operation++)
            {
                fixture.fanout();
            }
            fixture.drain();

            assertEquals(OPERATIONS * 128L, fixture.sent());
            assertEquals("every member receives every message intact", OPERATIONS * 128L * 4, fixture.delivered());
        }
        finally
        {
            fixture.destroy();
        }
    }

    @Test
    public void shouldPublishToTarget() throws Exception
    {
        final Fixture fixture = new Fixture();
        fixture.members = 3;
        fixture.payload = 1024;
        fixture.init();

        try
        {
            for (int operation = 0; operation < OPERATIONS; operation++)
            {
                fixture.publish();
            }
            fixture.drain();

            assertEquals(OPERATIONS, fixture.receivedMessages());
            assertEquals("target receives every message intact", OPERATIONS * 1024L, fixture.received());
            assertTrue("no member receives what another published", fixture.delivered() == 0L);
        }
        finally
        {
            fixture.destroy();
        }
    }
}
