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
package io.aklivity.zilla.runtime.engine.router;

import io.aklivity.zilla.config.engine.RouterConfig;
import io.aklivity.zilla.runtime.engine.binding.BindingHandler;

/**
 * Per-thread context for a stream factory composition plugin.
 * <p>
 * Created once per I/O thread by {@link Router#supply(RouteableContext)} and confined to that
 * thread. Manages the lifecycle of {@link BindingHandler} composition for a router configuration
 * active on this thread.
 * </p>
 *
 * @see Router
 */
public interface RouterContext
{
    /**
     * Returns this thread's composed {@link BindingHandler}, installed as the engine's
     * stream factory.
     * <p>
     * Available immediately once this context is constructed, independent of {@link #attach},
     * so the engine can wire it into bindings before any registry-dependent setup has run.
     * </p>
     *
     * @return the composed stream factory
     */
    BindingHandler streamFactory();

    /**
     * Attaches a router configuration to this thread's context.
     * <p>
     * Called once this thread's namespace registry reflects the engine's bootstrap
     * configuration, so implementations may safely attach synthesized namespaces here.
     * </p>
     *
     * @param config  the router configuration to activate
     */
    void attach(
        RouterConfig config);

    /**
     * Detaches a previously attached router configuration from this thread's context,
     * releasing any associated resources.
     *
     * @param routerId  the id of the router configuration to deactivate, matching
     *                  {@link RouterConfig#id}
     */
    void detach(
        long routerId);

    /**
     * Resolves a label to its integer label id, registering the label if it has not
     * been seen before.
     *
     * @param label  the label
     * @return the corresponding integer label id
     */
    int supplyLabelId(
        String label);

    /**
     * Resolves an integer label id back to its label.
     *
     * @param labelId  the label id
     * @return the corresponding label
     */
    String supplyLabel(
        int labelId);

    /**
     * Resolves the affinity value for the given key hash, e.g. selecting a different node
     * when placing the key across multiple nodes.
     * <p>
     * Identity by default: {@code affinity} unchanged, meaning the engine's own placement
     * of the key applies.
     * </p>
     *
     * @param keyHash   the hash of the logical key to place
     * @param affinity  the affinity value the engine would otherwise resolve for the key
     * @return the affinity value that the logical key resolves to
     */
    default long resolveAffinityId(
        long keyHash,
        long affinity)
    {
        return affinity;
    }

    /**
     * Resolves the affinity of every worker of every engine node, given the affinities of the
     * workers of this engine node.
     * <p>
     * Identity by default: the affinities given, meaning no remote engine node is known.
     * </p>
     *
     * @param local  the affinity values of the workers of this engine node
     * @return the affinity values of the workers of every engine node known to the router
     */
    default long[] resolveAffinityIds(
        long[] local)
    {
        return local;
    }

    /**
     * Resolves the binding id that a stream carrying the given affinity should actually be
     * routed to, e.g. redirecting to a different binding when the affinity designates a
     * remote node.
     * <p>
     * Identity by default: {@code routedId} unchanged, meaning no redirection applies.
     * </p>
     *
     * @param routedId  the originally configured routed binding id
     * @param affinity  the affinity value carried by the stream
     * @return the binding id the stream should actually be routed to
     */
    default long resolveRoutedId(
        long routedId,
        long affinity)
    {
        return routedId;
    }
}
