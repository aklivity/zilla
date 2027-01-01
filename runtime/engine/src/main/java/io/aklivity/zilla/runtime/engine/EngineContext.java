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

import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectableChannel;
import java.nio.file.Path;
import java.time.Clock;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.KindConfig;
import io.aklivity.zilla.config.engine.ModelConfig;
import io.aklivity.zilla.config.engine.NamespaceConfig;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.binding.function.MessageReader;
import io.aklivity.zilla.runtime.engine.budget.BudgetCredit;
import io.aklivity.zilla.runtime.engine.budget.BudgetCreditor;
import io.aklivity.zilla.runtime.engine.budget.BudgetDebit;
import io.aklivity.zilla.runtime.engine.budget.BudgetDebitor;
import io.aklivity.zilla.runtime.engine.budget.BudgetFlusher;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.catalog.CatalogHandler;
import io.aklivity.zilla.runtime.engine.classifier.ClassifierHandler;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;
import io.aklivity.zilla.runtime.engine.embedding.EmbeddingHandler;
import io.aklivity.zilla.runtime.engine.event.EventFormatter;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.metrics.Metric;
import io.aklivity.zilla.runtime.engine.model.ModelHandler;
import io.aklivity.zilla.runtime.engine.poller.PollerKey;
import io.aklivity.zilla.runtime.engine.store.StoreHandler;
import io.aklivity.zilla.runtime.engine.vault.VaultHandler;

/**
 * Per-thread service context supplied to binding, guard, vault, catalog, exporter, and model plugins.
 * <p>
 * An {@code EngineContext} is created once per I/O thread and passed to each plugin's
 * {@code supply(EngineContext)} method. All methods on this interface are safe to call only
 * from the owning I/O thread unless otherwise noted.
 * </p>
 * <p>
 * It provides access to:
 * <ul>
 *   <li>Id generation — stream ids, budget ids, trace ids, binding ids</li>
 *   <li>Stream messaging — sender and receiver {@link MessageConsumer} lookup</li>
 *   <li>Flow control — {@link BudgetCreditor} and {@link BudgetDebitor}</li>
 *   <li>Buffer allocation — a shared {@link BufferPool} and write buffer</li>
 *   <li>Scheduling — the {@link Signaler} for time-based and task-based signals</li>
 *   <li>Plugin resolution — guards, vaults, catalogs, models, and converters by id</li>
 *   <li>Metrics — counter, gauge, and histogram suppliers</li>
 *   <li>Namespace management — attaching and detaching composite namespaces</li>
 * </ul>
 * </p>
 *
 * @see Binding#supply(EngineContext)
 * @see Guard#supply(EngineContext)
 * @see Vault#supply(EngineContext)
 * @see Catalog#supply(EngineContext)
 * @see Exporter#supply(EngineContext)
 * @see Model#supply(EngineContext)
 */
public interface EngineContext
{
    /**
     * Returns the zero-based index of the I/O thread that owns this context.
     *
     * @return the thread index
     */
    int index();

    /**
     * Returns a stable identity for this worker, unique across every worker in every node
     * of a cluster. With no cluster router installed, this reduces to {@link #index()}.
     * <p>
     * Unlike {@link #supplyAffinityId()}, this value is fixed for the life of the process —
     * callers that mint a value once and need to compare against it later (e.g. pinning a
     * session to its owning worker across many separate requests) use this accessor, not
     * {@link #supplyAffinityId()}.
     * </p>
     *
     * @return this worker's stable affinity identity
     */
    long affinity();

    /**
     * Decodes the worker index encoded into an id minted by {@link #supplyInitialId(long)} or
     * a similarly-encoded id, regardless of which worker originally minted it.
     * <p>
     * Pure decode of the id's own bit layout — safe to call from any worker's {@link EngineContext},
     * not just the one that minted the id. Used to route a lookup for state that is confined to a
     * single worker (e.g. a guard's local session cache) back to the worker that actually owns it.
     * </p>
     *
     * @param id  an id minted by this or another worker
     * @return the zero-based index of the worker that minted the id
     */
    int indexOf(
        long id);

