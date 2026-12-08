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
package io.aklivity.zilla.runtime.binding.grpc.internal.bench;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.util.Random;

import io.aklivity.zilla.runtime.binding.grpc.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.grpc.internal.types.stream.GrpcBeginExFW;
import io.aklivity.zilla.runtime.binding.grpc.internal.types.stream.GrpcType;
import io.aklivity.zilla.runtime.binding.grpc.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.binding.grpc.internal.types.stream.HttpEndExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * Builds the bytes and stream extensions a grpc benchmark replays: the http request and response that carry
 * an rpc, the grpc begin extension on the application side, and length-prefixed grpc messages.
 */
final class GrpcWire
{
    static final String AUTHORITY = "localhost:8080";
    static final String SERVICE = "example.EchoService";
    static final String METHOD = "EchoStream";
    static final String METADATA_NAME = "custom";
    static final String METADATA_VALUE = "test";
    static final int PREFIX_LENGTH = 5;

    private GrpcWire()
    {
    }

    static byte[] payload(
        int length)
    {
        final byte[] random = new byte[length];
        new Random(0L).nextBytes(random);

        final byte[] payload = new byte[length];
        for (int index = 0; index < length; index++)
        {
            payload[index] = (byte) ('a' + (random[index] & 0x0f));
        }

        return payload;
    }

    static byte[] framed(
        byte[] payload)
    {
        final byte[] message = new byte[PREFIX_LENGTH + payload.length];

        message[1] = (byte) (payload.length >>> 24);
        message[2] = (byte) (payload.length >>> 16);
        message[3] = (byte) (payload.length >>> 8);
        message[4] = (byte) payload.length;
        System.arraycopy(payload, 0, message, PREFIX_LENGTH, payload.length);

        return message;
    }

    static UnsafeBufferEx message(
        byte[] payload)
    {
        return new UnsafeBufferEx(framed(payload));
    }

    static UnsafeBufferEx httpRequest(
        int httpTypeId)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[2048]);

        final HttpBeginExFW beginEx = new HttpBeginExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(httpTypeId)
            .headersItem(h -> h.name(":method").value("POST"))
            .headersItem(h -> h.name(":scheme").value("http"))
            .headersItem(h -> h.name(":authority").value(AUTHORITY))
            .headersItem(h -> h.name(":path").value("/" + SERVICE + "/" + METHOD))
            .headersItem(h -> h.name("content-type").value("application/grpc"))
            .headersItem(h -> h.name("te").value("trailers"))
            .headersItem(h -> h.name(METADATA_NAME).value(METADATA_VALUE))
            .build();

        return encoded(buffer, beginEx.sizeof());
    }

    static byte[] httpResponse(
        int httpTypeId)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[2048]);

        final HttpBeginExFW beginEx = new HttpBeginExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(httpTypeId)
            .headersItem(h -> h.name(":status").value("200"))
            .headersItem(h -> h.name("content-type").value("application/grpc"))
            .headersItem(h -> h.name("grpc-encoding").value("identity"))
            .headersItem(h -> h.name(METADATA_NAME).value("value"))
            .build();

        return bytes(buffer, beginEx.sizeof());
    }

    static byte[] httpTrailers(
        int httpTypeId)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[256]);

        final HttpEndExFW endEx = new HttpEndExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(httpTypeId)
            .trailersItem(h -> h.name("grpc-status").value("0"))
            .build();

        return bytes(buffer, endEx.sizeof());
    }

    static UnsafeBufferEx grpcRequest(
        int grpcTypeId)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[2048]);

        final byte[] name = METADATA_NAME.getBytes(UTF_8);
        final byte[] value = METADATA_VALUE.getBytes(UTF_8);
        final OctetsFW nameOctets = new OctetsFW().wrap(new UnsafeBufferEx(name), 0, name.length);
        final OctetsFW valueOctets = new OctetsFW().wrap(new UnsafeBufferEx(value), 0, value.length);

        final GrpcBeginExFW beginEx = new GrpcBeginExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(grpcTypeId)
            .scheme("http")
            .authority(AUTHORITY)
            .service(SERVICE)
            .method(METHOD)
            .metadataItem(m -> m.type(t -> t.set(GrpcType.TEXT))
                .nameLen(name.length)
                .name(nameOctets)
                .valueLen(value.length)
                .value(valueOctets))
            .build();

        return encoded(buffer, beginEx.sizeof());
    }

    static byte[] grpcResponse(
        int grpcTypeId)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[2048]);

        final byte[] name = METADATA_NAME.getBytes(UTF_8);
        final byte[] value = "value".getBytes(UTF_8);
        final OctetsFW nameOctets = new OctetsFW().wrap(new UnsafeBufferEx(name), 0, name.length);
        final OctetsFW valueOctets = new OctetsFW().wrap(new UnsafeBufferEx(value), 0, value.length);

        final GrpcBeginExFW beginEx = new GrpcBeginExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(grpcTypeId)
            .metadataItem(m -> m.type(t -> t.set(GrpcType.TEXT))
                .nameLen(name.length)
                .name(nameOctets)
                .valueLen(value.length)
                .value(valueOctets))
            .build();

        return bytes(buffer, beginEx.sizeof());
    }

    private static UnsafeBufferEx encoded(
        MutableDirectBufferEx buffer,
        int length)
    {
        return new UnsafeBufferEx(bytes(buffer, length));
    }

    private static byte[] bytes(
        MutableDirectBufferEx buffer,
        int length)
    {
        final byte[] bytes = new byte[length];
        buffer.getBytes(0, bytes);

        return bytes;
    }
}
