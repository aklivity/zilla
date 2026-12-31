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
package io.aklivity.zilla.runtime.engine.test.internal.binding;

import static io.aklivity.zilla.config.engine.test.internal.binding.config.TestBindingOptionsConfigAdapter.DEFAULT_ASSERTION_SCHEMA;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.guard.GuardHandler.MASK_AUTHORIZED;
import static io.aklivity.zilla.runtime.engine.guard.GuardHandler.NEEDS_PREAUTHORIZE;
import static io.aklivity.zilla.runtime.engine.guard.GuardHandler.NOT_AUTHORIZED;
import static io.aklivity.zilla.runtime.engine.util.Flags.FIN;
import static io.aklivity.zilla.runtime.engine.util.Flags.INIT;
import static io.aklivity.zilla.runtime.engine.util.Flags.NONE;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasFin;
import static io.aklivity.zilla.runtime.engine.util.Flags.hasInit;
import static java.util.Collections.emptyList;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.LongConsumer;

import org.agrona.collections.Long2LongCounterMap;
import org.agrona.collections.Long2ObjectHashMap;
import org.agrona.collections.MutableBoolean;
import org.agrona.collections.MutableInteger;

import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.config.engine.CatalogedConfig;
import io.aklivity.zilla.config.engine.GuardedConfig;
import io.aklivity.zilla.config.engine.SchemaConfig;
import io.aklivity.zilla.config.engine.test.internal.binding.config.TestAuthorizationConfig;
import io.aklivity.zilla.config.engine.test.internal.binding.config.TestBindingConfig;
import io.aklivity.zilla.config.engine.test.internal.binding.config.TestBindingOptionsConfig;
import io.aklivity.zilla.config.engine.test.internal.binding.config.TestBindingOptionsConfig.CatalogAssertion;
import io.aklivity.zilla.config.engine.test.internal.binding.config.TestBindingOptionsConfig.Event;
import io.aklivity.zilla.config.engine.test.internal.binding.config.TestBindingOptionsConfig.StoreAssertion;
import io.aklivity.zilla.config.engine.test.internal.binding.config.TestRouteConfig;
import io.aklivity.zilla.config.engine.test.internal.binding.config.TestSessionConfig;
import io.aklivity.zilla.config.engine.test.internal.binding.config.TestSessionConfig.Challenge;
import io.aklivity.zilla.config.engine.test.internal.binding.config.TestSessionConfig.Reauthorization;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.common.json.JsonStrings;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.catalog.CatalogHandler;
import io.aklivity.zilla.runtime.engine.classifier.ClassifierHandler;
import io.aklivity.zilla.runtime.engine.classifier.Detector;
import io.aklivity.zilla.runtime.engine.embedding.EmbeddingHandler;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler.CompletionCallback;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler.LongCompletionCallback;
import io.aklivity.zilla.runtime.engine.limit.RouteAdmission;
import io.aklivity.zilla.runtime.engine.limit.RouteLimiter;
import io.aklivity.zilla.runtime.engine.limit.RoutePermit;
import io.aklivity.zilla.runtime.engine.metrics.Metric;
import io.aklivity.zilla.runtime.engine.model.ModelEnvelope;
import io.aklivity.zilla.runtime.engine.model.ModelHandler;
import io.aklivity.zilla.runtime.engine.model.ModelPipeline;
import io.aklivity.zilla.runtime.engine.model.ModelPipelineResult;
import io.aklivity.zilla.runtime.engine.model.ModelStatus;
import io.aklivity.zilla.runtime.engine.model.ModelTransform;
import io.aklivity.zilla.runtime.engine.namespace.NamespacedId;
import io.aklivity.zilla.runtime.engine.security.Trusted;
import io.aklivity.zilla.runtime.engine.store.StoreHandler;
import io.aklivity.zilla.runtime.engine.store.StoreHandler.Expiration;
import io.aklivity.zilla.runtime.engine.test.internal.event.TestEventContext;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.OctetsFW;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.stream.AbortFW;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.stream.BeginFW;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.stream.ChallengeFW;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.stream.DataFW;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.stream.EndFW;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.stream.FlushFW;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.stream.ResetFW;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.stream.TestDataExFW;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.stream.TestEnvelopeValueFW;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.stream.WindowFW;
import io.aklivity.zilla.runtime.engine.vault.SecretKeyManager;
import io.aklivity.zilla.runtime.engine.vault.SecretKeyManagerFactory;
import io.aklivity.zilla.runtime.engine.vault.VaultHandler;

final class TestBindingFactory implements BindingHandler
{
    private static final String MODE_BEGIN_END = "begin.end";
    private static final int DATA_FRAME_HEADER_SIZE = 85;
    private static final List<String> EMPTY_ROLES = emptyList();

    private final BeginFW beginRO = new BeginFW();
    private final BeginFW.Builder beginRW = new BeginFW.Builder();

    private final DataFW dataRO = new DataFW();
    private final DataFW.Builder dataRW = new DataFW.Builder();

    private final EndFW endRO = new EndFW();
    private final EndFW.Builder endRW = new EndFW.Builder();

    private final AbortFW abortRO = new AbortFW();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();

    private final FlushFW flushRO = new FlushFW();
    private final FlushFW.Builder flushRW = new FlushFW.Builder();

    private final ResetFW resetRO = new ResetFW();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();

    private final WindowFW windowRO = new WindowFW();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();

    private final ChallengeFW challengeRO = new ChallengeFW();
    private final ChallengeFW.Builder challengeRW = new ChallengeFW.Builder();

    private final OctetsFW octetsRO = new OctetsFW();
    private final OctetsFW envelopeExtRO = new OctetsFW();

    private final TestDataExFW testDataExRO = new TestDataExFW();
    private final TestDataExFW.Builder testDataExRW = new TestDataExFW.Builder();
    private final MutableDirectBufferEx testDataExBuffer = new UnsafeBufferEx(new byte[1024 * 8]);

    private final Configuration config;
    private final EngineContext context;
    private final TestEventContext event;
    private final Long2ObjectHashMap<TestBindingConfig> bindings;
    private final Long2ObjectHashMap<TestBindingResources> resourcesById;
    private final Long2LongCounterMap deferrals = new Long2LongCounterMap(0L);
    private final BufferPool decodePool;
    private final BufferPool encodePool;
    private final int decodeMax;
    private final int transformMax;
    private final int testTypeId;

    private List<ModelHandler> valueModels;
    private TestBindingOptionsConfig.PipelineAssertion pipelineAssertion;
    private String schema;
    private String mode;
    private SchemaConfig catalog;
    private List<CatalogHandler> catalogs;
    private List<CatalogAssertion> catalogAssertions;
    private List<Event> events;
    private int eventIndex;
    private StoreHandler store;
    private final Long2ObjectHashMap<RouteLimiter> limitersByRouteId = new Long2ObjectHashMap<>();
    private List<StoreAssertion> storeAssertions;
    private EmbeddingHandler embedding;
    private ClassifierHandler classifier;
    private List<TestBindingOptionsConfig.EnvelopeValue> envelopeBootstrap;
    private List<TestBindingOptionsConfig.EnvelopeAssertion> envelopeAssertions;
    private final Map<String, String> heldLockTokens = new HashMap<>();

    TestBindingFactory(
        Configuration config,
        EngineContext context)
    {
        this.config = config;
        this.context = context;
        this.event = new TestEventContext(context);
        this.bindings = new Long2ObjectHashMap<>();
        this.resourcesById = new Long2ObjectHashMap<>();
        this.decodePool = context.bufferPool();
        this.encodePool = decodePool.duplicate();
        this.decodeMax = decodePool.slotCapacity();
        this.transformMax = Math.min(context.writeBuffer().capacity() - DATA_FRAME_HEADER_SIZE, decodeMax);
        this.testTypeId = context.supplyTypeId(TestBinding.NAME);
    }

