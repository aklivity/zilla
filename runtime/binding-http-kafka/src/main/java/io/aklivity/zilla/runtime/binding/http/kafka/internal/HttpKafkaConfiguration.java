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
package io.aklivity.zilla.runtime.binding.http.kafka.internal;

import java.time.Duration;

import io.aklivity.zilla.runtime.engine.Configuration;

public class HttpKafkaConfiguration extends Configuration
{
    public static final PropertyDef<Duration> HTTP_KAFKA_WAIT_MAXIMUM;

    private static final ConfigurationDef HTTP_KAFKA_CONFIG;
    private static final String KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX =
        "zilla.binding.kafka.cache.client.produce.key.headers.size.max";
    private static final int KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX_DEFAULT = 8192;

    public static final IntPropertyDef PRODUCE_KEY_HEADERS_SIZE_MAX;

    static
    {
        final ConfigurationDef config = new ConfigurationDef("zilla.binding.http.kafka");
        HTTP_KAFKA_WAIT_MAXIMUM = config.property(Duration.class, "wait.maximum", (c, v) -> Duration.parse(v), "P36500D");
        PRODUCE_KEY_HEADERS_SIZE_MAX = config.property("produce.key.headers.size.max",
            HttpKafkaConfiguration::defaultProduceKeyHeadersSizeMax);
        HTTP_KAFKA_CONFIG = config;
    }

    public HttpKafkaConfiguration(
        Configuration config)
    {
        super(HTTP_KAFKA_CONFIG, config);
    }

    public Duration waitMaximum()
    {
        return HTTP_KAFKA_WAIT_MAXIMUM.get(this);
    }

    public int produceKeyHeadersSizeMax()
    {
        return PRODUCE_KEY_HEADERS_SIZE_MAX.getAsInt(this);
    }

    private static int defaultProduceKeyHeadersSizeMax(
        Configuration config)
    {
        final Object configured = config.asMap().get(KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX);

        return configured != null
            ? Integer.parseInt(configured.toString())
            : KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX_DEFAULT;
    }
}
