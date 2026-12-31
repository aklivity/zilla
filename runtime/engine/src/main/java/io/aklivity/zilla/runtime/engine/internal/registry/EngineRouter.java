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

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import io.aklivity.zilla.runtime.common.lang.util.function.ObjectIntBiConsumer;
import io.aklivity.zilla.runtime.engine.router.RouteableContext;
import io.aklivity.zilla.runtime.engine.router.Router;
import io.aklivity.zilla.runtime.engine.router.RouterContext;

public final class EngineRouter implements Router
{
    public static final String NAME = "engine";

    private final Map<String, Integer> labelIds;
    private final Map<Integer, String> labels;
    private final AtomicInteger nextLabelId;
    private final List<ObjectIntBiConsumer<String>> listeners;
    private final AtomicBoolean notifying;

    private volatile int notifiedLabelId;

    public EngineRouter()
    {
        this.labelIds = new ConcurrentHashMap<>();
        this.labels = new ConcurrentHashMap<>();
        this.nextLabelId = new AtomicInteger();
        this.listeners = new CopyOnWriteArrayList<>();
        this.notifying = new AtomicBoolean();
    }

    @Override
    public String name()
    {
        return NAME;
    }

    @Override
    public RouterContext supply(
        RouteableContext context)
    {
        return new EngineRouterContext(this, context.streamFactory());
    }

    @Override
    public int supplyLabelId(
        String label)
    {
        Integer labelId = labelIds.get(label);

        if (labelId == null)
        {
            labelId = labelIds.computeIfAbsent(label, this::registerLabel);
            notifyLabels();
        }

        return labelId;
    }

    @Override
    public String supplyLabel(
        int labelId)
    {
        return labels.get(labelId);
    }

    @Override
    public void watchLabels(
        ObjectIntBiConsumer<String> listener)
    {
        listeners.add(listener);
    }

    @Override
    public byte supplyNodeId(
        String instanceId)
    {
        return 0;
    }

    private int registerLabel(
        String label)
    {
        int labelId = nextLabelId.incrementAndGet();
        labels.put(labelId, label);

        return labelId;
    }

    // listeners see labels one at a time in id order, without any thread waiting for another: whichever thread holds
    // the flag notifies every label that is ready, and looks again after releasing it for any added meanwhile
    private void notifyLabels()
    {
        while (labels.containsKey(notifiedLabelId + 1) && notifying.compareAndSet(false, true))
        {
            try
            {
                for (String label = labels.get(notifiedLabelId + 1); label != null; label = labels.get(notifiedLabelId + 1))
                {
                    final String ready = label;
                    final int labelId = ++notifiedLabelId;
                    listeners.forEach(listener -> listener.accept(ready, labelId));
                }
            }
            finally
            {
                notifying.set(false);
            }
        }
    }
}
