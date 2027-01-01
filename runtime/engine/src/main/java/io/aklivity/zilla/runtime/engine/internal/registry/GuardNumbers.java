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

import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.Map;

public final class GuardNumbers
{
    static final int MAX_NUMBER = 0x1ffff;

    private final int maxNumber;
    private final Map<Object, Held> heldByGeneration;
    private final BitSet heldNumbers;

    private int lastNumber;

    public GuardNumbers()
    {
        this(MAX_NUMBER);
    }

    GuardNumbers(
        int maxNumber)
    {
        this.maxNumber = maxNumber;
        this.heldByGeneration = new IdentityHashMap<>();
        this.heldNumbers = new BitSet();
    }

    synchronized int acquire(
        Object generation)
    {
        Held held = heldByGeneration.get(generation);

        if (held == null)
        {
            held = new Held(nextNumber());
            heldByGeneration.put(generation, held);
        }

        held.holders++;

        return held.number;
    }

    synchronized void release(
        Object generation)
    {
        Held held = heldByGeneration.get(generation);

        if (held != null && --held.holders == 0)
        {
            heldByGeneration.remove(generation);
            heldNumbers.clear(held.number);
        }
    }

    private int nextNumber()
    {
        int number = heldNumbers.nextClearBit(lastNumber + 1);

        if (number > maxNumber)
        {
            number = heldNumbers.nextClearBit(1);
        }

        if (number > maxNumber)
        {
            throw new IllegalStateException("guard numbers exhausted");
        }

        heldNumbers.set(number);
        lastNumber = number;

        return number;
    }

    private static final class Held
    {
        private final int number;

        private int holders;

        private Held(
            int number)
        {
            this.number = number;
        }
    }
}
