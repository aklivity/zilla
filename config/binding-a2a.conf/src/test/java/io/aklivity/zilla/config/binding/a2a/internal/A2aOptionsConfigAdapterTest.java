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
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.instanceOf;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

import java.time.Duration;
import java.util.List;

import jakarta.json.bind.Jsonb;
import jakarta.json.bind.JsonbBuilder;
import jakarta.json.bind.JsonbConfig;
import jakarta.json.bind.JsonbException;

import org.junit.Before;
import org.junit.Test;

import io.aklivity.zilla.config.binding.a2a.A2aKeywordSearchIndexConfig;
import io.aklivity.zilla.config.binding.a2a.A2aOptionsConfig;
import io.aklivity.zilla.config.engine.OptionsConfig;
import io.aklivity.zilla.runtime.common.yaml.json.YamlJson;

public class A2aOptionsConfigAdapterTest
{
    private Jsonb jsonb;

    @Before
    public void initJson()
    {
        JsonbConfig config = new JsonbConfig()
            .withAdapters(new A2aOptionsConfigAdapter());
        jsonb = JsonbBuilder.newBuilder()
            .withProvider(YamlJson.provider())
            .withConfig(config)
            .build();
    }

    @Test
    public void shouldReadServerOptions()
    {
        String text =
            """
            authorization:
              test0:
                credentials: "Bearer {credentials}"
            """;

        A2aOptionsConfig options = (A2aOptionsConfig) jsonb.fromJson(text, OptionsConfig.class);

        assertThat(options, not(nullValue()));
        assertThat(options.authorization.name, equalTo("test0"));
        assertThat(options.authorization.credentials, equalTo("Bearer {credentials}"));
        assertThat(options.server, nullValue());
        assertThat(options.cache, nullValue());
    }

    @Test
    public void shouldWriteServerOptions()
    {
        A2aOptionsConfig options = A2aOptionsConfig.builder()
            .authorization()
                .name("test0")
                .credentials("Bearer {credentials}")
                .build()
            .build();

        String text = jsonb.toJson(options);

        assertThat(text, equalTo(
            """
            authorization:
              test0:
                credentials: "Bearer {credentials}"
            """));
    }

    @Test
    public void shouldRoundTripServerOptions()
    {
        String text =
            """
            authorization:
              test0:
                credentials: "Bearer {credentials}"
            """;

        OptionsConfig options = jsonb.fromJson(text, OptionsConfig.class);

        assertThat(jsonb.toJson(options), equalTo(text));
    }

    @Test
    public void shouldReadServerPush()
    {
        String text =
            """
            push:
              exit: http0
              allow:
                - "https://*.example.com/hooks/*"
              store: memory0
            """;

        A2aOptionsConfig options = (A2aOptionsConfig) jsonb.fromJson(text, OptionsConfig.class);

        assertThat(options.push, not(nullValue()));
        assertThat(options.push.exit, equalTo("http0"));
        assertThat(options.push.allow, contains("https://*.example.com/hooks/*"));
        assertThat(options.push.store, equalTo("memory0"));
    }

    @Test
    public void shouldWriteServerPush()
    {
        A2aOptionsConfig options = A2aOptionsConfig.builder()
            .push()
                .exit("http0")
                .allow(List.of("https://*.example.com/hooks/*"))
                .store("memory0")
                .build()
            .build();

        String text = jsonb.toJson(options);

        assertThat(text, equalTo(
            """
            push:
              exit: http0
              allow:
                - "https://*.example.com/hooks/*"
              store: memory0
            """));
    }

    @Test
    public void shouldRoundTripServerPush()
    {
        String text =
            """
            push:
              exit: http0
              store: memory0
            """;

        OptionsConfig options = jsonb.fromJson(text, OptionsConfig.class);

        assertThat(jsonb.toJson(options), equalTo(text));
    }

    @Test
    public void shouldReadServerAuthorizationWithoutCredentials()
    {
        String text =
            """
            authorization:
              test0: {}
            """;

        A2aOptionsConfig options = (A2aOptionsConfig) jsonb.fromJson(text, OptionsConfig.class);

        assertThat(options.authorization.name, equalTo("test0"));
        assertThat(options.authorization.credentials, nullValue());
    }

