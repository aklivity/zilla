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

public enum A2aOperation
{
    MESSAGE_SEND("SendMessage", false, true),
    MESSAGE_STREAM("SendStreamingMessage", true, true),
    TASKS_GET("GetTask", false, true),
    TASKS_LIST("ListTasks", false, true),
    TASKS_CANCEL("CancelTask", false, true),
    TASKS_SUBSCRIBE("SubscribeToTask", true, true),
    PUSH_CONFIG_CREATE("CreateTaskPushNotificationConfig", false, true),
    PUSH_CONFIG_GET("GetTaskPushNotificationConfig", false, true),
    PUSH_CONFIG_LIST("ListTaskPushNotificationConfigs", false, true),
    PUSH_CONFIG_DELETE("DeleteTaskPushNotificationConfig", false, true),
    EXTENDED_AGENT_CARD("GetExtendedAgentCard", false, false);

    private final String method;
    private final boolean streaming;
    private final boolean content;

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
        return this == MESSAGE_SEND || this == MESSAGE_STREAM;
    }

    public boolean pushConfig()
    {
        return this == PUSH_CONFIG_CREATE || this == PUSH_CONFIG_GET ||
            this == PUSH_CONFIG_LIST || this == PUSH_CONFIG_DELETE;
    }

    public boolean pushConfigRead()
    {
        return this == PUSH_CONFIG_GET || this == PUSH_CONFIG_LIST;
    }

    public boolean wrapped()
    {
        return this == MESSAGE_SEND || this == MESSAGE_STREAM || this == TASKS_SUBSCRIBE;
    }
}
