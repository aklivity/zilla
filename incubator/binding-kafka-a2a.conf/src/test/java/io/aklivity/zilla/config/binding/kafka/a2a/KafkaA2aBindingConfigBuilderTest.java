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
package io.aklivity.zilla.config.binding.kafka.a2a;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;

import org.junit.Test;

import io.aklivity.zilla.config.binding.kafka.a2a.internal.KafkaA2aBindingInfo;
import io.aklivity.zilla.config.engine.KindConfig;

public class KafkaA2aBindingConfigBuilderTest
{
    @Test
    public void shouldBuildRemoteServerBindingWithOptionsAndRoutes()
    {
        KafkaA2aBindingConfig binding = KafkaA2aBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.REMOTE_SERVER)
            .entry("kafka0")
            .options()
                .entry()
                    .acks("leader_only")
                    .build()
                .topics()
                    .requests().name("x-requests").build()
                    .notifications().name("x-notifications").build()
                    .build()
                .correlation()
                    .operation("x-operation")
                    .agent("x-agent")
                    .correlationId("x-correlation-id")
                    .replyTo("x-reply-to")
                    .extensions("x-extensions")
                    .pushId("x-push-id")
                    .build()
                .push()
                    .authorization()
                        .name("test1")
                        .credentials("Bearer {credentials}")
                        .build()
                    .build()
                .build()
            .route()
                .exit("a2a0")
                .when()
                    .topic("a2a-requests")
                    .replyTo("a2a-replies")
                    .agent("weather")
                    .operation("SendMessage")
                    .build()
                .build()
            .build();

        assertThat(binding.type, equalTo(KafkaA2aBindingInfo.TYPE));
        assertThat(binding.kind, equalTo(KindConfig.REMOTE_SERVER));
        assertThat(binding.entry, equalTo("kafka0"));

        KafkaA2aOptionsConfig options = (KafkaA2aOptionsConfig) binding.options;
        assertThat(options.entry.acks, equalTo("leader_only"));
        assertThat(options.correlation.operation, equalTo("x-operation"));
        assertThat(options.correlation.agent, equalTo("x-agent"));
        assertThat(options.correlation.correlationId, equalTo("x-correlation-id"));
        assertThat(options.correlation.replyTo, equalTo("x-reply-to"));
        assertThat(options.correlation.extensions, equalTo("x-extensions"));
        assertThat(options.correlation.pushId, equalTo("x-push-id"));
        assertThat(options.topics.requests.name, equalTo("x-requests"));
        assertThat(options.topics.notifications.name, equalTo("x-notifications"));
        assertThat(options.push.authorization.name, equalTo("test1"));
        assertThat(options.push.authorization.credentials, equalTo("Bearer {credentials}"));

        assertThat(binding.routes, hasSize(1));
        assertThat(binding.routes.get(0).exit, equalTo("a2a0"));
        assertThat(binding.routes.get(0).with, nullValue());

        KafkaA2aConditionConfig condition = (KafkaA2aConditionConfig) binding.routes.get(0).when.get(0);
        assertThat(condition.topic, equalTo("a2a-requests"));
        assertThat(condition.replyTo, equalTo("a2a-replies"));
        assertThat(condition.agent, contains("weather"));
        assertThat(condition.operation, contains("SendMessage"));
    }

    @Test
    public void shouldBuildRemoteServerBindingWithDefaultHeaders()
    {
        KafkaA2aBindingConfig binding = KafkaA2aBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.REMOTE_SERVER)
            .options()
                .topics()
                    .requests().name("a2a-requests").build()
                    .build()
                .build()
            .route()
                .exit("a2a0")
                .build()
            .build();

        KafkaA2aOptionsConfig options = (KafkaA2aOptionsConfig) binding.options;
        assertThat(options.entry, nullValue());
        assertThat(options.correlation.operation, equalTo("zilla:operation"));
        assertThat(options.correlation.agent, equalTo("zilla:agent"));
        assertThat(options.correlation.correlationId, equalTo("zilla:correlation-id"));
        assertThat(options.correlation.replyTo, equalTo("zilla:reply-to"));
        assertThat(options.correlation.extensions, equalTo("zilla:extensions"));
        assertThat(options.correlation.credentials, equalTo("zilla:credentials"));
        assertThat(options.topics.requests.name, equalTo("a2a-requests"));
    }

    @Test(expected = NullPointerException.class)
    public void shouldNotBuildOptionsWithoutTopics()
    {
        KafkaA2aOptionsConfig.builder()
            .build();
    }

    @Test(expected = NullPointerException.class)
    public void shouldNotBuildTopicsWithoutRequestsTopic()
    {
        KafkaA2aTopicsConfig.builder()
            .build();
    }

    @Test
    public void shouldBuildRemoteServerBindingWithConditionLists()
    {
        KafkaA2aBindingConfig binding = KafkaA2aBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.REMOTE_SERVER)
            .options()
                .topics()
                    .requests().name("a2a-requests").build()
                    .build()
                .build()
            .route()
                .exit("a2a0")
                .when()
                    .agent("weather")
                    .agent("finance")
                    .operation("SendMessage")
                    .operation("GetTask")
                    .build()
                .build()
            .build();

        KafkaA2aConditionConfig condition = (KafkaA2aConditionConfig) binding.routes.get(0).when.get(0);
        assertThat(condition.agent, contains("weather", "finance"));
        assertThat(condition.operation, contains("SendMessage", "GetTask"));
    }
}
