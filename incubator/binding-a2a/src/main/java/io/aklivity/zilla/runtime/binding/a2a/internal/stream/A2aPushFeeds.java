/*
 * Copyright 2021-2026 Aklivity Inc
 *
 * Licensed under the Aklivity Community License (the "License"); you may not use
 * this file except in compliance with the License.  You may obtain a copy of the
 * License at
 *
 *   https://www.aklivity.io/aklivity-community-license/
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OF ANY KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations under the License.
 */
package io.aklivity.zilla.runtime.binding.a2a.internal.stream;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicInteger;

public final class A2aPushFeeds
{
    private final ConcurrentMap<Long, AtomicInteger> attached = new ConcurrentHashMap<>();

    void attach(
        long bindingId)
    {
        attached.computeIfAbsent(bindingId, id -> new AtomicInteger()).incrementAndGet();
    }

    void detach(
        long bindingId)
    {
        final AtomicInteger count = attached.get(bindingId);

        if (count != null && count.decrementAndGet() == 0)
        {
            attached.remove(bindingId, count);
        }
    }

    boolean attached(
        long bindingId)
    {
        final AtomicInteger count = attached.get(bindingId);

        return count != null && count.get() > 0;
    }
}
