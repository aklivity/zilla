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

import static io.aklivity.zilla.runtime.engine.internal.layouts.metrics.HistogramsLayout.READERS;
import static io.aklivity.zilla.runtime.engine.namespace.NamespacedId.NO_LOCAL_ID;
import static io.aklivity.zilla.runtime.engine.namespace.NamespacedId.NO_NAMESPACE_ID;
import static java.nio.channels.Channels.newWriter;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.nio.file.StandardOpenOption.APPEND;
import static java.nio.file.StandardOpenOption.CREATE;
import static java.util.concurrent.Executors.newFixedThreadPool;
import static java.util.stream.Collectors.toList;
import static org.agrona.LangUtil.rethrowUnchecked;

import java.io.BufferedWriter;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.nio.channels.FileChannel;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.ServiceLoader;
import java.util.ServiceLoader.Provider;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

import org.agrona.ErrorHandler;
import org.agrona.collections.Int2ObjectHashMap;

import io.aklivity.zilla.config.engine.EngineInfo;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.config.engine.NamespaceConfig;
import io.aklivity.zilla.config.engine.RouterConfig;
import io.aklivity.zilla.runtime.engine.binding.Binding;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.binding.function.MessageReader;
import io.aklivity.zilla.runtime.engine.catalog.Catalog;
import io.aklivity.zilla.runtime.engine.classifier.Classifier;
import io.aklivity.zilla.runtime.engine.diagnostic.EngineDiagnosticsTask;
import io.aklivity.zilla.runtime.engine.embedding.Embedding;
import io.aklivity.zilla.runtime.engine.event.EventFormatter;
import io.aklivity.zilla.runtime.engine.event.EventFormatterFactory;
import io.aklivity.zilla.runtime.engine.exporter.Exporter;
import io.aklivity.zilla.runtime.engine.ext.EngineExtContext;
import io.aklivity.zilla.runtime.engine.ext.EngineExtSpi;
import io.aklivity.zilla.runtime.engine.guard.Guard;
import io.aklivity.zilla.runtime.engine.internal.Info;
import io.aklivity.zilla.runtime.engine.internal.Ready;
import io.aklivity.zilla.runtime.engine.internal.Tuning;
import io.aklivity.zilla.runtime.engine.internal.event.EngineEventContext;
import io.aklivity.zilla.runtime.engine.internal.event.io.EventReader;
import io.aklivity.zilla.runtime.engine.internal.event.io.EventWriter;
import io.aklivity.zilla.runtime.engine.internal.registry.EngineBoss;
import io.aklivity.zilla.runtime.engine.internal.registry.EngineManager;
import io.aklivity.zilla.runtime.engine.internal.registry.EngineWorker;
import io.aklivity.zilla.runtime.engine.internal.registry.EngineWorkerExts;
import io.aklivity.zilla.runtime.engine.limit.Limit;
import io.aklivity.zilla.runtime.engine.metrics.Collector;
import io.aklivity.zilla.runtime.engine.metrics.MetricGroup;
import io.aklivity.zilla.runtime.engine.model.Model;
import io.aklivity.zilla.runtime.engine.namespace.NamespacedId;
import io.aklivity.zilla.runtime.engine.router.Router;
import io.aklivity.zilla.runtime.engine.router.RouterFactory;
import io.aklivity.zilla.runtime.engine.store.Store;
import io.aklivity.zilla.runtime.engine.vault.Vault;

public final class Engine implements Collector, AutoCloseable
{
    public static final String NAME = "engine";

    private final Collection<Binding> bindings;
    private final ExecutorService tasks;
    private final Tuning tuning;
    private final List<EngineExtSpi> extensions;
    private final ContextImpl context;

    private final AtomicInteger nextTaskId;
    private final ThreadFactory factory;

    final List<EngineWorker> workers;
    private final EngineBoss boss;
    private final boolean readonly;
    private final EngineConfiguration config;
    private final Clock clock;
    private final EngineManager manager;
    private final EngineDiagnosticsTask diagnostics;
    private final RouterConfig routerConfig;

