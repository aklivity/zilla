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
package io.aklivity.zilla.runtime.engine;

import static java.lang.Math.min;
import static java.lang.management.ManagementFactory.getOperatingSystemMXBean;
import static java.nio.file.StandardOpenOption.CREATE;
import static java.nio.file.StandardOpenOption.TRUNCATE_EXISTING;
import static java.util.concurrent.TimeUnit.MICROSECONDS;
import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.NANOSECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.io.File;
import java.io.IOException;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.module.ModuleDescriptor;
import java.net.InetAddress;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.KeyStore;
import java.time.Clock;
import java.util.IllegalFormatException;
import java.util.Properties;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

import org.agrona.LangUtil;
import org.agrona.concurrent.ringbuffer.RingBufferDescriptor;

import com.sun.management.OperatingSystemMXBean;

import io.aklivity.zilla.runtime.engine.Configuration.BooleanPropertyDef;
import io.aklivity.zilla.runtime.engine.internal.buffer.DefaultBufferPool;
import io.aklivity.zilla.runtime.engine.internal.layouts.BudgetsLayout;
import io.aklivity.zilla.runtime.engine.security.RevocationStrategy;

public class EngineConfiguration extends Configuration
{
    public static final String ZILLA_NAME_PROPERTY = "zilla.name";
    public static final String ZILLA_DIRECTORY_PROPERTY = "zilla.directory";

    public static final boolean DEBUG_BUDGETS = Boolean.getBoolean("zilla.engine.debug.budgets");

    public static final PropertyDef<URL> ENGINE_CONFIG_URL;
    public static final PropertyDef<URI> ENGINE_CONFIG_URI;
    public static final PropertyDef<URI> ENGINE_LOCAL_CONFIG_URI;
    public static final BooleanPropertyDef ENGINE_CONFIG_WATCH;
    public static final IntPropertyDef ENGINE_CONFIG_POLL_INTERVAL_SECONDS;
    public static final PropertyDef<String> ENGINE_NAME;
    public static final PropertyDef<String> ENGINE_VERSION;
    public static final PropertyDef<String> ENGINE_DIRECTORY;
    public static final PropertyDef<Path> ENGINE_CACHE_DIRECTORY;
    public static final PropertyDef<HostResolver> ENGINE_HOST_RESOLVER;
    public static final IntPropertyDef ENGINE_WORKER_CAPACITY;
    public static final IntPropertyDef ENGINE_WORKER_CAPACITY_LIMIT;
    public static final BooleanPropertyDef ENGINE_WORKER_CAPACITY_UNBOUNDED;
    public static final DoublePropertyDef ENGINE_MEMORY_PERCENTAGE;
    public static final DoublePropertyDef ENGINE_DISK_PERCENTAGE;
    public static final IntPropertyDef ENGINE_BUFFER_POOL_CAPACITY;
    public static final IntPropertyDef ENGINE_BUFFER_SLOT_CAPACITY;
    public static final IntPropertyDef ENGINE_BUFFER_POOL_OVERFLOW_CAPACITY;
    public static final DoublePropertyDef ENGINE_BUFFER_POOL_SLOT_RATIO;
    public static final IntPropertyDef ENGINE_BUFFER_SPAN_CAPACITY;
    public static final IntPropertyDef ENGINE_BUFFER_SPAN_OVERFLOW_CAPACITY;
    public static final IntPropertyDef ENGINE_STREAMS_BUFFER_CAPACITY;
    public static final IntPropertyDef ENGINE_EVENTS_BUFFER_CAPACITY;
    public static final IntPropertyDef ENGINE_COUNTERS_BUFFER_CAPACITY;
    public static final IntPropertyDef ENGINE_BUDGETS_BUFFER_CAPACITY;
    public static final BooleanPropertyDef ENGINE_TIMESTAMPS;
    public static final IntPropertyDef ENGINE_MAXIMUM_MESSAGES_PER_READ;
    public static final IntPropertyDef ENGINE_MAXIMUM_EXPIRATIONS_PER_POLL;
    public static final IntPropertyDef ENGINE_TASK_PARALLELISM;
    public static final IntPropertyDef ENGINE_BACKOFF_MAX_SPINS;
    public static final IntPropertyDef ENGINE_BACKOFF_MAX_YIELDS;
    public static final LongPropertyDef ENGINE_BACKOFF_MIN_PARK_NANOS;
    public static final LongPropertyDef ENGINE_BACKOFF_MAX_PARK_NANOS;
    public static final LongPropertyDef ENGINE_BACKOFF_MAX_PARK_NANOS_BEFORE_SELECT;
    public static final IntPropertyDef ENGINE_BACKOFF_MAX_SELECT_MILLIS;
    public static final BooleanPropertyDef ENGINE_WORKER_WAKEUP;
    public static final BooleanPropertyDef ENGINE_DRAIN_ON_CLOSE;
    public static final BooleanPropertyDef ENGINE_DETACH_ON_CLOSE;
    public static final BooleanPropertyDef ENGINE_SYNTHETIC_ABORT;
    public static final LongPropertyDef ENGINE_ROUTED_DELAY_MILLIS;
    public static final LongPropertyDef ENGINE_CREDITOR_CHILD_CLEANUP_LINGER_MILLIS;
    public static final IntPropertyDef ENGINE_TIMER_WHEEL_TICK_MILLIS;
    public static final IntPropertyDef ENGINE_TIMER_WHEEL_TICKS;
    public static final BooleanPropertyDef ENGINE_DEBUG;
    public static final BooleanPropertyDef ENGINE_VERBOSE;
    public static final BooleanPropertyDef ENGINE_VERBOSE_EXCEPTIONS;
    public static final BooleanPropertyDef ENGINE_VERBOSE_EVENTS;
    public static final BooleanPropertyDef ENGINE_VERBOSE_SCHEMA;
    public static final BooleanPropertyDef ENGINE_VERBOSE_SCHEMA_PLAIN;
    public static final BooleanPropertyDef ENGINE_VERBOSE_COMPOSITES;
    public static final PropertyDef<Clock> ENGINE_CLOCK;
    private static final int MAX_WORKERS = Long.SIZE;
    private static final int SLOT_RATIO_SHIFT_LIMIT = 30;

