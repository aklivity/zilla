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
package io.aklivity.zilla.runtime.engine.internal.registry;

import org.agrona.collections.Int2ObjectHashMap;

import io.aklivity.zilla.config.engine.GuardConfig;

public final class GuardIndex
{
    private static final int NUMBER_SHIFT = 31;
    private static final int NUMBER_MASK = GuardNumbers.MAX_NUMBER;

    public static final long MASK_GUARD_NUMBER = (long) NUMBER_MASK << NUMBER_SHIFT;

    private final GuardNumbers numbers;
    private final Int2ObjectHashMap<GuardRegistry> guardsByNumber;

    GuardIndex(
        GuardNumbers numbers)
    {
        this.numbers = numbers;
        this.guardsByNumber = new Int2ObjectHashMap<>();
    }

    static long authorized(
        long id,
        int number)
    {
        return id | (long) number << NUMBER_SHIFT;
    }

    int attach(
        GuardConfig config,
        GuardRegistry registry)
    {
        final int number = numbers.acquire(config);
        guardsByNumber.put(number, registry);
        return number;
    }

    void detach(
        GuardConfig config,
        GuardRegistry registry)
    {
        guardsByNumber.remove(registry.number());
        numbers.release(config);
    }

    GuardRegistry resolve(
        long authorization)
    {
        return guardsByNumber.get((int) (authorization >>> NUMBER_SHIFT) & NUMBER_MASK);
    }
}
