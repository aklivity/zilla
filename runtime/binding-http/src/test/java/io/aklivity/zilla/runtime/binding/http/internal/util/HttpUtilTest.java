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

import static java.nio.charset.StandardCharsets.ISO_8859_1;
import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class HttpUtilTest
{
    @Test
    public void shouldAppendHeader()
    {
        StringBuilder message = new StringBuilder("...");
        HttpUtil.appendHeader(message, "Header", "header-value");
        assertEquals("...Header: header-value\r\n", message.toString());
    }

    @Test
    public void shouldInitCapInitialHeaderNameCharacter()
    {
        StringBuilder message = new StringBuilder();
        HttpUtil.appendHeader(message, "host", "value");
        assertEquals("Host: value\r\n", message.toString());
    }

    @Test
    public void shouldInitCapCharacterFollowingHyphen()
    {
        StringBuilder message = new StringBuilder();
        HttpUtil.appendHeader(message, "content-length", "14");
        assertEquals("Content-Length: 14\r\n", message.toString());
    }

    @Test
    public void shouldInitCapCharacterFollowingHyphenWithHyphenAtStart()
    {
        StringBuilder message = new StringBuilder();
        HttpUtil.appendHeader(message, "-name", "value");
        assertEquals("-Name: value\r\n", message.toString());
    }

    @Test
    public void shouldHandleHaderNameWithHyphenAtEnd()
    {
        StringBuilder message = new StringBuilder();
        HttpUtil.appendHeader(message, "name-", "value");
        assertEquals("Name-: value\r\n", message.toString());
    }

    @Test
    public void shouldHandleSingleHyhenHeaderName()
    {
        StringBuilder message = new StringBuilder();
        HttpUtil.appendHeader(message, "-", "value");
        assertEquals("-: value\r\n", message.toString());
    }

    @Test
    public void shouldHandleAllHyphensHeaderName()
    {
        StringBuilder message = new StringBuilder();
        HttpUtil.appendHeader(message, "---", "value");
        assertEquals("---: value\r\n", message.toString());
    }

    @Test
    public void shouldAcceptPathWithAllValidCharacters()
    {
        byte[] ascii = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~:/?#[]@!$&'()*+,;=%25"
            .getBytes(US_ASCII);
        assertTrue(HttpUtil.isPathValid(new UnsafeBufferEx(ascii)));
    }

    @Test
    public void shouldAcceptValidPathWithDifferentLength()
    {
        byte[] ascii0 = "".getBytes(US_ASCII);
        byte[] ascii1 = "/path".getBytes(US_ASCII);
        byte[] ascii2 = "/pathof8".getBytes(US_ASCII);
        byte[] ascii3 = "/pathof010".getBytes(US_ASCII);
        byte[] ascii4 = "/pathof000000016".getBytes(US_ASCII);
        byte[] ascii5 = "/pathof0000000017".getBytes(US_ASCII);

        assertTrue(HttpUtil.isPathValid(new UnsafeBufferEx(ascii0)));
        assertTrue(HttpUtil.isPathValid(new UnsafeBufferEx(ascii1)));
        assertTrue(HttpUtil.isPathValid(new UnsafeBufferEx(ascii2)));
        assertTrue(HttpUtil.isPathValid(new UnsafeBufferEx(ascii3)));
        assertTrue(HttpUtil.isPathValid(new UnsafeBufferEx(ascii4)));
        assertTrue(HttpUtil.isPathValid(new UnsafeBufferEx(ascii5)));
    }

    @Test
    public void shouldRejectInvalidAsciiSpaceCharacterInPath()
    {
        byte[] ascii0 = "/pathwith ".getBytes(US_ASCII);
        byte[] ascii1 = " /pathwith".getBytes(US_ASCII);
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii0)));
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii1)));
    }

    @Test
    public void shouldRejectInvalidAsciiDoubleQuotesCharacterInPath()
    {
        byte[] ascii0 = "/pathwith\"".getBytes(US_ASCII);
        byte[] ascii1 = "\"/pathwith".getBytes(US_ASCII);
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii0)));
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii1)));
    }

    @Test
    public void shouldRejectInvalidAsciiLessThanCharacterInPath()
    {
        byte[] ascii0 = "/pathwith<".getBytes(US_ASCII);
        byte[] ascii1 = "</pathwith".getBytes(US_ASCII);
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii0)));
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii1)));
    }

    @Test
    public void shouldRejectInvalidAsciiGreatThanCharacterInPath()
    {
        byte[] ascii0 = "/pathwith>".getBytes(US_ASCII);
        byte[] ascii1 = ">/pathwith".getBytes(US_ASCII);
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii0)));
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii1)));
    }

    @Test
    public void shouldRejectInvalidAsciiBackslashCharacterInPath()
    {
        byte[] ascii0 = "/pathwith\\".getBytes(US_ASCII);
        byte[] ascii1 = "\\/pathwith".getBytes(US_ASCII);
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii0)));
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii1)));
    }

    @Test
    public void shouldRejectInvalidAsciiCaretCharacterInPath()
    {
        byte[] ascii0 = "/pathwith^".getBytes(US_ASCII);
        byte[] ascii1 = "^/pathwith".getBytes(US_ASCII);
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii0)));
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii1)));
    }

    @Test
    public void shouldRejectInvalidAsciiGraveCharacterInPath()
    {
        byte[] ascii0 = "/pathwith`".getBytes(US_ASCII);
        byte[] ascii1 = "`/pathwith".getBytes(US_ASCII);
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii0)));
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii1)));
    }

    @Test
    public void shouldRejectInvalidAsciiOpenBraceCharacterInPath()
    {
        byte[] ascii0 = "/pathwith{".getBytes(US_ASCII);
        byte[] ascii1 = "{/pathwith".getBytes(US_ASCII);
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii0)));
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii1)));
    }

    @Test
    public void shouldRejectInvalidAsciiCloseBraceCharacterInPath()
    {
        byte[] ascii0 = "/pathwith}".getBytes(US_ASCII);
        byte[] ascii1 = "}/pathwith".getBytes(US_ASCII);
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii0)));
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii1)));
    }

    @Test
    public void shouldRejectInvalidAsciiVerticalBarCharacterInPath()
    {
        byte[] ascii0 = "/pathwith|".getBytes(US_ASCII);
        byte[] ascii1 = "|/pathwith".getBytes(US_ASCII);
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii0)));
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii1)));
    }

    @Test
    public void shouldRejectInvalidAsciiDeleteCharacterInPath()
    {
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(new byte[0x7F])));
    }

    @Test
    public void shouldRejectInvalidAsciiPercentCharacterNotFollowedByDigitsInPath()
    {
        byte[] ascii0 = "/path%2ith".getBytes(US_ASCII);
        byte[] ascii1 = "/path%a5ith".getBytes(US_ASCII);
        byte[] ascii2 = "/path%".getBytes(US_ASCII);
        byte[] ascii3 = "/pat%2j".getBytes(US_ASCII);
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii0)));
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii1)));
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii2)));
        assertFalse(HttpUtil.isPathValid(new UnsafeBufferEx(ascii3)));
    }

    @Test
    public void shouldAcceptValidAsciiPercentCharacterInPath()
    {
        byte[] ascii0 = "where=(UPPER(hazard_name)%20LIKE".getBytes(US_ASCII);
        assertTrue(HttpUtil.isPathValid(new UnsafeBufferEx(ascii0)));
    }

    @Test
    public void shouldPutHexLikeToHexString()
    {
        final UnsafeBufferEx buffer = new UnsafeBufferEx(new byte[16]);
        final int[] values = {0, 1, 9, 10, 15, 16, 255, 256, 4095, 4096, 65535, 65536, 0x7fffff, 0x0fffffff, Integer.MAX_VALUE};

        for (int value : values)
        {
            final String expected = Integer.toHexString(value);

            final int length = HttpUtil.putHex(buffer, 3, value);

            assertEquals(expected.length(), length);
            assertEquals(expected, buffer.getStringWithoutLengthAscii(3, length));
            assertEquals(expected.length(), HttpUtil.hexLength(value));
        }
    }

    @Test
    public void shouldParseHexLikeParseInt()
    {
        final String[] values = {"0", "1", "a", "A", "f", "F", "10", "ff", "FF", "100", "7fffff", "abcdef", "0123456", "fffffff"};

        for (String value : values)
        {
            final UnsafeBufferEx buffer = new UnsafeBufferEx(("xx" + value + "yy").getBytes(US_ASCII));

            assertEquals(Integer.parseInt(value, 16), HttpUtil.parseHex(buffer, 2, value.length()));
        }
    }

    @Test
    public void shouldNotParseHexWhenNotPlainHexDigits()
    {
        final String[] values = {"", "g", "-1", "+1", " 1", "1 ", "0x1", "12345678", "ffffffff", "1;ext"};

        for (String value : values)
        {
            final UnsafeBufferEx buffer = new UnsafeBufferEx(value.getBytes(US_ASCII));

            assertEquals(-1, HttpUtil.parseHex(buffer, 0, value.length()));
        }
    }

    @Test
    public void shouldAcceptFieldName()
    {
        final String[] names = {"x-test", "content-length", ":path", ":authority", "a", "x_y.z~1!#$%&'*+^`|"};

        for (String name : names)
        {
            assertTrue(name, HttpUtil.isFieldNameValid(buffer(name)));
        }
    }

    @Test
    public void shouldRejectFieldName()
    {
        final String[] names = {"", ":", "X-Test", "x test", "x-test\r\nx-injected", "x-test\n", "x-test\0", "x:test", "x-test ",
            "x(test)", "x\"test\"", "x/test", "xé"};

        for (String name : names)
        {
            assertFalse(name, HttpUtil.isFieldNameValid(buffer(name)));
        }
    }

    @Test
    public void shouldAcceptFieldValue()
    {
        final String[] values = {"", "a", "a b", "a\tb", "text/html; charset=UTF-8", "a:b", "é"};

        for (String value : values)
        {
            assertTrue(value, HttpUtil.isFieldValueValid(buffer(value)));
        }
    }

    @Test
    public void shouldRejectFieldValue()
    {
        final String[] values = {"a\r\nb: c", "a\rb", "a\nb", "a\0b", "\0", "\r", "\n", " a", "a ", "\ta", "a\t", " "};

        for (String value : values)
        {
            assertFalse(value, HttpUtil.isFieldValueValid(buffer(value)));
        }
    }

    @Test
    public void shouldAcceptLineSafe()
    {
        final String[] values = {"", "a", " a ", "a\tb", "\u00e9", "a: b"};

        for (String value : values)
        {
            assertTrue(value, HttpUtil.isLineSafe(buffer(value)));
        }
    }

    @Test
    public void shouldRejectLineSafe()
    {
        final String[] values = {"a\r\nb", "a\rb", "a\nb", "a\0b", "\r", "\n", "\0"};

        for (String value : values)
        {
            assertFalse(value, HttpUtil.isLineSafe(buffer(value)));
        }
    }

    @Test
    public void shouldAcceptToken()
    {
        final String[] methods = {"GET", "POST", "M-SEARCH", "CUSTOM_METHOD", "PATCH"};

        for (String method : methods)
        {
            assertTrue(method, HttpUtil.isTokenValid(buffer(method)));
        }
    }

    @Test
    public void shouldRejectToken()
    {
        final String[] methods = {"", "GE T", "GET /injected", "GET\r\n", "GET\0", "GET:", "GET/", "G(T)"};

        for (String method : methods)
        {
            assertFalse(method, HttpUtil.isTokenValid(buffer(method)));
        }
    }

    @Test
    public void shouldAcceptStatus()
    {
        final String[] statuses = {"200", "404", "599", "100"};

        for (String status : statuses)
        {
            assertTrue(status, HttpUtil.isStatusValid(buffer(status)));
        }
    }

    @Test
    public void shouldRejectStatus()
    {
        final String[] statuses = {"", "20", "2000", "20a", "200 OK", "200\r\nx-injected: yes", "-20", "+20", "2 0"};

        for (String status : statuses)
        {
            assertFalse(status, HttpUtil.isStatusValid(buffer(status)));
        }
    }

    @Test
    public void shouldAcceptScheme()
    {
        final String[] schemes = {"http", "https", "HTTP", "a1+-.b"};

        for (String scheme : schemes)
        {
            assertTrue(scheme, HttpUtil.isSchemeValid(buffer(scheme)));
        }
    }

    @Test
    public void shouldRejectScheme()
    {
        final String[] schemes = {"", "1http", "http\r\nx-injected: yes", "ht tp", "http:", "http\0", "-http"};

        for (String scheme : schemes)
        {
            assertFalse(scheme, HttpUtil.isSchemeValid(buffer(scheme)));
        }
    }

    @Test
    public void shouldAcceptTarget()
    {
        final String[] authorities = {"localhost", "localhost:8080", "example.com:443", "[::1]:8080", "user@host:80",
            "a-b.c_d~e%20", "/path?q=1#f", "caf\u00e9"};

        for (String authority : authorities)
        {
            assertTrue(authority, HttpUtil.isTargetValid(buffer(authority)));
        }
    }

    @Test
    public void shouldRejectTarget()
    {
        final String[] authorities = {"local host", "localhost\r\nx-injected: yes", "localhost\n", "localhost\0", " localhost",
            "localhost ", "local\thost", "localhost\u007f", "/a b"};

        for (String authority : authorities)
        {
            assertFalse(authority, HttpUtil.isTargetValid(buffer(authority)));
        }
    }

    private static UnsafeBufferEx buffer(
        String value)
    {
        return new UnsafeBufferEx(value.getBytes(ISO_8859_1));
    }

    @Test
    public void shouldParseLength()
    {
        assertEquals(0L, HttpUtil.parseLength("0", Integer.MAX_VALUE));
        assertEquals(11L, HttpUtil.parseLength("11", Integer.MAX_VALUE));
        assertEquals(7L, HttpUtil.parseLength("0007", Integer.MAX_VALUE));
        assertEquals(Integer.MAX_VALUE, HttpUtil.parseLength("2147483647", Integer.MAX_VALUE));
        assertEquals(999999999999999999L, HttpUtil.parseLength("999999999999999999", Long.MAX_VALUE));

        assertEquals(0L, HttpUtil.parseLength(buffer("0"), Integer.MAX_VALUE));
        assertEquals(11L, HttpUtil.parseLength(buffer("11"), Integer.MAX_VALUE));
        assertEquals(Integer.MAX_VALUE, HttpUtil.parseLength(buffer("2147483647"), Integer.MAX_VALUE));
        assertEquals(999999999999999999L, HttpUtil.parseLength(buffer("999999999999999999"), Long.MAX_VALUE));
    }

    @Test
    public void shouldRejectLength()
    {
        final String[] lengths = {"", "abc", "12a", "+5", "-1", " 5", "5 ", "1,2", "0x10", "1\r\n2", "2147483648",
            "99999999999", "9223372036854775808", "99999999999999999999", "٣"};

        for (String length : lengths)
        {
            assertEquals(length, -1L, HttpUtil.parseLength(length, Integer.MAX_VALUE));
            assertEquals(length, -1L, HttpUtil.parseLength(buffer(length), Integer.MAX_VALUE));
        }

        assertEquals(-1L, HttpUtil.parseLength("9223372036854775808", Long.MAX_VALUE));
        assertEquals(-1L, HttpUtil.parseLength(buffer("99999999999999999999"), Long.MAX_VALUE));
    }
}
