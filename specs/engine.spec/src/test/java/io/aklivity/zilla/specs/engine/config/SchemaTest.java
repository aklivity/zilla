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
package io.aklivity.zilla.specs.engine.config;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

import jakarta.json.JsonException;
import jakarta.json.JsonObject;

import org.junit.Rule;
import org.junit.Test;

public class SchemaTest
{
    @Rule
    public final ConfigSchemaRule schema = new ConfigSchemaRule()
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/binding/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/exporter/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/guard/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/metrics/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/model/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/store/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/vault/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/catalog/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/embedding/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/classifier/test.schema.patch.json")
        .configurationRoot("io/aklivity/zilla/specs/engine/config");

    @Test
    public void shouldValidateServerBinding()
    {
        JsonObject config = schema.validate("server.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateVaultSecretsWithIv()
    {
        JsonObject config = schema.validate("server.vault.options.secrets.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectVaultSecretsWithoutIv()
    {
        schema.validate("server.vault.options.secrets.iv.missing.invalid.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectVaultSecretsWithIvOfWrongLength()
    {
        schema.validate("server.vault.options.secrets.iv.length.invalid.yaml");
    }

    @Test
    public void shouldValidateStoreAssertions()
    {
        JsonObject config = schema.validate("server.store.assertions.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectStoreAssertionsWithUnknownOperation()
    {
        schema.validate("server.store.assertions.unknown.op.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectStoreAssertionsWithIncrementWithoutDelta()
    {
        schema.validate("server.store.assertions.increment.no.delta.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectStoreAssertionsWithReplaceWithoutExpected()
    {
        schema.validate("server.store.assertions.replace.no.expected.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectStoreAssertionsWithTouchWithoutKey()
    {
        schema.validate("server.store.assertions.touch.no.key.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectStoreAssertionsWithDeleteWithoutKey()
    {
        schema.validate("server.store.assertions.delete.no.key.yaml");
    }

    @Test
    public void shouldValidateStoreAssertionsWithBindingAssertions()
    {
        JsonObject config = schema.validate("server.store.assertions.atomic.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerMetrics()
    {
        JsonObject config = schema.validate("server.metrics.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateGuardInject()
    {
        JsonObject config = schema.validate("server.guard.inject.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectGuardInjectWithUnknownProperty()
    {
        schema.validate("server.guard.inject.unknown.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerMetricsCounterWithCount()
    {
        schema.validate("server.metrics.counter.with.count.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldValidateServerBindingWithEntry()
    {
        schema.validate("server.binding.with.entry.yaml");
    }

    @Test
    public void shouldValidateServerBindingWithRoutesAndNoExit()
    {
        JsonObject config = schema.validate("server.binding.with.routes.and.no.exit.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerBindingWithNoType()
    {
        schema.validate("server.binding.with.no.type.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerBindingWithNoKind()
    {
        schema.validate("server.binding.with.no.kind.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectServerBindingWithNoExit()
    {
        schema.validate("server.binding.with.no.exit.yaml");
    }

    @Test
    public void shouldValidateEventFilterExcludeQname()
    {
        JsonObject config = schema.validate("server.event.filter.exclude.qname.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateEventFilterExcludeId()
    {
        JsonObject config = schema.validate("server.event.filter.exclude.id.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateEventFilterExcludeWithNoEvents()
    {
        JsonObject config = schema.validate("server.event.filter.exclude.no.events.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectEventFilterInclude()
    {
        schema.validate("server.event.filter.include.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectEventFilterExcludeEmptyMatcher()
    {
        schema.validate("server.event.filter.exclude.empty.yaml");
    }

    @Test(expected = JsonException.class)
    public void shouldRejectEventFilterExcludeUnknownMatcherKey()
    {
        schema.validate("server.event.filter.exclude.unknown.yaml");
    }

    @Test
    public void shouldValidateServerStoreIncrementAssertions()
    {
        JsonObject config = schema.validate("server.store.increment.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerStoreGetKeysAssertions()
    {
        JsonObject config = schema.validate("server.store.get.keys.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerStoreDeleteKeysAssertions()
    {
        JsonObject config = schema.validate("server.store.delete.keys.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerStoreReplaceAssertions()
    {
        JsonObject config = schema.validate("server.store.replace.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerStoreTouchAssertions()
    {
        JsonObject config = schema.validate("server.store.touch.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerStoreTouchAbsentAssertions()
    {
        JsonObject config = schema.validate("server.store.touch.absent.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerStoreTouchWatchAssertions()
    {
        JsonObject config = schema.validate("server.store.touch.watch.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerStoreTouchExpireAssertions()
    {
        JsonObject config = schema.validate("server.store.touch.expire.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerStoreTouchExpiredAssertions()
    {
        JsonObject config = schema.validate("server.store.touch.expired.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerStoreTouchShorterAssertions()
    {
        JsonObject config = schema.validate("server.store.touch.shorter.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerStoreTouchPersistentAssertions()
    {
        JsonObject config = schema.validate("server.store.touch.persistent.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test(expected = JsonException.class)
    public void shouldRejectStoreAssertionsWithInvalidExpiration()
    {
        schema.validate("server.store.assertions.expiration.invalid.yaml");
    }

    @Test
    public void shouldValidateServerStoreExpirationAssertions()
    {
        JsonObject config = schema.validate("server.store.expiration.assertions.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerStoreExpirationPutAssertions()
    {
        JsonObject config = schema.validate("server.store.expiration.put.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerStoreExpirationPutIfAbsentAssertions()
    {
        JsonObject config = schema.validate("server.store.expiration.put.if.absent.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerStoreExpirationReplaceAssertions()
    {
        JsonObject config = schema.validate("server.store.expiration.replace.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerStoreExpirationTouchAssertions()
    {
        JsonObject config = schema.validate("server.store.expiration.touch.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerStoreExpirationTrackedOverUntrackedAssertions()
    {
        JsonObject config = schema.validate("server.store.expiration.tracked.over.untracked.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerStoreExpirationUntrackedOverTrackedAssertions()
    {
        JsonObject config = schema.validate("server.store.expiration.untracked.over.tracked.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerStoreExpirationIncrementAssertions()
    {
        JsonObject config = schema.validate("server.store.expiration.increment.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerStoreExpirationIncrementTrackedAssertions()
    {
        JsonObject config = schema.validate("server.store.expiration.increment.tracked.yaml");

        assertThat(config, not(nullValue()));
    }
}
