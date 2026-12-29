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
package io.aklivity.zilla.runtime.binding.a2a.kafka.internal;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.time.Duration;
import java.util.UUID;
import java.util.function.Supplier;

import org.agrona.LangUtil;

import io.aklivity.zilla.runtime.engine.Configuration;

public class A2aKafkaConfiguration extends Configuration
{
    private static final ConfigurationDef A2A_KAFKA_CONFIG;

    public static final PropertyDef<Supplier<String>> A2A_KAFKA_CORRELATION_ID;
    public static final PropertyDef<String> A2A_KAFKA_GROUP_ID_FORMAT;
    public static final IntPropertyDef A2A_KAFKA_STREAM_RECONNECT_DELAY;
    public static final IntPropertyDef A2A_KAFKA_PUSH_DELIVERY_RETRIES;
    public static final PropertyDef<Duration> A2A_KAFKA_PUSH_DELIVERY_BACKOFF;

    static
    {
        final ConfigurationDef config = new ConfigurationDef("zilla.binding.a2a.kafka");
        @SuppressWarnings("unchecked")
        final Class<Supplier<String>> correlationIdKind = (Class<Supplier<String>>) (Class<?>) Supplier.class;
        A2A_KAFKA_CORRELATION_ID = config.property(correlationIdKind, "correlation.id",
            A2aKafkaConfiguration::decodeCorrelationIdSupplier, A2aKafkaConfiguration::newCorrelationId);
        A2A_KAFKA_GROUP_ID_FORMAT = config.property("group.id.format", "zilla:%s-%s");
        A2A_KAFKA_STREAM_RECONNECT_DELAY = config.property("stream.reconnect", 2);
        A2A_KAFKA_PUSH_DELIVERY_RETRIES = config.property("push.delivery.retries", 2);
        A2A_KAFKA_PUSH_DELIVERY_BACKOFF = config.property(Duration.class, "push.delivery.backoff",
            (c, v) -> Duration.parse(v), "PT1S");
        A2A_KAFKA_CONFIG = config;
    }

    public A2aKafkaConfiguration(
        Configuration config)
    {
        super(A2A_KAFKA_CONFIG, config);
    }

    public A2aKafkaConfiguration()
    {
        super(A2A_KAFKA_CONFIG, new Configuration());
    }

    public Supplier<String> correlationIdSupplier()
    {
        return A2A_KAFKA_CORRELATION_ID.get(this);
    }

    public String groupIdFormat()
    {
        return A2A_KAFKA_GROUP_ID_FORMAT.get(this);
    }

    public int streamReconnectDelay()
    {
        return A2A_KAFKA_STREAM_RECONNECT_DELAY.getAsInt(this);
    }

    public int pushDeliveryRetries()
    {
        return A2A_KAFKA_PUSH_DELIVERY_RETRIES.getAsInt(this);
    }

    public Duration pushDeliveryBackoff()
    {
        return A2A_KAFKA_PUSH_DELIVERY_BACKOFF.get(this);
    }

    private static Supplier<String> decodeCorrelationIdSupplier(
        String value)
    {
        Supplier<String> supplier = null;

        try
        {
            MethodType signature = MethodType.methodType(String.class);
            String[] parts = value.split("::");
            Class<?> ownerClass = Class.forName(parts[0]);
            String methodName = parts[1];
            MethodHandle method = MethodHandles.publicLookup().findStatic(ownerClass, methodName, signature);
            supplier = () ->
            {
                String correlationId = null;
                try
                {
                    correlationId = (String) method.invoke();
                }
                catch (Throwable ex)
                {
                    LangUtil.rethrowUnchecked(ex);
                }

                return correlationId;
            };
        }
        catch (Throwable ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }

        return supplier;
    }

    private static String newCorrelationId()
    {
        return UUID.randomUUID().toString();
    }
}
