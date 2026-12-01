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
package io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior;

import static io.aklivity.zilla.runtime.engine.internal.stream.BudgetId.budgetMask;
import static io.aklivity.zilla.runtime.engine.internal.stream.BudgetId.ownerIndex;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.ZillaExtensionKind.BEGIN;
import static io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.ZillaTransmission.SIMPLEX;
import static org.jboss.netty.channel.Channels.fireChannelBound;
import static org.jboss.netty.channel.Channels.fireChannelConnected;
import static org.jboss.netty.channel.Channels.future;

import java.nio.file.Path;
import java.util.function.IntFunction;
import java.util.function.LongFunction;

import org.agrona.LangUtil;
import org.jboss.netty.channel.ChannelException;
import org.jboss.netty.channel.ChannelFactory;
import org.jboss.netty.channel.ChannelFuture;
import org.jboss.netty.channel.ChannelPipeline;
import org.jboss.netty.channel.ChannelPipelineFactory;

import io.aklivity.k3po.runtime.driver.internal.behavior.handler.RejectedHandler;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.concurrent.MessageHandlerEx;
import io.aklivity.zilla.runtime.common.agrona.concurrent.RingBufferEx;
import io.aklivity.zilla.runtime.engine.internal.budget.DefaultBudgetCreditor;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.behavior.layout.StreamsLayout;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.OctetsFW;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.stream.AbortFW;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.stream.BeginFW;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.stream.DataFW;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.stream.FlushFW;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.types.stream.FrameFW;
import io.aklivity.zilla.runtime.engine.test.internal.k3po.ext.util.function.LongObjectBiConsumer;
import io.aklivity.zilla.runtime.engine.util.function.LongLongFunction;

final class ZillaPartition implements AutoCloseable
{
    private final FrameFW frameRO = new FrameFW();
    private final BeginFW beginRO = new BeginFW();
    private final FlushFW flushRO = new FlushFW();
    private final AbortFW abortRO = new AbortFW();
    private final DataFW dataRO = new DataFW();

    private final Path streamsPath;
    private final int scopeIndex;
    private final StreamsLayout layout;
    private final RingBufferEx streamsBuffer;
    private final LongLongFunction<ZillaServerChannel> lookupServer;
    private final LongFunction<MessageHandlerEx> lookupStream;
    private final LongFunction<MessageHandlerEx> lookupThrottle;
    private final MessageHandlerEx streamHandler;
    private final LongObjectBiConsumer<MessageHandlerEx> registerStream;
    private final ZillaStreamFactory streamFactory;
    private final LongFunction<ZillaCorrelation> correlateEstablished;
    private final LongFunction<ZillaTarget> supplySender;
    private final IntFunction<ZillaTarget> supplyTarget;

    ZillaPartition(
        Path streamsPath,
        int scopeIndex,
        StreamsLayout layout,
        LongLongFunction<ZillaServerChannel> lookupServer,
        LongFunction<MessageHandlerEx> lookupStream,
        LongObjectBiConsumer<MessageHandlerEx> registerStream,
        LongFunction<MessageHandlerEx> lookupThrottle,
        ZillaStreamFactory streamFactory,
        LongFunction<ZillaCorrelation> correlateEstablished,
        LongFunction<ZillaTarget> supplySender,
        IntFunction<ZillaTarget> supplyTarget)
    {
        this.streamsPath = streamsPath;
        this.scopeIndex = scopeIndex;
        this.layout = layout;
        this.streamsBuffer = layout.streamsBuffer();

        this.lookupServer = lookupServer;
        this.lookupStream = lookupStream;
        this.lookupThrottle = lookupThrottle;
        this.registerStream = registerStream;
        this.streamHandler = this::handleStream;
        this.streamFactory = streamFactory;
        this.correlateEstablished = correlateEstablished;
        this.supplySender = supplySender;
        this.supplyTarget = supplyTarget;
    }

    public int process()
    {
        return streamsBuffer.readEx(streamHandler);
    }

    @Override
    public void close()
    {
        layout.close();
    }

    @Override
    public String toString()
    {
        return String.format("%s [%s]", getClass().getSimpleName(), streamsPath);
    }