    /**
     * Returns the {@link Signaler} for scheduling time-based and task-based signals on
     * this I/O thread.
     *
     * @return the signaler
     */
    Signaler signaler();

    /**
     * Resolves a protocol type name to its integer type id, registering the name if
     * it has not been seen before.
     *
     * @param name  the protocol type name (e.g., {@code "http"})
     * @return the corresponding integer type id
     */
    int supplyTypeId(
        String name);

    /**
     * Allocates a new initial (inbound) stream id for the given binding.
     *
     * @param bindingId  the binding id to associate with the new stream
     * @return a new unique initial stream id
     */
    long supplyInitialId(
        long bindingId);

    /**
     * Allocates a new initial (inbound) stream id for the given routed binding, pinned to
     * the worker identified by {@code affinityId} when that worker is local to this engine
     * node, or selected round-robin over {@code routedId}'s affinity mask otherwise. Used to
     * pin per-key application streams to a specific worker so per-worker session state
     * remains valid across requests for the same logical key.
     * <p>
     * When redirecting across engine nodes, callers should first resolve {@code routedId}
     * via {@link #resolveRoutedId(long, long)} so the worker selected here belongs to the
     * binding the stream will actually be dispatched to.
     * </p>
     *
     * @param routedId    the routed binding id to associate with the new stream
     * @param affinityId  the affinity value to pin the stream to; same value yields
     *                     the same worker when local to this engine node
     * @return a new unique initial stream id pinned to the worker selected by affinityId
     */
    long supplyInitialId(
        long routedId,
        long affinityId);

    /**
     * Resolves the affinity value for the given key hash, such that the same key hash
     * always resolves to the same affinity and distinct key hashes are distributed across
     * the available workers. The result is a valid {@code affinityId} for
     * {@link #supplyInitialId(long, long)}, so streams for the same logical key can be
     * pinned to the same worker.
     * <p>
     * Equivalent to {@link #resolveAffinityId(long, AffinityScope)} with
     * {@link AffinityScope#DEFAULT}.
     * </p>
     *
     * @param keyHash  the hash of the logical key to place
     * @return the affinity value that the logical key resolves to
     */
    default long resolveAffinityId(
        long keyHash)
    {
        return resolveAffinityId(keyHash, AffinityScope.DEFAULT);
    }

    /**
     * Resolves the affinity value for the given key hash within the given scope, such that the
     * same key hash always resolves to the same affinity within a scope. The result is a valid
     * {@code affinityId} for {@link #supplyInitialId(long, long)}.
     * <p>
     * With {@link AffinityScope#LOCAL} the result belongs to this engine node. With
     * {@link AffinityScope#DEFAULT} the result may belong to a remote engine node, in which case
     * callers must first resolve the routed binding via {@link #resolveRoutedId(long, long)}.
     * </p>
     * <p>
     * Returns {@link #affinity()} by default: no placement by key applies, meaning every
     * key stays on the current worker.
     * </p>
     *
     * @param keyHash  the hash of the logical key to place
     * @param scope    the scope within which to place the key
     * @return the affinity value that the logical key resolves to
     */
    default long resolveAffinityId(
        long keyHash,
        AffinityScope scope)
    {
        return affinity();
    }

