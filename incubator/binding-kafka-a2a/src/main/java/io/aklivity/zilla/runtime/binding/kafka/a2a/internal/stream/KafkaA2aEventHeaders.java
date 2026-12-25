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
package io.aklivity.zilla.runtime.binding.kafka.a2a.internal.stream;

import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.A2aFlag;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.A2aTaskState;
import io.aklivity.zilla.runtime.binding.kafka.a2a.internal.types.stream.A2aDataExFW;

final class KafkaA2aEventHeaders
{
    static final String HEADER_EVENT = "zilla:event";
    static final String HEADER_TASK_ID = "zilla:task-id";
    static final String HEADER_CONTEXT_ID = "zilla:context-id";
    static final String HEADER_STATE = "zilla:state";
    static final String HEADER_MESSAGE_ID = "zilla:message-id";
    static final String HEADER_ARTIFACT_ID = "zilla:artifact-id";
    static final String HEADER_APPEND = "zilla:append";
    static final String HEADER_LAST_CHUNK = "zilla:last-chunk";

    private static final String EVENT_TASK = "task";
    private static final String EVENT_MESSAGE = "message";
    private static final String EVENT_STATUS_UPDATE = "statusUpdate";
    private static final String EVENT_ARTIFACT_UPDATE = "artifactUpdate";
    private static final String STATE_PREFIX = "TASK_STATE_";

    private String event;
    private String taskId;
    private String contextId;
    private String state;
    private String messageId;
    private String artifactId;
    private String append;
    private String lastChunk;

    void wrap(
        A2aDataExFW dataEx)
    {
        event = null;
        taskId = null;
        contextId = null;
        state = null;
        messageId = null;
        artifactId = null;
        append = null;
        lastChunk = null;

        if (dataEx != null)
        {
            switch (dataEx.kind())
            {
            case A2aDataExFW.KIND_TASK:
                event = EVENT_TASK;
                taskId = value(dataEx.task().taskId().asString());
                contextId = value(dataEx.task().contextId().asString());
                state = value(dataEx.task().state().get());
                messageId = value(dataEx.task().messageId().asString());
                break;
            case A2aDataExFW.KIND_MESSAGE:
                event = EVENT_MESSAGE;
                taskId = value(dataEx.message().taskId().asString());
                contextId = value(dataEx.message().contextId().asString());
                messageId = value(dataEx.message().messageId().asString());
                break;
            case A2aDataExFW.KIND_STATUS_UPDATE:
                event = EVENT_STATUS_UPDATE;
                taskId = value(dataEx.statusUpdate().taskId().asString());
                contextId = value(dataEx.statusUpdate().contextId().asString());
                state = value(dataEx.statusUpdate().state().get());
                messageId = value(dataEx.statusUpdate().messageId().asString());
                break;
            case A2aDataExFW.KIND_ARTIFACT_UPDATE:
                event = EVENT_ARTIFACT_UPDATE;
                taskId = value(dataEx.artifactUpdate().taskId().asString());
                contextId = value(dataEx.artifactUpdate().contextId().asString());
                artifactId = value(dataEx.artifactUpdate().artifactId().asString());
                append = value(dataEx.artifactUpdate().append().get());
                lastChunk = value(dataEx.artifactUpdate().lastChunk().get());
                break;
            default:
                break;
            }
        }
    }

    String taskId()
    {
        return taskId;
    }

    KafkaA2aRecord headers(
        KafkaA2aRecord record)
    {
        return record
            .header(HEADER_EVENT, event)
            .header(HEADER_TASK_ID, taskId)
            .header(HEADER_CONTEXT_ID, contextId)
            .header(HEADER_STATE, state)
            .header(HEADER_MESSAGE_ID, messageId)
            .header(HEADER_ARTIFACT_ID, artifactId)
            .header(HEADER_APPEND, append)
            .header(HEADER_LAST_CHUNK, lastChunk);
    }

    private static String value(
        String value)
    {
        return value != null && !value.isEmpty() ? value : null;
    }

    private static String value(
        A2aFlag flag)
    {
        return flag == A2aFlag.TRUE ? Boolean.TRUE.toString() : flag == A2aFlag.FALSE ? Boolean.FALSE.toString() : null;
    }

    private static String value(
        A2aTaskState state)
    {
        return state != null && state != A2aTaskState.UNSPECIFIED ? STATE_PREFIX + state.name() : null;
    }
}
