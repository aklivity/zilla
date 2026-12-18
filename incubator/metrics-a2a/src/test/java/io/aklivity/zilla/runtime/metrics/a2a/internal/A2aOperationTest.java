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
package io.aklivity.zilla.runtime.metrics.a2a.internal;

import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.CoreMatchers.nullValue;
import static org.hamcrest.MatcherAssert.assertThat;

import java.util.function.Consumer;

import org.junit.Test;

import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW;

public class A2aOperationTest
{
    @Test
    public void shouldResolveMessageSendFields()
    {
        A2aBeginExFW beginEx = beginEx(b -> b.messageSend(m -> m.agent("forecast")));

        assertThat(A2aOperation.MESSAGE_SEND.resolve("operation", beginEx), equalTo("message.send"));
        assertThat(A2aOperation.MESSAGE_SEND.resolve("agent", beginEx), equalTo("forecast"));
        assertThat(A2aOperation.MESSAGE_SEND.resolve("task", beginEx), nullValue());
        assertThat(A2aOperation.MESSAGE_SEND.resolve("unknown", beginEx), nullValue());
    }

    @Test
    public void shouldResolveTaskOperationFields()
    {
        assertThat(A2aOperation.TASKS_GET.resolve("task",
            beginEx(b -> b.tasksGet(t -> t.agent("forecast").taskId("t-1")))), equalTo("t-1"));
        assertThat(A2aOperation.TASKS_CANCEL.resolve("task",
            beginEx(b -> b.tasksCancel(t -> t.taskId("t-2")))), equalTo("t-2"));
        assertThat(A2aOperation.TASKS_SUBSCRIBE.resolve("task",
            beginEx(b -> b.tasksSubscribe(t -> t.taskId("t-3")))), equalTo("t-3"));
        assertThat(A2aOperation.PUSH_CONFIG_CREATE.resolve("task",
            beginEx(b -> b.pushConfigCreate(t -> t.taskId("t-4")))), equalTo("t-4"));
        assertThat(A2aOperation.PUSH_CONFIG_GET.resolve("task",
            beginEx(b -> b.pushConfigGet(t -> t.taskId("t-5")))), equalTo("t-5"));
        assertThat(A2aOperation.PUSH_CONFIG_LIST.resolve("task",
            beginEx(b -> b.pushConfigList(t -> t.taskId("t-6")))), equalTo("t-6"));
        assertThat(A2aOperation.PUSH_CONFIG_DELETE.resolve("task",
            beginEx(b -> b.pushConfigDelete(t -> t.taskId("t-7")))), equalTo("t-7"));
    }

    @Test
    public void shouldResolveAgentForEveryOperation()
    {
        assertThat(A2aOperation.AGENT_CARD.resolve("agent",
            beginEx(b -> b.agentCard(a -> a.agent("a0")))), equalTo("a0"));
        assertThat(A2aOperation.MESSAGE_STREAM.resolve("agent",
            beginEx(b -> b.messageStream(a -> a.agent("a1")))), equalTo("a1"));
        assertThat(A2aOperation.TASKS_GET.resolve("agent",
            beginEx(b -> b.tasksGet(a -> a.agent("a2").taskId("t")))), equalTo("a2"));
        assertThat(A2aOperation.TASKS_LIST.resolve("agent",
            beginEx(b -> b.tasksList(a -> a.agent("a3")))), equalTo("a3"));
        assertThat(A2aOperation.TASKS_CANCEL.resolve("agent",
            beginEx(b -> b.tasksCancel(a -> a.agent("a4").taskId("t")))), equalTo("a4"));
        assertThat(A2aOperation.TASKS_SUBSCRIBE.resolve("agent",
            beginEx(b -> b.tasksSubscribe(a -> a.agent("a5").taskId("t")))), equalTo("a5"));
        assertThat(A2aOperation.PUSH_CONFIG_CREATE.resolve("agent",
            beginEx(b -> b.pushConfigCreate(a -> a.agent("a6").taskId("t")))), equalTo("a6"));
        assertThat(A2aOperation.PUSH_CONFIG_GET.resolve("agent",
            beginEx(b -> b.pushConfigGet(a -> a.agent("a7").taskId("t")))), equalTo("a7"));
        assertThat(A2aOperation.PUSH_CONFIG_LIST.resolve("agent",
            beginEx(b -> b.pushConfigList(a -> a.agent("a8").taskId("t")))), equalTo("a8"));
        assertThat(A2aOperation.PUSH_CONFIG_DELETE.resolve("agent",
            beginEx(b -> b.pushConfigDelete(a -> a.agent("a9").taskId("t")))), equalTo("a9"));
        assertThat(A2aOperation.EXTENDED_AGENT_CARD.resolve("agent",
            beginEx(b -> b.extendedAgentCard(a -> a.agent("a10")))), equalTo("a10"));
    }

    @Test
    public void shouldResolveNoAgentWhenAbsent()
    {
        assertThat(A2aOperation.AGENT_CARD.resolve("agent", beginEx(b -> b.agentCard(a -> a.timeout(0)))), nullValue());
        assertThat(A2aOperation.AGENT_CARD.resolve("task", beginEx(b -> b.agentCard(a -> a.timeout(0)))), nullValue());
    }

    @Test
    public void shouldReturnMetadata()
    {
        assertThat(A2aOperation.MESSAGE_STREAM.kind(), equalTo(A2aBeginExFW.KIND_MESSAGE_STREAM));
        assertThat(A2aOperation.MESSAGE_STREAM.segment(), equalTo("message.stream"));
        assertThat(A2aOperation.MESSAGE_STREAM.summary(), equalTo("message streams"));
    }

    @Test
    public void shouldPluralizeMetricSegments()
    {
        assertThat(A2aOperation.AGENT_CARD.metric(), equalTo("agent.cards.get"));
        assertThat(A2aOperation.MESSAGE_SEND.metric(), equalTo("messages.send"));
        assertThat(A2aOperation.MESSAGE_STREAM.metric(), equalTo("messages.stream"));
        assertThat(A2aOperation.TASKS_GET.metric(), equalTo("tasks.get"));
        assertThat(A2aOperation.TASKS_LIST.metric(), equalTo("tasks.list"));
        assertThat(A2aOperation.TASKS_CANCEL.metric(), equalTo("tasks.cancel"));
        assertThat(A2aOperation.TASKS_SUBSCRIBE.metric(), equalTo("tasks.subscribe"));
        assertThat(A2aOperation.PUSH_CONFIG_CREATE.metric(), equalTo("push.configs.create"));
        assertThat(A2aOperation.PUSH_CONFIG_GET.metric(), equalTo("push.configs.get"));
        assertThat(A2aOperation.PUSH_CONFIG_LIST.metric(), equalTo("push.configs.list"));
        assertThat(A2aOperation.PUSH_CONFIG_DELETE.metric(), equalTo("push.configs.delete"));
        assertThat(A2aOperation.EXTENDED_AGENT_CARD.metric(), equalTo("extended.agent.cards.get"));
    }

    private static A2aBeginExFW beginEx(
        Consumer<A2aBeginExFW.Builder> mutator)
    {
        A2aBeginExFW.Builder builder = new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(new byte[256]), 0, 256)
            .typeId(0);
        mutator.accept(builder);
        return builder.build();
    }
}