    /**
     * Resolves the affinity of every worker within the given scope, ordered by engine node and
     * then by worker index.
     * <p>
     * With {@link AffinityScope#LOCAL} the result holds every worker of this engine node. With
     * {@link AffinityScope#DEFAULT} it holds every worker of every engine node known to the
     * router, including the workers of this engine node. The result includes the affinity of the
     * calling worker, see {@link #affinity()}.
     * </p>
     * <p>
     * A result in {@link AffinityScope#DEFAULT} may name workers of remote engine nodes, so callers
     * must first resolve the routed binding via {@link #resolveRoutedId(long, long)} before
     * calling {@link #supplyInitialId(long, long)}.
     * </p>
     * <p>
     * Returns the affinity of the calling worker only by default: no other worker is known.
     * </p>
     *
     * @param scope  the scope within which to enumerate workers
     * @return the affinity values of the workers within the scope
     */
    default long[] resolveAffinityIds(
        AffinityScope scope)
    {
        return new long[] {affinity()};
    }

    /**
     * Registers a listener that runs on this worker's thread whenever the affinities known to the
     * router change, such as when an engine node joins or leaves. On notification, callers
     * enumerate the workers again with {@link #resolveAffinityIds(AffinityScope)}.
     * <p>
     * Must be called from this worker's thread. The listener is not notified by default.
     * </p>
     *
     * @param listener  the listener to register
     */
    default void addAffinityListener(
        Runnable listener)
    {
    }

    /**
     * Unregisters a listener previously registered with {@link #addAffinityListener(Runnable)}.
     * <p>
     * Must be called from this worker's thread. Has no effect if the listener is not registered.
     * </p>
     *
     * @param listener  the listener to unregister
     */
    default void removeAffinityListener(
        Runnable listener)
    {
    }

    /**
     * Resolves the binding id that a stream carrying the given affinity should actually be
     * routed to, e.g. redirecting to a different binding when the affinity designates a
     * remote engine node. Identity by default: {@code routedId} unchanged, meaning no
     * redirection applies.
     *
     * @param routedId  the originally configured routed binding id
     * @param affinity  the affinity value carried by the stream
     * @return the binding id the stream should actually be routed to
     */
    default long resolveRoutedId(
        long routedId,
        long affinity)
    {
        return routedId;
    }

    /**
     * Returns the reply (outbound) stream id paired with the given initial stream id.
     *
     * @param initialId  the initial stream id
     * @return the corresponding reply stream id
     */
    long supplyReplyId(
        long initialId);

    /**
     * Allocates a new promise stream id derived from the given initial stream id,
     * used for server-push or async response scenarios.
     *
     * @param initialId  the initial stream id
     * @return a new promise stream id
     */
    long supplyPromiseId(
            long initialId);

    /**
     * Allocates a new authorization context id for use in authorized stream interactions.
     *
     * @return a new authorized context id
     */
    long supplyAuthorizedId();

    /**
     * Allocates a new authorization context id issued by the given guard, so that the guard
     * can later be resolved from the id with {@link #supplyGuardByAuthorization(long)}.
     * <p>
     * The guard is recorded only for the lifetime of its configuration: once the guard is
     * removed, ids it issued no longer resolve to any guard, and never resolve to a different
     * guard, including one added later.
     * </p>
     *
     * @param guardId  the id of the guard issuing the authorization
     * @return a new authorized context id issued by the guard
     */
    long supplyAuthorizedId(
        long guardId);

    /**
     * Returns a fresh affinity value, distinct on every call, for pinning purposes that need
     * a new value each time rather than a stable identity (e.g. picking among several pooled
     * connections for parallel requests). Always resolves to this worker: unlike a value
     * carried forward from elsewhere, a value obtained here was just generated on this thread,
     * so it always decodes as local.
     * <p>
     * Contrast with {@link #affinity()}, which returns the same value on every call — use that
     * instead when the value must be compared against later (e.g. minting a session id that
     * must keep resolving to the same worker across many separate requests).
     * </p>
     *
     * @return a new affinity value, distinct from any previous call
     */
    long supplyAffinityId();

    /**
     * Allocates a new unique budget id for flow control.
     *
     * @return a new budget id
     */
    long supplyBudgetId();

    /**
     * Returns a new trace id for correlating frames across a request/response lifecycle.
     *
     * @return a new trace id
     */
    long supplyTraceId();

