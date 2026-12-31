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
        "${app}/send.message.reply.to/client",
        "${app}/send.message.reply.to/server"})
    public void shouldSendMessageWithReplyTo() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/create.task.push.notification.config/client",
        "${app}/create.task.push.notification.config/server"})
    public void shouldCreateTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/delete.task.push.notification.config/client",
        "${app}/delete.task.push.notification.config/server"})
    public void shouldDeleteTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/push.not.supported/client",
        "${app}/push.not.supported/server"})
    public void shouldRejectPushWhenNotificationsTopicAbsent() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/notifications.consume.delivered.commit/client",
        "${app}/notifications.consume.delivered.commit/server"})
    public void shouldConsumeNotificationDeliveredCommit() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/notifications.no.registration.skip.commit.count/client",
        "${app}/notifications.no.registration.skip.commit.count/server"})
    public void shouldSkipNotificationWithoutRegistration() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/notifications.transient.no.commit.retry/client",
        "${app}/notifications.transient.no.commit.retry/server"})
    public void shouldRetryNotificationOnTransientFailure() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/notifications.transient.retries.exhausted.skip.commit.count/client",
        "${app}/notifications.transient.retries.exhausted.skip.commit.count/server"})
    public void shouldSkipNotificationWhenRetriesExhausted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/notifications.in.order.per.partition/client",
        "${app}/notifications.in.order.per.partition/server"})
    public void shouldDeliverNotificationsInOrderPerPartition() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/notifications.credentials.ignored.without.guard/client",
        "${app}/notifications.credentials.ignored.without.guard/server"})
    public void shouldIgnoreNotificationCredentialsWithoutNotificationsGuard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/notifications.stalled.partition.does.not.block.others/client",
        "${app}/notifications.stalled.partition.does.not.block.others/server"})
    public void shouldNotBlockOtherPartitionsWhenOneIsStalled() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/notifications.decoded.under.header.session/client",
        "${app}/notifications.decoded.under.header.session/server"})
    public void shouldDeliverNotificationUnderHeaderSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/requests.encoded.under.caller.session/client",
        "${app}/requests.encoded.under.caller.session/server"})
    public void shouldEncodeRequestsUnderCallerSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/replies.decoded.under.caller.session/client",
        "${app}/replies.decoded.under.caller.session/server"})
    public void shouldDecodeRepliesUnderCallerSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.streaming.message.replies.model/client",
        "${app}/send.streaming.message.replies.model/server"})
    public void shouldDecodeStreamingRepliesUnderCallerSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/replies.redacted.for.unentitled.session/client",
        "${app}/replies.redacted.for.unentitled.session/server"})
    public void shouldRedactRepliesForUnentitledSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/replies.guard.rejects.unauthorized/client",
        "${app}/replies.guard.rejects.unauthorized/server"})
    public void shouldRejectRepliesWhenGuardRejectsUnauthorized() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/transform.suspended.resumes/client",
        "${app}/transform.suspended.resumes/server"})
    public void shouldResumeSuspendedTransform() throws Exception
    {
        k3po.finish();
    }
}
