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
package io.aklivity.zilla.config.metrics.a2a.internal;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

import java.util.List;

import jakarta.json.JsonObject;
import jakarta.json.JsonString;

import org.junit.Test;

import io.aklivity.zilla.config.engine.EngineInfo;
import io.aklivity.zilla.config.engine.EngineSchemaReader;
import io.aklivity.zilla.runtime.common.feature.FeatureFilter;

public class A2aMetricGroupInfoTest
{
    private final A2aMetricGroupInfo info = new A2aMetricGroupInfo();

    @Test
    public void shouldResolveType()
    {
        assertThat(info.type(), equalTo("a2a"));
    }

    @Test
    public void shouldResolveSchema()
    {
        assertThat(info.schema(), not(nullValue()));
    }

    @Test
    public void shouldListA2aMetricNamesWhenIncubatorEnabled() throws Exception
    {
        assertThat(FeatureFilter.isIncubatorEnabled(), equalTo(true));

        JsonObject schema = new EngineSchemaReader(new EngineInfo()).read();

        List<String> names = schema.getJsonObject("$defs")
            .getJsonObject("telemetry")
            .getJsonObject("metrics")
            .getJsonObject("items")
            .getJsonArray("enum")
            .getValuesAs(JsonString.class)
            .stream()
            .map(JsonString::getString)
            .toList();

        assertThat(names, hasItem("a2a.messages.send"));
    }
}
