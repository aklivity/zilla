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
package io.aklivity.zilla.runtime.metrics.a2a.internal;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.junit.Test;

import io.aklivity.zilla.config.engine.AttributeConfig;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.A2aTaskState;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBearerError;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aBeginExFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aDataExFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aEndExFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aOutcome;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.A2aResetExFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.AbortFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.BeginFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.DataFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.EndFW;
import io.aklivity.zilla.runtime.metrics.a2a.internal.types.stream.ResetFW;

public class A2aMetricContextTest
{
    private static final long INITIAL_ID = 3L;
    private static final long REPLY_ID = 2L;

    private final A2aMetricGroup group = new A2aMetricGroup(new Configuration());
    private final MutableDirectBufferEx frameBuffer = new UnsafeBufferEx(new byte[1024]);
    private final MutableDirectBufferEx extensionBuffer = new UnsafeBufferEx(new byte[256]);
    private final List<String> labels = new ArrayList<>();
    private final List<Long> recorded = new ArrayList<>();
    private final List<String> recordedLabels = new ArrayList<>();

    private MessageConsumer handler;

    @Test
    public void shouldCountCompletedOperation()
    {
        handler = handler("a2a.messages.send");

        begin(INITIAL_ID, 1_000L, b -> b.sendMessage(m -> m.agent("forecast")));
        end(INITIAL_ID, 2_000L, null);
        end(REPLY_ID, 3_000L, null);

        assertThat(recorded, equalTo(List.of(1L)));
    }

    @Test
    public void shouldRecordDurationFromBeginToReplyEnd()
    {
        handler = handler("a2a.messages.send.duration");

        begin(INITIAL_ID, 1_000L, b -> b.sendMessage(m -> m.agent("forecast")));
        end(INITIAL_ID, 2_000L, null);
        end(REPLY_ID, 3_500L, null);

        assertThat(recorded, equalTo(List.of(2_500L)));
    }

    @Test
    public void shouldIgnoreOtherOperations()
    {
        handler = handler("a2a.messages.send");

        begin(INITIAL_ID, 1_000L, b -> b.sendStreamingMessage(m -> m.agent("forecast")));
        end(INITIAL_ID, 2_000L, null);
        end(REPLY_ID, 3_000L, null);

        assertThat(recorded, equalTo(List.of()));
    }

    @Test
    public void shouldRecordErrorOutcomeFromEndExtension()
    {
        handler = attributedHandler("a2a.messages.send");

        begin(INITIAL_ID, 1_000L, b -> b.sendMessage(m -> m.agent("forecast")));
        end(INITIAL_ID, 2_000L, null);
        end(REPLY_ID, 3_000L, e -> e.outcome(o -> o.set(A2aOutcome.ERROR)));

        assertThat(recordedLabels, equalTo(List.of("agent=forecast,operation=SendMessage,outcome=error")));
    }

    @Test
    public void shouldRecordErrorOutcomeWhenAborted()
    {
        handler = attributedHandler("a2a.messages.send");

        begin(INITIAL_ID, 1_000L, b -> b.sendMessage(m -> m.agent("forecast")));
        abort(INITIAL_ID, 2_000L);

        assertThat(recordedLabels, equalTo(List.of("agent=forecast,operation=SendMessage,outcome=error")));
    }

    @Test
    public void shouldRecordErrorOutcomeWhenReset()
    {
        handler = attributedHandler("a2a.messages.send");

        begin(INITIAL_ID, 1_000L, b -> b.sendMessage(m -> m.agent("forecast")));
        reset(INITIAL_ID, 2_000L, null);

        assertThat(recordedLabels, equalTo(List.of("agent=forecast,operation=SendMessage,outcome=error")));
    }

    @Test
    public void shouldRecordOkOutcomeWithTaskAttribute()
    {
        handler = attributedHandler("a2a.tasks.get");

        begin(INITIAL_ID, 1_000L, b -> b.getTask(t -> t.agent("forecast").taskId("t-1")));
        end(INITIAL_ID, 2_000L, null);
        end(REPLY_ID, 3_000L, null);

        assertThat(recordedLabels, equalTo(List.of("agent=forecast,operation=GetTask,outcome=ok,task=t-1")));
    }

