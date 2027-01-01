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
package io.aklivity.zilla.runtime.binding.a2a.http.internal.stream;

import static io.aklivity.zilla.runtime.binding.a2a.http.internal.A2aHttpConfigurationTest.A2A_HTTP_TASK_ID_NAME;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_BUFFER_SLOT_CAPACITY;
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

public class A2aHttpProxyIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/a2a/http/streams/a2a")
        .addScriptRoot("http", "io/aklivity/zilla/specs/binding/a2a/http/streams/http");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configure(ENGINE_BUFFER_SLOT_CAPACITY, 8192)
        .configure(A2A_HTTP_TASK_ID_NAME, "%s::taskId".formatted(A2aHttpProxyIT.class.getName()))
        .configurationRoot("io/aklivity/zilla/specs/binding/a2a/http/config")
        .external("http0")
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

    public static String taskId(
        long affinity)
    {
        assert affinity == 0L;
        return "5ca1ab1e-c0de-4a11-5e55-000100000000";
    }

    @Test
    @Configuration("proxy.metrics.yaml")
    @Specification({
        "${app}/get.item/client",
        "${http}/get.item/server"})
    public void shouldRecordSendMessageMetric() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.item/client",
        "${http}/get.item/server"})
    public void shouldGetItem() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.item.100k/client",
        "${http}/get.item.100k/server"})
    public void shouldGetItem100k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.item.error/client",
        "${http}/get.item.error/server"})
    public void shouldFailGetItemOnError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.item.aborted/client",
        "${http}/get.item.aborted/server"})
    public void shouldAbortGetItemOnHttpAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.unresolved.yaml")
    @Specification({
        "${app}/get.item.unresolved/client"})
    public void shouldRejectGetItemWhenExpressionUnresolved() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.guarded.yaml")
    @Specification({
        "${app}/get.item.forbidden/client"})
    public void shouldRejectGetItemWhenForbidden() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.credentials.yaml")
    @ScriptProperty("authorization 1L")
    @Specification({
        "${app}/get.item.credentials/client",
        "${http}/get.item.credentials/server"})
    public void shouldInjectCredentials() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/create.item/client",
        "${http}/create.item/server"})
    public void shouldCreateItem() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/search.items/client",
        "${http}/search.items/server"})
    public void shouldSearchItems() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/intent.no.match/client"})
    public void shouldRejectWhenIntentNoMatch() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/args.missing.input.required/client"})
    public void shouldRequireInputWhenArgumentsMissing() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/args.invalid.input.required/client"})
    public void shouldRequireInputWhenArgumentsInvalid() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/input.required.followup.valid/client",
        "${http}/get.item/server"})
    public void shouldCompleteInputRequiredFollowup() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/input.required.followup.unknown.task/client"})
    public void shouldRejectFollowupWhenTaskUnknown() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.card.yaml")
    @Specification({
        "${app}/card.generated/client"})
    public void shouldGenerateAgentCard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.card.streaming.disabled.yaml")
    @Specification({
        "${app}/card.streaming.disabled/client"})
    public void shouldGenerateAgentCardWithoutStreaming() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.sse.yaml")
    @Specification({
        "${app}/stream.sse/client",
        "${http}/stream.sse/server"})
    public void shouldStreamServerSentEvents() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.sse.yaml")
    @Specification({
        "${app}/send.sse.unsupported/client",
        "${http}/send.sse.unsupported/server"})
    public void shouldRejectSendOnServerSentEvents() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.task.unsupported/client"})
    public void shouldRejectGetTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/create.task.push.notification.config.unsupported/client"})
    public void shouldRejectCreateTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.task.push.notification.config.unsupported/client"})
    public void shouldRejectGetTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/list.task.push.notification.configs.unsupported/client"})
    public void shouldRejectListTaskPushNotificationConfigs() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/delete.task.push.notification.config.unsupported/client"})
    public void shouldRejectDeleteTaskPushNotificationConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.extended.agent.card.unsupported/client"})
    public void shouldRejectGetExtendedAgentCard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.item.text/client",
        "${http}/get.item.text/server"})
    public void shouldGetTextItem() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.item.file/client",
        "${http}/get.item.file/server"})
    public void shouldGetFileItem() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/get.item.empty/client",
        "${http}/get.item.empty/server"})
    public void shouldGetEmptyItem() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.message.config.unsupported/client"})
    public void shouldRejectSendMessageConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.yaml")
    @Specification({
        "${app}/send.streaming.message.config.unsupported/client"})
    public void shouldRejectSendStreamingMessageConfig() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.credentials.acquire.yaml")
    @ScriptProperty("authorization 1L")
    @Specification({
        "${app}/get.item.credentials/client",
        "${http}/get.item.credentials/server"})
    public void shouldInjectCredentialsAcquired() throws Exception
    {
        k3po.finish();
        awaitDeauthorized(1);
    }

    @Test
    @Configuration("proxy.credentials.acquire.yaml")
    @ScriptProperty("authorization 1L")
    @Specification({
        "${app}/get.item.credentials.repeated/client",
        "${http}/get.item.credentials.repeated/server"})
    public void shouldInjectCredentialsAcquiredRepeatedly() throws Exception
    {
        k3po.finish();
        awaitDeauthorized(2);
    }

    @Test
    @Configuration("proxy.credentials.limited.yaml")
    @ScriptProperty("authorization 1L")
    @Specification({
        "${app}/get.item.credentials.reset/client",
        "${http}/get.item.credentials/server"})
    public void shouldReleaseSessionWhenResetWhileAcquiring() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("proxy.credentials.refused.yaml")
    @ScriptProperty("authorization 1L")
    @Specification({
        "${app}/get.item.credentials/client"})
    public void shouldRejectGetItemWhenAcquireRefused() throws Exception
    {
        k3po.finish();
        awaitDeauthorized(0);
    }

    @Test
    @Configuration("proxy.credentials.refused.yaml")
    @Specification({
        "${app}/get.item/client",
        "${http}/get.item/server"})
    public void shouldGetItemWithoutCredentialsWhenAnonymousAndAcquireRefused() throws Exception
    {
        k3po.finish();
        awaitDeauthorized(0);
    }
}
