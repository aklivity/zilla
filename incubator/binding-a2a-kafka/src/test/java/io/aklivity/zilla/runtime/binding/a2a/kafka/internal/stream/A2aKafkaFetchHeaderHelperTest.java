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
package io.aklivity.zilla.runtime.binding.a2a.kafka.internal.stream;

import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.stream.A2aKafkaFetchHeaderHelper.NO_KIND;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.stream.A2aKafkaFetchHeaderHelper.STATUS_OK;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.A2aFlag;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.A2aTaskState;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.OctetsFW;

public class A2aKafkaFetchHeaderHelperTest
{
    private final A2aKafkaFetchHeaderHelper helper = new A2aKafkaFetchHeaderHelper();

    @Test
    public void shouldDefaultWithoutExtension()
    {
        helper.visit(new OctetsFW());

        assertEquals(NO_KIND, helper.kind);
        assertEquals(STATUS_OK, helper.status);
        assertEquals(0, helper.deferred);
        assertNull(helper.taskId);
        assertNull(helper.message);
        assertEquals(A2aTaskState.UNSPECIFIED, helper.taskState());
    }

    @Test
    public void shouldMapWireStateToTaskState()
    {
        helper.state = "TASK_STATE_INPUT_REQUIRED";

        assertEquals(A2aTaskState.INPUT_REQUIRED, helper.taskState());
    }

    @Test
    public void shouldIgnoreUnknownState()
    {
        helper.state = "WORKING";

        assertEquals(A2aTaskState.UNSPECIFIED, helper.taskState());

        helper.state = "TASK_STATE_UNKNOWN";

        assertEquals(A2aTaskState.UNSPECIFIED, helper.taskState());
    }

    @Test
    public void shouldMapFlagHeaders()
    {
        assertEquals(A2aFlag.TRUE, A2aKafkaFetchHeaderHelper.flagOf("true"));
        assertEquals(A2aFlag.FALSE, A2aKafkaFetchHeaderHelper.flagOf("false"));
        assertEquals(A2aFlag.UNSPECIFIED, A2aKafkaFetchHeaderHelper.flagOf("maybe"));
        assertEquals(A2aFlag.UNSPECIFIED, A2aKafkaFetchHeaderHelper.flagOf(null));
    }

    @Test
    public void shouldDefaultFlagsToUnspecified()
    {
        helper.visit(new OctetsFW());

        assertEquals(A2aFlag.UNSPECIFIED, helper.append);
        assertEquals(A2aFlag.UNSPECIFIED, helper.lastChunk);
    }
}