    private final EventWriter eventWriter;
    private final AtomicBoolean initialized;
    private final AtomicBoolean closed;

    private FileSystem fileSystem = null;

    Engine(
        EngineConfiguration config,
        Collection<Binding> bindings,
        Collection<Exporter> exporters,
        Collection<Guard> guards,
        Collection<MetricGroup> metricGroups,
        Collection<Vault> vaults,
        Collection<Catalog> catalogs,
        Collection<Embedding> embeddings,
        Collection<Classifier> classifiers,
        Collection<Model> models,
        Collection<Store> stores,
        Collection<Limit> limits,
        EventFormatterFactory eventFormatterFactory,
        ErrorHandler errorHandler,
        Collection<EngineAffinity> affinities,
        boolean readonly)
    {
        this.config = config;
        this.clock = config.clock();
        this.nextTaskId = new AtomicInteger();
        this.factory = Executors.defaultThreadFactory();

        EngineDiagnosticsTask diagnostics = EngineDiagnosticsTask.of(config);
        ErrorHandler diagnoseOnError = ex ->
        {
            diagnostics.run();
            errorHandler.onError(ex);
        };

        ExecutorService tasks = null;
        if (config.taskParallelism() > 0)
        {
            tasks = newFixedThreadPool(config.taskParallelism(), this::newTaskThread);
        }

        Info info = new Info.Builder()
            .directory(config.directory())
            .workers(config.workers())
            .readonly(readonly)
            .build();
        int workerCount = info.workers();

        if (readonly && !Ready.initialized(config.directory(), info.startTime()))
        {
            throw new EngineNotInitializedException(String.format("Engine not yet initialized: %s", config.directory()));
        }

        final Router router = RouterFactory.instantiate().create(config.router(), config);
        bootstrapLabels(router);
        router.watchLabels(this::flushLabel);

        // resolved once here, not per worker -- this instance's node identity is fixed for the
        // lifetime of the engine, and Engine already owns both the router and each worker's
        // construction, so it is the one place with standing to decide it and hand it down.
        final String instanceId = config.nodeInstanceId();
        final long startedAtMillis = clock.millis();
        final byte nodeId = router.supplyNodeId(instanceId);

        Int2ObjectHashMap<ToIntFunction<KindConfig>> maxWorkersByBindingType = new Int2ObjectHashMap<>();

        // ensure parity with external labelIds
        for (EngineAffinity affinity : affinities)
        {
            router.supplyLabelId(affinity.namespace);
            router.supplyLabelId(affinity.binding);
        }

        for (Binding binding : bindings)
        {
            String name = binding.name();
            maxWorkersByBindingType.put(name.intern().hashCode(), binding::workers);
        }
        IntFunction<ToIntFunction<KindConfig>> maxWorkers = maxWorkersByBindingType::get;

        Tuning tuning = new Tuning(config.directory(), workerCount);
        if (!readonly)
        {
            tuning.reset();
        }
        for (EngineAffinity affinity : affinities)
        {
            int namespaceId = router.supplyLabelId(affinity.namespace);
            int localId = router.supplyLabelId(affinity.binding);
            long bindingId = NamespacedId.id(namespaceId, localId);
            tuning.affinity(bindingId, affinity.mask);
        }
        this.tuning = tuning;

        this.eventWriter = new EventWriter(config.directory().resolve("events"), config.eventsBufferCapacity(), readonly);

        this.boss = new EngineBoss(config, diagnoseOnError, bindings);

        final URI configURI = config.configURI();

        if (configURI.getScheme().startsWith("http"))
        {
            try
            {
                fileSystem = FileSystems.newFileSystem(configURI, config.asMap());
            }
            catch (IOException ex)
            {
                rethrowUnchecked(ex);
            }
        }

        final RouterConfig routerConfig = RouterConfig.builder()
            .id(0L)
            .name(router.name())
            .build();
        this.routerConfig = routerConfig;

        final EngineWorkerExts workerExts = EngineWorkerExts.load();

        List<EngineWorker> workers = new ArrayList<>(workerCount);
        for (int workerIndex = 0; workerIndex < workerCount; workerIndex++)
        {
            EngineWorker worker =
                new EngineWorker(config, tasks, diagnoseOnError, tuning::affinity, bindings, exporters,
                    guards, vaults, catalogs, embeddings, classifiers, models, metricGroups, stores, limits,
                    router, nodeId, instanceId, startedAtMillis, routerConfig,
                    this, this::supplyEventReader, eventFormatterFactory, workerIndex, readonly, this::process, boss,
                    this::supplyWaker, workerExts);
            workers.add(worker);
        }
        this.workers = workers;

        final Consumer<String> logger = config.verbose() ? System.out::println : m -> {};

        final List<EngineExtSpi> extensions = ServiceLoader.load(EngineExtSpi.class).stream()
                .map(Provider::get)
                .collect(toList());

        final ContextImpl context = new ContextImpl(config, diagnoseOnError, router::supplyLabelId);

        final EngineInfo engineInfo = new EngineInfo();

        final Collection<URL> systemConfigs = new ArrayList<>();
        bindings.stream()
            .map(Binding::system)
            .filter(Objects::nonNull)
            .forEach(systemConfigs::add);
        exporters.stream()
            .map(Exporter::system)
            .filter(Objects::nonNull)
            .forEach(systemConfigs::add);

        final Map<String, Binding> bindingsByType = bindings.stream()
            .collect(Collectors.toMap(b -> b.name(), b -> b));
        final Map<String, Guard> guardsByType = guards.stream()
            .collect(Collectors.toMap(g -> g.name(), g -> g));
        final Map<String, Limit> limitsByType = limits.stream()
            .collect(Collectors.toMap(l -> l.name(), l -> l));

        EngineEventContext events = new EngineEventContext(this);

        EngineManager manager = new EngineManager(
            systemConfigs,
            engineInfo,
            bindingsByType::get,
            guardsByType::get,
            limitsByType::get,
            router::supplyLabelId,
            router::supplyLabel,
            maxWorkers,
            tuning,
            boss,
            workers,
            logger,
            context,
            config,
            events,
            extensions);

        this.bindings = bindings;
        this.tasks = tasks;
        this.extensions = extensions;
        this.context = context;
        this.readonly = readonly;
        this.manager = manager;
        this.diagnostics = diagnostics;
        this.initialized = new AtomicBoolean(false);
        this.closed = new AtomicBoolean(false);
    }

