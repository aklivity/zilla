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

    private final A2aPushClock clock = new A2aPushClock();

    private final EngineRule engine = new EngineRule()
        .clock(clock)
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configure("zilla.binding.a2a.push.reconnect", "PT0S")
        .configure(A2A_PUSH_ID_NAME, "%s::pushId".formatted(A2aServerIT.class.getName()))
        .configurationRoot("io/aklivity/zilla/specs/binding/a2a/config")
        .external("app0")
        .external("net1")
        .external("net2")
        .aroundStart(k3po::deferStartable)
        .clean();

    private final AtomicInteger deauthorized = new AtomicInteger();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    public static String pushId()
    {
        return "c0ffee00c0ffee00c0ffee00c0ffee00";
    }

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
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/create.task.push.notification.config/client",
        "${app}/push.notification.redirect/server"})
    public void shouldRedirectPushNotification() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.bindings.store.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.bindings/client",
        "${app}/create.task.push.notification.config.subscribe.bindings/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldCreateTaskPushNotificationConfigViaBindings() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.held.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.held/client",
        "${app}/create.task.push.notification.config.subscribe.held/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.binding.a2a.push.lease.ttl", value = "PT0.5S")
    public void shouldKeepIntentAliveWhileEstablishHeld() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.bindings.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.rebound/client",
        "${app}/create.task.push.notification.config.takeover/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldReplaceTaskPushNotificationConfigViaOtherBinding() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.bindings.yaml")
    @Specification({
        "${net}/delete.task.push.notification.config.bindings/client",
        "${app}/delete.task.push.notification.config.subscribe.bindings/server",
        "${net}/push.deliver.surviving/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.binding.a2a.push.delivery.backoff", value = "PT0.05S")
    public void shouldDeleteTaskPushNotificationConfigViaOtherBinding() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.intent.yaml")
    @Specification({
        "${net}/create.task.push.notification.config/client",
        "${app}/create.task.push.notification.config.subscribe/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldCreateTaskPushNotificationConfigAfterIntentLapses() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/create.task.push.notification.config/client",
        "${app}/create.task.push.notification.config.subscribe/server"})
    public void shouldCreateTaskPushNotificationConfig() throws Exception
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
    @Configuration("server.push.allow.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.blocked/client"})
    public void shouldRejectCreateTaskPushNotificationConfigBlocked() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.read.yaml")
    @Specification({
        "${net}/get.task.push.notification.config/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldGetTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.read.yaml")
    @Specification({
        "${net}/list.task.push.notification.configs/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldListTaskPushNotificationConfigs() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.encryption.read.yaml")
    @Specification({
        "${net}/get.task.push.notification.config/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldGetTaskPushNotificationConfigWithEncryption() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.encryption.rotated.yaml")
    @Specification({
        "${net}/get.task.push.notification.config/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldGetTaskPushNotificationConfigWithEncryptionRotated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.encryption.read.yaml")
    @Specification({
        "${net}/list.task.push.notification.configs/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldListTaskPushNotificationConfigsWithEncryption() throws Exception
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
    @Configuration("server.push.delete.yaml")
    @Specification({
        "${net}/delete.task.push.notification.config/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldDeleteTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.guard.push.yaml")
    @Specification({
        "${net}/get.extended.agent.card/client",
        "${app}/get.extended.agent.card.feed/server"})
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
    @Configuration("server.push.store.yaml")
    @Specification({
        "${net}/create.task.push.notification.config/client",
        "${app}/push.deliver/server",
        "${net}/push.deliver/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.binding.a2a.push.delivery.backoff", value = "PT0.05S")
    public void shouldDeliverPush() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.encryption.store.yaml")
    @Specification({
        "${net}/create.task.push.notification.config/client",
        "${app}/push.deliver/server",
        "${net}/push.deliver/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.binding.a2a.push.delivery.backoff", value = "PT0.05S")
    public void shouldDeliverPushWithEncryption() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/create.task.push.notification.config/client",
        "${app}/push.deliver/server",
        "${net}/push.deliver.retry/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    @Configure(name = "zilla.binding.a2a.push.delivery.backoff", value = "PT0.05S")
    public void shouldDeliverPushRetry() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/create.task.push.notification.config/client",
        "${app}/push.deliver/server",
        "${net}/push.deliver.unreachable/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    @Configure(name = "zilla.binding.a2a.push.delivery.backoff", value = "PT0.05S")
    public void shouldDeliverPushUnreachable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/create.task.push.notification.config/client",
        "${app}/push.deliver.ordered/server",
        "${net}/push.deliver.ordered/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    @Configure(name = "zilla.binding.a2a.push.delivery.backoff", value = "PT0.05S")
    public void shouldDeliverPushOrdered() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/create.task.push.notification.config/client",
        "${app}/push.deliver.100k/server",
        "${net}/push.deliver.100k/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    @Configure(name = "zilla.binding.a2a.push.delivery.backoff", value = "PT0.05S")
    public void shouldDeliverPush100k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.replay.yaml")
    @Specification({
        "${app}/push.replay/server",
        "${net}/push.deliver/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.binding.a2a.push.delivery.backoff", value = "PT0.05S")
    public void shouldReplayPush() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.replay.resume.yaml")
    @Specification({
        "${app}/push.replay.resume/server",
        "${net}/push.deliver/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.binding.a2a.push.delivery.backoff", value = "PT0.05S")
    public void shouldReplayPushByResume() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.replay.refused.yaml")
    @Specification({
        "${app}/push.replay.refused/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldRefusePushReplayWithoutPushIdOrResume() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.replay.refused.yaml")
    @Specification({
        "${app}/push.replay.gone/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldRemovePushRegistrationWhenGone() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.replay.yaml")
    @Specification({
        "${app}/push.notification.terminal.unsupported/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.binding.a2a.push.delivery.backoff", value = "PT0.05S")
    public void shouldReplayPushTerminalUnsupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.replay.yaml")
    @Specification({
        "${app}/push.replay.retry/server",
        "${net}/push.deliver/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.binding.a2a.push.delivery.backoff", value = "PT0.05S")
    public void shouldReplayPushRetry() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.store.resume.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.delete/client",
        "${app}/create.task.push.notification.config.delete/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldDeletePersistedTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.store.resume.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.delete/client",
        "${app}/create.task.push.notification.config.delete.redirect/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldRedirectDeleteOfPersistedTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.store.resume.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.delete/client",
        "${app}/create.task.push.notification.config.delete.stalled/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.binding.a2a.push.delete.timeout", value = "PT0.3S")
    public void shouldAbortPushDeleteWhenTargetGrantsNoCredit() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.fanout.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.fanout/client",
        "${app}/push.deliver.fanout/server",
        "${net}/push.deliver.fanout/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.binding.a2a.push.delivery.backoff", value = "PT0.05S")
    public void shouldDeliverPushFanout() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.internal/client",
        "${app}/push.deliver.blocked.resolved/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    @Configure(name = "zilla.binding.a2a.push.delivery.backoff", value = "PT0.05S")
    public void shouldDeliverPushBlockedResolved() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.graceful.yaml")
    @Specification({
        "${net}/create.task.push.notification.config/client",
        "${app}/create.task.push.notification.config.subscribe/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldReleasePushOwnershipOnShutdown() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.takeover.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.takeover/client",
        "${app}/create.task.push.notification.config.takeover/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.binding.a2a.push.lease.ttl", value = "PT0.6S")
    public void shouldTakeOverPushOwnership() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.adopt.yaml")
    @Specification({
        "${app}/push.subscribe/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.binding.a2a.push.lease.ttl", value = "PT3S")
    @Configure(name = "zilla.binding.a2a.push.lease.retry", value = "PT0.05S")
    public void shouldAdoptPushRosterAfterOwnerExpires() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.orphan.yaml")
    @Specification({
        "${app}/push.subscribe/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.binding.a2a.push.lease.ttl", value = "PT3S")
    @Configure(name = "zilla.binding.a2a.push.lease.retry", value = "PT0.05S")
    public void shouldAdoptOrphanedWorkerRoster() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.changed.yaml")
    @Specification({
        "${app}/push.subscribe/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-2")
    @Configure(name = "zilla.binding.a2a.push.lease.ttl", value = "PT3S")
    @Configure(name = "zilla.binding.a2a.push.lease.retry", value = "PT0.05S")
    public void shouldAdoptRosterOfChangedInstanceId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.returning.yaml")
    @Specification({
        "${net}/get.task.push.notification.config/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.binding.a2a.push.lease.ttl", value = "PT3S")
    @Configure(name = "zilla.binding.a2a.push.lease.retry", value = "PT0.05S")
    public void shouldStartEmptyWhenRosterLocked() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.read.yaml")
    @Specification({
        "${net}/get.task.push.notification.config.slug/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldGetTaskPushNotificationConfigSlug() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.read.yaml")
    @Specification({
        "${net}/get.task.push.notification.config.not.found/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldRejectGetTaskPushNotificationConfigNotFound() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.encryption.unrevealable.yaml")
    @Specification({
        "${net}/get.task.push.notification.config.not.found/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldRejectGetTaskPushNotificationConfigUnrevealable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.read.yaml")
    @Specification({
        "${net}/list.task.push.notification.configs.empty/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldListTaskPushNotificationConfigsEmpty() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.read.yaml")
    @Specification({
        "${net}/list.task.push.notification.configs.page.first/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldListTaskPushNotificationConfigsFirstPage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.read.yaml")
    @Specification({
        "${net}/list.task.push.notification.configs.page.last/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldListTaskPushNotificationConfigsLastPage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.read.yaml")
    @Specification({
        "${net}/list.task.push.notification.configs.invalid.page/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldRejectListTaskPushNotificationConfigsInvalidPage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.get/client",
        "${app}/create.task.push.notification.config.subscribe/server"})
    public void shouldGetCreatedTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.principal.yaml")
    @Specification({
        "${net}/push.principal.get.owner/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldPushPrincipalGetOwner() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.principal.yaml")
    @Specification({
        "${net}/push.principal.get.other/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldPushPrincipalGetOther() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.principal.yaml")
    @Specification({
        "${net}/push.principal.list.owner/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldPushPrincipalListOwner() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.principal.yaml")
    @Specification({
        "${net}/push.principal.list.other/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldPushPrincipalListOther() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.principal.yaml")
    @Specification({
        "${net}/push.principal.get.legacy/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldPushPrincipalGetLegacy() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.principal.yaml")
    @Specification({
        "${net}/push.principal.get.legacy.open/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldPushPrincipalGetLegacyOpen() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.principal.yaml")
    @Specification({
        "${net}/push.principal.get.unguarded/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldPushPrincipalGetUnguarded() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.principal.yaml")
    @Specification({
        "${net}/push.principal.delete.other/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldPushPrincipalDeleteOther() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.principal.delete.yaml")
    @Specification({
        "${net}/push.principal.delete.owner/client"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldPushPrincipalDeleteOwner() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.principal.create.yaml")
    @Specification({
        "${net}/push.principal.create.other/client",
        "${app}/push.principal.create/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldPushPrincipalCreateOther() throws Exception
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
    @Configuration("server.guard.push.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.secured/client",
        "${app}/create.task.push.notification.config.subscribe.secured/server"})
    public void shouldCreateTaskPushNotificationConfigSecuredWithServerSubscribe() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.create.failed.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.task.not.found/client",
        "${app}/create.task.push.notification.config.task.not.found/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldRejectCreateTaskPushNotificationConfigTaskNotFound() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.create.unsupported.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.subscribe.unsupported/client",
        "${app}/create.task.push.notification.config.subscribe.unsupported/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldRejectCreateTaskPushNotificationConfigSubscribeUnsupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.principal.create.denied.yaml")
    @Specification({
        "${net}/push.principal.create.denied/client",
        "${app}/create.task.push.notification.config.task.not.found.guarded/server"})
    @ScriptProperty("authorization 1L")
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldRejectPushPrincipalCreateDenied() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/create.task.push.notification.config/client",
        "${app}/create.task.push.notification.config.subscribe.aborted/server"})
    @Configure(name = "zilla.binding.a2a.push.delivery.backoff", value = "PT0.05S")
    public void shouldCreateTaskPushNotificationConfigSubscribeAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.joined.denied/client",
        "${app}/create.task.push.notification.config.joined.denied/server"})
    public void shouldRejectCreateTaskPushNotificationConfigJoinedDenied() throws Exception
    {
        k3po.finish();
    }








    @Test
    @Configuration("server.guard.push.yaml")
    @Specification({
        "${net}/push.deliver.secured/client",
        "${app}/push.deliver.secured/server",
        "${net}/push.deliver/server"})
    @Configure(name = "zilla.engine.host.resolver", value = HOST_RESOLVER)
    @Configure(name = "zilla.binding.a2a.push.delivery.backoff", value = "PT0.05S")
    public void shouldDeliverPushAfterCallerSessionReleased() throws Exception
    {
        k3po.finish();
        awaitDeauthorized(1);
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/send.message.inline.push/client",
        "${app}/send.message.inline.push/server"})
    public void shouldSendMessageInlinePush() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/send.message.inline.push/client",
        "${app}/send.message.inline.push.resume/server"})
    public void shouldSendMessageInlinePushResume() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.encryption.exit.yaml")
    @Specification({
        "${net}/send.message.inline.push/client",
        "${app}/send.message.inline.push/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldSendMessageInlinePushWithEncryption() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/send.message.inline.push.split/client",
        "${app}/send.message.inline.push.split/server"})
    public void shouldSendMessageInlinePushSplit() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/send.message.inline.push/client",
        "${app}/send.message.inline.push.window/server"})
    public void shouldSendMessageInlinePushWindow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/send.message.inline.push.empty/client",
        "${app}/send.message.inline.push.empty/server"})
    public void shouldSendMessageInlinePushEmpty() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/send.message.inline.push.message.only/client",
        "${app}/send.message.inline.push.message.only/server"})
    public void shouldSendMessageInlinePushMessageOnly() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/send.streaming.message.inline.push/client",
        "${app}/send.streaming.message.inline.push/server"})
    public void shouldSendStreamingMessageInlinePush() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.guard.push.yaml")
    @Specification({
        "${net}/send.message.inline.push.secured/client",
        "${app}/send.message.inline.push.secured/server"})
    public void shouldSendMessageInlinePushSecured() throws Exception
    {
        k3po.finish();
    }


    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/send.message.inline.push.too.large/client",
        "${app}/send.message.inline.push.too.large/server"})
    @Configure(name = "zilla.engine.buffer.slot.capacity", value = "1024")
    public void shouldRejectSendMessageInlinePushTooLarge() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/send.message.inline.push.streamed/client",
        "${app}/send.message.inline.push.streamed/server"})
    public void shouldRejectSendMessageInlinePushStreamed() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/send.message.push.large/client",
        "${app}/send.message.push.large/server"})
    @Configure(name = "zilla.engine.buffer.slot.capacity", value = "1024")
    public void shouldSendMessagePushLarge() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.allow.yaml")
    @Specification({
        "${net}/send.message.inline.push.blocked/client"})
    public void shouldSendMessageInlinePushBlocked() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/send.message.inline.push.invalid/client"})
    public void shouldSendMessageInlinePushInvalid() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.inline.unsupported.yaml")
    @Specification({
        "${net}/send.message.inline.push.subscribe.denied/client",
        "${app}/send.message.inline.push.subscribe.denied/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldSendMessageInlinePushSubscribeDenied() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/send.message.inline.push.aborted/client",
        "${app}/send.message.inline.push.aborted/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldSendMessageInlinePushAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.offer.yaml")
    @Specification({
        "${app}/push.offer/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldAttachPushOffer() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/push.offer.refused/client",
        "${app}/push.offer.refused/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.engine.timer.wheel.tick.millis", value = "1")
    @Configure(name = "zilla.binding.a2a.push.reconnect", value = "PT30S")
    public void shouldBackOffRefusedPushOffer() throws Exception
    {
        clock.freeze();
        k3po.start();
        k3po.awaitBarrier("REFUSED_1");
        clock.advanceBy(60L);
        k3po.awaitBarrier("REFUSED_2");
        clock.advanceBy(110L);
        k3po.awaitBarrier("REFUSED_3");
        clock.advanceBy(75L);
        k3po.awaitBarrier("TASK_DONE");
        clock.advanceBy(150L);
        k3po.finish();
    }

    @Test
    @Configuration("server.push.exit.yaml")
    @Specification({
        "${net}/get.task/client",
        "${app}/push.offer.lost/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.engine.timer.wheel.tick.millis", value = "1")
    @Configure(name = "zilla.binding.a2a.push.reconnect", value = "PT30S")
    public void shouldReconnectLostPushOffer() throws Exception
    {
        clock.freeze();
        k3po.start();
        k3po.awaitBarrier("REFUSED_1");
        clock.advanceBy(60L);
        k3po.awaitBarrier("REFUSED_2");
        clock.advanceBy(110L);
        k3po.awaitBarrier("LOST");
        clock.advanceBy(60L);
        k3po.finish();
    }

    @Test
    @Configuration("server.push.member.yaml")
    @Specification({})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldRegisterPushMember() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.member.join.yaml")
    @Specification({})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldJoinPushMembers() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.rebalance.yaml")
    @Specification({
        "${app}/push.subscribe/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.binding.a2a.push.rebalance.interval", value = "PT60S")
    public void shouldStealPushRegistration() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.rebalance.dangling.yaml")
    @Specification({
        "${app}/push.subscribe/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.binding.a2a.push.rebalance.interval", value = "PT0.1S")
    public void shouldStealPastDanglingRosterEntry() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.rebalance.balanced.yaml")
    @Specification({
        })
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.binding.a2a.push.rebalance.interval", value = "PT0.2S")
    public void shouldKeepPushRegistrationsBalanced() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.rebalance.disabled.yaml")
    @Specification({
        })
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.binding.a2a.push.rebalance.interval", value = "PT0S")
    public void shouldNotRebalancePushRegistrationsWhenDisabled() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.rebalance.ticks.yaml")
    @Specification({
        "${app}/push.rebalance/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    @Configure(name = "zilla.binding.a2a.push.rebalance.interval", value = "PT0.2S")
    public void shouldStealPushRegistrationsOnEachTick() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.push.takeover.yaml")
    @Specification({
        "${net}/create.task.push.notification.config.takeover/client",
        "${app}/create.task.push.notification.config.takeover/server"})
    @Configure(name = "zilla.engine.node.instance.id", value = "node-1")
    public void shouldSurrenderPushOwnershipOnOwnerChange() throws Exception
    {
        k3po.finish();
    }
}
