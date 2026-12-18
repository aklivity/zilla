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

import static io.aklivity.zilla.runtime.binding.kafka.internal.types.ProxyAddressProtocol.STREAM;
import static io.aklivity.zilla.runtime.engine.budget.BudgetCreditor.NO_BUDGET_ID;
import static io.aklivity.zilla.runtime.engine.budget.BudgetDebitor.NO_DEBITOR_INDEX;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static io.aklivity.zilla.runtime.engine.concurrent.Signaler.NO_CANCEL_ID;
import static io.aklivity.zilla.runtime.engine.guard.GuardHandler.MASK_AUTHORIZED;
import static io.aklivity.zilla.runtime.engine.guard.GuardHandler.NOT_AUTHORIZED;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.SECONDS;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.function.LongFunction;
import java.util.function.LongSupplier;
import java.util.function.LongUnaryOperator;
import java.util.function.Supplier;

import org.agrona.collections.Int2IntHashMap;
import org.agrona.collections.Long2ObjectHashMap;

import io.aklivity.zilla.config.binding.kafka.KafkaSaslConfig;
import io.aklivity.zilla.config.binding.kafka.KafkaServerConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaBinding;
import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration;
import io.aklivity.zilla.runtime.binding.kafka.internal.config.KafkaBindingConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.config.KafkaRouteConfig;
import io.aklivity.zilla.runtime.binding.kafka.internal.config.KafkaScramMechanism;
import io.aklivity.zilla.runtime.binding.kafka.internal.events.KafkaEventContext;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.RequestHeaderFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.ResponseErrorCodeFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.ResponseHeaderFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.api_versions.ApiVersionsResponseFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.api_versions.ApiVersionsResponseKeyFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.sasl.SaslAuthenticateRequestFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.sasl.SaslAuthenticateRequestPart2FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.sasl.SaslAuthenticateResponseFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.sasl.SaslAuthenticateResponsePart2FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.sasl.SaslHandshakeMechanismResponseFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.sasl.SaslHandshakeRequestFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.sasl.SaslHandshakeResponseFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.ChallengeFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.ExtensionFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.FlushFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaApiRequestBeginExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaBeginExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaChallengeExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaFlushExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.KafkaResetExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.ProxyBeginExFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.SignalFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.budget.BudgetDebitor;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.concurrent.Signaler;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;

public final class KafkaClientApiFactory implements BindingHandler
{
    private static final long NO_AFFINITY = 0L;
    private static final int ERROR_NONE = 0;
    private static final int ERROR_ILLEGAL_SASL_STATE = 34;
    private static final int ERROR_UNSUPPORTED_VERSION = 35;
    private static final int ERROR_SASL_AUTHENTICATION_FAILED = 58;
    private static final int RESPONSE_HEADER_FIELD_SIZE_CORRELATION_ID = 4;
    private static final int RESPONSE_ERROR_CODE_SIZE = 2;
    private static final int NO_API_VERSION_RANGE = -1;
    private static final short API_VERSIONS_API_KEY = 18;
    private static final short API_VERSIONS_API_VERSION = 0;
    private static final short SASL_HANDSHAKE_API_KEY = 17;
    private static final short SASL_HANDSHAKE_API_VERSION = 1;
    private static final short SASL_AUTHENTICATE_API_KEY = 36;
    private static final short SASL_AUTHENTICATE_API_VERSION = 2;
    private static final int SIGNAL_RECONNECT = 1;

    private static final DirectBufferEx EMPTY_BUFFER = new UnsafeBufferEx();
    private static final OctetsFW EMPTY_OCTETS = new OctetsFW().wrap(EMPTY_BUFFER, 0, 0);
    private static final Consumer<OctetsFW.Builder> EMPTY_EXTENSION = ex -> {};
    private static final String16FW NULL_CLIENT_ID = new String16FW((String) null);

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();
    private final ResetFW resetRO = new ResetFW();
    private final WindowFW windowRO = new WindowFW();
    private final SignalFW signalRO = new SignalFW();
    private final FlushFW flushRO = new FlushFW();
    private final ExtensionFW extensionRO = new ExtensionFW();
    private final KafkaBeginExFW kafkaBeginExRO = new KafkaBeginExFW();
    private final KafkaFlushExFW kafkaFlushExRO = new KafkaFlushExFW();

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();
    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final ChallengeFW.Builder challengeRW = new ChallengeFW.Builder();
    private final ProxyBeginExFW.Builder proxyBeginExRW = new ProxyBeginExFW.Builder();
    private final KafkaBeginExFW.Builder kafkaBeginExRW = new KafkaBeginExFW.Builder();
    private final KafkaResetExFW.Builder kafkaResetExRW = new KafkaResetExFW.Builder();
    private final KafkaChallengeExFW.Builder kafkaChallengeExRW = new KafkaChallengeExFW.Builder();

    private final RequestHeaderFW.Builder requestHeaderRW = new RequestHeaderFW.Builder();
    private final ResponseHeaderFW responseHeaderRO = new ResponseHeaderFW();
    private final ResponseErrorCodeFW responseErrorCodeRO = new ResponseErrorCodeFW();
    private final ApiVersionsResponseFW apiVersionsResponseRO = new ApiVersionsResponseFW();
    private final ApiVersionsResponseKeyFW apiVersionsResponseKeyRO = new ApiVersionsResponseKeyFW();
    private final ApiVersionsResponseFW.Builder apiVersionsResponseRW = new ApiVersionsResponseFW.Builder();
    private final ApiVersionsResponseKeyFW.Builder apiVersionsResponseKeyRW = new ApiVersionsResponseKeyFW.Builder();

    private final SaslHandshakeRequestFW.Builder saslHandshakeRequestRW = new SaslHandshakeRequestFW.Builder();
    private final SaslAuthenticateRequestFW.Builder saslAuthenticateRequestRW = new SaslAuthenticateRequestFW.Builder();
    private final SaslAuthenticateRequestPart2FW.Builder saslAuthenticateRequestPart2RW =
        new SaslAuthenticateRequestPart2FW.Builder();
    private final SaslHandshakeResponseFW saslHandshakeResponseRO = new SaslHandshakeResponseFW();
    private final SaslHandshakeMechanismResponseFW saslHandshakeMechanismResponseRO = new SaslHandshakeMechanismResponseFW();
    private final SaslAuthenticateResponseFW saslAuthenticateResponseRO = new SaslAuthenticateResponseFW();
    private final SaslAuthenticateResponsePart2FW saslAuthenticateResponsePart2RO = new SaslAuthenticateResponsePart2FW();

    private final KafkaApiClientDecoder decodeResponseHeader = this::decodeResponseHeader;
    private final KafkaApiClientDecoder decodeResponseBody = this::decodeResponseBody;
    private final KafkaApiClientDecoder decodeResponseErrorCode = this::decodeResponseErrorCode;
    private final KafkaApiClientDecoder decodeApiVersionsResponse = this::decodeApiVersionsResponse;
    private final KafkaApiClientDecoder decodeApiVersionsResponseKeys = this::decodeApiVersionsResponseKeys;
    private final KafkaApiClientDecoder decodeApiVersionsResponseKey = this::decodeApiVersionsResponseKey;
    private final KafkaApiClientDecoder decodeSaslHandshakeResponse = this::decodeSaslHandshakeResponse;
    private final KafkaApiClientDecoder decodeSaslHandshakeMechanisms = this::decodeSaslHandshakeMechanisms;
    private final KafkaApiClientDecoder decodeSaslHandshakeMechanism = this::decodeSaslHandshakeMechanism;
    private final KafkaApiClientDecoder decodeSaslAuthenticateResponse = this::decodeSaslAuthenticateResponse;
    private final KafkaApiClientDecoder decodeIgnoreAll = this::decodeIgnoreAll;
    private final KafkaApiClientDecoder decodeReject = this::decodeReject;

    private final int kafkaTypeId;
    private final int proxyTypeId;
    private final MutableDirectBufferEx writeBuffer;
    private final MutableDirectBufferEx extBuffer;
    private final BufferPool decodePool;
    private final BufferPool encodePool;
    private final LongUnaryOperator supplyInitialId;
    private final LongUnaryOperator supplyReplyId;
    private final LongSupplier supplyTraceId;
    private final Clock clock;
    private final Signaler signaler;
    private final BindingHandler streamFactory;
    private final LongFunction<KafkaBindingConfig> supplyBinding;
    private final LongFunction<BudgetDebitor> supplyDebitor;
    private final LongFunction<KafkaClientRoute> supplyClientRoute;
    private final Long2ObjectHashMap<KafkaApiClient> clientsByAffinity;
    private final Long2ObjectHashMap<KafkaApiRefresh> refreshByRoute;
    private final KafkaEventContext event;
    private final boolean apiVersionsEnabled;
    private final Supplier<String> nonceSupplier;
    private final int reconnectDelay;

