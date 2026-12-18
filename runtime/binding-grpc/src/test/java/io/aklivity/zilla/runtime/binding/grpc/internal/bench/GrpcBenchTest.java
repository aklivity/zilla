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
package io.aklivity.zilla.runtime.binding.grpc.internal.bench;

import org.junit.Test;

public class GrpcBenchTest
{
    @Test
    public void shouldExchangeUnaryRpcsThroughServer() throws Exception
    {
        final GrpcServerBM.Unary fixture = new GrpcServerBM.Unary();
        fixture.size = 100;

        run(fixture::init, fixture::exchange, fixture::destroy);
    }

    @Test
    public void shouldExchangeServerStreamingRpcsThroughServer() throws Exception
    {
        final GrpcServerBM.ServerStreaming fixture = new GrpcServerBM.ServerStreaming();
        fixture.size = 10000;

        run(fixture::init, fixture::exchange, fixture::destroy);
    }

    @Test
    public void shouldExchangeClientStreamingRpcsThroughServer() throws Exception
    {
        final GrpcServerBM.ClientStreaming fixture = new GrpcServerBM.ClientStreaming();
        fixture.size = 100;

        run(fixture::init, fixture::exchange, fixture::destroy);
    }

    @Test
    public void shouldExchangeBidirectionalMessagesThroughServer() throws Exception
    {
        final GrpcServerBM.Bidirectional fixture = new GrpcServerBM.Bidirectional();
        fixture.size = 10000;

        run(fixture::init, fixture::exchange, fixture::destroy);
    }

    @Test
    public void shouldExchangeUnaryRpcsThroughClient() throws Exception
    {
        final GrpcClientBM.Unary fixture = new GrpcClientBM.Unary();
        fixture.size = 100;

        run(fixture::init, fixture::exchange, fixture::destroy);
    }

    @Test
    public void shouldExchangeServerStreamingRpcsThroughClient() throws Exception
    {
        final GrpcClientBM.ServerStreaming fixture = new GrpcClientBM.ServerStreaming();
        fixture.size = 10000;

        run(fixture::init, fixture::exchange, fixture::destroy);
    }

    @Test
    public void shouldExchangeClientStreamingRpcsThroughClient() throws Exception
    {
        final GrpcClientBM.ClientStreaming fixture = new GrpcClientBM.ClientStreaming();
        fixture.size = 100;

        run(fixture::init, fixture::exchange, fixture::destroy);
    }

    @Test
    public void shouldExchangeBidirectionalMessagesThroughClient() throws Exception
    {
        final GrpcClientBM.Bidirectional fixture = new GrpcClientBM.Bidirectional();
        fixture.size = 10000;

        run(fixture::init, fixture::exchange, fixture::destroy);
    }

    private static void run(
        Step init,
        Runnable exchange,
        Step destroy) throws Exception
    {
        try
        {
            init.run();
            exchange.run();
            exchange.run();
        }
        catch (Exception | Error ex)
        {
            try
            {
                destroy.run();
            }
            catch (Exception suppressed)
            {
                ex.addSuppressed(suppressed);
            }

            throw ex;
        }

        destroy.run();
    }

    @FunctionalInterface
    private interface Step
    {
        void run() throws Exception;
    }
}
