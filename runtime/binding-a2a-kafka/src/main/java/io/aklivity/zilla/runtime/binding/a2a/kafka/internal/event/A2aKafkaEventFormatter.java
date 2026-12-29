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

import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.String16FW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.event.A2aKafkaEventExFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.event.A2aKafkaPushDeliveryFailedExFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.event.A2aKafkaPushRegistrationUnknownExFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.event.A2aKafkaPushReplyToUnresolvedExFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.event.A2aKafkaPushSessionNotDerivableExFW;
import io.aklivity.zilla.runtime.binding.a2a.kafka.internal.types.event.EventFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.event.EventFormatterSpi;

public final class A2aKafkaEventFormatter implements EventFormatterSpi
{
    private final EventFW eventRO = new EventFW();
    private final A2aKafkaEventExFW a2aKafkaEventExRO = new A2aKafkaEventExFW();

    A2aKafkaEventFormatter(
        Configuration config)
    {
    }

    public String format(
        DirectBufferEx buffer,
        int index,
        int length)
    {
        final EventFW event = eventRO.wrap(buffer, index, index + length);
        final A2aKafkaEventExFW extension = a2aKafkaEventExRO
            .wrap(event.extension().buffer(), event.extension().offset(), event.extension().limit());
        String result = null;
        switch (extension.kind())
        {
        case PUSH_REPLY_TO_UNRESOLVED:
        {
            final A2aKafkaPushReplyToUnresolvedExFW ex = extension.pushReplyToUnresolved();
            result = String.format("Push notification reply-to unresolved for task %s (%s).",
                asString(ex.taskId()), asString(ex.replyTo()));
            break;
        }
        case PUSH_REGISTRATION_UNKNOWN:
        {
            final A2aKafkaPushRegistrationUnknownExFW ex = extension.pushRegistrationUnknown();
            result = String.format("Push notification registration unknown for task %s.", asString(ex.taskId()));
            break;
        }
        case PUSH_SESSION_NOT_DERIVABLE:
        {
            final A2aKafkaPushSessionNotDerivableExFW ex = extension.pushSessionNotDerivable();
            result = String.format("Push notification session not derivable for task %s.", asString(ex.taskId()));
            break;
        }
        case PUSH_DELIVERY_FAILED:
        {
            final A2aKafkaPushDeliveryFailedExFW ex = extension.pushDeliveryFailed();
            result = String.format("Push notification delivery failed for task %s after %d attempts.",
                asString(ex.taskId()), ex.attempts());
            break;
        }
        }
        return result;
    }

    private static String asString(
        String16FW stringFW)
    {
        final String s = stringFW.asString();
        return s == null ? "" : s;
    }
}
