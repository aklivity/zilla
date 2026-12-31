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
package io.aklivity.zilla.runtime.engine.internal.registry;

import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_WORKER_CAPACITY_LIMIT;
import static io.aklivity.zilla.runtime.engine.budget.BudgetCreditor.NO_BUDGET_ID;
import static io.aklivity.zilla.runtime.engine.concurrent.Signaler.NO_CANCEL_ID;
import static io.aklivity.zilla.runtime.engine.internal.registry.MetricHandlerKind.ORIGIN;
import static io.aklivity.zilla.runtime.engine.internal.registry.MetricHandlerKind.ROUTED;
import static io.aklivity.zilla.runtime.engine.internal.stream.BudgetId.ownerIndex;
import static io.aklivity.zilla.runtime.engine.internal.stream.StreamId.abortedState;
import static io.aklivity.zilla.runtime.engine.internal.stream.StreamId.clientIndex;
import static io.aklivity.zilla.runtime.engine.internal.stream.StreamId.instanceId;
import static io.aklivity.zilla.runtime.engine.internal.stream.StreamId.isInitial;
import static io.aklivity.zilla.runtime.engine.internal.stream.StreamId.replyId;
import static io.aklivity.zilla.runtime.engine.internal.stream.StreamId.serverIndex;
import static io.aklivity.zilla.runtime.engine.internal.stream.StreamId.streamId;
import static io.aklivity.zilla.runtime.engine.internal.stream.StreamId.streamIndex;
import static io.aklivity.zilla.runtime.engine.internal.stream.StreamId.throttleIndex;
import static io.aklivity.zilla.runtime.engine.internal.types.stream.FrameFW.FIELD_OFFSET_STREAM_ID;
import static io.aklivity.zilla.runtime.engine.metrics.Metric.Kind.COUNTER;
import static io.aklivity.zilla.runtime.engine.metrics.Metric.Kind.GAUGE;
import static io.aklivity.zilla.runtime.engine.metrics.Metric.Kind.HISTOGRAM;
import static io.aklivity.zilla.runtime.engine.metrics.MetricContext.Direction.RECEIVED;
import static io.aklivity.zilla.runtime.engine.metrics.MetricContext.Direction.SENT;
import static io.aklivity.zilla.runtime.engine.namespace.NamespacedId.NO_NAMESPACED_ID;
import static java.lang.Boolean.FALSE;
import static java.lang.Boolean.TRUE;
import static java.lang.ThreadLocal.withInitial;
import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static java.util.stream.Collectors.toMap;
import static org.agrona.CloseHelper.quietClose;
import static org.agrona.LangUtil.rethrowUnchecked;
import static org.agrona.concurrent.AgentRunner.startOnThread;

import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectableChannel;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.LongConsumer;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;
import java.util.function.LongUnaryOperator;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.agrona.DeadlineTimerWheel;
import org.agrona.DeadlineTimerWheel.TimerHandler;
import org.agrona.ErrorHandler;
import org.agrona.LangUtil;
import org.agrona.collections.Int2ObjectHashMap;
import org.agrona.collections.Long2ObjectHashMap;
import org.agrona.collections.LongHashSet;
import org.agrona.collections.Object2ObjectHashMap;
import org.agrona.concurrent.Agent;
import org.agrona.concurrent.AgentRunner;
import org.agrona.concurrent.AgentTerminationException;
import org.agrona.concurrent.BackoffIdleStrategy;
import org.agrona.concurrent.IdleStrategy;
import org.agrona.hints.ThreadHints;

import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.EngineConfigWriter;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.config.engine.LimitConfig;
import io.aklivity.zilla.config.engine.LimitCostConfig;
import io.aklivity.zilla.config.engine.LimitedConfig;
import io.aklivity.zilla.config.engine.ModelConfig;
import io.aklivity.zilla.config.engine.NamespaceConfig;
import io.aklivity.zilla.config.engine.RouteConfig;
import io.aklivity.zilla.config.engine.RouterConfig;
import io.aklivity.zilla.config.engine.TelemetryRefConfig;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.common.agrona.concurrent.MessageHandlerEx;
import io.aklivity.zilla.runtime.common.agrona.concurrent.RingBufferEx;
import io.aklivity.zilla.runtime.engine.AffinityScope;
import io.aklivity.zilla.runtime.engine.EngineConfiguration;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.Binding;
import io.aklivity.zilla.runtime.engine.binding.BindingContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.binding.function.MessageReader;
import io.aklivity.zilla.runtime.engine.budget.BudgetCredit;
import io.aklivity.zilla.runtime.engine.budget.BudgetCreditor;
import io.aklivity.zilla.runtime.engine.budget.BudgetDebit;
import io.aklivity.zilla.runtime.engine.budget.BudgetDebitor;
import io.aklivity.zilla.runtime.engine.budget.BudgetFlusher;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.catalog.Catalog;
import io.aklivity.zilla.runtime.engine.catalog.CatalogContext;
import io.aklivity.zilla.runtime.engine.catalog.CatalogHandler;
import io.aklivity.zilla.runtime.engine.classifier.Classifier;
import io.aklivity.zilla.runtime.engine.classifier.ClassifierContext;
import io.aklivity.zilla.runtime.engine.classifier.ClassifierHandler;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;
import io.aklivity.zilla.runtime.engine.embedding.Embedding;
import io.aklivity.zilla.runtime.engine.embedding.EmbeddingContext;
import io.aklivity.zilla.runtime.engine.embedding.EmbeddingHandler;
import io.aklivity.zilla.runtime.engine.event.EventFormatter;
import io.aklivity.zilla.runtime.engine.event.EventFormatterFactory;
import io.aklivity.zilla.runtime.engine.exporter.Exporter;
import io.aklivity.zilla.runtime.engine.exporter.ExporterContext;
import io.aklivity.zilla.runtime.engine.exporter.ExporterHandler;
import io.aklivity.zilla.runtime.engine.guard.Guard;
import io.aklivity.zilla.runtime.engine.guard.GuardContext;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.internal.budget.BudgetHandleRegistry;
import io.aklivity.zilla.runtime.engine.internal.budget.DefaultBudgetCreditor;
import io.aklivity.zilla.runtime.engine.internal.budget.DefaultBudgetDebitor;
import io.aklivity.zilla.runtime.engine.internal.budget.FacadeBudgetCredit;
import io.aklivity.zilla.runtime.engine.internal.budget.FacadeBudgetDebit;
import io.aklivity.zilla.runtime.engine.internal.buffer.WriteBuffers;
import io.aklivity.zilla.runtime.engine.internal.event.io.EventWriter;
import io.aklivity.zilla.runtime.engine.internal.exporter.ExporterAgent;
import io.aklivity.zilla.runtime.engine.internal.layouts.BindingsLayout;
import io.aklivity.zilla.runtime.engine.internal.layouts.BudgetsLayout;
import io.aklivity.zilla.runtime.engine.internal.layouts.BufferPoolLayout;
import io.aklivity.zilla.runtime.engine.internal.layouts.StreamsLayout;
import io.aklivity.zilla.runtime.engine.internal.layouts.metrics.CountersLayout;
import io.aklivity.zilla.runtime.engine.internal.layouts.metrics.GaugesLayout;
import io.aklivity.zilla.runtime.engine.internal.layouts.metrics.HistogramsLayout;
import io.aklivity.zilla.runtime.engine.internal.layouts.metrics.MetricsLayout;
import io.aklivity.zilla.runtime.engine.internal.metrics.EngineBufferPoolOverflowUsageMetric;
import io.aklivity.zilla.runtime.engine.internal.metrics.EngineBufferPoolOverflowsMetric;
import io.aklivity.zilla.runtime.engine.internal.metrics.EngineBufferPoolRefusalsMetric;
import io.aklivity.zilla.runtime.engine.internal.metrics.EngineWorkersCapacityMetric;
import io.aklivity.zilla.runtime.engine.internal.metrics.EngineWorkersCountMetric;
import io.aklivity.zilla.runtime.engine.internal.metrics.EngineWorkersListenersBoundMetric;
import io.aklivity.zilla.runtime.engine.internal.metrics.EngineWorkersListenersUnboundMetric;
import io.aklivity.zilla.runtime.engine.internal.metrics.EngineWorkersUsageMetric;
import io.aklivity.zilla.runtime.engine.internal.metrics.EngineWorkersUsageRebalancedMetric;
import io.aklivity.zilla.runtime.engine.internal.metrics.LimitMetric;
import io.aklivity.zilla.runtime.engine.internal.poller.Poller;
import io.aklivity.zilla.runtime.engine.internal.stream.StreamId;
import io.aklivity.zilla.runtime.engine.internal.stream.Target;
import io.aklivity.zilla.runtime.engine.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.ChallengeFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.FrameFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.RedirectFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.SignalFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.engine.limit.Limit;
import io.aklivity.zilla.runtime.engine.limit.LimitContext;
import io.aklivity.zilla.runtime.engine.limit.LimitHandler;
import io.aklivity.zilla.runtime.engine.limit.RouteLimiter;
import io.aklivity.zilla.runtime.engine.metrics.Collector;
import io.aklivity.zilla.runtime.engine.metrics.Metric;
import io.aklivity.zilla.runtime.engine.metrics.MetricContext;
import io.aklivity.zilla.runtime.engine.metrics.MetricGroup;
import io.aklivity.zilla.runtime.engine.model.Model;
import io.aklivity.zilla.runtime.engine.model.ModelContext;
import io.aklivity.zilla.runtime.engine.model.ModelHandler;
import io.aklivity.zilla.runtime.engine.namespace.NamespacedId;
import io.aklivity.zilla.runtime.engine.poller.PollerKey;
import io.aklivity.zilla.runtime.engine.router.Router;
import io.aklivity.zilla.runtime.engine.router.RouterContext;
import io.aklivity.zilla.runtime.engine.store.Store;
import io.aklivity.zilla.runtime.engine.store.StoreContext;
import io.aklivity.zilla.runtime.engine.store.StoreHandler;
import io.aklivity.zilla.runtime.engine.vault.Vault;
import io.aklivity.zilla.runtime.engine.vault.VaultContext;
import io.aklivity.zilla.runtime.engine.vault.VaultHandler;

public class EngineWorker implements EngineContext, Agent
{
    private static final int RESERVED_SIZE = 33;

    private static final int SHIFT_SIZE = 56;

    private static final int NODE_SHIFT_SIZE = 48;

    private static final int SIGNAL_TASK_QUEUED = 1;
    private static final int SIGNAL_AFFINITY_CHANGED = 2;

    private final FrameFW frameRO = new FrameFW();
    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final FlushFW flushRO = new FlushFW();
    private final WindowFW windowRO = new WindowFW();
    private final SignalFW signalRO = new SignalFW();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();