    /**
     * Returns the {@link MessageConsumer} for sending frames to the stream identified by
     * the given stream id.
     *
     * @param streamId  the stream id to look up
     * @return the sender for that stream, or a no-op consumer if the stream is not found
     */
    MessageConsumer supplySender(
        long streamId);

    /**
     * Returns the {@link MessageConsumer} for delivering frames received on the given stream id
     * to its registered handler.
     *
     * @param streamId  the stream id to look up
     * @return the receiver for that stream
     */
    MessageConsumer supplyReceiver(
        long streamId);

    /**
     * Returns an {@link EventFormatter} for formatting structured engine events into
     * human-readable strings for logging or export.
     *
     * @return the event formatter
     */
    EventFormatter supplyEventFormatter();

    /**
     * Reports an unexpected exception to the engine's error handling mechanism.
     *
     * @param ex  the exception to report
     */
    void report(
        Throwable ex);

    /**
     * Attaches a composite namespace configuration to this engine context, making its
     * bindings and resources available for routing.
     *
     * @param composite  the namespace configuration to attach
     */
    void attachComposite(
        NamespaceConfig composite);

    /**
     * Detaches a previously attached composite namespace configuration.
     *
     * @param composite  the namespace configuration to detach
     */
    void detachComposite(
        NamespaceConfig composite);

    /**
     * Removes the sender registration for the given reply stream id, releasing routing
     * table resources when a stream is closed.
     *
     * @param replyId  the reply stream id to deregister
     */
    void detachSender(
        long replyId);

    /**
     * Forcibly detaches all active streams associated with the given binding id.
     * Used during binding teardown to ensure clean shutdown.
     *
     * @param bindingId  the binding id whose streams should be detached
     */
    void detachStreams(
        long bindingId);

    /**
     * Returns the {@link BudgetCreditor} for this thread, used to issue flow control credits
     * to upstream senders.
     *
     * @return the budget creditor
     * @deprecated use {@link #supplyCredit(long, long)} instead; this accessor is removed once
     *             every binding has migrated to the handle API
     */
    @Deprecated
    BudgetCreditor creditor();

    /**
     * Returns a {@link BudgetDebitor} for the given budget id, used to claim send capacity
     * before writing frames downstream.
     *
     * @param budgetId  the budget id to obtain a debitor for
     * @return the budget debitor
     * @deprecated use {@link #supplyDebit(long, long, BudgetFlusher)} instead; this accessor is
     *             removed once every binding has migrated to the handle API
     */
    @Deprecated
    BudgetDebitor supplyDebitor(
        long budgetId);

    /**
     * Returns a producer-side {@link BudgetDebit} handle for claiming send capacity on the
     * given stream, unifying the per-stream window and the shared budget behind one handle.
     * <p>
     * When {@code sharedStreamId} identifies a shared stream the producer attaches to, the
     * handle claims from that shared budget; the engine releases the handle's resources when
     * the stream terminates.
     * </p>
     *
     * @param streamId        the stream that will write frames using the handle
     * @param sharedStreamId  the shared stream this producer attaches to, or {@code 0} for an
     *                        unshared per-stream window
     * @param onResume        callback invoked when previously unavailable capacity frees
     * @return the debit handle for the stream
     */
    BudgetDebit supplyDebit(
        long streamId,
        long sharedStreamId,
        BudgetFlusher onResume);

    /**
     * Returns a consumer-side {@link BudgetCredit} handle for granting downstream capacity on
     * the given stream, replacing the per-binding credit translation.
     * <p>
     * When {@code sharedStreamId} identifies a shared stream the consumer attaches to, the
     * handle grants into that shared budget; the engine releases the handle's resources when
     * the stream terminates.
     * </p>
     *
     * @param streamId        the stream that will grant capacity using the handle
     * @param sharedStreamId  the shared stream this consumer attaches to, or {@code 0} for an
     *                        unshared per-stream window
     * @return the credit handle for the stream
     */
    BudgetCredit supplyCredit(
        long streamId,
        long sharedStreamId);

