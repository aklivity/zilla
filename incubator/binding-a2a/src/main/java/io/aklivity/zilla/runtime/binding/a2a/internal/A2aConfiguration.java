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
package io.aklivity.zilla.runtime.binding.a2a.internal;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.function.Supplier;

import org.agrona.LangUtil;

import io.aklivity.zilla.runtime.engine.Configuration;

public class A2aConfiguration extends Configuration
{
    private static final ConfigurationDef A2A_CONFIG;

    public static final PropertyDef<Duration> A2A_CACHE_LEASE_TTL;
    public static final PropertyDef<PushIdSupplier> A2A_PUSH_ID;
    public static final PropertyDef<Duration> A2A_PUSH_LEASE_TTL;
    public static final PropertyDef<Duration> A2A_PUSH_LEASE_RETRY;
    public static final PropertyDef<Duration> A2A_PUSH_GONE_TTL;
    public static final IntPropertyDef A2A_PUSH_DELIVERY_RETRIES;
    public static final PropertyDef<Duration> A2A_PUSH_DELIVERY_BACKOFF;

    static
    {
        final ConfigurationDef config = new ConfigurationDef("zilla.binding.a2a");
        A2A_CACHE_LEASE_TTL = config.property(Duration.class, "cache.lease.ttl",
            (c, v) -> Duration.parse(v), "PT30S");
        A2A_PUSH_LEASE_TTL = config.property(Duration.class, "push.lease.ttl",
            (c, v) -> Duration.parse(v), "PT30S");
        A2A_PUSH_LEASE_RETRY = config.property(Duration.class, "push.lease.retry",
            (c, v) -> Duration.parse(v), "PT0.1S");
        A2A_PUSH_ID = config.property(PushIdSupplier.class, "push.id",
            A2aConfiguration::decodePushIdSupplier, A2aConfiguration::newPushId);
        A2A_PUSH_GONE_TTL = config.property(Duration.class, "push.gone.ttl",
            (c, v) -> Duration.parse(v), "PT5M");
        A2A_PUSH_DELIVERY_RETRIES = config.property("push.delivery.retries", 2);
        A2A_PUSH_DELIVERY_BACKOFF = config.property(Duration.class, "push.delivery.backoff",
            (c, v) -> Duration.parse(v), "PT1S");
        A2A_CONFIG = config;
    }

    public A2aConfiguration(
        Configuration config)
    {
        super(A2A_CONFIG, config);
    }

    public Duration cacheLeaseTtl()
    {
        return A2A_CACHE_LEASE_TTL.get(this);
    }

    public Supplier<String> pushIdSupplier()
    {
        return A2A_PUSH_ID.get(this)::get;
    }

    public Duration pushLeaseTtl()
    {
        return A2A_PUSH_LEASE_TTL.get(this);
    }

    public Duration pushLeaseRetry()
    {
        return A2A_PUSH_LEASE_RETRY.get(this);
    }

    public Duration pushGoneTtl()
    {
        return A2A_PUSH_GONE_TTL.get(this);
    }

    public int pushDeliveryRetries()
    {
        return A2A_PUSH_DELIVERY_RETRIES.getAsInt(this);
    }

    public Duration pushDeliveryBackoff()
    {
        return A2A_PUSH_DELIVERY_BACKOFF.get(this);
    }

    @FunctionalInterface
    public interface PushIdSupplier
    {
        String get();
    }

    private static PushIdSupplier decodePushIdSupplier(
        String value)
    {
        PushIdSupplier supplier = null;

        try
        {
            MethodType signature = MethodType.methodType(String.class);
            String[] parts = value.split("::");
            Class<?> ownerClass = Class.forName(parts[0]);
            MethodHandle method = MethodHandles.publicLookup().findStatic(ownerClass, parts[1], signature);
            supplier = () ->
            {
                String id = null;
                try
                {
                    id = (String) method.invoke();
                }
                catch (Throwable ex)
                {
                    LangUtil.rethrowUnchecked(ex);
                }

                return id;
            };
        }
        catch (Throwable ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }

        return supplier;
    }

    private static String newPushId()
    {
        final byte[] bytes = new byte[16];
        PUSH_ID_RANDOM.nextBytes(bytes);
        return PUSH_ID_HEX.formatHex(bytes);
    }

    private static final SecureRandom PUSH_ID_RANDOM = new SecureRandom();
    private static final HexFormat PUSH_ID_HEX = HexFormat.of();
}
