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
package io.aklivity.zilla.runtime.metrics.http.internal;

import static org.junit.Assert.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.Test;

import io.aklivity.zilla.config.engine.AttributeConfig;

public class HttpAttributeHelperTest
{
    private static final List<AttributeConfig> ATTRIBUTES = List.of(AttributeConfig.builder()
        .name("protocol")
        .value("sse")
        .build());

    @Test
    public void shouldIncludeLiteralAttributes()
    {
        final HttpAttributeHelper helper = new HttpAttributeHelper(ATTRIBUTES, label -> label.length());

        assertEquals(Map.of("protocol", "sse"), helper.extractRequestAttributes(null));
        assertEquals(Map.of("protocol", "sse"), helper.extractResponseAttributes(null));
        assertEquals("protocol=sse".length(), helper.computeAttributesId(helper.extractRequestAttributes(null)));
    }
}
