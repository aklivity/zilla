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

import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_BUDGETS_BUFFER_CAPACITY;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_BUFFER_POOL_CAPACITY;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_CACHE_DIRECTORY;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_DIRECTORY;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_DISK_PERCENTAGE;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_EVENTS_BUFFER_CAPACITY;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_MEMORY_PERCENTAGE;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_STREAMS_BUFFER_CAPACITY;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_VERBOSE;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_WORKERS;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_WORKER_CAPACITY;
import static java.lang.management.ManagementFactory.getOperatingSystemMXBean;

import java.io.IOException;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.agrona.LangUtil;
import org.agrona.concurrent.ringbuffer.RingBufferDescriptor;

import com.sun.management.OperatingSystemMXBean;

import io.aklivity.zilla.runtime.binding.kafka.internal.cache.KafkaCacheCleanupPolicy;
import io.aklivity.zilla.runtime.engine.Configuration;

public class KafkaConfiguration extends Configuration
{
    public static final boolean DEBUG = Boolean.getBoolean("zilla.binding.kafka.debug");
    public static final boolean DEBUG_PRODUCE = DEBUG || Boolean.getBoolean("zilla.binding.kafka.debug.produce");
    public static final boolean DEBUG_CONSUMER = DEBUG || Boolean.getBoolean("zilla.binding.kafka.debug.consumer");

    public static final String KAFKA_CLIENT_ID_DEFAULT = "zilla";

