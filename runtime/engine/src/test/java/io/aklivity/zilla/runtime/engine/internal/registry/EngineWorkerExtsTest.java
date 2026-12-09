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

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.ext.EngineWorkerExtSpi;
import io.aklivity.zilla.runtime.engine.internal.EngineTest.TestEngineWorkerExt;

public class EngineWorkerExtsTest
{
    @Test
    public void shouldCallEachExtensionInOrderOnStart()
    {
        final List<String> calls = new ArrayList<>();
        final EngineWorkerExts exts = new EngineWorkerExts(List.of(recorder("first", calls), recorder("second", calls)));

        exts.onStart(mock(EngineContext.class));

        assertThat(calls, contains("first:start", "second:start"));
    }

    @Test
    public void shouldCallEachExtensionInOrderOnClose()
    {
        final List<String> calls = new ArrayList<>();
        final EngineWorkerExts exts = new EngineWorkerExts(List.of(recorder("first", calls), recorder("second", calls)));

        exts.onClose(mock(EngineContext.class));

        assertThat(calls, contains("first:close", "second:close"));
    }

    @Test
    public void shouldCallNothingWithoutExtensions()
    {
        final EngineWorkerExts exts = new EngineWorkerExts(List.of());

        TestEngineWorkerExt.arm();
        try
        {
            exts.onStart(mock(EngineContext.class));
            exts.onClose(mock(EngineContext.class));

            assertThat(TestEngineWorkerExt.calls(), empty());
        }
        finally
        {
            TestEngineWorkerExt.disarm();
        }
    }

    @Test
    public void shouldLoadRegisteredExtensions()
    {
        final EngineContext context = mock(EngineContext.class);
        when(context.index()).thenReturn(3);

        TestEngineWorkerExt.arm();
        try
        {
            final EngineWorkerExts exts = EngineWorkerExts.load();

            exts.onStart(context);
            exts.onClose(context);

            assertThat(TestEngineWorkerExt.calls("start", 3), hasSize(1));
            assertThat(TestEngineWorkerExt.calls("close", 3), hasSize(1));
        }
        finally
        {
            TestEngineWorkerExt.disarm();
        }
    }

    private static EngineWorkerExtSpi recorder(
        String name,
        List<String> calls)
    {
        return new EngineWorkerExtSpi()
        {
            @Override
            public void onStart(
                EngineContext context)
            {
                calls.add(name + ":start");
            }

            @Override
            public void onClose(
                EngineContext context)
            {
                calls.add(name + ":close");
            }
        };
    }
}
