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
package io.aklivity.zilla.runtime.binding.http.kafka.internal.bench;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;

import org.junit.Test;

import io.aklivity.zilla.runtime.binding.http.kafka.internal.bench.HttpKafkaProxyBM.FetchFilteredFixture;
import io.aklivity.zilla.runtime.binding.http.kafka.internal.bench.HttpKafkaProxyBM.FetchFixture;
import io.aklivity.zilla.runtime.binding.http.kafka.internal.bench.HttpKafkaProxyBM.FetchIfNoneMatchFixture;
import io.aklivity.zilla.runtime.binding.http.kafka.internal.bench.HttpKafkaProxyBM.FetchPreferWaitFixture;
import io.aklivity.zilla.runtime.binding.http.kafka.internal.bench.HttpKafkaProxyBM.Fixture;
import io.aklivity.zilla.runtime.binding.http.kafka.internal.bench.HttpKafkaProxyBM.ProduceFixture;

public class KafkaStubTest
{
    private static final int REQUESTS = 200;

    @Test
    public void shouldAnswerProduce() throws Exception
    {
        final ProduceFixture fixture = new ProduceFixture();

        run(fixture, 1024, 8, 0L);

        assertThat(fixture.producedBytes(), greaterThanOrEqualTo(REQUESTS * 1024L));
    }

    @Test
    public void shouldAnswerProduceAfterDelay() throws Exception
    {
        final ProduceFixture fixture = new ProduceFixture();

        run(fixture, 16, 4, 1L);

        assertThat(fixture.producedBytes(), greaterThanOrEqualTo(REQUESTS * 16L));
    }

    @Test
    public void shouldAnswerFetch() throws Exception
    {
        run(new FetchFixture(), 1024, 8, 0L);
    }

    @Test
    public void shouldAnswerFetchAfterDelay() throws Exception
    {
        run(new FetchFixture(), 16, 4, 1L);
    }

    @Test
    public void shouldAnswerFetchFiltered() throws Exception
    {
        run(new FetchFilteredFixture(), 16, 8, 0L);
    }

    @Test
    public void shouldAnswerFetchIfNoneMatch() throws Exception
    {
        run(new FetchIfNoneMatchFixture(), 16, 8, 0L);
    }

    @Test
    public void shouldAnswerFetchPreferWait() throws Exception
    {
        run(new FetchPreferWaitFixture(), 16, 8, 0L);
    }

    private static void run(
        Fixture fixture,
        int payload,
        int inflight,
        long ackDelayMillis) throws Exception
    {
        fixture.payload = payload;
        fixture.inflight = inflight;
        fixture.ackDelayMillis = ackDelayMillis;

        fixture.init();
        try
        {
            for (int request = 0; request < REQUESTS; request++)
            {
                fixture.complete();
            }

            assertThat(fixture.unexpected(), equalTo(0));
        }
        finally
        {
            fixture.destroy();
        }
    }
}
