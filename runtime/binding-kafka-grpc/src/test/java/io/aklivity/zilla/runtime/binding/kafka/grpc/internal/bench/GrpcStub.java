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

import io.aklivity.zilla.runtime.binding.kafka.grpc.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.kafka.grpc.internal.types.stream.GrpcBeginExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.DataFW;
import io.aklivity.zilla.specs.binding.grpc.internal.GrpcFunctions;

final class GrpcStub extends StubPeer
{
    private final GrpcBeginExFW grpcBeginExRO = new GrpcBeginExFW();
    private final String16FW schemeRO = new String16FW("http");
    private final String16FW authorityRO = new String16FW("localhost:8080");
    private final String16FW serviceRO = new String16FW(Rpc.SERVICE);
    private final String16FW methodRO;
    private final DirectBufferEx responseBeginEx;
    private final DirectBufferEx message;
    private final DirectBufferEx emptyEx = new UnsafeBufferEx(new byte[0]);
    private final Rpc rpc;

    private long streams;
    private long requests;
    private long requestBytes;
    private long responses;
    private long exchanges;

    GrpcStub(
        int grpcTypeId,
        Rpc rpc,
        byte[] message)
    {
        this.rpc = rpc;
        this.message = new UnsafeBufferEx(message);
        this.methodRO = new String16FW(rpc.method);
        this.responseBeginEx = new UnsafeBufferEx(GrpcFunctions.beginEx()
            .typeId(grpcTypeId)
            .metadata("custom", "value")
            .metadataBase64("customProperty", "dGVzdA==")
            .build());
    }

    @Override
    Stream supplyStream()
    {
        return new GrpcStream();
    }

    long streams()
    {
        return streams;
    }

    long requests()
    {
        return requests;
    }

    long requestBytes()
    {
        return requestBytes;
    }

    long responses()
    {
        return responses;
    }

    long exchanges()
    {
        return exchanges;
    }

    private final class GrpcStream extends Stream
    {
        private int due;

        @Override
        boolean onBegin(
            BeginFW begin)
        {
            final GrpcBeginExFW beginEx = begin.extension().get(grpcBeginExRO::tryWrap);
            final boolean accepted = beginEx != null &&
                schemeRO.equals(beginEx.scheme()) &&
                authorityRO.equals(beginEx.authority()) &&
                serviceRO.equals(beginEx.service()) &&
                methodRO.equals(beginEx.method());

            if (accepted)
            {
                streams++;
                due = 0;
            }

            return accepted;
        }

        @Override
        void onData(
            DataFW data)
        {
            final OctetsFW payload = data.payload();

            requests++;
            requestBytes += payload != null ? payload.sizeof() : 0;

            if (rpc.echo)
            {
                due++;
                doReply();
            }
        }

        @Override
        void onEnd()
        {
            if (!rpc.echo)
            {
                due = rpc.responses;
            }

            doReply();
        }

        @Override
        void onReplyWindow()
        {
            doReply();
        }

        private void doReply()
        {
            final boolean requested = StreamState.initialClosed(state);

            if (!StreamState.replyOpening(state) && (due > 0 || requested))
            {
                doReplyBegin(responseBeginEx);
            }

            final int reserved = message.capacity() + replyPad;
            while (StreamState.replyOpening(state) && due > 0 && replyCredit(reserved))
            {
                doReplyData(message, emptyEx, reserved);
                due--;
                responses++;
            }

            if (StreamState.replyOpening(state) && !StreamState.replyClosed(state) && requested && due == 0)
            {
                exchanges++;
                doReplyEnd();
            }
        }
    }
}
