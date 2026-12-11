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

import static io.aklivity.zilla.runtime.binding.a2a.internal.A2aConfiguration.A2A_CACHE_LEASE_TTL;
import static io.aklivity.zilla.runtime.binding.a2a.internal.A2aConfiguration.A2A_PUSH_DELIVERY_BACKOFF;
import static io.aklivity.zilla.runtime.binding.a2a.internal.A2aConfiguration.A2A_PUSH_DELIVERY_RETRIES;
import static io.aklivity.zilla.runtime.binding.a2a.internal.A2aConfiguration.A2A_PUSH_GONE_TTL;
import static io.aklivity.zilla.runtime.binding.a2a.internal.A2aConfiguration.A2A_PUSH_ID;
import static io.aklivity.zilla.runtime.binding.a2a.internal.A2aConfiguration.A2A_PUSH_LEASE_TTL;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;

import java.time.Duration;

import org.junit.Test;

import io.aklivity.zilla.runtime.engine.Configuration;

public class A2aConfigurationTest
{
    @Test
    public void shouldVerifyConstants()
    {
        assertThat(A2A_CACHE_LEASE_TTL.name(), equalTo("zilla.binding.a2a.cache.lease.ttl"));
        assertThat(A2A_PUSH_DELIVERY_RETRIES.name(), equalTo("zilla.binding.a2a.push.delivery.retries"));
        assertThat(A2A_PUSH_DELIVERY_BACKOFF.name(), equalTo("zilla.binding.a2a.push.delivery.backoff"));
    }

    public static final String A2A_PUSH_ID_NAME = "zilla.binding.a2a.push.id";

    @Test
    public void shouldVerifyPushConstants()
    {
        assertThat(A2A_PUSH_ID.name(), equalTo(A2A_PUSH_ID_NAME));
        assertThat(A2A_PUSH_LEASE_TTL.name(), equalTo("zilla.binding.a2a.push.lease.ttl"));
        assertThat(A2A_PUSH_GONE_TTL.name(), equalTo("zilla.binding.a2a.push.gone.ttl"));
    }

    @Test
    public void shouldDefaultPushLeaseTtl()
    {
        assertThat(new A2aConfiguration(new Configuration()).pushLeaseTtl(), equalTo(Duration.ofSeconds(30)));
    }

    @Test
    public void shouldDefaultPushGoneTtl()
    {
        assertThat(new A2aConfiguration(new Configuration()).pushGoneTtl(), equalTo(Duration.ofMinutes(5)));
    }

    @Test
    public void shouldDefaultPushIdRandom()
    {
        final A2aConfiguration configuration = new A2aConfiguration(new Configuration());

        final String first = configuration.pushIdSupplier().get();
        final String second = configuration.pushIdSupplier().get();

        assertThat(first.length(), equalTo(32));
        assertThat(first.equals(second), equalTo(false));
    }

    @Test
    public void shouldDefaultPushDelivery()
    {
        final A2aConfiguration configuration = new A2aConfiguration(new Configuration());

        assertThat(configuration.pushDeliveryRetries(), equalTo(2));
        assertThat(configuration.pushDeliveryBackoff(), equalTo(Duration.ofSeconds(1)));
    }

    @Test
    public void shouldDefaultCacheLeaseTtl()
    {
        assertThat(new A2aConfiguration(new Configuration()).cacheLeaseTtl(), equalTo(Duration.ofSeconds(30)));
    }
}
