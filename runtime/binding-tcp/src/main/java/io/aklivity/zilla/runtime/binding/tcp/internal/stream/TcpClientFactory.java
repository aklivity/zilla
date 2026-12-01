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
package io.aklivity.zilla.runtime.binding.tcp.internal.stream;

import static io.aklivity.zilla.runtime.binding.tcp.internal.TcpBinding.WRITE_SPIN_COUNT;
import static io.aklivity.zilla.runtime.binding.tcp.internal.util.IpUtil.proxyAddress;
import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static java.net.StandardSocketOptions.SO_KEEPALIVE;
import static java.net.StandardSocketOptions.TCP_NODELAY;
import static java.nio.ByteOrder.nativeOrder;
import static java.nio.channels.SelectionKey.OP_CONNECT;
import static java.nio.channels.SelectionKey.OP_READ;
import static java.nio.channels.SelectionKey.OP_WRITE;
import static org.agrona.LangUtil.rethrowUnchecked;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.channels.SelectableChannel;
import java.nio.channels.SocketChannel;
import java.nio.channels.UnresolvedAddressException;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.LongUnaryOperator;
import java.util.function.ToIntFunction;

import org.agrona.CloseHelper;
import org.agrona.collections.Long2ObjectHashMap;

import io.aklivity.zilla.config.binding.tcp.TcpOptionsConfig;
import io.aklivity.zilla.config.engine.BindingConfig;
import io.aklivity.zilla.runtime.binding.tcp.internal.TcpConfiguration;
import io.aklivity.zilla.runtime.binding.tcp.internal.TcpEventContext;
import io.aklivity.zilla.runtime.binding.tcp.internal.TcpUsageTracker;
import io.aklivity.zilla.runtime.binding.tcp.internal.config.TcpBindingConfig;
import io.aklivity.zilla.runtime.binding.tcp.internal.types.Flyweight;
import io.aklivity.zilla.runtime.binding.tcp.internal.types.OctetsFW;
import io.aklivity.zilla.runtime.binding.tcp.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.binding.tcp.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.binding.tcp.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.binding.tcp.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.binding.tcp.internal.types.stream.ExtensionFW;
import io.aklivity.zilla.runtime.binding.tcp.internal.types.stream.ProxyBeginExFW;
import io.aklivity.zilla.runtime.binding.tcp.internal.types.stream.ResetFW;
import io.aklivity.zilla.runtime.binding.tcp.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.poller.PollerKey;
import jdk.net.ExtendedSocketOptions;

public class TcpClientFactory implements TcpStreamFactory
{
    private final BeginFW beginRO = new BeginFW();
    private final DataFW dataRO = new DataFW();
    private final EndFW endRO = new EndFW();
    private final AbortFW abortRO = new AbortFW();

    private final ResetFW resetRO = new ResetFW();
    private final WindowFW windowRO = new WindowFW();

    private final BeginFW.Builder beginRW = new BeginFW.Builder();
    private final DataFW.Builder dataRW = new DataFW.Builder();
    private final EndFW.Builder endRW = new EndFW.Builder();
    private final AbortFW.Builder abortRW = new AbortFW.Builder();

    private final ResetFW.Builder resetRW = new ResetFW.Builder();
    private final WindowFW.Builder windowRW = new WindowFW.Builder();

    private final ExtensionFW extensionRO = new ExtensionFW();
    private final ProxyBeginExFW beginExRO = new ProxyBeginExFW();
    private final ProxyBeginExFW.Builder beginExRW = new ProxyBeginExFW.Builder();

