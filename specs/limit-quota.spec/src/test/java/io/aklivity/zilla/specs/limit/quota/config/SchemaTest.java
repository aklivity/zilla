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
package io.aklivity.zilla.specs.limit.quota.config;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.notNullValue;

import jakarta.json.JsonException;
import jakarta.json.JsonObject;

import org.junit.Rule;
import org.junit.Test;

import io.aklivity.zilla.specs.engine.config.ConfigSchemaRule;

public class SchemaTest
{
    @Rule
    public final ConfigSchemaRule schema = new ConfigSchemaRule()
        .schemaPatch("io/aklivity/zilla/specs/limit/quota/schema/quota.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/store/test.schema.patch.json")
        .configurationRoot("io/aklivity/zilla/specs/limit/quota/config");

    @Test
    public void shouldValidateLimits()
    {
        JsonObject config = schema.validate("limits.yaml");

        assertThat(config, notNullValue());
    }

    @Test(expected = JsonException.class)
    public void shouldRejectTiersAndAllowance()
    {
        schema.validate("invalid.tiers.and.allowance.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectTiersWithoutTier()
    {
        schema.validate("invalid.tiers.without.tier.yaml");
    }
}