    public <T> T binding(
        Class<T> kind)
    {
        return bindings.stream()
                .filter(kind::isInstance)
                .map(kind::cast)
                .findFirst()
                .orElse(null);
    }

    private void process(
        NamespaceConfig config)
    {
        manager.process(config);
    }

    private void bootstrapLabels(
        Router router)
    {
        Path labelsPath = config.directory().resolve("labels");

        try
        {
            if (Files.exists(labelsPath))
            {
                for (String label : Files.readAllLines(labelsPath))
                {
                    router.supplyLabelId(label);
                }
            }
        }
        catch (IOException ex)
        {
            rethrowUnchecked(ex);
        }
    }

    private void flushLabel(
        String label,
        int labelId)
    {
        Path labelsPath = config.directory().resolve("labels");

        try
        {
            Files.createDirectories(labelsPath.getParent());

            try (FileChannel channel = FileChannel.open(labelsPath, CREATE, APPEND))
            {
                try (BufferedWriter out = new BufferedWriter(newWriter(channel, UTF_8.name())))
                {
                    out.write(label);
                    out.write('\n');
                }
            }
        }
        catch (IOException ex)
        {
            rethrowUnchecked(ex);
        }
    }

    public void init()
    {
        if (initialized.compareAndSet(false, true))
        {
            for (EngineWorker worker : workers)
            {
                worker.doStart();
            }

            boss.doStart();
        }
    }

