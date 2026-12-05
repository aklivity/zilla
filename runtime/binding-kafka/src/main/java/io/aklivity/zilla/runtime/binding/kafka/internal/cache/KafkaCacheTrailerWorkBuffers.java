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

import io.aklivity.zilla.runtime.common.agrona.buffer.DirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

// Working buffers for KafkaCacheTrailerEnvelope operations, each used only within a single call,
// so one instance per engine worker serves every envelope that worker owns
public final class KafkaCacheTrailerWorkBuffers
{
    private static final int NAME_MAX = 256;

    final MutableDirectBufferEx nameBuffer = new UnsafeBufferEx(new byte[NAME_MAX]);
    final MutableDirectBufferEx queryBuffer = new UnsafeBufferEx(new byte[NAME_MAX]);
    final DirectBufferEx queryView = new UnsafeBufferEx(new byte[0]);
    final DirectBufferEx storedNameView = new UnsafeBufferEx(new byte[0]);
    final DirectBufferEx storedValueView = new UnsafeBufferEx(new byte[0]);
}
