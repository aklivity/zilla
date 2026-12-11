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

import io.aklivity.zilla.runtime.binding.ws.internal.types.stream.HttpBeginExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.internal.types.stream.BeginFW;

/**
 * The network side of a ws client binding after the opening handshake: every masked frame received is
 * echoed back as an unmasked frame of the same kind, and a ping is answered with a pong.
 */
final class WsNetPeer extends NetPeer
{
    private static final int WRITER_CAPACITY = 256 * 1024;
    private static final int HANDSHAKE_CAPACITY = 2048;
    private static final int FRAME_CAPACITY = 128 * 1024;
    private static final int MASK_LENGTH = 4;
    private static final int OPCODE_PING = 0x09;
    private static final int FLAGS_PONG = 0x8a;

    private final HttpBeginExFW httpBeginExRO = new HttpBeginExFW();
    private final UnsafeBufferEx handshakeView = new UnsafeBufferEx(new byte[0]);
    private final MutableDirectBufferEx handshakeBuffer = new UnsafeBufferEx(new byte[HANDSHAKE_CAPACITY]);
    private final HttpBeginExFW.Builder httpBeginExRW = new HttpBeginExFW.Builder();
    private final int httpTypeId;

    WsNetPeer(
        int httpTypeId)
    {
        super(WRITER_CAPACITY);
        this.httpTypeId = httpTypeId;
    }

    @Override
    DirectBufferEx replyBeginEx(
        BeginFW begin)
    {
        final HttpBeginExFW request = httpBeginExRO.wrap(begin.extension().buffer(), begin.extension().offset(),
            begin.extension().limit());

        final String[] key = new String[1];
        request.headers().forEach(h ->
        {
            if ("sec-websocket-key".equals(h.name().asString()))
            {
                key[0] = h.value().asString();
            }
        });

        final String accept = WsWire.accept(key[0]);
        final HttpBeginExFW response = httpBeginExRW.wrap(handshakeBuffer, 0, handshakeBuffer.capacity())
            .typeId(httpTypeId)
            .headersItem(h -> h.name(":status").value("101"))
            .headersItem(h -> h.name("upgrade").value("websocket"))
            .headersItem(h -> h.name("connection").value("upgrade"))
            .headersItem(h -> h.name("sec-websocket-accept").value(accept))
            .build();

        handshakeView.wrap(handshakeBuffer, 0, response.sizeof());

        return handshakeView;
    }

    @Override
    Session newSession()
    {
        return new WsSession();
    }

    private final class WsSession implements Session
    {
        private final MutableDirectBufferEx inbound = new UnsafeBufferEx(new byte[FRAME_CAPACITY]);
        private final MutableDirectBufferEx carry = new UnsafeBufferEx(new byte[FRAME_CAPACITY]);
        private final MutableDirectBufferEx reply = new UnsafeBufferEx(new byte[FRAME_CAPACITY]);

        private int inboundLimit;

        @Override
        public void onOpen(
            NetStream stream)
        {
            inboundLimit = 0;
        }

        @Override
        public void onBytes(
            NetStream stream,
            DirectBufferEx buffer,
            int offset,
            int limit)
        {
            inbound.putBytes(inboundLimit, buffer, offset, limit - offset);
            inboundLimit += limit - offset;

            int progress = 0;
            int frameLength = frameLength(progress);
            while (frameLength != 0)
            {
                echo(stream, progress);
                countReceived();
                progress += frameLength;
                frameLength = frameLength(progress);
            }

            final int remaining = inboundLimit - progress;
            if (progress != 0 && remaining != 0)
            {
                carry.putBytes(0, inbound, progress, remaining);
                inbound.putBytes(0, carry, 0, remaining);
            }
            inboundLimit = remaining;
        }

        private int frameLength(
            int offset)
        {
            int length = 0;

            if (inboundLimit - offset >= 2)
            {
                final int headerLength = 2 + lengthBytes(offset) + MASK_LENGTH;

                if (inboundLimit - offset >= headerLength)
                {
                    final int total = headerLength + payloadLength(offset);
                    length = inboundLimit - offset >= total ? total : 0;
                }
            }

            return length;
        }

        private int lengthBytes(
            int offset)
        {
            final int code = inbound.getByte(offset + 1) & 0x7f;

            return code == 126 ? 2 : code == 127 ? 8 : 0;
        }

        private int payloadLength(
            int offset)
        {
            final int code = inbound.getByte(offset + 1) & 0x7f;
            final int lengthBytes = lengthBytes(offset);

            int length = code;
            if (lengthBytes != 0)
            {
                length = 0;
                for (int index = 0; index < lengthBytes; index++)
                {
                    length = (length << 8) | (inbound.getByte(offset + 2 + index) & 0xff);
                }
            }

            return length;
        }

        private void echo(
            NetStream stream,
            int offset)
        {
            final int first = inbound.getByte(offset) & 0xff;
            final int maskOffset = offset + 2 + lengthBytes(offset);
            final int payloadOffset = maskOffset + MASK_LENGTH;
            final int payloadLength = payloadLength(offset);

            final int flags = (first & 0x0f) == OPCODE_PING ? FLAGS_PONG : first;
            final int replyLengthBytes = payloadLength < 126 ? 0 : 2;

            reply.putByte(0, (byte) flags);
            reply.putByte(1, (byte) (replyLengthBytes == 0 ? payloadLength : 126));
            if (replyLengthBytes != 0)
            {
                reply.putByte(2, (byte) (payloadLength >>> 8));
                reply.putByte(3, (byte) payloadLength);
            }

            final int replyPayloadOffset = 2 + replyLengthBytes;
            for (int index = 0; index < payloadLength; index++)
            {
                reply.putByte(replyPayloadOffset + index,
                    (byte) (inbound.getByte(payloadOffset + index) ^ inbound.getByte(maskOffset + (index & 3))));
            }

            stream.write(reply, 0, replyPayloadOffset + payloadLength);
        }
    }
}