    public static final IntPropertyDef KAFKA_CLIENT_MAX_IDLE_MILLIS;
    public static final LongPropertyDef KAFKA_CLIENT_CONNECTION_POOL_CLEANUP_MILLIS;
    public static final IntPropertyDef KAFKA_CLIENT_META_MAX_AGE_MILLIS;
    public static final IntPropertyDef KAFKA_CLIENT_DESCRIBE_MAX_AGE_MILLIS;
    public static final IntPropertyDef KAFKA_CLIENT_FETCH_MAX_WAIT_MILLIS;
    public static final IntPropertyDef KAFKA_CLIENT_FETCH_MAX_BYTES;
    public static final IntPropertyDef KAFKA_CLIENT_FETCH_PARTITION_MAX_BYTES;
    public static final IntPropertyDef KAFKA_CLIENT_SHARE_FETCH_MAX_WAIT_MILLIS;
    public static final IntPropertyDef KAFKA_CLIENT_SHARE_FETCH_MIN_BYTES;
    public static final IntPropertyDef KAFKA_CLIENT_SHARE_FETCH_MAX_BYTES;
    public static final IntPropertyDef KAFKA_CLIENT_SHARE_FETCH_MAX_RECORDS;
    public static final IntPropertyDef KAFKA_CLIENT_PRODUCE_MAX_REQUEST_MILLIS;
    public static final IntPropertyDef KAFKA_CLIENT_PRODUCE_MAX_RESPONSE_MILLIS;
    public static final IntPropertyDef KAFKA_CLIENT_PRODUCE_MAX_BYTES;
    public static final IntPropertyDef KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT;
    public static final IntPropertyDef KAFKA_CLIENT_PRODUCE_RECORD_FRAMING_SIZE;
    public static final BooleanPropertyDef KAFKA_CACHE_CLIENT_PRODUCE_PLACEMENT_BY_WRITER;
    public static final PropertyDef<Path> KAFKA_CACHE_FETCH_DIRECTORY;
    public static final PropertyDef<Path> KAFKA_CACHE_PRODUCE_DIRECTORY;
    public static final LongPropertyDef KAFKA_CACHE_PRODUCE_CAPACITY;
    public static final PropertyDef<KafkaCacheCleanupPolicy> KAFKA_CACHE_CLEANUP_POLICY;
    public static final IntPropertyDef KAFKA_CACHE_MAX_MESSAGE_BYTES;
    public static final LongPropertyDef KAFKA_CACHE_FETCH_RETENTION_MILLIS;
    public static final LongPropertyDef KAFKA_CACHE_FETCH_RETENTION_MILLIS_MAX;
    public static final LongPropertyDef KAFKA_CACHE_FETCH_RETENTION_BYTES;
    public static final LongPropertyDef KAFKA_CACHE_DELETE_RETENTION_MILLIS;
    public static final LongPropertyDef KAFKA_CACHE_MIN_COMPACTION_LAG_MILLIS;
    public static final LongPropertyDef KAFKA_CACHE_MAX_COMPACTION_LAG_MILLIS;
    public static final DoublePropertyDef KAFKA_CACHE_MIN_CLEANABLE_DIRTY_RATIO;
    public static final LongPropertyDef KAFKA_CACHE_SEGMENT_MILLIS;
    public static final IntPropertyDef KAFKA_CACHE_FETCH_SEGMENT_BYTES;
    public static final IntPropertyDef KAFKA_CACHE_FETCH_SEGMENT_INDEX_BYTES;
    public static final IntPropertyDef KAFKA_CACHE_PRODUCE_SEGMENT_BYTES;
    public static final IntPropertyDef KAFKA_CACHE_PRODUCE_SEGMENT_INDEX_BYTES;
    public static final BooleanPropertyDef KAFKA_CACHE_SERVER_BOOTSTRAP;
    public static final IntPropertyDef KAFKA_CACHE_CLIENT_RECONNECT_DELAY;
    public static final IntPropertyDef KAFKA_CACHE_CLIENT_CLEANUP_DELAY;
    public static final IntPropertyDef KAFKA_CACHE_CLIENT_TRAILERS_SIZE_MAX;
    public static final IntPropertyDef KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX;
    public static final IntPropertyDef KAFKA_CACHE_SERVER_TRAILERS_SIZE_MAX;
    public static final IntPropertyDef KAFKA_CACHE_SERVER_RECONNECT_DELAY;
    public static final IntPropertyDef KAFKA_CACHE_SERVER_SHARE_STAGING_MAX_BYTES;
    public static final IntPropertyDef KAFKA_CACHE_SERVER_SHARE_STAGING_SEGMENT_BYTES;
    public static final IntPropertyDef KAFKA_CACHE_SERVER_SHARE_LOCK_MARGIN_PERCENT;
    public static final PropertyDef<NonceSupplier> KAFKA_CLIENT_SASL_SCRAM_NONCE;
    public static final PropertyDef<Duration> KAFKA_CLIENT_GROUP_REBALANCE_TIMEOUT;
    public static final IntPropertyDef KAFKA_CLIENT_GROUP_MIN_SESSION_TIMEOUT_DEFAULT;
    public static final IntPropertyDef KAFKA_CLIENT_GROUP_MAX_SESSION_TIMEOUT_DEFAULT;
    public static final IntPropertyDef KAFKA_CLIENT_GROUP_INITIAL_REBALANCE_DELAY_DEFAULT;
    public static final PropertyDef<String> KAFKA_CLIENT_ID;
    public static final PropertyDef<InstanceIdSupplier> KAFKA_CLIENT_INSTANCE_ID;
    public static final BooleanPropertyDef KAFKA_CLIENT_CONNECTION_POOL;
    public static final BooleanPropertyDef KAFKA_CLIENT_API_VERSIONS;
    public static final IntPropertyDef KAFKA_CLIENT_RECONNECT_DELAY;
    public static final BooleanPropertyDef KAFKA_VERBOSE;
    public static final BooleanPropertyDef KAFKA_CLIENT_DESCRIBE_CONFIG_INCLUDE_SYNONYMS;

    private static final ConfigurationDef KAFKA_CONFIG;

