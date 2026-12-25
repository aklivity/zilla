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
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.sameInstance;

import jakarta.json.bind.Jsonb;
import jakarta.json.bind.JsonbBuilder;
import jakarta.json.bind.JsonbConfig;

import org.junit.Before;
import org.junit.Test;

import io.aklivity.zilla.config.binding.a2a.A2aOptionsConfig;
import io.aklivity.zilla.config.binding.a2a.A2aTestPushEncryptionConfig;
import io.aklivity.zilla.config.engine.OptionsConfig;
import io.aklivity.zilla.runtime.common.yaml.json.YamlJson;

public class A2aPushEncryptionExtensionTest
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
    public void shouldReadServerPushEncryption()
    {
        String text =
            """
            push:
              exit: http0
              store: memory0
              encryption:
                vault:
                  push_vault:
                    - push-kek
                    - push-kek-previous
            """;

        A2aOptionsConfig options = (A2aOptionsConfig) jsonb.fromJson(text, OptionsConfig.class);

        A2aTestPushEncryptionConfig encryption = options.push.ext(
            A2aTestPushEncryptionConfig.NAME, A2aTestPushEncryptionConfig.class);
        assertThat(encryption.vault.name, equalTo("push_vault"));
        assertThat(encryption.keys, contains("push-kek", "push-kek-previous"));
        assertThat(options.refs(), contains(sameInstance(encryption.vault)));
    }

    @Test
    public void shouldReadClientPushEncryption()
    {
        String text =
            """
            push:
              url: https://gateway.example.com/agents/push
              path: /agents/push
              store: push0
              encryption:
                vault:
                  push_vault:
                    - push-kek
            """;

        A2aOptionsConfig options = (A2aOptionsConfig) jsonb.fromJson(text, OptionsConfig.class);

        A2aTestPushEncryptionConfig encryption = options.clientPush.ext(
            A2aTestPushEncryptionConfig.NAME, A2aTestPushEncryptionConfig.class);
        assertThat(encryption.vault.name, equalTo("push_vault"));
        assertThat(encryption.keys, contains("push-kek"));
        assertThat(options.refs(), hasSize(1));
    }

    @Test
    public void shouldReadPushWithoutEncryption()
    {
        String text =
            """
            push:
              exit: http0
              store: memory0
            """;

        A2aOptionsConfig options = (A2aOptionsConfig) jsonb.fromJson(text, OptionsConfig.class);

        assertThat(options.push.ext(A2aTestPushEncryptionConfig.NAME, A2aTestPushEncryptionConfig.class), nullValue());
        assertThat(options.refs(), empty());
    }

    @Test
    public void shouldWriteServerPushEncryption()
    {
        String text =
            """
            push:
              exit: http0
              store: memory0
              encryption:
                vault:
                  push_vault:
                    - push-kek
                    - push-kek-previous
            """;

        A2aOptionsConfig options = (A2aOptionsConfig) jsonb.fromJson(text, OptionsConfig.class);

        assertThat(jsonb.toJson(options, OptionsConfig.class), equalTo(text));
    }

    @Test
    public void shouldWriteClientPushEncryption()
    {
        String text =
            """
            push:
              url: "https://gateway.example.com/agents/push"
              path: /agents/push
              store: push0
              encryption:
                vault:
                  push_vault:
                    - push-kek
            """;

        A2aOptionsConfig options = (A2aOptionsConfig) jsonb.fromJson(text, OptionsConfig.class);

        assertThat(jsonb.toJson(options, OptionsConfig.class), equalTo(text));
    }
}