    @Test
    public void shouldReadEmptyOptions()
    {
        A2aOptionsConfig options = (A2aOptionsConfig) jsonb.fromJson("{}", OptionsConfig.class);

        assertThat(options, not(nullValue()));
        assertThat(options.authorization, nullValue());
        assertThat(options.server, nullValue());
        assertThat(options.cache, nullValue());
    }

    @Test
    public void shouldReadClientOptions()
    {
        String text =
            """
            server: "https://weather.example.com"
            authorization:
              test0:
                credentials: "Bearer {credentials}"
            """;

        A2aOptionsConfig options = (A2aOptionsConfig) jsonb.fromJson(text, OptionsConfig.class);

        assertThat(options.server, equalTo("https://weather.example.com"));
        assertThat(options.authorization.name, equalTo("test0"));
    }

    @Test
    public void shouldWriteClientOptions()
    {
        A2aOptionsConfig options = A2aOptionsConfig.builder()
            .server("https://weather.example.com")
            .authorization()
                .name("test0")
                .credentials("Bearer {credentials}")
                .build()
            .build();

        String text = jsonb.toJson(options);

        assertThat(text, equalTo(
            """
            server: "https://weather.example.com"
            authorization:
              test0:
                credentials: "Bearer {credentials}"
            """));
    }

    @Test
    public void shouldRoundTripClientOptions()
    {
        String text =
            """
            server: "http://localhost:8080/a2a"
            """;

        OptionsConfig options = jsonb.fromJson(text, OptionsConfig.class);

        assertThat(jsonb.toJson(options), equalTo(text));
    }

    @Test
    public void shouldReadProxyOptions()
    {
        String text =
            """
            cache:
              store: memory0
              ttl: PT10M
              authorization:
                test0:
                  credentials: test-token
              discovery:
                agent: discovery
                search:
                  limit: 5
                  fields:
                    - name
                    - description
                    - skills
                  weights:
                    name: 3
                    skills: 2
                    description: 1
                  type: keyword
            """;

        A2aOptionsConfig options = (A2aOptionsConfig) jsonb.fromJson(text, OptionsConfig.class);

        assertThat(options.cache.store, equalTo("memory0"));
        assertThat(options.cache.ttl, equalTo(Duration.ofMinutes(10)));
        assertThat(options.cache.authorization.name, equalTo("test0"));
        assertThat(options.cache.authorization.credentials, equalTo("test-token"));
        assertThat(options.cache.discovery.agent, equalTo("discovery"));
        assertThat(options.cache.discovery.search.limit, equalTo(5));
        assertThat(options.cache.discovery.search.fields, contains("name", "description", "skills"));
        assertThat(options.cache.discovery.search.weights.get("name"), equalTo(3.0));
        assertThat(options.cache.discovery.search.weights.get("skills"), equalTo(2.0));
        assertThat(options.cache.discovery.search.weights.get("description"), equalTo(1.0));
        assertThat(options.cache.discovery.search.indexes, hasSize(1));
        assertThat(options.cache.discovery.search.indexes.get(0), instanceOf(A2aKeywordSearchIndexConfig.class));
    }

    @Test
    public void shouldRoundTripProxyOptions()
    {
        String text =
            """
            cache:
              store: memory0
              ttl: PT10M
              authorization:
                test0:
                  credentials: test-token
              discovery:
                agent: discovery
                search:
                  limit: 5
                  fields:
                    - name
                    - description
                    - skills
                  weights:
                    name: 3
                    skills: 2
                    description: 1
                  type: keyword
            """;

        OptionsConfig options = jsonb.fromJson(text, OptionsConfig.class);

        assertThat(jsonb.toJson(options), equalTo(text));
    }

    @Test
    public void shouldReadProxyOptionsWithDefaults()
    {
        String text =
            """
            cache:
              store: memory0
              discovery:
                search: {}
            """;

        A2aOptionsConfig options = (A2aOptionsConfig) jsonb.fromJson(text, OptionsConfig.class);

        assertThat(options.cache.ttl, equalTo(Duration.ofMinutes(5)));
        assertThat(options.cache.authorization, nullValue());
        assertThat(options.cache.discovery.agent, equalTo("discovery"));
        assertThat(options.cache.discovery.search.limit, equalTo(5));
        assertThat(options.cache.discovery.search.fields, contains("name", "description", "skills"));
        assertThat(options.cache.discovery.search.weights, nullValue());
        assertThat(options.cache.discovery.search.indexes, hasSize(1));
    }