    public void start() throws Exception
    {
        // start workers and boss if init() has not already been called; idempotent
        init();

        // ignore the config file in read-only mode; no config will be read so no namespaces, bindings, etc. will be attached
        if (!readonly)
        {
            manager.start();

            workers.stream()
                .map(w -> w.attachRouter(routerConfig))
                .reduce(CompletableFuture::allOf)
                .ifPresent(CompletableFuture::join);

            Ready.markReady(config.directory());
        }
    }

    public void diagnose()
    {
        diagnostics.run();
    }

    @Override
    public void close() throws Exception
    {
        if (!closed.compareAndSet(false, true))
        {
            return;
        }

        if (config.drainOnClose())
        {
            workers.stream()
                   .filter(worker -> !worker.runner().isClosed())
                   .forEach(EngineWorker::drain);
        }

        final List<Throwable> errors = new ArrayList<>();

        if (!readonly)
        {
            manager.close();
        }

        try
        {
            boss.detachAllNow();
        }
        catch (Throwable ex)
        {
            errors.add(ex);
        }

        for (EngineWorker worker : workers)
        {
            try
            {
                worker.doClose();
            }
            catch (Throwable ex)
            {
                errors.add(ex);
            }
        }

        try
        {
            boss.doClose();
        }
        catch (Throwable ex)
        {
            errors.add(ex);
        }

        if (tasks != null)
        {
            tasks.shutdownNow();
        }

        tuning.close();
        eventWriter.close();

        extensions.forEach(e -> e.onUnregistered(context));

        if (!errors.isEmpty())
        {
            final Throwable t = errors.get(0);
            errors.stream().filter(x -> x != t).forEach(x -> t.addSuppressed(x));
            rethrowUnchecked(t);
        }

        if (fileSystem != null)
        {
            fileSystem.close();
        }
    }

    // required for testing
    public ContextImpl context()
    {
        return context;
    }

    public EventWriter eventWriter()
    {
        return eventWriter;
    }

    public MessageConsumer supplyEventWriter()
    {
        return this.eventWriter::writeEvent;
    }

    public Clock clock()
    {
        return clock;
    }

    public RouterConfig routerConfig()
    {
        return routerConfig;
    }

    public static EngineBuilder builder()
    {
        return new EngineBuilder();
    }

    private Thread newTaskThread(
        Runnable r)
    {
        Thread t = factory.newThread(r);

        if (t != null)
        {
            t.setName(config.taskName(nextTaskId.getAndIncrement()));
        }

        return t;
    }

    @Override
    public LongSupplier counter(
        long bindingId,
        int metricId,
        int attributesId)
    {
        return () -> aggregateCounterValue(bindingId, metricId, attributesId);
    }

    private long aggregateCounterValue(
        long bindingId,
        int metricId,
        int attributesId)
    {
        long result = 0;
        for (EngineWorker worker : workers)
        {
            LongSupplier reader = worker.supplyCounter(bindingId, metricId, attributesId);
            result += reader.getAsLong();
        }
        return result;
    }

    // required for testing
    public LongConsumer counterWriter(
        long bindingId,
        int metricId,
        int attributesId,
        int core)
    {
        EngineWorker worker = workers.toArray(EngineWorker[]::new)[core];
        return worker.supplyCounterWriter(bindingId, metricId, attributesId);
    }

    @Override
    public LongSupplier gauge(
        long bindingId,
        int metricId,
        int attributesId)
    {
        return () -> aggregateGaugeValue(bindingId, metricId, attributesId);
    }

    private long aggregateGaugeValue(
        long bindingId,
        int metricId,
        int attributesId)
    {
        long result = 0;
        for (EngineWorker worker : workers)
        {
            LongSupplier reader = worker.supplyGauge(bindingId, metricId, attributesId);
            result += reader.getAsLong();
        }
        return result;
    }

    public LongSupplier counter(
        long bindingId,
        int metricId,
        int attributesId,
        int worker)
    {
        return worker >= 0 && worker < workers.size()
            ? workers.get(worker).supplyCounter(bindingId, metricId, attributesId)
            : null;
    }

