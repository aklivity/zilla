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
package io.aklivity.zilla.config.limit.quota.internal;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import jakarta.json.Json;
import jakarta.json.JsonObject;

import org.junit.Test;

import io.aklivity.zilla.config.limit.quota.QuotaOptionsConfig;
import io.aklivity.zilla.config.limit.quota.QuotaPeriod;

public class QuotaOptionsConfigAdapterTest
{
    private final QuotaOptionsConfigAdapter adapter = new QuotaOptionsConfigAdapter();

    @Test
    public void shouldReadAndWriteTiers()
    {
        final JsonObject object = Json.createObjectBuilder()
            .add("tier", "${guarded.attributes.plan}")
            .add("tiers", Json.createObjectBuilder()
                .add("silver", "1MB")
                .add("gold", "unlimited"))
            .add("period", "month")
            .build();

        final QuotaOptionsConfig options = (QuotaOptionsConfig) adapter.adaptFromJson(object);

        assertEquals("1MB", options.tiers.get("silver"));
        assertThat(adapter.adaptToJson(options), equalTo(object));
    }

    @Test
    public void shouldReadAndWriteCalendarPeriod()
    {
        final JsonObject object = Json.createObjectBuilder()
            .add("counter", "partner")
            .add("allowance", "1MB")
            .add("period", "month")
            .build();

        final QuotaOptionsConfig options = (QuotaOptionsConfig) adapter.adaptFromJson(object);

        assertEquals(QuotaPeriod.MONTH, options.period);
        assertNull(options.anchor);
        assertEquals(object, adapter.adaptToJson(options));
    }

    @Test
    public void shouldReadAndWriteAnchoredPeriod()
    {
        final JsonObject object = Json.createObjectBuilder()
            .add("period", Json.createObjectBuilder().add("unit", "year").add("anchor", "2026-01-31"))
            .build();

        final QuotaOptionsConfig options = (QuotaOptionsConfig) adapter.adaptFromJson(object);

        assertEquals(QuotaPeriod.YEAR, options.period);
        assertEquals("2026-01-31", options.anchor);
        assertEquals(object, adapter.adaptToJson(options));
    }

    @Test
    public void shouldDescribeType()
    {
        final QuotaLimitInfo info = new QuotaLimitInfo();

        assertEquals("quota", info.type());
        assertNotNull(info.schema());
        assertTrue(info.options() instanceof QuotaOptionsConfigAdapter);
    }
}
