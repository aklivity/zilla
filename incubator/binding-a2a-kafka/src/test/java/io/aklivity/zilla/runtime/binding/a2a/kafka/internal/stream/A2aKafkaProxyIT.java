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
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_BUFFER_SLOT_CAPACITY;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.rules.RuleChain.outerRule;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;

import io.aklivity.k3po.runtime.junit.annotation.Specification;
import io.aklivity.k3po.runtime.junit.rules.K3poRule;
import io.aklivity.zilla.runtime.engine.test.EngineRule;
import io.aklivity.zilla.runtime.engine.test.annotation.Configuration;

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
        .configure(A2A_KAFKA_CORRELATION_ID_NAME, "%s::correlationId".formatted(A2aKafkaProxyIT.class.getName()))
        .configurationRoot("io/aklivity/zilla/specs/binding/a2a/kafka/config")
        .external("kafka0")
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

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
        "${app}/push.notification.missing.config.id/client",
        "${kafka}/push.notification/server"})
    public void shouldRejectPushNotificationWithoutConfigId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/list.push.notifications.rejected/client",
        "${kafka}/push.notification/server"})
    public void shouldRejectListPushNotifications() throws Exception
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
        "${app}/get.task.push.notification.config/client",
        "${kafka}/get.task.push.notification.config/server"})
    public void shouldGetTaskPushNotificationConfig() throws Exception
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
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/push.notification/client",
        "${kafka}/push.notification/server"})
    public void shouldPushNotification() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/push.notification.aborted/client",
        "${kafka}/push.notification.aborted/server"})
    public void shouldPushNotificationAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/push.notification.resume/client",
        "${kafka}/push.notification.resume/server"})
    public void shouldPushNotificationResume() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/push.notification.resume/client",
        "${kafka}/push.notification.resume.marker/server"})
    public void shouldPushNotificationResumeMarker() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.authorization.yaml")
    @Specification({
        "${app}/push.notification.credentials/client",
        "${kafka}/push.notification.credentials/server"})
    public void shouldPushNotificationCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/push.notification.delete/client",
        "${kafka}/push.notification.delete/server"})
    public void shouldDeletePushNotification() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.message.inline.push/client",
        "${kafka}/send.message.inline.push/server"})
    public void shouldSendMessageInlinePush() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.message.inline.push.unregistered/client",
        "${kafka}/send.message.inline.push.unregistered/server"})
    public void shouldSendMessageInlinePushUnregistered() throws Exception
    {
        k3po.finish();
    }
}