    public static final IntPropertyDef ENGINE_WORKERS;
    public static final PropertyDef<String> ENGINE_WORKER_NAME;
    public static final PropertyDef<String> ENGINE_TASK_NAME;
    public static final PropertyDef<String> ENGINE_BOSS_NAME;
    public static final PropertyDef<String> ENGINE_EXPORTER_NAME;
    public static final PropertyDef<String> ENGINE_CACERTS_STORE_TYPE;
    public static final PropertyDef<String> ENGINE_CACERTS_STORE;
    public static final PropertyDef<String> ENGINE_CACERTS_STORE_PASS;
    public static final PropertyDef<ErrorReporter> ENGINE_ERROR_REPORTER;
    public static final PropertyDef<RevocationStrategy> ENGINE_CERTIFICATE_REVOCATION_STRATEGY;
    public static final PropertyDef<Path> ENGINE_DIAGNOSTICS_DIRECTORY;
    public static final PropertyDef<String> ENGINE_ROUTER;
    public static final PropertyDef<String> ENGINE_SERVICE_HOSTNAME;
    public static final PropertyDef<Path> ENGINE_NODE_INSTANCE_ID_FILE;
    public static final PropertyDef<String> ENGINE_NODE_INSTANCE_ID;

    private static final ConfigurationDef ENGINE_CONFIG;


