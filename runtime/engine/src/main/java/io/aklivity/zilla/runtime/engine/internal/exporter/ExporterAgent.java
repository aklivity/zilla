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
package io.aklivity.zilla.runtime.engine.internal.exporter;

import java.time.Duration;

import org.agrona.ErrorHandler;
import org.agrona.concurrent.Agent;
import org.agrona.hints.ThreadHints;

import io.aklivity.zilla.runtime.engine.exporter.ExporterHandler;

public class ExporterAgent implements Agent
{
    private final String agentName;
    private final ExporterHandler handler;
    private final ErrorHandler errorHandler;

    public ExporterAgent(
        String agentName,
        ExporterHandler handler,
        ErrorHandler errorHandler)
    {
        this.agentName = agentName;
        this.handler = handler;
        this.errorHandler = errorHandler;
    }

    @Override
    public void onStart()
    {
        handler.start();
    }

    @Override
    public int doWork()
    {
        return handler.export();
    }

    @Override
    public void onClose()
    {
        try
        {
            final long exporterDrainTimeout = Duration.ofSeconds(30).toNanos();
            final long exporterStart = System.nanoTime();

            while (handler.export() > 0 && System.nanoTime() - exporterStart < exporterDrainTimeout)
            {
                ThreadHints.onSpinWait();
            }

            handler.stop();
        }
        catch (Throwable ex)
        {
            errorHandler.onError(ex);
        }
    }

    @Override
    public String roleName()
    {
        return agentName;
    }
}
