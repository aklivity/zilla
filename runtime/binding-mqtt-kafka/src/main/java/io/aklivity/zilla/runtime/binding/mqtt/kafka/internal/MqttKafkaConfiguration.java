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

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.UUID;
import java.util.function.Supplier;

import org.agrona.LangUtil;

import io.aklivity.zilla.runtime.binding.mqtt.kafka.internal.types.MqttQoS;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.EngineConfiguration;

public class MqttKafkaConfiguration extends Configuration
{
    private static final ConfigurationDef MQTT_KAFKA_CONFIG;
    private static final String MQTT_SESSION_STATE_STORE_ENABLED = "zilla.binding.mqtt.session.state.store.enabled";
    private static final String KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX =
        "zilla.binding.kafka.cache.client.produce.key.headers.size.max";
    private static final int KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX_DEFAULT = 8192;
    public static final PropertyDef<StringSupplier> SESSION_ID;
    public static final PropertyDef<StringSupplier> WILL_ID;
    public static final PropertyDef<StringSupplier> LIFETIME_ID;
    public static final PropertyDef<StringSupplier> INSTANCE_ID;
    public static final BooleanPropertyDef WILL_AVAILABLE;
    public static final IntPropertyDef WILL_STREAM_RECONNECT_DELAY;
    public static final BooleanPropertyDef BOOTSTRAP_AVAILABLE;
    public static final IntPropertyDef BOOTSTRAP_STREAM_RECONNECT_DELAY;
    public static final IntPropertyDef PUBLISH_QOS_MAX;
    public static final BooleanPropertyDef SHARED_SUBSCRIPTION_AVAILABLE;
    public static final PropertyDef<String> KAFKA_GROUP_ID_PREFIX;
    public static final BooleanPropertyDef SESSION_STATE_STORE_ENABLED;
    public static final IntPropertyDef PRODUCE_KEY_HEADERS_SIZE_MAX;

    static
    {
        final ConfigurationDef config = new ConfigurationDef("zilla.binding.mqtt.kafka");
        SESSION_ID = config.property(StringSupplier.class, "session.id",
            MqttKafkaConfiguration::decodeStringSupplier, MqttKafkaConfiguration::defaultSessionId);
        WILL_ID = config.property(StringSupplier.class, "will.id",
            MqttKafkaConfiguration::decodeStringSupplier, MqttKafkaConfiguration::defaultWillId);
        LIFETIME_ID = config.property(StringSupplier.class, "lifetime.id",
            MqttKafkaConfiguration::decodeStringSupplier, MqttKafkaConfiguration::defaultLifetimeId);
        INSTANCE_ID = config.property(StringSupplier.class, "instance.id",
            MqttKafkaConfiguration::decodeStringSupplier, MqttKafkaConfiguration::defaultInstanceId);
        WILL_AVAILABLE = config.property("will.available", true);
        WILL_STREAM_RECONNECT_DELAY = config.property("will.stream.reconnect", 2);
        BOOTSTRAP_AVAILABLE = config.property("bootstrap.available", true);
        BOOTSTRAP_STREAM_RECONNECT_DELAY = config.property("bootstrap.stream.reconnect", 2);
        PUBLISH_QOS_MAX = config.property("publish.qos.max", 2);
        SHARED_SUBSCRIPTION_AVAILABLE = config.property("shared.subscription.available", true);
        KAFKA_GROUP_ID_PREFIX = config.property("group.id.prefix.format", "zilla:%s-%s");
        SESSION_STATE_STORE_ENABLED = config.property("session.state.store.enabled",
            MqttKafkaConfiguration::defaultSessionStateStoreEnabled);
        PRODUCE_KEY_HEADERS_SIZE_MAX = config.property("produce.key.headers.size.max",
            MqttKafkaConfiguration::defaultProduceKeyHeadersSizeMax);
        MQTT_KAFKA_CONFIG = config;
    }

    public MqttKafkaConfiguration(
        Configuration config)
    {
        super(MQTT_KAFKA_CONFIG, config);
    }

    @FunctionalInterface
    public interface StringSupplier extends Supplier<String>
    {
    }

    public Supplier<String> sessionId()
    {
        return SESSION_ID.get(this);
    }

    public Supplier<String> willId()
    {
        return WILL_ID.get(this);
    }

    public Supplier<String> lifetimeId()
    {
        return LIFETIME_ID.get(this);
    }

    public Supplier<String> instanceId()
    {
        return INSTANCE_ID.get(this);
    }

    public boolean willAvailable()
    {
        return WILL_AVAILABLE.get(this);
    }

    public int willStreamReconnectDelay()
    {
        return WILL_STREAM_RECONNECT_DELAY.getAsInt(this);
    }

    public boolean bootstrapAvailable()
    {
        return BOOTSTRAP_AVAILABLE.get(this);
    }

    public int bootstrapStreamReconnectDelay()
    {
        return BOOTSTRAP_STREAM_RECONNECT_DELAY.getAsInt(this);
    }

    public boolean sharedSubscriptionAvailable()
    {
        return SHARED_SUBSCRIPTION_AVAILABLE.get(this);
    }

    public MqttQoS publishQosMax()
    {
        return MqttQoS.valueOf(PUBLISH_QOS_MAX.getAsInt(this));
    }

    public String groupIdPrefixFormat()
    {
        return KAFKA_GROUP_ID_PREFIX.get(this);
    }

    public boolean sessionStateStoreEnabled()
    {
        return SESSION_STATE_STORE_ENABLED.get(this);
    }

    public int produceKeyHeadersSizeMax()
    {
        return PRODUCE_KEY_HEADERS_SIZE_MAX.getAsInt(this);
    }

    public String serviceHostname()
    {
        return EngineConfiguration.ENGINE_SERVICE_HOSTNAME.get(this);
    }

    private static int defaultProduceKeyHeadersSizeMax(
        Configuration config)
    {
        final Object configured = config.asMap().get(KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX);

        return configured != null
            ? Integer.parseInt(configured.toString())
            : KAFKA_CACHE_CLIENT_PRODUCE_KEY_HEADERS_SIZE_MAX_DEFAULT;
    }

    private static boolean defaultSessionStateStoreEnabled(
        Configuration config)
    {
        return Boolean.parseBoolean((String) config.asMap().get(MQTT_SESSION_STATE_STORE_ENABLED));
    }

    private static StringSupplier decodeStringSupplier(
        String fullyQualifiedMethodName)
    {
        StringSupplier supplier = null;

        try
        {
            MethodType signature = MethodType.methodType(String.class);
            String[] parts = fullyQualifiedMethodName.split("::");
            Class<?> ownerClass = Class.forName(parts[0]);
            String methodName = parts[1];
            MethodHandle method = MethodHandles.publicLookup().findStatic(ownerClass, methodName, signature);
            supplier = () ->
            {
                String value = null;
                try
                {
                    value = (String) method.invoke();
                }
                catch (Throwable ex)
                {
                    LangUtil.rethrowUnchecked(ex);
                }

                return value;
            };
        }
        catch (Throwable ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }

        return supplier;
    }

    private static String defaultInstanceId()
    {
        return String.format("%s-%s", "zilla", UUID.randomUUID());
    }

    private static String defaultSessionId()
    {
        return String.format("%s-%s", "zilla", UUID.randomUUID());
    }

    private static String defaultWillId()
    {
        return String.format("%s", UUID.randomUUID());
    }

    private static String defaultLifetimeId()
    {
        return String.format("%s", UUID.randomUUID());
    }
}
