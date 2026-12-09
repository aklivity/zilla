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
package io.aklivity.zilla.runtime.engine.ext;

import io.aklivity.zilla.runtime.engine.EngineContext;

/**
 * Service provider interface for engine worker lifecycle extension hooks.
 * <p>
 * An {@code EngineWorkerExtSpi} implementation receives callbacks on each engine worker's own
 * thread, allowing external components to establish and release state that belongs to that thread.
 * </p>
 * <p>
 * Implementations are discovered via {@link java.util.ServiceLoader} and must be registered in
 * {@code META-INF/services/io.aklivity.zilla.runtime.engine.ext.EngineWorkerExtSpi}.
 * All callbacks have default no-op implementations; override only the events of interest.
 * </p>
 * <p>
 * A single instance of each implementation is shared by every worker, and its callbacks are
 * invoked concurrently from different worker threads, so implementations must be thread-safe.
 * {@link EngineContext#index()} identifies the worker.
 * </p>
 * <p>
 * The callback sequence for each worker is:
 * <ol>
 *   <li>{@link #onStart} — the worker thread has started, before it processes any task</li>
 *   <li>{@link #onClose} — the worker thread is ending</li>
 * </ol>
 * </p>
 *
 * @see EngineExtSpi
 */
public interface EngineWorkerExtSpi
{
    /**
     * Called once on the worker thread, as the first step of the worker's start, before the worker
     * creates its contexts and before it processes any task, including attaching a namespace
     * configuration.
     * <p>
     * The engine does not finish starting until every worker's {@code onStart} has returned.
     * </p>
     * <p>
     * An exception thrown from this callback terminates the worker. A terminated worker no longer
     * processes its tasks, so registering a namespace configuration can stall. The engine does not
     * guard against this; the implementation is responsible for not throwing.
     * </p>
     *
     * @param context  the context of the worker that started
     */
    default void onStart(
        EngineContext context)
    {
    }

    /**
     * Called once on the same worker thread when the worker ends, after the worker has released
     * its own state. It is called even if an earlier step of the worker's shutdown throws.
     *
     * @param context  the context of the worker that is closing
     */
    default void onClose(
        EngineContext context)
    {
    }
}
