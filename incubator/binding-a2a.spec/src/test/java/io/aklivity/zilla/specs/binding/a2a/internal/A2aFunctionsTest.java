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
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.nio.ByteBuffer;

import org.junit.Test;

import io.aklivity.k3po.runtime.lang.el.BytesMatcher;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.specs.binding.a2a.internal.types.A2aFlag;
import io.aklivity.zilla.specs.binding.a2a.internal.types.A2aTaskState;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aAbortExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aBearerError;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aBeginExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aChallengeExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aDataExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aEndExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aFlushExFW;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aOutcome;
import io.aklivity.zilla.specs.binding.a2a.internal.types.stream.A2aResetExFW;

public class A2aFunctionsTest
{
    @Test
    public void shouldGetPrefixName()
    {
        assertNotNull(new A2aFunctions.Mapper().getPrefixName());
    }

    @Test
    public void shouldGenerateGetAgentCardBeginEx()
    {
        byte[] bytes = A2aFunctions.beginEx()
            .typeId(0)
            .getAgentCard()
                .agent("agent-1")
                .timeout(30000L)
                .build()
            .build();

        assertNotNull(bytes);

        A2aBeginExFW beginEx = new A2aBeginExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("agent-1", beginEx.getAgentCard().agent().asString());
        assertEquals(30000L, beginEx.getAgentCard().timeout());
    }

