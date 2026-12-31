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

import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_BUFFER_SLOT_CAPACITY;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_DRAIN_ON_CLOSE;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.Assert.assertTrue;
import static org.junit.rules.RuleChain.outerRule;

import java.util.concurrent.CountDownLatch;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;

import io.aklivity.k3po.runtime.junit.annotation.Specification;
import io.aklivity.k3po.runtime.junit.rules.K3poRule;
import io.aklivity.zilla.runtime.engine.test.EngineRule;
import io.aklivity.zilla.runtime.engine.test.annotation.Configuration;
import io.aklivity.zilla.runtime.engine.test.annotation.Configure;
import io.aklivity.zilla.runtime.engine.test.internal.guard.TestGuardHandler;

public class KafkaA2aRemoteServerIT
{
    private static final String ENGINE_WORKERS_NAME = "zilla.engine.workers";

    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/kafka/a2a/streams/a2a")
        .addScriptRoot("kafka", "io/aklivity/zilla/specs/binding/kafka/a2a/streams/kafka");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configure(ENGINE_BUFFER_SLOT_CAPACITY, 8192)
        .configure(ENGINE_DRAIN_ON_CLOSE, false)
        .configurationRoot("io/aklivity/zilla/specs/binding/kafka/a2a/config")
        .external("a2a0")
        .external("kafka0")
        .aroundStart(k3po::deferStartable)
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    @Test
    @Configuration("remote.server.metrics.yaml")
    @Specification({
        "${kafka}/send.message/server",
        "${app}/send.message/server"})
    public void shouldRecordSendMessageMetric() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.message/server",
        "${app}/send.message/server"})
    public void shouldSendMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.when.topic.optional.yaml")
    @Specification({
        "${kafka}/send.message/server",
        "${app}/send.message/server"})
    public void shouldSendMessageWithCorrelationTopics() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.when.optional.yaml")
    @Specification({
        "${kafka}/send.message.unfiltered/server",
        "${app}/send.message/server"})
    public void shouldSendMessageUnfiltered() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.when.lists.yaml")
    @Specification({
        "${kafka}/send.message.filters/server",
        "${app}/send.message/server"})
    public void shouldSendMessageWithFilters() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.message.consumer.aborted/server",
        "${app}/send.message/server"})
    public void shouldSendMessageAfterConsumerAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Configure(name = ENGINE_WORKERS_NAME, value = "2")
    @Specification({
        "${kafka}/send.message.workers/server",
        "${app}/send.message/server"})
    public void shouldSendMessageWithConsumerPerWorker() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.entry.authorization.yaml")
    @Specification({
        "${kafka}/send.message.entry.authorization/server",
        "${app}/send.message/server"})
    public void shouldConsumeRequestsWithEntryAuthorization() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.authorization.yaml")
    @Specification({
        "${kafka}/send.message.credentials/server",
        "${app}/send.message.credentials/server"})
    public void shouldSendMessageWithCredentials() throws Exception
    {
        finishAndAwaitDeauthorized();
    }

    @Test
    @Configuration("remote.server.authorization.yaml")
    @Specification({
        "${kafka}/send.message.credentials.unauthorized/server"})
    public void shouldRejectSendMessageWithUnauthorizedCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.authorization.yaml")
    @Specification({
        "${kafka}/send.message.credentials.missing/server"})
    public void shouldRejectSendMessageWithoutCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.guarded.yaml")
    @Specification({
        "${kafka}/send.message.credentials/server",
        "${app}/send.message.credentials/server"})
    public void shouldSendMessageWhenRouteAuthorized() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.guarded.denied.yaml")
    @Specification({
        "${kafka}/send.message.credentials.forbidden/server"})
    public void shouldRejectSendMessageWhenRouteNotAuthorized() throws Exception
    {
        finishAndAwaitDeauthorized();
    }

    @Test
    @Configuration("remote.server.authorization.yaml")
    @Specification({
        "${kafka}/send.message.credentials.reply.aborted/server",
        "${app}/send.message.credentials.reply.aborted/server"})
    public void shouldDeauthorizeWhenReplyAborted() throws Exception
    {
        finishAndAwaitDeauthorized();
    }

    @Test
    @Configuration("remote.server.authorization.yaml")
    @Specification({
        "${kafka}/send.message.credentials.error/server",
        "${app}/send.message.credentials.error/server"})
    public void shouldDeauthorizeWhenAgentRejectsRequest() throws Exception
    {
        finishAndAwaitDeauthorized();
    }

    @Test
    @Configuration("remote.server.authorization.yaml")
    @Specification({
        "${kafka}/send.message.credentials.reply.too.large/server",
        "${app}/send.message.credentials.reply.too.large/server"})
    public void shouldDeauthorizeWhenReplyTooLarge() throws Exception
    {
        finishAndAwaitDeauthorized();
    }

    @Test
    @Configuration("remote.server.authorization.yaml")
    @Specification({
        "${kafka}/send.message.credentials.reset/server",
        "${app}/send.message.credentials.reset/server"})
    public void shouldRejectSendMessageWhenAgentChallengesBearer() throws Exception
    {
        finishAndAwaitDeauthorized();
    }

    private void finishAndAwaitDeauthorized() throws Exception
    {
        final CountDownLatch deauthorized = new CountDownLatch(1);
        TestGuardHandler.onDeauthorized = deauthorized::countDown;
        try
        {
            k3po.finish();
            assertTrue(deauthorized.await(5, SECONDS));
        }
        finally
        {
            TestGuardHandler.onDeauthorized = null;
        }
    }

    @Test
    @Configuration("remote.server.guarded.anonymous.yaml")
    @Specification({
        "${kafka}/send.message.credentials.missing/server"})
    public void shouldRejectSendMessageWhenRouteGuardedWithoutAuthorization() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/get.task/server",
        "${app}/get.task/server"})
    public void shouldGetTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/cancel.task/server",
        "${app}/cancel.task/server"})
    public void shouldCancelTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/list.tasks/server",
        "${app}/list.tasks/server"})
    public void shouldListTasks() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/get.agent.card/server",
        "${app}/get.agent.card/server"})
    public void shouldGetAgentCard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/get.extended.agent.card/server",
        "${app}/get.extended.agent.card/server"})
    public void shouldGetExtendedAgentCard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.authorization.yaml")
    @Specification({
        "${kafka}/get.extended.agent.card.credentials/server",
        "${app}/get.extended.agent.card.credentials/server"})
    public void shouldGetExtendedAgentCardWithCredentials() throws Exception
    {
        finishAndAwaitDeauthorized();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/get.extended.agent.card.error/server",
        "${app}/get.extended.agent.card.error/server"})
    public void shouldGetExtendedAgentCardError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.message.extensions/server",
        "${app}/send.message.extensions/server"})
    public void shouldSendMessageExtensions() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.message.error/server",
        "${app}/send.message.error/server"})
    public void shouldSendMessageError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/get.task.missing.task.id/server"})
    public void shouldGetTaskMissingTaskId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.message.missing.operation/server"})
    public void shouldSendMessageMissingOperation() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.message.missing.correlation.id/server"})
    public void shouldSendMessageMissingCorrelationId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.message.reply.fragmented/server",
        "${app}/send.message.reply.fragmented/server"})
    public void shouldSendMessageReplyFragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.message.reply.aborted/server",
        "${app}/send.message.reply.aborted/server"})
    public void shouldSendMessageReplyAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.message.reply.aborted.mid.fragment/server",
        "${app}/send.message.reply.aborted.mid.fragment/server"})
    public void shouldSendMessageReplyAbortedMidFragment() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.message.reply.aborted.no.reason/server",
        "${app}/send.message.reply.aborted.no.reason/server"})
    public void shouldSendMessageReplyAbortedNoReason() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.message.reply.exact.capacity/server",
        "${app}/send.message.reply.exact.capacity/server"})
    public void shouldSendMessageReplyExactCapacity() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.message.reply.known.length/server",
        "${app}/send.message.reply.known.length/server"})
    public void shouldSendMessageReplyKnownLength() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.message.reply.known.length.aborted/server",
        "${app}/send.message.reply.known.length.aborted/server"})
    public void shouldSendMessageReplyKnownLengthAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.message.reply.too.large/server",
        "${app}/send.message.reply.too.large/server"})
    public void shouldSendMessageReplyTooLarge() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.message.request.100k/server",
        "${app}/send.message.request.100k/server"})
    public void shouldSendMessageRequest100k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.streaming.message/server",
        "${app}/send.streaming.message/server"})
    public void shouldSendStreamingMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.streaming.message.reply.aborted/server",
        "${app}/send.streaming.message.reply.aborted/server"})
    public void shouldSendStreamingMessageReplyAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.streaming.message.error/server",
        "${app}/send.streaming.message.error/server"})
    public void shouldSendStreamingMessageError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/subscribe.to.task/server",
        "${app}/subscribe.to.task/server"})
    public void shouldSubscribeToTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.streaming.message.event.large/server",
        "${app}/send.streaming.message.event.large/server"})
    public void shouldSendStreamingMessageEventLarge() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.streaming.message.head.small/server",
        "${app}/send.streaming.message.head.small/server"})
    public void shouldSendStreamingMessageHeadSmall() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.streaming.message.artifact.chunks/server",
        "${app}/send.streaming.message.artifact.chunks/server"})
    public void shouldSendStreamingMessageArtifactChunks() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/subscribe.to.task.cancelled/server",
        "${app}/subscribe.to.task.cancelled/server"})
    public void shouldCancelSubscribeToTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/send.streaming.message.cancelled/server",
        "${app}/send.streaming.message.cancelled/server"})
    public void shouldCancelSendStreamingMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/subscribe.to.task.terminator.completed/server",
        "${app}/subscribe.to.task/server"})
    public void shouldIgnoreTerminatorAfterCompletedStream() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/terminator.unmatched/server",
        "${app}/subscribe.to.task/server"})
    public void shouldIgnoreTerminatorWithoutStream() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.push.yaml")
    @Specification({
        "${kafka}/create.push.notification.config/server",
        "${app}/create.push.notification.config/server"})
    public void shouldConsumeCreatePushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.push.yaml")
    @Specification({
        "${kafka}/delete.push.notification.config/server",
        "${app}/delete.push.notification.config/server"})
    public void shouldConsumeDeletePushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.push.yaml")
    @Specification({
        "${kafka}/send.message.push/server",
        "${app}/send.message.push/server"})
    public void shouldConsumeSendMessageWithPush() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/create.push.notification.config.not.supported/server"})
    public void shouldRefuseCreatePushNotificationConfigNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/delete.push.notification.config.not.supported/server"})
    public void shouldRefuseDeletePushNotificationConfigNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.push.yaml")
    @Specification({
        "${kafka}/push.notification/server",
        "${app}/push.notification/client"})
    public void shouldPushNotification() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.push.requests.guarded.yaml")
    @Specification({
        "${kafka}/push.notification/server",
        "${app}/push.notification/client"})
    public void shouldPushNotificationWhenOnlyRequestsGuarded() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.push.requests.guarded.yaml")
    @Specification({
        "${kafka}/push.notification/server",
        "${app}/push.notification.session/client"})
    public void shouldPushNotificationUnderSessionWithoutPushAuthorization() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.push.guarded.yaml")
    @Specification({
        "${kafka}/push.notification.credentials/server",
        "${app}/push.notification.credentials/client"})
    public void shouldPushNotificationWithCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.push.yaml")
    @Specification({
        "${kafka}/push.notification.produce.failed/server",
        "${app}/push.notification.produce.failed/client"})
    public void shouldPushNotificationProduceFailed() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.push.guarded.yaml")
    @Specification({
        "${kafka}/consumer.idle/server",
        "${app}/push.notification.unauthorized/client"})
    public void shouldRefusePushNotificationUnauthorized() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.yaml")
    @Specification({
        "${kafka}/consumer.idle/server",
        "${app}/push.notification.not.supported/client"})
    public void shouldRefusePushNotificationNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.models.requests.yaml")
    @Specification({
        "${kafka}/send.message.requests.model/server",
        "${app}/send.message.requests.model/server"})
    public void shouldDecodeRequestsUnderHeaderSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.models.replies.yaml")
    @Specification({
        "${kafka}/send.message.replies.model/server",
        "${app}/send.message.replies.model/server"})
    public void shouldEncodeRepliesUnderRequestSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.push.guarded.models.yaml")
    @Specification({
        "${kafka}/push.notification.model/server",
        "${app}/push.notification.model/client"})
    public void shouldEncodeNotificationsUnderCallbackSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.models.requests.yaml")
    @Specification({
        "${kafka}/send.message.credentials.unauthorized/server"})
    public void shouldRefuseRequestsWhenHeaderSessionNotDerivable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.models.suspend.yaml")
    @Specification({
        "${kafka}/send.message/server",
        "${app}/send.message/server"})
    public void shouldResumeSuspendedRequestTransform() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.models.replies.streaming.yaml")
    @Specification({
        "${kafka}/send.streaming.message.replies.model/server",
        "${app}/send.streaming.message.replies.model/server"})
    public void shouldEncodeStreamingRepliesUnderRequestSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.models.replies.suspended.yaml")
    @Specification({
        "${kafka}/send.streaming.message.replies.suspended/server",
        "${app}/send.streaming.message.replies.model/server"})
    public void shouldResumeSuspendedStreamingReplyTransform() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.models.replies.rejected.yaml")
    @Specification({
        "${kafka}/send.streaming.message.replies.rejected/server",
        "${app}/send.streaming.message.replies.rejected/server"})
    public void shouldRejectStreamingReply() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.credentials.protected.yaml")
    @Specification({
        "${kafka}/send.message.credentials.protected/server",
        "${app}/send.message.credentials/server"})
    public void shouldRelayRequestWithProtectedCredentials() throws Exception
    {
        finishAndAwaitDeauthorized();
    }

    @Test
    @Configuration("remote.server.credentials.protected.yaml")
    @Specification({
        "${kafka}/send.message.credentials.unprotect.refused/server"})
    public void shouldRejectRequestWhenCredentialsUnprotectRefused() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.push.credentials.protected.yaml")
    @Specification({
        "${kafka}/push.notification.credentials.protected/server",
        "${app}/push.notification.credentials/client"})
    public void shouldProduceNotificationWithProtectedCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("remote.server.push.credentials.protect.refused.yaml")
    @Specification({
        "${kafka}/push.notification.credentials.protect.refused/server",
        "${app}/push.notification.credentials.protect.refused/client"})
    public void shouldRefuseNotificationWhenCredentialsProtectRefused() throws Exception
    {
        k3po.finish();
    }
}
