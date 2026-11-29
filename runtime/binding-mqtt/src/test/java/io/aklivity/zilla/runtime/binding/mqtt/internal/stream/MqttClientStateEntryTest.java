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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ConcurrentMap;

import org.junit.Test;

import io.aklivity.zilla.config.engine.test.internal.store.config.TestStoreOptionsConfig.Assertion;
import io.aklivity.zilla.runtime.engine.test.internal.store.TestEntry;
import io.aklivity.zilla.runtime.engine.test.internal.store.TestStoreHandler;

public class MqttClientStateEntryTest
{
    private static final String KEY = "client#state";
    private static final Duration TTL = Duration.ofSeconds(60);
    private static final MqttMembershipRecord MEMBERSHIP = new MqttMembershipRecord("consumers", "sensor/one");

    private final MqttClientStates states = new MqttClientStates();
    private final ConcurrentMap<String, TestEntry> entries = new ConcurrentHashMap<>();
    private final List<Runnable> tasks = new ArrayList<>();
    private int completions;

    @Test
    public void shouldHoldAbsentRecordWithPutIfAbsent()
    {
        final String held = encode("replica-a");
        final MqttClientStateEntry entry = newEntry(new Assertion("putIfAbsent", KEY, held, TTL));
        runTasks();

        entry.hold("replica-a", this::completed);
        runTasks();

        assertEquals(1, completions);
        assertEquals(held, stored());
    }

    @Test
    public void shouldHoldStoredRecordWithReplace()
    {
        final String previous = encode("replica-z");
        final String held = encode("replica-a");
        entries.put(KEY, new TestEntry(previous, Long.MAX_VALUE));
        final MqttClientStateEntry entry = newEntry(replace(previous, held));
        runTasks();

        entry.hold("replica-a", this::completed);
        runTasks();

        assertEquals(1, completions);
        assertEquals(held, stored());
    }

    @Test
    public void shouldReleaseHeldRecordWithReplace()
    {
        final String held = encode("replica-a");
        final String released = encode(null);
        final MqttClientStateEntry entry = newEntry(new Assertion("putIfAbsent", KEY, held, TTL), replace(held, released));
        runTasks();
        entry.hold("replica-a", this::completed);
        runTasks();

        entry.release(this::completed);
        runTasks();

        assertEquals(2, completions);
        assertEquals(released, stored());
        assertNull(states.decode(stored()).holder);
    }

    @Test
    public void shouldWriteSuccessiveChangesAgainstLatestStoredValue()
    {
        final String held = encode("replica-a");
        final String shared = encode("replica-a", MEMBERSHIP);
        final String released = encode(null, MEMBERSHIP);
        final MqttClientStateEntry entry = newEntry(
            new Assertion("putIfAbsent", KEY, held, TTL), replace(held, shared), replace(shared, released));
        runTasks();
        entry.hold("replica-a", this::completed);
        runTasks();
        entry.memberships().add(MEMBERSHIP);
        entry.write(this::completed);
        runTasks();

        entry.release(this::completed);
        runTasks();

        assertEquals(3, completions);
        assertEquals(released, stored());
    }

    @Test
    public void shouldDropReleaseWhenRecordWasReplacedByNewOwner()
    {
        final String held = encode("replica-a");
        final String takenOver = encode("replica-b");
        final MqttClientStateEntry entry = newEntry(new Assertion("putIfAbsent", KEY, held, TTL), replace(held, encode(null)));
        runTasks();
        entry.hold("replica-a", this::completed);
        runTasks();
        entries.put(KEY, new TestEntry(takenOver, Long.MAX_VALUE));

        entry.release(this::completed);
        runTasks();

        assertEquals(2, completions);
        assertEquals(takenOver, stored());
        assertEquals("replica-b", states.decode(stored()).holder);
    }

    @Test
    public void shouldNotResurrectRecordDiscardedByNewOwner()
    {
        final String held = encode("replica-a");
        final MqttClientStateEntry entry = newEntry(new Assertion("putIfAbsent", KEY, held, TTL), replace(held, encode(null)));
        runTasks();
        entry.hold("replica-a", this::completed);
        runTasks();
        entries.remove(KEY);

        entry.release(this::completed);
        runTasks();

        assertEquals(2, completions);
        assertNull(entries.get(KEY));
    }

