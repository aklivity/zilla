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

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Map;

import jakarta.json.JsonException;

import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.config.A2aKafkaReplyShape;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.A2aFlag;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.A2aTaskState;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.json.JsonEvent;
import io.aklivity.zilla.runtime.common.json.JsonEx;
import io.aklivity.zilla.runtime.common.json.JsonParserEx;
import io.aklivity.zilla.runtime.common.json.view.JsonStringView;

final class A2aKafkaEventInspector
{
    static final int NO_KIND = -1;
    static final int KIND_ERROR = -2;
    static final int NO_CODE = Integer.MIN_VALUE;

    private static final String STATE_PREFIX = "TASK_STATE_";
    private static final A2aTaskState[] STATES = A2aTaskState.values();
    private static final String[] STATE_NAMES = Arrays.stream(STATES)
        .map(s -> STATE_PREFIX + s.name())
        .toArray(String[]::new);

    private static final int MEMBER_NONE = 0;
    private static final int MEMBER_ID = 1;
    private static final int MEMBER_TASK_ID = 2;
    private static final int MEMBER_CONTEXT_ID = 3;
    private static final int MEMBER_MESSAGE_ID = 4;
    private static final int MEMBER_STATUS = 5;
    private static final int MEMBER_ARTIFACT = 6;
    private static final int MEMBER_APPEND = 7;
    private static final int MEMBER_LAST_CHUNK = 8;

    private static final int SUB_NONE = 0;
    private static final int SUB_STATE = 1;
    private static final int SUB_MESSAGE = 2;
    private static final int SUB_ARTIFACT_ID = 3;

    private static final int LEAF_NONE = 0;
    private static final int LEAF_MESSAGE_ID = 1;

    private static final int ERROR_DEPTH = 1;
    private static final int WRAPPED_MEMBER_DEPTH = 2;
    private static final int DIRECT_MEMBER_DEPTH = 1;
    private static final int NO_MEMBER_DEPTH = 1 << 20;

    private static final int ROOT_NONE = 0;
    private static final int ROOT_CODE = 1;
    private static final int ROOT_MESSAGE = 2;

    private final JsonParserEx parser = JsonEx.createParser(Map.of());

    int kind;
    String taskId;
    String contextId;
    A2aTaskState state;
    String messageId;
    String artifactId;
    A2aFlag append;
    A2aFlag lastChunk;
    int errorCode;
    String errorMessage;

    private int root;
    private int member;
    private int sub;
    private int leaf;

    boolean inspect(
        A2aKafkaReplyShape shape,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        final int depth = parse(shape, buffer, offset, limit, false);

        return (kind != NO_KIND || shape == A2aKafkaReplyShape.PLAIN) && depth == 0;
    }

    boolean inspectHead(
        A2aKafkaReplyShape shape,
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        parse(shape, buffer, offset, limit, true);

        return kind != NO_KIND;
    }

    private int parse(
        A2aKafkaReplyShape shape,
        DirectBufferEx buffer,
        int offset,
        int limit,
        boolean head)
    {
        kind = shape == A2aKafkaReplyShape.DIRECT ? KIND_TASK : NO_KIND;
        taskId = null;
        contextId = null;
        state = A2aTaskState.UNSPECIFIED;
        messageId = null;
        artifactId = null;
        append = A2aFlag.UNSPECIFIED;
        lastChunk = A2aFlag.UNSPECIFIED;
        errorCode = NO_CODE;
        errorMessage = null;
        root = ROOT_NONE;
        member = MEMBER_NONE;
        sub = SUB_NONE;
        leaf = LEAF_NONE;

        final int memberDepth = switch (shape)
        {
        case WRAPPED -> WRAPPED_MEMBER_DEPTH;
        case DIRECT -> DIRECT_MEMBER_DEPTH;
        case PLAIN -> NO_MEMBER_DEPTH;
        };
        int depth = 0;

        try
        {
            parser.wrap(buffer, offset, limit);

            while (parser.hasNextEvent())
            {
                final JsonEvent event = parser.nextEvent();

                switch (event)
                {
                case START_OBJECT:
                case START_ARRAY:
                    depth++;
                    break;
                case END_OBJECT:
                case END_ARRAY:
                    depth--;
                    break;
                case KEY_NAME:
                    onKey(depth, memberDepth);
                    break;
                case VALUE_STRING:
                    onString(depth, memberDepth);
                    break;
                case VALUE_NUMBER:
                    onNumber(depth, memberDepth);
                    break;
                case VALUE_TRUE:
                case VALUE_FALSE:
                    onFlag(depth, memberDepth, event == JsonEvent.VALUE_TRUE);
                    break;
                default:
                    break;
                }
            }
        }
        catch (JsonException ex)
        {
            kind = head ? kind : NO_KIND;
            depth = -1;
        }

        kind = errorCode != NO_CODE && errorMessage != null ? KIND_ERROR : kind;

        parser.reset();

        return depth;
    }

    boolean terminal()
    {
        return state == A2aTaskState.COMPLETED ||
            state == A2aTaskState.FAILED ||
            state == A2aTaskState.CANCELED ||
            state == A2aTaskState.REJECTED;
    }