    /**
     * Returns the per-thread write buffer for staging outbound frames before sending.
     * The buffer is exclusively owned by this thread.
     *
     * @return the mutable write buffer
     */
    MutableDirectBufferEx writeBuffer();

    /**
     * Returns the per-thread write buffer registered under the given name, with the same
     * capacity as the default {@link #writeBuffer() write buffer} and backed by native memory.
     * <p>
     * Every caller on this thread that asks for the same name receives the same buffer, so the
     * contents are only valid until the next call that can write to a buffer of that name, and
     * must not be retained across calls. Use distinct names for buffers whose lifetimes overlap.
     * The buffer is exclusively owned by this thread.
     *
     * @param name  the name identifying the buffer
     *
     * @return the mutable write buffer registered under the name
     */
    default MutableDirectBufferEx writeBuffer(
        String name)
    {
        return new UnsafeBufferEx(ByteBuffer.allocateDirect(writeBuffer().capacity())).asNative();
    }

    /**
     * Returns the shared {@link BufferPool} for this thread, used to temporarily hold
     * partial payloads that cannot be forwarded immediately.
     *
     * @return the buffer pool
     */
    BufferPool bufferPool();

    /**
     * Returns a {@link java.util.function.LongSupplier} that reads the current value of the
     * counter metric identified by {@code (bindingId, metricId, attributesId)}.
     *
     * @param bindingId     the namespaced binding id
     * @param metricId      the metric label id
     * @param attributesId  the attributes label id
     * @return a supplier reading the counter value
     */
    LongSupplier supplyCounter(
        long bindingId,
        int metricId,
        int attributesId);

    /**
     * Returns a {@link java.util.function.LongSupplier} that reads the current value of the
     * gauge metric identified by {@code (bindingId, metricId, attributesId)}.
     *
     * @param bindingId     the namespaced binding id
     * @param metricId      the metric label id
     * @param attributesId  the attributes label id
     * @return a supplier reading the gauge value
     */
    LongSupplier supplyGauge(
        long bindingId,
        int metricId,
        int attributesId);

    /**
     * Returns an array of {@link java.util.function.LongSupplier}s, one per histogram bucket,
     * for the histogram metric identified by {@code (bindingId, metricId, attributesId)}.
     *
     * @param bindingId     the namespaced binding id
     * @param metricId      the metric label id
     * @param attributesId  the attributes label id
     * @return an array of bucket value suppliers
     */
    LongSupplier[] supplyHistogram(
        long bindingId,
        int metricId,
        int attributesId);

    /**
     * Returns the {@link MessageConsumer} to which frames that cannot be routed should be
     * delivered, allowing them to be counted or logged as dropped.
     *
     * @return the dropped-frame handler
     */
    MessageConsumer droppedFrameHandler();

    /**
     * Returns the I/O thread index that owns the given stream id, used when a plugin needs
     * to dispatch work to the thread responsible for a particular stream.
     *
     * @param streamId  the stream id to look up
     * @return the owning thread index
     */
    int supplyClientIndex(
        long streamId);

    /**
     * Resolves a hostname to its {@link java.net.InetAddress} array, using the engine's
     * configured DNS resolver.
     *
     * @param host  the hostname to resolve
     * @return the resolved addresses, or an empty array if resolution fails
     */
    InetAddress[] resolveHost(
        String host);

    /**
     * Returns a {@link PollerKey} wrapping the given NIO channel, registering it with this
     * thread's I/O poller for event notifications.
     *
     * @param channel  the NIO channel to register
     * @return the poller key for the channel
     */
    PollerKey supplyPollerKey(
        SelectableChannel channel);

