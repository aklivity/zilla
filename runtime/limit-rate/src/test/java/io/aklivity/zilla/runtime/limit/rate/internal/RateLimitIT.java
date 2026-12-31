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
package io.aklivity.zilla.runtime.limit.rate.internal;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.rules.RuleChain.outerRule;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.DisableOnDebug;
import org.junit.rules.TestRule;
import org.junit.rules.Timeout;

import io.aklivity.k3po.runtime.junit.annotation.Specification;
import io.aklivity.k3po.runtime.junit.rules.K3poRule;
import io.aklivity.zilla.config.engine.GenericLimitConfig;
import io.aklivity.zilla.config.engine.LimitConfig;
import io.aklivity.zilla.config.limit.rate.RateOptionsConfig;
import io.aklivity.zilla.config.limit.rate.RatePeriod;
import io.aklivity.zilla.runtime.engine.test.EngineRule;
import io.aklivity.zilla.runtime.engine.test.annotation.Configuration;

public class RateLimitIT
{
    private final K3poRule k3po = new K3poRule()
        .addScriptRoot("net", "io/aklivity/zilla/specs/engine/streams/network")
        .addScriptRoot("app", "io/aklivity/zilla/specs/engine/streams/application");

    private final TestRule timeout = new DisableOnDebug(new Timeout(10, SECONDS));

    private final EngineRule engine = new EngineRule()
        .directory("target/zilla-itests")
        .countersBufferCapacity(8192)
        .configurationRoot("io/aklivity/zilla/specs/limit/rate/config")
        .external("app0")
        .clean();

    @Rule
    public final TestRule chain = outerRule(engine).around(k3po).around(timeout);

    @Test
    @Configuration("limits.yaml")
    public void shouldAttachLimits()
    {
    }

    @Test
    @Configuration("server.limited.yaml")
    @Specification({
        "${net}/handshake.limited/client",
        "${app}/handshake/server"})
    public void shouldRefuseBeyondAllowance() throws Exception
    {
        k3po.finish();

        // metric labels are registered at configuration, so their ids match their positions in the labels file
        final List<String> labels = Files.readAllLines(Path.of("target/zilla-itests/labels"));
        final Map<String, Long> series = new TreeMap<>();
        final Set<Integer> attributesIds = new HashSet<>();
        for (long[] ids : engine.counterIds())
        {
            final String metric = labels.get((int) ids[1] - 1);
            if (metric.startsWith("limit."))
            {
                attributesIds.add((int) ids[2]);
                series.put(metric, engine.counter(ids[0], (int) ids[1], (int) ids[2]).getAsLong());
            }
        }

        assertEquals(Map.of("limit.operations", 1L, "limit.refused", 1L, "limit.units", 1L), series);
        assertEquals(1, attributesIds.size());
        assertTrue(labels.contains("limit=once,measure=count,team=blue"));
    }

    @Test
    public void shouldRequireGuardOnlyForUnnamedReferences()
    {
        final RateLimit limit = new RateLimit();

        assertEquals("rate", limit.name());
        assertEquals("rate", new RateLimitFactorySpi().type());
        assertTrue(limit.requiresGuard(config("${guarded.identity}", "1")));
        assertTrue(limit.requiresGuard(config(null, "${guarded.attributes.rate}")));
        assertFalse(limit.requiresGuard(config("${guarded['jwt0'].identity}", "1")));
        assertFalse(limit.requiresGuard(config(null, null)));
    }

    private static LimitConfig config(
        String counter,
        String allowance)
    {
        return GenericLimitConfig.builder()
            .namespace("test")
            .name("limit0")
            .type("rate")
            .store("store0")
            .options(new RateOptionsConfig(counter, allowance, null, null, RatePeriod.SECOND, 0L))
            .build();
    }
}