    public KafkaClientApiFactory(
        KafkaConfiguration config,
        EngineContext context,
        LongFunction<KafkaBindingConfig> supplyBinding,
        LongFunction<BudgetDebitor> supplyDebitor,
        LongFunction<KafkaClientRoute> supplyClientRoute,
        Signaler signaler,
        BindingHandler streamFactory)
    {
        this.apiVersionsEnabled = config.clientApiVersions();
        this.nonceSupplier = config.nonceSupplier();
        this.reconnectDelay = config.clientReconnectDelay();
        this.kafkaTypeId = context.supplyTypeId(KafkaBinding.NAME);
        this.proxyTypeId = context.supplyTypeId("proxy");
        this.clock = context.clock();
        this.signaler = signaler;
        this.streamFactory = streamFactory;
        this.writeBuffer = context.writeBuffer("write");
        this.extBuffer = context.writeBuffer("extension");
        this.decodePool = context.bufferPool();
        this.encodePool = context.bufferPool().duplicate();
        this.supplyInitialId = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.supplyTraceId = context::supplyTraceId;
        this.event = new KafkaEventContext(context);
        this.supplyBinding = supplyBinding;
        this.supplyDebitor = supplyDebitor;
        this.supplyClientRoute = supplyClientRoute;
        this.clientsByAffinity = new Long2ObjectHashMap<>();
        this.refreshByRoute = new Long2ObjectHashMap<>();
    }

    @FunctionalInterface
    private interface KafkaApiClientDecoder
    {
        int decode(
            KafkaApiClient client,
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            MutableDirectBufferEx buffer,
            int offset,
            int progress,
            int limit);
    }

    private int decodeResponseHeader(
        KafkaApiClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        decode:
        if (length != 0)
        {
            final ResponseHeaderFW responseHeader = responseHeaderRO.tryWrap(buffer, progress, limit);
            if (responseHeader == null)
            {
                break decode;
            }

            final int correlationIdLimit = responseHeader.limit() + RESPONSE_HEADER_FIELD_SIZE_CORRELATION_ID;
            if (correlationIdLimit > limit)
            {
                break decode;
            }

            progress = correlationIdLimit;

            final int responseBodyLength = responseHeader.length() - RESPONSE_HEADER_FIELD_SIZE_CORRELATION_ID;

            client.onDecodeResponseHeader(traceId, authorization, responseBodyLength);
        }

        return progress;
    }

    private int decodeResponseErrorCode(
        KafkaApiClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        decode:
        if (length != 0)
        {
            final ResponseErrorCodeFW responseErrorCode = responseErrorCodeRO.tryWrap(buffer, progress, limit);
            if (responseErrorCode == null)
            {
                break decode;
            }

            progress = responseErrorCode.limit();

            client.onDecodeResponseErrorCode(traceId, responseErrorCode.errorCode());
        }

        return progress;
    }

    private int decodeResponseBody(
        KafkaApiClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        if (length != 0)
        {
            final int forwarded = client.onDecodeResponseBody(traceId, authorization, budgetId, buffer, progress, limit);
            progress += forwarded;
        }

        return progress;
    }

    private int decodeApiVersionsResponse(
        KafkaApiClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        decode:
        if (length != 0)
        {
            final ResponseHeaderFW responseHeader = responseHeaderRO.tryWrap(buffer, progress, limit);
            if (responseHeader == null)
            {
                break decode;
            }

            final int correlationIdLimit = responseHeader.limit() + RESPONSE_HEADER_FIELD_SIZE_CORRELATION_ID;
            if (correlationIdLimit > limit)
            {
                break decode;
            }

            final ApiVersionsResponseFW apiVersionsResponse =
                apiVersionsResponseRO.tryWrap(buffer, correlationIdLimit, limit);
            if (apiVersionsResponse == null)
            {
                break decode;
            }

            progress = apiVersionsResponse.limit();

            final int responseBodyLength = responseHeader.length() - RESPONSE_HEADER_FIELD_SIZE_CORRELATION_ID;

            client.onDecodeApiVersionsResponse(traceId, buffer, correlationIdLimit, apiVersionsResponse.limit(),
                responseBodyLength, apiVersionsResponse.errorCode(), apiVersionsResponse.apiKeyCount());
        }

        return progress;
    }

    private int decodeApiVersionsResponseKeys(
        KafkaApiClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        client.onDecodeApiVersionsResponseKeys(traceId);

        return progress;
    }

    private int decodeApiVersionsResponseKey(
        KafkaApiClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        decode:
        if (length != 0)
        {
            final int keyOffset = progress;
            final ApiVersionsResponseKeyFW apiVersionsResponseKey = apiVersionsResponseKeyRO.tryWrap(buffer, progress, limit);
            if (apiVersionsResponseKey == null)
            {
                break decode;
            }

            progress = apiVersionsResponseKey.limit();

            client.onDecodeApiVersionsResponseKey(traceId, buffer, keyOffset, progress,
                apiVersionsResponseKey.apiKey(), apiVersionsResponseKey.minVersion(), apiVersionsResponseKey.maxVersion());
        }

        return progress;
    }

    private static boolean isSaslRequest(
        short api)
    {
        return api == SASL_HANDSHAKE_API_KEY || api == SASL_AUTHENTICATE_API_KEY;
    }

    private int decodeSaslHandshakeResponse(
        KafkaApiClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        decode:
        if (length != 0)
        {
            final ResponseHeaderFW responseHeader = responseHeaderRO.tryWrap(buffer, progress, limit);
            if (responseHeader == null)
            {
                break decode;
            }

            final SaslHandshakeResponseFW saslHandshakeResponse =
                saslHandshakeResponseRO.tryWrap(buffer, responseHeader.limit(), limit);
            if (saslHandshakeResponse == null)
            {
                break decode;
            }

            progress = saslHandshakeResponse.limit();

            client.onDecodeSaslHandshakeResponse(traceId, saslHandshakeResponse.errorCode(),
                saslHandshakeResponse.mechanismCount());
        }

        return progress;
    }

    private int decodeSaslHandshakeMechanisms(
        KafkaApiClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        client.onDecodeSaslHandshakeMechanisms(traceId);

        return progress;
    }

    private int decodeSaslHandshakeMechanism(
        KafkaApiClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        decode:
        if (length != 0)
        {
            final SaslHandshakeMechanismResponseFW mechanism =
                saslHandshakeMechanismResponseRO.tryWrap(buffer, progress, limit);
            if (mechanism == null)
            {
                break decode;
            }

            progress = mechanism.limit();

            client.onDecodeSaslHandshakeMechanism(traceId);
        }

        return progress;
    }

    private int decodeSaslAuthenticateResponse(
        KafkaApiClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        final int length = limit - progress;

        decode:
        if (length != 0)
        {
            final ResponseHeaderFW responseHeader = responseHeaderRO.tryWrap(buffer, progress, limit);
            if (responseHeader == null)
            {
                break decode;
            }

            final SaslAuthenticateResponseFW saslAuthenticateResponse =
                saslAuthenticateResponseRO.tryWrap(buffer, responseHeader.limit(), limit);
            if (saslAuthenticateResponse == null)
            {
                break decode;
            }

            final int authBytesLen = saslAuthenticateResponse.authBytesLen();
            final int authBytesLimit = saslAuthenticateResponse.limit() + Math.max(authBytesLen, 0);
            if (authBytesLimit > limit)
            {
                break decode;
            }

            final SaslAuthenticateResponsePart2FW saslAuthenticateResponsePart2 =
                saslAuthenticateResponsePart2RO.tryWrap(buffer, authBytesLimit, limit);
            if (saslAuthenticateResponsePart2 == null)
            {
                break decode;
            }

            progress = saslAuthenticateResponsePart2.limit();

            final String challenge = authBytesLen >= 0
                ? buffer.getStringWithoutLengthUtf8(saslAuthenticateResponse.limit(), authBytesLen)
                : null;

            client.onDecodeSaslAuthenticateResponse(traceId, saslAuthenticateResponse.errorCode(), challenge);
        }

        return progress;
    }

    private int decodeReject(
        KafkaApiClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        client.cleanupNet(traceId);
        client.decoder = decodeIgnoreAll;
        return limit;
    }

    private int decodeIgnoreAll(
        KafkaApiClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return limit;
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
        final long originId = begin.originId();
        final long routedId = begin.routedId();
        final long initialId = begin.streamId();
        final long affinity = begin.affinity();
        final long authorization = begin.authorization();
        final OctetsFW extension = begin.extension();
        final ExtensionFW beginEx = extensionRO.tryWrap(extension.buffer(), extension.offset(), extension.limit());
        final KafkaBeginExFW kafkaBeginEx = beginEx != null && beginEx.typeId() == kafkaTypeId ?
                kafkaBeginExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit()) : null;

