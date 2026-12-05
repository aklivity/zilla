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

import org.agrona.collections.IntArrayList;
import org.junit.Test;

import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream.MqttKafkaPublishMetadata.KafkaOffsetMetadata;

public class MqttKafkaOffsetMetadataTest
{
    @Test
    public void shouldResetNextSeqToAcknowledgedWhenRollingBackUnacknowledged()
    {
        final KafkaOffsetMetadata messages = new KafkaOffsetMetadata("mqtt-messages", 100L, (short) 5);
        messages.addPacketId(1);
        messages.addPacketId(2);
        messages.addPacketId(3);
        messages.addUnackedPacketId(2);
        messages.addUnackedPacketId(3);

        final int count = messages.rollbackUnacknowledged(null, packetId -> {}, packetId -> {});

        assertEquals(2, count);
        assertEquals(1, messages.packetIdCount());
        assertEquals(1, messages.packetIdAt(0));
        assertEquals(messages.sequence + 1, messages.nextSeq());
        assertFalse(messages.isUnackedPacketId(2) || messages.isUnackedPacketId(3));
    }

    @Test
    public void shouldKeepSequenceWhenNothingUnacknowledged()
    {
        final KafkaOffsetMetadata messages = new KafkaOffsetMetadata("mqtt-messages", 100L, (short) 5);
        messages.addPacketId(1);

        final long expected = messages.nextSeq();

        final int count = messages.rollbackUnacknowledged(null, packetId -> {}, packetId -> {});

        assertEquals(0, count);
        assertEquals(expected, messages.nextSeq());
        assertEquals(1, messages.packetIdCount());
    }

    @Test
    public void shouldReportRolledBackPacketIdsInSendOrder()
    {
        final KafkaOffsetMetadata messages = new KafkaOffsetMetadata("mqtt-messages", 100L, (short) 5);
        messages.addPacketId(4);
        messages.addPacketId(5);
        messages.addPacketId(6);
        messages.addUnackedPacketId(5);
        messages.addUnackedPacketId(6);

        final IntArrayList rolledBack = new IntArrayList();

        messages.rollbackUnacknowledged(null, rolledBack::add, packetId -> {});

        assertEquals(2, rolledBack.size());
        assertEquals(5, rolledBack.getInt(0));
        assertEquals(6, rolledBack.getInt(1));
    }

    @Test
    public void shouldRollBackMessagesWhenOnlyRetainedIsUnacknowledged()
    {
        final KafkaOffsetMetadata messages = new KafkaOffsetMetadata("mqtt-messages", 100L, (short) 5);
        messages.addPacketId(1);
        messages.addPacketId(2);
        messages.addPacketId(3);

        final KafkaOffsetMetadata retained = new KafkaOffsetMetadata("mqtt-retained", 100L, (short) 5);
        retained.addPacketId(2);
        retained.addUnackedPacketId(2);

        final IntArrayList messagesRolledBack = new IntArrayList();
        final IntArrayList retainedRolledBack = new IntArrayList();

        final int count = messages.rollbackUnacknowledged(retained, messagesRolledBack::add, retainedRolledBack::add);

        assertEquals(2, count);
        assertEquals(1, messages.packetIdCount());
        assertEquals(1, messages.packetIdAt(0));
        assertEquals(2, messagesRolledBack.getInt(0));
        assertEquals(3, messagesRolledBack.getInt(1));
        assertEquals(0, retained.packetIdCount());
        assertEquals(1, retainedRolledBack.size());
        assertEquals(2, retainedRolledBack.getInt(0));
        assertEquals(retained.sequence, retained.nextSeq());
    }

    @Test
    public void shouldRollBackRetainedPacketsAfterUnacknowledgedMessages()
    {
        final KafkaOffsetMetadata messages = new KafkaOffsetMetadata("mqtt-messages", 100L, (short) 5);
        messages.addPacketId(1);
        messages.addPacketId(2);
        messages.addPacketId(3);
        messages.addUnackedPacketId(2);
        messages.addUnackedPacketId(3);

        final KafkaOffsetMetadata retained = new KafkaOffsetMetadata("mqtt-retained", 100L, (short) 5);
        retained.addPacketId(1);
        retained.addPacketId(3);

        final IntArrayList retainedRolledBack = new IntArrayList();

        messages.rollbackUnacknowledged(retained, packetId -> {}, retainedRolledBack::add);

        assertEquals(1, messages.packetIdCount());
        assertEquals(1, retained.packetIdCount());
        assertEquals(1, retained.packetIdAt(0));
        assertEquals(1, retainedRolledBack.size());
        assertEquals(3, retainedRolledBack.getInt(0));
        assertEquals(retained.sequence + 1, retained.nextSeq());
    }

    @Test
    public void shouldKeepAcknowledgedPacketsOnBothTopics()
    {
        final KafkaOffsetMetadata messages = new KafkaOffsetMetadata("mqtt-messages", 100L, (short) 5);
        messages.addPacketId(1);
        messages.addPacketId(2);
        messages.addUnackedPacketId(2);

        final KafkaOffsetMetadata retained = new KafkaOffsetMetadata("mqtt-retained", 100L, (short) 5);
        retained.addPacketId(1);

        messages.rollbackUnacknowledged(retained, packetId -> {}, packetId -> {});

        assertEquals(1, messages.packetIdCount());
        assertEquals(1, retained.packetIdCount());
        assertEquals(1, retained.packetIdAt(0));
    }
}
