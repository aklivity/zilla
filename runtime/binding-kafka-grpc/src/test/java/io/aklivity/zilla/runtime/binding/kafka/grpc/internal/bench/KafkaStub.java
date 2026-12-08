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
package io.aklivity.zilla.runtime.binding.kafka.grpc.internal.bench;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import io.aklivity.zilla.runtime.binding.kafka.grpc.internal.types.KafkaCapabilities;
import io.aklivity.zilla.runtime.binding.kafka.grpc.internal.types.KafkaHeaderFW;
import io.aklivity.zilla.runtime.binding.kafka.grpc.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.kafka.grpc.internal.types.stream.KafkaBeginExFW;
import io.aklivity.zilla.runtime.binding.kafka.grpc.internal.types.stream.KafkaDataExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.FlushFW;
import io.aklivity.zilla.specs.binding.kafka.internal.KafkaFunctions;

final class KafkaStub extends StubPeer
{
    private static final int NO_FRAME = -1;
    private static final long OFFSET_MARKER = 0x0102030405060708L;
    private static final String CORRELATION_PREFIX = "corr-";
    private static final int CORRELATION_DIGITS = 12;
    private static final String CORRELATION_MARKER = CORRELATION_PREFIX + "0".repeat(CORRELATION_DIGITS);
    private static final String REPLY_TO = "responses";
    private static final long FIRST_OFFSET = 1L;

    private final OctetsFW statusNameRO = octets("zilla:status");
    private final OctetsFW statusOkRO = octets("0");
    private final KafkaBeginExFW kafkaBeginExRO = new KafkaBeginExFW();
    private final KafkaDataExFW kafkaDataExRO = new KafkaDataExFW();
    private final Predicate<KafkaHeaderFW> statusOk = this::isStatusOk;
    private final DirectBufferEx emptyEx = new UnsafeBufferEx(new byte[0]);
    private final DirectBufferEx message;
    private final Template[] requests;
    private final Template tombstone;
    private final Rpc rpc;

    private KafkaStream fetch;
    private int pending;
    private int frame = NO_FRAME;
    private long exchangeId;
    private long offset = FIRST_OFFSET;
    private int completed;
    private long exchanges;
    private long commits;
    private long produced;
    private long producedBytes;
    private long tombstones;

    KafkaStub(
        int kafkaTypeId,
        Rpc rpc,
        byte[] message)
    {
        this.rpc = rpc;
        this.message = new UnsafeBufferEx(message);
        this.requests = new Template[rpc.requests];
        for (int request = 0; request < rpc.requests; request++)
        {
            requests[request] = new Template(fetchEx(kafkaTypeId, rpc, request == 0));
        }
        this.tombstone = new Template(fetchEx(kafkaTypeId, rpc, false));
    }

    @Override
    Stream supplyStream()
    {
        return new KafkaStream();
    }

    void request()
    {
        pending++;
    }

    int pump()
    {
        int frames = 0;

        while (fetch != null && (frame != NO_FRAME || pending > 0) && fetch.sendFrame())
        {
            frames++;
        }

        return frames;
    }

    boolean fetching()
    {
        return fetch != null && StreamState.replyOpened(fetch.state);
    }

    int completed()
    {
        return completed;
    }

    void take()
    {
        completed--;
    }

    long exchanges()
    {
        return exchanges;
    }

    long commits()
    {
        return commits;
    }

    long produced()
    {
        return produced;
    }

    long producedBytes()
    {
        return producedBytes;
    }

    long tombstones()
    {
        return tombstones;
    }

    private boolean isStatusOk(
        KafkaHeaderFW header)
    {
        return statusNameRO.equals(header.name()) && statusOkRO.equals(header.value());
    }

    private static byte[] fetchEx(
        int kafkaTypeId,
        Rpc rpc,
        boolean first)
    {
        final KafkaFunctions.KafkaDataExBuilder.KafkaMergedDataExBuilder.KafkaMergedFetchDataExBuilder builder =
            KafkaFunctions.dataEx()
                .typeId(kafkaTypeId)
                .merged()
                    .fetch()
                        .timestamp(1L)
                        .partition(0, OFFSET_MARKER, OFFSET_MARKER)
                        .key(CORRELATION_MARKER)
                        .header("zilla:identity", "test")
                        .header("zilla:service", Rpc.SERVICE)
                        .header("zilla:method", rpc.method)
                        .header("zilla:reply-to", REPLY_TO)
                        .header("zilla:correlation-id", CORRELATION_MARKER);

        if (first)
        {
            builder
                .header("meta:idempotency-key", "59410e57-3e0f-4b61-9328-f645a7968ac8")
                .header("meta:custom-bin", "dGVzdA==");
        }

        return builder.build().build();
    }

