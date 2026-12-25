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
import jakarta.json.bind.JsonbException;

import org.junit.Before;
import org.junit.Test;

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaCorrelationConfig;
import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaOptionsConfig;
import io.aklivity.zilla.runtime.common.yaml.json.YamlJson;

public class A2aKafkaOptionsConfigAdapterTest
{
    private Jsonb jsonb;

    @Before
    public void initJson()
    {
        JsonbConfig config = new JsonbConfig()
            .withAdapters(new A2aKafkaOptionsConfigAdapter());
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
                replies: x-replies
            """;

        A2aKafkaOptionsConfig options = jsonb.fromJson(yaml, A2aKafkaOptionsConfig.class);

        assertThat(options, not(nullValue()));
        assertThat(options.correlation.operation, equalTo("x-operation"));
        assertThat(options.correlation.agent, equalTo("x-agent"));
        assertThat(options.correlation.correlationId, equalTo("x-correlation-id"));
        assertThat(options.correlation.configId, equalTo("x-config-id"));
        assertThat(options.correlation.replyTo, equalTo("x-reply-to"));
        assertThat(options.correlation.extensions, equalTo("x-extensions"));
        assertThat(options.correlation.credentials, equalTo("x-credentials"));
        assertThat(options.correlation.requestsTopic, equalTo("x-requests"));
        assertThat(options.correlation.repliesTopic, equalTo("x-replies"));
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
                replies: x-replies
            """;

        A2aKafkaOptionsConfig options = jsonb.fromJson(yaml, A2aKafkaOptionsConfig.class);

        assertThat(options.correlation.operation, equalTo("zilla:operation"));
        assertThat(options.correlation.agent, equalTo("x-agent"));
        assertThat(options.correlation.correlationId, equalTo("zilla:correlation-id"));
        assertThat(options.correlation.configId, equalTo("zilla:config-id"));
        assertThat(options.correlation.replyTo, equalTo("zilla:reply-to"));
        assertThat(options.correlation.extensions, equalTo("zilla:extensions"));
        assertThat(options.correlation.credentials, equalTo("zilla:credentials"));
        assertThat(options.correlation.requestsTopic, equalTo("x-requests"));
        assertThat(options.correlation.repliesTopic, equalTo("x-replies"));
    }

    @Test
    public void shouldReadOptionsWithTopicsOnly()
    {
        String yaml =
            """
            correlation:
              topics:
                requests: x-requests
                replies: x-replies
            """;

        A2aKafkaOptionsConfig options = jsonb.fromJson(yaml, A2aKafkaOptionsConfig.class);

        assertThat(options.correlation.requestsTopic, equalTo("x-requests"));
        assertThat(options.correlation.repliesTopic, equalTo("x-replies"));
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
                replies: x-replies
            """;

        A2aKafkaOptionsConfig options = jsonb.fromJson(yaml, A2aKafkaOptionsConfig.class);

        assertThat(options.authorization, not(nullValue()));
        assertThat(options.authorization.name, equalTo("test0"));
        assertThat(options.authorization.credentials, equalTo("Bearer {credentials}"));
        assertThat(options.correlation.requestsTopic, equalTo("x-requests"));
        assertThat(options.correlation.repliesTopic, equalTo("x-replies"));
    }

    @Test
    public void shouldReadOptionsWithoutAuthorization()
    {
        String yaml =
            """
            correlation:
              topics:
                requests: x-requests
                replies: x-replies
            """;

        A2aKafkaOptionsConfig options = jsonb.fromJson(yaml, A2aKafkaOptionsConfig.class);

        assertThat(options.authorization, nullValue());
    }

    @Test(expected = JsonbException.class)
    public void shouldNotReadOptionsWithoutCorrelation()
    {
        jsonb.fromJson("{}", A2aKafkaOptionsConfig.class);
    }

    @Test(expected = JsonbException.class)
    public void shouldNotReadOptionsWithEmptyCorrelation()
    {
        String yaml =
            """
            correlation: {}
            """;

        jsonb.fromJson(yaml, A2aKafkaOptionsConfig.class);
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

        jsonb.fromJson(yaml, A2aKafkaOptionsConfig.class);
    }

    @Test(expected = JsonbException.class)
    public void shouldNotReadOptionsWithoutRequestsTopic()
    {
        String yaml =
            """
            correlation:
              topics:
                replies: x-replies
            """;

        jsonb.fromJson(yaml, A2aKafkaOptionsConfig.class);
    }

    @Test(expected = JsonbException.class)
    public void shouldNotReadOptionsWithoutRepliesTopic()
    {
        String yaml =
            """
            correlation:
              topics:
                requests: x-requests
            """;

        jsonb.fromJson(yaml, A2aKafkaOptionsConfig.class);
    }

    @Test
    public void shouldWriteOptions()
    {
        A2aKafkaOptionsConfig options = A2aKafkaOptionsConfig.builder()
            .correlation(A2aKafkaCorrelationConfig.builder()
                .operation("x-operation")
                .agent("x-agent")
                .correlationId("x-correlation-id")
                .configId("x-config-id")
                .replyTo("x-reply-to")
                .extensions("x-extensions")
                .credentials("x-credentials")
                .requestsTopic("x-requests")
                .repliesTopic("x-replies")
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
                replies: x-replies
            """));
    }

    @Test
    public void shouldWriteOptionsWithTopics()
    {
        A2aKafkaOptionsConfig options = A2aKafkaOptionsConfig.builder()
            .correlation()
                .requestsTopic("x-requests")
                .repliesTopic("x-replies")
                .build()
            .build();

        String yaml = jsonb.toJson(options);

        assertThat(yaml, equalTo(
            """
            correlation:
              topics:
                requests: x-requests
                replies: x-replies
            """));
    }

    @Test
    public void shouldWriteOptionsWithAuthorization()
    {
        A2aKafkaOptionsConfig options = A2aKafkaOptionsConfig.builder()
            .correlation()
                .requestsTopic("x-requests")
                .repliesTopic("x-replies")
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
                replies: x-replies
            authorization:
              test0:
                credentials: "Bearer {credentials}"
            """));
    }

    @Test
    public void shouldWriteOptionsOmittingDefaultHeaders()
    {
        A2aKafkaOptionsConfig options = A2aKafkaOptionsConfig.builder()
            .correlation()
                .agent("x-agent")
                .requestsTopic("x-requests")
                .repliesTopic("x-replies")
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
                replies: x-replies
            """));
    }
}