    private final BufferPool bufferPool;
    private final ByteBuffer readByteBuffer;
    private final MutableDirectBufferEx readBuffer;
    private final MutableDirectBufferEx writeBuffer;
    private final TcpUsageTracker usage;
    private final ByteBuffer writeByteBuffer;
    private final LongUnaryOperator supplyReplyId;
    private final LongSupplier supplyTraceId;
    private final Function<SelectableChannel, PollerKey>  supplyPollerKey;
    private final Function<String, InetAddress[]> resolveHost;
    private final int proxyTypeId;
    private final ToIntFunction<PollerKey> netConnect = this::handleNetConnect;
    private final ToIntFunction<PollerKey> netReadable = this::handleNetReadable;
    private final ToIntFunction<PollerKey> netWritable = this::handleNetWritable;
    private final int windowThreshold;
    private final boolean keepalive;
    private final int keepaliveIdle;
    private final int keepaliveInterval;
    private final int keepaliveCount;
    private final int initialMax;
    private final Long2ObjectHashMap<TcpBindingConfig> bindingsById;
    private final TcpEventContext event;

    public TcpClientFactory(
        TcpConfiguration config,
        EngineContext context,
        TcpUsageTracker usage)
    {
        this.event = new TcpEventContext(context);
        this.writeBuffer = context.writeBuffer();
        this.usage = usage;
        this.writeByteBuffer = ByteBuffer.allocateDirect(writeBuffer.capacity()).order(nativeOrder());
        this.bufferPool = context.bufferPool();
        this.supplyReplyId = context::supplyReplyId;
        this.supplyTraceId = context::supplyTraceId;
        this.supplyPollerKey = context::supplyPollerKey;
        this.resolveHost  = context::resolveHost;
        this.proxyTypeId = context.supplyTypeId("proxy");

        final int readBufferSize = writeBuffer.capacity() - DataFW.FIELD_OFFSET_PAYLOAD;
        this.readByteBuffer = ByteBuffer.allocateDirect(readBufferSize).order(nativeOrder());
        this.readBuffer = new UnsafeBufferEx(readByteBuffer);

        this.initialMax = bufferPool.slotCapacity();
        this.windowThreshold = (bufferPool.slotCapacity() * config.windowThreshold()) / 100;
        this.keepalive = config.keepalive();
        this.keepaliveIdle = config.keepaliveIdle();
        this.keepaliveInterval = config.keepaliveInterval();
        this.keepaliveCount = config.keepaliveCount();
        this.bindingsById = new Long2ObjectHashMap<>();
    }

    @Override
    public int originTypeId()
    {
        return proxyTypeId;
    }

    @Override
    public int routedTypeId()
    {
        return EXTERNAL_TYPE;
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
        final long traceId = begin.traceId();
        final long originId = begin.originId();
        final long routedId = begin.routedId();
        final long authorization = begin.authorization();
        final ExtensionFW extension = begin.extension().get(extensionRO::tryWrap);
        final ProxyBeginExFW beginEx = extension != null && extension.typeId() == proxyTypeId
                ? begin.extension().get(beginExRO::tryWrap)
                : null;

        InetSocketAddress route = null;

        TcpBindingConfig binding = bindingsById.get(routedId);
        if (binding != null)
        {
            route = binding.resolve(traceId, authorization, beginEx);
        }

        MessageConsumer newStream = null;

        if (route != null && usage.available() > 0)
        {
            final long initialId = begin.streamId();

            final SocketChannel channel = newSocketChannel(binding.options);

            final TcpClient client = new TcpClient(application, originId, routedId, initialId, channel, route);
            newStream = client::onAppMessage;
        }

        return newStream;
    }

    @Override
    public void attach(
        BindingConfig binding)
    {
        TcpBindingConfig tcpBinding = new TcpBindingConfig(binding, resolveHost, event);
        bindingsById.put(tcpBinding.id, tcpBinding);
    }

    @Override
    public void detach(
        long bindingId)
    {
        bindingsById.remove(bindingId);
    }

    private SocketChannel newSocketChannel(
        TcpOptionsConfig options)
    {
        try
        {
            final SocketChannel channel = SocketChannel.open();
            channel.configureBlocking(false);
            channel.setOption(TCP_NODELAY, true);

            if (options != null && options.keepalive || keepalive)
            {
                channel.setOption(SO_KEEPALIVE, true);

                if (keepaliveIdle > 0)
                {
                    channel.setOption(ExtendedSocketOptions.TCP_KEEPIDLE, keepaliveIdle);
                }

                if (keepaliveInterval > 0)
                {
                    channel.setOption(ExtendedSocketOptions.TCP_KEEPINTERVAL, keepaliveInterval);
                }

                if (keepaliveCount > 0)
                {
                    channel.setOption(ExtendedSocketOptions.TCP_KEEPCOUNT, keepaliveCount);
                }
            }

            return channel;
        }
        catch (IOException ex)
        {
            rethrowUnchecked(ex);
        }

        // unreachable
        return null;
    }

