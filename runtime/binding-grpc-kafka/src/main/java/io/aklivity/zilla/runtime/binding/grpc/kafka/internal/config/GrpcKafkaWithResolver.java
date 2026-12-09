/*
 * Copyright 2021-2026 Aklivity Inc
 *
 * Licensed under the Aklivity Community License (the "License"); you may not use
 * this file except in compliance with the License.  You may obtain a copy of the
 * License at
 *
 *   https://www.aklivity.io/aklivity-community-license/
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OF ANY KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations under the License.
 */
package io.aklivity.zilla.runtime.binding.grpc.kafka.internal.config;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.aklivity.zilla.config.binding.grpc.kafka.GrpcKafkaCapability;
import io.aklivity.zilla.config.binding.grpc.kafka.GrpcKafkaOptionsConfig;
import io.aklivity.zilla.config.binding.grpc.kafka.GrpcKafkaWithConfig;
import io.aklivity.zilla.config.binding.grpc.kafka.GrpcKafkaWithFetchConfig;
import io.aklivity.zilla.config.binding.grpc.kafka.GrpcKafkaWithFetchFilterConfig;
import io.aklivity.zilla.config.binding.grpc.kafka.GrpcKafkaWithFetchFilterHeaderConfig;
import io.aklivity.zilla.config.binding.grpc.kafka.GrpcKafkaWithProduceConfig;
import io.aklivity.zilla.config.binding.grpc.kafka.GrpcKafkaWithProduceOverrideConfig;
import io.aklivity.zilla.runtime.binding.grpc.kafka.internal.stream.GrpcKafkaIdHelper;
import io.aklivity.zilla.runtime.binding.grpc.kafka.internal.types.Array32FW;
import io.aklivity.zilla.runtime.binding.grpc.kafka.internal.types.KafkaAckMode;
import io.aklivity.zilla.runtime.binding.grpc.kafka.internal.types.KafkaOffsetFW;
import io.aklivity.zilla.runtime.binding.grpc.kafka.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.grpc.kafka.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.grpc.kafka.internal.types.String8FW;
import io.aklivity.zilla.runtime.binding.grpc.kafka.internal.types.Varuint32FW;
import io.aklivity.zilla.runtime.binding.grpc.kafka.internal.types.stream.GrpcBeginExFW;
import io.aklivity.zilla.runtime.binding.grpc.kafka.internal.types.stream.GrpcMetadataFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.common.lang.util.function.LongObjectBiFunction;

public final class GrpcKafkaWithResolver
{
    private static final int BYTES_WIRE_TYPE = 2;
    private static final Pattern IDENTITY_PATTERN =
            Pattern.compile("\\$\\{guarded(?:\\['([a-zA-Z]+[a-zA-Z0-9\\._\\-]*)'\\]).identity\\}");
    private static final Pattern ATTRIBUTE_PATTERN =
        Pattern.compile("\\$\\{guarded(?:\\['([a-zA-Z]+[a-zA-Z0-9\\._\\:\\-]*)'\\]).attributes" +
            ".([a-zA-Z]+[a-zA-Z0-9\\._\\:\\-]*)\\}");

    private final OctetsFW dashOctetsRW = new OctetsFW().wrap(new String16FW("-").value(), 0, 1);
    private final OctetsFW.Builder octetsRW = new OctetsFW.Builder()
            .wrap(new UnsafeBufferEx(new byte[256]), 0, 256);
    private final String8FW.Builder string8RW =
        new String8FW.Builder().wrap(new UnsafeBufferEx(new byte[2048], 0, 2048), 0, 256);
    private final byte[] hashBytesRW = new byte[8192];

    private final Varuint32FW fieldId;
    private final String8FW reliabilityMetadata;
    private final String8FW idempotencyMetadata;
    private final GrpcKafkaCorrelationResolver correlation;
    private final GrpcKafkaOptionsConfig options;
    private final LongObjectBiFunction<MatchResult, String> identityReplacer;
    private final LongObjectBiFunction<MatchResult, String> attributeReplacer;
    private final GrpcKafkaWithConfig with;
    private final Matcher identityMatcher;
    private final Matcher attributeMatcher;

