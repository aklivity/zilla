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
package io.aklivity.zilla.runtime.binding.sse.internal.bench;

import org.junit.Test;

public class SseBenchTest
{
    @Test
    public void shouldDeliverEventsWithoutIdThroughServer() throws Exception
    {
        final SseServerBM.Delivering fixture = new SseServerBM.Delivering();
        fixture.event = "none";
        fixture.size = 100;

        deliver(fixture);
    }

    @Test
    public void shouldDeliverEventsWithIdAndTypeThroughServer() throws Exception
    {
        final SseServerBM.Delivering fixture = new SseServerBM.Delivering();
        fixture.event = "id+type";
        fixture.size = 10000;

        deliver(fixture);
    }

    @Test
    public void shouldSubscribeThroughServer() throws Exception
    {
        final SseServerBM.Subscribing fixture = new SseServerBM.Subscribing();
        fixture.headers = 10;
        fixture.lastId = true;

        subscribe(fixture);
    }

    @Test
    public void shouldDeliverEventsWithoutIdThroughClient() throws Exception
    {
        final SseClientBM.Delivering fixture = new SseClientBM.Delivering();
        fixture.event = "none";
        fixture.size = 100;

        deliver(fixture);
    }

    @Test
    public void shouldDeliverEventsWithIdAndTypeThroughClient() throws Exception
    {
        final SseClientBM.Delivering fixture = new SseClientBM.Delivering();
        fixture.event = "id+type";
        fixture.size = 10000;

        deliver(fixture);
    }

    @Test
    public void shouldSubscribeThroughClient() throws Exception
    {
        final SseClientBM.Subscribing fixture = new SseClientBM.Subscribing();
        fixture.lastId = true;

        subscribe(fixture);
    }

    private static void deliver(
        SseServerBM.Delivering fixture) throws Exception
    {
        try
        {
            fixture.init();
            fixture.deliver();
            fixture.deliver();
        }
        catch (Exception | Error ex)
        {
            release(fixture, ex);
            throw ex;
        }

        fixture.destroy();
    }

    private static void subscribe(
        SseServerBM.Subscribing fixture) throws Exception
    {
        try
        {
            fixture.init();
            fixture.subscribe();
            fixture.subscribe();
        }
        catch (Exception | Error ex)
        {
            release(fixture, ex);
            throw ex;
        }

        fixture.destroy();
    }

    private static void deliver(
        SseClientBM.Delivering fixture) throws Exception
    {
        try
        {
            fixture.init();
            fixture.deliver();
            fixture.deliver();
        }
        catch (Exception | Error ex)
        {
            release(fixture, ex);
            throw ex;
        }

        fixture.destroy();
    }

    private static void subscribe(
        SseClientBM.Subscribing fixture) throws Exception
    {
        try
        {
            fixture.init();
            fixture.subscribe();
            fixture.subscribe();
        }
        catch (Exception | Error ex)
        {
            release(fixture, ex);
            throw ex;
        }

        fixture.destroy();
    }

    private static void release(
        SseServerBM.Fixture fixture,
        Throwable failure)
    {
        try
        {
            fixture.destroy();
        }
        catch (Exception suppressed)
        {
            failure.addSuppressed(suppressed);
        }
    }

    private static void release(
        SseClientBM.Fixture fixture,
        Throwable failure)
    {
        try
        {
            fixture.destroy();
        }
        catch (Exception suppressed)
        {
            failure.addSuppressed(suppressed);
        }
    }
}