    private static OctetsFW octets(
        String value)
    {
        final byte[] bytes = value.getBytes(UTF_8);
        return new OctetsFW().wrap(new UnsafeBufferEx(bytes), 0, bytes.length);
    }

    private final class Template
    {
        private final MutableDirectBufferEx extension;
        private final int[] correlationPositions;
        private final int[] offsetPositions;
        private final ByteOrder offsetOrder;

        private Template(
            byte[] bytes)
        {
            this.extension = new UnsafeBufferEx(bytes);

            final byte[] marker = CORRELATION_MARKER.getBytes(UTF_8);
            final List<Integer> correlations = new ArrayList<>();
            for (int index = 0; index + marker.length <= bytes.length; index++)
            {
                int length = 0;
                while (length < marker.length && bytes[index + length] == marker[length])
                {
                    length++;
                }

                if (length == marker.length)
                {
                    correlations.add(index + CORRELATION_PREFIX.length());
                }
            }

            ByteOrder order = ByteOrder.LITTLE_ENDIAN;
            List<Integer> offsets = positionsOf(extension, bytes.length, order);
            if (offsets.isEmpty())
            {
                order = ByteOrder.BIG_ENDIAN;
                offsets = positionsOf(extension, bytes.length, order);
            }

            if (correlations.isEmpty() || offsets.isEmpty())
            {
                throw new IllegalStateException("fetch data extension markers not found");
            }

            this.correlationPositions = correlations.stream().mapToInt(Integer::intValue).toArray();
            this.offsetPositions = offsets.stream().mapToInt(Integer::intValue).toArray();
            this.offsetOrder = order;
        }

        private void correlate(
            long id)
        {
            for (int position : correlationPositions)
            {
                long remaining = id;
                for (int digit = CORRELATION_DIGITS - 1; digit >= 0; digit--)
                {
                    extension.putByte(position + digit, (byte) ('0' + remaining % 10L));
                    remaining /= 10L;
                }
            }
        }

        private void position(
            long value)
        {
            for (int position : offsetPositions)
            {
                extension.putLong(position, value, offsetOrder);
            }
        }

        private static List<Integer> positionsOf(
            MutableDirectBufferEx buffer,
            int length,
            ByteOrder order)
        {
            final List<Integer> positions = new ArrayList<>();
            for (int index = 0; index + Long.BYTES <= length; index++)
            {
                if (buffer.getLong(index, order) == OFFSET_MARKER)
                {
                    positions.add(index);
                }
            }

            return positions;
        }
    }

    private final class KafkaStream extends Stream
    {
        private boolean fetching;

        @Override
        boolean onBegin(
            BeginFW begin)
        {
            final KafkaBeginExFW beginEx = begin.extension().get(kafkaBeginExRO::tryWrap);
            final KafkaCapabilities capabilities = beginEx != null && beginEx.kind() == KafkaBeginExFW.KIND_MERGED
                ? beginEx.merged().capabilities().get()
                : null;

            fetching = capabilities == KafkaCapabilities.FETCH_ONLY;
            final boolean accepted = fetching && fetch == null || capabilities == KafkaCapabilities.PRODUCE_ONLY;

            if (accepted)
            {
                if (fetching)
                {
                    fetch = this;
                }

                doReplyBegin(emptyEx);
            }

            return accepted;
        }

        @Override
        void onData(
            DataFW data)
        {
            if (data.payload() != null)
            {
                produced++;
                producedBytes += data.payload().sizeof();
            }
            else
            {
                tombstones++;

                final KafkaDataExFW dataEx = data.extension().get(kafkaDataExRO::tryWrap);
                if (dataEx == null || !dataEx.merged().produce().headers().anyMatch(statusOk))
                {
                    unexpect();
                }
            }
        }

        @Override
        void onFlush(
            FlushFW flush)
        {
            commits++;
        }

        @Override
        void onEnd()
        {
            if (fetching)
            {
                fetch = null;
            }
            else
            {
                exchanges++;
                completed++;
            }

            doReplyEnd();
        }

        private boolean sendFrame()
        {
            if (frame == NO_FRAME)
            {
                pending--;
                frame = 0;
                exchangeId++;
                tombstone.correlate(exchangeId);
                for (Template request : requests)
                {
                    request.correlate(exchangeId);
                }
            }

            final boolean last = frame == rpc.requests;
            final int reserved = (last ? 0 : message.capacity()) + replyPad;
            final boolean sent = replyCredit(reserved);

            if (sent)
            {
                final Template template = last ? tombstone : requests[frame];
                template.position(offset++);
                doReplyData(last ? null : message, template.extension, reserved);
                frame = last ? NO_FRAME : frame + 1;
            }

            return sent;
        }
    }
}
