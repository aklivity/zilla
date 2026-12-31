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

import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.CACHE_CLIENT_ID;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_DRAIN_ON_CLOSE;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.rules.RuleChain.outerRule;

import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;

import io.aklivity.k3po.runtime.junit.annotation.Specification;
import io.aklivity.k3po.runtime.junit.rules.K3poRule;
import io.aklivity.zilla.runtime.engine.namespace.NamespacedId;
import io.aklivity.zilla.runtime.engine.router.RouteableContext;
import io.aklivity.zilla.runtime.engine.test.EngineRule;
import io.aklivity.zilla.runtime.engine.test.annotation.Configuration;
import io.aklivity.zilla.runtime.engine.test.annotation.Configure;
import io.aklivity.zilla.runtime.engine.test.internal.router.TestRouter;

public class MqttCacheIT
{
    private static final String ENGINE_BUFFER_SLOT_CAPACITY_NAME = "zilla.engine.buffer.slot.capacity";
    private static final String ENGINE_BUFFER_POOL_CAPACITY_NAME = "zilla.engine.buffer.pool.capacity";
    private static final String CACHE_UPSTREAM_RETRY_DELAY_NAME = "zilla.binding.mqtt.cache.upstream.retry.delay";
    private static final String CACHE_UPSTREAM_PUBLISH_IDLE_NAME = "zilla.binding.mqtt.cache.upstream.publish.idle";
    private static final String CACHE_UPSTREAM_RETRY_MAXIMUM_NAME = "zilla.binding.mqtt.cache.upstream.retry.maximum";
    private static final String ENGINE_WORKERS_NAME = "zilla.engine.workers";
    private static final String ENGINE_ROUTER_NAME = "zilla.engine.router";
    private static final String CACHE_RING_CAPACITY_NAME = "zilla.binding.mqtt.cache.ring.capacity";
    private static final String CACHE_SUBSCRIBE_QUEUE_CAPACITY_NAME = "zilla.binding.mqtt.cache.subscribe.queue.capacity";
    private static final long PEER_AFFINITY = 1L;

    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("network", "io/aklivity/zilla/specs/binding/mqtt/streams/cache/network")
        .addScriptRoot("downstream", "io/aklivity/zilla/specs/binding/mqtt/streams/cache/downstream")
        .addScriptRoot("upstream", "io/aklivity/zilla/specs/binding/mqtt/streams/cache/upstream")
        .addScriptRoot("peer", "io/aklivity/zilla/specs/binding/mqtt/streams/cache/peer");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configure(ENGINE_DRAIN_ON_CLOSE, false)
        .configure(CACHE_CLIENT_ID, "zilla:6d5a3f0e-2b7c-4c1a-9e0d-3f4b8a7c1d52")
        .configurationRoot("io/aklivity/zilla/specs/binding/mqtt/config")
        .external("app1")
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    @After
    public void resetRouter()
    {
        TestRouter.affinityResolver = null;
        TestRouter.affinityIdsResolver = null;
        TestRouter.routedResolver = null;
        TestRouter.ROUTEABLES.clear();
    }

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
        "${downstream}/publish.qos0.deliver.overlapping.filters/client"})
    public void shouldPublishQos0DeliverOverlappingFilters() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/publish.qos1.deliver.mixed.qos.subscribers/client"})
    public void shouldPublishQos1DeliverMixedQosSubscribers() throws Exception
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
        "${downstream}/subscribe.get.retained.many.subscribers/client"})
    public void shouldSubscribeGetRetainedManySubscribers() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Configure(name = ENGINE_WORKERS_NAME, value = "2")
    @Specification({
        "${downstream}/subscribe.get.retained.many.subscribers/client"})
    public void shouldSubscribeGetRetainedManySubscribersAcrossWorkers() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/subscribe.get.retained.wildcard/client"})
    public void shouldSubscribeGetRetainedWildcard() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Configure(name = ENGINE_ROUTER_NAME, value = "test")
    @Specification({
        "${downstream}/subscribe.get.retained.wildcard/client"})
    public void shouldSubscribeGetRetainedWildcardFromPeerOwner() throws Exception
    {
        TestRouter.affinityResolver = (keyHash, affinity) -> PEER_AFFINITY;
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

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/publish.qos1.acknowledged/client",
        "${upstream}/publish.qos1.one.message/server"})
    public void shouldPublishQos1OneMessageUpstreamAsync() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Configure(name = CACHE_RING_CAPACITY_NAME, value = "4096")
    @Specification({
        "${downstream}/publish.qos1.deliver.many.messages/client",
        "${upstream}/publish.qos1.many.messages/server"})
    public void shouldPublishQos1DeliverManyMessages() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/publish.qos2.deliver.release.flow/client"})
    public void shouldPublishQos2DeliverReleaseFlow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.sync.yaml")
    @Specification({
        "${downstream}/publish.qos1.acknowledged/client",
        "${upstream}/publish.qos1.one.message/server"})
    public void shouldPublishQos1OneMessageUpstreamSync() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.sync.retained.yaml")
    @Specification({
        "${downstream}/publish.qos1.retained.acknowledged/client",
        "${upstream}/publish.qos1.retained.one.message/server"})
    public void shouldPublishQos1RetainedWrittenToStoreBeforeAcknowledgeUpstreamSync() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/publish.qos2.acknowledged/client",
        "${upstream}/publish.qos2.exchange.complete/server"})
    public void shouldPublishQos2ExchangeCompleteUpstreamAsync() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.sync.yaml")
    @Specification({
        "${downstream}/publish.qos2.acknowledged/client",
        "${upstream}/publish.qos2.exchange.complete/server"})
    public void shouldPublishQos2ExchangeCompleteUpstreamSync() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/publish.qos1.acknowledged/client"})
    public void shouldPublishQos1Acknowledged() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/publish.qos1.deliver.two.messages.in.order/client"})
    public void shouldPublishQos1DeliverTwoMessagesInOrder() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/session.persistent.never.expires.deliver.queued.qos1/client"})
    public void shouldDeliverQueuedQos1AfterNeverExpiringSessionReconnects() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/session.persistent.deliver.queued.qos1/client"})
    public void shouldDeliverQueuedQos1AfterPersistentSessionReconnects() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/session.persistent.qos2.resume.unreleased.packet/client"})
    public void shouldResumeUnreleasedQos2PacketAfterPersistentSessionReconnects() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.cache.proxy.async.yaml")
    @Specification({
        "${network}/publish.qos1.deliver.two.messages.in.order/client"})
    public void shouldPublishQos1DeliverTwoMessagesInOrderThroughServer() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.cache.proxy.async.yaml")
    @Configure(name = ENGINE_ROUTER_NAME, value = "test")
    @Specification({
        "${network}/publish.qos1.deliver.two.messages.in.order/client"})
    public void shouldPublishQos1DeliverTwoMessagesInOrderThroughServerPeerOwned() throws Exception
    {
        TestRouter.affinityResolver = (keyHash, affinity) -> PEER_AFFINITY;
        k3po.finish();
    }

    @Test
    @Configuration("server.cache.proxy.async.yaml")
    @Configure(name = ENGINE_ROUTER_NAME, value = "test")
    @Specification({
        "${network}/publish.qos1.deliver.two.messages.in.order/client",
        "${upstream}/publish.qos1.two.messages/server"})
    public void shouldPublishQos1DeliverTwoMessagesInOrderThroughServerPeerOwnedUpstreamAsync() throws Exception
    {
        TestRouter.affinityResolver = (keyHash, affinity) -> PEER_AFFINITY;
        k3po.finish();
    }

    @Test
    @Configuration("server.cache.proxy.sync.yaml")
    @Configure(name = ENGINE_ROUTER_NAME, value = "test")
    @Specification({
        "${network}/publish.qos1.deliver.two.messages.in.order/client",
        "${upstream}/publish.qos1.two.messages/server"})
    public void shouldPublishQos1DeliverTwoMessagesInOrderThroughServerPeerOwnedUpstreamSync() throws Exception
    {
        TestRouter.affinityResolver = (keyHash, affinity) -> PEER_AFFINITY;
        k3po.finish();
    }

    @Test
    @Configuration("server.cache.proxy.async.yaml")
    @Specification({
        "${network}/publish.qos1.deliver.two.messages.in.order.version4/client"})
    public void shouldPublishQos1DeliverTwoMessagesInOrderVersion4ThroughServer() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.cache.proxy.async.yaml")
    @Specification({
        "${network}/publish.qos2.deliver.two.messages.in.order/client"})
    public void shouldPublishQos2DeliverTwoMessagesInOrderThroughServer() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.expired.pending.on.session.yaml")
    @Configure(name = CACHE_RING_CAPACITY_NAME, value = "4096")
    @Specification({
        "${downstream}/publish.qos0.many.messages.upstream.pending/client",
        "${upstream}/publish.qos0.skip.overwritten.messages/server"})
    public void shouldPublishQos0SkipOverwrittenMessages() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.expired.queued.on.stream.yaml")
    @Configure(name = CACHE_RING_CAPACITY_NAME, value = "4096")
    @Specification({
        "${downstream}/publish.qos0.many.messages.upstream.stream.pending/client",
        "${upstream}/publish.qos0.skip.overwritten.messages.queued.on.stream/server"})
    public void shouldPublishQos0SkipOverwrittenMessagesQueuedOnStream() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.expired.fragmented.yaml")
    @Configure(name = CACHE_RING_CAPACITY_NAME, value = "4096")
    @Specification({
        "${downstream}/publish.qos0.overwritten.while.fragmented/client",
        "${upstream}/publish.qos0.skip.overwritten.while.fragmented/server"})
    public void shouldPublishQos0SkipOverwrittenWhileFragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.expired.fragmented.yaml")
    @Configure(name = ENGINE_ROUTER_NAME, value = "test")
    @Configure(name = CACHE_RING_CAPACITY_NAME, value = "4096")
    @Specification({
        "${downstream}/subscribe.qos0.overwritten.while.fragmented/client",
        "${peer}/subscribe.qos0.overwritten.while.fragmented/server"})
    public void shouldSubscribeQos0SkipOverwrittenWhileFragmentedFromPeerOwner() throws Exception
    {
        TestRouter.affinityResolver = (keyHash, affinity) -> keyHash == "sensor/one".hashCode() ? PEER_AFFINITY : affinity;
        TestRouter.routedResolver = (routedId, affinity) -> affinity == PEER_AFFINITY
            ? NamespacedId.id(NamespacedId.namespaceId(routedId), engine.supplyLabelId("app1"))
            : routedId;
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.sync.yaml")
    @Specification({
        "${downstream}/publish.qos1.deliver.two.messages.in.order/client",
        "${upstream}/publish.qos1.two.messages/server"})
    public void shouldPublishQos1DeliverTwoMessagesInOrderUpstreamSync() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/publish.qos2.acknowledged/client"})
    public void shouldPublishQos2Acknowledged() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/publish.qos0.no.subscribers/client",
        "${upstream}/session.connect/server"})
    public void shouldSessionConnectUpstream() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/session.will.message.abort.delay/client"})
    public void shouldSessionWillMessageAbortDelay() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Configure(name = ENGINE_WORKERS_NAME, value = "2")
    @Specification({
        "${downstream}/publish.qos0.deliver.many.subscribers/client"})
    public void shouldPublishQos0DeliverManySubscribersAcrossWorkers() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Configure(name = ENGINE_WORKERS_NAME, value = "2")
    @Specification({
        "${downstream}/subscribe.receive.message.multi.level.wildcard/client"})
    public void shouldSubscribeReceiveMessageMultiLevelWildcardAcrossWorkers() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Configure(name = ENGINE_WORKERS_NAME, value = "2")
    @Specification({
        "${downstream}/subscribe.receive.message.single.level.wildcard/client"})
    public void shouldSubscribeReceiveMessageSingleLevelWildcardAcrossWorkers() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Configure(name = ENGINE_WORKERS_NAME, value = "2")
    @Specification({
        "${downstream}/subscribe.shared.round.robin/client"})
    public void shouldSubscribeSharedRoundRobinAcrossWorkers() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/publish.retained.live.as.published/client"})
    public void shouldPublishRetainedLiveAsPublished() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Configure(name = ENGINE_WORKERS_NAME, value = "2")
    @Specification({
        "${downstream}/publish.retained.live.as.published/client"})
    public void shouldPublishRetainedLiveAsPublishedAcrossWorkers() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Configure(name = ENGINE_ROUTER_NAME, value = "test")
    @Configure(name = ENGINE_WORKERS_NAME, value = "2")
    @Specification({
        "${downstream}/subscribe.receive.message.multi.level.wildcard/client"})
    public void shouldSubscribeReceiveMessageMultiLevelWildcardAcrossAffinityChange() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("FIRST_PUBLISHED");
        TestRouter.ROUTEABLES.forEach(RouteableContext::affinityChanged);
        k3po.finish();
    }

    @Test
    @Configuration("server.cache.proxy.async.yaml")
    @Configure(name = CACHE_RING_CAPACITY_NAME, value = "512")
    @Specification({
        "${network}/publish.qos1.reject.oversize.message/client"})
    public void shouldPublishQos1RejectOversizeMessageThroughServer() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Configure(name = CACHE_SUBSCRIBE_QUEUE_CAPACITY_NAME, value = "16")
    @Specification({
        "${downstream}/publish.qos0.drop.oldest.when.subscriber.queue.full/client"})
    public void shouldPublishQos0DropOldestWhenSubscriberQueueFull() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.cache.proxy.async.yaml")
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "4096")
    @Specification({
        "${network}/publish.qos1.deliver.large.message/client"})
    public void shouldPublishQos1DeliverLargeMessageThroughServer() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.cache.proxy.async.yaml")
    @Configure(name = ENGINE_ROUTER_NAME, value = "test")
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "4096")
    @Specification({
        "${network}/publish.qos1.deliver.large.message/client"})
    public void shouldPublishQos1DeliverLargeMessageThroughServerPeerOwned() throws Exception
    {
        TestRouter.affinityResolver = (keyHash, affinity) -> PEER_AFFINITY;
        k3po.finish();
    }

    @Test
    @Configuration("server.cache.proxy.async.yaml")
    @Configure(name = ENGINE_ROUTER_NAME, value = "test")
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "4096")
    @Specification({
        "${network}/publish.qos1.deliver.large.message/client",
        "${upstream}/publish.qos1.large.message/server"})
    public void shouldPublishQos1DeliverLargeMessageThroughServerPeerOwnedUpstreamAsync() throws Exception
    {
        TestRouter.affinityResolver = (keyHash, affinity) -> PEER_AFFINITY;
        k3po.finish();
    }

    @Test
    @Configuration("server.cache.proxy.async.yaml")
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "4096")
    @Specification({
        "${network}/publish.qos1.deliver.large.message/client",
        "${upstream}/publish.qos1.large.message/server"})
    public void shouldPublishQos1DeliverLargeMessageThroughServerUpstreamAsync() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.cache.proxy.sync.yaml")
    @Specification({
        "${network}/publish.qos1.reject.upstream.failure/client",
        "${upstream}/publish.qos1.reset.quota.exceeded/server"})
    public void shouldPublishQos1RejectUpstreamFailureSync() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.cache.proxy.async.yaml")
    @Configure(name = CACHE_RING_CAPACITY_NAME, value = "512")
    @Specification({
        "${network}/publish.qos2.reject.oversize.message/client"})
    public void shouldPublishQos2RejectOversizeMessageThroughServer() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.cache.proxy.async.yaml")
    @Configure(name = CACHE_RING_CAPACITY_NAME, value = "512")
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "4096")
    @Specification({
        "${network}/publish.qos2.reject.oversize.fragmented.message/client"})
    public void shouldPublishQos2RejectOversizeFragmentedMessageThroughServer() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Configure(name = CACHE_UPSTREAM_RETRY_DELAY_NAME, value = "PT0.05S")
    @Specification({
        "${downstream}/publish.qos1.acknowledged/client",
        "${upstream}/publish.qos1.reopen.after.transient.reset/server"})
    public void shouldPublishQos1ReopenAfterTransientResetAsync() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Configure(name = CACHE_UPSTREAM_RETRY_DELAY_NAME, value = "PT0.05S")
    @Configure(name = CACHE_UPSTREAM_RETRY_MAXIMUM_NAME, value = "2")
    @Specification({
        "${downstream}/publish.qos1.acknowledged.after.barrier/client",
        "${upstream}/publish.qos1.drop.after.retries.exhausted/server"})
    public void shouldPublishQos1DropAfterRetriesExhaustedAsync() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.sync.yaml")
    @Configure(name = CACHE_UPSTREAM_RETRY_DELAY_NAME, value = "PT0.05S")
    @Specification({
        "${downstream}/publish.qos1.acknowledged/client",
        "${upstream}/publish.qos1.reopen.after.transient.reset/server"})
    public void shouldPublishQos1ReopenAfterTransientResetSync() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Configure(name = CACHE_UPSTREAM_RETRY_DELAY_NAME, value = "PT0.05S")
    @Specification({
        "${downstream}/publish.qos1.acknowledged/client",
        "${upstream}/publish.qos1.session.abort.retry/server"})
    public void shouldPublishQos1SessionAbortRetryAsync() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.sync.yaml")
    @Configure(name = CACHE_UPSTREAM_RETRY_DELAY_NAME, value = "PT0.05S")
    @Specification({
        "${downstream}/publish.qos1.acknowledged/client",
        "${upstream}/publish.qos1.session.abort.retry/server"})
    public void shouldPublishQos1SessionAbortRetrySync() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.cache.proxy.sync.yaml")
    @Configure(name = CACHE_UPSTREAM_RETRY_DELAY_NAME, value = "PT0.05S")
    @Configure(name = CACHE_UPSTREAM_RETRY_MAXIMUM_NAME, value = "2")
    @Specification({
        "${network}/publish.qos1.reject.after.retries.exhausted/client",
        "${upstream}/publish.qos1.reject.after.retries.exhausted/server"})
    public void shouldPublishQos1RejectAfterRetriesExhaustedSync() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Specification({
        "${downstream}/publish.peer.topics.multiplexed/client",
        "${upstream}/publish.qos1.two.topics.out.of.order.acknowledged/server"})
    public void shouldPublishPeerTopicsMultiplexedAsync() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.sync.yaml")
    @Specification({
        "${downstream}/publish.peer.topics.acknowledged.out.of.order/client",
        "${upstream}/publish.qos1.two.topics.out.of.order.acknowledged/server"})
    public void shouldPublishPeerTopicsAcknowledgedOutOfOrderSync() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Configure(name = CACHE_UPSTREAM_PUBLISH_IDLE_NAME, value = "PT0.1S")
    @Specification({
        "${downstream}/publish.qos1.acknowledged/client",
        "${upstream}/publish.qos1.idle.close/server"})
    public void shouldPublishQos1IdleCloseAsync() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Configure(name = CACHE_RING_CAPACITY_NAME, value = "4096")
    @Specification({
        "${downstream}/publish.peer.topics.held.drain.in.order/client",
        "${upstream}/publish.qos1.held.drain.in.order/server"})
    public void shouldPublishPeerTopicsHeldDrainInOrder() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.async.yaml")
    @Configure(name = CACHE_RING_CAPACITY_NAME, value = "8192")
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "4096")
    @Configure(name = ENGINE_BUFFER_POOL_CAPACITY_NAME, value = "4096")
    @Specification({
        "${downstream}/publish.qos1.held.within.one.slot/client",
        "${upstream}/publish.qos1.held.within.one.slot/server"})
    public void shouldPublishQos1HeldWithinOneSlotAsync() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.publish.sync.yaml")
    @Configure(name = CACHE_RING_CAPACITY_NAME, value = "8192")
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "4096")
    @Configure(name = ENGINE_BUFFER_POOL_CAPACITY_NAME, value = "4096")
    @Specification({
        "${downstream}/publish.qos1.held.within.one.slot/client",
        "${upstream}/publish.qos1.held.within.one.slot/server"})
    public void shouldPublishQos1HeldWithinOneSlotSync() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("server.cache.proxy.async.yaml")
    @Configure(name = ENGINE_ROUTER_NAME, value = "test")
    @Configure(name = CACHE_RING_CAPACITY_NAME, value = "8192")
    @Specification({
        "${network}/publish.qos1.pipelined.owner.admission/client",
        "${upstream}/publish.qos1.pipelined.owner.admission/server"})
    public void shouldPublishQos1PipelinedOwnerAdmissionPeerOwned() throws Exception
    {
        TestRouter.affinityResolver = (keyHash, affinity) -> PEER_AFFINITY;
        k3po.finish();
    }

    @Test
    @Configuration("server.cache.proxy.sync.yaml")
    @Configure(name = ENGINE_ROUTER_NAME, value = "test")
    @Configure(name = CACHE_RING_CAPACITY_NAME, value = "8192")
    @Specification({
        "${network}/publish.qos1.pipelined.owner.admission/client",
        "${upstream}/publish.qos1.pipelined.owner.admission/server"})
    public void shouldPublishQos1PipelinedOwnerAdmissionPeerOwnedSync() throws Exception
    {
        TestRouter.affinityResolver = (keyHash, affinity) -> PEER_AFFINITY;
        k3po.finish();
    }
}
