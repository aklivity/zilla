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
package io.aklivity.zilla.specs.binding.llm.config;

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
        .schemaPatch("io/aklivity/zilla/specs/binding/llm/schema/llm.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/model/classify/schema/classify.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/guard/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/classifier/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/model/test.schema.patch.json")
        .schemaPatch("io/aklivity/zilla/specs/engine/schema/binding/test.schema.patch.json")
        .configurationRoot("io/aklivity/zilla/specs/binding/llm/config");

    @Test
    public void shouldValidateClientAnthropicExclusive()
    {
        JsonObject config = schema.validate("client.anthropic.exclusive.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientAnthropicGuarded()
    {
        JsonObject config = schema.validate("client.anthropic.guarded.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientAnthropicModels()
    {
        JsonObject config = schema.validate("client.anthropic.models.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientAnthropicTiers()
    {
        JsonObject config = schema.validate("client.anthropic.tiers.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientAnthropicUnsupported()
    {
        JsonObject config = schema.validate("client.anthropic.unsupported.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientAnthropic()
    {
        JsonObject config = schema.validate("client.anthropic.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientGeminiExclusive()
    {
        JsonObject config = schema.validate("client.gemini.exclusive.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientGeminiGuarded()
    {
        JsonObject config = schema.validate("client.gemini.guarded.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientGeminiModels()
    {
        JsonObject config = schema.validate("client.gemini.models.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientGeminiTiers()
    {
        JsonObject config = schema.validate("client.gemini.tiers.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientGeminiUnsupported()
    {
        JsonObject config = schema.validate("client.gemini.unsupported.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientGemini()
    {
        JsonObject config = schema.validate("client.gemini.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientOpenaiChat()
    {
        JsonObject config = schema.validate("client.openai.chat.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientOpenaiCustomBasePath()
    {
        JsonObject config = schema.validate("client.openai.custom.base.path.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientOpenaiExclusive()
    {
        JsonObject config = schema.validate("client.openai.exclusive.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientOpenaiGuarded()
    {
        JsonObject config = schema.validate("client.openai.guarded.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientOpenaiModels()
    {
        JsonObject config = schema.validate("client.openai.models.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientOpenaiResponses()
    {
        JsonObject config = schema.validate("client.openai.responses.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientOpenaiTiers()
    {
        JsonObject config = schema.validate("client.openai.tiers.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientOpenaiUnsupported()
    {
        JsonObject config = schema.validate("client.openai.unsupported.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateClientOpenai()
    {
        JsonObject config = schema.validate("client.openai.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyFallback()
    {
        JsonObject config = schema.validate("proxy.fallback.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyGuardrailAsync()
    {
        JsonObject config = schema.validate("proxy.guardrail.async.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyGuardrailChain()
    {
        JsonObject config = schema.validate("proxy.guardrail.chain.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyGuardrailClassify()
    {
        JsonObject config = schema.validate("proxy.guardrail.classify.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyGuardrailDirection()
    {
        JsonObject config = schema.validate("proxy.guardrail.direction.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyGuardrailDisclose100k()
    {
        JsonObject config = schema.validate("proxy.guardrail.disclose.100k.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyGuardrailDisclose10k()
    {
        JsonObject config = schema.validate("proxy.guardrail.disclose.10k.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyGuardrailFallback()
    {
        JsonObject config = schema.validate("proxy.guardrail.fallback.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyGuardrailMask()
    {
        JsonObject config = schema.validate("proxy.guardrail.mask.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyGuardrailTransform()
    {
        JsonObject config = schema.validate("proxy.guardrail.transform.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyGuardrail()
    {
        JsonObject config = schema.validate("proxy.guardrail.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyOpenaiApi()
    {
        JsonObject config = schema.validate("proxy.openai.api.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyOpenaiResponsesGuardrailChain()
    {
        JsonObject config = schema.validate("proxy.openai.responses.guardrail.chain.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyOpenaiResponsesGuardrailFallback()
    {
        JsonObject config = schema.validate("proxy.openai.responses.guardrail.fallback.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyOpenaiResponsesGuardrailMask()
    {
        JsonObject config = schema.validate("proxy.openai.responses.guardrail.mask.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyOpenaiResponsesGuardrailTransform()
    {
        JsonObject config = schema.validate("proxy.openai.responses.guardrail.transform.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyOpenaiResponsesGuardrail()
    {
        JsonObject config = schema.validate("proxy.openai.responses.guardrail.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxyOpenaiResponses()
    {
        JsonObject config = schema.validate("proxy.openai.responses.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateProxy()
    {
        JsonObject config = schema.validate("proxy.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerAnthropicRouteModel()
    {
        JsonObject config = schema.validate("server.anthropic.route.model.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerAnthropic()
    {
        JsonObject config = schema.validate("server.anthropic.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerDialects()
    {
        JsonObject config = schema.validate("server.dialects.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerGeminiRouteModelGlob()
    {
        JsonObject config = schema.validate("server.gemini.route.model.glob.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerGeminiRouteModel()
    {
        JsonObject config = schema.validate("server.gemini.route.model.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerGemini()
    {
        JsonObject config = schema.validate("server.gemini.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerGuardedRouteModel()
    {
        JsonObject config = schema.validate("server.guarded.route.model.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerGuardedRoute()
    {
        JsonObject config = schema.validate("server.guarded.route.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerGuarded()
    {
        JsonObject config = schema.validate("server.guarded.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerOpenaiChat()
    {
        JsonObject config = schema.validate("server.openai.chat.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerOpenaiResponsesRouteModel()
    {
        JsonObject config = schema.validate("server.openai.responses.route.model.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerOpenaiResponses()
    {
        JsonObject config = schema.validate("server.openai.responses.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerOpenaiRouteModelGlob()
    {
        JsonObject config = schema.validate("server.openai.route.model.glob.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerOpenaiRouteModel()
    {
        JsonObject config = schema.validate("server.openai.route.model.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerOpenai()
    {
        JsonObject config = schema.validate("server.openai.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerProxyGuardrail()
    {
        JsonObject config = schema.validate("server.proxy.guardrail.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerProxyOpenaiResponsesGuardrail()
    {
        JsonObject config = schema.validate("server.proxy.openai.responses.guardrail.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServerRouteDialect()
    {
        JsonObject config = schema.validate("server.route.dialect.yaml");

        assertThat(config, not(nullValue()));
    }

    @Test
    public void shouldValidateServer()
    {
        JsonObject config = schema.validate("server.yaml");

        assertThat(config, not(nullValue()));
    }
}
