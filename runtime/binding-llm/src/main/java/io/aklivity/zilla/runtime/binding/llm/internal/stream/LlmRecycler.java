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
package io.aklivity.zilla.runtime.binding.llm.internal.stream;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;
import java.util.function.Supplier;

final class LlmRecycler<T>
{
    private final Supplier<T> supplier;
    private final Consumer<T> reset;
    private final Deque<T> released;

    LlmRecycler(
        Supplier<T> supplier,
        Consumer<T> reset)
    {
        this.supplier = supplier;
        this.reset = reset;
        this.released = new ArrayDeque<>();
    }

    T acquire()
    {
        final T released = this.released.pollLast();
        final T item = released != null ? released : supplier.get();

        reset.accept(item);

        return item;
    }

    void release(
        T item)
    {
        released.addLast(item);
    }
}
