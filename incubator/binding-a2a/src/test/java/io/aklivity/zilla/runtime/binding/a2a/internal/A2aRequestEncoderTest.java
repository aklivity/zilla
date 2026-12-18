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
package io.aklivity.zilla.runtime.binding.a2a.internal;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;

import org.junit.Test;

import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;

public class A2aRequestEncoderTest
{
    @Test
    public void shouldEncodeRequestEnvelope()
    {
        final UnsafeBufferEx buffer = new UnsafeBufferEx(new byte[256]);
        final A2aRequestEncoder encoder = new A2aRequestEncoder().wrap(buffer, 0);

        encoder.method("SendMessage").params().raw("{}").end();

        assertThat(buffer.getStringWithoutLengthUtf8(0, encoder.limit()),
            equalTo("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"SendMessage\",\"params\":{}}"));
    }
}