    static
    {
        final ConfigurationDef config = new ConfigurationDef("zilla.engine");
        ENGINE_CONFIG_URL = config.property(URL.class, "config.url", EngineConfiguration::configURL, "file:zilla.yaml");
        ENGINE_CONFIG_URI = config.property(URI.class, "config.uri", EngineConfiguration::decodeConfigURI,
            EngineConfiguration::defaultConfigURI);
        ENGINE_LOCAL_CONFIG_URI =
            config.property(URI.class, "local.config.uri", EngineConfiguration::localConfigUri, (String) null);
        ENGINE_CONFIG_WATCH = config.property("config.watch", true);
        ENGINE_CONFIG_POLL_INTERVAL_SECONDS = config.property("config.poll.interval.seconds", 60);
        ENGINE_NAME = config.property("name", EngineConfiguration::defaultName);
        ENGINE_VERSION = config.property("version", EngineConfiguration::defaultVersion);
        ENGINE_DIRECTORY = config.property("directory", EngineConfiguration::defaultDirectory);
        ENGINE_CACHE_DIRECTORY = config.property(Path.class, "cache.directory", EngineConfiguration::cacheDirectory, "cache");
        ENGINE_HOST_RESOLVER = config.property(HostResolver.class, "host.resolver",
                EngineConfiguration::decodeHostResolver, EngineConfiguration::defaultHostResolver);
        ENGINE_MEMORY_PERCENTAGE = config.property("memory.percentage", 0.25);
        ENGINE_DISK_PERCENTAGE = config.property("disk.percentage", 0.75);
        ENGINE_WORKER_CAPACITY = config.property("worker.capacity", EngineConfiguration::defaultWorkerCapacity);
        ENGINE_WORKER_CAPACITY_UNBOUNDED = config.property("worker.capacity.unbounded", false);
        ENGINE_WORKER_CAPACITY_LIMIT = config.property("worker.capacity.limit", EngineConfiguration::defaultWorkerCapacityLimit);
        ENGINE_BUFFER_POOL_CAPACITY = config.property("buffer.pool.capacity", EngineConfiguration::defaultBufferPoolCapacity);
        ENGINE_BUFFER_SLOT_CAPACITY = config.property("buffer.slot.capacity", 32 * 1024);
        ENGINE_BUFFER_POOL_OVERFLOW_CAPACITY = config.property("buffer.pool.overflow.capacity", 0);
        ENGINE_BUFFER_SPAN_OVERFLOW_CAPACITY = config.property("buffer.span.overflow.capacity",
            EngineConfiguration::defaultBufferSpanOverflowCapacity);
        ENGINE_BUFFER_POOL_SLOT_RATIO = config.property("buffer.pool.slot.ratio", 1.0);
        ENGINE_BUFFER_SPAN_CAPACITY = config.property("buffer.span.capacity", DefaultBufferPool.DEFAULT_MAX_SPAN_CAPACITY);
        ENGINE_STREAMS_BUFFER_CAPACITY = config.property("streams.buffer.capacity",
                EngineConfiguration::defaultStreamsBufferCapacity);
        ENGINE_EVENTS_BUFFER_CAPACITY = config.property("events.buffer.capacity", 4 * 64 * 1024);
        ENGINE_BUDGETS_BUFFER_CAPACITY = config.property("budgets.buffer.capacity",
                EngineConfiguration::defaultBudgetsBufferCapacity);
        ENGINE_COUNTERS_BUFFER_CAPACITY = config.property("counters.buffer.capacity", 1024 * 1024);
        ENGINE_TIMESTAMPS = config.property("timestamps", true);
        ENGINE_MAXIMUM_MESSAGES_PER_READ = config.property("maximum.messages.per.read", Integer.MAX_VALUE);
        ENGINE_MAXIMUM_EXPIRATIONS_PER_POLL = config.property("maximum.expirations.per.poll", Integer.MAX_VALUE);
        ENGINE_TASK_PARALLELISM = config.property("task.parallelism", EngineConfiguration::defaultTaskParallelism);
        ENGINE_BACKOFF_MAX_SPINS = config.property("backoff.idle.strategy.max.spins", 64);
        ENGINE_BACKOFF_MAX_YIELDS = config.property("backoff.idle.strategy.max.yields", 64);
        ENGINE_BACKOFF_MIN_PARK_NANOS = config.property("backoff.min.park.nanos", NANOSECONDS.toNanos(64L));
        ENGINE_BACKOFF_MAX_PARK_NANOS_BEFORE_SELECT =
            config.property("backoff.max.park.nanos.before.select", MICROSECONDS.toNanos(512L));
        ENGINE_BACKOFF_MAX_PARK_NANOS = config.property("backoff.max.park.nanos", MILLISECONDS.toNanos(100L));
        ENGINE_BACKOFF_MAX_SELECT_MILLIS = config.property("backoff.max.select.millis", 1);
        ENGINE_WORKER_WAKEUP = config.property("worker.wakeup", false);
        ENGINE_DRAIN_ON_CLOSE = config.property("drain.on.close", false);
        ENGINE_DETACH_ON_CLOSE = config.property("detach.on.close", true);
        ENGINE_SYNTHETIC_ABORT = config.property("synthetic.abort", false);
        ENGINE_ROUTED_DELAY_MILLIS = config.property("routed.delay.millis", 0L);
        ENGINE_CREDITOR_CHILD_CLEANUP_LINGER_MILLIS = config.property("child.cleanup.linger", SECONDS.toMillis(5L));
        ENGINE_TIMER_WHEEL_TICK_MILLIS = config.property("timer.wheel.tick.millis", 64);
        ENGINE_TIMER_WHEEL_TICKS = config.property("timer.wheel.ticks", 512);
        ENGINE_DEBUG = config.property("debug", false);
        ENGINE_VERBOSE = config.property("verbose", false);
        ENGINE_VERBOSE_COMPOSITES = config.property("verbose.composites", false);
        ENGINE_VERBOSE_SCHEMA = config.property("verbose.schema", false);
        ENGINE_VERBOSE_SCHEMA_PLAIN = config.property("verbose.schema.plain", false);
        ENGINE_VERBOSE_EXCEPTIONS = config.property("verbose.exceptions", false);
        ENGINE_VERBOSE_EVENTS = config.property("verbose.events", false);
        ENGINE_CLOCK = config.property(Clock.class, "clock",
            EngineConfiguration::decodeCLock, EngineConfiguration::defaultClock);
        ENGINE_WORKERS = config.property("workers", Math.min(Runtime.getRuntime().availableProcessors(), MAX_WORKERS));
        ENGINE_WORKER_NAME = config.property("worker.name", "engine/worker#%d");
        ENGINE_TASK_NAME = config.property("task.name", "engine/task#%d");
        ENGINE_BOSS_NAME = config.property("boss.name", "engine/boss");
        ENGINE_EXPORTER_NAME = config.property("exporter.name", "engine/exporter#%d");
        ENGINE_CACERTS_STORE_TYPE = config.property("cacerts.store.type", EngineConfiguration::cacertsStoreTypeDefault);
        ENGINE_CACERTS_STORE = config.property("cacerts.store", EngineConfiguration::cacertsStoreDefault);
        ENGINE_CACERTS_STORE_PASS = config.property("cacerts.store.pass");
        ENGINE_ERROR_REPORTER = config.property(ErrorReporter.class, "error.reporter",
            EngineConfiguration::decodeErrorReporter, EngineConfiguration::defaultErrorReporter);
        ENGINE_CERTIFICATE_REVOCATION_STRATEGY = config.property(RevocationStrategy.class, "certificate.revocation.strategy",
            EngineConfiguration::decodeRevocationStrategy, RevocationStrategy.NONE);
        ENGINE_DIAGNOSTICS_DIRECTORY = config.property(Path.class, "diagnostics.directory",
            EngineConfiguration::decodeDiagnosticsDirectory, (String) null);
        ENGINE_ROUTER = config.property("router", "engine");
        ENGINE_SERVICE_HOSTNAME = config.property("service.hostname");
        ENGINE_NODE_INSTANCE_ID_FILE = config.property(Path.class, "node.instance.id.file",
            EngineConfiguration::decodeNodeInstanceIdFile, ".instance.id");
        ENGINE_NODE_INSTANCE_ID = config.property("node.instance.id", EngineConfiguration::defaultNodeInstanceId);
        ENGINE_CONFIG = config;
    }

