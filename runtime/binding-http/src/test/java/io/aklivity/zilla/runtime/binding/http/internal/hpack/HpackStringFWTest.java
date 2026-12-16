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
package io.aklivity.zilla.runtime.binding.http.internal.hpack;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.stream.IntStream;

import org.junit.Test;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class HpackStringFWTest
{

    @Test
    public void encode()
    {
        String value = "custom-key";
        byte[] valueBytes = value.getBytes(US_ASCII);
        DirectBufferEx valueBuf = new UnsafeBufferEx(valueBytes);
        byte[] bytes = new byte[100];

        MutableDirectBufferEx buffer = new UnsafeBufferEx(bytes);
        HpackStringFW.Builder builder = new HpackStringFW.Builder();
        HpackStringFW fw = builder
                .wrap(buffer, 1, buffer.capacity())
                .string(value)
                .build();
        assertEquals((byte) 0x0a, bytes[1]);

        assertFalse(fw.huffman());
        assertEquals(valueBuf, fw.payload());
        assertEquals(value.length() + 2, fw.limit());
    }

    @Test
    public void decode()
    {
        String value = "custom-key";
        byte[] valueBytes = value.getBytes(US_ASCII);
        DirectBufferEx valueBuf = new UnsafeBufferEx(valueBytes);
        byte[] bytes = new byte[100];
        bytes[1] = (byte) valueBytes.length;
        System.arraycopy(valueBytes, 0, bytes, 2, value.length());

        DirectBufferEx buffer = new UnsafeBufferEx(bytes);
        HpackStringFW fw = new HpackStringFW()
                .wrap(buffer, 1, buffer.capacity());

        assertEquals(valueBuf, fw.payload());
        assertEquals(value.length() + 2, fw.limit());
    }

    @Test
    public void encode1()
    {
        StringBuilder sb = new StringBuilder();
        IntStream.range(0, 1337).forEach(x -> sb.append("a"));
        String value = sb.toString();
        byte[] valueBytes = value.getBytes(US_ASCII);
        DirectBufferEx valueBuf = new UnsafeBufferEx(valueBytes);
        byte[] bytes = new byte[2048];

        MutableDirectBufferEx buffer = new UnsafeBufferEx(bytes);
        HpackStringFW.Builder builder = new HpackStringFW.Builder();
        HpackStringFW fw = builder
                .wrap(buffer, 1, buffer.capacity())
                .string(value)
                .build();
        assertEquals((byte) 0x7f, bytes[1]);
        assertEquals((byte) 0xba, bytes[2]);
        assertEquals((byte) 0x09, bytes[3]);

        assertFalse(fw.huffman());
        assertEquals(valueBuf, fw.payload());
        assertEquals(value.length() + 4, fw.limit());
    }

    @Test
    public void decode1()
    {
        StringBuilder sb = new StringBuilder();
        IntStream.range(0, 1337).forEach(x -> sb.append("a"));
        String value = sb.toString();
        byte[] valueBytes = value.getBytes(US_ASCII);
        DirectBufferEx valueBuf = new UnsafeBufferEx(valueBytes);
        byte[] bytes = new byte[2048];
        bytes[1] = (byte) 0x7f;
        bytes[2] = (byte) 0xba;
        bytes[3] = (byte) 0x09;
        System.arraycopy(valueBytes, 0, bytes, 4, value.length());

        DirectBufferEx buffer = new UnsafeBufferEx(bytes);
        HpackStringFW fw = new HpackStringFW()
                .wrap(buffer, 1, buffer.capacity());

        assertEquals(valueBuf, fw.payload());
        assertEquals(value.length() + 4, fw.limit());
    }

    // Encodes string (passed as DirectBuffer)
    @Test
    public void encode2()
    {
        StringBuilder sb = new StringBuilder();
        IntStream.range(0, 1337).forEach(x -> sb.append("a"));
        String value = sb.toString();

        byte[] valueBytes = value.getBytes(US_ASCII);
        DirectBufferEx valueBuf = new UnsafeBufferEx(valueBytes);
        byte[] bytes = new byte[2048];

        MutableDirectBufferEx buffer = new UnsafeBufferEx(bytes);
        HpackStringFW.Builder builder = new HpackStringFW.Builder();
        HpackStringFW fw = builder
                .wrap(buffer, 1, buffer.capacity())
                .string(valueBuf, 0, valueBuf.capacity())
                .build();
        assertEquals((byte) 0x7f, bytes[1]);
        assertEquals((byte) 0xba, bytes[2]);
        assertEquals((byte) 0x09, bytes[3]);

        assertFalse(fw.huffman());
        assertEquals(valueBuf, fw.payload());
        assertEquals(value.length() + 4, fw.limit());
    }

    @Test
    public void decodeLengthOverflowingLimit()
    {
        // length = 2^31 - 1 would overflow limit arithmetic
        byte[] bytes = new byte[] {0x7f, (byte) 0x80, (byte) 0xff, (byte) 0xff, (byte) 0xff, 0x07, 0x00};
        DirectBufferEx buffer = new UnsafeBufferEx(bytes);
        HpackStringFW fw = new HpackStringFW().wrap(buffer, 0, buffer.capacity());

        assertTrue(fw.error());
    }

    @Test
    public void decodeLengthOverflowingInt()
    {
        byte[] bytes = new byte[] {0x7f, (byte) 0xff, (byte) 0xff, (byte) 0xff, (byte) 0xff, 0x07, 0x00};
        DirectBufferEx buffer = new UnsafeBufferEx(bytes);
        HpackStringFW fw = new HpackStringFW().wrap(buffer, 0, buffer.capacity());

        assertTrue(fw.error());
    }
}
