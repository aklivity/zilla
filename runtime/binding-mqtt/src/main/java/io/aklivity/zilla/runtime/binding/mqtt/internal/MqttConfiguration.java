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

import static io.aklivity.zilla.runtime.engine.EngineConfiguration.ENGINE_CACHE_DIRECTORY;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.agrona.LangUtil;

import io.aklivity.zilla.runtime.binding.mqtt.internal.types.MqttQoS;
import io.aklivity.zilla.runtime.engine.Configuration;
import io.aklivity.zilla.runtime.engine.EngineConfiguration;

public class MqttConfiguration extends Configuration
{
    private static final ConfigurationDef MQTT_CONFIG;
    public static final LongPropertyDef CONNECT_TIMEOUT;
    public static final LongPropertyDef CONNACK_TIMEOUT;
    public static final LongPropertyDef PUBLISH_TIMEOUT;
    public static final ShortPropertyDef KEEP_ALIVE_MINIMUM;
    public static final ShortPropertyDef KEEP_ALIVE_MAXIMUM;
    public static final IntPropertyDef MAXIMUM_PACKET_SIZE;
    public static final BytePropertyDef MAXIMUM_QOS;
    public static final BooleanPropertyDef RETAIN_AVAILABLE;
    public static final ShortPropertyDef TOPIC_ALIAS_MAXIMUM;
    public static final BooleanPropertyDef WILDCARD_SUBSCRIPTION;
    public static final BooleanPropertyDef SUBSCRIPTION_IDENTIFIERS;
    public static final BooleanPropertyDef NO_LOCAL;
    public static final BooleanPropertyDef SESSION_STATE_STORE_ENABLED;
    public static final PropertyDef<String> CLIENT_ID;
    public static final PropertyDef<String> CACHE_CLIENT_ID;
    public static final PropertyDef<Path> CACHE_DIRECTORY;
    public static final IntPropertyDef CACHE_RING_CAPACITY;
    public static final IntPropertyDef CACHE_RING_AT_MOST_ONCE_PERCENTAGE;
    public static final IntPropertyDef CACHE_RING_EDGE_PERCENTAGE;
    public static final IntPropertyDef CACHE_SUBSCRIBE_QUEUE_CAPACITY;
    public static final PropertyDef<Duration> CACHE_UPSTREAM_RETRY_DELAY;
    public static final IntPropertyDef CACHE_UPSTREAM_RETRY_MAXIMUM;
    public static final PropertyDef<Duration> CACHE_UPSTREAM_PUBLISH_IDLE;
    public static final PropertyDef<MqttQoS> PUBLISH_QOS_MAX;
    public static final PropertyDef<StringSupplier> INSTANCE_ID;
    public static final PropertyDef<Duration> SESSION_LEASE;
    public static final PropertyDef<Duration> SESSION_RENEW;

    static
    {
        final ConfigurationDef config = new ConfigurationDef("zilla.binding.mqtt");
        PUBLISH_TIMEOUT = config.property("publish.timeout", TimeUnit.MINUTES.toSeconds(2));
        CONNECT_TIMEOUT = config.property("connect.timeout", TimeUnit.SECONDS.toSeconds(3));
        CONNACK_TIMEOUT = config.property("connack.timeout", TimeUnit.SECONDS.toSeconds(3));
        KEEP_ALIVE_MINIMUM = config.property("keep.alive.minimum", (short) 60);
        KEEP_ALIVE_MAXIMUM = config.property("keep.alive.maximum", (short) 1000);
        MAXIMUM_PACKET_SIZE = config.property("maximum.packet.size", Integer.MAX_VALUE);
        MAXIMUM_QOS = config.property("maximum.qos", (byte) 2);
        RETAIN_AVAILABLE = config.property("retain.available", true);
        TOPIC_ALIAS_MAXIMUM = config.property("topic.alias.maximum", (short) 0);
        WILDCARD_SUBSCRIPTION = config.property("wildcard.subscription.available", true);
        SUBSCRIPTION_IDENTIFIERS = config.property("subscription.identifiers.available", true);
        NO_LOCAL = config.property("no.local", true);
        SESSION_STATE_STORE_ENABLED = config.property("session.state.store.enabled", false);
        CLIENT_ID = config.property("client.id");
        CACHE_CLIENT_ID = config.property("cache.client.id");
        CACHE_DIRECTORY = config.property(Path.class, "cache.directory", MqttConfiguration::cacheDirectory, MqttBinding.NAME);
        CACHE_RING_CAPACITY = config.property("cache.ring.capacity", 16 * 1024 * 1024);
        CACHE_RING_AT_MOST_ONCE_PERCENTAGE = config.property("cache.ring.at.most.once.percentage", 25);
        CACHE_RING_EDGE_PERCENTAGE = config.property("cache.ring.edge.percentage", 25);
        CACHE_SUBSCRIBE_QUEUE_CAPACITY = config.property("cache.subscribe.queue.capacity", 1024 * 1024);
        CACHE_UPSTREAM_RETRY_DELAY = config.property(Duration.class, "cache.upstream.retry.delay",
            (c, v) -> Duration.parse(v), "PT1S");
        CACHE_UPSTREAM_RETRY_MAXIMUM = config.property("cache.upstream.retry.maximum", 5);
        CACHE_UPSTREAM_PUBLISH_IDLE = config.property(Duration.class, "cache.upstream.publish.idle",
            (c, v) -> Duration.parse(v), "PT60S");
        PUBLISH_QOS_MAX = config.property(MqttQoS.class, "publish.qos.max",
            MqttConfiguration::decodePublishQosMax, MqttQoS.EXACTLY_ONCE);
        INSTANCE_ID = config.property(StringSupplier.class, "instance.id",
            MqttConfiguration::decodeStringSupplier, MqttConfiguration::defaultInstanceId);
        SESSION_LEASE = config.property(Duration.class, "session.lease",
            (c, v) -> Duration.parse(v), "PT30S");
        SESSION_RENEW = config.property(Duration.class, "session.renew",
            (c, v) -> Duration.parse(v), "PT10S");
        MQTT_CONFIG = config;
    }