    public EngineConfiguration(
        Configuration config)
    {
        super(ENGINE_CONFIG, config);
    }

    public EngineConfiguration(
        Properties properties)
    {
        super(ENGINE_CONFIG, properties);
    }

    public EngineConfiguration(
        Configuration config,
        Properties defaultOverrides)
    {
        super(ENGINE_CONFIG, config, defaultOverrides);
    }

    public EngineConfiguration()
    {
        super(ENGINE_CONFIG, new Configuration());
    }

    @Deprecated
    public URL configURL()
    {
        return ENGINE_CONFIG_URL.get(this);
    }

    public URI configURI()
    {
        return ENGINE_CONFIG_URI.get(this);
    }

    public URI localConfigURI()
    {
        return ENGINE_LOCAL_CONFIG_URI.get(this);
    }

    public boolean configWatch()
    {
        return ENGINE_CONFIG_WATCH.get(this);
    }

    public int configPollIntervalSeconds()
    {
        return ENGINE_CONFIG_POLL_INTERVAL_SECONDS.getAsInt(this);
    }

    public String name()
    {
        return ENGINE_NAME.get(this);
    }

    public String version()
    {
        return ENGINE_VERSION.get(this);
    }

    public final Path directory()
    {
        return Paths.get(ENGINE_DIRECTORY.get(this));
    }

    public final Path cacheDirectory()
    {
        return ENGINE_CACHE_DIRECTORY.get(this);
    }

    public final Path diagnosticsDirectory()
    {
        return ENGINE_DIAGNOSTICS_DIRECTORY.get(this);
    }

    public int bufferPoolCapacity()
    {
        return ENGINE_BUFFER_POOL_CAPACITY.getAsInt(this);
    }

    public int bufferPoolOverflowCapacity()
    {
        return ENGINE_BUFFER_POOL_OVERFLOW_CAPACITY.getAsInt(this);
    }

    public int bufferSpanOverflowCapacity()
    {
        return ENGINE_BUFFER_SPAN_OVERFLOW_CAPACITY.getAsInt(this);
    }

    public int bufferSpanCapacity()
    {
        return ENGINE_BUFFER_SPAN_CAPACITY.getAsInt(this);
    }

    public int bufferSlotCapacity()
    {
        return ENGINE_BUFFER_SLOT_CAPACITY.getAsInt(this);
    }

