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
package io.aklivity.zilla.runtime.binding.kafka.a2a.internal;

import io.aklivity.zilla.runtime.engine.Configuration;

public class KafkaA2aConfiguration extends Configuration
{
    private static final ConfigurationDef KAFKA_A2A_CONFIG;

    public static final PropertyDef<String> KAFKA_GROUP_ID;
    public static final IntPropertyDef KAFKA_STREAM_RECONNECT_DELAY;

    static
    {
        final ConfigurationDef config = new ConfigurationDef("zilla.binding.kafka.a2a");
        KAFKA_GROUP_ID = config.property("group.id.format", "zilla:%s-%s");
        KAFKA_STREAM_RECONNECT_DELAY = config.property("stream.reconnect", 2);
        KAFKA_A2A_CONFIG = config;
    }

    public KafkaA2aConfiguration(
        Configuration config)
    {
        super(KAFKA_A2A_CONFIG, config);
    }

    public KafkaA2aConfiguration()
    {
        super(KAFKA_A2A_CONFIG, new Configuration());
    }

    public String groupIdFormat()
    {
        return KAFKA_GROUP_ID.get(this);
    }

    public int streamReconnectDelay()
    {
        return KAFKA_STREAM_RECONNECT_DELAY.getAsInt(this);
    }
}
