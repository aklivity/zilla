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
package io.aklivity.zilla.runtime.binding.mqtt.internal.cache;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class MqttCacheRingTest
{
    private Path directory;
    private MqttCacheRing ring;

    @Before
    public void init() throws IOException
    {
        directory = Files.createTempDirectory("mqtt-cache-ring");
        ring = new MqttCacheRing(directory.resolve("test.ring"), 64);
    }

    @After
    public void close()
    {
        ring.close();
        directory.toFile().delete();
    }

    @Test
    public void shouldReplaceStaleRingFile() throws IOException
    {
        final Path stale = directory.resolve("stale.ring");
        Files.write(stale, new byte[8]);

        final MqttCacheRing replaced = new MqttCacheRing(stale, 64);

        assertThat(replaced.capacity(), equalTo(64));
        replaced.close();
    }

    @Test
    public void shouldReserveContiguousRegions()
    {
        final long first = ring.reserve(16);
        final long second = ring.reserve(16);

        assertThat(first, equalTo(0L));
        assertThat(second, equalTo(16L));
        assertThat(ring.offsetOf(second), equalTo(16));
    }

    @Test
    public void shouldSkipToStartWhenRegionDoesNotFit()
    {
        ring.reserve(48);
        final long wrapped = ring.reserve(32);

        assertThat(wrapped, equalTo(64L));
        assertThat(ring.offsetOf(wrapped), equalTo(0));
    }

    @Test
    public void shouldInvalidateOverwrittenRegion()
    {
        final long first = ring.reserve(32);
        assertThat(ring.valid(first), is(true));

        ring.reserve(32);
        ring.reserve(32);

        assertThat(ring.valid(first), is(false));
    }

    @Test
    public void shouldInvalidateRegionOnceReservationReachesOneRingPast()
    {
        final long first = ring.reserve(16);

        ring.reserve(48);
        assertThat(ring.valid(first), is(true));

        ring.reserve(1);
        assertThat(ring.valid(first), is(false));
    }

    @Test
    public void shouldInvalidateRegionWhenReservationSkipsToStart()
    {
        final long first = ring.reserve(48);
        final long wrapped = ring.reserve(32);

        assertThat(wrapped, equalTo(64L));
        assertThat(ring.valid(first), is(false));
        assertThat(ring.valid(wrapped), is(true));
    }
}