    @Test
    public void shouldDropEveryWriteAfterSuperseded()
    {
        final String held = encode("replica-a");
        final String takenOver = encode("replica-b");
        final MqttClientStateEntry entry = newEntry(new Assertion("putIfAbsent", KEY, held, TTL), replace(held, encode(null)));
        runTasks();
        entry.hold("replica-a", this::completed);
        runTasks();
        entries.put(KEY, new TestEntry(takenOver, Long.MAX_VALUE));
        entry.release(this::completed);
        runTasks();

        entry.memberships().add(MEMBERSHIP);
        entry.write(this::completed);
        runTasks();

        assertEquals(3, completions);
        assertEquals(takenOver, stored());
    }

    @Test
    public void shouldDeleteEmptyRecordWithoutHold()
    {
        final String shared = encode(null, MEMBERSHIP);
        final MqttClientStateEntry entry = newEntry(
            new Assertion("put", KEY, shared, TTL), new Assertion("delete", KEY, null, null));
        runTasks();
        entry.memberships().add(MEMBERSHIP);
        entry.write(this::completed);
        runTasks();

        entry.discard();
        entry.write(this::completed);
        runTasks();

        assertEquals(2, completions);
        assertNull(entries.get(KEY));
    }

    @Test
    public void shouldReportHeldRecordLoaded()
    {
        entries.put(KEY, new TestEntry(encode("replica-z"), Long.MAX_VALUE));
        final MqttClientStateEntry entry = newEntry();
        runTasks();

        assertTrue(entry.ready());
        assertTrue(entry.held());
    }

    @Test
    public void shouldReloadWhileInitialLoadIsPending()
    {
        entries.put(KEY, new TestEntry(encode("replica-z"), Long.MAX_VALUE));
        final MqttClientStateEntry entry = newEntry();

        entry.reload(this::completed);
        runTasks();

        assertEquals(1, completions);
        assertTrue(entry.ready());
        assertTrue(entry.held());
    }

    @Test
    public void shouldReloadWhileEarlierReloadIsPending()
    {
        entries.put(KEY, new TestEntry(encode("replica-z"), Long.MAX_VALUE));
        final MqttClientStateEntry entry = newEntry();
        runTasks();

        entry.reload(this::completed);
        entry.reload(this::completed);
        runTasks();

        assertEquals(2, completions);
        assertTrue(entry.ready());
    }

    @Test
    public void shouldReloadValueStoredAfterEarlierLoadWasRequested()
    {
        entries.put(KEY, new TestEntry(encode("replica-z"), Long.MAX_VALUE));
        final MqttClientStateEntry entry = newEntry();
        entry.reload(this::completed);
        entries.put(KEY, new TestEntry(encode(null, MEMBERSHIP), Long.MAX_VALUE));
        runTasks();

        assertEquals(1, completions);
        assertNull(states.decode(stored()).holder);
        assertEquals(List.of(MEMBERSHIP), entry.memberships());
    }

    @Test
    public void shouldConsumeInboundAndWriteClearedRecord()
    {
        final byte[] inbound = {1, 2, 3};
        final String loaded = states.encode(List.of(MEMBERSHIP), List.of(), null, new byte[0], new byte[0], inbound);
        final String consumed = encode(null, MEMBERSHIP);
        entries.put(KEY, new TestEntry(loaded, Long.MAX_VALUE));
        final MqttClientStateEntry entry = newEntry(new Assertion("put", KEY, consumed, TTL));
        runTasks();

        final List<byte[]> resumed = new ArrayList<>();
        entry.consumeInbound(resumed::add);
        runTasks();

        assertEquals(1, resumed.size());
        assertArrayEquals(inbound, resumed.get(0));
        assertEquals(consumed, stored());
        assertEquals(0, entry.inbound().length);
    }

    @Test
    public void shouldCompleteConsumeInboundWithoutWriteWhenNoInbound()
    {
        final String loaded = encode(null, MEMBERSHIP);
        entries.put(KEY, new TestEntry(loaded, Long.MAX_VALUE));
        final MqttClientStateEntry entry = newEntry();
        runTasks();

        final List<byte[]> resumed = new ArrayList<>();
        entry.consumeInbound(resumed::add);
        runTasks();

        assertEquals(1, resumed.size());
        assertEquals(0, resumed.get(0).length);
        assertEquals(loaded, stored());
    }

    private MqttClientStateEntry newEntry(
        Assertion... assertions)
    {
        final Queue<Assertion> expected = new ConcurrentLinkedQueue<>(List.of(assertions));
        final TestStoreHandler store = new TestStoreHandler(
            null, tasks::add, entries, new ConcurrentHashMap<>(), new ConcurrentHashMap<>(), expected);

        return new MqttClientStateEntry(store, KEY, states, () -> TTL);
    }

