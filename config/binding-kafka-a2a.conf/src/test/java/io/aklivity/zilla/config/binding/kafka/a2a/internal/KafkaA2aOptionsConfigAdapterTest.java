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

import java.util.List;

import jakarta.json.bind.Jsonb;
import jakarta.json.bind.JsonbBuilder;
import jakarta.json.bind.JsonbConfig;
import jakarta.json.bind.JsonbException;

import org.junit.Before;
import org.junit.Test;

import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aOptionsConfig;
import io.aklivity.zilla.config.engine.test.internal.model.config.TestModelConfig;
import io.aklivity.zilla.runtime.common.yaml.json.YamlJson;

public class KafkaA2aOptionsConfigAdapterTest
{
    private Jsonb jsonb;

    @Before
    public void initJson()
    {
        JsonbConfig config = new JsonbConfig()
            .withAdapters(new KafkaA2aOptionsConfigAdapter(List.of()));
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
            topics:
              requests: x-requests
            correlation:
              headers:
                operation: x-operation
                agent: x-agent
                correlation-id: x-correlation-id
                reply-to: x-reply-to
                extensions: x-extensions
                credentials: x-credentials
                push-id: x-push-id
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options, not(nullValue()));
        assertThat(options.entry.acks, equalTo("leader_only"));
        assertThat(options.correlation.operation, equalTo("x-operation"));
        assertThat(options.correlation.agent, equalTo("x-agent"));
        assertThat(options.correlation.correlationId, equalTo("x-correlation-id"));
        assertThat(options.correlation.replyTo, equalTo("x-reply-to"));
        assertThat(options.correlation.extensions, equalTo("x-extensions"));
        assertThat(options.correlation.credentials, equalTo("x-credentials"));
        assertThat(options.correlation.pushId, equalTo("x-push-id"));
        assertThat(options.topics.requests.name, equalTo("x-requests"));
    }

    @Test
    public void shouldReadOptionsWithDefaultHeaders()
    {
        String yaml =
            """
            topics:
              requests: x-requests
            correlation:
              headers:
                agent: x-agent
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.correlation.operation, equalTo("zilla:operation"));
        assertThat(options.correlation.agent, equalTo("x-agent"));
        assertThat(options.correlation.correlationId, equalTo("zilla:correlation-id"));
        assertThat(options.correlation.replyTo, equalTo("zilla:reply-to"));
        assertThat(options.correlation.extensions, equalTo("zilla:extensions"));
        assertThat(options.correlation.credentials, equalTo("zilla:credentials"));
        assertThat(options.correlation.pushId, equalTo("zilla:push-id"));
        assertThat(options.topics.requests.name, equalTo("x-requests"));
    }

    @Test
    public void shouldReadOptionsWithTopicsOnly()
    {
        String yaml =
            """
            topics:
              requests: x-requests
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.topics.requests.name, equalTo("x-requests"));
        assertThat(options.topics.requests.value, nullValue());
        assertThat(options.topics.replies, nullValue());
        assertThat(options.topics.notifications, nullValue());
        assertThat(options.push, nullValue());
        assertThat(options.correlation.operation, equalTo("zilla:operation"));
        assertThat(options.correlation.agent, equalTo("zilla:agent"));
        assertThat(options.correlation.correlationId, equalTo("zilla:correlation-id"));
        assertThat(options.correlation.replyTo, equalTo("zilla:reply-to"));
        assertThat(options.correlation.extensions, equalTo("zilla:extensions"));
        assertThat(options.correlation.credentials, equalTo("zilla:credentials"));
        assertThat(options.correlation.pushId, equalTo("zilla:push-id"));
    }

    @Test
    public void shouldReadOptionsWithAuthorization()
    {
        String yaml =
            """
            authorization:
              test0:
                credentials: "Bearer {credentials}"
            topics:
              requests: x-requests
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.authorization, not(nullValue()));
        assertThat(options.authorization.name, equalTo("test0"));
        assertThat(options.authorization.credentials, equalTo("Bearer {credentials}"));
        assertThat(options.topics.requests.name, equalTo("x-requests"));
    }

    @Test
    public void shouldReadOptionsWithEntryAcks()
    {
        String yaml =
            """
            entry:
              acks: none
            topics:
              requests: x-requests
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.entry.acks, equalTo("none"));
    }

    @Test
    public void shouldReadOptionsWithoutEntry()
    {
        String yaml =
            """
            topics:
              requests: x-requests
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.entry, nullValue());
    }

    @Test
    public void shouldReadOptionsWithEmptyEntry()
    {
        String yaml =
            """
            entry: {}
            topics:
              requests: x-requests
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.entry.acks, equalTo("in_sync_replicas"));
    }

    @Test
    public void shouldReadOptionsWithoutAuthorization()
    {
        String yaml =
            """
            topics:
              requests: x-requests
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.authorization, nullValue());
    }

    @Test(expected = JsonbException.class)
    public void shouldNotReadOptionsWithoutTopics()
    {
        jsonb.fromJson("{}", KafkaA2aOptionsConfig.class);
    }

    @Test(expected = JsonbException.class)
    public void shouldNotReadOptionsWithoutRequestsTopic()
    {
        String yaml =
            """
            topics: {}
            """;

        jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);
    }

    @Test
    public void shouldReadOptionsWithTopicObjects()
    {
        String yaml =
            """
            topics:
              requests:
                name: x-requests
              notifications:
                name: x-notifications
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.topics.requests.name, equalTo("x-requests"));
        assertThat(options.topics.requests.value, nullValue());
        assertThat(options.topics.notifications.name, equalTo("x-notifications"));
        assertThat(options.topics.notifications.value, nullValue());
    }

    @Test
    public void shouldReadOptionsWithTopicStrings()
    {
        String yaml =
            """
            topics:
              requests: x-requests
              notifications: x-notifications
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.topics.requests.name, equalTo("x-requests"));
        assertThat(options.topics.requests.value, nullValue());
        assertThat(options.topics.notifications.name, equalTo("x-notifications"));
        assertThat(options.topics.notifications.value, nullValue());
    }

    @Test
    public void shouldReadOptionsWithTopicModels()
    {
        String yaml =
            """
            topics:
              requests:
                name: x-requests
                value:
                  model: test
              replies:
                value:
                  model: test
              notifications:
                name: x-notifications
                value:
                  model: test
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.topics.requests.name, equalTo("x-requests"));
        assertThat(options.topics.requests.value.model, equalTo("test"));
        assertThat(options.topics.replies.name, nullValue());
        assertThat(options.topics.replies.value.model, equalTo("test"));
        assertThat(options.topics.notifications.name, equalTo("x-notifications"));
        assertThat(options.topics.notifications.value.model, equalTo("test"));
    }

    @Test
    public void shouldReadOptionsWithPushAuthorization()
    {
        String yaml =
            """
            topics:
              requests: x-requests
              notifications: x-notifications
            push:
              authorization:
                guard1:
                  credentials: "Bearer {credentials}"
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.authorization, nullValue());
        assertThat(options.push.authorization.name, equalTo("guard1"));
        assertThat(options.push.authorization.credentials, equalTo("Bearer {credentials}"));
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
            topics:
              requests: x-requests
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.entry.acks, equalTo("in_sync_replicas"));
        assertThat(options.entry.authorization.name, equalTo("test0"));
        assertThat(options.entry.authorization.credentials, equalTo("token-1"));
        assertThat(options.authorization, nullValue());
    }

    @Test
    public void shouldReadOptionsWithEntryWithoutAuthorization()
    {
        String yaml =
            """
            entry: {}
            topics:
              requests: x-requests
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(options.entry.authorization, nullValue());
    }

    @Test
    public void shouldWriteOptions()
    {
        KafkaA2aOptionsConfig options = KafkaA2aOptionsConfig.builder()
            .entry()
                .acks("none")
                .build()
            .topics()
                .requests().name("x-requests").build()
                .build()
            .correlation()
                .operation("x-operation")
                .agent("x-agent")
                .correlationId("x-correlation-id")
                .replyTo("x-reply-to")
                .extensions("x-extensions")
                .credentials("x-credentials")
                .pushId("x-push-id")
                .build()
            .build();

        String yaml = jsonb.toJson(options);

        assertThat(yaml, equalTo(
            """
            entry:
              acks: none
            topics:
              requests: x-requests
            correlation:
              headers:
                operation: x-operation
                agent: x-agent
                correlation-id: x-correlation-id
                reply-to: x-reply-to
                extensions: x-extensions
                credentials: x-credentials
                push-id: x-push-id
            """));
    }

    @Test
    public void shouldWriteOptionsWithTopics()
    {
        KafkaA2aOptionsConfig options = KafkaA2aOptionsConfig.builder()
            .topics()
                .requests().name("x-requests").build()
                .build()
            .build();

        String yaml = jsonb.toJson(options);

        assertThat(yaml, equalTo(
            """
            topics:
              requests: x-requests
            """));
    }

    @Test
    public void shouldWriteOptionsWithHeadersAndTopics()
    {
        KafkaA2aOptionsConfig options = KafkaA2aOptionsConfig.builder()
            .topics()
                .requests().name("x-requests").build()
                .build()
            .correlation()
                .agent("x-agent")
                .build()
            .build();

        String yaml = jsonb.toJson(options);

        assertThat(yaml, equalTo(
            """
            topics:
              requests: x-requests
            correlation:
              headers:
                agent: x-agent
            """));
    }

    @Test
    public void shouldWriteOptionsWithAuthorization()
    {
        KafkaA2aOptionsConfig options = KafkaA2aOptionsConfig.builder()
            .topics()
                .requests().name("x-requests").build()
                .build()
            .authorization()
                .name("test0")
                .credentials("Bearer {credentials}")
                .build()
            .build();

        String yaml = jsonb.toJson(options);

        assertThat(yaml, equalTo(
            """
            authorization:
              test0:
                credentials: "Bearer {credentials}"
            topics:
              requests: x-requests
            """));
    }

    @Test
    public void shouldWriteOptionsWithEntryOmittingDefaultAcks()
    {
        KafkaA2aOptionsConfig options = KafkaA2aOptionsConfig.builder()
            .entry()
                .acks("in_sync_replicas")
                .build()
            .topics()
                .requests().name("x-requests").build()
                .build()
            .build();

        String yaml = jsonb.toJson(options);

        assertThat(yaml, equalTo(
            """
            entry: {}
            topics:
              requests: x-requests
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
            .topics()
                .requests().name("x-requests").build()
                .build()
            .build();

        String yaml = jsonb.toJson(options);

        assertThat(yaml, equalTo(
            """
            entry:
              acks: leader_only
              authorization:
                test0:
                  credentials: token-1
            topics:
              requests: x-requests
            """));
    }

    @Test
    public void shouldWriteOptionsWithTopicStrings()
    {
        KafkaA2aOptionsConfig options = KafkaA2aOptionsConfig.builder()
            .topics()
                .requests().name("x-requests").build()
                .notifications().name("x-notifications").build()
                .build()
            .build();

        String yaml = jsonb.toJson(options);

        assertThat(yaml, equalTo(
            """
            topics:
              requests: x-requests
              notifications: x-notifications
            """));
    }

    @Test
    public void shouldWriteOptionsWithTopicModels()
    {
        KafkaA2aOptionsConfig options = KafkaA2aOptionsConfig.builder()
            .topics()
                .requests().name("x-requests").value(TestModelConfig.builder().build()).build()
                .replies().value(TestModelConfig.builder().build()).build()
                .notifications().name("x-notifications").value(TestModelConfig.builder().build()).build()
                .build()
            .build();

        String yaml = jsonb.toJson(options);

        assertThat(yaml, equalTo(
            """
            topics:
              requests:
                name: x-requests
                value: test
              replies:
                value: test
              notifications:
                name: x-notifications
                value: test
            """));
    }

    @Test
    public void shouldWriteOptionsWithPushAuthorization()
    {
        KafkaA2aOptionsConfig options = KafkaA2aOptionsConfig.builder()
            .topics()
                .requests().name("x-requests").build()
                .notifications().name("x-notifications").build()
                .build()
            .push()
                .authorization()
                    .name("guard1")
                    .credentials("Bearer {credentials}")
                    .build()
                .build()
            .build();

        String yaml = jsonb.toJson(options);

        assertThat(yaml, equalTo(
            """
            topics:
              requests: x-requests
              notifications: x-notifications
            push:
              authorization:
                guard1:
                  credentials: "Bearer {credentials}"
            """));
    }

    @Test
    public void shouldRoundTripTopicStrings()
    {
        String yaml =
            """
            topics:
              requests: x-requests
              notifications: x-notifications
            """;

        KafkaA2aOptionsConfig options = jsonb.fromJson(yaml, KafkaA2aOptionsConfig.class);

        assertThat(jsonb.toJson(options), equalTo(yaml));
    }
}