    private void closeNet(
        SocketChannel network)
    {
        CloseHelper.quietClose(network);

        usage.released();
    }

    private int handleNetConnect(
        PollerKey key)
    {
        return ((TcpClient) key.attachment()).onNetConnect(key);
    }

    private int handleNetReadable(
        PollerKey key)
    {
        return ((TcpClient) key.attachment()).onNetReadable(key);
    }

    private int handleNetWritable(
        PollerKey key)
    {
        return ((TcpClient) key.attachment()).onNetWritable(key);
    }

    private final class TcpClient
    {
        private final MessageConsumer app;
        private final long originId;
        private final long routedId;
        private final long initialId;
        private final long replyId;
        private final SocketChannel net;
        private final InetSocketAddress remoteAddress;

        private PollerKey networkKey;

        private long replySeq;
        private long replyAck;
        private long replyBudgetId;
        private int replyMax;
        private int replyPad;

        private long initialSeq;
        private long initialAck;

        private int state;
        private int writeSlot = NO_SLOT;
        private int writeSlotOffset;
        private int bytesFlushed;

        private TcpClient(
            MessageConsumer app,
            long originId,
            long routedId,
            long initialId,
            SocketChannel net,
            InetSocketAddress remoteAddress)
        {
            this.app = app;
            this.originId = originId;
            this.routedId = routedId;
            this.initialId = initialId;
            this.replyId = supplyReplyId.applyAsLong(initialId);
            this.net = net;
            this.remoteAddress = remoteAddress;
        }

        private void doNetConnect()
        {
            try
            {
                networkKey = supplyPollerKey.apply(net);
                networkKey.attach(this);

                if (net.connect(remoteAddress))
                {
                    onNetConnected();
                }
                else
                {
                    networkKey.handler(OP_CONNECT, netConnect);
                    networkKey.register(OP_CONNECT);
                }
            }
            catch (UnresolvedAddressException | IOException ex)
            {
                onNetRejected();
            }
        }

        private int onNetConnect(
            PollerKey key)
        {
            try
            {
                if (net.finishConnect())
                {
                    key.clear(OP_CONNECT);
                    onNetConnected();
                }
            }
            catch (IOException ex)
            {
                onNetRejected();
            }

            return 1;
        }

        private void onNetConnected()
        {
            final long traceId = supplyTraceId.getAsLong();

            state = StreamState.openInitial(state);

            try
            {
                networkKey.handler(OP_READ, netReadable);
                networkKey.handler(OP_WRITE, netWritable);

                final InetSocketAddress localAddress = (InetSocketAddress) net.getLocalAddress();
                final InetSocketAddress remoteAddress = (InetSocketAddress) net.getRemoteAddress();

                doAppBegin(traceId, localAddress, remoteAddress);
                doAppWindow(traceId);
            }
            catch (IOException ex)
            {
                cleanup(traceId);
            }
        }

        private void onNetRejected()
        {
            final long traceId = supplyTraceId.getAsLong();

            cleanup(traceId);
        }

        private int onNetReadable(
            PollerKey key)
        {
            assert replyMax > replyPad;
            assert replySeq >= replyAck;

            final int replyNoAck = (int)(replySeq - replyAck);
            final int replyBudget = Math.max(replyMax - replyPad - replyNoAck, 0);
            final int limit = Math.min(replyBudget, readBuffer.capacity());

            ((Buffer) readByteBuffer).position(0);
            ((Buffer) readByteBuffer).limit(limit);

            read:
            try
            {
                if (!StreamState.initialOpened(state) || !StreamState.replyOpened(state))
                {
                    break read;
                }

                final int bytesRead = net.read(readByteBuffer);

                if (bytesRead == -1)
                {
                    key.clear(OP_READ);
                    CloseHelper.close(net::shutdownInput);

                    doAppEnd(supplyTraceId.getAsLong());

                    if (StreamState.initialClosed(state))
                    {
                        closeNet(net);
                    }
                }
                else if (bytesRead != 0)
                {
                    doAppData(readBuffer, 0, bytesRead);
                }
            }
            catch (IOException ex)
            {
                cleanup(supplyTraceId.getAsLong());
            }

            return 1;
        }

