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
import java.util.UUID;
import java.util.function.LongFunction;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;

import org.agrona.LangUtil;

import io.aklivity.zilla.runtime.engine.Configuration;

public class A2aConfiguration extends Configuration
{
    private static final ConfigurationDef A2A_CONFIG;

    public static final PropertyDef<Duration> A2A_CACHE_LEASE_TTL;
    public static final PropertyDef<Duration> A2A_CACHE_LEASE_RETRY;
    public static final PropertyDef<PushIdSupplier> A2A_PUSH_ID;
    public static final PropertyDef<Duration> A2A_PUSH_LEASE_TTL;
    public static final PropertyDef<Duration> A2A_PUSH_LEASE_RETRY;
    public static final PropertyDef<Duration> A2A_PUSH_GONE_TTL;
    public static final PropertyDef<Duration> A2A_PUSH_RECONNECT;
    public static final PropertyDef<Duration> A2A_PUSH_DELETE_TIMEOUT;
    public static final PropertyDef<Duration> A2A_PUSH_REBALANCE_INTERVAL;
    public static final IntPropertyDef A2A_PUSH_DELIVERY_RETRIES;
    public static final PropertyDef<Duration> A2A_PUSH_DELIVERY_BACKOFF;
    public static final PropertyDef<LongFunction<String>> A2A_AUTHORIZATION_REQUEST_ID;
    public static final PropertyDef<ToLongFunction<String>> A2A_AUTHORIZATION_REQUEST_ID_AFFINITY;
    public static final PropertyDef<Duration> A2A_AUTHORIZATION_TIMEOUT;

