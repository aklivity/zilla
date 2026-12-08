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
package io.aklivity.zilla.runtime.binding.ws.internal.bench;

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;

/**
 * Walks websocket frames across data boundaries, counting complete frames and the data payload bytes they
 * carry, without allocating. It reads only lengths, so it applies equally to masked and unmasked frames.
 */
final class WsScanner
{
    private static final int MAX_HEADER_LENGTH = 14;

    private final byte[] header = new byte[MAX_HEADER_LENGTH];

    private int headerLength;
    private int headerRequired = 2;
    private long remaining;
    private boolean control;

    private int frames;
    private int controlFrames;
    private long payloadBytes;

    int frames()
    {
        return frames;
    }

    int controlFrames()
    {
        return controlFrames;
    }

    long payloadBytes()
    {
        return payloadBytes;
    }

    void scan(
        DirectBufferEx buffer,
        int offset,
        int limit)
    {
        int progress = offset;

        while (progress < limit)
        {
            if (remaining == 0 && headerLength < headerRequired)
            {
                header[headerLength++] = buffer.getByte(progress++);

                if (headerLength == 2)
                {
                    final int code = header[1] & 0x7f;
                    headerRequired = 2 + (code == 126 ? 2 : code == 127 ? 8 : 0) + ((header[1] & 0x80) != 0 ? 4 : 0);
                }

                if (headerLength == headerRequired)
                {
                    startPayload();
                }
            }
            else
            {
                final int available = (int) Math.min(remaining, limit - progress);
                progress += available;
                remaining -= available;
                payloadBytes += control ? 0 : available;

                if (remaining == 0)
                {
                    endFrame();
                }
            }
        }
    }

    private void startPayload()
    {
        final int code = header[1] & 0x7f;
        final int extended = code == 126 ? 2 : code == 127 ? 8 : 0;

        long length = code;
        if (extended != 0)
        {
            length = 0;
            for (int index = 0; index < extended; index++)
            {
                length = (length << 8) | (header[2 + index] & 0xff);
            }
        }

        control = (header[0] & 0x08) != 0;
        remaining = length;

        if (remaining == 0)
        {
            endFrame();
        }
    }

    private void endFrame()
    {
        frames++;
        controlFrames += control ? 1 : 0;
        headerLength = 0;
        headerRequired = 2;
    }
}
