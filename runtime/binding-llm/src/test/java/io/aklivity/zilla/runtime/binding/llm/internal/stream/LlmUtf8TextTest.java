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

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;

import org.junit.Test;

import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class LlmUtf8TextTest
{
    private final LlmUtf8Text text = new LlmUtf8Text();

    @Test
    public void shouldDecodeUtf8LikeString()
    {
        final String[] values = {"", "chatcmpl_2", "gpt-4", "café", "€100", "a😀b", "\u0000\u007f\u0080߿ࠀ￿"};

        for (String value : values)
        {
            text.set(new UnsafeBufferEx(value.getBytes(UTF_8)));

            assertThat(text.present(), is(true));
            assertThat(text.toString(), equalTo(value));
            assertThat(text.length(), equalTo(value.length()));
        }
    }

    @Test
    public void shouldBeAbsentWhenNoValue()
    {
        text.set(new UnsafeBufferEx("x".getBytes(UTF_8)));
        text.set(null);

        assertThat(text.present(), is(false));
        assertThat(text.length(), equalTo(0));
    }

    @Test
    public void shouldReplaceMalformedBytes()
    {
        text.set(new UnsafeBufferEx(new byte[] {'a', (byte) 0xc3, 'b', (byte) 0xff, (byte) 0xe2, (byte) 0x82}));

        assertThat(text.toString(), equalTo("a�b���"));
    }

    @Test
    public void shouldReuseAcrossValues()
    {
        text.set(new UnsafeBufferEx("a longer value".getBytes(UTF_8)));
        text.set(new UnsafeBufferEx("short".getBytes(UTF_8)));

        assertThat(text.toString(), equalTo("short"));
        assertThat(text.subSequence(1, 3).toString(), equalTo("ho"));
    }
}
