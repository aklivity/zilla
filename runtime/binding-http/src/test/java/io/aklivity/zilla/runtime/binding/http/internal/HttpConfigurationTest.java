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
package io.aklivity.zilla.runtime.binding.http.internal;

import static io.aklivity.zilla.runtime.binding.http.internal.HttpConfiguration.HTTP_CLIENT_BREAKER_CIRCUITS_MAXIMUM;
import static io.aklivity.zilla.runtime.binding.http.internal.HttpConfiguration.HTTP_CLIENT_BREAKER_COOLDOWN;
import static io.aklivity.zilla.runtime.binding.http.internal.HttpConfiguration.HTTP_CLIENT_BREAKER_FAILURE_THRESHOLD;
import static io.aklivity.zilla.runtime.binding.http.internal.HttpConfiguration.HTTP_CLIENT_BREAKER_RETRY_AFTER_MAXIMUM;
import static io.aklivity.zilla.runtime.binding.http.internal.HttpConfiguration.HTTP_CLIENT_RESPONSE_TIMEOUT;
import static io.aklivity.zilla.runtime.binding.http.internal.HttpConfiguration.HTTP_CONCURRENT_STREAMS;
import static io.aklivity.zilla.runtime.binding.http.internal.HttpConfiguration.HTTP_CONNECTION_WINDOW;
import static io.aklivity.zilla.runtime.binding.http.internal.HttpConfiguration.HTTP_MAXIMUM_CONNECTIONS;
import static io.aklivity.zilla.runtime.binding.http.internal.HttpConfiguration.HTTP_MAX_CONCURRENT_STREAMS_CLEANUP;
import static io.aklivity.zilla.runtime.binding.http.internal.HttpConfiguration.HTTP_MAX_FRAME_SIZE;
import static io.aklivity.zilla.runtime.binding.http.internal.HttpConfiguration.HTTP_MAX_HEADER_LIST_SIZE;
import static io.aklivity.zilla.runtime.binding.http.internal.HttpConfiguration.HTTP_SERVER_HEADER;
import static io.aklivity.zilla.runtime.binding.http.internal.HttpConfiguration.HTTP_SSE_INITIAL_COMMENT_ENABLED;
import static io.aklivity.zilla.runtime.binding.http.internal.HttpConfiguration.HTTP_SSE_MAXIMUM_IDLE_TIME;
import static io.aklivity.zilla.runtime.binding.http.internal.HttpConfiguration.HTTP_STREAMS_CLEANUP_DELAY;
import static io.aklivity.zilla.runtime.binding.http.internal.HttpConfiguration.HTTP_STREAM_INITIAL_WINDOW;
import static io.aklivity.zilla.runtime.binding.http.internal.HttpConfiguration.HTTP_USER_AGENT_HEADER;
import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_WORKER_CAPACITY_LIMIT;
import static org.junit.Assert.assertEquals;

import java.time.Duration;
import java.util.Properties;

import org.junit.Test;

import io.aklivity.zilla.runtime.engine.Configuration;

