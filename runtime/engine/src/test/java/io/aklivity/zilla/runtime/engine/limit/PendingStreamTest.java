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
package io.aklivity.zilla.runtime.engine.limit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongConsumer;

import org.junit.Test;
import org.mockito.ArgumentCaptor;

import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.buffer.BufferPool;
import io.aklivity.zilla.runtime.engine.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.engine.internal.types.stream.EndFW;

public class PendingStreamTest
{
    private final MutableDirectBufferEx slot = new UnsafeBufferEx(new byte[64]);
    private final MutableDirectBufferEx frame = new UnsafeBufferEx(new byte[] { 1, 2, 3, 4 });
    private final List<String> received = new ArrayList<>();
    private final BufferPool bufferPool = mock(BufferPool.class);
    private final RouteLimiter limiter = mock(RouteLimiter.class);
    private final RouteAdmission admission = new RouteAdmission();

    @Test
    public void shouldCreateStreamOnceAdmittedAndReplayEnd()
    {
        final ArgumentCaptor<LongConsumer> completion = pend();
        final MessageConsumer stream = (t, b, i, l) -> received.add(t + ":" + l);

        final MessageConsumer pending = hold((b, i, l) -> stream, () -> received.add("rejected"));

        pending.accept(EndFW.TYPE_ID, frame, 0, 4);
        pending.accept(0, frame, 0, 4);
        completion.getValue().accept(1L);
        pending.accept(7, frame, 0, 2);

        assertEquals(List.of(EndFW.TYPE_ID + ":4", "7:2"), received);
        verify(bufferPool).release(0);
    }

    @Test
    public void shouldRejectWhenNotAdmitted()
    {
        final ArgumentCaptor<LongConsumer> completion = pend();

        hold((b, i, l) -> null, () -> received.add("rejected"));
        completion.getValue().accept(RouteLimiter.REFUSED);

        assertEquals(List.of("rejected"), received);
        verify(bufferPool).release(0);
    }

    @Test
    public void shouldCancelWhenAbortedWhileWaiting()
    {
        final ArgumentCaptor<LongConsumer> completion = pend();

        final MessageConsumer pending = hold((b, i, l) -> null, () -> received.add("rejected"));
        pending.accept(AbortFW.TYPE_ID, frame, 0, 4);
        completion.getValue().accept(5L);

        assertEquals(List.of(), received);
        verify(limiter).cancel(5L);
        verify(bufferPool).release(0);
    }

    @Test
    public void shouldNotHoldWithoutSlot()
    {
        when(bufferPool.acquire(1L)).thenReturn(BufferPool.NO_SLOT);

        assertNull(PendingStream.hold(bufferPool, 1L, frame, 0, 4, 0L, 0L, admission, (b, i, l) -> null, () -> {}));
        verify(limiter, never()).cancel(0L);
    }

    private ArgumentCaptor<LongConsumer> pend()
    {
        final ArgumentCaptor<LongConsumer> completion = ArgumentCaptor.forClass(LongConsumer.class);
        when(limiter.admit(0L, 0L)).thenReturn(RouteLimiter.NEEDS_ACQUIRE);
        doNothing().when(limiter).admit(eq(0L), eq(0L),
            completion.capture());
        when(bufferPool.acquire(1L)).thenReturn(0);
        when(bufferPool.buffer(0)).thenReturn(slot);
        admission.admit(9L, limiter, 0L, 0L);
        return completion;
    }

    private MessageConsumer hold(
        PendingStream.Factory factory,
        Runnable reject)
    {
        return PendingStream.hold(bufferPool, 1L, frame, 0, 4, 0L, 0L, admission, factory, reject);
    }
}