    public void attach(
        BindingConfig binding)
    {
        TestBindingConfig config = new TestBindingConfig(binding);
        bindings.put(binding.id, config);

        for (TestRouteConfig route : config.routes)
        {
            RouteLimiter limiter = context.supplyLimiter(binding.id, route.config);
            if (limiter != null)
            {
                limitersByRouteId.put(route.id, limiter);
            }
        }

        TestBindingOptionsConfig options = (TestBindingOptionsConfig) binding.options;
        if (options != null)
        {
            int namespaceId = NamespacedId.namespaceId(binding.id);

            if (options.values != null)
            {
                this.valueModels = options.values.stream().map(context::supplyModel).toList();
            }
            else if (options.value != null)
            {
                this.valueModels = List.of(context.supplyModel(options.value));
            }

            this.pipelineAssertion = options.pipelineAssertion;

            this.schema = options.schema;
            this.mode = options.mode;

            if (options.cataloged != null)
            {
                this.catalog = !options.cataloged.isEmpty() ? options.cataloged.get(0).schemas.get(0) : null;
                this.catalogs = new LinkedList<>();
                for (CatalogedConfig catalog : options.cataloged)
                {
                    int catalogId = context.supplyTypeId(catalog.name);
                    final CatalogHandler handler = context.supplyCatalog(NamespacedId.id(namespaceId, catalogId));
                    catalogs.add(handler);
                }
                this.catalogAssertions = options.catalogAssertions != null && !options.catalogAssertions.isEmpty() ?
                    options.catalogAssertions.get(0).assertions : null;
            }

            resourcesById.put(binding.id, newResources(binding, options, namespaceId));

            this.events = options.events;

            this.envelopeBootstrap = options.envelope;
            this.envelopeAssertions = options.envelopeAssertions;

            if (options.store != null)
            {
                int storeId = context.supplyTypeId(options.store);
                this.store = context.supplyStore(NamespacedId.id(namespaceId, storeId));
                this.storeAssertions = options.storeAssertions != null && !options.storeAssertions.isEmpty() ?
                    options.storeAssertions.get(0).assertions : null;
                if (this.store != null && this.storeAssertions == null)
                {
                    final Thread dispatchThread = Thread.currentThread();
                    final MutableBoolean callbackFired = new MutableBoolean();
                    this.store.putIfAbsent("init", "", null, v ->
                    {
                        if (Thread.currentThread() != dispatchThread || callbackFired.value)
                        {
                            throw new IllegalStateException("store contract violation");
                        }
                        callbackFired.value = true;
                    });
                    if (callbackFired.value)
                    {
                        // store contract: callback must fire strictly later than the call
                        throw new IllegalStateException("store contract violation: sync callback");
                    }
                }
            }

            if (options.embedding != null)
            {
                int embeddingId = context.supplyTypeId(options.embedding);
                this.embedding = context.supplyEmbedding(NamespacedId.id(namespaceId, embeddingId));
                if (this.embedding != null)
                {
                    final Thread dispatchThread = Thread.currentThread();
                    final MutableBoolean callbackFired = new MutableBoolean();
                    this.embedding.embed(0L, binding.id, 0L, List.of("init"), new EmbeddingHandler.CompletionCallback()
                    {
                        @Override
                        public void completed(
                            long contextId,
                            float[][] results)
                        {
                            if (Thread.currentThread() != dispatchThread || callbackFired.value)
                            {
                                throw new IllegalStateException("embedding contract violation");
                            }
                            callbackFired.value = true;
                        }

                        @Override
                        public void failed(
                            long contextId,
                            Throwable ex)
                        {
                            throw new IllegalStateException("embedding contract violation", ex);
                        }
                    });
                    if (callbackFired.value)
                    {
                        // embedding contract: callback must fire strictly later than the call
                        throw new IllegalStateException("embedding contract violation: sync callback");
                    }
                }
            }

            if (options.classifier != null)
            {
                int classifierId = context.supplyTypeId(options.classifier);
                this.classifier = context.supplyClassifier(NamespacedId.id(namespaceId, classifierId));
                if (this.classifier != null)
                {
                    final Thread dispatchThread = Thread.currentThread();
                    final MutableInteger callbacksFired = new MutableInteger();
                    final Detector detector = this.classifier.initDetector(List.of("secret"));
                    final Detector.CompletionCallback completion = new Detector.CompletionCallback()
                    {
                        @Override
                        public void completed(
                            long contextId,
                            boolean detected,
                            int retained)
                        {
                            if (Thread.currentThread() != dispatchThread || detected != (contextId == 1L) || retained != 0)
                            {
                                throw new IllegalStateException("classifier contract violation");
                            }
                            callbacksFired.value++;
                        }

                        @Override
                        public void failed(
                            long contextId,
                            Throwable ex)
                        {
                            throw new IllegalStateException("classifier contract violation", ex);
                        }
                    };
                    detector.detect(0L, binding.id, 0L, "init", completion);
                    detector.detect(0L, binding.id, 1L, "init secret", completion);
                    if (callbacksFired.value != 0)
                    {
                        // classifier contract: callback must fire strictly later than the call
                        throw new IllegalStateException("classifier contract violation: sync callback");
                    }
                }
            }

            if (options.metrics != null && !options.metrics.isEmpty())
            {
                for (TestBindingOptionsConfig.Metric metric : options.metrics)
                {
                    int metricId = context.supplyTypeId(metric.name);
                    int attributesId = 0;

                    LongConsumer writer = context.supplyMetricWriter(Metric.Kind.valueOf(metric.kind.toUpperCase()),
                        binding.id, metricId, attributesId, null);

                    writer.accept(metric.values[context.index()]);
                }
            }
        }
    }

    private TestBindingResources newResources(
        BindingConfig binding,
        TestBindingOptionsConfig options,
        int namespaceId)
    {
        final TestAuthorizationConfig authorization = options.authorization;

        GuardHandler guard = null;
        if (authorization != null)
        {
            int guardId = context.supplyTypeId(authorization.name);
            guard = context.supplyGuard(NamespacedId.id(namespaceId, guardId));
        }

        VaultHandler vault = null;
        if (binding.vault != null)
        {
            vault = context.supplyVault(binding.vaultId);
        }

        return authorization != null || vault != null
            ? new TestBindingResources(
                guard,
                authorization != null ? authorization.credentials : null,
                authorization != null ? authorization.callback : null,
                authorization != null ? authorization.callbackParams : null,
                authorization != null ? authorization.expectIdentity : null,
                authorization != null ? authorization.expectCredentials : null,
                authorization != null ? authorization.attributes : null,
                authorization != null && authorization.releaseOnEnd,
                authorization != null ? authorization.session : null,
                vault,
                vault != null ? options.vaultAssertion : null)
            : TestBindingResources.NONE;
    }

    public void detach(
        BindingConfig binding)
    {
        bindings.remove(binding.id);
        resourcesById.remove(binding.id);
    }

    @Override
    public MessageConsumer newStream(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length,
        MessageConsumer source)
    {
        BeginFW begin = beginRO.wrap(buffer, index, index + length);
        long originId = begin.originId();
        long routedId = begin.routedId();
        long initialId = begin.streamId();
        long replyId = initialId ^ 1L;

        MessageConsumer newStream =  null;

        TestBindingConfig binding = bindings.get(routedId);
        if (binding != null && binding.defer > 0)
        {
            if (deferrals.incrementAndGet(initialId) <= binding.defer)
            {
                return DEFERRED;
            }

            deferrals.remove(initialId);
        }
        TestBindingResources resources = resourcesById.getOrDefault(routedId, TestBindingResources.NONE);

        if (resources.guard == null)
        {
            long authorization = begin.authorization();
            TestRouteConfig route = binding != null ? binding.resolve(authorization) : null;
            if (route != null)
            {
                // a limited route has no target until its limits admit the stream
                long resolvedId = limitersByRouteId.containsKey(route.id) ? 0L : route.id;
                newStream = new TestSource(source, originId, routedId, initialId, replyId, resolvedId, authorization)::onMessage;
            }
        }
        else
        {
            TestSource deferred = new TestSource(source, originId, routedId, initialId, replyId, 0L, NOT_AUTHORIZED);
            newStream = deferred::onMessage;
        }

        return newStream;
    }

    private ModelPipeline supplyEncoder(
        TestModelEnvelope envelope,
        Runnable resumed)
    {
        ModelPipeline pipeline = null;

        if (valueModels != null)
        {
            for (ModelHandler model : valueModels)
            {
                final ModelPipeline stage = model.supplyEncoder(envelope, ModelTransform.NONE, resumed);
                pipeline = pipeline != null ? pipeline.andThen(stage) : stage;
            }
        }

        return pipeline;
    }

    private ModelPipeline supplyDecoder(
        TestModelEnvelope envelope,
        Runnable resumed)
    {
        ModelPipeline pipeline = null;

        if (valueModels != null)
        {
            for (ModelHandler model : valueModels)
            {
                final ModelPipeline stage = model.supplyDecoder(envelope, ModelTransform.NONE, resumed);
                pipeline = pipeline != null ? pipeline.andThen(stage) : stage;
            }
        }

        return pipeline;
    }

    private static boolean assertPipeline(
        ModelPipeline pipeline,
        TestBindingOptionsConfig.PipelineExpectation expectation)
    {
        return expectation == null ||
            pipeline != null &&
            (expectation.identity == null || expectation.identity == pipeline.identity()) &&
            (expectation.deterministic == null || expectation.deterministic == pipeline.deterministic());
    }

    private static OctetsFW copyOf(
        OctetsFW extension)
    {
        byte[] bytes = new byte[extension.sizeof()];
        extension.buffer().getBytes(extension.offset(), bytes);
        return new OctetsFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
    }

