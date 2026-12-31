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

import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_SERVER_BOOTSTRAP;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_SERVER_RECONNECT_DELAY;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfigurationTest.KAFKA_CACHE_CLIENT_CLEANUP_DELAY_NAME;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfigurationTest.KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX_NAME;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfigurationTest.KAFKA_CACHE_CLIENT_TRAILERS_SIZE_MAX_NAME;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfigurationTest.KAFKA_CACHE_MAX_MESSAGE_BYTES_NAME;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfigurationTest.KAFKA_CACHE_PRODUCE_CAPACITY_NAME;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfigurationTest.KAFKA_CACHE_PRODUCE_DIRECTORY_NAME;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfigurationTest.KAFKA_CACHE_PRODUCE_SEGMENT_BYTES_NAME;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfigurationTest.KAFKA_CACHE_SERVER_RECONNECT_DELAY_NAME;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_BUFFER_SLOT_CAPACITY;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_DRAIN_ON_CLOSE;
import static io.aklivity.zilla.runtime.engine.test.EngineRule.ENGINE_BUFFER_POOL_CAPACITY_NAME;
import static io.aklivity.zilla.runtime.engine.test.EngineRule.ENGINE_BUFFER_SLOT_CAPACITY_NAME;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.rules.RuleChain.outerRule;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;

import org.junit.Ignore;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;

import io.aklivity.k3po.runtime.junit.annotation.ScriptProperty;
import io.aklivity.k3po.runtime.junit.annotation.Specification;
import io.aklivity.k3po.runtime.junit.rules.K3poRule;
import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration;
import io.aklivity.zilla.runtime.engine.test.EngineRule;
import io.aklivity.zilla.runtime.engine.test.annotation.Configuration;
import io.aklivity.zilla.runtime.engine.test.annotation.Configure;

