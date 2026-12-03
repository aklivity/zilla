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
package io.aklivity.zilla.runtime.binding.kafka.internal;

import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_CLIENT_CLEANUP_DELAY;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_CLIENT_PRODUCE_PLACEMENT_BY_WRITER;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_CLIENT_TRAILERS_SIZE_MAX;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_FETCH_DIRECTORY;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_FETCH_RETENTION_BYTES;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_FETCH_RETENTION_MILLIS;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_FETCH_RETENTION_MILLIS_MAX;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_FETCH_SEGMENT_BYTES;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_FETCH_SEGMENT_INDEX_BYTES;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_PRODUCE_CAPACITY;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_PRODUCE_DIRECTORY;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_PRODUCE_SEGMENT_BYTES;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_PRODUCE_SEGMENT_INDEX_BYTES;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_SERVER_RECONNECT_DELAY;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_SERVER_SHARE_LOCK_MARGIN_PERCENT;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_SERVER_SHARE_STAGING_MAX_BYTES;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_SERVER_SHARE_STAGING_SEGMENT_BYTES;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CACHE_SERVER_TRAILERS_SIZE_MAX;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CLIENT_API_VERSIONS;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CLIENT_CONNECTION_POOL_CLEANUP_MILLIS;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CLIENT_DESCRIBE_CONFIG_INCLUDE_SYNONYMS;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CLIENT_INSTANCE_ID;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CLIENT_META_MAX_AGE_MILLIS;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CLIENT_PRODUCE_MAX_BYTES;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CLIENT_PRODUCE_MAX_REQUEST_MILLIS;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CLIENT_RECONNECT_DELAY;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CLIENT_SASL_SCRAM_NONCE;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CLIENT_SHARE_FETCH_MAX_BYTES;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CLIENT_SHARE_FETCH_MAX_RECORDS;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CLIENT_SHARE_FETCH_MAX_WAIT_MILLIS;
import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CLIENT_SHARE_FETCH_MIN_BYTES;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_CACHE_DIRECTORY;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_DIRECTORY;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import io.aklivity.zilla.runtime.engine.Configuration;

public class KafkaConfigurationTest
{
    public static final String KAFKA_CLIENT_PRODUCE_MAX_REQUEST_MILLIS_NAME =
            "zilla.binding.kafka.client.produce.max.request.millis";
    public static final String KAFKA_CLIENT_PRODUCE_MAX_BYTES_NAME = "zilla.binding.kafka.client.produce.max.bytes";
    public static final String KAFKA_CACHE_CLIENT_PRODUCE_PLACEMENT_BY_WRITER_NAME =
        "zilla.binding.kafka.cache.client.produce.placement.by.writer";
    public static final String KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT_NAME = "zilla.binding.kafka.client.produce.max.in.flight";
    public static final String KAFKA_CLIENT_CONNECTION_POOL_CLEANUP_MILLIS_NAME =
        "zilla.binding.kafka.client.connection.pool.cleanup.millis";
    public static final String KAFKA_CACHE_SERVER_RECONNECT_DELAY_NAME = "zilla.binding.kafka.cache.server.reconnect";
    public static final String KAFKA_CACHE_CLIENT_CLEANUP_DELAY_NAME = "zilla.binding.kafka.cache.client.cleanup.delay";
    public static final String KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX_NAME =
        "zilla.binding.kafka.cache.client.produce.key.headers.size.max";
    public static final String KAFKA_CACHE_CLIENT_TRAILERS_SIZE_MAX_NAME =
        "zilla.binding.kafka.cache.client.trailers.size.max";
    public static final String KAFKA_CACHE_SERVER_TRAILERS_SIZE_MAX_NAME =
        "zilla.binding.kafka.cache.server.trailers.size.max";
    public static final String KAFKA_CLIENT_SASL_SCRAM_NONCE_NAME = "zilla.binding.kafka.client.sasl.scram.nonce";
    public static final String KAFKA_CLIENT_INSTANCE_ID_NAME = "zilla.binding.kafka.client.instance.id";
    public static final String KAFKA_CLIENT_DESCRIBE_CONFIG_INCLUDE_SYNONYMS_NAME =
        "zilla.binding.kafka.client.describe.config.include.synonyms";
    public static final String KAFKA_CLIENT_API_VERSIONS_NAME = "zilla.binding.kafka.client.api.versions";
    public static final String KAFKA_CLIENT_META_MAX_AGE_MILLIS_NAME = "zilla.binding.kafka.client.meta.max.age.ms";
    public static final String KAFKA_CLIENT_RECONNECT_DELAY_NAME = "zilla.binding.kafka.client.reconnect";
    public static final String KAFKA_CLIENT_SHARE_FETCH_MAX_WAIT_MILLIS_NAME =
        "zilla.binding.kafka.client.share.fetch.max.wait.millis";
    public static final String KAFKA_CLIENT_SHARE_FETCH_MIN_BYTES_NAME = "zilla.binding.kafka.client.share.fetch.min.bytes";
    public static final String KAFKA_CLIENT_SHARE_FETCH_MAX_BYTES_NAME = "zilla.binding.kafka.client.share.fetch.max.bytes";
    public static final String KAFKA_CLIENT_SHARE_FETCH_MAX_RECORDS_NAME = "zilla.binding.kafka.client.share.fetch.max.records";
    public static final String KAFKA_CACHE_SERVER_SHARE_STAGING_MAX_BYTES_NAME =
        "zilla.binding.kafka.cache.server.share.staging.max.bytes";
    public static final String KAFKA_CACHE_SERVER_SHARE_STAGING_SEGMENT_BYTES_NAME =
        "zilla.binding.kafka.cache.server.share.staging.segment.bytes";
    public static final String KAFKA_CACHE_SERVER_SHARE_LOCK_MARGIN_PERCENT_NAME =
        "zilla.binding.kafka.cache.server.share.lock.margin.percent";

