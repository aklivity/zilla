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
package io.aklivity.zilla.specs.binding.a2a.kafka.config;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

import jakarta.json.JsonException;
import jakarta.json.JsonObject;

import org.junit.Rule;
import org.junit.Test;

import io.aklivity.zilla.specs.engine.config.ConfigSchemaRule;

public class SchemaTest
{
    @Rule
    public final ConfigSchemaRule schema = new ConfigSchemaRule()
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/guard/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/model/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/binding/a2a/kafka/schema/a2a_kafka.schema.patch.json")
        .configurationRoot("io/aklivity/zilla/specs/binding/a2a/kafka/config");

    @Test
    public void shouldValidateProxy()
    {
        JsonObject config = schema.validate("proxy.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyNotifications()
    {
        JsonObject config = schema.validate("proxy.notifications.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyNotificationsAuthorization()
    {
        JsonObject config = schema.validate("proxy.notifications.authorization.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyNotificationsModels()
    {
        JsonObject config = schema.validate("proxy.notifications.models.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectProxyTopicsNotificationsNameRequired()
    {
        schema.validate("proxy.topics.notifications.name.required.invalid.yaml");
    }

    @Test
    public void shouldValidateProxyGuarded()
    {
        JsonObject config = schema.validate("proxy.guarded.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyOptions()
    {
        JsonObject config = schema.validate("proxy.options.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyAuthorization()
    {
        JsonObject config = schema.validate("proxy.authorization.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyAuthorizationForeign()
    {
        JsonObject config = schema.validate("proxy.authorization.foreign.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyAuthorizationInject()
    {
        JsonObject config = schema.validate("proxy.authorization.inject.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyTopics()
    {
        JsonObject config = schema.validate("proxy.topics.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyRouteWithOptional()
    {
        JsonObject config = schema.validate("proxy.route.with.optional.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyRouteWithAcks()
    {
        JsonObject config = schema.validate("proxy.route.with.acks.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyRouteTopicOptional()
    {
        JsonObject config = schema.validate("proxy.route.topic.optional.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyRouteReplyToOptional()
    {
        JsonObject config = schema.validate("proxy.route.reply-to.optional.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectProxyKind()
    {
        schema.validate("proxy.kind.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectProxyAuthorizationCredentialsMissing()
    {
        schema.validate("proxy.authorization.credentials.missing.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectProxyAuthorizationCredentialsPlaceholder()
    {
        schema.validate("proxy.authorization.credentials.placeholder.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectProxyOptionsRequired()
    {
        schema.validate("proxy.options.required.invalid.yaml");
    }

    @Test
    public void shouldValidateProxyTopicsObject()
    {
        JsonObject config = schema.validate("proxy.topics.object.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectProxyPushNotificationsRequired()
    {
        schema.validate("proxy.push.notifications.required.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectProxyTopicsRequired()
    {
        schema.validate("proxy.topics.required.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectProxyTopicsRequestsRequired()
    {
        schema.validate("proxy.topics.requests.required.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectProxyTopicsRepliesRequired()
    {
        schema.validate("proxy.topics.replies.required.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectProxyTopicsUnknown()
    {
        schema.validate("proxy.topics.unknown.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectProxyRouteWhenOperationUnknown()
    {
        schema.validate("proxy.route.when.operation.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectProxyOptionsUnknown()
    {
        schema.validate("proxy.options.unknown.invalid.yaml");
    }

    @Test
    public void shouldValidateProxyRequestsModel()
    {
        JsonObject config = schema.validate("proxy.requests.model.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyRepliesModel()
    {
        JsonObject config = schema.validate("proxy.replies.model.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyRepliesStreaming()
    {
        JsonObject config = schema.validate("proxy.replies.streaming.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyRepliesRedacted()
    {
        JsonObject config = schema.validate("proxy.replies.redacted.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyRepliesRejected()
    {
        JsonObject config = schema.validate("proxy.replies.rejected.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyModelsSuspended()
    {
        JsonObject config = schema.validate("proxy.models.suspended.yaml");

        assertThat(config, not(nullValue()));
    }
}
