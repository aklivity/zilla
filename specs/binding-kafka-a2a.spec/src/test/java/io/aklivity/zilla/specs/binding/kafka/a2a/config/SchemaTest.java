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
package io.aklivity.zilla.specs.binding.kafka.a2a.config;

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
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/vault/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/binding/kafka/a2a/schema/kafka_a2a.schema.patch.json")
        .configurationRoot("io/aklivity/zilla/specs/binding/kafka/a2a/config");

    @Test
    public void shouldValidateRemoteServer()
    {
        JsonObject config = schema.validate("remote.server.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateRemoteServerAuthorization()
    {
        JsonObject config = schema.validate("remote.server.authorization.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateRemoteServerEntryAuthorization()
    {
        JsonObject config = schema.validate("remote.server.entry.authorization.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateRemoteServerPush()
    {
        JsonObject config = schema.validate("remote.server.push.models.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateRemoteServerPushNotificationsAuthorization()
    {
        JsonObject config = schema.validate("remote.server.push.guarded.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateRemoteServerGuarded()
    {
        JsonObject config = schema.validate("remote.server.guarded.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateRemoteServerOptions()
    {
        JsonObject config = schema.validate("remote.server.options.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateRemoteServerTopics()
    {
        JsonObject config = schema.validate("remote.server.topics.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateRemoteServerWhenOptional()
    {
        JsonObject config = schema.validate("remote.server.when.optional.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateRemoteServerWhenTopicOptional()
    {
        JsonObject config = schema.validate("remote.server.when.topic.optional.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateRemoteServerWhenReplyToOptional()
    {
        JsonObject config = schema.validate("remote.server.when.reply-to.optional.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateRemoteServerWhenLists()
    {
        JsonObject config = schema.validate("remote.server.when.lists.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateRemoteServerWhenCards()
    {
        JsonObject config = schema.validate("remote.server.when.cards.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectRemoteServerKind()
    {
        schema.validate("remote.server.kind.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectRemoteServerEntryAuthorizationCredentialsMissing()
    {
        schema.validate("remote.server.entry.authorization.credentials.missing.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectRemoteServerTopicsNotificationsNameRequired()
    {
        schema.validate("remote.server.topics.notifications.name.required.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectRemoteServerAuthorizationCredentialsMissing()
    {
        schema.validate("remote.server.authorization.credentials.missing.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectRemoteServerAuthorizationCredentialsPlaceholder()
    {
        schema.validate("remote.server.authorization.credentials.placeholder.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectRemoteServerOptionsRequired()
    {
        schema.validate("remote.server.options.required.invalid.yaml");
    }

    @Test
    public void shouldValidateRemoteServerTopicsObject()
    {
        JsonObject config = schema.validate("remote.server.topics.object.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectRemoteServerPushNotificationsRequired()
    {
        schema.validate("remote.server.push.notifications.required.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectRemoteServerTopicsRequired()
    {
        schema.validate("remote.server.topics.required.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectRemoteServerTopicsRequestsRequired()
    {
        schema.validate("remote.server.topics.requests.required.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectRemoteServerTopicsRepliesString()
    {
        schema.validate("remote.server.topics.replies.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectRemoteServerWhenOperationUnknown()
    {
        schema.validate("remote.server.when.operation.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectRemoteServerWhenOperationListUnknown()
    {
        schema.validate("remote.server.when.operation.list.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectRemoteServerOptionsAcks()
    {
        schema.validate("remote.server.options.acks.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectRemoteServerOptionsUnknown()
    {
        schema.validate("remote.server.options.unknown.invalid.yaml");
    }
}
