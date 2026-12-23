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
package io.aklivity.zilla.specs.binding.a2a.internal;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.function.Predicate;

import io.aklivity.k3po.runtime.lang.el.BytesMatcher;
import io.aklivity.k3po.runtime.lang.el.Function;
import io.aklivity.k3po.runtime.lang.el.spi.FunctionMapperSpi;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.specs.binding.a2a.internal.types.A2aFlag;
import io.aklivity.zilla.specs.binding.a2a.internal.types.A2aTaskState;
import io.aklivity.zilla.specs.binding.a2a.internal.types.OctetsFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.String16FW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aAbortExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aArtifactUpdateDataExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aBearerError;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aBearerResetExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aBeginExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aCallbackFlushExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aCancelTaskBeginExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aChallengeExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aCreateTaskPushNotificationConfigBeginExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aDataExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aDeleteTaskPushNotificationConfigBeginExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aEndExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aErrorResetExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aFlushExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aGetAgentCardBeginExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aGetExtendedAgentCardBeginExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aGetTaskBeginExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aGetTaskPushNotificationConfigBeginExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aListPushNotificationsBeginExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aListTaskPushNotificationConfigsBeginExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aListTasksBeginExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aMessageDataExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aOutcome;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aPushNotificationBeginExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aPushOfferDataExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aRequestChallengeExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aResetExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aSendMessageBeginExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aSendStreamingMessageBeginExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aStatusUpdateDataExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aSubscribeToTaskBeginExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aTaskDataExFW;

public final class A2aFunctions
{
    @Function
    public static A2aBeginExBuilder beginEx()
    {
        return new A2aBeginExBuilder();
    }

    @Function
    public static A2aBeginExMatcherBuilder matchBeginEx()
    {
        return new A2aBeginExMatcherBuilder();
    }

    @Function
    public static A2aDataExBuilder dataEx()
    {
        return new A2aDataExBuilder();
    }

    @Function
    public static A2aDataExMatcherBuilder matchDataEx()
    {
        return new A2aDataExMatcherBuilder();
    }

    @Function
    public static A2aResetExBuilder resetEx()
    {
        return new A2aResetExBuilder();
    }

    @Function
    public static A2aResetExMatcherBuilder matchResetEx()
    {
        return new A2aResetExMatcherBuilder();
    }

    @Function
    public static A2aChallengeExBuilder challengeEx()
    {
        return new A2aChallengeExBuilder();
    }

    @Function
    public static A2aChallengeExMatcherBuilder matchChallengeEx()
    {
        return new A2aChallengeExMatcherBuilder();
    }

    @Function
    public static A2aFlushExBuilder flushEx()
    {
        return new A2aFlushExBuilder();
    }

    @Function
    public static A2aFlushExMatcherBuilder matchFlushEx()
    {
        return new A2aFlushExMatcherBuilder();
    }

    @Function
    public static A2aAbortExBuilder abortEx()
    {
        return new A2aAbortExBuilder();
    }

    @Function
    public static A2aAbortExMatcherBuilder matchAbortEx()
    {
        return new A2aAbortExMatcherBuilder();
    }

    @Function
    public static A2aEndExBuilder endEx()
    {
        return new A2aEndExBuilder();
    }

    @Function
    public static A2aEndExMatcherBuilder matchEndEx()
    {
        return new A2aEndExMatcherBuilder();
    }

    public static final class A2aBeginExBuilder
    {
        private final MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[1024]);
        private final A2aBeginExFW.Builder beginExRW = new A2aBeginExFW.Builder();

        private A2aBeginExBuilder()
        {
            beginExRW.wrap(writeBuffer, 0, writeBuffer.capacity());
        }

        public A2aBeginExBuilder typeId(
            int typeId)
        {
            beginExRW.typeId(typeId);
            return this;
        }

        public A2aGetAgentCardBeginExBuilder getAgentCard()
        {
            return new A2aGetAgentCardBeginExBuilder();
        }

        public A2aSendMessageBeginExBuilder sendMessage()
        {
            return new A2aSendMessageBeginExBuilder();
        }

        public A2aSendStreamingMessageBeginExBuilder sendStreamingMessage()
        {
            return new A2aSendStreamingMessageBeginExBuilder();
        }

        public A2aGetTaskBeginExBuilder getTask()
        {
            return new A2aGetTaskBeginExBuilder();
        }

        public A2aListTasksBeginExBuilder listTasks()
        {
            return new A2aListTasksBeginExBuilder();
        }

        public A2aCancelTaskBeginExBuilder cancelTask()
        {
            return new A2aCancelTaskBeginExBuilder();
        }

        public A2aSubscribeToTaskBeginExBuilder subscribeToTask()
        {
            return new A2aSubscribeToTaskBeginExBuilder();
        }

        public A2aCreateTaskPushNotificationConfigBeginExBuilder createTaskPushNotificationConfig()
        {
            return new A2aCreateTaskPushNotificationConfigBeginExBuilder();
        }

        public A2aGetTaskPushNotificationConfigBeginExBuilder getTaskPushNotificationConfig()
        {
            return new A2aGetTaskPushNotificationConfigBeginExBuilder();
        }

        public A2aListTaskPushNotificationConfigsBeginExBuilder listTaskPushNotificationConfigs()
        {
            return new A2aListTaskPushNotificationConfigsBeginExBuilder();
        }

        public A2aDeleteTaskPushNotificationConfigBeginExBuilder deleteTaskPushNotificationConfig()
        {
            return new A2aDeleteTaskPushNotificationConfigBeginExBuilder();
        }

        public A2aGetExtendedAgentCardBeginExBuilder getExtendedAgentCard()
        {
            return new A2aGetExtendedAgentCardBeginExBuilder();
        }

        public A2aPushNotificationBeginExBuilder pushNotification()
        {
            return new A2aPushNotificationBeginExBuilder();
        }

        public A2aListPushNotificationsBeginExBuilder listPushNotifications()
        {
            return new A2aListPushNotificationsBeginExBuilder();
        }
        public byte[] build()
        {
            final byte[] array = new byte[beginExRW.limit()];
            writeBuffer.getBytes(0, array);
            return array;
        }

        public final class A2aGetAgentCardBeginExBuilder
        {
            private String agent;
            private long timeout;

            public A2aGetAgentCardBeginExBuilder agent(
                String agent)
            {
                this.agent = agent;
                return this;
            }

            public A2aGetAgentCardBeginExBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExBuilder build()
            {
                beginExRW.getAgentCard(b -> b.agent(agent).timeout(timeout));
                return A2aBeginExBuilder.this;
            }
        }

        public final class A2aSendMessageBeginExBuilder
        {
            private String agent;
            private String extensions;
            private int contentLength = -1;
            private long timeout;
            private String authorizationCallback;
            private String configId;
            private String pushId;
            private byte[] resume = new byte[0];

            public A2aSendMessageBeginExBuilder agent(
                String agent)
            {
                this.agent = agent;
                return this;
            }

            public A2aSendMessageBeginExBuilder extensions(
                String extensions)
            {
                this.extensions = extensions;
                return this;
            }

            public A2aSendMessageBeginExBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aSendMessageBeginExBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aSendMessageBeginExBuilder authorizationCallback(
                String authorizationCallback)
            {
                this.authorizationCallback = authorizationCallback;
                return this;
            }

            public A2aSendMessageBeginExBuilder configId(
                String configId)
            {
                this.configId = configId;
                return this;
            }

            public A2aSendMessageBeginExBuilder pushId(
                String pushId)
            {
                this.pushId = pushId;
                return this;
            }

            public A2aSendMessageBeginExBuilder resume(
                String resume)
            {
                this.resume = resume.getBytes(UTF_8);
                return this;
            }

            public A2aBeginExBuilder build()
            {
                beginExRW.sendMessage(b -> b
                    .agent(agent)
                    .extensions(extensions)
                    .contentLength(contentLength)
                    .timeout(timeout)
                    .authorizationCallback(authorizationCallback)
                    .configId(configId)
                    .pushId(pushId)
                    .resume(r -> r.set(resume)));
                return A2aBeginExBuilder.this;
            }
        }

        public final class A2aSendStreamingMessageBeginExBuilder
        {
            private String agent;
            private String extensions;
            private int contentLength = -1;
            private long timeout;
            private String authorizationCallback;
            private String configId;
            private String pushId;
            private byte[] resume = new byte[0];

            public A2aSendStreamingMessageBeginExBuilder agent(
                String agent)
            {
                this.agent = agent;
                return this;
            }

            public A2aSendStreamingMessageBeginExBuilder extensions(
                String extensions)
            {
                this.extensions = extensions;
                return this;
            }

            public A2aSendStreamingMessageBeginExBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aSendStreamingMessageBeginExBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aSendStreamingMessageBeginExBuilder authorizationCallback(
                String authorizationCallback)
            {
                this.authorizationCallback = authorizationCallback;
                return this;
            }

            public A2aSendStreamingMessageBeginExBuilder configId(
                String configId)
            {
                this.configId = configId;
                return this;
            }

            public A2aSendStreamingMessageBeginExBuilder pushId(
                String pushId)
            {
                this.pushId = pushId;
                return this;
            }

            public A2aSendStreamingMessageBeginExBuilder resume(
                String resume)
            {
                this.resume = resume.getBytes(UTF_8);
                return this;
            }

            public A2aBeginExBuilder build()
            {
                beginExRW.sendStreamingMessage(b -> b
                    .agent(agent)
                    .extensions(extensions)
                    .contentLength(contentLength)
                    .timeout(timeout)
                    .authorizationCallback(authorizationCallback)
                    .configId(configId)
                    .pushId(pushId)
                    .resume(r -> r.set(resume)));
                return A2aBeginExBuilder.this;
            }
        }

        public final class A2aGetTaskBeginExBuilder
        {
            private String agent;
            private String extensions;
            private String taskId;
            private int contentLength = -1;
            private long timeout;

            public A2aGetTaskBeginExBuilder agent(
                String agent)
            {
                this.agent = agent;
                return this;
            }

            public A2aGetTaskBeginExBuilder extensions(
                String extensions)
            {
                this.extensions = extensions;
                return this;
            }

            public A2aGetTaskBeginExBuilder taskId(
                String taskId)
            {
                this.taskId = taskId;
                return this;
            }

            public A2aGetTaskBeginExBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aGetTaskBeginExBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExBuilder build()
            {
                beginExRW.getTask(b -> b
                    .agent(agent)
                    .extensions(extensions)
                    .taskId(taskId)
                    .contentLength(contentLength)
                    .timeout(timeout));
                return A2aBeginExBuilder.this;
            }
        }

        public final class A2aListTasksBeginExBuilder
        {
            private String agent;
            private String extensions;
            private int contentLength = -1;
            private long timeout;

            public A2aListTasksBeginExBuilder agent(
                String agent)
            {
                this.agent = agent;
                return this;
            }

            public A2aListTasksBeginExBuilder extensions(
                String extensions)
            {
                this.extensions = extensions;
                return this;
            }

            public A2aListTasksBeginExBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aListTasksBeginExBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExBuilder build()
            {
                beginExRW.listTasks(b -> b
                    .agent(agent)
                    .extensions(extensions)
                    .contentLength(contentLength)
                    .timeout(timeout));
                return A2aBeginExBuilder.this;
            }
        }

        public final class A2aCancelTaskBeginExBuilder
        {
            private String agent;
            private String extensions;
            private String taskId;
            private int contentLength = -1;
            private long timeout;

            public A2aCancelTaskBeginExBuilder agent(
                String agent)
            {
                this.agent = agent;
                return this;
            }

            public A2aCancelTaskBeginExBuilder extensions(
                String extensions)
            {
                this.extensions = extensions;
                return this;
            }