    public int workerCount()
    {
        return workers.size();
    }

    public LongSupplier gauge(
        long bindingId,
        int metricId,
        int attributesId,
        int worker)
    {
        return worker >= 0 && worker < workers.size()
            ? workers.get(worker).supplyGauge(bindingId, metricId, attributesId)
            : null;
    }

    // required for testing
    public LongConsumer gaugeWriter(
        long bindingId,
        int metricId,
        int attributesId,
        int core)
    {
        EngineWorker worker = workers.get(core);
        return worker.supplyGaugeWriter(bindingId, metricId, attributesId);
    }

    @Override
    public LongSupplier[] histogram(
        long bindingId,
        int metricId,
        int attributesId)
    {
        return createHistogramReaders(bindingId, metricId, attributesId);
    }

    private LongSupplier[] createHistogramReaders(
        long bindingId,
        int metricId,
        int attributesId)
    {
        LongSupplier[] result = new LongSupplier[READERS];
        for (int i = 0; i < READERS; i++)
        {
            final int index = i;
            result[index] = () -> aggregateHistogramValue(bindingId, metricId, attributesId, index);
        }
        return result;
    }

    private long aggregateHistogramValue(
        long bindingId,
        int metricId,
        int attributesId,
        int index)
    {
        long result = 0L;
        for (EngineWorker worker : workers)
        {
            LongSupplier[] readers = worker.supplyHistogram(bindingId, metricId, attributesId);
            result += readers[index].getAsLong();
        }
        return result;
    }

    // required for testing
    public LongConsumer histogramWriter(
        long bindingId,
        int metricId,
        int attributesId,
        int core)
    {
        EngineWorker worker = workers.get(core);
        return worker.supplyHistogramWriter(bindingId, metricId, attributesId);
    }

    @Override
    public long[][] counterIds()
    {
        return mergeIds(EngineWorker::counterIds);
    }

    @Override
    public long[][] gaugeIds()
    {
        return mergeIds(EngineWorker::gaugeIds);
    }

    @Override
    public long[][] histogramIds()
    {
        return mergeIds(EngineWorker::histogramIds);
    }

    private long[][] mergeIds(
        Function<EngineWorker, long[][]> supplier)
    {
        Map<List<Long>, long[]> merged = new LinkedHashMap<>();
        for (EngineWorker worker : workers)
        {
            for (long[] ids : supplier.apply(worker))
            {
                merged.putIfAbsent(List.of(ids[0], ids[1], ids[2]), ids);
            }
        }
        return merged.values().toArray(long[][]::new);
    }

    private Runnable supplyWaker(
        int index)
    {
        assert index < workers.size();

        return workers.get(index)::wakeup;
    }

    public MessageReader supplyEventReader()
    {
        List<EventWriter> writers = workers.stream()
            .map(EngineWorker::eventWriter)
            .collect(Collectors.toCollection(ArrayList::new));
        writers.add(eventWriter);
        return new EventReader(writers);
    }

    public String supplyLocalName(
        long namespacedId)
    {
        EngineWorker worker = workers.get(0);
        return worker.supplyLocalName(namespacedId);
    }

    public String supplyQName(
        long namespacedId)
    {
        EngineWorker worker = workers.get(0);
        return worker.supplyQName(namespacedId);
    }

    public int supplyLabelId(
        String label)
    {
        EngineWorker worker = workers.get(0);
        return worker.supplyTypeId(label);
    }

    public EventFormatter supplyEventFormatter()
    {
        EngineWorker worker = workers.get(0);
        return worker.supplyEventFormatter();
    }

    public long supplyNamespacedId(
        String namespace,
        String name)
    {
        final int namespaceId = supplyLabelId(namespace);
        final int bindingId = supplyLabelId(name);
        return NamespacedId.id(namespaceId, bindingId);
    }

