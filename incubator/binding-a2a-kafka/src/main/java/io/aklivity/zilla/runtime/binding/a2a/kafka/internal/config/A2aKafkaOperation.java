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

import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.config.A2aKafkaReplyShape.DIRECT;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.config.A2aKafkaReplyShape.PLAIN;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.config.A2aKafkaReplyShape.WRAPPED;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_CANCEL_TASK;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_GET_TASK;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_GET_TASK_PUSH_NOTIFICATION_CONFIG;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_LIST_TASKS;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_LIST_TASK_PUSH_NOTIFICATION_CONFIGS;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_SEND_MESSAGE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_SEND_STREAMING_MESSAGE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_SUBSCRIBE_TO_TASK;

public enum A2aKafkaOperation
{
    SEND_MESSAGE("SendMessage", KIND_SEND_MESSAGE),
    SEND_STREAMING_MESSAGE("SendStreamingMessage", KIND_SEND_STREAMING_MESSAGE, WRAPPED, true),
    GET_TASK("GetTask", KIND_GET_TASK, DIRECT),
    LIST_TASKS("ListTasks", KIND_LIST_TASKS, PLAIN),
    CANCEL_TASK("CancelTask", KIND_CANCEL_TASK, DIRECT),
    SUBSCRIBE_TO_TASK("SubscribeToTask", KIND_SUBSCRIBE_TO_TASK, WRAPPED, true),
    CREATE_TASK_PUSH_NOTIFICATION_CONFIG("CreateTaskPushNotificationConfig", KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG, PLAIN),
    GET_TASK_PUSH_NOTIFICATION_CONFIG("GetTaskPushNotificationConfig", KIND_GET_TASK_PUSH_NOTIFICATION_CONFIG, PLAIN),
    LIST_TASK_PUSH_NOTIFICATION_CONFIGS("ListTaskPushNotificationConfigs", KIND_LIST_TASK_PUSH_NOTIFICATION_CONFIGS, PLAIN),
    DELETE_TASK_PUSH_NOTIFICATION_CONFIG("DeleteTaskPushNotificationConfig", KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG, PLAIN);

    public final String named;
    public final int kind;
    public final A2aKafkaReplyShape reply;
    public final boolean streaming;

    A2aKafkaOperation(
        String named,
        int kind)
    {
        this(named, kind, WRAPPED);
    }

    A2aKafkaOperation(
        String named,
        int kind,
        A2aKafkaReplyShape reply)
    {
        this(named, kind, reply, false);
    }

    A2aKafkaOperation(
        String named,
        int kind,
        A2aKafkaReplyShape reply,
        boolean streaming)
    {
        this.named = named;
        this.kind = kind;
        this.reply = reply;
        this.streaming = streaming;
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
