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

import java.util.Arrays;

final class MqttKafkaInflightPackets
{
    static final int NO_SLOT = -1;

    private static final int INITIAL_CAPACITY = 16;

    private int[] packetIds;
    private int[] nexts;
    private boolean[] unackeds;
    private int[] freeSlots;
    private int freeCount;
    private int slotCount;

    MqttKafkaInflightPackets()
    {
        this.packetIds = new int[INITIAL_CAPACITY];
        this.nexts = new int[INITIAL_CAPACITY];
        this.unackeds = new boolean[INITIAL_CAPACITY];
        this.freeSlots = new int[INITIAL_CAPACITY];
    }

    int acquire(
        int packetId,
        boolean unacked)
    {
        final int slot = freeCount > 0 ? freeSlots[--freeCount] : newSlot();

        packetIds[slot] = packetId;
        nexts[slot] = NO_SLOT;
        unackeds[slot] = unacked;

        return slot;
    }

    int packetId(
        int slot)
    {
        return packetIds[slot];
    }

    int next(
        int slot)
    {
        return nexts[slot];
    }

    boolean unacked(
        int slot)
    {
        return unackeds[slot];
    }

    void link(
        int slot,
        int next)
    {
        nexts[slot] = next;
    }

    void acknowledge(
        int slot)
    {
        unackeds[slot] = false;
    }

    void release(
        int slot)
    {
        freeSlots[freeCount++] = slot;
    }

    private int newSlot()
    {
        if (slotCount == packetIds.length)
        {
            final int capacity = slotCount << 1;
            packetIds = Arrays.copyOf(packetIds, capacity);
            nexts = Arrays.copyOf(nexts, capacity);
            unackeds = Arrays.copyOf(unackeds, capacity);
            freeSlots = Arrays.copyOf(freeSlots, capacity);
        }

        return slotCount++;
    }
}
