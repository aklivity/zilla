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
import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.aklivity.zilla.build.maven.plugins.flyweight.internal.test.types.networkOrder.UnionInteger24FW;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class UnionInteger24NetworkFWTest
{
    private static final int[] UNSIGNED_VALUES = {0, 1, 0x123456, 0x7FFFFF, 0x800000, 0x800001, 0xFFFFFF};
    private static final int[] SIGNED_VALUES = {0, 1, 0x123456, 0x7FFFFF, -0x800000, -0x7FFFFF, -1, -0x123456};

    private final MutableDirectBufferEx buffer = new UnsafeBufferEx(allocateDirect(32));
    private final UnionInteger24FW.Builder flyweightRW = new UnionInteger24FW.Builder();
    private final UnionInteger24FW flyweightRO = new UnionInteger24FW();

    @Test
    public void shouldReadBackSigned24AsWritten()
    {
        for (int value : SIGNED_VALUES)
        {
            int limit = flyweightRW.wrap(buffer, 4, 28).signed24(value).build().limit();

            assertEquals(value, flyweightRO.wrap(buffer, 4, limit).signed24());
        }
    }

    @Test
    public void shouldReadBackUnsigned24AsWritten()
    {
        for (int value : UNSIGNED_VALUES)
        {
            int limit = flyweightRW.wrap(buffer, 4, 28).unsigned24(value).build().limit();

            assertEquals(value, flyweightRO.wrap(buffer, 4, limit).unsigned24());
        }
    }
}
