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

import static io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration.KAFKA_CLIENT_ID_DEFAULT;
import static io.aklivity.zilla.runtime.engine.guard.GuardHandler.MASK_AUTHORIZED;
import static io.aklivity.zilla.runtime.engine.guard.GuardHandler.NOT_AUTHORIZED;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.List;
import java.util.Map;
import java.util.function.LongUnaryOperator;
import java.util.function.Supplier;

import org.agrona.collections.LongLongConsumer;
import org.agrona.collections.Object2ObjectHashMap;

import io.aklivity.zilla.config.binding.kafka.KafkaSaslConfig;
import io.aklivity.zilla.config.binding.kafka.KafkaServerConfig;
import io.aklivity.zilla.runtime.binding.kafka.identity.KafkaClientIdSupplier;
import io.aklivity.zilla.runtime.binding.kafka.internal.KafkaConfiguration;
import io.aklivity.zilla.runtime.binding.kafka.internal.config.KafkaScramMechanism;
import io.aklivity.zilla.runtime.binding.kafka.internal.events.KafkaEventContext;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.RequestHeaderFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.ResponseHeaderFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.sasl.SaslAuthenticateRequestFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.sasl.SaslAuthenticateRequestPart2FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.sasl.SaslAuthenticateResponseFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.sasl.SaslAuthenticateResponsePart2FW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.sasl.SaslHandshakeMechanismResponseFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.sasl.SaslHandshakeRequestFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.codec.sasl.SaslHandshakeResponseFW;
import io.aklivity.zilla.runtime.binding.kafka.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;

public abstract class KafkaClientSaslHandshaker
{
    private static final short SASL_HANDSHAKE_API_KEY = 17;
    private static final short SASL_HANDSHAKE_API_VERSION = 1;

    private static final short SASL_AUTHENTICATE_API_KEY = 36;
    private static final short SASL_AUTHENTICATE_API_VERSION = 2;
    private static final int ERROR_NONE = 0;
    private static final int ERROR_CORRUPT_MESSAGE = 2;
    private static final int ERROR_OFFSET_METADATA_TOO_LARGE = 12;
    private static final int ERROR_MESSAGE_TOO_LARGE = 10;
    private static final int ERROR_RECORD_LIST_TOO_LARGE = 18;
    private static final int ERROR_TOPIC_AUTHORIZATION_FAILED = 29;
    private static final int ERROR_CLUSTER_AUTHORIZATION_FAILED = 31;
    private static final int ERROR_GROUP_AUTHORIZATION_FAILED = 30;
    private static final int ERROR_UNSUPPORTED_VERSION = 35;
    private static final int ERROR_SASL_AUTHENTICATION_FAILED = 58;
    private static final int ERROR_TRANSACTIONAL_ID_AUTHORIZATION_FAILED = 53;
    private static final int ERROR_INVALID_RECORD = 87;

    private static final String IDENTITY_TEMPLATE = "{identity}";
    private static final String CREDENTIALS_TEMPLATE = "{credentials}";