    static
    {
        final ConfigurationDef config = new ConfigurationDef("zilla.binding.a2a");
        A2A_CACHE_LEASE_TTL = config.property(Duration.class, "cache.lease.ttl",
            (c, v) -> Duration.parse(v), "PT30S");
        A2A_CACHE_LEASE_RETRY = config.property(Duration.class, "cache.lease.retry",
            (c, v) -> Duration.parse(v), "PT0.1S");
        A2A_PUSH_LEASE_TTL = config.property(Duration.class, "push.lease.ttl",
            (c, v) -> Duration.parse(v), "PT30S");
        A2A_PUSH_LEASE_RETRY = config.property(Duration.class, "push.lease.retry",
            (c, v) -> Duration.parse(v), "PT0.1S");
        A2A_PUSH_ID = config.property(PushIdSupplier.class, "push.id",
            A2aConfiguration::decodePushIdSupplier, A2aConfiguration::newPushId);
        A2A_PUSH_GONE_TTL = config.property(Duration.class, "push.gone.ttl",
            (c, v) -> Duration.parse(v), "PT5M");
        A2A_PUSH_RECONNECT = config.property(Duration.class, "push.reconnect",
            (c, v) -> Duration.parse(v), "PT30S");
        A2A_PUSH_DELETE_TIMEOUT = config.property(Duration.class, "push.delete.timeout",
            (c, v) -> Duration.parse(v), "PT30S");
        A2A_PUSH_REBALANCE_INTERVAL = config.property(Duration.class, "push.rebalance.interval",
            (c, v) -> Duration.parse(v), "PT60S");
        A2A_PUSH_DELIVERY_RETRIES = config.property("push.delivery.retries", 2);
        A2A_PUSH_DELIVERY_BACKOFF = config.property(Duration.class, "push.delivery.backoff",
            (c, v) -> Duration.parse(v), "PT1S");
        @SuppressWarnings("unchecked")
        final Class<LongFunction<String>> requestIdKind = (Class<LongFunction<String>>) (Class<?>) LongFunction.class;
        A2A_AUTHORIZATION_REQUEST_ID = config.property(requestIdKind, "authorization.request.id",
            A2aConfiguration::decodeAuthorizationRequestIdSupplier, A2aConfiguration::newAuthorizationRequestId);
        @SuppressWarnings("unchecked")
        final Class<ToLongFunction<String>> requestIdAffinityKind =
            (Class<ToLongFunction<String>>) (Class<?>) ToLongFunction.class;
        A2A_AUTHORIZATION_REQUEST_ID_AFFINITY = config.property(requestIdAffinityKind, "authorization.request.id.affinity",
            A2aConfiguration::decodeAuthorizationRequestIdAffinity, A2aConfiguration::defaultAuthorizationRequestIdAffinity);
        A2A_AUTHORIZATION_TIMEOUT = config.property(Duration.class, "authorization.timeout",
            (c, v) -> Duration.parse(v), "PT5M");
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

    public Duration cacheLeaseRetry()
    {
        return A2A_CACHE_LEASE_RETRY.get(this);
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

    public Duration pushDeleteTimeout()
    {
        return A2A_PUSH_DELETE_TIMEOUT.get(this);
    }

    public Duration pushReconnect()
    {
        return A2A_PUSH_RECONNECT.get(this);
    }

    public Duration pushRebalanceInterval()
    {
        return A2A_PUSH_REBALANCE_INTERVAL.get(this);
    }

    public int pushDeliveryRetries()
    {
        return A2A_PUSH_DELIVERY_RETRIES.getAsInt(this);
    }

    public Duration pushDeliveryBackoff()
    {
        return A2A_PUSH_DELIVERY_BACKOFF.get(this);
    }

    public LongFunction<String> authorizationRequestIdSupplier()
    {
        return A2A_AUTHORIZATION_REQUEST_ID.get(this);
    }

    public ToLongFunction<String> authorizationRequestIdAffinity()
    {
        return A2A_AUTHORIZATION_REQUEST_ID_AFFINITY.get(this);
    }

    public Duration authorizationTimeout()
    {
        return A2A_AUTHORIZATION_TIMEOUT.get(this);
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

    private static LongFunction<String> decodeAuthorizationRequestIdSupplier(
        String value)
    {
        LongFunction<String> supplier = null;

        try
        {
            MethodType signature = MethodType.methodType(String.class, long.class);
            String[] parts = value.split("::");
            Class<?> ownerClass = Class.forName(parts[0]);
            MethodHandle method = MethodHandles.publicLookup().findStatic(ownerClass, parts[1], signature);
            supplier = affinity ->
            {
                String id = null;
                try
                {
                    id = (String) method.invoke(affinity);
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

    private static String newAuthorizationRequestId(
        long affinity)
    {
        final long leastSigBits = (PUSH_ID_RANDOM.nextLong() & 0xffffffff_00000000L) | (affinity & 0xffff_ffffL);
        final long mostSigBits = PUSH_ID_RANDOM.nextLong();
        return new UUID(mostSigBits, leastSigBits).toString();
    }

    private static ToLongFunction<String> decodeAuthorizationRequestIdAffinity(
        String value)
    {
        ToLongFunction<String> extractor = null;

        try
        {
            MethodType signature = MethodType.methodType(long.class, String.class);
            String[] parts = value.split("::");
            Class<?> ownerClass = Class.forName(parts[0]);
            MethodHandle method = MethodHandles.publicLookup().findStatic(ownerClass, parts[1], signature);
            extractor = id ->
            {
                long affinity = 0L;
                try
                {
                    affinity = (long) method.invoke(id);
                }
                catch (Throwable ex)
                {
                    LangUtil.rethrowUnchecked(ex);
                }

                return affinity;
            };
        }
        catch (Throwable ex)
        {
            LangUtil.rethrowUnchecked(ex);
        }

        return extractor;
    }

    private static long defaultAuthorizationRequestIdAffinity(
        String id)
    {
        long affinity = 0L;
        for (int i = 28; i < 36; i++)
        {
            affinity = (affinity << 4) | Character.digit(id.charAt(i), 16);
        }
        return affinity;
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
