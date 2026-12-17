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
package io.aklivity.zilla.runtime.binding.sse.kafka.internal.bench;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.aklivity.zilla.runtime.binding.sse.kafka.internal.bench.SseKafkaProxyBM.DeliverFixture;
import io.aklivity.zilla.runtime.binding.sse.kafka.internal.bench.SseKafkaProxyBM.HandshakeFixture;

public class SseKafkaBenchOperationTest
{
    private static final int OPERATIONS = 200;

    @Test
    public void shouldDeliverEventsWithKeyAndEtagIds() throws Exception
    {
        final DeliverFixture fixture = new DeliverFixture();
        fixture.subscribers = 10;
        fixture.inflight = 4;
        fixture.payload = 1024;
        fixture.eventId = "key";
        fixture.ackDelayMillis = 0L;
        fixture.init();

        try
        {
            fixture.run(OPERATIONS);

            assertEquals(10, fixture.stub().opened());
            assertEquals(0, fixture.stub().unexpected());
        }
        finally
        {
            fixture.destroy();
        }
    }

    @Test
    public void shouldDeliverEventsWithProgressIdsAndDelay() throws Exception
    {
        final DeliverFixture fixture = new DeliverFixture();
        fixture.subscribers = 3;
        fixture.inflight = 1;
        fixture.payload = 16;
        fixture.eventId = "progress";
        fixture.ackDelayMillis = 1L;
        fixture.init();

        try
        {
            fixture.run(20);

            assertEquals(3, fixture.stub().opened());
            assertEquals(0, fixture.stub().unexpected());
        }
        finally
        {
            fixture.destroy();
        }
    }

    @Test
    public void shouldCompleteHandshakes() throws Exception
    {
        final HandshakeFixture fixture = new HandshakeFixture();
        fixture.depth = 8;
        fixture.mode = "plain";
        fixture.ackDelayMillis = 0L;
        fixture.init();

        try
        {
            fixture.run(OPERATIONS);

            assertEquals(0, fixture.stub().unexpected());
            assertEquals(0, fixture.stub().filtered());
            assertEquals(0, fixture.stub().resumed());
        }
        finally
        {
            fixture.destroy();
        }
    }

    @Test
    public void shouldCompleteHandshakesWithFilters() throws Exception
    {
        final HandshakeFixture fixture = new HandshakeFixture();
        fixture.depth = 8;
        fixture.mode = "filters";
        fixture.ackDelayMillis = 0L;
        fixture.init();

        try
        {
            fixture.run(OPERATIONS);

            assertEquals(0, fixture.stub().unexpected());
            assertEquals(fixture.stub().opened(), fixture.stub().filtered());
        }
        finally
        {
            fixture.destroy();
        }
    }

    @Test
    public void shouldCompleteHandshakesResuming() throws Exception
    {
        final HandshakeFixture fixture = new HandshakeFixture();
        fixture.depth = 8;
        fixture.mode = "resume";
        fixture.ackDelayMillis = 0L;
        fixture.init();

        try
        {
            fixture.run(OPERATIONS);

            assertEquals(0, fixture.stub().unexpected());
            assertEquals(fixture.stub().opened(), fixture.stub().resumed());
        }
        finally
        {
            fixture.destroy();
        }
    }
}
