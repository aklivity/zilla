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

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;

final class LlmUtf8Text implements CharSequence
{
    private static final char REPLACEMENT = '�';

    private char[] chars = new char[0];
    private int length;
    private boolean present;

    void set(
        DirectBufferEx value)
    {
        present = value != null;
        length = 0;

        if (present)
        {
            final int capacity = value.capacity();

            if (chars.length < capacity)
            {
                chars = new char[capacity];
            }

            int index = 0;
            while (index < capacity)
            {
                final int lead = value.getByte(index) & 0xff;
                final int units = lead < 0x80 ? 1 : lead >= 0xf0 ? 4 : lead >= 0xe0 ? 3 : lead >= 0xc0 ? 2 : 0;

                if (units == 1)
                {
                    chars[length++] = (char) lead;
                    index++;
                }
                else if (units > 1 && index + units <= capacity && continuation(value, index + 1, units - 1))
                {
                    index += append(value, index, units);
                }
                else
                {
                    chars[length++] = REPLACEMENT;
                    index++;
                }
            }
        }
    }

    boolean present()
    {
        return present;
    }

    @Override
    public int length()
    {
        return length;
    }

    @Override
    public char charAt(
        int index)
    {
        return chars[index];
    }

    @Override
    public CharSequence subSequence(
        int start,
        int end)
    {
        return new String(chars, start, end - start);
    }

    @Override
    public String toString()
    {
        return new String(chars, 0, length);
    }

    private int append(
        DirectBufferEx value,
        int index,
        int units)
    {
        final int lead = value.getByte(index) & 0xff;
        int codePoint = lead & (0xff >> (units + 1));

        for (int unit = 1; unit < units; unit++)
        {
            codePoint = codePoint << 6 | value.getByte(index + unit) & 0x3f;
        }

        if (codePoint >= Character.MIN_SUPPLEMENTARY_CODE_POINT)
        {
            chars[length++] = Character.highSurrogate(codePoint);
            chars[length++] = Character.lowSurrogate(codePoint);
        }
        else
        {
            chars[length++] = (char) codePoint;
        }

        return units;
    }

    private static boolean continuation(
        DirectBufferEx value,
        int index,
        int count)
    {
        boolean continued = true;

        for (int unit = 0; continued && unit < count; unit++)
        {
            continued = (value.getByte(index + unit) & 0xc0) == 0x80;
        }

        return continued;
    }
}
