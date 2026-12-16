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

public class CacheNetworkIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("network", "io/aklivity/zilla/specs/binding/mqtt/streams/cache/network");

    private final TestRule timeout = new DisableOnDebug(new Timeout(5, SECONDS));

    @Rule
    public final TestRule chain = outerRule(k3po).around(timeout);

    @Test
    @Specification({
        "${network}/publish.qos1.deliver.two.messages.in.order/client",
        "${network}/publish.qos1.deliver.two.messages.in.order/server"})
    public void shouldPublishQos1DeliverTwoMessagesInOrder() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${network}/publish.qos1.deliver.two.messages.in.order.version4/client",
        "${network}/publish.qos1.deliver.two.messages.in.order.version4/server"})
    public void shouldPublishQos1DeliverTwoMessagesInOrderVersion4() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${network}/publish.qos2.deliver.two.messages.in.order/client",
        "${network}/publish.qos2.deliver.two.messages.in.order/server"})
    public void shouldPublishQos2DeliverTwoMessagesInOrder() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${network}/publish.qos1.reject.oversize.message/client",
        "${network}/publish.qos1.reject.oversize.message/server"})
    public void shouldPublishQos1RejectOversizeMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${network}/publish.qos1.deliver.large.message/client",
        "${network}/publish.qos1.deliver.large.message/server"})
    public void shouldPublishQos1DeliverLargeMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${network}/publish.qos1.reject.upstream.failure/client",
        "${network}/publish.qos1.reject.upstream.failure/server"})
    public void shouldPublishQos1RejectUpstreamFailure() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${network}/publish.qos2.reject.oversize.message/client",
        "${network}/publish.qos2.reject.oversize.message/server"})
    public void shouldPublishQos2RejectOversizeMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${network}/publish.qos2.reject.oversize.fragmented.message/client",
        "${network}/publish.qos2.reject.oversize.fragmented.message/server"})
    public void shouldPublishQos2RejectOversizeFragmentedMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${network}/publish.qos1.reject.after.retries.exhausted/client",
        "${network}/publish.qos1.reject.after.retries.exhausted/server"})
    public void shouldPublishQos1RejectAfterRetriesExhausted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${network}/publish.qos1.pipelined.owner.admission/client",
        "${network}/publish.qos1.pipelined.owner.admission/server"})
    public void shouldPublishQos1PipelinedOwnerAdmission() throws Exception
    {
        k3po.finish();
    }
}
