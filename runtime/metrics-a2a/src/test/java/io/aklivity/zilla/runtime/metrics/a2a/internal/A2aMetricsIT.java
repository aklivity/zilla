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
package io.aklivity.zilla.runtime.metrics.a2a.internal;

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

public class A2aMetricsIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/a2a/streams/application");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configurationRoot("io/aklivity/zilla/specs/metrics/a2a/config")
        .external("app1")
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    @Test
    @Configuration("send.message.yaml")
    @Specification({
        "${app}/send.message.task/client",
        "${app}/send.message.task/server" })
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRecordSendMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("send.message.attributes.yaml")
    @Specification({
        "${app}/send.message.task/client",
        "${app}/send.message.task/server" })
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRecordSendMessageAttributes() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("send.streaming.message.failed.yaml")
    @Specification({
        "${app}/send.streaming.message.failed/client",
        "${app}/send.streaming.message.failed/server" })
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRecordSendStreamingMessageFailed() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("send.streaming.message.aborted.yaml")
    @Specification({
        "${app}/send.streaming.message.aborted/client",
        "${app}/send.streaming.message.aborted/server" })
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRecordSendStreamingMessageAborted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("send.message.input.required.yaml")
    @Specification({
        "${app}/send.message.task.input.required/client",
        "${app}/send.message.task.input.required/server" })
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRecordSendMessageInputRequired() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("send.streaming.message.completed.yaml")
    @Specification({
        "${app}/send.streaming.message/client",
        "${app}/send.streaming.message/server" })
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRecordSendStreamingMessageCompleted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("send.streaming.message.canceled.yaml")
    @Specification({
        "${app}/send.streaming.message.canceled/client",
        "${app}/send.streaming.message.canceled/server" })
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRecordSendStreamingMessageCanceled() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("send.streaming.message.rejected.yaml")
    @Specification({
        "${app}/send.streaming.message.rejected/client",
        "${app}/send.streaming.message.rejected/server" })
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRecordSendStreamingMessageRejected() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("send.streaming.message.input.required.yaml")
    @Specification({
        "${app}/send.streaming.message.input.required/client",
        "${app}/send.streaming.message.input.required/server" })
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRecordSendStreamingMessageInputRequired() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cancel.task.yaml")
    @Specification({
        "${app}/cancel.task/client",
        "${app}/cancel.task/server" })
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRecordCancelTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("get.task.yaml")
    @Specification({
        "${app}/get.task/client",
        "${app}/get.task/server" })
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRecordGetTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("subscribe.to.task.yaml")
    @Specification({
        "${app}/subscribe.to.task/client",
        "${app}/subscribe.to.task/server" })
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRecordSubscribeToTask() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("forbidden.bearer.yaml")
    @Specification({
        "${app}/forbidden.bearer/client",
        "${app}/forbidden.bearer/server" })
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRecordForbiddenBearerReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("extension.required.yaml")
    @Specification({
        "${app}/extension.required/client",
        "${app}/extension.required/server" })
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldRecordErrorReset() throws Exception
    {
        k3po.finish();
    }
}
