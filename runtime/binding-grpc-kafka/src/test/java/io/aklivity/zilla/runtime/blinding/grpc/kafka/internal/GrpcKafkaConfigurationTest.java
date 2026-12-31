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
package io.aklivity.zilla.runtime.blinding.grpc.kafka.internal;

import static io.aklivity.zilla.runtime.binding.grpc.kafka.internal.GrpcKafkaConfiguration.PRODUCE_KEY_HEADERS_SIZE_MAX;
import static org.junit.Assert.assertEquals;

import java.util.Properties;

import org.junit.Test;

import io.aklivity.zilla.runtime.binding.grpc.kafka.internal.GrpcKafkaConfiguration;
import io.aklivity.zilla.runtime.engine.Configuration;

public class GrpcKafkaConfigurationTest
{
    public static final String PRODUCE_KEY_HEADERS_SIZE_MAX_NAME = "zilla.binding.grpc.kafka.produce.key.headers.size.max";
    public static final String KAFKA_PRODUCE_KEY_HEADERS_SIZE_MAX_NAME =
        "zilla.binding.kafka.cache.client.produce.key.headers.size.max";

    @Test
    public void shouldVerifyConstants() throws Exception
    {
        assertEquals(PRODUCE_KEY_HEADERS_SIZE_MAX.name(), PRODUCE_KEY_HEADERS_SIZE_MAX_NAME);
    }

    @Test
    public void shouldDefaultProduceKeyHeadersSizeMax() throws Exception
    {
        assertEquals(8192, new GrpcKafkaConfiguration(new Configuration()).produceKeyHeadersSizeMax());
    }

    @Test
    public void shouldDefaultProduceKeyHeadersSizeMaxFromKafkaProperty() throws Exception
    {
        final Properties properties = new Properties();
        properties.setProperty(KAFKA_PRODUCE_KEY_HEADERS_SIZE_MAX_NAME, "512");

        assertEquals(512, new GrpcKafkaConfiguration(new Configuration(properties)).produceKeyHeadersSizeMax());
    }
}
