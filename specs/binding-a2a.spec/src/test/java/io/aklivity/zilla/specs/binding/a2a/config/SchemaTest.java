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
package io.aklivity.zilla.specs.binding.a2a.config;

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
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/store/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/binding/a2a/schema/a2a.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/binding/a2a/schema/a2a.push.protection.ext.test.schema.patch.json")
        .configurationRoot("io/aklivity/zilla/specs/binding/a2a/config");

    @Test
    public void shouldValidateClientGuarded()
    {
        JsonObject config = schema.validate("client.guarded.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientOptions()
    {
        JsonObject config = schema.validate("client.options.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientRoutes()
    {
        JsonObject config = schema.validate("client.routes.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClient()
    {
        JsonObject config = schema.validate("client.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyCacheCredentials()
    {
        JsonObject config = schema.validate("proxy.cache.credentials.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyCacheAcquire()
    {
        JsonObject config = schema.validate("proxy.cache.acquire.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyCacheMultiAcquire()
    {
        JsonObject config = schema.validate("proxy.cache.multi.acquire.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyCache()
    {
        JsonObject config = schema.validate("proxy.cache.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyDiscoverySearch()
    {
        JsonObject config = schema.validate("proxy.discovery.search.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyDiscovery()
    {
        JsonObject config = schema.validate("proxy.discovery.yaml");

        assertThat(config, not(nullValue()));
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
    public void shouldValidateProxyRoutes()
    {
        JsonObject config = schema.validate("proxy.routes.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxy()
    {
        JsonObject config = schema.validate("proxy.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerGuarded()
    {
        JsonObject config = schema.validate("server.guarded.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerAuthorizationCallback()
    {
        JsonObject config = schema.validate("server.authorization.callback.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerAuthorizationTimeoutStoreMissing()
    {
        schema.validate("server.authorization.store.missing.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerAuthorizationCallbackStoreMissing()
    {
        schema.validate("server.authorization.callback.store.missing.invalid.yaml");
    }

    @Test
    public void shouldValidateServerOptions()
    {
        JsonObject config = schema.validate("server.options.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerTenant()
    {
        JsonObject config = schema.validate("server.tenant.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServer()
    {
        JsonObject config = schema.validate("server.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectClientExitMissing()
    {
        schema.validate("client.exit.missing.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectClientOptionUnknown()
    {
        schema.validate("client.option.unknown.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectClientRoutesExitMissing()
    {
        schema.validate("client.routes.exit.missing.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectClientRoutesWhenUnknown()
    {
        schema.validate("client.routes.when.unknown.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectClientServer()
    {
        schema.validate("client.server.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectProxyCacheStoreMissing()
    {
        schema.validate("proxy.cache.store.missing.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectProxyDiscoverySearchField()
    {
        schema.validate("proxy.discovery.search.field.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectProxyDiscoverySearchTypeIndex()
    {
        schema.validate("proxy.discovery.search.type.index.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectProxyDiscoverySearchType()
    {
        schema.validate("proxy.discovery.search.type.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectProxyOptionUnknown()
    {
        schema.validate("proxy.option.unknown.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectProxyRoutesAgentMissing()
    {
        schema.validate("proxy.routes.agent.missing.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectProxyRoutesAgentUnknown()
    {
        schema.validate("proxy.routes.agent.unknown.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerAuthorizationCredentialsPlaceholder()
    {
        schema.validate("server.authorization.credentials.placeholder.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerAuthorizationCredentialsMissing()
    {
        schema.validate("server.authorization.credentials.missing.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerAuthorizationEmpty()
    {
        schema.validate("server.authorization.empty.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectClientAuthorizationCredentialsMissing()
    {
        schema.validate("client.authorization.credentials.missing.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectClientAuthorizationEmpty()
    {
        schema.validate("client.authorization.empty.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerExitMissing()
    {
        schema.validate("server.exit.missing.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerOptionUnknown()
    {
        schema.validate("server.option.unknown.invalid.yaml");
    }

    @Test
    public void shouldValidateServerPush()
    {
        JsonObject config = schema.validate("server.push.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientPush()
    {
        JsonObject config = schema.validate("client.push.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerPushStoreMissing()
    {
        schema.validate("server.push.store.missing.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerPushExitMissing()
    {
        schema.validate("server.push.exit.missing.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerPushAllowEmpty()
    {
        schema.validate("server.push.allow.empty.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectClientPushStoreMissing()
    {
        schema.validate("client.push.store.missing.invalid.yaml");
    }

    @Test
    public void shouldValidateServerRoutes()
    {
        JsonObject config = schema.validate("server.routes.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerRoutesGuarded()
    {
        JsonObject config = schema.validate("server.routes.guarded.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyRoutesOperation()
    {
        JsonObject config = schema.validate("proxy.routes.operation.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientCredentials()
    {
        JsonObject config = schema.validate("client.credentials.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientRoutesGuarded()
    {
        JsonObject config = schema.validate("client.routes.guarded.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyCacheGuarded()
    {
        JsonObject config = schema.validate("proxy.cache.guarded.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyCacheRefresh()
    {
        JsonObject config = schema.validate("proxy.cache.refresh.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyCacheRestricted()
    {
        JsonObject config = schema.validate("proxy.cache.restricted.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyRoutesGuarded()
    {
        JsonObject config = schema.validate("proxy.routes.guarded.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyCacheMulti()
    {
        JsonObject config = schema.validate("proxy.cache.multi.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyDiscoveryCache()
    {
        JsonObject config = schema.validate("proxy.discovery.cache.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyDiscoveryGuarded()
    {
        JsonObject config = schema.validate("proxy.discovery.guarded.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyDiscoveryLimit()
    {
        JsonObject config = schema.validate("proxy.discovery.limit.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientPushPort()
    {
        JsonObject config = schema.validate("client.push.port.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientPushAuthorizationUser()
    {
        JsonObject config = schema.validate("client.push.authorization.user.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientPushAuthorizationShort()
    {
        JsonObject config = schema.validate("client.push.authorization.short.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientPushAuthorizationRegrace()
    {
        JsonObject config = schema.validate("client.push.authorization.regrace.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientPushAuthorizationRejected()
    {
        JsonObject config = schema.validate("client.push.authorization.rejected.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientPushAuthorizationLiteral()
    {
        JsonObject config = schema.validate("client.push.authorization.literal.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientPushAuthorizationLiteralUser()
    {
        JsonObject config = schema.validate("client.push.authorization.literal.user.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectClientPushAuthorizationSchemeMissing()
    {
        schema.validate("client.push.authorization.scheme.missing.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectClientPushAuthorizationValueMissing()
    {
        schema.validate("client.push.authorization.value.missing.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectClientPushAuthorizationMultiple()
    {
        schema.validate("client.push.authorization.multiple.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectClientPushAuthorizationCredentialsMissing()
    {
        schema.validate("client.push.authorization.credentials.missing.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectClientPushUrlPathMissing()
    {
        schema.validate("client.push.url.path.missing.invalid.yaml");
    }

    @Test
    public void shouldValidateServerPushProtection()
    {
        JsonObject config = schema.validate("server.push.protection.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerPushProtectionKeyMissing()
    {
        schema.validate("server.push.protection.key.missing.invalid.yaml");
    }

    @Test
    public void shouldValidateProxyCacheOperations()
    {
        JsonObject config = schema.validate("proxy.cache.operations.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyRoutesOperationGuarded()
    {
        JsonObject config = schema.validate("proxy.routes.operation.guarded.yaml");

        assertThat(config, not(nullValue()));
    }
}
