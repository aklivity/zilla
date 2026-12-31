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
package io.aklivity.zilla.runtime.binding.a2a.kafka.internal.config;

import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_CANCEL_TASK;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_GET_AGENT_CARD;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_GET_EXTENDED_AGENT_CARD;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_GET_TASK;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_LIST_TASKS;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_SEND_MESSAGE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_SEND_STREAMING_MESSAGE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_SUBSCRIBE_TO_TASK;

public enum A2aKafkaOperation
{
    SEND_MESSAGE("SendMessage", KIND_SEND_MESSAGE),
    SEND_STREAMING_MESSAGE("SendStreamingMessage", KIND_SEND_STREAMING_MESSAGE, true),
    GET_TASK("GetTask", KIND_GET_TASK),
    LIST_TASKS("ListTasks", KIND_LIST_TASKS),
    CANCEL_TASK("CancelTask", KIND_CANCEL_TASK),
    SUBSCRIBE_TO_TASK("SubscribeToTask", KIND_SUBSCRIBE_TO_TASK, true),
    CREATE_TASK_PUSH_NOTIFICATION_CONFIG("CreateTaskPushNotificationConfig",
        KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG, false, true),
    DELETE_TASK_PUSH_NOTIFICATION_CONFIG("DeleteTaskPushNotificationConfig",
        KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG, false, true),
    GET_AGENT_CARD("GetAgentCard", KIND_GET_AGENT_CARD, false, false, false),
    GET_EXTENDED_AGENT_CARD("GetExtendedAgentCard", KIND_GET_EXTENDED_AGENT_CARD, false, false, false);

    public final String named;
    public final int kind;
    public final boolean streaming;
    public final boolean pushRegistration;
    public final boolean content;

    A2aKafkaOperation(
        String named,
        int kind)
    {
        this(named, kind, false, false);
    }

    A2aKafkaOperation(
        String named,
        int kind,
        boolean streaming)
    {
        this(named, kind, streaming, false);
    }

    A2aKafkaOperation(
        String named,
        int kind,
        boolean streaming,
        boolean pushRegistration)
    {
        this(named, kind, streaming, pushRegistration, true);
    }

    A2aKafkaOperation(
        String named,
        int kind,
        boolean streaming,
        boolean pushRegistration,
        boolean content)
    {
        this.named = named;
        this.kind = kind;
        this.streaming = streaming;
        this.pushRegistration = pushRegistration;
        this.content = content;
    }

    public static A2aKafkaOperation ofKind(
        int kind)
    {
        A2aKafkaOperation operation = null;

        for (A2aKafkaOperation candidate : values())
        {
            if (candidate.kind == kind)
            {
                operation = candidate;
                break;
            }
        }

        return operation;
    }
}