    public static final String KAFKA_CACHE_PRODUCE_DIRECTORY_NAME = "zilla.binding.kafka.cache.produce.directory";
    public static final String KAFKA_CACHE_PRODUCE_CAPACITY_NAME = "zilla.binding.kafka.cache.produce.capacity";
    public static final String KAFKA_CACHE_PRODUCE_SEGMENT_BYTES_NAME = "zilla.binding.kafka.cache.produce.segment.bytes";
    public static final String KAFKA_CACHE_MAX_MESSAGE_BYTES_NAME = "zilla.binding.kafka.cache.max.message.bytes";
    public static final String KAFKA_CACHE_PRODUCE_SEGMENT_INDEX_BYTES_NAME =
        "zilla.binding.kafka.cache.produce.segment.index.bytes";
    public static final String KAFKA_CACHE_FETCH_DIRECTORY_NAME = "zilla.binding.kafka.cache.fetch.directory";
    public static final String KAFKA_CACHE_FETCH_SEGMENT_BYTES_NAME = "zilla.binding.kafka.cache.fetch.segment.bytes";
    public static final String KAFKA_CACHE_FETCH_SEGMENT_INDEX_BYTES_NAME =
        "zilla.binding.kafka.cache.fetch.segment.index.bytes";
    public static final String KAFKA_CACHE_FETCH_RETENTION_MILLIS_NAME = "zilla.binding.kafka.cache.fetch.retention.ms";
    public static final String KAFKA_CACHE_FETCH_RETENTION_MILLIS_MAX_NAME =
        "zilla.binding.kafka.cache.fetch.retention.ms.max";
    public static final String KAFKA_CACHE_FETCH_RETENTION_BYTES_NAME = "zilla.binding.kafka.cache.fetch.retention.bytes";

    @Rule
    public final TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void shouldDeriveProduceCapacityFromUsableSpaceWhenDiskBacked()
    {
        assertEquals(750L, KafkaConfiguration.deriveProduceCapacity(false, 100L, 1000L, 0L, 0.25, 0.75, false, 0L));
    }

    @Test
    public void shouldDeriveProduceCapacityFromMemoryWhenMemoryBackedAndMemoryIsSmaller()
    {
        assertEquals(250L, KafkaConfiguration.deriveProduceCapacity(true, 1000L, 10000L, 0L, 0.25, 0.75, false, 0L));
    }

    @Test
    public void shouldDeriveProduceCapacityFromUsableSpaceWhenMemoryBackedAndSpaceIsSmaller()
    {
        assertEquals(75L, KafkaConfiguration.deriveProduceCapacity(true, 10000L, 100L, 0L, 0.25, 0.75, false, 0L));
    }