    @Test
    public void shouldMatchGetAgentCardBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .getAgentCard()
                .agent("agent-1")
                .timeout(30000L)
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .getAgentCard(b -> b.agent("agent-1").timeout(30000L))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchGetAgentCardBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .getAgentCard()
                .agent("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .getAgentCard(b -> b.agent("agent-1").timeout(30000L))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGenerateSendMessageBeginEx()
    {
        byte[] bytes = A2aFunctions.beginEx()
            .typeId(0)
            .sendMessage()
                .agent("agent-1")
                .extensions("extensions-1")
                .contentLength(7)
                .timeout(30000L)
                .build()
            .build();

        assertNotNull(bytes);

        A2aBeginExFW beginEx = new A2aBeginExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("agent-1", beginEx.sendMessage().agent().asString());
        assertEquals("extensions-1", beginEx.sendMessage().extensions().asString());
        assertEquals(7, beginEx.sendMessage().contentLength());
        assertEquals(30000L, beginEx.sendMessage().timeout());
    }

    @Test
    public void shouldMatchSendMessageBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .sendMessage()
                .agent("agent-1")
                .extensions("extensions-1")
                .contentLength(7)
                .timeout(30000L)
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .sendMessage(b -> b.agent("agent-1").extensions("extensions-1").contentLength(7).timeout(30000L))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchSendMessageBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .sendMessage()
                .agent("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .sendMessage(b -> b.agent("agent-1").extensions("extensions-1").contentLength(7).timeout(30000L))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGenerateSendStreamingMessageBeginEx()
    {
        byte[] bytes = A2aFunctions.beginEx()
            .typeId(0)
            .sendStreamingMessage()
                .agent("agent-1")
                .extensions("extensions-1")
                .contentLength(7)
                .timeout(30000L)
                .build()
            .build();

        assertNotNull(bytes);

        A2aBeginExFW beginEx = new A2aBeginExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("agent-1", beginEx.sendStreamingMessage().agent().asString());
        assertEquals("extensions-1", beginEx.sendStreamingMessage().extensions().asString());
        assertEquals(7, beginEx.sendStreamingMessage().contentLength());
        assertEquals(30000L, beginEx.sendStreamingMessage().timeout());
    }

    @Test
    public void shouldMatchSendStreamingMessageBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .sendStreamingMessage()
                .agent("agent-1")
                .extensions("extensions-1")
                .contentLength(7)
                .timeout(30000L)
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .sendStreamingMessage(b -> b.agent("agent-1").extensions("extensions-1").contentLength(7).timeout(30000L))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchSendStreamingMessageBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .sendStreamingMessage()
                .agent("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .sendStreamingMessage(b -> b.agent("agent-1").extensions("extensions-1").contentLength(7).timeout(30000L))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGenerateGetTaskBeginEx()
    {
        byte[] bytes = A2aFunctions.beginEx()
            .typeId(0)
            .getTask()
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(30)
                .timeout(30000L)
                .build()
            .build();

        assertNotNull(bytes);

        A2aBeginExFW beginEx = new A2aBeginExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("agent-1", beginEx.getTask().agent().asString());
        assertEquals("extensions-1", beginEx.getTask().extensions().asString());
        assertEquals("taskId-1", beginEx.getTask().taskId().asString());
        assertEquals(30, beginEx.getTask().contentLength());
        assertEquals(30000L, beginEx.getTask().timeout());
    }

    @Test
    public void shouldMatchGetTaskBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .getTask()
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(30)
                .timeout(30000L)
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .getTask(b -> b.agent("agent-1").extensions("extensions-1").taskId("taskId-1").contentLength(30).timeout(30000L))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchGetTaskBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .getTask()
                .agent("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .getTask(b -> b.agent("agent-1").extensions("extensions-1").taskId("taskId-1").contentLength(30).timeout(30000L))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGenerateListTasksBeginEx()
    {
        byte[] bytes = A2aFunctions.beginEx()
            .typeId(0)
            .listTasks()
                .agent("agent-1")
                .extensions("extensions-1")
                .contentLength(7)
                .timeout(30000L)
                .build()
            .build();

        assertNotNull(bytes);

        A2aBeginExFW beginEx = new A2aBeginExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("agent-1", beginEx.listTasks().agent().asString());
        assertEquals("extensions-1", beginEx.listTasks().extensions().asString());
        assertEquals(7, beginEx.listTasks().contentLength());
        assertEquals(30000L, beginEx.listTasks().timeout());
    }

    @Test
    public void shouldMatchListTasksBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .listTasks()
                .agent("agent-1")
                .extensions("extensions-1")
                .contentLength(7)
                .timeout(30000L)
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .listTasks(b -> b
                .agent("agent-1")
                .extensions("extensions-1")
                .contentLength(7)
                .timeout(30000L))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchListTasksBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .listTasks()
                .agent("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .listTasks(b -> b
                .agent("agent-1")
                .extensions("extensions-1")
                .contentLength(7)
                .timeout(30000L))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGenerateCancelTaskBeginEx()
    {
        byte[] bytes = A2aFunctions.beginEx()
            .typeId(0)
            .cancelTask()
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(30)
                .timeout(30000L)
                .build()
            .build();

        assertNotNull(bytes);

        A2aBeginExFW beginEx = new A2aBeginExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("agent-1", beginEx.cancelTask().agent().asString());
        assertEquals("extensions-1", beginEx.cancelTask().extensions().asString());
        assertEquals("taskId-1", beginEx.cancelTask().taskId().asString());
        assertEquals(30, beginEx.cancelTask().contentLength());
        assertEquals(30000L, beginEx.cancelTask().timeout());
    }

    @Test
    public void shouldMatchCancelTaskBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .cancelTask()
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(30)
                .timeout(30000L)
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .cancelTask(b -> b.agent("agent-1").extensions("extensions-1").taskId("taskId-1").contentLength(30).timeout(30000L))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchCancelTaskBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .cancelTask()
                .agent("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .cancelTask(b -> b.agent("agent-1").extensions("extensions-1").taskId("taskId-1").contentLength(30).timeout(30000L))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGeneratePushNotificationBeginEx()
    {
        byte[] bytes = A2aFunctions.beginEx()
            .typeId(0)
            .pushNotification()
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .configId("configId-1")
                .build()
            .build();

        assertNotNull(bytes);

        A2aBeginExFW beginEx = new A2aBeginExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals(A2aBeginExFW.KIND_PUSH_NOTIFICATION, beginEx.kind());
        assertEquals("configId-1", beginEx.pushNotification().configId().asString());
        assertEquals("agent-1", beginEx.pushNotification().agent().asString());
        assertEquals("extensions-1", beginEx.pushNotification().extensions().asString());
        assertEquals("taskId-1", beginEx.pushNotification().taskId().asString());
    }

    @Test
    public void shouldMatchPushNotificationBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .pushNotification()
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .configId("configId-1")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .pushNotification(b -> b.agent("agent-1").extensions("extensions-1").taskId("taskId-1").configId("configId-1"))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test
    public void shouldGeneratePushNotificationBeginExWithPushIdAndResume()
    {
        byte[] bytes = A2aFunctions.beginEx()
            .typeId(0)
            .pushNotification()
                .taskId("taskId-1")
                .pushId("pushId-1")
                .resume("resume-1")
                .build()
            .build();

        A2aBeginExFW beginEx = new A2aBeginExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("pushId-1", beginEx.pushNotification().pushId().asString());
        assertEquals("resume-1".length(), beginEx.pushNotification().resume().sizeof());
    }

    @Test
    public void shouldMatchPushNotificationBeginExWithPushIdAndResume() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .pushNotification()
                .pushId("pushId-1")
                .resume("resume-1")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .pushNotification(b -> b.taskId("taskId-1").pushId("pushId-1").resume(r -> r.set("resume-1".getBytes())))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchPushNotificationBeginExWithWrongResume() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .pushNotification()
                .resume("other")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .pushNotification(b -> b.taskId("taskId-1").resume(r -> r.set("resume-1".getBytes())))
            .build();

        matcher.match(byteBuf);
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchPushNotificationBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .pushNotification()
                .taskId("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .pushNotification(b -> b.agent("agent-1").taskId("taskId-1"))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGenerateListPushNotificationsBeginEx()
    {
        byte[] bytes = A2aFunctions.beginEx()
            .typeId(0)
            .listPushNotifications()
                .agent("agent-1")
                .build()
            .build();

        assertNotNull(bytes);

        A2aBeginExFW beginEx = new A2aBeginExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals(A2aBeginExFW.KIND_LIST_PUSH_NOTIFICATIONS, beginEx.kind());
        assertEquals("agent-1", beginEx.listPushNotifications().agent().asString());
    }

    @Test
    public void shouldMatchListPushNotificationsBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .listPushNotifications()
                .agent("agent-1")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .listPushNotifications(b -> b.agent("agent-1"))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchListPushNotificationsBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .listPushNotifications()
                .agent("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .listPushNotifications(b -> b.agent("agent-1"))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGenerateSubscribeToTaskBeginEx()
    {
        byte[] bytes = A2aFunctions.beginEx()
            .typeId(0)
            .subscribeToTask()
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(30)
                .timeout(30000L)
                .build()
            .build();

        assertNotNull(bytes);

        A2aBeginExFW beginEx = new A2aBeginExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("agent-1", beginEx.subscribeToTask().agent().asString());
        assertEquals("extensions-1", beginEx.subscribeToTask().extensions().asString());
        assertEquals("taskId-1", beginEx.subscribeToTask().taskId().asString());
        assertEquals(30, beginEx.subscribeToTask().contentLength());
        assertEquals(30000L, beginEx.subscribeToTask().timeout());
    }

    @Test
    public void shouldMatchSubscribeToTaskBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .subscribeToTask()
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(30)
                .timeout(30000L)
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .subscribeToTask(b -> b.agent("agent-1").extensions("extensions-1").taskId("taskId-1")
                .contentLength(30).timeout(30000L))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchSubscribeToTaskBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .subscribeToTask()
                .agent("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .subscribeToTask(b -> b.agent("agent-1").extensions("extensions-1").taskId("taskId-1")
                .contentLength(30).timeout(30000L))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGenerateCreateTaskPushNotificationConfigBeginEx()
    {
        byte[] bytes = A2aFunctions.beginEx()
            .typeId(0)
            .createTaskPushNotificationConfig()
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(7)
                .timeout(30000L)
                .build()
            .build();

        assertNotNull(bytes);

        A2aBeginExFW beginEx = new A2aBeginExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("agent-1", beginEx.createTaskPushNotificationConfig().agent().asString());
        assertEquals("extensions-1", beginEx.createTaskPushNotificationConfig().extensions().asString());
        assertEquals("taskId-1", beginEx.createTaskPushNotificationConfig().taskId().asString());
        assertEquals(7, beginEx.createTaskPushNotificationConfig().contentLength());
        assertEquals(30000L, beginEx.createTaskPushNotificationConfig().timeout());
    }

    @Test
    public void shouldMatchCreateTaskPushNotificationConfigBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .createTaskPushNotificationConfig()
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(7)
                .timeout(30000L)
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .createTaskPushNotificationConfig(b -> b
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(7)
                .timeout(30000L))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchCreateTaskPushNotificationConfigBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .createTaskPushNotificationConfig()
                .agent("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .createTaskPushNotificationConfig(b -> b
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(7)
                .timeout(30000L))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGenerateGetTaskPushNotificationConfigBeginEx()
    {
        byte[] bytes = A2aFunctions.beginEx()
            .typeId(0)
            .getTaskPushNotificationConfig()
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(30)
                .timeout(30000L)
                .build()
            .build();

        assertNotNull(bytes);

        A2aBeginExFW beginEx = new A2aBeginExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("agent-1", beginEx.getTaskPushNotificationConfig().agent().asString());
        assertEquals("extensions-1", beginEx.getTaskPushNotificationConfig().extensions().asString());
        assertEquals("taskId-1", beginEx.getTaskPushNotificationConfig().taskId().asString());
        assertEquals(30, beginEx.getTaskPushNotificationConfig().contentLength());
        assertEquals(30000L, beginEx.getTaskPushNotificationConfig().timeout());
    }

    @Test
    public void shouldMatchGetTaskPushNotificationConfigBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .getTaskPushNotificationConfig()
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(30)
                .timeout(30000L)
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .getTaskPushNotificationConfig(b -> b
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(30)
                .timeout(30000L))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchGetTaskPushNotificationConfigBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .getTaskPushNotificationConfig()
                .agent("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .getTaskPushNotificationConfig(b -> b
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(30)
                .timeout(30000L))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGenerateListTaskPushNotificationConfigsBeginEx()
    {
        byte[] bytes = A2aFunctions.beginEx()
            .typeId(0)
            .listTaskPushNotificationConfigs()
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(30)
                .timeout(30000L)
                .build()
            .build();

        assertNotNull(bytes);

        A2aBeginExFW beginEx = new A2aBeginExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("agent-1", beginEx.listTaskPushNotificationConfigs().agent().asString());
        assertEquals("extensions-1", beginEx.listTaskPushNotificationConfigs().extensions().asString());
        assertEquals("taskId-1", beginEx.listTaskPushNotificationConfigs().taskId().asString());
        assertEquals(30, beginEx.listTaskPushNotificationConfigs().contentLength());
        assertEquals(30000L, beginEx.listTaskPushNotificationConfigs().timeout());
    }

    @Test
    public void shouldMatchListTaskPushNotificationConfigsBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .listTaskPushNotificationConfigs()
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(30)
                .timeout(30000L)
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .listTaskPushNotificationConfigs(b -> b.agent("agent-1").extensions("extensions-1").taskId("taskId-1")
                .contentLength(30).timeout(30000L))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchListTaskPushNotificationConfigsBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .listTaskPushNotificationConfigs()
                .agent("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .listTaskPushNotificationConfigs(b -> b.agent("agent-1").extensions("extensions-1").taskId("taskId-1")
                .contentLength(30).timeout(30000L))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGenerateDeleteTaskPushNotificationConfigBeginEx()
    {
        byte[] bytes = A2aFunctions.beginEx()
            .typeId(0)
            .deleteTaskPushNotificationConfig()
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(30)
                .timeout(30000L)
                .build()
            .build();

        assertNotNull(bytes);

        A2aBeginExFW beginEx = new A2aBeginExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("agent-1", beginEx.deleteTaskPushNotificationConfig().agent().asString());
        assertEquals("extensions-1", beginEx.deleteTaskPushNotificationConfig().extensions().asString());
        assertEquals("taskId-1", beginEx.deleteTaskPushNotificationConfig().taskId().asString());
        assertEquals(30, beginEx.deleteTaskPushNotificationConfig().contentLength());
        assertEquals(30000L, beginEx.deleteTaskPushNotificationConfig().timeout());
    }

    @Test
    public void shouldMatchDeleteTaskPushNotificationConfigBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .deleteTaskPushNotificationConfig()
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(30)
                .timeout(30000L)
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .deleteTaskPushNotificationConfig(b -> b
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(30)
                .timeout(30000L))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchDeleteTaskPushNotificationConfigBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .deleteTaskPushNotificationConfig()
                .agent("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .deleteTaskPushNotificationConfig(b -> b
                .agent("agent-1")
                .extensions("extensions-1")
                .taskId("taskId-1")
                .contentLength(30)
                .timeout(30000L))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGenerateGetExtendedAgentCardBeginEx()
    {
        byte[] bytes = A2aFunctions.beginEx()
            .typeId(0)
            .getExtendedAgentCard()
                .agent("agent-1")
                .extensions("extensions-1")
                .timeout(30000L)
                .build()
            .build();

        assertNotNull(bytes);

        A2aBeginExFW beginEx = new A2aBeginExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("agent-1", beginEx.getExtendedAgentCard().agent().asString());
        assertEquals("extensions-1", beginEx.getExtendedAgentCard().extensions().asString());
        assertEquals(30000L, beginEx.getExtendedAgentCard().timeout());
    }

    @Test
    public void shouldMatchGetExtendedAgentCardBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .getExtendedAgentCard()
                .agent("agent-1")
                .extensions("extensions-1")
                .timeout(30000L)
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .getExtendedAgentCard(b -> b.agent("agent-1").extensions("extensions-1").timeout(30000L))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchGetExtendedAgentCardBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .getExtendedAgentCard()
                .agent("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .getExtendedAgentCard(b -> b.agent("agent-1").extensions("extensions-1").timeout(30000L))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldMatchAnyBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx().build();

        assertNotNull(matcher);
        assertNull(matcher.match(ByteBuffer.allocate(0)));
    }

    @Test
    public void shouldMatchEmptyBeginEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(0);

        assertNull(matcher.match(byteBuf));
    }

    @Test
    public void shouldGenerateTaskDataEx()
    {
        byte[] bytes = A2aFunctions.dataEx()
            .typeId(0)
            .task()
                .taskId("taskId-1")
                .contextId("contextId-1")
                .state("WORKING")
                .build()
            .build();

        assertNotNull(bytes);

        A2aDataExFW dataEx = new A2aDataExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("taskId-1", dataEx.task().taskId().asString());
        assertEquals("contextId-1", dataEx.task().contextId().asString());
        assertEquals(A2aTaskState.WORKING, dataEx.task().state().get());
    }

    @Test
    public void shouldMatchTaskDataEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .task()
                .taskId("taskId-1")
                .contextId("contextId-1")
                .state("WORKING")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aDataExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .task(b -> b.taskId("taskId-1").contextId("contextId-1").state(s -> s.set(A2aTaskState.WORKING)))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchTaskDataEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .task()
                .taskId("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aDataExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .task(b -> b.taskId("taskId-1").contextId("contextId-1").state(s -> s.set(A2aTaskState.WORKING)))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGenerateMessageDataEx()
    {
        byte[] bytes = A2aFunctions.dataEx()
            .typeId(0)
            .message()
                .taskId("taskId-1")
                .contextId("contextId-1")
                .build()
            .build();

        assertNotNull(bytes);

        A2aDataExFW dataEx = new A2aDataExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("taskId-1", dataEx.message().taskId().asString());
        assertEquals("contextId-1", dataEx.message().contextId().asString());
    }

    @Test
    public void shouldMatchMessageDataEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .message()
                .taskId("taskId-1")
                .contextId("contextId-1")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aDataExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .message(b -> b.taskId("taskId-1").contextId("contextId-1"))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchMessageDataEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .message()
                .taskId("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aDataExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .message(b -> b.taskId("taskId-1").contextId("contextId-1"))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGeneratePushOfferDataEx()
    {
        byte[] bytes = A2aFunctions.dataEx()
            .typeId(0)
            .pushOffer()
                .pushId("push-1")
                .agent("weather")
                .taskId("taskId-1")
                .resume("replyTo|corr-1|cfg-1")
                .build()
            .build();

        assertNotNull(bytes);

        A2aDataExFW dataEx = new A2aDataExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("push-1", dataEx.pushOffer().pushId().asString());
        assertEquals("weather", dataEx.pushOffer().agent().asString());
        assertEquals("taskId-1", dataEx.pushOffer().taskId().asString());
        assertEquals("replyTo|corr-1|cfg-1".length(), dataEx.pushOffer().resume().sizeof());
    }

    @Test
    public void shouldMatchPushOfferDataEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .pushOffer()
                .pushId("push-1")
                .agent("weather")
                .taskId("taskId-1")
                .resume("replyTo|corr-1|cfg-1")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aDataExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .pushOffer(b -> b.pushId("push-1").agent("weather").taskId("taskId-1")
                .resume(r -> r.set("replyTo|corr-1|cfg-1".getBytes(UTF_8))))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchPushOfferDataEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .pushOffer()
                .pushId("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aDataExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .pushOffer(b -> b.pushId("push-1").agent("weather").taskId("taskId-1")
                .resume(r -> r.set("replyTo|corr-1|cfg-1".getBytes(UTF_8))))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGenerateStatusUpdateDataEx()
    {
        byte[] bytes = A2aFunctions.dataEx()
            .typeId(0)
            .statusUpdate()
                .taskId("taskId-1")
                .contextId("contextId-1")
                .state("WORKING")
                .build()
            .build();

        assertNotNull(bytes);

        A2aDataExFW dataEx = new A2aDataExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("taskId-1", dataEx.statusUpdate().taskId().asString());
        assertEquals("contextId-1", dataEx.statusUpdate().contextId().asString());
        assertEquals(A2aTaskState.WORKING, dataEx.statusUpdate().state().get());
    }

    @Test
    public void shouldMatchStatusUpdateDataEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .statusUpdate()
                .taskId("taskId-1")
                .contextId("contextId-1")
                .state("WORKING")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aDataExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .statusUpdate(b -> b.taskId("taskId-1").contextId("contextId-1").state(s -> s.set(A2aTaskState.WORKING)))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchStatusUpdateDataEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .statusUpdate()
                .taskId("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aDataExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .statusUpdate(b -> b.taskId("taskId-1").contextId("contextId-1").state(s -> s.set(A2aTaskState.WORKING)))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGenerateMessageIdDataEx()
    {
        byte[] task = A2aFunctions.dataEx().typeId(0).task().taskId("t-1").messageId("m-1").build().build();
        byte[] message = A2aFunctions.dataEx().typeId(0).message().taskId("t-1").messageId("m-2").build().build();
        byte[] status = A2aFunctions.dataEx().typeId(0).statusUpdate().taskId("t-1").messageId("m-3").build().build();

        assertEquals("m-1", new A2aDataExFW().wrap(new UnsafeBufferEx(task), 0, task.length).task().messageId().asString());
        assertEquals("m-2", new A2aDataExFW().wrap(new UnsafeBufferEx(message), 0, message.length)
            .message().messageId().asString());
        assertEquals("m-3", new A2aDataExFW().wrap(new UnsafeBufferEx(status), 0, status.length)
            .statusUpdate().messageId().asString());
    }

    @Test
    public void shouldMatchMessageIdDataEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchDataEx().typeId(0).message().messageId("m-2").build().build();
        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aDataExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .message(b -> b.taskId("t-1").messageId("m-2"))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchMessageIdDataEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchDataEx().typeId(0).task().messageId("m-1").build().build();
        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aDataExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .task(b -> b.taskId("t-1").messageId("m-other"))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGenerateAndMatchArtifactFlagsDataEx() throws Exception
    {
        byte[] bytes = A2aFunctions.dataEx()
            .typeId(0)
            .artifactUpdate()
                .taskId("t-1")
                .append(true)
                .lastChunk(false)
                .build()
            .build();

        A2aDataExFW dataEx = new A2aDataExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals(A2aFlag.TRUE, dataEx.artifactUpdate().append().get());
        assertEquals(A2aFlag.FALSE, dataEx.artifactUpdate().lastChunk().get());

        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .artifactUpdate()
                .append(true)
                .lastChunk(false)
                .build()
            .build();

        assertNotNull(matcher.match(ByteBuffer.wrap(bytes)));
    }

    @Test
    public void shouldGenerateArtifactUpdateDataEx()
    {
        byte[] bytes = A2aFunctions.dataEx()
            .typeId(0)
            .artifactUpdate()
                .taskId("taskId-1")
                .contextId("contextId-1")
                .artifactId("artifactId-1")
                .build()
            .build();

        assertNotNull(bytes);

        A2aDataExFW dataEx = new A2aDataExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("taskId-1", dataEx.artifactUpdate().taskId().asString());
        assertEquals("contextId-1", dataEx.artifactUpdate().contextId().asString());
        assertEquals("artifactId-1", dataEx.artifactUpdate().artifactId().asString());
    }

    @Test
    public void shouldMatchArtifactUpdateDataEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .artifactUpdate()
                .taskId("taskId-1")
                .contextId("contextId-1")
                .artifactId("artifactId-1")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aDataExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .artifactUpdate(b -> b.taskId("taskId-1").contextId("contextId-1").artifactId("artifactId-1"))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchArtifactUpdateDataEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .artifactUpdate()
                .taskId("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aDataExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .artifactUpdate(b -> b.taskId("taskId-1").contextId("contextId-1").artifactId("artifactId-1"))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGenerateAndMatchDeferredTaskDataEx() throws Exception
    {
        byte[] bytes = A2aFunctions.dataEx()
            .typeId(0)
            .task()
                .taskId("t-1")
                .state("WORKING")
                .deferred(7)
                .build()
            .build();

        A2aDataExFW dataEx = new A2aDataExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals(7, dataEx.task().deferred());

        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .task()
                .deferred(7)
                .build()
            .build();

        assertNotNull(matcher.match(ByteBuffer.wrap(bytes)));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchDeferredTaskDataEx() throws Exception
    {
        byte[] bytes = A2aFunctions.dataEx()
            .typeId(0)
            .task()
                .taskId("t-1")
                .state("WORKING")
                .deferred(7)
                .build()
            .build();

        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .task()
                .deferred(8)
                .build()
            .build();

        matcher.match(ByteBuffer.wrap(bytes));
    }

    @Test
    public void shouldGenerateAndMatchDeferredMessageDataEx() throws Exception
    {
        byte[] bytes = A2aFunctions.dataEx()
            .typeId(0)
            .message()
                .taskId("t-1")
                .deferred(7)
                .build()
            .build();

        A2aDataExFW dataEx = new A2aDataExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals(7, dataEx.message().deferred());

        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .message()
                .deferred(7)
                .build()
            .build();

        assertNotNull(matcher.match(ByteBuffer.wrap(bytes)));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchDeferredMessageDataEx() throws Exception
    {
        byte[] bytes = A2aFunctions.dataEx()
            .typeId(0)
            .message()
                .taskId("t-1")
                .deferred(7)
                .build()
            .build();

        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .message()
                .deferred(8)
                .build()
            .build();

        matcher.match(ByteBuffer.wrap(bytes));
    }

    @Test
    public void shouldGenerateAndMatchDeferredStatusUpdateDataEx() throws Exception
    {
        byte[] bytes = A2aFunctions.dataEx()
            .typeId(0)
            .statusUpdate()
                .taskId("t-1")
                .state("WORKING")
                .deferred(7)
                .build()
            .build();

        A2aDataExFW dataEx = new A2aDataExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals(7, dataEx.statusUpdate().deferred());

        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .statusUpdate()
                .deferred(7)
                .build()
            .build();

        assertNotNull(matcher.match(ByteBuffer.wrap(bytes)));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchDeferredStatusUpdateDataEx() throws Exception
    {
        byte[] bytes = A2aFunctions.dataEx()
            .typeId(0)
            .statusUpdate()
                .taskId("t-1")
                .state("WORKING")
                .deferred(7)
                .build()
            .build();

        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .statusUpdate()
                .deferred(8)
                .build()
            .build();

        matcher.match(ByteBuffer.wrap(bytes));
    }

    @Test
    public void shouldGenerateAndMatchDeferredArtifactUpdateDataEx() throws Exception
    {
        byte[] bytes = A2aFunctions.dataEx()
            .typeId(0)
            .artifactUpdate()
                .taskId("t-1")
                .deferred(7)
                .build()
            .build();

        A2aDataExFW dataEx = new A2aDataExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals(7, dataEx.artifactUpdate().deferred());

        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .artifactUpdate()
                .deferred(7)
                .build()
            .build();

        assertNotNull(matcher.match(ByteBuffer.wrap(bytes)));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchDeferredArtifactUpdateDataEx() throws Exception
    {
        byte[] bytes = A2aFunctions.dataEx()
            .typeId(0)
            .artifactUpdate()
                .taskId("t-1")
                .deferred(7)
                .build()
            .build();

        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .artifactUpdate()
                .deferred(8)
                .build()
            .build();

        matcher.match(ByteBuffer.wrap(bytes));
    }

    @Test
    public void shouldMatchAnyDataEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchDataEx().build();

        assertNotNull(matcher);
        assertNull(matcher.match(ByteBuffer.allocate(0)));
    }

    @Test
    public void shouldMatchEmptyDataEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchDataEx()
            .typeId(0)
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(0);

        assertNull(matcher.match(byteBuf));
    }

    @Test
    public void shouldGenerateSendMessageBeginExWithAuthorizationCallback()
    {
        byte[] bytes = A2aFunctions.beginEx()
            .typeId(0)
            .sendMessage()
                .agent("agent-1")
                .authorizationCallback("https://gateway.example.com/agents/auth/callback")
                .build()
            .build();

        A2aBeginExFW beginEx = new A2aBeginExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("https://gateway.example.com/agents/auth/callback",
            beginEx.sendMessage().authorizationCallback().asString());
    }

    @Test
    public void shouldMatchSendMessageBeginExWithAuthorizationCallback() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .sendMessage()
                .authorizationCallback("https://gateway.example.com/agents/auth/callback")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .sendMessage(b -> b.authorizationCallback("https://gateway.example.com/agents/auth/callback"))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test
    public void shouldGenerateSendStreamingMessageBeginExWithAuthorizationCallback()
    {
        byte[] bytes = A2aFunctions.beginEx()
            .typeId(0)
            .sendStreamingMessage()
                .agent("agent-1")
                .authorizationCallback("https://gateway.example.com/agents/auth/callback")
                .build()
            .build();

        A2aBeginExFW beginEx = new A2aBeginExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("https://gateway.example.com/agents/auth/callback",
            beginEx.sendStreamingMessage().authorizationCallback().asString());
    }

    @Test
    public void shouldMatchSendStreamingMessageBeginExWithAuthorizationCallback() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .sendStreamingMessage()
                .authorizationCallback("https://gateway.example.com/agents/auth/callback")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .sendStreamingMessage(b -> b.authorizationCallback("https://gateway.example.com/agents/auth/callback"))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test
    public void shouldGenerateRequestChallengeEx()
    {
        byte[] bytes = A2aFunctions.challengeEx()
            .typeId(0)
            .request()
                .id("request-1")
                .url("https://server.example.com/authorize?state=abc")
                .build()
            .build();

        A2aChallengeExFW challengeEx = new A2aChallengeExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("request-1", challengeEx.request().id().asString());
        assertEquals("https://server.example.com/authorize?state=abc", challengeEx.request().url().asString());
    }

    @Test
    public void shouldMatchRequestChallengeEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchChallengeEx()
            .typeId(0)
            .request()
                .id("request-1")
                .url("https://server.example.com/authorize?state=abc")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aChallengeExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .request(b -> b.id("request-1").url("https://server.example.com/authorize?state=abc"))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchRequestChallengeExWithDifferentId() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchChallengeEx()
            .typeId(0)
            .request()
                .id("request-2")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aChallengeExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .request(b -> b.id("request-1").url("https://server.example.com/authorize"))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGenerateCallbackFlushEx()
    {
        byte[] bytes = A2aFunctions.flushEx()
            .typeId(0)
            .callback()
                .url("https://gateway.example.com/agents/auth/callback?code=abc")
                .build()
            .build();

        A2aFlushExFW flushEx = new A2aFlushExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("https://gateway.example.com/agents/auth/callback?code=abc", flushEx.callback().url().asString());
    }

    @Test
    public void shouldMatchCallbackFlushEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchFlushEx()
            .typeId(0)
            .callback()
                .url("https://gateway.example.com/agents/auth/callback?code=abc")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aFlushExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .callback(b -> b.url("https://gateway.example.com/agents/auth/callback?code=abc"))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test
    public void shouldGenerateBearerResetEx()
    {
        byte[] bytes = A2aFunctions.resetEx()
            .typeId(0)
            .bearer()
                .realm("realm-1")
                .scopes("scopes-1")
                .error("INVALID_TOKEN")
                .build()
            .build();

        assertNotNull(bytes);

        A2aResetExFW resetEx = new A2aResetExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("realm-1", resetEx.bearer().realm().asString());
        assertEquals("scopes-1", resetEx.bearer().scopes().asString());
        assertEquals(A2aBearerError.INVALID_TOKEN, resetEx.bearer().error().get());
    }

    @Test
    public void shouldMatchBearerResetEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchResetEx()
            .typeId(0)
            .bearer()
                .realm("realm-1")
                .scopes("scopes-1")
                .error("INVALID_TOKEN")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aResetExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .bearer(b -> b.realm("realm-1").scopes("scopes-1").error(s -> s.set(A2aBearerError.INVALID_TOKEN)))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchBearerResetEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchResetEx()
            .typeId(0)
            .bearer()
                .realm("wrong")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aResetExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .bearer(b -> b.realm("realm-1").scopes("scopes-1").error(s -> s.set(A2aBearerError.INVALID_TOKEN)))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldGenerateErrorResetEx()
    {
        byte[] bytes = A2aFunctions.resetEx()
            .typeId(0)
            .error()
                .code(7)
                .message("message-1")
                .build()
            .build();

        assertNotNull(bytes);

        A2aResetExFW resetEx = new A2aResetExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals(7, resetEx.error().code());
        assertEquals("message-1", resetEx.error().message().asString());
    }

    @Test
    public void shouldMatchErrorResetEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchResetEx()
            .typeId(0)
            .error()
                .code(7)
                .message("message-1")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aResetExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .error(b -> b.code(7).message("message-1"))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchErrorResetEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchResetEx()
            .typeId(0)
            .error()
                .code(8)
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aResetExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .error(b -> b.code(7).message("message-1"))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldMatchAnyResetEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchResetEx().build();

        assertNotNull(matcher);
        assertNull(matcher.match(ByteBuffer.allocate(0)));
    }

    @Test
    public void shouldMatchEmptyResetEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchResetEx()
            .typeId(0)
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(0);

        assertNull(matcher.match(byteBuf));
    }

    @Test
    public void shouldGenerateAbortEx()
    {
        byte[] bytes = A2aFunctions.abortEx()
            .typeId(0)
            .reason("reason-1")
            .build();

        A2aAbortExFW abortEx = new A2aAbortExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("reason-1", abortEx.reason().asString());
    }

    @Test
    public void shouldMatchAbortEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchAbortEx()
            .typeId(0)
            .reason("reason-1")
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aAbortExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .reason("reason-1")
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchAbortEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchAbortEx()
            .typeId(0)
            .reason("wrong")
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aAbortExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .reason("reason-1")
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldMatchAnyAbortEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchAbortEx().build();

        assertNotNull(matcher);
        assertNull(matcher.match(ByteBuffer.allocate(0)));
    }

    @Test
    public void shouldGenerateEndEx()
    {
        byte[] bytes = A2aFunctions.endEx()
            .typeId(0)
            .outcome("ERROR")
            .build();

        A2aEndExFW endEx = new A2aEndExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals(A2aOutcome.ERROR, endEx.outcome().get());
    }

    @Test
    public void shouldMatchEndEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchEndEx()
            .typeId(0)
            .outcome("ERROR")
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aEndExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .outcome(o -> o.set(A2aOutcome.ERROR))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchEndEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchEndEx()
            .typeId(0)
            .outcome("OK")
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(256);

        new A2aEndExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .outcome(o -> o.set(A2aOutcome.ERROR))
            .build();

        matcher.match(byteBuf);
    }

    @Test
    public void shouldMatchAnyEndEx() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchEndEx().build();

        assertNotNull(matcher);
        assertNull(matcher.match(ByteBuffer.allocate(0)));
    }

    @Test
    public void shouldGenerateSendMessageBeginExWithConfigIdPushIdAndResume()
    {
        byte[] bytes = A2aFunctions.beginEx()
            .typeId(0)
            .sendMessage()
                .agent("agent-1")
                .configId("configId-1")
                .pushId("pushId-1")
                .resume("resume-1")
                .build()
            .build();

        A2aBeginExFW beginEx = new A2aBeginExFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
        assertEquals("configId-1", beginEx.sendMessage().configId().asString());
        assertEquals("pushId-1", beginEx.sendMessage().pushId().asString());
        assertEquals("resume-1".length(), beginEx.sendMessage().resume().sizeof());
    }

    @Test
    public void shouldMatchSendStreamingMessageBeginExWithConfigIdPushIdAndResume() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .sendStreamingMessage()
                .configId("configId-1")
                .pushId("pushId-1")
                .resume("resume-1")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .sendStreamingMessage(b -> b.configId("configId-1").pushId("pushId-1").resume(r -> r.set("resume-1".getBytes())))
            .build();

        assertNotNull(matcher.match(byteBuf));
    }

    @Test(expected = Exception.class)
    public void shouldNotMatchSendMessageBeginExWithWrongConfigId() throws Exception
    {
        BytesMatcher matcher = A2aFunctions.matchBeginEx()
            .typeId(0)
            .sendMessage()
                .configId("other")
                .build()
            .build();

        ByteBuffer byteBuf = ByteBuffer.allocate(512);

        new A2aBeginExFW.Builder()
            .wrap(new UnsafeBufferEx(byteBuf), 0, byteBuf.capacity())
            .typeId(0)
            .sendMessage(b -> b.configId("configId-1").resume(r -> r.set(new byte[0])))
            .build();

        matcher.match(byteBuf);
    }
}
