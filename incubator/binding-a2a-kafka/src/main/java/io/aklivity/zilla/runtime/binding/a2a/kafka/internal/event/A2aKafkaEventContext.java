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
package io.aklivity.zilla.runtime.binding.a2a.kafka.internal.event;

import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.event.A2aKafkaEventType.PUSH_DELIVERY_FAILED;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.event.A2aKafkaEventType.PUSH_REGISTRATION_UNKNOWN;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.event.A2aKafkaEventType.PUSH_REPLY_TO_UNRESOLVED;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.event.A2aKafkaEventType.PUSH_SESSION_NOT_DERIVABLE;

import java.nio.ByteBuffer;
import java.time.Clock;

import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.A2aKafkaBinding;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.event.A2aKafkaEventExFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.event.EventFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.AtomicBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.binding.function.MessageConsumer;

public class A2aKafkaEventContext
{
    private static final int EVENT_BUFFER_CAPACITY = 1024;

    private final AtomicBufferEx eventBuffer = new UnsafeBufferEx(ByteBuffer.allocate(EVENT_BUFFER_CAPACITY));
    private final AtomicBufferEx extensionBuffer = new UnsafeBufferEx(ByteBuffer.allocate(EVENT_BUFFER_CAPACITY));
    private final EventFW.Builder eventRW = new EventFW.Builder();
    private final A2aKafkaEventExFW.Builder a2aKafkaEventExRW = new A2aKafkaEventExFW.Builder();
    private final int a2aKafkaTypeId;
    private final int pushReplyToUnresolvedId;
    private final int pushRegistrationUnknownId;
    private final int pushSessionNotDerivableId;
    private final int pushDeliveryFailedId;
    private final MessageConsumer eventWriter;
    private final Clock clock;

    public A2aKafkaEventContext(
        EngineContext context)
    {
        this.a2aKafkaTypeId = context.supplyTypeId(A2aKafkaBinding.TYPE);
        this.pushReplyToUnresolvedId = context.supplyEventId("binding.a2a.kafka.push.reply.to.unresolved");
        this.pushRegistrationUnknownId = context.supplyEventId("binding.a2a.kafka.push.registration.unknown");
        this.pushSessionNotDerivableId = context.supplyEventId("binding.a2a.kafka.push.session.not.derivable");
        this.pushDeliveryFailedId = context.supplyEventId("binding.a2a.kafka.push.delivery.failed");
        this.eventWriter = context.supplyEventWriter();
        this.clock = context.clock();
    }

    public void pushReplyToUnresolved(
        long bindingId,
        String taskId,
        String replyTo)
    {
        final A2aKafkaEventExFW extension = a2aKafkaEventExRW
            .wrap(extensionBuffer, 0, extensionBuffer.capacity())
            .pushReplyToUnresolved(e -> e
                .typeId(PUSH_REPLY_TO_UNRESOLVED.value())
                .taskId(taskId)
                .replyTo(replyTo))
            .build();

        write(pushReplyToUnresolvedId, bindingId, extension);
    }

    public void pushRegistrationUnknown(
        long bindingId,
        String taskId)
    {
        final A2aKafkaEventExFW extension = a2aKafkaEventExRW
            .wrap(extensionBuffer, 0, extensionBuffer.capacity())
            .pushRegistrationUnknown(e -> e
                .typeId(PUSH_REGISTRATION_UNKNOWN.value())
                .taskId(taskId))
            .build();

        write(pushRegistrationUnknownId, bindingId, extension);
    }

    public void pushSessionNotDerivable(
        long bindingId,
        String taskId)
    {
        final A2aKafkaEventExFW extension = a2aKafkaEventExRW
            .wrap(extensionBuffer, 0, extensionBuffer.capacity())
            .pushSessionNotDerivable(e -> e
                .typeId(PUSH_SESSION_NOT_DERIVABLE.value())
                .taskId(taskId))
            .build();

        write(pushSessionNotDerivableId, bindingId, extension);
    }

    public void pushDeliveryFailed(
        long bindingId,
        String taskId,
        int attempts)
    {
        final A2aKafkaEventExFW extension = a2aKafkaEventExRW
            .wrap(extensionBuffer, 0, extensionBuffer.capacity())
            .pushDeliveryFailed(e -> e
                .typeId(PUSH_DELIVERY_FAILED.value())
                .taskId(taskId)
                .attempts(attempts))
            .build();

        write(pushDeliveryFailedId, bindingId, extension);
    }

    private void write(
        int eventId,
        long bindingId,
        A2aKafkaEventExFW extension)
    {
        final EventFW event = eventRW
            .wrap(eventBuffer, 0, eventBuffer.capacity())
            .id(eventId)
            .timestamp(clock.millis())
            .traceId(0L)
            .namespacedId(bindingId)
            .extension(extension.buffer(), extension.offset(), extension.limit())
            .build();

        eventWriter.accept(a2aKafkaTypeId, event.buffer(), event.offset(), event.limit());
    }
}