    void doSystemWindow(
        ZillaChannel channel,
        long traceId)
    {
        final int pendingSharedBudget = channel.pendingSharedBudget();

        if (pendingSharedBudget != 0)
        {
            final long budgetId = channel.creditorId();
            assert budgetId != 0L;

            final int ownerIndex = ownerIndex(budgetId);
            final ZillaTarget target = supplyTarget.apply(ownerIndex);

            target.doSystemWindow(traceId, budgetId, pendingSharedBudget);
        }
    }

    int scopeIndex()
    {
        return scopeIndex;
    }

    private void handleStream(
        int msgTypeId,
        MutableDirectBufferEx buffer,
        int index,
        int length)
    {
        final FrameFW frame = frameRO.wrap(buffer, index, index + length);
        final long streamId = frame.streamId();

        if ((msgTypeId & 0x4000_0000) != 0)
        {
            final MessageHandlerEx handler = lookupThrottle.apply(streamId);

            if (handler != null)
            {
                handler.onMessage(msgTypeId, buffer, index, length);
            }
        }
        else
        {
            final MessageHandlerEx handler = lookupStream.apply(streamId);

            if (handler != null)
            {
                handler.onMessage(msgTypeId, buffer, index, length);
            }
            else
            {
                handleUnrecognized(msgTypeId, buffer, index, length);
            }
        }
    }

    private void handleUnrecognized(
        int msgTypeId,
        MutableDirectBufferEx buffer,
        int index,
        int length)
    {
        switch (msgTypeId)
        {
        case BeginFW.TYPE_ID:
            final BeginFW begin = beginRO.wrap(buffer, index, index + length);
            handleBegin(begin, buffer);
            break;
        case DataFW.TYPE_ID:
            final DataFW data = dataRO.wrap(buffer, index, index + length);
            final long traceId = data.traceId();
            final long budgetId = data.budgetId();
            if (budgetId != 0L)
            {
                final int reserved = data.reserved();
                final int ownerIndex = ownerIndex(budgetId);
                final ZillaTarget target = supplyTarget.apply(ownerIndex);

                target.doSystemWindow(traceId, budgetId, reserved);
            }
            break;
        case FlushFW.TYPE_ID:
            final FlushFW flush = flushRO.wrap(buffer, index, index + length);
            handleFlush(flush, buffer);
            break;
        case AbortFW.TYPE_ID:
            final AbortFW abort = abortRO.wrap(buffer, index, index + length);
            handleAbort(abort, buffer);
            break;
        }
    }

    private void handleBegin(
        BeginFW begin,
        MutableDirectBufferEx buffer)
    {
        final long originId = begin.originId();
        final long routedId = begin.routedId();
        final long streamId = begin.streamId();
        final long sequence = begin.sequence();
        final long acknowledge = begin.acknowledge();
        final long traceId = begin.traceId();
        final long authorization = begin.authorization();
        final int maximum = begin.maximum();

        if ((streamId & 0x0000_0000_0000_0001L) != 0L)
        {
            final ZillaServerChannel server = lookupServer.apply(routedId, authorization);
            if (server != null)
            {
                handleBeginInitial(begin, server, buffer);
            }
            else
            {
                final ZillaTarget sender = supplySender.apply(streamId);
                sender.doReset(originId, routedId, streamId, sequence, acknowledge, traceId, maximum);
            }
        }
        else
        {
            handleBeginReply(begin, buffer);
        }
    }

