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
package io.aklivity.zilla.runtime.binding.kafka.internal.stream;

import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_BUFFER_SLOT_CAPACITY;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_DRAIN_ON_CLOSE;
import static io.aklivity.zilla.runtime.engine.test.EngineRule.ENGINE_BUFFER_POOL_CAPACITY_NAME;
import static io.aklivity.zilla.runtime.engine.test.EngineRule.ENGINE_BUFFER_SLOT_CAPACITY_NAME;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.rules.RuleChain.outerRule;

import org.junit.Ignore;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;

import io.aklivity.k3po.runtime.junit.annotation.ScriptProperty;
import io.aklivity.k3po.runtime.junit.annotation.Specification;
import io.aklivity.k3po.runtime.junit.rules.K3poRule;
import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfigurationTest;
import io.aklivity.zilla.runtime.engine.test.EngineRule;
import io.aklivity.zilla.runtime.engine.test.annotation.Configuration;
import io.aklivity.zilla.runtime.engine.test.annotation.Configure;

public class ClientProduceIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("net", "io/aklivity/zilla/specs/binding/kafka/streams/network/produce.v3")
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/kafka/streams/application/produce");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configure(ENGINE_DRAIN_ON_CLOSE, false)
        .configure(ENGINE_BUFFER_SLOT_CAPACITY, 8192)
        .configurationRoot("io/aklivity/zilla/specs/binding/kafka/config")
        .external("net0")
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/topic.missing/client"})
    public void shouldRejectWhenTopicMissing() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/partition.unknown/client",
        "${net}/partition.unknown/server"})
    public void shouldRejectWhenPartitionUnknown() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/partition.not.leader/client",
        "${net}/partition.not.leader/server"})
    public void shouldRejectPartitionNotLeader() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/leader.not.available/client",
        "${net}/leader.not.available/server"})
    public void shouldRejectLeaderNotAvailable() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/storage.error/client",
        "${net}/storage.error/server"})
    public void shouldRejectStorageError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/leader.not.available/client",
        "${net}/broker.disconnect/server"})
    public void shouldRefreshMetaWhenBrokerDisconnects() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/network.exception/client",
        "${net}/network.exception/server"})
    public void shouldRejectNetworkException() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.key/client",
        "${net}/message.key/server"})
    public void shouldSendMessageKey() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.key.null/client",
        "${net}/message.key.null/server"})
    public void shouldSendMessageKeyNull() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.key.with.value.null/client",
        "${net}/message.key.with.value.null/server"})
    public void shouldSendMessageKeyWithValueNull() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.key.with.value.distinct/client",
        "${net}/message.key.with.value.distinct/server"})
    public void shouldSendMessageKeyWithValueDistinct() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.key.with.header/client",
        "${net}/message.key.with.header/server"})
    public void shouldSendMessageKeyWithHeader() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.key.distinct/client",
        "${net}/message.key.distinct/server"})
    public void shouldSendMessageKeyDistinct() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.producer.id/client",
        "${net}/message.producer.id/server"})
    public void shouldSendMessageValueWithProducerId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.producer.id/client",
        "${net}/message.values.producer.id/server"})
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_REQUEST_MILLIS_NAME, value = "200")
    public void shouldSendMessageValuesWithProducerId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.request.pending/client",
        "${net}/message.values.request.pending/server"})
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_REQUEST_MILLIS_NAME, value = "50")
    public void shouldSendMessageValuesRequestPending() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("RECORD_WRITTEN");
        Thread.sleep(250);
        k3po.notifyBarrier("REQUEST_ENCODED");
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.brokers.encode.slot.exhausted/client",
        "${net}/message.values.brokers.encode.slot.exhausted/server"})
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_REQUEST_MILLIS_NAME, value = "50")
    @Configure(name = ENGINE_BUFFER_POOL_CAPACITY_NAME, value = "8192")
    public void shouldResetMessageValuesWhenEncodeSlotExhausted() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("SENT_FIRST_RECORD");
        Thread.sleep(250);
        k3po.notifyBarrier("RELEASE_REQUEST");
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.value.fragmented.request.pending/client",
        "${net}/message.value.fragmented.request.pending/server"})
    public void shouldSendMessageValueFragmentedRequestPending() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("FRAGMENTS_WRITTEN");
        Thread.sleep(250);
        k3po.notifyBarrier("REQUEST_ENCODED");
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.no.producer.id/client",
        "${net}/message.values.no.producer.id/server"})
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_REQUEST_MILLIS_NAME, value = "200")
    public void shouldSendMessageValuesNoProducerId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.producer.id.replay/client",
        "${net}/message.values.producer.id.replay/server"})
    public void shouldReplyMessageValuesWithProducerId() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.producer.id.changes/client",
        "${net}/message.values.producer.id.changes/server"})
    public void shouldReplyMessageValuesWithProducerIdThatChanges() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.producer.id.changes/client",
        "${net}/message.values.producer.id.acknowledged/server"})
    public void shouldSendMessageValuesWithProducerIdAcknowledged() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.producer.id.pipelined/client",
        "${net}/message.values.producer.id.pipelined/server"})
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT_NAME, value = "2")
    public void shouldSendMessageValuesWithProducerIdPipelined() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.producer.id.pipelined/client",
        "${net}/message.values.producer.id.pipelined.responses.coalesced/server"})
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT_NAME, value = "2")
    public void shouldDecodeCoalescedPipelinedResponses() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.producer.id.pipelined/client",
        "${net}/message.values.producer.id.pipelined.responses.split/server"})
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT_NAME, value = "2")
    public void shouldDecodeSplitPipelinedResponses() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.producer.id.pipelined.response.pending/client",
        "${net}/message.values.producer.id.pipelined.response.pending.after.topic.count/server"})
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT_NAME, value = "2")
    public void shouldDecodeResponseSplitAfterTopicCountWhileNextRequestEncoded() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.producer.id.pipelined.response.pending/client",
        "${net}/message.values.producer.id.pipelined.response.pending.inside.topic.name/server"})
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT_NAME, value = "2")
    public void shouldDecodeResponseSplitInsideTopicNameWhileNextRequestEncoded() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.producer.id.pipelined.response.pending/client",
        "${net}/message.values.producer.id.pipelined.response.pending.after.partition.count/server"})
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT_NAME, value = "2")
    public void shouldDecodeResponseSplitAfterPartitionCountWhileNextRequestEncoded() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.producer.id.pipelined.response.pending/client",
        "${net}/message.values.producer.id.pipelined.response.pending.before.trailer/server"})
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT_NAME, value = "2")
    public void shouldDecodeResponseSplitBeforeTrailerWhileNextRequestEncoded() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.producer.id.pipelined.error/client",
        "${net}/message.values.producer.id.pipelined.error/server"})
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT_NAME, value = "3")
    public void shouldRejectMessageValuesWithProducerIdPipelinedError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.large.pipelined/client",
        "${net}/message.values.large.pipelined/server"})
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "2048")
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT_NAME, value = "2")
    public void shouldSendMessageValuesLargePipelined() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.large.pipelined/client",
        "${net}/message.values.large.pipelined/server"})
    @ScriptProperty("networkAcceptWindow 600")
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "2048")
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT_NAME, value = "2")
    public void shouldSendMessageValuesLargePipelinedPartialNetworkWrite() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.large.pipelined/client",
        "${net}/message.values.large.in.flight.one/server"})
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "2048")
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT_NAME, value = "1")
    public void shouldSendMessageValuesLargeInFlightOne() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.large.pipelined.error/client",
        "${net}/message.values.large.pipelined.error/server"})
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "2048")
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT_NAME, value = "2")
    public void shouldRejectMessageValuesLargePipelinedError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.value/client",
        "${net}/message.value/server"})
    public void shouldSendMessageValue() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.value.window.before.begin/client",
        "${net}/message.value/server"})
    public void shouldMessageValueWindowBeforeBegin() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.empty.crc/client",
        "${net}/message.empty.crc/server"})
    public void shouldSendMessageEmptyWithCrc() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.null.crc/client",
        "${net}/message.null.crc/server"})
    public void shouldSendMessageNullWithCrc() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/messages.fragmented.crc/client",
        "${net}/messages.fragmented.crc/server"})
    public void shouldSendFragmentedMessagesWithCrc() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.value.null/client",
        "${net}/message.value.null/server"})
    public void shouldSendMessageValueNull() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.value.10k/client",
        "${net}/message.value.10k/server"})
    public void shouldSendMessageValue10k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.value.10k/client",
        "${net}/message.value.10k/server"})
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_BYTES_NAME, value = "7680")
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "16384")
    public void shouldSendMessageValue10kWithSlotLargerThanProduceMaxBytes() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.value.100k/client",
        "${net}/message.value.100k/server"})
    public void shouldSendMessageValue100k() throws Exception
    {
        k3po.finish();
    }

    @Ignore("TODO")
    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.value.gzip/client",
        "${net}/message.value.gzip/server"})
    public void shouldSendMessageValueGzip() throws Exception
    {
        k3po.finish();
    }

    @Ignore("TODO")
    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.value.snappy/client",
        "${net}/message.value.snappy/server"})
    public void shouldSendMessageValueSnappy() throws Exception
    {
        k3po.finish();
    }

    @Ignore("TODO")
    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.value.lz4/client",
        "${net}/message.value.lz4/server"})
    public void shouldSendMessageValueLz4() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.value.distinct/client",
        "${net}/message.value.distinct/server"})
    public void shouldSendMessageValueDistinct() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.header/client",
        "${net}/message.header/server"})
    public void shouldSendMessageHeader() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.header.null/client",
        "${net}/message.header.null/server"})
    public void shouldSendMessageHeaderNull() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.headers.distinct/client",
        "${net}/message.headers.distinct/server"})
    public void shouldSendMessageHeadersDistinct() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.headers.repeated/client",
        "${net}/message.headers.repeated/server"})
    public void shouldSendMessageHeadersRepeated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.value.repeated/client",
        "${net}/message.value.repeated/server"})
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_REQUEST_MILLIS_NAME, value = "200")
    public void shouldSendMessageValueRepeated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.headers.large/client",
        "${net}/message.headers.large/server"})
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "4096")
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT_NAME, value = "1")
    public void shouldSendMessageHeadersLarge() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.value.repeated.fragmented/client",
        "${net}/message.value.repeated/server"})
    @Configure(name = KafkaConfigurationTest.KAFKA_CLIENT_PRODUCE_MAX_REQUEST_MILLIS_NAME, value = "200")
    public void shouldSendMessageValueRepeatedWhenFragmented() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.yaml")
    @Specification({
        "${app}/message.values.sequential/client",
        "${net}/message.values.sequential/server"})
    public void shouldSendMessageValueSequential() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.event.produce.error.yaml")
    @Specification({
        "${app}/message.too.large/client",
        "${net}/message.too.large/server"})
    public void shouldHandleProduceError() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("client.event.transactional.id.authorization.error.yaml")
    @Specification({
        "${app}/transaction.id.authorization.error/client",
        "${net}/transaction.id.authorization.error/server"})
    public void shouldHandleTransactionalIdAuthorizationError() throws Exception
    {
        k3po.finish();
    }
}
