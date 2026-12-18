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
package io.aklivity.zilla.runtime.binding.kafka.internal.bench;

import static java.nio.ByteOrder.BIG_ENDIAN;

import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32C;

import org.agrona.collections.IntArrayQueue;
import org.agrona.collections.LongArrayQueue;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.WindowFW;

/**
 * Stands in for a Kafka broker connection: accepts the network streams opened by the client binding, reads
 * length-prefixed Kafka requests and answers each one, in order, once {@code delayNanos} has elapsed. Responses
 * are only produced by {@link #drain()}, which the benchmark thread calls, so the delay is observable
 * and a request is never answered from inside the frame that carried it.
 * <p>
 * The requests answered, in the flexible versions the client binding sends, are {@code InitProducerId v2},
 * {@code Metadata v9} (one broker, topic {@code test}, one partition led by broker {@code 0xb1}), {@code Produce v9}
 * (one topic, one partition, one record batch, acknowledged at the offset following the previous batch) and, when the
 * stub is built with a fetch batch, {@code Fetch v12}
 * (always answered at once with a batch of the configured records, based at the offset the request asks for). Requests
 * may be pipelined and may arrive fragmented: every request found is queued once complete, and {@link #maxPipelined()}
 * reports the deepest queue seen on any connection.
 * <p>
 * The response a real broker would have ready is encoded once, here; answering a request patches only the fields
 * that differ per request (correlation id, offsets) and writes the response in as many frames as the reply window
 * allows, so the stub allocates nothing per request.
 */
final class KafkaBrokerStub implements BindingHandler
{
    private static final int API_KEY_PRODUCE = 0;
    private static final int API_KEY_FETCH = 1;
    private static final int API_KEY_METADATA = 3;
    private static final int API_KEY_INIT_PRODUCER_ID = 22;

    private static final int INIT_PRODUCER_ID_RESPONSE_LENGTH = 26;
    private static final int METADATA_RESPONSE_LENGTH = 96;
    private static final int PRODUCE_RESPONSE_LENGTH = 55;
    private static final int PRODUCE_RESPONSE_BASE_OFFSET = 22;

    private static final int FETCH_RESPONSE_HIGH_WATERMARK = 32;
    private static final int FETCH_RESPONSE_STABLE_OFFSET = 40;
    private static final int FETCH_RESPONSE_RECORD_SET_LENGTH = 61;
    private static final int FETCH_RESPONSE_TAIL_LENGTH = 3;

    private static final int BATCH_HEADER_LENGTH = 61;
    private static final int BATCH_LENGTH_OFFSET = 8;
    private static final int BATCH_CRC_OFFSET = 17;
    private static final int BATCH_CRC_DATA_OFFSET = 21;
    private static final int BATCH_RECORD_COUNT_OFFSET = 57;
    private static final long BATCH_TIMESTAMP = 1_700_000_000_000L;