    public int budgetsBufferCapacity()
    {
        return ENGINE_BUDGETS_BUFFER_CAPACITY.getAsInt(this);
    }

    public int streamsBufferCapacity()
    {
        return ENGINE_STREAMS_BUFFER_CAPACITY.getAsInt(this);
    }

    public int eventsBufferCapacity()
    {
        return ENGINE_EVENTS_BUFFER_CAPACITY.getAsInt(this);
    }

    public int countersBufferCapacity()
    {
        return ENGINE_COUNTERS_BUFFER_CAPACITY.getAsInt(this);
    }

    public int maximumMessagesPerRead()
    {
        return ENGINE_MAXIMUM_MESSAGES_PER_READ.getAsInt(this);
    }

    public int maximumExpirationsPerPoll()
    {
        return ENGINE_MAXIMUM_EXPIRATIONS_PER_POLL.getAsInt(this);
    }

    public int taskParallelism()
    {
        return ENGINE_TASK_PARALLELISM.getAsInt(this);
    }

    public boolean timestamps()
    {
        return ENGINE_TIMESTAMPS.getAsBoolean(this);
    }

    public int maxSpins()
    {
        return ENGINE_BACKOFF_MAX_SPINS.getAsInt(this);
    }

    public int maxYields()
    {
        return ENGINE_BACKOFF_MAX_YIELDS.getAsInt(this);
    }

    public long minParkNanos()
    {
        return ENGINE_BACKOFF_MIN_PARK_NANOS.getAsLong(this);
    }

    public long maxParkNanosBeforeSelect()
    {
        return ENGINE_BACKOFF_MAX_PARK_NANOS_BEFORE_SELECT.getAsLong(this);
    }

    public long maxParkNanos()
    {
        return ENGINE_BACKOFF_MAX_PARK_NANOS.getAsLong(this);
    }

    public int maxSelectMillis()
    {
        return ENGINE_BACKOFF_MAX_SELECT_MILLIS.getAsInt(this);
    }

    public int maxIdleCount()
    {
        int maxParks = (int)(Math.ceil(Math.log(maxParkNanosBeforeSelect() /  (double) minParkNanos()) / Math.log(2)));
        return (int) Math.min(Integer.MAX_VALUE, (long) maxSpins() + maxYields() + maxParks);
    }

    public boolean detachOnClose()
    {
        return ENGINE_DETACH_ON_CLOSE.getAsBoolean(this);
    }

    public boolean workerWakeup()
    {
        return ENGINE_WORKER_WAKEUP.getAsBoolean(this);
    }

    public boolean drainOnClose()
    {
        return ENGINE_DRAIN_ON_CLOSE.getAsBoolean(this);
    }

    public boolean syntheticAbort()
    {
        return ENGINE_SYNTHETIC_ABORT.getAsBoolean(this);
    }

    public long routedDelayMillis()
    {
        return ENGINE_ROUTED_DELAY_MILLIS.getAsLong(this);
    }

    public long childCleanupLingerMillis()
    {
        return ENGINE_CREDITOR_CHILD_CLEANUP_LINGER_MILLIS.getAsLong(this);
    }

    public int timerWheelTickMillis()
    {
        return ENGINE_TIMER_WHEEL_TICK_MILLIS.getAsInt(this);
    }

    public int timerWheelTicks()
    {
        return ENGINE_TIMER_WHEEL_TICKS.getAsInt(this);
    }

    public boolean debug()
    {
        return ENGINE_DEBUG.getAsBoolean(this);
    }

    public boolean verbose()
    {
        return ENGINE_VERBOSE.getAsBoolean(this);
    }

    public boolean verboseSchema()
    {
        return ENGINE_VERBOSE_SCHEMA.getAsBoolean(this);
    }

    public boolean verboseSchemaPlain()
    {
        return ENGINE_VERBOSE_SCHEMA_PLAIN.getAsBoolean(this);
    }

    public boolean verboseComposites()
    {
        return ENGINE_VERBOSE_COMPOSITES.getAsBoolean(this);
    }

    public Clock clock()
    {
        return ENGINE_CLOCK.get(this);
    }

    public String workerName(
        int index)
    {
        return threadName(ENGINE_WORKER_NAME, index);
    }

    public String taskName(
        int index)
    {
        return threadName(ENGINE_TASK_NAME, index);
    }

    public String bossName()
    {
        return threadName(ENGINE_BOSS_NAME);
    }

    public String exporterName(
        long exporterId)
    {
        return threadName(ENGINE_EXPORTER_NAME, exporterId);
    }

