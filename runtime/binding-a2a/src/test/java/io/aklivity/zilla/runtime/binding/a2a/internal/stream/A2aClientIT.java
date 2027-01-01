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
package io.aklivity.zilla.runtime.binding.a2a.internal.stream;

import static io.aklivity.zilla.runtime.binding.a2a.internal.A2aConfigurationTest.A2A_AUTHORIZATION_REQUEST_ID_NAME;
import static io.aklivity.zilla.runtime.binding.a2a.internal.A2aConfigurationTest.A2A_PUSH_ID_NAME;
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

public class A2aClientIT
{
    private static final String ENGINE_WORKERS_NAME = "zilla.engine.workers";

    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("net", "io/aklivity/zilla/specs/binding/a2a/streams/network")
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/a2a/streams/application");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configure(A2A_PUSH_ID_NAME, "%s::pushId".formatted(A2aClientIT.class.getName()))
        .configure(A2A_AUTHORIZATION_REQUEST_ID_NAME, "%s::authorizationRequestId".formatted(A2aClientIT.class.getName()))
        .configurationRoot("io/aklivity/zilla/specs/binding/a2a/config")
        .external("net0")
        .external("north_a2a_server")
        .clean();

    private static final AtomicInteger MINTED = new AtomicInteger();

    private final AtomicInteger deauthorized = new AtomicInteger();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    @Before
    public void trackDeauthorized()
    {
        MINTED.set(0);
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

    @Test
    @Configuration("client.metrics.yaml")
    @Specification({
        "${app}/send.message/client",
        "${net}/discover.send.message/server"})
    public void shouldRecordSendMessageMetric() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.message/client",
        "${net}/discover.send.message/server"})
    public void shouldSendMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.message.extensions/client",
        "${net}/discover.send.message.extensions/server"})
    public void shouldSendMessageExtensions() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.message.task/client",
        "${net}/discover.send.message.task/server"})
    public void shouldSendMessageTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.message.task.failed/client",
        "${net}/discover.send.message.task.failed/server"})
    public void shouldSendMessageTaskFailed() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.message.task.input.required/client",
        "${net}/discover.send.message.task.input.required/server"})
    public void shouldSendMessageTaskInputRequired() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.message.100k/client",
        "${net}/discover.send.message.100k/server"})
    public void shouldSendMessage100k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.message.slug/client",
        "${net}/discover.send.message.slug/server"})
    public void shouldSendMessageSlug() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.streaming.message/client",
        "${net}/discover.send.streaming.message/server"})
    public void shouldSendStreamingMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.streaming.message.aborted/client",
        "${net}/discover.send.streaming.message.aborted/server"})
    public void shouldSendStreamingMessageAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.streaming.message.parse.error/client",
        "${net}/discover.send.streaming.message.parse.error/server"})
    public void shouldSendStreamingMessageParseError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.streaming.message.client.aborted/client",
        "${net}/discover.send.streaming.message.client.aborted/server"})
    public void shouldSendStreamingMessageClientAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.streaming.message.auth.required/client",
        "${net}/discover.send.streaming.message.auth.required/server"})
    public void shouldSendStreamingMessageAuthRequired() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.streaming.message.canceled/client",
        "${net}/discover.send.streaming.message.canceled/server"})
    public void shouldSendStreamingMessageCanceled() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.streaming.message.failed/client",
        "${net}/discover.send.streaming.message.failed/server"})
    public void shouldSendStreamingMessageFailed() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.streaming.message.input.required/client",
        "${net}/discover.send.streaming.message.input.required/server"})
    public void shouldSendStreamingMessageInputRequired() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.streaming.message.rejected/client",
        "${net}/discover.send.streaming.message.rejected/server"})
    public void shouldSendStreamingMessageRejected() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.streaming.message.status.message/client",
        "${net}/discover.send.streaming.message.status.message/server"})
    public void shouldSendStreamingMessageStatusMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/get.task/client",
        "${net}/discover.get.task/server"})
    public void shouldGetTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/get.task.not.found/client",
        "${net}/discover.get.task.not.found/server"})
    public void shouldGetTaskNotFound() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/cancel.task/client",
        "${net}/discover.cancel.task/server"})
    public void shouldCancelTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/cancel.task.not.cancelable/client",
        "${net}/discover.cancel.task.not.cancelable/server"})
    public void shouldCancelTaskNotCancelable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/subscribe.to.task/client",
        "${net}/discover.subscribe.to.task/server"})
    public void shouldSubscribeToTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/subscribe.to.task.terminal.unsupported/client",
        "${net}/discover.subscribe.to.task.terminal.unsupported/server"})
    public void shouldSubscribeToTaskTerminalUnsupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/list.tasks/client",
        "${net}/discover.list.tasks/server"})
    public void shouldListTasks() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/create.task.push.notification.config.not.supported/client"})
    public void shouldRejectCreateTaskPushNotificationConfigNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/get.task.push.notification.config.not.supported/client"})
    public void shouldRejectGetTaskPushNotificationConfigNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/list.task.push.notification.configs.not.supported/client"})
    public void shouldRejectListTaskPushNotificationConfigsNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/delete.task.push.notification.config.not.supported/client"})
    public void shouldRejectDeleteTaskPushNotificationConfigNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/get.task.fragmented/client",
        "${net}/discover.get.task.fragmented/server"})
    public void shouldGetTaskFragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.message.fragmented/client",
        "${net}/discover.send.message.fragmented/server"})
    public void shouldSendMessageFragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/invalid.params/client",
        "${net}/discover.invalid.params/server"})
    public void shouldInvalidParams() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/extension.required/client",
        "${net}/discover.extension.required/server"})
    public void shouldExtensionRequired() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.credentials.yaml")
    @ScriptProperty("authorization 1L")
    @Specification({
        "${app}/get.agent.card/client",
        "${net}/discover.get.agent.card.credentials/server"})
    public void shouldGetAgentCardWithCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.authorization.acquire.yaml")
    @ScriptProperty("authorization 1L")
    @Specification({
        "${app}/send.message/client",
        "${net}/discover.send.message.credentials/server"})
    public void shouldSendMessageAcquired() throws Exception
    {
        k3po.finish();
        awaitDeauthorized(1);
    }

    @Test
    @Configuration("client.authorization.static.yaml")
    @Specification({
        "${app}/send.message/client",
        "${net}/discover.send.message.credentials/server"})
    public void shouldSendMessageWithoutCallerCredentials() throws Exception
    {
        k3po.finish();
        awaitDeauthorized(0);
    }

    @Test
    @Configuration("client.authorization.consent.yaml")
    @Specification({
        "${app}/send.message.authorization.required/client"})
    public void shouldRequestAuthorizationOnSendMessage() throws Exception
    {
        k3po.finish();
        awaitDeauthorized(1);
    }

    @Test
    @Configuration("client.authorization.consent.yaml")
    @Specification({
        "${app}/send.message.authorization.unavailable/client"})
    public void shouldRejectUnauthorizedWithoutCallback() throws Exception
    {
        k3po.finish();
        awaitDeauthorized(0);
    }

    @Test
    @Configuration("client.authorization.consent.yaml")
    @Specification({
        "${app}/subscribe.to.task.authorization.unavailable/client"})
    public void shouldRejectSubscribeToTaskAuthorizationUnavailable() throws Exception
    {
        k3po.finish();
        awaitDeauthorized(0);
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/unauthorized.bearer/client",
        "${net}/discover.unauthorized.bearer/server"})
    public void shouldUnauthorizedBearer() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/forbidden.bearer/client",
        "${net}/discover.forbidden.bearer/server"})
    public void shouldForbiddenBearer() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/agent.not.found/client",
        "${net}/discover.agent.not.found/server"})
    public void shouldAgentNotFound() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/get.agent.card/client",
        "${net}/discover.get.agent.card/server"})
    public void shouldGetAgentCard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/get.agent.card.slug/client",
        "${net}/discover.get.agent.card.slug/server"})
    public void shouldGetAgentCardSlug() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.message/client",
        "${net}/discover.send.message.tenant/server"})
    public void shouldSendMessageTenant() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/get.task/client",
        "${net}/discover.get.task.tenant/server"})
    public void shouldGetTaskTenant() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.message.interface.unsupported/client",
        "${net}/discover.interface.unsupported/server"})
    public void shouldRejectInterfaceUnsupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.streaming.message.unsupported/client",
        "${net}/discover.send.streaming.message.unsupported/server"})
    public void shouldRejectSendStreamingMessageUnsupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/subscribe.to.task.unsupported/client",
        "${net}/discover.subscribe.to.task.unsupported/server"})
    public void shouldRejectSubscribeToTaskUnsupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/version.unsupported/client",
        "${net}/discover.version.unsupported/server"})
    public void shouldRejectVersionUnsupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.credentials.yaml")
    @ScriptProperty("authorization 1L")
    @Specification({
        "${app}/get.extended.agent.card/client",
        "${net}/discover.get.extended.agent.card/server"})
    public void shouldGetExtendedAgentCard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.credentials.yaml")
    @ScriptProperty("authorization 1L")
    @Specification({
        "${app}/get.extended.agent.card.not.configured/client",
        "${net}/discover.get.extended.agent.card.not.configured/server"})
    public void shouldGetExtendedAgentCardNotConfigured() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.routes.guarded.yaml")
    @Specification({
        "${app}/forbidden.bearer/client",
        "${net}/discover.forbidden.bearer.guarded/server"})
    public void shouldRejectForbiddenGuarded() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.routes.guarded.yaml")
    @Specification({
        "${app}/get.agent.card.guarded/client",
        "${net}/discover.get.agent.card.guarded/server"})
    public void shouldGetAgentCardGuarded() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/get.task.push.notification.config.not.supported/client"})
    public void shouldRejectGetTaskPushNotificationConfigNotSupportedWithPush() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/list.task.push.notification.configs.not.supported/client"})
    public void shouldRejectListTaskPushNotificationConfigsNotSupportedWithPush() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/send.message/client",
        "${net}/discover.send.message/server"})
    public void shouldSendMessageWithPush() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/send.streaming.message/client",
        "${net}/discover.send.streaming.message/server"})
    public void shouldSendStreamingMessageWithPush() throws Exception
    {
        k3po.finish();
    }

    public static String authorizationRequestId(
        long affinity)
    {
        return "5ca1ab1e-c0de-4a11-5e55-000100000000";
    }

    public static String pushId()
    {
        return MINTED.getAndIncrement() % 2 == 0
            ? "c0ffee00c0ffee00c0ffee00c0ffee00"
            : "7e57c0de7e57c0de7e57c0de7e57c0de";
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/create.push.token.only/client",
        "${net}/discover.create.push.token.only/server"})
    public void shouldCreatePushTokenOnly() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/create.push.refused/client",
        "${net}/discover.create.push.refused/server"})
    public void shouldRefuseCreatePushWhenCardLacksCapability() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.message.push.unsupported/client"})
    public void shouldRejectSendMessagePushWithoutGatewayPush() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/send.streaming.message.push.unsupported/client"})
    public void shouldRejectSendStreamingMessagePushWithoutGatewayPush() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/push.create.inline.send.refused/client",
        "${net}/discover.create.push.refused/server"})
    public void shouldRefuseInlineSendPushWhenCardLacksCapability() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @ScriptProperty("serverAddress \"zilla://streams/north_a2a_server\"")
    @Specification({
        "${app}/push.callback.opens.reverse.stream/client",
        "${app}/push.notification/server",
        "${net}/discover.push.callback/server"})
    public void shouldOpenReverseStreamOnPushCallback() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/push.callback.token.mismatch/client",
        "${net}/discover.push.callback/server"})
    public void shouldRejectPushCallbackTokenMismatch() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @ScriptProperty("serverAddress \"zilla://streams/north_a2a_server\"")
    @Specification({
        "${app}/push.callback.terminal/client",
        "${app}/push.notification.completed/server",
        "${net}/discover.push.callback/server"})
    public void shouldRemovePushRegistrationOnTerminalEvent() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/push.callback.after.delete/client",
        "${net}/discover.create.push.delete/server"})
    public void shouldRemovePushRegistrationOnDelete() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/push.callback.after.create.agent.error/client",
        "${net}/discover.create.push.agent.error/server"})
    public void shouldRemovePushRegistrationWhenAgentCreateErrors() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/push.callback.after.create.agent.rejected/client",
        "${net}/discover.create.push.agent.rejected/server"})
    public void shouldRemovePushRegistrationWhenAgentCreateRejects() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/push.callback.after.create.agent.aborted/client",
        "${net}/discover.create.push.agent.aborted/server"})
    public void shouldRemovePushRegistrationWhenAgentCreateAborts() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @ScriptProperty("serverAddress \"zilla://streams/north_a2a_server\"")
    @Specification({
        "${app}/push.callback.after.recreate.agent.error/client",
        "${app}/push.notification/server",
        "${net}/discover.create.push.twice.agent.error/server"})
    public void shouldRestorePushRegistrationWhenAgentRefusesRepeatedCreate() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/push.callback.inline.after.delete/client",
        "${net}/discover.send.message.push.inline.delete/server"})
    public void shouldRejectPushCallbackAfterInlineDelete() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/push.callback.after.delete.correlation.changed/client",
        "${net}/discover.create.push.delete/server"})
    public void shouldRemovePushRegistrationOnDeleteWithChangedCorrelation() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/push.delete.unregistered/client",
        "${net}/discover.delete.push.unregistered/server"})
    public void shouldForwardDeleteOfUnregisteredPush() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/push.callback.inline.after.delete.correlation.changed/client",
        "${net}/discover.send.message.push.inline.delete/server"})
    public void shouldRejectPushCallbackAfterInlineDeleteWithChangedCorrelation() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @ScriptProperty("serverAddress \"zilla://streams/north_a2a_server\"")
    @Specification({
        "${app}/push.callback.after.create.correlation.changed/client",
        "${app}/push.notification.correlation.changed/server",
        "${net}/discover.create.push.twice/server"})
    public void shouldOpenReverseStreamWithLatestCorrelationOnRepeatedCreate() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @ScriptProperty("serverAddress \"zilla://streams/north_a2a_server\"")
    @Specification({
        "${app}/push.callback.after.recreate.correlation.changed/client",
        "${app}/push.notification.correlation.changed/server",
        "${net}/discover.create.push.delete.create/server"})
    public void shouldOpenReverseStreamWithLatestCorrelationOnCreateAfterDelete() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.authorization.user.yaml")
    @ScriptProperty("authorization 1L")
    @Specification({
        "${app}/create.push.token.only/client",
        "${net}/discover.create.push.credentialed/server"})
    public void shouldCreatePushCredentialedUserBound() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.authorization.short.yaml")
    @ScriptProperty("authorization 1L")
    @Specification({
        "${app}/create.push.lifetime.mismatch/client",
        "${net}/discover.create.push.card.only.authorized/server"})
    public void shouldRejectCreatePushWhenCredentialsLifetimeMismatch() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.authorization.user.yaml")
    @ScriptProperty("authorization 1L")
    @Specification({
        "${app}/push.callback.unauthorized/client",
        "${net}/discover.create.push.credentialed/server"})
    public void shouldRejectPushCallbackUnauthorizedCredentialed() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.authorization.user.yaml")
    @ScriptProperty({"authorization 1L", "serverAddress \"zilla://streams/north_a2a_server\""})
    @Specification({
        "${app}/push.callback.credentialed/client",
        "${app}/push.notification/server",
        "${net}/discover.create.push.credentialed/server"})
    public void shouldOpenReverseStreamOnCredentialedPushCallback() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.authorization.regrace.yaml")
    @ScriptProperty("authorization 1L")
    @Specification({
        "${app}/create.push.token.only/client",
        "${net}/discover.create.push.credentialed/server"})
    public void shouldCreatePushAfterReExchange() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.authorization.rejected.yaml")
    @ScriptProperty("authorization 1L")
    @Specification({
        "${app}/create.push.credentials.rejected/client",
        "${net}/discover.create.push.card.only.authorized/server"})
    public void shouldRejectCreatePushWhenCredentialsExchangeRejected() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/push.callback.scheme.mismatch/client",
        "${net}/discover.push.callback/server"})
    public void shouldRejectPushCallbackSchemeMismatch() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/push.callback.scheme.missing/client",
        "${net}/discover.push.callback/server"})
    public void shouldRejectPushCallbackSchemeMissing() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/push.callback.authority.mismatch/client",
        "${net}/discover.push.callback/server"})
    public void shouldRejectPushCallbackAuthorityMismatch() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/push.callback.port.mismatch/client",
        "${net}/discover.push.callback/server"})
    public void shouldRejectPushCallbackPortMismatch() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/push.callback.authority.missing/client",
        "${net}/discover.push.callback/server"})
    public void shouldRejectPushCallbackAuthorityMissing() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/push.callback.path.mismatch/client",
        "${net}/discover.push.callback/server"})
    public void shouldRejectPushCallbackPathMismatch() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/push.callback.unknown/client"})
    public void shouldRejectPushCallbackUnknown() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/push.callback.oversized/client"})
    public void shouldRejectPushCallbackOversized() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @Specification({
        "${app}/create.push.oversized/client"})
    public void shouldRejectCreatePushOversized() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.yaml")
    @ScriptProperty("serverAddress \"zilla://streams/north_a2a_server\"")
    @Specification({
        "${app}/push.callback.default.port/client",
        "${app}/push.notification/server",
        "${net}/discover.push.callback/server"})
    public void shouldOpenReverseStreamOnPushCallbackWithDefaultPort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.port.yaml")
    @ScriptProperty("serverAddress \"zilla://streams/north_a2a_server\"")
    @Specification({
        "${app}/push.callback.default.port.omitted/client",
        "${app}/push.notification/server",
        "${net}/discover.push.callback.port/server"})
    public void shouldOpenReverseStreamOnPushCallbackWithDefaultPortOmitted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.authorization.literal.yaml")
    @Specification({
        "${app}/create.push.token.only/client",
        "${net}/discover.create.push.credentialed.fixed/server"})
    public void shouldCreatePushCredentialedFixed() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.push.authorization.literal.user.yaml")
    @ScriptProperty("authorization 1L")
    @Specification({
        "${app}/create.push.token.only/client",
        "${net}/discover.create.push.credentialed.fixed.authorized/server"})
    public void shouldCreatePushCredentialedFixedWhenGuardAuthorizes() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.authorization.refused.yaml")
    @ScriptProperty("authorization 1L")
    @Specification({
        "${app}/send.message.authorization.unavailable/client"})
    public void shouldRejectSendMessageWhenAcquireRefused() throws Exception
    {
        k3po.finish();
        awaitDeauthorized(0);
    }

    @Test
    @Configuration("client.authorization.refused.yaml")
    @Specification({
        "${app}/send.message/client",
        "${net}/discover.send.message/server"})
    public void shouldSendMessageWithoutCredentialsWhenAnonymousAndAcquireRefused() throws Exception
    {
        k3po.finish();
        awaitDeauthorized(0);
    }
}
