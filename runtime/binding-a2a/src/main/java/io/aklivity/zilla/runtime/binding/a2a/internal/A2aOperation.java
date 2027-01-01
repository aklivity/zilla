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
package io.aklivity.zilla.runtime.binding.a2a.internal;

import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_CANCEL_TASK;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_GET_AGENT_CARD;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_GET_EXTENDED_AGENT_CARD;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_GET_TASK;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_GET_TASK_PUSH_NOTIFICATION_CONFIG;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_LIST_TASKS;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_LIST_TASK_PUSH_NOTIFICATION_CONFIGS;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_SEND_MESSAGE;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_SEND_STREAMING_MESSAGE;
import static io.aklivity.zilla.runtime.binding.a2a.internal.types.stream.A2aBeginExFW.KIND_SUBSCRIBE_TO_TASK;

public enum A2aOperation
{
    SEND_MESSAGE("SendMessage", false, true),
    SEND_STREAMING_MESSAGE("SendStreamingMessage", true, true),
    GET_TASK("GetTask", false, true),
    LIST_TASKS("ListTasks", false, true),
    CANCEL_TASK("CancelTask", false, true),
    SUBSCRIBE_TO_TASK("SubscribeToTask", true, true),
    CREATE_TASK_PUSH_NOTIFICATION_CONFIG("CreateTaskPushNotificationConfig", false, true),
    GET_TASK_PUSH_NOTIFICATION_CONFIG("GetTaskPushNotificationConfig", false, true),
    LIST_TASK_PUSH_NOTIFICATION_CONFIGS("ListTaskPushNotificationConfigs", false, true),
    DELETE_TASK_PUSH_NOTIFICATION_CONFIG("DeleteTaskPushNotificationConfig", false, true),
    GET_EXTENDED_AGENT_CARD("GetExtendedAgentCard", false, false);

    public static final String AGENT_CARD_METHOD = "GetAgentCard";

    private final String method;
    private final boolean streaming;
    private final boolean content;

    public static String methodOf(
        int kind)
    {
        return switch (kind)
        {
        case KIND_GET_AGENT_CARD -> AGENT_CARD_METHOD;
        case KIND_SEND_MESSAGE -> SEND_MESSAGE.method;
        case KIND_SEND_STREAMING_MESSAGE -> SEND_STREAMING_MESSAGE.method;
        case KIND_GET_TASK -> GET_TASK.method;
        case KIND_LIST_TASKS -> LIST_TASKS.method;
        case KIND_CANCEL_TASK -> CANCEL_TASK.method;
        case KIND_SUBSCRIBE_TO_TASK -> SUBSCRIBE_TO_TASK.method;
        case KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG -> CREATE_TASK_PUSH_NOTIFICATION_CONFIG.method;
        case KIND_GET_TASK_PUSH_NOTIFICATION_CONFIG -> GET_TASK_PUSH_NOTIFICATION_CONFIG.method;
        case KIND_LIST_TASK_PUSH_NOTIFICATION_CONFIGS -> LIST_TASK_PUSH_NOTIFICATION_CONFIGS.method;
        case KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG -> DELETE_TASK_PUSH_NOTIFICATION_CONFIG.method;
        case KIND_GET_EXTENDED_AGENT_CARD -> GET_EXTENDED_AGENT_CARD.method;
        default -> null;
        };
    }

    A2aOperation(
        String method,
        boolean streaming,
        boolean content)
    {
        this.method = method;
        this.streaming = streaming;
        this.content = content;
    }

    public String method()
    {
        return method;
    }

    public boolean streaming()
    {
        return streaming;
    }

    public boolean content()
    {
        return content;
    }

    public boolean message()
    {
        return this == SEND_MESSAGE || this == SEND_STREAMING_MESSAGE;
    }

    public boolean pushConfig()
    {
        return this == CREATE_TASK_PUSH_NOTIFICATION_CONFIG || this == GET_TASK_PUSH_NOTIFICATION_CONFIG ||
            this == LIST_TASK_PUSH_NOTIFICATION_CONFIGS || this == DELETE_TASK_PUSH_NOTIFICATION_CONFIG;
    }

    public boolean pushConfigRead()
    {
        return this == GET_TASK_PUSH_NOTIFICATION_CONFIG || this == LIST_TASK_PUSH_NOTIFICATION_CONFIGS;
    }

    public boolean wrapped()
    {
        return this == SEND_MESSAGE || this == SEND_STREAMING_MESSAGE || this == SUBSCRIBE_TO_TASK;
    }
}