    static
    {
        final ConfigurationDef config = new ConfigurationDef("zilla.binding.kafka");
        KAFKA_CLIENT_ID = config.property("client.id");
        KAFKA_CLIENT_INSTANCE_ID = config.property(InstanceIdSupplier.class, "client.instance.id",
            KafkaConfiguration::decodeInstanceId, KafkaConfiguration::defaultInstanceId);
        KAFKA_CLIENT_MAX_IDLE_MILLIS = config.property("client.max.idle.ms", 1 * 60 * 1000);
        KAFKA_CLIENT_CONNECTION_POOL_CLEANUP_MILLIS = config.property("client.connection.pool.cleanup.millis", 4 * 1000L);
        KAFKA_CLIENT_META_MAX_AGE_MILLIS = config.property("client.meta.max.age.ms", 5 * 60 * 1000);
        KAFKA_CLIENT_DESCRIBE_MAX_AGE_MILLIS = config.property("client.describe.max.age.ms", 5 * 60 * 1000);
        KAFKA_CLIENT_FETCH_MAX_WAIT_MILLIS = config.property("client.fetch.max.wait.millis", 1 * 60 * 1000);
        KAFKA_CLIENT_FETCH_MAX_BYTES = config.property("client.fetch.max.bytes", 50 * 1024 * 1024);
        KAFKA_CLIENT_FETCH_PARTITION_MAX_BYTES = config.property("client.fetch.partition.max.bytes", 50 * 1024 * 1024);
        KAFKA_CLIENT_SHARE_FETCH_MAX_WAIT_MILLIS = config.property("client.share.fetch.max.wait.millis", 500);
        KAFKA_CLIENT_SHARE_FETCH_MIN_BYTES = config.property("client.share.fetch.min.bytes", 1);
        KAFKA_CLIENT_SHARE_FETCH_MAX_BYTES = config.property("client.share.fetch.max.bytes", 50 * 1024 * 1024);
        KAFKA_CLIENT_SHARE_FETCH_MAX_RECORDS = config.property("client.share.fetch.max.records", 500);
        KAFKA_CLIENT_PRODUCE_MAX_REQUEST_MILLIS = config.property("client.produce.max.request.millis", 0);
        KAFKA_CLIENT_PRODUCE_MAX_RESPONSE_MILLIS = config.property("client.produce.max.response.millis", 120000);
        KAFKA_CLIENT_PRODUCE_MAX_BYTES = config.property("client.produce.max.bytes", Integer.MAX_VALUE);
        KAFKA_CACHE_CLIENT_PRODUCE_PLACEMENT_BY_WRITER = config.property("cache.client.produce.placement.by.writer", false);
        KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT = config.property("client.produce.max.in.flight", Integer.MAX_VALUE);
        KAFKA_CLIENT_PRODUCE_RECORD_FRAMING_SIZE = config.property("client.produce.record.framing.size", 512);
        KAFKA_CLIENT_SASL_SCRAM_NONCE = config.property(NonceSupplier.class, "client.sasl.scram.nonce",
            KafkaConfiguration::decodeNonceSupplier, KafkaConfiguration::defaultNonceSupplier);
        KAFKA_CLIENT_GROUP_REBALANCE_TIMEOUT = config.property(Duration.class, "client.group.rebalance.timeout",
            (c, v) -> Duration.parse(v), "PT4S");
        KAFKA_CLIENT_GROUP_MIN_SESSION_TIMEOUT_DEFAULT = config.property("client.group.min.session.timeout.default",
            (int) Duration.ofSeconds(6).toMillis());
        KAFKA_CLIENT_GROUP_MAX_SESSION_TIMEOUT_DEFAULT = config.property("client.group.max.session.timeout.default",
            (int) Duration.ofMinutes(5).toMillis());
        KAFKA_CLIENT_GROUP_INITIAL_REBALANCE_DELAY_DEFAULT = config.property("client.group.initial.rebalance.delay.default",
            0);
        KAFKA_CACHE_FETCH_DIRECTORY = config.property(Path.class, "cache.fetch.directory",
            KafkaConfiguration::cacheDirectory, KafkaBinding.NAME);
        KAFKA_CACHE_SERVER_BOOTSTRAP = config.property("cache.server.bootstrap", true);
        KAFKA_CACHE_PRODUCE_CAPACITY = config.property("cache.produce.capacity",
            KafkaConfiguration::defaultProduceCapacity);
        KAFKA_CACHE_SERVER_RECONNECT_DELAY = config.property("cache.server.reconnect", 5);
        KAFKA_CACHE_CLIENT_RECONNECT_DELAY = config.property("cache.client.reconnect", 0);
        KAFKA_CACHE_CLIENT_CLEANUP_DELAY = config.property("cache.client.cleanup.delay", 30);
        KAFKA_CACHE_CLEANUP_POLICY = config.property(KafkaCacheCleanupPolicy.class, "cache.cleanup.policy",
                KafkaConfiguration::cleanupPolicy, "delete");
        KAFKA_CACHE_MAX_MESSAGE_BYTES = config.property("cache.max.message.bytes", 1000012);
        KAFKA_CACHE_FETCH_RETENTION_MILLIS = config.property("cache.fetch.retention.ms", 604800000L);
        KAFKA_CACHE_FETCH_RETENTION_MILLIS_MAX = config.property("cache.fetch.retention.ms.max", 30000L);
        KAFKA_CACHE_FETCH_RETENTION_BYTES = config.property("cache.fetch.retention.bytes", -1L);
        KAFKA_CACHE_DELETE_RETENTION_MILLIS = config.property("cache.delete.retention.ms", 86400000L);
        KAFKA_CACHE_MIN_COMPACTION_LAG_MILLIS = config.property("cache.min.compaction.lag.ms", 0L);
        KAFKA_CACHE_MAX_COMPACTION_LAG_MILLIS = config.property("cache.max.compaction.lag.ms", Long.MAX_VALUE);
        KAFKA_CACHE_MIN_CLEANABLE_DIRTY_RATIO = config.property("cache.min.cleanable.dirty.ratio", 0.5);
        KAFKA_CACHE_SEGMENT_MILLIS = config.property("cache.segment.ms", 604800000L);
        KAFKA_CACHE_FETCH_SEGMENT_BYTES = config.property("cache.fetch.segment.bytes", 0x40000000);
        KAFKA_CACHE_FETCH_SEGMENT_INDEX_BYTES = config.property("cache.fetch.segment.index.bytes", 0xA00000);
        KAFKA_CACHE_PRODUCE_DIRECTORY = config.property(Path.class, "cache.produce.directory",
            KafkaConfiguration::produceDirectory, c -> produceDirectory(c, KafkaBinding.NAME + "-produce"));
        KAFKA_CACHE_PRODUCE_SEGMENT_BYTES = config.property("cache.produce.segment.bytes", 0x4000000);
        KAFKA_CACHE_PRODUCE_SEGMENT_INDEX_BYTES = config.property("cache.produce.segment.index.bytes", 0xA00000);
        KAFKA_CACHE_CLIENT_TRAILERS_SIZE_MAX = config.property("cache.client.trailers.size.max", 256);
        KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX = config.property("cache.client.produce.key.headers.size.max", 8192);
        KAFKA_CACHE_SERVER_TRAILERS_SIZE_MAX = config.property("cache.server.trailers.size.max", 256);
        KAFKA_CACHE_SERVER_SHARE_STAGING_MAX_BYTES = config.property("cache.server.share.staging.max.bytes", 64 * 1024 * 1024);
        KAFKA_CACHE_SERVER_SHARE_STAGING_SEGMENT_BYTES =
            config.property("cache.server.share.staging.segment.bytes", 32 * 1024 * 1024);
        KAFKA_CACHE_SERVER_SHARE_LOCK_MARGIN_PERCENT = config.property("cache.server.share.lock.margin.percent", 10);
        KAFKA_CLIENT_CONNECTION_POOL = config.property("client.connection.pool", true);
        KAFKA_CLIENT_API_VERSIONS = config.property("client.api.versions", true);
        KAFKA_CLIENT_RECONNECT_DELAY = config.property("client.reconnect", 5);
        KAFKA_VERBOSE = config.property("verbose", KafkaConfiguration::supplyVerbose);
        KAFKA_CLIENT_DESCRIBE_CONFIG_INCLUDE_SYNONYMS = config.property("client.describe.config.include.synonyms", false);
        KAFKA_CONFIG = config;
    }

