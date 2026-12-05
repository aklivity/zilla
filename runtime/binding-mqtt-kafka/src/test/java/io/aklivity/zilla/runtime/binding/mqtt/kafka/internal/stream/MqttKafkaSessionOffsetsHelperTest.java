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

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;

import org.agrona.collections.IntArrayList;
import org.agrona.collections.Long2LongHashMap;
import org.agrona.collections.Long2ObjectHashMap;
import org.junit.Test;

import com.sun.management.ThreadMXBean;

import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream.MqttKafkaPublishMetadata.KafkaOffsetMetadata;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream.MqttKafkaPublishMetadata.KafkaSessionOffsetsHelper;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.stream.MqttKafkaPublishMetadata.KafkaTopicPartitions;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttKafkaSessionOffsetsFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class MqttKafkaSessionOffsetsHelperTest
{
    @Test
    public void shouldRoundTripSessionOffsets()
    {
        final KafkaSessionOffsetsHelper helper = new KafkaSessionOffsetsHelper(new UnsafeBufferEx(new byte[2048]));

        final List<KafkaOffsetMetadata> input = new ArrayList<>();

        final IntArrayList packetIds0 = new IntArrayList();
        packetIds0.add(1);
        packetIds0.add(2);
        packetIds0.add(3);
        final KafkaOffsetMetadata entry0 = new KafkaOffsetMetadata("sensor/one", 100L, (short) 5, packetIds0);
        entry0.sequence = 42L;
        entry0.partitionId = 0;
        entry0.producerSequence = 7;
        input.add(entry0);

        final IntArrayList packetIds1 = new IntArrayList();
        final KafkaOffsetMetadata entry1 = new KafkaOffsetMetadata("sensor/two", 200L, (short) 6, packetIds1);
        entry1.sequence = 99L;
        entry1.partitionId = 3;
        entry1.producerSequence = 0;
        input.add(entry1);

        final IntArrayList packetIds2 = new IntArrayList();
        packetIds2.add(11);
        packetIds2.add(22);
        final KafkaOffsetMetadata entry2 = new KafkaOffsetMetadata("sensor/three", 300L, (short) 7, packetIds2);
        entry2.sequence = 1234567890123L;
        entry2.partitionId = 9;
        entry2.producerSequence = 15;
        input.add(entry2);

        final MqttKafkaSessionOffsetsFW encoded = helper.encode(input);

        final MqttKafkaSessionOffsetsFW sessionOffsetsRO = new MqttKafkaSessionOffsetsFW();
        sessionOffsetsRO.wrap(encoded.buffer(), encoded.offset(), encoded.limit());

        assertEquals(1, sessionOffsetsRO.version());

        final List<KafkaOffsetMetadata> output = helper.decode(sessionOffsetsRO);

        assertEquals(input.size(), output.size());
        for (int i = 0; i < input.size(); i++)
        {
            final KafkaOffsetMetadata expected = input.get(i);
            final KafkaOffsetMetadata actual = output.get(i);

            assertEquals(expected.topic, actual.topic);
            assertEquals(expected.partitionId, actual.partitionId);
            assertEquals(expected.sequence, actual.sequence);
            assertEquals(expected.producerId, actual.producerId);
            assertEquals(expected.producerEpoch, actual.producerEpoch);
            assertEquals(expected.producerSequence, actual.producerSequence);
            assertEquals(expected.packetIdCount(), actual.packetIdCount());
            for (int p = 0; p < expected.packetIdCount(); p++)
            {
                assertEquals(expected.packetIdAt(p), actual.packetIdAt(p));
            }
        }
    }

    @Test
    public void shouldAllocateNoPacketStateUntilPacketRecorded()
    {
        final int count = 1000;
        final KafkaOffsetMetadata[] entries = new KafkaOffsetMetadata[count];
        final ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        final long threadId = Thread.currentThread().getId();

        final long before = threads.getThreadAllocatedBytes(threadId);
        for (int i = 0; i < count; i++)
        {
            entries[i] = new KafkaOffsetMetadata("sensor/one", 100L, (short) 5);
        }
        final long allocated = threads.getThreadAllocatedBytes(threadId) - before;

        assertEquals(0, entries[0].packetIdCount());
        assertTrue("allocated " + allocated + " bytes for " + count + " entries", allocated < count * 72L);

        entries[0].addPacketId(7);
        entries[0].addUnackedPacketId(7);
        assertEquals(1, entries[0].packetIdCount());
        assertEquals(7, entries[0].packetIdAt(0));
        assertTrue(entries[0].isUnackedPacketId(7));
        entries[0].removeUnackedPacketId(7);
        entries[0].removePacketId(7);
        assertEquals(0, entries[0].packetIdCount());
    }

    @Test
    public void shouldEncodeSeededPartitionsInAscendingOrderWithoutRetainingEntries()
    {
        final KafkaSessionOffsetsHelper helper = new KafkaSessionOffsetsHelper(new UnsafeBufferEx(new byte[4096]));
        final int[] ascendingIds = {0, 2, 3, 5, 64, 70};
        final KafkaTopicPartitions topicPartitions = new KafkaTopicPartitions("sensor/one", 71);
        for (int partitionId : new int[] {70, 3, 64, 0, 5, 2})
        {
            topicPartitions.add(partitionId);
        }
        final List<KafkaTopicPartitions> partitions = new ArrayList<>();
        partitions.add(topicPartitions);
        final List<KafkaOffsetMetadata> seeded = new ArrayList<>();
        for (int partitionId : ascendingIds)
        {
            final KafkaOffsetMetadata entry = new KafkaOffsetMetadata("sensor/one", 100L, (short) 5);
            entry.partitionId = partitionId;
            seeded.add(entry);
        }
        final KafkaOffsetMetadata touched = seeded.get(2);
        touched.addPacketId(5);
        touched.sequence = 3L;
        touched.producerSequence = 2;

        final MqttKafkaPublishMetadata metadata =
            new MqttKafkaPublishMetadata(new Long2ObjectHashMap<>(), null, new Long2LongHashMap(-1L));
        metadata.seed(partitions, 100L, (short) 5);

        assertEquals(0, metadata.offsets.size());

        final long key = MqttKafkaPublishMetadata.offsetKey("sensor/one", 3);
        final KafkaOffsetMetadata retained = metadata.offset(key, "sensor/one", 3);
        retained.addPacketId(5);
        retained.sequence = 3L;
        retained.producerSequence = 2;

        assertEquals(1, metadata.offsets.size());
        assertNotNull(retained);
        assertEquals(retained, metadata.offset(key, "sensor/one", 3));
        assertArrayEquals(toBytes(helper.encode(seeded)), toBytes(helper.encode(metadata)));
        assertArrayEquals(toBytes(helper.encodeAcknowledged(seeded)), toBytes(helper.encodeAcknowledged(metadata)));
    }

    private static byte[] toBytes(
        MqttKafkaSessionOffsetsFW offsets)
    {
        final byte[] bytes = new byte[offsets.sizeof()];
        offsets.buffer().getBytes(offsets.offset(), bytes);
        return bytes;
    }
}
