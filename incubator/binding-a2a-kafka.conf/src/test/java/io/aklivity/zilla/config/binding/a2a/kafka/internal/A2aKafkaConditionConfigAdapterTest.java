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

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaConditionConfig;
import io.aklivity.zilla.runtime.common.yaml.json.YamlJson;

public class A2aKafkaConditionConfigAdapterTest
{
    private Jsonb jsonb;

    @Before
    public void initJson()
    {
        JsonbConfig config = new JsonbConfig()
            .withAdapters(new A2aKafkaConditionConfigAdapter());
        jsonb = JsonbBuilder.newBuilder()
            .withProvider(YamlJson.provider())
            .withConfig(config)
            .build();
    }

    @Test
    public void shouldReadConditionWithStrings()
    {
        String yaml =
            """
            agent: weather
            operation: messageSend
            """;

        A2aKafkaConditionConfig condition = jsonb.fromJson(yaml, A2aKafkaConditionConfig.class);

        assertThat(condition, not(nullValue()));
        assertThat(condition.agent, contains("weather"));
        assertThat(condition.operation, contains("messageSend"));
    }

    @Test
    public void shouldReadConditionWithArrays()
    {
        String yaml =
            """
            agent:
              - weather
              - travel
            operation:
              - messageSend
              - tasksGet
            """;

        A2aKafkaConditionConfig condition = jsonb.fromJson(yaml, A2aKafkaConditionConfig.class);

        assertThat(condition.agent, contains("weather", "travel"));
        assertThat(condition.operation, contains("messageSend", "tasksGet"));
    }

    @Test
    public void shouldReadEmptyCondition()
    {
        A2aKafkaConditionConfig condition = jsonb.fromJson("{}", A2aKafkaConditionConfig.class);

        assertThat(condition.agent, nullValue());
        assertThat(condition.operation, nullValue());
    }

    @Test
    public void shouldWriteConditionWithSingleValuesAsStrings()
    {
        A2aKafkaConditionConfig condition = A2aKafkaConditionConfig.builder()
            .agent("weather")
            .operation("messageSend")
            .build();

        assertThat(jsonb.toJson(condition), equalTo(
            """
            agent: weather
            operation: messageSend
            """));
    }

    @Test
    public void shouldWriteConditionWithMultipleValuesAsArrays()
    {
        A2aKafkaConditionConfig condition = A2aKafkaConditionConfig.builder()
            .agent("weather")
            .agent("travel")
            .operation("messageSend")
            .operation("tasksGet")
            .build();

        String yaml = jsonb.toJson(condition);

        assertThat(yaml, containsString("- weather"));
        assertThat(yaml, containsString("- travel"));
        assertThat(yaml, containsString("- messageSend"));
        assertThat(yaml, containsString("- tasksGet"));
    }

    @Test
    public void shouldWriteEmptyCondition()
    {
        assertThat(jsonb.toJson(A2aKafkaConditionConfig.builder().build()), equalTo("{}\n"));
    }
}