    private String encode(
        String holder,
        MqttMembershipRecord... memberships)
    {
        return states.encode(List.of(memberships), List.of(), holder, new byte[0], new byte[0], new byte[0]);
    }

    private String stored()
    {
        final TestEntry entry = entries.get(KEY);

        return entry != null ? entry.value() : null;
    }

    private void completed()
    {
        completions++;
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

    private static Assertion replace(
        String expected,
        String value)
    {
        return new Assertion("replace", KEY, null, value, expected, 0L, TTL);
    }

    @Test
    public void shouldApplyOnlyLatestOfOverlappingReloads()
    {
        entries.put(KEY, new TestEntry(encode("replica-a"), Long.MAX_VALUE));
        final MqttClientStateEntry entry = newEntry();
        runTasks();

        entry.reload(this::completed);
        entries.put(KEY, new TestEntry(encode(null, MEMBERSHIP), Long.MAX_VALUE));
        entry.reload(this::completed);
        runTasks();

        assertEquals(2, completions);
        assertTrue(entry.ready());
        assertEquals(List.of(MEMBERSHIP), entry.memberships());
        assertFalse(entry.held());
    }

    @Test
    public void shouldTreatUnreadableRecordAsNoState()
    {
        entries.put(KEY, new TestEntry("CQ", Long.MAX_VALUE));
        final MqttClientStateEntry entry = newEntry();
        runTasks();

        assertTrue(entry.ready());
        assertTrue(entry.empty());
        assertFalse(entry.held());
        assertTrue(entry.memberships().isEmpty());
        assertTrue(entry.packets().isEmpty());
        assertEquals(0, entry.subscriptions().length);
    }

    @Test
    public void shouldHoldOverUnreadableRecordWithReplace()
    {
        final String held = encode("replica-a");
        entries.put(KEY, new TestEntry("CQ", Long.MAX_VALUE));
        final MqttClientStateEntry entry = newEntry(replace("CQ", held));
        runTasks();

        entry.hold("replica-a", this::completed);
        runTasks();

        assertEquals(1, completions);
        assertEquals(held, stored());
    }

    @Test
    public void shouldHoldAfterSharedWriteAgainstLatestStoredValue()
    {
        final MqttMembershipRecord other = new MqttMembershipRecord("consumers", "sensor/two");
        final String loaded = encode(null, MEMBERSHIP);
        final String shared = encode(null, MEMBERSHIP, other);
        final String held = encode("replica-a", MEMBERSHIP, other);
        entries.put(KEY, new TestEntry(loaded, Long.MAX_VALUE));
        final MqttClientStateEntry entry = newEntry(new Assertion("put", KEY, shared, TTL), replace(shared, held));
        runTasks();
        entry.memberships().add(other);
        entry.write(this::completed);
        runTasks();

        entry.hold("replica-a", this::completed);
        runTasks();

        assertEquals(2, completions);
        assertEquals(held, stored());
    }

    @Test
    public void shouldHoldAfterSharedDeleteWithPutIfAbsent()
    {
        final String held = encode("replica-a");
        entries.put(KEY, new TestEntry(encode(null, MEMBERSHIP), Long.MAX_VALUE));
        final MqttClientStateEntry entry = newEntry(
            new Assertion("delete", KEY, null, null), new Assertion("putIfAbsent", KEY, held, TTL));
        runTasks();
        entry.discard();
        entry.write(this::completed);
        runTasks();

        entry.hold("replica-a", this::completed);
        runTasks();

        assertEquals(2, completions);
        assertEquals(held, stored());
    }

    @Test
    public void shouldTouchHeldRecordToRestartTimeToLive()
    {
        final String held = encode("replica-a");
        final MqttClientStateEntry entry = newEntry(new Assertion("putIfAbsent", KEY, held, TTL), touch());
        runTasks();
        entry.hold("replica-a", this::completed);
        runTasks();
        final long expiring = System.currentTimeMillis() + 1_000L;
        entries.put(KEY, new TestEntry(held, expiring));

        entry.touch();
        runTasks();

        assertEquals(held, stored());
        assertTrue(entries.get(KEY).expiresAt() > expiring + 30_000L);
    }

    @Test
    public void shouldRestoreHeldRecordWhenTouchFindsNoRecord()
    {
        final String loaded = encode(null, MEMBERSHIP);
        final String held = encode("replica-a", MEMBERSHIP);
        entries.put(KEY, new TestEntry(loaded, Long.MAX_VALUE));
        final MqttClientStateEntry entry = newEntry(
            replace(loaded, held), touch(), new Assertion("putIfAbsent", KEY, held, TTL));
        runTasks();
        entry.hold("replica-a", this::completed);
        runTasks();
        entries.remove(KEY);

        entry.touch();
        runTasks();

        assertEquals(held, stored());
    }

    @Test
    public void shouldNotTouchRecordThatIsNotHeld()
    {
        final long expiring = System.currentTimeMillis() + 1_000L;
        entries.put(KEY, new TestEntry(encode(null, MEMBERSHIP), expiring));
        final MqttClientStateEntry entry = newEntry();
        runTasks();

        entry.touch();
        runTasks();

        assertEquals(expiring, entries.get(KEY).expiresAt());
    }

    @Test
    public void shouldNotTouchRecordOfSuccessor()
    {
        final String held = encode("replica-a");
        final String successor = encode("replica-b");
        final MqttClientStateEntry entry = newEntry(new Assertion("putIfAbsent", KEY, held, TTL), replace(held, held));
        runTasks();
        entry.hold("replica-a", this::completed);
        runTasks();
        final long expiring = System.currentTimeMillis() + 1_000L;
        entries.put(KEY, new TestEntry(successor, expiring));
        entry.write(this::completed);
        runTasks();

        entry.touch();
        runTasks();

        assertEquals(successor, stored());
        assertEquals(expiring, entries.get(KEY).expiresAt());
    }

    @Test
    public void shouldTouchHeldRecordOnlyAfterPendingReloadSettles()
    {
        final String held = encode("replica-a");
        final MqttClientStateEntry entry = newEntry(new Assertion("putIfAbsent", KEY, held, TTL), touch());
        runTasks();
        entry.hold("replica-a", this::completed);
        runTasks();
        final long expiring = System.currentTimeMillis() + 1_000L;
        entries.put(KEY, new TestEntry(held, expiring));

        entry.reload(this::completed);
        entry.touch();
        runTasks();

        assertEquals(expiring, entries.get(KEY).expiresAt());

        entry.touch();
        runTasks();

        assertEquals(held, stored());
        assertTrue(entries.get(KEY).expiresAt() > expiring + 30_000L);
    }

    @Test
    public void shouldEndHeldRecordWithDeleteAndReturnItsMemberships()
    {
        final String held = encode("replica-a", MEMBERSHIP);
        final MqttClientStateEntry entry = newEntry(
            new Assertion("putIfAbsent", KEY, held, TTL), new Assertion("delete", KEY, null, null));
        runTasks();
        entry.memberships().add(MEMBERSHIP);
        entry.hold("replica-a", this::completed);
        runTasks();
        assertTrue(entry.holding());

        final List<MqttMembershipRecord> discarded = entry.discard();
        entry.end(this::completed);
        runTasks();

        assertEquals(List.of(MEMBERSHIP), discarded);
        assertEquals(2, completions);
        assertFalse(entry.holding());
        assertNull(entries.get(KEY));
    }

    @Test
    public void shouldEndHeldEmptyRecordWithDelete()
    {
        final String held = encode("replica-a");
        final MqttClientStateEntry entry = newEntry(
            new Assertion("putIfAbsent", KEY, held, TTL), new Assertion("delete", KEY, null, null));
        runTasks();
        entry.hold("replica-a", this::completed);
        runTasks();

        entry.discard();
        entry.end(this::completed);
        runTasks();

        assertEquals(2, completions);
        assertNull(entries.get(KEY));
    }

    @Test
    public void shouldNotEndRecordOfSuccessor()
    {
        final String held = encode("replica-a");
        final String takenOver = encode("replica-b");
        final MqttClientStateEntry entry = newEntry(new Assertion("putIfAbsent", KEY, held, TTL), replace(held, encode(null)));
        runTasks();
        entry.hold("replica-a", this::completed);
        runTasks();
        entries.put(KEY, new TestEntry(takenOver, Long.MAX_VALUE));
        entry.release(this::completed);
        runTasks();

        entry.discard();
        entry.end(this::completed);
        runTasks();

        assertEquals(3, completions);
        assertFalse(entry.holding());
        assertEquals(takenOver, stored());
    }

    private static Assertion touch()
    {
        return new Assertion("touch", KEY, null, TTL);
    }
}