    @Test
    public void shouldSubtractRingBytesWhenProduceDirectoryShareFileStoreWithEngineDirectory()
    {
        assertEquals(650L, KafkaConfiguration.deriveProduceCapacity(false, 100L, 1000L, 0L, 0.25, 0.75, true, 100L));
    }

    @Test
    public void shouldNotSubtractRingBytesWhenProduceDirectoryHasItsOwnFileStore()
    {
        assertEquals(750L, KafkaConfiguration.deriveProduceCapacity(false, 100L, 1000L, 0L, 0.25, 0.75, false, 100L));
    }

    @Test
    public void shouldNotDeriveNegativeProduceCapacityWhenRingBytesExceedBudget()
    {
        assertEquals(0L, KafkaConfiguration.deriveProduceCapacity(false, 100L, 100L, 0L, 0.25, 0.75, true, 500L));
    }

    @Test
    public void shouldNotDeriveProduceCapacityFromNoUsableSpace()
    {
        assertEquals(0L, KafkaConfiguration.deriveProduceCapacity(true, 1000L, 0L, 0L, 0.25, 0.75, false, 0L));
    }

    @Test
    public void shouldCountExistingProduceFilesAsAvailableSpace()
    {
        assertEquals(1125L, KafkaConfiguration.deriveProduceCapacity(false, 100L, 1000L, 500L, 0.25, 0.75, false, 0L));
    }

    @Test
    public void shouldDeriveProduceCapacityOfSixteenGibTmpfsForThirtyTwoWorkers()
    {
        final long gib = 1024L * 1024L * 1024L;
        final long capacity = KafkaConfiguration.deriveProduceCapacity(true, 64 * gib, 16 * gib, 0L, 0.25, 0.75, false, 0L);

        assertEquals(12 * gib, capacity);
        assertEquals(384L * 1024L * 1024L, capacity / 32);
    }

    @Test
    public void shouldDetectMemoryBackedFileStoreTypes()
    {
        assertTrue(KafkaConfiguration.isMemoryBackedFileStoreType("tmpfs"));
        assertTrue(KafkaConfiguration.isMemoryBackedFileStoreType("TMPFS"));
        assertTrue(KafkaConfiguration.isMemoryBackedFileStoreType("ramfs"));
        assertFalse(KafkaConfiguration.isMemoryBackedFileStoreType("ext4"));
        assertFalse(KafkaConfiguration.isMemoryBackedFileStoreType("xfs"));
        assertFalse(KafkaConfiguration.isMemoryBackedFileStoreType("overlay"));
        assertFalse(KafkaConfiguration.isMemoryBackedFileStoreType(null));
    }

    @Test
    public void shouldSumSizeOfExistingProduceFiles() throws Exception
    {
        File directory = tempFolder.newFolder();
        Files.write(new File(directory, "a.log").toPath(), new byte[1000]);
        File nested = new File(directory, "topic-0");
        Files.createDirectories(nested.toPath());
        Files.write(new File(nested, "b.log").toPath(), new byte[234]);

        assertEquals(1234L, KafkaConfiguration.sizeOfFiles(directory.toPath()));
        assertEquals(0L, KafkaConfiguration.sizeOfFiles(new File(directory, "missing").toPath()));
    }

    @Test
    public void shouldDetectSharedFileStoreOfDirectoriesOnTheSameFileSystem() throws Exception
    {
        assertTrue(KafkaConfiguration.sameFileStore(tempFolder.newFolder().toPath(), tempFolder.newFolder().toPath()));
    }

    @Test
    public void shouldPreferExplicitProduceCapacityOverDerivedDefault() throws Exception
    {
        Properties properties = new Properties();
        properties.setProperty("zilla.engine.directory", tempFolder.newFolder().getAbsolutePath());
        properties.setProperty("zilla.binding.kafka.cache.produce.capacity", "12345");

        assertEquals(12345L, new KafkaConfiguration(new Configuration(properties)).cacheProduceCapacity());
    }

