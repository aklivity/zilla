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
package io.aklivity.zilla.runtime.binding.mqtt.internal.stream;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ConcurrentMap;

import org.junit.Test;

import io.aklivity.zilla.config.engine.test.internal.store.config.TestStoreOptionsConfig.Assertion;
import io.aklivity.zilla.runtime.binding.mqtt.internal.stream.MqttRetainedStore.Retained;
import io.aklivity.zilla.runtime.engine.test.internal.store.TestEntry;
import io.aklivity.zilla.runtime.engine.test.internal.store.TestStoreHandler;

public class MqttRetainedStoreTest
{
    private static final String TOPIC = "sensor/one";
    private static final String KEY = MqttRetainedStore.key(TOPIC);
    private static final byte[] BODY = {1, 2, 3};
    private static final String FIRST = "1;1;1;0;AQID";
    private static final String SECOND = "1;2;1;0;AQID";
    private static final String THIRD = "1;3;1;0;AQID";

    private final ConcurrentMap<String, TestEntry> entries = new ConcurrentHashMap<>();
    private final List<Runnable> tasks = new ArrayList<>();
    private int completions;
    private int failures;
    private Retained read;

    @Test
    public void shouldKeyByEncodedTopic()
    {
        assertEquals("c2Vuc29yL29uZQ#retained", KEY);
    }

    @Test
    public void shouldWriteFirstEpochWhenAbsent()
    {
        final MqttRetainedStore store = newStore(putIfAbsent(FIRST, null));

        store.write(TOPIC, 1, 0, BODY, null, this::completed, this::failed);
        runTasks();

        assertEquals(FIRST, stored());
        assertEquals(1, completions);
        assertEquals(0, failures);
    }

    @Test
    public void shouldAdvanceEpochWhenPresent()
    {
        seed(FIRST);
        final MqttRetainedStore store = newStore(replace(FIRST, SECOND, null));

        store.write(TOPIC, 1, 0, BODY, null, this::completed, this::failed);
        runTasks();

        assertEquals(SECOND, stored());
        assertEquals(1, completions);
    }

    @Test
    public void shouldBoundStoredEntryByMessageExpiry()
    {
        final Duration ttl = Duration.ofSeconds(30);
        final MqttRetainedStore store = newStore(putIfAbsent(FIRST, ttl));

        store.write(TOPIC, 1, 0, BODY, ttl, this::completed, this::failed);
        runTasks();

        assertEquals(FIRST, stored());
        assertEquals(1, completions);
    }

    @Test
    public void shouldRetryWhenAbsentEntryCreatedFirst()
    {
        final MqttRetainedStore store = newStore(putIfAbsent(FIRST, null), replace(FIRST, SECOND, null));

        store.write(TOPIC, 1, 0, BODY, null, this::completed, this::failed);
        seed(FIRST);
        runTasks();

        assertEquals(SECOND, stored());
        assertEquals(1, completions);
    }

    @Test
    public void shouldRetryWhenReplaceLosesRace()
    {
        seed(FIRST);
        final MqttRetainedStore store = newStore(replace(FIRST, SECOND, null), replace(SECOND, THIRD, null));

        store.write(TOPIC, 1, 0, BODY, null, this::completed, this::failed);
        seed(SECOND);
        runTasks();

        assertEquals(THIRD, stored());
        assertEquals(1, completions);
    }

    @Test
    public void shouldClearEntry()
    {
        seed(FIRST);
        final MqttRetainedStore store = newStore(new Assertion("delete", KEY, null, null));

        store.clear(TOPIC, this::completed);
        runTasks();

        assertNull(stored());
        assertEquals(1, completions);
    }

    @Test
    public void shouldReadRetained()
    {
        seed("1;4;3;2;AQID");
        final MqttRetainedStore store = newStore();

        store.read(TOPIC, retained -> read = retained);
        runTasks();

        assertNotNull(read);
        assertEquals(4L, read.epoch);
        assertEquals(3, read.flags);
        assertEquals(2, read.extensionLength);
        assertArrayEquals(BODY, read.body);
    }

    @Test
    public void shouldReadAbsentAsNull()
    {
        final MqttRetainedStore store = newStore();

        store.read(TOPIC, retained -> read = retained);
        runTasks();

        assertNull(read);
    }

    @Test
    public void shouldIgnoreUnknownFormat()
    {
        assertNull(Retained.parse("2;1;1;0;AQID"));
        assertNull(Retained.parse("1;x;1;0;AQID"));
        assertNull(Retained.parse("1;1;1"));
    }

    private MqttRetainedStore newStore(
        Assertion... assertions)
    {
        final Queue<Assertion> expected = new ConcurrentLinkedQueue<>(List.of(assertions));

        return new MqttRetainedStore(
            new TestStoreHandler(null, tasks::add, entries, new ConcurrentHashMap<>(), new ConcurrentHashMap<>(), expected));
    }

    private void completed()
    {
        completions++;
    }

    private void failed()
    {
        failures++;
    }

    private void runTasks()
    {
        while (!tasks.isEmpty())
        {
            final List<Runnable> batch = new ArrayList<>(tasks);
            tasks.clear();
            batch.forEach(Runnable::run);
        }
    }

    private void seed(
        String value)
    {
        entries.put(KEY, new TestEntry(value, Long.MAX_VALUE));
    }

    private String stored()
    {
        final TestEntry entry = entries.get(KEY);
        return entry != null ? entry.value() : null;
    }

    private static Assertion putIfAbsent(
        String value,
        Duration ttl)
    {
        return new Assertion("putIfAbsent", KEY, null, value, null, 0L, ttl, "UNTRACKED");
    }

    private static Assertion replace(
        String expected,
        String value,
        Duration ttl)
    {
        return new Assertion("replace", KEY, null, value, expected, 0L, ttl, "UNTRACKED");
    }
}
