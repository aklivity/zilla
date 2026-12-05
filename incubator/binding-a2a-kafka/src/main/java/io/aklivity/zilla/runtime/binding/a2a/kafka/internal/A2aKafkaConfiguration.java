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
import java.security.SecureRandom;
import java.util.UUID;
import java.util.function.LongFunction;
import java.util.function.Supplier;

import org.agrona.LangUtil;

import io.aklivity.zilla.runtime.engine.Configuration;

public class A2aKafkaConfiguration extends Configuration
{
    private static final ConfigurationDef A2A_KAFKA_CONFIG;

    public static final PropertyDef<LongFunction<String>> A2A_KAFKA_TASK_ID;
    public static final PropertyDef<Supplier<String>> A2A_KAFKA_CORRELATION_ID;

    static
    {
        final ConfigurationDef config = new ConfigurationDef("zilla.binding.a2a.kafka");
        @SuppressWarnings("unchecked")
        final Class<LongFunction<String>> taskIdKind = (Class<LongFunction<String>>) (Class<?>) LongFunction.class;
        A2A_KAFKA_TASK_ID = config.property(taskIdKind, "task.id",
            A2aKafkaConfiguration::decodeTaskIdSupplier, A2aKafkaConfiguration::newTaskId);
        @SuppressWarnings("unchecked")
        final Class<Supplier<String>> correlationIdKind = (Class<Supplier<String>>) (Class<?>) Supplier.class;
        A2A_KAFKA_CORRELATION_ID = config.property(correlationIdKind, "correlation.id",
            A2aKafkaConfiguration::decodeCorrelationIdSupplier, A2aKafkaConfiguration::newCorrelationId);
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

    public LongFunction<String> taskIdSupplier()
    {
        return A2A_KAFKA_TASK_ID.get(this);
    }

    public Supplier<String> correlationIdSupplier()
    {
        return A2A_KAFKA_CORRELATION_ID.get(this);
    }

    private static LongFunction<String> decodeTaskIdSupplier(
        String value)
    {
        LongFunction<String> supplier = null;

        try
        {
            MethodType signature = MethodType.methodType(String.class, long.class);
            String[] parts = value.split("::");
            Class<?> ownerClass = Class.forName(parts[0]);
            String methodName = parts[1];
            MethodHandle method = MethodHandles.publicLookup().findStatic(ownerClass, methodName, signature);
            supplier = affinity ->
            {
                String taskId = null;
                try
                {
                    taskId = (String) method.invoke(affinity);
                }
                catch (Throwable ex)
                {
                    LangUtil.rethrowUnchecked(ex);
                }

                return taskId;
            };
        }
        catch (Throwable ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }

        return supplier;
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

    private static String newTaskId(
        long affinity)
    {
        final long leastSigBits = (RANDOM.nextLong() & 0xffffffff_00000000L) | (affinity & 0xffff_ffffL);
        final long mostSigBits = RANDOM.nextLong();
        return new UUID(mostSigBits, leastSigBits).toString();
    }

    private static String newCorrelationId()
    {
        return UUID.randomUUID().toString();
    }

    private static final SecureRandom RANDOM = new SecureRandom();
}
