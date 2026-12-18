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
package io.aklivity.zilla.config.engine;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;

import java.io.StringReader;

import jakarta.json.Json;
import jakarta.json.JsonObject;

import org.junit.Test;

import io.aklivity.zilla.config.engine.test.internal.vault.config.TestVaultOptionsConfig;
import io.aklivity.zilla.config.engine.test.internal.vault.config.TestVaultOptionsConfigAdapter;
import io.aklivity.zilla.config.engine.test.internal.vault.config.TestVaultSecretConfig;

public class TestVaultOptionsConfigAdapterTest
{
    private final TestVaultOptionsConfigAdapter adapter = new TestVaultOptionsConfigAdapter();

    @Test
    public void shouldReadSecretsWithIv()
    {
        String text =
            "{" +
                "\"secrets\":" +
                "{" +
                    "\"alias\": \"kek\", \"entry\": \"secret\", \"iv\": \"AAECAwQFBgcICQoL\"" +
                "}" +
            "}";

        JsonObject object = Json.createReader(new StringReader(text)).readObject();
        TestVaultOptionsConfig options = (TestVaultOptionsConfig) adapter.adaptFromJson(object);

        assertThat(options.secrets, hasSize(1));
        TestVaultSecretConfig secret = options.secrets.get(0);
        assertThat(secret.alias, equalTo("kek"));
        assertThat(secret.entry, equalTo("secret"));
        assertThat(secret.iv, equalTo("AAECAwQFBgcICQoL"));
    }

    @Test
    public void shouldReadSecretsArrayWithIv()
    {
        String text =
            "{" +
                "\"secrets\":" +
                "[" +
                    "{\"alias\": \"kek\", \"entry\": \"secret\", \"iv\": \"AAECAwQFBgcICQoL\"}," +
                    "{\"alias\": \"other\", \"entry\": \"other-secret\", \"iv\": \"CwoJCAcGBQQDAgEA\"}" +
                "]" +
            "}";

        JsonObject object = Json.createReader(new StringReader(text)).readObject();
        TestVaultOptionsConfig options = (TestVaultOptionsConfig) adapter.adaptFromJson(object);

        assertThat(options.secrets, hasSize(2));
        assertThat(options.secrets.get(0).iv, equalTo("AAECAwQFBgcICQoL"));
        assertThat(options.secrets.get(1).alias, equalTo("other"));
        assertThat(options.secrets.get(1).iv, equalTo("CwoJCAcGBQQDAgEA"));
    }

    @Test
    public void shouldWriteSecretsWithIv()
    {
        TestVaultOptionsConfig options = TestVaultOptionsConfig.builder()
            .secret("kek", "secret", "AAECAwQFBgcICQoL")
            .build();

        JsonObject object = adapter.adaptToJson(options);

        assertThat(object.toString(), equalTo(
            "{\"secrets\":{\"alias\":\"kek\",\"entry\":\"secret\",\"iv\":\"AAECAwQFBgcICQoL\"}}"));
    }

    @Test
    public void shouldWriteSecretsArrayWithIv()
    {
        TestVaultOptionsConfig options = TestVaultOptionsConfig.builder()
            .secret("kek", "secret", "AAECAwQFBgcICQoL")
            .secret("other", "other-secret", "CwoJCAcGBQQDAgEA")
            .build();

        JsonObject object = adapter.adaptToJson(options);

        assertThat(object.toString(), equalTo(
            "{\"secrets\":[" +
                "{\"alias\":\"kek\",\"entry\":\"secret\",\"iv\":\"AAECAwQFBgcICQoL\"}," +
                "{\"alias\":\"other\",\"entry\":\"other-secret\",\"iv\":\"CwoJCAcGBQQDAgEA\"}]}"));
    }
}
