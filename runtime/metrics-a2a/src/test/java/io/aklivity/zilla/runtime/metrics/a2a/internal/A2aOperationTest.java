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
    public void shouldResolveSendMessageFields()
    {
        A2aBeginExFW beginEx = beginEx(b -> b.sendMessage(m -> m.agent("forecast")));

        assertThat(A2aOperation.SEND_MESSAGE.resolve("operation", beginEx), equalTo("SendMessage"));
        assertThat(A2aOperation.SEND_MESSAGE.resolve("agent", beginEx), equalTo("forecast"));
        assertThat(A2aOperation.SEND_MESSAGE.resolve("task", beginEx), nullValue());
        assertThat(A2aOperation.SEND_MESSAGE.resolve("unknown", beginEx), nullValue());
    }

    @Test
    public void shouldResolveTaskOperationFields()
    {
        assertThat(A2aOperation.GET_TASK.resolve("task",
            beginEx(b -> b.getTask(t -> t.agent("forecast").taskId("t-1")))), equalTo("t-1"));
        assertThat(A2aOperation.CANCEL_TASK.resolve("task",
            beginEx(b -> b.cancelTask(t -> t.taskId("t-2")))), equalTo("t-2"));
        assertThat(A2aOperation.SUBSCRIBE_TO_TASK.resolve("task",
            beginEx(b -> b.subscribeToTask(t -> t.taskId("t-3")))), equalTo("t-3"));
        assertThat(A2aOperation.CREATE_TASK_PUSH_NOTIFICATION_CONFIG.resolve("task",
            beginEx(b -> b.createTaskPushNotificationConfig(t -> t.taskId("t-4")))), equalTo("t-4"));
        assertThat(A2aOperation.GET_TASK_PUSH_NOTIFICATION_CONFIG.resolve("task",
            beginEx(b -> b.getTaskPushNotificationConfig(t -> t.taskId("t-5")))), equalTo("t-5"));
        assertThat(A2aOperation.LIST_TASK_PUSH_NOTIFICATION_CONFIGS.resolve("task",
            beginEx(b -> b.listTaskPushNotificationConfigs(t -> t.taskId("t-6")))), equalTo("t-6"));
        assertThat(A2aOperation.DELETE_TASK_PUSH_NOTIFICATION_CONFIG.resolve("task",
            beginEx(b -> b.deleteTaskPushNotificationConfig(t -> t.taskId("t-7")))), equalTo("t-7"));
    }

    @Test
    public void shouldResolveAgentForEveryOperation()
    {
        assertThat(A2aOperation.GET_AGENT_CARD.resolve("agent",
            beginEx(b -> b.getAgentCard(a -> a.agent("a0")))), equalTo("a0"));
        assertThat(A2aOperation.SEND_STREAMING_MESSAGE.resolve("agent",
            beginEx(b -> b.sendStreamingMessage(a -> a.agent("a1")))), equalTo("a1"));
        assertThat(A2aOperation.GET_TASK.resolve("agent",
            beginEx(b -> b.getTask(a -> a.agent("a2").taskId("t")))), equalTo("a2"));
        assertThat(A2aOperation.LIST_TASKS.resolve("agent",
            beginEx(b -> b.listTasks(a -> a.agent("a3")))), equalTo("a3"));
        assertThat(A2aOperation.CANCEL_TASK.resolve("agent",
            beginEx(b -> b.cancelTask(a -> a.agent("a4").taskId("t")))), equalTo("a4"));
        assertThat(A2aOperation.SUBSCRIBE_TO_TASK.resolve("agent",
            beginEx(b -> b.subscribeToTask(a -> a.agent("a5").taskId("t")))), equalTo("a5"));
        assertThat(A2aOperation.CREATE_TASK_PUSH_NOTIFICATION_CONFIG.resolve("agent",
            beginEx(b -> b.createTaskPushNotificationConfig(a -> a.agent("a6").taskId("t")))), equalTo("a6"));
        assertThat(A2aOperation.GET_TASK_PUSH_NOTIFICATION_CONFIG.resolve("agent",
            beginEx(b -> b.getTaskPushNotificationConfig(a -> a.agent("a7").taskId("t")))), equalTo("a7"));
        assertThat(A2aOperation.LIST_TASK_PUSH_NOTIFICATION_CONFIGS.resolve("agent",
            beginEx(b -> b.listTaskPushNotificationConfigs(a -> a.agent("a8").taskId("t")))), equalTo("a8"));
        assertThat(A2aOperation.DELETE_TASK_PUSH_NOTIFICATION_CONFIG.resolve("agent",
            beginEx(b -> b.deleteTaskPushNotificationConfig(a -> a.agent("a9").taskId("t")))), equalTo("a9"));
        assertThat(A2aOperation.GET_EXTENDED_AGENT_CARD.resolve("agent",
            beginEx(b -> b.getExtendedAgentCard(a -> a.agent("a10")))), equalTo("a10"));
    }

    @Test
    public void shouldResolveNoAgentWhenAbsent()
    {
        assertThat(A2aOperation.GET_AGENT_CARD.resolve("agent", beginEx(b -> b.getAgentCard(a -> a.timeout(0)))), nullValue());
        assertThat(A2aOperation.GET_AGENT_CARD.resolve("task", beginEx(b -> b.getAgentCard(a -> a.timeout(0)))), nullValue());
    }

    @Test
    public void shouldReturnMetadata()
    {
        assertThat(A2aOperation.SEND_STREAMING_MESSAGE.kind(), equalTo(A2aBeginExFW.KIND_SEND_STREAMING_MESSAGE));
        assertThat(A2aOperation.SEND_STREAMING_MESSAGE.operation(), equalTo("SendStreamingMessage"));
        assertThat(A2aOperation.SEND_STREAMING_MESSAGE.summary(), equalTo("SendStreamingMessage requests"));
    }

    @Test
    public void shouldUseSpecOperationNames()
    {
        assertThat(A2aOperation.GET_AGENT_CARD.operation(), equalTo("GetAgentCard"));
        assertThat(A2aOperation.SEND_MESSAGE.operation(), equalTo("SendMessage"));
        assertThat(A2aOperation.GET_TASK.operation(), equalTo("GetTask"));
        assertThat(A2aOperation.LIST_TASKS.operation(), equalTo("ListTasks"));
        assertThat(A2aOperation.CANCEL_TASK.operation(), equalTo("CancelTask"));
        assertThat(A2aOperation.SUBSCRIBE_TO_TASK.operation(), equalTo("SubscribeToTask"));
        assertThat(A2aOperation.CREATE_TASK_PUSH_NOTIFICATION_CONFIG.operation(),
            equalTo("CreateTaskPushNotificationConfig"));
        assertThat(A2aOperation.GET_TASK_PUSH_NOTIFICATION_CONFIG.operation(),
            equalTo("GetTaskPushNotificationConfig"));
        assertThat(A2aOperation.LIST_TASK_PUSH_NOTIFICATION_CONFIGS.operation(),
            equalTo("ListTaskPushNotificationConfigs"));
        assertThat(A2aOperation.DELETE_TASK_PUSH_NOTIFICATION_CONFIG.operation(),
            equalTo("DeleteTaskPushNotificationConfig"));
        assertThat(A2aOperation.GET_EXTENDED_AGENT_CARD.operation(), equalTo("GetExtendedAgentCard"));
    }

    @Test
    public void shouldPluralizeMetricSegments()
    {
        assertThat(A2aOperation.GET_AGENT_CARD.metric(), equalTo("agent.cards.get"));
        assertThat(A2aOperation.SEND_MESSAGE.metric(), equalTo("messages.send"));
        assertThat(A2aOperation.SEND_STREAMING_MESSAGE.metric(), equalTo("messages.stream"));
        assertThat(A2aOperation.GET_TASK.metric(), equalTo("tasks.get"));
        assertThat(A2aOperation.LIST_TASKS.metric(), equalTo("tasks.list"));
        assertThat(A2aOperation.CANCEL_TASK.metric(), equalTo("tasks.cancel"));
        assertThat(A2aOperation.SUBSCRIBE_TO_TASK.metric(), equalTo("tasks.subscribe"));
        assertThat(A2aOperation.CREATE_TASK_PUSH_NOTIFICATION_CONFIG.metric(), equalTo("tasks.push.configs.create"));
        assertThat(A2aOperation.GET_TASK_PUSH_NOTIFICATION_CONFIG.metric(), equalTo("tasks.push.configs.get"));
        assertThat(A2aOperation.LIST_TASK_PUSH_NOTIFICATION_CONFIGS.metric(), equalTo("tasks.push.configs.list"));
        assertThat(A2aOperation.DELETE_TASK_PUSH_NOTIFICATION_CONFIG.metric(), equalTo("tasks.push.configs.delete"));
        assertThat(A2aOperation.GET_EXTENDED_AGENT_CARD.metric(), equalTo("agent.cards.extended.get"));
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