        private int onNetWritable(
            PollerKey key)
        {
            if (writeSlot == NO_SLOT)
            {
                assert key == networkKey;
                return 0;
            }
            else
            {
                assert writeSlot != NO_SLOT;

                long traceId = supplyTraceId.getAsLong();
                DirectBufferEx buffer = bufferPool.buffer(writeSlot);
                ByteBuffer byteBuffer = bufferPool.byteBuffer(writeSlot);
                byteBuffer.limit(byteBuffer.position() + writeSlotOffset);

                return doNetWrite(buffer, 0, writeSlotOffset, byteBuffer, traceId);
            }
        }

        private int doNetWrite(
            DirectBufferEx buffer,
            int offset,
            int length,
            ByteBuffer byteBuffer,
            long traceId)
        {
            int bytesWritten = 0;

            try
            {
                for (int i = WRITE_SPIN_COUNT; bytesWritten == 0 && i > 0; i--)
                {
                    bytesWritten = net.write(byteBuffer);
                }

                bytesFlushed += bytesWritten;

                if (bytesWritten < length)
                {
                    if (writeSlot == NO_SLOT)
                    {
                        writeSlot = bufferPool.acquire(initialId);
                    }

                    if (writeSlot == NO_SLOT)
                    {
                        doAppReset(traceId);
                        cleanup(traceId);
                    }
                    else
                    {
                        final MutableDirectBufferEx slotBuffer = bufferPool.buffer(writeSlot);
                        slotBuffer.putBytes(0, buffer, offset + bytesWritten, length - bytesWritten);
                        writeSlotOffset = length - bytesWritten;

                        networkKey.register(OP_WRITE);
                    }
                }
                else
                {
                    cleanupWriteSlot();
                    networkKey.clear(OP_WRITE);

                    if (StreamState.initialClosing(state))
                    {
                        doNetShutdownOutput(traceId);
                    }
                    else if (bytesFlushed >= windowThreshold)
                    {
                        initialAck += bytesFlushed;
                        doAppWindow(traceId);
                        bytesFlushed = 0;
                    }
                }
            }
            catch (IOException ex)
            {
                cleanup(traceId);
            }

            return bytesWritten;
        }

        private void doNetShutdownOutput(
            long traceId)
        {
            state = StreamState.closeInitial(state);

            cleanupWriteSlot();

            try
            {
                if (net.isConnectionPending())
                {
                    networkKey.clear(OP_CONNECT);
                    closeNet(net);
                    doAppAbort(traceId);
                }
                else
                {
                    networkKey.clear(OP_WRITE);
                    net.shutdownOutput();

                    if (StreamState.replyClosed(state))
                    {
                        closeNet(net);
                    }
                }
            }
            catch (IOException ex)
            {
                cleanup(traceId);
            }
        }

        private void cleanupWriteSlot()
        {
            if (writeSlot != NO_SLOT)
            {
                bufferPool.release(writeSlot);
                writeSlot = NO_SLOT;
                writeSlotOffset = 0;
            }
        }

        private void onAppMessage(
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
            case ResetFW.TYPE_ID:
                final ResetFW reset = resetRO.wrap(buffer, index, index + length);
                onAppReset(reset);
                break;
            case WindowFW.TYPE_ID:
                final WindowFW window = windowRO.wrap(buffer, index, index + length);
                onAppWindow(window);
                break;
            }
        }