    public KafkaConfiguration()
    {
        this(new Configuration());
    }

    public KafkaConfiguration(
        Configuration config)
    {
        super(KAFKA_CONFIG, config);
    }

    public long clientMaxIdleMillis()
    {
        return KAFKA_CLIENT_MAX_IDLE_MILLIS.getAsInt(this);
    }

    public long clientConnectionPoolCleanupMillis()
    {
        return KAFKA_CLIENT_CONNECTION_POOL_CLEANUP_MILLIS.getAsLong(this);
    }

    public long clientMetaMaxAgeMillis()
    {
        return KAFKA_CLIENT_META_MAX_AGE_MILLIS.getAsInt(this);
    }

    public long clientDescribeMaxAgeMillis()
    {
        return KAFKA_CLIENT_DESCRIBE_MAX_AGE_MILLIS.getAsInt(this);
    }

    public int clientFetchMaxWaitMillis()
    {
        return KAFKA_CLIENT_FETCH_MAX_WAIT_MILLIS.getAsInt(this);
    }

    public int clientFetchMaxBytes()
    {
        return KAFKA_CLIENT_FETCH_MAX_BYTES.getAsInt(this);
    }

    public int clientFetchPartitionMaxBytes()
    {
        return KAFKA_CLIENT_FETCH_PARTITION_MAX_BYTES.get(this);
    }

