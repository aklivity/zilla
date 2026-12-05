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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PrimitiveIterator;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;

import org.agrona.BitUtil;
import org.agrona.collections.IntArrayList;
import org.agrona.collections.Long2LongHashMap;
import org.agrona.collections.Long2ObjectHashMap;

import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttKafkaSessionOffsetMetadataFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttKafkaSessionOffsetsFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttPublishOffsetMetadataFW;
import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.String16FW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class MqttKafkaPublishMetadata
{
    final Long2ObjectHashMap<KafkaOffsetMetadata> offsets;
    final List<KafkaOffsetMetadata> restoredOffsets;
    final MqttKafkaPacketPartitions partitions;
    final Long2LongHashMap leaderEpochs;

    final List<OffsetsListener> offsetsListeners = new ArrayList<>();

    private List<KafkaTopicPartitions> seededPartitions;
    private long seededProducerId;
    private short seededProducerEpoch;

    String16FW sessionsTopic;
    String16FW clientId;

    public MqttKafkaPublishMetadata(
        Long2ObjectHashMap<KafkaOffsetMetadata> offsets,
        MqttKafkaPacketPartitions partitions,
        Long2LongHashMap leaderEpochs)
    {
        this.offsets = offsets;
        this.restoredOffsets = new ArrayList<>();
        this.partitions = partitions;
        this.leaderEpochs = leaderEpochs;
    }

    void seed(
        List<KafkaTopicPartitions> partitions,
        long producerId,
        short producerEpoch)
    {
        this.seededPartitions = partitions;
        this.seededProducerId = producerId;
        this.seededProducerEpoch = producerEpoch;
    }

    boolean isSeeded()
    {
        return seededPartitions != null;
    }

    void restore(
        long key,
        KafkaOffsetMetadata entry)
    {
        entry.restored = true;
        offsets.put(key, entry);
        restoredOffsets.add(entry);
    }

    KafkaOffsetMetadata offset(
        long key,
        String topic,
        int partitionId)
    {
        KafkaOffsetMetadata entry = offsets.get(key);
        if (entry == null && seededPartitions != null)
        {
            entry = new KafkaOffsetMetadata(topic, seededProducerId, seededProducerEpoch);
            entry.partitionId = partitionId;
            offsets.put(key, entry);
        }
        return entry;
    }

    static long offsetKey(
        String topic,
        int partitionId)
    {
        final int topicHashCode = System.identityHashCode(topic.intern());
        return ((long) topicHashCode << 32) | (partitionId & 0xFFFFFFFFL);
    }

    @FunctionalInterface
    interface OffsetsListener
    {
        void onOffsetsAvailable(
            long traceId,
            long authorization);
    }

    void onOffsetsAvailable(
        long traceId,
        long authorization)
    {
        final List<OffsetsListener> listeners = new ArrayList<>(offsetsListeners);
        offsetsListeners.clear();
        listeners.forEach(listener -> listener.onOffsetsAvailable(traceId, authorization));
    }

    public static final class KafkaTopicPartitions
    {
        public final String topic;

        private final long[] present;

        KafkaTopicPartitions(
            String topic,
            int partitionCount)
        {
            this.topic = topic;
            this.present = new long[(partitionCount + Long.SIZE - 1) / Long.SIZE];
        }

        void add(
            int partitionId)
        {
            present[partitionId / Long.SIZE] |= 1L << partitionId;
        }

        // ascending partition id at or after the given id, or -1 when there is none
        int next(
            int partitionId)
        {
            int next = -1;
            int word = partitionId / Long.SIZE;
            long bits = word < present.length ? present[word] & -1L << partitionId : 0L;

            while (next == -1 && word < present.length)
            {
                if (bits != 0L)
                {
                    next = word * Long.SIZE + Long.numberOfTrailingZeros(bits);
                }
                else if (++word < present.length)
                {
                    bits = present[word];
                }
            }

            return next;
        }
    }

    public static final class KafkaOffsetMetadata
    {
        public final long producerId;
        public final short producerEpoch;

        public long sequence;
        public String topic;
        public int partitionId;
        public int producerSequence;

        boolean restored;

        private IntArrayList packetIds;
        private IntArrayList unackedPacketIds;

        KafkaOffsetMetadata(
            String topic,
            long producerId,
            short producerEpoch)
        {
            this(topic, producerId, producerEpoch, null);
        }

        KafkaOffsetMetadata(
            long producerId,
            short producerEpoch,
            IntArrayList packetIds)
        {
            this.sequence = 1;
            this.producerId = producerId;
            this.producerEpoch = producerEpoch;
            this.packetIds = packetIds != null && !packetIds.isEmpty() ? packetIds : null;
        }

        KafkaOffsetMetadata(
            String topic,
            long producerId,
            short producerEpoch,
            IntArrayList packetIds)
        {
            this(producerId, producerEpoch, packetIds);
            this.topic = topic.intern();
        }

        // sequence counts released packets, each unreleased packet in flight has already consumed one more
        long nextSeq()
        {
            return sequence + packetIdCount();
        }

        // a packet is acknowledged only when every topic it was produced to has confirmed it,
        // so the first unacknowledged packet on either topic and everything sent after it is rolled back on both
        int rollbackUnacknowledged(
            KafkaOffsetMetadata retained,
            IntConsumer rolledBack,
            IntConsumer retainedRolledBack)
        {
            int boundary = firstUnacknowledgedIndex(this);

            if (retained != null && retained.unackedPacketIdCount() > 0)
            {
                final int retainedIndex = indexOfPacketId(retained.unackedPacketIdAt(0));
                if (retainedIndex != -1)
                {
                    boundary = Math.min(boundary, retainedIndex);
                }
            }

            final int count = packetIdCount() - boundary;

            if (count > 0)
            {
                if (retained != null)
                {
                    int retainedBoundary = 0;
                    while (retainedBoundary < retained.packetIdCount() &&
                        indexOfPacketId(retained.packetIdAt(retainedBoundary)) < boundary)
                    {
                        retainedBoundary++;
                    }

                    retained.rollbackFrom(retainedBoundary, retainedRolledBack);
                }

                rollbackFrom(boundary, rolledBack);
            }

            return count;
        }

        public int packetIdCount()
        {
            return packetIds != null ? packetIds.size() : 0;
        }

        public int packetIdAt(
            int index)
        {
            return packetIds.getInt(index);
        }

        public void addPacketId(
            int packetId)
        {
            if (packetIds == null)
            {
                packetIds = new IntArrayList();
            }
            packetIds.addInt(packetId);
        }

        public void removePacketId(
            int packetId)
        {
            if (packetIds != null)
            {
                packetIds.removeInt(packetId);
            }
        }

        public void addUnackedPacketId(
            int packetId)
        {
            if (unackedPacketIds == null)
            {
                unackedPacketIds = new IntArrayList();
            }
            unackedPacketIds.addInt(packetId);
        }

        public void removeUnackedPacketId(
            int packetId)
        {
            if (unackedPacketIds != null)
            {
                unackedPacketIds.removeInt(packetId);
            }
        }

        public boolean isUnackedPacketId(
            int packetId)
        {
            return unackedPacketIds != null && unackedPacketIds.containsInt(packetId);
        }

        private int unackedPacketIdCount()
        {
            return unackedPacketIds != null ? unackedPacketIds.size() : 0;
        }

        private int unackedPacketIdAt(
            int index)
        {
            return unackedPacketIds.getInt(index);
        }

        private int indexOfPacketId(
            int packetId)
        {
            return packetIds != null ? packetIds.indexOf(packetId) : -1;
        }

        private static int firstUnacknowledgedIndex(
            KafkaOffsetMetadata metadata)
        {
            return metadata.unackedPacketIdCount() == 0
                ? metadata.packetIdCount()
                : metadata.indexOfPacketId(metadata.unackedPacketIdAt(0));
        }

        private void rollbackFrom(
            int index,
            IntConsumer rolledBack)
        {
            for (int packetIndex = index; packetIndex < packetIdCount(); packetIndex++)
            {
                final int packetId = packetIds.getInt(packetIndex);
                removeUnackedPacketId(packetId);
                rolledBack.accept(packetId);
            }

            while (packetIdCount() > index)
            {
                packetIds.removeAt(packetIds.size() - 1);
            }
        }
    }

    public static final class KafkaOffsetMetadataHelper
    {
        private static final int OFFSET_METADATA_VERSION = 1;

        private final MqttPublishOffsetMetadataFW mqttOffsetMetadataRO = new MqttPublishOffsetMetadataFW();
        private final MqttPublishOffsetMetadataFW.Builder mqttOffsetMetadataRW = new MqttPublishOffsetMetadataFW.Builder();
        private final MqttKafkaOffsetHex offsetHex = new MqttKafkaOffsetHex();
        private final MutableDirectBufferEx offsetBuffer;

        KafkaOffsetMetadataHelper(
            MutableDirectBufferEx offsetBuffer)
        {
            this.offsetBuffer = offsetBuffer;
        }

        public KafkaOffsetMetadata stringToOffsetMetadata(
            String16FW metadata)
        {
            final IntArrayList packetIds = new IntArrayList();
            UnsafeBufferEx buffer = new UnsafeBufferEx(BitUtil.fromHex(metadata.asString()));
            final MqttPublishOffsetMetadataFW offsetMetadata = mqttOffsetMetadataRO.wrap(buffer, 0, buffer.capacity());
            if (offsetMetadata.packetIds() != null)
            {
                offsetMetadata.packetIds().forEachRemaining((IntConsumer) packetIds::add);
            }
            return new KafkaOffsetMetadata(offsetMetadata.producerId(), offsetMetadata.producerEpoch(), packetIds);
        }

        public String16FW offsetMetadataToString(
            KafkaOffsetMetadata metadata)
        {
            mqttOffsetMetadataRW.wrap(offsetBuffer, 0, offsetBuffer.capacity());
            mqttOffsetMetadataRW.version(OFFSET_METADATA_VERSION);
            mqttOffsetMetadataRW.producerId(metadata.producerId);
            mqttOffsetMetadataRW.producerEpoch(metadata.producerEpoch);

            for (int i = 0, size = metadata.packetIdCount(); i < size; i++)
            {
                mqttOffsetMetadataRW.appendPacketIds((short) metadata.packetIdAt(i));
            }
            final MqttPublishOffsetMetadataFW offsetMetadata = mqttOffsetMetadataRW.build();
            return offsetHex.toHex(offsetMetadata.buffer(), offsetMetadata.offset(), offsetMetadata.sizeof());
        }
    }

    public static final class KafkaSessionOffsetsHelper
    {
        private static final int SESSION_OFFSETS_VERSION = 1;
        private static final long DEFAULT_SEQUENCE = 1L;

        private final MqttKafkaSessionOffsetsFW.Builder sessionOffsetsRW = new MqttKafkaSessionOffsetsFW.Builder();
        private final MutableDirectBufferEx offsetBuffer;
        private final Consumer<MqttKafkaSessionOffsetMetadataFW.Builder> encodeEntry = this::encodeEntry;
        private final Consumer<MqttKafkaSessionOffsetMetadataFW.Builder> encodeAcknowledgedEntry = this::encodeAcknowledgedEntry;
        private final Map<String, String16FW> encodedTopics = new HashMap<>();
        private final Function<String, String16FW> encodeTopic = String16FW::new;

        private final Consumer<MqttKafkaSessionOffsetMetadataFW.Builder> encodeDefaultEntry = this::encodeDefaultEntry;

        private KafkaOffsetMetadata encodingMetadata;
        private String encodingTopic;
        private int encodingPartitionId;
        private long encodingProducerId;
        private short encodingProducerEpoch;
        private MqttKafkaSessionOffsetMetadataFW.Builder encodingItem;

        KafkaSessionOffsetsHelper(
            MutableDirectBufferEx offsetBuffer)
        {
            this.offsetBuffer = offsetBuffer;
        }

        public MqttKafkaSessionOffsetsFW encode(
            List<KafkaOffsetMetadata> entries)
        {
            sessionOffsetsRW.wrap(offsetBuffer, 0, offsetBuffer.capacity());
            sessionOffsetsRW.version(SESSION_OFFSETS_VERSION);
            for (int i = 0, size = entries.size(); i < size; i++)
            {
                encodingMetadata = entries.get(i);
                sessionOffsetsRW.entriesItem(encodeEntry);
            }
            encodingMetadata = null;
            encodingItem = null;
            return sessionOffsetsRW.build();
        }

        public MqttKafkaSessionOffsetsFW encodeAcknowledged(
            List<KafkaOffsetMetadata> entries)
        {
            sessionOffsetsRW.wrap(offsetBuffer, 0, offsetBuffer.capacity());
            sessionOffsetsRW.version(SESSION_OFFSETS_VERSION);
            for (int i = 0, size = entries.size(); i < size; i++)
            {
                encodingMetadata = entries.get(i);
                sessionOffsetsRW.entriesItem(encodeAcknowledgedEntry);
            }
            encodingMetadata = null;
            encodingItem = null;
            return sessionOffsetsRW.build();
        }

        public MqttKafkaSessionOffsetsFW encode(
            MqttKafkaPublishMetadata metadata)
        {
            return encode(metadata, encodeEntry);
        }

        public MqttKafkaSessionOffsetsFW encodeAcknowledged(
            MqttKafkaPublishMetadata metadata)
        {
            return encode(metadata, encodeAcknowledgedEntry);
        }

        public List<KafkaOffsetMetadata> decode(
            MqttKafkaSessionOffsetsFW offsets)
        {
            final List<KafkaOffsetMetadata> entries = new ArrayList<>();
            offsets.entries().forEach(entry ->
            {
                final IntArrayList packetIds = new IntArrayList();
                final PrimitiveIterator.OfInt packetIdsIterator = entry.packetIds();
                if (packetIdsIterator != null)
                {
                    packetIdsIterator.forEachRemaining((IntConsumer) packetIds::add);
                }

                final KafkaOffsetMetadata metadata = new KafkaOffsetMetadata(entry.topic().asString(),
                    entry.producerId(), entry.producerEpoch(), packetIds);
                metadata.sequence = entry.consumedOffset();
                metadata.partitionId = entry.partitionId();
                metadata.producerSequence = entry.producerSequence();
                entries.add(metadata);
            });
            return entries;
        }

        private MqttKafkaSessionOffsetsFW encode(
            MqttKafkaPublishMetadata metadata,
            Consumer<MqttKafkaSessionOffsetMetadataFW.Builder> entryEncoder)
        {
            sessionOffsetsRW.wrap(offsetBuffer, 0, offsetBuffer.capacity());
            sessionOffsetsRW.version(SESSION_OFFSETS_VERSION);
            for (int i = 0, size = metadata.restoredOffsets.size(); i < size; i++)
            {
                encodingMetadata = metadata.restoredOffsets.get(i);
                sessionOffsetsRW.entriesItem(entryEncoder);
            }

            final List<KafkaTopicPartitions> seeded = metadata.seededPartitions;
            if (seeded != null)
            {
                encodingProducerId = metadata.seededProducerId;
                encodingProducerEpoch = metadata.seededProducerEpoch;
                for (int i = 0, size = seeded.size(); i < size; i++)
                {
                    final KafkaTopicPartitions topicPartitions = seeded.get(i);
                    encodingTopic = topicPartitions.topic;
                    for (int partitionId = topicPartitions.next(0); partitionId != -1;
                         partitionId = topicPartitions.next(partitionId + 1))
                    {
                        final KafkaOffsetMetadata entry = metadata.offsets.get(offsetKey(encodingTopic, partitionId));
                        if (entry == null)
                        {
                            encodingPartitionId = partitionId;
                            sessionOffsetsRW.entriesItem(encodeDefaultEntry);
                        }
                        else if (!entry.restored)
                        {
                            encodingMetadata = entry;
                            sessionOffsetsRW.entriesItem(entryEncoder);
                        }
                    }
                }
            }
            encodingMetadata = null;
            encodingTopic = null;
            encodingItem = null;
            return sessionOffsetsRW.build();
        }

        private void encodeDefaultEntry(
            MqttKafkaSessionOffsetMetadataFW.Builder item)
        {
            item.topic(encodedTopics.computeIfAbsent(encodingTopic, encodeTopic));
            item.partitionId(encodingPartitionId);
            item.consumedOffset(DEFAULT_SEQUENCE);
            item.producerId(encodingProducerId);
            item.producerEpoch(encodingProducerEpoch);
            item.producerSequence(0);
        }

        private void encodeEntry(
            MqttKafkaSessionOffsetMetadataFW.Builder item)
        {
            final KafkaOffsetMetadata metadata = encodingMetadata;
            encodingItem = item;
            item.topic(encodedTopics.computeIfAbsent(metadata.topic, encodeTopic));
            item.partitionId(metadata.partitionId);
            item.consumedOffset(metadata.sequence);
            item.producerId(metadata.producerId);
            item.producerEpoch(metadata.producerEpoch);
            item.producerSequence(metadata.producerSequence);
            for (int i = 0, size = metadata.packetIdCount(); i < size; i++)
            {
                appendPacketId(metadata.packetIdAt(i));
            }
        }

        private void encodeAcknowledgedEntry(
            MqttKafkaSessionOffsetMetadataFW.Builder item)
        {
            final KafkaOffsetMetadata metadata = encodingMetadata;
            encodingItem = item;
            item.topic(encodedTopics.computeIfAbsent(metadata.topic, encodeTopic));
            item.partitionId(metadata.partitionId);
            item.consumedOffset(metadata.sequence);
            item.producerId(metadata.producerId);
            item.producerEpoch(metadata.producerEpoch);
            item.producerSequence(metadata.producerSequence);
            for (int i = 0, size = metadata.packetIdCount(); i < size; i++)
            {
                final int packetId = metadata.packetIdAt(i);
                if (!metadata.isUnackedPacketId(packetId))
                {
                    appendPacketId(packetId);
                }
            }
        }

        private void appendPacketId(
            int packetId)
        {
            encodingItem.appendPacketIds((short) packetId);
        }
    }
}
