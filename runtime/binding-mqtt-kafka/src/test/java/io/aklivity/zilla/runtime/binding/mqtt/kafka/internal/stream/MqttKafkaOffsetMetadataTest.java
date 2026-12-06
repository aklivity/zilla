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
package io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.agrona.collections.IntArrayList;
import org.junit.Test;

import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream.MqttKafkaPublishMetadata.KafkaOffsetMetadata;

public class MqttKafkaOffsetMetadataTest
{
    private final MqttKafkaInflightPackets inflight = new MqttKafkaInflightPackets();

    @Test
    public void shouldResetNextSeqToAcknowledgedWhenRollingBackUnacknowledged()
    {
        final KafkaOffsetMetadata messages = metadata("mqtt-messages");
        messages.restorePacketId(1);
        messages.addPacketId(2);
        messages.addPacketId(3);

        final int count = messages.rollbackUnacknowledged(null, packetId -> {}, packetId -> {});

        assertEquals(2, count);
        assertEquals(1, messages.packetIdCount());
        assertEquals(ids(1), packetIds(messages));
        assertEquals(messages.sequence + 1, messages.nextSeq());
        assertFalse(messages.isUnackedPacketId(2));
        assertFalse(messages.isUnackedPacketId(3));
    }

    @Test
    public void shouldKeepSequenceWhenNothingUnacknowledged()
    {
        final KafkaOffsetMetadata messages = metadata("mqtt-messages");
        messages.restorePacketId(1);

        final long expected = messages.nextSeq();

        final int count = messages.rollbackUnacknowledged(null, packetId -> {}, packetId -> {});

        assertEquals(0, count);
        assertEquals(expected, messages.nextSeq());
        assertEquals(1, messages.packetIdCount());
    }

    @Test
    public void shouldReportRolledBackPacketIdsInSendOrder()
    {
        final KafkaOffsetMetadata messages = metadata("mqtt-messages");
        messages.restorePacketId(4);
        messages.addPacketId(5);
        messages.addPacketId(6);

        final IntArrayList rolledBack = new IntArrayList();

        messages.rollbackUnacknowledged(null, rolledBack::add, packetId -> {});

        assertEquals(ids(5, 6), rolledBack);
    }

    @Test
    public void shouldRollBackMessagesWhenOnlyRetainedIsUnacknowledged()
    {
        final KafkaOffsetMetadata messages = metadata("mqtt-messages");
        messages.restorePacketId(1);
        messages.restorePacketId(2);
        messages.restorePacketId(3);

        final KafkaOffsetMetadata retained = metadata("mqtt-retained");
        retained.addPacketId(2);

        final IntArrayList messagesRolledBack = new IntArrayList();
        final IntArrayList retainedRolledBack = new IntArrayList();

        final int count = messages.rollbackUnacknowledged(retained, messagesRolledBack::add, retainedRolledBack::add);

        assertEquals(2, count);
        assertEquals(ids(1), packetIds(messages));
        assertEquals(ids(2, 3), messagesRolledBack);
        assertEquals(0, retained.packetIdCount());
        assertEquals(ids(2), retainedRolledBack);
        assertEquals(retained.sequence, retained.nextSeq());
    }

    @Test
    public void shouldRollBackRetainedPacketsAfterUnacknowledgedMessages()
    {
        final KafkaOffsetMetadata messages = metadata("mqtt-messages");
        messages.restorePacketId(1);
        messages.addPacketId(2);
        messages.addPacketId(3);

        final KafkaOffsetMetadata retained = metadata("mqtt-retained");
        retained.restorePacketId(1);
        retained.restorePacketId(3);

        final IntArrayList retainedRolledBack = new IntArrayList();

        messages.rollbackUnacknowledged(retained, packetId -> {}, retainedRolledBack::add);

        assertEquals(1, messages.packetIdCount());
        assertEquals(ids(1), packetIds(retained));
        assertEquals(ids(3), retainedRolledBack);
        assertEquals(retained.sequence + 1, retained.nextSeq());
    }

    @Test
    public void shouldKeepAcknowledgedPacketsOnBothTopics()
    {
        final KafkaOffsetMetadata messages = metadata("mqtt-messages");
        messages.restorePacketId(1);
        messages.addPacketId(2);

        final KafkaOffsetMetadata retained = metadata("mqtt-retained");
        retained.restorePacketId(1);

        messages.rollbackUnacknowledged(retained, packetId -> {}, packetId -> {});

        assertEquals(ids(1), packetIds(messages));
        assertEquals(ids(1), packetIds(retained));
    }

    @Test
    public void shouldRollBackNothingWhenNoPacketsAreInFlight()
    {
        final KafkaOffsetMetadata messages = metadata("mqtt-messages");
        final KafkaOffsetMetadata retained = metadata("mqtt-retained");
        retained.addPacketId(7);

        final int count = messages.rollbackUnacknowledged(retained, packetId -> {}, packetId -> {});

        assertEquals(0, count);
        assertEquals(ids(7), packetIds(retained));
    }

