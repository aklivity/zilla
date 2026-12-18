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
package io.aklivity.zilla.runtime.binding.sse.internal.bench;

import java.util.Random;

import io.aklivity.zilla.runtime.binding.sse.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.stream.HttpDataExFW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.stream.SseBeginExFW;
import io.aklivity.zilla.runtime.binding.sse.internal.types.stream.SseDataExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * Builds the stream extensions and payloads an sse benchmark replays: the http request and response that
 * open an event stream, the sse begin extension on the application side, and the event extensions that carry
 * an event id and type on each side.
 */
final class SseWire
{
    static final String AUTHORITY = "localhost:8080";
    static final String PATH = "/events/a8b7c6d5";
    static final String LAST_ID = "a8b7c6d5-0042";
    static final String EVENT_ID = "a8b7c6d5-0043";
    static final String EVENT_TYPE = "update";

    private SseWire()
    {
    }

    static UnsafeBufferEx payload(
        int length)
    {
        final byte[] random = new byte[length];
        new Random(0L).nextBytes(random);

        final byte[] payload = new byte[length];
        for (int index = 0; index < length; index++)
        {
            payload[index] = (byte) ('a' + (random[index] & 0x0f));
        }

        return new UnsafeBufferEx(payload);
    }

    static UnsafeBufferEx httpRequest(
        int httpTypeId,
        int headerCount,
        boolean lastId)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[2048]);

        final HttpBeginExFW.Builder builder = new HttpBeginExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(httpTypeId)
            .headersItem(h -> h.name(":method").value("GET"))
            .headersItem(h -> h.name(":scheme").value("http"))
            .headersItem(h -> h.name(":authority").value(AUTHORITY))
            .headersItem(h -> h.name(":path").value(PATH))
            .headersItem(h -> h.name("accept").value("text/event-stream"));

        if (lastId)
        {
            builder.headersItem(h -> h.name("last-event-id").value(LAST_ID));
        }

        for (int index = 0; index < headerCount; index++)
        {
            final int header = index;
            builder.headersItem(h -> h.name(headerName(header)).value(headerValue(header)));
        }

        return encoded(buffer, builder.build().sizeof());
    }

    static UnsafeBufferEx httpResponse(
        int httpTypeId)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[2048]);

        final HttpBeginExFW beginEx = new HttpBeginExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(httpTypeId)
            .headersItem(h -> h.name(":status").value("200"))
            .headersItem(h -> h.name("content-type").value("text/event-stream"))
            .build();

        return encoded(buffer, beginEx.sizeof());
    }

    static UnsafeBufferEx sseRequest(
        int sseTypeId,
        boolean lastId)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[2048]);

        final SseBeginExFW beginEx = new SseBeginExFW.Builder().wrap(buffer, 0, buffer.capacity())
            .typeId(sseTypeId)
            .scheme("http")
            .authority(AUTHORITY)
            .path(PATH)
            .lastId(lastId ? LAST_ID : null)
            .build();

        return encoded(buffer, beginEx.sizeof());
    }

    static UnsafeBufferEx sseEvent(
        int sseTypeId,
        String shape)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[256]);

        final UnsafeBufferEx event;
        switch (shape)
        {
        case "none":
            event = new UnsafeBufferEx(new byte[0]);
            break;
        case "id":
            event = encoded(buffer, new SseDataExFW.Builder().wrap(buffer, 0, buffer.capacity())
                .typeId(sseTypeId)
                .timestamp(0L)
                .id(EVENT_ID)
                .build().sizeof());
            break;
        case "id+type":
            event = encoded(buffer, new SseDataExFW.Builder().wrap(buffer, 0, buffer.capacity())
                .typeId(sseTypeId)
                .timestamp(0L)
                .id(EVENT_ID)
                .type(EVENT_TYPE)
                .build().sizeof());
            break;
        default:
            throw new IllegalArgumentException(shape);
        }

        return event;
    }

    static UnsafeBufferEx httpEvent(
        int httpTypeId,
        String shape)
    {
        final MutableDirectBufferEx buffer = new UnsafeBufferEx(new byte[256]);

        final UnsafeBufferEx event;
        switch (shape)
        {
        case "none":
            event = new UnsafeBufferEx(new byte[0]);
            break;
        case "id":
            event = encoded(buffer, new HttpDataExFW.Builder().wrap(buffer, 0, buffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name("id").value(EVENT_ID))
                .build().sizeof());
            break;
        case "id+type":
            event = encoded(buffer, new HttpDataExFW.Builder().wrap(buffer, 0, buffer.capacity())
                .typeId(httpTypeId)
                .headersItem(h -> h.name("id").value(EVENT_ID))
                .headersItem(h -> h.name("type").value(EVENT_TYPE))
                .build().sizeof());
            break;
        default:
            throw new IllegalArgumentException(shape);
        }

        return event;
    }

    private static String headerName(
        int index)
    {
        return String.format("x-bench-%02d", index);
    }

    private static String headerValue(
        int index)
    {
        return String.format("value-%02d-abcdefghijkl", index);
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
