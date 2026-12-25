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

import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.CACHE_CLIENT_ID;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.CACHE_DIRECTORY;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.CACHE_RING_AT_MOST_ONCE_PERCENTAGE;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.CACHE_RING_CAPACITY;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.CACHE_RING_EDGE_PERCENTAGE;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.CACHE_SUBSCRIBE_QUEUE_CAPACITY;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.CACHE_UPSTREAM_PUBLISH_IDLE;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.CACHE_UPSTREAM_RETRY_DELAY;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.CACHE_UPSTREAM_RETRY_MAXIMUM;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.CLIENT_ID;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.CONNECT_TIMEOUT;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.INSTANCE_ID;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.KEEP_ALIVE_MAXIMUM;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.KEEP_ALIVE_MINIMUM;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.MAXIMUM_PACKET_SIZE;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.MAXIMUM_QOS;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.NO_LOCAL;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.PUBLISH_TIMEOUT;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.RETAIN_AVAILABLE;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.SESSION_LEASE;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.SESSION_RENEW;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.SESSION_STATE_STORE_ENABLED;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.SUBSCRIPTION_IDENTIFIERS;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.TOPIC_ALIAS_MAXIMUM;
import static io.aklivity.zilla.runtime.binding.mqtt.internal.MqttConfiguration.WILDCARD_SUBSCRIPTION;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Properties;

import org.junit.Test;

import io.aklivity.zilla.runtime.engine.Configuration;

public class MqttConfigurationTest
{
    public static final String PUBLISH_TIMEOUT_NAME = "zilla.binding.mqtt.publish.timeout";
    public static final String CONNECT_TIMEOUT_NAME = "zilla.binding.mqtt.connect.timeout";
    public static final String KEEP_ALIVE_MINIMUM_NAME = "zilla.binding.mqtt.keep.alive.minimum";
    public static final String KEEP_ALIVE_MAXIMUM_NAME = "zilla.binding.mqtt.keep.alive.maximum";
    public static final String MAXIMUM_PACKET_SIZE_NAME = "zilla.binding.mqtt.maximum.packet.size";
    public static final String MAXIMUM_QOS_NAME = "zilla.binding.mqtt.maximum.qos";
    public static final String PUBLISH_QOS_MAX_NAME = "zilla.binding.mqtt.publish.qos.max";
    public static final String RETAIN_AVAILABLE_NAME = "zilla.binding.mqtt.retain.available";
    public static final String TOPIC_ALIAS_MAXIMUM_NAME = "zilla.binding.mqtt.topic.alias.maximum";
    public static final String WILDCARD_SUBSCRIPTION_AVAILABLE_NAME = "zilla.binding.mqtt.wildcard.subscription.available";
    public static final String SUBSCRIPTION_IDENTIFIERS_AVAILABLE_NAME = "zilla.binding.mqtt.subscription.identifiers.available";
    public static final String NO_LOCAL_NAME = "zilla.binding.mqtt.no.local";
    public static final String CLIENT_ID_NAME = "zilla.binding.mqtt.client.id";
    public static final String CACHE_CLIENT_ID_NAME = "zilla.binding.mqtt.cache.client.id";
    public static final String CACHE_DIRECTORY_NAME = "zilla.binding.mqtt.cache.directory";
    public static final String CACHE_RING_CAPACITY_NAME = "zilla.binding.mqtt.cache.ring.capacity";
    public static final String CACHE_RING_AT_MOST_ONCE_PERCENTAGE_NAME = "zilla.binding.mqtt.cache.ring.at.most.once.percentage";
    public static final String CACHE_RING_EDGE_PERCENTAGE_NAME = "zilla.binding.mqtt.cache.ring.edge.percentage";
    public static final String CACHE_SUBSCRIBE_QUEUE_CAPACITY_NAME = "zilla.binding.mqtt.cache.subscribe.queue.capacity";
    public static final String CACHE_UPSTREAM_PUBLISH_IDLE_NAME = "zilla.binding.mqtt.cache.upstream.publish.idle";
    public static final String CACHE_UPSTREAM_RETRY_DELAY_NAME = "zilla.binding.mqtt.cache.upstream.retry.delay";
    public static final String CACHE_UPSTREAM_RETRY_MAXIMUM_NAME = "zilla.binding.mqtt.cache.upstream.retry.maximum";
    public static final String INSTANCE_ID_NAME = "zilla.binding.mqtt.instance.id";
    public static final String SESSION_LEASE_NAME = "zilla.binding.mqtt.session.lease";
    public static final String SESSION_RENEW_NAME = "zilla.binding.mqtt.session.renew";
    public static final String SESSION_STATE_STORE_ENABLED_NAME = "zilla.binding.mqtt.session.state.store.enabled";

