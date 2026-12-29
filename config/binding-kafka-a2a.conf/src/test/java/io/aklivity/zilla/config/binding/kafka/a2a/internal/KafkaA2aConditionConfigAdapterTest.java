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
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

import jakarta.json.bind.Jsonb;
import jakarta.json.bind.JsonbBuilder;
import jakarta.json.bind.JsonbConfig;

import org.junit.Before;
import org.junit.Test;

import io.aklivity.zilla.config.binding.kafka.a2a.KafkaA2aConditionConfig;
import io.aklivity.zilla.runtime.common.yaml.json.YamlJson;

public class KafkaA2aConditionConfigAdapterTest
{
    private Jsonb jsonb;

    @Before
    public void initJson()
    {
        JsonbConfig config = new JsonbConfig()
            .withAdapters(new KafkaA2aConditionConfigAdapter());
        jsonb = JsonbBuilder.newBuilder()
            .withProvider(YamlJson.provider())
            .withConfig(config)
            .build();
    }

    @Test
    public void shouldReadCondition()
    {
        String yaml =
            """
            topic: a2a-requests
            reply-to: a2a-replies
            agent: weather
            operation: SendMessage
            """;

        KafkaA2aConditionConfig condition = jsonb.fromJson(yaml, KafkaA2aConditionConfig.class);

        assertThat(condition, not(nullValue()));
        assertThat(condition.topic, equalTo("a2a-requests"));
        assertThat(condition.replyTo, equalTo("a2a-replies"));
        assertThat(condition.agent, contains("weather"));
        assertThat(condition.operation, contains("SendMessage"));
    }

    @Test
    public void shouldReadConditionWithTopicAndReplyTo()
    {
        String yaml =
            """
            topic: a2a-requests
            reply-to: a2a-replies
            """;

        KafkaA2aConditionConfig condition = jsonb.fromJson(yaml, KafkaA2aConditionConfig.class);

        assertThat(condition.topic, equalTo("a2a-requests"));
        assertThat(condition.replyTo, equalTo("a2a-replies"));
        assertThat(condition.agent, nullValue());
        assertThat(condition.operation, nullValue());
    }

    @Test
    public void shouldReadConditionWithReplyToOnly()
    {
        String yaml =
            """
            reply-to: a2a-replies
            """;

        KafkaA2aConditionConfig condition = jsonb.fromJson(yaml, KafkaA2aConditionConfig.class);

        assertThat(condition.topic, nullValue());
        assertThat(condition.replyTo, equalTo("a2a-replies"));
    }

    @Test
    public void shouldReadConditionWithTopicOnly()
    {
        String yaml =
            """
            topic: a2a-requests
            """;

        KafkaA2aConditionConfig condition = jsonb.fromJson(yaml, KafkaA2aConditionConfig.class);

        assertThat(condition.topic, equalTo("a2a-requests"));
        assertThat(condition.replyTo, nullValue());
    }

    @Test
    public void shouldReadConditionWithArrays()
    {
        String yaml =
            """
            reply-to: a2a-replies
            agent:
              - weather
              - finance
            operation:
              - SendMessage
              - GetTask
            """;

        KafkaA2aConditionConfig condition = jsonb.fromJson(yaml, KafkaA2aConditionConfig.class);

        assertThat(condition.agent, contains("weather", "finance"));
        assertThat(condition.operation, contains("SendMessage", "GetTask"));
    }

    @Test
    public void shouldReadEmptyCondition()
    {
        KafkaA2aConditionConfig condition = jsonb.fromJson("{}", KafkaA2aConditionConfig.class);

        assertThat(condition.topic, nullValue());
        assertThat(condition.replyTo, nullValue());
        assertThat(condition.agent, nullValue());
        assertThat(condition.operation, nullValue());
    }

    @Test
    public void shouldWriteCondition()
    {
        KafkaA2aConditionConfig condition = KafkaA2aConditionConfig.builder()
            .topic("a2a-requests")
            .replyTo("a2a-replies")
            .agent("weather")
            .operation("SendMessage")
            .build();

        assertThat(jsonb.toJson(condition), equalTo(
            """
            topic: a2a-requests
            reply-to: a2a-replies
            agent: weather
            operation: SendMessage
            """));
    }

    @Test
    public void shouldWriteConditionWithMultipleValuesAsArrays()
    {
        KafkaA2aConditionConfig condition = KafkaA2aConditionConfig.builder()
            .replyTo("a2a-replies")
            .agent("weather")
            .agent("finance")
            .operation("SendMessage")
            .operation("GetTask")
            .build();

        String yaml = jsonb.toJson(condition);

        assertThat(yaml, containsString("reply-to: a2a-replies"));
        assertThat(yaml, containsString("- weather"));
        assertThat(yaml, containsString("- finance"));
        assertThat(yaml, containsString("- SendMessage"));
        assertThat(yaml, containsString("- GetTask"));
    }

    @Test
    public void shouldWriteConditionWithTopicAndReplyTo()
    {
        KafkaA2aConditionConfig condition = KafkaA2aConditionConfig.builder()
            .topic("a2a-requests")
            .replyTo("a2a-replies")
            .build();

        assertThat(jsonb.toJson(condition), equalTo(
            """
            topic: a2a-requests
            reply-to: a2a-replies
            """));
    }

    @Test
    public void shouldWriteConditionWithReplyToOnly()
    {
        KafkaA2aConditionConfig condition = KafkaA2aConditionConfig.builder()
            .replyTo("a2a-replies")
            .build();

        assertThat(jsonb.toJson(condition), equalTo(
            """
            reply-to: a2a-replies
            """));
    }

    @Test
    public void shouldWriteEmptyCondition()
    {
        assertThat(jsonb.toJson(KafkaA2aConditionConfig.builder().build()), equalTo("{}\n"));
    }
}
