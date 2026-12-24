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
package io.aklivity.zilla.specs.binding.a2a.kafka.streams;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.rules.RuleChain.outerRule;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;

import io.aklivity.k3po.runtime.junit.annotation.Specification;
import io.aklivity.k3po.runtime.junit.rules.K3poRule;

public class A2aIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/a2a/kafka/streams/a2a");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    @Rule
    public final TestRule chain = outerRule(k3po).around(timeout);

    @Test
    @Specification({
        "${app}/send.message/client",
        "${app}/send.message/server"})
    public void shouldSendMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.credentials/client",
        "${app}/send.message.credentials/server"})
    public void shouldSendMessageWithCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.not.authorized/client",
        "${app}/send.message.not.authorized/server"})
    public void shouldRejectSendMessageNotAuthorized() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/push.notification.missing.config.id/client",
        "${app}/push.notification.missing.config.id/server"})
    public void shouldRejectPushNotificationMissingConfigId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/list.push.notifications.rejected/client",
        "${app}/list.push.notifications.rejected/server"})
    public void shouldRejectListPushNotifications() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.reply.streamed/client",
        "${app}/send.message.reply.streamed/server"})
    public void shouldSendMessageReplyStreamed() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.reply.streamed.aborted/client",
        "${app}/send.message.reply.streamed.aborted/server"})
    public void shouldSendMessageReplyStreamedAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/get.task/client",
        "${app}/get.task/server"})
    public void shouldGetTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/get.task.error/client",
        "${app}/get.task.error/server"})
    public void shouldGetTaskError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/cancel.task/client",
        "${app}/cancel.task/server"})
    public void shouldCancelTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/list.tasks/client",
        "${app}/list.tasks/server"})
    public void shouldListTasks() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/get.task.push.notification.config/client",
        "${app}/get.task.push.notification.config/server"})
    public void shouldGetTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.extensions/client",
        "${app}/send.message.extensions/server"})
    public void shouldSendMessageExtensions() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.error/client",
        "${app}/send.message.error/server"})
    public void shouldSendMessageError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.write.abort.before.begin/client",
        "${app}/send.message.write.abort.before.begin/server"})
    public void shouldSendMessageWriteAbortBeforeBegin() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.request.100k/client",
        "${app}/send.message.request.100k/server"})
    public void shouldSendMessageRequest100k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.request.aborted/client",
        "${app}/send.message.request.aborted/server"})
    public void shouldSendMessageRequestAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.reply.repeated/client",
        "${app}/send.message.reply.repeated/server"})
    public void shouldSendMessageReplyRepeated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.streaming.message/client",
        "${app}/send.streaming.message/server"})
    public void shouldSendStreamingMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.streaming.message.error/client",
        "${app}/send.streaming.message.error/server"})
    public void shouldSendStreamingMessageError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.streaming.message.error.first/client",
        "${app}/send.streaming.message.error.first/server"})
    public void shouldSendStreamingMessageErrorFirst() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/subscribe.to.task/client",
        "${app}/subscribe.to.task/server"})
    public void shouldSubscribeToTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.streaming.message.event.large/client",
        "${app}/send.streaming.message.event.large/server"})
    public void shouldSendStreamingMessageEventLarge() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.streaming.message.head.small/client",
        "${app}/send.streaming.message.head.small/server"})
    public void shouldSendStreamingMessageHeadSmall() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.streaming.message.artifact.chunks/client",
        "${app}/send.streaming.message.artifact.chunks/server"})
    public void shouldSendStreamingMessageArtifactChunks() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/subscribe.to.task.cancelled/client",
        "${app}/subscribe.to.task.cancelled/server"})
    public void shouldCancelSubscribeToTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.streaming.message.cancelled/client",
        "${app}/send.streaming.message.cancelled/server"})
    public void shouldCancelSendStreamingMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/push.notification/client",
        "${app}/push.notification/server"})
    public void shouldPushNotification() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/push.notification.aborted/client",
        "${app}/push.notification.aborted/server"})
    public void shouldPushNotificationAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/push.notification.resume/client",
        "${app}/push.notification.resume/server"})
    public void shouldPushNotificationResume() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/push.notification.credentials/client",
        "${app}/push.notification.credentials/server"})
    public void shouldPushNotificationCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/push.notification.delete/client",
        "${app}/push.notification.delete/server"})
    public void shouldDeletePushNotification() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.inline.push/client",
        "${app}/send.message.inline.push/server"})
    public void shouldSendMessageInlinePush() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.inline.push.unregistered/client",
        "${app}/send.message.inline.push.unregistered/server"})
    public void shouldSendMessageInlinePushUnregistered() throws Exception
    {
        k3po.finish();
    }
}