    @Test
    public void shouldVerifyConstants()
    {
        assertEquals(PUBLISH_TIMEOUT.name(), PUBLISH_TIMEOUT_NAME);
        assertEquals(CONNECT_TIMEOUT.name(), CONNECT_TIMEOUT_NAME);
        assertEquals(KEEP_ALIVE_MINIMUM.name(), KEEP_ALIVE_MINIMUM_NAME);
        assertEquals(KEEP_ALIVE_MAXIMUM.name(), KEEP_ALIVE_MAXIMUM_NAME);
        assertEquals(MAXIMUM_PACKET_SIZE.name(), MAXIMUM_PACKET_SIZE_NAME);
        assertEquals(MAXIMUM_QOS.name(), MAXIMUM_QOS_NAME);
        assertEquals(RETAIN_AVAILABLE.name(), RETAIN_AVAILABLE_NAME);
        assertEquals(TOPIC_ALIAS_MAXIMUM.name(), TOPIC_ALIAS_MAXIMUM_NAME);
        assertEquals(WILDCARD_SUBSCRIPTION.name(), WILDCARD_SUBSCRIPTION_AVAILABLE_NAME);
        assertEquals(SUBSCRIPTION_IDENTIFIERS.name(), SUBSCRIPTION_IDENTIFIERS_AVAILABLE_NAME);
        assertEquals(NO_LOCAL.name(), NO_LOCAL_NAME);
        assertEquals(CLIENT_ID.name(), CLIENT_ID_NAME);
        assertEquals(CACHE_CLIENT_ID.name(), CACHE_CLIENT_ID_NAME);
        assertEquals(CACHE_DIRECTORY.name(), CACHE_DIRECTORY_NAME);
        assertEquals(CACHE_RING_CAPACITY.name(), CACHE_RING_CAPACITY_NAME);
        assertEquals(CACHE_RING_AT_MOST_ONCE_PERCENTAGE.name(), CACHE_RING_AT_MOST_ONCE_PERCENTAGE_NAME);
        assertEquals(CACHE_RING_EDGE_PERCENTAGE.name(), CACHE_RING_EDGE_PERCENTAGE_NAME);
        assertEquals(CACHE_SUBSCRIBE_QUEUE_CAPACITY.name(), CACHE_SUBSCRIBE_QUEUE_CAPACITY_NAME);
        assertEquals(CACHE_UPSTREAM_PUBLISH_IDLE.name(), CACHE_UPSTREAM_PUBLISH_IDLE_NAME);
        assertEquals(CACHE_UPSTREAM_RETRY_DELAY.name(), CACHE_UPSTREAM_RETRY_DELAY_NAME);
        assertEquals(CACHE_UPSTREAM_RETRY_MAXIMUM.name(), CACHE_UPSTREAM_RETRY_MAXIMUM_NAME);
        assertEquals(INSTANCE_ID.name(), INSTANCE_ID_NAME);
        assertEquals(SESSION_LEASE.name(), SESSION_LEASE_NAME);
        assertEquals(SESSION_RENEW.name(), SESSION_RENEW_NAME);
        assertEquals(SESSION_STATE_STORE_ENABLED.name(), SESSION_STATE_STORE_ENABLED_NAME);
    }

    @Test
    public void shouldDefaultMaximumQosToExactlyOnce()
    {
        MqttConfiguration configuration = new MqttConfiguration(new Configuration());

        assertEquals(2, configuration.maximumQos());
    }

    @Test
    public void shouldDefaultSessionStateStoreEnabledToFalse()
    {
        MqttConfiguration configuration = new MqttConfiguration(new Configuration());

        assertFalse(configuration.sessionStateStoreEnabled());
    }

    @Test
    public void shouldEnableSessionStateStore()
    {
        Properties properties = new Properties();
        properties.setProperty(SESSION_STATE_STORE_ENABLED_NAME, "true");
        MqttConfiguration configuration = new MqttConfiguration(new Configuration(properties));

        assertTrue(configuration.sessionStateStoreEnabled());
    }
}
