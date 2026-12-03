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
package io.aklivity.zilla.runtime.binding.tcp.ext;

import java.nio.channels.ServerSocketChannel;

import io.aklivity.zilla.runtime.engine.EngineContext;

/**
 * Service provider interface for tcp server listener lifecycle extension hooks.
 * <p>
 * A {@code TcpServerExtSpi} implementation observes each server listener the tcp binding creates,
 * from its creation through its bind to its close, and can adjust the listener before it is bound.
 * </p>
 * <p>
 * Implementations are discovered via {@link java.util.ServiceLoader} and must be registered in
 * {@code META-INF/services/io.aklivity.zilla.runtime.binding.tcp.ext.TcpServerExtSpi}.
 * All callbacks have default no-op implementations; override only the events of interest.
 * </p>
 * <p>
 * A single instance of each implementation is shared by every worker, and its callbacks are
 * invoked concurrently from different worker threads, so implementations must be thread-safe.
 * {@link EngineContext#index()} identifies the worker that owns the listener.
 * </p>
 * <p>
 * The callback sequence for each listener is:
 * <ol>
 *   <li>{@link #onOpened} — the listener is open, with the binding's own options applied, and not yet bound</li>
 *   <li>{@link #onBound} — only if the bind succeeded</li>
 *   <li>{@link #onClosed} — exactly once, whether the bind succeeded or not</li>
 * </ol>
 * </p>
 * <p>
 * All callbacks for a listener run on the worker thread that owns it, and receive the same channel
 * instance. Because {@link #onOpened} is always followed by exactly one {@link #onClosed}, an
 * implementation can safely acquire state in {@link #onOpened} and release it in {@link #onBound}
 * or {@link #onClosed}.
 * </p>
 * <p>
 * An exception thrown from {@link #onOpened} or {@link #onBound} is handled like a bind failure:
 * the listener is closed, {@link #onClosed} is called once, and the exception propagates.
 * Implementations must not throw from {@link #onClosed}.
 * </p>
 * <p>
 * Changing the binding configuration closes and reopens the listeners, so each reopen is a new
 * sequence. When the engine is closed with {@code zilla.engine.detach.on.close} disabled, the
 * listeners are closed without detaching the binding, and {@link #onClosed} is not guaranteed.
 * </p>
 */
public interface TcpServerExtSpi
{
    /**
     * Called right after the listener is opened and the tcp binding has applied its own options,
     * before it is bound. Options that must be set before bind can be set here.
     *
     * @param context   the context of the worker that owns the listener
     * @param listener  the opened, unbound listener
     */
    default void onOpened(
        EngineContext context,
        ServerSocketChannel listener)
    {
    }

    /**
     * Called after the listener is bound, once its local address is set.
     *
     * @param context   the context of the worker that owns the listener
     * @param listener  the bound listener
     */
    default void onBound(
        EngineContext context,
        ServerSocketChannel listener)
    {
    }

    /**
     * Called exactly once when the listener is closed, after it was opened, whether or not it was bound.
     *
     * @param context   the context of the worker that owned the listener
     * @param listener  the closed listener
     */
    default void onClosed(
        EngineContext context,
        ServerSocketChannel listener)
    {
    }
}
