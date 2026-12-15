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
package io.aklivity.zilla.runtime.binding.http.internal.util;

import static java.lang.Character.toUpperCase;
import static java.nio.charset.StandardCharsets.US_ASCII;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;

public final class HttpUtil
{
    private static final long ASCII_LOW_RANGE_LONG_MASK = 0xE0E0_E0E0_E0E0_E0E0L;
    private static final long ASCII_HIGH_RANGE_LONG_MASK = 0x8080_8080_8080_8080L;
    private static final byte ASCII_LOW_RANGE_MASK = (byte) 0xE0;
    private static final byte ASCII_HIGH_RANGE_MASK = -0x80;

    private static final byte ASCII_SPACE = 0x20;
    private static final byte ASCII_DOUBLE_QUOTES = 0x22;
    private static final byte ASCII_LESS_THAN = 0x3C;
    private static final byte ASCII_GREATER_THAN = 0x3E;
    private static final byte ASCII_BACKSLASH = 0x5C;
    private static final byte ASCII_CARET = 0x5E;
    private static final byte ASCII_GRAVE = 0x60;
    private static final byte ASCII_OPEN_BRACE = 0x7B;
    private static final byte ASCII_VERTICAL_BAR = 0x7C;
    private static final byte ASCII_CLOSE_BRACE = 0x7D;
    private static final byte ASCII_DELETE = 0x7F;

    private static final byte ASCII_PERCENT = 0x25;
    private static final int STATUS_CODE_LENGTH = 3;
    private static final int MAXIMUM_PARSED_LENGTH_DIGITS = 18;
    private static final byte ASCII_ZERO = 0x30;
    private static final byte ASCII_NINE = 0x39;
    private static final byte ASCII_UPPERCASE_A = 0x41;
    private static final byte ASCII_UPPERCASE_F = 0x46;
    private static final byte ASCII_LOWERCASE_A = 0x61;
    private static final byte ASCII_LOWERCASE_F = 0x66;
    private static final byte ASCII_UPPERCASE_Z = 0x5A;
    private static final byte ASCII_LOWERCASE_Z = 0x7A;
    private static final byte ASCII_CASE_BIT = 0x20;

    private static final byte ASCII_NUL = 0x00;
    private static final byte ASCII_HORIZONTAL_TAB = 0x09;
    private static final byte ASCII_LINE_FEED = 0x0A;
    private static final byte ASCII_CARRIAGE_RETURN = 0x0D;
    private static final byte ASCII_PLUS = 0x2B;
    private static final byte ASCII_HYPHEN = 0x2D;
    private static final byte ASCII_PERIOD = 0x2E;
    private static final byte ASCII_COLON = 0x3A;

    private static final byte[] TOKEN_SYMBOLS = "!#$%&'*+-.^_`|~".getBytes(US_ASCII);
    private static final boolean[] TOKEN_OCTETS = tokenOctets();

    private static final int MAXIMUM_PARSED_HEX_LENGTH = 7;
    private static final byte[] HEX_DIGITS = "0123456789abcdef".getBytes(US_ASCII);

    public static int hexLength(
        int value)
    {
        return Math.max((Integer.SIZE - Integer.numberOfLeadingZeros(value) + 3) >> 2, 1);
    }

    public static int putHex(
        MutableDirectBufferEx buffer,
        int index,
        int value)
    {
        final int length = hexLength(value);

        for (int digit = length - 1, remaining = value; digit >= 0; digit--, remaining >>>= 4)
        {
            buffer.putByte(index + digit, HEX_DIGITS[remaining & 0x0f]);
        }

        return length;
    }

    /**
     * @return the value of a plain run of one to seven hexadecimal digits, or -1 for anything else
     */
    public static int parseHex(
        DirectBufferEx buffer,
        int offset,
        int length)
    {
        int value = length >= 1 && length <= MAXIMUM_PARSED_HEX_LENGTH ? 0 : -1;

        for (int index = 0; value != -1 && index < length; index++)
        {
            final int digit = Character.digit(buffer.getByte(offset + index), 16);
            value = digit != -1 ? (value << 4) | digit : -1;
        }

        return value;
    }

    /**
     * @return the value of a plain run of one to eighteen decimal digits not above the maximum, or -1 for anything else
     */
    public static long parseLength(
        CharSequence value,
        long maximum)
    {
        final int length = value.length();

        long parsed = length >= 1 && length <= MAXIMUM_PARSED_LENGTH_DIGITS ? 0L : -1L;

        for (int index = 0; parsed != -1L && index < length; index++)
        {
            parsed = accumulateDigit(parsed, value.charAt(index));
        }

        return parsed <= maximum ? parsed : -1L;
    }