    @FunctionalInterface
    public interface StringSupplier extends Supplier<String>
    {
    }

    public MqttConfiguration(
        Configuration config)
    {
        super(MQTT_CONFIG, config);
    }

    public long publishTimeout()
    {
        return PUBLISH_TIMEOUT.get(this);
    }

    public long connectTimeout()
    {
        return CONNECT_TIMEOUT.get(this);
    }

    public long connackTimeout()
    {
        return CONNACK_TIMEOUT.get(this);
    }

    public boolean retainAvailable()
    {
        return RETAIN_AVAILABLE.get(this);
    }

    public short keepAliveMinimum()
    {
        return KEEP_ALIVE_MINIMUM.get(this);
    }

    public short keepAliveMaximum()
    {
        return KEEP_ALIVE_MAXIMUM.get(this);
    }

    public int maximumPacketSize()
    {
        return MAXIMUM_PACKET_SIZE.get(this);
    }

    public byte maximumQos()
    {
        return MAXIMUM_QOS.get(this);
    }

    public short topicAliasMaximum()
    {
        return TOPIC_ALIAS_MAXIMUM.get(this);
    }

    public boolean noLocal()
    {
        return NO_LOCAL.get(this);
    }

    public boolean sessionStateStoreEnabled()
    {
        return SESSION_STATE_STORE_ENABLED.get(this);
    }

    public String clientId()
    {
        return CLIENT_ID.get(this);
    }

    public String cacheClientId()
    {
        return CACHE_CLIENT_ID.get(this);
    }

    public Path cacheDirectory()
    {
        return CACHE_DIRECTORY.get(this);
    }

    public int cacheRingCapacity()
    {
        return CACHE_RING_CAPACITY.get(this);
    }

    public int cacheRingAtMostOnceCapacity()
    {
        return (int) ((long) cacheRingCapacity() * CACHE_RING_AT_MOST_ONCE_PERCENTAGE.get(this) / 100L);
    }

    public int cacheSubscribeQueueCapacity()
    {
        return CACHE_SUBSCRIBE_QUEUE_CAPACITY.get(this);
    }

    public Duration cacheUpstreamRetryDelay()
    {
        return CACHE_UPSTREAM_RETRY_DELAY.get(this);
    }

    public Duration cacheUpstreamPublishIdle()
    {
        return CACHE_UPSTREAM_PUBLISH_IDLE.get(this);
    }

    public int cacheUpstreamRetryMaximum()
    {
        return CACHE_UPSTREAM_RETRY_MAXIMUM.get(this);
    }

    public int cacheEdgeCapacity()
    {
        return (int) ((long) cacheRingCapacity() * CACHE_RING_EDGE_PERCENTAGE.get(this) / 100L);
    }

    public int cacheBacklogCapacity()
    {
        return cacheRingCapacity() - cacheRingAtMostOnceCapacity();
    }

    public MqttQoS publishQosMax()
    {
        return PUBLISH_QOS_MAX.get(this);
    }

    public Supplier<String> instanceId()
    {
        return INSTANCE_ID.get(this);
    }

    public Duration sessionLease()
    {
        return SESSION_LEASE.get(this);
    }

    public Duration sessionRenew()
    {
        return SESSION_RENEW.get(this);
    }

    public String serviceHostname()
    {
        return EngineConfiguration.ENGINE_SERVICE_HOSTNAME.get(this);
    }

    private static MqttQoS decodePublishQosMax(
        String value)
    {
        return MqttQoS.valueOf(value.toUpperCase());
    }

    private static Path cacheDirectory(
        Configuration config,
        String cacheDirectory)
    {
        return ENGINE_CACHE_DIRECTORY.get(config).resolve(cacheDirectory);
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
}