    private String threadName(
        PropertyDef<String> property,
        Object... args)
    {
        final String pattern = property.get(this);

        String name = null;
        try
        {
            name = String.format(pattern, args);
        }
        catch (IllegalFormatException ex)
        {
            throw new IllegalArgumentException(
                String.format("%s: invalid thread name pattern \"%s\"", property.name(), pattern), ex);
        }

        if (name.isBlank())
        {
            throw new IllegalArgumentException(String.format("%s: thread name must not be blank", property.name()));
        }

        return name;
    }

    public int workers()
    {
        final int workers = ENGINE_WORKERS.getAsInt(this);

        if (workers > MAX_WORKERS)
        {
            throw new IllegalArgumentException(String.format("%s=%d exceeds the maximum of %d workers",
                ENGINE_WORKERS.name(), workers, MAX_WORKERS));
        }

        return workers;
    }

    public String cacertsStoreType()
    {
        return ENGINE_CACERTS_STORE_TYPE.get(this);
    }

    public String cacertsStore()
    {
        return ENGINE_CACERTS_STORE.get(this);
    }

    public String cacertsStorePass()
    {
        return ENGINE_CACERTS_STORE_PASS.get(this);
    }

    public Consumer<Throwable> errorReporter()
    {
        return ENGINE_ERROR_REPORTER.get(this)::report;
    }

    public Function<String, InetAddress[]> hostResolver()
    {
        return ENGINE_HOST_RESOLVER.get(this)::resolve;
    }

    public String router()
    {
        return ENGINE_ROUTER.get(this);
    }

    public String serviceHostname()
    {
        return ENGINE_SERVICE_HOSTNAME.get(this);
    }

    public String nodeInstanceId()
    {
        return ENGINE_NODE_INSTANCE_ID.get(this);
    }

    private static int defaultTaskParallelism(
        Configuration config)
    {
        return ENGINE_WORKERS.getAsInt(config);
    }

    private static int defaultBufferPoolCapacity(
        Configuration config)
    {
        final int slotCount = scaleBySlotRatio(ENGINE_WORKER_CAPACITY.getAsInt(config), config);
        final long capacity = (long) ENGINE_BUFFER_SLOT_CAPACITY.get(config) * slotCount;

        if (capacity > Integer.MAX_VALUE)
        {
            throw new IllegalArgumentException(String.format("%s=%s exceeds the maximum buffer pool capacity",
                ENGINE_BUFFER_POOL_SLOT_RATIO.name(), ENGINE_BUFFER_POOL_SLOT_RATIO.get(config)));
        }

        return (int) capacity;
    }

    private static int scaleBySlotRatio(
        int value,
        Configuration config)
    {
        final int shift = slotRatioShift(config);

        final long scaled = shift >= 0
            ? (long) value << shift
            : ((long) value + (1L << -shift) - 1L) >> -shift;

        return (int) Math.max(1L, Math.min(scaled, Integer.MAX_VALUE));
    }

    private static int slotRatioShift(
        Configuration config)
    {
        final double ratio = ENGINE_BUFFER_POOL_SLOT_RATIO.getAsDouble(config);

        if (!(ratio > 0.0) || Double.isInfinite(ratio))
        {
            throw new IllegalArgumentException(
                String.format("%s=%s must be a positive finite number", ENGINE_BUFFER_POOL_SLOT_RATIO.name(), ratio));
        }

        final int exponent = Math.getExponent(ratio);
        final int shift = ratio == Math.scalb(1.0, exponent) ? exponent : exponent + 1;

        return Math.max(-SLOT_RATIO_SHIFT_LIMIT, Math.min(shift, SLOT_RATIO_SHIFT_LIMIT));
    }

    private static int defaultBufferSpanOverflowCapacity(
        Configuration config)
    {
        return ENGINE_BUFFER_POOL_OVERFLOW_CAPACITY.getAsInt(config);
    }

    private static int defaultStreamsBufferCapacity(
        Configuration config)
    {
        return ENGINE_BUFFER_SLOT_CAPACITY.get(config) * ENGINE_WORKER_CAPACITY.getAsInt(config);
    }

    private static int defaultBudgetsBufferCapacity(
        Configuration config)
    {
        return BudgetsLayout.SIZEOF_BUDGET_ENTRY * ENGINE_WORKER_CAPACITY.getAsInt(config);
    }

