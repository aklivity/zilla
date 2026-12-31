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
package io.aklivity.zilla.config.limit.rate.internal;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.instanceOf;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.Assert.assertEquals;

import jakarta.json.Json;
import jakarta.json.JsonObject;

import org.junit.Test;

import io.aklivity.zilla.config.limit.rate.RateOptionsConfig;
import io.aklivity.zilla.config.limit.rate.RatePeriod;

public class RateOptionsConfigAdapterTest
{
    private final RateOptionsConfigAdapter adapter = new RateOptionsConfigAdapter();

    @Test
    public void shouldReadAndWriteTiers()
    {
        final JsonObject object = Json.createObjectBuilder()
            .add("tier", "${guarded.attributes.plan}")
            .add("tiers", Json.createObjectBuilder()
                .add("silver", "1MB")
                .add("gold", "unlimited"))
            .add("period", "minute")
            .build();

        final RateOptionsConfig options = (RateOptionsConfig) adapter.adaptFromJson(object);

        assertEquals("1MB", options.tiers.get("silver"));
        assertThat(adapter.adaptToJson(options), equalTo(object));
    }

    @Test
    public void shouldReadOptions()
    {
        final JsonObject object = Json.createObjectBuilder()
            .add("counter", "${guarded.identity}")
            .add("allowance", 100)
            .add("period", "minute")
            .add("burst", "2kB")
            .build();

        final RateOptionsConfig options = (RateOptionsConfig) adapter.adaptFromJson(object);

        assertEquals("${guarded.identity}", options.counter);
        assertEquals("100", options.allowance);
        assertEquals(RatePeriod.MINUTE, options.period);
        assertEquals(2000L, options.burst);
    }

    @Test
    public void shouldWriteOptions()
    {
        final JsonObject object = adapter.adaptToJson(new RateOptionsConfig("partner", "1MB", null, null, RatePeriod.HOUR, 5L));

        assertThat(object, equalTo(Json.createObjectBuilder()
            .add("counter", "partner")
            .add("allowance", "1MB")
            .add("period", "hour")
            .add("burst", 5L)
            .build()));
    }

    @Test
    public void shouldDefaultOptions()
    {
        final JsonObject object = Json.createObjectBuilder().add("period", "second").build();

        final RateOptionsConfig options = (RateOptionsConfig) adapter.adaptFromJson(object);

        assertThat(adapter.adaptToJson(options), equalTo(object));
        assertThat(new RateLimitInfo().options(), instanceOf(RateOptionsConfigAdapter.class));
        assertThat(new RateLimitInfo().schema(), notNullValue());
        assertEquals("rate", new RateLimitInfo().type());
    }
}