    private final int localIndex;
    private final byte selfNodeId;
    private final long affinity;
    private final EngineConfiguration config;
    private final Clock clock;
    private final String agentName;
    private final Function<String, InetAddress[]> resolveHost;
    private final boolean timestamps;
    private final Collection<Binding> bindings;
    private final Collection<Exporter> exporters;
    private final Collection<Guard> guards;
    private final Collection<Vault> vaults;
    private final Collection<Catalog> catalogs;
    private final Collection<Embedding> embeddings;
    private final Collection<Classifier> classifiers;
    private final Collection<Model> models;
    private final Collection<MetricGroup> metricGroups;
    private final Collection<Store> stores;
    private final Collection<Limit> limits;
    private final Collector collector;
    private final Consumer<NamespaceConfig> process;
    private boolean limitSeriesDropped;
    private final String instanceId;
    private final long startedAtMillis;
    private final Map<String, MetricGroup> metricGroupsByName;
    private final StreamsLayout streamsLayout;
    private final BufferPoolLayout bufferPoolLayout;
    private final RingBufferEx streamsBuffer;
    private final LongHashSet deferred = new LongHashSet();
    private volatile boolean draining;
    private final MutableDirectBufferEx writeBuffer;
    private final WriteBuffers writeBuffers;
    private final Long2ObjectHashMap<LongHashSet> streamSets;
    private final Int2ObjectHashMap<MessageConsumer>[] streams;
    private final Int2ObjectHashMap<MessageConsumer>[] throttles;
    private final Int2ObjectHashMap<MessageConsumer> writersByIndex;
    private final Int2ObjectHashMap<Target> targetsByIndex;
    private final BufferPool bufferPool;
    private final long mask;
    private final MessageHandlerEx readHandler;
    private final TimerHandler expireHandler;
    private final int readLimit;
    private final int expireLimit;
    private final IntFunction<MessageConsumer> supplyWriter;
    private final IntFunction<Target> newTarget;
    private final LongFunction<Affinity> resolveAffinity;

    private final Poller poller;
    private final IntFunction<Runnable> supplyWaker;
    private final EngineWorkerExts workerExts;
    private final BooleanSupplier streamsPending;
    private final boolean workerWakeup;

    private final DefaultBudgetCreditor creditor;
    private final Int2ObjectHashMap<DefaultBudgetDebitor> debitorsByIndex;
    private final BudgetHandleRegistry budgetHandles;

    private final Long2ObjectHashMap<Affinity> affinityByBindingId;

    private final DeadlineTimerWheel timerWheel;
    private final Long2ObjectHashMap<Runnable> tasksByTimerId;
    private final Long2ObjectHashMap<Future<?>> futuresById;
    private final EngineSignaler signaler;
    private final Long2ObjectHashMap<MessageConsumer> correlations;
    private final Long2ObjectHashMap<AgentRunner> exportersById;

    private final Deque<Runnable> taskQueue;
    private final List<Runnable> affinityListeners = new ArrayList<>();
    private final LongUnaryOperator affinityMask;
    private final Path configPath;
    private final Optional<Path> localConfigPath;
    private final AgentRunner runner;
    private final Function<Boolean, IdleStrategy> supplyIdleStrategy;
    private final int maxSelectMillis;
    private final EngineBoss boss;
    private final Consumer<Throwable> reporter;
    private final ErrorHandler errorHandler;
    private final List<AutoCloseable> contexts = new ArrayList<>();
    private final CountersLayout countersLayout;
    private final GaugesLayout gaugesLayout;
    private final HistogramsLayout histogramsLayout;
    private final EventWriter eventWriter;
    private final Int2ObjectHashMap<String> eventNames;
    private final Supplier<MessageReader> supplyEventReader;
    private final EventFormatterFactory eventFormatterFactory;
    private final LongSupplier usageMetric;
    private final LongConsumer rebalancedMetric;
    private final LongConsumer bufferPoolRefusalsMetric;
    private final LongConsumer bufferPoolOverflowsMetric;
    private final LongConsumer bufferPoolOverflowUsageMetric;
    private final boolean readonly;
    private final int maxIdleCount;

    private final RouterContext router;
    private final RouterConfig routerConfig;

    private long initialId;
    private long promiseId;
    private long traceId;
    private long budgetId;
    private long authorizedId;
    private long affinityId;

    private long lastReadStreamId;
    private int idleCount;
    private volatile Thread thread;

    private final CountDownLatch started = new CountDownLatch(1);

    private Map<String, ModelContext> modelsByType;
    private EngineRegistry registry;
    private BindingHandler streamFactory;

    public EngineWorker(
        EngineConfiguration config,
        ExecutorService executor,
        ErrorHandler errorHandler,
        LongUnaryOperator affinityMask,
        Collection<Binding> bindings,
        Collection<Exporter> exporters,
        Collection<Guard> guards,
        Collection<Vault> vaults,
        Collection<Catalog> catalogs,
        Collection<Embedding> embeddings,
        Collection<Classifier> classifiers,
        Collection<Model> models,
        Collection<MetricGroup> metricGroups,
        Collection<Store> stores,
        Collection<Limit> limits,
        Router router,
        byte nodeId,
        String instanceId,
        long startedAtMillis,
        RouterConfig routerConfig,
        Collector collector,
        Supplier<MessageReader> supplyEventReader,
        EventFormatterFactory eventFormatterFactory,
        int index,
        boolean readonly,
        Consumer<NamespaceConfig> process,
        EngineBoss boss,
        IntFunction<Runnable> supplyWaker,
        EngineWorkerExts workerExts)
    {
        this.localIndex = index;
        this.selfNodeId = nodeId;
        this.affinity = (((long) selfNodeId & 0xffL) << 24) | (index & 0x00ff_ffffL);
        this.instanceId = instanceId;
        this.startedAtMillis = startedAtMillis;
        this.config = config;
        this.clock = config.clock();
        this.configPath = Path.of(config.configURI());
        this.localConfigPath = Optional.ofNullable(config.localConfigURI()).map(Path::of);
        this.affinityMask = affinityMask;
        this.readonly = readonly;

        this.supplyIdleStrategy = usesBlockingSelect -> new BackoffIdleStrategy(
                config.maxSpins(),
                config.maxYields(),
                config.minParkNanos(),
                usesBlockingSelect
                    ? config.maxSelectMillis() != 0 ? config.maxParkNanosBeforeSelect() : config.maxParkNanos()
                    : config.maxParkNanos());
        this.maxSelectMillis = config.maxSelectMillis();
        this.workerWakeup = config.workerWakeup();
        this.maxIdleCount = config.maxIdleCount();
        this.boss = boss;

        this.countersLayout = new CountersLayout.Builder()
                .path(config.directory().resolve(String.format("metrics/counters%d", index)))
                .capacity(config.countersBufferCapacity())
                .readonly(readonly)
                .label("counters")
                .build();

        this.gaugesLayout = new GaugesLayout.Builder()
                .path(config.directory().resolve(String.format("metrics/gauges%d", index)))
                .capacity(config.countersBufferCapacity())
                .readonly(readonly)
                .label("gauges")
                .build();

        this.histogramsLayout = new HistogramsLayout.Builder()
                .path(config.directory().resolve(String.format("metrics/histograms%d", index)))
                .capacity(config.countersBufferCapacity())
                .readonly(readonly)
                .build();

        final StreamsLayout streamsLayout = new StreamsLayout.Builder()
                .path(config.directory().resolve(String.format("data%d", index)))
                .streamsCapacity(config.streamsBufferCapacity())
                .readonly(readonly)
                .build();

        final BufferPoolLayout bufferPoolLayout = new BufferPoolLayout.Builder()
                .path(config.directory().resolve(String.format("buffers%d", index)))
                .slotCapacity(config.bufferSlotCapacity())
                .slotCount(config.bufferPoolCapacity() / config.bufferSlotCapacity())
                .maxSpanCapacity(config.bufferSpanCapacity())
                .maxOverflowSpanCapacity(config.bufferSpanOverflowCapacity())
                .overflowCapacity(config.bufferPoolOverflowCapacity())
                .refusals(this::onBufferPoolRefusal)
                .overflows(this::onBufferPoolOverflow)
                .overflowUsage(this::onBufferPoolOverflowUsage)
                .readonly(readonly)
                .build();

        this.eventWriter = new EventWriter(
                config.directory().resolve(String.format("events%d", index)),
                config.eventsBufferCapacity(),
                readonly);

        this.eventNames = new Int2ObjectHashMap<>();

        this.agentName = config.workerName(index);
        this.streamsLayout = streamsLayout;
        this.bufferPoolLayout = bufferPoolLayout;
        this.runner = new AgentRunner(supplyIdleStrategy.apply(TRUE), errorHandler, null, this);

        this.resolveHost = config.hostResolver();
        this.timestamps = config.timestamps();
        this.readLimit = config.maximumMessagesPerRead();
        this.expireLimit = config.maximumExpirationsPerPoll();
        this.streamsBuffer = streamsLayout.streamsBuffer();
        this.writeBuffer = new UnsafeBufferEx(ByteBuffer.allocateDirect(config.bufferSlotCapacity() + 1024)).asNative();
        this.writeBuffers = new WriteBuffers(writeBuffer.capacity());
        this.streamSets = new Long2ObjectHashMap<>();
        this.streams = initDispatcher();
        this.throttles = initDispatcher();
        this.readHandler = this::handleRead;
        this.expireHandler = this::handleExpire;
        this.supplyWriter = this::supplyWriter;
        this.newTarget = this::newTarget;
        this.resolveAffinity = this::resolveAffinity;
        this.affinityByBindingId = new Long2ObjectHashMap<>();
        this.targetsByIndex = new Int2ObjectHashMap<>();
        this.writersByIndex = new Int2ObjectHashMap<>();

        this.timerWheel = new DeadlineTimerWheel(MILLISECONDS, clock.millis(),
            config.timerWheelTickMillis(), config.timerWheelTicks());
        this.tasksByTimerId = new Long2ObjectHashMap<>();
        this.futuresById = new Long2ObjectHashMap<>();
        this.signaler = new EngineSignaler(executor, Math.max(config.bufferSlotCapacity(), 512));

        final BufferPool bufferPool = bufferPoolLayout.bufferPool();

        final long initial = (((long) index) << SHIFT_SIZE) | ((selfNodeId & 0xffL) << NODE_SHIFT_SIZE);
        final long mask = initial | (-1L >>> RESERVED_SIZE);

        this.mask = mask;
        this.bufferPool = bufferPool;
        this.initialId = initial;
        this.promiseId = initial;
        this.traceId = initial;
        this.budgetId = initial;
        this.authorizedId = initial;
        this.affinityId = initial;

        final BudgetsLayout budgetsLayout = new BudgetsLayout.Builder()
                .path(config.directory().resolve(String.format("budgets%d", index)))
                .capacity(config.budgetsBufferCapacity())
                .owner(true)
                .build();

        this.creditor = new DefaultBudgetCreditor(index, budgetsLayout, this::doSystemFlush, this::supplyBudgetId,
            signaler::executeTaskAt, config.childCleanupLingerMillis(), clock);
        this.debitorsByIndex = new Int2ObjectHashMap<DefaultBudgetDebitor>();
        this.budgetHandles = new BudgetHandleRegistry();

        this.routerConfig = routerConfig;
        EngineRouteable routeable = new EngineRouteable(config, this::newStream,
            this::attachComposite, this::detachComposite, this::supplyStore, this::signalAffinityChanged);
        this.router = router.supply(routeable);
        this.streamFactory = this.router.streamFactory();

        this.bindings = bindings;
        this.exporters = exporters;
        this.guards = guards;
        this.vaults = vaults;
        this.catalogs = catalogs;
        this.embeddings = embeddings;
        this.classifiers = classifiers;
        this.models = models;
        this.metricGroups = metricGroups;
        this.stores = stores;
        this.limits = limits;
        this.collector = collector;
        this.process = process;

        this.taskQueue = new ConcurrentLinkedDeque<>();
        this.correlations = new Long2ObjectHashMap<>();
        this.reporter = config.errorReporter();
        this.errorHandler = errorHandler;
        this.exportersById = new Long2ObjectHashMap<>();
        this.supplyEventReader = supplyEventReader;
        this.eventFormatterFactory = eventFormatterFactory;

        Map<String, MetricGroup> metricGroupsByName = new Object2ObjectHashMap<>();
        for (MetricGroup metricGroup : metricGroups)
        {
            metricGroupsByName.put(metricGroup.name(), metricGroup);
        }
        this.metricGroupsByName = metricGroupsByName;
        this.usageMetric = supplyGauge(NO_NAMESPACED_ID, router.supplyLabelId(EngineWorkersUsageMetric.NAME), 0);
        final int listenersBoundMetricId = router.supplyLabelId(EngineWorkersListenersBoundMetric.NAME);
        final int listenersUnboundMetricId = router.supplyLabelId(EngineWorkersListenersUnboundMetric.NAME);
        this.poller = new Poller(
            supplyMetricWriter(COUNTER, NO_NAMESPACED_ID, listenersBoundMetricId, 0, null),
            supplyMetricWriter(COUNTER, NO_NAMESPACED_ID, listenersUnboundMetricId, 0, null));
        this.supplyWaker = supplyWaker;
        this.workerExts = workerExts;
        this.streamsPending = () -> streamsBuffer.consumerPosition() != streamsBuffer.producerPosition();
        this.rebalancedMetric = supplyMetricWriter(COUNTER, NO_NAMESPACED_ID,
            router.supplyLabelId(EngineWorkersUsageRebalancedMetric.NAME), 0, null);
        this.bufferPoolRefusalsMetric = supplyMetricWriter(COUNTER, NO_NAMESPACED_ID,
            router.supplyLabelId(EngineBufferPoolRefusalsMetric.NAME), 0, null);
        this.bufferPoolOverflowsMetric = supplyMetricWriter(COUNTER, NO_NAMESPACED_ID,
            router.supplyLabelId(EngineBufferPoolOverflowsMetric.NAME), 0, null);
        this.bufferPoolOverflowUsageMetric = supplyMetricWriter(GAUGE, NO_NAMESPACED_ID,
            router.supplyLabelId(EngineBufferPoolOverflowUsageMetric.NAME), 0, null);
    }

