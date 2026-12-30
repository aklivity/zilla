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
package io.aklivity.zilla.runtime.common.lang;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A non-negative whole amount, written as a number with an optional size suffix, such as {@code 1MB}.
 * Decimal suffixes {@code kB}, {@code MB}, {@code GB} and {@code TB} are powers of 1000, and binary
 * suffixes {@code KiB}, {@code MiB}, {@code GiB} and {@code TiB} are powers of 1024.
 */
public final class Quantity
{
    private static final Pattern PATTERN = Pattern.compile("(\\d+)(B|kB|MB|GB|TB|KiB|MiB|GiB|TiB)?");

    private static final Map<String, Long> MULTIPLIERS = Map.of(
        "B", 1L,
        "kB", 1_000L,
        "MB", 1_000_000L,
        "GB", 1_000_000_000L,
        "TB", 1_000_000_000_000L,
        "KiB", 1L << 10,
        "MiB", 1L << 20,
        "GiB", 1L << 30,
        "TiB", 1L << 40);

    private final long value;

    private Quantity(
        long value)
    {
        this.value = value;
    }

    /**
     * Parses a quantity.
     *
     * @param text  the text, such as {@code 100} or {@code 64KiB}
     * @return the quantity
     * @throws IllegalArgumentException  if the text is not a quantity, or is too large
     */
    public static Quantity parse(
        CharSequence text)
    {
        final Matcher matcher = PATTERN.matcher(text);
        if (!matcher.matches())
        {
            throw new IllegalArgumentException("Not a quantity: " + text);
        }

        final String suffix = matcher.group(2);
        final long multiplier = suffix != null ? MULTIPLIERS.get(suffix) : 1L;

        try
        {
            return new Quantity(Math.multiplyExact(Long.parseLong(matcher.group(1)), multiplier));
        }
        catch (ArithmeticException | NumberFormatException ex)
        {
            throw new IllegalArgumentException("Quantity too large: " + text, ex);
        }
    }

    public long value()
    {
        return value;
    }

    @Override
    public int hashCode()
    {
        return Long.hashCode(value);
    }

    @Override
    public boolean equals(
        Object obj)
    {
        return obj == this || obj instanceof Quantity that && that.value == value;
    }

    @Override
    public String toString()
    {
        return Long.toString(value);
    }
}
