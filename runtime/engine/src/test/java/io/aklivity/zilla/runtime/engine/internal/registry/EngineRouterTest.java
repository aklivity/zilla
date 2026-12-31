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

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;

import org.junit.Test;

public class EngineRouterTest
{
    @Test
    public void shouldNotifyLabelsInIdOrderWithoutBlockingWhenRegisteredConcurrently() throws Exception
    {
        EngineRouter router = new EngineRouter();
        List<Integer> notified = new CopyOnWriteArrayList<>();
        CountDownLatch notifying = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        router.watchLabels((label, labelId) ->
        {
            if (labelId == 1)
            {
                // holds the first notification open while the second label is registered
                notifying.countDown();
                await(release);
            }
            notified.add(labelId);
        });

        Thread one = new Thread(() -> router.supplyLabelId("one"));
        Thread two = new Thread(() -> router.supplyLabelId("two"));
        one.start();
        notifying.await(5L, SECONDS);
        two.start();
        two.join(SECONDS.toMillis(5L));
        boolean blocked = two.isAlive();
        release.countDown();
        one.join(SECONDS.toMillis(5L));
        two.join(SECONDS.toMillis(5L));

        assertThat(blocked, equalTo(false));
        assertThat(notified, contains(1, 2));
    }

    private static void await(
        CountDownLatch latch)
    {
        try
        {
            latch.await(10L, SECONDS);
        }
        catch (InterruptedException ex)
        {
            Thread.currentThread().interrupt();
        }
    }
}