public class HttpConfigurationTest
{
    // needed by test annotations
    public static final String HTTP_MAXIMUM_CONNECTIONS_NAME = "zilla.binding.http.maximum.connections";
    public static final String HTTP_SERVER_HEADER_NAME = "zilla.binding.http.server.header";
    public static final String HTTP_USER_AGENT_HEADER_NAME = "zilla.binding.http.user.agent.header";
    public static final String HTTP_CONCURRENT_STREAMS_NAME = "zilla.binding.http.concurrent.streams";
    public static final String HTTP_STREAM_INITIAL_WINDOW_NAME = "zilla.binding.http.stream.initial.window";
    public static final String HTTP_CONNECTION_WINDOW_NAME = "zilla.binding.http.connection.window";
    public static final String HTTP_MAX_HEADER_LIST_SIZE_NAME = "zilla.binding.http.max.header.list.size";
    public static final String HTTP_MAX_FRAME_SIZE_NAME = "zilla.binding.http.max.frame.size";
    public static final String HTTP_MAX_CONCURRENT_STREAMS_CLEANUP_NAME = "zilla.binding.http.max.concurrent.streams.cleanup";
    public static final String HTTP_STREAMS_CLEANUP_DELAY_NAME = "zilla.binding.http.streams.cleanup.delay";
    public static final String HTTP_SSE_INITIAL_COMMENT_ENABLED_NAME =
        "zilla.binding.http.sse.initial.comment.enabled";
    public static final String HTTP_SSE_MAXIMUM_IDLE_TIME_NAME = "zilla.binding.http.sse.maximum.idle.time";
    public static final String HTTP_CLIENT_RESPONSE_TIMEOUT_NAME = "zilla.binding.http.client.response.timeout";
    public static final String HTTP_CLIENT_BREAKER_FAILURE_THRESHOLD_NAME = "zilla.binding.http.client.breaker.failure.threshold";
    public static final String HTTP_CLIENT_BREAKER_COOLDOWN_NAME = "zilla.binding.http.client.breaker.cooldown";
    public static final String HTTP_CLIENT_BREAKER_RETRY_AFTER_MAXIMUM_NAME =
        "zilla.binding.http.client.breaker.retry.after.maximum";
    public static final String HTTP_CLIENT_BREAKER_CIRCUITS_MAXIMUM_NAME = "zilla.binding.http.client.breaker.circuits.maximum";

    @Test
    public void shouldVerifyConstants() throws Exception
    {
        assertEquals(HTTP_MAXIMUM_CONNECTIONS.name(), HTTP_MAXIMUM_CONNECTIONS_NAME);
        assertEquals(HTTP_SERVER_HEADER.name(), HTTP_SERVER_HEADER_NAME);
        assertEquals(HTTP_USER_AGENT_HEADER.name(), HTTP_USER_AGENT_HEADER_NAME);
        assertEquals(HTTP_CONCURRENT_STREAMS.name(), HTTP_CONCURRENT_STREAMS_NAME);
        assertEquals(HTTP_STREAM_INITIAL_WINDOW.name(), HTTP_STREAM_INITIAL_WINDOW_NAME);
        assertEquals(HTTP_CONNECTION_WINDOW.name(), HTTP_CONNECTION_WINDOW_NAME);
        assertEquals(HTTP_MAX_HEADER_LIST_SIZE.name(), HTTP_MAX_HEADER_LIST_SIZE_NAME);
        assertEquals(HTTP_MAX_FRAME_SIZE.name(), HTTP_MAX_FRAME_SIZE_NAME);
        assertEquals(HTTP_MAX_CONCURRENT_STREAMS_CLEANUP.name(), HTTP_MAX_CONCURRENT_STREAMS_CLEANUP_NAME);
        assertEquals(HTTP_STREAMS_CLEANUP_DELAY.name(), HTTP_STREAMS_CLEANUP_DELAY_NAME);
        assertEquals(HTTP_SSE_INITIAL_COMMENT_ENABLED.name(), HTTP_SSE_INITIAL_COMMENT_ENABLED_NAME);
        assertEquals(HTTP_SSE_MAXIMUM_IDLE_TIME.name(), HTTP_SSE_MAXIMUM_IDLE_TIME_NAME);
        assertEquals(HTTP_CLIENT_RESPONSE_TIMEOUT.name(), HTTP_CLIENT_RESPONSE_TIMEOUT_NAME);
        assertEquals(HTTP_CLIENT_BREAKER_FAILURE_THRESHOLD.name(), HTTP_CLIENT_BREAKER_FAILURE_THRESHOLD_NAME);
        assertEquals(HTTP_CLIENT_BREAKER_COOLDOWN.name(), HTTP_CLIENT_BREAKER_COOLDOWN_NAME);
        assertEquals(HTTP_CLIENT_BREAKER_RETRY_AFTER_MAXIMUM.name(), HTTP_CLIENT_BREAKER_RETRY_AFTER_MAXIMUM_NAME);
        assertEquals(HTTP_CLIENT_BREAKER_CIRCUITS_MAXIMUM.name(), HTTP_CLIENT_BREAKER_CIRCUITS_MAXIMUM_NAME);
    }

