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
package io.aklivity.zilla.runtime.engine.internal.event;

import static io.aklivity.zilla.runtime.engine.internal.types.event.EngineEventType.BUFFER_POOL_EXHAUSTED;
import static io.aklivity.zilla.runtime.engine.internal.types.event.EngineEventType.CONFIG_APPLIED;
import static io.aklivity.zilla.runtime.engine.internal.types.event.EngineEventType.CONFIG_REJECTED;
import static io.aklivity.zilla.runtime.engine.internal.types.event.EngineEventType.CONFIG_WATCHER_FAILED;
import static io.aklivity.zilla.runtime.engine.internal.types.event.EngineEventType.STARTED;
import static io.aklivity.zilla.runtime.engine.internal.types.event.EngineEventType.STOPPED;

import java.nio.ByteBuffer;
import java.time.Clock;
import java.util.function.ToIntFunction;
import java.util.regex.Pattern;

import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.Engine;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;
import io.aklivity.zilla.runtime.engine.internal.types.event.EngineEventExFW;
import io.aklivity.zilla.runtime.engine.internal.types.event.EventFW;
import io.aklivity.zilla.runtime.engine.namespace.NamespacedId;

public final class EngineEventContext
{
    private static final int EVENT_BUFFER_CAPACITY = 1024;
    private static final int REASON_LENGTH_MAX = 512;
    private static final Pattern CONTROL_CHARACTERS = Pattern.compile("\\p{Cntrl}");

    private final MutableDirectBufferEx eventBuffer = new UnsafeBufferEx(ByteBuffer.allocate(EVENT_BUFFER_CAPACITY));
    private final MutableDirectBufferEx extensionBuffer = new UnsafeBufferEx(ByteBuffer.allocate(EVENT_BUFFER_CAPACITY));

    private final EventFW.Builder eventRW = new EventFW.Builder();
    private final EngineEventExFW.Builder eventExRW = new EngineEventExFW.Builder();

    private final long engineId;
    private final int engineTypeId;
    private final int configWatcherFailedEventId;
    private final int startedEventId;
    private final int stoppedEventId;
    private final int configAppliedEventId;
    private final int configRejectedEventId;
    private final int bufferPoolExhaustedEventId;
    private final MessageConsumer eventWriter;
    private final Clock clock;

    public EngineEventContext(
        Engine engine)
    {
        this(engine.supplyNamespacedId(Engine.NAME, "events"), engine::supplyLabelId, engine.supplyEventWriter(), engine.clock());
    }

    public EngineEventContext(
        ToIntFunction<String> supplyLabelId,
        MessageConsumer eventWriter,
        Clock clock)
    {
        this(NamespacedId.id(supplyLabelId.applyAsInt(Engine.NAME), supplyLabelId.applyAsInt("events")),
            supplyLabelId, eventWriter, clock);
    }

    private EngineEventContext(
        long engineId,
        ToIntFunction<String> supplyLabelId,
        MessageConsumer eventWriter,
        Clock clock)
    {
        this.engineId = engineId;
        this.engineTypeId = supplyLabelId.applyAsInt(Engine.NAME);
        this.configWatcherFailedEventId = supplyLabelId.applyAsInt("engine.config.watcher.failed");
        this.startedEventId = supplyLabelId.applyAsInt("engine.started");
        this.stoppedEventId = supplyLabelId.applyAsInt("engine.stopped");
        this.configAppliedEventId = supplyLabelId.applyAsInt("engine.config.applied");
        this.configRejectedEventId = supplyLabelId.applyAsInt("engine.config.rejected");
        this.bufferPoolExhaustedEventId = supplyLabelId.applyAsInt("engine.buffer.pool.exhausted");
        this.eventWriter = eventWriter;
        this.clock = clock;
    }

    public void started()
    {
        EngineEventExFW extension = eventExRW
            .wrap(extensionBuffer, 0, extensionBuffer.capacity())
            .started(e -> e
                .typeId(STARTED.value())
                .message("Engine Started.")
            )
            .build();

        EventFW event = eventRW
            .wrap(eventBuffer, 0, eventBuffer.capacity())
            .id(startedEventId)
            .timestamp(clock.millis())
            .traceId(0)
            .namespacedId(engineId)
            .extension(extension.buffer(), extension.offset(), extension.limit())
            .build();
        eventWriter.accept(engineTypeId, event.buffer(), event.offset(), event.limit());
    }

