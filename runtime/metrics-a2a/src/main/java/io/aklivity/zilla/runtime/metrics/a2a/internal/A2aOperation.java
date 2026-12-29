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

import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_CANCEL_TASK;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_GET_AGENT_CARD;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_GET_EXTENDED_AGENT_CARD;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_GET_TASK;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_GET_TASK_PUSH_NOTIFICATION_CONFIG;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_LIST_TASKS;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_LIST_TASK_PUSH_NOTIFICATION_CONFIGS;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_SEND_MESSAGE;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_SEND_STREAMING_MESSAGE;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_SUBSCRIBE_TO_TASK;

import io.aklivity.zilla.runtime.metrics.a2a.internal.types.String16FW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW;

enum A2aOperation
{
    GET_AGENT_CARD(KIND_GET_AGENT_CARD, "GetAgentCard", "agent.cards.get", "GetAgentCard requests"),
    SEND_MESSAGE(KIND_SEND_MESSAGE, "SendMessage", "messages.send", "SendMessage requests"),
    SEND_STREAMING_MESSAGE(
        KIND_SEND_STREAMING_MESSAGE,
        "SendStreamingMessage",
        "messages.stream",
        "SendStreamingMessage requests"),
    GET_TASK(KIND_GET_TASK, "GetTask", "tasks.get", "GetTask requests"),
    LIST_TASKS(KIND_LIST_TASKS, "ListTasks", "tasks.list", "ListTasks requests"),
    CANCEL_TASK(KIND_CANCEL_TASK, "CancelTask", "tasks.cancel", "CancelTask requests"),
    SUBSCRIBE_TO_TASK(KIND_SUBSCRIBE_TO_TASK, "SubscribeToTask", "tasks.subscribe", "SubscribeToTask requests"),
    CREATE_TASK_PUSH_NOTIFICATION_CONFIG(
        KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG,
        "CreateTaskPushNotificationConfig",
        "tasks.push.configs.create",
        "CreateTaskPushNotificationConfig requests"),
    GET_TASK_PUSH_NOTIFICATION_CONFIG(
        KIND_GET_TASK_PUSH_NOTIFICATION_CONFIG,
        "GetTaskPushNotificationConfig",
        "tasks.push.configs.get",
        "GetTaskPushNotificationConfig requests"),
    LIST_TASK_PUSH_NOTIFICATION_CONFIGS(
        KIND_LIST_TASK_PUSH_NOTIFICATION_CONFIGS,
        "ListTaskPushNotificationConfigs",
        "tasks.push.configs.list",
        "ListTaskPushNotificationConfigs requests"),
    DELETE_TASK_PUSH_NOTIFICATION_CONFIG(
        KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG,
        "DeleteTaskPushNotificationConfig",
        "tasks.push.configs.delete",
        "DeleteTaskPushNotificationConfig requests"),
    GET_EXTENDED_AGENT_CARD(
        KIND_GET_EXTENDED_AGENT_CARD,
        "GetExtendedAgentCard",
        "agent.cards.extended.get",
        "GetExtendedAgentCard requests");

    private final int kind;
    private final String operation;
    private final String metric;
    private final String summary;

    A2aOperation(
        int kind,
        String operation,
        String metric,
        String summary)
    {
        this.kind = kind;
        this.operation = operation;
        this.metric = metric;
        this.summary = summary;
    }

    int kind()
    {
        return kind;
    }

    String operation()
    {
        return operation;
    }

    String metric()
    {
        return metric;
    }

    String summary()
    {
        return summary;
    }

    String resolve(
        String field,
        A2aBeginExFW beginEx)
    {
        String value;
        switch (field)
        {
        case "operation":
            value = operation;
            break;
        case "agent":
            value = agent(beginEx);
            break;
        case "task":
            value = task(beginEx);
            break;
        default:
            value = null;
            break;
        }
        return value;
    }

    private String agent(
        A2aBeginExFW beginEx)
    {
        String value;
        switch (kind)
        {
        case KIND_GET_AGENT_CARD:
            value = asString(beginEx.getAgentCard().agent());
            break;
        case KIND_SEND_MESSAGE:
            value = asString(beginEx.sendMessage().agent());
            break;
        case KIND_SEND_STREAMING_MESSAGE:
            value = asString(beginEx.sendStreamingMessage().agent());
            break;
        case KIND_GET_TASK:
            value = asString(beginEx.getTask().agent());
            break;
        case KIND_LIST_TASKS:
            value = asString(beginEx.listTasks().agent());
            break;
        case KIND_CANCEL_TASK:
            value = asString(beginEx.cancelTask().agent());
            break;
        case KIND_SUBSCRIBE_TO_TASK:
            value = asString(beginEx.subscribeToTask().agent());
            break;
        case KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG:
            value = asString(beginEx.createTaskPushNotificationConfig().agent());
            break;
        case KIND_GET_TASK_PUSH_NOTIFICATION_CONFIG:
            value = asString(beginEx.getTaskPushNotificationConfig().agent());
            break;
        case KIND_LIST_TASK_PUSH_NOTIFICATION_CONFIGS:
            value = asString(beginEx.listTaskPushNotificationConfigs().agent());
            break;
        case KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG:
            value = asString(beginEx.deleteTaskPushNotificationConfig().agent());
            break;
        case KIND_GET_EXTENDED_AGENT_CARD:
            value = asString(beginEx.getExtendedAgentCard().agent());
            break;
        default:
            value = null;
            break;
        }
        return value;
    }

    private String task(
        A2aBeginExFW beginEx)
    {
        String value;
        switch (kind)
        {
        case KIND_GET_TASK:
            value = asString(beginEx.getTask().taskId());
            break;
        case KIND_CANCEL_TASK:
            value = asString(beginEx.cancelTask().taskId());
            break;
        case KIND_SUBSCRIBE_TO_TASK:
            value = asString(beginEx.subscribeToTask().taskId());
            break;
        case KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG:
            value = asString(beginEx.createTaskPushNotificationConfig().taskId());
            break;
        case KIND_GET_TASK_PUSH_NOTIFICATION_CONFIG:
            value = asString(beginEx.getTaskPushNotificationConfig().taskId());
            break;
        case KIND_LIST_TASK_PUSH_NOTIFICATION_CONFIGS:
            value = asString(beginEx.listTaskPushNotificationConfigs().taskId());
            break;
        case KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG:
            value = asString(beginEx.deleteTaskPushNotificationConfig().taskId());
            break;
        default:
            value = null;
            break;
        }
        return value;
    }

    private static String asString(
        String16FW value)
    {
        return value != null ? value.asString() : null;
    }
}
