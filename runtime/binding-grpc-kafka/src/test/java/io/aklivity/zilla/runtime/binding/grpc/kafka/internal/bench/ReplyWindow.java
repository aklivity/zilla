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
package io.aklivity.zilla.runtime.binding.grpc.kafka.internal.bench;

import static io.aklivity.zilla.runtime.engine.test.EngineBench.DEFAULT_WINDOW;

import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.binding.StreamState;
import io.aklivity.zilla.runtime.engine.internal.types.stream.WindowFW;
import io.aklivity.zilla.runtime.engine.test.EngineBench.Client;

/**
 * Opens the reply window of a {@code grpc} stream before the proxy has begun its reply, as the {@code grpc}
 * binding does for a stream that expects a response, so that a response which only the proxy can begin, once its
 * Kafka stream delivers a message, is not held back waiting for credit that is only granted after it begins.
 */
final class ReplyWindow
{
    private static final int WRITE_BUFFER_CAPACITY = 1024;

    private final WindowFW.Builder windowRW = new WindowFW.Builder();
    private final MutableDirectBufferEx writeBuffer = new UnsafeBufferEx(new byte[WRITE_BUFFER_CAPACITY]);

    void open(
        Client client)
    {
        client.replyWindow(DEFAULT_WINDOW);

        final WindowFW window = windowRW.wrap(writeBuffer, 0, writeBuffer.capacity())
            .originId(client.originId())
            .routedId(client.routedId())
            .streamId(client.replyId())
            .sequence(0L)
            .acknowledge(0L)
            .state(StreamState.openReply(StreamState.openInitial(0)))
            .maximum(DEFAULT_WINDOW)
            .budgetId(0L)
            .padding(0)
            .build();

        client.accept(window.typeId(), window.buffer(), window.offset(), window.sizeof());
    }
}
