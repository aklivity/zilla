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

public class KafkaIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("kafka", "io/aklivity/zilla/specs/binding/a2a/kafka/streams/kafka");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    @Rule
    public final TestRule chain = outerRule(k3po).around(timeout);

    @Test
    @Specification({
        "${kafka}/send.message/client",
        "${kafka}/send.message/server"})
    public void shouldSendMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.credentials/client",
        "${kafka}/send.message.credentials/server"})
    public void shouldSendMessageWithCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.reply.streamed/client",
        "${kafka}/send.message.reply.streamed/server"})
    public void shouldSendMessageReplyStreamed() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.reply.streamed.aborted/client",
        "${kafka}/send.message.reply.streamed.aborted/server"})
    public void shouldSendMessageReplyStreamedAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/get.task/client",
        "${kafka}/get.task/server"})
    public void shouldGetTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/get.task.error/client",
        "${kafka}/get.task.error/server"})
    public void shouldGetTaskError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/cancel.task/client",
        "${kafka}/cancel.task/server"})
    public void shouldCancelTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/list.tasks/client",
        "${kafka}/list.tasks/server"})
    public void shouldListTasks() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/get.agent.card/client",
        "${kafka}/get.agent.card/server"})
    public void shouldGetAgentCard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/get.extended.agent.card/client",
        "${kafka}/get.extended.agent.card/server"})
    public void shouldGetExtendedAgentCard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/get.extended.agent.card.credentials/client",
        "${kafka}/get.extended.agent.card.credentials/server"})
    public void shouldGetExtendedAgentCardWithCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/get.extended.agent.card.error/client",
        "${kafka}/get.extended.agent.card.error/server"})
    public void shouldGetExtendedAgentCardError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.extensions/client",
        "${kafka}/send.message.extensions/server"})
    public void shouldSendMessageExtensions() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.error/client",
        "${kafka}/send.message.error/server"})
    public void shouldSendMessageError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.write.abort.before.begin/client",
        "${kafka}/send.message.write.abort.before.begin/server"})
    public void shouldSendMessageWriteAbortBeforeBegin() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.request.100k/client",
        "${kafka}/send.message.request.100k/server"})
    public void shouldSendMessageRequest100k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.request.aborted/client",
        "${kafka}/send.message.request.aborted/server"})
    public void shouldSendMessageRequestAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.reply.repeated/client",
        "${kafka}/send.message.reply.repeated/server"})
    public void shouldSendMessageReplyRepeated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.streaming.message/client",
        "${kafka}/send.streaming.message/server"})
    public void shouldSendStreamingMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.streaming.message.error/client",
        "${kafka}/send.streaming.message.error/server"})
    public void shouldSendStreamingMessageError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.streaming.message.error.first/client",
        "${kafka}/send.streaming.message.error.first/server"})
    public void shouldSendStreamingMessageErrorFirst() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/subscribe.to.task/client",
        "${kafka}/subscribe.to.task/server"})
    public void shouldSubscribeToTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.streaming.message.event.large/client",
        "${kafka}/send.streaming.message.event.large/server"})
    public void shouldSendStreamingMessageEventLarge() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.streaming.message.head.small/client",
        "${kafka}/send.streaming.message.head.small/server"})
    public void shouldSendStreamingMessageHeadSmall() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.streaming.message.artifact.chunks/client",
        "${kafka}/send.streaming.message.artifact.chunks/server"})
    public void shouldSendStreamingMessageArtifactChunks() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/subscribe.to.task.cancelled/client",
        "${kafka}/subscribe.to.task.cancelled/server"})
    public void shouldCancelSubscribeToTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.streaming.message.cancelled/client",
        "${kafka}/send.streaming.message.cancelled/server"})
    public void shouldCancelSendStreamingMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.reply.to/client",
        "${kafka}/send.message.reply.to/server"})
    public void shouldSendMessageWithReplyTo() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/create.task.push.notification.config/client",
        "${kafka}/create.task.push.notification.config/server"})
    public void shouldCreateTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/delete.task.push.notification.config/client",
        "${kafka}/delete.task.push.notification.config/server"})
    public void shouldDeleteTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/notifications.consume.delivered.commit/client",
        "${kafka}/notifications.consume.delivered.commit/server"})
    public void shouldConsumeNotificationDeliveredCommit() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/notifications.no.registration.skip.commit.count/client",
        "${kafka}/notifications.no.registration.skip.commit.count/server"})
    public void shouldSkipNotificationWithoutRegistration() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/notifications.transient.no.commit.retry/client",
        "${kafka}/notifications.transient.no.commit.retry/server"})
    public void shouldRetryNotificationOnTransientFailure() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/notifications.transient.retries.exhausted.skip.commit.count/client",
        "${kafka}/notifications.transient.retries.exhausted.skip.commit.count/server"})
    public void shouldSkipNotificationWhenRetriesExhausted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/notifications.oversized.skip/client",
        "${kafka}/notifications.oversized.skip/server"})
    public void shouldSkipNotificationWhenOversized() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/notifications.reply.to.unresolved.skip/client",
        "${kafka}/notifications.reply.to.unresolved.skip/server"})
    public void shouldSkipNotificationWhenReplyToUnresolved() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/notifications.session.not.derivable.skip/client",
        "${kafka}/notifications.session.not.derivable.skip/server"})
    public void shouldSkipNotificationWhenSessionNotDerivable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/notifications.credentials.missing.skip/client",
        "${kafka}/notifications.credentials.missing.skip/server"})
    public void shouldSkipNotificationWhenCredentialsMissing() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/notifications.credentials.ignored.without.guard/client",
        "${kafka}/notifications.credentials.ignored.without.guard/server"})
    public void shouldIgnoreNotificationCredentialsWithoutNotificationsGuard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/notifications.in.order.per.partition/client",
        "${kafka}/notifications.in.order.per.partition/server"})
    public void shouldDeliverNotificationsInOrderPerPartition() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/notifications.stalled.partition.does.not.block.others/client",
        "${kafka}/notifications.stalled.partition.does.not.block.others/server"})
    public void shouldNotBlockOtherPartitionsWhenOneIsStalled() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/notifications.decoded.under.header.session/client",
        "${kafka}/notifications.decoded.under.header.session/server"})
    public void shouldDeliverNotificationUnderHeaderSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/requests.encoded.under.caller.session/client",
        "${kafka}/requests.encoded.under.caller.session/server"})
    public void shouldEncodeRequestsUnderCallerSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/replies.decoded.under.caller.session/client",
        "${kafka}/replies.decoded.under.caller.session/server"})
    public void shouldDecodeRepliesUnderCallerSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.streaming.message.replies.model/client",
        "${kafka}/send.streaming.message.replies.model/server"})
    public void shouldDecodeStreamingRepliesUnderCallerSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/replies.redacted.for.unentitled.session/client",
        "${kafka}/replies.redacted.for.unentitled.session/server"})
    public void shouldRedactRepliesForUnentitledSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/replies.guard.rejects.unauthorized/client",
        "${kafka}/replies.guard.rejects.unauthorized/server"})
    public void shouldRejectRepliesWhenGuardRejectsUnauthorized() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/transform.suspended.resumes/client",
        "${kafka}/transform.suspended.resumes/server"})
    public void shouldResumeSuspendedTransform() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.credentials.protected/client",
        "${kafka}/send.message.credentials.protected/server"})
    public void shouldSendMessageWithProtectedCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.credentials.protect.refused/client",
        "${kafka}/send.message.credentials.protect.refused/server"})
    public void shouldSendMessageWithoutCredentialsWhenProtectRefused() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/notifications.credentials.protected/client",
        "${kafka}/notifications.credentials.protected/server"})
    public void shouldConsumeNotificationWithProtectedCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/notifications.credentials.unprotect.refused.skip/client",
        "${kafka}/notifications.credentials.unprotect.refused.skip/server"})
    public void shouldSkipNotificationWhenCredentialsUnprotectRefused() throws Exception
    {
        k3po.finish();
    }
}