    public void stopped()
    {
        EngineEventExFW extension = eventExRW
            .wrap(extensionBuffer, 0, extensionBuffer.capacity())
            .started(e -> e
                .typeId(STOPPED.value())
                .message("Engine Stopped.")
            )
            .build();

        EventFW event = eventRW
            .wrap(eventBuffer, 0, eventBuffer.capacity())
            .id(stoppedEventId)
            .timestamp(clock.millis())
            .traceId(0)
            .namespacedId(engineId)
            .extension(extension.buffer(), extension.offset(), extension.limit())
            .build();
        eventWriter.accept(engineTypeId, event.buffer(), event.offset(), event.limit());
    }

    public void configWatcherFailed(
        long traceId,
        String reason)
    {
        EngineEventExFW extension = eventExRW
            .wrap(extensionBuffer, 0, extensionBuffer.capacity())
            .configWatcherFailed(e -> e
                .typeId(CONFIG_WATCHER_FAILED.value())
                .reason(reason)
            )
            .build();

        EventFW event = eventRW
            .wrap(eventBuffer, 0, eventBuffer.capacity())
            .id(configWatcherFailedEventId)
            .timestamp(clock.millis())
            .traceId(traceId)
            .namespacedId(engineId)
            .extension(extension.buffer(), extension.offset(), extension.limit())
            .build();

        eventWriter.accept(engineTypeId, event.buffer(), event.offset(), event.limit());
    }

    public void configApplied(
        String etag)
    {
        EngineEventExFW extension = eventExRW
            .wrap(extensionBuffer, 0, extensionBuffer.capacity())
            .configApplied(e -> e
                .typeId(CONFIG_APPLIED.value())
                .etag(etag)
            )
            .build();

        EventFW event = eventRW
            .wrap(eventBuffer, 0, eventBuffer.capacity())
            .id(configAppliedEventId)
            .timestamp(clock.millis())
            .traceId(0)
            .namespacedId(engineId)
            .extension(extension.buffer(), extension.offset(), extension.limit())
            .build();

        eventWriter.accept(engineTypeId, event.buffer(), event.offset(), event.limit());
    }

    public void configRejected(
        String etag,
        String reason)
    {
        String printable = reason != null ? CONTROL_CHARACTERS.matcher(reason).replaceAll("") : null;
        String truncated = printable != null && printable.length() > REASON_LENGTH_MAX
            ? printable.substring(0, REASON_LENGTH_MAX)
            : printable;

        EngineEventExFW extension = eventExRW
            .wrap(extensionBuffer, 0, extensionBuffer.capacity())
            .configRejected(e -> e
                .typeId(CONFIG_REJECTED.value())
                .etag(etag)
                .reason(truncated)
            )
            .build();

        EventFW event = eventRW
            .wrap(eventBuffer, 0, eventBuffer.capacity())
            .id(configRejectedEventId)
            .timestamp(clock.millis())
            .traceId(0)
            .namespacedId(engineId)
            .extension(extension.buffer(), extension.offset(), extension.limit())
            .build();

        eventWriter.accept(engineTypeId, event.buffer(), event.offset(), event.limit());
    }

    public void bufferPoolExhausted(
        long streamId,
        int requestedCapacity,
        int acquiredSlots,
        int slotCount)
    {
        EngineEventExFW extension = eventExRW
            .wrap(extensionBuffer, 0, extensionBuffer.capacity())
            .bufferPoolExhausted(e -> e
                .typeId(BUFFER_POOL_EXHAUSTED.value())
                .streamId(streamId)
                .requestedCapacity(requestedCapacity)
                .acquiredSlots(acquiredSlots)
                .slotCount(slotCount)
            )
            .build();

        EventFW event = eventRW
            .wrap(eventBuffer, 0, eventBuffer.capacity())
            .id(bufferPoolExhaustedEventId)
            .timestamp(clock.millis())
            .traceId(0)
            .namespacedId(engineId)
            .extension(extension.buffer(), extension.offset(), extension.limit())
            .build();

        eventWriter.accept(engineTypeId, event.buffer(), event.offset(), event.limit());
    }
}
