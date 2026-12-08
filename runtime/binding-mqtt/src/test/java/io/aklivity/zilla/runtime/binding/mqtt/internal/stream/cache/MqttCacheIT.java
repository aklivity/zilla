/*
 * Copyright 2021-2026 Aklivity Inc.
 *
 * Aklivity licenses this file to you under the Apache License,
 * version 2.0 (the "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at:
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations
 * under the License.
 */
package io.aklivity.zilla.runtime.binding.mqtt.internal.stream.cache;

import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_DRAIN_ON_CLOSE;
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

public class MqttCacheIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("downstream", "io/aklivity/zilla/specs/binding/mqtt/streams/cache/downstream")
        .addScriptRoot("upstream", "io/aklivity/zilla/specs/binding/mqtt/streams/cache/upstream");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configure(ENGINE_DRAIN_ON_CLOSE, false)
        .configurationRoot("io/aklivity/zilla/specs/binding/mqtt/config")
        .external("app1")
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/publish.client.sent.abort.mid.payload/client"})
    public void shouldPublishClientSentAbortMidPayload() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/publish.client.sent.end/client"})
    public void shouldPublishClientSentEnd() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/publish.empty.retained.message/client"})
    public void shouldPublishEmptyRetainedMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/publish.qos0.deliver.many.subscribers/client"})
    public void shouldPublishQos0DeliverManySubscribers() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/publish.qos0.deliver.one.subscriber/client"})
    public void shouldPublishQos0DeliverOneSubscriber() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/publish.qos0.no.subscribers/client"})
    public void shouldPublishQos0NoSubscribers() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/session.connect/client"})
    public void shouldSessionConnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/session.will.message.abort/client"})
    public void shouldSessionWillMessageAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/session.will.message.normal.disconnect/client"})
    public void shouldSessionWillMessageNormalDisconnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/subscribe.client.sent.end/client"})
    public void shouldSubscribeClientSentEnd() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/subscribe.get.retained/client"})
    public void shouldSubscribeGetRetained() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/subscribe.get.retained.replaced/client"})
    public void shouldSubscribeGetRetainedReplaced() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/subscribe.receive.message.multi.level.wildcard/client"})
    public void shouldSubscribeReceiveMessageMultiLevelWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/subscribe.receive.message.single.level.wildcard/client"})
    public void shouldSubscribeReceiveMessageSingleLevelWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/subscribe.shared.round.robin/client"})
    public void shouldSubscribeSharedRoundRobin() throws Exception
    {
        k3po.finish();
    }
}