    @Test
    public void shouldCountTerminalStatusUpdateOnce()
    {
        handler = handler("a2a.tasks.state.completed");

        begin(INITIAL_ID, 1_000L, b -> b.sendStreamingMessage(m -> m.agent("forecast")));
        data(REPLY_ID, d -> d.task(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.SUBMITTED))));
        data(REPLY_ID, d -> d.statusUpdate(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.WORKING))));
        data(REPLY_ID, d -> d.statusUpdate(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.COMPLETED))));
        data(REPLY_ID, d -> d.statusUpdate(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.FAILED))));
        data(REPLY_ID, d -> d.message(m -> m.taskId("t-1")));
        dataWithoutExtension(REPLY_ID);

        assertThat(recorded, equalTo(List.of(1L)));
    }

    @Test
    public void shouldCountTerminalStatusUpdateOnSubscribeToTask()
    {
        handler = handler("a2a.tasks.state.completed");

        begin(INITIAL_ID, 1_000L, b -> b.subscribeToTask(t -> t.agent("forecast").taskId("t-1")));
        data(REPLY_ID, d -> d.task(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.WORKING))));
        data(REPLY_ID, d -> d.statusUpdate(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.COMPLETED))));

        assertThat(recorded, equalTo(List.of(1L)));
    }

    @Test
    public void shouldCountTerminalStatusUpdateWithoutBegin()
    {
        handler = handler("a2a.tasks.state.canceled");

        data(REPLY_ID, d -> d.statusUpdate(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.CANCELED))));

        assertThat(recorded, equalTo(List.of(1L)));
    }

    @Test
    public void shouldCountTaskOnSendMessage()
    {
        handler = handler("a2a.tasks.state.completed");

        begin(INITIAL_ID, 1_000L, b -> b.sendMessage(m -> m.agent("forecast")));
        data(REPLY_ID, d -> d.task(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.COMPLETED))));

        assertThat(recorded, equalTo(List.of(1L)));
    }

    @Test
    public void shouldCountTaskOnSendStreamingMessage()
    {
        handler = handler("a2a.tasks.state.rejected");

        begin(INITIAL_ID, 1_000L, b -> b.sendStreamingMessage(m -> m.agent("forecast")));
        data(REPLY_ID, d -> d.task(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.REJECTED))));

        assertThat(recorded, equalTo(List.of(1L)));
    }

    @Test
    public void shouldCountTaskOnCancelTask()
    {
        handler = handler("a2a.tasks.state.canceled");

        begin(INITIAL_ID, 1_000L, b -> b.cancelTask(t -> t.agent("forecast").taskId("t-1")));
        data(REPLY_ID, d -> d.task(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.CANCELED))));

        assertThat(recorded, equalTo(List.of(1L)));
    }

    @Test
    public void shouldCountTaskOnEachExchange()
    {
        handler = handler("a2a.tasks.state.failed");

        begin(INITIAL_ID, 1_000L, b -> b.sendMessage(m -> m.agent("forecast")));
        begin(INITIAL_ID + 4, 1_000L, b -> b.getTask(t -> t.agent("forecast").taskId("t-1")));
        data(REPLY_ID + 4, d -> d.task(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.FAILED))));
        data(REPLY_ID, d -> d.task(t -> t.taskId("t-2").state(s -> s.set(A2aTaskState.FAILED))));

        assertThat(recorded, equalTo(List.of(1L)));
    }

    @Test
    public void shouldNotCountTaskOnGetTask()
    {
        handler = handler("a2a.tasks.state.completed");

        begin(INITIAL_ID, 1_000L, b -> b.getTask(t -> t.agent("forecast").taskId("t-1")));
        data(REPLY_ID, d -> d.task(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.COMPLETED))));

        assertThat(recorded, equalTo(List.of()));
    }

    @Test
    public void shouldNotCountTaskOnListTasks()
    {
        handler = handler("a2a.tasks.state.completed");

        begin(INITIAL_ID, 1_000L, b -> b.listTasks(t -> t.agent("forecast")));
        data(REPLY_ID, d -> d.task(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.COMPLETED))));

        assertThat(recorded, equalTo(List.of()));
    }

    @Test
    public void shouldNotCountTaskOnSubscribeToTask()
    {
        handler = handler("a2a.tasks.state.completed");

        begin(INITIAL_ID, 1_000L, b -> b.subscribeToTask(t -> t.agent("forecast").taskId("t-1")));
        data(REPLY_ID, d -> d.task(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.COMPLETED))));

        assertThat(recorded, equalTo(List.of()));
    }

    @Test
    public void shouldNotCountTaskWithoutBegin()
    {
        handler = handler("a2a.tasks.state.completed");

        data(REPLY_ID, d -> d.task(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.COMPLETED))));

        assertThat(recorded, equalTo(List.of()));
    }

    @Test
    public void shouldNotCountNonTerminalStates()
    {
        handler = handler("a2a.tasks.state.completed");

        begin(INITIAL_ID, 1_000L, b -> b.sendStreamingMessage(m -> m.agent("forecast")));
        for (A2aTaskState state : List.of(A2aTaskState.UNSPECIFIED, A2aTaskState.SUBMITTED, A2aTaskState.WORKING,
            A2aTaskState.INPUT_REQUIRED, A2aTaskState.AUTH_REQUIRED))
        {
            data(REPLY_ID, d -> d.task(t -> t.taskId("t-1").state(s -> s.set(state))));
            data(REPLY_ID, d -> d.statusUpdate(t -> t.taskId("t-1").state(s -> s.set(state))));
        }

        assertThat(recorded, equalTo(List.of()));
    }

    @Test
    public void shouldNotCountTaskStateOnRequestStream()
    {
        handler = handler("a2a.tasks.state.completed");

        begin(INITIAL_ID, 1_000L, b -> b.sendMessage(m -> m.agent("forecast")));
        data(INITIAL_ID, d -> d.task(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.COMPLETED))));
        data(INITIAL_ID, d -> d.statusUpdate(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.COMPLETED))));

        assertThat(recorded, equalTo(List.of()));
    }

    @Test
    public void shouldNotCountTaskAfterReplyEnd()
    {
        handler = handler("a2a.tasks.state.completed");

        begin(INITIAL_ID, 1_000L, b -> b.sendMessage(m -> m.agent("forecast")));
        end(INITIAL_ID, 2_000L, null);
        end(REPLY_ID, 3_000L, null);
        data(REPLY_ID, d -> d.task(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.COMPLETED))));

        assertThat(recorded, equalTo(List.of()));
    }

    @Test
    public void shouldNotCountTaskAfterAbort()
    {
        handler = handler("a2a.tasks.state.completed");

        begin(INITIAL_ID, 1_000L, b -> b.sendMessage(m -> m.agent("forecast")));
        abort(INITIAL_ID, 2_000L);
        data(REPLY_ID, d -> d.task(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.COMPLETED))));

        assertThat(recorded, equalTo(List.of()));
    }

    @Test
    public void shouldNotCountTaskAfterReset()
    {
        handler = handler("a2a.tasks.state.completed");

        begin(INITIAL_ID, 1_000L, b -> b.sendMessage(m -> m.agent("forecast")));
        reset(REPLY_ID, 2_000L, null);
        data(REPLY_ID, d -> d.task(t -> t.taskId("t-1").state(s -> s.set(A2aTaskState.COMPLETED))));

        assertThat(recorded, equalTo(List.of()));
    }

    @Test
    public void shouldCountResetByKind()
    {
        handler = handler("a2a.reset.bearer");
        reset(INITIAL_ID, 1_000L, r -> r.bearer(b -> b.realm("a2a").error(e -> e.set(
            A2aBearerError.INSUFFICIENT_SCOPE))));
        reset(INITIAL_ID, 1_000L, r -> r.error(e -> e.code(-32008).message("denied")));
        reset(INITIAL_ID, 1_000L, null);

        assertThat(recorded, equalTo(List.of(1L)));
    }

    @Test
    public void shouldCountErrorReset()
    {
        handler = handler("a2a.reset.error");
        reset(INITIAL_ID, 1_000L, r -> r.bearer(b -> b.realm("a2a").error(e -> e.set(
            A2aBearerError.INVALID_TOKEN))));
        reset(INITIAL_ID, 1_000L, r -> r.error(e -> e.code(-32008).message("denied")));

        assertThat(recorded, equalTo(List.of(1L)));
    }

    @Test
    public void shouldTrackActiveRequests()
    {
        handler = handler("a2a.active.requests");

        begin(INITIAL_ID, 1_000L, b -> b.sendMessage(m -> m.agent("forecast")));
        end(INITIAL_ID, 2_000L, null);
        end(REPLY_ID, 3_000L, null);
        begin(INITIAL_ID + 4, 4_000L, b -> b.sendMessage(m -> m.agent("forecast")));
        abort(INITIAL_ID + 4, 5_000L);
        reset(REPLY_ID + 4, 5_000L, null);

        assertThat(recorded, equalTo(List.of(1L, -1L, 1L, -1L)));
    }

    @Test
    public void shouldTrackActiveRequestsResetBeforeReply()
    {
        handler = handler("a2a.active.requests");

        begin(INITIAL_ID, 1_000L, b -> b.sendMessage(m -> m.agent("forecast")));
        reset(INITIAL_ID, 2_000L, r -> r.error(e -> e.code(-32008).message("denied")));
        abort(INITIAL_ID, 3_000L);

        assertThat(recorded, equalTo(List.of(1L, -1L)));
    }

    @Test
    public void shouldTrackActiveRequestsResetAfterReplyBegins()
    {
        handler = handler("a2a.active.requests");

        begin(INITIAL_ID, 1_000L, b -> b.sendMessage(m -> m.agent("forecast")));
        begin(REPLY_ID, 2_000L, b -> b.sendMessage(m -> m.agent("forecast")));
        reset(INITIAL_ID, 2_500L, null);
        end(REPLY_ID, 3_000L, null);

        assertThat(recorded, equalTo(List.of(1L, -1L)));
    }

    @Test
    public void shouldIgnoreActiveRequestsFramesForUntrackedExchange()
    {
        handler = handler("a2a.active.requests");

        end(INITIAL_ID, 1_000L, null);
        end(REPLY_ID, 2_000L, null);
        begin(REPLY_ID + 4, 3_000L, b -> b.sendMessage(m -> m.agent("forecast")));

        assertThat(recorded, equalTo(List.of()));
    }

    private MessageConsumer handler(
        String name)
    {
        EngineContext engine = mock(EngineContext.class);
        return group.supply(name).supply(engine).supply(recorded::add);
    }

    private MessageConsumer attributedHandler(
        String name)
    {
        EngineContext engine = mock(EngineContext.class);
        when(engine.supplyTypeId(anyString())).thenAnswer(i ->
        {
            labels.add(i.getArgument(0));
            return labels.size();
        });
        List<AttributeConfig> attributes = List.of(
            AttributeConfig.builder().name("operation").value("${a2a.operation}").build(),
            AttributeConfig.builder().name("agent").value("${a2a.agent}").build(),
            AttributeConfig.builder().name("task").value("${a2a.task}").build(),
            AttributeConfig.builder().name("outcome").value("${a2a.outcome}").build(),
            AttributeConfig.builder().name("ignored").value("static").build());
        return group.supply(name).supply(engine).supply(attributesId -> value ->
        {
            recordedLabels.add(attributesId == 0 ? "" : labels.get(attributesId - 1));
            recorded.add(value);
        }, attributes);
    }

    private void begin(
        long streamId,
        long timestamp,
        Consumer<A2aBeginExFW.Builder> mutator)
    {
        A2aBeginExFW.Builder exBuilder = new A2aBeginExFW.Builder()
            .wrap(extensionBuffer, 0, extensionBuffer.capacity())
            .typeId(0);
        mutator.accept(exBuilder);
        A2aBeginExFW extension = exBuilder.build();
        BeginFW begin = new BeginFW.Builder()
            .wrap(frameBuffer, 0, frameBuffer.capacity())
            .originId(0L)
            .routedId(0L)
            .streamId(streamId)
            .sequence(0L)
            .acknowledge(0L)
            .state(0)
            .maximum(0)
            .timestamp(timestamp)
            .traceId(0L)
            .authorization(0L)
            .affinity(0L)
            .extension(extension.buffer(), extension.offset(), extension.sizeof())
            .build();
        handler.accept(BeginFW.TYPE_ID, begin.buffer(), begin.offset(), begin.sizeof());
    }

    private void data(
        long streamId,
        Consumer<A2aDataExFW.Builder> mutator)
    {
        A2aDataExFW.Builder exBuilder = new A2aDataExFW.Builder()
            .wrap(extensionBuffer, 0, extensionBuffer.capacity())
            .typeId(0);
        mutator.accept(exBuilder);
        A2aDataExFW extension = exBuilder.build();
        data(streamId, extension.buffer(), extension.offset(), extension.sizeof());
    }

    private void dataWithoutExtension(
        long streamId)
    {
        data(streamId, extensionBuffer, 0, 0);
    }

    private void data(
        long streamId,
        DirectBufferEx extension,
        int offset,
        int length)
    {
        DataFW data = new DataFW.Builder()
            .wrap(frameBuffer, 0, frameBuffer.capacity())
            .originId(0L)
            .routedId(0L)
            .streamId(streamId)
            .sequence(0L)
            .acknowledge(0L)
            .state(0)
            .maximum(0)
            .timestamp(0L)
            .traceId(0L)
            .authorization(0L)
            .budgetId(0L)
            .reserved(0)
            .extension(extension, offset, length)
            .build();
        handler.accept(DataFW.TYPE_ID, data.buffer(), data.offset(), data.sizeof());
    }

    private void end(
        long streamId,
        long timestamp,
        Consumer<A2aEndExFW.Builder> mutator)
    {
        EndFW.Builder builder = new EndFW.Builder()
            .wrap(frameBuffer, 0, frameBuffer.capacity())
            .originId(0L)
            .routedId(0L)
            .streamId(streamId)
            .sequence(0L)
            .acknowledge(0L)
            .state(0)
            .maximum(0)
            .timestamp(timestamp)
            .traceId(0L)
            .authorization(0L);
        EndFW end;
        if (mutator != null)
        {
            A2aEndExFW.Builder exBuilder = new A2aEndExFW.Builder()
                .wrap(extensionBuffer, 0, extensionBuffer.capacity())
                .typeId(0);
            mutator.accept(exBuilder);
            A2aEndExFW extension = exBuilder.build();
            end = builder.extension(extension.buffer(), extension.offset(), extension.sizeof()).build();
        }
        else
        {
            end = builder.extension(extensionBuffer, 0, 0).build();
        }
        handler.accept(EndFW.TYPE_ID, end.buffer(), end.offset(), end.sizeof());
    }

    private void abort(
        long streamId,
        long timestamp)
    {
        AbortFW abort = new AbortFW.Builder()
            .wrap(frameBuffer, 0, frameBuffer.capacity())
            .originId(0L)
            .routedId(0L)
            .streamId(streamId)
            .sequence(0L)
            .acknowledge(0L)
            .state(0)
            .maximum(0)
            .timestamp(timestamp)
            .traceId(0L)
            .authorization(0L)
            .extension(extensionBuffer, 0, 0)
            .build();
        handler.accept(AbortFW.TYPE_ID, abort.buffer(), abort.offset(), abort.sizeof());
    }

    private void reset(
        long streamId,
        long timestamp,
        Consumer<A2aResetExFW.Builder> mutator)
    {
        ResetFW.Builder builder = new ResetFW.Builder()
            .wrap(frameBuffer, 0, frameBuffer.capacity())
            .originId(0L)
            .routedId(0L)
            .streamId(streamId)
            .sequence(0L)
            .acknowledge(0L)
            .state(0)
            .maximum(0)
            .timestamp(timestamp)
            .traceId(0L)
            .authorization(0L);
        ResetFW reset;
        if (mutator != null)
        {
            A2aResetExFW.Builder exBuilder = new A2aResetExFW.Builder()
                .wrap(extensionBuffer, 0, extensionBuffer.capacity())
                .typeId(0);
            mutator.accept(exBuilder);
            A2aResetExFW extension = exBuilder.build();
            reset = builder.extension(extension.buffer(), extension.offset(), extension.sizeof()).build();
        }
        else
        {
            reset = builder.extension(extensionBuffer, 0, 0).build();
        }
        handler.accept(ResetFW.TYPE_ID, reset.buffer(), reset.offset(), reset.sizeof());
    }
}
