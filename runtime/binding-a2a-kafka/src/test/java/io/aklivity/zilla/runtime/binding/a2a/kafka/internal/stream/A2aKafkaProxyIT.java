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

import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.A2aKafkaConfigurationTest.A2A_KAFKA_CORRELATION_ID_NAME;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.A2aKafkaConfigurationTest.A2A_KAFKA_PUSH_DELIVERY_BACKOFF_NAME;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_BUFFER_SLOT_CAPACITY;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_DRAIN_ON_CLOSE;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.Assert.assertEquals;
import static org.junit.rules.RuleChain.outerRule;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;

import io.aklivity.k3po.runtime.junit.annotation.ScriptProperty;
import io.aklivity.k3po.runtime.junit.annotation.Specification;
import io.aklivity.k3po.runtime.junit.rules.K3poRule;
import io.aklivity.zilla.runtime.engine.test.EngineRule;
import io.aklivity.zilla.runtime.engine.test.annotation.Configuration;
import io.aklivity.zilla.runtime.engine.test.internal.guard.TestGuardHandler;

public class A2aKafkaProxyIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/a2a/kafka/streams/a2a")
        .addScriptRoot("kafka", "io/aklivity/zilla/specs/binding/a2a/kafka/streams/kafka");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configure(ENGINE_BUFFER_SLOT_CAPACITY, 8192)
        .configure(ENGINE_DRAIN_ON_CLOSE, false)
        .configure(A2A_KAFKA_CORRELATION_ID_NAME, "%s::correlationId".formatted(A2aKafkaProxyIT.class.getName()))
        .configurationRoot("io/aklivity/zilla/specs/binding/a2a/kafka/config")
        .configure(A2A_KAFKA_PUSH_DELIVERY_BACKOFF_NAME, "PT0.05S")
        .external("kafka0")
        .external("a2a0")
        .aroundStart(k3po::deferStartable)
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    private final AtomicInteger deauthorized = new AtomicInteger();

    @Before
    public void trackDeauthorized()
    {
        TestGuardHandler.onDeauthorized = deauthorized::incrementAndGet;
    }

    @After
    public void untrackDeauthorized()
    {
        TestGuardHandler.onDeauthorized = null;
    }

    private void awaitDeauthorized(
        int expected) throws InterruptedException
    {
        for (int attempt = 0; attempt < 50 && deauthorized.get() < expected; attempt++)
        {
            Thread.sleep(20L);
        }

        assertEquals(expected, deauthorized.get());
    }

    public static String correlationId()
    {
        return "corr-1";
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.message/client",
        "${kafka}/send.message/server"})
    public void shouldSendMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.route.with.acks.yaml")
    @Specification({
        "${app}/send.message/client",
        "${kafka}/send.message/server"})
    public void shouldSendMessageWithCorrelationTopics() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.metrics.yaml")
    @Specification({
        "${app}/send.message/client",
        "${kafka}/send.message/server"})
    public void shouldRecordSendMessageMetric() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.guarded.yaml")
    @Specification({
        "${app}/send.message/client",
        "${kafka}/send.message/server"})
    public void shouldSendMessageWhenAuthorized() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.authorization.yaml")
    @Specification({
        "${app}/send.message.credentials/client",
        "${kafka}/send.message.credentials/server"})
    public void shouldSendMessageWithCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.authorization.yaml")
    @Specification({
        "${app}/send.message/client",
        "${kafka}/send.message/server"})
    public void shouldSendMessageWithoutCredentialsWhenAnonymous() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.authorization.foreign.yaml")
    @Specification({
        "${app}/send.message.credentials/client",
        "${kafka}/send.message.credentials/server"})
    public void shouldSendMessageWithCredentialsWhenGuardAcquiresSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.authorization.inject.yaml")
    @Specification({
        "${app}/send.message/client",
        "${kafka}/send.message/server"})
    public void shouldSendMessageWithoutCredentialsWhenAnonymousAndGuardInjects() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.guarded.yaml")
    @Specification({
        "${app}/send.message.not.authorized/client"})
    public void shouldRejectSendMessageWhenNotAuthorized() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.message.reply.streamed/client",
        "${kafka}/send.message.reply.streamed/server"})
    public void shouldSendMessageReplyStreamed() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.message.reply.streamed.aborted/client",
        "${kafka}/send.message.reply.streamed.aborted/server"})
    public void shouldSendMessageReplyStreamedAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.task/client",
        "${kafka}/get.task/server"})
    public void shouldGetTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.task.error/client",
        "${kafka}/get.task.error/server"})
    public void shouldGetTaskError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/cancel.task/client",
        "${kafka}/cancel.task/server"})
    public void shouldCancelTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/list.tasks/client",
        "${kafka}/list.tasks/server"})
    public void shouldListTasks() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.agent.card/client",
        "${kafka}/get.agent.card/server"})
    public void shouldGetAgentCard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.extended.agent.card/client",
        "${kafka}/get.extended.agent.card/server"})
    public void shouldGetExtendedAgentCard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.authorization.yaml")
    @Specification({
        "${app}/get.extended.agent.card.credentials/client",
        "${kafka}/get.extended.agent.card.credentials/server"})
    public void shouldGetExtendedAgentCardWithCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.extended.agent.card.error/client",
        "${kafka}/get.extended.agent.card.error/server"})
    public void shouldGetExtendedAgentCardError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.message.extensions/client",
        "${kafka}/send.message.extensions/server"})
    public void shouldSendMessageExtensions() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.message.error/client",
        "${kafka}/send.message.error/server"})
    public void shouldSendMessageError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.message.write.abort.before.begin/client",
        "${kafka}/send.message.write.abort.before.begin/server"})
    public void shouldSendMessageWriteAbortBeforeBegin() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.message.request.100k/client",
        "${kafka}/send.message.request.100k/server"})
    public void shouldSendMessageRequest100k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.message.request.aborted/client",
        "${kafka}/send.message.request.aborted/server"})
    public void shouldSendMessageRequestAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.message.reply.repeated/client",
        "${kafka}/send.message.reply.repeated/server"})
    public void shouldSendMessageReplyRepeated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.streaming.message/client",
        "${kafka}/send.streaming.message/server"})
    public void shouldSendStreamingMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.streaming.message.error/client",
        "${kafka}/send.streaming.message.error/server"})
    public void shouldSendStreamingMessageError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.streaming.message.error.first/client",
        "${kafka}/send.streaming.message.error.first/server"})
    public void shouldSendStreamingMessageErrorFirst() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/subscribe.to.task/client",
        "${kafka}/subscribe.to.task/server"})
    public void shouldSubscribeToTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.streaming.message.event.large/client",
        "${kafka}/send.streaming.message.event.large/server"})
    public void shouldSendStreamingMessageEventLarge() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.streaming.message.head.small/client",
        "${kafka}/send.streaming.message.head.small/server"})
    public void shouldSendStreamingMessageHeadSmall() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.streaming.message.artifact.chunks/client",
        "${kafka}/send.streaming.message.artifact.chunks/server"})
    public void shouldSendStreamingMessageArtifactChunks() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/subscribe.to.task.cancelled/client",
        "${kafka}/subscribe.to.task.cancelled/server"})
    public void shouldCancelSubscribeToTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.streaming.message.cancelled/client",
        "${kafka}/send.streaming.message.cancelled/server"})
    public void shouldCancelSendStreamingMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.notifications.yaml")
    @Specification({
        "${app}/send.message.reply.to/client",
        "${kafka}/send.message.reply.to/server"})
    public void shouldCarryReplyToOnSendMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.notifications.yaml")
    @Specification({
        "${app}/create.task.push.notification.config/client",
        "${kafka}/create.task.push.notification.config/server"})
    public void shouldCreateTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.notifications.yaml")
    @Specification({
        "${app}/delete.task.push.notification.config/client",
        "${kafka}/delete.task.push.notification.config/server"})
    public void shouldDeleteTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/push.not.supported/client",
        "${kafka}/send.message/server"})
    public void shouldRejectPushWhenNotificationsTopicAbsent() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.notifications.yaml")
    @Specification({
        "${app}/notifications.consume.delivered.commit/server",
        "${kafka}/notifications.consume.delivered.commit/server"})
    public void shouldConsumeNotificationDeliveredCommit() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.notifications.yaml")
    @Specification({
        "${app}/notifications.no.registration.skip.commit.count/server",
        "${kafka}/notifications.no.registration.skip.commit.count/server"})
    public void shouldSkipNotificationWithoutRegistration() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.notifications.yaml")
    @Specification({
        "${app}/notifications.transient.no.commit.retry/server",
        "${kafka}/notifications.transient.no.commit.retry/server"})
    public void shouldRetryNotificationOnTransientFailure() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.notifications.yaml")
    @Specification({
        "${app}/notifications.transient.retries.exhausted.skip.commit.count/server",
        "${kafka}/notifications.transient.retries.exhausted.skip.commit.count/server"})
    public void shouldSkipNotificationWhenRetriesExhausted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.notifications.yaml")
    @Specification({
        "${kafka}/notifications.oversized.skip/server"})
    public void shouldSkipNotificationWhenOversized() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.notifications.yaml")
    @Specification({
        "${kafka}/notifications.reply.to.unresolved.skip/server"})
    public void shouldSkipNotificationWhenReplyToUnresolved() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.notifications.authorization.yaml")
    @Specification({
        "${kafka}/notifications.session.not.derivable.skip/server"})
    public void shouldSkipNotificationWhenSessionNotDerivable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.notifications.authorization.yaml")
    @Specification({
        "${kafka}/notifications.credentials.missing.skip/server"})
    public void shouldSkipNotificationWhenCredentialsMissing() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.notifications.yaml")
    @Specification({
        "${app}/notifications.credentials.ignored.without.guard/server",
        "${kafka}/notifications.credentials.ignored.without.guard/server"})
    public void shouldIgnoreNotificationCredentialsWithoutNotificationsGuard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.notifications.yaml")
    @Specification({
        "${app}/notifications.in.order.per.partition/server",
        "${kafka}/notifications.in.order.per.partition/server"})
    public void shouldDeliverNotificationsInOrderPerPartition() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.notifications.yaml")
    @Specification({
        "${app}/notifications.stalled.partition.does.not.block.others/server",
        "${kafka}/notifications.stalled.partition.does.not.block.others/server"})
    public void shouldNotBlockOtherPartitionsWhenOneIsStalled() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.notifications.authorization.yaml")
    @Specification({
        "${app}/notifications.decoded.under.header.session/server",
        "${kafka}/notifications.decoded.under.header.session/server"})
    public void shouldDeliverNotificationUnderHeaderSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.requests.model.yaml")
    @Specification({
        "${app}/requests.encoded.under.caller.session/client",
        "${kafka}/requests.encoded.under.caller.session/server"})
    public void shouldEncodeRequestsUnderCallerSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.replies.model.yaml")
    @Specification({
        "${app}/replies.decoded.under.caller.session/client",
        "${kafka}/replies.decoded.under.caller.session/server"})
    public void shouldDecodeRepliesUnderCallerSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.replies.streaming.yaml")
    @Specification({
        "${app}/send.streaming.message.replies.model/client",
        "${kafka}/send.streaming.message.replies.model/server"})
    public void shouldDecodeStreamingRepliesUnderCallerSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.replies.redacted.yaml")
    @Specification({
        "${app}/replies.redacted.for.unentitled.session/client",
        "${kafka}/replies.redacted.for.unentitled.session/server"})
    public void shouldRedactRepliesForUnentitledSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.replies.rejected.yaml")
    @Specification({
        "${app}/replies.guard.rejects.unauthorized/client",
        "${kafka}/replies.guard.rejects.unauthorized/server"})
    public void shouldRejectRepliesWhenGuardRejectsUnauthorized() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.models.suspended.yaml")
    @Specification({
        "${app}/transform.suspended.resumes/client",
        "${kafka}/transform.suspended.resumes/server"})
    public void shouldResumeSuspendedTransform() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.credentials.protected.yaml")
    @Specification({
        "${app}/send.message.credentials/client",
        "${kafka}/send.message.credentials.protected/server"})
    public void shouldSendMessageWithProtectedCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.credentials.protect.refused.yaml")
    @Specification({
        "${app}/send.message.credentials/client",
        "${kafka}/send.message.credentials.protect.refused/server"})
    public void shouldSendMessageWithoutCredentialsWhenProtectRefused() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.notifications.credentials.protected.yaml")
    @Specification({
        "${app}/notifications.decoded.under.header.session/server",
        "${kafka}/notifications.credentials.protected/server"})
    public void shouldDeliverNotificationWithProtectedCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.notifications.credentials.protected.yaml")
    @Specification({
        "${kafka}/notifications.credentials.unprotect.refused.skip/server"})
    public void shouldSkipNotificationWhenCredentialsUnprotectRefused() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.authorization.refused.yaml")
    @ScriptProperty("authorization 1L")
    @Specification({
        "${app}/send.message.not.authorized/client"})
    public void shouldRejectSendMessageWhenAcquireRefused() throws Exception
    {
        k3po.finish();
        awaitDeauthorized(0);
    }

    @Test
    @Configuration("proxy.authorization.refused.yaml")
    @Specification({
        "${app}/send.message/client",
        "${kafka}/send.message/server"})
    public void shouldSendMessageWithoutCredentialsWhenAnonymousAndAcquireRefused() throws Exception
    {
        k3po.finish();
        awaitDeauthorized(0);
    }
}