    @Test
    public void shouldCountEveryPacketInFlightTowardsNextSeq()
    {
        final KafkaOffsetMetadata messages = metadata("mqtt-messages");
        final long acknowledged = messages.nextSeq();

        messages.addPacketId(1);
        messages.restorePacketId(2);

        assertEquals(acknowledged + 2, messages.nextSeq());
        assertEquals(2, messages.packetIdCount());
    }

    @Test
    public void shouldKeepSendOrderWhenReleasingMiddlePacket()
    {
        final KafkaOffsetMetadata messages = metadata("mqtt-messages");
        messages.addPacketId(11);
        messages.addPacketId(12);
        messages.addPacketId(13);

        messages.removePacketId(12);

        assertEquals(ids(11, 13), packetIds(messages));
        assertEquals(2, messages.packetIdCount());

        messages.addPacketId(14);

        assertEquals(ids(11, 13, 14), packetIds(messages));
    }

    @Test
    public void shouldKeepSendOrderWhenReleasingFirstAndLastPackets()
    {
        final KafkaOffsetMetadata messages = metadata("mqtt-messages");
        messages.addPacketId(1);
        messages.addPacketId(2);
        messages.addPacketId(3);

        messages.removePacketId(1);
        messages.removePacketId(3);
        messages.addPacketId(4);

        assertEquals(ids(2, 4), packetIds(messages));
    }

    @Test
    public void shouldIgnoreReleaseOfPacketNotInFlight()
    {
        final KafkaOffsetMetadata messages = metadata("mqtt-messages");
        messages.addPacketId(1);

        messages.removePacketId(2);
        messages.acknowledgePacketId(2);

        assertEquals(ids(1), packetIds(messages));
        assertTrue(messages.isUnackedPacketId(1));
    }

    @Test
    public void shouldKeepPartitionsIndependentWhenSharingInflightPackets()
    {
        final KafkaOffsetMetadata messages = metadata("mqtt-messages");
        final KafkaOffsetMetadata retained = metadata("mqtt-retained");

        messages.addPacketId(1);
        retained.addPacketId(1);
        messages.addPacketId(2);
        retained.addPacketId(3);
        messages.removePacketId(1);

        assertEquals(ids(2), packetIds(messages));
        assertEquals(ids(1, 3), packetIds(retained));
    }

    @Test
    public void shouldReportOnlyAcknowledgedPacketsInSendOrder()
    {
        final KafkaOffsetMetadata messages = metadata("mqtt-messages");
        messages.addPacketId(1);
        messages.addPacketId(2);
        messages.addPacketId(3);

        messages.acknowledgePacketId(3);
        messages.acknowledgePacketId(1);

        final IntArrayList acknowledged = new IntArrayList();
        messages.forEachAcknowledgedPacketId(acknowledged::add);

        assertEquals(ids(1, 3), acknowledged);
        assertTrue(messages.isUnackedPacketId(2));
        assertFalse(messages.isUnackedPacketId(1));
    }

    @Test
    public void shouldReuseReleasedPacketsAcrossManyPackets()
    {
        final KafkaOffsetMetadata messages = metadata("mqtt-messages");
        final KafkaOffsetMetadata retained = metadata("mqtt-retained");

        for (int packetId = 1; packetId <= 200; packetId++)
        {
            messages.addPacketId(packetId);
            retained.addPacketId(packetId);
        }

        for (int packetId = 1; packetId <= 200; packetId++)
        {
            messages.removePacketId(packetId);
            retained.removePacketId(packetId);
            messages.addPacketId(1000 + packetId);
            retained.addPacketId(1000 + packetId);
        }

        final IntArrayList expected = new IntArrayList();
        for (int packetId = 1001; packetId <= 1200; packetId++)
        {
            expected.add(packetId);
        }

        assertEquals(expected, packetIds(messages));
        assertEquals(expected, packetIds(retained));
        assertEquals(200, messages.packetIdCount());
    }

    @Test
    public void shouldReleasePacketsOfRolledBackPartitionForReuse()
    {
        final KafkaOffsetMetadata messages = metadata("mqtt-messages");
        final KafkaOffsetMetadata retained = metadata("mqtt-retained");

        for (int round = 0; round < 50; round++)
        {
            for (int packetId = 1; packetId <= 100; packetId++)
            {
                messages.addPacketId(packetId);
                retained.addPacketId(packetId);
            }

            messages.rollbackUnacknowledged(retained, packetId -> {}, packetId -> {});
        }

        retained.addPacketId(5);
        messages.addPacketId(6);

        assertEquals(ids(5), packetIds(retained));
        assertEquals(ids(6), packetIds(messages));
        assertEquals(1, messages.packetIdCount());
    }

    private KafkaOffsetMetadata metadata(
        String topic)
    {
        return new KafkaOffsetMetadata(inflight, topic, 100L, (short) 5);
    }

    private static IntArrayList ids(
        int... values)
    {
        final IntArrayList ids = new IntArrayList();
        for (int value : values)
        {
            ids.add(value);
        }
        return ids;
    }

    private static IntArrayList packetIds(
        KafkaOffsetMetadata metadata)
    {
        final IntArrayList packetIds = new IntArrayList();
        metadata.forEachPacketId(packetIds::add);
        return packetIds;
    }
}