        private void onAppBegin(
            BeginFW begin)
        {
            final long sequence = begin.sequence();
            final long acknowledge = begin.acknowledge();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;
            assert acknowledge >= initialAck;

            initialSeq = sequence;
            initialAck = acknowledge;

            assert initialAck <= initialSeq;

            state = StreamState.openingInitial(state);

            doNetConnect();

            usage.claim();
        }

        private void onAppData(
            DataFW data)
        {
            final long sequence = data.sequence();
            final long acknowledge = data.acknowledge();
            final long traceId = data.traceId();
            final int reserved = data.reserved();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence + reserved;

            assert initialAck <= initialSeq;

            if (initialSeq > initialAck + initialMax)
            {
                doAppReset(traceId);
                cleanup(traceId);
            }
            else
            {
                final OctetsFW payload = data.payload();

                DirectBufferEx buffer = payload.buffer();
                int offset = payload.offset();
                int length = payload.sizeof();

                assert reserved == length;
                assert length > 0;

                ByteBuffer byteBuffer;

                if (writeSlot != NO_SLOT)
                {
                    final MutableDirectBufferEx slotBuffer = bufferPool.buffer(writeSlot);
                    slotBuffer.putBytes(writeSlotOffset, buffer, offset, length);
                    writeSlotOffset += length;

                    final ByteBuffer slotByteBuffer = bufferPool.byteBuffer(writeSlot);
                    slotByteBuffer.limit(slotByteBuffer.position() + writeSlotOffset);

                    buffer = slotBuffer;
                    offset = 0;
                    length = writeSlotOffset;
                    byteBuffer = slotByteBuffer;
                }
                else
                {
                    writeByteBuffer.clear();
                    buffer.getBytes(offset, writeByteBuffer, length);
                    writeByteBuffer.flip();
                    byteBuffer = writeByteBuffer;
                }

                doNetWrite(buffer, offset, length, byteBuffer, traceId);
            }
        }

        private void onAppEnd(
            EndFW end)
        {
            final long sequence = end.sequence();
            final long acknowledge = end.acknowledge();
            final long traceId = end.traceId();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence;

            assert initialAck <= initialSeq;

            state = StreamState.closingInitial(state);

            if (writeSlot == NO_SLOT)
            {
                doNetShutdownOutput(traceId);
            }
        }

        private void onAppAbort(
            AbortFW abort)
        {
            final long sequence = abort.sequence();
            final long acknowledge = abort.acknowledge();
            final long traceId = abort.traceId();

            assert acknowledge <= sequence;
            assert sequence >= initialSeq;

            initialSeq = sequence;

            assert initialAck <= initialSeq;

            doNetShutdownOutput(traceId);
        }

        private void onAppReset(
            ResetFW reset)
        {
            final long sequence = reset.sequence();
            final long acknowledge = reset.acknowledge();
            final long traceId = reset.traceId();

            assert acknowledge <= sequence;
            assert acknowledge >= replyAck || reset.originId() == 0L;

            replyAck = acknowledge;

            assert replyAck <= replySeq;

            // TODO: assert !StreamState.replyClosed(state);

            // Note: asyncapi triggers duplicate synthetic reset on engine close during ITs
            if (StreamState.replyClosed(state))
            {
                return;
            }

            state = StreamState.closeReply(state);
            CloseHelper.quietClose(net::shutdownInput);

            cleanup(traceId);
        }

        private void onAppWindow(
            WindowFW window)
        {
            final long sequence = window.sequence();
            final long acknowledge = window.acknowledge();
            final long budgetId = window.budgetId();
            final int maximum = window.maximum();
            final int padding = window.padding();

            assert acknowledge <= sequence;
            assert acknowledge >= replyAck;
            assert maximum >= replyMax;

            replyAck = acknowledge;
            replyMax = maximum;
            replyBudgetId = budgetId;
            replyPad = padding;

            assert replyAck <= replySeq;

            state = StreamState.openReply(state);

            if (replySeq + replyPad < replyAck + replyMax)
            {
                onNetReadable(networkKey);
            }
            else
            {
                networkKey.clear(OP_READ);
            }

            if (replySeq + replyPad < replyAck + replyMax && !StreamState.replyClosed(state))
            {
                networkKey.register(OP_READ);
            }
        }