    public static long parseLength(
        DirectBufferEx value,
        long maximum)
    {
        final int length = value.capacity();

        long parsed = length >= 1 && length <= MAXIMUM_PARSED_LENGTH_DIGITS ? 0L : -1L;

        for (int index = 0; parsed != -1L && index < length; index++)
        {
            parsed = accumulateDigit(parsed, value.getByte(index));
        }

        return parsed <= maximum ? parsed : -1L;
    }

    public static void appendHeader(
        StringBuilder payload,
        String name,
        String value)
    {
        StringBuilder initCapsName = new StringBuilder(name);
        int fromIndex = 0;
        do
        {
            initCapsName.setCharAt(fromIndex, toUpperCase(initCapsName.charAt(fromIndex)));
            fromIndex = initCapsName.indexOf("-", fromIndex) + 1;
        } while (fromIndex > 0 && fromIndex < initCapsName.length());

        payload.append(initCapsName).append(": ").append(value).append("\r\n");
    }

    public static boolean isPathValid(
        DirectBufferEx path)
    {
        final int pathLength = path.capacity();
        boolean valid = true;
        int capacity = path.capacity();
        int index = 0;
        int longIteration = 0;

        long_loop:
        for (; capacity >= Long.BYTES; index += Long.BYTES, capacity -= Long.BYTES)
        {
            long candidate = path.getLong(index);

            if ((candidate & ASCII_LOW_RANGE_LONG_MASK) == 0L || (candidate & ASCII_HIGH_RANGE_LONG_MASK) != 0L)
            {
                valid = false;
                break long_loop;
            }

            longIteration = 0;
            while (candidate != 0L)
            {
                switch ((int)(candidate & 0x0000_0000_0000_00FFL))
                {
                case ASCII_PERCENT:
                    if (index + longIteration + 2 > pathLength)
                    {
                        valid = false;
                        break long_loop;
                    }

                    byte followedFirstByte = path.getByte(index + longIteration + 1);
                    byte followedSecondByte = path.getByte(index + longIteration + 2);
                    if (!percentEncoded(followedFirstByte, followedSecondByte))
                    {
                        valid = false;
                        break long_loop;
                    }
                    candidate >>= 8;
                    break;
                case ASCII_SPACE:
                case ASCII_DOUBLE_QUOTES:
                case ASCII_LESS_THAN:
                case ASCII_GREATER_THAN:
                case ASCII_BACKSLASH:
                case ASCII_CARET:
                case ASCII_GRAVE:
                case ASCII_OPEN_BRACE:
                case ASCII_VERTICAL_BAR:
                case ASCII_CLOSE_BRACE:
                case ASCII_DELETE:
                    valid = false;
                    break long_loop;
                default:
                    candidate >>= 8;
                    break;
                }
                longIteration++;
            }
        }

        if (valid)
        {
            byte_loop:
            for (; capacity > 0; capacity--, index++)
            {
                byte candidate = path.getByte(index);

                if ((candidate & ASCII_LOW_RANGE_MASK) == 0 || (candidate & ASCII_HIGH_RANGE_MASK) != 0)
                {
                    valid = false;
                    break byte_loop;
                }

                switch (candidate)
                {
                case ASCII_PERCENT:
                    if (capacity < 2)
                    {
                        valid = false;
                        break byte_loop;
                    }

                    byte followedFirsByte = path.getByte(index + 1);
                    byte followedSecondByte = path.getByte(index + 2);
                    if (!percentEncoded(followedFirsByte, followedSecondByte))
                    {
                        valid = false;
                        break byte_loop;
                    }
                    break;
                case ASCII_SPACE:
                case ASCII_DOUBLE_QUOTES:
                case ASCII_LESS_THAN:
                case ASCII_GREATER_THAN:
                case ASCII_BACKSLASH:
                case ASCII_CARET:
                case ASCII_GRAVE:
                case ASCII_OPEN_BRACE:
                case ASCII_VERTICAL_BAR:
                case ASCII_CLOSE_BRACE:
                case ASCII_DELETE:
                    valid = false;
                    break byte_loop;
                default:
                    break;
                }
            }
        }

        return valid;
    }

    public static boolean isFieldNameValid(
        DirectBufferEx name)
    {
        final int length = name.capacity();
        final int start = length > 0 && name.getByte(0) == ASCII_COLON ? 1 : 0;

        boolean valid = length > start;
        for (int index = start; valid && index < length; index++)
        {
            final byte octet = name.getByte(index);
            valid = isTokenOctet(octet) && (octet < ASCII_UPPERCASE_A || octet > ASCII_UPPERCASE_Z);
        }

        return valid;
    }

