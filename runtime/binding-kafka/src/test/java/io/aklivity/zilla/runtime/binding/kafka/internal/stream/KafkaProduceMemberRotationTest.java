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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class KafkaProduceMemberRotationTest
{
    @Test
    public void shouldDrainEveryMember()
    {
        final List<TestMember> members = members(3, 2, -1);

        KafkaProduceMemberRotation.drain(members, 0, 0L);

        members.forEach(m -> assertEquals(2, m.offset()));
    }

    @Test
    public void shouldStartFromIndexBeyondMembers()
    {
        final List<TestMember> members = members(3, 2, -1);

        KafkaProduceMemberRotation.drain(members, 7, 0L);

        members.forEach(m -> assertEquals(2, m.offset()));
    }

    @Test
    public void shouldDrainNoMembersWhenEmpty()
    {
        final List<TestMember> members = new ArrayList<>();

        assertEquals(0, KafkaProduceMemberRotation.drain(members, 0, 0L));
    }

    @Test
    public void shouldStayOnMemberDrainingMessage()
    {
        final List<TestMember> members = members(3, 2, -1);
        members.get(1).draining = true;

        final int index = KafkaProduceMemberRotation.drain(members, 0, 0L);

        assertEquals(1, index);
        assertEquals(1, members.get(0).offset());
    }

    @Test
    public void shouldDrainRemainingMembersWhenMemberRemovedWhileDraining()
    {
        final List<TestMember> members = members(6, 3, 2);

        KafkaProduceMemberRotation.drain(members, 0, 0L);

        assertEquals(5, members.size());
        assertFalse(members.stream().anyMatch(m -> m.closing));
        members.forEach(m -> assertEquals(3, m.offset()));
    }

    @Test
    public void shouldDrainRemainingMembersWhenMemberRemovedWhileDrainingFromAnyIndex()
    {
        for (int start = 0; start < 6; start++)
        {
            final List<TestMember> members = members(6, 3, 2);

            KafkaProduceMemberRotation.drain(members, start, 0L);

            assertEquals(5, members.size());
            members.forEach(m -> assertEquals(3, m.offset()));
        }
    }

    @Test
    public void shouldDrainWhenOnlyMemberRemovedWhileDraining()
    {
        final List<TestMember> members = members(1, 2, 0);

        KafkaProduceMemberRotation.drain(members, 0, 0L);

        assertTrue(members.isEmpty());
    }

    @Test
    public void shouldDrainRemainingEntriesWhenEveryMemberRemovedWhileDraining()
    {
        final List<TestMember> members = members(3, 2, 2);
        members.get(0).closing = true;
        members.get(1).closing = true;

        KafkaProduceMemberRotation.drain(members, 0, 0L);

        assertTrue(members.isEmpty());
    }

    @Test
    public void shouldDrainRemainingMemberWhenOthersRemovedWhileDraining()
    {
        final List<TestMember> members = members(3, 2, -1);
        members.get(0).closing = true;
        members.get(1).closing = true;

        KafkaProduceMemberRotation.drain(members, 0, 0L);

        assertEquals(1, members.size());
        assertEquals(2, members.get(0).offset());
    }

    private static List<TestMember> members(
        int count,
        int entries,
        int closing)
    {
        final List<TestMember> members = new ArrayList<>();
        for (int index = 0; index < count; index++)
        {
            members.add(new TestMember(members, entries, index == closing));
        }
        return members;
    }

    private static final class TestMember implements KafkaProduceMemberRotation.Member
    {
        private final List<TestMember> members;
        private final int entries;

        private int offset;
        private boolean closing;
        private boolean draining;

        TestMember(
            List<TestMember> members,
            int entries,
            boolean closing)
        {
            this.members = members;
            this.entries = entries;
            this.closing = closing;
        }

        @Override
        public long offset()
        {
            return offset;
        }

        @Override
        public void drain(
            long traceId)
        {
            if (offset < entries)
            {
                if (closing && offset == entries - 1)
                {
                    members.remove(this);
                }
                else
                {
                    offset++;
                }
            }
        }

        @Override
        public boolean draining()
        {
            return draining;
        }
    }
}