    // visible for testing
    public final class ContextImpl implements EngineExtContext
    {
        private final Configuration config;
        private final ErrorHandler errorHandler;
        private final ToIntFunction<String> supplyLabelId;

        private ContextImpl(
            Configuration config,
            ErrorHandler errorHandler,
            ToIntFunction<String> supplyLabelId)
        {
            this.config = config;
            this.errorHandler = errorHandler;
            this.supplyLabelId = supplyLabelId;
        }

        @Override
        public Configuration config()
        {
            return config;
        }

        @Override
        public void onError(
            Exception error)
        {
            errorHandler.onError(error);
        }

        @Override
        public LongSupplier counter(
            String namespace,
            String binding,
            String metric)
        {
            int namespaceId = namespace != null ? supplyLabelId.applyAsInt(namespace) : NO_NAMESPACE_ID;
            int localId = binding != null ? supplyLabelId.applyAsInt(binding) : NO_LOCAL_ID;
            int metricId = supplyLabelId.applyAsInt(metric);
            long bindingId = NamespacedId.id(namespaceId, localId);
            return Engine.this.counter(bindingId, metricId, 0);
        }

        @Override
        public LongSupplier gauge(
            String namespace,
            String binding,
            String metric)
        {
            int namespaceId = namespace != null ? supplyLabelId.applyAsInt(namespace) : NO_NAMESPACE_ID;
            int localId = binding != null ? supplyLabelId.applyAsInt(binding) : NO_LOCAL_ID;
            int metricId = supplyLabelId.applyAsInt(metric);
            long bindingId = NamespacedId.id(namespaceId, localId);
            return Engine.this.gauge(bindingId, metricId, 0);
        }

        @Override
        public int workers()
        {
            return Engine.this.workerCount();
        }

        @Override
        public LongSupplier counter(
            String namespace,
            String binding,
            String metric,
            int worker)
        {
            int namespaceId = namespace != null ? supplyLabelId.applyAsInt(namespace) : NO_NAMESPACE_ID;
            int localId = binding != null ? supplyLabelId.applyAsInt(binding) : NO_LOCAL_ID;
            int metricId = supplyLabelId.applyAsInt(metric);
            long bindingId = NamespacedId.id(namespaceId, localId);
            return Engine.this.counter(bindingId, metricId, 0, worker);
        }

        @Override
        public LongSupplier gauge(
            String namespace,
            String binding,
            String metric,
            int worker)
        {
            int namespaceId = namespace != null ? supplyLabelId.applyAsInt(namespace) : NO_NAMESPACE_ID;
            int localId = binding != null ? supplyLabelId.applyAsInt(binding) : NO_LOCAL_ID;
            int metricId = supplyLabelId.applyAsInt(metric);
            long bindingId = NamespacedId.id(namespaceId, localId);
            return Engine.this.gauge(bindingId, metricId, 0, worker);
        }

        // required for testing
        public LongConsumer gaugeWriter(
            String namespace,
            String binding,
            String metric,
            int core)
        {
            int namespaceId = namespace != null ? supplyLabelId.applyAsInt(namespace) : NO_NAMESPACE_ID;
            int localId = binding != null ? supplyLabelId.applyAsInt(binding) : NO_LOCAL_ID;
            int metricId = supplyLabelId.applyAsInt(metric);
            long bindingId = NamespacedId.id(namespaceId, localId);
            return Engine.this.gaugeWriter(bindingId, metricId, 0, core);
        }

        // required for testing
        public LongConsumer counterWriter(
            String namespace,
            String binding,
            String metric,
            int core)
        {
            int namespaceId = namespace != null ? supplyLabelId.applyAsInt(namespace) : NO_NAMESPACE_ID;
            int localId = binding != null ? supplyLabelId.applyAsInt(binding) : NO_LOCAL_ID;
            int metricId = supplyLabelId.applyAsInt(metric);
            long bindingId = NamespacedId.id(namespaceId, localId);
            return Engine.this.counterWriter(bindingId, metricId, 0, core);
        }
    }
}
