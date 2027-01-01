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
package io.aklivity.zilla.runtime.binding.kafka.internal.cache;

import java.util.zip.CRC32C;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;

public final class KafkaCacheChecksum
{
    private static final int CHUNK_BYTES = 1024;

    private final CRC32C checksum = new CRC32C();
    private final byte[] chunk = new byte[CHUNK_BYTES];

    // a mapped log buffer is read by several workers, so its position and limit must never change:
    // the region is read through absolute indexes in fixed-size chunks instead of through a view of the buffer
    public long compute(
        DirectBufferEx buffer,
        int index,
        int length)
    {
        checksum.reset();

        for (int offset = 0; offset < length; offset += CHUNK_BYTES)
        {
            final int size = Math.min(CHUNK_BYTES, length - offset);

            buffer.getBytes(index + offset, chunk, 0, size);
            checksum.update(chunk, 0, size);
        }

        return checksum.getValue();
    }
}
