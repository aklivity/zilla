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
package io.aklivity.zilla.runtime.engine.internal.registry;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import jakarta.json.Json;

import org.junit.Test;

import io.aklivity.zilla.config.engine.AttributeConfig;
import io.aklivity.zilla.runtime.engine.guard.GuardHandler;

public class LimitTelemetryTest
{
    private static final long GUARD = 1L;
    private static final long OTHER = 2L;
    private static final long SESSION = 3L;

    private final List<String> recorded = new ArrayList<>();

    @Test
    public void shouldOrderDimensionsByName()
    {
        final LimitTelemetry telemetry = telemetry(
            List.of(attribute("zone", "east"), attribute("app", "portal")),
            List.of(attribute("team", "blue")));

        assertEquals("app=portal,counter=a_b,limit=plan,measure=count,team=blue,zone=east",
            telemetry.dimensions("a,b", SESSION));
    }

    @Test
    public void shouldResolveAttributesAndOmitUnknown()
    {
        final LimitTelemetry telemetry = telemetry(
            List.of(attribute("user", "${guarded.identity}"), attribute("path", "${http.path}")),
            List.of(
                attribute("tier", "tier-${guarded['other'].attributes.tier}"),
                attribute("missing", "${guarded.attributes.missing}")));

        assertEquals("limit=plan,measure=count,tier=tier-2,user=alice", telemetry.dimensions(null, SESSION));
    }

    @Test
    public void shouldRecordOnlySelectedAndNonZeroValues()
    {
        final LimitTelemetry telemetry = telemetry(null, null);

        telemetry.admitted("d", 2L, 0L);
        telemetry.refused("d");

        assertEquals(List.of("units:d:2", "operations:d:1"), recorded);
    }

    private LimitTelemetry telemetry(
        List<AttributeConfig> bindingAttributes,
        List<AttributeConfig> limitAttributes)
    {
        final GuardHandler guard = mock(GuardHandler.class);
        when(guard.identity(SESSION)).thenReturn("alice");
        final GuardHandler other = mock(GuardHandler.class);
        when(other.attribute(SESSION, "tier")).thenReturn(Json.createValue(2));

        return new LimitTelemetry("plan", "count", bindingAttributes, limitAttributes,
            name -> OTHER, id -> id == GUARD ? guard : other, GUARD,
            (d, v) -> recorded.add("units:" + d + ":" + v),
            (d, v) -> recorded.add("operations:" + d + ":" + v),
            (d, v) -> recorded.add("bytes:" + d + ":" + v),
            null);
    }

    private static AttributeConfig attribute(
        String name,
        String value)
    {
        return AttributeConfig.builder()
            .name(name)
            .value(value)
            .build();
    }
}
