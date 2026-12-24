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

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.rules.RuleChain.outerRule;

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

public class A2aProxyIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/a2a/streams/application")
        .addScriptRoot("cache", "io/aklivity/zilla/specs/binding/a2a/streams/cache");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configurationRoot("io/aklivity/zilla/specs/binding/a2a/config")
        .external("app1")
        .external("app2")
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    @Test
    @Configuration("proxy.metrics.yaml")
    @Specification({
        "${app}/send.message/client",
        "${app}/send.message/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRecordSendMessageMetric() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.message/client",
        "${app}/send.message/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.message.extensions/client",
        "${app}/send.message.extensions/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageExtensions() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.message.task/client",
        "${app}/send.message.task/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.message.100k/client",
        "${app}/send.message.100k/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessage100k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.streaming.message/client",
        "${app}/send.streaming.message/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendStreamingMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.streaming.message.100k/client",
        "${app}/send.streaming.message.100k/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendStreamingMessage100k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.streaming.message.aborted/client",
        "${app}/send.streaming.message.aborted/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldAbortSendStreamingMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.task/client",
        "${app}/get.task.redirect/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRedirectGetTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.task/client",
        "${app}/get.task/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldGetTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.task.not.found/client",
        "${app}/get.task.not.found/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRejectGetTaskNotFound() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/list.tasks/client",
        "${app}/list.tasks/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldListTasks() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/cancel.task/client",
        "${app}/cancel.task/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldCancelTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/cancel.task.not.cancelable/client",
        "${app}/cancel.task.not.cancelable/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRejectCancelTaskNotCancelable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/subscribe.to.task/client",
        "${app}/subscribe.to.task/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSubscribeToTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/subscribe.to.task.terminal.unsupported/client",
        "${app}/subscribe.to.task.terminal.unsupported/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRejectSubscribeToTaskTerminal() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/create.task.push.notification.config/client",
        "${app}/create.task.push.notification.config/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldCreateTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.task.push.notification.config/client",
        "${app}/get.task.push.notification.config/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldGetTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/list.task.push.notification.configs/client",
        "${app}/list.task.push.notification.configs/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldListTaskPushNotificationConfigs() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/delete.task.push.notification.config/client",
        "${app}/delete.task.push.notification.config/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldDeleteTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/extension.required/client",
        "${app}/extension.required/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRejectExtensionRequired() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/version.unsupported/client",
        "${app}/version.unsupported/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRejectVersionUnsupported() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.extended.agent.card/client",
        "${app}/get.extended.agent.card/server"})
    @ScriptProperty({"serverAddress \"zilla://streams/app1\"", "authorization 1L"})
    public void shouldGetExtendedAgentCard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.yaml")
    @Specification({
        "${app}/send.message.slug/client",
        "${app}/send.message.slug/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRouteSendMessageByAgent() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.yaml")
    @Specification({
        "${app}/agent.not.found/client"})
    public void shouldRejectAgentNotFound() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.yaml")
    @Specification({
        "${app}/get.agent.card.not.found/client"})
    public void shouldRejectGetAgentCardNotFound() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.yaml")
    @Specification({
        "${app}/invalid.params/client"})
    public void shouldRejectAgentRequiredWithoutDefaultRoute() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.guarded.yaml")
    @Specification({
        "${app}/forbidden.bearer/client"})
    public void shouldRejectForbiddenAgent() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.guarded.yaml")
    @Specification({
        "${app}/get.agent.card.forbidden/client"})
    public void shouldRejectForbiddenGetAgentCard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.guarded.yaml")
    @Specification({
        "${app}/create.task.push.notification.config.guarded/client",
        "${app}/create.task.push.notification.config.guarded/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app2\"")
    public void shouldCreateTaskPushNotificationConfigByAgentWithoutSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.guarded.yaml")
    @Specification({
        "${app}/get.task.push.notification.config.guarded/client",
        "${app}/get.task.push.notification.config.guarded/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app2\"")
    public void shouldGetTaskPushNotificationConfigByAgentWithoutSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.guarded.yaml")
    @Specification({
        "${app}/list.task.push.notification.configs.guarded/client",
        "${app}/list.task.push.notification.configs.guarded/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app2\"")
    public void shouldListTaskPushNotificationConfigsByAgentWithoutSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.guarded.yaml")
    @Specification({
        "${app}/delete.task.push.notification.config.guarded/client",
        "${app}/delete.task.push.notification.config.guarded/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app2\"")
    public void shouldDeleteTaskPushNotificationConfigByAgentWithoutSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.guarded.yaml")
    @Specification({
        "${app}/push.notification.guarded/client",
        "${app}/push.notification.guarded/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app2\"")
    public void shouldPushNotificationByAgentWithoutSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.guarded.yaml")
    @Specification({
        "${app}/push.notification.attach.guarded/client",
        "${app}/push.notification.attach.guarded/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app2\"")
    public void shouldAttachPushNotificationWithSessionWithoutRole() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.guarded.yaml")
    @Specification({
        "${app}/create.task.push.notification.config.guarded.forbidden/client"})
    public void shouldRejectCreateTaskPushNotificationConfigWithSessionWithoutRole() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.guarded.yaml")
    @Specification({
        "${app}/get.task.push.notification.config.guarded.forbidden/client"})
    public void shouldRejectGetTaskPushNotificationConfigWithSessionWithoutRole() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.guarded.yaml")
    @Specification({
        "${app}/list.task.push.notification.configs.guarded.forbidden/client"})
    public void shouldRejectListTaskPushNotificationConfigsWithSessionWithoutRole() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.guarded.yaml")
    @Specification({
        "${app}/delete.task.push.notification.config.guarded.forbidden/client"})
    public void shouldRejectDeleteTaskPushNotificationConfigWithSessionWithoutRole() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.guarded.yaml")
    @Specification({
        "${app}/subscribe.to.task.guarded.forbidden/client"})
    public void shouldRejectSubscribeToTaskWithSessionWithoutRole() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.guarded.yaml")
    @Specification({
        "${app}/subscribe.to.task.guarded.anonymous/client"})
    public void shouldRejectSubscribeToTaskWithoutSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.yaml")
    @Specification({
        "${app}/list.push.notifications.fanout/client",
        "${app}/list.push.notifications.fanout/server"})
    @ScriptProperty({
        "serverAddress \"zilla://streams/app1\"",
        "peerAddress \"zilla://streams/app2\""})
    public void shouldListPushNotificationsFanout() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.yaml")
    @Specification({
        "${app}/list.push.notifications.agent/client",
        "${app}/list.push.notifications.agent/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app2\"")
    public void shouldListPushNotificationsAgent() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.yaml")
    @Specification({
        "${app}/list.push.notifications.route.reset/client",
        "${app}/list.push.notifications.route.reset/server"})
    @ScriptProperty({
        "serverAddress \"zilla://streams/app1\"",
        "peerAddress \"zilla://streams/app2\""})
    public void shouldListPushNotificationsRouteReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/list.push.notifications.reset/client",
        "${app}/list.push.notifications.reset/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldListPushNotificationsReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.yaml")
    @Specification({
        "${app}/list.push.notifications.reset.all/client",
        "${app}/list.push.notifications.reset.all/server"})
    @ScriptProperty({
        "serverAddress \"zilla://streams/app1\"",
        "peerAddress \"zilla://streams/app2\""})
    public void shouldListPushNotificationsResetAll() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.yaml")
    @Specification({
        "${app}/list.push.notifications.agent.not.found/client"})
    public void shouldListPushNotificationsAgentNotFound() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.yaml")
    @Specification({
        "${app}/list.push.notifications.ended/client",
        "${app}/list.push.notifications.ended/server"})
    @ScriptProperty({
        "serverAddress \"zilla://streams/app1\"",
        "peerAddress \"zilla://streams/app2\""})
    public void shouldListPushNotificationsEnded() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.yaml")
    @Specification({
        "${app}/list.push.notifications.upstream.reset/client",
        "${app}/list.push.notifications.upstream.reset/server"})
    @ScriptProperty({
        "serverAddress \"zilla://streams/app1\"",
        "peerAddress \"zilla://streams/app2\""})
    public void shouldListPushNotificationsUpstreamReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/list.push.notifications.window/client",
        "${app}/list.push.notifications.window/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldListPushNotificationsWindow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.yaml")
    @Specification({
        "${app}/list.push.notifications.credit/client",
        "${app}/list.push.notifications.credit/server"})
    @ScriptProperty({
        "serverAddress \"zilla://streams/app1\"",
        "peerAddress \"zilla://streams/app2\""})
    public void shouldListPushNotificationsShareReplyCredit() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.routes.yaml")
    @Specification({
        "${app}/list.push.notifications.rotate/client",
        "${app}/list.push.notifications.rotate/server"})
    @ScriptProperty({
        "serverAddress \"zilla://streams/app1\"",
        "peerAddress \"zilla://streams/app2\""})
    public void shouldListPushNotificationsRotateReplyCredit() throws Exception
    {
        k3po.finish();
    }
}
