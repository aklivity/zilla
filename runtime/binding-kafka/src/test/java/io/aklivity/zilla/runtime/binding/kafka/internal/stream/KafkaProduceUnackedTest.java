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

import static io.aklivity.zilla.runtime.binding.kafka.internal.stream.KafkaProduceUnacked.NO_OFFSET;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class KafkaProduceUnackedTest
{
    @Test
    public void shouldNotAcknowledgeWhenNothingDelivered()
    {
        final KafkaProduceUnacked unacked = new KafkaProduceUnacked();

        assertEquals(NO_OFFSET, unacked.acknowledge(1024L));
        assertTrue(unacked.isEmpty());
    }

    @Test
    public void shouldAcknowledgeEntryWhenFullyAcknowledged()
    {
        final KafkaProduceUnacked unacked = new KafkaProduceUnacked();
        unacked.deliver(524L, 7L, 7L);

        assertEquals(7L, unacked.acknowledge(524L));
        assertTrue(unacked.isEmpty());
    }

    @Test
    public void shouldNotAcknowledgeEntryWhenPartiallyAcknowledged()
    {
        final KafkaProduceUnacked unacked = new KafkaProduceUnacked();
        unacked.deliver(524L, 7L, 7L);

        assertEquals(NO_OFFSET, unacked.acknowledge(523L));
        assertEquals(7L, unacked.acknowledge(524L));
    }

    @Test
    public void shouldAcknowledgeOnlyEntriesWithinAck()
    {
        final KafkaProduceUnacked unacked = new KafkaProduceUnacked();
        unacked.deliver(524L, 0L, 0L);
        unacked.deliver(1048L, 1L, 1L);
        unacked.deliver(1572L, 2L, 2L);

        assertEquals(0L, unacked.acknowledge(524L));
        assertEquals(NO_OFFSET, unacked.acknowledge(1047L));
        assertEquals(1L, unacked.acknowledge(1048L));
        assertEquals(2L, unacked.acknowledge(1572L));
        assertTrue(unacked.isEmpty());
    }

    @Test
    public void shouldAcknowledgeLastEntryOfAcknowledgedRange()
    {
        final KafkaProduceUnacked unacked = new KafkaProduceUnacked();
        unacked.deliver(524L, 3L, 3L);
        unacked.deliver(1048L, 4L, 4L);
        unacked.deliver(1572L, 5L, 5L);

        assertEquals(4L, unacked.acknowledge(1100L));
        assertEquals(5L, unacked.acknowledge(4096L));
    }

    @Test
    public void shouldNotAcknowledgeEntryAgain()
    {
        final KafkaProduceUnacked unacked = new KafkaProduceUnacked();
        unacked.deliver(524L, 0L, 0L);

        assertEquals(0L, unacked.acknowledge(524L));
        assertEquals(NO_OFFSET, unacked.acknowledge(524L));
    }

    @Test
    public void shouldPreserveOrderBeyondInitialCapacity()
    {
        final KafkaProduceUnacked unacked = new KafkaProduceUnacked();
        for (int offset = 0; offset < 1000; offset++)
        {
            unacked.deliver((offset + 1) * 100L, offset, offset);
        }

        assertEquals(499L, unacked.acknowledge(50_000L));
        assertEquals(999L, unacked.acknowledge(100_000L));
        assertTrue(unacked.isEmpty());
    }

    @Test
    public void shouldDiscardDeliveredEntriesWhenCleared()
    {
        final KafkaProduceUnacked unacked = new KafkaProduceUnacked();
        unacked.deliver(524L, 0L, 0L);
        unacked.deliver(1048L, 1L, 1L);

        unacked.clear();

        assertTrue(unacked.isEmpty());
        assertEquals(NO_OFFSET, unacked.acknowledge(1048L));
    }

    @Test
    public void shouldReportOldestOffsetUntilAcknowledged()
    {
        final KafkaProduceUnacked unacked = new KafkaProduceUnacked();
        assertEquals(NO_OFFSET, unacked.oldestOffset());

        unacked.deliver(524L, 3L, 3L);
        unacked.deliver(1048L, 4L, 4L);
        assertEquals(3L, unacked.oldestOffset());

        unacked.acknowledge(524L);
        assertEquals(4L, unacked.oldestOffset());

        unacked.acknowledge(1048L);
        assertEquals(NO_OFFSET, unacked.oldestOffset());
    }

    @Test
    public void shouldReportIndexOfLastAcknowledgedEntry()
    {
        final KafkaProduceUnacked unacked = new KafkaProduceUnacked();
        assertEquals(NO_OFFSET, unacked.acknowledgedIndex());

        unacked.deliver(524L, 3L, 10L);
        unacked.deliver(1048L, 5L, 11L);
        unacked.deliver(1572L, 6L, 14L);

        unacked.acknowledge(1048L);
        assertEquals(11L, unacked.acknowledgedIndex());

        unacked.acknowledge(1048L);
        assertEquals(NO_OFFSET, unacked.acknowledgedIndex());

        unacked.acknowledge(1572L);
        assertEquals(14L, unacked.acknowledgedIndex());
    }
}
