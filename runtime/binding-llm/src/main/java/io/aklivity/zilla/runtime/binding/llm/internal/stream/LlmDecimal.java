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

final class LlmDecimal implements CharSequence
{
    private static final int MAX_DIGITS = 11;

    private final char[] digits = new char[MAX_DIGITS];

    private int offset = MAX_DIGITS;

    LlmDecimal of(
        int value)
    {
        long remaining = Math.abs((long) value);

        offset = MAX_DIGITS;

        do
        {
            digits[--offset] = (char) ('0' + remaining % 10);
            remaining /= 10;
        }
        while (remaining != 0);

        if (value < 0)
        {
            digits[--offset] = '-';
        }

        return this;
    }

    @Override
    public int length()
    {
        return MAX_DIGITS - offset;
    }

    @Override
    public char charAt(
        int index)
    {
        return digits[offset + index];
    }

    @Override
    public CharSequence subSequence(
        int start,
        int end)
    {
        return new String(digits, offset + start, end - start);
    }

    @Override
    public String toString()
    {
        return new String(digits, offset, length());
    }
}
