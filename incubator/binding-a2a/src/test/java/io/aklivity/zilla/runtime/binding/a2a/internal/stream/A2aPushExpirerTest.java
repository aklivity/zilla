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
package io.aklivity.zilla.runtime.binding.a2a.internal.stream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.io.Closeable;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.After;
import org.junit.Test;

import io.aklivity.zilla.runtime.engine.test.internal.store.TestEntry;
import io.aklivity.zilla.runtime.engine.test.internal.store.TestStoreHandler;

public class A2aPushExpirerTest
{
    private static final String ID_PREFIX = "a2a/push/id/";
    private static final String GONE_PREFIX = "a2a/push/gone/";
    private static final Duration GONE_TTL = Duration.ofMinutes(5);

    private final ConcurrentMap<String, TestEntry> entries = new ConcurrentHashMap<>();
    private final List<Runnable> tasks = new ArrayList<>();
    private final List<Long> scheduledTimes = new ArrayList<>();
    private final List<Runnable> scheduledTasks = new ArrayList<>();
    private final List<Closeable> attached = new ArrayList<>();

    private long now = 1_000L;

    @After
    public void close() throws IOException
    {
        for (Closeable closeable : attached)
        {
            closeable.close();
        }
    }

    @Test
    public void shouldTombstoneExpiredIdRecord()
    {
        final TestStoreHandler store = newStore();
        attach(store);

        store.put(ID_PREFIX + "id-1", "{}", Duration.ofSeconds(1), stored -> {});
        advance(1_001L);

        assertEquals("expired", value(GONE_PREFIX + "id-1"));
    }

    @Test
    public void shouldNotTombstoneLiveIdRecord()
    {
        final TestStoreHandler store = newStore();
        attach(store);

        store.put(ID_PREFIX + "id-1", "{}", Duration.ofSeconds(1), stored -> {});
        advance(500L);

        assertNull(value(GONE_PREFIX + "id-1"));
    }

    @Test
    public void shouldIgnoreExpiryOutsideIdPrefix()
    {
        final TestStoreHandler store = newStore();
        attach(store);

        store.put("a2a/push/task/weather/t-1", "id-1", Duration.ofSeconds(1), stored -> {});
        advance(1_001L);

        assertNull(value(GONE_PREFIX + "weather/t-1"));
    }

    private void attach(
        TestStoreHandler store)
    {
        attached.add(new A2aPushExpirer(store, ID_PREFIX, GONE_PREFIX, GONE_TTL, () -> false).attach());
    }

    private TestStoreHandler newStore()
    {
        return new TestStoreHandler(null, tasks::add, () -> now, (time, task) ->
        {
            scheduledTimes.add(time);
            scheduledTasks.add(task);
        }, entries, new ConcurrentHashMap<>(), new CopyOnWriteArrayList<>(), new ConcurrentHashMap<>(), null);
    }

    private String value(
        String key)
    {
        final TestEntry entry = entries.get(key);

        return entry != null ? entry.value() : null;
    }

    private void advance(
        long millis)
    {
        now += millis;

        for (int index = 0; index < scheduledTimes.size(); index++)
        {
            if (scheduledTimes.get(index) <= now)
            {
                scheduledTasks.get(index).run();
            }
        }

        runTasks();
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
}