public class CacheProduceIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("app", "io/aklivity/zilla/specs/binding/kafka/streams/application/produce");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configure(ENGINE_BUFFER_SLOT_CAPACITY, 8192)
        .configure(KAFKA_CACHE_SERVER_BOOTSTRAP, false)
        .configure(KAFKA_CACHE_SERVER_RECONNECT_DELAY, 0)
        .configure(ENGINE_DRAIN_ON_CLOSE, false)
        .configurationRoot("io/aklivity/zilla/specs/binding/kafka/config")
        .external("app1")
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/topic.missing/client"})
    public void shouldRejectWhenTopicMissing() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.when.topic.yaml")
    @Specification({
        "${app}/topic.not.routed/client"})
    public void shouldRejectWhenTopicNotRouted() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/partition.unknown/client",
        "${app}/partition.unknown/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_CLIENT_CLEANUP_DELAY_NAME, value = "0")
    public void shouldRejectWhenPartitionUnknown() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.values.parallel/client",
        "${app}/idle.no.error.reconnect.parallel/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_SERVER_RECONNECT_DELAY_NAME, value = "1")
    public void shouldReconnectIdleNoErrorParallel() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value/client",
        "${app}/partition.not.leader.reconnect/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_SERVER_RECONNECT_DELAY_NAME, value = "1")
    public void shouldReconnectPartitionNotLeader() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.repeated/client",
        "${app}/partition.not.leader.reconnect.in.flight/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_SERVER_RECONNECT_DELAY_NAME, value = "1")
    public void shouldReconnectPartitionNotLeaderInFlight() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.repeated.after.reset/client",
        "${app}/message.value.after.partition.not.leader/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_SERVER_RECONNECT_DELAY_NAME, value = "1")
    public void shouldProduceMessageValueAfterPartitionNotLeader() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.repeated/client",
        "${app}/partition.not.leader.reconnect.in.flight.acknowledged/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_SERVER_RECONNECT_DELAY_NAME, value = "1")
    public void shouldReconnectPartitionNotLeaderInFlightAcknowledged() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value/client",
        "${app}/network.exception.reconnect/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_SERVER_RECONNECT_DELAY_NAME, value = "1")
    public void shouldReconnectNetworkException() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value/client",
        "${app}/partition.not.leader.reconnect.after.meta/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_SERVER_RECONNECT_DELAY_NAME, value = "1")
    public void shouldReconnectPartitionNotLeaderAfterMeta() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.values.parallel/client",
        "${app}/partition.not.leader.reconnect.parallel/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_SERVER_RECONNECT_DELAY_NAME, value = "1")
    public void shouldRetryPartitionNotLeaderMessageValues() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.value.model.authorization.yaml")
    @Specification({
        "${app}/message.values.authorization.distinct/client",
        "${app}/message.values.authorization.distinct/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_SERVER_RECONNECT_DELAY_NAME, value = "1")
    public void shouldSendMessageValuesAuthorizationDistinct() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.key/client",
        "${app}/message.key/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageKey() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.key.null/client",
        "${app}/message.key.null/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageKeyNull() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.key.with.value.null/client",
        "${app}/message.key.with.value.null/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageKeyWithValueNull() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.key.with.value.distinct/client",
        "${app}/message.key.with.value.distinct/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageKeyWithValueDistinct() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.key.with.header/client",
        "${app}/message.key.with.header/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageKeyWithHeader() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.key.distinct/client",
        "${app}/message.key.distinct/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageKeyDistinct() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value/client",
        "${app}/message.value/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageValue() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.repeated.acknowledged/client",
        "${app}/message.value.repeated.acknowledged/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_PRODUCE_SEGMENT_BYTES_NAME, value = "1024")
    @Configure(name = KAFKA_CACHE_MAX_MESSAGE_BYTES_NAME, value = "100")
    public void shouldReclaimAcknowledgedProduceSegments() throws Exception
    {
        k3po.finish();

        Properties properties = new Properties();
        properties.setProperty("zilla.engine.directory", "target/zilla-itests");
        KafkaConfiguration config = new KafkaConfiguration(new io.aklivity.zilla.runtime.engine.Configuration(properties));

        List<String> logs = produceLogs(config.cacheProduceDirectory());
        for (int attempt = 0; attempt < 50 && logs.size() != 1; attempt++)
        {
            Thread.sleep(100);
            logs = produceLogs(config.cacheProduceDirectory());
        }

        assertEquals(1, logs.size());
        assertNotEquals("0000000000000000000.log", logs.get(0));
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value/client",
        "${app}/message.value/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_PRODUCE_DIRECTORY_NAME, value = "produce-staging")
    public void shouldStageProduceInConfiguredDirectory() throws Exception
    {
        k3po.finish();

        Properties properties = new Properties();
        properties.setProperty("zilla.engine.directory", "target/zilla-itests");
        properties.setProperty(KAFKA_CACHE_PRODUCE_DIRECTORY_NAME, "produce-staging");
        KafkaConfiguration config = new KafkaConfiguration(new io.aklivity.zilla.runtime.engine.Configuration(properties));

        assertTrue(hasProduceLog(config.cacheProduceDirectory()));
        assertFalse(hasProduceLog(config.cacheFetchDirectory()));
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.leader.from.affinity/client",
        "${app}/message.value.leader.from.affinity/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageValueLeaderFromAffinity() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.meta.watch/client",
        "${app}/message.value.meta.watch/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageValueMetaWatch() throws Exception
    {
        k3po.start();
        k3po.awaitBarrier("META_WATCH_OPENED");
        k3po.notifyBarrier("OPEN_META");
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.null/client",
        "${app}/message.value.null/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageValueNull() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.after.fan.reply.abort/client",
        "${app}/message.value.after.fan.reply.abort/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageValueAfterFanReplyAbort() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.10k/client",
        "${app}/message.value.10k/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageValue10k() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.after.flushes/client",
        "${app}/message.value.after.flushes/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageValueAfterFlushes() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.100k/client",
        "${app}/message.value.100k/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageValue100k() throws Exception
    {
        k3po.finish();
    }

    @Ignore("TODO")
    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.gzip/client",
        "${app}/message.value.gzip/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageValueGzip() throws Exception
    {
        k3po.finish();
    }

    @Ignore("TODO")
    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.snappy/client",
        "${app}/message.value.snappy/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageValueSnappy() throws Exception
    {
        k3po.finish();
    }

    @Ignore("TODO")
    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.lz4/client",
        "${app}/message.value.lz4/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageValueLz4() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.distinct/client",
        "${app}/message.value.distinct/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageValueDistinct() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.header/client",
        "${app}/message.header/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageHeader() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.header.null/client",
        "${app}/message.header.null/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageHeaderNull() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.headers.distinct/client",
        "${app}/message.headers.distinct/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageHeadersDistinct() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.headers.repeated/client",
        "${app}/message.headers.repeated/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageHeadersRepeated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.trailer/client",
        "${app}/message.header/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageTrailer() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.trailers.overlap/client",
        "${app}/message.value.repeated/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageTrailersOverlap() throws Exception
    {
        k3po.finish();
    }

    // proves the produce path's encode-direction ModelEnvelope actually reaches the storage write path:
    // the client writes no header at all, so the "$.trace"="1234" header the broker-side script requires
    // can only have come from TestModel's envelope.set("$.trace", ...) call during encode, materialized
    // as a real Kafka header by KafkaCacheClientProduceFactory's trailers merge
    @Test
    @Configuration("cache.value.model.envelope.yaml")
    @Specification({
        "${app}/message.value.envelope/client",
        "${app}/message.value.envelope/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageValueEnvelope() throws Exception
    {
        k3po.finish();
    }

    // regression coverage for zilla#2461: a real protobuf value model, encoding the client's raw
    // protobuf bytes with an INIT-flagged fragment carrying no bytes yet (declaring the full length
    // via deferred()) followed by a FIN-flagged fragment carrying every byte -- the split the real
    // HTTP-to-Kafka produce mapping uses, and the shape that exposed writeProduceEntryContinue
    // re-deriving valuePaddingMax from a disk position the catalog framing had already overwritten
    @Test
    @Configuration("cache.value.model.protobuf.yaml")
    @Specification({
        "${app}/message.value.protobuf.fragmented/client",
        "${app}/message.value.protobuf.fragmented/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageValueProtobufFragmented() throws Exception
    {
        k3po.finish();
    }

    // proves a message whose envelope-collected trailer entries exceed the block claimed for them
    // (cache.client.trailers.size.max, deliberately sized to fit only the first of two configured
    // fields) drops the entry that overflows rather than corrupting or silently discarding everything
    // set before it: the broker-side script still requires the first field's header ("$.trace"), proving
    // KafkaCacheTrailerEnvelope kept what it already wrote once the second set() call exceeded the claim
    @Test
    @Configuration("cache.value.model.envelope.overflow.yaml")
    @Specification({
        "${app}/message.value.envelope.overflow/client",
        "${app}/message.value.envelope.overflow/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_CLIENT_TRAILERS_SIZE_MAX_NAME, value = "19")
    public void shouldSendMessageValueEnvelopeOverflow() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.sequential.acknowledged/client",
        "${app}/message.value.sequential.acknowledged/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_CLIENT_CLEANUP_DELAY_NAME, value = "0")
    public void shouldSendMessageValueSequentialAcknowledged() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.parallel.acknowledged/client",
        "${app}/message.value.parallel.acknowledged/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_CLIENT_CLEANUP_DELAY_NAME, value = "0")
    public void shouldSendMessageValueParallelAcknowledged() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.repeated/client",
        "${app}/message.value.repeated/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageValueRepeated() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.storage.none/client",
        "${app}/message.storage.none.cache/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_CLIENT_CLEANUP_DELAY_NAME, value = "0")
    @Configure(name = KAFKA_CACHE_SERVER_RECONNECT_DELAY_NAME, value = "0")
    @Configure(name = KAFKA_CACHE_PRODUCE_SEGMENT_BYTES_NAME, value = "1024")
    @Configure(name = KAFKA_CACHE_MAX_MESSAGE_BYTES_NAME, value = "100")
    @Configure(name = KAFKA_CACHE_PRODUCE_CAPACITY_NAME, value = "128")
    @Configure(name = KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX_NAME, value = "64")
    @Configure(name = KAFKA_CACHE_CLIENT_TRAILERS_SIZE_MAX_NAME, value = "32")
    public void shouldSendMessageStorageNone() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.event.produce.staging.undersized.yaml")
    @Specification({
        "${app}/message.storage.none/client",
        "${app}/message.storage.none.cache/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_CLIENT_CLEANUP_DELAY_NAME, value = "0")
    @Configure(name = KAFKA_CACHE_SERVER_RECONNECT_DELAY_NAME, value = "0")
    @Configure(name = KAFKA_CACHE_PRODUCE_SEGMENT_BYTES_NAME, value = "1024")
    @Configure(name = KAFKA_CACHE_MAX_MESSAGE_BYTES_NAME, value = "100")
    @Configure(name = KAFKA_CACHE_PRODUCE_CAPACITY_NAME, value = "128")
    @Configure(name = KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX_NAME, value = "64")
    @Configure(name = KAFKA_CACHE_CLIENT_TRAILERS_SIZE_MAX_NAME, value = "32")
    public void shouldSendMessageStorageNoneEventStagingUndersized() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.repeated.acknowledged.after.flush/client",
        "${app}/message.value.repeated.acknowledged.after.flush/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_PRODUCE_SEGMENT_BYTES_NAME, value = "1024")
    @Configure(name = KAFKA_CACHE_MAX_MESSAGE_BYTES_NAME, value = "100")
    @Configure(name = KAFKA_CACHE_PRODUCE_CAPACITY_NAME, value = "2048")
    @Configure(name = KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX_NAME, value = "64")
    @Configure(name = KAFKA_CACHE_CLIENT_TRAILERS_SIZE_MAX_NAME, value = "32")
    public void shouldSendMessageValueRepeatedAcknowledgedAfterFlush() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.values.acknowledged/client",
        "${app}/message.values.acknowledged/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_PRODUCE_SEGMENT_BYTES_NAME, value = "1024")
    @Configure(name = KAFKA_CACHE_MAX_MESSAGE_BYTES_NAME, value = "100")
    @Configure(name = KAFKA_CACHE_PRODUCE_CAPACITY_NAME, value = "1024")
    @Configure(name = KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX_NAME, value = "64")
    @Configure(name = KAFKA_CACHE_CLIENT_TRAILERS_SIZE_MAX_NAME, value = "32")
    public void shouldSendMessageValuesAcknowledged() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.values.ack.none/client",
        "${app}/message.values.ack.none/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_PRODUCE_SEGMENT_BYTES_NAME, value = "1024")
    @Configure(name = KAFKA_CACHE_MAX_MESSAGE_BYTES_NAME, value = "100")
    @Configure(name = KAFKA_CACHE_PRODUCE_CAPACITY_NAME, value = "1024")
    @Configure(name = KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX_NAME, value = "64")
    @Configure(name = KAFKA_CACHE_CLIENT_TRAILERS_SIZE_MAX_NAME, value = "32")
    public void shouldSendMessageValuesAckNone() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.values.partitions.reply.reset/client",
        "${app}/message.values.partitions.reply.reset/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_PRODUCE_SEGMENT_BYTES_NAME, value = "1024")
    @Configure(name = KAFKA_CACHE_MAX_MESSAGE_BYTES_NAME, value = "100")
    @Configure(name = KAFKA_CACHE_PRODUCE_CAPACITY_NAME, value = "1024")
    @Configure(name = KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX_NAME, value = "64")
    @Configure(name = KAFKA_CACHE_CLIENT_TRAILERS_SIZE_MAX_NAME, value = "32")
    public void shouldSendMessageValuesPartitionsReplyReset() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.values.partitions.interleaved/client",
        "${app}/message.values.partitions.interleaved/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_PRODUCE_SEGMENT_BYTES_NAME, value = "1024")
    @Configure(name = KAFKA_CACHE_MAX_MESSAGE_BYTES_NAME, value = "100")
    @Configure(name = KAFKA_CACHE_PRODUCE_CAPACITY_NAME, value = "1400")
    @Configure(name = KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX_NAME, value = "64")
    @Configure(name = KAFKA_CACHE_CLIENT_TRAILERS_SIZE_MAX_NAME, value = "32")
    @Configure(name = ENGINE_BUFFER_SLOT_CAPACITY_NAME, value = "256")
    public void shouldSendMessageValuesPartitionsInterleaved() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.values.partitions.three/client",
        "${app}/message.values.partitions.three/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_PRODUCE_SEGMENT_BYTES_NAME, value = "1024")
    @Configure(name = KAFKA_CACHE_MAX_MESSAGE_BYTES_NAME, value = "100")
    @Configure(name = KAFKA_CACHE_PRODUCE_CAPACITY_NAME, value = "1024")
    @Configure(name = KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX_NAME, value = "64")
    @Configure(name = KAFKA_CACHE_CLIENT_TRAILERS_SIZE_MAX_NAME, value = "32")
    @Configure(name = ENGINE_BUFFER_POOL_CAPACITY_NAME, value = "8192")
    public void shouldSendMessageValuesPartitionsThree() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.values.partitions/client",
        "${app}/message.values.partitions/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_PRODUCE_SEGMENT_BYTES_NAME, value = "1024")
    @Configure(name = KAFKA_CACHE_MAX_MESSAGE_BYTES_NAME, value = "100")
    @Configure(name = KAFKA_CACHE_PRODUCE_CAPACITY_NAME, value = "1024")
    @Configure(name = KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX_NAME, value = "64")
    @Configure(name = KAFKA_CACHE_CLIENT_TRAILERS_SIZE_MAX_NAME, value = "32")
    public void shouldSendMessageValuesPartitions() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.rejected/client",
        "${app}/message.value.rejected/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_CLIENT_CLEANUP_DELAY_NAME, value = "0")
    @Configure(name = KAFKA_CACHE_SERVER_RECONNECT_DELAY_NAME, value = "0")
    public void shouldRejectMessageValue() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.values.rejected/client",
        "${app}/message.values.rejected/server"})
    @ScriptProperty({"serverAddress \"zilla://streams/app1\""})
    @Configure(name = KAFKA_CACHE_CLIENT_CLEANUP_DELAY_NAME, value = "0")
    @Configure(name = KAFKA_CACHE_SERVER_RECONNECT_DELAY_NAME, value = "1")
    public void shouldRejectMessageValues() throws Exception
    {
        k3po.finish();
    }

    private static boolean hasProduceLog(
        Path directory) throws IOException
    {
        boolean found = false;
        if (Files.exists(directory))
        {
            try (Stream<Path> files = Files.walk(directory))
            {
                found = files.anyMatch(f -> f.getFileName().toString().endsWith(".log") &&
                    f.getParent().getFileName().toString().equals("test-0-0"));
            }
        }
        return found;
    }

    private static boolean isOnlyRolledLog(
        List<String> logs)
    {
        return logs.size() == 1 && !"0000000000000000000.log".equals(logs.get(0));
    }

    private static List<String> produceLogs(
        Path directory) throws IOException
    {
        List<String> logs = new ArrayList<>();
        if (Files.exists(directory))
        {
            Files.walkFileTree(directory, new SimpleFileVisitor<>()
            {
                @Override
                public FileVisitResult visitFile(
                    Path file,
                    BasicFileAttributes attributes)
                {
                    if (file.getFileName().toString().endsWith(".log") &&
                        file.getParent().getFileName().toString().equals("test-0-0"))
                    {
                        logs.add(file.getFileName().toString());
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(
                    Path file,
                    IOException failure) throws IOException
                {
                    if (!(failure instanceof NoSuchFileException))
                    {
                        throw failure;
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        }
        Collections.sort(logs);
        return logs;
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.repeated.acknowledged.each/client",
        "${app}/message.value.repeated.acknowledged.each/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageValueRepeatedAcknowledgedEach() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.repeated.acknowledged.each/client",
        "${app}/partition.not.leader.reconnect.in.flight.acknowledged.each/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    @Configure(name = KAFKA_CACHE_SERVER_RECONNECT_DELAY_NAME, value = "1")
    public void shouldReconnectPartitionNotLeaderInFlightAcknowledgedEach() throws Exception
    {
        k3po.finish();
    }

    @Test
    @Configuration("cache.yaml")
    @Specification({
        "${app}/message.value.repeated.acknowledged.batch/client",
        "${app}/message.value.repeated.acknowledged.batch/server"})
    @ScriptProperty("serverAddress \"zilla://streams/app1\"")
    public void shouldSendMessageValueRepeatedAcknowledgedBatch() throws Exception
    {
        k3po.finish();
    }
}
