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
package io.aklivity.zilla.runtime.binding.mqtt.internal.stream;

import static io.aklivity.zilla.runtime.engine.buffer.BufferPool.NO_SLOT;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.is;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;

public class MqttHeldFramesTest
{
    private static final int EXTENSION_LENGTH = 4;
    private static final int PAYLOAD_LENGTH = 20;
    private static final int FRAME_LENGTH = MqttHeldFrames.HEADER_LENGTH + EXTENSION_LENGTH + PAYLOAD_LENGTH;

    private final List<Long> drained = new ArrayList<>();

    @Test
    public void shouldHoldFramesUntilDrained()
    {
        final MqttHeldFrames held = new MqttHeldFrames(new TestBufferPool(3 * FRAME_LENGTH));

        assertThat(held.add(1L, 1L, 0, 1L, extension(), 0, EXTENSION_LENGTH, payload(), 0, PAYLOAD_LENGTH), is(true));
        assertThat(held.add(1L, 2L, 0, 2L, extension(), 0, EXTENSION_LENGTH, payload(), 0, PAYLOAD_LENGTH), is(true));

        held.drain(this::acceptAll);

        assertThat(drained, contains(1L, 2L));
        assertThat(held.isEmpty(), is(true));
    }

    @Test
    public void shouldAddFrameThatFitsWhatIsStillHeldAfterPartialDrain()
    {
        final MqttHeldFrames held = new MqttHeldFrames(new TestBufferPool(3 * FRAME_LENGTH));
        addFrames(held, 1L, 3L);

        held.drain(acceptFirst(2));
        final boolean added = held.add(1L, 4L, 0, 4L, extension(), 0, EXTENSION_LENGTH, payload(), 0, PAYLOAD_LENGTH);

        assertThat(added, is(true));
        drained.clear();
        held.drain(this::acceptAll);
        assertThat(drained, contains(3L, 4L));
        assertThat(held.isEmpty(), is(true));
    }

    @Test
    public void shouldAddFramesAfterSeveralPartialDrainsInARow()
    {
        final MqttHeldFrames held = new MqttHeldFrames(new TestBufferPool(3 * FRAME_LENGTH));
        addFrames(held, 1L, 3L);

        held.drain(acceptFirst(1));
        assertThat(held.add(1L, 4L, 0, 4L, extension(), 0, EXTENSION_LENGTH, payload(), 0, PAYLOAD_LENGTH), is(true));
        held.drain(acceptFirst(1));
        assertThat(held.add(1L, 5L, 0, 5L, extension(), 0, EXTENSION_LENGTH, payload(), 0, PAYLOAD_LENGTH), is(true));
        held.drain(acceptFirst(1));
        assertThat(held.add(1L, 6L, 0, 6L, extension(), 0, EXTENSION_LENGTH, payload(), 0, PAYLOAD_LENGTH), is(true));

        drained.clear();
        held.drain(this::acceptAll);
        assertThat(drained, contains(4L, 5L, 6L));
        assertThat(held.isEmpty(), is(true));
    }

    @Test
    public void shouldRefuseFrameOnlyWhenHeldFramesFillTheSlot()
    {
        final MqttHeldFrames held = new MqttHeldFrames(new TestBufferPool(3 * FRAME_LENGTH));
        addFrames(held, 1L, 3L);

        assertThat(held.add(1L, 4L, 0, 4L, extension(), 0, EXTENSION_LENGTH, payload(), 0, PAYLOAD_LENGTH), is(false));

        held.drain(acceptFirst(1));

        assertThat(held.add(1L, 4L, 0, 4L, extension(), 0, EXTENSION_LENGTH, payload(), 0, PAYLOAD_LENGTH), is(true));
        assertThat(held.add(1L, 5L, 0, 5L, extension(), 0, EXTENSION_LENGTH, payload(), 0, PAYLOAD_LENGTH), is(false));
    }

    @Test
    public void shouldKeepFramesInOrderWhenDrainStopsAtAFrame()
    {
        final MqttHeldFrames held = new MqttHeldFrames(new TestBufferPool(3 * FRAME_LENGTH));
        addFrames(held, 1L, 3L);

        held.drain(acceptFirst(1));
        held.drain(acceptFirst(1));
        held.drain(this::acceptAll);

        assertThat(drained, contains(1L, 2L, 3L));
    }

    private void addFrames(
        MqttHeldFrames held,
        long from,
        long to)
    {
        for (long traceId = from; traceId <= to; traceId++)
        {
            assertThat(held.add(1L, traceId, 0, traceId, extension(), 0, EXTENSION_LENGTH, payload(), 0, PAYLOAD_LENGTH),
                is(true));
        }
    }

    private MqttHeldFrames.FrameProcessor acceptFirst(
        int count)
    {
        final int[] remaining = {count};
        return (traceId, flags, endSeq, extensionBuffer, extensionOffset, extensionLength,
            payloadBuffer, payloadOffset, payloadLength) ->
        {
            final boolean accepted = remaining[0] > 0;
            if (accepted)
            {
                remaining[0]--;
                drained.add(traceId);
            }
            return accepted;
        };
    }

    private boolean acceptAll(
        long traceId,
        int flags,
        long endSeq,
        DirectBufferEx extensionBuffer,
        int extensionOffset,
        int extensionLength,
        DirectBufferEx payloadBuffer,
        int payloadOffset,
        int payloadLength)
    {
        drained.add(traceId);
        return true;
    }

    private static DirectBufferEx extension()
    {
        return new UnsafeBufferEx(new byte[EXTENSION_LENGTH]);
    }

    private static DirectBufferEx payload()
    {
        return new UnsafeBufferEx(new byte[PAYLOAD_LENGTH]);
    }

    private static final class TestBufferPool implements BufferPool
    {
        private final int capacity;
        private final MutableDirectBufferEx buffer;
        private boolean acquired;

        private TestBufferPool(
            int capacity)
        {
            this.capacity = capacity;
            this.buffer = new UnsafeBufferEx(new byte[capacity]);
        }

        @Override
        public int slotCapacity()
        {
            return capacity;
        }

        @Override
        public int acquire(
            long streamId)
        {
            final int slot = acquired ? NO_SLOT : 0;
            acquired = true;
            return slot;
        }

        @Override
        public int reacquire(
            long streamId,
            int slot,
            int minCapacity)
        {
            return slot == NO_SLOT
                ? minCapacity <= slotCapacity() ? acquire(streamId) : NO_SLOT
                : minCapacity <= slotCapacity() ? slot : NO_SLOT;
        }

        @Override
        public int capacity(
            int slot)
        {
            return capacity;
        }

        @Override
        public MutableDirectBufferEx buffer(
            int slot)
        {
            return buffer;
        }

        @Override
        public ByteBuffer byteBuffer(
            int slot)
        {
            return null;
        }

        @Override
        public MutableDirectBufferEx buffer(
            int slot,
            int offset)
        {
            return buffer;
        }

        @Override
        public void release(
            int slot)
        {
            acquired = false;
        }

        @Override
        public BufferPool duplicate()
        {
            return this;
        }

        @Override
        public int acquiredSlots()
        {
            return acquired ? 1 : 0;
        }
    }
}
