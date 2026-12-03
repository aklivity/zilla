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

import static java.util.stream.Collectors.toList;

import java.util.List;
import java.util.ServiceLoader;
import java.util.ServiceLoader.Provider;

import io.aklivity.zilla.runtime.engine.EngineContext;
import io.aklivity.zilla.runtime.engine.ext.EngineWorkerExtSpi;

public final class EngineWorkerExts
{
    private final List<EngineWorkerExtSpi> extensions;

    public static EngineWorkerExts load()
    {
        return new EngineWorkerExts(ServiceLoader.load(EngineWorkerExtSpi.class).stream()
                .map(Provider::get)
                .collect(toList()));
    }

    public EngineWorkerExts(
        List<EngineWorkerExtSpi> extensions)
    {
        this.extensions = extensions;
    }

    public void onStart(
        EngineContext context)
    {
        extensions.forEach(extension -> extension.onStart(context));
    }

    public void onClose(
        EngineContext context)
    {
        extensions.forEach(extension -> extension.onClose(context));
    }
}