    public int clientShareFetchMaxWaitMillis()
    {
        return KAFKA_CLIENT_SHARE_FETCH_MAX_WAIT_MILLIS.getAsInt(this);
    }

    public int clientShareFetchMinBytes()
    {
        return KAFKA_CLIENT_SHARE_FETCH_MIN_BYTES.getAsInt(this);
    }

    public int clientShareFetchMaxBytes()
    {
        return KAFKA_CLIENT_SHARE_FETCH_MAX_BYTES.getAsInt(this);
    }

    public int clientShareFetchMaxRecords()
    {
        return KAFKA_CLIENT_SHARE_FETCH_MAX_RECORDS.getAsInt(this);
    }

    public int clientProduceMaxRequestMillis()
    {
        return KAFKA_CLIENT_PRODUCE_MAX_REQUEST_MILLIS.getAsInt(this);
    }

    public int clientProduceMaxResponseMillis()
    {
        return KAFKA_CLIENT_PRODUCE_MAX_RESPONSE_MILLIS.getAsInt(this);
    }

    public int clientProduceMaxBytes()
    {
        return KAFKA_CLIENT_PRODUCE_MAX_BYTES.getAsInt(this);
    }

    public boolean cacheClientProducePlacementByWriter()
    {
        return KAFKA_CACHE_CLIENT_PRODUCE_PLACEMENT_BY_WRITER.getAsBoolean(this);
    }

    public int clientProduceMaxInFlight()
    {
        return KAFKA_CLIENT_PRODUCE_MAX_IN_FLIGHT.getAsInt(this);
    }

    public int clientProduceRecordFramingSize()
    {
        return KAFKA_CLIENT_PRODUCE_RECORD_FRAMING_SIZE.getAsInt(this);
    }

    public Path cacheFetchDirectory()
    {
        return KAFKA_CACHE_FETCH_DIRECTORY.get(this);
    }

    public Path cacheProduceDirectory()
    {
        return KAFKA_CACHE_PRODUCE_DIRECTORY.get(this);
    }

    public boolean verbose()
    {
        return KAFKA_VERBOSE.get(this);
    }

    public long cacheProduceCapacity()
    {
        return KAFKA_CACHE_PRODUCE_CAPACITY.get(this);
    }

    public KafkaCacheCleanupPolicy cacheCleanupPolicy()
    {
        return KAFKA_CACHE_CLEANUP_POLICY.get(this);
    }

    public int cacheMaxMessageBytes()
    {
        return KAFKA_CACHE_MAX_MESSAGE_BYTES.get(this);
    }

