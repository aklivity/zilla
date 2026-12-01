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

import java.util.function.IntFunction;
import java.util.function.LongFunction;
import java.util.function.UnaryOperator;

import org.agrona.collections.Int2ObjectHashMap;
import org.agrona.collections.IntObjectToObjectFunction;
import org.agrona.collections.Long2ObjectHashMap;

import io.aklivity.zilla.config.binding.kafka.KafkaSaslConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaBinding;
import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration;
import io.aklivity.zilla.runtime.binding.kafka.internal.budget.KafkaMergedBudgetAccountant;
import io.aklivity.zilla.runtime.binding.kafka.internal.config.KafkaBindingConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.ExtensionFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaBeginExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;

public final class KafkaClientFactory implements KafkaStreamFactory
{
    private final BeginFW beginRO = new BeginFW();
    private final ExtensionFW extensionRO = new ExtensionFW();
    private final KafkaBeginExFW kafkaBeginExRO = new KafkaBeginExFW();

    private final int kafkaTypeId;
    private final Long2ObjectHashMap<KafkaBindingConfig> bindings;
    private final Int2ObjectHashMap<BindingHandler> factories;
    private final EngineContext context;
    private final KafkaClientBrokers brokers;
    private final LongFunction<KafkaClientRoute> supplyClientRoute;

    public KafkaClientFactory(
        KafkaConfiguration config,
        EngineContext context,
        LongFunction<KafkaClientRoute> supplyClientRoute)
    {
        final Long2ObjectHashMap<KafkaBindingConfig> bindings = new Long2ObjectHashMap<>();
        final KafkaMergedBudgetAccountant accountant = new KafkaMergedBudgetAccountant(context);
        final KafkaClientBrokers brokers = new KafkaClientBrokers();

        final KafkaClientConnectionPool connectionPool = new KafkaClientConnectionPool(
            config, context, bindings::get, accountant.creditor());

        final BindingHandler streamFactory = config.clientConnectionPool()
            ? connectionPool.streamFactory()
            : context.streamFactory();

        final IntFunction<BindingHandler> supplyStreamFactory = d -> d == 0
            ? streamFactory
            : context.streamFactory();

        final UnaryOperator<KafkaSaslConfig> resolveSasl = config.clientConnectionPool()
            ? c -> null
            : UnaryOperator.identity();

        final IntObjectToObjectFunction<KafkaSaslConfig, KafkaSaslConfig> resolveSaslWithDelay = (d, c) -> d == 0
            ? resolveSasl.apply(c)
            : c;

        final Signaler signaler = config.clientConnectionPool()
            ? connectionPool.signaler()
            : context.signaler();

        final IntFunction<Signaler> supplySignaler = d -> d == 0
            ? signaler
            : context.signaler();

        final KafkaClientRequestFactory clientRequestFactory = new KafkaClientRequestFactory(
            config, context, bindings::get, accountant::supplyDebitor, signaler, streamFactory, resolveSasl);

        final KafkaClientMetaFactory clientMetaFactory = new KafkaClientMetaFactory(
                config, context, bindings::get, accountant::supplyDebitor, supplyClientRoute,
                signaler, streamFactory, resolveSasl);

        final KafkaClientDescribeFactory clientDescribeFactory = new KafkaClientDescribeFactory(
                config, context, bindings::get, accountant::supplyDebitor, signaler, streamFactory, resolveSasl);

        final KafkaClientGroupFactory clientGroupFactory = new KafkaClientGroupFactory(
            config, context, bindings::get, accountant::supplyDebitor, supplySignaler, supplyStreamFactory,
            resolveSaslWithDelay, supplyClientRoute);

        final KafkaClientFetchFactory clientFetchFactory = new KafkaClientFetchFactory(
                config, context, bindings::get, accountant::supplyDebitor, supplyClientRoute);

        final KafkaClientProduceFactory clientProduceFactory = new KafkaClientProduceFactory(
                config, context, bindings::get, supplyClientRoute);

        final KafkaClientOffsetFetchFactory clientOffsetFetchFactory = new KafkaClientOffsetFetchFactory(
            config, context, bindings::get, accountant::supplyDebitor, signaler, streamFactory, resolveSasl);

        final KafkaClientOffsetCommitFactory clientOffsetCommitFactory = new KafkaClientOffsetCommitFactory(
            config, context, bindings::get, accountant::supplyDebitor, signaler, streamFactory, resolveSasl);

        final KafkaClientInitProducerIdFactory clientInitProducerIdFactory = new KafkaClientInitProducerIdFactory(
            config, context, bindings::get, accountant::supplyDebitor, signaler, streamFactory, resolveSasl);

        final KafkaMergedFactory clientMergedFactory = new KafkaMergedFactory(
                config, context, bindings::get, accountant.creditor(), null);

        final KafkaClientShareFactory clientShareFactory = new KafkaClientShareFactory(
            config, context, bindings::get, accountant::supplyDebitor);

        final KafkaClientApiFactory clientApiFactory = new KafkaClientApiFactory(
            config, context, bindings::get, accountant::supplyDebitor, supplyClientRoute, signaler, context.streamFactory());

        final Int2ObjectHashMap<BindingHandler> factories = new Int2ObjectHashMap<>();
        factories.put(KafkaBeginExFW.KIND_SHARE, clientShareFactory);
        factories.put(KafkaBeginExFW.KIND_API_REQUEST, clientApiFactory);
        factories.put(KafkaBeginExFW.KIND_REQUEST, clientRequestFactory);
        factories.put(KafkaBeginExFW.KIND_META, clientMetaFactory);
        factories.put(KafkaBeginExFW.KIND_DESCRIBE, clientDescribeFactory);
        factories.put(KafkaBeginExFW.KIND_GROUP, clientGroupFactory);
        factories.put(KafkaBeginExFW.KIND_FETCH, clientFetchFactory);
        factories.put(KafkaBeginExFW.KIND_PRODUCE, clientProduceFactory);
        factories.put(KafkaBeginExFW.KIND_OFFSET_COMMIT, clientOffsetCommitFactory);
        factories.put(KafkaBeginExFW.KIND_OFFSET_FETCH, clientOffsetFetchFactory);
        factories.put(KafkaBeginExFW.KIND_INIT_PRODUCER_ID, clientInitProducerIdFactory);
        factories.put(KafkaBeginExFW.KIND_MERGED, clientMergedFactory);

        this.kafkaTypeId = context.supplyTypeId(KafkaBinding.NAME);
        this.factories = factories;
        this.bindings = bindings;
        this.context = context;
        this.brokers = brokers;
        this.supplyClientRoute = supplyClientRoute;
    }

