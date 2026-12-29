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
package io.aklivity.zilla.runtime.binding.kafka.a2a.internal.config;

import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Collections.emptyList;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.aklivity.zilla.config.engine.test.internal.model.config.TestModelConfig;
import io.aklivity.zilla.runtime.common.agrona.buffer.MutableDirectBufferEx;
import io.aklivity.zilla.runtime.common.agrona.buffer.UnsafeBufferEx;
import io.aklivity.zilla.runtime.engine.model.ModelStatus;
import io.aklivity.zilla.runtime.engine.test.internal.model.TestModelHandler;

public class KafkaA2aModelTest
{
    private final MutableDirectBufferEx value = new UnsafeBufferEx(new byte[256]);

    @Test
    public void shouldSupplyNoneWhenNoHandler()
    {
        assertSame(KafkaA2aModel.NONE, KafkaA2aModel.decoder(null, new UnsafeBufferEx(new byte[8]), () -> {}));
        assertSame(KafkaA2aModel.NONE, KafkaA2aModel.encoder(null, new UnsafeBufferEx(new byte[8]), () -> {}));
        assertFalse(KafkaA2aModel.NONE.active());
    }

    @Test
    public void shouldDecodeWholeValue()
    {
        KafkaA2aModel model = KafkaA2aModel.decoder(handler(5), new UnsafeBufferEx(new byte[256]), () -> {});

        assertTrue(model.active());
        assertEquals(ModelStatus.COMPLETE, model.transform(0L, 0L, 0L, value("hello"), 0, 5));
        assertValue(model, "hello");
    }

    @Test
    public void shouldEncodeWholeValue()
    {
        KafkaA2aModel model = KafkaA2aModel.encoder(handler(5), new UnsafeBufferEx(new byte[256]), () -> {});

        assertEquals(ModelStatus.COMPLETE, model.transform(0L, 0L, 0L, value("hello"), 0, 5));
        assertValue(model, "hello");
    }

    @Test
    public void shouldRejectInvalidValue()
    {
        KafkaA2aModel model = KafkaA2aModel.decoder(handler(5), new UnsafeBufferEx(new byte[256]), () -> {});

        assertEquals(ModelStatus.REJECTED, model.transform(0L, 0L, 0L, value("nope"), 0, 4));
    }

    @Test
    public void shouldTransformToLargerLength()
    {
        KafkaA2aModel model = KafkaA2aModel.decoder(handler(5, 8), new UnsafeBufferEx(new byte[256]), () -> {});

        assertEquals(ModelStatus.COMPLETE, model.transform(0L, 0L, 0L, value("hello"), 0, 5));
        assertEquals(8, model.produced());
    }

    @Test
    public void shouldTransformToSmallerLength()
    {
        KafkaA2aModel model = KafkaA2aModel.decoder(handler(5, 3), new UnsafeBufferEx(new byte[256]), () -> {});

        assertEquals(ModelStatus.COMPLETE, model.transform(0L, 0L, 0L, value("hello"), 0, 5));
        assertValue(model, "hel");
    }

    @Test
    public void shouldTransformAcrossOverflow()
    {
        KafkaA2aModel model = KafkaA2aModel.decoder(handler(5), new UnsafeBufferEx(new byte[2]), () -> {});

        assertEquals(ModelStatus.COMPLETE, model.transform(0L, 0L, 0L, value("hello"), 0, 5));
        assertValue(model, "hello");
    }

    @Test
    public void shouldTransformConsecutiveValues()
    {
        KafkaA2aModel model = KafkaA2aModel.decoder(handler(5), new UnsafeBufferEx(new byte[256]), () -> {});

        assertEquals(ModelStatus.COMPLETE, model.transform(0L, 0L, 0L, value("hello"), 0, 5));
        assertEquals(ModelStatus.COMPLETE, model.transform(0L, 0L, 0L, value("world"), 0, 5));
        assertValue(model, "world");
    }

    private static TestModelHandler handler(
        int length)
    {
        return new TestModelHandler(new TestModelConfig(length, emptyList(), true));
    }

    private static TestModelHandler handler(
        int length,
        int transformLength)
    {
        return new TestModelHandler(new TestModelConfig(length, emptyList(), true, transformLength));
    }

    private MutableDirectBufferEx value(
        String text)
    {
        value.putBytes(0, text.getBytes(UTF_8));
        return value;
    }

    private static void assertValue(
        KafkaA2aModel model,
        String expected)
    {
        byte[] actual = new byte[model.produced()];
        model.buffer().getBytes(0, actual);
        assertEquals(expected, new String(actual, UTF_8));
    }
}
