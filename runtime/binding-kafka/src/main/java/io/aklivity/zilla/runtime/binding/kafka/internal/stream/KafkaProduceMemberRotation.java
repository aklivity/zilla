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

import java.util.List;

final class KafkaProduceMemberRotation
{
    interface Member
    {
        long offset();

        void drain(
            long traceId);

        boolean draining();
    }

    static <M extends Member> int drain(
        List<M> members,
        int index,
        long traceId)
    {
        int current = index;
        int notProgressing = 0;
        while (notProgressing < members.size())
        {
            current = current >= members.size() ? 0 : current;

            final M member = members.get(current);
            final long offset = member.offset();

            member.drain(traceId);

            if (member.draining())
            {
                break;
            }

            final boolean removed = current >= members.size() || members.get(current) != member;

            if (!removed)
            {
                current++;
            }

            notProgressing = removed || member.offset() > offset ? 0 : notProgressing + 1;
        }

        return current;
    }

    private KafkaProduceMemberRotation()
    {
    }
}