    private static final int WINDOW = 64 * 1024;
    private static final int FRAGMENT_MAX = 32 * 1024;
    private static final int FLAGS_INIT_FIN = 0x03;

    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final WindowFW windowRO = new WindowFW();
    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[2 * FRAGMENT_MAX]);
    private final MutableDirectBufferEx initProducerIdResponse = new UnsafeBufferEx(new byte[INIT_PRODUCER_ID_RESPONSE_LENGTH]);
    private final MutableDirectBufferEx metadataResponse = new UnsafeBufferEx(new byte[METADATA_RESPONSE_LENGTH]);
    private final MutableDirectBufferEx produceResponse = new UnsafeBufferEx(new byte[PRODUCE_RESPONSE_LENGTH]);
    private final MutableDirectBufferEx fetchResponseTemplate;
    private final IntArrayQueue acknowledgedRecords = new IntArrayQueue();
    private final List<BrokerStream> streams = new ArrayList<>();
    private final long delayNanos;
    private final int fetchRecords;

    private long requests;
    private int maxPipelined;
    private long producedRequests;
    private long producedRecords;
    private long producedValueBytes;
    private long producedOffset;
    private long fetchedRecords;
    private long fetchOffsetMismatches;
    private long nextFetchOffset;
    private int varintLimit;
    private int fetchResponseBatch;

    KafkaBrokerStub(
        long delayNanos)
    {
        this(delayNanos, 0, 0);
    }

    KafkaBrokerStub(
        long delayNanos,
        int fetchRecords,
        int fetchPayloadBytes)
    {
        this.delayNanos = delayNanos;
        this.fetchRecords = fetchRecords;

        initProducerIdResponse.putInt(0, INIT_PRODUCER_ID_RESPONSE_LENGTH - 4, BIG_ENDIAN);
        initProducerIdResponse.putByte(8, (byte) 0);
        initProducerIdResponse.putInt(9, 0, BIG_ENDIAN);
        initProducerIdResponse.putShort(13, (short) 0, BIG_ENDIAN);
        initProducerIdResponse.putLong(15, 1L, BIG_ENDIAN);
        initProducerIdResponse.putShort(23, (short) 2, BIG_ENDIAN);
        initProducerIdResponse.putByte(25, (byte) 0);

        encodeMetadataResponse();
        encodeProduceResponse();
        this.fetchResponseTemplate = fetchRecords != 0 ? encodeFetchResponse(fetchRecords, fetchPayloadBytes) : null;
    }

    long requests()
    {
        return requests;
    }

    int maxPipelined()
    {
        return maxPipelined;
    }

    long producedRequests()
    {
        return producedRequests;
    }

    long producedRecords()
    {
        return producedRecords;
    }

    long producedValueBytes()
    {
        return producedValueBytes;
    }

    long fetchedRecords()
    {
        return fetchedRecords;
    }

    long fetchOffsetMismatches()
    {
        return fetchOffsetMismatches;
    }

    int pollAcknowledgedRecords()
    {
        return acknowledgedRecords.pollInt();
    }

    int drain()
    {
        final long now = System.nanoTime();

        int work = 0;
        for (int index = 0; index < streams.size(); index++)
        {
            work += streams.get(index).drain(now);
        }

        return work;
    }

    @Override
    public MessageConsumer newStream(
        int msgTypeId,
        DirectBufferEx buffer,
        int index,
        int length,
        MessageConsumer sender)
    {
        final BrokerStream stream = new BrokerStream(sender);
        streams.add(stream);
        return stream::onMessage;
    }

    private void encodeMetadataResponse()
    {
        metadataResponse.putInt(0, METADATA_RESPONSE_LENGTH - 4, BIG_ENDIAN);
        metadataResponse.putByte(8, (byte) 0);
        metadataResponse.putInt(9, 0, BIG_ENDIAN);
        int offset = putVarUInt(metadataResponse, 13, 1 + 1);
        metadataResponse.putInt(offset, 0xb1, BIG_ENDIAN);
        offset = putCompactString(metadataResponse, offset + 4, "broker1.example.com");
        metadataResponse.putInt(offset, 9092, BIG_ENDIAN);
        offset = putVarUInt(metadataResponse, offset + 4, 0);
        offset = putVarUInt(metadataResponse, offset, 0);
        offset = putCompactString(metadataResponse, offset, "cluster 1");
        metadataResponse.putInt(offset, 1, BIG_ENDIAN);
        offset = putVarUInt(metadataResponse, offset + 4, 1 + 1);
        metadataResponse.putShort(offset, (short) 0, BIG_ENDIAN);
        offset = putCompactString(metadataResponse, offset + 2, "test");
        metadataResponse.putByte(offset, (byte) 0);
        offset = putVarUInt(metadataResponse, offset + 1, 1 + 1);
        metadataResponse.putShort(offset, (short) 0, BIG_ENDIAN);
        metadataResponse.putInt(offset + 2, 0, BIG_ENDIAN);
        metadataResponse.putInt(offset + 6, 0xb1, BIG_ENDIAN);
        metadataResponse.putInt(offset + 10, 0, BIG_ENDIAN);
        offset = putVarUInt(metadataResponse, offset + 14, 0 + 1);
        offset = putVarUInt(metadataResponse, offset, 0 + 1);
        offset = putVarUInt(metadataResponse, offset, 0 + 1);
        offset = putVarUInt(metadataResponse, offset, 0);
        metadataResponse.putInt(offset, 0, BIG_ENDIAN);
        offset = putVarUInt(metadataResponse, offset + 4, 0);
        metadataResponse.putInt(offset, 0, BIG_ENDIAN);
        offset = putVarUInt(metadataResponse, offset + 4, 0);
        assert offset == METADATA_RESPONSE_LENGTH;
    }

    private void encodeProduceResponse()
    {
        produceResponse.putInt(0, PRODUCE_RESPONSE_LENGTH - 4, BIG_ENDIAN);
        produceResponse.putByte(8, (byte) 0);
        int offset = putVarUInt(produceResponse, 9, 1 + 1);
        offset = putCompactString(produceResponse, offset, "test");
        offset = putVarUInt(produceResponse, offset, 1 + 1);
        produceResponse.putInt(offset, 0, BIG_ENDIAN);
        produceResponse.putShort(offset + 4, (short) 0, BIG_ENDIAN);
        assert offset + 6 == PRODUCE_RESPONSE_BASE_OFFSET;
        produceResponse.putLong(PRODUCE_RESPONSE_BASE_OFFSET, 0L, BIG_ENDIAN);
        produceResponse.putLong(PRODUCE_RESPONSE_BASE_OFFSET + 8, 0L, BIG_ENDIAN);
        produceResponse.putLong(PRODUCE_RESPONSE_BASE_OFFSET + 16, 0L, BIG_ENDIAN);
        offset = putVarUInt(produceResponse, PRODUCE_RESPONSE_BASE_OFFSET + 24, 0 + 1);
        offset = putVarUInt(produceResponse, offset, 0);
        offset = putVarUInt(produceResponse, offset, 0);
        offset = putVarUInt(produceResponse, offset, 0);
        produceResponse.putInt(offset, 0, BIG_ENDIAN);
        offset = putVarUInt(produceResponse, offset + 4, 0);
        assert offset == PRODUCE_RESPONSE_LENGTH;
    }

    private MutableDirectBufferEx encodeFetchResponse(
        int records,
        int payloadBytes)
    {
        int recordsLength = 0;
        for (int record = 0; record < records; record++)
        {
            final int body = sizeofRecordBody(record, payloadBytes);
            recordsLength += sizeofVarint(body) + body;
        }

        final int recordSetLength = BATCH_HEADER_LENGTH + recordsLength;
        fetchResponseBatch = FETCH_RESPONSE_RECORD_SET_LENGTH + sizeofVarUInt(recordSetLength + 1);
        final int responseLength = fetchResponseBatch + recordSetLength + FETCH_RESPONSE_TAIL_LENGTH;
        final byte[] bytes = new byte[responseLength];
        final MutableDirectBufferEx response = new UnsafeBufferEx(bytes);

        response.putInt(0, responseLength - 4, BIG_ENDIAN);
        response.putByte(8, (byte) 0);
        response.putInt(9, 0, BIG_ENDIAN);
        response.putShort(13, (short) 0, BIG_ENDIAN);
        response.putInt(15, 0, BIG_ENDIAN);
        int offset = putVarUInt(response, 19, 1 + 1);
        offset = putCompactString(response, offset, "test");
        offset = putVarUInt(response, offset, 1 + 1);
        response.putInt(offset, 0, BIG_ENDIAN);
        response.putShort(offset + 4, (short) 0, BIG_ENDIAN);
        assert offset + 6 == FETCH_RESPONSE_HIGH_WATERMARK;
        response.putLong(FETCH_RESPONSE_STABLE_OFFSET + 8, -1L, BIG_ENDIAN);
        offset = putVarUInt(response, FETCH_RESPONSE_STABLE_OFFSET + 16, 0);
        response.putInt(offset, -1, BIG_ENDIAN);
        offset = putVarUInt(response, offset + 4, recordSetLength + 1);
        assert offset == fetchResponseBatch;

        final int batch = fetchResponseBatch;
        response.putLong(batch, 0L, BIG_ENDIAN);
        response.putInt(batch + BATCH_LENGTH_OFFSET, recordSetLength - 12, BIG_ENDIAN);
        response.putInt(batch + 12, 0, BIG_ENDIAN);
        response.putByte(batch + 16, (byte) 2);
        response.putShort(batch + 21, (short) 0, BIG_ENDIAN);
        response.putInt(batch + 23, records - 1, BIG_ENDIAN);
        response.putLong(batch + 27, BATCH_TIMESTAMP, BIG_ENDIAN);
        response.putLong(batch + 35, BATCH_TIMESTAMP, BIG_ENDIAN);
        response.putLong(batch + 43, -1L, BIG_ENDIAN);
        response.putShort(batch + 51, (short) -1, BIG_ENDIAN);
        response.putInt(batch + 53, -1, BIG_ENDIAN);
        response.putInt(batch + BATCH_RECORD_COUNT_OFFSET, records, BIG_ENDIAN);

        int progress = batch + BATCH_HEADER_LENGTH;
        for (int record = 0; record < records; record++)
        {
            progress = putVarint(response, progress, sizeofRecordBody(record, payloadBytes));
            progress = putRecordBody(response, progress, record, payloadBytes);
        }
        progress = putVarUInt(response, progress, 0);
        progress = putVarUInt(response, progress, 0);
        progress = putVarUInt(response, progress, 0);
        assert progress == responseLength;

        final CRC32C crc32c = new CRC32C();
        crc32c.update(bytes, batch + BATCH_CRC_DATA_OFFSET, recordSetLength - BATCH_CRC_DATA_OFFSET);
        response.putInt(batch + BATCH_CRC_OFFSET, (int) crc32c.getValue(), BIG_ENDIAN);

        return response;
    }

    private static int sizeofRecordBody(
        int record,
        int payloadBytes)
    {
        return 1 + sizeofVarint(0) + sizeofVarint(record) + sizeofVarint(-1) +
            sizeofVarint(payloadBytes) + payloadBytes + sizeofVarint(0);
    }

    private static int putRecordBody(
        MutableDirectBufferEx buffer,
        int offset,
        int record,
        int payloadBytes)
    {
        buffer.putByte(offset, (byte) 0);

        int progress = putVarint(buffer, offset + 1, 0);
        progress = putVarint(buffer, progress, record);
        progress = putVarint(buffer, progress, -1);
        progress = putVarint(buffer, progress, payloadBytes);
        for (int index = 0; index < payloadBytes; index++)
        {
            buffer.putByte(progress++, (byte) ('a' + index % 26));
        }

        return putVarint(buffer, progress, 0);
    }

    private static int putCompactString(
        MutableDirectBufferEx buffer,
        int offset,
        String value)
    {
        final int progress = putVarUInt(buffer, offset, value.length() + 1);
        buffer.putStringWithoutLengthAscii(progress, value);
        return progress + value.length();
    }

    private static int sizeofVarUInt(
        int value)
    {
        int remaining = value;

        int size = 1;
        while ((remaining & ~0x7f) != 0)
        {
            remaining >>>= 7;
            size++;
        }

        return size;
    }

    private static int putVarUInt(
        MutableDirectBufferEx buffer,
        int offset,
        int value)
    {
        int remaining = value;

        int progress = offset;
        while ((remaining & ~0x7f) != 0)
        {
            buffer.putByte(progress++, (byte) ((remaining & 0x7f) | 0x80));
            remaining >>>= 7;
        }
        buffer.putByte(progress++, (byte) remaining);

        return progress;
    }

    private int getVarUInt(
        DirectBufferEx buffer,
        int offset)
    {
        int value = 0;
        int shift = 0;
        int progress = offset;
        int octet;
        do
        {
            octet = buffer.getByte(progress++);
            value |= (octet & 0x7f) << shift;
            shift += 7;
        }
        while ((octet & 0x80) != 0);

        varintLimit = progress;

        return value;
    }

    private int skipCompactString(
        DirectBufferEx buffer,
        int offset)
    {
        final int length = getVarUInt(buffer, offset);
        return varintLimit + Math.max(length - 1, 0);
    }

    private static int sizeofVarint(
        int value)
    {
        int zigzag = (value << 1) ^ (value >> 31);

        int size = 1;
        while ((zigzag & ~0x7f) != 0)
        {
            zigzag >>>= 7;
            size++;
        }

        return size;
    }

    private static int putVarint(
        MutableDirectBufferEx buffer,
        int offset,
        int value)
    {
        int zigzag = (value << 1) ^ (value >> 31);

        int progress = offset;
        while ((zigzag & ~0x7f) != 0)
        {
            buffer.putByte(progress++, (byte) ((zigzag & 0x7f) | 0x80));
            zigzag >>>= 7;
        }
        buffer.putByte(progress++, (byte) zigzag);

        return progress;
    }

    private int getVarint(
        DirectBufferEx buffer,
        int offset)
    {
        int zigzag = 0;
        int shift = 0;
        int progress = offset;
        int octet;
        do
        {
            octet = buffer.getByte(progress++);
            zigzag |= (octet & 0x7f) << shift;
            shift += 7;
        }
        while ((octet & 0x80) != 0);

        varintLimit = progress;

        return (zigzag >>> 1) ^ -(zigzag & 1);
    }

    private final class BrokerStream
    {
        private final MessageConsumer sender;
        private final LongArrayQueue dueNanos = new LongArrayQueue();
        private final LongArrayQueue correlationIds = new LongArrayQueue();
        private final LongArrayQueue apiKeys = new LongArrayQueue();
        private final LongArrayQueue arguments = new LongArrayQueue();

        private MutableDirectBufferEx requestBuffer;
        private int requestLimit;
        private MutableDirectBufferEx fetchResponse;
        private MutableDirectBufferEx response;
        private int responseOffset;
        private int responseLimit;

        private int state;
        private long originId;
        private long routedId;
        private long initialId;
        private long replyId;
        private long initialSeq;
        private long replySeq;
        private long replyAck;
        private int replyMax;
        private int replyPad;

        private BrokerStream(
            MessageConsumer sender)
        {
            this.sender = sender;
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
                final BeginFW begin = beginRO.wrap(buffer, index, index + length);
                originId = begin.originId();
                routedId = begin.routedId();
                initialId = begin.streamId();
                replyId = initialId & ~1L;
                state = StreamState.openInitial(state);
                doInitialWindow();
                doReplyBegin();
                break;
            case DataFW.TYPE_ID:
                final DataFW data = dataRO.wrap(buffer, index, index + length);
                initialSeq += data.reserved();
                final OctetsFW payload = data.payload();
                onRequests(payload.buffer(), payload.offset(), payload.limit());
                doInitialWindow();
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                replyAck = window.acknowledge();
                replyMax = window.maximum();
                replyPad = window.padding();
                break;
            case EndFW.TYPE_ID:
            case AbortFW.TYPE_ID:
            case ResetFW.TYPE_ID:
                state = StreamState.closeReply(StreamState.closeInitial(state));
                break;
            default:
                break;
            }
        }

        private void onRequests(
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            final long due = System.nanoTime() + delayNanos;

            if (requestLimit == 0)
            {
                final int progress = onRequests(buffer, offset, limit, due);
                if (progress < limit)
                {
                    appendRequest(buffer, progress, limit);
                }
            }
            else
            {
                appendRequest(buffer, offset, limit);
                final int progress = onRequests(requestBuffer, 0, requestLimit, due);
                requestBuffer.putBytes(0, requestBuffer, progress, requestLimit - progress);
                requestLimit -= progress;
            }

            maxPipelined = Math.max(maxPipelined, dueNanos.size());
        }

        private void appendRequest(
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            final int length = limit - offset;
            if (requestBuffer == null || requestLimit + length > requestBuffer.capacity())
            {
                final MutableDirectBufferEx grown =
                    new UnsafeBufferEx(new byte[Math.max(2 * (requestLimit + length), 1024)]);
                if (requestBuffer != null)
                {
                    grown.putBytes(0, requestBuffer, 0, requestLimit);
                }
                requestBuffer = grown;
            }

            requestBuffer.putBytes(requestLimit, buffer, offset, length);
            requestLimit += length;
        }

        private int onRequests(
            DirectBufferEx buffer,
            int offset,
            int limit,
            long due)
        {
            int progress = offset;
            while (progress + 4 <= limit && progress + 4 + buffer.getInt(progress, BIG_ENDIAN) <= limit)
            {
                final int size = buffer.getInt(progress, BIG_ENDIAN);
                final int apiKey = buffer.getShort(progress + 4, BIG_ENDIAN);
                final int correlationId = buffer.getInt(progress + 8, BIG_ENDIAN);

                final long argument;
                switch (apiKey)
                {
                case API_KEY_PRODUCE:
                    argument = onProduce(buffer, progress + 4);
                    break;
                case API_KEY_FETCH:
                    argument = onFetch(buffer, progress + 4);
                    break;
                case API_KEY_METADATA:
                case API_KEY_INIT_PRODUCER_ID:
                    argument = 0L;
                    break;
                default:
                    throw new IllegalStateException("unexpected api key " + apiKey);
                }

                dueNanos.addLong(due);
                correlationIds.addLong(correlationId);
                apiKeys.addLong(apiKey);
                arguments.addLong(argument);
                requests++;
                progress += 4 + size;
            }

            return progress;
        }

        private long onProduce(
            DirectBufferEx buffer,
            int offset)
        {
            int progress = offset + 8;
            progress += 2 + Math.max(buffer.getShort(progress, BIG_ENDIAN), 0);
            progress += 1;
            progress = skipCompactString(buffer, progress);
            progress += 6;
            assert getVarUInt(buffer, progress) == 1 + 1 : "single topic produce";
            progress = skipCompactString(buffer, varintLimit);
            assert getVarUInt(buffer, progress) == 1 + 1 : "single partition produce";
            progress = varintLimit + 4;
            getVarUInt(buffer, progress);
            progress = varintLimit;

            final int records = buffer.getInt(progress + BATCH_RECORD_COUNT_OFFSET, BIG_ENDIAN);
            progress += BATCH_HEADER_LENGTH;
            for (int record = 0; record < records; record++)
            {
                final int length = getVarint(buffer, progress);
                final int recordLimit = varintLimit + length;
                getVarint(buffer, varintLimit + 1);
                getVarint(buffer, varintLimit);
                final int keyLength = getVarint(buffer, varintLimit);
                final int valueLength = getVarint(buffer, varintLimit + Math.max(keyLength, 0));
                producedValueBytes += Math.max(valueLength, 0);
                progress = recordLimit;
            }

            producedRequests++;
            producedRecords += records;

            return records;
        }

        private long onFetch(
            DirectBufferEx buffer,
            int offset)
        {
            int progress = offset + 8;
            progress += 2 + Math.max(buffer.getShort(progress, BIG_ENDIAN), 0);
            progress += 1;
            progress += 25;
            assert getVarUInt(buffer, progress) == 1 + 1 : "single topic fetch";
            progress = skipCompactString(buffer, varintLimit);
            assert getVarUInt(buffer, progress) == 1 + 1 : "single partition fetch";
            progress = varintLimit + 8;

            final long fetchOffset = buffer.getLong(progress, BIG_ENDIAN);
            if (fetchOffset != nextFetchOffset)
            {
                fetchOffsetMismatches++;
            }
            nextFetchOffset = fetchOffset + fetchRecords;

            return fetchOffset;
        }

        private int drain(
            long now)
        {
            int work = 0;

            boolean progress = true;
            while (progress)
            {
                if (responseLimit == 0 && !dueNanos.isEmpty() && dueNanos.peekLong() <= now)
                {
                    dueNanos.removeLong();
                    prepareResponse((int) apiKeys.removeLong(), (int) correlationIds.removeLong(), arguments.removeLong());
                    work++;
                }

                final int credit = (int) (replyAck + replyMax - replySeq) - replyPad;
                progress = responseLimit != 0 && credit > 0;
                if (progress)
                {
                    doReplyData(Math.min(Math.min(credit, responseLimit - responseOffset), FRAGMENT_MAX));
                }
            }

            return work;
        }

        private void prepareResponse(
            int apiKey,
            int correlationId,
            long argument)
        {
            switch (apiKey)
            {
            case API_KEY_INIT_PRODUCER_ID:
                response = initProducerIdResponse;
                break;
            case API_KEY_METADATA:
                response = metadataResponse;
                break;
            case API_KEY_PRODUCE:
                response = produceResponse;
                response.putLong(PRODUCE_RESPONSE_BASE_OFFSET, producedOffset, BIG_ENDIAN);
                producedOffset += argument;
                acknowledgedRecords.addInt((int) argument);
                break;
            default:
                if (fetchResponse == null)
                {
                    fetchResponse = new UnsafeBufferEx(new byte[fetchResponseTemplate.capacity()]);
                    fetchResponse.putBytes(0, fetchResponseTemplate, 0, fetchResponseTemplate.capacity());
                }
                response = fetchResponse;
                response.putLong(FETCH_RESPONSE_HIGH_WATERMARK, argument + fetchRecords, BIG_ENDIAN);
                response.putLong(FETCH_RESPONSE_STABLE_OFFSET, argument + fetchRecords, BIG_ENDIAN);
                response.putLong(fetchResponseBatch, argument, BIG_ENDIAN);
                fetchedRecords += fetchRecords;
                break;
            }

            response.putInt(4, correlationId, BIG_ENDIAN);
            responseOffset = 0;
            responseLimit = response.capacity();
        }

        private void doInitialWindow()
        {
            final WindowFW window = windowRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(routedId)
                .routedId(originId)
                .streamId(initialId)
                .sequence(initialSeq)
                .acknowledge(initialSeq)
                .state(state)
                .maximum(WINDOW)
                .budgetId(0L)
                .padding(0)
                .build();

            sender.accept(window.typeId(), window.buffer(), window.offset(), window.sizeof());
        }

        private void doReplyBegin()
        {
            state = StreamState.openingReply(state);

            final BeginFW begin = beginRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(routedId)
                .routedId(originId)
                .streamId(replyId)
                .sequence(replySeq)
                .acknowledge(replyAck)
                .state(state)
                .maximum(0)
                .affinity(0L)
                .build();

            sender.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());
        }

        private void doReplyData(
            int length)
        {
            final DataFW data = dataRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(routedId)
                .routedId(originId)
                .streamId(replyId)
                .sequence(replySeq)
                .acknowledge(replyAck)
                .state(state)
                .maximum(0)
                .flags(FLAGS_INIT_FIN)
                .budgetId(0L)
                .reserved(length + replyPad)
                .payload(response, responseOffset, length)
                .build();

            replySeq += data.reserved();
            responseOffset += length;

            if (responseOffset == responseLimit)
            {
                responseLimit = 0;
            }

            sender.accept(data.typeId(), data.buffer(), data.offset(), data.sizeof());
        }
    }
}
