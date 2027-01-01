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
package io.aklivity.zilla.runtime.engine.internal.budget;

import static org.agrona.BitUtil.findNextPositivePowerOfTwo;

import java.util.Arrays;

final class ParkedWatchers
{
    private static final int INITIAL_CAPACITY = 8;

    private long[] watcherIds;
    private int head;
    private int size;

    ParkedWatchers()
    {
        this.watcherIds = new long[INITIAL_CAPACITY];
    }

    void reserve(
        int capacity)
    {
        if (capacity > watcherIds.length)
        {
            grow(findNextPositivePowerOfTwo(capacity));
        }
    }

    boolean isEmpty()
    {
        return size == 0;
    }

    long oldest()
    {
        return watcherIds[head];
    }

    boolean blocks(
        long watcherId)
    {
        return size != 0 && watcherIds[head] != watcherId;
    }

    void park(
        long watcherId)
    {
        if (indexOf(watcherId) == -1)
        {
            if (size == watcherIds.length)
            {
                grow(watcherIds.length << 1);
            }

            watcherIds[(head + size) & (watcherIds.length - 1)] = watcherId;
            size++;
        }
    }

    boolean unpark(
        long watcherId)
    {
        final int at = indexOf(watcherId);
        final boolean parked = at != -1;

        if (parked)
        {
            final int mask = watcherIds.length - 1;
            if (at == 0)
            {
                head = (head + 1) & mask;
            }
            else
            {
                for (int index = at; index < size - 1; index++)
                {
                    watcherIds[(head + index) & mask] = watcherIds[(head + index + 1) & mask];
                }
            }
            size--;
        }

        return parked;
    }

    private int indexOf(
        long watcherId)
    {
        final int mask = watcherIds.length - 1;
        int at = -1;
        for (int index = 0; at == -1 && index < size; index++)
        {
            if (watcherIds[(head + index) & mask] == watcherId)
            {
                at = index;
            }
        }
        return at;
    }

    private void grow(
        int capacity)
    {
        final long[] grown = new long[capacity];
        final int mask = watcherIds.length - 1;
        for (int index = 0; index < size; index++)
        {
            grown[index] = watcherIds[(head + index) & mask];
        }
        Arrays.fill(watcherIds, 0L);
        watcherIds = grown;
        head = 0;
    }
}
