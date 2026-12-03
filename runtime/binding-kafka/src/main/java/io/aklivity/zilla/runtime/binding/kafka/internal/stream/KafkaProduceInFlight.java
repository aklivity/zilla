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

import org.agrona.collections.LongArrayQueue;

final class KafkaProduceInFlight
{
    static final long NO_OFFSET = -1L;

    private final LongArrayQueue endSequences = new LongArrayQueue(NO_OFFSET);
    private final LongArrayQueue partitionOffsets = new LongArrayQueue(NO_OFFSET);
    private final LongArrayQueue entryIndexes = new LongArrayQueue(NO_OFFSET);

    private long acknowledgedIndex = NO_OFFSET;

    void deliver(
        long endSequence,
        long partitionOffset,
        long entryIndex)
    {
        endSequences.offerLong(endSequence);
        partitionOffsets.offerLong(partitionOffset);
        entryIndexes.offerLong(entryIndex);
    }

    long acknowledge(
        long acknowledgedSequence)
    {
        long acknowledgedOffset = NO_OFFSET;
        acknowledgedIndex = NO_OFFSET;

        while (!endSequences.isEmpty() && endSequences.peekLong() <= acknowledgedSequence)
        {
            endSequences.pollLong();
            acknowledgedOffset = partitionOffsets.pollLong();
            acknowledgedIndex = entryIndexes.pollLong();
        }

        return acknowledgedOffset;
    }

    long acknowledgedIndex()
    {
        return acknowledgedIndex;
    }

    long oldestOffset()
    {
        return partitionOffsets.isEmpty() ? NO_OFFSET : partitionOffsets.peekLong();
    }

    boolean isEmpty()
    {
        return endSequences.isEmpty();
    }

    void clear()
    {
        endSequences.clear();
        partitionOffsets.clear();
        entryIndexes.clear();
        acknowledgedIndex = NO_OFFSET;
    }
}
