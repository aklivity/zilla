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
package io.aklivity.zilla.runtime.command.internal;

import static io.aklivity.zilla.runtime.command.internal.ZillaTestCommandSpi.TEST_ARGUMENT;
import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

public class ZillaMainTest
{
    @Test
    public void shouldInvokeTestCommandWithDefaultArgument()
    {
        int status = ZillaMain.invoke(new String[] { "test" });

        assertEquals(0, status);
        assertEquals("arg", TEST_ARGUMENT.get());
    }

    @Test
    public void shouldInvokeTestCommandWithOverriddenArgument()
    {
        int status = ZillaMain.invoke(new String[] { "test", "arg1" });

        assertEquals(0, status);
        assertEquals("arg1", TEST_ARGUMENT.get());
    }

    @Test
    public void shouldInvokeTestCommandThatThrowsException()
    {
        int status = ZillaMain.invoke(new String[] { "test", "throw" });

        assertEquals(1, status);
    }

    @Test
    public void shouldNotDelayExitByDefault()
    {
        long start = System.nanoTime();

        ZillaMain.delayExit();

        assertTrue(System.nanoTime() - start < SECONDS.toNanos(1));
    }

    @Test
    public void shouldDelayExit()
    {
        System.setProperty("zilla.exit.delay", "PT0.2S");

        try
        {
            long start = System.nanoTime();

            ZillaMain.delayExit();

            assertTrue(System.nanoTime() - start >= MILLISECONDS.toNanos(200));
        }
        finally
        {
            System.clearProperty("zilla.exit.delay");
        }
    }
}
