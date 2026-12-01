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
package io.aklivity.zilla.specs.binding.kafka.streams.network;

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
        .addScriptRoot("net", "io/aklivity/zilla/specs/binding/kafka/streams/network/produce.v3");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    @Rule
    public final TestRule chain = outerRule(k3po).around(timeout);

    @Test
    @Specification({
        "${net}/partition.unknown/client",
        "${net}/partition.unknown/server" })
    public void shouldErrorWhenPartitionUnknown() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/partition.not.leader/client",
        "${net}/partition.not.leader/server"})
    public void shouldErrorWhenPartitionNotLeader() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/leader.not.available/client",
        "${net}/leader.not.available/server"})
    public void shouldLeaderNotAvailable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/storage.error/client",
        "${net}/storage.error/server"})
    public void shouldStorageError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/broker.disconnect/client",
        "${net}/broker.disconnect/server"})
    public void shouldRefreshMetaWhenBrokerDisconnects() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/network.exception/client",
        "${net}/network.exception/server"})
    public void shouldNetworkException() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.key/client",
        "${net}/message.key/server"})
    public void shouldSendMessageKey() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.key.null/client",
        "${net}/message.key.null/server"})
    public void shouldSendMessageKeyNull() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.key.with.value.null/client",
        "${net}/message.key.with.value.null/server"})
    public void shouldSendMessageKeyWithValueNull() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.key.with.value.distinct/client",
        "${net}/message.key.with.value.distinct/server"})
    public void shouldSendMessageKeyWithValueDistinct() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.key.with.header/client",
        "${net}/message.key.with.header/server"})
    public void shouldSendMessageKeyWithHeader() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.key.distinct/client",
        "${net}/message.key.distinct/server"})
    public void shouldSendMessageKeyDistinct() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.value/client",
        "${net}/message.value/server"})
    public void shouldSendMessageValue() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/messages.fragmented.crc/client",
        "${net}/messages.fragmented.crc/server"})
    public void shouldSendFragmentedMessagesWithCrc() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.empty.crc/client",
        "${net}/message.empty.crc/server"})
    public void shouldSendMessageEmptyWithCrc() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.null.crc/client",
        "${net}/message.null.crc/server"})
    public void shouldSendMessageNullWithCrc() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.producer.id/client",
        "${net}/message.producer.id/server"})
    public void shouldSendMessageValueWithProducerId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.values.producer.id/client",
        "${net}/message.values.producer.id/server"})
    public void shouldSendMessageValuesWithProducerId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.values.no.producer.id/client",
        "${net}/message.values.no.producer.id/server"})
    public void shouldSendMessageValuesNoProducerId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.values.request.pending/client",
        "${net}/message.values.request.pending/server"})
    public void shouldSendMessageValuesRequestPending() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.values.brokers.encode.slot.exhausted/client",
        "${net}/message.values.brokers.encode.slot.exhausted/server"})
    public void shouldSendMessageValuesToBrokersWithEncodeSlotExhausted() throws Exception
    {
        k3po.start();
        k3po.notifyBarrier("RELEASE_REQUEST");
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.value.fragmented.request.pending/client",
        "${net}/message.value.fragmented.request.pending/server"})
    public void shouldSendMessageValueFragmentedRequestPending() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.values.producer.id.changes/client",
        "${net}/message.values.producer.id.changes/server"})
    public void shouldSendMessageValuesWithProducerIdThatChanges() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.values.producer.id.acknowledged/client",
        "${net}/message.values.producer.id.acknowledged/server"})
    public void shouldSendMessageValuesWithProducerIdAcknowledged() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.values.producer.id.pipelined/client",
        "${net}/message.values.producer.id.pipelined/server"})
    public void shouldSendMessageValuesWithProducerIdPipelined() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.values.producer.id.pipelined.error/client",
        "${net}/message.values.producer.id.pipelined.error/server"})
    public void shouldRejectMessageValuesWithProducerIdPipelinedError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.values.producer.id.replay/client",
        "${net}/message.values.producer.id.replay/server"})
    public void shouldReplyMessageValuesWithProducerId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.value.null/client",
        "${net}/message.value.null/server"})
    public void shouldSendMessageValueNull() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.value.10k/client",
        "${net}/message.value.10k/server"})
    public void shouldSendMessageValue10k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.value.100k/client",
        "${net}/message.value.100k/server"})
    public void shouldSendMessageValue100k() throws Exception
    {
        k3po.finish();
    }

    @Ignore("TODO")
    @Test
    @Specification({
        "${net}/message.value.gzip/client",
        "${net}/message.value.gzip/server"})
    public void shouldSendMessageValueGzip() throws Exception
    {
        k3po.finish();
    }

    @Ignore("TODO")
    @Test
    @Specification({
        "${net}/message.value.snappy/client",
        "${net}/message.value.snappy/server"})
    public void shouldSendMessageValueSnappy() throws Exception
    {
        k3po.finish();
    }

    @Ignore("TODO")
    @Test
    @Specification({
        "${net}/message.value.lz4/client",
        "${net}/message.value.lz4/server"})
    public void shouldSendMessageValueLz4() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.value.distinct/client",
        "${net}/message.value.distinct/server"})
    public void shouldSendMessageValueDistinct() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.value.repeated/client",
        "${net}/message.value.repeated/server"})
    public void shouldSendMessageValueRepeated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.values.sequential/client",
        "${net}/message.values.sequential/server"})
    public void shouldSendMessagesValueSequential() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.header/client",
        "${net}/message.header/server"})
    public void shouldSendMessageHeader() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.headers.large/client",
        "${net}/message.headers.large/server"})
    public void shouldSendMessageHeadersLarge() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.header.null/client",
        "${net}/message.header.null/server"})
    public void shouldSendMessageHeaderNull() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.headers.distinct/client",
        "${net}/message.headers.distinct/server"})
    public void shouldSendMessageHeadersDistinct() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.headers.repeated/client",
        "${net}/message.headers.repeated/server"})
    public void shouldSendMessageHeadersRepeated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/message.too.large/client",
        "${net}/message.too.large/server"})
    public void shouldRejectMessageTooLarge() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Specification({
        "${net}/transaction.id.authorization.error/client",
        "${net}/transaction.id.authorization.error/server"})
    public void shouldRejectTransactionalIdAuthorizationError() throws Exception
    {
        k3po.finish();
    }
}
