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

final class KafkaProduceUnacked
{
    static final long NO_OFFSET = -1L;
    static final long NO_INDEX = -1L;

    private final LongArrayQueue endSeqs = new LongArrayQueue(NO_OFFSET);
    private final LongArrayQueue partitionOffsets = new LongArrayQueue(NO_OFFSET);
    private final LongArrayQueue entryIndexes = new LongArrayQueue(NO_INDEX);

    private long acknowledgedIndex = NO_INDEX;

    void deliver(
        long endSeq,
        long partitionOffset,
        long entryIndex)
    {
        endSeqs.offerLong(endSeq);
        partitionOffsets.offerLong(partitionOffset);
        entryIndexes.offerLong(entryIndex);
    }

    long acknowledge(
        long ack)
    {
        long acknowledgedOffset = NO_OFFSET;
        acknowledgedIndex = NO_INDEX;

        while (!endSeqs.isEmpty() && endSeqs.peekLong() <= ack)
        {
            endSeqs.pollLong();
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
        return endSeqs.isEmpty();
    }

    void clear()
    {
        endSeqs.clear();
        partitionOffsets.clear();
        entryIndexes.clear();
        acknowledgedIndex = NO_INDEX;
    }
}
