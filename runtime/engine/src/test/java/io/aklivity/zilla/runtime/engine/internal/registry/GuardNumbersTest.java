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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GuardNumbersTest
{
    @Test
    public void shouldShareNumberOfSameGeneration()
    {
        GuardNumbers numbers = new GuardNumbers();
        Object generation = new Object();

        int first = numbers.acquire(generation);
        int second = numbers.acquire(generation);

        assertEquals(first, second);
        assertTrue(first > 0);
        assertTrue(first <= GuardNumbers.MAX_NUMBER);
    }

    @Test
    public void shouldSupplyDistinctNumbersToDistinctGenerations()
    {
        GuardNumbers numbers = new GuardNumbers();

        int first = numbers.acquire(new Object());
        int second = numbers.acquire(new Object());

        assertNotEquals(first, second);
    }

    @Test
    public void shouldNotReuseNumberAfterRelease()
    {
        GuardNumbers numbers = new GuardNumbers();
        Object removed = new Object();

        int first = numbers.acquire(removed);
        numbers.release(removed);
        int second = numbers.acquire(new Object());

        assertNotEquals(first, second);
    }

    @Test
    public void shouldKeepNumberUntilLastHolderReleases()
    {
        GuardNumbers numbers = new GuardNumbers(2);
        Object generation = new Object();
        Object other = new Object();

        int first = numbers.acquire(generation);
        numbers.acquire(generation);
        numbers.release(generation);
        int second = numbers.acquire(other);

        assertNotEquals(first, second);
        assertEquals(first, numbers.acquire(generation));
    }

    @Test
    public void shouldReuseNumberOnlyAfterEveryOtherNumberWasIssued()
    {
        GuardNumbers numbers = new GuardNumbers(3);
        Object first = new Object();
        Object second = new Object();
        Object third = new Object();

        int firstNumber = numbers.acquire(first);
        numbers.acquire(second);
        numbers.acquire(third);
        numbers.release(first);

        assertEquals(firstNumber, numbers.acquire(new Object()));
    }

    @Test
    public void shouldRefuseNumberWhenAllAreHeld()
    {
        GuardNumbers numbers = new GuardNumbers(2);
        numbers.acquire(new Object());
        numbers.acquire(new Object());

        assertThrows(IllegalStateException.class, () -> numbers.acquire(new Object()));
    }
}