    private static final byte[] SASL_OAUTHBEARER_GS2_HEADER = "n,,".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] SASL_OAUTHBEARER_AUTH_BEARER = "auth=Bearer ".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] SASL_OAUTHBEARER_END = new byte[]{0x01, 0x01};

    private static final String16FW KAFKA_CLIENT_ID_DEFAULT_VALUE = new String16FW(KAFKA_CLIENT_ID_DEFAULT);

    private final RequestHeaderFW.Builder requestHeaderRW = new RequestHeaderFW.Builder();
    private final SaslHandshakeRequestFW.Builder saslHandshakeRequestRW = new SaslHandshakeRequestFW.Builder();
    private final SaslAuthenticateRequestFW.Builder saslAuthenticateRequestRW = new SaslAuthenticateRequestFW.Builder();
    private final SaslAuthenticateRequestPart2FW.Builder saslAuthenticateRequestPart2RW =
        new SaslAuthenticateRequestPart2FW.Builder();

    private final ResponseHeaderFW responseHeaderRO = new ResponseHeaderFW();
    private final SaslHandshakeResponseFW saslHandshakeResponseRO = new SaslHandshakeResponseFW();
    private final SaslHandshakeMechanismResponseFW saslHandshakeMechanismResponseRO = new SaslHandshakeMechanismResponseFW();
    private final SaslAuthenticateResponseFW saslAuthenticateResponseRO = new SaslAuthenticateResponseFW();
    private final SaslAuthenticateResponsePart2FW saslAuthenticateResponsePart2RO = new SaslAuthenticateResponsePart2FW();
    private final KafkaEventContext event;

    private KafkaSaslClientDecoder decodeSaslPlainAuthenticate = this::decodeSaslPlainAuthenticate;
    private KafkaSaslClientDecoder decodeSaslScramAuthenticateFirst = this::decodeSaslScramAuthenticateFirst;
    private KafkaSaslClientDecoder decodeSaslScramAuthenticateFinal = this::decodeSaslScramAuthenticateFinal;
    private KafkaSaslClientDecoder decodeSaslOauthBearerAuthenticate = this::decodeSaslOauthBearerAuthenticate;

    private final SecureRandom random = new SecureRandom();

    private final MutableDirectBufferEx authBytesBuffer;

    private Supplier<String> nonceSupplier;

    private final Map<KafkaServerConfig, String16FW> clientIdsByServer;

    protected final KafkaClientIdSupplier clientIdSupplier;
    protected final LongUnaryOperator supplyInitialId;
    protected final LongUnaryOperator supplyReplyId;
    protected final MutableDirectBufferEx writeBuffer;

    public KafkaClientSaslHandshaker(
        KafkaConfiguration config,
        EngineContext context)
    {
        this.clientIdSupplier = KafkaClientIdSupplier.instantiate(config);
        this.supplyInitialId = context::supplyInitialId;
        this.supplyReplyId = context::supplyReplyId;
        this.writeBuffer = context.writeBuffer("write");
        this.authBytesBuffer = new UnsafeBufferEx(new byte[writeBuffer.capacity()]);
        this.nonceSupplier = config.nonceSupplier();
        this.clientIdsByServer = new Object2ObjectHashMap<>();
        this.event = new KafkaEventContext(context);
    }

    public abstract class KafkaSaslClient
    {
        protected final KafkaSaslConfig sasl;
        protected final long originId;
        protected final long routedId;
        protected final KafkaServerConfig server;
        protected final String16FW clientId;

        protected long initialId;
        protected long replyId;

        protected int nextRequestId;

        private int decodableResponseBytes;
        private int decodableMechanisms;
        private KafkaScram scram;
        private String scramFinal;
        private LongLongConsumer encodeSaslAuthenticate;
        private KafkaSaslClientDecoder decodeSaslAuthenticate;
        private long guardSession;
        private boolean guardSessionOwned;
        private final GuardHandler guard;

        protected long saslAuthorization;

        protected KafkaSaslClient(
            List<KafkaServerConfig> servers,
            KafkaSaslConfig sasl,
            GuardHandler guard,
            long originId,
            long routedId)
        {
            this(servers != null && !servers.isEmpty()
                    ? servers.get(random.nextInt(servers.size()))
                    : null,
                sasl, guard, originId, routedId);
        }

        protected KafkaSaslClient(
            KafkaServerConfig server,
            KafkaSaslConfig sasl,
            GuardHandler guard,
            long originId,
            long routedId)
        {
            this.server = server;
            this.sasl = sasl;
            this.guard = guard;
            this.originId = originId;
            this.routedId = routedId;
            this.clientId = supplyClientId(server);
            this.initialId = supplyInitialId.applyAsLong(routedId);
            this.replyId = supplyReplyId.applyAsLong(initialId);
        }

        protected final void deauthorizeGuardSession()
        {
            if (guardSessionOwned && (guardSession & MASK_AUTHORIZED) != 0)
            {
                guard.deauthorize(guardSession);
                guardSession = NOT_AUTHORIZED;
                guardSessionOwned = false;
            }
        }

        protected final void doEncodeSaslHandshakeRequest(
            long traceId,
            long budgetId)
        {
            if (guard != null &&
                (CREDENTIALS_TEMPLATE.equals(sasl.token) || CREDENTIALS_TEMPLATE.equals(sasl.password)))
            {
                final String resolved = guard.credentials(saslAuthorization);
                if (resolved != null)
                {
                    guardSession = saslAuthorization;
                    guardSessionOwned = false;
                }
                else
                {
                    guardSession = guard.reauthorize(traceId, routedId, initialId, null);
                    guardSessionOwned = true;
                }
            }

            final MutableDirectBufferEx encodeBuffer = writeBuffer;
            final int encodeOffset = DataFW.FIELD_OFFSET_PAYLOAD;
            final int encodeLimit = encodeBuffer.capacity();

            int encodeProgress = encodeOffset;

            final RequestHeaderFW requestHeader = requestHeaderRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                    .length(0)
                    .apiKey(SASL_HANDSHAKE_API_KEY)
                    .apiVersion(SASL_HANDSHAKE_API_VERSION)
                    .correlationId(0)
                    .clientId(clientId)
                    .build();

            encodeProgress = requestHeader.limit();

            final String mechanism = sasl.mechanism;
            final SaslHandshakeRequestFW saslRequest = saslHandshakeRequestRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                    .mechanism(mechanism.toUpperCase())
                    .build();

            encodeProgress = saslRequest.limit();

            final int requestId = nextRequestId++;
            final int requestSize = encodeProgress - encodeOffset - RequestHeaderFW.FIELD_OFFSET_API_KEY;

            requestHeaderRW.wrap(encodeBuffer, requestHeader.offset(), requestHeader.limit())
                    .length(requestSize)
                    .apiKey(requestHeader.apiKey())
                    .apiVersion(requestHeader.apiVersion())
                    .correlationId(requestId)
                    .clientId(requestHeader.clientId())
                    .build();

            if (KafkaConfiguration.DEBUG)
            {
                System.out.format("[0x%016x] SASL HANDSHAKE %s\n", replyId, mechanism);
            }

            doNetworkData(traceId, budgetId, encodeBuffer, encodeOffset, encodeProgress);

            doDecodeSaslHandshakeResponse(traceId);
        }

        protected final void doEncodeSaslAuthenticateRequest(
                long traceId,
                long budgetId)
        {
            encodeSaslAuthenticate.accept(traceId, budgetId);
        }

        private void doEncodeSaslPlainAuthenticateRequest(
            long traceId,
            long budgetId)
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
                    .clientId(clientId)
                    .build();

            encodeProgress = requestHeader.limit();

            final String username = resolveUsername();
            final String password = resolvePassword();

            int authBytesProgress = 0;
            authBytesBuffer.putByte(authBytesProgress++, (byte) 0);
            authBytesProgress += authBytesBuffer.putStringWithoutLengthUtf8(authBytesProgress, username);
            authBytesBuffer.putByte(authBytesProgress++, (byte) 0);
            authBytesProgress += authBytesBuffer.putStringWithoutLengthUtf8(authBytesProgress, password);

            encodeProgress = encodeSaslAuthenticateRequest(encodeBuffer, encodeProgress, encodeLimit, authBytesProgress);

            final int requestId = nextRequestId++;
            final int requestSize = encodeProgress - encodeOffset - RequestHeaderFW.FIELD_OFFSET_API_KEY;

            requestHeaderRW.wrap(encodeBuffer, requestHeader.offset(), requestHeader.limit())
                    .length(requestSize)
                    .apiKey(requestHeader.apiKey())
                    .apiVersion(requestHeader.apiVersion())
                    .correlationId(requestId)
                    .clientId(requestHeader.clientId())
                    .build();

            if (KafkaConfiguration.DEBUG)
            {
                System.out.format("[0x%016x] SASL AUTHENTICATE %s\n", replyId, username);
            }

            doNetworkData(traceId, budgetId, encodeBuffer, encodeOffset, encodeProgress);

            doDecodeSaslAuthenticateResponse(traceId);
        }

        private void doEncodeSaslScramFirstAuthenticateRequest(
                long traceId,
                long budgetId)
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
                    .clientId(clientId)
                    .build();

            encodeProgress = requestHeader.limit();

            final String username = resolveUsername();
            scram = new KafkaScram(KafkaScramMechanism.forMechanismName(sasl.mechanism.toUpperCase()),
                username, nonceSupplier.get());

            final int scramBytes = authBytesBuffer.putStringWithoutLengthUtf8(0, scram.clientFirst());

            encodeProgress = encodeSaslAuthenticateRequest(encodeBuffer, encodeProgress, encodeLimit, scramBytes);

            final int requestId = nextRequestId++;
            final int requestSize = encodeProgress - encodeOffset - RequestHeaderFW.FIELD_OFFSET_API_KEY;

            requestHeaderRW.wrap(encodeBuffer, requestHeader.offset(), requestHeader.limit())
                    .length(requestSize)
                    .apiKey(requestHeader.apiKey())
                    .apiVersion(requestHeader.apiVersion())
                    .correlationId(requestId)
                    .clientId(requestHeader.clientId())
                    .build();

            if (KafkaConfiguration.DEBUG)
            {
                System.out.format("[0x%016x] SASL AUTHENTICATE %s\n", replyId, username);
            }

            doNetworkData(traceId, budgetId, encodeBuffer, encodeOffset, encodeProgress);

            doDecodeSaslAuthenticateResponse(traceId);
        }

        private void doEncodeSaslScramFinalAuthenticateRequest(
                long traceId,
                long budgetId)
        {
            final int scramBytes = authBytesBuffer.putStringWithoutLengthUtf8(0, scramFinal);

            final MutableDirectBufferEx encodeBuffer = writeBuffer;
            final int encodeOffset = DataFW.FIELD_OFFSET_PAYLOAD;
            final int encodeLimit = encodeBuffer.capacity();

            int encodeProgress = encodeOffset;

            final RequestHeaderFW requestHeader = requestHeaderRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                    .length(0)
                    .apiKey(SASL_AUTHENTICATE_API_KEY)
                    .apiVersion(SASL_AUTHENTICATE_API_VERSION)
                    .correlationId(0)
                    .clientId(clientId)
                    .build();

            encodeProgress = requestHeader.limit();

            encodeProgress = encodeSaslAuthenticateRequest(encodeBuffer, encodeProgress, encodeLimit, scramBytes);

            final int requestId = nextRequestId++;
            final int requestSize = encodeProgress - encodeOffset - RequestHeaderFW.FIELD_OFFSET_API_KEY;

            requestHeaderRW.wrap(encodeBuffer, requestHeader.offset(), requestHeader.limit())
                    .length(requestSize)
                    .apiKey(requestHeader.apiKey())
                    .apiVersion(requestHeader.apiVersion())
                    .correlationId(requestId)
                    .clientId(requestHeader.clientId())
                    .build();

            doNetworkData(traceId, budgetId, encodeBuffer, encodeOffset, encodeProgress);

            doDecodeSaslAuthenticateResponse(traceId);
        }

        protected final void onDecodeResponseErrorCode(
            long traceId,
            long bindingId,
            int apiKey,
            int apiVersion,
            int errorCode)
        {
            onDecodeResponseErrorCode(traceId, bindingId, apiKey, apiVersion, errorCode, null);
        }

        protected final void onDecodeResponseErrorCode(
            long traceId,
            long bindingId,
            int apiKey,
            int apiVersion,
            int errorCode,
            String topic)
        {
            switch (errorCode)
            {
            case ERROR_CORRUPT_MESSAGE, ERROR_MESSAGE_TOO_LARGE, ERROR_RECORD_LIST_TOO_LARGE, ERROR_INVALID_RECORD ->
                event.produceError(traceId, bindingId, apiKey, apiVersion, errorCode, topic);
            case ERROR_OFFSET_METADATA_TOO_LARGE ->
                event.offsetCommitFailed(traceId, bindingId, apiKey, apiVersion, errorCode);
            case ERROR_TOPIC_AUTHORIZATION_FAILED ->
                event.topicAuthorizationFailed(traceId, bindingId, apiKey, apiVersion, topic);
            case ERROR_CLUSTER_AUTHORIZATION_FAILED ->
                event.clusterAuthorizationFailed(traceId, bindingId, apiKey, apiVersion);
            case ERROR_GROUP_AUTHORIZATION_FAILED ->
                event.groupAuthorizationFailed(traceId, bindingId, apiKey, apiVersion);
            case ERROR_UNSUPPORTED_VERSION -> event.apiVersionRejected(traceId, bindingId, apiKey, apiVersion);
            case ERROR_TRANSACTIONAL_ID_AUTHORIZATION_FAILED ->
                event.transactionalIdAuthorizationFailed(traceId, bindingId, apiKey, apiVersion);
            }
        }

        private String resolveUsername()
        {
            String username = sasl.username;
            if (guard != null && IDENTITY_TEMPLATE.equals(username))
            {
                final String identity = guard.identity(guardSession);
                if (identity != null)
                {
                    username = identity;
                }
            }
            return username;
        }

        private String resolvePassword()
        {
            String password = sasl.password;
            if (guard != null && CREDENTIALS_TEMPLATE.equals(password))
            {
                final String credentials = guard.credentials(guardSession);
                if (credentials != null)
                {
                    password = credentials;
                }
            }
            return password;
        }

        private String resolveToken()
        {
            String token = sasl.token;
            if (guard != null && CREDENTIALS_TEMPLATE.equals(token))
            {
                final String credentials = guard.credentials(guardSession);
                if (credentials != null)
                {
                    token = credentials;
                }
            }
            return token;
        }

        private void doEncodeSaslOauthBearerAuthenticateRequest(
            long traceId,
            long budgetId)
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
                    .clientId(clientId)
                    .build();

            encodeProgress = requestHeader.limit();

            final String token = resolveToken();

            int authBytesProgress = 0;
            authBytesBuffer.putBytes(authBytesProgress, SASL_OAUTHBEARER_GS2_HEADER);
            authBytesProgress += SASL_OAUTHBEARER_GS2_HEADER.length;
            authBytesBuffer.putByte(authBytesProgress++, (byte) 0x01);
            authBytesBuffer.putBytes(authBytesProgress, SASL_OAUTHBEARER_AUTH_BEARER);
            authBytesProgress += SASL_OAUTHBEARER_AUTH_BEARER.length;
            authBytesProgress += authBytesBuffer.putStringWithoutLengthUtf8(authBytesProgress, token);
            authBytesBuffer.putBytes(authBytesProgress, SASL_OAUTHBEARER_END);
            authBytesProgress += SASL_OAUTHBEARER_END.length;

            encodeProgress = encodeSaslAuthenticateRequest(encodeBuffer, encodeProgress, encodeLimit, authBytesProgress);

            final int requestId = nextRequestId++;
            final int requestSize = encodeProgress - encodeOffset - RequestHeaderFW.FIELD_OFFSET_API_KEY;

            requestHeaderRW.wrap(encodeBuffer, requestHeader.offset(), requestHeader.limit())
                    .length(requestSize)
                    .apiKey(requestHeader.apiKey())
                    .apiVersion(requestHeader.apiVersion())
                    .correlationId(requestId)
                    .clientId(requestHeader.clientId())
                    .build();

            if (KafkaConfiguration.DEBUG)
            {
                System.out.format("[0x%016x] SASL AUTHENTICATE oauthbearer\n", replyId);
            }

            doNetworkData(traceId, budgetId, encodeBuffer, encodeOffset, encodeProgress);

            doDecodeSaslAuthenticateResponse(traceId);
        }

        protected abstract void doNetworkData(
            long traceId,
            long budgetId,
            DirectBufferEx buffer,
            int offset,
            int limit);

        protected abstract void onDecodeSaslHandshakeResponse(
            long traceId,
            long authorization,
            int errorCode);

        protected abstract void onDecodeSaslAuthenticateResponse(
            long traceId,
            long authorization,
            int errorCode);

        protected abstract void onDecodeSaslResponse(
            long traceId);

        protected abstract void doDecodeSaslHandshakeResponse(
                long traceId);

        protected abstract void doDecodeSaslAuthenticateResponse(
                long traceId);

        protected abstract void doDecodeSaslAuthenticate(
            long traceId);

        protected abstract void doDecodeSaslHandshake(
            long traceId);

        protected abstract void doDecodeSaslHandshakeMechanisms(
            long traceId);

        protected abstract void doDecodeSaslHandshakeMechansim(
            long traceId);
    }

    @FunctionalInterface
    private interface KafkaSaslClientEncoder
    {
        void encode(
            KafkaSaslClient client,
            long replyId,
            long traceId,
            long budgetId);
    }

    @FunctionalInterface
    private interface KafkaSaslClientDecoder
    {
        int decode(
            KafkaSaslClient client,
            long traceId,
            long authorization,
            long budgetId,
            int reserved,
            DirectBufferEx buffer,
            int offset,
            int progress,
            int limit);
    }

    protected final int decodeSaslHandshakeResponse(
        KafkaSaslClient client,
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
            final ResponseHeaderFW responseHeader = responseHeaderRO.tryWrap(buffer, progress, limit);
            if (responseHeader != null)
            {
                progress = responseHeader.limit();
                client.decodableResponseBytes = responseHeader.length();
                client.doDecodeSaslHandshake(traceId);
            }
        }

        return progress;
    }

    protected final int decodeSaslHandshake(
        KafkaSaslClient client,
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
            final SaslHandshakeResponseFW saslResponse = saslHandshakeResponseRO.tryWrap(buffer, progress, limit);

            if (saslResponse != null)
            {
                final int errorCode = saslResponse.errorCode();

                progress = saslResponse.limit();

                client.decodableResponseBytes -= saslResponse.sizeof();
                assert client.decodableResponseBytes >= 0;
                if (errorCode == ERROR_NONE)
                {
                    switch (client.sasl.mechanism)
                    {
                    case "plain" :
                        client.encodeSaslAuthenticate = client::doEncodeSaslPlainAuthenticateRequest;
                        client.decodeSaslAuthenticate = decodeSaslPlainAuthenticate;
                        break;
                    case "scram-sha-1" :
                    case "scram-sha-256" :
                    case "scram-sha-512" :
                        client.encodeSaslAuthenticate = client::doEncodeSaslScramFirstAuthenticateRequest;
                        client.decodeSaslAuthenticate = decodeSaslScramAuthenticateFirst;
                        break;
                    case "oauthbearer" :
                        client.encodeSaslAuthenticate = client::doEncodeSaslOauthBearerAuthenticateRequest;
                        client.decodeSaslAuthenticate = decodeSaslOauthBearerAuthenticate;
                        break;
                    }
                }
                client.onDecodeSaslHandshakeResponse(traceId, authorization, errorCode);

                client.decodableMechanisms = saslResponse.mechanismCount();
                client.doDecodeSaslHandshakeMechanisms(traceId);
            }
        }

        return progress;
    }

    protected final int decodeSaslHandshakeMechanisms(
        KafkaSaslClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        if (client.decodableMechanisms == 0)
        {
            client.onDecodeSaslResponse(traceId);
            client.doDecodeSaslAuthenticateResponse(traceId);
        }
        else
        {
            client.doDecodeSaslHandshakeMechansim(traceId);
        }

        return progress;
    }

    protected final int decodeSaslHandshakeMechanism(
        KafkaSaslClient client,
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
            final SaslHandshakeMechanismResponseFW mechanism = saslHandshakeMechanismResponseRO.tryWrap(buffer, progress, limit);
            if (mechanism == null)
            {
                break decode;
            }

            progress = mechanism.limit();

            client.decodableResponseBytes -= mechanism.sizeof();
            assert client.decodableResponseBytes >= 0;

            client.decodableMechanisms--;
            assert client.decodableMechanisms >= 0;

            client.doDecodeSaslHandshakeMechanisms(traceId);
        }

        return progress;
    }

    protected final int decodeSaslAuthenticateResponse(
        KafkaSaslClient client,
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
            final ResponseHeaderFW responseHeader = responseHeaderRO.tryWrap(buffer, progress, limit);
            if (responseHeader != null)
            {
                progress = responseHeader.limit();
                client.decodableResponseBytes = responseHeader.length();
                client.doDecodeSaslAuthenticate(traceId);
            }
        }

        return progress;
    }

    protected final int decodeSaslAuthenticate(
        KafkaSaslClient client,
        long traceId,
        long authorization,
        long budgetId,
        int reserved,
        DirectBufferEx buffer,
        int offset,
        int progress,
        int limit)
    {
        return client.decodeSaslAuthenticate.decode(
                client, traceId, authorization,
                budgetId, reserved, buffer,
                offset, progress, limit);
    }

    private int decodeSaslPlainAuthenticate(
        KafkaSaslClient client,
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
            final SaslAuthenticateResponseFW authenticateResponse = saslAuthenticateResponseRO.tryWrap(buffer, progress, limit);
            final SaslAuthenticateResponsePart2FW authenticateResponsePart2 =
                tryWrapSaslAuthenticateResponsePart2(buffer, authenticateResponse, limit);

            if (authenticateResponsePart2 != null)
            {
                final int errorCode = authenticateResponse.errorCode();
                if (errorCode != ERROR_NONE)
                {
                    event.saslAuthenticationFailed(traceId, client.originId, client.resolveUsername(),
                        authenticateResponse.errorMessage().asString());
                }

                client.decodableResponseBytes -= authenticateResponsePart2.limit() - progress;
                assert client.decodableResponseBytes >= 0;
                progress = authenticateResponsePart2.limit();

                client.onDecodeSaslResponse(traceId);
                client.onDecodeSaslAuthenticateResponse(traceId, authorization, errorCode);
            }
        }

        return progress;
    }

    private int decodeSaslOauthBearerAuthenticate(
        KafkaSaslClient client,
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
            final SaslAuthenticateResponseFW authenticateResponse = saslAuthenticateResponseRO.tryWrap(buffer, progress, limit);
            final SaslAuthenticateResponsePart2FW authenticateResponsePart2 =
                tryWrapSaslAuthenticateResponsePart2(buffer, authenticateResponse, limit);

            if (authenticateResponsePart2 != null)
            {
                final int errorCode = authenticateResponse.errorCode();
                final int authBytesLen = authenticateResponse.authBytesLen();
                final int authErrorCode = errorCode == ERROR_NONE && authBytesLen > 0
                    ? ERROR_SASL_AUTHENTICATION_FAILED
                    : errorCode;
                if (authErrorCode != ERROR_NONE)
                {
                    final String errorDetail;
                    if (authBytesLen > 0)
                    {
                        errorDetail = buffer.getStringWithoutLengthUtf8(authenticateResponse.limit(), authBytesLen);
                    }
                    else
                    {
                        errorDetail = authenticateResponse.errorMessage().asString();
                    }
                    event.saslAuthenticationFailed(traceId, client.originId, null, errorDetail);
                }

                client.decodableResponseBytes -= authenticateResponsePart2.limit() - progress;
                assert client.decodableResponseBytes >= 0;
                progress = authenticateResponsePart2.limit();

                client.onDecodeSaslResponse(traceId);
                client.onDecodeSaslAuthenticateResponse(traceId, authorization, authErrorCode);
            }
        }

        return progress;
    }

    private int decodeSaslScramAuthenticateFirst(
        KafkaSaslClient client,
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
            final SaslAuthenticateResponseFW authenticateResponse = saslAuthenticateResponseRO.tryWrap(buffer, progress, limit);
            final SaslAuthenticateResponsePart2FW authenticateResponsePart2 =
                tryWrapSaslAuthenticateResponsePart2(buffer, authenticateResponse, limit);

            if (authenticateResponsePart2 != null)
            {
                final int errorCode = authenticateResponse.errorCode();
                if (errorCode != ERROR_NONE)
                {
                    event.saslAuthenticationFailed(traceId, client.originId, client.resolveUsername(),
                        authenticateResponse.errorMessage().asString());
                }

                client.decodableResponseBytes -= authenticateResponsePart2.limit() - progress;
                assert client.decodableResponseBytes >= 0;
                progress = authenticateResponsePart2.limit();

                final String serverFirstMessage = buffer.getStringWithoutLengthUtf8(authenticateResponse.limit(),
                    Math.max(authenticateResponse.authBytesLen(), 0));

                client.scramFinal = errorCode == ERROR_NONE
                    ? client.scram.clientFinal(serverFirstMessage, client.resolvePassword())
                    : null;
                if (client.scramFinal != null)
                {
                    client.encodeSaslAuthenticate = client::doEncodeSaslScramFinalAuthenticateRequest;
                    client.decodeSaslAuthenticate = decodeSaslScramAuthenticateFinal;
                    client.onDecodeSaslResponse(traceId);
                    client.onDecodeSaslHandshakeResponse(traceId, authorization, ERROR_NONE);
                }
                else
                {
                    event.saslAuthenticationFailed(traceId, client.originId, client.resolveUsername());
                    client.onDecodeSaslResponse(traceId);
                    client.onDecodeSaslAuthenticateResponse(traceId, authorization, ERROR_SASL_AUTHENTICATION_FAILED);
                }
            }
        }

        return progress;
    }

    private int decodeSaslScramAuthenticateFinal(
        KafkaSaslClient client,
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
            final SaslAuthenticateResponseFW authenticateResponse = saslAuthenticateResponseRO.tryWrap(buffer, progress, limit);
            final SaslAuthenticateResponsePart2FW authenticateResponsePart2 =
                tryWrapSaslAuthenticateResponsePart2(buffer, authenticateResponse, limit);

            if (authenticateResponsePart2 != null)
            {
                final int errorCode = authenticateResponse.errorCode();

                client.decodableResponseBytes -= authenticateResponsePart2.limit() - progress;
                assert client.decodableResponseBytes >= 0;
                progress = authenticateResponsePart2.limit();

                final String serverFinalMessage = buffer.getStringWithoutLengthUtf8(authenticateResponse.limit(),
                    Math.max(authenticateResponse.authBytesLen(), 0));
                if (!client.scram.verify(serverFinalMessage))
                {
                    event.saslAuthenticationFailed(traceId, client.originId, client.resolveUsername());
                    client.onDecodeSaslResponse(traceId);
                    client.onDecodeSaslAuthenticateResponse(traceId, authorization, ERROR_SASL_AUTHENTICATION_FAILED);
                }
                else
                {
                    client.onDecodeSaslResponse(traceId);
                    client.onDecodeSaslAuthenticateResponse(traceId, authorization, errorCode);
                }
            }
        }

        return progress;
    }

    private int encodeSaslAuthenticateRequest(
        MutableDirectBufferEx encodeBuffer,
        int encodeProgress,
        int encodeLimit,
        int authBytesLength)
    {
        final SaslAuthenticateRequestFW authenticateRequest =
            saslAuthenticateRequestRW.wrap(encodeBuffer, encodeProgress, encodeLimit)
                .taggedFields(0)
                .authBytesLen(authBytesLength)
                .build();

        encodeBuffer.putBytes(authenticateRequest.limit(), authBytesBuffer, 0, authBytesLength);

        return saslAuthenticateRequestPart2RW.wrap(encodeBuffer, authenticateRequest.limit() + authBytesLength, encodeLimit)
            .taggedFields(0)
            .build()
            .limit();
    }

    private SaslAuthenticateResponsePart2FW tryWrapSaslAuthenticateResponsePart2(
        DirectBufferEx buffer,
        SaslAuthenticateResponseFW authenticateResponse,
        int limit)
    {
        SaslAuthenticateResponsePart2FW authenticateResponsePart2 = null;

        if (authenticateResponse != null)
        {
            final int authBytesLimit = authenticateResponse.limit() + Math.max(authenticateResponse.authBytesLen(), 0);

            if (authBytesLimit <= limit)
            {
                authenticateResponsePart2 = saslAuthenticateResponsePart2RO.tryWrap(buffer, authBytesLimit, limit);
            }
        }

        return authenticateResponsePart2;
    }

    private String16FW supplyClientId(
        KafkaServerConfig server)
    {
        return server != null
            ? clientIdsByServer.computeIfAbsent(server, this::createClientId)
            : KAFKA_CLIENT_ID_DEFAULT_VALUE;
    }

    private String16FW createClientId(
        KafkaServerConfig server)
    {
        String clientId = clientIdSupplier.get(server.host);
        return clientId != null ? new String16FW(clientId) : KAFKA_CLIENT_ID_DEFAULT_VALUE;
    }
}
