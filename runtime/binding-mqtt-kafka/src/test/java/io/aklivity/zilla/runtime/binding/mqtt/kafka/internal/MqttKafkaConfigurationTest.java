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
package io.aklivity.zilla.runtime.binding.mqtt.kafka.internal;


import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfiguration.BOOTSTRAP_AVAILABLE;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfiguration.BOOTSTRAP_STREAM_RECONNECT_DELAY;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfiguration.INSTANCE_ID;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfiguration.LIFETIME_ID;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfiguration.PRODUCE_KEY_HEADERS_SIZE_MAX;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfiguration.PUBLISH_QOS_MAX;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfiguration.SESSION_ID;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfiguration.SESSION_STATE_STORE_ENABLED;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfiguration.SHARED_SUBSCRIPTION_AVAILABLE;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfiguration.WILL_AVAILABLE;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfiguration.WILL_ID;
import static io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.MqttKafkaConfiguration.WILL_STREAM_RECONNECT_DELAY;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Properties;

import org.junit.Test;

import io.aklivity.zilla.runtime.engine.Configuration;

public class MqttKafkaConfigurationTest
{
    public static final String WILL_AVAILABLE_NAME = "zilla.binding.mqtt.kafka.will.available";
    public static final String WILL_STREAM_RECONNECT_DELAY_NAME = "zilla.binding.mqtt.kafka.will.stream.reconnect";
    public static final String BOOTSTRAP_AVAILABLE_NAME = "zilla.binding.mqtt.kafka.bootstrap.available";
    public static final String BOOTSTRAP_STREAM_RECONNECT_DELAY_NAME = "zilla.binding.mqtt.kafka.bootstrap.stream.reconnect";
    public static final String SHARED_SUBSCRIPTION_AVAILABLE_NAME =
        "zilla.binding.mqtt.kafka.shared.subscription.available";
    public static final String PUBLISH_MAX_QOS_NAME = "zilla.binding.mqtt.kafka.publish.qos.max";
    public static final String SESSION_ID_NAME = "zilla.binding.mqtt.kafka.session.id";
    public static final String WILL_ID_NAME = "zilla.binding.mqtt.kafka.will.id";
    public static final String LIFETIME_ID_NAME = "zilla.binding.mqtt.kafka.lifetime.id";
    public static final String INSTANCE_ID_NAME = "zilla.binding.mqtt.kafka.instance.id";
    public static final String SESSION_STATE_STORE_ENABLED_NAME = "zilla.binding.mqtt.kafka.session.state.store.enabled";
    public static final String PRODUCE_KEY_HEADERS_SIZE_MAX_NAME = "zilla.binding.mqtt.kafka.produce.key.headers.size.max";
    public static final String KAFKA_PRODUCE_KEY_HEADERS_SIZE_MAX_NAME =
        "zilla.binding.kafka.cache.client.produce.key.headers.size.max";
    public static final String MQTT_SESSION_STATE_STORE_ENABLED_NAME = "zilla.binding.mqtt.session.state.store.enabled";

    @Test
    public void shouldVerifyConstants()
    {
        assertEquals(WILL_AVAILABLE.name(), WILL_AVAILABLE_NAME);
        assertEquals(WILL_STREAM_RECONNECT_DELAY.name(), WILL_STREAM_RECONNECT_DELAY_NAME);
        assertEquals(BOOTSTRAP_AVAILABLE.name(), BOOTSTRAP_AVAILABLE_NAME);
        assertEquals(BOOTSTRAP_STREAM_RECONNECT_DELAY.name(), BOOTSTRAP_STREAM_RECONNECT_DELAY_NAME);
        assertEquals(SESSION_ID.name(), SESSION_ID_NAME);
        assertEquals(WILL_ID.name(), WILL_ID_NAME);
        assertEquals(LIFETIME_ID.name(), LIFETIME_ID_NAME);
        assertEquals(INSTANCE_ID.name(), INSTANCE_ID_NAME);
        assertEquals(PUBLISH_QOS_MAX.name(), PUBLISH_MAX_QOS_NAME);
        assertEquals(SHARED_SUBSCRIPTION_AVAILABLE.name(), SHARED_SUBSCRIPTION_AVAILABLE_NAME);
        assertEquals(SESSION_STATE_STORE_ENABLED.name(), SESSION_STATE_STORE_ENABLED_NAME);
        assertEquals(PRODUCE_KEY_HEADERS_SIZE_MAX.name(), PRODUCE_KEY_HEADERS_SIZE_MAX_NAME);
    }

    @Test
    public void shouldDefaultSessionStateStoreEnabledToFalse()
    {
        MqttKafkaConfiguration config = new MqttKafkaConfiguration(new Configuration(new Properties()));

        assertFalse(config.sessionStateStoreEnabled());
    }

    @Test
    public void shouldDefaultSessionStateStoreEnabledFromMqttBinding()
    {
        Properties properties = new Properties();
        properties.setProperty(MQTT_SESSION_STATE_STORE_ENABLED_NAME, "true");
        MqttKafkaConfiguration config = new MqttKafkaConfiguration(new Configuration(properties));

        assertTrue(config.sessionStateStoreEnabled());
    }

    @Test
    public void shouldDisableSessionStateStoreOverridingMqttBinding()
    {
        Properties properties = new Properties();
        properties.setProperty(MQTT_SESSION_STATE_STORE_ENABLED_NAME, "true");
        properties.setProperty(SESSION_STATE_STORE_ENABLED_NAME, "false");
        MqttKafkaConfiguration config = new MqttKafkaConfiguration(new Configuration(properties));

        assertFalse(config.sessionStateStoreEnabled());
    }

    @Test
    public void shouldEnableSessionStateStoreOverridingMqttBinding()
    {
        Properties properties = new Properties();
        properties.setProperty(SESSION_STATE_STORE_ENABLED_NAME, "true");
        MqttKafkaConfiguration config = new MqttKafkaConfiguration(new Configuration(properties));

        assertTrue(config.sessionStateStoreEnabled());
    }

    @Test
    public void shouldDefaultSharedSubscriptionAvailable()
    {
        MqttKafkaConfiguration config = new MqttKafkaConfiguration(new Configuration(new Properties()));

        assertTrue(config.sharedSubscriptionAvailable());
    }

    @Test
    public void shouldDisableSharedSubscriptionAvailable()
    {
        Properties properties = new Properties();
        properties.setProperty(SHARED_SUBSCRIPTION_AVAILABLE_NAME, "false");
        MqttKafkaConfiguration config = new MqttKafkaConfiguration(new Configuration(properties));

        assertFalse(config.sharedSubscriptionAvailable());
    }

    @Test
    public void shouldResolveServiceHostnameFromEngineConfiguration()
    {
        Properties properties = new Properties();
        properties.setProperty("zilla.engine.service.hostname", "mqtt-node-1.example.com");
        MqttKafkaConfiguration config = new MqttKafkaConfiguration(new Configuration(properties));

        assertEquals("mqtt-node-1.example.com", config.serviceHostname());
    }

    @Test
    public void shouldDefaultServiceHostnameWhenUnset()
    {
        MqttKafkaConfiguration config = new MqttKafkaConfiguration(new Configuration(new Properties()));

        assertNull(config.serviceHostname());
    }
}