    @Test
    public void shouldDeriveProduceCapacityFromProduceDirectoryFileStoreByDefault() throws Exception
    {
        File directory = tempFolder.newFolder();
        Properties properties = new Properties();
        properties.setProperty("zilla.engine.directory", directory.getAbsolutePath());

        long capacity = new KafkaConfiguration(new Configuration(properties)).cacheProduceCapacity();

        assertTrue(capacity < Long.MAX_VALUE);
        assertTrue(capacity <= (long) (0.75 * directory.getUsableSpace()));
    }

    @Test
    public void shouldDeriveProduceCapacityFromExistingAncestorWhenProduceDirectoryDoesNotExist() throws Exception
    {
        File directory = tempFolder.newFolder();
        Properties properties = new Properties();
        properties.setProperty("zilla.engine.directory", directory.getAbsolutePath());
        properties.setProperty("zilla.binding.kafka.cache.produce.directory",
            new File(directory, "missing/produce").getAbsolutePath());

        long capacity = new KafkaConfiguration(new Configuration(properties)).cacheProduceCapacity();

        assertTrue(capacity < Long.MAX_VALUE);
        assertTrue(capacity <= (long) (0.75 * directory.getUsableSpace()));
    }

    @Test
    public void shouldVerifyConstants() throws Exception
    {
        assertEquals(KAFKA_CLIENT_PRODUCE_MAX_REQUEST_MILLIS.name(), KAFKA_CLIENT_PRODUCE_MAX_REQUEST_MILLIS_NAME);
        assertEquals(KAFKA_CLIENT_CONNECTION_POOL_CLEANUP_MILLIS.name(), KAFKA_CLIENT_CONNECTION_POOL_CLEANUP_MILLIS_NAME);
        assertEquals(KAFKA_CLIENT_PRODUCE_MAX_BYTES.name(), KAFKA_CLIENT_PRODUCE_MAX_BYTES_NAME);
        assertEquals(KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT.name(), KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT_NAME);
        assertEquals(KAFKA_CACHE_CLIENT_PRODUCE_PLACEMENT_BY_WRITER.name(),
            KAFKA_CACHE_CLIENT_PRODUCE_PLACEMENT_BY_WRITER_NAME);
        assertEquals(KAFKA_CACHE_SERVER_RECONNECT_DELAY.name(), KAFKA_CACHE_SERVER_RECONNECT_DELAY_NAME);
        assertEquals(KAFKA_CACHE_CLIENT_CLEANUP_DELAY.name(), KAFKA_CACHE_CLIENT_CLEANUP_DELAY_NAME);
        assertEquals(KAFKA_CACHE_CLIENT_TRAILERS_SIZE_MAX.name(), KAFKA_CACHE_CLIENT_TRAILERS_SIZE_MAX_NAME);
        assertEquals(KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX.name(),
            KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX_NAME);
        assertEquals(KAFKA_CACHE_SERVER_TRAILERS_SIZE_MAX.name(), KAFKA_CACHE_SERVER_TRAILERS_SIZE_MAX_NAME);
        assertEquals(KAFKA_CLIENT_SASL_SCRAM_NONCE.name(), KAFKA_CLIENT_SASL_SCRAM_NONCE_NAME);
        assertEquals(KAFKA_CLIENT_INSTANCE_ID.name(), KAFKA_CLIENT_INSTANCE_ID_NAME);
        assertEquals(KAFKA_CACHE_PRODUCE_DIRECTORY.name(), KAFKA_CACHE_PRODUCE_DIRECTORY_NAME);
        assertEquals(KAFKA_CACHE_PRODUCE_CAPACITY.name(), KAFKA_CACHE_PRODUCE_CAPACITY_NAME);
        assertEquals(KAFKA_CACHE_PRODUCE_SEGMENT_BYTES.name(), KAFKA_CACHE_PRODUCE_SEGMENT_BYTES_NAME);
        assertEquals(KAFKA_CACHE_PRODUCE_SEGMENT_INDEX_BYTES.name(), KAFKA_CACHE_PRODUCE_SEGMENT_INDEX_BYTES_NAME);
        assertEquals(KAFKA_CACHE_FETCH_DIRECTORY.name(), KAFKA_CACHE_FETCH_DIRECTORY_NAME);
        assertEquals(KAFKA_CACHE_FETCH_SEGMENT_BYTES.name(), KAFKA_CACHE_FETCH_SEGMENT_BYTES_NAME);
        assertEquals(KAFKA_CACHE_FETCH_SEGMENT_INDEX_BYTES.name(), KAFKA_CACHE_FETCH_SEGMENT_INDEX_BYTES_NAME);
        assertEquals(KAFKA_CACHE_FETCH_RETENTION_MILLIS.name(), KAFKA_CACHE_FETCH_RETENTION_MILLIS_NAME);
        assertEquals(KAFKA_CACHE_FETCH_RETENTION_MILLIS_MAX.name(), KAFKA_CACHE_FETCH_RETENTION_MILLIS_MAX_NAME);
        assertEquals(KAFKA_CACHE_FETCH_RETENTION_BYTES.name(), KAFKA_CACHE_FETCH_RETENTION_BYTES_NAME);
        assertEquals(KAFKA_CLIENT_DESCRIBE_CONFIG_INCLUDE_SYNONYMS.name(), KAFKA_CLIENT_DESCRIBE_CONFIG_INCLUDE_SYNONYMS_NAME);
        assertEquals(KAFKA_CLIENT_API_VERSIONS.name(), KAFKA_CLIENT_API_VERSIONS_NAME);
        assertEquals(KAFKA_CLIENT_META_MAX_AGE_MILLIS.name(), KAFKA_CLIENT_META_MAX_AGE_MILLIS_NAME);
        assertEquals(KAFKA_CLIENT_RECONNECT_DELAY.name(), KAFKA_CLIENT_RECONNECT_DELAY_NAME);
        assertEquals(KAFKA_CLIENT_SHARE_FETCH_MAX_WAIT_MILLIS.name(), KAFKA_CLIENT_SHARE_FETCH_MAX_WAIT_MILLIS_NAME);
        assertEquals(KAFKA_CLIENT_SHARE_FETCH_MIN_BYTES.name(), KAFKA_CLIENT_SHARE_FETCH_MIN_BYTES_NAME);
        assertEquals(KAFKA_CLIENT_SHARE_FETCH_MAX_BYTES.name(), KAFKA_CLIENT_SHARE_FETCH_MAX_BYTES_NAME);
        assertEquals(KAFKA_CLIENT_SHARE_FETCH_MAX_RECORDS.name(), KAFKA_CLIENT_SHARE_FETCH_MAX_RECORDS_NAME);
        assertEquals(KAFKA_CACHE_SERVER_SHARE_STAGING_MAX_BYTES.name(), KAFKA_CACHE_SERVER_SHARE_STAGING_MAX_BYTES_NAME);
        assertEquals(KAFKA_CACHE_SERVER_SHARE_STAGING_SEGMENT_BYTES.name(), KAFKA_CACHE_SERVER_SHARE_STAGING_SEGMENT_BYTES_NAME);
        assertEquals(KAFKA_CACHE_SERVER_SHARE_LOCK_MARGIN_PERCENT.name(), KAFKA_CACHE_SERVER_SHARE_LOCK_MARGIN_PERCENT_NAME);
    }

