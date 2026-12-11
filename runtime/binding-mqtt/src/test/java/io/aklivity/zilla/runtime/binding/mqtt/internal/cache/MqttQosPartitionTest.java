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
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;

import org.junit.Test;

public class MqttQosPartitionTest
{
    @Test
    public void shouldAcceptEachPublishQosOnExactlyOneStreamOfFilter()
    {
        for (int filterQos = 0; filterQos <= 2; filterQos++)
        {
            for (int publishQos = 0; publishQos <= 2; publishQos++)
            {
                int accepting = 0;
                for (int streamQos = 0; streamQos <= filterQos; streamQos++)
                {
                    if (MqttQosPartition.accepts(streamQos, filterQos, publishQos))
                    {
                        accepting++;
                    }
                }

                assertThat("filter " + filterQos + " publish " + publishQos, accepting, equalTo(1));
            }
        }
    }

    @Test
    public void shouldAcceptEveryPublishQosOnlyForAtMostOnceFilter()
    {
        assertThat(MqttQosPartition.accepts(0, 0, 0), is(true));
        assertThat(MqttQosPartition.accepts(0, 0, 1), is(true));
        assertThat(MqttQosPartition.accepts(0, 0, 2), is(true));
    }

    @Test
    public void shouldAcceptAtLeastOnceAndAboveOnAtLeastOnceStream()
    {
        assertThat(MqttQosPartition.accepts(1, 1, 0), is(false));
        assertThat(MqttQosPartition.accepts(1, 1, 1), is(true));
        assertThat(MqttQosPartition.accepts(1, 1, 2), is(true));
    }

    @Test
    public void shouldAcceptOnlyAtMostOnceOnAtMostOnceStreamOfAtLeastOnceFilter()
    {
        assertThat(MqttQosPartition.accepts(0, 1, 0), is(true));
        assertThat(MqttQosPartition.accepts(0, 1, 1), is(false));
        assertThat(MqttQosPartition.accepts(0, 1, 2), is(false));
    }

    @Test
    public void shouldAcceptOnlyOwnQosOnEveryStreamOfExactlyOnceFilter()
    {
        for (int streamQos = 0; streamQos <= 2; streamQos++)
        {
            for (int publishQos = 0; publishQos <= 2; publishQos++)
            {
                assertThat("stream " + streamQos + " publish " + publishQos,
                    MqttQosPartition.accepts(streamQos, 2, publishQos), is(streamQos == publishQos));
            }
        }
    }
}
