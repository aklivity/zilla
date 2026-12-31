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
package io.aklivity.zilla.specs.binding.kafka.a2a.streams;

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
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/kafka/a2a/streams/a2a");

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
        "${app}/send.message.credentials.reply.aborted/client",
        "${app}/send.message.credentials.reply.aborted/server"})
    public void shouldSendMessageWithCredentialsReplyAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.credentials.error/client",
        "${app}/send.message.credentials.error/server"})
    public void shouldSendMessageWithCredentialsError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.credentials.reply.too.large/client",
        "${app}/send.message.credentials.reply.too.large/server"})
    public void shouldSendMessageWithCredentialsReplyTooLarge() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.credentials.reset/client",
        "${app}/send.message.credentials.reset/server"})
    public void shouldSendMessageWithCredentialsReset() throws Exception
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
        "${app}/get.agent.card/client",
        "${app}/get.agent.card/server"})
    public void shouldGetAgentCard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/get.extended.agent.card/client",
        "${app}/get.extended.agent.card/server"})
    public void shouldGetExtendedAgentCard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/get.extended.agent.card.credentials/client",
        "${app}/get.extended.agent.card.credentials/server"})
    public void shouldGetExtendedAgentCardWithCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/get.extended.agent.card.error/client",
        "${app}/get.extended.agent.card.error/server"})
    public void shouldGetExtendedAgentCardError() throws Exception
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
        "${app}/send.message.reply.fragmented/client",
        "${app}/send.message.reply.fragmented/server"})
    public void shouldSendMessageReplyFragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.reply.aborted/client",
        "${app}/send.message.reply.aborted/server"})
    public void shouldSendMessageReplyAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.reply.aborted.mid.fragment/client",
        "${app}/send.message.reply.aborted.mid.fragment/server"})
    public void shouldSendMessageReplyAbortedMidFragment() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.reply.aborted.no.reason/client",
        "${app}/send.message.reply.aborted.no.reason/server"})
    public void shouldSendMessageReplyAbortedNoReason() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.reply.exact.capacity/client",
        "${app}/send.message.reply.exact.capacity/server"})
    public void shouldSendMessageReplyExactCapacity() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.reply.known.length/client",
        "${app}/send.message.reply.known.length/server"})
    public void shouldSendMessageReplyKnownLength() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.reply.known.length.aborted/client",
        "${app}/send.message.reply.known.length.aborted/server"})
    public void shouldSendMessageReplyKnownLengthAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.reply.too.large/client",
        "${app}/send.message.reply.too.large/server"})
    public void shouldSendMessageReplyTooLarge() throws Exception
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
        "${app}/send.streaming.message/client",
        "${app}/send.streaming.message/server"})
    public void shouldSendStreamingMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.streaming.message.reply.aborted/client",
        "${app}/send.streaming.message.reply.aborted/server"})
    public void shouldSendStreamingMessageReplyAborted() throws Exception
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
        "${app}/create.push.notification.config/client",
        "${app}/create.push.notification.config/server"})
    public void shouldCreatePushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/delete.push.notification.config/client",
        "${app}/delete.push.notification.config/server"})
    public void shouldDeletePushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.push/client",
        "${app}/send.message.push/server"})
    public void shouldSendMessageWithPush() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/push.notification.not.supported/client",
        "${app}/push.notification.not.supported/server"})
    public void shouldRefusePushNotificationNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/push.notification.unauthorized/client",
        "${app}/push.notification.unauthorized/server"})
    public void shouldRefusePushNotificationUnauthorized() throws Exception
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
        "${app}/push.notification.credentials/client",
        "${app}/push.notification.credentials/server"})
    public void shouldPushNotificationWithCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/push.notification.session/client",
        "${app}/push.notification.session/server"})
    public void shouldPushNotificationUnderSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/push.notification.model/client",
        "${app}/push.notification.model/server"})
    public void shouldPushNotificationWithNotificationsModel() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/push.notification.produce.failed/client",
        "${app}/push.notification.produce.failed/server"})
    public void shouldPushNotificationProduceFailed() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/push.notification.credentials.protect.refused/client",
        "${app}/push.notification.credentials.protect.refused/server"})
    public void shouldRefuseNotificationWhenCredentialsProtectRefused() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.requests.model/client",
        "${app}/send.message.requests.model/server"})
    public void shouldSendMessageWithRequestsModel() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.replies.model/client",
        "${app}/send.message.replies.model/server"})
    public void shouldSendMessageWithRepliesModel() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.streaming.message.replies.model/client",
        "${app}/send.streaming.message.replies.model/server"})
    public void shouldSendStreamingMessageWithRepliesModel() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.streaming.message.replies.rejected/client",
        "${app}/send.streaming.message.replies.rejected/server"})
    public void shouldSendStreamingMessageWithRepliesRejected() throws Exception
    {
        k3po.finish();
    }
}