    @Test
    public void shouldDefaultProduceMaxInFlightToUnbounded() throws Exception
    {
        KafkaConfiguration config = new KafkaConfiguration();

        assertEquals(Integer.MAX_VALUE, config.clientProduceMaxInFlight());
    }

    @Test
    public void shouldNotFollowFetchDirectoryForProduceDirectory() throws Exception
    {
        Properties properties = new Properties();
        properties.setProperty(ENGINE_DIRECTORY.name(), "/var/zilla");
        properties.setProperty(KAFKA_CACHE_FETCH_DIRECTORY.name(), "/var/cache/zilla");
        KafkaConfiguration config = new KafkaConfiguration(new Configuration(properties));

        assertEquals(Path.of("/var/cache/zilla"), config.cacheFetchDirectory());
        assertEquals(Path.of("/var/zilla/kafka-produce"), config.cacheProduceDirectory());
    }

    @Test
    public void shouldNotFollowEngineCacheDirectoryForProduceDirectory() throws Exception
    {
        Properties properties = new Properties();
        properties.setProperty(ENGINE_DIRECTORY.name(), "/var/zilla");
        properties.setProperty(ENGINE_CACHE_DIRECTORY.name(), "/var/cache/zilla");
        KafkaConfiguration config = new KafkaConfiguration(new Configuration(properties));

        assertEquals(Path.of("/var/cache/zilla/kafka"), config.cacheFetchDirectory());
        assertEquals(Path.of("/var/zilla/kafka-produce"), config.cacheProduceDirectory());
    }