    public GrpcKafkaWithResolver(
        GrpcKafkaOptionsConfig options,
        LongObjectBiFunction<MatchResult, String> identityReplacer,
        LongObjectBiFunction<MatchResult, String> attributeReplacer,
        GrpcKafkaWithConfig with)
    {
        this.options = options;
        this.identityReplacer = identityReplacer;
        this.attributeReplacer = attributeReplacer;
        this.with = with;
        this.identityMatcher = IDENTITY_PATTERN.matcher("");
        this.attributeMatcher = ATTRIBUTE_PATTERN.matcher("");
        this.fieldId = new Varuint32FW.Builder() .wrap(new UnsafeBufferEx(new byte[8]), 0, 8)
            .set(options.reliability.field << 3 | BYTES_WIRE_TYPE).build();
        this.reliabilityMetadata = new String8FW(options.reliability.metadata);
        this.idempotencyMetadata = new String8FW(options.idempotency.metadata);
        this.correlation = new GrpcKafkaCorrelationResolver(options.correlation);
    }

    public GrpcKafkaCapability capability()
    {
        return with.capability;
    }

    public GrpcKafkaWithFetchResult resolveFetch(
        long authorization,
        GrpcBeginExFW grpcBeginExFW,
        GrpcKafkaIdHelper messageField)
    {
        final GrpcKafkaWithFetchConfig fetch = with.fetch.get();
        String16FW topic = new String16FW(fetch.topic);

        final Array32FW<GrpcMetadataFW> metadata = grpcBeginExFW.metadata();
        final DirectBufferEx metadataName = reliabilityMetadata.value();
        GrpcMetadataFW lastMessageIdMetadata = metadata
            .matchFirst(m -> metadataName.compareTo(m.name().value()) == 0);
        Array32FW<KafkaOffsetFW> partitions = null;
        if (lastMessageIdMetadata != null)
        {
            final String8FW lastMessageId = string8RW
                .set(lastMessageIdMetadata.value().value(), 0, lastMessageIdMetadata.valueLen())
                .build();
            partitions = messageField.decode(lastMessageId.value());
        }

        List<GrpcKafkaWithFetchFilterResult> filters = null;

        if (fetch.filters.isPresent())
        {
            filters = new ArrayList<>();
            for (GrpcKafkaWithFetchFilterConfig filter : fetch.filters.get())
            {
                DirectBufferEx key = null;
                if (filter.key.isPresent())
                {
                    String key0 = filter.key.get();
                    identityMatcher.reset(key0);
                    if (identityMatcher.matches())
                    {
                        key0 = identityMatcher.replaceAll(r -> identityReplacer.apply(authorization, r));
                    }

                    key0 = resolveAttribute(authorization, key0);

                    key = new String16FW(key0).value();
                }

                List<GrpcKafkaWithFetchFilterHeaderResult> headers = null;
                if (filter.headers.isPresent())
                {
                    headers = new ArrayList<>();

                    for (GrpcKafkaWithFetchFilterHeaderConfig header0 : filter.headers.get())
                    {
                        String name0 = header0.name;
                        DirectBufferEx name = new String16FW(name0).value();

                        String value0 = header0.value;
                        identityMatcher.reset(value0);
                        if (identityMatcher.matches())
                        {
                            value0 = identityMatcher.replaceAll(r -> identityReplacer.apply(authorization, r));
                        }

                        value0 = resolveAttribute(authorization, value0);

                        DirectBufferEx value = new String16FW(value0).value();

                        headers.add(new GrpcKafkaWithFetchFilterHeaderResult(name, value));
                    }
                }

                filters.add(new GrpcKafkaWithFetchFilterResult(key, headers));
            }
        }

        return new GrpcKafkaWithFetchResult(topic, partitions, filters, fieldId);
    }

