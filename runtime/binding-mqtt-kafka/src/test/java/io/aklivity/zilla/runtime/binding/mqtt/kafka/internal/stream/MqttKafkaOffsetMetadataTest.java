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
import static org.junit.Assert.assertTrue;

import org.agrona.collections.IntArrayList;
import org.junit.Test;

import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream.MqttKafkaPublishMetadata.KafkaOffsetMetadata;

public class MqttKafkaOffsetMetadataTest
{
    @Test
    public void shouldResetNextSequenceToAcknowledgedWhenRollingBackUnacknowledged()
    {
        final KafkaOffsetMetadata metadata = new KafkaOffsetMetadata("sensor/one", 100L, (short) 5);
        metadata.packetIds.add(1);
        metadata.packetIds.add(2);
        metadata.packetIds.add(3);
        metadata.unackedPacketIds.addInt(2);
        metadata.unackedPacketIds.addInt(3);

        metadata.rollbackUnacknowledged(packetId -> {});

        assertEquals(1, metadata.packetIds.size());
        assertEquals(1, metadata.packetIds.getInt(0));
        assertEquals(metadata.sequence + 1, metadata.nextSequence());
        assertTrue(metadata.unackedPacketIds.isEmpty());
    }

    @Test
    public void shouldKeepSequenceWhenNothingUnacknowledged()
    {
        final KafkaOffsetMetadata metadata = new KafkaOffsetMetadata("sensor/one", 100L, (short) 5);
        metadata.packetIds.add(1);

        final long expected = metadata.nextSequence();

        metadata.rollbackUnacknowledged(packetId -> {});

        assertEquals(expected, metadata.nextSequence());
        assertEquals(1, metadata.packetIds.size());
    }

    @Test
    public void shouldReportRolledBackPacketIdsInSendOrder()
    {
        final KafkaOffsetMetadata metadata = new KafkaOffsetMetadata("sensor/one", 100L, (short) 5);
        metadata.packetIds.add(4);
        metadata.packetIds.add(5);
        metadata.packetIds.add(6);
        metadata.unackedPacketIds.addInt(5);
        metadata.unackedPacketIds.addInt(6);

        final IntArrayList rolledBack = new IntArrayList();

        metadata.rollbackUnacknowledged(rolledBack::add);

        assertEquals(2, rolledBack.size());
        assertEquals(5, rolledBack.getInt(0));
        assertEquals(6, rolledBack.getInt(1));
    }
}