    @Test
    public void shouldDefaultProduceDirectoryApartFromFetchDirectory() throws Exception
    {
        KafkaConfiguration config = new KafkaConfiguration();

        assertNotEquals(config.cacheFetchDirectory(), config.cacheProduceDirectory());
    }

    @Test
    public void shouldIgnoreFetchPropertiesUnderTheirFormerNames() throws Exception
    {
        Properties properties = new Properties();
        properties.setProperty("zilla.binding.kafka.cache.directory", "/former");
        properties.setProperty("zilla.binding.kafka.cache.segment.bytes", "2097152");
        properties.setProperty("zilla.binding.kafka.cache.segment.index.bytes", "65536");
        properties.setProperty("zilla.binding.kafka.cache.retention.ms", "1");
        properties.setProperty("zilla.binding.kafka.cache.retention.ms.max", "2");
        properties.setProperty("zilla.binding.kafka.cache.retention.bytes", "3");
        KafkaConfiguration config = new KafkaConfiguration(new Configuration(properties));
        KafkaConfiguration defaults = new KafkaConfiguration();

        assertEquals(defaults.cacheFetchDirectory(), config.cacheFetchDirectory());
        assertEquals(defaults.cacheFetchSegmentBytes(), config.cacheFetchSegmentBytes());
        assertEquals(defaults.cacheFetchSegmentIndexBytes(), config.cacheFetchSegmentIndexBytes());
        assertEquals(defaults.cacheFetchRetentionMillis(), config.cacheFetchRetentionMillis());
        assertEquals(defaults.cacheFetchRetentionMillisMax(), config.cacheFetchRetentionMillisMax());
        assertEquals(defaults.cacheFetchRetentionBytes(), config.cacheFetchRetentionBytes());
    }

    @Test
    public void shouldResolveRelativeProduceDirectoryAgainstEngineDirectory() throws Exception
    {
        Properties properties = new Properties();
        properties.setProperty(ENGINE_DIRECTORY.name(), "/var/zilla");
        properties.setProperty(KAFKA_CACHE_PRODUCE_DIRECTORY.name(), "staging");
        KafkaConfiguration config = new KafkaConfiguration(new Configuration(properties));

        assertEquals(Path.of("/var/zilla/staging"), config.cacheProduceDirectory());
    }

    @Test
    public void shouldUseAbsoluteProduceDirectory() throws Exception
    {
        Properties properties = new Properties();
        properties.setProperty(KAFKA_CACHE_PRODUCE_DIRECTORY.name(), "/dev/shm/zilla");
        KafkaConfiguration config = new KafkaConfiguration(new Configuration(properties));

        assertEquals(Path.of("/dev/shm/zilla"), config.cacheProduceDirectory());
    }

    @Test
    public void shouldDefaultProduceSegmentSizesIndependentlyOfFetchSegmentSizes() throws Exception
    {
        Properties properties = new Properties();
        properties.setProperty("zilla.binding.kafka.cache.fetch.segment.bytes", "2097152");
        properties.setProperty("zilla.binding.kafka.cache.fetch.segment.index.bytes", "65536");
        KafkaConfiguration config = new KafkaConfiguration(new Configuration(properties));

        assertEquals(64 * 1024 * 1024, config.cacheProduceSegmentBytes());
        assertEquals(0xA00000, config.cacheProduceSegmentIndexBytes());
    }

    @Test
    public void shouldOverrideProduceSegmentSizes() throws Exception
    {
        Properties properties = new Properties();
        properties.setProperty("zilla.binding.kafka.cache.fetch.segment.bytes", "2097152");
        properties.setProperty(KAFKA_CACHE_PRODUCE_SEGMENT_BYTES.name(), "1048576");
        properties.setProperty(KAFKA_CACHE_PRODUCE_SEGMENT_INDEX_BYTES.name(), "32768");
        KafkaConfiguration config = new KafkaConfiguration(new Configuration(properties));

        assertEquals(2097152, config.cacheFetchSegmentBytes());
        assertEquals(1048576, config.cacheProduceSegmentBytes());
        assertEquals(32768, config.cacheProduceSegmentIndexBytes());
    }
}
