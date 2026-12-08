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
package io.aklivity.zilla.runtime.binding.kafka.grpc.internal.bench;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collection;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameter;
import org.junit.runners.Parameterized.Parameters;

import io.aklivity.zilla.runtime.binding.kafka.grpc.internal.bench.KafkaGrpcProxyBM.BidiStreamFixture;
import io.aklivity.zilla.runtime.binding.kafka.grpc.internal.bench.KafkaGrpcProxyBM.ClientStreamFixture;
import io.aklivity.zilla.runtime.binding.kafka.grpc.internal.bench.KafkaGrpcProxyBM.Fixture;
import io.aklivity.zilla.runtime.binding.kafka.grpc.internal.bench.KafkaGrpcProxyBM.ServerStreamFixture;
import io.aklivity.zilla.runtime.binding.kafka.grpc.internal.bench.KafkaGrpcProxyBM.UnaryFixture;

@RunWith(Parameterized.class)
public class KafkaGrpcProxyBenchTest
{
    private static final int EXCHANGES = 12;

    @Parameters(name = "{0} payload {1} inflight {2}")
    public static Collection<Object[]> parameters()
    {
        return Arrays.asList(new Object[][]
        {
            {Rpc.UNARY, 64, 1},
            {Rpc.UNARY, 16384, 4},
            {Rpc.CLIENT_STREAM, 64, 1},
            {Rpc.CLIENT_STREAM, 16384, 4},
            {Rpc.SERVER_STREAM, 64, 1},
            {Rpc.SERVER_STREAM, 16384, 4},
            {Rpc.BIDI_STREAM, 64, 1},
            {Rpc.BIDI_STREAM, 16384, 4}
        });
    }

    @Parameter(0)
    public Rpc rpc;

    @Parameter(1)
    public int payload;

    @Parameter(2)
    public int inflight;

    @Test
    public void shouldCompleteExchanges() throws Exception
    {
        final Fixture fixture = switch (rpc)
        {
        case UNARY -> new UnaryFixture();
        case CLIENT_STREAM -> new ClientStreamFixture();
        case SERVER_STREAM -> new ServerStreamFixture();
        case BIDI_STREAM -> new BidiStreamFixture();
        };
        fixture.payload = payload;
        fixture.inflight = inflight;

        try
        {
            fixture.init();

            for (int exchange = 0; exchange < EXCHANGES; exchange++)
            {
                fixture.complete();
            }

            final long exchanges = fixture.kafka.exchanges();
            final int length = fixture.message.length;

            assertTrue(exchanges >= EXCHANGES);
            assertEquals(exchanges * rpc.responses, fixture.kafka.produced());
            assertEquals(exchanges * rpc.responses * length, fixture.kafka.producedBytes());
            assertEquals(exchanges, fixture.kafka.tombstones());
            assertTrue(fixture.kafka.commits() >= exchanges * (rpc.requests + 1));

            assertTrue(fixture.grpc.streams() >= exchanges);
            assertTrue(fixture.grpc.requests() >= exchanges * rpc.requests);
            assertEquals(fixture.grpc.requests() * length, fixture.grpc.requestBytes());
            assertTrue(fixture.grpc.responses() >= exchanges * rpc.responses);
            assertTrue(fixture.grpc.exchanges() >= exchanges);

            assertEquals(0, fixture.kafka.unexpected());
            assertEquals(0, fixture.grpc.unexpected());
        }
        finally
        {
            fixture.destroy();
        }
    }
}
