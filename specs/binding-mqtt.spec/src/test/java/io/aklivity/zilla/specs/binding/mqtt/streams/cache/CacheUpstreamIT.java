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
        "${upstream}/session.connect/client",
        "${upstream}/session.connect/server"})
    public void shouldSessionConnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos1.retained.one.message/client",
        "${upstream}/publish.qos1.retained.one.message/server"})
    public void shouldPublishQos1RetainedOneMessage() throws Exception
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
        "${upstream}/publish.qos2.multiple.topics/client",
        "${upstream}/publish.qos2.multiple.topics/server"})
    public void shouldPublishQos2MultipleTopics() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos0.skip.overwritten.messages/client",
        "${upstream}/publish.qos0.skip.overwritten.messages/server"})
    public void shouldPublishQos0SkipOverwrittenMessages() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos0.skip.overwritten.messages.queued.on.stream/client",
        "${upstream}/publish.qos0.skip.overwritten.messages.queued.on.stream/server"})
    public void shouldPublishQos0SkipOverwrittenMessagesQueuedOnStream() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos0.skip.overwritten.while.fragmented/client",
        "${upstream}/publish.qos0.skip.overwritten.while.fragmented/server"})
    public void shouldPublishQos0SkipOverwrittenWhileFragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos1.many.messages/client",
        "${upstream}/publish.qos1.many.messages/server"})
    public void shouldPublishQos1ManyMessages() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos1.two.messages/client",
        "${upstream}/publish.qos1.two.messages/server"})
    public void shouldPublishQos1TwoMessages() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos2.abort.republish.in.order/client",
        "${upstream}/publish.qos2.abort.republish.in.order/server"})
    public void shouldPublishQos2AbortRepublishInOrder() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos1.large.message/client",
        "${upstream}/publish.qos1.large.message/server"})
    public void shouldPublishQos1LargeMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos1.reset.quota.exceeded/client",
        "${upstream}/publish.qos1.reset.quota.exceeded/server"})
    public void shouldPublishQos1ResetQuotaExceeded() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos1.reopen.after.transient.reset/client",
        "${upstream}/publish.qos1.reopen.after.transient.reset/server"})
    public void shouldPublishQos1ReopenAfterTransientReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos1.drop.after.retries.exhausted/client",
        "${upstream}/publish.qos1.drop.after.retries.exhausted/server"})
    public void shouldPublishQos1DropAfterRetriesExhausted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos1.session.abort.retry/client",
        "${upstream}/publish.qos1.session.abort.retry/server"})
    public void shouldPublishQos1SessionAbortRetry() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos1.reject.after.retries.exhausted/client",
        "${upstream}/publish.qos1.reject.after.retries.exhausted/server"})
    public void shouldPublishQos1RejectAfterRetriesExhausted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos1.two.topics.out.of.order.acknowledged/client",
        "${upstream}/publish.qos1.two.topics.out.of.order.acknowledged/server"})
    public void shouldPublishQos1TwoTopicsOutOfOrderAcknowledged() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos1.idle.close/client",
        "${upstream}/publish.qos1.idle.close/server"})
    public void shouldPublishQos1IdleClose() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos1.held.drain.in.order/client",
        "${upstream}/publish.qos1.held.drain.in.order/server"})
    public void shouldPublishQos1HeldDrainInOrder() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos1.pipelined.owner.admission/client",
        "${upstream}/publish.qos1.pipelined.owner.admission/server"})
    public void shouldPublishQos1PipelinedOwnerAdmission() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${upstream}/publish.qos1.held.within.one.slot/client",
        "${upstream}/publish.qos1.held.within.one.slot/server"})
    public void shouldPublishQos1HeldWithinOneSlot() throws Exception
    {
        k3po.finish();
    }
}
