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
package io.aklivity.zilla.runtime.binding.kafka.internal.stream;

import static io.aklivity.zilla.runtime.binding.kafka.internal.stream.KafkaProduceInFlight.NO_OFFSET;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class KafkaProduceInFlightTest
{
    @Test
    public void shouldNotAcknowledgeWhenNothingDelivered()
    {
        final KafkaProduceInFlight inFlight = new KafkaProduceInFlight();

        assertEquals(NO_OFFSET, inFlight.acknowledge(1024L));
        assertTrue(inFlight.isEmpty());
    }

    @Test
    public void shouldAcknowledgeEntryWhenFullyAcknowledged()
    {
        final KafkaProduceInFlight inFlight = new KafkaProduceInFlight();
        inFlight.deliver(524L, 7L, 7L);

        assertEquals(7L, inFlight.acknowledge(524L));
        assertTrue(inFlight.isEmpty());
    }

    @Test
    public void shouldNotAcknowledgeEntryWhenPartiallyAcknowledged()
    {
        final KafkaProduceInFlight inFlight = new KafkaProduceInFlight();
        inFlight.deliver(524L, 7L, 7L);

        assertEquals(NO_OFFSET, inFlight.acknowledge(523L));
        assertEquals(7L, inFlight.acknowledge(524L));
    }

    @Test
    public void shouldAcknowledgeOnlyEntriesWithinAcknowledgedSequence()
    {
        final KafkaProduceInFlight inFlight = new KafkaProduceInFlight();
        inFlight.deliver(524L, 0L, 0L);
        inFlight.deliver(1048L, 1L, 1L);
        inFlight.deliver(1572L, 2L, 2L);

        assertEquals(0L, inFlight.acknowledge(524L));
        assertEquals(NO_OFFSET, inFlight.acknowledge(1047L));
        assertEquals(1L, inFlight.acknowledge(1048L));
        assertEquals(2L, inFlight.acknowledge(1572L));
        assertTrue(inFlight.isEmpty());
    }

    @Test
    public void shouldAcknowledgeLastEntryOfAcknowledgedRange()
    {
        final KafkaProduceInFlight inFlight = new KafkaProduceInFlight();
        inFlight.deliver(524L, 3L, 3L);
        inFlight.deliver(1048L, 4L, 4L);
        inFlight.deliver(1572L, 5L, 5L);

        assertEquals(4L, inFlight.acknowledge(1100L));
        assertEquals(5L, inFlight.acknowledge(4096L));
    }

    @Test
    public void shouldNotAcknowledgeEntryAgain()
    {
        final KafkaProduceInFlight inFlight = new KafkaProduceInFlight();
        inFlight.deliver(524L, 0L, 0L);

        assertEquals(0L, inFlight.acknowledge(524L));
        assertEquals(NO_OFFSET, inFlight.acknowledge(524L));
    }

    @Test
    public void shouldPreserveOrderBeyondInitialCapacity()
    {
        final KafkaProduceInFlight inFlight = new KafkaProduceInFlight();
        for (int offset = 0; offset < 1000; offset++)
        {
            inFlight.deliver((offset + 1) * 100L, offset, offset);
        }

        assertEquals(499L, inFlight.acknowledge(50_000L));
        assertEquals(999L, inFlight.acknowledge(100_000L));
        assertTrue(inFlight.isEmpty());
    }

    @Test
    public void shouldDiscardDeliveredEntriesWhenCleared()
    {
        final KafkaProduceInFlight inFlight = new KafkaProduceInFlight();
        inFlight.deliver(524L, 0L, 0L);
        inFlight.deliver(1048L, 1L, 1L);

        inFlight.clear();

        assertTrue(inFlight.isEmpty());
        assertEquals(NO_OFFSET, inFlight.acknowledge(1048L));
    }

    @Test
    public void shouldReportOldestOffsetUntilAcknowledged()
    {
        final KafkaProduceInFlight inFlight = new KafkaProduceInFlight();
        assertEquals(NO_OFFSET, inFlight.oldestOffset());

        inFlight.deliver(524L, 3L, 3L);
        inFlight.deliver(1048L, 4L, 4L);
        assertEquals(3L, inFlight.oldestOffset());

        inFlight.acknowledge(524L);
        assertEquals(4L, inFlight.oldestOffset());

        inFlight.acknowledge(1048L);
        assertEquals(NO_OFFSET, inFlight.oldestOffset());
    }

    @Test
    public void shouldReportIndexOfLastAcknowledgedEntry()
    {
        final KafkaProduceInFlight inFlight = new KafkaProduceInFlight();
        assertEquals(NO_OFFSET, inFlight.acknowledgedIndex());

        inFlight.deliver(524L, 3L, 10L);
        inFlight.deliver(1048L, 5L, 11L);
        inFlight.deliver(1572L, 6L, 14L);

        inFlight.acknowledge(1048L);
        assertEquals(11L, inFlight.acknowledgedIndex());

        inFlight.acknowledge(1048L);
        assertEquals(NO_OFFSET, inFlight.acknowledgedIndex());

        inFlight.acknowledge(1572L);
        assertEquals(14L, inFlight.acknowledgedIndex());
    }
}
