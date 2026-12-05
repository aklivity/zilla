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

import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaCapability;
import io.aklivity.zilla.config.binding.a2a.kafka.A2aKafkaWithConfig;
import io.aklivity.zilla.runtime.common.yaml.json.YamlJson;

public class A2aKafkaWithConfigAdapterTest
{
    private Jsonb jsonb;

    @Before
    public void initJson()
    {
        JsonbConfig config = new JsonbConfig()
            .withAdapters(new A2aKafkaWithConfigAdapter());
        jsonb = JsonbBuilder.newBuilder()
            .withProvider(YamlJson.provider())
            .withConfig(config)
            .build();
    }

    @Test
    public void shouldReadFetch()
    {
        String yaml =
            """
            capability: fetch
            topic: a2a-events
            """;

        A2aKafkaWithConfig with = jsonb.fromJson(yaml, A2aKafkaWithConfig.class);

        assertThat(with, not(nullValue()));
        assertThat(with.capability, equalTo(A2aKafkaCapability.FETCH));
        assertThat(with.topic, equalTo("a2a-events"));
        assertThat(with.replyTo, nullValue());
    }

    @Test
    public void shouldReadProduce()
    {
        String yaml =
            """
            capability: produce
            topic: a2a-requests
            acks: leader_only
            reply-to: a2a-replies
            """;

        A2aKafkaWithConfig with = jsonb.fromJson(yaml, A2aKafkaWithConfig.class);

        assertThat(with.capability, equalTo(A2aKafkaCapability.PRODUCE));
        assertThat(with.topic, equalTo("a2a-requests"));
        assertThat(with.acks, equalTo("leader_only"));
        assertThat(with.replyTo, equalTo("a2a-replies"));
    }

    @Test
    public void shouldReadProduceWithDefaultAcks()
    {
        String yaml =
            """
            capability: produce
            topic: a2a-requests
            reply-to: a2a-replies
            """;

        A2aKafkaWithConfig with = jsonb.fromJson(yaml, A2aKafkaWithConfig.class);

        assertThat(with.acks, equalTo("in_sync_replicas"));
    }

    @Test
    public void shouldWriteFetch()
    {
        A2aKafkaWithConfig with = A2aKafkaWithConfig.builder()
            .capability(A2aKafkaCapability.FETCH)
            .topic("a2a-events")
            .build();

        assertThat(jsonb.toJson(with), equalTo(
            """
            capability: fetch
            topic: a2a-events
            """));
    }

    @Test
    public void shouldWriteProduce()
    {
        A2aKafkaWithConfig with = A2aKafkaWithConfig.builder()
            .capability(A2aKafkaCapability.PRODUCE)
            .topic("a2a-requests")
            .acks("leader_only")
            .replyTo("a2a-replies")
            .build();

        assertThat(jsonb.toJson(with), equalTo(
            """
            capability: produce
            topic: a2a-requests
            acks: leader_only
            reply-to: a2a-replies
            """));
    }

    @Test
    public void shouldWriteProduceOmittingDefaultAcks()
    {
        A2aKafkaWithConfig with = A2aKafkaWithConfig.builder()
            .capability(A2aKafkaCapability.PRODUCE)
            .topic("a2a-requests")
            .replyTo("a2a-replies")
            .build();

        assertThat(jsonb.toJson(with), equalTo(
            """
            capability: produce
            topic: a2a-requests
            reply-to: a2a-replies
            """));
    }

    @Test
    public void shouldResolveCapabilityByName()
    {
        assertThat(A2aKafkaCapability.of("fetch"), equalTo(A2aKafkaCapability.FETCH));
        assertThat(A2aKafkaCapability.of("produce"), equalTo(A2aKafkaCapability.PRODUCE));
        assertThat(A2aKafkaCapability.of("unknown"), nullValue());
        assertThat(A2aKafkaCapability.FETCH.asString(), equalTo("fetch"));
        assertThat(A2aKafkaCapability.PRODUCE.asString(), equalTo("produce"));
    }
}
