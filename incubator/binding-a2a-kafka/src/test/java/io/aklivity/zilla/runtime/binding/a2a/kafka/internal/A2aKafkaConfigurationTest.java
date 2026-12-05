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

import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.A2aKafkaConfiguration.A2A_KAFKA_CORRELATION_ID;
import static io.aklivity.zilla.runtime.binding.a2a.kafka.internal.A2aKafkaConfiguration.A2A_KAFKA_TASK_ID;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;

import java.util.Properties;

import org.junit.Test;

import io.aklivity.zilla.runtime.engine.Configuration;

public class A2aKafkaConfigurationTest
{
    public static final String A2A_KAFKA_TASK_ID_NAME = "zilla.binding.a2a.kafka.task.id";
    public static final String A2A_KAFKA_CORRELATION_ID_NAME = "zilla.binding.a2a.kafka.correlation.id";

    @Test
    public void shouldVerifyConstants() throws Exception
    {
        assertEquals(A2A_KAFKA_TASK_ID.name(), A2A_KAFKA_TASK_ID_NAME);
        assertEquals(A2A_KAFKA_CORRELATION_ID.name(), A2A_KAFKA_CORRELATION_ID_NAME);
    }

    public static String taskId(
        long affinity)
    {
        return "task-" + affinity;
    }

    public static String correlationId()
    {
        return "correlation-1";
    }

    @Test
    public void shouldDefaultIdSuppliers() throws Exception
    {
        final A2aKafkaConfiguration config = new A2aKafkaConfiguration();

        assertNotNull(config.taskIdSupplier().apply(0x1234L));
        assertNotNull(config.correlationIdSupplier().get());
        assertNotEquals(config.correlationIdSupplier().get(), config.correlationIdSupplier().get());
    }

    @Test
    public void shouldDecodeIdSupplierReferences() throws Exception
    {
        final Properties properties = new Properties();
        properties.setProperty(A2A_KAFKA_TASK_ID_NAME, "%s::taskId".formatted(A2aKafkaConfigurationTest.class.getName()));
        properties.setProperty(A2A_KAFKA_CORRELATION_ID_NAME,
            "%s::correlationId".formatted(A2aKafkaConfigurationTest.class.getName()));
        final A2aKafkaConfiguration config = new A2aKafkaConfiguration(new Configuration(properties));

        assertEquals("task-7", config.taskIdSupplier().apply(7L));
        assertEquals("correlation-1", config.correlationIdSupplier().get());
    }

    @Test(expected = Throwable.class)
    public void shouldRejectUnresolvableTaskIdSupplierReference() throws Exception
    {
        final Properties properties = new Properties();
        properties.setProperty(A2A_KAFKA_TASK_ID_NAME, "not-a-valid-reference");

        new A2aKafkaConfiguration(new Configuration(properties)).taskIdSupplier();
    }

    @Test(expected = Throwable.class)
    public void shouldRejectUnresolvableCorrelationIdSupplierReference() throws Exception
    {
        final Properties properties = new Properties();
        properties.setProperty(A2A_KAFKA_CORRELATION_ID_NAME, "not-a-valid-reference");

        new A2aKafkaConfiguration(new Configuration(properties)).correlationIdSupplier();
    }
}
