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
package io.aklivity.zilla.config.binding.a2a.kafka.internal;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

import jakarta.json.bind.Jsonb;
import jakarta.json.bind.JsonbBuilder;
import jakarta.json.bind.JsonbConfig;

import org.junit.Before;
import org.junit.Test;

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaOptionsConfig;
import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaTestMaskConfig;
import io.aklivity.zilla.config.engine.OptionsConfig;
import io.aklivity.zilla.runtime.common.yaml.json.YamlJson;

public class A2aKafkaOptionsExtensionTest
{
    private Jsonb jsonb;

    @Before
    public void initJson()
    {
        jsonb = JsonbBuilder.newBuilder()
            .withProvider(YamlJson.provider())
            .withConfig(new JsonbConfig().withAdapters(new A2aKafkaBindingInfo().options()))
            .build();
    }

    @Test
    public void shouldReadOptionsExtension()
    {
        String text =
            """
            topics:
              requests: a2a-requests
              replies: a2a-replies
            mask:
              key: k1
              refuse: "Bearer token-1"
            """;

        A2aKafkaOptionsConfig options = (A2aKafkaOptionsConfig) jsonb.fromJson(text, OptionsConfig.class);

        final A2aKafkaTestMaskConfig mask = options.ext(A2aKafkaTestMaskConfig.NAME, A2aKafkaTestMaskConfig.class);

        assertThat(mask, not(nullValue()));
        assertThat(mask.key, equalTo("k1"));
        assertThat(mask.refuse, equalTo("Bearer token-1"));
        assertThat(jsonb.toJson(options), equalTo(text));
    }

    @Test
    public void shouldReadOptionsWithoutExtension()
    {
        String text =
            """
            topics:
              requests: a2a-requests
              replies: a2a-replies
            """;

        A2aKafkaOptionsConfig options = (A2aKafkaOptionsConfig) jsonb.fromJson(text, OptionsConfig.class);

        assertThat(options.ext(A2aKafkaTestMaskConfig.NAME, A2aKafkaTestMaskConfig.class), nullValue());
        assertThat(jsonb.toJson(options), equalTo(text));
    }
}