    private void onBufferPoolRefusal(
        long count)
    {
        bufferPoolRefusalsMetric.accept(count);
    }

    private void onBufferPoolOverflow(
        long count)
    {
        bufferPoolOverflowsMetric.accept(count);
    }

    private void onBufferPoolOverflowUsage(
        long usage)
    {
        bufferPoolOverflowUsageMetric.accept(usage);
    }

    public static int indexOfId(
        long indexedId)
    {
        return (int) (indexedId >> SHIFT_SIZE);
    }

    public static int nodeOfId(
        long indexedId)
    {
        return (int) ((indexedId >>> NODE_SHIFT_SIZE) & 0xffL);
    }

    @Override
    public int index()
    {
        return localIndex;
    }

    @Override
    public long affinity()
    {
        return affinity;
    }

    @Override
    public int indexOf(
        long id)
    {
        return indexOfId(id);
    }

    @Override
    public Signaler signaler()
    {
        return signaler;
    }

    @Override
    public String supplyNamespace(
        long namespacedId)
    {
        return router.supplyLabel(NamespacedId.namespaceId(namespacedId));
    }

    @Override
    public String supplyLocalName(
        long namespacedId)
    {
        return router.supplyLabel(NamespacedId.localId(namespacedId));
    }

    @Override
    public String supplyQName(
        long namespacedId)
    {
        return String.format("%s:%s", router.supplyLabel(NamespacedId.namespaceId(namespacedId)),
            router.supplyLabel(NamespacedId.localId(namespacedId)));
    }

    @Override
    public int supplyEventId(
        String name)
    {
        return router.supplyLabelId(name);
    }

    @Override
    public String supplyEventName(
            int eventId)
    {
        return eventNames.computeIfAbsent(eventId, this::computeEventName);
    }

    @Override
    public int supplyTypeId(
        String name)
    {
        return router.supplyLabelId(name);
    }

    @Override
    public long supplyInitialId(
        long bindingId)
    {
        final int remoteIndex = resolveRemoteIndex(bindingId);

        initialId += 2L;
        initialId &= mask;

        return (((long)remoteIndex << 48) & 0x00ff_0000_0000_0000L) |
               (initialId & 0xff00_0000_7fff_ffffL) | 0x0000_0000_0000_0001L;
    }

    @Override
    public long supplyInitialId(
        long routedId,
        long affinityId)
    {
        final int remoteIndex = resolveRemoteIndex(routedId, affinityId);

        initialId += 2L;
        initialId &= mask;

        return (((long)remoteIndex << 48) & 0x00ff_0000_0000_0000L) |
               (initialId & 0xff00_0000_7fff_ffffL) | 0x0000_0000_0000_0001L;
    }

    @Override
    public long[] resolveAffinityIds(
        AffinityScope scope)
    {
        final long[] local = new long[config.workers()];
        for (int index = 0; index < local.length; index++)
        {
            local[index] = (((long) selfNodeId & 0xffL) << 24) | index;
        }

        return scope == AffinityScope.LOCAL ? local : router.resolveAffinityIds(local);
    }

    @Override
    public void addAffinityListener(
        Runnable listener)
    {
        affinityListeners.add(listener);
    }

    @Override
    public void removeAffinityListener(
        Runnable listener)
    {
        affinityListeners.remove(listener);
    }

    @Override
    public long resolveAffinityId(
        long keyHash,
        AffinityScope scope)
    {
        final long affinityId = (((long) selfNodeId & 0xffL) << 24) | Math.floorMod(keyHash, (long) config.workers());

        return scope == AffinityScope.LOCAL ? affinityId : router.resolveAffinityId(keyHash, affinityId);
    }

    @Override
    public long resolveRoutedId(
        long routedId,
        long affinity)
    {
        return router.resolveRoutedId(routedId, affinity);
    }

    @Override
    public long supplyReplyId(
        long initialId)
    {
        assert isInitial(initialId);
        return initialId & 0xffff_ffff_ffff_fffeL;
    }

    @Override
    public long supplyPromiseId(
        long carrierId)
    {
        promiseId += 2L;
        promiseId &= mask;

        return carrierId & 0xffff_0000_0000_0000L | 0x0000_0000_8000_0000L |
                promiseId & 0x0000_0000_7fff_ffffL | 0x0000_0000_0000_0001L;
    }

    @Override
    public long supplyAuthorizedId()
    {
        authorizedId++;
        authorizedId &= mask;
        return authorizedId;
    }

    @Override
    public long supplyAffinityId()
    {
        affinityId++;
        affinityId &= mask;
        return affinityId;
    }

    @Override
    public long supplyBudgetId()
    {
        budgetId++;
        budgetId &= mask;
        return budgetId;
    }

    @Override
    public long supplyTraceId()
    {
        traceId++;
        traceId &= mask;
        return traceId;
    }

    @Override
    public void report(
        Throwable ex)
    {
        reporter.accept(ex);
    }

    @Override
    public void detachSender(
        long streamId)
    {
        throttles[throttleIndex(streamId)].remove(instanceId(streamId));
        budgetHandles.release(streamId);
    }

    @Override
    public void detachStreams(
        long bindingId)
    {
        LongHashSet streamIdSet = streamSets.remove(bindingId);
        if (streamIdSet != null)
        {
            streamIdSet.forEach(streamId ->
                {
                    MessageConsumer handler = streams[streamIndex(streamId)].remove(instanceId(streamId));
                    budgetHandles.release(streamId);
                    budgetHandles.release(supplyReplyId(streamId));
                    if (handler != null)
                    {
                        doSyntheticAbort(streamId, handler);
                        doSyntheticReset(streamId, supplyWriter(streamIndex(streamId)));
                    }
                }
            );
        }
    }

    @Override
    @Deprecated
    public BudgetCreditor creditor()
    {
        return creditor;
    }

    @Override
    @Deprecated
    public BudgetDebitor supplyDebitor(
        long budgetId)
    {
        final int ownerIndex = ownerIndex(budgetId);
        return debitorsByIndex.computeIfAbsent(ownerIndex, this::newBudgetDebitor);
    }

    @Override
    public BudgetDebit supplyDebit(
        long streamId,
        long sharedStreamId,
        BudgetFlusher onResume)
    {
        if (sharedStreamId == NO_BUDGET_ID)
        {
            throw new UnsupportedOperationException("unshared per-stream window debit lands in T2");
        }
        final DefaultBudgetDebitor debitor = debitorsByIndex.computeIfAbsent(ownerIndex(sharedStreamId), this::newBudgetDebitor);
        final FacadeBudgetDebit debit = new FacadeBudgetDebit(debitor, sharedStreamId, streamId, onResume);
        budgetHandles.register(streamId, debit);
        return debit;
    }

    @Override
    public BudgetCredit supplyCredit(
        long streamId,
        long sharedStreamId)
    {
        if (sharedStreamId == NO_BUDGET_ID)
        {
            throw new UnsupportedOperationException("unshared per-stream window credit lands in T2");
        }
        final FacadeBudgetCredit credit = new FacadeBudgetCredit(creditor, sharedStreamId);
        budgetHandles.register(streamId, credit);
        return credit;
    }

    @Override
    public MutableDirectBufferEx writeBuffer()
    {
        return writeBuffer;
    }

    @Override
    public MutableDirectBufferEx writeBuffer(
        String name)
    {
        return writeBuffers.supply(name);
    }

    @Override
    public BufferPool bufferPool()
    {
        return bufferPool;
    }

    @Override
    public LongSupplier supplyCounter(
        long bindingId,
        int metricId,
        int attributesId)
    {
        return countersLayout.supplyReader(bindingId, metricId, attributesId);
    }

    @Override
    public LongSupplier supplyGauge(
        long bindingId,
        int metricId,
        int attributesId)
    {
        return gaugesLayout.supplyReader(bindingId, metricId, attributesId);
    }

    @Override
    public LongSupplier[] supplyHistogram(
        long bindingId,
        int metricId,
        int attributesId)
    {
        return histogramsLayout.supplyReaders(bindingId, metricId, attributesId);
    }

    public long[][] counterIds()
    {
        return countersLayout.getIds();
    }

    public long[][] gaugeIds()
    {
        return gaugesLayout.getIds();
    }

    public long[][] histogramIds()
    {
        return histogramsLayout.getIds();
    }

    @Override
    public MessageConsumer droppedFrameHandler()
    {
        return this::handleDroppedReadFrame;
    }

    @Override
    public int supplyClientIndex(
        long streamId)
    {
        return clientIndex(streamId);
    }

    @Override
    public InetAddress[] resolveHost(
        String host)
    {
        return resolveHost.apply(host);
    }

    @Override
    public PollerKey supplyPollerKey(
        SelectableChannel channel)
    {
        return poller.register(channel);
    }

    @Override
    public long supplyBindingId(
        NamespaceConfig namespace,
        BindingConfig binding)
    {
        final int namespaceId = router.supplyLabelId(namespace.name);
        final int bindingId = router.supplyLabelId(binding.name);
        return NamespacedId.id(namespaceId, bindingId);
    }

    @Override
    public BindingHandler streamFactory()
    {
        return streamFactory;
    }

    @Override
    public GuardHandler supplyGuard(
        long guardId)
    {
        GuardRegistry guard = registry.resolveGuard(guardId);
        return guard != null ? guard.handler() : null;
    }

