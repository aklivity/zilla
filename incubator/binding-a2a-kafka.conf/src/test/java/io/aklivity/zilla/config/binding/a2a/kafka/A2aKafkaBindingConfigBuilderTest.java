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
package io.aklivity.zilla.config.binding.a2a.kafka;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.instanceOf;
import static org.hamcrest.Matchers.nullValue;

import org.junit.Test;

import io.aklivity.zilla.config.binding.a2a.kafka.internal.A2aKafkaBindingInfo;
import io.aklivity.zilla.config.engine.KindConfig;

public class A2aKafkaBindingConfigBuilderTest
{
    @Test
    public void shouldBuildProxyBindingWithOptionsAndRoutes()
    {
        A2aKafkaBindingConfig binding = A2aKafkaBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.PROXY)
            .options()
                .topics()
                    .requests().name("x-requests").build()
                    .replies().name("x-replies").build()
                    .build()
                .correlation()
                    .operation("x-operation")
                    .agent("x-agent")
                    .correlationId("x-correlation-id")
                    .replyTo("x-reply-to")
                    .build()
                .build()
            .route()
                .exit("kafka0")
                .when()
                    .agent("weather")
                    .operation("SendMessage")
                    .operation("GetTask")
                    .build()
                .with()
                    .topic("a2a-requests")
                    .acks("leader_only")
                    .replyTo("a2a-replies")
                    .build()
                .build()
            .build();

        assertThat(binding.type, equalTo(A2aKafkaBindingInfo.TYPE));
        assertThat(binding.kind, equalTo(KindConfig.PROXY));

        A2aKafkaOptionsConfig options = (A2aKafkaOptionsConfig) binding.options;
        assertThat(options.correlation.operation, equalTo("x-operation"));
        assertThat(options.correlation.agent, equalTo("x-agent"));
        assertThat(options.correlation.correlationId, equalTo("x-correlation-id"));
        assertThat(options.correlation.replyTo, equalTo("x-reply-to"));
        assertThat(options.topics.requests.name, equalTo("x-requests"));
        assertThat(options.topics.replies.name, equalTo("x-replies"));

        assertThat(binding.routes, hasSize(1));
        assertThat(binding.routes.get(0).exit, equalTo("kafka0"));

        A2aKafkaConditionConfig condition = (A2aKafkaConditionConfig) binding.routes.get(0).when.get(0);
        assertThat(condition.agent, contains("weather"));
        assertThat(condition.operation, contains("SendMessage", "GetTask"));

        assertThat(binding.routes.get(0).with, instanceOf(A2aKafkaWithConfig.class));
        A2aKafkaWithConfig with = (A2aKafkaWithConfig) binding.routes.get(0).with;
        assertThat(with.topic, equalTo("a2a-requests"));
        assertThat(with.acks, equalTo("leader_only"));
        assertThat(with.replyTo, equalTo("a2a-replies"));
    }

    @Test
    public void shouldBuildProxyBindingWithDefaultHeaders()
    {
        A2aKafkaBindingConfig binding = A2aKafkaBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.PROXY)
            .options()
                .topics()
                    .requests().name("a2a-requests").build()
                    .replies().name("a2a-replies").build()
                    .build()
                .build()
            .route()
                .exit("kafka0")
                .with()
                    .topic("a2a-requests")
                    .replyTo("a2a-replies")
                    .build()
                .build()
            .build();

        A2aKafkaOptionsConfig options = (A2aKafkaOptionsConfig) binding.options;
        assertThat(options.correlation.operation, equalTo("zilla:operation"));
        assertThat(options.correlation.agent, equalTo("zilla:agent"));
        assertThat(options.correlation.correlationId, equalTo("zilla:correlation-id"));
        assertThat(options.correlation.replyTo, equalTo("zilla:reply-to"));
        assertThat(options.correlation.extensions, equalTo("zilla:extensions"));
        assertThat(options.correlation.credentials, equalTo("zilla:credentials"));
        assertThat(options.topics.requests.name, equalTo("a2a-requests"));
        assertThat(options.topics.replies.name, equalTo("a2a-replies"));

        A2aKafkaWithConfig with = (A2aKafkaWithConfig) binding.routes.get(0).with;
        assertThat(with.acks, equalTo("in_sync_replicas"));
    }

    @Test
    public void shouldBuildProxyBindingWithoutWith()
    {
        A2aKafkaBindingConfig binding = A2aKafkaBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.PROXY)
            .options()
                .topics()
                    .requests().name("a2a-requests").build()
                    .replies().name("a2a-replies").build()
                    .build()
                .build()
            .route()
                .exit("kafka0")
                .build()
            .build();

        assertThat(binding.routes.get(0).with, nullValue());
    }

    @Test
    public void shouldBuildProxyBindingWithNotificationsAndPush()
    {
        A2aKafkaBindingConfig binding = A2aKafkaBindingConfig.builder()
            .namespace("test")
            .name("app0")
            .kind(KindConfig.PROXY)
            .options()
                .topics()
                    .requests().name("a2a-requests").build()
                    .replies().name("a2a-replies").build()
                    .notifications().name("a2a-notifications").build()
                    .build()
                .correlation()
                    .pushId("x-push-id")
                    .build()
                .push()
                    .authorization()
                        .name("test1")
                        .credentials("Bearer {credentials}")
                        .build()
                    .build()
                .build()
            .build();

        A2aKafkaOptionsConfig options = (A2aKafkaOptionsConfig) binding.options;
        assertThat(options.topics.notifications.name, equalTo("a2a-notifications"));
        assertThat(options.correlation.pushId, equalTo("x-push-id"));
        assertThat(options.push.authorization.name, equalTo("test1"));
        assertThat(options.push.authorization.credentials, equalTo("Bearer {credentials}"));
    }

    @Test(expected = NullPointerException.class)
    public void shouldNotBuildOptionsWithoutTopics()
    {
        A2aKafkaOptionsConfig.builder()
            .build();
    }

    @Test(expected = NullPointerException.class)
    public void shouldNotBuildTopicsWithoutRequestsTopic()
    {
        A2aKafkaTopicsConfig.builder()
            .replies().name("a2a-replies").build()
            .build();
    }

    @Test(expected = NullPointerException.class)
    public void shouldNotBuildTopicsWithoutRepliesTopic()
    {
        A2aKafkaTopicsConfig.builder()
            .requests().name("a2a-requests").build()
            .build();
    }
}
