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
package io.aklivity.zilla.runtime.command.dump.internal;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.rules.RuleChain.outerRule;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;

import io.aklivity.k3po.runtime.junit.annotation.Specification;
import io.aklivity.k3po.runtime.junit.rules.K3poRule;
import io.aklivity.zilla.runtime.command.dump.internal.test.DumpRule;

public class A2aApplicationIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("app", "io/aklivity/zilla/runtime/command/dump/binding/a2a/streams/application");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final DumpRule dump = new DumpRule()
        .labels("test", "app0", "a2a", "server")
        .bindings("test.app0", "test.a2a", "test.server", "test.0", "test.0");

    @Rule
    public final TestRule chain = outerRule(dump).around(k3po).around(timeout);

    @Test
    @Specification({
        "${app}/get.agent.card/client",
        "${app}/get.agent.card/server",
    })
    public void shouldDissectGetAgentCard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message/client",
        "${app}/send.message/server",
    })
    public void shouldDissectSendMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.message.reply.to/client",
        "${app}/send.message.reply.to/server",
    })
    public void shouldDissectSendMessageReplyTo() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/send.streaming.message/client",
        "${app}/send.streaming.message/server",
    })
    public void shouldDissectSendStreamingMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/get.task/client",
        "${app}/get.task/server",
    })
    public void shouldDissectGetTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/list.tasks/client",
        "${app}/list.tasks/server",
    })
    public void shouldDissectListTasks() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/cancel.task/client",
        "${app}/cancel.task/server",
    })
    public void shouldDissectCancelTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/subscribe.to.task/client",
        "${app}/subscribe.to.task/server",
    })
    public void shouldDissectSubscribeToTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/create.task.push.notification.config/client",
        "${app}/create.task.push.notification.config/server",
    })
    public void shouldDissectCreateTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/create.task.push.notification.config.reply.to/client",
        "${app}/create.task.push.notification.config.reply.to/server",
    })
    public void shouldDissectCreateTaskPushNotificationConfigReplyTo() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/get.task.push.notification.config/client",
        "${app}/get.task.push.notification.config/server",
    })
    public void shouldDissectGetTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/list.task.push.notification.configs/client",
        "${app}/list.task.push.notification.configs/server",
    })
    public void shouldDissectListTaskPushNotificationConfigs() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/delete.task.push.notification.config/client",
        "${app}/delete.task.push.notification.config/server",
    })
    public void shouldDissectDeleteTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/delete.task.push.notification.config.reply.to/client",
        "${app}/delete.task.push.notification.config.reply.to/server",
    })
    public void shouldDissectDeleteTaskPushNotificationConfigReplyTo() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/get.extended.agent.card/client",
        "${app}/get.extended.agent.card/server",
    })
    public void shouldDissectGetExtendedAgentCard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/push.notification/client",
        "${app}/push.notification/server",
    })
    public void shouldDissectPushNotification() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/authorization.request/client",
        "${app}/authorization.request/server",
    })
    public void shouldDissectAuthorizationRequest() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/forbidden.bearer/client",
        "${app}/forbidden.bearer/server",
    })
    public void shouldDissectForbiddenBearer() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/reset.error/client",
        "${app}/reset.error/server",
    })
    public void shouldDissectResetError() throws Exception
    {
        k3po.finish();
    }
}