    private static int defaultWorkerCapacity(
        Configuration config)
    {
        OperatingSystemMXBean osBean = (OperatingSystemMXBean) getOperatingSystemMXBean();

        long totalMemory = osBean.getTotalMemorySize();
        double percentMemory = ENGINE_MEMORY_PERCENTAGE.get(config);
        long availableMemory = (long) (percentMemory * totalMemory);

        Path directory = Paths.get(ENGINE_DIRECTORY.get(config));
        long usableDisk = directory.toFile().getUsableSpace();
        double percentDisk = ENGINE_DISK_PERCENTAGE.get(config);
        long availableDisk = (long) (percentDisk * usableDisk);

        long maxMemory = Math.min(availableMemory, availableDisk);

        int workers = ENGINE_WORKERS.getAsInt(config);
        long workerMemory = maxMemory / workers;

        int eventsBufferSize = ENGINE_EVENTS_BUFFER_CAPACITY.get(config);
        int bufferSlotSize = ENGINE_BUFFER_SLOT_CAPACITY.get(config);

        int budgetsEntrySize = BudgetsLayout.SIZEOF_BUDGET_ENTRY;
        long bufferPoolEntrySize = scaleBySlotRatio(bufferSlotSize + DefaultBufferPool.TRAILER_ENTRY_LENGTH, config);
        int streamsEntrySize = bufferSlotSize;
        long aggregateEntrySize = bufferPoolEntrySize + budgetsEntrySize + streamsEntrySize;

        int bufferPoolMetadataSize = Integer.BYTES;
        int budgetsMetadataSize = 0;
        int streamsMetadataSize = RingBufferDescriptor.TRAILER_LENGTH;
        int aggregateMetadataSize = bufferPoolMetadataSize + budgetsMetadataSize + streamsMetadataSize;

        long workerEntriesMemory = workerMemory - eventsBufferSize - aggregateMetadataSize;
        long workerEntriesCount = workerEntriesMemory / aggregateEntrySize;

        long bufferPoolMaxSize = min(bufferPoolEntrySize * workerEntriesCount, Integer.MAX_VALUE);
        long budgetsMaxSize = min(budgetsEntrySize * workerEntriesCount, Integer.MAX_VALUE);
        long streamsMaxSize = min(streamsEntrySize * workerEntriesCount, Integer.MAX_VALUE);

        assert bufferPoolMaxSize + budgetsMaxSize + streamsMaxSize <= workerEntriesMemory;

        int bufferPoolMaxCapacity = (int) ((bufferPoolMaxSize - bufferPoolMetadataSize) / bufferPoolEntrySize);
        int budgetsMaxCapacity = (int) ((budgetsMaxSize - budgetsMetadataSize) / budgetsEntrySize);
        int streamsMaxCapacity = (int) ((streamsMaxSize - streamsMetadataSize) / streamsEntrySize);

        int newWorkersCapacity = Integer.highestOneBit(min(min(bufferPoolMaxCapacity, budgetsMaxCapacity), streamsMaxCapacity));

        return newWorkersCapacity;
    }

    private static int defaultWorkerCapacityLimit(
        Configuration config)
    {
        return ENGINE_WORKER_CAPACITY_UNBOUNDED.get(config)
            ? Integer.MAX_VALUE
            : ENGINE_WORKER_CAPACITY.get(config);
    }

    private static URI localConfigUri(
        Configuration config,
        String uri)
    {
        return uri != null ? Paths.get(uri).toUri() : null;
    }

    private static URL configURL(
        Configuration config,
        String url)
    {
        URL configURL = null;
        try
        {
            URI uri = URI.create(url);
            if (uri.getScheme() == null)
            {
                uri = URI.create(String.format("file:%s", url));
            }
            configURL = uri.toURL();
        }
        catch (MalformedURLException ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }
        return configURL;
    }

    private static Path cacheDirectory(
        Configuration config,
        String cacheDirectory)
    {
        return Paths.get(ENGINE_DIRECTORY.get(config)).resolve(cacheDirectory);
    }

    private static Path decodeNodeInstanceIdFile(
        Configuration config,
        String filename)
    {
        return Paths.get(ENGINE_DIRECTORY.get(config)).resolve(filename);
    }

    private static String defaultNodeInstanceId(
        Configuration config)
    {
        final Path instanceIdFile = ENGINE_NODE_INSTANCE_ID_FILE.get(config);

        String instanceId;
        try
        {
            if (Files.exists(instanceIdFile))
            {
                instanceId = Files.readString(instanceIdFile).strip();
            }
            else
            {
                instanceId = UUID.randomUUID().toString();
                Files.createDirectories(instanceIdFile.getParent());
                Files.writeString(instanceIdFile, instanceId, CREATE, TRUNCATE_EXISTING);
            }
        }
        catch (IOException ex)
        {
            instanceId = UUID.randomUUID().toString();
        }

        return instanceId;
    }

