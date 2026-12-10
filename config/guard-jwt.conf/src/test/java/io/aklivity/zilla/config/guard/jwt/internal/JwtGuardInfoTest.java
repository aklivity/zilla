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
package io.aklivity.zilla.config.guard.jwt.internal;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.instanceOf;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

import jakarta.json.Json;
import jakarta.json.JsonObject;

import org.junit.Test;

import io.aklivity.zilla.config.engine.OptionsConfig;

public class JwtGuardInfoTest
{
    private final JwtGuardInfo info = new JwtGuardInfo();

    @Test
    public void shouldResolveType()
    {
        assertThat(info.type(), equalTo("jwt"));
    }

    @Test
    public void shouldResolveSchema()
    {
        assertThat(info.schema(), not(nullValue()));
    }

    @Test
    public void shouldResolveOptionsAdapter()
    {
        assertThat(info.options(), instanceOf(JwtOptionsConfigAdapter.class));
    }

    @Test
    public void shouldResolveExtensions()
    {
        assertThat(info.extensions(), hasSize(1));
        assertThat(info.extensions().get(0), instanceOf(JwtTestExtInfo.class));
    }

    @Test
    public void shouldAdaptOptionsContributedByExtensions()
    {
        JsonObject object = Json.createObjectBuilder()
            .add("issuer", "https://auth.example.com")
            .add("audience", "https://api.example.com")
            .add(JwtTestExtConfig.NAME, Json.createObjectBuilder().add("value", "value0").add("vault", "vault0"))
            .build();

        OptionsConfig options = info.options().adaptFromJson(object);

        assertThat(options.ext(JwtTestExtConfig.NAME, JwtTestExtConfig.class), not(nullValue()));
    }
}