    @Override
    public void attach(
        BindingConfig binding)
    {
        KafkaBindingConfig kafkaBinding = new KafkaBindingConfig(binding, context);
        bindings.put(binding.id, kafkaBinding);

        if (kafkaBinding.store != null)
        {
            final String namespace = context.supplyNamespace(binding.id);
            kafkaBinding.routes.forEach(route -> brokers.attach(binding.id, kafkaBinding.store,
                KafkaClientBrokers.key(namespace, binding.name, context.supplyLocalName(route.id)),
                supplyClientRoute.apply(route.id)));
        }

        KafkaClientGroupFactory clientGroupFactory = (KafkaClientGroupFactory) factories.get(KafkaBeginExFW.KIND_GROUP);
        clientGroupFactory.onAttached(binding.id);
    }

    @Override
    public void detach(
        long bindingId)
    {
        brokers.detach(bindingId);
        bindings.remove(bindingId);
        KafkaClientGroupFactory clientGroupFactory = (KafkaClientGroupFactory) factories.get(KafkaBeginExFW.KIND_GROUP);
        clientGroupFactory.onDetached(bindingId);
    }

    @Override
    public MessageConsumer newStream(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length,
        MessageConsumer application)
    {
        final BeginFW begin = beginRO.wrap(buffer, index, index + length);
        final OctetsFW extension = begin.extension();
        final ExtensionFW beginEx = extensionRO.tryWrap(extension.buffer(), extension.offset(), extension.limit());
        final KafkaBeginExFW kafkaBeginEx = beginEx != null && beginEx.typeId() == kafkaTypeId ?
                kafkaBeginExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit()) : null;

        MessageConsumer newStream = null;

        if (kafkaBeginEx != null)
        {
            final BindingHandler factory = factories.get(kafkaBeginEx.kind());
            if (factory != null)
            {
                newStream = factory.newStream(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof(), application);
            }
        }

        return newStream;
    }
}