    private void handleBeginInitial(
        final BeginFW begin,
        final ZillaServerChannel server,
        final MutableDirectBufferEx buffer)
    {
        final long originId = begin.originId();
        final long routedId = begin.routedId();
        final long initialId = begin.streamId();
        final long sequence = begin.sequence();
        final long acknowledge = begin.acknowledge();
        final long traceId = begin.traceId();
        final int maximum = begin.maximum();
        final long replyId = initialId & 0xffff_ffff_ffff_fffeL;

        final ZillaChildChannel childChannel = doAccept(server, originId, routedId, initialId, replyId);
        final ZillaTarget sender = supplySender.apply(initialId);
        final ChannelPipeline pipeline = childChannel.getPipeline();

        if (pipeline.get(RejectedHandler.class) != null)
        {
            final OctetsFW beginExt = begin.extension();
            int beginExtBytes = beginExt.sizeof();
            if (beginExtBytes != 0)
            {
                final DirectBufferEx extBuffer = beginExt.buffer();
                final int offset = beginExt.offset();

                // TODO: avoid allocation
                final byte[] beginExtCopy = new byte[beginExtBytes];
                extBuffer.getBytes(offset, beginExtCopy);

                childChannel.readExtBuffer(BEGIN, false).writeBytes(beginExtCopy);
            }

            childChannel.stateOpeningRead();
            childChannel.setWriteClosed();

            fireChannelBound(childChannel, childChannel.getLocalAddress());

            sender.doReset(childChannel, originId, routedId, initialId, sequence, acknowledge, traceId, maximum);

            childChannel.setReadClosed();
        }
        else
        {
            final ChannelFuture beginFuture = future(childChannel);
            final ChannelFuture windowFuture = future(childChannel);

            childChannel.beginInputFuture().addListener(future ->
            {
                fireChannelBound(childChannel, childChannel.getLocalAddress());
                if (future.isSuccess())
                {
                    ZillaChannelConfig childConfig = childChannel.getConfig();
                    switch (childConfig.getTransmission())
                    {
                    case DUPLEX:
                        sender.doBeginReply(childChannel);
                        break;
                    default:
                        windowFuture.setSuccess();
                        break;
                    }
                }
            });

            final MessageHandlerEx newStream = streamFactory.newStream(childChannel, sender, beginFuture);
            registerStream.accept(initialId, newStream);
            newStream.onMessage(begin.typeId(), buffer, begin.offset(), begin.sizeof());

            ChannelFuture handshakeFuture = beginFuture;

            sender.doPrepareReply(childChannel, windowFuture, handshakeFuture);

            windowFuture.addListener(future ->
            {
                if (future.isSuccess())
                {
                    fireChannelConnected(childChannel, childChannel.getRemoteAddress());
                }
            });
        }
    }

    private void handleBeginReply(
        final BeginFW begin,
        final MutableDirectBufferEx buffer)
    {
        final long originId = begin.originId();
        final long routedId = begin.routedId();
        final long replyId = begin.streamId();
        final long sequence = begin.sequence();
        final long acknowledge = begin.acknowledge();
        final long traceId = begin.traceId();
        final int maximum = begin.maximum();
        final ZillaCorrelation correlation = correlateEstablished.apply(replyId);
        final ZillaTarget sender = supplySender.apply(replyId);

        if (correlation != null)
        {
            final ChannelFuture beginFuture = correlation.correlatedFuture();
            final ZillaClientChannel clientChannel = (ZillaClientChannel) beginFuture.getChannel();

            final MessageHandlerEx newStream = streamFactory.newStream(clientChannel, sender, beginFuture);
            registerStream.accept(replyId, newStream);

            newStream.onMessage(begin.typeId(), buffer, begin.offset(), begin.sizeof());
        }
        else
        {
            sender.doReset(originId, routedId, replyId, sequence, acknowledge, traceId, maximum);
        }
    }

    private void handleFlush(
        FlushFW flush,
        MutableDirectBufferEx buffer)
    {
        final long streamId = flush.streamId();

        if ((streamId & 0x0000_0000_0000_0001L) == 0L)
        {
            handleFlushReply(flush, buffer);
        }
    }

    private void handleAbort(
        AbortFW abort,
        MutableDirectBufferEx buffer)
    {
        final long streamId = abort.streamId();

        if ((streamId & 0x0000_0000_0000_0001L) == 0L)
        {
            handleAbortReply(abort, buffer);
        }
    }

    private void handleAbortReply(
        final AbortFW abort,
        final MutableDirectBufferEx buffer)
    {
        final long replyId = abort.streamId();
        final ZillaCorrelation correlation = correlateEstablished.apply(replyId);
        final ZillaTarget sender = supplySender.apply(replyId);

        if (correlation != null)
        {
            final ChannelFuture beginFuture = correlation.correlatedFuture();
            final ZillaClientChannel clientChannel = (ZillaClientChannel) beginFuture.getChannel();

            final MessageHandlerEx newStream = streamFactory.newStream(clientChannel, sender, beginFuture);
            registerStream.accept(replyId, newStream);

            newStream.onMessage(abort.typeId(), buffer, abort.offset(), abort.sizeof());
        }
    }

