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

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;

import java.nio.ByteBuffer;

import org.junit.Test;

import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.event.A2aKafkaEventExFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.event.A2aKafkaEventType;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.event.EventFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.event.EventFormatterSpi;

public class A2aKafkaEventFormatterTest
{
    private final A2aKafkaEventFormatterFactory factory = new A2aKafkaEventFormatterFactory();
    private final EventFormatterSpi formatter = factory.create(new Configuration());

    @Test
    public void shouldFormatPushReplyToUnresolved()
    {
        final A2aKafkaEventExFW.Builder extension = new A2aKafkaEventExFW.Builder();
        final UnsafeBufferEx extensionBuffer = new UnsafeBufferEx(ByteBuffer.allocate(256));
        extension.wrap(extensionBuffer, 0, extensionBuffer.capacity())
            .pushReplyToUnresolved(e -> e
                .typeId(A2aKafkaEventType.PUSH_REPLY_TO_UNRESOLVED.value())
                .taskId("t-1")
                .replyTo("test:missing"))
            .build();

        assertThat(format(extension.build()), equalTo("Push notification reply-to unresolved for task t-1 (test:missing)."));
    }

    @Test
    public void shouldFormatPushRegistrationUnknown()
    {
        final A2aKafkaEventExFW.Builder extension = new A2aKafkaEventExFW.Builder();
        final UnsafeBufferEx extensionBuffer = new UnsafeBufferEx(ByteBuffer.allocate(256));
        extension.wrap(extensionBuffer, 0, extensionBuffer.capacity())
            .pushRegistrationUnknown(e -> e
                .typeId(A2aKafkaEventType.PUSH_REGISTRATION_UNKNOWN.value())
                .taskId("t-1"))
            .build();

        assertThat(format(extension.build()), equalTo("Push notification registration unknown for task t-1."));
    }

    @Test
    public void shouldFormatPushSessionNotDerivable()
    {
        final A2aKafkaEventExFW.Builder extension = new A2aKafkaEventExFW.Builder();
        final UnsafeBufferEx extensionBuffer = new UnsafeBufferEx(ByteBuffer.allocate(256));
        extension.wrap(extensionBuffer, 0, extensionBuffer.capacity())
            .pushSessionNotDerivable(e -> e
                .typeId(A2aKafkaEventType.PUSH_SESSION_NOT_DERIVABLE.value())
                .taskId("t-1"))
            .build();

        assertThat(format(extension.build()), equalTo("Push notification session not derivable for task t-1."));
    }

    @Test
    public void shouldFormatPushDeliveryFailed()
    {
        final A2aKafkaEventExFW.Builder extension = new A2aKafkaEventExFW.Builder();
        final UnsafeBufferEx extensionBuffer = new UnsafeBufferEx(ByteBuffer.allocate(256));
        extension.wrap(extensionBuffer, 0, extensionBuffer.capacity())
            .pushDeliveryFailed(e -> e
                .typeId(A2aKafkaEventType.PUSH_DELIVERY_FAILED.value())
                .taskId("t-1")
                .attempts(3))
            .build();

        assertThat(format(extension.build()), equalTo("Push notification delivery failed for task t-1 after 3 attempts."));
    }

    @Test
    public void shouldDeclareBindingType()
    {
        assertThat(factory.type(), equalTo("a2a-kafka"));
    }

    private String format(
        A2aKafkaEventExFW extension)
    {
        final UnsafeBufferEx eventBuffer = new UnsafeBufferEx(ByteBuffer.allocate(512));
        final EventFW event = new EventFW.Builder()
            .wrap(eventBuffer, 0, eventBuffer.capacity())
            .id(1)
            .timestamp(0L)
            .traceId(0L)
            .namespacedId(42L)
            .extension(extension.buffer(), extension.offset(), extension.limit())
            .build();

        return formatter.format(event.buffer(), event.offset(), event.limit());
    }
}