    public long cacheFetchRetentionBytes()
    {
        return KAFKA_CACHE_FETCH_RETENTION_BYTES.getAsLong(this);
    }

    public long cacheFetchRetentionMillis()
    {
        return KAFKA_CACHE_FETCH_RETENTION_MILLIS.getAsLong(this);
    }

    public long cacheFetchRetentionMillisMax()
    {
        return KAFKA_CACHE_FETCH_RETENTION_MILLIS_MAX.getAsLong(this);
    }

    public long cacheSegmentMillis()
    {
        return KAFKA_CACHE_SEGMENT_MILLIS.getAsLong(this);
    }

    public long cacheDeleteRetentionMillis()
    {
        return KAFKA_CACHE_DELETE_RETENTION_MILLIS.getAsLong(this);
    }

    public long cacheMinCompactionLagMillis()
    {
        return KAFKA_CACHE_MIN_COMPACTION_LAG_MILLIS.getAsLong(this);
    }

    public long cacheMaxCompactionLagMillis()
    {
        return KAFKA_CACHE_MAX_COMPACTION_LAG_MILLIS.getAsLong(this);
    }

    public double cacheMinCleanableDirtyRatio()
    {
        return KAFKA_CACHE_MIN_CLEANABLE_DIRTY_RATIO.getAsDouble(this);
    }

    public int cacheFetchSegmentBytes()
    {
        return KAFKA_CACHE_FETCH_SEGMENT_BYTES.getAsInt(this);
    }

    public int cacheFetchSegmentIndexBytes()
    {
        return KAFKA_CACHE_FETCH_SEGMENT_INDEX_BYTES.getAsInt(this);
    }

    public int cacheProduceSegmentBytes()
    {
        return KAFKA_CACHE_PRODUCE_SEGMENT_BYTES.getAsInt(this);
    }

    public int cacheProduceSegmentIndexBytes()
    {
        return KAFKA_CACHE_PRODUCE_SEGMENT_INDEX_BYTES.getAsInt(this);
    }

    public boolean cacheServerBootstrap()
    {
        return KAFKA_CACHE_SERVER_BOOTSTRAP.getAsBoolean(this);
    }

    public boolean clientConnectionPool()
    {
        return KAFKA_CLIENT_CONNECTION_POOL.getAsBoolean(this);
    }

    public boolean clientApiVersions()
    {
        return KAFKA_CLIENT_API_VERSIONS.getAsBoolean(this);
    }

    public int clientReconnectDelay()
    {
        return KAFKA_CLIENT_RECONNECT_DELAY.getAsInt(this);
    }

    public int cacheClientReconnect()
    {
        return KAFKA_CACHE_CLIENT_RECONNECT_DELAY.getAsInt(this);
    }
    public int cacheClientCleanupDelay()
    {
        return KAFKA_CACHE_CLIENT_CLEANUP_DELAY.getAsInt(this);
    }

    public int cacheServerReconnect()
    {
        return KAFKA_CACHE_SERVER_RECONNECT_DELAY.getAsInt(this);
    }

    public int cacheClientTrailersSizeMax()
    {
        return KAFKA_CACHE_CLIENT_TRAILERS_SIZE_MAX.getAsInt(this);
    }

    public int cacheClientProduceKeyHeadersSizeMax()
    {
        return KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX.getAsInt(this);
    }

    public int cacheServerTrailersSizeMax()
    {
        return KAFKA_CACHE_SERVER_TRAILERS_SIZE_MAX.getAsInt(this);
    }

    public int cacheServerShareStagingMaxBytes()
    {
        return KAFKA_CACHE_SERVER_SHARE_STAGING_MAX_BYTES.getAsInt(this);
    }

    public int cacheServerShareStagingSegmentBytes()
    {
        return KAFKA_CACHE_SERVER_SHARE_STAGING_SEGMENT_BYTES.getAsInt(this);
    }

    public int cacheServerShareLockMarginPercent()
    {
        return KAFKA_CACHE_SERVER_SHARE_LOCK_MARGIN_PERCENT.getAsInt(this);
    }

