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
package io.aklivity.zilla.runtime.binding.ws.internal.bench;

import static java.nio.charset.StandardCharsets.US_ASCII;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Random;

import io.aklivity.zilla.runtime.binding.ws.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.binding.ws.internal.types.stream.WsBeginExFW;
import io.aklivity.zilla.runtime.binding.ws.internal.types.stream.WsDataExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * Builds the bytes and stream extensions a websocket benchmark replays: RFC 6455 frames, masked or not,
 * the opening handshake request and response, and the application side begin and data extensions.
 */
final class WsWire
{
    static final int TEXT = 0x01;
    static final int BINARY = 0x02;
    static final int CONTINUATION = 0x00;
    static final int PING = 0x09;
    static final int PONG = 0x0a;
    static final int FIN = 0x80;

    static final String AUTHORITY = "localhost:8080";
    static final String PATH = "/echo";

    private static final String KEY = "dGhlIHNhbXBsZSBub25jZQ==";
    private static final String GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11";
    private static final byte[] MASK = {0x37, (byte) 0xfa, 0x21, 0x3d};

    private WsWire()
    {
    }

    static byte[] payload(
        int opcode,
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

    static byte[] frame(
        int flags,
        byte[] payload,
        boolean masked)
    {
        final int length = payload.length;
        final int lengthBytes = length < 126 ? 0 : length < 65536 ? 2 : 8;
        final int headerLength = 2 + lengthBytes + (masked ? 4 : 0);
        final byte[] frame = new byte[headerLength + length];

        frame[0] = (byte) flags;
        frame[1] = (byte) ((masked ? 0x80 : 0x00) | (lengthBytes == 0 ? length : lengthBytes == 2 ? 126 : 127));

        for (int index = 0; index < lengthBytes; index++)
        {
            frame[2 + index] = (byte) (length >>> 8 * (lengthBytes - 1 - index));
        }

        if (masked)
        {
            System.arraycopy(MASK, 0, frame, 2 + lengthBytes, MASK.length);
        }

        for (int index = 0; index < length; index++)
        {
            frame[headerLength + index] = masked ? (byte) (payload[index] ^ MASK[index & 3]) : payload[index];
        }

        return frame;
    }

    static byte[] message(
        int opcode,
        byte[] payload,
        int fragments,
        boolean masked)
    {
        final int fragmentLength = Math.max(1, payload.length / fragments);
        final int count = Math.max(1, Math.min(fragments, payload.length));

        int total = 0;
        final byte[][] frames = new byte[count][];
        for (int fragment = 0; fragment < count; fragment++)
        {
            final int offset = fragment * fragmentLength;
            final int limit = fragment == count - 1 ? payload.length : offset + fragmentLength;
            final byte[] slice = new byte[limit - offset];
            System.arraycopy(payload, offset, slice, 0, slice.length);

            final int flags = (fragment == count - 1 ? FIN : 0) | (fragment == 0 ? opcode : CONTINUATION);
            frames[fragment] = frame(flags, slice, masked);
            total += frames[fragment].length;
        }

        final byte[] message = new byte[total];
        int offset = 0;
        for (byte[] frame : frames)
        {
            System.arraycopy(frame, 0, message, offset, frame.length);
            offset += frame.length;
        }

        return message;
    }

    static byte[] concat(
        byte[] first,
        byte[] second)
    {
        final byte[] joined = new byte[first.length + second.length];
        System.arraycopy(first, 0, joined, 0, first.length);
        System.arraycopy(second, 0, joined, first.length, second.length);

        return joined;
    }

    static UnsafeBufferEx handshakeRequest(
        int httpTypeId)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[2048]);

        final HttpBeginExFW beginEx = new HttpBeginExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(httpTypeId)
            .headersItem(h -> h.name(":method").value("GET"))
            .headersItem(h -> h.name(":scheme").value("http"))
            .headersItem(h -> h.name(":authority").value(AUTHORITY))
            .headersItem(h -> h.name(":path").value(PATH))
            .headersItem(h -> h.name("upgrade").value("websocket"))
            .headersItem(h -> h.name("connection").value("upgrade"))
            .headersItem(h -> h.name("sec-websocket-key").value(KEY))
            .headersItem(h -> h.name("sec-websocket-version").value("13"))
            .build();

        return encoded(buffer, beginEx.sizeof());
    }

    static String accept(
        String key)
    {
        try
        {
            final MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            return Base64.getEncoder().encodeToString(sha1.digest((key + GUID).getBytes(US_ASCII)));
        }
        catch (NoSuchAlgorithmException ex)
        {
            throw new IllegalStateException(ex);
        }
    }

    static UnsafeBufferEx beginEx(
        int wsTypeId)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[256]);

        final WsBeginExFW beginEx = new WsBeginExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(wsTypeId)
            .protocol((String) null)
            .scheme("http")
            .authority(AUTHORITY)
            .path(PATH)
            .build();

        return encoded(buffer, beginEx.sizeof());
    }

    static UnsafeBufferEx dataEx(
        int wsTypeId,
        int flags)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[16]);

        final WsDataExFW dataEx = new WsDataExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(wsTypeId)
            .flags(flags)
            .build();

        return encoded(buffer, dataEx.sizeof());
    }

    private static UnsafeBufferEx encoded(
        MutableDirectBufferEx buffer,
        int length)
    {
        final byte[] encoded = new byte[length];
        buffer.getBytes(0, encoded);

        return new UnsafeBufferEx(encoded);
    }
}
