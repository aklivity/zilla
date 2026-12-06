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
    private final MqttKafkaInflightPackets inflight = new MqttKafkaInflightPackets();

    @Test
    public void shouldRoundTripSessionOffsets()
    {
        final KafkaSessionOffsetsHelper helper = new KafkaSessionOffsetsHelper(new UnsafeBufferEx(new byte[2048]));

        final List<KafkaOffsetMetadata> input = new ArrayList<>();

        final KafkaOffsetMetadata entry0 = new KafkaOffsetMetadata(inflight, "sensor/one", 100L, (short) 5);
        entry0.restorePacketId(1);
        entry0.restorePacketId(2);
        entry0.restorePacketId(3);
        entry0.sequence = 42L;
        entry0.partitionId = 0;
        entry0.producerSequence = 7;
        input.add(entry0);

        final KafkaOffsetMetadata entry1 = new KafkaOffsetMetadata(inflight, "sensor/two", 200L, (short) 6);
        entry1.sequence = 99L;
        entry1.partitionId = 3;
        entry1.producerSequence = 0;
        input.add(entry1);

        final KafkaOffsetMetadata entry2 = new KafkaOffsetMetadata(inflight, "sensor/three", 300L, (short) 7);
        entry2.restorePacketId(11);
        entry2.restorePacketId(22);
        entry2.sequence = 1234567890123L;
        entry2.partitionId = 9;
        entry2.producerSequence = 15;
        input.add(entry2);

        final MqttKafkaSessionOffsetsFW encoded = helper.encode(input);

        final MqttKafkaSessionOffsetsFW sessionOffsetsRO = new MqttKafkaSessionOffsetsFW();
        sessionOffsetsRO.wrap(encoded.buffer(), encoded.offset(), encoded.limit());

        assertEquals(1, sessionOffsetsRO.version());

        final List<KafkaOffsetMetadata> output = helper.decode(sessionOffsetsRO, new MqttKafkaInflightPackets());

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
            assertEquals(packetIds(expected), packetIds(actual));
        }
    }

    @Test
    public void shouldNotAllocateWhenPacketsAreRecordedAndReleased()
    {
        final KafkaOffsetMetadata messages = new KafkaOffsetMetadata(inflight, "sensor/one", 100L, (short) 5);
        final KafkaOffsetMetadata retained = new KafkaOffsetMetadata(inflight, "sensor/two", 100L, (short) 5);
        final int packets = 100_000;

        for (int packetId = 1; packetId <= 64; packetId++)
        {
            messages.addPacketId(packetId);
            retained.addPacketId(packetId);
        }
        for (int packetId = 1; packetId <= 64; packetId++)
        {
            messages.acknowledgePacketId(packetId);
            messages.removePacketId(packetId);
            retained.removePacketId(packetId);
        }

        final ThreadMXBean threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        final long threadId = Thread.currentThread().getId();

        final long before = threads.getThreadAllocatedBytes(threadId);
        for (int packetId = 1; packetId <= packets; packetId++)
        {
            final int id = packetId & 0x3f;
            messages.addPacketId(id);
            retained.addPacketId(id);
            messages.acknowledgePacketId(id);
            messages.removePacketId(id);
            retained.removePacketId(id);
        }
        final long allocated = threads.getThreadAllocatedBytes(threadId) - before;

        assertEquals(0, messages.packetIdCount());
        assertEquals(0, retained.packetIdCount());
        assertTrue("allocated " + allocated + " bytes for " + packets + " packets", allocated < 64 * 1024L);
    }

    @Test
    public void shouldEncodeSeededPartitionsInAscendingOrder()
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
            final KafkaOffsetMetadata entry = new KafkaOffsetMetadata(inflight, "sensor/one", 100L, (short) 5);
            entry.partitionId = partitionId;
            seeded.add(entry);
        }
        final KafkaOffsetMetadata touched = seeded.get(2);
        touched.restorePacketId(5);
        touched.sequence = 3L;
        touched.producerSequence = 2;

        final MqttKafkaPublishMetadata metadata =
            new MqttKafkaPublishMetadata(new Long2ObjectHashMap<>(), null, new Long2LongHashMap(-1L));
        metadata.seed(partitions, 100L, (short) 5);

        assertEquals(0, metadata.offsets.size());

        final long key = MqttKafkaPublishMetadata.offsetKey("sensor/one", 3);
        final KafkaOffsetMetadata retained = metadata.offset(key, "sensor/one", 3);
        retained.restorePacketId(5);
        retained.sequence = 3L;
        retained.producerSequence = 2;

        assertEquals(1, metadata.offsets.size());
        assertNotNull(retained);
        assertEquals(retained, metadata.offset(key, "sensor/one", 3));
        assertArrayEquals(toBytes(helper.encode(seeded)), toBytes(helper.encode(metadata)));
        assertArrayEquals(toBytes(helper.encodeAcknowledged(seeded)), toBytes(helper.encodeAcknowledged(metadata)));
    }

    private static IntArrayList packetIds(
        KafkaOffsetMetadata metadata)
    {
        final IntArrayList packetIds = new IntArrayList();
        metadata.forEachPacketId(packetIds::add);
        return packetIds;
    }

    private static byte[] toBytes(
        MqttKafkaSessionOffsetsFW offsets)
    {
        final byte[] bytes = new byte[offsets.sizeof()];
        offsets.buffer().getBytes(offsets.offset(), bytes);
        return bytes;
    }
}