    private static String buildCallbackResponse(
        String callbackUri,
        String preauthorizeUrl,
        Map<String, String> additionalParams)
    {
        StringBuilder builder = new StringBuilder(callbackUri);
        boolean hasParams = callbackUri.indexOf('?') >= 0;
        int q = preauthorizeUrl.indexOf('?');
        if (q >= 0 && q + 1 < preauthorizeUrl.length())
        {
            builder.append(hasParams ? '&' : '?');
            builder.append(preauthorizeUrl, q + 1, preauthorizeUrl.length());
            hasParams = true;
        }
        if (additionalParams != null)
        {
            for (Map.Entry<String, String> entry : additionalParams.entrySet())
            {
                builder.append(hasParams ? '&' : '?');
                builder.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8));
                builder.append('=');
                builder.append(URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
                hasParams = true;
            }
        }
        return builder.toString();
    }

    private void receiveEnvelope(
        TestModelEnvelope envelope,
        OctetsFW extension)
    {
        final TestDataExFW dataEx = testDataExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit());
        if (dataEx != null)
        {
            dataEx.values().forEach(value -> receiveEnvelopeValue(envelope, value));
        }
    }

    private void receiveEnvelopeValue(
        TestModelEnvelope envelope,
        TestEnvelopeValueFW value)
    {
        OctetsFW bytes = value.value();
        if (bytes != null)
        {
            envelope.set(value.name().asString(), new UnsafeBufferEx(bytes.buffer(), bytes.offset(), bytes.sizeof()));
        }
    }

    private DirectBufferEx copyExtension(
        OctetsFW extension)
    {
        DirectBufferEx copy = null;
        if (extension.sizeof() > 0)
        {
            byte[] bytes = new byte[extension.sizeof()];
            extension.buffer().getBytes(extension.offset(), bytes);
            copy = new UnsafeBufferEx(bytes);
        }
        return copy;
    }

    private DirectBufferEx buildEnvelopeExtension(
        TestModelEnvelope envelope)
    {
        testDataExRW.wrap(testDataExBuffer, 0, testDataExBuffer.capacity());
        testDataExRW.typeId(testTypeId);
        envelope.values.forEach((name, values) -> values.forEach(value ->
            testDataExRW.valuesItem(v -> v.name(name)
                                          .length(value.length)
                                          .value(new UnsafeBufferEx(value), 0, value.length))));

        TestDataExFW dataEx = testDataExRW.build();
        byte[] copy = new byte[dataEx.sizeof()];
        dataEx.buffer().getBytes(dataEx.offset(), copy);
        return new UnsafeBufferEx(copy);
    }

    // Pre-populates a value model's envelope from configured bootstrap values, ahead of any wire-carried
    // or transform-set value, so a decode-direction transform can be exercised against known out-of-value
    // metadata without first driving an encode-direction transform to produce it.
    private void seedEnvelope(
        TestModelEnvelope envelope)
    {
        if (envelopeBootstrap != null)
        {
            for (TestBindingOptionsConfig.EnvelopeValue seed : envelopeBootstrap)
            {
                byte[] bytes = seed.bytes != null ? seed.bytes : seed.value.getBytes(StandardCharsets.UTF_8);
                envelope.set(seed.name, new UnsafeBufferEx(bytes));
            }
        }
    }

    // Verifies a value model's envelope against configured expectations once its transform completes,
    // returning false on the first mismatch. Checking presence/value by name (rather than literal wire
    // bytes) is what makes this usable against non-deterministic transform output (e.g. a randomly-IV'd
    // ciphertext), unlike a k3po script's own read assertions.
    private boolean assertEnvelope(
        TestModelEnvelope envelope)
    {
        boolean asserted = true;
        if (envelopeAssertions != null)
        {
            for (int i = 0; asserted && i < envelopeAssertions.size(); i++)
            {
                TestBindingOptionsConfig.EnvelopeAssertion assertion = envelopeAssertions.get(i);
                if (envelope.count(assertion.name) == 0)
                {
                    asserted = false;
                }
                else if (assertion.hasValue)
                {
                    DirectBufferEx actual = envelope.get(assertion.name, 0);
                    String actualValue = actual.getStringWithoutLengthUtf8(0, actual.capacity());
                    asserted = assertion.value.equals(actualValue);
                }
            }
        }
        return asserted;
    }

    // Backs the ModelEnvelope supplied to the value model's encoder/decoder pipeline for one direction of
    // one stream. Values arriving on a DATA frame's TestDataEx extension are received into it before the
    // model transform runs (readable via get()/count()); values the model transform adds via set() during
    // that same call become visible on the outgoing DATA frame's extension once the call completes. Absent
    // any wire extension and any model set() call, it stays empty and behaves exactly like ModelEnvelope.NONE.
    private static final class TestModelEnvelope implements ModelEnvelope
    {
        private final Map<String, List<byte[]>> values = new LinkedHashMap<>();

        @Override
        public int count(
            String name)
        {
            List<byte[]> named = values.get(name);
            return named != null ? named.size() : 0;
        }

        @Override
        public DirectBufferEx get(
            String name,
            int index)
        {
            List<byte[]> named = values.get(name);
            return named != null && index < named.size() ? new UnsafeBufferEx(named.get(index)) : null;
        }

        @Override
        public void set(
            String name,
            DirectBufferEx value)
        {
            byte[] copy = new byte[value.capacity()];
            value.getBytes(0, copy);
            values.computeIfAbsent(name, n -> new ArrayList<>()).add(copy);
        }

        private boolean isEmpty()
        {
            return values.isEmpty();
        }
    }

    private final class TestSource
    {
        private final MessageConsumer source;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final TestBindingResources resources;

        private long authorization;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private long initialBud;
        private int initialPad;
        private int initialCap;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;
        private long replyBud;
        private int replyCap;

        private int state;
        private TestTarget target;
        private long pendingTraceId;
        private OctetsFW pendingExtension;
        private OctetsFW pendingEndExtension;
        private boolean storeAssertionsStarted;
        private final ModelPipeline pipeline;
        private final boolean encodeAsserted;
        private final MutableDirectBufferEx initialBuffer;

        private int decodeSlot = NO_SLOT;
        private int decodeSlotOffset;

        private int encodeSlot = NO_SLOT;
        private int encodeSlotOffset;
        private long encodeSlotTraceId;
        private boolean encodeSlotFin;
        private boolean replyStarted;
        private final TestModelEnvelope envelope;
        private DirectBufferEx replyEnvelopeExt;
        private long suspendedTraceId;
        private long suspendedAuthorization;
        private boolean awaitingResume;
        private long pendingEndTraceId = -1L;
        private long pendingAbortTraceId = -1L;

        private TestSource(
            MessageConsumer source,
            long originId,
            long routedId,
            long initialId,
            long replyId,
            long resolvedId,
            long authorization)
        {
            this.source = source;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = replyId;
            this.resources = resourcesById.getOrDefault(routedId, TestBindingResources.NONE);
            this.authorization = authorization;
            this.target = resolvedId != 0L ? new TestTarget(routedId, resolvedId, authorization) : null;
            this.envelope = valueModels != null ? new TestModelEnvelope() : null;
            if (envelope != null)
            {
                seedEnvelope(envelope);
            }
            this.pipeline = supplyEncoder(envelope, this::onInitialResumed);
            this.encodeAsserted = assertPipeline(pipeline, pipelineAssertion != null ? pipelineAssertion.encode : null);
            this.initialBuffer = pipeline != null ? new UnsafeBufferEx(new byte[transformMax]) : null;
        }

        private void onInitialResumed()
        {
            transformInitial(suspendedTraceId, suspendedAuthorization, 0x00,
                decodePool.buffer(decodeSlot), 0);
            flushInitialWindow(suspendedTraceId);

            if (!awaitingResume)
            {
                if (pendingAbortTraceId != -1L)
                {
                    long traceId = pendingAbortTraceId;
                    pendingAbortTraceId = -1L;
                    target.doInitialAbort(traceId);
                    cleanupDecodeSlot();
                }
                else if (pendingEndTraceId != -1L)
                {
                    long traceId = pendingEndTraceId;
                    pendingEndTraceId = -1L;
                    if (verifyReleased(traceId))
                    {
                        target.doInitialEnd(traceId, null);
                    }
                    cleanupDecodeSlot();
                }
            }
        }

        private void doAuthorize(
            long traceId,
            long authorization)
        {
            if (resources.guard == null || resources.credentials == null)
            {
                onAuthorized(traceId, authorization);
            }
            else
            {
                resources.guard.reauthorize(traceId, routedId, 0, resources.credentials, new LongCompletionCallback()
                {
                    @Override
                    public void completed(
                        long contextId,
                        long sessionId)
                    {
                        if (sessionId == NEEDS_PREAUTHORIZE && resources.callbackUri != null && !StreamState.initialClosed(state))
                        {
                            doPreauthorizeAndCallback(traceId, authorization);
                        }
                        else
                        {
                            onAuthorized(traceId, sessionId);
                        }
                    }

                    @Override
                    public void failed(
                        long contextId,
                        Throwable ex)
                    {
                        onAuthorized(traceId, NOT_AUTHORIZED);
                    }
                });
            }
        }

        private void doPreauthorizeAndCallback(
            long traceId,
            long authorization)
        {
            resources.guard.preauthorize(traceId, routedId, 0, authorization, resources.callbackUri,
                new CompletionCallback<String>()
                {
                    @Override
                    public void completed(
                        long contextId,
                        String url)
                    {
                        if (url == null)
                        {
                            onAuthorized(traceId, NOT_AUTHORIZED);
                        }
                        else
                        {
                            doCallback(traceId, url);
                        }
                    }

                    @Override
                    public void failed(
                        long contextId,
                        Throwable ex)
                    {
                        onAuthorized(traceId, NOT_AUTHORIZED);
                    }
                });
        }

        private void doCallback(
            long traceId,
            String url)
        {
            String callbackResponse = buildCallbackResponse(resources.callbackUri, url, resources.callbackParams);
            resources.guard.reauthorize(traceId, routedId, 0, callbackResponse, new LongCompletionCallback()
            {
                @Override
                public void completed(
                    long contextId,
                    long sessionId)
                {
                    onAuthorized(traceId, sessionId);
                }

                @Override
                public void failed(
                    long contextId,
                    Throwable ex)
                {
                    onAuthorized(traceId, NOT_AUTHORIZED);
                }
            });
        }

        private void onAuthorized(
            long traceId,
            long sessionId)
        {
            authorization = sessionId;

            if (StreamState.initialClosed(state))
            {
                releaseSession();
            }
            else
            {
                TestBindingConfig binding = bindings.get(routedId);
                // a route refused by its limits falls through to the next
                final RouteAdmission admission = new RouteAdmission();
                TestRouteConfig route = binding != null
                    ? binding.resolve(authorization, r -> admit(r, traceId, admission))
                    : null;
                if (route != null)
                {
                    final RoutePermit permit = admission.permit();
                    if (permit != null)
                    {
                        permit.release();
                    }
                    onAdmitted(traceId, route.id);
                }
                else
                {
                    onAuthRejected(traceId);
                }
            }
        }

        private boolean admit(
            TestRouteConfig route,
            long traceId,
            RouteAdmission admission)
        {
            final RouteLimiter limiter = limitersByRouteId.get(route.id);

            return limiter == null || admission.admit(limiter, traceId, authorization);
        }

        private void onAdmitted(
            long traceId,
            long resolvedId)
        {
            this.target = new TestTarget(routedId, resolvedId, authorization);
            if (authorizing())
            {
                runInitialBeginBody(pendingTraceId, pendingExtension);
                pendingExtension = null;

                if (StreamState.initialClosing(state) && !StreamState.initialClosed(state))
                {
                    replayInitialEnd();
                }
            }
        }

        private boolean authorizing()
        {
            return StreamState.initialOpening(state) &&
                !StreamState.initialOpened(state) &&
                !StreamState.initialClosed(state);
        }

        private void replayInitialEnd()
        {
            long traceId = pendingEndTraceId;
            pendingEndTraceId = -1L;

            releaseSession();

            if (verifyReleased(traceId))
            {
                target.doInitialEnd(traceId, pendingEndExtension);
            }

            pendingEndExtension = null;
            state = StreamState.closeInitial(state);
        }

        private void onAuthRejected(
            long traceId)
        {
            doInitialReset(traceId);
        }

        private void onMessage(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onInitialBegin(begin);
                break;
            case DataFW.TYPE_ID:
                DataFW data = dataRO.wrap(buffer, index, index + length);
                onInitialData(data);
                break;
            case EndFW.TYPE_ID:
                EndFW end = endRO.wrap(buffer, index, index + length);
                onInitialEnd(end);
                break;
            case AbortFW.TYPE_ID:
                AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onInitialAbort(abort);
                break;
            case FlushFW.TYPE_ID:
                FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onInitialFlush(flush);
                break;
            case ResetFW.TYPE_ID:
                ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onReplyReset(reset);
                break;
            case WindowFW.TYPE_ID:
                WindowFW window = windowRO.wrap(buffer, index, index + length);
                onReplyWindow(window);
                break;
            case ChallengeFW.TYPE_ID:
                ChallengeFW challenge = challengeRO.wrap(buffer, index, index + length);
                onReplyChallenge(challenge);
                break;
            }
        }

        private void onInitialBegin(
            BeginFW begin)
        {
            long traceId = begin.traceId();

            doAuthorize(traceId, begin.authorization());

            if (target != null)
            {
                runInitialBeginBody(traceId, begin.extension());
            }
            else if (!StreamState.initialClosed(state))
            {
                state = StreamState.openingInitial(state);
                pendingTraceId = traceId;
                pendingExtension = copyOf(begin.extension());
            }
        }

        private void runInitialBeginBody(
            long traceId,
            OctetsFW extension)
        {
            state = StreamState.openInitial(state);

            target.doInitialBegin(traceId, extension);

            if (MODE_BEGIN_END.equals(mode))
            {
                target.doInitialEnd(traceId, null);
            }

            if (!encodeAsserted || !target.decodeAsserted)
            {
                doInitialReset(traceId);
            }

            if (resources.vault != null && resources.vaultAssertion != null)
            {
                String key = resources.vaultAssertion.key;
                if (key != null)
                {
                    resources.vault.initKeys(List.of(key));
                }

                String signer = resources.vaultAssertion.signer;
                if (signer != null)
                {
                    resources.vault.initSigners(List.of(signer));
                }

                String trust = resources.vaultAssertion.trust;
                boolean trustcacerts = resources.vaultAssertion.trustcacerts;
                if (trust != null || trustcacerts)
                {
                    KeyStore cacerts = trustcacerts ? Trusted.cacerts(config) : null;
                    List<String> certRefs = trust != null ? List.of(trust) : emptyList();
                    resources.vault.initTrust(certRefs, cacerts);
                }

                String secretKey = resources.vaultAssertion.secretKey;
                String wrap = resources.vaultAssertion.wrap;
                if (secretKey != null && wrap != null && !roundTripsSecretKey(secretKey, wrap))
                {
                    doInitialReset(traceId);
                }
            }

            if (catalogs != null)
            {
                CatalogHandler handler = catalogs.get(0);
                if (catalogAssertions != null && !catalogAssertions.isEmpty())
                {
                    for (CatalogAssertion assertion : catalogAssertions)
                    {
                        try
                        {
                            Thread.sleep(assertion.delay);
                        }
                        catch (Exception ex)
                        {
                            throw new RuntimeException(ex);
                        }
                        if (catalog.subject != null && catalog.version != null)
                        {
                            int id = handler.resolve(catalog.subject, catalog.version);
                            if (id != assertion.id)
                            {
                                doInitialReset(traceId);
                            }
                            if (DEFAULT_ASSERTION_SCHEMA != assertion.schema)
                            {
                                String schema = handler.resolve(id);
                                if (!Objects.equals(assertion.schema, schema))
                                {
                                    doInitialReset(traceId);
                                }
                            }
                        }
                        else
                        {
                            String schema = handler.resolve(catalog.id);
                            if (assertion.schema == null && schema != null)
                            {
                                doInitialReset(traceId);
                            }
                            else if (assertion.schema != null && !assertion.schema.equals(schema))
                            {
                                doInitialReset(traceId);
                            }
                        }
                    }
                }
                else
                {
                    if (catalog.subject != null && schema == null)
                    {
                        handler.unregister(catalog.subject);
                    }
                    if (catalog.subject != null && schema != null)
                    {
                        handler.register(catalog.subject, schema);
                    }
                    else if (catalog.subject != null && catalog.version != null && schema != null)
                    {
                        handler.resolve(catalog.subject, catalog.version);
                    }
                    else
                    {
                        handler.resolve(catalog.id);
                    }
                }
            }

            if (resources.guard != null && resources.attributes != null && !resources.attributes.isEmpty())
            {
                for (Map.Entry<String, String> entry : resources.attributes.entrySet())
                {
                    if (!entry.getValue().equals(JsonStrings.asString(resources.guard.attribute(authorization, entry.getKey()))))
                    {
                        doInitialReset(traceId);
                    }
                }
            }

            if (resources.guard != null && resources.expectIdentity != null &&
                !resources.expectIdentity.equals(resources.guard.identity(authorization)))
            {
                doInitialReset(traceId);
            }

            if (resources.guard != null && resources.expectCredentials != null &&
                !resources.expectCredentials.equals(resources.guard.credentials(authorization)))
            {
                doInitialReset(traceId);
            }

            if (resources.guard != null && resources.session != null && !assertSession(traceId))
            {
                doInitialReset(traceId);
            }

            while (events != null && eventIndex < events.size())
            {
                Event e = events.get(eventIndex);
                event.connected(traceId, routedId, e.timestamp, e.message);
                eventIndex++;
            }
        }

        private boolean assertSession(
            long traceId)
        {
            boolean asserted = true;

            asserted &= resources.session.expiresAt == null ||
                resources.session.expiresAt == resources.guard.expiresAt(authorization);
            asserted &= resources.session.expiringAt == null ||
                resources.session.expiringAt == resources.guard.expiringAt(authorization);

            if (resources.session.challenges != null)
            {
                for (Challenge challenge : resources.session.challenges)
                {
                    asserted &= challenge.expect == resources.guard.challenge(authorization, challenge.at);
                }
            }

            if (resources.session.reauthorizations != null)
            {
                for (Reauthorization reauthorization : resources.session.reauthorizations)
                {
                    asserted &= assertReauthorization(traceId, reauthorization);
                }
            }

            if (resources.session.routeIdentity != null || resources.session.routeAttributes != null)
            {
                asserted &= assertRouteGuarded();
            }

            if (resources.session.unknown)
            {
                asserted &= assertUnknownSession(authorization + 1L) && assertUnknownSession(~authorization);
            }

            return asserted;
        }

        private boolean assertReauthorization(
            long traceId,
            Reauthorization reauthorization)
        {
            final long sessionId =
                resources.guard.reauthorize(traceId, routedId, reauthorization.context, reauthorization.credentials);

            final boolean resolved = switch (reauthorization.expect)
            {
            case TestSessionConfig.SAME -> sessionId == authorization;
            case TestSessionConfig.DIFFERENT -> sessionId != authorization && sessionId != NOT_AUTHORIZED;
            default -> sessionId == NOT_AUTHORIZED;
            };

            return resolved &&
                (reauthorization.expiresAt == null || reauthorization.expiresAt == resources.guard.expiresAt(sessionId));
        }

        private boolean assertRouteGuarded()
        {
            final TestBindingConfig binding = bindings.get(routedId);
            final TestRouteConfig route = binding != null ? binding.resolve(authorization) : null;
            final GuardedConfig guarded = route != null && !route.guarded.isEmpty() ? route.guarded.get(0) : null;

            boolean asserted = guarded != null;

            if (asserted && resources.session.routeIdentity != null)
            {
                asserted = resources.session.routeIdentity.equals(guarded.identity.apply(authorization));
            }

            if (asserted && resources.session.routeAttributes != null)
            {
                for (Map.Entry<String, String> entry : resources.session.routeAttributes.entrySet())
                {
                    asserted &= entry.getValue().equals(
                        JsonStrings.asString(guarded.attributes.apply(authorization, entry.getKey())));
                }
            }

            return asserted;
        }

        private boolean assertUnknownSession(
            long sessionId)
        {
            return resources.guard.identity(sessionId) == null &&
                resources.guard.attribute(sessionId, "unknown") == null &&
                resources.guard.credentials(sessionId) == null &&
                resources.guard.expiresAt(sessionId) == GuardHandler.EXPIRES_NEVER &&
                resources.guard.expiringAt(sessionId) == GuardHandler.EXPIRES_NEVER &&
                !resources.guard.challenge(sessionId, 0L) &&
                !resources.guard.verify(sessionId, EMPTY_ROLES);
        }

        private boolean roundTripsSecretKey(
            String secretKey,
            String wrap)
        {
            SecretKeyManagerFactory factory = resources.vault.initSecretKeys(List.of(secretKey));
            SecretKeyManager manager = factory != null ? factory.getSecretKeyManager() : null;
            boolean roundTripped = false;

            if (manager != null)
            {
                byte[] plaintext = wrap.getBytes(StandardCharsets.UTF_8);
                DirectBufferEx source = new UnsafeBufferEx(plaintext);
                MutableDirectBufferEx wrapped = new UnsafeBufferEx(new byte[256]);
                int wrappedLength = manager.wrap(secretKey, source, 0, source.capacity(), wrapped, 0);

                if (wrappedLength >= 0)
                {
                    MutableDirectBufferEx unwrapped = new UnsafeBufferEx(new byte[256]);
                    int unwrappedLength = manager.unwrap(wrapped, 0, wrappedLength, unwrapped, 0);

                    if (unwrappedLength == plaintext.length)
                    {
                        byte[] roundTrippedBytes = new byte[unwrappedLength];
                        unwrapped.getBytes(0, roundTrippedBytes);
                        roundTripped = Arrays.equals(plaintext, roundTrippedBytes);
                    }
                }
            }

            return roundTripped;
        }

        private void runStoreAssertions(
            long traceId)
        {
            if (storeAssertionsStarted || store == null || storeAssertions == null || storeAssertions.isEmpty())
            {
                return;
            }
            storeAssertionsStarted = true;
            runStoreAssertion(traceId, 0);
        }

        private void runStoreAssertion(
            long traceId,
            int index)
        {
            if (index >= storeAssertions.size())
            {
                // the chain advances only from inside each op's async completion, so reaching the
                // end means every completion has fired; emit an observable reply flush so the
                // script can gate on the whole chain having completed on the dispatch thread
                doReplyFlush(traceId, 0);
                return;
            }

            final StoreAssertion a = storeAssertions.get(index);

            if (a.delay > 0L)
            {
                try
                {
                    Thread.sleep(a.delay);
                }
                catch (InterruptedException ex)
                {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(ex);
                }
            }

            final Thread dispatchThread = Thread.currentThread();
            // returned guards the contract that the callback fires strictly later than the call;
            // fired guards against a duplicate callback
            final MutableBoolean returned = new MutableBoolean();
            final MutableBoolean fired = new MutableBoolean();
            // advance only from within the callback so a dependent op (renew/unlock) observes the
            // token delivered by a prior lock's asynchronous callback
            final Runnable next = () -> runStoreAssertion(traceId, index + 1);

            switch (a.keys != null ? a.op + ".keys" : a.op)
            {
            case "get.keys":
            case "delete.keys":
            case "increment":
            case "replace":
            case "touch":
                runStoreAtomicAssertion(traceId, a, dispatchThread, returned, fired, next);
                break;
            case "get":
                store.get(a.key, (k, v) ->
                {
                    if (Thread.currentThread() != dispatchThread ||
                        !returned.value ||
                        fired.value ||
                        a.hasExpect && !Objects.equals(v, a.expect))
                    {
                        doInitialReset(traceId);
                    }
                    fired.value = true;
                    next.run();
                });
                returned.value = true;
                break;
            case "put":
                store.put(a.key, a.value, a.ttl, expiration(a), v ->
                {
                    if (Thread.currentThread() != dispatchThread ||
                        !returned.value ||
                        fired.value)
                    {
                        doInitialReset(traceId);
                    }
                    fired.value = true;
                    next.run();
                });
                returned.value = true;
                break;
            case "putIfAbsent":
                store.putIfAbsent(a.key, a.value, a.ttl, expiration(a), v ->
                {
                    if (Thread.currentThread() != dispatchThread ||
                        !returned.value ||
                        fired.value ||
                        a.hasExpect && !Objects.equals(v, a.expect))
                    {
                        doInitialReset(traceId);
                    }
                    fired.value = true;
                    next.run();
                });
                returned.value = true;
                break;
            case "delete":
                store.delete(a.key, v ->
                {
                    if (Thread.currentThread() != dispatchThread ||
                        !returned.value ||
                        fired.value)
                    {
                        doInitialReset(traceId);
                    }
                    fired.value = true;
                    next.run();
                });
                returned.value = true;
                break;
            case "getAndDelete":
                store.getAndDelete(a.key, v ->
                {
                    if (Thread.currentThread() != dispatchThread ||
                        !returned.value ||
                        fired.value ||
                        a.hasExpect && !Objects.equals(v, a.expect))
                    {
                        doInitialReset(traceId);
                    }
                    fired.value = true;
                    next.run();
                });
                returned.value = true;
                break;
            case "lock":
                store.lock(a.key, a.ttl, (k, token) ->
                {
                    if (Thread.currentThread() != dispatchThread ||
                        !returned.value ||
                        fired.value)
                    {
                        doInitialReset(traceId);
                    }
                    // expect="" → token must be null (lock failed);
                    // expect=non-empty → token must be non-null (lock succeeded)
                    if (a.hasExpect)
                    {
                        boolean expectAcquired = a.expect != null && !a.expect.isEmpty();
                        boolean acquired = token != null;
                        if (expectAcquired != acquired)
                        {
                            doInitialReset(traceId);
                        }
                    }
                    if (token != null)
                    {
                        heldLockTokens.put(k, token);
                    }
                    fired.value = true;
                    next.run();
                });
                returned.value = true;
                break;
            case "unlock":
                store.unlock(a.key, resolveToken(a), v ->
                {
                    if (Thread.currentThread() != dispatchThread ||
                        !returned.value ||
                        fired.value ||
                        a.hasExpect && !Objects.equals(v, a.expect))
                    {
                        doInitialReset(traceId);
                    }
                    if (v != null)
                    {
                        heldLockTokens.remove(a.key);
                    }
                    fired.value = true;
                    next.run();
                });
                returned.value = true;
                break;
            case "renew":
                store.renew(a.key, resolveToken(a), a.ttl, v ->
                {
                    if (Thread.currentThread() != dispatchThread ||
                        !returned.value ||
                        fired.value)
                    {
                        doInitialReset(traceId);
                    }
                    // expect="" or "null" → v must be null (renew failed);
                    // expect=non-empty → v must be non-null (renew succeeded)
                    if (a.hasExpect)
                    {
                        boolean expectRenewed = a.expect != null && !a.expect.isEmpty() &&
                            !"null".equals(a.expect);
                        boolean renewed = v != null;
                        if (expectRenewed != renewed)
                        {
                            doInitialReset(traceId);
                        }
                    }
                    fired.value = true;
                    next.run();
                });
                returned.value = true;
                break;
            case "watch":
            case "expire":
                runObserveAssertion(traceId, a, dispatchThread, next);
                break;
            default:
                runAvailabilityAssertion(traceId, a, next);
                break;
            }
        }

        // checked from inside the previous operation's completion, which it describes
        private void runAvailabilityAssertion(
            long traceId,
            StoreAssertion a,
            Runnable next)
        {
            // any other op is not known
            if (!"availability".equals(a.op) ||
                a.hasExpect && !store.availability().name().equalsIgnoreCase((String) a.expect))
            {
                doInitialReset(traceId);
            }
            next.run();
        }

        private void runStoreAtomicAssertion(
            long traceId,
            StoreAssertion a,
            Thread dispatchThread,
            MutableBoolean returned,
            MutableBoolean fired,
            Runnable next)
        {
            switch (a.op)
            {
            case "get":
                store.get(a.keys, v ->
                {
                    if (Thread.currentThread() != dispatchThread ||
                        !returned.value ||
                        fired.value ||
                        a.hasExpect && !Objects.equals(v, a.expectValues))
                    {
                        doInitialReset(traceId);
                    }
                    fired.value = true;
                    next.run();
                });
                break;
            case "delete":
                store.delete(a.keys, v ->
                {
                    if (Thread.currentThread() != dispatchThread ||
                        !returned.value ||
                        fired.value ||
                        a.hasExpect && !Objects.equals(v, a.expectNumber))
                    {
                        doInitialReset(traceId);
                    }
                    fired.value = true;
                    next.run();
                });
                break;
            case "increment":
                store.increment(a.key, a.delta, a.ttl, (k, v) ->
                {
                    if (Thread.currentThread() != dispatchThread ||
                        !returned.value ||
                        fired.value ||
                        a.hasExpect && !Objects.equals(v, a.expectNumber))
                    {
                        doInitialReset(traceId);
                    }
                    fired.value = true;
                    next.run();
                });
                break;
            case "touch":
                store.touch(a.key, a.ttl, v ->
                {
                    if (Thread.currentThread() != dispatchThread ||
                        !returned.value ||
                        fired.value ||
                        a.hasExpect && !Objects.equals(v, a.expectBoolean))
                    {
                        doInitialReset(traceId);
                    }
                    fired.value = true;
                    next.run();
                });
                break;
            default:
                store.replace(a.key, a.expected, a.value, a.ttl, expiration(a), v ->
                {
                    if (Thread.currentThread() != dispatchThread ||
                        !returned.value ||
                        fired.value ||
                        a.hasExpect && !Objects.equals(v, a.expectBoolean))
                    {
                        doInitialReset(traceId);
                    }
                    fired.value = true;
                    next.run();
                });
                break;
            }
            returned.value = true;
        }

        private void runObserveAssertion(
            long traceId,
            StoreAssertion a,
            Thread dispatchThread,
            Runnable next)
        {
            // registration is synchronous; listener fires async on mutations (watch) or on expiry of
            // an entry under the prefix (expire). emit an observable reply flush per notification so
            // the script can gate on the callback having fired on the dispatch thread, making the
            // observation deterministic
            final BiConsumer<String, String> listener = (k, v) ->
            {
                if (Thread.currentThread() != dispatchThread ||
                    a.hasExpect && !Objects.equals(v, a.expect))
                {
                    doInitialReset(traceId);
                }
                else
                {
                    doReplyFlush(traceId, 0);
                }
            };

            if ("watch".equals(a.op))
            {
                store.watch(a.key, listener);
            }
            else
            {
                store.expire(a.key, listener);
            }
            next.run();
        }

        private Expiration expiration(
            StoreAssertion a)
        {
            return a.expiration != null ? Expiration.valueOf(a.expiration.toUpperCase(Locale.ROOT)) : Expiration.TRACKED;
        }

        private String resolveToken(
            StoreAssertion a)
        {
            // explicit token via value, otherwise use the most recent token captured by a prior lock
            return a.value != null && !a.value.isEmpty() ? a.value : heldLockTokens.get(a.key);
        }

        private void onInitialData(
            DataFW data)
        {
            long sequence = data.sequence();
            long traceId = data.traceId();
            int reserved = data.reserved();
            int flags = data.flags();
            OctetsFW payload = data.payload();

            initialSeq = sequence + reserved;

            if (envelope != null)
            {
                OctetsFW extension = data.extension();
                if (extension.sizeof() > 0)
                {
                    receiveEnvelope(envelope, extension);
                }
            }

            if (pipeline == null)
            {
                boolean fin = hasFin(flags);
                target.doInitialData(traceId, fin, payload, copyExtension(data.extension()));
            }
            else if (decodeSlotOffset + payload.sizeof() > decodeMax)
            {
                pipeline.reset();
                target.doInitialAbort(traceId);
                doInitialReset(traceId);
                cleanupDecodeSlot();
            }
            else
            {
                if (decodeSlot == NO_SLOT)
                {
                    decodeSlot = decodePool.acquire(initialId);
                }

                if (decodeSlot == NO_SLOT)
                {
                    pipeline.reset();
                    target.doInitialAbort(traceId);
                    doInitialReset(traceId);
                }
                else
                {
                    MutableDirectBufferEx decodeBuffer = decodePool.buffer(decodeSlot);
                    decodeBuffer.putBytes(decodeSlotOffset, payload.buffer(), payload.offset(), payload.sizeof());
                    decodeSlotOffset += payload.sizeof();

                    transformInitial(traceId, authorization, flags, decodeBuffer, decodeSlotOffset);
                    flushInitialWindow(traceId);
                }
            }
        }

        private void flushInitialWindow(
            long traceId)
        {
            long newInitialAck = initialSeq - decodeSlotOffset;
            if (newInitialAck > initialAck)
            {
                initialAck = newInitialAck;
                doWindow(source, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId,
                        initialBud, initialPad, initialCap);
            }
        }

        private void transformInitial(
            long traceId,
            long authorization,
            int flags,
            MutableDirectBufferEx buffer,
            int limit)
        {
            int srcAt = 0;
            int stepFlags = flags;
            ModelStatus status;
            do
            {
                final ModelPipelineResult result = pipeline.transform(traceId, routedId, authorization, stepFlags,
                        buffer, srcAt, limit, initialBuffer, 0, initialBuffer.capacity());
                status = result.status();

                if (status != ModelStatus.REJECTED)
                {
                    srcAt += result.consumed();
                    stepFlags &= ~INIT;

                    int produced = result.produced();
                    if (produced > 0 || status == ModelStatus.COMPLETE)
                    {
                        boolean fin = status == ModelStatus.COMPLETE;
                        OctetsFW transformed = octetsRO.wrap(initialBuffer, 0, produced);
                        DirectBufferEx envelopeExt = envelope != null && !envelope.isEmpty()
                                ? buildEnvelopeExtension(envelope)
                                : null;
                        target.doInitialData(traceId, fin, transformed, envelopeExt);
                    }
                }
            } while (status == ModelStatus.OK || status == ModelStatus.OVERFLOW);

            if (status == ModelStatus.SUSPENDED)
            {
                suspendedTraceId = traceId;
                suspendedAuthorization = authorization;
                awaitingResume = true;
                return;
            }

            awaitingResume = false;

            boolean truncated = status == ModelStatus.UNDERFLOW && hasFin(flags);
            if (status == ModelStatus.REJECTED || truncated)
            {
                pipeline.reset();
                target.doInitialAbort(traceId);
                cleanupDecodeSlot();
            }
            else if (status == ModelStatus.UNDERFLOW)
            {
                int remaining = limit - srcAt;
                if (remaining > 0 && srcAt > 0)
                {
                    decodePool.buffer(decodeSlot).putBytes(0, buffer, srcAt, remaining);
                }
                decodeSlotOffset = remaining;
            }
            else if (status == ModelStatus.COMPLETE)
            {
                if (envelope != null && !assertEnvelope(envelope))
                {
                    doInitialReset(traceId);
                }
                pipeline.reset();
                cleanupDecodeSlot();
            }
        }

        private void onInitialEnd(
            EndFW end)
        {
            long traceId = end.traceId();

            if (StreamState.initialOpened(state))
            {
                releaseSession();

                if (awaitingResume)
                {
                    pendingEndTraceId = traceId;
                }
                else
                {
                    if (verifyReleased(traceId))
                    {
                        target.doInitialEnd(traceId, end.extension());
                    }

                    cleanupDecodeSlot();
                }
            }
            else if (authorizing())
            {
                state = StreamState.closingInitial(state);
                pendingEndTraceId = traceId;
                pendingEndExtension = copyOf(end.extension());
            }
        }

        private void onInitialAbort(
            AbortFW abort)
        {
            long traceId = abort.traceId();

            if (StreamState.initialOpened(state))
            {
                releaseSession();

                if (awaitingResume)
                {
                    pendingAbortTraceId = traceId;
                }
                else
                {
                    if (verifyReleased(traceId))
                    {
                        target.doInitialAbort(traceId, abort.extension());
                    }

                    cleanupDecodeSlot();
                }
            }
            else if (authorizing())
            {
                state = StreamState.abortingInitial(state);
                state = StreamState.closeInitial(state);

                if (!StreamState.replyClosed(state))
                {
                    doReplyAbort(traceId);
                }
            }
        }

        private void releaseSession()
        {
            if (resources.releaseOnEnd && resources.guard != null && resources.credentials != null &&
                (authorization & MASK_AUTHORIZED) != 0)
            {
                resources.guard.deauthorize(authorization);
            }
        }

        private boolean verifyReleased(
            long traceId)
        {
            boolean verified = true;

            if (resources.releaseOnEnd && resources.guard != null && resources.guard.verify(authorization, EMPTY_ROLES))
            {
                doInitialReset(traceId);
                verified = false;
            }

            return verified;
        }

        private void onInitialFlush(
            FlushFW flush)
        {
            long traceId = flush.traceId();
            int reserved = flush.reserved();

            target.doInitialFlush(traceId, reserved, flush.extension());
        }

        private void onReplyReset(
            ResetFW reset)
        {
            long traceId = reset.traceId();

            if (StreamState.initialOpened(state))
            {
                target.doReplyReset(traceId, reset.extension());
            }
            else
            {
                if (authorizing())
                {
                    doInitialReset(traceId);
                }

                state = StreamState.closeReply(state);
            }
        }

        private void onReplyWindow(
            WindowFW window)
        {
            long traceId = window.traceId();

            replyAck = window.acknowledge();
            replyMax = window.maximum();
            replyPad = window.padding();
            replyBud = window.budgetId();
            replyCap = window.capabilities();

            state = StreamState.openReply(state);

            if (encodeSlot != NO_SLOT)
            {
                encodeReply(encodeSlotTraceId, encodePool.buffer(encodeSlot), 0, encodeSlotOffset);
            }

            int maximum = target.pipeline != null ? Math.min(replyMax, decodeMax) : replyMax;
            target.doReplyWindow(traceId, replyAck, maximum, replyBud, replyPad, replyCap);

            // defer store assertions until the reply stream is established and credited, so any
            // notification (e.g. watch) can emit an observable reply frame the script gates on
            runStoreAssertions(traceId);
        }

        private void onReplyChallenge(
            ChallengeFW challenge)
        {
            long traceId = challenge.traceId();

            target.doReplyChallenge(traceId);
        }

        private void doInitialReset(
            long traceId)
        {
            doInitialReset(traceId, null);
        }

        private void doInitialReset(
            long traceId,
            OctetsFW extension)
        {
            state = StreamState.closeInitial(StreamState.abortingInitial(state));

            doReset(source, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, extension);
        }

        private void doInitialWindow(
            long traceId,
            long acknowledge,
            int maximum,
            long budgetId,
            int padding,
            int capabilities)
        {
            initialAck = pipeline != null ? Math.max(initialSeq - decodeSlotOffset, initialAck) : acknowledge;
            initialMax = maximum;
            initialBud = budgetId;
            initialPad = padding;
            initialCap = capabilities;

            doWindow(source, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId,
                    initialBud, initialPad, initialCap);
        }

        private void doInitialChallenge(
            long traceId)
        {
            doChallenge(source, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId);
        }

        private void doReplyBegin(
            long traceId,
            OctetsFW extension)
        {
            state = StreamState.openingReply(state);

            doBegin(source, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, authorization,
                extension);
        }

        private void doReplyData(
            long traceId,
            boolean fin,
            OctetsFW payload)
        {
            doReplyData(traceId, fin, payload, null);
        }

        private void doReplyData(
            long traceId,
            boolean fin,
            OctetsFW payload,
            DirectBufferEx envelopeExt)
        {
            DirectBufferEx buffer = payload.buffer();
            int offset = payload.offset();
            int limit = payload.limit();

            if (encodeSlot != NO_SLOT)
            {
                MutableDirectBufferEx encodeBuffer = encodePool.buffer(encodeSlot);
                encodeBuffer.putBytes(encodeSlotOffset, buffer, offset, limit - offset);
                encodeSlotOffset += limit - offset;

                buffer = encodeBuffer;
                offset = 0;
                limit = encodeSlotOffset;
            }

            encodeSlotTraceId = traceId;
            encodeSlotFin = encodeSlotFin || fin;
            if (envelopeExt != null)
            {
                replyEnvelopeExt = envelopeExt;
            }

            encodeReply(traceId, buffer, offset, limit);
        }

        private void encodeReply(
            long traceId,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            int maxLength = limit - offset;
            int length = Math.max(Math.min(replyWindow() - replyPad, maxLength), 0);
            boolean fin = length == maxLength && encodeSlotFin;

            if (length > 0 || fin)
            {
                int reserved = length + replyPad;
                int flags = (replyStarted ? NONE : INIT) | (fin ? FIN : NONE);

                OctetsFW out = octetsRO.wrap(buffer, offset, offset + length);
                OctetsFW ext = hasInit(flags) && replyEnvelopeExt != null
                        ? envelopeExtRO.wrap(replyEnvelopeExt, 0, replyEnvelopeExt.capacity())
                        : null;
                doData(source, originId, routedId, replyId, replySeq, replyAck, state, replyMax, replyBud,
                        traceId, flags, reserved, out, ext, authorization);
                if (ext != null)
                {
                    replyEnvelopeExt = null;
                }

                replySeq += reserved;
                replyStarted = !fin;
                if (fin)
                {
                    encodeSlotFin = false;
                }
            }

            int remaining = maxLength - length;
            if (remaining > 0)
            {
                if (encodeSlot == NO_SLOT)
                {
                    encodeSlot = encodePool.acquire(replyId);
                }

                if (encodeSlot == NO_SLOT)
                {
                    doReplyAbort(traceId);
                }
                else
                {
                    MutableDirectBufferEx encodeBuffer = encodePool.buffer(encodeSlot);
                    encodeBuffer.putBytes(0, buffer, offset + length, remaining);
                    encodeSlotOffset = remaining;
                }
            }
            else
            {
                cleanupEncodeSlot();
            }
        }

        private int replyWindow()
        {
            return replyMax - (int) (replySeq - replyAck) - encodeSlotOffset;
        }

        private void doReplyEnd(
            long traceId)
        {
            doReplyEnd(traceId, null);
        }

        private void doReplyEnd(
            long traceId,
            OctetsFW extension)
        {
            state = StreamState.closeReply(state);

            doEnd(source, originId, routedId, replyId, replySeq, replyAck, state, replyPad, traceId, extension);

            cleanupEncodeSlot();
        }

        private void doReplyAbort(
            long traceId)
        {
            doReplyAbort(traceId, null);
        }

        private void doReplyAbort(
            long traceId,
            OctetsFW extension)
        {
            state = StreamState.abortingReply(state);
            state = StreamState.closeReply(state);

            doAbort(source, originId, routedId, replyId, replySeq, replyAck, state, replyPad, traceId, extension);

            cleanupEncodeSlot();
        }

        private void doReplyFlush(
            long traceId,
            int reserved)
        {
            doReplyFlush(traceId, reserved, null);
        }

        private void doReplyFlush(
            long traceId,
            int reserved,
            OctetsFW extension)
        {
            doFlush(source, originId, routedId, replyId, replySeq, replyAck, state, replyPad, traceId, authorization, replyBud,
                reserved, extension);
        }

        private void cleanupDecodeSlot()
        {
            if (decodeSlot != NO_SLOT)
            {
                decodePool.release(decodeSlot);
                decodeSlot = NO_SLOT;
                decodeSlotOffset = 0;
            }
        }

        private void cleanupEncodeSlot()
        {
            if (encodeSlot != NO_SLOT)
            {
                encodePool.release(encodeSlot);
                encodeSlot = NO_SLOT;
                encodeSlotOffset = 0;
                encodeSlotTraceId = 0;
                encodeSlotFin = false;
            }
        }

        private final class TestTarget
        {
            private MessageConsumer target;
            private final long originId;
            private final long routedId;
            private final long initialId;
            private final long replyId;

            private final long authorization;

            private long initialSeq;
            private long initialAck;
            private int initialMax;
            private long initialBud;
            private int initialPad;
            private int initialCap;

            private long replySeq;
            private long replyAck;
            private int replyMax;
            private int replyPad;
            private long replyBud;
            private int replyCap;

            private int state;
            private final TestSource source;
            private final ModelPipeline pipeline;
            private final boolean decodeAsserted;
            private final MutableDirectBufferEx replyBuffer;

            private int decodeSlot = NO_SLOT;
            private int decodeSlotOffset;

            private int encodeSlot = NO_SLOT;
            private int encodeSlotOffset;
            private long encodeSlotTraceId;
            private boolean encodeSlotFin;
            private boolean initialStarted;
            private final TestModelEnvelope envelope;
            private DirectBufferEx initialEnvelopeExt;
            private long suspendedTraceId;
            private long suspendedAuthorization;
            private boolean awaitingResume;
            private long pendingEndTraceId = -1L;
            private long pendingAbortTraceId = -1L;

            private TestTarget(
                long originId,
                long routedId,
                long authorization)
            {
                this.originId = originId;
                this.routedId = routedId;
                this.initialId = context.supplyInitialId(routedId);
                this.replyId = context.supplyReplyId(initialId);
                this.authorization = authorization;
                this.source = TestSource.this;
                this.envelope = valueModels != null ? new TestModelEnvelope() : null;
                if (envelope != null)
                {
                    seedEnvelope(envelope);
                }
                this.pipeline = supplyDecoder(envelope, this::onReplyResumed);
                this.decodeAsserted = assertPipeline(pipeline, pipelineAssertion != null ? pipelineAssertion.decode : null);
                this.replyBuffer = pipeline != null ? new UnsafeBufferEx(new byte[transformMax]) : null;
            }

            private void onReplyResumed()
            {
                transformReply(suspendedTraceId, suspendedAuthorization, 0x00,
                    decodePool.buffer(decodeSlot), 0);
                flushReplyWindow(suspendedTraceId);

                if (!awaitingResume)
                {
                    if (pendingAbortTraceId != -1L)
                    {
                        long traceId = pendingAbortTraceId;
                        pendingAbortTraceId = -1L;
                        source.doReplyAbort(traceId);
                        cleanupDecodeSlot();
                    }
                    else if (pendingEndTraceId != -1L)
                    {
                        long traceId = pendingEndTraceId;
                        pendingEndTraceId = -1L;
                        source.doReplyEnd(traceId);
                        cleanupDecodeSlot();
                    }
                }
            }

            private void onMessage(
                int msgTypeId,
                DirectBufferEx buffer,
                int index,
                int length)
            {
                switch (msgTypeId)
                {
                case ResetFW.TYPE_ID:
                    ResetFW reset = resetRO.wrap(buffer, index, index + length);
                    onInitialReset(reset);
                    break;
                case WindowFW.TYPE_ID:
                    WindowFW window = windowRO.wrap(buffer, index, index + length);
                    onInitialWindow(window);
                    break;
                case ChallengeFW.TYPE_ID:
                    ChallengeFW challenge = challengeRO.wrap(buffer, index, index + length);
                    onInitialChallenge(challenge);
                    break;
                case BeginFW.TYPE_ID:
                    BeginFW begin = beginRO.wrap(buffer, index, index + length);
                    onReplyBegin(begin);
                    break;
                case DataFW.TYPE_ID:
                    DataFW data = dataRO.wrap(buffer, index, index + length);
                    onReplyData(data);
                    break;
                case EndFW.TYPE_ID:
                    EndFW end = endRO.wrap(buffer, index, index + length);
                    onReplyEnd(end);
                    break;
                case AbortFW.TYPE_ID:
                    AbortFW abort = abortRO.wrap(buffer, index, index + length);
                    onReplyAbort(abort);
                    break;
                case FlushFW.TYPE_ID:
                    FlushFW flush = flushRO.wrap(buffer, index, index + length);
                    onReplyFlush(flush);
                    break;
                }
            }

            private void onInitialReset(
                ResetFW reset)
            {
                long traceId = reset.traceId();

                source.doInitialReset(traceId, reset.extension());
            }

            private void onInitialWindow(
                WindowFW window)
            {
                long traceId = window.traceId();

                initialMax = window.maximum();
                initialAck = window.acknowledge();
                initialPad = window.padding();
                initialBud = window.budgetId();
                initialCap = window.capabilities();

                state = StreamState.openInitial(state);

                if (encodeSlot != NO_SLOT)
                {
                    encodeInitial(encodeSlotTraceId, encodePool.buffer(encodeSlot), 0, encodeSlotOffset);
                }

                int maximum = source.pipeline != null ? Math.min(initialMax, decodeMax) : initialMax;
                source.doInitialWindow(traceId, initialAck, maximum, initialBud, initialPad, initialCap);
            }

            private void onInitialChallenge(
                ChallengeFW challenge)
            {
                long traceId = challenge.traceId();

                source.doInitialChallenge(traceId);
            }

            private void onReplyBegin(
                BeginFW begin)
            {
                long traceId = begin.traceId();

                state = StreamState.openingReply(state);

                if (StreamState.initialAborting(source.state) && !StreamState.replyOpening(source.state))
                {
                    doReplyWindow(traceId, replyAck, replyMax, replyBud, replyPad, replyCap);
                    doReplyReset(traceId);
                }
                else
                {
                    source.doReplyBegin(traceId, begin.extension());
                }
            }

            private void onReplyData(
                DataFW data)
            {
                long sequence = data.sequence();
                long traceId = data.traceId();
                int reserved = data.reserved();
                int flags = data.flags();
                OctetsFW payload = data.payload();

                replySeq = sequence + reserved;

                if (envelope != null)
                {
                    OctetsFW extension = data.extension();
                    if (extension.sizeof() > 0)
                    {
                        receiveEnvelope(envelope, extension);
                    }
                }

                if (pipeline == null)
                {
                    boolean fin = hasFin(flags);
                    source.doReplyData(traceId, fin, payload, copyExtension(data.extension()));
                }
                else if (decodeSlotOffset + payload.sizeof() > decodeMax)
                {
                    pipeline.reset();
                    source.doReplyAbort(traceId);
                    doInitialAbort(traceId);
                    cleanupDecodeSlot();
                }
                else
                {
                    if (decodeSlot == NO_SLOT)
                    {
                        decodeSlot = decodePool.acquire(replyId);
                    }

                    if (decodeSlot == NO_SLOT)
                    {
                        pipeline.reset();
                        source.doReplyAbort(traceId);
                        doInitialAbort(traceId);
                    }
                    else
                    {
                        MutableDirectBufferEx decodeBuffer = decodePool.buffer(decodeSlot);
                        decodeBuffer.putBytes(decodeSlotOffset, payload.buffer(), payload.offset(), payload.sizeof());
                        decodeSlotOffset += payload.sizeof();

                        transformReply(traceId, authorization, flags, decodeBuffer, decodeSlotOffset);
                        flushReplyWindow(traceId);
                    }
                }
            }

            private void flushReplyWindow(
                long traceId)
            {
                long newReplyAck = replySeq - decodeSlotOffset;
                if (newReplyAck > replyAck)
                {
                    replyAck = newReplyAck;
                    state = StreamState.openReply(state);

                    doWindow(target, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                            traceId, replyBud, replyPad, replyCap);
                }
            }

            private void transformReply(
                long traceId,
                long authorization,
                int flags,
                MutableDirectBufferEx buffer,
                int limit)
            {
                int srcAt = 0;
                int stepFlags = flags;
                ModelStatus status;
                do
                {
                    final ModelPipelineResult result = pipeline.transform(traceId, routedId, authorization, stepFlags,
                            buffer, srcAt, limit, replyBuffer, 0, replyBuffer.capacity());
                    status = result.status();

                    if (status != ModelStatus.REJECTED)
                    {
                        srcAt += result.consumed();
                        stepFlags &= ~INIT;

                        int produced = result.produced();
                        if (produced > 0 || status == ModelStatus.COMPLETE)
                        {
                            boolean fin = status == ModelStatus.COMPLETE;
                            OctetsFW transformed = octetsRO.wrap(replyBuffer, 0, produced);
                            DirectBufferEx envelopeExt = envelope != null && !envelope.isEmpty()
                                    ? buildEnvelopeExtension(envelope)
                                    : null;
                            source.doReplyData(traceId, fin, transformed, envelopeExt);
                        }
                    }
                } while (status == ModelStatus.OK || status == ModelStatus.OVERFLOW);

                if (status == ModelStatus.SUSPENDED)
                {
                    suspendedTraceId = traceId;
                    suspendedAuthorization = authorization;
                    awaitingResume = true;
                    return;
                }

                awaitingResume = false;

                boolean truncated = status == ModelStatus.UNDERFLOW && hasFin(flags);
                if (status == ModelStatus.REJECTED || truncated)
                {
                    pipeline.reset();
                    source.doReplyAbort(traceId);
                    doInitialAbort(traceId);
                    cleanupDecodeSlot();
                }
                else if (status == ModelStatus.UNDERFLOW)
                {
                    int remaining = limit - srcAt;
                    if (remaining > 0 && srcAt > 0)
                    {
                        decodePool.buffer(decodeSlot).putBytes(0, buffer, srcAt, remaining);
                    }
                    decodeSlotOffset = remaining;
                }
                else if (status == ModelStatus.COMPLETE)
                {
                    if (envelope != null && !assertEnvelope(envelope))
                    {
                        doReplyReset(traceId);
                    }
                    pipeline.reset();
                    cleanupDecodeSlot();
                }
            }

            private void onReplyEnd(
                EndFW end)
            {
                long traceId = end.traceId();

                if (awaitingResume)
                {
                    pendingEndTraceId = traceId;
                }
                else
                {
                    source.doReplyEnd(traceId, end.extension());
                    cleanupDecodeSlot();
                }
            }

            private void onReplyAbort(
                AbortFW abort)
            {
                long traceId = abort.traceId();

                if (awaitingResume)
                {
                    pendingAbortTraceId = traceId;
                }
                else
                {
                    source.doReplyAbort(traceId, abort.extension());
                    cleanupDecodeSlot();
                }
            }

            private void onReplyFlush(
                FlushFW flush)
            {
                long traceId = flush.traceId();
                int reserved = flush.reserved();

                source.doReplyFlush(traceId, reserved, flush.extension());
            }

            private void doInitialBegin(
                long traceId,
                OctetsFW extension)
            {
                state = StreamState.openingInitial(state);

                target = newStream(this::onMessage, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, extension);
            }

            private void doInitialData(
                long traceId,
                boolean fin,
                OctetsFW payload)
            {
                doInitialData(traceId, fin, payload, null);
            }

            private void doInitialData(
                long traceId,
                boolean fin,
                OctetsFW payload,
                DirectBufferEx envelopeExt)
            {
                DirectBufferEx buffer = payload.buffer();
                int offset = payload.offset();
                int limit = payload.limit();

                if (encodeSlot != NO_SLOT)
                {
                    MutableDirectBufferEx encodeBuffer = encodePool.buffer(encodeSlot);
                    encodeBuffer.putBytes(encodeSlotOffset, buffer, offset, limit - offset);
                    encodeSlotOffset += limit - offset;

                    buffer = encodeBuffer;
                    offset = 0;
                    limit = encodeSlotOffset;
                }

                encodeSlotTraceId = traceId;
                encodeSlotFin = encodeSlotFin || fin;
                if (envelopeExt != null)
                {
                    initialEnvelopeExt = envelopeExt;
                }

                encodeInitial(traceId, buffer, offset, limit);
            }

            private void encodeInitial(
                long traceId,
                DirectBufferEx buffer,
                int offset,
                int limit)
            {
                int maxLength = limit - offset;
                int length = Math.max(Math.min(initialWindow() - initialPad, maxLength), 0);
                boolean fin = length == maxLength && encodeSlotFin;

                if (length > 0 || fin)
                {
                    int reserved = length + initialPad;
                    int flags = (initialStarted ? NONE : INIT) | (fin ? FIN : NONE);

                    OctetsFW out = octetsRO.wrap(buffer, offset, offset + length);
                    OctetsFW ext = hasInit(flags) && initialEnvelopeExt != null
                            ? envelopeExtRO.wrap(initialEnvelopeExt, 0, initialEnvelopeExt.capacity())
                            : null;
                    doData(target, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, initialBud,
                            traceId, flags, reserved, out, ext, authorization);
                    if (ext != null)
                    {
                        initialEnvelopeExt = null;
                    }

                    initialSeq += reserved;
                    initialStarted = !fin;
                    if (fin)
                    {
                        encodeSlotFin = false;
                    }
                }

                int remaining = maxLength - length;
                if (remaining > 0)
                {
                    if (encodeSlot == NO_SLOT)
                    {
                        encodeSlot = encodePool.acquire(initialId);
                    }

                    if (encodeSlot == NO_SLOT)
                    {
                        doInitialAbort(traceId);
                    }
                    else
                    {
                        MutableDirectBufferEx encodeBuffer = encodePool.buffer(encodeSlot);
                        encodeBuffer.putBytes(0, buffer, offset + length, remaining);
                        encodeSlotOffset = remaining;
                    }
                }
                else
                {
                    cleanupEncodeSlot();
                }
            }

            private int initialWindow()
            {
                return initialMax - (int) (initialSeq - initialAck) - encodeSlotOffset;
            }

            private void doInitialEnd(
                long traceId,
                OctetsFW extension)
            {
                state = StreamState.closeInitial(state);

                doEnd(target, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, extension);

                cleanupEncodeSlot();
            }

            private void doInitialAbort(
                long traceId)
            {
                doInitialAbort(traceId, null);
            }

            private void doInitialAbort(
                long traceId,
                OctetsFW extension)
            {
                state = StreamState.abortingInitial(state);
                state = StreamState.closeInitial(state);

                doAbort(target, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, extension);

                cleanupEncodeSlot();
            }

            private void doInitialFlush(
                long traceId,
                int reserved,
                OctetsFW extension)
            {
                doFlush(target, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId,
                        authorization, initialBud, reserved, extension);
            }

            private void doReplyReset(
                long traceId)
            {
                doReplyReset(traceId, null);
            }

            private void doReplyReset(
                long traceId,
                OctetsFW extension)
            {
                state = StreamState.closeReply(state);

                doReset(target, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, extension);
            }

            private void doReplyWindow(
                long traceId,
                long acknowledge,
                int maximum,
                long budgetId,
                int padding,
                int capabilities)
            {
                replyAck = pipeline != null ? Math.max(replySeq - decodeSlotOffset, replyAck) : acknowledge;
                replyMax = maximum;
                replyBud = budgetId;
                replyPad = padding;
                replyCap = capabilities;

                state = StreamState.openReply(state);

                doWindow(target, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                        traceId, replyBud, replyPad, replyCap);
            }

            private void doReplyChallenge(
                long traceId)
            {
                doChallenge(target, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId);
            }

            private void cleanupDecodeSlot()
            {
                if (decodeSlot != NO_SLOT)
                {
                    decodePool.release(decodeSlot);
                    decodeSlot = NO_SLOT;
                    decodeSlotOffset = 0;
                }
            }

            private void cleanupEncodeSlot()
            {
                if (encodeSlot != NO_SLOT)
                {
                    encodePool.release(encodeSlot);
                    encodeSlot = NO_SLOT;
                    encodeSlotOffset = 0;
                    encodeSlotTraceId = 0;
                    encodeSlotFin = false;
                }
            }
        }
    }

    private MessageConsumer newStream(
        MessageConsumer source,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        OctetsFW extension)
    {
        MutableDirectBufferEx writeBuffer = context.writeBuffer("test");
        BindingHandler streamFactory = context.streamFactory();

        BeginFW.Builder builder = beginRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .authorization(authorization)
                .affinity(0L);

        if (extension != null)
        {
            builder.extension(extension);
        }

        BeginFW begin = builder.build();

        MessageConsumer stream =
                streamFactory.newStream(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof(), source);

        stream.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());

        return stream;
    }

    private void doBegin(
        MessageConsumer stream,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        OctetsFW extension)
    {
        MutableDirectBufferEx writeBuffer = context.writeBuffer("test");

        BeginFW.Builder builder = beginRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .authorization(authorization)
                .affinity(0L);

        if (extension != null)
        {
            builder.extension(extension);
        }

        BeginFW begin = builder.build();

        stream.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());
    }

    private void doData(
        MessageConsumer stream,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long budgetId,
        long traceId,
        int flags,
        int reserved,
        OctetsFW payload,
        OctetsFW extension,
        long authorization)
    {
        MutableDirectBufferEx writeBuffer = context.writeBuffer("test");

        DataFW.Builder builder = dataRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .authorization(authorization)
                .flags(flags)
                .budgetId(budgetId)
                .reserved(reserved)
                .payload(payload);

        if (extension != null)
        {
            builder.extension(extension);
        }

        DataFW data = builder.build();

        stream.accept(data.typeId(), data.buffer(), data.offset(), data.sizeof());
    }

    private void doEnd(
        MessageConsumer stream,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        OctetsFW extension)
    {
        MutableDirectBufferEx writeBuffer = context.writeBuffer("test");

        EndFW.Builder builder = endRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId);

        if (extension != null)
        {
            builder.extension(extension);
        }

        EndFW end = builder.build();

        stream.accept(end.typeId(), end.buffer(), end.offset(), end.sizeof());
    }

    private void doAbort(
        MessageConsumer stream,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        OctetsFW extension)
    {
        MutableDirectBufferEx writeBuffer = context.writeBuffer("test");

        AbortFW.Builder builder = abortRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId);

        if (extension != null)
        {
            builder.extension(extension);
        }

        AbortFW abort = builder.build();

        stream.accept(abort.typeId(), abort.buffer(), abort.offset(), abort.sizeof());
    }

    private void doFlush(
        MessageConsumer stream,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        OctetsFW extension)
    {
        MutableDirectBufferEx writeBuffer = context.writeBuffer("test");

        FlushFW.Builder builder = flushRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .authorization(authorization)
                .budgetId(budgetId)
                .reserved(reserved);

        if (extension != null)
        {
            builder.extension(extension);
        }

        FlushFW flush = builder.build();

        stream.accept(flush.typeId(), flush.buffer(), flush.offset(), flush.sizeof());
    }

    private void doReset(
        MessageConsumer stream,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        OctetsFW extension)
    {
        MutableDirectBufferEx writeBuffer = context.writeBuffer("test");

        ResetFW.Builder builder = resetRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId);

        if (extension != null)
        {
            builder.extension(extension);
        }

        ResetFW reset = builder.build();

        stream.accept(reset.typeId(), reset.buffer(), reset.offset(), reset.sizeof());
    }

    private void doWindow(
        MessageConsumer stream,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long budgetId,
        int padding,
        int capabilities)
    {
        MutableDirectBufferEx writeBuffer = context.writeBuffer("test");

        WindowFW window = windowRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .budgetId(budgetId)
                .padding(padding)
                .capabilities(capabilities)
                .build();

        stream.accept(window.typeId(), window.buffer(), window.offset(), window.sizeof());
    }

    private void doChallenge(
        MessageConsumer stream,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId)
    {
        MutableDirectBufferEx writeBuffer = context.writeBuffer("test");

        ChallengeFW challenge = challengeRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .build();

        stream.accept(challenge.typeId(), challenge.buffer(), challenge.offset(), challenge.sizeof());
    }
}
