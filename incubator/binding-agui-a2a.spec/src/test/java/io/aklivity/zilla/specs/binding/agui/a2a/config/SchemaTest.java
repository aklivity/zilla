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
package io.aklivity.zilla.specs.binding.agui.a2a.config;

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
        .schemaPatch("io/aklivity/zilla/specs/binding/agui/a2a/schema/agui_a2a.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/guard/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/store/test.schema.patch.json")
        .configurationRoot("io/aklivity/zilla/specs/binding/agui/a2a/config");

    @Test
    public void shouldValidateProxy()
    {
        JsonObject config = schema.validate("proxy.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyOptionsStore()
    {
        JsonObject config = schema.validate("proxy.options.store.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectOptionsStoreType()
    {
        schema.validate("proxy.options.store.type.invalid.yaml");
    }

    @Test
    public void shouldValidateProxyExit()
    {
        JsonObject config = schema.validate("proxy.exit.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyCatchAll()
    {
        JsonObject config = schema.validate("proxy.catch.all.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyRouteAgentRewrite()
    {
        JsonObject config = schema.validate("proxy.route.agent.rewrite.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyRouteIdentity()
    {
        JsonObject config = schema.validate("proxy.route.identity.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateGuardedProxy()
    {
        JsonObject config = schema.validate("proxy.guarded.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerKind()
    {
        schema.validate("proxy.kind.server.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectClientKind()
    {
        schema.validate("proxy.kind.client.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectOptions()
    {
        schema.validate("proxy.options.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectEmptyOptions()
    {
        schema.validate("proxy.options.empty.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectRouteWithoutExit()
    {
        schema.validate("proxy.route.exit.required.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectRouteWhenWithUnknownMember()
    {
        schema.validate("proxy.route.when.unknown.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectRouteWithUnknownMember()
    {
        schema.validate("proxy.route.with.unknown.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectRouteWithAgentOfInvalidType()
    {
        schema.validate("proxy.route.with.agent.type.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectVault()
    {
        schema.validate("proxy.vault.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectCatalog()
    {
        schema.validate("proxy.catalog.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectEntry()
    {
        schema.validate("proxy.entry.invalid.yaml");
    }

    @Test
    public void shouldValidateProxyRouteAgentRewriteBilling()
    {
        JsonObject config = schema.validate("proxy.route.agent.rewrite.billing.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyStoreAbsent()
    {
        JsonObject config = schema.validate("proxy.store.absent.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyStoreConsumed()
    {
        JsonObject config = schema.validate("proxy.store.consumed.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyStoreMismatchKeyhash()
    {
        JsonObject config = schema.validate("proxy.store.mismatch.keyhash.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyStoreMismatchKind()
    {
        JsonObject config = schema.validate("proxy.store.mismatch.kind.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyStoreWriteContext()
    {
        JsonObject config = schema.validate("proxy.store.write.context.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyStoreWriteInterrupt()
    {
        JsonObject config = schema.validate("proxy.store.write.interrupt.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyStoreWriteTool()
    {
        JsonObject config = schema.validate("proxy.store.write.tool.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyStore()
    {
        JsonObject config = schema.validate("proxy.store.yaml");

        assertThat(config, not(nullValue()));
    }
}
