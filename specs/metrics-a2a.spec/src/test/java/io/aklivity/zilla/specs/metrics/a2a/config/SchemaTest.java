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
    public void shouldValidateSendMessage()
    {
        JsonObject config = schema.validate("send.message.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateSendMessageAttributes()
    {
        JsonObject config = schema.validate("send.message.attributes.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateSendStreamingMessageFailed()
    {
        JsonObject config = schema.validate("send.streaming.message.failed.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateSendStreamingMessageAborted()
    {
        JsonObject config = schema.validate("send.streaming.message.aborted.yaml");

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
    public void shouldValidateSendMessageInputRequired()
    {
        JsonObject config = schema.validate("send.message.input.required.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateSendStreamingMessageCompleted()
    {
        JsonObject config = schema.validate("send.streaming.message.completed.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateSendStreamingMessageCanceled()
    {
        JsonObject config = schema.validate("send.streaming.message.canceled.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateSendStreamingMessageRejected()
    {
        JsonObject config = schema.validate("send.streaming.message.rejected.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateSendStreamingMessageInputRequired()
    {
        JsonObject config = schema.validate("send.streaming.message.input.required.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateCancelTask()
    {
        JsonObject config = schema.validate("cancel.task.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateGetTask()
    {
        JsonObject config = schema.validate("get.task.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateSubscribeToTask()
    {
        JsonObject config = schema.validate("subscribe.to.task.yaml");

        assertThat(config, not(nullValue()));
    }
}
