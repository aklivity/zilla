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
package io.aklivity.zilla.specs.binding.mqtt.streams.cache;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.rules.RuleChain.outerRule;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;

import io.aklivity.k3po.runtime.junit.annotation.Specification;
import io.aklivity.k3po.runtime.junit.rules.K3poRule;

public class CacheUpstreamIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("upstream", "io/aklivity/zilla/specs/binding/mqtt/streams/cache/upstream");

    private final TestRule timeout = new DisableOnDebug(new Timeout(5, SECONDS));

    @Rule
    public final TestRule chain = outerRule(k3po).around(timeout);

    @Test
    @Specification({
        "${upstream}/session.publisher/client",
        "${upstream}/session.publisher/server"})
    public void shouldSessionPublisher() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos1.one.message/client",
        "${upstream}/publish.qos1.one.message/server"})
    public void shouldPublishQos1OneMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos2.exchange.complete/client",
        "${upstream}/publish.qos2.exchange.complete/server"})
    public void shouldPublishQos2ExchangeComplete() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos2.two.topics.one.session/client",
        "${upstream}/publish.qos2.two.topics.one.session/server"})
    public void shouldPublishQos2TwoTopicsOneSession() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos2.stream.abort.republish.in.order/client",
        "${upstream}/publish.qos2.stream.abort.republish.in.order/server"})
    public void shouldPublishQos2StreamAbortRepublishInOrder() throws Exception
    {
        k3po.finish();
    }
}
