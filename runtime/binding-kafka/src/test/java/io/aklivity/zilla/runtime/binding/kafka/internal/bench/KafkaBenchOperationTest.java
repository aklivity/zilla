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
package io.aklivity.zilla.runtime.binding.kafka.internal.bench;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.aklivity.zilla.runtime.binding.kafka.internal.bench.KafkaCacheServerBM.Consuming;
import io.aklivity.zilla.runtime.binding.kafka.internal.bench.KafkaClientPoolBM.Fetching;
import io.aklivity.zilla.runtime.binding.kafka.internal.bench.KafkaClientPoolBM.Producing;

public class KafkaBenchOperationTest
{
    private static final int RECORDS = 40;

    @Test
    public void shouldProduceThroughClientBinding() throws Exception
    {
        final Producing fixture = new Producing();
        fixture.payloadBytes = 1024;
        fixture.outstanding = 16;
        fixture.stubDelayMicros = 0L;
        fixture.init();

        try
        {
            fixture.run(RECORDS);

            assertTrue("produce requests reached the broker", fixture.stub().requests() > 0);
            assertTrue("every record acknowledged", fixture.acknowledged() >= RECORDS);
            assertEquals("every acknowledged record was in a request the broker decoded",
                fixture.acknowledged(), fixture.stub().producedRecords());
            assertEquals("record values reach the broker intact",
                fixture.acknowledged() * 1024L, fixture.stub().producedValueBytes());
        }
        finally
        {
            fixture.destroy();
        }
    }

    @Test
    public void shouldProduceOneRecordPerRequest() throws Exception
    {
        final Producing fixture = new Producing();
        fixture.payloadBytes = 100;
        fixture.outstanding = 1;
        fixture.stubDelayMicros = 0L;
        fixture.init();

        try
        {
            fixture.run(RECORDS);

            assertEquals(fixture.acknowledged(), fixture.stub().producedRequests());
            assertEquals(fixture.acknowledged(), fixture.stub().producedRecords());
        }
        finally
        {
            fixture.destroy();
        }
    }

    @Test
    public void shouldFetchBatchesThroughClientBinding() throws Exception
    {
        final Fetching fixture = new Fetching();
        fixture.payloadBytes = 1024;
        fixture.recordsPerBatch = 16;
        fixture.stubDelayMicros = 0L;
        fixture.init();

        try
        {
            fixture.run(RECORDS);

            assertTrue("every record delivered", fixture.delivered() >= RECORDS);
            assertEquals("record values reach the application intact",
                fixture.delivered() * 1024L, fixture.deliveredBytes());
            assertEquals("binding resumes each fetch at the next offset", 0L, fixture.stub().fetchOffsetMismatches());
            assertTrue("batches are served in whole", fixture.stub().fetchedRecords() >= fixture.delivered());
        }
        finally
        {
            fixture.destroy();
        }
    }

    @Test
    public void shouldFetchSingleRecordBatches() throws Exception
    {
        final Fetching fixture = new Fetching();
        fixture.payloadBytes = 100;
        fixture.recordsPerBatch = 1;
        fixture.stubDelayMicros = 0L;
        fixture.init();

        try
        {
            fixture.run(RECORDS);

            assertTrue("every record delivered", fixture.delivered() >= RECORDS);
            assertEquals(fixture.delivered() * 100L, fixture.deliveredBytes());
            assertEquals(0L, fixture.stub().fetchOffsetMismatches());
        }
        finally
        {
            fixture.destroy();
        }
    }

    @Test
    public void shouldConsumeFromCache() throws Exception
    {
        final Consuming fixture = new Consuming();
        fixture.partitions = 2;
        fixture.payloadBytes = 100;
        fixture.stubDelayMicros = 0L;
        fixture.outstanding = 16;
        fixture.members = 2;
        fixture.init();

        try
        {
            fixture.run(RECORDS);

            assertTrue("every record produced, acknowledged and populated", fixture.stub().populated() >= RECORDS);
            assertTrue("every member read every record", fixture.consumed() >= RECORDS * 2L);
            assertEquals("record values read back intact", fixture.consumed() * 100L, fixture.consumedBytes());
        }
        finally
        {
            fixture.destroy();
        }
    }
}