        assert kafkaBeginEx.kind() == KafkaBeginExFW.KIND_API_REQUEST;
        final KafkaApiRequestBeginExFW kafkaApiBeginEx = kafkaBeginEx.apiRequest();

        MessageConsumer newStream = null;

        final KafkaBindingConfig binding = supplyBinding.apply(routedId);
        final KafkaRouteConfig resolved = binding != null
            ? binding.resolve(authorization, null)
            : null;

        final KafkaClientRoute clientRoute = resolved != null ? supplyClientRoute.apply(resolved.id) : null;

        if (resolved != null)
        {
            final long resolvedId = resolved.id;
            final short api = kafkaApiBeginEx.api();
            final short version = kafkaApiBeginEx.version();
            final int requestLength = kafkaApiBeginEx.length();
            final String16FW clientId = kafkaApiBeginEx.clientId().length() != -1
                ? new String16FW(kafkaApiBeginEx.clientId().asString())
                : NULL_CLIENT_ID;

            final boolean known = affinity == NO_AFFINITY || clientRoute.servers.containsKey(affinity);

            // an unknown id is kept out of clientsByAffinity so stray ids cannot grow it
            final KafkaApiClient client = known
                ? clientsByAffinity.computeIfAbsent(affinity, a -> newApiClient(routedId, resolvedId, a, binding, clientRoute))
                : newApiClient(routedId, resolvedId, affinity, binding, clientRoute);

            newStream = new KafkaApiStream(
                    application,
                    originId,
                    routedId,
                    initialId,
                    affinity,
                    client,
                    api,
                    version,
                    clientId,
                    requestLength)::onApp;
        }