    public String clientId()
    {
        return KAFKA_CLIENT_ID.get(this);
    }

    public Duration clientGroupRebalanceTimeout()
    {
        return KAFKA_CLIENT_GROUP_REBALANCE_TIMEOUT.get(this);
    }

    public int clientGroupMinSessionTimeoutDefault()
    {
        return KAFKA_CLIENT_GROUP_MIN_SESSION_TIMEOUT_DEFAULT.get(this);
    }

    public int clientGroupMaxSessionTimeoutDefault()
    {
        return KAFKA_CLIENT_GROUP_MAX_SESSION_TIMEOUT_DEFAULT.get(this);
    }

    public int clientGroupInitialRebalanceDelayDefault()
    {
        return KAFKA_CLIENT_GROUP_INITIAL_REBALANCE_DELAY_DEFAULT.get(this);
    }

    public boolean clientDescribeConfigIncludeSynonyms()
    {
        return KAFKA_CLIENT_DESCRIBE_CONFIG_INCLUDE_SYNONYMS.get(this);
    }

    private static boolean supplyVerbose(
        Configuration config)
    {
        return ENGINE_VERBOSE.getAsBoolean(config);
    }

    private static long defaultProduceCapacity(
        Configuration config)
    {
        final Path produceDirectory = KAFKA_CACHE_PRODUCE_DIRECTORY.get(config);
        final Path produceStore = existingAncestor(produceDirectory);
        final Path engineStore = existingAncestor(Paths.get(ENGINE_DIRECTORY.get(config)));

        final long totalMemory = ((OperatingSystemMXBean) getOperatingSystemMXBean()).getTotalMemorySize();
        final long usableSpace = produceStore.toFile().getUsableSpace();

        final int workers = ENGINE_WORKERS.getAsInt(config);
        final long ringBytesPerWorker =
            ENGINE_EVENTS_BUFFER_CAPACITY.get(config) +
            ENGINE_STREAMS_BUFFER_CAPACITY.get(config) + RingBufferDescriptor.TRAILER_LENGTH +
            ENGINE_BUDGETS_BUFFER_CAPACITY.get(config) +
            ENGINE_BUFFER_POOL_CAPACITY.get(config) + (long) Long.BYTES * ENGINE_WORKER_CAPACITY.getAsInt(config) +
            Integer.BYTES;

        return deriveProduceCapacity(isMemoryBackedFileStoreType(fileStoreType(produceStore)), totalMemory, usableSpace,
            sizeOfFiles(produceDirectory), ENGINE_MEMORY_PERCENTAGE.get(config), ENGINE_DISK_PERCENTAGE.get(config),
            sameFileStore(produceStore, engineStore), workers * ringBytesPerWorker);
    }

    static long deriveProduceCapacity(
        boolean memoryBacked,
        long totalMemory,
        long usableSpace,
        long existingBytes,
        double memoryPercentage,
        double diskPercentage,
        boolean sharedWithEngine,
        long ringBytes)
    {
        final long availableDisk = (long) (diskPercentage * (usableSpace + existingBytes));
        final long available = memoryBacked
            ? Math.min((long) (memoryPercentage * totalMemory), availableDisk)
            : availableDisk;
        final long reserved = sharedWithEngine ? ringBytes : 0L;

        return Math.max(available - reserved, 0L);
    }

    static boolean isMemoryBackedFileStoreType(
        String type)
    {
        return "tmpfs".equalsIgnoreCase(type) || "ramfs".equalsIgnoreCase(type);
    }

    static long sizeOfFiles(
        Path directory)
    {
        long size = 0L;

        if (Files.isDirectory(directory))
        {
            try (Stream<Path> files = Files.walk(directory))
            {
                size = files.filter(Files::isRegularFile).mapToLong(KafkaConfiguration::sizeOfFile).sum();
            }
            catch (IOException ex)
            {
                size = 0L;
            }
        }

        return size;
    }