    private static Path decodeDiagnosticsDirectory(
        Configuration config,
        String directory)
    {
        return directory != null ? Paths.get(directory) : null;
    }

    @FunctionalInterface
    private interface HostResolver
    {
        InetAddress[] resolve(
            String name);
    }

    @FunctionalInterface
    private interface ErrorReporter
    {
        void report(
            Throwable ex);
    }

    private static String defaultName(
        Configuration config)
    {
        return System.getProperty(ZILLA_NAME_PROPERTY, "zilla");
    }

    private static String defaultVersion(
        Configuration config)
    {
        ModuleDescriptor descriptor = EngineConfiguration.class.getModule().getDescriptor();
        return descriptor != null
            ? descriptor.version().map(ModuleDescriptor.Version::toString).orElse("develop-SNAPSHOT")
            : "develop-SNAPSHOT";
    }

    private static String defaultDirectory(
        Configuration config)
    {
        return System.getProperty(ZILLA_DIRECTORY_PROPERTY, ".");
    }

    private static HostResolver decodeHostResolver(
        Configuration config,
        String value)
    {
        HostResolver resolver = null;

        try
        {
            MethodType signature = MethodType.methodType(InetAddress[].class, String.class);
            String[] parts = value.split("::");
            Class<?> ownerClass = Class.forName(parts[0]);
            String methodName = parts[1];
            MethodHandle method = MethodHandles.publicLookup().findStatic(ownerClass, methodName, signature);
            resolver = name ->
            {
                InetAddress[] addresses = null;

                try
                {
                    addresses = (InetAddress[]) method.invoke(name);
                }
                catch (Throwable ex)
                {
                    LangUtil.rethrowUnchecked(ex);
                }

                return addresses;
            };
        }
        catch (Throwable ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }

        return resolver;
    }

    private static HostResolver defaultHostResolver(
        Configuration config)
    {
        return name ->
        {
            InetAddress[] addresses = null;

            try
            {
                addresses = InetAddress.getAllByName(name);
            }
            catch (UnknownHostException ex)
            {
                LangUtil.rethrowUnchecked(ex);
            }

            return addresses;
        };
    }

    private static URI decodeConfigURI(
        Configuration config,
        String value)
    {
        return value.startsWith("file:")
            ? new File(value.substring("file:".length())).toURI()
            : URI.create(value);
    }

    private static URI defaultConfigURI(
        Configuration config)
    {
        URL url = ENGINE_CONFIG_URL.get(config);
        return decodeConfigURI(config, url.toString());
    }

    private static String cacertsStoreTypeDefault(
        Configuration config)
    {
        return System.getProperty("javax.net.ssl.trustStoreType", KeyStore.getDefaultType());
    }

    private static String cacertsStoreDefault(
        Configuration config)
    {
        return System.getProperty("javax.net.ssl.trustStore");
    }

    private static ErrorReporter defaultErrorReporter(
        Configuration config)
    {
        boolean exceptions = ENGINE_VERBOSE_EXCEPTIONS.get(config);

        return exceptions
            ? e -> e.printStackTrace(System.err)
            : e -> System.err.println(e.getMessage());
    }

    private static Clock defaultClock(
        Configuration config)
    {
        return Clock.systemUTC();
    }

    private static ErrorReporter decodeErrorReporter(
        Configuration config,
        String value)
    {
        ErrorReporter reporter = null;

        try
        {
            MethodType signature = MethodType.methodType(Void.class, Throwable.class);
            String[] parts = value.split("::");
            Class<?> ownerClass = Class.forName(parts[0]);
            String methodName = parts[1];
            MethodHandle method = MethodHandles.publicLookup().findStatic(ownerClass, methodName, signature);
            reporter = ex ->
            {
                try
                {
                    method.invoke(ex);
                }
                catch (Throwable t)
                {
                    LangUtil.rethrowUnchecked(t);
                }
            };
        }
        catch (Throwable ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }

        return reporter;
    }

    private static Clock decodeCLock(
        Configuration config,
        String value)
    {
        Clock clock = null;

        try
        {
            MethodType signature = MethodType.methodType(Clock.class);
            String[] parts = value.split("::");
            Class<?> ownerClass = Class.forName(parts[0]);
            String methodName = parts[1];
            MethodHandle method = MethodHandles.publicLookup().findStatic(ownerClass, methodName, signature);
            clock = (Clock) method.invoke();
        }
        catch (Throwable ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }

        return clock;
    }

    private static RevocationStrategy decodeRevocationStrategy(
        String value)
    {
        return RevocationStrategy.valueOf(value.toUpperCase());
    }
}