        return newStream;
    }

    private KafkaApiClient newApiClient(
        long routedId,
        long resolvedId,
        long affinity,
        KafkaBindingConfig binding,
        KafkaClientRoute clientRoute)
    {
        return new KafkaApiClient(routedId, resolvedId, affinity, binding.servers(), clientRoute, binding.guard, binding.sasl());
    }

    private MessageConsumer newStream(
        MessageConsumer sender,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        long affinity,
        Consumer<OctetsFW.Builder> extension)
    {
        final BeginFW begin = beginRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .authorization(authorization)
                .affinity(affinity)
                .extension(extension)
                .build();

        final MessageConsumer receiver =
                streamFactory.newStream(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof(), sender);

        receiver.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());

        return receiver;
    }

    private final class KafkaApiStream
    {
        private final MessageConsumer application;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final long affinity;
        private final KafkaApiClient client;
        private final short api;
        private short version;
        private final String16FW clientId;
        private final int requestLength;

        private int state;

        private long initialSeq;
        private long initialAck;
        private int initialMax;

        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private long authorization;
        private int requestBytesSent;

        private int encodeSlot = NO_SLOT;
        private int encodeSlotOffset;

        KafkaApiStream(
            MessageConsumer application,
            long originId,
            long routedId,
            long initialId,
            long affinity,
            KafkaApiClient client,
            short api,
            short version,
            String16FW clientId,
            int requestLength)
        {
            this.application = application;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.affinity = affinity;
            this.client = client;
            this.api = api;
            this.version = version;
            this.clientId = clientId;
            this.requestLength = requestLength;
        }

        private void onApp(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onAppBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onAppData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onAppEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onAppAbort(abort);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onAppWindow(window);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onAppReset(reset);
                break;
            case FlushFW.TYPE_ID:
                final FlushFW flush = flushRO.wrap(buffer, index, index + length);
                onAppFlush(flush);
                break;
            default:
                break;
            }
        }

        private void onAppBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();

            this.authorization = begin.authorization();
            state = StreamState.openingInitial(state);

            client.enqueue(this, traceId, authorization);
        }

        private void onAppData(
            DataFW data)
        {
            final long traceId = data.traceId();
            final long budgetId = data.budgetId();
            final OctetsFW payload = data.payload();

            requestBytesSent += payload.sizeof();

            client.doNetData(traceId, budgetId, payload.buffer(), payload.offset(), payload.limit());
        }

        private void onAppEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            state = StreamState.closeInitial(state);

            if (requestBytesSent < requestLength)
            {
                cleanupIncompleteRequest(traceId);
            }
        }

        private void cleanupIncompleteRequest(
            long traceId)
        {
            if (client.pending.peek() == this && client.requestInFlight)
            {
                client.cleanupNet(traceId);
            }
            else
            {
                client.refresh.cancel(this);
                client.pending.remove(this);
                cleanupApp(traceId, EMPTY_OCTETS);
            }
        }

        private void onAppAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            state = StreamState.closeInitial(state);

            if (!client.refresh.cancel(this))
            {
                if (!(client.pending.peek() == this && client.requestInFlight))
                {
                    client.pending.remove(this);
                }

                client.cleanupNet(traceId);
            }
        }

        private void onAppWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final int padding = window.padding();

            assert acknowledge <= sequence;
            assert sequence <= replySeq;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

            this.replyAck = acknowledge;
            this.replyMax = maximum;
            this.replyPad = padding;

            state = StreamState.openReply(state);

            assert replyAck <= replySeq;

            flushEncodeSlot(window.traceId());
        }

        private void onAppReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();

            state = StreamState.closeReply(state);

            if (!client.refresh.cancel(this))
            {
                if (!(client.pending.peek() == this && client.requestInFlight))
                {
                    client.pending.remove(this);
                }

                client.cleanupNet(traceId);
            }
        }

        private void onAppFlush(
            FlushFW flush)
        {
            final long traceId = flush.traceId();
            final OctetsFW extension = flush.extension();
            final ExtensionFW flushEx = extensionRO.tryWrap(extension.buffer(), extension.offset(), extension.limit());
            final KafkaFlushExFW kafkaFlushEx = flushEx != null && flushEx.typeId() == kafkaTypeId ?
                    kafkaFlushExRO.tryWrap(extension.buffer(), extension.offset(), extension.limit()) : null;

            if (kafkaFlushEx != null && kafkaFlushEx.kind() == KafkaFlushExFW.KIND_API_FLUSH)
            {
                final short chosenVersion = kafkaFlushEx.apiFlush().version();

                this.version = chosenVersion;

                if (client.apiVersionSupported(api, chosenVersion))
                {
                    doAppWindow(traceId, 0L, 0, 0, decodePool.slotCapacity());
                    client.doEncodeRequestHeader(this, traceId, client.initialBudgetId);
                }
                else
                {
                    client.pending.poll();
                    event.apiVersionRejected(traceId, client.routedId, api, chosenVersion);
                    cleanupApp(traceId, ERROR_UNSUPPORTED_VERSION);

                    if (!client.pending.isEmpty())
                    {
                        client.doEncodeRequest(traceId);
                    }
                }
            }
        }

        private void doAppWindow(
            long traceId,
            long budgetId,
            int minInitialNoAck,
            int minInitialPad,
            int minInitialMax)
        {
            final long newInitialAck = Math.max(initialSeq - minInitialNoAck, initialAck);

            if (newInitialAck > initialAck || minInitialMax > initialMax || !StreamState.initialOpened(state))
            {
                initialAck = newInitialAck;
                assert initialAck <= initialSeq;

                initialMax = minInitialMax;

                state = StreamState.openInitial(state);

                doWindow(application, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, budgetId, minInitialPad);
            }
        }

        private void doAppBegin(
            long traceId,
            int responseLength)
        {
            if (!StreamState.replyOpening(state))
            {
                state = StreamState.openingReply(state);

                doBegin(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, affinity,
                    ex -> ex.set((b, o, l) -> kafkaBeginExRW.wrap(b, o, l)
                                                            .typeId(kafkaTypeId)
                                                            .apiResponse(ar -> ar
                                                                .length(responseLength)
                                                                .version(version))
                                                            .build()
                                                            .sizeof()));
            }
        }

        private void doAppData(
            long traceId,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            if (encodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx encodeBuffer = encodePool.buffer(encodeSlot);
                encodeBuffer.putBytes(encodeSlotOffset, buffer, offset, limit - offset);
                encodeSlotOffset += limit - offset;

                buffer = encodeBuffer;
                offset = 0;
                limit = encodeSlotOffset;
            }

            encodeAppData(traceId, buffer, offset, limit);
        }

        private void encodeAppData(
            long traceId,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            final int length = limit - offset;
            final int replyBudget = Math.max(replyMax - (int) (replySeq - replyAck), 0);
            final int reserved = Math.max(Math.min(length + replyPad, replyBudget), 0);

            flush:
            if (reserved > 0)
            {
                if (reserved < replyPad || reserved == replyPad && length > 0)
                {
                    break flush;
                }

                doData(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, NO_BUDGET_ID, reserved, buffer, offset, length, EMPTY_EXTENSION);

                replySeq += reserved;

                assert replyAck <= replySeq;
            }

            final int flushed = Math.max(reserved - replyPad, 0);
            final int remaining = length - flushed;
            if (remaining > 0)
            {
                if (encodeSlot == NO_SLOT)
                {
                    encodeSlot = encodePool.acquire(replyId);
                }

                if (encodeSlot == NO_SLOT)
                {
                    client.cleanupNet(traceId);
                }
                else
                {
                    final MutableDirectBufferEx encodeBuffer = encodePool.buffer(encodeSlot);
                    encodeBuffer.putBytes(0, buffer, offset + flushed, remaining);
                    encodeSlotOffset = remaining;
                }
            }
            else
            {
                cleanupEncodeSlot();

                if (StreamState.replyClosing(state) && !StreamState.replyClosed(state))
                {
                    doAppEnd(traceId);
                }
            }
        }

        private void flushEncodeSlot(
            long traceId)
        {
            if (encodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx buffer = encodePool.buffer(encodeSlot);
                final int limit = encodeSlotOffset;

                encodeAppData(traceId, buffer, 0, limit);
            }
        }

        private void cleanupEncodeSlot()
        {
            if (encodeSlot != NO_SLOT)
            {
                encodePool.release(encodeSlot);
                encodeSlot = NO_SLOT;
                encodeSlotOffset = 0;
            }
        }

        private void doAppEnd(
            long traceId)
        {
            if (encodeSlot != NO_SLOT)
            {
                state = StreamState.closingReply(state);
            }
            else if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                doEnd(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                        traceId, authorization, EMPTY_EXTENSION);
            }
        }

        private void doAppAbort(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(StreamState.abortingReply(state));
                doAbort(application, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, EMPTY_EXTENSION);
            }
        }

        private void doAppReset(
            long traceId,
            Flyweight extension)
        {
            if (StreamState.initialOpening(state) && !StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doReset(application, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, extension);
            }
        }

        private void doAppChallenge(
            long traceId,
            short minVersion,
            short maxVersion)
        {
            if (StreamState.initialOpening(state) && !StreamState.initialClosed(state))
            {
                final KafkaChallengeExFW kafkaChallengeEx = kafkaChallengeExRW.wrap(extBuffer, 0, extBuffer.capacity())
                        .typeId(kafkaTypeId)
                        .apiChallenge(c -> c.versions(v -> v.min(minVersion).max(maxVersion)))
                        .build();

                doWindow(application, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, 0L, 0);
                doChallenge(application, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                        traceId, authorization, kafkaChallengeEx);
            }
        }

        private void cleanupApp(
            long traceId,
            int error)
        {
            final KafkaResetExFW kafkaResetEx = kafkaResetExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .error(error)
                .build();

            cleanupApp(traceId, kafkaResetEx);
        }

        private void cleanupApp(
            long traceId,
            Flyweight extension)
        {
            doAppReset(traceId, extension);
            doAppAbort(traceId);

            cleanupEncodeSlot();
        }
    }

    private final class KafkaApiRefresh
    {
        private final KafkaClientRoute clientRoute;
        private final Deque<KafkaApiStream> waiting;
        private final LongConsumer onRefreshed;

        KafkaApiRefresh(
            KafkaClientRoute clientRoute)
        {
            this.clientRoute = clientRoute;
            this.waiting = new ArrayDeque<>();
            this.onRefreshed = this::onRefreshed;
        }

        private void await(
            KafkaApiStream stream,
            long traceId)
        {
            final boolean wasEmpty = waiting.isEmpty();
            waiting.offer(stream);

            if (wasEmpty)
            {
                if (clientRoute.hasMeta())
                {
                    clientRoute.registerMetaRefreshed(onRefreshed);
                    clientRoute.metaFlush.accept(traceId);
                }
                else
                {
                    onRefreshed(traceId);
                }
            }
        }

        private boolean cancel(
            KafkaApiStream stream)
        {
            final boolean removed = waiting.remove(stream);

            if (removed && waiting.isEmpty())
            {
                clientRoute.unregisterMetaRefreshed(onRefreshed);
            }

            return removed;
        }

        private void onRefreshed(
            long traceId)
        {
            clientRoute.unregisterMetaRefreshed(onRefreshed);

            KafkaApiStream stream;
            while ((stream = waiting.poll()) != null)
            {
                stream.cleanupApp(traceId, EMPTY_OCTETS);
            }
        }
    }

    private final class KafkaApiClient
    {
        private final long originId;
        private final long routedId;
        private final long affinity;
        private long initialId;
        private long replyId;
        private final KafkaServerConfig bootstrap;
        private final KafkaClientRoute clientRoute;
        private final GuardHandler guard;
        private final KafkaSaslConfig sasl;
        private final Deque<KafkaApiStream> pending;
        private final KafkaApiRefresh refresh;

        private MessageConsumer network;
        private int state;
        private long authorization;

        private long initialSeq;
        private long initialAck;
        private int initialMax;
        private int initialPad;
        private long initialBudgetId = NO_BUDGET_ID;
        private long initialDebIndex = NO_DEBITOR_INDEX;

        private long replySeq;
        private long replyAck;
        private int replyMax;

        private int encodeSlot = NO_SLOT;
        private int encodeSlotOffset;

        private int decodeSlot = NO_SLOT;
        private int decodeSlotOffset;
        private int decodeSlotReserved;

        private int nextCorrelationId;
        private int responseBytesRemaining;
        // not derived from decoder + pending state: distinguishes a real caller
        // request in flight from an internal ApiVersions-probe/SASL exchange,
        // which share the same decoder states but must not poll pending on completion
        private boolean requestInFlight;

        private long reconnectAt = NO_CANCEL_ID;
        private int reconnectAttempt;

        private boolean apiVersionsRequestExplicit;
        private final Int2IntHashMap apiVersionRangeByApiKey;
        private int apiVersionKeysRemaining;

        private boolean saslResolved;
        private KafkaScram scram;
        private boolean scramFinalSent;
        private int saslMechanismsRemaining;
        private long guardSession;
        private boolean guardSessionOwned;

        private BudgetDebitor initialDeb;
        private KafkaApiClientDecoder decoder;

        KafkaApiClient(
            long originId,
            long routedId,
            long affinity,
            List<KafkaServerConfig> servers,
            KafkaClientRoute clientRoute,
            GuardHandler guard,
            KafkaSaslConfig sasl)
        {
            this.originId = originId;
            this.routedId = routedId;
            this.affinity = affinity;
            this.bootstrap = servers != null && !servers.isEmpty() ? servers.get(0) : null;
            this.clientRoute = clientRoute;
            this.guard = guard;
            this.sasl = sasl;
            this.pending = new ArrayDeque<>();
            this.refresh = refreshByRoute.computeIfAbsent(clientRoute.resolvedId, id -> new KafkaApiRefresh(clientRoute));
            this.apiVersionRangeByApiKey = new Int2IntHashMap(NO_API_VERSION_RANGE);
            this.decoder = decodeReject;
        }

        private void enqueue(
            KafkaApiStream stream,
            long traceId,
            long authorization)
        {
            final boolean wasEmpty = pending.isEmpty();
            pending.offer(stream);

            if (wasEmpty)
            {
                if (!StreamState.initialOpening(state))
                {
                    doNetBegin(traceId, authorization, affinity);
                }
                else if (StreamState.replyOpened(state))
                {
                    doEncodeRequest(traceId);
                }
            }
        }

        private void doEncodeRequest(
            long traceId)
        {
            if (!apiVersionsEnabled)
            {
                final KafkaApiStream head = pending.peek();
                if (head != null)
                {
                    head.doAppWindow(traceId, 0L, 0, 0, decodePool.slotCapacity());
                    doEncodeRequestHeader(head, traceId, initialBudgetId);
                }
                return;
            }

            if (apiVersionRangeByApiKey.isEmpty())
            {
                final KafkaApiStream head = pending.peek();
                if (head != null)
                {
                    if (head.api == API_VERSIONS_API_KEY && head.version == API_VERSIONS_API_VERSION)
                    {
                        apiVersionsRequestExplicit = true;
                        head.doAppWindow(traceId, 0L, 0, 0, decodePool.slotCapacity());
                        doEncodeApiVersionsRequestExplicit(head, traceId, initialBudgetId);
                    }
                    else
                    {
                        apiVersionsRequestExplicit = false;
                        doEncodeApiVersionsRequest(traceId, initialBudgetId);
                    }
                }
                return;
            }

            if (guard != null && !saslResolved)
            {
                KafkaApiStream head;
                while ((head = pending.peek()) != null && isSaslRequest(head.api))
                {
                    pending.poll();
                    event.saslAuthenticationFailed(traceId, routedId, null);
                    head.cleanupApp(traceId, ERROR_ILLEGAL_SASL_STATE);
                }

                if (head != null)
                {
                    doEncodeSaslHandshakeRequest(traceId, initialBudgetId, head.authorization);
                }
                return;
            }

            {
                final KafkaApiStream head = pending.peek();
                if (head != null && head.api == API_VERSIONS_API_KEY && head.version == API_VERSIONS_API_VERSION)
                {
                    pending.poll();
                    head.doAppWindow(traceId, 0L, 0, 0, decodePool.slotCapacity());
                    doEncodeApiVersionsResponseSynthetic(head, traceId);
                    if (!pending.isEmpty())
                    {
                        doEncodeRequest(traceId);
                    }
                    return;
                }
            }

            KafkaApiStream head;
            while ((head = pending.peek()) != null)
            {
                if (guard != null && isSaslRequest(head.api))
                {
                    pending.poll();
                    event.saslAuthenticationFailed(traceId, routedId, null);
                    head.cleanupApp(traceId, ERROR_ILLEGAL_SASL_STATE);
                    continue;
                }

                if (apiVersionSupported(head.api, head.version))
                {
                    head.doAppWindow(traceId, 0L, 0, 0, decodePool.slotCapacity());
                    doEncodeRequestHeader(head, traceId, initialBudgetId);
                    break;
                }

                if (apiVersionRangeByApiKey.containsKey(head.api))
                {
                    final int range = apiVersionRangeByApiKey.get(head.api);
                    head.doAppChallenge(traceId, (short) (range >> 16), (short) (range & 0xFFFF));
                    break;
                }

                pending.poll();
                event.apiVersionRejected(traceId, routedId, head.api, head.version);
                head.cleanupApp(traceId, ERROR_UNSUPPORTED_VERSION);
            }
        }

        private boolean apiVersionSupported(
            short api,
            short version)
        {
            final boolean supported;
            if (apiVersionRangeByApiKey.containsKey(api))
            {
                final int range = apiVersionRangeByApiKey.get(api);
                final short minVersion = (short)(range >> 16);
                final short maxVersion = (short)(range & 0xFFFF);
                supported = version >= minVersion && version <= maxVersion;
            }
            else
            {
                supported = false;
            }

            return supported;
        }

        private void doEncodeApiVersionsRequest(
            long traceId,
            long budgetId)
        {
            final MutableDirectBufferEx encodeBuffer = writeBuffer;
            final int encodeOffset = DataFW.FIELD_OFFSET_PAYLOAD;
            final int encodeLimit = encodeBuffer.capacity();

            int encodeProgress = encodeOffset;

            final RequestHeaderFW requestHeader = requestHeaderRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                .length(0)
                .apiKey(API_VERSIONS_API_KEY)
                .apiVersion(API_VERSIONS_API_VERSION)
                .correlationId(0)
                .clientId(pending.peek().clientId)
                .build();

            encodeProgress = requestHeader.limit();

            final int correlationId = nextCorrelationId++;
            final int requestSize = encodeProgress - encodeOffset - RequestHeaderFW.FIELD_OFFSET_API_KEY;

            requestHeaderRW.wrap(encodeBuffer, requestHeader.offset(), requestHeader.limit())
                .length(requestSize)
                .apiKey(requestHeader.apiKey())
                .apiVersion(requestHeader.apiVersion())
                .correlationId(correlationId)
                .clientId(requestHeader.clientId())
                .build();

            doNetData(traceId, budgetId, encodeBuffer, encodeOffset, encodeProgress);

            decoder = decodeApiVersionsResponse;
        }

        private void doEncodeSaslHandshakeRequest(
            long traceId,
            long budgetId,
            long authorization)
        {
            final String resolved = guard.credentials(authorization);
            final boolean authorized = resolved != null;
            guardSession = authorized ? authorization : guard.reauthorize(traceId, routedId, initialId, null);
            guardSessionOwned = !authorized;

            if (!authorized && (guardSession & MASK_AUTHORIZED) == 0L)
            {
                event.saslAuthenticationFailed(traceId, routedId, null);
                cleanupNetPending(traceId, ERROR_SASL_AUTHENTICATION_FAILED);
            }
            else
            {
                final MutableDirectBufferEx encodeBuffer = writeBuffer;
                final int encodeOffset = DataFW.FIELD_OFFSET_PAYLOAD;
                final int encodeLimit = encodeBuffer.capacity();

                int encodeProgress = encodeOffset;

                final RequestHeaderFW requestHeader = requestHeaderRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                    .length(0)
                    .apiKey(SASL_HANDSHAKE_API_KEY)
                    .apiVersion(SASL_HANDSHAKE_API_VERSION)
                    .correlationId(0)
                    .clientId(pending.peek().clientId)
                    .build();

                encodeProgress = requestHeader.limit();

                final SaslHandshakeRequestFW saslHandshakeRequest =
                    saslHandshakeRequestRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                        .mechanism(sasl.mechanism.toUpperCase())
                        .build();

                encodeProgress = saslHandshakeRequest.limit();

                final int correlationId = nextCorrelationId++;
                final int requestSize = encodeProgress - encodeOffset - RequestHeaderFW.FIELD_OFFSET_API_KEY;

                requestHeaderRW.wrap(encodeBuffer, requestHeader.offset(), requestHeader.limit())
                    .length(requestSize)
                    .apiKey(requestHeader.apiKey())
                    .apiVersion(requestHeader.apiVersion())
                    .correlationId(correlationId)
                    .clientId(requestHeader.clientId())
                    .build();

                doNetData(traceId, budgetId, encodeBuffer, encodeOffset, encodeProgress);

                decoder = decodeSaslHandshakeResponse;
            }
        }

        private void onDecodeSaslHandshakeResponse(
            long traceId,
            short errorCode,
            int mechanismCount)
        {
            if (errorCode != ERROR_NONE)
            {
                event.saslAuthenticationFailed(traceId, routedId, null);
                cleanupNetPending(traceId, ERROR_SASL_AUTHENTICATION_FAILED);
            }
            else
            {
                saslMechanismsRemaining = mechanismCount;
                decoder = decodeSaslHandshakeMechanisms;
            }
        }

        private void onDecodeSaslHandshakeMechanisms(
            long traceId)
        {
            if (saslMechanismsRemaining == 0)
            {
                doEncodeSaslAuthenticateRequest(traceId, initialBudgetId);
            }
            else
            {
                decoder = decodeSaslHandshakeMechanism;
            }
        }

        private void onDecodeSaslHandshakeMechanism(
            long traceId)
        {
            saslMechanismsRemaining--;
            decoder = decodeSaslHandshakeMechanisms;
        }

        private void doEncodeSaslAuthenticateRequest(
            long traceId,
            long budgetId)
        {
            final String username = guard.identity(guardSession);
            final KafkaScramMechanism mechanism = KafkaScramMechanism.forMechanismName(sasl.mechanism.toUpperCase());

            if (mechanism != null)
            {
                scram = new KafkaScram(mechanism, username, nonceSupplier.get());
                scramFinalSent = false;
                doEncodeSaslAuthenticateRequest(traceId, budgetId, scram.clientFirst());
            }
            else
            {
                final String password = guard.credentials(guardSession);
                doEncodeSaslAuthenticateRequest(traceId, budgetId, "\0" + username + "\0" + password);
            }
        }

        private void doEncodeSaslAuthenticateRequest(
            long traceId,
            long budgetId,
            String authBytes)
        {
            final MutableDirectBufferEx encodeBuffer = writeBuffer;
            final int encodeOffset = DataFW.FIELD_OFFSET_PAYLOAD;
            final int encodeLimit = encodeBuffer.capacity();

            int encodeProgress = encodeOffset;

            final RequestHeaderFW requestHeader = requestHeaderRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                .length(0)
                .apiKey(SASL_AUTHENTICATE_API_KEY)
                .apiVersion(SASL_AUTHENTICATE_API_VERSION)
                .correlationId(0)
                .clientId(pending.peek().clientId)
                .build();

            encodeProgress = requestHeader.limit();

            final byte[] authBytesValue = authBytes.getBytes(UTF_8);

            final SaslAuthenticateRequestFW saslAuthenticateRequest =
                saslAuthenticateRequestRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                    .taggedFields(0)
                    .authBytesLen(authBytesValue.length)
                    .build();

            encodeBuffer.putBytes(saslAuthenticateRequest.limit(), authBytesValue);

            encodeProgress = saslAuthenticateRequestPart2RW
                .wrap(encodeBuffer, saslAuthenticateRequest.limit() + authBytesValue.length, encodeLimit)
                .taggedFields(0)
                .build()
                .limit();

            final int correlationId = nextCorrelationId++;
            final int requestSize = encodeProgress - encodeOffset - RequestHeaderFW.FIELD_OFFSET_API_KEY;

            requestHeaderRW.wrap(encodeBuffer, requestHeader.offset(), requestHeader.limit())
                .length(requestSize)
                .apiKey(requestHeader.apiKey())
                .apiVersion(requestHeader.apiVersion())
                .correlationId(correlationId)
                .clientId(requestHeader.clientId())
                .build();

            doNetData(traceId, budgetId, encodeBuffer, encodeOffset, encodeProgress);

            decoder = decodeSaslAuthenticateResponse;
        }

        private void onDecodeSaslAuthenticateResponse(
            long traceId,
            short errorCode,
            String challenge)
        {
            if (errorCode != ERROR_NONE)
            {
                onSaslAuthenticateFailed(traceId);
            }
            else if (scram != null && !scramFinalSent)
            {
                final String clientFinal = challenge != null
                    ? scram.clientFinal(challenge, guard.credentials(guardSession))
                    : null;

                if (clientFinal == null)
                {
                    onSaslAuthenticateFailed(traceId);
                }
                else
                {
                    scramFinalSent = true;
                    doEncodeSaslAuthenticateRequest(traceId, initialBudgetId, clientFinal);
                }
            }
            else if (scram != null && (challenge == null || !scram.verify(challenge)))
            {
                onSaslAuthenticateFailed(traceId);
            }
            else
            {
                scram = null;
                saslResolved = true;
                decoder = decodeResponseHeader;
                doEncodeRequest(traceId);
            }
        }

        private void onSaslAuthenticateFailed(
            long traceId)
        {
            scram = null;
            event.saslAuthenticationFailed(traceId, routedId, guard.identity(guardSession));
            cleanupNetPending(traceId, ERROR_SASL_AUTHENTICATION_FAILED);
        }

        private void encodeRequestHeader(
            KafkaApiStream stream,
            long traceId,
            long budgetId)
        {
            requestInFlight = true;

            final MutableDirectBufferEx encodeBuffer = writeBuffer;
            final int encodeOffset = DataFW.FIELD_OFFSET_PAYLOAD;
            final int encodeLimit = encodeBuffer.capacity();

            int encodeProgress = encodeOffset;

            final RequestHeaderFW requestHeader = requestHeaderRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                .length(0)
                .apiKey(stream.api)
                .apiVersion(stream.version)
                .correlationId(0)
                .clientId(stream.clientId)
                .build();

            encodeProgress = requestHeader.limit();

            final int correlationId = nextCorrelationId++;
            final int requestSize = encodeProgress - encodeOffset - RequestHeaderFW.FIELD_OFFSET_API_KEY +
                stream.requestLength;

            requestHeaderRW.wrap(encodeBuffer, requestHeader.offset(), requestHeader.limit())
                .length(requestSize)
                .apiKey(requestHeader.apiKey())
                .apiVersion(requestHeader.apiVersion())
                .correlationId(correlationId)
                .clientId(requestHeader.clientId())
                .build();

            doNetData(traceId, budgetId, encodeBuffer, encodeOffset, encodeProgress);
        }

        private void doEncodeRequestHeader(
            KafkaApiStream stream,
            long traceId,
            long budgetId)
        {
            encodeRequestHeader(stream, traceId, budgetId);

            decoder = decodeResponseHeader;
        }

        private void doEncodeApiVersionsRequestExplicit(
            KafkaApiStream stream,
            long traceId,
            long budgetId)
        {
            encodeRequestHeader(stream, traceId, budgetId);

            decoder = decodeApiVersionsResponse;
        }

        private void doEncodeApiVersionsResponseSynthetic(
            KafkaApiStream stream,
            long traceId)
        {
            final int apiKeyCount = apiVersionRangeByApiKey.size();
            final int responseBodyLength = 6 + apiKeyCount * 6;

            stream.doAppBegin(traceId, responseBodyLength);

            final MutableDirectBufferEx encodeBuffer = writeBuffer;
            final int encodeOffset = DataFW.FIELD_OFFSET_PAYLOAD;
            final int encodeLimit = encodeBuffer.capacity();

            int encodeProgress = encodeOffset;

            final ApiVersionsResponseFW apiVersionsResponse =
                apiVersionsResponseRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                    .errorCode((short) ERROR_NONE)
                    .apiKeyCount(apiKeyCount)
                    .build();

            encodeProgress = apiVersionsResponse.limit();

            for (Map.Entry<Integer, Integer> entry : apiVersionRangeByApiKey.entrySet())
            {
                final short apiKey = (short)(int) entry.getKey();
                final int range = entry.getValue();
                final short minVersion = (short)(range >> 16);
                final short maxVersion = (short)(range & 0xFFFF);

                final ApiVersionsResponseKeyFW apiVersionsResponseKey =
                    apiVersionsResponseKeyRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                        .apiKey(apiKey)
                        .minVersion(minVersion)
                        .maxVersion(maxVersion)
                        .build();

                encodeProgress = apiVersionsResponseKey.limit();
            }

            stream.doAppData(traceId, encodeBuffer, encodeOffset, encodeProgress);
            stream.doAppEnd(traceId);
        }

        private void onNet(
            int msgTypeId,
            DirectBufferEx buffer,
            int index,
            int length)
        {
            switch (msgTypeId)
            {
            case BeginFW.TYPE_ID:
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                onNetBegin(begin);
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                onNetData(data);
                break;
            case EndFW.TYPE_ID:
                final EndFW end = endRO.wrap(buffer, index, index + length);
                onNetEnd(end);
                break;
            case AbortFW.TYPE_ID:
                final AbortFW abort = abortRO.wrap(buffer, index, index + length);
                onNetAbort(abort);
                break;
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onNetReset(reset);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onNetWindow(window);
                break;
            default:
                break;
            }
        }

        private void onNetBegin(
            BeginFW begin)
        {
            final long traceId = begin.traceId();

            authorization = begin.authorization();
            state = StreamState.openingReply(state);

            doNetWindow(traceId, 0L, 0, 0, decodePool.slotCapacity());
        }

        private void onNetData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final long budgetId = data.budgetId();

            assert acknowledge <= sequence;
            assert sequence >= replySeq;

            replySeq = sequence + data.reserved();
            authorization = data.authorization();

            assert replyAck <= replySeq;

            if (replySeq > replyAck + replyMax)
            {
                cleanupNet(traceId);
            }
            else
            {
                if (decodeSlot == NO_SLOT)
                {
                    decodeSlot = decodePool.acquire(initialId);
                }

                if (decodeSlot == NO_SLOT)
                {
                    cleanupNet(traceId);
                }
                else
                {
                    final OctetsFW payload = data.payload();
                    int reserved = data.reserved();
                    int offset = payload.offset();
                    int limit = payload.limit();

                    final MutableDirectBufferEx buffer = decodePool.buffer(decodeSlot);
                    buffer.putBytes(decodeSlotOffset, payload.buffer(), offset, limit - offset);
                    decodeSlotOffset += limit - offset;
                    decodeSlotReserved += reserved;

                    offset = 0;
                    limit = decodeSlotOffset;
                    reserved = decodeSlotReserved;

                    decodeNet(traceId, authorization, budgetId, reserved, buffer, offset, limit);
                }
            }
        }

        private void onNetEnd(
            EndFW end)
        {
            final long traceId = end.traceId();

            state = StreamState.closeReply(state);
            doNetEnd(traceId, authorization);

            if (StreamState.closed(state))
            {
                onNetClosed(traceId);
            }
        }

        private void onNetAbort(
            AbortFW abort)
        {
            final long traceId = abort.traceId();

            state = StreamState.closeReply(state);
            doNetAbort(traceId);

            if (StreamState.closed(state))
            {
                onNetClosed(traceId);
            }
        }

        private void onNetReset(
            ResetFW reset)
        {
            final long traceId = reset.traceId();

            state = StreamState.closeInitial(state);
            doNetReset(traceId);

            if (StreamState.closed(state))
            {
                onNetClosed(traceId);
            }
        }

        private void onNetWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final int maximum = window.maximum();
            final long traceId = window.traceId();
            final long budgetId = window.budgetId();
            final int padding = window.padding();

            assert acknowledge <= sequence;
            assert sequence <= initialSeq;
            assert acknowledge >= initialAck;
            assert maximum + acknowledge >= initialMax + initialAck;

            this.initialAck = acknowledge;
            this.initialMax = maximum;
            this.initialPad = padding;
            this.initialBudgetId = budgetId;

            assert initialAck <= initialSeq;

            this.authorization = window.authorization();

            final boolean notYetAttached = nextCorrelationId == 0;

            if (!StreamState.initialOpened(state))
            {
                this.reconnectAttempt = 0;
            }

            state = StreamState.openInitial(state);

            if (initialBudgetId != NO_BUDGET_ID && initialDebIndex == NO_DEBITOR_INDEX)
            {
                initialDeb = supplyDebitor.apply(initialBudgetId);
                initialDebIndex = initialDeb.acquire(initialBudgetId, initialId, buf -> doNetData(traceId));
                assert initialDebIndex != NO_DEBITOR_INDEX;
            }

            doNetData(traceId);

            if (notYetAttached && !pending.isEmpty())
            {
                doEncodeRequest(traceId);
            }
        }

        private void doNetData(
            long traceId)
        {
            if (encodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx buffer = encodePool.buffer(encodeSlot);
                final int limit = encodeSlotOffset;

                encodeNet(traceId, authorization, initialBudgetId, buffer, 0, limit);
            }
        }

        private void doNetBegin(
            long traceId,
            long authorization,
            long affinity)
        {
            final KafkaServerConfig broker = clientRoute.servers.get(affinity);

            if (!StreamState.initialOpening(state) && broker == null && affinity != NO_AFFINITY)
            {
                KafkaApiStream stream;
                while ((stream = pending.poll()) != null)
                {
                    refresh.await(stream, traceId);
                }
            }
            else if (!StreamState.initialOpening(state))
            {
                assert state == 0;

                final KafkaServerConfig server = broker != null ? broker : bootstrap;

                this.initialId = supplyInitialId.applyAsLong(routedId);
                this.replyId = supplyReplyId.applyAsLong(initialId);

                state = StreamState.openingInitial(state);

                Consumer<OctetsFW.Builder> extension = EMPTY_EXTENSION;

                if (server != null)
                {
                    extension = e -> e.set((b, o, l) -> proxyBeginExRW.wrap(b, o, l)
                        .typeId(proxyTypeId)
                        .address(a -> a.inet(i -> i.protocol(p -> p.set(STREAM))
                            .source("0.0.0.0")
                            .destination(server.host)
                            .sourcePort(0)
                            .destinationPort(server.port)))
                        .infos(i -> i.item(ii -> ii.authority(server.host)))
                        .build()
                        .sizeof());
                }

                network = KafkaClientApiFactory.this.newStream(this::onNet, originId, routedId, initialId,
                        initialSeq, initialAck, state, initialMax, traceId, authorization, affinity, extension);
            }
        }

        private void doNetData(
            long traceId,
            long budgetId,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            if (encodeSlot != NO_SLOT)
            {
                final MutableDirectBufferEx encodeBuffer = encodePool.buffer(encodeSlot);
                encodeBuffer.putBytes(encodeSlotOffset, buffer, offset, limit - offset);
                encodeSlotOffset += limit - offset;

                buffer = encodeBuffer;
                offset = 0;
                limit = encodeSlotOffset;
            }

            encodeNet(traceId, authorization, budgetId, buffer, offset, limit);
        }

        private void doNetEnd(
            long traceId,
            long authorization)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(state);

                doEnd(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, EMPTY_EXTENSION);
            }

            cleanupEncodeSlot();
            cleanupBudget();

            deauthorizeGuardSession();

            if (StreamState.closed(state))
            {
                onNetClosed(traceId);
            }
        }

        private void doNetAbort(
            long traceId)
        {
            if (!StreamState.initialClosed(state))
            {
                state = StreamState.closeInitial(StreamState.abortingInitial(state));

                doAbort(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, EMPTY_EXTENSION);
            }

            cleanupEncodeSlot();
            cleanupBudget();

            deauthorizeGuardSession();

            if (StreamState.closed(state))
            {
                onNetClosed(traceId);
            }
        }

        private void doNetReset(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);

                doReset(network, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, EMPTY_OCTETS);
            }

            cleanupDecodeSlot();

            deauthorizeGuardSession();

            if (StreamState.closed(state))
            {
                onNetClosed(traceId);
            }
        }

        private void deauthorizeGuardSession()
        {
            if (guardSessionOwned && (guardSession & MASK_AUTHORIZED) != 0)
            {
                guard.deauthorize(guardSession);
                guardSession = NOT_AUTHORIZED;
                guardSessionOwned = false;
            }
        }

        private void doNetWindow(
            long traceId,
            long budgetId,
            int minReplyNoAck,
            int minReplyPad,
            int minReplyMax)
        {
            final long newReplyAck = Math.max(replySeq - minReplyNoAck, replyAck);

            if (newReplyAck > replyAck || minReplyMax > replyMax || !StreamState.replyOpened(state))
            {
                replyAck = newReplyAck;
                assert replyAck <= replySeq;

                replyMax = minReplyMax;

                state = StreamState.openReply(state);

                doWindow(network, originId, routedId, replyId, replySeq, replyAck, state, replyMax,
                    traceId, authorization, budgetId, minReplyPad);
            }
        }

        private void encodeNet(
            long traceId,
            long authorization,
            long budgetId,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            final int length = limit - offset;
            final int initialBudget = Math.max(initialMax - (int) (initialSeq - initialAck), 0);
            final int reservedMax = Math.max(Math.min(length + initialPad, initialBudget), 0);

            int reserved = reservedMax;

            flush:
            if (reserved > 0)
            {
                boolean claimed = false;

                if (initialDebIndex != NO_DEBITOR_INDEX)
                {
                    reserved = initialDeb.claim(traceId, initialDebIndex, initialId, reserved, reserved, 0);
                    claimed = reserved > 0;
                }

                if (reserved < initialPad || reserved == initialPad && length > 0)
                {
                    break flush;
                }

                doData(network, originId, routedId, initialId, initialSeq, initialAck, state, initialMax,
                    traceId, authorization, budgetId, reserved, buffer, offset, length, EMPTY_EXTENSION);

                initialSeq += reserved;

                assert initialAck <= initialSeq;
            }

            final int flushed = Math.max(reserved - initialPad, 0);
            final int remaining = length - flushed;
            if (remaining > 0)
            {
                if (encodeSlot == NO_SLOT)
                {
                    encodeSlot = encodePool.acquire(initialId);
                }

                if (encodeSlot == NO_SLOT)
                {
                    cleanupNet(traceId);
                }
                else
                {
                    final MutableDirectBufferEx encodeBuffer = encodePool.buffer(encodeSlot);
                    encodeBuffer.putBytes(0, buffer, offset + flushed, remaining);
                    encodeSlotOffset = remaining;
                }
            }
            else
            {
                cleanupEncodeSlot();
            }
        }

        private void decodeNet(
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            MutableDirectBufferEx buffer,
            int offset,
            int limit)
        {
            KafkaApiClientDecoder previous = null;
            int progress = offset;
            while (progress <= limit && previous != decoder)
            {
                previous = decoder;
                progress = decoder.decode(this, traceId, authorization, budgetId, reserved, buffer, offset, progress, limit);
            }

            if (progress < limit)
            {
                if (decodeSlot == NO_SLOT)
                {
                    decodeSlot = decodePool.acquire(initialId);
                }

                if (decodeSlot == NO_SLOT)
                {
                    cleanupNet(traceId);
                }
                else
                {
                    final MutableDirectBufferEx decodeBuffer = decodePool.buffer(decodeSlot);
                    decodeBuffer.putBytes(0, buffer, progress, limit - progress);
                    decodeSlotOffset = limit - progress;
                    decodeSlotReserved = (limit - progress) * reserved / (limit - offset);
                }

                doNetWindow(traceId, budgetId, decodeSlotOffset, 0, replyMax);
            }
            else
            {
                cleanupDecodeSlot();

                if (reserved > 0)
                {
                    doNetWindow(traceId, budgetId, 0, 0, replyMax);
                }
            }
        }

        private void onDecodeApiVersionsResponse(
            long traceId,
            DirectBufferEx buffer,
            int offset,
            int limit,
            int responseBodyLength,
            short errorCode,
            int apiKeyCount)
        {
            if (errorCode != ERROR_NONE)
            {
                cleanupNetPending(traceId, errorCode);
            }
            else
            {
                apiVersionKeysRemaining = apiKeyCount;

                if (apiVersionsRequestExplicit)
                {
                    responseBytesRemaining = responseBodyLength;

                    final KafkaApiStream head = pending.peek();
                    if (head != null)
                    {
                        head.doAppBegin(traceId, responseBodyLength);
                    }
                }

                forwardApiVersionsResponseBytes(traceId, buffer, offset, limit);
                decoder = decodeApiVersionsResponseKeys;
            }
        }

        private void onDecodeApiVersionsResponseKeys(
            long traceId)
        {
            if (apiVersionKeysRemaining == 0)
            {
                if (apiVersionsRequestExplicit)
                {
                    apiVersionsRequestExplicit = false;
                    onResponseComplete(traceId);
                }
                else
                {
                    decoder = decodeResponseHeader;
                    doEncodeRequest(traceId);
                }
            }
            else
            {
                decoder = decodeApiVersionsResponseKey;
            }
        }

        private void onDecodeApiVersionsResponseKey(
            long traceId,
            DirectBufferEx buffer,
            int offset,
            int limit,
            short apiKey,
            short minVersion,
            short maxVersion)
        {
            final int range = (minVersion << Short.SIZE) | (maxVersion & 0xFFFF);
            apiVersionRangeByApiKey.put(apiKey, range);
            apiVersionKeysRemaining--;

            forwardApiVersionsResponseBytes(traceId, buffer, offset, limit);
            decoder = decodeApiVersionsResponseKeys;
        }

        private void forwardApiVersionsResponseBytes(
            long traceId,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            if (apiVersionsRequestExplicit)
            {
                final KafkaApiStream head = pending.peek();
                if (head != null)
                {
                    head.doAppData(traceId, buffer, offset, limit);
                    responseBytesRemaining -= limit - offset;
                }
            }
        }

        private void onDecodeResponseHeader(
            long traceId,
            long authorization,
            int responseBodyLength)
        {
            if (responseBodyLength == RESPONSE_ERROR_CODE_SIZE)
            {
                decoder = decodeResponseErrorCode;
            }
            else
            {
                final KafkaApiStream head = pending.peek();
                if (head != null)
                {
                    responseBytesRemaining = responseBodyLength;
                    head.doAppBegin(traceId, responseBodyLength);

                    if (responseBodyLength == 0)
                    {
                        onResponseComplete(traceId);
                    }
                }

                decoder = decodeResponseBody;
            }
        }

        private void onDecodeResponseErrorCode(
            long traceId,
            short errorCode)
        {
            requestInFlight = false;

            final KafkaApiStream head = pending.poll();
            if (head != null)
            {
                if (errorCode == ERROR_UNSUPPORTED_VERSION)
                {
                    event.apiVersionRejected(traceId, routedId, head.api, head.version);
                    apiVersionRangeByApiKey.clear();
                }

                head.cleanupApp(traceId, errorCode);
            }

            decoder = decodeResponseHeader;

            if (!pending.isEmpty())
            {
                doEncodeRequest(traceId);
            }
        }

        private int onDecodeResponseBody(
            long traceId,
            long authorization,
            long budgetId,
            DirectBufferEx buffer,
            int progress,
            int limit)
        {
            final KafkaApiStream head = pending.peek();
            final int available = Math.min(limit - progress, responseBytesRemaining);

            int forwarded = 0;
            if (head != null && available > 0)
            {
                head.doAppData(traceId, buffer, progress, progress + available);
                forwarded = available;
                responseBytesRemaining -= available;
            }

            if (responseBytesRemaining == 0)
            {
                onResponseComplete(traceId);
            }

            return forwarded;
        }

        private void onResponseComplete(
            long traceId)
        {
            requestInFlight = false;

            final KafkaApiStream head = pending.poll();
            if (head != null)
            {
                head.doAppEnd(traceId);
            }

            decoder = decodeResponseHeader;

            if (!pending.isEmpty())
            {
                doEncodeRequest(traceId);
            }
        }

        private void cleanupAppActive(
            long traceId,
            Flyweight extension)
        {
            if (requestInFlight)
            {
                requestInFlight = false;

                final KafkaApiStream head = pending.poll();
                if (head != null)
                {
                    head.cleanupApp(traceId, extension);
                }
            }
        }

        private void doNetSignalReconnect(
            long traceId)
        {
            if (!pending.isEmpty())
            {
                if (reconnectDelay != 0)
                {
                    if (reconnectAt != NO_CANCEL_ID)
                    {
                        signaler.cancel(reconnectAt);
                    }

                    this.reconnectAt = signaler.signalAt(
                        clock.millis() + Math.min(50 << reconnectAttempt++, SECONDS.toMillis(reconnectDelay)),
                        SIGNAL_RECONNECT,
                        this::onNetSignalReconnect);
                }
                else
                {
                    doNetBegin(traceId, authorization, affinity);
                }
            }
        }

        private void onNetSignalReconnect(
            int signalId)
        {
            assert signalId == SIGNAL_RECONNECT;

            this.reconnectAt = NO_CANCEL_ID;

            if (!pending.isEmpty())
            {
                final long traceId = supplyTraceId.getAsLong();
                doNetBegin(traceId, authorization, affinity);
            }
        }

        private void onNetClosed(
            long traceId)
        {
            assert StreamState.closed(state);

            cleanupAppActive(traceId, EMPTY_OCTETS);
            cleanupDecodeSlot();
            cleanupEncodeSlot();
            cleanupBudget();

            state = 0;

            initialSeq = 0;
            initialAck = 0;
            initialMax = 0;
            initialPad = 0;
            initialBudgetId = NO_BUDGET_ID;

            replySeq = 0;
            replyAck = 0;
            replyMax = 0;

            nextCorrelationId = 0;
            responseBytesRemaining = 0;
            apiVersionKeysRemaining = 0;
            saslMechanismsRemaining = 0;

            requestInFlight = false;
            apiVersionsRequestExplicit = false;

            // a disconnect is not evidence the broker's supported versions changed;
            // apiVersionRangeByApiKey survives reconnect and is only invalidated
            // reactively, by an UNSUPPORTED_VERSION response to a real request
            saslResolved = false;

            decoder = decodeReject;

            doNetSignalReconnect(traceId);
        }

        private void cleanupNetPending(
            long traceId,
            int error)
        {
            final KafkaResetExFW kafkaResetEx = kafkaResetExRW.wrap(extBuffer, 0, extBuffer.capacity())
                .typeId(kafkaTypeId)
                .error(error)
                .build();

            KafkaApiStream stream;
            while ((stream = pending.poll()) != null)
            {
                stream.cleanupApp(traceId, kafkaResetEx);
            }

            doNetReset(traceId);
            doNetAbort(traceId);

            apiVersionRangeByApiKey.clear();
        }

        private void cleanupNet(
            long traceId)
        {
            doNetReset(traceId);
            doNetAbort(traceId);
        }

        private void cleanupDecodeSlot()
        {
            if (decodeSlot != NO_SLOT)
            {
                decodePool.release(decodeSlot);
                decodeSlot = NO_SLOT;
                decodeSlotOffset = 0;
                decodeSlotReserved = 0;
            }
        }

        private void cleanupEncodeSlot()
        {
            if (encodeSlot != NO_SLOT)
            {
                encodePool.release(encodeSlot);
                encodeSlot = NO_SLOT;
                encodeSlotOffset = 0;
            }
        }

        private void cleanupBudget()
        {
            if (initialDebIndex != NO_DEBITOR_INDEX)
            {
                initialDeb.release(initialDebIndex, initialId);
                initialDebIndex = NO_DEBITOR_INDEX;
            }
        }
    }

    private void doBegin(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        long affinity,
        Consumer<OctetsFW.Builder> extension)
    {
        final BeginFW begin = beginRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .authorization(authorization)
                .affinity(affinity)
                .extension(extension)
                .build();

        receiver.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());
    }

    private void doData(
        MessageConsumer receiver,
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
        DirectBufferEx payload,
        int offset,
        int length,
        Consumer<OctetsFW.Builder> extension)
    {
        final DataFW data = dataRW.wrap(writeBuffer, 0, writeBuffer.capacity())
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
                .reserved(reserved)
                .payload(payload, offset, length)
                .extension(extension)
                .build();

        receiver.accept(data.typeId(), data.buffer(), data.offset(), data.sizeof());
    }

    private void doEnd(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        Consumer<OctetsFW.Builder> extension)
    {
        final EndFW end = endRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .authorization(authorization)
                .extension(extension)
                .build();

        receiver.accept(end.typeId(), end.buffer(), end.offset(), end.sizeof());
    }

    private void doAbort(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        Consumer<OctetsFW.Builder> extension)
    {
        final AbortFW abort = abortRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .authorization(authorization)
                .extension(extension)
                .build();

        receiver.accept(abort.typeId(), abort.buffer(), abort.offset(), abort.sizeof());
    }

    private void doWindow(
        MessageConsumer sender,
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
        int padding)
    {
        final WindowFW window = windowRW.wrap(writeBuffer, 0, writeBuffer.capacity())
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
                .padding(padding)
                .build();

        sender.accept(window.typeId(), window.buffer(), window.offset(), window.sizeof());
    }

    private void doReset(
        MessageConsumer sender,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        Flyweight extension)
    {
        final ResetFW reset = resetRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .authorization(authorization)
                .extension(extension.buffer(), extension.offset(), extension.sizeof())
                .build();

        sender.accept(reset.typeId(), reset.buffer(), reset.offset(), reset.sizeof());
    }

    private void doChallenge(
        MessageConsumer sender,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long authorization,
        Flyweight extension)
    {
        final ChallengeFW challenge = challengeRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .authorization(authorization)
                .extension(extension.buffer(), extension.offset(), extension.sizeof())
                .build();

        sender.accept(challenge.typeId(), challenge.buffer(), challenge.offset(), challenge.sizeof());
    }
}
