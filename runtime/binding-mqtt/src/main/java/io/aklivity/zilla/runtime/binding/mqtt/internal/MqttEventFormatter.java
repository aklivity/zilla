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
package io.aklivity.zilla.runtime.binding.mqtt.internal;

import io.aklivity.zilla.runtime.binding.mqtt.internal.types.StringFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.event.EventFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.event.MqttClientClosedExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.event.MqttClientConnectedExFW;
import io.aklivity.zilla.runtime.binding.mqtt.internal.types.event.MqttEventExFW;
import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.event.EventFormatterSpi;

public final class MqttEventFormatter implements EventFormatterSpi
{
    private final EventFW eventRO = new EventFW();
    private final MqttEventExFW mqttEventExRO = new MqttEventExFW();

    MqttEventFormatter(
        Configuration config)
    {
    }

    public String format(
        DirectBufferEx buffer,
        int index,
        int length)
    {
        final EventFW event = eventRO.wrap(buffer, index, index + length);
        final MqttEventExFW extension = mqttEventExRO
            .wrap(event.extension().buffer(), event.extension().offset(), event.extension().limit());
        String result = null;
        switch (extension.kind())
        {
        case CLIENT_CONNECTED:
        {
            MqttClientConnectedExFW ex = extension.clientConnected();
            result = String.format("Session authorization (%s) was successful for client id (%s).",
                    identity(ex.identity()),
                    asString(ex.clientId())
            );
            break;
        }
        case CLIENT_CLOSED:
        {
            MqttClientClosedExFW ex = extension.clientClosed();
            result = String.format("Client id (%s) was closed by cause (%s) with reason code (%d).",
                    asString(ex.clientId()),
                    ex.cause().get(),
                    ex.reasonCode()
            );
            break;
        }
        }
        return result;
    }

    private static String asString(
        StringFW stringFW)
    {
        String s = stringFW.asString();
        return s == null ? "" : s;
    }

    private static String identity(
        StringFW identity)
    {
        int length = identity.length();
        return length <= 0 ? "-" : identity.asString();
    }
}
