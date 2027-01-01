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

import static io.aklivity.zilla.runtime.engine.test.EngineRule.ENGINE_BUFFER_SLOT_CAPACITY_NAME;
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
import io.aklivity.zilla.runtime.engine.test.annotation.Configure;
import io.aklivity.zilla.runtime.engine.test.internal.guard.TestGuardHandler;

public class A2aServerIT
{
    private static final String HOST_RESOLVER =
        "io.aklivity.zilla.runtime.binding.a2a.internal.stream.A2aPushFixtures::resolveHost";

    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("net", "io/aklivity/zilla/specs/binding/a2a/streams/network")
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/a2a/streams/application");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configurationRoot("io/aklivity/zilla/specs/binding/a2a/config")
        .external("app0")
        .external("net1")
        .external("net2")
        .aroundStart(k3po::deferStartable)
        .clean();

    private final AtomicInteger deauthorized = new AtomicInteger();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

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

    @Test
    @Configuration("server.metrics.yaml")
    @Specification({
        "${net}/send.message/client",
        "${app}/send.message/server"})
    public void shouldRecordSendMessageMetric() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.message/client",
        "${app}/send.message/server"})
    public void shouldSendMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.read.yaml")
    @Specification({
        "${net}/send.message/client",
        "${app}/send.message/server"})
    public void shouldSendMessageWithPushSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.message.100k/client",
        "${app}/send.message.100k/server"})
    public void shouldSendMessageWith100k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.message.slug/client",
        "${app}/send.message.slug/server"})
    public void shouldSendMessageToAgent() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.message.task/client",
        "${app}/send.message.task/server"})
    public void shouldSendMessageReturningTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.message.task.failed/client",
        "${app}/send.message.task.failed/server"})
    public void shouldSendMessageReturningTaskFailed() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.message.task.input.required/client",
        "${app}/send.message.task.input.required/server"})
    public void shouldSendMessageReturningTaskInputRequired() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.message.extensions/client",
        "${app}/send.message.extensions/server"})
    public void shouldSendMessageWithExtensions() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/extension.required/client",
        "${app}/extension.required/server"})
    public void shouldRejectMessageRequiringExtension() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/invalid.params/client",
        "${app}/invalid.params/server"})
    public void shouldRejectInvalidParams() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/agent.not.found/client",
        "${app}/agent.not.found/server"})
    public void shouldRejectUnknownAgent() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/unauthorized.bearer/client",
        "${app}/unauthorized.bearer/server"})
    public void shouldRejectUnauthorizedBearer() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/forbidden.bearer/client",
        "${app}/forbidden.bearer/server"})
    public void shouldRejectForbiddenBearer() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/version.missing/client"})
    public void shouldRejectMissingVersion() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/version.unsupported/client"})
    public void shouldRejectUnsupportedVersion() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/parse.error/client"})
    public void shouldRejectParseError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/method.not.found/client"})
    public void shouldRejectMethodNotFound() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.authorization.yaml")
    @Specification({
        "${net}/send.streaming.message.authorization.request/client",
        "${app}/send.streaming.message.authorization.request/server"})
    public void shouldRequestAuthorizationOnSendStreamingMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.authorization.yaml")
    @Specification({
        "${net}/send.streaming.message.authorization.request.alias/client",
        "${app}/send.streaming.message.authorization.request.alias/server"})
    public void shouldAliasTaskIdsOnResumedStream() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.authorization.yaml")
    @Specification({
        "${net}/send.streaming.message.authorization.request.oversize/client",
        "${app}/send.streaming.message.authorization.request.oversize/server"})
    public void shouldAbortResumedStreamOnOversizeEvent() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.authorization.yaml")
    @Specification({
        "${net}/get.task.authorization.request/client",
        "${app}/get.task.authorization.request/server"})
    public void shouldGetTaskWhileAuthorizationRequested() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.authorization.yaml")
    @Specification({
        "${net}/cancel.task.authorization.request/client",
        "${app}/cancel.task.authorization.request/server"})
    public void shouldCancelTaskWhileAuthorizationRequested() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.authorization.yaml")
    @Specification({
        "${net}/send.message.authorization.retry/client",
        "${app}/send.message.authorization.retry/server"})
    public void shouldRetrySendMessageAfterAuthorization() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.authorization.yaml")
    @Specification({
        "${net}/send.message.authorization.request/client",
        "${app}/send.message.authorization.request/server"})
    public void shouldRequestAuthorizationOnSendMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.authorization.timeout.yaml")
    @Specification({
        "${net}/authorization.request.timeout/client",
        "${app}/authorization.request.timeout/server"})
    public void shouldTimeoutAuthorizationRequest() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.authorization.timeout.yaml")
    @Specification({
        "${net}/send.message.authorization.request.timeout/client",
        "${app}/send.message.authorization.request.timeout/server"})
    public void shouldTimeoutAuthorizationRequestOnSendMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.authorization.yaml")
    @Specification({
        "${net}/authorization.callback.unknown/client"})
    public void shouldRejectAuthorizationCallbackUnknown() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.guard.yaml")
    @Specification({
        "${net}/reject.bearer.invalid/client"})
    public void shouldRejectBearerInvalid() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.guard.acquire.yaml")
    @Specification({
        "${net}/reject.bearer.invalid/client"})
    public void shouldRejectBearerInvalidAcquired() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.guard.acquire.yaml")
    @Specification({
        "${net}/get.extended.agent.card.not.configured/client",
        "${app}/get.extended.agent.card.not.configured/server"})
    public void shouldAuthorizeBearerAcquired() throws Exception
    {
        k3po.finish();
        awaitDeauthorized(1);
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/reject.method.not.allowed/client"})
    public void shouldRejectMethodNotAllowed() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.streaming.message/client",
        "${app}/send.streaming.message/server"})
    public void shouldSendStreamingMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.streaming.message.100k/client",
        "${app}/send.streaming.message.100k/server"})
    public void shouldSendStreamingMessageWith100k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.streaming.message.aborted/client",
        "${app}/send.streaming.message.aborted/server"})
    public void shouldAbortSendStreamingMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.streaming.message.client.aborted/client",
        "${app}/send.streaming.message.client.aborted/server"})
    public void shouldDetachSendStreamingMessageOnClientAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.streaming.message.auth.required/client",
        "${app}/send.streaming.message.auth.required/server"})
    public void shouldSendStreamingMessageAuthRequired() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.streaming.message.canceled/client",
        "${app}/send.streaming.message.canceled/server"})
    public void shouldSendStreamingMessageCanceled() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.streaming.message.failed/client",
        "${app}/send.streaming.message.failed/server"})
    public void shouldSendStreamingMessageFailed() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.streaming.message.input.required/client",
        "${app}/send.streaming.message.input.required/server"})
    public void shouldSendStreamingMessageInputRequired() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.streaming.message.rejected/client",
        "${app}/send.streaming.message.rejected/server"})
    public void shouldSendStreamingMessageRejected() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.streaming.message.status.message/client",
        "${app}/send.streaming.message.status.message/server"})
    public void shouldSendStreamingMessageStatusMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/get.task/client",
        "${app}/get.task/server"})
    public void shouldGetTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/get.task.not.found/client",
        "${app}/get.task.not.found/server"})
    public void shouldRejectGetTaskNotFound() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/cancel.task/client",
        "${app}/cancel.task/server"})
    public void shouldCancelTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/cancel.task.not.cancelable/client",
        "${app}/cancel.task.not.cancelable/server"})
    public void shouldRejectCancelTaskNotCancelable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/list.tasks/client",
        "${app}/list.tasks/server"})
    public void shouldListTasks() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/subscribe.to.task/client",
        "${app}/subscribe.to.task/server"})
    public void shouldSubscribeToTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/subscribe.to.task.terminal.unsupported/client",
        "${app}/subscribe.to.task.terminal.unsupported/server"})
    public void shouldRejectSubscribeToTaskTerminal() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.message.push.inline.unsupported/client"})
    public void shouldRejectSendMessagePushInlineUnsupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.streaming.message.push.inline.unsupported/client"})
    public void shouldRejectSendStreamingMessagePushInlineUnsupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.not.supported/client"})
    public void shouldRejectCreateTaskPushNotificationConfigNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/get.task.push.notification.config.not.supported/client"})
    public void shouldRejectGetTaskPushNotificationConfigNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/list.task.push.notification.configs.not.supported/client"})
    public void shouldRejectListTaskPushNotificationConfigsNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/delete.task.push.notification.config.not.supported/client"})
    public void shouldRejectDeleteTaskPushNotificationConfigNotSupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.allow.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.blocked/client"})
    public void shouldRejectCreateTaskPushNotificationConfigBlocked() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.allow.yaml")
    @Specification({
        "${net}/push.create.inline.blocked/client"})
    public void shouldRejectInlinePushConfigBlocked() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.read.yaml")
    @Specification({
        "${net}/get.task.push.notification.config/client"})
    public void shouldGetTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.read.yaml")
    @Specification({
        "${net}/list.task.push.notification.configs/client"})
    public void shouldListTaskPushNotificationConfigs() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/get.task.fragmented/client",
        "${app}/get.task.fragmented/server"})
    public void shouldGetTaskFragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.yaml")
    @Specification({
        "${net}/send.message.fragmented/client",
        "${app}/send.message.fragmented/server"})
    public void shouldSendMessageFragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.guard.push.yaml")
    @Specification({
        "${net}/get.extended.agent.card/client",
        "${app}/get.extended.agent.card/server"})
    public void shouldGetExtendedAgentCard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.guard.yaml")
    @Specification({
        "${net}/get.extended.agent.card.not.configured/client",
        "${app}/get.extended.agent.card.not.configured/server"})
    public void shouldRejectGetExtendedAgentCardNotConfigured() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.read.yaml")
    @Specification({
        "${net}/get.task.push.notification.config.slug/client"})
    public void shouldGetTaskPushNotificationConfigSlug() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.read.yaml")
    @Specification({
        "${net}/get.task.push.notification.config.not.found/client"})
    public void shouldRejectGetTaskPushNotificationConfigNotFound() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.read.yaml")
    @Specification({
        "${net}/list.task.push.notification.configs.empty/client"})
    public void shouldListTaskPushNotificationConfigsEmpty() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.read.yaml")
    @Specification({
        "${net}/list.task.push.notification.configs.page.first/client"})
    public void shouldListTaskPushNotificationConfigsFirstPage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.read.yaml")
    @Specification({
        "${net}/list.task.push.notification.configs.page.last/client"})
    public void shouldListTaskPushNotificationConfigsLastPage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.read.yaml")
    @Specification({
        "${net}/list.task.push.notification.configs.invalid.page/client"})
    public void shouldRejectListTaskPushNotificationConfigsInvalidPage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.principal.yaml")
    @Specification({
        "${net}/push.principal.get.owner/client"})
    public void shouldPushPrincipalGetOwner() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.principal.yaml")
    @Specification({
        "${net}/push.principal.get.other/client"})
    public void shouldPushPrincipalGetOther() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.principal.yaml")
    @Specification({
        "${net}/push.principal.list.owner/client"})
    public void shouldPushPrincipalListOwner() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.principal.yaml")
    @Specification({
        "${net}/push.principal.list.other/client"})
    public void shouldPushPrincipalListOther() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.principal.yaml")
    @Specification({
        "${net}/push.principal.get.unowned/client"})
    public void shouldPushPrincipalGetUnowned() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.principal.yaml")
    @Specification({
        "${net}/push.principal.get.unguarded/client"})
    public void shouldPushPrincipalGetUnguarded() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.principal.yaml")
    @Specification({
        "${net}/push.principal.delete.other/client"})
    public void shouldPushPrincipalDeleteOther() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.principal.delete.yaml")
    @Specification({
        "${net}/push.principal.delete.owner/client",
        "${app}/push.delete/server"})
    @ScriptProperty("authorization 1L")
    public void shouldPushPrincipalDeleteOwner() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.create.principal.yaml")
    @Specification({
        "${net}/push.principal.create.owner/client",
        "${app}/push.create.explicit/server"})
    @ScriptProperty("authorization 1L")
    public void shouldPushPrincipalCreateOwner() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.guard.yaml")
    @Specification({
        "${net}/reject.bearer.missing/client"})
    public void shouldRejectBearerMissing() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.create.yaml")
    @Specification({
        "${net}/create.task.push.notification.config/client",
        "${app}/push.create.explicit/server"})
    public void shouldCreateTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.create.token.only.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.token.only/client",
        "${app}/push.create.explicit/server"})
    public void shouldCreateTaskPushNotificationConfigTokenOnly() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.create.slug.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.slug/client",
        "${app}/push.create.explicit.slug/server"})
    public void shouldCreateTaskPushNotificationConfigSlug() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.create.inline.yaml")
    @Specification({
        "${net}/push.create.inline.send/client",
        "${app}/push.create.inline.send/server"})
    public void shouldCreateTaskPushNotificationConfigInlineSend() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.create.inline.yaml")
    @Specification({
        "${net}/push.create.inline.streaming/client",
        "${app}/push.create.inline.streaming/server"})
    public void shouldCreateTaskPushNotificationConfigInlineStreaming() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.create.denied.yaml")
    @Specification({
        "${net}/push.principal.create.denied/client"})
    public void shouldRejectCreateTaskPushNotificationConfigOwnedByOtherPrincipal() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.create.inline.unbuffered.yaml")
    @Specification({
        "${net}/push.create.inline.unbuffered/client",
        "${app}/push.create.inline.unbuffered/server"})
    public void shouldRejectInlinePushConfigWhenSendIsUnbuffered() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.create.refused.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.not.supported/client",
        "${app}/push.create.refused.unsupported/server"})
    public void shouldRejectCreateTaskPushNotificationConfigRefusedDownstream() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.create.refused.restored.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.not.supported/client",
        "${app}/push.create.refused.unsupported/server"})
    public void shouldRestoreTaskPushNotificationConfigWhenRepeatedCreateRefusedDownstream() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.delete.yaml")
    @Specification({
        "${net}/delete.task.push.notification.config/client",
        "${app}/push.delete/server"})
    public void shouldDeleteTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.delete.fails.yaml")
    @Specification({
        "${net}/push.delete.downstream.fails/client",
        "${app}/push.delete.downstream.fails/server"})
    public void shouldKeepTaskPushNotificationConfigWhenDeleteFailsDownstream() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.event.delivered.yaml")
    @Specification({
        "${net}/push.event.delivered/client",
        "${net}/push.webhook.delivered/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    public void shouldDeliverPushEvent() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.event.slug.yaml")
    @Specification({
        "${net}/push.event.slug/client",
        "${net}/push.webhook.delivered/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    public void shouldDeliverPushEventSlug() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.event.delivered.yaml")
    @Specification({
        "${net}/push.event.fragmented/client",
        "${net}/push.webhook.fragmented/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    public void shouldDeliverPushEventFragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.event.delivered.yaml")
    @Specification({
        "${net}/push.event.delivered/client",
        "${net}/push.webhook.delivered/server"})
    @ScriptProperty("authorization 1L")
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    public void shouldDeliverPushEventAuthorized() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.event.delivered.yaml")
    @Specification({
        "${net}/push.event.delivered/client",
        "${net}/push.webhook.retry/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    @Configure(name = "zilla.binding.a2a.push.delivery.backoff", value = "PT0.05S")
    public void shouldDeliverPushEventRetry() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.event.delivered.yaml")
    @Specification({
        "${net}/push.event.delivered/client",
        "${net}/push.webhook.exhausted/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    @Configure(name = "zilla.binding.a2a.push.delivery.backoff", value = "PT0.05S")
    public void shouldEndPushEventWhenRetriesExhausted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.event.blocked.yaml")
    @Specification({
        "${net}/push.event.delivered/client"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    @Configure(name = "zilla.binding.a2a.push.delivery.backoff", value = "PT30S")
    public void shouldEndPushEventWhenResolvedAddressBlocked() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.event.terminal.yaml")
    @Specification({
        "${net}/push.event.terminal/client",
        "${net}/push.webhook.terminal/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    public void shouldRemovePushConfigAfterTerminalEvent() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.event.token.yaml")
    @Specification({
        "${net}/push.event.delivered/client",
        "${net}/push.webhook.token/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    public void shouldDeliverPushEventTokenOnly() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.protection.create.yaml")
    @Specification({
        "${net}/create.task.push.notification.config/client",
        "${app}/push.create.explicit/server"})
    public void shouldCreateTaskPushNotificationConfigWithProtection() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.protection.create.refused.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.protection.refused/client"})
    public void shouldRejectCreateTaskPushNotificationConfigProtectionRefused() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.protection.read.yaml")
    @Specification({
        "${net}/get.task.push.notification.config/client"})
    public void shouldGetTaskPushNotificationConfigWithProtection() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.protection.read.yaml")
    @Specification({
        "${net}/get.task.push.notification.config.not.found/client"})
    public void shouldRejectGetTaskPushNotificationConfigUnprotected() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.protection.event.yaml")
    @Specification({
        "${net}/push.event.delivered/client",
        "${net}/push.webhook.delivered/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    public void shouldDeliverPushEventWithProtection() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.protection.event.unprotected.yaml")
    @Specification({
        "${net}/push.event.unprotected/client"})
    public void shouldRejectPushEventUnprotected() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.event.unregistered.yaml")
    @Specification({
        "${net}/push.event.unregistered/client"})
    public void shouldRejectPushEventUnregistered() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.event.delivered.yaml")
    @Specification({
        "${net}/push.event.oversized/client"})
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "4096")
    public void shouldRejectPushEventOversized() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.operation.guard.yaml")
    @Specification({
        "${net}/get.task.operation.forbidden/client"})
    public void shouldRejectGetTaskOperationForbidden() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.operation.guard.yaml")
    @Specification({
        "${net}/send.message.operation.guarded/client",
        "${app}/send.message.operation.guarded/server"})
    public void shouldSendMessageOperationGuarded() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.operation.card.guard.yaml")
    @Specification({
        "${net}/get.agent.card.operation.unauthorized/client"})
    public void shouldRejectGetAgentCardOperationUnauthorized() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.operation.card.guard.yaml")
    @Specification({
        "${net}/get.agent.card.operation.guarded/client",
        "${app}/get.agent.card.operation.guarded/server"})
    public void shouldGetAgentCardOperationGuarded() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.operation.guard.yaml")
    @Specification({
        "${net}/get.agent.card.operations.restricted/client",
        "${app}/get.agent.card.operations/server"})
    public void shouldGetAgentCardOperationsRestricted() throws Exception
    {
        k3po.finish();
    }
}