    /**
     * Returns the namespaced binding id for the given namespace and binding configuration pair.
     *
     * @param namespace  the namespace configuration
     * @param binding    the binding configuration
     * @return the combined namespaced binding id
     */
    long supplyBindingId(
        NamespaceConfig namespace,
        BindingConfig binding);

    /**
     * Resolves the namespace name component of a namespaced id.
     *
     * @param namespacedId  the namespaced id
     * @return the namespace name string
     */
    String supplyNamespace(
        long namespacedId);

    /**
     * Resolves the local (binding) name component of a namespaced id.
     *
     * @param namespacedId  the namespaced id
     * @return the local name string
     */
    String supplyLocalName(
        long namespacedId);

    /**
     * Resolves the fully-qualified name ({@code namespace.localName}) for a namespaced id.
     *
     * @param namespacedId  the namespaced id
     * @return the qualified name string
     */
    String supplyQName(
        long namespacedId);

    /**
     * Resolves an event type name to its integer event id, registering it if necessary.
     *
     * @param name  the event type name
     * @return the integer event id
     */
    int supplyEventId(
        String name);

    /**
     * Resolves an integer event id back to its event type name.
     *
     * @param eventId  the event id
     * @return the event type name
     */
    String supplyEventName(
        int eventId);

    /**
     * Returns the engine-wide {@link BindingHandler} stream factory, used by bindings to
     * open new streams to other bindings by routing id.
     *
     * @return the stream factory
     */
    BindingHandler streamFactory();

    /**
     * Returns the {@link GuardHandler} for the given guard id, previously registered via
     * the guard's {@link GuardContext}.
     *
     * @param guardId  the guard id
     * @return the guard handler, or {@code null} if not found
     */
    GuardHandler supplyGuard(
        long guardId);

    /**
     * Returns the {@link GuardHandler} that issued the given authorization, when it was
     * issued by {@link #supplyAuthorizedId(long)}, including by another worker.
     * <p>
     * The handler returned is this worker's handler for the issuing guard.
     * </p>
     *
     * @param authorization  the authorization context id
     * @return the guard handler, or {@code null} if the authorization is
     *         {@link GuardHandler#NOT_AUTHORIZED}, {@link GuardHandler#NEEDS_PREAUTHORIZE},
     *         was not issued with a guard id, or its guard is no longer configured
     */
    GuardHandler supplyGuardByAuthorization(
        long authorization);

    /**
     * Returns the {@link StoreHandler} for the given store id, previously registered via
     * the store's {@link io.aklivity.zilla.runtime.engine.store.StoreContext}.
     *
     * @param storeId  the store id
     * @return the store handler, or {@code null} if not found
     */
    StoreHandler supplyStore(
        long storeId);

    /**
     * Returns the {@link VaultHandler} for the given vault id.
     *
     * @param vaultId  the vault id
     * @return the vault handler, or {@code null} if not found
     */
    VaultHandler supplyVault(
        long vaultId);

    /**
     * Returns the {@link CatalogHandler} for the given catalog id.
     *
     * @param catalogId  the catalog id
     * @return the catalog handler, or {@code null} if not found
     */
    CatalogHandler supplyCatalog(
        long catalogId);

    /**
     * Returns the {@link EmbeddingHandler} for the given embedding id.
     *
     * @param embeddingId  the embedding id
     * @return the embedding handler, or {@code null} if not found
     */
    EmbeddingHandler supplyEmbedding(
        long embeddingId);

    /**
     * Returns the {@link ClassifierHandler} for the given classifier id.
     *
     * @param classifierId  the classifier id
     * @return the classifier handler, or {@code null} if not found
     */
    ClassifierHandler supplyClassifier(
        long classifierId);

    /**
     * Returns a {@link ModelHandler} that vends per-stream decode and encode pipelines for the
     * given model configuration, or {@code null} if no model is configured.
     *
     * @param config  the model configuration
     * @return the model handler, or {@code null}
     */
    ModelHandler supplyModel(
        ModelConfig config);

