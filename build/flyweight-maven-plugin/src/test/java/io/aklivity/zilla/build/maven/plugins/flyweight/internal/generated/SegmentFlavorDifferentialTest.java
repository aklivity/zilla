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
package io.aklivity.zilla.build.maven.plugins.flyweight.internal.generated;

import static java.nio.ByteBuffer.allocateDirect;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.String8FW;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

/**
 * Writes with one generated flavour and reads with the other, so the two stay byte for byte compatible.
 * Each generated type joins this test as the segment flavour starts to differ for it.
 */
public class SegmentFlavorDifferentialTest
{
    private static final String VALUE = "Hello, world";

    @Test
    public void shouldReadString8WrittenByBufferFlavorWithSegmentFlavor()
    {
        final UnsafeBufferEx buffer = new UnsafeBufferEx(allocateDirect(64), 8, 48);

        final int limit = new String8FW.Builder().wrap(buffer, 0, buffer.capacity()).set(VALUE, UTF_8).build().limit();

        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW segment =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW();
        assertEquals(VALUE, segment.wrap(buffer, 0, limit).asString());
        assertEquals(limit, segment.limit());
    }

    @Test
    public void shouldReadString8WrittenBySegmentFlavorWithBufferFlavor()
    {
        final UnsafeBufferEx buffer = new UnsafeBufferEx(allocateDirect(64), 8, 48);

        final int limit = new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder()
            .wrap(buffer, 0, buffer.capacity()).set(VALUE, UTF_8).build().limit();

        final String8FW bufferFlavor = new String8FW();
        assertEquals(VALUE, bufferFlavor.wrap(buffer, 0, limit).asString());
        assertEquals(limit, bufferFlavor.limit());
    }

    @Test
    public void shouldWriteSameBytesWithBothFlavors()
    {
        final UnsafeBufferEx expected = new UnsafeBufferEx(allocateDirect(64), 8, 48);
        final UnsafeBufferEx actual = new UnsafeBufferEx(allocateDirect(64), 8, 48);

        final String8FW.Builder bufferFlavor = new String8FW.Builder();
        final io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder segmentFlavor =
            new io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.segment.String8FW.Builder();

        final int expectedLimit = bufferFlavor.wrap(expected, 0, expected.capacity()).set(VALUE, UTF_8).build().limit();
        final int actualLimit = segmentFlavor.wrap(actual, 0, actual.capacity()).set(VALUE, UTF_8).build().limit();

        final byte[] expectedBytes = new byte[expectedLimit];
        final byte[] actualBytes = new byte[actualLimit];
        expected.getBytes(0, expectedBytes);
        actual.getBytes(0, actualBytes);
        assertArrayEquals(expectedBytes, actualBytes);
    }
}
