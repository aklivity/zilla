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
package io.aklivity.zilla.specs.binding.kafka.streams.application;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.rules.RuleChain.outerRule;

import org.junit.Ignore;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;

import io.aklivity.k3po.runtime.junit.annotation.Specification;
import io.aklivity.k3po.runtime.junit.rules.K3poRule;

public class ProduceIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/kafka/streams/application/produce");

    private final TestRule timeout = new DisableOnDebug(new Timeout(5, SECONDS));

    @Rule
    public final TestRule chain = outerRule(k3po).around(timeout);

    @Test
    @Specification({
        "${app}/idle.no.error.reconnect.parallel/client",
        "${app}/idle.no.error.reconnect.parallel/server"})
    public void shouldReconnectIdleNoErrorParallel() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/topic.missing/client",
        "${app}/topic.missing/server"})
    public void shouldRejectWhenTopicMissing() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/topic.not.routed/client",
        "${app}/topic.not.routed/server"})
    public void shouldRejectWhenTopicNotRouted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/partition.unknown/client",
        "${app}/partition.unknown/server"})
    public void shouldRejectWhenPartitionUnknown() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/partition.not.leader/client",
        "${app}/partition.not.leader/server"})
    public void shouldRejectPartitionNotLeader() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/partition.not.leader.reconnect/client",
        "${app}/partition.not.leader.reconnect/server"})
    public void shouldReconnectPartitionNotLeader() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/partition.not.leader.reconnect.in.flight/client",
        "${app}/partition.not.leader.reconnect.in.flight/server"})
    public void shouldReconnectPartitionNotLeaderInFlight() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.value.after.partition.not.leader/client",
        "${app}/message.value.after.partition.not.leader/server"})
    public void shouldProduceMessageValueAfterPartitionNotLeader() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.value.repeated.after.reset/client",
        "${app}/message.value.repeated.after.reset/server"})
    public void shouldProduceMessageValueRepeatedAfterReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.flushes/client",
        "${app}/message.flushes/server"})
    public void shouldSendMessageFlushes() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("FLUSHES_WRITTEN");
        k3po.notifyBarrier("FLUSHES_CHECKED");
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.storage.none/client",
        "${app}/message.storage.none/server"})
    public void shouldRejectMessageStorageNone() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.storage.none.cache/client",
        "${app}/message.storage.none.cache/server"})
    public void shouldDescribeMetaMessageStorageNoneCache() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.value.repeated.acknowledged.after.flush/client",
        "${app}/message.value.repeated.acknowledged.after.flush/server"})
    public void shouldSendMessageValueRepeatedAcknowledgedAfterFlush() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.values.acknowledged/client",
        "${app}/message.values.acknowledged/server"})
    public void shouldSendMessageValuesAcknowledged() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.values.partitions.interleaved/client",
        "${app}/message.values.partitions.interleaved/server"})
    public void shouldSendMessageValuesPartitionsInterleaved() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.values.partitions/client",
        "${app}/message.values.partitions/server"})
    public void shouldSendMessageValuesPartitions() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.value.repeated.acknowledged/client",
        "${app}/message.value.repeated.acknowledged/server"})
    public void shouldSendMessageValueRepeatedAcknowledged() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/partition.not.leader.reconnect.in.flight.acknowledged/client",
        "${app}/partition.not.leader.reconnect.in.flight.acknowledged/server"})
    public void shouldReconnectPartitionNotLeaderInFlightAcknowledged() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/network.exception.reconnect/client",
        "${app}/network.exception.reconnect/server"})
    public void shouldReconnectNetworkException() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/network.exception/client",
        "${app}/network.exception/server"})
    public void shouldRejectNetworkException() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/partition.not.leader.reconnect.after.meta/client",
        "${app}/partition.not.leader.reconnect.after.meta/server"})
    public void shouldReconnectPartitionNotLeaderAfterMeta() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/partition.not.leader.reconnect.parallel/client",
        "${app}/partition.not.leader.reconnect.parallel/server"})
    public void shouldReconnectPartitionNotLeaderParallel() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.key/client",
        "${app}/message.key/server"})
    public void shouldSendMessageKey() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.key.null/client",
        "${app}/message.key.null/server"})
    public void shouldSendMessageKeyNull() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.key.with.value.null/client",
        "${app}/message.key.with.value.null/server"})
    public void shouldSendMessageKeyWithValueNull() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.key.with.value.distinct/client",
        "${app}/message.key.with.value.distinct/server"})
    public void shouldSendMessageKeyWithValueDistinct() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.key.with.header/client",
        "${app}/message.key.with.header/server"})
    public void shouldSendMessageKeyWithHeader() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.key.distinct/client",
        "${app}/message.key.distinct/server"})
    public void shouldSendMessageKeyDistinct() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.value/client",
        "${app}/message.value/server"})
    public void shouldSendMessageValue() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.value.leader.from.affinity/client",
        "${app}/message.value.leader.from.affinity/server"})
    public void shouldSendMessageValueLeaderFromAffinity() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.value.meta.watch/client",
        "${app}/message.value.meta.watch/server"})
    public void shouldSendMessageValueMetaWatch() throws Exception
    {
        k3po.start();
        k3po.notifyBarrier("OPEN_META");
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.value.window.before.begin/client",
        "${app}/message.value.window.before.begin/server"})
    public void shouldMessageValueWindowBeforeBegin() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/messages.fragmented.crc/client",
        "${app}/messages.fragmented.crc/server"})
    public void shouldSendFragmentedMessagesWithCrc() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.empty.crc/client",
        "${app}/message.empty.crc/server"})
    public void shouldSendMessageEmptyWithCrc() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.null.crc/client",
        "${app}/message.null.crc/server"})
    public void shouldSendMessageNullWithCrc() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.producer.id/client",
        "${app}/message.producer.id/server"})
    public void shouldSendMessageValueWithProducerId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.values.producer.id/client",
        "${app}/message.values.producer.id/server"})
    public void shouldSendMessageValuesWithProducerId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.values.no.producer.id/client",
        "${app}/message.values.no.producer.id/server"})
    public void shouldSendMessageValuesNoProducerId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.values.request.pending/client",
        "${app}/message.values.request.pending/server"})
    public void shouldSendMessageValuesRequestPending() throws Exception
    {
        k3po.start();
        k3po.notifyBarrier("REQUEST_ENCODED");
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.values.partitions.rejected/client",
        "${app}/message.values.partitions.rejected/server"})
    public void shouldRejectMessageValuesPartitions() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.value.fragmented.request.pending/client",
        "${app}/message.value.fragmented.request.pending/server"})
    public void shouldSendMessageValueFragmentedRequestPending() throws Exception
    {
        k3po.start();
        k3po.notifyBarrier("REQUEST_ENCODED");
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.values.producer.id.changes/client",
        "${app}/message.values.producer.id.changes/server"})
    public void shouldSendMessageValuesWithProducerIdThatChanges() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.values.producer.id.pipelined/client",
        "${app}/message.values.producer.id.pipelined/server"})
    public void shouldSendMessageValuesWithProducerIdPipelined() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.values.producer.id.replay/client",
        "${app}/message.values.producer.id.replay/server"})
    public void shouldReplyMessageValuesWithProducerId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.value.null/client",
        "${app}/message.value.null/server"})
    public void shouldSendMessageValueNull() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.value.10k/client",
        "${app}/message.value.10k/server"})
    public void shouldSendMessageValue10k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.value.100k/client",
        "${app}/message.value.100k/server"})
    public void shouldSendMessageValue100k() throws Exception
    {
        k3po.finish();
    }

    @Ignore("TODO")
    @Test
    @Specification({
        "${app}/message.value.gzip/client",
        "${app}/message.value.gzip/server"})
    public void shouldSendMessageValueGzip() throws Exception
    {
        k3po.finish();
    }

    @Ignore("TODO")
    @Test
    @Specification({
        "${app}/message.value.snappy/client",
        "${app}/message.value.snappy/server"})
    public void shouldSendMessageValueSnappy() throws Exception
    {
        k3po.finish();
    }

    @Ignore("TODO")
    @Test
    @Specification({
        "${app}/message.value.lz4/client",
        "${app}/message.value.lz4/server"})
    public void shouldSendMessageValueLz4() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.value.distinct/client",
        "${app}/message.value.distinct/server"})
    public void shouldSendMessageValueDistinct() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.value.repeated/client",
        "${app}/message.value.repeated/server"})
    public void shouldSendMessageValueRepeated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.headers.large/client",
        "${app}/message.headers.large/server"})
    public void shouldSendMessageHeadersLarge() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.value.repeated.fragmented/client",
        "${app}/message.value.repeated.fragmented/server"})
    public void shouldSendMessageValueRepeatedWhenFragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.values.sequential/client",
        "${app}/message.values.sequential/server"})
    public void shouldSendMessageValueSequential() throws Exception
    {
        k3po.finish();
    }

    // message.values.authorization.distinct has no peer-to-peer counterpart here: k3po itself
    // (independent of any Zilla engine behavior) cannot correlate a third notify/await-gated
    // connect to the same accept address in this harness -- confirmed by the pre-existing,
    // never-covered message.values.parallel scenario failing the identical way peer-to-peer.
    // The scenario is still fully covered by CacheProduceIT#shouldSendMessageValuesAuthorizationDistinct,
    // which drives it through a live engine instead.

    @Test
    @Specification({
        "${app}/message.header/client",
        "${app}/message.header/server"})
    public void shouldSendMessageHeader() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.header.null/client",
        "${app}/message.header.null/server"})
    public void shouldSendMessageHeaderNull() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.headers.distinct/client",
        "${app}/message.headers.distinct/server"})
    public void shouldSendMessageHeadersDistinct() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.headers.repeated/client",
        "${app}/message.headers.repeated/server"})
    public void shouldSendMessageHeadersRepeated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.trailer/client",
        "${app}/message.trailer/server"})
    public void shouldSendMessageTrailer() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.trailers.overlap/client",
        "${app}/message.trailers.overlap/server"})
    public void shouldSendMessageTrailersOverlap() throws Exception
    {
        k3po.finish();
    }

    // message.value.envelope has no peer-to-peer counterpart here: the client writes no header at all,
    // relying entirely on the engine's model to populate one from what a composed transform wrote to the
    // envelope during encode -- there is nothing for a client/server pairing to verify without a live
    // engine driving that model. The scenario is still fully covered by
    // CacheProduceIT#shouldSendMessageValueEnvelope, which drives it through a live engine instead.

    // message.value.envelope.overflow has no peer-to-peer counterpart for the same reason as
    // message.value.envelope above, and additionally depends on a non-default
    // cache.client.trailers.size.max that only a live engine configuration can supply. The scenario is
    // still fully covered by CacheProduceIT#shouldSendMessageValueEnvelopeOverflow.

    // message.value.protobuf.fragmented has no peer-to-peer counterpart here: the server script expects
    // the catalog-framed protobuf bytes a real protobuf value model produces during encode, which only
    // happens inside a live Zilla engine -- there is nothing for a client/server pairing to verify
    // without one. The scenario is still fully covered by
    // CacheProduceIT#shouldSendMessageValueProtobufFragmented, which drives it through a live engine.

    @Test
    @Specification({
        "${app}/message.value.rejected/client",
        "${app}/message.value.rejected/server"})
    public void shouldRejectMessageValue() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.values.rejected/client",
        "${app}/message.values.rejected/server"})
    public void shouldRejectMessageValues() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.too.large/client",
        "${app}/message.too.large/server"})
    public void shouldRejectMessageTooLarge() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/transaction.id.authorization.error/client",
        "${app}/transaction.id.authorization.error/server"})
    public void shouldRejectTransactionalIdAuthorizationError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/message.value.repeated.acknowledged.each/client",
        "${app}/message.value.repeated.acknowledged.each/server"})
    public void shouldAcknowledgeMessageValueRepeatedEach() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${app}/partition.not.leader.reconnect.in.flight.acknowledged.each/client",
        "${app}/partition.not.leader.reconnect.in.flight.acknowledged.each/server"})
    public void shouldReconnectPartitionNotLeaderInFlightAcknowledgedEach() throws Exception
    {
        k3po.finish();
    }
}
