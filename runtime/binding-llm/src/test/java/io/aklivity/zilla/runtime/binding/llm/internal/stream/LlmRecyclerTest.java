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

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.sameInstance;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Test;

public class LlmRecyclerTest
{
    @Test
    public void shouldSupplyWhenNothingReleased()
    {
        final AtomicInteger supplied = new AtomicInteger();
        final LlmRecycler<StringBuilder> recycler = new LlmRecycler<>(
            () ->
            {
                supplied.incrementAndGet();
                return new StringBuilder();
            },
            builder -> builder.setLength(0));

        final StringBuilder first = recycler.acquire();
        final StringBuilder second = recycler.acquire();

        assertThat(first, is(not(sameInstance(second))));
        assertThat(supplied.get(), equalTo(2));
    }

    @Test
    public void shouldReuseReleasedAndResetOnAcquire()
    {
        final AtomicInteger supplied = new AtomicInteger();
        final LlmRecycler<StringBuilder> recycler = new LlmRecycler<>(
            () ->
            {
                supplied.incrementAndGet();
                return new StringBuilder();
            },
            builder -> builder.setLength(0));

        final StringBuilder first = recycler.acquire();
        first.append("dirty");
        recycler.release(first);

        final StringBuilder reused = recycler.acquire();

        assertThat(reused, is(sameInstance(first)));
        assertThat(reused.length(), equalTo(0));
        assertThat(supplied.get(), equalTo(1));
    }

    @Test
    public void shouldHandOutEachReleasedOnceAtATime()
    {
        final LlmRecycler<StringBuilder> recycler = new LlmRecycler<>(StringBuilder::new, builder -> builder.setLength(0));

        final StringBuilder first = recycler.acquire();
        final StringBuilder second = recycler.acquire();
        recycler.release(first);
        recycler.release(second);

        final StringBuilder reusedA = recycler.acquire();
        final StringBuilder reusedB = recycler.acquire();
        final StringBuilder fresh = recycler.acquire();

        assertThat(reusedA, is(not(sameInstance(reusedB))));
        assertThat(fresh, is(not(sameInstance(first))));
        assertThat(fresh, is(not(sameInstance(second))));
    }
}