    @Override
    public StoreHandler supplyStore(
        long storeId)
    {
        StoreRegistry store = registry.resolveStore(storeId);
        return store != null ? store.handler() : null;
    }

    @Override
    public RouteLimiter supplyLimiter(
        long bindingId,
        RouteConfig route)
    {
        RouteLimiter limiter = null;

        if (!route.limited.isEmpty())
        {
            final LimitTelemetry[] telemetry = route.limited.stream()
                .map(limited -> supplyLimitTelemetry(bindingId, route.guardId, limited))
                .toArray(LimitTelemetry[]::new);
            limiter = new EngineRouteLimiter(this::supplyLimit, bindingId, route, telemetry);
        }

        return limiter;
    }

    // null when the limit reports no metrics
    private LimitTelemetry supplyLimitTelemetry(
        long bindingId,
        long guardId,
        LimitedConfig limited)
    {
        final LimitRegistry limit = registry.resolveLimit(limited.id);
        final BindingRegistry binding = registry.resolveBinding(bindingId);

        LimitTelemetry telemetry = null;
        if (limit != null && binding != null &&
            limit.config().metricIds != null && limit.config().metricIds.length != 0)
        {
            final LimitConfig config = limit.config();
            final TelemetryRefConfig bindingRef = binding.config().telemetryRef;
            final KindConfig kind = binding.config().kind;
            final String measure = limited.costs.isEmpty()
                ? LimitCostConfig.MEASURE_COUNT
                : limited.costs.stream().map(c -> c.measure).distinct().collect(Collectors.joining("+"));

            telemetry = new LimitTelemetry(
                config.name,
                measure,
                bindingRef != null ? bindingRef.attributes : null,
                config.telemetryRef.attributes,
                config.resolveId,
                this::supplyGuard,
                guardId,
                supplyLimitRecorder(config, LimitMetric.UNITS, bindingId, kind),
                supplyLimitRecorder(config, LimitMetric.OPERATIONS, bindingId, kind),
                supplyLimitRecorder(config, LimitMetric.BYTES, bindingId, kind),
                supplyLimitRecorder(config, LimitMetric.REFUSED, bindingId, kind));
        }

        return telemetry;
    }

    private LimitTelemetry.Recorder supplyLimitRecorder(
        LimitConfig limit,
        LimitMetric metric,
        long bindingId,
        KindConfig kind)
    {
        final int metricId = router.supplyLabelId(metric.name());
        final boolean selected = Arrays.stream(limit.metricIds).anyMatch(id -> NamespacedId.localId(id) == metricId);
        final Int2ObjectHashMap<LongConsumer> writers = new Int2ObjectHashMap<>();

        return selected
            ? (dimensions, value) -> writers
                .computeIfAbsent(router.supplyLabelId(dimensions),
                    attributesId -> supplyLimitWriter(metric, bindingId, metricId, attributesId, kind))
                .accept(value)
            : null;
    }

    // one series per counter value can outgrow the buffer, which must not end the worker
    private LongConsumer supplyLimitWriter(
        LimitMetric metric,
        long bindingId,
        int metricId,
        int attributesId,
        KindConfig kind)
    {
        LongConsumer writer;
        try
        {
            writer = supplyMetricWriter(metric.kind(), bindingId, metricId, attributesId, kind);
        }
        catch (IndexOutOfBoundsException ex)
        {
            if (!limitSeriesDropped)
            {
                limitSeriesDropped = true;
                System.out.println("Metrics buffer is full, further limit series are not recorded");
            }
            writer = value ->
            {
            };
        }
        return writer;
    }

    private LimitHandler supplyLimit(
        long limitId)
    {
        LimitRegistry limit = registry.resolveLimit(limitId);
        return limit != null ? limit.handler() : null;
    }

    @Override
    public VaultHandler supplyVault(
        long vaultId)
    {
        VaultRegistry vault = registry.resolveVault(vaultId);
        return vault != null ? vault.handler() : null;
    }

    @Override
    public CatalogHandler supplyCatalog(
        long catalogId)
    {
        CatalogRegistry catalog = registry.resolveCatalog(catalogId);
        return catalog != null ? catalog.handler() : null;
    }

    @Override
    public EmbeddingHandler supplyEmbedding(
        long embeddingId)
    {
        EmbeddingRegistry embedding = registry.resolveEmbedding(embeddingId);
        return embedding != null ? embedding.handler() : null;
    }

    @Override
    public ClassifierHandler supplyClassifier(
        long classifierId)
    {
        ClassifierRegistry classifier = registry.resolveClassifier(classifierId);
        return classifier != null ? classifier.handler() : null;
    }

    @Override
    public ModelHandler supplyModel(
        ModelConfig config)
    {
        ModelContext model = modelsByType.get(config.model);
        return model != null ? model.supplyHandler(config) : null;
    }

    @Override
    public LongConsumer supplyUtilizationMetric()
    {
        final int metricId = router.supplyLabelId(EngineWorkersUsageMetric.NAME);

        return supplyMetricWriter(GAUGE, NO_NAMESPACED_ID, metricId, 0, null);
    }

    @Override
    public LongConsumer supplyRebalancedMetric()
    {
        return rebalancedMetric;
    }

    @Override
    public Path resolvePath(
        String location)
    {
        return location.indexOf(':') == -1
            ? configPath.resolveSibling(location)
            : Path.of(configPath.toUri().resolve(location));
    }

    @Override
    public Path resolveLocalPath(
        String location)
    {
        return localConfigPath.map(location.indexOf(':') == -1
            ? p -> p.resolveSibling(location)
            : p -> Path.of(p.toUri().resolve(location))).orElse(null);
    }

    @Override
    public String roleName()
    {
        return agentName;
    }

    @Override
    public void attachComposite(
        NamespaceConfig composite)
    {
        assert thread == Thread.currentThread();

        registry.process(composite);
        registry.attachNow(composite);
        writeBindingTypes(registry);

        if (localIndex == 0 &&
            config.verboseComposites())
        {
            EngineConfigWriter writer = new EngineConfigWriter();
            System.out.println(writer.write(composite));
        }

        if (localIndex == 0)
        {
            boss.attachNow(composite);
        }
    }

    @Override
    public void detachComposite(
        NamespaceConfig composite)
    {
        assert thread == Thread.currentThread();

        registry.detachNow(composite);
        writeBindingTypes(registry);

        if (localIndex == 0)
        {
            boss.detachNow(composite);
        }
    }

    public void doStart()
    {
        thread = startOnThread(runner, Thread::new);

        try
        {
            started.await();
        }
        catch (InterruptedException ex)
        {
            Thread.currentThread().interrupt();
            rethrowUnchecked(ex);
        }
    }

    public void doClose()
    {
        Thread closing = thread;
        try
        {
            Consumer<Thread> timeout = t -> rethrowUnchecked(new IllegalStateException("close timeout"));
            runner.close((int) SECONDS.toMillis(5L), timeout);
        }
        finally
        {
            awaitTermination(closing);

            targetsByIndex.forEach((k, v) -> quietClose(v));
            quietClose(streamsLayout);
            quietClose(bufferPoolLayout);
            debitorsByIndex.forEach((k, v) -> quietClose(v));
            quietClose(creditor);
            quietClose(eventWriter);
            thread = null;
        }
    }

