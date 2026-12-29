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
package io.aklivity.zilla.config.binding.a2a.internal;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

import jakarta.json.bind.Jsonb;
import jakarta.json.bind.JsonbBuilder;
import jakarta.json.bind.JsonbConfig;

import org.junit.Before;
import org.junit.Test;

import io.aklivity.zilla.config.binding.a2a.A2aOptionsConfig;
import io.aklivity.zilla.config.binding.a2a.A2aTestPushMaskConfig;
import io.aklivity.zilla.config.engine.OptionsConfig;
import io.aklivity.zilla.runtime.common.yaml.json.YamlJson;

public class A2aPushExtensionTest
{
    private Jsonb jsonb;

    @Before
    public void initJson()
    {
        jsonb = JsonbBuilder.newBuilder()
            .withProvider(YamlJson.provider())
            .withConfig(new JsonbConfig().withAdapters(new A2aBindingInfo().options()))
            .build();
    }

    @Test
    public void shouldReadServerPushExtension()
    {
        String text =
            """
            push:
              exit: http0
              store: memory0
              mask:
                key: k1
            """;

        A2aOptionsConfig options = (A2aOptionsConfig) jsonb.fromJson(text, OptionsConfig.class);

        final A2aTestPushMaskConfig mask = options.push.ext(A2aTestPushMaskConfig.NAME, A2aTestPushMaskConfig.class);

        assertThat(mask, not(nullValue()));
        assertThat(mask.key, equalTo("k1"));
        assertThat(jsonb.toJson(options), equalTo(text));
    }

    @Test
    public void shouldReadServerPushWithoutExtension()
    {
        String text =
            """
            push:
              exit: http0
              store: memory0
            """;

        A2aOptionsConfig options = (A2aOptionsConfig) jsonb.fromJson(text, OptionsConfig.class);

        assertThat(options.push.ext(A2aTestPushMaskConfig.NAME, A2aTestPushMaskConfig.class), nullValue());
        assertThat(jsonb.toJson(options), equalTo(text));
    }
}
