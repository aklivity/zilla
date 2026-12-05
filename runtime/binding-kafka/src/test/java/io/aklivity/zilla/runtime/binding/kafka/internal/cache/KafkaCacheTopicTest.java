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
package io.aklivity.zilla.runtime.binding.kafka.internal.cache;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.Properties;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.String16FW;
import io.aklivity.zilla.runtime.engine.Configuration;

public class KafkaCacheTopicTest
{
    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void shouldSupplyPartition() throws Exception
    {
        KafkaConfiguration config = new KafkaConfiguration();
        Path location = config.cacheFetchDirectory().resolve("cache");
        KafkaCacheTopic topic = new KafkaCacheTopic(location, location, config, "cache", "test", long[]::new);

        KafkaCachePartition partitionA = topic.supplyFetchPartition(Clock.systemUTC(), 0);
        KafkaCachePartition partitionB = topic.supplyFetchPartition(Clock.systemUTC(), 0);

        assert partitionA == partitionB;
    }

    @Test
    public void shouldSupplyProduceDoorbellPerPartitionAndGroup() throws Exception
    {
        KafkaConfiguration config = new KafkaConfiguration();
        Path location = config.cacheFetchDirectory().resolve("cache");
        KafkaCacheTopic topic = new KafkaCacheTopic(location, location, config, "cache", "test", long[]::new);

        KafkaCacheDoorbell writer0 = topic.supplyProduceDoorbell(0, 0);
        KafkaCacheDoorbell writer1 = topic.supplyProduceDoorbell(0, 1);
        KafkaCacheDoorbell partition1 = topic.supplyProduceDoorbell(1, 0);

        assertSame(writer0, topic.supplyProduceDoorbell(0, 0));
        assertNotSame(writer0, writer1);
        assertNotSame(writer0, partition1);
        assertTrue(writer0.ring(1L));
        assertTrue(writer1.ring(2L));
        assertFalse(writer0.ring(3L));
    }

    @Test
    public void shouldDefaultProduceGroupsToWorkersOverPartitions()
    {
        assertEquals(8, KafkaCacheTopic.produceGroups(0, 32, 4));
        assertEquals(4, KafkaCacheTopic.produceGroups(0, 32, 8));
        assertEquals(2, KafkaCacheTopic.produceGroups(0, 32, 16));
        assertEquals(1, KafkaCacheTopic.produceGroups(0, 32, 32));
        assertEquals(1, KafkaCacheTopic.produceGroups(0, 32, 64));
        assertEquals(11, KafkaCacheTopic.produceGroups(0, 32, 3));
        assertEquals(7, KafkaCacheTopic.produceGroups(0, 32, 5));
        assertEquals(1, KafkaCacheTopic.produceGroups(0, 4, 16));
        assertEquals(2, KafkaCacheTopic.produceGroups(0, 4, 3));
        assertEquals(32, KafkaCacheTopic.produceGroups(0, 32, 1));
        assertEquals(32, KafkaCacheTopic.produceGroups(0, 32, 0));
    }

    @Test
    public void shouldLimitProduceGroupsToWorkersWhenConfigured()
    {
        assertEquals(4, KafkaCacheTopic.produceGroups(4, 32, 4));
        assertEquals(1, KafkaCacheTopic.produceGroups(1, 32, 4));
        assertEquals(32, KafkaCacheTopic.produceGroups(64, 32, 4));
        assertEquals(32, KafkaCacheTopic.produceGroups(32, 32, 4));
    }

    @Test
    public void shouldKeepProduceGroupsOnceSupplied() throws Exception
    {
        KafkaConfiguration config = new KafkaConfiguration();
        Path location = config.cacheFetchDirectory().resolve("cache");
        KafkaCacheTopic topic = new KafkaCacheTopic(location, location, config, "cache", "test", long[]::new);

        assertEquals(8, topic.supplyProduceGroups(0, 32, 4));
        assertEquals(8, topic.supplyProduceGroups(0, 32, 16));
        assertEquals(8, topic.supplyProduceGroups(2, 32, 4));
    }

    @Test
    public void shouldDescribeObject() throws Exception
    {
        KafkaConfiguration config = new KafkaConfiguration();
        Path location = config.cacheFetchDirectory().resolve("cache");

        KafkaCacheTopic topic = new KafkaCacheTopic(location, location, config, "cache", "test", long[]::new);

        assertEquals("cache", topic.cache());
        assertEquals("test", topic.name());
        assertEquals("[cache] test", topic.toString());
    }

    @Test
    public void shouldStageProducePartitionInProduceLocation() throws Exception
    {
        KafkaConfiguration config = new KafkaConfiguration();
        Path location = tempFolder.newFolder().toPath().resolve("cache");
        Path produceLocation = tempFolder.newFolder().toPath().resolve("cache");
        KafkaCacheTopic topic =
            new KafkaCacheTopic(location, produceLocation, config, "cache", "test", long[]::new);

        topic.supplyProducePartition(Clock.systemUTC(), 0, 1);

        assertTrue(Files.isDirectory(produceLocation.resolve("test-0-1")));
        assertFalse(Files.exists(location.resolve("test-0-1")));
    }

    @Test
    public void shouldStageProduceWithProduceSegmentSize() throws Exception
    {
        Properties properties = new Properties();
        properties.setProperty("zilla.binding.kafka.cache.produce.segment.bytes", "1048576");
        KafkaConfiguration config = new KafkaConfiguration(new Configuration(properties));
        Path location = tempFolder.newFolder().toPath().resolve("cache");
        KafkaCacheTopic topic =
            new KafkaCacheTopic(location, location, config, "cache", "test", long[]::new);

        KafkaCachePartition produce = topic.supplyProducePartition(Clock.systemUTC(), 0, 0);
        KafkaCachePartition fetch = topic.supplyFetchPartition(Clock.systemUTC(), 0);

        assertEquals(1048576, produce.segmentBytes());
        assertEquals(config.cacheFetchSegmentBytes(), fetch.segmentBytes());
    }

    @Test
    public void shouldNotApplyDescribeConfigToProduceStaging() throws Exception
    {
        Properties properties = new Properties();
        properties.setProperty("zilla.engine.workers", "1");
        properties.setProperty("zilla.binding.kafka.cache.produce.capacity", Long.toString(64L * 64 * 1024 * 1024));
        KafkaConfiguration config = new KafkaConfiguration(new Configuration(properties));
        Path location = tempFolder.newFolder().toPath().resolve("cache");
        KafkaCacheTopic topic =
            new KafkaCacheTopic(location, location, config, "cache", "test", long[]::new);

        topic.config().onChanged(new String16FW("segment.bytes"), new String16FW("4096"));
        KafkaCachePartition produce = topic.supplyProducePartition(Clock.systemUTC(), 0, 0);
        KafkaCachePartition fetch = topic.supplyFetchPartition(Clock.systemUTC(), 0);

        assertEquals(config.cacheProduceSegmentBytes(), produce.segmentBytes());
        assertEquals(4096, fetch.segmentBytes());
    }
}