    private static void awaitTermination(
        Thread thread)
    {
        while (thread != null && thread.isAlive())
        {
            try
            {
                thread.join(SECONDS.toMillis(5L));
            }
            catch (InterruptedException ex)
            {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    @Override
    public int doWork()
    {
        int workDone = 0;

        try
        {
            workDone += poller.doWork();

            if (timerWheel.timerCount() != 0L)
            {
                final long now = clock.millis();
                int expiredMax = expireLimit;
                while (timerWheel.currentTickTime() <= now && expiredMax > 0)
                {
                    final int expired = timerWheel.poll(now, expireHandler, expiredMax);

                    workDone += expired;
                    expiredMax -= expired;
                }
            }

            workDone += streamsBuffer.readEx(readHandler, readLimit);

            if (workDone == 0 &&
                maxSelectMillis != 0 &&
                idleCount++ >= maxIdleCount)
            {
                idleCount = 0;
                if (workerWakeup)
                {
                    poller.doWork(maxSelectMillis, streamsPending);
                }
                else
                {
                    poller.doWork(maxSelectMillis);
                }
            }
        }
        catch (Throwable ex)
        {
            ex.addSuppressed(new Exception(String.format("[%s]\t[0x%016x] %s",
                                                         agentName, lastReadStreamId, streamsLayout)));
            throw new AgentTerminationException(ex);
        }

        return workDone;
    }

    @Override
    public void onStart()
    {
        try
        {
            workerExts.onStart(this);
            doInit();
        }
        finally
        {
            started.countDown();
        }
    }

    private void doInit()
    {
        Map<String, BindingContext> bindingsByType = bindings.stream()
            .collect(toMap(Binding::name, b -> b.supply(this), (a, b) -> a, LinkedHashMap::new));

        Map<String, ExporterContext> exportersByType = exporters.stream()
            .collect(toMap(Exporter::name, e -> e.supply(this), (a, b) -> a, LinkedHashMap::new));

        Map<String, GuardContext> guardsByType = new LinkedHashMap<>();
        for (Guard guard : guards)
        {
            String type = guard.name();
            Set<String> aliases = guard.aliases();

            GuardContext context = guard.supply(this);

            guardsByType.put(type, context);
            for (String alias : aliases)
            {
                guardsByType.put(alias, context);
            }
        }

        Map<String, VaultContext> vaultsByType = new LinkedHashMap<>();
        for (Vault vault : vaults)
        {
            String type = vault.name();
            Set<String> aliases = vault.aliases();

            VaultContext context = vault.supply(this);

            vaultsByType.put(type, context);
            for (String alias : aliases)
            {
                vaultsByType.put(alias, context);
            }
        }

        Map<String, CatalogContext> catalogsByType = new LinkedHashMap<>();
        for (Catalog catalog : catalogs)
        {
            String type = catalog.name();
            Set<String> aliases = catalog.aliases();

            CatalogContext context = catalog.supply(this);

            catalogsByType.put(type, context);
            for (String alias : aliases)
            {
                catalogsByType.put(alias, context);
            }
        }

        Map<String, EmbeddingContext> embeddingsByType = new LinkedHashMap<>();
        for (Embedding embedding : embeddings)
        {
            String type = embedding.name();
            Set<String> aliases = embedding.aliases();

            EmbeddingContext context = embedding.supply(this);

            embeddingsByType.put(type, context);
            for (String alias : aliases)
            {
                embeddingsByType.put(alias, context);
            }
        }

        Map<String, ClassifierContext> classifiersByType = new LinkedHashMap<>();
        for (Classifier classifier : classifiers)
        {
            String type = classifier.name();
            Set<String> aliases = classifier.aliases();

            ClassifierContext context = classifier.supply(this);

            classifiersByType.put(type, context);
            for (String alias : aliases)
            {
                classifiersByType.put(alias, context);
            }
        }

        Map<String, StoreContext> storesByType = stores.stream()
            .collect(toMap(Store::name, s -> s.supply(this), (a, b) -> a, LinkedHashMap::new));

        Map<String, LimitContext> limitsByType = limits.stream()
            .collect(toMap(Limit::name, l -> l.supply(this), (a, b) -> a, LinkedHashMap::new));

        this.modelsByType = models.stream()
            .collect(toMap(Model::name, m -> m.supply(this), (a, b) -> a, LinkedHashMap::new));

        Map<String, MetricContext> metricsByName = new LinkedHashMap<>();
        for (MetricGroup metricGroup : metricGroups)
        {
            for (String metricName : metricGroup.metricNames())
            {
                Metric metric = metricGroup.supply(metricName);
                metricsByName.put(metricName, metric.supply(this));
            }
        }

        closeOnClose(bindingsByType.values());
        closeOnClose(exportersByType.values());
        closeOnClose(guardsByType.values());
        closeOnClose(vaultsByType.values());
        closeOnClose(catalogsByType.values());
        closeOnClose(embeddingsByType.values());
        closeOnClose(classifiersByType.values());
        closeOnClose(storesByType.values());
        closeOnClose(limitsByType.values());
        closeOnClose(modelsByType.values());
        closeOnClose(metricsByName.values());

        this.registry = new EngineRegistry(
                bindingsByType::get, guardsByType::get, vaultsByType::get, catalogsByType::get, embeddingsByType::get,
                classifiersByType::get,
                metricsByName::get, exportersByType::get, storesByType::get,
                limitsByType::get, router::supplyLabelId, this::onExporterAttached,
                this::onExporterDetached, this::supplyMetricWriter, this::detachStreams, collector, process);

        if (!readonly)
        {
            int workersMetricId = router.supplyLabelId(EngineWorkersCountMetric.NAME);
            LongConsumer recordCount = supplyMetricWriter(GAUGE, NO_NAMESPACED_ID, workersMetricId, 0, null);

            int capacityMetricId = router.supplyLabelId(EngineWorkersCapacityMetric.NAME);
            LongConsumer recordCapacity = supplyGaugeWriter(capacityMetricId);

            int utilizationMetricId = router.supplyLabelId(EngineWorkersUsageMetric.NAME);
            LongConsumer recordUtilization = supplyGaugeWriter(utilizationMetricId);

            recordCount.accept(1);
            recordCapacity.accept(ENGINE_WORKER_CAPACITY_LIMIT.getAsInt(config));
            recordUtilization.accept(0);
        }
    }

    public void wakeup()
    {
        poller.wakeup();
    }

    @Override
    public void onClose()
    {
        try
        {
            closeWorker();
        }
        finally
        {
            workerExts.onClose(this);
        }
    }

    private void closeWorker()
    {
        if (config.detachOnClose())
        {
            registry.detachAll();
        }

        router.detach(routerConfig.id);

        poller.onClose();

        budgetHandles.releaseAll();

        int acquiredBuffers = 0;
        int acquiredCreditors = 0;
        long acquiredDebitors = 0L;

        if (config.syntheticAbort())
        {
            final Int2ObjectHashMap<MessageConsumer> handlers = new Int2ObjectHashMap<>();
            for (int senderIndex = 0; senderIndex < streams.length; senderIndex++)
            {
                handlers.clear();
                streams[senderIndex].forEach(handlers::put);

                final int senderIndex0 = senderIndex;
                handlers.forEach((id, handler) -> doSyntheticAbort(streamId(localIndex, senderIndex0, id), handler));
            }

            final Long2ObjectHashMap<MessageConsumer> pending = new Long2ObjectHashMap<>();
            pending.putAll(correlations);
            correlations.clear();
            pending.forEach(this::doSyntheticAbort);
        }

        closeContexts();

        if (config.syntheticAbort())
        {
            acquiredBuffers = bufferPool.acquiredSlots();
            acquiredCreditors = creditor.acquired();
            acquiredDebitors = debitorsByIndex.values()
                                              .stream()
                                              .mapToInt(DefaultBudgetDebitor::acquired)
                                              .sum();
        }

        targetsByIndex.forEach((k, v) -> v.detach());

        if (acquiredBuffers != 0 || acquiredCreditors != 0 || acquiredDebitors != 0L)
        {
            throw new IllegalStateException(
                    String.format("Some resources not released: %d buffers, %d creditors, %d debitors",
                                  acquiredBuffers, acquiredCreditors, acquiredDebitors));
        }

        if (!readonly)
        {
            long usage = usageMetric.getAsLong();
            if (usage != 0L)
            {
                throw new IllegalStateException("Engine worker usage is non-zero: %d".formatted(usage));
            }
        }
    }

    private void closeOnClose(
        Collection<? extends AutoCloseable> supplied)
    {
        final Set<AutoCloseable> distinct = Collections.newSetFromMap(new IdentityHashMap<>());
        supplied.stream()
            .filter(Objects::nonNull)
            .forEach(distinct::add);
        contexts.addAll(distinct);
    }

    private void closeContexts()
    {
        for (AutoCloseable context : contexts)
        {
            try
            {
                context.close();
            }
            catch (Exception ex)
            {
                errorHandler.onError(ex);
            }
        }

        contexts.clear();
    }

    public void drain()
    {
        // streams still waiting to be accepted are refused, so that the buffer can empty
        this.draining = true;

        final long closeAt = System.nanoTime();
        while (streamsBuffer.consumerPosition() < streamsBuffer.producerPosition())
        {
            ThreadHints.onSpinWait();

            if (System.nanoTime() - closeAt >= Duration.ofSeconds(30).toNanos())
            {
                break;
            }
        }
    }

    @Override
    public String toString()
    {
        return agentName;
    }

    public CompletableFuture<Void> attach(
        NamespaceConfig namespace)
    {
        assert thread != Thread.currentThread();

        NamespaceTask attachTask = registry.attach(namespace);
        dispatch(attachTask);

        if (localIndex == 0)
        {
            attachTask.future().join();
            writeBindingTypes(registry);
        }

        return attachTask.future();
    }

    public CompletableFuture<Void> detach(
        NamespaceConfig namespace)
    {
        assert thread != Thread.currentThread();

        NamespaceTask detachTask = registry.detach(namespace);
        dispatch(detachTask);

        if (localIndex == 0)
        {
            detachTask.future().join();
            writeBindingTypes(registry);
        }
        return detachTask.future();
    }

    public CompletableFuture<Void> attachRouter(
        RouterConfig config)
    {
        assert thread != Thread.currentThread();

        CompletableFuture<Void> future = new CompletableFuture<>();
        dispatch(() ->
        {
            try
            {
                router.attach(config);
                future.complete(null);
            }
            catch (Throwable ex)
            {
                future.completeExceptionally(ex);
            }
        });

        return future;
    }

    public AgentRunner runner()
    {
        return runner;
    }

    @Override
    public void onExporterAttached(
        long exporterId)
    {
        if (localIndex == 0)
        {
            ExporterRegistry exporter = registry.resolveExporter(exporterId);
            ExporterHandler handler = exporter.handler();
            ExporterAgent agent = new ExporterAgent(config.exporterName(exporterId), handler, errorHandler);
            AgentRunner runner = new AgentRunner(supplyIdleStrategy.apply(FALSE), errorHandler, null, agent);
            AgentRunner.startOnThread(runner);
            exportersById.put(exporterId, runner);
        }
    }

    @Override
    public void onExporterDetached(
        long exporterId)
    {
        if (localIndex == 0)
        {
            AgentRunner runner = exportersById.remove(exporterId);
            if (runner != null)
            {
                runner.close();
            }
        }
    }

    @Override
    public Metric resolveMetric(
        String metricName)
    {
        String metricGroupName = metricName.split("\\.")[0];
        return metricGroupsByName.get(metricGroupName).supply(metricName);
    }

    public LongConsumer supplyGaugeWriter(
        int metricId)
    {
        return gaugesLayout.supplyWriter(NO_NAMESPACED_ID, metricId, 0);
    }

    // required for testing
    public LongConsumer supplyCounterWriter(
        long bindingId,
        int metricId,
        int attributesId)
    {
        return countersLayout.supplyWriter(bindingId, metricId, attributesId);
    }

    // required for testing
    public LongConsumer supplyGaugeWriter(
        long bindingId,
        int metricId,
        int attributesId)
    {
        return gaugesLayout.supplyWriter(bindingId, metricId, attributesId);
    }

    // required for testing
    public LongConsumer supplyHistogramWriter(
        long bindingId,
        int metricId,
        int attributesId)
    {
        return histogramsLayout.supplyWriter(bindingId, metricId, attributesId);
    }

    @Override
    public MessageConsumer supplyEventWriter()
    {
        return this.eventWriter::writeEvent;
    }

    @Override
    public Clock clock()
    {
        return clock;
    }

    @Override
    public String engineInstanceId()
    {
        return instanceId;
    }

    @Override
    public long startedAtMillis()
    {
        return startedAtMillis;
    }

    private void signalAffinityChanged()
    {
        signaler.signalNow(0L, 0L, 0L, 0L, SIGNAL_AFFINITY_CHANGED, 0);
    }

    @Override
    public void dispatch(
        Runnable task)
    {
        taskQueue.offer(task);
        signaler.signalNow(0L, 0L, 0L, supplyTraceId(), SIGNAL_TASK_QUEUED, 0);
    }

    private void writeBindingTypes(
        EngineRegistry engine)
    {
        // assumes all composite bindings are attached on worker 0
        if (localIndex == 0)
        {
            try (BindingsLayout layout = BindingsLayout.builder()
                    .path(config.directory().resolve("bindings"))
                    .build())
            {
                for (NamespaceRegistry namespace : engine.namespaces())
                {
                    for (BindingRegistry registry : namespace.bindings())
                    {
                        BindingConfig binding = registry.config();

                        layout.writeBindingInfo(binding);
                    }
                }
            }
            catch (Exception ex)
            {
                LangUtil.rethrowUnchecked(ex);
            }
        }
    }

    private void onSystemMessage(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length)
    {
        switch (msgTypeId)
        {
        case FlushFW.TYPE_ID:
            final FlushFW flush = flushRO.wrap(buffer, index, index + length);
            onSystemFlush(flush);
            break;
        case WindowFW.TYPE_ID:
            final WindowFW window = windowRO.wrap(buffer, index, index + length);
            onSystemWindow(window);
            break;
        case SignalFW.TYPE_ID:
            final SignalFW signal = signalRO.wrap(buffer, index, index + length);
            onSystemSignal(signal);
            break;
        }
    }

    private void onSystemFlush(
        FlushFW flush)
    {
        final long traceId = flush.traceId();
        final long budgetId = flush.budgetId();

        final int ownerIndex = ownerIndex(budgetId);
        final DefaultBudgetDebitor debitor = debitorsByIndex.get(ownerIndex);

        if (EngineConfiguration.DEBUG_BUDGETS)
        {
            System.out.format("[%d] [0x%016x] [0x%016x] FLUSH %08x %s\n",
                    System.nanoTime(), traceId, budgetId, ownerIndex, debitor);
        }

        if (debitor != null)
        {
            debitor.flush(traceId, budgetId);
        }
    }

    private void onSystemWindow(
        WindowFW window)
    {
        final long traceId = window.traceId();
        final long budgetId = window.budgetId();
        final int reserved = window.maximum();

        creditor.creditById(traceId, budgetId, reserved);

        long parentBudgetId = creditor.parentBudgetId(budgetId);
        if (parentBudgetId != NO_BUDGET_ID)
        {
            doSystemWindowIfNecessary(traceId, parentBudgetId, reserved);
        }
    }

    private void onSystemSignal(
        SignalFW signal)
    {
        final int signalId = signal.signalId();

        switch (signalId)
        {
        case SIGNAL_TASK_QUEUED:
            final Runnable task = taskQueue.poll();
            if (task != null)
            {
                task.run();
            }
            break;
        case SIGNAL_AFFINITY_CHANGED:
            new ArrayList<>(affinityListeners).forEach(Runnable::run);
            break;
        }
    }

    private void doSystemFlush(
        long traceId,
        long budgetId,
        long watchers)
    {
        for (int watcherIndex = 0; watcherIndex < Long.SIZE; watcherIndex++)
        {
            if ((watchers & (1L << watcherIndex)) != 0L)
            {
                if (EngineConfiguration.DEBUG_BUDGETS)
                {
                    System.out.format("[%d] [0x%016x] [0x%016x] flush %d\n",
                            System.nanoTime(), traceId, budgetId, watcherIndex);
                }

                final MessageConsumer writer = supplyWriter(watcherIndex);
                final FlushFW flush = flushRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                        .originId(0L)
                        .routedId(0L)
                        .streamId(0L)
                        .sequence(0L)
                        .acknowledge(0L)
                        .state(0)
                        .maximum(0)
                        .traceId(traceId)
                        .budgetId(budgetId)
                        .reserved(0)
                        .build();

                writer.accept(flush.typeId(), flush.buffer(), flush.offset(), flush.sizeof());
            }
        }
    }

    private void doSystemWindow(
        long traceId,
        long budgetId,
        int reserved)
    {
        if (EngineConfiguration.DEBUG_BUDGETS)
        {
            System.out.format("[%d] [0x%016x] [0x%016x] doSystemWindow credit=%d \n",
                System.nanoTime(), traceId, budgetId, reserved);
        }

        final int targetIndex = ownerIndex(budgetId);
        final MessageConsumer writer = supplyWriter(targetIndex);
        final WindowFW window = windowRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(0L)
            .routedId(0L)
            .streamId(0L)
            .sequence(0L)
            .acknowledge(0L)
            .state(0)
            .maximum(reserved)
            .traceId(traceId)
            .budgetId(budgetId)
            .padding(0)
            .build();
        writer.accept(window.typeId(), window.buffer(), window.offset(), window.sizeof());
    }

    private boolean handleExpire(
        TimeUnit timeUnit,
        long now,
        long timerId)
    {
        final Runnable task = tasksByTimerId.remove(timerId);
        if (task != null)
        {
            task.run();
        }
        return true;
    }

    private void handleRead(
        int msgTypeId,
        MutableDirectBufferEx buffer,
        int index,
        int length)
    {
        final FrameFW frame = frameRO.wrap(buffer, index, index + length);
        final long originId = frame.originId();
        final long routedId = frame.routedId();
        final long streamId = frame.streamId();
        final long sequence = frame.sequence();
        final long acknowledge = frame.acknowledge();
        final int maximum = frame.maximum();

        this.lastReadStreamId = streamId;

        if (streamId == 0L)
        {
            onSystemMessage(msgTypeId, buffer, index, length);
        }
        else if (isInitial(streamId))
        {
            handleReadInitial(originId, routedId, streamId, sequence, acknowledge, maximum, msgTypeId, buffer, index, length);
        }
        else
        {
            handleReadReply(originId, routedId, streamId, sequence, acknowledge, maximum, msgTypeId, buffer, index, length);
        }
    }

    private void handleReadInitial(
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int maximum,
        int msgTypeId,
        MutableDirectBufferEx buffer,
        int index, int length)
    {
        final int instanceId = instanceId(streamId);

        if ((msgTypeId & 0x4000_0000) == 0)
        {
            final Int2ObjectHashMap<MessageConsumer> dispatcher = streams[streamIndex(streamId)];
            final MessageConsumer handler = dispatcher.get(instanceId);
            if (handler != null)
            {
                switch (msgTypeId)
                {
                case BeginFW.TYPE_ID:
                    handler.accept(msgTypeId, buffer, index, length);
                    break;
                case DataFW.TYPE_ID:
                    handler.accept(msgTypeId, buffer, index, length);
                    break;
                case EndFW.TYPE_ID:
                    handler.accept(msgTypeId, buffer, index, length);
                    dispatcher.remove(instanceId);
                    budgetHandles.release(streamId);
                    removeStreamId(routedId, streamId);
                    break;
                case AbortFW.TYPE_ID:
                    handler.accept(msgTypeId, buffer, index, length);
                    dispatcher.remove(instanceId);
                    budgetHandles.release(streamId);
                    removeStreamId(routedId, streamId);
                    break;
                case FlushFW.TYPE_ID:
                    handler.accept(msgTypeId, buffer, index, length);
                    break;
                default:
                    doReset(originId, routedId, streamId, sequence, acknowledge, maximum);
                    break;
                }
            }
            else
            {
                handleDefaultReadInitial(msgTypeId, buffer, index, length);
            }
        }
        else
        {
            final Int2ObjectHashMap<MessageConsumer> dispatcher = throttles[throttleIndex(streamId)];
            final MessageConsumer throttle = dispatcher.get(instanceId);
            if (throttle != null)
            {
                switch (msgTypeId)
                {
                case WindowFW.TYPE_ID:
                    throttle.accept(msgTypeId, buffer, index, length);
                    break;
                case ResetFW.TYPE_ID:
                    throttle.accept(msgTypeId, buffer, index, length);
                    dispatcher.remove(instanceId);
                    budgetHandles.release(streamId);
                    correlations.remove(replyId(streamId));
                    break;
                case SignalFW.TYPE_ID:
                    final SignalFW signal = signalRO.wrap(buffer, index, index + length);
                    final long cancelId = signal.cancelId();
                    if (cancelId != NO_CANCEL_ID)
                    {
                        futuresById.remove(cancelId);
                    }
                    throttle.accept(msgTypeId, buffer, index, length);
                    break;
                case ChallengeFW.TYPE_ID:
                    throttle.accept(msgTypeId, buffer, index, length);
                    break;
                case RedirectFW.TYPE_ID:
                    throttle.accept(msgTypeId, buffer, index, length);
                    dispatcher.remove(instanceId);
                    budgetHandles.release(streamId);
                    correlations.remove(replyId(streamId));
                    break;
                default:
                    break;
                }
            }
            else
            {
                switch (msgTypeId)
                {
                case SignalFW.TYPE_ID:
                    final SignalFW signal = signalRO.wrap(buffer, index, index + length);
                    final long cancelId = signal.cancelId();
                    if (cancelId != NO_CANCEL_ID)
                    {
                        futuresById.remove(cancelId);
                    }
                    break;
                }
            }
        }
    }

    private void removeStreamId(
        long routedId,
        long streamId)
    {
        final LongHashSet streamIdSet = streamSets.get(routedId);
        if (streamIdSet != null)
        {
            streamIdSet.remove(streamId);
        }
    }

    private void handleDefaultReadInitial(
        int msgTypeId,
        MutableDirectBufferEx buffer,
        int index,
        int length)
    {
        final long frameId = frameRO.wrap(buffer, index, index + length).streamId();
        if (msgTypeId != BeginFW.TYPE_ID && deferred.contains(frameId))
        {
            requeue(msgTypeId, buffer, index, length, frameId);
            return;
        }

        switch (msgTypeId)
        {
        case BeginFW.TYPE_ID:
            final MessageConsumer newHandler = handleBeginInitial(msgTypeId, buffer, index, length);
            final long beginId = frameRO.wrap(buffer, index, index + length).streamId();
            if (newHandler == BindingHandler.DEFERRED && !draining)
            {
                deferred.add(beginId);
                requeue(msgTypeId, buffer, index, length, beginId);
            }
            else if (newHandler != null && newHandler != BindingHandler.DEFERRED)
            {
                deferred.remove(beginId);
                newHandler.accept(msgTypeId, buffer, index, length);
            }
            else
            {
                deferred.remove(beginId);
                final FrameFW frame = frameRO.wrap(buffer, index, index + length);
                final long originId = frame.originId();
                final long routedId = frame.routedId();
                final long streamId = frame.streamId();
                final long sequence = frame.sequence();
                final long acknowledge = frame.acknowledge();
                final int maximum = frame.maximum();

                final MessageConsumer pendingStream = correlations.remove(replyId(streamId));
                if (pendingStream != null)
                {
                    throttles[throttleIndex(streamId)].remove(instanceId(streamId));
                    budgetHandles.release(streamId);
                    doSyntheticReset(streamId, pendingStream);
                }
                else
                {
                    doReset(originId, routedId, streamId, sequence, acknowledge, maximum);
                }
            }
            break;
        case DataFW.TYPE_ID:
            handleDroppedReadData(msgTypeId, buffer, index, length);
            break;
        case EndFW.TYPE_ID:
            handleDroppedReadEnd(msgTypeId, buffer, index, length);
            break;
        case FlushFW.TYPE_ID:
            handleDroppedReadFlush(msgTypeId, buffer, index, length);
            break;
        }
    }

    // written back behind what has already arrived, to be read again once the stream has been accepted
    private void requeue(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length,
        long streamId)
    {
        if (!streamsBuffer.write(msgTypeId, buffer, index, length))
        {
            throw new IllegalStateException(String.format("Unable to defer stream [0x%016x], streams buffer full", streamId));
        }
    }

    private void handleDroppedReadFrame(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length)
    {
        switch (msgTypeId)
        {
        case DataFW.TYPE_ID:
            handleDroppedReadData(msgTypeId, buffer, index, length);
            break;
        case EndFW.TYPE_ID:
            handleDroppedReadEnd(msgTypeId, buffer, index, length);
            break;
        case FlushFW.TYPE_ID:
            handleDroppedReadFlush(msgTypeId, buffer, index, length);
            break;
        }
    }

    private void handleDroppedReadData(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length)
    {
        assert msgTypeId == DataFW.TYPE_ID;

        final DataFW data = dataRO.wrap(buffer, index, index + length);
        final long traceId = data.traceId();
        final long budgetId = data.budgetId();
        final int reserved = data.reserved();

        doSystemWindowIfNecessary(traceId, budgetId, reserved);
    }

    private void handleDroppedReadEnd(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length)
    {
        assert msgTypeId == EndFW.TYPE_ID;

        final EndFW end = endRO.wrap(buffer, index, index + length);
        final long traceId = end.traceId();
        final long budgetId = end.budgetId();
        final int reserved = end.reserved();

        doSystemWindowIfNecessary(traceId, budgetId, reserved);
    }

    private void handleDroppedReadFlush(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length)
    {
        assert msgTypeId == FlushFW.TYPE_ID;

        final FlushFW flush = flushRO.wrap(buffer, index, index + length);
        final long traceId = flush.traceId();
        final long budgetId = flush.budgetId();
        final int reserved = flush.reserved();

        doSystemWindowIfNecessary(traceId, budgetId, reserved);
    }

    private void doSystemWindowIfNecessary(
        long traceId,
        long budgetId,
        int reserved)
    {
        if (budgetId != 0L && reserved > 0)
        {
            doSystemWindow(traceId, budgetId, reserved);
        }
    }

    private void handleReadReply(
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int maximum,
        int msgTypeId,
        MutableDirectBufferEx buffer,
        int index, int length)
    {
        final int instanceId = instanceId(streamId);

        if ((msgTypeId & 0x4000_0000) == 0)
        {
            final Int2ObjectHashMap<MessageConsumer> dispatcher = streams[streamIndex(streamId)];
            final MessageConsumer handler = dispatcher.get(instanceId);
            if (handler != null)
            {
                switch (msgTypeId)
                {
                case BeginFW.TYPE_ID:
                    handler.accept(msgTypeId, buffer, index, length);
                    break;
                case DataFW.TYPE_ID:
                    handler.accept(msgTypeId, buffer, index, length);
                    break;
                case EndFW.TYPE_ID:
                    handler.accept(msgTypeId, buffer, index, length);
                    dispatcher.remove(instanceId);
                    budgetHandles.release(streamId);
                    break;
                case AbortFW.TYPE_ID:
                    handler.accept(msgTypeId, buffer, index, length);
                    dispatcher.remove(instanceId);
                    budgetHandles.release(streamId);
                    break;
                case FlushFW.TYPE_ID:
                    handler.accept(msgTypeId, buffer, index, length);
                    break;
                default:
                    doReset(originId, routedId, streamId, sequence, acknowledge, maximum);
                    break;
                }
            }
            else
            {
                handleDefaultReadReply(msgTypeId, buffer, index, length);
            }
        }
        else
        {
            final Int2ObjectHashMap<MessageConsumer> dispatcher = throttles[throttleIndex(streamId)];
            final MessageConsumer throttle = dispatcher.get(instanceId);
            if (throttle != null)
            {
                switch (msgTypeId)
                {
                case WindowFW.TYPE_ID:
                    throttle.accept(msgTypeId, buffer, index, length);
                    break;
                case ResetFW.TYPE_ID:
                    throttle.accept(msgTypeId, buffer, index, length);
                    dispatcher.remove(instanceId);
                    budgetHandles.release(streamId);
                    break;
                case SignalFW.TYPE_ID:
                    final SignalFW signal = signalRO.wrap(buffer, index, index + length);
                    final long cancelId = signal.cancelId();
                    if (cancelId != NO_CANCEL_ID)
                    {
                        futuresById.remove(cancelId);
                    }
                    throttle.accept(msgTypeId, buffer, index, length);
                    break;
                case ChallengeFW.TYPE_ID:
                    throttle.accept(msgTypeId, buffer, index, length);
                    break;
                case RedirectFW.TYPE_ID:
                    throttle.accept(msgTypeId, buffer, index, length);
                    dispatcher.remove(instanceId);
                    budgetHandles.release(streamId);
                    break;
                default:
                    break;
                }
            }
            else if (deferred.contains(streamId ^ 0x01L))
            {
                requeue(msgTypeId, buffer, index, length, streamId);
            }
            else
            {
                switch (msgTypeId)
                {
                case SignalFW.TYPE_ID:
                    final SignalFW signal = signalRO.wrap(buffer, index, index + length);
                    final long cancelId = signal.cancelId();
                    if (cancelId != NO_CANCEL_ID)
                    {
                        futuresById.remove(cancelId);
                    }
                    break;
                }
            }
        }
    }

    private void handleDefaultReadReply(
        int msgTypeId,
        MutableDirectBufferEx buffer,
        int index,
        int length)
    {
        if (msgTypeId == BeginFW.TYPE_ID)
        {
            final FrameFW frame = frameRO.wrap(buffer, index, index + length);
            final long originId = frame.originId();
            final long routedId = frame.routedId();
            final long streamId = frame.streamId();
            final long sequence = frame.sequence();
            final long acknowledge = frame.acknowledge();
            final int maximum = frame.maximum();
            final MessageConsumer newHandler = handleBeginReply(msgTypeId, buffer, index, length);
            if (newHandler != null)
            {
                newHandler.accept(msgTypeId, buffer, index, length);
            }
            else
            {
                doReset(originId, routedId, streamId, sequence, acknowledge, maximum);
            }
        }
        else if (msgTypeId == DataFW.TYPE_ID)
        {
            handleDroppedReadData(msgTypeId, buffer, index, length);
        }
        else if (msgTypeId == EndFW.TYPE_ID)
        {
            handleDroppedReadEnd(msgTypeId, buffer, index, length);
        }
        else if (msgTypeId == AbortFW.TYPE_ID)
        {
            final FrameFW frame = frameRO.wrap(buffer, index, index + length);
            final long routedId = frame.routedId();
            final long streamId = frame.streamId();

            final MessageConsumer pendingStream = correlations.remove(streamId);
            if (pendingStream != null)
            {
                pendingStream.accept(msgTypeId, buffer, index, length);

                final LongHashSet streamIdSet = streamSets.get(routedId);
                if (streamIdSet != null)
                {
                    streamIdSet.remove(streamId | 1L);
                }
                budgetHandles.release(streamId);
            }
        }
        else if (msgTypeId == FlushFW.TYPE_ID)
        {
            final FrameFW frame = frameRO.wrap(buffer, index, index + length);
            final long originId = frame.originId();
            final long routedId = frame.routedId();
            final long streamId = frame.streamId();
            final long sequence = frame.sequence();
            final long acknowledge = frame.acknowledge();
            final int maximum = frame.maximum();

            final MessageConsumer newHandler = handleFlushReply(msgTypeId, buffer, index, length);
            if (newHandler != null)
            {
                newHandler.accept(msgTypeId, buffer, index, length);
            }
            else
            {
                handleDroppedReadFlush(msgTypeId, buffer, index, length);
                doReset(originId, routedId, streamId, sequence, acknowledge, maximum);
            }
        }
    }

    private MessageConsumer handleBeginInitial(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length)
    {
        final BeginFW begin = beginRO.wrap(buffer, index, index + length);
        final long originId = begin.originId();
        final long routedId = begin.routedId();
        final long initialId = begin.streamId();

        MessageConsumer newStream = null;

        BindingRegistry binding = registry.resolveBinding(routedId);
        final BindingHandler streamFactory = binding != null ? binding.streamFactory() : null;
        if (streamFactory != null)
        {
            MessageConsumer sentMetricHandler = supplyMetricRecorder(originId, ORIGIN, SENT)
                .andThen(supplyMetricRecorder(routedId, ROUTED, SENT));
            MessageConsumer receivedMetricHandler = supplyMetricRecorder(originId, ORIGIN, RECEIVED)
                .andThen(supplyMetricRecorder(routedId, ROUTED, RECEIVED));
            final MessageConsumer replyTo = supplyReplyTo(initialId)
                .andThen(sentMetricHandler.filter(this::isReplyId))
                .andThen(receivedMetricHandler.filter(this::isInitialId));
            newStream = streamFactory.newStream(msgTypeId, buffer, index, length, replyTo);
            if (newStream != null && newStream != BindingHandler.DEFERRED)
            {
                newStream = receivedMetricHandler.filter(this::isInitialId)
                    .andThen(sentMetricHandler.filter(this::isReplyId))
                    .andThen(newStream);

                final long replyId = supplyReplyId(initialId);
                streams[streamIndex(initialId)].put(instanceId(initialId), newStream);
                throttles[throttleIndex(replyId)].put(instanceId(replyId), newStream);
                streamSets.computeIfAbsent(routedId, k -> new LongHashSet())
                    .add(initialId);
            }
        }

        return newStream;
    }

    private boolean isInitialId(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length)
    {
        return StreamId.isInitial(buffer.getLong(index + FIELD_OFFSET_STREAM_ID));
    }

    private boolean isReplyId(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length)
    {
        return !StreamId.isInitial(buffer.getLong(index + FIELD_OFFSET_STREAM_ID));
    }

    private MessageConsumer handleBeginReply(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length)
    {
        final BeginFW begin = beginRO.wrap(buffer, index, index + length);
        final long streamId = begin.streamId();

        MessageConsumer newStream = null;

        newStream = correlations.remove(streamId);
        if (newStream != null)
        {
            streams[streamIndex(streamId)].put(instanceId(streamId), newStream);
        }

        return newStream;
    }

    private MessageConsumer handleFlushReply(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length)
    {
        final FlushFW flush = flushRO.wrap(buffer, index, index + length);
        final long streamId = flush.streamId();

        MessageConsumer newStream = null;

        newStream = correlations.get(streamId);

        return newStream;
    }

    private void doReset(
        final long originId,
        final long routedId,
        final long streamId,
        final long sequence,
        final long acknowledge, final int maximum)
    {
        final ResetFW reset = resetRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(abortedState(streamId))
                .maximum(maximum)
                .build();

        final MessageConsumer replyTo = supplyReplyTo(streamId);
        replyTo.accept(reset.typeId(), reset.buffer(), reset.offset(), reset.sizeof());
    }

    private void doSyntheticReset(
        long streamId,
        MessageConsumer throttle)
    {
        final long syntheticId = 0L;

        final ResetFW reset = resetRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(syntheticId)
            .routedId(syntheticId)
            .streamId(streamId)
            .sequence(Long.MAX_VALUE)
            .acknowledge(0L)
            .state(abortedState(streamId))
            .maximum(0)
            .build();

        throttle.accept(reset.typeId(), reset.buffer(), reset.offset(), reset.sizeof());
    }

    private void doSyntheticAbort(
        long streamId,
        MessageConsumer stream)
    {
        final long syntheticId = 0L;

        final AbortFW abort = abortRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(syntheticId)
            .routedId(syntheticId)
            .streamId(streamId)
            .sequence(Long.MAX_VALUE)
            .acknowledge(0L)
            .state(abortedState(streamId))
            .maximum(0)
            .build();

        stream.accept(abort.typeId(), abort.buffer(), abort.offset(), abort.sizeof());
    }

    private MessageConsumer supplyReplyTo(
        long streamId)
    {
        final int index = streamIndex(streamId);
        return writersByIndex.computeIfAbsent(index, supplyWriter);
    }

    private MessageConsumer newStream(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length,
        MessageConsumer sender)
    {
        final FrameFW frame = frameRO.wrap(buffer, index, length);
        final long streamId = frame.streamId();
        assert StreamId.isInitial(streamId);
        throttles[throttleIndex(streamId)].put(instanceId(streamId), sender);
        final long replyId = supplyReplyId(streamId);
        correlations.put(replyId, sender);
        return supplyReceiver(streamId);
    }

    @Override
    public MessageConsumer supplySender(
        long streamId)
    {
        final int clientIndex = clientIndex(streamId);
        return writersByIndex.computeIfAbsent(clientIndex, supplyWriter);
    }

    @Override
    public MessageConsumer supplyReceiver(
        long streamId)
    {
        final int remoteIndex = serverIndex(streamId);
        return writersByIndex.computeIfAbsent(remoteIndex, supplyWriter);
    }

    @Override
    public LongConsumer supplyMetricWriter(
        Metric.Kind kind,
        long bindingId,
        int metricId,
        int attributesId,
        KindConfig bindingKind)
    {
        int bindingKindId = bindingKind == null ? MetricsLayout.NO_KIND : bindingKind.ordinal();
        return switch (kind)
        {
        case COUNTER -> countersLayout.supplyWriter(bindingId, metricId, attributesId, bindingKindId);
        case GAUGE -> gaugesLayout.supplyWriter(bindingId, metricId, attributesId, bindingKindId);
        case HISTOGRAM -> histogramsLayout.supplyWriter(bindingId, metricId, attributesId, bindingKindId);
        };
    }

    public EventWriter eventWriter()
    {
        return eventWriter;
    }

    public MessageReader supplyEventReader()
    {
        return supplyEventReader.get();
    }

    public EventFormatter supplyEventFormatter()
    {
        return eventFormatterFactory.create(config, this);
    }

    private String computeEventName(
            int eventId)
    {
        return supplyLocalName(eventId).replace('.', '_').toUpperCase();
    }

    private MessageConsumer supplyWriter(
        int index)
    {
        return supplyTarget(index).writeHandler();
    }

    private Target supplyTarget(
        int index)
    {
        return targetsByIndex.computeIfAbsent(index, newTarget);
    }

    private MessageConsumer supplyMetricRecorder(
        long bindingId,
        MetricHandlerKind kind,
        MetricContext.Direction direction)
    {
        MessageConsumer recorder = MessageConsumer.NOOP;
        BindingRegistry binding = registry.resolveBinding(bindingId);
        if (binding != null)
        {
            if (kind == ROUTED)
            {
                recorder = resolveRoutedMetricRecorder(binding, direction);
            }
            else if (kind == ORIGIN)
            {
                recorder = resolveOriginMetricRecorder(binding, direction);
            }
        }
        return recorder;
    }

    private MessageConsumer resolveRoutedMetricRecorder(
        BindingRegistry binding,
        MetricContext.Direction direction)
    {
        MessageConsumer recorder = MessageConsumer.NOOP;
        if (direction == RECEIVED)
        {
            recorder = binding.receivedRoutedMetricHandler();
        }
        else if (direction == SENT)
        {
            recorder = binding.sentRoutedMetricHandler();
        }
        return recorder;
    }

    private MessageConsumer resolveOriginMetricRecorder(
        BindingRegistry binding,
        MetricContext.Direction direction)
    {
        MessageConsumer recorder = MessageConsumer.NOOP;
        if (direction == RECEIVED)
        {
            recorder = binding.receivedOriginMetricHandler();
        }
        else if (direction == SENT)
        {
            recorder = binding.sentOriginMetricHandler();
        }
        return recorder;
    }

    private Target newTarget(
        int index)
    {
        final IntFunction<Runnable> supplyTargetWaker =
            workerWakeup && index != localIndex && index < config.workers() ? supplyWaker : null;

        return new Target(config, index, writeBuffer, correlations, streams, streamSets, throttles, budgetHandles,
            supplyTargetWaker);
    }

    private DefaultBudgetDebitor newBudgetDebitor(
        int ownerIndex)
    {
        final BudgetsLayout layout = new BudgetsLayout.Builder()
                .path(config.directory().resolve(String.format("budgets%d", ownerIndex)))
                .owner(false)
                .build();

        return new DefaultBudgetDebitor(localIndex, ownerIndex, layout);
    }

    private int resolveRemoteIndex(
        long bindingId)
    {
        final Affinity affinity = supplyAffinity(bindingId);
        final BitSet mask = affinity.mask;
        final int remoteIndex = affinity.nextIndex;

        // currently round-robin with prefer-local only
        assert mask.cardinality() != 0;
        if (remoteIndex != localIndex)
        {
            int nextIndex = affinity.mask.nextSetBit(remoteIndex + 1);
            if (nextIndex == -1)
            {
                nextIndex = affinity.mask.nextSetBit(0);
            }
            affinity.nextIndex = nextIndex;
        }

        return remoteIndex;
    }

    private int resolveRemoteIndex(
        long routedId,
        long affinityId)
    {
        final boolean isLocalNode = ((affinityId >>> 24) & 0xffL) == ((long) selfNodeId & 0xffL);
        final int index = isLocalNode ? (int)(affinityId & 0x00ff_ffffL) : -1;

        return index >= 0 && index < config.workers() ? index : resolveRemoteIndex(routedId);
    }

    private Affinity supplyAffinity(
        long bindingId)
    {
        return affinityByBindingId.computeIfAbsent(bindingId, resolveAffinity);
    }

    public Affinity resolveAffinity(
        long bindingId)
    {
        long mask = affinityMask.applyAsLong(bindingId);

        if (Long.bitCount(mask) == 0)
        {
            int namespaceId = NamespacedId.namespaceId(bindingId);
            int localId = NamespacedId.localId(bindingId);
            String namespace = router.supplyLabel(namespaceId);
            String binding = router.supplyLabel(localId);
            throw new IllegalStateException(String.format("affinity mask must specify at least one bit: %s.%s %d",
                    namespace, binding, mask));
        }

        Affinity affinity = new Affinity();
        affinity.mask = BitSet.valueOf(new long[] { mask });
        affinity.nextIndex = affinity.mask.get(localIndex) ? localIndex : affinity.mask.nextSetBit(0);

        return affinity;
    }

    private static SignalFW.Builder newSignalRW(
        int capacity)
    {
        MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[capacity]);
        return new SignalFW.Builder().wrap(buffer, 0, buffer.capacity());
    }

    private Int2ObjectHashMap<MessageConsumer>[] initDispatcher()
    {
        @SuppressWarnings("unchecked")
        Int2ObjectHashMap<MessageConsumer>[] dispatcher = new Int2ObjectHashMap[64];
        for (int i = 0; i < dispatcher.length; i++)
        {
            dispatcher[i] = new Int2ObjectHashMap<>();
        }
        return dispatcher;
    }

    private final class EngineSignaler implements Signaler
    {
        private final ThreadLocal<SignalFW.Builder> signalRW;

        private final ExecutorService executorService;

        private long nextFutureId;

        private EngineSignaler(
            ExecutorService executorService,
            int slotCapacity)
        {
            this.executorService = executorService;
            signalRW = withInitial(() -> newSignalRW(slotCapacity));
        }

        public void executeTaskAt(
            long timeMillis,
            Runnable task)
        {
            final long timerId = timerWheel.scheduleTimer(timeMillis);
            final Runnable oldTask = tasksByTimerId.put(timerId, task);
            assert oldTask == null;
            assert timerId >= 0L;
        }

        @Override
        public long signalAt(
            long timeMillis,
            int signalId,
            IntConsumer handler)
        {
            final long timerId = timerWheel.scheduleTimer(timeMillis);
            final Runnable task = () -> handler.accept(signalId);
            final Runnable oldTask = tasksByTimerId.put(timerId, task);
            assert oldTask == null;
            assert timerId >= 0L;
            return timerId;
        }

        @Override
        public long signalAt(
            Instant time,
            int signalId,
            IntConsumer handler)
        {
            return signalAt(time.toEpochMilli(), signalId, handler);
        }

        @Override
        public long signalAt(
            long timeMillis,
            long originId,
            long routedId,
            long streamId,
            long traceId,
            int signalId,
            int contextId)
        {
            final long timerId = timerWheel.scheduleTimer(timeMillis);
            final Runnable task = () -> signal(originId, routedId, streamId, 0L, 0L,
                traceId, NO_CANCEL_ID, signalId, contextId);
            final Runnable oldTask = tasksByTimerId.put(timerId, task);
            assert oldTask == null;
            assert timerId >= 0L;
            return timerId;
        }

        @Override
        public long signalAt(
            Instant time,
            long originId,
            long routedId,
            long streamId,
            long traceId,
            int signalId,
            int contextId)
        {
            return signalAt(time.toEpochMilli(), originId, routedId, streamId, traceId, signalId, contextId);
        }

        @Override
        public long signalTask(
            Runnable task,
            long originId,
            long routedId,
            long streamId,
            long traceId,
            int signalId,
            int contextId)
        {
            long cancelId;

            if (executorService != null)
            {
                nextFutureId = (nextFutureId + 1) & 0x7fff_ffff_ffff_ffffL;
                final long newFutureId = (nextFutureId << 1) | 0x8000_0000_0000_0001L;
                assert newFutureId != NO_CANCEL_ID;

                final Future<?> newFuture = executorService.submit(
                    () -> invokeAndSignal(task, originId, routedId, streamId, traceId, 0L, 0L, newFutureId, signalId, contextId));
                final Future<?> oldFuture = futuresById.put(newFutureId, newFuture);
                assert oldFuture == null;
                cancelId = newFutureId;
            }
            else
            {
                cancelId = NO_CANCEL_ID;
                invokeAndSignal(task, originId, routedId, streamId, 0L, 0L, traceId, cancelId, signalId, contextId);
            }

            assert cancelId < 0L;

            return cancelId;
        }

        @Override
        public void signalNow(
            long originId,
            long routedId,
            long streamId,
            long traceId,
            int signalId,
            int contextId)
        {
            signal(originId, routedId, streamId, 0L, 0L, traceId, NO_CANCEL_ID, signalId, contextId);
        }

        @Override
        public void signalNow(
            long originId,
            long routedId,
            long streamId,
            long traceId,
            int signalId,
            int contextId,
            DirectBufferEx buffer,
            int offset,
            int length)
        {
            signal(originId, routedId, streamId, 0L, 0L, traceId, NO_CANCEL_ID, signalId, contextId,
                buffer, offset, length);
        }

        @Override
        public boolean cancel(
            long cancelId)
        {
            boolean cancelled = false;

            if (cancelId >= 0L)
            {
                final long timerId = cancelId;
                cancelled = timerWheel.cancelTimer(timerId);
                tasksByTimerId.remove(timerId);
            }
            else if (cancelId != NO_CANCEL_ID)
            {
                final long futureId = cancelId;
                final Future<?> future = futuresById.remove(futureId);
                cancelled = future != null && future.cancel(true);
            }

            return cancelled;
        }

        private void invokeAndSignal(
            Runnable task,
            long originId,
            long routedId,
            long streamId,
            long sequence,
            long acknowledge,
            long traceId,
            long cancelId,
            int signalId,
            int contextId)
        {
            try
            {
                task.run();
            }
            finally
            {
                signal(originId, routedId, streamId, sequence, acknowledge, traceId, cancelId, signalId, contextId);
            }
        }

        private void signal(
            long originId,
            long routedId,
            long streamId,
            long sequence,
            long acknowledge,
            long traceId,
            long cancelId,
            int signalId,
            int contextId)
        {
            final long timestamp = timestamps ? System.nanoTime() : 0L;

            final SignalFW signal = signalRW.get()
                .rewrap()
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(0)
                .maximum(0)
                .timestamp(timestamp)
                .traceId(traceId)
                .cancelId(cancelId)
                .signalId(signalId)
                .contextId(contextId)
                .build();

            streamsBuffer.write(signal.typeId(), signal.buffer(), signal.offset(), signal.sizeof());
            wakeup();
        }

        private void signal(
            long originId,
            long routedId,
            long streamId,
            long sequence,
            long acknowledge,
            long traceId,
            long cancelId,
            int signalId,
            int contextId,
            DirectBufferEx buffer,
            int offset,
            int length)
        {
            final long timestamp = timestamps ? System.nanoTime() : 0L;

            final SignalFW signal = signalRW.get()
                                            .rewrap()
                                            .originId(originId)
                                            .routedId(routedId)
                                            .streamId(streamId)
                                            .sequence(sequence)
                                            .acknowledge(acknowledge)
                                            .state(0)
                                            .maximum(0)
                                            .timestamp(timestamp)
                                            .traceId(traceId)
                                            .cancelId(cancelId)
                                            .signalId(signalId)
                                            .contextId(contextId)
                                            .payload(buffer, offset, length)
                                            .build();

            streamsBuffer.write(signal.typeId(), signal.buffer(), signal.offset(), signal.sizeof());
            wakeup();
        }

        private void wakeup()
        {
            if (workerWakeup)
            {
                poller.wakeup();
            }
        }
    }

    private static final class Affinity
    {
        BitSet mask;
        int nextIndex;
    }
}