        private void doAppBegin(
            long traceId,
            InetSocketAddress localAddress,
            InetSocketAddress remoteAddress)
        {
            state = StreamState.openingReply(state);
            doBegin(app, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, localAddress, remoteAddress);
        }

        private void doAppData(
            DirectBufferEx buffer,
            int offset,
            int length)
        {
            final long traceId = supplyTraceId.getAsLong();
            final int reserved = length + replyPad;

            doData(app, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId, replyBudgetId,
                    reserved, buffer, offset, length);

            replySeq += reserved;

            if (replySeq + replyPad >= replyAck + replyMax)
            {
                networkKey.clear(OP_READ);
            }
        }

        private void doAppEnd(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.closeReply(state);
                doEnd(app, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId);
            }
        }

        private void doAppWindow(
            long traceId)
        {
            doWindow(app, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId, 0, 0);
        }

        private void doAppReset(
            long traceId)
        {
            if (StreamState.initialOpening(state) &&
                !StreamState.initialClosing(state))
            {
                state = StreamState.closeInitial(state);
                doReset(app, originId, routedId, initialId, initialSeq, initialAck, state, initialMax, traceId);
            }
        }

        private void doAppAbort(
            long traceId)
        {
            if (!StreamState.replyClosed(state))
            {
                state = StreamState.abortingReply(StreamState.closeReply(state));
                doAbort(app, originId, routedId, replyId, replySeq, replyAck, state, replyMax, traceId);
            }
        }

        private void cleanup(
            long traceId)
        {
            doAppAbort(traceId);
            doAppReset(traceId);

            closeNet(net);

            cleanupWriteSlot();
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
        InetSocketAddress localAddress,
        InetSocketAddress remoteAddress)
    {
        BeginFW begin = beginRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .affinity(streamId)
                .extension(b -> b.set(proxyBeginEx(localAddress, remoteAddress)))
                .build();

        receiver.accept(begin.typeId(), begin.buffer(), begin.offset(), begin.sizeof());
    }

    private void doData(
        MessageConsumer stream,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId,
        long budgetId,
        int reserved,
        DirectBufferEx payload,
        int offset,
        int length)
    {
        DataFW data = dataRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .budgetId(budgetId)
                .reserved(reserved)
                .payload(payload, offset, length)
                .build();

        stream.accept(data.typeId(), data.buffer(), data.offset(), data.sizeof());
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
        long traceId)
    {
        EndFW end = endRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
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
        long traceId)
    {
        AbortFW abort = abortRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .build();

        receiver.accept(abort.typeId(), abort.buffer(), abort.offset(), abort.sizeof());
    }

    private void doReset(
        MessageConsumer receiver,
        long originId,
        long routedId,
        long streamId,
        long sequence,
        long acknowledge,
        int state,
        int maximum,
        long traceId)
    {
        ResetFW reset = resetRW.wrap(writeBuffer, 0, writeBuffer.capacity())
                .originId(originId)
                .routedId(routedId)
                .streamId(streamId)
                .sequence(sequence)
                .acknowledge(acknowledge)
                .state(state)
                .maximum(maximum)
                .traceId(traceId)
                .build();

        receiver.accept(reset.typeId(), reset.buffer(), reset.offset(), reset.sizeof());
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
        int budgetId,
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
                .budgetId(budgetId)
                .padding(padding)
                .build();

        sender.accept(window.typeId(), window.buffer(), window.offset(), window.sizeof());
    }

    private Flyweight.Builder.Visitor proxyBeginEx(
        InetSocketAddress localAddress,
        InetSocketAddress remoteAddress)
    {
        return (buffer, offset, limit) -> beginExRW.wrap(buffer, offset, limit)
                .typeId(proxyTypeId)
                .address(a ->
                {
                    if (localAddress != null || remoteAddress != null)
                    {
                        proxyAddress(a, localAddress, remoteAddress);
                    }
                    else
                    {
                        a.none(n -> {});
                    }
                })
                .build()
                .sizeof();
    }
}