    private void onKey(
        int depth,
        int memberDepth)
    {
        final JsonStringView key = parser.getStringView();

        root = depth == ERROR_DEPTH ? rootOf(key) : root;

        if (depth == memberDepth - 1)
        {
            final int candidate = kindOf(key);
            kind = candidate != NO_KIND ? candidate : kind;
        }
        else if (depth == memberDepth)
        {
            member = memberOf(key);
            sub = SUB_NONE;
            leaf = LEAF_NONE;
        }
        else if (depth == memberDepth + 1)
        {
            sub = subOf(key);
            leaf = LEAF_NONE;
        }
        else if (depth == memberDepth + 2)
        {
            leaf = matches(key, "messageId") ? LEAF_MESSAGE_ID : LEAF_NONE;
        }
    }

    private void onNumber(
        int depth,
        int memberDepth)
    {
        if (depth == ERROR_DEPTH && root == ROOT_CODE)
        {
            final BigDecimal number = parser.getBigDecimal();
            final int code = number.intValue();
            errorCode = number.compareTo(BigDecimal.valueOf(code)) == 0 ? code : errorCode;
        }
    }

    private void onString(
        int depth,
        int memberDepth)
    {
        if (depth == ERROR_DEPTH && root == ROOT_MESSAGE)
        {
            errorMessage = parser.getString();
        }
        else if (depth == memberDepth)
        {
            onMemberString();
        }
        else if (depth == memberDepth + 1)
        {
            onSubString();
        }
        else if (depth == memberDepth + 2 && member == MEMBER_STATUS && sub == SUB_MESSAGE && leaf == LEAF_MESSAGE_ID)
        {
            messageId = parser.getString();
        }
    }

    private void onMemberString()
    {
        switch (member)
        {
        case MEMBER_ID:
            taskId = kind == KIND_TASK ? parser.getString() : taskId;
            break;
        case MEMBER_TASK_ID:
            taskId = parser.getString();
            break;
        case MEMBER_CONTEXT_ID:
            contextId = parser.getString();
            break;
        case MEMBER_MESSAGE_ID:
            messageId = kind == KIND_MESSAGE ? parser.getString() : messageId;
            break;
        default:
            break;
        }
    }

    private void onSubString()
    {
        if (member == MEMBER_STATUS && sub == SUB_STATE)
        {
            state = stateOf(parser.getStringView());
        }
        else if (member == MEMBER_ARTIFACT && sub == SUB_ARTIFACT_ID)
        {
            artifactId = parser.getString();
        }
    }

    private void onFlag(
        int depth,
        int memberDepth,
        boolean value)
    {
        if (depth == memberDepth && kind == KIND_ARTIFACT_UPDATE)
        {
            final A2aFlag flag = value ? A2aFlag.TRUE : A2aFlag.FALSE;

            switch (member)
            {
            case MEMBER_APPEND:
                append = flag;
                break;
            case MEMBER_LAST_CHUNK:
                lastChunk = flag;
                break;
            default:
                break;
            }
        }
    }

    private static int kindOf(
        CharSequence key)
    {
        int kind = NO_KIND;

        if (matches(key, "task"))
        {
            kind = KIND_TASK;
        }
        else if (matches(key, "message"))
        {
            kind = KIND_MESSAGE;
        }
        else if (matches(key, "statusUpdate"))
        {
            kind = KIND_STATUS_UPDATE;
        }
        else if (matches(key, "artifactUpdate"))
        {
            kind = KIND_ARTIFACT_UPDATE;
        }

        return kind;
    }

    private static int rootOf(
        CharSequence key)
    {
        int root = ROOT_NONE;

        if (matches(key, "code"))
        {
            root = ROOT_CODE;
        }
        else if (matches(key, "message"))
        {
            root = ROOT_MESSAGE;
        }

        return root;
    }

    private static int memberOf(
        CharSequence key)
    {
        int member = MEMBER_NONE;

        if (matches(key, "id"))
        {
            member = MEMBER_ID;
        }
        else if (matches(key, "taskId"))
        {
            member = MEMBER_TASK_ID;
        }
        else if (matches(key, "contextId"))
        {
            member = MEMBER_CONTEXT_ID;
        }
        else if (matches(key, "messageId"))
        {
            member = MEMBER_MESSAGE_ID;
        }
        else if (matches(key, "status"))
        {
            member = MEMBER_STATUS;
        }
        else if (matches(key, "artifact"))
        {
            member = MEMBER_ARTIFACT;
        }
        else if (matches(key, "append"))
        {
            member = MEMBER_APPEND;
        }
        else if (matches(key, "lastChunk"))
        {
            member = MEMBER_LAST_CHUNK;
        }

        return member;
    }

    private static int subOf(
        CharSequence key)
    {
        int sub = SUB_NONE;

        if (matches(key, "state"))
        {
            sub = SUB_STATE;
        }
        else if (matches(key, "message"))
        {
            sub = SUB_MESSAGE;
        }
        else if (matches(key, "artifactId"))
        {
            sub = SUB_ARTIFACT_ID;
        }

        return sub;
    }

    private static A2aTaskState stateOf(
        CharSequence value)
    {
        A2aTaskState state = A2aTaskState.UNSPECIFIED;

        for (int index = 0; index < STATES.length; index++)
        {
            if (matches(value, STATE_NAMES[index]))
            {
                state = STATES[index];
                break;
            }
        }

        return state;
    }

    private static boolean matches(
        CharSequence value,
        String expected)
    {
        boolean equal = value.length() == expected.length();

        for (int index = 0; equal && index < expected.length(); index++)
        {
            equal = value.charAt(index) == expected.charAt(index);
        }

        return equal;
    }
}