    public static boolean isFieldValueValid(
        DirectBufferEx value)
    {
        final int length = value.capacity();

        return isLineSafe(value) &&
            (length == 0 || !isWhitespace(value.getByte(0)) && !isWhitespace(value.getByte(length - 1)));
    }

    public static boolean isLineSafe(
        DirectBufferEx value)
    {
        final int length = value.capacity();

        boolean valid = true;
        for (int index = 0; valid && index < length; index++)
        {
            final byte octet = value.getByte(index);
            valid = octet != ASCII_NUL && octet != ASCII_LINE_FEED && octet != ASCII_CARRIAGE_RETURN;
        }

        return valid;
    }

    public static boolean isTokenValid(
        DirectBufferEx token)
    {
        final int length = token.capacity();

        boolean valid = length > 0;
        for (int index = 0; valid && index < length; index++)
        {
            valid = isTokenOctet(token.getByte(index));
        }

        return valid;
    }

    public static boolean isSchemeValid(
        DirectBufferEx scheme)
    {
        final int length = scheme.capacity();

        boolean valid = length > 0 && isAlpha(scheme.getByte(0));
        for (int index = 1; valid && index < length; index++)
        {
            final byte octet = scheme.getByte(index);
            valid = isAlpha(octet) || octet >= ASCII_ZERO && octet <= ASCII_NINE ||
                octet == ASCII_PLUS || octet == ASCII_HYPHEN || octet == ASCII_PERIOD;
        }

        return valid;
    }

    public static boolean isStatusValid(
        DirectBufferEx status)
    {
        final int length = status.capacity();

        boolean valid = length == STATUS_CODE_LENGTH;
        for (int index = 0; valid && index < length; index++)
        {
            final byte octet = status.getByte(index);
            valid = octet >= ASCII_ZERO && octet <= ASCII_NINE;
        }

        return valid;
    }

    public static boolean isTargetValid(
        DirectBufferEx target)
    {
        final int length = target.capacity();

        boolean valid = true;
        for (int index = 0; valid && index < length; index++)
        {
            final byte octet = target.getByte(index);
            valid = Byte.toUnsignedInt(octet) > ASCII_SPACE && octet != ASCII_DELETE;
        }

        return valid;
    }

    private static long accumulateDigit(
        long parsed,
        int octet)
    {
        return octet >= ASCII_ZERO && octet <= ASCII_NINE ? parsed * 10 + octet - ASCII_ZERO : -1L;
    }

    private static boolean isTokenOctet(
        byte octet)
    {
        return octet >= 0 && TOKEN_OCTETS[octet];
    }

    private static boolean isAlpha(
        byte octet)
    {
        final int lowercase = octet | ASCII_CASE_BIT;
        return lowercase >= ASCII_LOWERCASE_A && lowercase <= ASCII_LOWERCASE_Z;
    }

    private static boolean isWhitespace(
        byte octet)
    {
        return octet == ASCII_SPACE || octet == ASCII_HORIZONTAL_TAB;
    }

    private static boolean[] tokenOctets()
    {
        final boolean[] octets = new boolean[ASCII_DELETE + 1];
        for (byte delimiter : TOKEN_SYMBOLS)
        {
            octets[delimiter] = true;
        }
        for (int octet = ASCII_ZERO; octet <= ASCII_NINE; octet++)
        {
            octets[octet] = true;
        }
        for (int octet = ASCII_UPPERCASE_A; octet <= ASCII_UPPERCASE_Z; octet++)
        {
            octets[octet] = true;
            octets[octet | ASCII_CASE_BIT] = true;
        }
        return octets;
    }

    private static boolean percentEncoded(
        final byte followedFirstByte,
        final byte followedSecondByte)
    {
        boolean percentEncoded = true;

        if (followedFirstByte < ASCII_ZERO || followedFirstByte > ASCII_NINE)
        {
            percentEncoded = false;
        }

        if ((followedSecondByte < ASCII_ZERO || followedSecondByte > ASCII_NINE) &&
            (followedSecondByte < ASCII_UPPERCASE_A || followedSecondByte > ASCII_UPPERCASE_F) &&
            (followedSecondByte < ASCII_LOWERCASE_A || followedSecondByte > ASCII_LOWERCASE_F))
        {
            percentEncoded = false;
        }
        return percentEncoded;
    }

    private HttpUtil()
    {
        // utility class, no instances
    }
}
