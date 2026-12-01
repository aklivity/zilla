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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class EngineWorkerTest
{
    @Test
    public void shouldAwaitTerminationWhenInterrupted() throws Exception
    {
        final Thread closing = new Thread(() ->
        {
            try
            {
                Thread.sleep(300L);
            }
            catch (InterruptedException ex)
            {
                Thread.currentThread().interrupt();
            }
        });
        closing.start();

        Thread.currentThread().interrupt();
        try
        {
            EngineWorker.awaitTermination(closing);

            assertFalse(closing.isAlive());
            assertTrue(Thread.currentThread().isInterrupted());
        }
        finally
        {
            Thread.interrupted();
            closing.join();
        }
    }
}