            public A2aCancelTaskBeginExBuilder taskId(
                String taskId)
            {
                this.taskId = taskId;
                return this;
            }

            public A2aCancelTaskBeginExBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aCancelTaskBeginExBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExBuilder build()
            {
                beginExRW.cancelTask(b -> b.agent(agent).extensions(extensions).taskId(taskId).contentLength(contentLength)
                    .timeout(timeout));
                return A2aBeginExBuilder.this;
            }
        }

        public final class A2aSubscribeToTaskBeginExBuilder
        {
            private String agent;
            private String extensions;
            private String taskId;
            private int contentLength = -1;
            private long timeout;

            public A2aSubscribeToTaskBeginExBuilder agent(
                String agent)
            {
                this.agent = agent;
                return this;
            }

            public A2aSubscribeToTaskBeginExBuilder extensions(
                String extensions)
            {
                this.extensions = extensions;
                return this;
            }

            public A2aSubscribeToTaskBeginExBuilder taskId(
                String taskId)
            {
                this.taskId = taskId;
                return this;
            }

            public A2aSubscribeToTaskBeginExBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aSubscribeToTaskBeginExBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExBuilder build()
            {
                beginExRW.subscribeToTask(b -> b.agent(agent).extensions(extensions).taskId(taskId).contentLength(contentLength)
                    .timeout(timeout));
                return A2aBeginExBuilder.this;
            }
        }

        public final class A2aPushNotificationBeginExBuilder
        {
            private String agent;
            private String extensions;
            private String taskId;
            private String configId;
            private String pushId;
            private byte[] resume = new byte[0];

            public A2aPushNotificationBeginExBuilder agent(
                String agent)
            {
                this.agent = agent;
                return this;
            }

            public A2aPushNotificationBeginExBuilder extensions(
                String extensions)
            {
                this.extensions = extensions;
                return this;
            }

            public A2aPushNotificationBeginExBuilder taskId(
                String taskId)
            {
                this.taskId = taskId;
                return this;
            }

            public A2aPushNotificationBeginExBuilder configId(
                String configId)
            {
                this.configId = configId;
                return this;
            }

            public A2aPushNotificationBeginExBuilder pushId(
                String pushId)
            {
                this.pushId = pushId;
                return this;
            }

            public A2aPushNotificationBeginExBuilder resume(
                String resume)
            {
                this.resume = resume.getBytes(UTF_8);
                return this;
            }

            public A2aBeginExBuilder build()
            {
                beginExRW.pushNotification(b -> b.agent(agent).extensions(extensions).taskId(taskId).configId(configId)
                    .pushId(pushId).resume(r -> r.set(resume)));
                return A2aBeginExBuilder.this;
            }
        }

        public final class A2aListPushNotificationsBeginExBuilder
        {
            private String agent;

            public A2aListPushNotificationsBeginExBuilder agent(
                String agent)
            {
                this.agent = agent;
                return this;
            }

            public A2aBeginExBuilder build()
            {
                beginExRW.listPushNotifications(b -> b.agent(agent));
                return A2aBeginExBuilder.this;
            }
        }

        public final class A2aCreateTaskPushNotificationConfigBeginExBuilder
        {
            private String agent;
            private String extensions;
            private String taskId;
            private int contentLength = -1;
            private long timeout;

            public A2aCreateTaskPushNotificationConfigBeginExBuilder agent(
                String agent)
            {
                this.agent = agent;
                return this;
            }

            public A2aCreateTaskPushNotificationConfigBeginExBuilder extensions(
                String extensions)
            {
                this.extensions = extensions;
                return this;
            }

            public A2aCreateTaskPushNotificationConfigBeginExBuilder taskId(
                String taskId)
            {
                this.taskId = taskId;
                return this;
            }

            public A2aCreateTaskPushNotificationConfigBeginExBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aCreateTaskPushNotificationConfigBeginExBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExBuilder build()
            {
                beginExRW.createTaskPushNotificationConfig(b -> b
                    .agent(agent)
                    .extensions(extensions)
                    .taskId(taskId)
                    .contentLength(contentLength)
                    .timeout(timeout));
                return A2aBeginExBuilder.this;
            }
        }

        public final class A2aGetTaskPushNotificationConfigBeginExBuilder
        {
            private String agent;
            private String extensions;
            private String taskId;
            private int contentLength = -1;
            private long timeout;

            public A2aGetTaskPushNotificationConfigBeginExBuilder agent(
                String agent)
            {
                this.agent = agent;
                return this;
            }

            public A2aGetTaskPushNotificationConfigBeginExBuilder extensions(
                String extensions)
            {
                this.extensions = extensions;
                return this;
            }

            public A2aGetTaskPushNotificationConfigBeginExBuilder taskId(
                String taskId)
            {
                this.taskId = taskId;
                return this;
            }

            public A2aGetTaskPushNotificationConfigBeginExBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aGetTaskPushNotificationConfigBeginExBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExBuilder build()
            {
                beginExRW.getTaskPushNotificationConfig(b -> b
                    .agent(agent)
                    .extensions(extensions)
                    .taskId(taskId)
                    .contentLength(contentLength)
                    .timeout(timeout));
                return A2aBeginExBuilder.this;
            }
        }

        public final class A2aListTaskPushNotificationConfigsBeginExBuilder
        {
            private String agent;
            private String extensions;
            private String taskId;
            private int contentLength = -1;
            private long timeout;

            public A2aListTaskPushNotificationConfigsBeginExBuilder agent(
                String agent)
            {
                this.agent = agent;
                return this;
            }

            public A2aListTaskPushNotificationConfigsBeginExBuilder extensions(
                String extensions)
            {
                this.extensions = extensions;
                return this;
            }

            public A2aListTaskPushNotificationConfigsBeginExBuilder taskId(
                String taskId)
            {
                this.taskId = taskId;
                return this;
            }

            public A2aListTaskPushNotificationConfigsBeginExBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aListTaskPushNotificationConfigsBeginExBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExBuilder build()
            {
                beginExRW.listTaskPushNotificationConfigs(b -> b.agent(agent).extensions(extensions).taskId(taskId)
                    .contentLength(contentLength).timeout(timeout));
                return A2aBeginExBuilder.this;
            }
        }

        public final class A2aDeleteTaskPushNotificationConfigBeginExBuilder
        {
            private String agent;
            private String extensions;
            private String taskId;
            private int contentLength = -1;
            private long timeout;

            public A2aDeleteTaskPushNotificationConfigBeginExBuilder agent(
                String agent)
            {
                this.agent = agent;
                return this;
            }

            public A2aDeleteTaskPushNotificationConfigBeginExBuilder extensions(
                String extensions)
            {
                this.extensions = extensions;
                return this;
            }

            public A2aDeleteTaskPushNotificationConfigBeginExBuilder taskId(
                String taskId)
            {
                this.taskId = taskId;
                return this;
            }

            public A2aDeleteTaskPushNotificationConfigBeginExBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aDeleteTaskPushNotificationConfigBeginExBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExBuilder build()
            {
                beginExRW.deleteTaskPushNotificationConfig(b -> b
                    .agent(agent)
                    .extensions(extensions)
                    .taskId(taskId)
                    .contentLength(contentLength)
                    .timeout(timeout));
                return A2aBeginExBuilder.this;
            }
        }

        public final class A2aGetExtendedAgentCardBeginExBuilder
        {
            private String agent;
            private String extensions;
            private long timeout;

            public A2aGetExtendedAgentCardBeginExBuilder agent(
                String agent)
            {
                this.agent = agent;
                return this;
            }

            public A2aGetExtendedAgentCardBeginExBuilder extensions(
                String extensions)
            {
                this.extensions = extensions;
                return this;
            }

            public A2aGetExtendedAgentCardBeginExBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExBuilder build()
            {
                beginExRW.getExtendedAgentCard(b -> b.agent(agent).extensions(extensions).timeout(timeout));
                return A2aBeginExBuilder.this;
            }
        }
    }

    public static final class A2aBeginExMatcherBuilder
    {
        private final DirectBufferEx bufferRO = new UnsafeBufferEx();
        private final A2aBeginExFW beginExRO = new A2aBeginExFW();

        private Integer typeId;
        private Integer kind;
        private Predicate<A2aBeginExFW> caseMatcher;

        public A2aBeginExMatcherBuilder typeId(
            int typeId)
        {
            this.typeId = typeId;
            return this;
        }

        public A2aGetAgentCardBeginExMatcherBuilder getAgentCard()
        {
            this.kind = A2aBeginExFW.KIND_GET_AGENT_CARD;
            final A2aGetAgentCardBeginExMatcherBuilder matcher = new A2aGetAgentCardBeginExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public A2aSendMessageBeginExMatcherBuilder sendMessage()
        {
            this.kind = A2aBeginExFW.KIND_SEND_MESSAGE;
            final A2aSendMessageBeginExMatcherBuilder matcher = new A2aSendMessageBeginExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public A2aSendStreamingMessageBeginExMatcherBuilder sendStreamingMessage()
        {
            this.kind = A2aBeginExFW.KIND_SEND_STREAMING_MESSAGE;
            final A2aSendStreamingMessageBeginExMatcherBuilder matcher = new A2aSendStreamingMessageBeginExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public A2aGetTaskBeginExMatcherBuilder getTask()
        {
            this.kind = A2aBeginExFW.KIND_GET_TASK;
            final A2aGetTaskBeginExMatcherBuilder matcher = new A2aGetTaskBeginExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public A2aListTasksBeginExMatcherBuilder listTasks()
        {
            this.kind = A2aBeginExFW.KIND_LIST_TASKS;
            final A2aListTasksBeginExMatcherBuilder matcher = new A2aListTasksBeginExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public A2aCancelTaskBeginExMatcherBuilder cancelTask()
        {
            this.kind = A2aBeginExFW.KIND_CANCEL_TASK;
            final A2aCancelTaskBeginExMatcherBuilder matcher = new A2aCancelTaskBeginExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public A2aSubscribeToTaskBeginExMatcherBuilder subscribeToTask()
        {
            this.kind = A2aBeginExFW.KIND_SUBSCRIBE_TO_TASK;
            final A2aSubscribeToTaskBeginExMatcherBuilder matcher = new A2aSubscribeToTaskBeginExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public A2aPushNotificationBeginExMatcherBuilder pushNotification()
        {
            this.kind = A2aBeginExFW.KIND_PUSH_NOTIFICATION;
            final A2aPushNotificationBeginExMatcherBuilder matcher = new A2aPushNotificationBeginExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public A2aListPushNotificationsBeginExMatcherBuilder listPushNotifications()
        {
            this.kind = A2aBeginExFW.KIND_LIST_PUSH_NOTIFICATIONS;
            final A2aListPushNotificationsBeginExMatcherBuilder matcher = new A2aListPushNotificationsBeginExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public A2aCreateTaskPushNotificationConfigBeginExMatcherBuilder createTaskPushNotificationConfig()
        {
            this.kind = A2aBeginExFW.KIND_CREATE_TASK_PUSH_NOTIFICATION_CONFIG;
            final A2aCreateTaskPushNotificationConfigBeginExMatcherBuilder matcher =
                new A2aCreateTaskPushNotificationConfigBeginExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public A2aGetTaskPushNotificationConfigBeginExMatcherBuilder getTaskPushNotificationConfig()
        {
            this.kind = A2aBeginExFW.KIND_GET_TASK_PUSH_NOTIFICATION_CONFIG;
            final A2aGetTaskPushNotificationConfigBeginExMatcherBuilder matcher =
                new A2aGetTaskPushNotificationConfigBeginExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public A2aListTaskPushNotificationConfigsBeginExMatcherBuilder listTaskPushNotificationConfigs()
        {
            this.kind = A2aBeginExFW.KIND_LIST_TASK_PUSH_NOTIFICATION_CONFIGS;
            final A2aListTaskPushNotificationConfigsBeginExMatcherBuilder matcher =
                new A2aListTaskPushNotificationConfigsBeginExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public A2aDeleteTaskPushNotificationConfigBeginExMatcherBuilder deleteTaskPushNotificationConfig()
        {
            this.kind = A2aBeginExFW.KIND_DELETE_TASK_PUSH_NOTIFICATION_CONFIG;
            final A2aDeleteTaskPushNotificationConfigBeginExMatcherBuilder matcher =
                new A2aDeleteTaskPushNotificationConfigBeginExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public A2aGetExtendedAgentCardBeginExMatcherBuilder getExtendedAgentCard()
        {
            this.kind = A2aBeginExFW.KIND_GET_EXTENDED_AGENT_CARD;
            final A2aGetExtendedAgentCardBeginExMatcherBuilder matcher = new A2aGetExtendedAgentCardBeginExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }
        public BytesMatcher build()
        {
            return typeId != null || kind != null ? this::match : buf -> null;
        }

        private A2aBeginExFW match(
            ByteBuffer byteBuf) throws Exception
        {
            if (!byteBuf.hasRemaining())
            {
                return null;
            }

            bufferRO.wrap(byteBuf);
            final A2aBeginExFW beginEx = beginExRO.tryWrap(bufferRO, byteBuf.position(), byteBuf.capacity());

            if (beginEx != null &&
                matchTypeId(beginEx) &&
                matchKind(beginEx) &&
                matchCase(beginEx))
            {
                byteBuf.position(byteBuf.position() + beginEx.sizeof());
                return beginEx;
            }

            throw new Exception(beginEx != null ? beginEx.toString() : "null");
        }

        private boolean matchTypeId(
            A2aBeginExFW beginEx)
        {
            return typeId == null || typeId == beginEx.typeId();
        }

        private boolean matchKind(
            A2aBeginExFW beginEx)
        {
            return kind == null || kind == beginEx.kind();
        }

        private boolean matchCase(
            A2aBeginExFW beginEx)
        {
            return caseMatcher == null || caseMatcher.test(beginEx);
        }

        public final class A2aGetAgentCardBeginExMatcherBuilder
        {
            private String16FW agent;
            private Long timeout;

            public A2aGetAgentCardBeginExMatcherBuilder agent(
                String agent)
            {
                this.agent = new String16FW(agent);
                return this;
            }

            public A2aGetAgentCardBeginExMatcherBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExMatcherBuilder build()
            {
                return A2aBeginExMatcherBuilder.this;
            }

            private boolean match(
                A2aBeginExFW beginEx)
            {
                final A2aGetAgentCardBeginExFW getAgentCard = beginEx.getAgentCard();
                return matchAgent(getAgentCard) && matchTimeout(getAgentCard);
            }

            private boolean matchAgent(
                A2aGetAgentCardBeginExFW getAgentCard)
            {
                return agent == null || agent.equals(getAgentCard.agent());
            }

            private boolean matchTimeout(
                A2aGetAgentCardBeginExFW getAgentCard)
            {
                return timeout == null || timeout == getAgentCard.timeout();
            }
        }

        public final class A2aSendMessageBeginExMatcherBuilder
        {
            private String16FW agent;
            private String16FW extensions;
            private Integer contentLength;
            private Long timeout;
            private String16FW authorizationCallback;
            private String16FW configId;
            private String16FW pushId;
            private byte[] resume;

            public A2aSendMessageBeginExMatcherBuilder agent(
                String agent)
            {
                this.agent = new String16FW(agent);
                return this;
            }

            public A2aSendMessageBeginExMatcherBuilder extensions(
                String extensions)
            {
                this.extensions = new String16FW(extensions);
                return this;
            }

            public A2aSendMessageBeginExMatcherBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aSendMessageBeginExMatcherBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aSendMessageBeginExMatcherBuilder authorizationCallback(
                String authorizationCallback)
            {
                this.authorizationCallback = new String16FW(authorizationCallback);
                return this;
            }

            public A2aSendMessageBeginExMatcherBuilder configId(
                String configId)
            {
                this.configId = new String16FW(configId);
                return this;
            }

            public A2aSendMessageBeginExMatcherBuilder pushId(
                String pushId)
            {
                this.pushId = new String16FW(pushId);
                return this;
            }

            public A2aSendMessageBeginExMatcherBuilder resume(
                String resume)
            {
                this.resume = resume.getBytes(UTF_8);
                return this;
            }

            public A2aBeginExMatcherBuilder build()
            {
                return A2aBeginExMatcherBuilder.this;
            }

            private boolean match(
                A2aBeginExFW beginEx)
            {
                final A2aSendMessageBeginExFW sendMessage = beginEx.sendMessage();
                return matchAgent(sendMessage) && matchExtensions(sendMessage) && matchContentLength(sendMessage) &&
                    matchTimeout(sendMessage) && matchAuthorizationCallback(sendMessage) &&
                    matchConfigId(sendMessage) && matchPushId(sendMessage) && matchResume(sendMessage);
            }

            private boolean matchAgent(
                A2aSendMessageBeginExFW sendMessage)
            {
                return agent == null || agent.equals(sendMessage.agent());
            }

            private boolean matchExtensions(
                A2aSendMessageBeginExFW sendMessage)
            {
                return extensions == null || extensions.equals(sendMessage.extensions());
            }

            private boolean matchContentLength(
                A2aSendMessageBeginExFW sendMessage)
            {
                return contentLength == null || contentLength == sendMessage.contentLength();
            }

            private boolean matchTimeout(
                A2aSendMessageBeginExFW sendMessage)
            {
                return timeout == null || timeout == sendMessage.timeout();
            }

            private boolean matchAuthorizationCallback(
                A2aSendMessageBeginExFW sendMessage)
            {
                return authorizationCallback == null || authorizationCallback.equals(sendMessage.authorizationCallback());
            }

            private boolean matchConfigId(
                A2aSendMessageBeginExFW sendMessage)
            {
                return configId == null || configId.equals(sendMessage.configId());
            }

            private boolean matchPushId(
                A2aSendMessageBeginExFW sendMessage)
            {
                return pushId == null || pushId.equals(sendMessage.pushId());
            }

            private boolean matchResume(
                A2aSendMessageBeginExFW sendMessage)
            {
                final OctetsFW actual = sendMessage.resume();
                final byte[] actualBytes = actual != null ? new byte[actual.sizeof()] : null;

                if (actualBytes != null)
                {
                    actual.buffer().getBytes(actual.offset(), actualBytes);
                }

                return resume == null || Arrays.equals(resume, actualBytes);
            }
        }

        public final class A2aSendStreamingMessageBeginExMatcherBuilder
        {
            private String16FW agent;
            private String16FW extensions;
            private Integer contentLength;
            private Long timeout;
            private String16FW authorizationCallback;
            private String16FW configId;
            private String16FW pushId;
            private byte[] resume;

            public A2aSendStreamingMessageBeginExMatcherBuilder agent(
                String agent)
            {
                this.agent = new String16FW(agent);
                return this;
            }

            public A2aSendStreamingMessageBeginExMatcherBuilder extensions(
                String extensions)
            {
                this.extensions = new String16FW(extensions);
                return this;
            }

            public A2aSendStreamingMessageBeginExMatcherBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aSendStreamingMessageBeginExMatcherBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aSendStreamingMessageBeginExMatcherBuilder authorizationCallback(
                String authorizationCallback)
            {
                this.authorizationCallback = new String16FW(authorizationCallback);
                return this;
            }

            public A2aSendStreamingMessageBeginExMatcherBuilder configId(
                String configId)
            {
                this.configId = new String16FW(configId);
                return this;
            }

            public A2aSendStreamingMessageBeginExMatcherBuilder pushId(
                String pushId)
            {
                this.pushId = new String16FW(pushId);
                return this;
            }

            public A2aSendStreamingMessageBeginExMatcherBuilder resume(
                String resume)
            {
                this.resume = resume.getBytes(UTF_8);
                return this;
            }

            public A2aBeginExMatcherBuilder build()
            {
                return A2aBeginExMatcherBuilder.this;
            }

            private boolean match(
                A2aBeginExFW beginEx)
            {
                final A2aSendStreamingMessageBeginExFW streamingMessage = beginEx.sendStreamingMessage();
                return matchAgent(streamingMessage) && matchExtensions(streamingMessage) &&
                    matchContentLength(streamingMessage) && matchTimeout(streamingMessage) &&
                    matchAuthorizationCallback(streamingMessage) &&
                    matchConfigId(streamingMessage) && matchPushId(streamingMessage) && matchResume(streamingMessage);
            }

            private boolean matchAgent(
                A2aSendStreamingMessageBeginExFW streamingMessage)
            {
                return agent == null || agent.equals(streamingMessage.agent());
            }

            private boolean matchExtensions(
                A2aSendStreamingMessageBeginExFW streamingMessage)
            {
                return extensions == null || extensions.equals(streamingMessage.extensions());
            }

            private boolean matchContentLength(
                A2aSendStreamingMessageBeginExFW streamingMessage)
            {
                return contentLength == null || contentLength == streamingMessage.contentLength();
            }

            private boolean matchTimeout(
                A2aSendStreamingMessageBeginExFW streamingMessage)
            {
                return timeout == null || timeout == streamingMessage.timeout();
            }

            private boolean matchAuthorizationCallback(
                A2aSendStreamingMessageBeginExFW streamingMessage)
            {
                return authorizationCallback == null || authorizationCallback.equals(streamingMessage.authorizationCallback());
            }

            private boolean matchConfigId(
                A2aSendStreamingMessageBeginExFW streamingMessage)
            {
                return configId == null || configId.equals(streamingMessage.configId());
            }

            private boolean matchPushId(
                A2aSendStreamingMessageBeginExFW streamingMessage)
            {
                return pushId == null || pushId.equals(streamingMessage.pushId());
            }

            private boolean matchResume(
                A2aSendStreamingMessageBeginExFW streamingMessage)
            {
                final OctetsFW actual = streamingMessage.resume();
                final byte[] actualBytes = actual != null ? new byte[actual.sizeof()] : null;

                if (actualBytes != null)
                {
                    actual.buffer().getBytes(actual.offset(), actualBytes);
                }

                return resume == null || Arrays.equals(resume, actualBytes);
            }
        }

        public final class A2aGetTaskBeginExMatcherBuilder
        {
            private String16FW agent;
            private String16FW extensions;
            private String16FW taskId;
            private Integer contentLength;
            private Long timeout;

            public A2aGetTaskBeginExMatcherBuilder agent(
                String agent)
            {
                this.agent = new String16FW(agent);
                return this;
            }

            public A2aGetTaskBeginExMatcherBuilder extensions(
                String extensions)
            {
                this.extensions = new String16FW(extensions);
                return this;
            }

            public A2aGetTaskBeginExMatcherBuilder taskId(
                String taskId)
            {
                this.taskId = new String16FW(taskId);
                return this;
            }

            public A2aGetTaskBeginExMatcherBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aGetTaskBeginExMatcherBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExMatcherBuilder build()
            {
                return A2aBeginExMatcherBuilder.this;
            }

            private boolean match(
                A2aBeginExFW beginEx)
            {
                final A2aGetTaskBeginExFW getTask = beginEx.getTask();
                return matchAgent(getTask) && matchExtensions(getTask) && matchTaskId(getTask) &&
                    matchContentLength(getTask) && matchTimeout(getTask);
            }

            private boolean matchAgent(
                A2aGetTaskBeginExFW getTask)
            {
                return agent == null || agent.equals(getTask.agent());
            }

            private boolean matchExtensions(
                A2aGetTaskBeginExFW getTask)
            {
                return extensions == null || extensions.equals(getTask.extensions());
            }

            private boolean matchTaskId(
                A2aGetTaskBeginExFW getTask)
            {
                return taskId == null || taskId.equals(getTask.taskId());
            }

            private boolean matchContentLength(
                A2aGetTaskBeginExFW getTask)
            {
                return contentLength == null || contentLength == getTask.contentLength();
            }

            private boolean matchTimeout(
                A2aGetTaskBeginExFW getTask)
            {
                return timeout == null || timeout == getTask.timeout();
            }
        }

        public final class A2aListTasksBeginExMatcherBuilder
        {
            private String16FW agent;
            private String16FW extensions;
            private Integer contentLength;
            private Long timeout;

            public A2aListTasksBeginExMatcherBuilder agent(
                String agent)
            {
                this.agent = new String16FW(agent);
                return this;
            }

            public A2aListTasksBeginExMatcherBuilder extensions(
                String extensions)
            {
                this.extensions = new String16FW(extensions);
                return this;
            }

            public A2aListTasksBeginExMatcherBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aListTasksBeginExMatcherBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExMatcherBuilder build()
            {
                return A2aBeginExMatcherBuilder.this;
            }

            private boolean match(
                A2aBeginExFW beginEx)
            {
                final A2aListTasksBeginExFW listTasks = beginEx.listTasks();
                return matchAgent(listTasks) && matchExtensions(listTasks) &&
                    matchContentLength(listTasks) && matchTimeout(listTasks);
            }

            private boolean matchAgent(
                A2aListTasksBeginExFW listTasks)
            {
                return agent == null || agent.equals(listTasks.agent());
            }

            private boolean matchExtensions(
                A2aListTasksBeginExFW listTasks)
            {
                return extensions == null || extensions.equals(listTasks.extensions());
            }

            private boolean matchContentLength(
                A2aListTasksBeginExFW listTasks)
            {
                return contentLength == null || contentLength == listTasks.contentLength();
            }

            private boolean matchTimeout(
                A2aListTasksBeginExFW listTasks)
            {
                return timeout == null || timeout == listTasks.timeout();
            }
        }

        public final class A2aCancelTaskBeginExMatcherBuilder
        {
            private String16FW agent;
            private String16FW extensions;
            private String16FW taskId;
            private Integer contentLength;
            private Long timeout;

            public A2aCancelTaskBeginExMatcherBuilder agent(
                String agent)
            {
                this.agent = new String16FW(agent);
                return this;
            }

            public A2aCancelTaskBeginExMatcherBuilder extensions(
                String extensions)
            {
                this.extensions = new String16FW(extensions);
                return this;
            }

            public A2aCancelTaskBeginExMatcherBuilder taskId(
                String taskId)
            {
                this.taskId = new String16FW(taskId);
                return this;
            }

            public A2aCancelTaskBeginExMatcherBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aCancelTaskBeginExMatcherBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExMatcherBuilder build()
            {
                return A2aBeginExMatcherBuilder.this;
            }

            private boolean match(
                A2aBeginExFW beginEx)
            {
                final A2aCancelTaskBeginExFW cancelTask = beginEx.cancelTask();
                return matchAgent(cancelTask) && matchExtensions(cancelTask) && matchTaskId(cancelTask) &&
                    matchContentLength(cancelTask) && matchTimeout(cancelTask);
            }

            private boolean matchAgent(
                A2aCancelTaskBeginExFW cancelTask)
            {
                return agent == null || agent.equals(cancelTask.agent());
            }

            private boolean matchExtensions(
                A2aCancelTaskBeginExFW cancelTask)
            {
                return extensions == null || extensions.equals(cancelTask.extensions());
            }

            private boolean matchTaskId(
                A2aCancelTaskBeginExFW cancelTask)
            {
                return taskId == null || taskId.equals(cancelTask.taskId());
            }

            private boolean matchContentLength(
                A2aCancelTaskBeginExFW cancelTask)
            {
                return contentLength == null || contentLength == cancelTask.contentLength();
            }

            private boolean matchTimeout(
                A2aCancelTaskBeginExFW cancelTask)
            {
                return timeout == null || timeout == cancelTask.timeout();
            }
        }

        public final class A2aSubscribeToTaskBeginExMatcherBuilder
        {
            private String16FW agent;
            private String16FW extensions;
            private String16FW taskId;
            private Integer contentLength;
            private Long timeout;

            public A2aSubscribeToTaskBeginExMatcherBuilder agent(
                String agent)
            {
                this.agent = new String16FW(agent);
                return this;
            }

            public A2aSubscribeToTaskBeginExMatcherBuilder extensions(
                String extensions)
            {
                this.extensions = new String16FW(extensions);
                return this;
            }

            public A2aSubscribeToTaskBeginExMatcherBuilder taskId(
                String taskId)
            {
                this.taskId = new String16FW(taskId);
                return this;
            }

            public A2aSubscribeToTaskBeginExMatcherBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aSubscribeToTaskBeginExMatcherBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExMatcherBuilder build()
            {
                return A2aBeginExMatcherBuilder.this;
            }

            private boolean match(
                A2aBeginExFW beginEx)
            {
                final A2aSubscribeToTaskBeginExFW subscribeToTask = beginEx.subscribeToTask();
                return matchAgent(subscribeToTask) && matchExtensions(subscribeToTask) && matchTaskId(subscribeToTask) &&
                    matchContentLength(subscribeToTask) && matchTimeout(subscribeToTask);
            }

            private boolean matchAgent(
                A2aSubscribeToTaskBeginExFW subscribeToTask)
            {
                return agent == null || agent.equals(subscribeToTask.agent());
            }

            private boolean matchExtensions(
                A2aSubscribeToTaskBeginExFW subscribeToTask)
            {
                return extensions == null || extensions.equals(subscribeToTask.extensions());
            }

            private boolean matchTaskId(
                A2aSubscribeToTaskBeginExFW subscribeToTask)
            {
                return taskId == null || taskId.equals(subscribeToTask.taskId());
            }

            private boolean matchContentLength(
                A2aSubscribeToTaskBeginExFW subscribeToTask)
            {
                return contentLength == null || contentLength == subscribeToTask.contentLength();
            }

            private boolean matchTimeout(
                A2aSubscribeToTaskBeginExFW subscribeToTask)
            {
                return timeout == null || timeout == subscribeToTask.timeout();
            }
        }

        public final class A2aPushNotificationBeginExMatcherBuilder
        {
            private String16FW agent;
            private String16FW extensions;
            private String16FW taskId;
            private String16FW configId;
            private String16FW pushId;
            private byte[] resume;

            public A2aPushNotificationBeginExMatcherBuilder agent(
                String agent)
            {
                this.agent = new String16FW(agent);
                return this;
            }

            public A2aPushNotificationBeginExMatcherBuilder extensions(
                String extensions)
            {
                this.extensions = new String16FW(extensions);
                return this;
            }

            public A2aPushNotificationBeginExMatcherBuilder taskId(
                String taskId)
            {
                this.taskId = new String16FW(taskId);
                return this;
            }

            public A2aPushNotificationBeginExMatcherBuilder configId(
                String configId)
            {
                this.configId = new String16FW(configId);
                return this;
            }

            public A2aPushNotificationBeginExMatcherBuilder pushId(
                String pushId)
            {
                this.pushId = new String16FW(pushId);
                return this;
            }

            public A2aPushNotificationBeginExMatcherBuilder resume(
                String resume)
            {
                this.resume = resume.getBytes(UTF_8);
                return this;
            }

            public A2aBeginExMatcherBuilder build()
            {
                return A2aBeginExMatcherBuilder.this;
            }

            private boolean match(
                A2aBeginExFW beginEx)
            {
                final A2aPushNotificationBeginExFW pushNotification = beginEx.pushNotification();
                return matchAgent(pushNotification) && matchExtensions(pushNotification) && matchTaskId(pushNotification) &&
                    matchConfigId(pushNotification) && matchPushId(pushNotification) && matchResume(pushNotification);
            }

            private boolean matchPushId(
                A2aPushNotificationBeginExFW pushNotification)
            {
                return pushId == null || pushId.equals(pushNotification.pushId());
            }

            private boolean matchResume(
                A2aPushNotificationBeginExFW pushNotification)
            {
                final OctetsFW actual = pushNotification.resume();
                final byte[] actualBytes = actual != null ? new byte[actual.sizeof()] : null;

                if (actualBytes != null)
                {
                    actual.buffer().getBytes(actual.offset(), actualBytes);
                }

                return resume == null || Arrays.equals(resume, actualBytes);
            }

            private boolean matchConfigId(
                A2aPushNotificationBeginExFW pushNotification)
            {
                return configId == null || configId.equals(pushNotification.configId());
            }

            private boolean matchAgent(
                A2aPushNotificationBeginExFW pushNotification)
            {
                return agent == null || agent.equals(pushNotification.agent());
            }

            private boolean matchExtensions(
                A2aPushNotificationBeginExFW pushNotification)
            {
                return extensions == null || extensions.equals(pushNotification.extensions());
            }

            private boolean matchTaskId(
                A2aPushNotificationBeginExFW pushNotification)
            {
                return taskId == null || taskId.equals(pushNotification.taskId());
            }
        }

        public final class A2aListPushNotificationsBeginExMatcherBuilder
        {
            private String16FW agent;

            public A2aListPushNotificationsBeginExMatcherBuilder agent(
                String agent)
            {
                this.agent = new String16FW(agent);
                return this;
            }

            public A2aBeginExMatcherBuilder build()
            {
                return A2aBeginExMatcherBuilder.this;
            }

            private boolean match(
                A2aBeginExFW beginEx)
            {
                final A2aListPushNotificationsBeginExFW listPushNotifications = beginEx.listPushNotifications();
                return agent == null || agent.equals(listPushNotifications.agent());
            }
        }

        public final class A2aCreateTaskPushNotificationConfigBeginExMatcherBuilder
        {
            private String16FW agent;
            private String16FW extensions;
            private String16FW taskId;
            private Integer contentLength;
            private Long timeout;

            public A2aCreateTaskPushNotificationConfigBeginExMatcherBuilder agent(
                String agent)
            {
                this.agent = new String16FW(agent);
                return this;
            }

            public A2aCreateTaskPushNotificationConfigBeginExMatcherBuilder extensions(
                String extensions)
            {
                this.extensions = new String16FW(extensions);
                return this;
            }

            public A2aCreateTaskPushNotificationConfigBeginExMatcherBuilder taskId(
                String taskId)
            {
                this.taskId = new String16FW(taskId);
                return this;
            }

            public A2aCreateTaskPushNotificationConfigBeginExMatcherBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aCreateTaskPushNotificationConfigBeginExMatcherBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExMatcherBuilder build()
            {
                return A2aBeginExMatcherBuilder.this;
            }

            private boolean match(
                A2aBeginExFW beginEx)
            {
                final A2aCreateTaskPushNotificationConfigBeginExFW createConfig = beginEx.createTaskPushNotificationConfig();
                return matchAgent(createConfig) && matchExtensions(createConfig) && matchTaskId(createConfig) &&
                    matchContentLength(createConfig) && matchTimeout(createConfig);
            }

            private boolean matchAgent(
                A2aCreateTaskPushNotificationConfigBeginExFW createConfig)
            {
                return agent == null || agent.equals(createConfig.agent());
            }

            private boolean matchExtensions(
                A2aCreateTaskPushNotificationConfigBeginExFW createConfig)
            {
                return extensions == null || extensions.equals(createConfig.extensions());
            }

            private boolean matchTaskId(
                A2aCreateTaskPushNotificationConfigBeginExFW createConfig)
            {
                return taskId == null || taskId.equals(createConfig.taskId());
            }

            private boolean matchContentLength(
                A2aCreateTaskPushNotificationConfigBeginExFW createConfig)
            {
                return contentLength == null || contentLength == createConfig.contentLength();
            }

            private boolean matchTimeout(
                A2aCreateTaskPushNotificationConfigBeginExFW createConfig)
            {
                return timeout == null || timeout == createConfig.timeout();
            }
        }

        public final class A2aGetTaskPushNotificationConfigBeginExMatcherBuilder
        {
            private String16FW agent;
            private String16FW extensions;
            private String16FW taskId;
            private Integer contentLength;
            private Long timeout;

            public A2aGetTaskPushNotificationConfigBeginExMatcherBuilder agent(
                String agent)
            {
                this.agent = new String16FW(agent);
                return this;
            }

            public A2aGetTaskPushNotificationConfigBeginExMatcherBuilder extensions(
                String extensions)
            {
                this.extensions = new String16FW(extensions);
                return this;
            }

            public A2aGetTaskPushNotificationConfigBeginExMatcherBuilder taskId(
                String taskId)
            {
                this.taskId = new String16FW(taskId);
                return this;
            }

            public A2aGetTaskPushNotificationConfigBeginExMatcherBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aGetTaskPushNotificationConfigBeginExMatcherBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExMatcherBuilder build()
            {
                return A2aBeginExMatcherBuilder.this;
            }

            private boolean match(
                A2aBeginExFW beginEx)
            {
                final A2aGetTaskPushNotificationConfigBeginExFW getConfig = beginEx.getTaskPushNotificationConfig();
                return matchAgent(getConfig) && matchExtensions(getConfig) && matchTaskId(getConfig) &&
                    matchContentLength(getConfig) && matchTimeout(getConfig);
            }

            private boolean matchAgent(
                A2aGetTaskPushNotificationConfigBeginExFW getConfig)
            {
                return agent == null || agent.equals(getConfig.agent());
            }

            private boolean matchExtensions(
                A2aGetTaskPushNotificationConfigBeginExFW getConfig)
            {
                return extensions == null || extensions.equals(getConfig.extensions());
            }

            private boolean matchTaskId(
                A2aGetTaskPushNotificationConfigBeginExFW getConfig)
            {
                return taskId == null || taskId.equals(getConfig.taskId());
            }

            private boolean matchContentLength(
                A2aGetTaskPushNotificationConfigBeginExFW getConfig)
            {
                return contentLength == null || contentLength == getConfig.contentLength();
            }

            private boolean matchTimeout(
                A2aGetTaskPushNotificationConfigBeginExFW getConfig)
            {
                return timeout == null || timeout == getConfig.timeout();
            }
        }

        public final class A2aListTaskPushNotificationConfigsBeginExMatcherBuilder
        {
            private String16FW agent;
            private String16FW extensions;
            private String16FW taskId;
            private Integer contentLength;
            private Long timeout;

            public A2aListTaskPushNotificationConfigsBeginExMatcherBuilder agent(
                String agent)
            {
                this.agent = new String16FW(agent);
                return this;
            }

            public A2aListTaskPushNotificationConfigsBeginExMatcherBuilder extensions(
                String extensions)
            {
                this.extensions = new String16FW(extensions);
                return this;
            }

            public A2aListTaskPushNotificationConfigsBeginExMatcherBuilder taskId(
                String taskId)
            {
                this.taskId = new String16FW(taskId);
                return this;
            }

            public A2aListTaskPushNotificationConfigsBeginExMatcherBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aListTaskPushNotificationConfigsBeginExMatcherBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExMatcherBuilder build()
            {
                return A2aBeginExMatcherBuilder.this;
            }

            private boolean match(
                A2aBeginExFW beginEx)
            {
                final A2aListTaskPushNotificationConfigsBeginExFW listConfigs = beginEx.listTaskPushNotificationConfigs();
                return matchAgent(listConfigs) && matchExtensions(listConfigs) && matchTaskId(listConfigs) &&
                    matchContentLength(listConfigs) && matchTimeout(listConfigs);
            }

            private boolean matchAgent(
                A2aListTaskPushNotificationConfigsBeginExFW listConfigs)
            {
                return agent == null || agent.equals(listConfigs.agent());
            }

            private boolean matchExtensions(
                A2aListTaskPushNotificationConfigsBeginExFW listConfigs)
            {
                return extensions == null || extensions.equals(listConfigs.extensions());
            }

            private boolean matchTaskId(
                A2aListTaskPushNotificationConfigsBeginExFW listConfigs)
            {
                return taskId == null || taskId.equals(listConfigs.taskId());
            }

            private boolean matchContentLength(
                A2aListTaskPushNotificationConfigsBeginExFW listConfigs)
            {
                return contentLength == null || contentLength == listConfigs.contentLength();
            }

            private boolean matchTimeout(
                A2aListTaskPushNotificationConfigsBeginExFW listConfigs)
            {
                return timeout == null || timeout == listConfigs.timeout();
            }
        }

        public final class A2aDeleteTaskPushNotificationConfigBeginExMatcherBuilder
        {
            private String16FW agent;
            private String16FW extensions;
            private String16FW taskId;
            private Integer contentLength;
            private Long timeout;

            public A2aDeleteTaskPushNotificationConfigBeginExMatcherBuilder agent(
                String agent)
            {
                this.agent = new String16FW(agent);
                return this;
            }

            public A2aDeleteTaskPushNotificationConfigBeginExMatcherBuilder extensions(
                String extensions)
            {
                this.extensions = new String16FW(extensions);
                return this;
            }

            public A2aDeleteTaskPushNotificationConfigBeginExMatcherBuilder taskId(
                String taskId)
            {
                this.taskId = new String16FW(taskId);
                return this;
            }

            public A2aDeleteTaskPushNotificationConfigBeginExMatcherBuilder contentLength(
                int contentLength)
            {
                this.contentLength = contentLength;
                return this;
            }

            public A2aDeleteTaskPushNotificationConfigBeginExMatcherBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExMatcherBuilder build()
            {
                return A2aBeginExMatcherBuilder.this;
            }

            private boolean match(
                A2aBeginExFW beginEx)
            {
                final A2aDeleteTaskPushNotificationConfigBeginExFW deleteConfig = beginEx.deleteTaskPushNotificationConfig();
                return matchAgent(deleteConfig) && matchExtensions(deleteConfig) && matchTaskId(deleteConfig) &&
                    matchContentLength(deleteConfig) && matchTimeout(deleteConfig);
            }

            private boolean matchAgent(
                A2aDeleteTaskPushNotificationConfigBeginExFW deleteConfig)
            {
                return agent == null || agent.equals(deleteConfig.agent());
            }

            private boolean matchExtensions(
                A2aDeleteTaskPushNotificationConfigBeginExFW deleteConfig)
            {
                return extensions == null || extensions.equals(deleteConfig.extensions());
            }

            private boolean matchTaskId(
                A2aDeleteTaskPushNotificationConfigBeginExFW deleteConfig)
            {
                return taskId == null || taskId.equals(deleteConfig.taskId());
            }

            private boolean matchContentLength(
                A2aDeleteTaskPushNotificationConfigBeginExFW deleteConfig)
            {
                return contentLength == null || contentLength == deleteConfig.contentLength();
            }

            private boolean matchTimeout(
                A2aDeleteTaskPushNotificationConfigBeginExFW deleteConfig)
            {
                return timeout == null || timeout == deleteConfig.timeout();
            }
        }

        public final class A2aGetExtendedAgentCardBeginExMatcherBuilder
        {
            private String16FW agent;
            private String16FW extensions;
            private Long timeout;

            public A2aGetExtendedAgentCardBeginExMatcherBuilder agent(
                String agent)
            {
                this.agent = new String16FW(agent);
                return this;
            }

            public A2aGetExtendedAgentCardBeginExMatcherBuilder extensions(
                String extensions)
            {
                this.extensions = new String16FW(extensions);
                return this;
            }

            public A2aGetExtendedAgentCardBeginExMatcherBuilder timeout(
                long timeout)
            {
                this.timeout = timeout;
                return this;
            }

            public A2aBeginExMatcherBuilder build()
            {
                return A2aBeginExMatcherBuilder.this;
            }

            private boolean match(
                A2aBeginExFW beginEx)
            {
                final A2aGetExtendedAgentCardBeginExFW extendedCard = beginEx.getExtendedAgentCard();
                return matchAgent(extendedCard) && matchExtensions(extendedCard) && matchTimeout(extendedCard);
            }

            private boolean matchAgent(
                A2aGetExtendedAgentCardBeginExFW extendedCard)
            {
                return agent == null || agent.equals(extendedCard.agent());
            }

            private boolean matchExtensions(
                A2aGetExtendedAgentCardBeginExFW extendedCard)
            {
                return extensions == null || extensions.equals(extendedCard.extensions());
            }

            private boolean matchTimeout(
                A2aGetExtendedAgentCardBeginExFW extendedCard)
            {
                return timeout == null || timeout == extendedCard.timeout();
            }
        }
    }

    public static final class A2aDataExBuilder
    {
        private final MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[512]);
        private final A2aDataExFW.Builder dataExRW = new A2aDataExFW.Builder();

        private A2aDataExBuilder()
        {
            dataExRW.wrap(writeBuffer, 0, writeBuffer.capacity());
        }

        public A2aDataExBuilder typeId(
            int typeId)
        {
            dataExRW.typeId(typeId);
            return this;
        }

        public A2aTaskDataExBuilder task()
        {
            return new A2aTaskDataExBuilder();
        }

        public A2aMessageDataExBuilder message()
        {
            return new A2aMessageDataExBuilder();
        }

        public A2aStatusUpdateDataExBuilder statusUpdate()
        {
            return new A2aStatusUpdateDataExBuilder();
        }

        public A2aPushOfferDataExBuilder pushOffer()
        {
            return new A2aPushOfferDataExBuilder();
        }

        public A2aArtifactUpdateDataExBuilder artifactUpdate()
        {
            return new A2aArtifactUpdateDataExBuilder();
        }

        public byte[] build()
        {
            final byte[] array = new byte[dataExRW.limit()];
            writeBuffer.getBytes(0, array);
            return array;
        }

        public final class A2aTaskDataExBuilder
        {
            private String taskId;
            private String contextId;
            private A2aTaskState state = A2aTaskState.UNSPECIFIED;
            private String messageId;
            private int deferred;

            public A2aTaskDataExBuilder taskId(
                String taskId)
            {
                this.taskId = taskId;
                return this;
            }

            public A2aTaskDataExBuilder contextId(
                String contextId)
            {
                this.contextId = contextId;
                return this;
            }

            public A2aTaskDataExBuilder state(
                String state)
            {
                this.state = A2aTaskState.valueOf(state);
                return this;
            }

            public A2aTaskDataExBuilder messageId(
                String messageId)
            {
                this.messageId = messageId;
                return this;
            }

            public A2aTaskDataExBuilder deferred(
                int deferred)
            {
                this.deferred = deferred;
                return this;
            }

            public A2aDataExBuilder build()
            {
                dataExRW.task(b -> b.taskId(taskId).contextId(contextId).state(s -> s.set(state)).messageId(messageId)
                    .deferred(deferred));
                return A2aDataExBuilder.this;
            }
        }

        public final class A2aMessageDataExBuilder
        {
            private String taskId;
            private String contextId;
            private String messageId;
            private int deferred;

            public A2aMessageDataExBuilder taskId(
                String taskId)
            {
                this.taskId = taskId;
                return this;
            }

            public A2aMessageDataExBuilder contextId(
                String contextId)
            {
                this.contextId = contextId;
                return this;
            }

            public A2aMessageDataExBuilder messageId(
                String messageId)
            {
                this.messageId = messageId;
                return this;
            }

            public A2aMessageDataExBuilder deferred(
                int deferred)
            {
                this.deferred = deferred;
                return this;
            }

            public A2aDataExBuilder build()
            {
                dataExRW.message(b -> b.taskId(taskId).contextId(contextId).messageId(messageId).deferred(deferred));
                return A2aDataExBuilder.this;
            }
        }

        public final class A2aStatusUpdateDataExBuilder
        {
            private String taskId;
            private String contextId;
            private A2aTaskState state = A2aTaskState.UNSPECIFIED;
            private String messageId;
            private int deferred;

            public A2aStatusUpdateDataExBuilder taskId(
                String taskId)
            {
                this.taskId = taskId;
                return this;
            }

            public A2aStatusUpdateDataExBuilder contextId(
                String contextId)
            {
                this.contextId = contextId;
                return this;
            }

            public A2aStatusUpdateDataExBuilder state(
                String state)
            {
                this.state = A2aTaskState.valueOf(state);
                return this;
            }

            public A2aStatusUpdateDataExBuilder messageId(
                String messageId)
            {
                this.messageId = messageId;
                return this;
            }

            public A2aStatusUpdateDataExBuilder deferred(
                int deferred)
            {
                this.deferred = deferred;
                return this;
            }

            public A2aDataExBuilder build()
            {
                dataExRW.statusUpdate(b -> b.taskId(taskId).contextId(contextId).state(s -> s.set(state)).messageId(messageId)
                    .deferred(deferred));
                return A2aDataExBuilder.this;
            }
        }

        public final class A2aPushOfferDataExBuilder
        {
            private String pushId;
            private String agent;
            private String taskId;
            private byte[] resume = new byte[0];

            public A2aPushOfferDataExBuilder pushId(
                String pushId)
            {
                this.pushId = pushId;
                return this;
            }

            public A2aPushOfferDataExBuilder agent(
                String agent)
            {
                this.agent = agent;
                return this;
            }

            public A2aPushOfferDataExBuilder taskId(
                String taskId)
            {
                this.taskId = taskId;
                return this;
            }

            public A2aPushOfferDataExBuilder resume(
                String resume)
            {
                this.resume = resume.getBytes(UTF_8);
                return this;
            }

            public A2aDataExBuilder build()
            {
                dataExRW.pushOffer(b -> b.pushId(pushId).agent(agent).taskId(taskId).resume(r -> r.set(resume)));
                return A2aDataExBuilder.this;
            }
        }

        public final class A2aArtifactUpdateDataExBuilder
        {
            private String taskId;
            private String contextId;
            private String artifactId;
            private A2aFlag append = A2aFlag.UNSPECIFIED;
            private A2aFlag lastChunk = A2aFlag.UNSPECIFIED;
            private int deferred;

            public A2aArtifactUpdateDataExBuilder taskId(
                String taskId)
            {
                this.taskId = taskId;
                return this;
            }

            public A2aArtifactUpdateDataExBuilder contextId(
                String contextId)
            {
                this.contextId = contextId;
                return this;
            }

            public A2aArtifactUpdateDataExBuilder artifactId(
                String artifactId)
            {
                this.artifactId = artifactId;
                return this;
            }

            public A2aArtifactUpdateDataExBuilder append(
                boolean append)
            {
                this.append = append ? A2aFlag.TRUE : A2aFlag.FALSE;
                return this;
            }

            public A2aArtifactUpdateDataExBuilder lastChunk(
                boolean lastChunk)
            {
                this.lastChunk = lastChunk ? A2aFlag.TRUE : A2aFlag.FALSE;
                return this;
            }

            public A2aArtifactUpdateDataExBuilder deferred(
                int deferred)
            {
                this.deferred = deferred;
                return this;
            }

            public A2aDataExBuilder build()
            {
                dataExRW.artifactUpdate(b -> b.taskId(taskId).contextId(contextId).artifactId(artifactId)
                    .append(a -> a.set(append)).lastChunk(l -> l.set(lastChunk)).deferred(deferred));
                return A2aDataExBuilder.this;
            }
        }
    }

    public static final class A2aDataExMatcherBuilder
    {
        private final DirectBufferEx bufferRO = new UnsafeBufferEx();
        private final A2aDataExFW dataExRO = new A2aDataExFW();

        private Integer typeId;
        private Integer kind;
        private Predicate<A2aDataExFW> caseMatcher;

        public A2aDataExMatcherBuilder typeId(
            int typeId)
        {
            this.typeId = typeId;
            return this;
        }

        public A2aTaskDataExMatcherBuilder task()
        {
            this.kind = A2aDataExFW.KIND_TASK;
            final A2aTaskDataExMatcherBuilder matcher = new A2aTaskDataExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public A2aMessageDataExMatcherBuilder message()
        {
            this.kind = A2aDataExFW.KIND_MESSAGE;
            final A2aMessageDataExMatcherBuilder matcher = new A2aMessageDataExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public A2aStatusUpdateDataExMatcherBuilder statusUpdate()
        {
            this.kind = A2aDataExFW.KIND_STATUS_UPDATE;
            final A2aStatusUpdateDataExMatcherBuilder matcher = new A2aStatusUpdateDataExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public A2aPushOfferDataExMatcherBuilder pushOffer()
        {
            this.kind = A2aDataExFW.KIND_PUSH_OFFER;
            final A2aPushOfferDataExMatcherBuilder matcher = new A2aPushOfferDataExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public A2aArtifactUpdateDataExMatcherBuilder artifactUpdate()
        {
            this.kind = A2aDataExFW.KIND_ARTIFACT_UPDATE;
            final A2aArtifactUpdateDataExMatcherBuilder matcher = new A2aArtifactUpdateDataExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public BytesMatcher build()
        {
            return typeId != null || kind != null ? this::match : buf -> null;
        }

        private A2aDataExFW match(
            ByteBuffer byteBuf) throws Exception
        {
            if (!byteBuf.hasRemaining())
            {
                return null;
            }

            bufferRO.wrap(byteBuf);
            final A2aDataExFW dataEx = dataExRO.tryWrap(bufferRO, byteBuf.position(), byteBuf.capacity());

            if (dataEx != null &&
                matchTypeId(dataEx) &&
                matchKind(dataEx) &&
                matchCase(dataEx))
            {
                byteBuf.position(byteBuf.position() + dataEx.sizeof());
                return dataEx;
            }

            throw new Exception(dataEx != null ? dataEx.toString() : "null");
        }

        private boolean matchTypeId(
            A2aDataExFW dataEx)
        {
            return typeId == null || typeId == dataEx.typeId();
        }

        private boolean matchKind(
            A2aDataExFW dataEx)
        {
            return kind == null || kind == dataEx.kind();
        }

        private boolean matchCase(
            A2aDataExFW dataEx)
        {
            return caseMatcher == null || caseMatcher.test(dataEx);
        }

        public final class A2aTaskDataExMatcherBuilder
        {
            private String16FW taskId;
            private String16FW contextId;
            private A2aTaskState state;
            private String16FW messageId;
            private Integer deferred;

            public A2aTaskDataExMatcherBuilder taskId(
                String taskId)
            {
                this.taskId = new String16FW(taskId);
                return this;
            }

            public A2aTaskDataExMatcherBuilder contextId(
                String contextId)
            {
                this.contextId = new String16FW(contextId);
                return this;
            }

            public A2aTaskDataExMatcherBuilder state(
                String state)
            {
                this.state = A2aTaskState.valueOf(state);
                return this;
            }

            public A2aTaskDataExMatcherBuilder messageId(
                String messageId)
            {
                this.messageId = new String16FW(messageId);
                return this;
            }

            public A2aTaskDataExMatcherBuilder deferred(
                int deferred)
            {
                this.deferred = deferred;
                return this;
            }

            public A2aDataExMatcherBuilder build()
            {
                return A2aDataExMatcherBuilder.this;
            }

            private boolean match(
                A2aDataExFW dataEx)
            {
                final A2aTaskDataExFW task = dataEx.task();
                return matchTaskId(task) && matchContextId(task) && matchState(task) && matchMessageId(task) &&
                    matchDeferred(task);
            }

            private boolean matchMessageId(
                A2aTaskDataExFW task)
            {
                return messageId == null || messageId.equals(task.messageId());
            }

            private boolean matchTaskId(
                A2aTaskDataExFW task)
            {
                return taskId == null || taskId.equals(task.taskId());
            }

            private boolean matchContextId(
                A2aTaskDataExFW task)
            {
                return contextId == null || contextId.equals(task.contextId());
            }

            private boolean matchState(
                A2aTaskDataExFW task)
            {
                return state == null || state == task.state().get();
            }

            private boolean matchDeferred(
                A2aTaskDataExFW task)
            {
                return deferred == null || deferred == task.deferred();
            }
        }

        public final class A2aMessageDataExMatcherBuilder
        {
            private String16FW taskId;
            private String16FW contextId;
            private String16FW messageId;
            private Integer deferred;

            public A2aMessageDataExMatcherBuilder taskId(
                String taskId)
            {
                this.taskId = new String16FW(taskId);
                return this;
            }

            public A2aMessageDataExMatcherBuilder contextId(
                String contextId)
            {
                this.contextId = new String16FW(contextId);
                return this;
            }

            public A2aMessageDataExMatcherBuilder messageId(
                String messageId)
            {
                this.messageId = new String16FW(messageId);
                return this;
            }

            public A2aMessageDataExMatcherBuilder deferred(
                int deferred)
            {
                this.deferred = deferred;
                return this;
            }

            public A2aDataExMatcherBuilder build()
            {
                return A2aDataExMatcherBuilder.this;
            }

            private boolean match(
                A2aDataExFW dataEx)
            {
                final A2aMessageDataExFW message = dataEx.message();
                return matchTaskId(message) && matchContextId(message) && matchMessageId(message) && matchDeferred(message);
            }

            private boolean matchMessageId(
                A2aMessageDataExFW message)
            {
                return messageId == null || messageId.equals(message.messageId());
            }

            private boolean matchTaskId(
                A2aMessageDataExFW message)
            {
                return taskId == null || taskId.equals(message.taskId());
            }

            private boolean matchContextId(
                A2aMessageDataExFW message)
            {
                return contextId == null || contextId.equals(message.contextId());
            }

            private boolean matchDeferred(
                A2aMessageDataExFW message)
            {
                return deferred == null || deferred == message.deferred();
            }
        }

        public final class A2aPushOfferDataExMatcherBuilder
        {
            private String16FW pushId;
            private String16FW agent;
            private String16FW taskId;
            private byte[] resume;

            public A2aPushOfferDataExMatcherBuilder pushId(
                String pushId)
            {
                this.pushId = new String16FW(pushId);
                return this;
            }

            public A2aPushOfferDataExMatcherBuilder agent(
                String agent)
            {
                this.agent = new String16FW(agent);
                return this;
            }

            public A2aPushOfferDataExMatcherBuilder taskId(
                String taskId)
            {
                this.taskId = new String16FW(taskId);
                return this;
            }

            public A2aPushOfferDataExMatcherBuilder resume(
                String resume)
            {
                this.resume = resume.getBytes(UTF_8);
                return this;
            }

            public A2aDataExMatcherBuilder build()
            {
                return A2aDataExMatcherBuilder.this;
            }

            private boolean match(
                A2aDataExFW dataEx)
            {
                final A2aPushOfferDataExFW pushOffer = dataEx.pushOffer();
                return matchPushId(pushOffer) && matchAgent(pushOffer) && matchTaskId(pushOffer) && matchResume(pushOffer);
            }

            private boolean matchPushId(
                A2aPushOfferDataExFW pushOffer)
            {
                return pushId == null || pushId.equals(pushOffer.pushId());
            }

            private boolean matchAgent(
                A2aPushOfferDataExFW pushOffer)
            {
                return agent == null || agent.equals(pushOffer.agent());
            }

            private boolean matchTaskId(
                A2aPushOfferDataExFW pushOffer)
            {
                return taskId == null || taskId.equals(pushOffer.taskId());
            }

            private boolean matchResume(
                A2aPushOfferDataExFW pushOffer)
            {
                final OctetsFW actual = pushOffer.resume();
                final byte[] actualBytes = actual != null ? new byte[actual.sizeof()] : null;

                if (actualBytes != null)
                {
                    actual.buffer().getBytes(actual.offset(), actualBytes);
                }

                return resume == null || Arrays.equals(resume, actualBytes);
            }
        }

        public final class A2aStatusUpdateDataExMatcherBuilder
        {
            private String16FW taskId;
            private String16FW contextId;
            private A2aTaskState state;
            private String16FW messageId;
            private Integer deferred;

            public A2aStatusUpdateDataExMatcherBuilder taskId(
                String taskId)
            {
                this.taskId = new String16FW(taskId);
                return this;
            }

            public A2aStatusUpdateDataExMatcherBuilder contextId(
                String contextId)
            {
                this.contextId = new String16FW(contextId);
                return this;
            }

            public A2aStatusUpdateDataExMatcherBuilder state(
                String state)
            {
                this.state = A2aTaskState.valueOf(state);
                return this;
            }

            public A2aStatusUpdateDataExMatcherBuilder messageId(
                String messageId)
            {
                this.messageId = new String16FW(messageId);
                return this;
            }

            public A2aStatusUpdateDataExMatcherBuilder deferred(
                int deferred)
            {
                this.deferred = deferred;
                return this;
            }

            public A2aDataExMatcherBuilder build()
            {
                return A2aDataExMatcherBuilder.this;
            }

            private boolean match(
                A2aDataExFW dataEx)
            {
                final A2aStatusUpdateDataExFW statusUpdate = dataEx.statusUpdate();
                return matchTaskId(statusUpdate) && matchContextId(statusUpdate) && matchState(statusUpdate) &&
                    matchMessageId(statusUpdate) && matchDeferred(statusUpdate);
            }

            private boolean matchMessageId(
                A2aStatusUpdateDataExFW statusUpdate)
            {
                return messageId == null || messageId.equals(statusUpdate.messageId());
            }

            private boolean matchTaskId(
                A2aStatusUpdateDataExFW statusUpdate)
            {
                return taskId == null || taskId.equals(statusUpdate.taskId());
            }

            private boolean matchContextId(
                A2aStatusUpdateDataExFW statusUpdate)
            {
                return contextId == null || contextId.equals(statusUpdate.contextId());
            }

            private boolean matchState(
                A2aStatusUpdateDataExFW statusUpdate)
            {
                return state == null || state == statusUpdate.state().get();
            }

            private boolean matchDeferred(
                A2aStatusUpdateDataExFW statusUpdate)
            {
                return deferred == null || deferred == statusUpdate.deferred();
            }
        }

        public final class A2aArtifactUpdateDataExMatcherBuilder
        {
            private String16FW taskId;
            private String16FW contextId;
            private String16FW artifactId;
            private A2aFlag append;
            private A2aFlag lastChunk;
            private Integer deferred;

            public A2aArtifactUpdateDataExMatcherBuilder taskId(
                String taskId)
            {
                this.taskId = new String16FW(taskId);
                return this;
            }

            public A2aArtifactUpdateDataExMatcherBuilder contextId(
                String contextId)
            {
                this.contextId = new String16FW(contextId);
                return this;
            }

            public A2aArtifactUpdateDataExMatcherBuilder artifactId(
                String artifactId)
            {
                this.artifactId = new String16FW(artifactId);
                return this;
            }

            public A2aArtifactUpdateDataExMatcherBuilder append(
                boolean append)
            {
                this.append = append ? A2aFlag.TRUE : A2aFlag.FALSE;
                return this;
            }

            public A2aArtifactUpdateDataExMatcherBuilder lastChunk(
                boolean lastChunk)
            {
                this.lastChunk = lastChunk ? A2aFlag.TRUE : A2aFlag.FALSE;
                return this;
            }

            public A2aArtifactUpdateDataExMatcherBuilder deferred(
                int deferred)
            {
                this.deferred = deferred;
                return this;
            }

            public A2aDataExMatcherBuilder build()
            {
                return A2aDataExMatcherBuilder.this;
            }

            private boolean match(
                A2aDataExFW dataEx)
            {
                final A2aArtifactUpdateDataExFW artifactUpdate = dataEx.artifactUpdate();
                return matchTaskId(artifactUpdate) && matchContextId(artifactUpdate) && matchArtifactId(artifactUpdate) &&
                    matchAppend(artifactUpdate) && matchLastChunk(artifactUpdate) && matchDeferred(artifactUpdate);
            }

            private boolean matchAppend(
                A2aArtifactUpdateDataExFW artifactUpdate)
            {
                return append == null || append == artifactUpdate.append().get();
            }

            private boolean matchLastChunk(
                A2aArtifactUpdateDataExFW artifactUpdate)
            {
                return lastChunk == null || lastChunk == artifactUpdate.lastChunk().get();
            }

            private boolean matchTaskId(
                A2aArtifactUpdateDataExFW artifactUpdate)
            {
                return taskId == null || taskId.equals(artifactUpdate.taskId());
            }

            private boolean matchContextId(
                A2aArtifactUpdateDataExFW artifactUpdate)
            {
                return contextId == null || contextId.equals(artifactUpdate.contextId());
            }

            private boolean matchArtifactId(
                A2aArtifactUpdateDataExFW artifactUpdate)
            {
                return artifactId == null || artifactId.equals(artifactUpdate.artifactId());
            }

            private boolean matchDeferred(
                A2aArtifactUpdateDataExFW artifactUpdate)
            {
                return deferred == null || deferred == artifactUpdate.deferred();
            }
        }
    }

    public static final class A2aResetExBuilder
    {
        private final MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[512]);
        private final A2aResetExFW.Builder resetExRW = new A2aResetExFW.Builder();

        private A2aResetExBuilder()
        {
            resetExRW.wrap(writeBuffer, 0, writeBuffer.capacity());
        }

        public A2aResetExBuilder typeId(
            int typeId)
        {
            resetExRW.typeId(typeId);
            return this;
        }

        public A2aBearerResetExBuilder bearer()
        {
            return new A2aBearerResetExBuilder();
        }

        public A2aErrorResetExBuilder error()
        {
            return new A2aErrorResetExBuilder();
        }

        public byte[] build()
        {
            final byte[] array = new byte[resetExRW.limit()];
            writeBuffer.getBytes(0, array);
            return array;
        }

        public final class A2aBearerResetExBuilder
        {
            private String realm;
            private String scopes;
            private A2aBearerError error;

            public A2aBearerResetExBuilder realm(
                String realm)
            {
                this.realm = realm;
                return this;
            }

            public A2aBearerResetExBuilder scopes(
                String scopes)
            {
                this.scopes = scopes;
                return this;
            }

            public A2aBearerResetExBuilder error(
                String error)
            {
                this.error = A2aBearerError.valueOf(error);
                return this;
            }

            public A2aResetExBuilder build()
            {
                resetExRW.bearer(b -> b.realm(realm).scopes(scopes).error(s -> s.set(error)));
                return A2aResetExBuilder.this;
            }
        }

        public final class A2aErrorResetExBuilder
        {
            private int code;
            private String message;

            public A2aErrorResetExBuilder code(
                int code)
            {
                this.code = code;
                return this;
            }

            public A2aErrorResetExBuilder message(
                String message)
            {
                this.message = message;
                return this;
            }

            public A2aResetExBuilder build()
            {
                resetExRW.error(b -> b.code(code).message(message));
                return A2aResetExBuilder.this;
            }
        }
    }

    public static final class A2aResetExMatcherBuilder
    {
        private final DirectBufferEx bufferRO = new UnsafeBufferEx();
        private final A2aResetExFW resetExRO = new A2aResetExFW();

        private Integer typeId;
        private Integer kind;
        private Predicate<A2aResetExFW> caseMatcher;

        public A2aResetExMatcherBuilder typeId(
            int typeId)
        {
            this.typeId = typeId;
            return this;
        }

        public A2aBearerResetExMatcherBuilder bearer()
        {
            this.kind = A2aResetExFW.KIND_BEARER;
            final A2aBearerResetExMatcherBuilder matcher = new A2aBearerResetExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public A2aErrorResetExMatcherBuilder error()
        {
            this.kind = A2aResetExFW.KIND_ERROR;
            final A2aErrorResetExMatcherBuilder matcher = new A2aErrorResetExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public BytesMatcher build()
        {
            return typeId != null || kind != null ? this::match : buf -> null;
        }

        private A2aResetExFW match(
            ByteBuffer byteBuf) throws Exception
        {
            if (!byteBuf.hasRemaining())
            {
                return null;
            }

            bufferRO.wrap(byteBuf);
            final A2aResetExFW resetEx = resetExRO.tryWrap(bufferRO, byteBuf.position(), byteBuf.capacity());

            if (resetEx != null &&
                matchTypeId(resetEx) &&
                matchKind(resetEx) &&
                matchCase(resetEx))
            {
                byteBuf.position(byteBuf.position() + resetEx.sizeof());
                return resetEx;
            }

            throw new Exception(resetEx != null ? resetEx.toString() : "null");
        }

        private boolean matchTypeId(
            A2aResetExFW resetEx)
        {
            return typeId == null || typeId == resetEx.typeId();
        }

        private boolean matchKind(
            A2aResetExFW resetEx)
        {
            return kind == null || kind == resetEx.kind();
        }

        private boolean matchCase(
            A2aResetExFW resetEx)
        {
            return caseMatcher == null || caseMatcher.test(resetEx);
        }

        public final class A2aBearerResetExMatcherBuilder
        {
            private String16FW realm;
            private String16FW scopes;
            private A2aBearerError error;

            public A2aBearerResetExMatcherBuilder realm(
                String realm)
            {
                this.realm = new String16FW(realm);
                return this;
            }

            public A2aBearerResetExMatcherBuilder scopes(
                String scopes)
            {
                this.scopes = new String16FW(scopes);
                return this;
            }

            public A2aBearerResetExMatcherBuilder error(
                String error)
            {
                this.error = A2aBearerError.valueOf(error);
                return this;
            }

            public A2aResetExMatcherBuilder build()
            {
                return A2aResetExMatcherBuilder.this;
            }

            private boolean match(
                A2aResetExFW resetEx)
            {
                final A2aBearerResetExFW bearer = resetEx.bearer();
                return matchRealm(bearer) && matchScopes(bearer) && matchError(bearer);
            }

            private boolean matchRealm(
                A2aBearerResetExFW bearer)
            {
                return realm == null || realm.equals(bearer.realm());
            }

            private boolean matchScopes(
                A2aBearerResetExFW bearer)
            {
                return scopes == null || scopes.equals(bearer.scopes());
            }

            private boolean matchError(
                A2aBearerResetExFW bearer)
            {
                return error == null || error == bearer.error().get();
            }
        }

        public final class A2aErrorResetExMatcherBuilder
        {
            private Integer code;
            private String16FW message;

            public A2aErrorResetExMatcherBuilder code(
                int code)
            {
                this.code = code;
                return this;
            }

            public A2aErrorResetExMatcherBuilder message(
                String message)
            {
                this.message = new String16FW(message);
                return this;
            }

            public A2aResetExMatcherBuilder build()
            {
                return A2aResetExMatcherBuilder.this;
            }

            private boolean match(
                A2aResetExFW resetEx)
            {
                final A2aErrorResetExFW error = resetEx.error();
                return matchCode(error) && matchMessage(error);
            }

            private boolean matchCode(
                A2aErrorResetExFW error)
            {
                return code == null || code == error.code();
            }

            private boolean matchMessage(
                A2aErrorResetExFW error)
            {
                return message == null || message.equals(error.message());
            }
        }
    }

    public static final class A2aAbortExBuilder
    {
        private final MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[256]);
        private final A2aAbortExFW.Builder abortExRW = new A2aAbortExFW.Builder();

        private A2aAbortExBuilder()
        {
            abortExRW.wrap(writeBuffer, 0, writeBuffer.capacity());
        }

        public A2aAbortExBuilder typeId(
            int typeId)
        {
            abortExRW.typeId(typeId);
            return this;
        }

        public A2aAbortExBuilder reason(
            String reason)
        {
            abortExRW.reason(reason);
            return this;
        }

        public byte[] build()
        {
            final A2aAbortExFW abortEx = abortExRW.build();
            final byte[] array = new byte[abortEx.sizeof()];
            writeBuffer.getBytes(abortEx.offset(), array);
            return array;
        }
    }

    public static final class A2aAbortExMatcherBuilder
    {
        private final DirectBufferEx bufferRO = new UnsafeBufferEx();
        private final A2aAbortExFW abortExRO = new A2aAbortExFW();

        private Integer typeId;
        private String16FW reason;

        public A2aAbortExMatcherBuilder typeId(
            int typeId)
        {
            this.typeId = typeId;
            return this;
        }

        public A2aAbortExMatcherBuilder reason(
            String reason)
        {
            this.reason = new String16FW(reason);
            return this;
        }

        public BytesMatcher build()
        {
            return typeId != null || reason != null ? this::match : buf -> null;
        }

        private A2aAbortExFW match(
            ByteBuffer byteBuf) throws Exception
        {
            if (!byteBuf.hasRemaining())
            {
                return null;
            }

            bufferRO.wrap(byteBuf);
            final A2aAbortExFW abortEx = abortExRO.tryWrap(bufferRO, byteBuf.position(), byteBuf.capacity());

            if (abortEx != null &&
                matchTypeId(abortEx) &&
                matchReason(abortEx))
            {
                byteBuf.position(byteBuf.position() + abortEx.sizeof());
                return abortEx;
            }

            throw new Exception(abortEx != null ? abortEx.toString() : "null");
        }

        private boolean matchTypeId(
            A2aAbortExFW abortEx)
        {
            return typeId == null || typeId == abortEx.typeId();
        }

        private boolean matchReason(
            A2aAbortExFW abortEx)
        {
            return reason == null || reason.equals(abortEx.reason());
        }
    }

    public static final class A2aEndExBuilder
    {
        private final MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[256]);
        private final A2aEndExFW.Builder endExRW = new A2aEndExFW.Builder();

        private A2aEndExBuilder()
        {
            endExRW.wrap(writeBuffer, 0, writeBuffer.capacity());
        }

        public A2aEndExBuilder typeId(
            int typeId)
        {
            endExRW.typeId(typeId);
            return this;
        }

        public A2aEndExBuilder outcome(
            String outcome)
        {
            final A2aOutcome resolved = A2aOutcome.valueOf(outcome);
            endExRW.outcome(o -> o.set(resolved));
            return this;
        }

        public byte[] build()
        {
            final A2aEndExFW endEx = endExRW.build();
            final byte[] array = new byte[endEx.sizeof()];
            writeBuffer.getBytes(endEx.offset(), array);
            return array;
        }
    }

    public static final class A2aEndExMatcherBuilder
    {
        private final DirectBufferEx bufferRO = new UnsafeBufferEx();
        private final A2aEndExFW endExRO = new A2aEndExFW();

        private Integer typeId;
        private A2aOutcome outcome;

        public A2aEndExMatcherBuilder typeId(
            int typeId)
        {
            this.typeId = typeId;
            return this;
        }

        public A2aEndExMatcherBuilder outcome(
            String outcome)
        {
            this.outcome = A2aOutcome.valueOf(outcome);
            return this;
        }

        public BytesMatcher build()
        {
            return typeId != null || outcome != null ? this::match : buf -> null;
        }

        private A2aEndExFW match(
            ByteBuffer byteBuf) throws Exception
        {
            if (!byteBuf.hasRemaining())
            {
                return null;
            }

            bufferRO.wrap(byteBuf);
            final A2aEndExFW endEx = endExRO.tryWrap(bufferRO, byteBuf.position(), byteBuf.capacity());

            if (endEx != null &&
                matchTypeId(endEx) &&
                matchOutcome(endEx))
            {
                byteBuf.position(byteBuf.position() + endEx.sizeof());
                return endEx;
            }

            throw new Exception(endEx != null ? endEx.toString() : "null");
        }

        private boolean matchTypeId(
            A2aEndExFW endEx)
        {
            return typeId == null || typeId == endEx.typeId();
        }

        private boolean matchOutcome(
            A2aEndExFW endEx)
        {
            return outcome == null || outcome == endEx.outcome().get();
        }
    }

    public static class Mapper extends FunctionMapperSpi.Reflective
    {
        public Mapper()
        {
            super(A2aFunctions.class);
        }

        @Override
        public String getPrefixName()
        {
            return "a2a";
        }
    }

    private A2aFunctions()
    {
        // utility
    }

    public static final class A2aChallengeExBuilder
    {
        private final MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[512]);
        private final A2aChallengeExFW.Builder exRW = new A2aChallengeExFW.Builder();

        private A2aChallengeExBuilder()
        {
            exRW.wrap(writeBuffer, 0, writeBuffer.capacity());
        }

        public A2aChallengeExBuilder typeId(
            int typeId)
        {
            exRW.typeId(typeId);
            return this;
        }

        public A2aRequestChallengeExBuilder request()
        {
            return new A2aRequestChallengeExBuilder();
        }

        public byte[] build()
        {
            final byte[] array = new byte[exRW.limit()];
            writeBuffer.getBytes(0, array);
            return array;
        }

        public final class A2aRequestChallengeExBuilder
        {
            private String id;
            private String url;

            public A2aRequestChallengeExBuilder id(
                String id)
            {
                this.id = id;
                return this;
            }

            public A2aRequestChallengeExBuilder url(
                String url)
            {
                this.url = url;
                return this;
            }

            public A2aChallengeExBuilder build()
            {
                exRW.request(b -> b.id(id).url(url));
                return A2aChallengeExBuilder.this;
            }
        }
    }

    public static final class A2aChallengeExMatcherBuilder
    {
        private final DirectBufferEx bufferRO = new UnsafeBufferEx();
        private final A2aChallengeExFW exRO = new A2aChallengeExFW();

        private Integer typeId;
        private Integer kind;
        private Predicate<A2aChallengeExFW> caseMatcher;

        public A2aChallengeExMatcherBuilder typeId(
            int typeId)
        {
            this.typeId = typeId;
            return this;
        }

        public A2aRequestChallengeExMatcherBuilder request()
        {
            this.kind = A2aChallengeExFW.KIND_REQUEST;
            final A2aRequestChallengeExMatcherBuilder matcher = new A2aRequestChallengeExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public BytesMatcher build()
        {
            return typeId != null || kind != null ? this::match : buf -> null;
        }

        private A2aChallengeExFW match(
            ByteBuffer byteBuf) throws Exception
        {
            if (!byteBuf.hasRemaining())
            {
                return null;
            }

            bufferRO.wrap(byteBuf);
            final A2aChallengeExFW ex = exRO.tryWrap(bufferRO, byteBuf.position(), byteBuf.capacity());

            if (ex != null &&
                (typeId == null || typeId == ex.typeId()) &&
                (kind == null || kind == ex.kind()) &&
                (caseMatcher == null || caseMatcher.test(ex)))
            {
                byteBuf.position(byteBuf.position() + ex.sizeof());
                return ex;
            }

            throw new Exception(ex != null ? ex.toString() : "null");
        }

        public final class A2aRequestChallengeExMatcherBuilder
        {
            private String16FW id;
            private String16FW url;

            public A2aRequestChallengeExMatcherBuilder id(
                String id)
            {
                this.id = new String16FW(id);
                return this;
            }

            public A2aRequestChallengeExMatcherBuilder url(
                String url)
            {
                this.url = new String16FW(url);
                return this;
            }

            public A2aChallengeExMatcherBuilder build()
            {
                return A2aChallengeExMatcherBuilder.this;
            }

            private boolean match(
                A2aChallengeExFW ex)
            {
                final A2aRequestChallengeExFW request = ex.request();
                return matchId(request) && matchUrl(request);
            }

            private boolean matchId(
                A2aRequestChallengeExFW request)
            {
                return id == null || id.equals(request.id());
            }

            private boolean matchUrl(
                A2aRequestChallengeExFW request)
            {
                return url == null || url.equals(request.url());
            }
        }
    }

    public static final class A2aFlushExBuilder
    {
        private final MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[512]);
        private final A2aFlushExFW.Builder exRW = new A2aFlushExFW.Builder();

        private A2aFlushExBuilder()
        {
            exRW.wrap(writeBuffer, 0, writeBuffer.capacity());
        }

        public A2aFlushExBuilder typeId(
            int typeId)
        {
            exRW.typeId(typeId);
            return this;
        }

        public A2aCallbackFlushExBuilder callback()
        {
            return new A2aCallbackFlushExBuilder();
        }

        public byte[] build()
        {
            final byte[] array = new byte[exRW.limit()];
            writeBuffer.getBytes(0, array);
            return array;
        }

        public final class A2aCallbackFlushExBuilder
        {
            private String url;

            public A2aCallbackFlushExBuilder url(
                String url)
            {
                this.url = url;
                return this;
            }

            public A2aFlushExBuilder build()
            {
                exRW.callback(b -> b.url(url));
                return A2aFlushExBuilder.this;
            }
        }
    }

    public static final class A2aFlushExMatcherBuilder
    {
        private final DirectBufferEx bufferRO = new UnsafeBufferEx();
        private final A2aFlushExFW exRO = new A2aFlushExFW();

        private Integer typeId;
        private Integer kind;
        private Predicate<A2aFlushExFW> caseMatcher;

        public A2aFlushExMatcherBuilder typeId(
            int typeId)
        {
            this.typeId = typeId;
            return this;
        }

        public A2aCallbackFlushExMatcherBuilder callback()
        {
            this.kind = A2aFlushExFW.KIND_CALLBACK;
            final A2aCallbackFlushExMatcherBuilder matcher = new A2aCallbackFlushExMatcherBuilder();
            this.caseMatcher = matcher::match;
            return matcher;
        }

        public BytesMatcher build()
        {
            return typeId != null || kind != null ? this::match : buf -> null;
        }

        private A2aFlushExFW match(
            ByteBuffer byteBuf) throws Exception
        {
            if (!byteBuf.hasRemaining())
            {
                return null;
            }

            bufferRO.wrap(byteBuf);
            final A2aFlushExFW ex = exRO.tryWrap(bufferRO, byteBuf.position(), byteBuf.capacity());

            if (ex != null &&
                (typeId == null || typeId == ex.typeId()) &&
                (kind == null || kind == ex.kind()) &&
                (caseMatcher == null || caseMatcher.test(ex)))
            {
                byteBuf.position(byteBuf.position() + ex.sizeof());
                return ex;
            }

            throw new Exception(ex != null ? ex.toString() : "null");
        }

        public final class A2aCallbackFlushExMatcherBuilder
        {
            private String16FW url;

            public A2aCallbackFlushExMatcherBuilder url(
                String url)
            {
                this.url = new String16FW(url);
                return this;
            }

            public A2aFlushExMatcherBuilder build()
            {
                return A2aFlushExMatcherBuilder.this;
            }

            private boolean match(
                A2aFlushExFW ex)
            {
                final A2aCallbackFlushExFW callback = ex.callback();
                return matchUrl(callback);
            }

            private boolean matchUrl(
                A2aCallbackFlushExFW callback)
            {
                return url == null || url.equals(callback.url());
            }
        }
    }
}