    @Test
    public void shouldDefaultClientBreakerProperties() throws Exception
    {
        final HttpConfiguration config = new HttpConfiguration(new Configuration());

        assertEquals(Duration.ZERO, config.clientResponseTimeout());
        assertEquals(5, config.clientBreakerFailureThreshold());
        assertEquals(Duration.ofSeconds(30), config.clientBreakerCooldown());
        assertEquals(Duration.ofMinutes(1), config.clientBreakerRetryAfterMaximum());
        assertEquals(1024, config.clientBreakerCircuitsMaximum());
    }

    @Test
    public void shouldParseClientBreakerDurations() throws Exception
    {
        final Properties properties = new Properties();
        properties.setProperty(HTTP_CLIENT_BREAKER_FAILURE_THRESHOLD_NAME, "3");
        properties.setProperty(HTTP_CLIENT_BREAKER_COOLDOWN_NAME, "PT0.5S");
        properties.setProperty(HTTP_CLIENT_BREAKER_RETRY_AFTER_MAXIMUM_NAME, "PT2M");
        properties.setProperty(HTTP_CLIENT_BREAKER_CIRCUITS_MAXIMUM_NAME, "16");

        final HttpConfiguration config = new HttpConfiguration(new Configuration(properties));

        assertEquals(3, config.clientBreakerFailureThreshold());
        assertEquals(Duration.ofMillis(500), config.clientBreakerCooldown());
        assertEquals(Duration.ofMinutes(2), config.clientBreakerRetryAfterMaximum());
        assertEquals(16, config.clientBreakerCircuitsMaximum());
    }

    @Test
    public void shouldDefaultMaximumConnectionsToHalfWorkerCapacityLimit() throws Exception
    {
        final Properties properties = new Properties();
        properties.setProperty(ENGINE_WORKER_CAPACITY_LIMIT.name(), "4096");

        final HttpConfiguration config = new HttpConfiguration(new Configuration(properties));

        assertEquals(2048, config.maximumConnectionsPerOrigin());
    }

    @Test
    public void shouldDefaultMaximumConnectionsToAtLeastOne() throws Exception
    {
        final Properties properties = new Properties();
        properties.setProperty(ENGINE_WORKER_CAPACITY_LIMIT.name(), "1");

        final HttpConfiguration config = new HttpConfiguration(new Configuration(properties));

        assertEquals(1, config.maximumConnectionsPerOrigin());
    }

    @Test
    public void shouldHonorConfiguredMaximumConnections() throws Exception
    {
        final Properties properties = new Properties();
        properties.setProperty(ENGINE_WORKER_CAPACITY_LIMIT.name(), "4096");
        properties.setProperty(HTTP_MAXIMUM_CONNECTIONS_NAME, "5000");

        final HttpConfiguration config = new HttpConfiguration(new Configuration(properties));

        assertEquals(5000, config.maximumConnectionsPerOrigin());
    }

    @Test
    public void shouldDefaultToSseProperties() throws Exception
    {
        final Properties properties = new Properties();
        properties.setProperty("zilla.binding.sse.initial.comment.enabled", "true");
        properties.setProperty("zilla.binding.sse.maximum.idle.time", "7");

        final HttpConfiguration config = new HttpConfiguration(new Configuration(properties));

        assertEquals(true, config.sseInitialCommentEnabled());
        assertEquals(7, config.sseMaximumIdleTime());
    }

    @Test
    public void shouldOverrideSsePropertiesWithHttpSseProperties() throws Exception
    {
        final Properties properties = new Properties();
        properties.setProperty("zilla.binding.sse.maximum.idle.time", "7");
        properties.setProperty(HTTP_SSE_MAXIMUM_IDLE_TIME_NAME, "3");

        final HttpConfiguration config = new HttpConfiguration(new Configuration(properties));

        assertEquals(3, config.sseMaximumIdleTime());
    }
}
