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
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_MESSAGE_SEND;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_MESSAGE_STREAM;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_PUSH_CONFIG_CREATE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_PUSH_CONFIG_DELETE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_PUSH_CONFIG_GET;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_PUSH_CONFIG_LIST;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_TASKS_CANCEL;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_TASKS_GET;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_TASKS_LIST;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aBeginExFW.KIND_TASKS_SUBSCRIBE;

public enum A2aKafkaOperation
{
    MESSAGE_SEND("messageSend", KIND_MESSAGE_SEND),
    MESSAGE_STREAM("messageStream", KIND_MESSAGE_STREAM),
    TASKS_GET("tasksGet", KIND_TASKS_GET, DIRECT),
    TASKS_LIST("tasksList", KIND_TASKS_LIST, PLAIN),
    TASKS_CANCEL("tasksCancel", KIND_TASKS_CANCEL, DIRECT),
    TASKS_SUBSCRIBE("tasksSubscribe", KIND_TASKS_SUBSCRIBE),
    PUSH_CONFIG_CREATE("pushConfigCreate", KIND_PUSH_CONFIG_CREATE, PLAIN),
    PUSH_CONFIG_GET("pushConfigGet", KIND_PUSH_CONFIG_GET, PLAIN),
    PUSH_CONFIG_LIST("pushConfigList", KIND_PUSH_CONFIG_LIST, PLAIN),
    PUSH_CONFIG_DELETE("pushConfigDelete", KIND_PUSH_CONFIG_DELETE, PLAIN);

    public final String named;
    public final int kind;
    public final A2aKafkaReplyShape reply;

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
        this.named = named;
        this.kind = kind;
        this.reply = reply;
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
