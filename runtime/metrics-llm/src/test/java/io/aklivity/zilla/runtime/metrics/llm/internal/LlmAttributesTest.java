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
package io.aklivity.zilla.runtime.metrics.llm.internal;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.Test;

import io.aklivity.zilla.config.engine.AttributeConfig;
import io.aklivity.zilla.runtime.engine.EngineContext;

public class LlmAttributesTest
{
    private static final List<AttributeConfig> ATTRIBUTES = List.of(AttributeConfig.builder()
        .name("protocol")
        .value("sse")
        .build());

    @Test
    public void shouldIncludeLiteralAttributes()
    {
        final EngineContext context = mock(EngineContext.class);
        when(context.supplyTypeId("protocol=sse")).thenReturn(7);
        final LlmAttributes attributes = new LlmAttributes(ATTRIBUTES, context, name -> 0L, 0);

        attributes.request(1L, 0L, null);

        assertEquals(7, attributes.requestAttributesId(1L));
    }
}
