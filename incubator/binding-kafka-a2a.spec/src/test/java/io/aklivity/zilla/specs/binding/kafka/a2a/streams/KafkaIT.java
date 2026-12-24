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

public class KafkaIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("kafka", "io/aklivity/zilla/specs/binding/kafka/a2a/streams/kafka");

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
        "${kafka}/send.message.unfiltered/client",
        "${kafka}/send.message.unfiltered/server"})
    public void shouldSendMessageUnfiltered() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.filters/client",
        "${kafka}/send.message.filters/server"})
    public void shouldSendMessageWithFilters() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.consumer.aborted/client",
        "${kafka}/send.message.consumer.aborted/server"})
    public void shouldSendMessageAfterConsumerAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.workers/client",
        "${kafka}/send.message.workers/server"})
    public void shouldSendMessageWithConsumerPerWorker() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.entry.authorization/client",
        "${kafka}/send.message.entry.authorization/server"})
    public void shouldSendMessageWithEntryAuthorization() throws Exception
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
        "${kafka}/send.message.credentials.reply.aborted/client",
        "${kafka}/send.message.credentials.reply.aborted/server"})
    public void shouldSendMessageWithCredentialsReplyAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.credentials.error/client",
        "${kafka}/send.message.credentials.error/server"})
    public void shouldSendMessageWithCredentialsError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.credentials.reply.too.large/client",
        "${kafka}/send.message.credentials.reply.too.large/server"})
    public void shouldSendMessageWithCredentialsReplyTooLarge() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.credentials.reset/client",
        "${kafka}/send.message.credentials.reset/server"})
    public void shouldSendMessageWithCredentialsReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.credentials.unauthorized/client",
        "${kafka}/send.message.credentials.unauthorized/server"})
    public void shouldRejectSendMessageWithUnauthorizedCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.credentials.missing/client",
        "${kafka}/send.message.credentials.missing/server"})
    public void shouldRejectSendMessageWithoutCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.credentials.forbidden/client",
        "${kafka}/send.message.credentials.forbidden/server"})
    public void shouldRejectSendMessageWithForbiddenCredentials() throws Exception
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
        "${kafka}/get.task.push.notification.config/client",
        "${kafka}/get.task.push.notification.config/server"})
    public void shouldGetTaskPushNotificationConfig() throws Exception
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
        "${kafka}/get.task.missing.task.id/client",
        "${kafka}/get.task.missing.task.id/server"})
    public void shouldGetTaskMissingTaskId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/push.notification.missing.config.id/client",
        "${kafka}/push.notification.missing.config.id/server"})
    public void shouldPushNotificationMissingConfigId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/push.notification.event/client",
        "${kafka}/push.notification.event/server"})
    public void shouldPushNotificationEvent() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.missing.operation/client",
        "${kafka}/send.message.missing.operation/server"})
    public void shouldSendMessageMissingOperation() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.missing.correlation.id/client",
        "${kafka}/send.message.missing.correlation.id/server"})
    public void shouldSendMessageMissingCorrelationId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.reply.fragmented/client",
        "${kafka}/send.message.reply.fragmented/server"})
    public void shouldSendMessageReplyFragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.reply.aborted/client",
        "${kafka}/send.message.reply.aborted/server"})
    public void shouldSendMessageReplyAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.reply.aborted.mid.fragment/client",
        "${kafka}/send.message.reply.aborted.mid.fragment/server"})
    public void shouldSendMessageReplyAbortedMidFragment() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.reply.aborted.no.reason/client",
        "${kafka}/send.message.reply.aborted.no.reason/server"})
    public void shouldSendMessageReplyAbortedNoReason() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.reply.exact.capacity/client",
        "${kafka}/send.message.reply.exact.capacity/server"})
    public void shouldSendMessageReplyExactCapacity() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.reply.known.length/client",
        "${kafka}/send.message.reply.known.length/server"})
    public void shouldSendMessageReplyKnownLength() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.reply.known.length.aborted/client",
        "${kafka}/send.message.reply.known.length.aborted/server"})
    public void shouldSendMessageReplyKnownLengthAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.reply.too.large/client",
        "${kafka}/send.message.reply.too.large/server"})
    public void shouldSendMessageReplyTooLarge() throws Exception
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
        "${kafka}/send.streaming.message/client",
        "${kafka}/send.streaming.message/server"})
    public void shouldSendStreamingMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.streaming.message.reply.aborted/client",
        "${kafka}/send.streaming.message.reply.aborted/server"})
    public void shouldSendStreamingMessageReplyAborted() throws Exception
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
        "${kafka}/push.notification/client",
        "${kafka}/push.notification/server"})
    public void shouldPushNotification() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/push.notification.cancel.unmatched/client",
        "${kafka}/push.notification.cancel.unmatched/server"})
    public void shouldPushNotificationCancelUnmatched() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/push.notification.credentials/client",
        "${kafka}/push.notification.credentials/server"})
    public void shouldPushNotificationCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/push.notification.credentials.rejected/client",
        "${kafka}/push.notification.credentials.rejected/server"})
    public void shouldPushNotificationCredentialsRejected() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/subscribe.to.task.terminator.completed/client",
        "${kafka}/subscribe.to.task.terminator.completed/server"})
    public void shouldIgnoreTerminatorAfterCompletedStream() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/terminator.unmatched/client",
        "${kafka}/terminator.unmatched/server"})
    public void shouldIgnoreTerminatorWithoutStream() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/push.offer/client",
        "${kafka}/push.offer/server"})
    public void shouldPushOffer() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.inline.push/client",
        "${kafka}/send.message.inline.push/server"})
    public void shouldSendMessageInlinePush() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/send.message.inline.push.unregistered/client",
        "${kafka}/send.message.inline.push.unregistered/server"})
    public void shouldSendMessageInlinePushUnregistered() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${kafka}/push.notification.credentials.rejected.offer/client",
        "${kafka}/push.notification.credentials.rejected.offer/server"})
    public void shouldNotReattachCancelledPushOnOffer() throws Exception
    {
        k3po.finish();
    }
}