    public GrpcKafkaWithProduceResult resolveProduce(
        long authorization,
        GrpcBeginExFW beginEx)
    {
        GrpcKafkaWithProduceConfig produce = with.produce.get();

        String16FW topic = new String16FW(produce.topic);
        KafkaAckMode acks = KafkaAckMode.valueOf(produce.acks.toUpperCase());

        Array32FW<GrpcMetadataFW> metadata = resolveMetadata(beginEx.metadata());

        final String16FW service = new String16FW(beginEx.service().asString());
        final String16FW method = new String16FW(beginEx.method().asString());

        OctetsFW correlationId = resolveCorrelationId(metadata);
        Supplier<DirectBufferEx> keyRef = resolveKey(authorization, produce);

        GrpcKafkaWithProduceHash hash = new GrpcKafkaWithProduceHash(octetsRW, dashOctetsRW, correlationId, hashBytesRW);

        List<GrpcKafkaWithProduceOverrideResult> overrides = resolveOverride(authorization, produce, hash);

        String16FW replyTo = new String16FW(produce.replyTo);

        return new GrpcKafkaWithProduceResult(service, method, metadata, topic, acks, keyRef, overrides, replyTo,
            correlation, hash);
    }

    private Array32FW<GrpcMetadataFW> resolveMetadata(
        Array32FW<GrpcMetadataFW> metadata)
    {
        final int length = metadata.sizeof();
        final MutableDirectBufferEx metadataBuffer = new UnsafeBufferEx(new byte[length]);
        metadataBuffer.putBytes(0, metadata.buffer(), metadata.offset(), length);

        return new Array32FW<>(new GrpcMetadataFW()).wrap(metadataBuffer, 0, length);
    }

    private OctetsFW resolveCorrelationId(
        Array32FW<GrpcMetadataFW> metadata)
    {
        final GrpcMetadataFW idempotencyKey = metadata.matchFirst(m ->
            idempotencyMetadata.value().compareTo(m.name().value()) == 0);
        OctetsFW correlationId = null;
        if (idempotencyKey != null)
        {
            correlationId = new OctetsFW.Builder()
                .wrap(new UnsafeBufferEx(new byte[idempotencyKey.valueLen()]), 0, idempotencyKey.valueLen())
                .set(idempotencyKey.value())
                .build();
        }
        else
        {
            final byte[] newIdempotencyKey = UUID.randomUUID().toString().getBytes();
            correlationId = new OctetsFW.Builder()
                .wrap(new UnsafeBufferEx(new byte[newIdempotencyKey.length]), 0, newIdempotencyKey.length)
                .set(newIdempotencyKey)
                .build();
        }
        return correlationId;
    }

    private Supplier<DirectBufferEx> resolveKey(
        long authorization,
        GrpcKafkaWithProduceConfig produce)
    {
        Supplier<DirectBufferEx> keyRef = () -> null;
        if (produce.key.isPresent())
        {
            String key0 = produce.key.get();

            identityMatcher.reset(key0);
            if (identityMatcher.matches())
            {
                key0 = identityMatcher.replaceAll(r -> identityReplacer.apply(authorization, r));
            }

            key0 = resolveAttribute(authorization, key0);

            String key = key0;
            keyRef = () -> new String16FW(key).value();
        }
        return keyRef;
    }

    private List<GrpcKafkaWithProduceOverrideResult> resolveOverride(
        long authorization,
        GrpcKafkaWithProduceConfig produce,
        GrpcKafkaWithProduceHash hash)
    {
        List<GrpcKafkaWithProduceOverrideResult> overrides = null;
        if (produce.overrides.isPresent())
        {
            overrides = new ArrayList<>();

            for (GrpcKafkaWithProduceOverrideConfig override : produce.overrides.get())
            {
                String name0 = override.name;
                DirectBufferEx name = new String16FW(name0).value();

                String value0 = override.value;
                Matcher valueMatcher = identityMatcher.reset(value0);
                if (identityMatcher.matches())
                {
                    value0 = identityMatcher.replaceAll(r -> identityReplacer.apply(authorization, r));
                }

                value0 = resolveAttribute(authorization, value0);

                String value = value0;
                Supplier<DirectBufferEx> valueRef = () -> new String16FW(value).value();

                overrides.add(new GrpcKafkaWithProduceOverrideResult(name, valueRef, hash::updateHash));
            }
        }
        return overrides;
    }

    private String resolveAttribute(
        long authorization,
        String value)
    {
        Matcher matcher = attributeMatcher.reset(value);
        if (matcher.matches())
        {
            value = matcher.replaceAll(r -> attributeReplacer.apply(authorization, r));
        }
        return value;
    }
}
