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

import org.junit.Test;

public class LlmDecimalTest
{
    private final LlmDecimal decimal = new LlmDecimal();

    @Test
    public void shouldFormatLikeInteger()
    {
        final int[] values = {0, 1, 9, 10, 99, 100, 12345, -1, -10, 1_000_000, Integer.MAX_VALUE, Integer.MIN_VALUE};

        for (int value : values)
        {
            assertThat(decimal.of(value).toString(), equalTo(Integer.toString(value)));
        }
    }

    @Test
    public void shouldExposeCharacters()
    {
        decimal.of(-427);

        assertThat(decimal.length(), equalTo(4));
        assertThat(decimal.charAt(0), equalTo('-'));
        assertThat(decimal.charAt(3), equalTo('7'));
        assertThat(decimal.subSequence(1, 3).toString(), equalTo("42"));
    }

    @Test
    public void shouldReuseAcrossValues()
    {
        assertThat(decimal.of(123456).length(), equalTo(6));
        assertThat(decimal.of(7).toString(), equalTo("7"));
    }
}