    @Test
    public void shouldReadProxyOptionsWithDiscoveryWithoutSearch()
    {
        String text =
            """
            cache:
              store: memory0
              discovery:
                agent: registry
            """;

        A2aOptionsConfig options = (A2aOptionsConfig) jsonb.fromJson(text, OptionsConfig.class);

        assertThat(options.cache.discovery.agent, equalTo("registry"));
        assertThat(options.cache.discovery.search, nullValue());
    }

    @Test
    public void shouldReadClientPushOptions()
    {
        String text =
            """
            server: "https://weather.example.com"
            push:
              url: "https://gateway.example.com/agents/push"
              store: push_store
            """;

        A2aOptionsConfig options = (A2aOptionsConfig) jsonb.fromJson(text, OptionsConfig.class);

        assertThat(options, not(nullValue()));
        assertThat(options.clientPush.url, equalTo("https://gateway.example.com/agents/push"));
        assertThat(options.clientPush.store, equalTo("push_store"));
    }

    @Test
    public void shouldWriteClientPushOptions()
    {
        A2aOptionsConfig options = A2aOptionsConfig.builder()
            .server("https://weather.example.com")
            .clientPush()
                .url("https://gateway.example.com/agents/push")
                .store("push_store")
                .build()
            .build();

        String text = jsonb.toJson(options);

        assertThat(text, equalTo(
            """
            server: "https://weather.example.com"
            push:
              url: "https://gateway.example.com/agents/push"
              store: push_store
            """));
    }

    @Test
    public void shouldReadClientPushAuthorization()
    {
        String text =
            """
            server: "https://weather.example.com"
            push:
              url: "https://gateway.example.com/agents/push"
              store: push_store
              authorization:
                oauth0:
                  credentials: "Bearer {credentials}"
            """;

        A2aOptionsConfig options = (A2aOptionsConfig) jsonb.fromJson(text, OptionsConfig.class);

        assertThat(options.clientPush.authorization, not(nullValue()));
        assertThat(options.clientPush.authorization.name, equalTo("oauth0"));
        assertThat(options.clientPush.authorization.credentials, equalTo("Bearer {credentials}"));
    }

    @Test
    public void shouldWriteClientPushAuthorization()
    {
        A2aOptionsConfig options = A2aOptionsConfig.builder()
            .server("https://weather.example.com")
            .clientPush()
                .url("https://gateway.example.com/agents/push")
                .store("push_store")
                .authorization()
                    .name("oauth0")
                    .credentials("Bearer {credentials}")
                    .build()
                .build()
            .build();

        String text = jsonb.toJson(options);

        assertThat(text, equalTo(
            """
            server: "https://weather.example.com"
            push:
              url: "https://gateway.example.com/agents/push"
              store: push_store
              authorization:
                oauth0:
                  credentials: "Bearer {credentials}"
            """));
    }

    @Test(expected = JsonbException.class)
    public void shouldRejectClientPushAuthorizationSchemeMissing()
    {
        String text =
            """
            server: "https://weather.example.com"
            push:
              url: "https://gateway.example.com/agents/push"
              store: push_store
              authorization:
                oauth0:
                  credentials: "{credentials}"
            """;

        jsonb.fromJson(text, OptionsConfig.class);
    }

    @Test(expected = JsonbException.class)
    public void shouldRejectClientPushAuthorizationValueMissing()
    {
        String text =
            """
            server: "https://weather.example.com"
            push:
              url: "https://gateway.example.com/agents/push"
              store: push_store
              authorization:
                oauth0:
                  credentials: "Bearer"
            """;

        jsonb.fromJson(text, OptionsConfig.class);
    }

    @Test
    public void shouldReadClientPushAuthorizationLiteral()
    {
        String text =
            """
            server: "https://weather.example.com"
            push:
              url: "https://gateway.example.com/agents/push"
              store: push_store
              authorization:
                oauth0:
                  credentials: "ApiKey fixed-token"
            """;

        A2aOptionsConfig options = (A2aOptionsConfig) jsonb.fromJson(text, OptionsConfig.class);

        assertThat(options.clientPush.authorization.credentials, equalTo("ApiKey fixed-token"));
    }
}
