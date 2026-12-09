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
package io.aklivity.zilla.runtime.binding.mqtt.internal.cache;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class MqttPeerReconcilerTest
{
    private final List<Long> opened = new ArrayList<>();
    private final List<Long> closed = new ArrayList<>();

    @Test
    public void shouldOpenStreamsForNewOwners()
    {
        final List<Long> streams = new ArrayList<>(List.of(1L));

        reconcile(streams, 1L, 2L, 3L);

        assertThat(streams, containsInAnyOrder(1L, 2L, 3L));
        assertThat(opened, containsInAnyOrder(2L, 3L));
        assertThat(closed, empty());
    }

    @Test
    public void shouldCloseStreamsForDepartedOwners()
    {
        final List<Long> streams = new ArrayList<>(List.of(1L, 2L, 3L));

        reconcile(streams, 1L);

        assertThat(streams, contains(1L));
        assertThat(opened, empty());
        assertThat(closed, containsInAnyOrder(2L, 3L));
    }

    @Test
    public void shouldKeepStreamsForRetainedOwners()
    {
        final List<Long> streams = new ArrayList<>(List.of(1L, 2L));

        reconcile(streams, 2L, 1L);

        assertThat(streams, containsInAnyOrder(1L, 2L));
        assertThat(opened, empty());
        assertThat(closed, empty());
    }

    @Test
    public void shouldReplaceStreamsWhenOwnersChange()
    {
        final List<Long> streams = new ArrayList<>(List.of(1L, 2L));

        reconcile(streams, 2L, 3L);

        assertThat(streams, containsInAnyOrder(2L, 3L));
        assertThat(opened, contains(3L));
        assertThat(closed, contains(1L));
    }

    @Test
    public void shouldOpenEachRepeatedOwnerOnce()
    {
        final List<Long> streams = new ArrayList<>();

        reconcile(streams, 4L, 4L);

        assertThat(streams, contains(4L));
        assertThat(opened, contains(4L));
    }

    @Test
    public void shouldCloseAllStreamsWhenNoOwnersRemain()
    {
        final List<Long> streams = new ArrayList<>(List.of(1L, 2L));

        reconcile(streams);

        assertThat(streams, empty());
        assertThat(closed, containsInAnyOrder(1L, 2L));
    }

    private void reconcile(
        List<Long> streams,
        long... owners)
    {
        MqttPeerReconciler.reconcile(streams, Long::longValue, owners,
            owner ->
            {
                opened.add(owner);
                return owner;
            },
            closed::add);
    }
}
