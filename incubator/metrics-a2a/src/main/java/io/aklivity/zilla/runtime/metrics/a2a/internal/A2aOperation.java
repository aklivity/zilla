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

import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_AGENT_CARD;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_EXTENDED_AGENT_CARD;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_MESSAGE_SEND;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_MESSAGE_STREAM;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_PUSH_CONFIG_CREATE;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_PUSH_CONFIG_DELETE;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_PUSH_CONFIG_GET;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_PUSH_CONFIG_LIST;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_TASKS_CANCEL;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_TASKS_GET;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_TASKS_LIST;
import static io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW.KIND_TASKS_SUBSCRIBE;

import io.aklivity.zilla.runtime.metrics.a2a.internal.types.String16FW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW;

enum A2aOperation
{
    AGENT_CARD(KIND_AGENT_CARD, "agent.card", "agent.cards.get", "agent card requests"),
    MESSAGE_SEND(KIND_MESSAGE_SEND, "message.send", "messages.send", "message sends"),
    MESSAGE_STREAM(KIND_MESSAGE_STREAM, "message.stream", "messages.stream", "message streams"),
    TASKS_GET(KIND_TASKS_GET, "tasks.get", "tasks.get", "task retrievals"),
    TASKS_LIST(KIND_TASKS_LIST, "tasks.list", "tasks.list", "task listings"),
    TASKS_CANCEL(KIND_TASKS_CANCEL, "tasks.cancel", "tasks.cancel", "task cancellations"),
    TASKS_SUBSCRIBE(KIND_TASKS_SUBSCRIBE, "tasks.subscribe", "tasks.subscribe", "task subscriptions"),
    PUSH_CONFIG_CREATE(KIND_PUSH_CONFIG_CREATE, "push.config.create", "push.configs.create", "push config creations"),
    PUSH_CONFIG_GET(KIND_PUSH_CONFIG_GET, "push.config.get", "push.configs.get", "push config retrievals"),
    PUSH_CONFIG_LIST(KIND_PUSH_CONFIG_LIST, "push.config.list", "push.configs.list", "push config listings"),
    PUSH_CONFIG_DELETE(KIND_PUSH_CONFIG_DELETE, "push.config.delete", "push.configs.delete", "push config deletions"),
    EXTENDED_AGENT_CARD(
        KIND_EXTENDED_AGENT_CARD,
        "extended.agent.card",
        "extended.agent.cards.get",
        "extended agent card requests");

    private final int kind;
    private final String segment;
    private final String metric;
    private final String summary;

    A2aOperation(
        int kind,
        String segment,
        String metric,
        String summary)
    {
        this.kind = kind;
        this.segment = segment;
        this.metric = metric;
        this.summary = summary;
    }

    int kind()
    {
        return kind;
    }

    String segment()
    {
        return segment;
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
            value = segment;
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
        case KIND_AGENT_CARD:
            value = asString(beginEx.agentCard().agent());
            break;
        case KIND_MESSAGE_SEND:
            value = asString(beginEx.messageSend().agent());
            break;
        case KIND_MESSAGE_STREAM:
            value = asString(beginEx.messageStream().agent());
            break;
        case KIND_TASKS_GET:
            value = asString(beginEx.tasksGet().agent());
            break;
        case KIND_TASKS_LIST:
            value = asString(beginEx.tasksList().agent());
            break;
        case KIND_TASKS_CANCEL:
            value = asString(beginEx.tasksCancel().agent());
            break;
        case KIND_TASKS_SUBSCRIBE:
            value = asString(beginEx.tasksSubscribe().agent());
            break;
        case KIND_PUSH_CONFIG_CREATE:
            value = asString(beginEx.pushConfigCreate().agent());
            break;
        case KIND_PUSH_CONFIG_GET:
            value = asString(beginEx.pushConfigGet().agent());
            break;
        case KIND_PUSH_CONFIG_LIST:
            value = asString(beginEx.pushConfigList().agent());
            break;
        case KIND_PUSH_CONFIG_DELETE:
            value = asString(beginEx.pushConfigDelete().agent());
            break;
        case KIND_EXTENDED_AGENT_CARD:
            value = asString(beginEx.extendedAgentCard().agent());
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
        case KIND_TASKS_GET:
            value = asString(beginEx.tasksGet().taskId());
            break;
        case KIND_TASKS_CANCEL:
            value = asString(beginEx.tasksCancel().taskId());
            break;
        case KIND_TASKS_SUBSCRIBE:
            value = asString(beginEx.tasksSubscribe().taskId());
            break;
        case KIND_PUSH_CONFIG_CREATE:
            value = asString(beginEx.pushConfigCreate().taskId());
            break;
        case KIND_PUSH_CONFIG_GET:
            value = asString(beginEx.pushConfigGet().taskId());
            break;
        case KIND_PUSH_CONFIG_LIST:
            value = asString(beginEx.pushConfigList().taskId());
            break;
        case KIND_PUSH_CONFIG_DELETE:
            value = asString(beginEx.pushConfigDelete().taskId());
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
