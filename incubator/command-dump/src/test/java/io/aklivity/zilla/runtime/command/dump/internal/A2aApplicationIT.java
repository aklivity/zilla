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
        "${app}/agent.card/client",
        "${app}/agent.card/server",
    })
    public void shouldDissectAgentCard() throws Exception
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
        "${app}/stream.message/client",
        "${app}/stream.message/server",
    })
    public void shouldDissectStreamMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/tasks.get/client",
        "${app}/tasks.get/server",
    })
    public void shouldDissectTasksGet() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/tasks.list/client",
        "${app}/tasks.list/server",
    })
    public void shouldDissectTasksList() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/tasks.cancel/client",
        "${app}/tasks.cancel/server",
    })
    public void shouldDissectTasksCancel() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/tasks.subscribe/client",
        "${app}/tasks.subscribe/server",
    })
    public void shouldDissectTasksSubscribe() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/push.config.create/client",
        "${app}/push.config.create/server",
    })
    public void shouldDissectPushConfigCreate() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/push.config.get/client",
        "${app}/push.config.get/server",
    })
    public void shouldDissectPushConfigGet() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/push.config.list/client",
        "${app}/push.config.list/server",
    })
    public void shouldDissectPushConfigList() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/push.config.delete/client",
        "${app}/push.config.delete/server",
    })
    public void shouldDissectPushConfigDelete() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/extended.agent.card/client",
        "${app}/extended.agent.card/server",
    })
    public void shouldDissectExtendedAgentCard() throws Exception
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
