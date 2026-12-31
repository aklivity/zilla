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

public class CacheDownstreamIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("downstream", "io/aklivity/zilla/specs/binding/mqtt/streams/cache/downstream");

    private final TestRule timeout = new DisableOnDebug(new Timeout(5, SECONDS));

    @Rule
    public final TestRule chain = outerRule(k3po).around(timeout);

    @Test
    @Specification({
        "${downstream}/session.connect/client",
        "${downstream}/session.connect/server"})
    public void shouldSessionConnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/session.persistent.never.expires.deliver.queued.qos1/client",
        "${downstream}/session.persistent.never.expires.deliver.queued.qos1/server"})
    public void shouldDeliverQueuedQos1AfterNeverExpiringSessionReconnects() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/session.persistent.deliver.queued.qos1/client",
        "${downstream}/session.persistent.deliver.queued.qos1/server"})
    public void shouldDeliverQueuedQos1AfterPersistentSessionReconnects() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/session.persistent.qos2.resume.unreleased.packet/client",
        "${downstream}/session.persistent.qos2.resume.unreleased.packet/server"})
    public void shouldResumeUnreleasedQos2PacketAfterPersistentSessionReconnects() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/subscribe.get.retained.wildcard/client",
        "${downstream}/subscribe.get.retained.wildcard/server"})
    public void shouldSubscribeGetRetainedWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos0.no.subscribers/client",
        "${downstream}/publish.qos0.no.subscribers/server"})
    public void shouldPublishQos0NoSubscribers() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos0.deliver.one.subscriber/client",
        "${downstream}/publish.qos0.deliver.one.subscriber/server"})
    public void shouldPublishQos0DeliverOneSubscriber() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos0.deliver.overlapping.filters/client",
        "${downstream}/publish.qos0.deliver.overlapping.filters/server"})
    public void shouldPublishQos0DeliverOverlappingFilters() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos1.deliver.mixed.qos.subscribers/client",
        "${downstream}/publish.qos1.deliver.mixed.qos.subscribers/server"})
    public void shouldPublishQos1DeliverMixedQosSubscribers() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos0.deliver.many.subscribers/client",
        "${downstream}/publish.qos0.deliver.many.subscribers/server"})
    public void shouldPublishQos0DeliverManySubscribers() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/subscribe.receive.message.single.level.wildcard/client",
        "${downstream}/subscribe.receive.message.single.level.wildcard/server"})
    public void shouldSubscribeReceiveMessageSingleLevelWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/subscribe.get.retained/client",
        "${downstream}/subscribe.get.retained/server"})
    public void shouldSubscribeGetRetained() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/subscribe.get.retained.many.subscribers/client",
        "${downstream}/subscribe.get.retained.many.subscribers/server"})
    public void shouldSubscribeGetRetainedManySubscribers() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.client.sent.end/client",
        "${downstream}/publish.client.sent.end/server"})
    public void shouldPublishClientSentEnd() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.client.sent.abort.mid.payload/client",
        "${downstream}/publish.client.sent.abort.mid.payload/server"})
    public void shouldPublishClientSentAbortMidPayload() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/subscribe.client.sent.end/client",
        "${downstream}/subscribe.client.sent.end/server"})
    public void shouldSubscribeClientSentEnd() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/subscribe.server.sent.end/client",
        "${downstream}/subscribe.server.sent.end/server"})
    public void shouldSubscribeServerSentEnd() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/subscribe.receive.message.multi.level.wildcard/client",
        "${downstream}/subscribe.receive.message.multi.level.wildcard/server"})
    public void shouldSubscribeReceiveMessageMultiLevelWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/subscribe.get.retained.replaced/client",
        "${downstream}/subscribe.get.retained.replaced/server"})
    public void shouldSubscribeGetRetainedReplaced() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.empty.retained.message/client",
        "${downstream}/publish.empty.retained.message/server"})
    public void shouldPublishEmptyRetainedMessage() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/subscribe.shared.round.robin/client",
        "${downstream}/subscribe.shared.round.robin/server"})
    public void shouldSubscribeSharedRoundRobin() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/session.will.message.abort/client",
        "${downstream}/session.will.message.abort/server"})
    public void shouldSessionWillMessageAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/session.will.message.normal.disconnect/client",
        "${downstream}/session.will.message.normal.disconnect/server"})
    public void shouldSessionWillMessageNormalDisconnect() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos1.retained.acknowledged/client",
        "${downstream}/publish.qos1.retained.acknowledged/server"})
    public void shouldPublishQos1RetainedAcknowledged() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos1.acknowledged/client",
        "${downstream}/publish.qos1.acknowledged/server"})
    public void shouldPublishQos1Acknowledged() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos1.deliver.two.messages.in.order/client",
        "${downstream}/publish.qos1.deliver.two.messages.in.order/server"})
    public void shouldPublishQos1DeliverTwoMessagesInOrder() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos1.deliver.many.messages/client",
        "${downstream}/publish.qos1.deliver.many.messages/server"})
    public void shouldPublishQos1DeliverManyMessages() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos2.deliver.release.flow/client",
        "${downstream}/publish.qos2.deliver.release.flow/server"})
    public void shouldPublishQos2DeliverReleaseFlow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos0.many.messages.upstream.pending/client",
        "${downstream}/publish.qos0.many.messages.upstream.pending/server"})
    public void shouldPublishQos0ManyMessagesUpstreamPending() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos0.many.messages.upstream.stream.pending/client",
        "${downstream}/publish.qos0.many.messages.upstream.stream.pending/server"})
    public void shouldPublishQos0ManyMessagesUpstreamStreamPending() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos0.overwritten.while.fragmented/client",
        "${downstream}/publish.qos0.overwritten.while.fragmented/server"})
    public void shouldPublishQos0OverwrittenWhileFragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/subscribe.qos0.overwritten.while.fragmented/client",
        "${downstream}/subscribe.qos0.overwritten.while.fragmented/server"})
    public void shouldSubscribeQos0OverwrittenWhileFragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos2.acknowledged/client",
        "${downstream}/publish.qos2.acknowledged/server"})
    public void shouldPublishQos2Acknowledged() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/session.will.message.abort.delay/client",
        "${downstream}/session.will.message.abort.delay/server"})
    public void shouldSessionWillMessageAbortDelay() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.retained.live.as.published/client",
        "${downstream}/publish.retained.live.as.published/server"})
    public void shouldPublishRetainedLiveAsPublished() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos0.drop.oldest.when.subscriber.queue.full/client",
        "${downstream}/publish.qos0.drop.oldest.when.subscriber.queue.full/server"})
    public void shouldPublishQos0DropOldestWhenSubscriberQueueFull() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos1.acknowledged.after.barrier/client",
        "${downstream}/publish.qos1.acknowledged.after.barrier/server"})
    public void shouldPublishQos1AcknowledgedAfterBarrier() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.peer.topics.multiplexed/client",
        "${downstream}/publish.peer.topics.multiplexed/server"})
    public void shouldPublishPeerTopicsMultiplexed() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.peer.topics.acknowledged.out.of.order/client",
        "${downstream}/publish.peer.topics.acknowledged.out.of.order/server"})
    public void shouldPublishPeerTopicsAcknowledgedOutOfOrder() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.peer.topics.held.drain.in.order/client",
        "${downstream}/publish.peer.topics.held.drain.in.order/server"})
    public void shouldPublishPeerTopicsHeldDrainInOrder() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${downstream}/publish.qos1.held.within.one.slot/client",
        "${downstream}/publish.qos1.held.within.one.slot/server"})
    public void shouldPublishQos1HeldWithinOneSlot() throws Exception
    {
        k3po.finish();
    }
}