    private void handleFlushReply(
        final FlushFW flush,
        final MutableDirectBufferEx buffer)
    {
        final long originId = flush.originId();
        final long routedId = flush.routedId();
        final long replyId = flush.streamId();
        final long sequence = flush.sequence();
        final long acknowledge = flush.acknowledge();
        final long traceId = flush.traceId();
        final int maximum = flush.maximum();
        final ZillaCorrelation correlation = correlateEstablished.apply(replyId);
        final ZillaTarget sender = supplySender.apply(replyId);

        if (correlation != null)
        {
            final ChannelFuture beginFuture = correlation.correlatedFuture();
            final ZillaClientChannel clientChannel = (ZillaClientChannel) beginFuture.getChannel();

            final MessageHandlerEx newStream = streamFactory.newStream(clientChannel, sender, beginFuture);
            registerStream.accept(replyId, newStream);

            newStream.onMessage(flush.typeId(), buffer, flush.offset(), flush.sizeof());
        }
        else
        {
            sender.doReset(originId, routedId, replyId, sequence, acknowledge, traceId, maximum);
        }
    }

    private ZillaChildChannel doAccept(
        ZillaServerChannel server,
        long originId,
        long routedId,
        long initialId,
        long replyId)
    {
        try
        {
            ZillaServerChannelConfig serverConfig = server.getConfig();
            ChannelPipelineFactory pipelineFactory = serverConfig.getPipelineFactory();
            ChannelPipeline pipeline = pipelineFactory.getPipeline();

            final ZillaChannelAddress serverAddress = server.getLocalAddress();
            ZillaChannelAddress remoteAddress = serverAddress.newEphemeralAddress();

            // fire child serverChannel opened
            ChannelFactory channelFactory = server.getFactory();
            ZillaChildChannelSink childSink = new ZillaChildChannelSink();
            ZillaChildChannel childChannel =
                    new ZillaChildChannel(server, channelFactory, pipeline, childSink, initialId, replyId);

            ZillaChannelConfig childConfig = childChannel.getConfig();
            childConfig.setBufferFactory(serverConfig.getBufferFactory());
            childConfig.setTransmission(serverConfig.getTransmission());
            childConfig.setThrottle(serverConfig.getThrottle());
            childConfig.setWindow(serverConfig.getWindow());
            childConfig.setBudgetId(serverConfig.getBudgetId());
            childConfig.setSharedWindow(serverConfig.getSharedWindow());
            childConfig.setCircuitId(serverConfig.getCircuitId());
            childConfig.setAffinity(serverConfig.getAffinity());
            childConfig.setPadding(serverConfig.getPadding());
            childConfig.setAlignment(serverConfig.getAlignment());
            childConfig.setCapabilities(serverConfig.getCapabilities());
            childConfig.setTimestamps(serverConfig.hasTimestamps());

            if (childConfig.getTransmission() == SIMPLEX)
            {
                childChannel.setWriteClosed();
            }

            childChannel.originId(originId);
            childChannel.routedId(routedId);
            childChannel.setLocalAddress(serverAddress);
            childChannel.setRemoteAddress(remoteAddress);

            final long budgetId = childConfig.getBudgetId();
            if (budgetId != 0L)
            {
                final long creditorId = budgetId | budgetMask(scopeIndex);

                DefaultBudgetCreditor creditor = server.engine.supplyCreditor(childChannel);
                childChannel.setCreditor(creditor, creditorId);

                final int sharedWindow = childConfig.getSharedWindow();
                if (sharedWindow != 0)
                {
                    if (!server.hasSharedCreditor())
                    {
                        final long creditorIndex = creditor.acquire(creditorId);
                        if (creditorIndex == -1L)
                        {
                            throw new ChannelException("Unable to acquire creditor");
                        }

                        server.setSharedCreditor(creditor, creditorIndex);
                        creditor.credit(0L, creditorIndex, sharedWindow);
                    }

                    childChannel.sharedBudget();
                }
            }

            return childChannel;
        }
        catch (Exception ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }

        // unreachable
        return null;
    }
}
