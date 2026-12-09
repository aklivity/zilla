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
import static org.hamcrest.Matchers.equalTo;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class MqttRetainedReplicaTest
{
    private final MqttRetainedReplica<String> replica = new MqttRetainedReplica<>();

    @Test
    public void shouldReplayRetainedMessageMatchingPattern()
    {
        replica.retain("sensor/one", "one");
        replica.retain("sensor/two", "two");
        replica.retain("other/one", "other");

        assertThat(replay("sensor/one"), contains("one"));
        assertThat(replay("sensor/+"), containsInAnyOrder("one", "two"));
        assertThat(replay("#"), containsInAnyOrder("one", "two", "other"));
        assertThat(replay("missing/#"), empty());
    }

    @Test
    public void shouldReplaceRetainedMessageForSameTopic()
    {
        replica.retain("sensor/one", "first");
        replica.retain("sensor/one", "second");

        assertThat(replay("sensor/one"), contains("second"));
        assertThat(replica.size(), equalTo(1));
    }

    @Test
    public void shouldClearRetainedMessage()
    {
        replica.retain("sensor/one", "one");
        replica.clear("sensor/one");

        assertThat(replay("sensor/one"), empty());
        assertThat(replica.size(), equalTo(0));
    }

    @Test
    public void shouldIgnoreClearOfUnknownTopic()
    {
        replica.clear("sensor/one");

        assertThat(replica.size(), equalTo(0));
    }

    private List<String> replay(
        String pattern)
    {
        final List<String> replayed = new ArrayList<>();
        replica.forEachMatching(pattern, replayed::add);
        return replayed;
    }
}