    static boolean sameFileStore(
        Path first,
        Path second)
    {
        boolean same;

        try
        {
            same = Files.getFileStore(first).equals(Files.getFileStore(second));
        }
        catch (IOException ex)
        {
            same = true;
        }

        return same;
    }

    private static long sizeOfFile(
        Path file)
    {
        long size = 0L;

        try
        {
            size = Files.size(file);
        }
        catch (IOException ex)
        {
            size = 0L;
        }

        return size;
    }

    private static String fileStoreType(
        Path directory)
    {
        String type = null;

        try
        {
            type = Files.getFileStore(directory).type();
        }
        catch (IOException ex)
        {
            type = null;
        }

        return type;
    }

    private static Path existingAncestor(
        Path directory)
    {
        Path existing = directory.toAbsolutePath();

        while (existing.getParent() != null && !Files.exists(existing))
        {
            existing = existing.getParent();
        }

        return existing;
    }

    private static Path cacheDirectory(
        Configuration config,
        String cacheDirectory)
    {
        return ENGINE_CACHE_DIRECTORY.get(config).resolve(cacheDirectory);
    }

    private static Path produceDirectory(
        Configuration config,
        String produceDirectory)
    {
        return Paths.get(ENGINE_DIRECTORY.get(config)).resolve(produceDirectory);
    }

    private static KafkaCacheCleanupPolicy cleanupPolicy(
        Configuration config,
        String cleanupPolicy)
    {
        return KafkaCacheCleanupPolicy.valueOf(cleanupPolicy.toUpperCase());
    }

    public Supplier<String> nonceSupplier()
    {
        return KAFKA_CLIENT_SASL_SCRAM_NONCE.get(this)::get;
    }

    public Supplier<String> clientInstanceIdSupplier()
    {
        return KAFKA_CLIENT_INSTANCE_ID.get(this)::get;
    }

    @FunctionalInterface
    private interface NonceSupplier
    {
        String get();
    }

    private static NonceSupplier decodeNonceSupplier(
        String value)
    {
        NonceSupplier supplier = null;

        try
        {
            MethodType signature = MethodType.methodType(String.class);
            String[] parts = value.split("::");
            Class<?> ownerClass = Class.forName(parts[0]);
            String methodName = parts[1];
            MethodHandle method = MethodHandles.publicLookup().findStatic(ownerClass, methodName, signature);
            supplier = () ->
            {
                String nonce = null;
                try
                {
                    nonce = (String) method.invoke();
                }
                catch (Throwable ex)
                {
                    LangUtil.rethrowUnchecked(ex);
                }

                return nonce;
            };
        }
        catch (Throwable ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }

        return supplier;
    }

    private static String defaultNonceSupplier()
    {
        return new BigInteger(144, new SecureRandom()).toString(Character.MAX_RADIX);
    }

    @FunctionalInterface
    private interface InstanceIdSupplier extends Supplier<String>
    {
    }

    private static InstanceIdSupplier decodeInstanceId(
        Configuration config,
        String fullyQualifiedMethodName)
    {
        InstanceIdSupplier supplier = null;

        try
        {
            MethodType signature = MethodType.methodType(String.class);
            String[] parts = fullyQualifiedMethodName.split("::");
            Class<?> ownerClass = Class.forName(parts[0]);
            String methodName = parts[1];
            MethodHandle method = MethodHandles.publicLookup().findStatic(ownerClass, methodName, signature);
            supplier = () ->
            {
                String value = null;
                try
                {
                    value = (String) method.invoke();
                }
                catch (Throwable ex)
                {
                    LangUtil.rethrowUnchecked(ex);
                }

                return value;
            };
        }
        catch (Throwable ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }

        return supplier;
    }

    private static InstanceIdSupplier defaultInstanceId(
        Configuration config)
    {
        return () -> String.format("%s-%s", clientIdWithDefault(config), UUID.randomUUID());
    }

    private static String clientIdWithDefault(
        Configuration config)
    {
        String clientId = KAFKA_CLIENT_ID.get(config);
        return clientId != null ? clientId : KAFKA_CLIENT_ID_DEFAULT;
    }
}