    /**
     * Returns a {@link LongConsumer} that adjusts this worker's utilization gauge by each
     * accepted delta.
     *
     * @return the utilization metric writer
     */
    LongConsumer supplyUtilizationMetric();

    /**
     * Returns a {@link LongConsumer} that adds each accepted delta to this worker's counter of
     * utilization handed to another worker.
     *
     * @return the rebalanced metric writer
     */
    LongConsumer supplyRebalancedMetric();

    /**
     * Resolves a path string relative to the engine's configured data directory.
     *
     * @param location  the relative or absolute path string
     * @return the resolved absolute {@link java.nio.file.Path}
     */
    Path resolvePath(
        String location);

    /**
     * Resolves a path string relative to the engine's local (working) directory.
     *
     * @param location  the relative or absolute path string
     * @return the resolved absolute {@link java.nio.file.Path}
     */
    Path resolveLocalPath(
            String location);

    /**
     * Resolves a metric name to its {@link Metric} descriptor.
     *
     * @param name  the fully-qualified metric name (e.g., {@code "http.request.size"})
     * @return the {@link Metric} descriptor, or {@code null} if not found
     */
    Metric resolveMetric(
        String name);

    /**
     * Notifies the engine that an exporter has been attached and is ready to consume events.
     *
     * @param exporterId  the exporter id
     */
    void onExporterAttached(
        long exporterId);

    /**
     * Notifies the engine that an exporter has been detached and should no longer receive events.
     *
     * @param exporterId  the exporter id
     */
    void onExporterDetached(
        long exporterId);

    /**
     * Returns a {@link LongConsumer} that writes a metric value for the given binding, metric,
     * and attributes, using the appropriate recording mechanism for the metric's kind.
     * <p>
     * Counter and gauge writers add each accepted value to the current value, so a gauge is
     * adjusted by deltas, such as {@code +1} and {@code -1}; histogram writers record each
     * accepted value as a sample.
     * </p>
     *
     * @param kind          the metric kind (counter, gauge, or histogram)
     * @param bindingId     the namespaced binding id
     * @param metricId      the metric label id
     * @param attributesId  the attributes label id encoding user-defined dimensions
     * @param bindingKind   the binding's own kind (server, client, etc.), captured once at record-creation
     *                      time so it remains available even if the binding's namespace is later detached
     *                      or replaced; {@code null} when the metric is not tied to a specific binding
     * @return a consumer that records metric values
     */
    LongConsumer supplyMetricWriter(
        Metric.Kind kind,
        long bindingId,
        int metricId,
        int attributesId,
        KindConfig bindingKind);

    /**
     * Returns a {@link MessageConsumer} for writing structured event frames to the engine's
     * event ring buffer, to be consumed by attached exporters.
     *
     * @return the event writer
     */
    MessageConsumer supplyEventWriter();

    /**
     * Returns a {@link MessageReader} for reading structured event frames from the engine's
     * event ring buffer.
     *
     * @return the event reader
     */
    MessageReader supplyEventReader();

    /**
     * Returns the engine's configured {@link java.time.Clock}, used for consistent time
     * measurements across all components on this thread.
     *
     * @return the clock
     */
    Clock clock();

    /**
     * Dispatches a task for execution on this worker.
     * <p>
     * The task runs <em>strictly later</em> than this call returns — never inline on the
     * calling stack — so a caller deferring work by one tick can rely on it. SPI contracts
     * that promise asynchronous completion, such as {@code StoreHandler} and the async
     * {@code GuardHandler.reauthorize}, are built on that guarantee.
     * </p>
     * <p>
     * There is deliberately no default: running the task inline is a legitimate choice for
     * a harness that has no event loop to defer onto, but it breaks those contracts, so an
     * implementation has to state which it provides rather than inherit one silently.
     * </p>
     *
     * @param task  the task to execute
     */
    void dispatch(
        Runnable task);
}
