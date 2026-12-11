/*
 * Copyright 2021-2026 Aklivity Inc.
 *
 * Aklivity licenses this file to you under the Apache License,
 * version 2.0 (the "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at:
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations
 * under the License.
 */
package io.aklivity.zilla.specs.binding.mqtt.config;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

import jakarta.json.JsonException;
import jakarta.json.JsonObject;

import org.junit.Ignore;
import org.junit.Rule;
import org.junit.Test;

import io.aklivity.zilla.specs.engine.config.ConfigSchemaRule;

public class SchemaTest
{
    @Rule
    public final ConfigSchemaRule schema = new ConfigSchemaRule()
        .schemaPatch("io/aklivity/zilla/specs/binding/mqtt/schema/mqtt.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/guard/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/catalog/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/model/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/store/test.schema.patch.json")
        .configurationRoot("io/aklivity/zilla/specs/binding/mqtt/config");

    @Test
    public void shouldValidateClient()
    {
        JsonObject config = schema.validate("client.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientWithUsernameAuthorization()
    {
        JsonObject config = schema.validate("client.credentials.username.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientWithPasswordAuthorization()
    {
        JsonObject config = schema.validate("client.credentials.password.yaml");

        assertThat(config, not(nullValue()));
    }

    @Ignore("TODO")
    @Test
    public void shouldValidateClientWhenTopic()
    {
        JsonObject config = schema.validate("client.when.topic.yaml");

        assertThat(config, not(nullValue()));
    }

    @Ignore("TODO")
    @Test
    public void shouldValidateClientWhenTopicOrSessions()
    {
        JsonObject config = schema.validate("client.when.topic.or.sessions.yaml");

        assertThat(config, not(nullValue()));
    }

    @Ignore("TODO")
    @Test
    public void shouldValidateClientWhenTopicPublishOnly()
    {
        JsonObject config = schema.validate("client.when.topic.publish.only.yaml");

        assertThat(config, not(nullValue()));
    }

    @Ignore("TODO")
    @Test
    public void shouldValidateClientWhenTopicSubscribeOnly()
    {
        JsonObject config = schema.validate("client.when.topic.subscribe.only.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServer()
    {
        JsonObject config = schema.validate("server.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerClient()
    {
        JsonObject config = schema.validate("server.client.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerWithStore()
    {
        JsonObject config = schema.validate("server.store.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerWithoutStore()
    {
        schema.validate("server.without.store.yaml");
    }

    @Test
    public void shouldValidateServerProtocolVersion()
    {
        JsonObject config = schema.validate("server.protocol.version.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerWithAuthorizationOptions()
    {
        JsonObject config = schema.validate("server.credentials.username.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerWithTopicValidators()
    {
        JsonObject config = schema.validate("server.validator.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerWithUserPropertiesValidators()
    {
        JsonObject config = schema.validate("server.user.properties.validator.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerWhenRouteToNonDefault()
    {
        JsonObject config = schema.validate("server.route.non.default.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerCachePublishSync()
    {
        JsonObject config = schema.validate("server.cache.publish.sync.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerCachePublishAsync()
    {
        JsonObject config = schema.validate("server.cache.publish.async.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerCacheWithoutPublish()
    {
        schema.validate("server.cache.publish.missing.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerCacheWithInvalidPublish()
    {
        schema.validate("server.cache.publish.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerCacheWithoutStore()
    {
        schema.validate("server.cache.store.missing.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectCacheWithoutStore()
    {
        schema.validate("cache.store.missing.yaml");
    }

    @Test
    public void shouldValidateCachePublishSync()
    {
        JsonObject config = schema.validate("cache.publish.sync.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateCachePublishAsync()
    {
        JsonObject config = schema.validate("cache.publish.async.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectCacheWithoutPublish()
    {
        schema.validate("cache.publish.missing.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerWhenPublishTopicInvalid()
    {
        schema.validate("server.when.publish.topic.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerWhenSubscribeTopicInvalid()
    {
        schema.validate("server.when.subscribe.topic.invalid.yaml");
    }

    @Test
    public void shouldValidateServerWhenSubscribeShare()
    {
        JsonObject config = schema.validate("server.when.subscribe.share.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerWhenSubscribeShareWildcard()
    {
        JsonObject config = schema.validate("server.when.subscribe.share.wildcard.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerWhenSubscribeShareInvalid()
    {
        schema.validate("server.when.subscribe.share.invalid.yaml");
    }

    @Test
    public void shouldValidateServerWithGuardedIdentityTopicParam()
    {
        JsonObject config = schema.validate("server.when.topic.params.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerWhenTopicValid()
    {
        JsonObject config = schema.validate("server.when.topic.valid.yaml");

        assertThat(config, not(nullValue()));
    }
}
