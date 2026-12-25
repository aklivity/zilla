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

import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aDataExFW.KIND_ARTIFACT_UPDATE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aDataExFW.KIND_MESSAGE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aDataExFW.KIND_STATUS_UPDATE;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.A2aDataExFW.KIND_TASK;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.A2aFlag;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.A2aTaskState;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.Array32FW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.KafkaHeaderFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.stream.KafkaDataExFW;

final class A2aKafkaFetchHeaderHelper
{
    static final int NO_KIND = -1;
    static final int STATUS_OK = 0;

    private static final String EVENT_TASK = "task";
    private static final String EVENT_MESSAGE = "message";
    private static final String EVENT_STATUS_UPDATE = "statusUpdate";
    private static final String EVENT_ARTIFACT_UPDATE = "artifactUpdate";
    private static final String STATE_PREFIX = "TASK_STATE_";
    private static final int STATUS_INTERNAL_ERROR = -32603;

    private final KafkaDataExFW kafkaDataExRO = new KafkaDataExFW();
    private final Map<OctetsFW, Consumer<OctetsFW>> visitors;

    int deferred;
    int kind;
    String taskId;
    String contextId;
    String state;
    String messageId;
    String artifactId;
    A2aFlag append;
    A2aFlag lastChunk;
    int status;
    String message;
    String pushId;

    A2aKafkaFetchHeaderHelper()
    {
        final Map<OctetsFW, Consumer<OctetsFW>> visitors = new HashMap<>();
        visitors.put(name("zilla:event"), value -> kind = kindOf(string(value)));
        visitors.put(name("zilla:task-id"), value -> taskId = string(value));
        visitors.put(name("zilla:context-id"), value -> contextId = string(value));
        visitors.put(name("zilla:state"), value -> state = string(value));
        visitors.put(name("zilla:message-id"), value -> messageId = string(value));
        visitors.put(name("zilla:artifact-id"), value -> artifactId = string(value));
        visitors.put(name("zilla:append"), value -> append = flagOf(string(value)));
        visitors.put(name("zilla:last-chunk"), value -> lastChunk = flagOf(string(value)));
        visitors.put(name("zilla:status"), value -> status = statusOf(string(value)));
        visitors.put(name("zilla:message"), value -> message = string(value));
        visitors.put(name("zilla:push-id"), value -> pushId = string(value));
        this.visitors = visitors;
    }

    void visit(
        OctetsFW extension)
    {
        final KafkaDataExFW dataEx = extension.sizeof() > 0 ? extension.get(kafkaDataExRO::tryWrap) : null;

        deferred = 0;
        kind = NO_KIND;
        taskId = null;
        contextId = null;
        state = null;
        messageId = null;
        artifactId = null;
        append = A2aFlag.UNSPECIFIED;
        lastChunk = A2aFlag.UNSPECIFIED;
        status = STATUS_OK;
        message = null;
        pushId = null;

        if (dataEx != null)
        {
            final Array32FW<KafkaHeaderFW> headers = dataEx.merged().fetch().headers();

            deferred = dataEx.merged().fetch().deferred();
            headers.forEach(this::dispatch);
        }
    }

    A2aTaskState taskState()
    {
        A2aTaskState taskState = A2aTaskState.UNSPECIFIED;

        if (state != null && state.startsWith(STATE_PREFIX))
        {
            for (A2aTaskState candidate : A2aTaskState.values())
            {
                if (candidate.name().equals(state.substring(STATE_PREFIX.length())))
                {
                    taskState = candidate;
                    break;
                }
            }
        }

        return taskState;
    }

    private void dispatch(
        KafkaHeaderFW header)
    {
        final Consumer<OctetsFW> visitor = visitors.get(header.name());

        if (visitor != null)
        {
            visitor.accept(header.value());
        }
    }

    static A2aFlag flagOf(
        String value)
    {
        return Boolean.TRUE.toString().equals(value) ? A2aFlag.TRUE :
            Boolean.FALSE.toString().equals(value) ? A2aFlag.FALSE : A2aFlag.UNSPECIFIED;
    }

    private static int kindOf(
        String event)
    {
        int kind = NO_KIND;

        switch (event)
        {
        case EVENT_TASK:
            kind = KIND_TASK;
            break;
        case EVENT_MESSAGE:
            kind = KIND_MESSAGE;
            break;
        case EVENT_STATUS_UPDATE:
            kind = KIND_STATUS_UPDATE;
            break;
        case EVENT_ARTIFACT_UPDATE:
            kind = KIND_ARTIFACT_UPDATE;
            break;
        default:
            break;
        }

        return kind;
    }

    private static int statusOf(
        String value)
    {
        int status = STATUS_INTERNAL_ERROR;

        try
        {
            status = Integer.parseInt(value);
        }
        catch (NumberFormatException ex)
        {
            // malformed status header is an internal error
        }

        return status;
    }

    private static OctetsFW name(
        String name)
    {
        final String16FW header = new String16FW(name);

        return new OctetsFW().wrap(header.value(), 0, header.length());
    }

    private static String string(
        OctetsFW value)
    {
        return value.buffer().getStringWithoutLengthUtf8(value.offset(), value.sizeof());
    }
}
