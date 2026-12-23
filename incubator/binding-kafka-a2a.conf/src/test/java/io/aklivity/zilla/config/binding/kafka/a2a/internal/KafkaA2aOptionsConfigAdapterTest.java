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
package io.aklivity.zilla.config.binding.kafka.a2a.internal;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

import jakarta.json.bind.Jsonb;
import jakarta.json.bind.JsonbBuilder;
import jakarta.json.bind.JsonbConfig;
import jakarta.json.bind.JsonbException;

import org.junit.Before;
import org.junit.Test;

import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aCorrelationConfig;
import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aOptionsConfig;
import io.aklivity.zilla.runtime.common.yaml.json.YamlJson;

public class KafkaA2aOptionsConfigAdapterTest
{
    private Jsonb jsonb;

    @Before
    public void initJson()
    {
        JsonbConfig config = new JsonbConfig()
            .withAdapters(new KafkaA2aOptionsConfigAdapter());
        jsonb = JsonbBuilder.newBuilder()
            .withProvider(YamlJson.provider())
            .withConfig(config)
            .build();
    }

    @Test
    public void shouldReadOptions()
    {
        String yaml =
            """
            entry:
              acks: leader_only
            correlation:
              headers:
                operation: x-operation
                agent: x-agent
                correlation-id: x-correlation-id
                config-id: x-config-id
                reply-to: x-reply-to
                extensions: x-extensions
                credentials: x-credentials
              topics:
                requests: x-requests
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options, not(nullValue()));
        assertThat(options.entry.acks, equalTo("leader_only"));
        assertThat(options.correlation.operation, equalTo("x-operation"));
        assertThat(options.correlation.agent, equalTo("x-agent"));
        assertThat(options.correlation.correlationId, equalTo("x-correlation-id"));
        assertThat(options.correlation.configId, equalTo("x-config-id"));
        assertThat(options.correlation.replyTo, equalTo("x-reply-to"));
        assertThat(options.correlation.extensions, equalTo("x-extensions"));
        assertThat(options.correlation.credentials, equalTo("x-credentials"));
        assertThat(options.correlation.requestsTopic, equalTo("x-requests"));
    }

    @Test
    public void shouldReadOptionsWithDefaultHeaders()
    {
        String yaml =
            """
            correlation:
              headers:
                agent: x-agent
              topics:
                requests: x-requests
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.correlation.operation, equalTo("zilla:operation"));
        assertThat(options.correlation.agent, equalTo("x-agent"));
        assertThat(options.correlation.correlationId, equalTo("zilla:correlation-id"));
        assertThat(options.correlation.configId, equalTo("zilla:config-id"));
        assertThat(options.correlation.replyTo, equalTo("zilla:reply-to"));
        assertThat(options.correlation.extensions, equalTo("zilla:extensions"));
        assertThat(options.correlation.credentials, equalTo("zilla:credentials"));
        assertThat(options.correlation.requestsTopic, equalTo("x-requests"));
    }

    @Test
    public void shouldReadOptionsWithTopicsOnly()
    {
        String yaml =
            """
            correlation:
              topics:
                requests: x-requests
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.correlation.requestsTopic, equalTo("x-requests"));
        assertThat(options.correlation.operation, equalTo("zilla:operation"));
        assertThat(options.correlation.agent, equalTo("zilla:agent"));
        assertThat(options.correlation.correlationId, equalTo("zilla:correlation-id"));
        assertThat(options.correlation.configId, equalTo("zilla:config-id"));
        assertThat(options.correlation.replyTo, equalTo("zilla:reply-to"));
        assertThat(options.correlation.extensions, equalTo("zilla:extensions"));
        assertThat(options.correlation.credentials, equalTo("zilla:credentials"));
    }

    @Test
    public void shouldReadOptionsWithAuthorization()
    {
        String yaml =
            """
            authorization:
              test0:
                credentials: "Bearer {credentials}"
            correlation:
              topics:
                requests: x-requests
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.authorization, not(nullValue()));
        assertThat(options.authorization.name, equalTo("test0"));
        assertThat(options.authorization.credentials, equalTo("Bearer {credentials}"));
        assertThat(options.correlation.requestsTopic, equalTo("x-requests"));
    }

    @Test
    public void shouldReadOptionsWithEntryAuthorization()
    {
        String yaml =
            """
            entry:
              authorization:
                test0:
                  credentials: token-1
            correlation:
              topics:
                requests: x-requests
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.entry, not(nullValue()));
        assertThat(options.entry.acks, equalTo("in_sync_replicas"));
        assertThat(options.entry.authorization.name, equalTo("test0"));
        assertThat(options.entry.authorization.credentials, equalTo("token-1"));
        assertThat(options.authorization, nullValue());
    }

    @Test
    public void shouldReadOptionsWithEntryAcks()
    {
        String yaml =
            """
            entry:
              acks: none
              authorization:
                test0:
                  credentials: token-1
            correlation:
              topics:
                requests: x-requests
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.entry.acks, equalTo("none"));
        assertThat(options.entry.authorization.name, equalTo("test0"));
    }

    @Test
    public void shouldReadOptionsWithoutEntry()
    {
        String yaml =
            """
            correlation:
              topics:
                requests: x-requests
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.entry, nullValue());
    }

    @Test
    public void shouldReadOptionsWithEntryWithoutAuthorization()
    {
        String yaml =
            """
            entry: {}
            correlation:
              topics:
                requests: x-requests
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.entry.acks, equalTo("in_sync_replicas"));
        assertThat(options.entry.authorization, nullValue());
    }

    @Test
    public void shouldReadOptionsWithoutAuthorization()
    {
        String yaml =
            """
            correlation:
              topics:
                requests: x-requests
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.authorization, nullValue());
    }

    @Test(expected = JsonbException.class)
    public void shouldNotReadOptionsWithoutCorrelation()
    {
        jsonb.fromJson("{}", KafkaA2aOptionsConfig.class);
    }

    @Test(expected = JsonbException.class)
    public void shouldNotReadOptionsWithEmptyCorrelation()
    {
        String yaml =
            """
            correlation: {}
            """;

        jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);
    }

    @Test(expected = JsonbException.class)
    public void shouldNotReadOptionsWithHeadersOnly()
    {
        String yaml =
            """
            correlation:
              headers:
                agent: x-agent
            """;

        jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);
    }

    @Test(expected = JsonbException.class)
    public void shouldNotReadOptionsWithoutRequestsTopic()
    {
        String yaml =
            """
            correlation:
              topics: {}
            """;

        jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);
    }

    @Test
    public void shouldWriteOptions()
    {
        KafkaA2aOptionsConfig options = KafkaA2aOptionsConfig.builder()
            .entry()
                .acks("none")
                .build()
            .correlation(KafkaA2aCorrelationConfig.builder()
                .operation("x-operation")
                .agent("x-agent")
                .correlationId("x-correlation-id")
                .configId("x-config-id")
                .replyTo("x-reply-to")
                .extensions("x-extensions")
                .credentials("x-credentials")
                .requestsTopic("x-requests")
                .build())
            .build();

        String yaml = jsonb.toJson(options);

        assertThat(yaml, equalTo(
            """
            correlation:
              headers:
                operation: x-operation
                agent: x-agent
                correlation-id: x-correlation-id
                config-id: x-config-id
                reply-to: x-reply-to
                extensions: x-extensions
                credentials: x-credentials
              topics:
                requests: x-requests
            entry:
              acks: none
            """));
    }

    @Test
    public void shouldWriteOptionsWithTopics()
    {
        KafkaA2aOptionsConfig options = KafkaA2aOptionsConfig.builder()
            .correlation()
                .requestsTopic("x-requests")
                .build()
            .build();

        String yaml = jsonb.toJson(options);

        assertThat(yaml, equalTo(
            """
            correlation:
              topics:
                requests: x-requests
            """));
    }

    @Test
    public void shouldWriteOptionsWithHeadersAndTopics()
    {
        KafkaA2aOptionsConfig options = KafkaA2aOptionsConfig.builder()
            .correlation()
                .agent("x-agent")
                .requestsTopic("x-requests")
                .build()
            .build();

        String yaml = jsonb.toJson(options);

        assertThat(yaml, equalTo(
            """
            correlation:
              headers:
                agent: x-agent
              topics:
                requests: x-requests
            """));
    }

    @Test
    public void shouldWriteOptionsWithAuthorization()
    {
        KafkaA2aOptionsConfig options = KafkaA2aOptionsConfig.builder()
            .correlation()
                .requestsTopic("x-requests")
                .build()
            .authorization()
                .name("test0")
                .credentials("Bearer {credentials}")
                .build()
            .build();

        String yaml = jsonb.toJson(options);

        assertThat(yaml, equalTo(
            """
            correlation:
              topics:
                requests: x-requests
            authorization:
              test0:
                credentials: "Bearer {credentials}"
            """));
    }

    @Test
    public void shouldWriteOptionsWithEntryAuthorization()
    {
        KafkaA2aOptionsConfig options = KafkaA2aOptionsConfig.builder()
            .entry()
                .authorization()
                    .name("test0")
                    .credentials("token-1")
                    .build()
                .build()
            .correlation()
                .requestsTopic("x-requests")
                .build()
            .build();

        String yaml = jsonb.toJson(options);

        assertThat(yaml, equalTo(
            """
            correlation:
              topics:
                requests: x-requests
            entry:
              authorization:
                test0:
                  credentials: token-1
            """));
    }

    @Test
    public void shouldWriteOptionsWithEntryAcksAndAuthorization()
    {
        KafkaA2aOptionsConfig options = KafkaA2aOptionsConfig.builder()
            .entry()
                .acks("leader_only")
                .authorization()
                    .name("test0")
                    .credentials("token-1")
                    .build()
                .build()
            .correlation()
                .requestsTopic("x-requests")
                .build()
            .build();

        String yaml = jsonb.toJson(options);

        assertThat(yaml, equalTo(
            """
            correlation:
              topics:
                requests: x-requests
            entry:
              acks: leader_only
              authorization:
                test0:
                  credentials: token-1
            """));
    }

    @Test
    public void shouldWriteOptionsWithEntryOmittingDefaultAcks()
    {
        KafkaA2aOptionsConfig options = KafkaA2aOptionsConfig.builder()
            .entry()
                .acks("in_sync_replicas")
                .build()
            .correlation()
                .requestsTopic("x-requests")
                .build()
            .build();

        String yaml = jsonb.toJson(options);

        assertThat(yaml, equalTo(
            """
            correlation:
              topics:
                requests: x-requests
            entry: {}
            """));
    }

    @Test
    public void shouldWriteOptionsWithEntryWithoutAuthorization()
    {
        KafkaA2aOptionsConfig options = KafkaA2aOptionsConfig.builder()
            .entry()
                .build()
            .correlation()
                .requestsTopic("x-requests")
                .build()
            .build();

        String yaml = jsonb.toJson(options);

        assertThat(yaml, equalTo(
            """
            correlation:
              topics:
                requests: x-requests
            entry: {}
            """));
    }

    @Test
    public void shouldWriteOptionsOmittingDefaultHeaders()
    {
        KafkaA2aOptionsConfig options = KafkaA2aOptionsConfig.builder()
            .correlation()
                .agent("x-agent")
                .requestsTopic("x-requests")
                .build()
            .build();

        String yaml = jsonb.toJson(options);

        assertThat(yaml, equalTo(
            """
            correlation:
              headers:
                agent: x-agent
              topics:
                requests: x-requests
            """));
    }
}
