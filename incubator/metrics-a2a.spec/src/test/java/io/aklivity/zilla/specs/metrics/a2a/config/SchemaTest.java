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
package io.aklivity.zilla.specs.metrics.a2a.config;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;

import jakarta.json.JsonObject;

import org.junit.Rule;
import org.junit.Test;

import io.aklivity.zilla.specs.engine.config.ConfigSchemaRule;

public class SchemaTest
{
    @Rule
    public final ConfigSchemaRule schema = new ConfigSchemaRule()
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/binding/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/exporter/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/metrics/a2a/schema/a2a.schema.patch.json")
        .configurationRoot("io/aklivity/zilla/specs/metrics/a2a/config");

    @Test
    public void shouldValidateMessageSend()
    {
        JsonObject config = schema.validate("message.send.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateMessageSendAttributes()
    {
        JsonObject config = schema.validate("message.send.attributes.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateMessageStreamFailed()
    {
        JsonObject config = schema.validate("message.stream.failed.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateMessageStreamAborted()
    {
        JsonObject config = schema.validate("message.stream.aborted.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateForbiddenBearer()
    {
        JsonObject config = schema.validate("forbidden.bearer.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateExtensionRequired()
    {
        JsonObject config = schema.validate("extension.required.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateMessageSendInputRequired()
    {
        JsonObject config = schema.validate("message.send.input.required.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateMessageStreamCompleted()
    {
        JsonObject config = schema.validate("message.stream.completed.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateMessageStreamCanceled()
    {
        JsonObject config = schema.validate("message.stream.canceled.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateMessageStreamRejected()
    {
        JsonObject config = schema.validate("message.stream.rejected.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateMessageStreamInputRequired()
    {
        JsonObject config = schema.validate("message.stream.input.required.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateTaskCancel()
    {
        JsonObject config = schema.validate("task.cancel.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateTaskGet()
    {
        JsonObject config = schema.validate("task.get.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateTaskSubscribe()
    {
        JsonObject config = schema.validate("task.subscribe.yaml");

        assertThat(config, not(nullValue()));
    }
}
